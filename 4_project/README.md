# Event Relay

## OpenTelemetry tracing and metrics

Run `bash scripts/setup_otel.sh` before launching A and B with their existing scripts. This downloads the pinned Java agent and starts local Jaeger at `http://127.0.0.1:16686`. The launchers attach the agent; `OTEL_ENABLED=false` disables attachment. Both database outboxes persist W3C context so background publication continues the originating trace.

Phase 2 adds HTTP duration, cached outbox-age gauges, and webhook attempt timing/outcomes through Micrometer. Read-only management endpoints listen on loopback ports 9081 (A) and 9082 (B). Run `bash scripts/setup_metrics.sh` for the local Prometheus query UI on port 9090.

See [Phase 2 evidence and reproduction](docs/refernces/otel-evidence/phase2.md) for setup, queries, negative-path verification, and test results. [Phase 1 evidence](docs/refernces/otel-evidence/README.md) retains the original trace and schema-upgrade checks.

## RabbitMQ DLQ monitoring and recovery

Open RabbitMQ Management at `http://localhost:15672` and inspect the ready-message counts in `event-relay.delivery.dlq` and `event-relay.status.dlq`. Use the RabbitMQ credentials configured for the broker. The Management UI displays queue state; it does not alert automatically. For production, configure external queue-depth monitoring and alerts.

The application's UI replay creates a new delivery for an eligible, permanently failed webhook. It does not read or remove the original RabbitMQ DLQ message. A delivery command whose processing retries are exhausted may still appear as pending; a status message in the DLQ has no direct UI replay action.

To recover a message:

1. Inspect its payload and headers without removing it. Avoid exposing webhook payloads or secrets. Identify whether it is an invalid message, a permanently failed webhook, or a message whose processing retries were exhausted.
2. Fix the underlying problem and check the current delivery state. Status reconciliation or an earlier retry may already have processed the message.
3. For an eligible permanently failed webhook, use the application's UI replay to create a new delivery. Republishing the old command does not restart a delivery already marked `DEAD`.
4. For an exhausted processing retry, use a trusted operator tool to publish the original body and message ID to the appropriate main exchange and routing key: `event-relay.delivery` / `delivery.requested`, or `event-relay.status` / `delivery.completed`. Preserve the original webhook attempt number and other required properties, but remove `x-processing-retry-count` and broker-managed dead-letter headers so the retry starts fresh.
5. Confirm that RabbitMQ accepted and routed the replacement before acknowledging and removing the original DLQ message. A crash between publishing and removal can create duplicates; webhook receivers must use the delivery idempotency key. Do not purge a DLQ as a routine recovery step.

RabbitMQ's default TTL/dead-letter forwarding has its own delivery-safety limitations; publisher confirmation for the initial republish does not guarantee every later dead-letter transfer.

## Redis event ingestion rate limiter

Service A uses a Redis token bucket per application across all Service A instances and API keys. Authorized ingestion requests, including idempotent retries, consume a token. Configure `INGESTION_RATE_PER_SECOND` (default 100), `INGESTION_RATE_BURST_SECONDS` (default 1), and `INGESTION_RATE_KEY_TTL_MS` (default 120000; at least the bucket refill time). A depleted bucket returns HTTP 429; Redis failures return HTTP 503. Redis state loss resets the buckets. Start Redis before Service A and configure its connection as described below.

## Redis webhook rate limiter

Start the local broker and Redis with `scripts/1_run_infrastructure.sh`, or start Redis separately with `docker compose -f devops/redis.compose.yml up -d` before running Service B. Use one option for Redis to avoid a port conflict. Configure `REDIS_HOST`, `REDIS_PORT`, and optionally `REDIS_PASSWORD` for another instance. The local compose file is intended for development only.

Service B enforces the configured endpoint requests per second with a Redis token bucket shared by instances. `WEBHOOK_RATE_BURST_SECONDS` controls bucket capacity (default 1 second of traffic); `WEBHOOK_RATE_KEY_TTL_MS` controls idle key expiration (default 120000 ms, with a minimum of the bucket refill time). Configure Redis connection and command timeouts with `REDIS_CONNECT_TIMEOUT` and `REDIS_COMMAND_TIMEOUT` (defaults: 2 seconds).

If a bucket is empty, the original command is deferred through the existing processing retry queue without consuming a webhook attempt or increasing the processing error count. Its existing queue TTL determines when it is tried again. Redis failures fail closed and follow the bounded processing-error retry path; prolonged failures can put messages in the delivery DLQ. The concurrency gate uses Redis permits across Service B instances. Redis state loss resets buckets; production Redis availability and persistence must be planned accordingly.

## Redis webhook concurrency limit

Service B uses an owned Redis permit per in-flight webhook, shared across instances. When an endpoint has no available permit, the delivery is deferred through the processing retry queue without consuming a webhook attempt or processing retry. Redis acquisition failures use the existing bounded processing-error retry path.

`WEBHOOK_CONCURRENCY_LEASE_MS` controls permit expiry (default 120000 ms; accepted range 70000–3600000 ms). If a worker crashes or a permit release fails, the slot becomes available after the lease. When webhook cancellation is still in progress, Service B retains the permit until expiry rather than releasing it immediately.

The lease is not renewed. A long process pause or a network task that outlives its lease can allow another delivery to start while the previous task is still active; Redis state loss can also reset the limiter. Configure the lease with a suitable margin and treat the limit as best effort under those failure conditions, not an absolute guarantee. Both rate and concurrency limits use the endpoint configuration captured in each delivery command; old and new configuration snapshots can coexist.

## Redis endpoint circuit breaker

Service B shares circuit state by endpoint ID. By default, five consecutive endpoint failures open the breaker for 30 seconds. Failures are HTTP 5xx, 408, 425, 429, DNS/network errors, and response timeouts/read failures. Other HTTP responses reset the failure count; local signing and destination-policy failures are neutral. When the open period ends, one instance owns a half-open probe. A successful response closes the circuit; a failed probe reopens it. Open circuits defer the same message without spending a webhook attempt or processing retry.

Configure `WEBHOOK_CIRCUIT_FAILURE_THRESHOLD` (default 5), `WEBHOOK_CIRCUIT_OPEN_MS` (30000), `WEBHOOK_CIRCUIT_PROBE_LEASE_MS` (120000), and `WEBHOOK_CIRCUIT_STATE_TTL_MS` (3600000). The probe lease must be at least 70000 ms; state TTL must be at least the open period plus probe lease. A crashed or interrupted probe remains reserved until its lease expires. Redis unavailability before a send uses the existing bounded processing-error retry path. A Redis failure while recording an already completed send is logged; the delivery is not resent solely because that update failed.

Breaker results and the database transaction are not atomic: a transaction rollback after a webhook may cause a repeat attempt and repeated breaker observations. Redis state loss resets the breaker. A process pause or request lasting longer than the probe lease may allow overlapping probes. The breaker is shared across instances but is best effort under these failures.

## gRPC status reconciliation

Service A fetches final delivery pages from Service B using `eventrelay.completions.v1.CompletionFeed/ListCompletions`, with the existing internal bearer token in gRPC metadata. Cursor ordering, the transactional checkpoint and complete attempt histories are unchanged. RabbitMQ delivery and status messages still use the existing queues.

The local listener defaults to `127.0.0.1:9092`. Configure Service B with `GRPC_BIND_HOST` and `GRPC_PORT`; configure Service A with `SERVICE_B_GRPC_HOST`, `SERVICE_B_GRPC_PORT` and `SERVICE_B_GRPC_DEADLINE_MS` (default 10000). Both services must use the same `SERVICE_INTERNAL_TOKEN` or shared token file.

For connections across hosts, Service B requires `GRPC_TLS_CERTIFICATE` and `GRPC_TLS_PRIVATE_KEY`, and Service A requires `SERVICE_B_GRPC_TLS_ENABLED=true`; optionally set `SERVICE_B_GRPC_TRUST_CERTIFICATE` to a CA certificate. The server certificate must match the hostname used by Service A. Plaintext is accepted only for loopback. Restrict network access to the internal listener.

Each independent service keeps a copy of `src/main/proto/completions.proto`; keep the two contracts identical when evolving the feed. Maven generates the Java and gRPC code during the build. Deploy compatible contracts to both services together: the previous REST completion route is removed.
