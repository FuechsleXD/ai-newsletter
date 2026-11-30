#!/bin/sh
# Database and user of Keycloak (docs/06-security.md, roadmap step 20b). Idempotent:
# - on an empty data volume via /docker-entrypoint-initdb.d (prod Compose locally, CI smoke test)
# - on every deployment by deploy.sh, because the production volume already exists; this also
#   sets a rotated password
# Without KEYCLOAK_DB_PASSWORD (local docker-compose.yml: Keycloak uses its own file database)
# nothing happens.
set -eu
# No "exit": the entrypoint of the image sources scripts without the executable bit
if [ -z "${KEYCLOAK_DB_PASSWORD:-}" ]; then
  echo "KEYCLOAK_DB_PASSWORD not set, no Keycloak database"
else
psql -v ON_ERROR_STOP=1 \
  --username "$POSTGRES_USER" \
  --dbname "$POSTGRES_DB" \
  --set=password="$KEYCLOAK_DB_PASSWORD" <<'EOSQL'
SELECT 'CREATE ROLE keycloak LOGIN'
WHERE NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'keycloak') \gexec
ALTER ROLE keycloak WITH LOGIN PASSWORD :'password';
SELECT 'CREATE DATABASE keycloak OWNER keycloak'
WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = 'keycloak') \gexec
REVOKE ALL ON DATABASE keycloak FROM PUBLIC;
GRANT CONNECT, CREATE, TEMPORARY ON DATABASE keycloak TO keycloak;
EOSQL
fi
