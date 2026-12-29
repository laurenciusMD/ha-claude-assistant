package io.github.laurenciusmd.ruderapp;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * Holt neue Versionen vom ESP32 am Rudergerät. Android nimmt sie nur an, wenn sie mit demselben Schlüssel
 * signiert sind wie die installierte App. Die Prüfsumme schützt vor unvollständigen Dateien.
 */
final class Aktualisierung {
    private static final String TAG = "RuderUpdate", ERGEBNIS = "io.github.laurenciusmd.ruderapp.UPDATE";
    private static final int HOECHSTENS = 20_000_000;

    /** Zeile aus app.txt: mobil-1|Paket|Versionsnummer|Versionsname|Länge|SHA-256 */
    static final class Stand {
        final int nummer, laenge;
        final String name, summe;

        private Stand(int nummer, String name, int laenge, String summe) {
            this.nummer = nummer;
            this.name = name;
            this.laenge = laenge;
            this.summe = summe;
        }

        /** @return null, wenn die Zeile nicht zu dieser App passt */
        static Stand lies(String zeile, String paket) {
            String[] t = zeile.trim().split("\\|");
            if (t.length != 6 || !t[0].equals("mobil-1") || !t[1].equals(paket) || !t[5].matches("[0-9a-f]{64}")) return null;
            try {
                int laenge = Integer.parseInt(t[4]);
                return laenge > 0 && laenge <= HOECHSTENS ? new Stand(Integer.parseInt(t[2]), t[3], laenge, t[5]) : null;
            } catch (NumberFormatException kaputt) {
                return null;
            }
        }
    }

    private final Context context;
    private final Runnable geaendert;
    private final Handler haupt = new Handler(Looper.getMainLooper());
    private String adresse;
    private Stand neu;
    private boolean laeuft;
    /** Text für den Knopf, null = nichts anzubieten. */
    String text;

    Aktualisierung(Context context, Runnable geaendert) {
        this.context = context;
        this.geaendert = geaendert;
        IntentFilter filter = new IntentFilter(ERGEBNIS);
        if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(antwort, filter, Context.RECEIVER_NOT_EXPORTED);
        else context.registerReceiver(antwort, filter, installiertNurSelbst(), null);
    }

    /** Vor Android 13 lässt sich der Empfänger nur über eine Berechtigung abschotten, die allein die App selbst hat. */
    private String installiertNurSelbst() {
        return context.getPackageName() + ".NUR_SELBST";
    }

    void schliesse() {
        context.unregisterReceiver(antwort);
        haupt.removeCallbacksAndMessages(null);
    }

    void pruefe(String host) {
        if (laeuft) return;
        laeuft = true;
        adresse = "http://" + host;
        new Thread(() -> {
            Stand s = null;
            try {
                s = Stand.lies(new String(lade("/app.txt", 1000), StandardCharsets.UTF_8), context.getPackageName());
            } catch (IOException fehler) {
                Log.i(TAG, "keine Auskunft: " + fehler.getMessage());
            }
            Stand gefunden = s;
            haupt.post(() -> {
                laeuft = false;
                neu = gefunden != null && gefunden.nummer > installiert() ? gefunden : null;
                melde(neu == null ? null : "Neue Version " + neu.name + " installieren");
            });
        }, "Update-Suche").start();
    }

    void installiere() {
        Stand s = neu;
        if (laeuft || s == null) return;
        laeuft = true;
        melde("Version " + s.name + " wird geladen");
        new Thread(() -> {
            try {
                byte[] apk = lade("/app.apk", s.laenge);
                if (apk.length != s.laenge || !summe(apk).equals(s.summe)) throw new IOException("Datei unvollständig");
                uebergib(apk);
            } catch (IOException | RuntimeException fehler) {
                Log.w(TAG, "nicht installiert", fehler);
                haupt.post(() -> gescheitert(fehler.getMessage()));
            }
        }, "Update").start();
    }

    @SuppressWarnings("deprecation") // Der Nachfolger fehlt vor Android 9.
    private int installiert() {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionCode;
        } catch (PackageManager.NameNotFoundException unmoeglich) {
            throw new IllegalStateException(unmoeglich);
        }
    }

    private void uebergib(byte[] apk) throws IOException {
        PackageInstaller installer = context.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        p.setAppPackageName(context.getPackageName());
        p.setSize(apk.length);
        // Ab der zweiten Aktualisierung fragt Android dann nicht mehr nach.
        if (Build.VERSION.SDK_INT >= 31) p.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
        int nr = installer.createSession(p);
        try (PackageInstaller.Session s = installer.openSession(nr)) {
            try (OutputStream o = s.openWrite("app", 0, apk.length)) {
                o.write(apk);
                s.fsync(o);
            }
            Intent ziel = new Intent(ERGEBNIS).setPackage(context.getPackageName());
            int art = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            s.commit(PendingIntent.getBroadcast(context, nr, ziel, art).getIntentSender());
        } catch (IOException | RuntimeException fehler) {
            installer.abandonSession(nr);
            throw fehler;
        }
    }

    private final BroadcastReceiver antwort = new BroadcastReceiver() {
        @Override
        @SuppressWarnings("deprecation") // Der Nachfolger fehlt vor Android 13.
        public void onReceive(Context c, Intent i) {
            int stand = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (stand == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent frage = i.getParcelableExtra(Intent.EXTRA_INTENT);
                if (frage != null) context.startActivity(frage);
            } else if (stand != PackageInstaller.STATUS_SUCCESS) {
                Log.w(TAG, "abgelehnt: " + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
                gescheitert(stand == PackageInstaller.STATUS_FAILURE_ABORTED ? "abgebrochen" : "von Android abgelehnt");
            }
        }
    };

    private void gescheitert(String grund) {
        laeuft = false;
        melde("Update " + grund + ", noch einmal versuchen");
    }

    private void melde(String neuerText) {
        text = neuerText;
        geaendert.run();
    }

    private byte[] lade(String pfad, int hoechstens) throws IOException {
        HttpURLConnection v = (HttpURLConnection) new URL(adresse + pfad).openConnection();
        v.setConnectTimeout(4_000);
        v.setReadTimeout(10_000);
        try {
            if (v.getResponseCode() != 200) throw new IOException("Antwort " + v.getResponseCode());
            ByteArrayOutputStream alles = new ByteArrayOutputStream();
            try (InputStream i = v.getInputStream()) {
                byte[] b = new byte[16384];
                for (int n; (n = i.read(b)) > 0; ) {
                    alles.write(b, 0, n);
                    if (alles.size() > hoechstens) throw new IOException("Datei zu groß");
                }
            }
            return alles.toByteArray();
        } finally {
            v.disconnect();
        }
    }

    static String summe(byte[] daten) {
        try {
            StringBuilder s = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(daten)) s.append(String.format("%02x", b));
            return s.toString();
        } catch (NoSuchAlgorithmException unmoeglich) {
            throw new IllegalStateException(unmoeglich);
        }
    }
}
