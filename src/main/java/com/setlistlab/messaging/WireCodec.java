package com.setlistlab.messaging;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.setlistlab.contracts.*;
import java.io.IOException;
import java.util.*;

/** Explicit token checks avoid JSON number/string/boolean coercion at both boundaries. */
public final class WireCodec {
    private final ObjectMapper mapper = new ObjectMapper()
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    public JsonNode readBody(byte[] bytes) {
        try {
            JsonNode value = mapper.readTree(bytes);
            if (value == null || !value.isObject()) throw invalid("body","Expected a JSON object.");
            return value;
        } catch (IOException malformed) { throw invalid("body","Expected one valid JSON object."); }
    }

    public SetlistSnapshot readSnapshot(JsonNode node) {
        fields(node,Set.of("name","timeLimitMs","entries"));
        String name = text(node,"name");
        long limit = integer(node,"timeLimitMs");
        if (limit < 1 || limit > 86_400_000) throw invalid("timeLimitMs","Use 1 through 86400000 milliseconds.");
        JsonNode entries = node.path("entries");
        if (!entries.isArray() || entries.size() < 3 || entries.size() > 5) throw invalid("entries","Submit 3–5 tracks.");
        var parsed = new ArrayList<SetlistEntry>();
        var ids = new HashSet<UUID>();
        for (int i=0;i<entries.size();i++) {
            try {
                JsonNode entry = entries.get(i);
                fields(entry,Set.of("entryId","title","artist","locked"));
                UUID id = uuid(entry.path("entryId"),"entryId");
                if (!ids.add(id)) throw invalid("entryId","Entry IDs must be unique.");
                parsed.add(new SetlistEntry(id,text(entry,"title"),text(entry,"artist"),bool(entry,"locked")));
            } catch (InvalidInputException error) {
                String prefix = "entries[" + i + "].";
                throw new InvalidInputException(error.fieldErrors().stream()
                        .map(e -> new FieldError(prefix + e.field(),e.message())).toList());
            }
        }
        return new SetlistSnapshot(name,limit,parsed);
    }

    public AnalysisRequested readRequest(JsonNode node) {
        fields(node,Set.of("messageType","reportId","snapshot"));
        if (!"AnalysisRequested".equals(node.path("messageType").asText())) throw invalid("messageType","Expected AnalysisRequested.");
        return new AnalysisRequested(uuid(node.path("reportId"),"reportId"),readSnapshot(node.path("snapshot")));
    }

    public UUID correlatedId(JsonNode node, String correlationId, String contentType) {
        UUID id = uuid(node.path("reportId"),"reportId");
        if (!id.toString().equals(correlationId) || !"application/json".equals(contentType)) {
            throw invalid("reportId","JSON identity and AMQP correlation must agree.");
        }
        return id;
    }

    public Optional<UUID> recoverId(byte[] body, String correlationId) {
        try {
            UUID id = uuid(readBody(body).path("reportId"),"reportId");
            return id.toString().equals(correlationId) ? Optional.of(id) : Optional.empty();
        } catch (IllegalArgumentException malformed) { return Optional.empty(); }
    }

    public String eventType(JsonNode node) {
        String type = node.path("messageType").asText();
        Set<String> allowed = switch (type) {
            case "AnalysisStarted" -> Set.of("messageType","reportId");
            case "AnalysisCompleted" -> Set.of("messageType","reportId","result");
            case "AnalysisFailed" -> Set.of("messageType","reportId","result","error");
            default -> throw invalid("messageType","Unknown event type.");
        };
        fields(node,allowed);
        return type;
    }

    public AnalysisEvent readEvent(JsonNode node, SetlistSnapshot snapshot) {
        String type = eventType(node);
        UUID id = uuid(node.path("reportId"),"reportId");
        return switch (type) {
            case "AnalysisStarted" -> AnalysisEvent.started(id);
            case "AnalysisCompleted" -> AnalysisEvent.completed(id,readReport(node.path("result"),snapshot,false));
            case "AnalysisFailed" -> {
                JsonNode error = node.path("error");
                fields(error,Set.of("code","message"));
                text(error,"message");
                ReportError safe = ReportError.of(text(error,"code"));
                if (!node.has("result")) throw invalid("result","A nullable partial result is required.");
                yield AnalysisEvent.failed(id,safe,node.path("result").isNull() ? null : readReport(node.path("result"),snapshot,true));
            }
            default -> throw new IllegalArgumentException("Unknown event");
        };
    }

    private AnalysisReport readReport(JsonNode node, SetlistSnapshot snapshot, boolean failed) {
        fields(node,Set.of("entries","knownRuntimeMs","runtimeComplete","outcome","removalEntryIds","resultingRuntimeMs"));
        if (!node.path("entries").isArray() || !node.path("removalEntryIds").isArray()) throw invalid("result","Expected resolution and removal arrays.");
        var resolutions = new ArrayList<TrackResolution>();
        for (JsonNode entry : node.path("entries")) {
            fields(entry,entry.has("multipleMatchEstimate")
                    ? Set.of("entryId","status","durationMs","reason","multipleMatchEstimate")
                    : Set.of("entryId","status","durationMs","reason"));
            resolutions.add(new TrackResolution(uuid(entry.path("entryId"),"entryId"),
                    ResolutionStatus.valueOf(text(entry,"status")),nullableInteger(entry,"durationMs"),
                    nullableEnum(entry,"reason",UnresolvedReason.class),
                    entry.has("multipleMatchEstimate") && bool(entry,"multipleMatchEstimate")));
        }
        var removals = new ArrayList<UUID>();
        for (JsonNode id : node.path("removalEntryIds")) removals.add(uuid(id,"removalEntryIds"));
        AnalysisOutcome outcome = nullableEnum(node,"outcome",AnalysisOutcome.class);
        var builder = AnalysisReport.builder(snapshot).entries(resolutions)
                .totals(integer(node,"knownRuntimeMs"),bool(node,"runtimeComplete"))
                .outcome(outcome).removalEntryIds(removals).resultingRuntimeMs(nullableInteger(node,"resultingRuntimeMs"));
        if (failed) builder.partialFailure();
        return builder.build();
    }

    public byte[] writeRequest(AnalysisRequested request) {
        ObjectNode node = mapper.createObjectNode().put("messageType","AnalysisRequested")
                .put("reportId",request.reportId().toString());
        node.set("snapshot",mapper.valueToTree(request.snapshot()));
        return write(node);
    }

    public byte[] writeEvent(AnalysisEvent event) {
        ObjectNode node = mapper.createObjectNode().put("messageType",event.messageType())
                .put("reportId",event.reportId().toString());
        if (!event.messageType().equals("AnalysisStarted")) node.set("result",mapper.valueToTree(event.result()));
        if (event.error() != null) node.set("error",mapper.valueToTree(event.error()));
        return write(node);
    }

    private byte[] write(JsonNode node) {
        try { return mapper.writeValueAsBytes(node); }
        catch (IOException impossible) { throw new IllegalStateException("Unable to serialize message",impossible); }
    }

    public static UUID uuid(JsonNode node, String field) {
        if (!node.isTextual() || !node.textValue().matches("[a-fA-F0-9]{8}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{4}-[a-fA-F0-9]{12}")) {
            throw invalid(field,"Expected a UUID string.");
        }
        return UUID.fromString(node.textValue());
    }
    private static void fields(JsonNode node, Set<String> required) {
        if (!node.isObject()) throw invalid("body","Expected an object.");
        node.fieldNames().forEachRemaining(field -> {
            if (!required.contains(field)) throw invalid(field,"Unknown field.");
        });
        for (String field : required) if (!node.has(field)) throw invalid(field,"Required field.");
    }
    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (!value.isTextual()) throw invalid(field,"Expected text.");
        String text = value.textValue().strip();
        if (text.isBlank() || text.codePointCount(0,text.length()) > 200) throw invalid(field,"Use 1–200 characters.");
        return text;
    }
    private static long integer(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (!value.isIntegralNumber() || !value.canConvertToLong()) throw invalid(field,"Expected an integer.");
        return value.longValue();
    }
    private static Long nullableInteger(JsonNode node, String field) {
        if (!node.has(field)) throw invalid(field,"Required field.");
        return node.path(field).isNull() ? null : integer(node,field);
    }
    private static boolean bool(JsonNode node, String field) {
        if (!node.path(field).isBoolean()) throw invalid(field,"Expected a boolean.");
        return node.path(field).booleanValue();
    }
    private static <T extends Enum<T>> T nullableEnum(JsonNode node, String field, Class<T> type) {
        if (!node.has(field)) throw invalid(field,"Required field.");
        return node.path(field).isNull() ? null : Enum.valueOf(type,text(node,field));
    }
    private static InvalidInputException invalid(String field, String message) { return new InvalidInputException(field,message); }
}
