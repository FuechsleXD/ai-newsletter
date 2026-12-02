# Offene Entscheidungen

Claude baut einen betroffenen Bereich erst, wenn der Punkt entschieden ist, und fragt sonst nach. Nach der Entscheidung: Punkt hier entfernen, ADR anlegen, betroffene Doku anpassen.

| # | Thema | Optionen / Vorschlag | Betrifft | Benötigt ab Schritt |
|---|---|---|---|---|
| 7 | Kosten abgebrochener Aufrufe | Seit Schritt 15 wird ein abgebrochener Aufruf geschätzt (Prompt-Token plus höchstmögliche Websuchen, `cost_estimated`, ADR-014 Nachtrag 2); offen ist nur der unbekannte Anteil der Suchinhalte. Optionen: Streaming (Token-Zahlen kommen schrittweise), Abgleich mit der Usage-/Cost-API des Anbieters (Admin-Key nötig) | Kosten, Provider | später |

