
| 1 | auth | `auth/InternalServiceToken.java` | 🟢 |

| 2 | common | `common/ApiPaths.java` | 🔴 |
| 3 | common | `common/DomainValues.java` | 🔴 |
| 4 | common | `common/HttpHeaderNames.java` | 🔴 |
| 5 | common | `common/config/RabbitMqConfig.java` | 🟢 |
| 6 | common | `common/crypto/SigningSecrets.java` | 🟢 |
| 7 | common | `common/messaging/ProcessingRetryPublisher.java` | 🔴 |
| 8 | common | `common/telemetry/TraceContext.java` | 🔴 |
| 9 | common | `common/telemetry/OutboxAgeMetrics.java` | 🔴 |

| 8 | delivery | `delivery/CompletionController.java` | 🟡 |
| 9 | delivery | `delivery/CompletionGrpcServer.java` | 🔴 |
| 10 | delivery | `delivery/CompletionService.java` | 🟢 |
| 11 | delivery | `delivery/DeliveryService.java` | 🟡 |
| 12 | delivery | `delivery/client/PublicDestinationResolver.java` | 🔴 |
| 13 | delivery | `delivery/client/WebhookSender.java` | 🟡 |
| 14 | delivery | `delivery/dto/DeliveryCompletionPage.java` | 🟢 |
| 15 | delivery | `delivery/dto/DeliveryRecord.java` | 🟢 |
| 16 | delivery | `delivery/dto/WebhookResult.java` | 🟡 |
| 17 | delivery | `delivery/messaging/DeliveryCommand.java` | 🟢 |
| 18 | delivery | `delivery/messaging/DeliveryListener.java` | 🟡 |
| 19 | delivery | `delivery/messaging/DeliveryStatusMessage.java` | 🟢 |
| 20 | delivery | `delivery/outbox/Outbox.java` | 🟢 |
| 21 | delivery | `delivery/persistence/DeliveryStore.java` | 🟢 |

| 22 | endpoint | `endpoint/EndpointGates.java` | 🔴 |
| 23 | endpoint | `endpoint/EndpointCircuitBreaker.java` | 🔴 |
| 24 | endpoint | `endpoint/CircuitOpenDeferredException.java` | 🔴 |
| 25 | endpoint | `endpoint/ConcurrencyLimitDeferredException.java` | 🔴 |
| 26 | endpoint | `endpoint/EndpointRateLimiter.java` | 🔴 |
| 27 | endpoint | `endpoint/RateLimitDeferredException.java` | 🔴 |

| 28 | other | `ServiceBApplication.java` | 🟢 |
| 29 | other | `src/main/resources/application.properties` | 🟢 |
| 30 | other | `src/main/proto/completions.proto` | 🔴 |
| 31 | other | `src/main/resources/redis/token_bucket.lua` | 🔴 |
| 32 | other | `src/main/resources/redis/circuit_breaker_acquire.lua` | 🔴 |
| 33 | other | `src/main/resources/redis/circuit_breaker_result.lua` | 🔴 |
| 34 | other | `src/main/resources/redis/circuit_breaker_abandon.lua` | 🔴 |
| 35 | other | `src/main/resources/redis/semaphore_acquire.lua` | 🔴 |
| 36 | other | `src/main/resources/redis/semaphore_release.lua` | 🔴 |
| 37 | other | `src/main/resources/db/schema.sql` | 🟢 |
| 38 | other | `pom.xml` | 🟢 |

| 39 | tests | `test` | 🔴 |
