package io.github.laurenciusmd.ruderapp;

import java.util.Random;

/** Baut einen Abschnitt der Elbufer. Orte sind relativ zum Anfang des Abschnitts, das hält die Zahlen genau. */
final class Landschaft {
    static final double TEIL = 160;
    private static final double[] AB = {-5, 0, 1.2, 5, 14, 34, 75, 140, 260};

    final Netz netz = new Netz();
    /** Fenster, Schilf und Nebenkronen, nur aus der Nähe zu sehen. */
    final Netz fein = new Netz();
    final double x0, z0;
    private final Strecke weg;
    private final Random zufall;

    static int teile(Strecke weg) {
        return (int) (weg.laenge() / TEIL);
    }

    Landschaft(Strecke weg, int teil) {
        this.weg = weg;
        zufall = new Random(1000 + teil);
        double s0 = teil * TEIL;
        x0 = weg.x(s0);
        z0 = weg.z(s0);
        for (int seite = -1; seite <= 1; seite += 2) {
            boden(s0, seite);
            for (int i = 0; i < 60; i++) {
                double s = s0 + zufall.nextDouble() * TEIL;
                if (weg.stadt(s, seite) < 0.3) schilf(punkt(s, -0.7 + 1.2 * zufall.nextDouble(), seite));
            }
        }
        for (int i = erster(weg.baeume, s0); i < weg.baeume.length && weg.baeume[i][0] < s0 + TEIL; i++) {
            float[] b = weg.baeume[i];
            double y = Math.max(0, weg.boden(b[0], b[1], b[2]));
            double[] p = {b[1] - x0, y, b[2] - z0};
            if (weg.baumArt[i] == 1) busch(p, b[3]);
            else baum(p, b[3]);
        }
        for (int i = erster(weg.haeuser, s0); i < weg.haeuser.length && weg.haeuser[i][0] < s0 + TEIL; i++) haus(i);
        // Fahrwassertonnen talwärts: grün am linken, rot am rechten Rand.
        if (teil % 2 == 0) {
            double s = s0 + 60, rot = Math.min(weg.ufer(s, -1) - 15, 70);
            double[] g = lokal(weg.ort(s, -9)), r = lokal(weg.ort(s + 40, -rot));
            netz.kegel(g[0], -0.2, g[1], 0.42, 0.06, 1.5, 8, rgb(0x1F8A5A, 1), rgb(0x2FB070, 1));
            netz.kegel(r[0], -0.2, r[1], 0.45, 0.45, 1.2, 8, rgb(0xC03A2A, 1), rgb(0xE0503A, 1));
        }
    }

    private static int erster(float[][] liste, double s) {
        int a = 0, b = liste.length;
        while (a < b) {
            int m = (a + b) / 2;
            if (liste[m][0] < s) a = m + 1;
            else b = m;
        }
        return a;
    }

    static float[] rgb(int f, double hell) {
        return new float[] {(float) ((f >> 16 & 255) / 255.0 * hell), (float) ((f >> 8 & 255) / 255.0 * hell),
            (float) ((f & 255) / 255.0 * hell)};
    }

    private double[] lokal(double[] p) {
        return new double[] {p[0] - x0, p[1] - z0};
    }

    private double[] punkt(double s, double d, int seite) {
        double[] p = lokal(weg.ort(s, seite * (weg.ufer(s, seite) + d)));
        return new double[] {p[0], weg.hoehe(s, d, seite), p[1]};
    }

    private void boden(double s0, int seite) {
        double[][] vorher = null;
        for (int i = 0; i <= TEIL / Strecke.SCHRITT; i++) {
            double s = s0 + i * Strecke.SCHRITT;
            double[][] reihe = new double[AB.length][];
            for (int k = 0; k < AB.length; k++) reihe[k] = punkt(s, AB[k], seite);
            double stadt = weg.stadt(s, seite);
            for (int k = 0; vorher != null && k + 1 < AB.length; k++) {
                int wiese = k < 1 ? 0x7A6E54 : k < 3 ? 0xA3946C : k < 5 ? 0x6F7E42 : 0x5C7040;
                int platz = k < 3 ? 0x8C8880 : k < 5 ? 0x7C7A70 : 0x66705A;
                float[] a = rgb(wiese, 0.92 + 0.16 * zufall.nextDouble()), b = rgb(platz, 0.95 + 0.1 * zufall.nextDouble());
                for (int n = 0; n < 3; n++) a[n] += (b[n] - a[n]) * (float) stadt;
                netz.dreieck(vorher[k], reihe[k], reihe[k + 1], a, true);
                netz.dreieck(vorher[k], reihe[k + 1], vorher[k + 1], a, true);
            }
            vorher = reihe;
        }
    }

    private void baum(double[] p, double g) {
        // An der Elbe stehen vor allem Weiden, Pappeln und Eichen.
        int[] laub = {0x5E7A3A, 0x78803C, 0x4C6E3C, 0x8A8038, 0x55703A};
        float[] f = rgb(laub[zufall.nextInt(laub.length)], 0.8 + 0.35 * zufall.nextDouble()), rinde = rgb(0x5A4636, 1);
        if (zufall.nextInt(5) == 0) {
            netz.kegel(p[0], p[1] - 0.3, p[2], 0.35 * g, 0.2 * g, 4 * g, 4, rinde, rinde);
            netz.kugel(p[0], p[1] + 10 * g, p[2], 2.1 * g, 3.6, 6, 5, 0.1, f);
        } else {
            netz.kegel(p[0], p[1] - 0.3, p[2], 0.42 * g, 0.26 * g, 4.4 * g, 4, rinde, rinde);
            netz.kugel(p[0], p[1] + 6.6 * g, p[2], 3.6 * g, 0.95, 7, 5, 0.13, f);
            fein.kugel(p[0] + 1.7 * g, p[1] + 5.2 * g, p[2] + 1.1 * g, 2.3 * g, 0.9, 6, 4, 0.12, rgb(laub[1], 0.9));
        }
    }

    private void busch(double[] p, double g) {
        netz.kugel(p[0], p[1] + 0.7 * g, p[2], 1.6 * g, 0.8, 6, 4, 0.16, rgb(0x66783C, 0.75 + 0.4 * zufall.nextDouble()));
    }

    private void schilf(double[] p) {
        for (int i = 0; i < 4; i++) {
            double x = p[0] + 1.6 * zufall.nextDouble() - 0.8, z = p[2] + 1.6 * zufall.nextDouble() - 0.8, h = 0.8 + zufall.nextDouble();
            fein.dreieck(new double[] {x - 0.07, -0.1, z}, new double[] {x + 0.07, -0.1, z},
                    new double[] {x + 0.3 * (zufall.nextDouble() - 0.5), h, z}, rgb(0x9A8C50, 0.7 + 0.5 * zufall.nextDouble()), true);
        }
    }

    /** Grundriss und Höhe stammen aus der Karte. Flachdächer sieht vom Wasser aus niemand, sie fehlen. */
    private void haus(int nr) {
        float[] e = weg.ecken[nr];
        int n = e.length / 2;
        double s = weg.haeuser[nr][0], h = weg.haeuser[nr][1], mx = 0, mz = 0;
        for (int i = 0; i < n; i++) {
            mx += e[2 * i] / n;
            mz += e[2 * i + 1] / n;
        }
        double y = weg.boden(s, mx, mz) - 0.6, oben = y + 0.6 + h;
        boolean dach = weg.hausArt[nr] == 1 && n == 4;
        double giebel = 0;
        if (dach) {
            giebel = Math.min(4.5, 0.32 * Math.min(seite(e, 0), seite(e, 1)) + 0.8);
            oben -= giebel * 0.6;
        }
        int[] putz = {0xD8CBB0, 0xC9B48C, 0xB9A894, 0xA85A42, 0xCFC8BC, 0xBFA27C, 0x9C6B52};
        float[] wand = rgb(h > 14 ? new int[] {0xC4C0B8, 0xCDBFA6, 0xB4A898}[zufall.nextInt(3)] : putz[zufall.nextInt(putz.length)], 0.85 + 0.2 * zufall.nextDouble());
        double bx = weg.x(s), bz = weg.z(s);
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            double ax = e[2 * i], az = e[2 * i + 1], cx = e[2 * j], cz = e[2 * j + 1], l = Math.hypot(cx - ax, cz - az);
            if (l < 0.5) continue;
            double nx = (cz - az) / l, nz = -(cx - ax) / l;
            if (nx * (ax - mx) + nz * (az - mz) < 0) {
                nx = -nx;
                nz = -nz;
            }
            wand(netz, ax, az, cx, cz, y, oben, nx, nz, 0, wand);
            // Fenster nur auf der Seite zum Wasser, einige sind schon erleuchtet.
            if (nx * (bx - ax) + nz * (bz - az) < 0 || l < 4 || h < 4) continue;
            int spalten = Math.min(7, (int) (l / 3.2)), reihen = Math.min(5, (int) ((oben - y - 0.8) / 2.9));
            for (int r = 0; r < reihen; r++) {
                for (int k = 0; k < spalten; k++) {
                    double t = (k + 0.5) / spalten, b = 0.55 / l, u = y + 1.7 + r * (oben - y - 0.8) / Math.max(1, reihen);
                    float[] f = zufall.nextInt(4) == 0 ? new float[] {2.4f, 1.6f, 0.7f} : rgb(0x39434E, 1);
                    wand(fein, ax + (cx - ax) * (t - b), az + (cz - az) * (t - b), ax + (cx - ax) * (t + b), az + (cz - az) * (t + b), u, u + 1.4, nx, nz, 0.12, f);
                }
            }
        }
        if (dach) satteldach(e, oben, giebel, wand);
    }

    private static double seite(float[] e, int i) {
        int j = (i + 1) % (e.length / 2);
        return Math.hypot(e[2 * j] - e[2 * i], e[2 * j + 1] - e[2 * i + 1]);
    }

    private void satteldach(float[] e, double y, double h, float[] wand) {
        int a = seite(e, 0) >= seite(e, 1) ? 0 : 1;
        double[][] p = new double[4][];
        for (int i = 0; i < 4; i++) p[i] = new double[] {e[2 * ((i + a) % 4)] - x0, y, e[2 * ((i + a) % 4) + 1] - z0};
        double[] f = {(p[1][0] + p[2][0]) / 2, y + h, (p[1][2] + p[2][2]) / 2}, g = {(p[3][0] + p[0][0]) / 2, y + h, (p[3][2] + p[0][2]) / 2};
        float[] ziegel = rgb(new int[] {0x8A4634, 0x7A3E30, 0x5A4A46, 0x96553C}[zufall.nextInt(4)], 1);
        netz.dreieck(p[0], p[1], f, ziegel, true);
        netz.dreieck(p[0], f, g, ziegel, true);
        netz.dreieck(p[2], p[3], g, ziegel, true);
        netz.dreieck(p[2], g, f, ziegel, true);
        netz.dreieck(p[1], p[2], f, wand, false);
        netz.dreieck(p[3], p[0], g, wand, false);
    }

    private void wand(Netz n, double ax, double az, double bx, double bz, double u, double o, double nx, double nz, double vor, float[] f) {
        double x = nx * vor - x0, z = nz * vor - z0;
        double[][] p = {{ax, u, az}, {bx, u, bz}, {bx, o, bz}, {ax, u, az}, {bx, o, bz}, {ax, o, az}};
        for (double[] q : p) n.ecke(q[0] + x, q[1], q[2] + z, nx, 0, nz, f);
    }
}
