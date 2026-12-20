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
    static double POST_PICKUP_LOOPS;
    static double APPROACH_ANIMATION_LOOPS     ;


    static double REROUTE_THRESHOLD_LOOPS      ;
    static float  MINERAL_PATCH_OBSTACLE_RADIUS;

    static {
        configure(PhysicsConfigLoader.load());
    }


    static final double LOOP_DURATION     = 1.0 / io.quarkmind.domain.SC2Data.GAME_LOOPS_PER_SECOND;
    static final int    LOOPS_PER_TICK    = io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;
    /** Acceleration per game loop in fp. From config worker.acceleration / GAME_LOOPS_PER_SECOND. Proven: #883-5. */
    static int ACCEL_STEP_FP;
    /** Deceleration per game loop = ACCEL_STEP (symmetric). Proven: #883-7. */
    static int DECEL_STEP_FP;
    /** SC2 probe max speed in fp. From config worker.speed. Proven: #883-6. */
    static int MAX_SPEED_FP;
    /** Time step per game loop in fp. 1/GAME_LOOPS_PER_SECOND = 182 fp. Proven: #883-4. */
    static final int DT_FP = SC2Fixed.div(SC2Fixed.ONE, SC2Fixed.fromString(String.valueOf(io.quarkmind.domain.SC2Data.GAME_LOOPS_PER_SECOND)));


    static final int FIXED_FRAC_BITS = 12;
    static final int FIXED_ONE = 1 << FIXED_FRAC_BITS;
    // 20.12 fixed-point arithmetic is always on (SC2 uses fixed-point for all movement)

    static double toFixed(double v) {
        long fixed = (long) (v * FIXED_ONE);
        return (double) fixed / FIXED_ONE;
    }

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
        ARRIVAL_THRESHOLD             = config.worker().arrivalThreshold();
        ACCELERATION                  = config.worker().acceleration();
        DECELERATION                  = config.worker().deceleration();
        DEPOSIT_DURATION_LOOPS        = config.worker().depositDurationLoops();
        PATCH_DOCKING_OVERHEAD_LOOPS  = config.minerals().patchDockingOverheadLoops();
        INITIAL_WORKER_STAGGER_LOOPS  = config.worker().initialStaggerLoops();
        APPROACH_ANIMATION_LOOPS      = config.steering().approachAnimationLoops();
        POST_PICKUP_LOOPS             = config.worker().postPickupLoops();
        REROUTE_THRESHOLD_LOOPS       = config.steering().rerouteThresholdLoops();
        MINERAL_PATCH_OBSTACLE_RADIUS = config.minerals().obstacleRadius();
        MineralPatch.PATCH_DISTANCE   = config.minerals().patchDistance();

        WorkerSimulation.GAS_DEPOSIT_LOCK_LOOPS            = config.gas().depositLockLoops();
        WorkerSimulation.GAS_DEPOSIT_CONGESTION_PER_WORKER = config.gas().depositCongestionPerWorker();

        String glpsStr = String.valueOf(io.quarkmind.domain.SC2Data.GAME_LOOPS_PER_SECOND);
        ACCEL_STEP_FP = SC2Fixed.div(SC2Fixed.fromString(String.valueOf(config.worker().acceleration())), SC2Fixed.fromString(glpsStr));
        DECEL_STEP_FP = ACCEL_STEP_FP;
        MAX_SPEED_FP  = SC2Fixed.fromString(String.valueOf(config.worker().speed()));

        WorkerSimulation.configureGeometry(config);
    }

    static void resetToDefaults() {
        configure(PhysicsConfigLoader.load());
        WorkerSimulation.resetToDefaults();
    }


    final String tag;
    Point2d position;
    int     posXFp, posYFp;

    WorkerTask task;
    int baseIndex;

    Point2d targetPosition;
    int     targetXFp, targetYFp;

    MineralPatch assignedPatch;
    boolean rerouted;


    GasSlot assignedGasSlot;
    double cargo;
    double phaseEndLoop;
    double scoutReturnLoop;
    int currentSpeed;
    double walkStartLoop;
    double waitingSinceLoop;
    double geyserWaitStartLoop = -1;
    Point2d gasEntryPosition;
    double walkToPatchAccum;
    double walkToBaseAccum;


    java.util.Deque<io.quarkmind.domain.Point2d> waypoints;


    SimulatedWorker(String tag, Point2d position, int baseIndex) {
        this.tag       = tag;
        this.position  = position;
        this.posXFp    = SC2Fixed.fromFloat(position.x());
        this.posYFp    = SC2Fixed.fromFloat(position.y());
        this.baseIndex = baseIndex;
        this.task      = WorkerTask.IDLE;
    }

    void syncPositionFromFp() {
        position = new Point2d(SC2Fixed.toFloat(posXFp), SC2Fixed.toFloat(posYFp));
    }

    void syncFpFromPosition() {
        posXFp = SC2Fixed.fromFloat(position.x());
        posYFp = SC2Fixed.fromFloat(position.y());
    }

    void syncTargetFpFromPosition() {
        if (targetPosition != null) {
            targetXFp = SC2Fixed.fromFloat(targetPosition.x());
            targetYFp = SC2Fixed.fromFloat(targetPosition.y());
        }
    }


    boolean isAtTarget() {
        return targetPosition != null
                && position.distanceTo(targetPosition) <= ARRIVAL_THRESHOLD;
    }

    @Override
    public void setWaypoints(java.util.Deque<io.quarkmind.domain.Point2d> waypoints) {
        this.waypoints = waypoints;
        if (waypoints != null && !waypoints.isEmpty()) {
            this.targetPosition = waypoints.poll();
            syncTargetFpFromPosition();
            this.currentSpeed = 0;
        }
    }

    boolean isAtFinalTarget() {
        return isAtTarget() && (waypoints == null || waypoints.isEmpty());
    }

    void advanceWaypoint() {
        if (waypoints != null && !waypoints.isEmpty()) {
            this.targetPosition = waypoints.poll();
            syncTargetFpFromPosition();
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
    public void setPosition(Point2d p)          {this.position = p; syncFpFromPosition();}

    @Override
    public double collisionRadius() {
        return 0;
    }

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
    public double currentSpeed()                {return SC2Fixed.toDouble(currentSpeed);}

    @Override
    public void setCurrentSpeed(double s)       {this.currentSpeed = SC2Fixed.fromDouble(s);}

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
        double delta    = toFixed(decel * loopDuration);
        double v        = toFixed(speed);
        while (v > 0) {
            v = toFixed(Math.max(0, v - delta));
            stopDist += toFixed(v * loopDuration);
        }
        return stopDist;
    }

    static int discreteStopDistFp(int speedFp) {
        int stopFp = 0;
        int v      = speedFp;
        while (v > 0) {
            v = SC2Fixed.max(0, v - DECEL_STEP_FP);
            stopFp += SC2Fixed.mul(v, DT_FP);
        }
        return stopFp;
    }


    void moveToward() {moveLoops(LOOPS_PER_TICK);}

    int moveLoops(int loops) {
        if (targetPosition == null) {return loops;}
        int arrThreshFp = SC2Fixed.fromString("0.07");
        for (int loop = 0; loop < loops; loop++) {
            int     posXFp        = SC2Fixed.fromFloat(position.x());
            int     posYFp        = SC2Fixed.fromFloat(position.y());
            int     tgtXFp        = SC2Fixed.fromFloat(targetPosition.x());
            int     tgtYFp        = SC2Fixed.fromFloat(targetPosition.y());
            int     dxFp          = tgtXFp - posXFp;
            int     dyFp          = tgtYFp - posYFp;
            int     distFp        = SC2Math.sqrt(SC2Fixed.mul(dxFp, dxFp) + SC2Fixed.mul(dyFp, dyFp));
            boolean isFinalTarget = waypoints == null || waypoints.isEmpty();

            if (currentSpeed <= 0 && distFp <= arrThreshFp) {
                if (isFinalTarget) {
                    currentSpeed = 0;
                    position     = targetPosition;
                }
                return loop;
            }
            if (isFinalTarget) {
                if (distFp <= discreteStopDistFp(currentSpeed)) {
                    currentSpeed = SC2Fixed.max(0, currentSpeed - DECEL_STEP_FP);
                } else if (currentSpeed < MAX_SPEED_FP) {
                    currentSpeed = SC2Fixed.min(MAX_SPEED_FP, currentSpeed + ACCEL_STEP_FP);
                }
            } else {
                if (currentSpeed < MAX_SPEED_FP) {
                    currentSpeed = SC2Fixed.min(MAX_SPEED_FP, currentSpeed + ACCEL_STEP_FP);
                }
            }
            int stepFp = SC2Fixed.mul(currentSpeed, DT_FP);
            if (stepFp <= 0) {
                if (isFinalTarget && distFp <= arrThreshFp) {
                    currentSpeed = 0;
                    return loop;
                }
                continue;
            }
            if (stepFp >= distFp) {
                if (!isFinalTarget) {
                    position = targetPosition;
                    return loop + 1;
                }
                // Overshoot: take full step past target, zero speed.
                // Next iteration catches arrival via speed-zero check.
                int fracFp  = SC2Fixed.div(stepFp, distFp);
                int moveXFp = SC2Fixed.mul(dxFp, fracFp);
                int moveYFp = SC2Fixed.mul(dyFp, fracFp);
                position     = new Point2d(
                        SC2Fixed.toFloat(posXFp + moveXFp),
                        SC2Fixed.toFloat(posYFp + moveYFp));
                currentSpeed = 0;
                continue;
            }
            // F+Dock direction decomposition
            int fracFp  = SC2Fixed.div(stepFp, distFp);
            int moveXFp = SC2Fixed.mul(dxFp, fracFp);
            int moveYFp = SC2Fixed.mul(dyFp, fracFp);
            position = new Point2d(
                    SC2Fixed.toFloat(posXFp + moveXFp),
                    SC2Fixed.toFloat(posYFp + moveYFp));
        }
        return loops;
    }

    boolean moveOneLoop() {
        if (targetPosition == null) {return false;}
        int     tgtXFp        = targetXFp;
        int     tgtYFp        = targetYFp;
        int     dxFp          = tgtXFp - posXFp;
        int     dyFp          = tgtYFp - posYFp;
        int     distFp        = SC2Math.sqrt(SC2Fixed.mul(dxFp, dxFp) + SC2Fixed.mul(dyFp, dyFp));
        boolean isFinalTarget = waypoints == null || waypoints.isEmpty();

        int totalRemFp = distFp;
        if (!isFinalTarget) {
            Point2d prev = targetPosition;
            for (Point2d wp : waypoints) {
                int wdx = SC2Fixed.fromFloat(wp.x() - prev.x());
                int wdy = SC2Fixed.fromFloat(wp.y() - prev.y());
                totalRemFp += SC2Math.sqrt(SC2Fixed.mul(wdx, wdx) + SC2Fixed.mul(wdy, wdy));
                prev = wp;
            }
        }

        if (distFp <= 0) {
            currentSpeed = 0;
            return true;
        }
        int arrThreshFp = SC2Fixed.fromString("0.07");
        if (currentSpeed <= 0 && distFp <= arrThreshFp) {
            if (isFinalTarget) {
                currentSpeed = 0;
                position     = targetPosition;
                posXFp       = tgtXFp;
                posYFp       = tgtYFp;
            }
            return true;
        }
        int stopDistFp = discreteStopDistFp(currentSpeed);
        if (totalRemFp <= stopDistFp) {
            currentSpeed = SC2Fixed.max(0, currentSpeed - DECEL_STEP_FP);
        } else if (currentSpeed < MAX_SPEED_FP) {
            currentSpeed = SC2Fixed.min(MAX_SPEED_FP, currentSpeed + ACCEL_STEP_FP);
        }
        int stepFp = SC2Fixed.mul(currentSpeed, DT_FP);
        if (stepFp <= 0) {
            if (isFinalTarget && distFp <= arrThreshFp) {
                currentSpeed = 0;
                return true;
            }
            return false;
        }
        if (stepFp >= distFp) {
            if (!isFinalTarget) {
                position = targetPosition;
                posXFp   = tgtXFp;
                posYFp   = tgtYFp;
                return true;
            }
            // SC2 takes the full step past the target (overshoot).
            // Arrival is detected on the next loop via the speed-zero check.
            int fracFp  = SC2Fixed.div(stepFp, distFp);
            int moveXFp = SC2Fixed.mul(dxFp, fracFp);
            int moveYFp = SC2Fixed.mul(dyFp, fracFp);
            posXFp += moveXFp;
            posYFp += moveYFp;
            syncPositionFromFp();
            currentSpeed = 0;
            return false;
        }
        // F+Dock: frac = step/dist, moveComp = comp*frac — shared fraction
        // preserves the sub-unit magnitude seen in SC2's walk deltas
        int fracFp  = SC2Fixed.div(stepFp, distFp);
        int moveXFp = SC2Fixed.mul(dxFp, fracFp);
        int moveYFp = SC2Fixed.mul(dyFp, fracFp);
        posXFp += moveXFp;
        posYFp += moveYFp;
        syncPositionFromFp();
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
