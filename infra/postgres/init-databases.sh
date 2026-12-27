#!/bin/bash
set -euo pipefail

create_service_db() {
  local db_name="$1"
  local db_user="$2"
  local db_pass="$3"

  psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "postgres" <<-EOSQL
    DO \$\$
    BEGIN
      IF NOT EXISTS (SELECT FROM pg_catalog.pg_roles WHERE rolname = '${db_user}') THEN
        CREATE ROLE ${db_user} LOGIN PASSWORD '${db_pass}';
      END IF;
    END
    \$\$;
    SELECT 'CREATE DATABASE ${db_name} OWNER ${db_user}'
    WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = '${db_name}')\gexec
    REVOKE ALL ON DATABASE ${db_name} FROM PUBLIC;
    GRANT ALL PRIVILEGES ON DATABASE ${db_name} TO ${db_user};
EOSQL
}

create_service_db "catalog_db" "${CATALOG_DB_USER}" "${CATALOG_DB_PASSWORD}"
create_service_db "member_db" "${MEMBER_DB_USER}" "${MEMBER_DB_PASSWORD}"
create_service_db "inventory_db" "${INVENTORY_DB_USER}" "${INVENTORY_DB_PASSWORD}"
create_service_db "circulation_db" "${CIRCULATION_DB_USER}" "${CIRCULATION_DB_PASSWORD}"
create_service_db "fine_db" "${FINE_DB_USER}" "${FINE_DB_PASSWORD}"
create_service_db "notification_db" "${NOTIFICATION_DB_USER}" "${NOTIFICATION_DB_PASSWORD}"
