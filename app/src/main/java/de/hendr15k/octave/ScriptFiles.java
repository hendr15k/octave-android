package de.hendr15k.octave;

import java.io.File;
import java.util.Locale;

/** Reine Dateinamen-Logik fuer die Skriptverwaltung (ohne Android-Abhaengigkeiten). */
final class ScriptFiles {
    private ScriptFiles() {}

    /**
     * Liefert einen noch nicht belegten Dateinamen im Stil base.m, base2.m, base3.m ...
     * So legt "Neues Skript" keine bestehende Datei still ueber.
     */
    static String uniqueName(File dir, String base) {
        String name = base + ".m";
        int n = 2;
        while (new File(dir, name).exists()) {
            name = base + n + ".m";
            n++;
        }
        return name;
    }

    /** Normalisiert eine Benutzereingabe zu einem sicheren Dateinamen mit Endung .m. */
    static String normalizeName(String raw) {
        String name = raw == null ? "" : raw.trim();
        if (name.toLowerCase(Locale.ROOT).endsWith(".m")) {
            name = name.substring(0, name.length() - 2);
        }
        name = name.replaceAll("[^A-Za-z0-9_\\-.]", "_");
        while (name.startsWith(".")) {
            name = name.substring(1);
        }
        if (name.isEmpty()) name = "skript";
        return name + ".m";
    }
}
