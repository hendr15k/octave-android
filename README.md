# Octave für Android

Native Android-App mit einem in Java geschriebenen, Octave-kompatiblen Interpreter für unterwegs: Skripte schreiben, ausführen, Plots ansehen. Keine WebView, keine externen Bibliotheken, kein GNU-Octave-Code – die Skriptsprache ist eine eigene Teilmenge von Octave/MATLAB.

## Funktionen

- **Editor** mit Zeilennummern, Syntaxhervorhebung (Kommentare, Strings, Schlüsselwörter, Zahlen, Funktionsaufrufe) und Symbolleiste für häufige Zeichen
- **Konsole** mit Octave-typischer Ausgabe (`x = ...`, `ans = ...`), Fehlermeldungen mit Zeilenangabe und Abbruch-Button
- **Plot-Ansicht** (eigener Vektor-Canvas): `plot`, `semilogx`, `semilogy`, `loglog`, `hold`, `grid`, Titel/Achsenbeschriftungen, Legende, Linienstile, Farben, Marker
- **Dateiverwaltung**: Skripte im App-Ordner speichern, öffnen, löschen; sieben mitgelieferte Beispiele (Lineare Algebra, komplexe Zahlen, FFT, Wurfparabel, Funktionen/Rekursion, RC-Tiefpass, Statistik)
- Dunkles Design, Tastatur-Resize inkl. Edge-to-Edge-Insets (Android 15)

## Unterstützte Sprache

- Zahlen: Matrizen/Vektoren/Skalare (column-major), **komplexe Zahlen**, `NaN`/`Inf`, Bereiche `a:s:b`
- Operatoren: `+ - * / \ ^` (Matrix), `.* ./ .\ .^`, `'` / `.'`, Vergleiche, `& | ~ && ||`, Broadcasting (auch `2x1 .* 1x2`)
- Kontrollfluss: `if/elseif/else`, `for`, `while`, `do/until`, `switch/case/otherwise`, `break`, `continue`, `return`, `try/catch`
- Funktionen: `function [a,b] = f(x)` (auch rekursiv, `nargin`/`nargout`), anonyme Funktionen `@(x) ...`, Funktionshandles `@sin`
- Indexing: `A(i)`, `A(i,j)`, `A(:)`, `A(end)`, logische Masken, Wachstum bei Zuweisung, Löschen mit `A(2,:) = []`
- Ausgabe: `disp`, `printf`/`fprintf`/`sprintf` (C-Format inkl. `%g`), `format short/long`
- Mathematik: `sin cos tan asin acos atan atan2 sind cosd tand sinh cosh tanh … exp log log2 log10 sqrt abs angle real imag conj round floor ceil fix mod rem hypot sign`
- Lineare Algebra: `inv det trace rank norm`, `\` und `/` (Gauss-Jordan mit Pivot), `eig` (reell symmetrisch), `A^n`
- Matrizen: `zeros ones eye rand randn linspace logspace diag reshape repmat cat horzcat vertcat fliplr flipud rot90 triu tril`, `size length numel ndims rows columns`, `isempty isscalar isvector ismatrix isrow iscolumn ischar isnumeric isreal isequal`
- Reduktionen: `sum prod cumsum cumprod mean median std var min max any all sort find diff` (mit Dimension, `min/max/sort/find` mit Mehrfachausgabe)
- Signalverarbeitung: `fft`/`ifft` (auch spaltenweise bei Matrizen), `conv`, `dot`, `cross`
- Polynome: `polyval`, `roots` (Durand-Kerner, komplexe Wurzeln)
- Strings: `num2str int2str mat2str str2num str2double char double upper lower strtrim strrep strcmp strcmpi strncmp strcat strfind blanks`
- Konsole/Umgebung: `clear clc who whos exist error warning tic toc`, Konstanten `pi e Inf NaN eps true false i j`
- Plots: `plot semilogx semilogy loglog figure close hold grid xlabel ylabel title legend axis`

Nicht unterstützt: Cell-Arrays `{...}`, Structs, `global`/`persistent`, Datei-I/O (`fopen`, `load`, `save`), anonyme Funktionen mit mehreren Ausgaben, allgemeine nicht-symmetrische `eig`.

## Beispiele

Mitgeliefert im Menü ⋮ → Beispiele, u. a. FFT-Spektrum, Wurfparabel, RC-Tiefpass-Bode-Plot und ein Skript mit Rekursion und Mehrfachausgabe.

## Build

Voraussetzungen: JDK 17, Android SDK (`platforms;android-35`, `build-tools;35.0.0`), Gradle 8.11+.

```bash
# Signatur-Schlüssel im Projekt ablegen: release.keystore + Umgebungsvariablen
# (KEYSTORE_PATH, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD) oder eigenes tools/gradle-signed.sh
sh tools/gradle-signed.sh :app:assembleRelease
sh tools/gradle-signed.sh :app:testDebugUnitTest
```

Das Release-APK liegt danach unter `app/build/outputs/apk/release/app-release.apk`.

## Tests

- 81 JVM-Unit-Tests für Lexer, Parser, Interpreter, Matrizen, komplexe Zahlen, Funktionen, Reduktionen, FFT, Polynome, Strings, Plot-Aufzeichnung und Fehlerfälle: `EngineTest`
- UI-Verifikation auf dem Android-Emulator (API 35): Start, Ausführen, alle Beispiele, Konsole, Plots, Fehleranzeige, Stopp eines `while true`-Skripts, Dialoge

## Screenshots

| Editor | Konsole | Plot |
| --- | --- | --- |
| ![Editor](docs/screen_editor.png) | ![Konsole](docs/screen_console.png) | ![Plot](docs/screen_plot.png) |

## Hinweis

„Octave“ bezeichnet hier die kompatible Skriptsprache. Die App ist ein eigenständiges Projekt und steht in keiner Verbindung zum GNU-Octave-Projekt.
