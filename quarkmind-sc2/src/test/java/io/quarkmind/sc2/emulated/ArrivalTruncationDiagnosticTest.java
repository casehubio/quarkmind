package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.Resource;
import io.quarkmind.domain.SC2Data;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.stream.IntStream;

@Tag("diagnostic")
class ArrivalTruncationDiagnosticTest {

    private static final Point2d BASE = new Point2d(124.5f, 159.5f);
    private static final List<Resource> PATCHES = List.of(
            new Resource("p-0", new Point2d(125.0f, 165.5f), 1500, false),
            new Resource("p-1", new Point2d(131.0f, 159.5f), 1500, false),
            new Resource("p-2", new Point2d(131.0f, 161.5f), 1500, false),
            new Resource("p-3", new Point2d(126.0f, 166.5f), 750, false),
            new Resource("p-4", new Point2d(130.0f, 164.5f), 1500, false),
            new Resource("p-5", new Point2d(129.0f, 165.5f), 750, false),
            new Resource("p-6", new Point2d(132.0f, 160.5f), 750, false),
            new Resource("p-7", new Point2d(131.0f, 163.5f), 750, false)
    );

    @Test
    void compareEndpoints_1wp_torchesAIE() {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", BASE, PATCHES);

        Map<String, List<Double>> patchByWorker = new LinkedHashMap<>();
        Map<String, List<Double>> baseByWorker = new LinkedHashMap<>();

        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override public void onPhaseChange(String t, WorkerPhase f, WorkerPhase to, double l) {}
            @Override public void onDelivery(String t, double m, double l) {}
            @Override
            public void onWalkToPatchComplete(String t, double distance, double l) {
                patchByWorker.computeIfAbsent(t, k -> new ArrayList<>()).add(distance);
            }
            @Override
            public void onWalkToBaseComplete(String t, double distance, double l) {
                baseByWorker.computeIfAbsent(t, k -> new ArrayList<>()).add(distance);
            }
        });

        List<String> workerTags = IntStream.rangeClosed(1, 8).mapToObj(i -> "w-" + i).toList();
        sim.onInitialWorkers(workerTags, BASE, "nexus");

        Map<String, String> workerPatch = new LinkedHashMap<>();
        var patchList = sim.bases().get(0).patches();
        for (var w : sim.allWorkers()) {
            for (int i = 0; i < patchList.size(); i++) {
                if (w.assignedPatch == patchList.get(i)) {
                    workerPatch.put(w.tag, "p-" + i);
                    break;
                }
            }
        }

        Map<String, Point2d> firstDock = new LinkedHashMap<>();
        Map<String, Point2d> firstDeposit = new LinkedHashMap<>();
        sim.setPerLoopCallback((loop, tag, pos, speed, task, target) -> {
            if (task == WorkerTask.MINING_MINERALS && target != null && !firstDock.containsKey(tag)) {
                firstDock.put(tag, target);
            }
            if (task == WorkerTask.RETURNING_MINERALS && target != null && !firstDeposit.containsKey(tag)) {
                firstDeposit.put(tag, target);
            }
        });

        for (int t = 0; t < 200; t++) {
            sim.tick(t * (double) SC2Data.LOOPS_PER_TICK);
        }

        System.out.println("=== EM Per-Worker Endpoints and Walk Distances ===");
        System.out.printf("%-5s %-5s  %-22s %-22s  %8s %8s %8s %8s%n",
                "Tag", "Patch", "Dock Target (x,y)", "Deposit Target (x,y)",
                "PatchN", "PatchM", "BaseN", "BaseM");

        double[] sc2PatchMeans = {2.8138, 2.7314, 2.3807, 0, 3.2995, 3.1557, 0, 3.2286};
        double[] sc2BaseMeans  = {2.8290, 2.7607, 2.3807, 0, 3.2987, 3.5344, 0, 3.2516};

        Map<String, double[]> emPatchByPatch = new LinkedHashMap<>();
        Map<String, double[]> emBaseByPatch = new LinkedHashMap<>();

        for (String tag : workerTags) {
            String patch = workerPatch.getOrDefault(tag, "?");
            Point2d dock = firstDock.get(tag);
            Point2d dep = firstDeposit.get(tag);
            List<Double> pTrips = patchByWorker.getOrDefault(tag, List.of());
            List<Double> bTrips = baseByWorker.getOrDefault(tag, List.of());
            double pMean = pTrips.stream().mapToDouble(d -> d).average().orElse(0);
            double bMean = bTrips.stream().mapToDouble(d -> d).average().orElse(0);
            System.out.printf("%-5s %-5s  (%9.4f, %9.4f)  (%9.4f, %9.4f)  %5d %8.4f %5d %8.4f%n",
                    tag, patch,
                    dock != null ? dock.x() : 0, dock != null ? dock.y() : 0,
                    dep != null ? dep.x() : 0, dep != null ? dep.y() : 0,
                    pTrips.size(), pMean, bTrips.size(), bMean);

            if (!emPatchByPatch.containsKey(patch)) {
                emPatchByPatch.put(patch, new double[]{0, 0});
                emBaseByPatch.put(patch, new double[]{0, 0});
            }
            for (double d : pTrips) { emPatchByPatch.get(patch)[0] += d; emPatchByPatch.get(patch)[1]++; }
            for (double d : bTrips) { emBaseByPatch.get(patch)[0] += d; emBaseByPatch.get(patch)[1]++; }
        }

        System.out.println();
        System.out.println("=== Per-Patch Comparison: EM vs SC2 (clean-8w profiler) ===");
        System.out.printf("%-5s  %8s %8s %9s  %8s %8s %9s%n",
                "Patch", "SC2-P", "EM-P", "Δ-patch", "SC2-B", "EM-B", "Δ-base");

        double emAllP = 0, emAllB = 0, sc2AllP = 0, sc2AllB = 0;
        int emNP = 0, emNB = 0, sc2NP = 0, sc2NB = 0;

        for (int i = 0; i < PATCHES.size(); i++) {
            String pName = PATCHES.get(i).tag();
            double[] emP = emPatchByPatch.getOrDefault(pName, new double[]{0, 0});
            double[] emB = emBaseByPatch.getOrDefault(pName, new double[]{0, 0});
            double emPM = emP[1] > 0 ? emP[0] / emP[1] : 0;
            double emBM = emB[1] > 0 ? emB[0] / emB[1] : 0;
            double sc2P = sc2PatchMeans[i];
            double sc2B = sc2BaseMeans[i];

            if (sc2P > 0 && emPM > 0) {
                System.out.printf("%-5s  %8.4f %8.4f %+9.4f  %8.4f %8.4f %+9.4f%n",
                        pName, sc2P, emPM, emPM - sc2P, sc2B, emBM, emBM - sc2B);
                emAllP += emP[0]; emNP += (int) emP[1];
                emAllB += emB[0]; emNB += (int) emB[1];
                sc2AllP += sc2P; sc2NP++;
                sc2AllB += sc2B; sc2NB++;
            } else {
                System.out.printf("%-5s  %8s %8.4f       n/a  %8s %8.4f       n/a%n",
                        pName, sc2P > 0 ? String.format("%.4f", sc2P) : "n/a", emPM,
                        sc2B > 0 ? String.format("%.4f", sc2B) : "n/a", emBM);
            }
        }

        System.out.println();
        if (emNP > 0 && sc2NP > 0) {
            double emPMean = emAllP / emNP;
            double emBMean = emAllB / emNB;
            double sc2PMean = sc2AllP / sc2NP;
            double sc2BMean = sc2AllB / sc2NB;
            System.out.printf("Mean (matched patches):%n");
            System.out.printf("  Walk-to-patch: SC2 %.4f  EM %.4f  Δ %+.4f (%+.1f%%)%n",
                    sc2PMean, emPMean, emPMean - sc2PMean, (emPMean - sc2PMean) / sc2PMean * 100);
            System.out.printf("  Walk-to-base:  SC2 %.4f  EM %.4f  Δ %+.4f (%+.1f%%)%n",
                    sc2BMean, emBMean, emBMean - sc2BMean, (emBMean - sc2BMean) / sc2BMean * 100);
        }

        System.out.println();
        System.out.println("=== EM Dock and Deposit Geometry ===");
        for (String tag : workerTags) {
            Point2d dock = firstDock.get(tag);
            Point2d dep = firstDeposit.get(tag);
            if (dock != null && dep != null) {
                double geoDist = dock.distanceTo(dep);
                List<Double> pTrips = patchByWorker.getOrDefault(tag, List.of());
                double steadyMean = pTrips.size() > 1
                        ? pTrips.subList(1, pTrips.size()).stream().mapToDouble(d -> d).average().orElse(0)
                        : 0;
                System.out.printf("%-5s %-5s dock→dep=%.4f  trip1=%.4f  steady=%.4f  Δ(geo-steady)=%+.4f%n",
                        tag, workerPatch.getOrDefault(tag, "?"),
                        geoDist, pTrips.isEmpty() ? 0 : pTrips.get(0), steadyMean,
                        geoDist - steadyMean);
            }
        }
    }
}
