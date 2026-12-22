package io.quarkmind.sc2.emulated;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.Race;
import io.quarkmind.domain.Resource;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/** No worker may get stuck on the way, wherever it starts (#895). */
class WorkersAlwaysArriveTest {

    private static final int   FP   = 4096;
    private static final int   HW   = FP, HH = FP / 2;
    private static final int[] OPEN = {HW + SimulatedWorker.BOX_INFLATE_FP, HH + SimulatedWorker.BOX_INFLATE_FP};

    /** TorchesAIE top base, nexus at (124.5, 159.5). */
    private static final float[][] PATCHES = {{125, 165.5f}, {131, 159.5f}, {131, 161.5f}, {126, 166.5f},
                                              {130, 164.5f}, {129, 165.5f}, {132, 160.5f}, {131, 163.5f}};

    @Test
    void walksFromRandomPositionsAllReachTheirPatch() {
        Random       rng    = new Random(5);
        List<String> stuck  = new ArrayList<>();
        int          walks  = 0;
        while (walks < 4000) {
            float x = 122 + rng.nextFloat() * 12, y = 157 + rng.nextFloat() * 12;
            if (onAPatch(x, y)) {continue;}
            walks++;
            int             patch = rng.nextInt(PATCHES.length);
            SimulatedWorker w     = new SimulatedWorker("w", new Point2d(x, y), 0);
            w.setTarget(new Point2d(PATCHES[patch][0], PATCHES[patch][1]));
            w.setOutline(HW, HH, FP * 3 / 8, 0);
            w.setNeighbourBoxes(boxesExcept(patch));
            int loops = 0;
            while (loops < 600 && !w.moveOneLoop()) {loops++;}
            if (loops >= 600) {stuck.add("(%.2f, %.2f) to P%d".formatted(x, y, patch));}
        }
        assertThat(stuck).as("walks that never arrive").isEmpty();
    }

    /** In the full game two of twelve workers never delivered: 16% less income than SC2 by tick 300. */
    @Test
    void twelveWorkerIncomeFollowsSC2ForThreeHundredTicks() throws Exception {
        JsonNode sc2;
        try (InputStream in = getClass().getResourceAsStream("/calibration/cal-mineral-baseline-12w.json")) {
            sc2 = new ObjectMapper().readTree(in);
        }
        float          dx      = 8f - (float) sc2.get("basePosition").get(0).asDouble();
        float          dy      = 8f - (float) sc2.get("basePosition").get(1).asDouble();
        List<Resource> patches = new ArrayList<>();
        for (JsonNode p : sc2.get("mineralPatches")) {
            patches.add(new Resource("cal-" + patches.size(),
                                     new Point2d((float) p.get("x").asDouble() + dx, (float) p.get("y").asDouble() + dy),
                                     p.get("amount").asInt(), p.path("rich").asBoolean()));
        }
        EmulatedGame game = new EmulatedGame();
        game.setPlayerRaceModel(RaceModelFactory.forRace(Race.PROTOSS));
        game.setMineralPatchResources(patches);
        game.reset();
        for (int t = 0; t < 300; t++) {game.tick();}

        int expected = sc2.get("snapshots").get(300).get("minerals").asInt();
        assertThat((double) game.snapshot().minerals()).as("minerals at tick 300").isCloseTo(expected, within(expected * 0.02));
    }

    private static boolean onAPatch(float x, float y) {
        for (float[] p : PATCHES) {
            if (Math.abs(x - p[0]) <= 1 && Math.abs(y - p[1]) <= 0.5) {return true;}
        }
        return false;
    }

    private static int[][] boxesExcept(int patch) {
        List<int[]> boxes = new ArrayList<>();
        for (int i = 0; i < PATCHES.length; i++) {
            if (i != patch) {boxes.add(new int[]{(int) (PATCHES[i][0] * FP), (int) (PATCHES[i][1] * FP), OPEN[0], OPEN[1]});}
        }
        return boxes.toArray(new int[0][]);
    }
}
