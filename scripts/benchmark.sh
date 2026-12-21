#!/bin/sh
# Latency benchmark: builds and starts the app and PostgreSQL in their own Compose project (fresh
# database, simulator off, no host ports), runs k6/benchmark.js at each rate, and removes the stack.
# Results are printed and written to k6/results/benchmark-<rate>rps.json. See docs/benchmark.md.
#
# Usage:
#   ./scripts/benchmark.sh                          # 50, 100 and 200 screenings/s, 60 s each
#   RATES="100 400" DURATION=120s ./scripts/benchmark.sh
#
# Requirements: Docker with Compose v2.24+, OpenSSL (on Windows, run it in Git Bash).
# k6 runs on the same machine as the app, so state the hardware when you publish results.

set -eu
cd "$(dirname "$0")/.."

project=presettle-benchmark
compose() {
    docker compose -p "$project" -f compose.yaml -f k6/compose.yaml "$@"
}

PRESETTLE_TEST_API_KEY="pst_$(openssl rand 32 | openssl base64 -A | tr '+/' '-_' | tr -d '=')"
PRESETTLE_TEST_API_KEY_SHA256=$(printf '%s' "$PRESETTLE_TEST_API_KEY" | openssl dgst -sha256 -r | cut -d ' ' -f 1)
PRESETTLE_SIMULATOR_ENABLED=false
DURATION=${DURATION:-60s}
export PRESETTLE_TEST_API_KEY PRESETTLE_TEST_API_KEY_SHA256 PRESETTLE_SIMULATOR_ENABLED DURATION

trap 'compose --profile k6 down --volumes --remove-orphans >/dev/null 2>&1' EXIT

docker info --format 'Docker: {{.NCPU}} CPUs, {{.MemTotal}} bytes of memory, {{.OperatingSystem}}'
compose up --build --detach --quiet-pull app

for rate in ${RATES:-50 100 200}; do
    RATE=$rate compose run --rm k6 run --quiet benchmark.js
done
