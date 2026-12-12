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
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Adapter: MusicBrainz HTTP/JSON never leaks into the analysis workflow. */
public final class MusicBrainzAdapter implements TrackCatalog {
    private static final URI RECORDINGS = URI.create("https://musicbrainz.org/ws/2/recording/");
    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final RequestRateLimiter WORKER_LIMITER = new RequestRateLimiter();
    private final HttpClient client;
    private final ObjectMapper mapper;
    private final URI endpoint;
    private final String userAgent;
    private final RequestRateLimiter limiter;

    public MusicBrainzAdapter(String contact) {
        this(HttpClient.newBuilder().connectTimeout(TIMEOUT).followRedirects(HttpClient.Redirect.NEVER).build(),
                new ObjectMapper(), RECORDINGS, contact, WORKER_LIMITER);
    }

    MusicBrainzAdapter(HttpClient client, ObjectMapper mapper, URI endpoint, String contact,
                       RequestRateLimiter limiter) {
        this.client = Objects.requireNonNull(client);
        this.mapper = Objects.requireNonNull(mapper);
        this.endpoint = Objects.requireNonNull(endpoint);
        this.limiter = Objects.requireNonNull(limiter);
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
        HttpRequest request = HttpRequest.newBuilder(uri).timeout(TIMEOUT)
                .header("Accept", "application/json").header("User-Agent", userAgent).GET().build();
        try {
            limiter.awaitNext();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) return unavailable();
            return parse(response.body(), key);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return unavailable();
        } catch (IOException | IllegalArgumentException malformedOrUnavailable) {
            return unavailable();
        }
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
        JsonNode match = null;
        for (JsonNode recording : recordings.values()) {
            if (TrackKey.normalize(recording.path("title").textValue()).equals(key.title())
                    && TrackKey.normalize(artistCredit(recording)).equals(key.artist())) {
                if (match != null) return CatalogResolution.unresolved(UnresolvedReason.AMBIGUOUS);
                match = recording;
            }
        }
        if (match == null) return CatalogResolution.unresolved(UnresolvedReason.NO_MATCH);
        JsonNode length = match.path("length");
        if (!length.isIntegralNumber() || !length.canConvertToLong() || length.longValue() <= 0) {
            return CatalogResolution.unresolved(UnresolvedReason.MISSING_DURATION);
        }
        return CatalogResolution.resolved(length.longValue());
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
