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

## Admin-Konsole öffnen
Voraussetzung: AWS CLI mit Profil und das [Session Manager Plugin](https://docs.aws.amazon.com/systems-manager/latest/userguide/session-manager-working-with-install-plugin.html) lokal installiert. Läuft die Instanz nicht (Zeitfenster), vorher `infra/cd/instance-power.sh start "$INSTANCE"` und danach wieder `stop` (`zeitfenster.md`).

```powershell
aws ssm start-session --target <instanz-id> --document-name AWS-StartPortForwardingSession --parameters "portNumber=8180,localPortNumber=8180"
```

Solange die Sitzung offen ist: http://localhost:8180/auth/admin, Anmeldung im Realm `master`. Beim ersten Mal mit `temp-admin` und dem Wert des Secrets `newsdigest/prod/keycloak/admin` (Secrets Manager → Secret → Retrieve secret value).

## Ersten Admin und Leser anlegen
In der Konsole oben links den Realm **newsdigest** wählen, dann **Users → Add user**:

1. Benutzername, **Mailadresse, Vor- und Nachname** (alle Pflicht, sonst verlangt Keycloak beim Login erst das Vervollständigen des Profils), "Email verified" an
2. **Required user actions:** "Configure OTP" (Zwei-Faktor für ADMIN ist Pflicht, `06-security.md`) und "Update Password"
3. Speichern; **Credentials → Set password** mit einem Startpasswort, "Temporary" an
4. **Role mapping → Assign role → Filter by realm roles:** `ADMIN` (bzw. `VIEWER` für Leser; dort ist OTP freiwillig)
5. Testen: https://fuechslexd.com/auth/realms/newsdigest/account → anmelden, neues Passwort (mindestens 12 Zeichen), Authenticator-App einrichten

Danach den temporären Konsolen-Admin ersetzen: im Realm **master** einen eigenen Benutzer mit Mailadresse, Vor- und Nachname anlegen, Rolle `admin` zuweisen, "Configure OTP" als Pflichtaktion, mit ihm anmelden und `temp-admin` löschen. Das Secret `keycloak/admin` wird danach nicht mehr gebraucht; Keycloak legt den temporären Admin nur auf einer leeren Datenbank an.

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
| Im Backup-Bucket fehlt `keycloak-<zeitpunkt>.dump` neben `newsdigest-...` | Bis zum Fix nach Schritt 20b übersprang `backup.sh` den Dump, wenn die Prüfung auf die Datenbank scheiterte; seitdem bricht das Backup in dem Fall ab. Log des Backups auf der Instanz: `journalctl -u newsdigest-backup.service -u newsdigest-backup-on-stop.service` |
| Benutzer nach Fehlversuchen gesperrt | Brute-Force-Schutz, Sperre endet nach höchstens 15 min; in der Konsole unter Users → Benutzer → "Unlock" sofort |
