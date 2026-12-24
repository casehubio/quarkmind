package io.quarkmind.sc2.emulated;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * When a straight line passes a corner too close to be walked (#898).
 *
 * <p>The rows are SC2's own: a worker on its way to or from P6 steers for the point above P1's corner until the line to the
 * centre of its target is free, then turns to that centre. Recorded are the positions nearest to the limit on which it still
 * kept the point, and on which it let go. The exact distance does not separate them: the way out lets go at 1023.84 fp, the way
 * home still keeps the point at 1024.39. A line shifted sideways by the clearance, the shift in whole fp, does.
 */
class LineClearanceTest {

    private static final int P1_X = 131 * 4096, P1_Y = 159 * 4096 + 2048, MIRROR = 208 * 4096;

    @ParameterizedTest(name = "{5}: from ({0},{1}) kept {4}")
    @CsvSource({
            // way out, target P6
            "524297, 196592, 540672, 194560, true,  like-for-like-16w-run3 worker 4361551873 loop 384",
            "524288, 655375, 540672, 657408, true,  like-for-like-24w-run6 worker 4361027585 loop 354",
            "524270, 196595, 540672, 194560, true,  like-for-like-16w-run3 worker 4356046850 loop 337",
            "524285, 655375, 540672, 657408, false, like-for-like-16w-run2 worker 4358668290 loop 1427",
            "524736, 196537, 540672, 194560, false, like-for-like-16w worker 4357095425 loop 1963",
            "524760, 655434, 540672, 657408, false, order-trace-16w-dockface worker 4358406146 loop 1427",
            "524267, 655373, 540672, 657408, false, gate1-16w-p0 worker 4361289729 loop 386",
            // way home, target nexus
            "534688, 656696, 509952, 653312, true,  gate1-9w-p0 worker 4354998274 loop 805",
            "534687, 656696, 509952, 653312, false, gate1-16w-p0 worker 4361289729 loop 973",
            "534686, 656696, 509952, 653312, false, like-for-like-24w-run2 worker 4355784705 loop 3663"})
    void tooCloseExactlyWhereSc2KeepsTheCornerPoint(int x, int y, int toX, int toY, boolean kept, String recording) {
        int[] p1 = {P1_X, y < MIRROR / 2 ? MIRROR - P1_Y : P1_Y, WorkerSimulation.PATCH_HW_FP, WorkerSimulation.PATCH_HH_FP};
        assertEquals(kept, SimulatedWorker.passesTooClose(x, y, toX, toY, p1, 0), recording);
    }
}
