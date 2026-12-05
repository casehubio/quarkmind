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
    void walkDistance_increasesWithSaturation() {
        double dist1wp = meanWalkDistance(8);
        double dist2wp = meanWalkDistance(16);
        double dist3wp = meanWalkDistance(24);

        assertThat(dist2wp).as("2.0 w/p should walk further than 1.0 w/p")
                .isGreaterThan(dist1wp);
        assertThat(dist3wp).as("3.0 w/p should walk further than 2.0 w/p")
                .isGreaterThan(dist2wp);
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void walkDistanceProfile_printsMeanPerSaturation() {
        int[] workerCounts = {8, 12, 16, 24, 36};
        double[] sc2Targets = {2.92, 2.99, 3.48, 4.43, 3.39};
        String[] wpLabels = {"1.0", "1.5", "2.0", "3.0", "4.5"};

        System.out.println("=== EM Walk-to-Patch Distance Profile ===");
        System.out.printf("%-6s | %-8s | %-10s | %-10s | %-8s%n",
                "w/p", "Workers", "EM mean(u)", "SC2 (u)", "Delta(u)");
        System.out.println("-".repeat(55));

        for (int i = 0; i < workerCounts.length; i++) {
            double emMean = meanWalkDistance(workerCounts[i]);
            double delta = emMean - sc2Targets[i];
            System.out.printf("%-6s | %-8d | %10.2f | %10.2f | %+8.2f%n",
                    wpLabels[i], workerCounts[i], emMean, sc2Targets[i], delta);
        }

        System.out.println("\nK_base=" + SimulatedWorker.STEERING_FORCE_CONSTANT
                + ", R=" + SimulatedWorker.STEERING_INTERACTION_RADIUS);
    }


    @Test
    void walkDistance_matchesSC2ProfilerAt1_5and2_0wp() {
        double em1_5 = meanWalkDistance(12);
        double em2_0 = meanWalkDistance(16);

        assertThat(em1_5).as("1.5 w/p walk distance within ±10% of SC2 (2.99u)")
                         .isBetween(2.69, 3.29);
        assertThat(em2_0).as("2.0 w/p walk distance within ±10% of SC2 (3.48u)")
                         .isBetween(3.13, 3.83);
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void steeringParameterSweep() {
        double sc2_1_5wp = 2.99;
        double sc2_2_0wp = 3.48;

        double[] kValues = {0.1, 0.2, 0.3, 0.5, 0.75, 1.0, 1.25, 1.5};
        double[] rValues = {2.0, 3.0, 4.0, 5.0, 6.0};

        record SweepResult(double k, double r, double em1_5, double em2_0,
                           double err1_5, double err2_0, double combinedErr) {}

        List<SweepResult> results = new ArrayList<>();

        double originalK = SimulatedWorker.STEERING_FORCE_CONSTANT;
        double originalR = SimulatedWorker.STEERING_INTERACTION_RADIUS;

        try {
            for (double k : kValues) {
                for (double r : rValues) {
                    SimulatedWorker.STEERING_FORCE_CONSTANT     = k;
                    SimulatedWorker.STEERING_INTERACTION_RADIUS = r;

                    double em1_5 = meanWalkDistance(12);
                    double em2_0 = meanWalkDistance(16);

                    double err1_5   = Math.abs(em1_5 - sc2_1_5wp) / sc2_1_5wp;
                    double err2_0   = Math.abs(em2_0 - sc2_2_0wp) / sc2_2_0wp;
                    double combined = (err1_5 + err2_0) / 2.0;

                    results.add(new SweepResult(k, r, em1_5, em2_0, err1_5, err2_0, combined));
                }
            }
        } finally {
            SimulatedWorker.STEERING_FORCE_CONSTANT     = originalK;
            SimulatedWorker.STEERING_INTERACTION_RADIUS = originalR;
        }

        results.sort(java.util.Comparator.comparingDouble(SweepResult::combinedErr));

        System.out.println("=== Steering Parameter Sweep ===");
        System.out.println("SC2 targets: 1.5 w/p = " + sc2_1_5wp + "u, 2.0 w/p = " + sc2_2_0wp + "u");
        System.out.println("Acceptance: ±10% (1.5 w/p: 2.69-3.29u, 2.0 w/p: 3.13-3.83u)\n");
        System.out.printf("%-6s | %-4s | %-10s | %-10s | %-8s | %-8s | %-8s%n",
                          "K", "R", "EM 1.5w/p", "EM 2.0w/p", "Err 1.5", "Err 2.0", "Combined");
        System.out.println("-".repeat(72));

        for (int i = 0; i < Math.min(15, results.size()); i++) {
            SweepResult s       = results.get(i);
            String      pass1_5 = s.err1_5 <= 0.10 ? " ✓" : "";
            String      pass2_0 = s.err2_0 <= 0.10 ? " ✓" : "";
            System.out.printf("%-6.2f | %-4.1f | %8.2fu | %8.2fu | %6.1f%%%s | %6.1f%%%s | %6.1f%%%n",
                              s.k, s.r, s.em1_5, s.em2_0,
                              s.err1_5 * 100, pass1_5, s.err2_0 * 100, pass2_0, s.combinedErr * 100);
        }

        if (!results.isEmpty()) {
            SweepResult best = results.get(0);
            SimulatedWorker.STEERING_FORCE_CONSTANT     = best.k;
            SimulatedWorker.STEERING_INTERACTION_RADIUS = best.r;
            try {
                double em1_0 = meanWalkDistance(8);
                System.out.printf("%nBest candidate: K=%.2f, R=%.1f%n", best.k, best.r);
                System.out.printf("1.0 w/p check: EM=%.2fu (steering off — should match baseline)%n", em1_0);
            } finally {
                SimulatedWorker.STEERING_FORCE_CONSTANT     = originalK;
                SimulatedWorker.STEERING_INTERACTION_RADIUS = originalR;
            }
        }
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
        for (int t = 0; t < 200; t++) {
            sim.tick(tickCount++ * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
        }

        return trips.stream().mapToDouble(WalkTrip::distance).average().orElse(0);
    }
}
