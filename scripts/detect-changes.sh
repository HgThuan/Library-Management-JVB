#!/usr/bin/env bash
set -euo pipefail

# Outputs GitHub Actions compatible key=value lines describing which microservices need build/deploy.
# Usage:
#   ./scripts/detect-changes.sh <base_ref_or_sha> <head_sha> [manual_services_csv]
#
# manual_services_csv: optional override ("all" or comma-separated list like "catalog-service,fine-service").

BASE_REF="${1:-}"
HEAD_SHA="${2:-HEAD}"
MANUAL_SERVICES="${3:-}"

declare -A SERVICE_PORTS=(
  [catalog-service]=8081
  [member-service]=8082
  [inventory-service]=8083
  [circulation-service]=8084
  [fine-service]=8085
  [notification-service]=8086
)

ALL_SERVICES=(
  catalog-service
  member-service
  inventory-service
  circulation-service
  fine-service
  notification-service
)

emit_outputs() {
  local full_build="$1"
  shift
  local selected=("$@")

  if [ "${#selected[@]}" -eq 0 ]; then
    echo "has_services=false"
    echo "full_build=${full_build}"
    echo "services="
    echo "gradle_tasks="
    echo "matrix=[]"
    return 0
  fi

  local svc_list=""
  local gradle_tasks=""
  local matrix="["
  local first=true

  for svc in "${selected[@]}"; do
    local port="${SERVICE_PORTS[$svc]:-}"
    if [ -z "${port}" ]; then
      echo "ERROR: Unknown service '${svc}'" >&2
      exit 1
    fi
    if [ "${first}" = true ]; then
      first=false
    else
      matrix+=","
      svc_list+=" "
      gradle_tasks+=" "
    fi
    svc_list+="${svc}"
    gradle_tasks+=":${svc}:check"
    matrix+="{\"service\":\"${svc}\",\"port\":${port}}"
  done
  matrix+="]"

  if [ "${full_build}" = "true" ]; then
    gradle_tasks="check"
  fi

  echo "has_services=true"
  echo "full_build=${full_build}"
  echo "services=${svc_list}"
  echo "gradle_tasks=${gradle_tasks}"
  echo "matrix=${matrix}"
}

if [ -n "${MANUAL_SERVICES}" ]; then
  if [ "${MANUAL_SERVICES}" = "all" ]; then
    emit_outputs "true" "${ALL_SERVICES[@]}"
    exit 0
  fi
  IFS=',' read -r -a raw_manual <<< "${MANUAL_SERVICES}"
  trimmed=()
  for item in "${raw_manual[@]}"; do
    clean="$(echo "${item}" | xargs)"
    if [ -n "${clean}" ]; then
      trimmed+=("${clean}")
    fi
  done
  emit_outputs "false" "${trimmed[@]}"
  exit 0
fi

# Determine changed files between BASE_REF and HEAD_SHA.
CHANGED_FILES=""
if [ -n "${BASE_REF}" ] && [ "${BASE_REF}" != "0000000000000000000000000000000000000000" ] && git cat-file -e "${BASE_REF}^{commit}" 2>/dev/null; then
  CHANGED_FILES="$(git diff --name-only "${BASE_REF}" "${HEAD_SHA}" || true)"
elif git rev-parse --verify "${HEAD_SHA}^1" >/dev/null 2>&1; then
  CHANGED_FILES="$(git diff --name-only "${HEAD_SHA}^1" "${HEAD_SHA}" || true)"
else
  # Cannot determine baseline (e.g. initial commit); rebuild all services safely.
  emit_outputs "true" "${ALL_SERVICES[@]}"
  exit 0
fi

echo "Changed files:" >&2
echo "${CHANGED_FILES}" >&2

if [ -z "${CHANGED_FILES}" ]; then
  emit_outputs "false"
  exit 0
fi

FULL_BUILD=false
declare -A SELECTED_MAP=()

while IFS= read -r file; do
  [ -z "${file}" ] && continue
  case "${file}" in
    common-lib/*|build.gradle|settings.gradle|config/*|Dockerfile|gradle/*|gradlew|gradlew.bat|.github/workflows/ci.yml|.github/workflows/cd.yml)
      FULL_BUILD=true
      break
      ;;
    catalog-service/*)
      SELECTED_MAP[catalog-service]=1
      ;;
    member-service/*)
      SELECTED_MAP[member-service]=1
      ;;
    inventory-service/*)
      SELECTED_MAP[inventory-service]=1
      ;;
    circulation-service/*)
      SELECTED_MAP[circulation-service]=1
      ;;
    fine-service/*)
      SELECTED_MAP[fine-service]=1
      ;;
    notification-service/*)
      SELECTED_MAP[notification-service]=1
      ;;
  esac
done <<< "${CHANGED_FILES}"

if [ "${FULL_BUILD}" = true ]; then
  emit_outputs "true" "${ALL_SERVICES[@]}"
  exit 0
fi

SELECTED=()
for svc in "${ALL_SERVICES[@]}"; do
  if [ -n "${SELECTED_MAP[$svc]:-}" ]; then
    SELECTED+=("${svc}")
  fi
done

emit_outputs "false" "${SELECTED[@]}"
