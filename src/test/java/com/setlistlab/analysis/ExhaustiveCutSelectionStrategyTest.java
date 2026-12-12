package com.setlistlab.analysis;

import com.setlistlab.contracts.*;
import com.setlistlab.support.Fixtures;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import static org.junit.jupiter.api.Assertions.*;

class ExhaustiveCutSelectionStrategyTest {
    private final CutSelectionStrategy strategy = new ExhaustiveCutSelectionStrategy();

    static Stream<Arguments> scenarios() {
        return Stream.of(
                Arguments.of("already fits", 780000L, new long[]{240000,240000,240000}, List.of(), null, AnalysisOutcome.FITS),
                Arguments.of("exact fit", 780000L, new long[]{260000,260000,260000}, List.of(), null, AnalysisOutcome.FITS),
                Arguments.of("fewest cuts before closeness", 360000L, new long[]{360000,180000,120000}, List.of(0), 300000L, AnalysisOutcome.CUTS_SUGGESTED),
                Arguments.of("closest runtime", 600000L, new long[]{360000,240000,180000}, List.of(2), 600000L, AnalysisOutcome.CUTS_SUGGESTED),
                Arguments.of("single tie", 480000L, new long[]{240000,240000,240000}, List.of(0), 480000L, AnalysisOutcome.CUTS_SUGGESTED),
                Arguments.of("multiple tie", 720000L, new long[]{240000,240000,240000,240000,240000}, List.of(0,1), 720000L, AnalysisOutcome.CUTS_SUGGESTED),
                Arguments.of("lexical not mask order", 900L, new long[]{100,200,300,400,500}, List.of(0,4), 900L, AnalysisOutcome.CUTS_SUGGESTED),
                Arguments.of("empty retained set", 1L, new long[]{2,3,4}, List.of(0,1,2), 0L, AnalysisOutcome.CUTS_SUGGESTED),
                Arguments.of("one ms over", 2999L, new long[]{1000,1000,1000}, List.of(0), 2000L, AnalysisOutcome.CUTS_SUGGESTED),
                Arguments.of("one ms under", 3001L, new long[]{1000,1000,1000}, List.of(), null, AnalysisOutcome.FITS));
    }

    @ParameterizedTest(name = "{0}") @MethodSource("scenarios")
    void selectsExactOptimum(String name, long limit, long[] durations, List<Integer> removed,
                            Long resultingRuntime, AnalysisOutcome outcome) {
        SetlistSnapshot snapshot = Fixtures.snapshot(limit, Set.of(), durations.length);
        CutSelection result = strategy.select(snapshot, Fixtures.resolved(snapshot, durations));
        assertEquals(outcome, result.outcome());
        assertEquals(removed.stream().map(i -> snapshot.entries().get(i).entryId()).toList(), result.removalEntryIds());
        assertEquals(resultingRuntime, result.resultingRuntimeMs());
    }

    @Test void illustrativeSetPreservesLockedEntries() {
        var snapshot = Fixtures.snapshot(780000, Set.of(0,1,2), 4);
        var result = strategy.select(snapshot, Fixtures.resolved(snapshot, 260000,240000,240000,170000));
        assertEquals(List.of(snapshot.entries().get(3).entryId()), result.removalEntryIds());
        assertEquals(740000L, result.resultingRuntimeMs());
    }

    @Test void lockedRuntimeAboveLimitHasNoSolution() {
        var snapshot = Fixtures.snapshot(480000, Set.of(0,1), 3);
        var result = strategy.select(snapshot, Fixtures.resolved(snapshot, 300000,240000,10000));
        assertEquals(AnalysisOutcome.NO_VALID_SOLUTION, result.outcome());
        assertTrue(result.removalEntryIds().isEmpty());
    }

    @Test void allLockedCanFitButCannotBeCut() {
        var snapshot = Fixtures.snapshot(3000, Set.of(0,1,2), 3);
        assertEquals(AnalysisOutcome.FITS, strategy.select(snapshot, Fixtures.resolved(snapshot, 1000,1000,1000)).outcome());
        assertEquals(AnalysisOutcome.NO_VALID_SOLUTION, strategy.select(snapshot, Fixtures.resolved(snapshot, 1001,1000,1000)).outcome());
    }

    @Test void rejectsUnresolvedForeignAndOverflowingDurations() {
        var snapshot = Fixtures.snapshot(1000, Set.of(), 3);
        var unresolved = List.of(new TrackResolution(snapshot.entries().get(0).entryId(), ResolutionStatus.UNRESOLVED,
                null, UnresolvedReason.NO_MATCH));
        assertThrows(IllegalArgumentException.class, () -> strategy.select(snapshot, unresolved));
        var reversed = Fixtures.resolved(snapshot, 1000,1000,1000).reversed();
        assertThrows(IllegalArgumentException.class, () -> strategy.select(snapshot, reversed));
        assertThrows(ArithmeticException.class, () -> strategy.select(snapshot, Fixtures.resolved(snapshot, Long.MAX_VALUE,1,1)));
    }
}
