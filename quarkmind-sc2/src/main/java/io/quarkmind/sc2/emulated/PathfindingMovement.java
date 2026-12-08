package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.AStarPathfinder;
import io.quarkmind.domain.NavMesh;
import io.quarkmind.domain.NavMeshBuilder;
import io.quarkmind.domain.NavMeshPathfinder;
import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.TerrainGrid;
import org.jboss.logging.Logger;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A* based movement: computes and follows waypoint queues per unit. */
public class PathfindingMovement implements MovementStrategy {

    private static final Logger log = Logger.getLogger(PathfindingMovement.class);

    private final TerrainGrid grid;
    private NavMeshPathfinder pathfinder;
    private final AStarPathfinder fallback = new AStarPathfinder();
    private final Map<String, Deque<Point2d>> waypoints   = new HashMap<>();
    private final Map<String, Point2d>        lastTargets = new HashMap<>();

    public PathfindingMovement(TerrainGrid grid) {
        this.grid = grid;
        this.pathfinder = new NavMeshPathfinder(NavMeshBuilder.build(grid), grid);
    }

    public PathfindingMovement(NavMesh mesh, TerrainGrid grid) {
        this.grid = grid;
        this.pathfinder = new NavMeshPathfinder(mesh, grid);
    }

    @Override
    public Point2d advance(String unitTag, Point2d current, Point2d target, double speed) {
        // Recompute path when target changes
        if (!target.equals(lastTargets.get(unitTag))) {
            List<Point2d> path = pathfinder.findPath(current, target);
            boolean grazes = !path.isEmpty() && crossesUnwalkable(current, path);
            if (path.isEmpty() || grazes) {
                if (grazes) {
                    log.warnf("NavMesh path grazes wall for unit %s at (%s) → (%s), falling back to A*",
                        unitTag, current, target);
                }
                path = AStarPathfinder.smoothPath(fallback.findPath(grid, current, target), grid);
            }
            waypoints.put(unitTag, new ArrayDeque<>(path));
            lastTargets.put(unitTag, target);
        }

        Deque<Point2d> queue = waypoints.get(unitTag);
        if (queue == null || queue.isEmpty()) {
            // Two cases:
            // 1. Unit consumed all waypoints and is within ~1 tile of target (final approach) → direct is safe
            // 2. A* returned empty path (unreachable/out-of-bounds target) → unit is far away → stay put
            if (EmulatedGame.distance(current, target) < 1.5) {
                return EmulatedGame.stepToward(current, target, speed);
            }
            return current; // unreachable target — stay put rather than walk through walls
        }

        Point2d next   = queue.peek();
        Point2d newPos = EmulatedGame.stepToward(current, next, speed);

        // Advance to next waypoint when current one is reached (within 0.1 tiles)
        if (EmulatedGame.distance(newPos, next) < 0.1) {
            queue.poll();
        }
        return newPos;
    }

    public Deque<Point2d> computeWaypoints(String unitTag, Point2d from, Point2d to) {
        if (to.equals(lastTargets.get(unitTag))) {return null;}
        List<Point2d> path = pathfinder.findPath(from, to);
        boolean grazes = !path.isEmpty() && crossesUnwalkable(from, path);
        if (path.isEmpty() || grazes) {
            if (grazes) {
                log.warnf("NavMesh path grazes wall for unit %s at (%s) → (%s), falling back to A*",
                    unitTag, from, to);
            }
            path = AStarPathfinder.smoothPath(fallback.findPath(grid, from, to), grid);
        }
        lastTargets.put(unitTag, to);
        return new ArrayDeque<>(path);
    }


    @Override
    public void clearUnit(String unitTag) {
        waypoints.remove(unitTag);
        lastTargets.remove(unitTag);
    }

    @Override
    public void invalidatePath(String unitTag) {
        // Clear cached path and target so advance() recomputes from current position next tick.
        // lastTargets is also cleared so the target-change check triggers a fresh A* call.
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

    @Override
    public void rebuildMeshes() {
        this.pathfinder = new NavMeshPathfinder(NavMeshBuilder.build(grid), grid);
        invalidateAllPaths();
    }


    private boolean crossesUnwalkable(Point2d start, List<Point2d> path) {
        NavMesh mesh = pathfinder.mesh();
        Point2d prev = start;
        for (Point2d wp : path) {
            if (!grid.isWalkable((int) wp.x(), (int) wp.y())) {return true;}
            double dx    = wp.x() - prev.x(), dy = wp.y() - prev.y();
            double dist  = Math.sqrt(dx * dx + dy * dy);
            int    steps = Math.max(2, (int) Math.ceil(dist / 0.4));
            for (int s = 1; s <= steps; s++) {
                double t = (double) s / steps;
                Point2d sample = new Point2d(
                        (float) (prev.x() + t * dx),
                        (float) (prev.y() + t * dy));
                if (mesh.locate(sample) == null) {return true;}
                if (!grid.isWalkable((int) sample.x(), (int) sample.y())) {return true;}
            }
            prev = wp;
        }
        return false;
    }

}
