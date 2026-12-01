# Handoff — issue-629-full-unit-physics-sim

## Branch state

On `issue-629-full-unit-physics-sim`, rebased on main. Clean working tree. All existing tests pass plus 20 new physics/a-move tests.

## What this session did

### D13 calibration: synthetic a-move gate — MET

Built two test suites proving army movement accuracy meets D13:

**PhysicsMovementCalibrationTest** (10 tests) — physics engine in isolation:
- 6 unit types reach targets at correct speeds
- Diagonal movement preserves speed, parallel paths maintain lane discipline

**EmulatedGameAMoveTest** (10 tests) — full EmulatedGame.tick() pipeline:
- Per-tick speed validation (Stalker 4.056 tiles/tick ±0.5)
- 6 unit types arrive within 1.0 tile of 30-tile a-move target
- 4-unit squad cohesion, mid-move order redirect

**Position error at steady state: < 0.5 tiles** — well within D13's P95 ≤ 1.0 tile target.

### Movement-phase analysis added

`PositionDivergenceReport.fromMovementPhase(ticks, windowTicks)` — filters to first N ticks after each unit spawns, isolating a-move from combat. Oracle replay analysis shows combat divergence dominates P95; pure movement accuracy is confirmed by synthetic tests.

### Oracle replay baseline (reference, not gate measurement)

| Replay | P50 | P95 |
|--------|-----|-----|
| ArgoBot_4721229 | 1.9 | 15.9 |
| Nothing_4720936 | 2.3 | 13.1 |
| Nothing_4720938 | 3.8 | 46.2 |

Divergence dominated by combat (EM doesn't simulate attacks/deaths). Not "a-move scenarios."

## What remains for #629

The synthetic D13 gate is met. Remaining for the full D13 gate with recorded SC2 data:

1. **Controlled SC2 playbook recordings** — `PlaybookSC2RecorderTest` with army position capture at each tick. Requires SC2 running.
2. **Per-race coverage** — Protoss, Terran, Zerg a-move scenarios (5 per matchup per spec)
3. **Direct-move P95 ≤ 0.5 tile** — tighter tolerance per spec

## Known gaps

- **Morph PhysicsUnit sync** — #794. `updateType()` not called from morph paths.
- **Follow order over-chasing** — EM keeps chasing follow targets past combat engagement. Not relevant for a-move calibration.

## Key files

| File | What |
|------|------|
| `quarkmind-sc2/.../emulated/PhysicsEngine.java` | Per-loop movement + collision (isHeavy priority) |
| `quarkmind-sc2/.../emulated/PhysicsUnit.java` | Army adapter (heavy, persists kinematic state) |
| `quarkmind-sc2/.../emulated/EmulatedGame.java` | unifiedPhysicsTick(), army spawn position fix |
| `quarkmind-sc2/.../replay/ArmyPositionHarness.java` | Position validation with movement+follow orders |
| `quarkmind-sc2/.../replay/PositionDivergenceReport.java` | Position comparison + fromMovementPhase() |
| `quarkmind-sc2/.../test/.../PhysicsMovementCalibrationTest.java` | 10 physics-level a-move tests |
| `quarkmind-sc2/.../test/.../EmulatedGameAMoveTest.java` | 10 integration-level a-move tests |
| `quarkmind-sc2/.../test/.../ArmyPositionCalibrationTest.java` | Oracle replay baseline |
| `docs/benchmarks/army-position-calibration.md` | D13 benchmark doc |
