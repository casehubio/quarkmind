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
    static double PATCH_DOCKING_OVERHEAD_LOOPS;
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
        PATCH_DOCKING_OVERHEAD_LOOPS  = config.minerals().patchDockingOverheadLoops();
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

    /**
     * Rules for walking round neighbouring patches, measured on 13105 recorded SC2 walks (physics doc §0, rung 1e):
     * a straight line is walkable when it passes every footprint at a distance of more than {@link #PATH_CLEARANCE_FP};
     * otherwise the worker steers for a point on an edge of the walking mesh, see {@link WalkingMesh}, until {@link #done} lets it
     * go. {@link #WAYPOINT_SHIFT_FP}, straight beside or above a corner, is only used when no town hall is known.
     */
    static final int PATH_CLEARANCE_FP = SC2Fixed.fromString("0.25");
    static final int WAYPOINT_SHIFT_FP = SC2Fixed.fromString("0.3125");
    /** WAYPOINT_SHIFT at 45 degrees, by the rule for all corner points: 906, as in the eight walks it was first measured on. */
    static final int DIAGONAL_SHIFT_FP = WalkingMesh.fromTheCorner(VelocityBlend.normalise(4096, 4096))[0];
    /**
     * NOT an SC2 value, a guess that has to go: a worker that starts from rest this near to a corner point does not go there first.
     * One recorded start shows such a skip (corner-s2-a, 271 fp away), and that walk is still wrong. No exact walk needs it (#898).
     */
    private static final long SKIPPED_FROM_REST_FP = 395;

    private static final int NO_ROUTE = -1, STRAIGHT = -2;

    private record Waypoint(int x, int y, int cornerX, int cornerY, boolean edgeEndsAtTarget) {
        Waypoint(int x, int y, int cornerX, int cornerY) {this(x, y, cornerX, cornerY, false);}

        /** Above or below its corner, as opposed to left or right of it. */
        boolean offsetInY() {return x == cornerX;}

        boolean sameCorner(Waypoint o) {return cornerX == o.cornerX && cornerY == o.cornerY;}
    }

    private int[][]    neighbourBoxesFp;  // footprints: centre x, y, half width, half height
    private Waypoint[] waypointsFp;       // rebuilt when boxes, target or outline change
    private int[]      nextWaypoint;      // after waypoint i: the next one, or STRAIGHT to the target
    private long[]     waypointCostFp;    // shortest walk from waypoint i to the target; MAX_VALUE when there is none
    private int[]      diagonalAfter;     // for waypoint i, beside a corner: the diagonal point of that corner, or NO_ROUTE
    private int        heading = NO_ROUTE;
    private boolean    secondTaken;       // the point after the last corner point, see nextRoundTheCorner
    private boolean    legWasClear;       // when the worker began to steer for this point; a leg round one corner is not
    private int        routedTargetX, routedTargetY;

    private int[][] townHall;   // corners of the own town hall, on the way out; null on the way home

    void setNeighbourBoxes(int[][] boxes) {setObstacles(boxes, null);}

    void setObstacles(int[][] boxes, int[][] townHall) {
        this.townHall         = townHall;
        this.neighbourBoxesFp = boxes;
        this.waypointsFp      = null;
        this.heading          = NO_ROUTE;
    }

    /**
     * The point to steer for. The route is chosen when the walk begins, and again on any loop on which the line is no longer clear:
     * rounded steps can bring it nearer to a corner. No recorded walk needs a limit to some of the loops (#898).
     */
    int[] computeAim(int posX, int posY) {
        int[] target = {targetXFp, targetYFp};
        if (neighbourBoxesFp == null || neighbourBoxesFp.length == 0 && townHall == null) {return target;}
        if (waypointsFp == null || routedTargetX != targetXFp || routedTargetY != targetYFp) {
            buildWaypoints();
        }
        int before = heading;
        if (heading == NO_ROUTE || legWasClear && !legIsClear(posX, posY)) {heading = chooseHeading(posX, posY);}
        while (heading != STRAIGHT && done(waypointsFp[heading], posX, posY)) {
            boolean last = nextWaypoint[heading] == STRAIGHT && !secondTaken && townHall != null;
            secondTaken |= last;
            heading = last ? nextRoundTheCorner(heading) : nextWaypoint[heading];
        }
        if (heading != before) {legWasClear = legIsClear(posX, posY);}
        return heading == STRAIGHT ? target : new int[]{waypointsFp[heading].x, waypointsFp[heading].y};
    }

    /**
     * After the last corner point on the way out comes the point on the next mesh edge round the same corner, one only, then the
     * target ({@code rot-p0-q25}, {@code p3rot-q25-b}, {@code like-for-like-36w-run3}, {@code -run4}). Not when that edge ends at
     * the target itself ({@code like-for-like-24w-run6} to P1 and to P7, round P2). The nexus corner has two
     * more edges that SC2 does not use; that it stores two steps of its path would explain it, but is not shown (#898).
     */
    private int nextRoundTheCorner(int from) {
        Waypoint a    = waypointsFp[from];
        // The side of the target, not the one away from the worker: it may have stepped across the first edge already.
        int      side = Long.signum(turn(a.cornerX, a.cornerY, a.x, a.y, targetXFp, targetYFp)), next = STRAIGHT;
        for (int i = 0; i < diagonalAfter.length; i++) {
            Waypoint b = waypointsFp[i];
            if (!a.sameCorner(b) || b.edgeEndsAtTarget || Long.signum(turn(a.cornerX, a.cornerY, a.x, a.y, b.x, b.y)) * side <= 0) {continue;}
            if (Long.signum(turn(a.cornerX, a.cornerY, b.x, b.y, targetXFp, targetYFp)) * side <= 0) {continue;}   // beyond the target
            if (next == STRAIGHT || Long.signum(turn(a.cornerX, a.cornerY, waypointsFp[next].x, waypointsFp[next].y, b.x, b.y)) == -side) {next = i;}
        }
        return next;
    }

    private boolean legIsClear(int posX, int posY) {
        return heading == STRAIGHT ? clear(posX, posY, targetXFp, targetYFp) : clear(posX, posY, waypointsFp[heading].x, waypointsFp[heading].y);
    }

    private int chooseHeading(int posX, int posY) {
        secondTaken = false;
        // Choosing the route, SC2 measures the whole line to the target's centre: 555 of 556 recorded starts (#895, rung 1i).
        if (clearToCentre(posX, posY)) {return STRAIGHT;}
        int  best     = STRAIGHT;
        long bestCost = Long.MAX_VALUE;
        for (int i = 0; i < waypointsFp.length; i++) {
            Waypoint wp = waypointsFp[i];
            if (waypointCostFp[i] == Long.MAX_VALUE || !clear(posX, posY, wp.x, wp.y)) {continue;}
            long cost = legLength(posX, posY, wp.x, wp.y) + waypointCostFp[i];
            if (cost < bestCost) {
                bestCost = cost;
                best     = i;
            }
        }
        if (best >= 0 && townHall != null) {best = firstRoundTheCorner(posX, posY, best);}
        return best >= 0 && diagonalAfter[best] != NO_ROUTE && passesOutside(posX, posY, waypointsFp[diagonalAfter[best]], waypointsFp[best])
               ? diagonalAfter[best] : best;
    }

    /**
     * On the way home a corner point is let go when the line to the nearest point of the nexus cuts no mesh edge between a patch's
     * corner and the point on it, see {@link #done}. That also decides a start whose line passes a corner of the nexus too close:
     * the point is chosen and let go at once. Home from P3 {@code fill-unq-q26} and {@code fill-chain-d} pass P0 at 1210 fp and go
     * round, {@code pick-p3-s1-bot1} at 1289 goes straight (#898).
     */
    private boolean openToTheNexus(int posX, int posY) {
        int[] e = nearestPointOfTheNexus(posX, posY);
        for (int i = 0; i < diagonalAfter.length; i++) {
            Waypoint wp = waypointsFp[i];
            if (Long.signum(turn(posX, posY, e[0], e[1], wp.cornerX, wp.cornerY)) * Long.signum(turn(posX, posY, e[0], e[1], wp.x, wp.y)) < 0
                && Long.signum(turn(wp.cornerX, wp.cornerY, wp.x, wp.y, posX, posY)) * Long.signum(turn(wp.cornerX, wp.cornerY, wp.x, wp.y, e[0], e[1])) < 0) {return false;}
        }
        return true;
    }

    private int[] nearestPointOfTheNexus(int posX, int posY) {
        int[][] shape  = WalkingMesh.octagon(targetXFp, targetYFp, outlineHwFp, outlineHhFp, outlineChamferFp);
        int[]   best   = null;
        long    bestSq = Long.MAX_VALUE;
        for (int i = 0; i < shape.length; i++) {
            int[] a  = shape[i], b = shape[(i + 1) % shape.length];
            long  dx = b[0] - a[0], dy = b[1] - a[1], lengthSq = dx * dx + dy * dy;
            long  along = Math.clamp((posX - a[0]) * dx + (posY - a[1]) * dy, 0, lengthSq);
            int[] p     = {a[0] + (int) (dx * along / lengthSq), a[1] + (int) (dy * along / lengthSq)};
            long  px    = p[0] - posX, py = p[1] - posY;
            if (px * px + py * py < bestSq) {
                bestSq = px * px + py * py;
                best   = p;
            }
        }
        return best;
    }

    /**
     * A corner has a point on every mesh edge that leaves it. When the straight line to one of them crosses another edge nearer
     * to the corner than that edge's own point, SC2 goes to that point first ({@code rot-p0-q25}, {@code side-8w-p3}).
     * Only on the way out: all three recorded walks home where the two differ ({@code side-5w-p3}, {@code fixunq-p3-q25-a},
     * {@code like-for-like-16w-run2} from P2) go to the cheapest point. Why is not known (#898).
     */
    private int firstRoundTheCorner(int posX, int posY, int best) {
        for (int i = 0; i < waypointsFp.length; i++) {
            Waypoint a = waypointsFp[i], b = waypointsFp[best];
            if (i == best || !a.sameCorner(b) || !clear(posX, posY, a.x, a.y)) {continue;}
            long from = turn(a.cornerX, a.cornerY, a.x, a.y, posX, posY), to = turn(a.cornerX, a.cornerY, a.x, a.y, b.x, b.y);
            if (Long.signum(from) * Long.signum(to) < 0 && !passesOutside(posX, posY, b, a)) {return firstRoundTheCorner(posX, posY, i);}
        }
        return best;
    }

    /** Whether the straight line to the diagonal point leaves the point beside the corner on the corner's side: it is not needed then. */
    private static boolean passesOutside(int posX, int posY, Waypoint diagonal, Waypoint beside) {
        long dx = diagonal.x - posX, dy = diagonal.y - posY;
        long point  = dx * (beside.y - posY) - dy * (beside.x - posX);
        long corner = dx * (beside.cornerY - posY) - dy * (beside.cornerX - posX);
        return point == 0 || point > 0 == corner > 0;
    }

    /**
     * The point on the mesh edge that crosses the target patch from the corner of a neighbour standing on its edge to the
     * patch's far corner (#895, rung 1i). Null when there is no such edge. SC2 cuts the free half of the patch, a square,
     * along this diagonal. Only when a neighbour's corner stands on the opposite edge too can the square be cut either way,
     * and then the cut runs from upper left to lower right on the map: so for P4 on the top base, not on the bottom one.
     */
    private Waypoint diagonalPoint(int cornerX, int cornerY, int awayX, int awayY) {
        int farX = targetXFp + awayX * outlineHwFp, farY = targetYFp + awayY * outlineHhFp;
        if (cornerY != targetYFp - awayY * outlineHhFp || (farX - cornerX) * awayX != 2 * outlineHhFp) {return null;}
        for (int[] box : neighbourBoxesFp) {
            boolean opposite = SC2Fixed.abs(cornerX - box[0]) == box[2] && SC2Fixed.abs(farY - box[1]) == box[3];
            if (opposite && awayX == awayY) {return null;}
        }
        return new Waypoint(cornerX + awayX * DIAGONAL_SHIFT_FP, cornerY + awayY * DIAGONAL_SHIFT_FP, cornerX, cornerY);
    }

    private boolean done(Waypoint wp, int posX, int posY) {
        long dx = wp.x - posX, dy = wp.y - posY, leftSq = dx * dx + dy * dy;
        // Nearer than the last step was long. 846 recorded switches, none against it: kept at 0.035 fp more, let go at 0.96 less.
        long stepSq = (long) velXFp * velXFp + (long) velYFp * velYFp;
        if (leftSq < (stepSq == 0 ? SKIPPED_FROM_REST_FP * SKIPPED_FROM_REST_FP : stepSq)) {return true;}
        if (nextWaypoint[heading] != STRAIGHT) {return false;}
        // At the last corner before a patch SC2 lets go within 1024 fp of the point, also when the line is not clear yet: kept at
        // 1040 and more, let go at 977 and less. Not on the way home (kept down to 397) and not when another corner follows (574).
        if (outlineChamferFp == 0 && leftSq < (long) PATH_CLEARANCE_FP * PATH_CLEARANCE_FP) {return true;}
        // Early when the way is open, on the way home as when setting off: all 309 different recorded decisions with the patches
        // clear follow it, 76 let go and 232 held on, one of them with a corner of the nexus 1035 fp from the line (#898).
        return clear(posX, posY, targetXFp, targetYFp) && (outlineChamferFp == 0 || openToTheNexus(posX, posY));
    }

    /**
     * Setting off: the whole line to the target's centre is clear, on the way home also of the nexus's own corners. Then SC2 goes
     * straight, also where {@link #openToTheNexus} says no: {@code like-for-like-36w-run3} home from P2, loop 671.
     */
    private boolean clearToCentre(int posX, int posY) {
        if (!clear(posX, posY, targetXFp, targetYFp)) {return false;}
        if (outlineChamferFp == 0) {return true;}
        for (int[] c : WalkingMesh.octagon(targetXFp, targetYFp, outlineHwFp, outlineHhFp, outlineChamferFp)) {
            if (cornerTooClose(c[0], c[1], posX, posY, targetXFp, targetYFp)) {return false;}
        }
        return true;
    }

    /** Corner waypoints, each with the shortest walk from it to the target (may pass other waypoints). */
    private void buildWaypoints() {
        java.util.List<Waypoint> wps = new java.util.ArrayList<>();
        if (townHall != null || outlineChamferFp > 0) {
            java.util.List<int[][]> obstacles = new java.util.ArrayList<>();
            for (int[] b : neighbourBoxesFp) {obstacles.add(WalkingMesh.box(b[0], b[1], b[2], b[3]));}
            if (townHall != null) {obstacles.add(townHall);}
            int[][] target = outlineChamferFp > 0 ? WalkingMesh.octagon(targetXFp, targetYFp, outlineHwFp, outlineHhFp, outlineChamferFp)
                             : WalkingMesh.box(targetXFp, targetYFp, outlineHwFp, outlineHhFp);
            for (int[] p : WalkingMesh.pointsOnTheWay(target, obstacles)) {
                wps.add(new Waypoint(p[0], p[1], p[2], p[3], p[4] == 1));
            }
        } else for (int[] box : neighbourBoxesFp) {   // no town hall known: points exactly beside and above the corners
            for (int sx = -1; sx <= 1; sx += 2) {
                for (int sy = -1; sy <= 1; sy += 2) {
                    int cx = box[0] + sx * box[2], cy = box[1] + sy * box[3];
                    wps.add(new Waypoint(cx + sx * WAYPOINT_SHIFT_FP, cy, cx, cy));
                    wps.add(new Waypoint(cx, cy + sy * WAYPOINT_SHIFT_FP, cx, cy));
                }
            }
        }
        wps.removeIf(wp -> {
            for (int[] box : neighbourBoxesFp) {
                if (closerThanClearance(wp.x, wp.y, box)) {return true;}
            }
            return townHall != null && endsTooClose(wp.x, wp.y, townHall);
        });
        int n = wps.size();
        waypointsFp    = wps.toArray(new Waypoint[0]);
        waypointCostFp = new long[n];
        nextWaypoint   = new int[n];
        heading        = NO_ROUTE;
        for (int i = 0; i < n; i++) {
            Waypoint w = waypointsFp[i];
            int[]    e = footprintEntry(w.x, w.y);
            nextWaypoint[i]   = STRAIGHT;
            waypointCostFp[i] = clearToTarget(w.x, w.y) ? legLength(w.x, w.y, e[0], e[1]) : Long.MAX_VALUE;
        }
        for (boolean changed = true; changed; ) {
            changed = false;
            for (int i = 0; i < n; i++) {
                for (int k = 0; k < n; k++) {
                    // The last leg counts only up to the target's edge, so a detour can come out shorter than an open straight way.
                    if (i == k || waypointCostFp[k] == Long.MAX_VALUE || nextWaypoint[i] == STRAIGHT && waypointCostFp[i] != Long.MAX_VALUE) {continue;}
                    Waypoint a = waypointsFp[i], b = waypointsFp[k];
                    long     c = legLength(a.x, a.y, b.x, b.y) + waypointCostFp[k];
                    // The two points of one corner are always linked: that is how SC2 workers round it.
                    if (c < waypointCostFp[i] && (a.sameCorner(b) || clear(a.x, a.y, b.x, b.y))) {
                        waypointCostFp[i] = c;
                        nextWaypoint[i]   = k;
                        changed           = true;
                    }
                }
            }
        }
        // The diagonal points come last. Only chooseHeading leads to them, from the point beside the same corner.
        java.util.List<Waypoint> all = new java.util.ArrayList<>(wps);
        diagonalAfter = new int[n];
        for (int i = 0; i < n; i++) {
            Waypoint w = waypointsFp[i];
            Waypoint d = w.offsetInY() || nextWaypoint[i] != STRAIGHT ? null
                         : diagonalPoint(w.cornerX, w.cornerY, Integer.signum(w.x - w.cornerX), Integer.signum(targetYFp - w.cornerY));
            diagonalAfter[i] = d == null ? NO_ROUTE : all.size();
            if (d != null) {all.add(d);}
        }
        waypointsFp  = all.toArray(new Waypoint[0]);
        nextWaypoint = java.util.Arrays.copyOf(nextWaypoint, all.size());
        java.util.Arrays.fill(nextWaypoint, n, all.size(), STRAIGHT);
        waypointCostFp = java.util.Arrays.copyOf(waypointCostFp, all.size());
        java.util.Arrays.fill(waypointCostFp, n, all.size(), Long.MAX_VALUE);
        routedTargetX = targetXFp;
        routedTargetY = targetYFp;
    }

    /** Measured up to the edge of the target's own footprint. Used for the way from a corner point to the target when routes are compared. */
    private boolean clearToTarget(int x, int y) {
        int[] e = footprintEntry(x, y);
        return clear(x, y, e[0], e[1]);
    }

    /** Where the line from (x, y) to the target centre enters the target's own footprint. */
    private int[] footprintEntry(int x, int y) {
        long dx = x - targetXFp, dy = y - targetYFp, ax = Math.abs(dx), ay = Math.abs(dy);
        if (ax <= outlineHwFp && ay <= outlineHhFp) {return new int[]{x, y};}
        return ax * outlineHhFp >= ay * outlineHwFp
               ? new int[]{targetXFp + (int) (dx * outlineHwFp / ax), targetYFp + (int) (dy * outlineHwFp / ax)}
               : new int[]{targetXFp + (int) (dx * outlineHhFp / ay), targetYFp + (int) (dy * outlineHhFp / ay)};
    }

    private boolean clear(int x0, int y0, int x1, int y1) {
        for (int[] box : neighbourBoxesFp) {
            if (passesTooClose(x0, y0, x1, y1, box)) {return false;}
        }
        return townHall == null || !passesTooClose(x0, y0, x1, y1, townHall);
    }

    /** The same rule as for a box, for any convex shape given by its corners in order. */
    private static boolean passesTooClose(int x0, int y0, int x1, int y1, int[][] shape) {
        if (endsTooClose(x1, y1, shape)) {return true;}
        for (int i = 0; i < shape.length; i++) {
            int[] a = shape[i], b = shape[(i + 1) % shape.length];
            if (cornerTooClose(a[0], a[1], x0, y0, x1, y1)) {return true;}
            if (Long.signum(turn(x0, y0, x1, y1, a[0], a[1])) * Long.signum(turn(x0, y0, x1, y1, b[0], b[1])) < 0
                && Long.signum(turn(a[0], a[1], b[0], b[1], x0, y0)) * Long.signum(turn(a[0], a[1], b[0], b[1], x1, y1)) < 0) {return true;}
        }
        return false;
    }

    /** Inside the shape or within the clearance of it. */
    private static boolean endsTooClose(int px, int py, int[][] shape) {
        boolean left = false, right = false;
        for (int i = 0; i < shape.length; i++) {
            int[] a = shape[i], b = shape[(i + 1) % shape.length];
            long  dx = px - a[0], dy = py - a[1];
            if (cornerTooClose(px, py, a[0], a[1], b[0], b[1])) {return true;}
            if (dx * dx + dy * dy <= (long) PATH_CLEARANCE_FP * PATH_CLEARANCE_FP) {return true;}
            long side = turn(a[0], a[1], b[0], b[1], px, py);
            left |= side > 0;
            right |= side < 0;
        }
        return !(left && right);
    }

    /**
     * Whether the line from (x0, y0) to (x1, y1) passes the point within the clearance, its ends not counted. SC2 shifts the
     * line sideways by the clearance, the shift in whole fp, and asks on which side of it the point lies: all 441 recorded
     * positions round P1, P3 and P4 where a worker kept its corner point or let go of it, 0.07 fp apart at the limit (#898).
     */
    private static boolean cornerTooClose(int px, int py, int x0, int y0, int x1, int y1) {
        long dx = x1 - x0, dy = y1 - y0, along = (px - x0) * dx + (py - y0) * dy;
        if (along <= 0 || along >= dx * dx + dy * dy) {return false;}
        int[] unit = VelocityBlend.normalise(dx, dy);
        int   side = turn(x0, y0, x1, y1, px, py) > 0 ? 1 : -1;
        int   sx   = -side * (unit[1] * PATH_CLEARANCE_FP >> 12), sy = side * (unit[0] * PATH_CLEARANCE_FP >> 12);   // rounds down, also below zero
        return side * turn(x0 + sx, y0 + sy, x1 + sx, y1 + sy, px, py) <= 0;
    }

    private static long turn(int x0, int y0, int x1, int y1, int px, int py) {
        return (long) (x1 - x0) * (py - y0) - (long) (y1 - y0) * (px - x0);
    }

    static boolean passesTooClose(int x0, int y0, int x1, int y1, int[] box) {
        if (crosses(x0, y0, x1, y1, box) || closerThanClearance(x1, y1, box)) {return true;}
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sy = -1; sy <= 1; sy += 2) {
                if (cornerTooClose(box[0] + sx * box[2], box[1] + sy * box[3], x0, y0, x1, y1)) {return true;}
            }
        }
        return false;
    }

    private static boolean closerThanClearance(int px, int py, int[] box) {
        long ox = Math.max(0, SC2Fixed.abs(px - box[0]) - box[2]), oy = Math.max(0, SC2Fixed.abs(py - box[1]) - box[3]);
        return ox * ox + oy * oy <= (long) PATH_CLEARANCE_FP * PATH_CLEARANCE_FP;
    }

    /** Exact integer segment/box overlap (separating axes); touching an edge is not a hit. */
    private static boolean crosses(int x0, int y0, int x1, int y1, int[] box) {
        long ex = x1 - x0, ey = y1 - y0;
        long mx = (long) x0 + x1 - 2L * box[0], my = (long) y0 + y1 - 2L * box[1];
        long ax = Math.abs(ex), ay = Math.abs(ey);
        return Math.abs(mx) < 2L * box[2] + ax
               && Math.abs(my) < 2L * box[3] + ay
               && Math.abs(ex * my - ey * mx) < 2L * (box[3] * ax + box[2] * ay);
    }

    /**
     * Length of a leg, in 1024ths of an fp, rounded down. In whole fp a detour through a point next to the line can come out
     * shorter than the line itself.
     */
    private static long legLength(int x0, int y0, int x1, int y1) {
        long dx = x1 - x0, dy = y1 - y0, square = dx * dx + dy * dy << 20;
        long root = (long) Math.sqrt((double) square);   // only a first guess; the two loops make it exact
        while (root * root > square) {root--;}
        while ((root + 1) * (root + 1) <= square) {root++;}
        return root;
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
     * or to a corner point plays no part. Equal to SC2 on all 120538 different recorded decisions towards a target.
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

        // Accel/brake decision. The aim differs from the target while walking round a neighbour patch.
        int[] aim = computeAim(posXFp, posYFp);
        int   op;
        if (hasOutline) {
            braking = brakes();
            op      = braking ? -1 : 1;
        } else {
            op = gapFp <= stopDistVB(speedPerLoop) ? -1 : 1;
        }

        int aimToX = aim[0] - posXFp;
        int aimToY = aim[1] - posYFp;
        int[] v = VelocityBlend.step(velXFp, velYFp, aimToX, aimToY, op);
        velXFp       = v[0];
        velYFp       = v[1];
        pushOutOfClearance();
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

    /**
     * The step ends where SC2 pushes the worker to; the next step starts from there with the distance really covered.
     */
    private void pushOutOfClearance() {
        if (neighbourBoxesFp == null) {return;}
        for (int[] box : neighbourBoxesFp) {
            int[] end = ClearancePush.outOf(posXFp + velXFp, posYFp + velYFp, box);
            velXFp = end[0] - posXFp;
            velYFp = end[1] - posYFp;
        }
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
