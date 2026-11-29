package com.eventrelay.serviceb.delivery.dto;

import java.time.Instant;

public record WebhookResult(
        Integer httpStatus,
        String error,
        boolean retryable,
        Instant startedAt,
        Instant completedAt,
        String responseBody,
        String contentType,
        boolean responseTruncated) {
    public WebhookResult(
            Integer status, String error, boolean retryable, Instant started, Instant completed) {
        this(status, error, retryable, started, completed, null, null, false);
    }

    public boolean succeeded() {
        return error == null && httpStatus != null && httpStatus >= 200 && httpStatus < 300;
    }
}
