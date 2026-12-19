package de.hendr15k.octave;

import android.content.Context;
import android.os.Build;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Bruecke zur echten GNU-Octave-CLI (11.3.0, aus Termux-Paketen).
 * Die ausfuehrbaren Dateien und Shared Libraries liegen im nativeLibraryDir
 * des APKs, die Octave-Daten (m-Files, fonts, Doku) nach dem ersten Start
 * entpackt im App-Datenverzeichnis.
 */
final class NativeOctave {
    static final String RUNTIME_STAMP = "octave-11.3.0-termux8";

    interface Listener {
        void onOutput(String text, boolean error);
        void onExit(int code);
    }

    private final Context ctx;
    private final String libDir;
    private final File homeDir;
    private final File home;      // OCTAVE_HOME
    private final File tmpDir;
    private final File plotsDir;
    private final File supportDir;
    private final File runDir;
    private final File aliasesDir;
    private final File binDir;
    private final Object prepareLock = new Object();
    private final RunControl control = new RunControl();

    NativeOctave(Context context) {
        ctx = context.getApplicationContext();
        libDir = ctx.getApplicationInfo().nativeLibraryDir;
        homeDir = new File(ctx.getFilesDir(), "octave-home");
        home = new File(ctx.getFilesDir(), "octave");
        tmpDir = new File(ctx.getCacheDir(), "octave-tmp");
        plotsDir = new File(ctx.getCacheDir(), "plots");
        supportDir = new File(home, "support");
        runDir = new File(ctx.getFilesDir(), "run");
        aliasesDir = new File(home, "libaliases");
        binDir = new File(home, "bin");
    }

    private boolean dataExtracted() {
        File stamp = new File(home, ".stamp");
        File m = new File(home, "share/octave/11.3.0/m");
        if (!stamp.isFile() || !m.isDirectory()) return false;
        try {
            return RUNTIME_STAMP.equals(new String(Files.readAllBytes(stamp.toPath()),
                    StandardCharsets.UTF_8).trim());
        } catch (IOException e) {
            return false;
        }
    }

    boolean isPrepared() {
        return dataExtracted() && new File(home, "etc/fonts/fonts.conf").isFile();
    }

    /** Entpackt beim ersten Start die Octave-Daten und schreibt Konfigurationen. */
    void prepare() throws IOException {
        synchronized (prepareLock) {
            homeDir.mkdirs();
            tmpDir.mkdirs();
            boolean dataOk = dataExtracted();
            if (!dataOk) {
                if (home.exists()) deleteRecursive(home);
                home.mkdirs();
            }

            // assets/octave-data.zip entpacken
            if (!dataOk) {
                int fileCount = 0;
                try (ZipInputStream zis = new ZipInputStream(ctx.getAssets().open("octave-data.zip"))) {
                    ZipEntry e;
                    byte[] buf = new byte[65536];
                    while ((e = zis.getNextEntry()) != null) {
                        File out = new File(home, e.getName());
                        String canon = out.getCanonicalPath();
                        if (!canon.startsWith(home.getCanonicalPath() + File.separator)) continue;
                        if (e.isDirectory()) {
                            out.mkdirs();
                            continue;
                        }
                        File parent = out.getParentFile();
                        if (parent != null) parent.mkdirs();
                        try (FileOutputStream fos = new FileOutputStream(out)) {
                            int n;
                            while ((n = zis.read(buf)) > 0) fos.write(buf, 0, n);
                        }
                        fileCount++;
                    }
                }
                if (fileCount == 0) throw new IOException("octave-data.zip fehlt oder ist leer");
            }

            // Konfigurationsdateien immer aus den Vorlagen erzeugen: auch wenn
            // die Daten schon entpackt sind, kann z.B. fonts.conf fehlen oder
            // eine Vorlage aktualisiert worden sein.
            File fontsTemplate = new File(home, "etc/fonts/fonts.conf.template");
            if (fontsTemplate.isFile()) {
                writeFromTemplate(fontsTemplate, new File(home, "etc/fonts/fonts.conf"));
            }

            // Plugins (.oct) liegen als liboct_*.so im nativeLibraryDir.
            // Octave erkennt den Ladetyp an der Endung .oct, deshalb bekommen
            // die Plugins hier Symlinks mit .oct-Namen auf das nativeLibraryDir.
            String triple = androidTriple();
            File octDir = new File(home, "lib/octave/11.3.0/oct");
            File[] dirs = octDir.listFiles();
            if (dirs != null) {
                for (File d : dirs) {
                    if (!d.getName().equals(triple)) {
                        deleteRecursive(d); // fremde ABI
                    }
                }
            }
            File octPlugins = new File(octDir, triple);
            octPlugins.mkdirs();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(
                    ctx.getAssets().open("octave-octfiles.txt"), StandardCharsets.UTF_8))) {
                String stem;
                while ((stem = br.readLine()) != null) {
                    stem = stem.trim();
                    if (stem.isEmpty()) continue;
                    File target = new File(libDir, "liboct_" + stem + ".so");
                    Path link = new File(octPlugins, stem + ".oct").toPath();
                    ensureSymlink(link, target.toPath());
                }
            }
            File pkgTpl = new File(octPlugins, "PKG_ADD.template");
            if (pkgTpl.isFile()) {
                String s = new String(Files.readAllBytes(pkgTpl.toPath()), StandardCharsets.UTF_8);
                s = s.replace("@OCTAVE_HOME@", home.getAbsolutePath())
                     .replace("@TRIPLE@", triple);
                writeText(new File(octPlugins, "PKG_ADD"), s);
            }
            homeDir.mkdirs();
            tmpDir.mkdirs();
            supportDir.mkdirs();
            runDir.mkdirs();
            createLibraryAliases();
            createPythonModuleAliases();
            createBinAliases();
            writeSupportFiles();

            File stamp = new File(home, ".stamp");
            try (FileOutputStream fos = new FileOutputStream(stamp)) {
                fos.write(RUNTIME_STAMP.getBytes(StandardCharsets.UTF_8));
            }
        }
    }

    private String androidAbi() {
        String abi = Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : Build.CPU_ABI;
        if (abi != null && abi.startsWith("x86_64")) return "x86_64";
        return "arm64-v8a";
    }

    /**
     * Android entpackt aus lib/<abi>/ nur Dateien, die exakt lib*.so heissen.
     * Versionierte Bibliotheken (libz.so.1 ...) liegen deshalb unter einem
     * bereinigten Namen im nativeLibraryDir; hier bekommen sie ihren echten
     * SONAME als Symlink in einem eigenen LD_LIBRARY_PATH-Verzeichnis.
     */
    private void createLibraryAliases() throws IOException {
        // Nicht komplett loeschen: waehrend eines laufenden/startenden Prozesses
        // duerfen die Aliase nicht fuer einen Moment fehlen. Nur abweichende
        // oder fehlende Symlinks werden ersetzt.
        aliasesDir.mkdirs();
        String assetName = "octave-aliases-" + androidAbi() + ".txt";
        try (BufferedReader br = new BufferedReader(new InputStreamReader(
                ctx.getAssets().open(assetName), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                int eq = line.indexOf('=');
                if (eq <= 0) continue;
                String oldName = line.substring(0, eq);
                String newName = line.substring(eq + 1);
                File target = new File(libDir, newName);
                if (!target.exists()) continue;
                ensureSymlink(new File(aliasesDir, oldName).toPath(), target.toPath());
            }
        }
    }

    private static void ensureSymlink(Path link, Path target) {
        try {
            if (Files.isSymbolicLink(link) && Files.readSymbolicLink(link).equals(target)) return;
            Files.deleteIfExists(link);
            Files.createSymbolicLink(link, target);
        } catch (IOException ignored) {
            // Falls Symlinks nicht erlaubt sind: patchelf-Variante noetig
        }
    }

    /** gnuplot muss unter dem Namen "gnuplot" im PATH auffindbar sein;
     *  python3 ist die Bruecke des Symbolic-Pakets zu SymPy. */
    private void createBinAliases() {
        binDir.mkdirs();
        ensureSymlink(new File(binDir, "gnuplot").toPath(),
                new File(libDir, "libgnuplotbin.so").toPath());
        ensureSymlink(new File(binDir, "python3").toPath(),
                new File(libDir, "libpythoncli.so").toPath());
    }

    /**
     * Python-Erweiterungsmodule liegen als libpym_*.so im nativeLibraryDir
     * (W^X: das App-Datenverzeichnis ist nicht ausfuehrbar). Damit Python sie
     * unter ihren echten Namen in lib-dynload findet, bekommen sie dort
     * Symlinks: Zeilen "relpfad=libpym_....so" in octave-pyalias-<abi>.txt.
     */
    private void createPythonModuleAliases() throws IOException {
        String assetName = "octave-pyalias-" + androidAbi() + ".txt";
        try (BufferedReader br = new BufferedReader(new InputStreamReader(
                ctx.getAssets().open(assetName), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                int eq = line.indexOf('=');
                if (eq <= 0) continue;
                String relPath = line.substring(0, eq).trim();
                String libName = line.substring(eq + 1).trim();
                File target = new File(libDir, libName);
                if (!target.exists()) continue;
                File link = new File(home, relPath);
                File parent = link.getParentFile();
                if (parent != null) parent.mkdirs();
                ensureSymlink(link.toPath(), target.toPath());
            }
        }
    }

    private String androidTriple() {
        String abi = Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : Build.CPU_ABI;
        if (abi != null && abi.startsWith("x86_64")) return "x86_64-pc-linux-android";
        return "aarch64-unknown-linux-android";
    }

    private void writeFromTemplate(File template, File target) throws IOException {
        String s = new String(Files.readAllBytes(template.toPath()), StandardCharsets.UTF_8);
        s = s.replace("@OCTAVE_HOME@", home.getAbsolutePath())
             .replace("@CACHE_DIR@", tmpDir.getAbsolutePath())
             .replace("@LIBDIR@", libDir);
        try (FileOutputStream fos = new FileOutputStream(target)) {
            fos.write(s.getBytes(StandardCharsets.UTF_8));
        }
    }

    private void writeSupportFiles() throws IOException {
        writeText(new File(supportDir, "__app_main__.m"),
                "function __app_main__ (script_file, outdir)\n" +
                "  warning (\"off\", \"Octave:gnuplot-graphics\");\n" +
                "  warning (\"off\", \"print:nogs\");\n" +
                "  warning (\"off\", \"Octave:function-name-clash\");\n" +
                "  try\n" +
                "    pkg (\"load\", \"symbolic\");\n" +
                "  catch\n" +
                "  end_try_catch\n" +
                "  graphics_toolkit (\"gnuplot\");\n" +
                "  set (0, \"defaultfigurevisible\", \"off\");\n" +
                "  unwind_protect\n" +
                "    __app_run_script__ (script_file);\n" +
                "  unwind_protect_cleanup\n" +
                "    try\n" +
                "      __app_save_figures__ (outdir);\n" +
                "    catch err\n" +
                "      fprintf (stderr, \"warning: Plot konnte nicht gespeichert werden: %s\\n\", err.message);\n" +
                "    end_try_catch\n" +
                "  end_unwind_protect\n" +
                "endfunction\n" +
                "\n" +
                "function __app_run_script__ (script_file)\n" +
                "  source (script_file);\n" +
                "endfunction\n");
        writeText(new File(supportDir, "__app_save_figures__.m"),
                "function __app_save_figures__ (outdir)\n" +
                "  h = get (0, \"children\");\n" +
                "  figs = [];\n" +
                "  for k = 1:numel (h)\n" +
                "    if (strcmp (get (h(k), \"type\"), \"figure\"))\n" +
                "      figs(end+1) = h(k);\n" +
                "    endif\n" +
                "  endfor\n" +
                "  figs = sort (figs);\n" +
                "  for k = 1:numel (figs)\n" +
                "    fname = fullfile (outdir, sprintf (\"figure_%02d.png\", k));\n" +
                "    print (figs(k), \"-dpngcairo\", fname);\n" +
                "  endfor\n" +
                "endfunction\n");
    }

    private static void writeText(File f, String s) throws IOException {
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write(s.getBytes(StandardCharsets.UTF_8));
        }
    }

    /** Muss vor dem Start eines neuen Laufs aufgerufen werden (auf dem UI-Thread). */
    void resetCancel() {
        control.reset();
    }

    /** Fuehrt ein Skript in einem eigenen octave-cli-Prozess aus. */
    void run(File script, Listener listener) {
        Process p = null;
        int code = 1;
        boolean failed = false;
        String errMsg = null;
        try {
            prepare();
            plotsDir.mkdirs();
            File[] old = plotsDir.listFiles();
            if (old != null) for (File f : old) deleteRecursive(f);

            // Skript in einen separaten Lauf-Ordner kopieren und das
            // Originalverzeichnis in den Suchpfad legen. Octave wuerde eine
            // Datei auf dem Suchpfad sonst als Funktionsdatei behandeln:
            // Skripte mit eingebetteten Funktionen (funktionen.m) wuerden
            // dann als Funktion statt als Skript laufen. Die Kopie liegt
            // ausserhalb des Suchpfads, waehrend files/scripts lokale
            // Hilfsfunktionen (dz.m, GP-Helfer) bereitstellt.
            File runScript = RunSpec.copyToRunDir(runDir, script);
            String scriptPath = runScript.getAbsolutePath().replace("'", "''");
            String outPath = plotsDir.getAbsolutePath().replace("'", "''");
            String eval = "__app_main__('" + scriptPath + "', '" + outPath + "')";

            String octPath = RunSpec.pathArgument(supportDir, script, ':');
            // Lokale Hilfsfunktionen im scripts-Ordner sind auch fuer Skripte
            // ausserhalb (vom Handy geoeffnete Dateien) auf dem Suchpfad.
            File scriptsDir = new File(ctx.getFilesDir(), "scripts");
            File scriptDir = script.getParentFile();
            if (scriptsDir.isDirectory()
                    && (scriptDir == null || !scriptsDir.getAbsolutePath().equals(scriptDir.getAbsolutePath()))) {
                octPath += ":" + scriptsDir.getAbsolutePath();
            }

            ProcessBuilder pb = new ProcessBuilder(
                    new File(libDir, "liboctavecli.so").getAbsolutePath(),
                    "--no-gui", "--no-window-system", "--no-init-file", "--quiet",
                    "--path", octPath,
                    "--eval", eval);
            pb.directory(homeDir);
            pb.redirectErrorStream(false);
            pb.environment().put("LD_LIBRARY_PATH", libDir + ":" + aliasesDir.getAbsolutePath());
            pb.environment().put("PATH", binDir.getAbsolutePath() + ":" + libDir
                    + ":/system/bin");
            pb.environment().put("OCTAVE_HOME", home.getAbsolutePath());
            pb.environment().put("HOME", homeDir.getAbsolutePath());
            pb.environment().put("TMPDIR", tmpDir.getAbsolutePath());
            pb.environment().put("TMP", tmpDir.getAbsolutePath());
            pb.environment().put("TEMP", tmpDir.getAbsolutePath());
            pb.environment().put("FONTCONFIG_FILE",
                    new File(home, "etc/fonts/fonts.conf").getAbsolutePath());
            pb.environment().put("LANG", "C.UTF-8");
            pb.environment().put("LC_ALL", "C.UTF-8");
            // Python (Symbolic-Paket): Stdlib + SymPy/mpmath liegen im App-Datenverzeichnis
            pb.environment().put("PYTHONHOME", new File(home, "python").getAbsolutePath());
            pb.environment().put("PYTHONNOUSERSITE", "1");

            p = pb.start();
            if (control.attach(p)) {
                // Abbruch ist waehrend prepare() eingegangen, bevor der Prozess
                // registriert war: sofort beenden, statt das Skript laufen zu lassen.
                p.destroyForcibly();
            }
            Process proc = p;
            Thread outReader = streamReader(proc.getInputStream(), false, listener);
            Thread errReader = streamReader(proc.getErrorStream(), true, listener);
            outReader.start();
            errReader.start();
            code = proc.waitFor();
            outReader.join(2000);
            errReader.join(2000);
            if (outReader.isAlive() || errReader.isAlive()) {
                // Kindprozesse koennen die Pipes offen halten: schliessen beendet
                // die Reader-Threads, statt sie (und ihre FDs) zu leaken.
                try { proc.getInputStream().close(); } catch (IOException ignored) { }
                try { proc.getErrorStream().close(); } catch (IOException ignored) { }
                outReader.join(500);
                errReader.join(500);
            }
            if (control.isCancelled()) code = -1;
        } catch (Throwable e) {
            failed = true;
            String msg = e.getMessage() != null ? e.getMessage() : e.toString();
            errMsg = msg;
            if (p != null) {
                try { p.destroyForcibly(); } catch (Throwable ignored) { }
            }
        } finally {
            if (p != null) control.detach(p);
        }
        if (failed) {
            listener.onOutput("error: " + errMsg, true);
            listener.onExit(1);
        } else {
            listener.onExit(code);
        }
    }

    private Thread streamReader(InputStream in, boolean error, Listener listener) {
        Thread t = new Thread(() -> {
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8), 8192)) {
                String line;
                while ((line = br.readLine()) != null) {
                    // Harmlose Linker-/Gnuplot-Meldungen nicht in die Konsole spuelen;
                    // stdout bleibt ungefiltert, damit Skriptausgaben nie verschwinden.
                    if (error && OutputFilter.suppressLine(line)) continue;
                    listener.onOutput(line + "\n", error);
                }
            } catch (IOException ignored) {
            }
        }, error ? "octave-err" : "octave-out");
        t.setDaemon(true);
        return t;
    }

    void stop() {
        Process p = control.cancel();
        if (p != null) {
            p.destroy();
            try {
                Thread.sleep(300);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            if (p.isAlive()) p.destroyForcibly();
        }
    }

    List<File> plotFiles() {
        List<File> out = new ArrayList<>();
        File[] files = plotsDir.listFiles((d, n) -> n.endsWith(".png"));
        if (files != null) {
            Collections.addAll(out, files);
            Collections.sort(out, (a, b) -> a.getName().compareTo(b.getName()));
        }
        return out;
    }

    private static void deleteRecursive(File f) {
        if (f.isDirectory()) {
            File[] cs = f.listFiles();
            if (cs != null) for (File c : cs) deleteRecursive(c);
        }
        f.delete();
    }
}
