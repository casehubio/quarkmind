package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.AStarPathfinder;
import io.quarkmind.domain.NavMesh;
import io.quarkmind.domain.NavMeshBuilder;
import io.quarkmind.domain.NavMeshPathfinder;
import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.SC2Data;
import io.quarkmind.domain.TerrainGrid;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

public class ClearancePathfindingMovement implements MovementStrategy {

    private final TerrainGrid grid;
    private final NavigableMap<Double, NavMeshPathfinder> pathfindersByRadius;
    private final NavMeshPathfinder defaultPathfinder;
    private final AStarPathfinder fallback = new AStarPathfinder();
    private final Map<String, Deque<Point2d>> waypoints = new HashMap<>();
    private final Map<String, Point2d> lastTargets = new HashMap<>();

    public ClearancePathfindingMovement(TerrainGrid grid) {
        this.grid = grid;
        this.pathfindersByRadius = new TreeMap<>();

        double[] radii = SC2Data.distinctCollisionRadii();
        for (double r : radii) {
            NavMesh mesh = NavMeshBuilder.build(grid, 0.25, r);
            pathfindersByRadius.put(r, new NavMeshPathfinder(mesh, grid));
        }

        this.defaultPathfinder = pathfindersByRadius.firstEntry().getValue();
    }

    @Override
    public Point2d advance(String unitTag, Point2d current, Point2d target, double speed) {
        return advance(unitTag, current, target, speed, SC2Data.DEFAULT_COLLISION_RADIUS);
    }

    @Override
    public Point2d advance(String unitTag, Point2d current, Point2d target, double speed, double radius) {
        if (!target.equals(lastTargets.get(unitTag))) {
            NavMeshPathfinder pf = pathfinderFor(radius);
            List<Point2d> path = pf.findPath(current, target);
            if (path.isEmpty() || crossesUnwalkable(current, path)) {
                path = AStarPathfinder.smoothPath(fallback.findPath(grid, current, target), grid);
            }
            waypoints.put(unitTag, new ArrayDeque<>(path));
            lastTargets.put(unitTag, target);
        }

        Deque<Point2d> queue = waypoints.get(unitTag);
        if (queue == null || queue.isEmpty()) {
            if (EmulatedGame.distance(current, target) < 1.5) {
                return EmulatedGame.stepToward(current, target, speed);
            }
            return current;
        }

        Point2d next = queue.peek();
        Point2d newPos = EmulatedGame.stepToward(current, next, speed);
        if (EmulatedGame.distance(newPos, next) < 0.1) {
            queue.poll();
        }
        return newPos;
    }

    public Deque<Point2d> computeWaypoints(String unitTag, Point2d from, Point2d to, double radius) {
        if (to.equals(lastTargets.get(unitTag))) {return null;}
        NavMeshPathfinder pf   = pathfinderFor(radius);
        List<Point2d>     path = pf.findPath(from, to);
        if (path.isEmpty() || crossesUnwalkable(from, path)) {
            path = AStarPathfinder.smoothPath(fallback.findPath(grid, from, to), grid);
        }
        lastTargets.put(unitTag, to);
        return new ArrayDeque<>(path);
    }


    private NavMeshPathfinder pathfinderFor(double radius) {
        Map.Entry<Double, NavMeshPathfinder> entry = pathfindersByRadius.ceilingEntry(radius);
        return entry != null ? entry.getValue() : pathfindersByRadius.lastEntry().getValue();
    }

    @Override
    public void clearUnit(String unitTag) {
        waypoints.remove(unitTag);
        lastTargets.remove(unitTag);
    }

    @Override
    public void invalidatePath(String unitTag) {
        waypoints.remove(unitTag);
        lastTargets.remove(unitTag);
    }

    @Override
    public void invalidateAllPaths() {
        waypoints.clear();
        lastTargets.clear();
    }

    @Override
    public void reset() {
        waypoints.clear();
        lastTargets.clear();
    }

    private boolean crossesUnwalkable(Point2d start, List<Point2d> path) {
        Point2d prev = start;
        for (Point2d wp : path) {
            double dx = wp.x() - prev.x(), dy = wp.y() - prev.y();
            double dist = Math.sqrt(dx * dx + dy * dy);
            int steps = Math.max(1, (int) dist);
            for (int s = 1; s <= steps; s++) {
                double t = (double) s / steps;
                double px = prev.x() + t * dx;
                double py = prev.y() + t * dy;
                if (isNearUnwalkable(px, py)) return true;
            }
            prev = wp;
        }
        return false;
    }

    private boolean isNearUnwalkable(double px, double py) {
        int cx = (int) px, cy = (int) py;
        int xLo = (int) (px - 0.5), xHi = (int) (px + 0.5);
        int yLo = (int) (py - 0.5), yHi = (int) (py + 0.5);
        return isWall(cx, cy) || isWall(xLo, cy) || isWall(xHi, cy)
            || isWall(cx, yLo) || isWall(cx, yHi);
    }

    private boolean isWall(int x, int y) {
        return x >= 0 && x < grid.width() && y >= 0 && y < grid.height() && !grid.isWalkable(x, y);
    }
}
