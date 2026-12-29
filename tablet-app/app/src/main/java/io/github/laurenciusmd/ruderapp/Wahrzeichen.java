package io.github.laurenciusmd.ruderapp;

import java.util.List;

/**
 * Brücken und Sehenswürdigkeiten, frei nachgebaut aus einfachen Körpern. Ort und Höhe stimmen, Einzelheiten sind vereinfacht.
 * Brücken: x quer zum Fluss (links positiv), z in Fahrtrichtung. Alles andere: x nach Westen, z nach Norden.
 */
final class Wahrzeichen {
    final double[][] ort;
    final double[] winkel;
    final int[] anfang;
    /** Hohe Bauwerke sieht man schon aus Kilometern Entfernung. */
    final double[] sicht;
    private final Netz n;
    private static final float[] STEIN = f(0xB9AC94), DUNKEL = f(0x8F8674), STAHL = f(0x59666C), BETON = f(0xB4B2AC), SCHIEFER = f(0x4C565C);
    private static final float[] FENSTER = f(0x343A44), LICHT = {2.4f, 1.6f, 0.7f};

    Wahrzeichen(Netz netz, List<Etappen.Ziel> ziele, Strecke weg) {
        n = netz;
        int k = ziele.size();
        ort = new double[k][];
        winkel = new double[k];
        anfang = new int[k + 1];
        sicht = new double[k];
        for (int i = 0; i < k; i++) {
            Etappen.Ziel z = ziele.get(i);
            anfang[i] = n.ecken();
            double l = weg.ufer(z.stelle, 1), r = weg.ufer(z.stelle, -1);
            boolean quer = z.ost == 0 && z.nord == 0;
            sicht[i] = z.hoch >= 45 ? 4500 : quer ? 1500 : 1100;
            if (quer) {
                ort[i] = new double[] {weg.x(z.stelle), 0, weg.z(z.stelle)};
                winkel[i] = weg.richtung(z.stelle);
                bruecke(z.art, -r, l, z.hoch);
            } else if (z.art.equals("faehre")) {
                double[] p = weg.ort(z.stelle, Math.max(10, l - 9));
                ort[i] = new double[] {p[0], 0, p[1]};
                winkel[i] = weg.richtung(z.stelle);
                faehre();
            } else if (z.art.equals("felsen")) {
                double[] p = weg.ort(z.stelle, l - 3);
                ort[i] = new double[] {p[0], 0, p[1]};
                winkel[i] = weg.richtung(z.stelle);
                felsen();
            } else {
                ort[i] = new double[] {-z.ost, Math.max(0.5, weg.boden(z.stelle, -z.ost, z.nord)) - 0.8, z.nord};
                bauwerk(z.art, z.hoch);
            }
        }
        anfang[k] = n.ecken();
    }

    private static float[] f(int farbe) {
        return Landschaft.rgb(farbe, 1);
    }

    private static double[] p(double x, double y, double z) {
        return new double[] {x, y, z};
    }

    /** Fahrbahn von Ufer zu Ufer mit Widerlagern, u ist die Unterkante. */
    private void bahn(double r, double l, double u, double o, double breit, float[] farbe) {
        n.quader(r - 60, u, -breit / 2, l + 60, o, breit / 2, farbe);
        n.quader(r - 62, 0, -breit / 2 - 0.5, r - 6, u, breit / 2 + 0.5, DUNKEL);
        n.quader(l + 6, 0, -breit / 2 - 0.5, l + 62, u, breit / 2 + 0.5, DUNKEL);
        for (int s = -1; s <= 1; s += 2) n.quader(r - 60, o + 0.9, s * breit / 2 - 0.06, l + 60, o + 1.05, s * breit / 2 + 0.06, STAHL);
        for (double x = r - 60; x < l + 60; x += 6) {
            for (int s = -1; s <= 1; s += 2) n.quader(x, o, s * breit / 2 - 0.05, x + 0.12, o + 1, s * breit / 2 + 0.05, STAHL);
        }
    }

    private void pfeiler(double x, double hoch, double breit, double dick, float[] farbe) {
        n.quader(x - dick, -1, -breit / 2, x + dick, hoch, breit / 2, farbe);
        n.quader(x - dick - 0.8, -1, -breit / 2 - 1.5, x + dick + 0.8, 1.2, breit / 2 + 1.5, DUNKEL);
    }

    private void bruecke(String art, double r, double l, int hoch) {
        double mitte = (r + l) / 2, weit = l - r;
        switch (art) {
            case "seilbruecke": {
                bahn(r, l, 9.5, 11.2, 15, BETON);
                double x = r + 8;
                for (int s = -1; s <= 1; s += 2) {
                    n.stab(p(x, 0, s * 9), p(x, hoch * 0.72, s * 1.6), 1.3, BETON);
                    for (int i = 1; i <= 9; i++) {
                        double t = i / 9.0;
                        n.stab(p(x, hoch * (0.62 + 0.34 * t), 0), p(x + (l + 20 - x) * t, 11.2, s * 6.8), 0.11, f(0xD8DADA));
                        n.stab(p(x, hoch * (0.62 + 0.34 * t), 0), p(x - 52 * t, 11.2, s * 6.8), 0.11, f(0xD8DADA));
                    }
                }
                n.quader(x - 1.6, hoch * 0.7, -1.8, x + 1.6, hoch, 1.8, BETON);
                break;
            }
            case "bogen": {
                bahn(r, l, 8.8, 10, 13, f(0x9AA49C));
                for (int s = -1; s <= 1; s += 2) {
                    for (int i = 0; i < 16; i++) {
                        double a = i / 16.0, b = (i + 1) / 16.0, ya = 3 + 80 * a * (1 - a), yb = 3 + 80 * b * (1 - b), xa = r + weit * a, xb = r + weit * b;
                        n.stab(p(xa, ya, s * 5.6), p(xb, yb, s * 5.6), 0.62, STAHL);
                        if (yb > 10.5) n.stab(p(xb, 10, s * 5.6), p(xb, yb, s * 5.6), 0.12, STAHL);
                    }
                }
                break;
            }
            case "hubbruecke": {
                bahn(r, l, 8, 9, 7, STAHL);
                fachwerk(r - 10, l + 10, 9, 7, 5.5);
                for (double x : new double[] {mitte - 24, mitte + 24}) {
                    if (Math.abs(x) < 10) x = x < 0 ? -14 : 14;
                    pfeiler(x, 8, 8, 2, STEIN);
                    for (int s = -1; s <= 1; s += 2) {
                        for (int q = -1; q <= 1; q += 2) n.stab(p(x + q * 2, 8, s * 3.6), p(x + q * 1.6, 30, s * 3.2), 0.28, STAHL);
                        for (double y = 10; y < 29; y += 4) n.stab(p(x - 2, y, s * 3.5), p(x + 2, y + 4, s * 3.4), 0.13, STAHL);
                    }
                    n.quader(x - 2.6, 29.5, -4.2, x + 2.6, 32, 4.2, STAHL);
                }
                break;
            }
            case "fachwerk":
                bahn(r, l, 9, 10.2, 10, STAHL);
                fachwerk(r - 10, l + 10, 10, 10, 9);
                for (double x = -20; x > r; x -= 58) pfeiler(x, 9, 11, 1.6, STEIN);
                break;
            case "steg":
                bahn(r, l, 9, 9.5, 4, f(0xC8C4B8));
                for (double x : new double[] {r + 2, l - 2}) {
                    for (int s = -1; s <= 1; s += 2) n.stab(p(x, 0, s * 3), p(x, 25, s * 1.6), 0.5, f(0xD8D6CE));
                }
                for (int s = -1; s <= 1; s += 2) {
                    for (int i = 0; i < 24; i++) {
                        double a = i / 24.0, b = (i + 1) / 24.0, ya = 25 - 54 * a * (1 - a), yb = 25 - 54 * b * (1 - b);
                        double xa = r + 2 + (weit - 4) * a, xb = r + 2 + (weit - 4) * b;
                        n.stab(p(xa, ya, s * 1.8), p(xb, yb, s * 1.8), 0.13, STAHL);
                        n.stab(p(xb, 9.5, s * 1.9), p(xb, yb, s * 1.8), 0.05, STAHL);
                    }
                }
                break;
            case "trog": {
                // Der Kanal liegt als breite Wanne quer über der Elbe.
                n.quader(r - 300, 10, -20, l + 160, 17.5, 20, f(0xA9ADA8));
                for (int s = -1; s <= 1; s += 2) {
                    n.quader(r - 300, 17.5, s * 20 - 0.1, l + 160, 18.7, s * 20 + 0.1, STAHL);
                    for (double x = r - 296; x < l + 160; x += 7) n.quader(x, 10.3, s * 20.4 - 0.4, x + 0.6, 17.3, s * 20.4 + 0.4, f(0x8B918E));
                }
                for (double x = l + 6; x > r - 300; x -= 52) if (Math.abs(x) > 12) pfeiler(x, 10, 40, 2, BETON);
                break;
            }
            default:
                bahn(r, l, 8.6, 10.4, 14, BETON);
                for (double x = -26; x > r; x -= 55) pfeiler(x, 8.6, 13, 1.3, BETON);
        }
    }

    private void fachwerk(double r, double l, double y, double h, double breit) {
        double feld = 9;
        for (int s = -1; s <= 1; s += 2) {
            double z = s * breit / 2;
            n.stab(p(r, y + h, z), p(l, y + h, z), 0.28, STAHL);
            boolean auf = true;
            for (double x = r; x + feld <= l; x += feld, auf = !auf) {
                n.stab(p(x, auf ? y : y + h, z), p(x + feld, auf ? y + h : y, z), 0.2, STAHL);
                n.stab(p(x, y, z), p(x, y + h, z), 0.15, STAHL);
            }
        }
        for (double x = r; x <= l; x += feld) n.stab(p(x, y + h, -breit / 2), p(x, y + h, breit / 2), 0.15, STAHL);
    }

    private void satteldach(double x0, double x1, double z0, double z1, double y, double h, float[] dach, float[] giebel) {
        double m = (z0 + z1) / 2;
        double[] a = p(x0, y, z0), b = p(x1, y, z0), c = p(x1, y, z1), d = p(x0, y, z1), e = p(x0, y + h, m), g = p(x1, y + h, m);
        n.dreieck(a, b, g, dach, true);
        n.dreieck(a, g, e, dach, true);
        n.dreieck(d, c, g, dach, true);
        n.dreieck(d, g, e, dach, true);
        n.dreieck(a, e, d, giebel, false);
        n.dreieck(b, c, g, giebel, false);
    }

    private void turm(double x, double z, double b, double h, double spitze, int ecken, float[] wand, float[] dach) {
        n.quader(x - b, 0, z - b, x + b, h, z + b, wand);
        for (double y = h * 0.45; y < h - 3; y += h * 0.22) {
            for (int s = -1; s <= 1; s += 2) {
                n.quader(x + s * b * 0.45 - b * 0.14, y, z - b - 0.1, x + s * b * 0.45 + b * 0.14, y + h * 0.1, z + b + 0.1, FENSTER);
                n.quader(x - b - 0.1, y, z + s * b * 0.45 - b * 0.14, x + b + 0.1, y + h * 0.1, z + s * b * 0.45 + b * 0.14, FENSTER);
            }
        }
        n.quader(x - b * 1.06, h - 0.6, z - b * 1.06, x + b * 1.06, h, z + b * 1.06, dach);
        n.kegel(x, h, z, b * 1.15, 0, spitze, ecken, dach, dach);
    }

    private void bauwerk(String art, int h) {
        switch (art) {
            case "dom": dom(h); break;
            case "doppelturm":
                satteldach(-30, 14, -8, 8, 16, 11, f(0x7A4A3C), STEIN);
                n.quader(-30, 0, -8, 14, 16, 8, STEIN);
                for (double x = -27; x < 10; x += 6) n.quader(x, 4, -8.1, x + 1.6, 13, 8.1, FENSTER);
                turm(18, -5.5, 4.4, h * 0.66, h * 0.34, 8, STEIN, SCHIEFER);
                turm(18, 5.5, 4.4, h * 0.66, h * 0.34, 8, STEIN, SCHIEFER);
                break;
            case "kirche":
                n.quader(-18, 0, -5.5, 8, 9, 5.5, STEIN);
                satteldach(-18, 8, -5.5, 5.5, 9, 7, f(0x84483A), STEIN);
                for (double x = -15; x < 6; x += 5) n.quader(x, 3, -5.6, x + 1.2, 7.5, 5.6, FENSTER);
                turm(11, 0, 3.4, h * 0.62, h * 0.38, 8, STEIN, SCHIEFER);
                break;
            case "turm": turm(0, 0, 4.5, h * 0.7, h * 0.3, 8, f(0xA8806A), f(0x7A4A3C)); break;
            case "aussicht":
                n.quader(-3, 0, -3, 3, h - 12, 3, f(0xC2B8A2));
                n.quader(-3.6, h - 12, -3.6, 3.6, h - 10.5, 3.6, BETON);
                n.kegel(0, h - 10.5, 0, 3.6, 2.6, 7.5, 8, LICHT, f(0xCDE0E0));
                n.kegel(0, h - 3, 0, 2.6, 0, 3, 8, f(0xCDE0E0), LICHT);
                break;
            case "zitadelle": zitadelle(h); break;
            case "kegel":
                // Der Jahrtausendturm ist ein schiefer Holzkegel mit Rampe außen herum.
                for (int i = 0; i < 12; i++) {
                    double a = i / 12.0, r = 24 * (1 - a) + 2.4 * a;
                    n.kegel(6 * a, h * 0.9 * a, 0, r, 24 * (1 - a - 1 / 12.0) + 2.4 * (a + 1 / 12.0), h * 0.9 / 12, 18, f(i % 2 == 0 ? 0xA88458 : 0x94724A), f(0xBE9A6C));
                    n.kegel(6 * a, h * 0.9 * a, 0, r + 1, r + 1, 0.7, 18, f(0xD8C8A8), f(0xD8C8A8));
                }
                n.stab(p(6, h * 0.88, 0), p(6.3, h, 0), 0.4, STAHL);
                break;
            case "mast":
                n.kegel(0, 0, 0, 2, 0.6, h, 6, f(0xD8D4CC), f(0xC84A3A));
                n.quader(-0.6, h - 1, -0.6, 0.6, h, 0.6, new float[] {3, 0.5f, 0.3f});
                break;
            case "dampfer":
                n.ei(0, 2.2, 0, 4, 2.4, 31, 12, 6, f(0x2E3338));
                n.quader(-3.6, 3.3, -26, 3.6, 3.7, 26, f(0xA88C64));
                n.quader(-2.6, 3.7, -9, 2.6, 6.6, 12, f(0xE4DFD0));
                for (int s = -1; s <= 1; s += 2) n.quader(s * 5.2 - 1.6, 1.4, -5, s * 5.2 + 1.6, 6, 5, f(0xE4DFD0));
                n.kegel(0, 6, 3, 1, 1, 9, 10, f(0x26282B), f(0x26282B));
                n.kegel(0, 13, 3, 1.05, 1.05, 1, 10, f(0xC8402E), f(0xC8402E));
                break;
            default: // Schiffmühle
                n.quader(-5, 0.6, -8, 1, 2, 8, f(0x5E4632));
                n.quader(-4.4, 2, -6, 0.4, 5.6, 6, f(0x8A6A48));
                satteldach(-4.8, 0.8, -6.5, 6.5, 5.6, 3, f(0x4E3C2E), f(0x8A6A48));
                for (int i = 0; i < 12; i++) {
                    double a = Math.PI * i / 6;
                    n.stab(p(3, 2.4, 0), p(3, 2.4 + 2.6 * Math.sin(a), 2.6 * Math.cos(a)), 0.12, f(0x5E4632));
                    n.quader(1.4, 2.3 + 2.4 * Math.sin(a), 2.4 * Math.cos(a) - 0.15, 4.6, 2.7 + 2.4 * Math.sin(a), 2.4 * Math.cos(a) + 0.15, f(0x6E543C));
                }
        }
    }

    /** Der Chor zeigt nach Osten zur Elbe, die beiden Türme stehen im Westen. */
    private void dom(int h) {
        float[] dach = f(0x55625F);
        n.quader(-44, 0, -17, 40, 15, 17, STEIN);
        for (int s = -1; s <= 1; s += 2) {
            double[] a = p(-44, 15, s * 17), b = p(40, 15, s * 17), c = p(40, 21, s * 7.5), d = p(-44, 21, s * 7.5);
            n.dreieck(a, b, c, dach, true);
            n.dreieck(a, c, d, dach, true);
        }
        n.quader(-44, 15, -7.5, 40, 32, 7.5, STEIN);
        satteldach(-44, 42, -8, 8, 32, 15, dach, STEIN);
        n.quader(-20, 0, -26, -4, 30, 26, STEIN);
        double[][] q = {p(-20.5, 30, 0), p(-3.5, 30, 0)};
        for (int s = -1; s <= 1; s += 2) {
            double[] a = p(-20.5, 30, s * 26), b = p(-3.5, 30, s * 26), f0 = p(-12, 45, s * 26), g = p(-12, 45, 0);
            n.dreieck(a, f0, g, dach, true);
            n.dreieck(a, g, q[0], dach, true);
            n.dreieck(b, f0, g, dach, true);
            n.dreieck(b, g, q[1], dach, true);
            n.dreieck(a, b, f0, STEIN, false);
            n.quader(-14.6, 9, s * 26 - 0.2, -9.4, 27, s * 26 + 0.2, FENSTER);
            for (double x = -40; x < 38; x += 8) {
                n.quader(x - 0.8, 0, s * 18.5 - 1.6, x + 0.8, 18, s * 18.5 + 1.6, DUNKEL);
                n.kegel(x, 18, s * 18.5, 1.1, 0, 4, 4, DUNKEL, DUNKEL);
                n.stab(p(x, 17, s * 18), p(x, 26, s * 7.6), 0.5, DUNKEL);
                n.quader(x + 2.4, 4, s * 17 - 0.15, x + 5.6, 12.5, s * 17 + 0.15, FENSTER);
                n.quader(x + 2.4, 19.5, s * 7.5 - 0.15, x + 5.6, 29.5, s * 7.5 + 0.15, FENSTER);
            }
            // Chortürme
            n.quader(-41, 0, s * 13 - 3.6, -33, 36, s * 13 + 3.6, STEIN);
            n.kegel(-37, 36, s * 13, 4.6, 0, 7, 4, dach, dach);
            // Westtürme mit Achteck und Steinspitze
            double z = s * 12.5;
            n.quader(40, 0, z - 8, 56, h * 0.62, z + 8, STEIN);
            for (int e = 0; e < 4; e++) {
                double y = 12 + e * 14;
                for (int t = -1; t <= 1; t += 2) {
                    n.quader(39.8, y, z + t * 3.4 - 1.2, 56.2, y + 9, z + t * 3.4 + 1.2, FENSTER);
                    n.quader(48 + t * 3.4 - 1.2, y, z - 8.2, 48 + t * 3.4 + 1.2, y + 9, z + 8.2, FENSTER);
                }
                n.quader(39.5, y + 10.6, z - 8.5, 56.5, y + 11.4, z + 8.5, DUNKEL);
            }
            for (int i = 0; i < 4; i++) n.kegel(i < 2 ? 41 : 55, h * 0.62, z + (i % 2 == 0 ? -7 : 7), 1.4, 0, 9, 4, DUNKEL, DUNKEL);
            n.kegel(48, h * 0.62, z, 7, 6.4, h * 0.13, 8, STEIN, STEIN);
            n.kegel(48, h * 0.75, z, 6.8, 0, h * 0.25, 8, DUNKEL, STEIN);
        }
        n.quader(42, 0, -5, 54, 44, 5, STEIN);
        satteldach(42, 54, -5, 5, 44, 12, dach, STEIN);
        n.kegel(-12, 44, 0, 1.6, 0, 20, 8, dach, dach);
        for (int k = 0; k < 2; k++) {
            n.kegel(-44, k * 15, 0, k == 0 ? 16 : 7.5, k == 0 ? 16 : 7.5, k == 0 ? 15 : 17, 10, STEIN, STEIN);
            n.kegel(-44, k == 0 ? 15 : 32, 0, k == 0 ? 16.5 : 8, k == 0 ? 7 : 0, k == 0 ? 5 : 14, 10, dach, dach);
        }
        for (int i = 0; i < 5; i++) {
            double a = Math.PI * (0.5 + (i + 0.5) / 5), x = -44 + 16 * Math.cos(a), z = 16 * Math.sin(a);
            n.stab(p(x, 4, z), p(x, 12, z), 1.1, LICHT);
        }
    }

    /** Hundertwassers rosa Haus mit goldenen Kugeln. */
    private void zitadelle(int h) {
        float[] rosa = f(0xD88C8C), gold = f(0xE8B83C);
        double[][] t = {{-26, -20, 16}, {-26, 20, 18}, {26, -20, 20}, {26, 20, 17}, {0, -22, 14}, {0, 22, 15}};
        for (double[] b : t) {
            n.quader(b[0] - 13, 0, b[1] - 10, b[0] + 13, b[2], b[1] + 10, rosa);
            for (int i = 0; i < 24; i++) {
                double x = b[0] - 11 + i % 6 * 4, y = 2 + i / 6 * 3.4;
                float[] w = i * 7 % 5 == 0 ? LICHT : FENSTER;
                n.quader(x, y, b[1] - 10.1, x + 1.3, y + 1.8, b[1] + 10.1, w);
                n.quader(b[0] - 13.1, y, b[1] - 9 + i % 6 * 3.1, b[0] + 13.1, y + 1.8, b[1] - 7.8 + i % 6 * 3.1, w);
            }
            n.kugel(b[0] - 8, b[2] + 1.6, b[1], 1.8, 1, 6, 4, 0.1, f(0x4C6E3C));
        }
        for (double[] k : new double[][] {{-34, -24, h}, {34, 24, h - 3}, {-20, 26, h - 6}}) {
            n.kegel(k[0], 0, k[1], 3, 2.6, k[2] - 3, 10, rosa, rosa);
            n.kugel(k[0], k[2] - 1.4, k[1], 2.4, 1, 10, 8, 0, gold);
        }
    }

    private void faehre() {
        n.quader(-7, 0.1, -3.2, 7, 0.9, 3.2, f(0x35506A));
        n.quader(-6.6, 0.9, -2.9, 6.6, 1, 2.9, f(0x8C8A84));
        n.quader(-1.3, 1, 1.4, 1.3, 3.4, 2.9, f(0xE8E4DA));
        n.quader(-1.1, 2.2, 1.35, 1.1, 3, 2.95, LICHT);
        for (int s = -1; s <= 1; s += 2) {
            n.quader(-6.6, 1.8, s * 2.9 - 0.04, 6.6, 1.9, s * 2.9 + 0.04, f(0xE8E4DA));
            n.dreieck(p(s * 7, 0.9, -2.4), p(s * 7, 0.9, 2.4), p(s * 9.4, 1.5, 0), f(0x8C8A84), true);
        }
    }

    private void felsen() {
        java.util.Random r = new java.util.Random(4);
        for (int i = 0; i < 46; i++) {
            double g = 0.5 + 1.4 * r.nextDouble();
            n.kugel(5 - 11 * r.nextDouble(), 0.05, -40 + 80 * r.nextDouble(), g, 0.5, 6, 4, 0.22, f(r.nextBoolean() ? 0x8E7466 : 0x7A6A60));
        }
    }
}
