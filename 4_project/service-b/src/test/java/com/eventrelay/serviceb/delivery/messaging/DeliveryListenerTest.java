package com.eventrelay.serviceb.delivery.messaging;

import com.eventrelay.serviceb.common.messaging.ProcessingRetryPublisher;
import com.eventrelay.serviceb.common.config.RabbitMqConfig;
import com.eventrelay.serviceb.delivery.DeliveryService;
import com.eventrelay.serviceb.endpoint.RateLimitDeferredException;
import com.eventrelay.serviceb.endpoint.ConcurrencyLimitDeferredException;
import com.eventrelay.serviceb.endpoint.CircuitOpenDeferredException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class DeliveryListenerTest {
    private final ObjectMapper mapper = mock(ObjectMapper.class);
    private final DeliveryService service = mock(DeliveryService.class);
    private final RabbitTemplate rabbit = mock(RabbitTemplate.class);
    private final Channel channel = mock(Channel.class);
    private final DeliveryCommand command = new DeliveryCommand(1, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
            UUID.randomUUID(), UUID.randomUUID(), "order.created", "https://example.com", "{}", "encrypted", 1, 1, 1, 1000, 3, 1, Instant.now());
    private Message message;
    private DeliveryListener listener;

    @BeforeEach void setup() throws Exception {
        var properties = new MessageProperties();
        properties.setDeliveryTag(5);
        properties.setMessageId(command.messageId().toString());
        message = new Message(new byte[]{1, 2}, properties);
        when(mapper.readValue(message.getBody(), DeliveryCommand.class)).thenReturn(command);
        listener = new DeliveryListener(mapper, service, new ProcessingRetryPublisher(rabbit), 2);
    }

    @Test void processingFailurePublishesSameCommandAndIncrementsCounter() throws Exception {
        doThrow(new IllegalStateException()).when(service).process(command);
        doAnswer(invocation -> {
            Message copy = invocation.getArgument(2);
            assertArrayEquals(message.getBody(), copy.getBody());
            assertEquals(command.messageId().toString(), copy.getMessageProperties().getMessageId());
            assertEquals(Integer.valueOf(1), (Object) copy.getMessageProperties().getHeader(ProcessingRetryPublisher.RETRY_COUNT));
            assertNull(message.getMessageProperties().getHeader(ProcessingRetryPublisher.RETRY_COUNT));
            CorrelationData confirmation = invocation.getArgument(3);
            confirmation.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbit).send(eq(RabbitMqConfig.RETRY_EXCHANGE), eq(RabbitMqConfig.PROCESSING_RETRY_KEY), any(Message.class), any(CorrelationData.class));
        listener.receive(message, channel);
        var order = inOrder(rabbit, channel);
        order.verify(rabbit).send(eq(RabbitMqConfig.RETRY_EXCHANGE), eq(RabbitMqConfig.PROCESSING_RETRY_KEY), any(Message.class), any(CorrelationData.class));
        order.verify(channel).basicAck(5, false);
    }

    @Test void rateLimitedDeliveryIsDeferredWithoutIncreasingRetryCount() throws Exception {
        message.getMessageProperties().setHeader(ProcessingRetryPublisher.RETRY_COUNT, 1);
        doThrow(new RateLimitDeferredException()).when(service).process(command);
        doAnswer(invocation -> {
            Message copy = invocation.getArgument(2);
            assertArrayEquals(message.getBody(), copy.getBody());
            assertEquals(command.messageId().toString(), copy.getMessageProperties().getMessageId());
            assertEquals(Integer.valueOf(1), (Object) copy.getMessageProperties().getHeader(ProcessingRetryPublisher.RETRY_COUNT));
            CorrelationData confirmation = invocation.getArgument(3);
            confirmation.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbit).send(eq(RabbitMqConfig.RETRY_EXCHANGE), eq(RabbitMqConfig.PROCESSING_RETRY_KEY), any(Message.class), any(CorrelationData.class));
        listener.receive(message, channel);
        verify(channel).basicAck(5, false);
        verify(channel, never()).basicReject(anyLong(), anyBoolean());
    }

    @Test void failedRateLimitDeferralRequeuesOriginal() throws Exception {
        doThrow(new RateLimitDeferredException()).when(service).process(command);
        doThrow(new IllegalStateException()).when(rabbit).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));
        listener.receive(message, channel);
        verify(channel).basicNack(5, false, true);
        verify(channel, never()).basicAck(anyLong(), anyBoolean());
    }

    @Test void concurrencyLimitedDeliveryIsDeferredWithoutIncreasingRetryCount() throws Exception {
        message.getMessageProperties().setHeader(ProcessingRetryPublisher.RETRY_COUNT, 1);
        doThrow(new ConcurrencyLimitDeferredException()).when(service).process(command);
        doAnswer(invocation -> {
            Message copy = invocation.getArgument(2);
            assertArrayEquals(message.getBody(), copy.getBody());
            assertEquals(command.messageId().toString(), copy.getMessageProperties().getMessageId());
            assertEquals(Integer.valueOf(1), (Object) copy.getMessageProperties().getHeader(ProcessingRetryPublisher.RETRY_COUNT));
            CorrelationData confirmation = invocation.getArgument(3);
            confirmation.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbit).send(eq(RabbitMqConfig.RETRY_EXCHANGE), eq(RabbitMqConfig.PROCESSING_RETRY_KEY), any(Message.class), any(CorrelationData.class));
        listener.receive(message, channel);
        verify(channel).basicAck(5, false);
        verify(channel, never()).basicReject(anyLong(), anyBoolean());
    }

    @Test void openCircuitDefersWithoutIncreasingRetryCount() throws Exception {
        message.getMessageProperties().setHeader(ProcessingRetryPublisher.RETRY_COUNT, 1);
        doThrow(new CircuitOpenDeferredException()).when(service).process(command);
        doAnswer(invocation -> {
            Message copy = invocation.getArgument(2);
            assertArrayEquals(message.getBody(), copy.getBody());
            assertEquals(Integer.valueOf(1), (Object) copy.getMessageProperties().getHeader(ProcessingRetryPublisher.RETRY_COUNT));
            CorrelationData confirmation = invocation.getArgument(3);
            confirmation.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbit).send(eq(RabbitMqConfig.RETRY_EXCHANGE), eq(RabbitMqConfig.PROCESSING_RETRY_KEY), any(Message.class), any(CorrelationData.class));
        listener.receive(message, channel);
        verify(channel).basicAck(5, false);
    }

    @Test void failedPublishRequeuesOriginalWithoutChangingCount() throws Exception {
        message.getMessageProperties().setHeader(ProcessingRetryPublisher.RETRY_COUNT, 1);
        doThrow(new IllegalStateException()).when(service).process(command);
        doThrow(new IllegalStateException()).when(rabbit).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));
        listener.receive(message, channel);
        verify(channel).basicNack(5, false, true);
        verify(channel, never()).basicAck(anyLong(), anyBoolean());
        assertEquals(Integer.valueOf(1), (Object) message.getMessageProperties().getHeader(ProcessingRetryPublisher.RETRY_COUNT));
    }

    @Test void subsequentRetryIncrementsOnlyTheCopiedHeader() throws Exception {
        message.getMessageProperties().setHeader(ProcessingRetryPublisher.RETRY_COUNT, 1);
        doThrow(new IllegalStateException()).when(service).process(command);
        doAnswer(invocation -> {
            Message copy = invocation.getArgument(2);
            assertEquals(Integer.valueOf(2), (Object) copy.getMessageProperties().getHeader(ProcessingRetryPublisher.RETRY_COUNT));
            CorrelationData confirmation = invocation.getArgument(3);
            confirmation.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbit).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));
        listener.receive(message, channel);
        verify(channel).basicAck(5, false);
        assertEquals(Integer.valueOf(1), (Object) message.getMessageProperties().getHeader(ProcessingRetryPublisher.RETRY_COUNT));
    }

    @Test void malformedCounterGoesToDlq() throws Exception {
        message.getMessageProperties().setHeader(ProcessingRetryPublisher.RETRY_COUNT, "invalid");
        doThrow(new IllegalStateException()).when(service).process(command);
        listener.receive(message, channel);
        verify(channel).basicReject(5, false);
        verifyNoInteractions(rabbit);
    }

    @Test void exhaustedProcessingRetriesGoToDlq() throws Exception {
        message.getMessageProperties().setHeader(ProcessingRetryPublisher.RETRY_COUNT, 2);
        doThrow(new IllegalStateException()).when(service).process(command);
        listener.receive(message, channel);
        verify(channel).basicReject(5, false);
        verifyNoInteractions(rabbit);
    }

    @Test void completedAndDeadDeliveriesRetainExistingHandling() throws Exception {
        when(service.process(command)).thenReturn(false, true);
        listener.receive(message, channel);
        listener.receive(message, channel);
        verify(channel).basicAck(5, false);
        verify(channel).basicReject(5, false);
        verifyNoInteractions(rabbit);
    }
}
