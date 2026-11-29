package com.eventrelay.serviceb.delivery.persistence;

import com.eventrelay.serviceb.common.DomainValues;
import com.eventrelay.serviceb.delivery.dto.DeliveryRecord;
import com.eventrelay.serviceb.delivery.dto.WebhookResult;
import com.eventrelay.serviceb.delivery.messaging.DeliveryCommand;
import com.eventrelay.serviceb.delivery.messaging.DeliveryStatusMessage;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class DeliveryStore {
        private final JdbcTemplate jdbc;
        private final ObjectMapper mapper;

        public DeliveryStore(JdbcTemplate jdbc, ObjectMapper mapper) {
                this.jdbc = jdbc;
                this.mapper = mapper;
        }

        // ------------------------------------------------

        public DeliveryRecord lock(DeliveryCommand incoming) {
                try {
                        // Inserts a delivery row from incoming if one does not already exist.
                        jdbc.update(
                                        "INSERT INTO service_b.deliveries (id, event_id, application_id, endpoint_id, command, replay_of_id) VALUES (?, ?, ?, ?, ?::jsonb, ?) ON CONFLICT DO NOTHING",
                                        incoming.deliveryId(),
                                        incoming.eventId(),
                                        incoming.applicationId(),
                                        incoming.endpointId(),
                                        mapper.writeValueAsString(incoming),
                                        incoming.replayOfId());
                } catch (JsonProcessingException ex) {
                        throw new IllegalArgumentException("Invalid delivery command", ex);
                }

                // if no insert -- do nothing -- comes here and return older
                // Reads that row using SELECT ... FOR UPDATE.
                var records = jdbc.query(
                                "SELECT id, command::text, status, attempt_count, status_sequence FROM service_b.deliveries WHERE id = ? FOR UPDATE",
                                (rs, n) -> {
                                        try {
                                                // Converts the row into a DeliveryRecord.
                                                return new DeliveryRecord(
                                                                rs.getObject("id", UUID.class),
                                                                mapper.readValue(
                                                                                rs.getString("command"),
                                                                                DeliveryCommand.class),
                                                                rs.getString("status"),
                                                                rs.getInt("attempt_count"),
                                                                rs.getLong("status_sequence"));
                                        } catch (JsonProcessingException ex) {
                                                throw new IllegalStateException("Invalid stored delivery", ex);
                                        }
                                },
                                incoming.deliveryId());

                if (records.isEmpty())
                        throw new IllegalArgumentException("Conflicting delivery identity");
                return records.getFirst();
        }

        // ------------------------------------------------

        public boolean seen(UUID messageId) {
                return Boolean.TRUE.equals(
                                jdbc.queryForObject(
                                                "SELECT EXISTS(SELECT 1 FROM service_b.delivery_inbox WHERE message_id = ?)",
                                                Boolean.class,
                                                messageId));
        }

        public void processed(UUID messageId, UUID deliveryId) {
                jdbc.update(
                                "INSERT INTO service_b.delivery_inbox(message_id, delivery_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
                                messageId,
                                deliveryId);
        }

        // ------------------------------------------------

        public void result(DeliveryRecord delivery, int attempt, String status, WebhookResult result, Instant nextAttempt) {
                                
                boolean terminal = Set.of(DomainValues.SUCCEEDED, DomainValues.DEAD).contains(status);
                Timestamp finalized = null;

                // advisory lock(It is not a table lock or row lock) + timestamp should be in order for cursor to work correctly
                // this is done because service a uses timestamp cursor, so nothing misses 
                // the finalization timestamps follow the commit order of terminal delivery transactions
                if (terminal) {
                        jdbc.execute("SELECT pg_advisory_xact_lock(7319472051)");
                        finalized = jdbc.queryForObject("SELECT greatest(clock_timestamp(),coalesce((SELECT finalized_at+interval '1 microsecond' FROM service_b.deliveries WHERE is_final ORDER BY finalized_at DESC,id DESC LIMIT 1),'epoch'::timestamptz))", Timestamp.class);
                }

                // Inserts the HTTP attempt into delivery_attempts.
                jdbc.update(
                                "INSERT INTO service_b.delivery_attempts (delivery_id, attempt_number, http_status, error, started_at, completed_at, response_body, content_type, response_truncated) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                                delivery.id(),
                                attempt,
                                result.httpStatus(),
                                result.error(),
                                Timestamp.from(result.startedAt()),
                                Timestamp.from(result.completedAt()),
                                result.responseBody(),
                                result.contentType(),
                                result.responseTruncated());
                
                // Updates the current delivery state in deliveries.
                jdbc.update(
                                "UPDATE service_b.deliveries SET status=?,attempt_count=?,status_sequence=?,http_status=?,last_error=?,next_attempt_at=?,updated_at=?,is_final=?,finalized_at=?,completion_message_id=? WHERE id=?",
                                status,
                                attempt,
                                delivery.sequence() + 1,
                                result.httpStatus(),
                                result.error(),
                                nextAttempt == null ? null : Timestamp.from(nextAttempt),
                                terminal ? finalized : Timestamp.from(result.completedAt()),
                                terminal,
                                finalized,
                                terminal ? UUID.randomUUID() : null,
                                delivery.id());
        }


        // ------------------------------------------------

        public DeliveryStatusMessage completion(UUID id) {
                return jdbc
                                .query(
                                                "SELECT id,event_id,application_id,endpoint_id,status,attempt_count,status_sequence,http_status,last_error,completion_message_id,finalized_at FROM service_b.deliveries WHERE id=? AND is_final",
                                                (rs, n) -> new DeliveryStatusMessage(
                                                                2,
                                                                rs.getObject("completion_message_id", UUID.class),
                                                                id,
                                                                rs.getObject("event_id", UUID.class),
                                                                rs.getObject("application_id", UUID.class),
                                                                rs.getObject("endpoint_id", UUID.class),
                                                                rs.getString("status"),
                                                                rs.getInt("attempt_count"),
                                                                rs.getLong("status_sequence"),
                                                                rs.getObject("http_status", Integer.class),
                                                                rs.getString("last_error"),
                                                                null,
                                                                rs.getTimestamp("finalized_at").toInstant(),
                                                                attempts(id)),
                                                id)
                                .stream()
                                .findFirst()
                                .orElseThrow(() -> new IllegalArgumentException("No final delivery"));
        }

        private List<DeliveryStatusMessage.Attempt> attempts(UUID id) {
                return jdbc.query(
                                "SELECT attempt_number,http_status,error,started_at,completed_at,response_body,content_type,response_truncated FROM service_b.delivery_attempts WHERE delivery_id=? ORDER BY attempt_number",
                                (rs, n) -> new DeliveryStatusMessage.Attempt(
                                                rs.getInt("attempt_number"),
                                                rs.getObject("http_status", Integer.class),
                                                rs.getString("error"),
                                                rs.getTimestamp("started_at").toInstant(),
                                                rs.getTimestamp("completed_at").toInstant(),
                                                rs.getString("response_body"),
                                                rs.getString("content_type"),
                                                rs.getBoolean("response_truncated")),
                                id);
        }

        // ------------------------------------------------

        // final only + after cursor(finalized at and ID -- both as timestamp ties) + no offset (instead of asking PostgreSQL to skip, say, 1,000 rows, the query starts after a known cursor)
        // “no full-table scan” describes the intended indexed access, though PostgreSQL’s query planner ultimately decides which plan to use
        public List<DeliveryStatusMessage> completions(Instant after, UUID afterId, int limit) {
                return jdbc.query("""
                        WITH page AS (
                            SELECT id,event_id,application_id,endpoint_id,status,attempt_count,status_sequence,
                                   http_status,last_error,completion_message_id,finalized_at
                            FROM service_b.deliveries
                            WHERE is_final AND (finalized_at,id)>(?,?)
                            ORDER BY finalized_at,id LIMIT ?
                        )
                        SELECT p.*, a.attempt_number, a.http_status AS attempt_http_status,
                               a.error AS attempt_error, a.started_at, a.completed_at,
                               a.response_body, a.content_type, a.response_truncated
                        FROM page p LEFT JOIN service_b.delivery_attempts a ON a.delivery_id=p.id
                        ORDER BY p.finalized_at,p.id,a.attempt_number
                        """, rs -> {
                        var messages = new ArrayList<DeliveryStatusMessage>();
                        UUID currentId = null;
                        List<DeliveryStatusMessage.Attempt> attempts = null;
                        while (rs.next()) {
                                UUID id = rs.getObject("id", UUID.class);
                                if (!id.equals(currentId)) {
                                        currentId = id;
                                        attempts = new ArrayList<>();
                                        messages.add(new DeliveryStatusMessage(2,
                                                rs.getObject("completion_message_id", UUID.class), id,
                                                rs.getObject("event_id", UUID.class),
                                                rs.getObject("application_id", UUID.class),
                                                rs.getObject("endpoint_id", UUID.class), rs.getString("status"),
                                                rs.getInt("attempt_count"), rs.getLong("status_sequence"),
                                                rs.getObject("http_status", Integer.class), rs.getString("last_error"),
                                                null, rs.getTimestamp("finalized_at").toInstant(), attempts));
                                }
                                Integer number = rs.getObject("attempt_number", Integer.class);
                                if (number != null) {
                                        attempts.add(new DeliveryStatusMessage.Attempt(number,
                                                rs.getObject("attempt_http_status", Integer.class),
                                                rs.getString("attempt_error"), rs.getTimestamp("started_at").toInstant(),
                                                rs.getTimestamp("completed_at").toInstant(), rs.getString("response_body"),
                                                rs.getString("content_type"), rs.getBoolean("response_truncated")));
                                }
                        }
                        return messages;
                }, Timestamp.from(after), afterId, limit);
        }


}
