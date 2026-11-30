# 05 – REST-API und Fehlerbehandlung

## Grundlagen
- Basispfad `/api/v1`, JSON, Controller im Package `web`
- DTOs ausschließlich als Records: `<Ressource>Request`, `<Ressource>Response`
- Listen mit Pagination und Sortierung (`page`, `size`, `sort=feld,asc`; Defaults in `12-defaults.md`); Antwort `{content: [...], page: {size, number, totalElements, totalPages}}`; Sortieren nach einem unbekannten Feld -> 400
- Optimistic Locking über `version`: jede Antwort enthält sie, jedes `PUT` muss die geladene Version mitschicken (fehlt sie -> 400, veraltet -> 409). Auch das Zuordnen von Modellen oder Empfängern erhöht die Version des Topics
- OpenAPI wird automatisch erzeugt (springdoc, `/v3/api-docs`, nur `/api/**`); Swagger-UI nur im Profil `dev` (`/swagger-ui.html`)
- Der API-Client des Frontends wird aus der OpenAPI-Beschreibung generiert
- Zeitpunkte im JSON als ISO 8601 mit Zeitzonen-Offset (UTC), reine Daten als `YYYY-MM-DD`; Beträge als Dezimalzahl mit Währung `USD`

## Ressourcen
| Methode und Pfad | Zweck | Rolle |
|---|---|---|
| `GET/POST /schedules`, `GET/PUT/DELETE /schedules/{id}` | Zeitpläne; Löschen nur, wenn kein Topic den Zeitplan nutzt (sonst 409), weil `schedule` kein Aktiv-Kennzeichen hat | Lesen: VIEWER, Schreiben: ADMIN |
| `GET /schedules/preview?cron=&timezone=` | Nächste 5 Ausführungen als UTC-Zeitpunkte | VIEWER |
| `GET/POST /topics`, `GET/PUT /topics/{id}`, `POST /topics/{id}/deactivate` | Topics inkl. Zeitplan und Aggregator-Modell; ein neues Topic ist inaktiv und wird per `PUT` mit `active: true` eingeschaltet, sobald Modelle und Empfänger gesetzt sind | VIEWER / ADMIN |
| `GET/PUT /topics/{id}/models` | Menge der Recherche-Modelle (`{modelIds: [...]}`) | VIEWER / ADMIN |
| `GET/PUT /topics/{id}/recipients` | Empfänger-Zuordnung (`{recipientIds: [...]}`) | VIEWER / ADMIN |
| `GET /providers`, `GET/PUT /providers/{id}` | Anbieter (Anzeigename, aktiv, max. parallele Aufrufe, Secret-Name), nie Keys; Antwort zeigt nur, ob das Secret vorhanden ist (`secretPresent`). Neue Anbieter brauchen Code und entstehen nicht über die API | VIEWER / ADMIN |
| `GET/POST /models`, `GET/PUT /models/{id}`, `POST /models/{id}/deactivate` | Modelle inkl. Preise (USD, `currency`) und Preisstufe für lange Prompts; Filter `providerId`, `webSearch`, `structuredOutput`; Anbieter und Modellname sind nach dem Anlegen fest | VIEWER / ADMIN |
| `GET/POST /recipients`, `GET/PUT /recipients/{id}`, `POST /recipients/{id}/deactivate` | Empfänger | VIEWER / ADMIN |
| `GET/PUT /budget` | Monatsbudget und Warnschwelle, dazu Ausgaben des laufenden Monats; `source` zeigt, ob der Wert aus der Datenbank oder den Defaults kommt. Eine Änderung schaltet die alte Zeile ab und legt eine neue an | VIEWER / ADMIN |
| `GET /costs?from=&to=&groupBy=topic|model|month` | Kostenauswertung der Läufe, die von `from` bis `to` (je einschließlich, Europe/Berlin) gestartet sind; teuerste Gruppe zuerst, mit Summe und geschätztem Anteil (Schritt 15) | VIEWER |
| `GET /runs` | Läufe, neueste zuerst; Filter `topicId`, `status`, `from`/`to` (Starttag, Europe/Berlin) | VIEWER |
| `GET /runs/{id}` | Detail: Ergebnisse je Modell, Meldungen mit Prüfstatus, Aggregation, Tokens, Kosten (gesamt und geschätzt), Mail-Status je Empfänger, Prompt-Version; ohne Rohantworten und Suchprotokolle | VIEWER |
| `GET /runs/{id}/pdf` | PDF als Stream durch die App (lokal und S3 gleich, keine S3-URL beim Client); 404 ohne PDF | VIEWER |
| `GET /runs/{id}/mail-preview` | HTML-Mail des Laufs, neu gerendert aus dem gespeicherten Aggregat; mit strenger Content-Security-Policy (keine Skripte, keine Anfragen, Sandbox), weil die Texte von KI-Modellen stammen; 404 ohne Digest | VIEWER |
| `POST /runs/{id}/cancel` | Laufenden Lauf abbrechen: 200 mit dem Lauf; 409 wenn nicht `RUNNING` | ADMIN |
| `POST /topics/{id}/runs` | Manueller Lauf: 202 mit `runId` und `processInstanceId`. Prüfreihenfolge: 404 unbekanntes Topic, 409 Topic inaktiv, 422 Budget erreicht, 429 Rate-Limit (mit `Retry-After`), 409 Lauf aktiv. Das Rate-Limit zählt alle Läufe des Topics der letzten Stunde, auch geplante, weil der Lauf nicht speichert, wie er gestartet wurde | ADMIN |
| `GET /costs?from=&to=&groupBy=topic|model|month` | Kostenauswertung | VIEWER |
| `GET /runs` | Läufe; Filter Topic, Status, Zeitraum | VIEWER |
| `GET /runs/{id}` | Detail: Ergebnisse je Modell, Meldungen mit Prüfstatus, Tokens, Kosten, Mail-Status, Prompt-Version | VIEWER |
| `GET /runs/{id}/pdf` | PDF (Stream oder kurzlebige Presigned-URL) | VIEWER |
| `GET /runs/{id}/mail-preview` | HTML-Mail des Laufs | VIEWER |
| `POST /runs/{id}/cancel` | Laufenden Lauf abbrechen: 200; 409 wenn nicht `RUNNING` | ADMIN |
| `POST /topics/{id}/runs` | Manueller Lauf: 202 + Run-ID; 409 wenn Lauf aktiv; 429 bei Rate-Limit; 422 wenn Budget erreicht | ADMIN |

Nur im Profil `dev` (Schritt 9, ohne Rollen, nie in Produktion): `POST /dev/topics/{id}/runs` startet einen Lauf, 202 mit `runId` und `processInstanceId`; 404 bei unbekanntem Topic, 409 bei aktivem Lauf. `POST /dev/runs/{id}/cancel` bricht einen laufenden Lauf ab (Schritt 16), 204; 404 bei unbekanntem Lauf, 409 wenn er nicht mehr läuft.

## Validierung
- Cron mit Springs `CronExpression`, Zeitzone gegen `ZoneId`, E-Mail-Format, eindeutige Namen
- Recherche-Modelle müssen `supports_web_search` haben, Aggregator-Modell `supports_structured_output`
- `temperature` (0 bis 2) nur, wenn das Modell `supportsTemperature` hat; sonst 400 mit Feldfehler `temperature` (zusätzlich CHECK in der Datenbank, ADR-013)
- Modell und Anbieter müssen aktiv sein; ein aktives Topic braucht mindestens ein Recherche-Modell und mindestens einen aktiven Empfänger
- Ein Modell oder Anbieter, ohne den ein aktives Topic nicht mehr laufen kann (Aggregator oder letztes Recherche-Modell), lässt sich nicht abschalten oder in seinen Fähigkeiten einschränken -> 409 mit den betroffenen Topics
- Empfänger lassen sich immer abschalten (z. B. nach einem Bounce); ein Topic ohne aktiven Empfänger verschickt dann keine Mail
- Modelle mit Websuche brauchen einen Preis pro Websuche; Schwelle und Preise der Preisstufe für lange Prompts nur zusammen
- Preise >= 0; Budget > 0, Warnschwelle 1–100 %
- Änderungen an Topics und Zeitplänen stoßen den Scheduler-Reload sofort an

## Fehlerbehandlung

- Eine Klasse `GlobalExceptionHandler` mit `@RestControllerAdvice`, abgeleitet von `ResponseEntityExceptionHandler` (vollständig seit Schritt 19b)
- Jede Fehlerantwort ist ein RFC-9457 `ProblemDetail` mit `type`, `title`, `status`, `detail`, `instance`, `traceId`; bei Validierung zusätzlich `errors` (Feld, Meldung)
- `traceId` ist die Request-ID (`web.RequestIdFilter`): sie steht in jeder Logzeile der Anfrage und im Antwort-Header `X-Request-Id`; eine vom Client geschickte ID wird ignoriert
- Fachliche Fehler: unchecked Exceptions mit gemeinsamer Basisklasse, geworfen in Services

| Fehler | Status |
|---|---|
| Bean Validation, unlesbares JSON, ungeeignetes Modell, fachliche Regel (`InvalidRequestException`), unbekanntes Sortierfeld | 400 |
| Nicht angemeldet | 401 (über `AuthenticationEntryPoint`) |
| Keine Berechtigung | 403 (über `AccessDeniedHandler`) |
| `NotFoundException` | 404 |
| `ConflictException`, Versionskonflikt, Integritätsverletzung | 409 |
| `BudgetExceededException` | 422 |
| Rate-Limit (`RateLimitExceededException`) | 429 mit `Retry-After` in Sekunden |
| Alles andere | 500, generische Meldung, Details nur im Log |

- 401/403 entstehen in der Security-Filterkette, wo `@ControllerAdvice` nicht greift; Entry Point und Handler liefern dasselbe Format
- Datenbankdetails und Stacktraces gehen nie nach außen
- Geloggt wird an genau einer Stelle
