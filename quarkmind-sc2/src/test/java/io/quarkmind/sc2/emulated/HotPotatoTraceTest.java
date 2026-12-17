package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.Resource;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Tag("diagnostic")
class HotPotatoTraceTest {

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

    record RejectionInfo(int fromPatch, int dockCount, double harvLr, int totalWorkers) {}

    record TripEvent(String worker, double depLoop, int startPatch, double arrLoop,
                     double harvLr, int reroutedTo, double walkDist,
                     List<RejectionInfo> rejections) {}

    @Test
    void hotPotatoTrace_3wp() {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", TORCHES_BASE, TORCHES_PATCHES);
        var patches = sim.bases().get(0).patches();

        List<TripEvent> events = new ArrayList<>();
        Map<String, Integer> currentStart = new HashMap<>();
        Map<String, Double> depLoopMap = new HashMap<>();
        Map<String, List<RejectionInfo>> pendingRejections = new HashMap<>();

        sim.rerouteCallback = (workerTag, currentLoop, fromPatch, toPatch, harvesterLr, workersAtDock, totalOnPatch) ->
                pendingRejections.computeIfAbsent(workerTag, k -> new ArrayList<>())
                        .add(new RejectionInfo(fromPatch, workersAtDock, harvesterLr, totalOnPatch));

        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String workerTag, WorkerPhase from, WorkerPhase to, double gameLoop) {
                if (to == WorkerPhase.WALKING_TO_PATCH
                    && (from == WorkerPhase.DEPOSITING || from == WorkerPhase.WALKING_TO_BASE)) {
                    SimulatedWorker w = sim.worker(workerTag);
                    if (w != null && w.assignedPatch != null) {
                        currentStart.put(workerTag, patches.indexOf(w.assignedPatch));
                        depLoopMap.put(workerTag, gameLoop);
                    }
                }
            }

            @Override
            public void onDelivery(String t, double m, double l) {}

            @Override
            public void onWalkToPatchComplete(String workerTag, double distance, double gameLoop) {
                SimulatedWorker w = sim.worker(workerTag);
                if (w == null || w.assignedPatch == null) return;
                int endIdx = patches.indexOf(w.assignedPatch);
                int startIdx = currentStart.getOrDefault(workerTag, endIdx);
                double dep = depLoopMap.getOrDefault(workerTag, 0.0);
                double lr = Double.NaN;
                if (!w.assignedPatch.miners.isEmpty()) {
                    lr = w.assignedPatch.miners.get(0).phaseEndLoop - gameLoop;
                }
                List<RejectionInfo> rejs = pendingRejections.remove(workerTag);
                events.add(new TripEvent(workerTag, dep, startIdx, gameLoop, lr,
                                         startIdx != endIdx ? endIdx : -1, distance,
                                         rejs != null ? rejs : List.of()));
            }
        });

        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 24).mapToObj(i -> "w-" + i).toList(),
                TORCHES_BASE, "nexus");

        for (int t = 0; t < 500; t++) {
            sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
        }

        System.out.println("=== Hot-Potato Ring Trace — 3.0 w/p (24w), loops 2200-4000 ===\n");

        var windowReroutes = events.stream()
                .filter(e -> e.depLoop >= 2200 && e.depLoop <= 4000 && e.reroutedTo >= 0)
                .toList();

        Map<String, Long> rerouteCountByWorker = windowReroutes.stream()
                .collect(Collectors.groupingBy(TripEvent::worker, Collectors.counting()));
        var topWorkers = rerouteCountByWorker.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .limit(3)
                .map(Map.Entry::getKey)
                .toList();

        System.out.printf("Top 3 rerouted workers in window: %s%n%n", topWorkers);

        for (String worker : topWorkers) {
            var workerTrips = events.stream()
                    .filter(e -> e.worker.equals(worker) && e.depLoop >= 2200 && e.depLoop <= 4000)
                    .toList();
            System.out.printf("--- %s (%d trips, %d rerouted) ---%n", worker, workerTrips.size(),
                              workerTrips.stream().filter(e -> e.reroutedTo >= 0).count());
            System.out.printf("%-4s | %8s | %6s | %8s | %6s | %6s | %8s | %s%n",
                              "Trip", "DepLoop", "Start", "ArrLoop", "DstLr", "RerTo", "WalkDist", "RejectionChain");
            System.out.println("-".repeat(100));
            int tripNum = 0;
            for (var e : workerTrips) {
                tripNum++;
                String rerStr = e.reroutedTo >= 0 ? "p-" + e.reroutedTo : "--";
                String lrStr = Double.isNaN(e.harvLr) ? "empty" : String.format("%.0f", e.harvLr);
                String chain;
                if (e.rejections.isEmpty()) {
                    chain = "--";
                } else {
                    StringBuilder sb = new StringBuilder();
                    for (int r = 0; r < e.rejections.size(); r++) {
                        if (r > 0) sb.append(" → ");
                        RejectionInfo ri = e.rejections.get(r);
                        String rl = Double.isNaN(ri.harvLr) ? "NaN" : String.format("%.0f", ri.harvLr);
                        sb.append(String.format("p-%d(dk=%d,lr=%s,tot=%d)", ri.fromPatch, ri.dockCount, rl, ri.totalWorkers));
                    }
                    chain = sb.toString();
                }
                System.out.printf("%-4d | %8.0f | p-%-3d | %8.0f | %6s | %6s | %8.3f | %s%n",
                                  tripNum, e.depLoop, e.startPatch, e.arrLoop, lrStr, rerStr, e.walkDist, chain);
            }
            System.out.println();
        }
    }

    @Test
    void distributionOverTime_3wp() {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", TORCHES_BASE, TORCHES_PATCHES);

        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 24).mapToObj(i -> "w-" + i).toList(),
                TORCHES_BASE, "nexus");

        System.out.println("=== EM Distribution Over Time — 3.0 w/p (24w) ===\n");
        System.out.printf("%-8s | %-30s | %7s | %8s%n", "Loop", "Distribution", "Max-Min", "Reroutes");
        System.out.println("-".repeat(65));

        int prevReroutes = 0;
        int[] sampleTicks = {5, 10, 15, 20, 25, 30, 40, 50, 75, 100, 150, 200, 250, 300, 350, 400, 450, 500};
        int sampleIdx = 0;
        for (int t = 0; t < 500; t++) {
            sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
            int tickNum = t + 1;
            if (sampleIdx < sampleTicks.length && tickNum == sampleTicks[sampleIdx]) {
                double loop = tickNum * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;
                int[] dist = sim.assignedPatchDistribution(0);
                int max = 0, min = Integer.MAX_VALUE;
                for (int d : dist) { max = Math.max(max, d); min = Math.min(min, d); }
                int deltaRer = sim.rerouteCount - prevReroutes;
                System.out.printf("%-8.0f | %-30s | %7d | %8d%n",
                        loop, java.util.Arrays.toString(dist), max - min, deltaRer);
                prevReroutes = sim.rerouteCount;
                sampleIdx++;
            }
        }
        System.out.printf("%nTotal reroutes: %d%n", sim.rerouteCount);
    }

    @Test
    void arrivalLrDuringBalancedPhase_3wp() {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", TORCHES_BASE, TORCHES_PATCHES);
        var patches = sim.bases().get(0).patches();

        List<double[]> arrivalLrs = new ArrayList<>();

        sim.rerouteCallback = (workerTag, currentLoop, fromPatch, toPatch, harvesterLr, workersAtDock, totalOnPatch) -> {
            if (currentLoop >= 2200 && currentLoop <= 5500) {
                arrivalLrs.add(new double[]{currentLoop, fromPatch, harvesterLr, workersAtDock, totalOnPatch});
            }
        };

        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 24).mapToObj(i -> "w-" + i).toList(),
                TORCHES_BASE, "nexus");

        for (int t = 0; t < 500; t++) {
            sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
        }

        System.out.println("=== Arrival LR During Balanced Phase (loop 2200-5500) ===\n");

        int[]                 lrBuckets        = new int[60];
        int[]                 dkBuckets        = new int[5];
        Map<Integer, Integer> perPatchReroutes = new HashMap<>();
        for (double[] a : arrivalLrs) {
            int lr = (int) a[2];
            if (lr >= 0 && lr < lrBuckets.length) {lrBuckets[lr]++;}
            int dk = (int) a[3];
            if (dk < dkBuckets.length) {dkBuckets[dk]++;}
            perPatchReroutes.merge((int) a[1], 1, Integer::sum);
        }

        System.out.println("LR histogram (rejection-side lr at moment of reroute):");
        for (int i = 0; i < 55; i++) {
            if (lrBuckets[i] > 0) {
                System.out.printf("  lr=%2d: %3d %s%n", i, lrBuckets[i], "#".repeat(Math.min(lrBuckets[i], 60)));
            }
        }

        System.out.printf("%nDock count at rejection: dk=1: %d, dk=2: %d%n", dkBuckets[1], dkBuckets[2]);

        System.out.println("\nPer-patch reroute count (rejection-from):");
        for (int p = 0; p < 8; p++) {
            System.out.printf("  p-%d: %d%n", p, perPatchReroutes.getOrDefault(p, 0));
        }

        System.out.printf("%nTotal reroute events in window: %d%n", arrivalLrs.size());
    }

    @Test
    void walkDistanceByWindow_3wp() {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", TORCHES_BASE, TORCHES_PATCHES);
        var patches = sim.bases().get(0).patches();

        record Trip(String worker, double depLoop, int startPatch, int endPatch, double walkDist) {}
        List<Trip>           trips        = new ArrayList<>();
        Map<String, Integer> currentStart = new HashMap<>();
        Map<String, Double>  depLoopMap   = new HashMap<>();

        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String workerTag, WorkerPhase from, WorkerPhase to, double gameLoop) {
                if (to == WorkerPhase.WALKING_TO_PATCH
                    && (from == WorkerPhase.DEPOSITING || from == WorkerPhase.WALKING_TO_BASE)) {
                    SimulatedWorker w = sim.worker(workerTag);
                    if (w != null && w.assignedPatch != null) {
                        currentStart.put(workerTag, patches.indexOf(w.assignedPatch));
                        depLoopMap.put(workerTag, gameLoop);
                    }
                }
            }

            @Override
            public void onDelivery(String t, double m, double l) {}

            @Override
            public void onWalkToPatchComplete(String workerTag, double distance, double gameLoop) {
                SimulatedWorker w = sim.worker(workerTag);
                if (w == null || w.assignedPatch == null) {return;}
                int    endIdx   = patches.indexOf(w.assignedPatch);
                int    startIdx = currentStart.getOrDefault(workerTag, endIdx);
                double dep      = depLoopMap.getOrDefault(workerTag, 0.0);
                trips.add(new Trip(workerTag, dep, startIdx, endIdx, distance));
            }
        });

        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 24).mapToObj(i -> "w-" + i).toList(),
                TORCHES_BASE, "nexus");

        for (int t = 0; t < 500; t++) {
            sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
        }

        System.out.println("=== EM Walk Distance By Window — 3.0 w/p (24w) ===\n");
        System.out.printf("%-20s | %6s | %8s | %8s | %8s | %8s%n",
                          "Window", "Trips", "Switched", "Rate", "MeanAll", "MeanDir");
        System.out.println("-".repeat(75));

        double[][] windows = {{400, 1145}, {600, 1145}, {800, 1145}, {2200, 5500}, {2200, 11000}};
        for (double[] w : windows) {
            var    window   = trips.stream().filter(t -> t.depLoop >= w[0] && t.depLoop <= w[1]).toList();
            var    direct   = window.stream().filter(t -> t.startPatch == t.endPatch).toList();
            var    switched = window.stream().filter(t -> t.startPatch != t.endPatch).toList();
            double meanAll  = window.stream().mapToDouble(Trip::walkDist).average().orElse(0);
            double meanDir  = direct.stream().mapToDouble(Trip::walkDist).average().orElse(0);
            double rate     = window.isEmpty() ? 0 : 100.0 * switched.size() / window.size();
            System.out.printf("%-20s | %6d | %8d | %7.1f%% | %8.3f | %8.3f%n",
                              String.format("%.0f-%.0f", w[0], w[1]), window.size(), switched.size(), rate, meanAll, meanDir);
        }
        System.out.printf("%nSC2 reference: 3.948u mean, 14.1%% switch rate (loops 400-1145, 4 launches)%n");
    }

    @Test
    void rejectionChains_earlyWindow_3wp() {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", TORCHES_BASE, TORCHES_PATCHES);
        var patches = sim.bases().get(0).patches();

        List<TripEvent>                  events            = new ArrayList<>();
        Map<String, Integer>             currentStart      = new HashMap<>();
        Map<String, Double>              depLoopMap        = new HashMap<>();
        Map<String, List<RejectionInfo>> pendingRejections = new HashMap<>();

        sim.rerouteCallback = (workerTag, currentLoop, fromPatch, toPatch, harvesterLr, workersAtDock, totalOnPatch) ->
                                      pendingRejections.computeIfAbsent(workerTag, k -> new ArrayList<>())
                                                       .add(new RejectionInfo(fromPatch, workersAtDock, harvesterLr, totalOnPatch));

        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String workerTag, WorkerPhase from, WorkerPhase to, double gameLoop) {
                if (to == WorkerPhase.WALKING_TO_PATCH
                    && (from == WorkerPhase.DEPOSITING || from == WorkerPhase.WALKING_TO_BASE)) {
                    SimulatedWorker w = sim.worker(workerTag);
                    if (w != null && w.assignedPatch != null) {
                        currentStart.put(workerTag, patches.indexOf(w.assignedPatch));
                        depLoopMap.put(workerTag, gameLoop);
                    }
                }
            }

            @Override
            public void onDelivery(String t, double m, double l) {}

            @Override
            public void onWalkToPatchComplete(String workerTag, double distance, double gameLoop) {
                SimulatedWorker w = sim.worker(workerTag);
                if (w == null || w.assignedPatch == null) {return;}
                int    endIdx   = patches.indexOf(w.assignedPatch);
                int    startIdx = currentStart.getOrDefault(workerTag, endIdx);
                double dep      = depLoopMap.getOrDefault(workerTag, 0.0);
                double lr       = Double.NaN;
                if (!w.assignedPatch.miners.isEmpty()) {
                    lr = w.assignedPatch.miners.get(0).phaseEndLoop - gameLoop;
                }
                List<RejectionInfo> rejs = pendingRejections.remove(workerTag);
                events.add(new TripEvent(workerTag, dep, startIdx, gameLoop, lr,
                                         startIdx != endIdx ? endIdx : -1, distance,
                                         rejs != null ? rejs : List.of()));
            }
        });

        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 24).mapToObj(i -> "w-" + i).toList(),
                TORCHES_BASE, "nexus");

        for (int t = 0; t < 500; t++) {
            sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
        }

        System.out.println("=== Rejection Chains — Early Window (loops 400-1145) ===\n");

        var window = events.stream()
                           .filter(e -> e.depLoop >= 400 && e.depLoop <= 1145 && !e.rejections.isEmpty())
                           .toList();

        System.out.printf("%-6s | %7s | %5s | %5s | %8s | %s%n",
                          "Worker", "DepLoop", "Start", "RerTo", "WalkDist", "RejectionChain");
        System.out.println("-".repeat(100));

        for (var e : window) {
            String        rerStr = e.reroutedTo >= 0 ? "p-" + e.reroutedTo : "--";
            StringBuilder sb     = new StringBuilder();
            for (int r = 0; r < e.rejections.size(); r++) {
                if (r > 0) {sb.append(" → ");}
                RejectionInfo ri = e.rejections.get(r);
                String        rl = Double.isNaN(ri.harvLr) ? "NaN" : String.format("%.0f", ri.harvLr);
                sb.append(String.format("p-%d(dk=%d,lr=%s,tot=%d)", ri.fromPatch, ri.dockCount, rl, ri.totalWorkers));
            }
            System.out.printf("%-6s | %7.0f | p-%-2d | %5s | %8.3f | %s%n",
                              e.worker, e.depLoop, e.startPatch, rerStr, e.walkDist, sb);
        }

        System.out.printf("%nTotal rerouted trips in window: %d out of %d trips%n",
                          window.size(),
                          events.stream().filter(e -> e.depLoop >= 400 && e.depLoop <= 1145).count());

        int multiHop   = (int) window.stream().filter(e -> e.rejections.size() >= 2).count();
        int bounceBack = (int) window.stream().filter(e -> e.reroutedTo < 0 && !e.rejections.isEmpty()).count();
        System.out.printf("Multi-hop chains (2+ rejections): %d%n", multiHop);
        System.out.printf("Bouncebacks (rerouted but ended at start): %d%n", bounceBack);
    }

    @Test
    void singleTripPhaseBreakdown_p7() {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", TORCHES_BASE, TORCHES_PATCHES);
        var patches = sim.bases().get(0).patches();

        sim.onInitialWorkers(List.of("w-1"), TORCHES_BASE, "nexus");
        SimulatedWorker w = sim.worker("w-1");
        int pIdx = patches.indexOf(w.assignedPatch);

        System.out.println("=== EM Single-Trip Phase Breakdown — 1 worker ===\n");
        System.out.printf("Assigned to p-%d at (%s), base at (%s)%n%n", pIdx, w.assignedPatch.position, TORCHES_BASE);

        record LoopSnap(double loop, float x, float y, double speed, String task, double distToPatch,
                        double distToBase) {}
        List<LoopSnap> snaps = new ArrayList<>();

        sim.setPerLoopCallback((gameLoop, workerTag, position, speed, task, target) -> {
            double dp = position.distanceTo(patches.get(pIdx).position);
            double db = position.distanceTo(TORCHES_BASE);
            snaps.add(new LoopSnap(gameLoop, position.x(), position.y(), speed, task.name(), dp, db));
        });

        for (int t = 0; t < 50; t++) {
            sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
        }

        System.out.printf("%-6s | %8s | %8s | %6s | %-20s | %8s | %8s%n",
                          "Loop", "X", "Y", "Speed", "Task", "DistPtch", "DistBase");
        System.out.println("-".repeat(85));
        for (var s : snaps) {
            if (s.loop >= 40 && s.loop <= 300) {
                System.out.printf("%-6.0f | %8.3f | %8.3f | %6.3f | %-20s | %8.3f | %8.3f%n",
                                  s.loop, s.x, s.y, s.speed, s.task, s.distToPatch, s.distToBase);
            }
        }
    }

    @Test
    void staggerComparison_3wp() {
        double savedStagger = SimulatedWorker.INITIAL_WORKER_STAGGER_LOOPS;
        try {
            double[] staggers = {6.1, 1.4, 0.5};
            System.out.println("=== Stagger Comparison — 3.0 w/p (24w), loops 400-1145 ===\n");
            System.out.printf("%-8s | %6s | %8s | %7s | %8s | %8s | %8s%n",
                              "Stagger", "Trips", "Switched", "Rate", "MeanAll", "MeanDir", "Spread");
            System.out.println("-".repeat(75));

            for (double stagger : staggers) {
                SimulatedWorker.INITIAL_WORKER_STAGGER_LOOPS = stagger;
                var sim = new WorkerSimulation();
                sim.onTownHallCompleted("nexus", TORCHES_BASE, TORCHES_PATCHES);
                var patches = sim.bases().get(0).patches();

                record Trip(double depLoop, int start, int end, double dist) {}
                List<Trip>           trips  = new ArrayList<>();
                Map<String, Integer> starts = new HashMap<>();
                Map<String, Double>  deps   = new HashMap<>();

                sim.setPhaseListener(new WorkerPhaseListener() {
                    @Override
                    public void onPhaseChange(String wt, WorkerPhase from, WorkerPhase to, double gl) {
                        if (to == WorkerPhase.WALKING_TO_PATCH
                            && (from == WorkerPhase.DEPOSITING || from == WorkerPhase.WALKING_TO_BASE)) {
                            SimulatedWorker w = sim.worker(wt);
                            if (w != null && w.assignedPatch != null) {
                                starts.put(wt, patches.indexOf(w.assignedPatch));
                                deps.put(wt, gl);
                            }
                        }
                    }

                    @Override
                    public void onDelivery(String t, double m, double l) {}

                    @Override
                    public void onWalkToPatchComplete(String wt, double dist, double gl) {
                        SimulatedWorker w = sim.worker(wt);
                        if (w == null || w.assignedPatch == null) {return;}
                        int    end   = patches.indexOf(w.assignedPatch);
                        int    start = starts.getOrDefault(wt, end);
                        double dep   = deps.getOrDefault(wt, 0.0);
                        trips.add(new Trip(dep, start, end, dist));
                    }
                });

                sim.onInitialWorkers(
                        IntStream.rangeClosed(1, 24).mapToObj(i -> "w-" + i).toList(),
                        TORCHES_BASE, "nexus");

                for (int t = 0; t < 500; t++) {
                    sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
                }

                var    window   = trips.stream().filter(t -> t.depLoop >= 400 && t.depLoop <= 1145).toList();
                var    direct   = window.stream().filter(t -> t.start == t.end).toList();
                var    switched = window.stream().filter(t -> t.start != t.end).toList();
                double meanAll  = window.stream().mapToDouble(Trip::dist).average().orElse(0);
                double meanDir  = direct.stream().mapToDouble(Trip::dist).average().orElse(0);
                double rate     = window.isEmpty() ? 0 : 100.0 * switched.size() / window.size();
                double spread   = 23 * stagger;

                System.out.printf("%-8.1f | %6d | %8d | %6.1f%% | %8.3f | %8.3f | %8.1f%n",
                                  stagger, window.size(), switched.size(), rate, meanAll, meanDir, spread);
            }
            System.out.printf("%nSC2 ref: 432 trips, 59 switched, 13.7%%, 3.925u all, 3.269u direct, 32-loop spread%n");
        } finally {
            SimulatedWorker.INITIAL_WORKER_STAGGER_LOOPS = savedStagger;
        }
    }

    @Test
    void perPatchCycleTime_8w() {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", TORCHES_BASE, TORCHES_PATCHES);
        var patches = sim.bases().get(0).patches();

        sim.onInitialWorkers(
                IntStream.rangeClosed(1, 8).mapToObj(i -> "w-" + i).toList(),
                TORCHES_BASE, "nexus");

        record CompletedTrip(String worker, int patchIdx, double outDist, double retDist, double depLoop, double cycle) {}
        List<CompletedTrip> completed = new ArrayList<>();
        Map<String, Double> lastDep = new HashMap<>();
        Map<String, Double> lastOut = new HashMap<>();

        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String wt, WorkerPhase from, WorkerPhase to, double gl) {
                if (to == WorkerPhase.WALKING_TO_PATCH && from == WorkerPhase.DEPOSITING) {
                    Double prevDep = lastDep.get(wt);
                    if (prevDep != null && prevDep > 200) {
                        SimulatedWorker w = sim.worker(wt);
                        int pidx = w != null && w.assignedPatch != null ? patches.indexOf(w.assignedPatch) : -1;
                        double od = lastOut.getOrDefault(wt, 0.0);
                        completed.add(new CompletedTrip(wt, pidx, od, w != null ? w.walkToBaseAccum : 0, prevDep, gl - prevDep));
                    }
                    lastDep.put(wt, gl);
                }
            }
            @Override public void onDelivery(String t, double m, double l) {}
            @Override
            public void onWalkToPatchComplete(String wt, double dist, double gl) {
                lastOut.put(wt, dist);
            }
        });

        for (int t = 0; t < 150; t++) {
            sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
        }

        System.out.println("=== EM Per-Patch Cycle Time — 1.0 w/p (8w) ===\n");
        System.out.printf("%-4s | %-6s | %5s | %8s | %8s | %8s | %8s%n",
                "Ptch", "Worker", "Trips", "OutDist", "RetDist", "RndTrip", "Cycle");
        System.out.println("-".repeat(65));

        for (int i = 0; i < 8; i++) {
            final int pi = i;
            var pTrips = completed.stream().filter(t -> t.patchIdx == pi).toList();
            if (pTrips.isEmpty()) continue;
            String worker = pTrips.get(0).worker;
            double avgOut = pTrips.stream().mapToDouble(CompletedTrip::outDist).average().orElse(0);
            double avgRet = pTrips.stream().mapToDouble(CompletedTrip::retDist).average().orElse(0);
            double avgCyc = pTrips.stream().mapToDouble(CompletedTrip::cycle).average().orElse(0);
            System.out.printf("p-%-2d | %-6s | %5d | %8.3f | %8.3f | %8.3f | %8.0f%n",
                    i, worker, pTrips.size(), avgOut, avgRet, avgOut + avgRet, avgCyc);
        }

        int[] dist = sim.assignedPatchDistribution(0);
        System.out.printf("%nDistribution: %s%n", java.util.Arrays.toString(dist));
        System.out.printf("Reroutes: %d%n", sim.rerouteCount);
    }


}
