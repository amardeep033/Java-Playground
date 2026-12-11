package com.eventrelay.serviceb.common.telemetry;

import com.eventrelay.serviceb.common.config.RabbitMqConfig;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** A cached database-wide observation, not a sum of per-instance backlogs. */
@Component
public class OutboxAgeMetrics {
    private static final Logger log = LoggerFactory.getLogger(OutboxAgeMetrics.class);
    private static final String QUERY = """
            SELECT COALESCE(GREATEST(EXTRACT(EPOCH FROM (CURRENT_TIMESTAMP - MIN(created_at))), 0), 0)::double precision
            FROM service_b.outbox_messages
            WHERE published_at IS NULL AND exchange_name = ? AND routing_key = ?
            """;
    private final JdbcTemplate db;
    private volatile double age = Double.NaN;

    public OutboxAgeMetrics(JdbcTemplate db, MeterRegistry meters) {
        this.db = db;
        Gauge.builder("event_relay.completion_outbox.oldest_unpublished_age", this, m -> m.age)
                .description("Age of oldest unpublished completion message; NaN when refresh is unavailable")
                .baseUnit("seconds").register(meters);
    }

    @Scheduled(fixedDelayString = "${app.telemetry.outbox-refresh-ms:5000}")
    public void refresh() {
        try {
            Double observed = db.queryForObject(QUERY, Double.class,
                    RabbitMqConfig.STATUS_EXCHANGE, RabbitMqConfig.DELIVERY_COMPLETED_KEY);
            age = observed == null ? Double.NaN : observed;
        } catch (RuntimeException ex) {
            age = Double.NaN;
            log.warn("Outbox age refresh unavailable ({})", ex.getClass().getSimpleName());
        }
    }
}
