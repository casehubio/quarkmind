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
 * One worker alone on the map, walking to P4 from the tile three to the side of the nexus (rung 1h of the physics ladder,
 * docs/sc2-path-finder.md). Its straight line reaches P4's footprint exactly 0.25 tiles from P7's corner, and
 * SC2 goes round. Recordings {@code noenemy/lone-s30-p4-*}, no enemy on the map. No tolerance.
 */
class LoneWalkTest {

    private static final int       P4      = 4;

    /**
     * The corner of P7 is at (130, 164). On the bottom base SC2 steers for the point 0.3125 beside it, on the top base for
     * the point 906 fp beside and 906 fp past it, on the mesh edge that crosses P4 there (rung 1i).
     */
    @ParameterizedTest(name = "{0}")
    @CsvSource({"bot-a, 531200, 180224", "top-a, 531574, 672650"})
    void goesRoundACornerAtExactlyAQuarterTile(String recording, int x, int y) throws Exception {
        Walk walk = walk(recording);
        assertEquals(List.of(x, y), List.of(walk.firstAim[0], walk.firstAim[1]));
    }

    /**
     * SC2 measures the clearance along the whole line to the patch's centre, not only to its edge (rung 1i). From here the
     * line to P4 ends 1080 fp from P7 at the edge but passes it at 955 on the way to the centre. SC2 goes round: all 27 steps
     * of {@code noenemy/fill-unq-w1-d-bot-a} head for this corner point.
     */
    @org.junit.jupiter.api.Test
    void theLineIsMeasuredToTheCentreOfThePatch() {
        SimulatedWorker w = new RecordedWalks.Walk("fill-unq-w1-d-bot-a", 0, 0, true, false, P4, 1, new int[0][]).worker();
        assertEquals("531200,180224", w.computeAim(525715, 191009)[0] + "," + w.computeAim(525715, 191009)[1]);
    }

    /**
     * A point beside a corner is let go of as soon as the whole line to the patch's centre is clear (rung 1i). Two loops of
     * {@code noenemy/corner-s1-top-a} (69 and 70): the line passes P7 at 1019 fp and SC2 still steers for the corner, one loop later it passes at
     * 1027 and SC2 steers for P4.
     */
    @org.junit.jupiter.api.Test
    void aPointBesideACornerIsLetGoWhenTheLineToTheCentreIsClear() {
        SimulatedWorker w = new RecordedWalks.Walk("corner-s1-top-a", 0, 0, false, false, P4, 1, new int[0][]).worker();
        w.computeAim(525715, 660958);
        assertEquals("531574,672650", w.computeAim(529814, 669146)[0] + "," + w.computeAim(529814, 669146)[1]);
        assertEquals("532480,673792", w.computeAim(529985, 669488)[0] + "," + w.computeAim(529985, 669488)[1]);
    }


    /**
     * A worker lets go of a corner point when the point is not farther away than its last step was long (rung 1i). The closest calls recorded
     * without an enemy: home from P3 on the bottom base, last step 396.045 fp, SC2 still steers for a corner point 396.081 fp away; to P3 on
     * the top base, last step 316.471 fp, it has let go of one 316.183 fp away. And one exactly as far away as the last step, (711, -110):
     * to P6 on the top base, {@code debug-create-36w-top-a} loop 660, SC2 has let go and steers for the next (#931).
     */
    @Test
    void letsGoOfACornerPointNotFartherThanItsLastStep() {
        PathFinder.Walk home = TorchesAIE.home(true).walk(), toP3 = TorchesAIE.toPatch(false, 3).walk(), toP6 = TorchesAIE.toPatch(false, 6).walk();
        assertEquals("540672,664832", aim(toP6, 539250, 665052, 0, 0));
        assertEquals("541952,662647", aim(toP6, 539961, 664942, 711, -110));
        assertEquals("517376,176128", aim(home, 517412, 173542, 0, 0));   // where the walk begins
        assertEquals("517376,176128", aim(home, 517384, 175732, -6, 396));
        assertEquals("517376,675840", aim(toP3, 516424, 674387, 0, 0));
        assertEquals("517376,679936", aim(toP3, 517202, 675576, 173, 265));
    }

    private static String aim(PathFinder.Walk walk, int x, int y, long stepX, long stepY) {
        int[] aim = walk.aim(x, y, stepX * stepX + stepY * stepY);
        return aim[0] + "," + aim[1];
    }
/**
     * SC2 brakes when position + velocity * n / 2 lies inside the target's outline, n being the loops needed to stop (rung
     * 1i). Loop 160 of {@code noenemy/lone-s30-p4-bot-a} on the way home, at 719.44 fp per loop: SC2's own step is (-522,433).
     */
    @org.junit.jupiter.api.Test
    void brakesWhenTheStoppingPointIsInsideTheOutline() {
        SimulatedWorker w = new RecordedWalks.Walk("lone-s30-p4-bot-a", 0, 139, true, true, P4, 1, new int[0][]).worker();
        w.posXFp = 523690;
        w.posYFp = 187277;
        w.velXFp = -554;
        w.velYFp = 459;
        w.moveOneLoop();
        assertEquals("-522,433", w.velXFp + "," + w.velYFp);
    }

    /** Open gap: loops of the walk at SC2's exact position. Raise it when it improves, never lower it. */
    @ParameterizedTest(name = "{0}")
    @CsvSource({"bot-a, 40 of 40", "top-a, 41 of 41"})
    void loopsAtSC2sExactPosition(String recording, String expected) throws Exception {
        Walk walk  = walk(recording);
        int  exact = 0;
        for (int i = 1; i <= walk.length; i++) {if (walk.em.get(i).equals(walk.sc2.get(i))) {exact++;}}
        assertEquals(expected, exact + " of " + walk.length);
    }

    /** SC2 against SC2: a second launch from the same base gives the same walk, loop for loop. */
    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({"top-a, top-b", "bot-a, bot-b"})
    void aSecondLaunchIsTheSame(String one, String other) throws Exception {
        assertEquals(walk(one).sc2, walk(other).sc2);
    }

    /** SC2 against SC2: among the 12 of the real start the worker from this tile walks as it does alone. */
    @ParameterizedTest(name = "{0} {1}")
    @CsvSource({"bot-a, bot-a, 40", "top-a, top-a, 41"})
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
        try (InputStream in = LoneWalkTest.class.getResourceAsStream("/profiler/noenemy/lone-s30-p4-" + recording + "-run1.json")) {
            root = new ObjectMapper().readTree(in);
        }
        List<Pos> sc2 = new ArrayList<>();
        for (JsonNode o : root.get("observations")) {sc2.add(new Pos(fp(o.get("x").asDouble()), fp(o.get("y").asDouble())));}
        int length = 1;
        while (!sc2.get(length + 1).equals(sc2.get(length))) {length++;}

        boolean        bottom  = root.get("thPosition").get(1).asDouble() < 104;
        Point2d        base    = TorchesAIE.nexus(bottom);
        WorkerSimulation sim = new WorkerSimulation();
        sim.setGeysers(TorchesAIE.geysers(bottom));
        sim.onTownHallCompleted("nexus", base, TorchesAIE.patches(bottom));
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
