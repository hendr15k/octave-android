package de.hendr15k.octave;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class OutputFilterTest {
    @Test
    public void suppressesKnownLinkerNoise() {
        assertTrue(OutputFilter.suppressLine("WARNING: linker: libfoo.so: unused DT entry"));
        assertTrue(OutputFilter.suppressLine("RUNPATH: /data/app/x/lib"));
        assertTrue(OutputFilter.suppressLine("Cannot open initial state save file"));
        assertTrue(OutputFilter.suppressLine("/system/xbin/sh: gnuplot: not found"));
        assertTrue(OutputFilter.suppressLine("         line 0: cannot write temporary file"));
    }

    @Test
    public void keepsRealScriptOutputThatOnlyLooksLikeAPath() {
        assertFalse(OutputFilter.suppressLine("/system/xbin/ls"));
        assertFalse(OutputFilter.suppressLine("/product/bin/my_data.csv"));
        assertFalse(OutputFilter.suppressLine("Ergebnis: 42"));
        assertFalse("echte Temp-Schreibfehler muessen sichtbar bleiben",
                OutputFilter.suppressLine("error: cannot write temporary file: No space left on device"));
    }
}
