package io.quarkmind.sc2.emulated;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

/**
 * Rung 2a (#924): when a worker leaves a patch, and when the next one starts to mine there. The rules are SC2's, counted in
 * {@code profiler/decision-facts.py} on every recording without an enemy: "next harvest" 13407 for and 1 against, "first come" 1628 and 0,
 * "pause" 16897 and 0, "next loop". Here the emulator has to keep them on every loop of a whole game start, with free and with crowded patches.
 */
class NextHarvestTest {

    private static final int LOOPS = 2200;

    /** The state after one loop. The patch is null when the worker is not under way to one or mining there. */
    private record Row(int x, int y, MineralPatch patch, boolean carrying) {
        boolean at(Row other) {return x == other.x && y == other.y;}
    }

    /** {@code there}: the loop the worker stands at the patch, or the one after its new order when it was sent on and need not walk. */
    private record Harvest(int cargo, int there) {}

    /** The cargo comes 46 loops after the worker is there or after the last cargo at that patch, whichever is later. First come, first served. */
    @ParameterizedTest(name = "{0} workers, bottom base {1}")
    @CsvSource({"8, true", "12, true", "12, false", "16, true", "24, true", "24, false"})
    void aPatchIsFreeOnTheLoopTheCargoAppears(int workers, boolean bottom) {
        Map<MineralPatch, List<Harvest>> byPatch = new java.util.LinkedHashMap<>();
        for (List<Row> rows : run(workers, bottom).values()) {
            for (int i = 1; i < rows.size(); i++) {
                Row before = rows.get(i - 1);
                if (!rows.get(i).carrying || before.carrying) {continue;}
                int landed = i - 1, ordered = i - 1;
                while (landed > 0 && rows.get(landed - 1).at(before)) {landed--;}
                while (ordered > 0 && rows.get(ordered - 1).patch == before.patch) {ordered--;}
                byPatch.computeIfAbsent(before.patch, p -> new ArrayList<>()).add(new Harvest(i, ordered <= landed ? landed : ordered + 1));
            }
        }
        List<String> wrong    = new ArrayList<>();
        int          harvests = 0, takenOver = 0;
        for (List<Harvest> at : byPatch.values()) {
            at.sort(java.util.Comparator.comparingInt(Harvest::cargo));
            for (int i = 0; i < at.size(); i++) {
                Harvest h    = at.get(i);
                int     last = i == 0 ? 0 : at.get(i - 1).cargo;
                harvests++;
                if (h.there < last) {takenOver++;}
                if (h.cargo != Math.max(h.there, last) + 46) {wrong.add("there " + h.there + ", last cargo " + last + ", cargo " + h.cargo);}
                for (Harvest later : at.subList(i + 1, at.size())) {
                    if (later.there < h.there) {wrong.add("there " + later.there + " but after the one of " + h.there);}
                }
            }
        }
        assertEquals(List.of(), wrong);
        assertNotEquals(0, harvests);
        assertNotEquals(0, takenOver, "nobody waited");
    }

    /** The first step home comes 8 loops after the cargo, also when the next worker already mines there. */
    @ParameterizedTest(name = "{0} workers, bottom base {1}")
    @CsvSource({"8, true", "12, true", "12, false", "16, true", "24, true", "24, false"})
    void theMinerStandsEightLoopsWithItsCargo(int workers, boolean bottom) {
        List<Integer> pauses = new ArrayList<>();
        for (List<Row> rows : run(workers, bottom).values()) {
            for (int i = 1; i < rows.size(); i++) {
                if (!rows.get(i).carrying || rows.get(i - 1).carrying) {continue;}
                int step = i + 1;
                while (step < rows.size() && rows.get(step).at(rows.get(i))) {step++;}
                if (step < rows.size()) {pauses.add(step - i);}
            }
        }
        assertNotEquals(0, pauses.size());
        assertEquals(java.util.Collections.nCopies(pauses.size(), 8), pauses);
    }

    /** It arrives on loop n; on loop n + 1 the order names the next patch and the first step is made, from rest however fast it came. Only one that stands at the next patch already does not walk. */
    @ParameterizedTest(name = "{0} workers, bottom base {1}")
    @CsvSource({"12, true", "12, false", "16, true", "24, true", "24, false"})
    void aWorkerSentOnStepsOnTheLoopAfterItsArrival(int workers, boolean bottom) {
        List<String> wrong  = new ArrayList<>();
        int          sentOn = 0, fast = 0;
        for (var worker : run(workers, bottom).entrySet()) {
            List<Row> rows = worker.getValue();
            for (int i = 2; i < rows.size(); i++) {
                Row now = rows.get(i), before = rows.get(i - 1);
                if (now.patch == null || before.patch == null || now.patch == before.patch) {continue;}
                sentOn++;
                // One that need not walk is there on the loop after its order and can be sent on again on the one after that: 10 of 10 in SC2.
                boolean noWalk = i > 2 && rows.get(i - 2).patch != rows.get(i - 3).patch;
                if (before.at(rows.get(i - 2)) && !noWalk) {wrong.add(worker.getKey() + " stood before it was sent on, loop " + i);}
                if (now.at(before) && !WorkerSimulation.isInsidePatchOutline(new io.quarkmind.domain.Point2d(now.x / 4096f, now.y / 4096f), now.patch.position)) {
                    wrong.add(worker.getKey() + " stands on loop " + i);
                }
                int step = VelocityBlend.lengthRounded(now.x - before.x, now.y - before.y);
                if (step > VelocityBlend.ACCEL) {wrong.add(worker.getKey() + " keeps its speed on loop " + i + ", first step " + step);}
                if (VelocityBlend.lengthRounded(before.x - rows.get(i - 2).x, before.y - rows.get(i - 2).y) > 2 * VelocityBlend.ACCEL) {fast++;}
            }
        }
        assertEquals(List.of(), wrong);
        assertNotEquals(0, sentOn);
        assertNotEquals(0, fast, "nobody arrived faster than 80 fp per loop: only then a start from rest is not the same as braking");
    }

    /**
     * SC2's own places, loop by loop ({@code p3-right-26-top-a}, only these two workers on the map): one stands at P4 and mines since loop 70, the
     * other lands there on loop 77 with 516 fp per loop and is sent on to P7. Its first step is 39 fp, the next 78, 117: from rest (#931).
     * From SC2 are the places of both on loop 75, the speed of the second and that it brakes; all the rest the game does by itself, to its stop at P7 on loop 98.
     */
    @org.junit.jupiter.api.Test
    void aWorkerSentOnWalksAsInTheRecording() throws java.io.IOException {
        var recording = new com.fasterxml.jackson.databind.ObjectMapper().readTree(java.nio.file.Path.of("src/test/resources/profiler/noenemy/p3-right-26-top-a-run1.json").toFile());
        assertEquals(true, recording.path("opponentRemoved").asBoolean(), "no enemy lived");
        Map<Long, Map<Integer, int[]>> sc2 = new TreeMap<>();
        for (var r : recording.get("observations")) {
            sc2.computeIfAbsent(r.get("tag").asLong(), t -> new TreeMap<>())
               .put(r.get("gameLoop").asInt(), new int[]{(int) Math.round(r.get("x").asDouble() * 4096), (int) Math.round(r.get("y").asDouble() * 4096)});
        }
        assertEquals(java.util.Set.of(4354211842L, 4354473986L), sc2.keySet());
        int[]               miner = sc2.get(4354211842L).get(75);
        Map<Integer, int[]> at    = sc2.get(4354473986L);
        WorkerSimulation    sim   = new WorkerSimulation();
        sim.setGeysers(TorchesAIE.geysers(false));
        sim.setTerrainGrid(TorchesAIE.terrain());         // the edge of the ground is near: without it the first step is 4 fp off
        sim.onTownHallCompleted("nexus", TorchesAIE.nexus(false), TorchesAIE.patches(false));
        sim.onInitialWorkers(List.of("miner", "w"), TorchesAIE.nexus(false), "nexus");
        sim.preparePhysicsTick(74);
        sim.placeAtDeposit("miner", 4, miner[0], miner[1]);
        sim.worker("w").task = WorkerTask.IDLE;           // out of the way until SC2's place on loop 75
        sim.stepOneLoop(74);
        sim.worker("w").task = WorkerTask.MINING_MINERALS;
        sim.placeAtDeposit("w", 4, at.get(75)[0], at.get(75)[1]);
        SimulatedWorker w = sim.worker("w");
        w.velXFp  = at.get(75)[0] - at.get(74)[0];
        w.velYFp  = at.get(75)[1] - at.get(74)[1];
        w.braking = true;
        for (int loop = 76; loop <= 99; loop++) {
            sim.stepOneLoop(loop);
            assertEquals(List.of(at.get(loop)[0], at.get(loop)[1]), List.of(w.posXFp, w.posYFp), "loop " + loop);
        }
        assertEquals(7, sim.bases().get(0).patches().indexOf(w.assignedPatch));
    }

    /**
     * "First come" also when the miner is gone before its cargo. SC2 is counted for the normal handover only (1628 of 1628); for a
     * killed miner with two waiting nothing is counted yet (rung 6, #906). Until it is, the one rule holds here too, and not the order of the shuffle.
     */
    @org.junit.jupiter.api.Test
    void whoLandedFirstMinesNextWhenTheMinerDies() {
        List<String> wrong = new ArrayList<>();
        int          cases = 0;
        for (int stop = 5; stop < 60; stop++) {
            WorkerSimulation sim = started(40, true);
            for (int t = 0; t < stop; t++) {sim.tick(t * (double) SimulatedWorker.LOOPS_PER_TICK);}
            for (MineralPatch patch : List.copyOf(sim.bases().get(0).patches())) {
                List<SimulatedWorker> waiting = sim.allWorkers().stream().filter(w -> w.assignedPatch == patch && w.waitingSinceLoop > 0)
                                                   .sorted(java.util.Comparator.comparingDouble(w -> w.landedLoop)).toList();
                if (patch.miners.isEmpty() || waiting.size() < 2 || waiting.get(0).landedLoop == waiting.get(1).landedLoop) {continue;}
                sim.onWorkerDied(patch.miners.get(0).tag);
                sim.tick(stop * (double) SimulatedWorker.LOOPS_PER_TICK);
                cases++;
                if (patch.miners.get(0) != waiting.get(0)) {wrong.add("tick " + stop + ": landed on " + waiting.get(0).landedLoop + " and waits, " + patch.miners.get(0).landedLoop + " mines");}
                break;
            }
        }
        assertEquals(List.of(), wrong);
        assertNotEquals(0, cases);
    }

    /**
     * Nothing of the old trip is left on a worker that was taken off and is sent to a patch again: it does not wait there yet, it does not stand
     * still first, and it does not count there as one that was sent on from another patch.
     */
    @org.junit.jupiter.api.Test
    void aWorkerTakenOffAndSentAgainStartsAfresh() {
        List<String> wrong   = new ArrayList<>();
        int          waited  = 0, stood = 0, sentOn = 0;
        for (int stop = 5; stop < 60; stop++) {
            WorkerSimulation sim = started(24, true);
            for (int t = 0; t < stop; t++) {sim.tick(t * (double) SimulatedWorker.LOOPS_PER_TICK);}
            double now = stop * (double) SimulatedWorker.LOOPS_PER_TICK;
            for (SimulatedWorker w : sim.allWorkers()) {
                if (w.waitingSinceLoop > 0) {waited++;}
                if (w.walkStartLoop > now) {stood++;}
                if (w.rerouted) {sentOn++;}
            }
            sim.pauseAllWorkers();
            sim.syncMineralWorkersFromGt(new int[]{24});
            for (SimulatedWorker w : sim.allWorkers()) {
                if (w.waitingSinceLoop > 0 || w.walkStartLoop > now || w.rerouted) {
                    wrong.add("tick " + stop + ": " + w.tag + " waits since " + w.waitingSinceLoop + ", walks from " + w.walkStartLoop + ", was sent on " + w.rerouted);
                }
            }
        }
        assertEquals(List.of(), wrong);
        assertNotEquals(0, waited);
        assertNotEquals(0, stood);
        assertNotEquals(0, sentOn);
    }

    private static WorkerSimulation started(int workers, boolean bottom) {
        WorkerSimulation sim = new WorkerSimulation();
        sim.setGeysers(TorchesAIE.geysers(bottom));
        sim.onTownHallCompleted("nexus", TorchesAIE.nexus(bottom), TorchesAIE.patches(bottom));
        sim.onInitialWorkers(IntStream.range(0, workers).mapToObj(i -> "w-" + i).toList(), TorchesAIE.nexus(bottom), "nexus");
        return sim;
    }

    /**
     * Open, pinned exactly (rung 6, #906): a worker starts on a patch that is already empty, mines a whole harvest there and goes home with
     * nothing. P4 holds 50 minerals here. SC2 is not on record for a patch that runs out while others wait or are on the way. Per worker
     * the loops from its start on the empty patch to the end of that harvest.
     */
    @ParameterizedTest(name = "{0} workers, bottom base {1}")
    @CsvSource(delimiter = '|', textBlock = """
            12 | true  | 649-694
            12 | false | 648-693
            24 | true  | 485-530, 531-576
            24 | false | 485-530, 531-576
            """)
    void aWorkerMinesAnEmptyPatchForAWholeHarvest(int workers, boolean bottom, String expected) {
        WorkerSimulation sim = started(workers, bottom);
        MineralPatch     p4  = sim.bases().get(0).patches().stream().filter(p -> p.position.x() == 130f).findFirst().orElseThrow();
        p4.harvest(p4.remainingMinerals() - 50);
        Map<String, int[]> onEmpty = new java.util.LinkedHashMap<>();
        // The loop is the simulation's own: the workers report in another order on every loop, so none of them can serve as the clock.
        sim.setPerLoopCallback((loop, tag, pos, speed, task, target) -> {
            if (p4.isDepleted() && p4.miners.contains(sim.worker(tag)) && task == WorkerTask.MINING_MINERALS) {
                onEmpty.computeIfAbsent(tag, k -> new int[]{(int) loop + 1, 0})[1] = (int) loop + 1;
            }
        });
        for (int t = 0; t * SimulatedWorker.LOOPS_PER_TICK < LOOPS; t++) {sim.tick(t * (double) SimulatedWorker.LOOPS_PER_TICK);}
        assertEquals(expected, onEmpty.values().stream().map(l -> l[0] + "-" + l[1]).collect(java.util.stream.Collectors.joining(", ")));
    }

    /** Every worker's state from loop 0 on, from SC2's twelve places at the start of the game (more workers start on the same places). */
    private static Map<String, List<Row>> run(int workers, boolean bottom) {
        WorkerSimulation       sim  = started(workers, bottom);
        Map<String, List<Row>> rows = new TreeMap<>();
        Map<String, MineralPatch> order = new java.util.HashMap<>();   // as SC2 shows it: an order given on one loop is seen on the next
        for (SimulatedWorker w : sim.allWorkers()) {
            rows.put(w.tag, new ArrayList<>(List.of(row(w, w.assignedPatch))));
            order.put(w.tag, w.assignedPatch);
        }
        sim.setPerLoopCallback((loop, tag, pos, speed, task, target) -> {
            SimulatedWorker w = sim.worker(tag);
            rows.get(tag).add(row(w, order.put(tag, w.assignedPatch)));
        });
        for (int t = 0; t * SimulatedWorker.LOOPS_PER_TICK < LOOPS; t++) {sim.tick(t * (double) SimulatedWorker.LOOPS_PER_TICK);}
        return rows;
    }

    private static Row row(SimulatedWorker w, MineralPatch order) {
        return new Row(w.posXFp, w.posYFp, w.cargo > 0 ? null : order, w.cargo > 0);
    }
}
