package io.quarkmind.sc2.replay;

import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.UnitType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public record PositionDivergenceReport(List<PositionSnapshot> ticks, PositionSummary summary) {

    public record UnitPosition(UnitType type, Point2d position) {}

    public record PositionSnapshot(
        int tick,
        Map<String, UnitPosition> groundTruth,
        Map<String, UnitPosition> emulated) {

        public Map<String, Double> positionErrors() {
            Map<String, Double> errors = new TreeMap<>();
            for (var entry : groundTruth.entrySet()) {
                UnitPosition emPos = emulated.get(entry.getKey());
                if (emPos != null) {
                    errors.put(entry.getKey(), entry.getValue().position().distanceTo(emPos.position()));
                }
            }
            return errors;
        }

        public int matchedUnitCount() {
            int count = 0;
            for (String tag : groundTruth.keySet()) {
                if (emulated.containsKey(tag)) count++;
            }
            return count;
        }
    }

    public record PositionSummary(
        double p50PositionError,
        double p95PositionError,
        double maxPositionError,
        double meanPositionError,
        int totalSamples,
        int ticksWithMatchedUnits,
        Map<UnitType, Double> p95ByUnitType) {}

    public static PositionDivergenceReport from(List<PositionSnapshot> ticks) {
        List<Double> allErrors = new ArrayList<>();
        Map<UnitType, List<Double>> errorsByType = new TreeMap<>();
        int ticksWithMatches = 0;

        for (PositionSnapshot snap : ticks) {
            Map<String, Double> errors = snap.positionErrors();
            if (!errors.isEmpty()) ticksWithMatches++;
            for (var entry : errors.entrySet()) {
                double error = entry.getValue();
                allErrors.add(error);
                UnitPosition gtPos = snap.groundTruth().get(entry.getKey());
                if (gtPos != null) {
                    errorsByType.computeIfAbsent(gtPos.type(), k -> new ArrayList<>()).add(error);
                }
            }
        }

        if (allErrors.isEmpty()) {
            return new PositionDivergenceReport(ticks, new PositionSummary(0, 0, 0, 0, 0, 0, Map.of()));
        }

        Collections.sort(allErrors);
        double mean = allErrors.stream().mapToDouble(d -> d).average().orElse(0);
        double p50 = percentile(allErrors, 50);
        double p95 = percentile(allErrors, 95);
        double max = allErrors.getLast();

        Map<UnitType, Double> p95ByType = new TreeMap<>();
        for (var entry : errorsByType.entrySet()) {
            List<Double> typeErrors = entry.getValue();
            Collections.sort(typeErrors);
            p95ByType.put(entry.getKey(), percentile(typeErrors, 95));
        }

        return new PositionDivergenceReport(ticks,
            new PositionSummary(p50, p95, max, mean, allErrors.size(), ticksWithMatches, p95ByType));
    }

    /**
     * Like {@link #from} but only includes position samples from the first {@code windowTicks}
     * ticks after each unit first appears in both GT and EM. Isolates the a-move phase from
     * combat divergence.
     */
    public static PositionDivergenceReport fromMovementPhase(List<PositionSnapshot> ticks, int windowTicks) {
        Map<String, Integer> firstAppearance = new HashMap<>();
        for (PositionSnapshot snap : ticks) {
            for (String tag : snap.groundTruth().keySet()) {
                if (snap.emulated().containsKey(tag)) {
                    firstAppearance.putIfAbsent(tag, snap.tick());
                }
            }
        }

        List<Double> allErrors = new ArrayList<>();
        Map<UnitType, List<Double>> errorsByType = new TreeMap<>();
        int ticksWithMatches = 0;

        for (PositionSnapshot snap : ticks) {
            boolean hasMatch = false;
            for (var entry : snap.groundTruth().entrySet()) {
                UnitPosition emPos = snap.emulated().get(entry.getKey());
                if (emPos == null) continue;
                Integer firstTick = firstAppearance.get(entry.getKey());
                if (firstTick == null || snap.tick() - firstTick >= windowTicks) continue;

                hasMatch = true;
                double error = entry.getValue().position().distanceTo(emPos.position());
                allErrors.add(error);
                errorsByType.computeIfAbsent(entry.getValue().type(), k -> new ArrayList<>()).add(error);
            }
            if (hasMatch) ticksWithMatches++;
        }

        if (allErrors.isEmpty()) {
            return new PositionDivergenceReport(ticks, new PositionSummary(0, 0, 0, 0, 0, 0, Map.of()));
        }

        Collections.sort(allErrors);
        double mean = allErrors.stream().mapToDouble(d -> d).average().orElse(0);
        double p50 = percentile(allErrors, 50);
        double p95 = percentile(allErrors, 95);
        double max = allErrors.getLast();

        Map<UnitType, Double> p95ByType = new TreeMap<>();
        for (var e : errorsByType.entrySet()) {
            List<Double> typeErrors = e.getValue();
            Collections.sort(typeErrors);
            p95ByType.put(e.getKey(), percentile(typeErrors, 95));
        }

        return new PositionDivergenceReport(ticks,
            new PositionSummary(p50, p95, max, mean, allErrors.size(), ticksWithMatches, p95ByType));
    }

    private static double percentile(List<Double> sorted, int pct) {
        if (sorted.isEmpty()) return 0;
        double index = (pct / 100.0) * (sorted.size() - 1);
        int lower = (int) Math.floor(index);
        int upper = Math.min(lower + 1, sorted.size() - 1);
        double frac = index - lower;
        return sorted.get(lower) * (1 - frac) + sorted.get(upper) * frac;
    }

    public String renderReport() {
        var sb = new StringBuilder();
        sb.append(String.format("=== Position Divergence Report ===%n"));
        sb.append(String.format("Samples: %d  |  Ticks with matched units: %d / %d%n",
            summary.totalSamples(), summary.ticksWithMatchedUnits(), ticks.size()));
        sb.append(String.format("P50: %.3f tiles  |  P95: %.3f tiles  |  Max: %.3f tiles  |  Mean: %.3f tiles%n",
            summary.p50PositionError(), summary.p95PositionError(),
            summary.maxPositionError(), summary.meanPositionError()));

        if (!summary.p95ByUnitType().isEmpty()) {
            sb.append(String.format("%n%-20s  %10s%n", "Unit Type", "P95 (tiles)"));
            for (var entry : summary.p95ByUnitType().entrySet()) {
                sb.append(String.format("%-20s  %10.3f%n", entry.getKey(), entry.getValue()));
            }
        }
        return sb.toString();
    }
}
