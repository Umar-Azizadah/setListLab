package com.setlistlab.contracts;

import java.util.Objects;
import java.util.UUID;

public record AnalysisRequested(UUID reportId, SetlistSnapshot snapshot) {
    public AnalysisRequested { Objects.requireNonNull(reportId); Objects.requireNonNull(snapshot); }
}
