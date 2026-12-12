package com.setlistlab.contracts;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Builder is the only construction path; derived totals cannot contradict entries. */
@JsonAutoDetect(fieldVisibility = JsonAutoDetect.Visibility.ANY,
        getterVisibility = JsonAutoDetect.Visibility.NONE, isGetterVisibility = JsonAutoDetect.Visibility.NONE)
public final class AnalysisReport {
    private final List<TrackResolution> entries;
    private final long knownRuntimeMs;
    private final boolean runtimeComplete;
    private final AnalysisOutcome outcome;
    private final List<UUID> removalEntryIds;
    private final Long resultingRuntimeMs;

    private AnalysisReport(Builder builder, long total, boolean complete) {
        entries = List.copyOf(builder.entries);
        knownRuntimeMs = total;
        runtimeComplete = complete;
        outcome = builder.outcome;
        removalEntryIds = List.copyOf(builder.removalEntryIds);
        resultingRuntimeMs = builder.resultingRuntimeMs;
    }

    public List<TrackResolution> entries() { return entries; }
    public long knownRuntimeMs() { return knownRuntimeMs; }
    public boolean runtimeComplete() { return runtimeComplete; }
    public AnalysisOutcome outcome() { return outcome; }
    public List<UUID> removalEntryIds() { return removalEntryIds; }
    public Long resultingRuntimeMs() { return resultingRuntimeMs; }

    public static Builder builder(SetlistSnapshot snapshot) { return new Builder(snapshot); }

    public static final class Builder {
        private final SetlistSnapshot snapshot;
        private List<TrackResolution> entries = List.of();
        private AnalysisOutcome outcome;
        private List<UUID> removalEntryIds = List.of();
        private Long resultingRuntimeMs;
        private boolean partialFailure;
        private Long declaredTotal;
        private Boolean declaredComplete;

        private Builder(SetlistSnapshot snapshot) { this.snapshot = Objects.requireNonNull(snapshot); }
        public Builder entries(List<TrackResolution> values) { entries = List.copyOf(values); return this; }
        public Builder outcome(AnalysisOutcome value) { outcome = value; return this; }
        public Builder removalEntryIds(List<UUID> values) { removalEntryIds = List.copyOf(values); return this; }
        public Builder resultingRuntimeMs(Long value) { resultingRuntimeMs = value; return this; }
        /** Optional wire totals are checked against the derived values, never trusted. */
        public Builder totals(long total, boolean complete) {
            declaredTotal = total; declaredComplete = complete; return this;
        }
        public Builder partialFailure() { partialFailure = true; return this; }

        public AnalysisReport build() {
            require(entries.size() == snapshot.entries().size(), "Resolutions must cover the snapshot");
            long total = 0;
            long lockedTotal = 0;
            boolean complete = true;
            for (int i = 0; i < entries.size(); i++) {
                TrackResolution resolution = entries.get(i);
                SetlistEntry input = snapshot.entries().get(i);
                require(input.entryId().equals(resolution.entryId()), "Resolutions must preserve entry identity/order");
                if (resolution.status() == ResolutionStatus.RESOLVED) {
                    total = Math.addExact(total, resolution.durationMs());
                    if (input.locked()) lockedTotal = Math.addExact(lockedTotal, resolution.durationMs());
                } else complete = false;
            }
            require(declaredTotal == null || declaredTotal == total, "Runtime total is inconsistent");
            require(declaredComplete == null || declaredComplete == complete, "Completeness is inconsistent");
            require(partialFailure ? outcome == null : outcome != null, "Outcome does not match report type");
            if (outcome == AnalysisOutcome.CUTS_SUGGESTED) {
                validateCutSuggestion(total,complete);
            } else {
                validateNonCutOutcome(total,lockedTotal,complete);
            }
            return new AnalysisReport(this, total, complete);
        }

        private void validateCutSuggestion(long total, boolean complete) {
            require(complete && total > snapshot.timeLimitMs(), "Cuts require a fully resolved over-limit set");
            require(!removalEntryIds.isEmpty(), "Cuts cannot be empty");
            var removalSet = new HashSet<>(removalEntryIds);
            require(removalSet.size() == removalEntryIds.size(), "Duplicate removal ID");
            var ordered = new ArrayList<UUID>();
            long removed = 0;
            for (int i = 0; i < snapshot.entries().size(); i++) {
                SetlistEntry input = snapshot.entries().get(i);
                if (removalSet.contains(input.entryId())) {
                    require(!input.locked(), "Locked entries cannot be removed");
                    ordered.add(input.entryId());
                    removed = Math.addExact(removed, entries.get(i).durationMs());
                }
            }
            require(ordered.equals(removalEntryIds), "Removal IDs must belong to snapshot in original order");
            long retained = Math.subtractExact(total, removed);
            require(resultingRuntimeMs != null && resultingRuntimeMs == retained
                    && retained <= snapshot.timeLimitMs(), "Invalid resulting runtime");
        }

        private void validateNonCutOutcome(long total, long lockedTotal, boolean complete) {
            require(removalEntryIds.isEmpty() && resultingRuntimeMs == null, "This report cannot contain cuts");
            if (!partialFailure) {
                switch (outcome) {
                    case FITS -> require(complete && total <= snapshot.timeLimitMs(), "FITS must fit");
                    case UNRESOLVED_TRACKS -> require(!complete, "Partial outcome requires unresolved entries");
                    case NO_VALID_SOLUTION -> require(complete && lockedTotal > snapshot.timeLimitMs(),
                            "Infeasibility requires locked runtime above limit");
                    default -> throw new IllegalArgumentException("Invalid outcome");
                }
            }
        }

        private static void require(boolean condition, String message) {
            if (!condition) throw new IllegalArgumentException(message);
        }
    }
}
