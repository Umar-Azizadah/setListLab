package com.setlistlab.rest;

import com.setlistlab.contracts.*;

public final class QueuedState implements ReportState {
    public ReportStatus status() { return ReportStatus.QUEUED; }
    public void onStarted(ReportContext context) { context.transition(new ProcessingState(),null,null); }
    public void onCompleted(ReportContext context, AnalysisReport result) { context.transition(new CompletedState(),result,null); }
    public void onFailed(ReportContext context, ReportError error, AnalysisReport partial) { context.transition(new FailedState(),partial,error); }
}
