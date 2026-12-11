#!/usr/bin/env bash
# Sourced by launchers and the isolated verification harness.
OTEL_AGENT_VERSION=2.33.1
OTEL_AGENT_PATH="$PROJECT_DIR/.local/otel/opentelemetry-javaagent-$OTEL_AGENT_VERSION.jar"
if [[ "${OTEL_ENABLED:-true}" == "true" ]]; then
  if [[ ! -s "$OTEL_AGENT_PATH" ]]; then
    echo "Missing pinned OTel agent. Run: scripts/setup_otel.sh" >&2
    exit 1
  fi
  export OTEL_SERVICE_NAME="${OTEL_SERVICE_NAME:-$OTEL_COMPONENT}"
  export OTEL_TRACES_EXPORTER=otlp
  export OTEL_EXPORTER_OTLP_PROTOCOL=http/protobuf
  export OTEL_EXPORTER_OTLP_ENDPOINT="${OTEL_EXPORTER_OTLP_ENDPOINT:-http://127.0.0.1:4318}"
  export OTEL_TRACES_SAMPLER="${OTEL_TRACES_SAMPLER:-always_on}"
  export OTEL_PROPAGATORS=tracecontext
  export OTEL_METRICS_EXPORTER=none
  export OTEL_LOGS_EXPORTER=none
  # Stable legacy messaging semantics: single-message consumers inherit their producer.
  # Do not enable the messaging semantic-convention preview without rerunning the gate.
  export OTEL_SEMCONV_STABILITY_OPT_IN=http
  export OTEL_INSTRUMENTATION_JDBC_QUERY_SANITIZATION_ENABLED=true
fi
