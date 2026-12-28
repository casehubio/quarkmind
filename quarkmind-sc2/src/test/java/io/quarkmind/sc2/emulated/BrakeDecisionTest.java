package io.quarkmind.sc2.emulated;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkmind.domain.Point2d;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * When a worker starts and stops braking (docs/sc2-physics-constants.md §0, rung 1g).
 *
 * <p>One worker alone on the map, sent to one patch per launch: {@code noenemy/one-worker-p0..p7}, both bases, no enemy on the map. On every loop the
 * emulator is put on SC2's own position and speed and asks itself whether to brake, so an error in one loop cannot
 * carry over to the next. No tolerance.
 *
 * <p>What it proves: the worker brakes on the loop on which position + velocity * n / 2 lies inside the target's outline, n being the
 * loops it needs to stop, and on no other. The exact limit is shown by {@link LoneWalkTest#brakesWhenTheStoppingPointIsInsideTheOutline}.
 */
class BrakeDecisionTest {

    /** TorchesAIE, top base, in fp12. The bottom base is the same with y mirrored to 208 - y. */
    private static final int[][] PATCHES = {{512000, 677888}, {536576, 653312}, {536576, 661504}, {516096, 681984},
                                            {532480, 673792}, {528384, 677888}, {540672, 657408}, {536576, 669696}};
    private static final int[]   NEXUS   = {509952, 653312};
    private static final int     MIRROR  = 208 * 4096;

    @Test
    void brakesOnTheSameLoopsAsSC2() throws Exception {
        List<String> wrong     = new ArrayList<>();
        int          decisions = 0;
        for (int patch = 0; patch < PATCHES.length; patch++) {decisions += replay(patch, "top", wrong) + replay(patch, "bot", wrong);}
        assertEquals(List.of(), wrong);
        assertEquals(6252, decisions);
    }

    private static int replay(int patch, String base, List<String> wrong) throws Exception {
        JsonNode rows;
        try (InputStream in = BrakeDecisionTest.class.getResourceAsStream("/profiler/noenemy/one-worker-p" + patch + "-" + base + "-a-run1.json")) {
            rows = new ObjectMapper().readTree(in).get("observations");
        }
        int       n        = rows.size();
        int[][]   at       = new int[n][];
        boolean[] carrying = new boolean[n];
        for (int i = 0; i < n; i++) {
            at[i]       = new int[]{fp(rows.get(i).get("x")), fp(rows.get(i).get("y"))};
            carrying[i] = rows.get(i).get("carrying").asBoolean();
        }
        boolean         bottom  = at[n / 2][1] < MIRROR / 2;
        SimulatedWorker worker  = null;
        boolean         braking = false;
        int             count   = 0;
        for (int i = 1; i + 1 < n; i++) {
            int speed = stepLength(at[i - 1], at[i]), next = stepLength(at[i], at[i + 1]);
            if (next == 0) {
                worker = null;
                continue;
            }
            if (speed == 0 || carrying[i] != carrying[i - 1]) {
                worker  = workerOn(patch, bottom, carrying[i + 1]);
                braking = false;
                speed   = 0;
            }
            if (worker == null) {continue;}
            worker.posXFp = at[i][0];
            worker.posYFp = at[i][1];
            worker.velXFp = speed == 0 ? 0 : at[i][0] - at[i - 1][0];
            worker.velYFp = speed == 0 ? 0 : at[i][1] - at[i - 1][1];
            worker.braking = braking;
            if (speed > 0 && speed <= VelocityBlend.ACCEL) {
                braking = false; // the lowest speed: braking and holding look the same
                continue;
            }
            boolean sc2 = next < speed - VelocityBlend.ACCEL / 2;
            if (worker.brakes() != sc2) {
                wrong.add("P" + patch + " " + base + " row " + i + " speed " + speed + ": SC2 " + (sc2 ? "brakes" : "goes"));
            }
            braking = sc2;
            count++;
        }
        return count;
    }

    private static SimulatedWorker workerOn(int patch, boolean bottom, boolean home) {
        SimulatedWorker w      = new SimulatedWorker("w", new Point2d(0, 0), 0);
        int[]           target = mirrored(home ? NEXUS : PATCHES[patch], bottom);
        w.targetXFp = target[0];
        w.targetYFp = target[1];
        if (home) {w.setOutline(10240, 10240, 1536, 6144);} else {w.setOutline(4096, 2048, 1536, 0);}
        List<int[]> neighbours = new ArrayList<>();
        for (int j = 0; j < PATCHES.length; j++) {
            int[] c = mirrored(PATCHES[j], bottom);
            if (j != patch) {neighbours.add(new int[]{c[0], c[1], 4096, 2048});}
        }
        w.setNeighbourBoxes(neighbours.toArray(new int[0][]));
        return w;
    }

    private static int[] mirrored(int[] p, boolean bottom) {return new int[]{p[0], bottom ? MIRROR - p[1] : p[1]};}

    private static int stepLength(int[] a, int[] b) {return VelocityBlend.lengthRounded(b[0] - a[0], b[1] - a[1]);}

    private static int fp(JsonNode v) {return (int) Math.round(v.asDouble() * 4096);}
}
