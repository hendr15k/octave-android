package de.hendr15k.octave;

import org.junit.Test;

import java.io.InputStream;
import java.io.OutputStream;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class RunControlTest {

    private static final class FakeProcess extends Process {
        boolean alive = true;
        int destroyCalls;
        int forceCalls;

        @Override public OutputStream getOutputStream() { return OutputStream.nullOutputStream(); }
        @Override public InputStream getInputStream() { return InputStream.nullInputStream(); }
        @Override public InputStream getErrorStream() { return InputStream.nullInputStream(); }
        @Override public int waitFor() { return 0; }
        @Override public int exitValue() { return 0; }
        @Override public void destroy() { destroyCalls++; alive = false; }
        @Override public Process destroyForcibly() { forceCalls++; alive = false; return this; }
        @Override public boolean isAlive() { return alive; }
    }

    @Test
    public void cancelBeforeAttachIsReportedToStarter() {
        RunControl c = new RunControl();
        c.reset();
        // Stopp waehrend prepare(): noch kein Prozess registriert
        assertNull(c.cancel());
        assertTrue(c.isCancelled());

        FakeProcess p = new FakeProcess();
        assertTrue("attach muss den fruehen Abbruch melden", c.attach(p));
    }

    @Test
    public void resetClearsCancelBeforeNextRun() {
        RunControl c = new RunControl();
        c.reset();
        c.cancel();
        c.reset();

        FakeProcess p = new FakeProcess();
        assertFalse(c.isCancelled());
        assertFalse("neuer Lauf darf nicht als abgebrochen gelten", c.attach(p));
    }

    @Test
    public void cancelReturnsAttachedProcess() {
        RunControl c = new RunControl();
        c.reset();
        FakeProcess p = new FakeProcess();
        assertFalse(c.attach(p));

        Process running = c.cancel();
        assertSame(p, running);
        assertTrue(c.isCancelled());
    }

    @Test
    public void detachOnlyClearsMatchingProcess() {
        RunControl c = new RunControl();
        c.reset();
        FakeProcess first = new FakeProcess();
        FakeProcess second = new FakeProcess();
        c.attach(first);

        c.detach(second);
        assertSame("fremdes detach darf den Lauf nicht verlieren", first, c.cancel());

        c.reset();
        c.attach(second);
        c.detach(second);
        assertNull("abgemeldeter Prozess darf nicht mehr beendet werden", c.cancel());
    }
}
