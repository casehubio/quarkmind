package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.UnitType;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PhysicsEngineTest {

    @Test
    void singleBodyMovesTowardTarget() {
        var unit = new PhysicsUnit("u1", new Point2d(10, 10), UnitType.MARINE);
        unit.setDestination(new Point2d(20, 10));
        unit.setTarget(new Point2d(20, 10));
        var engine = new PhysicsEngine(new CollisionGrid(2.0), null, 2);

        engine.stepAllLoops(List.of(unit), 22, 0, loop -> {});

        assertTrue(unit.position().x() > 10.5f,
            "Unit should have moved toward target, actual x=" + unit.position().x());
    }

    @Test
    void staticBodyDoesNotMove() {
        var building = new StaticBody("b1", new Point2d(10, 10), 1.0);
        var engine = new PhysicsEngine(new CollisionGrid(2.0), null, 2);

        engine.stepAllLoops(List.of(building), 22, 0, loop -> {});

        assertEquals(10f, building.position().x(), 0.01);
    }

    @Test
    void bodyWithNoTargetStaysStill() {
        var unit = new PhysicsUnit("u1", new Point2d(10, 10), UnitType.MARINE);
        var engine = new PhysicsEngine(new CollisionGrid(2.0), null, 2);

        engine.stepAllLoops(List.of(unit), 22, 0, loop -> {});

        assertEquals(10f, unit.position().x(), 0.01);
    }

    @Test
    void callbackFiresOncePerLoop() {
        var unit = new PhysicsUnit("u1", new Point2d(10, 10), UnitType.MARINE);
        var engine = new PhysicsEngine(new CollisionGrid(2.0), null, 2);
        int[] callCount = {0};

        engine.stepAllLoops(List.of(unit), 22, 0, loop -> callCount[0]++);

        assertEquals(22, callCount[0]);
    }

    @Test
    void overlappingBodiesArePushedApart() {
        var a = new PhysicsUnit("a", new Point2d(10, 10), UnitType.MARINE);
        var b = new PhysicsUnit("b", new Point2d(10.3f, 10), UnitType.MARINE);
        var engine = new PhysicsEngine(new CollisionGrid(2.0), null, 2);

        engine.stepAllLoops(List.of(a, b), 1, 0, loop -> {});

        double dist = distance(a.position(), b.position());
        assertTrue(dist > 0.5, "Bodies should be pushed apart, dist=" + dist);
    }

    @Test
    void bodyDeceleratesAndStopsNearTarget() {
        var unit = new PhysicsUnit("u1", new Point2d(10, 10), UnitType.MARINE);
        unit.setTarget(new Point2d(11, 10));
        var engine = new PhysicsEngine(new CollisionGrid(2.0), null, 2);

        engine.stepAllLoops(List.of(unit), 22 * 5, 0, loop -> {});

        assertTrue(distance(unit.position(), new Point2d(11, 10)) < 0.2,
            "Unit should be near target, pos=" + unit.position());
    }

    @Test
    void waypointConsumedOnArrival() {
        var unit = new PhysicsUnit("u1", new Point2d(10, 10), UnitType.MARINE);
        var wp = new ArrayDeque<>(List.of(
            new Point2d(10.3f, 10), new Point2d(12, 10)));
        unit.setWaypoints(wp);

        var engine = new PhysicsEngine(new CollisionGrid(2.0), null, 2);
        engine.stepAllLoops(List.of(unit), 22 * 3, 0, loop -> {});

        assertTrue(unit.position().x() > 10.3f,
            "Unit should have passed first waypoint, x=" + unit.position().x());
    }

    @Test
    void staticBodyPushesUnitAway() {
        var unit = new PhysicsUnit("u1", new Point2d(10, 10), UnitType.MARINE);
        var building = new StaticBody("b1", new Point2d(10, 10.2f), 1.0);
        var engine = new PhysicsEngine(new CollisionGrid(2.0), null, 2);

        engine.stepAllLoops(List.of(unit, building), 1, 0, loop -> {});

        double dist = distance(unit.position(), building.position());
        assertTrue(dist > 1.0, "Unit should be pushed away from building, dist=" + dist);
        assertEquals(10.2f, building.position().y(), 0.01, "Building should not move");
    }


    @Test
    void armyUnitDeflectedByBuildingCircumradius() {
        // Nexus footprint 5x5 → half-extent 2.5 → circumradius = √(2.5² + 2.5²) ≈ 3.54
        double circumradius = Math.sqrt(2.5 * 2.5 + 2.5 * 2.5);
        var    building     = new StaticBody("nexus", new Point2d(20, 10), circumradius);
        var    unit         = new PhysicsUnit("m1", new Point2d(15, 10), UnitType.MARINE);
        unit.setTarget(new Point2d(20, 10));
        unit.setDestination(new Point2d(20, 10));
        var engine = new PhysicsEngine(new CollisionGrid(4.0), null, 2);

        engine.stepAllLoops(List.of(unit, building), 22, 0, loop -> {});

        double dist          = distance(unit.position(), building.position());
        double minSeparation = circumradius + unit.collisionRadius();
        assertTrue(dist >= minSeparation - 0.1,
                   "Army unit should be pushed out of building circumradius, dist=" + dist
                   + " minSep=" + minSeparation);
    }


    @Test
    void workerAsStaticBodyDeflectsArmy() {
        var worker = new StaticBody("w1", new Point2d(10, 10), 0.375);
        var unit   = new PhysicsUnit("m1", new Point2d(10.2f, 10), UnitType.MARINE);
        var engine = new PhysicsEngine(new CollisionGrid(2.0), null, 2);

        engine.stepAllLoops(List.of(unit, worker), 1, 0, loop -> {});

        double dist   = distance(unit.position(), worker.position());
        double minSep = 0.375 + unit.collisionRadius();
        assertTrue(dist >= minSep - 0.05,
                   "Army unit should be pushed away from worker, dist=" + dist);
        assertEquals(10f, worker.position().x(), 0.01, "Worker should not move");
    }

    @Test
    void callbackReceivesAbsoluteLoopNumber() {
        var unit = new PhysicsUnit("u1", new Point2d(10, 10), UnitType.MARINE);
        var engine = new PhysicsEngine(new CollisionGrid(2.0), null, 2);
        double[] firstLoop = {-1};
        double[] lastLoop = {-1};

        engine.stepAllLoops(List.of(unit), 22, 100.0, loop -> {
            if (firstLoop[0] < 0) firstLoop[0] = loop;
            lastLoop[0] = loop;
        });

        assertEquals(100.0, firstLoop[0], 0.01);
        assertEquals(121.0, lastLoop[0], 0.01);
    }

    private static double distance(Point2d a, Point2d b) {
        double dx = a.x() - b.x();
        double dy = a.y() - b.y();
        return Math.sqrt(dx * dx + dy * dy);
    }
}
