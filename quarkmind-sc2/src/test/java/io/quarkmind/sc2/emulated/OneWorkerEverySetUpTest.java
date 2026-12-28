package io.quarkmind.sc2.emulated;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkmind.domain.NavMeshBuilder;
import io.quarkmind.domain.NavMeshPathfinder;
import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.Resource;
import io.quarkmind.domain.TerrainGrid;
import io.quarkmind.sc2.replay.MapTerrainCache;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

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

    /** Patch, base, loops after the first deposit, of {@code noenemy/one-worker-p*}: no enemy on the map. */
    private static final String RECORDINGS = """
            0, top, 687
            1, top, 684
            2, top, 687
            3, top, 673
            4, top, 680
            5, top, 669
            6, top, 679
            7, top, 680
            0, bot, 685
            1, bot, 684
            2, bot, 687
            3, bot, 673
            4, bot, 680
            5, bot, 670
            6, bot, 679
            7, bot, 679
            """;

    @ParameterizedTest(name = "P{0} {1}")
    @CsvSource(textBlock = RECORDINGS)
    void withThePhysicsEngine(int patch, String base, int loops) throws Exception {
        List<Pos> sc2 = sc2(patch, base);
        assertEverySingleLoopEqual(loops, sc2, runWithEngine(patch, sc2));
    }

    @ParameterizedTest(name = "P{0} {1}")
    @CsvSource(textBlock = RECORDINGS)
    void withTerrain(int patch, String base, int loops) throws Exception {
        List<Pos>        sc2 = sc2(patch, base);
        WorkerSimulation sim = simulation(patch, sc2.get(0), torchesAIE());
        List<Pos>        em  = new ArrayList<>(List.of(sc2.get(0)));
        SimulatedWorker  w   = sim.worker("w");
        sim.setPerLoopCallback((loop, tag, pos, speed, task, target) -> em.add(new Pos(w.posXFp, w.posYFp)));
        for (int t = 0; em.size() < sc2.size(); t++) {sim.tick(t * (double) SimulatedWorker.LOOPS_PER_TICK);}
        assertEverySingleLoopEqual(loops, sc2, em);
    }

    /**
     * The whole {@code EmulatedGame} with terrain and the physics engine, as {@code EmulatedEngine} and {@code EmulatedSC2Server} run it.
     */
    @ParameterizedTest(name = "P{0} {1}")
    @CsvSource(textBlock = RECORDINGS)
    void inTheWholeGame(int patch, String base, int loops) throws Exception {
        List<Pos>        sc2  = sc2(patch, base);
        Pos              from = sc2.get(0);
        EmulatedGame     game = gameWithTerrainAndEngine(from.y < 104 * 4096);
        WorkerSimulation sim  = game.workerSimulation();
        List<String>     tags = sim.allWorkers().stream().map(SimulatedWorker::tag).toList();
        tags.subList(1, tags.size()).forEach(sim::onWorkerDied);
        sim.placeAtDeposit(tags.get(0), patch, from.x, from.y);
        SimulatedWorker w  = sim.worker(tags.get(0));
        List<Pos>       em = new ArrayList<>(List.of(from));
        sim.setPerLoopCallback((loop, tag, pos, speed, task, target) -> em.add(new Pos(w.posXFp, w.posYFp)));
        for (int t = 0; t * SimulatedWorker.LOOPS_PER_TICK < sc2.size(); t++) {game.tick();}
        assertEverySingleLoopEqual(loops, sc2, em);
    }


    /**
     * Only walks at the worker's own base are exact so far. A walk to another base keeps the NavMesh until rungs 7 to 9.
     */
    @Test
    void aWorkerSentToAnotherBaseStillGoesByTheNavMesh() {
        TerrainGrid      grid = torchesAIE();
        WorkerSimulation sim  = new WorkerSimulation();
        sim.setTerrainGrid(grid);
        sim.setPathfinder(new NavMeshPathfinder(NavMeshBuilder.build(grid), grid));
        sim.setAutoTransferEnabled(false);
        sim.onTownHallCompleted("top", new Point2d(124.5f, 159.5f), patches(false));
        sim.onTownHallCompleted("bottom", new Point2d(124.5f, 48.5f), patches(true));
        sim.onInitialWorkers(List.of("w"), new Point2d(124.5f, 159.5f), "top");
        sim.syncMineralWorkersFromGt(new int[]{0, 1});
        SimulatedWorker w = sim.worker("w");
        assertEquals(1, w.baseIndex);
        assertFalse(w.waypoints == null || w.waypoints.isEmpty(), "waypoints of the NavMesh path");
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
    private static List<Pos> sc2(int patch, String base) throws Exception {
        JsonNode observations;
        try (InputStream in = OneWorkerEverySetUpTest.class.getResourceAsStream("/profiler/noenemy/one-worker-p" + patch + "-" + base + "-a-run1.json")) {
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

    /**
     * The same calls, in the same order, as {@code EmulatedGame.unifiedPhysicsTick}.
     */
    private static List<Pos> runWithEngine(int patch, List<Pos> sc2) {
        WorkerSimulation  sim    = simulation(patch, sc2.get(0), null);
        SimulatedWorker   worker = sim.worker("w");
        PhysicsEngine     engine = new PhysicsEngine(new CollisionGrid(2.0), null, 2);
        List<PhysicsBody> bodies = List.of(new StaticBody("nexus", sim.bases().get(0).position(), Math.sqrt(12.5)));
        List<Pos>         em     = new ArrayList<>(List.of(sc2.get(0)));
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

    /**
     * One worker "w" on SC2's first deposit point, on its way to the patch.
     */
    private static WorkerSimulation simulation(int patch, Pos start, TerrainGrid grid) {
        boolean          bottom = start.y < 104 * 4096;
        Point2d          base   = new Point2d(124.5f, bottom ? 48.5f : 159.5f);
        WorkerSimulation sim    = new WorkerSimulation();
        if (grid != null) {
            sim.setTerrainGrid(grid);
            sim.setPathfinder(new NavMeshPathfinder(NavMeshBuilder.build(grid), grid));
        }
        sim.onTownHallCompleted("nexus", base, patches(bottom));
        sim.onInitialWorkers(List.of("w"), base, "nexus");
        sim.placeAtDeposit("w", patch, start.x, start.y);
        return sim;
    }

    private static List<Resource> patches(boolean bottom) {
        List<Resource> patches = new ArrayList<>();
        for (float[] p : PATCHES) {
            patches.add(new Resource("p-" + patches.size(), new Point2d(p[0], bottom ? 208 - p[1] : p[1]), 1500, false));
        }
        return patches;
    }

    private static TerrainGrid torchesAIE() {
        return MapTerrainCache.loadFromClasspath("terrain/Torches AIE.pathgrid").orElseThrow();
    }

    /**
     * A game on TorchesAIE at its start, 12 workers, terrain and physics engine on.
     */
    static EmulatedGame gameWithTerrainAndEngine(boolean bottom) {
        EmulatedGame game = new EmulatedGame();
        game.setTerrainGrid(torchesAIE());
        game.setMineralPatchResources(patches(bottom));
        game.setInitialBasePosition(new Point2d(124.5f, bottom ? 48.5f : 159.5f));
        game.enablePhysicsEngine();
        game.reset();
        return game;
    }
}
