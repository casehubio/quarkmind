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
- **Engine-owned:** `position` — engine writes after movement+collision; callbacks read for arrival detection, never write
- **Consumer-owned:** `target`, `waypoints` — callbacks write to redirect movement; engine reads next loop for direction
- **Shared:** `currentSpeed` — engine writes during kinematic movement; callbacks can reset to 0 on waypoint transitions

Three implementations:

| Type | Implementation | Mutation model |
|------|---------------|----------------|
| Workers | `SimulatedWorker implements PhysicsBody` | Native — already mutable. Existing fields (`position`, `currentSpeed`, `targetPosition`, `waypoints`) map directly. |
| Army | `PhysicsUnit implements PhysicsBody` | Adapter — wraps mutable physics state. At tick end, caller reconstructs `Unit` record from adapter's position. |
| Buildings | `StaticBody implements PhysicsBody` | Static — `isStatic()` returns true, `setPosition()` is a no-op, speed/acceleration return 0. Collision target only. |

### PhysicsEngine

```java
public class PhysicsEngine {
    private final CollisionGrid collisionGrid;
    private final TerrainGrid terrainGrid;
    private final double arrivalThreshold;
    private final int collisionIterations; // 2-3

    public void stepAllLoops(
            List<PhysicsBody> bodies,
            int loopsPerTick,
            LoopCallback callback) {
        collisionGrid.rebuild(bodies);
        for (int loop = 0; loop < loopsPerTick; loop++) {
            moveAll(bodies);
            callback.afterMove(loop);
            resolveCollisions(bodies, collisionIterations);
            enforceTerrainBounds(bodies);
        }
    }
}
```

**Per-loop step:**
1. **Move** — for each non-static body with a target: apply kinematic movement — accelerate toward `maxSpeed()`, advance position along direction to target, decelerate when within stopping distance. Consume waypoints on arrival (distance < `arrivalThreshold`). This is the same model as `SimulatedWorker.moveOneLoop()`.
2. **Callback (pre-collision)** — fire `LoopCallback.afterMove()` — consumers check arrivals, update targets, and apply worker approach steering (lateral displacement). Steering runs here because it must precede collision resolution, matching the current code order where `applyApproachSteering()` runs before the hard collision clamp.
3. **Resolve collisions** — via `CollisionGrid` (see below). Proportional pushback for all overlapping pairs.
4. **Enforce terrain bounds** — reject positions inside WALL tiles or building footprints (replaces `enforceWall()`).

### LoopCallback

```java
public interface LoopCallback {
    void afterMove(int loopIndex);
}
```

WorkerSimulation implements the callback to run its state machine — the same logic currently in `stepOneMineralLoop()` but without inline `moveOneLoop()` calls. The micro-state pump pattern (while loop consuming non-movement transitions within a single loop) is preserved:

```
// Pseudo-code for worker callback:
afterLoop(loopIndex):
    for each worker:
        while (!loopConsumed):
            check arrival → start mining/depositing (no movement, loop not consumed)
            check mining complete → set return target (no movement, loop not consumed)
            check deposit → add cargo, set next target (no movement, loop not consumed)
            if none of above → loopConsumed = true (movement already happened in engine)
```

Army movement controller implements a simpler callback — primarily waypoint management and arrival detection for attack/patrol orders.

### CollisionGrid — spatial partitioning (D3)

Uniform-grid spatial hashing for O(N) amortized collision detection:

```java
class CollisionGrid {
    private final double cellSize; // = largest collision diameter across all entity types
    private final Map<Long, List<PhysicsBody>> cells;

    void rebuild(List<PhysicsBody> bodies);
    List<Pair<PhysicsBody, PhysicsBody>> findOverlappingPairs();
}
```

Cell key is `(int)(x / cellSize) << 32 | (int)(y / cellSize)`. Each body is inserted into all cells its bounding circle touches (at most 4 cells). Overlapping pairs are found by checking within each cell — no cross-cell comparisons needed because cell size >= largest collision diameter.

### Collision resolution (D8)

The collision model preserves the existing two-step worker physics:

**Step 1 — Approach steering (in callback, before collision resolution):** Lateral displacement perpendicular to heading for workers approaching mineral patches. This runs inside the `WorkerSimulation` callback during `afterMove()`, not inside `PhysicsEngine`, because it requires worker-specific state (`task == MINING_MINERALS`, `assignedPatch`). The engine is type-agnostic — it doesn't know which bodies are workers. The callback applies steering displacement via `setPosition()`. Capped at 0.5 tiles.

**Step 2 — Proportional pushback (in engine, all entities):** After the callback, `PhysicsEngine.resolveCollisions()` runs for all overlapping pairs from `CollisionGrid.findOverlappingPairs()`. Each pair is pushed apart by half the overlap distance along the collision axis. Iterated 2-3 times per loop. Pairs processed in deterministic creation-time order (matching SC2). Static bodies (buildings) don't move — the full overlap pushback applies to the mobile entity.

### Per-unit speed and collision data (D4)

Extend `SC2Data` with two new data categories:

```java
// SC2Data additions
static double unitCollisionRadius(UnitType type);  // new
static double unitAcceleration(UnitType type);      // new
static double unitDeceleration(UnitType type);      // new
// unitSpeed(UnitType) already exists (28 entries)
```

Initial values from SC2 game data files and Liquipedia (empirical calibration via D13 replaces these). Workers continue to use `PhysicsConfig.worker()` values — `SC2Data` provides army unit data.

### MovementStrategy evolution (D11)

`MovementStrategy` narrows from movement execution to pathfinding only:

**Current:** `Point2d advance(String tag, Point2d current, Point2d target, double speed)` — computes new position
**New:** pathfinding-only role — `PathfindingMovement` provides waypoints to `PhysicsUnit.setWaypoints()`. The `advance()` method is no longer called for movement — `PhysicsEngine` handles movement execution.

`EmulatedGame.unitSpeed` scalar field and `setUnitSpeed()` are removed. `moveFriendlyUnits()` and `moveEnemyUnits()` are replaced by `physicsEngine.stepAllLoops()` in the tick sequence.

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
       allBodies,                     ← workers + army + buildings
       LOOPS_PER_TICK,
       compositeCallback)            ← worker state machine + army waypoints
3. writeback army positions           ← PhysicsUnit → Unit record reconstruction
4. apply income                       ← from worker state machine (ran in callback)
5. recompute visibility
6. resolve combat
...
```

The `compositeCallback` chains WorkerSimulation's callback (mineral/gas state machine) and the army movement callback (waypoint management). Both fire in sequence after each loop.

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
- Remove worker-specific collision code from `WorkerSimulation` (now handled by `PhysicsEngine`)
- Preserve approach steering as Pass 1 in collision resolution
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

- 22 loops/tick × 200 units × 2-3 collision iterations = ~13,000-20,000 collision checks/tick with spatial partitioning (O(N) per loop)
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
| `MovementStrategy.java` | **Modified** — narrows to pathfinding-only role |
| `PathfindingMovement.java` | **Modified** — provides waypoints to PhysicsUnit instead of executing movement |
| `PhysicsConfig.java` | **Modified** — add collision iteration count, cell size config |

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
