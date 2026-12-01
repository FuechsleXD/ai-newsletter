# 08 – UI-Design (Look & Feel)

> **Status: festgelegt (Roadmap-Schritt 21, 01.12.2026).** Im Gespräch abgestimmt; Änderungen nur hier und vor dem Bauen. Werte, die beim Bauen noch fehlen, ergänze ich nach Rückfrage.

Referenzbilder liegen in `docs/design/ui/` (Namensschema in `docs/design/README.md`).

Technische Umsetzung: shadcn/ui + Tailwind. Jedes Token unten wird zu einer CSS-Variable in `frontend/src/theme/tokens.css` (z. B. `color.primary` -> `--color-primary`). Dunkles und helles Theme sind zwei Sätze derselben Variablen; Komponenten verwenden nur die Variablen, nie feste Farbwerte.

## 1. Gesamteindruck (Pflicht)
- Stimmung: **modern, technisch, ruhig** – dicht und gut lesbar wie Linear, Vercel-Dashboard oder GitHub
- Farbwelt aus dem Logo (`docs/design/ui/fuchsLogo.png`): Nachtgrün mit Limetten- und Türkis-Akzenten
- Nicht gewollt: Glow-, Neon- und Verlaufseffekte im Bedienbereich (das Logo darf leuchten, die Oberfläche nicht), verspielte Illustrationen, viele Schatten
- **Dunkles Theme ist Standard**, helles Theme per Umschalter im Kopfbereich; ohne gespeicherte Wahl gilt die Systemeinstellung (`prefers-color-scheme`), sonst dunkel
- Verhältnis zum PDF: PDF und Mail behalten ihr blaues Newsletter-Design (`09-pdf-design.md`); gemeinsam sind Schrift (Inter), Icon-Stil (Lucide, Umriss) und die sechs Topic-Farben, damit ein Topic in App und PDF dieselbe Farbe hat

## 2. Farben (Pflicht)
Alle Text-Kombinationen geprüft auf mindestens WCAG AA (4,5:1, Bedienelement-Ränder 3:1); Werte in Klammern sind das Kontrastverhältnis.

| Token | Verwendung | Dunkel | Hell |
|---|---|---|---|
| `color.background` | Seitenhintergrund | `#0b1712` | `#f6faf8` |
| `color.surface` | Karten, Tabellen, Dialoge | `#112a20` | `#ffffff` |
| `color.chrome` | Kopfbereich, Seitenleiste | `#07110d` | `#ffffff` |
| `color.border` | Trennlinien, Kartenränder (dekorativ) | `#1f4436` | `#d5e6df` |
| `color.borderInput` | Ränder von Eingabefeldern (3:1) | `#3d6b59` (3,0) | `#6f8f82` (3,5) |
| `color.text` | Fließtext, Überschriften | `#dcefe6` (12,7 auf surface) | `#10251f` (16,1) |
| `color.textMuted` | Nebentext, Labels, Zeitstempel | `#9fbfb2` (7,7) | `#4b635b` (6,5) |
| `color.primary` | Hauptaktion, aktive Navigation, Links, Fokusring | `#84cc16` | `#4d7c0f` |
| `color.onPrimary` | Text auf `primary` | `#0b1f05` (8,8) | `#ffffff` (5,0) |
| `color.primaryText` | Links und Akzenttext | `#a3e635` (12,2) | `#3f6212` (7,1) |
| `color.navActive` / `color.navActiveText` | aktiver Menüpunkt, gewählter Umschalter | `#173a2e` / `#d9f99d` (10,7) | `#ecfccb` / `#3f6212` (6,5) |
| `color.secondary` | Nebenaktionen (Umriss-Buttons), Info-Akzente | `#2dd4bf` (8,2) | `#0f766e` (5,5) |
| `color.success` (bg / text) | Status "Fertig", Erfolgsmeldungen | `#14532d` / `#bbf7d0` (7,5) | `#dcfce7` / `#166534` (6,5) |
| `color.warning` (bg / text) | Budget-Warnschwelle, Status "Budget erschöpft" und "Abgebrochen" | `#713f12` / `#fde68a` (7,0) | `#fef3c7` / `#92400e` (6,4) |
| `color.error` (bg / text) | Status "Fehler", Fehlermeldungen | `#7f1d1d` / `#fecaca` (6,9) | `#fee2e2` / `#991b1b` (6,8) |
| `color.info` (bg / text) | Status "Läuft", Hinweise | `#1e3a8a` / `#bfdbfe` (7,3) | `#dbeafe` / `#1e40af` (7,2) |

Topic-Farben (`color.topic.1` – `color.topic.6`, Reihenfolge wie im PDF: Blau, Grün, Lila, Orange, Rot, Türkis):

| Token | Dunkel (Akzent und Text) | Hell (Akzent, nur Balken/Rand) | Hell (Text) |
|---|---|---|---|
| `color.topic.1` | `#60a5fa` | `#3b82f6` | `#1d4ed8` |
| `color.topic.2` | `#4ade80` | `#22c55e` | `#15803d` |
| `color.topic.3` | `#c084fc` | `#a855f7` | `#7e22ce` |
| `color.topic.4` | `#fb923c` | `#f97316` | `#c2410c` |
| `color.topic.5` | `#f87171` | `#ef4444` | `#b91c1c` |
| `color.topic.6` | `#2dd4bf` | `#14b8a6` | `#0f766e` |

Im hellen Theme erreichen die Akzentfarben gegen Weiß keine 4,5:1; dort sind sie nur Farbbalken, Ränder oder Punkte, Text in Topic-Farbe nutzt die Spalte "Hell (Text)".

## 3. Typografie
| Token | Wert |
|---|---|
| Schriftart | **Inter** (OFL, liegt schon für das PDF im Repo), lokal eingebunden, keine externen Webfonts; Schnitte 400, 500, 600 |
| Grundgröße | 14 px, Zeilenhöhe 1,5; Tabellen 13 px |
| Überschriften H1/H2/H3 | 24 / 18 / 15 px, Schnitt 600, H1 nur einmal je Seite (Seitentitel) |
| Monospace (Cron, Modell-IDs, Prozess-IDs, Kosten in Tabellen) | **JetBrains Mono** (OFL), lokal eingebunden, 13 px; Zahlen in Tabellen sonst mit `tabular-nums` |

## 4. Form und Abstände
- Eckenradius: 8 px für Buttons, Eingabefelder und Karten, 12 px für Dialoge, 6 px für Badges
- Abstandsraster: 4 px (Tailwind-Standard), Karten-Innenabstand 16 px, Abstand zwischen Karten 12–16 px
- Schatten: keine auf Karten (Rand statt Schatten); dezenter Schatten nur für schwebende Ebenen (Dialoge, Menüs, Toasts)
- Icons: **Lucide** (`lucide-react`, Umriss-Stil wie im PDF), 16 px im Text und in Tabellen, 18–20 px in der Navigation
- Fokus: sichtbarer Ring 2 px in `color.primary` mit 2 px Abstand, bei allen Bedienelementen
- Bewegung: kurze Übergänge (150 ms) für Hover und Aufklappen; mit `prefers-reduced-motion` keine Animationen

## 5. Layout (Pflicht)
Skizze: Seitenleiste links, Kopfbereich oben, Inhalt rechts daneben.

- **Kopfbereich** (Höhe 80 px, Farbe `color.chrome`, unten Rand `color.border`), drei Spalten:
  - links: Knopf zum Ein- und Ausklappen der Seitenleiste, Name der aktuellen Seite
  - Mitte: **das ganze Logo** (`fuchsLogo.png`, für die Auslieferung als WebP verkleinert, ca. 120 × 80 px), Klick führt zum Dashboard
  - rechts: Theme-Umschalter (Mond / Sonne), Sprachumschalter (DE / EN), Benutzername mit Rolle, **Anmelden** bzw. **Abmelden**
- **Seitenleiste links** (240 px, einklappbar auf 64 px nur Icons, Farbe `color.chrome`), Gruppen:
  - Dashboard, Topics, Läufe, Kosten
  - "Einstellungen": Zeitpläne, Anbieter und Modelle, Empfänger
  - "Betrieb" (nur ADMIN): **Prozesse** mit Icon für externen Link, öffnet das CIB-seven-Cockpit unter `/bpm` in einem neuen Tab (Roadmap-Schritt 25)
  - unten klein: Version und Commit des Frontends (beim Build eingesetzt; die API liefert ihre Version bisher nicht öffentlich)
- **Inhaltsbreite:** höchstens 1280 px, links bündig neben der Seitenleiste; Tabellen dürfen die volle Breite nutzen
- **Mobil nutzbar:** ja, für Ansehen von Läufen und Kosten; Konfiguration ist für den Desktop gedacht, bleibt mobil aber bedienbar
  - unter 768 px: Seitenleiste wird zur Schublade hinter dem Menü-Knopf, Logo 48 px hoch, Theme, Sprache und Abmelden wandern in ein Benutzermenü rechts
- **Nicht angemeldet:** Startseite mit großem Logo, kurzem Satz zur App und Knopf **Anmelden** (Weiterleitung zu Keycloak); im Kopfbereich steht dann "Anmelden" statt "Abmelden"

## 6. Komponenten
| Komponente | Festlegung |
|---|---|
| Tabellen/Listen | Zeilen statt Karten, kompakte Dichte (Zeilenhöhe 40 px), Kopfzeile in `color.textMuted`, Zeile beim Überfahren leicht hervorgehoben, Sortierung und Filter oben; mobil als gestapelte Zeilen |
| Formulare | eine Spalte, Labels oben, Hilfetext darunter, Feldfehler direkt am Feld (aus Problem Details); Aktionen unten rechts: Hauptaktion `primary`, "Abbrechen" als Umriss-Button |
| Status-Anzeige von Läufen | Badge mit Farbe **und** Text je `RunStatus`: Läuft (`RUNNING`, info), Fertig (`COMPLETED`, success), Keine News (`NO_NEWS`, neutral: `color.surface` mit Rand), Fehler (`FAILED`, error), Budget erschöpft (`SKIPPED_BUDGET`, warning), Abgebrochen (`CANCELLED`, warning) |
| Drag & Drop der Modell-Reihenfolge | zunächst ohne: Reihenfolge mit Pfeil-Knöpfen hoch/runter (per Tastatur bedienbar); Drag & Drop nur, falls das nicht reicht und nach Rückfrage (neue Dependency) |
| Dialoge | zentriert, 12 px Radius, Bestätigung bei Deaktivieren, Löschen und "Jetzt ausführen"; zerstörende Aktion als roter Button |
| Benachrichtigungen (Erfolg/Fehler) | Toasts unten rechts, verschwinden nach 5 s, Fehler bleiben bis zum Schließen |
| Leerzustände | Icon + kurzer Text + Aktion (z. B. "Noch keine Topics" + "Topic anlegen") |
| Ladezustände | Skelett-Zeilen statt Spinner in Tabellen und Karten |
| Budget | Fortschrittsbalken in `color.primary`, ab der Warnschwelle `color.warning`, bei 100 % `color.error`; zusätzlich Hinweisleiste oben, wenn die Warnschwelle erreicht ist |

## 7. Seiten im Detail
- **Dashboard:** oben drei Kennzahlen-Karten (Kosten des Monats mit Budget-Balken, nächster Lauf, offene Fehler), darunter "Letzte Läufe" als Tabelle mit Status-Badges, Knopf "Jetzt ausführen" (ADMIN)
- **Topics:** Tabelle mit Farbpunkt des Topics, Name, Zeitplan, Modellen, aktiv/inaktiv; Formular einspaltig in Abschnitten (Allgemein, Zeitplan, Recherche-Modelle, Aggregator, Empfänger); geschätzte Kosten pro Lauf rechts neben dem Formular bzw. mobil darunter
- **Zeitpläne:** Tabelle; Formular mit Cron in Monospace, Zeitzone, Vorschau der nächsten 5 Ausführungen
- **Anbieter und Modelle:** Anbieter als Zeilen mit Schalter aktiv/inaktiv und max. parallelen Aufrufen; Modelle als Tabelle (Modell-ID in Monospace, Fähigkeiten als kleine Badges, Preise rechtsbündig)
- **Empfänger:** Tabelle, anlegen per Dialog, deaktivieren mit Bestätigung
- **Läufe:** Liste mit Filtern (Topic, Status, Zeitraum); Detail mit Kopf (Status, Dauer, Kosten), Tabs: Ergebnis je Modell, Meldungen mit Prüfstatus, PDF-Vorschau, Mail-Vorschau, Technik (Tokens, Prompt-Version, Prozess-ID in Monospace)
- **Prozesse (Engine-UI):** keine eigene Seite, Menüpunkt öffnet das CIB-seven-Cockpit in neuem Tab

Referenzbilder zu einzelnen Seiten kommen bei Bedarf nach `docs/design/ui/` (z. B. `dashboard.png`).

## 8. Texte und Ton
- **Sprachen: Deutsch (Standard) und Englisch**, Umschalter im Kopfbereich, Wahl im Browser gespeichert; ohne Wahl die Browsersprache, wenn Deutsch oder Englisch, sonst Deutsch
- Alle UI-Texte aus Übersetzungsdateien (`frontend/src/i18n/de.json`, `en.json`), keine Texte fest im Code; Fehlermeldungen aus Problem Details übersetzt das Frontend anhand des Fehlertyps, der Text der API ist nur Rückfall
- Anrede: **du** (Englisch: "you"), Tonfall sachlich und kurz; Buttons mit Verb vorne ("Topic anlegen", "Jetzt ausführen")
- Datumsformat: Deutsch `dd.MM.yyyy HH:mm`, Englisch `yyyy-MM-dd HH:mm`, Zeitzone `Europe/Berlin` angezeigt; Beträge in US-Dollar mit 2 Nachkommastellen (Tabellen bis 4)

## 9. Barrierefreiheit
- Tastaturbedienung, sichtbarer Fokus, Labels an allen Feldern
- Kontraste WCAG AA in beiden Themes (Werte in Abschnitt 2)
- Farbe nie als einziges Unterscheidungsmerkmal (Status immer auch als Text, Topic-Farbe zusätzlich zum Namen)
- `lang`-Attribut folgt der gewählten Sprache; Logo mit Alternativtext "AI News Digest"
