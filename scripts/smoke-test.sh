#!/usr/bin/env bash
set -euo pipefail

BASE_URL="${1:-http://127.0.0.1:8080}"
MAX_WAIT_SECONDS="${MAX_WAIT_SECONDS:-90}"
CORRELATION_ID="smoke-$(date +%s)"

echo "==> Running smoke tests against ${BASE_URL} (correlationId=${CORRELATION_ID})"

wait_for_url() {
  local url="$1"
  local elapsed=0
  while [ "${elapsed}" -lt "${MAX_WAIT_SECONDS}" ]; do
    if curl -fsS -H "X-Correlation-ID: ${CORRELATION_ID}" "${url}" > /dev/null; then
      echo "    OK: ${url}"
      return 0
    fi
    sleep 3
    elapsed=$((elapsed + 3))
  done
  echo "    FAIL: timed out waiting for ${url}" >&2
  return 1
}

wait_for_url "${BASE_URL}/health"
wait_for_url "${BASE_URL}/api/v1/books?page=0&size=1"
wait_for_url "${BASE_URL}/api/v1/members?page=0&size=1"

echo "==> Verifying correlation header propagation"
RESP_CORR=$(curl -fsSI -H "X-Correlation-ID: ${CORRELATION_ID}" "${BASE_URL}/api/v1/books" | tr -d '\r' | awk -F': ' 'tolower($1)=="x-correlation-id"{print $2}')
if [ "${RESP_CORR}" != "${CORRELATION_ID}" ]; then
  echo "    FAIL: expected X-Correlation-ID=${CORRELATION_ID}, got '${RESP_CORR}'" >&2
  exit 1
fi

echo "==> Smoke test PASSED."
