package de.hendr15k.octave;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

public class ScriptFilesTest {
    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    @Test
    public void uniqueNameDoesNotOverwriteExistingScript() throws Exception {
        File dir = tmp.getRoot();
        assertEquals("skript.m", ScriptFiles.uniqueName(dir, "skript"));

        assertFile(dir, "skript.m");
        assertEquals("skript2.m", ScriptFiles.uniqueName(dir, "skript"));

        assertFile(dir, "skript2.m");
        assertEquals("skript3.m", ScriptFiles.uniqueName(dir, "skript"));
    }

    private static void assertFile(File dir, String name) throws Exception {
        File f = new File(dir, name);
        if (!f.createNewFile()) throw new AssertionError("Datei sollte neu sein: " + name);
    }

    @Test
    public void normalizeNameKeepsAndAddsExtension() {
        assertEquals("foo.m", ScriptFiles.normalizeName("foo"));
        assertEquals("foo.m", ScriptFiles.normalizeName("foo.m"));
        assertEquals("mein_Skript.m", ScriptFiles.normalizeName("  mein Skript.M "));
        assertEquals("skript.m", ScriptFiles.normalizeName(""));
        assertEquals("skript.m", ScriptFiles.normalizeName("   "));
        assertEquals("skript.m", ScriptFiles.normalizeName(".m"));
    }

    @Test
    public void normalizeNameStripsPathsAndLeadingDots() {
        String n = ScriptFiles.normalizeName("../evil/x");
        assertFalse(n.contains("/"));
        assertFalse(n.contains(".."));
        assertEquals("_evil_x.m", n);

        assertEquals("hidden.m", ScriptFiles.normalizeName("..hidden"));
    }
}
