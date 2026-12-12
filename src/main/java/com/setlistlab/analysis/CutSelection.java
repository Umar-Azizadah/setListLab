package com.setlistlab.analysis;

import com.setlistlab.contracts.AnalysisOutcome;
import java.util.List;
import java.util.UUID;

public record CutSelection(AnalysisOutcome outcome, List<UUID> removalEntryIds, Long resultingRuntimeMs) {
    public CutSelection { removalEntryIds = List.copyOf(removalEntryIds); }
}
