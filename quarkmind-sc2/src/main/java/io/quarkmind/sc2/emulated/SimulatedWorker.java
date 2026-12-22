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
    int currentSpeed;  // legacy — derived from velocity vector for callers
    int velXFp, velYFp; // per-loop velocity vector in fp (IS the displacement)
    double walkStartLoop;
    double waitingSinceLoop;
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
        outlineHwFp = outlineHhFp = outlineRadiusFp = outlineChamferFp = 0;
    }

    static final int BOX_INFLATE_FP    = SC2Fixed.fromString("0.223");
    static final int WAYPOINT_SHIFT_FP = SC2Fixed.fromString("0.3125");
    int[][] neighbourBoxesFp;

    void setNeighbourBoxes(int[][] boxes) {
        this.neighbourBoxesFp = boxes;
    }

    int[] computeAim(int posX, int posY) {
        if (neighbourBoxesFp == null || neighbourBoxesFp.length == 0) {
            return new int[]{targetXFp, targetYFp};
        }
        if (!lineHitsAnyBox(posX, posY, targetXFp, targetYFp)) {
            return new int[]{targetXFp, targetYFp};
        }
        return findWaypointAim(posX, posY);
    }

    private boolean lineHitsAnyBox(int x0, int y0, int x1, int y1) {
        for (int[] box : neighbourBoxesFp) {
            if (lineHitsBox(x0, y0, x1, y1, box[0], box[1], box[2], box[3])
                && !insideBox(x0, y0, box)) {
                return true;
            }
        }
        return false;
    }

    private static boolean insideBox(int px, int py, int[] box) {
        return SC2Fixed.abs(px - box[0]) <= box[2] && SC2Fixed.abs(py - box[1]) <= box[3];
    }

    private static boolean lineHitsBox(int x0, int y0, int x1, int y1, int cx, int cy, int hw, int hh) {
        int   dx    = x1 - x0, dy = y1 - y0;
        float invDx = dx != 0 ? 1.0f / dx : Float.MAX_VALUE;
        float invDy = dy != 0 ? 1.0f / dy : Float.MAX_VALUE;
        float t1x   = (cx - hw - x0) * invDx;
        float t2x   = (cx + hw - x0) * invDx;
        float t1y   = (cy - hh - y0) * invDy;
        float t2y   = (cy + hh - y0) * invDy;
        float tmin  = Math.max(Math.min(t1x, t2x), Math.min(t1y, t2y));
        float tmax  = Math.min(Math.max(t1x, t2x), Math.max(t1y, t2y));
        return tmax >= tmin && tmax > 0 && tmin < 1;
    }

    private int[] findWaypointAim(int posX, int posY) {
        int bestX    = targetXFp, bestY = targetYFp;
        int bestDist = Integer.MAX_VALUE;

        for (int[] box : neighbourBoxesFp) {
            int hw = box[2] - BOX_INFLATE_FP;
            int hh = box[3] - BOX_INFLATE_FP;
            int[][] corners = {
                    {box[0] - hw, box[1] - hh}, {box[0] + hw, box[1] - hh},
                    {box[0] - hw, box[1] + hh}, {box[0] + hw, box[1] + hh}
            };
            for (int[] c : corners) {
                int[][] shifts = {
                        {c[0] + WAYPOINT_SHIFT_FP, c[1]}, {c[0] - WAYPOINT_SHIFT_FP, c[1]},
                        {c[0], c[1] + WAYPOINT_SHIFT_FP}, {c[0], c[1] - WAYPOINT_SHIFT_FP}
                };
                for (int[] wp : shifts) {
                    if (isInsideAnyBox(wp[0], wp[1])) {continue;}
                    if (lineHitsAnyBox(posX, posY, wp[0], wp[1])) {continue;}
                    boolean wpInsideOutline = isInsideTargetOutline(wp[0], wp[1]);
                    if (!wpInsideOutline && lineHitsAnyBox(wp[0], wp[1], targetXFp, targetYFp)) {continue;}
                    int d1    = euclideanDist(posX, posY, wp[0], wp[1]);
                    int d2    = wpInsideOutline ? 0 : euclideanDist(wp[0], wp[1], targetXFp, targetYFp);
                    int total = d1 + d2;
                    if (total < bestDist) {
                        bestDist = total;
                        bestX    = wp[0];
                        bestY    = wp[1];
                    }
                }
            }
        }
        return new int[]{bestX, bestY};
    }

    private boolean isInsideAnyBox(int px, int py) {
        for (int[] box : neighbourBoxesFp) {
            if (insideBox(px, py, box)) {return true;}
        }
        return false;
    }

    private static int euclideanDist(int x0, int y0, int x1, int y1) {
        int dx = x1 - x0, dy = y1 - y0;
        return SC2Math.sqrt(SC2Fixed.mul(dx, dx) + SC2Fixed.mul(dy, dy));
    }

    private boolean isInsideTargetOutline(int px, int py) {
        int dx    = SC2Fixed.abs(px - targetXFp);
        int dy    = SC2Fixed.abs(py - targetYFp);
        int hwEff = outlineHwFp + outlineRadiusFp;
        int hhEff = outlineHhFp + outlineRadiusFp;
        return dx <= hwEff && dy <= hhEff;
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

    @Override
    public void setWaypoints(java.util.Deque<io.quarkmind.domain.Point2d> waypoints) {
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
            int outlineDist = outlineDistAlongRay(posXFp, posYFp);
            gapFp = distFp - outlineDist;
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

        // Accel/brake decision
        int op;
        if (hasOutline) {
            op = (80L * gapFp <= (long) speedPerLoop * speedPerLoop) ? -1 : 1;
        } else {
            op = gapFp <= stopDistVB(speedPerLoop) ? -1 : 1;
        }

        // Velocity-blend step: aim may differ from target (back-row waypoint)
        int[] aim = computeAim(posXFp, posYFp);
        int aimToX = aim[0] - posXFp;
        int aimToY = aim[1] - posYFp;
        int[] v = VelocityBlend.step(velXFp, velYFp, aimToX, aimToY, op);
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
            int newOutlineDist = outlineDistAlongRay(posXFp, posYFp);
            int newToX         = targetXFp - posXFp;
            int newToY         = targetYFp - posYFp;
            int newDist        = SC2Math.sqrt(SC2Fixed.mul(newToX, newToX) + SC2Fixed.mul(newToY, newToY));
            if (newDist <= newOutlineDist) {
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

    int outlineDistAlongRay(int fromXFp, int fromYFp) {
        if (outlineChamferFp > 0) {
            int[] edgePt = WorkerSimulation.depositEdgePointFp(
                    targetXFp, targetYFp, fromXFp, fromYFp,
                    outlineHwFp, outlineHhFp, outlineRadiusFp, outlineChamferFp);
            int edx = edgePt[0] - targetXFp;
            int edy = edgePt[1] - targetYFp;
            return SC2Math.sqrt(SC2Fixed.mul(edx, edx) + SC2Fixed.mul(edy, edy));
        }

        int dx  = fromXFp - targetXFp;
        int dy  = fromYFp - targetYFp;
        int adx = SC2Fixed.abs(dx);
        int ady = SC2Fixed.abs(dy);
        if (adx < 41 && ady < 41) {return 0;}

        int hwEff = outlineHwFp + outlineRadiusFp;
        int hhEff = outlineHhFp + outlineRadiusFp;
        int tx    = adx > 4 ? SC2Fixed.div(hwEff, adx) : Integer.MAX_VALUE;
        int ty    = ady > 4 ? SC2Fixed.div(hhEff, ady) : Integer.MAX_VALUE;
        int t     = Math.min(tx, ty);

        int edx = SC2Fixed.mul(adx, t);
        int edy = SC2Fixed.mul(ady, t);

        if (edx > outlineHwFp && edy > outlineHhFp) {
            long fadx = adx, fady = ady, fhw = outlineHwFp, fhh = outlineHhFp, fr = outlineRadiusFp;
            long a64  = fadx * fadx + fady * fady;
            long b64  = fadx * fhw + fady * fhh;
            long c64  = fhw * fhw + fhh * fhh - fr * fr;
            long disc = b64 * b64 - a64 * c64;
            if (disc >= 0) {
                long sqrtDisc = (long) Math.sqrt((double) disc);
                while (sqrtDisc * sqrtDisc > disc) {sqrtDisc--;}
                while ((sqrtDisc + 1) * (sqrtDisc + 1) <= disc) {sqrtDisc++;}
                long tNumer  = b64 + sqrtDisc;
                int  tCorner = (int) (tNumer * 4096 / a64);
                if (tCorner > 0 && tCorner < t) {
                    int cedx = SC2Fixed.mul(adx, tCorner);
                    int cedy = SC2Fixed.mul(ady, tCorner);
                    return SC2Math.sqrt(SC2Fixed.mul(cedx, cedx) + SC2Fixed.mul(cedy, cedy));
                }
            }
        }

        return SC2Math.sqrt(SC2Fixed.mul(edx, edx) + SC2Fixed.mul(edy, edy));
    }


    static double DEPOSIT_DURATION_LOOPS;

    static void setDepositDurationLoops(double loops) {
        DEPOSIT_DURATION_LOOPS = loops;
    }

    static void resetDepositDuration() {
        DEPOSIT_DURATION_LOOPS = PhysicsConfigLoader.load().worker().depositDurationLoops();
    }
}
