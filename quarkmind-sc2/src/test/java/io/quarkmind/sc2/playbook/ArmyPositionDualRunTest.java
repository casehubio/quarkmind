package io.quarkmind.sc2.playbook;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import io.quarkmind.domain.NavMeshBuilder;
import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.Race;
import io.quarkmind.domain.TerrainGrid;
import io.quarkmind.domain.UnitType;
import io.quarkmind.sc2.emulated.EmulatedGame;
import io.quarkmind.sc2.emulated.PathfindingMovement;
import io.quarkmind.sc2.emulated.RaceModelFactory;
import io.quarkmind.sc2.intent.MoveIntent;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * D13 dual-run calibration: runs army a-move playbooks in EmulatedGame and
 * compares per-tick unit positions against recorded SC2 baselines.
 */
class ArmyPositionDualRunTest {

    private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory());

    @Test
    void stalkerAMoveVsSC2() throws IOException {
        runComparison("playbooks/cal-army-amove-stalker.yaml",
            "calibration/cal-army-amove-stalker.json", Race.PROTOSS, UnitType.STALKER);
    }

    @Test
    void marineAMoveVsSC2() throws IOException {
        runComparison("playbooks/cal-army-amove-marine.yaml",
            "calibration/cal-army-amove-marine.json", Race.TERRAN, UnitType.MARINE);
    }

    @Test
    void zerglingAMoveVsSC2() throws IOException {
        runComparison("playbooks/cal-army-amove-zergling.yaml",
            "calibration/cal-army-amove-zergling.json", Race.ZERG, UnitType.ZERGLING);
    }

    @Test
    void zealotAMoveVsSC2() throws IOException {
        runComparison("playbooks/cal-army-amove-zealot.yaml",
            "calibration/cal-army-amove-zealot.json", Race.PROTOSS, UnitType.ZEALOT);
    }

    @Test
    void immortalAMoveVsSC2() throws IOException {
        runComparison("playbooks/cal-army-amove-immortal.yaml",
            "calibration/cal-army-amove-immortal.json", Race.PROTOSS, UnitType.IMMORTAL);
    }

    @Test
    void marauderAMoveVsSC2() throws IOException {
        runComparison("playbooks/cal-army-amove-marauder.yaml",
            "calibration/cal-army-amove-marauder.json", Race.TERRAN, UnitType.MARAUDER);
    }

    @Test
    void roachAMoveVsSC2() throws IOException {
        runComparison("playbooks/cal-army-amove-roach.yaml",
            "calibration/cal-army-amove-roach.json", Race.ZERG, UnitType.ROACH);
    }

    @Test
    void ultraliskAMoveVsSC2() throws IOException {
        runComparison("playbooks/cal-army-amove-ultralisk.yaml",
            "calibration/cal-army-amove-ultralisk.json", Race.ZERG, UnitType.ULTRALISK);
    }

    private void runComparison(String playbookResource, String baselinePath,
                                Race race, UnitType targetType) throws IOException {
        Path baseline = Path.of("src/test/resources/" + baselinePath);
        assumeTrue(Files.exists(baseline), "SC2 baseline not found: " + baseline);

        ArmyMovementBaseline sc2 = ArmyMovementBaseline.fromJson(baseline);
        assertFalse(sc2.snapshots().isEmpty(), "SC2 baseline has no snapshots");

        EmulatedGame em = new EmulatedGame();
        em.setPlayerRaceModel(RaceModelFactory.forRace(race));
        // Flat terrain intentionally — isolates movement speed accuracy from pathfinding
        // route accuracy. TorchesAIE pathfinding worsens P95 to 3-26 tiles because A*
        // routes differ from SC2's flow-field pathfinder. See #798.
        em.setTerrainGrid(TerrainGrid.flatMap(200, 200));
        em.enablePhysicsEngine();
        em.reset();

        String yaml = SC2PlaybookRunner.loadResource(playbookResource);
        var root = YAML.readTree(yaml);
        List<SC2PlaybookRunner.PlaybookStep> steps = SC2PlaybookRunner.parseSteps(root);
        int durationTicks = SC2PlaybookRunner.resolveDuration(root, steps);

        SC2DeliveryHandler handler = new SC2DeliveryHandler(em);
        boolean[] fired = new boolean[steps.size()];

        Map<Integer, List<ArmyPositionSnapshot.ArmyUnitSnapshot>> emPositionsByTick = new TreeMap<>();

        for (int tick = 0; tick < durationTicks; tick++) {
            em.tick();
            int supplyUsed = (int) em.snapshot().supplyUsed();

            for (int i = 0; i < steps.size(); i++) {
                SC2PlaybookRunner.PlaybookStep step = steps.get(i);
                if (step.shouldFire(tick, supplyUsed) && (!fired[i] || step.loop())) {
                    Map<String, Object> data = new java.util.HashMap<>(step.params());
                    data.put("action", step.action());
                    handler.execute(step.action(), data, null);
                    fired[i] = true;
                }
            }

            var allUnits = em.snapshot().myUnits();
            List<ArmyPositionSnapshot.ArmyUnitSnapshot> units = new ArrayList<>();
            for (var u : allUnits) {
                if (u.type() == targetType) {
                    units.add(new ArmyPositionSnapshot.ArmyUnitSnapshot(
                        u.tag(), u.type(), u.position().x(), u.position().y()));
                }
            }
            if (tick <= 10) {
                System.out.printf("[EM] tick %d: total=%d, %s=%d%n", tick, allUnits.size(), targetType, units.size());
            }
            if (!units.isEmpty()) {
                emPositionsByTick.put(tick, units);
            }
        }

        List<Double> allErrors = new ArrayList<>();

        System.out.printf("=== %s a-move: EM vs SC2 ===%n", targetType);
        System.out.printf("%-6s  %-6s  %-6s  %10s  %-30s  %-30s%n",
            "Tick", "SC2#", "EM#", "CentErr", "SC2 centroid", "EM centroid");

        for (ArmyPositionSnapshot sc2Snap : sc2.snapshots()) {
            List<ArmyPositionSnapshot.ArmyUnitSnapshot> sc2Units = sc2Snap.units().stream()
                .filter(u -> u.type() == targetType).toList();
            if (sc2Units.isEmpty()) continue;

            List<ArmyPositionSnapshot.ArmyUnitSnapshot> emUnits = emPositionsByTick.getOrDefault(sc2Snap.tick(), List.of());
            if (emUnits.isEmpty()) continue;

            Point2d sc2Centroid = centroid(sc2Units);
            Point2d emCentroid = centroid(emUnits);
            double error = sc2Centroid.distanceTo(emCentroid);
            allErrors.add(error);

            if (sc2Snap.tick() <= 25 || sc2Snap.tick() % 10 == 0) {
                System.out.printf("%-6d  %-6d  %-6d  %10.3f  (%.1f, %.1f)  (%.1f, %.1f)%n",
                    sc2Snap.tick(), sc2Units.size(), emUnits.size(), error,
                    sc2Centroid.x(), sc2Centroid.y(), emCentroid.x(), emCentroid.y());
            }
        }

        assertTrue(!allErrors.isEmpty(), "No matching ticks for comparison");
        Collections.sort(allErrors);
        double p50 = percentile(allErrors, 50);
        double p95 = percentile(allErrors, 95);
        double max = allErrors.getLast();
        double mean = allErrors.stream().mapToDouble(d -> d).average().orElse(0);
        System.out.printf("%nSamples: %d  P50: %.3f  P95: %.3f  Max: %.3f  Mean: %.3f%n",
            allErrors.size(), p50, p95, max, mean);

        assertTrue(p95 <= 5.5, String.format("D13 gate: P95 centroid error should be <= 5.5 tiles, got %.3f (pathfinding gap: EM uses flat terrain, SC2 uses TorchesAIE — slower units accumulate more route divergence)", p95));
    }

    private static Point2d centroid(List<ArmyPositionSnapshot.ArmyUnitSnapshot> units) {
        double sumX = 0, sumY = 0;
        for (var u : units) { sumX += u.x(); sumY += u.y(); }
        return new Point2d((float) (sumX / units.size()), (float) (sumY / units.size()));
    }

    private static double percentile(List<Double> sorted, int pct) {
        if (sorted.isEmpty()) return 0;
        double index = (pct / 100.0) * (sorted.size() - 1);
        int lower = (int) Math.floor(index);
        int upper = Math.min(lower + 1, sorted.size() - 1);
        double frac = index - lower;
        return sorted.get(lower) * (1 - frac) + sorted.get(upper) * frac;
    }

    // --- #812/#816 NavMesh on TorchesAIE — arrival accuracy with aligned spawn ---

    private static final Point2d NAVMESH_TARGET = new Point2d(58f, 108f);

    @Test
    void stalkerNavMeshTorchesAIE() throws IOException {
        runNavMeshComparison("calibration/cal-army-navmesh-stalker.json",
            Race.PROTOSS, UnitType.STALKER, NAVMESH_TARGET);
    }

    @Test
    void marineNavMeshTorchesAIE() throws IOException {
        runNavMeshComparison("calibration/cal-army-navmesh-marine.json",
            Race.PROTOSS, UnitType.MARINE, NAVMESH_TARGET);
    }

    @Test
    void marauderNavMeshTorchesAIE() throws IOException {
        runNavMeshComparison("calibration/cal-army-navmesh-marauder.json",
            Race.PROTOSS, UnitType.MARAUDER, NAVMESH_TARGET);
    }

    @Test
    @org.junit.jupiter.api.Disabled("The recording is good now; the test has to start from the first snapshot with the Zerglings, not from the first one (#913)")
    void zerglingNavMeshTorchesAIE() throws IOException {
        runNavMeshComparison("calibration/cal-army-navmesh-zergling.json",
            Race.PROTOSS, UnitType.ZERGLING, NAVMESH_TARGET);
    }

    @Test
    @org.junit.jupiter.api.Disabled("The recording is good now; the test has to start from the first snapshot with the Roaches, not from the first one (#913)")
    void roachNavMeshTorchesAIE() throws IOException {
        runNavMeshComparison("calibration/cal-army-navmesh-roach.json",
            Race.PROTOSS, UnitType.ROACH, NAVMESH_TARGET);
    }

    @Test
    @org.junit.jupiter.api.Disabled("The recording is good now; the test has to start from the first snapshot with the Ultralisks, not from the first one (#913)")
    void ultraliskNavMeshTorchesAIE() throws IOException {
        runNavMeshComparison("calibration/cal-army-navmesh-ultralisk.json",
            Race.PROTOSS, UnitType.ULTRALISK, NAVMESH_TARGET);
    }

    @Test
    void zealotNavMeshTorchesAIE() throws IOException {
        runNavMeshComparison("calibration/cal-army-navmesh-zealot.json",
            Race.PROTOSS, UnitType.ZEALOT, NAVMESH_TARGET);
    }

    @Test
    void immortalNavMeshTorchesAIE() throws IOException {
        runNavMeshComparison("calibration/cal-army-navmesh-immortal.json",
            Race.PROTOSS, UnitType.IMMORTAL, NAVMESH_TARGET);
    }

    @Tag("diagnostic")
    @Test
    void stalkerNavMeshTorchesAIE_epsilonSweep() throws IOException {
        Path baseline = Path.of("src/test/resources/calibration/cal-army-navmesh-stalker.json");
        assumeTrue(Files.exists(baseline), "SC2 baseline not found");

        ArmyMovementBaseline sc2 = ArmyMovementBaseline.fromJson(baseline);
        var terrainOpt = io.quarkmind.sc2.replay.MapTerrainCache.loadFromClasspath("terrain/Torches AIE.pathgrid");
        assumeTrue(terrainOpt.isPresent(), "TorchesAIE pathgrid not found");
        TerrainGrid grid = terrainOpt.get();

        System.out.printf("=== DP Epsilon sweep — Stalker NavMesh TorchesAIE ===%n");
        System.out.printf("%-10s  %8s  %8s  %8s  %8s  %10s%n",
            "Epsilon", "P50", "P95", "Max", "Mean", "Triangles");

        for (double eps : new double[]{0.50, 0.25, 0.20, 0.15, 0.10, 0.05}) {
            var mesh = NavMeshBuilder.build(grid, eps);
            var result = runAlignedComparison(sc2, grid, mesh,
                Race.PROTOSS, UnitType.STALKER, new Point2d(58f, 108f), false);
            Collections.sort(result.arrivalErrors);
            System.out.printf("%-10.2f  %8.3f  %8.3f  %8.3f  %8.3f  %10d%n",
                eps, percentile(result.arrivalErrors, 50), percentile(result.arrivalErrors, 95),
                result.arrivalErrors.getLast(),
                result.arrivalErrors.stream().mapToDouble(d -> d).average().orElse(0),
                mesh.triangles().size());
        }
    }

    private void runNavMeshComparison(String baselinePath, Race race,
                                       UnitType targetType, Point2d moveTarget) throws IOException {
        Path baseline = Path.of("src/test/resources/" + baselinePath);
        assumeTrue(Files.exists(baseline), "SC2 baseline not found: " + baseline);

        ArmyMovementBaseline sc2 = ArmyMovementBaseline.fromJson(baseline);
        assertFalse(sc2.snapshots().isEmpty(), "SC2 baseline has no snapshots");

        var terrainOpt = io.quarkmind.sc2.replay.MapTerrainCache.loadFromClasspath("terrain/Torches AIE.pathgrid");
        assumeTrue(terrainOpt.isPresent(), "TorchesAIE pathgrid not found");
        TerrainGrid grid = terrainOpt.get();

        var mesh = NavMeshBuilder.build(grid);
        var result = runAlignedComparison(sc2, grid, mesh,
            race, targetType, moveTarget, true);

        Collections.sort(result.transitErrors);
        Collections.sort(result.arrivalErrors);
        double transitP95 = result.transitErrors.isEmpty() ? 0 : percentile(result.transitErrors, 95);
        double arrivalP50 = percentile(result.arrivalErrors, 50);
        double arrivalP95 = percentile(result.arrivalErrors, 95);
        double arrivalMax = result.arrivalErrors.getLast();
        double arrivalMean = result.arrivalErrors.stream().mapToDouble(d -> d).average().orElse(0);
        System.out.printf("%nTransit P95: %.3f (informational — route fidelity, not accuracy)%n", transitP95);
        System.out.printf("Arrival: samples=%d  P50: %.3f  P95: %.3f  Max: %.3f  Mean: %.3f%n",
            result.arrivalErrors.size(), arrivalP50, arrivalP95, arrivalMax, arrivalMean);

        assertTrue(arrivalP95 <= 1.5, String.format(
            "#812 gate: arrival P95 centroid error should be <= 1.5 tiles, got %.3f", arrivalP95));
    }

    private record ComparisonResult(List<Double> transitErrors, List<Double> arrivalErrors) {}

    private ComparisonResult runAlignedComparison(ArmyMovementBaseline sc2,
                                                   TerrainGrid grid,
                                                   io.quarkmind.domain.NavMesh mesh,
                                                   Race race, UnitType targetType,
                                                   Point2d moveTarget, boolean verbose) {
        ArmyPositionSnapshot firstSnap = sc2.snapshots().getFirst();
        List<ArmyPositionSnapshot.ArmyUnitSnapshot> sc2SpawnUnits = firstSnap.units().stream()
            .filter(u -> u.type() == targetType).toList();
        int spawnTick = firstSnap.tick();
        // matches playbook: spawn at tick 2, move at tick 5 — 3 tick gap, but first snap is tick 3
        int moveTick = spawnTick + 2;

        EmulatedGame em = new EmulatedGame();
        em.setPlayerRaceModel(RaceModelFactory.forRace(race));
        em.setTerrainGrid(grid);
        em.setMovementStrategy(new PathfindingMovement(mesh, grid));
        em.enablePhysicsEngine();
        em.reset();

        for (int i = 0; i < sc2SpawnUnits.size(); i++) {
            var u = sc2SpawnUnits.get(i);
            em.debugSpawnUnit("aligned-" + i, targetType,
                new Point2d(u.x(), u.y()));
        }

        int durationTicks = sc2.snapshots().getLast().tick() + 1;
        Map<Integer, List<ArmyPositionSnapshot.ArmyUnitSnapshot>> emPositionsByTick = new TreeMap<>();

        for (int tick = 0; tick < durationTicks; tick++) {
            em.tick();
            if (tick == moveTick) {
                for (var u : em.snapshot().myUnits()) {
                    if (u.type() == targetType) {
                        em.applyIntent(new MoveIntent(u.tag(), moveTarget));
                    }
                }
            }

            List<ArmyPositionSnapshot.ArmyUnitSnapshot> units = new ArrayList<>();
            for (var u : em.snapshot().myUnits()) {
                if (u.type() == targetType) {
                    units.add(new ArmyPositionSnapshot.ArmyUnitSnapshot(
                        u.tag(), u.type(), u.position().x(), u.position().y()));
                }
            }
            if (!units.isEmpty()) {
                emPositionsByTick.put(tick, units);
            }
        }

        List<Double> transitErrors = new ArrayList<>();
        List<Double> arrivalErrors = new ArrayList<>();
        boolean arrived = false;

        if (verbose) {
            System.out.printf("=== %s NavMesh TorchesAIE (aligned spawn): EM vs SC2 ===%n", targetType);
            System.out.printf("%-6s  %-7s  %-6s  %-6s  %10s  %-30s  %-30s%n",
                "Tick", "Phase", "SC2#", "EM#", "CentErr", "SC2 centroid", "EM centroid");
        }

        for (ArmyPositionSnapshot sc2Snap : sc2.snapshots()) {
            List<ArmyPositionSnapshot.ArmyUnitSnapshot> sc2Units = sc2Snap.units().stream()
                .filter(u -> u.type() == targetType).toList();
            if (sc2Units.isEmpty()) continue;

            List<ArmyPositionSnapshot.ArmyUnitSnapshot> emUnits =
                emPositionsByTick.getOrDefault(sc2Snap.tick(), List.of());
            if (emUnits.isEmpty()) continue;

            Point2d sc2Centroid = centroid(sc2Units);
            Point2d emCentroid = centroid(emUnits);
            double error = sc2Centroid.distanceTo(emCentroid);

            // 2.0 tiles: covers centroid convergence with per-unit spread around target
            if (!arrived && sc2Centroid.distanceTo(moveTarget) < 2.0
                         && emCentroid.distanceTo(moveTarget) < 2.0) {
                arrived = true;
            }

            if (arrived) {
                arrivalErrors.add(error);
            } else {
                transitErrors.add(error);
            }

            if (verbose && (sc2Snap.tick() <= 25 || sc2Snap.tick() % 10 == 0)) {
                System.out.printf("%-6d  %-7s  %-6d  %-6d  %10.3f  (%.1f, %.1f)  (%.1f, %.1f)%n",
                    sc2Snap.tick(), arrived ? "ARRIVE" : "transit",
                    sc2Units.size(), emUnits.size(), error,
                    sc2Centroid.x(), sc2Centroid.y(), emCentroid.x(), emCentroid.y());
            }
        }

        assertTrue(!arrivalErrors.isEmpty(), "Units never arrived near the target");
        return new ComparisonResult(transitErrors, arrivalErrors);
    }
}
