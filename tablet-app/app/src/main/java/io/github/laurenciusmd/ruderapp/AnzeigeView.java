package io.github.laurenciusmd.ruderapp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader.TileMode;
import android.graphics.Typeface;
import android.view.View;

/** Zeichnet die vier Werte über die Szene, nach unten hin auf Schwarz. */
final class AnzeigeView extends View {
    private static final int HELL = Color.rgb(0xDF, 0xE7, 0xE6);
    private static final int AKZENT = Color.rgb(0x5F, 0xD6, 0xC4);
    private static final int HINWEIS = Color.rgb(0xF0, 0xB3, 0x54);
    /** Versatz in dp gegen das Einbrennen, jede Minute der nächste. */
    static final int[][] VERSATZ = {
        {0, 0}, {10, 6}, {-8, 12}, {14, -6}, {-14, -10}, {4, -14}, {-4, 8}, {12, 14}, {-12, 2}};

    private final float dp = getResources().getDisplayMetrics().density;
    private final Paint verlauf = new Paint();
    private final Paint kopf = new Paint();
    private final Paint flaeche = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ziffern = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Messwerte werte = Messwerte.ohneDaten();
    private Ablauf ablauf;
    private boolean pause;
    private boolean simulation;
    private float helligkeit = 1f;
    private int versatz, gesehen = -1;
    private long erreichtUm;

    AnzeigeView(Context context) {
        super(context);
        text.setTypeface(Typeface.create("sans-serif-condensed", Typeface.NORMAL));
        ziffern.setTypeface(Typeface.create("sans-serif-condensed-medium", Typeface.NORMAL));
        ziffern.setFontFeatureSettings("tnum");
    }

    void zeige(Messwerte neu, boolean istSimulation, boolean istPause, float neueHelligkeit, long minute, Ablauf neuerAblauf) {
        ablauf = neuerAblauf;
        werte = neu;
        pause = istPause;
        simulation = istSimulation;
        helligkeit = neueHelligkeit;
        versatz = (int) (minute % VERSATZ.length);
        setContentDescription(status() + ", Schlagzahl " + Texte.zahl(werte.schlagzahl)
                + ", Zeit " + Texte.zeit(werte.sekunden) + ", Distanz " + Texte.zahl(werte.meter)
                + ", Schläge " + Texte.zahl(werte.schlaege));
        invalidate();
    }

    private String status() {
        return pause && werte.status == Messwerte.Status.VERBUNDEN ? "Pause" : werte.status.text;
    }

    @Override
    protected void onSizeChanged(int w, int h, int altW, int altH) {
        float oben = h - werteHoehe(w, h) - 70 * dp;
        verlauf.setShader(new LinearGradient(0, oben, 0, h, new int[] {0, 0xB3000000, 0xF2000000},
                new float[] {0, 0.42f, 1}, TileMode.CLAMP));
        kopf.setShader(new LinearGradient(0, 0, 0, 230 * dp, 0xCC000000, 0, TileMode.CLAMP));
    }

    private float werteHoehe(int w, int h) {
        return w > h ? 200 * dp : 370 * dp;
    }

    @Override
    protected void onDraw(Canvas c) {
        c.drawColor(Color.argb(Math.round(255 * (1 - helligkeit)), 0, 0, 0));
        boolean rudert = ablauf != null && ablauf.phase == Ablauf.Phase.RUDERN;
        if (rudert) c.drawPaint(verlauf);
        c.drawPaint(kopf);
        c.translate(VERSATZ[versatz][0] * dp, VERSATZ[versatz][1] * dp);
        float rand = 36 * dp, abstand = 28 * dp, breite = getWidth() - 2 * rand;

        schreibe(c, text, status(), rand, rand + 14 * dp, 22 * dp, HELL);
        if (simulation) {
            float x = rand + text.measureText(status()) + 20 * dp;
            String hinweis = "Simulation, keine echten Messwerte";
            if (x + text.measureText(hinweis) > getWidth() - rand) hinweis = "Simulation";
            schreibe(c, text, hinweis, x, rand + 14 * dp, 22 * dp, HINWEIS);
        }

        if (!rudert) return;
        int ziel = anleitung(c, rand, breite);

        String[] namen = {ziel < 0 ? "Etwas schneller" : ziel > 0 ? "Etwas ruhiger" : "Schlagzahl", "Zeit", "Distanz, geschätzt", "Schläge"}, einheiten = {"", "", "m", ""};
        String[] inhalte = {Texte.zahl(werte.schlagzahl), Texte.zeit(werte.sekunden),
            Texte.zahl(werte.meter), Texte.zahl(werte.schlaege)};
        boolean quer = getWidth() > getHeight();
        int spalten = quer ? 4 : 2;
        float hoehe = werteHoehe(getWidth(), getHeight()) - rand;
        float zeile = quer ? hoehe : (hoehe - abstand) / 2, feld = (breite - (spalten - 1) * abstand) / spalten;
        float oben = getHeight() - rand - hoehe, g = Float.MAX_VALUE;
        for (int i = 1; i < 4; i++) g = Math.min(g, groesse(inhalte[i], einheiten[i], feld * 0.88f, zeile));
        for (int i = 0; i < 4; i++) {
            feld(c, namen[i], inhalte[i], einheiten[i], rand + i % spalten * (feld + abstand),
                    oben + i / spalten * (zeile + abstand), i == 0 ? groesse("00", "", feld, zeile) : g, i > 0 ? HELL : ziel == 0 ? AKZENT : HINWEIS);
        }
    }

    /**
     * Zeigt Abschnitt, Zielbereich und Restzeit.
     *
     * @return -1, wenn die Schlagzahl zu niedrig ist, 1, wenn sie zu hoch ist, sonst 0
     */
    private int anleitung(Canvas c, float rand, float breite) {
        Trainingsplan p = ablauf.plan;
        int zeit = werte.sekunden == null ? 0 : werte.sekunden, nr = p.nummer(zeit), gesamt = p.sekunden();
        float y = rand + 60 * dp, x = rand, rechts = rand + breite;
        String punkte = "+" + ablauf.punkteBisher() + " Punkte";
        etappe(c, rechts, y + 66 * dp);
        text.setTextSize(22 * dp);
        schreibe(c, text, punkte, rechts - text.measureText(punkte), rand + 14 * dp, 22 * dp, AKZENT);
        for (int i = 0; i < p.abschnitte.size(); i++) {
            int s = p.abschnitte.get(i).sekunden;
            float w = breite * s / gesamt, voll = Math.max(0, Math.min(1, (zeit - p.beginn(i)) / (float) s));
            strich(c, x, y + 20 * dp, w - 4 * dp, 0x66DFE7E6);
            if (voll > 0) strich(c, x, y + 20 * dp, (w - 4 * dp) * voll, AKZENT);
            x += w;
        }
        if (nr < 0) {
            schreibe(c, text, "Geschafft! Jede weitere Minute bringt Punkte.", rand, y, 32 * dp, HELL);
            return 0;
        }
        Trainingsplan.Abschnitt a = p.abschnitte.get(nr);
        schreibe(c, text, a.name + ", " + a.von + " bis " + a.bis + " pro Minute", rand, y, 32 * dp, HELL);
        String rest = "noch " + Texte.zeit(p.beginn(nr) + a.sekunden - zeit);
        text.setTextSize(32 * dp);
        schreibe(c, text, rest, rechts - text.measureText(rest), y, 32 * dp, HELL);
        if (werte.schlagzahl == null || werte.schlagzahl == 0 || pause) return 0;
        return werte.schlagzahl < a.von ? -1 : werte.schlagzahl > a.bis ? 1 : 0;
    }

    /** Nächstes Ziel an der Elbe, rechts, weil die meisten Bauwerke links stehen; beim Erreichen zehn Sekunden lang die Meldung. */
    private void etappe(Canvas c, float rechts, float y) {
        Etappen e = ablauf.etappen;
        int meter = ablauf.meter(), n = e.erreicht(meter);
        Etappen.Ziel z = e.naechstes(meter);
        if (z == null) return;
        if (n > gesehen && gesehen >= ablauf.vorher.ziele) erreichtUm = System.currentTimeMillis();
        gesehen = n;
        if (System.currentTimeMillis() - erreichtUm < 10_000 && n > 0) {
            rechtsBuendig(c, e.nummer(n - 1).name + " erreicht, +" + Fortschritt.ZIEL + " Punkte", rechts, y, 32 * dp, HINWEIS);
        } else {
            rechtsBuendig(c, z.name + " in " + Texte.zahl(e.bis(z, meter)) + " m", rechts, y, 28 * dp, HELL);
        }
    }

    private void rechtsBuendig(Canvas c, String t, float rechts, float y, float groesse, int farbe) {
        text.setTextSize(groesse);
        schreibe(c, text, t, rechts - text.measureText(t), y, groesse, farbe);
    }

    private void strich(Canvas c, float x, float y, float w, int farbe) {
        flaeche.setColor(farbe);
        flaeche.setAlpha(Math.round(Color.alpha(farbe) * helligkeit));
        c.drawRoundRect(x, y, x + w, y + 8 * dp, 4 * dp, 4 * dp, flaeche);
    }

    /** Größte Schrift, bei der Wert und Einheit ins Feld passen. */
    private float groesse(String wert, String einheit, float breite, float hoehe) {
        if (wert.equals(Texte.KEINE_DATEN)) return Float.MAX_VALUE;
        text.setTextSize(26 * dp);
        float platz = breite - (einheit.isEmpty() ? 0 : text.measureText(einheit) + 12 * dp);
        ziffern.setTextSize(100);
        // Ziffern sind etwa 0,72 mal so hoch wie die Schriftgröße.
        return Math.min(100 * platz / ziffern.measureText(wert), (hoehe - 42 * dp) / 0.72f);
    }

    private void feld(Canvas c, String name, String wert, String einheit,
            float x, float y, float groesse, int farbe) {
        schreibe(c, text, name, x, y + 24 * dp, 26 * dp, HELL);
        if (wert.equals(Texte.KEINE_DATEN)) {
            schreibe(c, text, wert, x, y + 72 * dp, 38 * dp, HELL);
            return;
        }
        float grundlinie = y + 42 * dp + groesse * 0.72f;
        schreibe(c, ziffern, wert, x, grundlinie, groesse, farbe);
        schreibe(c, text, einheit, x + ziffern.measureText(wert) + 12 * dp, grundlinie, 26 * dp, HELL);
    }

    private void schreibe(Canvas c, Paint p, String inhalt, float x, float y, float groesse, int farbe) {
        p.setTextSize(groesse);
        p.setColor(farbe);
        p.setAlpha(Math.round(255 * helligkeit));
        c.drawText(inhalt, x, y, p);
    }
}
