package io.quarkmind.sc2.emulated;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * TDD proof: VelocityBlend.step() reproduces SC2's per-loop walk deltas
 * at two headings (42.3° and 85.4°) with zero mismatches.
 *
 * <p>P4 (42.3°): 36 steps. P0 (85.4°): 26 steps.
 * Both verified against SC2 profiler recordings.
 * Accel/brake ops determined from SC2 displacement magnitudes.
 */
class VelocityBlendTest {

    // P4: 42.3° heading, top base, patch 4
    // Start (518576, 661153), target = patch centre (532480, 673792)
    // 19 accel, 16 brake, 1 accel
    private static final int P4_START_X = 518576, P4_START_Y = 661153;
    private static final int P4_TARGET_X = 532480, P4_TARGET_Y = 673792;
    private static final int[] P4_OPS = {
            1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,  // 19 accel
            -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,  // 16 brake
            1  // 1 accel
    };
    private static final int[][] P4_EXPECTED = {
            {29,26},{58,53},{87,80},{116,106},{145,132},{174,158},{203,184},{232,211},
            {261,238},{290,264},{319,290},{348,316},{377,342},{406,368},{435,395},{464,422},
            {493,448},{522,474},{532,484},
            {502,456},{472,428},{441,401},{411,374},{381,347},{351,319},{321,291},
            {290,264},{260,236},{230,209},{200,182},{170,154},{139,127},{109,99},{79,71},
            {48,44},{77,70}
    };

    // P0: 85.4° heading, bottom base, patch 0
    // Start (510966, 186936), target = patch centre (512000, 174080)
    // 16 accel, 10 brake
    private static final int P0_START_X = 510966, P0_START_Y = 186936;
    private static final int P0_TARGET_X = 512000, P0_TARGET_Y = 174080;
    private static final int[] P0_OPS = {
            1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,  // 16 accel
            -1,-1,-1,-1,-1,-1,-1,-1,-1,-1       // 10 brake
    };
    private static final int[][] P0_EXPECTED = {
            {3,-39},{6,-78},{9,-117},{12,-156},{15,-195},{18,-235},{21,-275},{24,-314},
            {27,-353},{30,-392},{34,-431},{37,-470},{40,-509},{43,-549},{47,-589},{50,-628},
            {47,-588},{44,-548},{41,-508},{38,-468},{35,-428},{31,-387},{28,-346},{25,-305},
            {21,-265},{18,-225}
    };

    @Test
    void p4_allStepsMatch() {
        runFreeAndAssert(P4_START_X, P4_START_Y, P4_TARGET_X, P4_TARGET_Y, P4_OPS, P4_EXPECTED, "P4");
    }

    @Test
    void p0_allStepsMatch() {
        runFreeAndAssert(P0_START_X, P0_START_Y, P0_TARGET_X, P0_TARGET_Y, P0_OPS, P0_EXPECTED, "P0");
    }

    @Test
    void lengthRounded_axisAligned() {
        assertEquals(40, VelocityBlend.lengthRounded(40, 0));
        assertEquals(40, VelocityBlend.lengthRounded(0, -40));
    }

    @Test
    void lengthRounded_diagonal() {
        assertEquals(39, VelocityBlend.lengthRounded(29, 26));
    }

    @Test
    void unitComp_axisAligned() {
        long n = 9400L * 9400 + 42L * 42;
        assertEquals(4096, VelocityBlend.unitComp(9400, n));
    }

    @Test
    void step0_speed40_fromRest() {
        int[] v = VelocityBlend.step(0, 0, 13904, 12639, 1);
        assertEquals(29, v[0], "dx at step 0");
        assertEquals(26, v[1], "dy at step 0 (positive heading)");
    }

    private void runFreeAndAssert(int startX, int startY, int targetX, int targetY,
                                   int[] ops, int[][] expected, String label) {
        int posX = startX, posY = startY;
        int vx = 0, vy = 0;
        int mismatches = 0;

        for (int i = 0; i < expected.length; i++) {
            int toX = targetX - posX;
            int toY = targetY - posY;
            int[] result = VelocityBlend.step(vx, vy, toX, toY, ops[i]);
            vx = result[0];
            vy = result[1];

            if (vx != expected[i][0] || vy != expected[i][1]) {
                mismatches++;
                System.out.printf("  %s step %2d: model=(%d,%d) sc2=(%d,%d) Δ=(%+d,%+d)%n",
                        label, i, vx, vy, expected[i][0], expected[i][1],
                        vx - expected[i][0], vy - expected[i][1]);
            }

            posX += vx;
            posY += vy;
        }

        assertEquals(0, mismatches,
                label + ": every per-loop displacement must exactly match SC2's recorded values");
    }
}
