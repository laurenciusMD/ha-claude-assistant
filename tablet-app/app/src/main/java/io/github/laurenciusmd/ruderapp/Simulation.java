package io.github.laurenciusmd.ruderapp;

/**
 * Erfundene Ruderdaten zum Testen der Anzeige.
 * Ablauf: 90 s rudern, 75 s Pause, 60 s rudern, 15 s Monitor aus, dann von vorn.
 * Wie beim V-W2 zählt jeder Schlag sechs Meter und die Zeit steht in der Pause.
 */
final class Simulation {
    static final int DAUER = 240;

    private Simulation() {}

    /** @param vorlauf bereits geruderte Sekunden, um lange Werte zu prüfen */
    static Messwerte stand(int sekunde, int vorlauf) {
        int t = sekunde % DAUER;
        if (t >= 225) return Messwerte.ohneDaten();
        boolean pause = t >= 90 && t < 165;
        int zeit = vorlauf + (t < 90 ? t : pause ? 90 : t - 75);
        double summe = 0;
        for (int s = 0; s < zeit; s++) summe += rate(s);
        int schlaege = (int) (summe / 60);
        return new Messwerte(Messwerte.Status.VERBUNDEN, pause ? 0 : rate(zeit), schlaege, schlaege * 6, zeit);
    }

    /** Schickt den simulierten Stand durch dieselbe Summierung wie echte Daten. */
    static Messwerte melde(Einheit einheit, int sekunde, int vorlauf) {
        Messwerte w = stand(sekunde, vorlauf);
        if (w.status == Messwerte.Status.VERBUNDEN) einheit.melde(new Ruderdaten(w.schlagzahl, w.schlaege, w.meter, w.sekunden));
        return einheit.werte(w.status);
    }

    /** Anstieg von 18 auf 24, danach leichtes Schwanken. */
    private static int rate(int zeit) {
        return (int) Math.round(Math.min(24, 18 + zeit / 5.0) + 2 * Math.sin(zeit / 7.0));
    }
}
