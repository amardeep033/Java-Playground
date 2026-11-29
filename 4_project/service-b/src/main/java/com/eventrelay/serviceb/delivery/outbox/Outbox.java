package com.eventrelay.serviceb.delivery.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class Outbox {
    private static final String TABLE = "service_b.outbox_messages";

    @Value("${app.outbox.enabled:true}")
    private boolean enabled = true;

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final RabbitTemplate rabbit;
    private final int batch_size;

    public Outbox(JdbcTemplate jdbc, ObjectMapper mapper, RabbitTemplate rabbit,
            @Value("${app.outbox.batch-size:20}") int batch_size) {
        if (batch_size < 1) {
            throw new IllegalArgumentException("Outbox batch size must be at least 1");
        }
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.rabbit = rabbit;
        this.batch_size = batch_size;
    }

    // ------------------------------------------------

    // Caller owns the DB transaction: state and outgoing messages commit together.
    public void enqueue(
            UUID id, UUID aggregateId, String exchange, String routingKey, Object payload) {
        try {
            jdbc.update(
                    "INSERT INTO "
                            + TABLE
                            + " (id, aggregate_id, exchange_name, routing_key, payload) VALUES (?, ?, ?, ?, ?::jsonb) ON CONFLICT (id) DO NOTHING",
                    id,
                    aggregateId,
                    exchange,
                    routingKey,
                    mapper.writeValueAsString(payload));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Cannot encode outgoing message", ex);
        }
    }

    @Scheduled(fixedDelayString = "${app.outbox.poll-delay-ms:250}")
    public void publishPending() {
        if (!enabled) 
            return;

        // only sends upto batch size -- allows multiple instance of service b -- locks one at a time (limit 1)
        for (int message_count = 0; message_count < batch_size; message_count++) {
            UUID claim = UUID.randomUUID();

            // → Claim pending row
            var rows =
                    jdbc.query(
                            """
                WITH candidate AS (
                    SELECT id FROM service_b.outbox_messages
                    WHERE published_at IS NULL AND available_at <= now()
                      AND (locked_until IS NULL OR locked_until < now())
                    ORDER BY created_at, id FOR UPDATE SKIP LOCKED LIMIT 1
                )
                UPDATE service_b.outbox_messages o SET claim_token = ?, locked_until = now() + interval '30 seconds',
                    attempt_count = o.attempt_count + 1
                FROM candidate c WHERE o.id = c.id
                RETURNING o.id, o.exchange_name, o.routing_key, o.payload::text
                """,
                            (rs, row) ->
                                    new Pending(
                                            rs.getObject(1, UUID.class),
                                            rs.getString(2),
                                            rs.getString(3),
                                            rs.getString(4)),
                            claim);

            if (rows.isEmpty()) 
                return;

            var pending = rows.getFirst();
            try {

                var properties = new MessageProperties();
                properties.setMessageId(pending.id().toString());
                properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
                properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);

                var correlation = new CorrelationData(pending.id().toString());
                // → Publish persistent message
                rabbit.send(
                        pending.exchange(),
                        pending.routingKey(),
                        new Message(pending.json().getBytes(StandardCharsets.UTF_8), properties),
                        correlation);

                // → Wait for RabbitMQ confirmation -- our timeout at 5 sec -- and can retry, atleast once
                var confirm = correlation.getFuture().get(5, TimeUnit.SECONDS);
                if (!confirm.isAck() || correlation.getReturned() != null)
                    throw new IllegalStateException("Broker did not route and confirm message");

                // → Mark row published
                jdbc.update(
                        "UPDATE "
                                + TABLE
                                + " SET published_at = now(), locked_until = NULL, claim_token = NULL, last_error = NULL WHERE id = ? AND claim_token = ?",
                        pending.id(),
                        claim);

            } catch (Exception ex) {

                if (ex instanceof InterruptedException) 
                    Thread.currentThread().interrupt();
                
                // → Free row for retry -- Without available_at, the next scheduler run—or another instance—could immediately reclaim the failing row. It would retry aggressively during a broker outage.
                jdbc.update(
                        "UPDATE "
                                + TABLE
                                + " SET locked_until = NULL, claim_token = NULL, available_at = now() + interval '2 seconds', last_error = ? WHERE id = ? AND claim_token = ?",
                        ex.getClass().getSimpleName(),
                        pending.id(),
                        claim);
                return;
            }
        }
    }

    private record Pending(UUID id, String exchange, String routingKey, String json) {}
}
