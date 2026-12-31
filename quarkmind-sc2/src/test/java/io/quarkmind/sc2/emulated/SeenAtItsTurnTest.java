package io.quarkmind.sc2.emulated;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * SC2 handles its workers one after another. One that lands sees those handled before it as they are on this loop, and those handled after it as
 * they were on the last. So with a cargo that comes 25 loops after the landing it stays or leaves by the order alone. One test for each fact.
 * What it does not prove: how SC2 finds the order, a new one on every loop (physics doc §1b). That the rule holds over all recordings whose order
 * is known is counted by {@code decision-facts.py}.
 */
class SeenAtItsTurnTest {

    private static final int[]        MINER        = {517583, 173491};   // side-3w-p3-bot-a, loop 85, in 1/4096 tiles
    private static final int[]        LANDS        = {517758, 173457};
    private static final int[]        FIRST_STEP   = {517719, 173461};   // loop 86, to p0
    private static final int          PATCH        = 3;
    private static final List<String> MINER_FIRST  = List.of("miner", "lands");
    private static final List<String> LANDER_FIRST = List.of("lands", "miner");

    /** Two launches, the same places on loop 220, one worker lands at a patch with two: the order differs, and with it the patch. */
    @Test
    void sc2GoesTwoWaysFromTheSamePlaces() throws IOException {
        JsonNode first  = recording("fix-p0-q25-top-a");
        JsonNode second = recording("fix-p0-q25-top-b");

        assertThat(places(first, 220)).isEqualTo(places(second, 220));
        assertThat(sentTo(first, 220)).isNotEqualTo(sentTo(second, 220));
    }

    @Test
    void with25LeftItStaysWhenTheMinerWasHandledBefore() {
        assertThat(patchAfterLanding(25, MINER_FIRST)).isEqualTo(PATCH);
    }

    /** For it the miner still stands as on the loop before: 26 left. */
    @Test
    void with25LeftItLeavesWhenTheMinerComesAfter() {
        assertThat(patchAfterLanding(25, LANDER_FIRST)).isNotEqualTo(PATCH);
    }

    @Test
    void with24LeftItStaysInEitherOrder() {
        assertThat(patchAfterLanding(24, MINER_FIRST)).isEqualTo(PATCH);
        assertThat(patchAfterLanding(24, LANDER_FIRST)).isEqualTo(PATCH);
    }

    @Test
    void with26LeftItLeavesInEitherOrder() {
        assertThat(patchAfterLanding(26, MINER_FIRST)).isNotEqualTo(PATCH);
        assertThat(patchAfterLanding(26, LANDER_FIRST)).isNotEqualTo(PATCH);
    }

    /** It decides on the loop on which it lands and makes the first step on the next. */
    @Test
    void itLeavesOnTheNextLoop() {
        WorkerSimulation sim = landed(26, MINER_FIRST);

        assertThat(new int[]{sim.worker("lands").posXFp, sim.worker("lands").posYFp}).isEqualTo(LANDS);
        sim.stepOneLoop(sim.worker("miner").phaseEndLoop - 25);
        assertThat(new int[]{sim.worker("lands").posXFp, sim.worker("lands").posYFp}).isEqualTo(FIRST_STEP);
    }

    /** {@code ctl-unq-w1-c-bot-b}, loop 135: the cargo comes on the next loop, another one waits. Two stand there, but one of them has finished. */
    @Test
    void aMinerThatHasFinishedIsNotThereAnyMore() throws IOException {
        assertThat(targetsAround("ctl-unq-w1-c-bot-b", 135, 4356308994L)).as("SC2: it stays").hasSize(1);

        assertThat(patchBehindTwo(true, new int[][]{{514187, 177638}, {513902, 177616}, {513592, 177613}}, 1)).isZero();
    }

    /** {@code ctl-unq-w1-c-top-b}, loop 127: the cargo came on this loop, the next one has its turn after the one that lands. It has not begun, and is waited for. */
    @Test
    void oneThatHasNotBegunIsWaitedFor() throws IOException {
        assertThat(targetsAround("ctl-unq-w1-c-top-b", 127, 4355784706L)).as("SC2: it stays").hasSize(1);

        assertThat(patchBehindTwo(false, new int[][]{{513896, 674363}, {513579, 674380}, {514188, 674325}}, 0)).isZero();
    }

    /**
     * {@code gather-24w-p0-long-top-b}, loop 247: the cargo comes on this loop. The one that waits has its turn first and begins, 46 loops left; then
     * one lands and leaves; the miner that has finished has its turn last. A harvest begins at the turn of the one that begins it.
     */
    @Test
    void oneThatHasBegunBeforeTheMinersTurnIsNotWaitedFor() throws IOException {
        assertThat(targetsAround("gather-24w-p0-long-top-b", 247, 4356571138L)).as("SC2: it leaves").hasSize(2);

        assertThat(patchBehindTwo(false, new int[][]{{513896, 674363}, {513579, 674380}, {514188, 674325}}, 0, List.of("waits", "lands", "mines"))).isNotZero();
    }

    /**
     * {@code x25-top-d}, loop 227. Three belong to patch 7: one has just finished, one waits, and one walks there from the nexus. The last does not
     * count, so 7 has one worker with 0 loops left, like any other acceptable patch. It is the nearest of them, and SC2 sends the worker there.
     */
    @Test
    void oneThatComesFromTheNexusDoesNotCount() throws IOException {
        JsonNode                     recording = recording("x25-top-d");
        List<String>                 tags      = recording.get("patchPositions").properties().stream().map(java.util.Map.Entry::getKey).sorted(Comparator.comparingLong(Long::parseLong)).toList();
        int[]                        left      = {27, 9, 13, 6, 27, 26, 27, 0}, total = {1, 1, 1, 1, 1, 1, 1, 3};
        WorkerSimulation.PatchInfo[] patches   = new WorkerSimulation.PatchInfo[8];
        for (int i = 0; i < 8; i++) {
            JsonNode centre = recording.get("patchPositions").get(tags.get(i));
            patches[i] = new WorkerSimulation.PatchInfo(SC2Fixed.fromFloat((float) centre.get(0).asDouble()), SC2Fixed.fromFloat((float) centre.get(1).asDouble()),
                                                        false, 1, left[i], 0, total[i], true);
        }

        assertThat(target(recording, 228, 4357095426L)).isEqualTo(tags.get(7));
        assertThat(WorkerSimulation.evaluateArrival(new io.quarkmind.domain.Point2d(522826 / 4096f, 676415 / 4096f), 6, patches).targetPatchIndex()).isEqualTo(7);
    }

    private static int patchBehindTwo(final boolean bottom, final int[][] places, final int left) {
        return patchBehindTwo(bottom, places, left, List.of("mines", "lands", "waits"));
    }

    /** All at patch 0, on SC2's places: one mines, one waits, and one lands that many loops before the cargo. They have their turns in the given order. */
    private static int patchBehindTwo(final boolean bottom, final int[][] places, final int left, final List<String> order) {
        WorkerSimulation sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", TorchesAIE.nexus(bottom), TorchesAIE.patches(bottom));
        sim.onInitialWorkers(order, TorchesAIE.nexus(bottom), "nexus");
        sim.turnOrder = workers -> workers.sort(Comparator.comparingInt(w -> order.indexOf(w.tag)));
        sim.preparePhysicsTick(84);
        sim.worker("waits").walkStartLoop = sim.worker("lands").walkStartLoop = 1000;   // they stand aside until their loop
        sim.placeAtDeposit("mines", 0, places[0][0], places[0][1]);
        sim.stepOneLoop(84);
        double cargo = sim.worker("mines").phaseEndLoop;
        for (double loop = 85; loop < cargo - 22; loop++) {sim.stepOneLoop(loop);}
        sim.placeAtDeposit("waits", 0, places[1][0], places[1][1]);
        for (double loop = cargo - 22; loop < cargo - left; loop++) {sim.stepOneLoop(loop);}
        sim.placeAtDeposit("lands", 0, places[2][0], places[2][1]);
        sim.stepOneLoop(cargo - left);
        return sim.bases().get(0).patches().indexOf(sim.worker("lands").assignedPatch);
    }

    /** The patches a worker has as its target from its landing on that loop to three loops later. */
    private static List<String> targetsAround(final String name, final int landing, final long worker) throws IOException {
        JsonNode recording = recording(name);
        return java.util.stream.IntStream.rangeClosed(landing, landing + 3).mapToObj(loop -> target(recording, loop, worker)).distinct().toList();
    }

    private static int patchAfterLanding(final int left, final List<String> order) {
        WorkerSimulation sim = landed(left, order);
        return sim.bases().get(0).patches().indexOf(sim.worker("lands").assignedPatch);
    }

    /** One mines, the other lands there that many loops before the cargo comes. */
    private static WorkerSimulation landed(final int left, final List<String> order) {
        WorkerSimulation sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", TorchesAIE.nexus(true), TorchesAIE.patches(true));
        sim.onInitialWorkers(List.of("miner", "lands"), TorchesAIE.nexus(true), "nexus");
        sim.turnOrder = workers -> workers.sort(Comparator.comparingInt(w -> order.indexOf(w.tag)));
        sim.preparePhysicsTick(84);
        sim.worker("lands").walkStartLoop = 1000;   // stands aside until its loop
        sim.placeAtDeposit("miner", PATCH, MINER[0], MINER[1]);
        sim.stepOneLoop(84);
        double cargo = sim.worker("miner").phaseEndLoop;
        for (double loop = 85; loop < cargo - left; loop++) {sim.stepOneLoop(loop);}
        sim.placeAtDeposit("lands", PATCH, LANDS[0], LANDS[1]);
        sim.stepOneLoop(cargo - left);
        assertThat(new int[]{sim.worker("lands").posXFp, sim.worker("lands").posYFp}).as("lands on SC2's place").isEqualTo(LANDS);
        return sim;
    }

    private static JsonNode recording(final String name) throws IOException {
        JsonNode recording = new ObjectMapper().readTree(Path.of("src/test/resources/profiler/noenemy/" + name + "-run1.json").toFile());
        assertThat(recording.path("opponentRemoved").asBoolean()).as("no enemy lived").isTrue();
        return recording;
    }

    /** Where workers stand on that loop, whoever they are. */
    private static List<String> places(final JsonNode recording, final int loop) {
        return recording.get("observations").valueStream().filter(r -> r.get("gameLoop").asInt() == loop)
                        .map(r -> r.get("x") + " " + r.get("y") + " " + r.get("carrying")).sorted().toList();
    }

    /** The patch of the only worker with a new order on the next loop, by its place. */
    private static String sentTo(final JsonNode recording, final int loop) {
        List<String> sent = recording.get("observations").valueStream()
                                     .filter(r -> r.get("gameLoop").asInt() == loop + 1 && !r.get("carrying").asBoolean())
                                     .filter(r -> !target(recording, loop, r.get("tag").asLong()).equals(r.get("orderTargetTag").asText()))
                                     .map(r -> recording.get("patchPositions").get(r.get("orderTargetTag").asText()).toString()).toList();
        assertThat(sent).as("one is sent on").hasSize(1);
        return sent.get(0);
    }

    private static String target(final JsonNode recording, final int loop, final long worker) {
        return recording.get("observations").valueStream().filter(r -> r.get("gameLoop").asInt() == loop && r.get("tag").asLong() == worker)
                        .map(r -> r.get("orderTargetTag").asText()).findFirst().orElseThrow();
    }
}
