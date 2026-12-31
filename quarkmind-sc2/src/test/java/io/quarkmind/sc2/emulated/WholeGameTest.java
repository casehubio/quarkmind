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

    /**
     * Pinned exactly. The first loop that differs may only become later, and each has its fault named: the table "Whole games" in
     * docs/sc2-worker-ladder.md. After it a game says nothing about SC2, so the number of places is no measure of how good the emulator is.
     */
    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', textBlock = """
            debug-create-8w-bot-a | loops 47 to 845: 8 of 8 workers exact, 6392 of 6392 places; none differs; cargo: 0 differ
            debug-create-8w-top-a | loops 47 to 845: 8 of 8 workers exact, 6392 of 6392 places; none differs; cargo: 0 differ
            gather-16w-p0-long-bot-a | loops 47 to 1145: 16 of 16 workers exact, 17584 of 17584 places; none differs; cargo: 0 differ
            gather-16w-p0-long-bot-b | loops 47 to 1145: 16 of 16 workers exact, 17584 of 17584 places; none differs; cargo: 0 differ
            gather-16w-p0-long-top-a | loops 47 to 1145: 10 of 16 workers exact, 13066 of 17584 places; first on loop 215: 4356571138 SC2 Row[at=Pos[x=517449, y=678443], carrying=false, patch=2] EM Row[at=Pos[x=517454, y=678449], carrying=false, patch=4]; cargo: 0 differ
            gather-16w-p0-long-top-b | loops 47 to 1145: 16 of 16 workers exact, 17584 of 17584 places; none differs; cargo: 0 differ
            gather-24w-p0-long-bot-a | loops 47 to 1145: 6 of 24 workers exact, 15076 of 26376 places; first on loop 248: 4355522562 SC2 Row[at=Pos[x=533242, y=185777], carrying=false, patch=0] EM Row[at=Pos[x=533251, y=185823], carrying=false, patch=1]; cargo: 0 differ
            gather-24w-p0-long-bot-b | loops 47 to 1145: 11 of 24 workers exact, 23561 of 26376 places; first on loop 406: 4355522562 SC2 Row[at=Pos[x=530962, y=184156], carrying=false, patch=7] EM Row[at=Pos[x=530927, y=184138], carrying=false, patch=0]; cargo: 0 differ
            gather-24w-p0-long-top-a | loops 47 to 1145: 6 of 24 workers exact, 14299 of 26376 places; first on loop 227: 4354998274 SC2 Row[at=Pos[x=531142, y=660649], carrying=false, patch=4] EM Row[at=Pos[x=531142, y=660648], carrying=false, patch=7]; cargo: 0 differ
            gather-24w-p0-long-top-b | loops 47 to 1145: 9 of 24 workers exact, 20022 of 26376 places; first on loop 490: 4354211842 SC2 Row[at=Pos[x=541632, y=663909], carrying=false, patch=6] EM Row[at=Pos[x=541457, y=664211], carrying=false, patch=6]; cargo: 0 differ
            gather-36w-p0-long-bot-a | loops 47 to 1145: 4 of 36 workers exact, 19010 of 39564 places; first on loop 270: 4362076161 SC2 Row[at=Pos[x=531159, y=181746], carrying=false, patch=3] EM Row[at=Pos[x=531198, y=181790], carrying=false, patch=6]; cargo: 0 differ
            gather-36w-p0-long-bot-b | loops 47 to 1145: 24 of 36 workers exact, 36295 of 39564 places; first on loop 298: 4362076161 SC2 Row[at=Pos[x=541482, y=187788], carrying=false, patch=6] EM Row[at=Pos[x=541481, y=187788], carrying=false, patch=6]; cargo: 0 differ
            gather-36w-p0-long-top-a | loops 47 to 1145: 5 of 36 workers exact, 25273 of 39564 places; first on loop 53: 4363386881 SC2 Row[at=Pos[x=521259, y=649731], carrying=false, patch=0] EM Row[at=Pos[x=521258, y=649731], carrying=false, patch=0]; cargo: 0 differ
            gather-36w-p0-long-top-b | loops 47 to 1145: 0 of 36 workers exact, 14531 of 39564 places; first on loop 53: 4363386881 SC2 Row[at=Pos[x=521259, y=649731], carrying=false, patch=0] EM Row[at=Pos[x=521258, y=649731], carrying=false, patch=0]; cargo: 0 differ
            clean-24w-early-seed1-top-a | loops 111 to 1209: 6 of 24 workers exact, 19210 of 26376 places; first on loop 446: 4356308994 SC2 Row[at=Pos[x=531261, y=662927], carrying=false, patch=1] EM Row[at=Pos[x=531189, y=662946], carrying=false, patch=1]; cargo: 0 differ
            """)
    void theFirstLoopThatDiffers(final String recording, final String expected) throws IOException {
        String found = new Game(recording).firstDifference();
        assertEquals(expected, found);
        var differs = java.util.regex.Pattern.compile("first on loop (\\d+)").matcher(found);
        if (differs.find()) {
            assertThat(java.nio.file.Files.readAllLines(Path.of("../docs/sc2-worker-ladder.md"))).as("the ladder names the fault")
                    .anyMatch(line -> line.startsWith("| `" + recording + "` | " + differs.group(1) + " | "));
        }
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

        /** The place of every worker on every loop after the first row, and of the first loop that differs every worker that does. The cargo is compared up to that loop. */
        String firstDifference() {
            int                  first = sc2.firstKey(), last = sc2.lastKey(), workers = sc2.get(first).size(), same = 0, cargo = 0;
            Map<String, Integer> wrong = new TreeMap<>();   // by worker: its first loop that differs
            for (int loop = first + 1; loop <= last; loop++) {
                for (var w : sc2.get(loop).entrySet()) {
                    Row own = em.get(loop).get(w.getKey());
                    if (own.at.equals(w.getValue().at)) {same++;} else {wrong.putIfAbsent(w.getKey(), loop);}
                    if (wrong.isEmpty() && own.carrying != w.getValue().carrying) {cargo++;}
                }
            }
            int          at  = wrong.values().stream().mapToInt(l -> l).min().orElse(0);
            List<String> who = wrong.keySet().stream().filter(t -> wrong.get(t) == at).map(t -> t + " SC2 " + sc2.get(at).get(t) + " EM " + em.get(at).get(t)).toList();
            return "loops %d to %d: %d of %d workers exact, %d of %d places; %s; cargo: %d differ".formatted(first + 1, last, workers - wrong.size(), workers,
                    same, (last - first) * workers, at == 0 ? "none differs" : "first on loop " + at + ": " + String.join(", ", who), cargo);
        }
    }

    private static int fp(final JsonNode v) {return (int) Math.round(v.asDouble() * 4096);}

    private static int fp(final double v) {return (int) Math.round(v * 4096);}
}
