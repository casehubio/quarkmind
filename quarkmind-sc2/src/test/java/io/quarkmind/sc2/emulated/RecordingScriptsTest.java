package io.quarkmind.sc2.emulated;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The SC2 recordings without an enemy (#899). {@code profiler/check-recordings.py}: no recording has a live enemy, each has the
 * base, patches, workers and loops it should have, and launches against different races are equal on every loop, so the enemy
 * has no effect. {@code profiler/index-recordings.py --check}: docs/sc2-recordings-index.md is the one of today, and recordings
 * with a live enemy stand apart in it. About 5 seconds; needs {@code python3}. Without it the test fails, it never skips.
 */
class RecordingScriptsTest {

    @ParameterizedTest
    @CsvSource({"check-recordings.py,", "index-recordings.py, --check"})
    void theRecordingsAreInOrder(String script, String argument) throws Exception {
        var gate = argument == null ? ProfilerScript.run(script) : ProfilerScript.run(script, argument);
        assertEquals(0, gate.exitCode(), gate.output());
    }
}
