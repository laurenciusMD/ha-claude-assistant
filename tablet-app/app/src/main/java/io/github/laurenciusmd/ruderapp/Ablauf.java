package io.github.laurenciusmd.ruderapp;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/** Führt durch Start, Rudern und Auswertung. Eine Einheit beginnt mit dem ersten Schlag. */
final class Ablauf {
    enum Phase { START, RUDERN, FERTIG }

    /** Kürzere Versuche werden nicht gespeichert. */
    static final int MINDEST_SEKUNDEN = 60;
    /** Nach so langer Pause endet die Einheit von selbst. */
    static final long ENDE_MS = 600_000;

    interface Ablage {
        void sichere(List<Eintrag> eintraege);
    }

    final Etappen etappen;
    private final Einheit einheit;
    private final Ablage ablage;
    private final ZoneId zone;
    private final List<Eintrag> eintraege;

    Phase phase = Phase.START;
    Trainingsplan plan;
    Fortschritt stand;
    /** Stand vor der letzten Einheit, für die Auswertung. */
    Fortschritt vorher;
    Eintrag letzter;
    private long beginn, letzteBewegung;
    private int schlaege, gesichert;

    Ablauf(Einheit einheit, List<Eintrag> eintraege, Ablage ablage, ZoneId zone, long uhr, Etappen etappen) {
        this.etappen = etappen;
        this.einheit = einheit;
        this.eintraege = new ArrayList<>(eintraege);
        this.ablage = ablage;
        this.zone = zone;
        rechne(uhr);
    }

    /** @param jetzt laufende Zeit für Pausen, uhr die Uhrzeit für den Kalender, beide in Millisekunden */
    void melde(Messwerte w, long jetzt, long uhr) {
        int neu = w.schlaege == null ? 0 : w.schlaege;
        if (phase != Phase.RUDERN) {
            if (neu == 0) return;
            long anfang = uhr - 1000L * zahl(w.sekunden);
            if (!eintraege.isEmpty() && anfang < eintraege.get(eintraege.size() - 1).ende) {
                // Der Monitor zeigt noch Schläge, die schon gespeichert sind, etwa nach einem Neustart der App.
                einheit.beende();
                return;
            }
            rechne(uhr);
            phase = Phase.RUDERN;
            vorher = stand;
            letzter = null;
            beginn = anfang;
            schlaege = gesichert = 0;
        }
        if (neu != schlaege) {
            schlaege = neu;
            letzteBewegung = jetzt;
        }
        letzter = new Eintrag(beginn, uhr, zahl(w.sekunden), zahl(w.meter), neu, vorher.stelle, zahl(w.sekunden) >= plan.sekunden());
        // Zwischendurch sichern, damit ein leerer Akku höchstens Sekunden kostet.
        if (letzter.sekunden >= gesichert + 10) sichere();
        if (jetzt - letzteBewegung > ENDE_MS) beende(uhr);
    }

    void beende(long uhr) {
        if (phase != Phase.RUDERN) return;
        boolean zaehlt = letzter.sekunden >= MINDEST_SEKUNDEN;
        if (zaehlt) sichere();
        einheit.beende();
        Trainingsplan geruderter = plan;
        rechne(uhr);
        phase = zaehlt ? Phase.FERTIG : Phase.START;
        if (zaehlt) plan = geruderter;
    }

    void weiter(long uhr) {
        if (phase != Phase.FERTIG) return;
        phase = Phase.START;
        rechne(uhr);
    }

    void sichere() {
        if (phase != Phase.RUDERN || letzter == null || letzter.sekunden < MINDEST_SEKUNDEN) return;
        if (!eintraege.isEmpty() && eintraege.get(eintraege.size() - 1).beginn == beginn) eintraege.remove(eintraege.size() - 1);
        eintraege.add(letzter);
        gesichert = letzter.sekunden;
        ablage.sichere(eintraege);
    }

    /** Alle je geruderten Meter samt der laufenden Einheit. */
    int meter() {
        return phase == Phase.RUDERN ? vorher.meter + letzter.meter : stand.meter;
    }

    /** Punkte der laufenden Einheit, soweit sie schon feststehen. */
    int punkteBisher() {
        return letzter.sekunden / 60 * Fortschritt.JE_MINUTE + (etappen.erreicht(meter()) - vorher.ziele) * Fortschritt.ZIEL;
    }

    /** Geschaffte Strecke in der geplanten Zeit, geschätzt aus dem eigenen Durchschnitt. 0 ohne Verlauf. */
    int reichweite() {
        return stand.sekunden == 0 ? 0 : (int) ((long) stand.meter * plan.sekunden() / stand.sekunden);
    }

    private void rechne(long uhr) {
        LocalDate heute = Instant.ofEpochMilli(uhr).atZone(zone).toLocalDate();
        stand = Fortschritt.aus(eintraege, heute, zone, etappen);
        plan = Trainingsplan.einheit(stand.stelle);
    }

    private static int zahl(Integer i) {
        return i == null ? 0 : i;
    }
}
