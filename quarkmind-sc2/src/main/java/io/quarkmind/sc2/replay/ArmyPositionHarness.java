package io.quarkmind.sc2.replay;

import io.quarkmind.domain.GameState;
import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.Race;
import io.quarkmind.domain.SC2Data;
import io.quarkmind.domain.Unit;
import io.quarkmind.sc2.emulated.EmulatedGame;
import io.quarkmind.sc2.emulated.RaceModelFactory;
import io.quarkmind.sc2.intent.MoveIntent;
import io.quarkmind.sc2.intent.TimedIntent;
import io.quarkmind.sc2.mock.ReplaySimulatedGame;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Validates EmulatedGame army positions against SC2 replay ground truth.
 * Extends the ReplayValidationHarness pattern with movement order application
 * and per-unit position comparison (D13 calibration gate).
 */
public final class ArmyPositionHarness {

    private ArmyPositionHarness() {}

    public static PositionDivergenceReport run(Path replayPath, int playerId, int tickLimit) {
        ReplaySimulatedGame gt = new ReplaySimulatedGame(replayPath, playerId);
        ReplayCommandStream commands = ReplayCommandExtractor.extract(replayPath, playerId);

        gt.loadOrders(commands.movementOrders());

        List<TimedIntent> trackerIntents = TrackerIntentExtractor.extract(replayPath, playerId);

        Race race = ReplayValidationHarness.resolvePlayerRace(replayPath, playerId);
        EmulatedGame em = new EmulatedGame();
        em.setPlayerRaceModel(RaceModelFactory.forRace(race));
        ReplayValidationHarness.loadTerrainFromCache(em, ReplayValidationHarness.resolveMapName(replayPath));
        em.enablePhysicsEngine();

        List<TimedIntent> allIntents = mergeIntents(trackerIntents, commands.movementOrders());
        List<UnitOrder> followOrders = commands.movementOrders().stream()
            .filter(UnitOrder::isFollow)
            .sorted(Comparator.comparingLong(UnitOrder::loop))
            .toList();

        return runInternal(gt, allIntents, followOrders, tickLimit, em, race);
    }

    static List<TimedIntent> mergeIntents(List<TimedIntent> production, List<UnitOrder> orders) {
        List<TimedIntent> merged = new ArrayList<>(production);
        for (UnitOrder order : orders) {
            if (order.isMove()) {
                merged.add(new TimedIntent(order.loop(), new MoveIntent(order.unitTag(), order.targetPos())));
            }
        }
        merged.sort(Comparator.comparingLong(TimedIntent::loop));
        return merged;
    }

    private static PositionDivergenceReport runInternal(
            ReplaySimulatedGame groundTruth,
            List<TimedIntent> intents,
            List<UnitOrder> followOrders,
            int tickLimit,
            EmulatedGame emulated,
            Race race) {

        groundTruth.reset();
        emulated.setMineralPatchResources(groundTruth.getMineralPatches());
        emulated.reset();

        int cursor = 0;
        int followCursor = 0;
        int moveIntentCount = 0;
        int moveIntentHits = 0;
        List<PositionDivergenceReport.PositionSnapshot> snapshots = new ArrayList<>(Math.min(tickLimit, 10000));
        Map<String, Point2d> unitPositionIndex = new TreeMap<>();

        for (int tick = 0; tick < tickLimit && !groundTruth.isComplete(); tick++) {
            long windowEnd = (long) (tick + 1) * SC2Data.LOOPS_PER_TICK;

            GameState gtBefore = groundTruth.snapshot();
            emulated.syncMineralWorkersFromGt(
                ReplayValidationHarness.countWorkersPerBase(race, gtBefore));

            emulated.tick();
            groundTruth.tick();

            GameState gt = groundTruth.snapshot();

            if (gt.supply() > 0) {
                emulated.setSupplyCapForHarness(gt.supply());
            }
            emulated.setVespeneForHarness(gtBefore.vespene());

            emulated.processDeferredTrainIntents();
            emulated.processDeferredResearchIntents();

            while (cursor < intents.size() && intents.get(cursor).loop() < windowEnd) {
                TimedIntent ti = intents.get(cursor);
                if (ti.intent() instanceof MoveIntent mi) {
                    moveIntentCount++;
                    boolean exists = emulated.snapshot().myUnits().stream()
                        .anyMatch(u -> u.tag().equals(mi.unitTag()));
                    if (exists) moveIntentHits++;
                }
                emulated.applyIntent(ti);
                cursor++;
            }

            unitPositionIndex.clear();
            for (Unit u : gt.myUnits()) unitPositionIndex.put(u.tag(), u.position());
            for (Unit u : gt.enemyUnits()) unitPositionIndex.put(u.tag(), u.position());
            while (followCursor < followOrders.size() && followOrders.get(followCursor).loop() < windowEnd) {
                UnitOrder fo = followOrders.get(followCursor);
                Point2d targetPos = unitPositionIndex.get(fo.targetUnitTag());
                if (targetPos != null) {
                    emulated.applyIntent(new TimedIntent(fo.loop(), new MoveIntent(fo.unitTag(), targetPos)));
                }
                followCursor++;
            }

            emulated.setMineralsForHarness(gt.minerals());
            emulated.setVespeneForHarness(gt.vespene());

            if (gt.playerEconomy() != null) {
                emulated.syncMineralRateFromGt(gt.playerEconomy().mineralsCollectionRate());
                emulated.syncVespeneRateFromGt(gt.playerEconomy().vespeneCollectionRate());
            }
            int emSupplyUsed = (int) emulated.snapshot().supplyUsed();
            if (gt.supplyUsed() > 0) {
                emulated.setSupplyUsedForHarness(gt.supplyUsed());
            }
            if (gt.playerEconomy() != null && gt.playerEconomy().workersActiveCount() > 0) {
                emulated.setWorkerCountForHarness(gt.playerEconomy().workersActiveCount());
            }
            if (gt.playerEconomy() != null) {
                emulated.syncSpendingFromGt(gt.playerEconomy());
            }
            GameState em = emulated.snapshot();
            emulated.setSupplyUsedForHarness(emSupplyUsed);
            emulated.setWorkerCountForHarness(-1);
            emulated.clearSpendingOverride();

            Map<String, PositionDivergenceReport.UnitPosition> gtPositions = extractArmyPositions(gt, race);
            Map<String, PositionDivergenceReport.UnitPosition> emPositions = extractArmyPositions(em, race);

            snapshots.add(new PositionDivergenceReport.PositionSnapshot(tick, gtPositions, emPositions));
        }

        System.out.printf("[ArmyPositionHarness] MoveIntents: %d total, %d matched a unit (%.0f%%)%n",
            moveIntentCount, moveIntentHits,
            moveIntentCount > 0 ? 100.0 * moveIntentHits / moveIntentCount : 0);
        return PositionDivergenceReport.from(snapshots);
    }

    private static Map<String, PositionDivergenceReport.UnitPosition> extractArmyPositions(
            GameState state, Race race) {
        Map<String, PositionDivergenceReport.UnitPosition> positions = new TreeMap<>();
        for (Unit u : state.myUnits()) {
            if (SC2Data.isWorker(u.type())) continue;
            positions.put(u.tag(), new PositionDivergenceReport.UnitPosition(u.type(), u.position()));
        }
        return positions;
    }

    static Race resolvePlayerRace(Path replayPath, int playerId) {
        return ReplayValidationHarness.resolvePlayerRace(replayPath, playerId);
    }
}
