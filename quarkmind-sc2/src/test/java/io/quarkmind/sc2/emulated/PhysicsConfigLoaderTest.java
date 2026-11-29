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
        assertEquals(5.0, config.gas().interactionRadius());
        assertEquals(3, config.gas().maxWorkersPerGeyser());
        assertEquals(1, config.gas().maxInside());

        assertEquals(22.0, config.minerals().miningDurationLoops());
        assertEquals(5, config.minerals().cargo());
        assertEquals(7, config.minerals().richCargo());
        assertEquals(22.0, config.minerals().patchDockingOverheadLoops());
        assertEquals(6.7f, config.minerals().closePatchDistance());
        assertEquals(7.5f, config.minerals().farPatchDistance());
        assertEquals(7.0f, config.minerals().patchDistance());
        assertEquals(1500.0, config.minerals().closePatchMinerals());
        assertEquals(750.0, config.minerals().farPatchMinerals());
        assertEquals(8, config.minerals().patchesPerBase());
        assertEquals(4, config.minerals().closePatchesPerBase());
        assertEquals(1, config.minerals().maxMinersPerPatch());
        assertEquals(0.5f, config.minerals().obstacleRadius());
        assertEquals(1.0f, config.minerals().patchRadius());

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

        assertEquals(1.5, config.steering().forceConstant());
        assertEquals(6.0, config.steering().interactionRadius());
        assertEquals(1.0, config.steering().collisionSpeedFactor());
        assertEquals(30.0, config.steering().rerouteThresholdLoops());
        assertEquals(20.0, config.steering().approachAnimationLoops());

        assertEquals(25.0, config.mule().cargo());
        assertEquals(1452, config.mule().lifetimeLoops());
        assertEquals(20.0, config.mule().miningOverheadLoops());

        assertEquals(50.0, config.chrono().energyCost());
        assertEquals(448, config.chrono().durationLoops());
        assertEquals(0.5, config.chrono().multiplier());
        assertEquals(50.0, config.chrono().nexusStartingEnergy());

        assertEquals(200.0, config.energy().maxCasterEnergy());
        assertEquals(0.025112, config.energy().regenPerLoop(), 0.000001);
        assertEquals(50.0, config.energy().ocStartingEnergy());
        assertEquals(50.0, config.energy().muleCalldownEnergyCost());

        assertEquals(246, config.zerg().larvaSpawnInterval());
        assertEquals(202, config.zerg().interceptorBuildTime());
    }

    @Test
    void loadReturnsCachedInstance() {
        PhysicsConfig first = PhysicsConfigLoader.load();
        PhysicsConfig second = PhysicsConfigLoader.load();
        assertSame(first, second);
    }
}
