# Handoff — issue-629-full-unit-physics-sim

## Branch state

On `issue-629-full-unit-physics-sim`. Clean working tree. All tests pass: 204 existing + 3 new dual-run position tests.

## What this session did

### D13: SC2 army position recording and dual-run comparison

**Recorded SC2 baselines** for 3 races — controlled a-move playbooks via `PlaybookSC2RecorderTest`:
- Stalker (Protoss): 3 units, 57 position snapshots
- Marine (Terran): 4 units, 57 position snapshots
- Zergling (Zerg): 4 units, 60 position snapshots (includes Larva/Overlord filtering needed)

**New playbook actions:**
- `spawn` — DebugCreateUnit in SC2, `debugSpawnUnit()` in EM. Spawns army units at specified position.
- `move` — ATTACK ability in SC2, MoveIntent in EM. Sends all units of a type toward target.

**Dual-run comparison results (ArmyPositionDualRunTest):**

| Race | P50 | P95 | Max |
|------|-----|-----|-----|
| Stalker | 1.05 | 3.60 | 4.37 |
| Zergling | 1.17 | 4.29 | 4.93 |
| Marine | 1.40 | 4.93 | 5.55 |

P95 error (3.6-4.9 tiles) is dominated by SC2's TorchesAIE terrain pathfinding — units curve south around obstacles while EM uses flat terrain and moves straight. Post-arrival P50 of 1.0-1.4 tiles confirms movement speed matches SC2.

**Key finding:** With TorchesAIE pathfinding enabled in EM, P95 worsens to 3.3-26.5 tiles — our A* pathfinder takes significantly different routes from SC2's flow-field pathfinder. This is a pathfinding accuracy issue, not a physics issue.

### Infrastructure added

| File | What |
|------|------|
| `ArmyPositionSnapshot.java` | Per-tick army unit positions (tag, type, x, y) |
| `ArmyMovementBaseline.java` | JSON-serializable baseline wrapping snapshots |
| `SC2DeliveryHandler.java` | Added spawn/move actions for EM |
| `SC2PlaybookRunner.java` | Fixed YAML array parsing (position/target) |
| `PlaybookSC2Adapter.java` | spawn/move actions + army position recording |
| `EmulatedGame.java` | `debugSpawnUnit()` method |
| `cal-army-amove-*.yaml` | 3 race playbooks |
| `cal-army-amove-*.json` | 3 recorded SC2 baselines |
| `ArmyPositionDualRunTest.java` | EM vs SC2 per-tick comparison |

### Previous session's work (retained)

20 synthetic a-move tests (PhysicsMovementCalibrationTest + EmulatedGameAMoveTest) — all pass, confirming PhysicsEngine moves army units at correct SC2Data speeds.

## D13 gate status

| Metric | Target | Achieved | Notes |
|--------|--------|----------|-------|
| Synthetic a-move speed | ≤ 1.0 tile | ≤ 0.5 tile | PhysicsMovementCalibrationTest |
| EM integration a-move | ≤ 1.0 tile | ≤ 1.0 tile | EmulatedGameAMoveTest |
| SC2 dual-run P50 | ≤ 1.0 tile | 1.0-1.4 | Post-arrival centroid accuracy |
| SC2 dual-run P95 | ≤ 1.0 tile | 3.6-4.9 | Pathfinding route difference |

**Movement speed:** correct. **Pathfinding route:** diverges from SC2.

## What remains

- **Pathfinding route accuracy** — A* vs SC2 flow-field. Would need flow-field pathfinder or SC2 path recording. Not blocking — the physics engine is correct.
- **More unit types** — 3 tested (Stalker, Marine, Zergling); spec wants 5 per matchup
- **Morph PhysicsUnit sync** — #794
