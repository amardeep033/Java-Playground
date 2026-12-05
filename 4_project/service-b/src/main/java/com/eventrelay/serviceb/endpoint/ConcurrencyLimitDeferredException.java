package com.eventrelay.serviceb.endpoint;

// The command was not sent; retry the same message without spending a webhook attempt.
public class ConcurrencyLimitDeferredException extends RuntimeException {
    public ConcurrencyLimitDeferredException() {
        super("Endpoint concurrency limit reached");
    }
}
