package io.github.laurenciusmd.ruderapp;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Verlauf der Elbe aus OpenStreetMap, vorbereitet von werkzeuge/elbe.py.
 * Szene: x nach Westen, z nach Norden. So liegt links im Bild auch links in Fahrtrichtung.
 */
final class Strecke {
    static final double SCHRITT = 20;

    final int punkte;
    private final float[] x, z, links, rechts;
    private final byte[] dichteLinks, dichteRechts;
    /** Je Baum: Stelle, x, z, Größe. Je Haus: Stelle, Höhe. */
    final float[][] baeume, haeuser;
    final byte[] baumArt, hausArt;
    final float[][] ecken;

    Strecke(InputStream quelle) throws IOException {
        try (DataInputStream d = new DataInputStream(new BufferedInputStream(quelle, 1 << 16))) {
            punkte = d.readInt();
            x = new float[punkte];
            z = new float[punkte];
            links = new float[punkte];
            rechts = new float[punkte];
            dichteLinks = new byte[punkte];
            dichteRechts = new byte[punkte];
            for (int i = 0; i < punkte; i++) {
                x[i] = -d.readFloat();
                z[i] = d.readFloat();
                links[i] = d.readFloat();
                rechts[i] = d.readFloat();
                dichteLinks[i] = d.readByte();
                dichteRechts[i] = d.readByte();
            }
            int n = d.readInt();
            baeume = new float[n][];
            baumArt = new byte[n];
            for (int i = 0; i < n; i++) {
                float s = d.readFloat(), ost = d.readFloat(), nord = d.readFloat();
                baumArt[i] = d.readByte();
                baeume[i] = new float[] {s, -ost, nord, d.readFloat()};
            }
            n = d.readInt();
            haeuser = new float[n][];
            hausArt = new byte[n];
            ecken = new float[n][];
            for (int i = 0; i < n; i++) {
                float s = d.readFloat();
                hausArt[i] = d.readByte();
                haeuser[i] = new float[] {s, d.readFloat()};
                ecken[i] = new float[2 * d.readByte()];
                for (int k = 0; k < ecken[i].length; k += 2) {
                    ecken[i][k] = -d.readFloat();
                    ecken[i][k + 1] = d.readFloat();
                }
            }
        }
    }

    double laenge() {
        return (punkte - 1) * SCHRITT;
    }

    private int feld(double s) {
        return Math.max(0, Math.min(punkte - 2, (int) (s / SCHRITT)));
    }

    /** Weiche Kurve durch vier Nachbarpunkte. */
    private double kurve(float[] w, double s) {
        int i = feld(s);
        double t = Math.max(0, Math.min(1, s / SCHRITT - i));
        double a = w[Math.max(0, i - 1)], b = w[i], c = w[i + 1], d = w[Math.min(punkte - 1, i + 2)];
        return b + 0.5 * t * (c - a + t * (2 * a - 5 * b + 4 * c - d + t * (3 * (b - c) + d - a)));
    }

    double x(double s) {
        return kurve(x, s);
    }

    double z(double s) {
        return kurve(z, s);
    }

    double richtung(double s) {
        double a = Math.max(0, Math.min(laenge() - 4, s - 2)), b = a + 4;
        return Math.atan2(x(b) - x(a), z(b) - z(a));
    }

    /** Ort neben der Fahrlinie, quer ist nach links positiv. */
    double[] ort(double s, double quer) {
        double a = richtung(s);
        return new double[] {x(s) + quer * Math.cos(a), z(s) - quer * Math.sin(a)};
    }

    /** Abstand vom Boot zum Ufer. */
    double ufer(double s, int seite) {
        float[] w = seite > 0 ? links : rechts;
        int i = feld(s);
        double t = Math.max(0, Math.min(1, s / SCHRITT - i));
        return w[i] + (w[i + 1] - w[i]) * t;
    }

    /** Bebauung, 0 = freie Landschaft, 1 = Stadt. */
    double stadt(double s, int seite) {
        byte[] w = seite > 0 ? dichteLinks : dichteRechts;
        int i = feld(s);
        double t = Math.max(0, Math.min(1, s / SCHRITT - i));
        return Fahrt.weich((w[i] + (w[i + 1] - w[i]) * t - 8) / 40.0);
    }

    /** Höhe des Geländes im Abstand d vom Ufer: Wiesen steigen flach an, in der Stadt steht eine Ufermauer. */
    double hoehe(double s, double d, int seite) {
        if (d <= 0) return 0.3 * d;
        double wiese = 0.25 + 1.9 * (1 - Math.exp(-d / 14)) + 0.012 * d + 0.25 * Math.sin(s * 0.05 + d * 0.2) * Math.min(1, d / 10);
        double mauer = 3.0 * Math.min(1, d / 1.2) + 0.010 * d;
        double k = stadt(s, seite);
        return wiese + (mauer - wiese) * k;
    }

    /** Geländehöhe an einem Ort in der Nähe der Stelle s. */
    double boden(double s, double ortX, double ortZ) {
        double a = richtung(s), quer = (ortX - x(s)) * Math.cos(a) - (ortZ - z(s)) * Math.sin(a);
        int seite = quer > 0 ? 1 : -1;
        return hoehe(s, Math.abs(quer) - ufer(s, seite), seite);
    }
}
