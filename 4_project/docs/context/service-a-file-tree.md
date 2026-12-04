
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
| 39 | common | `common/persistence/BaseEntity.java` | 🟢 |
| 40 | common | `common/search/ListSearch.java` | 🔴 |
| 41 | common | `common/security/ApplicationAuthorization.java` | 🟢 |


| 42 | delivery | `delivery/client/DeliveryCompletionClient.java` | 🟢 |
| 43 | delivery | `delivery/messaging/DeliveryCommand.java` | 🟢 |
| 44 | delivery | `delivery/messaging/DeliveryStatusMessage.java` | 🟢 |
| 45 | delivery | `delivery/messaging/StatusListener.java` | 🟢 |
| 46 | delivery | `delivery/messaging/StatusUpdateService.java` | 🟢 |
| 47 | delivery | `delivery/outbox/Outbox.java` | 🟢 |
| 48 | delivery | `delivery/persistence/DeliveryProjectionStore.java` | 🟢 |
| 49 | delivery | `delivery/reconciliation/ReconciliationService.java` | 🟢 |
| 50 | delivery | `delivery/reconciliation/ReconciliationWorker.java` | 🟢 |


| 51 | endpoint | `endpoint/dto/AdminEndpointUpdate.java` | 🟢 |
| 52 | endpoint | `endpoint/dto/EndpointConfiguration.java` | 🟢 |
| 53 | endpoint | `endpoint/dto/EndpointDeliveryConfiguration.java` | 🔴 |
| 54 | endpoint | `endpoint/dto/EndpointSettings.java` | 🔴 |
| 55 | endpoint | `endpoint/dto/IssuedEndpoint.java` | 🟢 |
| 56 | endpoint | `endpoint/dto/RegisterEndpoint.java` | 🟢 |
| 57 | endpoint | `endpoint/dto/UpdateEndpoint.java` | 🟢 |
| 58 | endpoint | `endpoint/dto/WebhookEndpoint.java` | 🟢 |
| 59 | endpoint | `endpoint/Endpoint.java` | 🟢 |
| 60 | endpoint | `endpoint/EndpointController.java` | 🟢 |
| 61 | endpoint | `endpoint/EndpointDeliveryConfig.java` | 🔴 |
| 62 | endpoint | `endpoint/EndpointDeliveryReader.java` | 🔴 |
| 63 | endpoint | `endpoint/EndpointRepository.java` | 🔴 |
| 64 | endpoint | `endpoint/EndpointService.java` | 🟡 |


| 65 | event | `event/dto/IngestRequest.java` | 🟢 |
| 66 | event | `event/dto/EventAccepted.java` | 🟢 |
| 67 | event | `event/dto/EventDeliveryView.java` | 🟢 |
| 68 | event | `event/dto/EventDetails.java` | 🟢 |
| 69 | event | `event/EventController.java` | 🟢 |
| 70 | event | `event/EventIngestionService.java` | 🟡 |
| 71 | event | `event/EventStore.java` | 🟢 |


| 72 | eventtype | `eventtype/dto/Activation.java` | 🟢 |
| 73 | eventtype | `eventtype/dto/EventTypeResponse.java` | 🟢 |
| 74 | eventtype | `eventtype/dto/RegisterEventType.java` | 🟢 |
| 75 | eventtype | `eventtype/dto/UpdateDescription.java` | 🟢 |
| 76 | eventtype | `eventtype/EventType.java` | 🟢 |
| 77 | eventtype | `eventtype/EventTypeController.java` | 🟢 |
| 78 | eventtype | `eventtype/EventTypeRepository.java` | 🔴 |
| 79 | eventtype | `eventtype/EventTypeService.java` | 🔴 |


| 80 | ingress | `ingress/dto/IncomingRequestEntry.java` | 🟢 |
| 81 | ingress | `ingress/IncomingRequestContext.java` | 🟢 |
| 82 | ingress | `ingress/IncomingRequestController.java` | 🟢 |
| 83 | ingress | `ingress/IncomingRequestFilter.java` | 🟢 |
| 84 | ingress | `ingress/IncomingRequestService.java` | 🟢 |
| 85 | ingress | `ingress/IncomingRequestStore.java` | 🟢 |


| 86 | monitoring | `monitoring/dto/EventSummary.java` | 🟢 |
| 87 | monitoring | `monitoring/dto/DeliverySummary.java` | 🟢 |
| 88 | monitoring | `monitoring/dto/DeliveryAttempt.java` | 🟢 |
| 89 | monitoring | `monitoring/dto/DeliveryDetails.java` | 🟢 |
| 90 | monitoring | `monitoring/dto/ReplayReceipt.java` | 🟢 |
| 91 | monitoring | `monitoring/dto/MonitoringSummary.java` | 🟢 |
| 92 | monitoring | `monitoring/MonitoringController.java` | 🟢 |
| 93 | monitoring | `monitoring/MonitoringService.java` | 🟡 |
| 94 | monitoring | `monitoring/MonitoringStore.java` | 🟢 |


| 95 | user | `user/dto/ChangePassword.java` | 🟢 |
| 96 | user | `user/dto/Signup.java` | 🟢 |
| 97 | user | `user/dto/UserResponse.java` | 🟢 |
| 98 | user | `user/UserAccount.java` | 🟢 |
| 99 | user | `user/UserAccountRepository.java` | 🔴 |
| 100 | user | `user/UserController.java` | 🟢 |
| 101 | user | `user/UserService.java` | 🔴 |


| 102 | workspace | `workspace/dto/AccountUpdate.java` | 🔴 |
| 103 | workspace | `workspace/dto/ClientUser.java` | 🔴 |
| 104 | workspace | `workspace/dto/ResetPassword.java` | 🔴 |
| 105 | workspace | `workspace/AuditLogs.java` | 🔴 |
| 106 | workspace | `workspace/ClientController.java` | 🔴 |
| 107 | workspace | `workspace/ClientService.java` | 🔴 |
| 108 | workspace | `workspace/WorkspaceController.java` | 🔴 |
| 109 | workspace | `workspace/WorkspaceService.java` | 🔴 |


| 110 | other | `ServiceAApplication.java` | 🟢 |
| 111 | other | `src/main/resources/application.properties` | 🟢 |
| 112 | other | `src/main/resources/db/schema.sql` | 🟢 |
| 113 | other | `pom.xml` | 🟢 |


| 114 | tests | `test` | 🔴 |
