#!/usr/bin/env bash
set -euo pipefail
PROJECT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
# Linux host networking reaches the services' loopback-only management listeners.
if docker container inspect event-relay-prometheus >/dev/null 2>&1; then
  docker start event-relay-prometheus >/dev/null
else
  docker run -d --name event-relay-prometheus --network host \
    --mount "type=bind,source=$PROJECT_DIR/devops/prometheus.yml,target=/etc/prometheus/prometheus.yml,readonly" \
    prom/prometheus:v3.2.1 \
    --config.file=/etc/prometheus/prometheus.yml \
    --web.listen-address=127.0.0.1:9090 >/dev/null
fi
echo "Prometheus: http://127.0.0.1:9090"
