package io.quarkmind.sc2.emulated;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.Resource;
import io.quarkmind.domain.SC2Data;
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
            assertEquals(SC2_1W_CYCLE_LOOPS, cycle,
                    "EM cycle " + i + " must be exactly " + SC2_1W_CYCLE_LOOPS + " loops (SC2 verified)");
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
                if (to == WorkerPhase.MINING && from == WorkerPhase.WALKING_TO_PATCH) {
                    if (walkToPatchStartLoop[0] > 0 && count[0] > 0) {
                        walkToPatchLoops[0] = (int) (gameLoop - walkToPatchStartLoop[0]);
                    }
                }
                if (to == WorkerPhase.WALKING_TO_BASE) walkToBaseStartLoop[0] = gameLoop;
                if (to == WorkerPhase.DEPOSITING && from == WorkerPhase.WALKING_TO_BASE) {
                    if (walkToBaseStartLoop[0] > 0 && count[0] > 0) {
                        walkToBaseLoops[0] = (int) (gameLoop - walkToBaseStartLoop[0]);
                    }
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

        assertEquals(25, walkToPatchLoops[0], 1,
                "EM walk to patch must match SC2 (~25 loops)");
        assertEquals(26, walkToBaseLoops[0], 1,
                "EM walk to base must match SC2 (~26 loops)");
    }

    // ══════════════════════════════════════════════════════════════════
    // §5: Deposit duration = 2 loops (measured, frozen)
    // ══════════════════════════════════════════════════════════════════

    @Test
    void depositDuration_em() {
        assertEquals(2.0, SimulatedWorker.DEPOSIT_DURATION_LOOPS,
                "DEPOSIT_DURATION_LOOPS must be 2 (SC2 measured, commit 423e2515)");
    }

    // ══════════════════════════════════════════════════════════════════
    // §6: Arrival threshold = 0.07 (frozen)
    // ══════════════════════════════════════════════════════════════════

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
