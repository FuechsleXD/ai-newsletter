# 07 – Frontend (Technik und Seiten)

Look & Feel steht separat in `08-ui-design.md`.

## Technik
Stand nach den Roadmap-Schritten 22–24.

- Ordner `frontend/`, React 19 + TypeScript 5.9 (strict, `noUncheckedIndexedAccess`) + Vite, Node-Version in `.nvmrc` (24). TypeScript 7 (native) geht noch nicht: `openapi-typescript` braucht die Compiler-API von TypeScript 5
- Routing: React Router; Server-State: TanStack Query; Formulare: React Hook Form + Zod
- UI: shadcn/ui (Komponenten werden per CLI ins Projekt kopiert und gehören zum eigenen Code) + Tailwind CSS; Tabellen mit TanStack Table, Icons mit lucide-react, Drag & Drop nur falls nötig nach Rückfrage
- Komponenten aus shadcn/ui liegen in `src/components/ui/` und werden nur dort angepasst
- API-Client und Typen aus OpenAPI generiert, keine handgeschriebenen DTO-Typen: `openapi-typescript` erzeugt `src/api/schema.d.ts` aus der Kopie `openapi/newsdigest-api.json`, `openapi-fetch` ist der typisierte Client (`src/api/client.ts`: Token-Header, Fehler als `ApiError` mit Problem Details, Paging als `page`/`size`/`sort`); die Query-Hooks je Ressource liegen in `src/api/queries.ts`
- Nach einer Änderung der API die Kopie und die Typen erneuern: im Backend `./mvnw test -Dtest=OpenApiTest -Dopenapi.write=true`, dann im Frontend `npm run api:generate`. `OpenApiTest` schlägt fehl, solange die Kopie veraltet ist
- Anmeldung: `oidc-client-ts` mit `react-oidc-context`, Authorization Code + PKCE gegen den Realm `newsdigest` (Client `newsdigest-ui`); Rückkehr über `/login/callback` (nicht unter `/auth`, das gehört in Produktion Keycloak). Tokens nur im Speicher; nach einem Neuladen meldet sich die App über die Keycloak-Sitzung selbst wieder an (ohne Passwort, höchstens alle 30 s, nur wenn der Tab angemeldet war). Rollen liest die UI aus `realm_access.roles` des Access Tokens, nur zum Ausblenden; die API prüft selbst
- Sprachen mit `react-i18next` (`src/i18n/de.json`, `en.json`, gleiche Schlüssel, ein Test prüft das und jeden Schlüssel im Code); Theme über die Klasse `dark` am `html`-Element, gesetzt vor dem ersten Zeichnen (`public/theme-init.js`, eigene Datei wegen der CSP); beide Wahlen im `localStorage`
- Seiten werden erst bei Bedarf geladen (`React.lazy`), der erste Download enthält nur Rahmen und Anmeldung
- Code-Stil: oxlint (`.oxlintrc.json`) und Prettier (`.prettierrc.json`, mit Sortierung der Tailwind-Klassen), beides in `npm run lint`
- Design-Tokens aus `08-ui-design.md` als CSS-Variablen in `src/theme/tokens.css`, in der Tailwind-Konfiguration referenziert; keine festen Farbwerte oder beliebigen Tailwind-Werte (`bg-[#...]`) in Komponenten
- Ausgeliefert als statische Dateien über den Reverse Proxy, unter derselben Domain wie API und Engine-UI
- Zwei Sprachen (Deutsch Standard, Englisch) mit `react-i18next`, Texte in `src/i18n/de.json` und `en.json`; zwei Themes (dunkel Standard, hell) über die Token-Variablen; beide Wahlen im `localStorage` (Festlegung in `08-ui-design.md`, Schritt 21)
- Schriften Inter und JetBrains Mono als lokale Dateien im Frontend, Logo als verkleinerte WebP-Datei aus `docs/design/ui/fuchsLogo.png`

## Lokale Entwicklung
1. `docker compose up -d` (PostgreSQL, Keycloak, Mailpit, Gotenberg) und das Backend im Profil `dev` starten (`betrieb/lokaler-testlauf.md`)
2. In `frontend/`: `npm ci`, dann `npm run dev` → http://localhost:5173. Vite leitet `/api` an das Backend weiter (gleiche Pfade wie in Produktion); angemeldet wird direkt am lokalen Keycloak `http://localhost:8180/realms/newsdigest` (ohne `/auth`, `VITE_OIDC_AUTHORITY` in `.env.development`)
3. Testbenutzer des lokalen Realms: `admin` / `admin-local-only` (ADMIN), `viewer` / `viewer-local-only` (VIEWER)
- Prüfungen wie in der CI: `npm run lint`, `npm run typecheck`, `npm test` (mit Coverage), `npm run build`

## Struktur
```
frontend/src/
  api/          generierter Client + Query-Hooks
  app/          Routing, Layout, Auth-Provider, Theme- und Sprachumschalter
  i18n/         Übersetzungen de.json, en.json
  components/   wiederverwendbare Komponenten
  features/     topics, schedules, models, recipients, runs, costs, processes, dashboard
  theme/        tokens.css (CSS-Variablen), Tailwind-Anbindung
  test/         Test-Setup, MSW-Handler
```

## Seiten
| Seite | Inhalt | Rolle |
|---|---|---|
| Anmeldung | Startseite mit Logo und Knopf "Anmelden", der zum Keycloak-Login weiterleitet (Authorization Code + PKCE); Abmelden im Kopfbereich | – |
| Dashboard | Nächste geplante Läufe, letzte Läufe mit Status, offene Fehler, Kosten des Monats mit Budget-Balken | VIEWER |
| Topics | Liste; Formular mit Zeitplan, Recherche-Modellen (Mehrfachauswahl), Aggregator-Modell (Dropdown), Empfängern, aktiv/inaktiv; geschätzte Kosten pro Lauf aus den letzten Läufen | VIEWER / ADMIN |
| Zeitpläne | Cron + Zeitzone, Vorschau der nächsten 5 Ausführungen | VIEWER / ADMIN |
| Anbieter und Modelle | Anbieter aktivieren, max. parallele Aufrufe; Modelle anlegen/bearbeiten (Modell-ID, Anzeigename, Fähigkeiten, Temperatur, Max-Tokens, Preise) | VIEWER / ADMIN |
| Empfänger | Liste, anlegen, deaktivieren | VIEWER / ADMIN |
| Kosten | Budget einstellen; Kosten nach Monat, Topic, Modell | VIEWER / ADMIN |
| Läufe | Liste mit Filtern; "Abbrechen" für hängende Läufe (ADMIN); Detail mit Ergebnis je Modell, Meldungen mit Prüfstatus (gültig, außerhalb Zeitraum, Duplikat, nicht erreichbar), Tokens, Kosten, Mail-Status, Prompt-Version, PDF- und Mail-Vorschau; "Jetzt ausführen" | VIEWER / ADMIN |
| Prozesse | Einstieg in die Engine-UI | ADMIN |

- Auswahllisten zeigen nur passende Modelle (Web-Suche bzw. strukturierte Ausgabe)
- Hinweis im UI, wenn das Budget die Warnschwelle erreicht hat
- Lade-, Fehler- und Leerzustände überall; Bestätigungsdialog bei Deaktivieren und manuellem Lauf
- Fehler aus Problem Details verständlich anzeigen, Feldfehler am Feld
- Aktionen, die die Rolle nicht erlaubt, werden ausgeblendet (die API prüft trotzdem)

## Engine-UI (CIB seven)
- Ziel: Prozessinstanzen, Incidents und Jobs aus dem UI erreichbar
- Webapps und Engine-REST kommen aus den CIB-seven-Startern `cibseven-bpm-spring-boot-starter-webapp` und `-rest` (Schritt 25)
- Stufe 1 (Schritt 25): Menüpunkt "Prozesse" (nur ADMIN) öffnet den CIB-seven-Webclient unter `/bpm` in einem neuen Tab (kein iframe), mit Aufgaben, Cockpit (Prozesse, Instanzen, Incidents, Jobs) und Admin. Lokal leitet Vite `/bpm` an das Backend weiter
- Gemeinsame Anmeldung über Keycloak (ADR-010 mit Nachtrag): der Webclient meldet sich selbst als Client `newsdigest-bpm` an; dank der Keycloak-Sitzung der React-UI ohne zweite Passworteingabe. Details in `06-security.md`
- Nur Benutzer mit Realm-Rolle `ADMIN` haben in der Engine Zugriff (Berechtigungen in der Engine aktiviert, Gruppe `ADMIN` erhält die nötigen Rechte)
- Stufe 2 (später): eigene React-Ansichten für Instanzen und Incidents der `digestRun`-Läufe, verknüpft über `process_instance_id`
- Nur für `ADMIN`
