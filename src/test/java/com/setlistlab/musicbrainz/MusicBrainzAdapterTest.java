package com.setlistlab.musicbrainz;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.setlistlab.contracts.*;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

/** Real local HTTP fixtures exercise the actual Java HTTP client and JSON adapter. */
class MusicBrainzAdapterTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private HttpServer server;
    private ExecutorService executor;
    private MusicBrainzAdapter adapter;
    private String responseBody;
    private int responseStatus;
    private long delayMillis;
    private final AtomicInteger requests = new AtomicInteger();
    private final AtomicReference<String> query = new AtomicReference<>();
    private final AtomicReference<String> userAgent = new AtomicReference<>();
    private final AtomicReference<String> accept = new AtomicReference<>();
    private final ConcurrentLinkedQueue<Long> starts = new ConcurrentLinkedQueue<>();
    private final ConcurrentLinkedQueue<Integer> responseStatuses = new ConcurrentLinkedQueue<>();
    private String retryAfter;

    @BeforeEach void startFixture() throws IOException {
        responseBody = "{\"count\":0,\"recordings\":[]}";
        responseStatus = 200;
        server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        executor = Executors.newCachedThreadPool(Thread.ofPlatform().daemon().factory());
        server.setExecutor(executor);
        server.createContext("/recording/",exchange -> {
            requests.incrementAndGet();
            starts.add(System.nanoTime());
            query.set(URLDecoder.decode(exchange.getRequestURI().getRawQuery(),StandardCharsets.UTF_8));
            userAgent.set(exchange.getRequestHeaders().getFirst("User-Agent"));
            accept.set(exchange.getRequestHeaders().getFirst("Accept"));
            try {
                Thread.sleep(delayMillis);
                byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type","application/json");
                if (retryAfter != null) exchange.getResponseHeaders().set("Retry-After",retryAfter);
                Integer nextStatus = responseStatuses.poll();
                exchange.sendResponseHeaders(nextStatus == null ? responseStatus : nextStatus,bytes.length);
                exchange.getResponseBody().write(bytes);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } finally { exchange.close(); }
        });
        server.start();
        adapter = new MusicBrainzAdapter(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build(), mapper,
                URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/recording/"),
                "https://example.test/project",new RequestRateLimiter(Duration.ZERO),Duration.ofSeconds(10),Duration.ZERO);
    }

    @AfterEach void stopFixture() {
        server.stop(0);
        executor.shutdownNow();
    }

    private ObjectNode recording(String title, String artist) {
        ObjectNode node = mapper.createObjectNode();
        node.put("id",UUID.randomUUID().toString()).put("title",title).put("length",123456);
        node.putArray("artist-credit").addObject().put("name",artist);
        return node;
    }
    private void respond(int count, ObjectNode... recordings) {
        ObjectNode body = mapper.createObjectNode().put("count",count);
        var array = body.putArray("recordings");
        for (var recording : recordings) array.add(recording);
        responseBody = body.toString();
    }

    @Test void resolvesExactNormalizedMatchAndMilliseconds() {
        respond(1,recording("CAFÉ  Song","Artist"));
        var result = adapter.resolve(" cafe\u0301\u00a0song "," ARTIST ");
        assertEquals(ResolutionStatus.RESOLVED,result.status());
        assertEquals(123456L,result.durationMs());
        assertNull(result.reason());
    }

    @Test void escapesLuceneThenEncodesQueryAndIdentifiesApplication() {
        adapter.resolve("Rock \"x\" + (mix)","Artist & Co.");
        assertEquals("query=recording:\"rock \\\"x\\\" \\+ \\(mix\\)\" AND artist:\"artist \\& co.\"&fmt=json&limit=25",query.get());
        assertEquals("application/json",accept.get());
        assertEquals("SetlistLab/0.1 (https://example.test/project)",userAgent.get());
    }

    @Test void joinsAllArtistCreditsIncludingJoinPhrases() {
        var track = recording("Song","Alpha");
        ((ObjectNode) track.withArray("artist-credit").get(0)).put("joinphrase"," feat. ");
        track.withArray("artist-credit").addObject().putObject("artist").put("name","Beta");
        respond(1,track);
        assertEquals(ResolutionStatus.RESOLVED,adapter.resolve("Song","Alpha feat. Beta").status());
        assertEquals(UnresolvedReason.NO_MATCH,adapter.resolve("Song","Alpha").reason());
    }

    @Test void distinctMatchesAreAmbiguousEvenWhenOnlyOneHasLength() {
        var missing = recording("Song","Artist"); missing.remove("length");
        respond(2,recording("Song","Artist"),missing);
        assertEquals(UnresolvedReason.AMBIGUOUS,adapter.resolve("Song","Artist").reason());
    }

    @ParameterizedTest @ValueSource(ints={0,273,2000})
    void closeExactMatchesUseLongestDurationRegardlessOfRankingOrOrder(int spread) {
        var shorter = recording("Song","Artist").put("length",192727).put("score",100);
        var longer = recording("Song","Artist").put("length",192727 + spread).put("score",99);
        respond(2,shorter,longer);
        var estimate = adapter.resolve("Song","Artist");
        assertEquals(192727L + spread,estimate.durationMs());
        assertTrue(estimate.multipleMatchEstimate());
        respond(2,longer,shorter);
        assertEquals(estimate,adapter.resolve("Song","Artist"));
    }

    @Test void estimatesOnlyWhenEveryExactMatchHasValidCloseDuration() {
        respond(2,recording("Song","Artist").put("length",1000),recording("Song","Artist").put("length",3001));
        assertEquals(UnresolvedReason.AMBIGUOUS,adapter.resolve("Song","Artist").reason());
        respond(3,recording("Song","Artist").put("length",1000),recording("Song","Artist").put("length",2000),
                recording("Song","Artist").put("length",3001));
        assertEquals(UnresolvedReason.AMBIGUOUS,adapter.resolve("Song","Artist").reason());
        respond(2,recording("Song","Artist").put("length",Long.MAX_VALUE),recording("Song","Artist").put("length",1));
        assertEquals(UnresolvedReason.AMBIGUOUS,adapter.resolve("Song","Artist").reason());
    }

    @ParameterizedTest @ValueSource(strings={"null","0","-1","1.5","9223372036854775808","\"123\"","missing"})
    void invalidLengthInAnyExactMatchPreventsEstimate(String length) throws Exception {
        var invalid = recording("Song","Artist");
        if (length.equals("missing")) invalid.remove("length"); else invalid.set("length",mapper.readTree(length));
        respond(2,recording("Song","Artist"),invalid);
        var result = adapter.resolve("Song","Artist");
        assertEquals(UnresolvedReason.AMBIGUOUS,result.reason());
        assertFalse(result.multipleMatchEstimate());
    }

    @Test void nonExactVersionsDoNotAffectEstimateAndIncompleteResultsNeverEstimate() {
        var first = recording("Song","Artist").put("length",1000);
        var second = recording("Song","Artist").put("length",2000);
        respond(3,first,second,recording("Song (live)","Artist").put("length",999999));
        assertEquals(2000L,adapter.resolve("Song","Artist").durationMs());
        respond(4,first,second);
        assertEquals(UnresolvedReason.INCOMPLETE_SEARCH,adapter.resolve("Song","Artist").reason());
        respond(1,first,first.deepCopy());
        assertFalse(adapter.resolve("Song","Artist").multipleMatchEstimate());
    }

    @Test void deduplicatesMbidButDoesNotMergeDifferentVersions() {
        var track = recording("Song","Artist");
        respond(1,track,track.deepCopy());
        assertEquals(ResolutionStatus.RESOLVED,adapter.resolve("Song","Artist").status());
        respond(1,recording("Song (live)","Artist"));
        assertEquals(UnresolvedReason.NO_MATCH,adapter.resolve("Song","Artist").reason());
    }

    @Test void incompleteSearchNeverProvesUniqueness() {
        respond(26,recording("Song","Artist"));
        assertEquals(UnresolvedReason.INCOMPLETE_SEARCH,adapter.resolve("Song","Artist").reason());
    }

    @Test void offsetAndInconsistentCountCannotProduceFalseUniqueMatch() throws Exception {
        respond(1,recording("Song","Artist"));
        ObjectNode body = (ObjectNode) mapper.readTree(responseBody);
        body.put("offset",1);
        responseBody = body.toString();
        assertEquals(UnresolvedReason.INCOMPLETE_SEARCH,adapter.resolve("Song","Artist").reason());
        body.put("offset",0).put("count",0);
        responseBody = body.toString();
        assertEquals(UnresolvedReason.LOOKUP_UNAVAILABLE,adapter.resolve("Song","Artist").reason());
    }

    @ParameterizedTest @ValueSource(strings={"null","0","-1","1.5","9223372036854775808","\"123\"","missing"})
    void missingOrInvalidLengthStaysUnresolved(String length) throws Exception {
        var track = recording("Song","Artist");
        if (length.equals("missing")) track.remove("length"); else track.set("length",mapper.readTree(length));
        respond(1,track);
        var result = adapter.resolve("Song","Artist");
        assertEquals(UnresolvedReason.MISSING_DURATION,result.reason());
        assertNull(result.durationMs());
    }

    @ParameterizedTest @ValueSource(strings={"not json","null","[]","{}","{\"count\":\"1\",\"recordings\":[]}","{\"count\":-1,\"recordings\":[]}","{\"count\":0,\"recordings\":[]} {}"})
    void malformedResponseIsUnavailable(String body) {
        responseBody = body;
        assertEquals(UnresolvedReason.LOOKUP_UNAVAILABLE,adapter.resolve("Song","Artist").reason());
        assertEquals(1,requests.get());
    }

    @Test void malformedIdentityOrCreditIsNotAUsableMatch() {
        var track = recording("Song","Artist").put("id","not-a-uuid");
        respond(1,track);
        assertEquals(UnresolvedReason.LOOKUP_UNAVAILABLE,adapter.resolve("Song","Artist").reason());
        track = recording("Song","Artist"); track.remove("artist-credit"); respond(1,track);
        assertEquals(UnresolvedReason.LOOKUP_UNAVAILABLE,adapter.resolve("Song","Artist").reason());
    }

    @ParameterizedTest @ValueSource(ints={301,400,401,403,404})
    void unsuccessfulHttpDoesNotRetry(int status) {
        responseStatus = status;
        assertEquals(UnresolvedReason.LOOKUP_UNAVAILABLE,adapter.resolve("Song","Artist").reason());
        assertEquals(1,requests.get());
    }

    @ParameterizedTest @ValueSource(ints={429,500,502,503,504})
    void transientHttpStopsAfterThreeAttempts(int status) {
        responseStatus = status;
        assertEquals(UnresolvedReason.LOOKUP_UNAVAILABLE,adapter.resolve("Song","Artist").reason());
        assertEquals(3,requests.get());
    }

    @Test void recoversAfterTransientResponsesWithoutChangingMatching() {
        respond(1,recording("Song","Artist"));
        responseStatuses.addAll(java.util.List.of(503,429,200));
        assertEquals(123456L,adapter.resolve("Song","Artist").durationMs());
        assertEquals(3,requests.get());
    }

    @Test void respectsRetryAfterAndDoesNotRetryEarlierThanRequested() {
        retryAfter = "1";
        responseStatuses.addAll(java.util.List.of(503,200));
        respond(1,recording("Song","Artist"));
        long started = System.nanoTime();
        assertEquals(123456L,adapter.resolve("Song","Artist").durationMs());
        assertEquals(2,requests.get());
        assertTrue(Duration.ofNanos(System.nanoTime()-started).toMillis() >= 1000);
    }

    @Test void excessiveRetryAfterStopsInsteadOfIgnoringServerRequest() {
        retryAfter = "31"; responseStatus = 503;
        assertEquals(UnresolvedReason.LOOKUP_UNAVAILABLE,adapter.resolve("Song","Artist").reason());
        assertEquals(1,requests.get());
    }

    @Test void retryAfterHandlesDatesInvalidAndOverflowValues() {
        assertEquals(Duration.ofSeconds(2),MusicBrainzAdapter.retryAfter("nonsense",Duration.ofSeconds(2)));
        assertEquals(Duration.ofSeconds(2),MusicBrainzAdapter.retryAfter("0",Duration.ofSeconds(2)));
        assertNull(MusicBrainzAdapter.retryAfter("999999999999999999999999",Duration.ofSeconds(2)));
        String date = java.time.ZonedDateTime.now(java.time.ZoneOffset.UTC).plusSeconds(10)
                .format(java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME);
        Duration wait = MusicBrainzAdapter.retryAfter(date,Duration.ofSeconds(2));
        assertTrue(wait.compareTo(Duration.ofSeconds(8)) >= 0 && wait.compareTo(Duration.ofSeconds(10)) <= 0);
    }

    @Test void networkTimeoutsAreBoundedAndRetried() {
        adapter = new MusicBrainzAdapter(HttpClient.newHttpClient(),mapper,
                URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/recording/"),
                "https://example.test/project",new RequestRateLimiter(Duration.ZERO),Duration.ofMillis(200),Duration.ZERO);
        delayMillis = 1000;
        assertEquals(UnresolvedReason.LOOKUP_UNAVAILABLE,adapter.resolve("Song","Artist").reason());
        assertEquals(3,requests.get());
    }

    @Test void preservesInterruptWithoutPretendingItResolved() {
        Thread.currentThread().interrupt();
        try {
            assertEquals(UnresolvedReason.LOOKUP_UNAVAILABLE,adapter.resolve("Song","Artist").reason());
            assertTrue(Thread.currentThread().isInterrupted());
        } finally { Thread.interrupted(); }
    }

    @Test void productionLimiterSpacesStartsEvenAfterFailure() throws Exception {
        var limiter = new RequestRateLimiter();
        adapter = new MusicBrainzAdapter(HttpClient.newHttpClient(),mapper,
                URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/recording/"),
                "https://example.test/project",limiter,Duration.ofSeconds(10),Duration.ZERO);
        responseStatuses.addAll(java.util.List.of(503,200,200));
        adapter.resolve("First","Artist");
        adapter.resolve("Second","Artist");
        assertEquals(3,requests.get());
        var requestStarts = starts.stream().toList();
        // Arrival times can differ slightly from client starts; the direct limiter check below is exact.
        assertTrue(Duration.ofNanos(requestStarts.get(1)-requestStarts.get(0)).toMillis() >= 1050);
        assertTrue(Duration.ofNanos(requestStarts.get(2)-requestStarts.get(1)).toMillis() >= 1050);
        limiter.awaitNext();
        long start = System.nanoTime();
        limiter.awaitNext();
        assertTrue(System.nanoTime()-start >= Duration.ofMillis(1100).toNanos());
    }
}
