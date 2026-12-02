# ADR-007: Claude als erster Anbieter und Aggregator, Copilot später prüfen

- **Status:** Angenommen (Aggregator-Wahl als Annahme, bis ich sie bestätige), ergänzt durch Nachtrag 2026-12-02 (kein zweiter Anbieter)
- **Datum:** 2026-11-23

## Kontext
Vorhandene Zugänge: Anthropic (Claude) und Microsoft Copilot. Die App braucht API-Zugriff mit Web-Suche, der aus einem zeitgesteuerten Backend-Prozess heraus funktioniert.

## Entscheidung
- Anthropic ist der erste und vorerst einzige angebundene Anbieter, für Recherche und Aggregation
- Für mehr Vielfalt in der Recherche können mehrere Claude-Modelle parallel laufen (das Datenmodell erlaubt mehrere Modelle eines Anbieters)
- Microsoft Copilot wird nicht im ersten Schritt angebunden

## Begründung zu Copilot
- Das normale Copilot-Chat-Angebot hat keine API für eigene Anwendungen
- Es gibt die Microsoft 365 Copilot Chat API mit Web-Grounding; sie ist nach Microsofts Angaben in Preview (Beta), braucht eine Microsoft-365-Copilot-Lizenz in einem Entra-Mandanten und unterstützt keine persönlichen Microsoft-Konten und keine reinen Anwendungsberechtigungen, sondern nur Aufrufe im Namen eines angemeldeten Benutzers
- Für einen Prozess, der ohne Benutzer nach Zeitplan läuft, ist das schwierig; außerdem lässt sich dort kein Modell wählen
- Wenn die Lizenz von einem Arbeitgeber stammt, ist vorher zu klären, ob die private Nutzung erlaubt ist

## Konsequenzen
- Der Konsens in der Infografik (mehrere Modelle melden dasselbe) ist mit nur einem Anbieter weniger aussagekräftig; weitere Anbieter (z. B. OpenAI, Gemini) bleiben über `NewsProvider` jederzeit ergänzbar
- Copilot stand als offener Punkt 4 in `../offene-punkte.md` (entschieden, Nachtrag unten)

## Nachtrag 2026-12-02 (Schritt 13b): kein zweiter Anbieter
Offener Punkt 4 ist entschieden: Die App ist ein Proof of Concept, ein zweites Modell desselben Anbieters reicht.

- Schritt 13b entfällt; Anthropic bleibt der einzige Anbieter. Die Vielfalt in der Recherche kommt aus zwei Claude-Modellen, die parallel laufen (Sonnet und Haiku, Schritt 13a)
- Keine neue Dependency, kein weiterer API-Key
- Copilot, OpenAI, Azure OpenAI und Gemini sind nicht abgelehnt, nur zurückgestellt; die Abstraktion `NewsProvider` und die Semaphore pro Anbieter bleiben, ein Anbieter lässt sich später ergänzen (Roadmap "Später")
