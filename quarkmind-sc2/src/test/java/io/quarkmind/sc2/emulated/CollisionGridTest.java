package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.UnitType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CollisionGridTest {

    @Test
    void detectsOverlappingPair() {
        var a = new PhysicsUnit("a", new Point2d(10, 10), UnitType.MARINE);
        var b = new PhysicsUnit("b", new Point2d(10.5f, 10), UnitType.MARINE);
        var grid = new CollisionGrid(2.0);
        List<PhysicsBody> bodies = List.of(a, b);
        grid.rebuild(bodies);
        var pairs = grid.findOverlappingPairs(bodies);
        assertEquals(1, pairs.size());
    }

    @Test
    void noOverlapWhenFarApart() {
        var a = new PhysicsUnit("a", new Point2d(10, 10), UnitType.MARINE);
        var b = new PhysicsUnit("b", new Point2d(20, 20), UnitType.MARINE);
        var grid = new CollisionGrid(2.0);
        List<PhysicsBody> bodies = List.of(a, b);
        grid.rebuild(bodies);
        var pairs = grid.findOverlappingPairs(bodies);
        assertTrue(pairs.isEmpty());
    }

    @Test
    void matchesBruteForceForManyBodies() {
        var bodies = new ArrayList<PhysicsBody>();
        var rng = new java.util.Random(42);
        for (int i = 0; i < 50; i++) {
            bodies.add(new PhysicsUnit("u" + i,
                new Point2d((float) (rng.nextDouble() * 20), (float) (rng.nextDouble() * 20)),
                UnitType.MARINE));
        }
        var grid = new CollisionGrid(2.0);
        grid.rebuild(bodies);
        var gridPairs = grid.findOverlappingPairs(bodies);

        int bruteCount = 0;
        for (int i = 0; i < bodies.size(); i++) {
            for (int j = i + 1; j < bodies.size(); j++) {
                double dist = distance(bodies.get(i).position(), bodies.get(j).position());
                double minDist = bodies.get(i).collisionRadius() + bodies.get(j).collisionRadius();
                if (dist < minDist) bruteCount++;
            }
        }
        assertEquals(bruteCount, gridPairs.size());
    }

    @Test
    void staticBodiesIncludedInPairs() {
        var unit = new PhysicsUnit("u1", new Point2d(10, 10), UnitType.MARINE);
        var building = new StaticBody("b1", new Point2d(10.3f, 10), 1.0);
        var grid = new CollisionGrid(2.0);
        List<PhysicsBody> bodies = List.of(unit, building);
        grid.rebuild(bodies);
        var pairs = grid.findOverlappingPairs(bodies);
        assertEquals(1, pairs.size());
    }

    @Test
    void deterministicPairOrder() {
        var bodies = new ArrayList<PhysicsBody>();
        for (int i = 0; i < 20; i++) {
            bodies.add(new PhysicsUnit("u" + i,
                new Point2d(10 + (float) (i * 0.3), 10), UnitType.MARINE));
        }
        var grid = new CollisionGrid(2.0);
        grid.rebuild(bodies);
        var pairs1 = grid.findOverlappingPairs(bodies);
        grid.rebuild(bodies);
        var pairs2 = grid.findOverlappingPairs(bodies);
        assertEquals(pairs1.size(), pairs2.size());
        for (int i = 0; i < pairs1.size(); i++) {
            assertArrayEquals(pairs1.get(i), pairs2.get(i));
        }
    }

    private static double distance(Point2d a, Point2d b) {
        double dx = a.x() - b.x();
        double dy = a.y() - b.y();
        return Math.sqrt(dx * dx + dy * dy);
    }
}
