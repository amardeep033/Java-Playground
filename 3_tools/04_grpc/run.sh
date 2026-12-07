#!/usr/bin/env bash
set -euo pipefail
cd -- "$(dirname -- "${BASH_SOURCE[0]}")"
command -v java >/dev/null || { echo 'Java 21+ is required.' >&2; exit 1; }
command -v mvn >/dev/null || { echo 'Maven is required.' >&2; exit 1; }
case "${1:-server}" in
  server) main=com.example.grpc.ServerMain ;;
  client) main=com.example.grpc.ClientMain ;;
  *) echo 'Usage: ./run.sh [server|client]' >&2; exit 1 ;;
esac
mvn -q -f app/pom.xml compile exec:java -Dexec.mainClass="$main"
