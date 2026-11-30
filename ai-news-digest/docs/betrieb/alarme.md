# Alarme und Meldungen

Alle Alarme gehen per Mail über das SNS-Topic `newsdigest-prod-alarms` an die Alarmadresse (`TF_VAR_alarm_email`, nie im Repo). Die App-Metriken stehen in CloudWatch im Namespace `NewsDigest` (Zähler als `<name>.count`, Gauges als `<name>.value`, Timer als `.count`, `.sum`, `.avg`, `.max`); Übersicht in `docs/11-deployment-cicd.md`, Abschnitt "Monitoring".

Befehle auf dem Server über `infra/server/run-on-server.sh "$INSTANCE" '<Befehl>'` (wie in `zeitfenster.md`). Außerhalb des Zeitfensters die Instanz vorher mit `infra/cd/instance-power.sh start "$INSTANCE"` starten und danach wieder stoppen (`zeitfenster.md`).

| Alarm | Bedeutung | Vorgehen |
|---|---|---|
| `newsdigest-prod-incident-open` | Ein Job der Engine ist nach allen Wiederholungen fehlgeschlagen; der Lauf steht | Fehler in der Betreiber-Mail bzw. im Log (`/newsdigest/prod`, Suche nach `incident`). Ursache beheben (z. B. Secret, Guthaben, Gotenberg), dann den Job in der Engine-UI erneut versuchen (ab Schritt 20 erreichbar) oder den Lauf abbrechen (`POST /dev/runs/{id}/cancel`, lokal; in Produktion bricht ihn der Wartungsjob nach 3 h ab). Der Alarm geht auf OK, sobald kein Incident mehr offen ist |
| `newsdigest-prod-run-failed` | Ein Lauf endete mit `FAILED` (keine Recherche erfolgreich, Aggregation oder Versand endgültig fehlgeschlagen) | Betreiber-Mail und `digest_run.error_message` lesen; Ursache beheben, der nächste geplante Lauf deckt den Zeitraum mit ab (`last_successful_run_at` bleibt stehen). Der Alarm geht nach 5 Minuten ohne weiteren Fehler von selbst auf OK |
| `newsdigest-prod-budget-warning` | Die KI-Ausgaben des Monats haben die Warnschwelle des Budgets erreicht (Mail mit den teuersten Topics kam getrennt) | Kosten prüfen; Budget anheben (Tabelle `budget`, Spalte `month_limit_usd`; ohne Eintrag `newsdigest.budget.monthly-limit-usd`) oder Topics und Modelle reduzieren. Bei 100 % werden Läufe übersprungen (`SKIPPED_BUDGET`) |
| `newsdigest-prod-app-missing` | Die App hat 7 Tage (ohne Zeitfenster: 1 Tag) keine Metriken gesendet: Instanz nicht gestartet, App abgestürzt oder Export gestört | EventBridge-Zeitpläne prüfen (`zeitfenster.md`, "Fehlerbilder"); Instanz starten, `docker ps` und Log der App prüfen. Steht im Log `PutMetricData` mit `AccessDenied`, fehlt das Recht der Instanzrolle (Namespace `NewsDigest`) |
| `newsdigest-prod-backup-missing` | Kein erfolgreiches Backup in 7 Tagen (ohne Zeitfenster: 1 Tag) | `zeitfenster.md`, "Fehlerbilder" |
| `newsdigest-prod-system-check`, `-instance-check` | Hardware- bzw. Betriebssystemfehler der laufenden Instanz | System-Check: AWS verschiebt die Instanz selbst; Instance-Check: Instanz neu starten (`instance-power.sh stop` und `start`) |

Nach `terraform apply` stehen `app-missing` und `backup-missing` auf ALARM, bis die App bzw. das Backup zum ersten Mal Daten liefert; das ist erwartet.

## Bounces und Beschwerden (SES)

SES meldet unzustellbare Mails (Bounce) und Spam-Beschwerden (Complaint) der Domain über dasselbe SNS-Topic; die Mail enthält eine JSON-Nachricht. Wichtig sind `notificationType`, `bounce.bounceType` (`Permanent` oder `Transient`) und die betroffene Adresse unter `bounce.bouncedRecipients` bzw. `complaint.complainedRecipients`.

- `Permanent` oder Beschwerde: den Empfänger deaktivieren (Tabelle `recipient`, Spalte `active`; ab Schritt 21 in der UI). SES setzt die Adresse außerdem auf die Unterdrückungsliste des Kontos
- `Transient` (Postfach voll, Server vorübergehend nicht erreichbar): nichts tun; häufen sich die Meldungen für eine Adresse, wie `Permanent` behandeln
- Bounce-Quote und Beschwerden im Blick behalten: SES → Account dashboard. Zu viele davon gefährden den Produktionszugang

Die Weiterleitung der Meldungen per Mail an den Absender ist abgeschaltet, weil sie über SNS kommen.
