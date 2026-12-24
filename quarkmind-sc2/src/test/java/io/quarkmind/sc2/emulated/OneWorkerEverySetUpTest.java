package io.quarkmind.sc2.emulated;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.Resource;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Rung 1m of docs/sc2-worker-ladder.md (#897): one worker walks as in SC2 in every set-up the emulator runs in, not only in
 * the worker code alone ({@link LiveWorkerCycleTest}).
 *
 * <p>The worker starts on SC2's own first deposit point and then runs free. Every loop must be at SC2's position, in whole
 * fp. No tolerance.
 */
class OneWorkerEverySetUpTest {

    /** TorchesAIE, top base. The bottom base is the same with y mirrored to 208 - y. */
    private static final float[][] PATCHES = {{125, 165.5f}, {131, 159.5f}, {131, 161.5f}, {126, 166.5f},
                                              {130, 164.5f}, {129, 165.5f}, {132, 160.5f}, {131, 163.5f}};

    @ParameterizedTest(name = "P{0}")
    @CsvSource({"0, 472", "1, 471", "2, 471", "3, 428", "4, 440", "5, 425", "6, 429", "7, 437"})
    void withThePhysicsEngine(int patch, int loops) throws Exception {
        List<Pos> sc2 = sc2(patch);
        assertEverySingleLoopEqual(loops, sc2, runWithEngine(patch, sc2));
    }

    private record Pos(int x, int y) {}

    private static void assertEverySingleLoopEqual(int loops, List<Pos> sc2, List<Pos> em) {
        int    exact = 0;
        String first = "none";
        for (int i = 1; i < sc2.size(); i++) {
            if (sc2.get(i).equals(em.get(i))) {
                exact++;
            } else if (first.equals("none")) {
                first = "loop " + i + ", SC2 " + sc2.get(i) + ", ours " + em.get(i);
            }
        }
        assertEquals(loops + " of " + loops, exact + " of " + (sc2.size() - 1), "first wrong loop: " + first);
    }

    /** SC2's positions. Loop 0 is the first deposit point; the cargo flag clears one loop after the worker lands there. */
    private static List<Pos> sc2(int patch) throws Exception {
        JsonNode observations;
        try (InputStream in = OneWorkerEverySetUpTest.class.getResourceAsStream("/profiler/debug-create-1w-p" + patch + "-run1.json")) {
            observations = new ObjectMapper().readTree(in).get("observations");
        }
        assertEquals(1, observations.findValuesAsText("tag").stream().distinct().count(), "workers in the recording");
        List<Pos> sc2      = new ArrayList<>();
        boolean   carried  = false;
        Pos       previous = null;
        for (JsonNode o : observations) {
            Pos     now      = new Pos((int) Math.round(o.get("x").asDouble() * 4096), (int) Math.round(o.get("y").asDouble() * 4096));
            boolean carrying = o.get("carrying").asBoolean();
            if (sc2.isEmpty() && carried && !carrying) {sc2.add(previous);}
            if (!sc2.isEmpty()) {sc2.add(now);}
            carried  = carrying;
            previous = now;
        }
        return sc2;
    }

    /** The same calls, in the same order, as {@code EmulatedGame.unifiedPhysicsTick}. */
    private static List<Pos> runWithEngine(int patch, List<Pos> sc2) {
        Pos            start   = sc2.get(0);
        boolean        bottom  = start.y < 104 * 4096;
        Point2d        base    = new Point2d(124.5f, bottom ? 48.5f : 159.5f);
        List<Resource> patches = new ArrayList<>();
        for (float[] p : PATCHES) {
            patches.add(new Resource("p-" + patches.size(), new Point2d(p[0], bottom ? 208 - p[1] : p[1]), 1500, false));
        }
        WorkerSimulation sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", base, patches);
        sim.onInitialWorkers(List.of("w"), base, "nexus");
        sim.placeAtDeposit("w", patch, start.x, start.y);

        SimulatedWorker   worker = sim.worker("w");
        PhysicsEngine     engine = new PhysicsEngine(new CollisionGrid(2.0), null, 2);
        List<PhysicsBody> bodies = List.of(worker, new StaticBody("nexus", base, Math.sqrt(12.5)));
        List<Pos>         em     = new ArrayList<>(List.of(start));
        for (int t = 0; em.size() < sc2.size(); t++) {
            double tickStart = t * (double) SimulatedWorker.LOOPS_PER_TICK;
            sim.preparePhysicsTick(tickStart);
            engine.stepAllLoops(bodies, SimulatedWorker.LOOPS_PER_TICK, tickStart, loop -> {
                sim.stepOneLoop(loop);
                em.add(new Pos(worker.posXFp, worker.posYFp));
            });
            sim.finishPhysicsTick();
        }
        return em;
    }
}
