package com.setlistlab.rest;

import com.setlistlab.contracts.*;
import java.util.Objects;
import java.util.UUID;

public final class ReportContext {
    private final UUID reportId;
    private final SetlistSnapshot snapshot;
    private ReportState state = new QueuedState();
    private AnalysisReport result;
    private ReportError error;

    public ReportContext(UUID reportId, SetlistSnapshot snapshot) {
        this.reportId = Objects.requireNonNull(reportId);
        this.snapshot = Objects.requireNonNull(snapshot);
    }
    public SetlistSnapshot snapshot() { return snapshot; }
    public UUID reportId() { return reportId; }
    public synchronized void onStarted() { state.onStarted(this); }
    public synchronized void onCompleted(AnalysisReport result) {
        if (result == null || result.outcome() == null) throw new IllegalArgumentException("Expected completed result");
        state.onCompleted(this,result);
    }
    public synchronized void onFailed(ReportError error, AnalysisReport partial) {
        Objects.requireNonNull(error);
        if (partial != null && partial.outcome() != null) throw new IllegalArgumentException("Expected failure partial");
        state.onFailed(this,error,partial);
    }
    void transition(ReportState next, AnalysisReport result, ReportError error) {
        this.state = next; this.result = result; this.error = error;
    }
    public synchronized ReportEnvelope view() { return new ReportEnvelope(reportId,snapshot,state.status(),result,error); }
}
