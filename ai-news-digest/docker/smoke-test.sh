#!/usr/bin/env bash
# Smoke test of docker-compose.prod.yml (CI job "image" and docs/betrieb/prod-compose-lokal.md).
# Starts the production services with throw-away values and DOMAIN=localhost (Caddy's internal CA,
# no Let's Encrypt, no AI, mail or AWS calls: the app starts with profile prod, but builds its AWS
# clients without contacting AWS) and checks what is reachable from the outside.
# Usage: docker/smoke-test.sh <app-image>   (run from ai-news-digest/)
set -euo pipefail

image="${1:?usage: docker/smoke-test.sh <app-image>}"
project="newsdigest-smoke"
env_file="$(mktemp)"
trap 'docker compose -p "$project" -f docker-compose.prod.yml --env-file "$env_file" down -v >/dev/null 2>&1 || true; rm -f "$env_file"' EXIT

cat >"$env_file" <<EOF
DOMAIN=localhost
APP_IMAGE=$image
POSTGRES_PASSWORD=smoke-only
DB_MIGRATION_PASSWORD=smoke-only
DB_APP_PASSWORD=smoke-only
NEWSDIGEST_STORAGE_S3BUCKET=smoke-test-bucket
SPRING_MAIL_HOST=mail.invalid
SPRING_MAIL_USERNAME=smoke
SPRING_MAIL_PASSWORD=smoke-only
NEWSDIGEST_MAIL_FROM=digest@example.test
NEWSDIGEST_MAIL_OPERATOR=operator@example.test
KEYCLOAK_DB_PASSWORD=smokeonly
KEYCLOAK_ADMIN_PASSWORD=smokeonly
NEWSDIGEST_BPM_CLIENT_SECRET=smokeonly
EOF

compose() { docker compose -p "$project" -f docker-compose.prod.yml --env-file "$env_file" "$@"; }

compose config --quiet
# Keycloak builds its configuration on the first start, that takes a while
if ! compose up -d --wait --wait-timeout 420; then
  compose ps
  compose logs --tail 80 app keycloak
  exit 1
fi

failures=0
# expect <description> <expected status> <path> [body must contain]
expect() {
  local description="$1" expected="$2" path="$3" needle="${4:-}" body status
  body="$(mktemp)"
  status="$(curl -sk -o "$body" -w '%{http_code}' "https://localhost$path")"
  if [[ "$status" != "$expected" ]] || { [[ -n "$needle" ]] && ! grep -q "$needle" "$body"; }; then
    echo "FAIL  $description: $path -> $status (expected $expected${needle:+, body with \"$needle\"})"
    failures=$((failures + 1))
  else
    echo "OK    $description: $path -> $status"
  fi
  rm -f "$body"
}

expect "Health check" 200 /health '"status":"UP"'
expect "React UI" 200 / '<div id="root">'
expect "UI route served by the UI" 200 /topics/1 '<div id="root">'
# The entry script of index.html exists (otherwise Caddy answers with index.html: blank UI)
ui_script="$(curl -sk https://localhost/ | grep -oE 'src="/assets/[^"]+[.]js"' | head -n 1 \
  | cut -d'"' -f2 || true)"
ui_script_type="$(curl -sk -o /dev/null -w '%{content_type}' "https://localhost${ui_script:-/missing}")"
if [[ -n "$ui_script" && "$ui_script_type" == *javascript* ]]; then
  echo "OK    UI script delivered: $ui_script -> $ui_script_type"
else
  echo "FAIL  UI script delivered: ${ui_script:-no script in index.html} -> $ui_script_type"
  failures=$((failures + 1))
fi
# Not published: unknown paths get the UI's index.html, never the app
expect "Actuator not public" 200 /actuator/env '<div id="root">'
expect "Dev endpoint not public" 200 /dev/topics/1/runs '<div id="root">'
# API only with a token (roadmap 20)
expect "API needs a token" 401 /api/v1/topics '"title":"Nicht angemeldet"'
expect "Engine REST API not public" 200 /engine-rest/process-definition '<div id="root">'
# Engine UI (roadmap 25): the web client is delivered, it signs in at Keycloak itself
expect "Engine UI" 200 /bpm/ 'content="CIB seven"'
expect "Classic webapps closed" 401 /bpm/app/cockpit/
# Realm with the public issuer; admin console and master realm stay internal
expect "Realm" 200 /auth/realms/newsdigest/.well-known/openid-configuration \
  '"issuer":"https://localhost/auth/realms/newsdigest"'
expect "Admin console not public" 404 /auth/admin/
expect "Master realm not public" 404 /auth/realms/master/.well-known/openid-configuration

http_status="$(curl -s -o /dev/null -w '%{http_code}' http://localhost/)"
if [[ "$http_status" == "308" || "$http_status" == "301" ]]; then
  echo "OK    HTTP redirects to HTTPS: / -> $http_status"
else
  echo "FAIL  HTTP redirects to HTTPS: / -> $http_status"
  failures=$((failures + 1))
fi

if ((failures > 0)); then
  compose logs --tail 80 app caddy keycloak
  exit 1
fi
echo "Smoke test passed"
