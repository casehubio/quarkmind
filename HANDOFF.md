# Handoff — issue-798-pathfinding-route-divergence

## Branch state

On `issue-798-pathfinding-route-divergence`. Clean working tree. All 3557 tests pass (2 pre-existing failures: PhysicsUnitTest, DroolsDominanceWeightStrategyTest — unrelated to this branch).

## What was built (Batches 1-4 complete)

### Batch 1 — NavMesh Construction Pipeline
- `ContourTracer` — binary pathgrid → polygon boundaries (outer + holes). TorchesAIE: 1 outer, 16 holes.
- `DouglasPeucker` — polygon simplification. TorchesAIE outer: 904 → 417 vertices (54% reduction at ε=0.25).
- `NavMeshBuilder` + `NavMesh` — JTS CDT integration. TorchesAIE: 708 triangles in 45ms. Pre-built adjacency via `Tri.getAdjacent()`.

### Batch 2 — NavMesh Pathfinder
- `NavMeshPathfinder` — A* over triangle adjacency graph + Simple Stupid Funnel Algorithm. Portal walkability checks (dynamic obstacles). Ramp cost multiplier. TorchesAIE cross-map: 59 smooth waypoints.

All 4 new classes in `io.quarkmind.domain/` (plain Java, no CDI). JTS jts-core 1.19.0 added as dependency.

### Batch 3 — Worker Integration
- `WorkerSimulation` field changed from `AStarPathfinder` to `NavMeshPathfinder`
- `EmulatedGame.setTerrainGrid()` builds NavMesh via `NavMeshBuilder.build(grid)` and creates `NavMeshPathfinder`, passes to `WorkerSimulation.setPathfinder()`
- Removed `AStarPathfinder.smoothPath()` call — navmesh funnel filter produces smooth paths directly
- All 251 economy tests pass (51 WorkerSimulation, 129 EmulatedGame, 19 playbook calibration, 52 dual-run calibration)

### Batch 4 — Army Integration
- `PathfindingMovement` field changed from `AStarPathfinder` to `NavMeshPathfinder`
- Builds NavMesh in constructor; overloaded constructor accepts pre-built NavMesh for sharing
- Fallback to tile A* when navmesh path is empty OR crosses unwalkable tiles (dynamic building obstacles on coarse meshes)
- `crossesUnwalkable()` validation walks segment samples between waypoints to detect obstacles placed after navmesh construction
- All 143 pathfinding tests pass (ArmyPathAroundBuildingTest, ResourceObstacleTest, PathfindingMovementTest, EmulatedGameTest)

## What remains

### TorchesAIE Validation (requires SC2)
- Record NEW SC2 baselines on TorchesAIE via `PlaybookSC2RecorderTest`
- Run `ArmyPositionDualRunTest` with navmesh on TorchesAIE terrain
- Target: P95 ≤ 1.0 tile during 40-tile a-move (issue acceptance criterion)

### Follow-up issues to file
- Large-unit clearance-aware navmeshes (Ultralisk through narrow gaps)
- Ramp cost handling verification on TorchesAIE routes
- Remove tile A* fallback once navmesh handles dynamic obstacles natively (rebuild navmesh on building placement)

## Key architecture decisions

- NavMeshPathfinder is a **waypoint-producing service**, not a MovementStrategy impl
- EmulatedGame owns the NavMesh (built in `setTerrainGrid`), shares it with WorkerSimulation
- PathfindingMovement builds its own NavMesh in constructor (or accepts pre-built via overloaded constructor)
- Dynamic obstacles: portal walkability checked during A* over triangles + path validation fallback for coarse meshes
- Tile A* retained as fallback for edge cases (small grids, dynamic obstacles spanning full portal corridors)

## Design spec

`docs/specs/issue-798-pathfinding-route-divergence/2026-12-01-navmesh-pathfinder-design.md`
