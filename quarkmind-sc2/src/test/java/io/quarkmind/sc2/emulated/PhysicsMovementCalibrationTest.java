package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.SC2Data;
import io.quarkmind.domain.UnitType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * D13 calibration: validates PhysicsEngine movement accuracy for army units.
 * Tests pure a-move scenarios — spawn at A, move to B, verify positions per-tick.
 */
class PhysicsMovementCalibrationTest {

    private static final double TOLERANCE = 0.5;

    @Test
    void stalkerMovesAtCorrectSpeed() {
        PhysicsEngine engine = new PhysicsEngine(new CollisionGrid(2.0), null, 2);
        PhysicsUnit stalker = new PhysicsUnit("test-1", new Point2d(50, 50), UnitType.STALKER);
        stalker.setTarget(new Point2d(100, 50));
        stalker.setDestination(new Point2d(100, 50));

        double expectedSpeed = SC2Data.unitSpeed(UnitType.STALKER);
        double expectedPerTick = expectedSpeed * SC2Data.LOOPS_PER_TICK / SC2Data.GAME_LOOPS_PER_SECOND;

        for (int tick = 0; tick < 10; tick++) {
            Point2d before = stalker.position();
            engine.stepAllLoops(List.of(stalker), SC2Data.LOOPS_PER_TICK, tick * SC2Data.LOOPS_PER_TICK, loop -> {});
            Point2d after = stalker.position();
            double moved = before.distanceTo(after);

            if (tick >= 2) {
                assertEquals(expectedPerTick, moved, TOLERANCE,
                    String.format("Tick %d: expected ~%.2f tiles, got %.2f", tick, expectedPerTick, moved));
            }
        }
    }

    @Test
    void stalkerReachesTargetWithin50Tiles() {
        PhysicsEngine engine = new PhysicsEngine(new CollisionGrid(2.0), null, 2);
        Point2d start = new Point2d(50, 50);
        Point2d target = new Point2d(100, 50);
        PhysicsUnit stalker = new PhysicsUnit("test-1", start, UnitType.STALKER);
        stalker.setTarget(target);
        stalker.setDestination(target);

        double expectedSpeed = SC2Data.unitSpeed(UnitType.STALKER);
        double expectedPerTick = expectedSpeed * SC2Data.LOOPS_PER_TICK / SC2Data.GAME_LOOPS_PER_SECOND;
        int expectedTicks = (int) Math.ceil(50.0 / expectedPerTick) + 2;

        for (int tick = 0; tick < expectedTicks + 5; tick++) {
            engine.stepAllLoops(List.of(stalker), SC2Data.LOOPS_PER_TICK, tick * SC2Data.LOOPS_PER_TICK, loop -> {});
        }

        double finalDist = stalker.position().distanceTo(target);
        assertTrue(finalDist < 0.5, String.format("Stalker should arrive at target, distance=%.3f", finalDist));
    }

    @ParameterizedTest
    @EnumSource(value = UnitType.class, names = {"STALKER", "ZEALOT", "IMMORTAL", "MARINE", "MARAUDER", "ZERGLING", "ROACH", "HYDRALISK", "ULTRALISK"})
    void unitReachesTargetAtExpectedSpeed(UnitType type) {
        PhysicsEngine engine = new PhysicsEngine(new CollisionGrid(2.0), null, 2);
        Point2d start = new Point2d(50, 50);
        Point2d target = new Point2d(80, 50);
        PhysicsUnit unit = new PhysicsUnit("test-1", start, type);
        unit.setTarget(target);
        unit.setDestination(target);

        double expectedSpeed = SC2Data.unitSpeed(type);
        double expectedPerTick = expectedSpeed * SC2Data.LOOPS_PER_TICK / SC2Data.GAME_LOOPS_PER_SECOND;

        double totalMoved = 0;
        int ticks = 0;
        while (unit.position().distanceTo(target) > 0.5 && ticks < 100) {
            Point2d before = unit.position();
            engine.stepAllLoops(List.of(unit), SC2Data.LOOPS_PER_TICK, ticks * SC2Data.LOOPS_PER_TICK, loop -> {});
            totalMoved += before.distanceTo(unit.position());
            ticks++;
        }

        double distance = 30.0;
        int minTicks = (int) Math.floor(distance / expectedPerTick);
        int maxTicks = minTicks + 3;

        assertTrue(ticks >= minTicks && ticks <= maxTicks,
            String.format("%s: expected %d-%d ticks, took %d (speed=%.2f, per-tick=%.2f)",
                type, minTicks, maxTicks, ticks, expectedSpeed, expectedPerTick));
    }

    @Test
    void diagonalMovementPreservesSpeed() {
        PhysicsEngine engine = new PhysicsEngine(new CollisionGrid(2.0), null, 2);
        Point2d start = new Point2d(50, 50);
        Point2d target = new Point2d(80, 80);
        PhysicsUnit stalker = new PhysicsUnit("test-1", start, UnitType.STALKER);
        stalker.setTarget(target);
        stalker.setDestination(target);

        double expectedSpeed = SC2Data.unitSpeed(UnitType.STALKER);
        double expectedPerTick = expectedSpeed * SC2Data.LOOPS_PER_TICK / SC2Data.GAME_LOOPS_PER_SECOND;

        for (int tick = 0; tick < 5; tick++) {
            engine.stepAllLoops(List.of(stalker), SC2Data.LOOPS_PER_TICK, tick * SC2Data.LOOPS_PER_TICK, loop -> {});
        }

        double totalDist = start.distanceTo(stalker.position());
        double expectedAfter5 = expectedPerTick * 5;
        assertEquals(expectedAfter5, totalDist, 2.0,
            String.format("After 5 ticks diagonal: expected ~%.1f, got %.1f", expectedAfter5, totalDist));
    }

    @Test
    void multipleUnitsDoNotCollideOnParallelPaths() {
        PhysicsEngine engine = new PhysicsEngine(new CollisionGrid(2.0), null, 2);
        PhysicsUnit a = new PhysicsUnit("a", new Point2d(50, 50), UnitType.STALKER);
        PhysicsUnit b = new PhysicsUnit("b", new Point2d(50, 55), UnitType.STALKER);
        a.setTarget(new Point2d(100, 50));
        a.setDestination(new Point2d(100, 50));
        b.setTarget(new Point2d(100, 55));
        b.setDestination(new Point2d(100, 55));

        for (int tick = 0; tick < 5; tick++) {
            engine.stepAllLoops(List.of(a, b), SC2Data.LOOPS_PER_TICK, tick * SC2Data.LOOPS_PER_TICK, loop -> {});
        }

        assertEquals(50.0, a.position().y(), 0.5, "Unit A should stay near y=50");
        assertEquals(55.0, b.position().y(), 0.5, "Unit B should stay near y=55");
    }
}
