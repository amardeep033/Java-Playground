# OpenTelemetry plan — execution baseline

Status: planning only. This document defines the two-phase implementation scope. Application implementation has not started. Once execution begins, freeze this document and record material deviations in `otel-deviations.md` rather than creating another plan.

## Goal

Demonstrate this flow for an SDE2 interview, then close the integration after two phases:

```text
HTTP → A → dispatch outbox → RabbitMQ → B → webhook
                                    B → completion outbox → RabbitMQ → A projection
```

Use one event subscribed to two endpoints. Both deliveries succeed on their first attempt. The resulting trace shows both branches and both completion updates in A under one trace ID.

Keep existing SQL-backed UI counts, audit records, incoming requests, deliveries, attempts, and business behavior. Telemetry supplements them.

## Implementation approach

| Concern | Approach |
| --- | --- |
| HTTP, JDBC, Spring RabbitMQ, outgoing HTTP | Automatic instrumentation with a pinned OpenTelemetry Java agent |
| Business-method spans | `@WithSpan` only where useful |
| Each outbox row | Explicit span with the extracted saved context as parent |
| Persist/restore propagation context | Explicit W3C propagation API |
| IDs and outcomes | Attributes on the relevant existing spans |
| Metrics | Micrometer → Prometheus; reuse Actuator HTTP measurements |
| Logs | Existing SLF4J with active trace/span correlation |

One tracing bootstrap path: do not add the OTel Spring Boot starter alongside the agent. Do not combine tracing annotation stacks or duplicate automatic spans. The earlier S1–S21 diagram describes visibility, not an exact span count.

## Phase 1 — complete happy-path trace

### 1. Establish the automatic baseline

- Pin compatible agent/API/annotation versions. Run Jaeger locally with OTLP ingestion, distinct A/B service names, and 100% sampling for this local demo.
- Attach the agent to both service launch paths. Verify server HTTP, JDBC, Spring RabbitMQ, and webhook HTTP-client spans.
- Check context propagation through the webhook sender's executor/thread handoff.
- Inspect the actual consumer trace relationships before building the outbox integration.

Consumer gate: each single-message processing span must continue the propagated trace ID. A link to another trace alone does not satisfy this demo.

Timebox consumer behavior investigation to two focused hours, using this order:

1. Inspect documented messaging settings and actual headers for the pinned configuration.
2. Check version-specific behavior and evaluate a documented compatible version if needed.
3. Only then consider manual extraction and an explicitly parented listener processing span, disabling overlapping automatic consumer instrumentation first. Record ownership and verify that any broader disablement does not silently remove needed producer propagation.

Do not stack manual processing beneath an automatic linked trace and call it continuity. If unresolved within the timebox, reassess the implementation effort rather than expanding scope silently.

### 2. Preserve context across both outboxes

Add nullable `traceparent` and `tracestate` to:

- `service_a.outbox_messages`
- `service_b.outbox_messages`

Both services currently initialize `db/schema.sql` at startup with `spring.sql.init.mode=always`; neither POM declares Flyway/Liquibase. Update fresh-install definitions and include idempotent `ALTER TABLE ... ADD COLUMN IF NOT EXISTS` upgrades for existing databases. Run both paths for each service: initialize a fresh database, and upgrade an existing database containing outbox rows without the new fields. Repeat initialization to verify idempotency, confirm old rows remain readable, and confirm null context does not block publication. Startup must succeed in all cases. Existing rows need no backfill.

```text
Enqueue inside the existing business transaction:
  inject the active W3C trace context
  persist it alongside the outbox payload

For each claimed outbox row:
  extract its saved context from a root/empty base context
  start a new outbox-processing span using that parent
  make the span current within a row-local scope
  publish through instrumented RabbitTemplate
  wait for confirmation and check unroutable returns
  update the row result
  close scope and end span in every path
```

- Each row gets a new span ID; the saved span is its parent, even if already ended.
- Never use one scheduler context for all rows. Always close each scope before the next row.
- The agent owns RabbitMQ header injection/extraction. Do not manually inject a competing parent.
- Keep the existing five-second confirmation timeout and interruption handling. That timeout begins after `send()` returns, not at the start of the whole operation; check send/connection bounds separately.
- End spans in `finally`, including when failure bookkeeping throws. Distinguish publication failure from failure to mark an already-published row.
- Optional trace metadata must not block business delivery. Missing/invalid context falls back to a new trace.

### 3. Add minimum business identity

Add `event_relay.event.id` and `event_relay.delivery.id` when available. Preserve existing message IDs and standard messaging identity attributes.

For event E1: endpoint EP1 gets delivery D1 and dispatch message M1; EP2 gets D2/M2. Completion messages are M3/M4. All branches share the trace ID and event ID. Do not overwrite one delivery attribute repeatedly on a span covering both branches; attach destination identity to per-delivery operations or span events.

### Phase 1 done

- One submission with two endpoints produces one trace ID covering ingestion, both dispatch outbox workers, broker sends/consumers, both webhook calls, both completion outbox workers, and A's completion processing.
- E1 is identifiable; D1/D2 and their message identities remain distinct.
- Both webhooks succeed on attempt 1 and both projections in A show success.
- No duplicate transport instrumentation and no HTTP span held open while waiting for asynchronous completion.
- Save one example trace and the effective configuration as implementation evidence. Do not begin metrics before this gate passes.

## Phase 2 — three metric groups, minimal enrichment, four negative paths

### Metrics: three groups only

First inventory agent and Actuator/Micrometer measurements, labels, units, and exporters. Choose one owner per measurement. Disable redundant agent metric export for this Micrometer → Prometheus setup and verify the effective configuration.

| Group | Implementation | Custom name if needed |
| --- | --- | --- |
| HTTP duration | Reuse Actuator server timer and its count/status measurements | Retain the standard name |
| Oldest unpublished outbox age | Gauges for dispatch and completion, zero when empty | `event_relay.dispatch_outbox.oldest_unpublished_age`, `event_relay.completion_outbox.oldest_unpublished_age` |
| Webhook attempt timer | Duration plus count by bounded outcome/status class; count comes from the timer | `event_relay.webhook.attempt.duration` |

Three groups can produce multiple time series; do not introduce extra success/failure counters for observations already counted by the timer.

Rules:

- Custom duration/age measurements use seconds. Prometheus export may normalize names and units.
- B has no purpose column; use its existing exact `exchange_name` + `routing_key` pairs to distinguish completion messages from retry messages. Required gauge verification: create an older unpublished retry row and a newer unpublished completion row, and confirm completion age follows only the completion row. Also verify retry-only rows yield zero completion backlog age after a successful query. Do not add a purpose column without a real need.
- Refresh backlog gauges at a modest interval. Concrete failure policy: publish `NaN` before the first successful refresh and after a failed refresh; replace it with a new age only after the next successful query. Log a sanitized refresh warning. Configure the view to show unavailable/no data, never convert it to zero. Zero means a successful query found no matching unpublished rows. This avoids adding a fourth metric group solely for refresh health. Do not sum identical database-wide gauges across replicas.
- Webhook outcomes distinguish success, HTTP failure, timeout, network failure, and local policy failure as applicable; use a no-response status value where necessary. Pre-send deferrals are not attempts.
- Define the application attempt timer as a distinct business boundary if it includes work beyond the instrumented HTTP request. If an enclosing attempt span is needed to represent business failures, give it exactly the same start/end boundary and outcome classification as this timer. Keep the automatic HTTP-client span nested within that boundary. Do not duplicate an equivalent existing HTTP measurement.
- No trace, request, event, delivery, application, endpoint, or raw URL metric labels.

Prometheus and a few basic panels are sufficient. Grafana is optional; do not polish a dashboard. No end-to-end duration instrument or commit-hook business counters in this scope. Use the trace to investigate elapsed time for the successful flow.

### Enrichment: only these additions

- `@WithSpan("event.accept")` at the ingestion business boundary.
- Application ID, endpoint ID, and attempt number where relevant; existing request ID on ingestion.
- Active trace/span IDs in operational logs. Reuse existing log events or add a small number of useful failure events; do not log every span.
- Verify `@WithSpan` interaction with `@Transactional`: `event.accept` describes method execution, not proof that commit succeeded.
- Exclude payloads, secrets, credentials, cookies, and credential-bearing URLs from telemetry. Trace context is diagnostic, never authorization.

### Negative paths: four required checks

| Check | Required result |
| --- | --- |
| Missing or malformed outbox context | Business processing proceeds under a new trace; scopes close |
| Rows from different traces in one poll | Each row restores its own context; no leakage into the next row |
| Failing webhook: controlled HTTP failure or timeout | The failed business attempt is identifiable in the trace and timer outcome; existing retry behavior remains unchanged |
| Broker nack or confirmation timeout | Failure appears on the outbox span; scope closes; existing recovery behavior remains unchanged |

For the failing webhook, verify the client span's status according to HTTP instrumentation conventions. A 4xx response is not automatically an error for every HTTP-client convention: use an enclosing attempt span/status or event where needed to represent the platform's business failure without rewriting standard HTTP semantics. A controlled 5xx or timeout is the simplest demo case.

Only demonstrate the first failed webhook attempt; do not redesign tracing for automatic retries, replay, or reconciliation. Run mixed-trace and missing-context checks early while implementing outbox handling, even though final acceptance is in Phase 2.

Bonus if quick: stop Jaeger and confirm application processing continues. Exported spans may be lost; never promise complete traces after arbitrary hard kills.

### Phase 2 done — close the integration

- Phase 1's two-endpoint scenario still passes.
- All three metric groups are exposed and inspectable, with bounded labels and verified ownership.
- The listed enrichment and log correlation work.
- All four negative-path checks pass; existing business/idempotency behavior is preserved.
- Record the demo commands, pinned configuration, and verification results.

Once these criteria pass, close this integration. Move additional requests to separate work rather than extending these phases.

## Backlog — explicitly outside these two phases

- End-to-end metrics and commit-aware business counters.
- Full original metrics catalogue, alerts, capacity benchmarking, and runtime dashboards.
- Dedicated automatic retry, manual replay, and reconciliation trace design.
- Worker-crash recovery demo beyond existing business tests.
- Collector, centralized logging backend, and dashboard polish.
- Production sampling/retention tuning. Interview answer: use parent-based sampling with a lower ratio for new root traces, consistently across services; inherited sampling and retention must be considered for delayed work.
- Trace-link policy for very long retries: a saved parent can outlive retention; links do not restore expired trace data.

## Execution order and evidence

1. Pin the agent, start Jaeger, attach to A/B, and run one event with two endpoints. Capture the automatic baseline before adding outbox changes.
2. Inspect consumer span relationships. Use the two-hour investigation only if the baseline fails the consumer gate; record the effective configuration and instrumentation ownership.
3. Add both outbox schema upgrades, enqueue injection, and per-row spans. Verify fresh/existing databases in both services. Run missing/malformed-context and mixed-trace checks during development.
4. Add event/delivery identity, repeat the successful two-endpoint scenario, and pass every Phase 1 criterion. Save the example trace before starting Phase 2.
5. Inventory metrics ownership, then implement the three groups, listed enrichment, and remaining negative paths. Verify gauge classification, refresh-failure behavior, and matching attempt-span/timer boundaries where applicable.
6. Re-run the happy path, record results, and close the integration. Enrichment should fit roughly half a day; no dashboard polishing.

Keep implementation evidence in `docs/refernces/otel-evidence/`: baseline/final trace exports or screenshots, trace ID, effective non-secret configuration and pinned versions, reproducible commands, and concise pass/fail results. Never store credentials or customer payloads. Evidence should show the observed span tree rather than reconstructing the conceptual S1–S21 diagram.

Create `docs/refernces/otel-deviations.md` only if needed. Each entry records the date, actual behavior, deviation, reason, verification, and any remaining work. Do not mark a required criterion complete without evidence. Scope changes require an explicit decision; the deviation log does not silently authorize additional features.

If time runs short, report which criteria remain rather than declaring incomplete work finished. Jaeger tracing is the primary interview demonstration.

## References

- [Original span and metrics discussion](otel)
