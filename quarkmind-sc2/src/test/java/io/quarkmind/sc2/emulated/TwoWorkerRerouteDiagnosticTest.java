package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.NavMesh;
import io.quarkmind.domain.NavMeshBuilder;
import io.quarkmind.domain.NavMeshPathfinder;
import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.Resource;
import io.quarkmind.domain.SC2Data;
import io.quarkmind.domain.TerrainGrid;
import io.quarkmind.sc2.replay.MapTerrainCache;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 2-worker contention trace on TorchesAIE bottom base.
 * Tests reroute mechanism: when two workers share a home patch, does the
 * arriving worker reroute to the correct alternative patch?
 *
 * Per-loop (x,y) traces for each worker separately — no aggregates.
 * Refs #840.
 */
@Tag("diagnostic")
class TwoWorkerRerouteDiagnosticTest {

    private static final Point2d BOTTOM_BASE = new Point2d(124.5f, 159.5f);

    // Patches from SC2 profiler data — bottom base TorchesAIE
    // HOME: nearest to TH (d=6.02)
    // ALT: second-nearest (d=7.16) — where SC2 workers reroute to
    private static final Point2d HOME_PATCH_POS = new Point2d(125.0f, 165.5f);
    private static final Point2d ALT_PATCH_POS  = new Point2d(126.0f, 166.5f);

    record LoopEntry(double gameLoop, String tag, double x, double y, double speed,
                     WorkerTask task, double targetX, double targetY) {}

    // All 8 bottom-base mineral patches — registered as obstacles for NavMesh routing
    private static final Point2d[] ALL_PATCHES = {
        new Point2d(125.0f, 165.5f),  // p0 HOME (d=6.02)
        new Point2d(126.0f, 166.5f),  // p1 ALT  (d=7.16)
        new Point2d(129.0f, 165.5f),  // p2
        new Point2d(130.0f, 164.5f),  // p3
        new Point2d(131.0f, 161.5f),  // p4
        new Point2d(131.0f, 163.5f),  // p5
        new Point2d(132.0f, 160.5f),  // p6
        new Point2d(131.0f, 159.5f),  // p7
    };

    @Test
    void twoWorkers_homeAndAlternative_perLoopTrace() {
        var terrainOpt = MapTerrainCache.loadFromClasspath("terrain/Torches AIE.pathgrid");
        assertThat(terrainOpt).as("TorchesAIE pathgrid required").isPresent();
        TerrainGrid terrain = terrainOpt.get();

        // Mark ALL 8 mineral patches as obstacles so NavMesh routes around them
        for (Point2d p : ALL_PATCHES) {
            terrain.markCircularObstacle(p.x(), p.y(), SimulatedWorker.MINERAL_PATCH_OBSTACLE_RADIUS);
        }

        NavMesh navMesh = NavMeshBuilder.build(terrain);
        NavMeshPathfinder pathfinder = new NavMeshPathfinder(navMesh, terrain);

        // Only 2 patches are mineable — workers mine from HOME and ALT only
        List<Resource> patches = List.of(
                new Resource("p-home", HOME_PATCH_POS, 1500, false),
                new Resource("p-alt", ALT_PATCH_POS, 750, false));

        var sim = new WorkerSimulation(terrain);
        sim.setPathfinder(pathfinder);
        sim.onTownHallCompleted("nexus", BOTTOM_BASE, patches);

        // 4 workers on 2 patches: balanced assigns 1 per patch, 2 more via weighted.
        // HOME gets 3 (nearest), ALT gets 1. countHomeWorkers(HOME) = 2 >= REROUTE_MIN_COWORKERS(2).
        sim.onInitialWorkers(List.of("w-1", "w-2", "w-3", "w-4"), BOTTOM_BASE, "nexus");

        System.out.println("=== 3-Worker/2-Patch Reroute Diagnostic (Refs #840) ===");
        System.out.printf("TH:   (%.1f, %.1f)%n", BOTTOM_BASE.x(), BOTTOM_BASE.y());
        System.out.printf("HOME: (%.1f, %.1f) d=%.2f%n", HOME_PATCH_POS.x(), HOME_PATCH_POS.y(),
                          BOTTOM_BASE.distanceTo(HOME_PATCH_POS));
        System.out.printf("ALT:  (%.1f, %.1f) d=%.2f%n", ALT_PATCH_POS.x(), ALT_PATCH_POS.y(),
                          BOTTOM_BASE.distanceTo(ALT_PATCH_POS));
        for (String tag : List.of("w-1", "w-2", "w-3", "w-4")) {
            var w = sim.worker(tag);
            System.out.printf("%s home: %s  assigned: %s  spawn: (%.3f, %.3f)%n",
                              tag,
                              w.assignedPatch != null ? w.assignedPatch.position : "null",
                              w.assignedPatch != null ? w.assignedPatch.position : "null",
                              w.position.x(), w.position.y());
        }

        // Per-loop trace
        Map<String, List<LoopEntry>> traces = new LinkedHashMap<>();
        traces.put("w-1", new ArrayList<>());
        traces.put("w-2", new ArrayList<>());
        traces.put("w-3", new ArrayList<>());
        traces.put("w-4", new ArrayList<>());

        sim.setPerLoopCallback((gameLoop, tag, pos, speed, task, target) -> {
            List<LoopEntry> list = traces.get(tag);
            if (list != null) {
                list.add(new LoopEntry(gameLoop, tag, pos.x(), pos.y(), speed,
                                       task, target != null ? target.x() : 0,
                                       target != null ? target.y() : 0));
            }
        });

        // Run enough ticks for 3+ complete cycles (each ~105 loops = ~5 ticks)
        int ticks = 40;
        for (int t = 0; t < ticks; t++) {
            sim.tick(t * (double) SC2Data.LOOPS_PER_TICK);
        }

        System.out.printf("%nTotal reroutes: %d%n%n", sim.rerouteCount);

        // Print per-worker traces with reroute detection
        for (var entry : traces.entrySet()) {
            printWorkerTrace(entry.getKey(), entry.getValue());
        }

        // Verify at least one reroute occurred
        assertThat(sim.rerouteCount).as("At least one reroute should occur with 2 workers on 1 home patch")
                                     .isGreaterThan(0);
    }

    private void printWorkerTrace(String tag, List<LoopEntry> trace) {
        System.out.printf("=== %s per-loop trace ===%n", tag);
        System.out.printf("%-6s | %-22s | %-6s | %-12s | %-22s | %-8s | %-8s%n",
                          "Loop", "(x, y)", "Speed", "Task", "Target", "d_home", "d_alt");
        System.out.println("-".repeat(100));

        WorkerTask prevTask = null;
        double prevX = 0, prevY = 0;
        boolean prevMoving = false;
        int tripCount = 0;

        for (int i = 0; i < trace.size(); i++) {
            LoopEntry e = trace.get(i);
            double dHome = Math.sqrt(Math.pow(e.x - HOME_PATCH_POS.x(), 2) + Math.pow(e.y - HOME_PATCH_POS.y(), 2));
            double dAlt  = Math.sqrt(Math.pow(e.x - ALT_PATCH_POS.x(), 2) + Math.pow(e.y - ALT_PATCH_POS.y(), 2));
            boolean moving = i > 0 && (Math.abs(e.x - prevX) > 0.001 || Math.abs(e.y - prevY) > 0.001);
            boolean taskChanged = prevTask != null && e.task != prevTask;
            boolean startedMoving = moving && !prevMoving;
            boolean stoppedMoving = !moving && prevMoving;

            // Print: transitions, every 10th loop while moving, start/stop of movement
            if (taskChanged || startedMoving || stoppedMoving || i == 0
                || i == trace.size() - 1 || (moving && i % 10 == 0)) {
                String marker = "";
                if (taskChanged) {
                    marker = " <<< " + prevTask + " -> " + e.task;
                    if (e.task == WorkerTask.RETURNING_MINERALS) {
                        tripCount++;
                        marker += " (trip " + tripCount + ")";
                    }
                }
                if (stoppedMoving && e.task == WorkerTask.MINING_MINERALS) {
                    marker += " ARRIVED d_home=" + String.format("%.3f", dHome)
                              + " d_alt=" + String.format("%.3f", dAlt);
                }
                System.out.printf("%-6.0f | (%8.3f, %8.3f) | %5.3f | %-12s | (%8.3f, %8.3f) | %7.3f | %7.3f%s%n",
                                  e.gameLoop, e.x, e.y, e.speed, e.task,
                                  e.targetX, e.targetY, dHome, dAlt, marker);
            }

            prevTask = e.task;
            prevX = e.x;
            prevY = e.y;
            prevMoving = moving;
        }
        System.out.println();
    }
}
