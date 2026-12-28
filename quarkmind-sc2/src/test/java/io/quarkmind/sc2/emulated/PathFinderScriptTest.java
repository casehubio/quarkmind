package io.quarkmind.sc2.emulated;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Runs the gate of the path finder script, {@code profiler/compare-walks.py --check} (#916): every exact walk stays exact, every
 * finding about SC2's path finder holds, and the progress table in the ladder is the one of today. About 15 seconds; needs
 * {@code python3} and {@code git}. Without them it fails, it never skips. Goes when the path finder is in the game code and
 * tests in Java hold the same walks and findings.
 */
class PathFinderScriptTest {

    @Test
    void everyFindingHoldsAndNoWalkIsLost() throws Exception {
        var gate = ProfilerScript.run("compare-walks.py", "--check");
        assertEquals(0, gate.exitCode(), gate.output());
    }
}
