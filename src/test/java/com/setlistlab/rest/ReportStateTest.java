package com.setlistlab.rest;

import com.setlistlab.contracts.*;
import com.setlistlab.support.Fixtures;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ReportStateTest {
    private final SetlistSnapshot snapshot = Fixtures.snapshot(3000,Set.of(),3);
    private AnalysisReport result() { return AnalysisReport.builder(snapshot).entries(Fixtures.resolved(snapshot,1000,1000,1000)).outcome(AnalysisOutcome.FITS).build(); }
    @Test void queuedProcessingCompletedIgnoresDuplicatesAndLateFailure() {
        var context = new ReportContext(UUID.randomUUID(),snapshot);
        assertEquals(ReportStatus.QUEUED,context.view().status());
        context.onStarted(); context.onStarted();
        assertEquals(ReportStatus.PROCESSING,context.view().status());
        var first = result(); context.onCompleted(first); context.onCompleted(result()); context.onStarted();
        context.onFailed(ReportError.of("BROKER_UNAVAILABLE"),null);
        assertEquals(ReportStatus.COMPLETED,context.view().status());
        assertSame(first,context.view().result()); assertNull(context.view().error());
    }
    @Test void terminalCanArriveBeforeStartedAndLocalFailureCanWin() {
        var completed = new ReportContext(UUID.randomUUID(),snapshot); completed.onCompleted(result()); completed.onStarted();
        assertEquals(ReportStatus.COMPLETED,completed.view().status());
        var failed = new ReportContext(UUID.randomUUID(),snapshot);
        failed.onFailed(ReportError.of("BROKER_ACCEPTANCE_UNCERTAIN"),null); failed.onCompleted(result()); failed.onStarted();
        assertEquals(ReportStatus.FAILED,failed.view().status()); assertNull(failed.view().result());
    }
    @Test void concurrentCompletionAndFailureProduceOneConsistentTerminalRecord() throws Exception {
        var context = new ReportContext(UUID.randomUUID(),snapshot);
        var start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var complete = executor.submit(() -> { await(start); context.onCompleted(result()); });
            var fail = executor.submit(() -> { await(start); context.onFailed(ReportError.of("ANALYSIS_ERROR"),null); });
            start.countDown(); complete.get(); fail.get();
        }
        var view = context.view();
        if (view.status() == ReportStatus.COMPLETED) { assertNotNull(view.result()); assertNull(view.error()); }
        else { assertEquals(ReportStatus.FAILED,view.status()); assertNull(view.result()); assertNotNull(view.error()); }
    }
    private static void await(CountDownLatch latch) { try { latch.await(); } catch (InterruptedException e) { throw new RuntimeException(e); } }
}
