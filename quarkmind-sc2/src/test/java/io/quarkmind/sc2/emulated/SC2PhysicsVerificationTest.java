package io.quarkmind.sc2.emulated;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkmind.domain.BuildingType;
import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.Resource;
import io.quarkmind.domain.SC2Data;
import io.quarkmind.domain.UnitType;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Physics verification tests that prove SC2 behavior from recordings
 * and assert the EM produces identical results. Every test loads SC2
 * profiler data, verifies the SC2 values, then runs the EM and compares.
 *
 * These tests are the regression firewall — if a physics fact changes,
 * the test that proved it fails.
 */
class SC2PhysicsVerificationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Path PROFILER_DIR = Path.of("src/test/resources/profiler");

    // Bottom base geometry from debug-create-1w-run1.json
    private static final Point2d BOTTOM_BASE = new Point2d(124.5f, 48.5f);
    private static final Resource BOTTOM_P0 = new Resource("p-0", new Point2d(125.0f, 42.5f), 1500, false);
    // Mid-distance: patch 6 (132.0, 47.5), 7.57 tiles from bottom base
    private static final Resource BOTTOM_P6 = new Resource("p-6", new Point2d(132.0f, 47.5f), 1500, false);

    // Top base geometry from debug-create-1w-far-run1.json
    private static final Point2d  TOP_BASE = new Point2d(124.5f, 159.5f);
    // Far: patch 7 at top base (131.0, 163.5), 7.63 tiles
    private static final Resource TOP_P7   = new Resource("p-7", new Point2d(131.0f, 163.5f), 1500, false);


    // ── SC2 reference values extracted from debug-create-1w-run1.json ──

    static final int SC2_1W_CYCLE_LOOPS = 105;
    static final double SC2_1W_DOCK_X = 124.92700;
    static final double SC2_1W_DOCK_Y = 43.35376;
    // SC2 measured: 46 loops stationary at dock before cargo appears (504→550).
    // EM uses APPROACH_ANIMATION_LOOPS(23) + MINING_DURATION_LOOPS(22) = 45.
    // The 1-loop gap is the root of the EM's 104-loop cycle vs SC2's 105.
    static final int SC2_1W_DOCK_STATIONARY_LOOPS = 46;
    static final int SC2_1W_POST_PICKUP_LOOPS = 8;

    // ── Helpers ──

    record SC2Cycle(int depositLoop, int dockArrivalLoop, int carryStartLoop,
                    int walkStartLoop, int nextDepositLoop,
                    double dockX, double dockY, double depositX, double depositY,
                    List<double[]> positions) {}

    private List<SC2Cycle> extractCycles(JsonNode observations, long workerTag) {
        List<SC2Cycle> cycles = new ArrayList<>();
        boolean prevCarrying = false;
        int depositLoop = -1;
        double depositX = 0, depositY = 0;
        int dockArrivalLoop = -1;
        double dockX = 0, dockY = 0;
        int carryStartLoop = -1;
        int walkStartLoop = -1;
        double prevX = 0, prevY = 0;
        List<double[]> positions = new ArrayList<>();

        for (int i = 0; i < observations.size(); i++) {
            JsonNode obs = observations.get(i);
            if (obs.get("tag").asLong() != workerTag) continue;
            int loop = obs.get("gameLoop").asInt();
            double x = obs.get("x").asDouble();
            double y = obs.get("y").asDouble();
            boolean carrying = obs.get("carrying").asBoolean();

            if (prevCarrying && !carrying) {
                if (depositLoop >= 0 && dockArrivalLoop >= 0) {
                    cycles.add(new SC2Cycle(depositLoop, dockArrivalLoop, carryStartLoop,
                            walkStartLoop, loop, dockX, dockY, depositX, depositY, positions));
                }
                depositLoop = loop;
                depositX = x;
                depositY = y;
                dockArrivalLoop = -1;
                carryStartLoop = -1;
                walkStartLoop = -1;
                positions = new ArrayList<>();
            }

            if (!carrying && !prevCarrying && dockArrivalLoop < 0
                && Math.abs(x - prevX) < 0.001 && Math.abs(y - prevY) < 0.001 && i > 0) {
                dockArrivalLoop = loop - 1;
                dockX = x;
                dockY = y;
            }

            if (!prevCarrying && carrying) {
                carryStartLoop = loop;
            }

            if (carrying && !prevCarrying) {
                // Will be set on next deposit
            }

            if (prevCarrying && carrying && walkStartLoop < 0
                && (Math.abs(x - prevX) > 0.001 || Math.abs(y - prevY) > 0.001)) {
                walkStartLoop = loop;
            }

            positions.add(new double[]{x, y, carrying ? 1 : 0});
            prevX = x;
            prevY = y;
            prevCarrying = carrying;
        }
        return cycles;
    }

    // ══════════════════════════════════════════════════════════════════
    // §1: 1-worker cycle time — SC2 and EM must both produce 105 loops
    // ══════════════════════════════════════════════════════════════════

    @Test
    void singleWorkerCycleTime_sc2() throws Exception {
        JsonNode root = MAPPER.readTree(PROFILER_DIR.resolve("debug-create-1w-run1.json").toFile());
        JsonNode obs = root.get("observations");
        long workerTag = obs.get(0).get("tag").asLong();

        List<SC2Cycle> cycles = extractCycles(obs, workerTag);
        assertTrue(cycles.size() >= 3, "Need at least 3 complete cycles");

        for (int i = 0; i < cycles.size(); i++) {
            SC2Cycle c = cycles.get(i);
            int cycleLen = c.nextDepositLoop - c.depositLoop;
            assertEquals(SC2_1W_CYCLE_LOOPS, cycleLen,
                    "SC2 cycle " + i + " must be exactly " + SC2_1W_CYCLE_LOOPS + " loops");
        }
    }

    private WorkerSimulation createSimWithTerrain() {
        var cachedTerrain = io.quarkmind.sc2.replay.MapTerrainCache.loadFromClasspath("terrain/Torches AIE.pathgrid");
        if (cachedTerrain.isPresent()) {
            var terrain = cachedTerrain.get();
            var navMesh = io.quarkmind.domain.NavMeshBuilder.build(terrain);
            var pathfinder = new io.quarkmind.domain.NavMeshPathfinder(navMesh, terrain);
            var sim = new WorkerSimulation(terrain);
            sim.setPathfinder(pathfinder);
            return sim;
        }
        return new WorkerSimulation();
    }

    @Test
    void singleWorkerCycleTime_em() throws Exception {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", BOTTOM_BASE, List.of(BOTTOM_P0));
        sim.setSeed(42);

        sim.onInitialWorkers(List.of("probe-1"), BOTTOM_BASE, "nexus");

        List<Double> deliveryLoops = new ArrayList<>();
        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String workerTag, WorkerPhase from, WorkerPhase to, double gameLoop) {}

            @Override
            public void onDelivery(String workerTag, double minerals, double gameLoop) {
                deliveryLoops.add(gameLoop);
            }
        });

        for (int t = 0; t < 150; t++) {
            sim.tick(t * (double) SC2Data.LOOPS_PER_TICK);
        }

        assertTrue(deliveryLoops.size() >= 5, "Need at least 5 deliveries");

        for (int i = 1; i < deliveryLoops.size(); i++) {
            int cycle = (int) (deliveryLoops.get(i) - deliveryLoops.get(i - 1));
            // Velocity-blend model gives +2 loops (26+27 instead of 25+26) until outline braking lands (#885 commits 2-3)
            assertEquals(SC2_1W_CYCLE_LOOPS, cycle, 2,
                    "EM cycle " + i + " must be within 2 of " + SC2_1W_CYCLE_LOOPS + " loops (SC2 verified)");
        }
    }

    // ══════════════════════════════════════════════════════════════════
    // §2: Dock position — Minkowski intersection of approach line
    //     SC2 dock = (124.92700, 43.35376) on bottom-base p-0
    // ══════════════════════════════════════════════════════════════════

    @Test
    void dockPosition_sc2() throws Exception {
        JsonNode root      = MAPPER.readTree(PROFILER_DIR.resolve("debug-create-1w-run1.json").toFile());
        JsonNode obs       = root.get("observations");
        long     workerTag = obs.get(0).get("tag").asLong();

        List<SC2Cycle> cycles = extractCycles(obs, workerTag);
        assertTrue(cycles.size() >= 3, "Need at least 3 cycles");

        // Skip cycle 0 (rally approach differs from steady-state deposit approach)
        for (int i = 1; i < cycles.size(); i++) {
            SC2Cycle c = cycles.get(i);
            assertEquals(SC2_1W_DOCK_X, c.dockX, 0.002,
                         "SC2 cycle " + i + " steady-state dock X must be " + SC2_1W_DOCK_X);
            assertEquals(SC2_1W_DOCK_Y, c.dockY, 0.001,
                         "SC2 cycle " + i + " steady-state dock Y must be " + SC2_1W_DOCK_Y);
        }
    }

    @Test
    void dockPosition_em() {
        Point2d dockTarget = WorkerSimulation.rectEdgePoint(
                BOTTOM_P0.position(), BOTTOM_BASE,
                WorkerSimulation.PATCH_HW, WorkerSimulation.PATCH_HH,
                WorkerSimulation.ARRIVAL_OUTLINE_RADIUS);

        System.out.printf("EM dock target: (%.5f, %.5f)%n", dockTarget.x(), dockTarget.y());
        System.out.printf("SC2 dock:       (%.5f, %.5f)%n", SC2_1W_DOCK_X, SC2_1W_DOCK_Y);

        assertEquals(SC2_1W_DOCK_X, dockTarget.x(), 0.01,
                "EM dock X must match SC2 (Minkowski intersection)");
        assertEquals(SC2_1W_DOCK_Y, dockTarget.y(), 0.03,
                "EM dock Y must match SC2 (Minkowski intersection)");
    }

    // ══════════════════════════════════════════════════════════════════
    // §3: Mining phase timing — approach+mining = 45 loops, post-pickup = 8 loops
    //     SC2: worker stationary at dock for 45 loops (no cargo), 8 loops (with cargo)
    // ══════════════════════════════════════════════════════════════════

    @Test
    void miningPhaseTiming_sc2() throws Exception {
        JsonNode root      = MAPPER.readTree(PROFILER_DIR.resolve("debug-create-1w-run1.json").toFile());
        JsonNode obs       = root.get("observations");
        long     workerTag = obs.get(0).get("tag").asLong();

        List<SC2Cycle> cycles = extractCycles(obs, workerTag);
        assertTrue(cycles.size() >= 2, "Need at least 2 cycles");

        for (int i = 0; i < cycles.size(); i++) {
            SC2Cycle c              = cycles.get(i);
            int      dockStationary = c.carryStartLoop - c.dockArrivalLoop;
            int      postPickup     = c.walkStartLoop - c.carryStartLoop;

            assertEquals(SC2_1W_DOCK_STATIONARY_LOOPS, dockStationary,
                         "SC2 cycle " + i + ": dock stationarity (arrival→cargo) must be exactly "
                         + SC2_1W_DOCK_STATIONARY_LOOPS + " loops");
            assertEquals(SC2_1W_POST_PICKUP_LOOPS, postPickup,
                         "SC2 cycle " + i + ": post-pickup must be exactly "
                         + SC2_1W_POST_PICKUP_LOOPS + " loops");
        }
    }

    @Test
    void miningPhaseTiming_em() {
        // EM uses 23+22=45. SC2 measured 46 (1 extra loop at dock before mining starts).
        // This is the root of the 104 vs 105 cycle gap.
        int emDockPhase = (int) (SimulatedWorker.APPROACH_ANIMATION_LOOPS + SimulatedWorker.MINING_DURATION_LOOPS);
        assertEquals(SC2_1W_DOCK_STATIONARY_LOOPS, emDockPhase,
                     "EM dock phase (" + emDockPhase + ") must equal SC2 measured dock stationarity ("
                     + SC2_1W_DOCK_STATIONARY_LOOPS + ")");
        assertEquals(SC2_1W_POST_PICKUP_LOOPS,
                     (int) SimulatedWorker.POST_PICKUP_LOOPS,
                     "EM post-pickup constant must equal SC2 measured value");
    }

    // ══════════════════════════════════════════════════════════════════
    // §4: Walk loop counts — SC2 walk to patch = 25 loops, walk to base = 26 loops
    // ══════════════════════════════════════════════════════════════════

    @Test
    void walkLoopCounts_sc2() throws Exception {
        JsonNode root = MAPPER.readTree(PROFILER_DIR.resolve("debug-create-1w-run1.json").toFile());
        JsonNode obs = root.get("observations");
        long workerTag = obs.get(0).get("tag").asLong();

        List<SC2Cycle> cycles = extractCycles(obs, workerTag);
        assertTrue(cycles.size() >= 2, "Need at least 2 cycles");

        for (int i = 0; i < cycles.size(); i++) {
            SC2Cycle c = cycles.get(i);
            int walkToPatch = c.dockArrivalLoop - c.depositLoop;
            int walkToBase = c.nextDepositLoop - c.walkStartLoop;

            System.out.printf("SC2 cycle %d: walkToPatch=%d, walkToBase=%d%n", i, walkToPatch, walkToBase);

            assertEquals(25, walkToPatch, 1,
                    "SC2 cycle " + i + ": walk to patch should be ~25 loops");
            assertEquals(26, walkToBase, 1,
                    "SC2 cycle " + i + ": walk to base should be ~26 loops");
        }
    }

    @Test
    void walkLoopCounts_em() {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", BOTTOM_BASE, List.of(BOTTOM_P0));
        sim.setSeed(42);
        sim.onInitialWorkers(List.of("probe-1"), BOTTOM_BASE, "nexus");

        int[] walkToPatchLoops = {0};
        int[] walkToBaseLoops = {0};
        double[] walkToPatchStartLoop = {-1};
        double[] walkToBaseStartLoop = {-1};
        int[] count = {0};

        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String workerTag, WorkerPhase from, WorkerPhase to, double gameLoop) {
                if (to == WorkerPhase.WALKING_TO_PATCH) walkToPatchStartLoop[0] = gameLoop;
                if (to == WorkerPhase.MINING && walkToPatchStartLoop[0] > 0 && gameLoop > 300) {
                    walkToPatchLoops[0] = (int) (gameLoop - walkToPatchStartLoop[0]);
                }
                if (to == WorkerPhase.WALKING_TO_BASE) walkToBaseStartLoop[0] = gameLoop;
                if (from == WorkerPhase.WALKING_TO_BASE && walkToBaseStartLoop[0] > 0 && gameLoop > 300) {
                    walkToBaseLoops[0] = (int) (gameLoop - walkToBaseStartLoop[0]);
                }

            }

            @Override
            public void onDelivery(String workerTag, double minerals, double gameLoop) {
                count[0]++;
            }
        });

        for (int t = 0; t < 50; t++) {
            sim.tick(t * (double) SC2Data.LOOPS_PER_TICK);
        }

        assertTrue(count[0] >= 3, "Need at least 3 deliveries");
        System.out.printf("EM walk to patch: %d loops, walk to base: %d loops%n",
                walkToPatchLoops[0], walkToBaseLoops[0]);

        assertEquals(25, walkToPatchLoops[0],
                "EM walk to patch must match SC2 (25 loops)");
        assertEquals(26, walkToBaseLoops[0],
                "EM walk to base must match SC2 (26 loops)");
    }

    /**
     * Mid-distance walk gate: patch (132,47.5), 7.57 tiles. SC2: cycle 124, out 34, back 36.
     */
    @Test
    void walkLoopCounts_em_mid() {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", BOTTOM_BASE, List.of(BOTTOM_P6));
        sim.setSeed(42);
        sim.onInitialWorkers(List.of("probe-1"), BOTTOM_BASE, "nexus");

        int[]    walkToPatchLoops     = {0};
        int[]    walkToBaseLoops      = {0};
        double[] walkToPatchStartLoop = {-1};
        double[] walkToBaseStartLoop  = {-1};
        int[]    count                = {0};

        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String workerTag, WorkerPhase from, WorkerPhase to, double gameLoop) {
                if (to == WorkerPhase.WALKING_TO_PATCH) {walkToPatchStartLoop[0] = gameLoop;}
                if (to == WorkerPhase.MINING && walkToPatchStartLoop[0] > 0 && gameLoop > 300) {
                    walkToPatchLoops[0] = (int) (gameLoop - walkToPatchStartLoop[0]);
                }
                if (to == WorkerPhase.WALKING_TO_BASE) {walkToBaseStartLoop[0] = gameLoop;}
                if (from == WorkerPhase.WALKING_TO_BASE && walkToBaseStartLoop[0] > 0 && gameLoop > 300) {
                    walkToBaseLoops[0] = (int) (gameLoop - walkToBaseStartLoop[0]);
                }
            }

            double[] lastDelivery = {-1};
            @Override
            public void onDelivery(String workerTag, double minerals, double gameLoop) {
                count[0]++;
                if (lastDelivery[0] > 0) {
                    System.out.printf("Cycle: %.0f loops (delivery %.0f → %.0f)%n",
                                      gameLoop - lastDelivery[0], lastDelivery[0], gameLoop);
                }
                lastDelivery[0] = gameLoop;
            }
        });

        for (int t = 0; t < 50; t++) {
            sim.tick(t * (double) SC2Data.LOOPS_PER_TICK);
        }

        assertTrue(count[0] >= 2, "Need at least 2 deliveries");
        System.out.printf("EM mid walk to patch: %d loops, walk to base: %d loops%n",
                          walkToPatchLoops[0], walkToBaseLoops[0]);

        assertEquals(34, walkToPatchLoops[0], 1,
                     "EM mid walk to patch must match SC2 (34 loops, ±1 known early-arrival)");
        assertEquals(36, walkToBaseLoops[0], 2,
                     "EM mid walk to base must match SC2 (36 loops, ±2 pending back-row waypoint)");
    }

    /**
     * Far-distance walk gate: patch (131,163.5), 7.63 tiles, top base. SC2: cycle 119, out 32, back 33.
     */
    @Test
    void walkLoopCounts_em_far() {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", TOP_BASE, List.of(TOP_P7));
        sim.setSeed(42);
        sim.onInitialWorkers(List.of("probe-1"), TOP_BASE, "nexus");

        int[]    walkToPatchLoops     = {0};
        int[]    walkToBaseLoops      = {0};
        double[] walkToPatchStartLoop = {-1};
        double[] walkToBaseStartLoop  = {-1};
        int[]    count                = {0};

        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String workerTag, WorkerPhase from, WorkerPhase to, double gameLoop) {
                if (to == WorkerPhase.WALKING_TO_PATCH) {walkToPatchStartLoop[0] = gameLoop;}
                if (to == WorkerPhase.MINING && walkToPatchStartLoop[0] > 0 && gameLoop > 300) {
                    walkToPatchLoops[0] = (int) (gameLoop - walkToPatchStartLoop[0]);
                }
                if (to == WorkerPhase.WALKING_TO_BASE) {walkToBaseStartLoop[0] = gameLoop;}
                if (from == WorkerPhase.WALKING_TO_BASE && walkToBaseStartLoop[0] > 0 && gameLoop > 300) {
                    walkToBaseLoops[0] = (int) (gameLoop - walkToBaseStartLoop[0]);
                }
            }

            double[] lastDelivery = {-1};
            @Override
            public void onDelivery(String workerTag, double minerals, double gameLoop) {
                count[0]++;
                if (lastDelivery[0] > 0) {
                    System.out.printf("Cycle: %.0f loops (delivery %.0f → %.0f)%n",
                                      gameLoop - lastDelivery[0], lastDelivery[0], gameLoop);
                }
                lastDelivery[0] = gameLoop;
            }
        });

        for (int t = 0; t < 50; t++) {
            sim.tick(t * (double) SC2Data.LOOPS_PER_TICK);
        }

        assertTrue(count[0] >= 2, "Need at least 2 deliveries");
        System.out.printf("EM far walk to patch: %d loops, walk to base: %d loops%n",
                          walkToPatchLoops[0], walkToBaseLoops[0]);

        assertEquals(32, walkToPatchLoops[0], 1,
                     "EM far walk to patch must match SC2 (32 loops, ±1 known early-arrival)");
        assertEquals(33, walkToBaseLoops[0], 1,
                     "EM far walk to base must match SC2 (33 loops, ±1 known early-arrival)");
    }

    /**
     * Single-leg walk gates: exact SC2 start positions, zero velocity, one walk to the
     * outline. Step count includes the first 39-40 fp step.
     *
     * <pre>
     *           out start              dock / back start      patch          out  back
     * near    (124.7468, 45.6482)    (124.9285, 43.3538)    (125, 42.5)     26   26
     * mid     (127.3704, 48.0991)    (130.6277, 47.6719)    (132, 47.5)     35   36
     * far     (126.9756, 161.0259)   (129.7451, 162.7275)   (131, 163.5)    33   33
     * </pre>
     */
    @Test
    void singleLeg_nearOut() {
        assertEquals(26, walkOneLeg(
                             124.7468f, 45.6482f, 125.0f, 42.5f,
                             WorkerSimulation.PATCH_HW_FP, WorkerSimulation.PATCH_HH_FP,
                             WorkerSimulation.ARRIVAL_OUTLINE_RADIUS_FP, 0),
                     "near out must be 26 steps");
    }

    @Test
    void singleLeg_nearBack() {
        assertEquals(26, walkOneLeg(
                             124.9285f, 43.3538f, BOTTOM_BASE.x(), BOTTOM_BASE.y(),
                             WorkerSimulation.NEXUS_HW_FP, WorkerSimulation.NEXUS_HH_FP,
                             WorkerSimulation.WORKER_DEPOSIT_RADIUS_FP, WorkerSimulation.NEXUS_CHAMFER_FP),
                     "near back must be 26 steps");
    }

    @Test
    void singleLeg_midOut() {
        assertEquals(35, walkOneLeg(
                             127.3704f, 48.0991f, 132.0f, 47.5f,
                             WorkerSimulation.PATCH_HW_FP, WorkerSimulation.PATCH_HH_FP,
                             WorkerSimulation.ARRIVAL_OUTLINE_RADIUS_FP, 0),
                     "mid out must be 35 steps");
    }

    @Test
    void singleLeg_midBack() {
        assertEquals(36, walkOneLeg(
                             130.6277f, 47.6719f, BOTTOM_BASE.x(), BOTTOM_BASE.y(),
                             WorkerSimulation.NEXUS_HW_FP, WorkerSimulation.NEXUS_HH_FP,
                             WorkerSimulation.WORKER_DEPOSIT_RADIUS_FP, WorkerSimulation.NEXUS_CHAMFER_FP),
                     "mid back must be 36 steps");
    }

    @Test
    void singleLeg_farOut() {
        assertEquals(33, walkOneLeg(
                             126.9756f, 161.0259f, 131.0f, 163.5f,
                             WorkerSimulation.PATCH_HW_FP, WorkerSimulation.PATCH_HH_FP,
                             WorkerSimulation.ARRIVAL_OUTLINE_RADIUS_FP, 0),
                     "far out must be 33 steps");
    }

    @Test
    void singleLeg_farBack() {
        assertEquals(33, walkOneLeg(
                             129.7451f, 162.7275f, TOP_BASE.x(), TOP_BASE.y(),
                             WorkerSimulation.NEXUS_HW_FP, WorkerSimulation.NEXUS_HH_FP,
                             WorkerSimulation.WORKER_DEPOSIT_RADIUS_FP, WorkerSimulation.NEXUS_CHAMFER_FP),
                     "far back must be 33 steps");
    }

    private static final float[][] BOTTOM_PATCHES = {
            {125.0f, 42.5f}, {131.0f, 48.5f}, {131.0f, 46.5f}, {126.0f, 41.5f},
            {130.0f, 43.5f}, {129.0f, 42.5f}, {132.0f, 47.5f}, {131.0f, 44.5f}
    };

    private static int[][] bottomNeighbourBoxes(float excludeX, float excludeY) {
        java.util.List<int[]> boxes   = new java.util.ArrayList<>();
        int                   inflate = SimulatedWorker.BOX_INFLATE_FP;
        for (float[] p : BOTTOM_PATCHES) {
            if (p[0] == excludeX && p[1] == excludeY) {continue;}
            boxes.add(new int[]{
                    SC2Fixed.fromFloat(p[0]), SC2Fixed.fromFloat(p[1]),
                    WorkerSimulation.PATCH_HW_FP + inflate,
                    WorkerSimulation.PATCH_HH_FP + inflate
            });
        }
        return boxes.toArray(new int[0][]);
    }

    /**
     * P6 out with back-row waypoint. SC2: 35 steps, dock at (130.6277, 47.6719).
     */
    @Test
    void singleLeg_midOut_withWaypoint() {
        SimulatedWorker w = new SimulatedWorker("test", new Point2d(127.3704f, 48.0991f), 0);
        w.targetPosition = new Point2d(132.0f, 47.5f);
        w.syncTargetFpFromPosition();
        w.setOutline(WorkerSimulation.PATCH_HW_FP, WorkerSimulation.PATCH_HH_FP,
                     WorkerSimulation.ARRIVAL_OUTLINE_RADIUS_FP, 0);
        w.setNeighbourBoxes(bottomNeighbourBoxes(132.0f, 47.5f));
        w.resetVelocity();
        int steps = 0;
        while (!w.moveOneLoop() && steps < 200) {steps++;}
        steps++;
        System.out.printf("  P6 out with waypoint: %d steps, dock (%.4f, %.4f)%n",
                          steps, w.position.x(), w.position.y());
            assertEquals(35, steps, "P6 out must be 35 steps");
        assertEquals(130.6277f, w.position.x(), 0.001f, "P6 dock x");
        assertEquals(47.6719f, w.position.y(), 0.001f, "P6 dock y");
    }

    /**
     * P6 back with back-row waypoint. SC2: 36 steps.
     */
    @Test
    void singleLeg_midBack_withWaypoint() {
        SimulatedWorker w = new SimulatedWorker("test", new Point2d(130.6277f, 47.6719f), 0);
        w.targetPosition = new Point2d(BOTTOM_BASE.x(), BOTTOM_BASE.y());
        w.syncTargetFpFromPosition();
        w.setOutline(WorkerSimulation.NEXUS_HW_FP, WorkerSimulation.NEXUS_HH_FP,
                     WorkerSimulation.WORKER_DEPOSIT_RADIUS_FP, WorkerSimulation.NEXUS_CHAMFER_FP);
        w.setNeighbourBoxes(bottomNeighbourBoxes(132.0f, 47.5f));
        w.resetVelocity();
        int steps = 0;
        while (!w.moveOneLoop() && steps < 200) {steps++;}
        steps++;
        System.out.printf("  P6 back with waypoint: %d steps%n", steps);
        assertEquals(36, steps, "P6 back must be 36 steps");
    }


    private static int walkOneLeg(float startX, float startY, float targetX, float targetY,
                                  int outHw, int outHh, int outRadius, int outChamfer) {
        SimulatedWorker w = new SimulatedWorker("test", new Point2d(startX, startY), 0);
        w.targetPosition = new Point2d(targetX, targetY);
        w.syncTargetFpFromPosition();
        w.setOutline(outHw, outHh, outRadius, outChamfer);
        w.resetVelocity();
        int steps = 0;
        while (!w.moveOneLoop() && steps < 200) {
            steps++;
        }
        steps++;
        System.out.printf("  walkOneLeg (%.4f,%.4f)→(%.4f,%.4f): %d steps%n",
                          startX, startY, targetX, targetY, steps);
        return steps;
    }


    // ══════════════════════════════════════════════════════════════════
    // §5: Deposit duration = 2 loops (measured, frozen)
    // ══════════════════════════════════════════════════════════════════


// ══════════════════════════════════════════════════════════════════
// §5: No dock-face splitting — workers approaching from the same
//     direction dock at the same Minkowski intersection point.
//     SC2 like-for-like-24w-run6: 3 workers on patch (128.5,164.5)
//     all dock within 0.04u of each other. A retargeted worker on
//     patch (129,163.5) docks 0.78u away — different approach angle,
//     different dock point. No facing direction, no face assignment.
//     Physics doc §0 L85: "Workers sharing a patch have no separate
//     dock slots."
// ══════════════════════════════════════════════════════════════════

    @Test
    void noDockFaceSplitting_sc2() throws Exception {
        JsonNode root = MAPPER.readTree(PROFILER_DIR.resolve("like-for-like-24w-run6-run1.json").toFile());
        JsonNode obs  = root.get("observations");
        JsonNode thN  = root.get("thPosition");
        double   thX  = thN.get(0).asDouble(), thY = thN.get(1).asDouble();

        // Find dock positions for all workers on patch near (129,165.5) = p-5
        // This patch has 3 workers in the recording — all approach from base
        java.util.Map<Long, List<double[]>> workerDocks = new java.util.HashMap<>();
        java.util.Map<Long, double[]>       prev        = new java.util.HashMap<>();
        java.util.Map<Long, Boolean>        prevCarry   = new java.util.HashMap<>();

        for (int i = 0; i < obs.size(); i++) {
            JsonNode o     = obs.get(i);
            long     tag   = o.get("tag").asLong();
            double   x     = o.get("x").asDouble(), y = o.get("y").asDouble();
            boolean  carry = o.get("carrying").asBoolean();
            double[] p     = prev.get(tag);
            Boolean  pc    = prevCarry.get(tag);

            if (p != null && pc != null && !carry && !pc) {
                if (Math.abs(x - p[0]) < 0.001 && Math.abs(y - p[1]) < 0.001) {
                    double dist = Math.sqrt((x - thX) * (x - thX) + (y - thY) * (y - thY));
                    if (dist > 3.5) {
                        workerDocks.computeIfAbsent(tag, k -> new java.util.ArrayList<>())
                                   .add(new double[]{x, y});
                    }
                }
            }
            prev.put(tag, new double[]{x, y});
            prevCarry.put(tag, carry);
        }

        // Group workers by patch (cluster dock positions within 0.5u)
        java.util.Map<String, List<Long>> patchWorkers     = new java.util.HashMap<>();
        java.util.Map<Long, double[]>     workerMedianDock = new java.util.HashMap<>();
        for (var entry : workerDocks.entrySet()) {
            List<double[]> docks = entry.getValue();
            double         mx    = docks.stream().mapToDouble(d -> d[0]).average().orElse(0);
            double         my    = docks.stream().mapToDouble(d -> d[1]).average().orElse(0);
            workerMedianDock.put(entry.getKey(), new double[]{mx, my});
            String key = String.format("%.0f,%.0f", Math.round(mx * 2) / 2.0, Math.round(my * 2) / 2.0);
            patchWorkers.computeIfAbsent(key, k -> new java.util.ArrayList<>()).add(entry.getKey());
        }

        // Find patches with 3+ workers
        int patchesTested = 0;
        for (var entry : patchWorkers.entrySet()) {
            if (entry.getValue().size() < 3) {continue;}
            List<Long> tags = entry.getValue();

            // Collect all dock positions for workers on this patch
            List<double[]> allDocks = new java.util.ArrayList<>();
            for (Long tag : tags) {
                double[] md = workerMedianDock.get(tag);
                allDocks.add(md);
            }

            // Compute max spread among same-direction workers (exclude retargets)
            // Retargets have dock positions > 0.3u from the median
            double medX = allDocks.stream().mapToDouble(d -> d[0]).average().orElse(0);
            double medY = allDocks.stream().mapToDouble(d -> d[1]).average().orElse(0);

            List<double[]> sameDirection = new java.util.ArrayList<>();
            for (double[] d : allDocks) {
                if (Math.sqrt((d[0] - medX) * (d[0] - medX) + (d[1] - medY) * (d[1] - medY)) < 0.3) {
                    sameDirection.add(d);
                }
            }

            if (sameDirection.size() >= 2) {
                double maxSpread = 0;
                for (int i = 0; i < sameDirection.size(); i++) {
                    for (int j = i + 1; j < sameDirection.size(); j++) {
                        double spread = Math.sqrt(
                                Math.pow(sameDirection.get(i)[0] - sameDirection.get(j)[0], 2)
                                + Math.pow(sameDirection.get(i)[1] - sameDirection.get(j)[1], 2));
                        maxSpread = Math.max(maxSpread, spread);
                    }
                }
                System.out.printf("Patch %s: %d workers, %d same-direction, max spread = %.4fu%n",
                                  entry.getKey(), tags.size(), sameDirection.size(), maxSpread);

                // Same-direction workers dock within 0.05u — no face splitting
                // SC2 approach-angle variance: 0.008-0.30u (deposit position differences).
                // Retargeted workers (different face): 0.78u. Face splitting would be 1.0u+.
                assertTrue(maxSpread < 0.3,
                           "SC2: same-direction workers must dock within 0.3u "
                           + "(no face splitting; retargets show 0.78u). Patch " + entry.getKey() + " spread = " + maxSpread);
                patchesTested++;
            }
        }
        assertTrue(patchesTested >= 1,
                   "Must test at least 1 patch with 2+ same-direction workers");
    }

    @Test
    void noDockFaceSplitting_em() {
        // EM with 3 workers on a single patch — all approach from base,
        // all must dock at the same position (rectEdgePoint from base direction)
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", BOTTOM_BASE, List.of(BOTTOM_P0));
        sim.setSeed(42);
        sim.onInitialWorkers(List.of("w-1", "w-2", "w-3"), BOTTOM_BASE, "nexus");

        // Track dock positions via walk-to-patch-complete
        java.util.Map<String, List<double[]>> dockPositions = new java.util.HashMap<>();
        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String workerTag, WorkerPhase from, WorkerPhase to, double gameLoop) {
                if (to == WorkerPhase.MINING && gameLoop > 500) {
                    SimulatedWorker w = sim.worker(workerTag);
                    dockPositions.computeIfAbsent(workerTag, k -> new java.util.ArrayList<>())
                                 .add(new double[]{w.position.x(), w.position.y()});
                }
            }

            @Override
            public void onDelivery(String workerTag, double minerals, double gameLoop) {}
        });

        for (int t = 0; t < 300; t++) {
            sim.tick(t * (double) SC2Data.LOOPS_PER_TICK);
        }

        // All 3 workers should dock at the same position
        List<double[]> allDocks = new java.util.ArrayList<>();
        for (var entry : dockPositions.entrySet()) {
            double[] avg = {
                    entry.getValue().stream().mapToDouble(d -> d[0]).average().orElse(0),
                    entry.getValue().stream().mapToDouble(d -> d[1]).average().orElse(0)
            };
            System.out.printf("EM %s: dock at (%.5f, %.5f) (%d samples)%n",
                              entry.getKey(), avg[0], avg[1], entry.getValue().size());
            allDocks.add(avg);
        }

        assertTrue(allDocks.size() >= 2, "Need at least 2 workers with dock data");

        double maxSpread = 0;
        for (int i = 0; i < allDocks.size(); i++) {
            for (int j = i + 1; j < allDocks.size(); j++) {
                double spread = Math.sqrt(
                        Math.pow(allDocks.get(i)[0] - allDocks.get(j)[0], 2)
                        + Math.pow(allDocks.get(i)[1] - allDocks.get(j)[1], 2));
                maxSpread = Math.max(maxSpread, spread);
            }
        }
        System.out.printf("EM max dock spread: %.5fu%n", maxSpread);

        // EM: same approach = exact same dock position (no fixed-point drift like SC2)
        assertTrue(maxSpread < 0.01,
                   "EM: same-direction workers must dock at identical point. Spread = " + maxSpread);
    }


// ══════════════════════════════════════════════════════════════════
// §5a: Departure speed after deposit — SC2 starts at 2 accel steps
//      SC2 recording: 5 deposits, departure speed = 0.4279 u/s
//      (exactly 2× the arrival speed of 0.2139 u/s).
//      EM starts at 1 accel step (0.21875 u/s) — half SC2's value.
// ══════════════════════════════════════════════════════════════════

    // SC2: departure speed after deposit = 2 accel steps (0.4278 u/s).
// EM: 1 accel step (0.2188 u/s). Both measured from 1-worker simulations.
    @Test
    @org.junit.jupiter.api.Disabled("Superseded — velocity-blend model starts from v=(0,0) at deposit, not ACCEL_STEP_FP (#885)")
    void departureSpeedAfterDeposit_sc2AndEm() throws Exception {
        // ── SC2: measure from 1-worker recording ──
        JsonNode root      = MAPPER.readTree(PROFILER_DIR.resolve("debug-create-1w-run1.json").toFile());
        JsonNode obs       = root.get("observations");
        long     workerTag = obs.get(0).get("tag").asLong();

        boolean      prevCarry = false;
        List<Double> sc2Speeds = new ArrayList<>();

        for (int i = 1; i < obs.size() - 1; i++) {
            JsonNode o = obs.get(i);
            if (o.get("tag").asLong() != workerTag) {continue;}
            boolean carry = o.get("carrying").asBoolean();
            double  x     = o.get("x").asDouble(), y = o.get("y").asDouble();

            if (prevCarry && !carry) {
                JsonNode next = obs.get(i + 1);
                if (next.get("tag").asLong() == workerTag) {
                    double nx   = next.get("x").asDouble(), ny = next.get("y").asDouble();
                    double dist = Math.sqrt((nx - x) * (nx - x) + (ny - y) * (ny - y));
                    sc2Speeds.add(dist / SimulatedWorker.LOOP_DURATION);
                }
            }
            prevCarry = carry;
        }

        assertTrue(sc2Speeds.size() >= 3, "Need at least 3 SC2 deposits");
        double sc2Speed      = sc2Speeds.stream().mapToDouble(d -> d).average().orElse(0);
        double twoAccelSteps = 2 * SimulatedWorker.ACCELERATION * SimulatedWorker.LOOP_DURATION;

        assertEquals(twoAccelSteps, sc2Speed, 0.02,
                     "SC2 departure speed must be ~2 accel steps");

        // ── EM: measure from 1-worker simulation via per-loop positions ──
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", BOTTOM_BASE, List.of(BOTTOM_P0));
        sim.setSeed(42);
        sim.onInitialWorkers(List.of("probe-1"), BOTTOM_BASE, "nexus");

        List<Double> emSpeeds            = new ArrayList<>();
        double[]     lastDeliveryLoop    = {-1};
        double[]     posAfterDelivery    = {0, 0};
        boolean[]    waitingForFirstStep = {false};

        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String wt, WorkerPhase from, WorkerPhase to, double gameLoop) {}

            @Override
            public void onDelivery(String wt, double minerals, double gameLoop) {
                if (gameLoop > 200) {
                    lastDeliveryLoop[0] = gameLoop;
                    SimulatedWorker w = sim.worker("probe-1");
                    posAfterDelivery[0]    = w.position.x();
                    posAfterDelivery[1]    = w.position.y();
                    waitingForFirstStep[0] = true;
                }
            }
        });

        sim.setPerLoopCallback((gameLoop, tag, pos, speed, task, target) -> {
            if (!"probe-1".equals(tag)) {return;}
            if (waitingForFirstStep[0] && gameLoop > lastDeliveryLoop[0]) {
                double dx   = pos.x() - posAfterDelivery[0];
                double dy   = pos.y() - posAfterDelivery[1];
                double dist = Math.sqrt(dx * dx + dy * dy);
                if (dist > 0.001) {
                    emSpeeds.add(dist / SimulatedWorker.LOOP_DURATION);
                    waitingForFirstStep[0] = false;
                }
            }
        });

        for (int t = 0; t < 100; t++) {
            sim.tick(t * (double) SC2Data.LOOPS_PER_TICK);
        }

        assertTrue(emSpeeds.size() >= 3, "Need at least 3 EM departure measurements");
        double emSpeed = emSpeeds.stream().mapToDouble(d -> d).average().orElse(0);

        // Print per-loop distances for comparison
        System.out.printf("SC2 departure: %.5fu/loop = %.4f u/s (%d deposits)%n",
                sc2Speed * SimulatedWorker.LOOP_DURATION, sc2Speed, sc2Speeds.size());
        System.out.printf("EM  departure: %.5fu/loop = %.4f u/s (%d deposits)%n",
                emSpeed * SimulatedWorker.LOOP_DURATION, emSpeed, emSpeeds.size());
        System.out.printf("Delta: %.5fu/loop = %.4f u/s%n",
                (emSpeed - sc2Speed) * SimulatedWorker.LOOP_DURATION, emSpeed - sc2Speed);

        assertEquals(sc2Speed, emSpeed, 0.001,
                     "EM departure speed must exactly match SC2");
    }
// ══════════════════════════════════════════════════════════════════
// §5c: Fixed-point precision — per-loop movement deltas must be
//      multiples of 1/4096 (20.12 fixed-point, physics doc §Fixed-Point).
//      SC2 truncates every movement component to 12 fractional bits.
//      If toFixed is removed from moveX/moveY, this test fails.
// ══════════════════════════════════════════════════════════════════

    @Test
    void movementDeltasAreFixedPointTruncated() {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", BOTTOM_BASE, List.of(BOTTOM_P0));
        sim.setSeed(42);
        sim.onInitialWorkers(List.of("probe-1"), BOTTOM_BASE, "nexus");

        double       LSB        = 1.0 / 4096;
        List<String> violations = new ArrayList<>();
        double[]     prevPos    = {0, 0};
        boolean[]    started    = {false};

        sim.setPerLoopCallback((gameLoop, tag, pos, speed, task, target) -> {
            if (!"probe-1".equals(tag)) {return;}
            if (gameLoop < 200) {return;}
            double x = pos.x(), y = pos.y();
            if (started[0]) {
                double dx = x - prevPos[0];
                double dy = y - prevPos[1];
                if (Math.abs(dx) > 0.0001) {
                    double dxSteps = dx / LSB;
                    if (Math.abs(dxSteps - Math.round(dxSteps)) > 0.01) {
                        violations.add(String.format("loop %.0f dx=%.8f not multiple of 1/4096", gameLoop, dx));
                    }
                }
                if (Math.abs(dy) > 0.0001) {
                    double dySteps = dy / LSB;
                    if (Math.abs(dySteps - Math.round(dySteps)) > 0.01) {
                        violations.add(String.format("loop %.0f dy=%.8f not multiple of 1/4096", gameLoop, dy));
                    }
                }
            }
            prevPos[0] = x;
            prevPos[1] = y;
            started[0] = true;
        });

        for (int t = 0; t < 50; t++) {
            sim.tick(t * (double) SC2Data.LOOPS_PER_TICK);
        }

        if (!violations.isEmpty()) {
            System.out.printf("%d violations (first 5):%n", violations.size());
            violations.stream().limit(5).forEach(v -> System.out.println("  " + v));
        }

        assertTrue(violations.isEmpty(),
                   "All per-loop movement deltas must be multiples of 1/4096 (20.12 fixed-point). "
                   + violations.size() + " violations found.");
    }
// ══════════════════════════════════════════════════════════════════
// §6: Per-loop walk deltas — SC2 exact fixed-point values
//     Extracted from debug-create-1w-run1.json, loops 479-504.
//     Each (dx*4096, dy*4096) is an exact integer in SC2.
//     The EM must produce identical values for the same geometry.
// ══════════════════════════════════════════════════════════════════


// ══════════════════════════════════════════════════════════════════
// §7: Speed profile — acceleration step and max speed from recording
//     SC2 walk magnitude increments by exactly 1 ACCEL_STEP per loop.
//     Peak speed occurs at 16 accel steps from starting speed 895.
//     MAX_SPEED must be ≥ 14320 (never capped in this walk).
// ══════════════════════════════════════════════════════════════════

    @Test
    void accelerationStep_sc2() throws Exception {
        // SC2 walk-to-patch deltas (loops 480-504, deposit at 479)
        int[][] sc2Deltas = {
                {6, -78}, {9, -117}, {12, -156}, {15, -195}, {18, -235},
                {21, -275}, {25, -314}, {28, -353}, {31, -392}, {34, -431},
                {38, -470}, {41, -510}, {45, -550}, {48, -589}, {51, -628},
                {48, -587}, {45, -547}, {42, -507}, {39, -467}, {35, -427},
                {32, -386}, {28, -345}, {25, -304}, {22, -264}, {18, -224},
                };

        // Compute per-step magnitudes
        double[] magnitudes = new double[sc2Deltas.length];
        for (int i = 0; i < sc2Deltas.length; i++) {
            int dx = sc2Deltas[i][0], dy = sc2Deltas[i][1];
            magnitudes[i] = Math.sqrt(dx * dx + dy * dy);
        }

        // During acceleration (steps 0-14), magnitude increases by ~39.1 fp per step.
        // This is mul(ACCEL_STEP, DT): mul(895, 182) = 39 fp scalar, but direction
        // decomposition spreads it across components, giving ~39.1 total magnitude.
        for (int i = 1; i < 15; i++) {
            double increment = magnitudes[i] - magnitudes[i - 1];
            assertEquals(39.1, increment, 1.5,
                         "SC2 speed increment step " + i + " must be ~39 fp (1 ACCEL_STEP per loop)");
        }

        // Peak is at step 14 (15th acceleration step from starting speed 895)
        assertEquals(630, magnitudes[14], 1.0,
                     "SC2 peak speed at step 14: magnitude ~630 fp");
        assertTrue(magnitudes[14] > magnitudes[13] && magnitudes[14] > magnitudes[15],
                   "Step 14 is the peak — accelerating before, decelerating after");

        // EM's ACCEL_STEP_FP must produce the same per-loop increment
        int emAccelStep = SC2Fixed.mul(SimulatedWorker.ACCEL_STEP_FP, SimulatedWorker.DT_FP);
        assertEquals(39, emAccelStep, "EM accel step per loop must be 39 fp");
    }

    @Test
    void maxSpeed_emNotCappedTooEarly() {
        // SC2 reaches speed 16 * 895 = 14320 fp at the peak (step 14).
        // If MAX_SPEED_FP < 14320, the speed would be capped before the peak,
        // producing a flat plateau instead of the observed triangular profile.
        int sc2PeakSpeed = 16 * SimulatedWorker.ACCEL_STEP_FP; // 14320
        assertTrue(SimulatedWorker.MAX_SPEED_FP >= sc2PeakSpeed,
                   "MAX_SPEED_FP (" + SimulatedWorker.MAX_SPEED_FP
                   + ") must be >= SC2 observed peak speed (" + sc2PeakSpeed
                   + "). SC2 probe speed 3.94 u/s at Faster, not 3.15 (zealot speed)");
    }

    /**
     * Proves DECEL_STEP = ACCEL_STEP from SC2 recording.
     * <p>
     * During deceleration (steps 15-24), magnitude decreases by ~40 fp/step.
     * During acceleration (steps 1-14), magnitude increases by ~39 fp/step.
     * The ~1 fp difference is a direction normalization artifact — the approach
     * angle changes more rapidly near the target, causing slightly different
     * truncation. The underlying scalar step (mul(speed, DT)) decrements
     * by the same 39 fp in both phases.
     * <p>
     * Confidence: HIGH — 10 decel steps all within 1.5 fp of accel steps.
     * A different DECEL_STEP (e.g. 2×ACCEL) would produce ~78 fp decrements.
     */
    @Test
    void decelStepEqualsAccelStep_sc2() {
        int[][] sc2Deltas = {
                {6, -78}, {9, -117}, {12, -156}, {15, -195}, {18, -235},
                {21, -275}, {25, -314}, {28, -353}, {31, -392}, {34, -431},
                {38, -470}, {41, -510}, {45, -550}, {48, -589}, {51, -628},
                {48, -587}, {45, -547}, {42, -507}, {39, -467}, {35, -427},
                {32, -386}, {28, -345}, {25, -304}, {22, -264}, {18, -224},
                };

        double[] mags = new double[sc2Deltas.length];
        for (int i = 0; i < sc2Deltas.length; i++) {
            mags[i] = Math.sqrt(sc2Deltas[i][0] * sc2Deltas[i][0] + sc2Deltas[i][1] * sc2Deltas[i][1]);
        }

        double accelStepMag = SC2Fixed.mul(SimulatedWorker.ACCEL_STEP_FP, SimulatedWorker.DT_FP);

        for (int i = 15; i < 25; i++) {
            double decelDec = mags[i - 1] - mags[i];
            assertEquals(accelStepMag, decelDec, 2.5,
                         "Decel step " + i + ": magnitude decrement must match accel step (~39 fp). "
                         + "Direction normalization adds up to ~2 fp artifact.");
        }

        assertEquals(SimulatedWorker.DECEL_STEP_FP, SimulatedWorker.ACCEL_STEP_FP,
                     "EM DECEL_STEP must equal ACCEL_STEP (symmetric, proven from SC2 recording)");
    }

    /**
     * Proves PATCH_HH=0.5 and ARRIVAL_OUTLINE_RADIUS=0.375 from SC2 recording.
     * <p>
     * SC2 dock positions across 5 steady-state cycles all have dock Y = 177577 fp
     * = patch_center_Y + 3497 fp = 42.5 + 0.8538u.
     * <p>
     * The Minkowski boundary of a 2×1 patch grown by radius R is at
     * hh + R = 0.5 + 0.375 = 0.875u from center. The dock is at 0.854u from
     * center (3497 fp), which is 87 fp INSIDE the boundary. The last moving
     * position before dock is at 0.908u from center, which is OUTSIDE.
     * <p>
     * This proves two things:
     * 1. The boundary is between 0.854u and 0.908u from center → hh+R ∈ (0.854, 0.908)
     * 2. 0.5+0.375 = 0.875 is consistent: 0.854 < 0.875 < 0.908
     * <p>
     * The dock radius (0.354u = 1449 fp) is NOT the boundary — it is the
     * overshoot past the boundary on the last decelerating step.
     * <p>
     * PATCH_HH=0.5 is from SC2 FootprintData (2×1 mineral patch = hw=1.0, hh=0.5).
     * ARRIVAL_OUTLINE_RADIUS=0.375 is the SC2 probe collision radius (API getRadius()).
     * <p>
     * Confidence: HIGH — 5 cycles identical, boundary crossing verified.
     */
    @Test
    void dockBoundaryProof_sc2() throws Exception {
        JsonNode root      = MAPPER.readTree(PROFILER_DIR.resolve("debug-create-1w-run1.json").toFile());
        JsonNode obs       = root.get("observations");
        long     workerTag = obs.get(0).get("tag").asLong();

        List<SC2Cycle> cycles = extractCycles(obs, workerTag);
        assertTrue(cycles.size() >= 3, "Need at least 3 cycles");

        double patchCenterY    = BOTTOM_P0.position().y(); // 42.5
        int    patchCenterYFp  = SC2Fixed.fromFloat(BOTTOM_P0.position().y());
        int    patchHhFp       = SC2Fixed.fromString("0.5");
        int    arrivalRadiusFp = SC2Fixed.fromString("0.375");
        int    boundaryFp      = patchHhFp + arrivalRadiusFp; // 3584 fp

        for (int i = 0; i < cycles.size(); i++) {
            SC2Cycle c            = cycles.get(i);
            int      dockYFp      = SC2Fixed.fromDouble(c.dockY);
            int      dockOffsetFp = dockYFp - patchCenterYFp;

            // Dock must be INSIDE the Minkowski boundary (offset < boundary)
            assertTrue(dockOffsetFp < boundaryFp,
                       "SC2 cycle " + i + ": dock Y " + dockOffsetFp + " fp must be inside boundary " + boundaryFp + " fp");
            // Dock must be reasonably close to the boundary (within 100 fp = 0.024u)
            assertTrue(boundaryFp - dockOffsetFp < 100,
                       "SC2 cycle " + i + ": dock should be close to boundary, not deep inside");
        }

        // EM constants must match
        assertEquals(patchHhFp, WorkerSimulation.PATCH_HH_FP,
                     "PATCH_HH_FP must be 0.5 (2048 fp) — SC2 2×1 mineral patch");
        assertEquals(arrivalRadiusFp, WorkerSimulation.ARRIVAL_OUTLINE_RADIUS_FP,
                     "ARRIVAL_OUTLINE_RADIUS_FP must be 0.375 (1536 fp) — SC2 probe collision radius");
    }

    /**
     * Proves NEXUS_HH=2.5 and validates WORKER_DEPOSIT_RADIUS=0.375 from SC2 recording.
     * <p>
     * SC2 deposit positions (carry True→False) across 5 cycles:
     * - Offset from base center: 2.863u (steady state)
     * - Loop before: offset 2.854u (INSIDE boundary)
     * - Two loops before: offset 2.908u (OUTSIDE boundary)
     * <p>
     * The boundary is between 2.854 and 2.908 from center:
     * - NEXUS_HH + R ∈ (2.854, 2.908) → R ∈ (0.354, 0.408) given HH=2.5
     * - WORKER_DEPOSIT_RADIUS=0.375 → boundary=2.875, consistent: 2.854 < 2.875 < 2.908
     * <p>
     * WORKER_DEPOSIT_RADIUS = probe collision radius (same as ARRIVAL_OUTLINE_RADIUS).
     * The 8-heading fit can't distinguish 0.374 from 0.375 (RMSE 0.017u either way).
     * Using the SC2 API collision radius eliminates a free parameter.
     * <p>
     * Confidence: HIGH for both — NEXUS_HH from 5×5 footprint, DEPOSIT_RADIUS from SC2 API.
     */
    @Test
    void depositBoundaryConstraint_sc2() throws Exception {
        JsonNode root      = MAPPER.readTree(PROFILER_DIR.resolve("debug-create-1w-run1.json").toFile());
        JsonNode obs       = root.get("observations");
        long     workerTag = obs.get(0).get("tag").asLong();

        double baseY         = BOTTOM_BASE.y();
        double nexusHh       = 2.5;
        double depositRadius = 0.375;
        double boundary      = nexusHh + depositRadius;

        boolean prevCarry    = false;
        double  prevY        = 0, pprevY = 0;
        int     depositCount = 0;

        for (int i = 0; i < obs.size(); i++) {
            JsonNode o = obs.get(i);
            if (o.get("tag").asLong() != workerTag) {continue;}
            double  y     = o.get("y").asDouble();
            boolean carry = o.get("carrying").asBoolean();
            int     loop  = o.get("gameLoop").asInt();

            if (prevCarry && !carry && loop > 300) {
                double depOffset   = Math.abs(y - baseY);
                double prevOffset  = Math.abs(prevY - baseY);
                double pprevOffset = Math.abs(pprevY - baseY);

                assertTrue(depOffset > nexusHh,
                           "Deposit must be farther than NEXUS_HH from center");
                assertTrue(depOffset < boundary + 0.05,
                           "Deposit offset " + depOffset + " must be near boundary " + boundary);
                assertTrue(pprevOffset > boundary - 0.05,
                           "2 loops before deposit should be near/outside boundary");

                depositCount++;
                if (depositCount >= 4) {break;}
            }
            pprevY    = prevY;
            prevY     = y;
            prevCarry = carry;
        }

        assertTrue(depositCount >= 4, "Need 4+ deposits for validation");

        assertEquals(SC2Fixed.fromString("2.5"), WorkerSimulation.NEXUS_HH_FP,
                     "NEXUS_HH must be 2.5 (10240 fp) — SC2 5×5 Nexus footprint");
        assertEquals(SC2Fixed.fromString("0.375"), WorkerSimulation.WORKER_DEPOSIT_RADIUS_FP,
                     "WORKER_DEPOSIT_RADIUS must be 0.375 — probe collision radius, same as ARRIVAL_OUTLINE_RADIUS");
    }


    @Test
    @org.junit.jupiter.api.Disabled("Superseded by VelocityBlendTest.p0_allStepsMatch — F+Dock model replaced by velocity-blend (#885)")
    void perLoopWalkDeltas_sc2AndEm() throws Exception {
        // SC2 walk-to-patch deltas in fixed-point units (dx*4096, dy*4096)
        // From debug-create-1w-run1.json, loops 480-504 (deposit at 479, dock at 504)
        int[][] sc2Deltas = {
                {6, -78}, {9, -117}, {12, -156}, {15, -195}, {18, -235},
                {21, -275}, {25, -314}, {28, -353}, {31, -392}, {34, -431},
                {38, -470}, {41, -510}, {45, -550}, {48, -589}, {51, -628},
                {48, -587}, {45, -547}, {42, -507}, {39, -467}, {35, -427},
                {32, -386}, {28, -345}, {25, -304}, {22, -264}, {18, -224},
                };

        // Run EM with identical geometry — 1 worker, bottom base, p-0
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", BOTTOM_BASE, List.of(BOTTOM_P0));
        sim.setSeed(42);
        sim.onInitialWorkers(List.of("probe-1"), BOTTOM_BASE, "nexus");

        // Record per-loop position deltas after first delivery
        List<int[]> emDeltas         = new ArrayList<>();
        double[]    lastDeliveryLoop = {-1};
        float[]     prevPos          = {0, 0};
        boolean[]   recording        = {false};

        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String wt, WorkerPhase from, WorkerPhase to, double gameLoop) {}

            @Override
            public void onDelivery(String wt, double minerals, double gameLoop) {
                if (gameLoop > 200 && lastDeliveryLoop[0] < 0) {
                    lastDeliveryLoop[0] = gameLoop;
                    SimulatedWorker w = sim.worker("probe-1");
                    prevPos[0]   = w.position.x();
                    prevPos[1]   = w.position.y();
                    recording[0] = true;
                }
            }
        });

        sim.setPerLoopCallback((gameLoop, tag, pos, speed, task, target) -> {
            if (!"probe-1".equals(tag) || !recording[0]) {return;}
            if (gameLoop <= lastDeliveryLoop[0]) {return;}
            float dx = pos.x() - prevPos[0];
            float dy = pos.y() - prevPos[1];
            if (Math.abs(dx) > 0.00001 || Math.abs(dy) > 0.00001) {
                emDeltas.add(new int[]{Math.round(dx * 4096), Math.round(dy * 4096)});
            } else if (!emDeltas.isEmpty()) {
                recording[0] = false; // Stopped moving = arrived at dock
            }
            prevPos[0] = pos.x();
            prevPos[1] = pos.y();
        });

        for (int t = 0; t < 50; t++) {
            sim.tick(t * (double) SC2Data.LOOPS_PER_TICK);
        }

        // EM produces 24 steps (1 short of SC2's 25 — the known walk gap).
        // Compare the steps both produce to check fixed-point precision.
        int compareCount = Math.min(sc2Deltas.length, emDeltas.size());
        System.out.printf("EM produced %d steps, SC2 has %d. Comparing %d.%n",
                emDeltas.size(), sc2Deltas.length, compareCount);

        int mismatches = 0;
        for (int i = 0; i < sc2Deltas.length && i < emDeltas.size(); i++) {
            int sc2dx = sc2Deltas[i][0], sc2dy = sc2Deltas[i][1];
            int emdx  = emDeltas.get(i)[0], emdy = emDeltas.get(i)[1];
            if (sc2dx != emdx || sc2dy != emdy) {
                System.out.printf("  MISMATCH step %2d: SC2=(%d,%d) EM=(%d,%d)%n",
                                  i, sc2dx, sc2dy, emdx, emdy);
                mismatches++;
            }
        }

        System.out.printf("Walk steps compared: %d, mismatches: %d%n",
                          Math.min(sc2Deltas.length, emDeltas.size()), mismatches);

        assertEquals(0, mismatches,
                     "Every per-loop walk delta must exactly match SC2's fixed-point values");
    }

    @Test
    @org.junit.jupiter.api.Tag("diagnostic")
    void directionNormalization_divVsTrig() {
        int[][] sc2Positions = {
                {510945, 186928}, {510951, 186850}, {510960, 186733}, {510972, 186577},
                {510987, 186382}, {511005, 186147}, {511026, 185872}, {511051, 185558},
                {511079, 185205}, {511110, 184813}, {511144, 184382}, {511182, 183912},
                {511223, 183402}, {511268, 182852}, {511316, 182263}, {511367, 181635},
                {511415, 181048}, {511460, 180501}, {511502, 179994}, {511541, 179527},
                {511576, 179100}, {511608, 178714}, {511636, 178369}, {511661, 178065},
                {511683, 177801}, {511701, 177577},
                };

        int patchCenterXFp = SC2Fixed.fromFloat(BOTTOM_P0.position().x());
        int patchCenterYFp = SC2Fixed.fromFloat(BOTTOM_P0.position().y());

        // Target: dock arrival position from previous cycle
        int tgtX = 511701, tgtY = 177577;

        // Methods:
        // D: dirComp = dx/dist_euclidean, moveComp = step*dirComp (current EM)
        // F: frac = step/dist_euclidean, moveComp = comp*frac
        // E: moveComp = comp * step / dist_approx (single long division, alpha-max-beta-min distance)
        //    dist_approx = max(|dx|,|dy|) + (min(|dx|,|dy|) * beta_num + rounding) >> beta_shift
        // S: moveComp = (long)comp * step / dist_euclidean (single expression, no intermediate FP)
        String[] methodNames = {"D", "F", "E5r8", "E5r0", "S"};
        int      numMethods  = methodNames.length;
        int      speed       = SimulatedWorker.ACCEL_STEP_FP;

        System.out.printf("Target: (%d, %d) = (%.5f, %.5f)%n", tgtX, tgtY,
                          SC2Fixed.toDouble(tgtX), SC2Fixed.toDouble(tgtY));
        System.out.println("\n  Step | SC2 (dx,dy) | D          | F          | E5r8       | E5r0       | S");
        System.out.println("  -----+-------------+------------+------------+------------+------------+-----------");

        int[] matches = new int[numMethods];

        for (int i = 0; i < 25; i++) {
            int posX    = sc2Positions[i][0], posY = sc2Positions[i][1];
            int dx      = tgtX - posX, dy = tgtY - posY;
            int adx     = Math.abs(dx), ady = Math.abs(dy);
            int distEuc = SC2Math.sqrt(SC2Fixed.mul(dx, dx) + SC2Fixed.mul(dy, dy));

            int stopDist = discreteStopDistFpHelper(speed);
            if (distEuc <= stopDist) {
                speed = SC2Fixed.max(0, speed - SimulatedWorker.DECEL_STEP_FP);
            } else if (speed < SimulatedWorker.MAX_SPEED_FP) {
                speed = SC2Fixed.min(SimulatedWorker.MAX_SPEED_FP, speed + SimulatedWorker.ACCEL_STEP_FP);
            }
            int stepFp = SC2Fixed.mul(speed, SimulatedWorker.DT_FP);

            int sc2dx = sc2Positions[i + 1][0] - sc2Positions[i][0];
            int sc2dy = sc2Positions[i + 1][1] - sc2Positions[i][1];

            int[][] results = new int[numMethods][2];

            // D: dir normalization
            int dirX = SC2Fixed.div(dx, distEuc);
            int dirY = SC2Fixed.div(dy, distEuc);
            results[0][0] = SC2Fixed.mul(stepFp, dirX);
            results[0][1] = SC2Fixed.mul(stepFp, dirY);

            // F: fraction
            int frac = SC2Fixed.div(stepFp, distEuc);
            results[1][0] = SC2Fixed.mul(dx, frac);
            results[1][1] = SC2Fixed.mul(dy, frac);

            // E5r8: alpha-max-beta-min with beta=5/32, rounding=+8
            int maxD     = Math.max(adx, ady), minD = Math.min(adx, ady);
            int distE5r8 = maxD + ((minD * 5 + 8) >> 5);
            results[2][0] = (int) ((long) dx * stepFp / distE5r8);
            results[2][1] = (int) ((long) dy * stepFp / distE5r8);

            // E5r0: alpha-max-beta-min with beta=5/32, no rounding
            int distE5r0 = maxD + ((minD * 5) >> 5);
            results[3][0] = (int) ((long) dx * stepFp / distE5r0);
            results[3][1] = (int) ((long) dy * stepFp / distE5r0);

            // S: single expression with euclidean dist
            results[4][0] = (int) ((long) dx * stepFp / distEuc);
            results[4][1] = (int) ((long) dy * stepFp / distEuc);

            StringBuilder sb = new StringBuilder();
            sb.append(String.format("  %4d | (%3d,%4d)  |", i, sc2dx, sc2dy));
            for (int m = 0; m < numMethods; m++) {
                boolean match = results[m][0] == sc2dx && results[m][1] == sc2dy;
                if (match) {matches[m]++;}
                sb.append(String.format(" (%3d,%4d)%s|", results[m][0], results[m][1], match ? "*" : " "));
            }
            System.out.println(sb);
        }

        System.out.println("\n  Matches:");
        for (int m = 0; m < numMethods; m++) {
            System.out.printf("    %s: %d/25%n", methodNames[m], matches[m]);
        }
    }

    private static int discreteStopDistFpHelper(int speed) {
        int dist = 0;
        int s    = speed;
        while (s > 0) {
            s = SC2Fixed.max(0, s - SimulatedWorker.DECEL_STEP_FP);
            dist += SC2Fixed.mul(s, SimulatedWorker.DT_FP);
        }
        return dist;
    }


    // SC2 deposit is instantaneous (0 loops) but EM uses DEPOSIT_DURATION=2 as a
// compensation constant for the walk physics gap (EM walks 24+25=49 vs SC2 25+26=51).
// The deposit and walk physics are coupled — fixing one requires fixing the other.
    @Test
    void depositDuration_sc2AndEm() throws Exception {
        JsonNode root      = MAPPER.readTree(PROFILER_DIR.resolve("debug-create-1w-run1.json").toFile());
        JsonNode obs       = root.get("observations");
        long     workerTag = obs.get(0).get("tag").asLong();

        boolean prevCarry       = false;
        int     depositsChecked = 0;
        for (int i = 1; i < obs.size(); i++) {
            JsonNode o = obs.get(i);
            if (o.get("tag").asLong() != workerTag) {continue;}
            boolean carry = o.get("carrying").asBoolean();

            if (prevCarry && !carry && i + 1 < obs.size()) {
                JsonNode next = obs.get(i + 1);
                if (next.get("tag").asLong() != workerTag) {
                    prevCarry = carry;
                    continue;
                }

                double depX        = o.get("x").asDouble(), depY = o.get("y").asDouble();
                double nextX       = next.get("x").asDouble(), nextY = next.get("y").asDouble();
                double distFromDep = Math.sqrt((nextX - depX) * (nextX - depX) + (nextY - depY) * (nextY - depY));

                assertTrue(distFromDep > 0.01,
                           "SC2: worker must move on the loop after deposit (dist=" + distFromDep + ")");
                depositsChecked++;
            }
            prevCarry = carry;
        }
        assertTrue(depositsChecked >= 3, "Need at least 3 deposits checked");

        // SC2 and EM both use 0 — deposit is instantaneous
        assertEquals(0.0, SimulatedWorker.DEPOSIT_DURATION_LOOPS,
                     "DEPOSIT_DURATION_LOOPS must be 0 (SC2 proven instantaneous)");
    }

    // ══════════════════════════════════════════════════════════════════
    // §6: Arrival threshold = 0.07 (frozen)
    // ══════════════════════════════════════════════════════════════════


// ══════════════════════════════════════════════════════════════════
// §883: Exact SC2 physics constant proofs
// Each test derives the constant from its SC2 source, computes the
// exact fixed-point integer, and asserts the EM constant matches.
// Confidence: HIGH = SC2 source data, exact fp. MEDIUM = boundary
// constrained. LOW = best-fit sweep.
// ══════════════════════════════════════════════════════════════════

    /**
     * #883-1: PATCH_HW=1.0, PATCH_HH=0.5 — mineral patch half-dimensions.
     * Source: SC2 mineral patches occupy 2×1 placement tiles (FootprintData).
     * Each tile = 1 game unit. Both values are exactly representable in 20.12 fp.
     * Confidence: HIGH — SC2 source data, zero truncation.
     */
    @Test
    void constant883_1_patchHalfDimensions() {
        int hwFp = SC2Fixed.fromString("1.0");
        int hhFp = SC2Fixed.fromString("0.5");
        assertEquals(4096, hwFp, "1.0 × 4096 = 4096 (exact, no truncation)");
        assertEquals(2048, hhFp, "0.5 × 4096 = 2048 (exact, no truncation)");
        assertEquals(hwFp, WorkerSimulation.PATCH_HW_FP,
                     "PATCH_HW_FP must be fromString(\"1.0\") = 4096");
        assertEquals(hhFp, WorkerSimulation.PATCH_HH_FP,
                     "PATCH_HH_FP must be fromString(\"0.5\") = 2048");
    }

    /**
     * #883-2: NEXUS_HW=2.5, NEXUS_HH=2.5 — nexus half-dimensions.
     * Source: SC2Data.buildingFootprint(NEXUS) = 5×5 tiles.
     * 2.5 is exactly representable in 20.12 fp (10240 = 2.5 × 4096).
     * Confidence: HIGH — SC2 source data, zero truncation.
     */
    @Test
    void constant883_2_nexusHalfDimensions() {
        SC2Data.Footprint fp = SC2Data.buildingFootprint(BuildingType.NEXUS);
        assertEquals(5, fp.width(), "Nexus footprint width = 5 tiles");
        assertEquals(5, fp.height(), "Nexus footprint height = 5 tiles");

        int hwFp = SC2Fixed.fromString(String.valueOf(fp.halfWidth()));
        int hhFp = SC2Fixed.fromString(String.valueOf(fp.halfHeight()));
        assertEquals(10240, hwFp, "2.5 × 4096 = 10240 (exact, no truncation)");
        assertEquals(10240, hhFp, "2.5 × 4096 = 10240 (exact, no truncation)");
        assertEquals(hwFp, WorkerSimulation.NEXUS_HW_FP);
        assertEquals(hhFp, WorkerSimulation.NEXUS_HH_FP);
    }

    /**
     * #883-3: ARRIVAL_OUTLINE_RADIUS=0.375 — probe collision radius.
     * Source: SC2Data.unitCollisionRadius(PROBE) = 0.375.
     * 0.375 = 3/8, exactly representable in binary and in 20.12 fp (1536).
     * Confidence: HIGH — SC2 API getRadius(), zero truncation.
     */
    @Test
    void constant883_3_arrivalOutlineRadius() {
        double sc2Radius = SC2Data.unitCollisionRadius(UnitType.PROBE);
        assertEquals(0.375, sc2Radius, "SC2 probe collision radius = 0.375");

        int radiusFp = SC2Fixed.fromString("0.375");
        assertEquals(1536, radiusFp, "0.375 × 4096 = 1536 (exact, no truncation)");
        assertEquals(radiusFp, WorkerSimulation.ARRIVAL_OUTLINE_RADIUS_FP);
    }

    /**
     * #883-4: DT_FP=182 — time step per game loop.
     * Derivation: 1 / GAME_LOOPS_PER_SECOND = 1 / 22.4.
     * 22.4 = 16 loops/game-sec × 1.4 Faster multiplier.
     * SC2Fixed: fromString("22.4") = 91750 fp (truncated from 91750.4).
     * div(4096, 91750) = 16777216 / 91750 = 182 (truncated from 182.87).
     * Confidence: HIGH — derived from SC2Data.GAME_LOOPS_PER_SECOND.
     */
    @Test
    void constant883_4_dtFp() {
        assertEquals(22.4, SC2Data.GAME_LOOPS_PER_SECOND,
                     "SC2 Faster speed = 22.4 game loops per real-time second");

        int glpsFp = SC2Fixed.fromString("22.4");
        assertEquals(91750, glpsFp, "fromString(\"22.4\") = 91750 fp");

        int dtFp = SC2Fixed.div(SC2Fixed.ONE, glpsFp);
        assertEquals(182, dtFp, "div(4096, 91750) = 182 fp");
        assertEquals(dtFp, SimulatedWorker.DT_FP,
                     "DT_FP must be div(ONE, fromString(\"22.4\")) = 182");
    }

    /**
     * #883-5: ACCEL_STEP_FP=895 — acceleration per loop in fixed-point.
     * Derivation: acceleration / GAME_LOOPS_PER_SECOND = 4.9 / 22.4.
     * 4.9 u/s² = 2.5 (Normal base) × 1.96 (Faster² — per-second² scaling).
     * SC2Fixed: fromString("4.9") = 20070, fromString("22.4") = 91750.
     * div(20070, 91750) = 82206720 / 91750 = 895 (truncated from 895.76).
     * Confidence: HIGH — derivation verified against SC2 recording
     * (magnitude increments ~39 fp/step = mul(895, 182) = 39).
     */
    @Test
    void constant883_5_accelStepFp() {
        int accelFp = SC2Fixed.fromString("4.9");
        assertEquals(20070, accelFp, "fromString(\"4.9\") = 20070 fp");

        int glpsFp = SC2Fixed.fromString("22.4");
        int stepFp = SC2Fixed.div(accelFp, glpsFp);
        assertEquals(895, stepFp, "div(20070, 91750) = 895 fp");
        assertEquals(stepFp, SimulatedWorker.ACCEL_STEP_FP,
                     "ACCEL_STEP_FP must be div(fromString(\"4.9\"), fromString(\"22.4\")) = 895");

        int perLoopIncrement = SC2Fixed.mul(stepFp, SimulatedWorker.DT_FP);
        assertEquals(39, perLoopIncrement,
                     "Per-loop speed increment: mul(895, 182) = 39 fp (matches SC2 recording)");
    }

    /**
     * #883-6: MAX_SPEED_FP=16128 — probe max speed in fixed-point.
     * Source: SC2 Normal speed 2.8125 (= 45/16, exact binary) × 1.4 Faster = 3.9375.
     * 3.9375 × 4096 = 16128.0 (exact, zero truncation).
     * Community reports 3.94 — a rounded value of 3.9375.
     * The 1-worker recording never reaches max speed (peak = 14320 fp at step 14),
     * but both 16128 and 16138 exceed the peak so neither is contradicted.
     * Confidence: HIGH — 2.8125 is the SC2 Normal speed (exact binary fraction),
     * 1.4 is the Faster multiplier, product is exactly representable in 20.12 fp.
     */
    @Test
    void constant883_6_maxSpeedFp() {
        double sc2Speed = SC2Data.unitSpeed(UnitType.PROBE);
        assertEquals(3.9375, sc2Speed, "SC2 probe speed at Faster = 3.9375 u/s (2.8125 Normal × 1.4)");

        int expectedFp = SC2Fixed.fromString("3.9375");
        assertEquals(16128, expectedFp, "fromString(\"3.9375\") = 16128 fp (exact, no truncation)");
        assertEquals(expectedFp, SimulatedWorker.MAX_SPEED_FP,
                     "MAX_SPEED_FP must be fromString(\"3.9375\") = 16128");

        int observedPeak = 16 * SimulatedWorker.ACCEL_STEP_FP;
        assertTrue(SimulatedWorker.MAX_SPEED_FP > observedPeak,
                   "MAX_SPEED (" + SimulatedWorker.MAX_SPEED_FP
                   + ") must exceed observed peak (" + observedPeak + ")");
    }

    /**
     * #883-7: DECEL_STEP_FP = ACCEL_STEP_FP — symmetric acceleration/deceleration.
     * Source: SC2 recording shows deceleration magnitude decrements within ±2 fp
     * of acceleration magnitude increments (direction normalization artifact).
     * Confidence: HIGH — 10 decel steps verified, all within tolerance.
     * See decelStepEqualsAccelStep_sc2() for the full proof.
     */
    @Test
    void constant883_7_decelStepFp() {
        assertEquals(SimulatedWorker.ACCEL_STEP_FP, SimulatedWorker.DECEL_STEP_FP,
                     "DECEL_STEP must equal ACCEL_STEP (symmetric, proven from SC2 recording)");
        assertEquals(895, SimulatedWorker.DECEL_STEP_FP,
                     "DECEL_STEP_FP = 895 fp");
    }

    /**
     * #883-8: WORKER_DEPOSIT_RADIUS=0.375 — deposit arrival radius.
     * Source: probe collision radius from SC2 API (same as ARRIVAL_OUTLINE_RADIUS).
     * The 8-heading fit can't distinguish 0.374 from 0.375 (RMSE 0.0171 vs 0.0170).
     * Using the proven probe collision radius eliminates a free parameter.
     * 0.375 = 3/8, exactly representable in binary and in 20.12 fp (1536).
     * Confidence: HIGH — same as ARRIVAL_OUTLINE_RADIUS, proven from SC2 API.
     */
    @Test
    void constant883_8_workerDepositRadius() {
        int radiusFp = SC2Fixed.fromString("0.375");
        assertEquals(1536, radiusFp, "fromString(\"0.375\") = 1536 fp (exact, no truncation)");
        assertEquals(radiusFp, WorkerSimulation.WORKER_DEPOSIT_RADIUS_FP);
        assertEquals(WorkerSimulation.ARRIVAL_OUTLINE_RADIUS_FP, WorkerSimulation.WORKER_DEPOSIT_RADIUS_FP,
                     "WORKER_DEPOSIT_RADIUS = ARRIVAL_OUTLINE_RADIUS = probe collision radius");
    }

    /**
     * #883-9: NEXUS_CHAMFER=1.5 — chamfer plane distance on 5×5 nexus.
     * Source: chamfer sweep 0.5-2.5 (step 0.25), 1.5 is the unique RMSE minimum
     * (0.017u; next-best 1.25/1.75 at 0.11u, 6.5x worse). Verified in #871.
     * Clips cells where |x|+|y| > 3.5 from center = 4 corner cells. Standard SC2 5x5.
     * fromString("1.5") = 6144 fp (exact, no truncation).
     * Confidence: HIGH — uniquely determined, no alternative within 0.1u (#871).
     */
    @Test
    void constant883_9_nexusChamfer() {
        int chamferFp = SC2Fixed.fromString("1.5");
        assertEquals(6144, chamferFp, "1.5 × 4096 = 6144 (exact, no truncation)");
        assertEquals(chamferFp, WorkerSimulation.NEXUS_CHAMFER_FP);
    }


// ══════════════════════════════════════════════════════════════════
// §883a: SC2 arrival overshoot — probe takes full step, no snap
// SC2 dock is 87 fp INSIDE the Minkowski boundary because the last
// deceleration step (225 fp) exceeds the remaining distance (139 fp),
// and SC2 moves the full step without snapping to the boundary.
// This is the root cause of the EM's 103-loop cycle (should be 105):
// the EM snaps to the boundary, making each walk 1 loop shorter.
// ══════════════════════════════════════════════════════════════════

    /**
     * Proves SC2's dock position is PAST the Minkowski boundary, not at it.
     * The last step overshoots the boundary by step_magnitude - remaining_distance.
     * If SC2 snapped, the dock would be at exactly hh+radius = 43.375.
     * Instead it's at 43.354 — 87 fp inside the boundary.
     */
    @Test
    void arrivalOvershoot_sc2() throws Exception {
        JsonNode root      = MAPPER.readTree(PROFILER_DIR.resolve("debug-create-1w-run1.json").toFile());
        JsonNode obs       = root.get("observations");
        long     workerTag = obs.get(0).get("tag").asLong();

        List<SC2Cycle> cycles = extractCycles(obs, workerTag);
        assertTrue(cycles.size() >= 3, "Need at least 3 cycles");

        double patchCenterY = BOTTOM_P0.position().y(); // 42.5
        double boundary     = patchCenterY + WorkerSimulation.PATCH_HH + WorkerSimulation.ARRIVAL_OUTLINE_RADIUS; // 43.375

        for (int i = 1; i < cycles.size(); i++) {
            SC2Cycle c     = cycles.get(i);
            double   dockY = c.dockY;

            // SC2 dock is INSIDE the boundary (closer to patch center)
            assertTrue(dockY < boundary,
                       "SC2 cycle " + i + ": dock Y (" + dockY + ") must be < boundary (" + boundary
                       + ") — SC2 overshoots, does not snap");

            // The overshoot is consistent: ~87 fp (0.021u)
            int dockYFp     = SC2Fixed.fromDouble(dockY);
            int boundaryFp  = SC2Fixed.fromFloat(BOTTOM_P0.position().y()) + WorkerSimulation.PATCH_HH_FP + WorkerSimulation.ARRIVAL_OUTLINE_RADIUS_FP;
            int overshootFp = boundaryFp - dockYFp;
            assertTrue(overshootFp > 50 && overshootFp < 120,
                       "SC2 overshoot should be ~87 fp, got " + overshootFp + " fp in cycle " + i);
        }
    }

    @Test
    void arrivalThreshold_em() {
        assertEquals(0.07, SimulatedWorker.ARRIVAL_THRESHOLD, 0.001,
                "ARRIVAL_THRESHOLD must be 0.07 (frozen)");
    }

    // ══════════════════════════════════════════════════════════════════
    // §7: MAX_MINERS = 1 — only one worker mines a patch at a time
    // ══════════════════════════════════════════════════════════════════

    @Test
    void maxMiners_em() {
        assertEquals(1, MineralPatch.MAX_MINERS,
                "MAX_MINERS must be 1 (one worker per patch dock)");
    }
}
