package com.eventrelay.serviceb.common.telemetry;

import io.opentelemetry.api.GlobalOpenTelemetry;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.propagation.W3CTraceContextPropagator;
import io.opentelemetry.context.Context;
import io.opentelemetry.context.propagation.TextMapGetter;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Propagation only: no SDK initialization, broker headers, or business state. */
public final class TraceContext {
    private static final W3CTraceContextPropagator PROPAGATOR = W3CTraceContextPropagator.getInstance();
    private static final TextMapGetter<Map<String, String>> GETTER = new TextMapGetter<>() {
        public Iterable<String> keys(Map<String, String> carrier) { return carrier.keySet(); }
        public String get(Map<String, String> carrier, String key) { return carrier.get(key); }
    };

    private TraceContext() {}

    public record Saved(String traceparent, String tracestate) {}

    public static Saved capture() {
        var carrier = new HashMap<String, String>();
        PROPAGATOR.inject(Context.current(), carrier, Map::put);
        return new Saved(carrier.get("traceparent"), carrier.get("tracestate"));
    }

    public static Span startOutbox(String traceparent, String tracestate) {
        var carrier = new HashMap<String, String>();
        if (traceparent != null) carrier.put("traceparent", traceparent);
        if (tracestate != null) carrier.put("tracestate", tracestate);
        Context parent = PROPAGATOR.extract(Context.root(), carrier, GETTER);
        // Look up the agent-backed tracer at use time; no SDK is created here.
        return GlobalOpenTelemetry.getTracer("event-relay")
                .spanBuilder("outbox.process").setParent(parent).startSpan();
    }

    public static void scope(UUID applicationId, UUID endpointId) {
        Span.current().setAttribute("event_relay.application.id", applicationId.toString());
        Span.current().setAttribute("event_relay.endpoint.id", endpointId.toString());
    }

    public static void delivery(UUID eventId, UUID deliveryId) {
        Span.current().setAttribute("event_relay.event.id", eventId.toString());
        Span.current().setAttribute("event_relay.delivery.id", deliveryId.toString());
    }
}
