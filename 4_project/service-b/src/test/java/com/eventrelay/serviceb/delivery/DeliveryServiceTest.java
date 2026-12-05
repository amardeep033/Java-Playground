package com.eventrelay.serviceb.delivery;

import com.eventrelay.serviceb.delivery.client.WebhookSender;
import com.eventrelay.serviceb.delivery.dto.DeliveryRecord;
import com.eventrelay.serviceb.delivery.dto.WebhookResult;
import com.eventrelay.serviceb.delivery.messaging.*;
import com.eventrelay.serviceb.delivery.outbox.Outbox;
import com.eventrelay.serviceb.delivery.persistence.DeliveryStore;
import com.eventrelay.serviceb.endpoint.EndpointGates;
import com.eventrelay.serviceb.endpoint.EndpointRateLimiter;
import com.eventrelay.serviceb.endpoint.RateLimitDeferredException;
import com.eventrelay.serviceb.endpoint.ConcurrencyLimitDeferredException;
import com.eventrelay.serviceb.endpoint.EndpointCircuitBreaker;
import com.eventrelay.serviceb.endpoint.CircuitOpenDeferredException;
import java.time.Instant;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DeliveryServiceTest {
    @Mock DeliveryStore store;
    @Mock WebhookSender sender;
    @Mock Outbox outbox;
    @Mock EndpointRateLimiter rateLimiter;
    @Mock StringRedisTemplate redis;
    @Mock StringRedisTemplate breakerRedis;
    DeliveryService service;
    DeliveryCommand command;

    @BeforeEach
    void setUp() {
        service = new DeliveryService(store, sender, new EndpointGates(redis, 120000), rateLimiter,
                new EndpointCircuitBreaker(breakerRedis, 5, 30000, 120000, 3600000), outbox, 1000);
        lenient().when(redis.execute(any(RedisScript.class), anyList(), any(), any(), any())).thenReturn(1L);
        lenient().when(breakerRedis.execute(any(RedisScript.class), anyList(), any(), any(), any())).thenReturn("C:123");
        lenient().when(rateLimiter.tryAcquire(any(), anyInt())).thenReturn(true);
        command =
                new DeliveryCommand(
                        1,
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "order.created",
                        "https://example.com/hook",
                        "{}",
                        "encrypted",
                        1,
                        10,
                        2,
                        10000,
                        3,
                        1,
                        Instant.now());
    }

    @Test
    void openCircuitDefersWithoutSpendingRateTokenOrRecordingAttempt() {
        when(store.lock(command)).thenReturn(new DeliveryRecord(command.deliveryId(), command, "PENDING", 0, 0));
        when(breakerRedis.execute(any(RedisScript.class), anyList(), any(), any(), any())).thenReturn("");
        assertThrows(CircuitOpenDeferredException.class, () -> service.process(command));
        verifyNoInteractions(sender, outbox, rateLimiter);
        verify(store, never()).result(any(), anyInt(), any(), any(), any());
        verify(store, never()).processed(any(), any());
    }

    @Test
    void concurrencyLimitDefersWithoutRecordingAnAttemptOrSpendingRateToken() {
        when(store.lock(command)).thenReturn(new DeliveryRecord(command.deliveryId(), command, "PENDING", 0, 0));
        when(redis.execute(any(RedisScript.class), anyList(), any(), any(), any())).thenReturn(0L);
        assertThrows(ConcurrencyLimitDeferredException.class, () -> service.process(command));
        verifyNoInteractions(sender, outbox, rateLimiter);
        verify(store, never()).result(any(), anyInt(), any(), any(), any());
        verify(store, never()).processed(any(), any());
    }

    @Test
    void rateLimitDefersWithoutRecordingAnAttempt() {
        when(store.lock(command)).thenReturn(new DeliveryRecord(command.deliveryId(), command, "PENDING", 0, 0));
        when(rateLimiter.tryAcquire(command.endpointId(), command.rateLimitPerSecond())).thenReturn(false);
        assertThrows(RateLimitDeferredException.class, () -> service.process(command));
        verifyNoInteractions(sender, outbox);
        verify(store, never()).result(any(), anyInt(), any(), any(), any());
        verify(store, never()).processed(any(), any());
    }

    @Test
    void redisFailureDefersWithoutRecordingAnAttempt() {
        when(store.lock(command)).thenReturn(new DeliveryRecord(command.deliveryId(), command, "PENDING", 0, 0));
        when(rateLimiter.tryAcquire(command.endpointId(), command.rateLimitPerSecond())).thenThrow(new IllegalStateException("Redis unavailable"));
        assertThrows(IllegalStateException.class, () -> service.process(command));
        verifyNoInteractions(sender, outbox);
        verify(store, never()).result(any(), anyInt(), any(), any(), any());
    }

    @Test
    void timeoutRetainsThePermitUntilItsLeaseExpires() throws Exception {
        when(store.lock(command)).thenReturn(new DeliveryRecord(command.deliveryId(), command, "PENDING", 0, 0));
        var result = new WebhookResult(null, "Request timed out", true, Instant.now(), Instant.now(), null, null, false, true);
        when(sender.send(command, 1)).thenReturn(result);
        assertFalse(service.process(command));
        verify(redis, never()).execute(any(RedisScript.class), anyList(), anyString());
        verify(store).result(any(), eq(1), eq("RETRY_SCHEDULED"), eq(result), notNull());
    }

    @Test
    void failedPermitReleaseDoesNotRollbackSuccessfulWebhook() throws Exception {
        when(store.lock(command)).thenReturn(new DeliveryRecord(command.deliveryId(), command, "PENDING", 0, 0));
        when(sender.send(command, 1)).thenReturn(new WebhookResult(204, null, false, Instant.now(), Instant.now()));
        when(store.completion(command.deliveryId())).thenReturn(completion("SUCCEEDED", 1, 204, null));
        when(redis.execute(any(RedisScript.class), anyList(), anyString())).thenThrow(new IllegalStateException("Redis unavailable"));
        assertFalse(service.process(command));
        verify(store).result(any(), eq(1), eq("SUCCEEDED"), any(), isNull());
    }

    @Test
    void duplicateSucceededDeliveryNeverCallsTheEndpointAgain() {
        when(store.lock(command))
                .thenReturn(new DeliveryRecord(command.deliveryId(), command, "SUCCEEDED", 1, 1));
        assertFalse(service.process(command));
        verifyNoInteractions(sender, outbox);
        verify(store).processed(command.messageId(), command.deliveryId());
    }

    @Test
    void transientFailureCreatesOnlyAnInternalRetry() throws Exception {
        when(store.lock(command))
                .thenReturn(new DeliveryRecord(command.deliveryId(), command, "PENDING", 0, 0));
        var result = new WebhookResult(503, "HTTP 503", true, Instant.now(), Instant.now());
        when(sender.send(command, 1)).thenReturn(result);
        assertFalse(service.process(command));
        verify(store).result(any(), eq(1), eq("RETRY_SCHEDULED"), eq(result), notNull());
        var retry = ArgumentCaptor.forClass(DeliveryCommand.class);
        verify(outbox)
                .enqueue(
                        any(),
                        eq(command.deliveryId()),
                        eq("event-relay.retry"),
                        eq("delivery.retry"),
                        retry.capture());
        assertEquals(2, retry.getValue().attemptNumber());
        assertNotEquals(command.messageId(), retry.getValue().messageId());
        assertEquals(command.deliveryId(), retry.getValue().deliveryId());
        verify(outbox, never()).enqueue(any(), any(), eq("event-relay.status"), any(), any());
    }

    @Test
    void retryExhaustionIsDeadWithoutAnotherRetry() throws Exception {
        var last = command.forAttempt(3);
        when(store.lock(last))
                .thenReturn(
                        new DeliveryRecord(command.deliveryId(), command, "RETRY_SCHEDULED", 2, 2));
        var result = new WebhookResult(503, "HTTP 503", true, Instant.now(), Instant.now());
        when(sender.send(command, 3)).thenReturn(result);
        when(store.completion(command.deliveryId()))
                .thenReturn(completion("DEAD", 3, 503, "HTTP 503"));
        assertTrue(service.process(last));
        verify(store).result(any(), eq(3), eq("DEAD"), eq(result), isNull());
        verify(outbox, never()).enqueue(any(), any(), eq("event-relay.retry"), any(), any());
    }

    @Test
    void permanentFailureDoesNotRetry() throws Exception {
        when(store.lock(command))
                .thenReturn(new DeliveryRecord(command.deliveryId(), command, "PENDING", 0, 0));
        when(sender.send(command, 1))
                .thenReturn(
                        new WebhookResult(400, "HTTP 400", false, Instant.now(), Instant.now()));
        when(store.completion(command.deliveryId()))
                .thenReturn(completion("DEAD", 1, 400, "HTTP 400"));
        assertTrue(service.process(command));
        verify(outbox, never()).enqueue(any(), any(), eq("event-relay.retry"), any(), any());
    }

    @Test
    void blockedDestinationBecomesDeadWithoutRetry() throws Exception {
        when(store.lock(command)).thenReturn(new DeliveryRecord(command.deliveryId(), command, "PENDING", 0, 0));
        var result = new WebhookResult(null, "Webhook destination is not allowed", false, Instant.now(), Instant.now());
        when(sender.send(command, 1)).thenReturn(result);
        when(store.completion(command.deliveryId())).thenReturn(completion("DEAD", 1, null, result.error()));
        assertTrue(service.process(command));
        verify(store).result(any(), eq(1), eq("DEAD"), eq(result), isNull());
        verify(outbox, never()).enqueue(any(), any(), eq("event-relay.retry"), any(), any());
    }

    @Test
    void futureAttemptIsRejectedBeforeSending() {
        var future = command.forAttempt(3);
        when(store.lock(future))
                .thenReturn(new DeliveryRecord(command.deliveryId(), command, "PENDING", 0, 0));
        assertThrows(IllegalArgumentException.class, () -> service.process(future));
        verifyNoInteractions(sender, outbox);
    }

    @Test
    void successPublishesAStatusWithoutARetry() throws Exception {
        when(store.lock(command))
                .thenReturn(new DeliveryRecord(command.deliveryId(), command, "PENDING", 0, 0));
        var result = new WebhookResult(204, null, false, Instant.now(), Instant.now());
        when(sender.send(command, 1)).thenReturn(result);
        var completion = completion("SUCCEEDED", 1, 204, null);
        when(store.completion(command.deliveryId())).thenReturn(completion);
        assertFalse(service.process(command));
        verify(outbox)
                .enqueue(
                        eq(completion.messageId()),
                        eq(command.deliveryId()),
                        eq("event-relay.status"),
                        eq("delivery.completed"),
                        eq(completion));
        verify(store).result(any(), eq(1), eq("SUCCEEDED"), eq(result), isNull());
        verify(outbox, never()).enqueue(any(), any(), eq("event-relay.retry"), any(), any());
    }

    @Test
    void retryClassificationMatchesDeliveryPolicy() {
        for (int code : new int[] {408, 425, 429, 500, 502, 503, 504})
            assertTrue(WebhookSender.retryable(code));
        for (int code : new int[] {200, 204, 301, 302, 400, 401, 403, 404, 422})
            assertFalse(WebhookSender.retryable(code));
    }

    private DeliveryStatusMessage completion(String status, int count, Integer http, String error) {
        var now = Instant.now();
        var attempts =
                IntStream.rangeClosed(1, count)
                        .mapToObj(
                                i ->
                                        new DeliveryStatusMessage.Attempt(
                                                i,
                                                i == count ? http : Integer.valueOf(503),
                                                i == count ? error : "HTTP 503",
                                                now,
                                                now,
                                                null,
                                                null,
                                                false))
                        .toList();
        return new DeliveryStatusMessage(
                2,
                UUID.randomUUID(),
                command.deliveryId(),
                command.eventId(),
                command.applicationId(),
                command.endpointId(),
                status,
                count,
                count,
                http,
                error,
                null,
                now,
                attempts);
    }
}
