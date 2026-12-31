package io.quarkmind.sc2.emulated;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkmind.domain.Point2d;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Level 1 of the ladder (docs/sc2-worker-ladder.md): one worker, one patch, whole mining cycles.
 *
 * <p>A live worker starts on SC2's own first deposit point and then runs free. Nothing is corrected on the way, and
 * nothing has a tolerance: cycle lengths and the number of loops at SC2's exact position must be equal to the values
 * here. If a change improves one, raise it; never lower one.
 */
class LiveWorkerCycleTest {

    /** TorchesAIE, top base. The bottom base is the same with y mirrored to 208 - y. */

    /** One worker alone, one patch per launch, both bases, no enemy on the map: name, patch, loops after the first deposit. A second launch of each is the same. */
    private static final String RECORDINGS = """
            one-worker-p0-top-a, 0, 687
            one-worker-p1-top-a, 1, 684
            one-worker-p2-top-a, 2, 687
            one-worker-p3-top-a, 3, 673
            one-worker-p4-top-a, 4, 680
            one-worker-p5-top-a, 5, 669
            one-worker-p6-top-a, 6, 679
            one-worker-p7-top-a, 7, 680
            one-worker-p0-bot-a, 0, 685
            one-worker-p1-bot-a, 1, 684
            one-worker-p2-bot-a, 2, 687
            one-worker-p3-bot-a, 3, 673
            one-worker-p4-bot-a, 4, 680
            one-worker-p5-bot-a, 5, 670
            one-worker-p6-bot-a, 6, 679
            one-worker-p7-bot-a, 7, 679
            """;

    /** Patches whose cycles all have SC2's length. */
    @ParameterizedTest(name = "{0}")
    @CsvSource(textBlock = RECORDINGS)
    void cycleLengthsEqualSC2(String recording, int patch) throws Exception {
        Run run = run(recording, patch);
        assertEquals(run.sc2Cycles, run.emCycles);
    }

    /** Loops at SC2's exact position. Closed only when the count equals the total. */
    @ParameterizedTest(name = "{0}")
    @CsvSource(textBlock = RECORDINGS)
    void loopsAtSC2sExactPosition(String recording, int patch, int total) throws Exception {
        Run run = run(recording, patch);
        assertEquals(total + " of " + total, run.exactLoops + " of " + run.comparedLoops);
    }

    /** From landing at the patch to the next step takes 54 loops on every visit. */
    @ParameterizedTest(name = "{0}")
    @CsvSource(textBlock = RECORDINGS)
    void standsAtThePatchAsLongAsSC2(String recording, int patch) throws Exception {
        Run           run = run(recording, patch);
        List<Integer> sc2 = rests(run.sc2);
        assertEquals(java.util.Collections.nCopies(sc2.size(), 54), sc2);
        assertEquals(sc2, rests(run.em).subList(0, sc2.size()));
    }

    /** The cargo appears 46 loops after the landing. */
    @ParameterizedTest(name = "{0}")
    @CsvSource(textBlock = RECORDINGS)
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
        Run run = run("one-worker-p1-top-a", 1);
        for (int loop : run.sc2DepositLoops) {
            assertEquals(run.sc2.get(loop).toString(), run.em.get(loop).toString(), "position on deposit loop " + loop);
        }
    }
/** SC2 pays on the loop after the landing, the one on which the cargo is gone ({@code decision-facts.py}, "the minerals grow on the loop the cargo goes"). */
    @ParameterizedTest(name = "{0}")
    @CsvSource(textBlock = RECORDINGS)
    void paysOnTheLoopAfterTheLanding(String recording, int patch) throws Exception {
        Run           run = run(recording, patch);
        List<Integer> sc2 = run.sc2DepositLoops.stream().map(landing -> landing + 1).toList();
        assertEquals(sc2, run.emPaid.subList(0, sc2.size()));
    }


    private record Pos(int x, int y) {}

    private record Run(List<Pos> sc2, List<Pos> em, List<Integer> sc2DepositLoops, List<Integer> sc2Cycles,
                       List<Integer> emCycles, List<Integer> sc2Cargo, List<Integer> emCargo, List<Integer> emPaid, int exactLoops, int comparedLoops) {}

    /** Loop 0 of both traces is SC2's first deposit point. */
    private static Run run(String recording, int patch) throws Exception {
        JsonNode observations;
        try (InputStream in = LiveWorkerCycleTest.class.getResourceAsStream("/profiler/noenemy/" + recording + "-run1.json")) {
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
        Point2d        base    = TorchesAIE.nexus(bottom);
        WorkerSimulation sim = new WorkerSimulation();
        sim.setGeysers(TorchesAIE.geysers(bottom));
        sim.onTownHallCompleted("nexus", base, TorchesAIE.patches(bottom));
        sim.onInitialWorkers(List.of("w"), base, "nexus");
        sim.placeAtDeposit("w", patch, sc2.get(0).x, sc2.get(0).y);

        List<Pos>     em         = new ArrayList<>(List.of(sc2.get(0)));
        List<Integer> deliveries = new ArrayList<>(List.of(1));   // that of SC2's first deposit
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
                       sc2Cargo, emCargo, deliveries, exact, sc2.size() - 1);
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
