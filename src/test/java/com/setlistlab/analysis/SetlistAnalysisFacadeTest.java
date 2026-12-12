package com.setlistlab.analysis;

import com.setlistlab.contracts.*;
import com.setlistlab.musicbrainz.*;
import com.setlistlab.support.Fixtures;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SetlistAnalysisFacadeTest {
    private final SetlistSnapshot snapshot = Fixtures.snapshot(2500, Set.of(), 3);

    @Test void resolvesThenBuildsExactReportWithoutMutatingInput() {
        var report = new SetlistAnalysisFacade((title, artist) -> CatalogResolution.resolved(1000),
                new ExhaustiveCutSelectionStrategy()).analyze(snapshot);
        assertEquals(AnalysisOutcome.CUTS_SUGGESTED, report.outcome());
        assertEquals(3000, report.knownRuntimeMs());
        assertEquals(2000L, report.resultingRuntimeMs());
        assertEquals(snapshot.entries().get(0).entryId(), report.removalEntryIds().get(0));
        assertEquals(3, snapshot.entries().size());
    }

    @Test void attachesDistinctEntryIdentityToCachedDuplicateSongs() {
        var entries = snapshot.entries().stream().map(e -> new SetlistEntry(e.entryId(), "Same song", "Same artist", e.locked())).toList();
        var duplicate = new SetlistSnapshot("Duplicates",2500,entries);
        AtomicInteger calls = new AtomicInteger();
        TrackCatalog catalog = new CachingTrackCatalogProxy((t,a) -> { calls.incrementAndGet(); return CatalogResolution.resolved(1000); });
        var report = new SetlistAnalysisFacade(catalog,new ExhaustiveCutSelectionStrategy()).analyze(duplicate);
        assertEquals(1,calls.get());
        assertEquals(entries.stream().map(SetlistEntry::entryId).toList(),report.entries().stream().map(TrackResolution::entryId).toList());
    }

    @Test void partialRuntimeNeverInvokesCutStrategy() {
        AtomicInteger calls = new AtomicInteger();
        TrackCatalog catalog = (t,a) -> calls.getAndIncrement() == 0 ? CatalogResolution.resolved(1000)
                : CatalogResolution.unresolved(UnresolvedReason.AMBIGUOUS);
        var report = new SetlistAnalysisFacade(catalog,(s,r) -> { throw new AssertionError("No partial optimization"); }).analyze(snapshot);
        assertEquals(3,calls.get());
        assertEquals(1000,report.knownRuntimeMs());
        assertEquals(AnalysisOutcome.UNRESOLVED_TRACKS,report.outcome());
        assertTrue(report.removalEntryIds().isEmpty());
    }

    @Test void allOperationalFailuresProduceSafeOutageWithPartialInformation() {
        var facade = new SetlistAnalysisFacade((t,a) -> CatalogResolution.unresolved(UnresolvedReason.LOOKUP_UNAVAILABLE),new ExhaustiveCutSelectionStrategy());
        var failure = assertThrows(AnalysisException.class, () -> facade.analyze(snapshot));
        assertEquals("LOOKUP_OUTAGE",failure.code());
        assertNull(failure.partialResult().outcome());
        assertEquals(0,failure.partialResult().knownRuntimeMs());
        assertEquals(3,failure.partialResult().entries().size());
    }

    @Test void validNoMatchIsMetadataResponseNotTotalOutage() {
        AtomicInteger calls = new AtomicInteger();
        var facade = new SetlistAnalysisFacade((t,a) -> CatalogResolution.unresolved(calls.getAndIncrement() == 0
                ? UnresolvedReason.NO_MATCH : UnresolvedReason.LOOKUP_UNAVAILABLE),new ExhaustiveCutSelectionStrategy());
        assertEquals(AnalysisOutcome.UNRESOLVED_TRACKS,facade.analyze(snapshot).outcome());
        assertEquals(3,calls.get());
    }

    @Test void unexpectedFailurePreservesSafeAvailableEntries() {
        AtomicInteger calls = new AtomicInteger();
        var facade = new SetlistAnalysisFacade((t,a) -> {
            if (calls.getAndIncrement() == 0) return CatalogResolution.resolved(1000);
            throw new IllegalStateException("sensitive internal diagnostic");
        },new ExhaustiveCutSelectionStrategy());
        var failure = assertThrows(AnalysisException.class, () -> facade.analyze(snapshot));
        assertEquals("ANALYSIS_ERROR",failure.code());
        assertFalse(failure.getMessage().contains("sensitive"));
        assertEquals(1000,failure.partialResult().knownRuntimeMs());
        assertEquals(3,failure.partialResult().entries().size());
    }

    @Test void runtimeOverflowFailsWithoutWrappingOrLosingPreviouslySafeData() {
        var facade = new SetlistAnalysisFacade((t,a) -> CatalogResolution.resolved(Long.MAX_VALUE),new ExhaustiveCutSelectionStrategy());
        var failure = assertThrows(AnalysisException.class, () -> facade.analyze(snapshot));
        assertEquals("ANALYSIS_ERROR",failure.code());
        assertEquals(Long.MAX_VALUE,failure.partialResult().knownRuntimeMs());
        assertNull(failure.partialResult().outcome());
    }
}
