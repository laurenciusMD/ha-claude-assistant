package io.github.laurenciusmd.ruderapp;

import static org.junit.Assert.*;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import org.junit.Test;

/** Prüft die Erkennung an zehn echten Zügen, aufgezeichnet vom ESP32 am Rudergerät. */
public class ZugerkennungTest {
    private static List<String> aufnahme() throws Exception {
        return Files.readAllLines(Paths.get("../../esp-sensor/test/daten/zehn_zuege_impulse.txt"));
    }

    private static long us(String zeile) {
        return Long.parseLong(zeile.split(",")[2]);
    }

    /** @param tempo 2 = doppelt so schnell gerudert */
    private static Zugerkennung spiele(double tempo) throws Exception {
        Zugerkennung z = new Zugerkennung();
        for (String s : aufnahme()) {
            long t = (long) (us(s) / tempo);
            z.impuls(s.charAt(2) - '0', t, t / 1000);
        }
        return z;
    }

    @Test
    public void zehnZuegeMitSechsMetern() throws Exception {
        Zugerkennung z = spiele(1);
        List<String> l = aufnahme();
        long ende = us(l.get(l.size() - 1)) / 1000;
        Ruderdaten d = z.daten(ende);
        assertEquals(10, (int) d.schlaege);
        assertEquals(18, d.schlagzahl, 1);
        assertEquals(60, z.genaueMeter(), 0.5);
        assertEquals((ende - us(l.get(0)) / 1000) / 1000.0, d.sekunden, 1);
        // In der Pause steht die Uhr nach sechs Sekunden, die Schlagzahl fällt auf null.
        Ruderdaten p = z.daten(ende + 60_000);
        assertEquals(p.sekunden, z.daten(ende + 90_000).sekunden);
        assertEquals(0, (int) p.schlagzahl);
        assertEquals(10, (int) p.schlaege);
    }

    @Test
    public void ersterZugVerfaelschtDieSchlagzahlNicht() throws Exception {
        Zugerkennung z = new Zugerkennung();
        for (String s : aufnahme()) {
            z.impuls(s.charAt(2) - '0', us(s), us(s) / 1000);
            int rate = z.daten(us(s) / 1000).schlagzahl;
            assertTrue("Schlagzahl " + rate, rate == 0 || Math.abs(rate - 18) <= 1);
        }
    }

    @Test
    public void schnellerBringtMehrTempo() throws Exception {
        for (double tempo : new double[] {0.7, 1.4, 1.8}) {
            Zugerkennung z = spiele(tempo);
            List<String> l = aufnahme();
            assertEquals("Tempo " + tempo, 10, (int) z.daten((long) (us(l.get(l.size() - 1)) / tempo / 1000)).schlaege);
            assertEquals(tempo > 1, z.genaueMeter() / 60 * tempo > 1);
        }
    }

    @Test
    public void ruderFolgtDemGriff() throws Exception {
        Zugerkennung z = new Zugerkennung();
        Fahrt f = new Fahrt();
        long ms = us(aufnahme().get(0)) / 1000;
        double vorher = 0, zug = 0;
        int eingetaucht = 0;
        boolean nass = false;
        for (String s : aufnahme()) {
            for (; ms < us(s) / 1000; ms += 16) {
                Ruderdaten d = z.daten(ms);
                f.schritt(0.016, new Messwerte(Messwerte.Status.VERBUNDEN, d.schlagzahl, d.schlaege, d.meter, d.sekunden), z, ms);
                assertTrue("Sprung im Bild", Math.abs(f.zug() - vorher) < 0.12 || vorher == 0);
                vorher = f.zug();
                zug = Math.max(zug, vorher);
                boolean jetzt = f.eingetaucht() > 0.5;
                if (jetzt && !nass) eingetaucht++;
                nass = jetzt;
            }
            z.impuls(s.charAt(2) - '0', us(s), us(s) / 1000);
        }
        assertEquals(10, eingetaucht);
        assertTrue(zug > 0.9);
    }

    @Test
    public void neustartDesSensorsBehaeltDieZuege() throws Exception {
        Zugerkennung z = spiele(1);
        long ende = us(aufnahme().get(aufnahme().size() - 1));
        for (String s : aufnahme()) z.impuls(s.charAt(2) - '0', us(s) - 111_000_000, ende / 1000 + us(s) / 1000);
        assertEquals(20, (int) z.daten(2 * ende / 1000).schlaege);
    }
}
