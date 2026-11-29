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
    static final float MINERAL_PATCH_RADIUS = 1.0f;
    static final float GAS_BUILDING_RADIUS  = 1.5f;
    static       float LOW_SATURATION_DODGE_SCALE = WorkerPhysicsConfig.DEFAULT_LOW_SATURATION_DODGE_SCALE;
    static       double WAIT_ABSORPTION_THRESHOLD = Double.MAX_VALUE;
    static       float  HIGH_SATURATION_DODGE_SCALE = 1.0f;
    static       boolean COLLISION_ENABLED = true;
    static       double MIN_APPROACH_AFTER_WAIT = 0;
    static       boolean TILE_CENTER_SNAP = true;
    static       boolean APPROACH_WALK_EXTENSION = false;
    static       boolean WAYPOINT_SPEED_RESET = true;
    static       double  WAYPOINT_SPEED_FACTOR = 1.0;


    static Point2d edgePoint(Point2d center, Point2d toward, float radius) {
        float dx   = toward.x() - center.x();
        float dy   = toward.y() - center.y();
        float dist = (float) Math.sqrt(dx * dx + dy * dy);
        if (dist < 0.01f) {return center;}
        return new Point2d(center.x() + dx / dist * radius, center.y() + dy / dist * radius);
    }

    private Point2d returnTarget(SimulatedWorker w) {
        Point2d basePos  = bases.get(w.baseIndex).position();
        Point2d patchPos = w.assignedPatch != null ? w.assignedPatch.position : w.position;
        return edgePoint(basePos, patchPos, TOWN_HALL_RADIUS);
    }

    static boolean useEdgeToEdge = true;

    private Point2d miningTarget(MineralPatch patch, int baseIndex) {
        if (!useEdgeToEdge) {return patch.position;}
        return edgePoint(patch.position, bases.get(baseIndex).position(), MINERAL_PATCH_RADIUS);
    }

    private Point2d depositTarget(SimulatedWorker w) {
        if (!useEdgeToEdge) {return bases.get(w.baseIndex).position();}
        return returnTarget(w);
    }

    private Point2d gasTarget(GasSlot slot) {
        if (!useEdgeToEdge) {return slot.position;}
        return edgePoint(slot.position, bases.get(slot.baseIndex).position(), GAS_BUILDING_RADIUS - (float) SimulatedWorker.ARRIVAL_THRESHOLD);
    }

    private Point2d gasReturnTarget(GasSlot slot) {
        if (!useEdgeToEdge) {return bases.get(slot.baseIndex).position();}
        // Walk to the actual TH edge — use reduced radius so ARRIVAL_THRESHOLD lands the worker at the true edge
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
    private WorkerPhaseListener phaseListener;
    private io.quarkmind.domain.TerrainGrid terrainGrid;
    private io.quarkmind.domain.AStarPathfinder pathfinder;


    void setPhaseListener(WorkerPhaseListener listener) {
        this.phaseListener = listener;
    }

    private void notifyPhase(String tag, WorkerPhase from, WorkerPhase to, double loop) {
        if (phaseListener != null) {phaseListener.onPhaseChange(tag, from, to, loop);}
    }

    private void notifyDelivery(String tag, double minerals, double loop) {
        if (phaseListener != null) {phaseListener.onDelivery(tag, minerals, loop);}
    }


    static void resetToDefaults() {
        LOW_SATURATION_DODGE_SCALE        = WorkerPhysicsConfig.DEFAULT_LOW_SATURATION_DODGE_SCALE;
        GAS_DEPOSIT_LOCK_LOOPS            = WorkerPhysicsConfig.DEFAULT_GAS_DEPOSIT_LOCK_LOOPS;
        GAS_DEPOSIT_CONGESTION_PER_WORKER = WorkerPhysicsConfig.DEFAULT_GAS_DEPOSIT_CONGESTION_PER_WORKER;
    }



    WorkerSimulation() {
        this(null);
    }

    WorkerSimulation(io.quarkmind.domain.TerrainGrid terrainGrid) {
        double speed = SC2Data.unitSpeed(UnitType.PROBE);
        this.workerDistancePerTick = speed / SC2Data.GAME_LOOPS_PER_SECOND * SC2Data.LOOPS_PER_TICK;
        this.terrainGrid           = terrainGrid;
        this.pathfinder            = (terrainGrid != null) ? new io.quarkmind.domain.AStarPathfinder() : null;
    }

    void setTerrainGrid(io.quarkmind.domain.TerrainGrid grid) {
        this.terrainGrid = grid;
        this.pathfinder  = (grid != null) ? new io.quarkmind.domain.AStarPathfinder() : null;
    }

    private void setTargetWithPath(SimulatedWorker w, Point2d target) {
        setTargetWithPath(w, target, false, false);
    }

    private void setTargetWithPath(SimulatedWorker w, Point2d target, boolean approachWalk) {
        setTargetWithPath(w, target, false, approachWalk);
    }

    private void setTargetWithPath(SimulatedWorker w, Point2d target, boolean routeAroundMiners, boolean approachWalk) {
        if (pathfinder == null || terrainGrid == null) {
            w.targetPosition = target;
            w.clearWaypoints();
            return;
        }
        List<int[]> tempObstacles = java.util.Collections.emptyList();
        if (routeAroundMiners) {
            tempObstacles = markActiveMinersAsObstacles(w);
        }
        try {
            java.util.List<Point2d> path = pathfinder.findPath(terrainGrid, w.position, target);
            if (path.isEmpty()) {
                w.targetPosition = target;
                w.clearWaypoints();
            } else {
                java.util.List<Point2d> smoothed = io.quarkmind.domain.AStarPathfinder.smoothPath(path, terrainGrid);
                if (TILE_CENTER_SNAP) smoothed.set(smoothed.size() - 1, target);
                if (approachWalk && APPROACH_WALK_EXTENSION) {
                    insertApproachDetour(smoothed, w);
                }
                w.setWaypoints(new java.util.ArrayDeque<>(smoothed));
            }
        } finally {
            for (int[] tile : tempObstacles) {
                terrainGrid.clearObstacle(tile[0], tile[1]);
            }
        }
    }

    static float MINER_OBSTACLE_RADIUS = 0.3f;

    private List<int[]> markActiveMinersAsObstacles(SimulatedWorker exclude) {
        if (MINER_OBSTACLE_RADIUS <= 0) return java.util.Collections.emptyList();
        List<int[]> marked = new java.util.ArrayList<>();
        for (SimulatedWorker other : workers.values()) {
            if (other == exclude) continue;
            if (other.assignedGasSlot != null) continue;
            if (other.task != WorkerTask.MINING_MINERALS) continue;
            if (other.assignedPatch == null || !other.assignedPatch.miners.contains(other)) continue;
            float cx = other.position.x(), cy = other.position.y();
            int minX = Math.max(0, (int)(cx - MINER_OBSTACLE_RADIUS));
            int maxX = Math.min(terrainGrid.width()-1, (int)(cx + MINER_OBSTACLE_RADIUS));
            int minY = Math.max(0, (int)(cy - MINER_OBSTACLE_RADIUS));
            int maxY = Math.min(terrainGrid.height()-1, (int)(cy + MINER_OBSTACLE_RADIUS));
            for (int x = minX; x <= maxX; x++) {
                for (int y = minY; y <= maxY; y++) {
                    float dx = x + 0.5f - cx, dy = y + 0.5f - cy;
                    if (dx*dx + dy*dy <= MINER_OBSTACLE_RADIUS * MINER_OBSTACLE_RADIUS) {
                        terrainGrid.markObstacle(x, y);
                        marked.add(new int[]{x, y});
                    }
                }
            }
        }
        return marked;
    }


    private void insertApproachDetour(java.util.List<Point2d> smoothed, SimulatedWorker w) {
        if (w.baseIndex < 0 || w.baseIndex >= bases.size()) return;
        int mineralWorkers = countMineralWorkersAtBase(w.baseIndex);
        int patches = bases.get(w.baseIndex).patches().size();
        if (patches == 0) return;
        double wpatch = (double) mineralWorkers / patches;
        double extension = empiricalShape(wpatch);
        if (extension < 0.05) return;
        Point2d start = w.position;
        Point2d end = smoothed.get(smoothed.size() - 1);
        float dx = end.x() - start.x();
        float dy = end.y() - start.y();
        float dist = (float) Math.sqrt(dx * dx + dy * dy);
        if (dist < 0.5f) return;
        float perpX = -dy / dist;
        float perpY = dx / dist;
        int sign = (w.tag.hashCode() & 1) == 0 ? 1 : -1;
        float detourX = (start.x() + end.x()) / 2 + perpX * (float) extension * sign;
        float detourY = (start.y() + end.y()) / 2 + perpY * (float) extension * sign;
        smoothed.add(smoothed.size() - 1, new Point2d(detourX, detourY));
    }

    static double empiricalShape(double workersPerPatch) {
        if (workersPerPatch <= 1.0) return 0;
        if (workersPerPatch <= 1.5) return 0.06 * (workersPerPatch - 1.0) / 0.5;
        if (workersPerPatch <= 2.0) return 0.06 + (0.56 - 0.06) * (workersPerPatch - 1.5) / 0.5;
        if (workersPerPatch <= 3.0) return 0.56 + (1.51 - 0.56) * (workersPerPatch - 2.0) / 1.0;
        return 1.51;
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


    static final double INITIAL_WALK_DELAY_LOOPS = 40.0;

    void onInitialWorkers(List<String> tags, Point2d basePosition, String baseTag) {
        int baseIdx = findBaseIndex(baseTag);
        for (int i = 0; i < tags.size(); i++) {
            SimulatedWorker w = new SimulatedWorker(tags.get(i), basePosition, baseIdx);
            w.walkStartLoop = INITIAL_WALK_DELAY_LOOPS + i * SimulatedWorker.INITIAL_WORKER_STAGGER_LOOPS;
            workers.put(tags.get(i), w);
            assignToNearestPatch(w, currentTickStartLoop);
        }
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
        SimulatedWorker w = new SimulatedWorker(tag, basePosition, baseIdx);
        workers.put(tag, w);
        assignToNearestPatch(w, currentTickStartLoop);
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

            resolveAllMineralCollisions();
            applyApproachSteering();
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
                    w.moveOneLoop();
                    loopConsumed = true;
                    if (w.isAtTarget()) {
                        if (!w.isAtFinalTarget()) {
                            w.advanceWaypoint();
                        } else {
                            tryStartMining(w, currentLoop);
                        }
                    }
                    continue;
                }
                if (!w.assignedPatch.miners.contains(w)) {
                    if (w.waitingSinceLoop <= 0) {
                        w.waitingSinceLoop = currentLoop;
                        notifyPhase(w.tag, WorkerPhase.WALKING_TO_PATCH, WorkerPhase.WAITING_FOR_PATCH, currentLoop);
                    }
                    if (w.waitingSinceLoop > 0
                        && currentLoop - w.waitingSinceLoop > SimulatedWorker.REROUTE_THRESHOLD_LOOPS) {
                        MineralPatch better = findBetterPatch(w, currentLoop);
                        if (better != null) {
                            w.assignedPatch = better;
                            setTargetWithPath(w, miningTarget(better, w.baseIndex), true);
                            w.waitingSinceLoop = 0;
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
                    setTargetWithPath(w, depositTarget(w));
                    notifyPhase(w.tag, WorkerPhase.MINING, WorkerPhase.WALKING_TO_BASE, currentLoop);
                    loopConsumed = true;
                    continue;
                }
                return income;
            }

            if (w.task == WorkerTask.RETURNING_MINERALS) {
                boolean arrived = w.moveOneLoop();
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


    private void applyApproachSteering() {
        double R = SimulatedWorker.STEERING_INTERACTION_RADIUS;
        if (R <= 0) {return;}

        List<SimulatedWorker> approaching      = new ArrayList<>();
        List<Point2d>         repulsionSources = new ArrayList<>();

        for (SimulatedWorker w : workers.values()) {
            if (w.assignedGasSlot != null) {continue;}
            if (w.task == WorkerTask.MINING_MINERALS && !w.isAtFinalTarget() && w.targetPosition != null) {
                approaching.add(w);
            }
        }
        if (approaching.isEmpty()) {return;}

        // Collect repulsion sources: active miners and waiters, de-duplicated per patch
        for (SimulatedWorker w : workers.values()) {
            if (w.assignedGasSlot != null) {continue;}
            if (w.assignedPatch == null) {continue;}
            boolean isMining  = w.assignedPatch.miners.contains(w);
            boolean isWaiting = w.waitingSinceLoop > 0;
            if (!isMining && !isWaiting) {continue;}

            // De-duplicate: skip if another source is within 0.5u
            boolean tooClose = false;
            for (Point2d existing : repulsionSources) {
                if (w.position.distanceTo(existing) < 0.5) {
                    tooClose = true;
                    break;
                }
            }
            if (!tooClose) {
                repulsionSources.add(w.position);
            }
        }
        if (repulsionSources.isEmpty()) {return;}

        // Snapshot positions for order-independent computation
        Point2d[] snapshots     = new Point2d[approaching.size()];
        float[][] displacements = new float[approaching.size()][2];
        for (int i = 0; i < approaching.size(); i++) {
            snapshots[i] = approaching.get(i).position;
        }

        for (int i = 0; i < approaching.size(); i++) {
            SimulatedWorker w   = approaching.get(i);
            Point2d         pos = snapshots[i];

            // Compute w/p for this worker's base
            int baseIdx = w.baseIndex;
            if (baseIdx < 0 || baseIdx >= bases.size()) {continue;}
            int mineralWorkers = countMineralWorkersAtBase(baseIdx);
            int patches        = bases.get(baseIdx).patches().size();
            if (patches == 0) {continue;}
            double wpatch = (double) mineralWorkers / patches;
            double kEff   = SimulatedWorker.STEERING_FORCE_CONSTANT * empiricalShape(wpatch);
            if (kEff < 1e-6) {continue;}

            // Sum repulsion from nearby sources
            float totalFx = 0, totalFy = 0;
            for (Point2d src : repulsionSources) {
                double d = pos.distanceTo(src);
                if (d >= R || d < 0.001) {continue;}
                double mag  = kEff * (R - d) / R;
                float  dx   = pos.x() - src.x();
                float  dy   = pos.y() - src.y();
                float  invD = (float) (1.0 / d);
                totalFx += dx * invD * (float) mag;
                totalFy += dy * invD * (float) mag;
            }
            if (totalFx == 0 && totalFy == 0) {continue;}

            // Project onto perpendicular of heading (toward target)
            float headX   = w.targetPosition.x() - pos.x();
            float headY   = w.targetPosition.y() - pos.y();
            float headLen = (float) Math.sqrt(headX * headX + headY * headY);
            if (headLen < 0.001f) {continue;}
            headX /= headLen;
            headY /= headLen;

            // Perpendicular: (-headY, headX)
            float perpX      = -headY;
            float perpY      = headX;
            float lateralMag = totalFx * perpX + totalFy * perpY;

            displacements[i][0] = perpX * lateralMag * (float) SimulatedWorker.LOOP_DURATION;
            displacements[i][1] = perpY * lateralMag * (float) SimulatedWorker.LOOP_DURATION;
        }

        // Batch-write displacements
        for (int i = 0; i < approaching.size(); i++) {
            if (displacements[i][0] == 0 && displacements[i][1] == 0) {continue;}
            SimulatedWorker w = approaching.get(i);
            w.position = new Point2d(w.position.x() + displacements[i][0], w.position.y() + displacements[i][1]);
        }

        // Hard-collision clamp: enforce minimum separation
        for (int i = 0; i < approaching.size(); i++) {
            SimulatedWorker a = approaching.get(i);
            for (int j = i + 1; j < approaching.size(); j++) {
                SimulatedWorker b = approaching.get(j);
                double          d = a.position.distanceTo(b.position);
                if (d >= SimulatedWorker.COLLISION_DIAMETER || d < 0.001) {continue;}
                float dx   = b.position.x() - a.position.x();
                float dy   = b.position.y() - a.position.y();
                float push = (float) ((SimulatedWorker.COLLISION_DIAMETER - d) * 0.5 / d);
                a.position = new Point2d(a.position.x() - dx * push, a.position.y() - dy * push);
                b.position = new Point2d(b.position.x() + dx * push, b.position.y() + dy * push);
            }
        }
    }

    private void resolveAllMineralCollisions() {
        if (!COLLISION_ENABLED) return;
        List<SimulatedWorker> walking    = new ArrayList<>();
        List<SimulatedWorker> stationary = new ArrayList<>();
        for (SimulatedWorker w : workers.values()) {
            if (w.assignedGasSlot != null) {continue;}
            if (w.task != WorkerTask.MINING_MINERALS && w.task != WorkerTask.RETURNING_MINERALS) {continue;}
            if (w.isAtTarget()) {
                stationary.add(w);
            } else {
                walking.add(w);
            }
        }

        Collections.shuffle(walking, rng);

        double[] preSpeed = new double[walking.size()];
        for (int i = 0; i < walking.size(); i++) {preSpeed[i] = walking.get(i).currentSpeed;}

        for (int i = 0; i < walking.size(); i++) {
            SimulatedWorker a = walking.get(i);
            for (int j = i + 1; j < walking.size(); j++) {
                SimulatedWorker b = walking.get(j);
                double          d = a.position.distanceTo(b.position);
                if (d >= SimulatedWorker.COLLISION_DIAMETER || d < 0.001) {continue;}

                float dx    = b.position.x() - a.position.x();
                float dy    = b.position.y() - a.position.y();
                float perpX = -dy / (float) d;
                float perpY = dx / (float) d;
                float dodge = (float) (SimulatedWorker.COLLISION_DIAMETER - d) * 0.5f;

                int aContention = a.assignedPatch != null ? countAssignedWorkers(a.assignedPatch, a) + 1 : 1;
                int bContention = b.assignedPatch != null ? countAssignedWorkers(b.assignedPatch, b) + 1 : 1;
                if (aContention <= 2 && bContention <= 2) {
                    dodge *= LOW_SATURATION_DODGE_SCALE;
                } else if (HIGH_SATURATION_DODGE_SCALE < 1.0f) {
                    dodge *= HIGH_SATURATION_DODGE_SCALE;
                }

                if (a.tag.hashCode() < b.tag.hashCode()) {
                    a.position = new Point2d(a.position.x() + perpX * dodge, a.position.y() + perpY * dodge);
                    b.position = new Point2d(b.position.x() - perpX * dodge, b.position.y() - perpY * dodge);
                } else {
                    a.position = new Point2d(a.position.x() - perpX * dodge, a.position.y() - perpY * dodge);
                    b.position = new Point2d(b.position.x() + perpX * dodge, b.position.y() + perpY * dodge);
                }

                a.currentSpeed *= SimulatedWorker.COLLISION_SPEED_FACTOR;
                b.currentSpeed *= SimulatedWorker.COLLISION_SPEED_FACTOR;
            }
        }

        for (SimulatedWorker w : walking) {
            for (SimulatedWorker s : stationary) {
                double d = w.position.distanceTo(s.position);
                if (d >= SimulatedWorker.COLLISION_DIAMETER || d < 0.001) {continue;}

                float dx    = s.position.x() - w.position.x();
                float dy    = s.position.y() - w.position.y();
                float perpX = -dy / (float) d;
                float perpY = dx / (float) d;
                float dodge = (float) (SimulatedWorker.COLLISION_DIAMETER - d) * 0.5f;

                int wContention = w.assignedPatch != null ? countAssignedWorkers(w.assignedPatch, w) + 1 : 1;
                int sContention = s.assignedPatch != null ? countAssignedWorkers(s.assignedPatch, s) + 1 : 1;
                if (wContention <= 2 && sContention <= 2) {
                    dodge *= LOW_SATURATION_DODGE_SCALE;
                } else if (HIGH_SATURATION_DODGE_SCALE < 1.0f) {
                    dodge *= HIGH_SATURATION_DODGE_SCALE;
                }

                if (w.tag.hashCode() < s.tag.hashCode()) {
                    w.position = new Point2d(w.position.x() + perpX * dodge, w.position.y() + perpY * dodge);
                } else {
                    w.position = new Point2d(w.position.x() - perpX * dodge, w.position.y() - perpY * dodge);
                }
                w.currentSpeed *= SimulatedWorker.COLLISION_SPEED_FACTOR;
            }
        }

        for (int i = 0; i < walking.size(); i++) {
            SimulatedWorker w        = walking.get(i);
            double          minSpeed = preSpeed[i] * SimulatedWorker.COLLISION_SPEED_FACTOR * SimulatedWorker.COLLISION_SPEED_FACTOR;
            if (w.currentSpeed < minSpeed) {w.currentSpeed = minSpeed;}
        }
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
        BaseEntry    base           = bases.get(w.baseIndex);
        double       currentWait    = estimatedWait(w.assignedPatch, currentLoop);
        MineralPatch best           = null;
        double       bestTravelTime = currentWait;
        for (MineralPatch p : base.patches()) {
            if (p == w.assignedPatch || p.isDepleted()) {continue;}
            if (!p.isIdle(currentLoop)) {continue;}
            double dist        = w.position.distanceTo(miningTarget(p, w.baseIndex));
            double travelLoops = dist / (SimulatedWorker.MAX_SPEED * SimulatedWorker.LOOP_DURATION);
            if (travelLoops < bestTravelTime) {
                bestTravelTime = travelLoops;
                best           = p;
            }
        }
        return best;
    }

    private double estimatedWait(MineralPatch patch, double currentLoop) {
        if (!patch.miners.isEmpty()) {
            SimulatedWorker activeMiner = patch.miners.get(0);
            return Math.max(0, activeMiner.phaseEndLoop - currentLoop)
                   + SimulatedWorker.PATCH_DOCKING_OVERHEAD_LOOPS;
        }
        return Math.max(0, patch.lockEndLoop - currentLoop);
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
                    if (w.gasEntryPosition != null) {
                        w.position = w.gasEntryPosition;
                    }
                    setTargetWithPath(w, gasReturnTarget(slot));
                }
                return 0;
            }
            boolean arrived = w.moveOneLoop();
            boolean walkedEnough = w.walkStartLoop > 0
                                   && currentLoop - w.walkStartLoop >= 2.0 * SimulatedWorker.LOOPS_PER_TICK;
            if (walkedEnough
                && w.position.distanceTo(slot.position) <= SimulatedWorker.GAS_INTERACTION_RADIUS
                && slot.canEnter(currentLoop)) {
                w.gasEntryPosition = w.position;
                slot.enterBuilding(w, currentLoop);
                w.phaseEndLoop        = currentLoop + SimulatedWorker.GAS_HARVEST_DURATION_LOOPS;
                w.geyserWaitStartLoop = -1;
                return 0;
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

    private void returnToPatchOrReassign(SimulatedWorker w, double currentLoop) {
        if (w.assignedPatch != null && !w.assignedPatch.isDepleted()) {
            setTargetWithPath(w, miningTarget(w.assignedPatch, w.baseIndex), true);
            w.task = WorkerTask.MINING_MINERALS;
            return;
        }
        assignToNearestPatch(w, currentLoop);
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

        for (MineralPatch p : base.patches()) {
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
        setTargetWithPath(w, miningTarget(nearest, w.baseIndex), true);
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
        setTargetWithPath(w, miningTarget(nearest, w.baseIndex), true);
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
                w.task  = WorkerTask.RETURNING_MINERALS;
                setTargetWithPath(w, depositTarget(w));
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
            setTargetWithPath(w, miningTarget(w.assignedPatch, w.baseIndex), true);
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
