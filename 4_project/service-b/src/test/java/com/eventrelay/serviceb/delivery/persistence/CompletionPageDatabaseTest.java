package com.eventrelay.serviceb.delivery.persistence;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "RELAY_DB_TEST", matches = "true")
class CompletionPageDatabaseTest {
    @Test
    void completionPageLimitsDeliveriesAndPreservesAttemptOrder() throws Exception {
        var dataSource = new SingleConnectionDataSource(System.getenv("RELAY_DB_URL"), System.getenv("RELAY_DB_USER"), "", true);
        var jdbc = new JdbcTemplate(dataSource);
        var connection = dataSource.getConnection();
        connection.setAutoCommit(false);
        try {
            var at = Instant.parse("2026-01-01T00:00:00Z");
            UUID[] ids = {new UUID(0, 1), new UUID(0, 2), new UUID(0, 3)};
            for (int i = 0; i < ids.length; i++) {
                jdbc.update("INSERT INTO service_b.deliveries(id,event_id,application_id,endpoint_id,command,status,is_final,finalized_at,completion_message_id,attempt_count,status_sequence,http_status) VALUES (?,?,?,?,?::jsonb,'SUCCEEDED',true,?,?,?,1,200)", ids[i], UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "{}", Timestamp.from(at), UUID.randomUUID(), 2);
                jdbc.update("INSERT INTO service_b.delivery_attempts(delivery_id,attempt_number,http_status,started_at,completed_at) VALUES (?,1,503,?,?),(?,2,200,?,?)", ids[i], Timestamp.from(at), Timestamp.from(at), ids[i], Timestamp.from(at), Timestamp.from(at));
            }
            var store = new DeliveryStore(jdbc, new ObjectMapper());
            var page = store.completions(Instant.EPOCH, new UUID(0, 0), 2);
            assertEquals(2, page.size());
            assertEquals(ids[0], page.get(0).deliveryId());
            assertEquals(ids[1], page.get(1).deliveryId());
            assertEquals(java.util.List.of(1, 2), page.get(0).attempts().stream().map(a -> a.attemptNumber()).toList());
            page.forEach(m -> m.validate());
            var next = store.completions(at, ids[1], 2);
            assertEquals(java.util.List.of(ids[2]), next.stream().map(m -> m.deliveryId()).toList());
        } finally {
            connection.rollback();
            dataSource.destroy();
        }
    }
}
