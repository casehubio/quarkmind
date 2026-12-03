package io.quarkmind.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NavMeshPathfinderTest {

    @Test
    void straightLineOnFlatTerrain() {
        TerrainGrid grid = TerrainGrid.flatMap(20, 20);
        NavMesh mesh = NavMeshBuilder.build(grid);
        NavMeshPathfinder pf = new NavMeshPathfinder(mesh, grid);
        List<Point2d> path = pf.findPath(new Point2d(2, 10), new Point2d(18, 10));
        assertFalse(path.isEmpty(), "Should find a path");
        Point2d last = path.getLast();
        double distToGoal = Math.sqrt(Math.pow(last.x() - 18, 2) + Math.pow(last.y() - 10, 2));
        assertTrue(distToGoal < 1.0, "Last waypoint should be near goal, got " + distToGoal);
    }

    @Test
    void sameTriangleReturnsGoalOnly() {
        TerrainGrid grid = TerrainGrid.flatMap(20, 20);
        NavMesh mesh = NavMeshBuilder.build(grid);
        NavMeshPathfinder pf = new NavMeshPathfinder(mesh, grid);
        List<Point2d> path = pf.findPath(new Point2d(10, 10), new Point2d(10.5f, 10.5f));
        assertEquals(1, path.size(), "Same-triangle path should return just the goal");
    }

    @Test
    void unreachableReturnsEmpty() {
        TerrainGrid grid = TerrainGrid.flatMap(20, 20);
        NavMesh mesh = NavMeshBuilder.build(grid);
        NavMeshPathfinder pf = new NavMeshPathfinder(mesh, grid);
        List<Point2d> path = pf.findPath(new Point2d(-5, -5), new Point2d(10, 10));
        assertTrue(path.isEmpty(), "Path from outside navmesh should be empty");
    }

    @Test
    void routesAroundObstacle() {
        TerrainGrid grid = TerrainGrid.flatMap(20, 20);
        for (int x = 0; x < 15; x++) grid.markObstacle(x, 10);
        for (int x = 17; x < 20; x++) grid.markObstacle(x, 10);
        NavMesh mesh = NavMeshBuilder.build(grid);
        NavMeshPathfinder pf = new NavMeshPathfinder(mesh, grid);
        List<Point2d> path = pf.findPath(new Point2d(5, 5), new Point2d(5, 15));
        assertFalse(path.isEmpty(), "Should find path through gap");
        boolean passesGap = path.stream().anyMatch(p -> p.x() > 14 && p.x() < 18);
        assertTrue(passesGap, "Path should route through the gap at x=15-16");
    }

    @Test
    void dynamicObstacleBlocksPortal() {
        TerrainGrid grid = TerrainGrid.flatMap(20, 20);
        NavMesh mesh = NavMeshBuilder.build(grid);
        NavMeshPathfinder pf = new NavMeshPathfinder(mesh, grid);

        List<Point2d> pathBefore = pf.findPath(new Point2d(2, 2), new Point2d(18, 18));
        assertFalse(pathBefore.isEmpty());

        grid.markRectangularObstacle(10, 10, 5, 5);
        List<Point2d> pathAfter = pf.findPath(new Point2d(2, 2), new Point2d(18, 18));
        assertFalse(pathAfter.isEmpty(), "Should still find path around building");
    }

    @Test
    void findsTorchesAIEPath() {
        var opt = io.quarkmind.sc2.replay.MapTerrainCache.loadFromClasspath("terrain/Torches AIE.pathgrid");
        assertTrue(opt.isPresent());
        TerrainGrid grid = opt.get();
        NavMesh mesh = NavMeshBuilder.build(grid);
        NavMeshPathfinder pf = new NavMeshPathfinder(mesh, grid);
        List<Point2d> path = pf.findPath(new Point2d(40, 40), new Point2d(120, 160));
        assertFalse(path.isEmpty(), "Should find cross-map path on TorchesAIE");
        System.out.printf("TorchesAIE cross-map: %d waypoints%n", path.size());
        for (Point2d wp : path) {
            NavMesh.NavTriangle t = mesh.locate(wp);
            assertTrue(t != null || wp.equals(path.getLast()),
                String.format("Waypoint (%.1f, %.1f) should be inside navmesh", wp.x(), wp.y()));
        }
    }

    @Test
    void torchesAIE_multipleRoutes_pathQuality() {
        var opt = io.quarkmind.sc2.replay.MapTerrainCache.loadFromClasspath("terrain/Torches AIE.pathgrid");
        assertTrue(opt.isPresent());
        TerrainGrid grid = opt.get();
        NavMesh mesh = NavMeshBuilder.build(grid);
        NavMeshPathfinder pf = new NavMeshPathfinder(mesh, grid);

        Point2d[][] routes = {
            {new Point2d(40, 40), new Point2d(120, 160)},
            {new Point2d(30, 150), new Point2d(100, 50)},
            {new Point2d(80, 100), new Point2d(60, 50)},
            {new Point2d(80, 80), new Point2d(80, 120)},
            {new Point2d(30, 60), new Point2d(70, 60)},
        };

        System.out.printf("%-40s  %6s  %8s  %8s  %5s  %5s%n",
            "Route", "WPs", "PathLen", "Direct", "Ratio", "Walls");

        int totalWallCrossings = 0;

        for (Point2d[] route : routes) {
            List<Point2d> path = pf.findPath(route[0], route[1]);
            String label = String.format("(%.0f,%.0f)→(%.0f,%.0f)",
                route[0].x(), route[0].y(), route[1].x(), route[1].y());

            assertFalse(path.isEmpty(), label + " should find a path");

            double pathLen = 0;
            Point2d prev = route[0];
            for (Point2d wp : path) {
                pathLen += prev.distanceTo(wp);
                prev = wp;
            }
            double directDist = route[0].distanceTo(route[1]);
            double ratio = pathLen / directDist;

            int wallHits = 0;
            prev = route[0];
            for (Point2d wp : path) {
                double dx = wp.x() - prev.x(), dy = wp.y() - prev.y();
                double dist = Math.sqrt(dx * dx + dy * dy);
                int steps = Math.max(1, (int) (dist * 2));
                for (int s = 1; s <= steps; s++) {
                    double t = (double) s / steps;
                    int x = (int) (prev.x() + t * dx);
                    int y = (int) (prev.y() + t * dy);
                    if (x >= 0 && x < grid.width() && y >= 0 && y < grid.height() && !grid.isWalkable(x, y)) {
                        wallHits++;
                    }
                }
                prev = wp;
            }
            totalWallCrossings += wallHits;

            System.out.printf("%-40s  %6d  %8.1f  %8.1f  %5.2f  %5d%n",
                label, path.size(), pathLen, directDist, ratio, wallHits);

            assertTrue(ratio < 3.0, label + " path is > 3x straight-line distance");
        }

        System.out.printf("%nTotal wall-crossing samples: %d%n", totalWallCrossings);
        // Polygon inset (#810) reduced from 51 to 19. Remaining are diagonal staircase
        // corner clips from (int) truncation — resolved by #819 (navmesh containment).
        assertTrue(totalWallCrossings <= 19,
            "Inset navmesh should have <= 19 wall-crossing samples, got " + totalWallCrossings);
    }

}
