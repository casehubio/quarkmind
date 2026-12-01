# Handoff — issue-798-pathfinding-route-divergence

## Branch state

On `issue-798-pathfinding-route-divergence`. Clean working tree. All new tests pass. 2 pre-existing test failures (PhysicsUnitTest, DroolsDominanceWeightStrategyTest) unrelated to this branch.

## What this session did

### Design: NavMesh pathfinder for EmulatedGame (#798)

Brainstormed, designed, and built the foundation for replacing tile-based A* with a navmesh pathfinder that replicates SC2's actual pathfinding mechanism (CDT + funnel filter, per James Anhalt GDC 2011).

**Design decisions captured (8 decisions, 2 reviews):**
- D1: Navmesh pathfinder (CDT + A* + funnel), not flow fields
- D2: JTS ConstrainedDelaunayTriangulator (revised from poly2tri after decision review caught that JTS 1.19.0 has a real CDT)
- D3: One pathfinder for all units — workers first, then army
- D4: Static navmesh + portal walkability checks during A* (revised after review caught that skipping portals in funnel corrupts the algorithm)
- D5: Contour tracing (Moore neighborhood)
- D6: Douglas-Peucker ε=0.25 (revised from 0.5 after review caught passage narrowing risk)
- D7: Validation on TorchesAIE with new SC2 baselines (revised from flat terrain)
- D8: Unit clearance as follow-up (initial at small-unit clearance)

**Spec:** `docs/specs/issue-798-pathfinding-route-divergence/2026-12-01-navmesh-pathfinder-design.md`

### Implementation: Batches 1-2 complete (4 of 6 tasks)

**Batch 1 — NavMesh Construction Pipeline:**
- `ContourTracer` — binary pathgrid → polygon boundaries (outer + holes). TorchesAIE: 1 outer, 16 holes.
- `DouglasPeucker` — polygon simplification. TorchesAIE outer: 904 → 417 vertices (54% reduction at ε=0.25).
- `NavMeshBuilder` + `NavMesh` — JTS CDT integration. TorchesAIE: 708 triangles in 45ms. Pre-built adjacency via `Tri.getAdjacent()`.

**Batch 2 — NavMesh Pathfinder:**
- `NavMeshPathfinder` — A* over triangle adjacency graph + Simple Stupid Funnel Algorithm. Portal walkability checks (dynamic obstacles). Ramp cost multiplier. TorchesAIE cross-map: 59 smooth waypoints.

All 4 new classes in `io.quarkmind.domain/` (plain Java, no CDI). JTS jts-core 1.19.0 added as dependency.

## What remains

### Batch 3 — Worker Integration + Validation
- Wire `NavMeshPathfinder` into `WorkerSimulation` (replace internal `AStarPathfinder`)
- Wire into `EmulatedGame` (build navmesh, pass to WorkerSimulation)
- Run economy calibration tests, compare against SC2 baselines

### Batch 4 — Army Integration + TorchesAIE Validation
- Wire `NavMeshPathfinder` into `unifiedPhysicsTick()` (replace `PathfindingMovement.computeWaypoints()`)
- Record NEW SC2 baselines on TorchesAIE via `PlaybookSC2RecorderTest`
- TorchesAIE dual-run test with P95 ≤ 1.0 tile gate

### Follow-up issues to file
- Large-unit clearance-aware navmeshes (Ultralisk through narrow gaps)
- Ramp cost handling verification on TorchesAIE routes

## Key architecture decisions

- NavMeshPathfinder is a **waypoint-producing service**, not a MovementStrategy impl (MovementStrategy.advance() is dead code in unified physics path)
- Integration point: `computeWaypoints()` → `PhysicsUnit.setWaypoints()` in `unifiedPhysicsTick()`
- Worker integration: replace `WorkerSimulation`'s internal `AStarPathfinder` field directly
- Dynamic obstacles: portal walkability checked during A* over triangles (not funnel filtering — funnel requires contiguous portal sequence)
