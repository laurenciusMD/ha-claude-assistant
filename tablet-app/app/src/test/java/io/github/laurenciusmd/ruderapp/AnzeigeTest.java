package io.github.laurenciusmd.ruderapp;

import static org.junit.Assert.*;

import org.junit.Test;

public class AnzeigeTest {
    @Test
    public void simulationZaehltWieDasRudergeraet() {
        Messwerte vorher = Simulation.stand(0, 0);
        for (int s = 1; s < 225; s++) {
            Messwerte w = Simulation.stand(s, 0);
            assertEquals(6 * w.schlaege, (int) w.meter);
            assertTrue(w.schlaege >= vorher.schlaege && w.sekunden >= vorher.sekunden);
            vorher = w;
        }
        assertEquals(150 - 1, (int) vorher.sekunden);
        assertEquals(0, (int) Simulation.stand(120, 0).schlagzahl);
        assertNull(Simulation.stand(230, 0).schlaege);
        assertEquals(0, (int) Simulation.stand(240, 0).schlaege);
    }

    @Test
    public void pauseDunkeltAbUndEndetMitDemNaechstenSchlag() {
        Ruhe r = new Ruhe(0);
        Messwerte w = new Messwerte(Messwerte.Status.VERBUNDEN, 20, 5, 30, 15);
        r.melde(w, 1000);
        r.melde(w, 5000);
        assertFalse(r.pause(6000));
        assertTrue(r.pause(6001));
        assertEquals(0.55f, r.helligkeit(6001), 0);
        assertEquals(0.25f, r.helligkeit(61001), 0);
        assertFalse(r.bildschirmAnlassen(601001));
        r.melde(Messwerte.ohneDaten(), 602000);
        assertTrue(r.pause(602000));
        r.melde(new Messwerte(Messwerte.Status.VERBUNDEN, 20, 6, 36, 18), 603000);
        assertEquals(1f, r.helligkeit(603000), 0);
    }

    @Test
    public void texte() {
        assertEquals("keine Daten", Texte.zahl(null));
        assertEquals("keine Daten", Texte.zeit(null));
        assertEquals("12.345", Texte.zahl(12345));
        assertEquals("0:09", Texte.zeit(9));
        assertEquals("1:02:03", Texte.zeit(3723));
    }

    @Test
    public void bootFolgtDerDistanzOhneSpruenge() {
        Fahrt f = new Fahrt();
        double letzter = 0;
        for (int bild = 0; bild < 225 * 50; bild++) {
            Messwerte w = Simulation.stand(bild / 50, 0);
            f.schritt(0.02, w);
            assertTrue(f.weg >= letzter && f.weg - letzter < 0.1);
            assertTrue(Math.abs(f.weg - w.meter) < 12);
            assertTrue(f.zug() >= 0 && f.zug() <= 1);
            letzter = f.weg;
            if (bild == 130 * 50) assertTrue(f.tempo < 0.01 && f.ausschlag < 0.01);
        }
        f.schritt(0.02, Simulation.stand(240, 0));
        assertEquals(0, f.weg, 0.1);
    }

}
