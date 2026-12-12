package com.setlistlab.rest;

import com.setlistlab.contracts.*;

public interface ReportState {
    ReportStatus status();
    default void onStarted(ReportContext context) { }
    default void onCompleted(ReportContext context, AnalysisReport result) { }
    default void onFailed(ReportContext context, ReportError error, AnalysisReport partial) { }
}
