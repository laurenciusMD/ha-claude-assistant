package io.github.laurenciusmd.ruderapp;

import android.opengl.GLES30;

/**
 * Rennboot mit Ruderer, aus einfachen Körpern zusammengesetzt.
 * Boot-Koordinaten: +z zeigt zum Bug, y nach oben. Der Ruderer blickt zum Heck.
 */
final class Boot {
    private static final float[] WEISS = {1, 1, 1};
    private static final int HAUT = 0xD9A07E, TRIKOT = 0x2FA79A, HOSE = 0x1E2A3A, HAAR = 0x3A2A22;
    private static final int METALL = 0xB9C2C8, SCHAFT = 0x2C3138, BLATT = 0xF2EEE4, SCHUH = 0xE8E4DA;

    private final int zylinder, kugel, rumpf, blatt, ende;
    private final float[] lage = new float[16];
    private float[] boot;
    private int uLage, uFarbe;
    /** Letzter Ort der Blätter in Boot-Koordinaten, für die Wirbel. */
    final double[][] blattOrt = {new double[3], new double[3]};

    Boot(Netz n) {
        zylinder = n.ecken();
        n.kegel(0, 0, 0, 1, 1, 1, 10, WEISS, WEISS);
        kugel = n.ecken();
        n.kugel(0, 0, 0, 1, 1, 12, 8, 0, WEISS);
        rumpf = n.ecken();
        baueRumpf(n);
        blatt = n.ecken();
        n.quader(-0.5, -0.5, -0.5, 0.5, 0.5, 0.5, WEISS);
        ende = n.ecken();
    }

    private static void baueRumpf(Netz n) {
        int laengs = 28, quer = 8;
        float[] hell = {0.93f, 0.92f, 0.88f}, streifen = {0.16f, 0.60f, 0.56f}, deck = {0.80f, 0.79f, 0.75f}, innen = {0.13f, 0.15f, 0.18f};
        for (int i = 0; i < laengs; i++) {
            double za = -4 + 8.0 * i / laengs, zb = -4 + 8.0 * (i + 1) / laengs;
            for (int k = 0; k < quer; k++) {
                float[] f = k == 0 || k == quer - 1 ? streifen : hell;
                double[] a = spant(za, k, quer), b = spant(zb, k, quer), c = spant(zb, k + 1, quer), d = spant(za, k + 1, quer);
                n.dreieck(a, c, b, f, false);
                n.dreieck(a, d, c, f, false);
            }
            boolean offen = (za + zb) / 2 > -1 && (za + zb) / 2 < 0.8;
            n.dreieck(spant(za, 0, quer), spant(zb, 0, quer), spant(zb, quer, quer), offen ? innen : deck, true);
            n.dreieck(spant(za, 0, quer), spant(zb, quer, quer), spant(za, quer, quer), offen ? innen : deck, true);
        }
    }

    private static double[] spant(double z, int k, int quer) {
        double t = Math.abs(z) / 4, b = 0.17 * (1 - Math.pow(t, 2.4)) + 0.004;
        double a = Math.PI * k / quer;
        return new double[] {b * Math.cos(a), 0.19 + 0.05 * t * t - Math.sin(a) * (0.27 - 0.12 * t * t), z};
    }

    void zeichne(float[] bootLage, int ortLage, int ortFarbe, Fahrt fahrt, double zeit) {
        boot = bootLage;
        uLage = ortLage;
        uFarbe = ortFarbe;
        GLES30.glUniformMatrix4fv(uLage, 1, false, boot, 0);
        farbe(0xFFFFFF);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, rumpf, blatt - rumpf);

        double s = fahrt.zug(), tief = fahrt.eingetaucht();
        // Erst drücken die Beine, dann schwingt der Rücken, zuletzt ziehen die Arme.
        double beine = Fahrt.weich(s / 0.72), ruecken = Fahrt.weich((s - 0.25) / 0.65);
        double neigung = Math.toRadians(27 - 42 * ruecken), atem = 0.004 * Math.sin(zeit * 1.6);
        double[] huefte = {0, 0.33, -0.25 + 0.53 * beine};
        double[] hals = {0, huefte[1] + 0.52 * Math.cos(neigung) + atem, huefte[2] - 0.52 * Math.sin(neigung)};
        double winkel = Math.toRadians(56 - 78 * s);

        // Rumpf des Ruderers
        double[] taille = misch(huefte, hals, 0.42), brust = misch(huefte, hals, 0.78);
        kugelAn(huefte, 0.155, 0.12, 0.14, HOSE);
        kugelAn(taille, 0.135, 0.17, 0.10, TRIKOT);
        kugelAn(brust, 0.175, 0.17, 0.115, TRIKOT);
        double[] kopf = {0, hals[1] + 0.19, hals[2] - 0.03 - 0.10 * Math.sin(neigung)};
        stab(hals, kopf, 0.05, HAUT);
        kugelAn(kopf, 0.083, 0.115, 0.098, HAUT);
        kugelAn(new double[] {0, kopf[1] + 0.035, kopf[2] + 0.022}, 0.09, 0.095, 0.098, HAAR);
        stab(new double[] {-0.12, 0.27, huefte[2]}, new double[] {0.12, 0.27, huefte[2]}, 0.035, SCHAFT);

        for (int i = 0; i < 2; i++) {
            int seite = i == 0 ? -1 : 1;
            double[] dolle = {seite * 0.8, 0.42, -0.05};
            double senk = Math.toRadians(8.5 + 5.7 * tief);
            double[] richt = {seite * Math.cos(winkel) * Math.cos(senk), -Math.sin(senk), Math.sin(winkel) * Math.cos(senk)};
            double[] griff = plus(dolle, richt, -0.88), spitze = plus(dolle, richt, 1.72);
            stab(new double[] {seite * 0.15, 0.2, -0.45}, dolle, 0.012, METALL);
            stab(new double[] {seite * 0.15, 0.2, 0.25}, dolle, 0.012, METALL);
            stab(griff, spitze, 0.019, SCHAFT);
            blattAn(spitze, richt, tief, seite);
            blattOrt[i] = plus(dolle, richt, 1.93);

            double[] schulter = {seite * 0.185, hals[1] - 0.05, hals[2]};
            double[] hand = plus(griff, richt, 0.05);
            double[] ellbogen = gelenk(schulter, hand, 0.30, 0.29, new double[] {seite * 0.7, -0.5, 0.6});
            kugelAn(schulter, 0.062, 0.062, 0.062, TRIKOT);
            stab(schulter, ellbogen, 0.043, HAUT);
            kugelAn(ellbogen, 0.042, 0.042, 0.042, HAUT);
            stab(ellbogen, hand, 0.034, HAUT);
            kugelAn(hand, 0.045, 0.04, 0.045, HAUT);

            double[] bein = {seite * 0.085, huefte[1], huefte[2]}, fuss = {seite * 0.09, 0.27, -0.57};
            double[] knie = gelenk(bein, fuss, 0.445, 0.43, new double[] {seite * 0.22, 1, 0});
            stab(bein, misch(bein, knie, 0.55), 0.078, HOSE);
            stab(misch(bein, knie, 0.5), knie, 0.064, HAUT);
            kugelAn(knie, 0.062, 0.062, 0.062, HAUT);
            stab(knie, fuss, 0.047, HAUT);
            kugelAn(new double[] {fuss[0], fuss[1] + 0.03, fuss[2] - 0.03}, 0.05, 0.105, 0.05, SCHUH);
        }
    }

    /** Blatt senkrecht im Wasser, beim Vorrollen flach gedreht. */
    private void blattAn(double[] ort, double[] richt, double tief, int seite) {
        double dreh = Math.toRadians(8 + 82 * tief);
        double[] oben = {0, 1, 0};
        double[] quer = norm(kreuz(richt, oben)), hoch = kreuz(quer, richt);
        double[] a = new double[3], b = new double[3];
        for (int i = 0; i < 3; i++) {
            a[i] = quer[i] * Math.cos(dreh) + hoch[i] * Math.sin(dreh);
            b[i] = -quer[i] * Math.sin(dreh) + hoch[i] * Math.cos(dreh);
        }
        setze(richt, 0.46, a, 0.22, b, 0.018, plus(ort, richt, 0.2));
        farbe(BLATT);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, blatt, ende - blatt);
        setze(richt, 0.10, a, 0.225, b, 0.022, plus(ort, richt, 0.36));
        farbe(TRIKOT);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, blatt, ende - blatt);
    }

    private void stab(double[] a, double[] b, double r, int f) {
        double[] y = {b[0] - a[0], b[1] - a[1], b[2] - a[2]};
        double l = Math.sqrt(y[0] * y[0] + y[1] * y[1] + y[2] * y[2]);
        double[] e = {y[0] / l, y[1] / l, y[2] / l};
        double[] x = norm(kreuz(e, Math.abs(e[1]) > 0.9 ? new double[] {0, 0, 1} : new double[] {0, 1, 0}));
        setze(x, r, e, l, kreuz(x, e), r, a);
        farbe(f);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, zylinder, kugel - zylinder);
    }

    private void kugelAn(double[] p, double x, double y, double z, int f) {
        setze(new double[] {1, 0, 0}, x, new double[] {0, 1, 0}, y, new double[] {0, 0, 1}, z, p);
        farbe(f);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, kugel, rumpf - kugel);
    }

    private final float[] eigen = new float[16];

    private void setze(double[] x, double a, double[] y, double b, double[] z, double c, double[] p) {
        for (int i = 0; i < 3; i++) {
            eigen[i] = (float) (x[i] * a);
            eigen[4 + i] = (float) (y[i] * b);
            eigen[8 + i] = (float) (z[i] * c);
            eigen[12 + i] = (float) p[i];
        }
        eigen[15] = 1;
        android.opengl.Matrix.multiplyMM(lage, 0, boot, 0, eigen, 0);
        GLES30.glUniformMatrix4fv(uLage, 1, false, lage, 0);
    }

    private void farbe(int f) {
        GLES30.glUniform3f(uFarbe, (f >> 16 & 255) / 255f, (f >> 8 & 255) / 255f, (f & 255) / 255f);
    }

    /** Knie oder Ellbogen zwischen zwei Punkten, gebeugt in Richtung zeigt. */
    static double[] gelenk(double[] a, double[] b, double l1, double l2, double[] zeigt) {
        double[] d = {b[0] - a[0], b[1] - a[1], b[2] - a[2]};
        double l = Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
        double[] e = {d[0] / l, d[1] / l, d[2] / l};
        double k = Math.min(l, (l1 + l2) * 0.999), x = (l1 * l1 - l2 * l2 + k * k) / (2 * k);
        double h = Math.sqrt(Math.max(0, l1 * l1 - x * x));
        double p = zeigt[0] * e[0] + zeigt[1] * e[1] + zeigt[2] * e[2];
        double[] q = norm(new double[] {zeigt[0] - p * e[0], zeigt[1] - p * e[1], zeigt[2] - p * e[2]});
        return new double[] {a[0] + e[0] * x + q[0] * h, a[1] + e[1] * x + q[1] * h, a[2] + e[2] * x + q[2] * h};
    }

    private static double[] plus(double[] a, double[] r, double k) {
        return new double[] {a[0] + r[0] * k, a[1] + r[1] * k, a[2] + r[2] * k};
    }

    private static double[] misch(double[] a, double[] b, double k) {
        return new double[] {a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k, a[2] + (b[2] - a[2]) * k};
    }

    private static double[] kreuz(double[] a, double[] b) {
        return new double[] {a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    private static double[] norm(double[] a) {
        double l = Math.max(1e-9, Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]));
        return new double[] {a[0] / l, a[1] / l, a[2] / l};
    }
}
