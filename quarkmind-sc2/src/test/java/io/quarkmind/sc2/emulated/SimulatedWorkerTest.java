package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A worker that still has speed but already stands on its target (#891). */
class SimulatedWorkerTest {

    @Test
    void aWorkerOnItsTargetWithSpeedLeftStopsThere() {
        SimulatedWorker w = new SimulatedWorker("test", new Point2d(10f, 10f), 0);
        w.setTarget(new Point2d(10f, 10f));
        w.velXFp       = 2 * VelocityBlend.ACCEL;
        w.currentSpeed = 2 * SimulatedWorker.ACCEL_STEP_FP;

        w.moveLoops(1);   // used to divide by the distance, which is zero here

        assertEquals(new Point2d(10f, 10f), w.position, "stays on the target");
        assertEquals(0, w.currentSpeed, "stands still on arrival");
    }
}
