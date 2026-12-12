package com.setlistlab.musicbrainz;

import com.setlistlab.contracts.ResolutionStatus;
import com.setlistlab.contracts.UnresolvedReason;
import java.util.Objects;

/** No entry identity: cached duplicate songs must not share an entry ID. */
public record CatalogResolution(ResolutionStatus status, Long durationMs, UnresolvedReason reason,
                                boolean multipleMatchEstimate) {
    public CatalogResolution(ResolutionStatus status, Long durationMs, UnresolvedReason reason) {
        this(status, durationMs, reason, false);
    }
    public CatalogResolution {
        Objects.requireNonNull(status);
        if (status == ResolutionStatus.RESOLVED) {
            if (durationMs == null || durationMs <= 0 || reason != null) throw new IllegalArgumentException("Invalid duration");
        } else if (durationMs != null || reason == null || multipleMatchEstimate) throw new IllegalArgumentException("Invalid unresolved result");
    }
    public static CatalogResolution resolved(long durationMs) {
        return new CatalogResolution(ResolutionStatus.RESOLVED, durationMs, null);
    }
    public static CatalogResolution unresolved(UnresolvedReason reason) {
        return new CatalogResolution(ResolutionStatus.UNRESOLVED, null, reason);
    }
    public static CatalogResolution estimated(long durationMs) {
        return new CatalogResolution(ResolutionStatus.RESOLVED, durationMs, null, true);
    }
}
