# enforceWall NavMesh Containment — Design Spec

**Issue:** #819
**Branch:** issue-819-enforcwall-navmesh-contain

## Problem

`enforceWall` in `EmulatedGame` uses `(int)` truncation to map continuous positions to tile coordinates for walkability checks. A position inside the inset navmesh (genuinely walkable) can truncate to a diagonal wall tile and be falsely blocked. After #810 (polygon inset), 19 of the original 51 wall-graze samples remain on TorchesAIE — all diagonal staircase corner clips from this truncation.

The same truncation exists in `crossesUnwalkable` in `PathfindingMovement`, where it causes false wall-graze detection that triggers unnecessary A* fallback.

## Design

### Single walkability authority

The navmesh becomes the sole walkability authority for movement. A point inside a navmesh triangle is walkable; a point outside is not. This replaces two separate checks (tile-based terrain + rectangle-based building footprint) with one containment test.

The navmesh already excludes both terrain walls and building footprints — buildings mark obstacles on the `TerrainGrid`, and the navmesh is built from the terrain grid's walkability state.

### Changes

#### 1. `EmulatedGame.enforceWall()` (EmulatedGame.java:471)

Use navmesh as a **relaxation** of the tile-based check. When a tile truncates to WALL but `navMesh.locate()` says the position is inside a triangle, override the false positive — the position is walkable. Building footprint checks retained as a precision backstop (the navmesh polygon boundary doesn't perfectly align with building footprints at corners due to Douglas-Peucker simplification).

```java
// BEFORE
if (terrainGrid != null) {
    int tx = (int) proposed.x();
    int ty = (int) proposed.y();
    if (terrainGrid.heightAt(tx, ty) == TerrainGrid.Height.WALL) { ... block ... }
}
for (var bldg : friendly.buildings()) { ... insideFootprint ... }
for (var bldg : enemy.buildings()) { ... insideFootprint ... }

// AFTER
if (terrainGrid != null) {
    int tx = (int) proposed.x();
    int ty = (int) proposed.y();
    if (terrainGrid.heightAt(tx, ty) == TerrainGrid.Height.WALL) {
        if (navMesh == null || navMesh.locate(proposed) == null) { ... block ... }
        // Inside navmesh but tile truncates to wall — false positive, allow
    }
}
for (var bldg : friendly.buildings()) { ... insideFootprint ... }
for (var bldg : enemy.buildings()) { ... insideFootprint ... }
```

**Design note:** Pure navmesh containment (replacing both terrain and building checks with a single `locate() == null`) was attempted but rejected. The navmesh polygon boundary has precision gaps at two levels: (1) building footprint edges where Douglas-Peucker simplification shifts vertices, and (2) polygon boundaries where simplification doesn't perfectly cover all walkable tiles. The relaxation approach addresses the actual problem (diagonal staircase corner false positives) without introducing new false negatives.

#### 2. `EmulatedGame.navMesh` rebuild on building events (EmulatedGame.java:448-464)

Add navmesh rebuild in `registerBuildingObstacle()` and `clearBuildingObstacle()` after the terrain grid update:

```java
void registerBuildingObstacle(Building bldg) {
    if (terrainGrid == null) {return;}
    // ... existing markRectangularObstacle ...
    this.navMesh = NavMeshBuilder.build(terrainGrid);
    movementStrategy.rebuildMeshes();
}
```

Same pattern for `clearBuildingObstacle()`. Building events are infrequent (10-20 per game), so eager rebuild is acceptable.

#### 3. `NavMeshPathfinder.mesh()` accessor (NavMeshPathfinder.java)

Add a public accessor to expose the navmesh:

```java
public NavMesh mesh() { return mesh; }
```

This lets `PathfindingMovement` access the navmesh for containment checks without duplicating the reference.

#### 4. `PathfindingMovement.crossesUnwalkable()` (PathfindingMovement.java:119)

Replace tile-sampling with navmesh containment:

```java
// BEFORE
private boolean crossesUnwalkable(Point2d start, List<Point2d> path) {
    // ... tile sampling with isNearUnwalkable/isWall ...
}

// AFTER
private boolean crossesUnwalkable(Point2d start, List<Point2d> path) {
    NavMesh mesh = pathfinder.mesh();
    Point2d prev = start;
    for (Point2d wp : path) {
        double dx = wp.x() - prev.x(), dy = wp.y() - prev.y();
        double dist = Math.sqrt(dx * dx + dy * dy);
        int steps = Math.max(1, (int) dist);
        for (int s = 1; s <= steps; s++) {
            double t = (double) s / steps;
            Point2d sample = new Point2d(
                (float) (prev.x() + t * dx),
                (float) (prev.y() + t * dy));
            if (mesh.locate(sample) == null) return true;
        }
        prev = wp;
    }
    return false;
}
```

Remove `isNearUnwalkable()` and `isWall()` — no longer needed.

#### 5. `PathfindingMovement.rebuildMeshes()` override

Override the default no-op to rebuild the pathfinder's navmesh:

```java
@Override
public void rebuildMeshes() {
    this.pathfinder = new NavMeshPathfinder(NavMeshBuilder.build(grid), grid);
    invalidateAllPaths();
}
```

Note: `pathfinder` changes from `final` to mutable. This matches `ClearancePathfindingMovement`'s pattern.

#### 6. Test changes

**`NavMeshPathfinderTest.torchesAIE_multipleRoutes_pathQuality`:** Replace tile truncation wall-crossing check with `mesh.locate(point) != null`. Assert `totalWallCrossings <= 10` (down from 19 with tile truncation; 10 remaining are genuine concave boundary clips where funnel-filtered path segments exit the navmesh).

**`ArmyPositionDualRunTest.marauderNavMeshTorchesAIE`:** Remove `@Disabled` annotation.

### What stays unchanged

- `insideFootprint()` method — still used in `enforceWall` as a building collision backstop and elsewhere (targeting, collision queries). Not deleted.
- Building obstacle registration on `TerrainGrid` — the terrain grid is the source of truth for navmesh construction. Buildings still mark/clear obstacles there.
- `ClearancePathfindingMovement` — already rebuilds meshes on building events.
- Worker pathfinding — uses `NavMeshPathfinder` directly, not `enforceWall`.

### Edge cases

**No terrain grid:** When `terrainGrid == null`, `navMesh` is also null. The `enforceWall` check skips (returns `proposed`), same as before.

**Position exactly on navmesh boundary:** `NavTriangle.contains()` uses sign-based containment that includes edge points (returns true when all signs are same or zero). Points on shared edges between triangles will match at least one triangle.

**Physics engine interaction:** `PhysicsEngine` applies its own collision resolution before `enforceWall`. The `enforceWall` call after physics writeback (lines 427, 435) acts as a final backstop — if physics pushes a unit outside the navmesh, `enforceWall` reverts it.

## References

- EmulatedGame.java:471-495 — current enforceWall implementation
- PathfindingMovement.java:119-146 — current crossesUnwalkable/isNearUnwalkable/isWall
- NavMesh.java:108-123 — SpatialIndex.locate with grid-based O(1) lookup
- NavMeshBuilder.java — Constrained Delaunay Triangulation from TerrainGrid
- ClearancePathfindingMovement.java:102-108 — rebuildMeshes pattern
- EmulatedGame.java:448-464 — registerBuildingObstacle/clearBuildingObstacle
- NavMeshPathfinderTest.java:88-153 — wall-crossing quality test
- ArmyPositionDualRunTest.java:213 — disabled marauder test
- Issue #810 — polygon inset (reduced wall-graze from 51 to 19)
- Issue #813 — spatial index (implemented in NavMesh.SpatialIndex)
