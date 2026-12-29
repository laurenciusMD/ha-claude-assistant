package io.github.laurenciusmd.ruderapp;

/**
 * Macht aus den Impulsen der zwei Schalter an der Griffwelle Züge, Zeit und Strecke.
 * Je Umdrehung schließt jeder Schalter zweimal. Folgt B kurz auf A, wird gezogen, folgt A kurz auf B, rollt der Griff zurück.
 * Impulse kommen auf dem Hauptfaden an, die Szene liest auf ihrem eigenen, deshalb synchronized.
 */
final class Zugerkennung {
    /** Längste Zeit, die ein Zug samt Rückweg zählt. Danach steht die Uhr, es ist Pause. */
    static final double PAUSE_S = 6;
    /**
     * Schätzwert: Die Leistung wächst mit dem Quadrat der Wellendrehzahl je Umdrehung, das Tempo mit deren dritter Wurzel.
     * Abgeglichen an der Aufnahme vom 29.12.2026, damit ein mittlerer Zug wie beim Monitor sechs Meter bringt.
     */
    static final double TEMPO_FAKTOR = 0.932;
    /** Ein Zug endet auch ohne Rückweg, wenn die Welle so lange steht. */
    private static final long STEHT_MS = 1500;

    private int letzterSchalter;
    private long letzterUs, letzterMs = Long.MIN_VALUE / 2, drehungUs, drehungMs, anfangUs;
    /** 1 = Zug, -1 = Rückweg, 0 = Ruhe. */
    private int richtung;
    private int umdrehungen, begonnen;
    private double periode = 0.35, arbeit, laenge = 4;

    private int zuege;
    private double meter, sekunden, tempo;
    /** Dem ersten Zug fehlt der Rückweg davor, seine Dauer taugt nicht für die Schlagzahl. */
    private boolean vollstaendig;
    private final double[] dauer = new double[3];

    synchronized void impuls(int schalter, long us, long ms) {
        if (us < letzterUs) { // Der Sensor wurde neu gestartet, seine Uhr beginnt bei null.
            schliesseZug();
            richtung = letzterSchalter = 0;
            anfangUs = 0;
            vollstaendig = false;
        }
        if (anfangUs == 0) anfangUs = us;
        long luecke = us - letzterUs;
        boolean wechsel = letzterSchalter != 0 && schalter != letzterSchalter;
        // Zwischen zwei Umdrehungen ist die Lücke groß, innerhalb klein.
        double grenze = richtung != 0 && us - drehungUs < 1_000_000 ? Math.max(0.04, Math.min(0.13, 0.4 * periode)) : 0.13;
        letzterSchalter = schalter;
        letzterUs = us;
        letzterMs = ms;
        if (wechsel && luecke < grenze * 1e6) drehung(schalter == 2 ? 1 : -1, us, ms);
    }

    private void drehung(int neu, long us, long ms) {
        if (neu == richtung) {
            periode = Math.min(1.5, (us - drehungUs) / 1e6);
            umdrehungen++;
            if (neu > 0) arbeit += 1 / (periode * periode);
        } else {
            if (richtung > 0) schliesseZug();
            if (neu > 0) {
                begonnen++;
                arbeit = 0;
            }
            richtung = neu;
            umdrehungen = 1;
            periode = 0.35;
        }
        drehungUs = us;
        drehungMs = ms;
    }

    /** Das Zugende ist am schnellsten und deshalb der genaueste Zeitpunkt für die Schlagzahl. */
    private void schliesseZug() {
        if (richtung <= 0 || umdrehungen < 2) return;
        double t = Math.max(0.5, Math.min(PAUSE_S, (drehungUs - anfangUs) / 1e6));
        anfangUs = drehungUs;
        zuege++;
        sekunden += t;
        tempo = TEMPO_FAKTOR * Math.cbrt(arbeit / t);
        meter += tempo * t;
        laenge += (Math.max(2, Math.min(8, umdrehungen)) - laenge) * 0.3;
        System.arraycopy(dauer, 0, dauer, 1, dauer.length - 1);
        dauer[0] = vollstaendig ? t : 0;
        vollstaendig = true;
    }

    synchronized Ruderdaten daten(long ms) {
        if (richtung > 0 && ms - letzterMs > STEHT_MS) {
            schliesseZug();
            richtung = 0;
        }
        boolean aktiv = aktiv(ms);
        double seit = zuege == 0 ? 0 : Math.min(PAUSE_S, (letzterUs - anfangUs) / 1e6 + (ms - letzterMs) / 1000.0);
        return new Ruderdaten(aktiv ? schlagzahl() : 0, zuege, (int) meter, (int) (sekunden + seit));
    }

    private int schlagzahl() {
        double summe = 0;
        int n = 0;
        for (double d : dauer) if (d > 0 && d < PAUSE_S) {
            summe += d;
            n++;
        }
        return n == 0 ? 0 : (int) Math.round(60 * n / summe);
    }

    synchronized boolean aktiv(long ms) {
        return ms - letzterMs < PAUSE_S * 1000 - 1000;
    }

    synchronized double genaueMeter() {
        return meter;
    }

    /** Geschätztes Boottempo des letzten Zugs in m/s. */
    synchronized double tempo() {
        return tempo;
    }

    /** Lage im Ablauf: ganze Zahl = begonnene Züge, dahinter 0 bis 0,5 Zug und 0,5 bis 1 Rückweg. */
    synchronized double lage(long ms) {
        if (begonnen == 0) return 0;
        double seit = Math.max(0, ms - drehungMs) / 1000.0;
        double x = Math.min(0.98, (umdrehungen - 1 + Math.min(1, seit / periode)) / laenge);
        return begonnen + (richtung > 0 ? 0.5 * x : richtung < 0 ? 0.5 + 0.5 * x : 0.5);
    }
}
