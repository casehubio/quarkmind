package io.quarkmind.sc2.emulated;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.Resource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Level 1 of the physics ladder (docs/sc2-physics-constants.md §0): one worker, one patch, whole mining cycles.
 *
 * <p>A live worker starts on SC2's own first deposit point and then runs free. Nothing is corrected on the way, and
 * nothing has a tolerance: cycle lengths and the number of loops at SC2's exact position must be equal to the values
 * here. If a change improves one, raise it; never lower one.
 */
class LiveWorkerCycleTest {

    /** TorchesAIE, top base. The bottom base is the same with y mirrored to 208 - y. */
    private static final float[][] PATCHES = {{125, 165.5f}, {131, 159.5f}, {131, 161.5f}, {126, 166.5f},
                                              {130, 164.5f}, {129, 165.5f}, {132, 160.5f}, {131, 163.5f}};

    /** Patches whose cycles all have SC2's length. */
    @ParameterizedTest(name = "{0}")
    @CsvSource({"debug-create-1w, 0", "debug-create-1w-p0, 0", "debug-create-1w-p1, 1", "debug-create-1w-p2, 2",
                "debug-create-1w-p3, 3", "debug-create-1w-p4, 4", "debug-create-1w-p6, 6"})
    void cycleLengthsEqualSC2(String recording, int patch) throws Exception {
        Run run = run(recording, patch);
        assertEquals(run.sc2Cycles, run.emCycles);
    }

    /**
     * Open gaps, pinned so that they cannot move unnoticed. Move a line up to the test above when it matches.
     *
     * <p>P5: two of its three cycles had SC2's length while the EM braked by a wrong rule. With SC2's rule a rounding of
     * 1 fp (rung 1d) makes the speed 720 instead of 719, and the worker brakes a loop too early.
     */
    @ParameterizedTest(name = "{0}")
    @CsvSource({"debug-create-1w-p5, 5, 123 121 121, 123 123 126",
                "debug-create-1w-p7, 7, 120 120 120, 120 119 119", "debug-create-1w-far, 7, 119 119 119, 119 119 121"})
    void openCycleGaps(String recording, int patch, String sc2, String em) throws Exception {
        Run run = run(recording, patch);
        assertEquals(sc2, join(run.sc2Cycles));
        assertEquals(em, join(run.emCycles));
    }

    /** Loops at SC2's exact position. Closed only when the count equals the total. */
    @ParameterizedTest(name = "{0}")
    @CsvSource({"debug-create-1w, 0, 234, 470", "debug-create-1w-p0, 0, 403, 472", "debug-create-1w-p1, 1, 471, 471",
                "debug-create-1w-p2, 2, 106, 471", "debug-create-1w-p3, 3, 79, 428", "debug-create-1w-p4, 4, 112, 440",
                "debug-create-1w-p5, 5, 30, 425", "debug-create-1w-p6, 6, 429, 429", "debug-create-1w-p7, 7, 18, 437",
                "debug-create-1w-far, 7, 24, 440"})
    void loopsAtSC2sExactPosition(String recording, int patch, int exact, int total) throws Exception {
        Run run = run(recording, patch);
        assertEquals(exact + " of " + total, run.exactLoops + " of " + run.comparedLoops);
    }

    /** From landing at the patch to the next step takes 54 loops on every visit. */
    @ParameterizedTest(name = "{0}")
    @CsvSource({"debug-create-1w, 0", "debug-create-1w-p0, 0", "debug-create-1w-p1, 1", "debug-create-1w-p2, 2",
                "debug-create-1w-p3, 3", "debug-create-1w-p4, 4", "debug-create-1w-p5, 5", "debug-create-1w-p6, 6",
                "debug-create-1w-p7, 7", "debug-create-1w-far, 7"})
    void standsAtThePatchAsLongAsSC2(String recording, int patch) throws Exception {
        Run           run = run(recording, patch);
        List<Integer> sc2 = rests(run.sc2);
        assertEquals(java.util.Collections.nCopies(sc2.size(), 54), sc2);
        assertEquals(sc2, rests(run.em).subList(0, sc2.size()));
    }

    /** The cargo appears 46 loops after the landing. */
    @ParameterizedTest(name = "{0}")
    @CsvSource({"debug-create-1w, 0", "debug-create-1w-p0, 0", "debug-create-1w-p1, 1", "debug-create-1w-p2, 2",
                "debug-create-1w-p3, 3", "debug-create-1w-p4, 4", "debug-create-1w-p5, 5", "debug-create-1w-p6, 6",
                "debug-create-1w-p7, 7", "debug-create-1w-far, 7"})
    void getsTheCargoOnSC2sLoop(String recording, int patch) throws Exception {
        Run           run = run(recording, patch);
        List<Integer> sc2 = cargoAfterLanding(run.sc2, run.sc2Cargo);
        assertEquals(java.util.Collections.nCopies(sc2.size(), 46), sc2);
        assertEquals(sc2, cargoAfterLanding(run.em, run.emCargo).subList(0, sc2.size()));
    }

    private static List<Integer> cargoAfterLanding(List<Pos> trace, List<Integer> cargoLoops) {
        List<Integer> out = new ArrayList<>();
        for (int loop : cargoLoops) {
            int landed = loop;
            while (landed > 0 && trace.get(landed).equals(trace.get(landed - 1))) {landed--;}
            out.add(loop - landed);
        }
        return out;
    }

    /** Lengths of the completed stays, from the landing loop to the loop of the next step. */
    private static List<Integer> rests(List<Pos> trace) {
        List<Integer> out = new ArrayList<>();
        int           still = 0;
        for (int i = 1; i < trace.size(); i++) {
            if (trace.get(i).equals(trace.get(i - 1))) {
                still++;
            } else {
                if (still > 0) {out.add(still + 1);}
                still = 0;
            }
        }
        return out;
    }

    /** SC2 lands on the deposit point in one loop and takes the first step out in the next. */
    @Test
    void depositPointIsReachedBeforeTheFirstStepOut() throws Exception {
        Run run = run("debug-create-1w-p1", 1);
        for (int loop : run.sc2DepositLoops) {
            assertEquals(run.sc2.get(loop).toString(), run.em.get(loop).toString(), "position on deposit loop " + loop);
        }
    }

    private record Pos(int x, int y) {}

    private record Run(List<Pos> sc2, List<Pos> em, List<Integer> sc2DepositLoops, List<Integer> sc2Cycles,
                       List<Integer> emCycles, List<Integer> sc2Cargo, List<Integer> emCargo, int exactLoops, int comparedLoops) {}

    /** Loop 0 of both traces is SC2's first deposit point. */
    private static Run run(String recording, int patch) throws Exception {
        JsonNode observations;
        try (InputStream in = LiveWorkerCycleTest.class.getResourceAsStream("/profiler/" + recording + "-run1.json")) {
            observations = new ObjectMapper().readTree(in).get("observations");
        }
        List<Pos>     sc2      = new ArrayList<>();
        List<Integer> deposits = new ArrayList<>();
        List<Integer> sc2Cargo = new ArrayList<>();
        boolean       carried  = false;
        Pos           previous = null;
        for (JsonNode o : observations) {
            Pos     now      = new Pos((int) Math.round(o.get("x").asDouble() * 4096), (int) Math.round(o.get("y").asDouble() * 4096));
            boolean carrying = o.get("carrying").asBoolean();
            if (carried && !carrying) {
                // The flag clears one loop after the worker lands on the deposit point.
                if (deposits.isEmpty()) {sc2.add(previous);}
                deposits.add(sc2.size() - 1);
            }
            if (!deposits.isEmpty()) {sc2.add(now);}
            if (!deposits.isEmpty() && carrying && !carried) {sc2Cargo.add(sc2.size() - 1);}
            carried  = carrying;
            previous = now;
        }

        boolean        bottom  = sc2.get(0).y < 104 * 4096;
        Point2d        base    = new Point2d(124.5f, bottom ? 48.5f : 159.5f);
        List<Resource> patches = new ArrayList<>();
        for (float[] p : PATCHES) {
            patches.add(new Resource("p-" + patches.size(), new Point2d(p[0], bottom ? 208 - p[1] : p[1]), 1500, false));
        }
        WorkerSimulation sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", base, patches);
        sim.onInitialWorkers(List.of("w"), base, "nexus");
        sim.placeAtDeposit("w", patch, sc2.get(0).x, sc2.get(0).y);

        List<Pos>     em         = new ArrayList<>(List.of(sc2.get(0)));
        List<Integer> deliveries = new ArrayList<>(List.of(0));
        List<Integer> emCargo    = new ArrayList<>();
        boolean[]     loaded     = {false};
        sim.setPerLoopCallback((loop, tag, pos, speed, task, target) -> {
            em.add(new Pos(Math.round(pos.x() * 4096), Math.round(pos.y() * 4096)));
            boolean cargo = sim.worker(tag).cargo > 0;
            if (cargo && !loaded[0]) {emCargo.add(em.size() - 1);}
            loaded[0] = cargo;
        });
        sim.setPhaseListener(new WorkerPhaseListener() {
            @Override
            public void onPhaseChange(String tag, WorkerPhase from, WorkerPhase to, double gameLoop) {}

            @Override
            public void onDelivery(String tag, double minerals, double gameLoop) {deliveries.add(em.size());}
        });
        for (int t = 0; em.size() < sc2.size(); t++) {sim.tick(t * (double) SimulatedWorker.LOOPS_PER_TICK);}

        int exact = 0;
        for (int i = 1; i < sc2.size(); i++) {if (sc2.get(i).equals(em.get(i))) {exact++;}}
        return new Run(sc2, em, deposits, lengths(deposits, deposits.size()), lengths(deliveries, deposits.size()),
                       sc2Cargo, emCargo, exact, sc2.size() - 1);
    }

    private static List<Integer> lengths(List<Integer> loops, int count) {
        List<Integer> out = new ArrayList<>();
        for (int i = 1; i < Math.min(count, loops.size()); i++) {out.add(loops.get(i) - loops.get(i - 1));}
        return out;
    }

    private static String join(List<Integer> values) {
        return String.join(" ", values.stream().map(String::valueOf).toList());
    }
}
