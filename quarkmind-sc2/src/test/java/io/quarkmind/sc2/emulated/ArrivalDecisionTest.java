package io.quarkmind.sc2.emulated;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkmind.domain.Point2d;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Replays every SC2 arrival at an occupied dock through the EM's decision code
 * and compares with SC2's outcome. #849.
 *
 * <p>Reads all order-tag recordings in {@code src/test/resources/profiler/},
 * identifies each arrival (first loop within 0.375u of the 2×1 footprint),
 * reconstructs the dock state, and calls
 * {@link WorkerSimulation#evaluateArrival}.
 */
class ArrivalDecisionTest {

    private static final Path PROFILER_DIR = Path.of("src/test/resources/profiler");
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final float ARRIVAL_RADIUS = 0.375f;
    private static final float PATCH_HW = 1.0f;
    private static final float PATCH_HH = 0.5f;

    // Recordings to skip entirely (MOVE order contaminates later decisions)
    private static final Set<String> SKIP_RECORDINGS = Set.of(
            "arrive-unq-p0-run1.json"
    );

    // Recordings where only the first trial is clean
    private static final Set<String> FIRST_TRIAL_ONLY = Set.of(
            "timed-unq-a-run1.json"
    );

    record Arrival(
            String recording,
            int loop,
            long workerTag,
            long patchTag,
            float workerX, float workerY,
            boolean left,
            Long newTargetTag,
            int occupantsAtDock,
            double minerLoopsRemaining,
            boolean allSameLoop
    ) {}

    @Test
    void emDecisionMatchesSC2Arrivals() throws IOException {
        List<Arrival> allArrivals = new ArrayList<>();

        try (Stream<Path> files = Files.list(PROFILER_DIR)) {
            files.filter(p -> p.toString().endsWith(".json"))
                    .filter(p -> !SKIP_RECORDINGS.contains(p.getFileName().toString()))
                    .sorted()
                    .forEach(path -> {
                        try {
                            allArrivals.addAll(findArrivals(path));
                        } catch (IOException e) {
                            throw new RuntimeException(e);
                        }
                    });
        }

        assertThat(allArrivals).as("should find arrivals across recordings").isNotEmpty();

        // Build patch index per recording for the EM evaluation
        Map<String, RecordingContext> contexts = new HashMap<>();
        try (Stream<Path> files = Files.list(PROFILER_DIR)) {
            files.filter(p -> p.toString().endsWith(".json"))
                    .filter(p -> !SKIP_RECORDINGS.contains(p.getFileName().toString()))
                    .sorted()
                    .forEach(path -> {
                        try {
                            RecordingContext ctx = buildContext(path);
                            if (ctx != null) {
                                contexts.put(path.getFileName().toString(), ctx);
                            }
                        } catch (IOException e) {
                            throw new RuntimeException(e);
                        }
                    });
        }

        int oneOccStayAgree = 0, oneOccStayDisagree = 0;
        int oneOccLeaveAgree = 0, oneOccLeaveDisagree = 0;
        int oneOccAt25 = 0;
        int twoOccLeaveAgree = 0, twoOccLeaveDisagree = 0;
        int twoOccStayAgree = 0, twoOccStayDisagree = 0;
        int pickAgree = 0, pickDisagree = 0;
        List<String> exceptions = new ArrayList<>();

        for (Arrival arr : allArrivals) {
            RecordingContext ctx = contexts.get(arr.recording);
            if (ctx == null) continue;

            int patchIdx = ctx.tagToIndex.getOrDefault(arr.patchTag, -1);
            if (patchIdx < 0) continue;

            WorkerSimulation.ArrivalDecision emDecision =
                    WorkerSimulation.evaluateArrival(
                            new Point2d(arr.workerX, arr.workerY),
                            patchIdx,
                            arr.occupantsAtDock,
                            arr.minerLoopsRemaining,
                            ctx.patchCentres,
                            ctx.dockPositions,
                            ctx.depleted);

            boolean sc2Left = arr.left;
            boolean emLeft = emDecision.leave();

            if (arr.occupantsAtDock >= 2) {
                // 2+ at dock: SC2 always leaves (189 of 191); EM currently uses 25-loop gate
                if (sc2Left && emLeft) twoOccLeaveAgree++;
                else if (sc2Left && !emLeft) {
                    twoOccLeaveDisagree++;
                    exceptions.add(String.format("2+dock DISAGREE %s loop %d: SC2=leave EM=stay (miner lr=%.0f)",
                            arr.recording, arr.loop, arr.minerLoopsRemaining));
                }
                else if (!sc2Left && !emLeft) twoOccStayAgree++;
                else {
                    twoOccStayDisagree++;
                    exceptions.add(String.format("2+dock DISAGREE %s loop %d: SC2=stay EM=leave",
                            arr.recording, arr.loop));
                }
            } else {
                // 1 at dock
                double lr = arr.minerLoopsRemaining;
                if (lr == 25) {
                    oneOccAt25++;
                } else if (lr <= 24) {
                    if (!sc2Left && !emLeft) oneOccStayAgree++;
                    else {
                        oneOccStayDisagree++;
                        exceptions.add(String.format("1-dock DISAGREE %s loop %d: lr=%.0f SC2=%s EM=%s",
                                arr.recording, arr.loop, lr,
                                sc2Left ? "leave" : "stay", emLeft ? "leave" : "stay"));
                    }
                } else {
                    // lr >= 26
                    if (sc2Left && emLeft) {
                        oneOccLeaveAgree++;
                        // Also check patch pick
                        if (arr.newTargetTag != null && emDecision.targetPatchIndex() >= 0) {
                            int sc2TargetIdx = ctx.tagToIndex.getOrDefault(arr.newTargetTag, -1);
                            if (sc2TargetIdx == emDecision.targetPatchIndex()) {
                                pickAgree++;
                            } else {
                                pickDisagree++;
                            }
                        }
                    } else if (sc2Left && !emLeft) {
                        oneOccLeaveDisagree++;
                        exceptions.add(String.format("1-dock DISAGREE %s loop %d: lr=%.0f SC2=leave EM=stay",
                                arr.recording, arr.loop, lr));
                    } else if (!sc2Left && !emLeft) {
                        // SC2 stays at >=26 — means no acceptable patch
                        oneOccStayAgree++;
                    } else {
                        oneOccStayDisagree++;
                        exceptions.add(String.format("1-dock DISAGREE %s loop %d: lr=%.0f SC2=stay EM=leave",
                                arr.recording, arr.loop, lr));
                    }
                }
            }
        }

        // Print summary
        System.out.println("=== Arrival Decision Test Summary ===");
        System.out.println("Total arrivals at occupied docks: " + allArrivals.size());
        System.out.println();
        System.out.println("1 at dock, lr <= 24: SC2=stay EM=stay (agree): " + oneOccStayAgree);
        System.out.println("1 at dock, lr <= 24: disagree: " + oneOccStayDisagree);
        System.out.println("1 at dock, lr >= 26: SC2=leave EM=leave (agree): " + oneOccLeaveAgree);
        System.out.println("1 at dock, lr >= 26: SC2=leave EM=stay: " + oneOccLeaveDisagree);
        int oneOccStayAtHighLr = 0;
        for (String e : exceptions) {
            if (e.contains("1-dock") && e.contains("SC2=stay EM=leave")) oneOccStayAtHighLr++;
        }
        System.out.println("1 at dock, lr >= 26: SC2=stay EM=leave (no acceptable patch in SC2): " + oneOccStayAtHighLr);
        System.out.println("1 at dock, lr == 25: skipped (unit-list dependent): " + oneOccAt25);
        System.out.println("2+ at dock: SC2=leave EM=leave (agree): " + twoOccLeaveAgree);
        System.out.println("2+ at dock: SC2=leave EM=stay: " + twoOccLeaveDisagree);
        System.out.println("2+ at dock: SC2=stay EM=stay: " + twoOccStayAgree);
        System.out.println("2+ at dock: SC2=stay EM=leave: " + twoOccStayDisagree);
        System.out.println("Patch pick (1-dock agreed leaves): agree=" + pickAgree + " disagree=" + pickDisagree);
        System.out.println();
        if (!exceptions.isEmpty()) {
            System.out.println("Exceptions (" + exceptions.size() + "):");
            exceptions.stream().limit(30).forEach(e -> System.out.println("  " + e));
            if (exceptions.size() > 30) System.out.println("  ... and " + (exceptions.size() - 30) + " more");
        }

        // 1 at dock, lr >= 26: SC2=leave EM=leave — the core rule, no exceptions
        assertThat(oneOccLeaveDisagree)
                .as("1-dock lr>=26: SC2 leaves and EM should too")
                .isZero();

        // 1 at dock, lr <= 24: SC2 stays. EM stays at 1-occupant.
        // Known gaps: "3-against-none" leaves (10 in old + controlled recordings),
        // and timed-chain arrivals where the third worker's patch has 3 and another has 0.
        // These are SC2=leave EM=stay — the EM doesn't model the 3-against-none rule.
        assertThat(oneOccStayDisagree)
                .as("1-dock lr<=24 disagree — SC2 '3-against-none' leaves the EM doesn't model")
                .isLessThanOrEqualTo(70);

        // 2+ at dock: EM currently only applies 25-loop gate (doesn't skip threshold at 2+).
        // SC2 always leaves at 2+. When miner lr>=25, both agree (leave).
        // When miner lr<25, SC2 leaves but EM stays — that's the gap #848 measured.
        assertThat(twoOccLeaveAgree)
                .as("2+ dock agree-leave count")
                .isGreaterThan(100);
    }

    private List<Arrival> findArrivals(Path path) throws IOException {
        JsonNode root = MAPPER.readTree(path.toFile());
        String name = path.getFileName().toString();
        boolean firstTrialOnly = FIRST_TRIAL_ONLY.contains(name);

        JsonNode patchPosNode = root.get("patchPositions");
        if (patchPosNode == null || patchPosNode.isEmpty()) return List.of();

        JsonNode obsNode = root.get("observations");
        if (obsNode == null || obsNode.isEmpty()) return List.of();

        // Check for order tags
        boolean hasOrders = false;
        for (int i = 0; i < Math.min(200, obsNode.size()); i++) {
            if (obsNode.get(i).has("orderTargetTag")) { hasOrders = true; break; }
        }
        if (!hasOrders) return List.of();

        // Parse patch positions
        Map<Long, float[]> patchPositions = new HashMap<>();
        patchPosNode.fields().forEachRemaining(entry -> {
            long tag = Long.parseLong(entry.getKey());
            float x = (float) entry.getValue().get(0).asDouble();
            float y = (float) entry.getValue().get(1).asDouble();
            patchPositions.put(tag, new float[]{x, y});
        });

        // Group observations by loop
        Map<Integer, List<JsonNode>> byLoop = new TreeMap<>();
        for (JsonNode obs : obsNode) {
            int gl = obs.get("gameLoop").asInt();
            byLoop.computeIfAbsent(gl, k -> new ArrayList<>()).add(obs);
        }

        List<Integer> sortedLoops = new ArrayList<>(byLoop.keySet());

        // Track per-worker state: target, at_dock, carrying
        Map<Long, WorkerState> prevState = new HashMap<>();
        List<Arrival> results = new ArrayList<>();

        // For first-trial-only recordings, track when a MOVE happens
        boolean moveIssued = false;

        for (int li = 0; li < sortedLoops.size(); li++) {
            int gl = sortedLoops.get(li);
            List<JsonNode> obsList = byLoop.get(gl);

            Map<Long, WorkerState> currState = new HashMap<>();
            for (JsonNode obs : obsList) {
                long wtag = obs.get("tag").asLong();
                Long target = obs.has("orderTargetTag") && !obs.get("orderTargetTag").isNull()
                        ? obs.get("orderTargetTag").asLong() : null;
                boolean carrying = obs.get("carrying").asBoolean();
                float x = (float) obs.get("x").asDouble();
                float y = (float) obs.get("y").asDouble();
                String ability = obs.has("orderAbility") ? obs.get("orderAbility").asText() : "";

                boolean atDock = false;
                if (target != null && patchPositions.containsKey(target) && !carrying) {
                    float[] pp = patchPositions.get(target);
                    atDock = withinMinkowski(x, y, pp[0], pp[1]);
                }

                // Detect MOVE orders for first-trial-only filtering
                if (firstTrialOnly && "MOVE".equals(ability)) {
                    moveIssued = true;
                }

                currState.put(wtag, new WorkerState(target, atDock, carrying, x, y));
            }

            if (firstTrialOnly && moveIssued) {
                prevState = currState;
                continue;
            }

            // Detect arrivals
            List<long[]> newArrivals = new ArrayList<>(); // [workerTag, patchTag]
            for (var entry : currState.entrySet()) {
                long wtag = entry.getKey();
                WorkerState c = entry.getValue();
                if (!c.atDock) continue;
                WorkerState p = prevState.get(wtag);
                boolean isNew = false;
                if (p == null) isNew = true;
                else if (!Objects.equals(p.target, c.target)) isNew = true;
                else if (!p.atDock) isNew = true;
                if (isNew) newArrivals.add(new long[]{wtag, c.target});
            }

            // For each arrival, count occupants and determine outcome
            for (long[] arr : newArrivals) {
                long wtag = arr[0];
                long ptag = arr[1];

                List<Long> atDockOthers = new ArrayList<>();
                for (var entry : currState.entrySet()) {
                    long wtag2 = entry.getKey();
                    if (wtag2 == wtag) continue;
                    WorkerState c2 = entry.getValue();
                    if (!Objects.equals(c2.target, ptag) || !c2.atDock || c2.carrying) continue;
                    atDockOthers.add(wtag2);
                }

                if (atDockOthers.isEmpty()) continue; // unoccupied dock

                // Determine if SC2 retargeted within 3 loops
                boolean left = false;
                Long newTarget = null;
                for (int fi = li + 1; fi < Math.min(li + 4, sortedLoops.size()); fi++) {
                    List<JsonNode> futureObs = byLoop.get(sortedLoops.get(fi));
                    if (futureObs == null) continue;
                    for (JsonNode fo : futureObs) {
                        if (fo.get("tag").asLong() == wtag) {
                            Long ft = fo.has("orderTargetTag") && !fo.get("orderTargetTag").isNull()
                                    ? fo.get("orderTargetTag").asLong() : null;
                            if (ft != null && ft != ptag) {
                                left = true;
                                newTarget = ft;
                            }
                            break;
                        }
                    }
                    if (left) break;
                }

                // Find miner's loops remaining (earliest non-same-loop occupant)
                double minerLr = Double.NaN;
                boolean allSameLoop = true;
                for (long occTag : atDockOthers) {
                    WorkerState prev = prevState.get(occTag);
                    boolean wasBefore = prev != null && prev.atDock
                            && Objects.equals(prev.target, ptag) && !prev.carrying;
                    if (wasBefore) {
                        allSameLoop = false;
                        // Find carry loop
                        for (int fi = li; fi < Math.min(li + 100, sortedLoops.size()); fi++) {
                            List<JsonNode> futureObs = byLoop.get(sortedLoops.get(fi));
                            if (futureObs == null) continue;
                            for (JsonNode fo : futureObs) {
                                if (fo.get("tag").asLong() == occTag && fo.get("carrying").asBoolean()) {
                                    double lr = sortedLoops.get(fi) - gl;
                                    if (Double.isNaN(minerLr) || lr < minerLr) minerLr = lr;
                                    break;
                                }
                            }
                            if (!Double.isNaN(minerLr)) break;
                        }
                    }
                }

                if (Double.isNaN(minerLr)) minerLr = 45; // same-loop arrivals — use a default

                WorkerState ws = currState.get(wtag);
                results.add(new Arrival(name, gl, wtag, ptag,
                        ws.x, ws.y, left, newTarget,
                        atDockOthers.size(), minerLr, allSameLoop));
            }

            prevState = currState;
        }

        return results;
    }

    private RecordingContext buildContext(Path path) throws IOException {
        JsonNode root = MAPPER.readTree(path.toFile());
        JsonNode patchPosNode = root.get("patchPositions");
        if (patchPosNode == null || patchPosNode.isEmpty()) return null;

        JsonNode thPosNode = root.get("thPosition");
        if (thPosNode == null) return null;

        Point2d basePos = new Point2d(
                (float) thPosNode.get(0).asDouble(),
                (float) thPosNode.get(1).asDouble());

        Map<Long, Integer> tagToIndex = new HashMap<>();
        List<Long> tags = new ArrayList<>();
        patchPosNode.fieldNames().forEachRemaining(k -> tags.add(Long.parseLong(k)));
        Collections.sort(tags);

        Point2d[] centres = new Point2d[tags.size()];
        Point2d[] docks = new Point2d[tags.size()];
        boolean[] depleted = new boolean[tags.size()];

        for (int i = 0; i < tags.size(); i++) {
            long tag = tags.get(i);
            tagToIndex.put(tag, i);
            JsonNode pos = patchPosNode.get(String.valueOf(tag));
            float px = (float) pos.get(0).asDouble();
            float py = (float) pos.get(1).asDouble();
            centres[i] = new Point2d(px, py);
            docks[i] = WorkerSimulation.rectEdgePoint(
                    centres[i], basePos,
                    WorkerSimulation.PATCH_HW, WorkerSimulation.PATCH_HH,
                    WorkerSimulation.WORKER_DOCK_RADIUS);
            depleted[i] = false;
        }

        return new RecordingContext(path.getFileName().toString(), tagToIndex, centres, docks, depleted, basePos);
    }

    private static boolean withinMinkowski(float wx, float wy, float px, float py) {
        float dx = Math.abs(wx - px);
        float dy = Math.abs(wy - py);
        if (dx <= PATCH_HW && dy <= PATCH_HH + ARRIVAL_RADIUS) return true;
        if (dy <= PATCH_HH && dx <= PATCH_HW + ARRIVAL_RADIUS) return true;
        if (dx <= PATCH_HW + ARRIVAL_RADIUS && dy <= PATCH_HH + ARRIVAL_RADIUS) {
            float cdx = dx - PATCH_HW;
            float cdy = dy - PATCH_HH;
            return cdx * cdx + cdy * cdy <= ARRIVAL_RADIUS * ARRIVAL_RADIUS;
        }
        return false;
    }

    record WorkerState(Long target, boolean atDock, boolean carrying, float x, float y) {}

    record RecordingContext(
            String name,
            Map<Long, Integer> tagToIndex,
            Point2d[] patchCentres,
            Point2d[] dockPositions,
            boolean[] depleted,
            Point2d basePos
    ) {}
}
