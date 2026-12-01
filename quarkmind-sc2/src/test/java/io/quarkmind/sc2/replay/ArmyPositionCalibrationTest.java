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
 * Target: P95 position error ≤ 1.0 tile for a-move scenarios (not asserted here —
 * this test is a diagnostic baseline, not a gate. See ArmyPositionDualRunTest for the gate).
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
        System.out.println(report.renderReport());

        assertTrue(report.summary().totalSamples() > 0,
            "No matched army units found — position comparison produced no samples");
    }

    private static final int MOVEMENT_PHASE_TICKS = 20;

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

        double worstP95Full = 0;
        double worstP95Move = 0;
        int totalSamples = 0;
        int replayCount = 0;

        System.out.printf("%-30s  %6s  %8s  %8s  |  %8s  %8s  (move phase: first %d ticks)%n",
            "Replay", "Units", "P50", "P95", "P50-mv", "P95-mv", MOVEMENT_PHASE_TICKS);
        System.out.println("-".repeat(110));

        for (Path replay : replays) {
            try {
                PositionDivergenceReport fullReport = ArmyPositionHarness.run(replay, 1, TICK_LIMIT);
                PositionDivergenceReport moveReport = PositionDivergenceReport.fromMovementPhase(
                    fullReport.ticks(), MOVEMENT_PHASE_TICKS);
                var sf = fullReport.summary();
                var sm = moveReport.summary();

                String name = replay.getFileName().toString().replace(".SC2Replay", "");
                System.out.printf("%-30s  %6d  %8.3f  %8.3f  |  %8.3f  %8.3f%n",
                    name, sf.totalSamples(), sf.p50PositionError(), sf.p95PositionError(),
                    sm.p50PositionError(), sm.p95PositionError());

                worstP95Full = Math.max(worstP95Full, sf.p95PositionError());
                if (sm.totalSamples() > 0) worstP95Move = Math.max(worstP95Move, sm.p95PositionError());
                totalSamples += sf.totalSamples();
                replayCount++;
            } catch (Exception e) {
                System.err.println("Failed: " + replay.getFileName() + " — " + e.getMessage());
            }
        }

        System.out.println("-".repeat(110));
        System.out.printf("Replays: %d  |  Total samples: %d  |  Worst P95 (full): %.3f  |  Worst P95 (move): %.3f%n",
            replayCount, totalSamples, worstP95Full, worstP95Move);

        assertTrue(totalSamples > 0, "No position samples across all replays");
    }

    @Test
    void singleReplayDetailedPositionTrace() {
        Path replay = ORACLE_DIR.resolve("Nothing_4720938.SC2Replay");
        assertTrue(Files.exists(replay), "Oracle replay not found: " + replay);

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
