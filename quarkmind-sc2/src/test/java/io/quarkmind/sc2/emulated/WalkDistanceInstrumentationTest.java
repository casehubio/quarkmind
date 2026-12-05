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
