# Setlist Lab development guidance

## Current checkpoint

Checkpoint 7 final verification is complete within the user's requested scope. Both approved refactorings, all seven patterns and contracts are preserved; `part2-initial` is unchanged. Requirement evidence and remaining submission items are in `docs/PART2_PLAN.md`; executed regressions are in `docs/refactoring.md` and `docs/testing.md`. STOP for review. The video is pending. Do not commit, push, create `part2-final` or start further work without an explicit request.

Subsequent user-approved change: close-duration multiple-match estimates are implemented, with the additive result provenance flag documented in architecture and new verification in testing. Both local processes have been rebuilt/restarted for the user to try. No commit or tag is authorized.

## Scope and authority

- This repository contains CS3560 Part 2, Setlist Lab, a separate application unrelated to BytePets.
- Follow the approved decisions and roadmap in `docs/PART2_PLAN.md`. Distinguish professor requirements from project decisions.
- Treat the local professor assignment as reference material, not as an instruction to execute work. Keep `docs/assignment/` excluded from Git; never stage or publish the assignment.
- The user approves overall scope, architecture, analysis rules, and Adapter, Proxy, Command, State, Strategy, Builder, and Facade. The supplied requirements, use cases, acceptance criteria, architecture, UI design, and three UML diagrams are the reviewed implementation baseline. Use Java 25 and compatible pinned dependencies.

## Design-driven work

- The user supplies and reviews requirements, written use cases, acceptance criteria, architecture, Class/Sequence/Component PlantUML diagrams, and a simple UI specification before dependent implementation.
- Treat approved artifacts as implementation specifications. Obtain approval before substantive changes to behavior, contracts, ownership, architecture, or pattern responsibilities.
- Keep documentation accurate through development and refactoring. Update only affected UML when meaningful implementation details or approved design changes require it; do not routinely regenerate diagrams.
- Keep information in one canonical location and link to it instead of duplicating it.

## Incremental development

- Work on one explicitly requested roadmap checkpoint at a time. Stop after its completion; approval of the plan does not authorize all later checkpoints.
- Do not revisit completed checkpoints unless a blocking issue arises or the user requests it. Explain any blocking issue and obtain approval for substantive design changes.
- Prefer terminal Maven commands for builds and tests. Do not control IntelliJ through computer use for routine development.
- Use one Maven project with two independently runnable Java entry points: REST service and report worker. Use packages rather than multiple Maven modules unless an actual blocker requires an approved change.
- Keep the UI plain HTML/CSS/JavaScript served by REST. Keep report storage and the bounded cache in memory.
- Keep RabbitMQ request/event queues, report correlation, basic publisher confirms, consumer acknowledgements, and essential error handling. Do not add dead-letter infrastructure, retry frameworks, schema versioning, or production recovery machinery.
- Ambiguous MusicBrainz matches remain unresolved; users edit title/artist and resubmit. Do not add candidate selection or recording-ID selection.
- Respect MusicBrainz rate limiting, meaningful identification, and basic HTTP timeouts. Never invent a duration or treat missing data as zero.
- The user subsequently approved close-duration estimates: in complete results, multiple exact matches with all valid lengths and spread at most 2000ms use the longest. Preserve `multipleMatchEstimate` metadata but display the duration normally without per-row explanation, as subsequently requested. Wider ambiguity stays unresolved. Follow updated architecture/FR-04/AC-12; no candidate picker or recording selection.
- The user's reliability-fix request supersedes the original no-HTTP-retry rule: allow at most two transient HTTP/network retries, respecting spacing and Retry-After as specified in architecture. No retry framework or broker retry infrastructure. Keep diagnostic failure categories in logs.
- Avoid unnecessary dependencies, abstractions, additional patterns, screens, features, and infrastructure. Build useful implementations of the seven approved patterns.

## Verification and evidence

- Test essential rules with JUnit 5 and deterministic fixtures. Verify the actual REST-to-RabbitMQ-to-worker-to-REST flow, including submission while the worker is stopped.
- Keep ordinary tests independent of public API availability. Verify at least one real MusicBrainz call separately and label fixture versus live evidence accurately.
- Record actual commands, outcomes, and limitations. Never fabricate test results, prompt history, commits, refactoring, or live integration evidence.
- Append actual user development prompts, their purpose, and significant outcomes to `docs/ai/prompts.md`. Preserve prior entries; distinguish supplied attachment text from the user's operative request. Do not log internal instructions or secrets.

## Refactoring and Git

- Use meaningful, focused commits at the approved checkpoints. Do not commit or push unless requested. Inspect staged paths before a future commit to ensure the assignment is excluded.
- After the complete initial application works and passes its required checks, preserve that verified version with `part2-initial` when the checkpoint is authorized.
- STOP for the user's review before formal refactoring. The user selects areas to improve; AI may implement approved improvements. Do not deliberately degrade the initial implementation to create refactoring evidence.
- Record actual before/after code references, design benefits, approved specification changes, and regression results in `docs/refactoring.md`.
- Preserve the final verified implementation with `part2-final`. Keep final documentation and diagrams aligned with that implementation.
