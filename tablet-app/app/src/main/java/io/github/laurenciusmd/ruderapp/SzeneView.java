package io.github.laurenciusmd.ruderapp;

import android.content.Context;
import android.opengl.GLES30;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import android.os.SystemClock;
import android.util.Log;
import android.view.Choreographer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import javax.microedition.khronos.egl.EGL10;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/** Die Ruderszene. Gerechnet wird mit verringerter Auflösung, der Grafikchip vergrößert das Bild. */
final class SzeneView extends GLSurfaceView implements GLSurfaceView.Renderer {
    private static final String TAG = "RuderSzene";
    private static final int TEILE_VORAUS = 8;
    private static final int WIRBEL = 12;
    private static final double WIRBEL_DAUER = 6;

    private final float feinheit;
    private boolean sparen;
    private boolean gerade;
    private final Choreographer.FrameCallback halberTakt = this::jedesZweite;
    private volatile Messwerte werte = Messwerte.ohneDaten();

    private final Fahrt fahrt = new Fahrt();
    /** Echte Griffbewegung, null in der Simulation. */
    volatile Zugerkennung zuege;
    private Boot boot;
    private int fest, festSpiegel, himmel, wasser, kiel, wirbel;
    private int bootNetz, zeichenNetz, tierNetz, flaeche;
    private final Strecke weg;
    private final Etappen etappen;
    private final Tiere tiere;
    private Wahrzeichen zeichen;
    /** Fertige Landschaftsteile, das Bauen läuft nebenher. */
    private final Map<Integer, Teil> teile = new HashMap<>();
    private final Map<Integer, Future<Landschaft>> imBau = new HashMap<>();
    private final ExecutorService bauer = Executors.newSingleThreadExecutor();
    private volatile double ziel;

    private static final class Teil {
        int[] feld, fein;
        int nr, ecken, feinEcken;
        double x, z;
    }

    private int wellen, berge, spiegelBild, spiegelPuffer, spiegelTiefe;
    private int breite, hoehe, sBreite, sHoehe;
    private double strecke = Double.NaN, blick, bx, bz;
    private long letztes, start;
    private double letzterWeg = Double.NaN, letztePhase;
    private final double[][] wirbelOrt = new double[WIRBEL][3];
    private int naechsterWirbel;
    private final float[] projektion = new float[16], kamera = new float[16], sicht = new float[16];
    private final float[] zurueck = new float[16], lage = new float[16], auge = new float[3];

    private int bilder, lange;
    private long messStart, rechenzeit;

    SzeneView(Context context, float feinheit, Strecke weg, Etappen etappen, double haeufig) {
        super(context);
        this.weg = weg;
        this.etappen = etappen;
        tiere = new Tiere(weg, this::ring, System.nanoTime());
        tiere.haeufig = haeufig;
        this.feinheit = feinheit;
        for (double[] w : wirbelOrt) w[2] = -1e9;
        setEGLContextClientVersion(3);
        setEGLConfigChooser(SzeneView::waehleEinstellung);
        setPreserveEGLContextOnPause(true);
        setRenderer(this);
    }

    /** @param meter alle je geruderten Meter, daraus folgt der Ort auf der Elbe */
    void zeige(Messwerte neu, int meter) {
        werte = neu;
        ziel = etappen.stelle(meter);
    }

    /** Bei Wärme halb so viele Bilder, dafür gleichmäßig, bevor das Tablet selbst drosselt. */
    void spare(boolean an) {
        if (an == sparen) return;
        sparen = an;
        Log.i(TAG, an ? "warm, halbe Bildrate" : "volle Bildrate");
        setRenderMode(an ? RENDERMODE_WHEN_DIRTY : RENDERMODE_CONTINUOUSLY);
        Choreographer.getInstance().removeFrameCallback(halberTakt);
        if (an) Choreographer.getInstance().postFrameCallback(halberTakt);
    }

    private void jedesZweite(long zeitpunkt) {
        gerade = !gerade;
        if (gerade) requestRender();
        if (sparen) Choreographer.getInstance().postFrameCallback(halberTakt);
    }

    @Override
    protected void onSizeChanged(int w, int h, int altW, int altH) {
        super.onSizeChanged(w, h, altW, altH);
        getHolder().setFixedSize(Math.round(w * feinheit), Math.round(h * feinheit));
    }

    /** Möglichst mit vierfacher Kantenglättung, die ist auf Mali-Chips fast umsonst. */
    private static EGLConfig waehleEinstellung(EGL10 egl, javax.microedition.khronos.egl.EGLDisplay anzeige) {
        for (int[] w : new int[][] {{4, 24}, {4, 16}, {0, 16}}) {
            int proben = w[0], tiefe = w[1];
            int[] wunsch = {EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_DEPTH_SIZE, tiefe,
                EGL10.EGL_RENDERABLE_TYPE, 0x40, EGL10.EGL_SAMPLES, proben, EGL10.EGL_NONE};
            EGLConfig[] treffer = new EGLConfig[1];
            int[] zahl = new int[1];
            if (egl.eglChooseConfig(anzeige, wunsch, treffer, 1, zahl) && zahl[0] > 0) return treffer[0];
        }
        throw new IllegalStateException("Keine passende Grafikeinstellung");
    }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        orte.clear();
        fest = Shader.programm("", Shader.FEST_V, Shader.FEST_F);
        festSpiegel = Shader.programm("#define SPIEGEL\n", Shader.FEST_V, Shader.FEST_F);
        himmel = Shader.programm("", Shader.HIMMEL_V, Shader.HIMMEL_F);
        wasser = Shader.programm("", Shader.WASSER_V, Shader.WASSER_F);
        kiel = Shader.programm("", Shader.SPUR_V, Shader.KIEL_F);
        wirbel = Shader.programm("", Shader.SPUR_V, Shader.WIRBEL_F);
        teile.clear();
        Netz n = new Netz();
        boot = new Boot(n);
        bootNetz = lade(n)[0];
        n = new Netz();
        zeichen = new Wahrzeichen(n, etappen.alle, weg);
        zeichenNetz = lade(n)[0];
        Log.i(TAG, "Dreiecke der Bauwerke: " + n.ecken() / 3);
        n = new Netz();
        tiere.baue(n);
        tierNetz = lade(n)[0];
        flaeche = quadrat();
        wellen = wellenBild();
        berge = bergBild();
        spiegelBild = 0;
        letztes = start = SystemClock.elapsedRealtimeNanos();
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA);
        Log.i(TAG, "bereit");
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int w, int h) {
        breite = w;
        hoehe = h;
        sBreite = w / 2;
        sHoehe = h / 2;
        if (spiegelBild != 0) {
            GLES30.glDeleteTextures(1, new int[] {spiegelBild}, 0);
            GLES30.glDeleteFramebuffers(1, new int[] {spiegelPuffer}, 0);
            GLES30.glDeleteRenderbuffers(1, new int[] {spiegelTiefe}, 0);
        }
        int[] id = new int[1];
        spiegelBild = textur(GLES30.GL_LINEAR, GLES30.GL_CLAMP_TO_EDGE);
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, sBreite, sHoehe, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null);
        GLES30.glGenRenderbuffers(1, id, 0);
        spiegelTiefe = id[0];
        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, spiegelTiefe);
        GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_DEPTH_COMPONENT24, sBreite, sHoehe);
        GLES30.glGenFramebuffers(1, id, 0);
        spiegelPuffer = id[0];
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, spiegelPuffer);
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, spiegelBild, 0);
        GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, spiegelTiefe);
        if (GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) != GLES30.GL_FRAMEBUFFER_COMPLETE) {
            throw new IllegalStateException("Spiegelbild nicht möglich");
        }
        messStart = 0;
        Log.i(TAG, "Bildgröße " + w + " x " + h);
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        long jetzt = SystemClock.elapsedRealtimeNanos();
        double dt = (jetzt - letztes) / 1e9, zeit = (jetzt - start) / 1e9;
        messe(jetzt);
        letztes = jetzt;
        bewege(dt, zeit);
        ladeTeile();
        richteKamera();

        GLES30.glEnable(GLES30.GL_DEPTH_TEST);
        GLES30.glDepthFunc(GLES30.GL_LEQUAL);
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, spiegelPuffer);
        GLES30.glViewport(0, 0, sBreite, sHoehe);
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT | GLES30.GL_DEPTH_BUFFER_BIT);
        koerper(festSpiegel, -1, zeit);
        himmel(-1, zeit);
        GLES30.glInvalidateFramebuffer(GLES30.GL_FRAMEBUFFER, 1, new int[] {GLES30.GL_DEPTH_ATTACHMENT}, 0);

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0);
        GLES30.glViewport(0, 0, breite, hoehe);
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT | GLES30.GL_DEPTH_BUFFER_BIT);
        koerper(fest, 1, zeit);
        wasser(zeit);
        himmel(1, zeit);
        spuren(zeit);
        rechenzeit += SystemClock.elapsedRealtimeNanos() - jetzt;
        // In der Pause reichen wenige Bilder, das spart Strom und Wärme.
        if (fahrt.tempo < 0.02 && fahrt.ausschlag < 0.02) SystemClock.sleep(40);
    }

    private void bewege(double dt, double zeit) {
        fahrt.schritt(dt, werte, zuege, SystemClock.elapsedRealtime());
        if (Double.isNaN(letzterWeg)) letzterWeg = fahrt.weg;
        double schritt = fahrt.weg - letzterWeg;
        letzterWeg = fahrt.weg;
        // Sprünge der Anzeige, etwa nach einem Neustart des Monitors, bewegen das Boot nicht.
        if (schritt < 0 || schritt > 5) schritt = 0;
        double soll = ziel, fehler = Double.isNaN(strecke) ? Double.MAX_VALUE : soll - strecke;
        if (Math.abs(fehler) > 80) {
            strecke = soll;
            blick = weg.richtung(strecke + 14);
        } else {
            // Kleine Abweichungen vom gezählten Weg unmerklich ausgleichen.
            strecke += schritt + Math.max(-0.3, Math.min(0.3, fehler * 0.1)) * Math.min(dt, 0.1);
        }
        bx = weg.x(strecke);
        bz = weg.z(strecke);
        blick += Math.IEEEremainder(weg.richtung(strecke + 14) - blick, 2 * Math.PI) * (1 - Math.exp(-dt / 1.5));
        szenenzeit = zeit;
        tiere.schritt(dt, strecke, fahrt.tempo);

        double d = fahrt.durchzug() - 0.02;
        if (letztePhase < d && fahrt.phase >= d && fahrt.ausschlag > 0.5) {
            double a = weg.richtung(strecke);
            for (double[] b : boot.blattOrt) {
                ring(bx + b[0] * Math.cos(a) + b[2] * Math.sin(a), bz - b[0] * Math.sin(a) + b[2] * Math.cos(a));
            }
        }
        letztePhase = fahrt.phase;
    }

    private double szenenzeit;

    private void ring(double x, double z) {
        double[] w = wirbelOrt[naechsterWirbel++ % WIRBEL];
        w[0] = x;
        w[1] = z;
        w[2] = szenenzeit;
    }

    /** Hält die Umgebung bereit. Pro Bild kommt höchstens ein Teil dazu, damit nichts ruckelt. */
    private void ladeTeile() {
        int hier = (int) (strecke / Landschaft.TEIL), von = (int) (Math.max(0, strecke - 15) / Landschaft.TEIL), bis = Math.min(Landschaft.teile(weg), hier + TEILE_VORAUS + 1);
        teile.entrySet().removeIf(t -> {
            if (t.getKey() >= von && t.getKey() < bis) return false;
            for (int[] feld : new int[][] {t.getValue().feld, t.getValue().fein}) {
                GLES30.glDeleteVertexArrays(1, feld, 0);
                GLES30.glDeleteBuffers(1, feld, 1);
            }
            return true;
        });
        imBau.keySet().removeIf(t -> t < von || t >= bis);
        boolean leer = teile.isEmpty(), geladen = false;
        for (int i = von; i < bis; i++) {
            if (teile.containsKey(i)) continue;
            final int nr = i;
            Future<Landschaft> f = imBau.computeIfAbsent(i, k -> bauer.submit(() -> new Landschaft(weg, nr)));
            if (!leer && (geladen || !f.isDone())) continue;
            try {
                Landschaft l = f.get();
                Teil t = new Teil();
                t.feld = lade(l.netz);
                t.ecken = l.netz.ecken();
                t.fein = lade(l.fein);
                t.feinEcken = l.fein.ecken();
                t.nr = nr;
                t.x = l.x0;
                t.z = l.z0;
                teile.put(i, t);
                imBau.remove(i);
                geladen = true;
            } catch (InterruptedException | ExecutionException fehler) {
                throw new IllegalStateException("Landschaft nicht baubar", fehler);
            }
        }
    }

    /** Ursprung aller Koordinaten ist das Boot, so bleiben die Zahlen klein und genau. */
    private void richteKamera() {
        boolean quer = breite > hoehe;
        double weit = quer ? 7.4 : 8.4, s = Math.sin(blick), c = Math.cos(blick);
        double nach = 0.12 * fahrt.ausschlag * Math.sin(2 * Math.PI * (fahrt.phase - 0.2));
        auge[0] = (float) (-s * (weit + nach) + c * 0.9);
        auge[1] = quer ? 2.0f : 2.3f;
        auge[2] = (float) (-c * (weit + nach) - s * 0.9);
        Matrix.setLookAtM(kamera, 0, auge[0], auge[1], auge[2], (float) (s * 5), 0.75f, (float) (c * 5), 0, 1, 0);
        Matrix.perspectiveM(projektion, 0, quer ? 48 : 60, breite / (float) hoehe, 0.5f, 5000);
        // Bild anheben, damit die Werte unten Platz haben.
        float heben = quer ? 0.06f : 0.16f;
        for (int i = 0; i < 4; i++) projektion[4 * i + 1] += heben * projektion[4 * i + 3];
        Matrix.multiplyMM(sicht, 0, projektion, 0, kamera, 0);
        Matrix.invertM(zurueck, 0, sicht, 0);
    }

    private void koerper(int p, int spiegel, double zeit) {
        GLES30.glUseProgram(p);
        GLES30.glUniformMatrix4fv(ort(p, "uSicht"), 1, false, sicht, 0);
        GLES30.glUniform3fv(ort(p, "uAuge"), 1, auge, 0);
        GLES30.glUniform1f(ort(p, "uSpiegel"), spiegel);
        int uLage = ort(p, "uLage"), uFarbe = ort(p, "uFarbe");

        GLES30.glUniform1f(ort(p, "uDunst"), 1);
        Matrix.setRotateM(lage, 0, (float) Math.toDegrees(weg.richtung(strecke)), 0, 1, 0);
        float wiegen = (float) (0.012 * Math.sin(zeit * 1.1));
        lage[13] = wiegen;
        Matrix.rotateM(lage, 0, (float) (0.8 * Math.sin(zeit * 0.9) * (1.2 - fahrt.ausschlag)), 0, 0, 1);
        Matrix.rotateM(lage, 0, (float) (0.5 * fahrt.ausschlag * Math.sin(2 * Math.PI * fahrt.phase)), 1, 0, 0);
        GLES30.glBindVertexArray(bootNetz);
        boot.zeichne(lage.clone(), uLage, uFarbe, fahrt, zeit);

        GLES30.glUniform3f(uFarbe, 1, 1, 1);
        GLES30.glBindVertexArray(tierNetz);
        tiere.zeichne(uLage, bx, bz, zeit);
        int hier = (int) (strecke / Landschaft.TEIL);
        for (Teil t : teile.values()) {
            int fern = t.nr - hier;
            // Im bewegten Wasser fällt nicht auf, dass die Spiegelung nur bis etwa 700 Meter reicht.
            if (spiegel < 0 && fern > 4) continue;
            GLES30.glBindVertexArray(t.feld[0]);
            Matrix.setIdentityM(lage, 0);
            Matrix.translateM(lage, 0, (float) (t.x - bx), 0, (float) (t.z - bz));
            GLES30.glUniformMatrix4fv(uLage, 1, false, lage, 0);
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, t.ecken);
            if (fern > (spiegel < 0 ? 0 : 2)) continue;
            GLES30.glBindVertexArray(t.fein[0]);
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, t.feinEcken);
        }
        GLES30.glBindVertexArray(zeichenNetz);
        for (int i = 0; i < zeichen.ort.length; i++) {
            double[] o = zeichen.ort[i];
            double weit = Math.hypot(o[0] - bx, o[2] - bz);
            if (weit > zeichen.sicht[i]) continue;
            // Hohe Türme bleiben auch weit weg als Umriss erkennbar.
            GLES30.glUniform1f(ort(p, "uDunst"), zeichen.sicht[i] > 2000 ? 0.12f : 0.7f);
            Matrix.setIdentityM(lage, 0);
            Matrix.translateM(lage, 0, (float) (o[0] - bx), (float) o[1], (float) (o[2] - bz));
            Matrix.rotateM(lage, 0, (float) Math.toDegrees(zeichen.winkel[i]), 0, 1, 0);
            GLES30.glUniformMatrix4fv(uLage, 1, false, lage, 0);
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, zeichen.anfang[i], zeichen.anfang[i + 1] - zeichen.anfang[i]);
        }
    }

    private void himmel(int spiegel, double zeit) {
        GLES30.glUseProgram(himmel);
        GLES30.glUniformMatrix4fv(ort(himmel, "uZurueck"), 1, false, zurueck, 0);
        GLES30.glUniform1f(ort(himmel, "uSpiegel"), spiegel);
        GLES30.glUniform1f(ort(himmel, "uZeit"), (float) (zeit % 10000));
        binde(himmel, "uBerge", 0, berge);
        binde(himmel, "uWellen", 1, wellen);
        GLES30.glBindVertexArray(flaeche);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4);
    }

    private void wasser(double zeit) {
        GLES30.glUseProgram(wasser);
        GLES30.glUniformMatrix4fv(ort(wasser, "uSicht"), 1, false, sicht, 0);
        GLES30.glUniform3fv(ort(wasser, "uAuge"), 1, auge, 0);
        GLES30.glUniform2f(ort(wasser, "uGroesse"), breite, hoehe);
        kachel("uKachel1", bx, bz, 1 / 5.0, 1 / 3.6, zeit * 0.021, zeit * 0.034);
        kachel("uKachel2", bx, bz, 1 / 17.0, 1 / 11.0, -zeit * 0.013, zeit * 0.010);
        binde(wasser, "uSpiegelbild", 0, spiegelBild);
        binde(wasser, "uWellen", 1, wellen);
        GLES30.glBindVertexArray(flaeche);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 4, 4);
    }

    private void kachel(String name, double x, double z, double kx, double kz, double vx, double vz) {
        double a = x * kx + vx, b = z * kz + vz;
        GLES30.glUniform4f(ort(wasser, name), (float) (a - Math.floor(a)), (float) (b - Math.floor(b)), (float) kx, (float) kz);
    }

    private void spuren(double zeit) {
        GLES30.glEnable(GLES30.GL_BLEND);
        GLES30.glDepthMask(false);
        GLES30.glBindVertexArray(flaeche);
        float staerke = (float) Math.min(1, fahrt.tempo / 2.4);
        if (staerke > 0.03f) {
            GLES30.glUseProgram(kiel);
            Matrix.setRotateM(lage, 0, (float) Math.toDegrees(weg.richtung(strecke)), 0, 1, 0);
            GLES30.glUniformMatrix4fv(ort(kiel, "uSicht"), 1, false, sicht, 0);
            GLES30.glUniformMatrix4fv(ort(kiel, "uLage"), 1, false, lage, 0);
            GLES30.glUniform4f(ort(kiel, "uMass"), 0, -10.2f, 5, 7);
            GLES30.glUniform1f(ort(kiel, "uStaerke"), staerke);
            GLES30.glUniform1f(ort(kiel, "uVersatz"), (float) (fahrt.weg * 1.8 / 7 % 1));
            binde(kiel, "uWellen", 1, wellen);
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4);
        }
        GLES30.glUseProgram(wirbel);
        GLES30.glUniformMatrix4fv(ort(wirbel, "uSicht"), 1, false, sicht, 0);
        binde(wirbel, "uWellen", 1, wellen);
        Matrix.setIdentityM(lage, 0);
        GLES30.glUniformMatrix4fv(ort(wirbel, "uLage"), 1, false, lage, 0);
        for (int i = 0; i < WIRBEL; i++) {
            double alter = (zeit - wirbelOrt[i][2]) / WIRBEL_DAUER;
            if (alter < 0 || alter >= 1) continue;
            float r = (float) (0.35 + 1.1 * Math.sqrt(alter));
            GLES30.glUniform4f(ort(wirbel, "uMass"), (float) (wirbelOrt[i][0] - bx),
                    (float) (wirbelOrt[i][1] - bz), r, r);
            GLES30.glUniform1f(ort(wirbel, "uStaerke"), (float) alter);
            GLES30.glUniform1f(ort(wirbel, "uVersatz"), i * 0.37f);
            GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, 4);
        }
        GLES30.glDepthMask(true);
        GLES30.glDisable(GLES30.GL_BLEND);
    }

    /** Schreibt alle zehn Sekunden die Bildrate ins Protokoll. */
    private void messe(long jetzt) {
        if (messStart == 0) {
            messStart = jetzt;
            bilder = lange = 0;
            rechenzeit = 0;
            return;
        }
        bilder++;
        if (jetzt - letztes > 40_000_000L) lange++;
        if (jetzt - messStart >= 10_000_000_000L) {
            Log.i(TAG, String.format(java.util.Locale.ROOT, "Bilder/s %.1f, über 40 ms: %d, Rechenzeit %.1f ms",
                    bilder * 1e9 / (jetzt - messStart), lange, rechenzeit / 1e6 / bilder));
            messStart = 0;
        }
    }

    private final java.util.HashMap<String, Integer> orte = new java.util.HashMap<>();

    private int ort(int programm, String name) {
        return orte.computeIfAbsent(programm + name, k -> GLES30.glGetUniformLocation(programm, name));
    }

    private void binde(int programm, String name, int platz, int textur) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + platz);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textur);
        GLES30.glUniform1i(ort(programm, name), platz);
    }

    private static int[] lade(Netz n) {
        int[] feld = vao(n.puffer(), n.ecken() * Netz.ZAHLEN);
        for (int i = 0; i < 3; i++) {
            GLES30.glEnableVertexAttribArray(i);
            GLES30.glVertexAttribPointer(i, 3, GLES30.GL_FLOAT, false, Netz.ZAHLEN * 4, i * 12);
        }
        return feld;
    }

    /** Zwei Vierecke: Einheitsquadrat und große Wasserfläche. */
    private static int quadrat() {
        float g = 3000;
        float[] d = {-1, -1, 1, -1, -1, 1, 1, 1, -g, -g, g, -g, -g, g, g, g};
        FloatBuffer b = ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder()).asFloatBuffer();
        b.put(d).position(0);
        int feld = vao(b, d.length)[0];
        GLES30.glEnableVertexAttribArray(0);
        GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 0, 0);
        return feld;
    }

    private static int[] vao(FloatBuffer b, int zahlen) {
        int[] id = new int[2];
        GLES30.glGenVertexArrays(1, id, 0);
        GLES30.glGenBuffers(1, id, 1);
        GLES30.glBindVertexArray(id[0]);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, id[1]);
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, zahlen * 4, b, GLES30.GL_STATIC_DRAW);
        return id;
    }

    private static int textur(int filter, int rand) {
        int[] id = new int[1];
        GLES30.glGenTextures(1, id, 0);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id[0]);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, filter);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, rand);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, rand);
        return id[0];
    }

    /** Nahtlos wiederholbare Wellen: Rot und Grün sind die Neigung, Blau die Höhe. */
    private static int wellenBild() {
        int n = 128, anzahl = 36;
        Random r = new Random(3);
        double[][] w = new double[anzahl][4];
        for (double[] v : w) {
            double f = 1 + 11 * Math.pow(r.nextDouble(), 1.6), a = r.nextDouble() * 2 * Math.PI;
            v[0] = Math.rint(f * Math.cos(a));
            v[1] = Math.rint(f * Math.sin(a));
            v[2] = r.nextDouble() * 2 * Math.PI;
            v[3] = 1 / Math.pow(Math.max(1, Math.hypot(v[0], v[1])), 1.15);
        }
        double[] h = new double[n * n], dx = new double[n * n], dy = new double[n * n];
        double mh = 0, md = 0;
        for (int i = 0; i < n * n; i++) {
            for (double[] v : w) {
                double p = 2 * Math.PI * (v[0] * (i % n) + v[1] * (i / n)) / n + v[2], c = Math.cos(p) * v[3];
                h[i] += Math.sin(p) * v[3];
                dx[i] += c * v[0];
                dy[i] += c * v[1];
            }
            mh = Math.max(mh, Math.abs(h[i]));
            md = Math.max(md, Math.max(Math.abs(dx[i]), Math.abs(dy[i])));
        }
        ByteBuffer b = ByteBuffer.allocateDirect(n * n * 4);
        for (int i = 0; i < n * n; i++) {
            b.put((byte) (127.5 + 127 * dx[i] / md)).put((byte) (127.5 + 127 * dy[i] / md)).put((byte) (127.5 + 127 * h[i] / mh)).put((byte) 255);
        }
        return bild(b, n, n, GLES30.GL_REPEAT);
    }

    /** Drei Bergketten rundum, je Farbkanal die Höhe einer Kette. */
    private static int bergBild() {
        int n = 1024;
        Random r = new Random(11);
        double[][] kette = new double[3][n];
        for (int k = 0; k < 3; k++) {
            for (int f = 3 + 2 * k; f < 170; f = (int) Math.ceil(f * 1.45)) {
                double p = r.nextDouble() * 6.283, a = Math.pow(f, -0.95) * (0.7 + 0.6 * r.nextDouble());
                for (int i = 0; i < n; i++) kette[k][i] += a * (1 - 2 * Math.abs(Math.sin(Math.PI * f * i / n + p)));
            }
            double min = Arrays.stream(kette[k]).min().getAsDouble(), max = Arrays.stream(kette[k]).max().getAsDouble();
            for (int i = 0; i < n; i++) kette[k][i] = 0.25 + 0.75 * (kette[k][i] - min) / (max - min);
        }
        ByteBuffer b = ByteBuffer.allocateDirect(n * 4);
        for (int i = 0; i < n; i++) b.put((byte) (255 * kette[0][i])).put((byte) (255 * kette[1][i])).put((byte) (255 * kette[2][i])).put((byte) 255);
        return bild(b, n, 1, GLES30.GL_REPEAT);
    }

    private static int bild(ByteBuffer b, int w, int h, int rand) {
        int t = textur(h > 1 ? GLES30.GL_LINEAR_MIPMAP_LINEAR : GLES30.GL_LINEAR, rand);
        b.position(0);
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, b);
        if (h > 1) GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D);
        return t;
    }
}
