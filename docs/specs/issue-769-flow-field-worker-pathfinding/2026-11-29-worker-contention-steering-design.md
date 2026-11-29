# Worker Contention Steering — Design Spec

**Issue:** #769
**Branch:** issue-769-flow-field-worker-pathfinding
**Date:** 2026-11-29
**Scope:** Mineral worker approach-leg contention avoidance via per-loop steering forces

## Problem

SC2 workers approaching mineral patches take longer paths at higher saturations. Per-loop SC2 profiler data (#772) shows:

| w/p | Walk→patch | Δ vs baseline | Walk→base | Δ vs baseline |
|-----|-----------|---------------|----------|---------------|
| 1.0 | 2.92u | — | 2.94u | — |
| 1.5 | 2.99u | +0.06u | 2.99u | +0.05u |
| 2.0 | 3.48u | +0.56u | 3.14u | +0.20u |
| 3.0 | **4.43u** | **+1.51u** | 3.13u | +0.19u |
| 4.5 | 3.39u | +0.47u | 3.31u | +0.37u |

The extension is **asymmetric** (approach-only), **nonlinear** (peaks at 3.0 w/p then drops — more waiting, fewer long walks), and acceleration is constant across all saturations (4.82-4.84 u/s²). The EM currently models this with two wrong mechanisms:

1. **Lateral dodge** (`resolveAllMineralCollisions`) — pushes workers perpendicular to their heading on collision. Wrong: SC2 extends walk *distance* via routing, not displacement.
2. **Empirical detour** (`insertApproachDetour`) — injects a midpoint waypoint calibrated to profiler magnitudes. Right magnitudes, wrong mechanism — doesn't react to actual worker positions.

SC2 uses **navmesh A* + local steering behaviors** (GDC 2011, James Anhalt, "AI Navigation: It's Not a Solved Problem, Yet"). The walk extensions come from the steering layer routing workers around occupied patches. The "flow field" attribution in the original issue title came from secondary sources that conflated StarCraft 2 with Supreme Commander 2 — SC2 does not use flow fields.

## Design — Per-Loop Steering Avoidance

### Core mechanism

Each game loop, mineral workers in `WALKING_TO_PATCH` state receive a **steering deflection** from nearby stationary workers (active miners and waiters at patches). The deflection is perpendicular to the walker's heading, curving its path around the occupied patch area without changing its speed or acceleration.

### Repulsion sources

Only workers that are **at a patch** generate repulsive force:
- Workers in the patch's `miners` list (actively mining — stationary at the patch)
- Workers with `waitingSinceLoop > 0` (waiting for a patch to free up — also stationary near the patch)

Walking workers do not repel each other. This matches the SC2 profiler data: return-leg distance stays flat despite walkers being present, while approach-leg distance extends because of occupied patches.

### Force computation

For each approaching worker `w`:

1. Scan all repulsion sources within **interaction radius** `R` (~2.0u, tunable)
2. For each source `s` within R:
   - `d = distance(w, s)`
   - `repulsion_magnitude = K × (R - d) / R` — linear decay from `K` at zero distance to 0 at R
   - `direction = normalize(w.position - s.position)` — away from the source
3. Sum all repulsion vectors → `total_repulsion`
4. Project `total_repulsion` onto the **perpendicular** of the walker's heading → `lateral_force`
   - This prevents the repulsion from slowing/speeding the worker along its heading
   - Only the lateral component deflects the path
5. Apply: `w.position += lateral_force × LOOP_DURATION`

`K` (repulsive force constant) is the primary tuning parameter. Calibrate by running the EM at each saturation level and measuring walk-to-patch distance until it matches the SC2 profiler data within ±10%.

### Hard-collision clamp

After steering, enforce minimum separation: if any two mineral workers are closer than `COLLISION_RADIUS` (0.75u), push them apart to exactly `COLLISION_RADIUS` distance. No speed reduction, no lateral displacement scaling — just a position clamp preventing overlap.

### What gets removed

| Removed | File | Lines |
|---------|------|-------|
| `resolveAllMineralCollisions()` | WorkerSimulation.java | 685-771 |
| `insertApproachDetour()` | WorkerSimulation.java | 190-210 |
| `approachWalkExtension()` | WorkerSimulation.java | 212-218 |
| `LOW_SATURATION_DODGE_SCALE` | WorkerSimulation.java | 19 |
| `HIGH_SATURATION_DODGE_SCALE` | WorkerSimulation.java | 21 |
| `COLLISION_ENABLED` flag | WorkerSimulation.java | 22 |
| `MINER_OBSTACLE_RADIUS` / `markActiveMinersAsObstacles()` | WorkerSimulation.java | 161-187 |

The active-miner obstacles on the terrain grid are also removed — steering replaces them. The A* pathfinder still handles static obstacles (buildings, mineral patches on the terrain grid).

### New code

A new package-private method `applyApproachSteering()` in `WorkerSimulation`, called once per sub-loop in `tick()` where `resolveAllMineralCollisions()` was called. Two configurable constants added to `WorkerPhysicsConfig`:
- `steeringForceConstant` (K) — repulsive force magnitude
- `steeringInteractionRadius` (R) — scan radius for repulsion sources

Both require matching CDI defaults in `WorkerPhysicsConfigProducer` per protocol PP-20261116-5f16ed.

## Calibration and Testing

### Calibration from real SC2

Record SC2 baselines using `PlaybookSC2RecorderTest` with debug-kill enemies at game start:

1. **Existing baselines:** `cal-mineral-baseline-8w` and `cal-mineral-baseline-12w` already exist
2. **New baselines needed:** 16w, 24w, 36w economy-only playbooks — train workers to target count, let economy stabilize, record per-tick worker positions and mineral deliveries
3. Record **per-loop worker positions** (via `WorkerSnapshotEmTest`-style instrumentation) to measure actual walk-to-patch distances at each saturation

The calibration loop:
1. Record SC2 baseline at saturation N (debug-kill enemies)
2. Run same playbook against EM
3. Compare per-worker walk-to-patch distances
4. Adjust K until EM distances match SC2 within ±10% at all measured saturations
5. Verify walk-to-base stays flat (no regression from steering)

### Unit tests

- `WorkerSimulationTest` — new test methods:
  - `steeringProducesNoDeflectionAtOneWorkerPerPatch()` — 8w, walk distance matches baseline (no repulsion sources)
  - `steeringExtendsApproachAtTwoWorkersPerPatch()` — 16w, walk-to-patch > baseline
  - `steeringExtendsApproachAtThreeWorkersPerPatch()` — 24w, walk-to-patch > 16w
  - `steeringDoesNotExtendReturnLeg()` — walk-to-base flat across all saturations
  - `hardCollisionPreventsOverlap()` — two workers at same position get separated to COLLISION_RADIUS
  - `steeringForceIsPerpendicularToHeading()` — no speed change along heading

### Dual-run calibration

- `DualRunCalibrationTest` — existing tests re-run with steering model. Economy totals must not regress at 8w/12w (currently near-exact). New saturation playbooks extend the test matrix.

### Benchmark

- `EmulatedGameBenchmarkTest` — verify tick throughput doesn't regress. The steering scan is O(n²) per base but n ≤ 36, so <1300 pair evaluations per base per loop.

## Risk and Migration

### Risks

| Risk | Likelihood | Mitigation |
|------|-----------|-----------|
| K doesn't converge — no single constant matches all saturations | Medium | The SC2 profiler data shows nonlinear extension (peaks at 3.0 w/p, drops at 4.5 w/p). If linear repulsion can't reproduce the shape, try inverse-square decay or saturation-dependent K. Fall back to the empirical piecewise function driving the steering magnitude if no physics-based model fits. |
| Steering oscillation — workers jitter laterally near crowded patches | Low | Perpendicular-only projection prevents back-and-forth along heading. Clamp maximum lateral displacement per loop to prevent oscillation. If still present, add velocity damping (reduce lateral force when worker is already moving laterally). |
| Economy regression at 8w/12w | Medium | 8w has no repulsion sources (1 w/p), so steering is a no-op — zero risk. 12w (1.5 w/p) has minimal repulsion. Run DualRunCalibrationTest before and after. If 12w regresses, R or K is too aggressive at low saturation. |
| Hard-collision clamp not sufficient for overlap prevention | Low | If workers still visually stack, increase collision radius or add a second separation pass. The clamp is a position constraint, not a force — it's deterministic. |

### Migration path

1. Add `applyApproachSteering()` alongside existing collision model (both active)
2. Verify steering produces reasonable walk distances with both running
3. Remove `resolveAllMineralCollisions()`, `insertApproachDetour()`, `approachWalkExtension()`
4. Remove `LOW_SATURATION_DODGE_SCALE`, `HIGH_SATURATION_DODGE_SCALE`, `COLLISION_ENABLED`, `MINER_OBSTACLE_RADIUS`
5. Keep `COLLISION_RADIUS` and `COLLISION_SPEED_FACTOR` (the latter already 1.0) for the hard-collision clamp
6. Update `WorkerPhysicsConfig` and `WorkerPhysicsConfigProducer` atomically

### Out of scope

- Gas worker contention — separate walk model (#777)
- Army unit avoidance near mineral lines — no profiler data
- Walker-vs-walker steering — SC2 profiler shows <0.19u effect on return leg
- Sub-tile A* resolution upgrade — not needed if steering handles the contention extensions
- Full navmesh CDT — SC2's global pathfinding; our tile A* is sufficient for the EM's purposes

### Success criteria

Walk-to-patch distances within ±10% of SC2 profiler measurements at each saturation level (1.0, 1.5, 2.0, 3.0, 4.5 w/p). Walk-to-base should stay flat (~2.94–3.31u across all saturations). DualRunCalibrationTest economy totals must not regress at 8w/12w.

## References

- [GDC 2011 — "AI Navigation: It's Not a Solved Problem, Yet"](https://www.gdcvault.com/play/1012369/) — James Anhalt confirmed SC2 uses CDT navmesh + A* + steering behaviors
- [How to RTS: Pathing Literature Review](https://howtorts.github.io/2014/01/06/pathing-literature-review.html) — SC2 architecture summary: navmesh A*, steering, no dynamic memory
- [jdxdev blog](https://www.jdxdev.com/blog/author/jdtec/) — SC2-style CDT navmesh implementation; references GDC talk details
- docs/sc2-physics-constants.md §2 (Worker Movement), §3 (Mineral Mining) — profiler data and walk extension measurements
- docs/benchmarks/cycle-variance-diagnostic.md — controlled 12w EM vs SC2 cycle variance
- WorkerSimulation.java — current collision model (lines 685-771), empirical detour (lines 190-218)
- WorkerPhysicsConfig.java — physics constants and CDI defaults
- docs/specs/issue-707-obstacle-aware-pathfinding/ — prior obstacle-aware A* design
- #772 — SC2 per-loop profiler contention walk extension data
- #768 — SC2 per-loop velocity profiler: acceleration, speed, walk distances
