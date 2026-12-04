package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.UnitType;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PhysicsUnitTest {

    @Test
    void createdWithCorrectSpeedFromSC2Data() {
        var pu = new PhysicsUnit("u1", new Point2d(10, 10), UnitType.MARINE);
        assertEquals(3.15, pu.maxSpeed(), 0.01);
        assertEquals(0.0, pu.currentSpeed());
        assertFalse(pu.isStatic());
    }

    @Test
    void positionIsMutable() {
        var pu = new PhysicsUnit("u1", new Point2d(10, 10), UnitType.STALKER);
        pu.setPosition(new Point2d(15, 20));
        assertEquals(15f, pu.position().x(), 0.01);
        assertEquals(20f, pu.position().y(), 0.01);
    }

    @Test
    void setWaypointsPreservesSpeedAndSetsFirstTarget() {
        var pu = new PhysicsUnit("u1", new Point2d(10, 10), UnitType.ZEALOT);
        pu.setCurrentSpeed(2.0);
        var wp = new ArrayDeque<>(List.of(
            new Point2d(12, 12), new Point2d(14, 14)));
        pu.setWaypoints(wp);
        assertEquals(2.0, pu.currentSpeed());
        assertEquals(12f, pu.target().x(), 0.01);
    }

    @Test
    void updateTypeRefreshesSpeedAndRadius() {
        var pu = new PhysicsUnit("u1", new Point2d(10, 10), UnitType.MARINE);
        double marineSpeed = pu.maxSpeed();
        double marineRadius = pu.collisionRadius();
        pu.updateType(UnitType.MARAUDER);
        assertNotEquals(marineSpeed, pu.maxSpeed());
        assertEquals(2.25, pu.maxSpeed(), 0.01);
        assertNotEquals(marineRadius, pu.collisionRadius());
        assertEquals(0.5625, pu.collisionRadius(), 0.001);
    }

    @Test
    void destinationAndTargetAreSeparate() {
        var pu = new PhysicsUnit("u1", new Point2d(10, 10), UnitType.MARINE);
        pu.setDestination(new Point2d(50, 50));
        var wp = new ArrayDeque<>(List.of(
            new Point2d(20, 20), new Point2d(30, 30)));
        pu.setWaypoints(wp);
        assertEquals(20f, pu.target().x(), 0.01);
        assertEquals(50f, pu.destination().x(), 0.01);
    }

    @Test
    void collisionRadiusFromSC2Data() {
        var marine = new PhysicsUnit("m1", new Point2d(0, 0), UnitType.MARINE);
        assertEquals(0.375, marine.collisionRadius(), 0.001);
        var ultra = new PhysicsUnit("u1", new Point2d(0, 0), UnitType.ULTRALISK);
        assertEquals(1.0, ultra.collisionRadius(), 0.001);
    }

    @Test
    void arrivalThresholdIsSmall() {
        var pu = new PhysicsUnit("u1", new Point2d(10, 10), UnitType.MARINE);
        assertTrue(pu.arrivalThreshold() > 0);
        assertTrue(pu.arrivalThreshold() < 1.0);
    }

    @Test
    void staticBodyIsStatic() {
        var sb = new StaticBody("b1", new Point2d(10, 10), 2.0);
        assertTrue(sb.isStatic());
        assertEquals(2.0, sb.collisionRadius(), 0.001);
        assertEquals(0, sb.maxSpeed());
        sb.setPosition(new Point2d(20f, 20f));
        assertEquals(10f, sb.position().x(), 0.01); // no-op
    }
}
