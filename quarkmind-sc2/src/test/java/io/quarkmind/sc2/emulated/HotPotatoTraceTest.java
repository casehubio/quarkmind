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

    record TripEvent(String worker, double depLoop, int startPatch, double arrLoop,
                     double harvLr, int reroutedTo, double walkDist) {}

    @Test
    void hotPotatoTrace_3wp() {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", TORCHES_BASE, TORCHES_PATCHES);
        var patches = sim.bases().get(0).patches();

        List<TripEvent> events = new ArrayList<>();
        Map<String, Integer> currentStart = new HashMap<>();
        Map<String, Double> depLoopMap = new HashMap<>();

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
                events.add(new TripEvent(workerTag, dep, startIdx, gameLoop, lr,
                                         startIdx != endIdx ? endIdx : -1, distance));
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
            System.out.printf("%-4s | %8s | %6s | %8s | %6s | %6s | %8s%n",
                              "Trip", "DepLoop", "Start", "ArrLoop", "HarvLr", "RerTo", "WalkDist");
            System.out.println("-".repeat(60));
            int tripNum = 0;
            for (var e : workerTrips) {
                tripNum++;
                String rerStr = e.reroutedTo >= 0 ? "p-" + e.reroutedTo : "--";
                String lrStr = Double.isNaN(e.harvLr) ? "empty" : String.format("%.0f", e.harvLr);
                System.out.printf("%-4d | %8.0f | p-%-3d | %8.0f | %6s | %6s | %8.3f%n",
                                  tripNum, e.depLoop, e.startPatch, e.arrLoop, lrStr, rerStr, e.walkDist);
            }
            System.out.println();
        }
    }
}
