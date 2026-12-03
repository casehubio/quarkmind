package io.quarkmind.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NavMeshBuilderTest {

    @Test
    void buildsNavMeshFromFlatGrid() {
        TerrainGrid grid = TerrainGrid.flatMap(10, 10);
        NavMesh mesh = NavMeshBuilder.build(grid);
        assertNotNull(mesh);
        assertFalse(mesh.triangles().isEmpty(), "Should have triangles");
        NavMesh.NavTriangle t = mesh.locate(new Point2d(5, 5));
        assertNotNull(t, "Point (5,5) should be inside a triangle");
    }

    @Test
    void trianglesHaveAdjacency() {
        TerrainGrid grid = TerrainGrid.flatMap(10, 10);
        NavMesh mesh = NavMeshBuilder.build(grid);
        long withPortals = mesh.triangles().stream()
            .filter(t -> t.portals().length > 0).count();
        assertTrue(withPortals > mesh.triangles().size() / 2,
            "Most triangles should have at least one portal");
    }

    @Test
    void navMeshHasHolesForUnwalkableIslands() {
        TerrainGrid grid = TerrainGrid.flatMap(20, 20);
        for (int x = 8; x < 12; x++)
            for (int y = 8; y < 12; y++)
                grid.markObstacle(x, y);
        NavMesh mesh = NavMeshBuilder.build(grid);
        NavMesh.NavTriangle center = mesh.locate(new Point2d(10, 10));
        assertNull(center, "Center of hole should not be in navmesh");
        NavMesh.NavTriangle adj = mesh.locate(new Point2d(5, 5));
        assertNotNull(adj, "Adjacent walkable area should be in navmesh");
    }

    @Test
    void buildsTorchesAIENavMesh() {
        var opt = io.quarkmind.sc2.replay.MapTerrainCache.loadFromClasspath("terrain/Torches AIE.pathgrid");
        assertTrue(opt.isPresent());
        TerrainGrid grid = opt.get();
        long start = System.nanoTime();
        NavMesh mesh = NavMeshBuilder.build(grid);
        double ms = (System.nanoTime() - start) / 1e6;
        assertFalse(mesh.triangles().isEmpty());
        System.out.printf("TorchesAIE navmesh: %d triangles, %.1f ms%n",
            mesh.triangles().size(), ms);
        assertTrue(ms < 5000, "Construction should be < 5 seconds");

        NavMesh.NavTriangle t = mesh.locate(new Point2d(80, 100));
        assertNotNull(t, "Point (80,100) should be in walkable area");
    }

    @Test
    void insetNavMeshKeepsTrianglesAwayFromWalls() {
        TerrainGrid grid = TerrainGrid.flatMap(20, 20);
        for (int y = 0; y < 20; y++) {grid.markObstacle(10, y);}
        NavMesh mesh = NavMeshBuilder.build(grid);
        assertFalse(mesh.triangles().isEmpty());
        double minClearance = 0.45;
        for (NavMesh.NavTriangle t : mesh.triangles()) {
            Point2d c  = t.centroid();
            int     cx = (int) c.x(), cy = (int) c.y();
            assertTrue(grid.isWalkable(cx, cy),
                       String.format("Triangle centroid (%.2f, %.2f) is on wall tile (%d, %d)", c.x(), c.y(), cx, cy));
            for (Point2d v : java.util.List.of(t.a(), t.b(), t.c())) {
                double distToWall = Math.abs(v.x() - 10.0);
                if (distToWall < 10.0) {
                    assertTrue(distToWall >= minClearance,
                               String.format("Vertex (%.2f, %.2f) is %.3f tiles from wall column 10 — need >= %.2f",
                                             v.x(), v.y(), distToWall, minClearance));
                }
            }
        }
    }

    @Test
    void twoTilePassageSurvivesInset() {
        TerrainGrid grid = TerrainGrid.flatMap(20, 20);
        for (int x = 0; x < 20; x++) {
            if (x < 9 || x > 10) {
                grid.markObstacle(x, 10);
            }
        }
        NavMesh           mesh = NavMeshBuilder.build(grid);
        NavMeshPathfinder pf   = new NavMeshPathfinder(mesh, grid);
        List<Point2d>     path = pf.findPath(new Point2d(9.5f, 5), new Point2d(9.5f, 15));
        assertFalse(path.isEmpty(), "2-tile passage should survive 0.5-tile inset");
    }

    @Test
    void subTilePassageDisappearsAfterInset() {
        TerrainGrid grid = TerrainGrid.flatMap(20, 20);
        for (int x = 0; x < 20; x++) {
            if (x != 10) {
                grid.markObstacle(x, 10);
            }
        }
        NavMesh           mesh = NavMeshBuilder.build(grid);
        NavMeshPathfinder pf   = new NavMeshPathfinder(mesh, grid);
        List<Point2d>     path = pf.findPath(new Point2d(10.5f, 5), new Point2d(10.5f, 15));
        assertTrue(path.isEmpty(), "1-tile passage should disappear after 0.5-tile inset from each side");
    }


}
