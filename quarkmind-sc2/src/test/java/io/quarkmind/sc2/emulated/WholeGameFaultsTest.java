package io.quarkmind.sc2.emulated;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every recording that can be played as a game, played to its last loop: whoever goes wrong is noted and put where SC2 has it, so all faults are
 * seen, not only the first (#944). They stand in whole-game-faults.txt, each with its name, and so does why the other recordings are left out. A
 * change may never add a line; when a fault is mended its lines go.
 */
class WholeGameFaultsTest {

    private static final Path PROFILER = Path.of("src/test/resources/profiler"), LADDER = Path.of("../docs/sc2-worker-ladder.md");

    /** What came of one recording: why it is left out, or its faults and the orders its recorder gave. */
    private record Played(String recording, String leftOut, List<String> faults, List<String> fromOutside) {}

    @Test
    void everyFaultOfEveryGame() throws IOException {
        List<Path> files;
        try (Stream<Path> all = Files.list(PROFILER.resolve("noenemy"))) {files = all.filter(p -> p.toString().endsWith(".json")).toList();}
        List<Played>         played = files.parallelStream().map(WholeGameFaultsTest::play).toList();
        Map<String, Integer> out    = new TreeMap<>();
        for (Played p : played) {if (p.leftOut != null) {out.merge(p.leftOut, 1, Integer::sum);}}
        assertThat(out.entrySet().stream().map(e -> "left out | " + e.getKey() + " | " + e.getValue())).as("left out").containsExactlyInAnyOrderElementsOf(lines("left out"));
        assertThat(played.stream().filter(p -> p.leftOut == null).map(Played::recording)).as("played").containsExactlyInAnyOrderElementsOf(names("game", "scene"));
        assertThat(played.stream().flatMap(p -> p.faults.stream())).as("faults")
                .containsExactlyInAnyOrderElementsOf(faults().stream().map(l -> l.substring(0, l.lastIndexOf(" | "))).toList());
        // Such a worker is put right and not judged, so a worker the emulator sends off by mistake would hide here.
        assertThat(played.stream().flatMap(p -> p.fromOutside.stream())).as("orders from the recorder").containsExactlyInAnyOrderElementsOf(lines("from outside"));
    }

    private static Played play(final Path file) {
        String recording = file.getFileName().toString().replace("-run1.json", "");
        try {
            JsonNode root = new ObjectMapper().readTree(file.toFile());
            String   why  = RecordedGame.whyNot(root);
            if (why != null) {return new Played(recording, why, List.of(), List.of());}
            RecordedGame game   = new RecordedGame(root);
            List<String> faults = game.playOn().stream().map(f -> "%s | %s | loop %d | %s | %s".formatted(f.kind(), recording, f.loop(), f.worker(), f.what())).toList();
            return new Played(recording, null, faults, game.fromOutside.stream().map(o -> "from outside | " + recording + " | " + o).toList());
        } catch (IOException e) {throw new UncheckedIOException(e);}
    }

    /**
     * Two ways of looking, one result: the lists of single decisions and single walks have the same faults on these games, each as often. Only the
     * games can show who mines first, a cargo that comes late or early, and a fault that follows from that of another worker on the same loop. Not
     * compared are decisions the list calls not known, for one who came from nobody knows where.
     */
    @Test
    void theListsOfSingleDecisionsAndWalksSayTheSame() throws IOException {
        Set<String> games  = Set.copyOf(names("game", "scene"));
        List<String> single = new ArrayList<>(), whole = new ArrayList<>(), unknown = new ArrayList<>();
        for (String line : Files.readAllLines(PROFILER.resolve("arrival-differences-noenemy.txt"))) {
            String[] p = line.split(" ");
            if (line.startsWith("#") || p.length < 3 || !games.contains(p[1].replace("-run1.json", ""))) {continue;}
            String kind = switch (p[0]) {case "late" -> "order one loop late"; case "patch" -> "patch"; default -> "stay or leave";};
            (line.contains("EM=not known") || line.substring(line.indexOf("EM=")).contains(" or ") ? unknown : single).add(p[1].replace("-run1.json", "") + " " + p[2].substring(1) + " " + kind);
        }
        for (String line : Files.readAllLines(PROFILER.resolve("path-finder-open.txt"))) {
            List<String> p = parts(line);
            if (p.size() == 8 && games.contains(p.get(2))) {single.add(p.get(2) + " walk of " + p.get(4).substring(4) + " " + p.get(6));}
        }
        for (String line : faults()) {
            List<String> p = parts(line);
            if (Set.of("who mines first", "cargo").contains(p.get(0)) || p.get(5).contains(", the same walk as in ") || p.get(5).startsWith("follows from ")) {continue;}
            whole.add(p.get(1) + (p.get(0).equals("walk") ? " walk of " + p.get(3) + " " + p.get(5) : " " + p.get(2).substring(5) + " " + p.get(0)));
        }
        whole.removeAll(unknown);
        assertThat(whole).containsExactlyInAnyOrderElementsOf(single);
    }

    /** The table "What the faults cost" in the ladder: each fault, how often and in how many games, and how often in the scenes. */
    @Test
    void theLadderHasTheNumbers() throws IOException {
        List<String>             games = names("game");
        Map<String, List<String>> in   = new TreeMap<>();   // by fault: the recording of each
        for (String line : faults()) {in.computeIfAbsent(parts(line).get(5).split(", the same walk as in ")[0], n -> new ArrayList<>()).add(parts(line).get(1));}
        Set<String> found = in.entrySet().stream().map(e -> {
            List<String> own = e.getValue().stream().filter(games::contains).toList();
            return "| " + e.getKey() + " | " + own.size() + " | " + Set.copyOf(own).size() + " | " + (e.getValue().size() - own.size());
        }).collect(Collectors.toSet());
        List<String> ladder = Files.readAllLines(LADDER);
        long         faults = in.values().stream().flatMap(List::stream).filter(games::contains).count();
        assertThat(ladder.stream().dropWhile(l -> !l.startsWith("| Fault | Times | Games |")).skip(2).takeWhile(l -> l.startsWith("| ")).map(l -> l.substring(0, l.lastIndexOf(" | "))))
                .containsExactlyInAnyOrderElementsOf(found);
        assertThat(ladder).anyMatch(l -> l.contains(games.size() + " games have " + faults + " faults"));
    }

    private static List<String> names(final String... kinds) throws IOException {
        List<String> out = new ArrayList<>();
        for (String kind : kinds) {lines(kind).forEach(l -> out.add(parts(l).get(1)));}
        return out;
    }

    private static List<String> faults() throws IOException {
        return all().stream().filter(l -> !Set.of("left out", "game", "scene", "from outside").contains(parts(l).get(0))).toList();
    }

    private static List<String> lines(final String kind) throws IOException {return all().stream().filter(l -> parts(l).get(0).equals(kind)).toList();}

    private static List<String> all() throws IOException {
        return Files.readAllLines(PROFILER.resolve("whole-game-faults.txt")).stream().filter(l -> !l.isBlank() && !l.startsWith("#")).toList();
    }

    private static List<String> parts(final String line) {return Arrays.stream(line.split("[|]")).map(String::trim).toList();}
}
