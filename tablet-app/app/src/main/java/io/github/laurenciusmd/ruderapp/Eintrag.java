package io.github.laurenciusmd.ruderapp;

/** Eine gespeicherte Einheit. */
final class Eintrag {
    /** Uhrzeit in Millisekunden, die Zeit dazwischen enthält auch Pausen. */
    final long beginn, ende;
    final int sekunden, meter, schlaege;
    /** Stelle im Trainingsplan und ob die geplante Zeit voll gerudert wurde. */
    final int stelle;
    final boolean erfuellt;

    Eintrag(long beginn, long ende, int sekunden, int meter, int schlaege, int stelle, boolean erfuellt) {
        this.beginn = beginn;
        this.ende = ende;
        this.sekunden = sekunden;
        this.meter = meter;
        this.schlaege = schlaege;
        this.stelle = stelle;
        this.erfuellt = erfuellt;
    }

    String zeile() {
        return "1;" + beginn + ";" + ende + ";" + sekunden + ";" + meter + ";" + schlaege + ";" + stelle + ";" + (erfuellt ? 1 : 0);
    }

    /** @return null bei einer unlesbaren Zeile */
    static Eintrag lies(String zeile) {
        String[] t = zeile.trim().split(";");
        if (t.length != 8 || !t[0].equals("1")) return null;
        try {
            return new Eintrag(Long.parseLong(t[1]), Long.parseLong(t[2]), Integer.parseInt(t[3]),
                    Integer.parseInt(t[4]), Integer.parseInt(t[5]), Integer.parseInt(t[6]), t[7].equals("1"));
        } catch (NumberFormatException fehler) {
            return null;
        }
    }
}
