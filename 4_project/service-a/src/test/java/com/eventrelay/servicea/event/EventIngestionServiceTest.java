package com.eventrelay.servicea.event;

import com.eventrelay.servicea.event.dto.EventAccepted;
import com.eventrelay.servicea.event.dto.IngestRequest;

import com.eventrelay.servicea.apikey.ApiKeyService;
import com.eventrelay.servicea.apikey.ApiKeyPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import com.eventrelay.servicea.common.security.ApplicationAuthorization;
import com.eventrelay.servicea.application.Application;
import com.eventrelay.servicea.auth.access.ResourceAccess;
import com.eventrelay.servicea.delivery.messaging.DeliveryCommand;
import com.eventrelay.servicea.delivery.outbox.Outbox;
import com.eventrelay.servicea.delivery.persistence.DeliveryProjectionStore;
import com.eventrelay.servicea.endpoint.Endpoint;
import com.eventrelay.servicea.endpoint.EndpointDeliveryReader;
import com.eventrelay.servicea.endpoint.EndpointRepository;
import com.eventrelay.servicea.eventtype.EventType;
import com.eventrelay.servicea.eventtype.EventTypeRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EventIngestionServiceTest {
    @Mock ApiKeyService keys;
    @Mock ResourceAccess access;
    @Mock EventTypeRepository types;
    @Mock EndpointRepository endpoints;
    @Mock EventStore store;
    @Mock DeliveryProjectionStore deliveries;
    @Mock Outbox outbox;
    @Mock IngestionRateLimiter rateLimiter;
    ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
    UUID appId = UUID.randomUUID();
    UUID typeId = UUID.randomUUID();
    EventIngestionService service;
    @BeforeEach void setUp() { principal(appId); service = new EventIngestionService(new ApplicationAuthorization(keys, access), access, types, new EndpointDeliveryReader(endpoints), store, deliveries, outbox, mapper, rateLimiter); }

    @Test void deniedRateLimitStopsBeforeDatabaseWork() {
        doThrow(new ResponseStatusException(org.springframework.http.HttpStatus.TOO_MANY_REQUESTS)).when(rateLimiter).enforce(appId);
        var error = assertThrows(ResponseStatusException.class, () -> service.receive(appId, "key", "new", new IngestRequest("order.created", mapper.createObjectNode())));
        assertEquals(429, error.getStatusCode().value());
        verifyNoInteractions(access, store, outbox);
    }

    @Test void sameKeyAndReorderedJsonReturnOriginalReceiptWithoutPublishing() throws Exception {

        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest("order.created\n{\"a\":1,\"b\":2}".getBytes(StandardCharsets.UTF_8)));
        var receipt = new EventAccepted(UUID.randomUUID(), "order.created", 1, Instant.now());
        when(store.existing(appId, "same")).thenReturn(Optional.of(new EventStore.Stored(hash, receipt)));
        assertEquals(receipt, service.receive(appId, "key", "same", new IngestRequest("order.created", mapper.readTree("{\"b\":2,\"a\":1}"))));
        verifyNoInteractions(outbox, types, endpoints);
    }
    @Test void keyReuseWithDifferentPayloadIsConflict() throws Exception {

        when(store.existing(appId, "same")).thenReturn(Optional.of(new EventStore.Stored("different", new EventAccepted(UUID.randomUUID(), "order.created", 1, Instant.now()))));
        var error = assertThrows(ResponseStatusException.class, () -> service.receive(appId, "key", "same", new IngestRequest("order.created", mapper.createObjectNode())));
        assertEquals(409, error.getStatusCode().value());
        verifyNoInteractions(outbox);
    }
    @Test void endpointSnapshotAndEventAreEnqueuedInTheSameServiceOperation() {

        when(access.lockedApplication(appId)).thenReturn(new Application(UUID.randomUUID(),"Test"));
        var type = type();
        when(types.findByApplicationIdAndName(appId, "order.created")).thenReturn(Optional.of(type));
        var endpoint = new Endpoint(appId, "https://example.com/hook", null, Set.of(type));
        ReflectionTestUtils.setField(endpoint, "id", UUID.randomUUID());
        endpoint.rotateSigningSecret("encrypted");
        endpoint.configure(true, 25, 2, 9000, 3);
        when(endpoints.findSubscribed(appId, typeId)).thenReturn(List.of(endpoint));
        var receipt = service.receive(appId, "key", "new", new IngestRequest("order.created", mapper.createObjectNode().put("orderId", "123")));
        assertEquals(1, receipt.deliveryCount());
        var command = ArgumentCaptor.forClass(DeliveryCommand.class);
        verify(outbox).enqueue(any(), any(), eq("event-relay.delivery"), eq("delivery.requested"), command.capture());
        assertEquals(endpoint.getId(), command.getValue().endpointId());
        assertEquals("encrypted", command.getValue().signingSecretEncrypted());
        assertEquals(9000, command.getValue().timeoutMs());
        assertEquals(3, command.getValue().maxAttempts());
        verify(deliveries).delivery(any(),eq(receipt.id()),eq(appId),eq(endpoint.getId()),eq(endpoint.getUrl()));
        verify(store).save(eq(receipt.id()), eq(appId), eq(typeId), eq("order.created"), eq("new"), anyString(), anyString(), eq(1), any());
    }
    @Test void unsignedLegacyEndpointIsRejectedBeforePersistence() {

        when(access.lockedApplication(appId)).thenReturn(new Application(UUID.randomUUID(),"Test"));
        var type = type();
        when(types.findByApplicationIdAndName(appId, "order.created")).thenReturn(Optional.of(type));
        when(endpoints.findSubscribed(appId, typeId)).thenReturn(List.of(new Endpoint(appId, "https://example.com", null, Set.of(type))));
        var error = assertThrows(ResponseStatusException.class, () -> service.receive(appId, "key", "new", new IngestRequest("order.created", mapper.createObjectNode())));
        assertEquals(409, error.getStatusCode().value());
        verify(store, never()).save(any(), any(), any(), any(), any(), any(), any(), anyInt(), any());
        verifyNoInteractions(outbox);
    }
    @Test void anotherApplicationsKeyCannotPublish() {
        principal(UUID.randomUUID());
        var error = assertThrows(ResponseStatusException.class, () -> service.receive(appId, "key", "new", new IngestRequest("order.created", mapper.createObjectNode())));
        assertEquals(403, error.getStatusCode().value());
        verifyNoInteractions(store, outbox);
    }
    @Test void missingIdempotencyKeyIsRejected() {

        var error = assertThrows(ResponseStatusException.class, () -> service.receive(appId, "key", null, new IngestRequest("order.created", mapper.createObjectNode())));
        assertEquals(400, error.getStatusCode().value());
        verifyNoInteractions(store, outbox);
    }
    @Test void revokedKeyIsRejectedAfterApplicationLock() {
        doThrow(new ResponseStatusException(org.springframework.http.HttpStatus.UNAUTHORIZED)).when(keys).requireActive(any());
        var error = assertThrows(ResponseStatusException.class, () -> service.receive(appId, "key", "new", new IngestRequest("order.created", mapper.createObjectNode())));
        assertEquals(401, error.getStatusCode().value());
        var order = inOrder(access, keys);
        order.verify(access).lockedApplication(appId);
        order.verify(keys).requireActive(any());
        verifyNoInteractions(store, outbox);
    }
    @AfterEach void clearPrincipal() { SecurityContextHolder.clearContext(); }
    private void principal(UUID appId) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(new ApiKeyPrincipal(UUID.randomUUID(), appId), null, List.of()));
    }
    private EventType type() {
        var type = new EventType(appId, "order.created", null);
        ReflectionTestUtils.setField(type, "id", typeId);
        return type;
    }
}
