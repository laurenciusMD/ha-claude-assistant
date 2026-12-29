package io.github.laurenciusmd.ruderapp;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Arrays;

/** Sammelt Dreiecke: Ort, Normale und Farbe, zusammen neun Zahlen je Ecke. */
final class Netz {
    static final int ZAHLEN = 9;
    private float[] daten = new float[1 << 16];
    private int n;

    int ecken() {
        return n / ZAHLEN;
    }

    FloatBuffer puffer() {
        FloatBuffer b = ByteBuffer.allocateDirect(n * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        b.put(daten, 0, n).position(0);
        return b;
    }

    void ecke(double x, double y, double z, double nx, double ny, double nz, float[] f) {
        if (n + ZAHLEN > daten.length) daten = Arrays.copyOf(daten, daten.length * 2);
        double[] w = {x, y, z, nx, ny, nz, f[0], f[1], f[2]};
        for (double v : w) daten[n++] = (float) v;
    }

    /** Dreieck mit einheitlicher Fläche, das gibt den facettierten Stil. */
    void dreieck(double[] a, double[] b, double[] c, float[] f, boolean nachOben) {
        double ux = b[0] - a[0], uy = b[1] - a[1], uz = b[2] - a[2];
        double vx = c[0] - a[0], vy = c[1] - a[1], vz = c[2] - a[2];
        double x = uy * vz - uz * vy, y = uz * vx - ux * vz, z = ux * vy - uy * vx;
        double l = Math.max(1e-9, Math.sqrt(x * x + y * y + z * z));
        if (nachOben && y < 0) l = -l;
        for (double[] p : new double[][] {a, b, c}) ecke(p[0], p[1], p[2], x / l, y / l, z / l, f);
    }

    /** Kegelstumpf mit weichen Normalen. */
    void kegel(double x, double y, double z, double r1, double r2, double h, int seiten, float[] unten, float[] oben) {
        double ny = (r1 - r2) / Math.max(h, 1e-6), l = Math.sqrt(1 + ny * ny);
        for (int i = 0; i < seiten; i++) {
            double[] a = {2 * Math.PI * i / seiten, 2 * Math.PI * (i + 1) / seiten};
            int[][] folge = {{0, 0}, {1, 0}, {1, 1}, {0, 0}, {1, 1}, {0, 1}};
            for (int k = 0; k < (r2 == 0 ? 3 : 6); k++) {
                double c = Math.cos(a[folge[k][0]]), s = Math.sin(a[folge[k][0]]);
                boolean o = folge[k][1] == 1;
                double r = o ? r2 : r1;
                ecke(x + r * c, y + (o ? h : 0), z + r * s, c / l, ny / l, s / l, o ? oben : unten);
            }
        }
    }

    /** Kugel, mit unruhe größer 0 wird daraus eine Baumkrone. */
    void kugel(double x, double y, double z, double r, double hoch, int breit, int hoehe, double unruhe, float[] f) {
        for (int j = 0; j < hoehe; j++) {
            for (int i = 0; i < breit; i++) {
                int[][] e = {{i, j}, {i + 1, j}, {i + 1, j + 1}, {i, j}, {i + 1, j + 1}, {i, j + 1}};
                for (int[] p : e) {
                    int spalte = p[0] % breit;
                    double t = Math.PI * p[1] / hoehe, a = 2 * Math.PI * spalte / breit;
                    double nx = Math.sin(t) * Math.cos(a), ny = Math.cos(t), nz = Math.sin(t) * Math.sin(a);
                    double k = r * (1 + unruhe * Math.sin(spalte * 2.4 + p[1] * 3.1 + x * 1.7 + z));
                    ecke(x + k * nx, y + k * hoch * ny, z + k * nz, nx, ny, nz, f);
                }
            }
        }
    }

    /** Gestreckte Kugel für Tiere. */
    void ei(double x, double y, double z, double rx, double ry, double rz, int breit, int hoehe, float[] f) {
        for (int j = 0; j < hoehe; j++) {
            for (int i = 0; i < breit; i++) {
                int[][] e = {{i, j}, {i + 1, j}, {i + 1, j + 1}, {i, j}, {i + 1, j + 1}, {i, j + 1}};
                for (int[] p : e) {
                    double t = Math.PI * p[1] / hoehe, a = 2 * Math.PI * p[0] / breit;
                    double nx = Math.sin(t) * Math.cos(a), ny = Math.cos(t), nz = Math.sin(t) * Math.sin(a);
                    double l = Math.sqrt(nx * nx / rx / rx + ny * ny / ry / ry + nz * nz / rz / rz);
                    ecke(x + rx * nx, y + ry * ny, z + rz * nz, nx / rx / l, ny / ry / l, nz / rz / l, f);
                }
            }
        }
    }

    /** Vierkantiger Stab zwischen zwei Punkten, für Träger, Seile, Hälse und Beine. */
    void stab(double[] a, double[] b, double r, float[] f) {
        double x = b[0] - a[0], y = b[1] - a[1], z = b[2] - a[2], l = Math.sqrt(x * x + y * y + z * z);
        x /= l;
        y /= l;
        z /= l;
        boolean steil = Math.abs(y) > 0.9;
        double hx = steil ? 1 : 0, hy = steil ? 0 : 1;
        double ux = y * 0 - z * hy, uy = z * hx, uz = x * hy - y * hx, m = Math.sqrt(ux * ux + uy * uy + uz * uz);
        ux /= m;
        uy /= m;
        uz /= m;
        double vx = y * uz - z * uy, vy = z * ux - x * uz, vz = x * uy - y * ux;
        double[][] n = {{ux, uy, uz}, {vx, vy, vz}, {-ux, -uy, -uz}, {-vx, -vy, -vz}};
        for (int i = 0; i < 4; i++) {
            double[] c = n[i], d = n[(i + 1) % 4], e = n[(i + 3) % 4];
            double[] p = {(c[0] + e[0]) * r, (c[1] + e[1]) * r, (c[2] + e[2]) * r}, q = {(c[0] + d[0]) * r, (c[1] + d[1]) * r, (c[2] + d[2]) * r};
            double[][] w = {a, a, b, a, b, b}, v = {p, q, q, p, q, p};
            for (int k = 0; k < 6; k++) ecke(w[k][0] + v[k][0], w[k][1] + v[k][1], w[k][2] + v[k][2], c[0], c[1], c[2], f);
        }
    }

    void quader(double x0, double y0, double z0, double x1, double y1, double z1, float[] f) {
        double[][] p = new double[8][];
        for (int i = 0; i < 8; i++) p[i] = new double[] {(i & 1) == 0 ? x0 : x1, (i & 2) == 0 ? y0 : y1, (i & 4) == 0 ? z0 : z1};
        int[][] q = {{0, 4, 6, 2}, {1, 3, 7, 5}, {2, 6, 7, 3}, {0, 1, 5, 4}, {0, 2, 3, 1}, {4, 5, 7, 6}};
        for (int[] s : q) {
            dreieck(p[s[0]], p[s[1]], p[s[2]], f, false);
            dreieck(p[s[0]], p[s[2]], p[s[3]], f, false);
        }
    }
}
