# Worker Contention Steering Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Focal issue:** #769 — Flow-field worker pathfinding for contention-dependent walk distance
**Issue group:** #769

**Goal:** Replace the wrong-mechanism lateral dodge and dead-code empirical detour with per-loop steering forces that produce SC2-accurate walk distance extensions on the mineral worker approach leg.

**Architecture:** Per-loop steering forces deflect approaching mineral workers around occupied patches. Saturation-aware K (via empiricalShape piecewise function) reproduces the nonlinear SC2 profiler curve. A* pre-routing via active-miner obstacles is retained for global path planning. Hard-collision clamp prevents worker overlap.

**Tech Stack:** Java 21, Quarkus, plain JUnit (no @QuarkusTest for physics tests)

## Global Constraints

- `WorkerPhysicsConfig` and `WorkerPhysicsConfigProducer` CDI defaults must match DEFAULT_ constants atomically (protocol PP-20261116-5f16ed)
- Worker redistribution must call `rebalanceGasWorkers()` afterwards (protocol PP-20261116-8ee9df)
- No `@QuarkusTest` for tests that can be plain JUnit
- All arithmetic in `double` — no integer truncation in the income path
- SC2 baselines require debug-kill enemies at game start

---

## Batch 1: Steering core — add applyApproachSteering alongside existing collision model

### Task 1: Add steering constants to WorkerPhysicsConfig and WorkerPhysicsConfigProducer

**Files:**
- Modify: `quarkmind-sc2/src/main/java/io/quarkmind/sc2/emulated/WorkerPhysicsConfig.java`
- Modify: `quarkmind-sc2/src/main/java/io/quarkmind/sc2/emulated/WorkerPhysicsConfigProducer.java`
- Modify: `quarkmind-sc2/src/main/java/io/quarkmind/sc2/emulated/SimulatedWorker.java`
- Modify: `quarkmind-sc2/src/main/java/io/quarkmind/sc2/emulated/WorkerSimulation.java`

**Interfaces:**
- Produces: `WorkerPhysicsConfig.steeringForceConstant()` (double), `WorkerPhysicsConfig.steeringInteractionRadius()` (double)
- Produces: `WorkerPhysicsConfig.DEFAULT_STEERING_FORCE_CONSTANT` = 0.15 (initial guess, to be calibrated)
- Produces: `WorkerPhysicsConfig.DEFAULT_STEERING_INTERACTION_RADIUS` = 2.0
- Produces: `SimulatedWorker.STEERING_FORCE_CONSTANT` and `SimulatedWorker.STEERING_INTERACTION_RADIUS` static fields
- Produces: `WorkerSimulation.empiricalShape(double workersPerPatch)` — renamed from `approachWalkExtension()`

- [ ] **Step 1: Add record fields and defaults to WorkerPhysicsConfig**

Add two new fields to the record and matching DEFAULT_ constants:

```java
// Add to record parameters (after gasInteractionRadius):
double steeringForceConstant,
double steeringInteractionRadius

// Add DEFAULT_ constants:
public static final double DEFAULT_STEERING_FORCE_CONSTANT      = 0.15;
public static final double DEFAULT_STEERING_INTERACTION_RADIUS   = 2.0;
```

Update all constructors and `defaults()` to include the new fields with their defaults.

- [ ] **Step 2: Add CDI properties to WorkerPhysicsConfigProducer**

```java
@ConfigProperty(name = "starcraft.worker.steering-force-constant",
                defaultValue = "0.15")
double steeringForceConstant;

@ConfigProperty(name = "starcraft.worker.steering-interaction-radius",
                defaultValue = "2.0")
double steeringInteractionRadius;
```

Pass them to the `WorkerPhysicsConfig` constructor in `produce()`.

- [ ] **Step 3: Add static fields to SimulatedWorker**

In `SimulatedWorker`, add:

```java
static double STEERING_FORCE_CONSTANT    = WorkerPhysicsConfig.DEFAULT_STEERING_FORCE_CONSTANT;
static double STEERING_INTERACTION_RADIUS = WorkerPhysicsConfig.DEFAULT_STEERING_INTERACTION_RADIUS;
```

Update `configure(WorkerPhysicsConfig)` to wire them from the config record.

- [ ] **Step 4: Rename approachWalkExtension to empiricalShape in WorkerSimulation**

Rename the existing method (WorkerSimulation.java line 212):

```java
static double empiricalShape(double workersPerPatch) {
    if (workersPerPatch <= 1.0) return 0;
    if (workersPerPatch <= 1.5) return 0.06 * (workersPerPatch - 1.0) / 0.5;
    if (workersPerPatch <= 2.0) return 0.06 + (0.56 - 0.06) * (workersPerPatch - 1.5) / 0.5;
    if (workersPerPatch <= 3.0) return 0.56 + (1.51 - 0.56) * (workersPerPatch - 2.0) / 1.0;
    return 1.51;
}
```

Update the one caller in `insertApproachDetour()` to use the new name. (This method will be removed later but keep it compiling for now.)

- [ ] **Step 5: Run existing tests to verify no regression**

Run: `mvn test -pl quarkmind-sc2 -Dtest=WorkerSimulationTest -q`
Expected: All existing tests pass

- [ ] **Step 6: Commit**

```
wip: add steering constants to WorkerPhysicsConfig

Refs #769
```

### Task 2: Implement applyApproachSteering() with TDD

**Files:**
- Modify: `quarkmind-sc2/src/main/java/io/quarkmind/sc2/emulated/WorkerSimulation.java`
- Modify: `quarkmind-sc2/src/test/java/io/quarkmind/sc2/emulated/WorkerSimulationTest.java`

**Interfaces:**
- Consumes: `SimulatedWorker.STEERING_FORCE_CONSTANT`, `SimulatedWorker.STEERING_INTERACTION_RADIUS`, `WorkerSimulation.empiricalShape()`
- Produces: `WorkerSimulation.applyApproachSteering()` — package-private, called from tick loop

- [ ] **Step 1: Write failing test — steering produces no deflection at 1 w/p**

In `WorkerSimulationTest`, add a test that creates an 8-worker, 8-patch setup (1 w/p). Run 100 ticks. Measure average walk-to-patch distance using `WorkerPhaseListener`. Assert distance equals baseline (no repulsion sources when each patch has exactly 1 worker, so no one is waiting or mining while another approaches).

```java
@Test
void steeringProducesNoDeflectionAtOneWorkerPerPatch() {
    // Setup: 8 workers, 8 patches, 1 w/p
    // Run 100 ticks, measure walk-to-patch via WorkerPhaseListener
    // Assert: walk distance within 2% of no-steering baseline
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -pl quarkmind-sc2 -Dtest=WorkerSimulationTest#steeringProducesNoDeflectionAtOneWorkerPerPatch -q`
Expected: FAIL — `applyApproachSteering()` does not exist

- [ ] **Step 3: Implement applyApproachSteering()**

Add the method to `WorkerSimulation`. Key implementation details:

```java
private void applyApproachSteering() {
    // 1. Collect approaching workers: task == MINING_MINERALS, !isAtFinalTarget(), no gas slot
    // 2. Collect repulsion sources: in miners list OR waitingSinceLoop > 0
    // 3. De-duplicate sources within 0.5u (per-patch cap)
    // 4. Snapshot positions of all approaching workers
    // 5. For each approaching worker:
    //    a. Compute w/p for this worker's base
    //    b. K_eff = STEERING_FORCE_CONSTANT * empiricalShape(w/p)
    //    c. Scan sources within STEERING_INTERACTION_RADIUS
    //    d. Sum repulsion vectors (linear decay: K_eff * (R-d)/R)
    //    e. Project onto perpendicular of heading (toward waypoint or target)
    //    f. Store lateral displacement
    // 6. Batch-write: apply all displacements from snapshots
    // 7. For each displaced worker: if cumulative deflection from planned
    //    A* path exceeds 0.5u, call setTargetWithPath() to recompute path
    //    from current (deflected) position — keeps planner and steering in sync
    // 8. Hard-collision clamp: enforce COLLISION_RADIUS minimum separation
}
```

Call it from tick loop at line 553, alongside `resolveAllMineralCollisions()` (both active during migration).

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn test -pl quarkmind-sc2 -Dtest=WorkerSimulationTest#steeringProducesNoDeflectionAtOneWorkerPerPatch -q`
Expected: PASS — at 1 w/p, empiricalShape returns 0, so K_eff = 0 and no deflection occurs

- [ ] **Step 5: Write failing test — steering extends approach at 2 w/p**

```java
@Test
void steeringExtendsApproachAtTwoWorkersPerPatch() {
    // Setup: 16 workers, 8 patches, 2 w/p
    // Run 100 ticks, measure walk-to-patch via WorkerPhaseListener
    // Assert: walk-to-patch > baseline (8w) by at least 5%
}
```

- [ ] **Step 6: Run test to verify it fails**

Run: `mvn test -pl quarkmind-sc2 -Dtest=WorkerSimulationTest#steeringExtendsApproachAtTwoWorkersPerPatch -q`
Expected: FAIL — steering at 2 w/p should produce nonzero deflection but may need K_base tuning

- [ ] **Step 7: Tune K_base until 2 w/p test passes**

Adjust `DEFAULT_STEERING_FORCE_CONSTANT` until walk-to-patch at 16w increases by roughly the SC2 profiler's +0.56u (±10% = +0.50u to +0.62u). This is iterative — run the test, check the measured distance, adjust K_base.

- [ ] **Step 8: Run test to verify it passes**

Run: `mvn test -pl quarkmind-sc2 -Dtest=WorkerSimulationTest#steeringExtendsApproachAtTwoWorkersPerPatch -q`
Expected: PASS

- [ ] **Step 9: Write test — steering does not extend return leg**

```java
@Test
void steeringDoesNotExtendReturnLeg() {
    // Setup: 16 workers, 8 patches, 2 w/p
    // Run 100 ticks, measure walk-to-base via WorkerPhaseListener
    // Assert: walk-to-base within 5% of 8w baseline
}
```

- [ ] **Step 10: Run test to verify it passes**

Run: `mvn test -pl quarkmind-sc2 -Dtest=WorkerSimulationTest#steeringDoesNotExtendReturnLeg -q`
Expected: PASS — returning workers (task=RETURNING_MINERALS) are not steered

- [ ] **Step 11: Write test — hard collision clamp prevents overlap**

```java
@Test
void hardCollisionPreventsOverlap() {
    // Setup: place two mineral workers at the same position
    // Run 1 tick with steering
    // Assert: distance between workers >= COLLISION_RADIUS (0.75)
}
```

- [ ] **Step 12: Run test to verify it passes**

Run: `mvn test -pl quarkmind-sc2 -Dtest=WorkerSimulationTest#hardCollisionPreventsOverlap -q`
Expected: PASS

- [ ] **Step 13: Run full test suite to verify no regression**

Run: `mvn test -pl quarkmind-sc2 -Dtest=WorkerSimulationTest -q`
Expected: All tests pass (old collision model still active alongside steering)

- [ ] **Step 14: Commit**

```
feat(#769): implement per-loop approach steering with TDD

applyApproachSteering() runs alongside resolveAllMineralCollisions()
during migration. Saturation-aware K via empiricalShape(). Per-patch
source capping. Hard-collision clamp for overlap prevention.

Refs #769
```

## Batch 2: Remove old collision model and calibrate

### Task 3: Remove resolveAllMineralCollisions and dead collision code

**Files:**
- Modify: `quarkmind-sc2/src/main/java/io/quarkmind/sc2/emulated/WorkerSimulation.java`
- Modify: `quarkmind-sc2/src/main/java/io/quarkmind/sc2/emulated/WorkerPhysicsConfig.java`
- Modify: `quarkmind-sc2/src/main/java/io/quarkmind/sc2/emulated/WorkerPhysicsConfigProducer.java`
- Modify: `quarkmind-sc2/src/main/java/io/quarkmind/sc2/emulated/SimulatedWorker.java`
- Modify: `quarkmind-sc2/src/test/java/io/quarkmind/sc2/emulated/WorkerSimulationTest.java`

**Interfaces:**
- Consumes: `WorkerSimulation.applyApproachSteering()` (from Task 2)
- Produces: Clean WorkerSimulation with steering as sole contention mechanism

- [ ] **Step 1: Remove resolveAllMineralCollisions() from WorkerSimulation**

Delete the method body (lines 685-771). Remove the call at line 553 in the tick loop — `applyApproachSteering()` replaces it.

- [ ] **Step 2: Remove insertApproachDetour()**

Delete the method (lines 190-210). Remove the call site at line 149 (`if (approachWalk && APPROACH_WALK_EXTENSION)`). Remove the `APPROACH_WALK_EXTENSION` flag (line 25).

- [ ] **Step 3: Remove dead collision fields from WorkerSimulation**

Delete:
- `LOW_SATURATION_DODGE_SCALE` (line 19)
- `HIGH_SATURATION_DODGE_SCALE` (line 21)
- `COLLISION_ENABLED` (line 22)
- Remove their assignments in `resetToDefaults()` (line 100)

- [ ] **Step 4: Remove lowSaturationDodgeScale from WorkerPhysicsConfig**

Remove the `lowSaturationDodgeScale` field from the record, its DEFAULT_ constant, and all constructor references. Update `defaults()`.

- [ ] **Step 5: Remove lowSaturationDodgeScale from WorkerPhysicsConfigProducer**

Remove the `@ConfigProperty` for `starcraft.worker.low-saturation-dodge-scale` and its use in `produce()`.

- [ ] **Step 6: Remove COLLISION_SPEED_FACTOR wiring from SimulatedWorker.configure()**

The field stays (it's used by the hard-collision clamp indirectly) but it was already 1.0 and unused. Remove the assignment from `configure()` if it's there.

- [ ] **Step 7: Update tests that reference removed code**

Search `WorkerSimulationTest` for any tests that directly test `resolveAllMineralCollisions`, `COLLISION_ENABLED`, or `LOW_SATURATION_DODGE_SCALE`. Remove or rewrite them to test the steering model instead.

- [ ] **Step 8: Run full test suite**

Run: `mvn test -pl quarkmind-sc2 -q`
Expected: All tests pass. Some economy numbers may shift — the collision model was active and affected walk distances.

- [ ] **Step 9: Commit**

```
feat(#769): remove lateral dodge collision model, steering is sole contention mechanism

Removes resolveAllMineralCollisions(), insertApproachDetour(),
LOW_SATURATION_DODGE_SCALE, HIGH_SATURATION_DODGE_SCALE,
COLLISION_ENABLED, APPROACH_WALK_EXTENSION.

Retains markActiveMinersAsObstacles() for A* pre-routing and
empiricalShape() as K shape template.

Refs #769
```

### Task 4: Record SC2 baselines and calibrate K_base

**Files:**
- Create: `quarkmind-sc2/src/test/resources/playbooks/cal-mineral-baseline-16w.playbook`
- Create: `quarkmind-sc2/src/test/resources/playbooks/cal-mineral-baseline-24w.playbook`
- Create: `quarkmind-sc2/src/test/resources/playbooks/cal-mineral-baseline-36w.playbook`
- Modify: `quarkmind-sc2/src/test/java/io/quarkmind/sc2/playbook/SC2PlaybookCalibrationTest.java`
- Modify: `quarkmind-sc2/src/test/java/io/quarkmind/sc2/emulated/WorkerSimulationTest.java`
- Modify: `quarkmind-sc2/src/main/java/io/quarkmind/sc2/emulated/WorkerPhysicsConfig.java`
- Modify: `quarkmind-sc2/src/main/java/io/quarkmind/sc2/emulated/WorkerPhysicsConfigProducer.java`

**Interfaces:**
- Consumes: `PlaybookSC2RecorderTest` (existing), `SC2DeliveryHandler` (existing)
- Produces: SC2 baseline JSON files for 16w/24w/36w, calibrated `DEFAULT_STEERING_FORCE_CONSTANT`

- [ ] **Step 1: Create 16w/24w/36w economy-only playbooks**

Model after existing `cal-mineral-baseline-12w.playbook`. Each playbook:
- Starts with 12 workers (standard)
- Trains workers to target count (16, 24, 36)
- Waits for economy to stabilize (~50 ticks after last worker trained)
- Uses `debug_kill_all_enemy` action at game start
- Asserts mineral count at a late checkpoint

- [ ] **Step 2: Record SC2 baselines (requires real SC2)**

Run: `mvn test -pl quarkmind-sc2 -Dtest=PlaybookSC2RecorderTest -Dquarkus.profile=sc2`

This records per-tick worker positions and mineral deliveries to `src/test/resources/calibration/` for each playbook.

- [ ] **Step 3: Add playbook calibration tests for new saturations**

Add test methods in `SC2PlaybookCalibrationTest` for the 16w, 24w, and 36w playbooks. Each runs the playbook against `EmulatedGame` and asserts unit/building counts at checkpoints.

- [ ] **Step 4: Run DualRunCalibrationTest to establish pre-calibration baselines**

Run: `mvn test -pl quarkmind-sc2 -Dtest=DualRunCalibrationTest -q`

Record the per-saturation walk-to-patch distances and economy deltas. These are the baseline numbers before K_base tuning.

- [ ] **Step 5: Calibrate K_base against SC2 walk distances**

Iteratively adjust `DEFAULT_STEERING_FORCE_CONSTANT` until walk-to-patch distances at 2.0, 3.0, and 4.5 w/p are within ±10% of SC2 profiler data. The empiricalShape function handles the nonlinear curve shape — K_base only controls overall magnitude.

Update `DEFAULT_STEERING_FORCE_CONSTANT` in `WorkerPhysicsConfig` and the matching CDI default in `WorkerPhysicsConfigProducer`.

- [ ] **Step 6: Verify 8w/12w economy totals haven't regressed**

Run: `mvn test -pl quarkmind-sc2 -Dtest=DualRunCalibrationTest -q`

8w and 12w must still pass their existing economy assertions. At 1 w/p, empiricalShape returns 0 so steering is a no-op. At 1.5 w/p, the deflection should be minimal (+0.06u).

- [ ] **Step 7: Commit**

```
feat(#769): add high-saturation playbooks and calibrate K_base

New playbooks: 16w, 24w, 36w economy-only with debug-kill.
K_base calibrated to <value> — walk-to-patch within ±10% of SC2
at all measured saturations.

Refs #769
```

## Batch 3: Documentation and final verification

### Task 5: Update sc2-physics-constants.md and run report suite

**Files:**
- Modify: `docs/sc2-physics-constants.md`
- Modify: `quarkmind-sc2/src/test/java/io/quarkmind/sc2/emulated/WorkerSimulationTest.java`

**Interfaces:**
- Consumes: Calibrated K_base and R values from Task 4

- [ ] **Step 1: Update sc2-physics-constants.md §3 collision model section**

Replace the collision model paragraphs with steering model documentation:
- New constants: K_base (value, unit, source: calibrated from SC2 profiler, confidence: Calibrated), R (value, unit, source: spec design, confidence: Calibrated)
- Mechanism description: per-loop steering with saturation-aware K via empiricalShape
- Updated per-phase cycle decomposition noting steering replaces collision
- Remove references to `LOW_SATURATION_DODGE_SCALE`, `COLLISION_ENABLED`
- Note the return-leg known gap (~11% at 4.5 w/p)

- [ ] **Step 2: Add walk-distance validation test at 3 w/p**

```java
@Test
void steeringExtendsApproachAtThreeWorkersPerPatch() {
    // Setup: 24 workers, 8 patches, 3 w/p
    // Run 100 ticks, measure walk-to-patch via WorkerPhaseListener
    // Assert: walk-to-patch within ±10% of SC2 profiler 4.43u
}
```

- [ ] **Step 3: Run test to verify it passes**

Run: `mvn test -pl quarkmind-sc2 -Dtest=WorkerSimulationTest#steeringExtendsApproachAtThreeWorkersPerPatch -q`
Expected: PASS

- [ ] **Step 4: Run full test suite**

Run: `mvn test -pl quarkmind-sc2 -q`
Expected: All tests pass

- [ ] **Step 5: Run benchmark to verify no throughput regression**

Run: `mvn test -pl quarkmind-sc2 -Pbenchmark -Dtest=EmulatedGameBenchmarkTest`
Expected: Tick throughput within 10% of pre-steering baseline

- [ ] **Step 6: Commit**

```
docs(#769): update sc2-physics-constants with steering model, add 3 w/p validation

Refs #769
```

## References

- [2026-11-29-worker-contention-steering-design.md](../specs/issue-769-flow-field-worker-pathfinding/2026-11-29-worker-contention-steering-design.md) — design spec
- WorkerSimulation.java — current collision model (lines 685-771), empiricalShape (lines 212-218)
- WorkerPhysicsConfig.java — physics constants record
- WorkerPhysicsConfigProducer.java — CDI wiring
- SimulatedWorker.java — static physics fields
- Protocol PP-20261116-5f16ed — CDI defaults must match DEFAULT_ constants
- #769 — focal issue
- #772 — SC2 profiler contention walk extension data
- #768 — SC2 velocity profiler
