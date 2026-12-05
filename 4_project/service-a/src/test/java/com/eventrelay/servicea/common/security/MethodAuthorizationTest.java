package com.eventrelay.servicea.common.security;

import com.eventrelay.servicea.apikey.ApiKeyPrincipal;
import com.eventrelay.servicea.apikey.ApiKeyService;
import com.eventrelay.servicea.auth.access.ResourceAccess;
import com.eventrelay.servicea.delivery.outbox.Outbox;
import com.eventrelay.servicea.delivery.persistence.DeliveryProjectionStore;
import com.eventrelay.servicea.endpoint.EndpointDeliveryReader;
import com.eventrelay.servicea.event.EventIngestionService;
import com.eventrelay.servicea.event.EventStore;
import com.eventrelay.servicea.event.IngestionRateLimiter;
import com.eventrelay.servicea.event.dto.IngestRequest;
import org.springframework.web.server.ResponseStatusException;
import com.eventrelay.servicea.eventtype.EventTypeRepository;
import com.eventrelay.servicea.monitoring.MonitoringService;
import com.eventrelay.servicea.monitoring.MonitoringStore;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MethodAuthorizationTest {
    @Test void methodsRejectOtherApplicationsBeforeDoingWork() {
        try (var context = new AnnotationConfigApplicationContext(Config.class)) {
            UUID app = UUID.randomUUID();
            SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                    new ApiKeyPrincipal(UUID.randomUUID(), UUID.randomUUID()), null, List.of()));
            var monitoring = context.getBean(MonitoringService.class);
            var events = context.getBean(EventIngestionService.class);
            assertThrows(AccessDeniedException.class, () -> monitoring.events(app, "key", "", "", 0, 10));
            assertThrows(AccessDeniedException.class, () -> monitoring.deliveries(app, "key", "", "", null, null, false, 0, 10));
            assertThrows(AccessDeniedException.class, () -> monitoring.delivery(app, UUID.randomUUID(), "key"));
            assertThrows(AccessDeniedException.class, () -> monitoring.summary(app, "key"));
            assertThrows(AccessDeniedException.class, () -> monitoring.replay(app, UUID.randomUUID(), "key", "request"));
            assertThrows(AccessDeniedException.class, () -> events.details(app, UUID.randomUUID(), "key", false));
            assertThrows(AccessDeniedException.class, () -> events.receive(app, "key", "request", null));
            verifyNoInteractions(context.getBean(MonitoringStore.class), context.getBean(EventStore.class), context.getBean(IngestionRateLimiter.class));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test void methodAllowsAuthenticatedKeyForItsApplication() {
        try (var context = new AnnotationConfigApplicationContext(Config.class)) {
            UUID app = UUID.randomUUID();
            SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                    new ApiKeyPrincipal(UUID.randomUUID(), app), null, List.of()));
            context.getBean(MonitoringService.class).summary(app, "key");
            verify(context.getBean(MonitoringStore.class)).summary(app);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test void authorizedIngestionReachesRateLimiter() {
        try (var context = new AnnotationConfigApplicationContext(Config.class)) {
            UUID app = UUID.randomUUID();
            SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                    new ApiKeyPrincipal(UUID.randomUUID(), app), null, List.of()));
            assertThrows(ResponseStatusException.class, () -> context.getBean(EventIngestionService.class)
                    .receive(app, "key", null, new IngestRequest("order.created", new ObjectMapper().createObjectNode())));
            verify(context.getBean(IngestionRateLimiter.class)).enforce(app);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Configuration
    @EnableMethodSecurity
    static class Config {
        @Bean ApiKeyService keys() { return mock(ApiKeyService.class); }
        @Bean ApplicationAuthorization applicationAuthorization(ApiKeyService keys) { return new ApplicationAuthorization(keys, mock(ResourceAccess.class)); }
        @Bean MonitoringStore monitoringStore() { return mock(MonitoringStore.class); }
        @Bean IngestionRateLimiter rateLimiter() { return mock(IngestionRateLimiter.class); }
        @Bean EventStore eventStore() { return mock(EventStore.class); }
        @Bean MonitoringService monitoringService(ApplicationAuthorization authorization, MonitoringStore store) {
            return new MonitoringService(authorization, mock(ResourceAccess.class), store, mock(DeliveryProjectionStore.class), mock(EndpointDeliveryReader.class), mock(EventTypeRepository.class), mock(Outbox.class));
        }
        @Bean EventIngestionService eventIngestionService(ApplicationAuthorization authorization, EventStore store, IngestionRateLimiter rateLimiter) {
            return new EventIngestionService(authorization, mock(ResourceAccess.class), mock(EventTypeRepository.class), mock(EndpointDeliveryReader.class), store, mock(DeliveryProjectionStore.class), mock(Outbox.class), new ObjectMapper(), rateLimiter);
        }
    }
}
