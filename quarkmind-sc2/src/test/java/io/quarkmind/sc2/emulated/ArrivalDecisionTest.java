package io.quarkmind.sc2.emulated;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkmind.domain.Point2d;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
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

    record WS(Long target, boolean atDock, boolean carrying, float x, float y, boolean retargeted) {}

    /**
     * What it proves: which of SC2's decisions at a taken dock the emulator takes too, shown by recordings in which no enemy lived
     * (the file says {@code "opponentRemoved": true}): one worker there with 24 loops or fewer left, stay; 26 or more, leave.
     * What it does not prove: that SC2 always leaves a dock with two or more workers. With 24 and 36 workers on the map it often
     * stays; {@code decision-facts.py} counts how often.
     * Rung 2 is open: every arrival that differs stands in the list with its loop.
     */
    @Test
    void emDecisionMatchesSC2ArrivalsWithoutAnEnemy() throws IOException {
        List<Path> files = new ArrayList<>(files(PROFILER_DIR));
        Files.readAllLines(PROFILER_DIR.resolve("path-finder-recordings.txt")).stream().filter(l -> !l.isBlank() && !l.startsWith("#"))
             .map(l -> PROFILER_DIR.resolve(l.strip())).filter(ArrivalDecisionTest::hasArrivals).sorted().forEach(files::add);
        compare(files, """
                arrivals at a taken dock 12644
                one worker there, 24 loops or fewer left: same 2800, differs 21
                one worker there, 25 left: same 82, differs 72
                one worker there, 26 or more left: same 5460, differs 182
                two or more there: same 3606, differs 421
                no acceptable patch left: 1375""", """
                02 workers on map: same patch 168, other patch 0
                03-05: same patch 302, other patch 60
                06-08: same patch 392, other patch 188
                09-12: same patch 589, other patch 89
                13 or more: same patch 2126, other patch 377
                sweep: same patch 2654, other patch 266""");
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
        int oneStayAgree = 0, oneStayDisagree = 0;
        int oneLeaveAgree = 0, oneLeaveDisagree = 0;
        int oneStayHiAgree = 0, oneStayHiDisagree = 0;
        int at25Agree = 0, at25Disagree = 0;
        int twoLeaveAgree = 0, twoLeaveDisagree = 0;
        int twoStayAgree = 0, twoStayDisagree = 0;
        List<String> unacceptablePicks = new ArrayList<>();
        int forcedLeaves = 0;
        List<String> forcedNotFewest = new ArrayList<>();
        int total = 0;
        List<String> exc = new ArrayList<>();
        Map<String, int[]> picks = new TreeMap<>();

        for (Path path : files) {
            JsonNode root = MAPPER.readTree(path.toFile());
            if (!root.path("opponentRemoved").asBoolean()) {continue;}
            String name = path.getFileName().toString();

            JsonNode ppN = root.get("patchPositions");
            JsonNode thN = root.get("thPosition");
            JsonNode obsN = root.get("observations");
            if (ppN == null || ppN.isEmpty() || obsN == null || obsN.isEmpty() || thN == null) continue;

            boolean hasOrders = false;
            for (int i = 0; i < Math.min(200, obsN.size()); i++)
                if (obsN.get(i).has("orderTargetTag")) { hasOrders = true; break; }
            if (!hasOrders) continue;

            List<Long> pTags = new ArrayList<>();
            ppN.fieldNames().forEachRemaining(k -> pTags.add(Long.parseLong(k)));
            Collections.sort(pTags);
            int pc = pTags.size();
            Map<Long, Integer> t2i = new HashMap<>();
            Point2d[] cen = new Point2d[pc];
            for (int i = 0; i < pc; i++) {
                t2i.put(pTags.get(i), i);
                JsonNode pos = ppN.get(String.valueOf(pTags.get(i)));
                cen[i] = new Point2d((float) pos.get(0).asDouble(), (float) pos.get(1).asDouble());
            }

            Map<Integer, List<JsonNode>> byLoop = new TreeMap<>();
            for (JsonNode obs : obsN)
                byLoop.computeIfAbsent(obs.get("gameLoop").asInt(), k -> new ArrayList<>()).add(obs);
            List<Integer> loops = new ArrayList<>(byLoop.keySet());

            Map<Long, WS> prev = new HashMap<>();
            Map<Long, Long> lastMinedPatch = new HashMap<>();
            // Seed lastMinedPatch: for carrying workers on the first loop, assign nearest patch
            if (!byLoop.isEmpty()) {
                for (JsonNode obs : byLoop.get(loops.get(0))) {
                    if (obs.get("carrying").asBoolean()) {
                        long wt2 = obs.get("tag").asLong();
                        float wx = (float) obs.get("x").asDouble(), wy = (float) obs.get("y").asDouble();
                        double bestD = Double.MAX_VALUE; long bestP = -1;
                        for (int j = 0; j < pc; j++) {
                            double d = Math.sqrt(Math.pow(wx - cen[j].x(), 2) + Math.pow(wy - cen[j].y(), 2));
                            if (d < bestD) { bestD = d; bestP = pTags.get(j); }
                        }
                        if (bestP >= 0) lastMinedPatch.put(wt2, bestP);
                    }
                }
            }
            double[] lastHarv = new double[pc];
            Arrays.fill(lastHarv, Double.NaN);
            RecordedHarvests   harvests = new RecordedHarvests(root);
            Map<Long, Integer> landed   = new HashMap<>();

            for (int li = 0; li < loops.size(); li++) {
                int gl = loops.get(li);
                Map<Long, WS> curr = new HashMap<>();

                for (JsonNode obs : byLoop.get(gl)) {
                    long wt = obs.get("tag").asLong();
                    Long tgt = obs.has("orderTargetTag") && !obs.get("orderTargetTag").isNull()
                            ? obs.get("orderTargetTag").asLong() : null;
                    boolean car = obs.get("carrying").asBoolean();
                    float x = (float) obs.get("x").asDouble();
                    float y = (float) obs.get("y").asDouble();

                    boolean dock = false;
                    if (tgt != null && t2i.containsKey(tgt) && !car)
                        dock = within(x, y, cen[t2i.get(tgt)].x(), cen[t2i.get(tgt)].y());

                    WS p = prev.get(wt);
                    boolean rt = false;
                    if (p != null) {
                        if (!car && p.carrying) rt = false;
                        else if (!Objects.equals(p.target, tgt) && !p.carrying) rt = true;
                        else rt = p.retargeted;
                        if (car && !p.carrying && p.target != null && t2i.containsKey(p.target)) {
                            lastHarv[t2i.get(p.target)] = RecordedHarvests.cargoLoop(gl, loops.get(li - 1), landed.get(wt));
                            lastMinedPatch.put(wt, p.target);
                        }
                    }
                    if (!dock) {landed.remove(wt);}
                    else if (p == null || !p.atDock || !Objects.equals(p.target, tgt)) {landed.put(wt, gl);}
                    curr.put(wt, new WS(tgt, dock, car, x, y, rt));
                }

                List<long[]> arrivals = new ArrayList<>();
                for (var e : curr.entrySet()) {
                    WS c = e.getValue();
                    if (!c.atDock) continue;
                    WS p = prev.get(e.getKey());
                    if (p == null || !Objects.equals(p.target, c.target) || !p.atDock)
                        arrivals.add(new long[]{e.getKey(), c.target});
                }

                for (long[] ar : arrivals) {
                    long wt = ar[0];
                    long pt = ar[1];
                    int pi = t2i.getOrDefault(pt, -1);
                    if (pi < 0) continue;

                    boolean hasOccupant = false;
                    for (var e : curr.entrySet()) {
                        if (e.getKey().longValue() == wt) continue;
                        WS c2 = e.getValue();
                        if (Objects.equals(c2.target, pt) && c2.atDock && !c2.carrying)
                            { hasOccupant = true; break; }
                    }
                    if (!hasOccupant) continue;

                    boolean sc2Left = false;
                    Long newTgt = null;
                    int leftAfter = 0;
                    for (int fi = li + 1; fi < Math.min(li + 4, loops.size()); fi++) {
                        for (JsonNode fo : byLoop.get(loops.get(fi))) {
                            if (fo.get("tag").asLong() == wt) {
                                Long ft = fo.has("orderTargetTag") && !fo.get("orderTargetTag").isNull()
                                        ? fo.get("orderTargetTag").asLong() : null;
                                if (ft != null && ft != pt) { sc2Left = true; newTgt = ft; leftAfter = loops.get(fi) - gl; }
                                break;
                            }
                        }
                        if (sc2Left) break;
                    }

                    // Build PatchInfo[]
                    WorkerSimulation.PatchInfo[] pis = new WorkerSimulation.PatchInfo[pc];
                    for (int j = 0; j < pc; j++) {
                        int wDock = 0; double hr = Double.NaN; boolean cl = false; int tw = 0;
                        long jt = pTags.get(j);
                        for (var e : curr.entrySet()) {
                            if (e.getKey().longValue() == wt) continue;
                            WS ws = e.getValue();
                            if (Objects.equals(ws.target, jt)) {
                                if (ws.carrying) { tw++; continue; }
                                tw++;
                                if (ws.atDock) {
                                    wDock++;
                                    double lr = findCarryLoop(e.getKey(), byLoop, loops, li, gl);
                                    if (!Double.isNaN(lr) && (Double.isNaN(hr) || lr < hr)) hr = lr;
                                } else if (ws.retargeted) cl = true;
                            } else if (ws.carrying && Objects.equals(lastMinedPatch.get(e.getKey()), jt)) {
                                tw++;
                            }
                        }
                        OptionalInt byAHolder = harvests.lastByAHolder(jt, gl);
                        boolean rm = !Double.isNaN(lastHarv[j]) && (gl - lastHarv[j]) <= RECENTLY_MINED_THRESHOLD
                                     || byAHolder.isPresent() && gl - byAHolder.getAsInt() <= RECENTLY_MINED_THRESHOLD;
                        pis[j] = new WorkerSimulation.PatchInfo(cen[j], SC2Fixed.fromFloat(cen[j].x()), SC2Fixed.fromFloat(cen[j].y()), false, wDock, hr, cl, tw, rm);
                    }

                    WS ws = curr.get(wt);
                    var emDec = WorkerSimulation.evaluateArrival(new Point2d(ws.x, ws.y), pi, pis);
                    boolean emLeft = emDec.leave();
                    int occ = pis[pi].workersAtDock();
                    double mlr = pis[pi].harvesterLr();
                    if (Double.isNaN(mlr)) mlr = 45;
                    total++;
                    if (leftAfter > 1) {exc.add(String.format("late %s L%d SC2=leaves after %d loops EM=at once", name, gl, leftAfter));}

                    if (occ >= 2) {
                        if (sc2Left && emLeft) {
                            twoLeaveAgree++;
                            int em = emDec.targetPatchIndex();
                            pick(picks, exc, name, curr.size(), gl, pi, t2i.getOrDefault(newTgt, -1), em);
                            boolean anyAcceptable = false;
                            for (int j = 0; j < pc; j++) {
                                if (j != pi && pis[j].isAcceptable()) {anyAcceptable = true;}
                            }
                            if (anyAcceptable && !pis[em].isAcceptable()) {
                                unacceptablePicks.add(String.format("%s L%d", name, gl));
                            }
                            if (!anyAcceptable) {
                                forcedLeaves++;
                                int fewest = Integer.MAX_VALUE;
                                for (int j = 0; j < pc; j++) {
                                    if (j != pi) {fewest = Math.min(fewest, pis[j].totalWorkers());}
                                }
                                if (pis[em].totalWorkers() != fewest || pis[t2i.get(newTgt)].totalWorkers() != fewest) {
                                    forcedNotFewest.add(String.format("%s L%d", name, gl));
                                }
                            }
                        }
                        else if (sc2Left) { twoLeaveDisagree++; exc.add(String.format("2+ %s L%d lr=%.0f SC2=leave EM=stay", name, gl, mlr)); }
                        else if (!emLeft) twoStayAgree++;
                        else { twoStayDisagree++; exc.add(String.format("2+ %s L%d SC2=stay EM=leave", name, gl)); }
                    } else if (mlr == 25) {
                        if (sc2Left == emLeft) at25Agree++;
                        else { at25Disagree++; exc.add(String.format("25 %s L%d SC2=%s EM=%s", name, gl, sc2Left?"L":"S", emLeft?"L":"S")); }
                        if (sc2Left && emLeft) {
                            pick(picks, exc, name, curr.size(), gl, pi, t2i.getOrDefault(newTgt, -1), emDec.targetPatchIndex());
                        }
                    } else if (mlr <= 24) {
                        if (sc2Left == emLeft) oneStayAgree++;
                        else { oneStayDisagree++; exc.add(String.format("lo %s L%d lr=%.0f SC2=%s EM=%s", name, gl, mlr, sc2Left?"L":"S", emLeft?"L":"S")); }
                    } else {
                        if (sc2Left && emLeft) {
                            oneLeaveAgree++;
                            if (newTgt != null && emDec.targetPatchIndex() >= 0) {
                                pick(picks, exc, name, curr.size(), gl, pi, t2i.getOrDefault(newTgt, -1), emDec.targetPatchIndex());
                            }
                        } else if (sc2Left) { oneLeaveDisagree++; exc.add(String.format("hi %s L%d lr=%.0f SC2=leave EM=stay", name, gl, mlr)); }
                        else if (!emLeft) oneStayHiAgree++;
                        else { oneStayHiDisagree++; exc.add(String.format("hi %s L%d lr=%.0f SC2=stay EM=leave", name, gl, mlr)); }

                    }
                }
                prev = curr;
            }
        }

        // Every arrival on which SC2 and the emulator differ, about staying or leaving or about the patch, by recording and loop.
        assertEquals(String.join("\n", listed("arrival-differences-noenemy.txt")), String.join("\n", exc));

        // A claimed or busy patch is only chosen when no acceptable one exists
        assertThat(unacceptablePicks).as("2+dock picks of an unacceptable patch").isEmpty();
        // These recorded arrivals go against "the patch with the fewest workers". Open, on the ladder at rung 3.
        assertThat(forcedNotFewest).as("forced leaves where SC2 or the EM skipped the fewest-worker patch").containsExactlyElementsOf(listed("arrival-not-fewest-noenemy.txt"));

        // The sweep rows cover only the time around each arrival. What was mined between them comes from RecordedHarvests.
        // Exact, not limits: an open gap must not move unnoticed. A new recording may change them; a change of the
        // emulator may only move an arrival from "differs" to "same".
        assertEquals(expectedCounts, """
                arrivals at a taken dock %d
                one worker there, 24 loops or fewer left: same %d, differs %d
                one worker there, 25 left: same %d, differs %d
                one worker there, 26 or more left: same %d, differs %d
                two or more there: same %d, differs %d
                no acceptable patch left: %d
                """.formatted(total, oneStayAgree, oneStayDisagree, at25Agree, at25Disagree, oneLeaveAgree + oneStayHiAgree,
                              oneLeaveDisagree + oneStayHiDisagree, twoLeaveAgree + twoStayAgree,
                              twoLeaveDisagree + twoStayDisagree, forcedLeaves).strip());
        assertEquals(expectedPatches, picks.entrySet().stream().map(e -> e.getKey() + ": same patch " + e.getValue()[0] + ", other patch " + e.getValue()[1])
                                      .collect(java.util.stream.Collectors.joining("\n")));
        levelsInTheLadder(new int[][]{{oneStayAgree, oneStayDisagree}, {at25Agree, at25Disagree},
                                      {oneLeaveAgree + oneStayHiAgree, oneLeaveDisagree + oneStayHiDisagree},
                                      {twoLeaveAgree + twoStayAgree, twoLeaveDisagree + twoStayDisagree}}, picks);
    }


    /** The levels of rungs 2 to 4 in the ladder say what is counted here, smallest scenario first. A level is reached at 0. */
    private static void levelsInTheLadder(int[][] stay, Map<String, int[]> picks) throws IOException {
        String[]   stays   = {"24 loops or fewer left", "exactly 25 left", "26 or more left"};
        String[][] choices = {{"02 workers on map", "2 workers on the map"}, {"03-05", "3 to 5 workers"}, {"06-08", "6 to 8 workers"},
                              {"09-12", "9 to 12 workers"}, {"13 or more", "13 workers or more"}};
        List<String> rows = new ArrayList<>(List.of("| Level | Reached when no decision differs any more | Differs now | State |", "|---|---|---|---|"));
        for (int i = 0; i < 4; i++) {
            rows.add(level("S" + (i + 1), "Stay or leave: " + (i < 3 ? "one worker there, " + stays[i] : "two or more there"), stay[i]));
        }
        for (int i = 0; i < 5; i++) {rows.add(level("C" + (i + 1), "Which patch: " + choices[i][1], picks.get(choices[i][0])));}
        rows.add(level("C0", "Which patch: sweeps, one worker mines and one arrives", picks.get("sweep")));
        String ladder = Files.readString(Path.of("../docs/sc2-worker-ladder.md"));
        String begin  = "<!-- decisions: held by ArrivalDecisionTest -->\n";
        assertEquals(String.join("\n", rows), ladder.substring(ladder.indexOf(begin) + begin.length(), ladder.indexOf("\n<!-- end of decisions -->")));
    }

    private static String level(String name, String what, int[] sameAndOther) {
        int differs = sameAndOther[1];
        return "| %s | %s | %d of %d | %s |".formatted(name, what, differs, sameAndOther[0] + differs, differs == 0 ? "**reached**" : differs + " to go");
    }

    private static String onMap(int workers) {
        return workers <= 2 ? "02 workers on map" : workers <= 5 ? "03-05" : workers <= 8 ? "06-08" : workers <= 12 ? "09-12" : "13 or more";
    }

    private static void pick(Map<String, int[]> picks, List<String> exc, String name, int workers, int loop, int from, int sc2, int em) {
        picks.computeIfAbsent(name.startsWith("sweep") ? "sweep" : onMap(workers), k -> new int[2])[sc2 == em ? 0 : 1]++;
        if (sc2 != em) {exc.add(String.format("patch %s L%d from P%d SC2=P%d EM=P%d", name, loop, from, sc2, em));}
    }

    private static double findCarryLoop(long tag, Map<Integer, List<JsonNode>> byLoop,
                                        List<Integer> loops, int fromIdx, int gl) {
        for (int fi = fromIdx; fi < Math.min(fromIdx + 100, loops.size()); fi++) {
            for (JsonNode fo : byLoop.get(loops.get(fi))) {
                if (fo.get("tag").asLong() == tag && fo.get("carrying").asBoolean())
                    return loops.get(fi) - gl;
            }
        }
        return Double.NaN;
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
