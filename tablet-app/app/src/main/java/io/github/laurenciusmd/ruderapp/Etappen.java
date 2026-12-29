package io.github.laurenciusmd.ruderapp;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Ziele entlang der Elbe. Jeder geruderte Meter zählt, die Fahrt geht über beliebig viele Einheiten weiter. */
final class Etappen {
    static final Etappen LEER = new Etappen(new ArrayList<>());

    /** Etwas an der Strecke. Ohne Namen ist es nur Kulisse und kein Ziel. */
    static final class Ziel {
        final int stelle, hoch;
        final double ost, nord;
        final String art, name;

        Ziel(int stelle, double ost, double nord, String art, int hoch, String name) {
            this.stelle = stelle;
            this.ost = ost;
            this.nord = nord;
            this.art = art;
            this.hoch = hoch;
            this.name = name;
        }

        /** Große Ziele für viele Einheiten, auf der Karte beschriftet. */
        String kurz() {
            return name.equals("St. Jakobi") ? "Schönebeck" : art.equals("dom") ? "Dom" : art.equals("trog") ? "Kanalbrücke" : null;
        }
    }

    final List<Ziel> alle, ziele = new ArrayList<>();
    /** Meter einer ganzen Fahrt, danach beginnt die nächste wieder in Schönebeck. */
    final int laenge;

    Etappen(List<Ziel> alle) {
        this.alle = alle;
        for (Ziel z : alle) if (!z.name.isEmpty()) ziele.add(z);
        laenge = ziele.isEmpty() ? Integer.MAX_VALUE : ziele.get(ziele.size() - 1).stelle;
    }

    static Etappen lies(BufferedReader datei) throws IOException {
        List<Ziel> liste = new ArrayList<>();
        for (String zeile; (zeile = datei.readLine()) != null;) {
            if (zeile.startsWith("#") || zeile.isEmpty()) continue;
            String[] t = zeile.split(";", -1);
            liste.add(new Ziel(Integer.parseInt(t[0]), Double.parseDouble(t[1]), Double.parseDouble(t[2]), t[3], Integer.parseInt(t[4]), t[5]));
        }
        return new Etappen(liste);
    }

    int stelle(int meter) {
        return meter % laenge;
    }

    int fahrt(int meter) {
        return meter / laenge + 1;
    }

    /** Zahl aller bisher erreichten Ziele, auch aus früheren Fahrten. */
    int erreicht(int meter) {
        int n = meter / laenge * ziele.size();
        for (Ziel z : ziele) if (z.stelle <= stelle(meter)) n++;
        return n;
    }

    /** Ziel mit laufender Nummer, wie erreicht() zählt. */
    Ziel nummer(int n) {
        return ziele.get(n % ziele.size());
    }

    Ziel naechstes(int meter) {
        return ziele.isEmpty() ? null : nummer(erreicht(meter));
    }

    Ziel grosses(int meter) {
        for (Ziel z : ziele) if (z.stelle > stelle(meter) && z.kurz() != null) return z;
        return null;
    }

    int bis(Ziel z, int meter) {
        int d = z.stelle - stelle(meter);
        return d >= 0 ? d : d + laenge;
    }
}
