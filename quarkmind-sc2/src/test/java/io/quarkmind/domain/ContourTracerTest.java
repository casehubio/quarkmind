package io.quarkmind.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ContourTracerTest {

    @Test
    void tracesSingleWalkableRectangle() {
        TerrainGrid grid = TerrainGrid.flatMap(5, 5);
        for (int x = 0; x < 5; x++) {
            grid.markObstacle(x, 0);
            grid.markObstacle(x, 4);
        }
        for (int y = 0; y < 5; y++) {
            grid.markObstacle(0, y);
            grid.markObstacle(4, y);
        }
        ContourTracer.ContourResult result = ContourTracer.trace(grid);
        assertEquals(1, result.outerBoundaries().size(), "Should have 1 outer boundary");
        assertTrue(result.holes().isEmpty(), "No holes in a simple rectangle");
        List<Point2d> outer = result.outerBoundaries().get(0);
        assertTrue(outer.size() >= 4, "Rectangle needs at least 4 vertices");
    }

    @Test
    void detectsInteriorHole() {
        TerrainGrid grid = TerrainGrid.flatMap(10, 10);
        grid.markObstacle(4, 4);
        grid.markObstacle(4, 5);
        grid.markObstacle(5, 4);
        grid.markObstacle(5, 5);
        ContourTracer.ContourResult result = ContourTracer.trace(grid);
        assertEquals(1, result.outerBoundaries().size());
        assertEquals(1, result.holes().size(), "Should detect the 2x2 interior hole");
    }

    @Test
    void tracesTorchesAIE() {
        var opt = io.quarkmind.sc2.replay.MapTerrainCache.loadFromClasspath("terrain/Torches AIE.pathgrid");
        assertTrue(opt.isPresent(), "TorchesAIE pathgrid must be available");
        TerrainGrid grid = opt.get();
        ContourTracer.ContourResult result = ContourTracer.trace(grid);
        assertEquals(1, result.outerBoundaries().size(), "TorchesAIE has 1 connected walkable region");
        assertEquals(16, result.holes().size(), "TorchesAIE has 16 interior holes");
        assertTrue(result.outerBoundaries().get(0).size() > 100,
            "Outer boundary should have hundreds of vertices");
    }
}
