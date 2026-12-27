#!/usr/bin/env bash
set -euo pipefail

IMAGE_PREFIX="${1:?Usage: ./scripts/rollback.sh <image_prefix> [target_tag]}"
TARGET_TAG="${2:-}"

if [ -f ".env" ]; then
  set -a
  # shellcheck disable=SC1091
  source .env
  set +a
fi

if [ -z "${TARGET_TAG}" ] && [ -f ".last_good_tag" ]; then
  TARGET_TAG="$(cat .last_good_tag)"
fi

if [ -z "${TARGET_TAG}" ]; then
  echo "ERROR: No target tag supplied and .last_good_tag not found." >&2
  exit 1
fi

echo "==> Rolling back services to IMAGE_PREFIX=${IMAGE_PREFIX} IMAGE_TAG=${TARGET_TAG}"
export IMAGE_PREFIX
export IMAGE_TAG="${TARGET_TAG}"

docker compose pull catalog-service member-service inventory-service circulation-service fine-service notification-service
docker compose up -d --no-deps catalog-service member-service inventory-service circulation-service fine-service notification-service

./scripts/smoke-test.sh "http://127.0.0.1:${GATEWAY_PORT:-8080}"
echo "==> Rollback to ${TARGET_TAG} completed and verified."
