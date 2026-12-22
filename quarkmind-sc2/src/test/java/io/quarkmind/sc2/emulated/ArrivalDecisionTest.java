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

class ArrivalDecisionTest {

    private static final Path PROFILER_DIR = Path.of("src/test/resources/profiler");
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final float ARRIVAL_RADIUS = 0.375f;
    private static final float PATCH_HW = 1.0f;
    private static final float PATCH_HH = 0.5f;
    private static final double RECENTLY_MINED_THRESHOLD = 170.0;
    private static final Set<String> SKIP = Set.of("arrive-unq-p0-run1.json");
    private static final Set<String> FIRST_TRIAL = Set.of("timed-unq-a-run1.json");

    record WS(Long target, boolean atDock, boolean carrying, float x, float y, boolean retargeted) {}

    @Test
    void emDecisionMatchesSC2Arrivals() throws IOException {
        int oneStayAgree = 0, oneStayDisagree = 0;
        int oneLeaveAgree = 0, oneLeaveDisagree = 0;
        int oneStayHiAgree = 0, oneStayHiDisagree = 0;
        int oneAt25 = 0;
        int twoLeaveAgree = 0, twoLeaveDisagree = 0;
        int twoStayAgree = 0, twoStayDisagree = 0;
        int pickAgree = 0, pickDisagree = 0;
        int twoPickAgree = 0, twoPickDisagree = 0;
        List<String> unacceptablePicks = new ArrayList<>();
        int forcedLeaves = 0;
        List<String> forcedNotFewest = new ArrayList<>();
        int total = 0;
        List<String> exc = new ArrayList<>();

        List<Path> files;
        try (Stream<Path> s = Files.list(PROFILER_DIR)) {
            files = s.filter(p -> p.toString().endsWith(".json"))
                    .filter(p -> !SKIP.contains(p.getFileName().toString()))
                    .filter(p -> !p.getFileName().toString().startsWith("like-for-like-"))
                    .sorted().toList();
        }

        for (Path path : files) {
            JsonNode root = MAPPER.readTree(path.toFile());
            String name = path.getFileName().toString();
            boolean ftOnly = FIRST_TRIAL.contains(name);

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
            boolean moved = false;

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
                    String ab = obs.has("orderAbility") ? obs.get("orderAbility").asText() : "";

                    boolean dock = false;
                    if (tgt != null && t2i.containsKey(tgt) && !car)
                        dock = within(x, y, cen[t2i.get(tgt)].x(), cen[t2i.get(tgt)].y());
                    if (ftOnly && "MOVE".equals(ab)) moved = true;

                    WS p = prev.get(wt);
                    boolean rt = false;
                    if (p != null) {
                        if (!car && p.carrying) rt = false;
                        else if (!Objects.equals(p.target, tgt) && !p.carrying) rt = true;
                        else rt = p.retargeted;
                        if (car && !p.carrying && p.target != null && t2i.containsKey(p.target)) {
                            lastHarv[t2i.get(p.target)] = gl;
                            lastMinedPatch.put(wt, p.target);
                        }
                    }
                    curr.put(wt, new WS(tgt, dock, car, x, y, rt));
                }
                if (ftOnly && moved) { prev = curr; continue; }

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
                    for (int fi = li + 1; fi < Math.min(li + 4, loops.size()); fi++) {
                        for (JsonNode fo : byLoop.get(loops.get(fi))) {
                            if (fo.get("tag").asLong() == wt) {
                                Long ft = fo.has("orderTargetTag") && !fo.get("orderTargetTag").isNull()
                                        ? fo.get("orderTargetTag").asLong() : null;
                                if (ft != null && ft != pt) { sc2Left = true; newTgt = ft; }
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
                        boolean rm = !Double.isNaN(lastHarv[j]) && (gl - lastHarv[j]) <= RECENTLY_MINED_THRESHOLD;
                        pis[j] = new WorkerSimulation.PatchInfo(cen[j], false, wDock, hr, cl, tw, rm);
                    }

                    WS ws = curr.get(wt);
                    var emDec = WorkerSimulation.evaluateArrival(new Point2d(ws.x, ws.y), pi, pis);
                    boolean emLeft = emDec.leave();
                    int occ = pis[pi].workersAtDock();
                    double mlr = pis[pi].harvesterLr();
                    if (Double.isNaN(mlr)) mlr = 45;
                    total++;

                    if (occ >= 2) {
                        if (sc2Left && emLeft) {
                            twoLeaveAgree++;
                            int em = emDec.targetPatchIndex();
                            if (t2i.getOrDefault(newTgt, -1) == em) twoPickAgree++;
                            else twoPickDisagree++;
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
                    } else if (mlr == 25) { oneAt25++;
                    } else if (mlr <= 24) {
                        if (sc2Left == emLeft) oneStayAgree++;
                        else { oneStayDisagree++; exc.add(String.format("lo %s L%d lr=%.0f SC2=%s EM=%s", name, gl, mlr, sc2Left?"L":"S", emLeft?"L":"S")); }
                    } else {
                        if (sc2Left && emLeft) {
                            oneLeaveAgree++;
                            if (newTgt != null && emDec.targetPatchIndex() >= 0) {
                                if (t2i.getOrDefault(newTgt, -1) == emDec.targetPatchIndex()) pickAgree++;
                                else pickDisagree++;
                            }
                        } else if (sc2Left) { oneLeaveDisagree++; exc.add(String.format("hi %s L%d lr=%.0f SC2=leave EM=stay", name, gl, mlr)); }
                        else if (!emLeft) oneStayHiAgree++;
                        else { oneStayHiDisagree++; exc.add(String.format("hi %s L%d lr=%.0f SC2=stay EM=leave", name, gl, mlr)); }

                    }
                }
                prev = curr;
            }
        }

        System.out.println("=== Arrival Decision Test ===");
        System.out.printf("Total: %d%n", total);
        System.out.printf("1-dock lr<=24: agree=%d disagree=%d%n", oneStayAgree, oneStayDisagree);
        System.out.printf("1-dock lr>=26: leave-agree=%d leave-disagree=%d%n", oneLeaveAgree, oneLeaveDisagree);
        System.out.printf("1-dock lr>=26: stay-agree=%d stay-disagree=%d%n", oneStayHiAgree, oneStayHiDisagree);
        System.out.printf("1-dock lr==25: %d%n", oneAt25);
        System.out.printf("2+dock: leave-agree=%d leave-disagree=%d stay-agree=%d stay-disagree=%d%n",
                twoLeaveAgree, twoLeaveDisagree, twoStayAgree, twoStayDisagree);
        System.out.printf("2+dock pick: agree=%d disagree=%d%n", twoPickAgree, twoPickDisagree);
        System.out.printf("Pick: agree=%d disagree=%d%n", pickAgree, pickDisagree);
        if (!exc.isEmpty()) {
            System.out.printf("%nExceptions (%d):%n", exc.size());
            exc.stream().limit(40).forEach(e -> System.out.println("  " + e));
            if (exc.size() > 40) System.out.println("  ... and " + (exc.size() - 40) + " more");
        }

        // Core invariant: 1-dock lr>=26 SC2=leave → EM=leave
        assertThat(oneLeaveDisagree).as("1-dock lr>=26 SC2=leave EM=stay (acceptable-patch edge cases)").isLessThanOrEqualTo(2);

        // SC2 stays when no acceptable patch; EM's claim detection has edge cases
        assertThat(oneStayHiDisagree).as("1-dock lr>=26 SC2=stay EM=leave (claim detection edge)").isLessThanOrEqualTo(22);

        // lr<=24: SC2 "3-against-none" leaves the EM doesn't model (deferred)
        assertThat(oneStayDisagree).as("1-dock lr<=24 disagree (3-against-none)").isLessThanOrEqualTo(11);

        // 2+ dock: same-loop pair exceptions only
        assertThat(twoLeaveDisagree).as("2+dock SC2=leave EM=stay").isZero();
        assertThat(twoStayDisagree).as("2+dock SC2=stay EM=leave (same-loop pair exceptions)").isLessThanOrEqualTo(3);

        // A claimed or busy patch is only chosen when no acceptable one exists
        assertThat(unacceptablePicks).as("2+dock picks of an unacceptable patch").isEmpty();
        assertThat(forcedLeaves).as("2+dock leaves with no acceptable patch").isGreaterThanOrEqualTo(15);
        assertThat(forcedNotFewest).as("forced leaves where SC2 or the EM skipped the fewest-worker patch").isEmpty();
        // 117 of 193 today (50 before claims were respected, #895); raise it when the pick order improves
        assertThat(twoPickAgree).as("2+dock picks that match SC2").isGreaterThanOrEqualTo(117);

        // Volume checks
        assertThat(twoLeaveAgree).as("2+dock agreed leaves").isGreaterThan(180);
        assertThat(oneLeaveAgree).as("1-dock agreed leaves").isGreaterThan(2700);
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
