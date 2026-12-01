#!/usr/bin/env bash
# One-time after the first Keycloak start in production (runbook docs/betrieb/keycloak.md):
# sets the frontend URL of the realm "master" to the admin address behind the SSM port forward.
# Without it the admin console logs in through https://<domain>/auth/realms/master, which Caddy
# answers with 404, and the console stops with "Timeout when waiting for 3rd party check iframe
# message". The realm "newsdigest" keeps its public issuer. Idempotent.
#   infra/server/keycloak-console-url.sh <instance-id>
# Logs in as temp-admin with the password from the container environment, so the value never
# leaves the container; once temp-admin is deleted, set the URL in the console instead
# (realm master -> Realm settings -> Frontend URL).
set -euo pipefail

instance="${1:?usage: infra/server/keycloak-console-url.sh <instance-id>}"

# Runs inside the Keycloak container; single quotes: the variables expand there, not here
# shellcheck disable=SC2016
inner='set -euo pipefail
k=/opt/keycloak/bin/kcadm.sh
c=/tmp/kcadm-console-url.config
trap "rm -f $c" EXIT
"$k" config credentials --config "$c" --server http://localhost:8080/auth --realm master \
  --user temp-admin --password "$KC_BOOTSTRAP_ADMIN_PASSWORD"
"$k" update realms/master --config "$c" -s attributes.frontendUrl=http://localhost:8180/auth
echo "Frontend URL of realm master: http://localhost:8180/auth"'

# Base64 avoids a second layer of quoting through SSM
encoded="$(printf '%s\n' "$inner" | base64 | tr -d '\n')"
"$(dirname "$0")/run-on-server.sh" "$instance" \
  "echo $encoded | base64 -d | docker exec -i ai-news-digest-prod-keycloak-1 bash 2>&1"
