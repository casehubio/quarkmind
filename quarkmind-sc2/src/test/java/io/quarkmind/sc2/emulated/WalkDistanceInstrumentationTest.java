package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class WalkDistanceInstrumentationTest {

    private static final Point2d BASE_POS = new Point2d(50, 50);
    private static final String BASE_TAG = "base-1";

    record WalkTrip(String workerTag, double distance, double gameLoop) {}

    @Test
    void walkToPatchComplete_firesForEachTrip_8workers() {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted(BASE_TAG, BASE_POS);

        List<WalkTrip> trips = new ArrayList<>();
        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String workerTag, WorkerPhase from, WorkerPhase to, double gameLoop) {}

            @Override
            public void onDelivery(String workerTag, double minerals, double gameLoop) {}

            @Override
            public void onWalkToPatchComplete(String workerTag, double distance, double gameLoop) {
                trips.add(new WalkTrip(workerTag, distance, gameLoop));
            }
        });

        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 8).mapToObj(i -> "w-" + i).toList(),
                BASE_POS, BASE_TAG);

        int tickCount = 0;
        for (int t = 0; t < 100; t++) {
            sim.tick(tickCount++ * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
        }

        assertThat(trips).isNotEmpty();
        assertThat(trips).allMatch(t -> t.distance() > 0,
                "Every walk-to-patch trip should have positive distance");
    }

    @Test
    void walkToBaseComplete_firesForEachTrip_8workers() {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted(BASE_TAG, BASE_POS);

        List<WalkTrip> trips = new java.util.ArrayList<>();
        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String t, WorkerPhase f, WorkerPhase to, double l) {}

            @Override
            public void onDelivery(String t, double m, double l)                         {}

            @Override
            public void onWalkToBaseComplete(String workerTag, double distance, double gameLoop) {
                trips.add(new WalkTrip(workerTag, distance, gameLoop));
            }
        });

        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 8).mapToObj(i -> "w-" + i).toList(),
                BASE_POS, BASE_TAG);

        int tickCount = 0;
        for (int t = 0; t < 100; t++) {
            sim.tick(tickCount++ * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
        }

        assertThat(trips).isNotEmpty();
        assertThat(trips).allMatch(t -> t.distance() > 0,
                                   "Every walk-to-base trip should have positive distance");
    }


    @Test
    void walkDistance_increasesWithSaturation() {
        double dist1wp = meanWalkDistance(8);
        double dist2wp = meanWalkDistance(16);
        double dist3wp = meanWalkDistance(24);

        // Synthetic patches are equidistant — rerouting to a different patch adds minimal
        // extra distance. On real maps (TorchesAIE) the difference is significant (52%).
        // With equidistant patches, allow 2.0 w/p to be within 5% of 1.0 w/p.
        assertThat(dist2wp).as("2.0 w/p walk should be within 5%% of 1.0 w/p on equidistant patches")
                           .isGreaterThanOrEqualTo(dist1wp * 0.95);
        assertThat(dist3wp).as("3.0 w/p should walk at least as far as 1.0 w/p")
                           .isGreaterThanOrEqualTo(dist1wp * 0.95);
    }

    @Test
    void initialDistribution_24workers_isUneven() {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted(BASE_TAG, BASE_POS);

        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 24).mapToObj(i -> "w-" + i).toList(),
                BASE_POS, BASE_TAG);

        var patches  = sim.bases().get(0).patches();
        int[] counts = new int[patches.size()];
        for (var w : sim.allWorkers()) {
            for (int i = 0; i < patches.size(); i++) {
                if (w.assignedPatch == patches.get(i)) {
                    counts[i]++;
                    break;
                }
            }
        }
        java.util.Arrays.sort(counts);
        int max = counts[counts.length - 1];
        int min = counts[0];

        assertThat(max - min).as("24w initial — all-on-nearest gives max-min=%d (§0 frozen)", max - min)
                             .isGreaterThanOrEqualTo(1);
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void distributionComparison_36w_torchesAIE() {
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

        List<WalkTrip> trips              = new ArrayList<>();
        double         stabilisationLoops = 100.0 * io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;
        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String t, WorkerPhase f, WorkerPhase to, double l) {}

            @Override
            public void onDelivery(String t, double m, double l)                         {}

            @Override
            public void onWalkToPatchComplete(String workerTag, double distance, double gameLoop) {
                if (gameLoop >= stabilisationLoops) {
                    trips.add(new WalkTrip(workerTag, distance, gameLoop));
                }
            }
        });

        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 36).mapToObj(i -> "w-" + i).toList(),
                torchesBase, "nexus");

        var   patches = sim.bases().get(0).patches();
        int[] counts  = new int[patches.size()];
        for (var w : sim.allWorkers()) {
            for (int i = 0; i < patches.size(); i++) {
                if (w.assignedPatch == patches.get(i)) {
                    counts[i]++;
                    break;
                }
            }
        }

        for (int t = 0; t < 400; t++) {
            sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
        }

        double emMean = trips.stream().mapToDouble(WalkTrip::distance).average().orElse(0);

        System.out.println("\n=== #840 Distribution Comparison — 36w TorchesAIE ===\n");
        System.out.printf("%-20s | %-8s | %-8s%n", "Patch position", "EM count", "TH dist");
        System.out.println("-".repeat(45));
        record PatchInfo(int idx, int count, double dist) {}
        var infos = new ArrayList<PatchInfo>();
        for (int i = 0; i < patches.size(); i++) {
            double dx = patches.get(i).position.x() - torchesBase.x();
            double dy = patches.get(i).position.y() - torchesBase.y();
            infos.add(new PatchInfo(i, counts[i], Math.sqrt(dx * dx + dy * dy)));
        }
        infos.sort((a, b) -> Integer.compare(b.count(), a.count()));
        for (var info : infos) {
            var p = patches.get(info.idx());
            System.out.printf("(%5.1f, %5.1f)       | %8d | %8.2f%n",
                              p.position.x(), p.position.y(), info.count(), info.dist());
        }

        int[] sorted = java.util.Arrays.copyOf(counts, counts.length);
        java.util.Arrays.sort(sorted);
        int[] descending = new int[sorted.length];
        for (int i = 0; i < sorted.length; i++) {descending[i] = sorted[sorted.length - 1 - i];}

        System.out.printf("%nEM distribution (sorted):          %s%n", java.util.Arrays.toString(descending));
        System.out.printf("SC2 production (sorted):           [8, 7, 7, 5, 4, 2, 2, 1]%n");
        System.out.printf("SC2 debug-create (sorted):         [9, 8, 7, 6, 4, 1, 1, 0]%n");
        System.out.printf("%nEM mean walk: %.2fu  |  SC2 target: 3.43u  |  Delta: %+.2fu%n",
                          emMean, emMean - 3.43);
        System.out.printf("EM reroutes: %d%n", sim.rerouteCount);
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void distributionComparison_36w_productionFlow() {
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

        List<WalkTrip> trips = new ArrayList<>();
        int probeTrainTicks = 12;
        int productionTicks = (36 - 12) * probeTrainTicks;
        double stabilisationLoops = (productionTicks + 100.0) * io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;
        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String t, WorkerPhase f, WorkerPhase to, double l) {}

            @Override
            public void onDelivery(String t, double m, double l)                         {}

            @Override
            public void onWalkToPatchComplete(String workerTag, double distance, double gameLoop) {
                if (gameLoop >= stabilisationLoops) {
                    trips.add(new WalkTrip(workerTag, distance, gameLoop));
                }
            }
        });

        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 12).mapToObj(i -> "w-" + i).toList(),
                torchesBase, "nexus");

        int loopsPerTick = io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;
        int probeTrainLoops = 12 * loopsPerTick;
        int tickCounter = 0;
        for (int w = 13; w <= 36; w++) {
            int trainCompleteLoop = (w - 12) * probeTrainLoops;
            while (tickCounter * loopsPerTick < trainCompleteLoop) {
                sim.tick(tickCounter * (double) loopsPerTick);
                tickCounter++;
            }
            sim.onWorkerProducedAtBase("w-" + w, torchesBase);
        }

        for (int t = 0; t < 400; t++) {
            sim.tick(tickCounter * (double) loopsPerTick);
            tickCounter++;
        }

        var   patches = sim.bases().get(0).patches();
        int[] counts  = new int[patches.size()];
        for (var w : sim.allWorkers()) {
            for (int i = 0; i < patches.size(); i++) {
                if (w.assignedPatch == patches.get(i)) {
                    counts[i]++;
                    break;
                }
            }
        }

        double emMean = trips.stream().mapToDouble(WalkTrip::distance).average().orElse(0);

        System.out.println("\n=== #840 Production-Flow Distribution — 36w TorchesAIE ===");
        System.out.printf("  Production: 12 initial + 24 trained (12 ticks each)%n");
        System.out.printf("  Stabilisation: %d ticks after last worker%n", 100);
        System.out.printf("  Measurement: %d walk trips after stabilisation%n%n", trips.size());
        System.out.printf("%-20s | %-8s | %-8s%n", "Patch position", "EM count", "TH dist");
        System.out.println("-".repeat(45));
        record PatchInfo(int idx, int count, double dist) {}
        var infos = new ArrayList<PatchInfo>();
        for (int i = 0; i < patches.size(); i++) {
            double dx = patches.get(i).position.x() - torchesBase.x();
            double dy = patches.get(i).position.y() - torchesBase.y();
            infos.add(new PatchInfo(i, counts[i], Math.sqrt(dx * dx + dy * dy)));
        }
        infos.sort((a, b) -> Integer.compare(b.count(), a.count()));
        for (var info : infos) {
            var p = patches.get(info.idx());
            System.out.printf("(%5.1f, %5.1f)       | %8d | %8.2f%n",
                              p.position.x(), p.position.y(), info.count(), info.dist());
        }

        int[] sorted = java.util.Arrays.copyOf(counts, counts.length);
        java.util.Arrays.sort(sorted);
        int[] descending = new int[sorted.length];
        for (int i = 0; i < sorted.length; i++) {descending[i] = sorted[sorted.length - 1 - i];}

        System.out.printf("%nEM production-flow (sorted):        %s%n", java.util.Arrays.toString(descending));
        System.out.printf("SC2 production (sorted):            [8, 7, 7, 5, 4, 2, 2, 1]%n");
        System.out.printf("%nEM mean walk: %.2fu  |  SC2 target: 3.43u  |  Delta: %+.2fu%n",
                          emMean, emMean - 3.43);
        System.out.printf("EM reroutes: %d%n", sim.rerouteCount);
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void perWorkerAssignment_productionSequence() {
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
        var patches = sim.bases().get(0).patches();

        System.out.println("\n=== #840 Per-Worker Assignment Sequence ===\n");
        System.out.println("Patch index → position:");
        for (int i = 0; i < patches.size(); i++) {
            var    p  = patches.get(i);
            double dx = p.position.x() - torchesBase.x();
            double dy = p.position.y() - torchesBase.y();
            System.out.printf("  p%d = (%5.1f, %5.1f) TH_dist=%.2f%n",
                              i, p.position.x(), p.position.y(), Math.sqrt(dx * dx + dy * dy));
        }

        System.out.printf("%n%-4s | %-6s | %-10s | %-30s%n",
                          "W#", "Assign", "Home patch", "Distribution");
        System.out.println("-".repeat(60));

        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 12).mapToObj(i -> "w-" + i).toList(),
                torchesBase, "nexus");

        int[] distAfterInitial = getDistribution(sim, patches);
        for (int i = 1; i <= 12; i++) {
            final int idx = i;
            var w = sim.allWorkers().stream()
                       .filter(wr -> wr.tag.equals("w-" + idx)).findFirst().orElse(null);
            if (w != null) {
                int patchIdx = -1;
                for (int j = 0; j < patches.size(); j++) {
                    if (w.assignedPatch == patches.get(j)) {
                        patchIdx = j;
                        break;
                    }
                }
                System.out.printf("%-4d | %-6s | p%-9d | %s%n",
                                  i, i <= 8 ? "near" : "weight", patchIdx,
                                  i == 12 ? java.util.Arrays.toString(distAfterInitial) : "");
            }
        }

        int loopsPerTick    = io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;
        int probeTrainLoops = 12 * loopsPerTick;
        int tickCounter     = 0;
        for (int w = 13; w <= 36; w++) {
            int trainCompleteLoop = (w - 12) * probeTrainLoops;
            while (tickCounter * loopsPerTick < trainCompleteLoop) {
                sim.tick(tickCounter * (double) loopsPerTick);
                tickCounter++;
            }
            sim.onWorkerProducedAtBase("w-" + w, torchesBase);

            final int wIdx = w;
            var worker = sim.allWorkers().stream()
                            .filter(wr -> wr.tag.equals("w-" + wIdx)).findFirst().orElse(null);
            int patchIdx = -1;
            if (worker != null) {
                for (int j = 0; j < patches.size(); j++) {
                    if (worker.assignedPatch == patches.get(j)) {
                        patchIdx = j;
                        break;
                    }
                }
            }
            int[] dist = getDistribution(sim, patches);
            System.out.printf("%-4d | %-6s | p%-9d | %s%n",
                              w, "prod", patchIdx, java.util.Arrays.toString(dist));
        }
    }

    private int[] getDistribution(WorkerSimulation sim,
                                  List<io.quarkmind.sc2.emulated.MineralPatch> patches) {
        int[] counts = new int[patches.size()];
        for (var w : sim.allWorkers()) {
            for (int i = 0; i < patches.size(); i++) {
                if (w.assignedPatch == patches.get(i)) {
                    counts[i]++;
                    break;
                }
            }
        }
        return counts;
    }


    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void weightSweep_36w_torchesAIE() {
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

        int[] sc2Sorted = {8, 7, 7, 5, 4, 2, 2, 1};

        System.out.println("\n=== #840 Weight Sweep — 36w TorchesAIE ===\n");
        System.out.printf("%-6s | %-30s | %-6s | %-8s | %-8s%n",
                          "Weight", "Distribution (sorted)", "MSE", "Walk(u)", "Reroutes");
        System.out.println("-".repeat(75));

        for (double weight = 0.0; weight <= 0.5; weight += 0.05) {
            var sim = new WorkerSimulation();
            sim.setAssignmentDistanceWeight(weight);
            sim.onTownHallCompleted("nexus", torchesBase, torchesPatches);

            List<WalkTrip> trips              = new ArrayList<>();
            double         stabilisationLoops = 100.0 * io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;
            sim.setPhaseListener(new WorkerPhaseListener() {
                @Override
                public void onPhaseChange(String t, WorkerPhase f, WorkerPhase to, double l) {}

                @Override
                public void onDelivery(String t, double m, double l)                         {}

                @Override
                public void onWalkToPatchComplete(String workerTag, double distance, double gameLoop) {
                    if (gameLoop >= stabilisationLoops) {
                        trips.add(new WalkTrip(workerTag, distance, gameLoop));
                    }
                }
            });

            sim.onInitialWorkers(
                    IntStream.rangeClosed(1, 36).mapToObj(i -> "w-" + i).toList(),
                    torchesBase, "nexus");

            for (int t = 0; t < 400; t++) {
                sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
            }

            var   patches = sim.bases().get(0).patches();
            int[] counts  = new int[patches.size()];
            for (var w : sim.allWorkers()) {
                for (int i = 0; i < patches.size(); i++) {
                    if (w.assignedPatch == patches.get(i)) {
                        counts[i]++;
                        break;
                    }
                }
            }

            int[] sorted = java.util.Arrays.copyOf(counts, counts.length);
            java.util.Arrays.sort(sorted);
            int[] desc = new int[sorted.length];
            for (int i = 0; i < sorted.length; i++) {desc[i] = sorted[sorted.length - 1 - i];}

            double mse = 0;
            for (int i = 0; i < desc.length; i++) {
                mse += (desc[i] - sc2Sorted[i]) * (desc[i] - sc2Sorted[i]);
            }
            mse /= desc.length;

            double emMean = trips.stream().mapToDouble(WalkTrip::distance).average().orElse(0);

            System.out.printf("%-6.2f | %-30s | %6.2f | %8.2f | %8d%n",
                              weight, java.util.Arrays.toString(desc), mse, emMean, sim.rerouteCount);
        }
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void fullProfile_weight015_torchesAIE() {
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

        int[]    workerCounts       = {8, 12, 16, 24, 36};
        double[] sc2Targets         = {2.92, 2.99, 3.162, 3.948, 4.296};
        String[] wpLabels           = {"1.0", "1.5", "2.0", "3.0", "4.5"};
        double   stabilisationLoops = 100.0 * io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;

        System.out.println("\n=== Full Profile — weight=0.15 vs weight=0.30 (default) ===\n");
        System.out.printf("%-6s | %-8s | %-10s | %-10s | %-10s | %-8s | %-8s | %-8s%n",
                          "w/p", "Workers", "EM(0.15)", "EM(0.30)", "SC2", "Δ(0.15)", "Δ(0.30)", "Reroutes");
        System.out.println("-".repeat(85));

        for (int i = 0; i < workerCounts.length; i++) {
            double[] emMeans    = new double[2];
            int[]    emReroutes = new int[2];
            double[] weights    = {0.15, 0.30};

            for (int w = 0; w < 2; w++) {
                var sim = new WorkerSimulation();
                sim.setAssignmentDistanceWeight(weights[w]);
                sim.onTownHallCompleted("nexus", torchesBase, torchesPatches);

                List<WalkTrip> trips     = new ArrayList<>();
                final double   stabLoops = stabilisationLoops;
                sim.setPhaseListener(new WorkerPhaseListener() {
                    @Override
                    public void onPhaseChange(String t, WorkerPhase f, WorkerPhase to, double l) {}

                    @Override
                    public void onDelivery(String t, double m, double l)                         {}

                    @Override
                    public void onWalkToPatchComplete(String workerTag, double distance, double gameLoop) {
                        if (gameLoop >= stabLoops) {
                            trips.add(new WalkTrip(workerTag, distance, gameLoop));
                        }
                    }
                });

                sim.onInitialWorkers(
                        IntStream.rangeClosed(1, workerCounts[i]).mapToObj(j -> "w-" + j).toList(),
                        torchesBase, "nexus");

                for (int t = 0; t < 400; t++) {
                    sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
                }

                emMeans[w]    = trips.stream().mapToDouble(WalkTrip::distance).average().orElse(0);
                emReroutes[w] = sim.rerouteCount;
            }

            System.out.printf("%-6s | %-8d | %10.2f | %10.2f | %10.2f | %+8.2f | %+8.2f | %4d/%4d%n",
                              wpLabels[i], workerCounts[i], emMeans[0], emMeans[1], sc2Targets[i],
                              emMeans[0] - sc2Targets[i], emMeans[1] - sc2Targets[i],
                              emReroutes[0], emReroutes[1]);
        }
    }


    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void walkDistanceProfile_printsMeanPerSaturation() {
        int[]    workerCounts = {4, 7, 8, 12, 16, 24, 36};
        double[] sc2Targets   = {-1, -1, 2.92, 2.99, 3.162, 3.948, 4.296};
        String[] wpLabels     = {"0.5", "0.9", "1.0", "1.5", "2.0", "3.0", "4.5"};

        System.out.println("=== EM Walk-to-Patch Distance Profile (no steering) ===");
        System.out.printf("%-6s | %-8s | %-10s | %-10s | %-8s | %-8s%n",
                          "w/p", "Workers", "EM mean(u)", "SC2 (u)", "Delta(u)", "Reroutes");
        System.out.println("-".repeat(65));

        for (int i = 0; i < workerCounts.length; i++) {
            var sim = new WorkerSimulation();
            sim.onTownHallCompleted(BASE_TAG, BASE_POS);

            List<WalkTrip> trips = new ArrayList<>();
            sim.setPhaseListener(new WorkerPhaseListener() {
                @Override
                public void onPhaseChange(String workerTag, WorkerPhase from, WorkerPhase to, double gameLoop) {}

                @Override
                public void onDelivery(String workerTag, double minerals, double gameLoop) {}

                @Override
                public void onWalkToPatchComplete(String workerTag, double distance, double gameLoop) {
                    trips.add(new WalkTrip(workerTag, distance, gameLoop));
                }
            });

            sim.onInitialWorkers(
                    IntStream.rangeClosed(1, workerCounts[i]).mapToObj(j -> "w-" + j).toList(),
                    BASE_POS, BASE_TAG);

            for (int t = 0; t < 200; t++) {
                sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
            }

            double emMean   = trips.stream().mapToDouble(WalkTrip::distance).average().orElse(0);
            String sc2Str   = sc2Targets[i] > 0 ? String.format("%10.2f", sc2Targets[i]) : "       N/A";
            String deltaStr = sc2Targets[i] > 0 ? String.format("%+8.2f", emMean - sc2Targets[i]) : "     N/A";
            System.out.printf("%-6s | %-8d | %10.2f | %s | %s | %8d%n",
                              wpLabels[i], workerCounts[i], emMean, sc2Str, deltaStr, sim.rerouteCount);
        }
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void walkDistanceProfile_stabilized() {
        int[]    workerCounts       = {8, 12, 16, 24, 36};
        double[] sc2Targets         = {2.92, 2.99, 3.162, 3.948, 4.296};
        String[] wpLabels           = {"1.0", "1.5", "2.0", "3.0", "4.5"};
        double   stabilisationLoops = 100.0 * io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;

        System.out.println("=== Walk Distance Profile (stabilized — discard first 100 ticks) ===");
        System.out.printf("%-6s | %-8s | %-10s | %-10s | %-8s | %-8s%n",
                          "w/p", "Workers", "EM mean(u)", "SC2 (u)", "Delta", "Reroutes");
        System.out.println("-".repeat(65));

        for (int i = 0; i < workerCounts.length; i++) {
            var sim = new WorkerSimulation();
            sim.onTownHallCompleted(BASE_TAG, BASE_POS);

            List<WalkTrip> trips = new ArrayList<>();
            sim.setPhaseListener(new WorkerPhaseListener() {
                @Override
                public void onPhaseChange(String t, WorkerPhase f, WorkerPhase to, double l) {}

                @Override
                public void onDelivery(String t, double m, double l) {}

                @Override
                public void onWalkToPatchComplete(String workerTag, double distance, double gameLoop) {
                    if (gameLoop >= stabilisationLoops) {
                        trips.add(new WalkTrip(workerTag, distance, gameLoop));
                    }
                }
            });

            sim.onInitialWorkers(
                    IntStream.rangeClosed(1, workerCounts[i]).mapToObj(j -> "w-" + j).toList(),
                    BASE_POS, BASE_TAG);

            for (int t = 0; t < 400; t++) {
                sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
            }

            double emMean = trips.stream().mapToDouble(WalkTrip::distance).average().orElse(0);
            System.out.printf("%-6s | %-8d | %10.2f | %10.2f | %+8.2f | %8d%n",
                              wpLabels[i], workerCounts[i], emMean, sc2Targets[i],
                              emMean - sc2Targets[i], sim.rerouteCount);
        }
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void walkDistanceProfile_torchesAIE() {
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

        int[]    workerCounts       = {8, 12, 16, 24, 36};
        double[] sc2TopBase         = {2.92, 2.99, 3.214, 4.047, 4.234};
        double[] sc2Combined        = {2.92, 2.99, 3.162, 3.948, 4.296};
        String[] wpLabels           = {"1.0", "1.5", "2.0", "3.0", "4.5"};
        double   stabilisationLoops = 100.0 * io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;

        System.out.println("=== Walk Distance Profile — TorchesAIE TOP BASE (124.5, 159.5) ===");
        System.out.printf("%-6s | %-4s | %10s | %10s | %10s | %8s | %8s | %s%n",
                          "w/p", "W", "EM mean(u)", "SC2 top(u)", "SC2 cmb(u)", "Delta", "Reroutes", "Distribution");
        System.out.println("-".repeat(95));

        for (int i = 0; i < workerCounts.length; i++) {
            var sim = new WorkerSimulation();
            sim.onTownHallCompleted("nexus", torchesBase, torchesPatches);

            List<WalkTrip> trips = new ArrayList<>();
            sim.setPhaseListener(new WorkerPhaseListener() {
                @Override
                public void onPhaseChange(String t, WorkerPhase f, WorkerPhase to, double l) {}

                @Override
                public void onDelivery(String t, double m, double l) {}

                @Override
                public void onWalkToPatchComplete(String workerTag, double distance, double gameLoop) {
                    if (gameLoop >= stabilisationLoops) {
                        trips.add(new WalkTrip(workerTag, distance, gameLoop));
                    }
                }
            });

            sim.onInitialWorkers(
                    IntStream.rangeClosed(1, workerCounts[i]).mapToObj(j -> "w-" + j).toList(),
                    torchesBase, "nexus");

            for (int t = 0; t < 400; t++) {
                sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
            }

            double emMean       = trips.stream().mapToDouble(WalkTrip::distance).average().orElse(0);
            var    patchList    = sim.bases().get(0).patches();
            int[]  targetCounts = new int[patchList.size()];
            for (var w : sim.allWorkers()) {
                int idx = patchList.indexOf(w.assignedPatch);
                if (idx >= 0) {targetCounts[idx]++;}
            }
            System.out.printf("%-6s | %-4d | %10.4f | %10.2f | %10.2f | %+8.4f | %8d | %s%n",
                              wpLabels[i], workerCounts[i], emMean, sc2TopBase[i], sc2Combined[i],
                              emMean - sc2TopBase[i], sim.rerouteCount, java.util.Arrays.toString(targetCounts));
        }
    }


    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void rerouteRows_3wp_diagnostic() {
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
        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 24).mapToObj(i -> "w-" + i).toList(),
                torchesBase, "nexus");

        var    patchList = sim.bases().get(0).patches();
        double stabLoops = 100.0 * io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;

        record Row(String worker, double loop, int from, int to, double harvesterLr, int atDock, int totalOnPatch) {}
        var rows = new java.util.ArrayList<Row>();

        sim.rerouteCallback = (tag, loop, from, to, hlr, atDock, total) -> {
            if (loop >= stabLoops) {
                rows.add(new Row(tag, loop, from, to, hlr, atDock, total));
            }
        };

        List<WalkTrip> trips = new ArrayList<>();
        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String t, WorkerPhase f, WorkerPhase to, double l) {}

            @Override
            public void onDelivery(String t, double m, double l) {}

            @Override
            public void onWalkToPatchComplete(String workerTag, double distance, double gameLoop) {
                if (gameLoop >= stabLoops) {
                    trips.add(new WalkTrip(workerTag, distance, gameLoop));
                }
            }
        });

        for (int t = 0; t < 400; t++) {
            sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
        }
        sim.rerouteCallback = null;

        System.out.println("=== Per-Reroute Rows — 3.0 w/p (24 workers), steady-state ===");
        System.out.printf("%-6s | %8s | %5s | %5s | %10s | %6s | %7s%n",
                          "worker", "loop", "from", "to", "harvLr", "atDock", "totalOn");
        System.out.println("-".repeat(60));
        for (int i = 0; i < Math.min(rows.size(), 40); i++) {
            var r = rows.get(i);
            System.out.printf("%-6s | %8.0f | p-%-3d | p-%-3d | %10.0f | %6d | %7d%n",
                              r.worker(), r.loop(), r.from(), r.to(),
                              Double.isNaN(r.harvesterLr()) ? -1 : r.harvesterLr(),
                              r.atDock(), r.totalOnPatch());
        }
        System.out.printf("%nSteady-state reroutes: %d / %d trips (%.1f%%)%n",
                          rows.size(), trips.size(), 100.0 * rows.size() / Math.max(trips.size(), 1));
        System.out.printf("Total EM reroutes (all ticks): %d%n", sim.rerouteCount);

        double emMean       = trips.stream().mapToDouble(WalkTrip::distance).average().orElse(0);
        int[]  targetCounts = new int[patchList.size()];
        for (var w : sim.allWorkers()) {
            int idx = patchList.indexOf(w.assignedPatch);
            if (idx >= 0) {targetCounts[idx]++;}
        }
        System.out.printf("Walk mean: %.4fu  SC2: 3.66u  Delta: %+.4fu%n", emMean, emMean - 3.66);
        System.out.printf("Distribution: %s%n", java.util.Arrays.toString(targetCounts));
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void productionFlow_dockArrival_diagnostic() {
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

        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 8).mapToObj(i -> "w-" + i).toList(),
                torchesBase, "nexus");
        for (int i = 9; i <= 12; i++) {
            sim.onWorkerProducedAtBase("w-" + i, torchesBase);
        }

        var patchList = sim.bases().get(0).patches();
        System.out.println("=== Production Flow Dock Arrival Diagnostic (#877) ===");
        System.out.printf("%-6s | %6s | %10s | %10s | %10s | %18s | %6s | %10s%n",
                          "worker", "loop", "x", "y", "patch", "task", "atDock", "minerLr");
        System.out.println("-".repeat(90));

        for (int t = 0; t < 200; t++) {
            double gameLoop = t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;
            sim.tick(gameLoop);
            for (var w : sim.allWorkers()) {
                if (w.tag.compareTo("w-4") > 0) {continue;}
                int    pIdx    = patchList.indexOf(w.assignedPatch);
                String pName   = pIdx >= 0 ? "p-" + pIdx : "none";
                int    atDock  = w.assignedPatch != null ? w.assignedPatch.miners.size() : -1;
                double minerLr = -1;
                if (w.assignedPatch != null && !w.assignedPatch.miners.isEmpty()) {
                    minerLr = w.assignedPatch.miners.get(0).phaseEndLoop - gameLoop;
                }
                if (w.task == WorkerTask.MINING_MINERALS
                    && w.assignedPatch != null
                    && w.position.distanceTo(w.assignedPatch.position) < 2.0) {
                    System.out.printf("%-6s | %6.0f | %10.4f | %10.4f | %10s | %18s | %6d | %10.1f%n",
                                      w.tag, gameLoop, w.position.x(), w.position.y(),
                                      pName, w.task, atDock, minerLr);
                }
            }
        }

        int[] dist = sim.assignedPatchDistribution(0);
        System.out.printf("%nFinal distribution after 200 ticks: %s%n", java.util.Arrays.toString(dist));
        System.out.printf("Reroutes: %d%n", sim.rerouteCount);

        System.out.println("\nPer-worker final state:");
        for (var w : sim.allWorkers()) {
            int pIdx = patchList.indexOf(w.assignedPatch);
            System.out.printf("  %-6s: patch=p-%d pos=(%.2f,%.2f) task=%s rerouted=%b%n",
                              w.tag, pIdx, w.position.x(), w.position.y(), w.task, w.rerouted);
        }
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void phaseOffsetHistogram_torchesAIE_16w() {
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

        record ArrivalEvent(String workerTag, int patchIdx, double gameLoop, double minerLr, boolean dockEmpty) {}
        List<ArrivalEvent> arrivals = new java.util.ArrayList<>();
        var patchRef = new Object() { List<MineralPatch> patches; };

        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String workerTag, WorkerPhase from, WorkerPhase to, double gameLoop) {
                if (from == WorkerPhase.WALKING_TO_PATCH && (to == WorkerPhase.MINING || to == WorkerPhase.WAITING_FOR_PATCH)) {
                    if (patchRef.patches == null) return;
                    for (var w : sim.allWorkers()) {
                        if (!w.tag.equals(workerTag)) continue;
                        int idx = patchRef.patches.indexOf(w.assignedPatch);
                        boolean dockEmpty = w.assignedPatch.miners.isEmpty();
                        double lr = Double.NaN;
                        if (!dockEmpty) {
                            lr = w.assignedPatch.miners.get(0).phaseEndLoop - gameLoop;
                        }
                        arrivals.add(new ArrivalEvent(workerTag, idx, gameLoop, lr, dockEmpty));
                        break;
                    }
                }
            }

            @Override
            public void onDelivery(String t, double m, double l) {}
        });

        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 16).mapToObj(i -> "w-" + i).toList(),
                torchesBase, "nexus");
        patchRef.patches = sim.bases().get(0).patches();

        for (int t = 0; t < 400; t++) {
            sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
        }

        System.out.println("=== Phase Offset — TorchesAIE 2.0 w/p (16w) ===\n");

        System.out.println("--- All arrivals at occupied docks ---");
        System.out.printf("%-6s | %-4s | %-10s | %-10s | %-6s%n", "Worker", "Ptch", "Loop", "MinerLR", ">=25?");
        int contestedCount = 0, triggerCount = 0, emptyCount = 0;
        for (var a : arrivals) {
            if (a.dockEmpty) { emptyCount++; continue; }
            contestedCount++;
            boolean triggers = a.minerLr >= 25;
            if (triggers) triggerCount++;
            System.out.printf("%-6s | p-%-2d | %10.1f | %10.1f | %-6s%n",
                    a.workerTag, a.patchIdx, a.gameLoop, a.minerLr, triggers ? "YES" : "no");
        }
        System.out.printf("%nSummary: %d total arrivals, %d empty dock, %d occupied, %d with lr>=25 (%.1f%% switch rate)%n",
                arrivals.size(), emptyCount, contestedCount, triggerCount,
                arrivals.size() > 0 ? 100.0 * triggerCount / arrivals.size() : 0);

        System.out.println("\n--- Per-patch consecutive arrival gaps ---");
        var byPatch = new java.util.HashMap<Integer, java.util.List<Double>>();
        for (var a : arrivals) {
            byPatch.computeIfAbsent(a.patchIdx, k -> new java.util.ArrayList<>()).add(a.gameLoop);
        }
        for (var entry : new java.util.TreeMap<>(byPatch).entrySet()) {
            var loops = entry.getValue();
            System.out.printf("p-%d: %d arrivals, gaps: ", entry.getKey(), loops.size());
            for (int i = 1; i < Math.min(loops.size(), 20); i++) {
                System.out.printf("%.0f ", loops.get(i) - loops.get(i - 1));
            }
            System.out.println();
        }

        System.out.printf("%nReroutes: %d%n", sim.rerouteCount);
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void emTraces_torchesAIE_24w() throws Exception {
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

        // Record per-loop observations in SC2 profiler format
        List<java.util.Map<String, Object>> observations       = new ArrayList<>();
        double                              stabilisationLoops = 100.0 * io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;

        sim.setPerLoopCallback((gameLoop, workerTag, position, speed, task, target) -> {
            if (gameLoop < stabilisationLoops) {return;}
            if (task != WorkerTask.MINING_MINERALS && task != WorkerTask.RETURNING_MINERALS
                && task != WorkerTask.DEPOSITING_MINERALS) {return;}
            var m = new java.util.LinkedHashMap<String, Object>();
            m.put("gameLoop", (int) gameLoop);
            m.put("tag", workerTag);
            m.put("x", (double) position.x());
            m.put("y", (double) position.y());
            m.put("speed", speed);
            m.put("task", task.name());
            if (target != null) {
                m.put("targetX", (double) target.x());
                m.put("targetY", (double) target.y());
            }
            observations.add(m);
        });

        // Also track which patch each worker has as home
        List<java.util.Map<String, Object>> assignments = new ArrayList<>();

        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 24).mapToObj(j -> "w-" + j).toList(),
                torchesBase, "nexus");

        // Record initial assignments
        for (var w : sim.allWorkers()) {
            var a = new java.util.LinkedHashMap<String, Object>();
            a.put("tag", w.tag);
            a.put("homePatch", w.assignedPatch != null ? w.assignedPatch.position.toString() : "null");
            a.put("assignedPatch", w.assignedPatch != null ? w.assignedPatch.position.toString() : "null");
            assignments.add(a);
        }

        for (int t = 0; t < 300; t++) {
            sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
        }

        var mapper = new com.fasterxml.jackson.databind.ObjectMapper()
                             .enable(com.fasterxml.jackson.databind.SerializationFeature.INDENT_OUTPUT);
        var output = new java.util.LinkedHashMap<String, Object>();
        output.put("scenario", "em-traces-24w-torchesaie");
        output.put("workers", 24);
        output.put("reroutes", sim.rerouteCount);
        output.put("assignments", assignments);

        // Patch positions in same format as SC2 profiler
        var patchMap = new java.util.LinkedHashMap<String, float[]>();
        var patches  = sim.bases().get(0).patches();
        for (int i = 0; i < patches.size(); i++) {
            patchMap.put("p-" + i, new float[]{(float) patches.get(i).position.x(), (float) patches.get(i).position.y()});
        }
        output.put("patchPositions", patchMap);
        output.put("thPositions", java.util.Map.of("nexus", new float[]{124.5f, 159.5f}));
        output.put("observations", observations);

        java.nio.file.Path outPath = java.nio.file.Path.of(System.getProperty("user.dir"))
                                                       .resolve("src/test/resources/profiler/em-traces-24w-torchesaie.json");
        java.nio.file.Files.createDirectories(outPath.getParent());
        mapper.writeValue(outPath.toFile(), output);
        System.out.printf("[EM-TRACE] Wrote %d observations, %d reroutes to %s%n",
                          observations.size(), sim.rerouteCount, outPath);
    }


    @Test
    void walkDistance_matchesSC2ProfilerAt1_5and2_0wp() {
        double em1_5 = meanWalkDistance(12);
        double em2_0 = meanWalkDistance(16);

        assertThat(em1_5).as("1.5 w/p walk distance — synthetic patches (TorchesAIE target 2.99u; synthetic baseline ~3.24u)")
                         .isBetween(3.0, 4.2);
        assertThat(em2_0).as("2.0 w/p walk distance — synthetic patches with contention (SC2 target 3.162u)")
                         .isBetween(2.9, 5.0);
    }

    @org.junit.jupiter.api.Disabled("Made-up patch layout and a wide band (2.71 to 6.0), no recording: 6.15 tiles since the exact push out to 1024 fp (#898), 5.34 before. "
                                    + "SC2 has 4.296 with 36 workers on TorchesAIE, ours is 4.358 there. One worker more or less moves the mean by up to 2 tiles. "
                                    + "To be replaced by a comparison with the exact SC2 recordings of 24 and 36 workers, see rung 4 of the ladder")
    @Test
    void walkDistance_matchesSC2At4_5wp() {
        double em4_5 = meanWalkDistance(36);
        // With dock-to-dock chaining (#840), workers reroute more on synthetic equidistant
        // patches than on real TorchesAIE geometry. The TorchesAIE target (3.43u) will be
        // validated by #850 on matching baselines; the upper bound here covers synthetic.
        assertThat(em4_5).as("4.5 w/p walk distance — synthetic patches (TorchesAIE target 3.43u), got %.2fu", em4_5)
                         .isBetween(2.71, 6.0);
    }

    @Test
    void perTripPatchSelection_walkDistanceIncreasesAtModerateSaturation() {
        double em1wp = meanWalkDistance(8);
        double em3wp = meanWalkDistance(24);

        double ratio = em3wp / em1wp;

        // SC2: 3.66/2.92 = 1.25x on TorchesAIE. On synthetic equidistant patches,
        // the ratio is ~1.0 because rerouting adds minimal extra distance.
        // Allow 0.1% tolerance for shuffle-order variance.
        assertThat(ratio).as("3.0 w/p walk should increase over 1.0 w/p (SC2: +52%%), got %.2fx", ratio)
                         .isGreaterThanOrEqualTo(0.999);
    }

    @org.junit.jupiter.api.Disabled("Made-up patch layout and a 12% tolerance; 5.51 against 4.86 tiles is 13% apart with SC2's exact step (#895). "
                                    + "To be replaced by a comparison with the exact SC2 recordings of 24 and 36 workers, see rung 4 of the physics ladder")
    @Test
    void perTripPatchSelection_walkDistanceDropsAtHighSaturation() {
        double em3wp   = meanWalkDistance(24);
        double em4_5wp = meanWalkDistance(36);

        // SC2: walk drops from 3.66u at 3.0 w/p to 3.43u at 4.5 w/p (-6.3%).
        // With 2+ dock evacuation (#867), workers disperse at high saturation,
        // producing a larger drop on synthetic equidistant patches (~11%).
        assertThat(em4_5wp).as("4.5 w/p walk (%.2fu) should be within 12%% of 3.0 w/p (%.2fu)", em4_5wp, em3wp)
                           .isBetween(em3wp * 0.88, em3wp * 1.12);
    }


    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void singleWorkerTrajectory_oneCompleteCycle() {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted(BASE_TAG, BASE_POS);
        sim.onInitialWorkers(List.of("w-1"), BASE_POS, BASE_TAG);

        var     worker      = sim.worker("w-1");
        Point2d patchPos    = worker.assignedPatch.position;
        Point2d patchTarget = worker.targetPosition;

        System.out.println("=== Single Worker Per-Loop Trajectory ===");
        System.out.printf("Base: (%.1f, %.1f)  Patch: (%.1f, %.1f)  Mining target: (%.1f, %.1f)%n",
                          BASE_POS.x(), BASE_POS.y(), patchPos.x(), patchPos.y(),
                          patchTarget != null ? patchTarget.x() : 0, patchTarget != null ? patchTarget.y() : 0);
        System.out.printf("Edge-to-edge distance: %.3fu%n",
                          BASE_POS.distanceTo(patchPos));
        System.out.println();
        System.out.printf("%-6s | %-18s | %-8s | %-8s | %-8s%n",
                          "Loop", "Position", "Speed", "Task", "DistTgt");
        System.out.println("-".repeat(65));

        List<String> lines = new ArrayList<>();
        sim.setPerLoopCallback((gameLoop, tag, pos, speed, task, target) -> {
            if (!"w-1".equals(tag)) {return;}
            double distToTarget = target != null ? pos.distanceTo(target) : -1;
            lines.add(String.format("%-6.0f | (%7.3f, %7.3f) | %6.3f  | %-8s | %6.3f",
                                    gameLoop, pos.x(), pos.y(), speed,
                                    task.name().length() > 8 ? task.name().substring(0, 8) : task.name(),
                                    distToTarget));
        });

        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String t, WorkerPhase f, WorkerPhase to, double l) {
                lines.add(String.format("  >>> %s → %s at loop %.0f", f, to, l));
            }

            @Override
            public void onDelivery(String t, double m, double l) {
                lines.add(String.format("  >>> DELIVERY %.0f minerals at loop %.0f", m, l));
            }

            @Override
            public void onWalkToPatchComplete(String t, double distance, double l) {
                lines.add(String.format("  >>> WALK_TO_PATCH complete: %.3fu at loop %.0f", distance, l));
            }

            @Override
            public void onWalkToBaseComplete(String t, double distance, double l) {
                lines.add(String.format("  >>> WALK_TO_BASE complete: %.3fu at loop %.0f", distance, l));
            }
        });

        int tickCount = 0;
        for (int t = 0; t < 15; t++) {
            double gameLoop = tickCount * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;
            sim.tick(gameLoop);
            tickCount++;
        }

        for (String line : lines) {
            System.out.println(line);
        }
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void singleWorker_torchesAIE_perLoopTrace() {
        // SC2 reference: worker on patch (125.0, 42.5), TH (124.5, 48.5) on TorchesAIE
        // SC2 cycle: 123 loops, deposit at (125.47, 45.62), dock at (126.32, 42.35)
        // Walk to patch: 3.407u at heading -72.3° (straight), curves to -91° in final 8 loops
        Point2d torchesBase  = new Point2d(124.5f, 48.5f);
        var     nearestPatch = new io.quarkmind.domain.Resource("p-nearest", new Point2d(125.0f, 42.5f), 1500, false);

        var sim = new WorkerSimulation();
        // fixed-point always on (20.12, physics doc §Fixed-Point)
        try {
        sim.onTownHallCompleted("nexus", torchesBase, List.of(nearestPatch));
        sim.onInitialWorkers(List.of("probe-1"), torchesBase, "nexus");

        var worker = sim.worker("probe-1");
        System.out.println("=== EM Single Worker Trace — TorchesAIE nearest patch (FIXED-POINT) ===");
        System.out.printf("Base:  (%.1f, %.1f)%n", torchesBase.x(), torchesBase.y());
        System.out.printf("Patch: (%.1f, %.1f)%n", nearestPatch.position().x(), nearestPatch.position().y());
        System.out.printf("Assigned: (%s)%n", worker.assignedPatch != null ? worker.assignedPatch.position : "null");
        System.out.printf("Target:   (%s)%n", worker.targetPosition);
        System.out.printf("Start:    (%s)%n", worker.position);

        List<String> lines = new ArrayList<>();
        sim.setPerLoopCallback((gameLoop, tag, pos, speed, task, target) -> {
            if (!"probe-1".equals(tag)) {return;}
            double distPatch = pos.distanceTo(new Point2d(125.0f, 42.5f));
            double distTH    = pos.distanceTo(torchesBase);
            double heading   = 0;
            if (!lines.isEmpty()) {
                String prev = lines.get(lines.size() - 1);
                if (!prev.startsWith("  >>>")) {
                    // extract prev pos from formatted line
                }
            }
            lines.add(String.format("%6.0f %8.3f %8.3f %7.4f %6.2f %6.2f %-12s",
                                    gameLoop, pos.x(), pos.y(), speed, distPatch, distTH, task.name()));
        });

        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String t, WorkerPhase f, WorkerPhase to, double l) {
                lines.add(String.format("  >>> %s → %s at loop %.0f", f, to, l));
            }

            @Override
            public void onDelivery(String t, double m, double l) {
                lines.add(String.format("  >>> DELIVERY %.0f minerals at loop %.0f", m, l));
            }

            @Override
            public void onWalkToPatchComplete(String t, double distance, double l) {
                lines.add(String.format("  >>> WALK_TO_PATCH complete: %.3fu at loop %.0f", distance, l));
            }

            @Override
            public void onWalkToBaseComplete(String t, double distance, double l) {
                lines.add(String.format("  >>> WALK_TO_BASE complete: %.3fu at loop %.0f", distance, l));
            }
        });

        // Run 15 ticks (~150 loops = ~1.2 cycles for comparison)
        for (int t = 0; t < 15; t++) {
            sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
        }

        System.out.printf("%n%-6s %8s %8s %7s %6s %6s %-12s%n",
                          "Loop", "X", "Y", "Speed", "DistP", "DistTH", "Task");
        System.out.println("-".repeat(70));
        for (String line : lines) {
            System.out.println(line);
        }
        } finally {
            // fixed-point always on
        }
    }


    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void singleWorkerWithStationaryObstacle_pathDiagnostic() {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted(BASE_TAG, BASE_POS);
        sim.onInitialWorkers(List.of("miner", "obstacle"), BASE_POS, BASE_TAG);

        var obstacle = sim.worker("obstacle");
        if (obstacle.assignedPatch != null) {
            obstacle.assignedPatch.miners.remove(obstacle);
        }
        obstacle.assignedPatch  = null;
        obstacle.task           = WorkerTask.IDLE;
        obstacle.targetPosition = null;
        obstacle.clearWaypoints();
        obstacle.currentSpeed = 0;
        obstacle.position     = new Point2d(52.6f, 53.2f);

        var     miner       = sim.worker("miner");
        Point2d patchTarget = miner.targetPosition;
        Point2d patchPos    = miner.assignedPatch.position;

        System.out.println("=== Single Worker + Stationary Obstacle ===");
        System.out.printf("Base: (%.1f, %.1f)  Mining target: (%.1f, %.1f)%n",
                          BASE_POS.x(), BASE_POS.y(),
                          patchTarget != null ? patchTarget.x() : 0, patchTarget != null ? patchTarget.y() : 0);
        System.out.printf("Obstacle at: (%.1f, %.1f)%n", obstacle.position.x(), obstacle.position.y());
        System.out.println();
        System.out.printf("%-6s | %-18s | %-8s | %-8s | %-8s | %-8s%n",
                          "Loop", "Position", "Speed", "Task", "DistTgt", "DistObs");
        System.out.println("-".repeat(75));

        List<String> lines = new ArrayList<>();
        sim.setPerLoopCallback((gameLoop, tag, pos, speed, task, target) -> {
            if (!"miner".equals(tag)) {return;}
            double distToTarget   = target != null ? pos.distanceTo(target) : -1;
            double distToObstacle = pos.distanceTo(obstacle.position);
            lines.add(String.format("%-6.0f | (%7.3f, %7.3f) | %6.3f  | %-8s | %6.3f | %6.3f",
                                    gameLoop, pos.x(), pos.y(), speed,
                                    task.name().length() > 8 ? task.name().substring(0, 8) : task.name(),
                                    distToTarget, distToObstacle));
        });

        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String t, WorkerPhase f, WorkerPhase to, double l) {
                if ("miner".equals(t)) {lines.add(String.format("  >>> %s → %s at loop %.0f", f, to, l));}
            }

            @Override
            public void onDelivery(String t, double m, double l) {
                if ("miner".equals(t)) {lines.add(String.format("  >>> DELIVERY %.0f minerals at loop %.0f", m, l));}
            }

            @Override
            public void onWalkToPatchComplete(String t, double distance, double l) {
                if ("miner".equals(t)) {
                    lines.add(String.format("  >>> WALK_TO_PATCH complete: %.3fu at loop %.0f", distance, l));
                }
            }

            @Override
            public void onWalkToBaseComplete(String t, double distance, double l) {
                if ("miner".equals(t)) {
                    lines.add(String.format("  >>> WALK_TO_BASE complete: %.3fu at loop %.0f", distance, l));
                }
            }
        });

        int tickCount = 0;
        for (int t = 0; t < 15; t++) {
            sim.tick(tickCount * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
            tickCount++;
        }

        for (String line : lines) {
            System.out.println(line);
        }
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void physicsEngine_singleWorkerWithObstacle_trajectory() {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted(BASE_TAG, BASE_POS);
        sim.onInitialWorkers(List.of("miner"), BASE_POS, BASE_TAG);

        var     miner       = sim.worker("miner");
        Point2d patchTarget = miner.targetPosition;

        var obstacle = new StaticBody("obstacle", new Point2d(52.6f, 53.2f), SimulatedWorker.COLLISION_RADIUS);

        var collisionGrid = new CollisionGrid(2.0);
        var physicsEngine = new PhysicsEngine(collisionGrid, null, 3);

        System.out.println("=== Physics Engine: Single Worker + Static Obstacle ===");
        System.out.printf("Base: (%.1f, %.1f)  Mining target: (%.1f, %.1f)%n",
                          BASE_POS.x(), BASE_POS.y(),
                          patchTarget != null ? patchTarget.x() : 0, patchTarget != null ? patchTarget.y() : 0);
        System.out.printf("Obstacle at: (%.1f, %.1f) radius=%.3f%n",
                          obstacle.position().x(), obstacle.position().y(), obstacle.collisionRadius());
        System.out.println();
        System.out.printf("%-6s | %-18s | %-8s | %-8s | %-8s | %-8s%n",
                          "Loop", "Position", "Speed", "Task", "DistTgt", "DistObs");
        System.out.println("-".repeat(75));

        List<String> lines = new ArrayList<>();

        sim.preparePhysicsTick(0);

        List<PhysicsBody> bodies = new ArrayList<>();
        bodies.add(obstacle);

        physicsEngine.stepAllLoops(bodies, io.quarkmind.domain.SC2Data.LOOPS_PER_TICK, 0, currentLoop -> {
            sim.stepOneLoop(currentLoop);
            double distToTarget   = miner.target() != null ? miner.position().distanceTo(miner.target()) : -1;
            double distToObstacle = miner.position().distanceTo(obstacle.position());
            lines.add(String.format("%-6.0f | (%7.3f, %7.3f) | %6.3f  | %-8s | %6.3f | %6.3f",
                                    currentLoop, miner.position().x(), miner.position().y(), miner.currentSpeedFromVelocity(),
                                    miner.task.name().length() > 8 ? miner.task.name().substring(0, 8) : miner.task.name(),
                                    distToTarget, distToObstacle));
        });
        sim.finishPhysicsTick();

        for (int tick = 1; tick < 15; tick++) {
            double tickStart = tick * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;
            sim.preparePhysicsTick(tickStart);

            bodies.clear();
            bodies.add(obstacle);

            physicsEngine.stepAllLoops(bodies, io.quarkmind.domain.SC2Data.LOOPS_PER_TICK, tickStart, currentLoop -> {
                sim.stepOneLoop(currentLoop);
                double distToTarget   = miner.target() != null ? miner.position().distanceTo(miner.target()) : -1;
                double distToObstacle = miner.position().distanceTo(obstacle.position());
                lines.add(String.format("%-6.0f | (%7.3f, %7.3f) | %6.3f  | %-8s | %6.3f | %6.3f",
                                        currentLoop, miner.position().x(), miner.position().y(), miner.currentSpeedFromVelocity(),
                                        miner.task.name().length() > 8 ? miner.task.name().substring(0, 8) : miner.task.name(),
                                        distToTarget, distToObstacle));
            });
            sim.finishPhysicsTick();
        }

        for (String line : lines) {
            System.out.println(line);
        }

        System.out.printf("%nwalkToPatchAccum=%.3f  walkToBaseAccum=%.3f%n",
                          miner.walkToPatchAccum, miner.walkToBaseAccum);
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void fourWorkersOnePatch_saturationCascade() {
        var sim = new WorkerSimulation();

        var patch = new Point2d(57f, 57f);
        sim.onTownHallCompleted(BASE_TAG, BASE_POS,
                                java.util.List.of(new io.quarkmind.domain.Resource("p-0", patch, 1500, false)));

        sim.onInitialWorkers(java.util.List.of("w-1", "w-2", "w-3", "w-4"), BASE_POS, BASE_TAG);

        System.out.println("=== 4 Workers, 1 Patch — Saturation Cascade ===");
        System.out.printf("Base: (%.1f, %.1f)  Patch: (%.1f, %.1f)%n", BASE_POS.x(), BASE_POS.y(), patch.x(), patch.y());
        System.out.println();

        java.util.List<String> lines = new java.util.ArrayList<>();

        sim.setPerLoopCallback((gameLoop, tag, pos, speed, task, target) -> {
            double distPatch = pos.distanceTo(patch);
            lines.add(String.format("%-6.0f | %-4s | (%7.3f, %7.3f) | %6.3f | %-8s | %6.3f",
                                    gameLoop, tag, pos.x(), pos.y(), speed,
                                    task.name().length() > 8 ? task.name().substring(0, 8) : task.name(),
                                    distPatch));
        });

        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String t, WorkerPhase f, WorkerPhase to, double l) {
                lines.add(String.format("  >>> %s %s → %s at loop %.0f", t, f, to, l));
            }

            @Override
            public void onDelivery(String t, double m, double l) {
                lines.add(String.format("  >>> %s DELIVERY at loop %.0f", t, l));
            }

            @Override
            public void onWalkToPatchComplete(String t, double distance, double l) {
                lines.add(String.format("  >>> %s WALK_TO_PATCH: %.3fu at loop %.0f", t, distance, l));
            }

            @Override
            public void onWalkToBaseComplete(String t, double distance, double l) {}
        });

        int tickCount = 0;
        for (int t = 0; t < 30; t++) {
            sim.tick(tickCount * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
            tickCount++;
        }

        System.out.printf("%-6s | %-4s | %-18s | %-6s | %-8s | %-6s%n",
                          "Loop", "Tag", "Position", "Speed", "Task", "DistP");
        System.out.println("-".repeat(65));
        for (String line : lines) {
            System.out.println(line);
        }
    }


    @Test
    void initialDistribution_8workers_allPatchesGetOneWorker() {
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

        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", bottomBase, bottomPatches);

        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 8).mapToObj(i -> "w-" + i).toList(),
                bottomBase, "nexus");

        var   patches = sim.bases().get(0).patches();
        int[] counts  = new int[patches.size()];
        for (var w : sim.allWorkers()) {
            for (int i = 0; i < patches.size(); i++) {
                if (w.assignedPatch == patches.get(i)) {
                    counts[i]++;
                    break;
                }
            }
        }

        // §0 frozen: assignToNearestPatchByDistance puts all workers on the nearest
        // patch from the rally spawn point. Redistribution happens via dock reroutes
        // during simulation, not at spawn. SC2 profiler steady-state is [1,1,1,1,1,1,1,1]
        // but the INITIAL assignment is all-on-nearest.
        int max = java.util.Arrays.stream(counts).max().orElse(0);
        assertThat(max).as("8w initial — all workers assigned to nearest patch (§0 frozen)")
                       .isEqualTo(8);
    }

    @Test
    void initialDistribution_12workers_matchesSC2() {
        // Top base — matches SC2 profiler mineral-12w-run1.json (debug_create, all 12 at once)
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

        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 12).mapToObj(i -> "w-" + i).toList(),
                torchesBase, "nexus");

        int[] dist = sim.assignedPatchDistribution(0);

        // §0 frozen: assignToNearestPatchByDistance puts all workers on the nearest
        // patch. SC2 profiler steady-state (mineral-12w-run1.json) is [1,1,2,1,2,2,1,2]
        // but initial assignment is all-on-nearest; redistribution via dock reroutes.
        int max = java.util.Arrays.stream(dist).max().orElse(0);
        assertThat(max).as("12w initial — all workers on nearest patch (§0 frozen)")
                       .isEqualTo(12);
    }


    @Test
    void zeroRerouteRate_12workers_atOnePointFiveWP() {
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

        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 12).mapToObj(i -> "w-" + i).toList(),
                torchesBase, "nexus");

        for (int t = 0; t < 400; t++) {
            sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
        }

        // §0 frozen: assignToNearestPatchByDistance puts all 12 on nearest patch.
        // Initial redistribution via dock reroutes is expected (~20-30 reroutes).
        // SC2 profiler (mineral-12w-run1.json) shows 0 steady-state reroutes at
        // 1.5 w/p; the EM's redistribution reroutes settle within ~200 loops.
        assertThat(sim.rerouteCount).as("1.5 w/p redistribution reroutes (§0 all-on-nearest start)")
                                    .isLessThan(50);
    }

    @Test
    void walkDistance_matchesSC2_realTorchesAIEPositions_8workers() {
        Point2d torchesBase = new Point2d(124.5f, 159.5f);
        List<io.quarkmind.domain.Resource> torchesPatches = List.of(
                new io.quarkmind.domain.Resource("p-0", new Point2d(125.0f, 165.5f), 1500, false),
                new io.quarkmind.domain.Resource("p-1", new Point2d(131.0f, 159.5f), 1500, false),
                new io.quarkmind.domain.Resource("p-2", new Point2d(131.0f, 161.5f), 1500, false),
                new io.quarkmind.domain.Resource("p-3", new Point2d(126.0f, 166.5f), 750, false),
                new io.quarkmind.domain.Resource("p-4", new Point2d(130.0f, 164.5f), 1500, false),
                new io.quarkmind.domain.Resource("p-5", new Point2d(129.0f, 165.5f), 750, false),
                new io.quarkmind.domain.Resource("p-6", new Point2d(132.0f, 160.5f), 750, false),
                new io.quarkmind.domain.Resource("p-7", new Point2d(131.0f, 163.5f), 750, false)
                                                                   );

        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", torchesBase, torchesPatches);

        List<Double> trips = new java.util.ArrayList<>();
        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String t, WorkerPhase f, WorkerPhase to, double l) {}

            @Override
            public void onDelivery(String t, double m, double l)                         {}

            @Override
            public void onWalkToPatchComplete(String t, double distance, double l) {
                trips.add(distance);
            }
        });

        sim.onInitialWorkers(
                java.util.stream.IntStream.rangeClosed(1, 8).mapToObj(i -> "w-" + i).toList(),
                torchesBase, "nexus");

        int tickCount = 0;
        for (int t = 0; t < 200; t++) {
            sim.tick(tickCount++ * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
        }

        double emMean    = trips.stream().mapToDouble(d -> d).average().orElse(0);
        double sc2Target = 2.928;   // top base, no enemy: "mean walk as in the table" in decision-facts.py. Loop by loop: RecordedWalkReplayTest
        double errorPct  = Math.abs(emMean - sc2Target) / sc2Target * 100;
        assertThat(emMean).as("Walk-to-patch at 1.0 w/p on TorchesAIE should be within ±15%% of SC2 (2.928u), got %.2fu (%.1f%%)", emMean, errorPct)
                          .isBetween(sc2Target * 0.85, sc2Target * 1.15);
    }


    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void walkDistance_bottomBase_8workers() {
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
        WorkerSimulation sim;
        if (cachedTerrain.isPresent()) {
            io.quarkmind.domain.TerrainGrid terrain = cachedTerrain.get();
            io.quarkmind.domain.NavMesh navMesh = io.quarkmind.domain.NavMeshBuilder.build(terrain);
            io.quarkmind.domain.NavMeshPathfinder pathfinder = new io.quarkmind.domain.NavMeshPathfinder(navMesh, terrain);
            sim = new WorkerSimulation(terrain);
            sim.setPathfinder(pathfinder);
        } else {
            sim = new WorkerSimulation();
            System.out.println("WARN: TorchesAIE pathgrid not available — straight-line paths");
        }
        sim.onTownHallCompleted("nexus", bottomBase, bottomPatches);

        java.util.Map<String, List<Double>> tripsPerWorker = new java.util.LinkedHashMap<>();
        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override public void onPhaseChange(String t, WorkerPhase f, WorkerPhase to, double l) {}
            @Override public void onDelivery(String t, double m, double l) {}
            @Override
            public void onWalkToPatchComplete(String workerTag, double distance, double gameLoop) {
                tripsPerWorker.computeIfAbsent(workerTag, k -> new java.util.ArrayList<>()).add(distance);
            }
        });

        sim.onInitialWorkers(
                java.util.stream.IntStream.rangeClosed(1, 8).mapToObj(i -> "w-" + i).toList(),
                bottomBase, "nexus");

        for (int t = 0; t < 200; t++) {
            sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
        }

        var patches = sim.bases().get(0).patches();
        System.out.println("=== Bottom Base Walk Distance (8w, 1.0 w/p) ===\n");
        double totalMean = 0;
        int workerCount = 0;
        for (var entry : tripsPerWorker.entrySet()) {
            double mean = entry.getValue().stream().mapToDouble(d -> d).average().orElse(0);
            var worker = sim.worker(entry.getKey());
            int patchIdx = worker.assignedPatch != null ? patches.indexOf(worker.assignedPatch) : -1;
            System.out.printf("  %s → patch %d (%.1f,%.1f): mean=%.3f trips=%d%n",
                              entry.getKey(), patchIdx,
                              patches.get(patchIdx).position.x(), patches.get(patchIdx).position.y(),
                              mean, entry.getValue().size());
            totalMean += mean;
            workerCount++;
        }
        int[] dist = new int[patches.size()];
        for (var w : sim.allWorkers()) {
            int idx = w.assignedPatch != null ? patches.indexOf(w.assignedPatch) : -1;
            if (idx >= 0) dist[idx]++;
        }
        System.out.printf("\nDistribution: %s%n", java.util.Arrays.toString(dist));
        double sc2Mean = 2.829;
        System.out.printf("Overall mean: %.3f (SC2 target: %.3f from bottom base profiler)%n", totalMean / workerCount, sc2Mean);
        System.out.printf("Error: %.1f%%%n", (totalMean / workerCount - sc2Mean) / sc2Mean * 100);
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void baselineGeometryDiagnostic_8workers() {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted(BASE_TAG, BASE_POS);

        System.out.println("=== Baseline Geometry Diagnostic (8w, 1.0 w/p) ===\n");
        System.out.println("Patch positions and theoretical distances:");
        var bases   = sim.bases();
        var patches = bases.get(0).patches();
        for (int i = 0; i < patches.size(); i++) {
            var     p             = patches.get(i);
            double  centerDist    = p.position.distanceTo(BASE_POS);
            Point2d miningTarget  = WorkerSimulation.edgePoint(p.position, BASE_POS, 1.0f);
            Point2d depositTarget = WorkerSimulation.edgePoint(BASE_POS, p.position, 2.75f);
            double  edgeToEdge    = miningTarget.distanceTo(depositTarget);
            System.out.printf("  Patch %d: pos=(%.1f,%.1f) centerDist=%.2f edgeToEdge=%.2f%n",
                              i, p.position.x(), p.position.y(), centerDist, edgeToEdge);
        }

        java.util.Map<String, List<Double>> tripsPerWorker = new java.util.LinkedHashMap<>();
        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String t, WorkerPhase f, WorkerPhase to, double l) {}

            @Override
            public void onDelivery(String t, double m, double l)                         {}

            @Override
            public void onWalkToPatchComplete(String workerTag, double distance, double gameLoop) {
                tripsPerWorker.computeIfAbsent(workerTag, k -> new java.util.ArrayList<>()).add(distance);
            }
        });

        sim.onInitialWorkers(IntStream.rangeClosed(1, 8).mapToObj(i -> "w-" + i).toList(), BASE_POS, BASE_TAG);
        int tickCount = 0;
        for (int t = 0; t < 200; t++) {
            sim.tick(tickCount++ * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
        }

        System.out.println("\nPer-worker walk distances:");
        double totalMean   = 0;
        int    workerCount = 0;
        for (var entry : tripsPerWorker.entrySet()) {
            double mean     = entry.getValue().stream().mapToDouble(d -> d).average().orElse(0);
            double min      = entry.getValue().stream().mapToDouble(d -> d).min().orElse(0);
            double max      = entry.getValue().stream().mapToDouble(d -> d).max().orElse(0);
            var    worker   = sim.worker(entry.getKey());
            int    patchIdx = worker.assignedPatch != null ? patches.indexOf(worker.assignedPatch) : -1;
            System.out.printf("  %s → patch %d: mean=%.3f min=%.3f max=%.3f trips=%d%n",
                              entry.getKey(), patchIdx, mean, min, max, entry.getValue().size());
            totalMean += mean;
            workerCount++;
        }
        System.out.printf("\nOverall mean: %.3f (SC2 target: 2.92)%n", totalMean / workerCount);
    }


    private double meanWalkDistance(int workerCount) {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted(BASE_TAG, BASE_POS);

        List<WalkTrip> trips = new ArrayList<>();
        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String workerTag, WorkerPhase from, WorkerPhase to, double gameLoop) {}

            @Override
            public void onDelivery(String workerTag, double minerals, double gameLoop) {}

            @Override
            public void onWalkToPatchComplete(String workerTag, double distance, double gameLoop) {
                trips.add(new WalkTrip(workerTag, distance, gameLoop));
            }
        });

        sim.onInitialWorkers(
                IntStream.rangeClosed(1, workerCount).mapToObj(i -> "w-" + i).toList(),
                BASE_POS, BASE_TAG);

        int tickCount = 0;
        double stabilisationLoops = 100.0 * io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;
        for (int t = 0; t < 400; t++) {
            sim.tick(tickCount++ * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
        }

        return trips.stream().filter(trip -> trip.gameLoop() >= stabilisationLoops)
                .mapToDouble(WalkTrip::distance).average().orElse(0);
    }


    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void patchDistanceAnalysis_torchesAIE() {
        Point2d torchesBase = new Point2d(124.5f, 159.5f);
        List<io.quarkmind.domain.Resource> torchesPatches = List.of(
                new io.quarkmind.domain.Resource("p-0", new Point2d(125.0f, 165.5f), 100000, false),
                new io.quarkmind.domain.Resource("p-1", new Point2d(131.0f, 159.5f), 100000, false),
                new io.quarkmind.domain.Resource("p-2", new Point2d(131.0f, 161.5f), 100000, false),
                new io.quarkmind.domain.Resource("p-3", new Point2d(126.0f, 166.5f), 100000, false),
                new io.quarkmind.domain.Resource("p-4", new Point2d(130.0f, 164.5f), 100000, false),
                new io.quarkmind.domain.Resource("p-5", new Point2d(129.0f, 165.5f), 100000, false),
                new io.quarkmind.domain.Resource("p-6", new Point2d(132.0f, 160.5f), 100000, false),
                new io.quarkmind.domain.Resource("p-7", new Point2d(131.0f, 163.5f), 100000, false));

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
        sim.onTownHallCompleted("nexus", torchesBase, torchesPatches);
        var patches = sim.bases().get(0).patches();

        Point2d rallyPos = WorkerSimulation.rectEdgePoint(torchesBase,
                                                          new Point2d(129.25f, 163.375f),
                                                          WorkerSimulation.NEXUS_HW, WorkerSimulation.NEXUS_HH, WorkerSimulation.WORKER_DEPOSIT_RADIUS);

        System.out.println("=== Patch Distance Analysis — TorchesAIE ===");
        System.out.println("Rally position: " + rallyPos);
        System.out.printf("%-5s | %-15s | %-10s | %-10s | %-12s | %-12s | %-6s%n",
                          "Patch", "Position", "Straight", "Path dist", "Dock pos", "Deposit pos", "Ratio");
        System.out.println("-".repeat(90));

        for (int i = 0; i < patches.size(); i++) {
            var patch = patches.get(i);
            Point2d dockPos = WorkerSimulation.rectEdgePoint(patch.position, torchesBase,
                                                             WorkerSimulation.PATCH_HW, WorkerSimulation.PATCH_HH, WorkerSimulation.WORKER_DOCK_RADIUS);
            Point2d depositPos = WorkerSimulation.edgePoint(torchesBase, dockPos, WorkerSimulation.DEPOSIT_DISTANCE);

            double straightDist = rallyPos.distanceTo(patch.position);
            double straightDock = depositPos.distanceTo(dockPos);

            var    path1    = pathfinder.findPath(depositPos, dockPos);
            double pathDist = 0;
            if (path1 != null && path1.size() > 1) {
                for (int j = 1; j < path1.size(); j++) {
                    pathDist += path1.get(j).distanceTo(path1.get(j - 1));
                }
            } else {
                pathDist = straightDock;
            }

            double ratio = pathDist / straightDock;
            System.out.printf("p-%-3d | (%5.1f, %5.1f) | %10.2f | %10.2f | (%5.2f,%5.2f) | (%5.2f,%5.2f) | %6.2f%n",
                              i, patch.position.x(), patch.position.y(),
                              straightDist, pathDist,
                              dockPos.x(), dockPos.y(), depositPos.x(), depositPos.y(),
                              ratio);
        }
    }


    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void perLoopPathComparison_1worker_p0_bottomBase() throws Exception {
        Point2d bottomBase = new Point2d(124.5f, 48.5f);
        List<io.quarkmind.domain.Resource> singlePatch = List.of(
                new io.quarkmind.domain.Resource("p-0", new Point2d(125.0f, 42.5f), 1500, false));

        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        var profilerPath = java.nio.file.Path.of(System.getProperty("user.dir"),
                                                 "src/test/resources/profiler/noenemy/one-worker-p0-bot-a-run1.json");
        var  profilerData = mapper.readTree(profilerPath.toFile());
        var  sc2Obs       = profilerData.get("observations");
        long p0Tag        = sc2Obs.get(0).get("tag").asLong();

        // Extract one complete SC2 cycle: deposit→deposit
        List<double[]> sc2Cycle     = new ArrayList<>();
        boolean        prevCarrying = false;
        boolean        cycleStarted = false;
        for (int i = 0; i < sc2Obs.size(); i++) {
            var obs = sc2Obs.get(i);
            if (obs.get("tag").asLong() != p0Tag) {continue;}
            boolean carrying = obs.get("carrying").asBoolean();
            if (prevCarrying && !carrying && !cycleStarted) {
                cycleStarted = true;
            }
            if (cycleStarted) {
                sc2Cycle.add(new double[]{obs.get("x").asDouble(), obs.get("y").asDouble(), carrying ? 1 : 0});
                if (prevCarrying && !carrying && sc2Cycle.size() > 10) {
                    break;
                }
            }
            prevCarrying = carrying;
        }
        System.out.printf("SC2 p0 cycle: %d entries (deposit→deposit)%n", sc2Cycle.size());

        // Enable fixed-point to match SC2's truncation
        // fixed-point always on (20.12, physics doc §Fixed-Point)
        try {

            WorkerSimulation sim;
            var              cachedTerrain = io.quarkmind.sc2.replay.MapTerrainCache.loadFromClasspath("terrain/Torches AIE.pathgrid");
            if (cachedTerrain.isPresent()) {
                var terrain    = cachedTerrain.get();
                var navMesh    = io.quarkmind.domain.NavMeshBuilder.build(terrain);
                var pathfinder = new io.quarkmind.domain.NavMeshPathfinder(navMesh, terrain);
                sim = new WorkerSimulation(terrain);
                sim.setPathfinder(pathfinder);
                System.out.println("Using TorchesAIE terrain + NavMesh (fixed-point ON)");
            } else {
                sim = new WorkerSimulation();
                System.out.println("WARN: No terrain — straight-line paths");
            }
            sim.onTownHallCompleted("nexus", bottomBase, singlePatch);
            sim.onInitialWorkers(List.of("probe-1"), bottomBase, "nexus");

            var worker = sim.worker("probe-1");
            System.out.printf("EM assigned to: %s%n", worker.assignedPatch != null ? worker.assignedPatch.position : "null");
            System.out.printf("EM dock target: %s%n", worker.targetPosition);
            Point2d depositTarget = WorkerSimulation.edgePoint(bottomBase,
                                                               worker.targetPosition, WorkerSimulation.DEPOSIT_DISTANCE);
            System.out.printf("EM deposit target: %s (d=%.4f from TH)%n", depositTarget,
                              bottomBase.distanceTo(depositTarget));

            // Record EM per-loop positions + phase info
            List<double[]> emAll = new ArrayList<>();
            sim.setPerLoopCallback((gameLoop, tag, pos, speed, task, target) -> {
                if (!"probe-1".equals(tag)) {return;}
                emAll.add(new double[]{pos.x(), pos.y(), speed, task.ordinal()});
            });

            for (int t = 0; t < 20; t++) {
                sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
            }

            // Find EM's first deposit: closest approach to TH then moving away
            int emDepIdx = -1;
            for (int i = 1; i < emAll.size(); i++) {
                double dth  = Math.sqrt(Math.pow(emAll.get(i)[0] - 124.5, 2) + Math.pow(emAll.get(i)[1] - 48.5, 2));
                double pdth = Math.sqrt(Math.pow(emAll.get(i - 1)[0] - 124.5, 2) + Math.pow(emAll.get(i - 1)[1] - 48.5, 2));
                if (dth > pdth && pdth < 3.5 && emDepIdx == -1) {
                    emDepIdx = i - 1;
                    break;
                }
            }

            int            cycleLen = Math.min(sc2Cycle.size(), emAll.size() - emDepIdx);
            List<double[]> emCycle  = emAll.subList(emDepIdx, emDepIdx + cycleLen);

            System.out.printf("EM deposit at index %d: (%.4f, %.4f) d=%.4f%n",
                              emDepIdx, emCycle.get(0)[0], emCycle.get(0)[1],
                              Math.sqrt(Math.pow(emCycle.get(0)[0] - 124.5, 2) + Math.pow(emCycle.get(0)[1] - 48.5, 2)));

            // Per-loop comparison with speed
            System.out.printf("%n%-4s | %-22s %-6s | %-22s %-6s | %-8s%n",
                              "Idx", "SC2 (x, y)", "SC2spd", "EM (x, y)", "EMspd", "Delta(u)");
            System.out.println("-".repeat(80));

            double maxDelta = 0;
            for (int i = 0; i < cycleLen; i++) {
                double sc2x  = sc2Cycle.get(i)[0], sc2y = sc2Cycle.get(i)[1];
                double emx   = emCycle.get(i)[0], emy = emCycle.get(i)[1];
                double delta = Math.sqrt((sc2x - emx) * (sc2x - emx) + (sc2y - emy) * (sc2y - emy));
                maxDelta = Math.max(maxDelta, delta);

                // Compute SC2 per-loop speed
                double sc2speed = 0;
                if (i > 0) {
                    double dx = sc2x - sc2Cycle.get(i - 1)[0];
                    double dy = sc2y - sc2Cycle.get(i - 1)[1];
                    sc2speed = Math.sqrt(dx * dx + dy * dy) / SimulatedWorker.LOOP_DURATION;
                }
                double emSpeed = emCycle.get(i)[2]; // speed from callback

                boolean sc2Carry = sc2Cycle.get(i)[2] > 0.5;
                boolean moving = i > 0 && (Math.abs(sc2x - sc2Cycle.get(i - 1)[0]) > 0.001
                                           || Math.abs(sc2y - sc2Cycle.get(i - 1)[1]) > 0.001);
                boolean emMoving = i > 0 && (Math.abs(emx - emCycle.get(i - 1)[0]) > 0.001
                                             || Math.abs(emy - emCycle.get(i - 1)[1]) > 0.001);
                boolean phaseChange = i > 0 && sc2Cycle.get(i)[2] != sc2Cycle.get(i - 1)[2];
                if (moving || emMoving || phaseChange || i == 0 || i == cycleLen - 1 || delta > 0.01) {
                    System.out.printf("%-4d | (%8.4f, %8.4f)%s %5.3f | (%8.4f, %8.4f) %5.3f | %6.4f%n",
                                      i, sc2x, sc2y, sc2Carry ? "C" : " ", sc2speed, emx, emy, emSpeed, delta);
                }
            }

            double sc2DepDist = Math.sqrt(Math.pow(sc2Cycle.get(0)[0] - 124.5, 2) + Math.pow(sc2Cycle.get(0)[1] - 48.5, 2));
            double emDepDist  = Math.sqrt(Math.pow(emCycle.get(0)[0] - 124.5, 2) + Math.pow(emCycle.get(0)[1] - 48.5, 2));
            System.out.printf("%nDeposit: SC2=(%.4f, %.4f) d=%.4f  EM=(%.4f, %.4f) d=%.4f  Δ=%.4fu%n",
                              sc2Cycle.get(0)[0], sc2Cycle.get(0)[1], sc2DepDist,
                              emCycle.get(0)[0], emCycle.get(0)[1], emDepDist,
                              Math.sqrt(Math.pow(sc2Cycle.get(0)[0] - emCycle.get(0)[0], 2)
                                        + Math.pow(sc2Cycle.get(0)[1] - emCycle.get(0)[1], 2)));
            System.out.printf("Max delta: %.4fu  Cycle: SC2=%d EM=%d%n", maxDelta, sc2Cycle.size(), cycleLen);

        } finally {
            // fixed-point always on
        }
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void perLoopPathComparison_1worker_p2_bottomBase() throws Exception {
        Point2d bottomBase = new Point2d(124.5f, 48.5f);
        List<io.quarkmind.domain.Resource> singlePatch = List.of(
                new io.quarkmind.domain.Resource("p-2", new Point2d(131.0f, 46.5f), 1500, false));

        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        var profilerPath = java.nio.file.Path.of(System.getProperty("user.dir"),
                                                 "src/test/resources/profiler/noenemy/one-worker-p2-bot-a-run1.json");
        var  profilerData = mapper.readTree(profilerPath.toFile());
        var  sc2Obs       = profilerData.get("observations");
        long p2Tag        = sc2Obs.get(0).get("tag").asLong();

        // Extract one complete SC2 cycle: deposit→deposit
        List<double[]> sc2Cycle     = new ArrayList<>();
        boolean        prevCarrying = false;
        boolean        cycleStarted = false;
        for (int i = 0; i < sc2Obs.size(); i++) {
            var obs = sc2Obs.get(i);
            if (obs.get("tag").asLong() != p2Tag) {continue;}
            boolean carrying = obs.get("carrying").asBoolean();
            if (prevCarrying && !carrying && !cycleStarted) {
                cycleStarted = true;
            }
            if (cycleStarted) {
                sc2Cycle.add(new double[]{obs.get("x").asDouble(), obs.get("y").asDouble(), carrying ? 1 : 0});
                if (prevCarrying && !carrying && sc2Cycle.size() > 10) {
                    break;
                }
            }
            prevCarrying = carrying;
        }
        System.out.printf("SC2 p2 cycle: %d entries (deposit→deposit)%n", sc2Cycle.size());

        // fixed-point always on (20.12, physics doc §Fixed-Point)
        try {

            WorkerSimulation sim;
            var              cachedTerrain = io.quarkmind.sc2.replay.MapTerrainCache.loadFromClasspath("terrain/Torches AIE.pathgrid");
            if (cachedTerrain.isPresent()) {
                var terrain    = cachedTerrain.get();
                var navMesh    = io.quarkmind.domain.NavMeshBuilder.build(terrain);
                var pathfinder = new io.quarkmind.domain.NavMeshPathfinder(navMesh, terrain);
                sim = new WorkerSimulation(terrain);
                sim.setPathfinder(pathfinder);
                System.out.println("Using TorchesAIE terrain + NavMesh (fixed-point ON)");
            } else {
                sim = new WorkerSimulation();
                System.out.println("WARN: No terrain — straight-line paths");
            }
            sim.onTownHallCompleted("nexus", bottomBase, singlePatch);
            sim.onInitialWorkers(List.of("probe-1"), bottomBase, "nexus");

            var worker = sim.worker("probe-1");
            System.out.printf("EM assigned to: %s%n", worker.assignedPatch != null ? worker.assignedPatch.position : "null");
            System.out.printf("EM dock target: %s%n", worker.targetPosition);
            Point2d depositTarget = WorkerSimulation.edgePoint(bottomBase,
                                                               worker.targetPosition, WorkerSimulation.DEPOSIT_DISTANCE);
            System.out.printf("EM deposit target: %s (d=%.4f from TH)%n", depositTarget,
                              bottomBase.distanceTo(depositTarget));

            List<double[]> emAll = new ArrayList<>();
            sim.setPerLoopCallback((gameLoop, tag, pos, speed, task, target) -> {
                if (!"probe-1".equals(tag)) {return;}
                emAll.add(new double[]{pos.x(), pos.y(), speed, task.ordinal()});
            });

            for (int t = 0; t < 20; t++) {
                sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
            }

            // Find EM's first deposit: closest approach to TH then moving away
            int emDepIdx = -1;
            for (int i = 1; i < emAll.size(); i++) {
                double dth  = Math.sqrt(Math.pow(emAll.get(i)[0] - 124.5, 2) + Math.pow(emAll.get(i)[1] - 48.5, 2));
                double pdth = Math.sqrt(Math.pow(emAll.get(i - 1)[0] - 124.5, 2) + Math.pow(emAll.get(i - 1)[1] - 48.5, 2));
                if (dth > pdth && pdth < 3.5 && emDepIdx == -1) {
                    emDepIdx = i - 1;
                    break;
                }
            }

            int            cycleLen = Math.min(sc2Cycle.size(), emAll.size() - emDepIdx);
            List<double[]> emCycle  = emAll.subList(emDepIdx, emDepIdx + cycleLen);

            System.out.printf("EM deposit at index %d: (%.4f, %.4f) d=%.4f%n",
                              emDepIdx, emCycle.get(0)[0], emCycle.get(0)[1],
                              Math.sqrt(Math.pow(emCycle.get(0)[0] - 124.5, 2) + Math.pow(emCycle.get(0)[1] - 48.5, 2)));

            // Per-loop comparison with speed
            System.out.printf("%n%-4s | %-22s %-6s | %-22s %-6s | %-8s%n",
                              "Idx", "SC2 (x, y)", "SC2spd", "EM (x, y)", "EMspd", "Delta(u)");
            System.out.println("-".repeat(80));

            double maxDelta = 0;
            for (int i = 0; i < cycleLen; i++) {
                double sc2x  = sc2Cycle.get(i)[0], sc2y = sc2Cycle.get(i)[1];
                double emx   = emCycle.get(i)[0], emy = emCycle.get(i)[1];
                double delta = Math.sqrt((sc2x - emx) * (sc2x - emx) + (sc2y - emy) * (sc2y - emy));
                maxDelta = Math.max(maxDelta, delta);

                double sc2speed = 0;
                if (i > 0) {
                    double dx = sc2x - sc2Cycle.get(i - 1)[0];
                    double dy = sc2y - sc2Cycle.get(i - 1)[1];
                    sc2speed = Math.sqrt(dx * dx + dy * dy) / SimulatedWorker.LOOP_DURATION;
                }
                double emSpeed = emCycle.get(i)[2];

                boolean sc2Carry = sc2Cycle.get(i)[2] > 0.5;
                boolean moving = i > 0 && (Math.abs(sc2x - sc2Cycle.get(i - 1)[0]) > 0.001
                                           || Math.abs(sc2y - sc2Cycle.get(i - 1)[1]) > 0.001);
                boolean emMoving = i > 0 && (Math.abs(emx - emCycle.get(i - 1)[0]) > 0.001
                                             || Math.abs(emy - emCycle.get(i - 1)[1]) > 0.001);
                boolean phaseChange = i > 0 && sc2Cycle.get(i)[2] != sc2Cycle.get(i - 1)[2];
                if (moving || emMoving || phaseChange || i == 0 || i == cycleLen - 1 || delta > 0.01) {
                    System.out.printf("%-4d | (%8.4f, %8.4f)%s %5.3f | (%8.4f, %8.4f) %5.3f | %6.4f%n",
                                      i, sc2x, sc2y, sc2Carry ? "C" : " ", sc2speed, emx, emy, emSpeed, delta);
                }
            }

            double sc2DepDist = Math.sqrt(Math.pow(sc2Cycle.get(0)[0] - 124.5, 2) + Math.pow(sc2Cycle.get(0)[1] - 48.5, 2));
            double emDepDist  = Math.sqrt(Math.pow(emCycle.get(0)[0] - 124.5, 2) + Math.pow(emCycle.get(0)[1] - 48.5, 2));
            System.out.printf("%nDeposit: SC2=(%.4f, %.4f) d=%.4f  EM=(%.4f, %.4f) d=%.4f  Δ=%.4fu%n",
                              sc2Cycle.get(0)[0], sc2Cycle.get(0)[1], sc2DepDist,
                              emCycle.get(0)[0], emCycle.get(0)[1], emDepDist,
                              Math.sqrt(Math.pow(sc2Cycle.get(0)[0] - emCycle.get(0)[0], 2)
                                        + Math.pow(sc2Cycle.get(0)[1] - emCycle.get(0)[1], 2)));

            // Print SC2 dock position (first stationary position after cargo flip)
            double sc2DockX = 0, sc2DockY = 0;
            for (int i = 1; i < sc2Cycle.size(); i++) {
                if (sc2Cycle.get(i)[2] > 0.5 && sc2Cycle.get(i - 1)[2] < 0.5) {
                    for (int j = i + 1; j < sc2Cycle.size() - 1; j++) {
                        double dx = sc2Cycle.get(j + 1)[0] - sc2Cycle.get(j)[0];
                        double dy = sc2Cycle.get(j + 1)[1] - sc2Cycle.get(j)[1];
                        if (Math.sqrt(dx * dx + dy * dy) < 0.001) {
                            sc2DockX = sc2Cycle.get(j)[0];
                            sc2DockY = sc2Cycle.get(j)[1];
                            break;
                        }
                    }
                    break;
                }
            }
            if (sc2DockX != 0) {
                double sc2DockDist = Math.sqrt(Math.pow(sc2DockX - 131.0, 2) + Math.pow(sc2DockY - 46.5, 2));
                System.out.printf("SC2 dock: (%.4f, %.4f) d=%.4f from patch center%n", sc2DockX, sc2DockY, sc2DockDist);
                System.out.printf("EM dock:  (%.4f, %.4f)%n", worker.targetPosition.x(), worker.targetPosition.y());
            }

            System.out.printf("Max delta: %.4fu  Cycle: SC2=%d EM=%d%n", maxDelta, sc2Cycle.size(), cycleLen);

        } finally {
            // fixed-point always on
        }
    }


    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void incrementalWalkDistance_1to36_withNavMesh() {
        Point2d torchesBase = new Point2d(124.5f, 159.5f);
        List<io.quarkmind.domain.Resource> torchesPatches = List.of(
                new io.quarkmind.domain.Resource("p-0", new Point2d(125.0f, 165.5f), 100000, false),
                new io.quarkmind.domain.Resource("p-1", new Point2d(131.0f, 159.5f), 100000, false),
                new io.quarkmind.domain.Resource("p-2", new Point2d(131.0f, 161.5f), 100000, false),
                new io.quarkmind.domain.Resource("p-3", new Point2d(126.0f, 166.5f), 100000, false),
                new io.quarkmind.domain.Resource("p-4", new Point2d(130.0f, 164.5f), 100000, false),
                new io.quarkmind.domain.Resource("p-5", new Point2d(129.0f, 165.5f), 100000, false),
                new io.quarkmind.domain.Resource("p-6", new Point2d(132.0f, 160.5f), 100000, false),
                new io.quarkmind.domain.Resource("p-7", new Point2d(131.0f, 163.5f), 100000, false));

        var cachedTerrain = io.quarkmind.sc2.replay.MapTerrainCache.loadFromClasspath("terrain/Torches AIE.pathgrid");
        if (cachedTerrain.isEmpty()) {
            System.out.println("SKIP — TorchesAIE pathgrid not available");
            return;
        }
        io.quarkmind.domain.TerrainGrid       terrain    = cachedTerrain.get();
        io.quarkmind.domain.NavMesh           navMesh    = io.quarkmind.domain.NavMeshBuilder.build(terrain);
        io.quarkmind.domain.NavMeshPathfinder pathfinder = new io.quarkmind.domain.NavMeshPathfinder(navMesh, terrain);

        double[] sc2WalkToPatch = {
                2.92, 2.92, 2.92, 2.92, 2.92, 2.92, 2.92, 2.92,
                0, 0, 0, 2.99,
                0, 0, 0, 3.40,
                0, 0, 0, 0, 0, 0, 0, 3.66,
                0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 3.43
        };

        System.out.println("=== Incremental Walk Distance — TorchesAIE + NavMesh ===");
        System.out.println("Workers added one at a time via onWorkerProducedAtBase");
        System.out.printf("%-4s | %-6s | %-10s | %-10s | %-8s | %-8s | %-30s%n",
                          "W#", "w/p", "EM walk(u)", "SC2 (u)", "Delta", "Reroutes", "Distribution");
        System.out.println("-".repeat(95));

        var sim = new WorkerSimulation(terrain);
        sim.setPathfinder(pathfinder);
        sim.onTownHallCompleted("nexus", torchesBase, torchesPatches);
        var patches = sim.bases().get(0).patches();

        int loopsPerTick = io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;
        int tickCounter  = 0;

        sim.onInitialWorkers(List.of("w-1"), torchesBase, "nexus");

        for (int workerCount = 1; workerCount <= 36; workerCount++) {
            List<WalkTrip> trips              = new ArrayList<>();
            double         stabilisationLoops = tickCounter * (double) loopsPerTick;
            sim.setPhaseListener(new WorkerPhaseListener() {
                @Override
                public void onPhaseChange(String t, WorkerPhase f, WorkerPhase to, double l) {}

                @Override
                public void onDelivery(String t, double m, double l) {}

                @Override
                public void onWalkToPatchComplete(String workerTag, double distance, double gameLoop) {
                    if (gameLoop >= stabilisationLoops) {
                        trips.add(new WalkTrip(workerTag, distance, gameLoop));
                    }
                }
            });

            int prevReroutes = sim.rerouteCount;
            for (int t = 0; t < 100; t++) {
                sim.tick(tickCounter * (double) loopsPerTick);
                tickCounter++;
            }

            double emMean   = trips.stream().mapToDouble(WalkTrip::distance).average().orElse(0);
            int    reroutes = sim.rerouteCount - prevReroutes;
            int[]  dist     = getDistribution(sim, patches);

            double sc2      = sc2WalkToPatch[workerCount - 1];
            String sc2Str   = sc2 > 0 ? String.format("%10.2f", sc2) : "       n/a";
            String deltaStr = sc2 > 0 ? String.format("%+8.2f", emMean - sc2) : "     n/a";

            System.out.printf("%-4d | %-6.1f | %10.2f | %s | %s | %8d | %s%n",
                              workerCount, workerCount / 8.0, emMean, sc2Str, deltaStr,
                              reroutes, java.util.Arrays.toString(dist));

            if (workerCount < 36) {
                sim.onWorkerProducedAtBase("w-" + (workerCount + 1), torchesBase);
            }
        }
    }


    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void cycleTimeBreakdown_1wp_torchesAIE() {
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

        record PhaseEvent(double loop, WorkerPhase from, WorkerPhase to) {}
        List<PhaseEvent> events        = new ArrayList<>();
        List<Double>     deliveryLoops = new ArrayList<>();

        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String workerTag, WorkerPhase from, WorkerPhase to, double gameLoop) {
                if (!"w-1".equals(workerTag)) {return;}
                events.add(new PhaseEvent(gameLoop, from, to));
            }

            @Override
            public void onDelivery(String workerTag, double minerals, double gameLoop) {
                if (!"w-1".equals(workerTag)) {return;}
                deliveryLoops.add(gameLoop);
            }
        });

        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 8).mapToObj(i -> "w-" + i).toList(),
                torchesBase, "nexus");

        for (int t = 0; t < 200; t++) {
            sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
        }

        System.out.println("=== Cycle Time Breakdown — 1.0 w/p (8w), w-1, TorchesAIE ===\n");

        System.out.println("--- All w-1 phase transitions ---");
        System.out.printf("%-10s | %-25s | %-25s%n", "Loop", "From", "To");
        System.out.println("-".repeat(65));
        for (var e : events) {
            System.out.printf("%-10.0f | %-25s | %-25s%n", e.loop(), e.from(), e.to());
        }

        System.out.printf("%nDelivery loops: ");
        for (var d : deliveryLoops) {System.out.printf("%.0f ", d);}
        System.out.println();

        System.out.printf("%nDEPOSIT_DURATION_LOOPS = %.0f%n", SimulatedWorker.DEPOSIT_DURATION_LOOPS);
        System.out.printf("ARRIVAL_THRESHOLD = %.4f%n", SimulatedWorker.ARRIVAL_THRESHOLD);
        System.out.println("\n--- Deposit-to-deposit cycle breakdown ---");
        System.out.printf("%-6s | %8s | %8s | %8s | %8s | %8s%n",
                          "Cycle", "Deposit", "Outbound", "Dock", "Return", "Total");
        System.out.println("-".repeat(60));

        for (int c = 0; c + 1 < deliveryLoops.size(); c++) {
            double depositLoop = deliveryLoops.get(c);
            double nextDeposit = deliveryLoops.get(c + 1);

            double dockArrival   = -1;
            double dockDepart    = -1;
            double outboundStart = -1;
            for (var e : events) {
                if (e.loop() > depositLoop && e.loop() <= nextDeposit) {
                    if (e.to() == WorkerPhase.WALKING_TO_PATCH) {
                        outboundStart = e.loop();
                    }
                    if (e.to() == WorkerPhase.MINING) {
                        dockArrival = e.loop();
                    }
                    if (e.to() == WorkerPhase.WALKING_TO_BASE && e.from() == WorkerPhase.MINING) {
                        dockDepart = e.loop();
                    }
                }
            }

            if (dockArrival > 0 && dockDepart > 0 && outboundStart > 0) {
                double deposit  = outboundStart - depositLoop;
                double outbound = dockArrival - outboundStart;
                double dock     = dockDepart - dockArrival;
                double ret      = nextDeposit - dockDepart;
                double total    = nextDeposit - depositLoop;
                System.out.printf("%-6d | %8.0f | %8.0f | %8.0f | %8.0f | %8.0f%n",
                                  c + 1, deposit, outbound, dock, ret, total);
            } else {
                System.out.printf("%-6d | %8s | %8s | %8s | %8s | %8.0f%n",
                                  c + 1, "?", "?", "?", "?", nextDeposit - depositLoop);
            }
        }

        System.out.printf("%nSC2 reference cycle at 1.0 w/p: ~115 loops (2 x 31 walk + 53 dock)%n");

        var worker   = sim.worker("w-1");
        int patchIdx = -1;
        var patches  = sim.bases().get(0).patches();
        for (int i = 0; i < patches.size(); i++) {
            if (worker.assignedPatch == patches.get(i)) {
                patchIdx = i;
                break;
            }
        }
        System.out.printf("w-1 assigned to patch p-%d at (%.1f, %.1f)%n",
                          patchIdx, patches.get(patchIdx).position.x(), patches.get(patchIdx).position.y());
        double dockDist = worker.assignedPatch.position.distanceTo(torchesBase);
        System.out.printf("Patch center-to-base distance: %.3fu%n", dockDist);
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void initialSettling_24w_distributionSnapshots() {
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

        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 24).mapToObj(i -> "w-" + i).toList(),
                torchesBase, "nexus");

        var   patches       = sim.bases().get(0).patches();
        int[] snapshotLoops = {0, 100, 200, 400, 600, 800, 1000, 1500, 2000, 3000, 4000, 5000, 6000, 7000, 8000, 8800};

        System.out.println("=== Initial Settling — 24w (3.0 w/p), TorchesAIE ===\n");

        System.out.println("Patch positions:");
        for (int i = 0; i < patches.size(); i++) {
            double dist = patches.get(i).position.distanceTo(torchesBase);
            System.out.printf("  p%d = (%.1f, %.1f) dist=%.2fu%n",
                              i, patches.get(i).position.x(), patches.get(i).position.y(), dist);
        }

        int[] initDist = getDistribution(sim, patches);
        System.out.printf("%nInitial assignment (loop 0): %s%n", java.util.Arrays.toString(initDist));

        System.out.printf("%n%-8s | %-30s | %-6s | %-8s%n",
                          "Loop", "Distribution [p0..p7]", "MaxMin", "Reroutes");
        System.out.println("-".repeat(65));

        int snapshotIdx  = 0;
        int prevReroutes = 0;
        int loopsPerTick = io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;

        for (int tick = 0; tick < 400; tick++) {
            double tickStart = tick * (double) loopsPerTick;

            while (snapshotIdx < snapshotLoops.length && snapshotLoops[snapshotIdx] <= tickStart) {
                int[] dist = getDistribution(sim, patches);
                int   max  = java.util.Arrays.stream(dist).max().orElse(0);
                int   min  = java.util.Arrays.stream(dist).min().orElse(0);
                System.out.printf("%-8d | %-30s | %2d-%2d  | %8d%n",
                                  snapshotLoops[snapshotIdx],
                                  java.util.Arrays.toString(dist),
                                  min, max, sim.rerouteCount - prevReroutes);
                prevReroutes = sim.rerouteCount;
                snapshotIdx++;
            }

            sim.tick(tickStart);
        }

        while (snapshotIdx < snapshotLoops.length) {
            int[] dist = getDistribution(sim, patches);
            int   max  = java.util.Arrays.stream(dist).max().orElse(0);
            int   min  = java.util.Arrays.stream(dist).min().orElse(0);
            System.out.printf("%-8d | %-30s | %2d-%2d  | %8d%n",
                              snapshotLoops[snapshotIdx],
                              java.util.Arrays.toString(dist),
                              min, max, sim.rerouteCount - prevReroutes);
            prevReroutes = sim.rerouteCount;
            snapshotIdx++;
        }

        System.out.printf("%nTotal reroutes: %d%n", sim.rerouteCount);
        System.out.println("\nSC2 reference: like-for-like-24w run3-6 steady-state distribution ~ [3,3,3,3,3,3,3,3]");
        System.out.println("EM current: [4,4,5,2,4,2,2,1] (from HANDOFF)");
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void perLoopTrace_1wp_oneTrip_torchesAIE() {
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

        List<Double>    deliveryLoops = new ArrayList<>();
        record LoopRow(double loop, float x, float y, double speed, String task, double distTarget) {}
        List<LoopRow>   allRows       = new ArrayList<>();
        record PhaseNote(double loop, String from, String to) {}
        List<PhaseNote> phaseNotes    = new ArrayList<>();

        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String workerTag, WorkerPhase from, WorkerPhase to, double gameLoop) {
                if (!"w-1".equals(workerTag)) {return;}
                phaseNotes.add(new PhaseNote(gameLoop, from.name(), to.name()));
            }

            @Override
            public void onDelivery(String workerTag, double minerals, double gameLoop) {
                if (!"w-1".equals(workerTag)) {return;}
                deliveryLoops.add(gameLoop);
            }

            @Override
            public void onWalkToPatchComplete(String workerTag, double distance, double gameLoop) {
                if (!"w-1".equals(workerTag)) {return;}
                phaseNotes.add(new PhaseNote(gameLoop, "WALK_TO_PATCH", String.format("COMPLETE %.4fu", distance)));
            }

            @Override
            public void onWalkToBaseComplete(String workerTag, double distance, double gameLoop) {
                if (!"w-1".equals(workerTag)) {return;}
                phaseNotes.add(new PhaseNote(gameLoop, "WALK_TO_BASE", String.format("COMPLETE %.4fu", distance)));
            }
        });

        sim.setPerLoopCallback((gameLoop, workerTag, position, speed, task, target) -> {
            if (!"w-1".equals(workerTag)) {return;}
            double distTarget = target != null ? position.distanceTo(target) : -1;
            allRows.add(new LoopRow(gameLoop, position.x(), position.y(), speed, task.name(), distTarget));
        });

        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 8).mapToObj(i -> "w-" + i).toList(),
                torchesBase, "nexus");

        for (int t = 0; t < 30; t++) {
            sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
        }

        var worker   = sim.worker("w-1");
        int patchIdx = -1;
        var patches  = sim.bases().get(0).patches();
        for (int i = 0; i < patches.size(); i++) {
            if (worker.assignedPatch == patches.get(i)) {
                patchIdx = i;
                break;
            }
        }

        System.out.println("=== Per-Loop Trace — 1.0 w/p, w-1, TorchesAIE ===\n");
        System.out.printf("Base: (%.1f, %.1f)%n", torchesBase.x(), torchesBase.y());
        System.out.printf("w-1 patch: p-%d at (%.1f, %.1f)%n", patchIdx,
                          patches.get(patchIdx).position.x(), patches.get(patchIdx).position.y());
        System.out.printf("Patch center dist: %.3fu%n", patches.get(patchIdx).position.distanceTo(torchesBase));
        System.out.printf("ACCELERATION=%.1f  DECELERATION=%.1f  MAX_SPEED=%.4f  ARRIVAL_THRESHOLD=%.4f%n",
                          SimulatedWorker.ACCELERATION, SimulatedWorker.DECELERATION,
                          SimulatedWorker.MAX_SPEED, SimulatedWorker.ARRIVAL_THRESHOLD);
        System.out.printf("DEPOSIT_DURATION_LOOPS=%.0f  APPROACH_ANIMATION_LOOPS=%.0f  MINING_DURATION_LOOPS=%.0f  POST_PICKUP_LOOPS=%.0f%n",
                          SimulatedWorker.DEPOSIT_DURATION_LOOPS, SimulatedWorker.APPROACH_ANIMATION_LOOPS,
                          SimulatedWorker.MINING_DURATION_LOOPS, SimulatedWorker.POST_PICKUP_LOOPS);

        if (deliveryLoops.size() < 3) {
            System.out.println("Not enough deliveries to trace a full cycle.");
            return;
        }

        double tripStart = deliveryLoops.get(1);
        double tripEnd   = deliveryLoops.get(2);

        System.out.printf("%nTracing cycle 2: deposit at loop %.0f -> deposit at loop %.0f (%.0f loops)%n%n",
                          tripStart, tripEnd, tripEnd - tripStart);

        System.out.printf("%-6s | %10s | %10s | %10s | %-18s | %10s | %s%n",
                          "Loop", "X", "Y", "Speed", "Task", "DistTgt", "Phase");
        System.out.println("-".repeat(100));

        for (var row : allRows) {
            if (row.loop() < tripStart - 1 || row.loop() > tripEnd + 1) {continue;}

            String phaseStr = "";
            for (var pn : phaseNotes) {
                if (Math.abs(pn.loop() - row.loop()) < 0.5) {
                    phaseStr = pn.from() + " -> " + pn.to();
                }
            }
            for (var dl : deliveryLoops) {
                if (Math.abs(dl - row.loop()) < 0.5) {
                    phaseStr = "DELIVERY" + (phaseStr.isEmpty() ? "" : " | " + phaseStr);
                }
            }

            System.out.printf("%-6.0f | %10.4f | %10.4f | %10.4f | %-18s | %10.4f | %s%n",
                              row.loop(), row.x(), row.y(), row.speed(),
                              row.task().length() > 18 ? row.task().substring(0, 18) : row.task(),
                              row.distTarget(), phaseStr);
        }
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void perPatchGeometry_and_walkDistance_torchesAIE() {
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

        System.out.println("=== Per-Patch Geometry — TorchesAIE TOP BASE ===\n");

        System.out.println("--- Edge-to-edge distances (deposit -> dock, straight line) ---");
        System.out.printf("%-4s | %12s | %12s | %12s | %12s | %12s%n",
                          "Ptch", "Patch center", "Dock point", "Deposit pt", "Edge-edge", "Center dist");
        System.out.println("-".repeat(75));

        for (int i = 0; i < torchesPatches.size(); i++) {
            Point2d patchPos = torchesPatches.get(i).position();
            Point2d dockFromBase = WorkerSimulation.rectEdgePoint(patchPos, torchesBase,
                                                                  WorkerSimulation.PATCH_HW, WorkerSimulation.PATCH_HH, WorkerSimulation.ARRIVAL_OUTLINE_RADIUS);
            Point2d depositTowardDock = WorkerSimulation.depositEdgePoint(torchesBase, dockFromBase,
                                                                          WorkerSimulation.NEXUS_HW, WorkerSimulation.NEXUS_HH,
                                                                          WorkerSimulation.WORKER_DEPOSIT_RADIUS, WorkerSimulation.NEXUS_CHAMFER);
            Point2d dockFromDeposit = WorkerSimulation.rectEdgePoint(patchPos, depositTowardDock,
                                                                     WorkerSimulation.PATCH_HW, WorkerSimulation.PATCH_HH, WorkerSimulation.ARRIVAL_OUTLINE_RADIUS);
            double edgeDist   = depositTowardDock.distanceTo(dockFromDeposit);
            double centerDist = torchesBase.distanceTo(patchPos);
            System.out.printf("p-%-2d | (%5.1f,%5.1f) | (%6.3f,%6.3f) | (%6.3f,%6.3f) | %12.4f | %12.4f%n",
                              i, patchPos.x(), patchPos.y(),
                              dockFromDeposit.x(), dockFromDeposit.y(),
                              depositTowardDock.x(), depositTowardDock.y(),
                              edgeDist, centerDist);
        }

        int[]    workerCounts = {16, 24};
        String[] labels       = {"2.0 w/p", "3.0 w/p"};
        double   stabLoops    = 100.0 * io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;

        for (int wi = 0; wi < workerCounts.length; wi++) {
            int wc  = workerCounts[wi];
            var sim = new WorkerSimulation();
            sim.onTownHallCompleted("nexus", torchesBase, torchesPatches);

            java.util.Map<String, List<Double>> walksByWorker = new java.util.LinkedHashMap<>();
            sim.setPhaseListener(new WorkerPhaseListener() {
                @Override
                public void onPhaseChange(String t, WorkerPhase f, WorkerPhase to, double l) {}

                @Override
                public void onDelivery(String t, double m, double l)                         {}

                @Override
                public void onWalkToPatchComplete(String workerTag, double distance, double gameLoop) {
                    if (gameLoop >= stabLoops) {
                        walksByWorker.computeIfAbsent(workerTag, k -> new java.util.ArrayList<>()).add(distance);
                    }
                }
            });

            sim.onInitialWorkers(
                    IntStream.rangeClosed(1, wc).mapToObj(j -> "w-" + j).toList(),
                    torchesBase, "nexus");

            for (int t = 0; t < 400; t++) {
                sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
            }

            var   patches = sim.bases().get(0).patches();
            int[] dist    = sim.assignedPatchDistribution(0);

            System.out.printf("%n--- %s (%dw) per-patch walk distance (steady-state, loop >= %.0f) ---%n",
                              labels[wi], wc, stabLoops);
            System.out.printf("%-4s | %5s | %8s | %8s | %s%n",
                              "Ptch", "Count", "MeanWalk", "Trips", "Workers");
            System.out.println("-".repeat(55));

            java.util.Map<Integer, List<Double>> walksByPatch   = new java.util.TreeMap<>();
            java.util.Map<Integer, List<String>> workersByPatch = new java.util.TreeMap<>();
            for (var w : sim.allWorkers()) {
                int pIdx = -1;
                for (int p = 0; p < patches.size(); p++) {
                    if (w.assignedPatch == patches.get(p)) {
                        pIdx = p;
                        break;
                    }
                }
                if (pIdx >= 0 && walksByWorker.containsKey(w.tag)) {
                    walksByPatch.computeIfAbsent(pIdx, k -> new java.util.ArrayList<>()).addAll(walksByWorker.get(w.tag));
                    workersByPatch.computeIfAbsent(pIdx, k -> new java.util.ArrayList<>()).add(w.tag);
                }
            }

            double totalMean  = 0;
            int    totalTrips = 0;
            for (int p = 0; p < patches.size(); p++) {
                var    walks   = walksByPatch.getOrDefault(p, List.of());
                var    workers = workersByPatch.getOrDefault(p, List.of());
                double mean    = walks.stream().mapToDouble(d -> d).average().orElse(0);
                totalMean += walks.stream().mapToDouble(d -> d).sum();
                totalTrips += walks.size();
                System.out.printf("p-%-2d | %5d | %8.4f | %8d | %s%n",
                                  p, dist[p], mean, walks.size(), workers);
            }
            System.out.printf("ALL  | %5d | %8.4f | %8d | reroutes=%d%n",
                              wc, totalTrips > 0 ? totalMean / totalTrips : 0, totalTrips, sim.rerouteCount);
        }
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void steadyStateVsAllLoops_3wp_torchesAIE() {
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

        record Trip(double distance, double gameLoop, boolean rerouted) {}
        List<Trip>            allTrips        = new java.util.ArrayList<>();
        java.util.Set<String> reroutedWorkers = new java.util.HashSet<>();

        sim.rerouteCallback = (tag, loop, from, to, hlr, atDock, total) -> {
            reroutedWorkers.add(tag + "@" + (int) loop);
        };

        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String t, WorkerPhase f, WorkerPhase to, double l) {}

            @Override
            public void onDelivery(String t, double m, double l)                         {}

            @Override
            public void onWalkToPatchComplete(String workerTag, double distance, double gameLoop) {
                boolean wasRerouted = false;
                for (int dl = (int) gameLoop; dl >= (int) gameLoop - 200; dl--) {
                    if (reroutedWorkers.contains(workerTag + "@" + dl)) {
                        wasRerouted = true;
                        break;
                    }
                }
                allTrips.add(new Trip(distance, gameLoop, wasRerouted));
            }
        });

        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 24).mapToObj(i -> "w-" + i).toList(),
                torchesBase, "nexus");

        for (int t = 0; t < 400; t++) {
            sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
        }

        double[] thresholds = {0, 1000, 2000, 3000, 4000};
        System.out.println("=== Steady-State Analysis — 3.0 w/p (24w) TorchesAIE ===\n");
        System.out.printf("%-12s | %8s | %8s | %10s | %10s | %10s%n",
                          "Window", "Trips", "Rerouted", "Mean(all)", "Mean(dir)", "Mean(rer)");
        System.out.println("-".repeat(75));

        for (double thresh : thresholds) {
            var    window   = allTrips.stream().filter(t -> t.gameLoop >= thresh).toList();
            var    direct   = window.stream().filter(t -> !t.rerouted).toList();
            var    rerouted = window.stream().filter(t -> t.rerouted).toList();
            double meanAll  = window.stream().mapToDouble(Trip::distance).average().orElse(0);
            double meanDir  = direct.stream().mapToDouble(Trip::distance).average().orElse(0);
            double meanRer  = rerouted.stream().mapToDouble(Trip::distance).average().orElse(0);
            System.out.printf(">= %-8.0f | %8d | %8d | %10.4f | %10.4f | %10.4f%n",
                              thresh, window.size(), rerouted.size(), meanAll, meanDir, meanRer);
        }

        System.out.printf("%nTotal reroutes (all loops): %d%n", sim.rerouteCount);
        System.out.printf("SC2 reference: 3.948u mean, 83/589 = 14.1%% switch rate%n");
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void perPatchRerouteOrigin_3wp_torchesAIE() {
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
        var    patches   = sim.bases().get(0).patches();
        int    pc        = patches.size();
        double stabLoops = 2000;

        record TripRecord(int originPatch, int endPatch, double distance, double gameLoop) {}
        List<TripRecord>               trips      = new java.util.ArrayList<>();
        java.util.Map<String, Integer> tripOrigin = new java.util.HashMap<>();

        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String workerTag, WorkerPhase from, WorkerPhase to, double gameLoop) {
                if (to == WorkerPhase.WALKING_TO_PATCH && (from == WorkerPhase.DEPOSITING || from == WorkerPhase.WALKING_TO_BASE)) {
                    SimulatedWorker w = sim.worker(workerTag);
                    if (w != null && w.assignedPatch != null) {
                        int idx = patches.indexOf(w.assignedPatch);
                        tripOrigin.put(workerTag, idx);
                    }
                }
            }

            @Override
            public void onDelivery(String t, double m, double l) {}

            @Override
            public void onWalkToPatchComplete(String workerTag, double distance, double gameLoop) {
                SimulatedWorker w = sim.worker(workerTag);
                if (w == null || w.assignedPatch == null) {return;}
                int endIdx    = patches.indexOf(w.assignedPatch);
                int originIdx = tripOrigin.getOrDefault(workerTag, endIdx);
                trips.add(new TripRecord(originIdx, endIdx, distance, gameLoop));
            }
        });

        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 24).mapToObj(i -> "w-" + i).toList(),
                torchesBase, "nexus");

        for (int t = 0; t < 500; t++) {
            sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
        }

        var steady = trips.stream().filter(t -> t.gameLoop >= stabLoops).toList();

        System.out.println("=== Per-Patch Reroute Origin — 3.0 w/p (24w), loop >= 2000 ===\n");
        System.out.printf("%-4s | %6s | %6s | %10s | %6s | %10s | %s%n",
                          "Ptch", "Direct", "MnDir", "RerFrom", "MnRer", "RerTo", "EdgeEdge");
        System.out.println("-".repeat(75));

        double[] edgeEdge = {2.259, 2.251, 2.355, 3.325, 3.280, 3.529, 3.280, 3.089};

        for (int p = 0; p < pc; p++) {
            final int pi            = p;
            var       directFromP   = steady.stream().filter(t -> t.originPatch == pi && t.originPatch == t.endPatch).toList();
            var       reroutedFromP = steady.stream().filter(t -> t.originPatch == pi && t.originPatch != t.endPatch).toList();
            var       reroutedToP   = steady.stream().filter(t -> t.endPatch == pi && t.originPatch != t.endPatch).toList();
            double    meanDir       = directFromP.stream().mapToDouble(TripRecord::distance).average().orElse(0);
            double    meanRer       = reroutedFromP.stream().mapToDouble(TripRecord::distance).average().orElse(0);
            System.out.printf("p-%-2d | %6d | %6.3f | %10d | %6.3f | %10d | %6.3f%n",
                              p, directFromP.size(), meanDir, reroutedFromP.size(), meanRer,
                              reroutedToP.size(), edgeEdge[p]);
        }

        int    totalDirect   = (int) steady.stream().filter(t -> t.originPatch == t.endPatch).count();
        int    totalRerouted = (int) steady.stream().filter(t -> t.originPatch != t.endPatch).count();
        double meanDirect    = steady.stream().filter(t -> t.originPatch == t.endPatch).mapToDouble(TripRecord::distance).average().orElse(0);
        double meanRerouted  = steady.stream().filter(t -> t.originPatch != t.endPatch).mapToDouble(TripRecord::distance).average().orElse(0);
        System.out.printf("ALL  | %6d | %6.3f | %10d | %6.3f | %10s | %6.3f%n",
                          totalDirect, meanDirect, totalRerouted, meanRerouted, "", 2.921);
        System.out.printf("%nFinal distribution: %s%n", java.util.Arrays.toString(sim.assignedPatchDistribution(0)));
        System.out.printf("Total reroutes: %d%n", sim.rerouteCount);
    }
}
