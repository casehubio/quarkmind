package io.quarkmind.sc2.replay;

import hu.scelight.sc2.rep.factory.RepContent;
import hu.scelight.sc2.rep.factory.RepParserEngine;
import hu.scelight.sc2.rep.model.Replay;
import hu.scelightapi.sc2.rep.model.trackerevents.IPlayerStatsEvent;
import hu.scelightapi.sc2.rep.model.trackerevents.ITrackerEvents;
import io.quarkmind.domain.GameState;
import io.quarkmind.domain.Race;
import io.quarkmind.domain.SC2Data;
import io.quarkmind.sc2.emulated.EmulatedGame;
import io.quarkmind.sc2.emulated.RaceModelFactory;
import io.quarkmind.sc2.intent.TimedIntent;
import io.quarkmind.sc2.mock.ReplaySimulatedGame;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/**
 * Decomposes vespeneCollectionRate MAPE into income-source vs rate-algorithm
 * components. Answers: is the 35% floor from mining the wrong amount of gas,
 * or from converting correct income into the wrong rate?
 *
 * Refs #639
 */
@Tag("diagnostic")
class VespeneRateDecompositionTest {

    private static final Path ORACLE_DIR = Path.of(
            "../quarkmind-classifier/data/replay_packs/blizzard_ladder/4.9.3_oracle/restored");
    private static final double LOOPS_PER_MINUTE = 60.0 * SC2Data.GAME_LOOPS_PER_SECOND;
    private static final int TICKS_PER_MINUTE =
            (int) (60 * SC2Data.GAME_LOOPS_PER_SECOND / SC2Data.LOOPS_PER_TICK);
    private static final int[] CHECKPOINTS_MIN = {3, 5, 7};
    private static final int TICK_LIMIT = TICKS_PER_MINUTE * 8;
    private static final float GAS_PER_WORKER_PER_MIN = 34.0f;

    static boolean oracleExists() {
        if (!Files.isDirectory(ORACLE_DIR)) return false;
        try (var stream = Files.list(ORACLE_DIR)) {
            return stream.anyMatch(p -> p.toString().endsWith(".SC2Replay"));
        } catch (Exception e) { return false; }
    }

    record GtStatsAtLoop(int loop, int totalVespeneMined, int vespeneCollRate) {}

    record PerReplayDecomposition(
            String replayName, int playerId, Race race,
            double[] gtTotalMinedAtCp, double[] emCumulativeGasAtCp,
            int[] gtRateAtCp, int[] emEmaRateAtCp, int[] emSimpleWindowRateAtCp,
            int[] emGasWorkerCountAtCp, int[] emGasSlotCountAtCp) {}

    @Test
    @EnabledIf("oracleExists")
    void decomposeVespeneRateMape() throws IOException {
        List<Path> replays;
        try (var stream = Files.list(ORACLE_DIR)) {
            replays = stream.filter(p -> p.toString().endsWith(".SC2Replay"))
                    .sorted().toList();
        }

        List<PerReplayDecomposition> results = new ArrayList<>();

        for (Path replayPath : replays) {
            Replay replay;
            try {
                replay = RepParserEngine.parseReplay(replayPath,
                        EnumSet.of(RepContent.TRACKER_EVENTS, RepContent.DETAILS));
            } catch (Exception e) { continue; }
            if (replay == null || replay.details == null || replay.trackerEvents == null) continue;
            if (replay.details.getPlayerList().length < 2) continue;

            for (int playerId = 1; playerId <= 2; playerId++) {
                try {
                    results.add(runDecomposition(replayPath, replay, playerId));
                } catch (Exception e) { /* skip */ }
            }
        }

        System.out.printf("=== Vespene Rate MAPE Decomposition (#639) ===%n");
        System.out.printf("Player runs: %d%n%n", results.size());

        printDecompositionTable(results);
        printDirectionAnalysis(results);
        printPerRaceBreakdown(results);
        printWorstReplays(results);
    }

    @Test
    @EnabledIf("oracleExists")
    void sweepGasPerWorkerConstant() throws IOException {
        List<Path> replays;
        try (var stream = Files.list(ORACLE_DIR)) {
            replays = stream.filter(p -> p.toString().endsWith(".SC2Replay"))
                    .sorted().toList();
        }

        float[] constants = {30, 34, 38, 40, 42, 44, 48, 54, 60};
        int ci = CHECKPOINTS_MIN.length - 1;

        System.out.println("=== GAS_PER_WORKER_PER_MIN Sweep (#639) ===\n");
        System.out.printf("%-12s | %-12s | %-14s | %-14s | %-10s | %-10s%n",
                "Constant", "Income MAPE", "Rate(EMA) MAPE", "Rate(SW) MAPE",
                "Avg Workers", "Income Bias");
        System.out.println("-".repeat(85));

        for (float constant : constants) {
            List<PerReplayDecomposition> results = new ArrayList<>();

            for (Path replayPath : replays) {
                Replay replay;
                try {
                    replay = RepParserEngine.parseReplay(replayPath,
                            EnumSet.of(RepContent.TRACKER_EVENTS, RepContent.DETAILS));
                } catch (Exception e) { continue; }
                if (replay == null || replay.details == null || replay.trackerEvents == null) continue;
                if (replay.details.getPlayerList().length < 2) continue;

                for (int playerId = 1; playerId <= 2; playerId++) {
                    try {
                        results.add(runDecomposition(replayPath, replay, playerId, constant));
                    } catch (Exception e) { /* skip */ }
                }
            }

            double gtIncomeSum = 0, incomeAbsErr = 0, incomeBias = 0;
            double gtRateSum = 0, emaRateAbsErr = 0, swRateAbsErr = 0;
            double totalWorkers = 0;

            for (var r : results) {
                gtIncomeSum += r.gtTotalMinedAtCp[ci];
                incomeAbsErr += Math.abs(r.gtTotalMinedAtCp[ci] - r.emCumulativeGasAtCp[ci]);
                incomeBias += r.emCumulativeGasAtCp[ci] - r.gtTotalMinedAtCp[ci];
                gtRateSum += r.gtRateAtCp[ci];
                emaRateAbsErr += Math.abs(r.gtRateAtCp[ci] - r.emEmaRateAtCp[ci]);
                swRateAbsErr += Math.abs(r.gtRateAtCp[ci] - r.emSimpleWindowRateAtCp[ci]);
                totalWorkers += r.emGasWorkerCountAtCp[ci];
            }

            int n = results.size();
            System.out.printf("%-12.0f | %11.1f%% | %13.1f%% | %13.1f%% | %10.1f | %+10.1f%n",
                    constant,
                    gtIncomeSum > 0 ? incomeAbsErr / gtIncomeSum * 100 : 0,
                    gtRateSum > 0 ? emaRateAbsErr / gtRateSum * 100 : 0,
                    gtRateSum > 0 ? swRateAbsErr / gtRateSum * 100 : 0,
                    n > 0 ? totalWorkers / n : 0,
                    n > 0 ? incomeBias / n : 0);
        }
    }

    private PerReplayDecomposition runDecomposition(
            Path replayPath, Replay replay, int playerId) {
        return runDecomposition(replayPath, replay, playerId, GAS_PER_WORKER_PER_MIN);
    }

    private PerReplayDecomposition runDecomposition(
            Path replayPath, Replay replay, int playerId, float gasPerWorkerPerMin) {

        List<GtStatsAtLoop> gtStats = extractGtStats(replay, playerId);
        ReplaySimulatedGame groundTruth = new ReplaySimulatedGame(replayPath, playerId);
        List<TimedIntent> intents = TrackerIntentExtractor.extract(replayPath, playerId);
        Race race = TrackerIntentExtractor.resolvePlayerRace(replay, playerId);

        EmulatedGame emulated = new EmulatedGame();
        emulated.setPlayerRaceModel(RaceModelFactory.forRace(race));
        groundTruth.reset();
        emulated.setMineralPatchResources(groundTruth.getMineralPatches());
        emulated.resetForHarness();

        int intentCursor = 0;

        double[] gtTotalMinedAtCp = new double[CHECKPOINTS_MIN.length];
        double[] emCumulativeGasAtCp = new double[CHECKPOINTS_MIN.length];
        int[] gtRateAtCp = new int[CHECKPOINTS_MIN.length];
        int[] emEmaRateAtCp = new int[CHECKPOINTS_MIN.length];
        int[] emSimpleWindowRateAtCp = new int[CHECKPOINTS_MIN.length];
        int[] emGasWorkerCountAtCp = new int[CHECKPOINTS_MIN.length];
        int[] emGasSlotCountAtCp = new int[CHECKPOINTS_MIN.length];

        double prevEmCumulativeGas = 0;
        int prevEmGasLoop = 0;
        double emSimpleWindowRate = 0;

        int gtStatsCursor = 0;

        for (int tick = 0; tick < TICK_LIMIT && !groundTruth.isComplete(); tick++) {
            long windowEnd = (long) (tick + 1) * SC2Data.LOOPS_PER_TICK;
            int currentLoop = (tick + 1) * SC2Data.LOOPS_PER_TICK;

            emulated.tick();
            groundTruth.tick();

            GameState gt = groundTruth.snapshot();

            emulated.processDeferredTrainIntents();
            emulated.processDeferredResearchIntents();

            while (intentCursor < intents.size() && intents.get(intentCursor).loop() < windowEnd) {
                emulated.applyIntent(intents.get(intentCursor));
                intentCursor++;
            }

            int gtGasRate = gt.playerEconomy().vespeneCollectionRate();
            int estimatedGasWorkers = gtGasRate > 0
                    ? Math.max(1, Math.round(gtGasRate / gasPerWorkerPerMin)) : 0;
            emulated.syncTotalGasWorkers(estimatedGasWorkers);

            while (gtStatsCursor < gtStats.size()
                    && gtStats.get(gtStatsCursor).loop() <= currentLoop) {
                GtStatsAtLoop s = gtStats.get(gtStatsCursor);
                double emGasNow = emulated.cumulativeGasIncome();
                int elapsedLoops = s.loop() - prevEmGasLoop;
                if (elapsedLoops > 0 && prevEmGasLoop > 0) {
                    double deltaGas = emGasNow - prevEmCumulativeGas;
                    emSimpleWindowRate = (int) (deltaGas / elapsedLoops * LOOPS_PER_MINUTE);
                }
                prevEmCumulativeGas = emGasNow;
                prevEmGasLoop = s.loop();
                gtStatsCursor++;
            }

            for (int i = 0; i < CHECKPOINTS_MIN.length; i++) {
                if (tick == CHECKPOINTS_MIN[i] * TICKS_PER_MINUTE - 1) {
                    GameState em = emulated.snapshot();
                    GtStatsAtLoop nearestGt = findNearestGtStats(gtStats, currentLoop);

                    gtTotalMinedAtCp[i] = nearestGt != null ? nearestGt.totalVespeneMined() : 0;
                    emCumulativeGasAtCp[i] = emulated.cumulativeGasIncome();
                    gtRateAtCp[i] = gt.playerEconomy().vespeneCollectionRate();
                    emEmaRateAtCp[i] = em.playerEconomy().vespeneCollectionRate();
                    emSimpleWindowRateAtCp[i] = (int) emSimpleWindowRate;
                    emGasWorkerCountAtCp[i] = emulated.totalGasWorkers();
                    emGasSlotCountAtCp[i] = emulated.gasSlotCount();
                }
            }
        }

        return new PerReplayDecomposition(
                replayPath.getFileName().toString(), playerId, race,
                gtTotalMinedAtCp, emCumulativeGasAtCp,
                gtRateAtCp, emEmaRateAtCp, emSimpleWindowRateAtCp,
                emGasWorkerCountAtCp, emGasSlotCountAtCp);
    }

    private List<GtStatsAtLoop> extractGtStats(Replay replay, int playerId) {
        List<GtStatsAtLoop> result = new ArrayList<>();
        for (var event : replay.trackerEvents.events) {
            if (event.getId() != ITrackerEvents.ID_PLAYER_STATS) continue;
            if (event.getPlayerId() == null || event.getPlayerId() != playerId) continue;
            if (event.getLoop() > TICK_LIMIT * SC2Data.LOOPS_PER_TICK) break;

            IPlayerStatsEvent ps = (IPlayerStatsEvent) event;
            int totalGas = safe(ps.getGasCurrent())
                    + safe(ps.getGasUsedInCurrentArmy()) + safe(ps.getGasUsedInCurrentEcon())
                    + safe(ps.getGasUsedInCurrentTech())
                    + safe(ps.getGasUsedInProgressArmy()) + safe(ps.getGasUsedInProgressEcon())
                    + safe(ps.getGasUsedInProgressTech())
                    + safe(ps.getGasLostArmy()) + safe(ps.getGasLostEcon())
                    + safe(ps.getGasLostTech());
            result.add(new GtStatsAtLoop(event.getLoop(), totalGas, safe(ps.getGasCollRate())));
        }
        return result;
    }

    private GtStatsAtLoop findNearestGtStats(List<GtStatsAtLoop> stats, int loop) {
        GtStatsAtLoop best = null;
        int bestDist = Integer.MAX_VALUE;
        for (GtStatsAtLoop s : stats) {
            int dist = Math.abs(s.loop() - loop);
            if (dist < bestDist) {
                bestDist = dist;
                best = s;
            }
        }
        return best;
    }

    private void printDecompositionTable(List<PerReplayDecomposition> results) {
        System.out.println("=== Error Decomposition by Checkpoint ===\n");
        System.out.printf("%-12s | %-14s | %-14s | %-14s | %-10s%n",
                "Checkpoint", "Income MAPE", "Rate(EMA) MAPE", "Rate(SW) MAPE", "Diagnosis");
        System.out.println("-".repeat(75));

        for (int ci = 0; ci < CHECKPOINTS_MIN.length; ci++) {
            double gtIncomeSum = 0, emIncomeSum = 0, incomeAbsErr = 0;
            double gtRateSum = 0, emEmaRateSum = 0, emSwRateSum = 0;
            double emaRateAbsErr = 0, swRateAbsErr = 0;

            for (var r : results) {
                gtIncomeSum += r.gtTotalMinedAtCp[ci];
                emIncomeSum += r.emCumulativeGasAtCp[ci];
                incomeAbsErr += Math.abs(r.gtTotalMinedAtCp[ci] - r.emCumulativeGasAtCp[ci]);

                gtRateSum += r.gtRateAtCp[ci];
                emEmaRateSum += r.emEmaRateAtCp[ci];
                emSwRateSum += r.emSimpleWindowRateAtCp[ci];
                emaRateAbsErr += Math.abs(r.gtRateAtCp[ci] - r.emEmaRateAtCp[ci]);
                swRateAbsErr += Math.abs(r.gtRateAtCp[ci] - r.emSimpleWindowRateAtCp[ci]);
            }

            double incomeMape = gtIncomeSum > 0 ? incomeAbsErr / gtIncomeSum * 100 : 0;
            double emaRateMape = gtRateSum > 0 ? emaRateAbsErr / gtRateSum * 100 : 0;
            double swRateMape = gtRateSum > 0 ? swRateAbsErr / gtRateSum * 100 : 0;

            String diagnosis;
            if (incomeMape > 20) {
                diagnosis = "INCOME";
            } else if (emaRateMape > swRateMape * 1.5) {
                diagnosis = "EMA-ALG";
            } else if (swRateMape > 20) {
                diagnosis = "BOTH";
            } else {
                diagnosis = "OK";
            }

            System.out.printf("%-12s | %13.1f%% | %13.1f%% | %13.1f%% | %-10s%n",
                    CHECKPOINTS_MIN[ci] + "-min",
                    incomeMape, emaRateMape, swRateMape, diagnosis);
        }

        System.out.println();
        System.out.println("Income MAPE:    |GT_totalMined - EM_cumulativeGas| / GT_totalMined");
        System.out.println("Rate(EMA) MAPE: |GT_rate - EM_EMA_rate| / GT_rate (current EconomyTracker)");
        System.out.println("Rate(SW) MAPE:  |GT_rate - EM_SimpleWindow_rate| / GT_rate (delta income / elapsed)");
        System.out.println();
        System.out.println("Diagnosis key:");
        System.out.println("  INCOME  — EM mines wrong amount of gas (physics/worker count issue)");
        System.out.println("  EMA-ALG — income OK but EMA mismatches SC2 rate algorithm");
        System.out.println("  BOTH    — income and rate algorithm both contribute");
        System.out.println("  OK      — error within structural floor\n");
    }

    private void printDirectionAnalysis(List<PerReplayDecomposition> results) {
        System.out.println("=== Direction Analysis (over/under) ===\n");

        for (int ci = 0; ci < CHECKPOINTS_MIN.length; ci++) {
            int incomeOver = 0, incomeUnder = 0, incomeMatch = 0;
            int emaOver = 0, emaUnder = 0, emaMatch = 0;
            int swOver = 0, swUnder = 0, swMatch = 0;
            double incomeBias = 0, emaRateBias = 0, swRateBias = 0;

            for (var r : results) {
                double incomeDelta = r.emCumulativeGasAtCp[ci] - r.gtTotalMinedAtCp[ci];
                if (incomeDelta > 0) incomeOver++;
                else if (incomeDelta < 0) incomeUnder++;
                else incomeMatch++;
                incomeBias += incomeDelta;

                int emaRateDelta = r.emEmaRateAtCp[ci] - r.gtRateAtCp[ci];
                if (emaRateDelta > 0) emaOver++;
                else if (emaRateDelta < 0) emaUnder++;
                else emaMatch++;
                emaRateBias += emaRateDelta;

                int swRateDelta = r.emSimpleWindowRateAtCp[ci] - r.gtRateAtCp[ci];
                if (swRateDelta > 0) swOver++;
                else if (swRateDelta < 0) swUnder++;
                else swMatch++;
                swRateBias += swRateDelta;
            }

            int n = results.size();
            System.out.printf("%d-min: Income — over:%d under:%d match:%d bias:%.1f  " +
                            "EMA — over:%d under:%d bias:%.1f  " +
                            "SW — over:%d under:%d bias:%.1f%n",
                    CHECKPOINTS_MIN[ci],
                    incomeOver, incomeUnder, incomeMatch, n > 0 ? incomeBias / n : 0,
                    emaOver, emaUnder, n > 0 ? emaRateBias / n : 0,
                    swOver, swUnder, n > 0 ? swRateBias / n : 0);
        }
        System.out.println();
    }

    private void printPerRaceBreakdown(List<PerReplayDecomposition> results) {
        System.out.println("=== Per-Race Breakdown (7-min) ===\n");
        int ci = CHECKPOINTS_MIN.length - 1;

        for (Race race : Race.values()) {
            List<PerReplayDecomposition> raceResults = results.stream()
                    .filter(r -> r.race() == race).toList();
            if (raceResults.isEmpty()) continue;

            double gtIncome = 0, emIncome = 0, incomeErr = 0;
            double gtRate = 0, emaErr = 0, swErr = 0;
            double totalWorkers = 0, totalSlots = 0;

            for (var r : raceResults) {
                gtIncome += r.gtTotalMinedAtCp[ci];
                emIncome += r.emCumulativeGasAtCp[ci];
                incomeErr += Math.abs(r.gtTotalMinedAtCp[ci] - r.emCumulativeGasAtCp[ci]);
                gtRate += r.gtRateAtCp[ci];
                emaErr += Math.abs(r.gtRateAtCp[ci] - r.emEmaRateAtCp[ci]);
                swErr += Math.abs(r.gtRateAtCp[ci] - r.emSimpleWindowRateAtCp[ci]);
                totalWorkers += r.emGasWorkerCountAtCp[ci];
                totalSlots += r.emGasSlotCountAtCp[ci];
            }

            int n = raceResults.size();
            System.out.printf("%-8s (%3d runs): Income MAPE=%.1f%%  EMA MAPE=%.1f%%  SW MAPE=%.1f%%  " +
                            "avgWorkers=%.1f  avgSlots=%.1f%n",
                    race, n,
                    gtIncome > 0 ? incomeErr / gtIncome * 100 : 0,
                    gtRate > 0 ? emaErr / gtRate * 100 : 0,
                    gtRate > 0 ? swErr / gtRate * 100 : 0,
                    totalWorkers / n, totalSlots / n);
        }
        System.out.println();
    }

    private void printWorstReplays(List<PerReplayDecomposition> results) {
        int ci = CHECKPOINTS_MIN.length - 1;

        System.out.println("=== Worst 15 Replays by EMA Rate MAPE (7-min) ===\n");
        System.out.printf("%-40s %4s %-8s %8s %8s %8s %8s %8s %6s %5s%n",
                "Replay", "P", "Race", "GT Rate", "EM EMA", "EM SW",
                "GT Mined", "EM Mined", "Wrkrs", "Slots");
        System.out.println("-".repeat(120));

        results.stream()
                .filter(r -> r.gtRateAtCp[ci] > 0)
                .sorted((a, b) -> {
                    double mapeA = Math.abs(a.gtRateAtCp[ci] - a.emEmaRateAtCp[ci])
                            / (double) a.gtRateAtCp[ci];
                    double mapeB = Math.abs(b.gtRateAtCp[ci] - b.emEmaRateAtCp[ci])
                            / (double) b.gtRateAtCp[ci];
                    return Double.compare(mapeB, mapeA);
                })
                .limit(15)
                .forEach(r -> System.out.printf(
                        "%-40s %4d %-8s %8d %8d %8d %8.0f %8.0f %6d %5d%n",
                        r.replayName(), r.playerId(), r.race(),
                        r.gtRateAtCp[ci], r.emEmaRateAtCp[ci], r.emSimpleWindowRateAtCp[ci],
                        r.gtTotalMinedAtCp[ci], r.emCumulativeGasAtCp[ci],
                        r.emGasWorkerCountAtCp[ci], r.emGasSlotCountAtCp[ci]));
        System.out.println();
    }

    private static int safe(Integer v) { return v != null ? v : 0; }
}
