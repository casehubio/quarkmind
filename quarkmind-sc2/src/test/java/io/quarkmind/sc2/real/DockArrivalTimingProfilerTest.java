package io.quarkmind.sc2.real;

import com.github.ocraft.s2client.protocol.data.Abilities;
import com.github.ocraft.s2client.protocol.data.Units;
import com.github.ocraft.s2client.protocol.observation.Observation;
import com.github.ocraft.s2client.protocol.observation.raw.ObservationRaw;
import com.github.ocraft.s2client.protocol.response.ResponseGameInfo;
import com.github.ocraft.s2client.protocol.spatial.Point2d;
import com.github.ocraft.s2client.protocol.unit.Alliance;
import com.github.ocraft.s2client.protocol.unit.Unit;
import io.quarkmind.sc2.GameResult;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Refs #840 — times a probe's arrival at an occupied mineral dock against the loops left on the
 * occupant's harvest, many trials in one game, with every other patch empty.
 *
 * Probe A mines one patch continuously and is never touched. A test probe T is parked; on each
 * trial it is sent to A's patch so that it arrives with a chosen number of loops left on the
 * occupant's harvest, its order target is recorded for three loops, and it is moved back to its
 * parking point (whether it stayed or was retargeted).
 *
 *   -Dtrace.mode=unq    the occupant is A, which arrived at an idle patch (default)
 *   -Dtrace.mode=chain  a second parked probe B is first sent to arrive with about 12 loops left
 *                       on A's harvest, so it waits and takes over; T is timed against B, an
 *                       occupant that queued first. B is parked again after it has delivered.
 *   -Dtrace.rems=22,23,...   loops-left targets, cycled (default 21..29)
 *   -Dtrace.trials=N    number of trials (default 18)
 *   -Dtrace.patch=I     patch index by town-hall distance (default 0)
 *   -Dtrace.name=NAME   output file stem (default arrive-{mode}-p{I})
 *
 * The timing is planned from measured travel times and is only approximate; the loops left at each
 * arrival must be read from the recording (occupant's carry-on loop minus the arrival loop).
 * Output has the same per-loop fields as HarvestGatherOrderTraceProfilerTest.
 */
@Tag("sc2")
class DockArrivalTimingProfilerTest {

    private static final Set<Units> MINERAL_FIELDS = Set.of(
            Units.NEUTRAL_MINERAL_FIELD, Units.NEUTRAL_MINERAL_FIELD750,
            Units.NEUTRAL_RICH_MINERAL_FIELD, Units.NEUTRAL_RICH_MINERAL_FIELD750);

    private static final int HARVEST_LOOPS = 46;   // arrival loop -> carry-on loop, idle patch

    @Test
    void recordDockArrivalTiming() throws Exception {
        assumeTrue(QuarkusSC2Transport.isSC2Available(),
                   "StarCraft II not installed — skipping live SC2 test");

        String  mode       = System.getProperty("trace.mode", "unq");
        boolean chain      = "chain".equals(mode);
        int     patchIndex = Integer.getInteger("trace.patch", 0);
        int     trialCount = Integer.getInteger("trace.trials", 18);
        String  name       = System.getProperty("trace.name", "arrive-" + mode + "-p" + patchIndex);
        var     rems       = new ArrayList<Integer>();
        for (String s : System.getProperty("trace.rems", "21,22,23,24,25,26,27,28,29").split(",")) {
            rems.add(Integer.parseInt(s.trim()));
        }
        int workerCount = chain ? 3 : 2;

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
        List<Map<String, Object>> trials         = new ArrayList<>();
        Map<Long, float[]>        patchPositions = new LinkedHashMap<>();
        Map<Long, float[]>        home           = new HashMap<>();
        float[][]                 thPos          = {null};
        float[]                   patchPos       = new float[2];
        int[]                     loopRef        = {0};
        int[]                     createLoop     = {-1};
        int[]                     commandLoop    = {-1};
        boolean[]                 setupDone      = {false};
        long[]                    targetTag      = {-1};
        long[]                    tagA           = {-1}, tagB = {-1}, tagT = {-1};

        // Trial state.
        boolean[] aAtDockPrev = {false};
        int[]     trialsDone  = {0};
        int[]     travelT     = {35}, travelB = {35};
        boolean[] trialActive = {false};
        int[]     tSendAt     = {-1}, bSendAt = {-1};
        int[]     tSentLoop   = {-1}, bSentLoop = {-1};
        int[]     tArriveLoop = {-1}, bArriveLoop = {-1};
        int[]     tMoveLoop   = {-1}, bMoveLoop = {-1};
        boolean[] bCarried    = {false};
        int[]     plannedRem  = {0};
        int[]     endLoop     = {-1};

        transport.runGameLoop(new SC2FrameCallback() {
            @Override
            public void onGameStart(ResponseGameInfo info) {}

            private boolean atDock(Unit u) {
                if (u == null || u.getOrders().isEmpty()) {return false;}
                if (u.getBuffs().stream().anyMatch(b -> b.toString().contains("CARRY"))) {return false;}
                var t = u.getOrders().get(0).getTargetedUnitTag();
                if (t.isEmpty() || t.get().getValue() != targetTag[0]) {return false;}
                double dx = Math.max(Math.abs(u.getPosition().getX() - patchPos[0]) - 1.0, 0);
                double dy = Math.max(Math.abs(u.getPosition().getY() - patchPos[1]) - 0.5, 0);
                return Math.hypot(dx, dy) <= 0.375;
            }

            private boolean carrying(Unit u) {
                return u != null && u.getBuffs().stream().anyMatch(b -> b.toString().contains("CARRY"));
            }

            private void gather(long tag) throws InterruptedException {
                transport.sendActions(List.of(ResolvedCommand.targetUnit(
                        com.github.ocraft.s2client.protocol.unit.Tag.of(tag), Abilities.HARVEST_GATHER, targetTag[0])));
            }

            private void park(long tag) throws InterruptedException {
                float[] h = home.get(tag);
                transport.sendActions(List.of(new ResolvedCommand(
                        com.github.ocraft.s2client.protocol.unit.Tag.of(tag), Abilities.MOVE,
                        Optional.of(Point2d.of(h[0], h[1])))));
            }

            @Override
            public void onStep(Observation obs) throws InterruptedException {
                ObservationRaw raw      = obs.getRaw().orElseThrow();
                int            loop     = loopRef[0]++;
                var            allUnits = raw.getUnits();
                var            probes   = new HashMap<Long, Unit>();

                for (var u : allUnits) {
                    if (!(u.getType() instanceof Units type)) {continue;}
                    if (MINERAL_FIELDS.contains(type)) {
                        patchPositions.putIfAbsent(u.getTag().getValue(),
                                                   new float[]{u.getPosition().getX(), u.getPosition().getY()});
                    }
                    if (u.getAlliance() == Alliance.SELF && type == Units.PROTOSS_NEXUS && thPos[0] == null) {
                        thPos[0] = new float[]{u.getPosition().getX(), u.getPosition().getY()};
                    }
                    if (u.getAlliance() == Alliance.SELF && type == Units.PROTOSS_PROBE) {
                        probes.put(u.getTag().getValue(), u);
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
                    return;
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
                    return;
                }

                if (createLoop[0] >= 0 && commandLoop[0] < 0 && loop >= createLoop[0] + 2 && probes.size() == workerCount) {
                    record PatchCandidate(long tag, double dist, float x, float y) {}
                    var candidates = new ArrayList<PatchCandidate>();
                    for (var e : patchPositions.entrySet()) {
                        double dist = Math.hypot(e.getValue()[0] - thPos[0][0], e.getValue()[1] - thPos[0][1]);
                        if (dist < 15) {
                            candidates.add(new PatchCandidate(e.getKey(), dist, e.getValue()[0], e.getValue()[1]));
                        }
                    }
                    candidates.sort(java.util.Comparator.comparingDouble(PatchCandidate::dist));
                    var target = candidates.get(patchIndex);
                    targetTag[0] = target.tag();
                    patchPos[0]  = target.x();
                    patchPos[1]  = target.y();
                    var sorted = new ArrayList<>(probes.keySet());
                    java.util.Collections.sort(sorted);
                    tagA[0] = sorted.get(0);
                    tagT[0] = sorted.get(sorted.size() - 1);
                    if (chain) {tagB[0] = sorted.get(1);}
                    for (long t : sorted) {
                        var u = probes.get(t);
                        home.put(t, new float[]{u.getPosition().getX(), u.getPosition().getY()});
                    }
                    gather(tagA[0]);
                    commandLoop[0] = loop;
                    System.out.printf("[Arrive-%s] loop %d: A=%d B=%d T=%d -> patch %d (%.1f, %.1f)%n",
                                      name, loop, tagA[0], tagB[0], tagT[0], patchIndex, target.x(), target.y());
                }

                if (commandLoop[0] < 0) {return;}

                Unit a = probes.get(tagA[0]), b = probes.get(tagB[0]), t = probes.get(tagT[0]);

                // A new A cycle: plan a trial if the parked probes are idle at home.
                boolean aAtDock = atDock(a);
                boolean tIdle   = t != null && t.getOrders().isEmpty();
                boolean bIdle   = !chain || (b != null && b.getOrders().isEmpty());
                if (aAtDock && !aAtDockPrev[0] && !trialActive[0] && tIdle && bIdle
                    && trialsDone[0] < trialCount && loop > commandLoop[0] + 2) {
                    plannedRem[0] = rems.get(trialsDone[0] % rems.size());
                    int occupantCarry = loop + HARVEST_LOOPS + (chain ? HARVEST_LOOPS : 0);
                    tSendAt[0]     = occupantCarry - plannedRem[0] - travelT[0];
                    bSendAt[0]     = chain ? loop + HARVEST_LOOPS - 12 - travelB[0] : -1;
                    tSentLoop[0]   = -1;
                    bSentLoop[0]   = -1;
                    tArriveLoop[0] = -1;
                    bArriveLoop[0] = -1;
                    tMoveLoop[0]   = -1;
                    bMoveLoop[0]   = -1;
                    bCarried[0]    = false;
                    trialActive[0] = true;
                }
                aAtDockPrev[0] = aAtDock;

                if (trialActive[0]) {
                    if (chain && bSentLoop[0] < 0 && loop >= bSendAt[0]) {
                        gather(tagB[0]);
                        bSentLoop[0] = loop;
                    }
                    if (tSentLoop[0] < 0 && loop >= tSendAt[0]) {
                        gather(tagT[0]);
                        tSentLoop[0] = loop;
                    }
                    if (chain && bSentLoop[0] >= 0 && bMoveLoop[0] < 0 && b != null) {
                        if (bArriveLoop[0] < 0 && atDock(b)) {
                            bArriveLoop[0] = loop;
                            travelB[0]     = loop - bSentLoop[0];
                        }
                        if (carrying(b)) {bCarried[0] = true;}
                        boolean retargeted = !carrying(b) && !b.getOrders().isEmpty() && loop > bSentLoop[0] + 1
                                             && b.getOrders().get(0).getTargetedUnitTag()
                                                 .map(x -> x.getValue() != targetTag[0]).orElse(false);
                        if ((bCarried[0] && !carrying(b)) || retargeted) {
                            park(tagB[0]);
                            bMoveLoop[0] = loop;
                        }
                    }
                    if (tSentLoop[0] >= 0 && tMoveLoop[0] < 0 && t != null) {
                        if (tArriveLoop[0] < 0 && atDock(t)) {
                            tArriveLoop[0] = loop;
                            travelT[0]     = loop - tSentLoop[0];
                        }
                        if (tArriveLoop[0] >= 0 && loop >= tArriveLoop[0] + 3) {
                            boolean stayed = !t.getOrders().isEmpty()
                                             && t.getOrders().get(0).getTargetedUnitTag()
                                                 .map(x -> x.getValue() == targetTag[0]).orElse(false);
                            park(tagT[0]);
                            tMoveLoop[0] = loop;
                            var tr = new LinkedHashMap<String, Object>();
                            tr.put("trial", trialsDone[0]);
                            tr.put("plannedRem", plannedRem[0]);
                            tr.put("tSentLoop", tSentLoop[0]);
                            tr.put("tArriveLoop", tArriveLoop[0]);
                            tr.put("bArriveLoop", bArriveLoop[0]);
                            tr.put("stayed", stayed);
                            trials.add(tr);
                            System.out.printf("[Arrive-%s] trial %d planned rem %d: T arrives loop %d -> %s%n",
                                              name, trialsDone[0], plannedRem[0], tArriveLoop[0], stayed ? "STAY" : "LEAVE");
                        }
                    }
                    boolean bDone = !chain || bMoveLoop[0] >= 0;
                    if (tMoveLoop[0] >= 0 && bDone && loop > tMoveLoop[0] + 2 && loop > bMoveLoop[0] + 2) {
                        trialActive[0] = false;
                        trialsDone[0]++;
                        if (trialsDone[0] >= trialCount) {endLoop[0] = loop + 60;}
                    }
                }

                for (var u : probes.values()) {
                    var m = new LinkedHashMap<String, Object>();
                    m.put("gameLoop", loop);
                    m.put("tag", u.getTag().getValue());
                    m.put("x", u.getPosition().getX());
                    m.put("y", u.getPosition().getY());
                    m.put("facing", u.getFacing());
                    m.put("carrying", carrying(u));
                    m.put("orderCount", u.getOrders().size());
                    if (!u.getOrders().isEmpty()) {
                        var order = u.getOrders().get(0);
                        m.put("orderAbility", String.valueOf(order.getAbility()));
                        m.put("orderTargetTag", order.getTargetedUnitTag().map(x -> x.getValue()).orElse(null));
                        var wp = order.getTargetedWorldSpacePosition();
                        m.put("orderTargetX", wp.isPresent() ? wp.get().getX() : null);
                        m.put("orderTargetY", wp.isPresent() ? wp.get().getY() : null);
                    }
                    obsList.add(m);
                }

                if ((endLoop[0] >= 0 && loop >= endLoop[0]) || loop > commandLoop[0] + 12000) {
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
        out.put("mode", mode);
        out.put("targetPatchIndex", patchIndex);
        out.put("targetPatchTag", targetTag[0]);
        out.put("probeA", tagA[0]);
        out.put("probeB", tagB[0]);
        out.put("probeT", tagT[0]);
        out.put("createLoop", createLoop[0]);
        out.put("commandLoop", commandLoop[0]);
        out.put("thPosition", thPos[0]);
        out.put("patchPositions", basePatches);
        out.put("trials", trials);
        out.put("totalObservations", obsList.size());
        out.put("observations", obsList);

        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        java.nio.file.Path outPath = java.nio.file.Path.of(System.getProperty("user.dir"))
                                                       .resolve("src/test/resources/profiler/" + name + "-run1.json");
        java.nio.file.Files.createDirectories(outPath.getParent());
        mapper.writeValue(outPath.toFile(), out);
        System.out.printf("[Arrive-%s] Wrote %d observations, %d trials to %s%n", name, obsList.size(), trials.size(), outPath);
    }
}
