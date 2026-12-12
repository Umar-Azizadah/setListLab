# Pattern implementation evidence

The reviewed [Class diagram](uml/class.puml) and [architecture](architecture.md) specify all seven patterns. Checkpoint 4 implements five; Command and State remain intentionally pending until the distributed workflow is authorized in Checkpoint 5. This table does not claim the complete application or all seven patterns already work.

| Pattern | Current source and responsibility | Verification |
| --- | --- | --- |
| Adapter | [TrackCatalog](../src/main/java/com/setlistlab/musicbrainz/TrackCatalog.java) is the target; [MusicBrainzAdapter](../src/main/java/com/setlistlab/musicbrainz/MusicBrainzAdapter.java) converts HTTP/JSON into entry-independent CatalogResolution values | Local HTTP fixture tests plus separate real API smoke |
| Proxy | [CachingTrackCatalogProxy](../src/main/java/com/setlistlab/musicbrainz/CachingTrackCatalogProxy.java) implements the same target and wraps the adapter; successful normalized lookups only, capacity 100, LRU eviction | Cache normalization, unsuccessful-result exclusion and eviction tests; duplicate-song identity through facade |
| Strategy | [CutSelectionStrategy](../src/main/java/com/setlistlab/analysis/CutSelectionStrategy.java) is used by the facade; [ExhaustiveCutSelectionStrategy](../src/main/java/com/setlistlab/analysis/ExhaustiveCutSelectionStrategy.java) provides exact subset selection | Fewest cuts, closest fit, deterministic lexical ties, locks, equality and empty retained set |
| Builder | [AnalysisReport.Builder](../src/main/java/com/setlistlab/contracts/AnalysisReport.java) is the only product construction path; derives/checks totals and validates coverage, outcome and suggestions against the snapshot | Rejects inconsistent totals, invalid outcomes, unresolved cuts, locked/foreign/repeated/unsorted removal IDs |
| Facade | [SetlistAnalysisFacade](../src/main/java/com/setlistlab/analysis/SetlistAnalysisFacade.java) coordinates catalog, totals, strategy and Builder; carries safe failure/partial information | Completed, partial, outage, unexpected-error and overflow scenarios |
| Command | Planned: worker consumer invokes AnalyzeSetlistCommand with immutable AnalysisRequested data and facade receiver | Pending Checkpoint 5; no executable serialization or extra command hierarchy |
| State | Planned: ReportContext delegates synchronized lifecycle transitions to Queued/Processing/Completed/Failed state implementations | Pending Checkpoint 5; terminal events must never regress |

[AnalysisConfiguration](../src/main/java/com/setlistlab/worker/AnalysisConfiguration.java) wires the proxy/adapter, strategy and facade in the worker only. Snapshot/resolution values are immutable; catalog cache values do not contain entry IDs. No additional pattern or alternate algorithm was added for demonstration. Results and limits are recorded once in [testing](testing.md).
