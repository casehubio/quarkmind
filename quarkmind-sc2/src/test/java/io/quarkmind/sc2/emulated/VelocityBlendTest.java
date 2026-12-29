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
 *   <li><b>Rounding:</b> one normalise for aim, old heading and blend; it multiplies by the inverse length bit by bit.</li>
 * </ul>
 *
 * <h3>Recordings and coverage</h3>
 * <ul>
 *   <li>P4 42.3° (top base): 36/36 exact free-run — training recording</li>
 *   <li>P0 85.4° (bottom base): 26/26 exact free-run — training recording</li>
 *   <li>P2 17.0° (top base): 28/28 exact one-step — BLIND</li>
 *   <li>P1 0.3° (top base): 28/28 one-step — BLIND</li>
 *   <li>P7 -31.6° (bottom base): 34/34 one-step — BLIND</li>
 *   <li>P3/P6: back-row patches, walked round a corner — see {@link LiveWorkerCycleTest}</li>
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
    void normalise_axisAligned() {
        assertEquals(4096, VelocityBlend.normalise(9400, 42)[0]);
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

    // ── Blind validation from SC2 recordings ─────────────────────────

    private static final Path PROFILER_DIR = Path.of("src/test/resources/profiler");
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** P2 17.0° — BLIND validation, 100% one-step in Python harness. */
    @Test
    void p2_blind_17deg() throws Exception {
        RecordingResult r = loadAndRun("noenemy/one-worker-p2-top-a-run1.json", 2);
        System.out.printf("P2 (17.0°): one-step %d/%d, free-run %d/%d%n",
                r.oneStepMatch, r.steps, r.freeRunMatch, r.steps);
        assertEquals(r.steps, r.oneStepMatch,
                "P2 (17° blind): every one-step displacement must match SC2");
    }

    /** P1 0.3° — BLIND, 28/28 one-step. */
    @Test
    void p1_blind_03deg() throws Exception {
        RecordingResult r = loadAndRun("noenemy/one-worker-p1-top-a-run1.json", 1);
        System.out.printf("P1 (0.3°): one-step %d/%d, free-run %d/%d%n",
                r.oneStepMatch, r.steps, r.freeRunMatch, r.steps);
        assertEquals("28 of 28", r.oneStepMatch + " of " + r.steps);
    }

    /** Recorded SC2 step. Below 64 fp per loop the old heading counts as zero, but the result is still normalised again. */
    @Test
    void slowStep_isNormalisedTwice() {
        int[] v = VelocityBlend.step(35, 18, 17411, 9107, 1);
        assertEquals("70,36", v[0] + "," + v[1]);
    }

    /** Recorded SC2 steps. From rest the old heading is the new one, not zero. */
    @Test
    void fromRest_headsForTheTargetAlready() {
        int[] v = VelocityBlend.step(0, 0, -21042, -348, 1), mirrored = VelocityBlend.step(0, 0, -21042, 348, 1);
        assertEquals("-40,0 -40,0", v[0] + "," + v[1] + " " + mirrored[0] + "," + mirrored[1]);
    }

    /**
     * Components whose rounding a step of a recording without an enemy decides: 1392 blends and 1020 aims (derived-files.py --check says
     * that each one is decided). A wrong row is named.
     */
    @Test
    void normalise_everyDecidedCase() throws Exception {
        List<String> wrong = new ArrayList<>();
        int          rows  = 0;
        for (String row : lines("normalise-decided-cases.csv")) {
            String[] f = row.split(",");
            rows++;
            if (VelocityBlend.normalise(Integer.parseInt(f[1]), Integer.parseInt(f[2]))[0] != Integer.parseInt(f[3])) {wrong.add(row);}
        }
        assertEquals(List.of(), wrong);
        assertEquals(1392 + 1020, rows);
    }

    /**
     * 80633 different steps that steer straight for their target: velocity, offset, speeding up or braking, SC2's step. Each is seen in a
     * recording without an enemy (derived-files.py --check). Every recorded loop, round corners too: {@code compare-walks.py --check}.
     */
    @Test
    void step_everyRecordedStraightStep() throws Exception {
        List<String> wrong = new ArrayList<>();
        int          rows  = 0;
        for (String row : lines("all-straight-steps.csv.gz")) {
            int[] f = Arrays.stream(row.split(",")).mapToInt(Integer::parseInt).toArray();
            int[] v = VelocityBlend.step(f[0], f[1], f[2], f[3], f[4]);
            rows++;
            if (v[0] != f[5] || v[1] != f[6]) {wrong.add(row);}
        }
        assertEquals(List.of(), wrong);
        assertEquals(80633, rows);
    }

    /** The rows of a csv in the profiler directory, without its header. */
    private static List<String> lines(String file) throws Exception {
        try (java.io.InputStream raw = java.nio.file.Files.newInputStream(PROFILER_DIR.resolve(file));
             java.io.InputStream in = file.endsWith(".gz") ? new java.util.zip.GZIPInputStream(raw) : raw) {
            return new String(in.readAllBytes()).lines().skip(1).toList();
        }
    }

    /** Recorded SC2 steps home from P3, 1 fp apart: 1536 fp left after the step turns at once, 1537 still blends. */
    @Test
    void nearTheCornerPoint_turnsAtOnceFromExactly1536() {
        int[] blends = VelocityBlend.step(-3, -238, -34, -1815, 1), turns = VelocityBlend.step(-3, -238, -34, -1814, 1);
        assertEquals("-4,-277 -5,-277", blends[0] + "," + blends[1] + " " + turns[0] + "," + turns[1]);
    }

    /** Recorded SC2 step home from P3 (gate1-16w-p0). Close to the corner point the old heading is the new one, as from rest. */
    @Test
    void nearTheCornerPoint_theOldHeadingIsTheNewOne() {
        int[] v = VelocityBlend.step(-4, -280, -23, -1518, 1);
        assertEquals("-4,-320", v[0] + "," + v[1]);
    }

    /** P7 -31.6° — BLIND, 34/34 one-step. */
    @Test
    void p7_blind_neg32deg() throws Exception {
        RecordingResult r = loadAndRun("noenemy/one-worker-p7-bot-a-run1.json", 7);
        System.out.printf("P7 (-31.6°): one-step %d/%d, free-run %d/%d%n",
                r.oneStepMatch, r.steps, r.freeRunMatch, r.steps);
        assertEquals("34 of 34", r.oneStepMatch + " of " + r.steps);
    }

    /** P4 bottom base — independent recording, 33/33 one-step. */
    @Test
    void p4_bottomBase_neg42deg() throws Exception {
        RecordingResult r = loadAndRun("noenemy/one-worker-p4-bot-a-run1.json", 4);
        System.out.printf("P4-bottom (-42.3°): one-step %d/%d, free-run %d/%d%n",
                r.oneStepMatch, r.steps, r.freeRunMatch, r.steps);
        assertEquals("33 of 33", r.oneStepMatch + " of " + r.steps);
    }

    // ── Helpers ──────────────────────────────────────────────────────

    record RecordingResult(int steps, int oneStepMatch, int freeRunMatch) {}

    private RecordingResult loadAndRun(String filename, int targetIdx) throws Exception {
        JsonNode root = MAPPER.readTree(PROFILER_DIR.resolve(filename).toFile());
        JsonNode thNode = root.get("thPosition");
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
        var obs = MAPPER.createArrayNode();   // from loop 344 on the lone worker walks the same way on every round
        for (JsonNode row : root.get("observations")) {if (row.get("gameLoop").asInt() >= 344) {obs.add(row);}}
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
