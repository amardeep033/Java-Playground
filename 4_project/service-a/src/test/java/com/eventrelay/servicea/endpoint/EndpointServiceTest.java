package com.eventrelay.servicea.endpoint;

import com.eventrelay.servicea.application.Application;
import com.eventrelay.servicea.auth.access.ResourceAccess;
import com.eventrelay.servicea.common.crypto.SecretEncryption;
import com.eventrelay.servicea.endpoint.EndpointRepository;
import com.eventrelay.servicea.endpoint.EndpointService;
import com.eventrelay.servicea.endpoint.dto.RegisterEndpoint;
import com.eventrelay.servicea.eventtype.EventType;
import com.eventrelay.servicea.eventtype.EventTypeRepository;
import com.eventrelay.servicea.workspace.AuditLogs;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EndpointServiceTest {
    @Mock EndpointRepository endpoints;
    @Mock EventTypeRepository eventTypes;
    @Mock ResourceAccess access;
    @Mock SecretEncryption encryption;
    @Mock AuditLogs audit;
    EndpointService endpointsService;
    UUID appId = UUID.randomUUID();
    @BeforeEach void setUp() { endpointsService = new EndpointService(endpoints,eventTypes,access,encryption,audit,false); }
    private void existingApplication() { when(access.lockedApplication(appId)).thenReturn(new Application(UUID.randomUUID(), "Shop")); }

    @Test
    void rejectsSubscriptionsFromAnotherApplication() {
        existingApplication();
        UUID eventId = UUID.randomUUID();
        when(eventTypes.findAllById(Set.of(eventId)))
                .thenReturn(List.of(new EventType(UUID.randomUUID(), "order.created", null)));
        var error = assertThrows(ResponseStatusException.class, () -> endpointsService.registerEndpoint(appId,
                new RegisterEndpoint("https://example.com/hook", null, Set.of(eventId), null)));
        assertEquals(400, error.getStatusCode().value());
        verifyNoInteractions(endpoints);
    }

    @Test
    void rejectsUnknownSubscriptions() {
        existingApplication();
        UUID eventId = UUID.randomUUID();
        when(eventTypes.findAllById(Set.of(eventId))).thenReturn(List.of());
        var error = assertThrows(ResponseStatusException.class, () -> endpointsService.registerEndpoint(appId,
                new RegisterEndpoint("https://example.com/hook", null, Set.of(eventId), null)));
        assertEquals(404, error.getStatusCode().value());
        verifyNoInteractions(endpoints);
    }

    @Test
    void rejectsNonHttpWebhookUrls() {
        existingApplication();
        var error = assertThrows(ResponseStatusException.class, () -> endpointsService.registerEndpoint(appId,
                new RegisterEndpoint("file:///tmp/hook", null, Set.of(UUID.randomUUID()), null)));
        assertEquals(400, error.getStatusCode().value());
        verifyNoInteractions(eventTypes, endpoints);
    }

    @Test
    void productionRejectsUnsafeUrlsOnCreation() {
        existingApplication();
        for (String url : List.of("http://example.com/hook", "https://example.com:444/hook",
                "https://localhost/hook", "https://sub.localhost./hook", "https://127.0.0.1/hook",
                "https://8.8.8.8/hook", "https://[::1]/hook", "https://user:pass@example.com/hook",
                "https://example.com/hook#fragment", "/relative")) {
            var error = assertThrows(ResponseStatusException.class, () -> endpointsService.registerEndpoint(appId,
                    new RegisterEndpoint(url, null, Set.of(UUID.randomUUID()), null)), url);
            assertEquals(400, error.getStatusCode().value());
        }
        verifyNoInteractions(eventTypes, endpoints);
    }

    @Test
    void urlPolicyAllowsOnlyExplicitLoopbackInDevelopment() {
        var dev = new EndpointService(endpoints, eventTypes, access, encryption, audit, true);
        org.springframework.test.util.ReflectionTestUtils.invokeMethod(dev, "validateUrl", "http://127.0.0.1:9090/hook");
        org.springframework.test.util.ReflectionTestUtils.invokeMethod(dev, "validateUrl", "http://[::1]:9090/hook");
        org.springframework.test.util.ReflectionTestUtils.invokeMethod(endpointsService, "validateUrl", "https://example.com:443/hook");
        assertThrows(ResponseStatusException.class, () -> org.springframework.test.util.ReflectionTestUtils.invokeMethod(dev, "validateUrl", "http://10.0.0.1/hook"));
    }

    @Test
    void rejectsUnsafeUrlOnAdminUpdate() {
        existingApplication();
        UUID endpointId = UUID.randomUUID();
        var endpoint = new Endpoint(appId, "https://example.com/hook", null, Set.of());
        when(endpoints.findByIdAndApplicationId(endpointId, appId)).thenReturn(Optional.of(endpoint));
        var request = new com.eventrelay.servicea.endpoint.dto.AdminEndpointUpdate(null, "http://169.254.169.254/", null);
        var error = assertThrows(ResponseStatusException.class, () -> endpointsService.adminEndpointUpdate(appId, endpointId, request));
        assertEquals(400, error.getStatusCode().value());
        assertEquals("https://example.com/hook", endpoint.getUrl());
        verifyNoInteractions(audit);
    }
}
