package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class RedistributionTest {

    static final Point2d TORCHES_BASE = new Point2d(124.5f, 159.5f);

    static final List<io.quarkmind.domain.Resource> TORCHES_PATCHES = List.of(
            new io.quarkmind.domain.Resource("p-0", new Point2d(125.0f, 165.5f), 1500, false),
            new io.quarkmind.domain.Resource("p-1", new Point2d(131.0f, 159.5f), 1500, false),
            new io.quarkmind.domain.Resource("p-2", new Point2d(131.0f, 161.5f), 1500, false),
            new io.quarkmind.domain.Resource("p-3", new Point2d(126.0f, 166.5f), 750, false),
            new io.quarkmind.domain.Resource("p-4", new Point2d(130.0f, 164.5f), 1500, false),
            new io.quarkmind.domain.Resource("p-5", new Point2d(129.0f, 165.5f), 750, false),
            new io.quarkmind.domain.Resource("p-6", new Point2d(132.0f, 160.5f), 750, false),
            new io.quarkmind.domain.Resource("p-7", new Point2d(131.0f, 163.5f), 750, false));

    private WorkerSimulation createSim() {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", TORCHES_BASE, TORCHES_PATCHES);
        return sim;
    }

    private void printDist(String label, int[] dist) {
        System.out.printf("  %s: %s (total=%d)%n", label, Arrays.toString(dist),
                IntStream.of(dist).sum());
    }

    @Test
    void initialAssignment_2workers_balanced() {
        var sim = createSim();
        sim.onInitialWorkers(List.of("w-1", "w-2"), TORCHES_BASE, "nexus");
        int[] dist = sim.homePatchDistribution(0);
        printDist("2w", dist);
        assertEquals(2, IntStream.of(dist).sum());
        for (int count : dist) {
            assertTrue(count <= 1, "at 2w, no patch should have >1 worker");
        }
    }

    @Test
    void initialAssignment_7workers_balanced_1perPatch() {
        var sim = createSim();
        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 7).mapToObj(i -> "w-" + i).toList(),
                TORCHES_BASE, "nexus");
        int[] dist = sim.homePatchDistribution(0);
        printDist("7w", dist);
        assertEquals(7, IntStream.of(dist).sum());
        for (int count : dist) {
            assertTrue(count <= 1, "at 7w, no patch should have >1 worker");
        }
    }

    @Test
    void initialAssignment_8workers_p1isAnchor_p6isDead() {
        var sim = createSim();
        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 8).mapToObj(i -> "w-" + i).toList(),
                TORCHES_BASE, "nexus");
        int[] dist = sim.homePatchDistribution(0);
        printDist("8w", dist);

        // SC2 production-flow at 8w: [1,2,1,1,1,1,0,1]
        // p6 (index 6) = 0 (dead), one patch gets doubled, rest get 1
        assertEquals(8, IntStream.of(dist).sum(), "total workers");
        assertEquals(0, dist[6], "p6 should be dead with 0 workers");
        int patchesUsed = (int) IntStream.of(dist).filter(c -> c > 0).count();
        assertEquals(7, patchesUsed, "7 patches used at 8w (p6 dead)");
        assertEquals(2, IntStream.of(dist).max().orElse(0), "one patch should have 2 workers");
    }

    @Test
    void productionFlow_12workers_p6Dead_balancedDoubling() {
        var sim = createSim();
        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 8).mapToObj(i -> "w-" + i).toList(),
                TORCHES_BASE, "nexus");
        for (int i = 9; i <= 12; i++) {
            sim.onWorkerProducedAtBase("w-" + i, TORCHES_BASE);
        }
        int[] dist = sim.homePatchDistribution(0);
        printDist("12w", dist);

        // SC2 production-flow at 12w: [1,2,2,1,2,2,0,2]
        assertEquals(12, IntStream.of(dist).sum(), "total workers");
        assertEquals(0, dist[6], "p6 should remain dead at 12w");
        int patchesUsed = (int) IntStream.of(dist).filter(c -> c > 0).count();
        assertEquals(7, patchesUsed, "7 patches used at 12w (p6 dead)");
    }

    @Test
    void productionFlow_16workers_p6Dead() {
        var sim = createSim();
        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 8).mapToObj(i -> "w-" + i).toList(),
                TORCHES_BASE, "nexus");
        for (int i = 9; i <= 16; i++) {
            sim.onWorkerProducedAtBase("w-" + i, TORCHES_BASE);
        }
        int[] dist = sim.homePatchDistribution(0);
        printDist("16w", dist);

        // SC2 production-flow at 16w: [3,5,3,3,3,3,0,3]
        assertEquals(16, IntStream.of(dist).sum(), "total workers");
        assertEquals(0, dist[6], "p6 should remain dead at 16w");
    }

    @Test
    void productionFlow_24workers_p6Dead() {
        var sim = createSim();
        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 8).mapToObj(i -> "w-" + i).toList(),
                TORCHES_BASE, "nexus");
        for (int i = 9; i <= 24; i++) {
            sim.onWorkerProducedAtBase("w-" + i, TORCHES_BASE);
        }
        int[] dist = sim.homePatchDistribution(0);
        printDist("24w", dist);

        // SC2 production-flow at 24w: [3,6,5,4,7,5,0,0]
        assertEquals(24, IntStream.of(dist).sum(), "total workers");
        assertEquals(0, dist[6], "p6 should remain dead at 24w");
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void pathTrace_1worker_topBase_vsSC2Profiler() throws Exception {
        Point2d topBase = new Point2d(124.5f, 48.5f);
        var topPatches = List.of(
                new io.quarkmind.domain.Resource("p-0", new Point2d(125.0f, 42.5f), 1500, false),
                new io.quarkmind.domain.Resource("p-1", new Point2d(131.0f, 48.5f), 1500, false),
                new io.quarkmind.domain.Resource("p-2", new Point2d(131.0f, 46.5f), 1500, false),
                new io.quarkmind.domain.Resource("p-3", new Point2d(126.0f, 41.5f), 750, false),
                new io.quarkmind.domain.Resource("p-4", new Point2d(130.0f, 43.5f), 1500, false),
                new io.quarkmind.domain.Resource("p-5", new Point2d(129.0f, 42.5f), 750, false),
                new io.quarkmind.domain.Resource("p-6", new Point2d(132.0f, 47.5f), 750, false),
                new io.quarkmind.domain.Resource("p-7", new Point2d(131.0f, 44.5f), 750, false));

        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", topBase, topPatches);

        sim.onInitialWorkers(List.of("w-1"), topBase, "nexus");

        int[] dist = sim.homePatchDistribution(0);
        printDist("1w top base", dist);

        var w1 = sim.worker("w-1");
        System.out.printf("  w-1 homePatch: (%.1f, %.1f)%n", w1.homePatch.position.x(), w1.homePatch.position.y());
        System.out.printf("  w-1 target:    (%.3f, %.3f)%n", w1.targetPosition.x(), w1.targetPosition.y());
        System.out.printf("  w-1 position:  (%.3f, %.3f)%n", w1.position.x(), w1.position.y());

        System.out.printf("%n%-6s %8s %8s %7s %-16s%n", "Loop", "X", "Y", "Speed", "Task");
        System.out.println("-".repeat(50));

        sim.setPerLoopCallback((gameLoop, tag, pos, speed, task, target) -> {
            if (!"w-1".equals(tag)) return;
            System.out.printf("%6.0f %8.3f %8.3f %7.4f %-16s%n",
                    gameLoop, pos.x(), pos.y(), speed, task.name());
        });

        for (int t = 0; t < 100; t++) {
            sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
        }
    }
}
