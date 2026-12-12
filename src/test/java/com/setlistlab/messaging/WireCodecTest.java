package com.setlistlab.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.setlistlab.contracts.*;
import com.setlistlab.support.Fixtures;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import static org.junit.jupiter.api.Assertions.*;

class WireCodecTest {
    private final WireCodec codec = new WireCodec();
    private final ObjectMapper mapper = new ObjectMapper();
    private ObjectNode input() { return mapper.valueToTree(Fixtures.snapshot(780000,Set.of(),3)); }
    static Stream<Consumer<ObjectNode>> invalidInputs() {
        return Stream.of(
            n -> n.put("name",123), n -> n.put("name"," "), n -> n.put("name","x".repeat(201)),
            n -> n.put("timeLimitMs",1.2), n -> n.put("timeLimitMs","1000"), n -> n.put("timeLimitMs",true),
            n -> n.put("timeLimitMs",0), n -> n.put("timeLimitMs",86400001), n -> n.putNull("timeLimitMs"),
            n -> n.set("timeLimitMs",new ObjectMapper().getNodeFactory().numberNode(new java.math.BigInteger("9223372036854775808"))),
            n -> n.put("durationMs",123), n -> n.remove("name"), n -> n.withArray("entries").remove(0),
            n -> n.withArray("entries").add(n.path("entries").get(0)),
            n -> ((ObjectNode)n.path("entries").get(0)).put("locked","false"),
            n -> ((ObjectNode)n.path("entries").get(0)).put("locked",1),
            n -> ((ObjectNode)n.path("entries").get(0)).putNull("locked"),
            n -> ((ObjectNode)n.path("entries").get(0)).remove("locked"),
            n -> ((ObjectNode)n.path("entries").get(0)).put("entryId","1-1-1-1-1"),
            n -> ((ObjectNode)n.path("entries").get(0)).put("artist",false),
            n -> ((ObjectNode)n.path("entries").get(0)).put("durationMs",123)
        );
    }
    @ParameterizedTest @MethodSource("invalidInputs") void rejectsInvalidTokensWithoutCoercion(Consumer<ObjectNode> mutate) {
        var node = input(); mutate.accept(node);
        assertThrows(InvalidInputException.class,() -> codec.readSnapshot(node));
    }
    @Test void acceptsInputBoundsAndPreservesIdentity() {
        for (long limit : new long[]{1,86400000}) {
            var input = Fixtures.snapshot(limit,Set.of(),5);
            assertEquals(input,codec.readSnapshot(mapper.valueToTree(input)));
        }
    }
    @Test void rejectsDuplicateKeysAndTrailingJson() {
        for (String malformed : List.of("{} {}","{\"name\":\"A\",\"name\":\"B\"}","null","[1]")) {
            assertThrows(InvalidInputException.class,() -> codec.readBody(malformed.getBytes(StandardCharsets.UTF_8)));
        }
    }
    @Test void roundTripsMessagesAndRevalidatesReportAgainstSnapshot() {
        var snapshot = Fixtures.snapshot(3000,Set.of(),3);
        var request = new AnalysisRequested(UUID.randomUUID(),snapshot);
        assertEquals(request,codec.readRequest(codec.readBody(codec.writeRequest(request))));
        var result = AnalysisReport.builder(snapshot).entries(Fixtures.resolved(snapshot,1000,1000,1000)).outcome(AnalysisOutcome.FITS).build();
        var encoded = codec.readBody(codec.writeEvent(AnalysisEvent.completed(request.reportId(),result)));
        assertEquals(3000,codec.readEvent(encoded,snapshot).result().knownRuntimeMs());
        ((ObjectNode)encoded.path("result")).put("knownRuntimeMs",2999);
        assertThrows(IllegalArgumentException.class,() -> codec.readEvent(encoded,snapshot));
    }
    @Test void requiresCorrelationAndOnlyRecoversSafeIds() {
        var request = new AnalysisRequested(UUID.randomUUID(),Fixtures.snapshot(1000,Set.of(),3));
        byte[] bytes = codec.writeRequest(request);
        var node = codec.readBody(bytes);
        assertEquals(request.reportId(),codec.correlatedId(node,request.reportId().toString(),"application/json"));
        assertThrows(InvalidInputException.class,() -> codec.correlatedId(node,UUID.randomUUID().toString(),"application/json"));
        assertThrows(InvalidInputException.class,() -> codec.correlatedId(node,request.reportId().toString(),"text/plain"));
        assertTrue(codec.recoverId(bytes,UUID.randomUUID().toString()).isEmpty());
        assertEquals(request.reportId(),codec.recoverId(bytes,request.reportId().toString()).orElseThrow());
    }

    @Test void roundTripsEstimateProvenanceAndRejectsInvalidFlags() {
        var snapshot = Fixtures.snapshot(3000,Set.of(),3);
        var facade = new com.setlistlab.analysis.SetlistAnalysisFacade(
                new com.setlistlab.musicbrainz.CachingTrackCatalogProxy((t,a) -> com.setlistlab.musicbrainz.CatalogResolution.estimated(1000)),
                new com.setlistlab.analysis.ExhaustiveCutSelectionStrategy());
        var report = facade.analyze(snapshot);
        var event = codec.readBody(codec.writeEvent(AnalysisEvent.completed(UUID.randomUUID(),report)));
        assertTrue(codec.readEvent(event,snapshot).result().entries().stream().allMatch(TrackResolution::multipleMatchEstimate));
        var entry = (ObjectNode)event.path("result").path("entries").get(0);
        entry.put("multipleMatchEstimate","true");
        assertThrows(InvalidInputException.class,() -> codec.readEvent(event,snapshot));
        entry.remove("multipleMatchEstimate");
        assertFalse(codec.readEvent(event,snapshot).result().entries().get(0).multipleMatchEstimate());
        assertThrows(IllegalArgumentException.class,() -> new TrackResolution(snapshot.entries().get(0).entryId(),
                ResolutionStatus.UNRESOLVED,null,UnresolvedReason.AMBIGUOUS,true));
        assertThrows(IllegalArgumentException.class,() -> new com.setlistlab.musicbrainz.CatalogResolution(
                ResolutionStatus.UNRESOLVED,null,UnresolvedReason.AMBIGUOUS,true));
    }
}
