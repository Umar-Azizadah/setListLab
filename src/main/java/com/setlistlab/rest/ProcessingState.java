package com.setlistlab.rest;

import com.setlistlab.contracts.*;

public final class ProcessingState implements ReportState {
    public ReportStatus status() { return ReportStatus.PROCESSING; }
    public void onCompleted(ReportContext context, AnalysisReport result) { context.transition(new CompletedState(),result,null); }
    public void onFailed(ReportContext context, ReportError error, AnalysisReport partial) { context.transition(new FailedState(),partial,error); }
}
