package com.eventrelay.serviceb.delivery;

import com.eventrelay.serviceb.common.DomainValues;
import com.eventrelay.serviceb.common.config.RabbitMqConfig;
import com.eventrelay.serviceb.delivery.client.WebhookSender;
import com.eventrelay.serviceb.delivery.dto.WebhookResult;
import com.eventrelay.serviceb.delivery.messaging.*;
import com.eventrelay.serviceb.delivery.outbox.Outbox;
import com.eventrelay.serviceb.delivery.persistence.DeliveryStore;
import com.eventrelay.serviceb.endpoint.EndpointGates;
import com.eventrelay.serviceb.endpoint.EndpointRateLimiter;
import com.eventrelay.serviceb.endpoint.EndpointCircuitBreaker;
import com.eventrelay.serviceb.endpoint.CircuitOpenDeferredException;
import com.eventrelay.serviceb.endpoint.ConcurrencyLimitDeferredException;
import com.eventrelay.serviceb.endpoint.RateLimitDeferredException;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DeliveryService {
    private final DeliveryStore store;
    private final WebhookSender sender;
    private final EndpointGates gates;
    private final EndpointRateLimiter rateLimiter;
    private final EndpointCircuitBreaker circuitBreaker;
    private final Outbox outbox;
    private final long retryDelay;

    public DeliveryService(
            DeliveryStore store,
            WebhookSender sender,
            EndpointGates gates,
            EndpointRateLimiter rateLimiter,
            EndpointCircuitBreaker circuitBreaker,
            Outbox outbox,
            @Value("${app.retry-delay-ms:30000}") long retryDelay) {
        this.store = store;
        this.sender = sender;
        this.gates = gates;
        this.rateLimiter = rateLimiter;
        this.circuitBreaker = circuitBreaker;
        this.outbox = outbox;
        this.retryDelay = retryDelay;
    }

    // ACK happens in the listener only after this transaction has committed.
    @Transactional
    public boolean process(DeliveryCommand incoming) {
        incoming.validate();
        com.eventrelay.serviceb.common.telemetry.TraceContext.delivery(incoming.eventId(), incoming.deliveryId());
        com.eventrelay.serviceb.common.telemetry.TraceContext.scope(incoming.applicationId(), incoming.endpointId());

        // 1. deliveries
        // The delivery row lock serializes duplicates across workers and instances.
        var delivery = store.lock(incoming);

        // incoming is the command from the current RabbitMQ message.
        // snapshot(id, command, status, attempts, sequence) is the command stored for the delivery.
        var snapshot = delivery.command();

        // if earlier returned via do nothing, check for conflict because everything should match
        if (!snapshot.eventId().equals(incoming.eventId())
                || !snapshot.applicationId().equals(incoming.applicationId())
                || !snapshot.endpointId().equals(incoming.endpointId()))
            throw new IllegalArgumentException("Conflicting delivery identity");

        // if already processed, dont resend again
        if (store.seen(incoming.messageId())
                || delivery.status().equals(DomainValues.SUCCEEDED)
                || delivery.status().equals(DomainValues.DEAD)
                || incoming.attemptNumber() <= delivery.attempts()) {
            
            // 2. delivery_inbox
            store.processed(incoming.messageId(), incoming.deliveryId());

            // if dead -- dont requeue
            return delivery.status().equals(DomainValues.DEAD);
        }

        int attempt = delivery.attempts() + 1;
        if (incoming.attemptNumber() != attempt)
            throw new IllegalArgumentException("Out-of-order attempt");

        WebhookResult result;
        // gate enforces the per-endpoint concurrency limit across Service B instances
        // if no permit is available, defer instead of blocking the listener thread
        try (var permit = gates.tryAcquire(
                snapshot.endpointId(),
                snapshot.concurrencyLimit())) {
            if (permit == null)
                throw new ConcurrencyLimitDeferredException();
            // An open circuit defers this same attempt without spending a rate token.
            try (var circuitPermit = circuitBreaker.tryAcquire(snapshot.endpointId())) {
                if (circuitPermit == null)
                    throw new CircuitOpenDeferredException();
                // Redis rate limit is shared across instances; a denied permit defers this same attempt.
                if (!rateLimiter.tryAcquire(snapshot.endpointId(), snapshot.rateLimitPerSecond()))
                    throw new RateLimitDeferredException();

                // actual delivery
                try {
                    result = sender.send(snapshot, attempt);
                    if (result.cancellationPending())
                        permit.retainUntilExpiry();
                    circuitPermit.record(result);
                } catch (InterruptedException ex) {
                    permit.retainUntilExpiry();
                    circuitPermit.retainUntilExpiry();
                    throw ex;
                }
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Delivery interrupted", ex);
        }


        String status = result.succeeded() ? DomainValues.SUCCEEDED : result.retryable() && attempt < snapshot.maxAttempts() ? DomainValues.RETRY_SCHEDULED : DomainValues.DEAD;
        Instant nextAttempt = status.equals(DomainValues.RETRY_SCHEDULED) ? Instant.now().plusMillis(retryDelay) : null;

        // 3. delivery_attempts
        store.result(delivery, attempt, status, result, nextAttempt);

        if (!status.equals(DomainValues.RETRY_SCHEDULED)) {
            // The local variables contain the current attempt’s result, but they don’t contain the full history of earlier attempts
            var update = store.completion(delivery.id());
            update.validate();
            // 4. outbox_messages
            outbox.enqueue(
                    update.messageId(),
                    delivery.id(),
                    RabbitMqConfig.STATUS_EXCHANGE,
                    RabbitMqConfig.DELIVERY_COMPLETED_KEY,
                    update);
        }

        // put in retry -- which has ttl and main as dlx -- so auto moved to main
        // Path B :: retryable error like 500 - outbox - retry queue - main
        if (status.equals(DomainValues.RETRY_SCHEDULED)) {
            var retry = snapshot.forAttempt(attempt + 1);
            outbox.enqueue(
                    retry.messageId(),
                    delivery.id(),
                    RabbitMqConfig.RETRY_EXCHANGE,
                    RabbitMqConfig.DELIVERY_RETRY_KEY,
                    retry);
        }

        // 2. delivery_inbox
        store.processed(incoming.messageId(), incoming.deliveryId());
        return status.equals(DomainValues.DEAD);
    }
}

// 1. deliveries - each delivery
// 2. delivery_inbox - processed incoming message IDs, for duplicate detection -- One delivery can receive multiple messages: the original command, a retry command, and potentially duplicates of either
// 3. delivery_attempts - each attempt of each delivery
// 4. outbox_messages - final msg for service a through queue + internal retry (no retry via queue in service a)

// Webhook attempt fails
//     ↓
// Service B writes retry message to outbox
//     ↓
// Outbox poller publishes to retry exchange
//     ↓
// Retry queue holds message until TTL expires
//     ↓
// DLX routes expired message to delivery exchange
//     ↓
// Main queue → Service B tries again
