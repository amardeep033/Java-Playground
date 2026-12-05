package com.eventrelay.serviceb.endpoint;

// The command was not sent; retry the same message without spending a webhook attempt.
public class RateLimitDeferredException extends RuntimeException {
    public RateLimitDeferredException() {
        super("Endpoint rate limit reached");
    }
}
