package com.eventrelay.servicea.delivery.messaging;

import com.eventrelay.servicea.common.config.RabbitMqConfig;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import java.io.IOException;
import com.eventrelay.servicea.common.messaging.ProcessingRetryPublisher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
public class StatusListener {
    private final ObjectMapper mapper;
    private final StatusUpdateService service;
    private final ProcessingRetryPublisher retry;
    private final int maxRetries;

    public StatusListener(ObjectMapper mapper, StatusUpdateService service, ProcessingRetryPublisher retry,
            @Value("${app.processing-retry.status-max:10}") int maxRetries) {
        if (maxRetries < 0) throw new IllegalArgumentException("Status retry limit cannot be negative");
        this.mapper = mapper;
        this.service = service;
        this.retry = retry;
        this.maxRetries = maxRetries;
    }

    // listens from service B to service A msgs
    @RabbitListener(queues = RabbitMqConfig.STATUS_QUEUE)
    public void receive(Message message, Channel channel) throws IOException {

        long tag = message.getMessageProperties().getDeliveryTag();
        DeliveryStatusMessage update;
        try {
            if (message.getBody().length > 524288)
                throw new IllegalArgumentException("Status message is too large");
            
            update = mapper.readValue(message.getBody(), DeliveryStatusMessage.class);
            if (update == null)
                throw new IllegalArgumentException("Empty message");

            update.validate();
        } catch (JsonProcessingException | IllegalArgumentException ex) {
            // reject and dont retry -- pass to dlq
            channel.basicReject(tag, false);
            return;
        }
        

        try {
            // apply update and then acknowledge the msg
            service.apply(update);
            channel.basicAck(tag, false);
        } catch (IllegalArgumentException ex) {
            // reject and dont retry -- pass to dlq
            channel.basicReject(tag, false);
        } catch (RuntimeException ex) {
            // temporary service a issue like db connection -- send to retry queue before acknowledging
            var result = retry.publish(message, RabbitMqConfig.RETRY_EXCHANGE, RabbitMqConfig.STATUS_RETRY_KEY, maxRetries);
            switch (result) {
                case PUBLISHED -> channel.basicAck(tag, false);
                case FAILED -> channel.basicNack(tag, false, true); // keep original for redelivery
                case EXHAUSTED, INVALID -> channel.basicReject(tag, false); // status dlq
            }
        }
    }
}

// basicReject → Reject one message only.
// basicNack → Reject one or multiple messages.
