package io.quarkmind.sc2.emulated;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The SC2 baselines of the economy and army tests (#899). A recording with a live enemy is no evidence, at any loop, so every
 * baseline says {@code "opponentRemoved": true}; the old ones lie in {@code calibration/live-enemy/}, which nothing reads. And
 * the buildings of a baseline stand on its own base: those of the old gas baseline came from a launch on the other one.
 */
class CalibrationBaselinesTest {

    private static final Path   DIR       = Path.of("src/test/resources/calibration");
    private static final String BUILDINGS = "-buildings.json";
    /** Written by hand for a test of the comparison itself, not recorded. */
    private static final String FIXTURE   = "protoss-probe-economy-fixture.json";

    @Test
    void noBaselineHasALiveEnemy() throws IOException {
        List<String> wrong = new ArrayList<>();
        int          read  = 0;
        for (Path file : files()) {
            String name = file.getFileName().toString();
            if (name.endsWith(BUILDINGS) || name.equals(FIXTURE)) {continue;}
            read++;
            if (!json(file).path("opponentRemoved").asBoolean()) {wrong.add(name);}
        }
        assertEquals(List.of(), wrong);
        assertEquals(53, read, "baselines");
    }

    @Test
    void theBuildingsStandOnTheBaseOfTheirBaseline() throws IOException {
        List<String> wrong = new ArrayList<>();
        int          read  = 0;
        for (Path file : files()) {
            String name = file.getFileName().toString();
            if (!name.endsWith(BUILDINGS)) {continue;}
            read++;
            JsonNode base     = json(file.resolveSibling(name.replace(BUILDINGS, ".json"))).path("basePosition");
            JsonNode townHall = json(file).elements().next();
            if (!base.equals(townHall)) {wrong.add(name + ": base " + base + ", town hall " + townHall);}
        }
        assertEquals(List.of(), wrong);
        assertEquals(19, read, "buildings files");
    }

    /**
     * A gas building stands exactly on its geyser. The recorder creates it by a debug command on the geyser, and SC2 puts it on the
     * nearest free ground instead, so the way of the gas workers is too long and no gas number of these baselines tells what SC2
     * does. The list gets shorter when they are recorded again (#901), never longer.
     */
    @Test
    void theseGasBuildingsStandBesideTheirGeyser() throws IOException {
        List<String> beside = new ArrayList<>();
        for (Path file : files()) {
            String name = file.getFileName().toString();
            if (!name.endsWith(BUILDINGS)) {continue;}
            JsonNode geysers = json(file.resolveSibling(name.replace(BUILDINGS, ".json"))).path("geyserPositions");
            json(file).fields().forEachRemaining(b -> {
                if (!b.getKey().matches("(ASSIMILATOR|REFINERY|EXTRACTOR)-.*")) {return;}
                double x = b.getValue().get(0).asDouble(), y = b.getValue().get(1).asDouble();
                for (JsonNode g : geysers) {
                    if (g.path("x").asDouble() == x && g.path("y").asDouble() == y) {return;}
                }
                beside.add(name.replace(BUILDINGS, "") + " " + b.getKey());
            });
        }
        assertEquals(List.of("cal-gas-baseline-3w ASSIMILATOR-26",
                             "cal-gas-dual-6w ASSIMILATOR-26", "cal-gas-dual-6w ASSIMILATOR-38",
                             "cal-two-base-economy ASSIMILATOR-26", "cal-two-base-economy ASSIMILATOR-112",
                             "cal-two-base-economy-terran REFINERY-26", "cal-two-base-economy-terran REFINERY-126",
                             "cal-two-base-economy-zerg EXTRACTOR-39", "cal-two-base-economy-zerg EXTRACTOR-105"), beside);
    }

    private static List<Path> files() throws IOException {
        try (Stream<Path> all = Files.walk(DIR)) {
            return all.filter(p -> p.toString().endsWith(".json") && !p.startsWith(DIR.resolve("live-enemy"))).sorted().toList();
        }
    }

    private static JsonNode json(Path file) throws IOException {return new ObjectMapper().readTree(file.toFile());}
}
