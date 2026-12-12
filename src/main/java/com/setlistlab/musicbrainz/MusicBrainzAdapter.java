package com.setlistlab.musicbrainz;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.setlistlab.contracts.UnresolvedReason;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Adapter: MusicBrainz HTTP/JSON never leaks into the analysis workflow. */
public final class MusicBrainzAdapter implements TrackCatalog {
    private static final URI RECORDINGS = URI.create("https://musicbrainz.org/ws/2/recording/");
    private static final Logger log = LoggerFactory.getLogger(MusicBrainzAdapter.class);
    private static final Duration TIMEOUT = Duration.ofSeconds(15);
    private static final int MAX_ATTEMPTS = 3;
    private static final RequestRateLimiter WORKER_LIMITER = new RequestRateLimiter();
    private final HttpClient client;
    private final ObjectMapper mapper;
    private final URI endpoint;
    private final String userAgent;
    private final RequestRateLimiter limiter;
    private final Duration requestTimeout;
    private final Duration retryDelay;

    public MusicBrainzAdapter(String contact) {
        this(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NEVER).build(),
                new ObjectMapper(), RECORDINGS, contact, WORKER_LIMITER);
    }

    MusicBrainzAdapter(HttpClient client, ObjectMapper mapper, URI endpoint, String contact,
                       RequestRateLimiter limiter) {
        this(client,mapper,endpoint,contact,limiter,TIMEOUT,Duration.ofSeconds(2));
    }

    MusicBrainzAdapter(HttpClient client, ObjectMapper mapper, URI endpoint, String contact,
                       RequestRateLimiter limiter, Duration requestTimeout, Duration retryDelay) {
        this.client = Objects.requireNonNull(client);
        this.mapper = Objects.requireNonNull(mapper);
        this.endpoint = Objects.requireNonNull(endpoint);
        this.limiter = Objects.requireNonNull(limiter);
        if (requestTimeout.isNegative() || requestTimeout.isZero() || retryDelay.isNegative()) {
            throw new IllegalArgumentException("Invalid lookup timing");
        }
        this.requestTimeout = requestTimeout;
        this.retryDelay = retryDelay;
        if (contact == null || contact.isBlank() || contact.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("A real MusicBrainz project URL or contact is required");
        }
        userAgent = "SetlistLab/0.1 (" + contact.strip() + ")";
    }

    @Override
    public synchronized CatalogResolution resolve(String title, String artist) {
        TrackKey key = new TrackKey(title, artist);
        String query = "recording:\"" + escape(key.title()) + "\" AND artist:\"" + escape(key.artist()) + "\"";
        URI uri = URI.create(endpoint + "?query=" + URLEncoder.encode(query, StandardCharsets.UTF_8)
                + "&fmt=json&limit=25");
        HttpRequest request = HttpRequest.newBuilder(uri).timeout(requestTimeout)
                .header("Accept", "application/json").header("User-Agent", userAgent).GET().build();
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                limiter.awaitNext();
                HttpResponse<String> response;
                try {
                    response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                } catch (IOException networkFailure) {
                    log.warn("MusicBrainz lookup attempt {}/{} failed: {}",attempt,MAX_ATTEMPTS,
                            networkFailure.getClass().getSimpleName());
                    if (attempt == MAX_ATTEMPTS) return unavailable();
                    pause(retryDelay.multipliedBy(attempt));
                    continue;
                }
                if (response.statusCode() == 200) {
                    try {
                        CatalogResolution result = parse(response.body(), key);
                        if (result.reason() == UnresolvedReason.LOOKUP_UNAVAILABLE) log.warn("MusicBrainz returned invalid recording metadata");
                        return result;
                    } catch (IOException | IllegalArgumentException malformed) {
                        log.warn("MusicBrainz returned malformed recording metadata: {}",malformed.getClass().getSimpleName());
                        return unavailable();
                    }
                }
                log.warn("MusicBrainz lookup attempt {}/{} returned HTTP {}",attempt,MAX_ATTEMPTS,response.statusCode());
                if (attempt == MAX_ATTEMPTS || !retryable(response.statusCode())) return unavailable();
                Duration delay = retryAfter(response.headers().firstValue("Retry-After").orElse(null),
                        retryDelay.multipliedBy(attempt));
                if (delay == null) {
                    log.warn("MusicBrainz requested a wait longer than 30 seconds; stopping this lookup");
                    return unavailable();
                }
                pause(delay);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return unavailable();
            }
        }
        return unavailable();
    }

    private static boolean retryable(int status) {
        return status == 429 || status == 500 || status == 502 || status == 503 || status == 504;
    }

    static Duration retryAfter(String header, Duration fallback) {
        Duration delay = fallback;
        if (header != null) {
            try {
                delay = header.matches("[0-9]+") ? Duration.ofSeconds(Long.parseLong(header))
                        : Duration.between(ZonedDateTime.now(),ZonedDateTime.parse(header,DateTimeFormatter.RFC_1123_DATE_TIME));
                if (delay.isNegative()) delay = Duration.ZERO;
                if (delay.compareTo(fallback) < 0) delay = fallback;
            } catch (RuntimeException invalidHeader) { return header.matches("[0-9]+") ? null : fallback; }
        }
        return delay.compareTo(Duration.ofSeconds(30)) > 0 ? null : delay;
    }

    private static void pause(Duration delay) throws InterruptedException {
        TimeUnit.NANOSECONDS.sleep(delay.toNanos());
    }

    private CatalogResolution parse(String body, TrackKey key) throws IOException {
        JsonNode root = mapper.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(body);
        if (root == null || !root.isObject() || !root.path("count").isIntegralNumber()
                || !root.path("count").canConvertToLong() || root.path("count").longValue() < 0
                || !root.path("recordings").isArray() || root.path("recordings").size() > 25) {
            return unavailable();
        }
        if (root.has("offset")) {
            JsonNode offset = root.path("offset");
            if (!offset.isIntegralNumber() || !offset.canConvertToLong() || offset.longValue() < 0) return unavailable();
            if (offset.longValue() > 0) return CatalogResolution.unresolved(UnresolvedReason.INCOMPLETE_SEARCH);
        }
        Map<UUID, JsonNode> recordings = new LinkedHashMap<>();
        for (JsonNode recording : root.path("recordings")) {
            String id = requiredText(recording, "id");
            UUID mbid = UUID.fromString(id);
            if (!mbid.toString().equalsIgnoreCase(id)) return unavailable();
            requiredText(recording, "title");
            artistCredit(recording);
            recordings.putIfAbsent(mbid, recording);
        }
        if (root.path("count").longValue() > recordings.size()) {
            return CatalogResolution.unresolved(UnresolvedReason.INCOMPLETE_SEARCH);
        }
        if (root.path("count").longValue() < recordings.size()) return unavailable();
        int matches = 0;
        long shortest = Long.MAX_VALUE;
        long longest = 0;
        boolean missingDuration = false;
        for (JsonNode recording : recordings.values()) {
            if (TrackKey.normalize(recording.path("title").textValue()).equals(key.title())
                    && TrackKey.normalize(artistCredit(recording)).equals(key.artist())) {
                matches++;
                JsonNode length = recording.path("length");
                if (!length.isIntegralNumber() || !length.canConvertToLong() || length.longValue() <= 0) {
                    missingDuration = true;
                } else {
                    shortest = Math.min(shortest, length.longValue());
                    longest = Math.max(longest, length.longValue());
                }
            }
        }
        if (matches == 0) return CatalogResolution.unresolved(UnresolvedReason.NO_MATCH);
        if (matches == 1) return missingDuration ? CatalogResolution.unresolved(UnresolvedReason.MISSING_DURATION)
                : CatalogResolution.resolved(longest);
        // Estimate runtime without claiming a unique recording identity. Positive lengths make subtraction safe.
        if (missingDuration || longest - shortest > 2000) return CatalogResolution.unresolved(UnresolvedReason.AMBIGUOUS);
        return CatalogResolution.estimated(longest);
    }

    private static String artistCredit(JsonNode recording) {
        JsonNode credit = recording.path("artist-credit");
        if (!credit.isArray() || credit.isEmpty()) throw new IllegalArgumentException("Missing artist credit");
        StringBuilder joined = new StringBuilder();
        for (JsonNode artist : credit) {
            String name = artist.has("name") ? requiredText(artist, "name") : requiredText(artist.path("artist"), "name");
            joined.append(name);
            if (artist.has("joinphrase")) {
                if (!artist.path("joinphrase").isTextual()) throw new IllegalArgumentException("Invalid join phrase");
                joined.append(artist.path("joinphrase").textValue());
            }
        }
        return joined.toString();
    }

    private static String requiredText(JsonNode object, String field) {
        JsonNode value = object.path(field);
        if (!value.isTextual() || value.textValue().isBlank()) throw new IllegalArgumentException("Missing " + field);
        return value.textValue();
    }

    private static String escape(String value) {
        StringBuilder escaped = new StringBuilder();
        for (char character : value.toCharArray()) {
            if ("+-&|!(){}[]^\"~*?:\\/".indexOf(character) >= 0) escaped.append('\\');
            escaped.append(character);
        }
        return escaped.toString();
    }

    private static CatalogResolution unavailable() {
        return CatalogResolution.unresolved(UnresolvedReason.LOOKUP_UNAVAILABLE);
    }
}
