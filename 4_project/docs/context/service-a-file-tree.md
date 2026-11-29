
| 1 | apikey | `apikey/dto/ApiKeyDetails.java` | 🟢 |
| 2 | apikey | `apikey/dto/CreateApiKey.java` | 🟢 |
| 3 | apikey | `apikey/dto/IssuedApiKey.java` | 🟢 |
| 4 | apikey | `apikey/ApiKey.java` | 🟢 |
| 5 | apikey | `apikey/ApiKeyController.java` | 🟢 |
| 6 | apikey | `apikey/ApiKeyRepository.java` | 🔴 |
| 7 | apikey | `apikey/ApiKeyService.java` | 🔴 |


| 8 | app | `application/dto/ApplicationResponse.java` | 🟢 |
| 9 | app | `application/dto/ApplicationUpdateFields.java` | 🟢 |
| 10 | app | `application/dto/RegisterApplication.java` | 🟢 |
| 11 | app | `application/dto/UpdateApplication.java` | 🟢 |
| 12 | app | `application/Application.java` | 🟢 |
| 13 | app | `application/ApplicationController.java` | 🟢 |
| 14 | app | `application/ApplicationRepository.java` | 🔴 |
| 15 | app | `application/ApplicationService.java` | 🔴 |


| 16 | auth | `auth/access/ResourceAccess.java` | 🔴 |
| 17 | auth | `auth/access/WorkspaceAccess.java` | 🔴 |
| 18 | auth | `auth/AuthController.java` | 🔴 |
| 19 | auth | `auth/AuthService.java` | 🔴 |
| 20 | auth | `auth/InternalServiceToken.java` | 🔴 |
| 21 | auth | `auth/JwtAuthenticationFilter.java` | 🟢 |
| 22 | auth | `auth/JwtCookies.java` | 🟢 |
| 23 | auth | `auth/JwtTokens.java` | 🟢 |
| 24 | auth | `auth/JwtUser.java` | 🟢 |
| 25 | auth | `auth/RefreshTokens.java` | 🔴 |


| 26 | common | `common/config/CredentialConfig.java` | 🔴 |
| 27 | common | `common/config/OwnershipConfig.java` | 🔴 |
| 28 | common | `common/ApiPaths.java` | 🔴 |
| 29 | common | `common/DomainValues.java` | 🔴 |
| 30 | common | `common/HttpHeaderNames.java` | 🔴 |
| 31 | common | `common/config/RabbitMqConfig.java` | 🟢 |
| 32 | common | `common/config/SecurityConfig.java` | 🟢 |
| 33 | common | `common/crypto/SecretEncryption.java` | 🔴 |
| 34 | common | `common/dto/PageResult.java` | 🟢 |
| 35 | common | `common/dto/UpdateName.java` | 🟢 |
| 36 | common | `common/exception/ApiExceptionHandler.java` | 🔴 |
| 37 | common | `common/persistence/BaseEntity.java` | 🟢 |
| 38 | common | `common/search/ListSearch.java` | 🔴 |
| 39 | common | `common/security/ApplicationAuthorization.java` | 🟢 |


| 40 | delivery | `delivery/client/DeliveryCompletionClient.java` | 🟢 |
| 41 | delivery | `delivery/messaging/DeliveryCommand.java` | 🟢 |
| 42 | delivery | `delivery/messaging/DeliveryStatusMessage.java` | 🟢 |
| 43 | delivery | `delivery/messaging/StatusListener.java` | 🟢 |
| 44 | delivery | `delivery/messaging/StatusUpdateService.java` | 🟢 |
| 45 | delivery | `delivery/outbox/Outbox.java` | 🟢 |
| 46 | delivery | `delivery/persistence/DeliveryProjectionStore.java` | 🟢 |
| 47 | delivery | `delivery/reconciliation/ReconciliationService.java` | 🟢 |
| 48 | delivery | `delivery/reconciliation/ReconciliationWorker.java` | 🟢 |


| 49 | endpoint | `endpoint/dto/AdminEndpointUpdate.java` | 🟢 |
| 50 | endpoint | `endpoint/dto/EndpointConfiguration.java` | 🟢 |
| 51 | endpoint | `endpoint/dto/EndpointDeliveryConfiguration.java` | 🔴 |
| 52 | endpoint | `endpoint/dto/EndpointSettings.java` | 🔴 |
| 53 | endpoint | `endpoint/dto/IssuedEndpoint.java` | 🟢 |
| 54 | endpoint | `endpoint/dto/RegisterEndpoint.java` | 🟢 |
| 55 | endpoint | `endpoint/dto/UpdateEndpoint.java` | 🟢 |
| 56 | endpoint | `endpoint/dto/WebhookEndpoint.java` | 🟢 |
| 57 | endpoint | `endpoint/Endpoint.java` | 🟢 |
| 58 | endpoint | `endpoint/EndpointController.java` | 🟢 |
| 59 | endpoint | `endpoint/EndpointDeliveryConfig.java` | 🔴 |
| 60 | endpoint | `endpoint/EndpointDeliveryReader.java` | 🔴 |
| 61 | endpoint | `endpoint/EndpointRepository.java` | 🔴 |
| 62 | endpoint | `endpoint/EndpointService.java` | 🔴 |


| 63 | event | `event/dto/IngestRequest.java` | 🟢 |
| 64 | event | `event/dto/EventAccepted.java` | 🟢 |
| 65 | event | `event/dto/EventDeliveryView.java` | 🟢 |
| 66 | event | `event/dto/EventDetails.java` | 🟢 |
| 67 | event | `event/EventController.java` | 🟢 |
| 68 | event | `event/EventIngestionService.java` | 🟢 |
| 69 | event | `event/EventStore.java` | 🟢 |


| 70 | eventtype | `eventtype/dto/Activation.java` | 🟢 |
| 71 | eventtype | `eventtype/dto/EventTypeResponse.java` | 🟢 |
| 72 | eventtype | `eventtype/dto/RegisterEventType.java` | 🟢 |
| 73 | eventtype | `eventtype/dto/UpdateDescription.java` | 🟢 |
| 74 | eventtype | `eventtype/EventType.java` | 🟢 |
| 75 | eventtype | `eventtype/EventTypeController.java` | 🟢 |
| 76 | eventtype | `eventtype/EventTypeRepository.java` | 🔴 |
| 77 | eventtype | `eventtype/EventTypeService.java` | 🔴 |


| 78 | ingress | `ingress/dto/IncomingRequestEntry.java` | 🟢 |
| 79 | ingress | `ingress/IncomingRequestContext.java` | 🟢 |
| 80 | ingress | `ingress/IncomingRequestController.java` | 🟢 |
| 81 | ingress | `ingress/IncomingRequestFilter.java` | 🟢 |
| 82 | ingress | `ingress/IncomingRequestService.java` | 🟢 |
| 83 | ingress | `ingress/IncomingRequestStore.java` | 🟢 |


| 84 | monitoring | `monitoring/dto/EventSummary.java` | 🟢 |
| 85 | monitoring | `monitoring/dto/DeliverySummary.java` | 🟢 |
| 86 | monitoring | `monitoring/dto/DeliveryAttempt.java` | 🟢 |
| 87 | monitoring | `monitoring/dto/DeliveryDetails.java` | 🟢 |
| 88 | monitoring | `monitoring/dto/ReplayReceipt.java` | 🟢 |
| 89 | monitoring | `monitoring/dto/MonitoringSummary.java` | 🟢 |
| 90 | monitoring | `monitoring/MonitoringController.java` | 🟢 |
| 91 | monitoring | `monitoring/MonitoringService.java` | 🟢 |
| 92 | monitoring | `monitoring/MonitoringStore.java` | 🟢 |


| 93 | user | `user/dto/ChangePassword.java` | 🟢 |
| 94 | user | `user/dto/Signup.java` | 🟢 |
| 95 | user | `user/dto/UserResponse.java` | 🟢 |
| 96 | user | `user/UserAccount.java` | 🟢 |
| 97 | user | `user/UserAccountRepository.java` | 🔴 |
| 98 | user | `user/UserController.java` | 🟢 |
| 99 | user | `user/UserService.java` | 🔴 |


| 100 | workspace | `workspace/dto/AccountUpdate.java` | 🔴 |
| 101 | workspace | `workspace/dto/ClientUser.java` | 🔴 |
| 102 | workspace | `workspace/dto/ResetPassword.java` | 🔴 |
| 103 | workspace | `workspace/AuditLogs.java` | 🔴 |
| 104 | workspace | `workspace/ClientController.java` | 🔴 |
| 105 | workspace | `workspace/ClientService.java` | 🔴 |
| 106 | workspace | `workspace/WorkspaceController.java` | 🔴 |
| 107 | workspace | `workspace/WorkspaceService.java` | 🔴 |


| 108 | other | `ServiceAApplication.java` | 🟢 |
| 109 | other | `src/main/resources/application.properties` | 🟢 |
| 110 | other | `src/main/resources/db/schema.sql` | 🟢 |
| 111 | other | `pom.xml` | 🟢 |


| 112 | tests | `test` | 🔴 |
