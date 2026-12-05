| # | group | entity | fn | path | curl |
| --- | --- | --- | --- | --- | --- |
| 1 | A.1 | completion | Internal only; list final deliveries with attempts; timestamp/ID cursor; size 1–20; Bearer authentication | `eventrelay.completions.v1.CompletionFeed/ListCompletions` (gRPC) | Protobuf request contains `after`, `after_id`, and `size`; send the internal bearer token in authorization metadata. |
