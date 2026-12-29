package io.quarkmind.sc2.emulated;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkmind.domain.Point2d;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ArrivalDecisionTest {

    private static final Path PROFILER_DIR = Path.of("src/test/resources/profiler");
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final float ARRIVAL_RADIUS = 0.375f;
    private static final float PATCH_HW = 1.0f;
    private static final float PATCH_HH = 0.5f;
    private static final double RECENTLY_MINED_THRESHOLD = 170.0;

    /** One worker on one row. {@code retargeted}: it was sent on to its patch from another one. */
    record WS(Long target, boolean atDock, boolean carrying, float x, float y, boolean retargeted) {}

    /**
     * Decisions like SC2's, other ones, and those not known: they hang on the order in which SC2 handled the workers, on how long a miner still
     * needed, or on where somebody came from who was walking already when the recording began, and the recording does not have it.
     */
    private static final class Count {
        private int same, differs, notKnown;

        private void add(final boolean known, final boolean likeSc2) {
            if (!known) {notKnown++;} else if (likeSc2) {same++;} else {differs++;}
        }

        @Override
        public String toString() {return "same " + same + ", differs " + differs + ", not known " + notKnown;}
    }

    /**
     * What it proves: which of SC2's decisions at a taken dock the emulator takes too, shown by recordings in which no enemy lived
     * (the file says {@code "opponentRemoved": true}). Each worker sees the others as SC2 does at its turn, {@link RecordedTurns}.
     * What it does not prove: anything about the decisions counted as "not known".
     * Every arrival that differs stands in the list with its loop.
     */
    @Test
    void emDecisionMatchesSC2ArrivalsWithoutAnEnemy() throws IOException {
        List<Path> files = new ArrayList<>(files(PROFILER_DIR));
        Files.readAllLines(PROFILER_DIR.resolve("path-finder-recordings.txt")).stream().filter(l -> !l.isBlank() && !l.startsWith("#"))
             .map(l -> PROFILER_DIR.resolve(l.strip())).filter(ArrivalDecisionTest::hasArrivals).sorted().forEach(files::add);
        compare(files, """
                arrivals at a taken dock 12631
                one worker there, 24 loops or fewer left: same 2835, differs 21, not known 0
                one worker there, 25 left: same 149, differs 0, not known 5
                one worker there, 26 or more left: same 5550, differs 0, not known 50
                two or more there: same 4001, differs 1, not known 19
                no acceptable patch left: 1316""", """
                02 workers on map: same 168, differs 0, not known 0
                03-05: same 305, differs 18, not known 39
                06-08: same 404, differs 43, not known 133
                09-12: same 633, differs 23, not known 24
                13 or more: same 2447, differs 75, not known 46
                sweep: same 2654, differs 266, not known 0""");
    }

    private static List<Path> files(Path folder) throws IOException {
        try (Stream<Path> s = Files.list(folder)) {
            return s.filter(p -> p.toString().endsWith(".json")).filter(ArrivalDecisionTest::hasArrivals).sorted().toList();
        }
    }

    private static List<String> listed(String list) throws IOException {
        return Files.readAllLines(PROFILER_DIR.resolve(list)).stream().filter(l -> !l.isBlank() && !l.startsWith("#")).toList();
    }

    private static boolean hasArrivals(Path file) {
        String name = file.getFileName().toString();
        return !name.startsWith("like-for-like-") && !name.startsWith("push-");   // push-*: probes beside a footprint, nobody mines
    }

    private void compare(List<Path> files, String expectedCounts, String expectedPatches) throws IOException {
        List<Count>        stay              = Stream.generate(Count::new).limit(4).toList();   // 24 or fewer left, 25, 26 or more, two or more there
        Map<String, Count> picks             = new TreeMap<>();
        List<String>       unacceptablePicks = new ArrayList<>(), forcedNotFewest = new ArrayList<>(), exc = new ArrayList<>();
        int                forcedLeaves      = 0, total = 0;

        for (Path path : files) {
            JsonNode root = MAPPER.readTree(path.toFile());
            if (!root.path("opponentRemoved").asBoolean()) {continue;}
            String name = path.getFileName().toString();

            JsonNode ppN = root.get("patchPositions");
            JsonNode obsN = root.get("observations");
            if (ppN == null || ppN.isEmpty() || obsN == null || obsN.isEmpty() || root.get("thPosition") == null) {continue;}
            if (IntStream.range(0, Math.min(200, obsN.size())).noneMatch(i -> obsN.get(i).has("orderTargetTag"))) {continue;}

            List<Long> pTags = new ArrayList<>();
            ppN.fieldNames().forEachRemaining(k -> pTags.add(Long.parseLong(k)));
            Collections.sort(pTags);
            int pc = pTags.size();
            Point2d[] cen = new Point2d[pc];
            for (int i = 0; i < pc; i++) {
                JsonNode pos = ppN.get(String.valueOf(pTags.get(i)));
                cen[i] = new Point2d((float) pos.get(0).asDouble(), (float) pos.get(1).asDouble());
            }

            TreeMap<Integer, List<JsonNode>> byLoop = new TreeMap<>();
            for (JsonNode obs : obsN) {byLoop.computeIfAbsent(obs.get("gameLoop").asInt(), k -> new ArrayList<>()).add(obs);}
            List<Integer>       loops = new ArrayList<>(byLoop.keySet());
            List<Map<Long, WS>> rows  = rows(byLoop.values(), pTags, cen);
            RecordedTurns       turns = new RecordedTurns(root, loops, rows, pTags, cen);

            Map<Long, Integer> lastMined = new HashMap<>();   // worker to patch
            for (var w : rows.get(0).entrySet()) {   // one that carries on the first row comes from the nearest patch
                if (w.getValue().carrying) {
                    lastMined.put(w.getKey(), IntStream.range(0, pc).boxed().min(Comparator.comparingDouble(j -> Math.hypot(w.getValue().x - cen[j].x(), w.getValue().y - cen[j].y()))).orElseThrow());
                }
            }
            double[] lastHarvest = new double[pc];
            Arrays.fill(lastHarvest, Double.NEGATIVE_INFINITY);
            RecordedHarvests   harvests = new RecordedHarvests(root);
            Map<Long, Integer> landed   = new HashMap<>();

            for (int li = 0; li < loops.size(); li++) {
                int           gl   = loops.get(li), row = li;
                Map<Long, WS> prev = li == 0 ? Map.of() : rows.get(li - 1), curr = rows.get(li);
                for (var e : curr.entrySet()) {
                    WS p = prev.get(e.getKey()), c = e.getValue();
                    if (p != null && c.carrying && !p.carrying && p.target != null && pTags.contains(p.target)) {
                        lastHarvest[pTags.indexOf(p.target)] = RecordedHarvests.cargoLoop(gl, loops.get(li - 1), landed.get(e.getKey()));
                        lastMined.put(e.getKey(), pTags.indexOf(p.target));
                    }
                    if (!c.atDock) {landed.remove(e.getKey());} else if (arrives(p, c)) {landed.put(e.getKey(), gl);}
                }

                for (var ar : curr.entrySet()) {
                    long      wt    = ar.getKey();
                    WS        ws    = ar.getValue();
                    if (li + 1 == loops.size() || !turns.landsOn(li, wt)) {continue;}   // on the last row nobody sees what SC2 does
                    List<Long> there = curr.entrySet().stream().filter(e -> e.getKey() != wt && e.getValue().atDock && ws.target.equals(e.getValue().target)).map(Map.Entry::getKey).toList();
                    if (there.isEmpty()) {continue;}
                    int pi = pTags.indexOf(ws.target);
                    total++;

                    int sc2 = RecordedTurns.STAYS;
                    for (int fi = li + 1; fi < Math.min(li + 4, loops.size()) && sc2 == RecordedTurns.STAYS; fi++) {
                        WS then = rows.get(fi).get(wt);
                        if (then == null || then.target == null || then.target.equals(ws.target)) {continue;}
                        sc2 = pTags.contains(then.target) ? pTags.indexOf(then.target) : NOT_A_PATCH;
                        if (loops.get(fi) > gl + 1) {exc.add(String.format("late %s L%d SC2=leaves after %d loops EM=at once", name, gl, loops.get(fi) - gl));}
                    }

                    int[]     belong = new int[pc];
                    boolean[] lately = new boolean[pc];
                    for (int j = 0; j < pc; j++) {
                        long        patch     = pTags.get(j);
                        int         index     = j;
                        OptionalInt byAHolder = harvests.lastByAHolder(patch, gl);
                        belong[j] = (int) curr.entrySet().stream().filter(e -> e.getKey() != wt).filter(e -> Objects.equals(e.getValue().target, patch)
                                                                                                             || e.getValue().carrying && Objects.equals(lastMined.get(e.getKey()), index)).count();
                        lately[j] = gl - lastHarvest[j] <= RECENTLY_MINED_THRESHOLD || byAHolder.isPresent() && gl - byAHolder.getAsInt() <= RECENTLY_MINED_THRESHOLD;
                    }
                    List<RecordedTurns.Way> ways     = turns.ways(li, wt, pi, belong, lately);
                    List<Integer>           sentTo   = ways.stream().map(RecordedTurns.Way::to).filter(p -> p != RecordedTurns.STAYS).toList();
                    boolean                 sc2Left  = sc2 != RecordedTurns.STAYS, known = sentTo.isEmpty() || sentTo.size() == ways.size();
                    double                  left     = there.stream().mapToDouble(t -> turns.loopsToTheCargo(t, row)).map(l -> Double.isNaN(l) ? Double.POSITIVE_INFINITY : l).min().orElseThrow();
                    int                     kind     = there.size() > 1 ? 3 : left <= 24 ? 0 : left == 25 ? 1 : 2;
                    stay.get(kind).add(known, sc2Left != sentTo.isEmpty());
                    if (!known || sc2Left == sentTo.isEmpty()) {
                        exc.add(String.format("%s %s L%d%s SC2=%s EM=%s", List.of("lo", "25", "hi", "2+").get(kind), name, gl, kind == 0 || kind == 2 ? String.format(" lr=%.0f", left) : "",
                                              sc2Left ? "leave" : "stay", !known ? "not known" : sentTo.isEmpty() ? "stay" : "leave"));
                    }
                    if (!sc2Left || sentTo.isEmpty()) {continue;}

                    boolean onePatch = sentTo.size() == 1;   // SC2 sends it on, so only the ways that do can be SC2's; whether it leaves is counted above
                    picks.computeIfAbsent(name.startsWith("sweep") ? "sweep" : onMap(curr.size()), k -> new Count()).add(onePatch || !sentTo.contains(sc2), sentTo.contains(sc2));
                    if (!onePatch || sentTo.get(0) != sc2) {
                        exc.add(String.format("patch %s L%d from P%d SC2=P%d EM=%s", name, gl, pi, sc2, sentTo.stream().map(p -> "P" + p).collect(java.util.stream.Collectors.joining(" or "))));
                    }
                    if (there.size() < 2 || !onePatch) {continue;}
                    WorkerSimulation.PatchInfo[] seen   = ways.stream().filter(way -> way.to() != RecordedTurns.STAYS).findFirst().orElseThrow().seen();
                    int                          em     = sentTo.get(0);
                    List<Integer>                others = IntStream.range(0, pc).filter(j -> j != pi).boxed().toList();
                    if (others.stream().anyMatch(j -> seen[j].isAcceptable())) {
                        if (!seen[em].isAcceptable()) {unacceptablePicks.add(String.format("%s L%d", name, gl));}
                        continue;
                    }
                    forcedLeaves++;
                    int fewest = others.stream().mapToInt(j -> thereOrSent(seen[j])).min().orElseThrow();
                    if (thereOrSent(seen[em]) != fewest || sc2 < 0 || thereOrSent(seen[sc2]) != fewest) {forcedNotFewest.add(String.format("%s L%d", name, gl));}
                }
            }
        }

        String counts = """
                arrivals at a taken dock %d
                one worker there, 24 loops or fewer left: %s
                one worker there, 25 left: %s
                one worker there, 26 or more left: %s
                two or more there: %s
                no acceptable patch left: %d
                """.formatted(total, stay.get(0), stay.get(1), stay.get(2), stay.get(3), forcedLeaves).strip();
        String patches = picks.entrySet().stream().map(e -> e.getKey() + ": " + e.getValue()).collect(java.util.stream.Collectors.joining("\n"));
        if (Boolean.getBoolean("arrivals.write")) {   // to look at a change before it is taken over by hand
            Path out = Path.of("target/arrivals");
            Files.createDirectories(out);
            Files.write(out.resolve("differences.txt"), exc);
            Files.write(out.resolve("not-fewest.txt"), forcedNotFewest);
            Files.writeString(out.resolve("counts.txt"), counts + "\n" + patches + "\n" + String.join("\n", levels(stay, picks)) + "\n");
        }

        // Every arrival on which SC2 and the emulator differ, about staying or leaving or about the patch, by recording and loop.
        assertEquals(String.join("\n", listed("arrival-differences-noenemy.txt")), String.join("\n", exc));

        // A claimed or busy patch is only chosen when no acceptable one exists
        assertThat(unacceptablePicks).as("2+dock picks of an unacceptable patch").isEmpty();
        // These recorded arrivals go against "the patch with the fewest workers". Open, on the ladder at rung 3.
        assertThat(forcedNotFewest).as("forced leaves where SC2 or the EM skipped the fewest-worker patch").containsExactlyElementsOf(listed("arrival-not-fewest-noenemy.txt"));

        // Exact, not limits: an open gap must not move unnoticed. A new recording may change them; a change of the
        // emulator may only move an arrival to "same".
        assertEquals(expectedCounts, counts);
        assertEquals(expectedPatches, patches);
        String ladder = Files.readString(Path.of("../docs/sc2-worker-ladder.md"));
        String begin  = "<!-- decisions: held by ArrivalDecisionTest -->\n";
        assertEquals(String.join("\n", levels(stay, picks)), ladder.substring(ladder.indexOf(begin) + begin.length(), ladder.indexOf("\n<!-- end of decisions -->")));
    }

    private static final int NOT_A_PATCH = -2;

    /** Every row of the recording: who is where, at a dock or not, and whether it was sent on to its patch. */
    private static List<Map<Long, WS>> rows(final Collection<List<JsonNode>> observations, final List<Long> patches, final Point2d[] centres) {
        List<Map<Long, WS>> rows = new ArrayList<>();
        Map<Long, WS>       prev = Map.of();
        for (List<JsonNode> loop : observations) {
            Map<Long, WS> curr = new HashMap<>();
            for (JsonNode obs : loop) {
                long    tag     = obs.get("tag").asLong();
                Long    target  = obs.hasNonNull("orderTargetTag") ? obs.get("orderTargetTag").asLong() : null;
                boolean carries = obs.get("carrying").asBoolean();
                float   x       = (float) obs.get("x").asDouble(), y = (float) obs.get("y").asDouble();
                int     patch   = target == null ? -1 : patches.indexOf(target);
                WS      p       = prev.get(tag);
                boolean newOne  = p != null && !p.carrying && p.target != null && !Objects.equals(p.target, target);   // out of nothing it is the recorder's order, not SC2's
                boolean sentOn  = p != null && (carries || !p.carrying) && (newOne || p.retargeted);
                curr.put(tag, new WS(target, patch >= 0 && !carries && within(x, y, centres[patch].x(), centres[patch].y()), carries, x, y, sentOn));
            }
            rows.add(curr);
            prev = curr;
        }
        return rows;
    }

    private static boolean arrives(final WS before, final WS now) {return before == null || !before.atDock || !Objects.equals(before.target, now.target);}

    /** The levels of rungs 2 to 4 in the ladder say what is counted here, smallest scenario first. A level is reached at 0. */
    private static List<String> levels(final List<Count> stay, final Map<String, Count> picks) {
        String[]     stays   = {"one worker there, 24 loops or fewer left", "one worker there, exactly 25 left", "one worker there, 26 or more left", "two or more there"};
        String[][]   choices = {{"02 workers on map", "2 workers on the map"}, {"03-05", "3 to 5 workers"}, {"06-08", "6 to 8 workers"},
                                {"09-12", "9 to 12 workers"}, {"13 or more", "13 workers or more"}};
        List<String> rows    = new ArrayList<>(List.of("| Level | Reached when no decision differs any more | Differs now | State |", "|---|---|---|---|"));
        for (int i = 0; i < 4; i++) {rows.add(level("S" + (i + 1), "Stay or leave: " + stays[i], stay.get(i)));}
        for (int i = 0; i < 5; i++) {rows.add(level("C" + (i + 1), "Which patch: " + choices[i][1], picks.get(choices[i][0])));}
        rows.add(level("C0", "Which patch: sweeps, one worker mines and one arrives", picks.get("sweep")));
        return rows;
    }

    /** What is not known is not right: with it a level is not reached. */
    private static String level(final String name, final String what, final Count count) {
        String notKnown = count.notKnown == 0 ? "" : ", " + count.notKnown + " not known";
        return "| %s | %s | %d of %d%s | %s |".formatted(name, what, count.differs, count.same + count.differs + count.notKnown, notKnown,
                                                         count.differs + count.notKnown == 0 ? "**reached**" : count.differs + " to go" + notKnown);
    }

    private static int thereOrSent(WorkerSimulation.PatchInfo patch) {return patch.workersAtDock() + patch.sentThere();}

    private static String onMap(int workers) {
        return workers <= 2 ? "02 workers on map" : workers <= 5 ? "03-05" : workers <= 8 ? "06-08" : workers <= 12 ? "09-12" : "13 or more";
    }

    private static boolean within(float wx, float wy, float px, float py) {
        float dx = Math.abs(wx - px), dy = Math.abs(wy - py);
        if (dx <= PATCH_HW && dy <= PATCH_HH + ARRIVAL_RADIUS) return true;
        if (dy <= PATCH_HH && dx <= PATCH_HW + ARRIVAL_RADIUS) return true;
        if (dx <= PATCH_HW + ARRIVAL_RADIUS && dy <= PATCH_HH + ARRIVAL_RADIUS) {
            float cdx = dx - PATCH_HW, cdy = dy - PATCH_HH;
            return cdx * cdx + cdy * cdy <= ARRIVAL_RADIUS * ARRIVAL_RADIUS;
        }
        return false;
    }
}
