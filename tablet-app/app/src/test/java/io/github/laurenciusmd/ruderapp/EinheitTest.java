package io.github.laurenciusmd.ruderapp;

import static org.junit.Assert.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.Test;

/** Prüft die Auswertung an der echten Aufnahme vom V-W2. */
public class EinheitTest {
    private static byte[] hex(String s) {
        byte[] d = new byte[s.length() / 2];
        for (int i = 0; i < d.length; i++) d[i] = (byte) Integer.parseInt(s.substring(2 * i, 2 * i + 2), 16);
        return d;
    }

    /** Flags für Schlagdaten, Distanz und Zeit. */
    private static Ruderdaten satz(int rate, int schlaege, int zeit) {
        int m = 6 * schlaege;
        return Ruderdaten.lies(new byte[] {0x04, 0x08, (byte) (2 * rate), (byte) schlaege, (byte) (schlaege >> 8),
            (byte) m, (byte) (m >> 8), 0, (byte) zeit, (byte) (zeit >> 8)});
    }

    private static void erwarte(Einheit e, int schlaege, int sekunden) {
        Messwerte w = e.werte(Messwerte.Status.VERBUNDEN);
        assertEquals(schlaege, (int) w.schlaege);
        assertEquals(6 * schlaege, (int) w.meter);
        assertEquals(sekunden, (int) w.sekunden);
    }

    @Test
    public void echteAufnahmeWirdUeberDieAbschaltungSummiert() throws Exception {
        String json = new String(Files.readAllBytes(Paths.get("../../tests/daten/aufnahme_2026-12-29.json")), StandardCharsets.UTF_8);
        Matcher m = Pattern.compile("\"t\":([0-9.]+),\"uuid\":\"2ad1\",\"hex\":\"([0-9a-f]+)\"").matcher(json);
        Einheit e = new Einheit();
        int saetze = 0;
        boolean ersterTeil = false;
        while (m.find()) {
            Ruderdaten d = Ruderdaten.lies(hex(m.group(2)));
            assertNotNull(d);
            double t = Double.parseDouble(m.group(1));
            e.melde(d);
            if (!ersterTeil && t > 20) {
                erwarte(e, 14, 35);
                ersterTeil = true;
            }
            saetze++;
        }
        assertTrue(saetze > 100);
        // 14 Schläge vor und 5 nach der Abschaltung des Monitors
        erwarte(e, 19, 50);
    }

    @Test
    public void falscheNullenNachDemVerbindenZaehlenNicht() {
        Einheit e = new Einheit();
        e.melde(satz(24, 30, 70));
        assertNull(e.werte(Messwerte.Status.SUCHE).schlagzahl);
        erwarte(e, 30, 70);
        e.melde(satz(24, 0, 0));
        e.melde(satz(24, 32, 75));
        erwarte(e, 32, 75);
    }

    @Test
    public void nachDemBeendenZaehltNurNeues() {
        Einheit e = new Einheit();
        e.melde(satz(24, 30, 70));
        e.beende();
        erwarte(e, 0, 0);
        e.melde(satz(24, 32, 75));
        erwarte(e, 2, 5);
    }

    @Test
    public void unpassendeDatensaetzeWerdenVerworfen() {
        assertNull(Ruderdaten.lies(null));
        assertNull(Ruderdaten.lies(new byte[] {4}));
        assertNull(Ruderdaten.lies(new byte[] {4, 8, 40, 1, 0}));
        Ruderdaten d = Ruderdaten.lies(new byte[] {1, 0});
        assertNull(d.schlagzahl);
        assertNull(d.meter);
    }
}
