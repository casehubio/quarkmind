package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Walks to a plain point (gas, rally): no docking outline and no mineral neighbours. */
class WalkWithoutOutlineTest {

    /** Braking stops at the minimum speed, so arrival must not wait for speed 0. */
    @Test
    void arrivesFromEveryDistance() {
        for (int tenths = 1; tenths <= 120; tenths++) {
            SimulatedWorker w = walk(50f + tenths / 10f, 50f);
            int loops = 0;
            while (!w.moveOneLoop() && loops < 400) {loops++;}
            assertTrue(loops < 400, "never arrived from " + tenths / 10f + " tiles");
        }
    }

    /** Boxes from an earlier mineral walk must not affect the next target. */
    @Test
    void clearingTheOutlineClearsNeighbourBoxes() {
        SimulatedWorker w = walk(55f, 50f);
        w.setOutline(WorkerSimulation.PATCH_HW_FP, WorkerSimulation.PATCH_HH_FP,
                     WorkerSimulation.ARRIVAL_OUTLINE_RADIUS_FP, 0);
        w.setNeighbourBoxes(new int[][]{{SC2Fixed.fromFloat(52.5f), SC2Fixed.fromFloat(50f), 4096, 4096}});
        w.clearOutline();
        assertArrayEquals(new int[]{w.targetXFp, w.targetYFp}, w.computeAim(w.posXFp, w.posYFp));
        assertArrayEquals(new int[]{w.targetXFp, w.targetYFp}, w.computeAim(w.targetXFp, w.targetYFp));
    }

    private static SimulatedWorker walk(float targetX, float targetY) {
        SimulatedWorker w = new SimulatedWorker("test", new Point2d(50f, 50f), 0);
        w.targetPosition = new Point2d(targetX, targetY);
        w.syncTargetFpFromPosition();
        w.resetVelocity();
        return w;
    }
}
