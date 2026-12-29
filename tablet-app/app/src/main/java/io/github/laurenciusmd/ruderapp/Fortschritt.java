package io.github.laurenciusmd.ruderapp;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Punkte, Level, Serie und Planstand. Alles wird aus den gespeicherten Einheiten berechnet,
 * nach festen Regeln: 10 Punkte je volle Minute, 20 für die erste geplante Einheit am Tag,
 * 50 für das Wochenziel, 25 je erreichtem Ziel an der Elbe. Das Wochenziel sind drei Tage mit mindestens zehn Minuten.
 */
final class Fortschritt {
    static final int JE_MINUTE = 10, PLAN = 20, WOCHE = 50, ZIEL = 25, TAGE = 3, MINDEST_SEKUNDEN = 600;
    static final int WOCHEN = 8;
    /** Nach so vielen Tagen Pause geht der Plan eine Woche zurück. */
    static final int LANGE_PAUSE_TAGE = 14;

    private static final String[] NAMEN = {"Erste Züge", "Im Boot", "Ruhiges Wasser", "Guter Rhythmus", "Im Fluss",
        "Langstrecke", "Rückenwind", "Regatta", "Finallauf", "Meisterklasse"};

    enum Abzeichen {
        ERSTE("Leinen los", "erste Einheit"),
        WOCHENZIEL("Woche geschafft", "erstes Wochenziel"),
        FUENF_KM("5 Kilometer", "zusammen gerudert"),
        ZEHN("Zehnerkarte", "zehn Einheiten"),
        ZWANZIG_MINUTEN("Langer Atem", "20 Minuten in einer Einheit"),
        VIER_WOCHEN("Dranbleiben", "vier Wochenziele in Folge"),
        MARATHON("Marathon", "42,2 Kilometer zusammen"),
        PLAN("Aufbau geschafft", "alle 24 Einheiten des Plans");

        final String name, bedingung;

        Abzeichen(String name, String bedingung) {
            this.name = name;
            this.bedingung = bedingung;
        }
    }

    /** Erreichte Ziele an der Elbe. */
    int ziele;
    int punkte, stelle, einheiten, meter, sekunden;
    /** Erreichte Tage dieser Woche und Wochenziele in Folge. */
    int tage, serie;
    boolean heuteErledigt;
    /** Minuten der letzten acht Wochen, die laufende zuletzt. */
    final int[] minuten = new int[WOCHEN];
    final Set<Abzeichen> abzeichen = EnumSet.noneOf(Abzeichen.class);

    static Fortschritt aus(List<Eintrag> eintraege, LocalDate heute, ZoneId zone, Etappen etappen) {
        Fortschritt f = new Fortschritt();
        Map<LocalDate, Integer> wocheSekunden = new HashMap<>();
        Map<LocalDate, Set<LocalDate>> wocheTage = new HashMap<>();
        Map<LocalDate, Integer> tagSekunden = new HashMap<>();
        Set<LocalDate> geplant = new HashSet<>();
        LocalDate letzter = null;
        for (Eintrag e : eintraege) {
            LocalDate tag = Instant.ofEpochMilli(e.beginn).atZone(zone).toLocalDate(), woche = montag(tag);
            if (letzter != null) f.pause(letzter, tag);
            letzter = tag;
            f.einheiten++;
            f.meter += e.meter;
            f.sekunden += e.sekunden;
            f.punkte += e.sekunden / 60 * JE_MINUTE;
            if (e.erfuellt && geplant.add(tag)) {
                f.punkte += PLAN;
                f.stelle++;
            }
            wocheSekunden.merge(woche, e.sekunden, Integer::sum);
            if (tagSekunden.merge(tag, e.sekunden, Integer::sum) >= MINDEST_SEKUNDEN) {
                Set<LocalDate> t = wocheTage.computeIfAbsent(woche, k -> new HashSet<>());
                if (t.add(tag) && t.size() == TAGE) {
                    f.punkte += WOCHE;
                    f.abzeichen.add(Abzeichen.WOCHENZIEL);
                    if (f.reihe(wocheTage, woche) >= 4) f.abzeichen.add(Abzeichen.VIER_WOCHEN);
                }
            }
            if (e.sekunden >= 1200) f.abzeichen.add(Abzeichen.ZWANZIG_MINUTEN);
            if (f.stelle >= Trainingsplan.EINHEITEN) f.abzeichen.add(Abzeichen.PLAN);
        }
        if (letzter != null) f.pause(letzter, heute);
        f.heuteErledigt = geplant.contains(heute);
        if (f.einheiten >= 1) f.abzeichen.add(Abzeichen.ERSTE);
        if (f.einheiten >= 10) f.abzeichen.add(Abzeichen.ZEHN);
        if (f.meter >= 5000) f.abzeichen.add(Abzeichen.FUENF_KM);
        if (f.meter >= 42195) f.abzeichen.add(Abzeichen.MARATHON);

        f.ziele = etappen.erreicht(f.meter);
        f.punkte += f.ziele * ZIEL;

        LocalDate woche = montag(heute);
        for (int i = 0; i < WOCHEN; i++) f.minuten[WOCHEN - 1 - i] = wocheSekunden.getOrDefault(woche.minusWeeks(i), 0) / 60;
        f.tage = wocheTage.getOrDefault(woche, new HashSet<>()).size();
        // Die laufende Woche kann die Serie verlängern, aber noch nicht beenden.
        f.serie = f.reihe(wocheTage, f.tage >= TAGE ? woche : woche.minusWeeks(1));
        return f;
    }

    private void pause(LocalDate von, LocalDate bis) {
        if (ChronoUnit.DAYS.between(von, bis) > LANGE_PAUSE_TAGE) stelle = Math.max(0, stelle - Trainingsplan.PRO_WOCHE);
    }

    private int reihe(Map<LocalDate, Set<LocalDate>> wocheTage, LocalDate woche) {
        int n = 0;
        while (wocheTage.getOrDefault(woche.minusWeeks(n), new HashSet<>()).size() >= TAGE) n++;
        return n;
    }

    private static LocalDate montag(LocalDate tag) {
        return tag.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    /** Level 2 ab 100 Punkten, danach wird jeder Schritt um 100 Punkte größer. */
    static int ab(int level) {
        return 50 * level * (level - 1);
    }

    int level() {
        int l = 1;
        while (punkte >= ab(l + 1)) l++;
        return l;
    }

    String levelName() {
        return NAMEN[Math.min(level(), NAMEN.length) - 1];
    }
}
