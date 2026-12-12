package com.setlistlab.contracts;

import java.util.Objects;
import java.util.UUID;

public record AnalysisEvent(String messageType, UUID reportId, AnalysisReport result, ReportError error) {
    public AnalysisEvent {
        Objects.requireNonNull(reportId);
        switch (messageType) {
            case "AnalysisStarted" -> {
                if (result != null || error != null) throw new IllegalArgumentException("Started cannot have a result");
            }
            case "AnalysisCompleted" -> {
                if (result == null || result.outcome() == null || error != null) throw new IllegalArgumentException("Invalid completion");
            }
            case "AnalysisFailed" -> {
                if (error == null || (result != null && result.outcome() != null)) throw new IllegalArgumentException("Invalid failure");
            }
            default -> throw new IllegalArgumentException("Unknown event type");
        }
    }
    public static AnalysisEvent started(UUID id) { return new AnalysisEvent("AnalysisStarted",id,null,null); }
    public static AnalysisEvent completed(UUID id, AnalysisReport report) { return new AnalysisEvent("AnalysisCompleted",id,report,null); }
    public static AnalysisEvent failed(UUID id, ReportError error, AnalysisReport partial) { return new AnalysisEvent("AnalysisFailed",id,partial,error); }
}
