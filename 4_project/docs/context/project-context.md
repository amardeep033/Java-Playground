# Event Relay — project context for architecture feedback

Context date: 11 December 2026. This document describes the current implementation. Optional future work is labelled separately. See the linked source inventories, API contracts and schema references for details.

## Goal and scope

I am building Event Relay, a small webhook delivery platform similar in purpose to Svix, for an SDE2 job switch. I want a working public demo and architecture decisions I can explain and defend in interviews.

I also want to demonstrate both Java and Rust. This is an explicit learning/showcase goal, not evidence that Rust is required for performance.

Constraints: solo project, limited implementation time, avoid unnecessary infrastructure, target hosting budget around INR 2,000/month. That budget is a target, not a verified deployment estimate. Prefer a few complete, tested capabilities over many partially implemented technologies.

## Product and tenancy

A customer signs up with their name, company name, email and password. This creates a company/client and its first ADMIN.

- One client has multiple applications and multiple users.
- Each user belongs to exactly one client. `users.role` contains ADMIN or USER.
- ADMIN manages company accounts, roles, app mappings and all company applications.
- USER accesses only explicitly mapped applications.
- Keep at least one ADMIN per company. There is no developer/platform role or global admin UI.
- Enforce company, role and application access on the backend, with live permission checks.

Applications have API keys, event types and webhook endpoints. Endpoints subscribe to event types and have a URL, signing secret, rate limit, concurrency limit, timeout and maximum attempts. The dashboard supports configuration, submitting events, inspecting incoming requests/events/deliveries/attempts, dead letters, replay and audit logs.

## Current architecture

Both services currently use Java 21 and Spring Boot. The UI uses React/TypeScript. PostgreSQL, RabbitMQ, Redis controls, private gRPC reconciliation, and the two-phase OpenTelemetry integration are implemented. Rust remains optional future work.

| Component | Responsibility |
| --- | --- |
| Service A: receiver/API service | Customer and UI REST APIs, authentication, permissions, configuration, event acceptance, ingestion idempotency, dispatch outbox and delivery read projections |
| Service B: delivery worker | Consume delivery commands, send signed HTTP webhooks, store authoritative delivery/attempt state, handle retries and publish final outcomes |
| PostgreSQL | Separate `service_a` and `service_b` schemas; transactions, uniqueness, idempotency, history and durable checkpoints |
| RabbitMQ | Delivery commands, delayed retries, dead letters and completion notifications |
| Redis | Shared per-application ingestion limits; per-endpoint webhook rate limits, leased concurrency permits and circuit breaker state |
| Private gRPC | A reads B's final completion feed for reconciliation; versioned Protobuf, bearer authentication and deadlines |
| Observability | Java-agent tracing to Jaeger; Micrometer metrics to Prometheus; active trace/span IDs in application logs |
| React UI | Calls A; there are no dashboard/user APIs in B |

Normal flow:

```text
Customer/UI -> A -> A database + outbox -> RabbitMQ -> B -> customer webhook endpoint
                                                      |
                                                      v
A read projections <- RabbitMQ completion <- B database + outbox

A -- periodic private gRPC completion feed --> B  (repair/reconciliation)
```

The split isolates slow customer HTTP endpoints from event ingestion and permits independent scaling. RabbitMQ buffers work; outboxes close the gap between database commits and publishing. This is delivery with retries and deduplication, not an end-to-end exactly-once guarantee.

## Event acceptance and delivery guarantees

1. A records sanitized submission metadata in `incoming_requests`, including rejected requests. No raw body or credential/header values are stored there.
2. Accepted submissions require an idempotency key. A stores the original business payload in `received_events`; repeated equivalent submissions return the same receipt, while conflicting key reuse is rejected.
3. For each eligible subscribed endpoint, A creates a delivery projection and a complete dispatch command in its outbox. Accepted event, initial delivery records and commands commit in the same transaction.
4. Commands contain immutable snapshots of destination URL, webhook body, delivery settings and encrypted signing credential. Later configuration edits cannot alter accepted deliveries or their retries.
5. B uses its inbox and delivery state to handle duplicate broker commands. Delivery results, attempt history and outgoing retry/completion messages commit together.
6. B sends signed HTTP requests with a delivery ID as the webhook idempotency key. The customer must deduplicate side effects: a timeout may occur after the customer has already processed a request.
7. B owns retries. It publishes retry commands to a TTL retry queue, which routes expired messages back to the main delivery queue. Permanent/exhausted failures go to the DLQ.
8. B emits completion notifications only for final SUCCEEDED/DEAD outcomes. These include complete attempt history; A remains PENDING during B's internal retries.

The business payload appearing in both `received_events` and outbox commands is intentional: the first is event history; the second is the exact dispatch instruction. One event can produce multiple destination-specific commands.

Manual replay is separate from automatic retry. It uses a new delivery ID and replay idempotency key, keeps the original event reference, and links to the failed delivery through `replay_of_id`. Replay uses the original webhook body and current eligible endpoint configuration. It does not mutate the failed delivery into success.

## Reconciliation and multiple instances

B's database is the authoritative delivery state; A's delivery and attempt tables are read projections for the dashboard.

A periodically calls B's private gRPC completion feed and reads only final records after a persisted `(finalized_at, delivery_id)` cursor. It imports complete attempts and final status, then commits the projection updates and cursor advancement together. Failure rolls back the page. Deduplication handles results already received through RabbitMQ; terminal outcomes cannot be overwritten by conflicting later messages.

A short database advisory transaction lock orders B's finalization timestamps to prevent a later-committing record from appearing behind an advanced cursor. This lock does not cover the outbound HTTP request.

Multiple B instances share B's database, so any B instance can serve the complete feed. Multiple A instances coordinate reconciliation through the locked cursor row. A production deployment would put B's internal address behind service discovery/load balancing.

## Configuration, history and authentication

- Inactive app: reject new event submissions and new replays; leave child activation flags unchanged.
- Inactive event type: reject new submissions of that type and related replays.
- Inactive endpoint: skip it as a destination for new events and block its replay.
- Already accepted work continues with saved settings. Equivalent resubmissions using an accepted idempotency key return the existing receipt even after a pause. Reactivation does not automatically resubmit rejected requests or replay failures.
- Endpoint configuration changes update in place; no endpoint configuration version tables. Audit logs capture relevant changes without secret values.
- Deletable configuration/account resources use soft deletion. Event/delivery/attempt history is retained and has no user deletion API. Removing an account does not delete its company's apps.
- Customer API keys are hashed; signing credentials are encrypted at rest. Secrets are excluded from logs, audit values and history responses.
- Dashboard authentication uses short-lived JWTs in HttpOnly SameSite=Lax cookies, with CSRF protection for cookie-authenticated writes.
- Refresh tokens are random opaque cookies; only hashes are stored. Rotate on use, revoke the family on reuse/logout, and revoke all user families on password changes/account deletion. Family lifetime is capped at 30 days; renewed access JWTs cannot outlive that family expiry.
- Access JWTs expire independently. Authorization still checks live account/company/role/app access.
- The event and monitoring/replay routes support API-key callers or dashboard JWT authentication. An explicit invalid API key never falls back to the cookie. Revoking keys does not cancel accepted work or remove dashboard access.

## Code and operational state

A is organized by feature: `apikey`, `application`, `auth`, `endpoint`, `event`, `eventtype`, `ingress`, `monitoring`, `workspace`, `delivery`, plus shared infrastructure in `common`.

Shared application locks coordinate ingestion, configuration mutations and parent deletion. Domain services own transactions; application deletion cleans up dependent configuration atomically. Delivery projection writes belong to `delivery/persistence`; the ingress controller uses an ingress service. Configuration snapshots are exposed through an internal endpoint read boundary.

Current defaults per instance:

| Work | A | B |
| --- | --- | --- |
| Tomcat request threads | Up to 32 | Up to 16; the completion feed uses a separate gRPC listener |
| RabbitMQ listeners | 4 for completion updates | 4; each receives and executes webhook delivery |
| Scheduled workers | 2 shared threads for outbox, reconciliation and outbox-age refresh | 1 shared thread for outbox and outbox-age refresh |

Outboxes poll every 250 ms; reconciliation defaults to 60 seconds. Cached outbox-age gauges refresh every 5 seconds. Redis coordinates rate limits, concurrency and circuit state across instances; its state loss and lease expiry impose the limits described below.

Existing tests cover auth and tenant isolation, idempotency, configuration updates, rejection tracking, dispatch snapshots, replay, attempt history and reconciliation rollback/repair, plus browser flows. No Java-versus-Rust benchmark or production capacity claim has been established.

Launch scripts start infrastructure (RabbitMQ and Redis), UI, A and B. Additional scripts set up Jaeger/its pinned agent, Prometheus and standalone webhook test receivers. Full application containerization, Nginx/HTTPS and cloud deployment remain unfinished. A test receiver can fail the first N attempts per delivery and then succeed.

## Implemented Redis controls

- A uses a shared per-application token bucket, including authenticated idempotent resubmissions. Depletion returns HTTP 429; Redis failure returns HTTP 503.
- B uses a shared per-endpoint token bucket, owned concurrency permits with expiry, and a circuit breaker with one leased half-open probe. Circuit defaults are five consecutive endpoint failures and a 30-second open period.
- Rate, concurrency and circuit deferrals use processing retry queues without spending a webhook attempt or incrementing the processing error count. Redis acquisition failures follow the bounded processing-error retry path.
- Concurrency and half-open probe leases default to 120 seconds. Leases are not renewed; long pauses, operations outliving leases and Redis state loss can temporarily weaken coordination. Results recorded in Redis are not atomic with PostgreSQL commits.
- Delivery commands retain their accepted configuration snapshots, so different limits can coexist for one endpoint. Redis is coordination state; PostgreSQL retains business history/idempotency and RabbitMQ owns retry queues/DLQ. Configuration/auth caching has not been added.

See the [repository README](../../README.md) for settings, outage behavior and recovery limits.

## Implemented tracing, metrics and logs

The verified interview scenario is one event with two endpoints, both succeeding on attempt 1: one trace ID covers HTTP ingestion, both dispatch outbox workers, RabbitMQ sends/consumers, webhook calls, both completion outbox workers and A's projection processing.

- Both services use the pinned OpenTelemetry Java agent 2.33.1, with automatic HTTP, JDBC and RabbitMQ instrumentation. There is one tracing bootstrap path; no additional OTel Spring Boot starter. Local sampling is 100%; `OTEL_SEMCONV_STABILITY_OPT_IN=http` preserves the verified single-message consumer parent relationships.
- Both outboxes save nullable W3C `traceparent`/`tracestate` alongside business payloads in the existing transaction. Each claimed row restores its own parent from a root context and starts a new `outbox.process` span. Scopes close per row; missing/malformed context starts a new trace. Broker confirms/returns and row updates are inside the worker span; the existing five-second confirmation wait starts after send returns.
- `@WithSpan("event.accept")` describes ingestion method execution, not proof of transaction commit. B's `@WithSpan("webhook.attempt")` and its timer cover the same business attempt boundary, including destination/signing policy and HTTP work.
- Trace/span IDs identify execution. Existing request/event/delivery/message/application/endpoint IDs retain their business meanings and enrich relevant spans. The request ID is `incoming_requests.id`; no extra generic correlation UUID is added. IDs are excluded from metric labels.
- Only three metric groups are in scope: Actuator HTTP duration/count/status, cached oldest unpublished outbox age (A dispatch, B completion), and B webhook attempt duration/count by bounded outcome/status class. Micrometer exports to Prometheus; agent metric and log exporters are disabled. SLF4J output carries active trace/span IDs.
- Gauge refresh failure and initial unknown state produce `NaN`; a successful empty query produces zero seconds. Exact exchange/routing-key filters exclude B retry rows from completion age. Database-wide observations must not be summed across replicas.
- SQL-backed UI counts, audit logs, incoming-request history, delivery history and attempts remain authoritative business records. Traces live in Jaeger and scraped metrics in Prometheus; neither replaces SQL history. Payloads and credentials are excluded from telemetry.

Local listeners:

| Purpose | Default address | Access |
| --- | --- | --- |
| A product API | `localhost:8081` | Existing cookie/API-key authentication and authorization |
| B internal HTTP listener | `127.0.0.1:8082` | No dashboard/user APIs |
| B completion gRPC | `127.0.0.1:9092` | Internal bearer metadata; non-loopback binds require TLS |
| A/B health and Prometheus | `127.0.0.1:9081` / `127.0.0.1:9082` | Read-only `/actuator/health`, `/actuator/prometheus`; no login on local management endpoints |
| Jaeger UI / OTLP HTTP | `127.0.0.1:16686` / `127.0.0.1:4318` | Local development tooling |
| Prometheus | `127.0.0.1:9090` | Local query UI and scraper |

Run `bash scripts/setup_otel.sh` before the A/B launch scripts; `OTEL_ENABLED=false` disables agent attachment. `bash scripts/setup_metrics.sh` starts the local Prometheus setup. See the [frozen plan](../refernces/otel_plan.md) and [implementation/verification log](../refernces/otel-deviations.md). The plan names `docs/refernces/otel-evidence/` as the export destination; that directory is not present in this checkout.

The 9 December implementation log records both Java suites, UI unit/build checks, the combined A+B+UI run with 15 passing browser tests, the two-endpoint connected trace, schema upgrades, mixed-trace and missing/malformed-context rows, webhook failure, broker confirmation timeout, gauge filtering/failure behavior, and deferred commit rollback. These are recorded results, not a new test run performed when updating this context.

## Remaining scope

Public hosting, containerization, Nginx/HTTPS and production sampling/retention remain future work. End-to-end metric instruments, the full reliability metric catalogue, retry/replay/reconciliation trace design, Collector, centralized logs and alerts are outside the closed two-phase scope. Local 100% sampling is not a production policy; parent-based sampling with a lower root ratio would need consistent configuration and delayed-work retention analysis.

The original roadmap mentioned user-selectable pause/resume policies. Current behavior is fixed as described above; adding policy choices is optional.

## Optional Rust worker and existing gRPC boundary

I want to demonstrate both Java and Rust by keeping A in Java and potentially rewriting B in Rust.

- Java/Spring fits A's security, validation, APIs and transactional business workflows.
- B is a focused boundary for demonstrating Rust async networking, concurrency control, ownership and error handling.
- Keep the Java B as a baseline during the rewrite; preserve wire formats, schema behavior, signing, retry/DLQ rules, idempotency, snapshots and reconciliation. Run equivalent tests against both, and normally deploy only one implementation.
- Two languages cost development time, two toolchains and more operational knowledge. Rust is not required for a delivery worker, nor is it automatically faster for this workload.
- Performance claims must come from comparable workloads and resource limits, measuring throughput, memory, CPU and latency. Java concurrency alternatives should be considered before claiming a language limitation.

A-to-B reconciliation uses gRPC with versioned Protobuf contracts, generated clients, deadlines and service authentication, preserving cursor pagination and full attempt history. RabbitMQ remains responsible for asynchronous dispatch/completions and HTTP for customer webhooks/UI APIs.

gRPC reconciliation is implemented; the Rust rewrite is not. Evaluate any rewrite separately against the current Java baseline. AI/RAG, ClickHouse, CDC/Kafka and other original Phase 3 ideas are outside the immediate scope.

## Feedback I want

Please review this as an SDE2 interview/demo project with limited time and budget:

1. Which remaining changes provide the most engineering/interview value, and which should I skip?
2. Is the Java A / Rust B split defensible given my explicit goal of demonstrating both languages? What objections should I be ready to answer honestly?
3. Are the existing gRPC feed, cursor/commit rules and deployment boundaries sufficient for reconciliation?
4. Which failure and load tests would best validate the implemented Redis limits, permit expiry and differing accepted configuration snapshots?
5. What gaps remain in the shared circuit breaker, retry/DLQ and operator recovery behavior?
6. What failure scenarios, load tests and measurements would make the architecture credible?
7. What are the most important gaps before a safe, low-cost public demo?

Separate essential correctness fixes, useful showcase additions and optional enhancements. Do not assume planned features already exist, promise exactly-once external effects, invent benchmark results, or recommend technologies solely to increase the stack size. You have this description rather than the source code; ask for relevant code before making implementation-specific claims.

## Context references

- [A API](service-a-api.md) and [B internal/management interfaces](service-b-api.md).
- [A schema](service-a-tables.md) and [B schema](service-b-tables.md).
- [A source inventory](service-a-file-tree.md) and [B source inventory](service-b-file-tree.md).
- [UI rules](ui-rules.md). `0_idea` is the original roadmap, not a current implementation inventory.
