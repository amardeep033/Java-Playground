package com.eventrelay.servicea.common.config;

import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import com.eventrelay.servicea.common.messaging.ProcessingRetryPublisher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

@Configuration
@EnableScheduling
public class RabbitMqConfig {
    public static final String DELIVERY_EXCHANGE = "event-relay.delivery";
    public static final String RETRY_EXCHANGE = "event-relay.retry";
    public static final String STATUS_EXCHANGE = "event-relay.status";
    public static final String DELIVERY_QUEUE = "event-relay.delivery.main";
    public static final String STATUS_QUEUE = "event-relay.status.main";

    public static final String DEAD_EXCHANGE = "event-relay.dead";
    public static final String RETRY_QUEUE = "event-relay.delivery.retry";
    public static final String PROCESSING_RETRY_QUEUE = "event-relay.delivery.processing.retry";
    public static final String STATUS_RETRY_QUEUE = "event-relay.status.retry";
    public static final String DELIVERY_DLQ = "event-relay.delivery.dlq";
    public static final String STATUS_DLQ = "event-relay.status.dlq";
    public static final String DELIVERY_REQUESTED_KEY = "delivery.requested";
    public static final String DELIVERY_RETRY_KEY = "delivery.retry";
    public static final String PROCESSING_RETRY_KEY = "delivery.processing.retry";
    public static final String STATUS_RETRY_KEY = "status.retry";
    public static final String DELIVERY_DEAD_KEY = "delivery.dead";
    public static final String DELIVERY_COMPLETED_KEY = "delivery.completed";
    public static final String STATUS_DEAD_KEY = "status.dead";

    @Bean
    Declarables topology(@Value("${app.retry-delay-ms:30000}") int retry_delay,
            @Value("${app.processing-retry.delivery-delay-ms:30000}") int processing_delay,
            @Value("${app.processing-retry.status-delay-ms:30000}") int status_delay) {
        if (retry_delay <= 0 || processing_delay <= 0 || status_delay <= 0)
            throw new IllegalArgumentException("Retry delays must be positive");

        //configuration for both serviceA and serviceB
        var delivery = new DirectExchange(DELIVERY_EXCHANGE, true, false);
        var retry = new DirectExchange(RETRY_EXCHANGE, true, false);
        var status = new DirectExchange(STATUS_EXCHANGE, true, false);
        var dead = new DirectExchange(DEAD_EXCHANGE, true, false);

        // each queue has "E1 -> r1,r2"
        // each msg has "exchange name" and "routing key"
        // for each q {if match -> place}

        //A to B request
        var main = QueueBuilder.durable(DELIVERY_QUEUE)
                .deadLetterExchange(dead.getName())
                .deadLetterRoutingKey(DELIVERY_DEAD_KEY)
                .build();

        //retry in B
        var delayed = QueueBuilder.durable(RETRY_QUEUE)
                .ttl(retry_delay)
                .deadLetterExchange(delivery.getName())
                .deadLetterRoutingKey(DELIVERY_REQUESTED_KEY)
                .build();

        // retry delivery processing in B after a temporary failure
        var processing_retry = QueueBuilder.durable(PROCESSING_RETRY_QUEUE)
                .ttl(processing_delay)
                .deadLetterExchange(delivery.getName())
                .deadLetterRoutingKey(DELIVERY_REQUESTED_KEY)
                .build();

        //dlq in B
        var dlq = QueueBuilder.durable(DELIVERY_DLQ)
                .build();

        //B to A status
        var updates = QueueBuilder.durable(STATUS_QUEUE)
                .deadLetterExchange(dead.getName())
                .deadLetterRoutingKey(STATUS_DEAD_KEY)
                .build();

        // retry status processing in A after a temporary failure
        var status_retry = QueueBuilder.durable(STATUS_RETRY_QUEUE)
                .ttl(status_delay)
                .deadLetterExchange(status.getName())
                .deadLetterRoutingKey(DELIVERY_COMPLETED_KEY)
                .build();

        //B to A status dlq
        var status_dlq = QueueBuilder.durable(STATUS_DLQ)
                .build();

        return new Declarables(delivery, retry, status, dead, main, delayed, processing_retry, dlq, updates, status_retry, status_dlq,
                BindingBuilder.bind(main).to(delivery).with(DELIVERY_REQUESTED_KEY),
                BindingBuilder.bind(delayed).to(retry).with(DELIVERY_RETRY_KEY),
                BindingBuilder.bind(processing_retry).to(retry).with(PROCESSING_RETRY_KEY),
                BindingBuilder.bind(dlq).to(dead).with(DELIVERY_DEAD_KEY),
                BindingBuilder.bind(updates).to(status).with(DELIVERY_COMPLETED_KEY),
                BindingBuilder.bind(status_retry).to(retry).with(STATUS_RETRY_KEY),
                BindingBuilder.bind(status_dlq).to(dead).with(STATUS_DEAD_KEY));
    }

    @Bean
    ProcessingRetryPublisher processingRetryPublisher(RabbitTemplate rabbit) {
        return new ProcessingRetryPublisher(rabbit);
    }

    // ExecutorService
    @Bean
    ThreadPoolTaskScheduler taskScheduler() {
        var scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(2);
        scheduler.setThreadNamePrefix("service-a-worker-");
        scheduler.setWaitForTasksToCompleteOnShutdown(true);
        scheduler.setAwaitTerminationSeconds(10);
        return scheduler;
    }
}

// Same exchanges works because a direct exchange routes by exact key matching.
// Why use separate exchanges, then?
// - Logical separation between delivery, retry, status, and failures.
// - Different permissions or policies can be applied at the exchange level.
// - Easier operational understanding and future changes.
// - Independent routing changes without mixing different messaging concerns.
