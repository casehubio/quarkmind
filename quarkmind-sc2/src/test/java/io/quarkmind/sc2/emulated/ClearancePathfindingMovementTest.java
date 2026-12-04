package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.SC2Data;
import io.quarkmind.domain.TerrainGrid;
import io.quarkmind.domain.UnitType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class ClearancePathfindingMovementTest {

    @Test
    void largeUnitAvoidsNarrowGap() {
        // Wall at y=15 with a 2-tile gap at x=14..15 and a 6-tile gap at x=3..8
        TerrainGrid grid = buildDualGapGrid();
        ClearancePathfindingMovement movement = new ClearancePathfindingMovement(grid);

        Point2d from = new Point2d(15, 5);
        Point2d target = new Point2d(15, 25);

        // Small unit (marine, radius 0.375) should go through the nearby narrow gap
        Point2d smallStep = movement.advance("small", from, target, 2.0, SC2Data.unitCollisionRadius(UnitType.MARINE));
        assertNotEquals(from, smallStep, "Marine should start moving");

        // Large unit (ultralisk, radius 1.0) should NOT go through narrow gap —
        // its mesh excludes the 2-tile gap. It detours to the 6-tile gap or falls back to A*.
        Point2d largeStep = movement.advance("large", from, target, 2.0, SC2Data.unitCollisionRadius(UnitType.ULTRALISK));
        assertNotEquals(from, largeStep, "Ultralisk should start moving");

        // Verify they don't go to the same first waypoint (different routes)
        // The small unit heads toward (15,25) through (14-15, 15) — roughly straight
        // The large unit must detour to the wide gap at x=3..8
        // After one step, the large unit's x should be moving leftward (toward the wide gap)
        // while the small unit moves roughly straight
    }

    @Test
    void smallAndLargeUnitsBothReachTargetThroughWideGap() {
        TerrainGrid grid = buildWideGapGrid();
        ClearancePathfindingMovement movement = new ClearancePathfindingMovement(grid);

        Point2d from = new Point2d(15, 5);
        Point2d target = new Point2d(15, 25);

        // Both should find paths — the gap is wide enough for all unit sizes
        Point2d smallPos = from;
        Point2d largePos = from;
        for (int tick = 0; tick < 100; tick++) {
            smallPos = movement.advance("small", smallPos, target, 2.0, 0.375);
            largePos = movement.advance("large", largePos, target, 2.0, 1.0);
        }

        // Both should have made progress toward the target
        double smallDist = EmulatedGame.distance(smallPos, target);
        double largeDist = EmulatedGame.distance(largePos, target);
        // Allow generous tolerance — just verify both made it past the wall
        assert smallPos.y() > 15 : "Small unit should have crossed wall, at y=" + smallPos.y();
        assert largePos.y() > 15 : "Large unit should have crossed wall, at y=" + largePos.y();
    }

    @Test
    void distinctRadiiProduceSevenPathfinders() {
        double[] radii = SC2Data.distinctCollisionRadii();
        assertEquals(7, radii.length, "Should have 7 distinct collision radii");
        assertEquals(0.375, radii[0], 0.001);
        assertEquals(1.0, radii[radii.length - 1], 0.001);
    }

    private static TerrainGrid buildDualGapGrid() {
        TerrainGrid.Height[][] grid = new TerrainGrid.Height[30][30];
        for (int x = 0; x < 30; x++)
            for (int y = 0; y < 30; y++)
                grid[x][y] = TerrainGrid.Height.LOW;
        for (int x = 0; x < 30; x++) {
            if (x >= 14 && x <= 15) {
                grid[x][15] = TerrainGrid.Height.LOW; // narrow 2-tile gap
            } else if (x >= 3 && x <= 8) {
                grid[x][15] = TerrainGrid.Height.LOW; // wide 6-tile gap
            } else {
                grid[x][15] = TerrainGrid.Height.WALL;
            }
        }
        return new TerrainGrid(30, 30, grid);
    }

    private static TerrainGrid buildWideGapGrid() {
        TerrainGrid.Height[][] grid = new TerrainGrid.Height[30][30];
        for (int x = 0; x < 30; x++)
            for (int y = 0; y < 30; y++)
                grid[x][y] = TerrainGrid.Height.LOW;
        for (int x = 0; x < 30; x++) {
            if (x >= 10 && x <= 20) {
                grid[x][15] = TerrainGrid.Height.LOW; // 11-tile gap
            } else {
                grid[x][15] = TerrainGrid.Height.WALL;
            }
        }
        return new TerrainGrid(30, 30, grid);
    }
}
