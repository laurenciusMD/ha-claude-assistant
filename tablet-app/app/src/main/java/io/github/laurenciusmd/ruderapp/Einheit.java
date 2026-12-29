package io.github.laurenciusmd.ruderapp;

/**
 * Summiert eine Trainingseinheit. Der Monitor schaltet sich nach etwa zwei Minuten ohne Schlag ab
 * und zählt danach wieder ab null, die Einheit läuft trotzdem weiter.
 */
final class Einheit {
    private static final int SCHLAEGE = 0, METER = 1, SEKUNDEN = 2;
    /** Zählerstand des Monitors und Summe der Einheit. null = noch nie empfangen. */
    private final Integer[] stand = new Integer[3];
    private final Integer[] summe = new Integer[3];
    private Integer schlagzahl;

    void melde(Ruderdaten d) {
        if (d.schlagzahl != null) schlagzahl = d.schlagzahl;
        // Direkt nach dem Verbinden kommen null Schläge bei positiver Schlagzahl. Diese Nullen sind falsch.
        if (d.schlaege != null && d.schlaege == 0 && d.schlagzahl != null && d.schlagzahl > 0) return;

        Integer[] neu = {d.schlaege, d.meter, d.sekunden};
        boolean abNull = false;
        for (int i = 0; i < 3; i++) abNull |= neu[i] != null && stand[i] != null && neu[i] < stand[i];
        if (abNull) for (int i = 0; i < 3; i++) if (stand[i] != null) stand[i] = 0;

        for (int i = 0; i < 3; i++) {
            if (neu[i] == null) continue;
            summe[i] = (summe[i] == null ? 0 : summe[i]) + neu[i] - (stand[i] == null ? 0 : stand[i]);
            stand[i] = neu[i];
        }
    }

    /** Schließt die Einheit ab. Der Monitor zählt weiter, die nächste Einheit beginnt trotzdem bei null. */
    void beende() {
        for (int i = 0; i < 3; i++) if (summe[i] != null) summe[i] = 0;
    }

    /** Ohne Verbindung gibt es keine Schlagzahl, die Summen der Einheit bleiben gültig. */
    Messwerte werte(Messwerte.Status status) {
        if (status != Messwerte.Status.VERBUNDEN) schlagzahl = null;
        return new Messwerte(status, schlagzahl, summe[SCHLAEGE], summe[METER], summe[SEKUNDEN]);
    }
}
