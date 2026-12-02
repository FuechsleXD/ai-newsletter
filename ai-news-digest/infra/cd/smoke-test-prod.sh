#!/usr/bin/env bash
# Smoke test of production over HTTPS (cd.yml, after every deployment and rollback):
# the public health check reports UP, the start page answers and its script is delivered as
# JavaScript (not index.html: blank UI); then the API rejects requests
# without a token, the realm reports the public issuer (roadmap 20b) and the engine UI answers
# (roadmap 25).
#   infra/cd/smoke-test-prod.sh <domain> [<attempts>]
# SKIP_ENGINE_UI=1 leaves out the engine UI (rollback to a release from before roadmap 25).
# The internal check against Actuator is part of deploy.sh: "docker compose up --wait" only
# succeeds once the health check of the app container (Actuator) is healthy.
set -euo pipefail

domain="${1:?usage: infra/cd/smoke-test-prod.sh <domain> [<attempts>]}"
attempts="${2:-12}"
base="https://$domain"

for ((attempt = 1; attempt <= attempts; attempt++)); do
  health="$(curl -fsS --max-time 10 "$base/health" 2>/dev/null || true)"
  page="$(curl -fsS --max-time 10 "$base/" 2>/dev/null || true)"
  if [[ "$health" == *'"status":"UP"'* && -n "$page" ]]; then
    # The entry script of the React UI; a release without the UI has none
    script="$(grep -oE 'src="/assets/[^"]+[.]js"' <<<"$page" | head -n 1 | cut -d'"' -f2 || true)"
    ui_script="javascript"
    if [[ -n "$script" ]]; then
      ui_script="$(curl -fsS -o /dev/null -w '%{content_type}' --max-time 10 "$base$script" \
        2>/dev/null || true)"
    fi
    api="$(curl -s -o /dev/null -w '%{http_code}' --max-time 10 "$base/api/v1/topics" || true)"
    realm="$(curl -fsS --max-time 10 \
      "$base/auth/realms/newsdigest/.well-known/openid-configuration" 2>/dev/null || true)"
    # Engine UI (roadmap 25): the page of the web client is delivered
    engine_ui='content="CIB seven"'
    if [[ -z "${SKIP_ENGINE_UI:-}" ]]; then
      engine_ui="$(curl -fsS --max-time 10 "$base/bpm/" 2>/dev/null || true)"
    fi
    if [[ "$api" == "401" && "$realm" == *"\"issuer\":\"$base/auth/realms/newsdigest\""* \
      && "$engine_ui" == *'content="CIB seven"'* && "$ui_script" == *javascript* ]]; then
      echo "Smoke test passed: $base/health is UP, $base/ answers with its script, API needs a" \
        "token, realm and engine UI are up"
      exit 0
    fi
    health="health UP, but API answers $api without a token, the realm issuer is wrong, the"
    health+=" engine UI is missing or the UI script $script comes as ${ui_script:-nothing}"
  fi
  echo "Attempt $attempt/$attempts: not ready yet (${health:-no answer})"
  if ((attempt < attempts)); then
    sleep 10
  fi
done

echo "Smoke test failed: ${health:-$base/health did not answer}" >&2
exit 1
