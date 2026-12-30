package io.quarkmind.sc2.emulated;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * SC2's random generator (#857, docs/sc2-random-generator.md): {@code profiler/random/random-table.py --check} works the table out of
 * the two recorded games on our map again, and fails when it is not the one in {@code random-table.txt} or misses one of the 640
 * numbers drawn after a {@code GameSetSeed}. About two seconds; needs {@code python3}. Without it the test fails, it never skips.
 */
class RandomTableTest {

    @Test
    void theTableIsWorkedOutOfOurGamesAndGivesEveryNumber() throws Exception {
        var gate = ProfilerScript.run("random/random-table.py", "--check");
        assertEquals(0, gate.exitCode(), gate.output());
    }

    @Test
    void jassGeneratorTableMatchesRandomTableTxt() throws Exception {
        var lines = new String(getClass().getResourceAsStream("/profiler/random/random-table.txt").readAllBytes()).lines()
                                                                                                                  .filter(l -> !l.startsWith("#") && !l.isBlank()).toList();
        var gen   = new JassGenerator(0);
        var field = JassGenerator.class.getDeclaredField("W");
        field.setAccessible(true);
        int[] w = (int[]) field.get(null);
        assertEquals(64, w.length);
        for (var line : lines) {
            String[] parts    = line.trim().split("\\s+");
            int      index    = Integer.parseInt(parts[0]);
            int      expected = (int) Long.parseLong(parts[1].substring(2), 16);
            assertEquals(expected, w[index], "W[" + index + "]");
        }
    }

}
