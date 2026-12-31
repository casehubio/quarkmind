package io.quarkmind.sc2.emulated;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Whole games, loop by loop (#944). The emulator gets from the recording who stands where on the first row, the patch each is sent to and SC2's
 * order of the workers on every loop, nothing else. From there on it plays alone: nothing is put right on the way.
 *
 * <p>What it proves: up to the loop named here every worker stands where SC2's does, to the fp. What it does not prove: anything about the loops
 * after it, for one wrong decision changes what all the others find. No enemy lived in these recordings, the file says so.
 */
class WholeGameTest {

    /** Pinned exactly. The first loop that differs may only become later, and each has its fault named. */
    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', textBlock = """
            debug-create-8w-bot-a | loops 47 to 845: 8 of 8 workers exact, 6392 of 6392 places; none differs; cargo: 49 drops a loop early, 0 other
            debug-create-8w-top-a | loops 47 to 845: 8 of 8 workers exact, 6392 of 6392 places; none differs; cargo: 48 drops a loop early, 0 other
            """)
    void theFirstLoopThatDiffers(final String recording, final String expected) throws IOException {
        assertEquals(expected, new Game(recording).firstDifference());
    }

    private record Pos(int x, int y) {}

    /** What a row of the recording says of one worker; {@code patch} is the one its order names, -1 for none. */
    private record Row(Pos at, boolean carrying, int patch) {}

    private static final class Game {

        private final TreeMap<Integer, Map<String, Row>> sc2   = new TreeMap<>();   // by loop, then by worker
        private final Map<Integer, List<String>>         order = new HashMap<>();   // SC2's, by loop
        private final Map<Integer, Map<String, Row>>     em    = new HashMap<>();

        Game(final String recording) throws IOException {
            JsonNode root = new ObjectMapper().readTree(Path.of("src/test/resources/profiler/noenemy/" + recording + "-run1.json").toFile());
            assertThat(root.path("opponentRemoved").asBoolean()).as("no enemy lived").isTrue();
            boolean bottom = root.get("thPosition").get(1).asDouble() < 104;
            read(root, bottom);
            play(bottom);
        }

        private void read(final JsonNode root, final boolean bottom) {
            Map<Pos, Integer>  places  = new HashMap<>();
            Map<Long, Integer> patches = new HashMap<>();
            TorchesAIE.patches(bottom).forEach(p -> places.put(new Pos(fp(p.position().x()), fp(p.position().y())), places.size()));
            root.get("patchPositions").properties().forEach(p -> patches.put(Long.parseLong(p.getKey()), places.get(new Pos(fp(p.getValue().get(0)), fp(p.getValue().get(1))))));
            assertThat(patches.values()).as("the patches of the map").containsExactlyInAnyOrder(0, 1, 2, 3, 4, 5, 6, 7);
            for (JsonNode o : root.get("observations")) {
                sc2.computeIfAbsent(o.get("gameLoop").asInt(), l -> new TreeMap<>())
                   .put(o.get("tag").asText(), new Row(new Pos(fp(o.get("x")), fp(o.get("y"))), o.get("carrying").asBoolean(), patches.getOrDefault(o.path("orderTargetTag").asLong(), -1)));
            }
            int first = sc2.firstKey();
            assertEquals(sc2.size() - 1, sc2.lastKey() - first, "a row for every loop");
            assertThat(sc2.values()).as("the same workers all the time").allMatch(row -> row.keySet().equals(sc2.get(first).keySet()));
            JsonNode full = root.get("patchObservations").get(0).get("minerals");
            for (JsonNode list : root.get("patchObservations")) {
                order.put(list.get("gameLoop").asInt(), list.get("rawOrder").valueStream().map(JsonNode::asText).filter(sc2.get(first)::containsKey).toList());
                if (list.get("gameLoop").asInt() <= first) {assertEquals(full, list.get("minerals"), "nothing was mined before the first row");}
            }
        }

        private void play(final boolean bottom) {
            int              first = sc2.firstKey();
            List<String>     tags  = List.copyOf(sc2.get(first).keySet());
            WorkerSimulation sim   = new WorkerSimulation();
            sim.setGeysers(TorchesAIE.geysers(bottom));
            sim.onTownHallCompleted("nexus", TorchesAIE.nexus(bottom), TorchesAIE.patches(bottom));
            sim.onInitialWorkers(tags, TorchesAIE.nexus(bottom), "nexus");
            for (String tag : tags) {
                Row stands = sc2.get(first).get(tag), sent = sc2.get(first + 1).get(tag);
                assertEquals(-1, stands.patch, "has no order on the first row");
                assertThat(sent.patch).as("is sent to a patch on the next one").isNotEqualTo(-1);
                assertThat(stands.carrying).as("has no cargo on the first row").isFalse();
                sim.placeAtDeposit(tag, sent.patch, stands.at.x, stands.at.y);
            }
            int[] now = {0};
            sim.turnOrder = all -> {
                List<String> turns = order.get(now[0]);
                assertEquals(all.size(), turns.size(), "SC2's order has every worker");
                all.sort(Comparator.comparingInt(w -> turns.indexOf(w.tag())));
            };
            sim.preparePhysicsTick(first + 1);
            for (now[0] = first + 1; now[0] <= sc2.lastKey(); now[0]++) {
                sim.stepOneLoop(now[0]);
                Map<String, Row> row = new HashMap<>();
                for (SimulatedWorker w : sim.allWorkers()) {
                    row.put(w.tag(), new Row(new Pos(w.posXFp, w.posYFp), w.cargo > 0, sim.bases().get(0).patches().indexOf(w.assignedPatch)));
                }
                em.put(now[0], row);
            }
        }

        /**
         * The place of every worker on every loop after the first row, and of the first loop that differs every worker that does. The cargo is compared
         * up to that loop. SC2 still shows it on the loop on which the worker lands at the nexus, the emulator does not: such a drop is counted apart.
         */
        String firstDifference() {
            int                  first = sc2.firstKey(), last = sc2.lastKey(), workers = sc2.get(first).size(), same = 0, drops = 0, other = 0;
            Map<String, Integer> wrong = new TreeMap<>();   // by worker: its first loop that differs
            for (int loop = first + 1; loop <= last; loop++) {
                for (var w : sc2.get(loop).entrySet()) {
                    Row own = em.get(loop).get(w.getKey()), real = w.getValue();
                    if (own.at.equals(real.at)) {same++;} else {wrong.putIfAbsent(w.getKey(), loop);}
                    if (!wrong.isEmpty() || own.carrying == real.carrying) {continue;}
                    boolean drop = real.carrying && em.get(loop - 1).get(w.getKey()).carrying && (loop == last || !sc2.get(loop + 1).get(w.getKey()).carrying);
                    if (drop) {drops++;} else {other++;}
                }
            }
            int          at  = wrong.values().stream().mapToInt(l -> l).min().orElse(0);
            List<String> who = wrong.keySet().stream().filter(t -> wrong.get(t) == at).map(t -> t + " SC2 " + sc2.get(at).get(t) + " EM " + em.get(at).get(t)).toList();
            return "loops %d to %d: %d of %d workers exact, %d of %d places; %s; cargo: %d drops a loop early, %d other".formatted(first + 1, last, workers - wrong.size(), workers,
                    same, (last - first) * workers, at == 0 ? "none differs" : "first on loop " + at + ": " + String.join(", ", who), drops, other);
        }
    }

    private static int fp(final JsonNode v) {return (int) Math.round(v.asDouble() * 4096);}

    private static int fp(final double v) {return (int) Math.round(v * 4096);}
}
