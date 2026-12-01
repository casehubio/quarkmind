package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.SC2Data;
import io.quarkmind.domain.Unit;
import io.quarkmind.domain.UnitType;
import io.quarkmind.sc2.intent.MoveIntent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * D13 integration-level a-move calibration. Exercises the full EmulatedGame.tick()
 * pipeline with physicsEngine enabled — army unit spawn, MoveIntent application,
 * unifiedPhysicsTick() movement, and position writeback to domain Units.
 */
class EmulatedGameAMoveTest {

    private EmulatedGame em;

    @BeforeEach
    void setUp() {
        em = new EmulatedGame();
        em.setPlayerRaceModel(RaceModelFactory.forRace(io.quarkmind.domain.Race.PROTOSS));
        em.enablePhysicsEngine();
        em.reset();
    }

    @Test
    void stalkerAMoveAcrossMap() {
        Point2d spawn = new Point2d(15, 10);
        Point2d target = new Point2d(55, 10);
        em.friendly.addUnit(new Unit("army-1", UnitType.STALKER, spawn, 160, 160, 80, 80, 0, 0));

        em.applyIntent(new MoveIntent("army-1", target));

        double expectedPerTick = SC2Data.unitSpeed(UnitType.STALKER) * SC2Data.LOOPS_PER_TICK / SC2Data.GAME_LOOPS_PER_SECOND;

        for (int tick = 0; tick < 8; tick++) {
            Point2d before = findUnit(em, "army-1").position();
            em.tick();
            Unit stalker = findUnit(em, "army-1");
            if (stalker == null) break;

            double moved = before.distanceTo(stalker.position());
            if (tick >= 2) {
                assertEquals(expectedPerTick, moved, 0.5,
                    String.format("Tick %d: expected ~%.2f tiles/tick, got %.2f", tick, expectedPerTick, moved));
            }
        }
    }

    @Test
    void stalkerArrivalAt40Tiles() {
        Point2d spawn = new Point2d(15, 10);
        Point2d target = new Point2d(55, 10);
        em.friendly.addUnit(new Unit("army-1", UnitType.STALKER, spawn, 160, 160, 80, 80, 0, 0));

        em.applyIntent(new MoveIntent("army-1", target));

        double expectedPerTick = SC2Data.unitSpeed(UnitType.STALKER) * SC2Data.LOOPS_PER_TICK / SC2Data.GAME_LOOPS_PER_SECOND;
        int maxTicks = (int) Math.ceil(40.0 / expectedPerTick) + 5;

        for (int tick = 0; tick < maxTicks; tick++) {
            em.tick();
        }

        Unit stalker = findUnit(em, "army-1");
        assertTrue(stalker != null, "Stalker should still exist");
        double dist = stalker.position().distanceTo(target);
        assertTrue(dist < 1.0, String.format("Stalker should arrive at target, distance=%.3f at (%.1f,%.1f)",
            dist, stalker.position().x(), stalker.position().y()));
    }

    @ParameterizedTest
    @EnumSource(value = UnitType.class, names = {"STALKER", "ZEALOT", "IMMORTAL", "MARINE", "MARAUDER", "ZERGLING", "ROACH", "HYDRALISK", "ULTRALISK"})
    void perUnitTypeAMove(UnitType type) {
        Point2d spawn = new Point2d(15, 10);
        Point2d target = new Point2d(45, 10);
        int hp = SC2Data.maxHealth(type);
        int shields = SC2Data.maxShields(type);
        em.friendly.addUnit(new Unit("army-1", type, spawn, hp, hp, shields, shields, 0, 0));

        em.applyIntent(new MoveIntent("army-1", target));

        double expectedPerTick = SC2Data.unitSpeed(type) * SC2Data.LOOPS_PER_TICK / SC2Data.GAME_LOOPS_PER_SECOND;
        int maxTicks = (int) Math.ceil(30.0 / expectedPerTick) + 5;

        for (int tick = 0; tick < maxTicks; tick++) {
            em.tick();
        }

        Unit unit = findUnit(em, "army-1");
        assertTrue(unit != null, type + " should still exist");
        double dist = unit.position().distanceTo(target);
        assertTrue(dist < 1.0, String.format("%s: expected arrival at target, distance=%.3f", type, dist));
    }

    @Test
    void squadOfFourMovesTogether() {
        Point2d target = new Point2d(55, 10);
        em.friendly.addUnit(new Unit("s1", UnitType.STALKER, new Point2d(15, 9), 160, 160, 80, 80, 0, 0));
        em.friendly.addUnit(new Unit("s2", UnitType.STALKER, new Point2d(15, 11), 160, 160, 80, 80, 0, 0));
        em.friendly.addUnit(new Unit("s3", UnitType.STALKER, new Point2d(17, 9), 160, 160, 80, 80, 0, 0));
        em.friendly.addUnit(new Unit("s4", UnitType.STALKER, new Point2d(17, 11), 160, 160, 80, 80, 0, 0));

        em.applyIntent(new MoveIntent("s1", target));
        em.applyIntent(new MoveIntent("s2", target));
        em.applyIntent(new MoveIntent("s3", target));
        em.applyIntent(new MoveIntent("s4", target));

        for (int tick = 0; tick < 12; tick++) {
            em.tick();
        }

        for (String tag : new String[]{"s1", "s2", "s3", "s4"}) {
            Unit u = findUnit(em, tag);
            assertTrue(u != null, tag + " should exist");
            assertTrue(u.position().x() > 25, String.format("%s should have moved east, x=%.1f", tag, u.position().x()));
        }

        Unit s1 = findUnit(em, "s1");
        Unit s4 = findUnit(em, "s4");
        double spread = s1.position().distanceTo(s4.position());
        assertTrue(spread < 10, String.format("Squad should stay cohesive, spread=%.1f", spread));
    }

    @Test
    void unitReceivesNewOrderMidMove() {
        Point2d spawn = new Point2d(15, 10);
        Point2d firstTarget = new Point2d(45, 10);
        Point2d secondTarget = new Point2d(30, 25);
        em.friendly.addUnit(new Unit("army-1", UnitType.STALKER, spawn, 160, 160, 80, 80, 0, 0));

        em.applyIntent(new MoveIntent("army-1", firstTarget));

        for (int tick = 0; tick < 5; tick++) {
            em.tick();
        }
        Unit midway = findUnit(em, "army-1");
        assertTrue(midway.position().x() > 20, "Should have moved east");

        em.applyIntent(new MoveIntent("army-1", secondTarget));

        for (int tick = 0; tick < 10; tick++) {
            em.tick();
        }

        Unit end = findUnit(em, "army-1");
        assertTrue(end.position().y() > 15, String.format("Should be heading south, y=%.1f", end.position().y()));
    }

    private static Unit findUnit(EmulatedGame em, String tag) {
        return em.snapshot().myUnits().stream()
            .filter(u -> u.tag().equals(tag))
            .findFirst().orElse(null);
    }
}
