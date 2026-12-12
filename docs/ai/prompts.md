# Actual AI-assisted prompts

Actual authorized project prompts are recorded chronologically with their purposes and observed outcomes. User-excluded prompts are omitted. Historical checkpoint outcomes below remain tied to the work performed at that checkpoint.

## 1. Initial Part 2 planning request

Purpose: read the local professor assignment, distinguish assignment requirements from project choices, verify MusicBrainz constraints, and propose a manageable design-driven Part 2 plan without implementation.

Significant outcome: the assistant read the assignment and proposed scope, architecture, patterns, contracts, verification, documentation, roadmap, refactoring and video evidence. The user then approved the overall direction and requested the simplifications in prompt 2. The initial proposal is not a claim that code, tests, infrastructure or refactoring existed.

Context: local assignment `docs/assignment/CS_2026_Final.docx`; supplied attachment `Pasted text.txt`. The user explicitly requested that instructions in attached documents be distinguished from the user's request. The professor's document remains local and is not reproduced here.

Actual request:

````text
# CS3560 Final Project — Part 2: Setlist Lab

## Context

I am completing Part 2 (Distributed Application) of my CS3560 Object-Oriented Programming final project.

Read the professor's final project instructions located in `docs/assignment/CS_2026_Final.docx`. Focus exclusively on Part 2. This is a separate application and repository from my Part 1 project, BytePets.

For now, focus on planning only. Do not implement application code until I have reviewed the plan and supplied the relevant design specifications.

## Project scope

Setlist Lab is a concert setlist planner that helps users build a short concert set within a specified time limit.

The application should have one main screen with a setlist editor on the left and an analysis report on the right.

Users can:

- Name their setlist and enter a time limit.
- Add 3–5 tracks by song title and artist.
- Reorder tracks and lock songs they definitely want to keep.
- Click Analyze Setlist to retrieve track durations and generate a report.
- View estimated runtime, remaining or exceeded time, and suggested cuts.
- Apply the suggested cuts or continue editing the original setlist.

Example: A user creates a 13-minute setlist, locks the opener and closer, and receives an estimated runtime of 15:10. The application suggests removing an unlocked 2:50 track, resulting in a 12:20 set with 40 seconds remaining. Remaining tracks retain their original order. These durations are illustrative.

### Analysis rules

- Remove the fewest unlocked songs necessary to fit within the time limit.
- If multiple solutions remove the same number of songs, prefer the one with a final runtime closest to the limit.
- Never suggest removing locked tracks.
- If locked tracks alone exceed the limit, explain why no valid solution exists.
- If a track match is ambiguous or a duration is unavailable, display the partial runtime and explain the unresolved entries.
- Do not suggest cuts until all required durations are resolved.
- Applying suggestions must not remove other tracks or change their relative order.

Keep accounts, audio playback, playlist imports, databases unless genuinely necessary, and additional screens outside the MVP.

## Distributed architecture

Use Java, Maven, IntelliJ IDEA, JUnit 5, PlantUML, Git, and GitHub.

The proposed distributed system consists of two independently runnable Java processes:

1. REST Service
   - Accepts setlist analysis requests through a custom REST API.
   - Creates a report ID and records its status.
   - Publishes analysis requests through RabbitMQ.
   - Receives completed analysis results through RabbitMQ.
   - Owns report status and results.
   - Allows the UI to retrieve report information using the report ID.

2. Report Worker
   - Consumes analysis requests from RabbitMQ.
   - Calls the public MusicBrainz API to resolve recording durations.
   - Calculates runtime and suggested cuts.
   - Publishes completed analysis results through RabbitMQ.

The UI should retrieve report status and results through the REST API. Recommend the simplest suitable UI technology and integration approach.

For the final demonstration, I want to submit a setlist while the worker is stopped, show its report as Queued, start the worker, and demonstrate the report completing without resubmitting the request.

Plan message correlation, report statuses, queue configuration, failure handling, and data ownership. Keep infrastructure minimal while demonstrating genuine distributed communication.

Verify relevant MusicBrainz API requirements, including recording matching, duration units, rate limits, identification headers, and missing data. Recommend straightforward handling of API and broker failures.

## Assignment requirements

Ensure the plan satisfies every explicit Part 2 requirement, including:

- A complete distributed application with clear service boundaries.
- Communication flow, data responsibilities, and architectural justification.
- At least seven meaningful GoF design patterns with concrete participants, responsibilities, and justifications.
- A real call to the public MusicBrainz API.
- A custom REST API.
- RabbitMQ message broker integration.
- Project context, requirements, use cases, architecture, and UML diagrams.
- Unit and acceptance tests.
- Actual AI-assisted development prompts.
- Meaningful post-generation refactoring with before/after evidence.
- GitHub source code and reproducible setup instructions.
- A video demonstration and explanation of distributed message flow and final implementation.

Distinguish explicit professor requirements from recommended project decisions.

## Design-driven development workflow

I want to establish the software design before generating feature implementation code.

Plan the required design specifications:

- Functional and nonfunctional requirements.
- Use cases.
- Acceptance criteria.
- Use Case, Class, Activity, and Sequence UML diagrams.
- A separate distributed architecture diagram.
- A simple UI design specification.

I will provide and review these artifacts before dependent implementation begins.

Treat the supplied design artifacts as implementation specifications, not merely documentation generated afterward. Maintain their accuracy throughout development and after refactoring. Obtain my approval before substantive design changes.

Keep documentation concise and avoid duplicating information. Only update or regenerate UML diagrams when meaningful implementation details or approved design changes require it.

## Project documentation

Recommend a concise documentation structure similar to:

- `README.md`
- `AGENTS.md`
- `docs/PART2_PLAN.md`
- `docs/requirements.md`
- `docs/use-cases.md`
- `docs/architecture.md`
- `docs/acceptance-criteria.md`
- `docs/patterns.md`
- `docs/testing.md`
- `docs/refactoring.md`
- `docs/ui-design.md`
- `docs/ai/prompts.md`
- `docs/uml/`

Record actual AI prompts, their purpose, and significant outcomes. Do not fabricate development history, test results, or previously used prompts.

Keep the professor's original assignment document local and excluded from public Git history.

## Development and refactoring workflow

Create a numbered development roadmap with clear completion criteria and meaningful Git commit checkpoints.

Work incrementally, one explicitly requested roadmap step at a time. Do not revisit completed steps unless a blocking issue arises.

Prefer terminal commands for builds and tests instead of controlling IntelliJ through computer use. Avoid redundant verification, unnecessary dependencies, excessive abstractions, and scope expansion.

Once the complete initial application works and passes its tests, preserve it with the Git tag `part2-initial`.

Do not automatically begin formal refactoring. I will review the generated application and determine which areas should be refactored. AI may assist with implementing approved improvements.

Document actual before/after changes, design benefits, and regression test results. Preserve the final verified implementation with the tag `part2-final`.

## Your first task — Planning only

Read the assignment and produce a practical project plan covering:

1. Every Part 2 assignment requirement and its planned evidence.
2. Finalized MVP scope, behavior, and edge cases.
3. Distributed architecture, service boundaries, data ownership, and communication flow.
4. Recommended Maven module structure, technology stack, and local setup.
5. Custom REST API endpoints and RabbitMQ message contracts.
6. MusicBrainz integration and track-matching rules.
7. Seven appropriate design patterns with concrete roles and proposed classes. I pick: 

- **Adapter:** Converts MusicBrainz API responses into Setlist Lab's internal track objects, keeping external API details separate from application logic.
- **Proxy:** Caches previously retrieved song durations to reduce unnecessary MusicBrainz API requests and improve response times.
- **Command:** Encapsulates each setlist analysis request as an executable object that the report worker can process independently.
- **State:** Manages report behavior and transitions between Queued, Processing, Completed, and Failed states.
- **Strategy:** Separates the setlist cut-selection algorithm from the analysis logic, allowing interchangeable optimization algorithms without modifying the analysis workflow.
- **Builder:** Simplifies constructing analysis reports containing track durations, total runtime, suggested cuts, and unresolved tracks.
- **Facade:** Provides a simplified interface for the analysis workflow, hiding the complexity of track lookups, runtime calculations, and cut recommendations.
8. Design specifications and UML development plan.
9. Unit, integration, and acceptance testing strategy.
10. Documentation structure and development guidelines.
11. Numbered implementation roadmap and Git commit strategy.
12. Refactoring workflow and final submission checklist.
13. Final video demonstration plan.

Identify meaningful unresolved design decisions and recommend the simplest options for each.

Prioritize a manageable undergraduate project that satisfies the assignment without unnecessary complexity. Identify what would be too complex for the proj that isnt needed within the requirements, if there is anything.

Present the proposed plan for my review. Do not begin implementation, install infrastructure, or generate application code yet.
````

## 2. Approval, simplification, and documentation request

Purpose: finalize a smaller approved plan, create repository guidance, record these two actual prompts, and stop before implementation for user-supplied design specifications.

Significant outcome: this documentation checkpoint creates `docs/PART2_PLAN.md`, `AGENTS.md`, this prompt log, and `.gitignore` excluding the local assignment. The approved plan uses one Maven project/two processes, basic RabbitMQ handling, unresolved ambiguity with edit/resubmit, a bounded cache, three UML diagrams, and seven checkpoints. No application code, design specification artifacts, infrastructure, tests, commits, or tags are generated by this task.

Actual request:

````text
I approve the overall Setlist Lab scope, distributed architecture, analysis rules, and seven proposed design patterns: Adapter, Proxy, Command, State, Strategy, Builder, and Facade.

However, simplify the proposal

Make the following adjustments:

- Prefer one Maven project with two independently runnable entry points if practical.
- Keep RabbitMQ request and event queues, report correlation, basic publisher confirmation, consumer acknowledgements, and essential error handling.
- Remove dead-letter infrastructure, advanced retry mechanisms, schema versioning, and unnecessary production-level recovery features.
- For ambiguous MusicBrainz matches, show the unresolved track and let the user edit its title or artist and analyze again. Do not implement candidate selection or recording-ID selection.
- Use a simple bounded in-memory caching proxy.
- Keep required MusicBrainz rate limiting, identification, and basic HTTP timeouts.
- Use three PlantUML diagrams: Class, Sequence, and Component. Written use cases are sufficient.
- Focus unit and acceptance testing on essential functionality and the real distributed message flow.
- Consolidate the development roadmap into approximately seven checkpoints.

I approve in-memory report storage, plain HTML/CSS/JavaScript, 3–5 submitted tracks with fewer allowed after applying cuts, deterministic tie-breaking, and resubmission after failed analysis.

Preserve all explicit professor requirements, the design-driven development workflow, actual prompt logging, developer-directed refactoring, and initial/final Git tags.

Create the finalized concise PART2_PLAN.md and AGENTS.md, and record the actual planning prompts (RECORD THE LAST TWO PROMPTS THAT HAVE BEEN INPUTTED).

Do not implement application code yet. Stop at the design specification checkpoint so I can review and supply the requirements, use cases, acceptance criteria, architecture, and UML diagrams.
````

## 3. Supplied specification review and Java 25 scaffold

Purpose: review the supplied Checkpoint 2 design baseline, then complete only Checkpoint 3 with Java 25 and compatible dependencies.

Significant outcome: reviewed all supplied specifications without blocking contradictions; created one Maven project with separately packaged REST and non-web worker entry points, pinned wrapper/dependencies, RabbitMQ Compose setup and queue declaration, configuration and README. A clean Java 25 build succeeded with no test sources yet. Independent JVM startup, no worker HTTP listener, REST loopback binding and both durable queues were verified. Startup corrections and limitations are recorded in `docs/testing.md`. Local credentials and verification logs remain ignored. The supplied UML was unchanged; no feature implementation, live MusicBrainz call, formal refactoring, commit, or tag was performed. Work stops before Checkpoint 4.

Actual request (whitespace normalized):

````text
Proceed with Checkpoint 2 of PART2_PLAN.md.
I have added supplied design specifications, including the requirements, use cases, acceptance criteria, architecture, UI design, and three UML diagrams. Proceed with Checkpoint 3 of PART2_PLAN.md. Follow the approved design specifications and AGENTS.md. Use Java 25 and compatible dependencies. Stop after completing Checkpoint 3.
````

## 4. Analysis core and MusicBrainz boundary

Purpose: complete only Checkpoint 4 against the reviewed design baseline.

Significant outcome: implemented immutable input/resolution contracts, exact cut Strategy, report Builder, analysis Facade, HTTP/JSON Adapter, bounded successful-lookup Proxy and worker wiring. Final Java 25 clean verification passed 66 deterministic tests with one live test intentionally skipped; a separately enabled live test passed and returned unresolved ambiguity without selecting a duration. Worker wiring startup also passed. Actual commands, observations and limitations are in `docs/testing.md`; pattern implementation evidence is in `docs/patterns.md`. No business REST/broker/UI features, formal refactoring, commits or tags were performed. Work stops before Checkpoint 5.

Actual request:

````text
Proceed with Checkpoint 4 of PART2_PLAN.md. Stop after completing Checkpoint 4.
````

## 5. Terminal-clear request during Checkpoint 4

Purpose: clear the terminal display; it did not cancel or replace the active Checkpoint 4 request.

Significant outcome: attempted PowerShell Clear-Host. The command runner has no interactive console handle, so clearing the display was unavailable; this was explained in chat. Checkpoint 4 work continued.

Actual request:

````text
cls
````

## 6. Complete initial distributed application and stop before refactoring

Purpose: execute only Checkpoint 5 using the reviewed design and repository guidance.

Significant outcome: implemented custom REST endpoints, strict JSON/message validation, in-memory State-based report ownership, the worker Command, confirmed RabbitMQ publication/manual acknowledgements, and the approved single-screen UI. Final clean verification passed 99 deterministic Java cases with three opt-in cases skipped; five JavaScript model checks passed. Separate real-broker/two-JVM fixture acceptance and normal-worker/live-MusicBrainz end-to-end checks passed. Browser checks covered Queued/start/completion, cuts/Apply, duplicates/order, stale revisions and delayed responses, partial/infeasible/empty outcomes, keyboard/mobile behavior and broker failure. Actual commands, observations, corrections and limits are in `docs/testing.md`. All seven patterns have source references. Checkpoint 5 includes a local implementation commit and `part2-initial` tag preserving the verified application. No push, formal refactoring or final tag is included; work stops for user review before Checkpoint 6.

Live-verification limitation: after the successful full-flow run, later healthy-API reruns failed as metadata became partially and then totally unavailable. A separate diagnostic returned MusicBrainz HTTP 503. The app preserved the specified partial/Failed behavior; the failed reruns are recorded as failures in `docs/testing.md`, and no automatic retry or fabricated success was introduced.

Actual request:

````text
Proceed with Checkpoint 5 of PART2_PLAN.md. Follow the approved design specifications and AGENTS.md. Stop after completing Checkpoint 5, and do not begin formal refactoring.
````

## 7. Implement the two approved Checkpoint 6 refactorings

Purpose: implement only the approved message-handling/outcome-mapping extraction and private Builder validation extraction, with real before/after evidence and regressions.

Significant outcome: added one concrete AnalysisJobProcessor, delegated execution/mapping from the consumer, and split the existing Builder branches into two private methods without changing contracts or validation order. Added characterization cases and passed 71 focused tests against the initial production code; the same 71 passed after refactoring, with the processor outcome assertions now requiring no AMQP scaffolding. Full Java 25 clean verification passed 111 deterministic cases with three opt-in cases skipped; the actual two-JVM RabbitMQ acceptance test passed separately, including unconfirmed terminal publication without acknowledgement. Updated only the affected UML portions and documentation; all three PlantUML sources passed syntax checks. Detailed evidence is in `docs/refactoring.md`. Preserved `part2-initial`; no new commit, push or `part2-final` was created. Work stops before Checkpoint 7.

Actual request:

````text
Proceed with Checkpoint 6 of PART2_PLAN.md.
I have added both refactorings in docs/refactoring.md. Implement both approved changes while preserving all seven design patterns, existing functionality, distributed architecture, and API/message contracts.
Run the required regression tests, update affected UML diagrams and documentation, and record actual before-and-after implementation evidence, maintainability benefits, and test results in docs/refactoring.md.
Preserve part2-initial, record the actual prompts, avoid unnecessary changes, and stop after completing Checkpoint 6.
````

## 8. Final Checkpoint 7 verification

Purpose: verify the completed distributed application against the professor's Part 2 requirements, finalize concise documentation and identify outstanding submission evidence without new features or Git publication.

Significant outcome: reread the original local assignment, verified all seven concrete pattern participants, REST/broker/public-API evidence and final message flow, and confirmed the refactored source matches the hashes recorded with passing Checkpoint 6 regressions. Reused 111 deterministic Java passes, the separate real-broker acceptance pass, earlier five JavaScript passes, browser checks and live API evidence; no new full-suite or public-service run is claimed. Updated README, checkpoint status, the final requirement matrix, pattern rationale, final code walkthrough and committed before/after references. Existing UML already represents the final implementation and required no regeneration. The required video is still missing; GitHub availability could not be freshly verified because DNS resolution failed. Existing cached origin/main matches HEAD. Preserved the initial tag and left the final tag absent. No application code, commit, push or tag was created. Stop for review with documentation changes local.

Actual request:

````text
Proceed with Checkpoint 7 of PART2_PLAN.md.

Perform final verification of Setlist Lab against the professor's Part 2 requirements.

- Verify all seven design patterns and their implementation locations.
- Verify the public MusicBrainz API, custom REST API, and RabbitMQ integration evidence.
- Confirm unit and acceptance test results.
- Finalize setup instructions, documentation, UML diagrams, refactoring evidence, and prompt history.
- Ensure README.md accurately reflects the completed application.
- Explain the final distributed code and message flow.

Reuse existing verification evidence where appropriate. Avoid redundant testing, unnecessary changes, or new features.

Report any remaining assignment requirements that are incomplete. Stop after final verification without committing, pushing, or creating tags.
````

## 9. Implement the approved close-duration matching adjustment

Purpose: implement the immediately preceding proposal: accept multiple exact matches as a labeled estimate only when all durations are valid and the full spread is at most two seconds, using the longest duration. This approves a behavior change after the original final audit.

Significant outcome: updated Adapter matching, propagated multipleMatchEstimate through cache values, Facade, report contracts and strict message decoding, and added per-entry UI explanation. Updated the affected requirements, use case, acceptance criteria, architecture, UI specification, plan and Class/Sequence UML. Java clean verification passed 124 deterministic cases with three opt-in skips; five JavaScript cases, JS syntax and all three UML syntax checks passed. Separate real-broker acceptance passed with new estimate/cut/provenance assertions. Rebuilt/restarted the two demo processes. A single live submission resolved Flatline to 219549ms as a multiple-match estimate, while the two other songs were unavailable; partial runtime/no cuts remained correct. Actual results and limitations are recorded in testing.md. Preserved all seven patterns and initial tag; no commit, push or tag created.

Actual request:

````text
Implement that change
````

## 10. Improve frequent lookup failures and remove per-track estimate text

Purpose: address frequent MusicBrainz lookup failures and display close-duration estimates like ordinary resolved tracks.

Significant outcome: added at most two retries for transient HTTP/network failures, rate-limited every attempt, respected bounded Retry-After instructions, increased connection/response timeouts to 10/15 seconds and added safe failure-category diagnostics. Permanent HTTP errors and invalid metadata are not retried. Removed the requested UI sentence while retaining matching and result metadata. Updated affected specifications, Sequence/Component UML and README. Final Java verification passed 132 deterministic cases with three opt-in skips; five JS checks, JS syntax and three UML syntax checks passed. Diagnostics exposed connection timeouts and HTTP 503s; the final live three-song distributed report resolved all durations and recovered two 503 responses automatically, with total 687549ms. A warm-cache 10-minute report correctly suggested only Flatline, retaining 468000ms. Actual partial/failed diagnostic attempts and successful final results are distinguished in testing.md. App remains running; no commit, push or tag created.

Actual request:

````text
Fix this problem, it is happening way too often, also get rid of this text "Estimated from multiple matching recordings within 2 seconds; longest duration used.", if this happens just display as usual.
````
