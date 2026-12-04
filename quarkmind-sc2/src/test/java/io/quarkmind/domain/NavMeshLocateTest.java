package io.quarkmind.domain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NavMeshLocateTest {

    @Test
    void locateMatchesBruteForceOnFlatGrid() {
        NavMesh mesh = NavMeshBuilder.build(TerrainGrid.flatMap(20, 20));
        for (float x = 0.5f; x < 20; x += 1.0f) {
            for (float y = 0.5f; y < 20; y += 1.0f) {
                Point2d p = new Point2d(x, y);
                NavMesh.NavTriangle expected = bruteForceLocate(mesh, p);
                NavMesh.NavTriangle actual = mesh.locate(p);
                assertEquals(expected, actual,
                    "Mismatch at (" + x + ", " + y + ")");
            }
        }
    }

    @Test
    void locateMatchesBruteForceWithObstacles() {
        TerrainGrid grid = TerrainGrid.flatMap(20, 20);
        for (int x = 8; x < 12; x++)
            for (int y = 8; y < 12; y++)
                grid.markObstacle(x, y);
        NavMesh mesh = NavMeshBuilder.build(grid);

        assertNull(mesh.locate(new Point2d(10, 10)));
        for (float x = 0.5f; x < 20; x += 0.5f) {
            for (float y = 0.5f; y < 20; y += 0.5f) {
                Point2d p = new Point2d(x, y);
                NavMesh.NavTriangle expected = bruteForceLocate(mesh, p);
                NavMesh.NavTriangle actual = mesh.locate(p);
                assertEquals(expected, actual,
                    "Mismatch at (" + x + ", " + y + ")");
            }
        }
    }

    @Test
    void locateMatchesBruteForceOnTorchesAIE() {
        var opt = io.quarkmind.sc2.replay.MapTerrainCache.loadFromClasspath("terrain/Torches AIE.pathgrid");
        assertTrue(opt.isPresent());
        NavMesh mesh = NavMeshBuilder.build(opt.get());
        assertTrue(mesh.triangles().size() > 100);

        for (float x = 5; x < mesh.width() - 5; x += 5.0f) {
            for (float y = 5; y < mesh.height() - 5; y += 5.0f) {
                Point2d p = new Point2d(x, y);
                NavMesh.NavTriangle expected = bruteForceLocate(mesh, p);
                NavMesh.NavTriangle actual = mesh.locate(p);
                assertEquals(expected, actual,
                    "Mismatch at (" + x + ", " + y + ")");
            }
        }
    }

    @Test
    void locatePerformanceOnTorchesAIE() {
        var opt = io.quarkmind.sc2.replay.MapTerrainCache.loadFromClasspath("terrain/Torches AIE.pathgrid");
        assertTrue(opt.isPresent());
        NavMesh mesh = NavMeshBuilder.build(opt.get());

        int lookups = 10_000;
        float step = (float) mesh.width() / 100f;
        // warmup
        for (int i = 0; i < lookups; i++) {
            mesh.locate(new Point2d((i * step) % mesh.width(), (i * step * 1.3f) % mesh.height()));
        }
        long start = System.nanoTime();
        for (int i = 0; i < lookups; i++) {
            mesh.locate(new Point2d((i * step) % mesh.width(), (i * step * 1.3f) % mesh.height()));
        }
        double totalMs = (System.nanoTime() - start) / 1e6;
        double perLookupUs = totalMs * 1000 / lookups;
        System.out.printf("locate: %d lookups in %.1f ms (%.2f µs/lookup)%n",
            lookups, totalMs, perLookupUs);
        assertTrue(totalMs < 100, "10k lookups should be under 100ms, was " + totalMs);
    }

    private static NavMesh.NavTriangle bruteForceLocate(NavMesh mesh, Point2d point) {
        for (NavMesh.NavTriangle t : mesh.triangles()) {
            if (t.contains(point)) return t;
        }
        return null;
    }
}
