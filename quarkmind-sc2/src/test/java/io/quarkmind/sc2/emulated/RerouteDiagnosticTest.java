package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

class RerouteDiagnosticTest {
    private static final Point2d BASE_POS = new Point2d(50, 50);
    private static final String BASE_TAG = "base-1";

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void compareRerouteThresholds() {
        double[] thresholds = {30.0, 100.0, 500.0, 100000.0};
        int[] workerCounts = {8, 12, 16, 24, 36};
        double[] sc2Targets = {2.92, 2.99, 3.162, 3.948, 4.296};
        String[] wpLabels = {"1.0", "1.5", "2.0", "3.0", "4.5"};

        for (double threshold : thresholds) {
            System.out.printf("%n=== REROUTE_THRESHOLD = %.0f loops ===%n", threshold);
            System.out.printf("%-6s | %-8s | %-10s | %-10s | %-8s | %-8s%n",
                              "w/p", "Workers", "EM mean(u)", "SC2 (u)", "Delta", "Reroutes");
            System.out.println("-".repeat(65));

            for (int idx = 0; idx < workerCounts.length; idx++) {
                double origThreshold = SimulatedWorker.REROUTE_THRESHOLD_LOOPS;
                SimulatedWorker.REROUTE_THRESHOLD_LOOPS = threshold;

                var sim = new WorkerSimulation();
                sim.onTownHallCompleted(BASE_TAG, BASE_POS);

                List<Double> trips = new ArrayList<>();
                sim.setPhaseListener(new WorkerPhaseListener() {
                    public void onPhaseChange(String t, WorkerPhase f, WorkerPhase to, double l) {}
                    public void onDelivery(String t, double m, double l) {}
                    public void onWalkToPatchComplete(String t, double d, double l) { trips.add(d); }
                });

                sim.onInitialWorkers(
                    IntStream.rangeClosed(1, workerCounts[idx]).mapToObj(i -> "w-" + i).toList(),
                    BASE_POS, BASE_TAG);

                for (int t = 0; t < 200; t++) {
                    sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
                }

                double emMean = trips.stream().mapToDouble(d -> d).average().orElse(0);
                String delta = String.format("%+.1f%%", (emMean - sc2Targets[idx]) / sc2Targets[idx] * 100);
                System.out.printf("%-6s | %-8d | %10.2f | %10.2f | %8s | %8d%n",
                    wpLabels[idx], workerCounts[idx], emMean, sc2Targets[idx], delta, sim.rerouteCount);

                SimulatedWorker.REROUTE_THRESHOLD_LOOPS = origThreshold;
            }
        }
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void torchesAIE_walkProfile_allSaturations() {
        Point2d torchesBase = new Point2d(124.5f, 159.5f);
        List<io.quarkmind.domain.Resource> torchesPatches = List.of(
                new io.quarkmind.domain.Resource("p-0", new Point2d(125.0f, 165.5f), 1500, false),
                new io.quarkmind.domain.Resource("p-1", new Point2d(131.0f, 159.5f), 1500, false),
                new io.quarkmind.domain.Resource("p-2", new Point2d(131.0f, 161.5f), 1500, false),
                new io.quarkmind.domain.Resource("p-3", new Point2d(126.0f, 166.5f), 750, false),
                new io.quarkmind.domain.Resource("p-4", new Point2d(130.0f, 164.5f), 1500, false),
                new io.quarkmind.domain.Resource("p-5", new Point2d(129.0f, 165.5f), 750, false),
                new io.quarkmind.domain.Resource("p-6", new Point2d(132.0f, 160.5f), 750, false),
                new io.quarkmind.domain.Resource("p-7", new Point2d(131.0f, 163.5f), 750, false));

        int[]    workerCounts = {4, 7, 8, 12, 16, 24, 36};
        double[] sc2Targets   = {3.10, 3.03, 2.92, 2.99, 3.162, 3.948, 4.296};
        String[] wpLabels     = {"0.5", "0.9", "1.0", "1.5", "2.0", "3.0", "4.5"};

        System.out.println("=== EM Walk-to-Patch on TorchesAIE (real SC2 profiler targets) ===");
        System.out.printf("%-6s | %-8s | %-10s | %-10s | %-8s | %-8s%n",
                          "w/p", "Workers", "EM mean(u)", "SC2 (u)", "Delta", "Reroutes");
        System.out.println("-".repeat(65));

        for (int i = 0; i < workerCounts.length; i++) {
            var sim = new WorkerSimulation();
            sim.onTownHallCompleted("nexus", torchesBase, torchesPatches);

            List<Double> trips = new ArrayList<>();
            sim.setPhaseListener(new WorkerPhaseListener() {
                public void onPhaseChange(String t, WorkerPhase f, WorkerPhase to, double l) {}
                public void onDelivery(String t, double m, double l) {}
                public void onWalkToPatchComplete(String t, double d, double l) { trips.add(d); }
            });

            sim.onInitialWorkers(
                    IntStream.rangeClosed(1, workerCounts[i]).mapToObj(j -> "w-" + j).toList(),
                    torchesBase, "nexus");

            for (int t = 0; t < 200; t++) {
                sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
            }

            double emMean = trips.stream().mapToDouble(d -> d).average().orElse(0);
            String delta = String.format("%+.1f%%", (emMean - sc2Targets[i]) / sc2Targets[i] * 100);
            System.out.printf("%-6s | %-8d | %10.2f | %10.2f | %8s | %8d%n",
                              wpLabels[i], workerCounts[i], emMean, sc2Targets[i], delta, sim.rerouteCount);
        }
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void torchesAIE_patchAssignment_4workers() {
        Point2d torchesBase = new Point2d(124.5f, 159.5f);
        List<io.quarkmind.domain.Resource> torchesPatches = List.of(
                new io.quarkmind.domain.Resource("p-0", new Point2d(125.0f, 165.5f), 1500, false),
                new io.quarkmind.domain.Resource("p-1", new Point2d(131.0f, 159.5f), 1500, false),
                new io.quarkmind.domain.Resource("p-2", new Point2d(131.0f, 161.5f), 1500, false),
                new io.quarkmind.domain.Resource("p-3", new Point2d(126.0f, 166.5f), 750, false),
                new io.quarkmind.domain.Resource("p-4", new Point2d(130.0f, 164.5f), 1500, false),
                new io.quarkmind.domain.Resource("p-5", new Point2d(129.0f, 165.5f), 750, false),
                new io.quarkmind.domain.Resource("p-6", new Point2d(132.0f, 160.5f), 750, false),
                new io.quarkmind.domain.Resource("p-7", new Point2d(131.0f, 163.5f), 750, false));

        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", torchesBase, torchesPatches);
        sim.onInitialWorkers(IntStream.rangeClosed(1, 4).mapToObj(i -> "w-" + i).toList(), torchesBase, "nexus");

        System.out.println("=== 4w TorchesAIE patch assignment ===");
        var patches = sim.bases().get(0).patches();
        for (int i = 0; i < patches.size(); i++) {
            var p = patches.get(i);
            double dist = torchesBase.distanceTo(p.position);
            double edgeDist = dist - WorkerSimulation.TOWN_HALL_RADIUS - WorkerSimulation.MINERAL_PATCH_RADIUS;
            int count = 0;
            String assigned = "";
            for (var w : sim.allWorkers()) {
                if (w.assignedPatch == p) {
                    count++;
                    assigned += w.tag + " ";
                }
            }
            System.out.printf("  Patch %d (%.1f,%.1f) dist=%.2f edge=%.2f workers=%d %s%n",
                              i, p.position.x(), p.position.y(), dist, edgeDist, count, assigned.trim());
        }
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void traceRerouteAt36Workers() {
        SimulatedWorker.REROUTE_THRESHOLD_LOOPS = 30.0;
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted(BASE_TAG, BASE_POS);

        sim.onInitialWorkers(
            IntStream.rangeClosed(1, 36).mapToObj(i -> "w-" + i).toList(),
            BASE_POS, BASE_TAG);

        var patches = sim.bases().get(0).patches();
        System.out.println("=== Initial assignment (36w, 8 patches) ===");
        for (int i = 0; i < patches.size(); i++) {
            int count = 0;
            for (var w : sim.allWorkers()) {
                if (w.assignedPatch == patches.get(i)) count++;
            }
            System.out.printf("  Patch %d at (%.1f, %.1f): %d workers%n",
                i, patches.get(i).position.x(), patches.get(i).position.y(), count);
        }

        for (int tick = 0; tick < 20; tick++) {
            int prevReroutes = sim.rerouteCount;
            sim.tick(tick * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
            int[] dist = new int[patches.size()];
            for (var w : sim.allWorkers()) {
                for (int i = 0; i < patches.size(); i++) {
                    if (w.assignedPatch == patches.get(i)) dist[i]++;
                }
            }
            int newReroutes = sim.rerouteCount - prevReroutes;
            StringBuilder sb = new StringBuilder();
            sb.append(String.format("Tick %3d: reroutes=+%d (total=%d)  dist=[", tick, newReroutes, sim.rerouteCount));
            for (int i = 0; i < dist.length; i++) {
                if (i > 0) sb.append(",");
                sb.append(dist[i]);
            }
            sb.append("]");
            System.out.println(sb);
        }
    }
}
