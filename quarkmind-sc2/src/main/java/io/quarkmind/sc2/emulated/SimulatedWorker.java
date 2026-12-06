package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;

class SimulatedWorker implements PhysicsBody {
    static double COLLISION_RADIUS;
    static double COLLISION_DIAMETER;

    static double MINERAL_CARGO;
    static double RICH_MINERAL_CARGO;

    static double MINING_DURATION_LOOPS;

    static void setMiningDurationLoops(double loops) {
        MINING_DURATION_LOOPS = loops;
    }

    static void resetMiningDuration() {
        MINING_DURATION_LOOPS = PhysicsConfigLoader.load().minerals().miningDurationLoops();
    }

    static double GAS_CARGO;
    static double GAS_HARVEST_DURATION_LOOPS;
    static double GAS_APPROACH_DOCKING_LOOPS;
    static double GAS_ENTRY_SPEED_FRACTION;

    static double STEERING_FORCE_CONSTANT   ;
    static double STEERING_INTERACTION_RADIUS;
    static double RETURN_STEERING_FORCE_CONSTANT;


    static void setGasHarvestDurationLoops(double loops) {
        GAS_HARVEST_DURATION_LOOPS = loops;
    }

    static void resetGasHarvestDuration() {
        GAS_HARVEST_DURATION_LOOPS = PhysicsConfigLoader.load().gas().harvestDurationLoops();
    }

    static void setGasApproachDockingLoops(double loops) {
        GAS_APPROACH_DOCKING_LOOPS = loops;
    }

    static void resetGasApproachDocking() {
        GAS_APPROACH_DOCKING_LOOPS = PhysicsConfigLoader.load().gas().approachDockingLoops();
    }

    static double ARRIVAL_THRESHOLD;
    static final double MAX_SPEED         = io.quarkmind.domain.SC2Data.unitSpeed(io.quarkmind.domain.UnitType.PROBE);
    static double ACCELERATION           ;
    static double DECELERATION           ;
    static double PATCH_DOCKING_OVERHEAD_LOOPS;
    static double INITIAL_WORKER_STAGGER_LOOPS;
    static double COLLISION_SPEED_FACTOR      ;
    static double APPROACH_ANIMATION_LOOPS     ;
    static double POST_PICKUP_LOOPS;


    static double REROUTE_THRESHOLD_LOOPS      ;
    static float  MINERAL_PATCH_OBSTACLE_RADIUS;

    static {
        configure(PhysicsConfigLoader.load());
    }


    static final double LOOP_DURATION     = 1.0 / io.quarkmind.domain.SC2Data.GAME_LOOPS_PER_SECOND;
    static final int    LOOPS_PER_TICK    = io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;

    static void configure(PhysicsConfig config) {
        COLLISION_RADIUS              = config.worker().collisionRadius();
        COLLISION_DIAMETER            = COLLISION_RADIUS * 2;
        MINERAL_CARGO                 = config.minerals().cargo();
        RICH_MINERAL_CARGO            = config.minerals().richCargo();
        MINING_DURATION_LOOPS         = config.minerals().miningDurationLoops();
        GAS_CARGO                     = config.gas().cargo();
        GAS_HARVEST_DURATION_LOOPS    = config.gas().harvestDurationLoops();
        GAS_APPROACH_DOCKING_LOOPS    = config.gas().approachDockingLoops();
        GAS_ENTRY_SPEED_FRACTION      = config.gas().entrySpeedFraction();
        STEERING_FORCE_CONSTANT        = config.steering().forceConstant();
        RETURN_STEERING_FORCE_CONSTANT = config.steering().returnForceConstant();
        STEERING_INTERACTION_RADIUS    = config.steering().interactionRadius();
        ARRIVAL_THRESHOLD             = config.worker().arrivalThreshold();
        ACCELERATION                  = config.worker().acceleration();
        DECELERATION                  = config.worker().deceleration();
        DEPOSIT_DURATION_LOOPS        = config.worker().depositDurationLoops();
        PATCH_DOCKING_OVERHEAD_LOOPS  = config.minerals().patchDockingOverheadLoops();
        INITIAL_WORKER_STAGGER_LOOPS  = config.worker().initialStaggerLoops();
        COLLISION_SPEED_FACTOR        = config.steering().collisionSpeedFactor();
        APPROACH_ANIMATION_LOOPS      = config.steering().approachAnimationLoops();
        POST_PICKUP_LOOPS             = config.worker().postPickupLoops();
        REROUTE_THRESHOLD_LOOPS       = config.steering().rerouteThresholdLoops();
        MINERAL_PATCH_OBSTACLE_RADIUS = config.minerals().obstacleRadius();
        MineralPatch.PATCH_DISTANCE   = config.minerals().patchDistance();

        WorkerSimulation.GAS_DEPOSIT_LOCK_LOOPS            = config.gas().depositLockLoops();
        WorkerSimulation.GAS_DEPOSIT_CONGESTION_PER_WORKER = config.gas().depositCongestionPerWorker();
    }

    static void resetToDefaults() {
        configure(PhysicsConfigLoader.load());
        WorkerSimulation.resetToDefaults();
    }


    final String tag;
    Point2d position;
    WorkerTask task;
    int baseIndex;

    Point2d targetPosition;
    MineralPatch assignedPatch;
    GasSlot assignedGasSlot;
    double cargo;
    double phaseEndLoop;
    double scoutReturnLoop;
    double currentSpeed;
    double walkStartLoop;
    double waitingSinceLoop;
    double geyserWaitStartLoop = -1;
    Point2d gasEntryPosition;
    double cumulativeDeflection;
    double walkToPatchAccum;
    double walkToBaseAccum;


    java.util.Deque<io.quarkmind.domain.Point2d> waypoints;


    SimulatedWorker(String tag, Point2d position, int baseIndex) {
        this.tag = tag;
        this.position = position;
        this.baseIndex = baseIndex;
        this.task = WorkerTask.IDLE;
    }

    boolean isAtTarget() {
        return targetPosition != null
                && position.distanceTo(targetPosition) <= ARRIVAL_THRESHOLD;
    }

    @Override
    public void setWaypoints(java.util.Deque<io.quarkmind.domain.Point2d> waypoints) {
        this.waypoints = waypoints;
        this.cumulativeDeflection = 0;
        if (waypoints != null && !waypoints.isEmpty()) {
            this.targetPosition = waypoints.poll();
            this.currentSpeed   = 0;
        }
    }

    boolean isAtFinalTarget() {
        return isAtTarget() && (waypoints == null || waypoints.isEmpty());
    }

    void advanceWaypoint() {
        if (waypoints != null && !waypoints.isEmpty()) {
            this.targetPosition = waypoints.poll();
        }
    }

    void clearWaypoints() {
        this.waypoints = null;
    }


    @Override
    public String tag()                         {return tag;}

    @Override
    public Point2d position()                   {return position;}

    @Override
    public void setPosition(Point2d p)          {this.position = p;}

    @Override
    public double collisionRadius()             {return COLLISION_RADIUS;}

    @Override
    public double maxSpeed()                    {return MAX_SPEED;}

    @Override
    public double acceleration()                {return ACCELERATION;}

    @Override
    public double deceleration()                {return DECELERATION;}

    @Override
    public boolean isStatic()                   {return false;}

    @Override
    public double arrivalThreshold()            {return ARRIVAL_THRESHOLD;}

    @Override
    public double currentSpeed()                {return currentSpeed;}

    @Override
    public void setCurrentSpeed(double s)       {this.currentSpeed = s;}

    @Override
    public Point2d target()                     {return targetPosition;}

    @Override
    public void setTarget(Point2d t)            {this.targetPosition = t;}

    @Override
    public java.util.Deque<Point2d> waypoints() {return waypoints;}

    @Override
    public Point2d destination()                {return null;}

    @Override
    public void setDestination(Point2d d)       { /* workers don't use destination */ }


    static double discreteStopDist(double speed, double decel, double loopDuration) {
        double stopDist = 0;
        double delta    = decel * loopDuration;
        double v        = speed;
        while (v > 0) {
            v = Math.max(0, v - delta);
            stopDist += v * loopDuration;
        }
        return stopDist;
    }

    void moveToward() {moveLoops(LOOPS_PER_TICK);}

    int moveLoops(int loops) {
        if (targetPosition == null) {return loops;}
        for (int loop = 0; loop < loops; loop++) {
            double dist = position.distanceTo(targetPosition);
            boolean isFinalTarget = waypoints == null || waypoints.isEmpty();
            if (dist <= ARRIVAL_THRESHOLD) {
                position = targetPosition;
                if (isFinalTarget) currentSpeed = 0;
                return loop;
            }
            if (isFinalTarget) {
                if (dist <= discreteStopDist(currentSpeed, DECELERATION, LOOP_DURATION)) {
                    currentSpeed = Math.max(0, currentSpeed - DECELERATION * LOOP_DURATION);
                } else if (currentSpeed < MAX_SPEED) {
                    currentSpeed = Math.min(MAX_SPEED, currentSpeed + ACCELERATION * LOOP_DURATION);
                }
            } else {
                if (currentSpeed < MAX_SPEED) {
                    currentSpeed = Math.min(MAX_SPEED, currentSpeed + ACCELERATION * LOOP_DURATION);
                }
            }
            double stepDist = currentSpeed * LOOP_DURATION;
            if (stepDist <= 0) {continue;}
            if (stepDist >= dist) {
                position = targetPosition;
                if (isFinalTarget) currentSpeed = 0;
                return loop + 1;
            }
            float dx    = targetPosition.x() - position.x();
            float dy    = targetPosition.y() - position.y();
            float ratio = (float) (stepDist / dist);
            position = new Point2d(
                    position.x() + dx * ratio,
                    position.y() + dy * ratio
            );
        }
        return loops;
    }

    boolean moveOneLoop() {
        if (targetPosition == null) {return false;}
        double dist = position.distanceTo(targetPosition);
        boolean isFinalTarget = waypoints == null || waypoints.isEmpty();
        if (dist <= ARRIVAL_THRESHOLD) {
            position = targetPosition;
            if (isFinalTarget) currentSpeed = 0;
            return true;
        }
        if (isFinalTarget) {
            if (dist <= discreteStopDist(currentSpeed, DECELERATION, LOOP_DURATION)) {
                currentSpeed = Math.max(0, currentSpeed - DECELERATION * LOOP_DURATION);
            } else if (currentSpeed < MAX_SPEED) {
                currentSpeed = Math.min(MAX_SPEED, currentSpeed + ACCELERATION * LOOP_DURATION);
            }
        } else {
            if (currentSpeed < MAX_SPEED) {
                currentSpeed = Math.min(MAX_SPEED, currentSpeed + ACCELERATION * LOOP_DURATION);
            }
        }
        double stepDist = currentSpeed * LOOP_DURATION;
        if (stepDist <= 0) {return false;}
        if (stepDist >= dist) {
            position = targetPosition;
            if (isFinalTarget) currentSpeed = 0;
            return true;
        }
        float dx    = targetPosition.x() - position.x();
        float dy    = targetPosition.y() - position.y();
        float ratio = (float) (stepDist / dist);
        position = new Point2d(position.x() + dx * ratio, position.y() + dy * ratio);
        return false;
    }


    static double DEPOSIT_DURATION_LOOPS;

    static void setDepositDurationLoops(double loops) {
        DEPOSIT_DURATION_LOOPS = loops;
    }

    static void resetDepositDuration() {
        DEPOSIT_DURATION_LOOPS = PhysicsConfigLoader.load().worker().depositDurationLoops();
    }
}
