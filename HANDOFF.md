# Handoff — issue-629-full-unit-physics-sim

## Branch state

On `issue-629-full-unit-physics-sim`, rebased on main. Clean working tree. All existing tests pass plus 10 new physics movement calibration tests.

## What this session did

### D13 calibration infrastructure

Built the army position validation framework for comparing EmulatedGame physics against SC2 replay ground truth.

**New files:**
- `PositionDivergenceReport` — per-tick position comparison with P95/P50/max/mean metrics and per-unit-type breakdown
- `ArmyPositionHarness` — merges tracker production intents + replay movement orders (move + follow), enables physics engine, compares GT vs EM per-unit positions by tag
- `ArmyPositionCalibrationTest` (`@Tag("report")`) — single-replay trace, multi-replay baseline across oracle dataset
- `PhysicsMovementCalibrationTest` — 10 pure-physics tests validating per-unit-type movement speed, target arrival, diagonal movement, and parallel path independence

**Physics fixes discovered during calibration:**
- Army units now spawn outside building collision zone (circumradius + unit radius + 0.5 clearance) — previously spawned at building center, causing collision gridlock
- `PhysicsBody.isHeavy()` — army units don't get pushed by worker collisions (SC2 movement priority)
- `PhysicsUnit.setWaypoints()` no longer resets `currentSpeed` to zero — was causing re-acceleration every time a new movement order arrived
- `enablePhysicsEngine()` must be called explicitly — the old path uses hardcoded `unitSpeed = 0.5` tiles/tick

**Key finding: `ReplayValidationHarness` requires `TrackerIntentExtractor` (not `ReplayCommandExtractor`) for position comparison.** CmdEvent-based intents don't carry replay unit tags; tracker-driven intents carry `replayUnitTag` so trained units in EM get the same tag as in GT. Tag matching is essential for per-unit position comparison.

### Calibration results

**Synthetic a-move (PhysicsMovementCalibrationTest):** All 10 tests pass. Per-unit-type speed matches SC2Data values. No physics engine issues for controlled scenarios.

**Oracle replay baseline (ArmyPositionCalibrationTest):**
| Replay | P50 | P95 | Max |
|--------|-----|-----|-----|
| ArgoBot_4721229 | 1.9 | 15.9 | 111.0 |
| Nothing_4720936 | 2.3 | 13.1 | 37.0 |
| Nothing_4720938 | 3.8 | 46.2 | 82.6 |
| Nothing_4720937 | 11.5 | 138.7 | 146.0 |

P95 divergence is dominated by combat behavior — the EM doesn't simulate attacks/deaths, so units diverge once they engage. Pure movement phases (pre-combat) show much lower error.

## What remains for #629

The D13 gate requires P95 ≤ 1.0 tile for a-move scenarios with 5 replay-validated scenarios per race matchup:

1. **Controlled SC2 playbook scenarios** — record via `PlaybookSC2RecorderTest` with SC2 running: spawn army group at A, a-move to B, capture per-tick positions from both GT (SC2 observation API) and EM
2. **Per-tick position extraction from SC2** — `ObservationTranslator` already captures unit positions; need a playbook action type to record army positions at each tick
3. **Race coverage** — need Protoss, Terran, and Zerg a-move scenarios (currently only Protoss replays validated)

The physics engine movement is correct (PhysicsMovementCalibrationTest proves this). The gap is controlled comparison data.

## Known gaps

- **Morph PhysicsUnit sync** — tracked as #794. When a unit changes type (Siege Tank → Siege Mode), `PhysicsUnit` retains stale speed/collisionRadius. `updateType()` exists but isn't called from morph paths.
- **Float precision** — `PhysicsEngine.moveOneLoop()` uses `double` arithmetic with final `float` cast; `SimulatedWorker.moveOneLoop()` uses `float` throughout. Difference is ~1e-7 tiles per step — negligible, but monitor.
- **Follow order over-chasing** — when GT units stop for combat, EM units keep chasing follow targets. Not an issue for pure a-move scenarios.

## Key files

| File | What |
|------|------|
| `quarkmind-sc2/.../emulated/PhysicsEngine.java` | Per-loop movement + collision (with isHeavy priority) |
| `quarkmind-sc2/.../emulated/PhysicsBody.java` | Interface — position, speed, collision, isHeavy() |
| `quarkmind-sc2/.../emulated/PhysicsUnit.java` | Army adapter (heavy, persists kinematic state) |
| `quarkmind-sc2/.../emulated/StaticBody.java` | Building adapter (collision only) |
| `quarkmind-sc2/.../emulated/EmulatedGame.java` | unifiedPhysicsTick() + army spawn position fix |
| `quarkmind-sc2/.../replay/ArmyPositionHarness.java` | Position validation harness with movement orders |
| `quarkmind-sc2/.../replay/PositionDivergenceReport.java` | Position comparison data model |
| `quarkmind-sc2/.../test/.../ArmyPositionCalibrationTest.java` | Oracle replay position baseline |
| `quarkmind-sc2/.../test/.../PhysicsMovementCalibrationTest.java` | Pure physics a-move calibration |
| `docs/specs/issue-629-full-unit-physics-sim/` | Design spec (D3-D13 decisions) |
