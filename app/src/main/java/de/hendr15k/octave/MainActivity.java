package de.hendr15k.octave;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.MenuItem;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import android.graphics.BitmapFactory;
import android.widget.ImageView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;

public class MainActivity extends Activity {
    private CodeEditor editor;
    private TextView fileSubtitle;
    private TextView btnRun;
    private TextView btnStop;
    private TextView btnMenu;
    private TextView tabEditor, tabConsole, tabPlot;
    private View pageEditor, pageConsole, pagePlot;
    private TextView consoleText;
    private ScrollView consoleScroll;
    private TextView statusText;
    private LinearLayout plotContainer;
    private TextView plotHint;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private NativeOctave octave;
    private Thread runThread;
    private String currentFileName = "skript.m";
    private int currentTab = 0; // 0 Editor, 1 Konsole, 2 Plot
    private boolean running = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Keine Bildschirm-Sperre waehrend langer Laeufe noetig; hier Standard
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        setContentView(R.layout.activity_main);
        // Android 15 erzwingt Edge-to-Edge: Header/Konsole vor Status- und Navigationsleiste schuetzen
        View root = findViewById(R.id.root);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top, bottom, left, right;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                Insets ime = insets.getInsets(WindowInsets.Type.ime());
                top = bars.top; left = bars.left; right = bars.right;
                bottom = Math.max(bars.bottom, ime.bottom);
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
                left = insets.getSystemWindowInsetLeft();
                right = insets.getSystemWindowInsetRight();
            }
            v.setPadding(left, top, right, bottom);
            return insets;
        });

        editor = findViewById(R.id.editor);
        fileSubtitle = findViewById(R.id.fileSubtitle);
        btnRun = findViewById(R.id.btnRun);
        btnStop = findViewById(R.id.btnStop);
        btnMenu = findViewById(R.id.btnMenu);
        tabEditor = findViewById(R.id.tabEditor);
        tabConsole = findViewById(R.id.tabConsole);
        tabPlot = findViewById(R.id.tabPlot);
        pageEditor = findViewById(R.id.pageEditor);
        pageConsole = findViewById(R.id.pageConsole);
        pagePlot = findViewById(R.id.pagePlot);
        consoleText = findViewById(R.id.consoleText);
        consoleScroll = findViewById(R.id.consoleScroll);
        statusText = findViewById(R.id.statusText);
        plotContainer = findViewById(R.id.plotContainer);
        plotHint = findViewById(R.id.plotHint);
        octave = new NativeOctave(this);

        editor.setHorizontallyScrolling(false);
        editor.setMinLines(1);
        editor.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        // Editierbarer Puffer: Fehlerzeilen werden per Span angehaengt statt
        // bei jeder Zeile den gesamten Konsolentext neu zu kopieren.
        clearConsole();

        File scriptsDir = ensureScriptsDir();
        seedExamples(scriptsDir);

        SharedPreferences prefs = getSharedPreferences("octave", Context.MODE_PRIVATE);
        String savedName = prefs.getString("current_file", "skript.m");
        String content = readScriptFile(savedName);
        if (content == null) {
            content = Examples.WELCOME;
            savedName = "skript.m";
        }
        currentFileName = savedName;
        editor.setText(content);
        editor.setSelection(editor.getText().length());
        updateSubtitle();

        buildSymbolBar();

        btnRun.setOnClickListener(v -> runScript());
        btnStop.setOnClickListener(v -> stopScript());
        btnMenu.setOnClickListener(this::showMainMenu);
        tabEditor.setOnClickListener(v -> showTab(0));
        tabConsole.setOnClickListener(v -> showTab(1));
        tabPlot.setOnClickListener(v -> showTab(2));
        findViewById(R.id.btnClearConsole).setOnClickListener(v -> clearConsole());

        showTab(0);
        updateRunState(false);
        statusText.setText(R.string.preparing);
        new Thread(() -> {
            try {
                octave.prepare();
                mainHandler.post(() -> {
                    if (!running) statusText.setText(R.string.ready);
                });
            } catch (Throwable t) {
                String msg = t.getMessage() != null ? t.getMessage() : t.toString();
                mainHandler.post(() -> {
                    statusText.setText("Fehler: " + msg);
                    // Statuszeile liegt im Konsole-Tab und ist auf dem Editor-Tab unsichtbar
                    Toast.makeText(this, "Octave-Fehler: " + msg, Toast.LENGTH_LONG).show();
                });
            }
        }, "octave-prepare").start();
    }

    private void updateSubtitle() {
        fileSubtitle.setText(currentFileName);
        fileSubtitle.setContentDescription("Datei: " + currentFileName);
    }

    private void updateRunState(boolean isRunning) {
        running = isRunning;
        btnStop.setEnabled(isRunning);
        btnStop.setAlpha(isRunning ? 1f : 0.35f);
        btnRun.setEnabled(!isRunning);
        btnRun.setAlpha(isRunning ? 0.55f : 1f);
        if (isRunning) statusText.setText(R.string.running);
        else if (!statusText.getText().toString().equals(getString(R.string.running))) {
            // Status bleibt, ausser er war "laeuft"
        } else {
            statusText.setText(R.string.ready);
        }
    }

    private void showTab(int tab) {
        currentTab = tab;
        pageEditor.setVisibility(tab == 0 ? View.VISIBLE : View.GONE);
        pageConsole.setVisibility(tab == 1 ? View.VISIBLE : View.GONE);
        pagePlot.setVisibility(tab == 2 ? View.VISIBLE : View.GONE);
        tabEditor.setSelected(tab == 0);
        tabConsole.setSelected(tab == 1);
        tabPlot.setSelected(tab == 2);
        tabEditor.setTextColor(getColor(tab == 0 ? R.color.accent : R.color.text_secondary));
        tabConsole.setTextColor(getColor(tab == 1 ? R.color.accent : R.color.text_secondary));
        tabPlot.setTextColor(getColor(tab == 2 ? R.color.accent : R.color.text_secondary));
        if (tab == 0) {
            editor.requestFocus();
        } else {
            hideKeyboard();
        }
    }

    private void hideKeyboard() {
        android.view.inputmethod.InputMethodManager imm =
                (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(getWindow().getDecorView().getWindowToken(), 0);
        }
        editor.clearFocus();
    }

    private void buildSymbolBar() {
        LinearLayout bar = findViewById(R.id.symbolBar);
        String[] symbols = {"=", "(", ")", "[", "]", ";", ":", "'", ",", "%", "^", ".*", "\\", "pi", "disp(", "plot(", ".*2", "end"};
        for (String sym : symbols) {
            TextView chip = new TextView(this);
            chip.setText(sym);
            chip.setTextAppearance(android.R.style.TextAppearance_Small);
            chip.setTextColor(getColor(R.color.accent));
            chip.setTextSize(15);
            chip.setTypeface(android.graphics.Typeface.MONOSPACE);
            chip.setBackground(getDrawable(R.drawable.bg_chip));
            int padH = Math.round(10 * getResources().getDisplayMetrics().density);
            int padV = Math.round(8 * getResources().getDisplayMetrics().density);
            chip.setPadding(padH, padV, padH, padV);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, Math.round(6 * getResources().getDisplayMetrics().density), 0);
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> insertAtCursor(sym));
            bar.addView(chip);
        }
    }

    private void insertAtCursor(String text) {
        int sel = Math.max(0, editor.getSelectionStart());
        int end = Math.max(sel, editor.getSelectionEnd());
        editor.getText().replace(sel, end, text);
        editor.setSelection(sel + text.length());
        editor.requestFocus();
    }

    private File scriptsDir() {
        return new File(getFilesDir(), "scripts");
    }

    private File ensureScriptsDir() {
        File dir = scriptsDir();
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    private void seedExamples(File dir) {
        SharedPreferences prefs = getSharedPreferences("octave", Context.MODE_PRIVATE);
        if (prefs.getBoolean("seeded_v1", false)) return;
        boolean ok = true;
        try {
            for (String[] ex : Examples.ITEMS) {
                File f = new File(dir, ex[0]);
                if (!f.exists()) writeFile(f, ex[1]);
            }
        } catch (IOException e) {
            // Nicht als erledigt markieren, damit beim naechsten Start erneut versucht wird
            ok = false;
        }
        if (ok) prefs.edit().putBoolean("seeded_v1", true).apply();
    }

    private void writeFile(File f, String content) throws IOException {
        try (FileOutputStream fos = new FileOutputStream(f)) {
            fos.write(content.getBytes(StandardCharsets.UTF_8));
        }
    }

    private String readScriptFile(String name) {
        File f = new File(scriptsDir(), name);
        try {
            if (f.exists()) return new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
        return null;
    }

    private void saveCurrent() {
        String content = editor.getText().toString();
        try {
            writeFile(new File(scriptsDir(), currentFileName), content);
        } catch (IOException e) {
            Toast.makeText(this, "Speichern fehlgeschlagen", Toast.LENGTH_SHORT).show();
        }
        getSharedPreferences("octave", Context.MODE_PRIVATE)
                .edit().putString("current_file", currentFileName).apply();
    }

    private void showMainMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(0, 1, 0, "Datei öffnen");
        menu.getMenu().add(0, 2, 0, "Speichern unter …");
        menu.getMenu().add(0, 3, 0, "Neues Skript");
        menu.getMenu().add(0, 4, 0, "Beispiele");
        menu.getMenu().add(0, 5, 0, "Konsole leeren");
        menu.getMenu().add(0, 6, 0, "Über Octave");
        menu.setOnMenuItemClickListener(this::onMenuItem);
        menu.show();
    }

    private boolean onMenuItem(MenuItem item) {
        switch (item.getItemId()) {
            case 1: showOpenDialog(); return true;
            case 2: showSaveAsDialog(); return true;
            case 3: newScript(); return true;
            case 4: showExamplesDialog(); return true;
            case 5: clearConsole(); return true;
            case 6: showAboutDialog(); return true;
            default: return false;
        }
    }

    private void newScript() {
        saveCurrent();
        // Freien Namen waehlen: ein bereits vorhandenes skript.m darf nicht
        // still ueberschrieben werden.
        currentFileName = ScriptFiles.uniqueName(scriptsDir(), "skript");
        editor.setText(Examples.WELCOME);
        editor.setSelection(0);
        updateSubtitle();
        saveCurrent();
        showTab(0);
    }

    private String[] listScripts() {
        File[] files = scriptsDir().listFiles((dir, name) -> name.endsWith(".m"));
        if (files == null || files.length == 0) return new String[0];
        Arrays.sort(files, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        String[] names = new String[files.length];
        for (int i = 0; i < files.length; i++) names[i] = files[i].getName();
        return names;
    }

    private void showOpenDialog() {
        saveCurrent();
        String[] names = listScripts();
        if (names.length == 0) {
            Toast.makeText(this, "Keine Skripte vorhanden", Toast.LENGTH_SHORT).show();
            return;
        }
        AlertDialog.Builder b = new AlertDialog.Builder(this);
        b.setTitle("Skript öffnen");
        b.setItems(names, (dialog, which) -> openScript(names[which]));
        b.setNegativeButton("Abbrechen", null);
        AlertDialog d = b.create();
        d.show();
        // Lang antippen → Loeschen anbieten
        android.widget.ListView lv = d.getListView();
        lv.setOnItemLongClickListener((parent, view, position, id) -> {
            String name = names[position];
            if (name.equals(currentFileName)) {
                // Sonst wuerde saveCurrent() die Datei beim naechsten
                // Wechsel/onPause still wieder anlegen.
                Toast.makeText(this, "Geöffnetes Skript kann nicht gelöscht werden",
                        Toast.LENGTH_SHORT).show();
                return true;
            }
            new AlertDialog.Builder(this)
                    .setTitle("Datei löschen?")
                    .setMessage(name + " wird gelöscht.")
                    .setPositiveButton("Löschen", (dd, w) -> {
                        File f = new File(scriptsDir(), name);
                        boolean deleted = f.exists() && f.delete();
                        Toast.makeText(this, deleted ? "Gelöscht: " + name
                                : "Löschen fehlgeschlagen: " + name, Toast.LENGTH_SHORT).show();
                        d.dismiss();
                    })
                    .setNegativeButton("Abbrechen", null)
                    .show();
            return true;
        });
    }

    private void openScript(String name) {
        String content = readScriptFile(name);
        if (content == null) {
            Toast.makeText(this, "Datei nicht gefunden", Toast.LENGTH_SHORT).show();
            return;
        }
        currentFileName = name;
        editor.setText(content);
        editor.setSelection(0);
        updateSubtitle();
        saveCurrent();
        showTab(0);
    }

    private void showSaveAsDialog() {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setText(currentFileName);
        input.setSelection(input.getText().length());
        new AlertDialog.Builder(this)
                .setTitle("Speichern unter")
                .setView(input)
                .setPositiveButton("Speichern", (d, w) -> {
                    String name = ScriptFiles.normalizeName(input.getText().toString());
                    File target = new File(scriptsDir(), name);
                    if (!name.equals(currentFileName) && target.exists()) {
                        new AlertDialog.Builder(this)
                                .setTitle("Datei überschreiben?")
                                .setMessage(name + " existiert bereits.")
                                .setPositiveButton("Überschreiben", (dd, ww) -> saveAs(name))
                                .setNegativeButton("Abbrechen", null)
                                .show();
                    } else {
                        saveAs(name);
                    }
                })
                .setNegativeButton("Abbrechen", null)
                .show();
    }

    private void saveAs(String name) {
        currentFileName = name;
        updateSubtitle();
        saveCurrent();
        Toast.makeText(this, "Gespeichert: " + name, Toast.LENGTH_SHORT).show();
    }

    private void openExample(int which) {
        String name = Examples.ITEMS[which][0];
        File f = new File(scriptsDir(), name);
        if (!f.exists()) {
            // Geloeschte Beispiele lassen sich aus den mitgelieferten Quellen wiederherstellen
            try {
                writeFile(f, Examples.ITEMS[which][1]);
            } catch (IOException e) {
                Toast.makeText(this, "Beispiel konnte nicht angelegt werden", Toast.LENGTH_SHORT).show();
                return;
            }
        }
        openScript(name);
    }

    private void showExamplesDialog() {
        saveCurrent();
        String[] titles = new String[Examples.ITEMS.length];
        for (int i = 0; i < Examples.ITEMS.length; i++) titles[i] = Examples.ITEMS[i][0];
        new AlertDialog.Builder(this)
                .setTitle("Beispiele")
                .setItems(titles, (dialog, which) -> openExample(which))
                .setNegativeButton("Abbrechen", null)
                .show();
    }

    private void showAboutDialog() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.about_title)
                .setMessage(R.string.about_text)
                .setPositiveButton("OK", null)
                .show();
    }

    private void runScript() {
        if (running) return;
        saveCurrent();
        final File script = new File(scriptsDir(), currentFileName);
        clearConsole();
        plotContainer.removeAllViews();
        plotHint.setVisibility(View.VISIBLE);
        final StringBuilder buffer = new StringBuilder();
        updateRunState(true);
        showTab(1);
        // Synchron vor dem Thread: ein sofortiger Stopp darf nicht vom
        // run()-Start ueberschrieben werden.
        octave.resetCancel();

        runThread = new Thread(() -> {
            NativeOctave.Listener listener = new NativeOctave.Listener() {
                @Override public void onOutput(String s, boolean error) {
                    synchronized (buffer) {
                        buffer.append(s);
                    }
                    mainHandler.post(() -> appendConsole(s, error));
                }
                @Override public void onExit(final int code) {
                    final boolean hasError = code != 0 && code != -1;
                    final boolean aborted = code == -1;
                    mainHandler.post(() -> {
                        updateRunState(false);
                        if (aborted) {
                            statusText.setText("abgebrochen");
                        } else if (hasError) {
                            statusText.setText("Fehler");
                        } else {
                            statusText.setText(R.string.ready);
                        }
                        showPlots();
                        boolean hasPlot = plotContainer.getChildCount() > 0;
                        boolean quiet;
                        synchronized (buffer) { quiet = buffer.length() == 0; }
                        if (hasPlot && quiet) showTab(2);
                    });
                }
            };
            octave.run(script, listener);
        }, "octave-run");
        runThread.start();
    }

    private void clearConsole() {
        consoleText.setText("", TextView.BufferType.EDITABLE);
    }

    private void appendConsole(String s, boolean error) {
        Editable ed = consoleText.getEditableText();
        if (ed == null) {
            // Fallback, falls der Puffer nicht editierbar ist
            consoleText.append(s);
            scrollConsoleToBottom();
            return;
        }
        int start = ed.length();
        ed.append(s);
        if (error) {
            ed.setSpan(new ForegroundColorSpan(getColor(R.color.error)),
                    start, ed.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        scrollConsoleToBottom();
    }

    private void showPlots() {
        plotContainer.removeAllViews();
        java.util.List<File> files = octave.plotFiles();
        if (files.isEmpty()) {
            plotHint.setVisibility(View.VISIBLE);
            return;
        }
        plotHint.setVisibility(View.GONE);
        int pad = Math.round(8 * getResources().getDisplayMetrics().density);
        for (File f : files) {
            ImageView iv = new ImageView(this);
            iv.setAdjustViewBounds(true);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iv.setImageBitmap(BitmapFactory.decodeFile(f.getAbsolutePath()));
            iv.setPadding(pad, pad, pad, pad);
            plotContainer.addView(iv);
        }
    }

    private void stopScript() {
        statusText.setText("abgebrochen");
        new Thread(() -> octave.stop(), "octave-stop").start();
    }

    private void scrollConsoleToBottom() {
        consoleScroll.post(() -> consoleScroll.fullScroll(View.FOCUS_DOWN));
    }

    @Override
    protected void onPause() {
        super.onPause();
        try { saveCurrent(); } catch (Exception ignored) { }
    }

    @Override
    protected void onDestroy() {
        if (octave != null) octave.stop();
        super.onDestroy();
    }
}
