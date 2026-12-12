package com.setlistlab.analysis;

import com.setlistlab.contracts.*;
import java.util.ArrayList;
import java.util.List;

/** Exact search is at most 32 subsets; no greedy approximations are necessary. */
public final class ExhaustiveCutSelectionStrategy implements CutSelectionStrategy {
    @Override
    public CutSelection select(SetlistSnapshot snapshot, List<TrackResolution> resolutions) {
        if (resolutions.size() != snapshot.entries().size()) {
            throw new IllegalArgumentException("All entries must be resolved");
        }
        long total = 0;
        long locked = 0;
        for (int i = 0; i < resolutions.size(); i++) {
            TrackResolution resolution = resolutions.get(i);
            SetlistEntry entry = snapshot.entries().get(i);
            if (!entry.entryId().equals(resolution.entryId()) || resolution.status() != ResolutionStatus.RESOLVED) {
                throw new IllegalArgumentException("Complete ordered resolutions are required");
            }
            total = Math.addExact(total, resolution.durationMs());
            if (entry.locked()) locked = Math.addExact(locked, resolution.durationMs());
        }
        if (total <= snapshot.timeLimitMs()) return new CutSelection(AnalysisOutcome.FITS, List.of(), null);
        if (locked > snapshot.timeLimitMs()) return new CutSelection(AnalysisOutcome.NO_VALID_SOLUTION, List.of(), null);

        List<Integer> bestPositions = null;
        long bestRetained = -1;
        for (int mask = 1; mask < (1 << resolutions.size()); mask++) {
            var positions = new ArrayList<Integer>();
            long removed = 0;
            boolean touchesLock = false;
            for (int i = 0; i < resolutions.size(); i++) {
                if ((mask & (1 << i)) != 0) {
                    if (snapshot.entries().get(i).locked()) { touchesLock = true; break; }
                    positions.add(i);
                    removed = Math.addExact(removed, resolutions.get(i).durationMs());
                }
            }
            long retained = total - removed;
            if (touchesLock || retained > snapshot.timeLimitMs()) continue;
            if (bestPositions == null || positions.size() < bestPositions.size()
                    || (positions.size() == bestPositions.size() && (retained > bestRetained
                    || (retained == bestRetained && lexicallyEarlier(positions, bestPositions))))) {
                bestPositions = positions;
                bestRetained = retained;
            }
        }
        // Removing every unlocked entry is feasible when the locked sum fits.
        if (bestPositions == null) throw new IllegalStateException("No feasible subset despite fitting locks");
        return new CutSelection(AnalysisOutcome.CUTS_SUGGESTED,
                bestPositions.stream().map(i -> snapshot.entries().get(i).entryId()).toList(), bestRetained);
    }

    private static boolean lexicallyEarlier(List<Integer> left, List<Integer> right) {
        for (int i = 0; i < left.size(); i++) {
            if (!left.get(i).equals(right.get(i))) return left.get(i) < right.get(i);
        }
        return false;
    }
}
