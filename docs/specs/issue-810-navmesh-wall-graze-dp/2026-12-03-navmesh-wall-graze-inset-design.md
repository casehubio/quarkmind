# NavMesh Wall-Graze Elimination via Polygon Inset — Design Spec

**Issue:** #810
**Branch:** issue-810-navmesh-wall-graze-dp
**Date:** 2026-12-03
**Scope:** Eliminate wall-grazing paths from NavMesh pathfinder by insetting the walkable polygon before CDT triangulation

## Problem

The NavMesh pathfinder (#798) uses Douglas-Peucker simplification (ε=0.25) to reduce contour vertex count before CDT triangulation. The simplified polygon boundary can deviate up to 0.25 tiles from the actual walkable/unwalkable boundary. The funnel filter produces optimal paths within the triangle corridor, but these paths can graze unwalkable tiles that fall within the DP deviation band.

On TorchesAIE, 5 test routes show 51 wall-graze samples across ~427 tiles of total path length. The Marauder `aligned-1` unit gets stuck at (47.52, 96.15) — tile (47,96) is a wall — because the navmesh funnel routes close enough for the physics engine to push the unit into the wall.

The `crossesUnwalkable` safety net (#814, 0.5-tile clearance margin) catches path-grazing and falls back to tile A*, but this defeats the purpose of the navmesh pathfinder (tile A* produces worse routes).

**Goal:** Reduce wall-graze samples on TorchesAIE routes from 51 to ≤ 19 via polygon inset. The remaining 19 are diagonal staircase corner clips caused by `enforceWall`'s `(int)` tile truncation — a point inside the inset navmesh that truncates to a wall tile. Full zero-graze requires replacing tile truncation with navmesh containment as the walkability authority (#819), which depends on a spatial index for `NavMesh.locate()` (#813).

## Design

### Approach: Polygon Inset

Shrink the walkable polygon boundary inward by 0.5 tiles using JTS `Geometry.buffer(-0.5)` before CDT triangulation. This guarantees navmesh triangles never extend to within 0.5 tiles of a wall tile. The funnel filter produces paths entirely within the shrunk polygon — paths can't graze walls because the walkable area has a built-in buffer.

This is the standard technique in game navigation. Recast/Detour (the industry-standard navmesh library) uses agent-radius erosion as its first step in navmesh generation.

### Pipeline Change

**Before:**
```
ContourTracer.trace(grid) → DouglasPeucker.simplify(contour, ε) → JTS CDT → NavMesh
```

**After:**
```
ContourTracer.trace(grid) → DouglasPeucker.simplify(contour, ε) → JTS buffer(-0.5, quadrantSegments=1) → JTS CDT → NavMesh
```

DP simplification runs first, reducing the staircase contour (~500 vertices on TorchesAIE) to ~50 vertices. JTS buffer then operates on this cleaner polygon, substantially reducing degenerate geometry risk (fewer concave corners for arc generation) and improving numerical stability. `quadrantSegments=1` produces minimal arc vertices at corners (one line segment per 90° arc), keeping the CDT input clean.

### Implementation in NavMeshBuilder

The change is localised to `NavMeshBuilder.build()`. After DP simplification of each contour (outer + holes), apply JTS negative buffer before creating the JTS Polygon for CDT:

1. Convert simplified `List<Point2d>` to JTS `Polygon`
2. Call `polygon.buffer(-0.5, new BufferParameters(1))` — 1 = quadrantSegments
3. Validate result: skip empty geometries, handle `MultiPolygon` by treating each component separately
4. Extract outer ring and hole rings from the buffered geometry
5. Feed to CDT as before

### Clearance Geometry

The 0.5-tile inset is sized for center-of-unit clearance, not body-radius clearance. The emulated physics model (`enforceWall`) checks only the unit center position against the tile grid — collision radii are used exclusively for unit-to-unit physics. With the inset:

- Contour vertices are at tile centers (x+0.5, y+0.5) — 0.5 tiles from the tile boundary
- DP may deviate up to ε=0.25 from the contour
- Buffer adds 0.5 tiles of inward clearance
- Minimum clearance from wall tile boundary: 0.5 − 0.25 + 0.5 = 0.75 tiles (worst case at a DP deviation point)

This keeps unit centers well inside walkable tiles. Units may visually overlap wall tiles (body extends past tile boundary), but `enforceWall` won't block their movement. Per-unit-type NavMeshes with body-radius erosion are unnecessary for the emulated game's calibration purpose.

### Passage Narrowing

The inset narrows passages by 1.0 tile total (0.5 from each side). TorchesAIE's narrowest passages (ramps) are ~3 tiles wide, leaving ~2 tiles usable after inset. Passages narrower than 1.0 tile after inset disappear — this is correct behaviour, as units can't physically traverse passages that narrow.

### Safety Net: crossesUnwalkable

`crossesUnwalkable` in `PathfindingMovement` is retained as a safety net:

1. **Terrain paths:** Expected to never trigger after polygon inset. If it does trigger, the inset geometry has a defect. Add warn-level logging when `crossesUnwalkable` triggers post-inset to surface these cases.
2. **Building paths:** The NavMesh is static (built once at map load). Buildings placed during gameplay modify `TerrainGrid` but not the NavMesh. `crossesUnwalkable` detects paths through building-occupied tiles and falls back to A*. This is acceptable until NavMesh rebuild on building placement (#811) is implemented.

### What Does NOT Change

| Component | Why unchanged |
|-----------|--------------|
| `ContourTracer` | Contour tracing is correct — produces exact tile boundaries |
| `DouglasPeucker` | DP simplification is correct — still needed for vertex reduction |
| `NavMeshPathfinder` | A* over triangles + funnel filter — unchanged, operates on whatever NavMesh is provided |
| `PathfindingMovement` | Waypoint consumption, `crossesUnwalkable` safety net — unchanged |
| `PhysicsEngine` | Movement physics, collision — unchanged |
| `enforceWall` | Hard physics backstop — unchanged |

## Testing

### Acceptance Test

Modify `NavMeshPathfinderTest.torchesAIE_multipleRoutes_pathQuality()` to assert zero wall-crossing samples:

```java
assertEquals(0, totalWallCrossings,
    "Inset navmesh should produce zero wall-crossing paths");
```

Currently this test prints 51 wall-crossing samples as diagnostic output. After the fix, the assertion enforces zero.

### Unit Tests

1. **NavMeshBuilder inset test:** Build navmesh with inset on a synthetic grid with known wall boundaries. Assert all triangle vertices are ≥ 0.5 tiles from any wall tile.
2. **Passage narrowing test:** Build navmesh with a 2-tile-wide passage. Assert the passage still exists after 0.5-tile inset (1 tile remaining). Build with a 0.5-tile passage — assert it disappears (no triangles span it).
3. **Buffer degenerate geometry test:** Build navmesh on TorchesAIE pathgrid. Assert non-zero triangle count. Assert no triangles have zero area (degenerate slivers).

### Regression

Run existing tests to verify no regression:
- `NavMeshPathfinderTest` — all existing path quality tests
- `NavMeshBuilderTest` — mesh construction tests
- `PathfindingMovementTest` — movement and fallback tests
- `ArmyPositionDualRunTest` (benchmark profile) — position accuracy against SC2 baselines

## References

- NavMeshBuilder.java — current pipeline implementation
- NavMeshPathfinder.java — funnel filter and A* over triangles
- PathfindingMovement.java:109-123 — crossesUnwalkable with 0.5-tile clearance
- EmulatedGame.java:461-470 — enforceWall center-only check
- .notes/queue/810-navmesh-wall-graze/WORK-NOTES.md — Marauder stuck at (47,96) evidence
- docs/specs/issue-798-pathfinding-route-divergence/2026-12-01-navmesh-pathfinder-design.md — NavMesh architecture
- Recast/Detour — industry standard agent-radius erosion in navmesh generation
- JTS Geometry.buffer() — negative buffer = polygon inset
- docs/protocols/sc2data-spatial-constants-require-calibration.md — spatial constants calibration protocol
