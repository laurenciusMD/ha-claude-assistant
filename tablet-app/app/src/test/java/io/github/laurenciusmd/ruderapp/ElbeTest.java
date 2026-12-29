package io.github.laurenciusmd.ruderapp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Collections;
import org.junit.Test;

public final class ElbeTest {
    private static final String ORDNER = "src/main/assets/";

    private static Etappen etappen() throws Exception {
        try (BufferedReader r = Files.newBufferedReader(Paths.get(ORDNER + "ziele.txt"))) {
            return Etappen.lies(r);
        }
    }

    @Test
    public void streckeStimmtMitDerKarteUeberein() throws Exception {
        Strecke w = new Strecke(new FileInputStream(ORDNER + "elbe.bin"));
        assertTrue(w.laenge() > etappen().laenge + 800);
        double summe = 0, eng = 1e9;
        for (double s = 0; s + 10 <= w.laenge(); s += 10) {
            summe += Math.hypot(w.x(s + 10) - w.x(s), w.z(s + 10) - w.z(s));
            assertTrue("Knick bei " + s, Math.abs(Math.IEEEremainder(w.richtung(s + 10) - w.richtung(s), 2 * Math.PI)) < 0.2);
            eng = Math.min(eng, Math.min(w.ufer(s, 1), w.ufer(s, -1)));
        }
        // Ein geruderter Meter ist ein Meter auf der Elbe.
        assertEquals(w.laenge(), summe, w.laenge() * 0.01);
        assertTrue("Ufer " + eng, eng > 3.5);
        double[] links = w.ort(15000, 10);
        assertEquals(10, Math.hypot(links[0] - w.x(15000), links[1] - w.z(15000)), 0.01);
    }

    @Test
    public void jederAbschnittLaesstSichBauen() throws Exception {
        Strecke w = new Strecke(new FileInputStream(ORDNER + "elbe.bin"));
        int max = 0;
        for (int i = 0; i < Landschaft.teile(w); i++) {
            Landschaft l = new Landschaft(w, i);
            max = Math.max(max, (l.netz.ecken() + l.fein.ecken()) / 3);
        }
        System.out.println("Dreiecke im dichtesten Abschnitt: " + max);
        assertTrue(max < 40000);
        Netz n = new Netz();
        assertNotNull(new Wahrzeichen(n, etappen().alle, w));
        java.nio.FloatBuffer b = n.puffer();
        while (b.hasRemaining()) assertTrue(Float.isFinite(b.get()));
    }

    @Test
    public void zieleZaehlenUeberMehrereEinheiten() throws Exception {
        Etappen e = etappen();
        assertEquals("Elbauenbrücke", e.naechstes(0).name);
        int jakobi = e.ziele.get(1).stelle;
        assertEquals(1, e.erreicht(jakobi - 1));
        assertEquals(2, e.erreicht(jakobi));
        assertEquals("Magdeburger Dom", e.grosses(jakobi).name);
        assertEquals(e.ziele.size(), e.erreicht(e.laenge));
        assertEquals(2, e.fahrt(e.laenge));
        assertEquals("Elbauenbrücke", e.naechstes(e.laenge).name);
        assertEquals(e.ziele.size() + 1, e.erreicht(e.laenge + 300));
        Eintrag zehn = new Eintrag(0, 600_000, 600, 1400, 230, 0, true);
        Fortschritt f = Fortschritt.aus(Collections.singletonList(zehn), LocalDate.of(1970, 1, 1), ZoneOffset.UTC, e);
        assertEquals(100 + 20 + 2 * 25, f.punkte);
    }
}
