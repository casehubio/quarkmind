# Handoff — issue-629-full-unit-physics-sim

## Branch state

On `issue-629-full-unit-physics-sim`, rebased on main. Clean working tree. All 3,506 tests pass.

## What this session did

Completed Phases 2 and 3 of the unified physics engine (#629). All three phases are now implemented.

### Phase 2 — Cross-entity collision

Buildings enter the physics body list as `StaticBody` with circumradius collision (e.g. 3×3 Gateway circumradius ≈ 2.12 tiles). Workers entered as read-only `StaticBody` at their current positions — army units collide with mineral lines without disturbing worker economy.

### Phase 3 — Worker movement extraction

`SimulatedWorker implements PhysicsBody` — 16 interface methods mapping directly to existing fields. `WorkerSimulation` gains `preparePhysicsTick()`, `stepOneLoop()`, and `finishPhysicsTick()` for use as a physics callback. Six `moveOneLoop()` call sites gated by `physicsHandlesMovement` flag. Hard-collision clamp in `applyApproachSteering()` gated by the same flag.

`EmulatedGame.unifiedPhysicsTick()` runs ONE `stepAllLoops()` call with all bodies (workers + army + buildings) and a composite callback (worker state machine + army waypoints). The old `moveFriendlyUnits()`/`moveEnemyUnits()` path preserved for non-physics tests.

### Review fixes

- Fixed `executeBlink()` — was hardcoded to `friendlyPhysicsUnits`, now resolves from `state` parameter
- Removed 97 lines of dead `moveArmyWithPhysics()` (Phase 2 intermediate, superseded by Phase 3)

### Diary entry

Revised `docs/blog/2026-11-30-mdp02-one-physics-loop.md` to cover all three phases. SVG diagram updated to show unified architecture.

## What remains for #629

The D13 calibration gate: army position validation against SC2 replay ground truth.

- Spec requires P95 position error ≤ 1.0 tile for a-move scenarios
- Minimum 5 replay-validated scenarios per race matchup
- Infrastructure exists (`ReplayValidationHarness`, `DivergenceReport`)
- Need to extend `TickSnapshot` with per-unit position data, extract movement orders from replays, compare EM vs SC2 positions

## Known gaps

- **Morph PhysicsUnit sync** — tracked as #794. When a unit changes type (Siege Tank → Siege Mode), `PhysicsUnit` retains stale speed/collisionRadius. `updateType()` exists but isn't called from morph paths.
- **Float precision** — `PhysicsEngine.moveOneLoop()` uses `double` arithmetic with final `float` cast; `SimulatedWorker.moveOneLoop()` uses `float` throughout. Difference is ~1e-7 tiles per step — negligible, but monitor.

## Key files

| File | What |
|------|------|
| `quarkmind-sc2/.../emulated/PhysicsEngine.java` | Per-loop movement + collision |
| `quarkmind-sc2/.../emulated/PhysicsBody.java` | Interface — position, speed, collision |
| `quarkmind-sc2/.../emulated/PhysicsUnit.java` | Army adapter (persists kinematic state) |
| `quarkmind-sc2/.../emulated/StaticBody.java` | Building adapter (collision only) |
| `quarkmind-sc2/.../emulated/SimulatedWorker.java` | Now implements PhysicsBody |
| `quarkmind-sc2/.../emulated/WorkerSimulation.java` | Pure state machine + physics callback |
| `quarkmind-sc2/.../emulated/EmulatedGame.java` | unifiedPhysicsTick() orchestration |
| `docs/specs/issue-629-full-unit-physics-sim/` | Design spec (D3-D13 decisions) |
