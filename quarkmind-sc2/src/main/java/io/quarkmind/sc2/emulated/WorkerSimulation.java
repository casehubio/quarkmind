package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.Resource;
import io.quarkmind.domain.SC2Data;
import io.quarkmind.domain.UnitType;

import java.util.ArrayList;
import java.util.Collections;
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

    static final float NEXUS_HW = 2.5f;
    static final float NEXUS_HH = 2.5f;
    static final float PATCH_HW = 1.0f;
    static final float PATCH_HH = 0.5f;

    static final float WORKER_DOCK_RADIUS = 0.353f;
    static final float WORKER_DEPOSIT_RADIUS = 0.374f;
    static final float DEPOSIT_DISTANCE = NEXUS_HH + WORKER_DEPOSIT_RADIUS;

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

    private Point2d returnTarget(SimulatedWorker w) {
        Point2d basePos = bases.get(w.baseIndex).position();
        Point2d dockPos = w.assignedPatch != null
                ? miningTarget(w.assignedPatch, w.baseIndex)
                : w.position;
        return rectEdgePoint(basePos, dockPos, NEXUS_HW, NEXUS_HH, WORKER_DEPOSIT_RADIUS);
    }

    static boolean useEdgeToEdge = true;

    private Point2d miningTarget(MineralPatch patch, int baseIndex) {
        if (!useEdgeToEdge) return patch.position;
        return rectEdgePoint(patch.position, bases.get(baseIndex).position(), PATCH_HW, PATCH_HH, WORKER_DOCK_RADIUS);
    }

    private Point2d depositTarget(SimulatedWorker w) {
        if (!useEdgeToEdge) return bases.get(w.baseIndex).position();
        return returnTarget(w);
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
    private final List<boolean[]> deadPatches = new ArrayList<>();
    private final List<Integer>   anchorPatch = new ArrayList<>();
    private static final double   DEAD_PATCH_CLOSE_THRESHOLD = 1.5;

    private boolean[] computeDeadPatches(List<MineralPatch> patches, Point2d basePos) {
        int       n    = patches.size();
        boolean[] dead = new boolean[n];
        if (n < 3) {return dead;}

        Point2d rally = rallySpawnPos(basePos);

        double[] rallyDist = new double[n];
        for (int i = 0; i < n; i++) {
            Point2d dock = rectEdgePoint(patches.get(i).position, basePos, PATCH_HW, PATCH_HH, WORKER_DOCK_RADIUS);
            rallyDist[i] = rally.distanceTo(dock);
        }

        double[][] interDist = new double[n][n];
        for (int i = 0; i < n; i++) {
            Point2d dockI = rectEdgePoint(patches.get(i).position, basePos, PATCH_HW, PATCH_HH, WORKER_DOCK_RADIUS);
            for (int j = i + 1; j < n; j++) {
                Point2d dockJ = rectEdgePoint(patches.get(j).position, basePos, PATCH_HW, PATCH_HH, WORKER_DOCK_RADIUS);
                double  d     = dockI.distanceTo(dockJ);
                interDist[i][j] = d;
                interDist[j][i] = d;
            }
        }

        for (int p = 0; p < n; p++) {
            int closeCloserToRally = 0;
            for (int q = 0; q < n; q++) {
                if (q == p) {continue;}
                if (interDist[p][q] > DEAD_PATCH_CLOSE_THRESHOLD) {continue;}
                if (rallyDist[q] < rallyDist[p]) {closeCloserToRally++;}
            }
            dead[p] = closeCloserToRally >= 2;
        }

        int anchor = -1;
        double bestDepositDist = Double.MAX_VALUE;
        Point2d deposit = edgePoint(basePos, rallySpawnPos(basePos), DEPOSIT_DISTANCE);
        for (int i = 0; i < n; i++) {
            if (dead[i]) continue;
            Point2d dock = rectEdgePoint(patches.get(i).position, basePos, PATCH_HW, PATCH_HH, WORKER_DOCK_RADIUS);
            double d = deposit.distanceTo(dock);
            if (d < bestDepositDist) { bestDepositDist = d; anchor = i; }
        }
        this.anchorPatch.add(anchor);

        return dead;
    }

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
        w.currentSpeed = 0;
        if (pathfinder == null || terrainGrid == null) {
            w.targetPosition = target;
            w.clearWaypoints();
            return;
        }
        java.util.List<Point2d> path = pathfinder.findPath(w.position, target);
        if (path.isEmpty()) {
            w.targetPosition = target;
            w.clearWaypoints();
        } else {
            w.setWaypoints(new java.util.ArrayDeque<>(path));
        }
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
        deadPatches.add(computeDeadPatches(patches, position));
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
        deadPatches.add(computeDeadPatches(patches, position));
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


    static final double INITIAL_WALK_DELAY_LOOPS = 40.0;

    void onInitialWorkers(List<String> tags, Point2d basePosition, String baseTag) {
        int     baseIdx     = findBaseIndex(baseTag);
        Point2d spawnPos    = rallySpawnPos(basePosition);
        int     totalPatches = baseIdx >= 0 && baseIdx < bases.size() ? bases.get(baseIdx).patches().size() : 0;
        int     patchCount   = totalPatches;
        if (baseIdx >= 0 && baseIdx < deadPatches.size()) {
            boolean[] dead = deadPatches.get(baseIdx);
            for (boolean d : dead) { if (d) patchCount--; }
        }
        for (int i = 0; i < tags.size(); i++) {
            SimulatedWorker w = new SimulatedWorker(tags.get(i), spawnPos, baseIdx);
            w.walkStartLoop = INITIAL_WALK_DELAY_LOOPS + i * SimulatedWorker.INITIAL_WORKER_STAGGER_LOOPS;
            workers.put(tags.get(i), w);
            if (i < patchCount) {
                assignToNearestPatch(w, currentTickStartLoop);
            } else {
                assignWeightedPatch(w, currentTickStartLoop);
            }
        }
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
        Point2d spawnPos = rallySpawnPos(basePosition);
        SimulatedWorker w = new SimulatedWorker(tag, spawnPos, baseIdx);
        workers.put(tag, w);
        if (allPatchesHaveHomeWorkers(baseIdx, w)) {
            assignWeightedPatch(w, currentTickStartLoop);
        } else {
            assignToNearestPatch(w, currentTickStartLoop);
        }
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
                    perLoopCallback.onLoop(currentLoop, w.tag, w.position, w.currentSpeed, w.task, w.targetPosition);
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
                            w.currentSpeed = 0;
                            w.position = w.targetPosition;
                            tryStartMining(w, currentLoop);
                        }
                    }
                    continue;
                }
                if (w.currentSpeed > 0) { w.currentSpeed = 0; w.position = w.targetPosition; }
                if (!w.assignedPatch.miners.contains(w)) {
                    if (w.waitingSinceLoop <= 0 && w.assignedPatch == w.homePatch && !w.assignedPatch.miners.isEmpty()
                            && countHomeWorkers(w.homePatch, w) >= REROUTE_MIN_COWORKERS) {
                        // Arrival at HOME patch with active miner — reroute to nearest available
                        // Only when 3+ workers share this patch; at ≤2, workers wait (SC2: 0% switch at 1.5 w/p)
                        BaseEntry rBase = bases.get(w.baseIndex);
                        MineralPatch available = null;
                        double bestDist = Double.MAX_VALUE;
                        for (MineralPatch p : rBase.patches()) {
                            if (p == w.assignedPatch || p.isDepleted()) continue;
                            if (!p.miners.isEmpty() || currentLoop < p.lockEndLoop) continue;
                            double d = w.position.distanceTo(p.position);
                            if (d < bestDist) { bestDist = d; available = p; }
                        }
                        if (available != null) {
                            w.assignedPatch = available;
                            setTargetWithPath(w, miningTarget(available, w.baseIndex));
                            rerouteCount++;
                            continue;
                        }
                    }
                    if (w.waitingSinceLoop <= 0) {
                        // At alternative or no available — wait
                        w.waitingSinceLoop = currentLoop;
                        notifyPhase(w.tag, WorkerPhase.WALKING_TO_PATCH, WorkerPhase.WAITING_FOR_PATCH, currentLoop);
                    }
                    // Secondary reroute: if waiting at home and wait exceeds threshold, re-check
                    // Same saturation guard — at ≤2 workers per patch, wait is short enough
                    if (w.waitingSinceLoop > 0 && w.assignedPatch == w.homePatch
                            && countHomeWorkers(w.homePatch, w) >= REROUTE_MIN_COWORKERS
                            && currentLoop - w.waitingSinceLoop > SimulatedWorker.REROUTE_THRESHOLD_LOOPS) {
                        BaseEntry rBase2 = bases.get(w.baseIndex);
                        MineralPatch available2 = null;
                        double bestDist2 = Double.MAX_VALUE;
                        for (MineralPatch p : rBase2.patches()) {
                            if (p == w.assignedPatch || p.isDepleted()) continue;
                            if (!p.miners.isEmpty() || currentLoop < p.lockEndLoop) continue;
                            double d = w.position.distanceTo(p.position);
                            if (d < bestDist2) { bestDist2 = d; available2 = p; }
                        }
                        if (available2 != null) {
                            w.assignedPatch = available2;
                            setTargetWithPath(w, miningTarget(available2, w.baseIndex));
                            w.waitingSinceLoop = 0;
                            rerouteCount++;
                            continue;
                        }
                    }
                    if (w.waitingSinceLoop <= 0 && currentLoop < w.assignedPatch.lockEndLoop) {return income;}
                    tryStartMining(w, currentLoop);
                    if (!w.assignedPatch.miners.contains(w)) {return income;}
                    continue;
                }
                if (currentLoop >= w.phaseEndLoop) {
                    if (w.cargo <= 0) {
                        double cargo = w.assignedPatch.rich ? SimulatedWorker.RICH_MINERAL_CARGO : SimulatedWorker.MINERAL_CARGO;
                        w.cargo = w.assignedPatch.harvest(cargo);
                        w.phaseEndLoop = currentLoop + SimulatedWorker.POST_PICKUP_LOOPS;
                        loopConsumed = true;
                        continue;
                    }
                    w.assignedPatch.miners.remove(w);
                    w.assignedPatch.lockEndLoop = currentLoop + SimulatedWorker.PATCH_DOCKING_OVERHEAD_LOOPS;
                    w.task = WorkerTask.RETURNING_MINERALS;
                    w.walkToBaseAccum = 0;
                    setTargetWithPath(w, depositTarget(w));
                    notifyPhase(w.tag, WorkerPhase.MINING, WorkerPhase.WALKING_TO_BASE, currentLoop);
                    loopConsumed = true;
                    continue;
                }
                return income;
            }

            if (w.task == WorkerTask.RETURNING_MINERALS) {
                Point2d beforeReturn = w.position;
                double preArrivalSpeed = w.currentSpeed;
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
                            notifyPhase(w.tag, WorkerPhase.WALKING_TO_BASE, WorkerPhase.WALKING_TO_PATCH, currentLoop);
                            returnToPatchOrReassign(w, currentLoop);
                            w.currentSpeed = Math.min(preArrivalSpeed,
                                    SimulatedWorker.ACCELERATION * SimulatedWorker.LOOP_DURATION);
                            return income;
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
                    loopConsumed = true;
                    continue;
                }
                return income;
            }

            return income;
        }
        return income;
    }


    private void tryStartMining(SimulatedWorker w, double currentLoop) {
        if (w.assignedPatch.miners.size() >= MineralPatch.MAX_MINERS) {return;}
        boolean wasWaiting = w.waitingSinceLoop > 0;
        if (!wasWaiting && currentLoop < w.assignedPatch.lockEndLoop) {return;}
        WorkerPhase from = wasWaiting ? WorkerPhase.WAITING_FOR_PATCH : WorkerPhase.WALKING_TO_PATCH;
        w.assignedPatch.miners.add(w);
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
            double  dist     = w.position.distanceTo(miningTarget(p, w.baseIndex));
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
                    w.currentSpeed = 0;
                    if (w.gasEntryPosition != null) {
                        w.position = w.gasEntryPosition;
                    }
                    setTargetWithPath(w, gasReturnTarget(slot));
                }
                return 0;
            }
            boolean arrived = physicsHandlesMovement ? w.isAtTarget() : w.moveOneLoop();
            boolean onFinalApproach = (w.waypoints == null || w.waypoints.isEmpty());
            if (onFinalApproach && w.currentSpeed > 0 && w.targetPosition != null) {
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

    private int countHomeWorkers(MineralPatch p, SimulatedWorker exclude) {
        int count = 0;
        for (SimulatedWorker other : workers.values()) {
            if (other != exclude && other.homePatch == p) {count++;}
        }
        return count;
    }

    private boolean allPatchesHaveHomeWorkers(int baseIndex, SimulatedWorker exclude) {
        if (baseIndex < 0 || baseIndex >= bases.size()) {return false;}
        for (MineralPatch p : bases.get(baseIndex).patches()) {
            if (!p.isDepleted() && countHomeWorkers(p, exclude) == 0) {return false;}
        }
        return true;
    }


    private void returnToPatchOrReassign(SimulatedWorker w, double currentLoop) {
        w.walkToPatchAccum = 0;
        if (w.homePatch == null || w.homePatch.isDepleted()) {
            assignToNearestPatch(w, currentLoop);
            return;
        }
        // SC2 always walks to home patch — contention is resolved on arrival (#840).
        // No from-base reroute: workers don't check patch occupancy before walking.
        w.assignedPatch = w.homePatch;
        setTargetWithPath(w, miningTarget(w.homePatch, w.baseIndex));
        w.task = WorkerTask.MINING_MINERALS;
    }

    private void assignToNearestPatch(SimulatedWorker w, double currentLoop) {
        if (w.baseIndex < 0 || w.baseIndex >= bases.size()) {
            w.task = WorkerTask.IDLE;
            return;
        }
        BaseEntry    base            = bases.get(w.baseIndex);
        boolean[]    dead            = w.baseIndex < deadPatches.size() ? deadPatches.get(w.baseIndex) : null;
        MineralPatch nearest         = null;
        int          nearestAssigned = Integer.MAX_VALUE;
        double       nearestDist     = Double.MAX_VALUE;

        List<MineralPatch> patches = base.patches();
        for (int i = 0; i < patches.size(); i++) {
            MineralPatch p = patches.get(i);
            if (p.isDepleted()) {continue;}
            if (dead != null && i < dead.length && dead[i]) {continue;}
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
        if (w.homePatch == null || w.homePatch.isDepleted()) {
            w.homePatch = nearest;
        }
        w.walkToPatchAccum = 0;
        setTargetWithPath(w, miningTarget(nearest, w.baseIndex));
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
    // SC2 workers at ≤2 per patch wait rather than reroute (0% switch at 1.5 w/p).
// Rerouting only begins at 3+ workers per patch (12.5% switch at 2.0 w/p).
    static final int    REROUTE_MIN_COWORKERS      = 2;


    private void assignWeightedPatch(SimulatedWorker w, double currentLoop) {
        if (w.baseIndex < 0 || w.baseIndex >= bases.size()) {
            w.task = WorkerTask.IDLE;
            return;
        }
        BaseEntry    base      = bases.get(w.baseIndex);
        boolean[]    dead      = w.baseIndex < deadPatches.size() ? deadPatches.get(w.baseIndex) : null;
        MineralPatch best      = null;
        double       bestScore = Double.MAX_VALUE;

        Point2d basePos = base.position();
        List<MineralPatch> patches = base.patches();
        for (int i = 0; i < patches.size(); i++) {
            MineralPatch p = patches.get(i);
            if (p.isDepleted()) {continue;}
            if (dead != null && i < dead.length && dead[i]) {continue;}
            int    assigned = countAssignedWorkers(p, w);
            Point2d dock    = miningTarget(p, w.baseIndex);
            Point2d deposit = edgePoint(basePos, dock, DEPOSIT_DISTANCE);
            double d        = deposit.distanceTo(dock);
            double score    = d + assignmentDistanceWeight * assigned;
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
        w.homePatch        = best;
        w.walkToPatchAccum = 0;
        setTargetWithPath(w, miningTarget(best, w.baseIndex));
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
            int    homeCount = countHomeWorkers(p, w);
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
        if (w.homePatch == null || w.homePatch.isDepleted()) {
            w.homePatch = best;
        }
        w.walkToPatchAccum = 0;
        setTargetWithPath(w, miningTarget(best, w.baseIndex));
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
        setTargetWithPath(w, miningTarget(nearest, w.baseIndex));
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
                w.task  = WorkerTask.RETURNING_MINERALS;
                setTargetWithPath(w, depositTarget(w));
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
            setTargetWithPath(w, miningTarget(w.assignedPatch, w.baseIndex));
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
        deadPatches.clear();
        gasSlots.clear();
        workers.clear();
        mules.clear();
        pendingBuilderReturns.clear();
        gasDepositLockEndLoop.clear();
        rng.setSeed(42);
    }

    List<BaseEntry> bases() {return java.util.Collections.unmodifiableList(bases);}

    int[] homePatchDistribution(int baseIndex) {
        List<MineralPatch> patches = bases.get(baseIndex).patches();
        int[]              dist    = new int[patches.size()];
        for (SimulatedWorker w : workers.values()) {
            if (w.homePatch == null) {continue;}
            for (int i = 0; i < patches.size(); i++) {
                if (w.homePatch == patches.get(i)) {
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
