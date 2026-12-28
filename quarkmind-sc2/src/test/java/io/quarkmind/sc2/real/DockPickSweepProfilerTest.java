package io.quarkmind.sc2.real;

import com.github.ocraft.s2client.protocol.data.Abilities;
import com.github.ocraft.s2client.protocol.data.Units;
import com.github.ocraft.s2client.protocol.observation.Observation;
import com.github.ocraft.s2client.protocol.observation.raw.ObservationRaw;
import com.github.ocraft.s2client.protocol.response.ResponseGameInfo;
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
 * Refs #840 — which patch a probe picks when it leaves an occupied dock, as a function of the point
 * on the dock outline where it arrives. Many arrivals in one game.
 *
 * One keeper probe mines the origin patch and nothing else is mining, so every other patch has no
 * worker. For each spawn point in the points file a test probe is created there, sent to the origin
 * patch so that it arrives a few loops after the keeper has started a harvest (it then leaves), and
 * is removed with a debug kill two loops after it arrives, before the next one is created. No MOVE
 * order is ever issued. When a patch's points are done the keeper is removed and a new keeper is
 * created for the next patch.
 *
 *   -Dpick.file=PATH   lines "patchIndex x y" (patch index by town-hall distance; x y in the top
 *                      base's frame, mirrored in y at the bottom base). Lines for one patch must be
 *                      together. Lines starting with # are skipped.
 *   -Dpick.name=NAME   output file stem
 *   -Dpick.offset=N    loops after the keeper's arrival that the test probe is timed to arrive (default 10)
 *   -Dpick.keeper=x,y  keeper spawn point, top base's frame (default 127.6,162.4)
 *   -Dpick.skipbase=top|bottom  end at once, writing nothing, if the game starts on that base (the
 *                      start base cannot be chosen; this avoids recording the same base twice)
 *   -Dpick.rank=N      read SC2's ranking of the patches from each point (default 0 = off): after every
 *                      pick the patch just picked is held for the following arrivals at the same point,
 *                      until N patches are held. A held patch gets a fresh probe of its own, timed to
 *                      start harvesting just before the test probe arrives (so it has well over 25 loops
 *                      left), which is removed once it has finished that harvest and walked off.
 *   -Dpick.hold=a,b    patches held from the first arrival at every point (with -Dpick.rank at least as large;
 *                      equal to their number: one arrival per point)
 *   -Dpick.holdoffset=N loops after the keeper's arrival that the holding probes are timed to arrive (default -4).
 *                      At about -100 the holding probes have finished and gone when the test probe arrives:
 *                      the patches are then passed over because they were mined recently, with nobody at them.
 *   -Dpick.gap=N       loops to wait before the first arrival at a new point, so that no patch still counts
 *                      as recently mined (default 0)
 *   -Dpick.pathfrom=x,y  on the arrival loop also ask SC2 for its path distances to every patch from the test
 *                      probe and from this fixed point (top base's frame); stored per trial as "paths"
 *   -Dpick.pylon=x,y,N create a pylon at this point (top base's frame) before every second block of N points and
 *                      remove it before the others; stored per trial as "pylon"
 *
 * A test probe that is already inside the outline of the patch it picked starts harvesting there at
 * once; it is left to finish before it is removed, because removing it mid-harvest makes the next
 * arrival avoid that patch.
 *
 * The arrival is timed from an estimate of the walk; an arrival that does not leave (the keeper was
 * away or nearly finished) is repeated with the walk time just measured. Per-loop rows are kept
 * from 14 loops before each arrival until the test probe is gone, with SC2's own unit list order.
 * Everything in the analysis is read from those rows; the trial list is a convenience.
 */
@Tag("sc2")
class DockPickSweepProfilerTest {

    private static final Set<Units> MINERAL_FIELDS = Set.of(
            Units.NEUTRAL_MINERAL_FIELD, Units.NEUTRAL_MINERAL_FIELD750,
            Units.NEUTRAL_RICH_MINERAL_FIELD, Units.NEUTRAL_RICH_MINERAL_FIELD750);

    /** TorchesAIE_v4: the two start town halls are at y 159.5 and 48.5. */
    private static final float MIRROR_Y = 208f;

    private enum KeeperState {NONE, CREATING, MINING, RETIRING}

    private enum TestState {IDLE, CREATING, WAITING, WALKING, ARRIVED, FINISHING, KILLING}

    /** Spawn point of the holding probe per patch index, top base's frame: a short unobstructed walk to the dock. */
    private static final float[][] HOLD_SPAWN = {
            {124.68f, 163.14f}, {128.14f, 159.12f}, {128.13f, 161.71f}, {123.14f, 166.96f},
            {127.12f, 164.46f}, {126.72f, 163.00f}, {128.42f, 160.50f}, {128.17f, 162.80f}};

    /** A probe that keeps one patch occupied for one arrival of the test probe. */
    private static final class Holder {
        int     patchIndex, sendAt, createLoop = -1, sentLoop = -1, arriveLoop = -1;
        long    patchTag, tag = -1;
        boolean killed;
    }

    @Test
    void recordPickSweep() throws Exception {
        assumeTrue(QuarkusSC2Transport.isSC2Available(),
                   "StarCraft II not installed — skipping live SC2 test");

        String name   = System.getProperty("pick.name", "sweep");
        int    offset = Integer.getInteger("pick.offset", 10);
        int    rank       = Integer.getInteger("pick.rank", 0);
        int    holdOffset = Integer.getInteger("pick.holdoffset", -4);
        int    freshGap   = Integer.getInteger("pick.gap", 0);
        List<Integer> preset = new ArrayList<>();
        for (String h : System.getProperty("pick.hold", "").split(",")) {
            if (!h.isBlank()) {preset.add(Integer.parseInt(h.trim()));}
        }
        String[] py = System.getProperty("pick.pylon", "").split(",");
        float[] pylonAt = py.length == 3 ? new float[]{Float.parseFloat(py[0].trim()), Float.parseFloat(py[1].trim())} : null;
        int     pylonEvery = py.length == 3 ? Integer.parseInt(py[2].trim()) : 0;
        String[] pf = System.getProperty("pick.pathfrom", "").split(",");
        float[] pathFrom = pf.length == 2 ? new float[]{Float.parseFloat(pf[0].trim()), Float.parseFloat(pf[1].trim())} : null;
        var sendSync = QuarkusSC2Transport.class.getDeclaredMethod(
                "sendSync", SC2APIProtocol.Sc2Api.Request.class, java.time.Duration.class);
        sendSync.setAccessible(true);
        String skipBase = System.getProperty("pick.skipbase", "");
        String[] kp   = System.getProperty("pick.keeper", "127.6,162.4").split(",");
        float  keeperX = Float.parseFloat(kp[0].trim()), keeperY = Float.parseFloat(kp[1].trim());

        // Points grouped by patch, in file order.
        List<Integer>       groupPatch  = new ArrayList<>();
        List<List<float[]>> groupPoints = new ArrayList<>();
        for (String line : java.nio.file.Files.readAllLines(java.nio.file.Path.of(System.getProperty("pick.file")))) {
            String s = line.trim();
            if (s.isEmpty() || s.startsWith("#")) {continue;}
            String[] f = s.split("\\s+");
            int      p = Integer.parseInt(f[0]);
            if (groupPatch.isEmpty() || groupPatch.get(groupPatch.size() - 1) != p) {
                groupPatch.add(p);
                groupPoints.add(new ArrayList<>());
            }
            groupPoints.get(groupPoints.size() - 1).add(new float[]{Float.parseFloat(f[1]), Float.parseFloat(f[2])});
        }
        assertFalse(groupPatch.isEmpty(), "points file has no points");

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
        List<Map<String, Object>> patchObs       = new ArrayList<>();
        List<Map<String, Object>> trials         = new ArrayList<>();
        List<Map<String, Object>> keepers        = new ArrayList<>();
        Map<Long, float[]>        patchPositions = new LinkedHashMap<>();
        List<Long>                basePatches    = new ArrayList<>();
        float[][]                 thPos          = {null};
        List<Integer>             enemyKillLoops = new ArrayList<>();
        int[]                     lastLoop       = {0};
        Set<String>               enemyTypesSeen = new java.util.HashSet<>();

        transport.runGameLoop(new SC2FrameCallback() {
            int     loopCount;
            boolean cleared;
            boolean bottom;

            KeeperState kState = KeeperState.NONE;
            int         group;
            long        keeperTag = -1, targetTag = -1;
            float[]     patchPos  = new float[2];
            int         kCreateLoop, kCommandLoop;
            boolean     kWasAt, kWasCarry;
            List<Integer> kArrivals = new ArrayList<>(), kCarryOn = new ArrayList<>();
            Map<String, Object> keeperRec;

            TestState tState = TestState.IDLE;
            int       point, attempt, knownTravel = -1;
            int       sendAt = -1, plannedK = -1;
            long      tTag   = -1;
            int       tCreateLoop, tSentLoop, tArriveLoop;
            float     spawnX, spawnY;
            Long      picked;
            List<Map<String, Object>> frameRows = new ArrayList<>();
            List<Map<String, Object>> framePm   = new ArrayList<>();

            final List<Long>            pylonTags    = new ArrayList<>();
            int                         pylonPoint   = -1;
            Map<String, Object>         paths;
            final List<Integer>         held         = new ArrayList<>(preset);
            final List<Holder>          holders      = new ArrayList<>();
            final List<Holder>          trialHolders = new ArrayList<>();
            final Map<Integer, Integer> holdTravel   = new HashMap<>();

            @Override
            public void onGameStart(ResponseGameInfo info) {}

            private float my(float y) {return bottom ? MIRROR_Y - y : y;}

            private boolean carrying(Unit u) {
                return u != null && u.getBuffs().stream().anyMatch(b -> b.toString().contains("CARRY"));
            }

            private Long target(Unit u) {
                if (u == null || u.getOrders().isEmpty()) {return null;}
                return u.getOrders().get(0).getTargetedUnitTag().map(x -> x.getValue()).orElse(null);
            }

            private double gapTo(long patch, float x, float y) {
                float[] c  = patchPositions.get(patch);
                double  dx = Math.max(Math.abs(x - c[0]) - 1.0, 0);
                double  dy = Math.max(Math.abs(y - c[1]) - 0.5, 0);
                return Math.hypot(dx, dy) - 0.375;
            }

            private double gap(float x, float y) {return gapTo(targetTag, x, y);}

            private boolean atDockOf(Unit u, long patch) {
                if (u == null || carrying(u)) {return false;}
                Long t = target(u);
                if (t == null || t != patch) {return false;}
                return gapTo(patch, u.getPosition().getX(), u.getPosition().getY()) <= 0;
            }

            private boolean atDock(Unit u) {return atDockOf(u, targetTag);}

            /** Carrying and walked off the patch: a probe removed any earlier leaves the patch marked busy for the next arrival. */
            private boolean leftWithCargo(Unit u, long patch) {
                return carrying(u) && gapTo(patch, u.getPosition().getX(), u.getPosition().getY()) > 0.3;
            }

            /** The probe nearest to a requested spawn point that is not yet known to be the keeper, the test probe or a holder. */
            private long newProbeNear(Map<Long, Unit> probes, float x, float y) {
                long   best  = -1;
                double bestD = 2.5;
                for (var e : probes.entrySet()) {
                    long tag = e.getKey();
                    if (tag == keeperTag || tag == tTag || holders.stream().anyMatch(h -> h.tag == tag)) {continue;}
                    float  ux = e.getValue().getPosition().getX(), uy = e.getValue().getPosition().getY();
                    double d  = Math.hypot(ux - x, uy - y);
                    // SC2 moves a created unit aside when the point is taken, so the match is not exact; a probe that is
                    // nearer to another point still waiting for its probe belongs to that one.
                    boolean other = holders.stream().anyMatch(h -> h.createLoop >= 0 && h.tag < 0
                            && Math.hypot(ux - HOLD_SPAWN[h.patchIndex][0], uy - my(HOLD_SPAWN[h.patchIndex][1])) < d - 1e-6);
                    if (tState == TestState.CREATING) {
                        float[] w = groupPoints.get(group).get(point);
                        other |= Math.hypot(ux - w[0], uy - my(w[1])) < d - 1e-6;
                    }
                    if (!other && d < bestD) {
                        bestD = d;
                        best  = tag;
                    }
                }
                return best;
            }

            private void stepHolders(int loop, Map<Long, Unit> probes) throws InterruptedException {
                for (var it = holders.iterator(); it.hasNext(); ) {
                    Holder h  = it.next();
                    float  hx = HOLD_SPAWN[h.patchIndex][0], hy = my(HOLD_SPAWN[h.patchIndex][1]);
                    if (h.createLoop < 0) {
                        if (loop >= h.sendAt - 5) {
                            create(hx, hy);
                            h.createLoop = loop;
                        }
                        continue;
                    }
                    if (h.tag < 0) {
                        h.tag = newProbeNear(probes, hx, hy);
                        if (h.tag < 0 && loop > h.createLoop + 10) {it.remove();}
                        continue;
                    }
                    Unit u = probes.get(h.tag);
                    if (u == null) {
                        it.remove();
                        continue;
                    }
                    if (h.sentLoop < 0) {
                        if (loop >= h.sendAt) {
                            gather(h.tag, h.patchTag);
                            h.sentLoop = loop;
                        }
                        continue;
                    }
                    if (h.arriveLoop < 0 && atDockOf(u, h.patchTag)) {
                        h.arriveLoop = loop;
                        holdTravel.put(h.patchIndex, loop - h.sentLoop);
                    }
                    if (!h.killed && (leftWithCargo(u, h.patchTag) || loop > h.sentLoop + 200)) {
                        kill(h.tag);
                        h.killed = true;
                    }
                }
            }

            private void killHolders() throws InterruptedException {
                for (Holder h : holders) {if (h.tag >= 0) {kill(h.tag);}}
                holders.clear();
            }

            private void create(float x, float y) throws InterruptedException {create(84, x, y);}

            /** Adds the pylon before every second block of points and removes it before the others; once per point. */
            private void stepPylon() throws InterruptedException {
                if (pylonAt == null || pylonPoint == point) {return;}
                pylonPoint = point;
                boolean want = (point / pylonEvery) % 2 == 1;
                if (want && pylonTags.isEmpty()) {create(60, pylonAt[0], my(pylonAt[1]));}
                if (!want) {for (long tag : pylonTags) {kill(tag);}}
            }

            private void create(int unitType, float x, float y) throws InterruptedException {
                transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                        .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                          .setCreateUnit(SC2APIProtocol.Debug.DebugCreateUnit.newBuilder()
                                                                 .setUnitType(unitType)
                                                                 .setOwner(1)
                                                                 .setQuantity(1)
                                                                 .setPos(SC2APIProtocol.Common.Point2D.newBuilder()
                                                                                 .setX(x).setY(y).build())
                                                                 .build())
                                          .build())
                        .build());
            }

            private void kill(long... tags) throws InterruptedException {
                var kb = SC2APIProtocol.Debug.DebugKillUnit.newBuilder();
                for (long t : tags) {if (t >= 0) {kb.addTag(t);}}
                if (kb.getTagCount() == 0) {return;}
                transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                        .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder().setKillUnit(kb.build()).build())
                        .build());
            }

            private void gather(long tag) throws InterruptedException {gather(tag, targetTag);}

            private void gather(long tag, long patch) throws InterruptedException {
                transport.sendActions(List.of(ResolvedCommand.targetUnit(
                        com.github.ocraft.s2client.protocol.unit.Tag.of(tag), Abilities.HARVEST_GATHER, patch)));
            }

            /**
             * SC2's own path distances at this moment from the test probe's position ("pos"), from the test probe by
             * tag ("tag") and from the fixed point ("fix"), to ten points per patch: the centre, the point where the
             * straight line from the start meets the 2x1 footprint grown by 0.4, and eight points round the footprint
             * at 0.4. Names are in the top base's frame. The query does not step the game. 0 = SC2 has no path.
             */
            private Map<String, Object> pathDistances(Unit u) throws InterruptedException {
                var    rq    = SC2APIProtocol.Query.RequestQuery.newBuilder();
                var    keys  = new ArrayList<String[]>();
                float  up    = bottom ? -1f : 1f;
                double hx    = 1.4, hy = 0.9;
                String[] names = {"c", "l", "w", "e", "s", "n", "sw", "se", "nw", "ne"};
                int[][]  side  = {null, null, {-1, 0}, {1, 0}, {0, -1}, {0, 1}, {-1, -1}, {1, -1}, {-1, 1}, {1, 1}};
                for (String from : List.of("pos", "tag", "fix")) {
                    float sx = from.equals("fix") ? pathFrom[0] : u.getPosition().getX();
                    float sy = from.equals("fix") ? my(pathFrom[1]) : u.getPosition().getY();
                    for (int p = 0; p < basePatches.size(); p++) {
                        float[] c = patchPositions.get(basePatches.get(p));
                        for (int i = 0; i < names.length; i++) {
                            double ex = c[0], ey = c[1];
                            if (i == 1) {
                                double ux = sx - c[0], uy = sy - c[1];
                                double t  = Math.min(1.0, Math.min(hx / Math.max(Math.abs(ux), 1e-9), hy / Math.max(Math.abs(uy), 1e-9)));
                                ex += ux * t;
                                ey += uy * t;
                            } else if (i > 1) {
                                ex += side[i][0] * hx;
                                ey += side[i][1] * up * hy;
                            }
                            var q = SC2APIProtocol.Query.RequestQueryPathing.newBuilder().setEndPos(
                                    SC2APIProtocol.Common.Point2D.newBuilder().setX((float) ex).setY((float) ey).build());
                            if (from.equals("tag")) {
                                q.setUnitTag(u.getTag().getValue());
                            } else {
                                q.setStartPos(SC2APIProtocol.Common.Point2D.newBuilder().setX(sx).setY(sy).build());
                            }
                            rq.addPathing(q.build());
                            keys.add(new String[]{from, "p" + p, names[i]});
                        }
                    }
                }
                var out = new LinkedHashMap<String, Object>();
                try {
                    var resp = (SC2APIProtocol.Sc2Api.Response) sendSync.invoke(
                            transport, SC2APIProtocol.Sc2Api.Request.newBuilder().setQuery(rq.build()).build(),
                            java.time.Duration.ofSeconds(20));
                    var d = resp.getQuery().getPathingList();
                    for (int i = 0; i < keys.size(); i++) {
                        out.put(String.join(".", keys.get(i)), d.get(i).getDistance());
                    }
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
                return out;
            }

            private void closeKeeper(int loop) {
                if (keeperRec != null) {
                    keeperRec.put("arrivals", new ArrayList<>(kArrivals));
                    keeperRec.put("carryOn", new ArrayList<>(kCarryOn));
                    keeperRec.put("endLoop", loop);
                    keeperRec = null;
                }
            }

            private void flushFrames() {
                for (int i = 0; i < frameRows.size(); i++) {
                    int l = (Integer) frameRows.get(i).get("gameLoop");
                    if (tArriveLoop >= 0 && l >= tArriveLoop - 14) {obsList.add(frameRows.get(i));}
                }
                for (var pm : framePm) {
                    int l = (Integer) pm.get("gameLoop");
                    if (tArriveLoop >= 0 && l >= tArriveLoop - 14) {patchObs.add(pm);}
                }
                frameRows.clear();
                framePm.clear();
            }

            @Override
            public void onStep(Observation obs) throws InterruptedException {
                ObservationRaw raw    = obs.getRaw().orElseThrow();
                int            loop   = loopCount++;
                var            probes = new HashMap<Long, Unit>();
                pylonTags.clear();
                for (var u : raw.getUnits()) {
                    if (!(u.getType() instanceof Units type)) {continue;}
                    if (u.getAlliance() == Alliance.SELF && type == Units.PROTOSS_PYLON) {pylonTags.add(u.getTag().getValue());}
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

                if (!cleared) {
                    if (loop < 22) {return;}
                    var kb = SC2APIProtocol.Debug.DebugKillUnit.newBuilder();
                    for (var u : raw.getUnits()) {
                        if (!(u.getType() instanceof Units type)) {continue;}
                        if (u.getAlliance() == Alliance.ENEMY) {
                            enemyTypesSeen.add(type.toString());
                        }
                        if ((u.getAlliance() == Alliance.SELF && type == Units.PROTOSS_PROBE)
                            || u.getAlliance() == Alliance.ENEMY) {
                            kb.addTag(u.getTag().getValue());
                        }
                    }
                    if (kb.getTagCount() > 0) {
                        transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                                .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder().setKillUnit(kb.build()).build())
                                .build());
                    }
                    cleared = true;
                    return;
                }
                // The computer opponent's units are removed whenever they come into view, so that a
                // long run is not ended by its attack.
                var enemies = new ArrayList<Long>();
                for (var u : raw.getUnits()) {
                    if (u.getAlliance() == Alliance.ENEMY) {
                        enemies.add(u.getTag().getValue());
                        if (u.getType() instanceof Units et) { enemyTypesSeen.add(et.toString()); }
                    }
                }
                if (!enemies.isEmpty()) {
                    long[] et = new long[enemies.size()];
                    for (int i = 0; i < et.length; i++) {et[i] = enemies.get(i);}
                    kill(et);
                    enemyKillLoops.add(loop);
                }
                if (loop < 44 || thPos[0] == null) {return;}
                if (basePatches.isEmpty()) {
                    bottom = thPos[0][1] < 100;
                    if (skipBase.equals(bottom ? "bottom" : "top")) {
                        // The start base is not chosen by the caller; a run on a base already recorded ends here.
                        System.out.printf("[Pick-%s] %s base, skipped as asked%n", name, skipBase);
                        throw new InterruptedException("Done recording");
                    }
                    var near = new ArrayList<Long>();
                    for (var e : patchPositions.entrySet()) {
                        if (Math.hypot(e.getValue()[0] - thPos[0][0], e.getValue()[1] - thPos[0][1]) < 15) {near.add(e.getKey());}
                    }
                    near.sort(java.util.Comparator.comparingDouble((Long t) -> Math.hypot(
                            patchPositions.get(t)[0] - thPos[0][0], patchPositions.get(t)[1] - thPos[0][1])).thenComparingLong(t -> t));
                    basePatches.addAll(near);
                }

                // ---- keeper ----
                if (kState == KeeperState.NONE) {
                    if (group >= groupPatch.size()) {throw new InterruptedException("Done recording");}
                    if (!probes.isEmpty()) {return;}
                    create(keeperX, my(keeperY));
                    kCreateLoop = loop;
                    kState      = KeeperState.CREATING;
                    return;
                }
                if (kState == KeeperState.CREATING) {
                    if (probes.size() != 1 || loop < kCreateLoop + 2) {return;}
                    keeperTag   = probes.keySet().iterator().next();
                    targetTag   = basePatches.get(groupPatch.get(group));
                    patchPos[0] = patchPositions.get(targetTag)[0];
                    patchPos[1] = patchPositions.get(targetTag)[1];
                    gather(keeperTag);
                    kCommandLoop = loop;
                    kArrivals.clear();
                    kCarryOn.clear();
                    kWasAt    = false;
                    kWasCarry = false;
                    keeperRec = new LinkedHashMap<>();
                    keeperRec.put("patchIndex", groupPatch.get(group));
                    keeperRec.put("patchTag", targetTag);
                    keeperRec.put("keeperTag", keeperTag);
                    keeperRec.put("commandLoop", loop);
                    keepers.add(keeperRec);
                    kState = KeeperState.MINING;
                    System.out.printf("[Pick-%s] loop %d: keeper %d -> patch %d (%s base)%n",
                                      name, loop, keeperTag, groupPatch.get(group), bottom ? "bottom" : "top");
                    return;
                }
                if (kState == KeeperState.RETIRING) {
                    if (probes.isEmpty()) {
                        kState = KeeperState.NONE;
                    } else if (loop % 20 == 0) {
                        // A created probe that was never recognised would otherwise be waited for without end.
                        for (long tag : probes.keySet()) {kill(tag);}
                    }
                    return;
                }

                Unit k = probes.get(keeperTag);
                if (k == null) {throw new InterruptedException("Done recording");}
                boolean kAt = atDock(k), kCarry = carrying(k);
                if (kAt && !kWasAt) {kArrivals.add(loop);}
                if (kCarry && !kWasCarry) {kCarryOn.add(loop);}
                kWasAt    = kAt;
                kWasCarry = kCarry;
                Long kTarget = target(k);
                boolean bounced = !kCarry && kTarget != null && kTarget != targetTag && basePatches.contains(kTarget);

                Unit t = tTag >= 0 ? probes.get(tTag) : null;
                stepHolders(loop, probes);

                // ---- test probe ----
                var pts = groupPoints.get(group);
                switch (tState) {
                    case IDLE -> {
                        if (bounced) {
                            // The keeper is on its way to another patch: start this patch's keeper again.
                            kill(keeperTag);
                            killHolders();
                            closeKeeper(loop);
                            kState = KeeperState.RETIRING;
                            return;
                        }
                        if (sendAt < 0 && !holders.isEmpty()) {break;}
                        if (point >= pts.size()) {
                            kill(keeperTag);
                            closeKeeper(loop);
                            kState = KeeperState.RETIRING;
                            group++;
                            point = 0;
                            return;
                        }
                        stepPylon();
                        if (kArrivals.size() < 2) {break;}
                        int last = kArrivals.get(kArrivals.size() - 1), period = last - kArrivals.get(kArrivals.size() - 2);
                        if (sendAt < 0) {
                            float[] p = pts.get(point);
                            int travel = knownTravel > 0 ? knownTravel
                                    : (int) Math.round(9.5 + 7.8 * Math.max(gap(p[0], my(p[1])), 0));
                            trialHolders.clear();
                            int lead = travel - offset;
                            for (int q : held) {
                                Holder h = new Holder();
                                h.patchIndex = q;
                                h.patchTag   = basePatches.get(q);
                                // Until it is known the walk is estimated; kept here as the send loop relative to the keeper's arrival.
                                h.sendAt = holdOffset - holdTravel.getOrDefault(q, (int) Math.round(9.5 + 7.8 * Math.max(
                                        gapTo(h.patchTag, HOLD_SPAWN[q][0], my(HOLD_SPAWN[q][1])), 0)));
                                lead = Math.max(lead, -h.sendAt);
                                trialHolders.add(h);
                            }
                            int nextK = last + period;
                            while (nextK - lead < loop + 7) {nextK += period;}
                            while (held.isEmpty() && tArriveLoop >= 0 && nextK < tArriveLoop + freshGap) {nextK += period;}
                            sendAt   = nextK + offset - travel;
                            plannedK = nextK;
                            for (Holder h : trialHolders) {h.sendAt += nextK;}
                            holders.addAll(trialHolders);
                        }
                        if (loop >= sendAt - 5) {
                            float[] p = pts.get(point);
                            create(p[0], my(p[1]));
                            tCreateLoop = loop;
                            tState      = TestState.CREATING;
                        }
                    }
                    case CREATING -> {
                        tTag = newProbeNear(probes, pts.get(point)[0], my(pts.get(point)[1]));
                        if (tTag >= 0) {
                            var sp = probes.get(tTag).getPosition();
                            spawnX      = sp.getX();
                            spawnY      = sp.getY();
                            tSentLoop   = -1;
                            tArriveLoop = -1;
                            picked      = null;
                            tState      = TestState.WAITING;
                        } else if (loop > tCreateLoop + 10) {
                            System.out.printf("[Pick-%s] loop %d: point %d was not created, skipped%n", name, loop, point);
                            point++;
                            sendAt = -1;
                            tState = TestState.IDLE;
                        }
                    }
                    case WAITING -> {
                        if (loop >= sendAt) {
                            gather(tTag);
                            tSentLoop = loop;
                            tState    = TestState.WALKING;
                        }
                    }
                    case WALKING -> {
                        if (atDock(t)) {
                            tArriveLoop = loop;
                            tState      = TestState.ARRIVED;
                            paths       = pathFrom == null ? null : pathDistances(t);
                        } else if (loop > tSentLoop + 200 || t == null) {
                            kill(tTag);
                            tState = TestState.KILLING;
                        }
                    }
                    case ARRIVED -> {
                        if (loop >= tArriveLoop + 2) {
                            Long tgt = target(t);
                            picked = (tgt != null && tgt != targetTag) ? tgt : null;
                            if (picked != null && atDockOf(t, picked)) {
                                tState = TestState.FINISHING;
                            } else {
                                kill(tTag);
                                tState = TestState.KILLING;
                            }
                        }
                    }
                    case FINISHING -> {
                        if (t == null || (picked != null && leftWithCargo(t, picked)) || loop > tArriveLoop + 160) {
                            kill(tTag);
                            tState = TestState.KILLING;
                        }
                    }
                    case KILLING -> {}
                }

                if (bounced && tState != TestState.KILLING) {
                    // The test probe took the dock and the keeper was sent elsewhere: start this patch's keeper again.
                    kill(tTag);
                    tState = TestState.KILLING;
                    picked = null;
                }

                // ---- per-loop rows while a test probe is walking or at the dock ----
                if (tState == TestState.WALKING || tState == TestState.ARRIVED || tState == TestState.KILLING) {
                    var pm       = new LinkedHashMap<String, Object>();
                    var rawOrder = new ArrayList<Long>();
                    pm.put("gameLoop", loop);
                    for (var ru : transport.requestObservation().getObservation().getRawData().getUnitsList()) {
                        long rt = ru.getTag();
                        if (probes.containsKey(rt) || basePatches.contains(rt)) {rawOrder.add(rt);}
                    }
                    pm.put("rawOrder", rawOrder);
                    framePm.add(pm);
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
                        }
                        frameRows.add(m);
                    }
                }

                if (tState == TestState.KILLING && !probes.containsKey(tTag)) {
                    var tr = new LinkedHashMap<String, Object>();
                    tr.put("patchIndex", groupPatch.get(group));
                    tr.put("patchTag", targetTag);
                    tr.put("point", point);
                    tr.put("attempt", attempt);
                    tr.put("reqX", pts.get(point)[0]);
                    tr.put("reqY", pts.get(point)[1]);
                    tr.put("spawnX", spawnX);
                    tr.put("spawnY", spawnY);
                    tr.put("tTag", tTag);
                    tr.put("keeperTag", keeperTag);
                    tr.put("createLoop", tCreateLoop);
                    tr.put("sentLoop", tSentLoop);
                    tr.put("arriveLoop", tArriveLoop);
                    tr.put("plannedKeeperArrive", plannedK);
                    tr.put("keeperArrive", kArrivals.isEmpty() ? null : kArrivals.get(kArrivals.size() - 1));
                    tr.put("pickedTag", picked);
                    tr.put("keeperBounced", bounced);
                    if (rank > 0) {
                        var hs = new ArrayList<Map<String, Object>>();
                        for (Holder h : trialHolders) {
                            var hm = new LinkedHashMap<String, Object>();
                            hm.put("patchIndex", h.patchIndex);
                            hm.put("patchTag", h.patchTag);
                            hm.put("tag", h.tag);
                            hm.put("sentLoop", h.sentLoop);
                            hm.put("arriveLoop", h.arriveLoop);
                            hs.add(hm);
                        }
                        tr.put("holders", hs);
                    }
                    if (pylonAt != null) {tr.put("pylon", !pylonTags.isEmpty());}
                    if (paths != null) {tr.put("paths", paths);}
                    paths = null;
                    trials.add(tr);
                    flushFrames();
                    System.out.printf("[Pick-%s] patch %d point %d attempt %d: spawn (%.3f, %.3f) arrive %d (keeper %s) -> %s%n",
                                      name, groupPatch.get(group), point, attempt, spawnX, spawnY, tArriveLoop,
                                      tr.get("keeperArrive"), picked == null ? "no pick" : "p" + basePatches.indexOf(picked));
                    int walked = tArriveLoop >= 0 && tSentLoop >= 0 ? tArriveLoop - tSentLoop : -1;
                    int pi     = picked == null ? -1 : basePatches.indexOf(picked);
                    if (rank > 0 && pi >= 0 && !held.contains(pi) && held.size() < rank) {
                        // Same point again with the patch just picked held as well.
                        held.add(pi);
                        attempt     = 0;
                        knownTravel = walked;
                    } else if ((pi >= 0 && !held.contains(pi)) || attempt >= (held.isEmpty() ? 3 : 2)) {
                        point++;
                        held.clear();
                        held.addAll(preset);
                        attempt     = 0;
                        knownTravel = -1;
                    } else {
                        attempt++;
                        knownTravel = walked;
                    }
                    sendAt = -1;
                    tTag   = -1;
                    tState = TestState.IDLE;
                    if (bounced) {
                        kill(keeperTag);
                        killHolders();
                        closeKeeper(loop);
                        kState = KeeperState.RETIRING;
                    }
                }

                if (loop > 400000) {throw new InterruptedException("Done recording");}
            }

            @Override
            public void onGameEnd(GameResult result) {
                // A run that ends early (the game ended, or the keeper is gone) still keeps its keeper record.
                closeKeeper(loopCount);
                lastLoop[0] = loopCount;
                System.out.printf("[Pick-%s] ended at loop %d, patch group %d of %d, point %d%n",
                                  name, loopCount, group, groupPatch.size(), point);
            }
        });

        while (!transport.isRunning()) {Thread.sleep(50);}
        while (transport.isRunning()) {Thread.sleep(100);}

        assertFalse(trials.isEmpty(), "Should have recorded trials");

        var base = new LinkedHashMap<Long, float[]>();
        for (long t : basePatches) {base.put(t, patchPositions.get(t));}

        var out = new LinkedHashMap<String, Object>();
        out.put("scenario", name);
        out.put("map", "TorchesAIE_v4");
        out.put("offset", offset);
        out.put("rank", rank);
        out.put("holdOffset", holdOffset);
        out.put("gap", freshGap);
        out.put("thPosition", thPos[0]);
        out.put("patchPositions", base);
        out.put("patchOrder", basePatches);
        out.put("keepers", keepers);
        out.put("enemyKillLoops", enemyKillLoops);
        out.put("lastLoop", lastLoop[0]);
        out.put("trials", trials);
        out.put("patchObservations", patchObs);
        out.put("totalObservations", obsList.size());
        out.put("observations", obsList);

        var outPath = ProfilerRecordingWriter.write(transport.removeOpponent, name, thPos[0], out, enemyTypesSeen);
        System.out.printf("[Pick-%s] Wrote %d observations, %d trials to %s%n", name, obsList.size(), trials.size(), outPath);
    }
}
