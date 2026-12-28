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
 * Every trial starts with all probes parked and idle. Probe A is sent to the patch; a test probe
 * T is sent so that it arrives with a chosen number of loops left on the occupant's harvest. No
 * probe is interrupted while it waits or harvests: each is moved back to its parking point only
 * after it has delivered its cargo (wherever it ended up mining). The first version of this
 * recorder moved T away three loops after arrival; after one such interruption the same arrival
 * that had stayed left on every later trial (profiler/arrive-unq-p0-run1.json), so it was changed.
 *
 *   -Dtrace.mode=unq    the occupant is A, which arrived at an idle patch (default)
 *   -Dtrace.mode=chain  a second probe B is sent to arrive with about 12 loops left on A's
 *                       harvest, so it waits and takes over; T is timed against B, an occupant
 *                       that queued first.
 *   -Dtrace.mode=chain2 as chain, and the first walker is a third probe C timed with
 *                       -Dtrace.walkat=N to arrive N loops after A arrives (while B harvests), so
 *                       it queues behind B; T is timed against C, an occupant that queued behind
 *                       a worker that had itself queued.
 *   -Dtrace.links=N     time T against the harvest that ends after N earlier ones (default 0 for
 *                       unq, 1 for chain, 2 for chain2). With chain2 on a patch whose rotation holds
 *                       (patch 3), 3 is A's second harvest, 4 is B's second, and so on.
 *   -Dtrace.aleave=true when A has delivered its first cargo it is sent with a gather command to the
 *                       farthest patch, so it does not walk back to this dock
 *   -Dtrace.byslot=true roles (A, B, walkers, fillers, T) are given by spawn position instead of by
 *                       tag, so on a given base every probe starts from the same slot on every launch
 *   -Dtrace.delay=N     wait N loops after the fillers are sent before starting the trial
 *   -Dtrace.abandon=true the last filler mines its patch once and, on delivering, is sent with a
 *                       gather command to the previous filler's patch
 *   -Dtrace.fill=N      N more probes, each sent once to its own patch (the nearest N patches other
 *                       than the target) at the start and never touched again
 *   -Dtrace.walkers=K   K more probes sent to the target patch trace.walklag (default 12) loops after
 *                       T, so they are still walking to it when T arrives
 *   With -Dtrace.trials=1 no MOVE order is ever issued and the run ends 80 loops after T arrives.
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

    /**
     * Recorder timing aid only. Loops from the first loop a gather order to patch 0 shows on a
     * parked probe until it arrives at the dock, by the probe's spawn position {x, y, loops}.
     * Read from the timed-*, fill-* and ctl-* recordings: the same position gave the same count
     * every time (top base y about 162, bottom base y about 46).
     */
    private static final float[][] TRAVEL_P0 = {
            {126.10f, 45.50f, 25}, {126.11f, 46.24f, 31}, {126.84f, 45.13f, 27}, {126.84f, 45.94f, 29},
            {126.84f, 46.62f, 34}, {127.22f, 47.37f, 38}, {127.25f, 48.12f, 43}, {127.53f, 46.62f, 38},
            {127.59f, 45.88f, 31}, {127.97f, 47.37f, 43}, {128.34f, 46.63f, 40},
            {126.10f, 162.50f, 25}, {126.11f, 161.76f, 31}, {126.84f, 161.38f, 32}, {126.84f, 162.06f, 29},
            {126.84f, 162.87f, 27}, {127.22f, 160.63f, 38}, {127.53f, 161.38f, 38}, {127.59f, 162.12f, 31},
            {127.97f, 160.62f, 43}, {128.34f, 161.37f, 39},
    };

    /** Same for patch 3. */
    private static final float[][] TRAVEL_P3 = {
            {126.10f, 45.50f, 30}, {126.11f, 46.24f, 36}, {126.85f, 45.12f, 27}, {126.85f, 45.94f, 35},
            {126.85f, 46.62f, 38}, {127.22f, 47.37f, 41}, {127.25f, 48.12f, 46}, {127.53f, 46.62f, 38},
            {127.60f, 45.87f, 34}, {127.97f, 47.37f, 46}, {128.34f, 46.62f, 41},
            {126.10f, 162.50f, 30}, {126.11f, 161.76f, 36}, {126.85f, 161.38f, 38}, {126.85f, 162.06f, 35},
            {126.85f, 162.88f, 27}, {127.22f, 160.63f, 41}, {127.25f, 159.88f, 46}, {127.53f, 161.38f, 38},
            {127.60f, 162.13f, 34}, {127.97f, 160.63f, 46}, {128.34f, 161.38f, 41},
    };

    private static final Set<Units> MINERAL_FIELDS = Set.of(
            Units.NEUTRAL_MINERAL_FIELD, Units.NEUTRAL_MINERAL_FIELD750,
            Units.NEUTRAL_RICH_MINERAL_FIELD, Units.NEUTRAL_RICH_MINERAL_FIELD750);

    private static final int HARVEST_LOOPS = 46;   // arrival loop -> carry-on loop, idle patch

    @Test
    void recordDockArrivalTiming() throws Exception {
        assumeTrue(QuarkusSC2Transport.isSC2Available(),
                   "StarCraft II not installed — skipping live SC2 test");

        String  mode       = System.getProperty("trace.mode", "unq");
        // links = how many harvests end before the occupant's own harvest ends (0 = the occupant
        // arrived at an idle patch). -Dtrace.links=N times T against a later harvest of the rotation.
        int     links      = Integer.getInteger("trace.links", "chain2".equals(mode) ? 2 : "chain".equals(mode) ? 1 : 0);
        boolean chain      = "chain".equals(mode) || "chain2".equals(mode);
        boolean   aLeave   = Boolean.getBoolean("trace.aleave");
        boolean   bySlot   = Boolean.getBoolean("trace.byslot");
        List<float[]> slotOrder = new ArrayList<>();
        boolean[] aLeft    = {false};
        long[]    farPatch = {-1};
        int     walkAt     = Integer.getInteger("trace.walkat", -1);
        int     delay      = Integer.getInteger("trace.delay", 0);
        boolean abandon    = Boolean.getBoolean("trace.abandon");
        long[]    abandonTag     = {-1};
        long[]    abandonTo      = {-1};
        boolean[] abandonCarried = {false};
        boolean[] abandonDone    = {false};
        List<Map<String, Object>> patchObs = new ArrayList<>();
        int[]     walkSendAt = new int[16];
        boolean[] walkerSent = new boolean[16];
        int     patchIndex = Integer.getInteger("trace.patch", 0);
        int     trialCount = Integer.getInteger("trace.trials", 18);
        String  name       = System.getProperty("trace.name", "timed-" + mode + "-p" + patchIndex);
        var     rems       = new ArrayList<Integer>();
        for (String s : System.getProperty("trace.rems", "21,22,23,24,25,26,27,28,29").split(",")) {
            rems.add(Integer.parseInt(s.trim()));
        }
        int fill        = Integer.getInteger("trace.fill", 0);
        int walkers     = Integer.getInteger("trace.walkers", 0);
        int walkLag     = Integer.getInteger("trace.walklag", 12);
        int workerCount = (chain ? 3 : 2) + fill + walkers;
        List<Long>      walkerTags  = new ArrayList<>();
        Map<Long, Long> fillerPatch = new LinkedHashMap<>();
        boolean[]       walkersSent = {false};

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
        Set<String>               enemyTypesSeen = new java.util.HashSet<>();

        // Trial state. Index 0 = A, 1 = B (chain mode only), 2 = T.
        // Loops from the gather command to arrival, per probe (A,B,T). Measured on each trial and
        // reused on the next; for a single-trial run give the values from an earlier recording.
        int[]     travel        = {35, 35, 35};
        String[]  travelProp    = System.getProperty("trace.travel", "").split(",");
        for (int i = 0; i < 3 && travelProp.length == 3; i++) {
            travel[i] = Integer.parseInt(travelProp[i].trim());
        }
        int[]     sendAt        = {-1, -1, -1};
        int[]     sentLoop      = {-1, -1, -1};
        int[]     arriveLoop    = {-1, -1, -1};
        int[]     parkLoop      = {-1, -1, -1};
        boolean[] carried       = {false, false, false};
        boolean[] trialActive   = {false};
        boolean[] logged        = {false};
        int[]     trialsDone    = {0};
        int[]     nextTrialLoop = {0};
        int[]     plannedRem    = {0};
        int[]     endLoop       = {-1};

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

            /** Loops from sending a gather command to dock arrival, from the table; dflt if unknown. */
            private int travelFor(Unit u, int dflt) {
                float[][] table = patchIndex == 0 ? TRAVEL_P0 : patchIndex == 3 ? TRAVEL_P3 : new float[0][];
                if (u == null) {return dflt;}
                for (float[] row : table) {
                    if (Math.abs(row[0] - u.getPosition().getX()) < 0.05
                        && Math.abs(row[1] - u.getPosition().getY()) < 0.05) {
                        return (int) row[2] + 1;   // the order shows one loop after it is sent
                    }
                }
                return dflt;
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
                    farPatch[0]  = candidates.get(candidates.size() - 1).tag();
                    patchPos[0]  = target.x();
                    patchPos[1]  = target.y();
                    var sorted = new ArrayList<>(probes.keySet());
                    java.util.Collections.sort(sorted);
                    if (bySlot) {
                        // Roles by spawn position instead of by tag: on a given base every role then
                        // starts from the same slot on every launch. Ordered by x in quarter-unit
                        // steps, then by y; the eleven slots are well apart on that grid.
                        sorted.sort(java.util.Comparator
                                .comparingInt((Long t) -> Math.round(probes.get(t).getPosition().getX() * 4))
                                .thenComparingDouble(t -> probes.get(t).getPosition().getY()));
                    }
                    for (long t : sorted) {
                        var sp = probes.get(t).getPosition();
                        slotOrder.add(new float[]{sp.getX(), sp.getY()});
                    }
                    tagA[0] = sorted.get(0);
                    tagT[0] = sorted.get(sorted.size() - 1);
                    if (chain) {tagB[0] = sorted.get(1);}
                    // Walkers and fillers come from the probes between A/B and T in tag order.
                    var middle = new ArrayList<>(sorted.subList(chain ? 2 : 1, sorted.size() - 1));
                    for (int i = 0; i < walkers; i++) {walkerTags.add(middle.remove(0));}
                    var fillCmds = new ArrayList<ResolvedCommand>();
                    int pi       = 0;
                    for (long t : middle) {
                        if (pi == patchIndex) {pi++;}
                        fillerPatch.put(t, candidates.get(pi).tag());
                        fillCmds.add(ResolvedCommand.targetUnit(
                                com.github.ocraft.s2client.protocol.unit.Tag.of(t), Abilities.HARVEST_GATHER,
                                candidates.get(pi).tag()));
                        pi++;
                    }
                    if (!fillCmds.isEmpty()) {transport.sendActions(fillCmds);}
                    if (abandon && middle.size() >= 2) {
                        abandonTag[0] = middle.get(middle.size() - 1);
                        abandonTo[0]  = fillerPatch.get(middle.get(middle.size() - 2));
                    }
                    nextTrialLoop[0] = loop + delay;
                    for (long t : sorted) {
                        var u = probes.get(t);
                        home.put(t, new float[]{u.getPosition().getX(), u.getPosition().getY()});
                    }
                    commandLoop[0] = loop;
                    System.out.printf("[Arrive-%s] loop %d: A=%d B=%d T=%d -> patch %d (%.1f, %.1f)%n",
                                      name, loop, tagA[0], tagB[0], tagT[0], patchIndex, target.x(), target.y());
                }

                if (commandLoop[0] < 0) {return;}

                Unit[] unit = {probes.get(tagA[0]), probes.get(tagB[0]), probes.get(tagT[0])};
                long[] tags = {tagA[0], tagB[0], tagT[0]};

                boolean allIdle = true;
                for (int i = 0; i < 3; i++) {
                    if (i == 1 && !chain) {continue;}
                    if (unit[i] == null || !unit[i].getOrders().isEmpty()) {allIdle = false;}
                }

                // Every trial starts with all probes parked and idle. Nothing is interrupted while it
                // waits or harvests: each probe is parked only after it has delivered its cargo.
                if (!trialActive[0] && allIdle && trialsDone[0] < trialCount
                    && loop >= nextTrialLoop[0] && loop > commandLoop[0] + 2) {
                    for (int i = 0; i < 3; i++) {
                        travel[i] = travelFor(unit[i], travel[i]);
                    }
                    plannedRem[0] = rems.get(trialsDone[0] % rems.size());
                    int start   = loop + 2;
                    int aArrive = start + travel[0];
                    sendAt[0] = start;
                    sendAt[1] = chain ? aArrive + HARVEST_LOOPS - 12 - travel[1] : -1;
                    sendAt[2] = aArrive + (links + 1) * HARVEST_LOOPS - plannedRem[0] - travel[2];
                    for (int w = 0; w < walkerTags.size(); w++) {
                        walkSendAt[w] = aArrive + walkAt - travelFor(probes.get(walkerTags.get(w)), 35);
                    }
                    for (int i = 0; i < 3; i++) {
                        sentLoop[i]   = -1;
                        arriveLoop[i] = -1;
                        parkLoop[i]   = -1;
                        carried[i]    = false;
                    }
                    logged[0]      = false;
                    trialActive[0] = true;
                }

                if (trialActive[0]) {
                    boolean done = true;
                    for (int i = 0; i < 3; i++) {
                        if (i == 1 && !chain) {continue;}
                        Unit u = unit[i];
                        if (sentLoop[i] < 0) {
                            if (loop >= sendAt[i]) {
                                gather(tags[i]);
                                sentLoop[i] = loop;
                            }
                            done = false;
                            continue;
                        }
                        if (parkLoop[i] < 0) {
                            done = false;
                            if (u == null) {continue;}
                            if (arriveLoop[i] < 0 && atDock(u)) {
                                arriveLoop[i] = loop;
                                travel[i]     = loop - sentLoop[i];
                            }
                            if (carrying(u)) {carried[i] = true;}
                            if (i == 0 && aLeave && !aLeft[0] && carried[0] && !carrying(u)) {
                                // A has delivered: send it (gather, not MOVE) to the farthest patch so
                                // that it does not come back past this dock.
                                transport.sendActions(List.of(ResolvedCommand.targetUnit(
                                        com.github.ocraft.s2client.protocol.unit.Tag.of(tags[0]),
                                        Abilities.HARVEST_GATHER, farPatch[0])));
                                aLeft[0] = true;
                            }
                            // A single-trial run never issues a MOVE: nothing is parked.
                            if (trialCount > 1 && ((carried[i] && !carrying(u)) || loop > sentLoop[i] + 600)) {
                                park(tags[i]);
                                parkLoop[i] = loop;
                            }
                        } else if (loop <= parkLoop[i] + 2 || u == null || !u.getOrders().isEmpty()) {
                            done = false;
                        }
                    }
                    if (!logged[0] && arriveLoop[2] >= 0 && loop >= arriveLoop[2] + 3 && unit[2] != null) {
                        boolean stayed = !unit[2].getOrders().isEmpty()
                                         && unit[2].getOrders().get(0).getTargetedUnitTag()
                                                   .map(x -> x.getValue() == targetTag[0]).orElse(false);
                        var tr = new LinkedHashMap<String, Object>();
                        tr.put("trial", trialsDone[0]);
                        tr.put("plannedRem", plannedRem[0]);
                        tr.put("aArriveLoop", arriveLoop[0]);
                        tr.put("bArriveLoop", arriveLoop[1]);
                        tr.put("tArriveLoop", arriveLoop[2]);
                        tr.put("stayed", stayed);
                        trials.add(tr);
                        logged[0] = true;
                        System.out.printf("[Arrive-%s] trial %d planned rem %d: A arrives %d, T arrives %d -> %s%n",
                                          name, trialsDone[0], plannedRem[0], arriveLoop[0], arriveLoop[2],
                                          stayed ? "STAY" : "LEAVE");
                    }
                    if (walkers > 0 && walkAt >= 0) {
                        // Timed walkers: each arrives trace.walkat loops after A arrives.
                        for (int w = 0; w < walkerTags.size(); w++) {
                            if (!walkerSent[w] && loop >= walkSendAt[w]) {
                                gather(walkerTags.get(w));
                                walkerSent[w] = true;
                            }
                        }
                    } else if (walkers > 0 && !walkersSent[0] && sentLoop[2] >= 0 && loop >= sentLoop[2] + walkLag) {
                        var cmds = new ArrayList<ResolvedCommand>();
                        for (long w : walkerTags) {
                            cmds.add(ResolvedCommand.targetUnit(
                                    com.github.ocraft.s2client.protocol.unit.Tag.of(w), Abilities.HARVEST_GATHER,
                                    targetTag[0]));
                        }
                        transport.sendActions(cmds);
                        walkersSent[0] = true;
                    }
                    if (trialCount == 1 && endLoop[0] < 0) {
                        if (arriveLoop[2] >= 0) {
                            endLoop[0] = arriveLoop[2] + 80;
                        } else if (sentLoop[2] >= 0 && loop > sentLoop[2] + 300) {
                            endLoop[0] = loop;
                        }
                    }
                    if (done) {
                        trialActive[0]   = false;
                        nextTrialLoop[0] = loop + 10;
                        trialsDone[0]++;
                        if (trialsDone[0] >= trialCount) {endLoop[0] = loop + 20;}
                    }
                }

                // The abandoned-patch option: the last filler mines its patch once, and on delivering is
                // sent (gather, not MOVE) to the previous filler's patch. Its first patch then has no
                // worker tied to it but has been mined.
                if (abandonTag[0] >= 0 && !abandonDone[0]) {
                    Unit ab = probes.get(abandonTag[0]);
                    if (carrying(ab)) {
                        abandonCarried[0] = true;
                    } else if (abandonCarried[0] && ab != null) {
                        transport.sendActions(List.of(ResolvedCommand.targetUnit(
                                com.github.ocraft.s2client.protocol.unit.Tag.of(abandonTag[0]),
                                Abilities.HARVEST_GATHER, abandonTo[0])));
                        abandonDone[0] = true;
                    }
                }

                // Mineral contents of every patch and the town hall's harvester count, per loop.
                var pm = new LinkedHashMap<String, Object>();
                pm.put("gameLoop", loop);
                var minerals = new LinkedHashMap<Long, Integer>();
                for (var u : allUnits) {
                    if (!(u.getType() instanceof Units type)) {continue;}
                    if (MINERAL_FIELDS.contains(type) && thPos[0] != null
                        && Math.hypot(u.getPosition().getX() - thPos[0][0], u.getPosition().getY() - thPos[0][1]) < 15) {
                        minerals.put(u.getTag().getValue(), u.getMineralContents().orElse(null));
                    }
                    if (u.getAlliance() == Alliance.SELF && type == Units.PROTOSS_NEXUS) {
                        pm.put("assignedHarvesters", u.getAssignedHarvesters().orElse(null));
                    }
                }
                pm.put("minerals", minerals);
                // SC2's own unit order. The raw response lists units in SC2's order, which the client
                // library's unit set does not keep: tags of the probes and of this base's patches in
                // the order SC2 lists them on this loop, and whether the whole list ascends by tag.
                var     rawOrder     = new ArrayList<Long>();
                boolean rawAscending = true;
                long    prevRawTag   = Long.MIN_VALUE;
                int     rawCount     = 0;
                for (var ru : transport.requestObservation().getObservation().getRawData().getUnitsList()) {
                    long rt = ru.getTag();
                    if (rt < prevRawTag) {rawAscending = false;}
                    prevRawTag = rt;
                    rawCount++;
                    if (probes.containsKey(rt) || minerals.containsKey(rt)) {rawOrder.add(rt);}
                }
                pm.put("rawOrder", rawOrder);
                pm.put("rawAscendingByTag", rawAscending);
                pm.put("rawCount", rawCount);
                if (loop < commandLoop[0] + 20) {
                    // Is that order a property of the loop, or of the request? Ask again on the same loop.
                    var again = new ArrayList<Long>();
                    for (var ru : transport.requestObservation().getObservation().getRawData().getUnitsList()) {
                        long rt = ru.getTag();
                        if (probes.containsKey(rt) || minerals.containsKey(rt)) {again.add(rt);}
                    }
                    pm.put("rawOrderSameOnSecondRequest", again.equals(rawOrder));
                }
                patchObs.add(pm);

                for (var u : probes.values()) {
                    var m = new LinkedHashMap<String, Object>();
                    m.put("gameLoop", loop);
                    m.put("tag", u.getTag().getValue());
                    m.put("x", u.getPosition().getX());
                    m.put("y", u.getPosition().getY());
                    m.put("facing", u.getFacing());
                    m.put("carrying", carrying(u));
                    m.put("orderCount", u.getOrders().size());
                    // Everything else the observation carries for a unit, for finding a deciding field.
                    m.put("buffs", u.getBuffs().stream().map(String::valueOf).sorted().toList());
                    m.put("buffDurationRemain", u.getBuffDurationRemain().orElse(null));
                    m.put("buffDurationMax", u.getBuffDurationMax().orElse(null));
                    m.put("weaponCooldown", u.getWeaponCooldown().orElse(null));
                    m.put("active", u.getActive().orElse(null));
                    m.put("shield", u.getShield().orElse(null));
                    m.put("engagedTargetTag", u.getEngagedTargetTag().map(x -> x.getValue()).orElse(null));
                    var allOrders = new ArrayList<Map<String, Object>>();
                    for (var od : u.getOrders()) {
                        var om = new LinkedHashMap<String, Object>();
                        om.put("ability", String.valueOf(od.getAbility()));
                        om.put("targetTag", od.getTargetedUnitTag().map(x -> x.getValue()).orElse(null));
                        om.put("progress", od.getProgress().orElse(null));
                        allOrders.add(om);
                    }
                    m.put("orders", allOrders);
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
        out.put("links", links);
        out.put("aLeave", aLeave);
        out.put("bySlot", bySlot);
        out.put("slotOrder", slotOrder);
        out.put("abandonTag", abandonTag[0]);
        out.put("abandonTo", abandonTo[0]);
        out.put("patchObservations", patchObs);
        out.put("walkers", walkerTags);
        out.put("fillers", fillerPatch);
        out.put("createLoop", createLoop[0]);
        out.put("commandLoop", commandLoop[0]);
        out.put("thPosition", thPos[0]);
        out.put("patchPositions", basePatches);
        out.put("trials", trials);
        out.put("totalObservations", obsList.size());
        out.put("observations", obsList);

        var outPath = ProfilerRecordingWriter.write(transport.removeOpponent, name, thPos[0], out, enemyTypesSeen);
        System.out.printf("[Arrive-%s] Wrote %d observations, %d trials to %s%n", name, obsList.size(), trials.size(), outPath);
    }
}
