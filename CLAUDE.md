# ModuDrive API

Cloud-drive backend: Java 25, Spring Boot 4, Spring Cloud 2025, Gradle multi-module microservices.

## Layout

| Path | What |
|------|------|
| `services/<name>-service/` | The 7 services below. Package root `com.moduDrive.<name>` |
| `common/core` | Stereotypes (`@UseCase`, `@WebAdapter`, ...), `ApiResponse`, `BusinessException`, `SelfValidating` |
| `common/api`, `common/event` | Cross-service DTOs; events and queue names, packaged by the **producing** service |
| `common/infrastructure/*` | jpa, messaging (outbox, idempotency), sqs, redis, resilience4j, spring-cloud (Feign), swagger, observability |
| `.docker/` | Compose files (services, infra, observability), the shared `Dockerfile`, `.env` |
| `.infra/` | Terraform for the AWS demo stack |
| `.docs/spec/` | Feature specs. Source of truth for behavior |
| `.docs/guide/` | How-it-works docs. The code is the source of truth |
| `.docs/perf-test/`, `.docs/fault-test/` | Test results; the scripts are in `.scripts/` |

| Service | Port | Role |
|---------|------|------|
| gateway | 10001 | Routing, session check, CSRF. WebFlux, not hexagonal |
| member | 10010 | Sign-up, lookup, password check |
| auth | 10011 | Login, Redis sessions, new-device verification |
| file | 10012 | File metadata, versions, folders, sharing |
| storage | 10013 | S3 blocks: presigned upload URLs, download, zip |
| mail | 10014 | Sends mail (SQS consumer) |
| notification | 10015 | In-app notifications (SQS consumer + API) |

There is no service registry: calls go to fixed URLs, `clients.<service>.url` in `application.yml`.

## Commands

Run from the repo root with Docker running. Infra needs `LOCALSTACK_AUTH_TOKEN` in `.docker/.env`.

| Command | What |
|---------|------|
| `./gradlew build` | Compile and run all tests |
| `./gradlew :services:file-service:test --tests '*DeleteFileServiceTest'` | One test class |
| `make infra` / `make observability` | Start only Postgres, Redis, LocalStack, Mailpit / the monitoring stack |
| `make service` | Test, build and start everything |
| `make file` (or `member`, `auth`, ...) | Test, build and restart one service |
| `make reset` | **Deletes all local data**, then starts everything. Ask the user first |

Local Swagger UI for all services: http://localhost:10001/swagger-ui.html

## Rules

- Read the feature's spec before coding. To change behavior, change the spec first.
- Never edit an applied migration (`db/migration`, `db/seed`), not even a comment. Read
  `.docs/guide/001-db-migration.md` before changing an entity or the schema.
- Publish events through the outbox (`OutboxEventRecorder` inside `@Transactional`), never straight to SQS.
- Never commit secrets. A new variable also goes in `.docker/.env.example`, without its value.
- Spring Boot 4 differs from older versions. Check the docs before relying on memory.

| When | Skill |
|------|-------|
| Writing production code in a service | `hexagonal-architecture` |
| Writing or editing tests | `test-writing` |
| Adding a log call or a catch block | `logging` |
| Writing or editing a comment in any file | `comments` |

## Workflow

The user types `/land` for issue → branch → commit → review → PR → CI → merge into `dev`. Issue, branch, commit and PR format:

@.github/CONTRIBUTING.md
