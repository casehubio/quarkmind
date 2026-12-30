package io.quarkmind.sc2.emulated;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkmind.domain.Point2d;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Diagnostic: compare emulator 24-worker mining positions against an SC2 recording (#857, task 8b).
 *
 * <p>Loads a seed-1 recording with per-worker XY from loop 110 (gather start) and rawOrder
 * per loop. Sets up WorkerSimulation with 24 workers at the rally position, all dispatched
 * to the nearest patch. Uses SC2's recorded worker order per loop. Reports position divergence.
 *
 * <p>The recording is {@code profiler/noenemy/clean-24w-early-seed1-top-a-run1.json}. Run with {@code -Pdiagnostic}.
 */
@Tag("diagnostic")
class EarlyMiningComparisonTest {

    private static final String RECORDING_PATH =
            "src/test/resources/profiler/noenemy/clean-24w-early-seed1-top-a-run1.json";

    @Test
    void compareWorkerPositionsForFirst100Loops() throws Exception {
        Path path = Path.of(RECORDING_PATH);
        if (!path.toFile().exists()) {
            System.out.println("Recording not found at " + path.toAbsolutePath() + " — skipping");
            return;
        }

        ObjectMapper om = new ObjectMapper();
        JsonNode root = om.readTree(path.toFile());
        assertTrue(root.path("opponentRemoved").asBoolean(), "needs no-enemy recording");

        float[] rally = {(float) root.path("rallyPosition").get(0).asDouble(),
                         (float) root.path("rallyPosition").get(1).asDouble()};

        Map<Long, int[]> patchPositionsFp = new LinkedHashMap<>();
        root.path("patchPositions").fields().forEachRemaining(e -> {
            long tag = Long.parseLong(e.getKey());
            int xFp = SC2Fixed.fromFloat((float) e.getValue().get(0).asDouble());
            int yFp = SC2Fixed.fromFloat((float) e.getValue().get(1).asDouble());
            patchPositionsFp.put(tag, new int[]{xFp, yFp});
        });

        Map<Integer, Map<Integer, float[]>> sc2Positions = new LinkedHashMap<>();
        for (JsonNode obs : root.path("observations")) {
            int loop = obs.path("gameLoop").asInt();
            int num = (int) ((obs.path("tag").asLong() & 0xFFFFFFFFL) >> 18);
            sc2Positions.computeIfAbsent(loop, k -> new LinkedHashMap<>())
                        .put(num, new float[]{(float) obs.path("x").asDouble(), (float) obs.path("y").asDouble()});
        }

        Map<Integer, List<Integer>> rawWorkerOrder = new LinkedHashMap<>();
        Set<Integer> workerNums = sc2Positions.values().iterator().next().keySet();
        for (JsonNode po : root.path("patchObservations")) {
            int loop = po.path("gameLoop").asInt();
            List<Integer> order = new ArrayList<>();
            for (JsonNode tag : po.path("rawOrder")) {
                int num = (int) ((tag.asLong() & 0xFFFFFFFFL) >> 18);
                if (workerNums.contains(num)) order.add(num);
            }
            if (!order.isEmpty()) rawWorkerOrder.put(loop, order);
        }

        WorkerSimulation sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", TorchesAIE.nexus(false), TorchesAIE.patches(false));
        List<String> tags = workerNums.stream().sorted().map(String::valueOf).collect(Collectors.toList());
        sim.onInitialWorkers(tags, TorchesAIE.nexus(false), "nexus");

        Point2d nexus = TorchesAIE.nexus(false);
        MineralPatch nearestPatch = sim.bases().get(0).patches().get(0);
        double bestDist = Double.MAX_VALUE;
        for (MineralPatch p : sim.bases().get(0).patches()) {
            double dx = p.position.x() - nexus.x();
            double dy = p.position.y() - nexus.y();
            double d = Math.sqrt(dx * dx + dy * dy);
            if (d < bestDist) { bestDist = d; nearestPatch = p; }
        }

        Map<Integer, float[]> loop110 = sc2Positions.get(110);
        int nearestIdx = sim.bases().get(0).patches().indexOf(nearestPatch);
        for (String tag : tags) {
            SimulatedWorker w = sim.worker(tag);
            float[] pos = loop110 != null ? loop110.get(Integer.parseInt(tag)) : null;
            if (pos != null) {
                w.position = new Point2d(pos[0], pos[1]);
            } else {
                w.position = new Point2d(rally[0], rally[1]);
            }
            w.syncFpFromPosition();
            w.resetVelocity();
            w.assignedPatch = nearestPatch;
            sim.setOff(w, nearestIdx);
        }

        int[] loopRef = {0};
        sim.turnOrder = workers -> {
            List<Integer> order = rawWorkerOrder.get(loopRef[0]);
            if (order != null) {
                workers.sort(Comparator.comparingInt(w -> {
                    int idx = order.indexOf(Integer.parseInt(w.tag));
                    return idx >= 0 ? idx : Integer.MAX_VALUE;
                }));
            }
        };

        sim.preparePhysicsTick(110);
        int loops = 0;
        double totalError = 0;
        int totalComparisons = 0;
        int maxErrorLoop = -1;
        double maxError = 0;

        System.out.printf("%-6s | %-12s | %-24s | %-24s | %-8s%n",
                          "Loop", "Worker", "SC2 (x, y)", "EM (x, y)", "Error");
        System.out.println("-".repeat(85));

        for (int l = 110; l <= 500; l++) {
            loopRef[0] = l;
            sim.stepOneLoop(l);
            loops++;

            Map<Integer, float[]> sc2 = sc2Positions.get(l);
            if (sc2 == null) continue;

            double loopMaxError = 0;
            for (Map.Entry<Integer, float[]> entry : sc2.entrySet()) {
                int num = entry.getKey();
                float[] sc2Pos = entry.getValue();
                SimulatedWorker w = sim.worker(String.valueOf(num));
                if (w == null) continue;

                double dx = w.position.x() - sc2Pos[0];
                double dy = w.position.y() - sc2Pos[1];
                double err = Math.sqrt(dx * dx + dy * dy);
                totalError += err;
                totalComparisons++;
                if (err > loopMaxError) loopMaxError = err;
                if (err > maxError) {
                    maxError = err;
                    maxErrorLoop = l;
                }

                if (l == 200 || l == 300 || l == 400 || l == 500) {
                    System.out.printf("%-6d | %-12s | (%9.3f, %9.3f) | (%9.3f, %9.3f) | %8.3f%n",
                                      l, num, sc2Pos[0], sc2Pos[1], w.position.x(), w.position.y(), err);
                }
            }
        }

        System.out.printf("%nSummary: %d loops, %d comparisons%n", loops, totalComparisons);
        System.out.printf("  Mean error: %.4f tiles%n", totalError / totalComparisons);
        System.out.printf("  Max error:  %.4f tiles (loop %d)%n", maxError, maxErrorLoop);
    }
}
