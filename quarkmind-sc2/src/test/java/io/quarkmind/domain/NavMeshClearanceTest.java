package io.quarkmind.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NavMeshClearanceTest {

    @Test
    void clearanceMeshCoversLessAreaThanDefault() {
        TerrainGrid grid = TerrainGrid.flatMap(20, 20);
        for (int x = 0; x < 20; x++) {for (int y = 8; y < 12; y++) {if (x < 8 || x > 11) {grid.markObstacle(x, y);}}}

        NavMesh defaultMesh = NavMeshBuilder.build(grid);
        NavMesh largeMesh   = NavMeshBuilder.build(grid, 0.25, 1.0);

        assertFalse(defaultMesh.triangles().isEmpty());
        assertFalse(largeMesh.triangles().isEmpty());

        double defaultArea = totalArea(defaultMesh);
        double largeArea   = totalArea(largeMesh);
        assertTrue(largeArea < defaultArea,
                   String.format("Large-clearance mesh area (%.1f) should be less than default (%.1f)",
                                 largeArea, defaultArea));
    }

    @Test
    void narrowGapExcludedByLargeClearance() {
        TerrainGrid grid = TerrainGrid.flatMap(30, 30);
        // Wall at y=15 with a 2-tile gap at x=14..15
        for (int x = 0; x < 30; x++)
            grid.markObstacle(x, 15);
        grid.clearObstacle(14, 15);
        grid.clearObstacle(15, 15);

        NavMesh smallMesh = NavMeshBuilder.build(grid, 0.25, 0.375);
        NavMesh largeMesh = NavMeshBuilder.build(grid, 0.25, 1.0);

        NavMeshPathfinder smallPf = new NavMeshPathfinder(smallMesh, grid);
        NavMeshPathfinder largePf = new NavMeshPathfinder(largeMesh, grid);

        Point2d from = new Point2d(15, 5);
        Point2d to = new Point2d(15, 25);

        assertFalse(smallPf.findPath(from, to).isEmpty(),
            "Small unit should find path through 2-tile gap");
        assertTrue(largePf.findPath(from, to).isEmpty(),
            "Large unit (radius 1.0) should NOT find path through 2-tile gap");
    }

    @Test
    void wideGapPassablByBothClearances() {
        TerrainGrid grid = TerrainGrid.flatMap(30, 30);
        // Wall at y=15 with a 6-tile gap at x=12..17
        for (int x = 0; x < 30; x++)
            grid.markObstacle(x, 15);
        for (int x = 12; x <= 17; x++)
            grid.clearObstacle(x, 15);

        NavMesh smallMesh = NavMeshBuilder.build(grid, 0.25, 0.375);
        NavMesh largeMesh = NavMeshBuilder.build(grid, 0.25, 1.0);

        NavMeshPathfinder smallPf = new NavMeshPathfinder(smallMesh, grid);
        NavMeshPathfinder largePf = new NavMeshPathfinder(largeMesh, grid);

        Point2d from = new Point2d(15, 5);
        Point2d to = new Point2d(15, 25);

        assertFalse(smallPf.findPath(from, to).isEmpty(),
            "Small unit should find path through 6-tile gap");
        assertFalse(largePf.findPath(from, to).isEmpty(),
            "Large unit should also find path through 6-tile gap");
    }

    @Test
    void allSevenRadiiProduceMeshOnTorchesAIE() {
        var opt = io.quarkmind.sc2.replay.MapTerrainCache.loadFromClasspath("terrain/Torches AIE.pathgrid");
        assertTrue(opt.isPresent());
        TerrainGrid grid = opt.get();

        double[] radii    = {0.375, 0.5, 0.5625, 0.625, 0.75, 0.875, 1.0};
        double   prevArea = Double.MAX_VALUE;
        for (double r : radii) {
            NavMesh mesh = NavMeshBuilder.build(grid, 0.25, r);
            assertFalse(mesh.triangles().isEmpty(),
                        "Mesh for clearance " + r + " should have triangles");
            double area = totalArea(mesh);
            assertTrue(area > 0, "Mesh area for clearance " + r + " should be positive");
            assertTrue(area <= prevArea,
                       String.format("Mesh area for clearance %.4f (%.1f) should be <= previous (%.1f)",
                                     r, area, prevArea));
            prevArea = area;
        }
    }

    @Test
    void locateWorksOnClearanceMesh() {
        var opt = io.quarkmind.sc2.replay.MapTerrainCache.loadFromClasspath("terrain/Torches AIE.pathgrid");
        assertTrue(opt.isPresent());

        NavMesh mesh = NavMeshBuilder.build(opt.get(), 0.25, 1.0);
        assertFalse(mesh.triangles().isEmpty());
        // Center of map should be walkable even with large clearance
        NavMesh.NavTriangle t = mesh.locate(new Point2d(80, 100));
        assertNotNull(t, "Center of TorchesAIE should be locatable with clearance 1.0");
    }

    private static double totalArea(NavMesh mesh) {
        double area = 0;
        for (NavMesh.NavTriangle t : mesh.triangles()) {
            double ax = t.b().x() - t.a().x(), ay = t.b().y() - t.a().y();
            double bx = t.c().x() - t.a().x(), by = t.c().y() - t.a().y();
            area += Math.abs(ax * by - ay * bx) / 2.0;
        }
        return area;
    }
}
