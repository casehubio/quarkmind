package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import java.util.Deque;

public interface PhysicsBody {
    String tag();
    Point2d position();
    void setPosition(Point2d position);
    double collisionRadius();
    double maxSpeed();
    double acceleration();
    double deceleration();
    boolean isStatic();
    default boolean isHeavy() { return false; }
    double arrivalThreshold();

    double currentSpeed();
    void setCurrentSpeed(double speed);
    Point2d target();
    void setTarget(Point2d target);
    Deque<Point2d> waypoints();
    void setWaypoints(Deque<Point2d> waypoints);

    Point2d destination();
    void setDestination(Point2d destination);
}
