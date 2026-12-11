
| 1 | apikey | `apikey/ApiKeyAuthenticationFilter.java` | 🔴 |
| 2 | apikey | `apikey/ApiKeyPrincipal.java` | 🔴 |
| 3 | apikey | `apikey/dto/ApiKeyDetails.java` | 🟢 |
| 4 | apikey | `apikey/dto/CreateApiKey.java` | 🟢 |
| 5 | apikey | `apikey/dto/IssuedApiKey.java` | 🟢 |
| 6 | apikey | `apikey/ApiKey.java` | 🟢 |
| 7 | apikey | `apikey/ApiKeyController.java` | 🟢 |
| 8 | apikey | `apikey/ApiKeyRepository.java` | 🔴 |
| 9 | apikey | `apikey/ApiKeyService.java` | 🔴 |


| 10 | app | `application/dto/ApplicationResponse.java` | 🟢 |
| 11 | app | `application/dto/ApplicationUpdateFields.java` | 🟢 |
| 12 | app | `application/dto/RegisterApplication.java` | 🟢 |
| 13 | app | `application/dto/UpdateApplication.java` | 🟢 |
| 14 | app | `application/Application.java` | 🟢 |
| 15 | app | `application/ApplicationController.java` | 🟢 |
| 16 | app | `application/ApplicationRepository.java` | 🔴 |
| 17 | app | `application/ApplicationService.java` | 🔴 |


| 18 | auth | `auth/access/ResourceAccess.java` | 🔴 |
| 19 | auth | `auth/access/WorkspaceAccess.java` | 🔴 |
| 20 | auth | `auth/AuthController.java` | 🔴 |
| 21 | auth | `auth/AuthService.java` | 🔴 |
| 22 | auth | `auth/InternalServiceToken.java` | 🔴 |
| 23 | auth | `auth/JwtAuthenticationFilter.java` | 🟢 |
| 24 | auth | `auth/JwtCookies.java` | 🟢 |
| 25 | auth | `auth/JwtTokens.java` | 🟢 |
| 26 | auth | `auth/JwtUser.java` | 🟢 |
| 27 | auth | `auth/RefreshTokens.java` | 🔴 |


| 28 | common | `common/config/CredentialConfig.java` | 🔴 |
| 29 | common | `common/config/OwnershipConfig.java` | 🔴 |
| 30 | common | `common/ApiPaths.java` | 🔴 |
| 31 | common | `common/DomainValues.java` | 🔴 |
| 32 | common | `common/HttpHeaderNames.java` | 🔴 |
| 33 | common | `common/config/RabbitMqConfig.java` | 🟢 |
| 34 | common | `common/config/SecurityConfig.java` | 🟡 |
| 35 | common | `common/crypto/SecretEncryption.java` | 🔴 |
| 36 | common | `common/dto/PageResult.java` | 🟢 |
| 37 | common | `common/dto/UpdateName.java` | 🟢 |
| 38 | common | `common/exception/ApiExceptionHandler.java` | 🔴 |
| 39 | common | `common/messaging/ProcessingRetryPublisher.java` | 🔴 |
| 40 | common | `common/persistence/BaseEntity.java` | 🟢 |
| 41 | common | `common/search/ListSearch.java` | 🔴 |
| 42 | common | `common/security/ApplicationAuthorization.java` | 🟢 |
| 43 | common | `common/config/ManagementSecurityConfig.java` | 🔴 |
| 44 | common | `common/telemetry/TraceContext.java` | 🔴 |
| 45 | common | `common/telemetry/OutboxAgeMetrics.java` | 🔴 |



| 43 | delivery | `delivery/client/DeliveryCompletionClient.java` | 🟡 |
| 44 | delivery | `delivery/messaging/DeliveryCommand.java` | 🟢 |
| 45 | delivery | `delivery/messaging/DeliveryStatusMessage.java` | 🟢 |
| 46 | delivery | `delivery/messaging/StatusListener.java` | 🟡 |
| 47 | delivery | `delivery/messaging/StatusUpdateService.java` | 🟢 |
| 48 | delivery | `delivery/outbox/Outbox.java` | 🟢 |
| 49 | delivery | `delivery/persistence/DeliveryProjectionStore.java` | 🟢 |
| 50 | delivery | `delivery/reconciliation/ReconciliationService.java` | 🟢 |
| 51 | delivery | `delivery/reconciliation/ReconciliationWorker.java` | 🟢 |


| 52 | endpoint | `endpoint/dto/AdminEndpointUpdate.java` | 🟢 |
| 53 | endpoint | `endpoint/dto/EndpointConfiguration.java` | 🟢 |
| 54 | endpoint | `endpoint/dto/EndpointDeliveryConfiguration.java` | 🔴 |
| 55 | endpoint | `endpoint/dto/EndpointSettings.java` | 🔴 |
| 56 | endpoint | `endpoint/dto/IssuedEndpoint.java` | 🟢 |
| 57 | endpoint | `endpoint/dto/RegisterEndpoint.java` | 🟢 |
| 58 | endpoint | `endpoint/dto/UpdateEndpoint.java` | 🟢 |
| 59 | endpoint | `endpoint/dto/WebhookEndpoint.java` | 🟢 |
| 60 | endpoint | `endpoint/Endpoint.java` | 🟢 |
| 61 | endpoint | `endpoint/EndpointController.java` | 🟢 |
| 62 | endpoint | `endpoint/EndpointDeliveryConfig.java` | 🔴 |
| 63 | endpoint | `endpoint/EndpointDeliveryReader.java` | 🔴 |
| 64 | endpoint | `endpoint/EndpointRepository.java` | 🔴 |
| 65 | endpoint | `endpoint/EndpointService.java` | 🟡 |


| 66 | event | `event/dto/IngestRequest.java` | 🟢 |
| 67 | event | `event/dto/EventAccepted.java` | 🟢 |
| 68 | event | `event/dto/EventDeliveryView.java` | 🟢 |
| 69 | event | `event/dto/EventDetails.java` | 🟢 |
| 70 | event | `event/EventController.java` | 🟢 |
| 71 | event | `event/EventIngestionService.java` | 🟡 |
| 72 | event | `event/EventStore.java` | 🟢 |
| 73 | event | `event/IngestionRateLimiter.java` | 🔴 |


| 74 | eventtype | `eventtype/dto/Activation.java` | 🟢 |
| 75 | eventtype | `eventtype/dto/EventTypeResponse.java` | 🟢 |
| 76 | eventtype | `eventtype/dto/RegisterEventType.java` | 🟢 |
| 77 | eventtype | `eventtype/dto/UpdateDescription.java` | 🟢 |
| 78 | eventtype | `eventtype/EventType.java` | 🟢 |
| 79 | eventtype | `eventtype/EventTypeController.java` | 🟢 |
| 80 | eventtype | `eventtype/EventTypeRepository.java` | 🔴 |
| 81 | eventtype | `eventtype/EventTypeService.java` | 🔴 |


| 82 | ingress | `ingress/dto/IncomingRequestEntry.java` | 🟢 |
| 83 | ingress | `ingress/IncomingRequestContext.java` | 🟢 |
| 84 | ingress | `ingress/IncomingRequestController.java` | 🟢 |
| 85 | ingress | `ingress/IncomingRequestFilter.java` | 🟢 |
| 86 | ingress | `ingress/IncomingRequestService.java` | 🟢 |
| 87 | ingress | `ingress/IncomingRequestStore.java` | 🟢 |


| 88 | monitoring | `monitoring/dto/EventSummary.java` | 🟢 |
| 89 | monitoring | `monitoring/dto/DeliverySummary.java` | 🟢 |
| 90 | monitoring | `monitoring/dto/DeliveryAttempt.java` | 🟢 |
| 91 | monitoring | `monitoring/dto/DeliveryDetails.java` | 🟢 |
| 92 | monitoring | `monitoring/dto/ReplayReceipt.java` | 🟢 |
| 93 | monitoring | `monitoring/dto/MonitoringSummary.java` | 🟢 |
| 94 | monitoring | `monitoring/MonitoringController.java` | 🟢 |
| 95 | monitoring | `monitoring/MonitoringService.java` | 🟡 |
| 96 | monitoring | `monitoring/MonitoringStore.java` | 🟢 |


| 97 | user | `user/dto/ChangePassword.java` | 🟢 |
| 98 | user | `user/dto/Signup.java` | 🟢 |
| 99 | user | `user/dto/UserResponse.java` | 🟢 |
| 100 | user | `user/UserAccount.java` | 🟢 |
| 101 | user | `user/UserAccountRepository.java` | 🔴 |
| 102 | user | `user/UserController.java` | 🟢 |
| 103 | user | `user/UserService.java` | 🔴 |


| 104 | workspace | `workspace/dto/AccountUpdate.java` | 🔴 |
| 105 | workspace | `workspace/dto/ClientUser.java` | 🔴 |
| 106 | workspace | `workspace/dto/ResetPassword.java` | 🔴 |
| 107 | workspace | `workspace/AuditLogs.java` | 🔴 |
| 108 | workspace | `workspace/ClientController.java` | 🔴 |
| 109 | workspace | `workspace/ClientService.java` | 🔴 |
| 110 | workspace | `workspace/WorkspaceController.java` | 🔴 |
| 111 | workspace | `workspace/WorkspaceService.java` | 🔴 |


| 112 | other | `ServiceAApplication.java` | 🟢 |
| 113 | other | `src/main/resources/application.properties` | 🟢 |
| 114 | other | `src/main/proto/completions.proto` | 🔴 |
| 115 | other | `src/main/resources/db/schema.sql` | 🟢 |
| 116 | other | `src/main/resources/redis/token_bucket.lua` | 🔴 |
| 117 | other | `pom.xml` | 🟢 |


| 118 | tests | `test` | 🔴 |
