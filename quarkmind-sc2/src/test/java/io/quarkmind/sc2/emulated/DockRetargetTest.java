package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.Resource;
import io.quarkmind.domain.SC2Data;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Patch retargeting behaviour read from SC2 unit orders — physics doc §15b
 * "VERIFIED — patch retargeting mechanism" (#840).
 */
class DockRetargetTest {

    static final Point2d TORCHES_BASE = new Point2d(124.5f, 159.5f);

    static final List<Resource> TORCHES_PATCHES = List.of(
            new Resource("p-0", new Point2d(125.0f, 165.5f), 1500, false),
            new Resource("p-1", new Point2d(131.0f, 159.5f), 1500, false),
            new Resource("p-2", new Point2d(131.0f, 161.5f), 1500, false),
            new Resource("p-3", new Point2d(126.0f, 166.5f), 750, false),
            new Resource("p-4", new Point2d(130.0f, 164.5f), 1500, false),
            new Resource("p-5", new Point2d(129.0f, 165.5f), 750, false),
            new Resource("p-6", new Point2d(132.0f, 160.5f), 750, false),
            new Resource("p-7", new Point2d(131.0f, 163.5f), 750, false));

    /** SC2: a retarget happens within 1–3 loops of arriving at an occupied dock, or not at all. */
    static final double SC2_MAX_RETARGET_DELAY_LOOPS = 3;

    /**
     * §15b Finding 2: in sustained-order-16w no retarget was observed later than 3 loops
     * after arrival — a worker that queues at a dock stays queued there. Each worker is
     * checked on its own: once it has been waiting at a dock for more than 3 loops, the
     * patch it targets must not change until it has mined.
     */
    @Test
    void queuedWorker_isNeverRetargetedLater() {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", TORCHES_BASE, TORCHES_PATCHES);

        Map<String, Double>       waitingSince = new HashMap<>();
        Map<String, MineralPatch> target       = new HashMap<>();
        List<String>              lateRetargets = new ArrayList<>();

        sim.setPerLoopCallback((gameLoop, tag, pos, speed, task, tgt) -> {
            SimulatedWorker w          = sim.worker(tag);
            Double          prevWait   = waitingSince.get(tag);
            MineralPatch    prevTarget = target.get(tag);
            if (prevWait != null && prevWait > 0 && prevTarget != null
                && w.assignedPatch != prevTarget
                && gameLoop - prevWait > SC2_MAX_RETARGET_DELAY_LOOPS) {
                lateRetargets.add(String.format("%s retargeted at loop %.0f after waiting %.0f loops at %s",
                                                tag, gameLoop, gameLoop - prevWait, prevTarget.position));
            }
            waitingSince.put(tag, (double) w.waitingSinceLoop);
            target.put(tag, w.assignedPatch);
        });

        sim.onInitialWorkers(IntStream.rangeClosed(1, 16).mapToObj(i -> "w-" + i).toList(),
                             TORCHES_BASE, "nexus");
        for (int t = 0; t < 400; t++) {
            sim.tick(t * (double) SC2Data.LOOPS_PER_TICK);
        }

        assertThat(lateRetargets)
                .as("SC2 never retargets a worker more than %.0f loops after it arrived at an occupied dock",
                    SC2_MAX_RETARGET_DELAY_LOOPS)
                .isEmpty();
    }
}
