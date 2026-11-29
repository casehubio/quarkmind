package io.quarkmind.sc2.replay;

import hu.scelight.sc2.rep.factory.RepContent;
import hu.scelight.sc2.rep.factory.RepParserEngine;
import hu.scelight.sc2.rep.model.Replay;
import hu.scelight.sc2.rep.s2prot.Event;
import hu.scelightapi.sc2.rep.model.trackerevents.IBaseUnitEvent;
import hu.scelightapi.sc2.rep.model.trackerevents.ITrackerEvents;
import io.quarkmind.domain.BuildingType;
import io.quarkmind.domain.GameState;
import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.Race;
import io.quarkmind.domain.SC2Data;
import io.quarkmind.sc2.emulated.EmulatedGame;
import io.quarkmind.sc2.emulated.RaceModelFactory;
import io.quarkmind.sc2.intent.BuildIntent;
import io.quarkmind.sc2.intent.BuildingBornIntent;
import io.quarkmind.sc2.intent.TimedIntent;
import io.quarkmind.sc2.mock.ReplaySimulatedGame;
import io.quarkmind.sc2.mock.Sc2ReplayShared;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

@Tag("diagnostic")
class GasBuildingExtractionDiagnosticTest {

    private static final Path ORACLE_DIR = Path.of(
            "../quarkmind-classifier/data/replay_packs/blizzard_ladder/4.9.3_oracle/restored");
    private static final int LOOPS_PER_MINUTE =
            (int) (60 * SC2Data.GAME_LOOPS_PER_SECOND);
    private static final int FIVE_MIN_LOOPS = 5 * LOOPS_PER_MINUTE;
    private static final int TICKS_PER_MINUTE =
            (int) (60 * SC2Data.GAME_LOOPS_PER_SECOND / SC2Data.LOOPS_PER_TICK);
    private static final int[] CHECKPOINTS_MIN = {1, 3, 5, 7};
    private static final int TICK_LIMIT = TICKS_PER_MINUTE * 8;

    static boolean oracleExists() {
        if (!Files.isDirectory(ORACLE_DIR)) return false;
        try (var stream = Files.list(ORACLE_DIR)) {
            return stream.anyMatch(p -> p.toString().endsWith(".SC2Replay"));
        } catch (Exception e) { return false; }
    }

    @Test
    @EnabledIf("oracleExists")
    void compareTrackerEventsVsExtractedIntents() throws IOException {
        List<Path> replays;
        try (var stream = Files.list(ORACLE_DIR)) {
            replays = stream.filter(p -> p.toString().endsWith(".SC2Replay"))
                            .sorted().toList();
        }

        int totalRuns = 0;
        int trackerGasEvents = 0;
        int extractedGasIntents = 0;
        int mismatchCount = 0;
        List<String> mismatches = new ArrayList<>();

        for (Path replayPath : replays) {
            Replay replay;
            try {
                replay = RepParserEngine.parseReplay(replayPath,
                    EnumSet.of(RepContent.TRACKER_EVENTS, RepContent.DETAILS, RepContent.GAME_EVENTS));
            } catch (Exception e) { continue; }
            if (replay == null || replay.details == null || replay.trackerEvents == null) continue;
            if (replay.details.getPlayerList().length < 2) continue;

            for (int playerId = 1; playerId <= 2; playerId++) {
                totalRuns++;

                int rawGasInitCount = 0;
                int rawGasBornCount = 0;
                List<String> rawGasNames = new ArrayList<>();

                for (Event raw : replay.trackerEvents.getEvents()) {
                    if (raw.getLoop() > FIVE_MIN_LOOPS) break;
                    int id = raw.getId();
                    if (id == ITrackerEvents.ID_UNIT_INIT || id == ITrackerEvents.ID_UNIT_BORN) {
                        if (!(raw instanceof IBaseUnitEvent ue)) continue;
                        Integer pid = ue.getControlPlayerId();
                        if (pid == null || pid != playerId) continue;
                        String typeName = String.valueOf(ue.getUnitTypeName()).trim();
                        BuildingType bt = Sc2ReplayShared.toBuildingType(typeName);
                        if (SC2Data.isGasBuilding(bt)) {
                            if (id == ITrackerEvents.ID_UNIT_INIT) rawGasInitCount++;
                            else rawGasBornCount++;
                            rawGasNames.add(typeName + "@" + raw.getLoop() +
                                (id == ITrackerEvents.ID_UNIT_INIT ? "(init)" : "(born)"));
                        }
                    }
                }

                List<TimedIntent> intents = TrackerIntentExtractor.extractFromReplay(replay, playerId);

                int intentBuildCount = 0;
                int intentBornCount = 0;
                for (TimedIntent ti : intents) {
                    if (ti.loop() > FIVE_MIN_LOOPS) continue;
                    if (ti.intent() instanceof BuildIntent bi && SC2Data.isGasBuilding(bi.buildingType())) {
                        intentBuildCount++;
                    } else if (ti.intent() instanceof BuildingBornIntent bb && SC2Data.isGasBuilding(bb.type())) {
                        intentBornCount++;
                    }
                }

                int rawTotal = rawGasInitCount + rawGasBornCount;
                int intentTotal = intentBuildCount + intentBornCount;

                trackerGasEvents += rawTotal;
                extractedGasIntents += intentTotal;

                if (rawTotal != intentTotal) {
                    mismatchCount++;
                    Race race = TrackerIntentExtractor.resolvePlayerRace(replay, playerId);
                    mismatches.add(String.format(
                        "  %s P%d %s — raw:%d (init:%d born:%d) vs intent:%d (build:%d born:%d) — events: %s",
                        replayPath.getFileName(), playerId, race,
                        rawTotal, rawGasInitCount, rawGasBornCount,
                        intentTotal, intentBuildCount, intentBornCount,
                        rawGasNames));
                }
            }
        }

        System.out.println("=== Gas Building Extraction Diagnostic (#671) ===");
        System.out.printf("Total player runs: %d%n", totalRuns);
        System.out.printf("Total raw gas tracker events (≤5min): %d%n", trackerGasEvents);
        System.out.printf("Total extracted gas intents (≤5min): %d%n", extractedGasIntents);
        System.out.printf("Mismatches: %d / %d (%.1f%%)%n%n",
            mismatchCount, totalRuns, mismatchCount * 100.0 / totalRuns);

        if (!mismatches.isEmpty()) {
            System.out.println("--- Mismatch details (first 30) ---");
            mismatches.stream().limit(30).forEach(System.out::println);
        }
    }

    @Test
    @EnabledIf("oracleExists")
    void traceGasBuildingsThroughEmulatedGame() throws IOException {
        List<Path> replays;
        try (var stream = Files.list(ORACLE_DIR)) {
            replays = stream.filter(p -> p.toString().endsWith(".SC2Replay"))
                            .sorted().toList();
        }

        int          totalRuns              = 0;
        int[][]      emGasBuildings         = new int[CHECKPOINTS_MIN.length][3];
        int[][]      gtGasBuildings         = new int[CHECKPOINTS_MIN.length][3];
        int[][]      emGasBuildingsComplete = new int[CHECKPOINTS_MIN.length][3];
        int[][]      emGasSlots             = new int[CHECKPOINTS_MIN.length][3];
        int[][]      mismatchDetails        = new int[CHECKPOINTS_MIN.length][3];
        List<String> worstReplays           = new ArrayList<>();

        for (Path replayPath : replays) {
            Replay replay;
            try {
                replay = RepParserEngine.parseReplay(replayPath,
                                                     EnumSet.of(RepContent.TRACKER_EVENTS, RepContent.DETAILS, RepContent.GAME_EVENTS));
            } catch (Exception e) {continue;}
            if (replay == null || replay.details == null || replay.trackerEvents == null) {continue;}
            if (replay.details.getPlayerList().length < 2) {continue;}

            for (int playerId = 1; playerId <= 2; playerId++) {
                try {
                    totalRuns++;
                    ReplaySimulatedGame groundTruth = new ReplaySimulatedGame(replayPath, playerId);
                    List<TimedIntent>   intents     = TrackerIntentExtractor.extract(replayPath, playerId);
                    Race                race        = TrackerIntentExtractor.resolvePlayerRace(replay, playerId);
                    int                 ri          = race == Race.PROTOSS ? 0 : race == Race.TERRAN ? 1 : 2;

                    EmulatedGame emulated = new EmulatedGame();
                    emulated.setPlayerRaceModel(RaceModelFactory.forRace(race));
                    groundTruth.reset();
                    emulated.setMineralPatchResources(groundTruth.getMineralPatches());
                    emulated.resetForHarness();

                    int cursor = 0;

                    for (int tick = 0; tick < TICK_LIMIT && !groundTruth.isComplete(); tick++) {
                        long windowEnd = (long) (tick + 1) * SC2Data.LOOPS_PER_TICK;
                        emulated.tick();
                        groundTruth.tick();

                        emulated.processDeferredTrainIntents();
                        emulated.processDeferredResearchIntents();

                        while (cursor < intents.size() && intents.get(cursor).loop() < windowEnd) {
                            emulated.applyIntent(intents.get(cursor));
                            cursor++;
                        }

                        for (int i = 0; i < CHECKPOINTS_MIN.length; i++) {
                            if (tick == CHECKPOINTS_MIN[i] * TICKS_PER_MINUTE - 1) {
                                GameState gt = groundTruth.snapshot();
                                GameState em = emulated.snapshot();

                                int gtGasCount = (int) gt.myBuildings().stream()
                                                         .filter(b -> SC2Data.isGasBuilding(b.type()) && b.isComplete()).count();
                                int emGasBuildingCount = (int) em.myBuildings().stream()
                                                                 .filter(b -> SC2Data.isGasBuilding(b.type())).count();
                                int emGasCompleteCount = (int) em.myBuildings().stream()
                                                                 .filter(b -> SC2Data.isGasBuilding(b.type()) && b.isComplete()).count();
                                int emSlotCount = emulated.gasSlotCount();

                                gtGasBuildings[i][ri] +=         gtGasCount;
                                emGasBuildings[i][ri] +=         emGasBuildingCount;
                                emGasBuildingsComplete[i][ri] += emGasCompleteCount;
                                emGasSlots[i][ri] +=             emSlotCount;

                                if (emSlotCount < gtGasCount) {
                                    mismatchDetails[i][ri]++;
                                }

                                if (i == 2 && emSlotCount < gtGasCount) {
                                    int delta        = gtGasCount - emSlotCount;
                                    int emIncomplete = emGasBuildingCount - emGasCompleteCount;
                                    worstReplays.add(String.format(
                                            "  %s P%d %s — GT:%d EM_all:%d EM_complete:%d EM_slots:%d (delta:%d, incomplete:%d)",
                                            replayPath.getFileName(), playerId, race,
                                            gtGasCount, emGasBuildingCount, emGasCompleteCount, emSlotCount,
                                            delta, emIncomplete));
                                }
                            }
                        }
                    }
                } catch (Exception e) { /* skip */ }
            }
        }

        System.out.println("\n=== Gas Building Pipeline Trace (#671) ===");
        System.out.printf("Total player runs: %d%n%n", totalRuns);

        String[] raceNames = {"PROTOSS", "TERRAN", "ZERG"};

        System.out.printf("%-5s %-10s %8s %8s %8s %8s %8s%n",
                          "CP", "Race", "GT_gas", "EM_all", "EM_done", "EM_slot", "EM<GT");
        for (int i = 0; i < CHECKPOINTS_MIN.length; i++) {
            for (int ri = 0; ri < 3; ri++) {
                System.out.printf("%-5d %-10s %8d %8d %8d %8d %8d%n",
                                  CHECKPOINTS_MIN[i], raceNames[ri],
                                  gtGasBuildings[i][ri], emGasBuildings[i][ri],
                                  emGasBuildingsComplete[i][ri], emGasSlots[i][ri],
                                  mismatchDetails[i][ri]);
            }
        }

        System.out.println();
        System.out.println("--- Aggregated ---");
        System.out.printf("%-5s %8s %8s %8s %8s %8s%n",
                          "CP", "GT_gas", "EM_all", "EM_done", "EM_slot", "EM<GT");
        for (int i = 0; i < CHECKPOINTS_MIN.length; i++) {
            int gtTotal = 0, emAll = 0, emDone = 0, emSlot = 0, mismatch = 0;
            for (int ri = 0; ri < 3; ri++) {
                gtTotal += gtGasBuildings[i][ri];
                emAll += emGasBuildings[i][ri];
                emDone += emGasBuildingsComplete[i][ri];
                emSlot += emGasSlots[i][ri];
                mismatch += mismatchDetails[i][ri];
            }
            System.out.printf("%-5d %8d %8d %8d %8d %8d%n",
                              CHECKPOINTS_MIN[i], gtTotal, emAll, emDone, emSlot, mismatch);
        }

        if (!worstReplays.isEmpty()) {
            System.out.println("\n--- 5-min mismatches (first 30) ---");
            worstReplays.stream().limit(30).forEach(System.out::println);
        }
    }

    @Test
    @EnabledIf("oracleExists")
    void measureGeyserDistancesPerBase() throws IOException {
        List<Path> replays;
        try (var stream = Files.list(ORACLE_DIR)) {
            replays = stream.filter(p -> p.toString().endsWith(".SC2Replay"))
                            .sorted().toList();
        }

        List<Double> allDistances = new ArrayList<>();
        int          pairsUnder5  = 0;
        int          pairsUnder6  = 0;
        int          totalPairs   = 0;
        List<String> closePairs   = new ArrayList<>();

        for (Path replayPath : replays) {
            Replay replay;
            try {
                replay = RepParserEngine.parseReplay(replayPath,
                                                     EnumSet.of(RepContent.TRACKER_EVENTS, RepContent.DETAILS));
            } catch (Exception e) {continue;}
            if (replay == null || replay.trackerEvents == null) {continue;}
            if (replay.details == null || replay.details.getPlayerList().length < 2) {continue;}

            for (int playerId = 1; playerId <= 2; playerId++) {
                List<Point2d> gasPositions = new ArrayList<>();
                for (Event raw : replay.trackerEvents.getEvents()) {
                    if (raw.getLoop() > FIVE_MIN_LOOPS) {break;}
                    int id = raw.getId();
                    if (id == ITrackerEvents.ID_UNIT_INIT || id == ITrackerEvents.ID_UNIT_BORN) {
                        if (!(raw instanceof IBaseUnitEvent ue)) {continue;}
                        Integer pid = ue.getControlPlayerId();
                        if (pid == null || pid != playerId) {continue;}
                        String       typeName = String.valueOf(ue.getUnitTypeName()).trim();
                        BuildingType bt       = Sc2ReplayShared.toBuildingType(typeName);
                        if (SC2Data.isGasBuilding(bt)) {
                            gasPositions.add(new Point2d(ue.getXCoord(), ue.getYCoord()));
                        }
                    }
                }

                for (int i = 0; i < gasPositions.size(); i++) {
                    for (int j = i + 1; j < gasPositions.size(); j++) {
                        double dist = gasPositions.get(i).distanceTo(gasPositions.get(j));
                        allDistances.add(dist);
                        totalPairs++;
                        if (dist < 5.0) {
                            pairsUnder5++;
                            closePairs.add(String.format("  %s P%d — (%.1f,%.1f)↔(%.1f,%.1f) = %.2f",
                                                         replayPath.getFileName(), playerId,
                                                         gasPositions.get(i).x(), gasPositions.get(i).y(),
                                                         gasPositions.get(j).x(), gasPositions.get(j).y(), dist));
                        }
                        if (dist < 6.0) {pairsUnder6++;}
                    }
                }
            }
        }

        System.out.println("\n=== Geyser Distance Analysis (#671) ===");
        System.out.printf("Total geyser pairs: %d%n", totalPairs);
        System.out.printf("Pairs < 5.0u: %d (%.1f%%)%n", pairsUnder5, pairsUnder5 * 100.0 / totalPairs);
        System.out.printf("Pairs < 6.0u: %d (%.1f%%)%n", pairsUnder6, pairsUnder6 * 100.0 / totalPairs);

        allDistances.sort(Double::compareTo);
        if (!allDistances.isEmpty()) {
            System.out.printf("Min: %.2f  P5: %.2f  P25: %.2f  Median: %.2f  Max: %.2f%n",
                              allDistances.get(0),
                              allDistances.get(allDistances.size() / 20),
                              allDistances.get(allDistances.size() / 4),
                              allDistances.get(allDistances.size() / 2),
                              allDistances.get(allDistances.size() - 1));
        }

        if (!closePairs.isEmpty()) {
            System.out.println("\n--- Pairs < 5.0u (first 20) ---");
            closePairs.stream().limit(20).forEach(System.out::println);
        }
    }

    private static final Path REPLAY_PACKS_DIR = Path.of(
            "../quarkmind-classifier/data/replay_packs");

    private static final Set<String> TH_NAMES = Set.of(
            "Nexus", "CommandCenter", "Hatchery");

    private static final double GEYSER_ASSOC_RADIUS = 12.0;

    static boolean anyReplaysExist() {
        if (!Files.isDirectory(REPLAY_PACKS_DIR)) {return false;}
        try (var stream = Files.list(REPLAY_PACKS_DIR)) {
            return stream.anyMatch(Files::isDirectory);
        } catch (Exception e) {return false;}
    }

    private static List<Path> collectReplays(Path dir) throws IOException {
        List<Path> result = new ArrayList<>();
        try (var stream = Files.walk(dir)) {
            stream.filter(p -> p.toString().endsWith(".SC2Replay"))
                  .forEach(result::add);
        }
        return result;
    }

    private record BaseGeysers(String mapName, Point2d thPos, Point2d g1, Point2d g2,
                               double distance, double angleDeg) {}

    @Test
    @EnabledIf("anyReplaysExist")
    void surveyGeyserAnglesAcrossMaps() throws IOException {
        Map<String, List<BaseGeysers>> byMap        = new TreeMap<>();
        int                            totalBases   = 0;
        int                            totalReplays = 0;

        List<Path> dirs = new ArrayList<>();
        if (Files.isDirectory(ORACLE_DIR)) {dirs.add(ORACLE_DIR);}
        try (var stream = Files.list(REPLAY_PACKS_DIR)) {
            stream.filter(Files::isDirectory)
                  .filter(p -> !p.getFileName().toString().equals("blizzard_ladder"))
                  .forEach(dirs::add);
        }

        for (Path dir : dirs) {
            List<Path> replays = collectReplays(dir);
            for (Path replayPath : replays) {
                Replay replay;
                try {
                    replay = RepParserEngine.parseReplay(replayPath,
                                                         EnumSet.of(RepContent.TRACKER_EVENTS, RepContent.DETAILS, RepContent.INIT_DATA));
                } catch (Exception e) {continue;}
                if (replay == null || replay.trackerEvents == null) {continue;}

                String mapName = extractMapName(replay);
                if (mapName == null || mapName.isEmpty()) {continue;}

                totalReplays++;

                List<Point2d>               naturalGeysers = new ArrayList<>();
                Map<Integer, List<Point2d>> playerTHs      = new HashMap<>();

                for (Event raw : replay.trackerEvents.getEvents()) {
                    if (raw.getLoop() > 10) {break;}
                    int id = raw.getId();
                    if (id != ITrackerEvents.ID_UNIT_BORN) {continue;}
                    if (!(raw instanceof IBaseUnitEvent ue)) {continue;}

                    String  typeName = String.valueOf(ue.getUnitTypeName()).trim();
                    Point2d pos      = new Point2d(ue.getXCoord(), ue.getYCoord());

                    if (typeName.contains("VespeneGeyser") || typeName.equals("SpacePlatformGeyser")) {
                        naturalGeysers.add(pos);
                    }

                    Integer pid = ue.getControlPlayerId();
                    if (pid != null && pid >= 1 && pid <= 2 && TH_NAMES.contains(typeName)) {
                        playerTHs.computeIfAbsent(pid, k -> new ArrayList<>()).add(pos);
                    }
                }

                for (int playerId = 1; playerId <= 2; playerId++) {
                    List<Point2d> ths = playerTHs.getOrDefault(playerId, List.of());
                    for (Point2d th : ths) {
                        List<Point2d> nearGeysers = naturalGeysers.stream()
                                                                  .filter(g -> g.distanceTo(th) < GEYSER_ASSOC_RADIUS)
                                                                  .toList();

                        if (nearGeysers.size() >= 2) {
                            for (int i = 0; i < nearGeysers.size(); i++) {
                                for (int j = i + 1; j < nearGeysers.size(); j++) {
                                    Point2d g1    = nearGeysers.get(i);
                                    Point2d g2    = nearGeysers.get(j);
                                    double  dist  = g1.distanceTo(g2);
                                    double  angle = angleBetweenGeysers(th, g1, g2);
                                    byMap.computeIfAbsent(mapName, k -> new ArrayList<>())
                                         .add(new BaseGeysers(mapName, th, g1, g2, dist, angle));
                                    totalBases++;
                                }
                            }
                        }
                    }
                }
            }
        }

        System.out.println("\n=== Geyser Angular Separation Survey (#693) ===");
        System.out.printf("Replays scanned: %d  |  Base geyser pairs: %d  |  Maps: %d%n%n",
                          totalReplays, totalBases, byMap.size());

        List<BaseGeysers> allPairs  = byMap.values().stream().flatMap(List::stream).toList();
        List<Double>      allAngles = allPairs.stream().map(BaseGeysers::angleDeg).sorted().toList();

        if (!allAngles.isEmpty()) {
            System.out.println("--- Angle distribution (all maps) ---");
            System.out.printf("Min: %.1f°  P5: %.1f°  P25: %.1f°  Median: %.1f°  P75: %.1f°  Max: %.1f°%n%n",
                              allAngles.get(0),
                              allAngles.get(allAngles.size() / 20),
                              allAngles.get(allAngles.size() / 4),
                              allAngles.get(allAngles.size() / 2),
                              allAngles.get(allAngles.size() * 3 / 4),
                              allAngles.get(allAngles.size() - 1));
        }

        System.out.printf("%-35s | %5s | %7s | %7s | %7s | %s%n",
                          "Map", "Bases", "MinAng", "MedAng", "MinDist", "Close-angle (<40°)?");
        System.out.println("-".repeat(100));

        for (var entry : byMap.entrySet()) {
            String            map    = entry.getKey();
            List<BaseGeysers> bases  = entry.getValue();
            List<Double>      angles = bases.stream().map(BaseGeysers::angleDeg).sorted().toList();
            List<Double>      dists  = bases.stream().map(BaseGeysers::distance).sorted().toList();

            double  minAngle   = angles.get(0);
            double  medAngle   = angles.get(angles.size() / 2);
            double  minDist    = dists.get(0);
            boolean closeAngle = minAngle < 40.0;

            String mapShort = map.length() > 35 ? map.substring(0, 32) + "..." : map;
            System.out.printf("%-35s | %5d | %6.1f° | %6.1f° | %6.1fu | %s%n",
                              mapShort, bases.size(), minAngle, medAngle, minDist,
                              closeAngle ? "YES — walk collision candidate" : "");
        }

        long closeAngleMaps = byMap.entrySet().stream()
                                   .filter(e -> e.getValue().stream().anyMatch(b -> b.angleDeg < 40.0))
                                   .count();
        long closeAngleBases = allPairs.stream().filter(b -> b.angleDeg < 40.0).count();

        System.out.printf("%nClose-angle maps (<40°): %d / %d%n", closeAngleMaps, byMap.size());
        System.out.printf("Close-angle bases (<40°): %d / %d (%.1f%%)%n",
                          closeAngleBases, totalBases, closeAngleBases * 100.0 / totalBases);

        if (closeAngleBases > 0) {
            System.out.println("\n--- Close-angle base details ---");
            allPairs.stream()
                    .filter(b -> b.angleDeg < 40.0)
                    .sorted((a, b) -> Double.compare(a.angleDeg, b.angleDeg))
                    .limit(30)
                    .forEach(b -> System.out.printf("  %s — TH(%.0f,%.0f) G1(%.0f,%.0f) G2(%.0f,%.0f) angle=%.1f° dist=%.1fu%n",
                                                    b.mapName, b.thPos.x(), b.thPos.y(),
                                                    b.g1.x(), b.g1.y(), b.g2.x(), b.g2.y(),
                                                    b.angleDeg, b.distance));
        }

        System.out.println("\n--- Walk path separation estimate (close-angle bases) ---");
        System.out.println("COLLISION_DIAMETER=1.5u — walk collision occurs when cross-geyser paths < 1.5u apart");
        allPairs.stream()
                .filter(b -> b.angleDeg < 50.0)
                .sorted((a, b) -> Double.compare(a.angleDeg, b.angleDeg))
                .limit(20)
                .forEach(b -> {
                    double thDist      = (b.thPos.distanceTo(b.g1) + b.thPos.distanceTo(b.g2)) / 2.0;
                    double walkPathSep = estimateWalkPathSeparation(b.thPos, b.g1, b.g2, thDist);
                    System.out.printf("  %s — angle=%.1f° thDist=%.1fu pathSep≈%.2fu %s%n",
                                      b.mapName, b.angleDeg, thDist,
                                      walkPathSep, walkPathSep < 1.5 ? "** COLLISION **" : "");
                });
    }

    private static String extractMapName(Replay replay) {
        if (replay.initData != null) {
            var    gd       = replay.initData.getGameDescription();
            String fileName = gd.getMapFileName();
            if (fileName != null && !fileName.isEmpty()) {
                if (fileName.endsWith(".SC2Map")) {fileName = fileName.substring(0, fileName.length() - 7);}
                return fileName;
            }
        }
        if (replay.details != null) {
            String title = replay.details.getTitle();
            if (title != null && !title.isEmpty()) {return title;}
        }
        return null;
    }

    private static double angleBetweenGeysers(Point2d th, Point2d g1, Point2d g2) {
        double dx1  = g1.x() - th.x();
        double dy1  = g1.y() - th.y();
        double dx2  = g2.x() - th.x();
        double dy2  = g2.y() - th.y();
        double dot  = dx1 * dx2 + dy1 * dy2;
        double mag1 = Math.sqrt(dx1 * dx1 + dy1 * dy1);
        double mag2 = Math.sqrt(dx2 * dx2 + dy2 * dy2);
        if (mag1 == 0 || mag2 == 0) {return 0;}
        double cosAngle = Math.max(-1.0, Math.min(1.0, dot / (mag1 * mag2)));
        return Math.toDegrees(Math.acos(cosAngle));
    }

    private static double estimateWalkPathSeparation(Point2d th, Point2d g1, Point2d g2, double avgThDist) {
        double midFraction = 0.5;
        double midX1       = th.x() + midFraction * (g1.x() - th.x());
        double midY1       = th.y() + midFraction * (g1.y() - th.y());
        double midX2       = th.x() + midFraction * (g2.x() - th.x());
        double midY2       = th.y() + midFraction * (g2.y() - th.y());
        return Math.sqrt((midX1 - midX2) * (midX1 - midX2) + (midY1 - midY2) * (midY1 - midY2));
    }


}
