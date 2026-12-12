# Setlist Lab — approved Part 2 plan

## Status and boundaries

Overall scope, architecture, analysis rules, seven patterns, and the simplifications below are approved. This is CS3560 Part 2, separate from BytePets. **Checkpoint 7 final verification is complete within the requested scope; stop for review.** The supplied behavior/contracts remain the baseline. Both approved refactorings and affected UML updates are complete, with actual before/after and regression evidence in [refactoring.md](refactoring.md). `part2-initial` is unchanged. The video, submission and `part2-final` remain pending. This checkpoint makes documentation changes only, with no commit, push or tag.

## Assignment requirements and evidence

The local source is `docs/assignment/CS_2026_Final.docx`; it must remain outside public Git history. The following are professor requirements applicable to Part 2, not additional product features.

Final audit, December 12, 2026: the original local assignment was reread. Application source is existing commit `42c6401347448deb16788fdecce0a20e83eee6e1`. Passing evidence is reused where source is unchanged; this is not a claim of a new full test run.

| Requirement | Verified evidence / remaining work |
| --- | --- |
| Different, complete distributed application | Setlist Lab context in [requirements](requirements.md); independent RestApplication and WorkerApplication; separate-JVM acceptance passed |
| Boundaries, communication, data responsibilities, architectural justification | [Architecture and final code flow](architecture.md), [Component](uml/component.puml) and [Sequence](uml/sequence.puml); async queued-work demonstration verified |
| Seven design patterns, code locations, and reasons | All seven verified in current source; [participants, source links, rationale and checks](patterns.md), [Class diagram](uml/class.puml) |
| At least one open public API call | Separate live MusicBrainz smoke and normal packaged-worker full-flow success recorded in [testing](testing.md); actual ambiguity remained unresolved. Later upstream failures are also recorded |
| A custom REST API | AnalysisController implements POST /api/analyses and GET /api/reports/{reportId}; strict validation, HTTP and asynchronous outcomes covered by boundary/distributed tests |
| Kafka or RabbitMQ | Durable analysis.requests/analysis.events, persistent correlated JSON, mandatory publisher confirms and manual acknowledgements; real-broker stopped-worker and publication-failure acceptance passed |
| Context, requirements, use cases, UML, architecture, actual AI prompts | Reviewed [requirements](requirements.md), [use cases](use-cases.md), [criteria](acceptance-criteria.md), [architecture](architecture.md), three UML sources, [UI](ui-design.md), [actual prompts](ai/prompts.md) |
| Unit and acceptance tests | Post-refactoring 111 deterministic Java cases passed; three opt-in cases skipped by ordinary build; real two-JVM broker acceptance passed separately. Earlier five JS checks and browser acceptance remain applicable; [results and limits](testing.md) |
| Refactor generated application; explain improvement and final flow | Two developer-approved changes, immutable before/after source references, benefits and regressions in [refactoring](refactoring.md); final walkthrough in architecture |
| GitHub source and reproducible setup instructions | [Repository](https://github.com/Umar-Azizadah/setListLab), [README](../README.md). Local HEAD and cached origin/main both point to 42c6401; a current remote lookup could not resolve github.com, so remote availability is unverified. New audit documentation remains local by instruction |
| Video explaining application, implementation, patterns, and refactoring | **Incomplete:** no recording or submission link supplied. Use the Part 2 outline below; demonstrate the running system and explain code, decisions, patterns and both refactorings |

No remaining application implementation requirement was identified. Final submission is incomplete until the video and required submission links are provided; Part 1 and the combined recording have not been audited here. The user-selected `part2-final` tag is absent and deliberately deferred, not an explicit professor requirement. The assignment remains ignored and absent from tracked files/history. No credentials or assignment content were added to the final documentation.

The assignment asks for a 5–10 minute Part 2 explanation and a combined submission video with clearly labeled Part 1/Part 2 segments, each under 10 minutes and total no more than 20 minutes. Only Part 2 work belongs here.

Java, Maven, IntelliJ IDEA, JUnit 5, PlantUML, MusicBrainz, RabbitMQ specifically, the UI, selected GoF patterns, design approval workflow, and Git tags are user project decisions. The professor does not prescribe a Maven module count or named UML diagram types. Written use cases plus Class, Sequence, and Component diagrams meet the approved documentation scope; no Use Case or Activity diagram is planned.

## MVP and analysis rules

- One screen: setlist editor left, analysis report right. Enter a required name, positive time limit, and 3–5 tracks with title and artist. Add/remove, reorder with simple up/down controls, and lock entries.
- Analyze an immutable snapshot through REST. Show Queued, Processing, Completed, or Failed; per-entry resolutions; estimated runtime; remaining/exceeded time; unresolved entries; and suggested cuts when possible.
- Use stable entry IDs, including for duplicate songs. Calculate with integer milliseconds; format as `m:ss`. Runtime excludes applause, breaks, and differences between recorded and live arrangements.
- Remove the fewest unlocked entries needed to fit. Among equal removal counts, choose the final runtime closest to the limit without exceeding it. Break exact ties lexicographically by removed entries' original positions.
- Enumerate all unlocked subsets: at most 32 subsets for five entries. An already-fitting set needs no cuts. Never remove locked entries. If locked duration alone exceeds the limit, explain that no valid solution exists.
- Unknown, missing, nonpositive, ambiguous, or failed duration lookups remain unresolved. Show the sum of known durations as partial runtime, not a complete total. Do not suggest cuts until all required durations are resolved.
- For ambiguity, show the unresolved title/artist and explain that the user should edit and analyze again. No candidate picker, recording-ID input, or manual duration override.
- Applying suggestions removes only specified entry IDs and preserves remaining order. It is optional; the original stays intact until Apply. Any edit after submission disables Apply for that report. A late older report must not replace the currently selected report.
- Inputs contain 3–5 tracks; fewer may remain after applying cuts. A new submission must meet the input count again. There is no minimum retained-track optimization constraint; if only an empty set fits, explain this explicitly.
- Failed analyses are resubmitted as new reports. No retry endpoint. Exact-fit, duplicate-entry, all-locked, partial-runtime, and stale-report cases belong in acceptance criteria.

Exclude accounts, playback, imports, databases, extra screens, frontend frameworks, WebSockets, multiple workers, service discovery, broker clustering, distributed transactions, and production recovery infrastructure.

## Architecture, ownership, and setup

Use **one Maven project with two independently runnable entry points**, organized into `contracts`, `rest`, `worker`, `analysis`, `musicbrainz` and shared `messaging` packages. REST and worker run in separate JVMs; neither starts the other. Spring configuration is scoped to each entry point; the worker runs without a web server. Packaging provides separate `-rest.jar` and `-worker.jar` executable artifacts without Maven modules.

Recommended stack: Java 25, a pinned compatible stable Spring Boot release, Spring Web for REST, Spring AMQP for RabbitMQ, Java HTTP client, the framework JSON mapper, JUnit 5, PlantUML, Git/GitHub, and IntelliJ. Pin compatible versions at the authorized scaffold checkpoint and ensure tests use JUnit 5. Serve plain HTML/CSS/JavaScript from REST, with same-origin `fetch` calls and approximately one-second report polling. No Node build is needed.

One local RabbitMQ instance through Docker Compose is the only infrastructure. [README](../README.md) covers prerequisites, configuration, broker startup, Maven build, and separate REST/worker commands. Bind demo services locally and exclude credentials. Checkpoint 3 pins Spring Boot 3.5.16, Maven Wrapper 3.9.16 (wrapper 3.3.4), and RabbitMQ 4.4.1-management; JUnit Jupiter 5.12.2 is managed by Spring Boot. No feature code is included in the scaffold.

| Component    | Data and responsibility                                                                                |
| ------------ | ------------------------------------------------------------------------------------------------------ |
| Browser      | Editable draft and local revision; displays REST reports and applies approved removal IDs              |
| REST service | Report IDs, immutable input snapshots, lifecycle status, results; in-memory thread-safe repository     |
| Worker       | MusicBrainz matching, bounded duration cache, runtime calculation, cut selection; no report repository |
| RabbitMQ     | Request/event transport and queued work; not authoritative report status                               |
| MusicBrainz  | External recording metadata                                                                            |

Flow: browser submits → REST validates and creates report → REST publishes request and obtains broker confirmation → REST returns report ID → worker receives request and publishes Started → worker resolves durations and calculates report → worker publishes Completed/Failed → REST stores status/results → browser retrieves them. Queued means accepted for asynchronous processing, not a live queue-depth reading.

In-memory report storage is approved. The REST process must stay running during the stopped-worker demo. REST restart loses report records; broker durability does not provide report recovery. Browser refresh/draft persistence and recovery across service restarts are outside the MVP.

## REST and RabbitMQ contracts

| Endpoint                      | Contract                                                                                              |
| ----------------------------- | ----------------------------------------------------------------------------------------------------- |
| `POST /api/analyses`          | Validate snapshot; publish; return `202 Accepted`, report ID and `Location` after broker confirmation |
| `GET /api/reports/{reportId}` | Return submitted snapshot, status, available result or safe error explanation                         |
| `GET /`                       | Serve the main screen                                                                                 |

Submission fields: setlist name, time limit in milliseconds, and ordered entries with unique `entryId`, title, artist, and lock flag. Validate count, required strings, numeric bounds, and duplicate IDs. Browser-provided durations are not accepted. Use `400` for invalid inputs, `404` for unknown reports, and `503` when broker acceptance cannot be established. Report retrieval returns `200` even when the report itself is Failed.

| Message           | Essential content                                                                                           |
| ----------------- | ----------------------------------------------------------------------------------------------------------- |
| AnalysisRequested | Report ID and immutable input snapshot                                                                      |
| AnalysisStarted   | Report ID                                                                                                   |
| AnalysisCompleted | Report ID; per-entry resolutions; known runtime; outcome; removal IDs and resulting runtime when applicable |
| AnalysisFailed    | Report ID; safe error code/explanation; available partial information                                       |

Messages use JSON, a message type, and report ID; AMQP correlation ID equals report ID. No schema versioning. Detailed fields and limits are settled in the supplied architecture specification.

Use two durable, non-exclusive, non-auto-delete queues: `analysis.requests` and `analysis.events`. Use the default exchange, persistent messages, basic publisher confirms, manual consumer acknowledgements, and one worker with prefetch 1. REST declares both queues so requests can queue before worker startup. No expiry that defeats the demo, dead-letter exchange/queue, retry queue, or retry framework.

REST owns transitions: Queued → Processing → Completed/Failed. Also allow Queued → Completed/Failed if a start event was not observed. Completed can mean Fits, Cuts Suggested, Unresolved Tracks, or No Valid Solution; these outcomes are separate from lifecycle status. Expected metadata ambiguity/missing data is a completed partial report, not an application crash.

Essential failure handling:

- Broker unavailable or confirmation missing: return a clear `503`; do not silently resubmit. A confirmation timeout means acceptance is uncertain. Record a safe submission failure if a report was allocated; ignore late events for a terminal report.
- Worker stopped: keep the request queued, with no queue-wait failure timeout.
- Worker publishes its terminal event and waits for broker confirmation before acknowledging the request. REST acknowledges events after recording them. If terminal publication fails, stop/close the consumer connection rather than acknowledge lost work or create a tight retry loop; the request remains eligible for broker redelivery.
- Duplicate/delayed events: ignore repeated starts and preserve the first terminal result; never regress terminal status. Do not claim exactly-once execution.
- Malformed messages: log and reject without requeue. If a valid report ID can safely be recovered, report failure when publishing is possible. Otherwise diagnostics are the evidence; no poison-message recovery system is planned.
- Unknown event report ID after REST restart: log and acknowledge; do not reconstruct lost reports.
- HTTP timeout/network/server failure: the subsequent user-approved reliability fix permits at most two rate-limited transient retries with bounded waits/Retry-After handling as specified in architecture. If attempts still fail, retain partial runtime; all-outage produces Failed. User resubmission creates a new report. No broker retries or framework are added.

## MusicBrainz boundary

Use `https://musicbrainz.org/ws/2/recording/` with JSON and a fielded title/artist search. Escape Lucene query syntax, then URL-encode. No API key or authentication is needed for ordinary public metadata reads. Compare normalized case, Unicode, and whitespace, retaining meaningful version text such as live/remix. Deduplicate returned results by MBID internally; an ID may be stored internally but is never user-selectable.

Resolve one eligible exact title/artist match normally. Approved after Checkpoint 7: multiple exact matches may yield a runtime estimate using the longest duration when all exact-match lengths are valid and their total spread is at most 2000ms. Display the duration normally, with no per-row explanation per the subsequent user request. Otherwise ambiguity stays unresolved. Search rank does not establish identity; incomplete results remain unresolved. The detailed rule and additive result flag are canonical in [architecture](architecture.md). Use a bounded response of 25, no catalog browsing or fallback search pipeline. Missing/null/nonpositive lengths are unavailable; never invent them. Lengths are milliseconds and metadata estimates recorded runtime, not a live performance guarantee.

Apply a worker-wide limiter to every outgoing attempt: at least 1.1 seconds apart. Supply meaningful User-Agent/JSON identification, ten-second connection and fifteen-second response timeouts. Use the user-approved bounded transient retry policy in [architecture](architecture.md); permanent errors and invalid metadata remain immediate lookup failures. No automatic report resubmission.

The Proxy implements the same catalog interface as the Adapter. Use a small access-ordered in-memory map with a fixed maximum (proposed 100 successful resolutions), keyed by normalized title/artist. Evict the least recently used entry; no Redis, disk cache, expiry scheduler, or cache library. Do not cache ambiguity, missing data, or operational failures as successful matches.

Verified references: [MusicBrainz API](https://musicbrainz.org/doc/MusicBrainz_API), [rate limiting and identification](https://musicbrainz.org/doc/MusicBrainz_API/Rate_Limiting), [recording search fields](https://musicbrainz.org/doc/Search_Server), [recording model](https://musicbrainz.org/doc/Recording), [duration response schema](https://apis.io/schemas/musicbrainz/musicbrainz-recording/), and [RabbitMQ confirms/acknowledgements](https://www.rabbitmq.com/docs/confirms).

## Seven patterns

| Pattern  | Implemented roles                                                                  | Purpose                                                                                                    |
| -------- | ---------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------------- |
| Adapter  | `TrackCatalog`, `MusicBrainzAdapter`                                               | Convert external responses into internal resolutions; isolate API details                                  |
| Proxy    | `CachingTrackCatalogProxy implements TrackCatalog`                                 | Bound and cache successful lookups while delegating misses                                                 |
| Command  | `AnalyzeSetlistCommand`; `AnalysisJobProcessor` invokes it; Facade receives work | Encapsulate execution of one immutable analysis request; JSON remains data, not serialized executable code |
| State    | `ReportContext`, `ReportState`, Queued/Processing/Completed/Failed implementations | Encapsulate legal transitions and terminal-state behavior; more than an enum                               |
| Strategy | `CutSelectionStrategy`, `ExhaustiveCutSelectionStrategy`                           | Separate exact optimization from orchestration; one production strategy is enough                          |
| Builder  | `AnalysisReport.Builder`                                                           | Construct consistent immutable reports; prohibit cuts when unresolved entries exist                        |
| Facade   | `SetlistAnalysisFacade`                                                            | Coordinate lookups, totals, strategy, and report construction without absorbing their logic                |

Concrete names/relationships follow the reviewed Class diagram. Current source links and evidence are canonical in [patterns.md](patterns.md). No artificial algorithms or abstractions were added merely to demonstrate a pattern.

## Design specification checkpoint and documentation

The user supplies and reviews functional/nonfunctional requirements, written use cases, acceptance criteria, architecture/contracts, Class/Sequence/Component PlantUML diagrams, and a simple main-screen UI specification before dependent feature code. The Class diagram covers pattern participants; Sequence covers queued-to-completed flow and essential errors; Component shows two JVMs, browser, broker queues, external API, protocols and ownership. No additional UML diagram types are required by this plan.

Specifications govern implementation. Obtain approval before substantive design changes. Keep them accurate through refactoring, updating only affected diagrams when meaningful details change. Link requirement/use-case/acceptance IDs to relevant tests without creating a separate traceability bureaucracy.

| File                          | Canonical purpose                                                             |
| ----------------------------- | ----------------------------------------------------------------------------- |
| `README.md`                   | Overview, reproducible setup/run/test commands, limitations, submission links |
| `AGENTS.md`                   | Development constraints and approval gates                                    |
| `docs/PART2_PLAN.md`          | Approved scope, evidence map, roadmap                                         |
| `docs/requirements.md`        | Context, functional and nonfunctional requirements                            |
| `docs/use-cases.md`           | Written user flows and alternatives                                           |
| `docs/acceptance-criteria.md` | Observable acceptance scenarios                                               |
| `docs/architecture.md`        | Ownership, interfaces, messages, lifecycle and errors                         |
| `docs/ui-design.md`           | Main-screen controls, states, stale-report behavior                           |
| `docs/patterns.md`            | Actual pattern participants, source locations and reasons                     |
| `docs/testing.md`             | Test commands and actual verification evidence                                |
| `docs/refactoring.md`         | Approved before/after evidence and regression results                         |
| `docs/ai/prompts.md`          | Actual prompts, purpose and significant outcomes                              |
| `docs/uml/`                   | Class, Sequence and Component PlantUML sources and useful renders             |

Create later documents only when their checkpoint is requested. Checkpoint 3 adds setup instructions and actual scaffold verification evidence. Never fabricate prompts, implementation history, test outcomes, or refactoring evidence.

## Essential verification

Use JUnit 5 for exact cut rules, locks, ties, equality boundaries, partial data, cache bounds/hits, report invariants, and state transitions. Use small HTTP fixtures/fakes for matching, missing lengths and timeout/error mapping; ordinary tests must not depend on public service availability. Verify real MusicBrainz access separately.

Acceptance evidence must cover: worker stopped → submit once → Queued → start worker → same report completes; fit/no cuts; illustrative 15:10 → remove unlocked 2:50 → 12:20 under 13:00; fewest-cuts priority and closest-runtime tie; locked infeasibility; ambiguous/missing data with no cuts; order-preserving Apply; stale-report protection; and clear broker/API failure. Checkpoint 5 verifies the actual REST → broker → worker → broker → REST flow, essential failures and browser behavior. Fixtures and live evidence remain distinct; [testing.md](testing.md) records commands, coverage and limits rather than treating every criterion as one automated test.

## Seven checkpoints and Git strategy

Work one explicitly requested checkpoint at a time. Suggested commit messages are future checkpoints, not claims that commits exist.

| #   | Work and completion gate                                                                                                                           | Suggested Git checkpoint                                       |
| --- | -------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------- |
| 1   | Finalize approved plan, repository guidance, prompt history and local assignment exclusion                                                         | `docs: finalize Part 2 plan and development guidance`          |
| 2   | STOP for user-supplied designs; review requirements, use cases, criteria, architecture, UI and three diagrams; resolve contradictions before code  | `docs: approve design specification baseline`                  |
| 3   | Scaffold one Maven project/two entry points and local broker setup; independent startup and clean build verified                                   | `build: scaffold two-process Maven application`                |
| 4   | Implement analysis core and MusicBrainz boundary from approved designs; essential unit tests and real API smoke pass                               | `feat: implement setlist analysis and MusicBrainz integration` |
| 5   | Implement REST/RabbitMQ/UI; complete initial acceptance checks including stopped-worker demo; align docs; preserve initial verified application    | Focused feature/test commits; tag `part2-initial`              |
| 6   | STOP for developer-directed refactoring review; implement only approved improvements; record before/after, benefits, and actual regression results | Focused `refactor:` commits                                    |
| 7   | Verify final setup/tests/docs, explain final code/message flow, prepare video/submission; preserve final verified implementation                   | Final documentation/check commits; tag `part2-final`           |

Use focused commits within a checkpoint when useful. Do not auto-advance or revisit completed checkpoints absent a blocking issue/user request. Prefer terminal builds/tests. Do not commit or push unless requested. The explicitly authorized Checkpoint 5 includes preserving the verified working application with `part2-initial`, requiring a local implementation commit for that tag; no push is authorized. Stop before formal refactoring.

## Refactoring and submission

Do not intentionally produce poor initial code. After `part2-initial`, the user reviews the working application and selects meaningful refactoring. Record the actual initial/final code references, design problem, before/after change, maintainability benefit, any approved specification updates, and regression commands/results. Formal refactoring does not begin automatically.

Final checklist: runnable independent processes; actual public API call; custom REST API; RabbitMQ flow; seven justified patterns with source locations; context/requirements/use cases/three UML diagrams/architecture/prompts; passing unit and acceptance evidence; meaningful approved refactoring; reproducible README; GitHub link; verified `part2-initial` and `part2-final`; local assignment and secrets absent from history; compliant video.

Part 2 video target: 8–9 minutes. Show context and boundaries (~1 minute); submit with worker stopped, show Queued, start worker and complete the same report (~2 minutes); demonstrate locks/cuts/Apply and an unresolved case (~1 minute); explain concrete pattern classes and final request/message flow (~2 minutes); show refactoring before/after and test evidence (~2 minutes). Verify demo tracks beforehand and use a fresh cache to show a real API request. Label outages and fixtures honestly. Combine with the separate Part 1 segment for submission as required.
