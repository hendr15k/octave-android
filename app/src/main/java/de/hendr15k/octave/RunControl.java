package de.hendr15k.octave;

/**
 * Thread-sicherer Abbruch-Zustand fuer einen Octave-Lauf.
 *
 * Der Abbruch kann eintreten, bevor der Prozess gestartet wurde (z.B. waehrend
 * dem Entpacken der Laufzeit). Der Zustand darf deshalb nicht am Prozess
 * haengen: cancel() markiert den Lauf, attach() meldet dem Starter, ob in der
 * Zwischenzeit abgebrochen wurde.
 */
final class RunControl {
    private final Object lock = new Object();
    private boolean cancelled;
    private Process process;

    /** Vor dem Start eines neuen Laufs aufzurufen (auf dem UI-Thread). */
    void reset() {
        synchronized (lock) {
            cancelled = false;
            process = null;
        }
    }

    /** Markiert den Lauf als abgebrochen und liefert den laufenden Prozess (oder null). */
    Process cancel() {
        synchronized (lock) {
            cancelled = true;
            return process;
        }
    }

    /**
     * Registriert einen frisch gestarteten Prozess.
     * Liefert true, wenn der Lauf bereits abgebrochen wurde; der Aufrufer muss
     * den Prozess dann sofort beenden.
     */
    boolean attach(Process p) {
        synchronized (lock) {
            process = p;
            return cancelled;
        }
    }

    /** Entfernt die Prozessreferenz, sofern sie noch auf p zeigt. */
    void detach(Process p) {
        synchronized (lock) {
            if (process == p) process = null;
        }
    }

    boolean isCancelled() {
        synchronized (lock) {
            return cancelled;
        }
    }
}
