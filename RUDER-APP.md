# Ruder-App

Integration für Home Assistant, die ein Rudergerät mit dem Bluetooth-Standard FTMS ausliest. Entwickelt für das FYSIQ V-W2.

**Stand:** Version 0.1.0 ist ein Test der Datenverbindung. Am echten Gerät ist sie noch nicht erprobt.

## Funktionen

- Findet Rudergeräte, deren Bluetooth-Name mit `ROWER` beginnt, auch über einen Bluetooth-Proxy
- Schalter "Verbindung" zum Verbinden und Trennen
- Sensoren für Schlagzahl, Schläge, Distanz, Tempo, Leistung, Energie und Trainingszeit
- Trennt sich nach zehn Minuten ohne Ruderschlag
- Rohdaten in der Diagnose-Datei, sie gehen bei einem Neustart verloren

Die Integration liest nur mit und steuert das Gerät nicht. Fehlende Werte bleiben leer.

## Tests

Mit installiertem `pytest-homeassistant-custom-component` und den Paketen der Bluetooth-Integration: `pytest`
