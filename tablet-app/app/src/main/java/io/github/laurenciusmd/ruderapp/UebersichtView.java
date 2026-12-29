package io.github.laurenciusmd.ruderapp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.view.View;
import java.util.Locale;

/** Startseite mit der nächsten Einheit und Auswertung nach dem Rudern. */
final class UebersichtView extends View {
    private static final int HELL = Color.rgb(0xDF, 0xE7, 0xE6), LEISE = Color.rgb(0xA9, 0xB8, 0xB6);
    private static final int AKZENT = Color.rgb(0x5F, 0xD6, 0xC4), LEER = Color.rgb(0x3A, 0x48, 0x4A), WARM = Color.rgb(0xF0, 0xB3, 0x54);

    private final float dp = getResources().getDisplayMetrics().density;
    private final TextPaint stift = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Typeface normal = Typeface.create("sans-serif-condensed", Typeface.NORMAL);
    private final Typeface kraeftig = Typeface.create("sans-serif-condensed-medium", Typeface.NORMAL);
    private Ablauf ablauf;
    private int versatz;

    private final Strecke weg;

    UebersichtView(Context context, Strecke weg) {
        super(context);
        this.weg = weg;
    }

    void zeige(Ablauf a, long minute) {
        ablauf = a;
        versatz = (int) (minute % AnzeigeView.VERSATZ.length);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (ablauf == null) return;
        c.drawColor(0xB8000000);
        c.translate(AnzeigeView.VERSATZ[versatz][0] * dp, AnzeigeView.VERSATZ[versatz][1] * dp);
        boolean quer = getWidth() > getHeight();
        float rand = 36 * dp, breite = getWidth() - 2 * rand, oben = 110 * dp;
        float links = quer ? breite * 0.5f : breite;
        float y = ablauf.phase == Ablauf.Phase.FERTIG ? auswertung(c, rand, oben, links) : naechste(c, rand, oben, links);
        y = fahrt(c, rand, y + 52 * dp, links, quer);
        if (quer) stand(c, rand + links + 56 * dp, oben, breite - links - 56 * dp);
        else stand(c, rand, y + 62 * dp, breite);
        String fuss = ablauf.phase == Ablauf.Phase.FERTIG ? "Zum Fortfahren tippen" : "Zieh einfach los. Die Einheit startet mit dem ersten Schlag.";
        String quelle = "Karte: © OpenStreetMap-Mitwirkende";
        stift.setTypeface(normal);
        stift.setTextSize(16 * dp);
        text(c, quelle, getWidth() - rand - stift.measureText(quelle), getHeight() - 14 * dp, 16, LEISE, normal);
        text(c, fuss, rand, getHeight() - rand, 26, AKZENT, normal);
    }

    private float naechste(Canvas c, float x, float y, float breite) {
        Fortschritt f = ablauf.stand;
        Trainingsplan p = ablauf.plan;
        text(c, f.heuteErledigt ? "Heute schon geschafft. Als Nächstes:" : "Nächste Einheit", x, y, 26, LEISE, normal);
        y += 78 * dp;
        text(c, p.name, x, y, 76, HELL, kraeftig);
        y += 46 * dp;
        String nummer = f.stelle < Trainingsplan.EINHEITEN ? ", Einheit " + (f.stelle + 1) + " von " + Trainingsplan.EINHEITEN : ", Erhaltung";
        text(c, p.sekunden() / 60 + " Minuten" + nummer, x, y, 32, HELL, normal);
        y = absatz(c, p.hinweis, x, y + 22 * dp, breite, 26, LEISE) + 44 * dp;
        balken(c, p, x, y, breite, p.sekunden(), 14 * dp);
        y += 50 * dp;
        Trainingsplan.Abschnitt haupt = p.abschnitte.get(1);
        text(c, haupt.name + ": " + haupt.von + " bis " + haupt.bis + " Züge pro Minute", x, y, 26, HELL, normal);
        if (f.heuteErledigt) {
            y = absatz(c, "Ein Ruhetag dazwischen tut gut und kostet keine Serie.", x, y + 18 * dp, breite, 26, WARM);
        }
        return y;
    }

    private float auswertung(Canvas c, float x, float y, float breite) {
        Fortschritt v = ablauf.vorher, f = ablauf.stand;
        Eintrag e = ablauf.letzter;
        text(c, ablauf.plan.name, x, y, 26, LEISE, normal);
        y += 74 * dp;
        text(c, e.erfuellt ? "Geschafft!" : "Gut gerudert", x, y, 70, HELL, kraeftig);
        y += 48 * dp;
        text(c, Texte.zeit(e.sekunden) + " Minuten, " + Texte.zahl(e.meter) + " m, " + Texte.zahl(e.schlaege) + " Schläge", x, y, 30, HELL, normal);
        y += 84 * dp;
        text(c, "+" + Texte.zahl(f.punkte - v.punkte) + " Punkte", x, y, 60, AKZENT, kraeftig);
        y += 46 * dp;
        int zeit = e.sekunden / 60 * Fortschritt.JE_MINUTE, rest = f.punkte - v.punkte - zeit;
        int elbe = (f.ziele - v.ziele) * Fortschritt.ZIEL;
        rest -= elbe;
        StringBuilder woher = new StringBuilder(zeit + " für die Zeit");
        if (rest % Fortschritt.WOCHE == Fortschritt.PLAN) woher.append(", ").append(Fortschritt.PLAN).append(" für den Plan");
        if (rest >= Fortschritt.WOCHE) woher.append(", ").append(Fortschritt.WOCHE).append(" für das Wochenziel");
        if (elbe > 0) woher.append(", ").append(elbe).append(" für die Elbe");
        text(c, woher.toString(), x, y, 26, LEISE, normal);
        if (f.level() > v.level()) {
            y += 56 * dp;
            text(c, "Level " + f.level() + " erreicht: " + f.levelName(), x, y, 34, WARM, kraeftig);
        }
        for (int i = Math.max(v.ziele, f.ziele - 2); i < f.ziele; i++) {
            y += 42 * dp;
            text(c, "Erreicht: " + ablauf.etappen.nummer(i).name, x, y, 28, HELL, normal);
        }
        for (Fortschritt.Abzeichen a : f.abzeichen) {
            if (v.abzeichen.contains(a)) continue;
            y += 42 * dp;
            text(c, "Neues Abzeichen: " + a.name, x, y, 28, WARM, normal);
        }
        return y;
    }

    private void stand(Canvas c, float x, float y, float breite) {
        Fortschritt f = ablauf.stand;
        int l = f.level(), von = Fortschritt.ab(l), bis = Fortschritt.ab(l + 1);
        text(c, "Level " + l, x, y, 44, HELL, kraeftig);
        float w = stift.measureText("Level " + l);
        text(c, f.levelName(), x + w + 16 * dp, y, 28, LEISE, normal);
        y += 22 * dp;
        streifen(c, x, y, breite, 14 * dp, LEER);
        streifen(c, x, y, Math.max(14 * dp, breite * (f.punkte - von) / (bis - von)), 14 * dp, AKZENT);
        y += 46 * dp;
        text(c, Texte.zahl(f.punkte) + " Punkte, noch " + Texte.zahl(bis - f.punkte) + " bis Level " + (l + 1), x, y, 26, LEISE, normal);

        y += 66 * dp;
        text(c, "Diese Woche", x, y, 28, HELL, normal);
        float r = 13 * dp, kx = x + breite - r;
        for (int i = Fortschritt.TAGE - 1; i >= 0; i--, kx -= 40 * dp) {
            stift.setColor(i < f.tage ? AKZENT : LEER);
            c.drawCircle(kx, y - 9 * dp, r, stift);
        }
        y += 36 * dp;
        String serie = f.serie == 0 ? "" : f.serie == 1 ? ", 1 Woche in Folge" : ", " + f.serie + " Wochen in Folge";
        text(c, Math.min(f.tage, Fortschritt.TAGE) + " von " + Fortschritt.TAGE + " Trainingstagen" + serie, x, y, 26, LEISE, normal);

        // Hochkant braucht die Karte den Platz, dort stehen die Balken in der Auswertung.
        if (getWidth() > getHeight() || ablauf.phase == Ablauf.Phase.FERTIG) y = wochen(c, x, y + 60 * dp, breite);
        y += 54 * dp;
        if (y + 120 * dp > getHeight() - 70 * dp) return;
        text(c, "Abzeichen " + f.abzeichen.size() + " von " + Fortschritt.Abzeichen.values().length, x, y, 28, HELL, normal);
        for (Fortschritt.Abzeichen a : Fortschritt.Abzeichen.values()) {
            if (f.abzeichen.contains(a)) continue;
            y = absatz(c, "Als Nächstes: " + a.name + ", " + a.bedingung, x, y + 12 * dp, breite, 24, LEISE);
            break;
        }
        text(c, String.format(Locale.GERMANY, "Zusammen %.1f km in %d Minuten", f.meter / 1000f, f.sekunden / 60), x, y + 32 * dp, 24, LEISE, normal);
    }

    private float wochen(Canvas c, float x, float y, float breite) {
        Fortschritt f = ablauf.stand;
        text(c, "Minuten pro Woche", x, y, 28, HELL, normal);
        int max = 30;
        for (int m : f.minuten) max = Math.max(max, m);
        float hoch = 74 * dp, feld = breite / Fortschritt.WOCHEN, grund = y + 26 * dp + hoch;
        for (int i = 0; i < Fortschritt.WOCHEN; i++) {
            boolean jetzt = i == Fortschritt.WOCHEN - 1;
            float h = Math.max(4 * dp, (hoch - 24 * dp) * f.minuten[i] / max), bx = x + i * feld;
            stift.setColor(f.minuten[i] == 0 ? LEER : jetzt ? AKZENT : LEISE);
            c.drawRoundRect(bx, grund - h, bx + feld - 10 * dp, grund, 4 * dp, 4 * dp, stift);
            if (f.minuten[i] > 0) text(c, String.valueOf(f.minuten[i]), bx, grund - h - 6 * dp, 20, jetzt ? HELL : LEISE, normal);
        }
        return grund;
    }

    /** Karte der ganzen Fahrt, nächstes und großes Ziel. */
    private float fahrt(Canvas c, float x, float y, float breite, boolean quer) {
        Etappen e = ablauf.etappen;
        int meter = ablauf.stand.meter, hier = e.stelle(meter);
        Etappen.Ziel z = e.naechstes(meter), g = e.grosses(meter);
        int bis = e.bis(z, meter), weit = ablauf.reichweite();
        text(c, z.name + " in " + Texte.zahl(bis) + " m" + (weit > 0 && bis <= weit ? ", heute drin" : ""), x, y, 28, HELL, kraeftig);
        if (g != null && g != z) {
            y += 34 * dp;
            int rest = e.bis(g, meter);
            String dauer = weit == 0 ? "" : ", etwa " + (rest + weit - 1) / weit + " Einheiten";
            text(c, String.format(Locale.GERMANY, "%s in %.1f km%s", g.name, rest / 1000f, dauer), x, y, 24, LEISE, normal);
        }
        // Die Elbe liegend: links Schönebeck, rechts die Kanalbrücke.
        double ax = -weg.x(0), an = weg.z(0), w = Math.atan2(weg.z(e.laenge) - an, -weg.x(e.laenge) - ax), lang = Math.hypot(-weg.x(e.laenge) - ax, weg.z(e.laenge) - an);
        double k = 1, min = 0, max = 0;
        for (int i = 0; i <= 50; i++) {
            double q = karte(e.laenge * i / 50.0, ax, an, w, k)[1];
            min = Math.min(min, q);
            max = Math.max(max, q);
        }
        double platz = quer ? Math.max(40 * dp, getHeight() - 84 * dp - y - 44 * dp) : 120 * dp;
        k = Math.min((breite - 16 * dp) / lang, platz / (max - min));
        min = max = 0;
        int n = 200;
        float[] px = new float[n + 1], py = new float[n + 1];
        for (int i = 0; i <= n; i++) {
            double[] p = karte(e.laenge * (double) i / n, ax, an, w, k);
            px[i] = (float) p[0];
            py[i] = (float) p[1];
            min = Math.min(min, p[1]);
            max = Math.max(max, p[1]);
        }
        float links = x + 8 * dp, oben = y + 44 * dp - (float) min;
        stift.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < n; i++) {
            boolean geschafft = e.laenge * (i + 1L) / n <= hier;
            stift.setColor(geschafft ? AKZENT : LEER);
            stift.setStrokeWidth(7 * dp);
            c.drawLine(links + px[i], oben + py[i], links + px[i + 1], oben + py[i + 1], stift);
        }
        for (Etappen.Ziel q : e.ziele) {
            double[] p = karte(q.stelle, ax, an, w, k);
            boolean gross = q.kurz() != null;
            stift.setColor(q.stelle <= hier ? AKZENT : gross ? HELL : LEISE);
            c.drawCircle(links + (float) p[0], oben + (float) p[1], (gross ? 7 : 4.5f) * dp, stift);
            if (!gross) continue;
            stift.setTextSize(20 * dp);
            float b = stift.measureText(q.kurz());
            boolean anfang = q.stelle < e.laenge / 10;
            float tx = anfang ? links + (float) p[0] + 16 * dp : Math.max(x, Math.min(x + breite - b, links + (float) p[0] - b / 2));
            text(c, q.kurz(), tx, oben + (float) p[1] + (anfang ? 12 : -16) * dp, 20, HELL, normal);
        }
        double[] p = karte(hier, ax, an, w, k);
        stift.setColor(WARM);
        c.drawCircle(links + (float) p[0], oben + (float) p[1], 10 * dp, stift);
        return oben + (float) max + 10 * dp;
    }

    private double[] karte(double s, double ax, double an, double w, double k) {
        double ost = -weg.x(s) - ax, nord = weg.z(s) - an;
        return new double[] {(ost * Math.cos(w) + nord * Math.sin(w)) * k, -(nord * Math.cos(w) - ost * Math.sin(w)) * k};
    }

    /** Aufbau der Einheit, zügige Abschnitte heller. */
    private void balken(Canvas c, Trainingsplan p, float x, float y, float breite, int gesamt, float h) {
        for (Trainingsplan.Abschnitt a : p.abschnitte) {
            float w = breite * a.sekunden / gesamt;
            streifen(c, x, y, w - 4 * dp, h, a.von >= 24 ? WARM : a == p.abschnitte.get(0) || a == p.abschnitte.get(p.abschnitte.size() - 1) ? LEER : AKZENT);
            x += w;
        }
    }

    private void streifen(Canvas c, float x, float y, float w, float h, int farbe) {
        stift.setColor(farbe);
        c.drawRoundRect(x, y, x + w, y + h, h / 2, h / 2, stift);
    }

    private void text(Canvas c, String t, float x, float y, float groesse, int farbe, Typeface schrift) {
        stift.setTypeface(schrift);
        stift.setTextSize(groesse * dp);
        stift.setColor(farbe);
        c.drawText(t, x, y, stift);
    }

    private float absatz(Canvas c, String t, float x, float y, float breite, float groesse, int farbe) {
        stift.setTypeface(normal);
        stift.setTextSize(groesse * dp);
        stift.setColor(farbe);
        StaticLayout l = StaticLayout.Builder.obtain(t, 0, t.length(), stift, (int) breite).setAlignment(Layout.Alignment.ALIGN_NORMAL).build();
        c.save();
        c.translate(x, y);
        l.draw(c);
        c.restore();
        return y + l.getHeight();
    }
}
