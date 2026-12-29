package io.github.laurenciusmd.ruderapp;

/**
 * Macht aus einem Messwert pro Sekunde eine gleichmäßige Bewegung.
 * Nur für das Bild: Die angezeigten Zahlen kommen immer direkt vom Gerät.
 * Der mitlaufende Schlagtakt folgt der Idee von VirtualRow (MIT-Lizenz, MaximumTrainer).
 */
final class Fahrt {
    private static final double METER_PRO_SCHLAG = 6;
    private static final double SPRUNG_METER = 60;

    /** 0 = Auslage (Blatt taucht ein), läuft bis 1. */
    double phase;
    /** 0 = Ruhehaltung, 1 = voller Schlag. */
    double ausschlag;
    double tempo;
    double weg;
    private double rate;
    private boolean begonnen;
    /** Lage laut Sensor samt gezählter Züge, NaN ohne Sensor. */
    private double lage = Double.NaN;

    void schritt(double sekunden, Messwerte w) {
        schritt(sekunden, w, null, 0);
    }

    /** @param zuege echte Lage des Griffs vom Sensor, null = gleichmäßiger Takt aus der Schlagzahl */
    void schritt(double sekunden, Messwerte w, Zugerkennung zuege, long ms) {
        boolean live = zuege != null && zuege.aktiv(ms);
        double dt = Math.max(0, Math.min(sekunden, 0.1));
        double ziel = w.schlagzahl == null ? 0 : w.schlagzahl;
        if (ziel > 0 && ausschlag < 0.02) rate = ziel;
        rate += (ziel - rate) * anteil(dt, 1.0);
        ausschlag += ((live || ziel > 0 ? 1 : 0) - ausschlag) * anteil(dt, 0.6);
        if (live) {
            folge(zuege.lage(ms), dt);
        } else {
            phase += dt * rate / 60;
            phase -= Math.floor(phase);
            lage = Double.NaN;
        }

        double soll = live && zuege.tempo() > 0 ? zuege.tempo() : rate / 60 * METER_PRO_SCHLAG;
        if (w.meter != null) {
            double fehler = w.meter - weg;
            if (!begonnen || Math.abs(fehler) > SPRUNG_METER) {
                weg = w.meter;
                begonnen = true;
            } else if (ziel > 0) {
                soll += Math.max(-0.4 * soll, Math.min(0.4 * soll, fehler * 0.1));
            }
        }
        // Der Zug beschleunigt das Boot, beim Vorrollen läuft es aus.
        double schub = 1 + 0.22 * ausschlag * Math.sin(2 * Math.PI * (phase - 0.12));
        tempo += (soll * schub - tempo) * anteil(dt, ziel > 0 ? 0.35 : 2.0);
        weg += tempo * dt;
    }

    /** Läuft dem Griff weich hinterher, nie rückwärts. */
    private void folge(double ziel, double dt) {
        if (Double.isNaN(lage) || Math.abs(ziel - lage) > 1.5) lage = Math.floor(ziel);
        lage += Math.max(0, ziel - lage) * anteil(dt, 0.08);
        double x = lage - Math.floor(lage), d = durchzug();
        phase = x < 0.5 ? 2 * x * d : d + (2 * x - 1) * (1 - d);
    }

    /** Anteil des Durchzugs am Schlag, bei höherer Schlagzahl größer. */
    double durchzug() {
        return Math.max(0.3, Math.min(0.5, 0.85 * rate / 60));
    }

    /** Lage im Schlag: 0 = Auslage, 1 = Endzug. In Ruhe eine mittlere Haltung. */
    double zug() {
        double d = durchzug();
        double s = phase < d ? weich(phase / d) : 1 - weich((phase - d) / (1 - d));
        return 0.62 + (s - 0.62) * ausschlag;
    }

    /** 1 = Blatt im Wasser, 0 = darüber. */
    double eingetaucht() {
        double d = durchzug();
        double ein = weich(phase / 0.05), aus = 1 - weich((phase - d + 0.05) / 0.06);
        return ausschlag * Math.min(ein, aus);
    }

    static double weich(double x) {
        double t = Math.max(0, Math.min(1, x));
        return t * t * (3 - 2 * t);
    }

    private static double anteil(double dt, double traegheit) {
        return 1 - Math.exp(-dt / traegheit);
    }
}
