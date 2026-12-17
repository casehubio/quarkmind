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

}
