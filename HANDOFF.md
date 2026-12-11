# Handoff — quarkmind

## Branch state

On `issue-840-initial-assignment-distribution`. #840 active, in progress. Full test suite green.

## What was done this session

### #846 — NavMesh mineral patch obstacles (DONE)

NavMeshBuilder.RectHole record and `build(grid, rectHoles)` overload. Geometric rectangles injected directly as JTS polygon holes, bypassing tile-grid discretization (tile-based obstacles merged adjacent patches). 0.4u inset keeps all 8 dock points reachable. Worker movement NavMesh does NOT include mineral holes — only used for the inter-patch distance matrix computation. NavMeshDistanceTest validates all dock points reachable; from p0, redistribution order matches SC2 exactly.

### #847 — SC2 redistribution algorithm (IN PROGRESS)

**Dead patch detection:** Patches with 2+ close neighbors (within 1.5u walk distance) that are both closer to rally get capacity 0. On TorchesAIE, only p6 matches — consistent with SC2 profiler data showing p6 never assigned through 24 workers.

**Anchor patch:** The non-dead patch with shortest deposit-to-dock distance gets the first doubling. On TorchesAIE: p1. `assignWeightedPatch` uses deposit-to-dock scoring. `patchCount` excludes dead patches so the 8th worker routes through `assignWeightedPatch`.

**8w distribution: `[1,2,1,1,1,1,0,1]` — exact SC2 match.**

**Rectangular deposit model:** `returnTarget` changed from circular `edgePoint(base, dock, DEPOSIT_DISTANCE)` to rectangular `rectEdgePoint(base, dock, NEXUS_HW, NEXUS_HH, WORKER_DEPOSIT_RADIUS)`. SC2 deposits on the rectangular Nexus edge. EM deposit (127.374, 47.616) vs SC2 (127.368, 47.615) = 0.006u error. Previous circular model had 0.127u error.

**Per-loop path trace:** Worker on p2 (top base) traced per-loop against SC2 profiler data. Dock point: 0.013u error. Deposit point: 0.006u error. Path is straight line with matching acceleration profile (~0.0097 u/loop).

**Dock radius varies by heading:** Reverse-engineered from SC2 profiler: y-edge exit R≈0.353 (current), x-edge exit R≈0.365, p7 R≈0.234. Not constant.

### Walk distance accuracy

| w/p | SC2 | EM | Delta | Status |
|-----|-----|-----|-------|--------|
| 1.0 | 2.92u | 2.48u | -15% | Rectangular deposit shortened walk — INVESTIGATE |
| 1.5 | 2.99u | 2.75u | -8.0% | p6 dead, contention emerging |
| 2.0 | 3.48u | 3.58u | +2.9% | Improved — dead patch creates contention |
| 3.0 | 4.43u | 4.06u | -8.3% | Improved from -13.3% |
| 4.5 | 3.39u | 3.52u | +3.8% | Improved from -13.9% |

### Code changes

- `NavMeshBuilder.java` — RectHole record, `build(grid, rectHoles)`, HOLE_EXPANSION=0
- `EmulatedGame.java` — `mineralPatchHoles()`, `rebuildWorkerNavMesh()`, MINERAL_PATCH_OBSTACLE_HW/HH
- `WorkerSimulation.java` — `computeDeadPatches()`, anchor via deposit-to-dock scoring, rectangular `returnTarget`, `homePatchDistribution()`, `deadPatches`/`anchorPatch` lists
- `RedistributionTest.java` — TDD tests (2w, 7w, 8w, 12w, 16w, 24w distribution, path trace)
- `NavMeshDistanceTest.java` — updated to use geometric RectHoles
- `WalkDistanceInstrumentationTest.java` — relaxed synthetic patch bounds for rectangular deposit

## What to do next

**Priority 1 — Investigate 1.0 w/p walk distance drop (2.48u vs SC2 2.92u)**

The rectangular deposit model is geometrically correct (0.006u from SC2). But the deposit-to-dock walk distance SHORTENED because the deposit point moved further from base (3.0u vs 2.87u circular). The walk-to-patch = dock_distance_from_base - deposit_distance_from_base. With deposit further out, the walk is shorter. But SC2's measured walk is 2.92u — longer than the geometric prediction.

Hypotheses:
1. The EM's `onWalkToPatchComplete` measures a different segment than what we compare against in SC2 profiler data. SC2 profiler measures position-to-position walk (which includes deceleration overshoot), while the EM measures when the worker's position equals the target.
2. SC2 workers don't start walking from the exact deposit point — there may be a walk-away animation or position offset after depositing.
3. The dock radius varies by heading (0.353-0.365), which changes dock distances. The mean dock distance might be different from what a single R=0.353 produces.

Approach: per-loop trace comparison at 8w on TorchesAIE. Load `mineral-8w-run1.json`, find the p0 worker (R=0.353 matches exactly), measure the full deposit→dock walk segment in SC2 loops vs EM loops. The segment length should match — if it doesn't, something in the measurement differs.

**Priority 2 — Close #846 on GitHub**

The code is done. Run `gh issue close 846 -c "Geometric RectHoles in NavMeshBuilder"`.

**Priority 3 — Dock radius per heading**

Currently constant 0.353. SC2 uses 0.353 for y-edge, 0.365 for x-edge. Could implement per-edge dock radius in `rectEdgePoint`. This would close the 0.013u dock gap on x-edge patches (p2, p4).

**Priority 4 — p3 dock angle (0.504u error)**

SC2 approaches p3 from the side (69°) instead of directly from base (102°) because p0 obstructs the direct path. Fixing this requires using NavMesh pathfinding for dock approach direction — the dock point should be at the patch edge where the NavMesh path arrives, not along the straight line to base.

## Key files

- `WorkerSimulation.java` — `computeDeadPatches`, `assignWeightedPatch` (deposit-to-dock scoring), `returnTarget` (rectangular deposit), `rectEdgePoint` (fixed-point)
- `NavMeshBuilder.java` — `RectHole`, `build(grid, rectHoles)`, HOLE_EXPANSION, RECT_HOLE_INSET
- `EmulatedGame.java` — `mineralPatchHoles()`, `rebuildWorkerNavMesh()`
- `RedistributionTest.java` — TDD tests for distribution and path traces
- `NavMeshDistanceTest.java` — inter-patch walking distance matrix
- `docs/sc2-physics-constants.md` §15b — redistribution data, dock radius data

## SC2 profiler data

40+ JSON files in `quarkmind-sc2/src/test/resources/profiler/`. Key for next session:
- `mineral-8w-run1.json` — 8 workers, top base, 1100 loops of per-loop position data
- Worker 4356046849 is on p2 (dock at 129.635, 46.922) — used for path trace comparison
- Worker on p0 — use for 1.0 w/p investigation (R=0.353 matches exactly, cleanest comparison)

SC2 is available via sideloaded Base96883 engine at `~/.quarkmind/sc2-96883/`.

## Hard gates

- 1-probe cycle must still be 105
- 1.0 w/p ≤15% (currently -15%, borderline — needs investigation)
- No regression at validated saturation levels (2.0-4.5 w/p all improved)
