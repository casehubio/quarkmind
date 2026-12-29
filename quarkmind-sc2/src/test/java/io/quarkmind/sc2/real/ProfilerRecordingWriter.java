package io.quarkmind.sc2.real;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

class ProfilerRecordingWriter {

    static Path write(boolean removeOpponent, String setupName, float[] thPosition,
                      LinkedHashMap<String, Object> data, EnemyWatch enemy) throws IOException {
        return write(removeOpponent, setupName, thPosition, data, enemy,
                     Path.of(System.getProperty("user.dir")).resolve(System.getProperty("starcraft.sc2.recordings-dir", "src/test/resources/profiler/noenemy")));
    }

    static Path write(boolean removeOpponent, String setupName, float[] thPosition,
                      LinkedHashMap<String, Object> data, EnemyWatch enemy, Path dir) throws IOException {
        if (!removeOpponent) {
            throw new IllegalStateException(
                    "removeOpponent is false — the recording is useless. Use -Psc2.");
        }
        if (enemy.alive() != null) {
            throw new IllegalStateException("a live enemy, the recording is useless: " + enemy.alive());
        }

        var ordered = new LinkedHashMap<String, Object>();
        for (var e : data.entrySet()) {
            if ("opponentRemoved".equals(e.getKey())) { continue; }
            ordered.put(e.getKey(), e.getValue());
            if ("map".equals(e.getKey())) {
                ordered.put("opponentRemoved", true);
                ordered.put("enemySeen", new ArrayList<>(enemy.types()));
                ordered.put("enemyKilled", enemy.killed());
                ordered.put("options", collectOptions());
            }
        }

        boolean top = thPosition[1] > 104;
        String baseSuffix = top ? "top" : "bot";

        Files.createDirectories(dir);

        char letter = 'a';
        while (Files.exists(dir.resolve(setupName + "-" + baseSuffix + "-" + letter + "-run1.json"))) {
            letter++;
            if (letter > 'z') {
                throw new IllegalStateException("Too many recordings for " + setupName + "-" + baseSuffix);
            }
        }

        Path path = dir.resolve(setupName + "-" + baseSuffix + "-" + letter + "-run1.json");
        new ObjectMapper().writeValue(path.toFile(), ordered);
        return path;
    }

    static Map<String, String> collectOptions() {
        var options = new TreeMap<String, String>();
        for (String key : System.getProperties().stringPropertyNames()) {
            if (key.startsWith("trace.") || key.startsWith("pick.") || key.startsWith("push.") || key.startsWith("path.") || key.equals("starcraft.sc2.random-seed")) {
                options.put(key, System.getProperty(key));
            }
        }
        return options;
    }
}
