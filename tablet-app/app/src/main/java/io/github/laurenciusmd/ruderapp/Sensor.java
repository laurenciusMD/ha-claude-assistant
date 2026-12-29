package io.github.laurenciusmd.ruderapp;

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/** Verbindung zum ESP32 am Rudergerät über das Heimnetz. Findet ihn über seinen Dienstnamen und liest nur mit. */
final class Sensor {
    private static final String TAG = "RuderSensor", DIENST = "_rudersensor._tcp.";
    /** Der Sensor meldet sich jede Sekunde. */
    private static final int STILLE_MS = 4_000;

    final Zugerkennung zuege = new Zugerkennung();
    private final Handler haupt = new Handler(Looper.getMainLooper());
    private final NsdManager netz;
    private final Einheit einheit;
    private final String test;
    private final Runnable suchen = this::suche;
    private NsdManager.DiscoveryListener sucher;
    private boolean aktiv, verbunden;
    private String host;
    /** Nur der jüngste Lauf darf melden, ältere Fäden beenden sich. */
    private volatile int lauf;
    private volatile Socket leitung;

    /** @param test "Adresse:Port" einer abgespielten Aufnahme statt der Suche, sonst null */
    Sensor(Context context, Einheit einheit, String test) {
        this.test = test;
        this.einheit = einheit;
        netz = context.getApplicationContext().getSystemService(NsdManager.class);
    }

    void starte() {
        if (aktiv) return;
        aktiv = true;
        suche();
    }

    void stoppe() {
        aktiv = verbunden = false;
        lauf++;
        haupt.removeCallbacksAndMessages(null);
        beendeSuche();
        schliesse(leitung);
    }

    /** Adresse des verbundenen Sensors, sonst null. */
    String host() {
        return verbunden ? host : null;
    }

    Messwerte werte() {
        if (verbunden) einheit.melde(zuege.daten(SystemClock.elapsedRealtime()));
        return einheit.werte(verbunden ? Messwerte.Status.VERBUNDEN : Messwerte.Status.SUCHE);
    }

    private void suche() {
        if (!aktiv || sucher != null) return;
        if (test != null) {
            String[] t = test.split(":");
            int nr = ++lauf;
            new Thread(() -> lies(new InetSocketAddress(t[0], Integer.parseInt(t[1])), nr), "Sensor").start();
            return;
        }
        sucher = new NsdManager.DiscoveryListener() {
            @Override public void onDiscoveryStarted(String art) {}
            @Override public void onDiscoveryStopped(String art) {}
            @Override public void onServiceLost(NsdServiceInfo dienst) {}
            @Override public void onStopDiscoveryFailed(String art, int fehler) {}

            @Override public void onStartDiscoveryFailed(String art, int fehler) {
                Log.w(TAG, "Suche nicht möglich, Fehler " + fehler);
                haupt.post(() -> {
                    if (sucher == this) sucher = null;
                    nochmal();
                });
            }

            @Override public void onServiceFound(NsdServiceInfo dienst) {
                haupt.post(() -> {
                    if (sucher == this) loeseAuf(dienst);
                });
            }
        };
        netz.discoverServices(DIENST, NsdManager.PROTOCOL_DNS_SD, sucher);
        // Verpasst Android die Antwort, hilft nur eine neue Suche.
        haupt.postDelayed(this::erneuere, 15_000);
    }

    private void erneuere() {
        if (!aktiv || sucher == null) return;
        beendeSuche();
        nochmal();
    }

    private void nochmal() {
        haupt.removeCallbacks(suchen);
        if (aktiv) haupt.postDelayed(suchen, 1_000);
    }

    private void beendeSuche() {
        NsdManager.DiscoveryListener alt = sucher;
        sucher = null;
        if (alt == null) return;
        try {
            netz.stopServiceDiscovery(alt);
        } catch (IllegalArgumentException schonBeendet) {
            Log.i(TAG, "Suche war schon beendet");
        }
    }

    @SuppressWarnings("deprecation") // Der Nachfolger fehlt vor Android 14.
    private void loeseAuf(NsdServiceInfo dienst) {
        netz.resolveService(dienst, new NsdManager.ResolveListener() {
            @Override public void onResolveFailed(NsdServiceInfo d, int fehler) {
                Log.w(TAG, "Adresse nicht lesbar, Fehler " + fehler);
            }

            @Override public void onServiceResolved(NsdServiceInfo d) {
                InetSocketAddress ziel = new InetSocketAddress(d.getHost(), d.getPort());
                haupt.post(() -> {
                    if (!aktiv || sucher == null) return;
                    haupt.removeCallbacksAndMessages(null);
                    beendeSuche();
                    int nr = ++lauf;
                    host = ziel.getAddress().getHostAddress();
                    new Thread(() -> lies(ziel, nr), "Sensor").start();
                });
            }
        });
    }

    private void lies(InetSocketAddress ziel, int nr) {
        try (Socket s = new Socket()) {
            leitung = s;
            s.connect(ziel, 3_000);
            s.setSoTimeout(STILLE_MS);
            BufferedReader r = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.US_ASCII));
            for (String zeile; nr == lauf && (zeile = r.readLine()) != null; ) {
                String z = zeile;
                long ms = SystemClock.elapsedRealtime();
                haupt.post(() -> {
                    if (nr == lauf) empfange(z, ms);
                });
            }
        } catch (IOException fehler) {
            Log.i(TAG, "getrennt: " + fehler.getMessage());
        }
        haupt.post(() -> {
            if (nr != lauf) return;
            verbunden = false;
            nochmal();
        });
    }

    private void empfange(String zeile, long ms) {
        if (!verbunden) Log.i(TAG, "verbunden");
        verbunden = true;
        melde(zuege, zeile, ms);
    }

    /** "Z,Schalter,Mikrosekunden" ist ein Impuls, "L" ein Lebenszeichen. */
    static void melde(Zugerkennung zuege, String zeile, long ms) {
        String[] t = zeile.split(",");
        if (t.length != 3 || !t[0].equals("Z")) return;
        try {
            int schalter = Integer.parseInt(t[1]);
            if (schalter == 1 || schalter == 2) zuege.impuls(schalter, Long.parseLong(t[2]), ms);
        } catch (NumberFormatException kaputt) {
            Log.w(TAG, "Zeile nicht lesbar");
        }
    }

    private static void schliesse(Socket s) {
        if (s == null) return;
        // Schließen wartet nicht aufs Netz, darf aber auf dem Hauptfaden keine Ausnahme auslösen.
        new Thread(() -> {
            try {
                s.close();
            } catch (IOException egal) {
                Log.i(TAG, "Leitung war schon zu");
            }
        }).start();
    }
}
