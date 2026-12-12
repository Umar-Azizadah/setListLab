package com.setlistlab.analysis;

import com.setlistlab.contracts.AnalysisReport;

/** Safe failure information for the future worker boundary; never exposes upstream text. */
public final class AnalysisException extends RuntimeException {
    private final String code;
    private final AnalysisReport partialResult;

    public AnalysisException(String code, String message, AnalysisReport partialResult, Throwable cause) {
        super(message, cause);
        this.code = code;
        this.partialResult = partialResult;
    }
    public String code() { return code; }
    public AnalysisReport partialResult() { return partialResult; }
}
