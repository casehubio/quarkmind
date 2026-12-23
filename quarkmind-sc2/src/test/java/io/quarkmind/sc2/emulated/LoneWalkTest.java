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
 * One worker alone on the map, walking to P4 from the tile three to the side of the nexus (rung 1h of the physics ladder,
 * docs/sc2-physics-constants.md §0). Its straight line reaches P4's footprint exactly 0.25 tiles from P7's corner, and
 * SC2 goes round. Recordings {@code lone-s30-p4-*}. No tolerance.
 */
class LoneWalkTest {

    private static final float[][] PATCHES = {{125, 165.5f}, {131, 159.5f}, {131, 161.5f}, {126, 166.5f},
                                              {130, 164.5f}, {129, 165.5f}, {132, 160.5f}, {131, 163.5f}};
    private static final int       P4      = 4;

    /** The corner of P7 is at (130, 164); SC2 steers for the point 0.3125 beside it. */
    @ParameterizedTest(name = "{0}")
    @CsvSource({"a", "b"})
    void goesRoundACornerAtExactlyAQuarterTile(String recording) throws Exception {
        Walk walk = walk(recording);
        int  y    = walk.bottom ? (208 - 164) * 4096 : 164 * 4096;
        assertEquals(List.of(531200, y), List.of(walk.firstAim[0], walk.firstAim[1]));
    }

    /** Open gap: loops of the walk at SC2's exact position. Raise it when it improves, never lower it. */
    @ParameterizedTest(name = "{0}")
    @CsvSource({"a, 40 of 40", "b, 0 of 41"})
    void loopsAtSC2sExactPosition(String recording, String expected) throws Exception {
        Walk walk  = walk(recording);
        int  exact = 0;
        for (int i = 1; i <= walk.length; i++) {if (walk.em.get(i).equals(walk.sc2.get(i))) {exact++;}}
        assertEquals(expected, exact + " of " + walk.length);
    }

    /** SC2 against SC2: a second launch from the same base gives the same walk, loop for loop. */
    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({"a, d", "b, c"})
    void aSecondLaunchIsTheSame(String one, String other) throws Exception {
        assertEquals(walk(one).sc2, walk(other).sc2);
    }

    /** SC2 against SC2: among the 12 of the real start the worker from this tile walks as it does alone. */
    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({"a, b, 40", "b, a, 41"})
    void amongTwelveItWalksAsItDoesAlone(String lone, String start, int loops) throws Exception {
        Walk            walk   = walk(lone);
        Pos             from   = walk.sc2.get(0);
        List<Pos>       among  = GameStartTest.start(start).sc2().get(new GameStartTest.Pos(from.x, from.y)).stream()
                                              .map(p -> new Pos(p.x(), p.y())).toList();
        assertEquals(walk.sc2.subList(0, loops + 1), among.subList(0, loops + 1));
    }

    record Pos(int x, int y) {}

    record Walk(boolean bottom, int length, List<Pos> sc2, List<Pos> em, int[] firstAim) {}

    private static Walk walk(String recording) throws Exception {
        JsonNode root;
        try (InputStream in = LoneWalkTest.class.getResourceAsStream("/profiler/lone-s30-p4-" + recording + "-run1.json")) {
            root = new ObjectMapper().readTree(in);
        }
        List<Pos> sc2 = new ArrayList<>();
        for (JsonNode o : root.get("observations")) {sc2.add(new Pos(fp(o.get("x").asDouble()), fp(o.get("y").asDouble())));}
        int length = 1;
        while (!sc2.get(length + 1).equals(sc2.get(length))) {length++;}

        boolean        bottom  = root.get("thPosition").get(1).asDouble() < 104;
        Point2d        base    = new Point2d(124.5f, bottom ? 48.5f : 159.5f);
        List<Resource> patches = new ArrayList<>();
        for (float[] p : PATCHES) {
            patches.add(new Resource("p-" + patches.size(), new Point2d(p[0], bottom ? 208 - p[1] : p[1]), 1500, false));
        }
        WorkerSimulation sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", base, patches);
        sim.onInitialWorkers(List.of("w"), base, "nexus");
        Pos start = sc2.get(0);
        sim.placeAtDeposit("w", P4, start.x, start.y);
        int[]     aim = sim.worker("w").computeAim(start.x, start.y);
        List<Pos> em  = new ArrayList<>(List.of(start));
        sim.setPerLoopCallback((loop, tag, pos, speed, task, target) -> em.add(new Pos(fp(pos.x()), fp(pos.y()))));
        for (int t = 0; em.size() <= length; t++) {sim.tick(t * (double) SimulatedWorker.LOOPS_PER_TICK);}
        return new Walk(bottom, length, sc2, em, aim);
    }

    private static int fp(double tiles) {return (int) Math.round(tiles * 4096);}
}
