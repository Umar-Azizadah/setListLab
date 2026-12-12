package com.setlistlab.contracts;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.setlistlab.support.Fixtures;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class AnalysisReportTest {
    private final SetlistSnapshot snapshot = Fixtures.snapshot(8000, Set.of(0), 3);
    private final List<TrackResolution> resolutions = Fixtures.resolved(snapshot, 4000,4000,4000);

    private AnalysisReport.Builder cuts() {
        return AnalysisReport.builder(snapshot).entries(resolutions).outcome(AnalysisOutcome.CUTS_SUGGESTED)
                .removalEntryIds(List.of(snapshot.entries().get(2).entryId())).resultingRuntimeMs(8000L);
    }

    @Test void derivesTotalsAndSerializesOnlyWireFields() throws Exception {
        var report = cuts().build();
        assertEquals(12000L, report.knownRuntimeMs());
        assertTrue(report.runtimeComplete());
        assertThrows(UnsupportedOperationException.class, () -> report.entries().clear());
        var json = new ObjectMapper().readTree(new ObjectMapper().writeValueAsString(report));
        assertEquals(6, json.size());
        assertEquals("CUTS_SUGGESTED", json.path("outcome").textValue());
        assertEquals(8000L, json.path("resultingRuntimeMs").longValue());
        assertFalse(json.has("snapshot"));
    }

    @Test void rejectsForeignLockedRepeatedAndUnorderedRemovalIds() {
        assertThrows(IllegalArgumentException.class, () -> cuts().removalEntryIds(List.of(UUID.randomUUID())).build());
        assertThrows(IllegalArgumentException.class, () -> cuts().removalEntryIds(List.of(snapshot.entries().get(0).entryId())).build());
        var id = snapshot.entries().get(2).entryId();
        assertThrows(IllegalArgumentException.class, () -> cuts().removalEntryIds(List.of(id,id)).build());
        assertThrows(IllegalArgumentException.class, () -> cuts().removalEntryIds(List.of(id,snapshot.entries().get(1).entryId()))
                .resultingRuntimeMs(4000L).build());
    }

    @Test void rejectsFalseTotalsCompletenessAndResultingRuntime() {
        assertThrows(IllegalArgumentException.class, () -> cuts().totals(11999,true).build());
        assertThrows(IllegalArgumentException.class, () -> cuts().totals(12000,false).build());
        assertThrows(IllegalArgumentException.class, () -> cuts().resultingRuntimeMs(7999L).build());
        assertThrows(IllegalArgumentException.class, () -> cuts().resultingRuntimeMs(null).build());
        assertThrows(IllegalArgumentException.class, () -> cuts().removalEntryIds(List.of()).build());
    }

    @Test void rejectsMissingOrMisorderedEntryCoverage() {
        assertThrows(IllegalArgumentException.class, () -> cuts().entries(resolutions.subList(0,2)).build());
        assertThrows(IllegalArgumentException.class, () -> cuts().entries(resolutions.reversed()).build());
        assertThrows(IllegalArgumentException.class, () -> cuts().entries(List.of(resolutions.get(0),resolutions.get(0),resolutions.get(2))).build());
    }

    @Test void unresolvedReportsCannotSuggestCutsOrPretendToFit() {
        var partial = new ArrayList<>(resolutions);
        partial.set(1, new TrackResolution(snapshot.entries().get(1).entryId(), ResolutionStatus.UNRESOLVED, null, UnresolvedReason.AMBIGUOUS));
        assertThrows(IllegalArgumentException.class, () -> cuts().entries(partial).build());
        assertThrows(IllegalArgumentException.class, () -> AnalysisReport.builder(snapshot).entries(partial).outcome(AnalysisOutcome.FITS).build());
        var result = AnalysisReport.builder(snapshot).entries(partial).outcome(AnalysisOutcome.UNRESOLVED_TRACKS).build();
        assertEquals(8000, result.knownRuntimeMs());
        assertFalse(result.runtimeComplete());
        assertNull(result.entries().get(1).durationMs());
        assertTrue(result.removalEntryIds().isEmpty());
    }

    @Test void rejectsInvalidOutcomesAndUnmarkedNullOutcome() {
        assertThrows(IllegalArgumentException.class, () -> AnalysisReport.builder(snapshot).entries(resolutions).build());
        assertThrows(IllegalArgumentException.class, () -> AnalysisReport.builder(snapshot).entries(resolutions).outcome(AnalysisOutcome.FITS).build());
        assertThrows(IllegalArgumentException.class, () -> AnalysisReport.builder(snapshot).entries(resolutions).outcome(AnalysisOutcome.NO_VALID_SOLUTION).build());
        assertThrows(IllegalArgumentException.class, () -> AnalysisReport.builder(snapshot).entries(resolutions).outcome(AnalysisOutcome.UNRESOLVED_TRACKS).build());
        assertNull(AnalysisReport.builder(snapshot).entries(resolutions).partialFailure().build().outcome());
        assertThrows(IllegalArgumentException.class, () -> cuts().partialFailure().build());
    }

    @ParameterizedTest @ValueSource(longs = {0,-1})
    void rejectsNonpositiveResolvedDuration(long duration) {
        assertThrows(IllegalArgumentException.class, () -> new TrackResolution(UUID.randomUUID(), ResolutionStatus.RESOLVED, duration, null));
    }

    @Test void consistentRetainedRuntimeStillMustFitTheLimit() {
        var shortLimit = Fixtures.snapshot(1000,Set.of(0),3);
        var error = assertThrows(IllegalArgumentException.class,() -> AnalysisReport.builder(shortLimit)
                .entries(Fixtures.resolved(shortLimit,4000,4000,4000)).outcome(AnalysisOutcome.CUTS_SUGGESTED)
                .removalEntryIds(List.of(shortLimit.entries().get(1).entryId())).resultingRuntimeMs(8000L).build());
        assertEquals("Invalid resulting runtime",error.getMessage());
    }
    @Test void nonCutAndFailureOutcomesRejectAllSuggestionFields() {
        var fitting = Fixtures.snapshot(12000,Set.of(0),3);
        var infeasible = Fixtures.snapshot(1000,Set.of(0),3);
        var partial = new ArrayList<>(resolutions);
        partial.set(1,new TrackResolution(snapshot.entries().get(1).entryId(),ResolutionStatus.UNRESOLVED,null,UnresolvedReason.NO_MATCH));
        List<Supplier<AnalysisReport.Builder>> cases = List.of(
                () -> AnalysisReport.builder(fitting).entries(Fixtures.resolved(fitting,4000,4000,4000)).outcome(AnalysisOutcome.FITS),
                () -> AnalysisReport.builder(infeasible).entries(Fixtures.resolved(infeasible,4000,4000,4000)).outcome(AnalysisOutcome.NO_VALID_SOLUTION),
                () -> AnalysisReport.builder(snapshot).entries(partial).outcome(AnalysisOutcome.UNRESOLVED_TRACKS),
                () -> AnalysisReport.builder(snapshot).entries(partial).partialFailure());
        for (var valid : cases) {
            assertDoesNotThrow(() -> valid.get().build());
            assertThrows(IllegalArgumentException.class,() -> valid.get().removalEntryIds(List.of(snapshot.entries().get(1).entryId())).build());
            assertThrows(IllegalArgumentException.class,() -> valid.get().resultingRuntimeMs(0L).build());
        }
    }
    @Test void lockedRuntimeEqualityIsNotInfeasibility() {
        var equal = Fixtures.snapshot(8000,Set.of(0),3);
        assertThrows(IllegalArgumentException.class,() -> AnalysisReport.builder(equal).entries(Fixtures.resolved(equal,8000,1000,1000))
                .outcome(AnalysisOutcome.NO_VALID_SOLUTION).build());
        var exceeded = Fixtures.snapshot(7999,Set.of(0),3);
        var result = AnalysisReport.builder(exceeded).entries(Fixtures.resolved(exceeded,8000,1000,1000)).outcome(AnalysisOutcome.NO_VALID_SOLUTION).build();
        assertTrue(result.removalEntryIds().isEmpty()); assertNull(result.resultingRuntimeMs());
    }
    @Test void checkedSumOverflowIsNotReplacedByAnOutcomeError() {
        assertThrows(ArithmeticException.class,() -> AnalysisReport.builder(snapshot).entries(Fixtures.resolved(snapshot,Long.MAX_VALUE,1,1))
                .outcome(AnalysisOutcome.FITS).build());
    }
}
