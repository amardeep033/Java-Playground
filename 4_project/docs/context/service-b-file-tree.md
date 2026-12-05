
| 1 | auth | `auth/InternalServiceToken.java` | 🟢 |

| 2 | common | `common/ApiPaths.java` | 🔴 |
| 3 | common | `common/DomainValues.java` | 🔴 |
| 4 | common | `common/HttpHeaderNames.java` | 🔴 |
| 5 | common | `common/config/RabbitMqConfig.java` | 🟢 |
| 6 | common | `common/crypto/SigningSecrets.java` | 🟢 |
| 7 | common | `common/messaging/ProcessingRetryPublisher.java` | 🔴 |

| 8 | delivery | `delivery/CompletionController.java` | 🟢 |
| 9 | delivery | `delivery/CompletionService.java` | 🟢 |
| 10 | delivery | `delivery/DeliveryService.java` | 🟡 |
| 11 | delivery | `delivery/client/PublicDestinationResolver.java` | 🔴 |
| 12 | delivery | `delivery/client/WebhookSender.java` | 🟡 |
| 13 | delivery | `delivery/dto/DeliveryCompletionPage.java` | 🟢 |
| 14 | delivery | `delivery/dto/DeliveryRecord.java` | 🟢 |
| 15 | delivery | `delivery/dto/WebhookResult.java` | 🟡 |
| 16 | delivery | `delivery/messaging/DeliveryCommand.java` | 🟢 |
| 17 | delivery | `delivery/messaging/DeliveryListener.java` | 🟡 |
| 18 | delivery | `delivery/messaging/DeliveryStatusMessage.java` | 🟢 |
| 19 | delivery | `delivery/outbox/Outbox.java` | 🟢 |
| 20 | delivery | `delivery/persistence/DeliveryStore.java` | 🟢 |

| 21 | endpoint | `endpoint/EndpointGates.java` | 🔴 |
| 22 | endpoint | `endpoint/EndpointCircuitBreaker.java` | 🔴 |
| 23 | endpoint | `endpoint/CircuitOpenDeferredException.java` | 🔴 |
| 24 | endpoint | `endpoint/ConcurrencyLimitDeferredException.java` | 🔴 |
| 25 | endpoint | `endpoint/EndpointRateLimiter.java` | 🔴 |
| 26 | endpoint | `endpoint/RateLimitDeferredException.java` | 🔴 |

| 27 | other | `ServiceBApplication.java` | 🟢 |
| 28 | other | `src/main/resources/application.properties` | 🟢 |
| 29 | other | `src/main/resources/redis/token_bucket.lua` | 🔴 |
| 30 | other | `src/main/resources/redis/circuit_breaker_acquire.lua` | 🔴 |
| 31 | other | `src/main/resources/redis/circuit_breaker_result.lua` | 🔴 |
| 32 | other | `src/main/resources/redis/circuit_breaker_abandon.lua` | 🔴 |
| 33 | other | `src/main/resources/redis/semaphore_acquire.lua` | 🔴 |
| 34 | other | `src/main/resources/redis/semaphore_release.lua` | 🔴 |
| 35 | other | `src/main/resources/db/schema.sql` | 🟢 |
| 36 | other | `pom.xml` | 🟢 |

| 37 | tests | `test` | 🔴 |
