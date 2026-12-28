#!/usr/bin/env bash
set -euo pipefail

# Usage:
#   ./scripts/deploy.sh <image_prefix> <image_tag> [services_space_or_comma_separated]
#
# Examples:
#   ./scripts/deploy.sh ghcr.io/hgthuan/library-management sha-abc123456789                  # deploy all 6 services
#   ./scripts/deploy.sh ghcr.io/hgthuan/library-management sha-abc123456789 catalog-service  # deploy ONLY catalog-service

IMAGE_PREFIX="${1:?Usage: ./scripts/deploy.sh <image_prefix> <image_tag> [services]}"
NEW_TAG="${2:?Usage: ./scripts/deploy.sh <image_prefix> <image_tag> [services]}"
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

get_last_good_for() {
  local svc="$1"
  local val=""
  if [ -f ".last_good_tags" ]; then
    val="$(grep -E "^${svc}=" .last_good_tags | tail -n1 | cut -d'=' -f2- || true)"
  fi
  if [ -z "${val}" ]; then
    val="$(get_env_value "$(image_tag_var_for "${svc}")")"
  fi
  if [ -z "${val}" ] && [ -f ".last_good_tag" ]; then
    val="$(cat .last_good_tag)"
  fi
  echo "${val}"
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

# Resolve target services
DEPLOY_ALL=false
TARGET_SERVICES=()
if [ -z "${SERVICES_INPUT}" ] || [ "${SERVICES_INPUT}" = "all" ]; then
  DEPLOY_ALL=true
  TARGET_SERVICES=("${ALL_SERVICES[@]}")
else
  normalized="${SERVICES_INPUT//,/ }"
  read -r -a TARGET_SERVICES <<< "${normalized}"
fi

# Validate service names and capture previous good tags BEFORE touching .env
declare -A PREV_TAGS=()
for svc in "${TARGET_SERVICES[@]}"; do
  _="$(image_tag_var_for "${svc}")"
  PREV_TAGS["${svc}"]="$(get_last_good_for "${svc}")"
done

echo "==> Deploying services: ${TARGET_SERVICES[*]}"
echo "==> IMAGE_PREFIX=${IMAGE_PREFIX} NEW_TAG=${NEW_TAG} (deploy_all=${DEPLOY_ALL})"
for svc in "${TARGET_SERVICES[@]}"; do
  echo "    ${svc}: ${PREV_TAGS[$svc]:-none} -> ${NEW_TAG}"
done

# Pull target service images FIRST (before updating .env or touching running containers)
export IMAGE_PREFIX
for svc in "${TARGET_SERVICES[@]}"; do
  var_name="$(image_tag_var_for "${svc}")"
  export "${var_name}=${NEW_TAG}"
done
OLD_DEFAULT_TAG="$(get_env_value "IMAGE_TAG")"
if [ -z "${OLD_DEFAULT_TAG}" ] && [ -f ".last_good_tag" ]; then
  OLD_DEFAULT_TAG="$(cat .last_good_tag)"
fi
export IMAGE_TAG="${OLD_DEFAULT_TAG:-${NEW_TAG}}"

docker compose pull "${TARGET_SERVICES[@]}"

if [ "${DEPLOY_ALL}" = true ]; then
  export IMAGE_TAG="${NEW_TAG}"
  docker compose up -d --remove-orphans
else
  # Update ONLY the targeted service(s) — untouched services keep their old tag and uptime
  docker compose up -d --no-deps "${TARGET_SERVICES[@]}"
fi

docker compose exec -T api-gateway nginx -s reload >/dev/null 2>&1 || docker compose restart api-gateway

if ./scripts/smoke-test.sh "http://127.0.0.1:${GATEWAY_PORT:-8080}"; then
  for svc in "${TARGET_SERVICES[@]}"; do
    set_env_value "$(image_tag_var_for "${svc}")" "${NEW_TAG}"
    set_last_good_for "${svc}" "${NEW_TAG}"
  done
  if [ "${DEPLOY_ALL}" = true ]; then
    set_env_value "IMAGE_TAG" "${NEW_TAG}"
  fi
  echo "${NEW_TAG}" > .last_good_tag
  echo "==> Deployment succeeded for: ${TARGET_SERVICES[*]} (tag=${NEW_TAG})"
  docker compose ps --format "table {{.Name}}\t{{.Image}}\t{{.Status}}" | grep -E "NAME|service|api-gateway"
else
  echo "==> Smoke test FAILED for tag=${NEW_TAG} on services: ${TARGET_SERVICES[*]}!"
  for svc in "${TARGET_SERVICES[@]}"; do
    prev="${PREV_TAGS[$svc]:-}"
    if [ -n "${prev}" ] && [ "${prev}" != "${NEW_TAG}" ]; then
      echo "==> Rolling back ${svc} to ${prev}"
      ./scripts/rollback.sh "${IMAGE_PREFIX}" "${prev}" "${svc}" || true
    else
      echo "==> No distinct previous good tag for ${svc}; skipping automatic rollback for it."
    fi
  done
  exit 1
fi
