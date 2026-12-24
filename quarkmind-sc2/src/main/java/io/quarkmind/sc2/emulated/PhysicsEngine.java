package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.SC2Data;
import io.quarkmind.domain.TerrainGrid;

import java.util.Deque;
import java.util.List;

class PhysicsEngine {
    private final CollisionGrid collisionGrid;
    private final TerrainGrid terrainGrid;
    private final int collisionIterations;
    private static final double LOOP_DURATION = 1.0 / SC2Data.GAME_LOOPS_PER_SECOND;

    PhysicsEngine(CollisionGrid collisionGrid, TerrainGrid terrainGrid, int collisionIterations) {
        this.collisionGrid = collisionGrid;
        this.terrainGrid = terrainGrid;
        this.collisionIterations = collisionIterations;
    }

    void stepAllLoops(List<PhysicsBody> bodies, int loopsPerTick,
                      double tickStartLoop, LoopCallback callback) {
        for (int loop = 0; loop < loopsPerTick; loop++) {
            moveAll(bodies);
            callback.afterMove(tickStartLoop + loop);
            collisionGrid.rebuild(bodies);
            resolveCollisions(bodies);
        }
    }

    private void moveAll(List<PhysicsBody> bodies) {
        for (PhysicsBody body : bodies) {
            // Workers walk by SimulatedWorker.moveOneLoop, called from WorkerSimulation.stepOneLoop (#897).
            if (body.isStatic() || body instanceof SimulatedWorker) continue;
            Point2d target = body.target();
            if (target == null) continue;
            moveOneLoop(body, target);
        }
    }

    private void moveOneLoop(PhysicsBody body, Point2d target) {
        double dx = target.x() - body.position().x();
        double dy = target.y() - body.position().y();
        double dist = Math.sqrt(dx * dx + dy * dy);

        if (dist <= body.arrivalThreshold()) {
            body.setPosition(target);
            Deque<Point2d> wp = body.waypoints();
            if (wp != null && !wp.isEmpty()) {
                body.setTarget(wp.poll());
            } else {
                body.setCurrentSpeed(0);
                body.setTarget(null);
            }
            return;
        }

        double speed = body.currentSpeed();
        double maxSpd = body.maxSpeed();
        double accel = body.acceleration();
        double decel = body.deceleration();

        boolean isFinalTarget = body.waypoints() == null || body.waypoints().isEmpty();
        if (isFinalTarget) {
            double decelDist = decel > 0 ? (speed * speed) / (2.0 * decel) : 0;
            if (dist <= decelDist && speed > 0) {
                speed = Math.max(0, speed - decel * LOOP_DURATION);
            } else if (speed < maxSpd) {
                speed = Math.min(maxSpd, speed + accel * LOOP_DURATION);
            }
        } else {
            if (speed < maxSpd) {
                speed = Math.min(maxSpd, speed + accel * LOOP_DURATION);
            }
        }

        double moveDist = speed * LOOP_DURATION;
        if (moveDist <= 0) {
            body.setCurrentSpeed(speed);
            return;
        }
        if (moveDist >= dist) {
            body.setPosition(target);
            Deque<Point2d> wp = body.waypoints();
            if (wp != null && !wp.isEmpty()) {
                body.setTarget(wp.poll());
            } else {
                body.setCurrentSpeed(0);
                body.setTarget(null);
            }
            return;
        }

        double nx = dx / dist;
        double ny = dy / dist;
        body.setPosition(new Point2d(
            (float) (body.position().x() + nx * moveDist),
            (float) (body.position().y() + ny * moveDist)));
        body.setCurrentSpeed(speed);
    }

    private void resolveCollisions(List<PhysicsBody> bodies) {
        for (int iter = 0; iter < collisionIterations; iter++) {
            List<long[]> pairs = collisionGrid.findOverlappingPairs(bodies);
            if (pairs.isEmpty()) break;
            for (long[] pair : pairs) {
                PhysicsBody a = bodies.get((int) pair[0]);
                PhysicsBody b = bodies.get((int) pair[1]);
                resolveOnePair(a, b);
            }
            if (iter < collisionIterations - 1) {
                collisionGrid.rebuild(bodies);
            }
        }
    }

    private void resolveOnePair(PhysicsBody a, PhysicsBody b) {
        double dx = b.position().x() - a.position().x();
        double dy = b.position().y() - a.position().y();
        double dist = Math.sqrt(dx * dx + dy * dy);
        double minDist = a.collisionRadius() + b.collisionRadius();
        if (dist >= minDist || dist < 1e-6) return;

        double overlap = minDist - dist;
        double nx = dx / dist;
        double ny = dy / dist;

        if (a.isStatic() && !b.isStatic()) {
            b.setPosition(new Point2d(
                (float) (b.position().x() + nx * overlap),
                (float) (b.position().y() + ny * overlap)));
        } else if (b.isStatic() && !a.isStatic()) {
            a.setPosition(new Point2d(
                (float) (a.position().x() - nx * overlap),
                (float) (a.position().y() - ny * overlap)));
        } else if (!a.isStatic() && !b.isStatic()) {
            if (a.isHeavy() && !b.isHeavy()) {
                b.setPosition(new Point2d(
                    (float) (b.position().x() + nx * overlap),
                    (float) (b.position().y() + ny * overlap)));
            } else if (b.isHeavy() && !a.isHeavy()) {
                a.setPosition(new Point2d(
                    (float) (a.position().x() - nx * overlap),
                    (float) (a.position().y() - ny * overlap)));
            } else {
                double half = overlap * 0.5;
                a.setPosition(new Point2d(
                    (float) (a.position().x() - nx * half),
                    (float) (a.position().y() - ny * half)));
                b.setPosition(new Point2d(
                    (float) (b.position().x() + nx * half),
                    (float) (b.position().y() + ny * half)));
            }
        }
    }
}
