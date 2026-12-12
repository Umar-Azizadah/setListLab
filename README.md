# Setlist Lab

CS3560 Part 2: a distributed concert setlist planner, separate from BytePets.

Current implementation: Checkpoint 3 scaffold only. One Maven project packages separate REST and non-web worker JVMs. REST declares the two RabbitMQ queues. Analysis, MusicBrainz, REST business endpoints, consumers and the browser screen are later checkpoints; `/` currently returns 404. See the [plan](docs/PART2_PLAN.md), [architecture](docs/architecture.md), and [verification record](docs/testing.md).

## Prerequisites and build

- JDK **25**, available as `java` (and `JAVA_HOME` if set must point to JDK 25).
- Docker Desktop running Linux containers with Docker Compose v2.
- Internet access for the initial Maven dependency and RabbitMQ image downloads.

The Maven Wrapper pins Maven 3.9.16; no global Maven install is required. Spring Boot 3.5.16 supports Java 25 and manages JUnit 5 dependencies.

```powershell
.\mvnw.cmd --version
.\mvnw.cmd clean verify
```

On Linux/macOS use `sh ./mvnw clean verify`. Import `pom.xml` in IntelliJ and select JDK 25 for the project and Maven runner. Both classified JARs are runnable; the small unclassified JAR is not an application launcher.

## Local broker

Copy `.env.example` to `.env`, then replace the sample username/password. `.env` is ignored by Git. Compose reads it automatically; Java does not, so export the same credentials in each application terminal.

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

REST binds `127.0.0.1:8080` and declares durable `analysis.requests` and `analysis.events`. An unavailable broker causes startup to fail clearly. Optional overrides: `REST_PORT`, `RABBITMQ_HOST`, `RABBITMQ_PORT`. If 8080 is occupied, set `$env:REST_PORT = '18080'` before launching; startup verification used this override without stopping the existing service.

In a separate worker terminal, export the same credentials and run:

```powershell
$env:RABBITMQ_USERNAME = 'your-local-username'
$env:RABBITMQ_PASSWORD = 'your-local-password'
java -jar target/setlist-lab-0.1.0-SNAPSHOT-worker.jar
```

The worker stays running without an HTTP listener and scans only its own package. At this checkpoint it is idle: it does not yet consume messages or connect to MusicBrainz. Neither process launches the other. In IntelliJ, run `com.setlistlab.rest.RestApplication` or `com.setlistlab.worker.WorkerApplication` with the same environment variables.

Use Ctrl+C in each terminal to stop its process. Stop the broker with `docker compose down`; this preserves its data volume. Reports will be in memory in the future implementation, so restarting REST will lose them.

## Checkpoint boundaries

The supplied [requirements](docs/requirements.md), [use cases](docs/use-cases.md), [acceptance criteria](docs/acceptance-criteria.md), [architecture](docs/architecture.md), [UI design](docs/ui-design.md), and [Class, Sequence and Component diagrams](docs/uml/) govern later implementation. Required build/startup verification does not establish that any feature acceptance scenario passes. The actual prompt log is in [docs/ai/prompts.md](docs/ai/prompts.md).

Checkpoint 4 requires a new explicit request. Formal refactoring remains user-directed after the verified initial application is tagged `part2-initial`; the final verified version will be tagged `part2-final`. No tags or commits are created automatically.
