package com.setlistlab.worker;

import com.setlistlab.analysis.*;
import com.setlistlab.contracts.*;
import com.setlistlab.messaging.*;
import com.setlistlab.musicbrainz.*;
import com.setlistlab.support.Fixtures;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** The same outcomes characterized through the original consumer, now tested without AMQP scaffolding. */
class AnalysisJobProcessorTest {
    private final AnalysisRequested request = new AnalysisRequested(UUID.fromString("00000000-0000-0000-0000-000000000006"),
            Fixtures.snapshot(3000,Set.of(),3));

    @Test void successPreservesReportIdAndCompletedPayload() throws Exception {
        var event = process((t,a) -> CatalogResolution.resolved(1000));
        assertEquals("AnalysisCompleted",event.messageType()); assertEquals(request.reportId(),event.reportId());
        assertEquals(AnalysisOutcome.FITS,event.result().outcome()); assertEquals(3000,event.result().knownRuntimeMs());
        assertEquals(request.snapshot().entries().stream().map(SetlistEntry::entryId).toList(),event.result().entries().stream().map(TrackResolution::entryId).toList());
        assertNull(event.error());
    }
    @Test void lookupOutagePreservesSafeFailureAndPartialData() throws Exception {
        var event = process((t,a) -> CatalogResolution.unresolved(UnresolvedReason.LOOKUP_UNAVAILABLE));
        assertEquals("AnalysisFailed",event.messageType()); assertEquals(request.reportId(),event.reportId());
        assertEquals(ReportError.of("LOOKUP_OUTAGE"),event.error());
        assertNull(event.result().outcome()); assertEquals(0,event.result().knownRuntimeMs());
        assertEquals(3,event.result().entries().size());
        assertTrue(event.result().entries().stream().allMatch(r -> r.reason() == UnresolvedReason.LOOKUP_UNAVAILABLE));
    }
    @Test void unexpectedAnalysisFailurePreservesKnownRuntimeWithoutExposingCause() throws Exception {
        var calls = new AtomicInteger();
        var event = process((t,a) -> {
            if (calls.getAndIncrement() == 0) return CatalogResolution.resolved(1000);
            throw new IllegalStateException("sensitive internal diagnostic");
        });
        assertEquals("AnalysisFailed",event.messageType()); assertEquals(request.reportId(),event.reportId());
        assertEquals(ReportError.of("ANALYSIS_ERROR"),event.error()); assertNull(event.result().outcome());
        assertEquals(1000,event.result().knownRuntimeMs());
        assertEquals(request.snapshot().entries().getFirst().entryId(),event.result().entries().getFirst().entryId());
        var json = new String(new WireCodec().writeEvent(event),java.nio.charset.StandardCharsets.UTF_8);
        assertFalse(json.contains("sensitive")); assertFalse(json.contains("cause"));
    }

    private AnalysisEvent process(TrackCatalog catalog) {
        return new AnalysisJobProcessor(new SetlistAnalysisFacade(catalog,new ExhaustiveCutSelectionStrategy())).process(request);
    }
}
