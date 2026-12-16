package de.hendr15k.octave.engine;

/** Fehler im Octave-Programm (Parser oder Laufzeit), mit Zeilenangabe. */
public class OctaveError extends RuntimeException {
    public final int line;

    public OctaveError(String message, int line) {
        super(message);
        this.line = line;
    }

    public String userMessage() {
        if (line > 0) return "error: " + getMessage() + "  (Zeile " + line + ")";
        return "error: " + getMessage();
    }
}
