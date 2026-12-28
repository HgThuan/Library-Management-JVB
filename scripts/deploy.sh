#!/usr/bin/env bash
set -euo pipefail

IMAGE_PREFIX="${1:?Usage: ./scripts/deploy.sh <image_prefix> <image_tag>}"
IMAGE_TAG="${2:?Usage: ./scripts/deploy.sh <image_prefix> <image_tag>}"

if [ -f ".env" ] && [ -z "${GATEWAY_PORT:-}" ]; then
  GATEWAY_PORT="$(grep -E '^GATEWAY_PORT=' .env | tail -n1 | cut -d'=' -f2- | tr -d '"'\''' || true)"
  export GATEWAY_PORT
fi

STATE_FILE=".last_good_tag"
PREV_TAG=""
if [ -f "${STATE_FILE}" ]; then
  PREV_TAG="$(cat "${STATE_FILE}")"
fi

echo "==> Deploying IMAGE_PREFIX=${IMAGE_PREFIX} IMAGE_TAG=${IMAGE_TAG} (previous=${PREV_TAG:-none})"

export IMAGE_PREFIX
export IMAGE_TAG

docker compose pull catalog-service member-service inventory-service circulation-service fine-service notification-service
docker compose up -d --remove-orphans
docker compose exec -T api-gateway nginx -s reload >/dev/null 2>&1 || docker compose restart api-gateway

if ./scripts/smoke-test.sh "http://127.0.0.1:${GATEWAY_PORT:-8080}"; then
  echo "${IMAGE_TAG}" > "${STATE_FILE}"
  echo "==> Deployment succeeded and saved ${IMAGE_TAG} to ${STATE_FILE}"
else
  echo "==> Smoke test FAILED for ${IMAGE_TAG}!"
  if [ -n "${PREV_TAG}" ] && [ "${PREV_TAG}" != "${IMAGE_TAG}" ]; then
    echo "==> Triggering automatic rollback to ${PREV_TAG}"
    ./scripts/rollback.sh "${IMAGE_PREFIX}" "${PREV_TAG}"
  else
    echo "==> No previous good tag available for automatic rollback."
  fi
  exit 1
fi
