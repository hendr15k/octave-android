package de.hendr15k.octave;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/**
 * Klasse fuer die Vorbereitung eines Laufs: Kopie des Skripts ausserhalb
 * des Octave-Suchpfads.
 *
 * Octave stuft eine Datei auf dem Suchpfad als Funktionsdatei ein. Liegt das
 * Skript im scripts-Ordner (der fuer lokale Hilfsfunktionen im Suchpfad
 * steht), wuerde ein Skript mit eingebetteten Funktionen (z.B.
 * funktionen.m mit fak()) dadurch als Funktion ausgefuehrt statt als
 * Skript. Die zu startende Kopie liegt daher in einem eigenen Ordner,
 * der nicht im Suchpfad ist, waehrend der scripts-Ordner als Suchpfad
 * Hilfsfunktionen wie dz.m bereitstellt.
 */
final class RunSpec {
    private RunSpec() {}

    /** Bestimmt die Arbeitsdatei fuer einen Lauf. */
    static File copyTarget(File runDir, File script) {
        return new File(runDir, script.getName());
    }

    /** Kopiert script nach runDir, erstellt runDir, falls noetig. */
    static File copyToRunDir(File runDir, File script) throws IOException {
        if (runDir.exists() && !runDir.isDirectory()) {
            throw new IOException("Laufverzeichnis ist keine Verzeichnis: " + runDir.getAbsolutePath());
        }
        if (!runDir.mkdirs() && !runDir.isDirectory()) {
            throw new IOException("Laufverzeichnis konnte nicht angelegt werden: " + runDir.getAbsolutePath());
        }
        File target = copyTarget(runDir, script);
        try (FileInputStream in = new FileInputStream(script)) {
            Files.copy(in, target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
        return target;
    }

    /**
     * Alle --path-Eintraege fuer den Lauf: erst der Support-Ordner (mit
     * __app_main__), dann das Skriptverzeichnis. Ein fehlendes oder nicht
     * lesbares Skriptverzeichnis wird weggelassen. Die Eintraege werden
     * mit ':' verkettet, wie Octave es fuer --path erwartet.
     */
    static String pathArgument(File supportDir, File script, char pathSep) {
        String base = supportDir.getAbsolutePath();
        File parent = script == null ? null : script.getParentFile();
        if (parent == null || !parent.isDirectory()) return base;
        return base + pathSep + parent.getAbsolutePath();
    }
}
