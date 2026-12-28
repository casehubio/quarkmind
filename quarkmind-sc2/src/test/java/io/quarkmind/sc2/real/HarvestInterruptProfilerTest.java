package io.quarkmind.sc2.real;

import com.github.ocraft.s2client.protocol.data.Abilities;
import com.github.ocraft.s2client.protocol.data.Units;
import com.github.ocraft.s2client.protocol.observation.Observation;
import com.github.ocraft.s2client.protocol.observation.raw.ObservationRaw;
import com.github.ocraft.s2client.protocol.response.ResponseGameInfo;
import com.github.ocraft.s2client.protocol.spatial.Point2d;
import com.github.ocraft.s2client.protocol.unit.Alliance;
import io.quarkmind.sc2.GameResult;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Refs #840 — does an interrupted mineral harvest keep any progress?
 *
 * One probe, nothing else mining. It is sent to the nearest patch; K loops after it comes to
 * rest at the dock it is ordered to MOVE away. When it has stopped again it is either sent
 * back to the same patch (does the second harvest take the full time or the remainder?) or
 * ordered to return cargo (does it deliver anything?). Every loop records position, buffs,
 * first order and the player's mineral count.
 *
 *   -Dtrace.interruptAfter=K  loops after the probe stops at the dock; -1 = never interrupt (baseline)
 *   -Dtrace.then=regather|return   what to order after the probe has moved away (default regather)
 *   -Dtrace.loops=L           loops recorded from the gather command (default 300)
 *   -Dtrace.name=NAME         output file stem (default interrupt-{K}-{then})
 */
@Tag("sc2")
class HarvestInterruptProfilerTest {

    private static final Set<Units> MINERAL_FIELDS = Set.of(
            Units.NEUTRAL_MINERAL_FIELD, Units.NEUTRAL_MINERAL_FIELD750,
            Units.NEUTRAL_RICH_MINERAL_FIELD, Units.NEUTRAL_RICH_MINERAL_FIELD750);

    @Test
    void recordInterruptedHarvest() throws Exception {
        assumeTrue(QuarkusSC2Transport.isSC2Available(),
                   "StarCraft II not installed — skipping live SC2 test");

        int    interruptAfter = Integer.getInteger("trace.interruptAfter", 25);
        String then           = System.getProperty("trace.then", "regather");
        int    loops          = Integer.getInteger("trace.loops", 300);
        String name           = System.getProperty("trace.name", "interrupt-" + interruptAfter + "-" + then);

        QuarkusSC2Transport transport = new QuarkusSC2Transport();
        transport.executablePathOverride = Optional.ofNullable(System.getProperty("starcraft.sc2.executable-path"));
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
        float[]                   spawn          = new float[2];
        float[]                   lastPos        = {Float.NaN, Float.NaN};
        int[]                     loopRef        = {0};
        int[]                     createLoop     = {-1};
        int[]                     commandLoop    = {-1};
        int[]                     dockLoop       = {-1};
        int[]                     interruptLoop  = {-1};
        int[]                     secondLoop     = {-1};
        boolean[]                 setupDone      = {false};
        boolean[]                 moved          = {false};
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
                    spawn[0] = (float) (thPos[0][0] + 3.0 * dirX / dirLen);
                    spawn[1] = (float) (thPos[0][1] + 3.0 * dirY / dirLen);
                    transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                            .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                              .setCreateUnit(SC2APIProtocol.Debug.DebugCreateUnit.newBuilder()
                                                                     .setUnitType(84)
                                                                     .setOwner(1)
                                                                     .setQuantity(1)
                                                                     .setPos(SC2APIProtocol.Common.Point2D.newBuilder()
                                                                                     .setX(spawn[0]).setY(spawn[1]).build())
                                                                     .build())
                                              .build())
                            .build());
                    createLoop[0] = loop;
                }

                com.github.ocraft.s2client.protocol.unit.Unit probe = null;
                for (var u : allUnits) {
                    if (u.getAlliance() == Alliance.SELF && u.getType() instanceof Units ut && ut == Units.PROTOSS_PROBE) {
                        probe = u;
                    }
                }

                if (createLoop[0] >= 0 && commandLoop[0] < 0 && loop >= createLoop[0] + 2 && probe != null) {
                    long   best     = -1;
                    double bestDist = Double.MAX_VALUE;
                    for (var e : patchPositions.entrySet()) {
                        double dist = Math.hypot(e.getValue()[0] - thPos[0][0], e.getValue()[1] - thPos[0][1]);
                        if (dist < bestDist) {
                            bestDist = dist;
                            best     = e.getKey();
                        }
                    }
                    targetTag[0] = best;
                    transport.sendActions(List.of(ResolvedCommand.targetUnit(probe.getTag(), Abilities.HARVEST_GATHER, best)));
                    commandLoop[0] = loop;
                    System.out.printf("[Interrupt-%s] loop %d: probe -> patch tag=%d%n", name, loop, best);
                }

                if (commandLoop[0] >= 0 && probe != null) {
                    float   x          = probe.getPosition().getX(), y = probe.getPosition().getY();
                    boolean stationary = x == lastPos[0] && y == lastPos[1];
                    if (!stationary) {moved[0] = true;}

                    if (dockLoop[0] < 0 && moved[0] && stationary) {
                        dockLoop[0] = loop;
                        System.out.printf("[Interrupt-%s] loop %d: probe at rest at dock (%.3f, %.3f)%n", name, loop, x, y);
                    }
                    if (interruptAfter >= 0 && dockLoop[0] >= 0 && interruptLoop[0] < 0 && loop >= dockLoop[0] + interruptAfter) {
                        transport.sendActions(List.of(new ResolvedCommand(probe.getTag(), Abilities.MOVE,
                                                                          Optional.of(Point2d.of(spawn[0], spawn[1])))));
                        interruptLoop[0] = loop;
                        moved[0]         = false;
                        System.out.printf("[Interrupt-%s] loop %d: MOVE away%n", name, loop);
                    }
                    if (interruptLoop[0] >= 0 && secondLoop[0] < 0 && loop >= interruptLoop[0] + 4 && moved[0] && stationary) {
                        if ("return".equals(then)) {
                            transport.sendActions(List.of(new ResolvedCommand(probe.getTag(), Abilities.HARVEST_RETURN,
                                                                              Optional.empty())));
                        } else {
                            transport.sendActions(List.of(ResolvedCommand.targetUnit(probe.getTag(), Abilities.HARVEST_GATHER,
                                                                                     targetTag[0])));
                        }
                        secondLoop[0] = loop;
                        System.out.printf("[Interrupt-%s] loop %d: second order (%s)%n", name, loop, then);
                    }
                    lastPos[0] = x;
                    lastPos[1] = y;

                    if (loop < commandLoop[0] + loops) {
                        var m = new LinkedHashMap<String, Object>();
                        m.put("gameLoop", loop);
                        m.put("tag", probe.getTag().getValue());
                        m.put("x", x);
                        m.put("y", y);
                        m.put("carrying", probe.getBuffs().stream().anyMatch(b -> b.toString().contains("CARRY")));
                        m.put("buffs", probe.getBuffs().stream().map(String::valueOf).toList());
                        m.put("minerals", obs.getPlayerCommon().getMinerals());
                        m.put("orderCount", probe.getOrders().size());
                        if (!probe.getOrders().isEmpty()) {
                            var order = probe.getOrders().get(0);
                            m.put("orderAbility", String.valueOf(order.getAbility()));
                            m.put("orderTargetTag", order.getTargetedUnitTag().map(t -> t.getValue()).orElse(null));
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

        var out = new LinkedHashMap<String, Object>();
        out.put("scenario", name);
        out.put("map", "TorchesAIE_v4");
        out.put("interruptAfter", interruptAfter);
        out.put("then", then);
        out.put("targetPatchTag", targetTag[0]);
        out.put("targetPatchPosition", patchPositions.get(targetTag[0]));
        out.put("thPosition", thPos[0]);
        out.put("commandLoop", commandLoop[0]);
        out.put("dockLoop", dockLoop[0]);
        out.put("interruptLoop", interruptLoop[0]);
        out.put("secondOrderLoop", secondLoop[0]);
        out.put("observations", obsList);

        var outPath = ProfilerRecordingWriter.write(transport.removeOpponent, name, thPos[0], out, enemyTypesSeen);
        System.out.printf("[Interrupt-%s] Wrote %d observations to %s%n", name, obsList.size(), outPath);
    }
}
