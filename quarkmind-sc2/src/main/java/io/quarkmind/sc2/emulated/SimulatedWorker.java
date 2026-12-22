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
        setNeighbourBoxes(null);   // boxes belong to the outlined target; stale ones would steer later walks
        outlineHwFp = outlineHhFp = outlineRadiusFp = outlineChamferFp = 0;
    }

    static final int BOX_INFLATE_FP    = SC2Fixed.fromString("0.223");
    static final int WAYPOINT_SHIFT_FP = SC2Fixed.fromString("0.3125");
    int[][] neighbourBoxesFp;

    private int[][] waypointsFp;     // {x, y}, rebuilt when boxes, target or outline change
    private long[]  waypointCostFp;  // shortest clear distance waypoint -> target footprint
    private int[]   cornerPartner;   // other waypoint of the same corner when the route goes there without a clear line; else -1
    private int     roundingCorner = -1;
    private int     routedTargetX, routedTargetY;

    void setNeighbourBoxes(int[][] boxes) {
        this.neighbourBoxesFp = boxes;
        this.waypointsFp      = null;
        this.roundingCorner   = -1;
    }

    int[] computeAim(int posX, int posY) {
        int[] target = {targetXFp, targetYFp};
        if (neighbourBoxesFp == null || neighbourBoxesFp.length == 0 || clearToTarget(posX, posY)) {
            roundingCorner = -1;
            return target;
        }
        if (waypointsFp == null || routedTargetX != targetXFp || routedTargetY != targetYFp) {
            buildWaypoints();
        }
        if (roundingCorner >= 0) {
            int[] wp = waypointsFp[roundingCorner];
            if (euclideanDist(posX, posY, wp[0], wp[1]) > VelocityBlend.CAP) {return wp;}
            roundingCorner = -1;
        }
        int   best     = -1;
        long  bestCost = Long.MAX_VALUE;
        for (int i = 0; i < waypointsFp.length; i++) {
            int[] wp = waypointsFp[i];
            if (waypointCostFp[i] == Long.MAX_VALUE || (wp[0] == posX && wp[1] == posY)
                || lineHitsAnyBox(posX, posY, wp[0], wp[1])) {continue;}
            long cost = euclideanDist(posX, posY, wp[0], wp[1]) + waypointCostFp[i];
            if (cost < bestCost) {
                bestCost = cost;
                best     = i;
            }
        }
        if (best < 0) {return target;}
        // The partner behind the corner is out of sight from here: without this the worker circles the first waypoint.
        int[] wp = waypointsFp[best];
        if (cornerPartner[best] >= 0 && euclideanDist(posX, posY, wp[0], wp[1]) <= VelocityBlend.CAP) {
            roundingCorner = cornerPartner[best];
            return waypointsFp[roundingCorner];
        }
        return wp;
    }

    /** Corner waypoints, each with its shortest clear distance to the target (may pass other waypoints). */
    private void buildWaypoints() {
        java.util.List<int[]> wps     = new java.util.ArrayList<>();
        java.util.List<int[]> corners = new java.util.ArrayList<>();   // corner each waypoint belongs to
        for (int[] box : neighbourBoxesFp) {
            int hw = box[2] - BOX_INFLATE_FP, hh = box[3] - BOX_INFLATE_FP;
            for (int sx = -1; sx <= 1; sx += 2) {
                for (int sy = -1; sy <= 1; sy += 2) {
                    int     cx   = box[0] + sx * hw, cy = box[1] + sy * hh;
                    int[][] pair = {{cx + sx * WAYPOINT_SHIFT_FP, cy}, {cx, cy + sy * WAYPOINT_SHIFT_FP}};
                    for (int[] wp : pair) {
                        if (!isInsideAnyBox(wp[0], wp[1])) {
                            wps.add(wp);
                            corners.add(pair[0]);
                        }
                    }
                }
            }
        }
        int n = wps.size();
        waypointsFp    = wps.toArray(new int[0][]);
        waypointCostFp = new long[n];
        cornerPartner  = new int[n];
        java.util.Arrays.fill(cornerPartner, -1);
        roundingCorner = -1;
        for (int i = 0; i < n; i++) {
            int[] w = waypointsFp[i], e = footprintEntry(w[0], w[1]);
            waypointCostFp[i] = clearToTarget(w[0], w[1]) ? euclideanDist(w[0], w[1], e[0], e[1]) : Long.MAX_VALUE;
        }
        for (boolean changed = true; changed; ) {
            changed = false;
            for (int i = 0; i < n; i++) {
                for (int k = 0; k < n; k++) {
                    if (i == k || waypointCostFp[k] == Long.MAX_VALUE) {continue;}
                    int[] a = waypointsFp[i], b = waypointsFp[k];
                    long  c = euclideanDist(a[0], a[1], b[0], b[1]) + waypointCostFp[k];
                    // The two waypoints of one corner are always linked: that is how SC2 workers round it.
                    boolean clear  = !lineHitsAnyBox(a[0], a[1], b[0], b[1]);
                    boolean linked = clear || corners.get(i) == corners.get(k);
                    if (c < waypointCostFp[i] && linked) {
                        waypointCostFp[i] = c;
                        cornerPartner[i]  = clear ? -1 : k;
                        changed           = true;
                    }
                }
            }
        }
        routedTargetX = targetXFp;
        routedTargetY = targetYFp;
    }

    private boolean clearToTarget(int x, int y) {
        int[] e = footprintEntry(x, y);
        return !lineHitsAnyBox(x, y, e[0], e[1]);
    }

    /** Where the line from (x, y) to the target centre enters the target's own footprint. */
    private int[] footprintEntry(int x, int y) {
        long dx = x - targetXFp, dy = y - targetYFp, ax = Math.abs(dx), ay = Math.abs(dy);
        if (ax <= outlineHwFp && ay <= outlineHhFp) {return new int[]{x, y};}
        return ax * outlineHhFp >= ay * outlineHwFp
               ? new int[]{targetXFp + (int) (dx * outlineHwFp / ax), targetYFp + (int) (dy * outlineHwFp / ax)}
               : new int[]{targetXFp + (int) (dx * outlineHhFp / ay), targetYFp + (int) (dy * outlineHhFp / ay)};
    }

    private boolean lineHitsAnyBox(int x0, int y0, int x1, int y1) {
        for (int[] box : neighbourBoxesFp) {
            if (!insideBox(x0, y0, box) && lineHitsBox(x0, y0, x1, y1, box)) {return true;}
        }
        return false;
    }

    private static boolean insideBox(int px, int py, int[] box) {
        return SC2Fixed.abs(px - box[0]) < box[2] && SC2Fixed.abs(py - box[1]) < box[3];
    }

    /** Exact integer segment/box overlap (separating axes); touching an edge is not a hit. */
    private static boolean lineHitsBox(int x0, int y0, int x1, int y1, int[] box) {
        long ex = x1 - x0, ey = y1 - y0;
        long mx = (long) x0 + x1 - 2L * box[0], my = (long) y0 + y1 - 2L * box[1];
        long ax = Math.abs(ex), ay = Math.abs(ey);
        return Math.abs(mx) < 2L * box[2] + ax
               && Math.abs(my) < 2L * box[3] + ay
               && Math.abs(ex * my - ey * mx) < 2L * (box[3] * ax + box[2] * ay);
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
    public void setTarget(Point2d t)            {
        this.targetPosition = t;
        syncTargetFpFromPosition();
    }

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

    /** Distance SC2 reserves for stopping, from the speed the worker would have after one more accelerating loop. */
    static int stopDistFp(int speedPerLoop) {
        int next = Math.min(VelocityBlend.CAP, speedPerLoop + VelocityBlend.ACCEL);
        return (next - VelocityBlend.ACCEL) * (next / VelocityBlend.ACCEL) / 2;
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

        // Accel/brake decision
        int op;
        if (hasOutline) {
            op = gapFp <= stopDistFp(speedPerLoop) ? -1 : 1;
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
