#!/bin/sh
# End-to-end test: builds and starts the Docker Compose demo in its own project (no host ports, so
# it can run next to the demo), runs k6/e2e.js against it, and removes it afterwards.
#
# Usage:
#   ./scripts/e2e.sh
#
# Requirements: Docker with Compose v2.24+, OpenSSL (on Windows, run it in Git Bash).

set -eu
cd "$(dirname "$0")/.."

project=presettle-e2e
compose() {
    docker compose -p "$project" -f compose.yaml -f k6/compose.yaml "$@"
}

# A throwaway API key for this run only; the app gets its hash, k6 gets the key.
PRESETTLE_TEST_API_KEY="pst_$(openssl rand 32 | openssl base64 -A | tr '+/' '-_' | tr -d '=')"
PRESETTLE_TEST_API_KEY_SHA256=$(printf '%s' "$PRESETTLE_TEST_API_KEY" | openssl dgst -sha256 -r | cut -d ' ' -f 1)
export PRESETTLE_TEST_API_KEY PRESETTLE_TEST_API_KEY_SHA256

trap 'compose --profile k6 down --volumes --remove-orphans >/dev/null 2>&1' EXIT

compose up --build --detach --quiet-pull app dashboard
if ! compose run --rm k6 run --quiet e2e.js; then
    echo "End-to-end test failed. App logs:" >&2
    compose logs app | tail -n 100 >&2
    exit 1
fi
