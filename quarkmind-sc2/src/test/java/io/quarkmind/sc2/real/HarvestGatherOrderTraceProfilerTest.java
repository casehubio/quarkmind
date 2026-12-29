package io.quarkmind.sc2.real;

import com.github.ocraft.s2client.protocol.data.Units;
import com.github.ocraft.s2client.protocol.observation.Observation;
import com.github.ocraft.s2client.protocol.observation.raw.ObservationRaw;
import com.github.ocraft.s2client.protocol.response.ResponseGameInfo;
import com.github.ocraft.s2client.protocol.unit.Alliance;
import io.quarkmind.sc2.GameResult;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Refs #840 — HARVEST_GATHER redistribution recorder with per-loop ORDER trace.
 *
 * Debug-creates N probes, sends all of them to ONE mineral patch, and records for every
 * probe on every game loop: position, facing, carry state, and the first order's ability
 * and target unit tag. The order target is SC2's own statement of which patch the worker
 * is heading to, so a target change is observed directly rather than inferred from heading.
 *
 * Parameterised by system properties so new scenarios need no code change:
 *   -Dtrace.workers=N   (default 2)
 *   -Dtrace.patch=I     patch index by town-hall distance, 0 = nearest (default 0)
 *   -Dtrace.loops=L     loops recorded from the command loop (default 500)
 *   -Dtrace.name=NAME   output file stem (default gate1-{N}w-p{I})
 *   -Dtrace.spawnDx=X -Dtrace.spawnDy=Y   offset added to the default spawn point, in the top
 *                       base's frame (dy is negated at the bottom base); default 0,0
 *   -Dtrace.spawns=dx:dy:patch,dx:dy:patch,...   one probe per entry, at this offset from the Nexus centre in the
 *                       top base's frame, sent to its own patch; replaces workers, patch, spawnDx and spawnDy
 */
@Tag("sc2")
class HarvestGatherOrderTraceProfilerTest {

    private static final Set<Units> MINERAL_FIELDS = Set.of(
            Units.NEUTRAL_MINERAL_FIELD, Units.NEUTRAL_MINERAL_FIELD750,
            Units.NEUTRAL_RICH_MINERAL_FIELD, Units.NEUTRAL_RICH_MINERAL_FIELD750);

    @Test
    void recordHarvestGatherOrderTrace() throws Exception {
        assumeTrue(QuarkusSC2Transport.isSC2Available(),
                   "StarCraft II not installed — skipping live SC2 test");

        int    workerCount = Integer.getInteger("trace.workers", 2);
        int    patchIndex  = Integer.getInteger("trace.patch", 0);
        int    loops       = Integer.getInteger("trace.loops", 500);
        double spawnDx     = Double.parseDouble(System.getProperty("trace.spawnDx", "0"));
        double spawnDy     = Double.parseDouble(System.getProperty("trace.spawnDy", "0"));
        String name        = System.getProperty("trace.name",
                                                "gate1-" + workerCount + "w-p" + patchIndex);
        List<double[]> spawns = new ArrayList<>();
        for (String s : System.getProperty("trace.spawns", "").split(",")) {
            if (!s.isBlank()) {spawns.add(java.util.Arrays.stream(s.split(":")).mapToDouble(Double::parseDouble).toArray());}
        }

        QuarkusSC2Transport transport = new QuarkusSC2Transport();
        transport.executablePathOverride = java.util.Optional.ofNullable(System.getProperty("starcraft.sc2.executable-path"));
        transport.sc2Port                = Integer.getInteger("starcraft.sc2.port", 8168);
        transport.mapName                = "TorchesAIE_v4";
        transport.difficultyStr          = "VERY_EASY";
        transport.aiRaceStr              = "RANDOM";
        transport.botRaceStr             = "PROTOSS";
        transport.connectRetryCount      = 60;
        transport.connectRetryIntervalMs = 5000;
        transport.connect();
        transport.createGame();
        transport.joinGame();

        List<Map<String, Object>> obsList        = new ArrayList<>();
        Map<Long, float[]>        patchPositions = new LinkedHashMap<>();
        float[][]                 thPos          = {null};
        int[]                     loopRef        = {0};
        int[]                     createLoop     = {-1};
        int[]                     commandLoop    = {-1};
        boolean[]                 setupDone      = {false};
        long[]                    targetTag      = {-1};
        EnemyWatch                enemy          = new EnemyWatch();
        ListOrder                 listOrder      = new ListOrder(transport);

        transport.runGameLoop(new SC2FrameCallback() {
            @Override
            public void onGameStart(ResponseGameInfo info) {}

            @Override
            public void onStep(Observation obs) throws InterruptedException {
                ObservationRaw raw      = obs.getRaw().orElseThrow();
                int            loop     = loopRef[0]++;
                var            allUnits = raw.getUnits();

                for (var u : allUnits) {
                    if (!(u.getType() instanceof Units type)) {continue;}
                    if (MINERAL_FIELDS.contains(type)) {
                        patchPositions.putIfAbsent(u.getTag().getValue(),
                                                   new float[]{u.getPosition().getX(), u.getPosition().getY()});
                    }
                    if (u.getAlliance() == Alliance.SELF && type == Units.PROTOSS_NEXUS && thPos[0] == null) {
                        thPos[0] = new float[]{u.getPosition().getX(), u.getPosition().getY()};
                    }
                }

                if (loop >= 22) {
                    enemy.look(loop, allUnits);
                }
                listOrder.look(loop, patchPositions.entrySet().stream()
                                                   .filter(p -> thPos[0] != null && Math.hypot(p.getValue()[0] - thPos[0][0], p.getValue()[1] - thPos[0][1]) < 15)
                                                   .map(Map.Entry::getKey).toList());

                // Kill starting probes and all enemies — isolate the experiment.
                if (!setupDone[0] && loop >= 22) {
                    var killBuilder = SC2APIProtocol.Debug.DebugKillUnit.newBuilder();
                    int killCount   = 0;
                    for (var u : allUnits) {
                        if (!(u.getType() instanceof Units type)) {continue;}
                        if ((u.getAlliance() == Alliance.SELF && type == Units.PROTOSS_PROBE)
                            || u.getAlliance() == Alliance.ENEMY) {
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

                // Same spawn point as WorkerPhysicsProfilerTest.recordDebugCreateByIndex:
                // 3.0u from the Nexus centre toward the mineral-line centroid.
                if (setupDone[0] && createLoop[0] < 0 && loop >= 44 && !spawns.isEmpty()) {
                    for (double[] s : spawns) {
                        float[] at = spawnPoint(thPos[0], s);
                        transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                                .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                                  .setCreateUnit(SC2APIProtocol.Debug.DebugCreateUnit.newBuilder()
                                                                         .setUnitType(84)
                                                                         .setOwner(1)
                                                                         .setQuantity(1)
                                                                         .setPos(SC2APIProtocol.Common.Point2D.newBuilder()
                                                                                         .setX(at[0]).setY(at[1]).build())
                                                                         .build())
                                                  .build())
                                .build());
                    }
                    createLoop[0] = loop;
                }
                if (setupDone[0] && createLoop[0] < 0 && loop >= 44) {
                    float centX = 0, centY = 0;
                    int   near  = 0;
                    for (float[] pp : patchPositions.values()) {
                        if (Math.hypot(pp[0] - thPos[0][0], pp[1] - thPos[0][1]) < 15) {
                            centX += pp[0];
                            centY += pp[1];
                            near++;
                        }
                    }
                    centX /= near;
                    centY /= near;
                    double dirX   = centX - thPos[0][0], dirY = centY - thPos[0][1];
                    double dirLen = Math.hypot(dirX, dirY);
                    // Optional spawn offset, given in the TOP base's frame. The bottom base is the
                    // top base mirrored in y (y -> 208 - y), so dy is negated there to keep the
                    // spawn point at the mirror-image position.
                    boolean bottomBase = thPos[0][1] < 104;
                    float  spawnX = (float) (thPos[0][0] + 3.0 * dirX / dirLen + spawnDx);
                    float  spawnY = (float) (thPos[0][1] + 3.0 * dirY / dirLen + (bottomBase ? -spawnDy : spawnDy));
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
                    createLoop[0] = loop;
                    System.out.printf("[OrderTrace-%s] loop %d: created %d probes at (%.3f, %.3f)%n",
                                      name, loop, workerCount, spawnX, spawnY);
                }

                if (createLoop[0] >= 0 && commandLoop[0] < 0 && loop >= createLoop[0] + 2) {
                    record PatchCandidate(long tag, double dist, float x, float y) {}
                    var probes     = new ArrayList<Long>();
                    var candidates = new ArrayList<PatchCandidate>();
                    for (var u : allUnits) {
                        if (!(u.getType() instanceof Units type)) {continue;}
                        if (u.getAlliance() == Alliance.SELF && type == Units.PROTOSS_PROBE) {
                            probes.add(u.getTag().getValue());
                        }
                        if (MINERAL_FIELDS.contains(type)) {
                            double dist = Math.hypot(u.getPosition().getX() - thPos[0][0],
                                                     u.getPosition().getY() - thPos[0][1]);
                            if (dist < 15) {
                                candidates.add(new PatchCandidate(u.getTag().getValue(), dist,
                                                                  u.getPosition().getX(), u.getPosition().getY()));
                            }
                        }
                    }
                    candidates.sort(java.util.Comparator.comparingDouble(PatchCandidate::dist));
                    if (!probes.isEmpty() && patchIndex < candidates.size()) {
                        var target = candidates.get(patchIndex);
                        targetTag[0] = target.tag();
                        var commands = new ArrayList<ResolvedCommand>();
                        for (long probeTag : probes) {
                            commands.add(ResolvedCommand.targetUnit(
                                    com.github.ocraft.s2client.protocol.unit.Tag.of(probeTag),
                                    com.github.ocraft.s2client.protocol.data.Abilities.HARVEST_GATHER,
                                    spawns.isEmpty() ? target.tag() : candidates.get(ownPatch(allUnits, probeTag, thPos[0], spawns)).tag()));
                        }
                        transport.sendActions(commands);
                        commandLoop[0] = loop;
                        System.out.printf("[OrderTrace-%s] loop %d: %d probes -> patch %d (%.1f, %.1f) tag=%d%n",
                                          name, loop, probes.size(), patchIndex, target.x(), target.y(), target.tag());
                    }
                }

                if (commandLoop[0] >= 0 && loop < commandLoop[0] + loops) {
                    for (var u : allUnits) {
                        if (u.getAlliance() != Alliance.SELF) {continue;}
                        if (!(u.getType() instanceof Units ut) || ut != Units.PROTOSS_PROBE) {continue;}
                        var m = new LinkedHashMap<String, Object>();
                        m.put("gameLoop", loop);
                        m.put("tag", u.getTag().getValue());
                        m.put("x", u.getPosition().getX());
                        m.put("y", u.getPosition().getY());
                        m.put("facing", u.getFacing());
                        m.put("carrying", u.getBuffs().stream().anyMatch(b -> b.toString().contains("CARRY")));
                        m.put("orderCount", u.getOrders().size());
                        if (!u.getOrders().isEmpty()) {
                            var order = u.getOrders().get(0);
                            m.put("orderAbility", String.valueOf(order.getAbility()));
                            m.put("orderTargetTag", order.getTargetedUnitTag().map(t -> t.getValue()).orElse(null));
                            var wp = order.getTargetedWorldSpacePosition();
                            m.put("orderTargetX", wp.isPresent() ? wp.get().getX() : null);
                            m.put("orderTargetY", wp.isPresent() ? wp.get().getY() : null);
                        }
                        obsList.add(m);
                    }
                }

                if (commandLoop[0] >= 0 && loop >= commandLoop[0] + loops) {
                    throw new InterruptedException("Done recording");
                }
            }

            @Override
            public void onGameEnd(GameResult result) {}
        });

        while (!transport.isRunning()) {Thread.sleep(50);}
        while (transport.isRunning()) {Thread.sleep(100);}

        assertFalse(obsList.isEmpty(), "Should have recorded per-loop data");

        // Only the patches of this base — keeps the file small and the analysis unambiguous.
        var basePatches = new LinkedHashMap<Long, float[]>();
        for (var e : patchPositions.entrySet()) {
            if (Math.hypot(e.getValue()[0] - thPos[0][0], e.getValue()[1] - thPos[0][1]) < 15) {
                basePatches.put(e.getKey(), e.getValue());
            }
        }

        var out = new LinkedHashMap<String, Object>();
        out.put("scenario", name);
        out.put("map", "TorchesAIE_v4");
        out.put("targetWorkers", workerCount);
        out.put("targetPatchIndex", patchIndex);
        out.put("targetPatchTag", targetTag[0]);
        out.put("createLoop", createLoop[0]);
        out.put("commandLoop", commandLoop[0]);
        out.put("measurementLoops", loops);
        out.put("thPosition", thPos[0]);
        out.put("patchPositions", basePatches);
        out.put("totalObservations", obsList.size());
        out.put("observations", obsList);

        var outPath = ProfilerRecordingWriter.write(transport.removeOpponent, name, thPos[0], listOrder.addTo(out), enemy);
        System.out.printf("[OrderTrace-%s] Wrote %d observations to %s%n", name, obsList.size(), outPath);
    }

/** A {@code trace.spawns} entry on the map; the bottom base is the top base mirrored in y. */
    private static float[] spawnPoint(float[] nexus, double[] spawn) {
        return new float[]{(float) (nexus[0] + spawn[0]), (float) (nexus[1] + (nexus[1] < 104 ? -spawn[1] : spawn[1]))};
    }

    /** The patch index of the {@code trace.spawns} entry this probe was created for: the nearest one. */
    private static int ownPatch(Iterable<com.github.ocraft.s2client.protocol.unit.Unit> units, long probeTag, float[] nexus, List<double[]> spawns) {
        for (var u : units) {
            if (u.getTag().getValue() != probeTag) {continue;}
            return (int) spawns.stream().min(java.util.Comparator.comparingDouble(s -> {
                float[] at = spawnPoint(nexus, s);
                return Math.hypot(u.getPosition().getX() - at[0], u.getPosition().getY() - at[1]);
            })).orElseThrow()[2];
        }
        throw new IllegalStateException("no probe " + probeTag);
    }
}
