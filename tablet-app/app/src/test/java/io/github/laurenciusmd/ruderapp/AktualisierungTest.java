package io.github.laurenciusmd.ruderapp;

import static org.junit.Assert.*;

import org.junit.Test;

public class AktualisierungTest {
    private static final String SUMME = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";

    @Test
    public void standdatei() {
        Aktualisierung.Stand s = Aktualisierung.Stand.lies("mobil-1|paket|3|0.3.0|1234|" + SUMME + "\n", "paket");
        assertEquals(3, s.nummer);
        assertEquals("0.3.0", s.name);
        assertEquals(1234, s.laenge);
        assertEquals(SUMME, s.summe);
        for (String falsch : new String[] {"", "mobil-1|anderes|3|0.3.0|1234|" + SUMME, "mobil-1|paket|x|0.3.0|1234|" + SUMME,
            "mobil-1|paket|3|0.3.0|0|" + SUMME, "mobil-1|paket|3|0.3.0|99999999|" + SUMME, "mobil-1|paket|3|0.3.0|1234|abc"}) {
            assertNull(falsch, Aktualisierung.Stand.lies(falsch, "paket"));
        }
    }

    @Test
    public void pruefsumme() {
        assertEquals(SUMME, Aktualisierung.summe("abc".getBytes()));
    }
}
