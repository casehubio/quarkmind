package io.quarkmind.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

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
}
