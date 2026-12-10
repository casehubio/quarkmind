package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.*;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.*;

@Tag("diagnostic")
class NavMeshDistanceTest {

    @Test
    void interPatchWalkingDistances_torchesAIE() {
        var cachedTerrain = io.quarkmind.sc2.replay.MapTerrainCache.loadFromClasspath("terrain/Torches AIE.pathgrid");
        if (cachedTerrain.isEmpty()) { System.out.println("SKIP — TorchesAIE pathgrid not available"); return; }
        TerrainGrid terrain = cachedTerrain.get();

        Point2d torchesBase = new Point2d(124.5f, 159.5f);

        String[] names = {"p0", "p1", "p2", "p3", "p4", "p5", "p6", "p7"};
        Point2d[] positions = {
            new Point2d(125.0f, 165.5f),
            new Point2d(131.0f, 159.5f),
            new Point2d(131.0f, 161.5f),
            new Point2d(126.0f, 166.5f),
            new Point2d(130.0f, 164.5f),
            new Point2d(129.0f, 165.5f),
            new Point2d(132.0f, 160.5f),
            new Point2d(131.0f, 163.5f),
        };

        float PATCH_HW = 1.0f, PATCH_HH = 0.5f;
        List<NavMeshBuilder.RectHole> holes = new ArrayList<>();
        for (Point2d p : positions) {
            holes.add(new NavMeshBuilder.RectHole(p.x(), p.y(), PATCH_HW, PATCH_HH));
        }
        holes.add(new NavMeshBuilder.RectHole(torchesBase.x(), torchesBase.y(), 2.5f, 2.5f));

        NavMesh navMesh = NavMeshBuilder.build(terrain, holes);
        NavMeshPathfinder pathfinder = new NavMeshPathfinder(navMesh, terrain);

        float cx = 0, cy = 0;
        for (Point2d p : positions) { cx += p.x(); cy += p.y(); }
        cx /= positions.length; cy /= positions.length;

        double dirX = cx - torchesBase.x(), dirY = cy - torchesBase.y();
        double dirLen = Math.sqrt(dirX * dirX + dirY * dirY);
        double NEXUS_HW = 2.5, NEXUS_HH = 2.5, WORKER_R = 0.374;
        double t = Math.min(NEXUS_HW / Math.abs(dirX), NEXUS_HH / Math.abs(dirY));
        float rallyX = (float)(torchesBase.x() + t * dirX + WORKER_R * dirX / dirLen);
        float rallyY = (float)(torchesBase.y() + t * dirY + WORKER_R * dirY / dirLen);
        Point2d rally = new Point2d(rallyX, rallyY);

        float DOCK_R = 0.375f;
        Point2d[] dockPoints = new Point2d[8];
        for (int i = 0; i < 8; i++) {
            dockPoints[i] = WorkerSimulation.rectEdgePoint(positions[i], torchesBase, PATCH_HW, PATCH_HH, DOCK_R);
        }

        System.out.println("=== NavMesh Walking Distances — TorchesAIE Bottom Base ===");
        System.out.println("    (mineral patches + Nexus as geometric holes)\n");
        System.out.printf("Rally position: (%.2f, %.2f)%n", rallyX, rallyY);
        System.out.printf("Base position:  (%.2f, %.2f)%n%n", torchesBase.x(), torchesBase.y());

        System.out.println("--- Patch dock points (edge toward base + worker radius) ---");
        for (int i = 0; i < 8; i++) {
            System.out.printf("  %s center=(%.1f,%.1f) dock=(%.2f,%.2f)%n",
                names[i], positions[i].x(), positions[i].y(), dockPoints[i].x(), dockPoints[i].y());
        }

        System.out.println("\n--- Rally → dock walking distances ---");
        record PatchDist(String name, double walkDist, double straightDist) {}
        List<PatchDist> rallyDists = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            double walkDist = pathDistance(pathfinder, rally, dockPoints[i]);
            double straightDist = rally.distanceTo(dockPoints[i]);
            rallyDists.add(new PatchDist(names[i], walkDist, straightDist));
        }
        rallyDists.sort(Comparator.comparingDouble(PatchDist::walkDist));
        for (int r = 0; r < rallyDists.size(); r++) {
            var pd = rallyDists.get(r);
            System.out.printf("  rank %d: %s  walk=%.3f  straight=%.3f  ratio=%.3f%n",
                r, pd.name(), pd.walkDist(), pd.straightDist(), pd.walkDist() / pd.straightDist());
        }

        System.out.println("\n--- Inter-patch walking distances (dock-to-dock, matrix) ---");
        double[][] walkMatrix = new double[8][8];
        System.out.printf("%4s", "");
        for (String n : names) System.out.printf("  %6s", n);
        System.out.println();

        for (int i = 0; i < 8; i++) {
            System.out.printf("%4s", names[i]);
            for (int j = 0; j < 8; j++) {
                if (i == j) { walkMatrix[i][j] = 0; System.out.printf("  %6s", "-"); continue; }
                walkMatrix[i][j] = pathDistance(pathfinder, dockPoints[i], dockPoints[j]);
                System.out.printf("  %6.2f", walkMatrix[i][j]);
            }
            System.out.println();
        }

        System.out.println("\n--- Redistribution order prediction (nearest by walk distance) ---");
        System.out.println("SC2 observed:");
        System.out.println("  From p0: p3, p5, p4, p7, p2, p1 (never p6)");
        System.out.println("  From p7: p2, p4, p5, p1, p3, p0 (never p6)\n");

        for (int src = 0; src < 8; src++) {
            List<PatchDist> neighbors = new ArrayList<>();
            for (int dst = 0; dst < 8; dst++) {
                if (dst == src) continue;
                neighbors.add(new PatchDist(names[dst], walkMatrix[src][dst], positions[src].distanceTo(positions[dst])));
            }
            neighbors.sort(Comparator.comparingDouble(PatchDist::walkDist));
            StringBuilder sb = new StringBuilder();
            sb.append(String.format("  From %s: ", names[src]));
            for (var pd : neighbors) {
                sb.append(String.format("%s(%.2f) ", pd.name(), pd.walkDist()));
            }
            System.out.println(sb);
        }
    }

    private double pathDistance(NavMeshPathfinder pathfinder, Point2d from, Point2d to) {
        List<Point2d> path = pathfinder.findPath(from, to);
        if (path.isEmpty()) return Double.MAX_VALUE;
        double dist = from.distanceTo(path.get(0));
        for (int i = 1; i < path.size(); i++) {
            dist += path.get(i - 1).distanceTo(path.get(i));
        }
        return dist;
    }
}
