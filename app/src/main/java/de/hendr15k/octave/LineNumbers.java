package de.hendr15k.octave;

/** Logische Zeilengrenzen fuer den Editor-Gutter (ohne Android-Abhaengigkeiten). */
final class LineNumbers {
    private LineNumbers() {}

    /**
     * Liefert die Start-Offsets jeder logischen Zeile. Ein Text mit n Zeilenumbruechen
     * hat n+1 Zeilen; der leere Text hat eine Zeile. Ein Text, der auf '\n' endet,
     * hat am Ende eine leere logische Zeile (Start-Offset = Laenge).
     */
    static int[] lineStarts(CharSequence text) {
        int len = text == null ? 0 : text.length();
        int lines = 1;
        for (int i = 0; i < len; i++) {
            if (text.charAt(i) == '\n') lines++;
        }
        int[] starts = new int[lines];
        starts[0] = 0;
        int k = 1;
        for (int i = 0; i < len; i++) {
            if (text.charAt(i) == '\n') starts[k++] = i + 1;
        }
        return starts;
    }

    static int lineCount(CharSequence text) {
        return lineStarts(text).length;
    }
}
