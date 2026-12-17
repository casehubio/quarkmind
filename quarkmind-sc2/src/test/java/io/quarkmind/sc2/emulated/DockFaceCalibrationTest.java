package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.Resource;
import io.quarkmind.domain.SC2Data;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Tag("diagnostic")
class DockFaceCalibrationTest {

    private static final Point2d TORCHES_BASE = new Point2d(124.5f, 159.5f);
    private static final List<Resource> TORCHES_PATCHES = List.of(
            new Resource("p-0", new Point2d(125.0f, 165.5f), 1500, false),
            new Resource("p-1", new Point2d(131.0f, 159.5f), 1500, false),
            new Resource("p-2", new Point2d(131.0f, 161.5f), 1500, false),
            new Resource("p-3", new Point2d(126.0f, 166.5f), 750, false),
            new Resource("p-4", new Point2d(130.0f, 164.5f), 1500, false),
            new Resource("p-5", new Point2d(129.0f, 165.5f), 750, false),
            new Resource("p-6", new Point2d(132.0f, 160.5f), 750, false),
            new Resource("p-7", new Point2d(131.0f, 163.5f), 750, false));

    @Test
    void gate1_singleWorker_p0_cycleTime() {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", TORCHES_BASE, List.of(
                new Resource("p-0", new Point2d(125.0f, 165.5f), 1500, false)));
        sim.setSeed(42);

        sim.onInitialWorkers(List.of("w-1"), TORCHES_BASE, "nexus");
        SimulatedWorker w = sim.worker("w-1");
        System.out.printf("Assigned patch: p-0 at %s%n", w.assignedPatch.position);
        System.out.printf("Distance to base: %.3f%n", w.assignedPatch.distanceToBase);

        List<Double> deliveryLoops = new ArrayList<>();
        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String workerTag, WorkerPhase from, WorkerPhase to, double gameLoop) {}

            @Override
            public void onDelivery(String workerTag, double minerals, double gameLoop) {
                deliveryLoops.add(gameLoop);
            }

            @Override
            public void onWalkToPatchComplete(String workerTag, double distance, double gameLoop) {
                System.out.printf("  Walk to patch: %.3fu at loop %.0f%n", distance, gameLoop);
            }

            @Override
            public void onWalkToBaseComplete(String workerTag, double distance, double gameLoop) {
                System.out.printf("  Walk to base:  %.3fu at loop %.0f%n", distance, gameLoop);
            }
        });

        for (int t = 0; t < 150; t++) {
            sim.tick(t * (double) SC2Data.LOOPS_PER_TICK);
        }

        System.out.printf("%nTotal deliveries: %d%n", deliveryLoops.size());
        assertTrue(deliveryLoops.size() >= 5, "Should have at least 5 deliveries in 150 ticks");

        List<Double> cycleTimes = new ArrayList<>();
        for (int i = 1; i < deliveryLoops.size(); i++) {
            double cycle = deliveryLoops.get(i) - deliveryLoops.get(i - 1);
            cycleTimes.add(cycle);
            System.out.printf("  Delivery %2d: loop %6.0f, cycle = %3.0f loops%n",
                    i, deliveryLoops.get(i), cycle);
        }

        double steadyAvg = cycleTimes.stream().skip(3).mapToDouble(d -> d).average().orElse(0);
        System.out.printf("Steady-state average cycle (skip first 3): %.1f loops%n", steadyAvg);

        // SC2 reference: ~105 loops for close patch (debug-create-1w-run1.json, p-2 bottom)
        // EM measured: 104 loops on p-0 top base
        assertEquals(105.0, steadyAvg, 3.0,
                "1-worker cycle time should match SC2 close-patch reference (105 loops) within 3 loops");
    }

    @Test
    void gate2_singleWorker_p4_cycleTime() {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", TORCHES_BASE, List.of(
                new Resource("p-4", new Point2d(130.0f, 164.5f), 1500, false)));
        sim.setSeed(42);

        sim.onInitialWorkers(List.of("w-1"), TORCHES_BASE, "nexus");
        SimulatedWorker w = sim.worker("w-1");
        System.out.printf("Assigned patch: p-4 at %s%n", w.assignedPatch.position);
        System.out.printf("Distance to base: %.3f%n", w.assignedPatch.distanceToBase);

        List<Double> deliveryLoops = new ArrayList<>();
        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String workerTag, WorkerPhase from, WorkerPhase to, double gameLoop) {}

            @Override
            public void onDelivery(String workerTag, double minerals, double gameLoop) {
                deliveryLoops.add(gameLoop);
            }

            @Override
            public void onWalkToPatchComplete(String workerTag, double distance, double gameLoop) {
                System.out.printf("  Walk to patch: %.3fu at loop %.0f%n", distance, gameLoop);
            }

            @Override
            public void onWalkToBaseComplete(String workerTag, double distance, double gameLoop) {
                System.out.printf("  Walk to base:  %.3fu at loop %.0f%n", distance, gameLoop);
            }
        });

        for (int t = 0; t < 150; t++) {
            sim.tick(t * (double) SC2Data.LOOPS_PER_TICK);
        }

        System.out.printf("%nTotal deliveries: %d%n", deliveryLoops.size());
        assertTrue(deliveryLoops.size() >= 5, "Should have at least 5 deliveries in 150 ticks");

        List<Double> cycleTimes = new ArrayList<>();
        for (int i = 1; i < deliveryLoops.size(); i++) {
            double cycle = deliveryLoops.get(i) - deliveryLoops.get(i - 1);
            cycleTimes.add(cycle);
            System.out.printf("  Delivery %2d: loop %6.0f, cycle = %3.0f loops%n",
                              i, deliveryLoops.get(i), cycle);
        }

        double steadyAvg = cycleTimes.stream().skip(3).mapToDouble(d -> d).average().orElse(0);
        System.out.printf("Steady-state average cycle (skip first 3): %.1f loops%n", steadyAvg);

        // SC2 reference: ~121 loops for far patch (clean-8w recording)
        assertEquals(121.0, steadyAvg, 3.0,
                     "1-worker far-patch cycle time should match SC2 reference (121 loops) within 3 loops");
    }

    @Test
    void gate2b_twoWorkers_p0_zeroWait() {
        var sim = new WorkerSimulation();
        // Only p-0: no reroute target, so initial contention resolves as a brief wait
        sim.onTownHallCompleted("nexus", TORCHES_BASE, List.of(
                new Resource("p-0", new Point2d(125.0f, 165.5f), 1500, false)));
        sim.setSeed(42);

        sim.onInitialWorkers(List.of("w-1", "w-2"), TORCHES_BASE, "nexus");
        SimulatedWorker w1 = sim.worker("w-1");
        SimulatedWorker w2 = sim.worker("w-2");
        System.out.printf("w-1 on %s, w-2 on %s%n", w1.assignedPatch.position, w2.assignedPatch.position);

        // Track deliveries per worker to verify both cycle
        List<Double> w1Deliveries = new ArrayList<>();
        List<Double> w2Deliveries = new ArrayList<>();
        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String workerTag, WorkerPhase from, WorkerPhase to, double gameLoop) {}

            @Override
            public void onDelivery(String workerTag, double minerals, double gameLoop) {
                if ("w-1".equals(workerTag)) {w1Deliveries.add(gameLoop);} else {w2Deliveries.add(gameLoop);}
            }
        });

        for (int t = 0; t < 200; t++) {
            sim.tick(t * (double) SC2Data.LOOPS_PER_TICK);
        }

        System.out.printf("w-1 deliveries: %d, w-2 deliveries: %d%n", w1Deliveries.size(), w2Deliveries.size());

        // Print last 5 cycles per worker
        for (var entry : List.of(java.util.Map.entry("w-1", w1Deliveries), java.util.Map.entry("w-2", w2Deliveries))) {
            List<Double> dels = entry.getValue();
            for (int i = Math.max(1, dels.size() - 5); i < dels.size(); i++) {
                double cycle = dels.get(i) - dels.get(i - 1);
                System.out.printf("  %s delivery %2d: loop %6.0f, cycle = %3.0f%n",
                                  entry.getKey(), i, dels.get(i), cycle);
            }
        }

        // 2 × 45 = 90 < 104: dock always empty on return, both workers maintain 104-loop cycle
        // 200 ticks = 4400 loops; expect ~42 deliveries per worker (4400/104)
        assertTrue(w1Deliveries.size() >= 35, "w-1 should deliver ≥35 times in 4400 loops");
        assertTrue(w2Deliveries.size() >= 35, "w-2 should deliver ≥35 times in 4400 loops");
    }

    @Test
    void gate3_threeWorkers_p4_staysLocked() {
        var sim = new WorkerSimulation();
        // p-4 (target, far patch) + p-0 (reroute candidate)
        sim.onTownHallCompleted("nexus", TORCHES_BASE, List.of(
                new Resource("p-4", new Point2d(130.0f, 164.5f), 1500, false),
                new Resource("p-0", new Point2d(125.0f, 165.5f), 1500, false)));
        sim.setSeed(42);
        var          patches = sim.bases().get(0).patches();
        MineralPatch p4      = patches.get(0);

        // Manually assign all 3 workers to p-4 (bypasses rally-based nearest-patch)
        Point2d spawnPos = TORCHES_BASE;
        for (int i = 0; i < 3; i++) {
            SimulatedWorker w = new SimulatedWorker("w-" + (i + 1), spawnPos, 0);
            w.walkStartLoop    = WorkerSimulation.INITIAL_WALK_DELAY_LOOPS + i * SimulatedWorker.INITIAL_WORKER_STAGGER_LOOPS;
            w.assignedPatch    = p4;
            w.walkToPatchAccum = 0;
            w.targetPosition   = WorkerSimulation.rectEdgePoint(p4.position, spawnPos,
                                                                WorkerSimulation.PATCH_HW, WorkerSimulation.PATCH_HH, WorkerSimulation.ARRIVAL_OUTLINE_RADIUS);
            w.clearWaypoints();
            w.currentSpeed = 0;
            w.task         = WorkerTask.MINING_MINERALS;
            sim.addWorkerForTest(w);
        }

        // Track reroutes after warmup
        int[]  steadyReroutes = {0};
        double warmupEnd      = 500;
        sim.rerouteCallback = (workerTag, currentLoop, fromPatch, toPatch, harvesterLr, workersAtDock, totalOnPatch) -> {
            System.out.printf("  REROUTE: %s at loop %.0f from patch-%d to patch-%d (lr=%.0f, dock=%d, total=%d)%n",
                              workerTag, currentLoop, fromPatch, toPatch, harvesterLr, workersAtDock, totalOnPatch);
            if (currentLoop >= warmupEnd) {
                steadyReroutes[0]++;
            }
        };

        // Track deliveries
        java.util.Map<String, List<Double>> deliveries = new java.util.HashMap<>();
        for (int i = 1; i <= 3; i++) {deliveries.put("w-" + i, new ArrayList<>());}
        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String workerTag, WorkerPhase from, WorkerPhase to, double gameLoop) {}

            @Override
            public void onDelivery(String workerTag, double minerals, double gameLoop) {
                deliveries.get(workerTag).add(gameLoop);
            }
        });

        for (int t = 0; t < 300; t++) {
            sim.tick(t * (double) SC2Data.LOOPS_PER_TICK);
        }

        // Print steady-state cycles
        for (int i = 1; i <= 3; i++) {
            String       tag  = "w-" + i;
            List<Double> dels = deliveries.get(tag);
            System.out.printf("%s: %d deliveries%n", tag, dels.size());
            for (int j = Math.max(1, dels.size() - 3); j < dels.size(); j++) {
                System.out.printf("  %s delivery %2d: loop %6.0f, cycle = %3.0f%n",
                                  tag, j, dels.get(j), dels.get(j) - dels.get(j - 1));
            }
        }

        System.out.printf("Steady-state reroutes (after loop %.0f): %d%n", warmupEnd, steadyReroutes[0]);

        // 3 workers on p-4 (121-loop 1w cycle): arrival lr ≈ 14 < 25 → STAY
        // Workers wait at dock, cycle extends to ~160 loops, but they don't reroute to p-0
        assertEquals(0, steadyReroutes[0],
                     "3 workers on far patch should have 0 steady-state reroutes (lr < 25 → STAY)");
    }

    @Test
    void gate4_threeWorkers_p0_exposeDockFaceProblem() {
        var sim = new WorkerSimulation();
        // p-0 (close patch, target) + p-3 (neighbor, reroute candidate)
        sim.onTownHallCompleted("nexus", TORCHES_BASE, List.of(
                new Resource("p-0", new Point2d(125.0f, 165.5f), 1500, false),
                new Resource("p-3", new Point2d(126.0f, 166.5f), 750, false)));
        sim.setSeed(42);
        var          patches = sim.bases().get(0).patches();
        MineralPatch p0      = patches.get(0);

        // Manually assign all 3 workers to p-0
        Point2d spawnPos = TORCHES_BASE;
        for (int i = 0; i < 3; i++) {
            SimulatedWorker w = new SimulatedWorker("w-" + (i + 1), spawnPos, 0);
            w.walkStartLoop    = WorkerSimulation.INITIAL_WALK_DELAY_LOOPS + i * SimulatedWorker.INITIAL_WORKER_STAGGER_LOOPS;
            w.assignedPatch    = p0;
            w.walkToPatchAccum = 0;
            w.targetPosition   = WorkerSimulation.rectEdgePoint(p0.position, spawnPos,
                                                                WorkerSimulation.PATCH_HW, WorkerSimulation.PATCH_HH, WorkerSimulation.ARRIVAL_OUTLINE_RADIUS);
            w.clearWaypoints();
            w.currentSpeed = 0;
            w.task         = WorkerTask.MINING_MINERALS;
            sim.addWorkerForTest(w);
        }

        // Track reroutes and dock face distances
        int[] totalReroutes = {0};
        sim.rerouteCallback = (workerTag, currentLoop, fromPatch, toPatch, harvesterLr, workersAtDock, totalOnPatch) -> {
            totalReroutes[0]++;
            System.out.printf("  REROUTE: %s at loop %.0f from patch-%d to patch-%d (lr=%.0f, dock=%d, total=%d)%n",
                              workerTag, currentLoop, fromPatch, toPatch, harvesterLr, workersAtDock, totalOnPatch);
        };

        double                              warmupEnd     = 500;
        java.util.Map<String, List<Double>> walkDistances = new java.util.HashMap<>();
        for (int i = 1; i <= 3; i++) {walkDistances.put("w-" + i, new ArrayList<>());}
        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String workerTag, WorkerPhase from, WorkerPhase to, double gameLoop) {}

            @Override
            public void onDelivery(String workerTag, double minerals, double gameLoop) {}

            @Override
            public void onWalkToPatchComplete(String workerTag, double distance, double gameLoop) {
                if (gameLoop >= warmupEnd) {
                    walkDistances.computeIfAbsent(workerTag, k -> new ArrayList<>()).add(distance);
                }
            }
        });

        for (int t = 0; t < 300; t++) {
            sim.tick(t * (double) SC2Data.LOOPS_PER_TICK);
        }

        System.out.printf("%nTotal reroutes: %d%n", totalReroutes[0]);

        // Collect all walk distances for workers still on p-0 (patch index 0)
        List<Double> p0WalkDists = new ArrayList<>();
        for (int i = 1; i <= 3; i++) {
            String          tag   = "w-" + i;
            SimulatedWorker w     = sim.worker(tag);
            int             idx   = patches.indexOf(w.assignedPatch);
            List<Double>    dists = walkDistances.get(tag);
            double          avg   = dists != null && !dists.isEmpty() ? dists.stream().mapToDouble(d -> d).average().orElse(0) : 0;
            System.out.printf("%s: patch-%d, %d walks, avg distance = %.3fu%n", tag, idx, dists != null ? dists.size() : 0, avg);
            if (idx == 0 && dists != null) {p0WalkDists.addAll(dists);}
        }

        // FIX VERIFIED: workers dock on different faces of p-0
        // SC2 reference (run6 p-0): south face ~2.2u, east face ~3.4u
        double maxWalk = p0WalkDists.stream().mapToDouble(d -> d).max().orElse(0);
        double minWalk = p0WalkDists.stream().mapToDouble(d -> d).min().orElse(0);
        System.out.printf("p-0 walk range: %.3f - %.3f (spread: %.3f)%n", minWalk, maxWalk, maxWalk - minWalk);

        // Dock-face splitting: some walks ~2.2u (south), some ~3.4u (east)
        assertTrue(maxWalk - minWalk > 0.5,
                   "Dock-face splitting: p-0 workers should use different faces (spread > 0.5u)");
        assertTrue(maxWalk > 3.0,
                   "Some worker should use the east face (walk > 3.0u)");
    }

    @Test
    void gate5_threeWorkers_p0_withDockFaceSplit() {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", TORCHES_BASE, List.of(
                new Resource("p-0", new Point2d(125.0f, 165.5f), 1500, false),
                new Resource("p-3", new Point2d(126.0f, 166.5f), 750, false)));
        sim.setSeed(42);
        var          patches = sim.bases().get(0).patches();
        MineralPatch p0      = patches.get(0);

        // Manually assign all 3 workers to p-0
        Point2d spawnPos = TORCHES_BASE;
        for (int i = 0; i < 3; i++) {
            SimulatedWorker w = new SimulatedWorker("w-" + (i + 1), spawnPos, 0);
            w.walkStartLoop    = WorkerSimulation.INITIAL_WALK_DELAY_LOOPS + i * SimulatedWorker.INITIAL_WORKER_STAGGER_LOOPS;
            w.assignedPatch    = p0;
            w.walkToPatchAccum = 0;
            w.targetPosition   = WorkerSimulation.rectEdgePoint(p0.position, spawnPos,
                                                                WorkerSimulation.PATCH_HW, WorkerSimulation.PATCH_HH, WorkerSimulation.ARRIVAL_OUTLINE_RADIUS);
            w.clearWaypoints();
            w.currentSpeed = 0;
            w.task         = WorkerTask.MINING_MINERALS;
            sim.addWorkerForTest(w);
        }

        int[]  steadyReroutes = {0};
        double warmupEnd      = 500;
        sim.rerouteCallback = (workerTag, currentLoop, fromPatch, toPatch, harvesterLr, workersAtDock, totalOnPatch) -> {
            if (currentLoop >= warmupEnd) {
                steadyReroutes[0]++;
                System.out.printf("  STEADY REROUTE: %s at loop %.0f (lr=%.0f)%n", workerTag, currentLoop, harvesterLr);
            }
        };

        for (int t = 0; t < 300; t++) {
            sim.tick(t * (double) SC2Data.LOOPS_PER_TICK);
        }

        System.out.printf("Steady-state reroutes (after loop %.0f): %d%n", warmupEnd, steadyReroutes[0]);

        // With dock-face splitting: 2 workers on south face (~104-loop cycle),
        // 1 worker on east face (~135-loop cycle). Blended lr stays below 25 → 0 reroutes.
        assertEquals(0, steadyReroutes[0],
                     "With dock-face splitting, 3 workers on close patch should have 0 steady-state reroutes");
    }

    @Test
    void gate6_eightWorkers_distribution() {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", TORCHES_BASE, TORCHES_PATCHES);
        sim.setSeed(42);
        var patches = sim.bases().get(0).patches();

        sim.onInitialWorkers(
                java.util.stream.IntStream.rangeClosed(1, 8).mapToObj(i -> "w-" + i).toList(),
                TORCHES_BASE, "nexus");

        for (int t = 0; t < 200; t++) {
            sim.tick(t * (double) SC2Data.LOOPS_PER_TICK);
        }

        int[] dist = sim.assignedPatchDistribution(0);
        System.out.printf("Distribution: %s%n", java.util.Arrays.toString(dist));

        // 8 workers, 8 patches → expect [1,1,1,1,1,1,1,1]
        for (int i = 0; i < dist.length; i++) {
            assertEquals(1, dist[i], "Patch " + i + " should have exactly 1 worker at 1 w/p");
        }
    }

    @Test
    void gate7_twentyFourWorkers_switchRate() {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", TORCHES_BASE, TORCHES_PATCHES);
        sim.setSeed(42);

        sim.onInitialWorkers(
                java.util.stream.IntStream.rangeClosed(1, 24).mapToObj(i -> "w-" + i).toList(),
                TORCHES_BASE, "nexus");

        // Track reroutes in SC2 measurement window (loops 400-1145)
        int[] windowReroutes = {0};
        int[] windowTrips    = {0};
        sim.rerouteCallback = (workerTag, currentLoop, fromPatch, toPatch, harvesterLr, workersAtDock, totalOnPatch) -> {
            if (currentLoop >= 400 && currentLoop <= 1145) {
                windowReroutes[0]++;
            }
        };

        java.util.Map<String, List<Double>> walkDists = new java.util.HashMap<>();
        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String workerTag, WorkerPhase from, WorkerPhase to, double gameLoop) {}

            @Override
            public void onDelivery(String workerTag, double minerals, double gameLoop) {}

            @Override
            public void onWalkToPatchComplete(String workerTag, double distance, double gameLoop) {
                if (gameLoop >= 400 && gameLoop <= 1145) {
                    windowTrips[0]++;
                    walkDists.computeIfAbsent(workerTag, k -> new ArrayList<>()).add(distance);
                }
            }
        });

        for (int t = 0; t < 100; t++) {
            sim.tick(t * (double) SC2Data.LOOPS_PER_TICK);
        }

        double switchRate = windowTrips[0] > 0 ? (100.0 * windowReroutes[0] / windowTrips[0]) : 0;
        double meanDirect = walkDists.values().stream()
                                     .flatMapToDouble(ds -> ds.stream().mapToDouble(d -> d))
                                     .average().orElse(0);

        System.out.printf("Window (400-1145): %d trips, %d reroutes, switch rate = %.1f%%%n",
                          windowTrips[0], windowReroutes[0], switchRate);
        System.out.printf("MeanDirect walk distance: %.3fu%n", meanDirect);

        int[] dist = sim.assignedPatchDistribution(0);
        System.out.printf("Distribution: %s%n", java.util.Arrays.toString(dist));

        // SC2 reference: 13.7% switch rate, MeanDirect = 3.269u
        // Before fix: 44.6% switch rate, MeanDirect = 2.937u
        // Target: switch rate < 25% (significant improvement from 44.6%)
        assertTrue(switchRate < 25.0,
                   String.format("Switch rate %.1f%% should be < 25%% (was 44.6%% before fix, SC2 = 13.7%%)", switchRate));
    }


}
