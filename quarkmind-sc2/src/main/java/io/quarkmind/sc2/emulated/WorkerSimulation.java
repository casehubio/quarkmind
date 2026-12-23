package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.Resource;
import io.quarkmind.domain.SC2Data;
import io.quarkmind.domain.UnitType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

class WorkerSimulation {
    static final float TOWN_HALL_RADIUS     = 2.75f;
    static final float MINERAL_PATCH_RADIUS = 1.5f;
    static final float GAS_BUILDING_RADIUS  = 1.5f;
    static       double WAIT_ABSORPTION_THRESHOLD = Double.MAX_VALUE;
    static       double MIN_APPROACH_AFTER_WAIT = 0;
    static       boolean TILE_CENTER_SNAP = true;

    static       boolean WAYPOINT_SPEED_RESET = true;
    static       double  WAYPOINT_SPEED_FACTOR = 1.0;
    int rerouteCount;


    static Point2d edgePoint(Point2d center, Point2d toward, float radius) {
        float dx   = toward.x() - center.x();
        float dy   = toward.y() - center.y();
        float dist = (float) Math.sqrt(dx * dx + dy * dy);
        if (dist < 0.01f) {return center;}
        return new Point2d(center.x() + dx / dist * radius, center.y() + dy / dist * radius);
    }

    static float NEXUS_HW;
    static float NEXUS_HH;
    static float PATCH_HW;
    static float PATCH_HH;
    static float WORKER_DOCK_RADIUS;
    static float ARRIVAL_OUTLINE_RADIUS;
    static float WORKER_DEPOSIT_RADIUS;
    static float DEPOSIT_DISTANCE;
    static float NEXUS_CHAMFER;
    /** 2×1 mineral patch half-width. Proven: #883-1. */
    static int   PATCH_HW_FP;
    /** 2×1 mineral patch half-height. Proven: #883-1. */
    static int   PATCH_HH_FP;
    /** Probe collision radius. SC2 API getRadius(). Proven: #883-3. */
    static int   ARRIVAL_OUTLINE_RADIUS_FP;
    /** Deposit arrival radius. 8-heading validated, RMSE=0.017u. Proven: #883-8. */
    static int   WORKER_DEPOSIT_RADIUS_FP;
    /** Nexus 5×5 footprint half-width. Proven: #883-2. */
    static int   NEXUS_HW_FP;
    /** Nexus 5×5 footprint half-height. Proven: #883-2. */
    static int   NEXUS_HH_FP;
    /** Nexus chamfer distance. Best-fit sweep, 0.017u RMSE. Proven: #883-9. */
    static int   NEXUS_CHAMFER_FP;
    /**
     * Mineral field circular unit radius for gather ability contact (0.375 tiles = 1536 fp).
     * SC2's CAbilHarvest uses circular unit-to-unit distance, not the 2×1 rectangular pathing footprint.
     * Approximate — 28 fp discrepancy from SC2 dock distance (CAbilHarvest approach buffer).
     */
    static final int PATCH_GATHER_RADIUS_FP = SC2Fixed.fromString("0.375");
    /**
     * Gather ability range (0.1 tiles = 410 fp). Part of the R_gather sum for circular dock target.
     * From SC2 Data Editor: CAbilHarvest → Stats → Range.
     */
    static final int HARVEST_RANGE_FP = SC2Fixed.fromString("0.1");


    static {
        configureGeometry(PhysicsConfigLoader.load());
    }

    static void configureGeometry(PhysicsConfig config) {
        PhysicsConfig.Geometry g = config.geometry();
        PATCH_HW = (float) g.patchHw();
        PATCH_HH = (float) g.patchHh();
        NEXUS_HW = (float) g.nexusHw();
        NEXUS_HH = (float) g.nexusHh();
        ARRIVAL_OUTLINE_RADIUS = (float) g.arrivalOutlineRadius();
        WORKER_DEPOSIT_RADIUS = (float) g.workerDepositRadius();
        NEXUS_CHAMFER = (float) g.nexusChamfer();
        WORKER_DOCK_RADIUS = (float) g.workerDockRadius();
        DEPOSIT_DISTANCE = NEXUS_HH + WORKER_DEPOSIT_RADIUS;
        PATCH_HW_FP = SC2Fixed.fromString(String.valueOf(g.patchHw()));
        PATCH_HH_FP = SC2Fixed.fromString(String.valueOf(g.patchHh()));
        NEXUS_HW_FP = SC2Fixed.fromString(String.valueOf(g.nexusHw()));
        NEXUS_HH_FP = SC2Fixed.fromString(String.valueOf(g.nexusHh()));
        ARRIVAL_OUTLINE_RADIUS_FP = SC2Fixed.fromString(String.valueOf(g.arrivalOutlineRadius()));
        WORKER_DEPOSIT_RADIUS_FP = SC2Fixed.fromString(String.valueOf(g.workerDepositRadius()));
        NEXUS_CHAMFER_FP = SC2Fixed.fromString(String.valueOf(g.nexusChamfer()));
    }


    static Point2d rectEdgePoint(Point2d center, Point2d toward, float hw, float hh, float workerRadius) {
        double dx = toward.x() - center.x();
        double dy = toward.y() - center.y();
        double dist = Math.sqrt(dx * dx + dy * dy);
        if (dist < 0.01) return center;
        double adx = Math.abs(dx), ady = Math.abs(dy);
        double hwEff = hw + workerRadius;
        double hhEff = hh + workerRadius;
        double tx = adx > 0.001 ? hwEff / adx : Double.MAX_VALUE;
        double ty = ady > 0.001 ? hhEff / ady : Double.MAX_VALUE;
        double t = Math.min(tx, ty);
        double rx = SimulatedWorker.toFixed(center.x() + dx * t);
        double ry = SimulatedWorker.toFixed(center.y() + dy * t);
        return new Point2d((float) rx, (float) ry);
    }

    static int[] rectEdgePointFp(int centerXFp, int centerYFp, int towardXFp, int towardYFp,
                                 int hwFp, int hhFp, int radiusFp) {
        int dxFp = towardXFp - centerXFp;
        int dyFp = towardYFp - centerYFp;
        int adx  = SC2Fixed.abs(dxFp);
        int ady  = SC2Fixed.abs(dyFp);
        if (adx < 41 && ady < 41) {return new int[]{centerXFp, centerYFp};}
        int hwEff = hwFp + radiusFp;
        int hhEff = hhFp + radiusFp;
        int tx    = adx > 4 ? SC2Fixed.div(hwEff, adx) : Integer.MAX_VALUE;
        int ty    = ady > 4 ? SC2Fixed.div(hhEff, ady) : Integer.MAX_VALUE;
        int t     = Math.min(tx, ty);
        int rx    = centerXFp + SC2Fixed.mul(dxFp, t);
        int ry    = centerYFp + SC2Fixed.mul(dyFp, t);
        return new int[]{rx, ry};
    }


    static boolean isInsidePatchOutline(Point2d workerPos, Point2d patchPos) {
        float dx = Math.abs(workerPos.x() - patchPos.x());
        float dy = Math.abs(workerPos.y() - patchPos.y());
        if (dx <= PATCH_HW && dy <= PATCH_HH + ARRIVAL_OUTLINE_RADIUS) {return true;}
        if (dy <= PATCH_HH && dx <= PATCH_HW + ARRIVAL_OUTLINE_RADIUS) {return true;}
        if (dx <= PATCH_HW + ARRIVAL_OUTLINE_RADIUS && dy <= PATCH_HH + ARRIVAL_OUTLINE_RADIUS) {
            float cdx = dx - PATCH_HW;
            float cdy = dy - PATCH_HH;
            return cdx * cdx + cdy * cdy <= ARRIVAL_OUTLINE_RADIUS * ARRIVAL_OUTLINE_RADIUS;
        }
        return false;
    }

    static Point2d depositEdgePoint(Point2d center, Point2d toward, float hw, float hh, float workerRadius, float chamfer) {
        double dx   = toward.x() - center.x();
        double dy   = toward.y() - center.y();
        double dist = Math.sqrt(dx * dx + dy * dy);
        if (dist < 0.01) {return center;}
        double adx   = Math.abs(dx), ady = Math.abs(dy);
        double hwEff = hw + workerRadius;
        double hhEff = hh + workerRadius;
        double tx    = adx > 0.001 ? hwEff / adx : Double.MAX_VALUE;
        double ty    = ady > 0.001 ? hhEff / ady : Double.MAX_VALUE;
        double tc    = Double.MAX_VALUE;
        if (chamfer > 0 && adx + ady > 0.001) {
            double chamferPerpDist = (hw + hh - chamfer) / Math.sqrt(2) + workerRadius;
            tc = chamferPerpDist * Math.sqrt(2) / (adx + ady);
        }
        double t  = Math.min(Math.min(tx, ty), tc);
        double rx = SimulatedWorker.toFixed(center.x() + dx * t);
        double ry = SimulatedWorker.toFixed(center.y() + dy * t);
        return new Point2d((float) rx, (float) ry);
    }

    static int[] depositEdgePointFp(int centerXFp, int centerYFp, int towardXFp, int towardYFp,
                                    int hwFp, int hhFp, int radiusFp, int chamferFp) {
        int dxFp = towardXFp - centerXFp;
        int dyFp = towardYFp - centerYFp;
        int adx  = SC2Fixed.abs(dxFp);
        int ady  = SC2Fixed.abs(dyFp);
        if (adx < 41 && ady < 41) {return new int[]{centerXFp, centerYFp};}
        int hwEff = hwFp + radiusFp;
        int hhEff = hhFp + radiusFp;
        int tx    = adx > 4 ? SC2Fixed.div(hwEff, adx) : Integer.MAX_VALUE;
        int ty    = ady > 4 ? SC2Fixed.div(hhEff, ady) : Integer.MAX_VALUE;
        int tc    = Integer.MAX_VALUE;
        if (chamferFp > 0 && (adx + ady) > 4) {
            int perpNumer       = hwFp + hhFp - chamferFp;
            int sqrt2Fp         = SC2Math.sqrt(SC2Fixed.fromInt(2));
            int chamferPerpDist = SC2Fixed.div(perpNumer, sqrt2Fp) + radiusFp;
            tc = SC2Fixed.div(SC2Fixed.mul(chamferPerpDist, sqrt2Fp), adx + ady);
        }
        int t  = Math.min(Math.min(tx, ty), tc);
        int rx = centerXFp + SC2Fixed.mul(dxFp, t);
        int ry = centerYFp + SC2Fixed.mul(dyFp, t);
        return new int[]{rx, ry};
    }


    private int[] returnTargetFp(SimulatedWorker w) {
        Point2d basePos = bases.get(w.baseIndex).position();
        if (!useEdgeToEdge) {return new int[]{SC2Fixed.fromFloat(basePos.x()), SC2Fixed.fromFloat(basePos.y())};}
        return depositEdgePointFp(
                SC2Fixed.fromFloat(basePos.x()), SC2Fixed.fromFloat(basePos.y()),
                w.posXFp, w.posYFp,
                NEXUS_HW_FP, NEXUS_HH_FP, WORKER_DEPOSIT_RADIUS_FP, NEXUS_CHAMFER_FP);
    }

    static boolean useEdgeToEdge = true;

    /**
     * Walk-to-patch target using SC2's circular ability-range geometry.
     * SC2's HARVEST_GATHER uses unit-to-unit circular collision radii (R_worker + R_patch)
     * plus the ability's Range field — NOT the rectangular 2×1 pathing footprint.
     * The target is on the worker→patch-center ray at distance R_gather from the patch center.
     * This places the dock ~85 fp inside the rectangular Minkowski boundary on flat faces
     * (0.875 rect vs 0.85 circular = 0.025 tile difference).
     */
    private int[] miningTargetFp(MineralPatch patch, SimulatedWorker w) {
        int pcx = SC2Fixed.fromFloat(patch.position.x());
        int pcy = SC2Fixed.fromFloat(patch.position.y());
        if (!useEdgeToEdge) {
            w.clearOutline();
            w.setNeighbourBoxes(null);
            return new int[]{pcx, pcy};
        }
        w.setOutline(PATCH_HW_FP, PATCH_HH_FP, ARRIVAL_OUTLINE_RADIUS_FP, 0);
        w.setObstacles(buildNeighbourBoxes(w.baseIndex, patch), townHall(w.baseIndex));
        return new int[]{pcx, pcy};
    }

    private record TownHallKey(Point2d base, List<Point2d> patches) {}

    /** The mesh changes only when a patch is mined out. */
    private final Map<TownHallKey, SimulatedWorker.TownHall> townHalls = new java.util.HashMap<>();

    private SimulatedWorker.TownHall townHall(int baseIndex) {
        if (baseIndex < 0 || baseIndex >= bases.size()) {return null;}
        BaseEntry base = bases.get(baseIndex);
        return townHalls.computeIfAbsent(new TownHallKey(base.position(), base.patches().stream().map(p -> p.position).toList()),
                k -> townHall(SC2Fixed.fromFloat(k.base.x()), SC2Fixed.fromFloat(k.base.y()), k.patches.stream()
                        .map(p -> new int[]{SC2Fixed.fromFloat(p.x()), SC2Fixed.fromFloat(p.y())}).toList()));
    }

    /** The town hall as an obstacle on the way out, with the mesh points round it. */
    static SimulatedWorker.TownHall townHall(int x, int y, List<int[]> patches) {
        int[][] shape = WalkingMesh.octagon(x, y, NEXUS_HW_FP, NEXUS_HH_FP, NEXUS_CHAMFER_FP);
        return new SimulatedWorker.TownHall(shape, WalkingMesh.pointsRound(shape, patches.stream()
                .map(p -> WalkingMesh.box(p[0], p[1], PATCH_HW_FP, PATCH_HH_FP)).toList()));
    }


    private int[] depositTargetFp(SimulatedWorker w) {
        Point2d basePos = bases.get(w.baseIndex).position();
        int     bx      = SC2Fixed.fromFloat(basePos.x());
        int     by      = SC2Fixed.fromFloat(basePos.y());
        if (!useEdgeToEdge) {
            w.clearOutline();
            w.setNeighbourBoxes(null);
            return new int[]{bx, by};
        }
        w.setOutline(NEXUS_HW_FP, NEXUS_HH_FP, WORKER_DEPOSIT_RADIUS_FP, NEXUS_CHAMFER_FP);
        w.setNeighbourBoxes(buildNeighbourBoxes(w.baseIndex, w.assignedPatch));
        return new int[]{bx, by};
    }

    private int[][] buildNeighbourBoxes(int baseIndex, MineralPatch excludePatch) {
        if (baseIndex < 0 || baseIndex >= bases.size()) {return null;}
        List<MineralPatch>    patches = bases.get(baseIndex).patches();
        java.util.List<int[]> boxes   = new java.util.ArrayList<>();
        for (MineralPatch p : patches) {
            if (p == excludePatch) {continue;}
            boxes.add(new int[]{
                    SC2Fixed.fromFloat(p.position.x()),
                    SC2Fixed.fromFloat(p.position.y()),
                    PATCH_HW_FP,
                    PATCH_HH_FP
            });
        }
        return boxes.toArray(new int[0][]);
    }


    private Point2d gasTarget(GasSlot slot) {
        if (!useEdgeToEdge) return slot.position;
        return edgePoint(slot.position, bases.get(slot.baseIndex).position(), GAS_BUILDING_RADIUS - (float) SimulatedWorker.ARRIVAL_THRESHOLD);
    }

    private Point2d gasReturnTarget(GasSlot slot) {
        if (!useEdgeToEdge) return bases.get(slot.baseIndex).position();
        return edgePoint(bases.get(slot.baseIndex).position(), slot.position, TOWN_HALL_RADIUS - (float) SimulatedWorker.ARRIVAL_THRESHOLD);
    }


    record BaseEntry(String tag, Point2d position, List<MineralPatch> patches) {}

    private final List<BaseEntry> bases = new ArrayList<>();




    private final List<GasSlot> gasSlots = new ArrayList<>();
    private final Map<String, SimulatedWorker> workers = new LinkedHashMap<>();
    private final Map<String, SimulatedWorker> mules   = new LinkedHashMap<>();

    private final double workerDistancePerTick;
    private double currentTickStartLoop;
    private final Random rng = new Random(42);
    private final java.util.Map<Integer, Double> gasDepositLockEndLoop = new java.util.HashMap<>();
    static double GAS_DEPOSIT_LOCK_LOOPS = 8.0;
    static double GAS_DEPOSIT_CONGESTION_PER_WORKER = 0.0;
    // Physics callback state — built by preparePhysicsTick, used by stepOneLoop
    private List<SimulatedWorker> physMineralWorkers;
    private List<SimulatedWorker> physGasWorkers;
    private List<SimulatedWorker> physMuleList;
    private double physMineralIncome;
    private double physGasIncome;
    private double physTickEndLoop;
    private boolean physicsHandlesMovement;


    private WorkerPhaseListener phaseListener;
    private io.quarkmind.domain.TerrainGrid terrainGrid;
    private io.quarkmind.domain.NavMeshPathfinder pathfinder;


    void setPhaseListener(WorkerPhaseListener listener) {
        this.phaseListener = listener;
    }

    interface PerLoopCallback {
        void onLoop(double gameLoop, String workerTag, Point2d position, double speed, WorkerTask task, Point2d target);
    }

    private PerLoopCallback perLoopCallback;

    void setPerLoopCallback(PerLoopCallback callback) {
        this.perLoopCallback = callback;
    }


    private void notifyPhase(String tag, WorkerPhase from, WorkerPhase to, double loop) {
        if (from == WorkerPhase.WALKING_TO_PATCH && phaseListener != null) {
            SimulatedWorker w = workers.get(tag);
            if (w != null && w.walkToPatchAccum > 0) {
                phaseListener.onWalkToPatchComplete(tag, w.walkToPatchAccum, loop);
            }
        }
        if (from == WorkerPhase.WALKING_TO_BASE && phaseListener != null) {
            SimulatedWorker w = workers.get(tag);
            if (w != null && w.walkToBaseAccum > 0) {
                phaseListener.onWalkToBaseComplete(tag, w.walkToBaseAccum, loop);
            }
        }
        if (phaseListener != null) {phaseListener.onPhaseChange(tag, from, to, loop);}
    }

    private void notifyDelivery(String tag, double minerals, double loop) {
        if (phaseListener != null) {phaseListener.onDelivery(tag, minerals, loop);}
    }


    static void resetToDefaults() {
        PhysicsConfig config = PhysicsConfigLoader.load();
        GAS_DEPOSIT_LOCK_LOOPS            = config.gas().depositLockLoops();
        GAS_DEPOSIT_CONGESTION_PER_WORKER = config.gas().depositCongestionPerWorker();
    }



    WorkerSimulation() {
        this(null);
    }

    WorkerSimulation(io.quarkmind.domain.TerrainGrid terrainGrid) {
        double speed = SC2Data.unitSpeed(UnitType.PROBE);
        this.workerDistancePerTick = speed / SC2Data.GAME_LOOPS_PER_SECOND * SC2Data.LOOPS_PER_TICK;
        this.terrainGrid           = terrainGrid;
        this.pathfinder            = null;
    }

    void setTerrainGrid(io.quarkmind.domain.TerrainGrid grid) {
        this.terrainGrid = grid;
        this.pathfinder  = null;
    }

    void setPathfinder(io.quarkmind.domain.NavMeshPathfinder p) {
        this.pathfinder = p;
    }

    private void setTargetWithPath(SimulatedWorker w, Point2d target) {
        w.resetVelocity(); w.currentSpeed = 0;
        if (pathfinder == null || terrainGrid == null) {
            w.targetPosition = target;
            w.syncTargetFpFromPosition();
            w.clearWaypoints();
            return;
        }
        java.util.List<Point2d> path = pathfinder.findPath(w.position, target);
        if (path.isEmpty()) {
            w.targetPosition = target;
            w.syncTargetFpFromPosition();
            w.clearWaypoints();
        } else {
            w.setWaypoints(new java.util.ArrayDeque<>(path));
        }
    }

    private void setTargetWithPathFp(SimulatedWorker w, int[] targetFp) {
        w.targetXFp      = targetFp[0];
        w.targetYFp      = targetFp[1];
        w.targetPosition = new Point2d(SC2Fixed.toFloat(targetFp[0]), SC2Fixed.toFloat(targetFp[1]));
        w.resetVelocity(); w.currentSpeed = 0;
        if (pathfinder == null || terrainGrid == null) {
            w.clearWaypoints();
            return;
        }
        java.util.List<Point2d> path = pathfinder.findPath(w.position, w.targetPosition);
        if (path.isEmpty()) {
            w.clearWaypoints();
        } else {
            w.setWaypoints(new java.util.ArrayDeque<>(path));
        }
    }


    double rerouteDistance(Point2d from, Point2d to) {
        if (pathfinder == null) {
            return from.distanceTo(to);
        }
        java.util.List<Point2d> path = pathfinder.findPath(from, to);
        if (path.size() < 2) {
            return from.distanceTo(to);
        }
        double total = 0;
        for (int i = 1; i < path.size(); i++) {
            total += path.get(i - 1).distanceTo(path.get(i));
        }
        return total;
    }


    /**
     * Returns true if the straight line from {@code from} to {@code to} is blocked
     * by any mineral patch rectangle other than the two excluded patches.
     * Used by the dock-retarget pick rule (decision 1, #840): a blocked patch
     * counts as {@code floor(distance) + 1} instead of its straight-line distance.
     */
    static boolean isLineBlockedByPatch(Point2d from, Point2d to,
                                         List<MineralPatch> patches,
                                         MineralPatch exclude1, MineralPatch exclude2) {
        for (MineralPatch p : patches) {
            if (p == exclude1 || p == exclude2) continue;
            if (p.isDepleted()) continue;
            if (lineIntersectsRect(from, to, p.position, PATCH_HW, PATCH_HH)) return true;
        }
        return false;
    }

    /** Line-segment vs axis-aligned rectangle intersection. */
    static boolean lineIntersectsRect(Point2d p1, Point2d p2, Point2d center, float hw, float hh) {
        float minX = center.x() - hw, maxX = center.x() + hw;
        float minY = center.y() - hh, maxY = center.y() + hh;
        // endpoint inside
        if (p1.x() >= minX && p1.x() <= maxX && p1.y() >= minY && p1.y() <= maxY) return true;
        if (p2.x() >= minX && p2.x() <= maxX && p2.y() >= minY && p2.y() <= maxY) return true;
        float dx = p2.x() - p1.x();
        float dy = p2.y() - p1.y();
        // intersect left/right edges
        if (dx != 0) {
            float t = (minX - p1.x()) / dx;
            if (t >= 0 && t <= 1) { float y = p1.y() + t * dy; if (y >= minY && y <= maxY) return true; }
            t = (maxX - p1.x()) / dx;
            if (t >= 0 && t <= 1) { float y = p1.y() + t * dy; if (y >= minY && y <= maxY) return true; }
        }
        // intersect top/bottom edges
        if (dy != 0) {
            float t = (minY - p1.y()) / dy;
            if (t >= 0 && t <= 1) { float x = p1.x() + t * dx; if (x >= minX && x <= maxX) return true; }
            t = (maxY - p1.y()) / dy;
            if (t >= 0 && t <= 1) { float x = p1.x() + t * dx; if (x >= minX && x <= maxX) return true; }
        }
        return false;
    }

    List<Point2d> workerPositions() {
        return workers.values().stream().map(w -> w.position).toList();
    }


    private static final int OPTIMAL_WORKERS_PER_BASE = MineralPatch.PATCHES_PER_BASE * MineralPatch.MAX_MINERS;

    void onTownHallCompleted(String tag, Point2d position) {
        List<MineralPatch> patches   = new ArrayList<>();
        int                baseIdx   = bases.size();
        Point2d[]          positions = MineralPatch.patchPositions(position);
        for (int i = 0; i < MineralPatch.PATCHES_PER_BASE; i++) {
            double amount = (i < MineralPatch.CLOSE_PATCHES_PER_BASE)
                            ? MineralPatch.CLOSE_PATCH_MINERALS
                            : MineralPatch.FAR_PATCH_MINERALS;
            patches.add(new MineralPatch(positions[i], baseIdx, amount));
        }
        MineralPatch.computeApproachDocking(patches, position);
        bases.add(new BaseEntry(tag, position, patches));

        if (terrainGrid != null) {
            for (MineralPatch p : patches) {
                terrainGrid.markCircularObstacle(p.position.x(), p.position.y(), SimulatedWorker.MINERAL_PATCH_OBSTACLE_RADIUS);
            }
        }
        rebalanceMineralWorkersAcrossBases();
    }

    void onTownHallCompleted(String tag, Point2d position, List<Resource> mineralResources) {
        List<MineralPatch> patches = new ArrayList<>();
        int                baseIdx = bases.size();
        for (Resource r : mineralResources) {
            patches.add(new MineralPatch(r.position(), baseIdx, r.remaining(), r.rich()));
        }
        MineralPatch.computeApproachDocking(patches, position);
        bases.add(new BaseEntry(tag, position, patches));

        if (terrainGrid != null) {
            for (MineralPatch p : patches) {
                terrainGrid.markCircularObstacle(p.position.x(), p.position.y(), SimulatedWorker.MINERAL_PATCH_OBSTACLE_RADIUS);
            }
        }
        rebalanceMineralWorkersAcrossBases();
    }


    private boolean autoTransferEnabled = true;

    void setAutoTransferEnabled(boolean enabled) {
        this.autoTransferEnabled = enabled;
    }

    static final int MAX_TRANSFER_PER_EXPANSION = 4;

    private void rebalanceMineralWorkersAcrossBases() {
        if (!autoTransferEnabled) return;
        if (bases.size() < 2) return;
        int newBaseIdx = bases.size() - 1;

        int bestSrcIdx = -1;
        int bestSrcCount = 0;
        for (int i = 0; i < bases.size() - 1; i++) {
            int count = countMineralWorkersAtBase(i);
            if (count > bestSrcCount) {
                bestSrcCount = count;
                bestSrcIdx = i;
            }
        }
        if (bestSrcIdx < 0) return;

        int excess = bestSrcCount - MIN_MINERAL_WORKERS_BEFORE_GAS;
        if (excess <= 0) return;

        int toTransfer = Math.min(excess, MAX_TRANSFER_PER_EXPANSION);
        transferMineralWorkers(bestSrcIdx, newBaseIdx, toTransfer);
    }

    private int transferMineralWorkers(int fromBase, int toBase, int count) {
        int     transferred = 0;
        Point2d targetPos   = bases.get(toBase).position();
        for (SimulatedWorker w : new ArrayList<>(workers.values())) {
            if (transferred >= count) {break;}
            if (w.baseIndex != fromBase) {continue;}
            if (w.assignedGasSlot != null) {continue;}
            if (w.task != WorkerTask.MINING_MINERALS
                && w.task != WorkerTask.RETURNING_MINERALS
                && w.task != WorkerTask.IDLE) {continue;}
            if (w.assignedPatch != null && w.assignedPatch.miners.contains(w)) {
                w.assignedPatch.miners.remove(w);
            }
            w.assignedPatch    = null;
            w.baseIndex        = toBase;
            w.task             = WorkerTask.TRANSFERRING;
            setTargetWithPath(w, targetPos);
            w.waitingSinceLoop = 0;
            transferred++;
        }
        return transferred;
    }


    /**
     * Where SC2 puts the 12 starting workers, in the order it creates them: whole tiles from the town hall's centre along
     * the axis and the side facing the minerals. The first stands at the corner nearest the minerals, the rest follow
     * down the two sides in turn. Read from loop 0 of the {@code start-12w-*} recordings (#895), the same in all four.
     */
    private static final int[][] START_SLOTS = {{3, 3}, {3, 2}, {2, 3}, {3, 1}, {1, 3}, {3, 0}, {0, 3}, {3, -1}, {-1, 3},
                                                {3, -2}, {-2, 3}, {3, -3}};

    /**
     * Game start: every worker sets off on loop 1, all for the same patch, and picks another only on arrival. The patch is
     * the nearest one to the first worker. That fits both bases of the one map recorded; so does the patch nearest the
     * middle of the mineral line.
     */
    void onInitialWorkers(List<String> tags, Point2d basePosition, String baseTag) {
        int             baseIdx  = findBaseIndex(baseTag);
        Point2d         minerals = mineralCentroidForBase(basePosition);
        SimulatedWorker first    = null;
        for (int i = 0; i < tags.size(); i++) {
            SimulatedWorker w = new SimulatedWorker(tags.get(i), startPosition(basePosition, minerals, i), baseIdx);
            workers.put(tags.get(i), w);
            assignToNearestPatchByDistance(w);
            if (first == null) {
                first = w;
            } else if (first.assignedPatch != null) {
                w.assignedPatch = first.assignedPatch;
                setTargetWithPathFp(w, miningTargetFp(w.assignedPatch, w));
            }
        }
    }

    private static Point2d startPosition(Point2d base, Point2d minerals, int index) {
        if (minerals == null) {return base;}
        int[] slot = START_SLOTS[index % START_SLOTS.length];
        int   sx   = minerals.x() < base.x() ? -1 : 1;
        int   sy   = minerals.y() < base.y() ? -1 : 1;
        return new Point2d(base.x() + sx * slot[0], base.y() + sy * slot[1]);
    }

    private Point2d rallySpawnPos(Point2d basePos) {
        Point2d centroid = mineralCentroidForBase(basePos);
        if (centroid == null) return basePos;
        return rectEdgePoint(basePos, centroid, NEXUS_HW, NEXUS_HH, WORKER_DEPOSIT_RADIUS);
    }

    void onWorkerProduced(String tag, Point2d position) {
        if (bases.isEmpty()) {return;}
        int baseIdx;
        if (bases.size() == 1) {
            baseIdx = 0;
        } else {
            baseIdx = leastSaturatedBaseIndex();
        }
        SimulatedWorker w = new SimulatedWorker(tag, position, baseIdx);
        workers.put(tag, w);
        if (baseIdx != findNearestBaseIndex(position)) {
            w.task = WorkerTask.TRANSFERRING;
            setTargetWithPath(w, bases.get(baseIdx).position());
        } else {
            assignToNearestPatch(w, currentTickStartLoop);
        }
    }

    void onWorkerProducedAtBase(String tag, Point2d basePosition) {
        if (bases.isEmpty()) {return;}
        int baseIdx = findNearestBaseIndex(basePosition);
        if (baseIdx < 0) {baseIdx = 0;}
        Point2d         spawnPos = rallySpawnPos(basePosition);
        SimulatedWorker w        = new SimulatedWorker(tag, spawnPos, baseIdx);
        workers.put(tag, w);
        assignToNearestPatchByDistance(w);
    }

    private int leastSaturatedBaseIndex() {
        int    bestIdx   = 0;
        double bestRatio = Double.MAX_VALUE;
        for (int i = 0; i < bases.size(); i++) {
            int patches = bases.get(i).patches().size();
            if (patches == 0) {continue;}
            int    workers = countMineralWorkersAtBase(i);
            double ratio   = (double) workers / patches;
            if (ratio < bestRatio) {
                bestRatio = ratio;
                bestIdx   = i;
            }
        }
        return bestIdx;
    }


    private GasSlot findUndersaturatedGasSlot(int baseIdx) {
        for (GasSlot slot : gasSlots) {
            if (slot.baseIndex == baseIdx && slot.assignedWorkers.size() < GasSlot.MAX_WORKERS) {
                return slot;
            }
        }
        return null;
    }

    void onGasBuildingCompleted(String tag, Point2d position) {
        if (gasSlots.stream().anyMatch(s -> s.buildingTag.equals(tag))) {return;}
        int baseIdx = findNearestBaseIndex(position);
        if (baseIdx < 0) {return;}
        GasSlot slot = new GasSlot(tag, position, baseIdx);
        gasSlots.add(slot);
        int transferred = 0;
        for (SimulatedWorker w : new ArrayList<>(workers.values())) {
            if (transferred >= GasSlot.MAX_WORKERS) {break;}
            if (w.baseIndex != baseIdx) {continue;}
            if (w.task != WorkerTask.MINING_MINERALS
                && w.task != WorkerTask.RETURNING_MINERALS
                && w.task != WorkerTask.DEPOSITING_MINERALS
                && w.task != WorkerTask.IDLE) {continue;}
            if (w.assignedPatch != null && w.assignedPatch.miners.contains(w)) {
                w.assignedPatch.miners.remove(w);
            }
            w.assignedPatch   = null;
            w.assignedGasSlot = slot;
            w.task            = WorkerTask.HARVESTING_GAS;
            w.phaseEndLoop    = 0;
            w.walkStartLoop   = currentTickStartLoop;
            setTargetWithPath(w, gasTarget(slot));
            w.waitingSinceLoop = 0;
            slot.assignedWorkers.add(w);
            transferred++;
        }
    }

    void rebalanceGasWorkers() {
        for (GasSlot slot : gasSlots) {
            int needed = GasSlot.MAX_WORKERS - slot.assignedWorkers.size();
            if (needed <= 0) continue;
            int mineralWorkersAtBase = countMineralWorkersAtBase(slot.baseIndex);
            int available = mineralWorkersAtBase - MIN_MINERAL_WORKERS_BEFORE_GAS;
            if (available <= 0) continue;
            int toTransfer = Math.min(needed, available);
            for (SimulatedWorker w : new ArrayList<>(workers.values())) {
                if (toTransfer <= 0) break;
                if (w.baseIndex != slot.baseIndex) continue;
                if (w.assignedGasSlot != null) continue;
                if (w.task != WorkerTask.MINING_MINERALS
                        && w.task != WorkerTask.RETURNING_MINERALS
                        && w.task != WorkerTask.DEPOSITING_MINERALS
                        && w.task != WorkerTask.IDLE) continue;
                if (w.assignedPatch != null && w.assignedPatch.miners.contains(w)) {
                    w.assignedPatch.miners.remove(w);
                }
                w.assignedPatch    = null;
                w.assignedGasSlot  = slot;
                w.task             = WorkerTask.HARVESTING_GAS;
                w.phaseEndLoop     = 0;
                w.walkStartLoop    = currentTickStartLoop;
                setTargetWithPath(w, gasTarget(slot));
                w.waitingSinceLoop = 0;
                slot.assignedWorkers.add(w);
                toTransfer--;
            }
        }
    }

    private static final int MIN_MINERAL_WORKERS_BEFORE_GAS = 4;

    void onGasBuildingDestroyed(String tag) {
        GasSlot slot = null;
        for (GasSlot s : gasSlots) {
            if (s.buildingTag.equals(tag)) {
                slot = s;
                break;
            }
        }
        if (slot == null) {return;}
        for (SimulatedWorker w : new ArrayList<>(slot.assignedWorkers)) {
            slot.removeWorker(w);
            w.assignedGasSlot = null;
            w.gasEntryPosition = null;
            w.geyserWaitStartLoop = -1;
            w.task            = WorkerTask.IDLE;
            assignToNearestPatch(w, currentTickStartLoop);
        }
        gasSlots.remove(slot);
    }


    void onWorkerDied(String tag) {
        SimulatedWorker w = workers.remove(tag);
        if (w == null) {return;}
        if (w.assignedPatch != null && w.assignedPatch.miners.contains(w)) {
            w.assignedPatch.miners.remove(w);
        }
        boolean wasGasWorker = w.assignedGasSlot != null;
        if (w.assignedGasSlot != null) {
            w.assignedGasSlot.removeWorker(w);
        }
        if (wasGasWorker) {
            rebalanceGasWorkers();
        } else if (w.baseIndex >= 0 && w.baseIndex < bases.size()) {
            redistributeMineralWorkersAtBase(w.baseIndex);
        }
    }

    private void redistributeMineralWorkersAtBase(int baseIndex) {
        BaseEntry base = bases.get(baseIndex);
        List<MineralPatch> emptyPatches = new ArrayList<>();
        for (MineralPatch p : base.patches()) {
            if (!p.isDepleted() && p.miners.isEmpty()) { emptyPatches.add(p); }
        }
        if (emptyPatches.isEmpty()) {return;}

        for (MineralPatch empty : emptyPatches) {
            MineralPatch crowded = null;
            int maxMiners = 1;
            for (MineralPatch p : base.patches()) {
                if (p.miners.size() > maxMiners) {
                    maxMiners = p.miners.size();
                    crowded = p;
                }
            }
            if (crowded == null) {break;}
            SimulatedWorker donor = crowded.miners.remove(crowded.miners.size() - 1);
            donor.assignedPatch = empty;
            empty.miners.add(donor);
        }
    }

    TickIncome tick(double tickStartLoop) {
        this.currentTickStartLoop = tickStartLoop;
        double tickEndLoop = tickStartLoop + SC2Data.LOOPS_PER_TICK;

        for (SimulatedWorker w : new ArrayList<>(workers.values())) {
            if (w.task == WorkerTask.SCOUTING && tickEndLoop >= w.scoutReturnLoop) {
                onWorkerReturnFromScout(w.tag);
            }
        }

        for (SimulatedWorker w : workers.values()) {
            if (w.task == WorkerTask.TRANSFERRING) {
                tickTransferringWorker(w);
            }
        }

        List<SimulatedWorker> mineralWorkers = new ArrayList<>();
        List<SimulatedWorker> gasWorkers     = new ArrayList<>();
        for (SimulatedWorker w : workers.values()) {
            if (w.assignedGasSlot != null) {
                gasWorkers.add(w);
            } else {
                mineralWorkers.add(w);
            }
        }

        List<SimulatedWorker> muleList = new ArrayList<>(mules.values());

        double mineralIncome = 0;
        double gasIncome     = 0;
        for (int loop = 0; loop < SimulatedWorker.LOOPS_PER_TICK; loop++) {
            double currentLoop = tickStartLoop + loop;
            this.currentTickStartLoop = currentLoop;

            Collections.shuffle(mineralWorkers, rng);
            for (SimulatedWorker w : mineralWorkers) {
                mineralIncome += stepOneMineralLoop(w, currentLoop);
            }

            for (SimulatedWorker w : muleList) {
                mineralIncome += stepOneMuleLoop(w, currentLoop);
            }

            Collections.shuffle(gasWorkers, rng);
            for (SimulatedWorker w : gasWorkers) {
                gasIncome += stepOneGasLoop(w, currentLoop);
            }

            if (perLoopCallback != null) {
                for (SimulatedWorker w : mineralWorkers) {
                    perLoopCallback.onLoop(currentLoop, w.tag, w.position, w.currentSpeedFromVelocity(), w.task, w.targetPosition);
                }
            }
        }

        this.currentTickStartLoop = tickStartLoop;

        Collections.shuffle(mineralWorkers, rng);
        for (SimulatedWorker w : mineralWorkers) {
            if (w.task == WorkerTask.MINING_MINERALS && w.isAtTarget()
                && w.assignedPatch != null && !w.assignedPatch.miners.contains(w)
                && w.assignedPatch.miners.size() < MineralPatch.MAX_MINERS) {
                boolean wasWaiting = w.waitingSinceLoop > 0;
                if (!wasWaiting && tickEndLoop < w.assignedPatch.lockEndLoop) {continue;}
                WorkerPhase from = wasWaiting ? WorkerPhase.WAITING_FOR_PATCH : WorkerPhase.WALKING_TO_PATCH;
                w.assignedPatch.miners.add(w);
                w.phaseEndLoop     = tickEndLoop + SimulatedWorker.APPROACH_ANIMATION_LOOPS + SimulatedWorker.MINING_DURATION_LOOPS;
                w.waitingSinceLoop = 0;
                notifyPhase(w.tag, from, WorkerPhase.MINING, tickEndLoop);
            }
        }

        return new TickIncome(mineralIncome, gasIncome);
    }


    void preparePhysicsTick(double tickStartLoop) {
        this.currentTickStartLoop = tickStartLoop;
        this.physTickEndLoop      = tickStartLoop + SC2Data.LOOPS_PER_TICK;

        for (SimulatedWorker w : new ArrayList<>(workers.values())) {
            if (w.task == WorkerTask.SCOUTING && physTickEndLoop >= w.scoutReturnLoop) {
                onWorkerReturnFromScout(w.tag);
            }
        }

        for (SimulatedWorker w : workers.values()) {
            if (w.task == WorkerTask.TRANSFERRING) {
                tickTransferringWorker(w);
            }
        }

        physMineralWorkers = new ArrayList<>();
        physGasWorkers     = new ArrayList<>();
        for (SimulatedWorker w : workers.values()) {
            if (w.assignedGasSlot != null) {
                physGasWorkers.add(w);
            } else {
                physMineralWorkers.add(w);
            }
        }
        physMuleList              = new ArrayList<>(mules.values());
        physMineralIncome         = 0;
        physGasIncome             = 0;
        physicsHandlesMovement    = true;
    }

    void stepOneLoop(double currentLoop) {
        this.currentTickStartLoop = currentLoop;

        // PhysicsEngine.moveOneLoop nulls targetPosition on arrival, but
        // isAtTarget() requires non-null target. Restore so arrival fires.
        for (SimulatedWorker w : physMineralWorkers) {
            if (w.targetPosition == null) {w.targetPosition = w.position;}
        }
        for (SimulatedWorker w : physGasWorkers) {
            if (w.targetPosition == null) {w.targetPosition = w.position;}
        }
        for (SimulatedWorker w : physMuleList) {
            if (w.targetPosition == null) {w.targetPosition = w.position;}
        }

        Collections.shuffle(physMineralWorkers, rng);
        for (SimulatedWorker w : physMineralWorkers) {
            physMineralIncome += stepOneMineralLoop(w, currentLoop);
        }

        for (SimulatedWorker w : physMuleList) {
            physMineralIncome += stepOneMuleLoop(w, currentLoop);
        }

        Collections.shuffle(physGasWorkers, rng);
        for (SimulatedWorker w : physGasWorkers) {
            physGasIncome += stepOneGasLoop(w, currentLoop);
        }
    }

    TickIncome finishPhysicsTick() {
        physicsHandlesMovement = false;
        this.currentTickStartLoop = physTickEndLoop - SC2Data.LOOPS_PER_TICK;

        Collections.shuffle(physMineralWorkers, rng);
        for (SimulatedWorker w : physMineralWorkers) {
            if (w.task == WorkerTask.MINING_MINERALS && w.isAtTarget()
                && w.assignedPatch != null && !w.assignedPatch.miners.contains(w)
                && w.assignedPatch.miners.size() < MineralPatch.MAX_MINERS) {
                boolean wasWaiting = w.waitingSinceLoop > 0;
                if (!wasWaiting && physTickEndLoop < w.assignedPatch.lockEndLoop) {continue;}
                WorkerPhase from = wasWaiting ? WorkerPhase.WAITING_FOR_PATCH : WorkerPhase.WALKING_TO_PATCH;
                w.assignedPatch.miners.add(w);
                w.phaseEndLoop     = physTickEndLoop + SimulatedWorker.APPROACH_ANIMATION_LOOPS + SimulatedWorker.MINING_DURATION_LOOPS;
                w.waitingSinceLoop = 0;
                notifyPhase(w.tag, from, WorkerPhase.MINING, physTickEndLoop);
            }
        }

        return new TickIncome(physMineralIncome, physGasIncome);
    }


    private double stepOneMineralLoop(SimulatedWorker w, double currentLoop) {
        if (w.task == WorkerTask.BUILDING || w.task == WorkerTask.IDLE
            || w.task == WorkerTask.SCOUTING || w.task == WorkerTask.TRANSFERRING) {return 0;}
        if (w.task == WorkerTask.HARVESTING_GAS || w.task == WorkerTask.RETURNING_GAS
            || w.task == WorkerTask.DEPOSITING_GAS) {return 0;}

        double  income       = 0;
        boolean loopConsumed = false;

        while (!loopConsumed) {
            if (w.task == WorkerTask.MINING_MINERALS) {
                if (w.assignedPatch == null) {
                    w.task = WorkerTask.IDLE;
                    return income;
                }
                if (w.walkStartLoop > 0) {
                    if (currentLoop < w.walkStartLoop) {return income;}
                    w.walkStartLoop = 0;
                }
                if (!w.isAtTarget()) {
                    Point2d beforeMove = w.position;
                    boolean arrived;
                    if (!physicsHandlesMovement) {
                        arrived = w.moveOneLoop();
                    } else {
                        arrived = w.isAtTarget();
                    }
                    w.walkToPatchAccum += beforeMove.distanceTo(w.position);
                    loopConsumed = true;
                    if (arrived) {
                        if (!w.isAtFinalTarget()) {
                            w.advanceWaypoint();
                        } else {
                            w.resetVelocity(); w.currentSpeed = 0;
                            w.position = w.targetPosition; w.syncFpFromPosition();
                            tryStartMining(w, currentLoop);
                        }
                    }
                    continue;
                }
                if (w.currentSpeed > 0) { w.resetVelocity(); w.currentSpeed = 0; w.position = w.targetPosition; w.syncFpFromPosition(); }
                if (!w.assignedPatch.miners.contains(w)) {
                    if (w.waitingSinceLoop <= 0 && !w.assignedPatch.miners.isEmpty()) {
                        BaseEntry rBase = bases.get(w.baseIndex);
                        List<MineralPatch> patches = rBase.patches();
                        int currentIdx = patches.indexOf(w.assignedPatch);
                        PatchInfo[] pInfos = buildPatchInfos(patches, w, currentLoop);
                        ArrivalDecision decision = evaluateArrival(w.position, currentIdx, pInfos);
                        if (decision.leave()) {
                            if (rerouteCallback != null) {
                                PatchInfo self = pInfos[currentIdx];
                                rerouteCallback.onReroute(w.tag, currentLoop, currentIdx, decision.targetPatchIndex(), self.harvesterLr(), self.workersAtDock(), self.totalWorkers() + 1);
                            }
                            MineralPatch target = patches.get(decision.targetPatchIndex());
                            w.assignedPatch = target;
                            w.rerouted = true;
                            setTargetWithPathFp(w, miningTargetFp(target, w));
                            rerouteCount++;
                            loopConsumed = true;
                            continue;
                        }
                    }
                    w.rerouted = false;
                    if (w.waitingSinceLoop <= 0) {
                        w.waitingSinceLoop = currentLoop;
                        notifyPhase(w.tag, WorkerPhase.WALKING_TO_PATCH, WorkerPhase.WAITING_FOR_PATCH, currentLoop);
                    }
                    // No later retarget: SC2 retargets within 1–3 loops of arrival at an occupied dock
                    // or not at all (physics doc §15b VERIFIED, Finding 2). A queued worker stays queued.
                    if (w.waitingSinceLoop <= 0 && currentLoop < w.assignedPatch.lockEndLoop) {return income;}
                    tryStartMining(w, currentLoop);
                    if (!w.assignedPatch.miners.contains(w)) {return income;}
                    continue;
                }
                if (currentLoop >= w.phaseEndLoop) {
                    if (w.cargo <= 0) {
                        double cargo = w.assignedPatch.rich ? SimulatedWorker.RICH_MINERAL_CARGO : SimulatedWorker.MINERAL_CARGO;
                        w.cargo = w.assignedPatch.harvest(cargo);
                        w.assignedPatch.lastMinedLoop = currentLoop;
                        w.phaseEndLoop = currentLoop + SimulatedWorker.POST_PICKUP_LOOPS;
                        loopConsumed = true;
                        continue;
                    }
                    w.assignedPatch.miners.remove(w);
                    w.assignedPatch.lockEndLoop = currentLoop + SimulatedWorker.PATCH_DOCKING_OVERHEAD_LOOPS;
                    w.task = WorkerTask.RETURNING_MINERALS;
                    w.walkToBaseAccum = 0;
                    setTargetWithPathFp(w, depositTargetFp(w));
                    notifyPhase(w.tag, WorkerPhase.MINING, WorkerPhase.WALKING_TO_BASE, currentLoop);
                    continue;
                }
                return income;
            }

            if (w.task == WorkerTask.RETURNING_MINERALS) {
                Point2d beforeReturn = w.position;
                int preArrivalSpeed = w.currentSpeed;
                boolean arrived = physicsHandlesMovement ? w.isAtTarget() : w.moveOneLoop();
                w.walkToBaseAccum += beforeReturn.distanceTo(w.position);
                loopConsumed = true;
                if (arrived) {
                    if (!w.isAtFinalTarget()) {
                        w.advanceWaypoint();
                    } else {
                        double delivered = w.cargo;
                        income += delivered;
                        w.cargo = 0;
                        notifyDelivery(w.tag, delivered, currentLoop);
                        if (SimulatedWorker.DEPOSIT_DURATION_LOOPS <= 0) {
                            notifyPhase(w.tag, WorkerPhase.WALKING_TO_BASE, WorkerPhase.DEPOSITING, currentLoop);
                            returnToPatchOrReassign(w, currentLoop);
                            w.resetVelocity(); w.currentSpeed = 0;
                            notifyPhase(w.tag, WorkerPhase.DEPOSITING, WorkerPhase.WALKING_TO_PATCH, currentLoop + 1);
                            // The worker moved onto the deposit point this loop; SC2 takes the first step out on the next one.
                            continue;
                        }
                        w.task         = WorkerTask.DEPOSITING_MINERALS;
                        w.phaseEndLoop = currentLoop + SimulatedWorker.DEPOSIT_DURATION_LOOPS;
                        notifyPhase(w.tag, WorkerPhase.WALKING_TO_BASE, WorkerPhase.DEPOSITING, currentLoop);
                    }
                }
                continue;
            }

            if (w.task == WorkerTask.DEPOSITING_MINERALS) {
                if (currentLoop >= w.phaseEndLoop) {
                    notifyPhase(w.tag, WorkerPhase.DEPOSITING, WorkerPhase.WALKING_TO_PATCH, currentLoop);
                    returnToPatchOrReassign(w, currentLoop);
                    w.resetVelocity(); w.currentSpeed = 0;
                    loopConsumed = true;
                    continue;
                }
                return income;
            }

            return income;
        }
        return income;
    }


    /** Test hook: the worker stands on a recorded deposit point and walks to the given patch from the next loop on. */
    void placeAtDeposit(String tag, int patch, int xFp, int yFp) {
        SimulatedWorker w = workers.get(tag);
        w.assignedPatch = bases.get(w.baseIndex).patches().get(patch);
        w.position      = new Point2d(xFp / 4096f, yFp / 4096f);
        w.syncFpFromPosition();
        w.resetVelocity();
        w.walkStartLoop = 0;
        setTargetWithPathFp(w, miningTargetFp(w.assignedPatch, w));
    }

    private void tryStartMining(SimulatedWorker w, double currentLoop) {
        if (w.assignedPatch.miners.size() >= MineralPatch.MAX_MINERS) {return;}
        boolean wasWaiting = w.waitingSinceLoop > 0;
        if (!wasWaiting && currentLoop < w.assignedPatch.lockEndLoop) {return;}
        WorkerPhase from = wasWaiting ? WorkerPhase.WAITING_FOR_PATCH : WorkerPhase.WALKING_TO_PATCH;
        w.assignedPatch.miners.add(w);
        w.rerouted         = false; // a claim lasts for the rerouted trip only
        w.phaseEndLoop     = currentLoop + SimulatedWorker.APPROACH_ANIMATION_LOOPS + SimulatedWorker.MINING_DURATION_LOOPS;
        w.waitingSinceLoop = 0;
        notifyPhase(w.tag, from, WorkerPhase.MINING, currentLoop);
    }

    private MineralPatch findBetterPatch(SimulatedWorker w, double currentLoop) {
        BaseEntry    base       = bases.get(w.baseIndex);
        int          myAssigned = countAssignedWorkers(w.assignedPatch, w);
        MineralPatch best         = null;
        double       bestDist     = Double.MAX_VALUE;
        boolean      bestIdle     = false;
        int          bestAssigned = Integer.MAX_VALUE;
        for (MineralPatch p : base.patches()) {
            if (p == w.assignedPatch || p.isDepleted()) {continue;}
            int     assigned = countAssignedWorkers(p, w);
            boolean idle     = p.miners.isEmpty() && currentLoop >= p.lockEndLoop;
            double  dist     = w.position.distanceTo(p.position);
            if (assigned < myAssigned) {
                if (assigned < bestAssigned || (assigned == bestAssigned && dist < bestDist)) {
                    bestAssigned = assigned;
                    bestDist     = dist;
                    bestIdle     = idle;
                    best         = p;
                }
            } else if (idle && !bestIdle && bestAssigned >= myAssigned) {
                bestAssigned = assigned;
                bestDist     = dist;
                bestIdle     = true;
                best         = p;
            } else if (idle && bestIdle && dist < bestDist && bestAssigned >= myAssigned) {
                bestAssigned = assigned;
                bestDist     = dist;
                best         = p;
            }
        }
        return best;
    }


    private double stepOneGasLoop(SimulatedWorker w, double currentLoop) {
        GasSlot slot = w.assignedGasSlot;
        if (slot == null) {return 0;}

        if (w.task == WorkerTask.HARVESTING_GAS) {
            if (slot.insideWorkers.contains(w)) {
                if (currentLoop >= w.phaseEndLoop) {
                    w.cargo = SimulatedWorker.GAS_CARGO;
                    slot.exitBuilding(w);
                    w.task = WorkerTask.RETURNING_GAS;
                    w.resetVelocity(); w.currentSpeed = 0;
                    if (w.gasEntryPosition != null) {
                        w.position = w.gasEntryPosition; w.syncFpFromPosition();
                    }
                    setTargetWithPath(w, gasReturnTarget(slot));
                }
                return 0;
            }
            boolean arrived = physicsHandlesMovement ? w.isAtTarget() : w.moveOneLoop();
            boolean onFinalApproach = (w.waypoints == null || w.waypoints.isEmpty());
            if (onFinalApproach && VelocityBlend.lengthRounded(w.velXFp, w.velYFp) > 0 && w.targetPosition != null) {
                double entrySpeed = SimulatedWorker.GAS_ENTRY_SPEED_FRACTION * SimulatedWorker.MAX_SPEED;
                double entryDist = entrySpeed * entrySpeed / (2.0 * SimulatedWorker.DECELERATION);
                double distToTarget = w.position.distanceTo(w.targetPosition);
                if (distToTarget <= entryDist && slot.canEnter(currentLoop)) {
                    w.gasEntryPosition = w.position;
                    slot.enterBuilding(w, currentLoop);
                    w.phaseEndLoop        = currentLoop + SimulatedWorker.GAS_HARVEST_DURATION_LOOPS;
                    w.geyserWaitStartLoop = -1;
                    return 0;
                }
            }
            if (arrived) {
                if (!w.isAtFinalTarget()) {
                    w.advanceWaypoint();
                } else {
                    if (slot.canEnter(currentLoop)) {
                        w.gasEntryPosition = w.position;
                        slot.enterBuilding(w, currentLoop);
                        w.phaseEndLoop        = currentLoop + SimulatedWorker.GAS_HARVEST_DURATION_LOOPS;
                        w.geyserWaitStartLoop = -1;
                    } else if (w.geyserWaitStartLoop < 0) {
                        w.geyserWaitStartLoop = currentLoop;
                    }
                }
            }
            return 0;
        }

        if (w.task == WorkerTask.RETURNING_GAS) {
            boolean arrived = physicsHandlesMovement ? w.isAtTarget() : w.moveOneLoop();
            if (arrived) {
                if (!w.isAtFinalTarget()) {
                    w.advanceWaypoint();
                    return 0;
                }
                double lockEnd = gasDepositLockEndLoop.getOrDefault(w.baseIndex, 0.0);
                if (currentLoop < lockEnd) {
                    return 0;
                }
                double income = w.cargo;
                w.cargo = 0;
                gasDepositLockEndLoop.put(w.baseIndex, currentLoop + GAS_DEPOSIT_LOCK_LOOPS);
                if (SimulatedWorker.DEPOSIT_DURATION_LOOPS <= 0) {
                    w.task          = WorkerTask.HARVESTING_GAS;
                    w.phaseEndLoop  = 0;
                    w.walkStartLoop = currentLoop;
                    setTargetWithPath(w, gasTarget(slot));
                } else {
                    w.task = WorkerTask.DEPOSITING_GAS;
                    int extraGasWorkers = Math.max(0, totalGasWorkersAtBase(w.baseIndex) - GasSlot.MAX_WORKERS);
                    w.phaseEndLoop = currentLoop + SimulatedWorker.DEPOSIT_DURATION_LOOPS + extraGasWorkers * GAS_DEPOSIT_CONGESTION_PER_WORKER;
                }
                return income;
            }
            return 0;
        }

        if (w.task == WorkerTask.DEPOSITING_GAS) {
            if (currentLoop >= w.phaseEndLoop) {
                w.task          = WorkerTask.HARVESTING_GAS;
                w.phaseEndLoop  = 0;
                w.walkStartLoop = currentLoop;
                setTargetWithPath(w, gasTarget(slot));
            }
            return 0;
        }

        return 0;
    }


    private int countAssignedWorkers(MineralPatch p, SimulatedWorker exclude) {
        int count = 0;
        for (SimulatedWorker other : workers.values()) {
            if (other != exclude && other.assignedPatch == p) {count++;}
        }
        return count;
    }

    private boolean allPatchesHaveTargetingWorkers(int baseIndex, SimulatedWorker exclude) {
        if (baseIndex < 0 || baseIndex >= bases.size()) {return false;}
        for (MineralPatch p : bases.get(baseIndex).patches()) {
            if (!p.isDepleted() && countAssignedWorkers(p, exclude) == 0) {return false;}
        }
        return true;
    }


    private void returnToPatchOrReassign(SimulatedWorker w, double currentLoop) {
        w.walkToPatchAccum = 0;
        if (w.assignedPatch == null || w.assignedPatch.isDepleted()) {
            assignToNearestPatch(w, currentLoop);
            return;
        }
        // No home patch: the next trip targets the patch last mined (physics doc §15b VERIFIED,
        // Finding 4 — 179/179 SC2 trips). assignedPatch still holds it from the trip just finished.
        // No from-base reroute: workers don't check patch occupancy before walking (#840).
        setTargetWithPathFp(w, miningTargetFp(w.assignedPatch, w));
        w.task = WorkerTask.MINING_MINERALS;
    }

    private void assignToNearestPatch(SimulatedWorker w, double currentLoop) {
        if (w.baseIndex < 0 || w.baseIndex >= bases.size()) {
            w.task = WorkerTask.IDLE;
            return;
        }
        BaseEntry    base            = bases.get(w.baseIndex);
        MineralPatch nearest         = null;
        int          nearestAssigned = Integer.MAX_VALUE;
        double       nearestDist     = Double.MAX_VALUE;

        List<MineralPatch> patches = base.patches();
        for (int i = 0; i < patches.size(); i++) {
            MineralPatch p = patches.get(i);
            if (p.isDepleted()) {continue;}
            int    assigned = countAssignedWorkers(p, w);
            double d        = w.position.distanceTo(p.position);
            if (assigned < nearestAssigned || (assigned == nearestAssigned && d < nearestDist)) {
                nearestAssigned = assigned;
                nearestDist     = d;
                nearest         = p;
            }
        }

        if (nearest == null) {
            w.task          = WorkerTask.IDLE;
            w.assignedPatch = null;
            return;
        }

        w.assignedPatch = nearest;
        w.walkToPatchAccum = 0;
        setTargetWithPathFp(w, miningTargetFp(nearest, w));
        w.task = WorkerTask.MINING_MINERALS;
        if (w.isAtFinalTarget()) {
            if (nearest.miners.size() < MineralPatch.MAX_MINERS || nearest.miners.contains(w)) {
                if (!nearest.miners.contains(w)) {nearest.miners.add(w);}
                w.phaseEndLoop     = currentLoop + SimulatedWorker.APPROACH_ANIMATION_LOOPS + SimulatedWorker.MINING_DURATION_LOOPS;
                w.waitingSinceLoop = 0;
                notifyPhase(w.tag, WorkerPhase.WALKING_TO_PATCH, WorkerPhase.MINING, currentLoop);
            }
        }
    }

    private double assignmentDistanceWeight = 1.0;

    void setAssignmentDistanceWeight(double weight) {
        this.assignmentDistanceWeight = weight;
    }
    // SC2 25-loop contention threshold: on arrival at an occupied dock, if the
    // occupant has ≥25 loops of mining left the arriving worker leaves for another
    // patch; if <25 it stays and waits (physics doc §0, decision 2 of #840).
    static final double CONTENTION_REMAINING_THRESHOLD = 25.0;
    static final int RECENTLY_MINED_WINDOW = 170;

    record ArrivalDecision(boolean leave, int targetPatchIndex) {
        static final ArrivalDecision STAY = new ArrivalDecision(false, -1);
    }

    record PatchInfo(
            Point2d centre,
            boolean depleted,
            int workersAtDock,
            double harvesterLr,
            boolean claimed,
            int totalWorkers,
            boolean recentlyMined
    ) {
        boolean isAcceptable() {
            if (claimed) return false;
            if (depleted) return false;
            return workersAtDock == 0
                    || (workersAtDock == 1 && !Double.isNaN(harvesterLr) && harvesterLr <= 24);
        }
    }


    interface RerouteCallback {
        void onReroute(String workerTag, double currentLoop, int fromPatch, int toPatch, double harvesterLr, int workersAtDock, int totalOnPatch);
    }

    RerouteCallback rerouteCallback;

    private PatchInfo[] buildPatchInfos(List<MineralPatch> patches, SimulatedWorker arrival, double currentLoop) {
        PatchInfo[] infos = new PatchInfo[patches.size()];
        for (int i = 0; i < patches.size(); i++) {
            MineralPatch p           = patches.get(i);
            double       harvesterLr = Double.NaN;
            if (!p.miners.isEmpty()) {
                harvesterLr = p.miners.get(0).phaseEndLoop - currentLoop;
            }
            int atDock       = 0;
            int totalWorkers = 0;
            boolean claimed  = false;
            for (SimulatedWorker other : workers.values()) {
                if (other == arrival) {continue;}
                if (other.assignedPatch == p) {
                    totalWorkers++;
                    if ((p.miners.contains(other) && other.cargo <= 0) || other.waitingSinceLoop > 0) {
                        atDock++;
                    } else if (other.rerouted) {
                        claimed = true;
                    }
                }
            }
            boolean recentlyMined = (currentLoop - p.lastMinedLoop) <= RECENTLY_MINED_WINDOW;
            infos[i] = new PatchInfo(p.position, p.isDepleted(), atDock, harvesterLr,
                                     claimed, totalWorkers, recentlyMined);
        }
        return infos;
    }

    static ArrivalDecision evaluateArrival(Point2d arrivalPos,
                                           int currentPatch,
                                           PatchInfo[] patches) {
        PatchInfo self = patches[currentPatch];
        int occupants = self.workersAtDock;
        double minerLr = self.harvesterLr;
        int selfTotal = self.totalWorkers + 1;

        boolean shouldLeave;
        boolean twoPlus = false;
        if (occupants >= 2) {
            twoPlus = true;
            boolean lessBusyExists = false;
            for (int i = 0; i < patches.length; i++) {
                if (i == currentPatch || patches[i].depleted) continue;
                if (patches[i].workersAtDock < occupants) { lessBusyExists = true; break; }
            }
            shouldLeave = lessBusyExists;
        } else if (occupants >= 1 && (Double.isNaN(minerLr) || minerLr >= CONTENTION_REMAINING_THRESHOLD)) {
            boolean acceptableExists = false;
            for (int i = 0; i < patches.length; i++) {
                if (i == currentPatch || patches[i].depleted) continue;
                if (patches[i].isAcceptable() && patches[i].totalWorkers <= selfTotal) { acceptableExists = true; break; }
            }
            shouldLeave = acceptableExists;
        } else {
            // 3-against-none (selfTotal>=3 and some patch has 0 workers) is a
            // measured SC2 rule but needs reliable per-patch totalWorkers tracking
            // that the test PatchInfo cannot yet provide. Deferred.
            shouldLeave = false;
        }

        if (!shouldLeave) return ArrivalDecision.STAY;

        List<MineralPatch> patchObjs = new ArrayList<>();
        for (PatchInfo pi : patches) {
            patchObjs.add(new MineralPatch(pi.centre, 0, pi.depleted ? 0 : 1000));
        }

        // With two or more at the dock the arrival always leaves, but it only goes to a patch that is claimed or busy
        // when no acceptable one exists (physics doc: 18 of 18 such leaves had no acceptable patch). Among those it takes
        // one with the fewest workers (15 of 15 in the recordings, 8 of them with unequal counts).
        record Candidate(int index, boolean acceptable, int unacceptableWorkers, boolean emptyDock, boolean notRecentlyMined,
                          int wholeDistance, int mapScanOrder) {}

        int[] mapScan = computeMapScanOrder(patches);

        List<Candidate> candidates = new ArrayList<>();
        for (int i = 0; i < patches.length; i++) {
            if (i == currentPatch || patches[i].depleted) continue;

            if (twoPlus) {
                if (patches[i].workersAtDock >= occupants) continue;
            } else {
                if (!patches[i].isAcceptable() || patches[i].totalWorkers > selfTotal) continue;
            }

            double d = arrivalPos.distanceTo(patches[i].centre);
            if (isLineBlockedByPatch(arrivalPos, patches[i].centre, patchObjs,
                    patchObjs.get(currentPatch), patchObjs.get(i))) {
                d = Math.floor(d) + 1;
            }
            boolean empty = patches[i].workersAtDock == 0;
            candidates.add(new Candidate(i, patches[i].isAcceptable(),
                    patches[i].isAcceptable() ? 0 : patches[i].totalWorkers, empty, !patches[i].recentlyMined,
                    (int) Math.floor(d), mapScan[i]));
        }

        if (candidates.isEmpty()) return ArrivalDecision.STAY;

        candidates.sort(Comparator
                .comparing(Candidate::acceptable, Comparator.reverseOrder())
                .thenComparingInt(Candidate::unacceptableWorkers)
                .thenComparing(Candidate::emptyDock, Comparator.reverseOrder())
                .thenComparing(Candidate::notRecentlyMined, Comparator.reverseOrder())
                .thenComparingInt(Candidate::wholeDistance)
                .thenComparingInt(Candidate::mapScanOrder));

        return new ArrivalDecision(true, candidates.get(0).index);
    }

    static int[] computeMapScanOrder(PatchInfo[] patches) {
        Integer[] indices = new Integer[patches.length];
        for (int i = 0; i < indices.length; i++) indices[i] = i;
        Arrays.sort(indices, Comparator
                .<Integer>comparingInt(i -> (int) Math.floor(patches[i].centre.y() / 2))
                .thenComparingDouble(i -> patches[i].centre.x()));
        int[] order = new int[patches.length];
        for (int rank = 0; rank < indices.length; rank++) {
            order[indices[rank]] = rank;
        }
        return order;
    }


    private void assignToNearestPatchByDistance(SimulatedWorker w) {
        if (w.baseIndex < 0 || w.baseIndex >= bases.size()) {
            w.task = WorkerTask.IDLE;
            return;
        }
        BaseEntry    base        = bases.get(w.baseIndex);
        MineralPatch nearest     = null;
        double       nearestDist = Double.MAX_VALUE;

        for (MineralPatch p : base.patches()) {
            if (p.isDepleted()) {continue;}
            double d = w.position.distanceTo(p.position);
            if (d < nearestDist) {
                nearestDist = d;
                nearest     = p;
            }
        }

        if (nearest == null) {
            w.task          = WorkerTask.IDLE;
            w.assignedPatch = null;
            return;
        }

        w.assignedPatch    = nearest;
        w.walkToPatchAccum = 0;
        setTargetWithPathFp(w, miningTargetFp(nearest, w));
        w.task = WorkerTask.MINING_MINERALS;
    }

    private void assignWeightedPatch(SimulatedWorker w, double currentLoop) {
        if (w.baseIndex < 0 || w.baseIndex >= bases.size()) {
            w.task = WorkerTask.IDLE;
            return;
        }
        BaseEntry    base      = bases.get(w.baseIndex);
        MineralPatch best      = null;
        double       bestScore = Double.MAX_VALUE;

        Point2d            basePos = base.position();
        List<MineralPatch> patches = base.patches();
        for (int i = 0; i < patches.size(); i++) {
            MineralPatch p = patches.get(i);
            if (p.isDepleted()) {continue;}
            int     assigned = countAssignedWorkers(p, w);
            int[]   dockFp   = miningTargetFp(p, w);
            Point2d dock     = new Point2d(SC2Fixed.toFloat(dockFp[0]), SC2Fixed.toFloat(dockFp[1]));
            double  d        = w.position.distanceTo(dock);
            double  score    = d + assignmentDistanceWeight * assigned;
            if (score < bestScore) {
                bestScore = score;
                best      = p;
            }
        }

        if (best == null) {
            w.task          = WorkerTask.IDLE;
            w.assignedPatch = null;
            return;
        }

        w.assignedPatch    = best;
        w.walkToPatchAccum = 0;
        setTargetWithPathFp(w, miningTargetFp(best, w));
        w.task = WorkerTask.MINING_MINERALS;
    }

    private void assignToNearestAvailablePatch(SimulatedWorker w, double currentLoop) {
        if (w.baseIndex < 0 || w.baseIndex >= bases.size()) {
            w.task = WorkerTask.IDLE;
            return;
        }
        BaseEntry    base      = bases.get(w.baseIndex);
        MineralPatch best      = null;
        double       bestScore = Double.MAX_VALUE;

        for (MineralPatch p : base.patches()) {
            if (p.isDepleted()) {continue;}
            double  d = w.position.distanceTo(p.position);
            boolean freeOnArrival;
            if (p.miners.isEmpty()) {
                freeOnArrival = true;
            } else {
                double walkLoops    = d / (SimulatedWorker.MAX_SPEED * SimulatedWorker.LOOP_DURATION);
                double miningEndsAt = p.miners.get(0).phaseEndLoop;
                freeOnArrival = miningEndsAt <= currentLoop + walkLoops;
            }
            if (!freeOnArrival) {continue;}
            double score     = d;
            if (score < bestScore) {
                bestScore = score;
                best      = p;
            }
        }

        if (best == null) {
            assignToNearestPatch(w, currentLoop);
            return;
        }

        w.assignedPatch = best;
        w.walkToPatchAccum = 0;
        setTargetWithPathFp(w, miningTargetFp(best, w));
        w.task = WorkerTask.MINING_MINERALS;
    }


    int gasSlotCount() {
        return gasSlots.size();
    }

    int totalGasWorkers() {
        return gasSlots.stream().mapToInt(s -> s.assignedWorkers.size()).sum();
    }

    private int totalGasWorkersAtBase(int baseIndex) {
        int count = 0;
        for (GasSlot slot : gasSlots) {
            if (slot.baseIndex == baseIndex) {count += slot.assignedWorkers.size();}
        }
        return count;
    }


    int[] mineralWorkersPerBase() {
        int[] counts = new int[bases.size()];
        for (SimulatedWorker w : workers.values()) {
            if (w.task == WorkerTask.MINING_MINERALS || w.task == WorkerTask.RETURNING_MINERALS
                || w.task == WorkerTask.DEPOSITING_MINERALS || w.task == WorkerTask.TRANSFERRING) {
                if (w.baseIndex >= 0 && w.baseIndex < counts.length) {
                    counts[w.baseIndex]++;
                }
            }
        }
        return counts;
    }

    Point2d mineralCentroidForBase(Point2d basePos) {
        int bestIdx = -1;
        double bestDist = Double.MAX_VALUE;
        for (int i = 0; i < bases.size(); i++) {
            double d = bases.get(i).position().distanceTo(basePos);
            if (d < bestDist) { bestDist = d; bestIdx = i; }
        }
        if (bestIdx < 0) return null;
        List<MineralPatch> patches = bases.get(bestIdx).patches();
        if (patches.isEmpty()) return null;
        float cx = 0, cy = 0;
        for (MineralPatch p : patches) { cx += p.position.x(); cy += p.position.y(); }
        return new Point2d(cx / patches.size(), cy / patches.size());
    }

    record WorkerStateCounts(int mining, int walking, int waiting, int returning, int depositing, int idle, int other) {
        @Override
        public String toString() {
            return String.format("mine=%d walk=%d wait=%d ret=%d dep=%d idle=%d oth=%d", mining, walking, waiting, returning, depositing, idle, other);
        }
    }

    WorkerStateCounts workerStateCounts() {
        int mining = 0, walking = 0, waiting = 0, returning = 0, depositing = 0, idle = 0, other = 0;
        for (SimulatedWorker w : workers.values()) {
            if (w.assignedGasSlot != null) {continue;}
            switch (w.task) {
                case MINING_MINERALS -> {
                    if (w.assignedPatch != null && w.assignedPatch.miners.contains(w)) {
                        mining++;
                    } else if (w.waitingSinceLoop > 0) {waiting++;} else if (!w.isAtTarget()) {walking++;} else {
                        waiting++;
                    }
                }
                case RETURNING_MINERALS -> returning++;
                case DEPOSITING_MINERALS -> depositing++;
                case IDLE -> idle++;
                default -> other++;
            }
        }
        return new WorkerStateCounts(mining, walking, waiting, returning, depositing, idle, other);
    }


    void syncMineralWorkersFromGt(int[] mineralWorkersPerBase) {
        for (int baseIdx = 0; baseIdx < bases.size() && baseIdx < mineralWorkersPerBase.length; baseIdx++) {
            int target = mineralWorkersPerBase[baseIdx];
            int current = countMineralWorkersAtBase(baseIdx);
            if (current > target) {
                int excess = current - target;
                for (SimulatedWorker w : new ArrayList<>(workers.values())) {
                    if (excess <= 0) break;
                    if (w.baseIndex == baseIdx
                            && (w.task == WorkerTask.MINING_MINERALS || w.task == WorkerTask.RETURNING_MINERALS)) {
                        if (w.assignedPatch != null && w.assignedPatch.miners.contains(w)) {
                            w.assignedPatch.miners.remove(w);
                        }
                        w.assignedPatch = null;
                        w.task = WorkerTask.IDLE;
                        excess--;
                    }
                }
            } else if (current < target) {
                int needed = target - current;
                for (SimulatedWorker w : workers.values()) {
                    if (needed <= 0) break;
                    if (w.task == WorkerTask.IDLE) {
                        w.baseIndex = baseIdx;
                        assignToNearestPatch(w, currentTickStartLoop);
                        needed--;
                    }
                }
            }
        }
        rebalanceGasWorkers();
    }

    void syncGasWorkersFromGt(java.util.Map<String, Integer> gasWorkersPerBuilding) {
        for (GasSlot slot : gasSlots) {
            int target = gasWorkersPerBuilding.getOrDefault(slot.buildingTag, 0);
            int current = slot.assignedWorkers.size();
            if (current > target) {
                int excess = current - target;
                for (int i = 0; i < excess && !slot.assignedWorkers.isEmpty(); i++) {
                    SimulatedWorker w = slot.assignedWorkers.remove(slot.assignedWorkers.size() - 1);
                    slot.removeWorker(w);
                    w.assignedGasSlot = null;
            w.gasEntryPosition = null;
                    w.geyserWaitStartLoop = -1;
                    w.task = WorkerTask.IDLE;
                    assignToNearestPatch(w, currentTickStartLoop);
                }
            } else if (current < target) {
                int needed = target - current;
                for (SimulatedWorker w : new ArrayList<>(workers.values())) {
                    if (needed <= 0) break;
                    if (w.baseIndex == slot.baseIndex
                            && (w.task == WorkerTask.MINING_MINERALS
                                || w.task == WorkerTask.RETURNING_MINERALS
                                || w.task == WorkerTask.IDLE)) {
                        if (w.assignedPatch != null && w.assignedPatch.miners.contains(w)) {
                            w.assignedPatch.miners.remove(w);
                        }
                        w.assignedPatch    = null;
                        w.assignedGasSlot  = slot;
                        w.task             = WorkerTask.HARVESTING_GAS;
                        w.phaseEndLoop     = 0;
                        w.walkStartLoop    = currentTickStartLoop;
                        setTargetWithPath(w, gasTarget(slot));
                        w.waitingSinceLoop = 0;
                        slot.assignedWorkers.add(w);
                        needed--;
                    }
                }
            }
        }
    }

    void syncTotalGasWorkers(int target) {
        int current = totalGasWorkers();
        if (current == target) {return;}
        if (current > target) {
            int excess = current - target;
            for (GasSlot slot : gasSlots) {
                while (excess > 0 && !slot.assignedWorkers.isEmpty()) {
                    SimulatedWorker w = slot.assignedWorkers.remove(slot.assignedWorkers.size() - 1);
                    slot.removeWorker(w);
                    w.assignedGasSlot = null;
            w.gasEntryPosition = null;
                    w.geyserWaitStartLoop = -1;
                    w.task            = WorkerTask.IDLE;
                    assignToNearestPatch(w, currentTickStartLoop);
                    excess--;
                }
            }
        } else {
            int needed = target - current;
            for (GasSlot slot : gasSlots) {
                while (needed > 0 && slot.assignedWorkers.size() < GasSlot.MAX_WORKERS) {
                    SimulatedWorker best = null;
                    for (SimulatedWorker w : workers.values()) {
                        if (w.baseIndex != slot.baseIndex) {continue;}
                        if (w.assignedGasSlot != null) {continue;}
                        if (w.task != WorkerTask.MINING_MINERALS && w.task != WorkerTask.RETURNING_MINERALS && w.task != WorkerTask.DEPOSITING_MINERALS && w.task != WorkerTask.IDLE) {
                            continue;
                        }
                        best = w;
                        break;
                    }
                    if (best == null) {break;}
                    if (best.assignedPatch != null && best.assignedPatch.miners.contains(best)) {
                        best.assignedPatch.miners.remove(best);
                    }
                    best.assignedPatch    = null;
                    best.assignedGasSlot  = slot;
                    best.task             = WorkerTask.HARVESTING_GAS;
                    best.phaseEndLoop     = 0;
                    best.walkStartLoop    = currentTickStartLoop;
                    setTargetWithPath(best, gasTarget(slot));
                    best.waitingSinceLoop = 0;
                    slot.assignedWorkers.add(best);
                    needed--;
                }
            }
        }
    }


    private int countMineralWorkersAtBase(int baseIdx) {
        int count = 0;
        for (SimulatedWorker w : workers.values()) {
            if (w.baseIndex == baseIdx
                && (w.task == WorkerTask.MINING_MINERALS || w.task == WorkerTask.RETURNING_MINERALS
                    || w.task == WorkerTask.DEPOSITING_MINERALS || w.task == WorkerTask.TRANSFERRING)) {
                count++;
            }
        }
        return count;
    }

    void pauseAllWorkers() {
        for (SimulatedWorker w : workers.values()) {
            if (w.assignedPatch != null && w.assignedPatch.miners.contains(w)) {
                w.assignedPatch.miners.remove(w);
            }
            w.assignedPatch = null;
            if (w.assignedGasSlot != null) {
                w.assignedGasSlot.removeWorker(w);
                w.assignedGasSlot = null;
            w.gasEntryPosition = null;
                w.geyserWaitStartLoop = -1;
            }
            w.task = WorkerTask.IDLE;
        }
    }


    private record BuildingWorkerReturn(String workerTag, long returnAtTick) {}

    private final List<BuildingWorkerReturn> pendingBuilderReturns = new ArrayList<>();

    void pauseWorkerForBuilding(Point2d buildSite, long returnAtTick) {
        SimulatedWorker nearest     = null;
        double          nearestDist = Double.MAX_VALUE;
        for (SimulatedWorker w : workers.values()) {
            if (w.task != WorkerTask.MINING_MINERALS && w.task != WorkerTask.RETURNING_MINERALS && w.task != WorkerTask.DEPOSITING_MINERALS) {continue;}
            double d = w.position.distanceTo(buildSite);
            if (d < nearestDist) {
                nearestDist = d;
                nearest     = w;
            }
        }
        if (nearest == null) {return;}
        if (nearest.assignedPatch != null && nearest.assignedPatch.miners.contains(nearest)) {
            nearest.assignedPatch.miners.remove(nearest);
        }
        nearest.assignedPatch    = null;
        nearest.task             = WorkerTask.BUILDING;
        nearest.waitingSinceLoop = 0;
        pendingBuilderReturns.add(new BuildingWorkerReturn(nearest.tag, returnAtTick));
    }

    void tickBuilderReturns(long currentTick) {
        var it = pendingBuilderReturns.iterator();
        while (it.hasNext()) {
            var entry = it.next();
            if (currentTick >= entry.returnAtTick()) {
                SimulatedWorker w = workers.get(entry.workerTag());
                if (w != null && w.task == WorkerTask.BUILDING) {
                    assignToNearestPatch(w, currentTickStartLoop);
                }
                it.remove();
            }
        }
    }

    void onWorkerScouting(String tag, double returnAtLoop) {
        SimulatedWorker w = workers.get(tag);
        if (w == null) {return;}
        if (w.assignedPatch != null && w.assignedPatch.miners.contains(w)) {
            w.assignedPatch.miners.remove(w);
        }
        w.assignedPatch = null;
        if (w.assignedGasSlot != null) {
            w.assignedGasSlot.removeWorker(w);
            w.assignedGasSlot = null;
            w.gasEntryPosition = null;
            w.geyserWaitStartLoop = -1;
        }
        w.task             = WorkerTask.SCOUTING;
        w.scoutReturnLoop  = returnAtLoop;
        w.waitingSinceLoop = 0;
    }

    void onWorkerReturnFromScout(String tag) {
        SimulatedWorker w = workers.get(tag);
        if (w == null || w.task != WorkerTask.SCOUTING) {return;}
        w.task = WorkerTask.IDLE;
        assignToNearestPatch(w, currentTickStartLoop);
    }

    void addMule(String tag, Point2d position) {
        int baseIndex = findNearestBaseIndex(position);
        if (baseIndex < 0) {return;}
        SimulatedWorker w = new SimulatedWorker(tag, position, baseIndex);
        w.phaseEndLoop = -1;
        mules.put(tag, w);
        assignMuleToNearestPatch(w);
    }

    void removeMule(String tag) {
        mules.remove(tag);
    }

    private void assignMuleToNearestPatch(SimulatedWorker w) {
        if (w.baseIndex < 0 || w.baseIndex >= bases.size()) {
            w.task = WorkerTask.IDLE;
            return;
        }
        BaseEntry    base        = bases.get(w.baseIndex);
        MineralPatch nearest     = null;
        double       nearestDist = Double.MAX_VALUE;
        for (MineralPatch p : base.patches()) {
            if (p.isDepleted()) {continue;}
            double d = w.position.distanceTo(p.position);
            if (d < nearestDist) {
                nearestDist = d;
                nearest     = p;
            }
        }
        if (nearest == null) {
            w.task = WorkerTask.IDLE;
            return;
        }
        w.assignedPatch = nearest;
        setTargetWithPathFp(w, miningTargetFp(nearest, w));
        w.task         = WorkerTask.MINING_MINERALS;
        w.phaseEndLoop = -1;
    }

    private double stepOneMuleLoop(SimulatedWorker w, double currentLoop) {
        if (w.task == WorkerTask.MINING_MINERALS) {
            if (w.assignedPatch == null) {
                w.task = WorkerTask.IDLE;
                return 0;
            }
            if (!w.isAtTarget()) {
                if (!physicsHandlesMovement) {w.moveOneLoop();}
                if (w.isAtTarget()) {
                    if (!w.isAtFinalTarget()) {
                        w.advanceWaypoint();
                    } else {
                        w.phaseEndLoop = currentLoop + SimulatedWorker.APPROACH_ANIMATION_LOOPS + SimulatedWorker.MINING_DURATION_LOOPS + SC2Data.MULE_MINING_OVERHEAD_LOOPS;
                    }
                }
                return 0;
            }
            if (w.phaseEndLoop < 0) {
                w.phaseEndLoop = currentLoop + SimulatedWorker.APPROACH_ANIMATION_LOOPS + SimulatedWorker.MINING_DURATION_LOOPS + SC2Data.MULE_MINING_OVERHEAD_LOOPS;
                return 0;
            }
            if (currentLoop >= w.phaseEndLoop) {
                w.cargo = w.assignedPatch.harvest(SC2Data.MULE_MINERAL_CARGO);
                w.assignedPatch.lastMinedLoop = currentLoop;
                w.task  = WorkerTask.RETURNING_MINERALS;
                setTargetWithPathFp(w, depositTargetFp(w));
            }
            return 0;
        }

        if (w.task == WorkerTask.RETURNING_MINERALS) {
            boolean arrived = physicsHandlesMovement ? w.isAtTarget() : w.moveOneLoop();
            if (arrived) {
                if (!w.isAtFinalTarget()) {
                    w.advanceWaypoint();
                    return 0;
                }
                double income = w.cargo;
                w.cargo = 0;
                if (SimulatedWorker.DEPOSIT_DURATION_LOOPS <= 0) {
                    returnMuleToPath(w);
                    return income;
                }
                w.task         = WorkerTask.DEPOSITING_MINERALS;
                w.phaseEndLoop = currentLoop + SimulatedWorker.DEPOSIT_DURATION_LOOPS;
                return income;
            }
            return 0;
        }

        if (w.task == WorkerTask.DEPOSITING_MINERALS) {
            if (currentLoop >= w.phaseEndLoop) {
                returnMuleToPath(w);
            }
            return 0;
        }

        return 0;
    }

    private void returnMuleToPath(SimulatedWorker w) {
        if (w.assignedPatch != null && !w.assignedPatch.isDepleted()) {
            setTargetWithPathFp(w, miningTargetFp(w.assignedPatch, w));
            w.task         = WorkerTask.MINING_MINERALS;
            w.phaseEndLoop = -1;
        } else {
            assignMuleToNearestPatch(w);
        }
    }


    private void tickTransferringWorker(SimulatedWorker w) {
        w.moveToward();
        if (w.isAtTarget()) {
            if (!w.isAtFinalTarget()) {
                w.advanceWaypoint();
            } else {
                assignToNearestPatch(w, currentTickStartLoop);
            }
        }
    }


    SimulatedWorker worker(String tag) {
        return workers.get(tag);
    }

    java.util.Collection<SimulatedWorker> allWorkers() {
        return workers.values();
    }

    java.util.Collection<SimulatedWorker> allMules() {
        return mules.values();
    }


    void reset() {
        bases.clear();
        gasSlots.clear();
        workers.clear();
        mules.clear();
        pendingBuilderReturns.clear();
        gasDepositLockEndLoop.clear();
        rng.setSeed(42);
    }

    List<BaseEntry> bases() {return java.util.Collections.unmodifiableList(bases);}

    int[] assignedPatchDistribution(int baseIndex) {
        List<MineralPatch> patches = bases.get(baseIndex).patches();
        int[]              dist    = new int[patches.size()];
        for (SimulatedWorker w : workers.values()) {
            if (w.assignedPatch == null) {continue;}
            for (int i = 0; i < patches.size(); i++) {
                if (w.assignedPatch == patches.get(i)) {
                    dist[i]++;
                    break;
                }
            }
        }
        return dist;
    }


    java.util.Set<String> buildingWorkerTags() {
        java.util.Set<String> tags = new java.util.HashSet<>();
        for (SimulatedWorker w : workers.values()) {
            if (w.task == WorkerTask.BUILDING) tags.add(w.tag);
        }
        return tags;
    }


    void setSeed(long seed) {
        rng.setSeed(seed);
    }




    private int findBaseIndex(String baseTag) {
        for (int i = 0; i < bases.size(); i++) {
            if (bases.get(i).tag().equals(baseTag)) return i;
        }
        return 0;
    }

    private int findNearestBaseIndex(Point2d pos) {
        if (bases.isEmpty()) return -1;
        int nearest = 0;
        double nearestDist = Double.MAX_VALUE;
        for (int i = 0; i < bases.size(); i++) {
            double d = pos.distanceTo(bases.get(i).position());
            if (d < nearestDist) {
                nearestDist = d;
                nearest = i;
            }
        }
        return nearest;
    }

    List<io.quarkmind.sc2.playbook.WorkerSnapshot> workerSnapshots() {
        return java.util.stream.Stream.concat(
                workers.values().stream().map(w -> toWorkerSnapshot(w, false)),
                mules.values().stream().map(w -> toWorkerSnapshot(w, true))
                                             ).toList();
    }

    void addWorkerForTest(SimulatedWorker w) {
        workers.put(w.tag, w);
    }

    void addMuleForTest(SimulatedWorker w) {
        mules.put(w.tag, w);
    }


    private static io.quarkmind.sc2.playbook.WorkerSnapshot toWorkerSnapshot(SimulatedWorker w, boolean mule) {
        boolean carrying = w.cargo > 0;
        io.quarkmind.domain.WorkerAction action = switch (w.task) {
            case MINING_MINERALS -> io.quarkmind.domain.WorkerAction.GATHERING_MINERALS;
            case RETURNING_MINERALS, DEPOSITING_MINERALS -> io.quarkmind.domain.WorkerAction.RETURNING_MINERALS;
            case HARVESTING_GAS -> io.quarkmind.domain.WorkerAction.GATHERING_GAS;
            case RETURNING_GAS, DEPOSITING_GAS -> io.quarkmind.domain.WorkerAction.RETURNING_GAS;
            case IDLE -> io.quarkmind.domain.WorkerAction.IDLE;
            case BUILDING, SCOUTING, TRANSFERRING -> io.quarkmind.domain.WorkerAction.OTHER;
        };
        return new io.quarkmind.sc2.playbook.WorkerSnapshot(w.tag, w.position, action, carrying, mule);
    }
}
