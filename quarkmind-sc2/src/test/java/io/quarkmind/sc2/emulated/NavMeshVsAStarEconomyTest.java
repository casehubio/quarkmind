package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.AStarPathfinder;
import io.quarkmind.domain.NavMesh;
import io.quarkmind.domain.NavMeshBuilder;
import io.quarkmind.domain.NavMeshPathfinder;
import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.Resource;
import io.quarkmind.domain.TerrainGrid;
import io.quarkmind.domain.Race;
import io.quarkmind.sc2.playbook.CalibrationBaseline;

import io.quarkmind.sc2.replay.MapTerrainCache;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Compares NavMesh funnel paths vs tile A* paths for worker economy routes,
 * and measures the economy impact of the NavMesh pathfinder on mineral income.
 *
 * Refs #815
 */
@Tag("diagnostic")
class NavMeshVsAStarEconomyTest {

    private static final int TICKS = 305;

    private static final double NEARBY_RADIUS = 15.0;

    @Test
    void pathDistanceComparison() {
        var terrainOpt = MapTerrainCache.loadFromClasspath("terrain/Torches AIE.pathgrid");
        assertTrue(terrainOpt.isPresent(), "TorchesAIE pathgrid required");
        TerrainGrid terrain = terrainOpt.get();

        CalibrationBaseline baseline = loadBaseline("calibration/cal-mineral-baseline-12w.json");
        float[] basePos = baseline.basePosition();
        Point2d base = new Point2d(basePos[0], basePos[1]);

        AStarPathfinder astar = new AStarPathfinder();
        NavMesh navMesh = NavMeshBuilder.build(terrain);
        NavMeshPathfinder navmesh = new NavMeshPathfinder(navMesh, terrain);

        System.out.println("=== NavMesh vs A* Path Distance Comparison (Refs #815) ===");
        System.out.printf("Base: (%.1f, %.1f), nearby radius: %.0f%n%n", base.x(), base.y(), NEARBY_RADIUS);

        System.out.printf("%-6s | %-15s | %-6s | %-10s | %-10s | %-10s | %-8s | %-5s%n",
            "Patch", "Position", "Dist", "Euclidean", "A*", "NavMesh", "NM/A*", "NMok");
        System.out.println("-".repeat(90));

        double totalEuclid = 0, totalAstar = 0, totalNavmesh = 0;
        int nearbyCount = 0, nmFailCount = 0;

        for (int i = 0; i < baseline.mineralPatches().size(); i++) {
            var mp = baseline.mineralPatches().get(i);
            Point2d patchPos = new Point2d(mp.x(), mp.y());
            double dist = base.distanceTo(patchPos);
            if (dist > NEARBY_RADIUS) continue;

            nearbyCount++;

            Point2d mineTarget = WorkerSimulation.edgePoint(patchPos, base, WorkerSimulation.MINERAL_PATCH_RADIUS);
            Point2d depositTarget = WorkerSimulation.edgePoint(base, patchPos, WorkerSimulation.TOWN_HALL_RADIUS);

            double euclidRT = mineTarget.distanceTo(depositTarget) * 2;

            List<Point2d> astarToMine = astar.findPath(terrain, depositTarget, mineTarget);
            List<Point2d> astarSmoothed = AStarPathfinder.smoothPath(astarToMine, terrain);
            List<Point2d> astarToBase = astar.findPath(terrain, mineTarget, depositTarget);
            List<Point2d> astarToBaseSmoothed = AStarPathfinder.smoothPath(astarToBase, terrain);
            double astarRT = pathLength(depositTarget, astarSmoothed) + pathLength(mineTarget, astarToBaseSmoothed);

            List<Point2d> nmToMine = navmesh.findPath(depositTarget, mineTarget);
            List<Point2d> nmToBase = navmesh.findPath(mineTarget, depositTarget);
            boolean nmValid = !nmToMine.isEmpty() && !nmToBase.isEmpty();
            double nmRT = nmValid ? pathLength(depositTarget, nmToMine) + pathLength(mineTarget, nmToBase) : 0;
            if (!nmValid) nmFailCount++;

            totalEuclid += euclidRT;
            totalAstar += astarRT;
            if (nmValid) totalNavmesh += nmRT;

            System.out.printf("%-6d | (%5.1f, %5.1f) | %5.1f | %10.2f | %10.2f | %10s | %8s | %-5s%n",
                i, mp.x(), mp.y(), dist, euclidRT, astarRT,
                nmValid ? String.format("%.2f", nmRT) : "FAIL",
                nmValid && astarRT > 0 ? String.format("%+.1f%%", (nmRT - astarRT) / astarRT * 100) : "—",
                nmValid ? "yes" : "NO");
        }

        System.out.println("-".repeat(90));
        int nmSuccessCount = nearbyCount - nmFailCount;
        System.out.printf("%nNearby patches: %d, NavMesh valid: %d, NavMesh failures: %d%n",
            nearbyCount, nmSuccessCount, nmFailCount);

        if (nmSuccessCount > 0) {
            System.out.printf("Avg round-trip (valid paths only):  Euclidean=%.2f  A*=%.2f  NavMesh=%.2f%n",
                totalEuclid / nearbyCount, totalAstar / nearbyCount, totalNavmesh / nmSuccessCount);
            double nmAvg = totalNavmesh / nmSuccessCount;
            double astarAvg = totalAstar / nearbyCount;
            System.out.printf("NavMesh vs A* avg: %+.1f%%%n", (nmAvg - astarAvg) / astarAvg * 100);
        }

        System.out.printf("%nNavMesh failures mean the edge-point falls outside walkable triangles.%n");
        System.out.printf("WorkerSimulation falls back to straight-line targeting for these paths.%n");
    }

    @Test
    void economyImpactComparison() {
        var terrainOpt = MapTerrainCache.loadFromClasspath("terrain/Torches AIE.pathgrid");
        assertTrue(terrainOpt.isPresent(), "TorchesAIE pathgrid required");
        TerrainGrid terrain = terrainOpt.get();

        String[] baselineFiles = {
            "calibration/cal-mineral-baseline-12w.json",
            "calibration/cal-mineral-saturated-16w.json",
        };
        String[] labels = {"12w", "16w"};

        System.out.println("\n=== Economy Impact: NavMesh vs Straight-line (Refs #815) ===");
        System.out.printf("%-6s | %-10s | %-10s | %-10s | %-10s | %-8s%n",
            "Config", "SC2 min", "NavMesh", "No-path", "NM-NP", "NM/SC2");
        System.out.println("-".repeat(70));

        for (int b = 0; b < baselineFiles.length; b++) {
            CalibrationBaseline baseline = loadBaseline(baselineFiles[b]);
            int sc2Final = baseline.snapshots().get(baseline.snapshots().size() - 1).minerals();

            int nmMinerals = runEconomy(terrain, baseline, true);
            int npMinerals = runEconomy(terrain, baseline, false);

            System.out.printf("%-6s | %10d | %10d | %10d | %+10d | %+7.1f%%%n",
                labels[b], sc2Final, nmMinerals, npMinerals,
                nmMinerals - npMinerals,
                (nmMinerals - sc2Final) * 100.0 / sc2Final);
        }

        System.out.println("\nNavMesh = current pathfinder; No-path = straight-line (pre-navmesh fallback)");
        System.out.println("NM-NP = mineral delta from pathfinder wiring; NM/SC2 = navmesh accuracy vs real SC2");
    }

    @Test
    void perTickMineralTrace() {
        var terrainOpt = MapTerrainCache.loadFromClasspath("terrain/Torches AIE.pathgrid");
        assertTrue(terrainOpt.isPresent(), "TorchesAIE pathgrid required");
        TerrainGrid terrain = terrainOpt.get();

        CalibrationBaseline baseline = loadBaseline("calibration/cal-mineral-baseline-12w.json");

        int[] nmMinerals = new int[TICKS];
        int[] npMinerals = new int[TICKS];
        int[] sc2Minerals = new int[TICKS];

        // NavMesh run
        EmulatedGame nmGame = createGame(terrain, baseline, true);
        for (int t = 0; t < TICKS; t++) {
            nmMinerals[t] = (int) nmGame.snapshot().minerals();
            nmGame.tick();
        }

        // Straight-line run
        EmulatedGame npGame = createGame(terrain, baseline, false);
        for (int t = 0; t < TICKS; t++) {
            npMinerals[t] = (int) npGame.snapshot().minerals();
            npGame.tick();
        }

        // SC2 baseline
        for (int t = 0; t < TICKS; t++) {
            sc2Minerals[t] = baseline.snapshots().get(t).minerals();
        }

        System.out.println("\n=== Per-tick Mineral Trace: 12w (Refs #815) ===");
        System.out.printf("%-6s | %-8s | %-8s | %-8s | %-8s | %-8s%n",
            "Tick", "SC2", "NavMesh", "No-path", "NM-SC2", "NP-SC2");

        int[] checkpoints = {0, 30, 61, 91, 122, 152, 183, 213, 244, 274, 304};
        for (int t : checkpoints) {
            if (t >= TICKS) continue;
            System.out.printf("%-6d | %8d | %8d | %8d | %+8d | %+8d%n",
                t, sc2Minerals[t], nmMinerals[t], npMinerals[t],
                nmMinerals[t] - sc2Minerals[t],
                npMinerals[t] - sc2Minerals[t]);
        }

        int finalNmDelta = nmMinerals[TICKS - 1] - sc2Minerals[TICKS - 1];
        int finalNpDelta = npMinerals[TICKS - 1] - sc2Minerals[TICKS - 1];
        int nmVsNpDelta = nmMinerals[TICKS - 1] - npMinerals[TICKS - 1];
        System.out.printf("%nFinal: NavMesh-SC2=%+d  No-path-SC2=%+d  NavMesh-No-path=%+d%n",
            finalNmDelta, finalNpDelta, nmVsNpDelta);
        System.out.printf("NavMesh accuracy: %.1f%% error vs SC2%n",
            Math.abs(finalNmDelta) * 100.0 / sc2Minerals[TICKS - 1]);
    }

    private int runEconomy(TerrainGrid terrain, CalibrationBaseline baseline, boolean useNavMesh) {
        EmulatedGame game = createGame(terrain, baseline, useNavMesh);
        for (int t = 0; t < TICKS; t++) {
            game.tick();
        }
        return (int) game.snapshot().minerals();
    }

    private EmulatedGame createGame(TerrainGrid terrain, CalibrationBaseline baseline, boolean useNavMesh) {
        EmulatedGame game = new EmulatedGame();
        game.setPlayerRaceModel(RaceModelFactory.forRace(Race.PROTOSS));
        game.setTerrainGrid(terrain);

        if (!useNavMesh) {
            game.workerSimulation().setPathfinder(null);
        }

        Point2d realBase = new Point2d(baseline.basePosition()[0], baseline.basePosition()[1]);
        game.setInitialBasePosition(realBase);

        game.setMineralPatchResources(baseline.mineralPatches().stream()
            .map(p -> new Resource(
                "cal-" + baseline.mineralPatches().indexOf(p),
                new Point2d(p.x(), p.y()), p.amount(), p.rich()))
            .toList());

        game.reset();
        return game;
    }

    private static double pathLength(Point2d start, List<Point2d> path) {
        if (path.isEmpty()) return start.distanceTo(start);
        double len = start.distanceTo(path.get(0));
        for (int i = 1; i < path.size(); i++) {
            len += path.get(i - 1).distanceTo(path.get(i));
        }
        return len;
    }

    private static CalibrationBaseline loadBaseline(String resourcePath) {
        try (InputStream is = NavMeshVsAStarEconomyTest.class.getClassLoader().getResourceAsStream(resourcePath)) {
            if (is == null) throw new IllegalStateException("Missing resource: " + resourcePath);
            String json = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            return CalibrationBaseline.fromJson(json);
        } catch (Exception e) {
            throw new RuntimeException("Failed to load baseline: " + resourcePath, e);
        }
    }
}
