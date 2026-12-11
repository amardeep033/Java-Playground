| # | group | entity | fn | path | curl |
| --- | --- | --- | --- | --- | --- |
| 1 | A.1 | completion | Internal only; list final deliveries with attempts; timestamp/ID cursor; size 1–20; Bearer authentication | `eventrelay.completions.v1.CompletionFeed/ListCompletions` (gRPC) | Protobuf request contains `after`, `after_id`, and `size`; send the internal bearer token in authorization metadata. |

## Local management endpoints

The separate loopback listener defaults to `127.0.0.1:9082` (`MANAGEMENT_PORT`). Only read-only health and Prometheus endpoints are exposed, without login. The HTTP application listener defaults to `127.0.0.1:8082`; it is not the completion-feed port.

| Method | URL | Purpose |
| --- | --- | --- |
| GET | `http://127.0.0.1:9082/actuator/health` | Health status, without detailed component information |
| GET | `http://127.0.0.1:9082/actuator/prometheus` | Micrometer HTTP measurements, cached completion outbox age and webhook attempt timer |

The completion-age gauge excludes retry rows by exact exchange/routing key. Webhook timer counts and durations use bounded `outcome`/`status_class` labels. Business IDs appear on spans/logs where relevant, not as metric labels. Agent trace export is separate from this metrics endpoint.
