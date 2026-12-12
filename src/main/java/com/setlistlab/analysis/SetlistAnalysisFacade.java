package com.setlistlab.analysis;

import com.setlistlab.contracts.*;
import com.setlistlab.musicbrainz.CatalogResolution;
import com.setlistlab.musicbrainz.TrackCatalog;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class SetlistAnalysisFacade {
    private final TrackCatalog catalog;
    private final CutSelectionStrategy strategy;

    public SetlistAnalysisFacade(TrackCatalog catalog, CutSelectionStrategy strategy) {
        this.catalog = Objects.requireNonNull(catalog);
        this.strategy = Objects.requireNonNull(strategy);
    }

    public AnalysisReport analyze(SetlistSnapshot snapshot) {
        Objects.requireNonNull(snapshot);
        var resolutions = new ArrayList<TrackResolution>();
        try {
            long knownTotal = 0;
            boolean anyMetadataResponse = false;
            for (SetlistEntry entry : snapshot.entries()) {
                CatalogResolution result = Objects.requireNonNull(catalog.resolve(entry.title(), entry.artist()));
                if (result.status() == ResolutionStatus.RESOLVED) {
                    knownTotal = Math.addExact(knownTotal, result.durationMs());
                }
                resolutions.add(new TrackResolution(entry.entryId(), result.status(), result.durationMs(), result.reason(),
                        result.multipleMatchEstimate()));
                if (result.reason() != UnresolvedReason.LOOKUP_UNAVAILABLE) anyMetadataResponse = true;
            }
            if (!anyMetadataResponse) {
                throw new AnalysisException("LOOKUP_OUTAGE", "Recording metadata is temporarily unavailable. Analyze again later.",
                        partial(snapshot, resolutions), null);
            }
            var builder = AnalysisReport.builder(snapshot).entries(resolutions);
            if (resolutions.stream().anyMatch(r -> r.status() == ResolutionStatus.UNRESOLVED)) {
                return builder.outcome(AnalysisOutcome.UNRESOLVED_TRACKS).build();
            }
            CutSelection cuts = strategy.select(snapshot, List.copyOf(resolutions));
            return builder.outcome(cuts.outcome()).removalEntryIds(cuts.removalEntryIds())
                    .resultingRuntimeMs(cuts.resultingRuntimeMs()).build();
        } catch (AnalysisException failure) {
            throw failure;
        } catch (RuntimeException failure) {
            throw new AnalysisException("ANALYSIS_ERROR", "The analysis could not be completed.",
                    partial(snapshot, resolutions), failure);
        }
    }

    private static AnalysisReport partial(SetlistSnapshot snapshot, List<TrackResolution> available) {
        var entries = new ArrayList<>(available);
        for (int i = entries.size(); i < snapshot.entries().size(); i++) {
            entries.add(new TrackResolution(snapshot.entries().get(i).entryId(), ResolutionStatus.UNRESOLVED,
                    null, UnresolvedReason.LOOKUP_UNAVAILABLE));
        }
        return AnalysisReport.builder(snapshot).entries(entries).partialFailure().build();
    }
}
