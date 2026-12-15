package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    private void runTicks(WorkerSimulation sim, int ticks) {
        for (int t = 0; t < ticks; t++) {
            sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
        }
    }

    private void printDist(String label, int[] dist) {
        System.out.printf("  %s: %s (total=%d)%n", label, Arrays.toString(dist),
                IntStream.of(dist).sum());
    }

    @Test
    void initialAssignment_2workers_balanced() {
        var sim = createSim();
        sim.onInitialWorkers(List.of("w-1", "w-2"), TORCHES_BASE, "nexus");
        runTicks(sim, 100);
        int[] dist = sim.assignedPatchDistribution(0);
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
        runTicks(sim, 100);
        int[] dist = sim.assignedPatchDistribution(0);
        printDist("7w", dist);
        assertEquals(7, IntStream.of(dist).sum());
        int patchesUsed7 = (int) IntStream.of(dist).filter(c -> c > 0).count();
        assertTrue(patchesUsed7 >= 6, "at 7w, at least 6 patches should be used (p3 may be skipped by ranking)");
    }

    @Test
    void initialAssignment_8workers_evenDistribution() {
        var sim = createSim();
        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 8).mapToObj(i -> "w-" + i).toList(),
                TORCHES_BASE, "nexus");
        runTicks(sim, 100);
        int[] dist = sim.assignedPatchDistribution(0);
        printDist("8w", dist);

        assertEquals(8, IntStream.of(dist).sum(), "total workers");
        int patchesUsed = (int) IntStream.of(dist).filter(c -> c > 0).count();
        assertTrue(patchesUsed >= 7,
                   "8w: at least 7 patches used after dock rerouting (p3 may be skipped by ranking — #878)");
    }

    @Test
    void productionFlow_12workers_allPatchesUsed() {
        var sim = createSim();
        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 8).mapToObj(i -> "w-" + i).toList(),
                TORCHES_BASE, "nexus");
        for (int i = 9; i <= 12; i++) {
            sim.onWorkerProducedAtBase("w-" + i, TORCHES_BASE);
        }
        runTicks(sim, 200);
        int[] dist = sim.assignedPatchDistribution(0);
        printDist("12w", dist);

        assertEquals(12, IntStream.of(dist).sum(), "total workers");
        int patchesUsed = (int) IntStream.of(dist).filter(c -> c > 0).count();
        assertEquals(8, patchesUsed, "all 8 patches should be used at 12w");
    }

    @Test
    void productionFlow_16workers_allPatchesUsed() {
        var sim = createSim();
        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 8).mapToObj(i -> "w-" + i).toList(),
                TORCHES_BASE, "nexus");
        for (int i = 9; i <= 16; i++) {
            sim.onWorkerProducedAtBase("w-" + i, TORCHES_BASE);
        }
        runTicks(sim, 200);
        int[] dist = sim.assignedPatchDistribution(0);
        printDist("16w", dist);

        assertEquals(16, IntStream.of(dist).sum(), "total workers");
        int patchesUsed = (int) IntStream.of(dist).filter(c -> c > 0).count();
        assertEquals(8, patchesUsed, "all 8 patches should be used at 16w");
    }

    @Test
    void productionFlow_24workers_allPatchesUsed() {
        var sim = createSim();
        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 8).mapToObj(i -> "w-" + i).toList(),
                TORCHES_BASE, "nexus");
        for (int i = 9; i <= 24; i++) {
            sim.onWorkerProducedAtBase("w-" + i, TORCHES_BASE);
        }
        runTicks(sim, 200);
        int[] dist = sim.assignedPatchDistribution(0);
        printDist("24w", dist);

        assertEquals(24, IntStream.of(dist).sum(), "total workers");
        int patchesUsed = (int) IntStream.of(dist).filter(c -> c > 0).count();
        assertEquals(8, patchesUsed, "all 8 patches should be used at 24w");
    }


    @Test
    void rerouteSelection_usesWalkDistance_notStraightLine() {
        Point2d bottomBase = new Point2d(124.5f, 48.5f);
        List<io.quarkmind.domain.Resource> bottomPatches = List.of(
                new io.quarkmind.domain.Resource("p-0", new Point2d(125.0f, 42.5f), 1500, false),
                new io.quarkmind.domain.Resource("p-1", new Point2d(131.0f, 48.5f), 1500, false),
                new io.quarkmind.domain.Resource("p-2", new Point2d(131.0f, 46.5f), 1500, false),
                new io.quarkmind.domain.Resource("p-3", new Point2d(126.0f, 41.5f), 750, false),
                new io.quarkmind.domain.Resource("p-4", new Point2d(130.0f, 43.5f), 1500, false),
                new io.quarkmind.domain.Resource("p-5", new Point2d(129.0f, 42.5f), 750, false),
                new io.quarkmind.domain.Resource("p-6", new Point2d(132.0f, 47.5f), 750, false),
                new io.quarkmind.domain.Resource("p-7", new Point2d(131.0f, 44.5f), 1500, false));

        var cachedTerrain = io.quarkmind.sc2.replay.MapTerrainCache.loadFromClasspath("terrain/Torches AIE.pathgrid");
        if (cachedTerrain.isEmpty()) {
            System.out.println("SKIP — TorchesAIE pathgrid not available");
            return;
        }
        io.quarkmind.domain.TerrainGrid       terrain    = cachedTerrain.get();
        io.quarkmind.domain.NavMesh           navMesh    = io.quarkmind.domain.NavMeshBuilder.build(terrain);
        io.quarkmind.domain.NavMeshPathfinder pathfinder = new io.quarkmind.domain.NavMeshPathfinder(navMesh, terrain);

        var sim = new WorkerSimulation(terrain);
        sim.setPathfinder(pathfinder);
        sim.onTownHallCompleted("nexus", bottomBase, bottomPatches);

        var patches = sim.bases().get(0).patches();

        // Compute dock position for p7 (where a rerouting worker would stand)
        Point2d p7Dock = WorkerSimulation.rectEdgePoint(
                patches.get(7).position, bottomBase,
                WorkerSimulation.PATCH_HW, WorkerSimulation.PATCH_HH, WorkerSimulation.WORKER_DOCK_RADIUS);

        // Check that rerouteDistance differs from straight-line for at least one patch pair.
        // Mineral patches are obstacles — walk paths go around them.
        boolean foundDifference = false;
        for (int i = 0; i < patches.size(); i++) {
            if (i == 7) {continue;}
            Point2d target = WorkerSimulation.rectEdgePoint(
                    patches.get(i).position, bottomBase,
                    WorkerSimulation.PATCH_HW, WorkerSimulation.PATCH_HH, WorkerSimulation.WORKER_DOCK_RADIUS);
            double straightLine = p7Dock.distanceTo(target);
            double walkDist     = sim.rerouteDistance(p7Dock, target);
            if (Math.abs(walkDist - straightLine) > 0.1) {
                foundDifference = true;
            }
        }

        assertTrue(foundDifference,
                   "Walk distance should differ from straight-line for at least one inter-patch pair on TorchesAIE");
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

        int[] dist = sim.assignedPatchDistribution(0);
        printDist("1w top base", dist);

        var w1 = sim.worker("w-1");
        System.out.printf("  w-1 homePatch: (%.1f, %.1f)%n", w1.assignedPatch.position.x(), w1.assignedPatch.position.y());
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
