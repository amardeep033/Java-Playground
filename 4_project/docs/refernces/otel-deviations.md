# OpenTelemetry implementation notes

## 9 December 2026 — Phase 1

- Consumer gate: agent 2.33.1 with messaging preview disabled already provides same-trace parent-child processing. Manual listener spans/extraction were unnecessary; both final exports verify the actual relationships.
- Local tooling: Docker Compose is unavailable on this machine. Added a direct Docker fallback to the Jaeger setup script while retaining the Compose file.
- Verification harness: an early readiness probe ran as root and could create RabbitMQ's cookie with incorrect ownership. Changed it to the RabbitMQ user; isolated verification then passed. No production broker/data was changed.
- Existing test failure: unfiltered Service A tests fail `FinalProjectionTest.retryMessagesAreRejected` in unchanged projection-store behavior. Recorded this explicitly and excluded only that method for the package build; no unrelated business change was made. Service B's complete suite passes.
- Phase 1 happy-path gates passed on fresh and upgraded databases. Context-isolation and missing-context tests were implemented alongside the outbox work as planned. Phase 2 remains pending.

## 9 December 2026 — Phase 2

- Implemented only the three planned metric groups, the listed span/log enrichment, and the four negative-path scenarios. No end-to-end metrics, Collector, centralized logs, alerts, or retry-tracing redesign were added.
- Metric inventory was captured with custom metrics disabled before enabling the custom gauges/timer. Micrometer/Prometheus owns metrics; agent metric and log export remain disabled. Management endpoints use separate loopback listeners.
- Gauge refresh failure uses `NaN` until a successful refresh, as specified in the execution plan. A real table-unavailability check verified failure and recovery; older retry rows were excluded from the completion gauge.
- Restored `message.validate()` before JDBC access in `DeliveryProjectionStore.applyStatus`, matching the existing final-snapshot contract and resolving the previously failing `FinalProjectionTest.retryMessagesAreRejected`. Valid completion behavior is unchanged.
- Corrected the tracking browser test's edit fixture to use a public HTTPS URL. Its former HTTP loopback edit was rejected by the existing UI validator; production URL validation was not changed.
- The live verifier now waits for transient Jaeger 404 responses during asynchronous export/indexing. It verified a real confirmation timeout by pausing only its isolated broker, then recovering publication.
- A deferred database trigger forced commit rollback after `event.accept` returned. The method span was not marked erroneous while the outer HTTP request failed, confirming that it is not a commit-success span.
- Phase 2 is complete: 190 Java tests passed with all environment gates exercised, 29 UI unit tests and the production build passed, and all 15 browser checks passed across the initial sweep and the corrected fixture's targeted rerun. Live metric/trace/negative-path checks and Prometheus config validation passed. Temporary test services were removed. The two-phase integration is closed; the listed backlog remains deferred.

## 9 December 2026 — complete instrumented A/B/UI verification

- Added an optional `--otel` mode to the existing full-stack runner, using the shared launch configuration, separate management ports, and a same-service trace/metrics check. No application code changed.
- Corrected trace readiness to wait for all expected spans, rather than only completion consumers. The initially missing worker spans were visible once the asynchronous export finished.
- The full reconciliation test's ten-failure scenario exceeded its 25-second deadline because the real circuit cooldown is 30 seconds. Shortened only the test runner's circuit-open/processing-retry delays to 100 ms, alongside its existing 300 ms webhook retry. Production defaults remain intact.
- Final complete run passed every backend integration group and all 15 browser tests in one sweep with both services instrumented. Saved `full-stack-result.json` and `full-stack-trace.json`. Temporary test resources were cleaned up.
