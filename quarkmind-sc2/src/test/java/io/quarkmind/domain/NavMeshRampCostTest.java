package io.quarkmind.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NavMeshRampCostTest {

    /**
     * Grid layout (30×30):
     * - y=15: wall with a 3-tile RAMP gap at x=13..15
     * - Below y=15: LOW ground
     * - Above y=15: LOW ground
     * Both pathfinders must route through the ramp. Compare costs.
     */
    @Test
    void rampRouteCostMatchesBetweenNavMeshAndAStar() {
        TerrainGrid grid = buildRampChokeGrid();
        Point2d from = new Point2d(15, 5);
        Point2d to = new Point2d(15, 25);

        NavMesh mesh = NavMeshBuilder.build(grid);
        NavMeshPathfinder navPf = new NavMeshPathfinder(mesh, grid);
        AStarPathfinder astarPf = new AStarPathfinder();

        List<Point2d> navPath = navPf.findPath(from, to);
        List<Point2d> astarPath = astarPf.findPath(grid, from, to);

        assertFalse(navPath.isEmpty(), "NavMesh should find a path through ramp");
        assertFalse(astarPath.isEmpty(), "A* should find a path through ramp");

        double navCost = pathCost(navPath, from, grid);
        double astarCost = pathCost(astarPath, from, grid);

        assertTrue(navCost > 0, "NavMesh path cost must be positive");
        assertTrue(astarCost > 0, "A* path cost must be positive");

        double ratio = navCost / astarCost;
        assertTrue(ratio >= 0.95 && ratio <= 1.05,
            String.format("NavMesh/A* cost ratio %.3f outside ±5%% (nav=%.2f, astar=%.2f)",
                ratio, navCost, astarCost));
    }

    @Test
    void rampCostInflatesRouteComparedToFlatGround() {
        TerrainGrid rampGrid = buildRampChokeGrid();
        TerrainGrid flatGrid = buildFlatChokeGrid();
        Point2d from = new Point2d(15, 5);
        Point2d to = new Point2d(15, 25);

        NavMesh rampMesh = NavMeshBuilder.build(rampGrid);
        NavMesh flatMesh = NavMeshBuilder.build(flatGrid);

        List<Point2d> rampPath = new NavMeshPathfinder(rampMesh, rampGrid).findPath(from, to);
        List<Point2d> flatPath = new NavMeshPathfinder(flatMesh, flatGrid).findPath(from, to);

        assertFalse(rampPath.isEmpty());
        assertFalse(flatPath.isEmpty());

        double rampCost = pathCost(rampPath, from, rampGrid);
        double flatCost = pathCost(flatPath, from, flatGrid);

        assertTrue(rampCost > flatCost,
            String.format("Ramp route (%.2f) should cost more than flat route (%.2f)",
                rampCost, flatCost));
    }

    @Test
    void widerNonRampRoutePreferredWhenCheaper() {
        TerrainGrid grid = buildDualRouteGrid();
        Point2d from = new Point2d(15, 5);
        Point2d to = new Point2d(15, 25);

        NavMesh mesh = NavMeshBuilder.build(grid);
        NavMeshPathfinder navPf = new NavMeshPathfinder(mesh, grid);
        AStarPathfinder astarPf = new AStarPathfinder();

        List<Point2d> navPath = navPf.findPath(from, to);
        List<Point2d> astarPath = astarPf.findPath(grid, from, to);

        assertFalse(navPath.isEmpty(), "NavMesh should find a path");
        assertFalse(astarPath.isEmpty(), "A* should find a path");

        boolean navUsesRamp = pathCrossesRamp(navPath, grid);
        boolean astarUsesRamp = pathCrossesRamp(astarPath, grid);

        assertFalse(astarUsesRamp,
            "A* should prefer the non-ramp route when it is shorter in cost");
        assertFalse(navUsesRamp,
            "NavMesh should prefer the non-ramp route when it is shorter in cost");
    }

    @Test
    void emulatedMapRampCostMatchesBetweenPathfinders() {
        TerrainGrid grid = TerrainGrid.emulatedMap();
        Point2d from = new Point2d(12, 10);
        Point2d to = new Point2d(12, 25);

        NavMesh mesh = NavMeshBuilder.build(grid);
        NavMeshPathfinder navPf = new NavMeshPathfinder(mesh, grid);
        AStarPathfinder astarPf = new AStarPathfinder();

        List<Point2d> navPath = navPf.findPath(from, to);
        List<Point2d> astarPath = astarPf.findPath(grid, from, to);

        assertFalse(navPath.isEmpty(), "NavMesh should find path through emulatedMap ramp");
        assertFalse(astarPath.isEmpty(), "A* should find path through emulatedMap ramp");

        double navCost = pathCost(navPath, from, grid);
        double astarCost = pathCost(astarPath, from, grid);

        double ratio = navCost / astarCost;
        assertTrue(ratio >= 0.95 && ratio <= 1.05,
            String.format("emulatedMap NavMesh/A* cost ratio %.3f outside ±5%% (nav=%.2f, astar=%.2f)",
                ratio, navCost, astarCost));
    }

    // --- grid builders ---

    private static TerrainGrid buildRampChokeGrid() {
        TerrainGrid.Height[][] grid = new TerrainGrid.Height[30][30];
        for (int x = 0; x < 30; x++)
            for (int y = 0; y < 30; y++)
                grid[x][y] = TerrainGrid.Height.LOW;
        for (int x = 0; x < 30; x++) {
            grid[x][15] = (x >= 13 && x <= 15) ? TerrainGrid.Height.RAMP : TerrainGrid.Height.WALL;
        }
        return new TerrainGrid(30, 30, grid);
    }

    private static TerrainGrid buildFlatChokeGrid() {
        TerrainGrid.Height[][] grid = new TerrainGrid.Height[30][30];
        for (int x = 0; x < 30; x++)
            for (int y = 0; y < 30; y++)
                grid[x][y] = TerrainGrid.Height.LOW;
        for (int x = 0; x < 30; x++) {
            grid[x][15] = (x >= 13 && x <= 15) ? TerrainGrid.Height.LOW : TerrainGrid.Height.WALL;
        }
        return new TerrainGrid(30, 30, grid);
    }

    /**
     * Grid with two routes across a wall at y=15:
     * - x=13..17: wide LOW gap (5 tiles, centered on start x=15)
     * - x=3..5: narrow RAMP gap (3 tiles, far from start)
     * From (15,5) to (15,25): the centered LOW gap is both closer and cheaper.
     */
    private static TerrainGrid buildDualRouteGrid() {
        TerrainGrid.Height[][] grid = new TerrainGrid.Height[30][30];
        for (int x = 0; x < 30; x++) {for (int y = 0; y < 30; y++) {grid[x][y] = TerrainGrid.Height.LOW;}}
        for (int x = 0; x < 30; x++) {
            if (x >= 13 && x <= 17) {
                grid[x][15] = TerrainGrid.Height.LOW;
            } else if (x >= 3 && x <= 5) {
                grid[x][15] = TerrainGrid.Height.RAMP;
            } else {
                grid[x][15] = TerrainGrid.Height.WALL;
            }
        }
        return new TerrainGrid(30, 30, grid);
    }

    // --- cost helpers ---

    private static double pathCost(List<Point2d> path, Point2d start, TerrainGrid grid) {
        double cost = 0;
        Point2d prev = start;
        for (Point2d p : path) {
            double dx = p.x() - prev.x();
            double dy = p.y() - prev.y();
            double segDist = Math.sqrt(dx * dx + dy * dy);
            double avgCost = averageMovementCost(prev, p, grid);
            cost += segDist * avgCost;
            prev = p;
        }
        return cost;
    }

    private static double averageMovementCost(Point2d a, Point2d b, TerrainGrid grid) {
        double dx = b.x() - a.x(), dy = b.y() - a.y();
        double dist = Math.sqrt(dx * dx + dy * dy);
        if (dist < 0.5) return grid.movementCost((int) a.x(), (int) a.y());
        int samples = Math.max(2, (int) (dist / 0.5));
        double totalCost = 0;
        for (int i = 0; i <= samples; i++) {
            double t = (double) i / samples;
            int sx = (int) (a.x() + t * dx), sy = (int) (a.y() + t * dy);
            totalCost += grid.movementCost(sx, sy);
        }
        return totalCost / (samples + 1);
    }

    private static boolean pathCrossesRamp(List<Point2d> path, TerrainGrid grid) {
        for (Point2d p : path) {
            int x = (int) p.x(), y = (int) p.y();
            if (grid.heightAt(x, y) == TerrainGrid.Height.RAMP) return true;
        }
        return false;
    }
}
