package io.github.laurenciusmd.ruderapp;

import java.util.Locale;

final class Texte {
    static final String KEINE_DATEN = "keine Daten";

    private Texte() {}

    static String zahl(Integer wert) {
        return wert == null ? KEINE_DATEN : String.format(Locale.GERMANY, "%,d", wert);
    }

    static String zeit(Integer sekunden) {
        if (sekunden == null) return KEINE_DATEN;
        int h = sekunden / 3600, m = sekunden % 3600 / 60, s = sekunden % 60;
        return h > 0 ? String.format(Locale.GERMANY, "%d:%02d:%02d", h, m, s)
                : String.format(Locale.GERMANY, "%d:%02d", m, s);
    }
}
