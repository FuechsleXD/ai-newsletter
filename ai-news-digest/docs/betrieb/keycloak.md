# Keycloak in Produktion

Keycloak (26.8.1) läuft als Container neben der App (`docker-compose.prod.yml`), mit eigener Datenbank `keycloak` in derselben PostgreSQL-Instanz. Caddy veröffentlicht nur die Pfade des Realms `newsdigest` (`/auth/realms/newsdigest/...`, `/auth/resources/...`): Login, Tokens, Schlüssel und die Kontoseite. Admin-Konsole und Master-Realm sind von außen nicht erreichbar (404); die Konsole öffne ich per SSM-Portweiterleitung. Hintergrund: `docs/06-security.md`, ADR-009.

## Einmalig: vor dem ersten Deployment mit Keycloak (Schritt 20b)
Reihenfolge wichtig: ohne die beiden Secrets bricht `deploy.sh` ab und das CD rollt zurück.

1. PR mergen, `terraform plan`/`apply` wie in `aws-bootstrap.md` §4. Neu sind die leeren Secrets `newsdigest/prod/keycloak/db` und `newsdigest/prod/keycloak/admin`.
2. Werte eintragen, nur Buchstaben und Ziffern:

```powershell
aws secretsmanager put-secret-value --secret-id newsdigest/prod/keycloak/db --secret-string (aws secretsmanager get-random-password --password-length 40 --exclude-punctuation --query RandomPassword --output text)
```

```powershell
aws secretsmanager put-secret-value --secret-id newsdigest/prod/keycloak/admin --secret-string (aws secretsmanager get-random-password --password-length 32 --exclude-punctuation --query RandomPassword --output text)
```

3. CD starten (Actions → CD → Run workflow) bzw. das CD des Merges freigeben. `deploy.sh` legt Datenbank und Benutzer `keycloak` an (`02-create-keycloak-db.sh`, idempotent), Keycloak importiert beim ersten Start den Realm aus `infra/keycloak/realm-newsdigest.json`. Der erste Start dauert ein bis zwei Minuten.
4. Prüfen: https://fuechslexd.com/auth/realms/newsdigest/.well-known/openid-configuration zeigt `"issuer":"https://fuechslexd.com/auth/realms/newsdigest"`; https://fuechslexd.com/api/v1/topics antwortet ohne Token mit 401. Der Smoke-Test des CD prüft beides.
5. Adresse der Admin-Konsole setzen (einmalig, Instanz muss laufen): `infra/server/keycloak-console-url.sh <instanz-id>` (Git Bash, aus `ai-news-digest/`, mit `AWS_PROFILE`). Setzt die Frontend-URL des Realms `master` auf `http://localhost:8180/auth`. Ohne sie meldet die Konsole "Timeout when waiting for 3rd party check iframe message": Sie meldet sich über den Realm `master` an, und dessen öffentliche Adresse `https://<domain>/auth/realms/master` beantwortet Caddy absichtlich mit 404. Der Realm `newsdigest` behält seinen öffentlichen Issuer. Die Einstellung liegt in der Keycloak-Datenbank und übersteht Deployments.

## Admin-Konsole öffnen
Voraussetzung: AWS CLI mit Profil und das [Session Manager Plugin](https://docs.aws.amazon.com/systems-manager/latest/userguide/session-manager-working-with-install-plugin.html) lokal installiert. Läuft die Instanz nicht (Zeitfenster), vorher `infra/cd/instance-power.sh start "$INSTANCE"` und danach wieder `stop` (`zeitfenster.md`).

```powershell
aws ssm start-session --target <instanz-id> --document-name AWS-StartPortForwardingSession --parameters "portNumber=8180,localPortNumber=8180"
```

Solange die Sitzung offen ist: http://localhost:8180/auth/admin, Anmeldung im Realm `master`. Beim ersten Mal mit `temp-admin` und dem Wert des Secrets `newsdigest/prod/keycloak/admin` (Secrets Manager → Secret → Retrieve secret value).

## Ersten Admin und Leser anlegen
In der Konsole oben links den Realm **newsdigest** wählen, dann **Users → Add user**:

1. Benutzername, **Mailadresse, Vor- und Nachname** (alle Pflicht, sonst verlangt Keycloak beim Login erst das Vervollständigen des Profils), "Email verified" an
2. Optional **Required user actions:** "Configure OTP" für Zwei-Faktor (freiwillig, auch für ADMIN, `06-security.md`), unten **Save**
3. **Credentials → Set password:** das endgültige Passwort mit "Temporary" aus; oder ein Startpasswort mit "Temporary" an, dann verlangt Keycloak beim ersten Login ein neues
4. **Role mapping → Assign role → Filter by realm roles:** `ADMIN` (bzw. `VIEWER` für Leser)
5. Testen: https://fuechslexd.com/auth/realms/newsdigest/account → anmelden (Passwort mindestens 12 Zeichen); mit "Configure OTP" danach die Authenticator-App einrichten

Danach den temporären Konsolen-Admin ersetzen: im Realm **master** einen eigenen Benutzer mit Mailadresse, Vor- und Nachname anlegen, Rolle `admin` zuweisen, mit ihm anmelden und `temp-admin` löschen. Zwei-Faktor für den Konsolen-Admin ist freiwillig: Die Konsole ist nur über die SSM-Portweiterleitung erreichbar, die schon AWS-Zugangsdaten verlangt (Entscheidung vom 01.12.2026). Das Secret `keycloak/admin` wird danach nicht mehr gebraucht; Keycloak legt den temporären Admin nur auf einer leeren Datenbank an.

## Einmalig: Engine-UI (Schritt 25)
Die Engine-UI unter https://fuechslexd.com/bpm (CIB-seven-Webclient, nur `ADMIN`) meldet sich als eigener vertraulicher Client `newsdigest-bpm` an. Der Realm existiert in Produktion schon, also kommt der Client nicht aus der Realm-Datei; er wird einmal angelegt. Reihenfolge wichtig: ohne das Secret bricht `deploy.sh` ab und das CD rollt zurück.

1. PR mergen, `terraform plan`/`apply` wie in `aws-bootstrap.md` §4. Neu ist das leere Secret `newsdigest/prod/keycloak/bpm`
2. Client-Definition erzeugen (Git Bash, aus `ai-news-digest/`): `infra/keycloak/bpm-client.sh fuechslexd.com > newsdigest-bpm.json` (Rücksprung-Adressen der Domain, Audience-Mapper `newsdigest-api`, kein Secret; die Datei nicht einchecken)
3. Admin-Konsole öffnen (unten), Realm **newsdigest** → **Clients → Import client** → `newsdigest-bpm.json` wählen → **Save**. Keycloak erzeugt dabei das Client-Secret
4. **Clients → newsdigest-bpm → Credentials**: "Client Secret" kopieren und in der AWS-Konsole als Wert von `newsdigest/prod/keycloak/bpm` eintragen (Secrets Manager → Secret → Retrieve secret value → Edit), dann `newsdigest-bpm.json` löschen
5. CD des Merges freigeben bzw. starten. Prüfen: in der React-UI als ADMIN auf "Prozesse" klicken; der Webclient öffnet ohne zweite Anmeldung, im Cockpit steht der Prozess `digestRun`

Neues Secret später (Rotation): in der Konsole unter Credentials "Regenerate", Wert ins Secret, neu deployen.

## Realm ändern
Keycloak importiert `realm-newsdigest.json` nur, wenn der Realm noch nicht existiert. Spätere Änderungen an der Datei kommen nicht von selbst in Produktion:

- Clients und Rollen: Konsole → Realm **newsdigest** → Realm settings → Action (oben rechts) → **Partial import**, die Datei wählen, "Overwrite" bei vorhandenen Einträgen
- Einstellungen des Realms selbst (Token-Laufzeiten, Passwort-Richtlinie, Brute-Force-Schutz): in der Konsole unter Realm settings von Hand so setzen wie in der Datei
- Die Datei bleibt die Quelle; jede Änderung zuerst dort, dann lokal prüfen (`docker compose up -d --force-recreate keycloak`), dann in Produktion übernehmen

## Backup und Wiederherstellung
`backup.sh` sichert die Datenbank `keycloak` zusammen mit `newsdigest` als `postgres/keycloak-<zeitpunkt>.dump` im Backup-Bucket. Scheitert schon die Prüfung, ob die Datenbank existiert (z. B. weil PostgreSQL gerade herunterfährt), bricht das Backup ab und meldet keinen Erfolg; der Alarm `newsdigest-prod-backup-missing` greift dann wie bei jedem gescheiterten Backup. Wiederherstellen wie in `wiederherstellung.md`, Variante A, mit Container `keycloak` statt `app` und Datenbank `keycloak` (Eigentümer `keycloak`):

```bash
infra/server/run-on-server.sh "$INSTANCE" \
  "$PSQL psql -U postgres -c 'DROP DATABASE keycloak WITH (FORCE)'" \
  "$PSQL psql -U postgres -c 'CREATE DATABASE keycloak OWNER keycloak'"
```

Danach den Dump mit `pg_restore -U postgres -d keycloak --exit-on-error` einspielen und `keycloak` wieder starten.

## Fehlerbilder
| Fehler | Ursache und Abhilfe |
|---|---|
| CD bricht beim Lesen der Secrets ab | `keycloak/db` oder `keycloak/admin` ohne Wert (Schritt 2 oben) |
| Keycloak wird nicht `healthy` | Log in CloudWatch (`/newsdigest/prod`, Stream `...keycloak...`); häufig falsches DB-Passwort: das Secret wurde geändert, ohne neu zu deployen (`deploy.sh` setzt das Passwort bei jedem Lauf) |
| Login: "Invalid parameter: redirect_uri" | Die UI-Adresse passt nicht zu den Redirect-URIs des Clients `newsdigest-ui` |
| API antwortet trotz gültigem Token mit 401 | Issuer im Token passt nicht zu `NEWSDIGEST_AUTH_ISSUER` (`https://<domain>/auth/realms/newsdigest`); Grund steht im Header `WWW-Authenticate` |
| Konsole: "Timeout when waiting for 3rd party check iframe message" | Frontend-URL des Realms `master` fehlt (Schritt 5 oben); Prüfen: `http://localhost:8180/auth/realms/master/.well-known/openid-configuration` muss `http://localhost:8180/auth/realms/master` als Issuer zeigen |
| Keycloak-Dump scheinbar nicht im Backup-Bucket | `aws s3 ls` sortiert nach Namen, `keycloak-...` steht vor `newsdigest-...`; gezielt suchen mit `aws s3 ls s3://<backup-bucket>/postgres/keycloak-`. Log des Backups auf der Instanz: `journalctl -u newsdigest-backup.service -u newsdigest-backup-on-stop.service` |
| Engine-UI: CD bricht beim Lesen der Secrets ab | `keycloak/bpm` ohne Wert (Abschnitt "Engine-UI" oben) |
| Engine-UI: Keycloak meldet "Invalid client or Invalid client credentials" | Secret in `keycloak/bpm` passt nicht zum Client `newsdigest-bpm` (Credentials in der Konsole), danach neu deployen |
| Engine-UI: "Derzeit haben Sie keine Berechtigung" | Konto ohne Realm-Rolle `ADMIN`; Leser (`VIEWER`) sehen in der Engine-UI nichts |
| Benutzer nach Fehlversuchen gesperrt | Brute-Force-Schutz, Sperre endet nach höchstens 15 min; in der Konsole unter Users → Benutzer → "Unlock" sofort |
