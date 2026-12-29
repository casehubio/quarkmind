package io.quarkmind.sc2.emulated;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.Resource;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The smallest case of two workers sent on in one loop: {@code side-3w-p3-bot-a}, no enemy, three workers on the map. One mines at p3,
 * two land there on loop 85, no line that matters is blocked. One test for each fact.
 * What it does not prove: which of the two goes where. SC2 itself does it both ways ({@link #sc2GoesBothWaysFromTheSamePlaces}).
 */
class TwoSentOnInOneLoopTest {

    private static final int[] MINER = {517583, 173491};   // where they stand on loop 85, in 1/4096 tiles
    private static final int[] LEFT  = {517560, 173532};
    private static final int[] RIGHT = {517758, 173457};
    private static final int   NOBODY = -1;

    @Test
    void sc2SendsThemToTwoPatches() throws IOException {
        JsonNode recording = recording("side-3w-p3-bot-a");

        assertThat(order(recording, 85, LEFT)).isEqualTo(3);
        assertThat(order(recording, 85, RIGHT)).isEqualTo(3);
        assertThat(orderOnTheNextLoop(recording, 85, LEFT)).isEqualTo(5);
        assertThat(orderOnTheNextLoop(recording, 85, RIGHT)).isEqualTo(0);
    }

    /** Five workers, two launches, the same two places on loop 85: the patches change hands. */
    @Test
    void sc2GoesBothWaysFromTheSamePlaces() throws IOException {
        int[]    left   = {513613, 177596};
        int[]    right  = {514187, 177638};
        JsonNode first  = recording("gate1-5w-p0-bot-a");
        JsonNode second = recording("gate1-5w-p0-bot-b");

        assertThat(List.of(orderOnTheNextLoop(first, 85, left), orderOnTheNextLoop(first, 85, right))).containsExactly(7, 4);
        assertThat(List.of(orderOnTheNextLoop(second, 85, left), orderOnTheNextLoop(second, 85, right))).containsExactly(4, 7);
    }

    /** Judged as if the other were not sent on, both want p0. {@code ArrivalDecisionTest} read them so until 2026-12-29. */
    @Test
    void eachAloneWouldGoToP0() {
        assertThat(pick(LEFT, NOBODY)).isEqualTo(0);
        assertThat(pick(RIGHT, NOBODY)).isEqualTo(0);
    }

    @Test
    void theOneThatIsHandledSecondGoesToP5() {
        assertThat(pick(LEFT, 0)).isEqualTo(5);
        assertThat(pick(RIGHT, 0)).isEqualTo(5);
    }

    /** What can be compared with SC2 without knowing who comes first: every order hands out p0 and p5. */
    @Test
    void everyOrderHandsOutTheSamePatches() {
        assertThat(SentOnTogether.patchesHandedOut(List.of(arrival(1, LEFT), arrival(2, RIGHT)))).containsExactly("P0+P5");
    }

    /** The game itself: they land and are sent on on loop 85 and make the first step on loop 86, whichever of the two the shuffle takes first. */
    @Test
    void theGameSendsThemToTheSameTwoPatchesAsSc2() {
        Set<List<Integer>> ways = new HashSet<>();
        for (long seed = 1; seed <= 20; seed++) {ways.add(loops84To86OfTheGame(seed));}

        assertThat(ways).containsExactlyInAnyOrder(List.of(0, 5), List.of(5, 0));
    }

    /** Where the left and the right worker are sent. */
    private static List<Integer> loops84To86OfTheGame(final long seed) {
        WorkerSimulation sim = new WorkerSimulation();
        sim.setSeed(seed);
        sim.onTownHallCompleted("nexus", TorchesAIE.nexus(true), TorchesAIE.patches(true));
        sim.onInitialWorkers(List.of("miner", "left", "right"), TorchesAIE.nexus(true), "nexus");
        sim.preparePhysicsTick(84);
        sim.placeAtDeposit("miner", 3, MINER[0], MINER[1]);
        sim.stepOneLoop(84);
        sim.placeAtDeposit("left", 3, LEFT[0], LEFT[1]);
        sim.placeAtDeposit("right", 3, RIGHT[0], RIGHT[1]);
        sim.stepOneLoop(85);
        assertThat(new int[]{sim.worker("left").posXFp, sim.worker("left").posYFp}).as("lands on SC2's place").isEqualTo(LEFT);
        assertThat(new int[]{sim.worker("right").posXFp, sim.worker("right").posYFp}).as("lands on SC2's place").isEqualTo(RIGHT);
        sim.stepOneLoop(86);

        List<MineralPatch> patches = sim.bases().get(0).patches();
        assertThat(patches.get(3).miners).containsExactly(sim.worker("miner"));
        return List.of(patches.indexOf(sim.worker("left").assignedPatch), patches.indexOf(sim.worker("right").assignedPatch));
    }

    private static SentOnTogether.Arrival arrival(final long tag, final int[] at) {
        return new SentOnTogether.Arrival(tag, new Point2d(at[0] / 4096f, at[1] / 4096f), 3,
                                          sentOn -> patches(sentOn.values().stream().findFirst().orElse(NOBODY)));
    }

    private static int pick(final int[] at, final int claimed) {
        return WorkerSimulation.evaluateArrival(new Point2d(at[0] / 4096f, at[1] / 4096f), 3, patches(claimed)).targetPatchIndex();
    }

    /** One mines at p3 and has 40 loops left, nobody is anywhere else. {@code claimed}: the patch the other one was just sent to. */
    private static WorkerSimulation.PatchInfo[] patches(final int claimed) {
        List<Resource>               patches = TorchesAIE.patches(true);
        WorkerSimulation.PatchInfo[] infos   = new WorkerSimulation.PatchInfo[8];
        for (int i = 0; i < 8; i++) {
            Point2d centre = patches.get(i).position();
            int     there  = i == 3 ? 1 : 0;
            infos[i] = new WorkerSimulation.PatchInfo(SC2Fixed.fromFloat(centre.x()), SC2Fixed.fromFloat(centre.y()), false, there,
                                                      there == 1 ? 40 : Double.NaN, i == claimed ? 1 : 0, i == claimed ? 1 : there, false);
        }
        return infos;
    }

    private static JsonNode recording(final String name) throws IOException {
        JsonNode recording = new ObjectMapper().readTree(Path.of("src/test/resources/profiler/noenemy/" + name + "-run1.json").toFile());
        assertThat(recording.path("opponentRemoved").asBoolean()).as("no enemy lived").isTrue();
        return recording;
    }

    /** The patch in the order of the worker that stands there on that loop, p0 to p7. */
    private static int order(final JsonNode recording, final int loop, final int[] at) {
        return patch(recording, row(recording, loop, worker(recording, loop, at)));
    }

    private static int orderOnTheNextLoop(final JsonNode recording, final int loop, final int[] at) {
        return patch(recording, row(recording, loop + 1, worker(recording, loop, at)));
    }

    private static long worker(final JsonNode recording, final int loop, final int[] at) {
        for (JsonNode r : recording.get("observations")) {
            if (r.get("gameLoop").asInt() == loop && fp(r.get("x")) == at[0] && fp(r.get("y")) == at[1]) {return r.get("tag").asLong();}
        }
        throw new IllegalStateException("nobody stands there on loop " + loop);
    }

    private static JsonNode row(final JsonNode recording, final int loop, final long worker) {
        for (JsonNode r : recording.get("observations")) {
            if (r.get("gameLoop").asInt() == loop && r.get("tag").asLong() == worker) {return r;}
        }
        throw new IllegalStateException("no row of the worker on loop " + loop);
    }

    private static int patch(final JsonNode recording, final JsonNode row) {
        JsonNode       centre  = recording.get("patchPositions").get(row.get("orderTargetTag").asText());
        List<Resource> patches = TorchesAIE.patches(true);
        for (int i = 0; i < 8; i++) {
            if (patches.get(i).position().equals(new Point2d((float) centre.get(0).asDouble(), (float) centre.get(1).asDouble()))) {return i;}
        }
        throw new IllegalStateException("not a patch: " + centre);
    }

    private static int fp(final JsonNode tiles) {
        return SC2Fixed.fromFloat((float) tiles.asDouble());
    }
}
