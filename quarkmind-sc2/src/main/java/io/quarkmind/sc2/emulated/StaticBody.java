package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;

import java.util.ArrayDeque;
import java.util.Deque;

class StaticBody implements PhysicsBody {
    private static final Deque<Point2d> EMPTY_WAYPOINTS = new ArrayDeque<>();

    private final String  tag;
    private final Point2d position;
    private final double  collisionRadius;

    StaticBody(String tag, Point2d position, double collisionRadius) {
        this.tag             = tag;
        this.position        = position;
        this.collisionRadius = collisionRadius;
    }

    @Override
    public String tag()                                {return tag;}

    @Override
    public Point2d position()                          {return position;}

    @Override
    public void setPosition(Point2d position)          { /* no-op for static */ }

    @Override
    public double collisionRadius()                    {return collisionRadius;}

    @Override
    public double maxSpeed()                           {return 0;}

    @Override
    public double acceleration()                       {return 0;}

    @Override
    public double deceleration()                       {return 0;}

    @Override
    public boolean isStatic()                          {return true;}

    @Override
    public double arrivalThreshold()                   {return 0;}

    @Override
    public double currentSpeed()                       {return 0;}

    @Override
    public void setCurrentSpeed(double speed)          { /* no-op */ }

    @Override
    public Point2d target()                            {return null;}

    @Override
    public void setTarget(Point2d target)              { /* no-op */ }

    @Override
    public Deque<Point2d> waypoints()                  {return EMPTY_WAYPOINTS;}

    @Override
    public void setWaypoints(Deque<Point2d> waypoints) { /* no-op */ }

    @Override
    public Point2d destination()                       {return null;}

    @Override
    public void setDestination(Point2d destination)    { /* no-op */ }
}
