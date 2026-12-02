# ADR-010: Engine-UI mit Keycloak-Single-Sign-On in neuem Tab

- **Status:** Angenommen, geändert durch Nachtrag 2026-12-01 (Umsetzung ohne `cibseven-keycloak`)
- **Datum:** 2026-11-23

## Kontext
Die Oberfläche von CIB seven soll aus dem React-UI erreichbar sein, ohne zweiten Login. Die Anmeldung läuft über Keycloak (ADR-009).

## Entscheidung
- Menüpunkt "Prozesse" öffnet `/bpm` in einem neuen Tab
- Die Engine-Webapp nutzt OAuth2 Login gegen denselben Keycloak-Realm; dank bestehender Keycloak-Sitzung erscheint keine zweite Anmeldung
- Das Community-Plugin `cibseven-keycloak` (laut Projektseite getestet mit CIB seven 2.2.0) stellt Benutzer und Gruppen aus Keycloak in der Engine bereit
- Zugriff nur für die Gruppe `ADMIN`

## Alternativen
- iframe-Einbettung: wirkt integrierter, erfordert aber gelockerte Frame- und CSP-Header und ist fehleranfällig bei Sitzung und Abmeldung
- Engine-eigene Benutzer: zweiter Login, doppelte Benutzerpflege

## Konsequenzen
- Zwei Security-Filterketten im Backend: zustandslos mit JWT für `/api/**`, Cookie-Session mit CSRF für `/bpm/**`
- Abhängigkeit von einer Community-Erweiterung; bei Versionswechseln von CIB seven die Kompatibilität prüfen

## Nachtrag 2026-12-01 (Schritt 25): Umsetzung mit CIB seven 3.0 ohne `cibseven-keycloak`
Offener Punkt 5 ist entschieden: `cibseven-keycloak` gibt es nur für CIB seven 2.x (neueste Version 2.2.1, getestet mit 2.2), nichts zu CIB seven 3.0 oder Spring Boot 4. CIB seven 3.0 bringt eine eigene Anmeldung mit; damit entfällt das Plugin.

- **Engine-UI** ist der neue CIB-seven-Webclient (`cibseven-bpm-spring-boot-starter-webapp`, Pfad `/bpm` per `camunda.bpm.webapp.application-path`). Die klassischen Webapps desselben Starters (`/bpm/app/**`, `/bpm/api/**`) bleiben gesperrt
- **Anmeldung:** Der Webclient meldet sich selbst bei Keycloak an (`cibseven.webclient.sso`, `OAuth2UserProvider`) als vertraulicher Client `newsdigest-bpm` (Secret im Secrets Manager, `newsdigest/prod/keycloak/bpm`). Dank der Keycloak-Sitzung der React-UI erscheint keine zweite Anmeldung. Seine eigenen Sitzungs-Tokens signiert er mit einem Schlüssel, den die App bei jedem Start zufällig erzeugt (`config.EngineUiSigningKey`); es gibt dafür kein Secret, nach einem Neustart meldet sich der Webclient über Keycloak still neu an
- **Daten** holt der Webclient über die Engine-REST-API der App (`cibseven-bpm-spring-boot-starter-rest`, `/engine-rest`) und schickt dabei das Access Token des Benutzers mit (`accessTokenToEngineRest`). `/engine-rest/**` hat eine eigene zustandslose Filterkette mit derselben JWT-Prüfung wie `/api/**`, nur `ADMIN` (`security.EngineSecurityConfig`; ohne Anmeldung nur die Liste der Engine-Namen); von außen ist `/engine-rest` nicht erreichbar (Caddy), der Webclient ruft sie innerhalb der App auf
- **Engine-Identität:** `security.EngineAuthenticationProvider` übergibt Benutzer und Realm-Rollen als Gruppen an die Engine (`ProcessEngineAuthenticationFilter`); nichts landet in den Identitätstabellen der Engine. Engine-Berechtigungen sind an; weil CIB seven auch für Admin-Gruppen nur gespeicherte Berechtigungen auswertet, legt `config.EngineAdminAuthorizations` beim Start für die Gruppe `ADMIN` einmalig "alle Rechte auf alle Ressourcen" an
- **Statt Cookie-Session mit CSRF** (ursprüngliche Konsequenz oben): Der Webclient schickt sein Token im `Authorization`-Header, daher kein CSRF-Schutz von Spring für `/bpm/**`; Spring Security fügt dort nur Header und die Sperre der alten Pfade hinzu
- **Nebenwirkungen des Webclients**, abgefangen: Er ersetzt den JSON-Konverter der ganzen App (eigener Konverter nur für `ProblemDetail`, `web.ProblemDetailJson`), bringt eigene Beans `openApiConfig` und `OpenAPI` (unsere mit eigenem Namen bzw. `@Primary`) und registriert CORS für alle Pfade (für `/api/**` wirkungslos, weil die Security-Kette den Preflight vorher abweist; Test)
- **Start ohne Keycloak:** Der Anmelde-Provider des Webclients holt beim Start die Schlüssel des Realms und würde sonst den Start der ganzen App abbrechen. `security.EngineUiUserProvider` (Unterklasse, per Klassenname konfiguriert) protokolliert das, versucht es alle 30 s und vor jeder Anmeldung neu; die App und die geplanten Läufe starten wie bisher ohne Keycloak
- **Nicht genutzt:** Prozess-Modeler (bräuchte eigene Tabellen) und Plugins des Webclients, beide abgeschaltet

