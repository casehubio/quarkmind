package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Building;
import io.quarkmind.domain.BuildingType;
import io.quarkmind.domain.EnemyStrategy;
import io.quarkmind.domain.GameState;
import io.quarkmind.domain.NavMesh;
import io.quarkmind.domain.NavMeshBuilder;
import io.quarkmind.domain.NavMeshPathfinder;
import io.quarkmind.domain.PlayerEconomyStats;
import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.Race;
import io.quarkmind.domain.Resource;
import io.quarkmind.domain.SC2Data;
import io.quarkmind.domain.TechTree;
import io.quarkmind.domain.TerrainGrid;
import io.quarkmind.domain.Unit;
import io.quarkmind.domain.UnitType;
import io.quarkmind.sc2.IntentQueue;
import io.quarkmind.sc2.intent.AbilityIntent;
import io.quarkmind.sc2.intent.AddonKind;
import io.quarkmind.sc2.intent.AttackIntent;
import io.quarkmind.sc2.intent.BlinkIntent;
import io.quarkmind.sc2.intent.BuildIntent;
import io.quarkmind.sc2.intent.BuildingBornIntent;
import io.quarkmind.sc2.intent.BuildingDiedIntent;
import io.quarkmind.sc2.intent.Intent;
import io.quarkmind.sc2.intent.MorphIntent;
import io.quarkmind.sc2.intent.MoveIntent;
import io.quarkmind.sc2.intent.MuleCalldownIntent;
import io.quarkmind.sc2.intent.ResearchIntent;
import io.quarkmind.sc2.intent.TimedIntent;
import io.quarkmind.sc2.intent.TrainIntent;
import io.quarkmind.sc2.intent.UnitDiedIntent;
import org.jboss.logging.Logger;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

/**
 * Physics engine for emulated SC2 game state.
 * Manages unit movement, mineral harvesting, combat, and intent handling.
 * Race-specific mechanics (initial state, larva, MULE, Queen energy) delegate to
 * a {@link RaceModel} plugin — see {@link #setPlayerRaceModel(RaceModel)}.
 * Not a CDI bean — owned and instantiated by {@link EmulatedEngine}.
 */
public class EmulatedGame {

    private static final Logger log = Logger.getLogger(EmulatedGame.class);

    static final float GEYSER_OBSTACLE_HALF_EXTENT = 1.5f;
    static final float MINERAL_PATCH_OBSTACLE_HW   = 1.0f;
    static final float MINERAL_PATCH_OBSTACLE_HH   = 0.5f;


    // --- Per-player state ---
    final PlayerState friendly = new PlayerState();
    public final PlayerState enemy    = new PlayerState();
    private final WorkerSimulation workerSimulation;
    private       double           cumulativeGasIncome;


    WorkerSimulation workerSimulation() {return workerSimulation;}

    public int[] mineralWorkersPerBase() {
        return workerSimulation.mineralWorkersPerBase();
    }

    WorkerSimulation.WorkerStateCounts workerStateCounts() {
        return workerSimulation.workerStateCounts();
    }


    public void syncMineralWorkersFromGt(int[] mineralWorkersPerBase) {
        workerSimulation.syncMineralWorkersFromGt(mineralWorkersPerBase);
    }

    public void syncGasWorkersFromGt(java.util.Map<String, Integer> gasWorkersPerBuilding) {
        workerSimulation.syncGasWorkersFromGt(gasWorkersPerBuilding);
    }

    public void syncTotalGasWorkers(int target) {
        workerSimulation.syncTotalGasWorkers(target);
    }

    public void onWorkerScouting(String tag, double returnAtLoop) {
        workerSimulation.onWorkerScouting(tag, returnAtLoop);
    }

    public void onWorkerReturnFromScout(String tag) {
        workerSimulation.onWorkerReturnFromScout(tag);
    }


    public void setMineralPatchResources(List<Resource> patches) {
        this.mineralPatchResources = List.copyOf(patches);
        if (terrainGrid != null && !patches.isEmpty()) {
            float maxX = 0, maxY = 0;
            for (Resource r : patches) {
                maxX = Math.max(maxX, r.position().x());
                maxY = Math.max(maxY, r.position().y());
            }
            int neededWidth  = (int) maxX + 16;
            int neededHeight = (int) maxY + 16;
            if (neededWidth > terrainGrid.width() || neededHeight > terrainGrid.height()) {
                setTerrainGrid(TerrainGrid.flatMap(
                        Math.max(neededWidth, terrainGrid.width()),
                        Math.max(neededHeight, terrainGrid.height())));
            }
            rebuildWorkerNavMesh();
        }
    }

    private List<NavMeshBuilder.RectHole> mineralPatchHoles() {
        List<NavMeshBuilder.RectHole> holes = new ArrayList<>();
        for (Resource r : mineralPatchResources) {
            holes.add(new NavMeshBuilder.RectHole(r.position().x(), r.position().y(),
                    MINERAL_PATCH_OBSTACLE_HW, MINERAL_PATCH_OBSTACLE_HH));
        }
        return holes;
    }

    private void rebuildWorkerNavMesh() {
        if (terrainGrid == null) return;
        this.navMesh = NavMeshBuilder.build(terrainGrid);
        workerSimulation.setPathfinder(new NavMeshPathfinder(navMesh, terrainGrid));
    }

    public void setGeyserResources(List<Resource> resources) {
        if (terrainGrid != null) {
            for (Resource g : geysers) {
                terrainGrid.clearRectangularObstacle(g.position().x(), g.position().y(), GEYSER_OBSTACLE_HALF_EXTENT, GEYSER_OBSTACLE_HALF_EXTENT);
            }
        }
        geysers.clear();
        geysers.addAll(resources);
        workerSimulation.setGeysers(resources);   // the real ones only: those a race model makes up stand where they like
        if (terrainGrid != null) {
            for (Resource g : geysers) {
                terrainGrid.markRectangularObstacle(g.position().x(), g.position().y(), GEYSER_OBSTACLE_HALF_EXTENT, GEYSER_OBSTACLE_HALF_EXTENT);
            }
            movementStrategy.rebuildMeshes();
        }
    }


    public void setEconomyConfig(EconomyConfig config) {
        this.economyTracker = new EconomyTracker(config.rateIntervalLoops());
    }

    private double gasEfficiencyOverride = -1;
    public void setGasEfficiencyOverride(double factor) {
        this.gasEfficiencyOverride = factor;
    }


    private static final int MINERAL_PATCH_SEARCH_RADIUS_FP = SC2Fixed.fromString("12");

    List<Resource> findNearbyMineralPatches(Point2d townHallPos) {
        int thxFp = SC2Fixed.fromFloat(townHallPos.x());
        int thyFp = SC2Fixed.fromFloat(townHallPos.y());
        return mineralPatchResources.stream()
                                    .filter(r -> {
                                        int dxFp = SC2Fixed.fromFloat(r.position().x()) - thxFp;
                                        int dyFp = SC2Fixed.fromFloat(r.position().y()) - thyFp;
                                        int dFp = SC2Math.sqrt(SC2Fixed.mul(dxFp, dxFp) + SC2Fixed.mul(dyFp, dyFp));
                                        return dFp <= MINERAL_PATCH_SEARCH_RADIUS_FP;
                                    })
                                    .toList();
    }

    private void registerTownHallWithPatches(String tag, Point2d position) {
        List<Resource> nearby = findNearbyMineralPatches(position);
        if (nearby.isEmpty()) {
            workerSimulation.onTownHallCompleted(tag, position);
        } else {
            workerSimulation.onTownHallCompleted(tag, position, nearby);
        }
    }


    // --- Physics state (movement targets, cooldowns, production queues) ---
    final PhysicsState friendlyPhysics = new PhysicsState();
    final PhysicsState enemyPhysics    = new PhysicsState();

    // --- Race model (plugin seam) ---
    private RaceModel playerRaceModel = new ProtossRaceModel();

    // --- Enemy AI ---
    EnemyBehavior enemyBehavior;   // package-private for tests
    private final IntentQueue enemyIntentQueue = new IntentQueue();

    // --- Shared / game-level state ---
    private long gameFrame;
    private int  nextTag = 200;
    private double unitSpeed = 0.5;
    private final List<Resource> geysers = new ArrayList<>();
    private final List<EnemyWave> pendingWaves = new ArrayList<>();
    private final DamageCalculator damageCalculator = new DamageCalculator();
    private EconomyTracker economyTracker = new EconomyTracker();

    private MovementStrategy movementStrategy = new DirectMovement();
    // E7: hard physics constraint — no unit may land on a wall tile regardless of movement strategy.
    private TerrainGrid terrainGrid;
    private NavMesh navMesh;
    private boolean fogEnabled;
    private Random random = new Random(42L);
    // E9: fog of war — persists across ticks, reset on game restart
    private final VisibilityGrid visibility = new VisibilityGrid();
    private final Map<String, PhysicsUnit> friendlyPhysicsUnits = new HashMap<>();
    private final Map<String, PhysicsUnit> enemyPhysicsUnits = new HashMap<>();
    private       PhysicsEngine physicsEngine;
    private       boolean physicsEnabled;

    private       List<Resource> mineralPatchResources = List.of();
    private       Point2d initialBasePosition;

    public EmulatedGame() {
        this.workerSimulation = new WorkerSimulation();
        setTerrainGrid(TerrainGrid.emulatedMap());
    }

    public void setInitialBasePosition(Point2d position) {
        this.initialBasePosition = position;
    }


    public void reset() {
        resetInternal();

        // Seed friendly player via race model
        if (initialBasePosition != null) {
            playerRaceModel.seedInitialState(friendly, geysers, initialBasePosition);
        } else {
            playerRaceModel.seedInitialState(friendly, geysers);
        }
        for (Building b : friendly.buildings()) {
            registerBuildingObstacle(b);
            if (playerRaceModel.townHallTypes().contains(b.type()) && b.isComplete()) {
                registerTownHallWithPatches(b.tag(), b.position());
            }
        }
        List<String> initialWorkerTags = friendly.units().stream()
            .filter(u -> u.type() == playerRaceModel.workerType())
            .map(Unit::tag).toList();
        Building mainBase = friendly.buildings().stream()
            .filter(b -> playerRaceModel.townHallTypes().contains(b.type()) && b.isComplete())
            .findFirst().orElse(null);
        if (mainBase != null && !initialWorkerTags.isEmpty()) {
            workerSimulation.onInitialWorkers(initialWorkerTags, mainBase.position(), mainBase.tag());
        }

        // Seed enemy player with effectively unlimited supply and gas so TrainIntents are never
        // rejected by resource checks. Minerals are earned each tick via EnemyBehavior.accumulateMinerals().
        enemy.setSupply(200);
        enemy.setVespene(9999);

        // Reset enemy behavior (if set)
        if (enemyBehavior != null) enemyBehavior.reset(enemyBehavior.currentStrategy());
    }

    public void resetForHarness() {
        resetInternal();
        rebuildWorkerNavMesh();
        friendly.addMinerals(SC2Data.INITIAL_MINERALS);
        enemy.setSupply(200);
        enemy.setVespene(9999);
    }

    private void resetInternal() {
        friendly.clear();
        friendlyPhysics.clear();
        enemy.clear();
        enemyPhysics.clear();
        economyTracker.reset();
        workerSimulation.reset();
        nextTag     = 200;
        gameFrame   = 0;
        movementStrategy.reset();
        visibility.reset();
        geysers.clear();
        deferredTrains.clear();
        deferredResearch.clear();
        trackerTrainDiagnostics.clear();
        trackerDrivenBuildings.clear();
        cumulativeGasIncome = 0;
        friendlyPhysicsUnits.clear();
        enemyPhysicsUnits.clear();
        // pendingWaves intentionally NOT cleared — configured before reset() via configureWave()
        // terrainGrid, fogEnabled, and random intentionally NOT cleared — defaulted in constructor, overridden by EmulatedEngine
        if (terrainGrid != null) {
            terrainGrid.clearAllObstacles();
        }
    }

    public void tick() {
        gameFrame++;
        workerSimulation.tickBuilderReturns(gameFrame);

        if (physicsEnabled && physicsEngine == null) {
            physicsEngine = new PhysicsEngine(new CollisionGrid(2.0), terrainGrid, 2);
        }
        if (physicsEngine != null) {
            unifiedPhysicsTick();
        } else {
            TickIncome workerIncome = workerSimulation.tick((gameFrame - 1) * (double) SC2Data.LOOPS_PER_TICK);
            applyWorkerIncome(workerIncome);
            moveFriendlyUnits();
            moveEnemyUnits();
        }

        visibility.recompute(friendly.units(), friendly.buildings(), terrainGrid);
        resolveCombat();
        tickEnemyRetreatTransfer();
        friendlyPhysics.fireCompletions(gameFrame * SC2Data.LOOPS_PER_TICK);
        enemyPhysics.fireCompletions(gameFrame * SC2Data.LOOPS_PER_TICK);
        drainBuildingQueues(friendly, friendlyPhysics);
        drainBuildingQueues(enemy, enemyPhysics);
        spawnEnemyWaves();
        if (enemyBehavior != null) {
            GameState enemyPov = snapshotForEnemy();
            enemyBehavior.tick(enemyPov, enemyIntentQueue);
            enemyIntentQueue.drainAll().forEach(intent -> applyIntent(intent, enemy, enemyPhysics));
        }

        int workerCount = (int) friendly.units().stream()
                                        .filter(u -> SC2Data.isWorker(u.type())).count();
        economyTracker.tickUpdate(friendly.minerals(), friendly.vespene(),
                                  friendly.supply(), friendly.supplyUsed(), workerCount);
    }

    private void applyWorkerIncome(TickIncome workerIncome) {
        double tickMineralIncome = workerIncome.mineralIncome() * playerRaceModel.miningEfficiencyFactor();
        double gasFactor         = gasEfficiencyOverride > 0 ? gasEfficiencyOverride : playerRaceModel.gasEfficiencyFactor();
        double tickGasIncome     = workerIncome.vespeneIncome() * gasFactor;
        friendly.addMinerals(tickMineralIncome);
        friendly.addVespene(tickGasIncome);
        cumulativeGasIncome += tickGasIncome;
        double passiveMineralIncome = playerRaceModel.tickPassive(friendly, gameFrame * (long) SC2Data.LOOPS_PER_TICK);
        for (String expiredMule : playerRaceModel.drainExpiredMuleTags()) {
            workerSimulation.removeMule(expiredMule);
        }
        economyTracker.recordIncome(tickMineralIncome + passiveMineralIncome, tickGasIncome);
    }

    private void unifiedPhysicsTick() {
        double tickStartLoop = (gameFrame - 1) * (double) SC2Data.LOOPS_PER_TICK;

        workerSimulation.preparePhysicsTick(tickStartLoop);

        List<PhysicsBody> bodies = new ArrayList<>();

        // Army units. Workers are not among the bodies: they walk in workerSimulation.stepOneLoop below, and collide with nothing.
        for (Unit u : friendly.units()) {
            if (SC2Data.isWorker(u.type())) {continue;}
            PhysicsUnit pu = friendlyPhysicsUnits.computeIfAbsent(u.tag(),
                                                                  t -> new PhysicsUnit(t, u.position(), u.type()));
            pu.setPosition(u.position());
            Point2d target = friendlyPhysics.unitTargets.get(u.tag());
            if (target != null && !target.equals(pu.destination())) {
                pu.setDestination(target);
                if (movementStrategy instanceof ClearancePathfindingMovement cpm) {
                    Deque<Point2d> wp = cpm.computeWaypoints(u.tag(), u.position(), target, SC2Data.unitCollisionRadius(u.type()));
                    if (wp != null) {pu.setWaypoints(wp);}
                } else if (movementStrategy instanceof PathfindingMovement pm) {
                    Deque<Point2d> wp = pm.computeWaypoints(u.tag(), u.position(), target);
                    if (wp != null) {pu.setWaypoints(wp);}
                } else {
                    pu.setTarget(target);
                }
            }
            bodies.add(pu);
        }

        for (Unit u : enemy.units()) {
            PhysicsUnit pu = enemyPhysicsUnits.computeIfAbsent(u.tag(),
                                                               t -> new PhysicsUnit(t, u.position(), u.type()));
            pu.setPosition(u.position());
            Point2d target = enemyPhysics.unitTargets.getOrDefault(u.tag(), EnemyBehavior.NEXUS_POS);
            if (!target.equals(pu.destination())) {
                pu.setDestination(target);
                if (movementStrategy instanceof ClearancePathfindingMovement cpm) {
                    Deque<Point2d> wp = cpm.computeWaypoints(u.tag(), u.position(), target, SC2Data.unitCollisionRadius(u.type()));
                    if (wp != null) {pu.setWaypoints(wp);}
                } else if (movementStrategy instanceof PathfindingMovement pm) {
                    Deque<Point2d> wp = pm.computeWaypoints(u.tag(), u.position(), target);
                    if (wp != null) {pu.setWaypoints(wp);}
                } else {
                    pu.setTarget(target);
                }
            }
            bodies.add(pu);
        }

        // Buildings as static collision targets
        for (Building b : friendly.buildings()) {
            SC2Data.Footprint fp  = SC2Data.buildingFootprint(b.type());
            int hwFp              = SC2Fixed.fromString(String.valueOf(fp.halfWidth()));
            int hhFp              = SC2Fixed.fromString(String.valueOf(fp.halfHeight()));
            double circumradius   = SC2Fixed.toDouble(SC2Math.sqrt(SC2Fixed.mul(hwFp, hwFp) + SC2Fixed.mul(hhFp, hhFp)));
            bodies.add(new StaticBody("bldg-" + b.tag(), b.position(), circumradius));
        }
        for (Building b : enemy.buildings()) {
            SC2Data.Footprint fp  = SC2Data.buildingFootprint(b.type());
            int hwFp              = SC2Fixed.fromString(String.valueOf(fp.halfWidth()));
            int hhFp              = SC2Fixed.fromString(String.valueOf(fp.halfHeight()));
            double circumradius   = SC2Fixed.toDouble(SC2Math.sqrt(SC2Fixed.mul(hwFp, hwFp) + SC2Fixed.mul(hhFp, hhFp)));
            bodies.add(new StaticBody("bldg-" + b.tag(), b.position(), circumradius));
        }

        LoopCallback compositeCallback = currentLoop -> {
            // Workers: their walk and what they do on arrival
            workerSimulation.stepOneLoop(currentLoop);

            // Army waypoint management
            for (PhysicsBody body : bodies) {
                if (body.isStatic()) {continue;}
                PhysicsUnit pu   = (PhysicsUnit) body;
                Point2d     dest = pu.destination();
                if (dest == null) {continue;}
                if (pu.target() == null && distance(pu.position(), dest) < 0.2) {
                    friendlyPhysics.unitTargets.remove(pu.tag());
                    enemyPhysics.unitTargets.remove(pu.tag());
                    pu.setDestination(null);
                }
            }
        };

        physicsEngine.stepAllLoops(bodies, SC2Data.LOOPS_PER_TICK, tickStartLoop, compositeCallback);

        TickIncome workerIncome = workerSimulation.finishPhysicsTick();
        applyWorkerIncome(workerIncome);

        // Writeback army positions
        friendly.replaceAllUnits(u -> {
            if (SC2Data.isWorker(u.type())) {return u;}
            PhysicsUnit pu = friendlyPhysicsUnits.get(u.tag());
            if (pu == null) {return u;}
            Point2d newPos = enforceWall(pu.tag(), pu.position(), u.position());
            return new Unit(u.tag(), u.type(), newPos, u.health(), u.maxHealth(),
                            u.shields(), u.maxShields(), 0, 0);
        });

        enemy.replaceAllUnits(u -> {
            PhysicsUnit pu = enemyPhysicsUnits.get(u.tag());
            if (pu == null) {return u;}
            Point2d newPos = enforceWall(pu.tag(), pu.position(), u.position());
            return new Unit(u.tag(), u.type(), newPos, u.health(), u.maxHealth(),
                            u.shields(), u.maxShields(), 0, 0);
        });

        friendlyPhysicsUnits.keySet().retainAll(
                friendly.units().stream().filter(u -> !SC2Data.isWorker(u.type()))
                        .map(Unit::tag).collect(java.util.stream.Collectors.toSet()));
        enemyPhysicsUnits.keySet().retainAll(
                enemy.units().stream().map(Unit::tag).collect(java.util.stream.Collectors.toSet()));
    }


    void registerBuildingObstacle(Building bldg) {
        if (terrainGrid == null) {return;}
        SC2Data.Footprint fp = SC2Data.buildingFootprint(bldg.type());
        terrainGrid.markRectangularObstacle(
                (float) bldg.position().x(), (float) bldg.position().y(),
                fp.halfWidth(), fp.halfHeight());
        this.navMesh = NavMeshBuilder.build(terrainGrid);
        movementStrategy.rebuildMeshes();
    }

    private void clearBuildingObstacle(Building bldg) {
        if (terrainGrid == null) {return;}
        SC2Data.Footprint fp = SC2Data.buildingFootprint(bldg.type());
        terrainGrid.clearRectangularObstacle(
                (float) bldg.position().x(), (float) bldg.position().y(),
                fp.halfWidth(), fp.halfHeight());
        this.navMesh = NavMeshBuilder.build(terrainGrid);
        movementStrategy.rebuildMeshes();
    }

    private Point2d enforceWall(String unitTag, Point2d proposed, Point2d current) {
        if (terrainGrid != null) {
            int tx = (int) proposed.x();
            int ty = (int) proposed.y();
            if (terrainGrid.heightAt(tx, ty) == TerrainGrid.Height.WALL) {
                if (navMesh == null || navMesh.locate(proposed) == null) {
                    movementStrategy.invalidatePath(unitTag);
                    return current;
                }
            }
        }
        for (var bldg : friendly.buildings()) {
            if (!insideFootprint(current, bldg) && insideFootprint(proposed, bldg)) {
                movementStrategy.invalidatePath(unitTag);
                return current;
            }
        }
        for (var bldg : enemy.buildings()) {
            if (!insideFootprint(current, bldg) && insideFootprint(proposed, bldg)) {
                movementStrategy.invalidatePath(unitTag);
                return current;
            }
        }
        return proposed;
    }

    private void moveFriendlyUnits() {
        friendly.replaceAllUnits(u -> {
            Point2d target = friendlyPhysics.unitTargets.get(u.tag());
            if (target == null) return u;
            Point2d newPos = enforceWall(u.tag(),
                movementStrategy.advance(u.tag(), u.position(), target, unitSpeed, SC2Data.unitCollisionRadius(u.type())),
                u.position());
            if (distance(newPos, target) < 0.2) friendlyPhysics.unitTargets.remove(u.tag());
            return new Unit(u.tag(), u.type(), newPos, u.health(), u.maxHealth(),
                            u.shields(), u.maxShields(), 0, 0);
        });
    }

    private void moveEnemyUnits() {
        Set<String> retreating = enemyBehavior != null ? enemyBehavior.retreatingUnits() : Set.of();
        enemy.replaceAllUnits(u -> {
            Point2d target = enemyPhysics.unitTargets.getOrDefault(u.tag(), EnemyBehavior.NEXUS_POS);
            Point2d newPos = enforceWall(u.tag(),
                movementStrategy.advance(u.tag(), u.position(), target, unitSpeed, SC2Data.unitCollisionRadius(u.type())),
                u.position());
            // Log when a unit crosses the wall row (y transitions through 18)
            float prevY = u.position().y();
            float nextY = newPos.y();
            if ((prevY > 18f && nextY <= 18f) || (prevY >= 18f && nextY < 18f)) {
                log.infof("[WALL-CROSS] %s crossed y=18: from (%.2f,%.2f) to (%.2f,%.2f) — x=%.2f %s",
                    u.tag(), u.position().x(), prevY, newPos.x(), nextY, newPos.x(),
                    (newPos.x() >= 11f && newPos.x() <= 14f) ? "IN GAP ✓" : "THROUGH WALL ✗");
            }
            return new Unit(u.tag(), u.type(), newPos, u.health(), u.maxHealth(),
                            u.shields(), u.maxShields(), 0, 0);
        });
    }


    /**
     * Transfers retreating enemy units that have arrived at staging back to enemy.stagingArea.
     * The retreat decision (marking units, issuing MoveIntent) is done by EnemyBehavior.
     * EmulatedGame detects arrival and transfers.
     */
    private void tickEnemyRetreatTransfer() {
        if (enemyBehavior == null) return;
        Set<String> retreating = enemyBehavior.retreatingUnits();
        enemy.removeUnitsWhere(u -> {
            if (!retreating.contains(u.tag())) return false;
            if (distance(u.position(), EnemyBehavior.STAGING_POS) >= 0.1) return false;
            enemyBehavior.clearRetreating(u.tag());
            enemyPhysics.unitTargets.remove(u.tag());
            movementStrategy.clearUnit(u.tag());
            enemyBehavior.stagingArea.add(u);
            log.debugf("[EMULATED] Unit %s arrived at staging (hp=%d shields=%d)",
                u.tag(), u.health(), u.shields());
            return true;
        });
    }

    private void spawnEnemyWaves() {
        pendingWaves.removeIf(wave -> {
            if (wave.spawnFrame() > gameFrame) return false;
            for (int i = 0; i < wave.unitTypes().size(); i++) {
                UnitType type = wave.unitTypes().get(i);
                Point2d pos = new Point2d(wave.spawnPosition().x() + i * 0.5f,
                                          wave.spawnPosition().y());
                String tag = "enemy-" + nextTag++;
                int hp = SC2Data.maxHealth(type);
                enemy.addUnit(new Unit(tag, type, pos, hp, hp,
                    SC2Data.maxShields(type), SC2Data.maxShields(type), 0, 0));
                enemyPhysics.unitTargets.put(tag, wave.targetPosition());
            }
            log.infof("[EMULATED] Enemy wave spawned: %dx%s at frame %d",
                wave.unitTypes().size(), wave.unitTypes().get(0), gameFrame);
            return true;
        });
    }


    public void applyIntent(Intent intent) {
        applyIntent(intent, friendly, friendlyPhysics);
    }

    public void applyIntent(TimedIntent ti) {
        Runnable action = switch (ti.intent()) {
            case TrainIntent t -> () -> handleTrain(t, friendly, friendlyPhysics, ti.loop());
            case MoveIntent m -> () -> setTarget(m.unitTag(), m.targetLocation(), friendly, friendlyPhysics);
            case AttackIntent a -> () -> setTarget(a.unitTag(), a.targetLocation(), friendly, friendlyPhysics);
            case BuildIntent b -> () -> handleBuild(b, friendly, friendlyPhysics, ti.loop());
            case BlinkIntent b -> () -> executeBlink(b.unitTag(), friendly, friendlyPhysics);
            case MuleCalldownIntent m -> () -> handleMuleCalldown(m, friendly, friendlyPhysics, ti.loop());
            case ResearchIntent r -> () -> handleResearch(r, friendly, friendlyPhysics, ti.loop());
            case MorphIntent m -> () -> handleMorph(m, friendly, friendlyPhysics, ti.loop());
            case AbilityIntent a -> () -> handleAbilityInternal(a, friendly, friendlyPhysics, ti.loop());
            case UnitDiedIntent d -> () -> handleUnitDied(d, friendly, friendlyPhysics);
            case BuildingBornIntent bb -> () -> handleBuildingBorn(bb, friendly, friendlyPhysics, ti.loop());
            case BuildingDiedIntent bd -> () -> handleBuildingDied(bd, friendly, friendlyPhysics);
        };
        action.run();
    }

    void applyIntent(Intent intent, PlayerState state, PhysicsState physics) {
        Runnable action = switch (intent) {
            case MoveIntent m -> () -> setTarget(m.unitTag(), m.targetLocation(), state, physics);
            case AttackIntent a -> () -> setTarget(a.unitTag(), a.targetLocation(), state, physics);
            case TrainIntent t -> () -> handleTrain(t, state, physics);
            case BuildIntent b -> () -> handleBuild(b, state, physics, gameFrame * SC2Data.LOOPS_PER_TICK);
            case BlinkIntent b -> () -> executeBlink(b.unitTag(), state, physics);
            case MuleCalldownIntent m -> () -> handleMuleCalldown(m, state, physics, gameFrame * SC2Data.LOOPS_PER_TICK);
            case ResearchIntent r -> () -> handleResearch(r, state, physics, gameFrame * SC2Data.LOOPS_PER_TICK);
            case MorphIntent m -> () -> handleMorph(m, state, physics, gameFrame * SC2Data.LOOPS_PER_TICK);
            case AbilityIntent a -> () -> handleAbilityInternal(a, state, physics, gameFrame * SC2Data.LOOPS_PER_TICK);
            case UnitDiedIntent d -> () -> handleUnitDied(d, state, physics);
            case BuildingBornIntent bb -> () -> handleBuildingBorn(bb, state, physics, gameFrame * (long) SC2Data.LOOPS_PER_TICK);
            case BuildingDiedIntent bd -> () -> handleBuildingDied(bd, state, physics);
        };
        action.run();
    }

    private void setTarget(String tag, Point2d target, PlayerState state, PhysicsState physics) {
        if (state.units().stream().anyMatch(u -> u.tag().equals(tag))) {
            physics.unitTargets.put(tag, target);
            log.debugf("[EMULATED] %s → (%.1f,%.1f)", tag, target.x(), target.y());
        }
    }

    private void handleTrain(TrainIntent t, PlayerState state, PhysicsState physics) {
        handleTrain(t, state, physics, 0L);
    }

    private void handleTrain(final TrainIntent t, final PlayerState state,
                             final PhysicsState physics, final long absLoop) {
        recordTrainDiagnostic(t, 0); // received
        String buildingTag = t.buildingTag();
        Building building = state.buildings().stream()
                                 .filter(b -> b.tag().equals(buildingTag) && b.isComplete())
                                 .findFirst().orElse(null);

        boolean autoResolved = false;
        boolean trackerDriven = t.trackerDriven();
        if (building == null) {
            final RaceModel model = (state == friendly) ? playerRaceModel : null;
            if (model != null && buildingTag != null && (buildingTag.startsWith("r-") || buildingTag.startsWith("pb-"))) {
                autoResolved = true;
                trackerDriven = buildingTag.startsWith("r-");
                final BuildingType required = SC2Data.trainedBy(t.unitType());
                if (required != BuildingType.UNKNOWN) {
                    building = shortestQueue(state.buildings().stream()
                                                  .filter(b -> b.isComplete() && SC2Data.canTrainFrom(b.type(), required))
                                                  .toList(), physics);
                }
                if (building == null) {
                    building = shortestQueue(state.buildings().stream()
                                                  .filter(b -> b.isComplete() && model.townHallTypes().contains(b.type()))
                                                  .toList(), physics);
                }
            }
            if (building == null) {
                recordTrainDiagnostic(t, 2); // building_not_found
                if (intentExecutionListener != null) {
                    intentExecutionListener.onTrainOutcome((int) gameFrame, t, null, false, "building_not_found");
                }
                deferIntent(t, state, physics);
                return;
            }
        }

        String resolvedTag = building.tag();
        if (!autoResolved) {
            final BuildingType required = SC2Data.trainedBy(t.unitType());
            if (required != BuildingType.UNKNOWN && !SC2Data.canTrainFrom(building.type(), required)) {
                if (buildingTag != null && buildingTag.startsWith("r-")) {
                    Building correct = shortestQueue(state.buildings().stream()
                            .filter(b -> b.isComplete() && SC2Data.canTrainFrom(b.type(), required))
                            .toList(), physics);
                    if (correct != null) {
                        building = correct;
                        resolvedTag = correct.tag();
                        autoResolved = true;
                        trackerDriven = true;
                    } else {
                        if (intentExecutionListener != null) {
                            intentExecutionListener.onTrainOutcome((int) gameFrame, t, resolvedTag, false, "wrong_building_type");
                        }
                        deferIntent(t, state, physics);
                        return;
                    }
                } else {
                    log.debugf("[EMULATED] Train rejected — %s cannot train %s (needs %s)",
                            building.type(), t.unitType(), required);
                    if (intentExecutionListener != null) {
                        intentExecutionListener.onTrainOutcome((int) gameFrame, t, resolvedTag, false, "wrong_building_type");
                    }
                    return;
                }
            }
        }

        final RaceModel model = (state == friendly) ? playerRaceModel : null;

        // For tracker-driven (r- prefix) intents: skip economy gate checks.
        // These intents represent units the real player DID produce — resource/production
        // checks measure economy accuracy, not physics accuracy.
        // Playbook (pb- prefix) intents are auto-resolved but still go through economy checks.
        if (!trackerDriven) {
            if (model != null) {
                final PlayerStateView view = state;
                if (model.canProduce(view, resolvedTag, t.unitType()) == ProductionDecision.BLOCKED) {
                    recordTrainDiagnostic(t, 3);
                    if (intentExecutionListener != null) {
                        intentExecutionListener.onTrainOutcome((int) gameFrame, t, resolvedTag, false, "production_blocked");
                    }
                    return;
                }
            }

            final int count = SC2Data.trainCount(t.unitType());
            final int mCost = SC2Data.mineralCost(t.unitType()) * count;
            final int gCost = SC2Data.gasCost(t.unitType()) * count;
            final double sCost = SC2Data.supplyCost(t.unitType()) * count;
            final double queuedSupply = physics.buildingQueues.values().stream()
                                                              .flatMap(q -> q.stream()).mapToDouble(ut -> SC2Data.supplyCost(ut) * SC2Data.trainCount(ut)).sum();
            if ((int) state.minerals() < mCost || state.vespene() < gCost
                || state.supplyUsed() + queuedSupply + sCost > state.supply()) {
                recordTrainDiagnostic(t, 4);
                if (intentExecutionListener != null) {
                    intentExecutionListener.onTrainOutcome((int) gameFrame, t, resolvedTag, false, "insufficient_resources");
                }
                return;
            }

            state.deductMinerals(mCost);
            state.deductVespene(gCost);
        } else if (t.completionLoop() > 0) {
            final int mCost = SC2Data.mineralCost(t.unitType());
            final int gCost = SC2Data.gasCost(t.unitType());
            state.deductMinerals(mCost);
            state.deductVespene(gCost);
        }

        final boolean         parallel      = model != null && model.parallelProduction();
        final boolean         reactored     = reactoredBuildings.contains(resolvedTag);
        final int             activeSlots   = physics.activeTrainingCount(resolvedTag);
        final Deque<UnitType> existingQueue = physics.buildingQueues.get(resolvedTag);
        final int             total         = activeSlots + (existingQueue != null ? existingQueue.size() : 0);
        final int queueLimit = (autoResolved || trackerDriven) ? 20 : 5;
        if (!parallel && total >= queueLimit) {
            recordTrainDiagnostic(t, 5); // queue_full
            if (intentExecutionListener != null) {
                intentExecutionListener.onTrainOutcome((int) gameFrame, t, resolvedTag, false, "queue_full");
            }
            if (autoResolved || trackerDriven) {deferIntent(t, state, physics);}
            return;
        }

        if (model != null) {
            model.onProductionCommitted(state, resolvedTag, t.unitType(), this::nextTagString);
        }

        recordTrainDiagnostic(t, 1); // trained
        if (intentExecutionListener != null) {
            intentExecutionListener.onTrainOutcome((int) gameFrame, t, resolvedTag, true, null);
        }
        int maxConcurrent = reactored ? 2 : 1;
        if (trackerDriven && autoResolved && !reactored && activeSlots == 1) {
            long prevStartLoop = physics.buildingCompletionAtLoop.getOrDefault(resolvedTag, 0L)
                                 - SC2Data.trainTimeInLoops(t.unitType());
            if (Math.abs(absLoop - prevStartLoop) <= 10) {
                maxConcurrent = 2;
                reactoredBuildings.add(resolvedTag);
            }
        }
        if (trackerDriven) {trackerDrivenBuildings.add(resolvedTag);}
        if (trackerDriven && t.completionLoop() >= 0) {
            startTraining(resolvedTag, t.unitType(), state, physics, absLoop, t.warpedIn(), t.completionLoop(), t.replayUnitTag());
        } else if (parallel || activeSlots < maxConcurrent) {
            startTraining(resolvedTag, t.unitType(), state, physics, absLoop, t.warpedIn());
        } else {
            physics.buildingQueues.computeIfAbsent(resolvedTag, k -> new ArrayDeque<>())
                                  .add(t.unitType());
        }
    }

    private final List<TrainIntent> deferredTrains = new ArrayList<>();
    private boolean processingDeferred;
    private final List<ResearchIntent> deferredResearch = new ArrayList<>();
    // Diagnostic counters for tracker-driven (r- prefix) train intents.
// Slots: [0]=received [1]=trained [2]=building_not_found [3]=production_blocked
//        [4]=insufficient_resources [5]=queue_full [6]=defer_overflow
    private final Map<UnitType, int[]> trackerTrainDiagnostics = new EnumMap<>(UnitType.class);

    private void recordTrainDiagnostic(TrainIntent t, int slot) {
        if (t.buildingTag() != null && t.buildingTag().startsWith("r-")) {
            trackerTrainDiagnostics.computeIfAbsent(t.unitType(), k -> new int[7])[slot]++;
        }
    }

    public Map<UnitType, int[]> trackerTrainDiagnostics() {
        return Collections.unmodifiableMap(trackerTrainDiagnostics);
    }

    private IntentExecutionListener intentExecutionListener;

    public void setIntentExecutionListener(IntentExecutionListener listener) {
        this.intentExecutionListener = listener;
    }


    private void deferIntent(final TrainIntent t, final PlayerState state, final PhysicsState physics) {
        if (processingDeferred || deferredTrains.size() > 200) {
            recordTrainDiagnostic(t, 6); // defer_overflow
            return;
        }
        deferredTrains.add(t);
    }

    public void processDeferredTrainIntents() {
        if (deferredTrains.isEmpty()) return;
        processingDeferred = true;
        final var snapshot = new ArrayList<>(deferredTrains);
        deferredTrains.clear();  // reset deferred train intents
        final long absLoop = gameFrame * SC2Data.LOOPS_PER_TICK;
        for (final TrainIntent t : snapshot) {
            handleTrain(t, friendly, friendlyPhysics, absLoop);
        }
        processingDeferred = false;
    }

    private void deferResearchIntent(final ResearchIntent r) {
        if (deferredResearch.size() > 200) {return;}
        deferredResearch.add(r);
    }

    public void processDeferredResearchIntents() {
        if (deferredResearch.isEmpty()) {return;}
        final var snapshot = new ArrayList<>(deferredResearch);
        deferredResearch.clear();
        final long absLoop = gameFrame * SC2Data.LOOPS_PER_TICK;
        for (final ResearchIntent r : snapshot) {
            handleResearch(r, friendly, friendlyPhysics, absLoop);
        }
    }


    public void debugCreateBuilding(BuildingType bt, Point2d location) {
        String tag = "debug-" + nextTag++;
        Building debugBldg = new Building(tag, bt, location,
                                          SC2Data.maxBuildingHealth(bt), SC2Data.maxBuildingHealth(bt), true);
        friendly.addBuilding(debugBldg);
        registerBuildingObstacle(debugBldg);
        friendly.addSupply(SC2Data.supplyBonus(bt));
        if (playerRaceModel != null && playerRaceModel.townHallTypes().contains(bt)) {
            registerTownHallWithPatches(tag, location);
        } else if (SC2Data.isGasBuilding(bt)) {
            workerSimulation.onGasBuildingCompleted(tag, location);
        }
    }

    public void debugDeductResources(int minerals, int vespene) {
        friendly.deductMinerals(minerals);
        friendly.deductVespene(vespene);
    }

    public void debugSpawnUnit(String tag, UnitType type, Point2d position) {
        int hp = SC2Data.maxHealth(type);
        int shields = SC2Data.maxShields(type);
        friendly.addUnit(new Unit(tag, type, position, hp, hp, shields, shields, 0, 0));
    }

    public void debugKillUnit(String tag) {
        Unit unit = friendly.units().stream()
                            .filter(u -> u.tag().equals(tag)).findFirst().orElse(null);
        if (unit == null) {return;}
        handleUnitDied(new UnitDiedIntent(tag, unit.type()), friendly, friendlyPhysics);
    }

    private String nextTagString() {
        return "unit-" + nextTag++;
    }

    private void startTraining(final String buildingTag, final UnitType unitType,
                               final PlayerState state, final PhysicsState physics,
                               final long absLoop) {
        startTraining(buildingTag, unitType, state, physics, absLoop, false);
    }

    private void startTraining(final String buildingTag, final UnitType unitType,
                               final PlayerState state, final PhysicsState physics,
                               final long absLoop, final boolean warpedIn) {
        startTraining(buildingTag, unitType, state, physics, absLoop, warpedIn, -1, null);
    }

    private void startTraining(final String buildingTag, final UnitType unitType,
                               final PlayerState state, final PhysicsState physics,
                               final long absLoop, final boolean warpedIn,
                               final long pinnedCompletionLoop, final String replayUnitTag) {
        int effectiveTrainCount = (pinnedCompletionLoop >= 0) ? 1 : SC2Data.trainCount(unitType);
        state.addSupplyUsed(SC2Data.supplyCost(unitType) * effectiveTrainCount);
        final boolean   isEnemy = (state == enemy);
        final RaceModel model   = (state == friendly) ? playerRaceModel : null;
        final double speedMult = (model != null)
                                 ? model.trainingSpeedMultiplier(buildingTag, absLoop) : 1.0;
        final int baseTrainLoops = warpedIn ? SC2Data.GATEWAY_WARP_IN_LOOPS : SC2Data.trainTimeInLoops(unitType);
        final int effectiveTrainLoops = (int) (baseTrainLoops * speedMult);
        final long completesAtLoop = (pinnedCompletionLoop >= 0)
                                     ? pinnedCompletionLoop
                                     : absLoop + effectiveTrainLoops;

        final boolean useSlot2 = physics.buildingTrainingUntil.containsKey(buildingTag);
        if (useSlot2) {
            physics.buildingTrainingUntil2.put(buildingTag, completesAtLoop);
        } else {
            physics.buildingTrainingUntil.put(buildingTag, completesAtLoop);
        }
        physics.buildingCompletionAtLoop.put(buildingTag, completesAtLoop);
        final boolean trackerDriven = pinnedCompletionLoop >= 0;
        final int spawnCount = trackerDriven ? 1
                             : (model != null) ? model.trainCount(unitType) : SC2Data.trainCount(unitType);
        physics.pendingCompletions.add(new PhysicsState.PendingCompletion(completesAtLoop, buildingTag, () -> {
            if (useSlot2) {
                physics.buildingTrainingUntil2.remove(buildingTag);
            } else {
                physics.buildingTrainingUntil.remove(buildingTag);
            }
            if (!physics.buildingQueues.containsKey(buildingTag)
                && !physics.buildingTrainingUntil.containsKey(buildingTag)
                && !physics.buildingTrainingUntil2.containsKey(buildingTag)) {
                physics.buildingCompletionAtLoop.remove(buildingTag);
            }
            if (!isEnemy && completesAtLoop > 0) {
                economyTracker.recordTrainSpending(unitType, SC2Data.mineralCost(unitType) * spawnCount, SC2Data.gasCost(unitType) * spawnCount);
            }
            Building unitSpawnBldg = state.buildings().stream()
                .filter(bl -> bl.tag().equals(buildingTag)).findFirst().orElse(null);
            Point2d unitSpawnPos;
            if (unitSpawnBldg != null) {
                SC2Data.Footprint fp = SC2Data.buildingFootprint(unitSpawnBldg.type());
                int hwFp = SC2Fixed.fromString(String.valueOf(fp.halfWidth()));
                int hhFp = SC2Fixed.fromString(String.valueOf(fp.halfHeight()));
                double clearance = SC2Fixed.toDouble(SC2Math.sqrt(SC2Fixed.mul(hwFp, hwFp) + SC2Fixed.mul(hhFp, hhFp)))
                                   + SC2Data.unitCollisionRadius(unitType) + 0.5;
                unitSpawnPos = new Point2d(
                    (float) (unitSpawnBldg.position().x() + clearance),
                    unitSpawnBldg.position().y());
            } else {
                unitSpawnPos = new Point2d(9, 9);
            }
            for (int i = 0; i < spawnCount; i++) {
                final String tag = (replayUnitTag != null && i == 0) ? replayUnitTag : nextTagString();
                final int    hp  = SC2Data.maxHealth(unitType);
                state.addUnit(new Unit(tag, unitType,
                                       new Point2d(unitSpawnPos.x() + i * 0.5f, unitSpawnPos.y()), hp, hp,
                                       SC2Data.maxShields(unitType), SC2Data.maxShields(unitType), 0, 0));
                log.debugf("[EMULATED] Trained %s (tag=%s)", unitType, tag);
                state.addSupply(SC2Data.unitSupplyProvided(unitType));
                if (model != null) {model.onUnitSpawned(state, unitType, tag, buildingTag);}
                if (!isEnemy && model != null && unitType == playerRaceModel.workerType()) {
                    Building bldg = state.buildings().stream()
                        .filter(bl -> bl.tag().equals(buildingTag)).findFirst().orElse(null);
                    Point2d spawnPos = (bldg != null) ? workerRallySpawnPos(bldg.position()) : new Point2d(9, 9);
                    workerSimulation.onWorkerProduced(tag, spawnPos);
                }
                if (isEnemy && enemyBehavior != null) {enemyBehavior.notifyUnitTrained();}
            }
        }));
    }

    private void drainBuildingQueues(PlayerState state, PhysicsState physics) {
        for (String buildingTag : new ArrayList<>(physics.buildingQueues.keySet())) {
            int activeSlots = physics.activeTrainingCount(buildingTag);
            int maxSlots    = reactoredBuildings.contains(buildingTag) ? 2 : 1;
            if (activeSlots >= maxSlots) {continue;}
            boolean buildingReady = state.buildings().stream()
                                         .anyMatch(b -> b.tag().equals(buildingTag) && b.isComplete());
            if (!buildingReady) {continue;}
            Deque<UnitType> queue = physics.buildingQueues.get(buildingTag);
            if (queue == null || queue.isEmpty()) {
                physics.buildingQueues.remove(buildingTag);
                if (activeSlots == 0) {physics.buildingCompletionAtLoop.remove(buildingTag);}
                continue;
            }
            int slotsToFill = maxSlots - activeSlots;
            for (int s = 0; s < slotsToFill && !queue.isEmpty(); s++) {
                UnitType next  = queue.peek();
                double   sCost = SC2Data.supplyCost(next) * SC2Data.trainCount(next);
                if (!trackerDrivenBuildings.contains(buildingTag) && state.supplyUsed() + sCost > state.supply()) {break;}
                queue.poll();
                if (queue.isEmpty()) {physics.buildingQueues.remove(buildingTag);}
                long completionLoop = physics.buildingCompletionAtLoop.getOrDefault(buildingTag, 0L);
                if (s == 0) {physics.buildingCompletionAtLoop.remove(buildingTag);}
                startTraining(buildingTag, next, state, physics, completionLoop);
            }
        }
    }

    private void handleBuild(BuildIntent b, PlayerState state, PhysicsState physics, long absLoop) {
        final boolean trackerDriven = b.replayTag() != null;
        int mCost, gCost;
        if (b.addonKind() != AddonKind.NONE) {
            mCost = SC2Data.ADDON_MINERAL_COST;
            gCost = b.addonKind() == AddonKind.REACTOR ? SC2Data.REACTOR_GAS_COST : SC2Data.TECH_LAB_GAS_COST;
        } else {
            mCost = SC2Data.mineralCost(b.buildingType());
            gCost = SC2Data.gasCost(b.buildingType());
        }
        if (!trackerDriven) {
            if ((int) state.minerals() < mCost || state.vespene() < gCost) {
                log.debugf("[EMULATED] Cannot build %s — insufficient resources", b.buildingType());
                return;
            }
        }
        state.deductMinerals(mCost);
        state.deductVespene(gCost);
        final String tag = trackerDriven ? b.replayTag() : "bldg-" + nextTag++;
        if (trackerDriven) {trackerDrivenBuildings.add(tag);}
        final BuildingType bt = b.buildingType();
        Building newBldg = new Building(tag, bt, b.location(),
                                       SC2Data.maxBuildingHealth(bt), SC2Data.maxBuildingHealth(bt), false);
        state.addBuilding(newBldg);
        registerBuildingObstacle(newBldg);
        final long completesAtLoop = (b.completionLoop() >= 0)
                                     ? b.completionLoop()
                                     : absLoop + SC2Data.buildTimeInLoops(bt);
        final RaceModel model     = (state == friendly) ? playerRaceModel : null;
        final boolean   isReactor = tag.startsWith("r-") && isReactorAddOn(bt, state);
        final int fMCost = mCost;
        final int fGCost = gCost;
        if (state == friendly && model != null) {
            long buildDurationLoops = completesAtLoop - gameFrame * (long) SC2Data.LOOPS_PER_TICK;
            long buildDurationTicks = (buildDurationLoops + SC2Data.LOOPS_PER_TICK - 1) / SC2Data.LOOPS_PER_TICK;
            long pauseTicks = model.buildWorkerPauseTicks(bt, buildDurationTicks);
            if (pauseTicks > 0) {
                workerSimulation.pauseWorkerForBuilding(b.location(), gameFrame + pauseTicks);
            }
        }
        physics.pendingCompletions.add(new PhysicsState.PendingCompletion(completesAtLoop, tag, () -> {
            markBuildingComplete(tag, state);
            state.addSupply(SC2Data.supplyBonus(bt));
            if (state == friendly) {
                economyTracker.recordBuildSpending(bt, fMCost, fGCost);
            }
            if (model != null) {model.onBuildingComplete(state, bt, tag);}
            if (state == friendly && model != null) {
                if (playerRaceModel.townHallTypes().contains(bt)) {
                    registerTownHallWithPatches(tag, b.location());
                } else if (SC2Data.isGasBuilding(bt)) {
                    workerSimulation.onGasBuildingCompleted(tag, b.location());
                }
            }
            if (isReactor) {
                findNearestProductionBuilding(bt, b.location(), tag, state)
                        .ifPresent(parentTag -> reactoredBuildings.add(parentTag));
            }
            log.debugf("[EMULATED] Completed %s (tag=%s)", bt, tag);
        }));
    }

    private static boolean isReactorAddOn(BuildingType type, PlayerState state) {
        return state.buildings().stream()
                    .anyMatch(b -> b.type() == type && b.isComplete());
    }

    private Optional<String> findNearestProductionBuilding(BuildingType type, Point2d addonPos, String excludeTag, PlayerState state) {
        String bestTag    = null;
        int    bestDistFp = Integer.MAX_VALUE;
        int    addonXFp   = SC2Fixed.fromFloat(addonPos.x());
        int    addonYFp   = SC2Fixed.fromFloat(addonPos.y());
        for (Building b : state.buildings()) {
            if (b.tag().equals(excludeTag)) {continue;}
            if (b.type() != type || !b.isComplete()) {continue;}
            int dxFp   = SC2Fixed.fromFloat(b.position().x()) - addonXFp;
            int dyFp   = SC2Fixed.fromFloat(b.position().y()) - addonYFp;
            int distFp = SC2Math.sqrt(SC2Fixed.mul(dxFp, dxFp) + SC2Fixed.mul(dyFp, dyFp));
            if (distFp < bestDistFp) {
                bestDistFp = distFp;
                bestTag    = b.tag();
            }
        }
        return Optional.ofNullable(bestTag);
    }


    private void markBuildingComplete(String tag, PlayerState state) {
        state.replaceAllBuildings(b -> b.tag().equals(tag)
            ? new Building(b.tag(), b.type(), b.position(), b.health(), b.maxHealth(), true)
            : b);
    }

    private Building shortestQueue(List<Building> candidates, PhysicsState physics) {
        Building best      = null;
        int      bestDepth = Integer.MAX_VALUE;
        for (Building b : candidates) {
            int             active   = physics.activeTrainingCount(b.tag());
            int             maxSlots = reactoredBuildings.contains(b.tag()) ? 2 : 1;
            Deque<UnitType> q        = physics.buildingQueues.get(b.tag());
            int             depth    = active + (q != null ? q.size() : 0) - maxSlots;
            if (depth < bestDepth) {
                bestDepth = depth;
                best      = b;
            }
        }
        return best;
    }


    private void resolveCombat() {
        // Step 1: decrement all cooldowns (floor 0)
        friendlyPhysics.unitCooldowns.replaceAll((tag, cd) -> Math.max(0, cd - 1));
        enemyPhysics.unitCooldowns.replaceAll((tag, cd) -> Math.max(0, cd - 1));
        friendlyPhysics.blinkCooldowns.replaceAll((tag, cd) -> Math.max(0, cd - 1));
        enemyPhysics.blinkCooldowns.replaceAll((tag, cd) -> Math.max(0, cd - 1));

        Map<String, Integer> pending       = new HashMap<>();
        Set<String>          firedFriendly = new HashSet<>();
        Set<String>          firedEnemy    = new HashSet<>();

        // Step 2: collect damage from units where cooldown == 0
        for (Unit attacker : friendly.units()) {
            if (friendlyPhysics.unitCooldowns.getOrDefault(attacker.tag(), 0) > 0) continue;
            nearestInRange(attacker.position(), enemy.units(), SC2Data.attackRange(attacker.type()))
                .ifPresent(target -> {
                    if (!missesHighGround(attacker.position(), target.position(), attacker.type())) {
                        pending.merge(target.tag(),
                            damageCalculator.computeEffective(attacker.type(), target), Integer::sum);
                    }
                    firedFriendly.add(attacker.tag()); // cooldown resets even on miss
                });
        }
        for (Unit attacker : enemy.units()) {
            if (enemyPhysics.unitCooldowns.getOrDefault(attacker.tag(), 0) > 0) continue;
            nearestInRange(attacker.position(), friendly.units(), SC2Data.attackRange(attacker.type()))
                .ifPresent(target -> {
                    if (!missesHighGround(attacker.position(), target.position(), attacker.type())) {
                        pending.merge(target.tag(),
                            damageCalculator.computeEffective(attacker.type(), target), Integer::sum);
                    }
                    firedEnemy.add(attacker.tag()); // cooldown resets even on miss
                });
        }

        // Step 3: apply damage — two-pass (collect all, then apply)
        friendly.replaceAllUnits(u -> applyDamage(u, pending.getOrDefault(u.tag(), 0)));
        List<Unit> deadFriendly = friendly.removeUnitsWhere(u -> u.health() <= 0);
        deadFriendly.forEach(u -> {
            friendlyPhysics.unitTargets.remove(u.tag());
            friendlyPhysics.unitCooldowns.remove(u.tag());
            friendlyPhysics.blinkCooldowns.remove(u.tag());
            movementStrategy.clearUnit(u.tag());
        });

        enemy.replaceAllUnits(u -> applyDamage(u, pending.getOrDefault(u.tag(), 0)));
        List<Unit> deadEnemy = enemy.removeUnitsWhere(u -> u.health() <= 0);
        deadEnemy.forEach(u -> {
            enemyPhysics.unitTargets.remove(u.tag());
            enemyPhysics.unitCooldowns.remove(u.tag());
            enemyPhysics.blinkCooldowns.remove(u.tag());
            movementStrategy.clearUnit(u.tag());
            if (enemyBehavior != null) enemyBehavior.clearRetreating(u.tag());
        });

        // Step 4: reset cooldown for units that fired
        for (Unit u : friendly.units()) {
            if (firedFriendly.contains(u.tag()))
                friendlyPhysics.unitCooldowns.put(u.tag(), SC2Data.attackCooldownInTicks(u.type()));
        }
        for (Unit u : enemy.units()) {
            if (firedEnemy.contains(u.tag()))
                enemyPhysics.unitCooldowns.put(u.tag(), SC2Data.attackCooldownInTicks(u.type()));
        }
    }

    private static Optional<Unit> nearestInRange(Point2d from, List<Unit> candidates, float range) {
        return candidates.stream()
            .filter(u -> distance(from, u.position()) <= range)
            .min(Comparator.comparingDouble(u ->
                distance(from, u.position()) * 1000 + u.health() + u.shields()));
    }

    /**
     * Computes blink retreat target for a unit. Uses the opposing player's units as threat source.
     */
    private Point2d blinkRetreatTarget(Unit unit, PlayerState opponents) {
        Unit nearest = opponents.units().stream()
                                .min(Comparator.comparingDouble(e -> distance(unit.position(), e.position())))
                                .orElse(null);
        if (nearest == null) {return unit.position();}
        int dxFp  = SC2Fixed.fromFloat(unit.position().x()) - SC2Fixed.fromFloat(nearest.position().x());
        int dyFp  = SC2Fixed.fromFloat(unit.position().y()) - SC2Fixed.fromFloat(nearest.position().y());
        int lenFp = SC2Math.sqrt(SC2Fixed.mul(dxFp, dxFp) + SC2Fixed.mul(dyFp, dyFp));
        if (lenFp < 4) {return unit.position();}
        double dx        = SC2Fixed.toDouble(dxFp);
        double dy        = SC2Fixed.toDouble(dyFp);
        float  step      = SC2Data.blinkRange(unit.type());
        double baseAngle = Math.atan2(dy, dx);
        for (int i = 0; i <= 4; i++) {
            for (int sign : new int[]{1, -1}) {
                double angle = baseAngle + sign * i * Math.PI / 4;
                Point2d candidate = new Point2d(
                        (float) (unit.position().x() + Math.cos(angle) * step),
                        (float) (unit.position().y() + Math.sin(angle) * step));
                if (terrainGrid == null || terrainGrid.isWalkable((int) candidate.x(), (int) candidate.y())) {
                    return candidate;
                }
                if (i == 0) {break;}
            }
        }
        return unit.position();
    }

    private void executeBlink(String tag, PlayerState state, PhysicsState physics) {
        PlayerState              opponents    = (state == friendly) ? enemy : friendly;
        Map<String, PhysicsUnit> physicsUnits = (state == friendly) ? friendlyPhysicsUnits : enemyPhysicsUnits;
        state.replaceAllUnits(u -> {
            if (!u.tag().equals(tag)) {return u;}
            Point2d dest     = blinkRetreatTarget(u, opponents);
            int     restored = Math.min(u.shields() + SC2Data.blinkShieldRestore(u.type()), u.maxShields());
            physics.unitTargets.put(tag, dest);
            physics.blinkCooldowns.put(tag, SC2Data.blinkCooldownInTicks(u.type()));
            PhysicsUnit pu = physicsUnits.get(tag);
            if (pu != null) {
                pu.setPosition(dest);
                pu.setDestination(dest);
            }
            return new Unit(u.tag(), u.type(), dest,
                            u.health(), u.maxHealth(), restored, u.maxShields(), 0, 0);
        });
    }

    private void handleMuleCalldown(final MuleCalldownIntent m, final PlayerState state,
                                    final PhysicsState physics, final long absLoop) {
        final String inputTag = m.buildingTag();
        Building oc = state.buildings().stream()
                           .filter(b -> b.tag().equals(inputTag) && b.isComplete()
                                        && b.type() == BuildingType.ORBITAL_COMMAND)
                           .findFirst().orElse(null);
        String calldownTag = inputTag;
        if (oc == null && inputTag != null && inputTag.startsWith("r-")) {
            oc = state.buildings().stream()
                      .filter(b -> b.isComplete() && b.type() == BuildingType.ORBITAL_COMMAND)
                      .findFirst().orElse(null);
            if (oc != null) {
                calldownTag = oc.tag();
            }
        }
        if (oc == null) {
            log.debugf("[EMULATED] MULE calldown rejected — OC %s not ready", inputTag);
            return;
        }
        final RaceModel model = (state == friendly) ? playerRaceModel : null;
        if (model == null) {
            log.debugf("[EMULATED] MULE calldown skipped — no race model for non-friendly state");
            return;
        }
        String muleTag = model.onCalldown(state, calldownTag, absLoop);
        if (muleTag != null && state == friendly) {
            workerSimulation.addMule(muleTag, oc.position());
        }
    }

    private void handleUnitDied(UnitDiedIntent d, PlayerState state, PhysicsState physics) {
        state.removeUnit(d.unitTag());
        state.addSupplyUsed(-SC2Data.supplyCost(d.unitType()));
        state.addSupply(-SC2Data.unitSupplyProvided(d.unitType()));
        if (state == friendly) {
            if (SC2Data.isWorker(d.unitType())) {
                workerSimulation.onWorkerDied(d.unitTag());
            }
            economyTracker.recordUnitDeath(d.unitType());
        }
        physics.unitTargets.remove(d.unitTag());
        physics.unitCooldowns.remove(d.unitTag());
        physics.blinkCooldowns.remove(d.unitTag());
        movementStrategy.clearUnit(d.unitTag());
        friendlyPhysicsUnits.remove(d.unitTag());
        enemyPhysicsUnits.remove(d.unitTag());
    }

    private void handleAbilityInternal(final AbilityIntent a, final PlayerState state,
                                       final PhysicsState physics, final long absLoop) {
        applyAbilityResolved(a, state, physics, absLoop);
    }

    public boolean applyAbility(AbilityIntent a) {
        return applyAbilityResolved(a, friendly, friendlyPhysics, gameFrame * SC2Data.LOOPS_PER_TICK);
    }

    private boolean applyAbilityResolved(final AbilityIntent a, final PlayerState state,
                                         final PhysicsState physics, final long absLoop) {
        final RaceModel model = (state == friendly) ? playerRaceModel : null;
        if (model == null) {return false;}

        String casterTag = a.casterTag();
        String targetTag = a.targetTag();

        if (isAutoResolvable(targetTag)) {
            targetTag = resolveBuilding(targetTag, state);
            if (targetTag == null) {return false;}
        }

        String resolvedCaster = null;
        if (isAutoResolvable(casterTag)) {
            List<String> candidates = resolveBuildingAll(casterTag, state);
            for (String candidate : candidates) {
                if (model.forceAbility(state, candidate, a.ability(), targetTag, absLoop)) {
                    resolvedCaster = candidate;
                    break;
                }
            }
        } else {
            if (model.handleAbility(state, casterTag, a.ability(), targetTag, absLoop)) {
                resolvedCaster = casterTag;
            }
        }
        if (resolvedCaster == null) {return false;}

        if ("MULE_CALLDOWN".equals(a.ability()) && state == friendly) {
            final String ocTag = resolvedCaster;
            Building ocBuilding = state.buildings().stream()
                                       .filter(b -> b.tag().equals(ocTag) && b.type() == BuildingType.ORBITAL_COMMAND)
                                       .findFirst().orElse(null);
            if (ocBuilding != null) {
                String muleTag = TerranRaceModel.muleTag(ocTag, absLoop);
                workerSimulation.addMule(muleTag, ocBuilding.position());
            }
        }

        if (targetTag != null && model.trainingSpeedMultiplier(targetTag, absLoop) < 1.0) {
            final String resolvedTarget = targetTag;
            final long   currentLoop    = absLoop;
            physics.pendingCompletions.replaceAll(pc -> {
                Long trainingUntil = physics.buildingTrainingUntil.get(resolvedTarget);
                if (trainingUntil == null || pc.completesAtLoop() != trainingUntil) {return pc;}
                long remaining = pc.completesAtLoop() - currentLoop;
                if (remaining <= 0) {return pc;}
                long newCompletesAtLoop = currentLoop + remaining / 2;
                physics.buildingTrainingUntil.put(resolvedTarget, newCompletesAtLoop);
                return new PhysicsState.PendingCompletion(newCompletesAtLoop, pc.entityTag(), pc.action());
            });
        }
        return true;
    }

    private static boolean isAutoResolvable(String tag) {
        return tag != null && (tag.startsWith("r-") || tag.startsWith("pb-"));
    }

    private static String stripAutoResolvePrefix(String tag) {
        if (tag.startsWith("pb-")) return tag.substring(3);
        return tag.substring(2); // r- prefix
    }

    private String resolveBuilding(String rTag, PlayerState state) {
        if (state.buildings().stream().anyMatch(b -> b.tag().equals(rTag) && b.isComplete())) {
            return rTag;
        }
        String       typeName = stripAutoResolvePrefix(rTag).toUpperCase();
        BuildingType type;
        try {type = BuildingType.valueOf(typeName);} catch (IllegalArgumentException e) {return null;}
        return state.buildings().stream()
                    .filter(b -> b.isComplete() && b.type() == type)
                    .map(Building::tag)
                    .findFirst().orElse(null);
    }

    private List<String> resolveBuildingAll(String rTag, PlayerState state) {
        String       typeName = stripAutoResolvePrefix(rTag).toUpperCase();
        BuildingType type;
        try {type = BuildingType.valueOf(typeName);} catch (IllegalArgumentException e) {return List.of();}
        return state.buildings().stream()
                    .filter(b -> b.isComplete() && b.type() == type)
                    .map(Building::tag)
                    .toList();
    }


    private void handleResearch(final ResearchIntent r, final PlayerState state,
                                final PhysicsState physics, final long absLoop) {
        if (state.hasUpgrade(r.upgradeType())) {
            log.debugf("[EMULATED] Research rejected — %s already completed", r.upgradeType());
            return;
        }
        final boolean autoResolved  = isAutoResolvable(r.buildingTag());
        final boolean trackerDriven = r.trackerDriven();
        if (!autoResolved && !trackerDriven && physics.buildingResearching.containsKey(r.buildingTag())) {
            log.debugf("[EMULATED] Research rejected — building %s already researching %s",
                       r.buildingTag(), physics.buildingResearching.get(r.buildingTag()));
            return;
        }
        Building building = state.buildings().stream()
                                 .filter(b -> b.tag().equals(r.buildingTag()) && b.isComplete())
                                 .findFirst().orElse(null);
        if (building == null && (autoResolved || trackerDriven)) {
            final BuildingType required = SC2Data.researchedAt(r.upgradeType());
            building = state.buildings().stream()
                            .filter(b -> b.isComplete()
                                         && !physics.buildingResearching.containsKey(b.tag())
                                         && SC2Data.canTrainFrom(b.type(), required))
                            .findFirst().orElse(null);
        }
        if (building == null) {
            if (autoResolved || trackerDriven) {deferResearchIntent(r);}
            log.debugf("[EMULATED] Research deferred/rejected — no %s building for %s",
                       SC2Data.researchedAt(r.upgradeType()), r.upgradeType());
            return;
        }
        final String resolvedTag = building.tag();
        if (!trackerDriven) {
            int mCost = SC2Data.upgradeMineralCost(r.upgradeType());
            int gCost = SC2Data.upgradeVespeneCost(r.upgradeType());
            if ((int) state.minerals() < mCost || state.vespene() < gCost) {
                if (autoResolved) {deferResearchIntent(r);}
                log.debugf("[EMULATED] Research deferred/rejected — insufficient resources for %s", r.upgradeType());
                return;
            }
            state.deductMinerals(mCost);
            state.deductVespene(gCost);
        } else {
            int mCost = SC2Data.upgradeMineralCost(r.upgradeType());
            int gCost = SC2Data.upgradeVespeneCost(r.upgradeType());
            state.deductMinerals(mCost);
            state.deductVespene(gCost);
        }
        int  durationLoops  = SC2Data.upgradeTimeInLoops(r.upgradeType());
        long effectiveStart = (r.commandLoop() >= 0) ? r.commandLoop() : absLoop;
        long completionLoop = effectiveStart + durationLoops;
        final boolean isFriendly = (state == friendly);
        physics.buildingResearching.put(resolvedTag, r.upgradeType());
        physics.buildingResearchUntil.put(resolvedTag, completionLoop);
        physics.pendingCompletions.add(new PhysicsState.PendingCompletion(completionLoop, resolvedTag, () -> {
            state.completeUpgrade(r.upgradeType());
            if (isFriendly) {
                economyTracker.recordResearchSpending(SC2Data.upgradeMineralCost(r.upgradeType()), SC2Data.upgradeVespeneCost(r.upgradeType()));
            }
            physics.buildingResearching.remove(resolvedTag);
            physics.buildingResearchUntil.remove(resolvedTag);
            log.debugf("[EMULATED] Research complete — %s", r.upgradeType());
        }));
        log.debugf("[EMULATED] Research started — %s at building %s, completes at loop %d",
                   r.upgradeType(), resolvedTag, completionLoop);
    }


    private static final Map<String, BuildingType> MORPH_BUILDING_TARGETS = Map.of(
            "Lair", BuildingType.LAIR,
            "Hive", BuildingType.HIVE,
            "GreaterSpire", BuildingType.GREATER_SPIRE,
            "OrbitalCommand", BuildingType.ORBITAL_COMMAND,
            "PlanetaryFortress", BuildingType.PLANETARY_FORTRESS,
            "CreepTumorBurrowed", BuildingType.CREEP_TUMOR
                                                                                    );
    private static final Map<String, BuildingType> ADDON_SWAP_TARGETS = Map.of(
            "BarracksTechLab", BuildingType.BARRACKS,
            "BarracksReactor", BuildingType.BARRACKS,
            "FactoryTechLab", BuildingType.FACTORY,
            "FactoryReactor", BuildingType.FACTORY,
            "StarportTechLab", BuildingType.STARPORT,
            "StarportReactor", BuildingType.STARPORT
                                                                                );

    private static final Map<String, UnitType> MORPH_UNIT_TARGETS = Map.ofEntries(
            Map.entry("Baneling", UnitType.BANELING),
            Map.entry("Ravager", UnitType.RAVAGER),
            Map.entry("BroodLord", UnitType.BROOD_LORD),
            Map.entry("Lurker", UnitType.LURKER),
            Map.entry("Overseer", UnitType.OVERSEER),
            Map.entry("Archon", UnitType.ARCHON),
            Map.entry("Hellbat", UnitType.HELLBAT)
                                                                                 );
    private static final Map<String, UnitType> MODE_SWITCH_TARGETS = Map.of(
            "SiegeTankSieged", UnitType.SIEGE_TANK_SIEGED,
            "SiegeTank", UnitType.SIEGE_TANK,
            "WarpPrismPhasing", UnitType.WARP_PRISM_PHASING,
            "WarpPrism", UnitType.WARP_PRISM,
            "LiberatorAG", UnitType.LIBERATOR_AG,
            "Liberator", UnitType.LIBERATOR,
            "VikingFighter", UnitType.VIKING,
            "VikingAssault", UnitType.VIKING_ASSAULT
                                                                            );
    private static final Map<String, UnitType> MORPH_SOURCE_TYPES = Map.of(
            "Zergling", UnitType.ZERGLING,
            "Roach", UnitType.ROACH,
            "Corruptor", UnitType.CORRUPTOR,
            "Hydralisk", UnitType.HYDRALISK,
            "Overlord", UnitType.OVERLORD,
            "HighTemplar", UnitType.HIGH_TEMPLAR,
            "Hellion", UnitType.HELLION
                                                                          );


    private void handleMorph(MorphIntent m, PlayerState state, PhysicsState physics, long absLoop) {
        BuildingType targetBt = MORPH_BUILDING_TARGETS.get(m.targetName());
        if (targetBt == null) {
            try {
                targetBt = BuildingType.valueOf(m.targetName());
                log.warnf("[EMULATED] Morph target '%s' not in map — resolved via valueOf()", m.targetName());
            } catch (IllegalArgumentException ignored) {}
        }
        if (targetBt != null) {
            String buildingTag = m.unitTag();
            if (isAutoResolvable(buildingTag)) {
                try {
                    BuildingType sourceType = BuildingType.valueOf(m.sourceName());
                    Building resolved = state.buildings().stream()
                                             .filter(b -> b.isComplete() && b.type() == sourceType)
                                             .findFirst().orElse(null);
                    if (resolved != null) {buildingTag = resolved.tag();}
                } catch (IllegalArgumentException ignored) {}
            }
            final String       resolvedTag   = buildingTag;
            final BuildingType finalTargetBt = targetBt;
            boolean            trackerDriven = m.unitTag() != null && m.unitTag().startsWith("r-");
            Building source = state.buildings().stream()
                                   .filter(b -> b.tag().equals(resolvedTag) && (b.isComplete() || trackerDriven))
                                   .findFirst().orElse(null);
            if (source == null) {
                log.debugf("[EMULATED] Building morph rejected — building %s not found or incomplete", resolvedTag);
                return;
            }
            if (trackerDriven) {
                int mCost = SC2Data.mineralCost(targetBt);
                int gCost = SC2Data.gasCost(targetBt);
                state.deductMinerals(mCost);
                state.deductVespene(gCost);
                state.replaceAllBuildings(b -> b.tag().equals(resolvedTag)
                                               ? new Building(b.tag(), finalTargetBt, b.position(), b.health(), b.maxHealth(), b.isComplete())
                                               : b);
                if (state == friendly) {
                    economyTracker.recordMorphSpending(finalTargetBt, mCost, gCost);
                }
                log.debugf("[EMULATED] Tracker-driven building morph — %s → %s (tag=%s, cost=%d/%d)", m.sourceName(), finalTargetBt, resolvedTag, mCost, gCost);
                return;
            }
            int mCost = SC2Data.mineralCost(targetBt);
            int gCost = SC2Data.gasCost(targetBt);
            if ((int) state.minerals() < mCost || state.vespene() < gCost) {
                log.debugf("[EMULATED] Building morph rejected — insufficient resources for %s (need %d/%d, have %d/%d)",
                           targetBt, mCost, gCost, (int) state.minerals(), state.vespene());
                return;
            }
            state.deductMinerals(mCost);
            state.deductVespene(gCost);
            final int morphMCost = (state == friendly) ? SC2Data.mineralCost(finalTargetBt) : 0;
            final int morphGCost = (state == friendly) ? SC2Data.gasCost(finalTargetBt) : 0;
            state.replaceAllBuildings(b -> b.tag().equals(resolvedTag)
                                           ? new Building(b.tag(), finalTargetBt, b.position(), b.health(), b.maxHealth(), false)
                                           : b);
            final RaceModel model = (state == friendly) ? playerRaceModel : null;
            long completesAtLoop = (m.completionLoop() >= 0)
                                   ? m.completionLoop()
                                   : gameFrame * (long) SC2Data.LOOPS_PER_TICK + SC2Data.buildTimeInLoops(finalTargetBt);
            physics.pendingCompletions.add(new PhysicsState.PendingCompletion(completesAtLoop, resolvedTag, () -> {
                markBuildingComplete(resolvedTag, state);
                if (state == friendly) {
                    economyTracker.recordMorphSpending(finalTargetBt, morphMCost, morphGCost);
                }
                if (model != null) {model.onBuildingComplete(state, finalTargetBt, resolvedTag);}
                log.debugf("[EMULATED] Building morph complete — %s → %s", m.sourceName(), finalTargetBt);
            }));
            return;
        }
        BuildingType addonTarget = ADDON_SWAP_TARGETS.get(m.targetName());
        if (addonTarget != null) {
            state.replaceAllBuildings(b -> b.tag().equals(m.unitTag())
                                           ? new Building(b.tag(), addonTarget, b.position(), b.health(), b.maxHealth(), b.isComplete())
                                           : b);
            log.debugf("[EMULATED] Add-on swap — %s → %s (tag=%s)", m.sourceName(), addonTarget, m.unitTag());
            return;
        }
        UnitType modeTarget = MODE_SWITCH_TARGETS.get(m.targetName());
        if (modeTarget != null) {
            state.replaceAllUnits(u -> u.tag().equals(m.unitTag())
                                       ? new Unit(u.tag(), modeTarget, u.position(), u.health(), u.maxHealth(), u.shields(), u.maxShields(), u.weaponCooldownTicks(), u.blinkCooldownTicks())
                                       : u);
            Map<String, PhysicsUnit> physicsUnits = (state == friendly) ? friendlyPhysicsUnits : enemyPhysicsUnits;
            PhysicsUnit pu = physicsUnits.get(m.unitTag());
            if (pu != null) { pu.updateType(modeTarget); }
            return;
        }
        UnitType targetUnit = MORPH_UNIT_TARGETS.get(m.targetName());
        if (targetUnit == null) {
            log.debugf("[EMULATED] Morph rejected — unknown target %s", m.targetName());
            return;
        }
        Unit source = state.units().stream()
                           .filter(u -> u.tag().equals(m.unitTag()))
                           .findFirst().orElse(null);
        if (source == null && isAutoResolvable(m.unitTag())) {
            UnitType sourceType = MORPH_SOURCE_TYPES.get(m.sourceName());
            if (sourceType != null) {
                source = state.units().stream()
                              .filter(u -> u.type() == sourceType)
                              .findFirst().orElse(null);
            }
        }
        if (source == null) {
            log.debugf("[EMULATED] Unit morph rejected — unit %s not found", m.unitTag());
            return;
        }
        boolean trackerDrivenUnit = m.unitTag() != null && m.unitTag().startsWith("r-");
        if (!trackerDrivenUnit) {
            int mCost = SC2Data.mineralCost(targetUnit);
            int gCost = SC2Data.gasCost(targetUnit);
            if ((int) state.minerals() < mCost || state.vespene() < gCost) {
                log.debugf("[EMULATED] Unit morph rejected — insufficient resources for %s (need %d/%d, have %d/%d)",
                           targetUnit, mCost, gCost, (int) state.minerals(), state.vespene());
                return;
            }
            state.deductMinerals(mCost);
            state.deductVespene(gCost);
            if (state == friendly) {
                economyTracker.recordMorphSpending(targetUnit, mCost, gCost);
            }
            Map<String, PhysicsUnit> nonTrackerPhysicsUnits = (state == friendly) ? friendlyPhysicsUnits : enemyPhysicsUnits;
            nonTrackerPhysicsUnits.remove(source.tag());
            state.removeUnit(source.tag());
            String tag = nextTagString();
            int    hp  = SC2Data.maxHealth(targetUnit);
            state.addUnit(new Unit(tag, targetUnit, source.position(), hp, hp, 0, 0, 0, 0));
            log.debugf("[EMULATED] Unit morph %s → %s (tag=%s)", m.sourceName(), m.targetName(), tag);
        } else {
            if (state == friendly) {
                int mCost = SC2Data.mineralCost(targetUnit);
                int gCost = SC2Data.gasCost(targetUnit);
                economyTracker.recordMorphSpending(targetUnit, mCost, gCost);
            }
            int hp = SC2Data.maxHealth(targetUnit);
            final String sourceTag = source.tag();
            state.replaceAllUnits(u -> u.tag().equals(sourceTag)
                ? new Unit(u.tag(), targetUnit, u.position(), hp, hp, 0, 0, 0, 0)
                : u);
            Map<String, PhysicsUnit> morphPhysicsUnits = (state == friendly) ? friendlyPhysicsUnits : enemyPhysicsUnits;
            PhysicsUnit morphPu = morphPhysicsUnits.get(sourceTag);
            if (morphPu != null) { morphPu.updateType(targetUnit); }
            log.debugf("[EMULATED] Unit morph %s → %s (tag=%s, tracker-driven)", m.sourceName(), m.targetName(), sourceTag);
        }
    }


    /**
     * Returns true if this attack should miss due to low-ground-to-high-ground penalty.
     * Condition: attacker on LOW, target on HIGH, attack is ranged (range > 1.0), and RNG says miss.
     * Returns false (no miss) when terrainGrid is null or the height condition is not met.
     */
    private boolean missesHighGround(Point2d attackerPos, Point2d targetPos, UnitType attackerType) {
        if (terrainGrid == null) return false;
        if (SC2Data.attackRange(attackerType) <= 1.0f) return false; // melee — never penalised
        TerrainGrid.Height ah = terrainGrid.heightAt((int) attackerPos.x(), (int) attackerPos.y());
        TerrainGrid.Height th = terrainGrid.heightAt((int) targetPos.x(),   (int) targetPos.y());
        if (ah != TerrainGrid.Height.LOW || th != TerrainGrid.Height.HIGH) return false;
        return random.nextDouble() < 0.25;
    }

    private static Unit applyDamage(Unit u, int damage) {
        if (damage <= 0) return u;
        int shieldsLeft = Math.max(0, u.shields() - damage);
        int overflow    = Math.max(0, damage - u.shields());
        int hpLeft      = Math.max(0, u.health() - overflow);
        return new Unit(u.tag(), u.type(), u.position(), hpLeft, u.maxHealth(),
                        shieldsLeft, u.maxShields(), 0, 0);
    }

    /**
     * Package-private for testing — linear interpolation toward target.
     */
    static Point2d stepToward(Point2d from, Point2d to, double speed) {
        double dx = to.x() - from.x();
        double dy = to.y() - from.y();
        double dist = Math.sqrt(dx * dx + dy * dy);
        if (dist <= speed) return to;
        return new Point2d(
            (float)(from.x() + dx * speed / dist),
            (float)(from.y() + dy * speed / dist));
    }


    // Tile-aligned: matches markRectangularObstacle's integer truncation so enforceWall
    // and the NavMesh pathfinder agree on building boundaries.
    private static boolean insideFootprint(Point2d p, Building bldg) {
        SC2Data.Footprint fp = SC2Data.buildingFootprint(bldg.type());
        float hw = fp.halfWidth();
        float hh = fp.halfHeight();
        float cx = (float) bldg.position().x();
        float cy = (float) bldg.position().y();
        int minX = (int) (cx - hw);
        int maxX = (int) (cx + hw);
        int minY = (int) (cy - hh);
        int maxY = (int) (cy + hh);
        int px = (int) p.x();
        int py = (int) p.y();
        return px >= minX && px <= maxX && py >= minY && py <= maxY;
    }


    static int distanceFp(Point2d a, Point2d b) {
        int dxFp = SC2Fixed.fromFloat(a.x()) - SC2Fixed.fromFloat(b.x());
        int dyFp = SC2Fixed.fromFloat(a.y()) - SC2Fixed.fromFloat(b.y());
        return SC2Math.dist(dxFp, dyFp);
    }

    static double distance(Point2d a, Point2d b) {
        return SC2Fixed.toDouble(distanceFp(a, b));
    }

    public GameState snapshot() {
        // Stamp weapon cooldown from unitCooldowns map onto each friendly unit.
        // friendly.units always carries weaponCooldownTicks=0; the true cooldown lives in unitCooldowns.
        // Exclude workers in BUILDING state — SC2 removes them from the unit list during building warp.
        java.util.Set<String> buildingTags = workerSimulation.buildingWorkerTags();
        List<Unit> friendlyWithCooldown = friendly.units().stream()
            .filter(u -> !buildingTags.contains(u.tag()))
            .map(u -> new Unit(u.tag(), u.type(), u.position(),
                               u.health(), u.maxHealth(), u.shields(), u.maxShields(),
                               friendlyPhysics.unitCooldowns.getOrDefault(u.tag(), 0),
                               friendlyPhysics.blinkCooldowns.getOrDefault(u.tag(), 0)))
            .toList();

        List<Unit> stagingArea = enemyBehavior != null
            ? enemyBehavior.stagingArea
            : List.of();

        int workerCount = workerCountOverride >= 0
            ? workerCountOverride
            : (int) friendlyWithCooldown.stream().filter(u -> SC2Data.isWorker(u.type())).count();
        int reportedMinerals = Math.max(0, (int) friendly.minerals());
        int reportedVespene = Math.max(0, friendly.vespene());
        PlayerEconomyStats friendlyEconomy = economyTracker.currentStats(
            reportedMinerals, reportedVespene,
            friendly.supply(), friendly.supplyUsed(), workerCount);

        if (fogEnabled) {
            List<Unit> visibleEnemies = enemy.units().stream()
                .filter(u -> visibility.isVisible(u.position()))
                .toList();
            List<Unit> visibleStaging = stagingArea.stream()
                .filter(u -> visibility.isVisible(u.position()))
                .toList();
            return new GameState(reportedMinerals, reportedVespene, friendly.supply(), friendly.supplyUsed(), friendlyWithCooldown, List.copyOf(friendly.buildings()), visibleEnemies, List.copyOf(enemy.buildings()), visibleStaging, List.copyOf(geysers), List.of(), gameFrame, null, friendlyEconomy, PlayerEconomyStats.EMPTY, friendly.completedUpgradeNames(), Set.of());
        }
        return new GameState(reportedMinerals, reportedVespene, friendly.supply(), friendly.supplyUsed(), friendlyWithCooldown, List.copyOf(friendly.buildings()), List.copyOf(enemy.units()), List.copyOf(enemy.buildings()), List.copyOf(stagingArea), List.copyOf(geysers), List.of(), gameFrame, null, friendlyEconomy, PlayerEconomyStats.EMPTY, friendly.completedUpgradeNames(), Set.of());
    }

    public java.util.List<io.quarkmind.sc2.playbook.WorkerSnapshot> workerSnapshots() {
        return workerSimulation.workerSnapshots();
    }


    private GameState snapshotForEnemy() {
        // Enemy sees friendly units as their "enemies"
        return new GameState(0, 0, 0, 0, List.of(), List.of(), List.copyOf(friendly.units()), List.of(), List.of(), List.of(), List.of(), gameFrame, null, PlayerEconomyStats.EMPTY, PlayerEconomyStats.EMPTY, Set.of(), Set.of());
    }

    /** Returns the current visibility grid — used by EmulatedEngine to update VisibilityHolder. */
    VisibilityGrid observeVisibility() { return visibility; }

    // --- Package-private: called by EmulatedEngine ---

    /** Set unit movement speed in tiles/tick. Called by EmulatedEngine each tick for live config. */
    void setUnitSpeed(double speed) { this.unitSpeed = speed; }

    /** Configure the enemy wave. Call before reset() — pendingWaves survives reset(). */
    void configureWave(long spawnFrame, int unitCount, UnitType unitType) {
        pendingWaves.clear();
        List<UnitType> types = Collections.nCopies(unitCount, unitType);
        pendingWaves.add(new EnemyWave(
            spawnFrame,
            new ArrayList<>(types),
            EnemyBehavior.STAGING_POS,
            new Point2d(8, 8)
        ));
    }

    // --- Package-private: used by EmulatedGameTest ---

    /** Sets mining probe counts per base — one-shot override consumed by the next tick. */
    // Cached models for countWorkersPerBase(Race, ...) — avoids per-call allocation
    private static final RaceModel PROTOSS_WORKER_MODEL = new ProtossRaceModel();
    private static final RaceModel TERRAN_WORKER_MODEL  = new TerranRaceModel();
    private static final RaceModel ZERG_WORKER_MODEL    = new ZergRaceModel();

    /** Race-aware overload for callers outside the package (e.g. ReplayValidationHarness). */
    public static int[] countWorkersPerBase(final Race race,
                                            final List<Building> buildings,
                                            final List<Unit> units) {
        final RaceModel model = switch (race) {
            case PROTOSS -> PROTOSS_WORKER_MODEL;
            case TERRAN  -> TERRAN_WORKER_MODEL;
            case ZERG    -> ZERG_WORKER_MODEL;
        };
        return countWorkersPerBase(model, buildings, units);
    }

    /**
     * Assigns each worker to its nearest complete town hall by squared distance.
     */
    static int[] countWorkersPerBase(final RaceModel model,
                                     final List<Building> buildings,
                                     final List<Unit> units) {
        final java.util.Set<BuildingType> townHalls  = model.townHallTypes();
        final UnitType                    workerType = model.workerType();
        final List<Building> bases = buildings.stream()
                                              .filter(b -> townHalls.contains(b.type()) && b.isComplete())
                                              .toList();
        if (bases.isEmpty()) {return new int[0];}

        final int[] counts = new int[bases.size()];
        for (final Unit u : units) {
            if (u.type() != workerType) {continue;}
            int nearest   = 0;
            int minDistFp = Integer.MAX_VALUE;
            int uxFp      = SC2Fixed.fromFloat(u.position().x());
            int uyFp      = SC2Fixed.fromFloat(u.position().y());
            for (int i = 0; i < bases.size(); i++) {
                int dxFp = uxFp - SC2Fixed.fromFloat(bases.get(i).position().x());
                int dyFp = uyFp - SC2Fixed.fromFloat(bases.get(i).position().y());
                int dFp  = SC2Math.sqrt(SC2Fixed.mul(dxFp, dxFp) + SC2Fixed.mul(dyFp, dyFp));
                if (dFp < minDistFp) {
                    minDistFp = dFp;
                    nearest   = i;
                }
            }
            counts[nearest]++;
        }
        return counts;
    }

    public static java.util.Map<String, Integer> countGasWorkersPerBuilding(
            final Race race, final GameState state) {
        final RaceModel model = switch (race) {
            case PROTOSS -> PROTOSS_WORKER_MODEL;
            case TERRAN -> TERRAN_WORKER_MODEL;
            case ZERG -> ZERG_WORKER_MODEL;
        };
        final UnitType workerType = model.workerType();
        final List<Building> gasBuildings = state.myBuildings().stream()
                                                 .filter(b -> SC2Data.isGasBuilding(b.type()) && b.isComplete())
                                                 .toList();
        final int                            twoTilesFp = SC2Fixed.fromString("2");
        final java.util.Map<String, Integer> counts     = new java.util.HashMap<>();
        for (final Unit u : state.myUnits()) {
            if (u.type() != workerType) {continue;}
            Building nearest       = null;
            int      nearestDistFp = Integer.MAX_VALUE;
            int      uxFp          = SC2Fixed.fromFloat(u.position().x());
            int      uyFp          = SC2Fixed.fromFloat(u.position().y());
            for (final Building b : gasBuildings) {
                int dxFp = uxFp - SC2Fixed.fromFloat(b.position().x());
                int dyFp = uyFp - SC2Fixed.fromFloat(b.position().y());
                int dFp  = SC2Math.sqrt(SC2Fixed.mul(dxFp, dxFp) + SC2Fixed.mul(dyFp, dyFp));
                if (dFp < twoTilesFp && dFp < nearestDistFp) {
                    nearestDistFp = dFp;
                    nearest       = b;
                }
            }
            if (nearest != null) {
                counts.merge(nearest.tag(), 1, Integer::sum);
            }
        }
        return counts;
    }

    /** Wires an EnemyStrategy through an EnemyBehavior — test shim for retreat tests.
     *  Uses a permissive TechTree so existing tests are not affected by tech-tree gating. */
    void setEnemyStrategy(EnemyStrategy s) {
        if (s == null) {
            this.enemyBehavior = null;
        } else {
            TechTree permissive = new TechTree() {
                @Override public boolean canTrain(UnitType u, Set<BuildingType> b) { return true; }
                @Override public Optional<BuildingType> nextRequired(UnitType u, Set<BuildingType> b) { return Optional.empty(); }
            };
            this.enemyBehavior = new EnemyBehavior(s, enemy, permissive);
        }
    }

    /** Sets the EnemyBehavior directly — for tests that need full control. */
    public void setEnemyBehavior(EnemyBehavior b) { this.enemyBehavior = b; }

    /** Sets the player race model. Call before reset(). Default is ProtossRaceModel. */
    public void setPlayerRaceModel(RaceModel model) { this.playerRaceModel = model; }

    public RaceModel playerRaceModel() {return playerRaceModel;}


    int  enemyMinerals()  { return (int) enemy.minerals(); }
    int  enemyStagingSize() { return enemyBehavior != null ? enemyBehavior.stagingArea.size() : 0; }

    /** Direct mineral override for tests — avoids tick-based accumulation. */
    void setMineralsForTesting(int amount) { friendly.setMinerals(amount); }

    void setVespeneForTesting(int amount) {friendly.setVespene(amount);}

    void setSupplyForTesting(int amount)  {friendly.setSupply(amount);}


    /** Positions an enemy near the base for combat tests. */
    void spawnEnemyForTesting(UnitType type, Point2d position) {
        int hp = SC2Data.maxHealth(type);
        String tag = "test-enemy-" + nextTag++;
        enemy.addUnit(new Unit(tag, type, position, hp, hp,
            SC2Data.maxShields(type), SC2Data.maxShields(type), 0, 0));
        enemyPhysics.unitTargets.put(tag, EnemyBehavior.NEXUS_POS);
    }

    /** Sets a friendly unit's health for combat threshold tests. */
    void setHealthForTesting(String tag, int health) {
        friendly.replaceAllUnits(u -> u.tag().equals(tag)
            ? new Unit(u.tag(), u.type(), u.position(), health, u.maxHealth(), u.shields(), u.maxShields(), 0, 0)
            : u);
    }

    /** Sets a friendly unit's shields for shield absorption tests. */
    void setShieldsForTesting(String tag, int shields) {
        friendly.replaceAllUnits(u -> u.tag().equals(tag)
            ? new Unit(u.tag(), u.type(), u.position(), u.health(), u.maxHealth(), shields, u.maxShields(), 0, 0)
            : u);
    }

    /** Spawns a friendly unit at a specific position for combat tests. Returns the unit's tag. */
    String spawnFriendlyForTesting(UnitType type, Point2d position) {
        String tag = "test-unit-" + nextTag++;
        int hp = SC2Data.maxHealth(type);
        friendly.addUnit(new Unit(tag, type, position, hp, hp,
            SC2Data.maxShields(type), SC2Data.maxShields(type), 0, 0));
        return tag;
    }

    /** Sets an enemy unit's shields directly — for testing Hardened Shield at 0 shields. */
    void setEnemyShieldsForTesting(String tag, int shields) {
        enemy.replaceAllUnits(u -> u.tag().equals(tag)
            ? new Unit(u.tag(), u.type(), u.position(), u.health(), u.maxHealth(),
                       shields, u.maxShields(), 0, 0)
            : u);
    }

    /** Returns a copy of retreating unit tags — for E6 retreat assertions. */
    Set<String> retreatingUnitTags() {
        return enemyBehavior != null ? Set.copyOf(enemyBehavior.retreatingUnits()) : Set.of();
    }

    /** Sets initialAttackSize directly — simulates a wave having been launched. */
    void setInitialAttackSizeForTesting(int n) {
        if (enemyBehavior != null) enemyBehavior.setInitialAttackSizeForTesting(n);
    }

    /** Sets an enemy unit's health directly — for retreat health threshold tests. */
    void setEnemyHealthForTesting(String tag, int health) {
        enemy.replaceAllUnits(u -> u.tag().equals(tag)
            ? new Unit(u.tag(), u.type(), u.position(), health, u.maxHealth(),
                       u.shields(), u.maxShields(), 0, 0)
            : u);
    }

    /** Swap movement strategy — used by pathfinding tests. Default is DirectMovement. */
    public void setMovementStrategy(MovementStrategy s) { this.movementStrategy = s; }

    public void enablePhysicsEngine() {
        this.physicsEnabled = true;
        this.physicsEngine = null;
    }


    public void setTerrainGrid(TerrainGrid g) {
        this.terrainGrid = g;
        workerSimulation.setTerrainGrid(g);
        if (g != null) {
            this.navMesh = NavMeshBuilder.build(g);
            workerSimulation.setPathfinder(new NavMeshPathfinder(navMesh, g));
        } else {
            this.navMesh = null;
        }
        if (physicsEnabled) { this.physicsEngine = null; }
    }

    TerrainGrid getTerrainGrid() {
        return terrainGrid;
    }


    public void injectWorkerForPinnedCalibration() {
        UnitType workerType = playerRaceModel.workerType();
        int      mCost      = SC2Data.mineralCost(workerType);
        friendly.deductMinerals(mCost);
        friendly.addSupplyUsed(SC2Data.supplyCost(workerType));
        String tag = nextTagString();
        int    hp  = SC2Data.maxHealth(workerType);
        Building nexus = friendly.buildings().stream()
                                 .filter(b -> playerRaceModel.townHallTypes().contains(b.type()) && b.isComplete())
                                 .findFirst().orElse(null);
        Point2d basePos = nexus != null ? nexus.position() : new Point2d(9, 9);
        Point2d spawnPos = nexus != null ? workerRallySpawnPos(basePos) : basePos;
        friendly.addUnit(new Unit(tag, workerType, spawnPos, hp, hp,
                                  SC2Data.maxShields(workerType), SC2Data.maxShields(workerType), 0, 0));
        workerSimulation.onWorkerProducedAtBase(tag, basePos);
        economyTracker.recordTrainSpending(workerType, mCost, 0);
    }

    private Point2d workerRallySpawnPos(Point2d nexusPos) {
        Point2d mineralCentroid = workerSimulation.mineralCentroidForBase(nexusPos);
        if (mineralCentroid == null) {return nexusPos;}
        int[] result = WorkerSimulation.edgePointFp(
                SC2Fixed.fromFloat(nexusPos.x()), SC2Fixed.fromFloat(nexusPos.y()),
                SC2Fixed.fromFloat(mineralCentroid.x()), SC2Fixed.fromFloat(mineralCentroid.y()),
                WorkerSimulation.TOWN_HALL_RADIUS_FP);
        return new Point2d(SC2Fixed.toFloat(result[0]), SC2Fixed.toFloat(result[1]));
    }

    public void injectWorkerAtBase(Point2d basePosition) {
        UnitType workerType = playerRaceModel.workerType();
        int      mCost      = SC2Data.mineralCost(workerType);
        friendly.deductMinerals(mCost);
        friendly.addSupplyUsed(SC2Data.supplyCost(workerType));
        String tag = nextTagString();
        int    hp  = SC2Data.maxHealth(workerType);
        Point2d spawnPos = workerRallySpawnPos(basePosition);
        friendly.addUnit(new Unit(tag, workerType, spawnPos, hp, hp,
                                  SC2Data.maxShields(workerType), SC2Data.maxShields(workerType), 0, 0));
        workerSimulation.onWorkerProducedAtBase(tag, basePosition);
        economyTracker.recordTrainSpending(workerType, mCost, 0);
    }

    public void setAutoTransferEnabled(boolean enabled) {
        workerSimulation.setAutoTransferEnabled(enabled);
    }


    public void setFogEnabled(boolean enabled) { this.fogEnabled = enabled; }

    /** Injects a predictable Random for miss-chance tests. */
    void setRandomForTesting(Random r) { this.random = r; }

    /** Adds a unit directly to enemy staging area — for fog-of-war staging visibility tests. */
    void addStagedUnitForTesting(UnitType type, Point2d position) {
        // Requires enemyBehavior != null — call setEnemyStrategy() first in tests
        String tag = "test-staging-" + nextTag++;
        int hp = SC2Data.maxHealth(type);
        enemyBehavior.stagingArea.add(new Unit(tag, type, position, hp, hp,
            SC2Data.maxShields(type), SC2Data.maxShields(type), 0, 0));
    }

    /** Test helper — adds a friendly unit directly to friendly.units. Package-private. */
    void spawnFriendlyUnitForTesting(UnitType type, Point2d position) {
        int hp  = SC2Data.maxHealth(type);
        int sh  = SC2Data.maxShields(type);
        String tag = "test-friendly-" + nextTag++;
        friendly.addUnit(new Unit(tag, type, position, hp, hp, sh, sh, 0, 0));
    }

    /** Adds a complete friendly building — for tests that need a specific building to train from. */
    Building spawnBuildingForTesting(BuildingType type, Point2d position) {
        String tag = "bldg-test-" + nextTag++;
        Building b = new Building(tag, type, position,
            SC2Data.maxBuildingHealth(type), SC2Data.maxBuildingHealth(type), true);
        friendly.addBuilding(b);
        registerBuildingObstacle(b);
        if (playerRaceModel != null) {
            playerRaceModel.onBuildingComplete(friendly, type, tag);
        }
        return b;
    }

    /** Adds a complete enemy building — for tests that seed enemy production infrastructure. */
    void spawnEnemyBuildingForTesting(BuildingType type, Point2d position) {
        String tag = "enemy-bldg-test-" + nextTag++;
        int hp = SC2Data.maxBuildingHealth(type);
        Building enemyBldg = new Building(tag, type, position, hp, hp, true);
        enemy.addBuilding(enemyBldg);
        registerBuildingObstacle(enemyBldg);
    }


    PhysicsUnit getFriendlyPhysicsUnitForTesting(String tag) {return friendlyPhysicsUnits.get(tag);}

    /** Sets friendly supply caps — for tests that need more than the 3 default free supply. */
    void setSupplyForTesting(int supply, double supplyUsed) {
        friendly.setSupply(supply);
        friendly.setSupplyUsed(supplyUsed);
    }

    /**
     * Sets the supply cap from replay ground truth.
     * The real player builds Pylons that EmulatedGame cannot reconstruct from game events;
     * syncing supply from GT prevents the initial 15-supply cap from blocking training.
     * Does not change supplyUsed — only expands or contracts the cap.
     * Public: called from ReplayValidationHarness in a different package.
     */
    public void setSupplyCapForHarness(int supply) {
        friendly.setSupply(supply);
    }

    public void setSupplyUsedForHarness(double supplyUsed) {
        friendly.setSupplyUsed(supplyUsed);
    }


    /**
     * Sets the friendly vespene pool from replay ground truth.
     * Mirrors the vespene the real player had available at this tick,
     * so gas-unit TrainIntents are not rejected by the resource check.
     * Public: called from ReplayValidationHarness in a different package.
     */
    public void setVespeneForHarness(int vespene) {
        friendly.setVespene(vespene);
    }

    public void setMineralsForHarness(double minerals) {
        friendly.setMinerals(minerals);
    }

    public void syncSpendingFromGt(PlayerEconomyStats gt) {
        economyTracker.overrideSpending(
            gt.mineralsUsedCurrentArmy(), gt.mineralsUsedCurrentEconomy(), gt.mineralsUsedCurrentTechnology(),
            gt.vespeneUsedCurrentArmy(), gt.vespeneUsedCurrentEconomy(), gt.vespeneUsedCurrentTechnology());
    }

    public void clearSpendingOverride() {
        economyTracker.clearSpendingOverride();
    }

    public void syncMineralRateFromGt(int gtMineralRate) {
        economyTracker.overrideMineralRate(gtMineralRate);
    }

    public void syncVespeneRateFromGt(int gtVespeneRate) {
        economyTracker.overrideVespeneRate(gtVespeneRate);
    }

    private int workerCountOverride = -1;

    public void setWorkerCountForHarness(int workerCount) {
        this.workerCountOverride = workerCount;
    }




    public int gasSlotCount() {
        return workerSimulation.gasSlotCount();
    }

    public int totalGasWorkers() {
        return workerSimulation.totalGasWorkers();
    }

    public double cumulativeGasIncome() {return cumulativeGasIncome;}


    private final Set<String> reactoredBuildings = new HashSet<>();
    private final Set<String> trackerDrivenBuildings = new HashSet<>();

    public void markBuildingReactored(String buildingTag) {reactoredBuildings.add(buildingTag);}

    public boolean isReactored(String buildingTag)        {return reactoredBuildings.contains(buildingTag);}


    /**
     * Injects a building directly into the friendly player state without resource deduction.
     * Used by ReplayValidationHarness for buildings that are gifted at game start (not
     * purchased), e.g. the initial Nexus. The real player never spent minerals on these,
     * so no cost deduction is correct.
     */
    public void removeDestroyedBuilding(String tag, BuildingType type) {
        friendly.buildings().stream().filter(b -> b.tag().equals(tag)).findFirst().ifPresent(b -> {
            clearBuildingObstacle(b);
            friendly.addSupply(-SC2Data.supplyBonus(type));
            economyTracker.recordBuildingDestroyed(type);
        });
        friendly.removeBuilding(tag);
    }


    private void handleBuildingBorn(BuildingBornIntent bb, PlayerState state, PhysicsState physics, long loop) {
        Building bornBldg = new Building(bb.tag(), bb.type(), bb.position(),
                                         SC2Data.maxBuildingHealth(bb.type()), SC2Data.maxBuildingHealth(bb.type()), true);
        state.addBuilding(bornBldg);
        registerBuildingObstacle(bornBldg);
        state.addSupply(SC2Data.supplyBonus(bb.type()));
        if (state == friendly && loop > 0) {
            int mCost = SC2Data.mineralCost(bb.type());
            int gCost = SC2Data.gasCost(bb.type());
            state.deductMinerals(mCost);
            state.deductVespene(gCost);
            economyTracker.recordBuildSpending(bb.type(), mCost, gCost);
        }
        if (state == friendly && playerRaceModel != null) {
            if (playerRaceModel.townHallTypes().contains(bb.type())) {
                registerTownHallWithPatches(bb.tag(), bb.position());
            } else if (SC2Data.isGasBuilding(bb.type())) {
                workerSimulation.onGasBuildingCompleted(bb.tag(), bb.position());
            }
        }
    }


    private void handleBuildingDied(BuildingDiedIntent bd, PlayerState state, PhysicsState physics) {
        physics.cancelCompletionsForEntity(bd.tag());
        state.buildings().stream().filter(b -> b.tag().equals(bd.tag())).findFirst().ifPresent(b -> {
            clearBuildingObstacle(b);
            state.addSupply(-SC2Data.supplyBonus(bd.type()));
            if (state == friendly) {
                economyTracker.recordBuildingDestroyed(bd.type());
                if (SC2Data.isGasBuilding(bd.type())) {
                    workerSimulation.onGasBuildingDestroyed(bd.tag());
                }
            }
        });
        state.removeBuilding(bd.tag());
    }


    public void injectReplayBuilding(Building building) {
        friendly.addBuilding(building);
        registerBuildingObstacle(building);
        if (building.isComplete()) {
            economyTracker.recordBuildSpending(building.type(), SC2Data.mineralCost(building.type()), SC2Data.gasCost(building.type()));
            friendly.addSupply(SC2Data.supplyBonus(building.type()));
            if (playerRaceModel != null) {
                if (playerRaceModel.townHallTypes().contains(building.type())) {
                    registerTownHallWithPatches(building.tag(), building.position());
                } else if (SC2Data.isGasBuilding(building.type())) {
                    workerSimulation.onGasBuildingCompleted(building.tag(), building.position());
                }
            }
        }
    }

    /**
     * Injects a building into the friendly player state and deducts its mineral cost.
     * Used by ReplayValidationHarness for buildings ordered during the game.
     * Minerals may go negative when EM's model-approximated balance is below the real
     * player's balance at injection time. The debt is repaid through mining income over
     * the next few ticks — this correctly blocks training during the player's
     * mineral-constrained period without flooring EM at 0.
     */
    public void injectReplayBuildingWithCost(Building building) {
        friendly.deductMinerals(SC2Data.mineralCost(building.type()));
        friendly.addBuilding(building);
        registerBuildingObstacle(building);
        if (building.isComplete()) {
            friendly.addSupply(SC2Data.supplyBonus(building.type()));
            if (playerRaceModel != null) {
                if (playerRaceModel.townHallTypes().contains(building.type())) {
                    registerTownHallWithPatches(building.tag(), building.position());
                } else if (SC2Data.isGasBuilding(building.type())) {
                    workerSimulation.onGasBuildingCompleted(building.tag(), building.position());
                }
            }
        }
    }

    /**
     * Updates an existing friendly building to complete status.
     * Used by ReplayValidationHarness when a building finishes construction in the replay ground truth.
     */
    public void markReplayBuildingComplete(String tag) {
        BuildingType completedType = friendly.buildings().stream()
            .filter(b -> b.tag().equals(tag)).findFirst()
            .map(Building::type).orElse(null);
        friendly.replaceAllBuildings(b -> b.tag().equals(tag)
            ? new Building(b.tag(), b.type(), b.position(), b.health(), b.maxHealth(), true)
            : b);
        if (completedType != null) {
            friendly.addSupply(SC2Data.supplyBonus(completedType));
        }
        if (playerRaceModel != null && completedType != null) {
            playerRaceModel.onBuildingComplete(friendly, completedType, tag);
            Building completed = friendly.buildings().stream()
                .filter(b -> b.tag().equals(tag)).findFirst().orElse(null);
            if (completed != null) {
                if (playerRaceModel.townHallTypes().contains(completedType)) {
                    registerTownHallWithPatches(tag, completed.position());
                } else if (SC2Data.isGasBuilding(completedType)) {
                    workerSimulation.onGasBuildingCompleted(tag, completed.position());
                }
            }
        }
    }

    public void syncReplayBuilding(Building gtBuilding) {
        boolean wasIncomplete = friendly.buildings().stream()
            .anyMatch(b -> b.tag().equals(gtBuilding.tag()) && !b.isComplete());
        friendly.replaceAllBuildings(b -> b.tag().equals(gtBuilding.tag())
                                          ? new Building(b.tag(), gtBuilding.type(), b.position(),
                                                         b.health(), b.maxHealth(), gtBuilding.isComplete())
                                          : b);
        if (gtBuilding.isComplete()) {
            if (wasIncomplete) {
                friendly.addSupply(SC2Data.supplyBonus(gtBuilding.type()));
                economyTracker.recordBuildSpending(gtBuilding.type(), SC2Data.mineralCost(gtBuilding.type()), SC2Data.gasCost(gtBuilding.type()));
            }
            if (playerRaceModel != null) {
                playerRaceModel.onBuildingComplete(friendly, gtBuilding.type(), gtBuilding.tag());
                if (wasIncomplete) {
                    Building synced = friendly.buildings().stream()
                        .filter(b -> b.tag().equals(gtBuilding.tag())).findFirst().orElse(null);
                    if (synced != null) {
                        if (playerRaceModel.townHallTypes().contains(gtBuilding.type())) {
                            registerTownHallWithPatches(gtBuilding.tag(), synced.position());
                        } else if (SC2Data.isGasBuilding(gtBuilding.type())) {
                            workerSimulation.onGasBuildingCompleted(gtBuilding.tag(), synced.position());
                        }
                    }
                }
            }
        }
    }

    public TechSpendingBreakdown techSpendingBreakdown() {
        var bd = economyTracker.techSpendingBreakdown();
        return new TechSpendingBreakdown(bd.buildSpending(), bd.morphSpending(),
                                         bd.destroySubtractions(), bd.researchMinerals(), bd.researchVespene());
    }

    public record TechSpendingBreakdown(
            Map<BuildingType, int[]> buildSpending,
            Map<BuildingType, int[]> morphSpending,
            Map<BuildingType, int[]> destroySubtractions,
            int researchMinerals, int researchVespene) {
    }

    public static boolean isEconomyBuilding(BuildingType type) {
        return EconomyTracker.isEconomyBuilding(type);
    }


    public void spawnUnit(int owner, UnitType type, Point2d position) {
        String tag = nextTagString();
        int hp = SC2Data.maxHealth(type);
        int shields = SC2Data.maxShields(type);
        PlayerState state = (owner == 1) ? friendly : enemy;
        PhysicsState physics = (owner == 1) ? friendlyPhysics : enemyPhysics;
        state.addUnit(new Unit(tag, type, position, hp, hp, shields, shields, 0, 0));
        physics.unitTargets.put(tag, position);
        if (owner == 1 && playerRaceModel != null && type == playerRaceModel.workerType()) {
            workerSimulation.onWorkerProduced(tag, position);
        }
    }

    public void setMinerals(int amount) {
        friendly.setMinerals(amount);
    }

    public static void setGasDepositLockLoops(double loops) {
        WorkerSimulation.GAS_DEPOSIT_LOCK_LOOPS = loops;
    }

    public static void setGasApproachDockingLoops(double loops) {
        SimulatedWorker.setGasApproachDockingLoops(loops);
    }

    public static void setGasDepositCongestionPerWorker(double loops) {
        WorkerSimulation.GAS_DEPOSIT_CONGESTION_PER_WORKER = loops;
    }


}
