package de.hendr15k.octave;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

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
}
