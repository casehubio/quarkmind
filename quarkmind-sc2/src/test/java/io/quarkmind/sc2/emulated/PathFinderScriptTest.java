package io.quarkmind.sc2.emulated;

import org.junit.jupiter.api.Test;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs the gate of the path finder script, {@code profiler/compare-walks.py --check} (#916): every exact walk stays exact, every
 * finding about SC2's path finder holds, and the progress table in the ladder is the one of today. About 15 seconds; needs
 * {@code python3} and {@code git}. Without them it fails, it never skips. Goes when the path finder is in the game code and
 * tests in Java hold the same walks and findings.
 */
class PathFinderScriptTest {

    private static final Path PROFILER = Path.of("src/test/resources/profiler");

    @Test
    void everyFindingHoldsAndNoWalkIsLost() throws Exception {
        File output = File.createTempFile("path-finder-gate", ".txt");
        try {
            Process gate = new ProcessBuilder("python3", "-B", PROFILER.resolve("compare-walks.py").toString(), "--check")
                    .redirectErrorStream(true).redirectOutput(output).start();
            boolean finished = gate.waitFor(10, TimeUnit.MINUTES);
            if (!finished) {
                gate.descendants().forEach(ProcessHandle::destroyForcibly);
                gate.destroyForcibly();
            }
            String said = Files.readString(output.toPath());
            assertTrue(finished, "not finished after 10 minutes:\n" + said);
            assertEquals(0, gate.exitValue(), said);
        } finally {
            Files.delete(output.toPath());
        }
    }
}
