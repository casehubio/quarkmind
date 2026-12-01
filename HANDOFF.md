# Handoff — issue-798-pathfinding-route-divergence

## Branch state

On `issue-798-pathfinding-route-divergence`. Clean working tree. All 3557 tests pass (2 pre-existing failures: PhysicsUnitTest, DroolsDominanceWeightStrategyTest — unrelated to this branch).

## What was built (Batches 1-4 complete)

### Batch 1 — NavMesh Construction Pipeline
- `ContourTracer` — binary pathgrid → polygon boundaries (outer + holes). TorchesAIE: 1 outer, 16 holes.
- `DouglasPeucker` — polygon simplification. TorchesAIE outer: 904 → 417 vertices (54% reduction at ε=0.25).
- `NavMeshBuilder` + `NavMesh` — JTS CDT integration. TorchesAIE: 708 triangles in 45ms.

### Batch 2 — NavMesh Pathfinder
- `NavMeshPathfinder` — A* over triangle adjacency graph + Simple Stupid Funnel Algorithm. Portal walkability checks. Ramp cost multiplier.

### Batch 3 — Worker Integration
- `WorkerSimulation`: AStarPathfinder → NavMeshPathfinder. EmulatedGame builds NavMesh in `setTerrainGrid()`.
- All 251 economy tests pass. No regression.

### Batch 4 — Army Integration
- `PathfindingMovement`: AStarPathfinder → NavMeshPathfinder with tile A* fallback for dynamic obstacles on coarse meshes.
- `crossesUnwalkable()` validation detects obstacles placed after navmesh construction.
- All 143 pathfinding tests pass.

### Path Quality (TorchesAIE)
5 routes tested — path efficiency ratio 1.00–1.16 (nearly optimal). 51 wall-graze samples from DP simplification boundary effects (steering layer handles during movement).

## What remains — blocked on SC2

### TorchesAIE Validation (requires SC2 client)
1. Record NEW SC2 baselines on TorchesAIE via `PlaybookSC2RecorderTest` (army a-move playbooks, debug-kill enemies)
2. Modify `ArmyPositionDualRunTest` to use TorchesAIE terrain + PathfindingMovement (currently uses flat terrain intentionally)
3. Assert P95 ≤ 1.0 tile during 40-tile a-move (issue acceptance criterion)

### Follow-up issues filed
- #809 — Large-unit clearance-aware navmeshes (Ultralisk through narrow gaps)
- #810 — NavMesh path wall-graze from Douglas-Peucker simplification
- #811 — NavMesh rebuild on building placement for dynamic obstacle handling

## Key architecture decisions

- NavMeshPathfinder is a waypoint-producing service, not a MovementStrategy impl
- EmulatedGame owns the NavMesh (built in `setTerrainGrid`), shares with WorkerSimulation
- PathfindingMovement builds its own NavMesh or accepts pre-built via overloaded constructor
- Tile A* retained as fallback for coarse meshes with dynamic obstacles
- Design spec: `docs/specs/issue-798-pathfinding-route-divergence/2026-12-01-navmesh-pathfinder-design.md`
