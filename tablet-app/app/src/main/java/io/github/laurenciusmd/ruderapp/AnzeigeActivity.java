package io.github.laurenciusmd.ruderapp;

import android.app.Activity;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.drawable.GradientDrawable;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;

/** Vollbild-Anzeige. Die Werte kommen vom ESP32 über WLAN, zum Testen auf Wunsch aus der Simulation. */
public final class AnzeigeActivity extends Activity {
    private final Handler takt = new Handler(Looper.getMainLooper());
    private final Runnable schritt = this::aktualisiere;
    private AnzeigeView anzeige;
    private SzeneView szene;
    private Ruhe ruhe;
    private long start;
    private int vorlauf;
    private boolean simulation;
    private Sensor sensor;
    private final Einheit einheit = new Einheit();
    private Ablauf ablauf;
    private UebersichtView uebersicht;
    private Button beenden, neueVersion;
    private Aktualisierung aktualisierung;
    private long geprueft;
    private boolean warm;

    @Override
    protected void onCreate(Bundle zustand) {
        super.onCreate(zustand);
        anzeige = new AnzeigeView(this);
        Strecke weg;
        Etappen etappen;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(getAssets().open("ziele.txt"), StandardCharsets.UTF_8))) {
            weg = new Strecke(getAssets().open("elbe.bin"));
            etappen = Etappen.lies(r);
        } catch (IOException fehler) {
            throw new IllegalStateException("Streckendaten fehlen", fehler);
        }
        szene = new SzeneView(this, getIntent().getIntExtra("feinheit", 75) / 100f, weg, etappen, Math.max(1, getIntent().getIntExtra("tiere", 1)));
        FrameLayout ebenen = new FrameLayout(this);
        ebenen.addView(szene);
        ebenen.addView(anzeige);
        setContentView(ebenen);
        anzeige.setOnClickListener(v -> {
            ablauf.weiter(System.currentTimeMillis());
            aktualisiere();
        });
        sensor = new Sensor(this, einheit, getIntent().getStringExtra("sensor"));
        uebersicht = new UebersichtView(this, weg);
        ebenen.addView(uebersicht, 1);
        beenden = knopf("Einheit beenden", v -> {
            ablauf.beende(System.currentTimeMillis());
            ruhe = new Ruhe(SystemClock.elapsedRealtime());
            aktualisiere();
        });
        neueVersion = knopf("", v -> aktualisierung.installiere());
        aktualisierung = new Aktualisierung(this, this::zeigeVersion);
        FrameLayout.LayoutParams platz = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
        ebenen.addView(beenden, platz);
        FrameLayout.LayoutParams oben = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        oben.topMargin = oben.rightMargin = (int) (20 * getResources().getDisplayMetrics().density);
        neueVersion.setTextSize(22);
        ebenen.addView(neueVersion, oben);
        // Nur zum Testen: Simulation statt Sensor, Einstieg in den Ablauf und bereits geruderte Zeit in Sekunden.
        start = SystemClock.elapsedRealtime() - 1000L * Math.max(0, getIntent().getIntExtra("sekunde", 0));
        simulation = getIntent().getBooleanExtra("simulation", false);
        if (!simulation) szene.zuege = sensor.zuege;
        vorlauf = Math.max(0, getIntent().getIntExtra("vorlauf", 0));
        // Simulierte Einheiten landen in einer eigenen Datei und zählen nie für den echten Fortschritt.
        Speicher speicher = new Speicher(new File(getFilesDir(), simulation || getIntent().hasExtra("sensor") ? "simulation.txt" : "einheiten.txt"));
        ablauf = new Ablauf(einheit, speicher.lade(), speicher, ZoneId.systemDefault(), System.currentTimeMillis(), etappen);
    }

    @Override
    protected void onStart() {
        super.onStart();
        szene.onResume();
        ruhe = new Ruhe(SystemClock.elapsedRealtime());
        if (!simulation) sensor.starte();
        aktualisiere();
    }

    @Override
    protected void onStop() {
        takt.removeCallbacks(schritt);
        ablauf.sichere();
        sensor.stoppe();
        szene.spare(false);
        warm = false;
        szene.onPause();
        super.onStop();
    }

    @Override
    @SuppressWarnings("deprecation") // Der neue Weg fehlt vor Android 11.
    public void onWindowFocusChanged(boolean fokus) {
        super.onWindowFocusChanged(fokus);
        if (fokus) {
            anzeige.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    @Override
    protected void onDestroy() {
        aktualisierung.schliesse();
        super.onDestroy();
    }

    /** Neue Versionen nur auf der Startseite anbieten, nie beim Rudern. */
    private void zeigeVersion() {
        boolean da = aktualisierung.text != null && ablauf.phase == Ablauf.Phase.START;
        neueVersion.setVisibility(da ? View.VISIBLE : View.GONE);
        if (da) neueVersion.setText(aktualisierung.text);
    }

    private Button knopf(String text, View.OnClickListener aktion) {
        float dp = getResources().getDisplayMetrics().density;
        GradientDrawable form = new GradientDrawable();
        form.setColor(0xFF1E5A52);
        form.setCornerRadius(40 * dp);
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(0xFFDFE7E6);
        b.setTextSize(28);
        b.setBackground(form);
        b.setPadding((int) (44 * dp), (int) (20 * dp), (int) (44 * dp), (int) (20 * dp));
        b.setOnClickListener(aktion);
        return b;
    }

    /** Ab 38 Grad sparen, erst unter 36 Grad wieder volle Bildrate. Android liefert Zehntelgrad. */
    private boolean istWarm() {
        Intent akku = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        int temperatur = akku == null ? 0 : akku.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
        warm = temperatur >= (warm ? 360 : 380);
        return warm;
    }

    private void aktualisiere() {
        long jetzt = SystemClock.elapsedRealtime();
        Messwerte werte = simulation ? Simulation.melde(einheit, (int) ((jetzt - start) / 1000), vorlauf) : sensor.werte();
        ruhe.melde(werte, jetzt);
        szene.spare(istWarm());
        ablauf.melde(werte, jetzt, System.currentTimeMillis());
        szene.zeige(werte, ablauf.meter());
        boolean rudert = ablauf.phase == Ablauf.Phase.RUDERN, pause = rudert && ruhe.pause(jetzt);
        float hell = rudert ? ruhe.helligkeit(jetzt) : ruhe.dunkel(jetzt) ? 0.35f : 1;
        anzeige.zeige(werte, simulation, pause, hell, jetzt / 60_000, ablauf);
        uebersicht.setVisibility(rudert ? View.GONE : View.VISIBLE);
        uebersicht.setAlpha(hell);
        uebersicht.zeige(ablauf, jetzt / 60_000);
        if (!simulation && !rudert && sensor.host() != null && (geprueft == 0 || jetzt - geprueft > 600_000)) {
            geprueft = jetzt;
            aktualisierung.pruefe(sensor.host());
        }
        zeigeVersion();
        beenden.setVisibility(pause ? View.VISIBLE : View.GONE);
        anzeige.setKeepScreenOn(ruhe.bildschirmAnlassen(jetzt));
        takt.removeCallbacks(schritt);
        takt.postDelayed(schritt, 1000 - (jetzt - start) % 1000);
    }
}
