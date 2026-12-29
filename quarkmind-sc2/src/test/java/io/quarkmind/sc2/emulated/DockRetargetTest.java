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
 * When a worker changes its patch, in the emulator alone (#840). SC2's side is counted by {@code profiler/decision-facts.py}
 * ("target", "next loop", "sent on again", "next trip"); the rules: physics doc §0 "Auto-mining contention".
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
     * SC2 sends nobody on who has stayed for two loops ("target" in decision-facts.py): a worker that queues at a dock stays queued there. Each worker is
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

    /** One retarget: the worker's order moved from one patch to another while walking to mine. */
    record Hop(double loop, MineralPatch from, MineralPatch to, Point2d at) {}

    /** One gather trip of one worker, by order target. */
    static final class Trip {
        final String       worker;
        final MineralPatch startTarget;
        final List<Hop>    hops = new ArrayList<>();
        MineralPatch       mined;
        MineralPatch       nextTripTarget;

        Trip(String worker, MineralPatch startTarget) {
            this.worker      = worker;
            this.startTarget = startTarget;
        }
    }

    /** Runs {@code workerCount} workers on the TorchesAIE top base and returns every gather trip in order. */
    private List<Trip> recordTrips(int workerCount, int ticks) {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", TORCHES_BASE, TORCHES_PATCHES);

        List<Trip>                trips      = new ArrayList<>();
        Map<String, Trip>         current    = new HashMap<>();
        Map<String, Trip>         previous   = new HashMap<>();
        Map<String, WorkerTask>   prevTask   = new HashMap<>();
        Map<String, MineralPatch> prevTarget = new HashMap<>();
        Map<String, Point2d>      prevPos    = new HashMap<>();
        Map<String, Boolean>      prevMining = new HashMap<>();

        sim.setPerLoopCallback((gameLoop, tag, pos, speed, task, tgt) -> {
            SimulatedWorker w      = sim.worker(tag);
            MineralPatch    target = w.assignedPatch;
            boolean         mining = target != null && target.miners.contains(w);
            boolean         gather = task == WorkerTask.MINING_MINERALS;
            boolean         wasGather = prevTask.get(tag) == WorkerTask.MINING_MINERALS;
            boolean         wasMining = Boolean.TRUE.equals(prevMining.get(tag));

            if (gather && !wasGather) {
                Trip last = current.get(tag);
                if (last != null) {
                    last.nextTripTarget = target;
                    previous.put(tag, last);
                }
                Trip trip = new Trip(tag, target);
                current.put(tag, trip);
                trips.add(trip);
            } else if (gather && !wasMining && !mining && prevTarget.get(tag) != null && target != prevTarget.get(tag)) {
                current.get(tag).hops.add(new Hop(gameLoop, prevTarget.get(tag), target, prevPos.get(tag)));
            }
            if (mining && !wasMining && current.get(tag) != null) {
                current.get(tag).mined = target;
            }
            prevTask.put(tag, task);
            prevTarget.put(tag, target);
            prevPos.put(tag, pos);
            prevMining.put(tag, mining);
        });

        sim.onInitialWorkers(IntStream.rangeClosed(1, workerCount).mapToObj(i -> "w-" + i).toList(),
                             TORCHES_BASE, "nexus");
        for (int t = 0; t < ticks; t++) {
            sim.tick(t * (double) SC2Data.LOOPS_PER_TICK);
        }
        return trips;
    }

    /** Distance from a point to the patch's Minkowski rectangle (footprint 2x1 expanded by probe radius 0.375). */
    private static double gapToDock(Point2d p, MineralPatch patch) {
        double dx = Math.max(0, Math.abs(p.x() - patch.position.x()) - 1.375);
        double dy = Math.max(0, Math.abs(p.y() - patch.position.y()) - 0.875);
        return Math.sqrt(dx * dx + dy * dy);
    }

    /**
     * There is no home patch: every SC2 trip begins with the gather order targeting the patch the worker picked up from on the previous trip. One worker's story:
     * it sets out for patch A, is retargeted at A's dock, mines patch B — its next trip targets B.
     */
    @Test
    void retargetedWorker_nextTripTargetsThePatchItLastMined() {
        Trip story = recordTrips(24, 400).stream()
                .filter(t -> !t.hops.isEmpty() && t.mined != null && t.mined != t.startTarget && t.nextTripTarget != null)
                .findFirst().orElse(null);

        assertThat(story).as("a worker that was retargeted and mined a different patch").isNotNull();
        assertThat(story.nextTripTarget.position)
                .as("%s set out for %s, was retargeted at loop %.0f and mined %s — its next trip must target the patch it last mined",
                    story.worker, story.startTarget.position, story.hops.get(0).loop(), story.mined.position)
                .isEqualTo(story.mined.position);
    }

    /**
     * Retargets chain dock to dock. One worker's story: retargeted at A's dock
     * to B, it arrives at B's occupied dock and is retargeted again there, from that dock.
     */
    @Test
    void retargetedWorker_canBeRetargetedAgainAtTheNextDock() {
        Trip story = recordTrips(24, 400).stream()
                .filter(t -> t.hops.size() >= 2)
                .findFirst().orElse(null);

        assertThat(story)
                .as("a worker retargeted twice in one trip (SC2 chains dock to dock, up to 6 hops)")
                .isNotNull();
        Hop second = story.hops.get(1);
        assertThat(second.from()).as("second retarget leaves the patch the first retarget chose").isSameAs(story.hops.get(0).to());
        assertThat(gapToDock(second.at(), second.from()))
                .as("%s second retarget at loop %.0f must happen at the dock of %s, was at %s",
                    story.worker, second.loop(), second.from().position, second.at())
                .isLessThan(0.1);
    }
}
