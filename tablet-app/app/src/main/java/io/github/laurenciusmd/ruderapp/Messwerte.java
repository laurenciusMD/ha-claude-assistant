package io.github.laurenciusmd.ruderapp;

/** Stand der Einheit. null bedeutet "keine Daten". Die Meter sind aus dem Zugtempo geschätzt. */
final class Messwerte {
    enum Status {
        VERBUNDEN("Verbunden"),
        SUCHE("Suche den Ruder-Sensor im WLAN");

        final String text;

        Status(String text) {
            this.text = text;
        }
    }

    final Status status;
    final Integer schlagzahl;
    final Integer schlaege;
    final Integer meter;
    final Integer sekunden;

    Messwerte(Status status, Integer schlagzahl, Integer schlaege, Integer meter, Integer sekunden) {
        this.status = status;
        this.schlagzahl = schlagzahl;
        this.schlaege = schlaege;
        this.meter = meter;
        this.sekunden = sekunden;
    }

    static Messwerte ohneDaten() {
        return new Messwerte(Status.SUCHE, null, null, null, null);
    }
}
