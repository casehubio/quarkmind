package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.Resource;
import io.quarkmind.domain.SC2Data;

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
    static       double WAIT_ABSORPTION_THRESHOLD = Double.MAX_VALUE;
    static       double MIN_APPROACH_AFTER_WAIT = 0;
    static       boolean TILE_CENTER_SNAP = true;

    static       boolean WAYPOINT_SPEED_RESET = true;
    static       double  WAYPOINT_SPEED_FACTOR = 1.0;
    int rerouteCount;


    static int[] edgePointFp(int centerXFp, int centerYFp, int towardXFp, int towardYFp, int radiusFp) {
        int dxFp   = towardXFp - centerXFp;
        int dyFp   = towardYFp - centerYFp;
        int distFp = SC2Math.sqrt(SC2Fixed.mul(dxFp, dxFp) + SC2Fixed.mul(dyFp, dyFp));
        if (distFp < 41) {return new int[]{centerXFp, centerYFp};}
        int rx = centerXFp + SC2Fixed.div(SC2Fixed.mul(dxFp, radiusFp), distFp);
        int ry = centerYFp + SC2Fixed.div(SC2Fixed.mul(dyFp, radiusFp), distFp);
        return new int[]{rx, ry};
    }

    static int distanceFp(int x1Fp, int y1Fp, int x2Fp, int y2Fp) {
        int dx = x1Fp - x2Fp;
        int dy = y1Fp - y2Fp;
        return SC2Math.sqrt(SC2Fixed.mul(dx, dx) + SC2Fixed.mul(dy, dy));
    }


    static Point2d edgePoint(Point2d center, Point2d toward, float radius) {
        int[] result = edgePointFp(
                SC2Fixed.fromFloat(center.x()), SC2Fixed.fromFloat(center.y()),
                SC2Fixed.fromFloat(toward.x()), SC2Fixed.fromFloat(toward.y()),
                SC2Fixed.fromString(String.valueOf(radius)));
        return new Point2d(SC2Fixed.toFloat(result[0]), SC2Fixed.toFloat(result[1]));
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
    static final int TOWN_HALL_RADIUS_FP = SC2Fixed.fromString("2.75");
    static final int MINERAL_PATCH_RADIUS_FP = SC2Fixed.fromString("1.5");
    static final int GAS_BUILDING_RADIUS_FP = SC2Fixed.fromString("1.5");
    /**
     * Left over from the circular gather range (#881), which #895 replaced by the outline of the footprint.
     * No effect on the walk.
     */
    static final int PATCH_GATHER_RADIUS_FP = SC2Fixed.fromString("0.375");
    /** Left over from the circular gather range (#881), like {@link #PATCH_GATHER_RADIUS_FP}. No effect on the walk. */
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
        int[] result = rectEdgePointFp(
                SC2Fixed.fromFloat(center.x()), SC2Fixed.fromFloat(center.y()),
                SC2Fixed.fromFloat(toward.x()), SC2Fixed.fromFloat(toward.y()),
                SC2Fixed.fromString(String.valueOf(hw)), SC2Fixed.fromString(String.valueOf(hh)),
                SC2Fixed.fromString(String.valueOf(workerRadius)));
        return new Point2d(SC2Fixed.toFloat(result[0]), SC2Fixed.toFloat(result[1]));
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
        int dxFp = SC2Fixed.abs(SC2Fixed.fromFloat(workerPos.x()) - SC2Fixed.fromFloat(patchPos.x()));
        int dyFp = SC2Fixed.abs(SC2Fixed.fromFloat(workerPos.y()) - SC2Fixed.fromFloat(patchPos.y()));
        if (dxFp <= PATCH_HW_FP && dyFp <= PATCH_HH_FP + ARRIVAL_OUTLINE_RADIUS_FP) {return true;}
        if (dyFp <= PATCH_HH_FP && dxFp <= PATCH_HW_FP + ARRIVAL_OUTLINE_RADIUS_FP) {return true;}
        if (dxFp <= PATCH_HW_FP + ARRIVAL_OUTLINE_RADIUS_FP && dyFp <= PATCH_HH_FP + ARRIVAL_OUTLINE_RADIUS_FP) {
            int cdxFp = dxFp - PATCH_HW_FP;
            int cdyFp = dyFp - PATCH_HH_FP;
            return SC2Fixed.mul(cdxFp, cdxFp) + SC2Fixed.mul(cdyFp, cdyFp)
                   <= SC2Fixed.mul(ARRIVAL_OUTLINE_RADIUS_FP, ARRIVAL_OUTLINE_RADIUS_FP);
        }
        return false;
    }

    static Point2d depositEdgePoint(Point2d center, Point2d toward, float hw, float hh, float workerRadius, float chamfer) {
        int[] result = depositEdgePointFp(
                SC2Fixed.fromFloat(center.x()), SC2Fixed.fromFloat(center.y()),
                SC2Fixed.fromFloat(toward.x()), SC2Fixed.fromFloat(toward.y()),
                SC2Fixed.fromString(String.valueOf(hw)), SC2Fixed.fromString(String.valueOf(hh)),
                SC2Fixed.fromString(String.valueOf(workerRadius)),
                SC2Fixed.fromString(String.valueOf(chamfer)));
        return new Point2d(SC2Fixed.toFloat(result[0]), SC2Fixed.toFloat(result[1]));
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
     * The worker steers for the centre of the patch. The walk ends on the first loop inside the outline:
     * the 2×1 footprint grown by 0.375 tiles, with round corners (#895).
     * See docs/sc2-physics-constants.md §0 "How a worker walks".
     */
    private int[] miningTargetFp(MineralPatch patch, SimulatedWorker w) {
        int pcx = SC2Fixed.fromFloat(patch.position.x());
        int pcy = SC2Fixed.fromFloat(patch.position.y());
        if (!useEdgeToEdge) {
            w.clearOutline();
            return new int[]{pcx, pcy};
        }
        w.setOutline(PATCH_HW_FP, PATCH_HH_FP, ARRIVAL_OUTLINE_RADIUS_FP, 0);
        w.setPath(pathTo(w.baseIndex, patch));
        return new int[]{pcx, pcy};
    }

    private int[] depositTargetFp(SimulatedWorker w) {
        Point2d basePos = bases.get(w.baseIndex).position();
        int     bx      = SC2Fixed.fromFloat(basePos.x());
        int     by      = SC2Fixed.fromFloat(basePos.y());
        if (!useEdgeToEdge) {
            w.clearOutline();
            return new int[]{bx, by};
        }
        w.setOutline(NEXUS_HW_FP, NEXUS_HH_FP, WORKER_DEPOSIT_RADIUS_FP, NEXUS_CHAMFER_FP);
        w.setPath(pathTo(w.baseIndex, null));
        return new int[]{bx, by};
    }

    /** What stands round a base, and which footprint is which patch. */
    private record Site(BaseLayout layout, Map<MineralPatch, BaseLayout.Footprint> footprints) {}

    private final Map<Integer, Site> sites   = new java.util.HashMap<>();   // by base; built when the first worker sets off
    private List<Resource>           geysers = List.of();

    /** All geysers of the map. Like the patches of {@link EmulatedGame} they stay when the game is reset. */
    void setGeysers(List<Resource> geysers) {
        this.geysers = List.copyOf(geysers);
        sites.clear();
    }

    /** SC2's way to a patch of the base, or home when patch is null. Null when the patch is mined out: nothing stands there. */
    private PathFinder pathTo(int baseIndex, MineralPatch patch) {
        if (baseIndex < 0 || baseIndex >= bases.size()) {return null;}
        Site site = sites.computeIfAbsent(baseIndex, i -> site(bases.get(i)));
        for (MineralPatch p : bases.get(baseIndex).patches()) {
            if (p.isDepleted() && site.footprints.containsKey(p)) {
                Map<MineralPatch, BaseLayout.Footprint> left = new java.util.IdentityHashMap<>(site.footprints);
                site = new Site(site.layout.without(left.remove(p)), left);
                sites.put(baseIndex, site);
            }
        }
        if (patch == null) {return site.layout.to(site.layout.townHall());}
        return site.footprints.containsKey(patch) ? site.layout.to(site.footprints.get(patch)) : null;
    }

    /**
     * The order in which SC2 made patches and geysers decides ties in its mesh. Their tags hold it, as SC2 counts upwards. Without such
     * tags: the patches as they are listed, then the geysers. The town hall comes last.
     */
    private Site site(BaseEntry base) {
        record Made(String tag, BaseLayout.Footprint footprint) {}
        Map<MineralPatch, BaseLayout.Footprint> footprints = new java.util.IdentityHashMap<>();
        List<Made>                              made       = new ArrayList<>();
        for (MineralPatch p : base.patches()) {
            footprints.put(p, BaseLayout.Footprint.patch(p.posXFp, p.posYFp));
            made.add(new Made(p.tag, footprints.get(p)));
        }
        for (Resource g : geysers) {
            if (g.position().distanceTo(base.position()) <= RESOURCE_REACH) {
                made.add(new Made(g.tag(), BaseLayout.Footprint.geyser(SC2Fixed.fromFloat(g.position().x()), SC2Fixed.fromFloat(g.position().y()))));
            }
        }
        if (made.stream().allMatch(m -> m.tag != null && !m.tag.isEmpty() && m.tag.length() < 20 && m.tag.chars().allMatch(Character::isDigit))) {
            made.sort(Comparator.comparing(m -> new java.math.BigInteger(m.tag)));
        }
        List<BaseLayout.Footprint> inOrder = new ArrayList<>(made.stream().map(Made::footprint).toList());
        inOrder.add(BaseLayout.Footprint.townHall(SC2Fixed.fromFloat(base.position().x()), SC2Fixed.fromFloat(base.position().y())));
        return new Site(BaseLayout.of(inOrder, terrainGrid), footprints);
    }

    /** Patches and geysers up to so many tiles from a town hall belong to it. */
    static final int RESOURCE_REACH = 12;


    private Point2d gasTarget(GasSlot slot) {
        if (!useEdgeToEdge) {return slot.position;}
        int radiusFp = GAS_BUILDING_RADIUS_FP - SimulatedWorker.ARRIVAL_THRESHOLD_FP;
        int[] result = edgePointFp(
                SC2Fixed.fromFloat(slot.position.x()), SC2Fixed.fromFloat(slot.position.y()),
                SC2Fixed.fromFloat(bases.get(slot.baseIndex).position().x()),
                SC2Fixed.fromFloat(bases.get(slot.baseIndex).position().y()),
                radiusFp);
        return new Point2d(SC2Fixed.toFloat(result[0]), SC2Fixed.toFloat(result[1]));
    }

    private Point2d gasReturnTarget(GasSlot slot) {
        if (!useEdgeToEdge) {return bases.get(slot.baseIndex).position();}
        int radiusFp = TOWN_HALL_RADIUS_FP - SimulatedWorker.ARRIVAL_THRESHOLD_FP;
        int[] result = edgePointFp(
                SC2Fixed.fromFloat(bases.get(slot.baseIndex).position().x()),
                SC2Fixed.fromFloat(bases.get(slot.baseIndex).position().y()),
                SC2Fixed.fromFloat(slot.position.x()), SC2Fixed.fromFloat(slot.position.y()),
                radiusFp);
        return new Point2d(SC2Fixed.toFloat(result[0]), SC2Fixed.toFloat(result[1]));
    }


    record BaseEntry(String tag, Point2d position, List<MineralPatch> patches) {}

    private final List<BaseEntry> bases = new ArrayList<>();




    private final List<GasSlot> gasSlots = new ArrayList<>();
    private final Map<String, SimulatedWorker> workers = new LinkedHashMap<>();
    private final Map<String, SimulatedWorker> mules   = new LinkedHashMap<>();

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
        this.terrainGrid = terrainGrid;
        this.pathfinder  = null;
    }

    void setTerrainGrid(io.quarkmind.domain.TerrainGrid grid) {
        this.terrainGrid = grid;
        this.pathfinder  = null;
        sites.clear();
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

    /**
     * Sends a worker to a patch or home. At its own base it walks by the rules of {@link SimulatedWorker} alone: straight or by
     * the corner points, never by the NavMesh (#897). Only a worker that comes from another base gets a NavMesh path.
     */
    private void setTargetWithPathFp(SimulatedWorker w, int[] targetFp) {
        w.targetXFp      = targetFp[0];
        w.targetYFp      = targetFp[1];
        w.targetPosition = new Point2d(SC2Fixed.toFloat(targetFp[0]), SC2Fixed.toFloat(targetFp[1]));
        w.resetVelocity();
        w.currentSpeed = 0;
        w.clearWaypoints();
        if (pathfinder == null || terrainGrid == null || findNearestBaseIndex(w.position) == w.baseIndex) {return;}
        java.util.List<Point2d> path = pathfinder.findPath(w.position, w.targetPosition);
        if (!path.isEmpty()) {w.setWaypoints(new java.util.ArrayDeque<>(path));}
    }


    double rerouteDistance(Point2d from, Point2d to) {
        int fromXFp = SC2Fixed.fromFloat(from.x());
        int fromYFp = SC2Fixed.fromFloat(from.y());
        int toXFp   = SC2Fixed.fromFloat(to.x());
        int toYFp   = SC2Fixed.fromFloat(to.y());
        if (pathfinder == null) {
            return SC2Fixed.toDouble(distanceFp(fromXFp, fromYFp, toXFp, toYFp));
        }
        java.util.List<Point2d> path = pathfinder.findPath(from, to);
        if (path.size() < 2) {
            return SC2Fixed.toDouble(distanceFp(fromXFp, fromYFp, toXFp, toYFp));
        }
        int totalFp = 0;
        for (int i = 1; i < path.size(); i++) {
            totalFp += distanceFp(SC2Fixed.fromFloat(path.get(i - 1).x()), SC2Fixed.fromFloat(path.get(i - 1).y()),
                                  SC2Fixed.fromFloat(path.get(i).x()), SC2Fixed.fromFloat(path.get(i).y()));
        }
        return SC2Fixed.toDouble(totalFp);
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
        int fromXFp = SC2Fixed.fromFloat(from.x()), fromYFp = SC2Fixed.fromFloat(from.y());
        int toXFp   = SC2Fixed.fromFloat(to.x()), toYFp = SC2Fixed.fromFloat(to.y());
        for (MineralPatch p : patches) {
            if (p == exclude1 || p == exclude2) {continue;}
            if (p.isDepleted()) {continue;}
            if (lineIntersectsRectFp(fromXFp, fromYFp, toXFp, toYFp, p.posXFp, p.posYFp, PATCH_HW_FP, PATCH_HH_FP)) {
                return true;
            }
        }
        return false;
    }

    static boolean lineIntersectsRectFp(int p1xFp, int p1yFp, int p2xFp, int p2yFp,
                                        int cxFp, int cyFp, int hwFp, int hhFp) {
        int minXFp = cxFp - hwFp, maxXFp = cxFp + hwFp;
        int minYFp = cyFp - hhFp, maxYFp = cyFp + hhFp;
        if (p1xFp >= minXFp && p1xFp <= maxXFp && p1yFp >= minYFp && p1yFp <= maxYFp) {return true;}
        if (p2xFp >= minXFp && p2xFp <= maxXFp && p2yFp >= minYFp && p2yFp <= maxYFp) {return true;}
        int dxFp = p2xFp - p1xFp;
        int dyFp = p2yFp - p1yFp;
        if (dxFp != 0) {
            int tFp = SC2Fixed.div(minXFp - p1xFp, dxFp);
            if (tFp >= 0 && tFp <= SC2Fixed.ONE) {
                int yFp = p1yFp + SC2Fixed.mul(tFp, dyFp);
                if (yFp >= minYFp && yFp <= maxYFp) {return true;}
            }
            tFp = SC2Fixed.div(maxXFp - p1xFp, dxFp);
            if (tFp >= 0 && tFp <= SC2Fixed.ONE) {
                int yFp = p1yFp + SC2Fixed.mul(tFp, dyFp);
                if (yFp >= minYFp && yFp <= maxYFp) {return true;}
            }
        }
        if (dyFp != 0) {
            int tFp = SC2Fixed.div(minYFp - p1yFp, dyFp);
            if (tFp >= 0 && tFp <= SC2Fixed.ONE) {
                int xFp = p1xFp + SC2Fixed.mul(tFp, dxFp);
                if (xFp >= minXFp && xFp <= maxXFp) {return true;}
            }
            tFp = SC2Fixed.div(maxYFp - p1yFp, dyFp);
            if (tFp >= 0 && tFp <= SC2Fixed.ONE) {
                int xFp = p1xFp + SC2Fixed.mul(tFp, dxFp);
                if (xFp >= minXFp && xFp <= maxXFp) {return true;}
            }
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
            patches.add(new MineralPatch(r.tag(), r.position(), baseIdx, r.remaining(), r.rich()));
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
        if (centroid == null) {return basePos;}
        int[] result = rectEdgePointFp(
                SC2Fixed.fromFloat(basePos.x()), SC2Fixed.fromFloat(basePos.y()),
                SC2Fixed.fromFloat(centroid.x()), SC2Fixed.fromFloat(centroid.y()),
                NEXUS_HW_FP, NEXUS_HH_FP, WORKER_DEPOSIT_RADIUS_FP);
        return new Point2d(SC2Fixed.toFloat(result[0]), SC2Fixed.toFloat(result[1]));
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

    /**
     * One tick without the physics engine: the same three calls the engine makes, so both ways run the same code (#897).
     */
    TickIncome tick(double tickStartLoop) {
        preparePhysicsTick(tickStartLoop);
        for (int loop = 0; loop < SimulatedWorker.LOOPS_PER_TICK; loop++) {stepOneLoop(tickStartLoop + loop);}
        return finishPhysicsTick();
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
    }

    void stepOneLoop(double currentLoop) {
        this.currentTickStartLoop = currentLoop;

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

        if (perLoopCallback != null) {
            for (SimulatedWorker w : physMineralWorkers) {
                perLoopCallback.onLoop(currentLoop, w.tag, w.position, w.currentSpeedFromVelocity(), w.task, w.targetPosition);
            }
        }
    }

    TickIncome finishPhysicsTick() {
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
                    boolean arrived = w.moveOneLoop();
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
                boolean arrived = w.moveOneLoop();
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
        BaseEntry    base         = bases.get(w.baseIndex);
        int          myAssigned   = countAssignedWorkers(w.assignedPatch, w);
        MineralPatch best         = null;
        int          bestDistFp   = Integer.MAX_VALUE;
        boolean      bestIdle     = false;
        int          bestAssigned = Integer.MAX_VALUE;
        for (MineralPatch p : base.patches()) {
            if (p == w.assignedPatch || p.isDepleted()) {continue;}
            int     assigned = countAssignedWorkers(p, w);
            boolean idle     = p.miners.isEmpty() && currentLoop >= p.lockEndLoop;
            int     distFp   = distanceFp(w.posXFp, w.posYFp, p.posXFp, p.posYFp);
            if (assigned < myAssigned) {
                if (assigned < bestAssigned || (assigned == bestAssigned && distFp < bestDistFp)) {
                    bestAssigned = assigned;
                    bestDistFp   = distFp;
                    bestIdle     = idle;
                    best         = p;
                }
            } else if (idle && !bestIdle && bestAssigned >= myAssigned) {
                bestAssigned = assigned;
                bestDistFp   = distFp;
                bestIdle     = true;
                best         = p;
            } else if (idle && bestIdle && distFp < bestDistFp && bestAssigned >= myAssigned) {
                bestAssigned = assigned;
                bestDistFp   = distFp;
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
            boolean arrived = w.moveOneLoop();
            boolean onFinalApproach = (w.waypoints == null || w.waypoints.isEmpty());
            if (onFinalApproach && VelocityBlend.lengthRounded(w.velXFp, w.velYFp) > 0 && w.targetPosition != null) {
                int distToTargetFp = distanceFp(w.posXFp, w.posYFp, w.targetXFp, w.targetYFp);
                if (distToTargetFp <= SimulatedWorker.GAS_ENTRY_DIST_FP && slot.canEnter(currentLoop)) {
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
            boolean arrived = w.moveOneLoop();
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
        int          nearestDistFp   = Integer.MAX_VALUE;

        List<MineralPatch> patches = base.patches();
        for (int i = 0; i < patches.size(); i++) {
            MineralPatch p = patches.get(i);
            if (p.isDepleted()) {continue;}
            int assigned = countAssignedWorkers(p, w);
            int dFp      = distanceFp(w.posXFp, w.posYFp, p.posXFp, p.posYFp);
            if (assigned < nearestAssigned || (assigned == nearestAssigned && dFp < nearestDistFp)) {
                nearestAssigned = assigned;
                nearestDistFp   = dFp;
                nearest         = p;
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
        if (w.isAtFinalTarget()) {
            if (nearest.miners.size() < MineralPatch.MAX_MINERS || nearest.miners.contains(w)) {
                if (!nearest.miners.contains(w)) {nearest.miners.add(w);}
                w.phaseEndLoop     = currentLoop + SimulatedWorker.APPROACH_ANIMATION_LOOPS + SimulatedWorker.MINING_DURATION_LOOPS;
                w.waitingSinceLoop = 0;
                notifyPhase(w.tag, WorkerPhase.WALKING_TO_PATCH, WorkerPhase.MINING, currentLoop);
            }
        }
    }

    private int assignmentDistanceWeightFp = SC2Fixed.ONE;

    void setAssignmentDistanceWeight(double weight) {
        this.assignmentDistanceWeightFp = SC2Fixed.fromString(String.valueOf(weight));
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
            int centreFpX,
            int centreFpY,
            boolean depleted,
            int workersAtDock,
            double harvesterLr,
            boolean claimed,
            int totalWorkers,
            boolean recentlyMined
    ) {
        boolean isAcceptable() {
            if (claimed) {return false;}
            if (depleted) {return false;}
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
            infos[i] = new PatchInfo(p.position, p.posXFp, p.posYFp, p.isDepleted(), atDock, harvesterLr,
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

        int arrXFp = SC2Fixed.fromFloat(arrivalPos.x());
        int arrYFp = SC2Fixed.fromFloat(arrivalPos.y());
        List<Candidate> candidates = new ArrayList<>();
        for (int i = 0; i < patches.length; i++) {
            if (i == currentPatch || patches[i].depleted) continue;

            if (twoPlus) {
                if (patches[i].workersAtDock >= occupants) continue;
            } else {
                if (!patches[i].isAcceptable() || patches[i].totalWorkers > selfTotal) continue;
            }

            int dFp = distanceFp(arrXFp, arrYFp, patches[i].centreFpX, patches[i].centreFpY);
            int wholeDistance = dFp >> 12;
            if (isLineBlockedByPatch(arrivalPos, patches[i].centre, patchObjs,
                    patchObjs.get(currentPatch), patchObjs.get(i))) {
                wholeDistance += 1;
            }
            boolean empty = patches[i].workersAtDock == 0;
            candidates.add(new Candidate(i, patches[i].isAcceptable(),
                    patches[i].isAcceptable() ? 0 : patches[i].totalWorkers, empty, !patches[i].recentlyMined,
                    wholeDistance, mapScan[i]));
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
                .<Integer>comparingInt(i -> patches[i].centreFpY >> 13)
                .thenComparingInt(i -> patches[i].centreFpX));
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
        BaseEntry    base          = bases.get(w.baseIndex);
        MineralPatch nearest       = null;
        int          nearestDistFp = Integer.MAX_VALUE;

        for (MineralPatch p : base.patches()) {
            if (p.isDepleted()) {continue;}
            int dFp = distanceFp(w.posXFp, w.posYFp, p.posXFp, p.posYFp);
            if (dFp < nearestDistFp) {
                nearestDistFp = dFp;
                nearest       = p;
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
        BaseEntry    base        = bases.get(w.baseIndex);
        MineralPatch best        = null;
        int          bestScoreFp = Integer.MAX_VALUE;

        List<MineralPatch> patches = base.patches();
        for (int i = 0; i < patches.size(); i++) {
            MineralPatch p = patches.get(i);
            if (p.isDepleted()) {continue;}
            int   assigned = countAssignedWorkers(p, w);
            int[] dockFp   = miningTargetFp(p, w);
            int   dFp      = distanceFp(w.posXFp, w.posYFp, dockFp[0], dockFp[1]);
            int   scoreFp  = dFp + assignmentDistanceWeightFp * assigned;
            if (scoreFp < bestScoreFp) {
                bestScoreFp = scoreFp;
                best        = p;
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
        BaseEntry    base        = bases.get(w.baseIndex);
        MineralPatch best        = null;
        int          bestScoreFp = Integer.MAX_VALUE;

        for (MineralPatch p : base.patches()) {
            if (p.isDepleted()) {continue;}
            int     dFp = distanceFp(w.posXFp, w.posYFp, p.posXFp, p.posYFp);
            boolean freeOnArrival;
            if (p.miners.isEmpty()) {
                freeOnArrival = true;
            } else {
                double walkLoops    = dFp / (double) VelocityBlend.CAP;
                double miningEndsAt = p.miners.get(0).phaseEndLoop;
                freeOnArrival = miningEndsAt <= currentLoop + walkLoops;
            }
            if (!freeOnArrival) {continue;}
            if (dFp < bestScoreFp) {
                bestScoreFp = dFp;
                best        = p;
            }
        }

        if (best == null) {
            assignToNearestPatch(w, currentLoop);
            return;
        }

        w.assignedPatch    = best;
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
        int baseFpX = SC2Fixed.fromFloat(basePos.x());
        int baseFpY = SC2Fixed.fromFloat(basePos.y());
        int bestIdx = -1;
        int bestDistFp = Integer.MAX_VALUE;
        for (int i = 0; i < bases.size(); i++) {
            int dFp = distanceFp(SC2Fixed.fromFloat(bases.get(i).position().x()),
                                 SC2Fixed.fromFloat(bases.get(i).position().y()),
                                 baseFpX, baseFpY);
            if (dFp < bestDistFp) {
                bestDistFp = dFp;
                bestIdx    = i;
            }
        }
        if (bestIdx < 0) {return null;}
        List<MineralPatch> patches = bases.get(bestIdx).patches();
        if (patches.isEmpty()) {return null;}
        int cxFp = 0, cyFp = 0;
        for (MineralPatch p : patches) {
            cxFp += p.posXFp;
            cyFp += p.posYFp;
        }
        cxFp /= patches.size();
        cyFp /= patches.size();
        return new Point2d(SC2Fixed.toFloat(cxFp), SC2Fixed.toFloat(cyFp));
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
        SimulatedWorker nearest       = null;
        int             nearestDistFp = Integer.MAX_VALUE;
        int siteXFp = SC2Fixed.fromFloat(buildSite.x());
        int siteYFp = SC2Fixed.fromFloat(buildSite.y());
        for (SimulatedWorker w : workers.values()) {
            if (w.task != WorkerTask.MINING_MINERALS && w.task != WorkerTask.RETURNING_MINERALS && w.task != WorkerTask.DEPOSITING_MINERALS) {continue;}
            int dFp = distanceFp(w.posXFp, w.posYFp, siteXFp, siteYFp);
            if (dFp < nearestDistFp) {
                nearestDistFp = dFp;
                nearest       = w;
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
        BaseEntry    base          = bases.get(w.baseIndex);
        MineralPatch nearest       = null;
        int          nearestDistFp = Integer.MAX_VALUE;
        for (MineralPatch p : base.patches()) {
            if (p.isDepleted()) {continue;}
            int dFp = distanceFp(w.posXFp, w.posYFp, p.posXFp, p.posYFp);
            if (dFp < nearestDistFp) {
                nearestDistFp = dFp;
                nearest       = p;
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
                w.moveOneLoop();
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
            boolean arrived = w.moveOneLoop();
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
        sites.clear();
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
        if (bases.isEmpty()) {return -1;}
        int nearest       = 0;
        int nearestDistFp = Integer.MAX_VALUE;
        int posXFp        = SC2Fixed.fromFloat(pos.x());
        int posYFp        = SC2Fixed.fromFloat(pos.y());
        for (int i = 0; i < bases.size(); i++) {
            int dFp = distanceFp(posXFp, posYFp,
                                 SC2Fixed.fromFloat(bases.get(i).position().x()),
                                 SC2Fixed.fromFloat(bases.get(i).position().y()));
            if (dFp < nearestDistFp) {
                nearestDistFp = dFp;
                nearest       = i;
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
