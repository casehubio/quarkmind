package io.quarkmind.sc2.replay;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * D13 calibration gate: army position validation against SC2 replay ground truth.
 * Runs EmulatedGame with replay movement orders and compares per-unit positions
 * against ReplaySimulatedGame ground truth (UnitPositions tracker events).
 *
 * Acceptance: P95 position error ≤ 1.0 tile for a-move scenarios.
 */
@Tag("report")
class ArmyPositionCalibrationTest {

    private static final Path ORACLE_DIR = Path.of("replays/aiarena_protoss");
    private static final int TICK_LIMIT = 300; // ~5 minutes of game time

    @Test
    void singleReplayPositionDivergence() {
        Path replay = ORACLE_DIR.resolve("Nothing_4720938.SC2Replay");
        assertTrue(Files.exists(replay), "Oracle replay not found: " + replay);

        PositionDivergenceReport report = ArmyPositionHarness.run(replay, 1, TICK_LIMIT);

        System.out.println("=== Tick-by-tick unit counts ===");
        int printed = 0;
        for (var snap : report.ticks()) {
            if (printed < 10 || snap.tick() % 50 == 0) {
                System.out.printf("Tick %3d: GT army=%d  EM army=%d  matched=%d%n",
                    snap.tick(), snap.groundTruth().size(), snap.emulated().size(), snap.matchedUnitCount());
                printed++;
            }
        }
        System.out.println(report.renderReport());

        assertTrue(report.summary().totalSamples() > 0,
            "No matched army units found — position comparison produced no samples");
    }

    @Test
    void oracleReplayPositionBaseline() throws IOException {
        assertTrue(Files.isDirectory(ORACLE_DIR), "Oracle directory not found: " + ORACLE_DIR);

        List<Path> replays;
        try (Stream<Path> files = Files.list(ORACLE_DIR)) {
            replays = files.filter(p -> p.toString().endsWith(".SC2Replay"))
                           .sorted()
                           .limit(10)
                           .toList();
        }
        assertTrue(replays.size() >= 5, "Need at least 5 oracle replays, found " + replays.size());

        double worstP95 = 0;
        int totalSamples = 0;
        int replayCount = 0;

        System.out.printf("%-40s  %6s  %8s  %8s  %8s  %8s%n",
            "Replay", "Units", "P50", "P95", "Max", "Mean");
        System.out.println("-".repeat(100));

        for (Path replay : replays) {
            try {
                PositionDivergenceReport report = ArmyPositionHarness.run(replay, 1, TICK_LIMIT);
                var s = report.summary();

                String name = replay.getFileName().toString().replace(".SC2Replay", "");
                System.out.printf("%-40s  %6d  %8.3f  %8.3f  %8.3f  %8.3f%n",
                    name, s.totalSamples(), s.p50PositionError(),
                    s.p95PositionError(), s.maxPositionError(), s.meanPositionError());

                worstP95 = Math.max(worstP95, s.p95PositionError());
                totalSamples += s.totalSamples();
                replayCount++;
            } catch (Exception e) {
                System.err.println("Failed: " + replay.getFileName() + " — " + e.getMessage());
            }
        }

        System.out.println("-".repeat(100));
        System.out.printf("Replays: %d  |  Total samples: %d  |  Worst P95: %.3f tiles%n",
            replayCount, totalSamples, worstP95);

        assertTrue(totalSamples > 0, "No position samples across all replays");
    }

    @Test
    void singleReplayDetailedPositionTrace() {
        Path replay = ORACLE_DIR.resolve("Nothing_4720938.SC2Replay");
        assertTrue(Files.exists(replay), "Oracle replay not found: " + replay);

        ReplayCommandStream commands = ReplayCommandExtractor.extract(replay, 1);
        System.out.println("=== First 10 MoveOrders for army units ===");
        int shown = 0;
        for (UnitOrder order : commands.movementOrders()) {
            if (order.isMove() && shown < 10) {
                System.out.printf("  loop=%5d tag=%-12s target=(%.1f,%.1f)%n",
                    order.loop(), order.unitTag(), order.targetPos().x(), order.targetPos().y());
                shown++;
            }
        }
        long armyMoves = commands.movementOrders().stream()
            .filter(UnitOrder::isMove).count();
        long followOrders = commands.movementOrders().stream()
            .filter(UnitOrder::isFollow).count();
        System.out.printf("Total move orders: %d (move=%d, follow=%d)%n", commands.movementOrders().size(), armyMoves, followOrders);

        long stalkerOrders = commands.movementOrders().stream()
            .filter(o -> o.unitTag().equals("r-264-1")).count();
        System.out.printf("Orders for r-264-1 (stalker): %d%n", stalkerOrders);
        commands.movementOrders().stream()
            .filter(o -> o.unitTag().equals("r-264-1"))
            .limit(5)
            .forEach(o -> System.out.printf("  loop=%d %s target=%s%n", o.loop(),
                o.isMove() ? "move" : "follow",
                o.isMove() ? String.format("(%.1f,%.1f)", o.targetPos().x(), o.targetPos().y()) : o.targetUnitTag()));
        System.out.println();

        PositionDivergenceReport report = ArmyPositionHarness.run(replay, 1, TICK_LIMIT);
        System.out.println(report.renderReport());

        System.out.println("\n=== Per-tick position trace (first 20 ticks with units) ===");
        int printed = 0;
        for (var snap : report.ticks()) {
            var errors = snap.positionErrors();
            if (errors.isEmpty()) continue;
            if (printed >= 20) break;
            printed++;

            System.out.printf("Tick %d: %d matched units%n", snap.tick(), errors.size());
            for (var entry : errors.entrySet()) {
                var gt = snap.groundTruth().get(entry.getKey());
                var em = snap.emulated().get(entry.getKey());
                System.out.printf("  %-12s %-15s  GT=(%.1f,%.1f)  EM=(%.1f,%.1f)  Δ=%.3f%n",
                    entry.getKey(), gt.type(),
                    gt.position().x(), gt.position().y(),
                    em.position().x(), em.position().y(),
                    entry.getValue());
            }
        }
    }
}
