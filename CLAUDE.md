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
- `tablet-app/`: native Android-App (Java, ohne Zusatzbibliotheken), bekommt ihre Werte über WLAN vom ESP32 am Rudergerät. Bluetooth ist entfernt, weil der Monitor abgesteckt ist.
  - `Sensor`: findet den ESP32 über den Dienst `_rudersensor._tcp` und liest dessen Impulse. `Zugerkennung` macht daraus Züge, Zeit, geschätzte Meter und die Lage des Griffs fürs Bild. Abgeglichen auf 6 Meter für einen mittleren Zug der Aufnahme, wie beim Monitor. `Einheit` summiert.
  - `Aktualisierung`: neue Versionen über Funk. Veröffentlichen: `versionCode` und `versionName` erhöhen, dann `werkzeuge/ausrollen.sh`. Die APK liegt auf dem ESP32 (`/app.txt`, `/app.apk`), die Startseite bietet sie an. Erste Installation über Funk laut Nutzer erfolgreich. Immer mit demselben Debug-Schlüssel dieses Macs bauen, sonst lehnt Android ab.
  - Ohne Rudergerät testen: `werkzeuge/abspielen.py` spielt eine echte Aufnahme in Echtzeit ab
  - `Ablauf`: Start, Rudern, Auswertung. `Speicher` legt jede Einheit ab 60 Sekunden als Zeile in `einheiten.txt` im App-Ordner ab. Deinstallieren löscht den Verlauf.
  - `Trainingsplan` und `Fortschritt`: feste Regeln für Plan, Punkte, Level, Serie und Abzeichen, alles aus dem Verlauf berechnet
  - `Strecke`, `Landschaft`, `Wahrzeichen`, `Tiere`: die Elbe von Schönebeck bis zur Kanalbrücke, 29,6 km im Maßstab 1:1. Verlauf, Ufer, Häuser, Bäume und Orte der Bauwerke stammen aus OpenStreetMap, die Modelle sind frei nachgebaut. Tiere erscheinen zufällig.
  - `Etappen`: Ziele an der Strecke. Der Ort ergibt sich aus allen je geruderten Metern, nach der Kanalbrücke beginnt die nächste Fahrt in Schönebeck.
  - `werkzeuge/elbe.py` erzeugt `elbe.bin` und `ziele.txt` neu. Die Daten stehen unter ODbL 1.0, der Hinweis "© OpenStreetMap-Mitwirkende" auf der Startseite muss bleiben.
  - Simulation zum Testen, ohne Einfluss auf den echten Verlauf: `adb shell am start -S -n io.github.laurenciusmd.ruderapp/.AnzeigeActivity --ez simulation true`
  - `SzeneView`, `Landschaft`, `Boot`, `Shader`: animierte Ruderszene mit OpenGL ES 3
  - `Fahrt`: gleichmäßige Bewegung aus einem Messwert pro Sekunde, nur fürs Bild. Die Zahlen kommen unverändert vom Gerät.
  - Bildrate steht alle zehn Sekunden im Protokoll: `adb logcat -s RuderSzene`
- `esp-sensor/`: Messsoftware für den ESP32-S3, aufgespielt und am Rudergerät erprobt. Schickt jedes Schließen der Schalter an GPIO 4 und 5 entprellt über TCP 3333 (`Z,Schalter,Mikrosekunden`). Jede einzelne Flanke zeichnet er nur nach `aufnahme an` auf. Live-Seite, `/daten.csv` und Aktualisierung (`/update`) im Heimnetz, WLAN-Einrichtung über das eigene Netz "Ruder-Sensor". Passwörter in `src/geheim.h` (nicht im Repo, Vorlage `geheim.beispiel.h`). WLAN und Aktualisierung über Funk erprobt. Befehle über USB: `status`, `1 hoch`, `1 test`, `ausgeben`, `loeschen`.
  - Bauen: `uvx platformio run` in `esp-sensor/`. Die alte Drucker-Software ist gesichert, Ort in `CLAUDE.local.md`. Die Sicherung enthält vermutlich das WLAN-Passwort und gehört nicht ins Repo.
- `tests/`: Tests und eine echte Aufnahme in `tests/daten/`
- Die übrigen Dateien im Hauptordner gehören zum alten Projekt "Claude Assistant". Nicht ändern oder löschen, ohne zu fragen.

## Gesicherte Erkenntnisse (Aufnahme vom 29.12.2026)

- Der Monitor sendet jede Sekunde einen Datensatz, ohne Lesefehler. Kanal 0xFFF1 blieb still.
- In 15 gemessenen Datensätzen mit Schlägen galt: genau 6 Meter pro Schlag, Watt etwa 3,18 mal Schlagzahl, Tempo nur als Durchschnitt seit dem Start. Zugkraft war nicht zu erkennen.
- Noch offen: der Vergleich lockerer und kräftiger Schläge. Bis dahin ist "misst keine Kraft" eine starke Vermutung.
- Etwa zwei Minuten nach dem letzten Schlag war der Monitor weg und setzte danach alle Zähler auf null. Eine Einheit muss deshalb über mehrere Abschnitte summiert werden.
- Der erste Datensatz nach dem Verbinden kann null Schläge bei positiver Schlagzahl enthalten. Er darf keine neue Einheit auslösen.

## Nächste Schritte

1. **Tablet prüfen:** erledigt. Samsung SM-T815, LineageOS 20 (Android 13), 1536 x 2048 Pixel, kein Chrome, WebView 125.
2. **Tablet-Anzeige:** native App statt Webseite, für Hoch- und Querformat. Ruderszene, Schlagzahl, Zeit, Schläge und Distanz sind fertig. Das Tablet soll nur noch dafür dienen, YouTube läuft getrennt auf dem Fernseher. Die Werte kommen vom ESP32. Beim Rudern erprobt, 10 von 10 Zügen gezählt. Offen: Bild und Wärme über eine ganze Einheit. Dunkler Verlauf hinter den Werten, Inhalt leicht verschieben und in Pausen abdunkeln (AMOLED). Läuft sie über Home Assistant, dann nur mit Anmeldung oder nur aus dem Heimnetz, da es auch von außen erreichbar ist.
3. **Einheiten speichern:** speichert die App auf dem Tablet. Offen: Übertragung nach Home Assistant, Verlauf mit Wasserstand.
4. **ESP32 am Sensorkabel:**
   - Angeschlossen und erprobt: zwei zweipolige Stecker aus dem Tank, schwarz-weiß an GPIO 4 und 5, schwarz an GND, Modus `hoch`. Der Monitor ist dabei abgesteckt und zählt nicht mit.
   - Aufnahme mit 10 Zügen in `esp-sensor/test/daten/zehn_zuege.csv`: genau 10 Züge und 10 Rückwege erkannt. Zwei Schalter leicht versetzt, je Umdrehung zwei Impulse pro Schalter, Reihenfolge A B beim Ziehen, B A beim Zurückrollen. Etwa 4 Umdrehungen je Zug.
   - Die Welle dreht mit dem Zug vor und zurück, die Schalter sitzen also vermutlich an der Griffwelle und nicht am Wasserrad. Messbar sind Zugtempo, Zugdauer und Rückwegdauer, nicht die Wasserbewegung.
   - Die Kontakte prellen unter 0,1 ms. Pegelwechsel mit weniger als 1 ms Abstand zusammenfassen, bei 3 ms gehen echte Impulse verloren.
   - Auswertung: `python3 -I esp-sensor/test/daten/zug.py DATEI`
   - Vor einem Anschluss parallel zum Monitor erst dessen Spannung messen, ESP32-Eingänge vertragen nur 3,3 V.
   - Vorbild: https://github.com/Abasz/ESPRowingMonitor (Lizenz vor Übernahme prüfen)
5. **Geführte Workouts:** Technik, Ausdauer und Intervalle sind eingebaut. Offen: 2.000-Meter-Test
6. **Trainingsplan:** eingebaut, acht Wochen von 10 auf 20 Minuten, danach Erhaltung. Er zählt erledigte Einheiten statt Kalendertage, nach mehr als 14 Tagen Pause geht er drei Einheiten zurück.
7. **Gamification:** Punkte, Level, Wochenserie, Abzeichen und Ziele an der Elbe sind eingebaut. Ruhetage unterbrechen keine Serie. Offen: Geisterboot
8. **Videostrecken und Export:** TCX für Strava zum Hochladen von Hand. Pulsgurt später.

## Regeln

- Nach jedem Schritt anhalten, genau sagen, was zu testen ist, und das Ergebnis abwarten.
- Vor Änderungen an Home Assistant ein Backup anbieten, vor jedem Neustart fragen.
- Keine Messwerte erfinden. Fehlt einer, zeigt die App "keine Daten". Meter, Watt und Kalorien sind Schätzwerte.
- Die Integration schreibt nichts ans Rudergerät.
- Auf dem Zweig `ruder-app` arbeiten. `main` wird vom Marketplace (HACS) installiert, deshalb nur nach Rücksprache übernehmen und dabei die Version in `manifest.json` erhöhen.

## Tests

Python 3.14 nötig:

```bash
uv venv -p 3.14 .venv
uv pip install -p .venv -r requirements-test.txt
.venv/bin/python -m pytest -q
```

Tablet-App (JDK 17 und Android SDK 34 nötig, Pfad zum SDK in `tablet-app/local.properties`):

```bash
cd tablet-app
./gradlew testDebugUnitTest assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
