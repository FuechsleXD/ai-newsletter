#!/usr/bin/env bash
# Prints the Keycloak client "newsdigest-bpm" of the engine UI (roadmap 25) for an existing realm:
# Keycloak imports realm-newsdigest.json only into an empty database, so in production the client
# is added once in the admin console (Clients -> Import client, runbook docs/betrieb/keycloak.md).
#   infra/keycloak/bpm-client.sh <domain> > newsdigest-bpm.json
# Without "secret": Keycloak generates it on import; it then goes into the Secrets Manager
# (newsdigest/prod/keycloak/bpm), from where deploy.sh hands it to the app.
set -euo pipefail

domain="${1:?usage: infra/keycloak/bpm-client.sh <domain>}"
realm_file="$(dirname "$0")/realm-newsdigest.json"
# "python" first: on Windows "python3" may only be the Microsoft Store stub; Linux has python3
python="$(command -v python || command -v python3)"

"$python" - "$realm_file" "https://$domain" <<'PY'
import json
import sys

realm_file, ui_url = sys.argv[1], sys.argv[2]
with open(realm_file, encoding="utf-8") as f:
    realm = json.load(f)
client = next(c for c in realm["clients"] if c["clientId"] == "newsdigest-bpm")
client.pop("secret", None)
text = json.dumps(client, indent=2, ensure_ascii=False).replace("${NEWSDIGEST_UI_URL}", ui_url)
print(text)
PY
