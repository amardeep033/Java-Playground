# Event Relay — project context for architecture feedback

Context date: 24 November 2026. This document describes the implemented system and the changes I am considering. Planned features are explicitly labelled; they are not already implemented.

## Goal and scope

I am building Event Relay, a small webhook delivery platform similar in purpose to Svix, for an SDE3 job switch. I want a working public demo and architecture decisions I can explain and defend in interviews.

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

Both services currently use Java 21 and Spring Boot. The UI uses React/TypeScript. PostgreSQL and RabbitMQ are implemented. Redis and gRPC are not implemented.

| Component | Responsibility |
| --- | --- |
| Service A: receiver/API service | Customer and UI REST APIs, authentication, permissions, configuration, event acceptance, ingestion idempotency, dispatch outbox and delivery read projections |
| Service B: delivery worker | Consume delivery commands, send signed HTTP webhooks, store authoritative delivery/attempt state, handle retries and publish final outcomes |
| PostgreSQL | Separate `service_a` and `service_b` schemas; transactions, uniqueness, idempotency, history and durable checkpoints |
| RabbitMQ | Delivery commands, delayed retries, dead letters and completion notifications |
| React UI | Calls A; there are no dashboard/user APIs in B |

Normal flow:

```text
Customer/UI -> A -> A database + outbox -> RabbitMQ -> B -> customer webhook endpoint
                                                      |
                                                      v
A read projections <- RabbitMQ completion <- B database + outbox

A -- periodic private REST completion feed --> B  (repair/reconciliation)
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

A periodically calls B's private REST completion feed and reads only final records after a persisted `(finalized_at, delivery_id)` cursor. It imports complete attempts and final status, then commits the projection updates and cursor advancement together. Failure rolls back the page. Deduplication handles results already received through RabbitMQ; terminal outcomes cannot be overwritten by conflicting later messages.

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
| HTTP REST request threads | Up to 32 | Up to 16 for the private completion API |
| RabbitMQ listeners | 4 for completion updates | 4; each receives and executes webhook delivery |
| Scheduled workers | 2 shared threads for outbox and reconciliation | 1 outbox scheduler thread |

Outboxes poll every 250 ms; reconciliation defaults to 60 seconds. B currently has endpoint rate/concurrency gates in process memory; these do not enforce a global limit across B instances.

Existing tests cover auth and tenant isolation, idempotency, configuration updates, rejection tracking, dispatch snapshots, replay, attempt history and reconciliation rollback/repair, plus browser flows. No Java-versus-Rust benchmark or production capacity claim has been established.

There are four launch scripts: infrastructure, UI, A and B. RabbitMQ has a Docker setup; full application containerization, Nginx/HTTPS and cloud deployment remain unfinished. A standalone test webhook receiver can fail the first N attempts per delivery and then succeed.

## Remaining work and deliberately limited Redis scope

The original roadmap included caching, distributed limits, circuit breakers, telemetry and hosting. I now want to prioritize only additions that have a clear purpose.

| Proposed addition | Intended placement | Reason |
| --- | --- | --- |
| Redis ingestion rate limit | A, per application | Coordinate admission limits across A instances |
| Redis delivery rate limit | B, per endpoint | Coordinate outbound requests/second across B instances |
| Redis concurrency permits with expiry | B, per endpoint | Bound aggregate in-flight deliveries and recover permits after crashes |
| Endpoint circuit breaker | B; local state initially | Reduce calls to repeatedly failing endpoints; shared Redis state is optional |
| Metrics/traces/log correlation | Both services | Explain latency, retries, queue lag, failures and bottlenecks with evidence |
| Docker, Nginx/HTTPS and cloud deployment | Whole system | Produce an operational public demo within a small budget |

These are proposed, not implemented. Avoid configuration/auth caching until a measured bottleneck justifies its invalidation complexity. PostgreSQL remains authoritative for idempotency and state; RabbitMQ remains responsible for retry queues and DLQ.

The original roadmap also mentioned user-selectable pause/resume policies. Current behavior is fixed as described above; adding policy choices is optional scope to evaluate.

## Java/Rust and gRPC decisions under discussion

I want to demonstrate both Java and Rust by keeping A in Java and potentially rewriting B in Rust.

- Java/Spring fits A's security, validation, APIs and transactional business workflows.
- B is a focused boundary for demonstrating Rust async networking, concurrency control, ownership and error handling.
- Keep the Java B as a baseline during the rewrite; preserve wire formats, schema behavior, signing, retry/DLQ rules, idempotency, snapshots and reconciliation. Run equivalent tests against both, and normally deploy only one implementation.
- Two languages cost development time, two toolchains and more operational knowledge. Rust is not required for a delivery worker, nor is it automatically faster for this workload.
- Performance claims must come from comparable workloads and resource limits, measuring throughput, memory, CPU and latency. Java concurrency alternatives should be considered before claiming a language limitation.

A separate possible change is replacing only A-to-B REST reconciliation with gRPC: explicit Protobuf contracts, generated clients, deadlines and service authentication, preserving cursor pagination and full attempt history. Keep RabbitMQ for asynchronous dispatch/completions and HTTP for customer webhooks/UI APIs. The current periodic feed has no demonstrated performance problem; gRPC would be a contract/learning choice first.

Neither Rust nor gRPC is implemented yet. Treat them as separate changes so correctness and any performance differences can be evaluated independently. AI/RAG, ClickHouse, CDC/Kafka and other original Phase 3 ideas are outside the immediate scope.

## Feedback I want

Please review this as an SDE3 interview/demo project with limited time and budget:

1. Which remaining changes provide the most engineering/interview value, and which should I skip?
2. Is the Java A / Rust B split defensible given my explicit goal of demonstrating both languages? What objections should I be ready to answer honestly?
3. Is gRPC worth adding for this particular completion-feed use case, and when?
4. What is the smallest useful Redis design for limits and concurrency? How should outages, permit expiry and differing accepted configuration snapshots be handled?
5. How should a B circuit breaker interact with retries, DLQ and recovery without unnecessary complexity?
6. What failure scenarios, load tests and measurements would make the architecture credible?
7. What are the most important gaps before a safe, low-cost public demo?

Separate essential correctness fixes, useful showcase additions and optional enhancements. Do not assume planned features already exist, promise exactly-once external effects, invent benchmark results, or recommend technologies solely to increase the stack size. You have this description rather than the source code; ask for relevant code before making implementation-specific claims.
