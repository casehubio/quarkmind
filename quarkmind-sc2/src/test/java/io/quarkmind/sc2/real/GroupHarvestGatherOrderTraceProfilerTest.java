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
 * Refs #840 — GROUP-command variant of {@link HarvestGatherOrderTraceProfilerTest}.
 *
 * That recorder sends N single-unit HARVEST_GATHER commands on one loop. This one sends
 * ONE ActionRawUnitCommand carrying all N unit tags — what a player's "select N probes,
 * right-click a mineral" produces. Everything else (spawn point, kill setup, per-loop
 * position + order target recording) is identical, so the two can be compared directly.
 *
 * System properties:
 *   -Dtrace.workers=N   (default 5)
 *   -Dtrace.patch=I     patch index by town-hall distance, 0 = nearest (default 0)
 *   -Dtrace.loops=L     loops recorded from the command loop (default 500)
 *   -Dtrace.name=NAME   output file stem (default group-{N}w-p{I})
 */
@Tag("sc2")
class GroupHarvestGatherOrderTraceProfilerTest {

    private static final Set<Units> MINERAL_FIELDS = Set.of(
            Units.NEUTRAL_MINERAL_FIELD, Units.NEUTRAL_MINERAL_FIELD750,
            Units.NEUTRAL_RICH_MINERAL_FIELD, Units.NEUTRAL_RICH_MINERAL_FIELD750);

    @Test
    void recordGroupHarvestGatherOrderTrace() throws Exception {
        assumeTrue(QuarkusSC2Transport.isSC2Available(),
                   "StarCraft II not installed — skipping live SC2 test");

        int    workerCount = Integer.getInteger("trace.workers", 5);
        int    patchIndex  = Integer.getInteger("trace.patch", 0);
        int    loops       = Integer.getInteger("trace.loops", 500);
        String name        = System.getProperty("trace.name",
                                                "group-" + workerCount + "w-p" + patchIndex);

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

        List<Map<String, Object>> obsList        = new ArrayList<>();
        Map<Long, float[]>        patchPositions = new LinkedHashMap<>();
        float[][]                 thPos          = {null};
        int[]                     loopRef        = {0};
        int[]                     createLoop     = {-1};
        int[]                     commandLoop    = {-1};
        boolean[]                 setupDone      = {false};
        long[]                    targetTag      = {-1};
        Set<String>               enemyTypesSeen = new java.util.HashSet<>();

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
                    for (var u : allUnits) {
                        if (u.getAlliance() == Alliance.ENEMY && u.getType() instanceof Units et) {
                            enemyTypesSeen.add(et.toString());
                        }
                    }
                }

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
                    float  spawnX = (float) (thPos[0][0] + 3.0 * dirX / dirLen);
                    float  spawnY = (float) (thPos[0][1] + 3.0 * dirY / dirLen);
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
                        // ONE unit command, ALL probe tags — the group right-click.
                        var unitCmd = SC2APIProtocol.Raw.ActionRawUnitCommand.newBuilder()
                                .setAbilityId(com.github.ocraft.s2client.protocol.data.Abilities.HARVEST_GATHER.getAbilityId())
                                .setTargetUnitTag(target.tag())
                                .setQueueCommand(false);
                        for (long probeTag : probes) {unitCmd.addUnitTags(probeTag);}
                        transport.sendActionRaw(SC2APIProtocol.Sc2Api.RequestAction.newBuilder()
                                .addActions(SC2APIProtocol.Sc2Api.Action.newBuilder()
                                                    .setActionRaw(SC2APIProtocol.Raw.ActionRaw.newBuilder()
                                                                          .setUnitCommand(unitCmd.build()).build())
                                                    .build())
                                .build());
                        commandLoop[0] = loop;
                        System.out.printf("[GroupOrderTrace-%s] loop %d: ONE command, %d probes -> patch %d (%.1f, %.1f)%n",
                                          name, loop, probes.size(), patchIndex, target.x(), target.y());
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

        var basePatches = new LinkedHashMap<Long, float[]>();
        for (var e : patchPositions.entrySet()) {
            if (Math.hypot(e.getValue()[0] - thPos[0][0], e.getValue()[1] - thPos[0][1]) < 15) {
                basePatches.put(e.getKey(), e.getValue());
            }
        }

        var out = new LinkedHashMap<String, Object>();
        out.put("scenario", name);
        out.put("map", "TorchesAIE_v4");
        out.put("commandMode", "single ActionRawUnitCommand with all unit tags");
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

        var outPath = ProfilerRecordingWriter.write(transport.removeOpponent, name, thPos[0], out, enemyTypesSeen);
        System.out.printf("[GroupOrderTrace-%s] Wrote %d observations to %s%n", name, obsList.size(), outPath);
    }
}
