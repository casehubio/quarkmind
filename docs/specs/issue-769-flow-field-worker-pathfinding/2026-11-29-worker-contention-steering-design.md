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

Each game loop, mineral workers that are approaching a patch (`w.task == WorkerTask.MINING_MINERALS && !w.isAtFinalTarget()`) receive a **steering deflection** from nearby stationary workers (active miners and waiters at patches). The deflection is perpendicular to the walker's heading, curving its path around the occupied patch area without changing its speed or acceleration.

Workers in approach animation (at target, in `miners` list), post-pickup departure (carrying cargo), or waiting at a patch are NOT steered — only walking workers get deflection. Workers approaching after reroute (`findBetterPatch`) ARE steered normally.

### Repulsion sources

Only workers that are **at a patch** generate repulsive force:
- Workers in the patch's `miners` list (actively mining — stationary at the patch)
- Workers with `waitingSinceLoop > 0` (waiting for a patch to free up — also stationary near the patch)

Walking workers do not repel each other. This matches the SC2 profiler data: return-leg distance stays flat despite walkers being present, while approach-leg distance extends because of occupied patches.

**Per-patch capping:** Multiple workers at the same patch (1 miner + N waiters) occupy approximately the same position. To prevent unbounded force stacking, sources within 0.5u of each other are treated as a single source at the nearest position. This caps effective repulsion per patch at the geometric footprint of the obstruction, not the count of workers stacked at it.

### Force computation

The SC2 profiler data shows a **non-monotonic** walk extension curve: it peaks at 3.0 w/p (+1.51u) then drops 69% at 4.5 w/p (+0.47u). This drop comes from scheduling dynamics — at high saturation, most workers spend their cycle waiting at the patch face, so their approach walk is short. A constant-K model would monotonically increase with saturation.

To reproduce the nonlinear shape, the force constant is **saturation-aware**: `K_effective = K_base × empiricalShape(w/p)`, where `empiricalShape()` preserves the piecewise-linear curve from the SC2 profiler data. `K_base` is the single tuning parameter; the shape function encodes the nonlinear profile.

For each approaching worker `w`:

1. Compute `w/p` = mineral workers at base / patches at base
2. Compute `K_effective = K_base × empiricalShape(w/p)`
3. Snapshot all worker positions (read all, then write all — order-independent)
4. Scan all repulsion sources within **interaction radius** `R` (~2.0u, tunable)
5. For each de-duplicated source `s` within R:
   - `d = distance(w, s)`
   - `repulsion_magnitude = K_effective × (R - d) / R` — linear decay
   - `direction = normalize(w.position - s.position)` — away from the source
6. Sum all repulsion vectors → `total_repulsion`
7. Project `total_repulsion` onto the **perpendicular** of the walker's heading → `lateral_force`
   - Only the lateral component deflects the path — no speed change along heading
8. Apply: `w.position += lateral_force × LOOP_DURATION`
9. If cumulative deflection from planned A* path exceeds 0.5u, recompute A* path from current position — keeps path planner and steering in sync

**Application order:** Steering runs after all workers have moved in `stepOneMineralLoop()` within each sub-loop, matching the existing collision model's call site. Positions are snapshotted before computing deflections, then batch-written — this makes the result order-independent and deterministic for a given configuration.

**Interaction radius geometry:** R=2.0u spans adjacent mineral patches on typical maps (inter-patch spacing ~1.8u at close distance). This is intentional — SC2's routing considers the entire mineral line, producing compound deflection from multiple patch faces. Multi-patch repulsion is part of the steering model, not an artifact.

`K_base` is the primary tuning parameter. `empiricalShape()` preserves the existing `approachWalkExtension()` piecewise data as a shape template.

### Hard-collision clamp

After steering, enforce minimum separation: if any two mineral workers are closer than `COLLISION_RADIUS` (0.75u), push them apart to exactly `COLLISION_RADIUS` distance. No speed reduction, no lateral displacement scaling — just a position clamp preventing overlap.

### What gets removed

| Removed | File | Lines |
|---------|------|-------|
| `resolveAllMineralCollisions()` | WorkerSimulation.java | 685-771 |
| `insertApproachDetour()` | WorkerSimulation.java | 190-210 |
| `LOW_SATURATION_DODGE_SCALE` | WorkerSimulation.java | 19 |
| `HIGH_SATURATION_DODGE_SCALE` | WorkerSimulation.java | 21 |
| `COLLISION_ENABLED` flag | WorkerSimulation.java | 22 |

**Retained:** `approachWalkExtension()` is currently dead code (`APPROACH_WALK_EXTENSION=false`), but its piecewise data encodes the SC2 profiler curve shape. Preserved as `empiricalShape()` — the shape template for saturation-aware K.

**Retained:** `markActiveMinersAsObstacles()` and `MINER_OBSTACLE_RADIUS` — A* pre-routing around occupied patches produces an initial path that avoids miners from the start. Steering then refines this pre-routed path with position-dependent deflection. This matches SC2's two-layer architecture: global routing (navmesh A*) plans around obstacles, local steering adjusts in real time. Without pre-routing, workers would charge directly at miners before swerving — visually wrong.

The A* pathfinder continues to handle static obstacles (buildings, mineral patches on the terrain grid) and dynamic miner obstacles (pre-routing).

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
| K_base calibration — single base constant must produce correct magnitudes when multiplied by empiricalShape() | Low | The nonlinear curve shape is handled by `empiricalShape()` (from profiler data). K_base only controls overall magnitude. If the shape still doesn't match (e.g., multi-patch compound effects), adjust R or the per-patch cap. |
| Steering oscillation — workers jitter laterally near crowded patches | Low | Perpendicular-only projection prevents back-and-forth along heading. Clamp maximum lateral displacement per loop to prevent oscillation. If still present, add velocity damping (reduce lateral force when worker is already moving laterally). |
| Economy regression at 8w/12w | Medium | 8w has no repulsion sources (1 w/p), so steering is a no-op — zero risk. 12w (1.5 w/p) has minimal repulsion. Run DualRunCalibrationTest before and after. If 12w regresses, R or K is too aggressive at low saturation. |
| Hard-collision clamp not sufficient for overlap prevention | Low | If workers still visually stack, increase collision radius or add a second separation pass. The clamp is a position constraint, not a force — it's deterministic. |

### Migration path

1. Add `applyApproachSteering()` alongside existing collision model (both active)
2. Verify steering produces reasonable walk distances with both running
3. Remove `resolveAllMineralCollisions()`, `insertApproachDetour()`
4. Rename `approachWalkExtension()` to `empiricalShape()` (shape template for K)
5. Remove `LOW_SATURATION_DODGE_SCALE`, `HIGH_SATURATION_DODGE_SCALE`, `COLLISION_ENABLED`
6. Keep `COLLISION_RADIUS` and `COLLISION_SPEED_FACTOR` (the latter already 1.0) for the hard-collision clamp
7. Keep `markActiveMinersAsObstacles()` and `MINER_OBSTACLE_RADIUS` for A* pre-routing
8. Update `WorkerPhysicsConfig` and `WorkerPhysicsConfigProducer` atomically
9. Update `sc2-physics-constants.md` — document K, R, steering mechanism, update open gaps table

### Out of scope

- Gas worker contention — separate walk model (#777)
- Army unit avoidance near mineral lines — no profiler data
- Walker-vs-walker steering — SC2 profiler shows +0.19u at moderate saturation, +0.37u at 4.5 w/p. Return-leg walk distance will be systematically ~11% short at high saturation. Accepted as a known gap.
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
