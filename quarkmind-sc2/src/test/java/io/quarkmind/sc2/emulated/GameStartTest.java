package io.quarkmind.sc2.emulated;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkmind.domain.Point2d;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * Rung 1f of the ladder (docs/sc2-worker-ladder.md): the 12 starting workers, from game loop 0.
 *
 * <p>Recordings {@code noenemy/start-12w-*}, two launches on each base, no enemy on the map. No tolerance: every number is
 * compared for equality with SC2.
 */
class GameStartTest {

    private static final float[][] PATCHES = {{125, 165.5f}, {131, 159.5f}, {131, 161.5f}, {126, 166.5f},
                                              {130, 164.5f}, {129, 165.5f}, {132, 160.5f}, {131, 163.5f}};

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"top-a", "top-b", "bot-a", "bot-b"})
    void workersStandWhereSC2PutsThem(String recording) throws Exception {
        Start start = start(recording);
        assertEquals(positionsAt(start.sc2, 0), positionsAt(start.em, 0));
    }

    /**
     * All 12 set off on loop 1 for the same patch. "exact/length" of the first walk per starting slot, counted from the
     * nexus towards the minerals. All are exact on both bases; never lower one.
     */
    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', textBlock = """
            top-a, top-b | (-2,3) 50/50 (-1,3) 46/46 (0,3) 39/39 (1,3) 35/35 (2,3) 27/27 (3,-3) 57/57 (3,-2) 54/54 (3,-1) 46/46 (3,0) 41/41 (3,1) 34/34 (3,2) 28/28 (3,3) 25/25
            bot-a, bot-b | (-2,3) 50/50 (-1,3) 46/46 (0,3) 39/39 (1,3) 35/35 (2,3) 27/27 (3,3) 25/25 (3,2) 28/28 (3,1) 34/34 (3,0) 40/40 (3,-1) 46/46 (3,-2) 54/54 (3,-3) 57/57
            """)
    void loopsOfTheFirstWalkAtSC2sExactPosition(String recordings, String expected) throws Exception {
        for (String recording : recordings.split(", ")) {
            Start               start  = start(recording);
            Map<String, String> actual = new LinkedHashMap<>();
            for (var worker : start.sc2.entrySet()) {
                int       length = start.firstArrival.get(worker.getKey()), exact = 0;
                List<Pos> em     = start.em.get(worker.getKey());
                for (int loop = 1; loop <= length; loop++) {
                    if (em.get(loop).equals(worker.getValue().get(loop))) {exact++;}
                }
                actual.put(slot(worker.getKey()), exact + "/" + length);
            }
            assertEquals(expected, actual.entrySet().stream().map(e -> e.getKey() + " " + e.getValue()).collect(Collectors.joining(" ")), recording);
        }
    }

    /**
     * Open, pinned exactly: what goes wrong after the first walk. Per starting slot "exact" when the worker stands where SC2's does on all
     * 500 loops, else the first loop on which it does not, with "late" when the emulator does the same as SC2 one loop later for the next ten
     * loops and "other" when it does something else. Nobody is late since #924, and since #925 all go to SC2's patches: the
     * bottom base is exact, and on the top base only (-1,3) is not, which goes to the right patch another way round (rung 1p). The number is the loops on which a worker stands where SC2's does, of 6000.
     * The workers are handled in the order the recording has: two land together on loop 46, and who comes first gets the free patch.
     */
    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', textBlock = """
            top-a, top-b | 5547 | '(-2,3) exact, (-1,3) 47 other, (0,3) exact, (1,3) exact, (2,3) exact, (3,-3) exact, (3,-2) exact, (3,-1) exact, (3,0) exact, (3,1) exact, (3,2) exact, (3,3) exact'
            bot-a, bot-b | 6000 | '(-2,3) exact, (-1,3) exact, (0,3) exact, (1,3) exact, (2,3) exact, (3,3) exact, (3,2) exact, (3,1) exact, (3,0) exact, (3,-1) exact, (3,-2) exact, (3,-3) exact'
            """)
    void afterTheFirstWalkMostWorkersAreExactAndTheOthersGoElsewhere(String recordings, int equal, String expected) throws Exception {
        for (String recording : recordings.split(", ")) {comparedWithSc2(recording, equal, expected);}
    }

    private static void comparedWithSc2(String recording, int equal, String expected) throws Exception {
        Start               start  = start(recording, 42, true);
        Map<String, String> actual = new LinkedHashMap<>();
        int                 same   = 0;
        for (var worker : start.sc2.entrySet()) {
            List<Pos> sc2 = worker.getValue(), em = start.em.get(worker.getKey());
            int       off = 0;
            while (off < sc2.size() && sc2.get(off).equals(em.get(off))) {off++;}
            actual.put(slot(worker.getKey()), off == sc2.size() ? "exact" : off + (off + 11 <= sc2.size() && sc2.subList(off, off + 10).equals(em.subList(off + 1, off + 11)) ? " late" : " other"));
            for (int loop = 0; loop < sc2.size(); loop++) {if (sc2.get(loop).equals(em.get(loop))) {same++;}}
        }
        assertEquals(equal + ": " + expected, same + ": " + actual.entrySet().stream().map(e -> e.getKey() + " " + e.getValue()).collect(Collectors.joining(", ")));
    }

    /**
     * Without SC2's order there are two starts, by our own shuffle: the workers from (-1,3) and (3,-1) land at the taken P4 on loop 46, both of
     * them, and one free patch is left. Who is handled first gets it. With SC2's order it is the right one, see above. Open is how SC2 makes
     * its order out of the seed (#857); one score for each base when that is known.
     */
    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', textBlock = """
            top-a | 5094, 5547
            bot-a | 5094, 6000
            """)
    void whoOfTwoThatLandTogetherIsSentOnHangsOnTheSeed(String recording, String expected) throws Exception {
        java.util.TreeSet<Integer> scores = new java.util.TreeSet<>();
        for (long seed = 42; seed < 52; seed++) {
            Start start = start(recording, seed);
            int   same  = 0;
            for (var worker : start.sc2.entrySet()) {
                List<Pos> em = start.em.get(worker.getKey());
                for (int loop = 0; loop < worker.getValue().size(); loop++) {if (worker.getValue().get(loop).equals(em.get(loop))) {same++;}}
            }
            scores.add(same);
        }
        assertEquals(expected, scores.stream().map(String::valueOf).collect(Collectors.joining(", ")));
    }

    /** SC2's orders on loop 0, and the patch the emulator's workers are given. */
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"top-a", "top-b", "bot-a", "bot-b"})
    void allAreSentToP4AndLeaveOnLoop1(String recording) throws Exception {
        Start start = start(recording);
        assertEquals(java.util.Collections.nCopies(12, 4), start.sc2Orders);
        assertEquals(start.sc2Orders, start.emOrders);
        for (var worker : start.sc2.entrySet()) {
            assertNotEquals(worker.getKey(), worker.getValue().get(1));
            assertNotEquals(worker.getKey(), start.em.get(worker.getKey()).get(1));
        }
    }

    /**
     * SC2 against SC2: without an enemy two launches from one base are the same on every recorded loop, for all 12 workers. With a live
     * enemy they differed from loop 47 on.
     */
    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({"top-a, top-b", "bot-a, bot-b"})
    void twoLaunchesAreTheSame(String one, String other) throws Exception {
        Map<Pos, List<Pos>> a = start(one).sc2, b = start(other).sc2;
        int                 loop = 0;
        while (loop < 500 && positionsAt(a, loop).equals(positionsAt(b, loop))) {loop++;}
        assertEquals(500, loop);
        assertEquals(500, a.values().iterator().next().size());
    }

    /**
     * Rung 1m (#897): in the whole game, with terrain and the physics engine, the 12 workers walk as in the worker code
     * alone, on every recorded loop. The tests above compare that run with SC2.
     */
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"top-a", "bot-a"})
    void theWholeGameWalksAsTheWorkerCodeAlone(String recording) throws Exception {
        Map<Pos, List<Pos>>    alone = start(recording).em;
        boolean                bottom = alone.keySet().iterator().next().y < 104 * 4096;
        EmulatedGame           game = OneWorkerEverySetUpTest.gameWithTerrainAndEngine(bottom);
        Map<String, List<Pos>> traces = new HashMap<>();
        for (SimulatedWorker w : game.workerSimulation().allWorkers()) {
            traces.put(w.tag(), new ArrayList<>(List.of(position(w.position()))));
        }
        game.workerSimulation().setPerLoopCallback((loop, tag, pos, speed, task, target) -> traces.get(tag).add(position(pos)));
        int loops = alone.values().iterator().next().size();
        for (int t = 0; t * SimulatedWorker.LOOPS_PER_TICK < loops; t++) {game.tick();}
        Map<Pos, List<Pos>> whole = new TreeMap<>();
        for (List<Pos> trace : traces.values()) {whole.put(trace.get(0), trace);}
        assertEquals(alone.keySet(), whole.keySet());
        for (int loop = 0; loop < loops; loop++) {
            assertEquals(positionsAt(alone, loop), positionsAt(whole, loop), "loop " + loop);
        }
    }


    /**
     * Until #916 Terran and Zerg started at (8, 8) whatever place they were given: on the map of TorchesAIE that is rock, and the real
     * patches lay out of reach. All races start alike: same workers' places, same patch.
     */
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"PROTOSS", "TERRAN", "ZERG"})
    void everyRaceStartsWhereItIsTold(io.quarkmind.domain.Race race) {
        EmulatedGame game = new EmulatedGame();
        game.setPlayerRaceModel(RaceModelFactory.forRace(race));
        game.setTerrainGrid(TorchesAIE.terrain());
        game.setMineralPatchResources(TorchesAIE.patches(true));
        game.setInitialBasePosition(TorchesAIE.nexus(true));
        game.reset();
        assertEquals(List.of(TorchesAIE.nexus(true)), game.snapshot().myBuildings().stream().map(io.quarkmind.domain.Building::position).toList());
        EmulatedGame protoss = OneWorkerEverySetUpTest.gameWithTerrainAndEngine(true);
        assertEquals(firstTargets(protoss), firstTargets(game));
    }

    private static List<String> firstTargets(EmulatedGame game) {
        return game.workerSimulation().allWorkers().stream().map(w -> w.position() + " to " + w.assignedPatch.position).sorted().toList();
    }

    private static String slot(Pos p) {
        int nexusY = p.y > 104 * 4096 ? 653312 : 198656;
        return "(" + (p.x - 509952) / 4096 + "," + (p.y - nexusY) / (nexusY == 653312 ? 4096 : -4096) + ")";
    }

    record Pos(int x, int y) implements Comparable<Pos> {
        @Override
        public int compareTo(Pos o) {return Comparator.comparingInt(Pos::x).thenComparingInt(Pos::y).compare(this, o);}
    }

    /** Traces by starting position, one entry per loop, loop 0 first. */
    record Start(List<Integer> sc2Orders, List<Integer> emOrders, Map<Pos, List<Pos>> sc2, Map<Pos, Integer> firstArrival, Map<Pos, List<Pos>> em) {}

    static Start start(String recording) throws Exception {return start(recording, 42);}   // the seed WorkerSimulation starts with

    private static Start start(String recording, long seed) throws Exception {return start(recording, seed, false);}

    /** {@code sc2Order}: the workers are handled on every loop in the order in which SC2 handled them, which the recording has. */
    private static Start start(String recording, long seed, boolean sc2Order) throws Exception {
        JsonNode root;
        try (InputStream in = GameStartTest.class.getResourceAsStream("/profiler/noenemy/start-12w-" + recording + "-run1.json")) {
            root = new ObjectMapper().readTree(in);
        }
        Map<Long, List<JsonNode>> byTag = new TreeMap<>();
        for (JsonNode o : root.get("observations")) {
            byTag.computeIfAbsent(o.get("tag").asLong(), t -> new ArrayList<>()).add(o);
        }
        Map<Pos, List<Pos>> sc2          = new TreeMap<>();
        Map<Pos, Integer>   firstArrival = new HashMap<>();
        for (List<JsonNode> rows : byTag.values()) {
            List<Pos> trace = rows.stream().map(GameStartTest::position).toList();
            sc2.put(trace.get(0), trace);
            // The first loop at rest ends the first walk, unless the worker is sent on without stopping: then it is the
            // loop before its order names another patch.
            int arrival = 1;
            while (!trace.get(arrival + 1).equals(trace.get(arrival))
                   && rows.get(arrival + 1).get("orderTargetTag").equals(rows.get(0).get("orderTargetTag"))) {arrival++;}
            firstArrival.put(trace.get(0), arrival);
        }

        boolean        bottom  = root.get("thPosition").get(1).asDouble() < 104;
        Point2d        base    = TorchesAIE.nexus(bottom);
        List<String> tags = new ArrayList<>();
        for (int i = 0; i < 12; i++) {tags.add("w-" + i);}
        WorkerSimulation sim = new WorkerSimulation();
        sim.setSeed(seed);
        sim.setGeysers(TorchesAIE.geysers(bottom));
        sim.onTownHallCompleted("nexus", base, TorchesAIE.patches(bottom));
        sim.onInitialWorkers(tags, base, "nexus");
        List<Integer> emOrders = tags.stream().map(t -> patchAt(sim.worker(t).assignedPatch.position.x(), sim.worker(t).assignedPatch.position.y())).toList();
        List<Integer> sc2Orders = byTag.values().stream().map(rows -> root.get("patchPositions").get(rows.get(0).get("orderTargetTag").asText()))
                                       .map(p -> patchAt((float) p.get(0).asDouble(), (float) p.get(1).asDouble())).toList();
        Map<String, List<Pos>> traces = new HashMap<>();
        for (int i = 0; i < 12; i++) {traces.put(tags.get(i), new ArrayList<>(List.of(position(sim.workerPositions().get(i)))));}
        if (sc2Order) {
            Map<Long, String> names = new HashMap<>();   // who starts on the same place is the same worker
            byTag.forEach((tag, rows) -> traces.forEach((name, trace) -> {if (trace.get(0).equals(position(rows.get(0)))) {names.put(tag, name);}}));
            List<List<String>> order = new ArrayList<>();
            for (JsonNode list : root.get("patchObservations")) {
                assertEquals(order.size(), list.get("gameLoop").asInt());
                order.add(list.get("rawOrder").valueStream().map(t -> names.get(t.asLong())).filter(java.util.Objects::nonNull).toList());
            }
            sim.turnOrder = all -> {
                int row = traces.get("w-0").size();   // the one this loop makes
                if (row >= order.size()) {return;}    // the last tick goes on past the recording
                List<String> now = order.get(row);
                assertEquals(all.size(), now.size());
                all.sort(Comparator.comparingInt(w -> now.indexOf(w.tag)));
            };
        }
        sim.setPerLoopCallback((loop, tag, pos, speed, task, target) -> traces.get(tag).add(position(pos)));
        int loops = sc2.values().iterator().next().size();
        for (int t = 0; traces.get("w-0").size() < loops; t++) {sim.tick(t * (double) SimulatedWorker.LOOPS_PER_TICK);}
        Map<Pos, List<Pos>> em = new TreeMap<>();
        for (List<Pos> trace : traces.values()) {em.put(trace.get(0), trace);}
        return new Start(sc2Orders, emOrders, sc2, firstArrival, em);
    }

    private static int patchAt(float x, float y) {
        for (int i = 0; i < PATCHES.length; i++) {
            if (PATCHES[i][0] == x && PATCHES[i][1] == (y < 104 ? 208 - y : y)) {return i;}
        }
        return -1;
    }

    private static List<Pos> positionsAt(Map<Pos, List<Pos>> traces, int loop) {
        return traces.values().stream().map(t -> t.get(loop)).sorted().toList();
    }

    private static Pos position(JsonNode o) {
        return new Pos((int) Math.round(o.get("x").asDouble() * 4096), (int) Math.round(o.get("y").asDouble() * 4096));
    }

    private static Pos position(Point2d p) {return new Pos(Math.round(p.x() * 4096), Math.round(p.y() * 4096));}
}
