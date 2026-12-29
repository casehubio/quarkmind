package io.quarkmind.sc2.real;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ProfilerRecordingWriterTest {

    @TempDir Path tempDir;

    private LinkedHashMap<String, Object> sampleData() {
        var data = new LinkedHashMap<String, Object>();
        data.put("scenario", "one-worker-p0");
        data.put("map", "TorchesAIE_v4");
        data.put("targetWorkers", 1);
        data.put("observations", List.of());
        return data;
    }

    @Test
    void refusesWhenOpponentNotRemoved() {
        var data = sampleData();
        float[] thTop = {126.5f, 162.5f};
        var ex = assertThrows(IllegalStateException.class,
                () -> ProfilerRecordingWriter.write(false, "one-worker-p0", thTop, data, seen("PROTOSS_NEXUS"),tempDir));
        assertTrue(ex.getMessage().contains("removeOpponent"));
    }

    /** The first type is the town hall and stays, the others are killed on the loop they appear. */
    private static EnemyWatch seen(String... types) {
        var watch = new EnemyWatch();
        watch.see(22, 1, types[0]);
        watch.see(23, 1, types[0]);
        watch.see(24, 1, types[0]);
        for (int i = 1; i < types.length; i++) {watch.see(23, 1 + i, types[i]);}
        return watch;
    }

    @Test
    void refusesWhenAnEnemyUnitLivesOn() {
        var watch = seen("TERRAN_COMMAND_CENTER", "TERRAN_SCV");
        watch.see(25, 2, "TERRAN_SCV");
        var ex = assertThrows(IllegalStateException.class,
                () -> ProfilerRecordingWriter.write(true, "x", new float[]{126.5f, 162.5f}, sampleData(), watch, tempDir));
        assertTrue(ex.getMessage().contains("TERRAN_SCV"));
        assertEquals(0, tempDir.toFile().list().length);
    }

    @Test
    void topBaseNaming() throws Exception {
        float[] thTop = {126.5f, 162.5f};
        Path path = ProfilerRecordingWriter.write(true, "one-worker-p0", thTop, sampleData(), seen("PROTOSS_NEXUS"),tempDir);
        assertEquals("one-worker-p0-top-a-run1.json", path.getFileName().toString());
        assertTrue(Files.exists(path));
    }

    @Test
    void bottomBaseNaming() throws Exception {
        float[] thBot = {126.5f, 45.5f};
        Path path = ProfilerRecordingWriter.write(true, "one-worker-p0", thBot, sampleData(), seen("PROTOSS_NEXUS"),tempDir);
        assertEquals("one-worker-p0-bot-a-run1.json", path.getFileName().toString());
    }

    @Test
    void letterIncrementsWhenFileExists() throws Exception {
        float[] thTop = {126.5f, 162.5f};
        Files.createFile(tempDir.resolve("one-worker-p0-top-a-run1.json"));
        Path path = ProfilerRecordingWriter.write(true, "one-worker-p0", thTop, sampleData(), seen("PROTOSS_NEXUS"),tempDir);
        assertEquals("one-worker-p0-top-b-run1.json", path.getFileName().toString());
    }

    @Test
    @SuppressWarnings("unchecked")
    void addsMetadataAfterMap() throws Exception {
        float[] thTop = {126.5f, 162.5f};
        var data = sampleData();
        Path path = ProfilerRecordingWriter.write(true, "test", thTop, data,
                seen("TERRAN_COMMAND_CENTER"), tempDir);

        var mapper = new ObjectMapper();
        var written = mapper.readValue(path.toFile(), LinkedHashMap.class);

        assertTrue((Boolean) written.get("opponentRemoved"));
        assertEquals(List.of("TERRAN_COMMAND_CENTER"), written.get("enemySeen"));
        assertInstanceOf(Map.class, written.get("options"));

        var keys = List.copyOf(written.keySet());
        int mapIdx = keys.indexOf("map");
        assertEquals("opponentRemoved", keys.get(mapIdx + 1));
        assertEquals("enemySeen", keys.get(mapIdx + 2));
        assertEquals("enemyKilled", keys.get(mapIdx + 3));
        assertEquals("options", keys.get(mapIdx + 4));
    }

    @Test
    @SuppressWarnings("unchecked")
    void enemySeenSortedAlphabetically() throws Exception {
        float[] thTop = {126.5f, 162.5f};
        Path path = ProfilerRecordingWriter.write(true, "test", thTop, sampleData(),
                seen("TERRAN_COMMAND_CENTER", "ZERG_ZERGLING", "PROTOSS_ZEALOT"), tempDir);

        var mapper = new ObjectMapper();
        var written = mapper.readValue(path.toFile(), LinkedHashMap.class);
        assertEquals(List.of("PROTOSS_ZEALOT", "TERRAN_COMMAND_CENTER", "ZERG_ZERGLING"),
                     written.get("enemySeen"));
    }

    @Test
    void collectOptionsPicksCorrectPrefixes() {
        System.setProperty("trace.workers", "1");
        System.setProperty("pick.file", "points.txt");
        System.setProperty("push.loops", "14");
        System.setProperty("starcraft.sc2.remove-opponent", "true");
        try {
            var options = ProfilerRecordingWriter.collectOptions();
            assertTrue(options.containsKey("trace.workers"));
            assertTrue(options.containsKey("pick.file"));
            assertTrue(options.containsKey("push.loops"));
            assertFalse(options.containsKey("starcraft.sc2.remove-opponent"));
        } finally {
            System.clearProperty("trace.workers");
            System.clearProperty("pick.file");
            System.clearProperty("push.loops");
            System.clearProperty("starcraft.sc2.remove-opponent");
        }
    }

    @Test
    void theSeedIsWrittenIntoTheFile() {
        assertFalse(ProfilerRecordingWriter.collectOptions().containsKey("starcraft.sc2.random-seed"));
        System.setProperty("starcraft.sc2.random-seed", "7");
        try {
            assertEquals("7", ProfilerRecordingWriter.collectOptions().get("starcraft.sc2.random-seed"));
            assertEquals(7, new QuarkusSC2Transport().randomSeed.orElseThrow());
        } finally {
            System.clearProperty("starcraft.sc2.random-seed");
        }
    }

    @Test
    void aTrialGoesToItsOwnFolder() throws Exception {
        System.setProperty("starcraft.sc2.recordings-dir", tempDir.resolve("trial").toString());
        try {
            Path path = ProfilerRecordingWriter.write(true, "test", new float[]{126.5f, 162.5f}, sampleData(), seen("PROTOSS_NEXUS"));
            assertTrue(path.startsWith(tempDir.resolve("trial")));
        } finally {
            System.clearProperty("starcraft.sc2.recordings-dir");
        }
    }

    @Test
    void neverOverwritesExistingFile() throws Exception {
        float[] thTop = {126.5f, 162.5f};
        Path first = ProfilerRecordingWriter.write(true, "s", thTop, sampleData(), seen("PROTOSS_NEXUS"),tempDir);
        Path second = ProfilerRecordingWriter.write(true, "s", thTop, sampleData(), seen("PROTOSS_NEXUS"),tempDir);
        assertNotEquals(first, second);
        assertTrue(Files.exists(first));
        assertTrue(Files.exists(second));
        assertEquals("s-top-a-run1.json", first.getFileName().toString());
        assertEquals("s-top-b-run1.json", second.getFileName().toString());
    }

    @Test
    void writesToSpecifiedDirectory() throws Exception {
        Path sub = tempDir.resolve("deep/sub");
        float[] thTop = {126.5f, 162.5f};
        Path path = ProfilerRecordingWriter.write(true, "test", thTop, sampleData(), seen("PROTOSS_NEXUS"),sub);
        assertTrue(path.startsWith(sub));
        assertTrue(Files.exists(path));
    }
}
