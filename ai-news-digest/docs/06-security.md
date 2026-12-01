# 06 – Security

## Grundsätze
- Default deny: alle `/api/**`- und Engine-Endpunkte nur mit Authentifizierung
- Actuator (Health, Metriken) nur intern erreichbar: eigener Management-Port 8081, nur `health` und `info`; Caddy veröffentlicht davon nur `/health` (seit Schritt 20a)
- Secrets ausschließlich im AWS Secrets Manager (siehe Abschnitt "Secrets")

## Secrets (AWS Secrets Manager als Key Vault)
| Secret | Inhalt |
|---|---|
| `newsdigest/prod/ai/<provider-code>` | API-Key je KI-Anbieter, z. B. `newsdigest/prod/ai/anthropic` |
| `newsdigest/prod/db/app` | DB-Benutzer der App (nur Datenzugriff) |
| `newsdigest/prod/db/migration` | DB-Benutzer für Flyway (Eigentümer der Schemas) |
| `newsdigest/prod/mail/smtp` | SES-SMTP-Zugangsdaten |
| `newsdigest/prod/keycloak/db` | DB-Benutzer `keycloak` |
| `newsdigest/prod/keycloak/admin` | Temporärer Admin der Keycloak-Konsole (nur für die Einrichtung) |
| `newsdigest/prod/keycloak/bpm` | Client-Secret von `newsdigest-bpm` (Engine-UI, seit Schritt 25) |

Regeln:
- Model- bzw. API-Keys liegen NIE in Code, Repo, `application.yml`, Umgebungsvariablen des Images, Datenbank, Logs oder API-Antworten
- In der Datenbank steht je Anbieter nur der Name des Secrets (`ai_provider.secret_name`), nie der Wert
- Laufzeit-Secrets (KI-Keys): Die App liest sie über die IAM-Rolle der Instanz mit dem AWS SDK (`AwsSecretsManagerSecretProvider`, Profil `prod`) und hält sie mit kurzer Lebensdauer im Speicher (Default siehe `12-defaults.md`), damit ein rotierter Key ohne Neustart wirkt
- Start-Secrets (DB-Passwörter, SES-SMTP): Das Deploy-Skript auf dem Server liest sie aus dem Secrets Manager und übergibt sie als Umgebungsvariablen an `docker-compose.prod.yml`; sie liegen nie im Repo oder im Image, Rotation per Neustart (ADR-015)
- Die IAM-Rolle darf nur `secretsmanager:GetSecretValue` auf `newsdigest/prod/*`
- Fehlt ein Secret für einen aktiven Anbieter, schlagen dessen Aufrufe mit klarer Meldung fehl; die App startet trotzdem
- Lokal (`dev`): Keys aus einer nicht eingecheckten Datei `.env` (in `.gitignore`); eine `.env.example` ohne Werte liegt im Repo. Ohne Profil `prod` liest `EnvironmentSecretProvider` ein Secret aus der Umgebungsvariablen, deren Name aus dem Secret-Namen entsteht (Großbuchstaben, alles außer Buchstaben und Ziffern wird `_`): `newsdigest/prod/ai/anthropic` → `NEWSDIGEST_PROD_AI_ANTHROPIC`
- In Tests werden keine echten Keys verwendet
- Rotation: KI-Keys bei Verdacht sofort, sonst regelmäßig manuell; DB-Passwörter bei jedem Wechsel der Betreuung

## Datenbank-Benutzer
- `newsdigest_migration`: Eigentümer der Schemas `app` und `bpm`, wird nur von Flyway verwendet (`spring.flyway.user`)
- `newsdigest_app`: nur Lesen und Schreiben von Daten in `app` und `bpm`, keine DDL-Rechte
- Lokal und in Tests legt das Init-Skript `docker/postgres/init/01-create-users.sh` beide Benutzer an (Passwörter aus `.env`); der Superuser des Containers wird von der App nicht verwendet

## Authentifizierung mit Keycloak und JWT (siehe ADR-009)
Keycloak ist der Identity Provider. Er verwaltet Benutzer, Passwörter und Rollen und stellt die JWTs aus. Das Backend stellt selbst keine Tokens aus und speichert keine Passwörter; es prüft nur.

### Keycloak
- Eigener Container auf der EC2 (Version gepinnt, 26.8.1), im Produktionsmodus (`start`, nicht `start-dev`), hinter Caddy unter `https://<domain>/auth` (seit Schritt 20b; Runbook `docs/betrieb/keycloak.md`)
- Eigene Datenbank `keycloak` in der vorhandenen PostgreSQL-Instanz, eigener DB-Benutzer, im täglichen Backup enthalten
- Realm `newsdigest` als Code: `infra/keycloak/realm-newsdigest.json` (ohne Benutzer und Secrets), beim Start importiert, aber nur wenn der Realm noch nicht existiert; spätere Änderungen an der Datei übernehme ich in Produktion von Hand (Runbook `keycloak.md`, "Realm ändern"). Änderungen am Realm nur über diese Datei. Die Adressen der UI stehen als Platzhalter darin (`${NEWSDIGEST_UI_URL}`, `${NEWSDIGEST_SWAGGER_REDIRECT_URI}`) und kommen aus der Umgebung des Containers
- Lokal (seit Schritt 20a): Container in `docker-compose.yml` (Keycloak 26.8.1, `start-dev`, eingebaute Dateidatenbank, Port 8180), der Realm und die Testbenutzer aus `docker/keycloak/newsdigest-users-0.json` (`admin` / `admin-local-only` mit ADMIN, `viewer` / `viewer-local-only` mit VIEWER, nur lokal) werden bei jedem neuen Container importiert. In Produktion gibt es keine Testbenutzer (Schritt 20b)
- Clients:
  - `newsdigest-ui`: öffentlicher Client, Authorization Code Flow mit PKCE (S256), Redirect-URIs nur die eigene Domain (lokal `http://localhost:5173`)
  - Audience-Mapper, damit Access Tokens `aud = newsdigest-api` enthalten
- Realm-Rollen `ADMIN` und `VIEWER`; Benutzer lege ich in der Keycloak-Admin-Konsole an. Benutzer brauchen Mailadresse, Vor- und Nachname, sonst verlangt Keycloak beim Login erst das Vervollständigen des Profils
- Admin-Konsole nicht öffentlich: Caddy veröffentlicht nur die Pfade des Realms `newsdigest` (`/auth/realms/newsdigest/...`, `/auth/resources/...`), alles andere unter `/auth` (Konsole, Master-Realm) ist 404; die Konsole erreiche ich per SSM-Portweiterleitung auf `127.0.0.1:8180` der Instanz (`KC_HOSTNAME_ADMIN`, dazu die Frontend-URL des Realms `master` auf diese Adresse). Zwei-Faktor für den Konsolen-Admin im Realm `master` ist freiwillig, weil die Portweiterleitung schon AWS-Zugangsdaten verlangt
- Brute-Force-Schutz an (5 Fehlversuche, wachsende Sperre bis 15 min), Passwort-Richtlinie (mindestens 12 Zeichen, nicht Benutzername oder Mail, keine der letzten 3), TOTP (Zwei-Faktor) freiwillig, auch für `ADMIN`: einrichtbar über die Pflichtaktion "Configure OTP" oder selbst auf der Kontoseite (Runbook `keycloak.md`). Entscheidung vom 01.12.2026: ein einziger Admin, Schutz über starkes Passwort und Brute-Force-Sperre; bei weiteren Admins neu bewerten
- Keycloak-Admin-Zugang und DB-Passwort im AWS Secrets Manager (`newsdigest/prod/keycloak/admin`, `newsdigest/prod/keycloak/db`); der temporäre Konsolen-Admin `temp-admin` wird nach dem Anlegen eines eigenen Admins gelöscht

### JWT-Prüfung im Backend
- Spring Security als OAuth2 Resource Server (`security.SecurityConfig`): Schlüssel per JWKS (automatische Schlüsselrotation), nur RS256; Issuer, Schlüssel-URL und Audience unter `newsdigest.auth` (Defaults passend zum lokalen Keycloak, `12-defaults.md`). Die Schlüssel werden beim ersten Token geholt; die App startet also auch ohne Keycloak und lehnt Anfragen dann mit 401 ab
- Geprüft werden: Signatur (RS256), Issuer, Audience `newsdigest-api`, Ablaufzeit (`exp`) und `nbf` mit höchstens 30 s Toleranz
- Nur Access Tokens werden akzeptiert, keine ID Tokens: Claim `typ` muss `Bearer` sein (`security.KeycloakJwt`)
- Rollen kommen aus dem Claim `realm_access.roles` und werden auf `ROLE_ADMIN` und `ROLE_VIEWER` abgebildet (eigener `JwtAuthenticationConverter`); unbekannte Rollen werden ignoriert
- Kein Session-Zustand im Backend (`STATELESS`) für `/api/**`; daher kein CSRF für die API
- Benutzerkennung für Audit-Felder und Logs: `sub` bzw. `preferred_username`, keine Mailadressen loggen

### Engine-UI (CIB seven)
Seit Schritt 25 (ADR-010 mit Nachtrag 2026-12-01; ohne das Plugin `cibseven-keycloak`, das es für CIB seven 3.0 nicht gibt):
- Engine-UI ist der CIB-seven-Webclient unter `/bpm`. Er meldet sich selbst bei Keycloak an, als vertraulicher Client `newsdigest-bpm` (Client-Secret im Secrets Manager, `newsdigest/prod/keycloak/bpm`); die Keycloak-Sitzung der React-UI erspart die zweite Anmeldung. Seine Sitzungs-Tokens signiert er mit einem Schlüssel, den die App bei jedem Start erzeugt und nur im Speicher hält (`config.EngineUiSigningKey`)
- Die Daten kommen über die Engine-REST-API der App mit dem Access Token des Benutzers. `/engine-rest/**` hat eine eigene zustandslose Filterkette (`security.EngineSecurityConfig`): dieselbe JWT-Prüfung wie die API, nur `ADMIN` (offen ist nur `GET /engine-rest/engine` mit den Engine-Namen, die der Webclient beim Start ohne Benutzer abfragt); von außen nicht erreichbar (Caddy)
- `/bpm/**` (eigene Kette): Seiten und Dienste des Webclients ohne Anmeldung durch Spring, weil der Webclient sein eigenes Token im `Authorization`-Header prüft (daher kein CSRF nötig); die klassischen Webapps `/bpm/app/**` und `/bpm/api/**` sind gesperrt; `X-Frame-Options: DENY`. Keine CSP von Caddy für `/bpm`, weil der Webclient eine Inline-Import-Map nutzt
- Engine-Berechtigungen an. Benutzer und Realm-Rollen kommen als Benutzer und Gruppen in die Engine (`security.EngineAuthenticationProvider`), nichts in deren Identitätstabellen. Die Gruppe `ADMIN` bekommt beim Start einmalig alle Rechte auf alle Ressourcen (`config.EngineAdminAuthorizations`), andere Gruppen nichts
- Bekannte Einschränkung laut CIB seven: der Webclient unterstützt keine rotierenden Refresh Tokens (im Realm an); bei abgelaufenem Access Token meldet er sich über die Keycloak-Sitzung neu an

### Tokens im Browser
- OIDC-Client-Bibliothek im Frontend: `oidc-client-ts` mit `react-oidc-context` (seit Schritt 22)
- Access und Refresh Token nur im Speicher (`InMemoryWebStorage`), weder in `localStorage` noch in `sessionStorage`; Erneuerung über Refresh Token (Rotation an). Nach einem Neuladen meldet sich die App über die Keycloak-Sitzung wieder an; im `sessionStorage` steht dafür nur ein Merker, kein Token
- Rollen im Token steuern in der UI nur, was angezeigt wird; berechtigt ist, was die API prüft
- Lebensdauer siehe `12-defaults.md`
- Abmelden beendet auch die Keycloak-Sitzung

## Rollen
| Rolle | Rechte |
|---|---|
| `VIEWER` | Alles lesen, PDFs und Mail-Vorschau ansehen, Kosten sehen |
| `ADMIN` | Zusätzlich Konfiguration und Budget ändern, Läufe manuell starten, Engine-UI und Engine-REST |

Prüfung auf Request- und Methoden-Ebene: `GET /api/**` für VIEWER und ADMIN, alle anderen Methoden unter `/api/**` nur ADMIN; zusätzlich `@ViewerOrAdmin` an jedem Controller und `@AdminOnly` an jeder ändernden Methode (ein Test prüft, dass keine fehlt). Alles außerhalb von `/api/**` ist gesperrt (Default deny), auch Engine-Pfade; nur im Profil `dev` sind `/dev/**`, Swagger-UI und `/v3/api-docs` ohne Anmeldung erreichbar. 401 und 403 kommen als Problem Details mit `traceId`, wie alle Fehler.

## Transport und Header
- HTTPS über den Reverse Proxy (Caddy mit automatischem Let's-Encrypt-Zertifikat); das Backend lauscht nur lokal bzw. im Docker-Netz
- HSTS, CSP, `X-Content-Type-Options`; Einbettung in Frames überall verboten (`frame-ancestors 'none'`), die Engine-UI öffnet in einem eigenen Tab. Ausnahme: die Mail-Vorschau (`/api/v1/runs/{id}/mail-preview`) hat ihre eigene CSP mit Sandbox und darf in einem Frame der eigenen UI erscheinen (`X-Frame-Options: SAMEORIGIN`)
- Frontend, API und Engine-UI unter derselben Domain, daher kein CORS
- CSP der UI (Caddy, seit Schritt 22): Skripte, Schriften, Bilder und Anfragen nur von der eigenen Domain (`connect-src 'self'` reicht auch für Keycloak unter `/auth`), kein Inline-Skript (`public/theme-init.js` ist eine eigene Datei), `object-src 'none'`, `frame-ancestors 'none'`. `style-src` erlaubt `'unsafe-inline'`: die UI-Bausteine setzen Positionen per Style-Attribut, und die Mail-Vorschau braucht ihre eigenen Styles. Die Vorschau läuft in einem Frame mit `sandbox` ohne Rechte (keine Skripte, kein Zugriff auf die Seite), KI-Texte erscheinen in der UI nur als Text, Links nur mit `http(s)` und `rel="noopener noreferrer"`
- CSRF-Schutz überall, wo Cookie-Sessions genutzt werden (z. B. Engine-Webapp)
- Server nur mit Ports 80/443 öffentlich; kein SSH aus dem Internet (Zugriff über AWS Systems Manager)

## URL-Prüfung (SSRF-Schutz)
Die Prüfung der Quellen ruft URLs auf, die ein LLM geliefert hat. Daher:
- Nur `http`/`https`, nur Standard-Ports
- DNS auflösen und private, Loopback-, Link-Local- und Metadaten-Adressen ablehnen (u. a. `10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16`, `127.0.0.0/8`, `169.254.0.0/16`, IPv6-Pendants); Prüfung auch nach jeder Weiterleitung
- Höchstens 3 Weiterleitungen, kurzer Timeout, nur Header bzw. erste Bytes lesen, keine Cookies, eigener User-Agent
- Der Inhalt der Seite wird nicht weiterverarbeitet

Umsetzung (Schritt 14): `UrlChecker` mit `UrlCheckPolicy.PUBLIC_ONLY` und dem JDK-`HttpClient` (Weiterleitungen aus, von Hand gefolgt). Gesperrt sind neben den genannten Bereichen auch `0.0.0.0/8`, `100.64.0.0/10` (CGNAT), `192.0.0.0/24`, `198.18.0.0/15`, `240.0.0.0/4`, Multicast, IPv6 `::`, `::1`, `fc00::/7`, `fe80::/10`, `fec0::/10` sowie in IPv6 eingebettete IPv4-Adressen (`::a.b.c.d`, `::ffff:a.b.c.d`, NAT64 `64:ff9b::/96`); hat ein Host mehrere Adressen, muss jede öffentlich sein. Anfragen: `HEAD`, bei 405/501 `GET` mit `Range: bytes=0-0`, Body wird ohne Lesen geschlossen, User-Agent `ai-news-digest-urlcheck/1.0`, keine Cookies. Restrisiko: Der HTTP-Client löst den Host beim Verbinden erneut auf (DNS-Rebinding zwischen Prüfung und Anfrage). Gelesen wird nur der Status, der Inhalt nie verwendet, und die Metadaten der Instanz verlangen ein Token (IMDSv2, `http_tokens = required`), das eine einfache Anfrage nicht bekommt. Tests laufen nur gegen einen lokalen Stub mit einer Richtlinie, die zusätzlich Loopback erlaubt; Prozesstests nutzen einen Fake ohne HTTP

## Gotenberg
- Nur im internen Docker-Netz erreichbar, nie über Caddy veröffentlicht
- Chromium darf keine externen URLs laden; alle Ressourcen kommen im Request mit
- Umgesetzt über die Startoptionen (Gotenberg 8.40.0, `docker-compose.yml` und Tests): `--chromium-deny-public-ips`, `--chromium-deny-private-ips`, `--chromium-disable-javascript`, `--api-disable-download-from`, `--webhook-disable`; die Standard-Sperrliste erlaubt nur die mitgeschickten Dateien unter `file:///tmp/`
- Texte aus KI-Antworten sind im HTML escaped, bevor sie an Gotenberg gehen

## Prompt-Injection
- Inhalte aus Recherche-Antworten gelten als nicht vertrauenswürdig: Der Aggregator-Prompt trennt Anweisungen klar von Daten
- HTML-Mail und PDF escapen alle Texte aus KI-Antworten; Links nur, wenn die URL die Prüfung bestanden hat

## Weitere Regeln
- Dev-Endpunkte (z. B. manueller Start im Durchstich: `POST /dev/topics/{id}/runs`, Abbruch: `POST /dev/runs/{id}/cancel`) gibt es nur im Profil `dev`; ein Test prüft, dass sie ohne das Profil nicht existieren
- Keine Stacktraces in Antworten, keine Secrets oder Mailadressen in Logs
- API-Keys tauchen in keiner API-Antwort auf
- Abhängigkeiten und Images werden in der CI auf Schwachstellen geprüft (Dependency Review, Trivy; siehe `11-deployment-cicd.md`)
- Server: kein SSH-Port, Zugang nur per SSM; IMDSv2 Pflicht; verschlüsselte Volumes; S3-Buckets privat, nur TLS, versioniert; Instanzrolle nur mit den Rechten aus `infra/terraform/security.tf`; GitHub nur per OIDC (`github-oidc.tf`, ADR-016)
- Container: App läuft als Nicht-Root-Benutzer, das Image enthält keine Secrets; PostgreSQL und Gotenberg liegen in einem Docker-Netz ohne Internetzugang, öffentlich ist nur Caddy (80/443)
