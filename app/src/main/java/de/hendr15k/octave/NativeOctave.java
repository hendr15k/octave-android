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
    static final String RUNTIME_STAMP = "octave-11.3.0-termux6";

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
    private volatile Process process;
    private volatile boolean cancelled;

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
            int count = 1;
            if (!dataOk) {
            count = 0;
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
                    count++;
                }
            }
            if (count == 0) throw new IOException("octave-data.zip fehlt oder ist leer");

            // fonts.conf mit absoluten Pfaden
            if (new File(home, "etc/fonts/fonts.conf.template").isFile()) {
                writeFromTemplate(new File(home, "etc/fonts/fonts.conf.template"),
                        new File(home, "etc/fonts/fonts.conf"));
            }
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
                    try {
                        Files.deleteIfExists(link);
                        Files.createSymbolicLink(link, target.toPath());
                    } catch (IOException ignored) {
                    }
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
        if (aliasesDir.exists()) deleteRecursive(aliasesDir);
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
                File link = new File(aliasesDir, oldName);
                if (!target.exists()) continue;
                try {
                    Path lp = link.toPath();
                    Files.deleteIfExists(lp);
                    Files.createSymbolicLink(lp, target.toPath());
                } catch (IOException ignored) {
                    // Falls Symlinks nicht erlaubt sind: patchelf-Variante noetig
                }
            }
        }
    }

    /** gnuplot muss unter dem Namen "gnuplot" im PATH auffindbar sein. */
    private void createBinAliases() {
        binDir.mkdirs();
        Path link = new File(binDir, "gnuplot").toPath();
        try {
            Files.deleteIfExists(link);
            Files.createSymbolicLink(link, new File(libDir, "libgnuplotbin.so").toPath());
        } catch (IOException ignored) {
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
                "  graphics_toolkit (\"gnuplot\");\n" +
                "  set (0, \"defaultfigurevisible\", \"off\");\n" +
                "  unwind_protect\n" +
                "    source (script_file);\n" +
                "  unwind_protect_cleanup\n" +
                "    try\n" +
                "      __app_save_figures__ (outdir);\n" +
                "    catch\n" +
                "    end_try_catch\n" +
                "  end_unwind_protect\n" +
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

    /** Fuehrt ein Skript in einem eigenen octave-cli-Prozess aus. */
    void run(File script, Listener listener) {
        cancelled = false;
        try {
            prepare();
            plotsDir.mkdirs();
            File[] old = plotsDir.listFiles();
            if (old != null) for (File f : old) deleteRecursive(f);

            String scriptPath = script.getAbsolutePath().replace("'", "''");
            String outPath = plotsDir.getAbsolutePath().replace("'", "''");
            String eval = "__app_main__('" + scriptPath + "', '" + outPath + "')";

            ProcessBuilder pb = new ProcessBuilder(
                    new File(libDir, "liboctavecli.so").getAbsolutePath(),
                    "--no-gui", "--no-window-system", "--no-init-file", "--quiet",
                    "--path", supportDir.getAbsolutePath(),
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

            Process p = pb.start();
            process = p;
            Thread outReader = streamReader(p.getInputStream(), false, listener);
            Thread errReader = streamReader(p.getErrorStream(), true, listener);
            outReader.start();
            errReader.start();
            int code = p.waitFor();
            outReader.join(2000);
            errReader.join(2000);
            if (cancelled) code = -1;
            listener.onExit(code);
        } catch (Exception e) {
            String msg = e.getMessage() != null ? e.getMessage() : e.toString();
            listener.onOutput("error: " + msg, true);
            listener.onExit(1);
        } finally {
            process = null;
        }
    }

    private Thread streamReader(InputStream in, boolean error, Listener listener) {
        return new Thread(() -> {
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(in, StandardCharsets.UTF_8), 8192)) {
                String line;
                while ((line = br.readLine()) != null) {
                    // Harmlose Linker-/Gnuplot-Meldungen nicht in die Konsole spuelen
                    if (line.startsWith("WARNING: linker:") || line.startsWith("RUNPATH:")) continue;
                    if (line.contains("Cannot open initial state save file")) continue;
                    if (line.contains("cannot write temporary file")) continue;
                    if (line.contains("limits images to 8 bits per pixel")) continue;
                    if (line.startsWith("/system/xbin/") || line.startsWith("/product/bin/")) continue;
                    listener.onOutput(line + "\n", error);
                }
            } catch (IOException ignored) {
            }
        }, error ? "octave-err" : "octave-out");
    }

    void stop() {
        cancelled = true;
        Process p = process;
        if (p != null) {
            p.destroy();
            try {
                Thread.sleep(300);
            } catch (InterruptedException ignored) {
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
