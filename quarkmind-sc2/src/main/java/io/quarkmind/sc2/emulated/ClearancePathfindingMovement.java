package io.quarkmind.sc2.emulated;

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


    }

    @Override
    public Point2d advance(String unitTag, Point2d current, Point2d target, double speed) {
        return advance(unitTag, current, target, speed, SC2Data.DEFAULT_COLLISION_RADIUS);
    }

    @Override
    public Point2d advance(String unitTag, Point2d current, Point2d target, double speed, double radius) {
        if (!target.equals(lastTargets.get(unitTag))) {
            NavMeshPathfinder pf   = pathfinderFor(radius);
            List<Point2d>     path = pf.findPath(current, target);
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

        Point2d next   = queue.peek();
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
    public void rebuildMeshes() {
        pathfindersByRadius.clear();
        for (double r : SC2Data.distinctCollisionRadii()) {
            NavMesh mesh = NavMeshBuilder.build(grid, 0.25, r);
            pathfindersByRadius.put(r, new NavMeshPathfinder(mesh, grid));
        }
        invalidateAllPaths();
    }


    @Override
    public void reset() {
        waypoints.clear();
        lastTargets.clear();
    }


}
