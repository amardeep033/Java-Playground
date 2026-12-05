package com.eventrelay.serviceb.delivery.messaging;

import com.eventrelay.serviceb.common.config.RabbitMqConfig;
import com.eventrelay.serviceb.delivery.DeliveryService;
import com.eventrelay.serviceb.endpoint.RateLimitDeferredException;
import com.eventrelay.serviceb.endpoint.ConcurrencyLimitDeferredException;
import com.eventrelay.serviceb.endpoint.CircuitOpenDeferredException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import java.io.IOException;
import com.eventrelay.serviceb.common.messaging.ProcessingRetryPublisher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
public class DeliveryListener {
    private final ObjectMapper mapper;
    private final DeliveryService service;
    private final ProcessingRetryPublisher retry;
    private final int maxRetries;

    public DeliveryListener(ObjectMapper mapper, DeliveryService service, ProcessingRetryPublisher retry,
            @Value("${app.processing-retry.delivery-max:10}") int maxRetries) {
        if (maxRetries < 0) throw new IllegalArgumentException("Delivery retry limit cannot be negative");
        this.mapper = mapper;
        this.service = service;
        this.retry = retry;
        this.maxRetries = maxRetries;
    }

    // ------------------------------------------------

    @RabbitListener(queues = RabbitMqConfig.DELIVERY_QUEUE)
    public void receive(Message message, Channel channel) throws IOException {
        long tag = message.getMessageProperties().getDeliveryTag();
        DeliveryCommand command;
        try {
            if (message.getBody().length > 2_000_000)
                throw new IllegalArgumentException("Delivery command too large");
            command = mapper.readValue(message.getBody(), DeliveryCommand.class);
            if (command == null) 
                throw new IllegalArgumentException("Empty message");
            command.validate();
        } catch (JsonProcessingException | IllegalArgumentException ex) {
            // reject and dont retry -- pass to dlq
            channel.basicReject(tag, false);
            return;
        }

        try {

            boolean dead = service.process(command); // Path B :: retryable error like 500 - outbox - retry queue - main

            // can return dead even if attempt exhausted -- so that we can send to dlq -- so that we dont retry again
            if (dead)
                // Path D :: permanent error or exhausted attempts - dlq
                channel.basicReject(tag, false); // reject and dont retry -- pass to dlq
            else
                // Path A :: main - processed - acknowledged
                // Note: acknowledge in case of success + retry both -- so that rabbitmq dont send back the same msg again
                channel.basicAck(tag, false);
        } catch (RateLimitDeferredException | ConcurrencyLimitDeferredException | CircuitOpenDeferredException ex) {
            // Rate/concurrency limit or open circuit -- defer the same message without consuming an attempt.
            var result = retry.defer(message, RabbitMqConfig.RETRY_EXCHANGE, RabbitMqConfig.PROCESSING_RETRY_KEY);
            if (result == ProcessingRetryPublisher.Result.PUBLISHED)
                channel.basicAck(tag, false);
            else
                channel.basicNack(tag, false, true);
        } catch (IllegalArgumentException ex) {
            // reject and dont retry -- pass to dlq
            channel.basicReject(tag, false);
        } catch (RuntimeException ex) {
            // Path C :: runtime error - processing retry queue - main
            // publish original message without changing the webhook attempt; ack only after confirmation
            var result = retry.publish(message, RabbitMqConfig.RETRY_EXCHANGE, RabbitMqConfig.PROCESSING_RETRY_KEY, maxRetries);
            switch (result) {
                case PUBLISHED -> channel.basicAck(tag, false);
                case FAILED -> channel.basicNack(tag, false, true); // keep original for redelivery
                case EXHAUSTED, INVALID -> channel.basicReject(tag, false); // delivery dlq
            }
        }
    }
}

// Path A :: main - processed - acknowledged 
// Path B :: 500 error - retry queue - main 
// Path C :: runtime error - processing retry queue - main
// Path D :: permanent error - dlq 

// webhook retries use outbox; processing retries publish directly when the database may be unavailable
// the listener keeps the original message unacknowledged until the retry publish is confirmed
