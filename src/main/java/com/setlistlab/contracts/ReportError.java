package com.setlistlab.contracts;

public record ReportError(String code, String message) {
    public ReportError {
        // Only canonical safe messages cross the REST/broker boundary.
        message = switch (code) {
            case "BROKER_UNAVAILABLE" -> "The broker could not accept this request. Analyze again when it is available.";
            case "BROKER_ACCEPTANCE_UNCERTAIN" -> "Broker acceptance is uncertain. Resubmitting may duplicate work.";
            case "LOOKUP_OUTAGE" -> "Recording metadata is temporarily unavailable. Analyze again later.";
            case "INVALID_MESSAGE" -> "The analysis message was invalid. Submit a new analysis.";
            case "ANALYSIS_ERROR" -> "The analysis could not be completed. Submit a new analysis.";
            default -> throw new IllegalArgumentException("Unknown error code");
        };
    }
    public static ReportError of(String code) { return new ReportError(code, null); }
}
