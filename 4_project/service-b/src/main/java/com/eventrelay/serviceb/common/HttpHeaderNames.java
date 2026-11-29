package com.eventrelay.serviceb.common;

public final class HttpHeaderNames {
    public static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    public static final String WEBHOOK_ID = "webhook-id";
    public static final String WEBHOOK_TIMESTAMP = "webhook-timestamp";
    public static final String WEBHOOK_SIGNATURE = "webhook-signature";
    public static final String EVENT_ID = "X-Event-Relay-Event-Id";
    public static final String EVENT_TYPE = "X-Event-Relay-Event-Type";
    public static final String ATTEMPT = "X-Event-Relay-Attempt";

    private HttpHeaderNames() {}
}
