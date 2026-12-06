package io.quarkmind.sc2.emulated;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PhysicsConfigLoaderTest {

    @Test
    void loadReturnsConfigWithDefaults() {
        PhysicsConfig config = PhysicsConfigLoader.load();
        assertNotNull(config);

        assertEquals(31.7, config.gas().harvestDurationLoops());
        assertEquals(11.5, config.gas().approachDockingLoops());
        assertEquals(4, config.gas().cargo());
        assertEquals(6, config.gas().richCargo());
        assertEquals(8.0, config.gas().depositLockLoops());
        assertEquals(0.0, config.gas().depositCongestionPerWorker());
        assertEquals(1.5f, config.gas().buildingRadius());
        assertEquals(0.6, config.gas().entrySpeedFraction());
        assertEquals(3, config.gas().maxWorkersPerGeyser());
        assertEquals(1, config.gas().maxInside());

        assertEquals(22.0, config.minerals().miningDurationLoops());
        assertEquals(5, config.minerals().cargo());
        assertEquals(7, config.minerals().richCargo());
        assertEquals(22.0, config.minerals().patchDockingOverheadLoops());
        assertEquals(7.0f, config.minerals().closePatchDistance());
        assertEquals(7.5f, config.minerals().farPatchDistance());
        assertEquals(7.0f, config.minerals().patchDistance());
        assertEquals(1500.0, config.minerals().closePatchMinerals());
        assertEquals(750.0, config.minerals().farPatchMinerals());
        assertEquals(8, config.minerals().patchesPerBase());
        assertEquals(4, config.minerals().closePatchesPerBase());
        assertEquals(1, config.minerals().maxMinersPerPatch());
        assertEquals(0.5f, config.minerals().obstacleRadius());
        assertEquals(1.5f, config.minerals().patchRadius());

        assertEquals(4.9, config.worker().acceleration());
        assertEquals(4.9, config.worker().deceleration());
        assertEquals(3.94, config.worker().speed());
        assertEquals(0.75, config.worker().collisionRadius());
        assertEquals(0.17, config.worker().arrivalThreshold());
        assertEquals(6.1, config.worker().initialStaggerLoops());
        assertEquals(7.0, config.worker().postPickupLoops());
        assertEquals(40.0, config.worker().initialWalkDelayLoops());
        assertEquals(0, config.worker().depositDurationLoops());
        assertEquals(4, config.worker().minMineralWorkersBeforeGas());
        assertEquals(4, config.worker().maxTransferPerExpansion());

        assertEquals(0.1, config.steering().forceConstant());
        assertEquals(0.02, config.steering().returnForceConstant());
        assertEquals(2.0, config.steering().interactionRadius());
        assertEquals(1.0, config.steering().collisionSpeedFactor());
        assertEquals(30.0, config.steering().rerouteThresholdLoops());
        assertEquals(20.0, config.steering().approachAnimationLoops());


    }

    @Test
    void loadReturnsCachedInstance() {
        PhysicsConfig first = PhysicsConfigLoader.load();
        PhysicsConfig second = PhysicsConfigLoader.load();
        assertSame(first, second);
    }
}
