package io.github.laurenciusmd.ruderapp;

import java.util.ArrayList;
import java.util.List;

/**
 * Acht Wochen Aufbau mit je drei Einheiten, danach Erhaltung.
 * Der Plan zählt erledigte Einheiten, keine Kalendertage: Wer aussetzt, verpasst nichts.
 */
final class Trainingsplan {
    static final int PRO_WOCHE = 3;
    /** Minuten je Einheit. Die fünfte Woche ist absichtlich leichter. */
    private static final int[] MINUTEN = {10, 10, 12, 15, 12, 15, 18, 20};
    static final int EINHEITEN = MINUTEN.length * PRO_WOCHE;

    /** Teil einer Einheit mit Zielbereich für die Schlagzahl. */
    static final class Abschnitt {
        final String name;
        final int sekunden, von, bis;

        Abschnitt(String name, int sekunden, int von, int bis) {
            this.name = name;
            this.sekunden = sekunden;
            this.von = von;
            this.bis = bis;
        }
    }

    final String name;
    final String hinweis;
    final List<Abschnitt> abschnitte = new ArrayList<>();

    private Trainingsplan(String name, String hinweis) {
        this.name = name;
        this.hinweis = hinweis;
    }

    /** @param stelle Zahl der schon erledigten Einheiten */
    static Trainingsplan einheit(int stelle) {
        int minuten = MINUTEN[Math.min(stelle / PRO_WOCHE, MINUTEN.length - 1)], haupt = (minuten - 3) * 60;
        Trainingsplan p;
        switch (stelle % PRO_WOCHE) {
            case 0:
                p = new Trainingsplan("Technik", "Erst die Beine, dann der Rücken, zuletzt die Arme. Zurück geht es in umgekehrter Reihenfolge.");
                p.abschnitte.add(new Abschnitt("Einrudern", 120, 16, 20));
                p.abschnitte.add(new Abschnitt("Lange, ruhige Züge", haupt, 18, 21));
                break;
            case 1:
                p = new Trainingsplan("Ausdauer", "Gleichmäßig und locker. Du solltest dabei noch in ganzen Sätzen sprechen können.");
                p.abschnitte.add(new Abschnitt("Einrudern", 120, 16, 20));
                p.abschnitte.add(new Abschnitt("Locker durchrudern", haupt, 20, 23));
                break;
            default:
                p = new Trainingsplan("Intervalle", "Eine Minute zügig, eine Minute ruhig. Auch die zügigen Züge bleiben sauber.");
                p.abschnitte.add(new Abschnitt("Einrudern", 120, 16, 20));
                for (int rest = haupt, i = 0; rest > 0; rest -= 60, i++) {
                    p.abschnitte.add(i % 2 == 0 ? new Abschnitt("Zügig", 60, 24, 27) : new Abschnitt("Ruhig", 60, 17, 21));
                }
        }
        p.abschnitte.add(new Abschnitt("Ausrudern", 60, 16, 20));
        return p;
    }

    int sekunden() {
        int s = 0;
        for (Abschnitt a : abschnitte) s += a.sekunden;
        return s;
    }

    /** Nummer des Abschnitts zur geruderten Zeit, -1 nach dem Ende. */
    int nummer(int zeit) {
        for (int i = 0, ende = 0; i < abschnitte.size(); i++) {
            ende += abschnitte.get(i).sekunden;
            if (zeit < ende) return i;
        }
        return -1;
    }

    int beginn(int nummer) {
        int s = 0;
        for (int i = 0; i < nummer; i++) s += abschnitte.get(i).sekunden;
        return s;
    }
}
