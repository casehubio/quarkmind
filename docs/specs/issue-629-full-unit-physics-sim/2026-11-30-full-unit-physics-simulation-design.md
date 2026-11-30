# Full Unit Physics Simulation — Design Spec

**Issue:** #629 (child of #617 Foundational tick-alignment audit)
**Branch:** `issue-629-full-unit-physics-sim`
**Scale:** L / Complexity: High

## Problem

The EmulatedGame has two completely separate movement systems:

1. **Workers** — per-loop (22×/tick), kinematic acceleration model, flow-field steering, pairwise collision, state machine in `WorkerSimulation`/`SimulatedWorker`
2. **Army** — per-tick (1×/tick), constant speed (`unitSpeed = 0.5`), A* waypoints via `MovementStrategy`, wall-only collision via `enforceWall()`, no unit-unit interaction

SC2 has one per-loop physics simulation for ALL units — movement, collision, acceleration, pathfinding. The EM's split means army movement is wrong (no acceleration, wrong speed, no collision), worker-army interactions don't exist (Marines walk through mineral lines), and building collision is a wall-only backstop rather than proper pushback.

## Solution

Extract a unified `PhysicsEngine` that owns per-loop movement, acceleration, and collision for all entity types. `WorkerSimulation` becomes a pure state machine. Army units gain kinematic movement matching workers. All entities participate in the same collision space.

## Architecture

### PhysicsBody interface

The engine operates on a single abstraction — `PhysicsBody`:

```java
public interface PhysicsBody {
    String tag();
    Point2d position();
    void setPosition(Point2d position);
    double collisionRadius();
    double maxSpeed();
    double acceleration();
    double deceleration();
    boolean isStatic();
    double arrivalThreshold();

    // Kinematic state
    double currentSpeed();
    void setCurrentSpeed(double speed);
    Point2d target();
    void setTarget(Point2d target);
    Deque<Point2d> waypoints();
    void setWaypoints(Deque<Point2d> waypoints);
}
```

**Ownership boundaries (D12):**
- **Engine-owned:** `position` — engine writes during movement and collision resolution. Callbacks may apply bounded displacement (≤ 0.5 tiles) between movement and collision for consumer-specific physics (e.g. approach steering). Displacement is applied via `setPosition()` and must not exceed the bound — the engine does not enforce this programmatically, it is a contract on callback implementors
- **Consumer-owned:** `target`, `waypoints` — callbacks write to redirect movement; engine reads next loop for direction
- **Shared:** `currentSpeed` — engine writes during kinematic movement; callbacks can reset to 0 on waypoint transitions

Three implementations:

| Type | Implementation | Mutation model |
|------|---------------|----------------|
| Workers | `SimulatedWorker implements PhysicsBody` | Native — already mutable. Existing fields (`position`, `currentSpeed`, `targetPosition`, `waypoints`) map directly. |
| Army | `PhysicsUnit implements PhysicsBody` | Adapter — wraps mutable physics state, persists across ticks. At tick end, caller reconstructs `Unit` record from adapter's position. |
| Buildings | `StaticBody implements PhysicsBody` | Static — `isStatic()` returns true, `setPosition()` is a no-op, speed/acceleration return 0. Collision target only. |

**PhysicsUnit lifecycle:** `PhysicsUnit` instances **persist across ticks** to maintain `currentSpeed` and other kinematic state. Without persistence, units would re-accelerate from rest every tick — a Marine (maxSpeed 3.15, acceleration 4.9) needs ~14 loops to reach max speed, losing ~1.0 tile per tick vs maintaining speed. Over many ticks, army units would move at ~65% of their correct speed.

- **Storage:** `Map<String, PhysicsUnit>` in `EmulatedGame`, keyed by unit tag
- **Created:** when a unit enters the game — `handleTrain()` completion, `spawnUnit()`, `handleBuildingBorn()` for unit-producing buildings, enemy wave spawning
- **Destroyed:** when a unit dies — `handleUnitDied()`, `handleBuildingDied()`
- **State scope:** `PhysicsUnit` holds ONLY physics state: `position`, `currentSpeed`, `target` (current waypoint), `destination` (final movement target), `waypoints`, `collisionRadius`, `maxSpeed`, `acceleration`, `deceleration`, `arrivalThreshold`. Health, shields, weapon cooldowns remain on the `Unit` record.
- **Writeback:** At tick end (step 3), `Unit` records are reconstructed from `PhysicsUnit` position + existing `Unit` health/shields: `new Unit(tag, type, physicsUnit.position(), existingUnit.health(), ...)`.
- **Destination vs target:** `PhysicsBody.target()` is the **current movement target** — the immediate point the engine moves toward. After `setWaypoints()`, `target()` is the first waypoint (via `waypoints.poll()`, matching `SimulatedWorker.setWaypoints()` at line 136-140). `PhysicsUnit.destination()` is the **final destination** — where the game logic ordered the unit to go. These differ whenever the unit has A* waypoints. The engine reads `target()` for movement direction; the army callback reads `destination()` for A* re-planning (to compare against `lastTargets` and determine if path recomputation is needed).
- **Target updates:** `EmulatedGame.setTarget()` (line 474-479) writes to `physicsUnit.setDestination()`. This replaces `PhysicsState.unitTargets` for army units. The army callback reads `physicsUnit.destination()` for waypoint computation, NOT `PhysicsBody.target()` (which is the current waypoint).

**Non-physics mutation sync rules:** Any code that modifies a `Unit` record outside the physics step must keep the corresponding `PhysicsUnit` consistent. The spec enumerates the mutation sites:

1. **Blink** (`executeBlink()`, line 1038-1050): Teleports the unit to `dest`. Must also call `physicsUnit.setPosition(dest)` and `physicsUnit.setDestination(dest)`. Without the position sync, next-tick writeback silently reverts the blink. Without the destination sync, the pathfinding callback re-routes the unit back to its pre-blink position.

2. **Morph with tag change** (`handleMorph()`, non-tracker-driven, line 1437-1438): Removes the old unit (`source.tag()`) and adds a new unit with a fresh tag. Must also: remove the old `PhysicsUnit` (keyed by `source.tag()`), create a new `PhysicsUnit` (keyed by the new tag) inheriting `position` and `currentSpeed` from the old entry. Without this, the old PhysicsUnit leaks as a stale entry and the new unit has no physics state.

3. **Type change / mode switch** (`handleMorph()` mode switch, line 1392; tracker-driven morph, line 1443-1448): Changes the unit's type while preserving the tag. Must also update `PhysicsUnit` speed/acceleration/collisionRadius to match the new type's values from `SC2Data`. Without this, a Siege Tank (speed 2.25) switching to Siege Mode (speed 0) continues moving because PhysicsUnit returns stale speed values. Update via: `physicsUnit.updateType(newType)` which refreshes `maxSpeed`, `acceleration`, `deceleration`, `collisionRadius` from `SC2Data`.

4. **General rule:** Any `new Unit(tag, type, position, ...)` construction where `position` differs from the existing Unit's position must sync to `PhysicsUnit.setPosition()`. The exhaustive list of non-physics position mutations is: `executeBlink()`. All other `new Unit(...)` constructions preserve the existing position or occur at creation time (handled by PhysicsUnit creation).

### PhysicsEngine

```java
public class PhysicsEngine {
    private final CollisionGrid collisionGrid;
    private final TerrainGrid terrainGrid;
    private final int collisionIterations; // 2-3

    public void stepAllLoops(
            List<PhysicsBody> bodies,
            int loopsPerTick,
            double tickStartLoop,
            LoopCallback callback) {
        for (int loop = 0; loop < loopsPerTick; loop++) {
            collisionGrid.rebuild(bodies);
            moveAll(bodies);
            callback.afterMove(tickStartLoop + loop);
            resolveCollisions(bodies, collisionIterations);
            enforceTerrainBounds(bodies);
        }
    }
}
```

**Per-loop step:**
1. **Move** — for each non-static body with a target: apply kinematic movement — accelerate toward `maxSpeed()`, advance position along direction to target, decelerate when within stopping distance. Consume waypoints on arrival (distance < `body.arrivalThreshold()`). This is the same model as `SimulatedWorker.moveOneLoop()`.
2. **Callback (pre-collision)** — fire `LoopCallback.afterMove()` — consumers check arrivals, update targets, and apply worker approach steering (lateral displacement). Steering runs here because it must precede collision resolution, matching the current code order where `applyApproachSteering()` runs before the hard collision clamp.
3. **Resolve collisions** — via `CollisionGrid` (see below). Proportional pushback for all overlapping pairs.
4. **Enforce terrain bounds** — reject positions inside WALL tiles or building footprints (replaces `enforceWall()`).

### LoopCallback

```java
public interface LoopCallback {
    void afterMove(double currentLoop);
}
```

The `currentLoop` parameter is an absolute loop number (e.g. `tickStartLoop + loop`), matching the existing `stepOneMineralLoop(SimulatedWorker w, double currentLoop)` signature. Worker phase timing (`phaseEndLoop`, `waitingSinceLoop`, `walkStartLoop`, `geyserWaitStartLoop`) all operate on absolute loop numbers.

WorkerSimulation implements the callback to run its state machine — the same logic currently in `stepOneMineralLoop()`, `stepOneGasLoop()`, and `stepOneMuleLoop()` but without inline `moveOneLoop()` calls. The micro-state pump pattern (while loop consuming non-movement transitions within a single loop) is preserved:

```
// Pseudo-code for worker callback:
afterMove(currentLoop):
    shuffle(mineralWorkers, rng)      ← preserves current per-loop shuffle (WorkerSimulation.java:516)
    for each mineral worker:
        while (!loopConsumed):
            check arrival → start mining/depositing (no movement, loop not consumed)
            check mining complete → set return target (no movement, loop not consumed)
            check deposit → add cargo, set next target (no movement, loop not consumed)
            if none of above → loopConsumed = true (movement already happened in engine)
    for each mule:
        stepOneMuleLoop(mule, currentLoop) — same pattern, without inline moveOneLoop()
    shuffle(gasWorkers, rng)           ← preserves current per-loop shuffle (WorkerSimulation.java:525)
    for each gas worker:
        stepOneGasLoop(gasWorker, currentLoop) — same pattern, without inline moveOneLoop()
    applyApproachSteering()            ← lateral displacement ONLY (hard-collision clamp removed in Phase 3)
```

The per-loop shuffle determines worker processing order, which affects arrival priority at mineral patches and thereby mining assignment. The same `Random` instance and seed (`Random(42)`, settable via `setSeed()`) ensures deterministic replay. Without this shuffle, workers would process in a fixed order, breaking calibration baselines.

All `SimulatedWorker` instances participate in the physics body list regardless of task (mineral, gas, MULE). Gas workers in `HARVESTING_GAS` and `RETURNING_GAS` states use the same kinematic movement as mineral workers. MULEs (stored in the separate `mules` map) are `SimulatedWorker` instances with the same physics model. When `SimulatedWorker implements PhysicsBody`, all workers are automatically included in `allBodies`.

Army movement controller implements a simpler callback — primarily waypoint management and arrival detection for attack/patrol orders.

### CollisionGrid — spatial partitioning (D3)

Uniform-grid spatial hashing for O(N) amortized collision detection:

```java
class CollisionGrid {
    private final double cellSize; // CONSTRAINT: must be >= largest collision diameter across all entity types
    private final Map<Long, List<PhysicsBody>> cells;

    void rebuild(List<PhysicsBody> bodies);
    List<Pair<PhysicsBody, PhysicsBody>> findOverlappingPairs();
}
```

Cell key is `((long)(int)(x / cellSize)) << 32 | ((long)(int)(y / cellSize) & 0xFFFFFFFFL)` — the explicit `long` cast prevents the Java `int << 32` no-op (shift amount is masked by 0x1F), and the `& 0xFFFFFFFFL` mask prevents sign extension for negative y coordinates. Each body is inserted into all cells its bounding circle touches (at most 4 cells, guaranteed when `cellSize >= largest collision diameter` — currently 2.0 for Ultralisk). Overlapping pairs are found by checking within each cell — no cross-cell comparisons needed because cell size >= largest collision diameter. **If a future unit type has collision diameter > cellSize, cellSize must increase** — the `CollisionGrid` constructor should assert `cellSize >= 2 * maxCollisionRadius`.

**Pair deduplication:** Bodies present in multiple cells can produce the same pair `(A, B)` from multiple cells. Pairs are deduplicated via a `LongOpenHashSet` keyed on `((long) min(idA, idB)) << 32 | max(idA, idB)`, where `idA`/`idB` are creation-order indices assigned when a body is added to the engine. Only the first occurrence of each pair is emitted.

**Deterministic ordering:** Pairs are processed in creation-time order: sorted by `(min(id), max(id))`. This ensures deterministic collision resolution across JVM runs — `HashMap` iteration order is not stable. The `cells` map uses a flat array indexed by cell key (mod table size) rather than `HashMap` for both performance and determinism.

### Collision resolution (D8)

The collision model preserves the existing two-step worker physics:

**Step 1 — Approach steering (in callback, before collision resolution):** Lateral displacement perpendicular to heading for workers approaching mineral patches. This runs inside the `WorkerSimulation` callback during `afterMove()`, not inside `PhysicsEngine`, because it requires worker-specific state (`task == MINING_MINERALS`, `assignedPatch`). The engine is type-agnostic — it doesn't know which bodies are workers. The callback applies steering displacement via `setPosition()`. Capped at 0.5 tiles. **Only the lateral displacement component is preserved** — the hard-collision clamp currently at the end of `applyApproachSteering()` (lines 762-775) is removed in Phase 3 because it is superseded by the engine's proportional pushback (Step 2) which handles ALL body pairs including worker-worker.

**Step 2 — Proportional pushback (in engine, all entities):** After the callback, `PhysicsEngine.resolveCollisions()` runs for all overlapping pairs from `CollisionGrid.findOverlappingPairs()`. Each pair is pushed apart by half the overlap distance along the collision axis. Iterated 2-3 times per loop. Pairs processed in deterministic creation-time order (matching SC2). Static bodies (buildings) don't move — the full overlap pushback applies to the mobile entity.

**Dual-layer building collision model:** Buildings participate in collision through two complementary layers:

1. **Soft outer layer — `StaticBody` proportional pushback (step 3):** The `StaticBody` collision radius is set to the building footprint's circumradius (e.g. for a 5×5 Nexus at half-extent 2.5: circumradius = √(2.5² + 2.5²) ≈ 3.54). This provides smooth proportional pushback as units approach. Pushback always pushes away from the building center — the direction vector is `mobile.position - building.position`.
2. **Hard inner backstop — `enforceTerrainBounds()` (step 4):** Buildings are registered as rectangular obstacles on `TerrainGrid` via `registerBuildingObstacle()` (existing #731 infrastructure). `enforceTerrainBounds()` rejects positions inside obstacle cells. This is an inviolable guarantee that units never enter building footprints.

The soft layer should keep units outside the footprint entirely during normal movement — the hard layer fires only as a safety net for edge cases (e.g. a unit spawning inside a footprint, or accumulated floating-point drift). The `StaticBody` circumradius is intentionally larger than the inscribed rectangle, so proportional pushback activates before a unit can reach the footprint cells.

### Per-unit speed and collision data (D4)

Extend `SC2Data` with two new data categories:

```java
// SC2Data additions
static double unitCollisionRadius(UnitType type);  // new
static double unitAcceleration(UnitType type);      // new
static double unitDeceleration(UnitType type);      // new
// unitSpeed(UnitType) already exists (28 entries)
```

Initial values from SC2 game data editor defaults. Workers continue to use `PhysicsConfig.worker()` values — `SC2Data` provides army unit data. D13 calibration may adjust these, but implementations need starting values.

**Initial acceleration/deceleration values** — SC2 data editor defaults at Faster speed (normal × 1.96):

| Unit Type | Acceleration (u/s²) | Deceleration (u/s²) | Source |
|-----------|--------------------|--------------------|--------|
| Probe/SCV/Drone | 4.9 | 4.9 | Measured — #768 per-loop profiler |
| Zealot | 4.9 | 4.9 | SC2 data editor 2.5 × 1.96 |
| Stalker | 4.9 | 4.9 | SC2 data editor 2.5 × 1.96 |
| Marine | 4.9 | 4.9 | SC2 data editor 2.5 × 1.96 |
| Marauder | 4.9 | 4.9 | SC2 data editor 2.5 × 1.96 |
| Zergling | 4.9 | 4.9 | SC2 data editor 2.5 × 1.96 |
| Roach | 4.9 | 4.9 | SC2 data editor 2.5 × 1.96 |
| Colossus | 4.9 | 4.9 | SC2 data editor 2.5 × 1.96 |
| Default | 4.9 | 4.9 | Most ground units share 2.5 normal |

Most SC2 ground units use the same 2.5 u/s² acceleration at normal speed. The × 1.96 Faster-speed scaling (see `sc2-physics-constants.md` §2) gives 4.9 u/s² for all. Per-unit-type methods are still needed because some units (Colossus, possibly air units) may differ once calibrated against replays.

**Initial collision radius values** — SC2 data editor:

| Unit Type | Collision Radius | Source |
|-----------|-----------------|--------|
| Probe/SCV/Drone | 0.375 | SC2 data editor |
| Marine | 0.375 | SC2 data editor |
| Marauder | 0.5625 | SC2 data editor |
| Zealot | 0.5 | SC2 data editor |
| Stalker | 0.625 | SC2 data editor |
| Immortal | 0.75 | SC2 data editor |
| Colossus | 0.875 | SC2 data editor |
| Zergling | 0.375 | SC2 data editor |
| Roach | 0.625 | SC2 data editor |
| Hydralisk | 0.375 | SC2 data editor |
| Ultralisk | 1.0 | SC2 data editor |

Note: `SimulatedWorker.COLLISION_RADIUS` is currently 0.75 (calibrated #634 from PySC2 unit size ~0.75). This is the worker-worker collision radius used by `applyApproachSteering()`, which is different from the SC2 data editor per-unit radius (0.375). The calibrated value accounts for the fact that the EM's collision model is simpler than SC2's — the larger radius compensates for missing collision behaviors. Army units should start with the SC2 data editor values and calibrate from there.

### MovementStrategy evolution (D11)

`MovementStrategy` narrows from movement execution to pathfinding only:

**Current:** `Point2d advance(String tag, Point2d current, Point2d target, double speed)` — computes new position and manages waypoint queues internally.
**New:** `PathfindingMovement` becomes a pure pathfinding service:

```java
public class PathfindingMovement {
    private final TerrainGrid grid;
    private final AStarPathfinder pathfinder;
    private final Map<String, Point2d> lastTargets;

    public PathfindingMovement(TerrainGrid grid) { ... }

    /** Compute waypoints for a unit. Returns null if path unchanged. */
    public Deque<Point2d> computeWaypoints(String unitTag, Point2d from, Point2d to) {
        if (to.equals(lastTargets.get(unitTag))) return null;
        List<Point2d> path = pathfinder.findPath(grid, from, to);
        List<Point2d> smoothed = AStarPathfinder.smoothPath(path, grid);
        lastTargets.put(unitTag, to);
        return new ArrayDeque<>(smoothed);
    }

    public void invalidatePath(String unitTag) { lastTargets.remove(unitTag); }
    public void invalidateAllPaths() { lastTargets.clear(); }
}
```

**Waypoint injection call site:** The army callback computes waypoints when a unit's target changes. This matches the current `PathfindingMovement.advance()` pattern where the target-change check triggers A* re-planning:

```
// In army callback afterMove(currentLoop):
for each PhysicsUnit unit:
    Point2d dest = unit.destination();
    if (dest == null) continue;
    Deque<Point2d> waypoints = pathfinder.computeWaypoints(unit.tag(), unit.position(), dest);
    if (waypoints != null) unit.setWaypoints(waypoints);
    if (unit arrived at final destination) unit.setDestination(null);
```

**`TerrainGrid` reference:** `PathfindingMovement` receives `TerrainGrid` via constructor injection, identical to the current design. It is owned by `EmulatedGame` and shared with `PhysicsEngine` (which also needs `TerrainGrid` for `enforceTerrainBounds()`).

**`DirectMovement` removal:** `DirectMovement` (straight-line interpolation) is removed — it was a compatibility shim for pre-pathfinding tests. In the new design, tests that don't need pathfinding set waypoints directly on `PhysicsUnit` or use a no-op callback. The `MovementStrategy` interface is removed.

`EmulatedGame.unitSpeed` scalar field and `setUnitSpeed()` are removed — each `PhysicsUnit` has its own `maxSpeed()` from `SC2Data.unitSpeed(UnitType)`. `moveFriendlyUnits()` and `moveEnemyUnits()` are replaced by `physicsEngine.stepAllLoops()` in the tick sequence.

### Integration with EmulatedGame.tick()

The tick sequence changes from:

```
1. workerSimulation.tickBuilderReturns()
2. workerSimulation.tick()           ← workers move here (22 loops)
3. apply income
4. moveFriendlyUnits()               ← army moves here (1 step)
5. recompute visibility
6. moveEnemyUnits()                  ← enemy moves here (1 step)
7. resolve combat
...
```

To:

```
1. workerSimulation.tickBuilderReturns()
2. physicsEngine.stepAllLoops(        ← ALL movement here (22 loops)
       allBodies,                     ← workers + friendly army + enemy army + buildings
       LOOPS_PER_TICK,
       tickStartLoop,
       compositeCallback)            ← worker state machine + army waypoints
3. writeback army positions           ← PhysicsUnit → Unit record reconstruction
4. apply income                       ← from worker state machine (ran in callback)
5. recompute visibility
6. resolve combat
...
```

**All mobile units — friendly AND enemy — participate in a single `stepAllLoops()` call.** This is essential for correct physics: friendly and enemy units must collide with each other (matching SC2). The `allBodies` list contains:
- All `SimulatedWorker` instances (mineral workers, gas workers, MULEs) — from `WorkerSimulation`
- All friendly `PhysicsUnit` instances — one per friendly `Unit` from `PlayerState`
- All enemy `PhysicsUnit` instances — one per enemy `Unit` from `PlayerState`
- All `StaticBody` instances — one per friendly and enemy `Building`

The `compositeCallback` chains three sub-callbacks, all firing in sequence after each loop:
1. **WorkerSimulation callback** — mineral/gas state machine, MULE logic, approach steering
2. **Friendly army callback** — waypoint management via `PathfindingMovement`, arrival detection
3. **Enemy army callback** — waypoint management (destination defaults to `EnemyBehavior.NEXUS_POS`), retreat logic

## Migration strategy (D9)

Three phases with calibration gates:

### Phase 1: Army kinematic movement

- Add `PhysicsBody` interface and `PhysicsUnit` adapter
- Create `PhysicsEngine` with kinematic movement (acceleration model from `SimulatedWorker.moveOneLoop()`)
- Create `CollisionGrid` for spatial partitioning
- Add `SC2Data.unitCollisionRadius()`, `unitAcceleration()`, `unitDeceleration()` for army units
- Replace `moveFriendlyUnits()`/`moveEnemyUnits()` with `PhysicsEngine.stepAllLoops()` for army only
- Workers continue using `WorkerSimulation.tick()` unchanged
- **Gate:** All existing `DualRunCalibrationTest` baselines pass (zero worker regression). Army positions validated against SC2 replay ground truth (D13) — P95 position error ≤ 1.0 tile for a-move scenarios.

### Phase 2: Cross-entity collision

- Add building `StaticBody` instances to the physics body list
- Enable army-army and army-building collision via `CollisionGrid`
- Add worker `SimulatedWorker` instances to the physics body list for collision detection (workers still moved by `WorkerSimulation`, but their positions participate in army collision resolution)
- **Gate:** Worker calibration baselines still pass. New baselines added for cross-entity collision effects (army pathfinding around buildings, army-worker interaction).

### Phase 3: Worker movement extraction

- `SimulatedWorker` implements `PhysicsBody`
- WorkerSimulation delegates movement to `PhysicsEngine` via `LoopCallback`
- WorkerSimulation becomes a pure state machine — no `moveOneLoop()` calls
- Remove worker-specific collision code from `WorkerSimulation` (now handled by `PhysicsEngine`):
  - **PRESERVE** lateral displacement steering (lines 663-759 of current `applyApproachSteering()`) — repulsive forces from stationary miners, perpendicular to heading. This requires worker-specific state (`task`, `baseIndex`, `assignedPatch`) and must stay in the callback.
  - **REMOVE** hard-collision clamp (lines 762-775 of current `applyApproachSteering()`) — minimum separation enforcement between approaching workers. This is now handled by the engine's proportional pushback for ALL body pairs including worker-worker. Keeping both would cause double-pushback and systematic over-separation.
- **Gate:** All calibration baselines pass with the unified engine. If new baselines are needed, the previous phase's baselines serve as the regression target.

### Army movement calibration (D13)

Per-tick position comparison against SC2 replay ground truth:

- Extend `DivergenceReport.TickSnapshot` with per-unit position data
- Extract movement orders from SC2 replays via `ReplayCommandExtractor`
- Run emulated army movement with same commands, compare positions at each tick
- Tune acceleration/deceleration per unit type to minimise position error
- Acceptance: P95 position error ≤ 1.0 tile (a-move), ≤ 0.5 tile (direct-move)
- Minimum 5 replay-validated scenarios per race matchup before Phase 1 gate

## Testing strategy

| Level | What | How |
|-------|------|-----|
| Unit | PhysicsEngine.stepAllLoops() with synthetic bodies | Plain JUnit — test kinematic movement, collision resolution, callback invocation |
| Unit | CollisionGrid pair detection | Plain JUnit — verify O(N) pair finding matches brute-force |
| Unit | PhysicsBody implementations | Plain JUnit — SimulatedWorker, PhysicsUnit, StaticBody |
| Calibration | Worker economy regression | DualRunCalibrationTest — all existing baselines must pass at every phase |
| Calibration | Army position accuracy | New test extending ReplayValidationHarness — per-unit position comparison |
| Benchmark | Per-loop throughput | EmulatedGameBenchmarkTest — measure physics tick rate with realistic unit counts |
| Integration | Full tick with unified physics | @QuarkusTest — verify complete tick sequence produces correct game state |

## Performance considerations

- 22 loops/tick × 200 units × 2-3 collision iterations = ~13,000-20,000 collision checks/tick with spatial partitioning (O(N) per loop). Grid rebuild is O(N) per loop — 22 rebuilds × 200 bodies = 4,400 insertions per tick, well within budget
- Current EmulatedGameBenchmarkTest target: > 1000 ticks/second with realistic combat load
- If spatial partitioning isn't sufficient at 400+ units, options: reduce collision iterations (2 → 1), increase cell size (fewer cross-cell checks), or cull distant entities from collision

## Files affected

| File | Change |
|------|--------|
| `PhysicsBody.java` | **New** — interface |
| `PhysicsUnit.java` | **New** — army unit adapter |
| `StaticBody.java` | **New** — building adapter |
| `PhysicsEngine.java` | **New** — unified per-loop physics step |
| `CollisionGrid.java` | **New** — spatial partitioning |
| `LoopCallback.java` | **New** — per-loop consumer callback |
| `SimulatedWorker.java` | **Modified** — implements PhysicsBody, moveOneLoop() extracted (Phase 3) |
| `WorkerSimulation.java` | **Modified** — delegates movement to PhysicsEngine (Phase 3), implements LoopCallback |
| `EmulatedGame.java` | **Modified** — replaces moveFriendlyUnits()/moveEnemyUnits() with PhysicsEngine (Phase 1), integrates workers (Phase 3) |
| `SC2Data.java` | **Modified** — add unitCollisionRadius(), unitAcceleration(), unitDeceleration() |
| `MovementStrategy.java` | **Removed** — interface eliminated; `PathfindingMovement` becomes a concrete service |
| `DirectMovement.java` | **Removed** — straight-line shim no longer needed |
| `PathfindingMovement.java` | **Modified** — becomes a pathfinding service (`computeWaypoints()`) instead of `MovementStrategy` impl |
| `PhysicsConfig.java` | **Modified** — add `Engine` sub-interface (see below) |

### PhysicsConfig.Engine sub-interface

New sub-interface for engine-global physics parameters:

```java
interface Engine {
    @WithDefault("2") int collisionIterations();
    @WithDefault("2.0") double cellSize();
}
```

Accessed via `PhysicsConfig.engine()`. Note: `arrivalThreshold` remains in `PhysicsConfig.Worker` for worker-specific use. Each `PhysicsBody` implementation provides its own `arrivalThreshold()` — `SimulatedWorker` delegates to `PhysicsConfig.worker().arrivalThreshold()`, `PhysicsUnit` uses a per-unit-type value from `SC2Data` (initially the same 0.17u, adjustable via D13 calibration).

## References

- [SimulatedWorker.java] — kinematic movement model (moveOneLoop), collision fields
- [WorkerSimulation.java] — per-loop worker tick, approach steering, collision resolution
- [EmulatedGame.java] — moveFriendlyUnits/moveEnemyUnits, stepToward, enforceWall, tick sequence
- [MovementStrategy.java] — current movement execution interface
- [PathfindingMovement.java] — A* waypoint management
- [PhysicsConfig.java] — worker physics constants (@ConfigMapping)
- [SC2Data.java] — UNIT_SPEEDS (28 entries), unit stats infrastructure
- [Unit.java] — immutable domain record
- [TerrainGrid.java] — terrain walkability, obstacle management
- [DualRunCalibrationTest.java] — calibration safety net
- [ReplayValidationHarness.java] — replay comparison infrastructure
- [issue-572-worker-activity-modelling spec] — worker acceleration model design (4.9 u/s²)
- [issue-707-obstacle-aware-pathfinding spec] — A* obstacle layer design
- [issue-731-army-pathfinding-buildings spec] — building obstacle registration
- [issue-769-flow-field-worker-pathfinding spec] — per-loop steering avoidance design
- [issue-683-extract-physics-constants spec] — PhysicsConfig @ConfigMapping design
- [PP-20261116-5f16ed] — obsolete worker-physics-cdi-defaults protocol (resolved by PhysicsConfig)
- [PP-20260606-506f33] — unit-record-tag-only-comparison protocol
- [PP-20260601-5fa812] — emulated-plugin-seam-visibility protocol
- [PP-20260913-4d73d1] — enum-switch-exhaustive-required protocol

## Appendix: Design Decisions

D-labels referenced throughout this spec trace to design decisions made during the brainstorming session for issue #629. Each decision is summarised here for self-contained readability:

| Label | Decision | Section |
|-------|----------|---------|
| D3 | Uniform-grid spatial hashing for collision detection (over quadtree or sweep-and-prune) | §CollisionGrid |
| D4 | Per-unit-type speed, acceleration, deceleration, and collision radius via `SC2Data` lookups | §Per-unit speed and collision data |
| D8 | Two-step collision model: approach steering (callback) then proportional pushback (engine) | §Collision resolution |
| D9 | Three-phase migration with calibration gates (army → cross-entity → worker extraction) | §Migration strategy |
| D11 | `MovementStrategy` narrowed to pathfinding-only; `PhysicsEngine` owns movement execution | §MovementStrategy evolution |
| D12 | Position owned by engine; target/waypoints owned by consumer; currentSpeed shared | §PhysicsBody interface |
| D13 | Per-unit-type calibration against SC2 replay ground truth for army movement accuracy | §Army movement calibration |
