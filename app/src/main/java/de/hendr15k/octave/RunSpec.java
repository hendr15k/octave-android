package de.hendr15k.octave;

import java.io.File;

/**
 * Kommandopaket fuer einen Octave-Lauf.
 *
 * Die Octave-CLI wird mit dem Verzeichnis des auszufuehrenden Skripts als
 * zusaetzlichem Suchpfad gestartet. Dadurch findet Octave lokale
 * Hilfsfunktionen (z.B. dz.m) und m-Files neben dem Skript, auch wenn sich
 * das Arbeitsverzeichnis des Prozesses (HOME/octave-home) von dort unterscheidet.
 */
final class RunSpec {
    private RunSpec() {}

    /**
     * Alle --path-Eintraege fuer den Lauf: erst der Support-Ordner (mit
     * __app_main__), dann das Skriptverzeichnis. Ein fehlendes oder nicht
     * lesbares Skriptverzeichnis wird weggelassen. Die Eintraege werden
     * mit ':' verkettet, wie Octave es fuer --path erwartet.
     *
     * {@code pathSep} wird vom Aufrufer uebergeben (Leerstring = ein Eintrag).
     */
    static String pathArgument(File supportDir, File script, char pathSep) {
        String base = supportDir.getAbsolutePath();
        File parent = script == null ? null : script.getParentFile();
        if (parent == null || !parent.isDirectory()) return base;
        return base + pathSep + parent.getAbsolutePath();
    }
}
