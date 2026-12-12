# Architecture and contracts

Reviewed Checkpoint 2 specification under the [approved plan](PART2_PLAN.md). Concrete bounds, field names and external behavior remain unchanged. [Class](uml/class.puml), [Sequence](uml/sequence.puml), and [Component](uml/component.puml) diagrams now reflect the approved Checkpoint 6 processor extraction within the same worker JVM. Initial evidence is in [testing](testing.md); actual refactoring and regression evidence is in [refactoring](refactoring.md).

## Processes and ownership

One Maven project uses Java 25, a compatible pinned stable Spring Boot release selected at scaffold time, Spring Web, Spring AMQP, Java HTTP client, framework JSON mapping, and JUnit 5. Produce two independently executable artifacts from the project, with scoped configuration: `RestApplication` serves HTTP/static assets and consumes events; `WorkerApplication` has no web server and consumes requests. Neither starts the other. Use packages `contracts`, `rest`, `worker`, `analysis`, and `musicbrainz`.

The supporting `messaging` package contains WireCodec boundary validation, a RabbitTemplate-based confirmed publisher, and a small manual consumer. Consumers use dedicated RabbitMQ Java client connections with automatic/topology recovery disabled, explicit prefetch 1 and manual acknowledgements. They start after application readiness; REST declares queues first. Shared messaging configuration is imported explicitly into each scoped entry point. Publisher timeout is configurable through `setlistlab.broker.confirmation-timeout-ms` (5000 default). These are implementation details of the existing broker boundaries, not additional services or patterns. Spring's simple-listener properties in configuration are defaults; the actual manual consumer sets its acknowledgement/prefetch behavior directly.

Browser owns the editable draft, monotonically increasing revision and current submission token. REST owns report IDs, immutable snapshots and thread-safe in-memory `ReportContext` records. Worker owns analysis and its duration cache, with no report repository. RabbitMQ transports work/events; it is not the report status authority. MusicBrainz owns external recording metadata. No process directly invokes the other process's Java objects.

REST keeps records for its lifetime; restart loses them. The stopped-worker demonstration must keep REST running. No queue-wait timeout, persistence layer, browser persistence, or restart recovery is promised. One local broker is sufficient; services bind locally with credentials supplied by configuration, never source-controlled. Checkpoint 3 setup commands are in [README](../README.md).

## Input and JSON conventions

Use camelCase JSON; IDs are UUID strings. Strings are trimmed and must be nonblank. Design bounds: name/title/artist each 1–200 Unicode code points after trimming; `timeLimitMs` is a JSON integer from 1 through 86,400,000 (24 hours). Entries number 3–5; IDs are unique within the snapshot; `locked` is a required boolean. Reject unknown submission fields, including durations. Do not accept fractional, overflowing, or coerced numeric/string/boolean values. Use Java `long` and checked sums for milliseconds; malformed/overflowing external lengths are unavailable. Preserve entry order and original IDs in every result.

`SetlistSnapshot`:

```json
{
  "name": "Evening set",
  "timeLimitMs": 780000,
  "entries": [
    {
      "entryId": "UUID",
      "title": "Track title",
      "artist": "Artist name",
      "locked": false
    }
  ]
}
```

The single entry above illustrates a row; a valid request has 3–5. The browser revision is local, not a REST field. Contracts are immutable value objects, shared as source within the project, serialized as JSON across processes.

## REST

| Request                                                                | Response                                                                                                      |
| ---------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------- |
| `GET /`                                                                | `200`, single static main screen                                                                              |
| `POST /api/analyses` with snapshot                                     | `202`, `{"reportId":"UUID"}`, `Location: /api/reports/{reportId}`, only after routed publication is confirmed |
| `GET /api/reports/{reportId}`                                          | `200`, report envelope below; Failed is still HTTP 200                                                        |
| Invalid input or malformed UUID                                        | `400`, error body                                                                                             |
| Unknown well-formed report ID                                          | `404`, error body                                                                                             |
| Broker unavailable, returned publication, nack or confirmation timeout | `503`, error body; timeout explicitly says acceptance is uncertain                                            |

Error body: `{"code":"...","message":"safe explanation","fieldErrors":[{"field":"entries[0].title","message":"..."}]}`. `fieldErrors` is empty outside validation. A 503 includes `reportId` if allocated and `acceptanceUncertain` boolean. Do not expose stack traces, credentials, or raw upstream responses. No retry endpoint or automatic POST retry.

Report envelope: `{reportId, snapshot, status, result, error}`. `status` is `QUEUED`, `PROCESSING`, `COMPLETED`, or `FAILED`; `result` and `error` are null until available. A Completed report has a full result and null error. A Failed report has an error `{code,message}` and may have a partial result (with null outcome and no suggestion). GET returns a consistent copy taken under the record's synchronization boundary.

`AnalysisReport` result fields:

| Field                | Meaning                                                                                                                                                      |
| -------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `entries`            | Ordered resolutions `{entryId,status,durationMs,reason}`; status `RESOLVED` or `UNRESOLVED`; positive duration only when resolved; reason null when resolved |
| `knownRuntimeMs`     | Sum of resolved durations, possibly zero if none resolved; never substitutes zero into unresolved rows                                                       |
| `runtimeComplete`    | True only when every submitted entry is resolved                                                                                                             |
| `outcome`            | `FITS`, `CUTS_SUGGESTED`, `UNRESOLVED_TRACKS`, `NO_VALID_SOLUTION`; null only in a Failed partial result                                                     |
| `removalEntryIds`    | Ordered by original position; empty unless CUTS_SUGGESTED                                                                                                    |
| `resultingRuntimeMs` | Present as a number only for CUTS_SUGGESTED, including zero; null otherwise                                                                                  |

Unresolved reason codes: `NO_MATCH`, `AMBIGUOUS`, `INCOMPLETE_SEARCH`, `MISSING_DURATION`, `LOOKUP_UNAVAILABLE`. UI maps these to short explanations. Complete runtime compares directly with `snapshot.timeLimitMs`; the UI derives remaining/exceeded time rather than receiving duplicated totals. Partial runtime does not claim a remaining budget. Terminal report invariants are enforced by `AnalysisReport.Builder`.

## RabbitMQ and lifecycle

REST declares `analysis.requests` and `analysis.events`: durable, non-exclusive, non-auto-delete, no expiry. Publish persistent JSON through the default exchange with queue name as routing key, mandatory routing and basic publisher confirms. Treat a returned/unconfirmed message as failure. Use configurable finite confirmation waits (design default 5 seconds), manual acknowledgements, and one worker with prefetch 1. No retry/DLQ infrastructure or schema version field.

Every body has `messageType` and `reportId`; AMQP correlation ID equals report ID and content type is `application/json`. Validate type, correlation, snapshot and result invariants at the boundary.

| messageType         | Additional body fields                                         |
| ------------------- | -------------------------------------------------------------- |
| `AnalysisRequested` | `snapshot`                                                     |
| `AnalysisStarted`   | none                                                           |
| `AnalysisCompleted` | `result` with nonnull outcome                                  |
| `AnalysisFailed`    | `error: {code,message}`, `result` nullable partial information |

REST creates a Queued context before publishing. State participants own legal event transitions: Queued → Processing on Started; Queued or Processing → Completed/Failed on a terminal event. Repeated starts do nothing; the first terminal event or local submission failure wins. Terminal states ignore later events, including a late Started or terminal event after a 503. Synchronize per report so submission failure and incoming events cannot regress or replace a terminal state. A terminal event can arrive before POST returns; 202 still contains the same report ID.

Worker consumer publishes and confirms Started, then passes the validated request to `AnalysisJobProcessor`. The processor constructs/invokes `AnalyzeSetlistCommand` with the facade receiver and maps the result or analysis exception to a Completed/Failed event value. It performs no JSON decoding, publishing or acknowledgement. The consumer publishes that terminal event and waits for broker confirmation before acknowledging the request. Publisher failures stay outside the processor's analysis catches. If Started publication cannot be confirmed, or terminal publication fails, close/stop the consumer connection without acknowledging; work remains eligible for redelivery. Do not create an automatic reconnect/retry loop. A request may execute more than once; exactly-once is not promised.

REST validates and records events before acknowledging them. Unknown report IDs (for example after REST restart) are logged and acknowledged without reconstruction. Invalid messages are logged and rejected without requeue. For a malformed request with safely recoverable valid report ID, publish a confirmed Failed event when possible before rejecting; if failure publication cannot be confirmed, stop the consumer without acknowledging. Unrecoverable malformed bodies are rejected. An invalid event with a safely recovered known report ID fails that nonterminal context locally, then is rejected; otherwise only diagnostics remain. No poison-message recovery machinery.

Safe operational error codes include `BROKER_UNAVAILABLE`, `BROKER_ACCEPTANCE_UNCERTAIN`, `LOOKUP_OUTAGE`, `INVALID_MESSAGE`, and `ANALYSIS_ERROR`. On broker acceptance failure REST records a local Failed context if allocated, subject to first-terminal-wins. Users explicitly submit a new report to try again.

## MusicBrainz boundary and cache

`TrackCatalog.resolve(title, artist)` returns a `CatalogResolution` containing status, duration and reason, without entry identity or MusicBrainz JSON. The facade attaches each originating entry ID to form report `TrackResolution` values, so cached duplicate songs retain distinct entry identities. `MusicBrainzAdapter` searches `https://musicbrainz.org/ws/2/recording/` with `fmt=json`, `limit=25`, and escaped fielded `recording`/`artist` search terms, URL-encoded after Lucene escaping. Use Unicode NFC, locale-independent lowercase, trim and collapse whitespace for matching and cache keys. Preserve punctuation, accents, and meaningful live/remix/version text. Compare normalized recording title and the full joined artist-credit text with the supplied title/artist. Deduplicate MBIDs internally.

Resolve only if the response is complete and exactly one distinct recording has an exact normalized title/artist match and a positive integer length. If the reported result count exceeds returned distinct recordings, the response is truncated/incomplete and cannot prove uniqueness. Multiple exact matches are ambiguous even if only one has a usable length; no exact match means NO_MATCH. A unique exact match with missing/null/nonpositive/unrepresentable length means MISSING_DURATION. Malformed responses and unsuccessful HTTP responses mean LOOKUP_UNAVAILABLE. Never use ranking as identity or expose MBID selection.

Worker-wide request starts are at least 1.1 seconds apart, including failed calls; cache hits make no HTTP request. Set connect and per-request timeouts to 5 seconds. Supply `Accept: application/json` and `User-Agent: SetlistLab/0.1 (real project URL or contact email)` with a real configured identity before live verification. No automatic HTTP retries, fallback queries, or catalog browsing.

`CachingTrackCatalogProxy` implements the same interface and delegates misses to the adapter. Use a structured normalized title/artist key and access-ordered map, maximum 100 successful resolutions, least-recently-used eviction. Do not cache unresolved results. Cache and limiter live only in the worker. No expiration scheduler or cache library.

Each operational lookup failure leaves that entry unavailable; continue resolving other entries. Missing/ambiguous metadata produces Completed/UNRESOLVED_TRACKS. If no entry receives a usable metadata response or cached resolution and operational failures prevent every lookup, produce Failed/LOOKUP_OUTAGE with partial information. If at least one lookup completes (including a valid no-match response), remaining operational failures produce a Completed partial report. Unexpected internal analysis exceptions produce Failed/ANALYSIS_ERROR with safely available partial information.

## Analysis and patterns

`SetlistAnalysisFacade` resolves entries, sums known durations, invokes `CutSelectionStrategy` only for complete runtime, and constructs the immutable result through its Builder. The Builder checks entry coverage/uniqueness, positive resolved lengths, totals, outcome consistency, and suggestion invariants against the snapshot. It prohibits suggestions for unresolved data, locked removals, or invalid resulting totals.

After the approved Checkpoint 6 refactoring, `Builder.build()` keeps entry coverage, checked accumulation, declared totals/completeness and report-type checks together, then delegates to private `validateCutSuggestion(...)` or `validateNonCutOutcome(...)` methods before the same private-constructor call. Builder API, product fields and validation order remain unchanged; there is no second factory/validator. The facade's incremental overflow guard remains separate to protect partial-failure construction.

`ExhaustiveCutSelectionStrategy` enumerates all unlocked subsets (at most 32), including empty. Feasible retained runtime is at most the limit. Compare removal count ascending, retained runtime descending, then the sorted 1-based original removed positions lexicographically ascending. Already-fitting input returns FITS with no removals. Locked sum above the limit yields NO_VALID_SOLUTION. There is no minimum retained count: an empty retained set is valid and must be explicitly explained. Do not use rounded display durations in optimization.

| Pattern  | Participants and boundary                                                                                                                                      |
| -------- | -------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Adapter  | `TrackCatalog` target; `MusicBrainzAdapter` adapts the external HTTP/JSON service                                                                              |
| Proxy    | `CachingTrackCatalogProxy` implements TrackCatalog and wraps a TrackCatalog delegate                                                                           |
| Command  | `AnalysisJobProcessor` is invoker; `AnalyzeSetlistCommand` holds immutable request data and invokes the facade receiver; JSON is data, never executable serialization |
| State    | `ReportContext` delegates transitions to `ReportState`; Queued/Processing/Completed/Failed implementations enforce legal transitions and terminal ignores      |
| Strategy | Facade uses `CutSelectionStrategy`; `ExhaustiveCutSelectionStrategy` supplies exact subset optimization                                                        |
| Builder  | Facade uses `AnalysisReport.Builder` to validate and construct immutable AnalysisReport                                                                        |
| Facade   | `SetlistAnalysisFacade` coordinates catalog, strategy and Builder; parsing, caching and subset logic stay in their participants                                |

No additional pattern interfaces or algorithms are required. The concrete command needs no artificial command hierarchy. [Pattern evidence](patterns.md) links all seven implemented patterns to their participants. `AnalysisException` carries safe failure code/message and a Builder-validated partial result from the facade to AnalysisJobProcessor, which maps it to AnalysisFailed rather than exposing its diagnostic cause. The Class, Sequence and Component diagrams reflect this approved internal extraction; process boundaries and contracts are unchanged.
