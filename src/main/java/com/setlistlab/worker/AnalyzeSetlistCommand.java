package com.setlistlab.worker;

import com.setlistlab.analysis.SetlistAnalysisFacade;
import com.setlistlab.contracts.*;
import java.util.Objects;

/** Concrete Command: immutable request data, independently invoked by the worker. */
public final class AnalyzeSetlistCommand {
    private final AnalysisRequested request;
    private final SetlistAnalysisFacade receiver;
    public AnalyzeSetlistCommand(AnalysisRequested request, SetlistAnalysisFacade receiver) {
        this.request = Objects.requireNonNull(request); this.receiver = Objects.requireNonNull(receiver);
    }
    public AnalysisReport execute() { return receiver.analyze(request.snapshot()); }
}
