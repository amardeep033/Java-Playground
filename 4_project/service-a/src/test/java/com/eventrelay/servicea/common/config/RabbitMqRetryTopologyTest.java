package com.eventrelay.servicea.common.config;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Queue;
import static org.junit.jupiter.api.Assertions.*;

class RabbitMqRetryTopologyTest {
    @Test void statusRetryReturnsToStatusMainAfterDelay() {
        var declarables = new RabbitMqConfig().topology(10000, 20000, 12345).getDeclarables();
        var queue = declarables.stream().filter(Queue.class::isInstance).map(Queue.class::cast)
                .filter(q -> q.getName().equals(RabbitMqConfig.STATUS_RETRY_QUEUE)).findFirst().orElseThrow();
        assertEquals(12345, queue.getArguments().get("x-message-ttl"));
        assertEquals(RabbitMqConfig.STATUS_EXCHANGE, queue.getArguments().get("x-dead-letter-exchange"));
        assertEquals(RabbitMqConfig.DELIVERY_COMPLETED_KEY, queue.getArguments().get("x-dead-letter-routing-key"));
        assertTrue(declarables.stream().filter(Binding.class::isInstance).map(Binding.class::cast)
                .anyMatch(b -> b.getDestination().equals(RabbitMqConfig.STATUS_RETRY_QUEUE)
                        && b.getExchange().equals(RabbitMqConfig.RETRY_EXCHANGE)
                        && b.getRoutingKey().equals(RabbitMqConfig.STATUS_RETRY_KEY)));
    }
    @Test void deliveryProcessingRetryHasIndependentDelayAndReturnsToMain() {
        var declarables = new RabbitMqConfig().topology(10000, 20000, 12345).getDeclarables();
        var queue = declarables.stream().filter(Queue.class::isInstance).map(Queue.class::cast)
                .filter(q -> q.getName().equals(RabbitMqConfig.PROCESSING_RETRY_QUEUE)).findFirst().orElseThrow();
        assertEquals(20000, queue.getArguments().get("x-message-ttl"));
        assertEquals(RabbitMqConfig.DELIVERY_EXCHANGE, queue.getArguments().get("x-dead-letter-exchange"));
        assertEquals(RabbitMqConfig.DELIVERY_REQUESTED_KEY, queue.getArguments().get("x-dead-letter-routing-key"));
        assertTrue(declarables.stream().filter(Binding.class::isInstance).map(Binding.class::cast)
                .anyMatch(b -> b.getDestination().equals(RabbitMqConfig.PROCESSING_RETRY_QUEUE)
                        && b.getExchange().equals(RabbitMqConfig.RETRY_EXCHANGE)
                        && b.getRoutingKey().equals(RabbitMqConfig.PROCESSING_RETRY_KEY)));
    }
}
