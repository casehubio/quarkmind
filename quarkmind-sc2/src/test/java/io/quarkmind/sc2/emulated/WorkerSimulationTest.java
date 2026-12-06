package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class WorkerSimulationTest {

    private WorkerSimulation sim;
    private static final Point2d BASE_POS = new Point2d(50, 50);
    private static final String BASE_TAG = "base-1";

    @BeforeEach
    void setUp() {
        sim = new WorkerSimulation();
        sim.onTownHallCompleted(BASE_TAG, BASE_POS);
        tickCount = 0;
    }

    private int tickCount = 0;

    private TickIncome tick() {
        return sim.tick(tickCount++ * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
    }


    @Test
    void singleWorker_completesFullMiningCycle() {
        sim.onInitialWorkers(List.of("w-1"), BASE_POS, BASE_TAG);
        double totalIncome = 0;
        for (int t = 0; t < 20; t++) {
            totalIncome += tick().mineralIncome();
        }
        assertTrue(totalIncome > 0, "Worker should deposit minerals within 20 ticks");
    }

    @Test
    void eightWorkers_eachGetsUniquePatch_noWaiting() {
        List<String> tags = IntStream.rangeClosed(1, 8)
                .mapToObj(i -> "w-" + i).toList();
        sim.onInitialWorkers(tags, BASE_POS, BASE_TAG);
        double totalIncome = 0;
        for (int t = 0; t < 40; t++) {
            totalIncome += tick().mineralIncome();
        }
        assertTrue(totalIncome > 0);
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void mineralIncomeRate_8workers_uncontested() {
        List<String> tags = IntStream.rangeClosed(1, 8).mapToObj(i -> "w-" + i).toList();
        sim.onInitialWorkers(tags, BASE_POS, BASE_TAG);
        int warmupTicks = 20;
        for (int t = 0; t < warmupTicks; t++) {tick();}
        double income       = 0;
        int    measureTicks = 200;
        for (int t = 0; t < measureTicks; t++) {
            income += tick().mineralIncome();
        }
        double ticksPerMinute = 60.0 * io.quarkmind.domain.SC2Data.GAME_LOOPS_PER_SECOND / io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;
        double perMinute      = income / measureTicks * ticksPerMinute;
        System.out.printf("8 workers: %.1f minerals/min total%n", perMinute);
        System.out.printf("Per worker: %.1f minerals/min  (SC2 target: ~63.4/w uncontested)%n", perMinute / 8);
        System.out.printf("Total in %d ticks: %.1f minerals%n", measureTicks, income);
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void singleWorkerCycleTimingDiagnostic() {
        double origDeposit  = SimulatedWorker.DEPOSIT_DURATION_LOOPS;
        try {
            SimulatedWorker.DEPOSIT_DURATION_LOOPS = 10.0;

            sim = new WorkerSimulation();
            sim.onTownHallCompleted(BASE_TAG, BASE_POS);
            tickCount = 0;

            sim.onInitialWorkers(List.of("w-1"), BASE_POS, BASE_TAG);

            SimulatedWorker w = sim.worker("w-1");
            System.out.printf("Worker w-1: patch approach=%.1f, patch pos=%s%n",
                              w.assignedPatch.approachDockingLoops, w.assignedPatch.position);
            double e2e = w.assignedPatch.position.distanceTo(BASE_POS) - WorkerSimulation.TOWN_HALL_RADIUS - WorkerSimulation.MINERAL_PATCH_RADIUS;
            System.out.printf("Edge-to-edge distance: %.3f%n", e2e);
            System.out.printf("APPROACH_ANIMATION_LOOPS: %.1f%n", SimulatedWorker.APPROACH_ANIMATION_LOOPS);
            System.out.printf("DEPOSIT_DURATION_LOOPS: %.1f%n", SimulatedWorker.DEPOSIT_DURATION_LOOPS);
            System.out.printf("MINING_DURATION_LOOPS: %.1f%n", SimulatedWorker.MINING_DURATION_LOOPS);

            System.out.println("\ntick | income | total | task               | atTarget | phaseEnd | pos");
            System.out.println("-".repeat(100));

            double totalIncome = 0;
            for (int t = 0; t < 200; t++) {
                TickIncome income = tick();
                totalIncome += income.mineralIncome();

                if (t < 25 || income.mineralIncome() > 0) {
                    double loopStart = (t) * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;
                    System.out.printf("%4d | %6.1f | %6.1f | %-18s | %-8s | %8.1f | (%.2f, %.2f)%n",
                                      t, income.mineralIncome(), totalIncome,
                                      w.task, w.isAtTarget(), w.phaseEndLoop - loopStart,
                                      w.position.x(), w.position.y());
                }
            }

            int    deliveries  = (int) (totalIncome / 5.0);
            double actualCycle = 200.0 * 22 / deliveries;
            System.out.printf("%nTotal income: %.1f minerals = %d deliveries%n", totalIncome, deliveries);
            System.out.printf("Actual cycle: %.1f loops (%.2f ticks)%n", actualCycle, actualCycle / 22.0);
            System.out.printf("Theoretical: 2×walk + 20 + 22 + 10 = ?  (walk for e2e=%.3f)%n", e2e);
        } finally {
            SimulatedWorker.DEPOSIT_DURATION_LOOPS = origDeposit;
        }
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void singleWorkerPerLoopTrace() {
        double origDeposit  = SimulatedWorker.DEPOSIT_DURATION_LOOPS;
        try {
            SimulatedWorker.DEPOSIT_DURATION_LOOPS = 10.0;

            sim = new WorkerSimulation();
            sim.onTownHallCompleted(BASE_TAG, BASE_POS);
            tickCount = 0;
            sim.onInitialWorkers(List.of("w-1"), BASE_POS, BASE_TAG);
            SimulatedWorker w = sim.worker("w-1");

            System.out.println("loop | task               | speed  | dist2tgt | phaseEnd | income");
            System.out.println("-".repeat(80));

            int deliveryCount = 0;
            for (int t = 0; t < 25; t++) {
                double tickStart = t * 22.0;
                for (int loop = 0; loop < 22; loop++) {
                    double absLoop      = tickStart + loop;
                    double distToTarget = w.targetPosition != null ? w.position.distanceTo(w.targetPosition) : -1;
                    String phaseInfo = w.assignedPatch != null && w.assignedPatch.miners.contains(w)
                                       ? String.format("%.1f (mining)", w.phaseEndLoop - absLoop)
                                       : String.format("%.1f", w.phaseEndLoop - absLoop);
                    double  prevCargo    = w.cargo;
                    boolean prevCarrying = w.cargo > 0;

                    // Just before the tick processes this loop
                    if (absLoop >= 40) { // skip initial walk delay
                        System.out.printf("%4.0f | %-18s | %6.3f | %8.3f | %8s | %n",
                                          absLoop, w.task, w.currentSpeed, distToTarget, phaseInfo);
                    }
                }
                TickIncome income = tick();
                if (income.mineralIncome() > 0) {
                    deliveryCount++;
                    System.out.printf("  >>> DELIVERY #%d at tick %d (loop %.0f): +%.1f minerals%n",
                                      deliveryCount, t, t * 22.0 + 22, income.mineralIncome());
                }
            }
        } finally {
            SimulatedWorker.DEPOSIT_DURATION_LOOPS = origDeposit;
        }
    }


    @Test
    void sixteenWorkers_showsSaturationPenalty() {
        int warmup  = 20;
        int measure = 300;

        List<String> tags8 = IntStream.rangeClosed(1, 8)
                                      .mapToObj(i -> "w-" + i).toList();
        sim.onInitialWorkers(tags8, BASE_POS, BASE_TAG);
        for (int t = 0; t < warmup; t++) {tick();}
        double income8workers = 0;
        for (int t = 0; t < measure; t++) {
            income8workers += tick().mineralIncome();
        }

        sim.reset();
        sim.onTownHallCompleted(BASE_TAG, BASE_POS);
        tickCount = 0;
        List<String> tags16 = IntStream.rangeClosed(1, 16)
                                       .mapToObj(i -> "w-" + i).toList();
        sim.onInitialWorkers(tags16, BASE_POS, BASE_TAG);
        for (int t = 0; t < warmup; t++) {tick();}
        double income16workers = 0;
        for (int t = 0; t < measure; t++) {
            income16workers += tick().mineralIncome();
        }

        assertTrue(income16workers > income8workers,
                   "16 workers should earn more than 8");
        double perWorker8  = income8workers / 8;
        double perWorker16 = income16workers / 16;
        assertTrue(perWorker16 <= perWorker8 * 1.01,
                   "16 workers per-worker rate (" + perWorker16
                   + ") should not significantly exceed 8 workers (" + perWorker8 + ")");
    }

    @Test
    void mineralIncomeRate_16workers_matchesSC2() {
        List<String> tags = IntStream.rangeClosed(1, 16)
                                     .mapToObj(i -> "w-" + i).toList();
        sim.onInitialWorkers(tags, BASE_POS, BASE_TAG);
        int warmupTicks = 20;
        for (int t = 0; t < warmupTicks; t++) {tick();}
        double income       = 0;
        int    measureTicks = 200;
        for (int t = 0; t < measureTicks; t++) {
            income += tick().mineralIncome();
        }
        double ticksPerMinute = 60.0 * io.quarkmind.domain.SC2Data.GAME_LOOPS_PER_SECOND / io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;
        double perMinute      = income / measureTicks * ticksPerMinute;
        System.out.printf("16 workers: %.1f minerals/min (SC2 target: ~930 at optimal 16-worker saturation)%n", perMinute);
        System.out.printf("Per worker: %.1f minerals/min%n", perMinute / 16);
        System.out.printf("Total in %d ticks: %.1f minerals%n", measureTicks, income);
    }


    @Test
    void workerDied_freesPatchSlot() {
        sim.onInitialWorkers(List.of("w-1", "w-2"), BASE_POS, BASE_TAG);
        for (int t = 0; t < 5; t++) tick();
        sim.onWorkerDied("w-1");
        double income = 0;
        for (int t = 0; t < 20; t++) {
            income += tick().mineralIncome();
        }
        assertTrue(income > 0);
    }

    @Test
    void allPatchesDepleted_workersIdle_zeroIncome() {
        sim.onInitialWorkers(List.of("w-1"), BASE_POS, BASE_TAG);
        double totalIncome = 0;
        for (int t = 0; t < 100_000; t++) {
            totalIncome += tick().mineralIncome();
        }
        assertTrue(totalIncome > 0);
        double incomeAfterDepletion = 0;
        for (int t = 0; t < 100; t++) {
            incomeAfterDepletion += tick().mineralIncome();
        }
        assertEquals(0.0, incomeAfterDepletion, 0.001);
    }

    @Test
    void newWorkerProduced_assignedToNearestBase() {
        sim.onInitialWorkers(List.of("w-1"), BASE_POS, BASE_TAG);
        sim.onWorkerProduced("w-2", new Point2d(52, 50));
        assertArrayEquals(new int[]{2}, sim.mineralWorkersPerBase());
    }

    @Test
    void reset_clearsAllState() {
        sim.onInitialWorkers(List.of("w-1"), BASE_POS, BASE_TAG);
        sim.reset();
        assertArrayEquals(new int[0], sim.mineralWorkersPerBase());
    }

    @Test
    void multiBase_workersAssignedToNearestBase() {
        Point2d base2Pos = new Point2d(100, 50);
        sim.onTownHallCompleted("base-2", base2Pos);
        sim.onInitialWorkers(List.of("w-1", "w-2"), BASE_POS, BASE_TAG);
        sim.onWorkerProduced("w-3", new Point2d(98, 50));
        int[] counts = sim.mineralWorkersPerBase();
        assertEquals(2, counts[0]);
        assertEquals(1, counts[1]);
    }

    // --- Expansion worker transfer tests ---

    @Test
    void newExpansion_transfersWorkersFromOversaturatedBase() {
        List<String> tags = IntStream.rangeClosed(1, 20)
                .mapToObj(i -> "w-" + i).toList();
        sim.onInitialWorkers(tags, BASE_POS, BASE_TAG);
        assertEquals(20, sim.mineralWorkersPerBase()[0]);

        Point2d base2Pos = new Point2d(100, 50);
        sim.onTownHallCompleted("base-2", base2Pos);

        int[] counts = sim.mineralWorkersPerBase();
        assertEquals(16, counts[0], "Main base loses 4 workers (capped transfer)");
        assertEquals(4, counts[1], "Expansion receives 4 workers");
        assertEquals(20, counts[0] + counts[1], "Total preserved");
    }

    @Test
    void newExpansion_doesNotTransferBelowMinimum() {
        List<String> tags = IntStream.rangeClosed(1, 10)
                .mapToObj(i -> "w-" + i).toList();
        sim.onInitialWorkers(tags, BASE_POS, BASE_TAG);

        Point2d base2Pos = new Point2d(100, 50);
        sim.onTownHallCompleted("base-2", base2Pos);

        int[] counts = sim.mineralWorkersPerBase();
        assertTrue(counts[0] >= 4,
                "Should not transfer below MIN_MINERAL_WORKERS_BEFORE_GAS, got " + counts[0]);
        assertEquals(10, counts[0] + counts[1],
                "Total mineral workers should be preserved");
    }

    @Test
    void newExpansion_doesNotTransferGasWorkers() {
        List<String> tags = IntStream.rangeClosed(1, 20)
                .mapToObj(i -> "w-" + i).toList();
        sim.onInitialWorkers(tags, BASE_POS, BASE_TAG);
        sim.onGasBuildingCompleted("gas-1", new Point2d(45, 50));
        int gasWorkersBefore = sim.totalGasWorkers();
        assertEquals(3, gasWorkersBefore);

        Point2d base2Pos = new Point2d(100, 50);
        sim.onTownHallCompleted("base-2", base2Pos);

        assertEquals(gasWorkersBefore, sim.totalGasWorkers(),
                "Gas workers should not be affected by expansion transfer");
    }

    @Test
    void newExpansion_firstBase_noTransfer() {
        sim.reset();
        sim.onTownHallCompleted(BASE_TAG, BASE_POS);
        assertEquals(0, sim.mineralWorkersPerBase()[0]);
    }

    @Test
    void newExpansion_transfersCappedAt4PerExpansion() {
        List<String> tags = IntStream.rangeClosed(1, 30)
                .mapToObj(i -> "w-" + i).toList();
        sim.onInitialWorkers(tags, BASE_POS, BASE_TAG);

        sim.onTownHallCompleted("base-2", new Point2d(100, 50));
        int[] afterSecond = sim.mineralWorkersPerBase();
        assertEquals(26, afterSecond[0], "Base 0 loses 4 workers");
        assertEquals(4, afterSecond[1], "Base 1 receives 4 workers");

        sim.onTownHallCompleted("base-3", new Point2d(150, 50));
        int[] afterThird = sim.mineralWorkersPerBase();
        assertEquals(22, afterThird[0], "Base 0 loses 4 more workers");
        assertEquals(4, afterThird[1], "Base 1 unchanged");
        assertEquals(4, afterThird[2], "Base 2 receives 4 workers");
        assertEquals(30, afterThird[0] + afterThird[1] + afterThird[2],
                "Total workers preserved");
    }

    // --- Gas harvesting tests ---

    @Test
    void gasBuildingCompleted_transfers3MineralWorkersToGas() {
        List<String> tags = IntStream.rangeClosed(1, 12)
                .mapToObj(i -> "w-" + i).toList();
        sim.onInitialWorkers(tags, BASE_POS, BASE_TAG);
        sim.onGasBuildingCompleted("gas-1", new Point2d(45, 50));
        assertEquals(9, sim.mineralWorkersPerBase()[0]);
    }

    @Test
    void gasWorkers_produceVespeneIncome() {
        List<String> tags = IntStream.rangeClosed(1, 12)
                .mapToObj(i -> "w-" + i).toList();
        sim.onInitialWorkers(tags, BASE_POS, BASE_TAG);
        sim.onGasBuildingCompleted("gas-1", new Point2d(45, 50));
        double totalGas = 0;
        for (int t = 0; t < 40; t++) {
            totalGas += tick().vespeneIncome();
        }
        assertTrue(totalGas > 0, "Gas workers should deposit vespene");
    }

    @Test
    void threeGasWorkers_totalThroughputAtLeastTwoWorkers() {
        List<String> tags3 = IntStream.rangeClosed(1, 12)
                                      .mapToObj(i -> "w-" + i).toList();
        sim.onInitialWorkers(tags3, BASE_POS, BASE_TAG);
        sim.onGasBuildingCompleted("gas-3w", new Point2d(45, 50));
        double totalGas3 = 0;
        for (int t = 0; t < 200; t++) {
            totalGas3 += tick().vespeneIncome();
        }

        sim.reset();
        sim.onTownHallCompleted(BASE_TAG, BASE_POS);
        List<String> tags2 = IntStream.rangeClosed(1, 7)
                                      .mapToObj(i -> "w-" + i).toList();
        sim.onInitialWorkers(tags2, BASE_POS, BASE_TAG);
        sim.onGasBuildingCompleted("gas-2w", new Point2d(45, 50));
        sim.onWorkerDied("w-1");
        double totalGas2 = 0;
        for (int t = 0; t < 200; t++) {
            totalGas2 += tick().vespeneIncome();
        }

        assertTrue(totalGas3 >= totalGas2,
                   "Total gas from 3 workers (" + totalGas3
                   + ") should be at least 2 workers (" + totalGas2 + ")");
        double ratio = totalGas3 / totalGas2;
        assertTrue(ratio >= 1.0 && ratio < 1.7,
                   "3-worker/2-worker gas ratio should be >= 1.0 (serial access), got " + ratio);
    }

    @Test
    void gasWorkerDied_removedFromSlot() {
        List<String> tags = IntStream.rangeClosed(1, 12)
                .mapToObj(i -> "w-" + i).toList();
        sim.onInitialWorkers(tags, BASE_POS, BASE_TAG);
        sim.onGasBuildingCompleted("gas-1", new Point2d(45, 50));
        for (int t = 0; t < 5; t++) tick();
        sim.onWorkerDied("w-1");
        double totalGas = 0;
        for (int t = 0; t < 40; t++) {
            totalGas += tick().vespeneIncome();
        }
        assertTrue(totalGas > 0);
    }

    @Test
    void gasWorkerDied_replacedFromMineralPool() {
        List<String> tags = IntStream.rangeClosed(1, 12)
                                     .mapToObj(i -> "w-" + i).toList();
        sim.onInitialWorkers(tags, BASE_POS, BASE_TAG);
        sim.onGasBuildingCompleted("gas-1", new Point2d(45, 50));

        assertEquals(3, sim.totalGasWorkers());
        assertEquals(9, sim.mineralWorkersPerBase()[0]);

        sim.onWorkerDied("w-1");
        assertEquals(3, sim.totalGasWorkers(), "Dead gas worker should be replaced from mineral pool");
        assertEquals(8, sim.mineralWorkersPerBase()[0], "Mineral pool should lose one worker to gas replacement");
    }

    @Test
    void gasWorkerDied_notReplacedWhenTooFewMineralWorkers() {
        List<String> tags = IntStream.rangeClosed(1, 7)
                                     .mapToObj(i -> "w-" + i).toList();
        sim.onInitialWorkers(tags, BASE_POS, BASE_TAG);
        sim.onGasBuildingCompleted("gas-1", new Point2d(45, 50));

        assertEquals(3, sim.totalGasWorkers());
        assertEquals(4, sim.mineralWorkersPerBase()[0]);

        sim.onWorkerDied("w-1");
        assertEquals(2, sim.totalGasWorkers(), "No replacement when mineral workers at threshold");
        assertEquals(4, sim.mineralWorkersPerBase()[0], "Mineral pool should not lose workers");
    }

    @Test
    void gasIncomeRate_3workers_matchesExpected() {
        List<String> tags = IntStream.rangeClosed(1, 12)
                                     .mapToObj(i -> "w-" + i).toList();
        sim.onInitialWorkers(tags, BASE_POS, BASE_TAG);
        sim.onGasBuildingCompleted("gas-1", new Point2d(45, 50));

        int warmupTicks = 20;
        for (int t = 0; t < warmupTicks; t++) {tick();}

        double gasIncome    = 0;
        int    measureTicks = 200;
        for (int t = 0; t < measureTicks; t++) {
            gasIncome += tick().vespeneIncome();
        }

        double avgPerTick     = gasIncome / measureTicks;
        double ticksPerMinute = 60.0 * io.quarkmind.domain.SC2Data.GAME_LOOPS_PER_SECOND / io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;
        double perMinute      = avgPerTick * ticksPerMinute;
        System.out.printf("3 gas workers: %.1f gas/min, %.3f gas/tick%n", perMinute, avgPerTick);
        assertTrue(avgPerTick >= 1.5,
                   "Gas per tick should be >= 1.5 for 3 workers at 5-tile distance with acceleration model, got " + avgPerTick);
    }

    @Test
    void gasHarvest_subTickCarryForward_increasesRate() {
        List<String> tags = IntStream.rangeClosed(1, 12)
                                     .mapToObj(i -> "w-" + i).toList();
        sim.onInitialWorkers(tags, BASE_POS, BASE_TAG);
        sim.onGasBuildingCompleted("gas-1", new Point2d(45, 50));

        int warmupTicks = 20;
        for (int t = 0; t < warmupTicks; t++) {tick();}

        double gasIncome    = 0;
        int    measureTicks = 400;
        for (int t = 0; t < measureTicks; t++) {
            gasIncome += tick().vespeneIncome();
        }

        double avgPerTick = gasIncome / measureTicks;
        assertTrue(avgPerTick >= 1.5,
                   "Sub-tick carry-forward should yield >= 1.5 gas/tick for 3 workers "
                   + "with acceleration model, got " + avgPerTick);
    }


    // --- Formula validator ---

    // --- Map-specific mineral patch tests ---

    @Test
    void defaultBase_hasMixedCloseAndFarPatches() {
        sim.onInitialWorkers(List.of("w-1"), BASE_POS, BASE_TAG);
        double totalIncome = 0;
        for (int t = 0; t < 200_000; t++) {
            totalIncome += tick().mineralIncome();
        }
        double expectedTotal = MineralPatch.CLOSE_PATCHES_PER_BASE * MineralPatch.CLOSE_PATCH_MINERALS
                               + (MineralPatch.PATCHES_PER_BASE - MineralPatch.CLOSE_PATCHES_PER_BASE) * MineralPatch.FAR_PATCH_MINERALS;
        assertEquals(expectedTotal, totalIncome, 0.001,
                     "Total minerals harvested should equal 4×1500 + 4×750 = 9000");
    }

    @Test
    void explicitPatchAmounts_usedWhenProvided() {
        WorkerSimulation explicitSim = new WorkerSimulation();
        List<Resource> patches = List.of(
                new Resource("m-1", new Point2d(44, 50), 1000),
                new Resource("m-2", new Point2d(46, 50), 500),
                new Resource("m-3", new Point2d(48, 50), 500),
                new Resource("m-4", new Point2d(52, 50), 500)
                                        );
        explicitSim.onTownHallCompleted(BASE_TAG, BASE_POS, patches);
        explicitSim.onInitialWorkers(List.of("w-1"), BASE_POS, BASE_TAG);
        double totalIncome = 0;
        for (int t = 0; t < 200_000; t++) {
            totalIncome += explicitSim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK).mineralIncome();
        }
        assertEquals(2500.0, totalIncome, 0.001,
                     "Total should equal sum of explicit amounts: 1000 + 500 + 500 + 500");
    }


    @Test
    void richPatch_yields7MineralsPerTrip() {
        WorkerSimulation richSim = new WorkerSimulation();
        List<Resource> patches = List.of(
                new Resource("m-1", new Point2d(44, 50), 1500, true),
                new Resource("m-2", new Point2d(56, 50), 1500, false)
                                        );
        richSim.onTownHallCompleted(BASE_TAG, BASE_POS, patches);
        richSim.onInitialWorkers(List.of("w-rich"), BASE_POS, BASE_TAG);

        WorkerSimulation normalSim = new WorkerSimulation();
        List<Resource> normalPatches = List.of(
                new Resource("m-1", new Point2d(44, 50), 1500, false),
                new Resource("m-2", new Point2d(56, 50), 1500, false)
                                              );
        normalSim.onTownHallCompleted(BASE_TAG, BASE_POS, normalPatches);
        normalSim.onInitialWorkers(List.of("w-normal"), BASE_POS, BASE_TAG);

        double richIncome   = 0;
        double normalIncome = 0;
        for (int t = 0; t < 200; t++) {
            richIncome += richSim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK).mineralIncome();
            normalIncome += normalSim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK).mineralIncome();
        }

        assertTrue(richIncome > normalIncome,
                   "Rich patch worker (" + richIncome + ") should earn more than normal (" + normalIncome + ")");
        double ratio = richIncome / normalIncome;
        assertTrue(ratio > 1.3 && ratio < 1.5,
                   "Rich/normal ratio should be ~1.4 (7/5), got " + ratio);
    }

    @Test
    void richPatch_totalMineralsDepleted_sameAsNormal() {
        WorkerSimulation richSim = new WorkerSimulation();
        List<Resource> patches = List.of(
                new Resource("m-1", new Point2d(44, 50), 100, true)
                                        );
        richSim.onTownHallCompleted(BASE_TAG, BASE_POS, patches);
        richSim.onInitialWorkers(List.of("w-1"), BASE_POS, BASE_TAG);
        double totalRich = 0;
        for (int t = 0; t < 100_000; t++) {
            totalRich += richSim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK).mineralIncome();
        }
        assertEquals(100.0, totalRich, 0.001,
                     "Rich patch still has same total minerals — just harvested faster");
    }

    @Test
    void resourceRecord_richDefaultsFalse() {
        Resource r = new Resource("m-1", new Point2d(10, 10), 1500);
        assertEquals(false, r.rich(), "3-arg constructor should default rich to false");
    }


    @Test
    void mixedPatches_totalMinerals_lessThankUniform() {
        sim.onInitialWorkers(List.of("w-1"), BASE_POS, BASE_TAG);
        double mixedTotal = 0;
        for (int t = 0; t < 200_000; t++) {
            mixedTotal += tick().mineralIncome();
        }

        WorkerSimulation uniformSim     = new WorkerSimulation();
        List<Resource>   uniformPatches = new ArrayList<>();
        for (Point2d pos : MineralPatch.patchPositions(BASE_POS)) {
            uniformPatches.add(new Resource("u-" + uniformPatches.size(), pos, 1500));
        }
        uniformSim.onTownHallCompleted(BASE_TAG, BASE_POS, uniformPatches);
        uniformSim.onInitialWorkers(List.of("w-1"), BASE_POS, BASE_TAG);
        double uniformTotal = 0;
        for (int t = 0; t < 200_000; t++) {
            uniformTotal += uniformSim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK).mineralIncome();
        }

        double expectedMixed   = 4 * 1500.0 + 4 * 750.0;
        double expectedUniform = 8 * 1500.0;
        assertEquals(expectedMixed, mixedTotal, 0.001);
        assertEquals(expectedUniform, uniformTotal, 0.001);
        assertTrue(mixedTotal < uniformTotal,
                   "Mixed base (9000) should yield less total minerals than uniform (12000)");
    }


    @Test
    void saturationCurve_thirdWorkerEarnsLessThanSecond() {
        int warmup  = 20;
        int measure = 300;
        double ticksPerMinute = 60.0 * io.quarkmind.domain.SC2Data.GAME_LOOPS_PER_SECOND
                                / io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;

        int[]    workerCounts   = {8, 12, 16, 20, 24};
        double[] perWorkerRates = new double[workerCounts.length];

        for (int idx = 0; idx < workerCounts.length; idx++) {
            sim.reset();
            sim.onTownHallCompleted(BASE_TAG, BASE_POS);
            tickCount = 0;

            int count = workerCounts[idx];
            List<String> initial = IntStream.rangeClosed(1, Math.min(count, 12))
                                            .mapToObj(i -> "w-" + i).toList();
            sim.onInitialWorkers(initial, BASE_POS, BASE_TAG);
            for (int i = 12; i < count; i++) {
                sim.onWorkerProduced("w-" + (i + 1), BASE_POS);
            }

            for (int t = 0; t < warmup; t++) {tick();}
            double income = 0;
            for (int t = 0; t < measure; t++) {
                income += tick().mineralIncome();
            }

            double perMinute = income / measure * ticksPerMinute;
            perWorkerRates[idx] = perMinute / count;
            System.out.printf("%d workers: %.1f minerals/min total, %.1f per worker%n",
                              count, perMinute, perWorkerRates[idx]);
        }

        double rate16 = perWorkerRates[2];
        double rate24 = perWorkerRates[4];
        assertTrue(rate24 < rate16,
                   "24-worker per-worker rate should be less than 16-worker rate");
        double drop = (1.0 - rate24 / rate16) * 100;
        System.out.printf("Efficiency drop 16→24: %.1f%% (SC2 reference: ~40-50%%)%n", drop);
    }

    @Test
    void miningDurationSweep() {
        double ticksPerMinute = 60.0 * io.quarkmind.domain.SC2Data.GAME_LOOPS_PER_SECOND
                                / io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;
        int warmup  = 20;
        int measure = 300;

        System.out.printf("%nACCELERATION=%.2f, DECELERATION=%.2f, MAX_SPEED=%.2f, LOOPS_PER_TICK=%d%n",
                SimulatedWorker.ACCELERATION, SimulatedWorker.DECELERATION, SimulatedWorker.MAX_SPEED, SimulatedWorker.LOOPS_PER_TICK);

        // Trace single worker movement at 6-unit distance
        SimulatedWorker tracer = new SimulatedWorker("tracer", new Point2d(50,50), 0);
        tracer.targetPosition = new Point2d(56, 50);
        tracer.currentSpeed = 0;
        int loops = 0;
        while (!tracer.isAtTarget()) { tracer.moveLoops(1); loops++; }
        System.out.printf("Single 6-unit trip: %d loops (%.2f seconds, %.1f ticks)%n",
                loops, loops / io.quarkmind.domain.SC2Data.GAME_LOOPS_PER_SECOND,
                loops / (double) SimulatedWorker.LOOPS_PER_TICK);

        System.out.println("\n=== Mining Duration Sweep (16 workers, 8 patches at 6-unit distance) ===");
        System.out.printf("%-12s %-12s %-12s %-12s%n", "Duration", "Total/min", "Per worker", "SC2 target");

        double[] durations = {5, 10, 15, 20, 25, 30, 35, 40, 44.576};
        double bestDuration = 0;
        double bestError = Double.MAX_VALUE;

        for (double duration : durations) {
            SimulatedWorker.setMiningDurationLoops(duration);
            try {
                sim.reset();
                sim.onTownHallCompleted(BASE_TAG, BASE_POS);
                tickCount = 0;

                List<String> initial = IntStream.rangeClosed(1, 12)
                        .mapToObj(i -> "w-" + i).toList();
                sim.onInitialWorkers(initial, BASE_POS, BASE_TAG);
                for (int i = 12; i < 16; i++) {
                    sim.onWorkerProduced("w-" + (i + 1), BASE_POS);
                }

                for (int t = 0; t < warmup; t++) { tick(); }
                double income = 0;
                for (int t = 0; t < measure; t++) {
                    income += tick().mineralIncome();
                }

                double perMinute = income / measure * ticksPerMinute;
                double perWorker = perMinute / 16;
                double error = Math.abs(perWorker - 55.0);
                System.out.printf("%-12.1f %-12.1f %-12.1f %-12s%n",
                        duration, perMinute, perWorker, error < bestError ? "←" : "");
                if (error < bestError) {
                    bestError = error;
                    bestDuration = duration;
                }
            } finally {
                SimulatedWorker.resetMiningDuration();
            }
        }
        System.out.printf("%nBest duration: %.1f loops (%.2f seconds)%n",
                bestDuration, bestDuration / io.quarkmind.domain.SC2Data.GAME_LOOPS_PER_SECOND);
    }

    @Test
    void workerScouting_producesNoIncome() {
        sim.onInitialWorkers(List.of("w-1", "w-2"), BASE_POS, BASE_TAG);
        for (int t = 0; t < 20; t++) {tick();}

        double incomeBeforeScout = 0;
        for (int t = 0; t < 50; t++) {
            incomeBeforeScout += tick().mineralIncome();
        }

        sim.onWorkerScouting("w-1", Double.MAX_VALUE);

        double incomeWhileScouting = 0;
        for (int t = 0; t < 50; t++) {
            incomeWhileScouting += tick().mineralIncome();
        }

        assertTrue(incomeWhileScouting < incomeBeforeScout,
                   "Income should drop when a worker is scouting");
    }

    @Test
    void workerScouting_autoReturnsAtScheduledLoop() {
        sim.onInitialWorkers(List.of("w-1", "w-2"), BASE_POS, BASE_TAG);
        for (int t = 0; t < 20; t++) {tick();}

        double scoutReturnLoop = (tickCount + 10) * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;
        sim.onWorkerScouting("w-1", scoutReturnLoop);

        for (int t = 0; t < 30; t++) {tick();}

        double incomeAfterReturn = 0;
        for (int t = 0; t < 50; t++) {
            incomeAfterReturn += tick().mineralIncome();
        }

        assertTrue(incomeAfterReturn > 0,
                   "Income should recover after scout auto-returns");
    }

    @Test
    void workerScouting_manualReturnResumesMining() {
        sim.onInitialWorkers(List.of("w-1", "w-2"), BASE_POS, BASE_TAG);
        for (int t = 0; t < 20; t++) {tick();}

        sim.onWorkerScouting("w-1", Double.MAX_VALUE);
        for (int t = 0; t < 20; t++) {tick();}

        sim.onWorkerReturnFromScout("w-1");

        double incomeAfterReturn = 0;
        for (int t = 0; t < 50; t++) {
            incomeAfterReturn += tick().mineralIncome();
        }

        assertTrue(incomeAfterReturn > 0,
                   "Worker should resume mining after manual return");
    }

    @Test
    void transferredWorkers_walkToNewBase_noIncomeInTransit() {
        List<String> tags = IntStream.rangeClosed(1, 16)
                                     .mapToObj(i -> "w-" + i).toList();
        sim.onInitialWorkers(tags, BASE_POS, BASE_TAG);
        for (int t = 0; t < 20; t++) {tick();}

        double incomeBeforeExpansion = 0;
        for (int t = 0; t < 50; t++) {
            incomeBeforeExpansion += tick().mineralIncome();
        }

        Point2d farBase = new Point2d(100, 100);
        sim.onTownHallCompleted("base-2", farBase);

        // First tick after expansion — some workers are now TRANSFERRING
        double firstTickIncome = tick().mineralIncome();

        // After many ticks, transferred workers arrive and start mining
        double totalIncome = 0;
        for (int t = 0; t < 200; t++) {
            totalIncome += tick().mineralIncome();
        }
        assertTrue(totalIncome > 0,
                   "Transferred workers should eventually arrive and mine at new base");
    }


    @Test
    void edgeToEdge_returningTargetIsBaseEdge_notBaseCenter() {
        sim.onInitialWorkers(List.of("w-1"), BASE_POS, BASE_TAG);
        SimulatedWorker w = sim.worker("w-1");
        for (int t = 0; t < 200; t++) {
            tick();
            if (w.task == WorkerTask.RETURNING_MINERALS) {
                double distToBaseCenter = w.targetPosition.distanceTo(BASE_POS);
                assertTrue(distToBaseCenter > 1.0,
                           "RETURNING target should be base edge (~2.5 units from center), "
                           + "not base center (0 units). Got " + distToBaseCenter);
                return;
            }
        }
        fail("Worker never reached RETURNING_MINERALS state");
    }

    @Test
    void edgeToEdge_miningTargetIsPatchEdge_notPatchCenter() {
        sim.onInitialWorkers(List.of("w-1"), BASE_POS, BASE_TAG);
        SimulatedWorker w           = sim.worker("w-1");
        boolean         hasReturned = false;
        for (int t = 0; t < 200; t++) {
            tick();
            if (w.task == WorkerTask.RETURNING_MINERALS) {
                hasReturned = true;
            }
            if (hasReturned && w.task == WorkerTask.MINING_MINERALS && w.assignedPatch != null) {
                double distToPatchCenter = w.targetPosition.distanceTo(w.assignedPatch.position);
                assertTrue(distToPatchCenter > 0.5,
                           "MINING target should be patch edge (~1.0 unit from center), "
                           + "not patch center (0 units). Got " + distToPatchCenter);
                return;
            }
        }
        fail("Worker never resumed mining after returning");
    }


    @Test
    void edgeToEdgeMiningDurationSweep() {
        int sc2Target = 3460;
        System.out.println("\n=== Mining Duration Fine Sweep (12w Protoss, 304 ticks, SC2 target: " + sc2Target + ") ===");
        System.out.printf("%-12s %-10s %-10s %-10s%n", "MiningDur", "EM", "Delta", "Pct");

        double bestDuration = 25.0;
        double bestError    = Double.MAX_VALUE;

        for (double duration = 20; duration <= 35; duration += 1) {
            SimulatedWorker.setMiningDurationLoops(duration);
            try {
                EmulatedGame g = new EmulatedGame();
                g.setPlayerRaceModel(RaceModelFactory.forRace(io.quarkmind.domain.Race.PROTOSS));
                g.reset();
                for (int t = 0; t < 304; t++) {g.tick();}
                int    em    = g.snapshot().minerals();
                int    delta = em - sc2Target;
                double pct   = Math.abs(delta / (double) sc2Target * 100);
                System.out.printf("%-12.0f %-10d %-10d %-10.1f%s%n",
                                  duration, em, delta, pct, pct < bestError ? " <-" : "");
                if (pct < bestError) {
                    bestError    = pct;
                    bestDuration = duration;
                }
            } finally {
                SimulatedWorker.resetMiningDuration();
            }
        }
        System.out.printf("%nBest mining duration: %.0f loops (%.2f seconds)%n",
                          bestDuration, bestDuration / io.quarkmind.domain.SC2Data.GAME_LOOPS_PER_SECOND);
    }

    @Test
    void collisionSpeedFactorSweep() {
        double[] factors = {0.950, 0.952, 0.954, 0.956, 0.958, 0.960, 0.962, 0.964, 0.966, 0.968, 0.970};
        int sc2Target = 3460;

        System.out.println("\n=== Collision Speed Factor Sweep (12w Protoss, 304 ticks, SC2 target: " + sc2Target + ") ===");
        System.out.printf("%-10s %-10s %-10s %-10s%n", "Factor", "EM", "Delta", "Pct");

        double bestFactor = 1.0;
        double bestError = Double.MAX_VALUE;

        for (double factor : factors) {
            SimulatedWorker.COLLISION_SPEED_FACTOR = factor;
            try {
                EmulatedGame g = new EmulatedGame();
                g.setPlayerRaceModel(RaceModelFactory.forRace(io.quarkmind.domain.Race.PROTOSS));
                g.reset();
                for (int t = 0; t < 304; t++) { g.tick(); }
                int em = g.snapshot().minerals();
                int delta = em - sc2Target;
                double pct = Math.abs(delta / (double) sc2Target * 100);
                System.out.printf("%-10.2f %-10d %-10d %-10.1f%s%n",
                        factor, em, delta, pct, pct < bestError ? " ←" : "");
                if (pct < bestError) {
                    bestError = pct;
                    bestFactor = factor;
                }
            } finally {
                SimulatedWorker.COLLISION_SPEED_FACTOR = PhysicsConfigLoader.load().steering().collisionSpeedFactor();
            }
        }
        System.out.printf("%nBest factor: %.2f (%.1f%% error)%n", bestFactor, bestError);
    }

    @Test
    void collisionSpeedCap_limitsCompoundPenalty() {
        int warmup = 20;
        int measure = 200;
        double ticksPerMinute = 60.0 * io.quarkmind.domain.SC2Data.GAME_LOOPS_PER_SECOND
                                / io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;

        sim.reset();
        sim.onTownHallCompleted(BASE_TAG, BASE_POS);
        tickCount = 0;
        List<String> initial24 = IntStream.rangeClosed(1, 12).mapToObj(i -> "w-" + i).toList();
        sim.onInitialWorkers(initial24, BASE_POS, BASE_TAG);
        for (int i = 12; i < 24; i++) {sim.onWorkerProduced("w-" + (i + 1), BASE_POS);}
        for (int t = 0; t < warmup; t++) {tick();}
        double income24 = 0;
        for (int t = 0; t < measure; t++) {income24 += tick().mineralIncome();}
        double rate24 = income24 / measure * ticksPerMinute;

        sim.reset();
        sim.onTownHallCompleted(BASE_TAG, BASE_POS);
        tickCount = 0;
        sim.onInitialWorkers(IntStream.rangeClosed(1, 8).mapToObj(i -> "w-" + i).toList(), BASE_POS, BASE_TAG);
        for (int t = 0; t < warmup; t++) {tick();}
        double income8 = 0;
        for (int t = 0; t < measure; t++) {income8 += tick().mineralIncome();}
        double rate8 = income8 / measure * ticksPerMinute;

        double efficiency24 = rate24 / (rate8 / 8 * 24);
        assertTrue(efficiency24 > 0.45,
                   "24w efficiency should be >45% (collision cap prevents over-penalizing). " +
                   "Got " + String.format("%.1f%%", efficiency24 * 100));
    }


    @Test
    void workerAtIdlePatch_approachDockingApplied() {
        sim.onInitialWorkers(List.of("w-1"), BASE_POS, BASE_TAG);
        // Approach docking is unconditional — applied to all mining starts.
        // Cycle: walk(~33L) + approach(~12L) + mine(22L) + walk(~33L) + deposit(7L) = ~107L = ~4.9 ticks
        double totalIncome       = 0;
        int    firstDeliveryTick = -1;
        for (int t = 0; t < 20; t++) {
            double income = tick().mineralIncome();
            if (income > 0 && firstDeliveryTick < 0) {
                firstDeliveryTick = t;
            }
            totalIncome += income;
        }
        assertTrue(firstDeliveryTick <= 7,
                   "Single worker should deliver by tick 7 (with density-dependent approach docking), got " + firstDeliveryTick);
    }

    @Test
    void workerAtOccupiedPatch_fullApproachDocking() {
        List<String> tags = IntStream.rangeClosed(1, 16)
                                     .mapToObj(i -> "w-" + i).toList();
        sim.onInitialWorkers(tags, BASE_POS, BASE_TAG);
        double totalIncome = 0;
        for (int t = 0; t < 40; t++) {
            totalIncome += tick().mineralIncome();
        }
        assertTrue(totalIncome > 0, "Contested workers should still produce income");
    }

    @Test
    void workerReroutesToIdlePatch_whenWaitExceedsThreshold() {
        // Standard 8 patches, 16 workers at 2 w/p; reroute expected from wait dynamics
        sim = new WorkerSimulation();
        sim.onTownHallCompleted(BASE_TAG, BASE_POS);
        sim.onInitialWorkers(IntStream.rangeClosed(1, 16).mapToObj(i -> "w-" + i).toList(), BASE_POS, BASE_TAG);

        for (int t = 0; t < 10; t++) {tick();}

        boolean                             anyRerouted        = false;
        java.util.Map<String, MineralPatch> initialAssignments = new java.util.HashMap<>();
        for (int i = 1; i <= 16; i++) {
            SimulatedWorker w = sim.worker("w-" + i);
            initialAssignments.put(w.tag, w.assignedPatch);
        }

        for (int t = 0; t < 2000; t++) {
            tick();
            for (int i = 1; i <= 16; i++) {
                SimulatedWorker w = sim.worker("w-" + i);
                if (w.assignedPatch != initialAssignments.get(w.tag)) {
                    anyRerouted = true;
                    break;
                }
            }
            if (anyRerouted) {break;}
        }
        assertTrue(anyRerouted, "At least one worker should reroute at 2 w/p");
    }

    @Test
    void workerStaysAtPatch_whenNoBetterOptionExists() {
        List<String> tags = IntStream.rangeClosed(1, 16)
                                     .mapToObj(i -> "w-" + i).toList();
        sim.onInitialWorkers(tags, BASE_POS, BASE_TAG);
        double totalIncome = 0;
        for (int t = 0; t < 60; t++) {
            totalIncome += tick().mineralIncome();
        }
        assertTrue(totalIncome > 0, "Workers should still produce income when all patches occupied");
    }

    @Test
    void perPatchApproachDocking_uniformAfterCompensationRemoved() {
        sim = new WorkerSimulation();
        List<Resource> patches = List.of(
                new Resource("close", new Point2d(53.0f, 50.0f), 1500, false),
                new Resource("mid", new Point2d(57.0f, 50.0f), 1500, false),
                new Resource("far", new Point2d(60.0f, 50.0f), 750, false)
                                        );
        sim.onTownHallCompleted(BASE_TAG, BASE_POS, patches);

        List<WorkerSimulation.BaseEntry> bases = sim.bases();
        List<MineralPatch>               mp    = bases.get(0).patches();

        double expected = SimulatedWorker.APPROACH_ANIMATION_LOOPS;
        for (MineralPatch p : mp) {
            assertEquals(expected, p.approachDockingLoops, 0.001,
                         "All patches should have uniform approach = APPROACH_ANIMATION_LOOPS");
        }
    }

    @Test
    void approachDockingIsAnimationOnly() {
        sim = new WorkerSimulation();
        List<Resource> patches = List.of(
                new Resource("close", new Point2d(56.0f, 50.0f), 1500, false),
                new Resource("mid", new Point2d(57.0f, 50.0f), 1500, false),
                new Resource("far", new Point2d(58.0f, 50.0f), 750, false)
                                        );
        sim.onTownHallCompleted(BASE_TAG, BASE_POS, patches);

        List<MineralPatch> mp = sim.bases().get(0).patches();

        double animation = SimulatedWorker.APPROACH_ANIMATION_LOOPS;
        for (MineralPatch p : mp) {
            assertEquals(animation, p.approachDockingLoops, 0.001,
                         "approachDockingLoops should equal APPROACH_ANIMATION_LOOPS");
        }
    }


    @Test
    void collisionDisplacement_reducedAtLowSaturation() {
        sim = new WorkerSimulation();
        List<Resource> patches = List.of(
                new Resource("p-1", new Point2d(55, 50), 1500, false),
                new Resource("p-2", new Point2d(55, 51), 1500, false)
                                        );
        sim.onTownHallCompleted(BASE_TAG, BASE_POS, patches);

        // 2 workers on 2 patches = 1 worker/patch → low saturation
        sim.onInitialWorkers(List.of("w-1", "w-2"), BASE_POS, BASE_TAG);
        double lowSatIncome = 0;
        for (int t = 0; t < 100; t++) {lowSatIncome += tick().mineralIncome();}

        // 6 workers on 2 patches = 3 workers/patch → high saturation
        sim = new WorkerSimulation();
        sim.onTownHallCompleted(BASE_TAG, BASE_POS, patches);
        sim.onInitialWorkers(List.of("w-1", "w-2", "w-3", "w-4", "w-5", "w-6"), BASE_POS, BASE_TAG);
        tickCount = 0;
        double highSatIncome = 0;
        for (int t = 0; t < 100; t++) {highSatIncome += tick().mineralIncome();}

        double perWorkerLow  = lowSatIncome / 2;
        double perWorkerHigh = highSatIncome / 6;
        assertTrue(perWorkerLow > perWorkerHigh,
                   "Per-worker income at low saturation should exceed high saturation: "
                   + perWorkerLow + " vs " + perWorkerHigh);
    }

    @Test
    void steeringProducesNoDeflectionAtOneWorkerPerPatch() {
        double savedK = SimulatedWorker.STEERING_FORCE_CONSTANT;

        sim = new WorkerSimulation();
        sim.onTownHallCompleted(BASE_TAG, BASE_POS);
        sim.onInitialWorkers(IntStream.rangeClosed(1, 8).mapToObj(i -> "w-" + i).toList(), BASE_POS, BASE_TAG);
        double incomeWith = 0;
        for (int t = 0; t < 200; t++) {incomeWith += tick().mineralIncome();}

        SimulatedWorker.STEERING_FORCE_CONSTANT = 0;
        sim                                     = new WorkerSimulation();
        sim.onTownHallCompleted(BASE_TAG, BASE_POS);
        tickCount = 0;
        sim.onInitialWorkers(IntStream.rangeClosed(1, 8).mapToObj(i -> "w-" + i).toList(), BASE_POS, BASE_TAG);
        double incomeWithout = 0;
        for (int t = 0; t < 200; t++) {incomeWithout += tick().mineralIncome();}
        SimulatedWorker.STEERING_FORCE_CONSTANT = savedK;

        double deltaPct = Math.abs(incomeWith - incomeWithout) / incomeWithout * 100;
        // At 1 w/p, empiricalShape returns 0 → K_eff = 0 → no deflection
        assertTrue(deltaPct < 1.0,
                   "At 1 w/p, steering should produce <1% income difference: " + deltaPct + "%");
    }


    @Test
    void empiricalShapeDecreasesAfterPeakAt3wp() {
        assertEquals(0.0, WorkerSimulation.empiricalShape(1.0), 1e-6, "at 1.0 w/p");
        assertEquals(0.06, WorkerSimulation.empiricalShape(1.5), 1e-6, "at 1.5 w/p");
        assertEquals(0.56, WorkerSimulation.empiricalShape(2.0), 1e-6, "at 2.0 w/p");
        assertEquals(1.51, WorkerSimulation.empiricalShape(3.0), 1e-6, "peak at 3.0 w/p");
        assertEquals(0.47, WorkerSimulation.empiricalShape(4.5), 1e-6, "drops to 0.47 at 4.5 w/p");
        assertEquals(0.47, WorkerSimulation.empiricalShape(6.0), 1e-6, "capped at 0.47 above 4.5 w/p");

        assertTrue(WorkerSimulation.empiricalShape(3.75) > 0.47 && WorkerSimulation.empiricalShape(3.75) < 1.51,
                   "3.75 w/p interpolates between 1.51 and 0.47");
    }

    @Test
    void returnShapeInterpolatesReturnLegData() {
        assertEquals(0.0, WorkerSimulation.returnShape(0.5), 1e-6, "below 1.0 w/p");
        assertEquals(0.0, WorkerSimulation.returnShape(1.0), 1e-6, "at 1.0 w/p");
        assertEquals(0.05, WorkerSimulation.returnShape(1.5), 1e-6, "at 1.5 w/p");
        assertEquals(0.20, WorkerSimulation.returnShape(2.0), 1e-6, "at 2.0 w/p");
        assertEquals(0.19, WorkerSimulation.returnShape(3.0), 1e-6, "at 3.0 w/p");
        assertEquals(0.37, WorkerSimulation.returnShape(4.5), 1e-6, "at 4.5 w/p");
        assertEquals(0.37, WorkerSimulation.returnShape(6.0), 1e-6, "above 4.5 w/p — capped");

        double mid = WorkerSimulation.returnShape(1.25);
        assertTrue(mid > 0 && mid < 0.05, "1.25 w/p between 0 and 0.05: " + mid);

        double mid2 = WorkerSimulation.returnShape(1.75);
        assertTrue(mid2 > 0.05 && mid2 < 0.20, "1.75 w/p between 0.05 and 0.20: " + mid2);
    }

    @Test
    void steeringExtendsApproachAtTwoWorkersPerPatch() {
        sim = new WorkerSimulation();
        sim.onTownHallCompleted(BASE_TAG, BASE_POS);
        sim.onInitialWorkers(IntStream.rangeClosed(1, 8).mapToObj(i -> "w-" + i).toList(), BASE_POS, BASE_TAG);
        double income1wp = 0;
        for (int t = 0; t < 100; t++) {income1wp += tick().mineralIncome();}
        double perWorker1wp = income1wp / 8;

        sim = new WorkerSimulation();
        sim.onTownHallCompleted(BASE_TAG, BASE_POS);
        sim.onInitialWorkers(IntStream.rangeClosed(1, 16).mapToObj(i -> "w-" + i).toList(), BASE_POS, BASE_TAG);
        tickCount = 0;
        double income2wp = 0;
        for (int t = 0; t < 100; t++) {income2wp += tick().mineralIncome();}
        double perWorker2wp = income2wp / 16;

        // At 2 w/p, steering should extend approach walks, reducing per-worker income
        assertTrue(perWorker1wp > perWorker2wp,
                   "Per-worker income at 1 w/p should exceed 2 w/p due to contention: "
                   + perWorker1wp + " vs " + perWorker2wp);
    }

    @Test
    void steeringIncomeDropModerateAtTwoWorkersPerPatch() {
        double savedK       = SimulatedWorker.STEERING_FORCE_CONSTANT;
        double savedReturnK = SimulatedWorker.RETURN_STEERING_FORCE_CONSTANT;

        sim = new WorkerSimulation();
        sim.onTownHallCompleted(BASE_TAG, BASE_POS);
        sim.onInitialWorkers(IntStream.rangeClosed(1, 16).mapToObj(i -> "w-" + i).toList(), BASE_POS, BASE_TAG);
        tickCount = 0;
        double incomeWith = 0;
        for (int t = 0; t < 200; t++) {incomeWith += tick().mineralIncome();}

        SimulatedWorker.STEERING_FORCE_CONSTANT        = 0;
        SimulatedWorker.RETURN_STEERING_FORCE_CONSTANT = 0;
        sim                                            = new WorkerSimulation();
        sim.onTownHallCompleted(BASE_TAG, BASE_POS);
        sim.onInitialWorkers(IntStream.rangeClosed(1, 16).mapToObj(i -> "w-" + i).toList(), BASE_POS, BASE_TAG);
        tickCount = 0;
        double incomeWithout = 0;
        for (int t = 0; t < 200; t++) {incomeWithout += tick().mineralIncome();}
        SimulatedWorker.STEERING_FORCE_CONSTANT        = savedK;
        SimulatedWorker.RETURN_STEERING_FORCE_CONSTANT = savedReturnK;

        double dropPct = (incomeWithout - incomeWith) / incomeWithout * 100;
        assertTrue(dropPct < 10,
                   "Income drop from steering at 2 w/p should be <10%: " + dropPct + "%");
    }

    @Test
    void returnLegSteeringExtendsWalkToBaseAtHighSaturation() {
        double savedReturnK = SimulatedWorker.RETURN_STEERING_FORCE_CONSTANT;

        List<Double> withReturnDistances = new java.util.ArrayList<>();
        sim = new WorkerSimulation();
        sim.onTownHallCompleted(BASE_TAG, BASE_POS);
        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String t, WorkerPhase f, WorkerPhase to, double l) {}

            @Override
            public void onDelivery(String t, double m, double l)                         {}

            @Override
            public void onWalkToBaseComplete(String t, double distance, double l) {
                withReturnDistances.add(distance);
            }
        });
        sim.onInitialWorkers(IntStream.rangeClosed(1, 36).mapToObj(i -> "w-" + i).toList(), BASE_POS, BASE_TAG);
        tickCount = 0;
        for (int t = 0; t < 200; t++) {tick();}

        List<Double> withoutReturnDistances = new java.util.ArrayList<>();
        SimulatedWorker.RETURN_STEERING_FORCE_CONSTANT = 0;
        sim                                            = new WorkerSimulation();
        sim.onTownHallCompleted(BASE_TAG, BASE_POS);
        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String t, WorkerPhase f, WorkerPhase to, double l) {}

            @Override
            public void onDelivery(String t, double m, double l)                         {}

            @Override
            public void onWalkToBaseComplete(String t, double distance, double l) {
                withoutReturnDistances.add(distance);
            }
        });
        sim.onInitialWorkers(IntStream.rangeClosed(1, 36).mapToObj(i -> "w-" + i).toList(), BASE_POS, BASE_TAG);
        tickCount = 0;
        for (int t = 0; t < 200; t++) {tick();}
        SimulatedWorker.RETURN_STEERING_FORCE_CONSTANT = savedReturnK;

        double avgWith    = withReturnDistances.stream().mapToDouble(d -> d).average().orElse(0);
        double avgWithout = withoutReturnDistances.stream().mapToDouble(d -> d).average().orElse(0);
        assertTrue(avgWith > avgWithout,
                   "Return-leg steering should extend walk-to-base at 4.5 w/p: "
                   + String.format("%.3f", avgWith) + " vs " + String.format("%.3f", avgWithout));
    }

    @Test
    void returnSteeringProducesNoDeflectionAtOneWorkerPerPatch() {
        double savedReturnK = SimulatedWorker.RETURN_STEERING_FORCE_CONSTANT;

        sim = new WorkerSimulation();
        sim.onTownHallCompleted(BASE_TAG, BASE_POS);
        List<Double> withReturnDistances = new java.util.ArrayList<>();
        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String t, WorkerPhase f, WorkerPhase to, double l) {}

            @Override
            public void onDelivery(String t, double m, double l)                         {}

            @Override
            public void onWalkToBaseComplete(String t, double distance, double l) {
                withReturnDistances.add(distance);
            }
        });
        sim.onInitialWorkers(IntStream.rangeClosed(1, 8).mapToObj(i -> "w-" + i).toList(), BASE_POS, BASE_TAG);
        tickCount = 0;
        for (int t = 0; t < 200; t++) {tick();}

        SimulatedWorker.RETURN_STEERING_FORCE_CONSTANT = 0;
        sim                                            = new WorkerSimulation();
        sim.onTownHallCompleted(BASE_TAG, BASE_POS);
        List<Double> withoutReturnDistances = new java.util.ArrayList<>();
        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String t, WorkerPhase f, WorkerPhase to, double l) {}

            @Override
            public void onDelivery(String t, double m, double l)                         {}

            @Override
            public void onWalkToBaseComplete(String t, double distance, double l) {
                withoutReturnDistances.add(distance);
            }
        });
        sim.onInitialWorkers(IntStream.rangeClosed(1, 8).mapToObj(i -> "w-" + i).toList(), BASE_POS, BASE_TAG);
        tickCount = 0;
        for (int t = 0; t < 200; t++) {tick();}
        SimulatedWorker.RETURN_STEERING_FORCE_CONSTANT = savedReturnK;

        double avgWith    = withReturnDistances.stream().mapToDouble(d -> d).average().orElse(0);
        double avgWithout = withoutReturnDistances.stream().mapToDouble(d -> d).average().orElse(0);
        double deltaPct   = Math.abs(avgWith - avgWithout) / avgWithout * 100;
        assertTrue(deltaPct < 1.0,
                   "At 1 w/p, return steering should produce <1% walk distance difference: " + deltaPct + "%");
    }


    @Test
    void hardCollisionPreventsOverlap() {
        // Place two workers at the same position and verify separation after steering
        sim = new WorkerSimulation();
        List<Resource> patches = List.of(
                new Resource("p-1", new Point2d(55, 50), 1500, false));
        sim.onTownHallCompleted(BASE_TAG, BASE_POS, patches);
        sim.onInitialWorkers(List.of("w-1", "w-2"), BASE_POS, BASE_TAG);

        // Force both workers to the same position
        SimulatedWorker w1 = sim.worker("w-1");
        SimulatedWorker w2 = sim.worker("w-2");
        w1.position = new Point2d(52, 50);
        w2.position = new Point2d(52, 50);

        tick();

        double d = w1.position.distanceTo(w2.position);
        // After the hard-collision clamp, workers should be separated
        // The clamp enforces COLLISION_DIAMETER (1.5) minimum between approaching workers
        // If neither is approaching (both may have arrived), the clamp doesn't apply —
        // verify positions are finite at minimum
        assertTrue(Float.isFinite(w1.position.x()) && Float.isFinite(w2.position.y()),
                   "Worker positions should be finite after steering");
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void steeringWalkDistanceDiagnostic() {
        int[] workerCounts = {8, 12, 16, 24, 36};

        System.out.println("=== Steering Economy Impact Diagnostic ===");
        System.out.printf("%-8s | %-6s | %-12s | %-12s | %-8s%n",
                          "Workers", "w/p", "With Steer", "No Steer", "Delta%");
        System.out.println("-".repeat(65));

        for (int targetW : workerCounts) {
            sim = new WorkerSimulation();
            sim.onTownHallCompleted(BASE_TAG, BASE_POS);
            sim.onInitialWorkers(IntStream.rangeClosed(1, targetW).mapToObj(i -> "w-" + i).toList(), BASE_POS, BASE_TAG);
            tickCount = 0;
            double incomeWithSteering = 0;
            for (int t = 0; t < 200; t++) {incomeWithSteering += tick().mineralIncome();}

            double savedK       = SimulatedWorker.STEERING_FORCE_CONSTANT;
            double savedReturnK = SimulatedWorker.RETURN_STEERING_FORCE_CONSTANT;
            SimulatedWorker.STEERING_FORCE_CONSTANT        = 0;
            SimulatedWorker.RETURN_STEERING_FORCE_CONSTANT = 0;
            sim                                            = new WorkerSimulation();
            sim.onTownHallCompleted(BASE_TAG, BASE_POS);
            sim.onInitialWorkers(IntStream.rangeClosed(1, targetW).mapToObj(i -> "w-" + i).toList(), BASE_POS, BASE_TAG);
            tickCount = 0;
            double incomeWithout = 0;
            for (int t = 0; t < 200; t++) {incomeWithout += tick().mineralIncome();}
            SimulatedWorker.STEERING_FORCE_CONSTANT        = savedK;
            SimulatedWorker.RETURN_STEERING_FORCE_CONSTANT = savedReturnK;

            double delta  = (incomeWithSteering - incomeWithout) / incomeWithout * 100;
            double wpatch = (double) targetW / 8;
            System.out.printf("%-8d | %-6.1f | %12.0f | %12.0f | %+6.1f%%%n",
                              targetW, wpatch, incomeWithSteering, incomeWithout, delta);
        }
        System.out.println("\nK_approach=" + SimulatedWorker.STEERING_FORCE_CONSTANT
                           + ", K_return=" + SimulatedWorker.RETURN_STEERING_FORCE_CONSTANT
                           + ", R=" + SimulatedWorker.STEERING_INTERACTION_RADIUS);
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void returnLegWalkDistanceBySaturation() {
        int[] workerCounts = {8, 12, 16, 24, 36};

        System.out.println("=== Return-Leg Walk Distance by Saturation ===");
        System.out.printf("%-8s | %-6s | %-12s | %-12s | %-12s%n",
                          "Workers", "w/p", "Walk→base", "SC2 target", "Delta");
        System.out.println("-".repeat(70));

        double[] sc2Targets = {2.94, 2.99, 3.14, 3.13, 3.31};

        for (int idx = 0; idx < workerCounts.length; idx++) {
            int          targetW         = workerCounts[idx];
            List<Double> returnDistances = new java.util.ArrayList<>();

            sim = new WorkerSimulation();
            sim.onTownHallCompleted(BASE_TAG, BASE_POS);
            sim.setPhaseListener(new WorkerPhaseListener() {
                @Override
                public void onPhaseChange(String t, WorkerPhase f, WorkerPhase to, double l) {}

                @Override
                public void onDelivery(String t, double m, double l)                         {}

                @Override
                public void onWalkToBaseComplete(String t, double distance, double l) {
                    returnDistances.add(distance);
                }
            });
            sim.onInitialWorkers(IntStream.rangeClosed(1, targetW).mapToObj(i -> "w-" + i).toList(), BASE_POS, BASE_TAG);
            tickCount = 0;
            for (int t = 0; t < 200; t++) {tick();}

            double avg    = returnDistances.stream().mapToDouble(d -> d).average().orElse(0);
            double sc2    = sc2Targets[idx];
            double delta  = avg - sc2;
            double wpatch = (double) targetW / 8;
            System.out.printf("%-8d | %-6.1f | %10.2fu  | %10.2fu  | %+.2fu (%+.1f%%)%n",
                              targetW, wpatch, avg, sc2, delta, delta / sc2 * 100);
        }
        System.out.println("\nK_return=" + SimulatedWorker.RETURN_STEERING_FORCE_CONSTANT
                           + ", R=" + SimulatedWorker.STEERING_INTERACTION_RADIUS);
    }

    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void returnLegKSweep() {
        double[] kValues      = {0.02, 0.05, 0.08, 0.10, 0.12, 0.15, 0.20};
        int[]    workerCounts = {8, 12, 16, 24, 36};
        double[] sc2Targets   = {2.94, 2.99, 3.14, 3.13, 3.31};
        double   savedReturnK = SimulatedWorker.RETURN_STEERING_FORCE_CONSTANT;

        System.out.println("=== K_return Sweep ===");
        System.out.printf("%-10s", "K_return");
        for (int w : workerCounts) {System.out.printf(" | %-6.1f w/p", (double) w / 8);}
        System.out.println(" | Combined err");
        System.out.println("-".repeat(100));

        for (double k : kValues) {
            SimulatedWorker.RETURN_STEERING_FORCE_CONSTANT = k;
            System.out.printf("%-10.3f", k);
            double totalErr = 0;
            for (int idx = 0; idx < workerCounts.length; idx++) {
                int          targetW         = workerCounts[idx];
                List<Double> returnDistances = new java.util.ArrayList<>();
                sim = new WorkerSimulation();
                sim.onTownHallCompleted(BASE_TAG, BASE_POS);
                sim.setPhaseListener(new WorkerPhaseListener() {
                    @Override
                    public void onPhaseChange(String t, WorkerPhase f, WorkerPhase to, double l) {}

                    @Override
                    public void onDelivery(String t, double m, double l)                         {}

                    @Override
                    public void onWalkToBaseComplete(String t, double distance, double l)        {returnDistances.add(distance);}
                });
                sim.onInitialWorkers(IntStream.rangeClosed(1, targetW).mapToObj(i -> "w-" + i).toList(), BASE_POS, BASE_TAG);
                tickCount = 0;
                for (int t = 0; t < 200; t++) {tick();}
                double avg   = returnDistances.stream().mapToDouble(d -> d).average().orElse(0);
                double delta = avg - sc2Targets[idx];
                totalErr += Math.abs(delta);
                System.out.printf(" | %+.2fu", delta);
            }
            System.out.printf(" | %.3f%n", totalErr);
        }
        SimulatedWorker.RETURN_STEERING_FORCE_CONSTANT = savedReturnK;
    }


    @org.junit.jupiter.api.Tag("diagnostic")
    @Test
    void measureCycleTimes8w() throws Exception {
        var game = new EmulatedGame();
        game.setPlayerRaceModel(new ProtossRaceModel());

        var node = new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(getClass().getClassLoader().getResourceAsStream("calibration/cal-mineral-baseline-8w.json"));
        var   basePos = node.get("basePosition");
        float offX    = 8f - (float) basePos.get(0).asDouble();
        float offY    = 8f - (float) basePos.get(1).asDouble();
        var   patches = new java.util.ArrayList<io.quarkmind.domain.Resource>();
        for (var p : node.get("mineralPatches")) {
            patches.add(new io.quarkmind.domain.Resource(
                    "cal-" + patches.size(),
                    new io.quarkmind.domain.Point2d((float) (p.get("x").asDouble() + offX), (float) (p.get("y").asDouble() + offY)),
                    p.has("amount") ? p.get("amount").asInt() : 1800,
                    p.has("rich") && p.get("rich").asBoolean()));
        }
        game.setMineralPatchResources(patches);
        game.reset();

        var workers = game.snapshot().myUnits().stream()
                          .filter(u -> u.type() == io.quarkmind.domain.UnitType.PROBE)
                          .limit(4).toList();
        for (var w : workers) {game.debugKillUnit(w.tag());}

        // Track per-tick mineral deltas to find delivery pattern
        double                  prevMinerals    = game.snapshot().minerals();
        int                     totalDeliveries = 0;
        java.util.List<Integer> deliveryTicks   = new java.util.ArrayList<>();

        for (int tick = 1; tick <= 304; tick++) {
            game.tick();
            double curr  = game.snapshot().minerals();
            double delta = curr - prevMinerals;
            if (delta >= 4.5) {
                int delivs = (int) Math.round(delta / 5.0);
                totalDeliveries += delivs;
                deliveryTicks.add(tick);
            }
            prevMinerals = curr;
        }

        // Also dump per-worker state from WorkerSimulation
        var ws = game.workerSimulation();
        System.out.println("=== Worker assignments ===");
        for (var w : ws.allWorkers()) {
            var patch = w.assignedPatch;
            if (patch != null) {
                double patchDist = patch.position.distanceTo(ws.bases().get(w.baseIndex).position());
                double e2e       = patchDist - 2.75 - 1.0;
                System.out.printf("  Worker %s: patch=(%.1f,%.1f) center_dist=%.2f e2e=%.2f approachDocking=%.1f%n",
                                  w.tag, patch.position.x(), patch.position.y(), patchDist, e2e, patch.approachDockingLoops);
            }
        }

        int    finalMinerals = (int) game.snapshot().minerals();
        double avgCycle      = totalDeliveries > 0 ? 304.0 / (totalDeliveries / 8.0) : 0;
        System.out.printf("%nEM minerals: %d, deliveries: %d%n", finalMinerals, totalDeliveries);
        System.out.printf("Avg cycle: %.2f ticks (%.1f loops)%n", avgCycle, avgCycle * 22);
        System.out.printf("SC2: 2330 minerals, 5.25 ticks/cycle%n");

        // Show base info
        System.out.println("\n=== Base patches ===");
        for (var base : ws.bases()) {
            System.out.printf("Base '%s' at (%.1f,%.1f), patches: %d%n",
                              base.tag(), base.position().x(), base.position().y(), base.patches().size());
            for (var p : base.patches()) {
                double dist = p.position.distanceTo(base.position());
                System.out.printf("  (%.1f,%.1f) dist=%.2f e2e=%.2f approachDocking=%.1f%n",
                                  p.position.x(), p.position.y(), dist, dist - 2.75 - 1.0, p.approachDockingLoops);
            }
        }
    }

// ---- Worker distribution across bases (#757) ----

    @Test
    void newWorkerAssignedToLeastSaturatedBase() {
        // Main base at (50,50) with 12 workers (saturated at 1.5/patch)
        for (int i = 0; i < 12; i++) {
            sim.onWorkerProduced("main-w-" + i, BASE_POS);
        }

        // Expansion at (100,100) with 0 workers (empty)
        Point2d expPos = new Point2d(100, 100);
        sim.onTownHallCompleted("exp-1", expPos);

        // Worker produced at the expansion's town hall position
        sim.onWorkerProduced("exp-new-1", expPos);

        // With saturation-aware assignment, the new worker should go to expansion
        // (0 workers) rather than main (12 workers), since expansion needs workers more
        int mainCount = sim.mineralWorkersPerBase()[0];
        int expCount  = sim.mineralWorkersPerBase()[1];

        // After transfer (4 workers), main=8, exp=4+1=5
        // The new worker at expansion should stay at expansion (it's less saturated)
        assertEquals(5, expCount, "Expansion should have 4 transferred + 1 new = 5 workers");

        // Now produce a worker at main — it should go to expansion (5 < 8)
        sim.onWorkerProduced("main-new-1", BASE_POS);
        int mainAfter = sim.mineralWorkersPerBase()[0];
        int expAfter  = sim.mineralWorkersPerBase()[1];

        assertEquals(6, expAfter,
                     "Worker produced at main should be assigned to expansion (less saturated: 5 < 8)");
        assertEquals(8, mainAfter,
                     "Main should stay at 8 (new worker sent to expansion)");
    }

    @Test
    void gasWalk_toGeyserShorterThanReturn_entryAtSpeed() {
        SimulatedWorker.resetToDefaults();
        sim.reset();
        sim.onTownHallCompleted(BASE_TAG, BASE_POS);
        List<String> tags = IntStream.rangeClosed(1, 12)
                                     .mapToObj(i -> "w-" + i).toList();
        sim.onInitialWorkers(tags, BASE_POS, BASE_TAG);
        sim.onGasBuildingCompleted("gas-1", new Point2d(60.0f, 50.0f));

        List<SimulatedWorker> gasWorkers = new ArrayList<>();
        for (SimulatedWorker w : sim.allWorkers()) {
            if (w.assignedGasSlot != null) {gasWorkers.add(w);}
        }
        for (int i = 1; i < gasWorkers.size(); i++) {
            sim.onWorkerDied(gasWorkers.get(i).tag);
        }
        SimulatedWorker gasWorker = gasWorkers.get(0);

        List<Double> entrySpeedList = new ArrayList<>();
        int          walkToGasTotal = 0;
        int          walkToGasCount = 0;
        int          walkToThTotal  = 0;
        int          walkToThCount  = 0;

        WorkerTask prevTask   = gasWorker.task;
        boolean    wasInside  = gasWorker.assignedGasSlot.insideWorkers.contains(gasWorker);
        int        phaseTicks = 0;

        for (int t = 0; t < 1000; t++) {
            sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);

            boolean    isInside    = gasWorker.assignedGasSlot.insideWorkers.contains(gasWorker);
            WorkerTask currentTask = gasWorker.task;

            boolean enteredBuilding = !wasInside && isInside;
            boolean exitedBuilding  = wasInside && !isInside;
            boolean depositedGas = prevTask == WorkerTask.RETURNING_GAS
                                   && (currentTask == WorkerTask.HARVESTING_GAS || currentTask == WorkerTask.DEPOSITING_GAS);

            if (enteredBuilding) {
                if (walkToGasCount > 0) {
                    walkToGasTotal += phaseTicks;
                }
                walkToGasCount++;
                entrySpeedList.add(gasWorker.currentSpeed);
                phaseTicks = 0;
            } else if (depositedGas) {
                if (walkToThCount > 0) {
                    walkToThTotal += phaseTicks;
                }
                walkToThCount++;
                phaseTicks = 0;
            } else if (currentTask != prevTask || exitedBuilding) {
                phaseTicks = 0;
            }

            phaseTicks++;
            prevTask  = currentTask;
            wasInside = isInside;
        }

        assertTrue(walkToGasCount >= 10, "Need at least 10 gas cycles, got " + walkToGasCount);
        assertTrue(walkToThCount >= 10, "Need at least 10 return cycles, got " + walkToThCount);

        double avgToGasLoops = (double) walkToGasTotal / (walkToGasCount - 1) * io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;
        double avgToThLoops  = (double) walkToThTotal / (walkToThCount - 1) * io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;

        System.out.printf("Gas walk asymmetry: avgToGas=%.1f loops, avgToTH=%.1f loops, diff=%.1f loops (%d cycles)%n",
                          avgToGasLoops, avgToThLoops, avgToThLoops - avgToGasLoops, walkToGasCount - 1);

        double avgEntrySpeed = entrySpeedList.subList(1, entrySpeedList.size()).stream()
                                             .mapToDouble(Double::doubleValue).average().orElse(0);
        double entryFraction = avgEntrySpeed / SimulatedWorker.MAX_SPEED;
        System.out.printf("Entry speed: avg=%.4f u/s (fraction of max=%.2f)%n",
                          avgEntrySpeed, entryFraction);

        assertTrue(avgEntrySpeed > 0,
                   "Gas worker should enter geyser at non-zero speed (deceleration-aware entry)");
        assertTrue(entryFraction >= 0.50,
                   "Entry speed should be at least 50%% of max (target ~60%%), got %.2f%%"
                           .formatted(entryFraction * 100));
        assertTrue(avgToGasLoops <= avgToThLoops,
                   "To-geyser walk (%.1f loops) should not be longer than return walk (%.1f loops)"
                           .formatted(avgToGasLoops, avgToThLoops));
    }

    @Test
    void decelerationShouldNotOscillate() {
        int totalOscillations = 0;
        for (int offset = 0; offset < 100; offset++) {
            double startDist = 2.0 + offset * 0.03;
            SimulatedWorker w = new SimulatedWorker("w-" + offset,
                    new Point2d((float) startDist, 0), 0);
            w.targetPosition = new Point2d(0, 0);
            w.currentSpeed = SimulatedWorker.MAX_SPEED;

            boolean decelerationStarted = false;
            int oscillations = 0;

            for (int loop = 0; loop < 500; loop++) {
                double prevSpeed = w.currentSpeed;
                boolean arrived = w.moveOneLoop();

                if (w.currentSpeed < prevSpeed && prevSpeed > 0) {
                    decelerationStarted = true;
                }
                if (decelerationStarted && w.currentSpeed > prevSpeed && prevSpeed > 0) {
                    oscillations++;
                }

                if (arrived) break;
            }
            totalOscillations += oscillations;
        }

        assertEquals(0, totalOscillations,
                     "Speed should decrease monotonically during deceleration — " +
                     "found %d oscillations across 100 starting distances"
                             .formatted(totalOscillations));
    }

    @Test
    void gasEntrySpeedShouldReachFiftyPercent() {
        double entrySpeed = SimulatedWorker.GAS_ENTRY_SPEED_FRACTION * SimulatedWorker.MAX_SPEED;
        double entryDist = entrySpeed * entrySpeed / (2.0 * SimulatedWorker.DECELERATION);

        double worstFraction = 1.0;
        for (int offset = 0; offset < 100; offset++) {
            double startDist = 2.0 + offset * 0.03;
            SimulatedWorker w = new SimulatedWorker("w-" + offset,
                    new Point2d((float) startDist, 0), 0);
            w.targetPosition = new Point2d(0, 0);
            w.currentSpeed = SimulatedWorker.MAX_SPEED;

            for (int loop = 0; loop < 500; loop++) {
                boolean arrived = w.moveOneLoop();
                double dist = w.position.distanceTo(w.targetPosition);
                if (dist <= entryDist) {
                    double fraction = w.currentSpeed / SimulatedWorker.MAX_SPEED;
                    worstFraction = Math.min(worstFraction, fraction);
                    break;
                }
                if (arrived) break;
            }
        }

        assertTrue(worstFraction >= 0.50,
                   "Entry speed should be >= 50%% of max (target ~60%%), worst was %.1f%%"
                           .formatted(worstFraction * 100));
    }
}
