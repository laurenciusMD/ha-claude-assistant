package io.github.laurenciusmd.ruderapp;

import static org.junit.Assert.*;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class FortschrittTest {
    private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");
    private static final LocalDate MONTAG = LocalDate.of(2026, 12, 28);

    private static long uhr(LocalDate tag) {
        return tag.atTime(18, 0).atZone(ZONE).toInstant().toEpochMilli();
    }

    private static Eintrag zehn(LocalDate tag) {
        return new Eintrag(uhr(tag), uhr(tag) + 600_000, 600, 1200, 200, 0, true);
    }

    private static Fortschritt am(LocalDate heute, List<Eintrag> l) {
        return Fortschritt.aus(l, heute, ZONE, Etappen.LEER);
    }

    @Test
    public void ersteEinheitBringtLevelZwei() {
        List<Eintrag> l = new ArrayList<>();
        assertEquals(1, am(MONTAG, l).level());
        l.add(zehn(MONTAG));
        Fortschritt f = am(MONTAG, l);
        assertEquals(120, f.punkte);
        assertEquals(2, f.level());
        assertEquals(1, f.stelle);
        assertTrue(f.heuteErledigt && f.abzeichen.contains(Fortschritt.Abzeichen.ERSTE));
        // Eine zweite Einheit am selben Tag bringt Zeitpunkte, aber keinen Planschritt.
        l.add(zehn(MONTAG));
        f = am(MONTAG, l);
        assertEquals(220, f.punkte);
        assertEquals(1, f.stelle);
        assertEquals(1, f.tage);
    }

    @Test
    public void ruhetageUnterbrechenDieSerieNicht() {
        List<Eintrag> l = new ArrayList<>();
        for (int w = 0; w < 4; w++) for (int t : new int[] {0, 2, 5}) l.add(zehn(MONTAG.plusDays(7 * w + t)));
        Fortschritt f = am(MONTAG.plusDays(7 * 4 + 3), l);
        assertEquals(4, f.serie);
        assertEquals(0, f.tage);
        assertEquals(12 * 120 + 4 * 50, f.punkte);
        assertEquals(12, f.stelle);
        assertEquals(30, f.minuten[Fortschritt.WOCHEN - 2]);
        assertTrue(f.abzeichen.contains(Fortschritt.Abzeichen.VIER_WOCHEN));
        assertEquals(0, am(MONTAG.plusDays(7 * 5), l).serie);
        // Nach mehr als 14 Tagen geht der Plan eine Woche zurück, Punkte bleiben.
        f = am(MONTAG.plusDays(7 * 6), l);
        assertEquals(9, f.stelle);
        assertEquals(12 * 120 + 4 * 50, f.punkte);
    }

    @Test
    public void planWaechstVonZehnAufZwanzigMinuten() {
        assertEquals(600, Trainingsplan.einheit(0).sekunden());
        for (int i = 0; i < 40; i++) {
            Trainingsplan p = Trainingsplan.einheit(i);
            assertEquals(0, p.sekunden() % 60);
            assertTrue(p.sekunden() >= 600 && p.sekunden() <= 1200);
            assertEquals(0, p.nummer(0));
            assertEquals(p.abschnitte.size() - 1, p.nummer(p.sekunden() - 1));
            assertEquals(-1, p.nummer(p.sekunden()));
        }
        assertEquals(1200, Trainingsplan.einheit(30).sekunden());
    }

    private static Messwerte w(int schlaege, int sekunden) {
        return new Messwerte(Messwerte.Status.VERBUNDEN, 20, schlaege, schlaege * 6, sekunden);
    }

    @Test
    public void ablaufSpeichertEineEinheitGenauEinmal() {
        List<Eintrag> datei = new ArrayList<>();
        Ablauf a = new Ablauf(new Einheit(), datei, l -> {
            datei.clear();
            datei.addAll(l);
        }, ZONE, uhr(MONTAG), Etappen.LEER);
        a.melde(w(0, 0), 0, uhr(MONTAG));
        assertEquals(Ablauf.Phase.START, a.phase);
        for (int s = 3; s <= 600; s++) a.melde(w(s / 3, s), s * 1000L, uhr(MONTAG) + s * 1000L);
        assertEquals(Ablauf.Phase.RUDERN, a.phase);
        assertEquals(1, datei.size());
        a.melde(w(200, 600), 600_000L + Ablauf.ENDE_MS + 1, uhr(MONTAG) + 1_300_000);
        assertEquals(Ablauf.Phase.FERTIG, a.phase);
        assertEquals(1, datei.size());
        assertTrue(datei.get(0).erfuellt);
        assertEquals(120, a.stand.punkte - a.vorher.punkte);
        assertEquals(datei.get(0).zeile(), Eintrag.lies(datei.get(0).zeile()).zeile());
        a.weiter(uhr(MONTAG) + 1_400_000);
        assertEquals("Ausdauer", a.plan.name);
        // Ein kurzer Versuch wird nicht gespeichert.
        a.melde(w(5, 20), 3_000_000, uhr(MONTAG) + 3_000_000);
        a.beende(uhr(MONTAG) + 3_100_000);
        assertEquals(Ablauf.Phase.START, a.phase);
        assertEquals(1, datei.size());
        assertNull(Eintrag.lies("kaputt"));
    }

    @Test
    public void neustartDerAppZaehltNichtsDoppelt() {
        List<Eintrag> alt = new ArrayList<>();
        alt.add(new Eintrag(uhr(MONTAG), uhr(MONTAG) + 330_000, 300, 600, 100, 0, false));
        Einheit e = new Einheit();
        Ablauf a = new Ablauf(e, alt, l -> { }, ZONE, uhr(MONTAG), Etappen.LEER);
        e.melde(new Ruderdaten(20, 100, 600, 300));
        a.melde(e.werte(Messwerte.Status.VERBUNDEN), 0, uhr(MONTAG) + 340_000);
        assertEquals(Ablauf.Phase.START, a.phase);
        e.melde(new Ruderdaten(20, 102, 612, 306));
        a.melde(e.werte(Messwerte.Status.VERBUNDEN), 6000, uhr(MONTAG) + 346_000);
        assertEquals(Ablauf.Phase.RUDERN, a.phase);
        assertEquals(2, a.letzter.schlaege);
        assertEquals(6, a.letzter.sekunden);
    }
}
