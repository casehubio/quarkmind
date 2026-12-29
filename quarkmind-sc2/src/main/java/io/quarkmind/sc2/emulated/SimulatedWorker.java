package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;

/** A worker. It moves only by {@link #moveOneLoop}; the physics engine moves army units and does not know workers (#897). */
class SimulatedWorker {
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
    /** Distance in fp at which a worker goes into the gas building, from entrySpeedFraction, speed and deceleration in config. */
    static int    GAS_ENTRY_DIST_FP;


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
    static int    ARRIVAL_THRESHOLD_FP;
    static final double MAX_SPEED         = io.quarkmind.domain.SC2Data.unitSpeed(io.quarkmind.domain.UnitType.PROBE);
    static double ACCELERATION           ;
    static double DECELERATION           ;
    static double POST_PICKUP_LOOPS;
    static double APPROACH_ANIMATION_LOOPS     ;


    static double REROUTE_THRESHOLD_LOOPS      ;
    static float  MINERAL_PATCH_OBSTACLE_RADIUS;

    static {
        configure(PhysicsConfigLoader.load());
    }


    static final double LOOP_DURATION     = 1.0 / io.quarkmind.domain.SC2Data.GAME_LOOPS_PER_SECOND;
    static final int    LOOPS_PER_TICK    = io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;
    // The next four are left over from an older model. The walk does not use them: its speed and
    // acceleration are VelocityBlend.CAP and VelocityBlend.ACCEL (720 and 40 fp per loop, #895).
    /** Acceleration per game loop in fp, from config worker.acceleration. No effect on the walk. */
    static int ACCEL_STEP_FP;
    /** Same as ACCEL_STEP_FP. Used only by {@link #discreteStopDistFp}. No effect on the walk. */
    static int DECEL_STEP_FP;
    /** Probe speed in fp per second, from config worker.speed. No effect on the walk. */
    static int MAX_SPEED_FP;
    /** 1/GAME_LOOPS_PER_SECOND in fp (182). Used only by {@link #discreteStopDistFp}. No effect on the walk. */
    static final int DT_FP = SC2Fixed.div(SC2Fixed.ONE, SC2Fixed.fromString(String.valueOf(io.quarkmind.domain.SC2Data.GAME_LOOPS_PER_SECOND)));


    static final int FIXED_FRAC_BITS = 12;
    static final int FIXED_ONE = 1 << FIXED_FRAC_BITS;
    static final int ARR_THRESH_FP = SC2Fixed.fromString("0.07");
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

        ARRIVAL_THRESHOLD_FP = SC2Fixed.fromString(String.valueOf(config.worker().arrivalThreshold()));
        int gasEntrySpeedFp  = SC2Fixed.mul(SC2Fixed.fromString(String.valueOf(config.gas().entrySpeedFraction())), MAX_SPEED_FP);
        GAS_ENTRY_DIST_FP    = SC2Fixed.div(SC2Fixed.mul(gasEntrySpeedFp, gasEntrySpeedFp), 2 * SC2Fixed.fromString(String.valueOf(config.worker().deceleration())));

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
    int currentSpeed;  // legacy — derived from velocity vector for callers
    int velXFp, velYFp; // per-loop velocity vector in fp (IS the displacement)
    boolean braking;
    double walkStartLoop;
    double waitingSinceLoop;
    double landedLoop;      // when it last arrived at a patch
    double handledLoop;     // the last loop on which it had its turn
    double geyserWaitStartLoop = -1;
    Point2d gasEntryPosition;
    double walkToPatchAccum;
    double walkToBaseAccum;


    java.util.Deque<io.quarkmind.domain.Point2d> waypoints;
    int                                          outlineHwFp, outlineHhFp, outlineRadiusFp, outlineChamferFp;

    void setOutline(int hw, int hh, int radius, int chamfer) {
        this.outlineHwFp      = hw;
        this.outlineHhFp      = hh;
        this.outlineRadiusFp  = radius;
        this.outlineChamferFp = chamfer;
    }

    void clearOutline() {
        setPath(null);   // the path belongs to the outlined target; a stale one would steer later walks
        outlineHwFp = outlineHhFp = outlineRadiusFp = outlineChamferFp = 0;
    }

    private static final int[][] NO_BOXES = {};

    private PathFinder.Walk path;                  // null: straight to the target
    private int[][]         keptOff = NO_BOXES;    // the patches in the way: centre x, y, half width, half height

    /** Sets off for the target of {@code to}, by SC2's way there and off the patches beside it. Null: straight, past nothing. */
    void setPath(PathFinder to) {
        path    = to == null ? null : to.walk();
        keptOff = to == null ? NO_BOXES : to.patches();
    }

    /** The point to steer for: the next one of the path, or the target. */
    int[] computeAim(int posX, int posY) {
        return path == null ? new int[]{targetXFp, targetYFp} : path.aim(posX, posY, (long) velXFp * velXFp + (long) velYFp * velYFp);
    }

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

    void setWaypoints(java.util.Deque<io.quarkmind.domain.Point2d> waypoints) {
        this.waypoints = waypoints;
        if (waypoints != null && !waypoints.isEmpty()) {
            this.targetPosition = waypoints.poll();
            syncTargetFpFromPosition();
            resetVelocity(); this.currentSpeed = 0;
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


    String tag()       {return tag;}

    Point2d position() {return position;}

    Point2d target()   {return targetPosition;}

    void setTarget(Point2d t) {
        this.targetPosition = t;
        syncTargetFpFromPosition();
    }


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

    /**
     * Whether SC2 brakes on this loop (#895, rung 1i): when position + velocity * n / 2 lies inside the target's outline.
     * n is the number of loops needed to stop; a worker that is already braking counts one more. The direction to the target
     * or to a corner point plays no part. Equal to SC2 on every recorded decision towards a target (BrakeDecisionTest).
     */
    boolean brakes() {
        long loops = VelocityBlend.lengthRounded(velXFp, velYFp) / VelocityBlend.ACCEL + (braking ? 1 : 0);
        return withinOutline(Math.abs(((long) (posXFp - targetXFp) << 8) + velXFp * loops * 128),   // 1/256 fp
                             Math.abs(((long) (posYFp - targetYFp) << 8) + velYFp * loops * 128));
    }

    /** Stop distance for the velocity-blend model. Speed in fp/loop (cap 720, step 40). */
    static int stopDistVB(int speedPerLoop) {
        int s = 0;
        for (int v = speedPerLoop - VelocityBlend.ACCEL; v > 0; v -= VelocityBlend.ACCEL) {
            s += v;
        }
        return s;
    }

    /** Current speed for callers, derived from velocity vector. In tiles/second. */
    double currentSpeedFromVelocity() {
        return VelocityBlend.lengthRounded(velXFp, velYFp) / 4096.0 * io.quarkmind.domain.SC2Data.GAME_LOOPS_PER_SECOND;
    }

    void resetVelocity() {
        braking = false;
        velXFp = 0;
        velYFp = 0;
    }


    void moveToward() {moveLoops(LOOPS_PER_TICK);}

    int moveLoops(int loops) {
        for (int loop = 0; loop < loops; loop++) {
            if (moveOneLoop()) return loop;
        }
        return loops;
    }


    boolean moveOneLoop() {
        if (targetPosition == null) {return false;}
        int     toX           = targetXFp - posXFp;
        int     toY           = targetYFp - posYFp;
        int     distFp        = SC2Math.sqrt(SC2Fixed.mul(toX, toX) + SC2Fixed.mul(toY, toY));
        boolean isFinalTarget = waypoints == null || waypoints.isEmpty();

        if (distFp <= 0) {
            resetVelocity();
            currentSpeed = 0;
            return true;
        }

        boolean hasOutline   = outlineHwFp > 0 && isFinalTarget;
        int     speedPerLoop = VelocityBlend.lengthRounded(velXFp, velYFp);

        // Compute gap: distance to outline (or to target if no outline)
        int gapFp;
        if (hasOutline) {
            gapFp = gapToOutlineFp(-toX, -toY);
            if (gapFp <= 0) {
                resetVelocity();
                currentSpeed = 0;
                targetPosition = position;
                targetXFp = posXFp;
                targetYFp = posYFp;
                clearOutline();
                return true;
            }
        } else {
            gapFp = distFp;
            if (speedPerLoop <= 0 && distFp <= ARR_THRESH_FP) {
                if (isFinalTarget) {
                    resetVelocity();
                    currentSpeed = 0;
                    position     = targetPosition;
                    posXFp       = targetXFp;
                    posYFp       = targetYFp;
                }
                return true;
            }
        }

        // Add waypoint distances for non-final targets
        if (!isFinalTarget) {
            Point2d prev = targetPosition;
            for (Point2d wp : waypoints) {
                int wdx = SC2Fixed.fromFloat(wp.x() - prev.x());
                int wdy = SC2Fixed.fromFloat(wp.y() - prev.y());
                gapFp += SC2Math.sqrt(SC2Fixed.mul(wdx, wdx) + SC2Fixed.mul(wdy, wdy));
                prev = wp;
            }
        }

        // Accel/brake decision. The aim differs from the target on the way round a footprint. On the NavMesh, coming from another base, the next waypoint is the aim.
        int[] aim = isFinalTarget ? computeAim(posXFp, posYFp) : new int[]{targetXFp, targetYFp};
        int   op;
        if (hasOutline) {
            braking = brakes();
            op      = braking ? -1 : 1;
        } else {
            op = gapFp <= stopDistVB(speedPerLoop) ? -1 : 1;
        }

        int[] v = displacement(posXFp, posYFp, velXFp, velYFp, aim, op, keptOff);
        velXFp       = v[0];
        velYFp       = v[1];
        currentSpeed = SC2Fixed.fromDouble(currentSpeedFromVelocity());

        // Waypoint arrival: if we'd overshoot the immediate target, snap to it
        int stepMag = VelocityBlend.lengthRounded(velXFp, velYFp);
        if (stepMag >= distFp) {
            if (!isFinalTarget) {
                posXFp = targetXFp;
                posYFp = targetYFp;
                syncPositionFromFp();
                return true;
            }
        }

        posXFp += velXFp;
        posYFp += velYFp;
        syncPositionFromFp();

        // Post-move arrival
        if (hasOutline) {
            if (gapToOutlineFp(posXFp - targetXFp, posYFp - targetYFp) == 0) {
                resetVelocity();
                currentSpeed = 0;
                targetPosition = position;
                targetXFp = posXFp;
                targetYFp = posYFp;
                clearOutline();
                return true;
            }
        } else {
            int newToX  = targetXFp - posXFp;
            int newToY  = targetYFp - posYFp;
            int newDist = SC2Math.sqrt(SC2Fixed.mul(newToX, newToX) + SC2Fixed.mul(newToY, newToY));
            if (isFinalTarget && speedPerLoop <= 0 && newDist <= ARR_THRESH_FP) {
                resetVelocity();
                currentSpeed = 0;
                return true;
            }
        }
        return false;
    }

    /**
     * One loop of a worker at (x, y) with speed (vx, vy) that steers for {@code aim}: the way it really covers, and so its new speed.
     * The step is pushed off the boxes. A push that makes it longer than the top step: SC2 takes half of it and pushes again. Longer by
     * rounding alone: it is cut back (#916, chunks G2a and L).
     *
     * @param op +1 faster, -1 braking
     */
    static int[] displacement(int x, int y, int vx, int vy, int[] aim, int op, int[][] boxes) {
        int[] v = VelocityBlend.step(vx, vy, aim[0] - x, aim[1] - y, op), end = pushedOff(x, y, v, boxes);
        if (!java.util.Arrays.equals(v, end) && VelocityBlend.lengthRounded(end[0], end[1]) > VelocityBlend.CAP) {
            return pushedOff(x, y, new int[]{end[0] >> 1, end[1] >> 1}, boxes);
        }
        return VelocityBlend.cutBack(end[0], end[1]);
    }

    private static int[] pushedOff(int x, int y, int[] v, int[][] boxes) {
        int[] end = {x + v[0], y + v[1]};
        for (int[] box : boxes) {end = ClearancePush.outOf(end[0], end[1], box);}
        return new int[]{end[0] - x, end[1] - y};
    }



    /** Distance along the ray to the target centre until the worker is within outlineRadius of the footprint; 0 = docked. */
    int gapToOutlineFp(int dx, int dy) {
        long x = Math.abs((long) dx) << 8, y = Math.abs((long) dy) << 8;   // 1/256 fp
        if (withinOutline(x, y)) {return 0;}
        long lo = 0, hi = 1L << 20;                                        // fraction travelled towards the centre
        while (hi - lo > 1) {
            long mid = (lo + hi) >>> 1, left = (1L << 20) - mid;
            if (withinOutline((x * left) >> 20, (y * left) >> 20)) {hi = mid;} else {lo = mid;}
        }
        long dist = VelocityBlend.isqrt(x * x + y * y);
        return (int) Math.max(1, (dist * hi) >> 28);
    }

    private boolean withinOutline(long x, long y) {
        long hw = (long) outlineHwFp << 8, hh = (long) outlineHhFp << 8, c = (long) outlineChamferFp << 8, r = (long) outlineRadiusFp << 8;
        if (x <= hw && y <= hh && x + y <= hw + hh - c) {return true;}
        if (y <= hh - c) {return x - hw <= r;}
        if (x <= hw - c) {return y - hh <= r;}
        long ax = x - hw, ay = y - (hh - c), bx = x - (hw - c), by = y - hh;   // offsets from the two chamfer ends
        if (c > 0 && ay >= ax && bx >= by) {                                    // nearest point is on the 45-degree cut
            long over = x + y - (hw + hh - c);
            return over * over <= 2 * r * r;
        }
        return Math.min(ax * ax + ay * ay, bx * bx + by * by) <= r * r;
    }

    static double DEPOSIT_DURATION_LOOPS;

    static void setDepositDurationLoops(double loops) {
        DEPOSIT_DURATION_LOOPS = loops;
    }

    static void resetDepositDuration() {
        DEPOSIT_DURATION_LOOPS = PhysicsConfigLoader.load().worker().depositDurationLoops();
    }
}
