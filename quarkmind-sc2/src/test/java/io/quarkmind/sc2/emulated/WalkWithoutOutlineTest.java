package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

/** A walk to a plain point (gas, rally) must ignore neighbour boxes left over from a mineral walk. */
class WalkWithoutOutlineTest {

    @Test
    void leftoverBoxesDoNotDivertTheWorker() {
        assertAimsAtTarget(new Point2d(62f, 50f), new Point2d(56f, 50f));
    }

    /** Same column as the worker: this used to divide by zero. */
    @Test
    void targetDirectlyAboveTheWorker() {
        assertAimsAtTarget(new Point2d(50f, 55f), new Point2d(52f, 52f));
    }

    private static void assertAimsAtTarget(Point2d target, Point2d leftoverPatch) {
        SimulatedWorker w = new SimulatedWorker("test", new Point2d(50f, 50f), 0);
        w.setOutline(WorkerSimulation.PATCH_HW_FP, WorkerSimulation.PATCH_HH_FP,
                     WorkerSimulation.ARRIVAL_OUTLINE_RADIUS_FP, 0);
        w.setNeighbourBoxes(new int[][]{{SC2Fixed.fromFloat(leftoverPatch.x()), SC2Fixed.fromFloat(leftoverPatch.y()),
                                         WorkerSimulation.PATCH_HW_FP + SimulatedWorker.BOX_INFLATE_FP,
                                         WorkerSimulation.PATCH_HH_FP + SimulatedWorker.BOX_INFLATE_FP}});
        w.clearOutline();   // docked

        w.targetPosition = target;
        w.syncTargetFpFromPosition();
        assertArrayEquals(new int[]{w.targetXFp, w.targetYFp}, w.computeAim(w.posXFp, w.posYFp));
    }
}
