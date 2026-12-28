#!/usr/bin/env bash
set -euo pipefail

# Usage:
#   ./scripts/rollback.sh <image_prefix> [target_tag] [services_space_or_comma_separated]
#
# Examples:
#   ./scripts/rollback.sh ghcr.io/hgthuan/library-management                                      # rollback all to .last_good_tags/.last_good_tag
#   ./scripts/rollback.sh ghcr.io/hgthuan/library-management sha-d07806be9650                     # rollback all 6 services
#   ./scripts/rollback.sh ghcr.io/hgthuan/library-management sha-d07806be9650 catalog-service     # rollback ONLY catalog-service

IMAGE_PREFIX="${1:?Usage: ./scripts/rollback.sh <image_prefix> [target_tag] [services]}"
TARGET_TAG="${2:-}"
SERVICES_INPUT="${3:-}"

ALL_SERVICES=(
  catalog-service
  member-service
  inventory-service
  circulation-service
  fine-service
  notification-service
)

image_tag_var_for() {
  local svc="$1"
  case "${svc}" in
    catalog-service) echo "CATALOG_IMAGE_TAG" ;;
    member-service) echo "MEMBER_IMAGE_TAG" ;;
    inventory-service) echo "INVENTORY_IMAGE_TAG" ;;
    circulation-service) echo "CIRCULATION_IMAGE_TAG" ;;
    fine-service) echo "FINE_IMAGE_TAG" ;;
    notification-service) echo "NOTIFICATION_IMAGE_TAG" ;;
    *)
      echo "ERROR: Unknown service '${svc}'" >&2
      exit 1
      ;;
  esac
}

get_env_value() {
  local key="$1"
  if [ -f ".env" ]; then
    grep -E "^${key}=" .env | tail -n1 | cut -d'=' -f2- | tr -d '"'\''' || true
  fi
}

set_env_value() {
  local key="$1"
  local value="$2"
  touch .env
  if grep -qE "^${key}=" .env; then
    sed -i.bak "s|^${key}=.*|${key}=${value}|" .env && rm -f .env.bak
  else
    echo "${key}=${value}" >> .env
  fi
}

set_last_good_for() {
  local svc="$1"
  local tag="$2"
  touch .last_good_tags
  if grep -qE "^${svc}=" .last_good_tags; then
    sed -i.bak "s|^${svc}=.*|${svc}=${tag}|" .last_good_tags && rm -f .last_good_tags.bak
  else
    echo "${svc}=${tag}" >> .last_good_tags
  fi
}

if [ -f ".env" ] && [ -z "${GATEWAY_PORT:-}" ]; then
  GATEWAY_PORT="$(get_env_value "GATEWAY_PORT")"
  export GATEWAY_PORT
fi

ROLLBACK_ALL=false
TARGET_SERVICES=()
if [ -z "${SERVICES_INPUT}" ] || [ "${SERVICES_INPUT}" = "all" ]; then
  ROLLBACK_ALL=true
  TARGET_SERVICES=("${ALL_SERVICES[@]}")
else
  normalized="${SERVICES_INPUT//,/ }"
  read -r -a TARGET_SERVICES <<< "${normalized}"
fi

export IMAGE_PREFIX
declare -A RESOLVED_TAGS=()

for svc in "${TARGET_SERVICES[@]}"; do
  var_name="$(image_tag_var_for "${svc}")"
  resolved="${TARGET_TAG}"
  if [ -z "${resolved}" ] && [ -f ".last_good_tags" ]; then
    resolved="$(grep -E "^${svc}=" .last_good_tags | tail -n1 | cut -d'=' -f2- || true)"
  fi
  if [ -z "${resolved}" ] && [ -f ".last_good_tag" ]; then
    resolved="$(cat .last_good_tag)"
  fi
  if [ -z "${resolved}" ]; then
    echo "ERROR: No target tag supplied for ${svc} and no saved good tag found." >&2
    exit 1
  fi
  RESOLVED_TAGS["${svc}"]="${resolved}"
  export "${var_name}=${resolved}"
  echo "==> Rolling back ${svc} -> ${resolved}"
done

docker compose pull "${TARGET_SERVICES[@]}"
docker compose up -d --no-deps "${TARGET_SERVICES[@]}"
docker compose exec -T api-gateway nginx -s reload >/dev/null 2>&1 || docker compose restart api-gateway

./scripts/smoke-test.sh "http://127.0.0.1:${GATEWAY_PORT:-8080}"

for svc in "${TARGET_SERVICES[@]}"; do
  set_env_value "$(image_tag_var_for "${svc}")" "${RESOLVED_TAGS[$svc]}"
  set_last_good_for "${svc}" "${RESOLVED_TAGS[$svc]}"
done
if [ "${ROLLBACK_ALL}" = true ] && [ -n "${TARGET_TAG}" ]; then
  set_env_value "IMAGE_TAG" "${TARGET_TAG}"
  echo "${TARGET_TAG}" > .last_good_tag
fi

echo "==> Rollback completed and verified for: ${TARGET_SERVICES[*]}"
docker compose ps --format "table {{.Name}}\t{{.Image}}\t{{.Status}}" | grep -E "NAME|service|api-gateway"
