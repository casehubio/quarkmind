package io.quarkmind.sc2.emulated;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The SC2 recordings without an enemy (#899). {@code profiler/check-recordings.py}: no recording has a live enemy, each has the
 * base, patches, workers and loops it should have, and launches against different races are equal on every loop, so the enemy
 * has no effect. {@code profiler/decision-facts.py}: what SC2 decides at a taken dock. {@code profiler/index-recordings.py --check}: docs/sc2-recordings-index.md is the one of today, and recordings
 * with a live enemy lie apart in {@code profiler/live-enemy/}, which nothing reads. {@code profiler/derived-files.py --check}: the text files made from recordings hold what the clean ones say. About 5 seconds; needs {@code python3}. Without it the test fails, it never skips.
 */
class RecordingScriptsTest {

    @ParameterizedTest
    @CsvSource({"check-recordings.py,", "index-recordings.py, --check", "derived-files.py, --check"})
    void theRecordingsAreInOrder(String script, String argument) throws Exception {
        var gate = argument == null ? ProfilerScript.run(script) : ProfilerScript.run(script, argument);
        assertEquals(0, gate.exitCode(), gate.output());
    }

    /**
     * Every test, file, setting, commit and passage that the documents about SC2's physics name exists, and every failed idea of
     * {@code decision-facts.py} has its row in docs/sc2-dead-ends.md (#928). Whether a sentence is true is not asked here.
     */
    @Test
    void theDocumentsPointAtThingsThatExist() throws Exception {
        var gate = ProfilerScript.run("check-docs.py");
        assertEquals(0, gate.exitCode(), gate.output());
    }

    /**
     * What SC2 itself does at a taken dock (rung 2), with the exact number of cases for and against each finding: an order changes only on
     * arrival at a taken dock; the next trip goes to the patch mined last; with 25 loops left SC2's unit list decides; a harvest that is
     * broken off keeps nothing; what each patch holds at the start. The script says for each what it proves, and names every case against
     * it with {@code --show}. The emulator is not asked here; {@link ArrivalDecisionTest} compares it.
     */
    @Test
    void sc2DecidesAsWritten() throws Exception {
        var gate = ProfilerScript.run("decision-facts.py");
        assertEquals(0, gate.exitCode(), gate.output());
    }
}
