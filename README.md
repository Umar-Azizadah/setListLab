# Setlist Lab

CS3560 Part 2: a distributed concert setlist planner, separate from BytePets.

Final verification is complete for the implemented Part 2 application, including the two approved refactorings. One Maven project packages independent REST and worker JVMs. Open the browser to edit 3–5 tracks, lock/reorder entries, submit an asynchronous report, and optionally apply its suggested cuts. See the [architecture and final message flow](docs/architecture.md), [seven pattern implementations](docs/patterns.md), [verification evidence](docs/testing.md), and [before/after regression evidence](docs/refactoring.md).

Source: [Umar-Azizadah/setListLab on GitHub](https://github.com/Umar-Azizadah/setListLab). The [final requirement audit](docs/PART2_PLAN.md#assignment-requirements-and-evidence) identifies the remaining submission work. The required video has not been supplied or verified.

## Prerequisites and build

- JDK **25**, available as `java` (and `JAVA_HOME` if set must point to JDK 25).
- Docker Desktop running Linux containers with Docker Compose v2 for broker startup; core/boundary tests do not need a broker.
- Internet access for the initial Maven dependency and RabbitMQ image downloads.
- Node.js is optional, used only for the five browser-model tests and the delayed-response acceptance helper; there is no npm install or frontend build.

The Maven Wrapper pins Maven 3.9.16; no global Maven install is required. Spring Boot 3.5.16 supports Java 25 and manages JUnit 5 dependencies.

```powershell
.\mvnw.cmd --version
.\mvnw.cmd clean verify
```

On Linux/macOS use `sh ./mvnw clean verify`. Import `pom.xml` in IntelliJ and select JDK 25 for the project and Maven runner. Both classified JARs are runnable; the small unclassified JAR is not an application launcher.

## Local broker

For a fresh checkout, copy `.env.example` to `.env`, then replace the sample username/password. Keep an existing configured `.env`. `.env` is ignored by Git. Compose reads it automatically; Java does not, so export the same credentials in each application terminal.

```powershell
Copy-Item .env.example .env
# Edit .env before continuing.
docker compose up -d --wait
docker compose ps
```

RabbitMQ listens only on loopback: AMQP `127.0.0.1:5672`, management [http://127.0.0.1:15672](http://127.0.0.1:15672). Log in with your configured local credentials. Data uses a named volume. Changing initial broker credentials requires updating the existing broker user or intentionally recreating its data; changing `.env` alone does not change existing users.

## Start the two processes

In a REST terminal, export the values chosen in `.env` and run:

```powershell
$env:RABBITMQ_USERNAME = 'your-local-username'
$env:RABBITMQ_PASSWORD = 'your-local-password'
java -jar target/setlist-lab-0.1.0-SNAPSHOT-rest.jar
```

Start REST first. It binds `127.0.0.1:8080`, declares durable `analysis.requests` and `analysis.events`, and consumes report events. Open [Setlist Lab](http://127.0.0.1:8080/). An unavailable broker causes startup to fail clearly. Optional overrides: `REST_PORT`, `RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_VHOST` (default `/`). If 8080 is occupied, set `$env:REST_PORT = '18080'` before launching and open port 18080 instead; verification left the existing service on 8080 untouched.

In a separate worker terminal, export the same credentials and run:

```powershell
$env:RABBITMQ_USERNAME = 'your-local-username'
$env:RABBITMQ_PASSWORD = 'your-local-password'
java -jar target/setlist-lab-0.1.0-SNAPSHOT-worker.jar
```

The worker has no HTTP listener. Its consumer publishes Started, delegates Command execution/outcome mapping to AnalysisJobProcessor, and publishes Completed/Failed before acknowledging work. The Command still calls the Facade; track resolution uses the bounded proxy and identified/rate-limited MusicBrainz adapter. Neither process launches the other. In IntelliJ, run `com.setlistlab.rest.RestApplication` or `com.setlistlab.worker.WorkerApplication` with the same environment variables.

Use Ctrl+C in each terminal to stop its process. Stop the broker with `docker compose down`; this preserves its data volume. Reports are in memory: restarting REST loses all report records. A failed consumer connection stops rather than automatically recovering; restart the affected process deliberately when the broker is available. A disconnected event consumer can leave reports waiting, so watch process logs during the local demonstration. No exactly-once or REST restart recovery is promised.

## Stopped-worker demonstration

1. Start the broker and REST; leave the worker stopped.
2. Open the main screen, enter a valid setlist, and select Analyze. The report stays Queued.
3. Start the worker using the separate command above. The same report ID completes without resubmission. Processing may be brief between polls.
4. Review durations or unresolved reasons. Apply suggestions only if all durations resolve and the draft has not changed. Edit-and-undo still invalidates Apply for that report.

MusicBrainz can contain several recordings with identical title/artist. If the complete result's exact matches all have valid lengths differing by at most two seconds, the app uses the longest and displays its duration normally. Wider differences or any missing exact-match length remain ambiguous, with no cuts until every entry resolves. It does not select a specific recording. The illustrative 15:10 → 12:20 example is verified with explicitly synthetic test metadata, not claimed as the timing of a particular public recording.

## Core and MusicBrainz verification

The ordinary `clean verify` command runs deterministic Java tests and local HTTP fixtures; three live/broker test cases are opt-in. It covers core rules, REST validation, report State transitions, Command invocation, confirms/returns/timeouts, and acknowledgement ordering. No broker is required for these checks. If Node.js is installed, run `node --test src/test/js/editor-model.test.mjs` for the UI model checks.

To run the separate live smoke test:

```powershell
$env:MUSICBRAINZ_LIVE_TEST = 'true'
$env:MUSICBRAINZ_CONTACT = 'https://github.com/Umar-Azizadah/setListLab'
.\mvnw.cmd '-Dtest=MusicBrainzLiveTest' test
Remove-Item Env:MUSICBRAINZ_LIVE_TEST
```

`MUSICBRAINZ_CONTACT` configures the real project URL/contact in `SetlistLab/0.1 (...)`; the worker and live test default to this repository URL. Request starts, including retries, are spaced by at least 1.1 seconds. Connections have a ten-second timeout; each response has fifteen seconds. Transient HTTP 429/500/502/503/504 and network/timeouts get at most two retries, with two-/four-second waits and longer valid Retry-After instructions respected up to 30 seconds. Longer requested waits end the lookup instead of retrying early. Permanent HTTP errors and malformed metadata are not retried. Worker logs distinguish HTTP status, network/timeout and invalid metadata failures. A lookup may take longer while retrying; the report stays Processing. The actual live outcomes are recorded in `docs/testing.md`.

Public-service availability is external: during initial verification, a successful live run was followed by MusicBrainz 503 responses. A total outage yields Failed/LOOKUP_OUTAGE; mixed successful/unavailable lookups yield a completed partial report. Healthy-API smoke tests can fail during such outages; ordinary deterministic tests remain independent of that service.

## Real distributed acceptance tests

After `clean verify`, keep the broker running and export the same credentials in the test terminal. Create an isolated virtual host; replace `your-local-username` with the username from `.env`:

```powershell
docker compose exec -T rabbitmq rabbitmqctl add_vhost setlistlab-tests
docker compose exec -T rabbitmq rabbitmqctl set_permissions -p setlistlab-tests your-local-username '.*' '.*' '.*'
$env:RABBITMQ_VHOST = 'setlistlab-tests'
$env:RUN_BROKER_TESTS = 'true'
.\mvnw.cmd '-Dtest=DistributedFlowTest' test
Remove-Item Env:RUN_BROKER_TESTS
```

This launches separate REST and worker JVMs and communicates through the real broker. Only this test worker replaces MusicBrainz with fixture metadata; that class is in test sources and is excluded from application JARs. The harness refuses `/` and active consumers, and purges its two isolated queues. Its final fault-injection scenario deletes the test event queue; REST recreates it on the next startup.

For a separate complete flow using the normal packaged worker and real MusicBrainz:

```powershell
$env:RUN_LIVE_DISTRIBUTED_TEST = 'true'
.\mvnw.cmd '-Dtest=LiveDistributedFlowTest' test
Remove-Item Env:RUN_LIVE_DISTRIBUTED_TEST
Remove-Item Env:RABBITMQ_VHOST
```

Do not run these against a virtual host containing work you want to keep. No application process should already be using the test virtual host. Logs are local under ignored `.cache/integration/`; the harness stops its own JVMs. Test outcomes and browser acceptance observations are canonical in [testing.md](docs/testing.md).

## Checkpoint boundaries

The supplied [requirements](docs/requirements.md), [use cases](docs/use-cases.md), [acceptance criteria](docs/acceptance-criteria.md), [architecture](docs/architecture.md), [UI design](docs/ui-design.md), and [Class, Sequence and Component diagrams](docs/uml/) govern this implementation. The actual prompt log is in [docs/ai/prompts.md](docs/ai/prompts.md).

Checkpoint 7 verified the current source against the professor's Part 2 requirements and reused the unchanged implementation's passing regressions: 111 deterministic Java cases, the separate real-broker acceptance test, and earlier UI/live-API evidence. Three opt-in cases are skipped by the ordinary build; separately executed results and historical live-service failures are distinguished in `docs/testing.md`.

`part2-initial` preserves the initial application; the existing refactoring commit is `42c6401`. The required video and its submission link remain pending. The project's `part2-final` tag is also pending, deliberately deferred by the user. This verification creates no commit, push or tag; its documentation edits remain local until explicitly published. Stop here for review.
