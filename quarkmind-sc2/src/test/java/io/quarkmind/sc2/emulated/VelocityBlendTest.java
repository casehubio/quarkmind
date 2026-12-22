package io.quarkmind.sc2.emulated;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * SC2-exact movement model proof: VelocityBlend.step().
 *
 * <h3>What is proven against SC2 recordings</h3>
 * <ul>
 *   <li><b>Model:</b> speed = min(720, round(|v|) ± 40); direction re-aimed
 *       every loop via heading blend (16·d + 15·unit(v)); v = trunc(w·speed/4096);
 *       velocity IS displacement; pos += v.</li>
 *   <li><b>Target:</b> patch CENTRE for outbound walk (not the 0.85 mining target).
 *       R_gather = 0.85 is for arrival/braking only.</li>
 *   <li><b>Speed:</b> NOT N×40 off-axis. Truncation shortens v and feeds back into
 *       next loop's speed via round(|truncated_v|).</li>
 *   <li><b>Direction:</b> NOT cached. Re-aimed every loop with 15/16 heading decay.</li>
 *   <li><b>Blend:</b> 15/16 beats 50/50 (95.4% vs 93.6% of corner ticks).</li>
 *   <li><b>Rounding:</b> unitBlend with bias 7/16 — empirical, no known mechanism.</li>
 * </ul>
 *
 * <h3>Recordings and coverage</h3>
 * <ul>
 *   <li>P4 42.3° (top base): 36/36 exact free-run — training recording</li>
 *   <li>P0 85.4° (bottom base): 26/26 exact free-run — training recording</li>
 *   <li>P2 17.0° (top base): 28/28 exact one-step — BLIND</li>
 *   <li>P1 0.3° (top base): 27/28 one-step (1 miss ±1) — BLIND</li>
 *   <li>P7 -31.6° (bottom base): 32/34 one-step (2 misses ±1) — BLIND</li>
 *   <li>P3/P6: back-row patches, different aim point — NOT tested here</li>
 * </ul>
 *
 * <h3>What is NOT proven</h3>
 * <ul>
 *   <li>Last-bit rounding: 4/186 front-row steps miss by ±1</li>
 *   <li>Outbound arrival: P4 brakes to speed 65 then takes one 105 step</li>
 *   <li>Back-row aim: P3 (126,166.5) and P6 (132,47.5) need waypoint fitting</li>
 * </ul>
 */
class VelocityBlendTest {

    // P4: 42.3° heading, top base, patch 4
    // Start (518576, 661153), target = patch centre (532480, 673792)
    // 19 accel, 16 brake, 1 accel
    private static final int P4_START_X = 518576, P4_START_Y = 661153;
    private static final int P4_TARGET_X = 532480, P4_TARGET_Y = 673792;
    private static final int[] P4_OPS = {
            1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,  // 19 accel
            -1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,  // 16 brake
            1  // 1 accel
    };
    private static final int[][] P4_EXPECTED = {
            {29,26},{58,53},{87,80},{116,106},{145,132},{174,158},{203,184},{232,211},
            {261,238},{290,264},{319,290},{348,316},{377,342},{406,368},{435,395},{464,422},
            {493,448},{522,474},{532,484},
            {502,456},{472,428},{441,401},{411,374},{381,347},{351,319},{321,291},
            {290,264},{260,236},{230,209},{200,182},{170,154},{139,127},{109,99},{79,71},
            {48,44},{77,70}
    };

    // P0: 85.4° heading, bottom base, patch 0
    // Start (510966, 186936), target = patch centre (512000, 174080)
    // 16 accel, 10 brake
    private static final int P0_START_X = 510966, P0_START_Y = 186936;
    private static final int P0_TARGET_X = 512000, P0_TARGET_Y = 174080;
    private static final int[] P0_OPS = {
            1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,1,  // 16 accel
            -1,-1,-1,-1,-1,-1,-1,-1,-1,-1       // 10 brake
    };
    private static final int[][] P0_EXPECTED = {
            {3,-39},{6,-78},{9,-117},{12,-156},{15,-195},{18,-235},{21,-275},{24,-314},
            {27,-353},{30,-392},{34,-431},{37,-470},{40,-509},{43,-549},{47,-589},{50,-628},
            {47,-588},{44,-548},{41,-508},{38,-468},{35,-428},{31,-387},{28,-346},{25,-305},
            {21,-265},{18,-225}
    };

    @Test
    void p4_allStepsMatch() {
        runFreeAndAssert(P4_START_X, P4_START_Y, P4_TARGET_X, P4_TARGET_Y, P4_OPS, P4_EXPECTED, "P4");
    }

    @Test
    void p0_allStepsMatch() {
        runFreeAndAssert(P0_START_X, P0_START_Y, P0_TARGET_X, P0_TARGET_Y, P0_OPS, P0_EXPECTED, "P0");
    }

    @Test
    void lengthRounded_axisAligned() {
        assertEquals(40, VelocityBlend.lengthRounded(40, 0));
        assertEquals(40, VelocityBlend.lengthRounded(0, -40));
    }

    @Test
    void lengthRounded_diagonal() {
        assertEquals(39, VelocityBlend.lengthRounded(29, 26));
    }

    @Test
    void unitComp_axisAligned() {
        long n = 9400L * 9400 + 42L * 42;
        assertEquals(4096, VelocityBlend.unitComp(9400, n));
    }

    @Test
    void step0_speed40_fromRest() {
        int[] v = VelocityBlend.step(0, 0, 13904, 12639, 1);
        assertEquals(29, v[0], "dx at step 0");
        assertEquals(26, v[1], "dy at step 0 (positive heading)");
    }

    // ── Model property tests ──────────────────────────────────────────

    /** Speed is NOT N×40 off-axis. P4 step 17 speed is 705, not 720. */
    @Test
    void speed_feedsBackFromTruncatedVelocity() {
        int vx = 0, vy = 0;
        int posX = P4_START_X, posY = P4_START_Y;
        for (int i = 0; i < 18; i++) {
            int[] v = VelocityBlend.step(vx, vy, P4_TARGET_X - posX, P4_TARGET_Y - posY, 1);
            vx = v[0]; vy = v[1];
            posX += vx; posY += vy;
        }
        int speed17 = VelocityBlend.lengthRounded(vx, vy);
        assertTrue(speed17 < 720,
                "P4 step 17 speed must be < 720 (truncation feedback). Got " + speed17);
        assertEquals(705, speed17, "P4 step 17 speed (truncation shortens to 705, not 720)");
    }

    /** At 0° heading, speed = N×40 exactly (no truncation feedback). */
    @Test
    void speed_isExactlyNx40_atAxisAligned() {
        int vx = 0, vy = 0;
        // Nearly axis-aligned: displacement (14897, 90)
        int toX = 14897, toY = 90;
        for (int i = 0; i < 5; i++) {
            int[] v = VelocityBlend.step(vx, vy, toX, toY, 1);
            vx = v[0]; vy = v[1];
            int speed = VelocityBlend.lengthRounded(vx, vy);
            assertEquals((i + 1) * 40, speed,
                    "At near-0° heading, speed at step " + i + " should be " + ((i + 1) * 40));
            toX -= vx; toY -= vy;
        }
    }

    /** 15/16 blend: direction decays by 15/16 per loop, not 50/50. */
    @Test
    void blendRatio_15over16_notHalf() {
        // Create a velocity pointing at 45° and a target at 0°.
        // After blending, the result should be closer to 0° than 50/50 would give.
        int vx = 290, vy = 290;  // ~45° velocity
        int toX = 10000, toY = 0;  // target at 0°

        // 50/50 blend: unit(unit(v) + d) → about 22.5°
        // 15/16 blend: unit(16·d + 15·unit(v)) → closer to 0° than 22.5°
        int[] result = VelocityBlend.step(vx, vy, toX, toY, 1);

        // The y-component should be small (direction close to 0°)
        // With 50/50 blend, y would be larger
        double angle = Math.toDegrees(Math.atan2(result[1], result[0]));
        assertTrue(angle < 22.0,
                "15/16 blend should produce angle < 22° (got " + angle + "°). "
                + "50/50 blend would give ~22.5°");
    }

    // ── Blind validation from SC2 recordings ─────────────────────────

    private static final Path PROFILER_DIR = Path.of("src/test/resources/profiler");
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** P2 17.0° — BLIND validation, 100% one-step in Python harness. */
    @Test
    void p2_blind_17deg() throws Exception {
        RecordingResult r = loadAndRun("debug-create-1w-p2-run1.json");
        System.out.printf("P2 (17.0°): one-step %d/%d, free-run %d/%d%n",
                r.oneStepMatch, r.steps, r.freeRunMatch, r.steps);
        assertEquals(r.steps, r.oneStepMatch,
                "P2 (17° blind): every one-step displacement must match SC2");
    }

    /** P1 0.3° — BLIND, 27/28 one-step (1 miss ±1 at step 10). */
    @Test
    void p1_blind_03deg() throws Exception {
        RecordingResult r = loadAndRun("debug-create-1w-p1-run1.json");
        System.out.printf("P1 (0.3°): one-step %d/%d, free-run %d/%d%n",
                r.oneStepMatch, r.steps, r.freeRunMatch, r.steps);
        assertTrue(r.oneStepMatch >= r.steps - 2,
                "P1 (0.3° blind): at most 2 mismatches (±1 rounding). Got "
                + (r.steps - r.oneStepMatch));
    }

    /** P7 -31.6° — BLIND, 32/34 one-step (2 misses ±1). */
    @Test
    void p7_blind_neg32deg() throws Exception {
        RecordingResult r = loadAndRun("debug-create-1w-p7-run1.json");
        System.out.printf("P7 (-31.6°): one-step %d/%d, free-run %d/%d%n",
                r.oneStepMatch, r.steps, r.freeRunMatch, r.steps);
        assertTrue(r.oneStepMatch >= r.steps - 3,
                "P7 (-31.6° blind): at most 3 mismatches (±1 rounding). Got "
                + (r.steps - r.oneStepMatch));
    }

    /** P4 bottom base — independent recording, 32/33 one-step. */
    @Test
    void p4_bottomBase_neg42deg() throws Exception {
        RecordingResult r = loadAndRun("debug-create-1w-p4-run1.json");
        System.out.printf("P4-bottom (-42.3°): one-step %d/%d, free-run %d/%d%n",
                r.oneStepMatch, r.steps, r.freeRunMatch, r.steps);
        assertTrue(r.oneStepMatch >= r.steps - 2,
                "P4-bottom (-42.3°): at most 2 mismatches. Got "
                + (r.steps - r.oneStepMatch));
    }

    // ── Helpers ──────────────────────────────────────────────────────

    record RecordingResult(int steps, int oneStepMatch, int freeRunMatch) {}

    private RecordingResult loadAndRun(String filename) throws Exception {
        JsonNode root = MAPPER.readTree(PROFILER_DIR.resolve(filename).toFile());
        int targetIdx = root.get("targetPatchIndex").asInt();
        JsonNode thNode = root.get("thPositions").elements().next();
        float thX = (float) thNode.get(0).asDouble(), thY = (float) thNode.get(1).asDouble();

        // Find nearby patches sorted by distance
        List<float[]> patches = new ArrayList<>();
        Iterator<JsonNode> patchIter = root.get("patchPositions").elements();
        while (patchIter.hasNext()) {
            JsonNode p = patchIter.next();
            float px = (float) p.get(0).asDouble(), py = (float) p.get(1).asDouble();
            double dist = Math.sqrt((px - thX) * (px - thX) + (py - thY) * (py - thY));
            if (dist < 15) patches.add(new float[]{px, py, (float) dist});
        }
        patches.sort(Comparator.comparingDouble(a -> a[2]));
        int targetX = Math.round(patches.get(targetIdx)[0] * 4096);
        int targetY = Math.round(patches.get(targetIdx)[1] * 4096);

        // Extract deltas: start = last carrying position
        JsonNode obs = root.get("observations");
        List<int[]> positions = new ArrayList<>();
        int depositIdx = -1;
        for (int i = 1; i < obs.size(); i++) {
            if (obs.get(i - 1).get("carrying").asBoolean() && !obs.get(i).get("carrying").asBoolean()) {
                depositIdx = i;
                break;
            }
        }
        if (depositIdx < 0) throw new IllegalStateException("No deposit found");

        int startX = Math.round((float) obs.get(depositIdx - 1).get("x").asDouble() * 4096);
        int startY = Math.round((float) obs.get(depositIdx - 1).get("y").asDouble() * 4096);
        positions.add(new int[]{startX, startY});

        for (int i = depositIdx; i < obs.size(); i++) {
            JsonNode o = obs.get(i);
            if (o.get("carrying").asBoolean() && i > depositIdx) break;
            int x = Math.round((float) o.get("x").asDouble() * 4096);
            int y = Math.round((float) o.get("y").asDouble() * 4096);
            positions.add(new int[]{x, y});
        }

        List<int[]> deltas = new ArrayList<>();
        for (int i = 1; i < positions.size(); i++) {
            int dx = positions.get(i)[0] - positions.get(i - 1)[0];
            int dy = positions.get(i)[1] - positions.get(i - 1)[1];
            if (Math.abs(dx) > 0 || Math.abs(dy) > 0) deltas.add(new int[]{dx, dy});
            else if (deltas.size() > 3) break;
        }

        // Determine ops from magnitudes
        int[] ops = new int[deltas.size()];
        for (int i = 0; i < deltas.size(); i++) {
            double mag = Math.sqrt((double) deltas.get(i)[0] * deltas.get(i)[0]
                    + (double) deltas.get(i)[1] * deltas.get(i)[1]);
            if (i == 0) { ops[i] = 1; continue; }
            double prevMag = Math.sqrt((double) deltas.get(i-1)[0] * deltas.get(i-1)[0]
                    + (double) deltas.get(i-1)[1] * deltas.get(i-1)[1]);
            ops[i] = mag > prevMag + 0.5 ? 1 : mag < prevMag - 0.5 ? -1 : ops[i - 1];
        }

        // Free-run
        int posX = startX, posY = startY, vx = 0, vy = 0, freeMatch = 0;
        for (int i = 0; i < deltas.size(); i++) {
            int[] v = VelocityBlend.step(vx, vy, targetX - posX, targetY - posY, ops[i]);
            vx = v[0]; vy = v[1];
            if (vx == deltas.get(i)[0] && vy == deltas.get(i)[1]) freeMatch++;
            posX += vx; posY += vy;
        }

        // One-step (reset pos and v to recorded values each loop)
        int oneMatch = 0;
        for (int i = 0; i < deltas.size(); i++) {
            int px = positions.get(i)[0], py = positions.get(i)[1];
            int pvx = i > 0 ? deltas.get(i - 1)[0] : 0;
            int pvy = i > 0 ? deltas.get(i - 1)[1] : 0;
            int[] v = VelocityBlend.step(pvx, pvy, targetX - px, targetY - py, ops[i]);
            if (v[0] == deltas.get(i)[0] && v[1] == deltas.get(i)[1]) oneMatch++;
            else {
                System.out.printf("  %s step %2d: model=(%d,%d) sc2=(%d,%d) Δ=(%+d,%+d)%n",
                        filename, i, v[0], v[1], deltas.get(i)[0], deltas.get(i)[1],
                        v[0] - deltas.get(i)[0], v[1] - deltas.get(i)[1]);
            }
        }

        return new RecordingResult(deltas.size(), oneMatch, freeMatch);
    }

    private void runFreeAndAssert(int startX, int startY, int targetX, int targetY,
                                   int[] ops, int[][] expected, String label) {
        int posX = startX, posY = startY;
        int vx = 0, vy = 0;
        int mismatches = 0;

        for (int i = 0; i < expected.length; i++) {
            int toX = targetX - posX;
            int toY = targetY - posY;
            int[] result = VelocityBlend.step(vx, vy, toX, toY, ops[i]);
            vx = result[0];
            vy = result[1];

            if (vx != expected[i][0] || vy != expected[i][1]) {
                mismatches++;
                System.out.printf("  %s step %2d: model=(%d,%d) sc2=(%d,%d) Δ=(%+d,%+d)%n",
                        label, i, vx, vy, expected[i][0], expected[i][1],
                        vx - expected[i][0], vy - expected[i][1]);
            }

            posX += vx;
            posY += vy;
        }

        assertEquals(0, mismatches,
                label + ": every per-loop displacement must exactly match SC2's recorded values");
    }
}
