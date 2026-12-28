package io.quarkmind.sc2.real;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkmind.sc2.playbook.ArmyMovementBaseline;
import io.quarkmind.sc2.playbook.CalibrationBaseline;
import io.quarkmind.sc2.playbook.GasWalkBaseline;
import io.quarkmind.sc2.playbook.WorkerCadenceBaseline;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What {@link SC2Recording} writes, without SC2. */
class SC2RecordingTest {

    @TempDir Path dir;

    private static EnemyWatch townHallOnly() {
        var watch = new EnemyWatch();
        for (int loop = 22; loop < 30; loop++) {watch.see(loop, 1, "ZERG_HATCHERY");}
        watch.see(25, 2, "ZERG_LARVA");
        return watch;
    }

    @Test
    void theRowsComeLastAndTheBaseIsTheOneSeen() {
        var output = new LinkedHashMap<String, Object>();
        output.put("scenario", "contention-2w1p");
        output.put("observations", List.of(Map.of("gameLoop", 1)));
        output.put("patchPositions", Map.of(9L, new float[]{20, 30}));   // a recorder may hold every patch of the map
        output.put("thPositions", Map.of(5L, new float[]{124.5f, 159.5f}));
        output.put("targetWorkers", 2);

        var out = SC2Recording.arrange(output, new float[]{124.5f, 159.5f}, Map.of(7L, new float[]{125f, 165.5f}));

        assertEquals(List.of("scenario", "map", "targetWorkers", "thPosition", "patchPositions", "observations"), new ArrayList<>(out.keySet()));
        assertEquals(List.of(7L), new ArrayList<>(((Map<?, ?>) out.get("patchPositions")).keySet()));
    }

    @Test
    void aBaselineSaysThatTheEnemyWasRemoved() throws Exception {
        Path file = dir.resolve("a/cal.json");
        SC2Recording.writeBaseline(file, "{\"playbook\":\"x\",\"tickCount\":3}", true, townHallOnly());
        var json = new ObjectMapper().readTree(Files.readString(file));
        assertTrue(json.get("opponentRemoved").asBoolean());
        assertEquals("ZERG_HATCHERY", json.get("enemySeen").get(0).asText());
        assertEquals(1, json.get("enemyKilled").size());
        assertEquals(3, json.get("tickCount").asInt());
    }

    @Test
    void aBaselineWithALiveEnemyIsNotWritten() {
        Path file = dir.resolve("cal.json");
        var  watch = townHallOnly();
        watch.see(27, 2, "ZERG_LARVA");
        assertThrows(IllegalStateException.class, () -> SC2Recording.writeBaseline(file, "{}", true, watch));
        assertThrows(IllegalStateException.class, () -> SC2Recording.writeBaseline(file, "{}", false, townHallOnly()));
        assertFalse(Files.exists(file));
    }

    /** The marks must not stop the tests that read a baseline. */
    @Test
    void everyKindOfBaselineCanBeReadWithTheMarks() throws Exception {
        String marked = "{\"playbook\":\"x\",\"tickCount\":3,\"loopCount\":4,\"opponentRemoved\":true,\"enemySeen\":[],\"enemyKilled\":[]}";
        assertEquals("x", CalibrationBaseline.fromJson(marked.replace(",\"loopCount\":4", "")).playbook());
        assertEquals("x", WorkerCadenceBaseline.fromJson(marked.replace(",\"loopCount\":4", "")).playbook());
        assertEquals("x", ArmyMovementBaseline.fromJson(marked.replace(",\"loopCount\":4", "")).playbook());
        assertEquals("x", GasWalkBaseline.fromJson(marked.replace(",\"tickCount\":3", "")).playbook());
    }
}
