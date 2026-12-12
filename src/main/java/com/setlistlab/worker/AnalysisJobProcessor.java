package com.setlistlab.worker;

import com.setlistlab.analysis.AnalysisException;
import com.setlistlab.analysis.SetlistAnalysisFacade;
import com.setlistlab.contracts.*;
import org.springframework.stereotype.Component;

/** Invokes one analysis Command and maps its outcome; performs no broker operations. */
@Component
public final class AnalysisJobProcessor {
    private final SetlistAnalysisFacade facade;

    public AnalysisJobProcessor(SetlistAnalysisFacade facade) { this.facade = facade; }

    public AnalysisEvent process(AnalysisRequested request) {
        try {
            var result = new AnalyzeSetlistCommand(request,facade).execute();
            return AnalysisEvent.completed(request.reportId(),result);
        } catch (AnalysisException failure) {
            return AnalysisEvent.failed(request.reportId(),ReportError.of(failure.code()),failure.partialResult());
        } catch (RuntimeException failure) {
            return AnalysisEvent.failed(request.reportId(),ReportError.of("ANALYSIS_ERROR"),null);
        }
    }
}
