# Setlist Lab requirements

Checkpoint 2 design baseline, supplied by the user and implemented through Checkpoint 5. Initial verification is recorded in [testing](testing.md); formal refactoring remains gated by the user's review and explicit direction. Scope and assignment/project distinctions remain canonical in [the approved plan](PART2_PLAN.md); interfaces and concrete limits are in [architecture](architecture.md).

## Context

A performer prepares a short setlist and checks its estimated recorded runtime against a time limit. A browser submits an immutable snapshot to a REST process; a separate worker resolves MusicBrainz durations and analyzes it through RabbitMQ. Recorded lengths exclude applause, breaks, and live arrangement differences.

## Functional requirements

| ID | Required behavior |
| --- | --- |
| FR-01 | Edit a required setlist name, positive time limit, and 3–5 entries containing title, artist, stable unique entry ID, and lock flag. Add, remove, and reorder with up/down controls. Duplicate songs have distinct IDs. |
| FR-02 | Validate and submit an immutable snapshot through the custom REST API. Browser durations are never accepted. Return a report ID only after broker confirmation. |
| FR-03 | Retrieve the submitted snapshot, Queued/Processing/Completed/Failed status, available result, and safe error information. Poll the currently selected report approximately every second until terminal. |
| FR-04 | Resolve durations through the MusicBrainz boundary specified in architecture. For complete results with multiple exact matches, accept the longest positive integral duration only when every exact match has a valid length and the full spread is at most 2000ms; display it normally. Wider ambiguity, missing, nonpositive, or unsuccessful lookups remain unresolved; users edit title/artist or retry unavailable lookups. |
| FR-05 | Calculate integer-millisecond known runtime. Label it partial whenever any duration is unresolved; never substitute zero for missing data. Show remaining/exceeded time only for a complete runtime. |
| FR-06 | For fully resolved input, suggest the fewest unlocked removals that fit; then maximize retained runtime within the limit; then choose lexicographically earliest original removal positions. Exact fit requires no cuts. |
| FR-07 | Never remove locked entries. Explain locked infeasibility and any solution retaining no entries. Produce no cuts while any entry is unresolved. |
| FR-08 | Apply suggestions only on explicit action, removing specified IDs and preserving order. Any draft edit after submission permanently disables Apply for that report; older responses never replace the selected report. A subsequent submission must again contain 3–5 entries. |
| FR-09 | Accept submissions while the worker is stopped and process the same queued report when it starts. Use the lifecycle and failure rules in architecture, including resubmitting failures as new reports. |

## Nonfunctional requirements

| ID | Constraint |
| --- | --- |
| NFR-01 | One Maven project, separate REST and non-web worker JVMs, independently launchable artifacts; package separation rather than Maven modules. |
| NFR-02 | Plain same-origin HTML/CSS/JavaScript, one screen, keyboard-usable controls, readable dark styling and accessible status/error text as specified in [UI design](ui-design.md). |
| NFR-03 | Thread-safe in-memory REST report storage; worker-only bounded successful-lookup cache. REST restart loses reports. No database, draft persistence, or recovery system. |
| NFR-04 | Two durable RabbitMQ queues, persistent JSON, correlation IDs, publisher confirms and manual acknowledgements. Preserve first terminal result; tolerate duplicates without claiming exactly-once execution. |
| NFR-05 | Identify MusicBrainz requests meaningfully, rate-limit all outgoing attempts, bound search/cache sizes, use ten-second connect/fifteen-second response timeouts, and allow only the bounded transient HTTP/network retries specified in architecture. Log failure categories without raw response data. |
| NFR-06 | Implement useful Adapter, Proxy, Command, State, Strategy, Builder and Facade participants as defined in the [Class diagram](uml/class.puml). Do not add patterns or alternate strategies solely for demonstration. |
| NFR-07 | Verify deterministic rules with JUnit 5 fixtures, actual broker flow separately, and at least one separately labeled live MusicBrainz call. Record actual evidence only after execution. |

Out of scope: accounts, playback, imports, manual durations, candidate/recording-ID selection, extra screens, frontend frameworks, WebSockets, multiple workers, distributed transactions, and production recovery infrastructure. See [acceptance criteria](acceptance-criteria.md) for observable checks.
