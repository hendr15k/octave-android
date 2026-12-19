package de.hendr15k.octave;

import java.util.Locale;
import java.util.regex.Pattern;

/** Filtert bekannte Linker-/Gnuplot-Nebengeraeusche aus der Octave-Ausgabe. */
final class OutputFilter {
    // Gnuplot meldet das beim Rendern, obwohl die PNG-Ausgabe funktioniert.
    // Nur diese exakte Warnzeile unterdruecken, keine echten Temp-Fehler.
    private static final Pattern GNUPLOT_TMP_WARN =
            Pattern.compile("^\\s*line \\d+: cannot write temporary file\\s*$");

    private OutputFilter() {}

    static boolean suppressLine(String line) {
        if (line == null) return false;
        if (line.startsWith("WARNING: linker:") || line.startsWith("RUNPATH:")) return true;
        if (line.contains("Cannot open initial state save file")) return true;
        if (GNUPLOT_TMP_WARN.matcher(line).matches()) return true;
        if (line.contains("limits images to 8 bits per pixel")) return true;
        // Nur konkrete "not found"-Meldungen der System-Shell unterdruecken,
        // nicht die Ausgabe eines Skripts, die zufaellig mit einem Pfad beginnt.
        if (line.startsWith("/system/xbin/") || line.startsWith("/product/bin/")) {
            return line.toLowerCase(Locale.ROOT).contains("not found");
        }
        return false;
    }
}
