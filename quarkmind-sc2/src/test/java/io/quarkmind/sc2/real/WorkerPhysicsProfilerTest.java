package io.quarkmind.sc2.real;

import com.github.ocraft.s2client.protocol.data.Units;
import com.github.ocraft.s2client.protocol.observation.Observation;
import com.github.ocraft.s2client.protocol.observation.raw.ObservationRaw;
import com.github.ocraft.s2client.protocol.response.ResponseGameInfo;
import com.github.ocraft.s2client.protocol.unit.Alliance;
import io.quarkmind.domain.SC2Data;
import io.quarkmind.sc2.GameResult;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Refs #763 — per-loop mineral worker physics profiler.
 * Records per-worker position and cargo at every game loop during a controlled
 * measurement window. Output feeds WorkerPhysicsAnalyser for phase decomposition.
 */
@Tag("sc2")
class WorkerPhysicsProfilerTest {

    private static final Set<Units> MINERAL_FIELDS = Set.of(
            Units.NEUTRAL_MINERAL_FIELD, Units.NEUTRAL_MINERAL_FIELD750,
            Units.NEUTRAL_RICH_MINERAL_FIELD, Units.NEUTRAL_RICH_MINERAL_FIELD750);

    private static final Set<Units> TOWN_HALLS = Set.of(
            Units.PROTOSS_NEXUS, Units.TERRAN_COMMAND_CENTER,
            Units.TERRAN_ORBITAL_COMMAND, Units.TERRAN_PLANETARY_FORTRESS,
            Units.ZERG_HATCHERY, Units.ZERG_LAIR, Units.ZERG_HIVE);

    record LoopMineralObs(int gameLoop, long tag, float x, float y, boolean carrying) {}

    record LoopFacingObs(int gameLoop, long tag, float x, float y, float facing, boolean carrying) {}


    @Test
    void profileMineralWorkers4w() throws Exception {
        recordScenario("playbooks/cal-mineral-baseline-4w.yaml", 4,
                       "mineral-4w", 100, 50);
    }

    @Test
    void profileMineralWorkers7w() throws Exception {
        recordScenario("playbooks/cal-mineral-baseline-7w.yaml", 7,
                       "mineral-7w", 100, 50);
    }

    @Test
    void traceProbeAroundBuilding() throws Exception {
        assumeTrue(QuarkusSC2Transport.isSC2Available(),
                   "StarCraft II not installed — skipping live SC2 test");

        QuarkusSC2Transport transport = new QuarkusSC2Transport();
        transport.executablePathOverride = java.util.Optional.ofNullable(System.getProperty("starcraft.sc2.executable-path"));
        transport.sc2Port                = 8168;
        transport.mapName                = "TorchesAIE_v4";
        transport.difficultyStr          = "VERY_EASY";
        transport.aiRaceStr              = "RANDOM";
        transport.botRaceStr             = "PROTOSS";
        transport.connectRetryCount      = 60;
        transport.connectRetryIntervalMs = 5000;
        transport.connect();
        transport.createGame();
        transport.joinGame();

        List<float[]> positions = new ArrayList<>();
        int[] loopRef = {0};
        boolean[] setupDone = {false};
        boolean[] moveSent = {false};
        long[] probeTag = {0};
        float[] nexusPos = new float[2];
        float[] nearestPatch = new float[2];

        SC2FrameCallback callback = new SC2FrameCallback() {
            @Override public void onGameStart(com.github.ocraft.s2client.protocol.response.ResponseGameInfo gi) {}

            @Override
            public void onStep(com.github.ocraft.s2client.protocol.observation.Observation obs) throws InterruptedException {
                var raw = obs.getRaw().orElseThrow();
                int loop = loopRef[0]++;

                // Tick 0: kill all enemies, kill 11 of 12 probes
                if (loop == 0) {
                    var enemyKill = SC2APIProtocol.Debug.DebugKillUnit.newBuilder();
                    var probeKill = SC2APIProtocol.Debug.DebugKillUnit.newBuilder();
                    boolean firstProbe = true;
                    for (var u : raw.getUnits()) {
                        if (!(u.getType() instanceof Units type)) continue;
                        if (u.getAlliance() == Alliance.ENEMY) {
                            enemyKill.addTag(u.getTag().getValue());
                        }
                        if (u.getAlliance() == Alliance.SELF && type == Units.PROTOSS_PROBE) {
                            if (firstProbe) {
                                probeTag[0] = u.getTag().getValue();
                                firstProbe = false;
                            } else {
                                probeKill.addTag(u.getTag().getValue());
                            }
                        }
                        if (u.getAlliance() == Alliance.SELF && TOWN_HALLS.contains(type)) {
                            nexusPos[0] = u.getPosition().getX();
                            nexusPos[1] = u.getPosition().getY();
                        }
                        if (u.getAlliance() != Alliance.SELF && MINERAL_FIELDS.contains(type)) {
                            float dx = u.getPosition().getX() - nexusPos[0];
                            float dy = u.getPosition().getY() - nexusPos[1];
                            float d = (float) Math.sqrt(dx * dx + dy * dy);
                            if (d < 12 && (nearestPatch[0] == 0 || d < Math.sqrt(
                                    (nearestPatch[0] - nexusPos[0]) * (nearestPatch[0] - nexusPos[0]) +
                                    (nearestPatch[1] - nexusPos[1]) * (nearestPatch[1] - nexusPos[1])))) {
                                nearestPatch[0] = u.getPosition().getX();
                                nearestPatch[1] = u.getPosition().getY();
                            }
                        }
                    }
                    transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                            .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder().setKillUnit(enemyKill.build()).build())
                            .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder().setKillUnit(probeKill.build()).build())
                            .build());
                    setupDone[0] = true;
                    System.out.printf("[TRACE] Nexus at (%.1f, %.1f), nearest patch at (%.1f, %.1f)%n",
                                      nexusPos[0], nexusPos[1], nearestPatch[0], nearestPatch[1]);
                }

                // Tick 3: move probe to the far side of the Nexus
                if (loop == 66 && !moveSent[0] && setupDone[0]) {
                    // Send probe to opposite side of Nexus from its current position
                    for (var u : raw.getUnits()) {
                        if (u.getTag().getValue() == probeTag[0]) {
                            float px = u.getPosition().getX();
                            float py = u.getPosition().getY();
                            // Target: opposite side of Nexus
                            float dx = nexusPos[0] - px;
                            float dy = nexusPos[1] - py;
                            float dist = (float) Math.sqrt(dx * dx + dy * dy);
                            float targetX = nexusPos[0] + dx / dist * 5.0f;
                            float targetY = nexusPos[1] + dy / dist * 5.0f;
                            System.out.printf("[TRACE] Probe at (%.1f, %.1f), sending to (%.1f, %.1f) — opposite side of Nexus%n",
                                              px, py, targetX, targetY);
                            List<ResolvedCommand> cmds = new ArrayList<>();
                            cmds.add(new ResolvedCommand(u.getTag(),
                                    com.github.ocraft.s2client.protocol.data.Abilities.MOVE,
                                    java.util.Optional.of(com.github.ocraft.s2client.protocol.spatial.Point2d.of(targetX, targetY))));
                            transport.sendActions(cmds);
                            moveSent[0] = true;
                        }
                    }
                }

                // Record probe positions from tick 2 onwards
                if (loop >= 44 && probeTag[0] != 0) {
                    for (var u : raw.getUnits()) {
                        if (u.getTag().getValue() == probeTag[0]) {
                            float distToNexus = (float) Math.sqrt(
                                    (u.getPosition().getX() - nexusPos[0]) * (u.getPosition().getX() - nexusPos[0]) +
                                    (u.getPosition().getY() - nexusPos[1]) * (u.getPosition().getY() - nexusPos[1]));
                            positions.add(new float[]{u.getPosition().getX(), u.getPosition().getY(), distToNexus});
                        }
                    }
                }

                if (loop >= 300) {
                    transport.quit();
                }
            }

            @Override public void onGameEnd(GameResult result) {}
        };

        transport.runGameLoop(callback);
        while (!transport.isRunning()) Thread.sleep(50);
        while (transport.isRunning()) Thread.sleep(100);

        System.out.println("\n=== Probe path around Nexus ===");
        System.out.printf("Nexus at (%.1f, %.1f), radius=2.750%n", nexusPos[0], nexusPos[1]);
        System.out.printf("%-6s | %-18s | %-8s%n", "Loop", "Position", "NexDist");
        System.out.println("-".repeat(40));
        float minDist = Float.MAX_VALUE;
        for (int i = 0; i < positions.size(); i++) {
            float[] p = positions.get(i);
            if (p[2] < minDist) minDist = p[2];
            if (i < 20 || (i > 0 && Math.abs(p[2] - positions.get(i - 1)[2]) > 0.01) || i == positions.size() - 1) {
                System.out.printf("%-6d | (%7.3f, %7.3f) | %6.3f%n", i, p[0], p[1], p[2]);
            }
        }
        System.out.printf("\nMinimum distance to Nexus center: %.3f (Nexus radius=2.750, probe radius=0.375, sum=3.125)%n", minDist);
    }

    @Test
    void traceProbe1w_facing() throws Exception {
        assumeTrue(QuarkusSC2Transport.isSC2Available(),
                   "StarCraft II not installed — skipping live SC2 test");

        QuarkusSC2Transport transport = new QuarkusSC2Transport();
        transport.executablePathOverride = java.util.Optional.ofNullable(System.getProperty("starcraft.sc2.executable-path"));
        transport.sc2Port                = 8168;
        transport.mapName                = "TorchesAIE_v4";
        transport.difficultyStr          = "VERY_EASY";
        transport.aiRaceStr              = "RANDOM";
        transport.botRaceStr             = "PROTOSS";
        transport.connectRetryCount      = 60;
        transport.connectRetryIntervalMs = 5000;
        transport.connect();
        transport.createGame();
        transport.joinGame();

        List<LoopFacingObs> loopData           = new ArrayList<>();
        Map<Long, float[]>  patchPositions     = new LinkedHashMap<>();
        Map<Long, float[]>  thPositions        = new LinkedHashMap<>();
        int[]               loopRef            = {0};
        long[]              probeTag           = {0};
        boolean[]           setupDone          = {false};
        int                 stabilisationLoops = 100 * SC2Data.LOOPS_PER_TICK;
        int                 measurementLoops   = 50 * SC2Data.LOOPS_PER_TICK;

        SC2FrameCallback callback = new SC2FrameCallback() {
            @Override
            public void onGameStart(ResponseGameInfo gi) {}

            @Override
            public void onStep(Observation obs) throws InterruptedException {
                var raw  = obs.getRaw().orElseThrow();
                int loop = loopRef[0]++;

                if (loop == 0) {
                    var     enemyKill  = SC2APIProtocol.Debug.DebugKillUnit.newBuilder();
                    var     probeKill  = SC2APIProtocol.Debug.DebugKillUnit.newBuilder();
                    boolean firstProbe = true;
                    for (var u : raw.getUnits()) {
                        if (!(u.getType() instanceof Units type)) {continue;}
                        if (u.getAlliance() == Alliance.ENEMY) {
                            enemyKill.addTag(u.getTag().getValue());
                        }
                        if (u.getAlliance() == Alliance.SELF && type == Units.PROTOSS_PROBE) {
                            if (firstProbe) {
                                probeTag[0] = u.getTag().getValue();
                                firstProbe  = false;
                            } else {
                                probeKill.addTag(u.getTag().getValue());
                            }
                        }
                        if (u.getAlliance() == Alliance.SELF && TOWN_HALLS.contains(type)) {
                            thPositions.putIfAbsent(u.getTag().getValue(),
                                                    new float[]{u.getPosition().getX(), u.getPosition().getY()});
                        }
                        if (u.getAlliance() != Alliance.SELF && MINERAL_FIELDS.contains(type)) {
                            patchPositions.putIfAbsent(u.getTag().getValue(),
                                                       new float[]{u.getPosition().getX(), u.getPosition().getY()});
                        }
                    }
                    transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                                                                          .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder().setKillUnit(enemyKill.build()).build())
                                                                          .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder().setKillUnit(probeKill.build()).build())
                                                                          .build());
                    setupDone[0] = true;
                    System.out.printf("[FACING] Keeping probe tag=%d, killed all others%n", probeTag[0]);
                }

                if (setupDone[0] && loop >= stabilisationLoops
                    && loop < stabilisationLoops + measurementLoops
                    && probeTag[0] != 0) {
                    for (var u : raw.getUnits()) {
                        if (u.getTag().getValue() == probeTag[0]) {
                            boolean carrying = u.getBuffs().stream()
                                                .anyMatch(b -> b.toString().contains("CARRY"));
                            loopData.add(new LoopFacingObs(loop, u.getTag().getValue(),
                                                           u.getPosition().getX(), u.getPosition().getY(),
                                                           u.getFacing(), carrying));
                        }
                    }
                }

                if (loop >= stabilisationLoops + measurementLoops) {
                    transport.quit();
                }
            }

            @Override
            public void onGameEnd(GameResult result) {}
        };

        transport.runGameLoop(callback);
        while (!transport.isRunning()) {Thread.sleep(50);}
        while (transport.isRunning()) {Thread.sleep(100);}

        assertFalse(loopData.isEmpty(), "Should have recorded per-loop facing data");
        System.out.printf("[FACING] Recorded %d observations for probe tag=%d%n",
                          loopData.size(), probeTag[0]);

        var mapper = new com.fasterxml.jackson.databind.ObjectMapper()
                             .enable(com.fasterxml.jackson.databind.SerializationFeature.INDENT_OUTPUT);
        var output = Map.of(
                "scenario", "mineral-1w-facing",
                "map", "TorchesAIE_v4",
                "targetWorkers", 1,
                "measurementStartLoop", stabilisationLoops,
                "measurementLoops", measurementLoops,
                "totalObservations", loopData.size(),
                "observations", loopData,
                "patchPositions", patchPositions,
                "thPositions", thPositions);
        java.nio.file.Path projectRoot = java.nio.file.Path.of(System.getProperty("user.dir"));
        java.nio.file.Path outPath = projectRoot.resolve(
                "src/test/resources/profiler/mineral-1w-facing-run1.json");
        java.nio.file.Files.createDirectories(outPath.getParent());
        mapper.writeValue(outPath.toFile(), output);
        System.out.printf("[FACING] Wrote %d observations to %s%n", loopData.size(), outPath);
    }


    @Test
    void recordMineralPatchGeometry() throws Exception {
        recordPatchGeometry("TorchesAIE_v4", "patch-geometry-torchesaie.json");
    }

    @Test
    void recordMineralPatchGeometry_Acropolis() throws Exception {
        recordPatchGeometry("AcropolisLE", "patch-geometry-acropolis.json");
    }

    @Test
    void recordMineralPatchGeometry_Triton() throws Exception {
        recordPatchGeometry("TritonLE", "patch-geometry-triton.json");
    }

    private void recordPatchGeometry(String mapName, String outputFile) throws Exception {
        assumeTrue(QuarkusSC2Transport.isSC2Available(),
                   "StarCraft II not installed — skipping live SC2 test");

        QuarkusSC2Transport transport = new QuarkusSC2Transport();
        transport.executablePathOverride = java.util.Optional.ofNullable(System.getProperty("starcraft.sc2.executable-path"));
        transport.sc2Port                = 8168;
        transport.mapName                = mapName;
        transport.difficultyStr          = "VERY_EASY";
        transport.aiRaceStr              = "RANDOM";
        transport.botRaceStr             = "PROTOSS";
        transport.connectRetryCount      = 60;
        transport.connectRetryIntervalMs = 5000;
        transport.connect();
        transport.createGame();
        transport.joinGame();

        List<Map<String, Object>> patchData = new ArrayList<>();
        Map<Long, float[]>        thPos     = new LinkedHashMap<>();
        boolean[]                 done      = {false};

        SC2FrameCallback callback = new SC2FrameCallback() {
            @Override
            public void onGameStart(com.github.ocraft.s2client.protocol.response.ResponseGameInfo gi) {}

            @Override
            public void onStep(com.github.ocraft.s2client.protocol.observation.Observation obs) throws InterruptedException {
                if (done[0]) {return;}
                var raw = obs.getRaw().orElseThrow();
                for (var u : raw.getUnits()) {
                    if (!(u.getType() instanceof Units type)) {continue;}
                    if (u.getAlliance() == Alliance.SELF && TOWN_HALLS.contains(type)) {
                        thPos.putIfAbsent(u.getTag().getValue(),
                                          new float[]{u.getPosition().getX(), u.getPosition().getY()});
                    }
                    if (u.getAlliance() != Alliance.SELF && MINERAL_FIELDS.contains(type)) {
                        var m = new LinkedHashMap<String, Object>();
                        m.put("tag", u.getTag().getValue());
                        m.put("type", type.name());
                        m.put("x", u.getPosition().getX());
                        m.put("y", u.getPosition().getY());
                        m.put("facing", u.getFacing());
                        m.put("radius", u.getRadius());
                        patchData.add(m);
                    }
                }
                if (!thPos.isEmpty() && !patchData.isEmpty()) {
                    done[0] = true;
                    transport.quit();
                }
            }

            @Override
            public void onGameEnd(GameResult result) {}
        };

        transport.runGameLoop(callback);
        while (!transport.isRunning()) {Thread.sleep(50);}
        while (transport.isRunning()) {Thread.sleep(100);}

        assertFalse(patchData.isEmpty(), "Should have recorded mineral patches");

        float[] th = thPos.values().iterator().next();
        System.out.printf("=== Mineral Patch Geometry (%s) ===%n", mapName);
        System.out.printf("TH: (%.1f, %.1f)%n%n", th[0], th[1]);

        long facing0     = patchData.stream().filter(m -> Math.abs(((Number) m.get("facing")).floatValue()) < 0.01).count();
        long facingOther = patchData.size() - facing0;
        System.out.printf("Facing distribution: %d at 0°, %d at other angles (total %d)%n%n", facing0, facingOther, patchData.size());

        System.out.printf("%-20s | %-8s | %-8s | %-8s | %-8s | %-6s%n",
                          "Type", "X", "Y", "Facing", "Radius", "THdist");
        System.out.println("-".repeat(70));

        patchData.stream()
                 .filter(m -> {
                     float  px = ((Number) m.get("x")).floatValue();
                     float  py = ((Number) m.get("y")).floatValue();
                     double d  = Math.sqrt((px - th[0]) * (px - th[0]) + (py - th[1]) * (py - th[1]));
                     return d < 12;
                 })
                 .sorted((a, b) -> {
                     double da = Math.sqrt(Math.pow(((Number) a.get("x")).floatValue() - th[0], 2) +
                                           Math.pow(((Number) a.get("y")).floatValue() - th[1], 2));
                     double db = Math.sqrt(Math.pow(((Number) b.get("x")).floatValue() - th[0], 2) +
                                           Math.pow(((Number) b.get("y")).floatValue() - th[1], 2));
                     return Double.compare(da, db);
                 })
                 .forEach(m -> {
                     float  px = ((Number) m.get("x")).floatValue();
                     float  py = ((Number) m.get("y")).floatValue();
                     double d  = Math.sqrt((px - th[0]) * (px - th[0]) + (py - th[1]) * (py - th[1]));
                     System.out.printf("%-20s | %8.1f | %8.1f | %8.4f | %8.3f | %6.2f%n",
                                       m.get("type"), px, py, ((Number) m.get("facing")).floatValue(),
                                       ((Number) m.get("radius")).floatValue(), d);
                 });

        var mapper = new com.fasterxml.jackson.databind.ObjectMapper()
                             .enable(com.fasterxml.jackson.databind.SerializationFeature.INDENT_OUTPUT);
        var output = Map.of("map", mapName, "thPositions", thPos, "mineralPatches", patchData);
        var outPath = java.nio.file.Path.of(System.getProperty("user.dir"))
                                        .resolve("src/test/resources/profiler/" + outputFile);
        java.nio.file.Files.createDirectories(outPath.getParent());
        mapper.writeValue(outPath.toFile(), output);
        System.out.printf("%n[GEOMETRY] Wrote %d patches to %s%n", patchData.size(), outPath);
    }


    @Test
    void profileReroute_4workersOnePatch() throws Exception {
        assumeTrue(QuarkusSC2Transport.isSC2Available(),
                   "StarCraft II not installed — skipping live SC2 test");

        QuarkusSC2Transport transport = new QuarkusSC2Transport();
        transport.executablePathOverride = java.util.Optional.ofNullable(System.getProperty("starcraft.sc2.executable-path"));
        transport.sc2Port                = 8168;
        transport.mapName                = "TorchesAIE_v4";
        transport.difficultyStr          = "VERY_EASY";
        transport.aiRaceStr              = "RANDOM";
        transport.botRaceStr             = "PROTOSS";
        transport.connectRetryCount      = 60;
        transport.connectRetryIntervalMs = 5000;
        transport.connect();
        transport.createGame();
        transport.joinGame();

        List<LoopMineralObs> loopData         = new ArrayList<>();
        Map<Long, float[]>   patchPos         = new LinkedHashMap<>();
        Map<Long, float[]>   thPos            = new LinkedHashMap<>();
        int[]                tickRef          = {0};
        boolean[]            killed           = {false};
        boolean[]            gathered         = {false};
        long[]               targetMineralTag = {0};

        PlaybookSC2Adapter adapter = new PlaybookSC2Adapter(transport,
                                                            "playbooks/cal-mineral-baseline-4w.yaml");

        SC2FrameCallback profiler = new SC2FrameCallback() {
            @Override
            public void onGameStart(com.github.ocraft.s2client.protocol.response.ResponseGameInfo gi) {
                adapter.onGameStart(gi);
            }

            @Override
            public void onStep(com.github.ocraft.s2client.protocol.observation.Observation obs) throws InterruptedException {
                adapter.onStep(obs);
                com.github.ocraft.s2client.protocol.observation.raw.ObservationRaw raw      = obs.getRaw().orElseThrow();
                int                                                                tick     = tickRef[0]++;
                int                                                                gameLoop = obs.getGameLoop();

                List<com.github.ocraft.s2client.protocol.unit.Tag> probeTags = new ArrayList<>();
                for (var u : raw.getUnits()) {
                    if (!(u.getType() instanceof Units type)) {continue;}
                    if (u.getAlliance() == Alliance.SELF && type == Units.PROTOSS_PROBE) {
                        probeTags.add(u.getTag());
                    }
                    if (u.getAlliance() == Alliance.SELF && TOWN_HALLS.contains(type)) {
                        thPos.putIfAbsent(u.getTag().getValue(),
                                          new float[]{u.getPosition().getX(), u.getPosition().getY()});
                    }
                    if (u.getAlliance() != Alliance.SELF && MINERAL_FIELDS.contains(type)) {
                        patchPos.putIfAbsent(u.getTag().getValue(),
                                             new float[]{u.getPosition().getX(), u.getPosition().getY()});
                    }
                }

                // Tick 50: send all 4 workers to gather from the nearest mineral
                if (tick == 50 && !gathered[0] && probeTags.size() == 4) {
                    gathered[0] = true;
                    float[] th       = thPos.values().iterator().next();
                    double  bestDist = Double.MAX_VALUE;
                    for (var entry : patchPos.entrySet()) {
                        float[] pos = entry.getValue();
                        double  d   = Math.sqrt((pos[0] - th[0]) * (pos[0] - th[0]) + (pos[1] - th[1]) * (pos[1] - th[1]));
                        if (d < 12 && d < bestDist) {
                            bestDist            = d;
                            targetMineralTag[0] = entry.getKey();
                        }
                    }
                    float[] targetP = patchPos.get(targetMineralTag[0]);
                    System.out.printf("[REROUTE] tick %d: sending all %d workers to mineral at (%.1f, %.1f)%n",
                                      tick, probeTags.size(), targetP[0], targetP[1]);

                    List<ResolvedCommand> cmds = new ArrayList<>();
                    for (var probeTag : probeTags) {
                        cmds.add(ResolvedCommand.targetUnit(probeTag,
                                                            com.github.ocraft.s2client.protocol.data.Abilities.HARVEST_GATHER_PROBE,
                                                            targetMineralTag[0]));
                    }
                    transport.sendActions(cmds);
                }

                // Record all worker positions from tick 45 onwards
                if (tick >= 45) {
                    for (var u : raw.getUnits()) {
                        if (u.getAlliance() != Alliance.SELF) {continue;}
                        if (!(u.getType() instanceof Units ut) || ut != Units.PROTOSS_PROBE) {continue;}
                        boolean carrying = u.getBuffs().stream().anyMatch(b -> b.toString().contains("CARRY"));
                        loopData.add(new LoopMineralObs(gameLoop, u.getTag().getValue(),
                                                        u.getPosition().getX(), u.getPosition().getY(), carrying));
                    }
                }
            }

            @Override
            public void onGameEnd(io.quarkmind.sc2.GameResult result) {
                adapter.onGameEnd(result);
            }
        };

        transport.runGameLoop(profiler);
        while (!transport.isRunning()) {Thread.sleep(50);}
        while (transport.isRunning()) {Thread.sleep(100);}

        assertFalse(loopData.isEmpty(), "Should have recorded data");

        var mapper = new com.fasterxml.jackson.databind.ObjectMapper()
                             .enable(com.fasterxml.jackson.databind.SerializationFeature.INDENT_OUTPUT);
        var output = Map.of(
                "scenario", "reroute-4w1p",
                "targetMineralTag", targetMineralTag[0],
                "observations", loopData,
                "patchPositions", patchPos,
                "thPositions", thPos);
        java.nio.file.Path outPath = java.nio.file.Path.of(System.getProperty("user.dir"))
                                                       .resolve("src/test/resources/profiler/reroute-4w1p-run1.json");
        java.nio.file.Files.createDirectories(outPath.getParent());
        mapper.writeValue(outPath.toFile(), output);
        System.out.printf("[REROUTE] Wrote %d observations to %s%n", loopData.size(), outPath);
    }

    @Test
    void profileRebalance_killOneWorkerFromFour() throws Exception {
        assumeTrue(QuarkusSC2Transport.isSC2Available(),
                   "StarCraft II not installed — skipping live SC2 test");

        QuarkusSC2Transport transport = new QuarkusSC2Transport();
        transport.executablePathOverride = java.util.Optional.ofNullable(System.getProperty("starcraft.sc2.executable-path"));
        transport.sc2Port                = 8168;
        transport.mapName                = "TorchesAIE_v4";
        transport.difficultyStr          = "VERY_EASY";
        transport.aiRaceStr              = "RANDOM";
        transport.botRaceStr             = "PROTOSS";
        transport.connectRetryCount      = 60;
        transport.connectRetryIntervalMs = 5000;
        transport.connect();
        transport.createGame();
        transport.joinGame();

        List<LoopMineralObs> loopData      = new ArrayList<>();
        Map<Long, float[]>   patchPos      = new LinkedHashMap<>();
        Map<Long, float[]>   thPos         = new LinkedHashMap<>();
        int[]                tickRef       = {0};
        boolean[]            initialKilled = {false};
        boolean[]            targetKilled  = {false};
        long[]               killedTag     = {0};

        PlaybookSC2Adapter adapter = new PlaybookSC2Adapter(transport,
                                                            "playbooks/cal-mineral-baseline-4w.yaml");

        SC2FrameCallback profiler = new SC2FrameCallback() {
            @Override
            public void onGameStart(com.github.ocraft.s2client.protocol.response.ResponseGameInfo gi) {
                adapter.onGameStart(gi);
            }

            @Override
            public void onStep(com.github.ocraft.s2client.protocol.observation.Observation obs) throws InterruptedException {
                adapter.onStep(obs);
                com.github.ocraft.s2client.protocol.observation.raw.ObservationRaw raw      = obs.getRaw().orElseThrow();
                int                                                                tick     = tickRef[0]++;
                int                                                                gameLoop = obs.getGameLoop();

                List<com.github.ocraft.s2client.protocol.unit.Tag> probeTags = new ArrayList<>();
                for (var u : raw.getUnits()) {
                    if (!(u.getType() instanceof Units type)) {continue;}
                    if (u.getAlliance() == Alliance.SELF && type == Units.PROTOSS_PROBE) {
                        probeTags.add(u.getTag());
                    }
                    if (u.getAlliance() == Alliance.SELF && TOWN_HALLS.contains(type)) {
                        thPos.putIfAbsent(u.getTag().getValue(), new float[]{u.getPosition().getX(), u.getPosition().getY()});
                    }
                    if (u.getAlliance() != Alliance.SELF && MINERAL_FIELDS.contains(type)) {
                        patchPos.putIfAbsent(u.getTag().getValue(), new float[]{u.getPosition().getX(), u.getPosition().getY()});
                    }
                }

                // Tick 80: 4 workers are stable. Kill one.
                if (tick == 80 && !targetKilled[0] && probeTags.size() == 4) {
                    targetKilled[0] = true;
                    var victim = probeTags.get(0);
                    killedTag[0] = victim.getValue();
                    System.out.printf("[REBALANCE] tick %d: killing worker %d. 3 remain on 8 patches.%n",
                                      tick, victim.getValue() % 10000);
                    try {
                        var killReq = SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                                                         .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                                                                                    .setKillUnit(SC2APIProtocol.Debug.DebugKillUnit.newBuilder()
                                                                                                                                                   .addTag(victim.getValue()).build()).build()).build();
                        transport.sendDebug(killReq);
                    } catch (Exception e) {
                        System.err.println("Kill failed: " + e.getMessage());
                    }
                }

                // Record from tick 70 onwards (before and after kill)
                if (tick >= 70) {
                    for (var u : raw.getUnits()) {
                        if (u.getAlliance() != Alliance.SELF) {continue;}
                        if (!(u.getType() instanceof Units ut) || ut != Units.PROTOSS_PROBE) {continue;}
                        boolean carrying = u.getBuffs().stream().anyMatch(b -> b.toString().contains("CARRY"));
                        loopData.add(new LoopMineralObs(gameLoop, u.getTag().getValue(),
                                                        u.getPosition().getX(), u.getPosition().getY(), carrying));
                    }
                }
            }

            @Override
            public void onGameEnd(io.quarkmind.sc2.GameResult result) {
                adapter.onGameEnd(result);
            }
        };

        transport.runGameLoop(profiler);
        while (!transport.isRunning()) {Thread.sleep(50);}
        while (transport.isRunning()) {Thread.sleep(100);}

        assertFalse(loopData.isEmpty(), "Should have recorded data");

        var mapper = new com.fasterxml.jackson.databind.ObjectMapper()
                             .enable(com.fasterxml.jackson.databind.SerializationFeature.INDENT_OUTPUT);
        var output = Map.of(
                "scenario", "rebalance-kill1of4",
                "killedWorkerTag", killedTag[0],
                "observations", loopData,
                "patchPositions", patchPos,
                "thPositions", thPos);
        java.nio.file.Path outPath = java.nio.file.Path.of(System.getProperty("user.dir"))
                                                       .resolve("src/test/resources/profiler/rebalance-kill1of4-run1.json");
        java.nio.file.Files.createDirectories(outPath.getParent());
        mapper.writeValue(outPath.toFile(), output);
        System.out.printf("[REBALANCE] Wrote %d observations to %s%n", loopData.size(), outPath);
    }


    @Test
    void profileMineralWorkers8w() throws Exception {
        recordScenario("playbooks/cal-mineral-baseline-8w.yaml", 8,
                "mineral-8w", 100, 50);
    }

    @Test
    void profileClean8w_debugCreated() throws Exception {
        assumeTrue(QuarkusSC2Transport.isSC2Available(),
                   "StarCraft II not installed — skipping live SC2 test");

        QuarkusSC2Transport transport = new QuarkusSC2Transport();
        transport.executablePathOverride = java.util.Optional.ofNullable(System.getProperty("starcraft.sc2.executable-path"));
        transport.sc2Port                = 8168;
        transport.mapName                = "TorchesAIE_v4";
        transport.difficultyStr          = "VERY_EASY";
        transport.aiRaceStr              = "RANDOM";
        transport.botRaceStr             = "PROTOSS";
        transport.connectRetryCount      = 60;
        transport.connectRetryIntervalMs = 5000;
        transport.connect();
        transport.createGame();
        transport.joinGame();

        List<LoopMineralObs> loopData       = new ArrayList<>();
        Map<Long, float[]>   patchPositions = new LinkedHashMap<>();
        Map<Long, float[]>   thPositions    = new LinkedHashMap<>();
        int[]                loopRef        = {0};
        boolean[]            setupDone      = {false};
        boolean[]            enemiesKilled  = {false};
        boolean[]            probsKilled    = {false};
        boolean[]            probsCreated   = {false};
        boolean[]            gathering      = {false};
        int[]                measureStart   = {-1};
        float[]              rallyPos       = new float[2];

        SC2FrameCallback profiler = new SC2FrameCallback() {
            @Override
            public void onGameStart(ResponseGameInfo gameInfo) {}

            @Override
            public void onStep(Observation obs) throws InterruptedException {
                ObservationRaw raw = obs.getRaw().orElseThrow();
                int loop = loopRef[0]++;
                int gameLoop = obs.getGameLoop();

                var allUnits = raw.getUnits();
                List<com.github.ocraft.s2client.protocol.unit.Tag> probeTags = new ArrayList<>();
                List<Long> enemyTags = new ArrayList<>();

                for (var u : allUnits) {
                    if (!(u.getType() instanceof Units type)) continue;
                    if (u.getAlliance() == Alliance.SELF) {
                        if (TOWN_HALLS.contains(type)) {
                            thPositions.putIfAbsent(u.getTag().getValue(),
                                    new float[]{u.getPosition().getX(), u.getPosition().getY()});
                        }
                        if (type == Units.PROTOSS_PROBE) {
                            probeTags.add(u.getTag());
                        }
                    } else {
                        if (MINERAL_FIELDS.contains(type)) {
                            patchPositions.putIfAbsent(u.getTag().getValue(),
                                    new float[]{u.getPosition().getX(), u.getPosition().getY()});
                        }
                        if (u.getAlliance() == Alliance.ENEMY) {
                            enemyTags.add(u.getTag().getValue());
                        }
                    }
                }

                // Tick 0: kill all enemies
                if (loop == 0 && !enemiesKilled[0] && !enemyTags.isEmpty()) {
                    var kill = SC2APIProtocol.Debug.DebugKillUnit.newBuilder();
                    enemyTags.forEach(kill::addTag);
                    transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                            .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                    .setKillUnit(kill.build()).build()).build());
                    enemiesKilled[0] = true;
                    System.out.printf("[Clean8w] loop %d: killed %d enemy units%n", loop, enemyTags.size());
                }

                // Tick 1: kill all starting probes
                if (loop >= 22 && !probsKilled[0] && !probeTags.isEmpty()) {
                    var kill = SC2APIProtocol.Debug.DebugKillUnit.newBuilder();
                    for (var pt : probeTags) kill.addTag(pt.getValue());
                    transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                            .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                    .setKillUnit(kill.build()).build()).build());
                    probsKilled[0] = true;
                    System.out.printf("[Clean8w] loop %d: killed %d starting probes%n", loop, probeTags.size());
                }

                // Tick 3: create 8 fresh probes at the rally position
                if (loop >= 66 && !probsCreated[0] && probsKilled[0]) {
                    float[] th = thPositions.values().iterator().next();
                    float centX = 0, centY = 0;
                    int nearCount = 0;
                    for (var pos : patchPositions.values()) {
                        double d = Math.sqrt((pos[0]-th[0])*(pos[0]-th[0]) + (pos[1]-th[1])*(pos[1]-th[1]));
                        if (d < 12) { centX += pos[0]; centY += pos[1]; nearCount++; }
                    }
                    centX /= nearCount; centY /= nearCount;
                    double dx = centX - th[0], dy = centY - th[1];
                    double dist = Math.sqrt(dx*dx + dy*dy);
                    rallyPos[0] = (float)(th[0] + dx/dist * 2.75);
                    rallyPos[1] = (float)(th[1] + dy/dist * 2.75);

                    transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                            .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                    .setCreateUnit(SC2APIProtocol.Debug.DebugCreateUnit.newBuilder()
                                            .setUnitType(84) // Probe
                                            .setOwner(1)
                                            .setQuantity(24)
                                            .setPos(SC2APIProtocol.Common.Point2D.newBuilder()
                                                    .setX(rallyPos[0]).setY(rallyPos[1]).build())
                                            .build()).build()).build());
                    probsCreated[0] = true;
                    System.out.printf("[Clean8w] loop %d: created 8 probes at rally (%.1f, %.1f)%n",
                                      loop, rallyPos[0], rallyPos[1]);
                }

                // Tick 5: send all probes to gather minerals
                if (loop >= 110 && !gathering[0] && probsCreated[0] && probeTags.size() >= 24) {
                    float[] th = thPositions.values().iterator().next();
                    long nearestMineral = 0;
                    double bestDist = Double.MAX_VALUE;
                    for (var entry : patchPositions.entrySet()) {
                        float[] pos = entry.getValue();
                        double d = Math.sqrt((pos[0]-th[0])*(pos[0]-th[0]) + (pos[1]-th[1])*(pos[1]-th[1]));
                        if (d < 12 && d < bestDist) {
                            bestDist = d;
                            nearestMineral = entry.getKey();
                        }
                    }
                    List<ResolvedCommand> cmds = new ArrayList<>();
                    for (var pt : probeTags) {
                        cmds.add(ResolvedCommand.targetUnit(pt,
                                com.github.ocraft.s2client.protocol.data.Abilities.HARVEST_GATHER_PROBE,
                                nearestMineral));
                    }
                    transport.sendActions(cmds);
                    gathering[0] = true;
                    System.out.printf("[Clean8w] loop %d: sent %d probes to gather%n", loop, probeTags.size());
                }

                // Measurement window: start after 100 ticks of stabilisation
                if (gathering[0] && measureStart[0] < 0 && loop >= 2200) {
                    measureStart[0] = loop;
                    System.out.printf("[Clean8w] Measurement starts at loop %d%n", loop);
                }

                if (measureStart[0] >= 0 && loop < measureStart[0] + 50 * SC2Data.LOOPS_PER_TICK) {
                    for (var u : allUnits) {
                        if (u.getAlliance() != Alliance.SELF) continue;
                        if (!(u.getType() instanceof Units ut) || ut != Units.PROTOSS_PROBE) continue;
                        boolean carrying = u.getBuffs().stream()
                                .anyMatch(b -> b.toString().contains("CARRY"));
                        loopData.add(new LoopMineralObs(gameLoop, u.getTag().getValue(),
                                u.getPosition().getX(), u.getPosition().getY(), carrying));
                    }
                }

                // End after measurement complete
                if (measureStart[0] >= 0 && loop >= measureStart[0] + 55 * SC2Data.LOOPS_PER_TICK) {
                    transport.quit();
                }
            }

            @Override
            public void onGameEnd(GameResult result) {}
        };

        transport.runGameLoop(profiler);
        while (!transport.isRunning()) Thread.sleep(50);
        while (transport.isRunning()) Thread.sleep(100);

        assertFalse(loopData.isEmpty(), "Should have recorded per-loop data");

        var mapper = new com.fasterxml.jackson.databind.ObjectMapper()
                .enable(com.fasterxml.jackson.databind.SerializationFeature.INDENT_OUTPUT);
        var output = Map.of(
                "scenario", "clean-24w",
                "map", "TorchesAIE_v4",
                "targetWorkers", 8,
                "measurementStartLoop", measureStart[0],
                "measurementTicks", 50,
                "totalObservations", loopData.size(),
                "rallyPosition", new float[]{rallyPos[0], rallyPos[1]},
                "observations", loopData,
                "patchPositions", patchPositions,
                "thPositions", thPositions);
        java.nio.file.Path outPath = java.nio.file.Path.of(System.getProperty("user.dir"))
                .resolve("src/test/resources/profiler/clean-24w-run1.json");
        java.nio.file.Files.createDirectories(outPath.getParent());
        mapper.writeValue(outPath.toFile(), output);
        System.out.printf("[Clean8w] Wrote %d observations to %s%n", loopData.size(), outPath);
    }

    @Test
    void profileMineralWorkers16w() throws Exception {
        recordScenario("playbooks/cal-mineral-saturated-16w.yaml", 16,
                       "mineral-16w", 150, 50);
    }

    @Test
    void profileMineralWorkers12w() throws Exception {
        recordScenario("playbooks/cal-mineral-baseline-12w.yaml", 12,
                       "mineral-12w", 100, 50);
    }

    @Test
    void profileMineralWorkers24w() throws Exception {
        recordScenario("playbooks/cal-mineral-saturated-24w.yaml", 24,
                       "mineral-24w", 200, 30);
    }

    @Test
    void profileMineralWorkers36w() throws Exception {
        recordScenario("playbooks/cal-single-base-probes.yaml", 36,
                       "mineral-36w", 250, 20);
    }

    record ProbeLifecycle(long tag, int firstSeenLoop, float spawnX, float spawnY,
                          int firstCarryLoop, int firstDeliveryLoop,
                          List<float[]> positions) {}

    @Test
    void profileFirstDeliveryTiming() throws Exception {
        assumeTrue(QuarkusSC2Transport.isSC2Available(),
                   "StarCraft II not installed — skipping live SC2 test");

        QuarkusSC2Transport transport = new QuarkusSC2Transport();
        transport.executablePathOverride = java.util.Optional.ofNullable(System.getProperty("starcraft.sc2.executable-path"));
        transport.sc2Port                = 8168;
        transport.mapName                = "TorchesAIE_v4";
        transport.difficultyStr          = "VERY_EASY";
        transport.aiRaceStr              = "RANDOM";
        transport.botRaceStr             = "PROTOSS";
        transport.connectRetryCount      = 60;
        transport.connectRetryIntervalMs = 5000;
        transport.connect();
        transport.createGame();
        transport.joinGame();

        Map<Long, ProbeLifecycle> probes       = new LinkedHashMap<>();
        Map<Long, Boolean>        prevCarrying = new LinkedHashMap<>();
        Map<Long, float[]>        thPositions  = new LinkedHashMap<>();
        int[]                     loopRef      = {0};
        int[]                     gameLoopRef  = {0};
        Set<Long>                 initialTags  = new java.util.HashSet<>();

        PlaybookSC2Adapter adapter = new PlaybookSC2Adapter(transport,
                                                            "playbooks/cal-single-base-probes.yaml");

        SC2FrameCallback profiler = new SC2FrameCallback() {
            @Override
            public void onGameStart(ResponseGameInfo gameInfo) {
                adapter.onGameStart(gameInfo);
            }

            @Override
            public void onStep(Observation obs) throws InterruptedException {
                adapter.onStep(obs);
                ObservationRaw raw      = obs.getRaw().orElseThrow();
                int            gameLoop = obs.getGameLoop();
                gameLoopRef[0] = gameLoop;

                for (var u : raw.getUnits()) {
                    if (!(u.getType() instanceof Units type)) {continue;}
                    if (u.getAlliance() != Alliance.SELF) {continue;}
                    if (TOWN_HALLS.contains(type)) {
                        thPositions.putIfAbsent(u.getTag().getValue(),
                                                new float[]{u.getPosition().getX(), u.getPosition().getY()});
                    }
                    if (type != Units.PROTOSS_PROBE) {continue;}

                    long tag = u.getTag().getValue();
                    boolean carrying = u.getBuffs().stream()
                                        .anyMatch(b -> b.toString().contains("CARRY"));
                    boolean wasCarrying = prevCarrying.getOrDefault(tag, false);
                    float   px          = u.getPosition().getX();
                    float   py          = u.getPosition().getY();

                    if (loopRef[0] == 0) {
                        initialTags.add(tag);
                    }

                    ProbeLifecycle pl = probes.get(tag);
                    if (pl == null) {
                        pl = new ProbeLifecycle(tag, gameLoop, px, py, -1, -1, new ArrayList<>());
                        probes.put(tag, pl);
                    }
                    pl.positions().add(new float[]{px, py, carrying ? 1 : 0});

                    if (carrying && !wasCarrying && pl.firstCarryLoop() < 0) {
                        probes.put(tag, new ProbeLifecycle(tag, pl.firstSeenLoop(), pl.spawnX(), pl.spawnY(),
                                                           gameLoop, pl.firstDeliveryLoop(), pl.positions()));
                    }
                    if (!carrying && wasCarrying && pl.firstDeliveryLoop() < 0) {
                        probes.put(tag, new ProbeLifecycle(tag, pl.firstSeenLoop(), pl.spawnX(), pl.spawnY(),
                                                           pl.firstCarryLoop(), gameLoop, pl.positions()));
                    }
                    prevCarrying.put(tag, carrying);
                }
                loopRef[0]++;
            }

            @Override
            public void onGameEnd(GameResult result) {
                adapter.onGameEnd(result);
            }
        };

        transport.runGameLoop(profiler);
        while (!transport.isRunning()) {Thread.sleep(50);}
        while (transport.isRunning()) {Thread.sleep(100);}

        System.out.println("=== SC2 First-Delivery Timing (TorchesAIE, single-base probes) ===");
        System.out.printf("%-8s | %-8s | %-12s | %-12s | %-10s | %-10s | %-12s%n",
                          "Tag", "Initial?", "SeenLoop", "1stCarry", "1stDeliver", "Loops", "Ticks");
        System.out.println("-".repeat(85));

        List<Integer> newProbeDeliveryLoops = new ArrayList<>();
        for (var entry : probes.entrySet()) {
            ProbeLifecycle pl        = entry.getValue();
            boolean        isInitial = initialTags.contains(entry.getKey());
            int deliveryLoops = pl.firstDeliveryLoop() >= 0
                                ? pl.firstDeliveryLoop() - pl.firstSeenLoop() : -1;
            double deliveryTicks = deliveryLoops >= 0 ? deliveryLoops / (double) SC2Data.LOOPS_PER_TICK : -1;
            if (!isInitial && deliveryLoops >= 0) {
                newProbeDeliveryLoops.add(deliveryLoops);
            }
            System.out.printf("%-8d | %-8s | %-12d | %-12s | %-10s | %-10s | %-12s%n",
                              pl.tag() % 10000, isInitial ? "yes" : "NEW",
                              pl.firstSeenLoop(),
                              pl.firstCarryLoop() >= 0 ? String.valueOf(pl.firstCarryLoop()) : "—",
                              pl.firstDeliveryLoop() >= 0 ? String.valueOf(pl.firstDeliveryLoop()) : "—",
                              deliveryLoops >= 0 ? String.valueOf(deliveryLoops) : "—",
                              deliveryTicks >= 0 ? String.format("%.1f", deliveryTicks) : "—");
        }

        if (!newProbeDeliveryLoops.isEmpty()) {
            double mean = newProbeDeliveryLoops.stream().mapToInt(i -> i).average().orElse(0);
            double min  = newProbeDeliveryLoops.stream().mapToInt(i -> i).min().orElse(0);
            double max  = newProbeDeliveryLoops.stream().mapToInt(i -> i).max().orElse(0);
            System.out.printf("%nNew probe first-delivery: mean=%.1f loops (%.1f ticks), min=%d, max=%d, N=%d%n",
                              mean, mean / SC2Data.LOOPS_PER_TICK, (int) min, (int) max, newProbeDeliveryLoops.size());
        }

        var mapper = new com.fasterxml.jackson.databind.ObjectMapper()
                             .enable(com.fasterxml.jackson.databind.SerializationFeature.INDENT_OUTPUT);
        var output = new LinkedHashMap<String, Object>();
        output.put("scenario", "first-delivery-timing");
        output.put("map", "TorchesAIE_v4");
        output.put("totalProbes", probes.size());
        output.put("initialProbes", initialTags.size());
        output.put("newProbes", probes.size() - initialTags.size());
        output.put("thPositions", thPositions);
        var probeData = new ArrayList<Map<String, Object>>();
        for (var pl : probes.values()) {
            var m = new LinkedHashMap<String, Object>();
            m.put("tag", pl.tag());
            m.put("initial", initialTags.contains(pl.tag()));
            m.put("firstSeenLoop", pl.firstSeenLoop());
            m.put("spawnX", pl.spawnX());
            m.put("spawnY", pl.spawnY());
            m.put("firstCarryLoop", pl.firstCarryLoop());
            m.put("firstDeliveryLoop", pl.firstDeliveryLoop());
            probeData.add(m);
        }
        output.put("probes", probeData);
        java.nio.file.Path outPath = java.nio.file.Path.of(System.getProperty("user.dir"))
                                                       .resolve("src/test/resources/profiler/first-delivery-timing-run1.json");
        java.nio.file.Files.createDirectories(outPath.getParent());
        mapper.writeValue(outPath.toFile(), output);
        System.out.printf("[PROFILER] Wrote probe data to %s%n", outPath);
    }


    private void recordScenario(String playbook, int targetWorkers,
                                String scenarioName, int stabilisationTicks,
                                int measurementTicks) throws Exception {
        assumeTrue(QuarkusSC2Transport.isSC2Available(),
                   "StarCraft II not installed — skipping live SC2 test");

        QuarkusSC2Transport transport = new QuarkusSC2Transport();
        transport.executablePathOverride = java.util.Optional.ofNullable(System.getProperty("starcraft.sc2.executable-path"));
        transport.sc2Port                = 8168;
        transport.mapName                = "TorchesAIE_v4";
        transport.difficultyStr          = "VERY_EASY";
        transport.aiRaceStr              = "RANDOM";
        transport.botRaceStr             = "PROTOSS";
        transport.connectRetryCount      = 60;
        transport.connectRetryIntervalMs = 5000;
        transport.connect();
        transport.createGame();
        transport.joinGame();

        List<LoopMineralObs> loopData         = new ArrayList<>();
        Map<Long, float[]>   patchPositions   = new LinkedHashMap<>();
        Map<Long, float[]>   thPositions      = new LinkedHashMap<>();
        int[]                loopRef          = {0};
        int[]                measureStartLoop = {-1};
        int[]                workerCountRef   = {0};

        PlaybookSC2Adapter adapter = new PlaybookSC2Adapter(transport, playbook);

        SC2FrameCallback profiler = new SC2FrameCallback() {
            @Override
            public void onGameStart(ResponseGameInfo gameInfo) {
                adapter.onGameStart(gameInfo);
            }

            @Override
            public void onStep(Observation obs) throws InterruptedException {
                adapter.onStep(obs);
                ObservationRaw raw      = obs.getRaw().orElseThrow();
                var            allUnits = raw.getUnits();

                int workerCount = 0;
                for (var u : allUnits) {
                    if (!(u.getType() instanceof Units type)) {continue;}
                    if (u.getAlliance() != Alliance.SELF) {
                        if (MINERAL_FIELDS.contains(type)) {
                            patchPositions.putIfAbsent(u.getTag().getValue(),
                                                       new float[]{u.getPosition().getX(), u.getPosition().getY()});
                        }
                        continue;
                    }
                    if (TOWN_HALLS.contains(type)) {
                        thPositions.putIfAbsent(u.getTag().getValue(),
                                                new float[]{u.getPosition().getX(), u.getPosition().getY()});
                    }
                    if (type == Units.PROTOSS_PROBE) {workerCount++;}
                }
                workerCountRef[0] = workerCount;

                if (workerCount >= targetWorkers && measureStartLoop[0] < 0
                    && loopRef[0] > stabilisationTicks * SC2Data.LOOPS_PER_TICK) {
                    measureStartLoop[0] = loopRef[0];
                    System.out.printf("[PROFILER] Measurement window starts at loop %d (tick %d), %d workers%n",
                                      loopRef[0], loopRef[0] / SC2Data.LOOPS_PER_TICK, workerCount);
                }

                if (measureStartLoop[0] >= 0
                    && loopRef[0] < measureStartLoop[0] + measurementTicks * SC2Data.LOOPS_PER_TICK) {
                    for (var u : allUnits) {
                        if (u.getAlliance() != Alliance.SELF) {continue;}
                        if (!(u.getType() instanceof Units ut) || ut != Units.PROTOSS_PROBE) {continue;}
                        boolean carrying = u.getBuffs().stream()
                                            .anyMatch(b -> b.toString().contains("CARRY"));
                        loopData.add(new LoopMineralObs(loopRef[0], u.getTag().getValue(),
                                                        u.getPosition().getX(), u.getPosition().getY(), carrying));
                    }
                }

                loopRef[0]++;
            }

            @Override
            public void onGameEnd(GameResult result) {
                adapter.onGameEnd(result);
            }
        };

        transport.runGameLoop(profiler);
        while (!transport.isRunning()) {Thread.sleep(50);}
        while (transport.isRunning()) {Thread.sleep(100);}

        assertFalse(loopData.isEmpty(), "Should have recorded per-loop data");
        assertTrue(measureStartLoop[0] >= 0,
                   "Should have reached target worker count (" + targetWorkers + "), last seen: " + workerCountRef[0]);

        var mapper = new com.fasterxml.jackson.databind.ObjectMapper()
                             .enable(com.fasterxml.jackson.databind.SerializationFeature.INDENT_OUTPUT);
        var output = Map.of(
                "scenario", scenarioName,
                "map", "TorchesAIE_v4",
                "targetWorkers", targetWorkers,
                "measurementStartLoop", measureStartLoop[0],
                "measurementTicks", measurementTicks,
                "totalObservations", loopData.size(),
                "observations", loopData,
                "patchPositions", patchPositions,
                "thPositions", thPositions);
        java.nio.file.Path projectRoot = java.nio.file.Path.of(System.getProperty("user.dir"));
        java.nio.file.Path outPath = projectRoot.resolve(
                "src/test/resources/profiler/" + scenarioName + "-run1.json");
        java.nio.file.Files.createDirectories(outPath.getParent());
        mapper.writeValue(outPath.toFile(), output);
        System.out.printf("[PROFILER] Wrote %d observations (%d workers x %d loops) to %s%n",
                          loopData.size(), targetWorkers,
                          measurementTicks * SC2Data.LOOPS_PER_TICK, outPath);
    }

    /**
     * Refs #835 — 1 worker routing around a mineral patch obstacle.
     * Creates one probe, moves it back and forth across a mineral patch,
     * recording per-loop position for heading/speed analysis.
     */
    @Test
    void traceWorkerAroundMineral() throws Exception {
        assumeTrue(QuarkusSC2Transport.isSC2Available(),
                   "StarCraft II not installed — skipping live SC2 test");

        QuarkusSC2Transport transport = new QuarkusSC2Transport();
        transport.executablePathOverride = java.util.Optional.ofNullable(System.getProperty("starcraft.sc2.executable-path"));
        transport.sc2Port                = 8168;
        transport.mapName                = "TorchesAIE_v4";
        transport.difficultyStr          = "VERY_EASY";
        transport.aiRaceStr              = "RANDOM";
        transport.botRaceStr             = "PROTOSS";
        transport.connectRetryCount      = 60;
        transport.connectRetryIntervalMs = 5000;
        transport.connect();
        transport.createGame();
        transport.joinGame();

        List<Map<String, Object>> positions     = new ArrayList<>();
        Map<Long, float[]>        patchPos      = new LinkedHashMap<>();
        float[]                   nexusPos      = new float[2];
        float[]                   obstaclePatch = new float[2];
        int[]                     loopRef       = {0};
        long[]                    probeTag      = {0};
        boolean[]                 enemiesKilled = {false};
        boolean[]                 probesKilled  = {false};
        boolean[]                 probeCreated  = {false};
        int[]                     transitCount  = {0};
        int[]                     lastMoveLoop  = {0};
        List<Map<String, Object>> transits      = new ArrayList<>();

        SC2FrameCallback callback = new SC2FrameCallback() {
            @Override
            public void onGameStart(ResponseGameInfo gi) {}

            @Override
            public void onStep(Observation obs) throws InterruptedException {
                var raw      = obs.getRaw().orElseThrow();
                int loop     = loopRef[0]++;
                int gameLoop = obs.getGameLoop();

                List<Long>                                         enemyTags = new ArrayList<>();
                List<com.github.ocraft.s2client.protocol.unit.Tag> probeTags = new ArrayList<>();

                for (var u : raw.getUnits()) {
                    if (!(u.getType() instanceof Units type)) {continue;}
                    if (u.getAlliance() == Alliance.SELF) {
                        if (TOWN_HALLS.contains(type)) {
                            nexusPos[0] = u.getPosition().getX();
                            nexusPos[1] = u.getPosition().getY();
                        }
                        if (type == Units.PROTOSS_PROBE) {probeTags.add(u.getTag());}
                    } else {
                        if (MINERAL_FIELDS.contains(type)) {
                            patchPos.putIfAbsent(u.getTag().getValue(),
                                                 new float[]{u.getPosition().getX(), u.getPosition().getY()});
                        }
                        if (u.getAlliance() == Alliance.ENEMY) {enemyTags.add(u.getTag().getValue());}
                    }
                }

                if (loop == 0 && !enemyTags.isEmpty()) {
                    var kill = SC2APIProtocol.Debug.DebugKillUnit.newBuilder();
                    enemyTags.forEach(kill::addTag);
                    transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                                                                          .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                                                                                                     .setKillUnit(kill.build()).build()).build());
                    enemiesKilled[0] = true;
                }

                if (loop >= 22 && !probesKilled[0] && !probeTags.isEmpty()) {
                    var kill = SC2APIProtocol.Debug.DebugKillUnit.newBuilder();
                    for (var pt : probeTags) {kill.addTag(pt.getValue());}
                    transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                                                                          .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                                                                                                     .setKillUnit(kill.build()).build()).build());
                    probesKilled[0] = true;
                }

                // Pick the rightmost mineral patch near the Nexus (end of line = most isolated)
                if (loop >= 66 && !probeCreated[0] && probesKilled[0]) {
                    float maxX = Float.NEGATIVE_INFINITY;
                    for (var entry : patchPos.entrySet()) {
                        float[] pos = entry.getValue();
                        float d = (float) Math.sqrt(
                                (pos[0] - nexusPos[0]) * (pos[0] - nexusPos[0]) +
                                (pos[1] - nexusPos[1]) * (pos[1] - nexusPos[1]));
                        if (d < 12 && pos[0] > maxX) {
                            maxX             = pos[0];
                            obstaclePatch[0] = pos[0];
                            obstaclePatch[1] = pos[1];
                        }
                    }
                    float startX = obstaclePatch[0];
                    float startY = obstaclePatch[1] - 3.0f;
                    transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                                                                          .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                                                                                                     .setCreateUnit(SC2APIProtocol.Debug.DebugCreateUnit.newBuilder()
                                                                                                                                                                        .setUnitType(84).setOwner(1).setQuantity(1)
                                                                                                                                                                        .setPos(SC2APIProtocol.Common.Point2D.newBuilder()
                                                                                                                                                                                                             .setX(startX).setY(startY).build())
                                                                                                                                                                        .build()).build()).build());
                    probeCreated[0] = true;
                    System.out.printf("[MINERAL-ROUTE] Created probe at (%.1f, %.1f), obstacle patch at (%.1f, %.1f)%n",
                                      startX, startY, obstaclePatch[0], obstaclePatch[1]);
                }

                if (loop == 110 && probeCreated[0] && !probeTags.isEmpty()) {
                    probeTag[0] = probeTags.get(0).getValue();
                    float targetY = obstaclePatch[1] + 3.0f;
                    transport.sendActions(List.of(new ResolvedCommand(probeTags.get(0),
                                                                      com.github.ocraft.s2client.protocol.data.Abilities.MOVE,
                                                                      java.util.Optional.of(com.github.ocraft.s2client.protocol.spatial.Point2d.of(
                                                                              obstaclePatch[0], targetY)))));
                    transitCount[0]++;
                    lastMoveLoop[0] = loop;
                    var t = new LinkedHashMap<String, Object>();
                    t.put("loop", loop);
                    t.put("direction", "north");
                    t.put("targetX", (double) obstaclePatch[0]);
                    t.put("targetY", (double) targetY);
                    transits.add(t);
                    System.out.printf("[MINERAL-ROUTE] Transit %d → north (%.1f, %.1f)%n",
                                      transitCount[0], obstaclePatch[0], targetY);
                }

                if (loop > 110 && probeTag[0] != 0 && (loop - 110) % 80 == 0 && transitCount[0] < 10) {
                    boolean goNorth = transitCount[0] % 2 == 0;
                    float   targetY = goNorth ? obstaclePatch[1] + 3.0f : obstaclePatch[1] - 3.0f;
                    for (var u : raw.getUnits()) {
                        if (u.getTag().getValue() == probeTag[0]) {
                            transport.sendActions(List.of(new ResolvedCommand(u.getTag(),
                                                                              com.github.ocraft.s2client.protocol.data.Abilities.MOVE,
                                                                              java.util.Optional.of(com.github.ocraft.s2client.protocol.spatial.Point2d.of(
                                                                                      obstaclePatch[0], targetY)))));
                            transitCount[0]++;
                            lastMoveLoop[0] = loop;
                            var t = new LinkedHashMap<String, Object>();
                            t.put("loop", loop);
                            t.put("direction", goNorth ? "north" : "south");
                            t.put("targetX", (double) obstaclePatch[0]);
                            t.put("targetY", (double) targetY);
                            transits.add(t);
                            System.out.printf("[MINERAL-ROUTE] Transit %d → %s (%.1f, %.1f)%n",
                                              transitCount[0], goNorth ? "north" : "south", obstaclePatch[0], targetY);
                            break;
                        }
                    }
                }

                if (loop >= 100 && probeTag[0] != 0) {
                    for (var u : raw.getUnits()) {
                        if (u.getTag().getValue() == probeTag[0]) {
                            var m = new LinkedHashMap<String, Object>();
                            m.put("gameLoop", gameLoop);
                            m.put("x", (double) u.getPosition().getX());
                            m.put("y", (double) u.getPosition().getY());
                            positions.add(m);
                        }
                    }
                }

                if (transitCount[0] >= 10 && loop > lastMoveLoop[0] + 80) {
                    transport.quit();
                }
            }

            @Override
            public void onGameEnd(GameResult result) {}
        };

        transport.runGameLoop(callback);
        while (!transport.isRunning()) {Thread.sleep(50);}
        while (transport.isRunning()) {Thread.sleep(100);}

        assertFalse(positions.isEmpty(), "Should have recorded positions");

        var mapper = new com.fasterxml.jackson.databind.ObjectMapper()
                             .enable(com.fasterxml.jackson.databind.SerializationFeature.INDENT_OUTPUT);
        var output = new LinkedHashMap<String, Object>();
        output.put("scenario", "mineral-obstacle-routing");
        output.put("map", "TorchesAIE_v4");
        output.put("obstaclePatch", Map.of("x", (double) obstaclePatch[0], "y", (double) obstaclePatch[1]));
        output.put("nexusPosition", Map.of("x", (double) nexusPos[0], "y", (double) nexusPos[1]));
        output.put("transits", transits);
        output.put("allPatches", patchPos);
        output.put("positions", positions);
        java.nio.file.Path outPath = java.nio.file.Path.of(System.getProperty("user.dir"))
                                                       .resolve("src/test/resources/profiler/mineral-obstacle-routing-run1.json");
        java.nio.file.Files.createDirectories(outPath.getParent());
        mapper.writeValue(outPath.toFile(), output);
        System.out.printf("[MINERAL-ROUTE] Wrote %d positions, %d transits to %s%n",
                          positions.size(), transits.size(), outPath);
    }

    /**
     * Refs #836 — 1 worker routing around the Nexus (5×5 building).
     * Multiple back-and-forth transits with JSON output for heading/speed analysis.
     */
    @Test
    void traceWorkerAroundNexus() throws Exception {
        assumeTrue(QuarkusSC2Transport.isSC2Available(),
                   "StarCraft II not installed — skipping live SC2 test");

        QuarkusSC2Transport transport = new QuarkusSC2Transport();
        transport.executablePathOverride = java.util.Optional.ofNullable(System.getProperty("starcraft.sc2.executable-path"));
        transport.sc2Port                = 8168;
        transport.mapName                = "TorchesAIE_v4";
        transport.difficultyStr          = "VERY_EASY";
        transport.aiRaceStr              = "RANDOM";
        transport.botRaceStr             = "PROTOSS";
        transport.connectRetryCount      = 60;
        transport.connectRetryIntervalMs = 5000;
        transport.connect();
        transport.createGame();
        transport.joinGame();

        List<Map<String, Object>> positions     = new ArrayList<>();
        float[]                   nexusPos      = new float[2];
        int[]                     loopRef       = {0};
        long[]                    probeTag      = {0};
        boolean[]                 enemiesKilled = {false};
        boolean[]                 probesKilled  = {false};
        boolean[]                 probeCreated  = {false};
        int[]                     transitCount  = {0};
        int[]                     lastMoveLoop  = {0};
        List<Map<String, Object>> transits      = new ArrayList<>();

        SC2FrameCallback callback = new SC2FrameCallback() {
            @Override
            public void onGameStart(ResponseGameInfo gi) {}

            @Override
            public void onStep(Observation obs) throws InterruptedException {
                var raw      = obs.getRaw().orElseThrow();
                int loop     = loopRef[0]++;
                int gameLoop = obs.getGameLoop();

                List<Long>                                         enemyTags = new ArrayList<>();
                List<com.github.ocraft.s2client.protocol.unit.Tag> probeTags = new ArrayList<>();

                for (var u : raw.getUnits()) {
                    if (!(u.getType() instanceof Units type)) {continue;}
                    if (u.getAlliance() == Alliance.SELF) {
                        if (TOWN_HALLS.contains(type)) {
                            nexusPos[0] = u.getPosition().getX();
                            nexusPos[1] = u.getPosition().getY();
                        }
                        if (type == Units.PROTOSS_PROBE) {probeTags.add(u.getTag());}
                    } else if (u.getAlliance() == Alliance.ENEMY) {
                        enemyTags.add(u.getTag().getValue());
                    }
                }

                if (loop == 0 && !enemyTags.isEmpty()) {
                    var kill = SC2APIProtocol.Debug.DebugKillUnit.newBuilder();
                    enemyTags.forEach(kill::addTag);
                    transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                                                                          .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                                                                                                     .setKillUnit(kill.build()).build()).build());
                    enemiesKilled[0] = true;
                }

                if (loop >= 22 && !probesKilled[0] && !probeTags.isEmpty()) {
                    var kill = SC2APIProtocol.Debug.DebugKillUnit.newBuilder();
                    for (var pt : probeTags) {kill.addTag(pt.getValue());}
                    transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                                                                          .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                                                                                                     .setKillUnit(kill.build()).build()).build());
                    probesKilled[0] = true;
                }

                // Create probe 6u left of the Nexus center (outside the 2.5u half-width)
                if (loop >= 66 && !probeCreated[0] && probesKilled[0]) {
                    float startX = nexusPos[0] - 6.0f;
                    float startY = nexusPos[1];
                    transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                                                                          .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                                                                                                     .setCreateUnit(SC2APIProtocol.Debug.DebugCreateUnit.newBuilder()
                                                                                                                                                                        .setUnitType(84).setOwner(1).setQuantity(1)
                                                                                                                                                                        .setPos(SC2APIProtocol.Common.Point2D.newBuilder()
                                                                                                                                                                                                             .setX(startX).setY(startY).build())
                                                                                                                                                                        .build()).build()).build());
                    probeCreated[0] = true;
                    System.out.printf("[NEXUS-ROUTE] Created probe at (%.1f, %.1f), Nexus at (%.1f, %.1f)%n",
                                      startX, startY, nexusPos[0], nexusPos[1]);
                }

                if (loop == 110 && probeCreated[0] && !probeTags.isEmpty()) {
                    probeTag[0] = probeTags.get(0).getValue();
                    float targetX = nexusPos[0] + 6.0f;
                    transport.sendActions(List.of(new ResolvedCommand(probeTags.get(0),
                                                                      com.github.ocraft.s2client.protocol.data.Abilities.MOVE,
                                                                      java.util.Optional.of(com.github.ocraft.s2client.protocol.spatial.Point2d.of(
                                                                              targetX, nexusPos[1])))));
                    transitCount[0]++;
                    lastMoveLoop[0] = loop;
                    var t = new LinkedHashMap<String, Object>();
                    t.put("loop", loop);
                    t.put("direction", "right");
                    t.put("targetX", (double) targetX);
                    t.put("targetY", (double) nexusPos[1]);
                    transits.add(t);
                    System.out.printf("[NEXUS-ROUTE] Transit %d → right (%.1f, %.1f)%n",
                                      transitCount[0], targetX, nexusPos[1]);
                }

                // 100-loop intervals (Nexus is 5×5, path is longer than around a 2×1 patch)
                if (loop > 110 && probeTag[0] != 0 && (loop - 110) % 100 == 0 && transitCount[0] < 8) {
                    boolean goRight = transitCount[0] % 2 == 0;
                    float   targetX = goRight ? nexusPos[0] + 6.0f : nexusPos[0] - 6.0f;
                    for (var u : raw.getUnits()) {
                        if (u.getTag().getValue() == probeTag[0]) {
                            transport.sendActions(List.of(new ResolvedCommand(u.getTag(),
                                                                              com.github.ocraft.s2client.protocol.data.Abilities.MOVE,
                                                                              java.util.Optional.of(com.github.ocraft.s2client.protocol.spatial.Point2d.of(
                                                                                      targetX, nexusPos[1])))));
                            transitCount[0]++;
                            lastMoveLoop[0] = loop;
                            var t = new LinkedHashMap<String, Object>();
                            t.put("loop", loop);
                            t.put("direction", goRight ? "right" : "left");
                            t.put("targetX", (double) targetX);
                            t.put("targetY", (double) nexusPos[1]);
                            transits.add(t);
                            System.out.printf("[NEXUS-ROUTE] Transit %d → %s (%.1f, %.1f)%n",
                                              transitCount[0], goRight ? "right" : "left", targetX, nexusPos[1]);
                            break;
                        }
                    }
                }

                if (loop >= 100 && probeTag[0] != 0) {
                    for (var u : raw.getUnits()) {
                        if (u.getTag().getValue() == probeTag[0]) {
                            var m = new LinkedHashMap<String, Object>();
                            m.put("gameLoop", gameLoop);
                            m.put("x", (double) u.getPosition().getX());
                            m.put("y", (double) u.getPosition().getY());
                            positions.add(m);
                        }
                    }
                }

                if (transitCount[0] >= 8 && loop > lastMoveLoop[0] + 100) {
                    transport.quit();
                }
            }

            @Override
            public void onGameEnd(GameResult result) {}
        };

        transport.runGameLoop(callback);
        while (!transport.isRunning()) {Thread.sleep(50);}
        while (transport.isRunning()) {Thread.sleep(100);}

        assertFalse(positions.isEmpty(), "Should have recorded positions");

        var mapper = new com.fasterxml.jackson.databind.ObjectMapper()
                             .enable(com.fasterxml.jackson.databind.SerializationFeature.INDENT_OUTPUT);
        var output = new LinkedHashMap<String, Object>();
        output.put("scenario", "nexus-obstacle-routing");
        output.put("map", "TorchesAIE_v4");
        output.put("nexusPosition", Map.of("x", (double) nexusPos[0], "y", (double) nexusPos[1]));
        output.put("transits", transits);
        output.put("positions", positions);
        java.nio.file.Path outPath = java.nio.file.Path.of(System.getProperty("user.dir"))
                                                       .resolve("src/test/resources/profiler/nexus-obstacle-routing-run1.json");
        java.nio.file.Files.createDirectories(outPath.getParent());
        mapper.writeValue(outPath.toFile(), output);
        System.out.printf("[NEXUS-ROUTE] Wrote %d positions, %d transits to %s%n",
                          positions.size(), transits.size(), outPath);
    }

    /**
     * Refs #837 — 2 workers gathering from the same mineral patch.
     * Isolates contention behavior: who mines, who waits, does the waiter reroute.
     */
    @Test
    void profileContention_2workers1patch() throws Exception {
        profileContention(2, "contention-2w1p");
    }

    /**
     * Refs #837 — 3 workers gathering from the same mineral patch.
     * Maximum single-patch contention: reroute trigger, wait threshold, assignment persistence.
     */
    @Test
    void profileContention_3workers1patch() throws Exception {
        profileContention(3, "contention-3w1p");
    }

    private void profileContention(int workerCount, String scenarioName) throws Exception {
        assumeTrue(QuarkusSC2Transport.isSC2Available(),
                   "StarCraft II not installed — skipping live SC2 test");

        QuarkusSC2Transport transport = new QuarkusSC2Transport();
        transport.executablePathOverride = java.util.Optional.ofNullable(System.getProperty("starcraft.sc2.executable-path"));
        transport.sc2Port                = 8168;
        transport.mapName                = "TorchesAIE_v4";
        transport.difficultyStr          = "VERY_EASY";
        transport.aiRaceStr              = "RANDOM";
        transport.botRaceStr             = "PROTOSS";
        transport.connectRetryCount      = 60;
        transport.connectRetryIntervalMs = 5000;
        transport.connect();
        transport.createGame();
        transport.joinGame();

        List<LoopMineralObs> loopData         = new ArrayList<>();
        Map<Long, float[]>   patchPos         = new LinkedHashMap<>();
        Map<Long, float[]>   thPos            = new LinkedHashMap<>();
        int[]                loopRef          = {0};
        boolean[]            enemiesKilled    = {false};
        boolean[]            probesKilled     = {false};
        boolean[]            probesCreated    = {false};
        boolean[]            gathering        = {false};
        long[]               targetMineralTag = {0};
        int[]                measureStart     = {-1};

        SC2FrameCallback callback = new SC2FrameCallback() {
            @Override
            public void onGameStart(ResponseGameInfo gi) {}

            @Override
            public void onStep(Observation obs) throws InterruptedException {
                var raw      = obs.getRaw().orElseThrow();
                int loop     = loopRef[0]++;
                int gameLoop = obs.getGameLoop();

                List<Long>                                         enemyTags = new ArrayList<>();
                List<com.github.ocraft.s2client.protocol.unit.Tag> probeTags = new ArrayList<>();

                for (var u : raw.getUnits()) {
                    if (!(u.getType() instanceof Units type)) {continue;}
                    if (u.getAlliance() == Alliance.SELF) {
                        if (TOWN_HALLS.contains(type)) {
                            thPos.putIfAbsent(u.getTag().getValue(),
                                              new float[]{u.getPosition().getX(), u.getPosition().getY()});
                        }
                        if (type == Units.PROTOSS_PROBE) {probeTags.add(u.getTag());}
                    } else {
                        if (MINERAL_FIELDS.contains(type)) {
                            patchPos.putIfAbsent(u.getTag().getValue(),
                                                 new float[]{u.getPosition().getX(), u.getPosition().getY()});
                        }
                        if (u.getAlliance() == Alliance.ENEMY) {enemyTags.add(u.getTag().getValue());}
                    }
                }

                if (loop == 0 && !enemyTags.isEmpty()) {
                    var kill = SC2APIProtocol.Debug.DebugKillUnit.newBuilder();
                    enemyTags.forEach(kill::addTag);
                    transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                                                                          .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                                                                                                     .setKillUnit(kill.build()).build()).build());
                    enemiesKilled[0] = true;
                }

                if (loop >= 22 && !probesKilled[0] && !probeTags.isEmpty()) {
                    var kill = SC2APIProtocol.Debug.DebugKillUnit.newBuilder();
                    for (var pt : probeTags) {kill.addTag(pt.getValue());}
                    transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                                                                          .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                                                                                                     .setKillUnit(kill.build()).build()).build());
                    probesKilled[0] = true;
                }

                if (loop >= 66 && !probesCreated[0] && probesKilled[0] && !thPos.isEmpty()) {
                    float[] th        = thPos.values().iterator().next();
                    float   centX     = 0, centY = 0;
                    int     nearCount = 0;
                    for (var pos : patchPos.values()) {
                        double d = Math.sqrt((pos[0] - th[0]) * (pos[0] - th[0]) + (pos[1] - th[1]) * (pos[1] - th[1]));
                        if (d < 12) {
                            centX += pos[0];
                            centY += pos[1];
                            nearCount++;
                        }
                    }
                    centX /= nearCount;
                    centY /= nearCount;
                    double dx     = centX - th[0], dy = centY - th[1];
                    double dist   = Math.sqrt(dx * dx + dy * dy);
                    float  rallyX = (float) (th[0] + dx / dist * 2.75);
                    float  rallyY = (float) (th[1] + dy / dist * 2.75);

                    transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                                                                          .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                                                                                                     .setCreateUnit(SC2APIProtocol.Debug.DebugCreateUnit.newBuilder()
                                                                                                                                                                        .setUnitType(84).setOwner(1).setQuantity(workerCount)
                                                                                                                                                                        .setPos(SC2APIProtocol.Common.Point2D.newBuilder()
                                                                                                                                                                                                             .setX(rallyX).setY(rallyY).build())
                                                                                                                                                                        .build()).build()).build());
                    probesCreated[0] = true;
                    System.out.printf("[CONTENTION-%dw] Created %d probes at rally (%.1f, %.1f)%n",
                                      workerCount, workerCount, rallyX, rallyY);
                }

                if (loop >= 110 && !gathering[0] && probesCreated[0] && probeTags.size() >= workerCount) {
                    float[] th       = thPos.values().iterator().next();
                    double  bestDist = Double.MAX_VALUE;
                    for (var entry : patchPos.entrySet()) {
                        float[] pos = entry.getValue();
                        double  d   = Math.sqrt((pos[0] - th[0]) * (pos[0] - th[0]) + (pos[1] - th[1]) * (pos[1] - th[1]));
                        if (d < 12 && d < bestDist) {
                            bestDist            = d;
                            targetMineralTag[0] = entry.getKey();
                        }
                    }
                    float[]               targetP = patchPos.get(targetMineralTag[0]);
                    List<ResolvedCommand> cmds    = new ArrayList<>();
                    for (var pt : probeTags) {
                        cmds.add(ResolvedCommand.targetUnit(pt,
                                                            com.github.ocraft.s2client.protocol.data.Abilities.HARVEST_GATHER_PROBE,
                                                            targetMineralTag[0]));
                    }
                    transport.sendActions(cmds);
                    gathering[0] = true;
                    System.out.printf("[CONTENTION-%dw] Sent %d probes to mineral at (%.1f, %.1f)%n",
                                      workerCount, probeTags.size(), targetP[0], targetP[1]);
                }

                // Measurement after 100 ticks of stabilization
                if (gathering[0] && measureStart[0] < 0 && loop >= 2200) {
                    measureStart[0] = loop;
                    System.out.printf("[CONTENTION-%dw] Measurement starts at loop %d%n", workerCount, loop);
                }

                if (measureStart[0] >= 0 && loop < measureStart[0] + 100 * SC2Data.LOOPS_PER_TICK) {
                    for (var u : raw.getUnits()) {
                        if (u.getAlliance() != Alliance.SELF) {continue;}
                        if (!(u.getType() instanceof Units ut) || ut != Units.PROTOSS_PROBE) {continue;}
                        boolean carrying = u.getBuffs().stream()
                                            .anyMatch(b -> b.toString().contains("CARRY"));
                        loopData.add(new LoopMineralObs(gameLoop, u.getTag().getValue(),
                                                        u.getPosition().getX(), u.getPosition().getY(), carrying));
                    }
                }

                if (measureStart[0] >= 0 && loop >= measureStart[0] + 105 * SC2Data.LOOPS_PER_TICK) {
                    transport.quit();
                }
            }

            @Override
            public void onGameEnd(GameResult result) {}
        };

        transport.runGameLoop(callback);
        while (!transport.isRunning()) {Thread.sleep(50);}
        while (transport.isRunning()) {Thread.sleep(100);}

        assertFalse(loopData.isEmpty(), "Should have recorded per-loop data");

        var mapper = new com.fasterxml.jackson.databind.ObjectMapper()
                             .enable(com.fasterxml.jackson.databind.SerializationFeature.INDENT_OUTPUT);
        var output = new LinkedHashMap<String, Object>();
        output.put("scenario", scenarioName);
        output.put("map", "TorchesAIE_v4");
        output.put("targetWorkers", workerCount);
        output.put("targetMineralTag", targetMineralTag[0]);
        output.put("measurementStartLoop", measureStart[0]);
        output.put("totalObservations", loopData.size());
        output.put("observations", loopData);
        output.put("patchPositions", patchPos);
        output.put("thPositions", thPos);
        java.nio.file.Path outPath = java.nio.file.Path.of(System.getProperty("user.dir"))
                                                       .resolve("src/test/resources/profiler/" + scenarioName + "-run1.json");
        java.nio.file.Files.createDirectories(outPath.getParent());
        mapper.writeValue(outPath.toFile(), output);
        System.out.printf("[CONTENTION-%dw] Wrote %d observations to %s%n",
                          workerCount, loopData.size(), outPath);
    }


// --- #840 Debug-create distribution recording ---

    @Test
    void profileDebugCreate1w() throws Exception {
        recordDebugCreateDistribution(1, "debug-create-1w", 300, 500);
    }

    @Test
    void profileDebugCreate8w() throws Exception {
        recordDebugCreateDistribution(8, "debug-create-8w", 300, 500);
    }

    @Test
    void profileDebugCreate2w() throws Exception {
        recordDebugCreateDistribution(2, "debug-create-2w", 300, 500);
    }

    @Test
    void profileDebugCreate3w() throws Exception {
        recordDebugCreateDistribution(3, "debug-create-3w", 300, 500);
    }

    @Test
    void profileDebugCreate4w() throws Exception {
        recordDebugCreateDistribution(4, "debug-create-4w", 300, 500);
    }

    @Test
    void profileDebugCreate5w() throws Exception {
        recordDebugCreateDistribution(5, "debug-create-5w", 300, 500);
    }

    @Test
    void profileDebugCreate6w() throws Exception {
        recordDebugCreateDistribution(6, "debug-create-6w", 300, 500);
    }

    @Test
    void profileDebugCreate7w() throws Exception {
        recordDebugCreateDistribution(7, "debug-create-7w", 300, 500);
    }

    @Test
    void profileDebugCreate9w() throws Exception {
        recordDebugCreateDistribution(9, "debug-create-9w", 300, 800);
    }

    @Test void profileDebugCreate1w_far() throws Exception { recordDebugCreateDistribution(1, "debug-create-1w-far", 300, 500, PatchTarget.FARTHEST); }
    @Test void profileDebugCreate2w_far() throws Exception { recordDebugCreateDistribution(2, "debug-create-2w-far", 300, 500, PatchTarget.FARTHEST); }
    @Test void profileDebugCreate3w_far() throws Exception { recordDebugCreateDistribution(3, "debug-create-3w-far", 300, 500, PatchTarget.FARTHEST); }
    @Test void profileDebugCreate4w_far() throws Exception { recordDebugCreateDistribution(4, "debug-create-4w-far", 300, 500, PatchTarget.FARTHEST); }
    @Test void profileDebugCreate5w_far() throws Exception { recordDebugCreateDistribution(5, "debug-create-5w-far", 300, 500, PatchTarget.FARTHEST); }
    @Test void profileDebugCreate6w_far() throws Exception { recordDebugCreateDistribution(6, "debug-create-6w-far", 300, 500, PatchTarget.FARTHEST); }
    @Test void profileDebugCreate7w_far() throws Exception { recordDebugCreateDistribution(7, "debug-create-7w-far", 300, 500, PatchTarget.FARTHEST); }
    @Test void profileDebugCreate8w_far() throws Exception { recordDebugCreateDistribution(8, "debug-create-8w-far", 300, 500, PatchTarget.FARTHEST); }
    @Test void profileDebugCreate9w_far() throws Exception { recordDebugCreateDistribution(9, "debug-create-9w-far", 300, 800, PatchTarget.FARTHEST); }
    @Test void profileDebugCreate10w_far() throws Exception { recordDebugCreateDistribution(10, "debug-create-10w-far", 300, 800, PatchTarget.FARTHEST); }

    @Test void profileDebugCreate1w_mid() throws Exception { recordDebugCreateDistribution(1, "debug-create-1w-mid", 300, 500, PatchTarget.SECOND_FROM_END); }
    @Test void profileDebugCreate2w_mid() throws Exception { recordDebugCreateDistribution(2, "debug-create-2w-mid", 300, 500, PatchTarget.SECOND_FROM_END); }
    @Test void profileDebugCreate3w_mid() throws Exception { recordDebugCreateDistribution(3, "debug-create-3w-mid", 300, 500, PatchTarget.SECOND_FROM_END); }
    @Test void profileDebugCreate4w_mid() throws Exception { recordDebugCreateDistribution(4, "debug-create-4w-mid", 300, 500, PatchTarget.SECOND_FROM_END); }
    @Test void profileDebugCreate5w_mid() throws Exception { recordDebugCreateDistribution(5, "debug-create-5w-mid", 300, 500, PatchTarget.SECOND_FROM_END); }
    @Test void profileDebugCreate6w_mid() throws Exception { recordDebugCreateDistribution(6, "debug-create-6w-mid", 300, 500, PatchTarget.SECOND_FROM_END); }
    @Test void profileDebugCreate7w_mid() throws Exception { recordDebugCreateDistribution(7, "debug-create-7w-mid", 300, 500, PatchTarget.SECOND_FROM_END); }
    @Test void profileDebugCreate8w_mid() throws Exception { recordDebugCreateDistribution(8, "debug-create-8w-mid", 300, 500, PatchTarget.SECOND_FROM_END); }
    @Test void profileDebugCreate9w_mid() throws Exception { recordDebugCreateDistribution(9, "debug-create-9w-mid", 300, 800, PatchTarget.SECOND_FROM_END); }
    @Test void profileDebugCreate10w_mid() throws Exception { recordDebugCreateDistribution(10, "debug-create-10w-mid", 300, 800, PatchTarget.SECOND_FROM_END); }

    @Test void profileDebugCreate1w_p0() throws Exception {recordDebugCreateByIndex(1, "debug-create-1w-p0", 300, 500, 0);}
    @Test void profileDebugCreate1w_p1() throws Exception {recordDebugCreateByIndex(1, "debug-create-1w-p1", 300, 500, 1);}
    @Test void profileDebugCreate1w_p2() throws Exception {recordDebugCreateByIndex(1, "debug-create-1w-p2", 300, 500, 2);}
    @Test void profileDebugCreate1w_p3() throws Exception {recordDebugCreateByIndex(1, "debug-create-1w-p3", 300, 500, 3);}
    @Test void profileDebugCreate1w_p4() throws Exception {recordDebugCreateByIndex(1, "debug-create-1w-p4", 300, 500, 4);}
    @Test void profileDebugCreate1w_p5() throws Exception {recordDebugCreateByIndex(1, "debug-create-1w-p5", 300, 500, 5);}
    @Test void profileDebugCreate1w_p6() throws Exception {recordDebugCreateByIndex(1, "debug-create-1w-p6", 300, 500, 6);}
    @Test void profileDebugCreate1w_p7() throws Exception {recordDebugCreateByIndex(1, "debug-create-1w-p7", 300, 500, 7);}

    @Test
    void profileDebugCreate4w_p0() throws Exception         {recordDebugCreateByIndex(4, "debug-create-4w-p0", 300, 500, 0);}

    @Test
    void profileDebugCreate4w_p1() throws Exception         {recordDebugCreateByIndex(4, "debug-create-4w-p1", 300, 500, 1);}

    @Test
    void profileDebugCreate4w_p2() throws Exception         {recordDebugCreateByIndex(4, "debug-create-4w-p2", 300, 500, 2);}

    @Test
    void profileDebugCreate4w_p3() throws Exception         {recordDebugCreateByIndex(4, "debug-create-4w-p3", 300, 500, 3);}

    @Test
    void profileDebugCreate4w_p4() throws Exception         {recordDebugCreateByIndex(4, "debug-create-4w-p4", 300, 500, 4);}

    @Test
    void profileDebugCreate4w_p5() throws Exception         {recordDebugCreateByIndex(4, "debug-create-4w-p5", 300, 500, 5);}

    @Test
    void profileDebugCreate4w_p6() throws Exception         {recordDebugCreateByIndex(4, "debug-create-4w-p6", 300, 500, 6);}

    @Test
    void profileDebugCreate4w_p7() throws Exception         {recordDebugCreateByIndex(4, "debug-create-4w-p7", 300, 500, 7);}
    // Combinatorial redistribution tests: pre-place workers, then send more to a target
    // Naming: pre{preAssign}_to_p{target}_{testCount}w
    // e.g., pre_p3x1_to_p1_2w = 1 worker on p3, then send 2 to p1

    @Test
    void pre_p3x1_to_p1_2w() throws Exception     {recordCombinatorialRedistribution("pre-p3x1-to-p1-2w", new int[]{0, 0, 0, 1, 0, 0, 0, 0}, 1, 2);}

    @Test
    void pre_p0p2_to_p1_4w() throws Exception     {recordCombinatorialRedistribution("pre-p0p2-to-p1-4w", new int[]{1, 0, 1, 0, 0, 0, 0, 0}, 1, 4);}

    @Test
    void pre_p0p1p2p3_to_p4_4w() throws Exception {recordCombinatorialRedistribution("pre-p0to3-to-p4-4w", new int[]{1, 1, 1, 1, 0, 0, 0, 0}, 4, 4);}

    @Test
    void pre_p1x2_to_p1_2w() throws Exception     {recordCombinatorialRedistribution("pre-p1x2-to-p1-2w", new int[]{0, 2, 0, 0, 0, 0, 0, 0}, 1, 2);}

    @Test
    void pre_p5p6p7_to_p4_4w() throws Exception   {recordCombinatorialRedistribution("pre-p5to7-to-p4-4w", new int[]{0, 0, 0, 0, 0, 1, 1, 1}, 4, 4);}

    @Test
    void pre_p1x2_to_p0_4w() throws Exception     {recordCombinatorialRedistribution("pre-p1x2-to-p0-4w", new int[]{0, 2, 0, 0, 0, 0, 0, 0}, 0, 4);}

    @Test
    void pre_p4p5_to_p3_4w() throws Exception     {recordCombinatorialRedistribution("pre-p4p5-to-p3-4w", new int[]{0, 0, 0, 0, 1, 1, 0, 0}, 3, 4);}

    @Test
    void pre_p2p3_to_p4_4w() throws Exception     {recordCombinatorialRedistribution("pre-p2p3-to-p4-4w", new int[]{0, 0, 1, 1, 0, 0, 0, 0}, 4, 4);}


    @Test
    void profileDebugCreate10w() throws Exception {
        recordDebugCreateDistribution(10, "debug-create-10w", 300, 800);
    }

    @Test
    void profileDebugCreate11w() throws Exception {
        recordDebugCreateDistribution(11, "debug-create-11w", 300, 800);
    }

    @Test
    void profileDebugCreate12w() throws Exception {
        recordDebugCreateDistribution(12, "debug-create-12w", 300, 800);
    }

    @Test
    void profileDebugCreate16w() throws Exception {
        recordDebugCreateDistribution(16, "debug-create-16w", 300, 1000);
    }

    @Test
    void profileDebugCreate24w() throws Exception {
        recordDebugCreateDistribution(24, "debug-create-24w", 300, 1500);
    }


    @Test
    void profileDebugCreate36w() throws Exception {
        recordDebugCreateDistribution(36, "debug-create-36w", 300, 500);
    }

    @Test
    void profileProductionRamp36w() throws Exception {
        assumeTrue(QuarkusSC2Transport.isSC2Available(),
                   "StarCraft II not installed — skipping live SC2 test");

        QuarkusSC2Transport transport = new QuarkusSC2Transport();
        transport.executablePathOverride = java.util.Optional.ofNullable(System.getProperty("starcraft.sc2.executable-path"));
        transport.sc2Port                = 8168;
        transport.mapName                = "TorchesAIE_v4";
        transport.difficultyStr          = "VERY_EASY";
        transport.aiRaceStr              = "RANDOM";
        transport.botRaceStr             = "PROTOSS";
        transport.connectRetryCount      = 60;
        transport.connectRetryIntervalMs = 5000;
        transport.connect();
        transport.createGame();
        transport.joinGame();

        List<LoopMineralObs> loopData       = new ArrayList<>();
        Map<Long, float[]>   patchPositions = new LinkedHashMap<>();
        Map<Long, float[]>   thPositions    = new LinkedHashMap<>();
        int[]                loopRef        = {0};
        boolean[]            enemiesKilled  = {false};

        PlaybookSC2Adapter adapter = new PlaybookSC2Adapter(
                transport, "playbooks/cal-single-base-probes.yaml");

        SC2FrameCallback profiler = new SC2FrameCallback() {
            @Override
            public void onGameStart(ResponseGameInfo gameInfo) {
                adapter.onGameStart(gameInfo);
            }

            @Override
            public void onStep(Observation obs) throws InterruptedException {
                adapter.onStep(obs);
                ObservationRaw raw  = obs.getRaw().orElseThrow();
                int            loop = loopRef[0]++;

                var allUnits = raw.getUnits();

                if (!enemiesKilled[0] && loop >= 22) {
                    var killBuilder = SC2APIProtocol.Debug.DebugKillUnit.newBuilder();
                    int killCount   = 0;
                    for (var u : allUnits) {
                        if (u.getAlliance() == Alliance.ENEMY) {
                            killBuilder.addTag(u.getTag().getValue());
                            killCount++;
                        }
                    }
                    if (killCount > 0) {
                        transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                                                                              .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                                                                                                         .setKillUnit(killBuilder.build()).build())
                                                                              .build());
                    }
                    enemiesKilled[0] = true;
                }

                for (var u : allUnits) {
                    if (!(u.getType() instanceof Units type)) {continue;}
                    if (u.getAlliance() != Alliance.SELF) {
                        if (MINERAL_FIELDS.contains(type)) {
                            patchPositions.putIfAbsent(u.getTag().getValue(),
                                                       new float[]{u.getPosition().getX(), u.getPosition().getY()});
                        }
                        continue;
                    }
                    if (TOWN_HALLS.contains(type)) {
                        thPositions.putIfAbsent(u.getTag().getValue(),
                                                new float[]{u.getPosition().getX(), u.getPosition().getY()});
                    }
                }

                if (loop >= 22) {
                    for (var u : allUnits) {
                        if (u.getAlliance() != Alliance.SELF) {continue;}
                        if (!(u.getType() instanceof Units ut) || ut != Units.PROTOSS_PROBE) {continue;}
                        boolean carrying = u.getBuffs().stream()
                                            .anyMatch(b -> b.toString().contains("CARRY"));
                        loopData.add(new LoopMineralObs(loop, u.getTag().getValue(),
                                                        u.getPosition().getX(), u.getPosition().getY(), carrying));
                    }
                }

                int probeCount = 0;
                for (var u : allUnits) {
                    if (u.getAlliance() == Alliance.SELF
                        && u.getType() instanceof Units ut && ut == Units.PROTOSS_PROBE) {
                        probeCount++;
                    }
                }
                if (probeCount >= 36 && loop > 300 * io.quarkmind.domain.SC2Data.LOOPS_PER_TICK) {
                    throw new InterruptedException("Done recording — 36 workers reached");
                }
            }

            @Override
            public void onGameEnd(GameResult result) {
                adapter.onGameEnd(result);
            }
        };

        transport.runGameLoop(profiler);
        while (!transport.isRunning()) {Thread.sleep(50);}
        while (transport.isRunning()) {Thread.sleep(100);}

        assertFalse(loopData.isEmpty(), "Should have recorded per-loop data");

        var mapper = new com.fasterxml.jackson.databind.ObjectMapper()
                             .enable(com.fasterxml.jackson.databind.SerializationFeature.INDENT_OUTPUT);
        var output = new LinkedHashMap<String, Object>();
        output.put("scenario", "production-ramp-36w");
        output.put("map", "TorchesAIE_v4");
        output.put("targetWorkers", 36);
        output.put("totalObservations", loopData.size());
        output.put("observations", loopData);
        output.put("patchPositions", patchPositions);
        output.put("thPositions", thPositions);
        java.nio.file.Path outPath = java.nio.file.Path.of(System.getProperty("user.dir"))
                                                       .resolve("src/test/resources/profiler/production-ramp-36w-run1.json");
        java.nio.file.Files.createDirectories(outPath.getParent());
        mapper.writeValue(outPath.toFile(), output);
        System.out.printf("[ProductionRamp] Wrote %d observations to %s%n",
                          loopData.size(), outPath);
    }


    enum PatchTarget { NEAREST, FARTHEST, SECOND_FROM_END }

    private void recordDebugCreateDistribution(int workerCount, String scenarioName,
                                               int stabilisationLoops, int measurementLoops) throws Exception {
        recordDebugCreateDistribution(workerCount, scenarioName, stabilisationLoops, measurementLoops, PatchTarget.NEAREST);
    }

    private void recordDebugCreateDistribution(int workerCount, String scenarioName,
                                               int stabilisationLoops, int measurementLoops,
                                               PatchTarget patchTarget) throws Exception {
        assumeTrue(QuarkusSC2Transport.isSC2Available(),
                   "StarCraft II not installed — skipping live SC2 test");

        QuarkusSC2Transport transport = new QuarkusSC2Transport();
        transport.executablePathOverride = java.util.Optional.ofNullable(System.getProperty("starcraft.sc2.executable-path"));
        transport.sc2Port                = 8168;
        transport.mapName                = "TorchesAIE_v4";
        transport.difficultyStr          = "VERY_EASY";
        transport.aiRaceStr              = "RANDOM";
        transport.botRaceStr             = "PROTOSS";
        transport.connectRetryCount      = 60;
        transport.connectRetryIntervalMs = 5000;
        transport.connect();
        transport.createGame();
        transport.joinGame();

        List<LoopMineralObs> loopData       = new ArrayList<>();
        Map<Long, float[]>   patchPositions = new LinkedHashMap<>();
        Map<Long, float[]>   thPositions    = new LinkedHashMap<>();
        int[]                loopRef        = {0};
        int[]                measureStart   = {-1};
        boolean[]            setupDone      = {false};
        boolean[]            probesCreated  = {false};
        boolean[]            harvestIssued  = {false};
        int[]                createLoop     = {-1};

        transport.runGameLoop(new SC2FrameCallback() {
            @Override
            public void onGameStart(ResponseGameInfo info) {
                System.out.printf("[DebugCreate-%dw] Game started on %s%n", workerCount, info.getMapName());
            }

            @Override
            public void onStep(Observation obs) throws InterruptedException {
                ObservationRaw raw  = obs.getRaw().orElseThrow();
                int            loop = loopRef[0]++;

                var allUnits = raw.getUnits();

                for (var u : allUnits) {
                    if (!(u.getType() instanceof Units type)) {continue;}
                    if (u.getAlliance() != Alliance.SELF) {
                        if (MINERAL_FIELDS.contains(type)) {
                            patchPositions.putIfAbsent(u.getTag().getValue(),
                                                       new float[]{u.getPosition().getX(), u.getPosition().getY()});
                        }
                        continue;
                    }
                    if (TOWN_HALLS.contains(type)) {
                        thPositions.putIfAbsent(u.getTag().getValue(),
                                                new float[]{u.getPosition().getX(), u.getPosition().getY()});
                    }
                }

                if (!setupDone[0] && loop >= 22) {
                    var killBuilder = SC2APIProtocol.Debug.DebugKillUnit.newBuilder();
                    int killCount   = 0;
                    for (var u : allUnits) {
                        if (!(u.getType() instanceof Units type)) {continue;}
                        if (u.getAlliance() == Alliance.SELF && type == Units.PROTOSS_PROBE) {
                            killBuilder.addTag(u.getTag().getValue());
                            killCount++;
                        }
                        if (u.getAlliance() == Alliance.ENEMY) {
                            killBuilder.addTag(u.getTag().getValue());
                            killCount++;
                        }
                    }
                    if (killCount > 0) {
                        transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                                                                              .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                                                                                                         .setKillUnit(killBuilder.build()).build())
                                                                              .build());
                        System.out.printf("[DebugCreate-%dw] loop %d: killed %d units (initial probes + enemies)%n",
                                          workerCount, loop, killCount);
                    }
                    setupDone[0] = true;
                }

                if (setupDone[0] && !probesCreated[0] && loop >= 44) {
                    float[] thPos = thPositions.values().iterator().next();
                    float centX = 0, centY = 0;
                    int nearCount = 0;
                    for (float[] pp : patchPositions.values()) {
                        double dx = pp[0] - thPos[0], dy = pp[1] - thPos[1];
                        if (Math.sqrt(dx * dx + dy * dy) < 15) {
                            centX += pp[0];
                            centY += pp[1];
                            nearCount++;
                        }
                    }
                    centX /= nearCount;
                    centY /= nearCount;
                    double dirX = centX - thPos[0], dirY = centY - thPos[1];
                    double dirLen = Math.sqrt(dirX * dirX + dirY * dirY);
                    float spawnX = (float) (thPos[0] + 3.0 * dirX / dirLen);
                    float spawnY = (float) (thPos[1] + 3.0 * dirY / dirLen);

                    transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                                                                          .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                                                                                                     .setCreateUnit(SC2APIProtocol.Debug.DebugCreateUnit.newBuilder()
                                                                                                                                                                        .setUnitType(84)
                                                                                                                                                                        .setOwner(1)
                                                                                                                                                                        .setQuantity(workerCount)
                                                                                                                                                                        .setPos(SC2APIProtocol.Common.Point2D.newBuilder()
                                                                                                                                                                                                             .setX(spawnX).setY(spawnY).build())
                                                                                                                                                                        .build())
                                                                                                                     .build())
                                                                          .build());
                    probesCreated[0] = true;
                    createLoop[0]    = loop;
                    System.out.printf("[DebugCreate-%dw] loop %d: created %d probes at (%.1f, %.1f)%n",
                                      workerCount, loop, workerCount, spawnX, spawnY);
                }

                if (probesCreated[0] && !harvestIssued[0] && loop >= createLoop[0] + 2) {
                    var    probes           = new ArrayList<Long>();
                    long   mineralTag       = -1;
                    float  thX              = thPositions.values().iterator().next()[0];
                    float  thY              = thPositions.values().iterator().next()[1];
                    record PatchCandidate(long tag, double dist) {}
                    var candidates = new ArrayList<PatchCandidate>();

                    for (var u : allUnits) {
                        if (!(u.getType() instanceof Units type)) {continue;}
                        if (u.getAlliance() == Alliance.SELF && type == Units.PROTOSS_PROBE) {
                            probes.add(u.getTag().getValue());
                        }
                        if (MINERAL_FIELDS.contains(type)) {
                            double dx   = u.getPosition().getX() - thX;
                            double dy   = u.getPosition().getY() - thY;
                            double dist = Math.sqrt(dx * dx + dy * dy);
                            if (dist < 15) {
                                candidates.add(new PatchCandidate(u.getTag().getValue(), dist));
                            }
                        }
                    }
                    candidates.sort(java.util.Comparator.comparingDouble(PatchCandidate::dist));
                    if (!candidates.isEmpty()) {
                        mineralTag = switch (patchTarget) {
                            case NEAREST -> candidates.getFirst().tag();
                            case FARTHEST -> candidates.getLast().tag();
                            case SECOND_FROM_END -> candidates.size() >= 2 ? candidates.get(candidates.size() - 2).tag() : candidates.getLast().tag();
                        };
                    }

                    if (!probes.isEmpty() && mineralTag > 0) {
                        var commands = new ArrayList<ResolvedCommand>();
                        for (long probeTag : probes) {
                            commands.add(ResolvedCommand.targetUnit(
                                    com.github.ocraft.s2client.protocol.unit.Tag.of(probeTag),
                                    com.github.ocraft.s2client.protocol.data.Abilities.HARVEST_GATHER,
                                    mineralTag));
                        }
                        transport.sendActions(commands);
                        harvestIssued[0] = true;
                        System.out.printf("[DebugCreate-%dw] loop %d: issued HARVEST_GATHER to %d probes on mineral %d%n",
                                          workerCount, loop, probes.size(), mineralTag);
                    }
                }

                if (harvestIssued[0] && measureStart[0] < 0
                    && loop >= createLoop[0] + stabilisationLoops) {
                    measureStart[0] = loop;
                    System.out.printf("[DebugCreate-%dw] loop %d: measurement window starts%n",
                                      workerCount, loop);
                }

                if (measureStart[0] >= 0 && loop < measureStart[0] + measurementLoops) {
                    for (var u : allUnits) {
                        if (u.getAlliance() != Alliance.SELF) {continue;}
                        if (!(u.getType() instanceof Units ut) || ut != Units.PROTOSS_PROBE) {continue;}
                        boolean carrying = u.getBuffs().stream()
                                            .anyMatch(b -> b.toString().contains("CARRY"));
                        loopData.add(new LoopMineralObs(loop, u.getTag().getValue(),
                                                        u.getPosition().getX(), u.getPosition().getY(), carrying));
                    }
                }

                if (measureStart[0] >= 0 && loop >= measureStart[0] + measurementLoops) {
                    throw new InterruptedException("Done recording");
                }
            }

            @Override
            public void onGameEnd(GameResult result) {
                System.out.printf("[DebugCreate-%dw] Game ended: %s, %d observations%n",
                                  workerCount, result, loopData.size());
            }
        });

        while (!transport.isRunning()) {Thread.sleep(50);}
        while (transport.isRunning()) {Thread.sleep(100);}

        assertFalse(loopData.isEmpty(), "Should have recorded per-loop data");
        assertTrue(measureStart[0] >= 0, "Should have reached measurement window");

        var mapper = new com.fasterxml.jackson.databind.ObjectMapper()
                             .enable(com.fasterxml.jackson.databind.SerializationFeature.INDENT_OUTPUT);
        var output = new LinkedHashMap<String, Object>();
        output.put("scenario", scenarioName);
        output.put("map", "TorchesAIE_v4");
        output.put("targetWorkers", workerCount);
        output.put("createLoop", createLoop[0]);
        output.put("stabilisationLoops", stabilisationLoops);
        output.put("measurementStartLoop", measureStart[0]);
        output.put("measurementLoops", measurementLoops);
        output.put("totalObservations", loopData.size());
        output.put("observations", loopData);
        output.put("patchPositions", patchPositions);
        output.put("thPositions", thPositions);
        java.nio.file.Path outPath = java.nio.file.Path.of(System.getProperty("user.dir"))
                                                       .resolve("src/test/resources/profiler/" + scenarioName + "-run1.json");
        java.nio.file.Files.createDirectories(outPath.getParent());
        mapper.writeValue(outPath.toFile(), output);
        System.out.printf("[DebugCreate-%dw] Wrote %d observations to %s%n",
                          workerCount, loopData.size(), outPath);
    }

    /**
     * Refs #840 — verify whether HARVEST_GATHER walks route around mineral patches.
     *
     * 1 probe sent to p1 (126.0, 166.5) — patch index 3 by TH distance.
     * The direct TH→p1 dock path crosses p0's footprint at (125.0, 165.5).
     * If the probe routes around p0 → mineral patches are pathfinding obstacles.
     * If the probe walks straight through → they are not.
     */
    @Test
    void profileWalkCrossingPatch_1probe_toP1() throws Exception {
        recordDebugCreateByIndex(1, "walk-crossing-p1", 0, 300, 3);
    }

    /**
     * Refs #840 — 2 probes sent to p0, SC2 redistributes one.
     * Records the redistributed probe's walk path.
     */
    @Test
    void profileRedistributionPath_2probes_toP0() throws Exception {
        recordDebugCreateDistribution(2, "redistrib-path-2w-p0", 0, 300, PatchTarget.NEAREST);
    }

    /**
     * Refs #840 — 5 probes ALL sent to p0 (nearest). Records where each docks.
     * Tests dock slot hypothesis: does SC2 assign workers to discrete dock positions?
     * With MAX_MINERS=2, 2 should dock and 3 should redistribute.
     * Key question: do the 2 that dock use different positions?
     */
    @Test
    void profileDockSlots_5probes_sameTarget() throws Exception {
        recordDebugCreateByIndex(5, "dock-slots-5w-p0", 0, 500, 0);
    }

    private void recordDebugCreateByIndex(int workerCount, String scenarioName,
                                          int stabilisationLoops, int measurementLoops,
                                          int patchIndex) throws Exception {
        assumeTrue(QuarkusSC2Transport.isSC2Available(),
                   "StarCraft II not installed — skipping live SC2 test");

        QuarkusSC2Transport transport = new QuarkusSC2Transport();
        transport.executablePathOverride = java.util.Optional.ofNullable(System.getProperty("starcraft.sc2.executable-path"));
        transport.sc2Port                = 8168;
        transport.mapName                = "TorchesAIE_v4";
        transport.difficultyStr          = "VERY_EASY";
        transport.aiRaceStr              = "RANDOM";
        transport.botRaceStr             = "PROTOSS";
        transport.connectRetryCount      = 60;
        transport.connectRetryIntervalMs = 5000;
        transport.connect();
        transport.createGame();
        transport.joinGame();

        List<LoopMineralObs> loopData       = new ArrayList<>();
        Map<Long, float[]>   patchPositions = new LinkedHashMap<>();
        Map<Long, float[]>   thPositions    = new LinkedHashMap<>();
        int[]                loopRef        = {0};
        int[]                measureStart   = {-1};
        boolean[]            setupDone      = {false};
        boolean[]            probesCreated  = {false};
        boolean[]            harvestIssued  = {false};
        int[]                createLoop     = {-1};

        transport.runGameLoop(new SC2FrameCallback() {
            @Override
            public void onGameStart(ResponseGameInfo info) {
                System.out.printf("[DebugCreate-%dw-p%d] Game started on %s%n", workerCount, patchIndex, info.getMapName());
            }

            @Override
            public void onStep(Observation obs) throws InterruptedException {
                ObservationRaw raw  = obs.getRaw().orElseThrow();
                int            loop = loopRef[0]++;

                var allUnits = raw.getUnits();

                for (var u : allUnits) {
                    if (!(u.getType() instanceof Units type)) {continue;}
                    if (u.getAlliance() != Alliance.SELF) {
                        if (MINERAL_FIELDS.contains(type)) {
                            patchPositions.putIfAbsent(u.getTag().getValue(),
                                                       new float[]{u.getPosition().getX(), u.getPosition().getY()});
                        }
                        continue;
                    }
                    if (TOWN_HALLS.contains(type)) {
                        thPositions.putIfAbsent(u.getTag().getValue(),
                                                new float[]{u.getPosition().getX(), u.getPosition().getY()});
                    }
                }

                if (!setupDone[0] && loop >= 22) {
                    var killBuilder = SC2APIProtocol.Debug.DebugKillUnit.newBuilder();
                    int killCount   = 0;
                    for (var u : allUnits) {
                        if (!(u.getType() instanceof Units type)) {continue;}
                        if (u.getAlliance() == Alliance.SELF && type == Units.PROTOSS_PROBE) {
                            killBuilder.addTag(u.getTag().getValue());
                            killCount++;
                        }
                        if (u.getAlliance() == Alliance.ENEMY) {
                            killBuilder.addTag(u.getTag().getValue());
                            killCount++;
                        }
                    }
                    if (killCount > 0) {
                        transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                                                                              .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                                                                                                         .setKillUnit(killBuilder.build()).build())
                                                                              .build());
                    }
                    setupDone[0] = true;
                }

                if (setupDone[0] && !probesCreated[0] && loop >= 44) {
                    float[] thPos     = thPositions.values().iterator().next();
                    float   centX     = 0, centY = 0;
                    int     nearCount = 0;
                    for (float[] pp : patchPositions.values()) {
                        double dx = pp[0] - thPos[0], dy = pp[1] - thPos[1];
                        if (Math.sqrt(dx * dx + dy * dy) < 15) {
                            centX += pp[0];
                            centY += pp[1];
                            nearCount++;
                        }
                    }
                    centX /= nearCount;
                    centY /= nearCount;
                    double dirX   = centX - thPos[0], dirY = centY - thPos[1];
                    double dirLen = Math.sqrt(dirX * dirX + dirY * dirY);
                    float  spawnX = (float) (thPos[0] + 3.0 * dirX / dirLen);
                    float  spawnY = (float) (thPos[1] + 3.0 * dirY / dirLen);

                    transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                                                                          .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                                                                                                     .setCreateUnit(SC2APIProtocol.Debug.DebugCreateUnit.newBuilder()
                                                                                                                                                                        .setUnitType(84)
                                                                                                                                                                        .setOwner(1)
                                                                                                                                                                        .setQuantity(workerCount)
                                                                                                                                                                        .setPos(SC2APIProtocol.Common.Point2D.newBuilder()
                                                                                                                                                                                                             .setX(spawnX).setY(spawnY).build())
                                                                                                                                                                        .build())
                                                                                                                     .build())
                                                                          .build());
                    probesCreated[0] = true;
                    createLoop[0]    = loop;
                    System.out.printf("[DebugCreate-%dw-p%d] loop %d: created %d probes at (%.1f, %.1f)%n",
                                      workerCount, patchIndex, loop, workerCount, spawnX, spawnY);
                }

                if (probesCreated[0] && !harvestIssued[0] && loop >= createLoop[0] + 2) {
                    var   probes     = new ArrayList<Long>();
                    float thX        = thPositions.values().iterator().next()[0];
                    float thY        = thPositions.values().iterator().next()[1];
                    record PatchCandidate(long tag, double dist, float x, float y) {}
                    var   candidates = new ArrayList<PatchCandidate>();

                    for (var u : allUnits) {
                        if (!(u.getType() instanceof Units type)) {continue;}
                        if (u.getAlliance() == Alliance.SELF && type == Units.PROTOSS_PROBE) {
                            probes.add(u.getTag().getValue());
                        }
                        if (MINERAL_FIELDS.contains(type)) {
                            double dx   = u.getPosition().getX() - thX;
                            double dy   = u.getPosition().getY() - thY;
                            double dist = Math.sqrt(dx * dx + dy * dy);
                            if (dist < 15) {
                                candidates.add(new PatchCandidate(u.getTag().getValue(), dist,
                                                                  u.getPosition().getX(), u.getPosition().getY()));
                            }
                        }
                    }
                    candidates.sort(java.util.Comparator.comparingDouble(PatchCandidate::dist));
                    long mineralTag = -1;
                    if (patchIndex < candidates.size()) {
                        var target = candidates.get(patchIndex);
                        mineralTag = target.tag();
                        System.out.printf("[DebugCreate-%dw-p%d] Target patch: (%.1f, %.1f) dist=%.2f%n",
                                          workerCount, patchIndex, target.x(), target.y(), target.dist());
                    }

                    if (!probes.isEmpty() && mineralTag > 0) {
                        var commands = new ArrayList<ResolvedCommand>();
                        for (long probeTag : probes) {
                            commands.add(ResolvedCommand.targetUnit(
                                    com.github.ocraft.s2client.protocol.unit.Tag.of(probeTag),
                                    com.github.ocraft.s2client.protocol.data.Abilities.HARVEST_GATHER,
                                    mineralTag));
                        }
                        transport.sendActions(commands);
                        harvestIssued[0] = true;
                    }
                }

                if (harvestIssued[0] && measureStart[0] < 0
                    && loop >= createLoop[0] + stabilisationLoops) {
                    measureStart[0] = loop;
                }

                if (measureStart[0] >= 0 && loop < measureStart[0] + measurementLoops) {
                    for (var u : allUnits) {
                        if (u.getAlliance() != Alliance.SELF) {continue;}
                        if (!(u.getType() instanceof Units ut) || ut != Units.PROTOSS_PROBE) {continue;}
                        boolean carrying = u.getBuffs().stream()
                                            .anyMatch(b -> b.toString().contains("CARRY"));
                        loopData.add(new LoopMineralObs(loop, u.getTag().getValue(),
                                                        u.getPosition().getX(), u.getPosition().getY(), carrying));
                    }
                }

                if (measureStart[0] >= 0 && loop >= measureStart[0] + measurementLoops) {
                    throw new InterruptedException("Done recording");
                }
            }

            @Override
            public void onGameEnd(GameResult result) {
                System.out.printf("[DebugCreate-%dw-p%d] Game ended: %s, %d observations%n",
                                  workerCount, patchIndex, result, loopData.size());
            }
        });

        while (!transport.isRunning()) {Thread.sleep(50);}
        while (transport.isRunning()) {Thread.sleep(100);}

        assertFalse(loopData.isEmpty(), "Should have recorded per-loop data");
        assertTrue(measureStart[0] >= 0, "Should have reached measurement window");

        var scenarioOutput = new LinkedHashMap<String, Object>();
        scenarioOutput.put("scenario", scenarioName);
        scenarioOutput.put("map", "TorchesAIE_v4");
        scenarioOutput.put("targetWorkers", workerCount);
        scenarioOutput.put("targetPatchIndex", patchIndex);
        scenarioOutput.put("createLoop", createLoop[0]);
        scenarioOutput.put("stabilisationLoops", stabilisationLoops);
        scenarioOutput.put("measurementStartLoop", measureStart[0]);
        scenarioOutput.put("measurementLoops", measurementLoops);
        scenarioOutput.put("totalObservations", loopData.size());
        var obsList = new ArrayList<Map<String, Object>>();
        for (var o : loopData) {
            var m = new LinkedHashMap<String, Object>();
            m.put("gameLoop", o.gameLoop());
            m.put("tag", o.tag());
            m.put("x", o.x());
            m.put("y", o.y());
            m.put("carrying", o.carrying());
            obsList.add(m);
        }
        scenarioOutput.put("observations", obsList);
        scenarioOutput.put("patchPositions", patchPositions);
        scenarioOutput.put("thPositions", thPositions);

        var mapper = new com.fasterxml.jackson.databind.ObjectMapper()
                             .enable(com.fasterxml.jackson.databind.SerializationFeature.INDENT_OUTPUT);
        java.nio.file.Path outPath = java.nio.file.Path.of(System.getProperty("user.dir"))
                                                       .resolve("src/test/resources/profiler/" + scenarioName + "-run1.json");
        java.nio.file.Files.createDirectories(outPath.getParent());
        mapper.writeValue(outPath.toFile(), scenarioOutput);
        System.out.printf("[DebugCreate-%dw-p%d] Wrote %d observations to %s%n",
                          workerCount, patchIndex, loopData.size(), outPath);
    }

    private void recordCombinatorialRedistribution(String scenarioName, int[] preAssign,
                                                   int targetPatchIndex, int testWorkers) throws Exception {
        assumeTrue(QuarkusSC2Transport.isSC2Available(),
                   "StarCraft II not installed — skipping live SC2 test");

        QuarkusSC2Transport transport = new QuarkusSC2Transport();
        transport.executablePathOverride = java.util.Optional.ofNullable(System.getProperty("starcraft.sc2.executable-path"));
        transport.sc2Port                = 8168;
        transport.mapName                = "TorchesAIE_v4";
        transport.difficultyStr          = "VERY_EASY";
        transport.aiRaceStr              = "RANDOM";
        transport.botRaceStr             = "PROTOSS";
        transport.connectRetryCount      = 60;
        transport.connectRetryIntervalMs = 5000;
        transport.connect();
        transport.createGame();
        transport.joinGame();

        final int totalPreWorkers = java.util.Arrays.stream(preAssign).sum();

        List<LoopMineralObs> loopData       = new ArrayList<>();
        Map<Long, float[]>   patchPositions = new LinkedHashMap<>();
        Map<Long, float[]>   thPositions    = new LinkedHashMap<>();
        int[]                loopRef        = {0};
        int[]                measureStart   = {-1};
        boolean[]            setupDone      = {false};
        boolean[]            preCreated     = {false};
        boolean[]            preHarvested   = {false};
        boolean[]            testCreated    = {false};
        boolean[]            testHarvested  = {false};
        int[]                preCreateLoop  = {-1};
        int[]                testCreateLoop = {-1};

        int stabilisationLoops = 300;
        int measurementLoops   = 500;

        transport.runGameLoop(new SC2FrameCallback() {
            @Override
            public void onGameStart(ResponseGameInfo info) {
                System.out.printf("[Combo-%s] Game started on %s%n", scenarioName, info.getMapName());
            }

            @Override
            public void onStep(Observation obs) throws InterruptedException {
                ObservationRaw raw      = obs.getRaw().orElseThrow();
                int            loop     = loopRef[0]++;
                var            allUnits = raw.getUnits();

                for (var u : allUnits) {
                    if (!(u.getType() instanceof Units type)) {continue;}
                    if (u.getAlliance() != Alliance.SELF) {
                        if (MINERAL_FIELDS.contains(type)) {
                            patchPositions.putIfAbsent(u.getTag().getValue(),
                                                       new float[]{u.getPosition().getX(), u.getPosition().getY()});
                        }
                        continue;
                    }
                    if (TOWN_HALLS.contains(type)) {
                        thPositions.putIfAbsent(u.getTag().getValue(),
                                                new float[]{u.getPosition().getX(), u.getPosition().getY()});
                    }
                }

                if (!setupDone[0] && loop >= 22) {
                    var killBuilder = SC2APIProtocol.Debug.DebugKillUnit.newBuilder();
                    int killCount   = 0;
                    for (var u : allUnits) {
                        if (!(u.getType() instanceof Units type)) {continue;}
                        if (u.getAlliance() == Alliance.SELF && type == Units.PROTOSS_PROBE) {
                            killBuilder.addTag(u.getTag().getValue());
                            killCount++;
                        }
                        if (u.getAlliance() == Alliance.ENEMY) {
                            killBuilder.addTag(u.getTag().getValue());
                            killCount++;
                        }
                    }
                    if (killCount > 0) {
                        transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                                                                              .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                                                                                                         .setKillUnit(killBuilder.build()).build())
                                                                              .build());
                    }
                    setupDone[0] = true;
                }

                // Phase 1: create pre-assigned workers
                if (setupDone[0] && !preCreated[0] && loop >= 44 && totalPreWorkers > 0) {
                    float[] thPos     = thPositions.values().iterator().next();
                    float   centX     = 0, centY = 0;
                    int     nearCount = 0;
                    for (float[] pp : patchPositions.values()) {
                        double dx = pp[0] - thPos[0], dy = pp[1] - thPos[1];
                        if (Math.sqrt(dx * dx + dy * dy) < 15) {
                            centX += pp[0];
                            centY += pp[1];
                            nearCount++;
                        }
                    }
                    centX /= nearCount;
                    centY /= nearCount;
                    double dirX   = centX - thPos[0], dirY = centY - thPos[1];
                    double dirLen = Math.sqrt(dirX * dirX + dirY * dirY);
                    float  spawnX = (float) (thPos[0] + 3.0 * dirX / dirLen);
                    float  spawnY = (float) (thPos[1] + 3.0 * dirY / dirLen);

                    transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                                                                          .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                                                                                                     .setCreateUnit(SC2APIProtocol.Debug.DebugCreateUnit.newBuilder()
                                                                                                                                                                        .setUnitType(84).setOwner(1)
                                                                                                                                                                        .setQuantity(totalPreWorkers)
                                                                                                                                                                        .setPos(SC2APIProtocol.Common.Point2D.newBuilder().setX(spawnX).setY(spawnY).build())
                                                                                                                                                                        .build()).build()).build());
                    preCreated[0]    = true;
                    preCreateLoop[0] = loop;
                    System.out.printf("[Combo-%s] loop %d: created %d pre-workers%n", scenarioName, loop, totalPreWorkers);
                }

                // Phase 1b: assign pre-workers to their patches
                if (preCreated[0] && !preHarvested[0] && loop >= preCreateLoop[0] + 2) {
                    float thX        = thPositions.values().iterator().next()[0];
                    float thY        = thPositions.values().iterator().next()[1];
                    record PC(long tag, double dist, float x, float y) {}
                    var   candidates = new ArrayList<PC>();
                    var   probes     = new ArrayList<Long>();

                    for (var u : allUnits) {
                        if (!(u.getType() instanceof Units type)) {continue;}
                        if (u.getAlliance() == Alliance.SELF && type == Units.PROTOSS_PROBE) {
                            probes.add(u.getTag().getValue());
                        }
                        if (MINERAL_FIELDS.contains(type)) {
                            double dx   = u.getPosition().getX() - thX, dy = u.getPosition().getY() - thY;
                            double dist = Math.sqrt(dx * dx + dy * dy);
                            if (dist < 15) {
                                candidates.add(new PC(u.getTag().getValue(), dist, u.getPosition().getX(), u.getPosition().getY()));
                            }
                        }
                    }
                    candidates.sort(java.util.Comparator.comparingDouble(PC::dist));

                    var commands = new ArrayList<ResolvedCommand>();
                    int probeIdx = 0;
                    for (int pi = 0; pi < preAssign.length && pi < candidates.size(); pi++) {
                        for (int w = 0; w < preAssign[pi] && probeIdx < probes.size(); w++) {
                            commands.add(ResolvedCommand.targetUnit(
                                    com.github.ocraft.s2client.protocol.unit.Tag.of(probes.get(probeIdx++)),
                                    com.github.ocraft.s2client.protocol.data.Abilities.HARVEST_GATHER,
                                    candidates.get(pi).tag()));
                        }
                    }
                    if (!commands.isEmpty()) {
                        transport.sendActions(commands);
                        System.out.printf("[Combo-%s] loop %d: assigned %d pre-workers to patches%n", scenarioName, loop, commands.size());
                        for (int pi = 0; pi < preAssign.length; pi++) {
                            if (preAssign[pi] > 0 && pi < candidates.size()) {
                                System.out.printf("  p%d (%.1f, %.1f) dist=%.2f: %d workers%n",
                                                  pi, candidates.get(pi).x(), candidates.get(pi).y(), candidates.get(pi).dist(), preAssign[pi]);
                            }
                        }
                    }
                    preHarvested[0] = true;
                }

                // Phase 2: create test workers (after pre-workers stabilise)
                if (preHarvested[0] && !testCreated[0] && loop >= preCreateLoop[0] + 200) {
                    float[] thPos     = thPositions.values().iterator().next();
                    float   centX     = 0, centY = 0;
                    int     nearCount = 0;
                    for (float[] pp : patchPositions.values()) {
                        double dx = pp[0] - thPos[0], dy = pp[1] - thPos[1];
                        if (Math.sqrt(dx * dx + dy * dy) < 15) {
                            centX += pp[0];
                            centY += pp[1];
                            nearCount++;
                        }
                    }
                    centX /= nearCount;
                    centY /= nearCount;
                    double dirX   = centX - thPos[0], dirY = centY - thPos[1];
                    double dirLen = Math.sqrt(dirX * dirX + dirY * dirY);
                    float  spawnX = (float) (thPos[0] + 3.0 * dirX / dirLen);
                    float  spawnY = (float) (thPos[1] + 3.0 * dirY / dirLen);

                    transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                                                                          .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                                                                                                     .setCreateUnit(SC2APIProtocol.Debug.DebugCreateUnit.newBuilder()
                                                                                                                                                                        .setUnitType(84).setOwner(1)
                                                                                                                                                                        .setQuantity(testWorkers)
                                                                                                                                                                        .setPos(SC2APIProtocol.Common.Point2D.newBuilder().setX(spawnX).setY(spawnY).build())
                                                                                                                                                                        .build()).build()).build());
                    testCreated[0]    = true;
                    testCreateLoop[0] = loop;
                    System.out.printf("[Combo-%s] loop %d: created %d test workers%n", scenarioName, loop, testWorkers);
                }

                // Phase 2b: send test workers to target patch
                if (testCreated[0] && !testHarvested[0] && loop >= testCreateLoop[0] + 2) {
                    float thX        = thPositions.values().iterator().next()[0];
                    float thY        = thPositions.values().iterator().next()[1];
                    record PC2(long tag, double dist) {}
                    var   candidates = new ArrayList<PC2>();
                    var   newProbes  = new ArrayList<Long>();
                    var   oldProbes  = new java.util.HashSet<Long>();

                    // Old probes are mining (carrying or near patches); new probes are near spawn
                    for (var u : allUnits) {
                        if (!(u.getType() instanceof Units type)) {continue;}
                        if (u.getAlliance() == Alliance.SELF && type == Units.PROTOSS_PROBE) {
                            boolean carrying  = u.getBuffs().stream().anyMatch(b -> b.toString().contains("CARRY"));
                            boolean nearPatch = false;
                            for (float[] pp : patchPositions.values()) {
                                double dx = u.getPosition().getX() - pp[0], dy = u.getPosition().getY() - pp[1];
                                if (Math.sqrt(dx * dx + dy * dy) < 3) {
                                    nearPatch = true;
                                    break;
                                }
                            }
                            if (carrying || nearPatch) {oldProbes.add(u.getTag().getValue());} else {
                                newProbes.add(u.getTag().getValue());
                            }
                        }
                        if (MINERAL_FIELDS.contains(type)) {
                            double dx   = u.getPosition().getX() - thX, dy = u.getPosition().getY() - thY;
                            double dist = Math.sqrt(dx * dx + dy * dy);
                            if (dist < 15) {candidates.add(new PC2(u.getTag().getValue(), dist));}
                        }
                    }
                    candidates.sort(java.util.Comparator.comparingDouble(PC2::dist));

                    if (targetPatchIndex < candidates.size() && !newProbes.isEmpty()) {
                        long mineralTag = candidates.get(targetPatchIndex).tag();
                        var  commands   = new ArrayList<ResolvedCommand>();
                        for (long probeTag : newProbes) {
                            commands.add(ResolvedCommand.targetUnit(
                                    com.github.ocraft.s2client.protocol.unit.Tag.of(probeTag),
                                    com.github.ocraft.s2client.protocol.data.Abilities.HARVEST_GATHER,
                                    mineralTag));
                        }
                        transport.sendActions(commands);
                        System.out.printf("[Combo-%s] loop %d: sent %d test workers to p%d%n",
                                          scenarioName, loop, newProbes.size(), targetPatchIndex);
                    }
                    testHarvested[0] = true;
                }

                // Measurement
                if (testHarvested[0] && measureStart[0] < 0
                    && loop >= testCreateLoop[0] + stabilisationLoops) {
                    measureStart[0] = loop;
                }

                if (measureStart[0] >= 0 && loop < measureStart[0] + measurementLoops) {
                    for (var u : allUnits) {
                        if (u.getAlliance() != Alliance.SELF) {continue;}
                        if (!(u.getType() instanceof Units ut) || ut != Units.PROTOSS_PROBE) {continue;}
                        boolean carrying = u.getBuffs().stream().anyMatch(b -> b.toString().contains("CARRY"));
                        loopData.add(new LoopMineralObs(loop, u.getTag().getValue(),
                                                        u.getPosition().getX(), u.getPosition().getY(), carrying));
                    }
                }

                if (measureStart[0] >= 0 && loop >= measureStart[0] + measurementLoops) {
                    throw new InterruptedException("Done recording");
                }
            }

            @Override
            public void onGameEnd(GameResult result) {
                System.out.printf("[Combo-%s] Game ended: %s, %d observations%n",
                                  scenarioName, result, loopData.size());
            }
        });

        while (!transport.isRunning()) {Thread.sleep(50);}
        while (transport.isRunning()) {Thread.sleep(100);}

        assertFalse(loopData.isEmpty(), "Should have recorded per-loop data");

        var scenarioOutput = new LinkedHashMap<String, Object>();
        scenarioOutput.put("scenario", scenarioName);
        scenarioOutput.put("map", "TorchesAIE_v4");
        scenarioOutput.put("preAssign", preAssign);
        scenarioOutput.put("targetPatchIndex", targetPatchIndex);
        scenarioOutput.put("testWorkers", testWorkers);
        scenarioOutput.put("totalObservations", loopData.size());
        var obsList = new ArrayList<Map<String, Object>>();
        for (var o : loopData) {
            var m = new LinkedHashMap<String, Object>();
            m.put("gameLoop", o.gameLoop());
            m.put("tag", o.tag());
            m.put("x", o.x());
            m.put("y", o.y());
            m.put("carrying", o.carrying());
            obsList.add(m);
        }
        scenarioOutput.put("observations", obsList);
        scenarioOutput.put("patchPositions", patchPositions);
        scenarioOutput.put("thPositions", thPositions);

        var mapper = new com.fasterxml.jackson.databind.ObjectMapper()
                             .enable(com.fasterxml.jackson.databind.SerializationFeature.INDENT_OUTPUT);
        java.nio.file.Path outPath = java.nio.file.Path.of(System.getProperty("user.dir"))
                                                       .resolve("src/test/resources/profiler/" + scenarioName + "-run1.json");
        java.nio.file.Files.createDirectories(outPath.getParent());
        mapper.writeValue(outPath.toFile(), scenarioOutput);
        System.out.printf("[Combo-%s] Wrote %d observations to %s%n",
                          scenarioName, loopData.size(), outPath);
    }


}
