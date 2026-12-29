package io.github.laurenciusmd.ruderapp;

/** Erkennt Pausen daran, dass kein neuer Schlag dazukommt. */
final class Ruhe {
    static final long PAUSE_MS = 5_000;
    static final long DUNKEL_MS = 60_000;
    /** Danach darf sich der Bildschirm ausschalten. */
    static final long BILDSCHIRM_MS = 600_000;

    private Integer letzteSchlaege;
    private long letzteBewegung;

    Ruhe(long jetzt) {
        letzteBewegung = jetzt;
    }

    void melde(Messwerte werte, long jetzt) {
        if (werte.schlaege != null && !werte.schlaege.equals(letzteSchlaege)) {
            letzteSchlaege = werte.schlaege;
            letzteBewegung = jetzt;
        }
    }

    boolean pause(long jetzt) {
        return jetzt - letzteBewegung > PAUSE_MS;
    }

    float helligkeit(long jetzt) {
        long still = jetzt - letzteBewegung;
        return still > DUNKEL_MS ? 0.25f : still > PAUSE_MS ? 0.55f : 1f;
    }

    boolean dunkel(long jetzt) {
        return jetzt - letzteBewegung > DUNKEL_MS;
    }

    boolean bildschirmAnlassen(long jetzt) {
        return jetzt - letzteBewegung <= BILDSCHIRM_MS;
    }
}
