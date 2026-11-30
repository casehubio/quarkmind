package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.SC2Data;
import io.quarkmind.domain.UnitType;

import java.util.ArrayDeque;
import java.util.Deque;

class PhysicsUnit implements PhysicsBody {
    private final String tag;
    private Point2d position;
    private double currentSpeed;
    private Point2d target;
    private Point2d destination;
    private Deque<Point2d> waypoints = new ArrayDeque<>();

    private double maxSpeed;
    private double collisionRadius;

    private static final double DEFAULT_ACCELERATION = 4.9;
    private static final double DEFAULT_DECELERATION = 4.9;
    private static final double ARRIVAL_THRESHOLD = 0.17;

    PhysicsUnit(String tag, Point2d position, UnitType type) {
        this.tag = tag;
        this.position = position;
        applyTypeData(type);
    }

    private void applyTypeData(UnitType type) {
        this.maxSpeed = SC2Data.unitSpeed(type);
        this.collisionRadius = SC2Data.unitCollisionRadius(type);
    }

    void updateType(UnitType newType) {
        applyTypeData(newType);
    }

    @Override public String tag() { return tag; }
    @Override public Point2d position() { return position; }
    @Override public void setPosition(Point2d position) { this.position = position; }
    @Override public double collisionRadius() { return collisionRadius; }
    @Override public double maxSpeed() { return maxSpeed; }
    @Override public double acceleration() { return DEFAULT_ACCELERATION; }
    @Override public double deceleration() { return DEFAULT_DECELERATION; }
    @Override public boolean isStatic() { return false; }
    @Override public boolean isHeavy() { return true; }
    @Override public double arrivalThreshold() { return ARRIVAL_THRESHOLD; }
    @Override public double currentSpeed() { return currentSpeed; }
    @Override public void setCurrentSpeed(double speed) { this.currentSpeed = speed; }
    @Override public Point2d target() { return target; }
    @Override public void setTarget(Point2d target) { this.target = target; }
    @Override public Deque<Point2d> waypoints() { return waypoints; }

    @Override
    public void setWaypoints(Deque<Point2d> waypoints) {
        this.waypoints = waypoints;
        this.target = waypoints.isEmpty() ? null : waypoints.poll();
    }

    @Override public Point2d destination() { return destination; }
    @Override public void setDestination(Point2d destination) { this.destination = destination; }
}
