package com.setlistlab.contracts;

import java.util.Objects;
import java.util.UUID;

public record TrackResolution(UUID entryId, ResolutionStatus status, Long durationMs,
                              UnresolvedReason reason, boolean multipleMatchEstimate) {
    public TrackResolution(UUID entryId, ResolutionStatus status, Long durationMs, UnresolvedReason reason) {
        this(entryId, status, durationMs, reason, false);
    }
    public TrackResolution {
        Objects.requireNonNull(entryId, "entryId is required");
        Objects.requireNonNull(status, "status is required");
        if (status == ResolutionStatus.RESOLVED) {
            if (durationMs == null || durationMs <= 0 || reason != null) {
                throw new IllegalArgumentException("Resolved entries require a positive duration and no reason");
            }
        } else if (durationMs != null || reason == null || multipleMatchEstimate) {
            throw new IllegalArgumentException("Unresolved entries require a reason and no duration");
        }
    }
}
