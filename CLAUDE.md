# Ruder-App

Trainings-App für das Wasser-Rudergerät FYSIQ V-W2. Du schreibst den Code, der Nutzer testet am Gerät. Antworte auf Deutsch, erkläre Handgriffe ohne Vorwissen und verwende keine Gedankenstriche.

Dieses Repo ist **öffentlich**. IP-Adressen, Bluetooth-Adressen, Tokens und Passwörter gehören nie hinein. Private Angaben stehen in `CLAUDE.local.md`, die Datei ist von Git ausgeschlossen.

## Ziel

Fitness aufbauen und halten. Das Tablet am Rudergerät zeigt die Trainingswerte, der Fernseher bleibt frei für YouTube und Videostrecken.

## Aufbau

- `custom_components/ruder_app/`: Integration für Home Assistant, Version 0.1.0, installiert und am Gerät erprobt
  - `parser.py`: wertet FTMS-Daten (0x2AD1) aus, ohne Abhängigkeit von Home Assistant
  - `client.py`: Verbindung über Bluetooth-Proxys, Neuverbindung, Trennung nach zehn Minuten ohne Schlag
  - `diagnostics.py`: gibt die Rohdaten aus, sie gehen bei einem Neustart verloren
- `tests/`: Tests und eine echte Aufnahme in `tests/daten/`
- Die übrigen Dateien im Hauptordner gehören zum alten Projekt "Claude Assistant". Nicht ändern oder löschen, ohne zu fragen.

## Gesicherte Erkenntnisse (Aufnahme vom 29.12.2026)

- Der Monitor sendet jede Sekunde einen Datensatz, ohne Lesefehler. Kanal 0xFFF1 blieb still.
- In 15 gemessenen Datensätzen mit Schlägen galt: genau 6 Meter pro Schlag, Watt etwa 3,18 mal Schlagzahl, Tempo nur als Durchschnitt seit dem Start. Zugkraft war nicht zu erkennen.
- Noch offen: der Vergleich lockerer und kräftiger Schläge. Bis dahin ist "misst keine Kraft" eine starke Vermutung.
- Etwa zwei Minuten nach dem letzten Schlag war der Monitor weg und setzte danach alle Zähler auf null. Eine Einheit muss deshalb über mehrere Abschnitte summiert werden.
- Der erste Datensatz nach dem Verbinden kann null Schläge bei positiver Schlagzahl enthalten. Er darf keine neue Einheit auslösen.

## Nächste Schritte

1. **Tablet prüfen:** Modell, Android-Version, Auflösung und Chrome-Version per `adb` auslesen. Vermutet wird ein Samsung SM-T815, nur über den Router erkannt.
2. **Tablet-Anzeige:** schlanke Webseite aus der Integration mit Schlagzahl, Zeit, Schlägen und Distanz. Muss auf altem Chrome laufen. Schwarzer Grund, Inhalt leicht verschieben und in Pausen abdunkeln (AMOLED). Zugriff nur mit Anmeldung oder nur aus dem Heimnetz, da Home Assistant auch von außen erreichbar ist.
3. **Einheiten speichern:** Aufzeichnung in Home Assistant, Verlauf mit Wasserstand.
4. **ESP32 am Sensorkabel:**
   - Erst Zahl der Drähte, Durchgang und Spannung messen lassen. Vorher nichts anschließen, ESP32-Eingänge vertragen nur 3,3 V.
   - Zeitpunkt jedes Impulses aufzeichnen, zunächst parallel zum Monitor.
   - Kommt nur ein Impuls pro Schlag an, braucht es einen Hall-Sensor am Wasserrad.
   - Vorbild: https://github.com/Abasz/ESPRowingMonitor (Lizenz vor Übernahme prüfen)
5. **Geführte Workouts:** Technik, lockere Ausdauer, Intervalle, 2.000-Meter-Test
6. **Trainingsplan:** acht Wochen Aufbau, danach Erhaltung, Anpassung nach festen, sichtbaren Regeln
7. **Gamification:** Punkte, Level, Wochenserien, Geisterboot. Geplante Ruhetage unterbrechen keine Serie.
8. **Videostrecken und Export:** TCX für Strava zum Hochladen von Hand. Pulsgurt später.

## Regeln

- Nach jedem Schritt anhalten, genau sagen, was zu testen ist, und das Ergebnis abwarten.
- Vor Änderungen an Home Assistant ein Backup anbieten, vor jedem Neustart fragen.
- Keine Messwerte erfinden. Fehlt einer, zeigt die App "keine Daten". Watt und Kalorien sind Schätzwerte.
- Die Integration schreibt nichts ans Rudergerät.
- Auf dem Zweig `ruder-app` arbeiten. `main` wird vom Marketplace (HACS) installiert, deshalb nur nach Rücksprache übernehmen und dabei die Version in `manifest.json` erhöhen.

## Tests

Python 3.14 nötig:

```bash
uv venv -p 3.14 .venv
uv pip install -p .venv -r requirements-test.txt
.venv/bin/python -m pytest -q
```
