package io.quarkmind.sc2.emulated;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Validate the JASS generator's unit-list toss against an SC2 recording (#857, §1b).
 *
 * <p>SC2's unit list is re-ordered every loop by a toss: each unit draws one number
 * from the list's own JASS generator; bit 0 = 1 moves it to the front (reversed),
 * bit 0 = 0 keeps it in place. 30 hidden units (tag numbers 195-224) draw but are
 * never shown. 280 numbers are drawn before the first toss.
 *
 * <p>The recording is from a ListRandom-draw0 map (seed 1, no recorder workers),
 * which has no extra draws until loop 169 (the first pair). The prediction matches
 * SC2 unit-for-unit on loops 0-168.
 */
class UnitListTossTest {

    private static final int START_NUMBER_SEED_1 = 0x50bbab98;
    private static final int INITIAL_DRAWS = 280;
    private static final int INTER_LOOP_0_1_DRAWS = 22;

    @Test
    void unitListOrderMatchesRecordingForLoops0to168() throws Exception {
        List<LoopEntry> recording = loadRecording();
        Map<Integer, List<Integer>> seen = new java.util.LinkedHashMap<>();
        for (LoopEntry e : recording) seen.put(e.l, e.n);

        JassGenerator gen = new JassGenerator(START_NUMBER_SEED_1);

        for (int i = 0; i < INITIAL_DRAWS; i++) gen.step();

        List<Integer> allUnits = new ArrayList<>(seen.get(3));
        for (int h = 195; h <= 224; h++) allUnits.add(-h);
        allUnits.sort((x, y) -> Integer.compare(Math.abs(y), Math.abs(x)));
        gen.toss(allUnits);

        int maxLoop = seen.keySet().stream().mapToInt(Integer::intValue).max().orElse(0);
        int lastCorrect = -1;

        for (int l = 0; l <= Math.min(maxLoop, 168); l++) {
            if (!seen.containsKey(l)) continue;
            List<Integer> expected = seen.get(l);
            Set<Integer> here = new HashSet<>(expected);
            List<Integer> shown = new ArrayList<>();
            for (int u : allUnits) {
                if (here.contains(u)) shown.add(u);
            }

            assertEquals(expected, shown,
                    "unit list order wrong at loop " + l
                            + " (last correct: " + lastCorrect + ")");
            lastCorrect = l;

            if (l == maxLoop || l == 168) break;

            if (l >= 3) {
                allUnits.removeIf(u -> !here.contains(u) && u >= 0);
            }

            if (l == 0) {
                for (int i = 0; i < INTER_LOOP_0_1_DRAWS; i++) gen.step();
            }

            if (l >= 3 && seen.containsKey(l + 1)) {
                List<Integer> newUnits = new ArrayList<>();
                for (int u : seen.get(l + 1)) {
                    if (!here.contains(u)) newUnits.add(u);
                }
                newUnits.sort((x, y) -> Integer.compare(Math.abs(y), Math.abs(x)));
                allUnits.addAll(0, newUnits);
            }

            int tosses = (l == 1) ? 2 : 1;
            for (int t = 0; t < tosses; t++) gen.toss(allUnits);
        }

        assertTrue(lastCorrect >= 168,
                "expected at least loops 0-168 correct, got 0-" + lastCorrect);
    }

    private List<LoopEntry> loadRecording() throws Exception {
        try (InputStream is = getClass().getResourceAsStream(
                "/profiler/random/list-draw0-seed1-unit-order.json")) {
            assertNotNull(is, "recording file not found");
            return new ObjectMapper().readValue(is, new TypeReference<>() {});
        }
    }

    static class LoopEntry {
        public int l;
        public List<Integer> n;
    }
}
