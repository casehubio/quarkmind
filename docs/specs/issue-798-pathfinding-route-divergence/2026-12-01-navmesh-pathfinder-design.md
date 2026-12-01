# NavMesh Pathfinder — Design Spec

**Issue:** #798
**Branch:** issue-798-pathfinding-route-divergence
**Date:** 2026-12-01
**Scope:** Replace tile-based A* with navmesh pathfinder (CDT + funnel filter) for all units

## Problem

The EM's tile-based A* pathfinder produces significantly different routes from SC2's navmesh pathfinder on real terrain. On TorchesAIE:

| Scenario | P95 position error | Notes |
|----------|-------------------|-------|
| Flat terrain (200×200) | 3.60–5.08 tiles | 8 unit types, route difference only |
| TorchesAIE with tile A* | 3.3–26.5 tiles | A* routes diverge badly on real terrain |
| Post-arrival (flat) | 1.0–1.4 tiles | Speed is correct — routes differ |

The root cause is algorithmic: tile A* snaps to 8 directions through tile centres. SC2 uses navmesh A* with constrained Delaunay triangulation and funnel filtering, producing smooth any-angle paths along triangle corridors.

The CLAUDE.md design rule states: "No approximations. Replicate SC2's actual mechanisms." SC2 has one pathfinder for all units; the EM should too.

## SC2's Pathfinding Architecture

James Anhalt's GDC 2011 talk ("AI Navigation: It's Not a Solved Problem, Yet") confirmed SC2 uses:

1. **Constrained Delaunay Triangulation (CDT)** of walkable space → triangle mesh (navmesh)
2. **A* over triangle adjacency graph** → corridor of triangles from start to goal
3. **Funnel filter** → smooth, any-angle path through portal sequence

The "flow-field" attribution in the original issue title came from secondary sources that conflated StarCraft 2 with Supreme Commander 2 (#769 research corrected this).

Local obstacle avoidance is handled by a separate steering layer (already implemented in #769), not the global pathfinder.

## Design

### Stage 1 — NavMesh Construction (once per map)

Built from the existing pathgrid bitmap (160×208 for TorchesAIE, loaded via `MapTerrainCache`).

**Step 1: Contour tracing.** Walk the walkable/unwalkable boundary using Moore neighborhood tracing on the binary pathgrid. Produces polygon outlines: one outer boundary for the connected walkable region, plus inner boundaries (holes) for unwalkable islands.

TorchesAIE pathgrid analysis (160×208, 33,280 tiles):
- 1 connected walkable region (12,343 tiles, 37.1%)
- 16 interior holes (unwalkable islands: mineral lines, terrain features, 32–306 tiles each)
- 1 border-touching non-walkable region (map edges, 19,206 tiles)

The contour tracer traces the outer walkable boundary + 16 hole boundaries → feeds to JTS as `Polygon(outerRing, holeRings[])`.

**Step 2: Douglas-Peucker simplification.** Reduce vertex count (ε ≈ 0.25 tiles). The raw contour has one vertex per boundary tile edge — thousands of vertices for TorchesAIE. Simplification reduces this by ~70-80% while preserving passage widths (ε = 0.25 limits passage narrowing to 0.5 tiles total — 3-tile ramps remain ≥ 2.5 tiles). Post-simplification validation checks: no self-intersections, no walkable tiles excluded, no WALL tiles included. If validation fails, fall back to unsimplified contour for that region. Standard in navmesh generation (Recast uses this step).

**Step 3: CDT triangulation.** Feed simplified polygons to JTS `ConstrainedDelaunayTriangulator` (`org.locationtech.jts:jts-core` ≥ 1.19.0). Input: JTS `Polygon` geometry (outer boundary + holes). Output: `GeometryCollection` of triangles covering the walkable space. JTS's CDT preserves constraint edges exactly (no Steiner points), is actively maintained (LocationTech ecosystem), and takes standard `Geometry` input.

**Step 4: Triangle adjacency graph.** Build neighbor relationships by finding triangles that share edges. JTS returns a `GeometryCollection` of triangle `Polygon` objects — iterate pairs and check for shared edges to build the adjacency list. Store as: `Map<NavTriangle, List<Portal>>` where each `Portal` has the two shared-edge endpoints and the neighbor triangle.

**Step 5: Point location.** Build a spatial index (grid of triangle lists, or simple linear scan for the initial implementation) to answer "which triangle contains this point?" queries efficiently.

### Stage 2 — Path Query (per unit, per route change)

**Input:** start `Point2d`, goal `Point2d`
**Output:** `List<Point2d>` waypoints (smooth, any-angle path)

1. **Point location:** find the triangle containing `start` and the triangle containing `goal`
2. **A* over triangles:** search the adjacency graph from start-triangle to goal-triangle. Heuristic: straight-line Euclidean distance from current triangle centroid to the goal point (admissible). Edge cost: distance between portal midpoints × average `TerrainGrid.movementCost()` sampled along the portal-to-portal segment (RAMP tiles = 1.5×, all others = 1.0×). Portals whose midpoints are unwalkable (`TerrainGrid.isWalkable()` = false) are treated as impassable (infinite cost) — this handles dynamic obstacles (buildings) and temporary worker obstacles.
3. **Portal extraction:** from the A* result, extract the sequence of portals (shared edges) between successive triangles in the path.
4. **Funnel filter:** Simple Stupid Funnel Algorithm (Mikko Mononen's reference implementation). Walk the portal sequence maintaining a funnel defined by apex + left + right points. When the funnel crosses itself (detected by cross-product sign change), emit a waypoint at the apex and restart. Produces the shortest path that stays within the triangle corridor.

### Stage 3 — Movement (per tick)

Same as current `PathfindingMovement`:
- Waypoint queue per unit (`Deque<Point2d>`)
- Recompute path when target changes
- Advance toward current waypoint using `PhysicsEngine.moveOneLoop()` (acceleration, deceleration, collision)
- Pop waypoint when within arrival threshold

The navmesh path replaces the tile A* path; everything downstream (physics, collision, steering) is unchanged.

### Dynamic Obstacle Handling

The navmesh is static (computed once at map load), but dynamic obstacles (buildings) are handled by walkability checks during A* over the triangle adjacency graph:

1. Building placed → `TerrainGrid.markRectangularObstacle()` → cached paths invalidated (same as today)
2. On next path query, **A* over triangles checks each portal's walkability** via `TerrainGrid.isWalkable()` at the portal midpoint. Blocked portals are treated as impassable (infinite cost), forcing A* to find an alternative corridor around the building.
3. The funnel filter receives a valid, contiguous portal sequence and produces correct output.
4. Building destroyed → `TerrainGrid.clearRectangularObstacle()` → paths invalidated again

Portal walkability is checked during A*, **not** during funnel filtering. Skipping portals in the funnel corrupts the algorithm — the funnel requires a contiguous portal sequence. This same mechanism handles worker temporary obstacle marking (`markActiveMinersAsObstacles()`): TerrainGrid walkability changes are reflected in portal costs without modifying the navmesh topology.

### Unit Clearance

The initial navmesh is built at small-unit clearance (the pathgrid's native resolution). This is correct for most units (workers, Stalkers, Marines, Zerglings). Large units (Ultralisk, radius ~1.5) may receive paths through gaps they can't physically traverse — the existing collision resolution + `enforceWall` prevents them from walking through walls. Large-unit clearance-aware navmeshes are a follow-up issue, not in scope for #798.

## Architecture

```
io.quarkmind.domain/
  NavMesh.java              — Record: NavTriangles (from JTS Tri), point-location index
  NavMeshBuilder.java       — Contour trace → simplify → JTS CDT → NavMesh
  NavMeshPathfinder.java    — A* over triangles + funnel filter → List<Point2d>
  DouglasPeucker.java       — Polygon simplification (standalone utility)
  ContourTracer.java        — Binary grid → polygon boundaries
  AStarPathfinder.java      — RETAINED as fallback / comparison
```

All new classes in `domain/` are plain Java — no CDI, no Quarkus, no framework dependencies. This follows the existing code organisation rule.

**No `NavMeshMovement` class.** The navmesh pathfinder is a **waypoint-producing service**, not a `MovementStrategy` implementation. `MovementStrategy.advance()` is dead code in the unified physics path — `PhysicsEngine.moveOneLoop()` consumes waypoints from `PhysicsBody.waypoints()`. The integration point is `computeWaypoints()` feeding `PhysicsUnit.setWaypoints()` in `unifiedPhysicsTick()`.

This aligns with #629's plan to remove the `MovementStrategy` interface entirely and transform `PathfindingMovement` into a pure pathfinding service.

### Dependency

```xml
<dependency>
    <groupId>org.locationtech.jts</groupId>
    <artifactId>jts-core</artifactId>
    <version>1.19.0</version>
</dependency>
```

JTS (Java Topology Suite) is the standard Java geometry library. `ConstrainedDelaunayTriangulator` was added in 1.19.0 (2022). Actively maintained (LocationTech Eclipse Foundation). Already in the Maven cache. EDL/EPL dual-licensed.

### NavMesh record structure

```java
// JTS CDT API — use getTriangles() for pre-built adjacency:
//   ConstrainedDelaunayTriangulator cdt = new ConstrainedDelaunayTriangulator(polygon);
//   List<Tri> tris = cdt.getTriangles();
//   // Each Tri has getAdjacent(0,1,2) → O(1) neighbor lookup (pre-built)
//   // Each Tri has getCoordinate(0,1,2) → vertex coordinates
//   // Build NavMesh from Tri list in O(n) — no pair-matching needed

public record NavMesh(
    List<NavTriangle> triangles,
    // Point-location grid: coarse grid cells → candidate triangles
    NavTriangle[][] locationGrid,
    int gridCellSize,
    int width, int height
) {
    public NavTriangle locate(Point2d point) { ... }
}

public record NavTriangle(
    Point2d a, Point2d b, Point2d c,
    List<Portal> portals   // shared edges with neighbors
) {
    public boolean contains(Point2d p) { ... }
}

public record Portal(Point2d left, Point2d right, NavTriangle neighbor) {}
```

### Integration with existing systems

| System | Integration point | Change |
|--------|------------------|--------|
| `EmulatedGame` | `unifiedPhysicsTick()` | Call `NavMeshPathfinder.findPath()` instead of `PathfindingMovement.computeWaypoints()` for army waypoints |
| `WorkerSimulation` | Internal `pathfinder` field | Replace `AStarPathfinder` instance with `NavMeshPathfinder` — workers call `findPath()` directly in `setTargetWithPath()` |
| `PhysicsEngine` | None | Unchanged — consumes waypoints from `PhysicsBody.waypoints()` |
| `TerrainGrid` | Input to `NavMeshBuilder` | Read-only — pathgrid data feeds contour tracing |
| Steering (#769) | None | Unchanged — steering is local avoidance, orthogonal to global routing |
| Building obstacles | `TerrainGrid.markRectangularObstacle()` | Unchanged — navmesh is static; buildings affect TerrainGrid; path invalidation triggers re-query; A* checks portal walkability against TerrainGrid |

## Experiment Plan

**Phase 1 — Build the navmesh pathfinder:**
- Implement `ContourTracer`, `DouglasPeucker`, `NavMeshBuilder`, `NavMeshPathfinder`, `NavMeshMovement`
- Unit tests on synthetic grids: flat, single obstacle, L-shaped corridor
- Unit test on TorchesAIE pathgrid: contour extraction, triangle count, path queries

**Phase 2 — Army validation on TorchesAIE (the decisive experiment):**
- Record NEW SC2 baselines on TorchesAIE terrain (debug-kill enemies, spawn + a-move) via `PlaybookSC2RecorderTest`
- Run `ArmyPositionDualRunTest` with navmesh on TorchesAIE terrain (NOT flat — existing baselines use flat terrain and don't test the navmesh)
- Target: P95 ≤ 1.0 tile during 40-tile a-move (issue acceptance criterion)
- Compare navmesh path distances vs SC2 `RequestQueryPathing` distances for sanity checking

**Phase 3 — Worker validation:**
- Wire `NavMeshMovement` into `WorkerSimulation` behind a config switch
- Run existing economy calibration baselines with navmesh vs tile A*
- Compare: walk-to-patch distances, walk-to-base distances, mineral rates, cycle times
- Run against SC2 baselines (dual-run): mineral delivery timing, per-tick positions
- Use `RequestQueryPathing` to compare navmesh path distances vs SC2 path distances for sanity checking (not route shape validation)

**Phase 4 — Commit:**
- Based on Phase 2+3 results: make navmesh the single pathfinder
- Update `PathfindingMovement` → `NavMeshMovement` as default `MovementStrategy`
- Retain `AStarPathfinder` for fallback and historical comparison tests

## Acceptance Criteria

| Criterion | Target | Measurement |
|-----------|--------|-------------|
| Army position P95 | ≤ 1.0 tile | ArmyPositionDualRunTest on TorchesAIE, 40-tile a-move, 8 unit types |
| Worker economy accuracy | No regression | Existing calibration baselines: walk distances ±10% of SC2 profiler |
| Path distance accuracy | ±10% of SC2 | RequestQueryPathing for same start/end points |
| Navmesh construction time | < 1 second | TorchesAIE 160×208 pathgrid |

## Risks

**JTS CDT input sensitivity:** JTS `ConstrainedDelaunayTriangulator` internally uses `PolygonHoleJoiner` to merge holes into the outer ring before triangulation. If the contour tracer produces overlapping boundaries or degenerate edges, `PolygonHoleJoiner` may fail. Mitigation: validate polygon winding, deduplicate vertices, and check for self-intersections before CDT.

**Triangle count on complex terrain:** TorchesAIE has irregular boundaries. Douglas-Peucker reduces vertices but the final triangle count depends on terrain complexity. If too many triangles, A* over the graph may be slower than expected. Mitigation: measure triangle count and A* time; adjust ε if needed.

**Worker economy regression:** Switching pathfinders may change walk distances enough to regress the carefully calibrated economy accuracy. Mitigation: Phase 2 experiments compare directly before committing. The existing tile A* remains available as fallback.

**Edge cases at map boundaries:** Units spawning outside the navmesh (map edges, behind buildings) need fallback behavior. Mitigation: `NavMeshPathfinder.findPath()` returns empty list if either start or goal is outside the navmesh; `NavMeshMovement.advance()` falls back to direct movement for nearby targets (same as current `PathfindingMovement`).

## References

- [GDC 2011 — "AI Navigation: It's Not a Solved Problem, Yet"](https://www.gdcvault.com/play/1012369/) — James Anhalt confirms SC2 navmesh architecture
- [How to RTS pathing review](https://howtorts.github.io/2014/01/06/pathing-literature-review.html) — SC2 pathfinding literature review
- [jdxdev blog — RTS Pathfinding 2: Dynamic Navmesh with CDT](https://www.jdxdev.com/blog/2021/07/06/rts-pathfinding-2-dynamic-navmesh-with-constrained-delaunay-triangles/) — CDT navmesh for RTS games
- [Simple Stupid Funnel Algorithm — Digesting Duck](http://digestingduck.blogspot.com/2010/03/simple-stupid-funnel-algorithm.html) — Reference funnel filter implementation
- [2D Navmesh Pathfinding — gabdube](https://gabdube.github.io/articles/navmesh_pathfinding/navmesh_pathfinding.html) — Interactive navmesh pathfinding tutorial
- [JTS ConstrainedDelaunayTriangulator](https://locationtech.github.io/jts/javadoc/org/locationtech/jts/triangulate/polygon/ConstrainedDelaunayTriangulator.html) — JTS CDT (since 1.19.0)
- [JTS Polygon Triangulation blog post](http://lin-ear-th-inking.blogspot.com/2021/11/jts-polygon-triangulation-at-last.html) — CDT design rationale
- docs/specs/issue-769-flow-field-worker-pathfinding/decisions.md — Prior research confirming SC2 uses navmesh, not flow fields
- docs/sc2-physics-constants.md §Steering avoidance model — Existing local steering layer
- AStarPathfinder.java — Current tile-based pathfinder being replaced
- PathfindingMovement.java — Current MovementStrategy implementation
- TerrainGrid.java — Pathgrid data structure (input to navmesh construction)
- MapTerrainCache.java — Pathgrid loading/caching
- ArmyPositionDualRunTest.java — Existing dual-run position comparison test
