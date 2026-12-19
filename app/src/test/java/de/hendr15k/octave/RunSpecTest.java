package de.hendr15k.octave;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.Test;

public class RunSpecTest {

    @Test
    public void pathIncludesScriptDirForLocalHelpers() throws Exception {
        Path dir = Files.createTempDirectory("octrun");
        File script = dir.resolve("gp.m").toFile();
        Files.write(script.toPath(), "x=1\n".getBytes(StandardCharsets.UTF_8));
        File support = new File("/support");
        String result = RunSpec.pathArgument(support, script, ':');
        assertEquals("/support:" + dir.toAbsolutePath(), result);
    }

    @Test
    public void pathFallsBackToSupportWhenNoScriptDir() {
        File support = new File("/support");
        assertEquals("/support", RunSpec.pathArgument(support, new File("/nonexistent/gp.m"), ':'));
        assertEquals("/support", RunSpec.pathArgument(support, null, ':'));
    }

    @Test
    public void pathIsSingleStringWithoutSeparatorLeak() {
        File support = new File("/support");
        String result = RunSpec.pathArgument(support, new File("gp.m"), ':');
        assertFalse(result.contains("null"));
    }

    @Test
    public void copyTargetIsNotTheOriginalScript() throws Exception {
        Path scripts = Files.createTempDirectory("scripts");
        Path run = Files.createTempDirectory("run");
        File script = scripts.resolve("funktionen.m").toFile();
        Files.write(script.toPath(), "disp(1);\n".getBytes(StandardCharsets.UTF_8));
        File target = RunSpec.copyTarget(run.toFile(), script);
        assertEquals(run.toFile().getAbsolutePath() + File.separator + "funktionen.m",
                target.getAbsolutePath());
        assertFalse(target.getAbsolutePath().equals(script.getAbsolutePath()));
    }

    @Test
    public void copyToRunDirCopiesContentAndKeepsName() throws Exception {
        Path scripts = Files.createTempDirectory("scripts");
        Path runBase = Files.createTempDirectory("runbase");
        File runDir = runBase.resolve("deep/run").toFile();
        File script = scripts.resolve("gp.m").toFile();
        String content = "disp(42);\n";
        Files.write(script.toPath(), content.getBytes(StandardCharsets.UTF_8));
        File target = RunSpec.copyToRunDir(runDir, script);
        assertTrue(target.isFile());
        assertEquals("gp.m", target.getName());
        assertEquals(content, new String(Files.readAllBytes(target.toPath()), StandardCharsets.UTF_8));
        // Original bleibt unveraendert lesbar
        assertEquals(content, new String(Files.readAllBytes(script.toPath()), StandardCharsets.UTF_8));
    }
}
