package io.github.laurenciusmd.ruderapp;

/**
 * Ein Datensatz des Rudergeräts (FTMS, Kanal 0x2AD1).
 * Entspricht parser.py der Integration, beschränkt auf die angezeigten Felder. null = nicht enthalten.
 */
final class Ruderdaten {
    /** Länge der Felder zu den Bits 1 bis 12. */
    private static final int[] LAENGE = {0, 1, 3, 2, 2, 2, 2, 2, 5, 1, 1, 2, 2};

    final Integer schlagzahl;
    final Integer schlaege;
    final Integer meter;
    final Integer sekunden;

    Ruderdaten(Integer schlagzahl, Integer schlaege, Integer meter, Integer sekunden) {
        this.schlagzahl = schlagzahl;
        this.schlaege = schlaege;
        this.meter = meter;
        this.sekunden = sekunden;
    }

    /** @return null, wenn der Datensatz nicht zu seinen Kennbits passt */
    static Ruderdaten lies(byte[] d) {
        if (d == null || d.length < 2) return null;
        int bits = zahl(d, 0, 2);
        // Bit 0 ist umgekehrt: 0 bedeutet, dass die Schlagdaten enthalten sind.
        boolean schlag = (bits & 1) == 0;
        int soll = 2 + (schlag ? 3 : 0);
        for (int b = 1; b < LAENGE.length; b++) if ((bits >> b & 1) == 1) soll += LAENGE[b];
        // FTMS 1.0 sendet den Widerstand mit zwei Bytes, 1.0.1 mit einem.
        boolean kurz = (bits >> 7 & 1) == 1 && d.length == soll - 1;
        if (d.length < (kurz ? soll - 1 : soll)) return null;

        Integer rate = null, schlaege = null, meter = null, zeit = null;
        int p = 2;
        if (schlag) {
            rate = Math.round(zahl(d, 2, 1) / 2f);
            schlaege = zahl(d, 3, 2);
            p = 5;
        }
        for (int b = 1; b < LAENGE.length; b++) {
            if ((bits >> b & 1) == 0) continue;
            if (b == 2) meter = zahl(d, p, 3);
            if (b == 11) zeit = zahl(d, p, 2);
            p += b == 7 && kurz ? 1 : LAENGE[b];
        }
        return new Ruderdaten(rate, schlaege, meter, zeit);
    }

    private static int zahl(byte[] d, int von, int laenge) {
        int w = 0;
        for (int i = laenge - 1; i >= 0; i--) w = w << 8 | d[von + i] & 255;
        return w;
    }
}
