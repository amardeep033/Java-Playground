package com.eventrelay.serviceb.delivery.messaging;

import com.eventrelay.serviceb.common.DomainValues;
import java.time.Instant;
import java.util.*;

// referred by both -- delivery service(rabbitmq) and completion service(http)
public record DeliveryStatusMessage(
        int schemaVersion,
        UUID messageId,
        UUID deliveryId,
        UUID eventId,
        UUID applicationId,
        UUID endpointId,
        String status,
        int attemptCount,
        long sequence,
        Integer httpStatus,
        String error,
        Instant nextAttemptAt,
        Instant updatedAt,
        List<Attempt> attempts) {
    public record Attempt(
            int attemptNumber,
            Integer httpStatus,
            String error,
            Instant startedAt,
            Instant completedAt,
            String responseBody,
            String contentType,
            boolean responseTruncated) {}

    public void validate() {
        if (schemaVersion != 2
                || messageId == null
                || deliveryId == null
                || eventId == null
                || applicationId == null
                || endpointId == null
                || updatedAt == null
                || sequence < 1
                || attemptCount < 1
                || attemptCount > 20
                || nextAttemptAt != null
                || status == null
                || !Set.of(DomainValues.SUCCEEDED, DomainValues.DEAD).contains(status)
                || !validHttp(httpStatus)
                || error != null && error.length() > 1000
                || attempts == null
                || attempts.size() != attemptCount)
            throw new IllegalArgumentException("Invalid final delivery status");
        for (int i = 0; i < attempts.size(); i++) {
            var a = attempts.get(i);
            if (a == null
                    || a.attemptNumber() != i + 1
                    || a.startedAt() == null
                    || a.completedAt() == null
                    || a.completedAt().isBefore(a.startedAt())
                    || !validHttp(a.httpStatus())
                    || a.responseBody() != null && a.responseBody().length() > 4096
                    || a.contentType() != null && a.contentType().length() > 256
                    || a.error() != null && a.error().length() > 1000)
                throw new IllegalArgumentException("Invalid delivery attempt");
        }
        var last = attempts.getLast();
        if (!Objects.equals(httpStatus, last.httpStatus())
                || !Objects.equals(error, last.error())
                || status.equals(DomainValues.SUCCEEDED)
                        && (error != null
                                || httpStatus == null
                                || httpStatus < 200
                                || httpStatus >= 300)
                || status.equals(DomainValues.DEAD)
                        && error == null
                        && httpStatus != null
                        && httpStatus >= 200
                        && httpStatus < 300)
            throw new IllegalArgumentException("Completion does not match its final attempt");
    }

    private static boolean validHttp(Integer value) {
        return value == null || value >= 100 && value <= 599;
    }
}
