package io.quarkmind.sc2.emulated;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Rung 2a (#924): when a worker leaves a patch, and when the next one starts to mine there. The rules are SC2's, counted in
 * {@code profiler/decision-facts.py} on every recording without an enemy: "next harvest" 13243 for and 1 against, "first come" 1618 and 0,
 * "pause" 16727 and 0, "next loop". Here the emulator has to keep them on every loop of a whole game start, with free and with crowded patches.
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
        assertTrue(harvests > 10 * workers, harvests + " harvests");
        assertTrue(workers == 8 || takenOver > 0, "nobody waited");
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
        assertTrue(pauses.size() > 10 * workers, pauses.size() + " pauses");
        assertEquals(java.util.Collections.nCopies(pauses.size(), 8), pauses);
    }

    /** It arrives on loop n; on loop n + 1 the order names the next patch and the first step is made. Only one that stands at the next patch already does not walk. */
    @ParameterizedTest(name = "{0} workers, bottom base {1}")
    @CsvSource({"12, true", "12, false", "16, true", "24, true", "24, false"})
    void aWorkerSentOnStepsOnTheLoopAfterItsArrival(int workers, boolean bottom) {
        List<String> wrong  = new ArrayList<>();
        int          sentOn = 0;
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
            }
        }
        assertEquals(List.of(), wrong);
        assertTrue(sentOn >= 5, sentOn + " sent on");
    }

    /** Every worker's state from loop 0 on, from SC2's twelve places at the start of the game (more workers start on the same places). */
    private static Map<String, List<Row>> run(int workers, boolean bottom) {
        WorkerSimulation sim  = new WorkerSimulation();
        List<String>     tags = IntStream.range(0, workers).mapToObj(i -> "w-" + i).toList();
        sim.setGeysers(TorchesAIE.geysers(bottom));
        sim.onTownHallCompleted("nexus", TorchesAIE.nexus(bottom), TorchesAIE.patches(bottom));
        sim.onInitialWorkers(tags, TorchesAIE.nexus(bottom), "nexus");
        Map<String, List<Row>> rows = new TreeMap<>();
        for (String tag : tags) {rows.put(tag, new ArrayList<>(List.of(row(sim.worker(tag)))));}
        sim.setPerLoopCallback((loop, tag, pos, speed, task, target) -> rows.get(tag).add(row(sim.worker(tag))));
        for (int t = 0; t * SimulatedWorker.LOOPS_PER_TICK < LOOPS; t++) {sim.tick(t * (double) SimulatedWorker.LOOPS_PER_TICK);}
        return rows;
    }

    private static Row row(SimulatedWorker w) {
        return new Row(w.posXFp, w.posYFp, w.cargo > 0 ? null : w.assignedPatch, w.cargo > 0);
    }
}
