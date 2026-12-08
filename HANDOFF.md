# HANDOFF — quarkmind

## Status

1-probe cycle: **EM=105 = SC2=105**. Exact match. Walk phases: 25 + 53 + 25 + 2 = 105.

## What Was Done (this session)

### Fix 1: Fixed-point direction decomposition (commit 23de0cca)

SC2 decomposes each per-loop movement vector into fixed-point (20.12) x/y components, truncating toward zero. For the probe's ~-85° heading, the per-loop accel vector truncates from 40 fp to (ax=3, ay=-39) fp, giving |v| = sqrt(1530)/4096 = 0.009550 u/loop instead of 0.009766 — a 2.2% reduction. Applied `toFixed()` to movement delta components in `moveOneLoop()` and `moveLoops()`.

### Fix 2: Speed-gated arrival threshold + position snap (commit c864441e)

Three sub-fixes to prevent walk-cycle drift and speed bleed-through:
1. Gated post-move ARRIVAL_THRESHOLD on low speed (`currentSpeed ≤ 2 × decelStep`) — SC2 probes decelerate until overshoot, not threshold
2. Used `moveOneLoop()` return value for WALK_TO_PATCH arrival instead of secondary `isAtTarget()` check
3. Zeroed speed and snapped position on dock arrival via `isAtTarget()` gate in WorkerSimulation and `setTargetWithPath()`

### Fix 3: Speed-zeroing in setTargetWithPath (same commit)

Pre-existing latent bug: `setTargetWithPath` without a pathfinder didn't zero speed. Masked by old threshold speed-zeroing. Now zeroes speed unconditionally at the top of the method.

### What was investigated and ruled out

- `discreteStopDist(speed - decel_step)` (HANDOFF hypothesis): doesn't change decel onset — EM triggers at same loop regardless
- Position-only fixed-point truncation: 0.03% effect, insufficient
- Speed fixed-point truncation: accel step 0.21875 is exactly representable in 20.12, zero effect
- Continuous formula v²/(2a): wrong direction (+5 loops)

### Methodology documented

Added §20 "Replicating Fixed-Point Direction Decomposition for Other Units" — 5-step recipe for applying the same fix to other SC2 unit types. The key: decompose the accel step (small fp number) into direction components, verify against per-loop SC2 profiler data, apply toFixed() truncation.

## Test State

Pre-existing failures (5): PhysicsConfigLoaderTest, zealotNavMesh, ArmyPathAroundBuilding (2), incompleteBuildingDoesNotBlockMovement
New failure (1): DualRunCalibrationTest.selfBaselineTwoBaseProduction — self-baseline needs regeneration due to economy timing change. Expected and acceptable.

## Remaining Work

| # | Issue | Scale | What |
|---|-------|-------|------|
| 1 | **#831** | S/Med | Multi-probe validation — run calibration at 1.5, 2.0, 3.0, 4.5 w/p |
| 2 | **#831** | XS/Low | Regenerate DualRunCalibrationTest self-baseline |
| 3 | **#834** | S/Low | Validate interaction distance rules on other building types (CC, Hatchery) |
| 4 | **#782** | M/Med | Record gas walk at multiple distances (gas 3w +22.5%) |
| 5 | **#620** | M/Med | Fix EM delivery timing to match SC2 per-tick cadence |

## Key Files

| File | What |
|------|------|
| `SimulatedWorker.moveOneLoop()` | Per-loop movement with fp direction + speed-gated threshold |
| `SimulatedWorker.moveLoops()` | Batch movement (same fix) |
| `SimulatedWorker.toFixed()` | 20.12 fixed-point truncation |
| `WorkerSimulation.setTargetWithPath()` | Speed zeroing on target set |
| `WorkerSimulation.stepOneMineralLoop()` | Arrival detection, speed-zeroing on dock arrival |
| `docs/sc2-physics-constants.md` §20-§21 | Full analysis, resolution, and other-unit methodology |
