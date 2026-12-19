package de.hendr15k.octave;

import java.util.Locale;

/** Filtert bekannte Linker-/Gnuplot-Nebengeraeusche aus der Octave-Ausgabe. */
final class OutputFilter {
    private OutputFilter() {}

    static boolean suppressLine(String line) {
        if (line == null) return false;
        if (line.startsWith("WARNING: linker:") || line.startsWith("RUNPATH:")) return true;
        if (line.contains("Cannot open initial state save file")) return true;
        if (line.contains("limits images to 8 bits per pixel")) return true;
        // Nur konkrete "not found"-Meldungen der System-Shell unterdruecken,
        // nicht die Ausgabe eines Skripts, die zufaellig mit einem Pfad beginnt.
        if (line.startsWith("/system/xbin/") || line.startsWith("/product/bin/")) {
            return line.toLowerCase(Locale.ROOT).contains("not found");
        }
        return false;
    }
}
