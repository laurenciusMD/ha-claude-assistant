package io.github.laurenciusmd.ruderapp;

import android.opengl.GLES30;
import android.opengl.Matrix;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Enten, Schwäne, Kraniche, Biber und springende Fische. Wann etwas kommt, bestimmt allein der Zufall. */
final class Tiere {
    interface Ring {
        void an(double x, double z);
    }

    static final int ENTE = 0, SCHWAN = 1, KRANICH = 2, BIBER = 3, FISCH = 4;
    /** Mittlere Wartezeit in Sekunden beim Rudern. */
    private static final double[] WARTEN = {75, 170, 210, 260, 55};

    private static final class Tier {
        int art, stufe, muster;
        /** s Stelle, q Abstand nach links, v und w die Geschwindigkeit längs und quer. */
        double s, q, y, v, w, hoch, alter, takt, groesse, ruhe, blick;
        boolean weg;
    }

    private final Strecke weg;
    private final Ring ring;
    private final Random zufall;
    private final double[] naechstes = new double[WARTEN.length];
    private final List<Tier> tiere = new ArrayList<>();
    private int erpel, ente, schwan, kranich, fluegel, biber, fisch, ende;
    private final float[] lage = new float[16];
    /** Nur zum Testen: Tiere kommen so viel häufiger. */
    double haeufig = 1;

    Tiere(Strecke weg, Ring ring, long start) {
        this.weg = weg;
        this.ring = ring;
        zufall = new Random(start);
        for (int i = 0; i < WARTEN.length; i++) naechstes[i] = pause(i) * 0.6;
    }

    private double pause(int art) {
        return -Math.log(1 - 0.98 * zufall.nextDouble()) * WARTEN[art];
    }

    private double zwischen(double a, double b) {
        return a + (b - a) * zufall.nextDouble();
    }

    void baue(Netz n) {
        erpel = n.ecken();
        ente(n, 0x8F9296, 0x5A3A2A, 0x1E6A48, 0xD8B030);
        ente = n.ecken();
        ente(n, 0x8A6A48, 0x7A5C3E, 0x7E6042, 0xB87838);
        schwan = n.ecken();
        float[] weiss = f(0xF2F0EA);
        n.ei(0, 0.16, 0, 0.27, 0.25, 0.55, 10, 6, weiss);
        n.ei(0, 0.30, -0.18, 0.24, 0.20, 0.42, 8, 5, weiss);
        double[][] hals = {{0, 0.22, 0.42}, {0, 0.46, 0.60}, {0, 0.72, 0.54}, {0, 0.92, 0.50}, {0, 1.0, 0.60}};
        for (int i = 0; i + 1 < hals.length; i++) n.stab(hals[i], hals[i + 1], 0.045, weiss);
        n.ei(0, 1.0, 0.62, 0.06, 0.065, 0.1, 8, 5, weiss);
        n.stab(new double[] {0, 0.99, 0.70}, new double[] {0, 0.95, 0.84}, 0.026, f(0xE07A30));
        kranich = n.ecken();
        float[] grau = f(0x7C8590), dunkel = f(0x2E3238);
        n.ei(0, 0, 0, 0.16, 0.15, 0.42, 8, 5, grau);
        n.stab(new double[] {0, 0.02, 0.35}, new double[] {0, 0.05, 1.0}, 0.035, dunkel);
        n.stab(new double[] {0, 0.05, 1.0}, new double[] {0, 0.03, 1.22}, 0.018, f(0xB8A890));
        n.stab(new double[] {0, 0, -0.35}, new double[] {0, -0.02, -1.05}, 0.022, dunkel);
        fluegel = n.ecken();
        // Fläche nach +x, von oben und unten sichtbar.
        double[] a = {0, 0, 0.22}, b = {0.62, 0.02, 0.26}, c = {1.15, 0, 0.02}, d = {0.6, 0.02, -0.2}, e = {0, 0, -0.24};
        n.dreieck(a, b, d, grau, false);
        n.dreieck(a, d, e, grau, false);
        n.dreieck(b, c, d, dunkel, false);
        biber = n.ecken();
        float[] pelz = f(0x6A452C);
        n.ei(0, 0.17, 0, 0.19, 0.18, 0.4, 9, 6, pelz);
        n.ei(0, 0.25, 0.42, 0.12, 0.115, 0.16, 8, 5, f(0x7A5236));
        n.ei(0, 0.22, 0.56, 0.05, 0.045, 0.05, 6, 4, f(0x2A1E18));
        for (int s = -1; s <= 1; s += 2) n.ei(s * 0.09, 0.35, 0.36, 0.03, 0.035, 0.02, 5, 4, pelz);
        n.ei(0, 0.08, -0.58, 0.1, 0.02, 0.26, 8, 4, f(0x35302E));
        fisch = n.ecken();
        n.ei(0, 0, 0, 0.055, 0.09, 0.27, 8, 6, f(0xB8C4C8));
        n.ei(0, 0.035, 0, 0.045, 0.07, 0.25, 8, 6, f(0x5C7078));
        n.dreieck(new double[] {0, 0, -0.22}, new double[] {0, 0.13, -0.4}, new double[] {0, -0.13, -0.4}, f(0xB06048), false);
        n.dreieck(new double[] {0, 0.08, 0.08}, new double[] {0, 0.17, -0.04}, new double[] {0, 0.07, -0.1}, f(0xB06048), false);
        ende = n.ecken();
    }

    private static float[] f(int farbe) {
        return Landschaft.rgb(farbe, 1);
    }

    private static void ente(Netz n, int koerper, int brust, int kopf, int schnabel) {
        n.ei(0, 0.07, 0, 0.13, 0.12, 0.25, 9, 6, f(koerper));
        n.ei(0, 0.08, 0.13, 0.105, 0.10, 0.12, 8, 5, f(brust));
        n.stab(new double[] {0, 0.13, -0.2}, new double[] {0, 0.2, -0.32}, 0.03, f(0x3A3634));
        n.stab(new double[] {0, 0.12, 0.17}, new double[] {0, 0.26, 0.2}, 0.04, f(kopf));
        n.ei(0, 0.29, 0.22, 0.062, 0.065, 0.08, 8, 5, f(kopf));
        n.stab(new double[] {0, 0.275, 0.28}, new double[] {0, 0.262, 0.37}, 0.022, f(schnabel));
    }

    /** @param stelle Ort des Bootes auf der Strecke */
    void schritt(double dt, double stelle, double tempo) {
        dt = Math.min(dt, 0.1);
        if (tempo > 0.4) {
            for (int i = 0; i < naechstes.length; i++) {
                naechstes[i] -= dt * haeufig;
                if (naechstes[i] > 0) continue;
                naechstes[i] = pause(i);
                erscheine(i, stelle);
            }
        }
        for (Tier t : tiere) {
            t.alter += dt;
            bewege(t, dt, stelle);
            if (Math.abs(t.s - stelle) > 420 || t.s < stelle - 25) t.weg = true;
        }
        tiere.removeIf(t -> t.weg);
    }

    private void erscheine(int art, double stelle) {
        if (stelle > weg.laenge() - 400) return;
        switch (art) {
            case ENTE:
            case SCHWAN: {
                int zahl = art == ENTE ? 2 + zufall.nextInt(5) : 1 + zufall.nextInt(3), seite = zufall.nextInt(3) == 0 ? 1 : -1;
                double s = stelle + zwischen(90, 150), platz = weg.ufer(s, seite) - 4, q = seite * Math.min(platz, zwischen(6, 15));
                double v = zwischen(-0.35, 0.3), w = seite * zwischen(0.02, 0.12);
                if (platz < 6) return;
                for (int i = 0; i < zahl; i++) {
                    Tier t = neu(art, s + i * zwischen(0.7, 1.5) + (art == SCHWAN ? i : 0), q + zwischen(-1.4, 1.4));
                    t.v = v * zwischen(0.8, 1.2);
                    t.w = w;
                    t.muster = i % 2;
                    // Manchmal folgen der Ente ihre Küken.
                    t.groesse = art == ENTE ? (zahl > 4 && i > 0 && v > 0 ? 0.6 : 1.35) : 1.25;
                    if (t.groesse < 1) t.muster = 1;
                }
                break;
            }
            case KRANICH: {
                int zahl = 5 + 2 * zufall.nextInt(5), seite = zufall.nextBoolean() ? 1 : -1;
                double s = stelle + zwischen(170, 260), h = zwischen(24, 36), w = -seite * zwischen(6.5, 8.5), v = zwischen(-3, 3), l = Math.hypot(v, w);
                for (int i = 0; i < zahl; i++) {
                    // Keil: jeder fliegt schräg hinter seinem Vorgänger.
                    double hinten = (i + 1) / 2 * 2.9 + zwischen(-0.4, 0.4), neben = (i % 2 == 0 ? 1 : -1) * ((i + 1) / 2) * 2.3 + zwischen(-0.4, 0.4);
                    Tier t = neu(art, s - v / l * hinten - w / l * neben, seite * 130 - w / l * hinten + v / l * neben);
                    t.v = v;
                    t.w = w;
                    t.y = h + zwischen(-0.6, 0.6);
                    t.groesse = 1.7;
                }
                break;
            }
            case BIBER: {
                double s = stelle + zwischen(75, 100), u = weg.ufer(s, 1);
                if (weg.stadt(s, 1) > 0.35 || u > 45) return;
                Tier t = neu(art, s, u + 2.2);
                t.groesse = 1.5;
                t.ruhe = zwischen(38, 60);
                break;
            }
            default: {
                int mal = zufall.nextInt(4) == 0 ? 2 : 1;
                double s = stelle + zwischen(7, 20), q = (zufall.nextBoolean() ? 1 : -1) * zwischen(3.8, 8);
                if (Math.abs(q) > weg.ufer(s, q > 0 ? 1 : -1) - 2) return;
                for (int i = 0; i < mal; i++) {
                    Tier t = neu(art, s + i * 1.6, q + i * 0.7);
                    t.ruhe = i * zwischen(0.8, 1.6);
                    t.v = zwischen(-1.2, 1.2);
                    t.w = zwischen(-1.3, 1.3);
                    t.hoch = zwischen(3.1, 4.3);
                    t.groesse = zwischen(1, 1.7);
                }
            }
        }
    }

    private Tier neu(int art, double s, double q) {
        Tier t = new Tier();
        t.art = art;
        t.s = s;
        t.q = q;
        t.takt = zufall.nextDouble() * 6.283;
        t.ruhe = zwischen(4, 15);
        tiere.add(t);
        return t;
    }

    private void platsch(Tier t) {
        double[] p = weg.ort(t.s, t.q);
        ring.an(p[0], p[1]);
    }

    private void bewege(Tier t, double dt, double stelle) {
        switch (t.art) {
            case ENTE:
            case SCHWAN: {
                // Kommt das Boot, weichen sie zur Seite aus.
                boolean nah = t.s - stelle < 16 && t.s - stelle > -8;
                double w = nah ? Math.signum(t.q) * 0.75 : t.w;
                if (Math.abs(t.q) > weg.ufer(t.s, t.q > 0 ? 1 : -1) - 3) w = -Math.signum(t.q) * 0.1;
                double soll = Math.atan2(w, t.v);
                t.blick += Math.IEEEremainder(soll - t.blick, 2 * Math.PI) * Math.min(1, dt * 1.5);
                t.s += t.v * dt;
                t.q += w * dt;
                t.y = 0.012 * Math.sin(t.alter * 2.1 + t.takt);
                // Gründeln: ab und zu taucht der Kopf ein paar Sekunden ein.
                t.ruhe -= dt;
                if (t.ruhe < -3 || nah) t.ruhe = zwischen(5, 25);
                double tief = t.art == ENTE && t.ruhe < 0 ? Math.sin(Math.min(1, -t.ruhe / 3) * Math.PI) : 0;
                t.hoch = 75 * Math.min(1, tief * 1.8);
                break;
            }
            case KRANICH:
                t.s += t.v * dt;
                t.q += t.w * dt;
                if (Math.abs(t.q) > 240) t.weg = true;
                break;
            case BIBER: biber(t, dt, stelle); break;
            default:
                if (t.stufe == 0) {
                    t.y = -1;
                    if (t.alter < t.ruhe) return;
                    t.stufe = 1;
                    t.alter = t.y = 0;
                    platsch(t);
                }
                t.s += t.v * dt;
                t.q += t.w * dt;
                t.y = t.hoch * t.alter - 4.905 * t.alter * t.alter;
                if (t.y < 0) {
                    platsch(t);
                    t.weg = true;
                }
        }
    }

    /** Sitzt am Ufer, springt hinein, schwimmt ein Stück und taucht ab. */
    private void biber(Tier t, double dt, double stelle) {
        double rand = weg.ufer(t.s, 1);
        if (t.stufe == 0) {
            t.y = weg.hoehe(t.s, t.q - rand, 1);
            if (t.s - stelle > t.ruhe) {
                t.blick = -1.2 + 0.4 * Math.sin(t.alter * 0.7);
                return;
            }
            t.blick = -Math.PI / 2;
            t.q -= 0.9 * dt;
            if (t.q < rand + 0.5) {
                t.stufe = 1;
                t.alter = 0;
                t.hoch = t.y;
            }
        } else if (t.stufe == 1) {
            t.q -= 2.6 * dt;
            t.y = t.hoch + 2.4 * t.alter - 4.905 * t.alter * t.alter;
            if (t.y < -0.1) {
                platsch(t);
                t.stufe = 2;
                t.alter = 0;
            }
        } else {
            double soll = -0.5;
            t.blick += (soll - t.blick) * Math.min(1, dt);
            t.s += 0.9 * Math.cos(t.blick) * dt;
            t.q += 0.9 * Math.sin(t.blick) * dt;
            t.y = -0.27 - 0.25 * Math.max(0, 0.6 - t.alter) - 0.5 * Math.max(0, t.alter - 9);
            if (t.stufe == 2 && t.alter > 9.2) {
                platsch(t);
                t.stufe = 3;
            }
            if (t.alter > 11) t.weg = true;
        }
    }

    void zeichne(int uLage, double bx, double bz, double zeit) {
        for (Tier t : tiere) {
            if (t.art == FISCH && t.stufe == 0) continue;
            double[] p = weg.ort(t.s, t.q);
            double w = t.art == KRANICH || t.art == FISCH ? Math.atan2(t.w, t.v) : t.blick;
            Matrix.setIdentityM(lage, 0);
            Matrix.translateM(lage, 0, (float) (p[0] - bx), (float) t.y, (float) (p[1] - bz));
            Matrix.rotateM(lage, 0, (float) Math.toDegrees(weg.richtung(t.s) + w), 0, 1, 0);
            float g = (float) t.groesse;
            Matrix.scaleM(lage, 0, g, g, g);
            if (t.art == ENTE) Matrix.rotateM(lage, 0, (float) t.hoch, 1, 0, 0);
            if (t.art == FISCH) Matrix.rotateM(lage, 0, (float) -Math.toDegrees(Math.atan2(t.hoch - 9.81 * t.alter, 2.2)), 1, 0, 0);
            if (t.art == BIBER && t.stufe == 1) Matrix.rotateM(lage, 0, (float) (t.alter * 60), 1, 0, 0);
            int von = t.art == ENTE ? (t.muster == 0 ? erpel : ente) : t.art == SCHWAN ? schwan : t.art == KRANICH ? kranich : t.art == BIBER ? biber : fisch;
            int bis = von == erpel ? ente : von == ente ? schwan : von == schwan ? kranich : von == kranich ? fluegel : von == biber ? fisch : ende;
            GLES30.glUniformMatrix4fv(uLage, 1, false, lage, 0);
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, von, bis - von);
            if (t.art != KRANICH) continue;
            // Kraniche schlagen langsam und gleiten zwischendurch.
            double gleiten = Fahrt.weich(0.5 + Math.sin(zeit * 0.5 + t.takt)), schlag = 34 * Math.sin(zeit * 7.5 + t.takt) * gleiten + 6;
            for (int s = 0; s < 2; s++) {
                float[] m = lage.clone();
                if (s == 1) Matrix.scaleM(m, 0, -1, 1, 1);
                Matrix.translateM(m, 0, 0.1f, 0.06f, 0);
                Matrix.rotateM(m, 0, (float) schlag, 0, 0, 1);
                GLES30.glUniformMatrix4fv(uLage, 1, false, m, 0);
                GLES30.glDrawArrays(GLES30.GL_TRIANGLES, fluegel, biber - fluegel);
            }
        }
    }
}
