package com.eventrelay.servicea.endpoint;

import com.eventrelay.servicea.auth.access.ResourceAccess;
import com.eventrelay.servicea.common.crypto.SecretEncryption;
import com.eventrelay.servicea.eventtype.EventTypeRepository;
import com.eventrelay.servicea.workspace.AuditLogs;
import com.eventrelay.servicea.workspace.ClientService;
import com.eventrelay.servicea.workspace.dto.ClientUser;
import com.eventrelay.servicea.auth.access.WorkspaceAccess;
import com.eventrelay.servicea.user.UserAccountRepository;
import com.eventrelay.servicea.delivery.persistence.DeliveryProjectionStore;
import com.eventrelay.servicea.delivery.messaging.DeliveryStatusMessage;
import jakarta.persistence.EntityManager;
import java.util.UUID;
import java.time.Instant;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@EnabledIfEnvironmentVariable(named = "RELAY_DB_TEST", matches = "true")
@DataJpaTest(properties = {"spring.datasource.url=${RELAY_DB_URL}", "spring.datasource.username=${RELAY_DB_USER}", "spring.datasource.password=", "spring.sql.init.mode=never", "spring.jpa.properties.hibernate.generate_statistics=true"})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class EndpointPageDatabaseTest {
    @Autowired EndpointRepository endpoints;
    @Autowired EventTypeRepository eventTypes;
    @Autowired JdbcTemplate db;
    @Autowired EntityManager entityManager;
    @Autowired UserAccountRepository users;

    @Test
    void paginatedEndpointsLoadSubscriptionsInOneAdditionalQuery() {
        UUID client = UUID.randomUUID(), user = UUID.randomUUID(), app = UUID.randomUUID(), type = UUID.randomUUID();
        db.update("INSERT INTO service_a.clients(id,name) VALUES (?,?)", client, "Company");
        db.update("INSERT INTO service_a.users(id,client_id,name,email,password_hash) VALUES (?,?,?,?,?)", user, client, "Person", user + "@example.com", "hash");
        db.update("INSERT INTO service_a.applications(id,client_id,user_id,name) VALUES (?,?,?,?)", app, client, user, "App");
        db.update("INSERT INTO service_a.event_types(id,application_id,name) VALUES (?,?,?)", type, app, "order.created");
        for (int i = 0; i < 4; i++) {
            UUID endpoint = UUID.randomUUID();
            db.update("INSERT INTO service_a.endpoints(id,application_id,url,name) VALUES (?,?,?,?)", endpoint, app, "https://example.com/" + i, "endpoint-" + i);
            if (i != 1) db.update("INSERT INTO service_a.endpoint_event_types(endpoint_id,event_type_id) VALUES (?,?)", endpoint, type);
        }
        entityManager.clear();
        var stats = entityManager.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        stats.clear();
        var service = new EndpointService(endpoints, eventTypes, mock(ResourceAccess.class), mock(SecretEncryption.class), mock(AuditLogs.class), false);
        var page = service.listEndpoints(app, "", "", PageRequest.of(0, 2, Sort.by("name")));
        assertEquals(4, page.totalElements());
        assertEquals(java.util.List.of("endpoint-0", "endpoint-1"), page.items().stream().map(e -> e.name()).toList());
        assertEquals(java.util.List.of(type), page.items().get(0).eventTypeIds());
        assertTrue(page.items().get(1).eventTypeIds().isEmpty());
        assertTrue(stats.getPrepareStatementCount() <= 3, "endpoint page, count, and subscription fetch should use at most three queries");
    }

    @Test
    void userMappingsAcceptCompanyAppsAndRejectOtherCompanies() {
        UUID client = UUID.randomUUID(), other = UUID.randomUUID(), owner = UUID.randomUUID();
        UUID first = UUID.randomUUID(), second = UUID.randomUUID(), foreign = UUID.randomUUID();
        db.update("INSERT INTO service_a.clients(id,name) VALUES (?,?),(?,?)", client, "Company", other, "Other");
        db.update("INSERT INTO service_a.users(id,client_id,name,email,password_hash) VALUES (?,?,?,?,?)", owner, client, "Owner", owner + "@example.com", "hash");
        db.update("INSERT INTO service_a.applications(id,client_id,user_id,name) VALUES (?,?,?,?),(?,?,?,?),(?,?,?,?)",
                first, client, owner, "First", second, client, owner, "Second", foreign, other, owner, "Foreign");
        var encoder = mock(PasswordEncoder.class);
        when(encoder.encode(anyString())).thenReturn("hash");
        var service = new ClientService(db, mock(WorkspaceAccess.class), mock(AuditLogs.class), users, encoder);
        var created = service.createUser(client, new ClientUser("User", UUID.randomUUID() + "@example.com", "password12345", "USER", java.util.Set.of(first, second)));
        assertEquals(2L, db.queryForObject("SELECT count(*) FROM service_a.workspace_members WHERE user_id=?", Long.class, created.id()));
        var error = assertThrows(ResponseStatusException.class, () -> service.createUser(client,
                new ClientUser("User", UUID.randomUUID() + "@example.com", "password12345", "USER", java.util.Set.of(first, foreign))));
        assertEquals(400, error.getStatusCode().value());
    }

    @Test
    void completionAttemptsAreBatchInsertedAndDeduplicated() {
        UUID client = UUID.randomUUID(), user = UUID.randomUUID(), app = UUID.randomUUID();
        UUID type = UUID.randomUUID(), endpoint = UUID.randomUUID(), incoming = UUID.randomUUID();
        UUID event = UUID.randomUUID(), delivery = UUID.randomUUID();
        db.update("INSERT INTO service_a.clients(id,name) VALUES (?,?)", client, "Company");
        db.update("INSERT INTO service_a.users(id,client_id,name,email,password_hash) VALUES (?,?,?,?,?)", user, client, "Person", user + "@example.com", "hash");
        db.update("INSERT INTO service_a.applications(id,client_id,user_id,name) VALUES (?,?,?,?)", app, client, user, "App");
        db.update("INSERT INTO service_a.event_types(id,application_id,name) VALUES (?,?,?)", type, app, "order.created");
        db.update("INSERT INTO service_a.endpoints(id,application_id,url) VALUES (?,?,?)", endpoint, app, "https://example.com/hook");
        db.update("INSERT INTO service_a.incoming_requests(id,requested_application_id,received_at,duration_ms,http_status,outcome,reason_code,reason,auth_method,idempotency_key_present,client_ip) VALUES (?,?,now(),0,202,'ACCEPTED','ACCEPTED','accepted','NONE',true,'127.0.0.1')", incoming, app.toString());
        db.update("INSERT INTO service_a.received_events(id,application_id,event_type_id,event_type,idempotency_key,request_hash,payload,delivery_count,created_at,incoming_request_id) VALUES (?,?,?,?,?,?,'{}'::jsonb,1,now(),?)", event, app, type, "order.created", "key", "hash", incoming);
        db.update("INSERT INTO service_a.delivery_projections(id,event_id,application_id,endpoint_id) VALUES (?,?,?,?)", delivery, event, app, endpoint);
        Instant at = Instant.now();
        var attempts = java.util.List.of(new DeliveryStatusMessage.Attempt(1, 503, "unavailable", at, at, null, null, false),
                new DeliveryStatusMessage.Attempt(2, 200, null, at, at, null, null, false));
        var message = new DeliveryStatusMessage(2, UUID.randomUUID(), delivery, event, app, endpoint, "SUCCEEDED", 2, 2, 200, null, null, at, attempts);
        var store = new DeliveryProjectionStore(db);
        store.applyStatus(message);
        store.applyStatus(message);
        assertEquals(2L, db.queryForObject("SELECT count(*) FROM service_a.delivery_attempt_projections WHERE delivery_id=?", Long.class, delivery));
        assertEquals("SUCCEEDED", db.queryForObject("SELECT status FROM service_a.delivery_projections WHERE id=?", String.class, delivery));
    }
}
