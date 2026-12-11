#!/usr/bin/env bash
set -euo pipefail
PROJECT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
OTEL_ENABLED=false source "$PROJECT_DIR/scripts/otel-env.sh"
mkdir -p "$(dirname "$OTEL_AGENT_PATH")"
if [[ ! -s "$OTEL_AGENT_PATH" ]]; then
  curl -fL --retry 2 -o "$OTEL_AGENT_PATH.tmp" \
    "https://repo.maven.apache.org/maven2/io/opentelemetry/javaagent/opentelemetry-javaagent/$OTEL_AGENT_VERSION/opentelemetry-javaagent-$OTEL_AGENT_VERSION.jar"
  mv "$OTEL_AGENT_PATH.tmp" "$OTEL_AGENT_PATH"
fi
printf '%s  %s\n' 'e43a270df53c6f423e0ab157be9c27ccc01d5dc3232e162fe54777573db2f149' "$OTEL_AGENT_PATH" | sha256sum -c -
if docker container inspect event-relay-otel-jaeger >/dev/null 2>&1; then
  docker start event-relay-otel-jaeger >/dev/null
elif docker compose version >/dev/null 2>&1; then
  docker compose -f "$PROJECT_DIR/devops/otel.compose.yml" up -d
else
  docker run -d --name event-relay-otel-jaeger \
    -p 127.0.0.1:16686:16686 -p 127.0.0.1:4318:4318 \
    jaegertracing/jaeger:2.17.0 >/dev/null
fi
echo "Jaeger: http://127.0.0.1:16686"
