package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A worker docked at P2 and rerouted to a neighbouring patch must take the short way round the corner.
 * It used to walk 10.5 tiles to P1, past P0 and P3 (#895). Limits are the longest walk SC2 recorded for each pair
 * (52, 30 and 40 walks between docks on both TorchesAIE bases).
 */
class PatchToPatchWalkTest {

    private static final float[][] PATCHES = {
            {125f, 165.5f}, {131f, 159.5f}, {131f, 161.5f}, {126f, 166.5f},
            {130f, 164.5f}, {129f, 165.5f}, {132f, 160.5f}, {131f, 163.5f}};

    @ParameterizedTest(name = "P2 -> P{0} within {1} tiles")
    @CsvSource({"1, 2.41", "7, 2.94", "6, 2.93"})
    void takesTheShortWay(int toPatch, double longestInSc2) {
        SimulatedWorker w = new SimulatedWorker("test", new Point2d(127.375f, 161.78516f), 0);
        walkTo(w, 2);
        double walked = walkTo(w, toPatch);
        assertTrue(walked <= longestInSc2, "walked " + walked + " tiles");
    }

    private static double walkTo(SimulatedWorker w, int patch) {
        w.targetPosition = new Point2d(PATCHES[patch][0], PATCHES[patch][1]);
        w.syncTargetFpFromPosition();
        w.setOutline(WorkerSimulation.PATCH_HW_FP, WorkerSimulation.PATCH_HH_FP,
                     WorkerSimulation.ARRIVAL_OUTLINE_RADIUS_FP, 0);
        List<int[]> boxes = new ArrayList<>();
        for (int i = 0; i < PATCHES.length; i++) {
            if (i != patch) {
                boxes.add(new int[]{SC2Fixed.fromFloat(PATCHES[i][0]), SC2Fixed.fromFloat(PATCHES[i][1]),
                                    WorkerSimulation.PATCH_HW_FP + SimulatedWorker.BOX_INFLATE_FP,
                                    WorkerSimulation.PATCH_HH_FP + SimulatedWorker.BOX_INFLATE_FP});
            }
        }
        w.setNeighbourBoxes(boxes.toArray(new int[0][]));

        double walked = 0;
        for (int loop = 0; loop < 400; loop++) {
            int     x       = w.posXFp, y = w.posYFp;
            boolean arrived = w.moveOneLoop();
            walked += Math.hypot(w.posXFp - x, w.posYFp - y) / 4096.0;
            if (arrived) {return walked;}
        }
        throw new AssertionError("never arrived at P" + patch);
    }
}
