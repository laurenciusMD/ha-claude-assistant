package io.github.laurenciusmd.ruderapp;

import android.util.Log;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** Legt die Einheiten als Textdatei im geschützten Bereich der App ab. */
final class Speicher implements Ablauf.Ablage {
    private static final String TAG = "RuderSpeicher";
    private final File datei;

    Speicher(File datei) {
        this.datei = datei;
    }

    List<Eintrag> lade() {
        List<Eintrag> liste = new ArrayList<>();
        if (!datei.exists()) return liste;
        try {
            for (String zeile : Files.readAllLines(datei.toPath(), StandardCharsets.UTF_8)) {
                Eintrag e = Eintrag.lies(zeile);
                if (e != null) liste.add(e);
                else if (!zeile.trim().isEmpty()) Log.w(TAG, "Zeile nicht lesbar");
            }
        } catch (IOException fehler) {
            // Lieber abbrechen, als den Verlauf mit einer leeren Liste zu überschreiben.
            throw new IllegalStateException("Verlauf nicht lesbar", fehler);
        }
        return liste;
    }

    /** Erst vollständig daneben schreiben, dann austauschen: So bleibt immer eine ganze Datei übrig. */
    @Override
    public void sichere(List<Eintrag> eintraege) {
        StringBuilder text = new StringBuilder();
        for (Eintrag e : eintraege) text.append(e.zeile()).append('\n');
        File neu = new File(datei.getPath() + ".neu");
        try (FileOutputStream aus = new FileOutputStream(neu)) {
            aus.write(text.toString().getBytes(StandardCharsets.UTF_8));
            aus.getFD().sync();
        } catch (IOException fehler) {
            Log.e(TAG, "Einheit nicht gespeichert", fehler);
            return;
        }
        if (!neu.renameTo(datei)) Log.e(TAG, "Einheit nicht gespeichert, Austausch misslungen");
    }
}
