# Octave für Android

Native Android-App mit **echtem GNU Octave 11.3.0** als Rechenkern: Skripte schreiben, ausführen, Plots ansehen. Kein eigener Interpreter, keine WebView – die App führt `octave-cli` (GNU Octave CLI) direkt auf dem Gerät aus.

## Funktionen

- **Echter GNU Octave-Kern**: vollständige Octave-Sprache (Cells, Structs, `global`/`persistent`, Datei-I/O, `eig`, Toolbox-Funktionen, `pkg`, …) statt einer Teilmenge
- **Editor** mit Zeilennummern, Syntaxhervorhebung und Symbolleiste für häufige Zeichen
- **Konsole** mit gestreamter Octave-Ausgabe (`stdout`/`stderr` farbig), Fehlermeldungen mit Datei und Zeile, Abbruch-Button
- **Plot-Ansicht**: Alle offenen Figuren werden am Skriptende über das Gnuplot-Toolkit als PNG (`pngcairo`, ohne X11/Ghostscript) gerendert und in der App angezeigt
- **Dateiverwaltung**: Skripte im App-Ordner speichern, öffnen, löschen; sieben mitgelieferte Beispiele
- Dunkles Design, Tastatur-Resize inkl. Edge-to-Edge-Insets (Android 15)

## Architektur

Die App bündelt eine aus den Termux-Paketen zusammengestellte GNU-Octave-Laufzeit (Termux baut Octave 11.3.0 gegen Bionic, also direkt für Android):

- `octave-cli`, `gnuplot`, alle benötigten Shared Libraries und die `.oct`-Plugins liegen im `nativeLibraryDir` des APKs
- Octave-Daten (`share/octave` m-Files, Fonts, Terminfo, Gnuplot-Daten) werden beim ersten Start aus `assets/octave-data.zip` ins App-Datenverzeichnis entpackt
- Ausführen erfolgt in einem eigenen `octave-cli`-Prozess mit `OCTAVE_HOME`, `LD_LIBRARY_PATH`, `HOME` in App-Verzeichnissen; „Stopp“ beendet den Prozess
- Android entpackt aus `lib/<abi>/` nur Dateien, die exakt `lib*.so` heißen. Versionierte Bibliotheken (`libz.so.1` …) werden deshalb unter bereinigtem Namen (`libz_so_1.so`) gebündelt und beim Start als Symlinks mit ihrem echten SONAME in einem zusätzlichen `LD_LIBRARY_PATH`-Verzeichnis bereitgestellt; die `.oct`-Plugins bekommen analog `.oct`-Symlinks, weil Octave den Ladetyp an der Endung erkennt
- Gnuplot wird über einen `gnuplot`-Symlink im `PATH` gefunden; Octave rendert Plots mit `print -dpngcairo` (kein Ghostscript nötig)

Der Build-Schritt `tools/prepare-octave-runtime.py` lädt die Termux-Pakete (Octave- und Gnuplot-Abhängigkeitsclosure), extrahiert und prüft die ELF-Abhängigkeiten und erzeugt `app/src/main/jniLibs/<abi>/` sowie `app/src/main/assets/octave-data.zip`. Diese Verzeichnisse sind generiert und nicht eingecheckt.

## Build

Voraussetzungen: JDK 17, Android SDK (`platforms;android-35`, `build-tools;35.0.0`), Gradle 8.11+, Python 3, `dpkg-deb`, `curl`.

```bash
# 1. GNU-Octave-Laufzeit für arm64-v8a und x86_64 erzeugen (lädt Termux-Pakete, ~200 MB Download)
python3 tools/prepare-octave-runtime.py

# 2. Signatur-Schlüssel bereitstellen (credentials.env mit KEYSTORE_PATH, KEYSTORE_PASSWORD,
#    KEY_ALIAS, KEY_PASSWORD) und bauen
sh tools/gradle-signed.sh :app:assembleRelease
```

Das Release-APK liegt danach unter `app/build/outputs/apk/release/app-release.apk` (ca. 80 MB, arm64-v8a + x86_64).

## Tests

- UI-Smoke-Test auf dem Android-Emulator (API 35, x86_64): alle sieben Beispiele laufen mit Status „bereit“, Ausgaben und Plots (FFT-Spektrum, Wurfparabel, RC-Tiefpass, sortierte Messwerte) visuell geprüft
- Abbruch eines Endlos-Skripts über „Stopp“ liefert Status „abgebrochen“, gestreamte Ausgabe erscheint während des Laufs
- Erststart: Entpacken der Laufzeit, Symlink-Aliase und PKG_ADD-Autoload funktionieren auch nach Neuinstallation mit geändertem `nativeLibraryDir`
- Fehlerfall: Syntaxfehler zeigen Datei und Zeile in der Konsole

## Screenshots

| Editor | Konsole | Plot |
| --- | --- | --- |
| ![Editor](docs/screen_editor.png) | ![Konsole](docs/screen_console.png) | ![Plot](docs/screen_plot.png) |

## Lizenz

Die App enthält GNU Octave 11.3.0 (GPLv3, https://octave.org) sowie weitere Freie-Software-Bibliotheken aus Termux. Der vollständige GPL-Lizenztext liegt der App als `COPYING.txt` bei (auch als `LICENSE` im Repository); das Build-Verfahren ist in `tools/prepare-octave-runtime.py` offengelegt. Der Quellcode der App steht unter der GNU GPL v3.
