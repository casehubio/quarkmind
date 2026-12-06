package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.SC2Data;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PhysicsConfigConsistencyTest {

    @Test
    void configMatchesSC2DataConstants() {
        PhysicsConfig config = PhysicsConfigLoader.load();
        assertEquals(SC2Data.GAS_WORKERS_PER_BUILDING, config.gas().maxWorkersPerGeyser());
    }

    @Test
    void configurePopulatesSimulatedWorkerFields() {
        PhysicsConfig config = PhysicsConfigLoader.load();
        SimulatedWorker.configure(config);

        assertEquals(config.worker().collisionRadius(), SimulatedWorker.COLLISION_RADIUS);
        assertEquals(config.worker().collisionRadius() * 2, SimulatedWorker.COLLISION_DIAMETER);
        assertEquals(config.minerals().miningDurationLoops(), SimulatedWorker.MINING_DURATION_LOOPS);
        assertEquals(config.gas().harvestDurationLoops(), SimulatedWorker.GAS_HARVEST_DURATION_LOOPS);
        assertEquals(config.gas().approachDockingLoops(), SimulatedWorker.GAS_APPROACH_DOCKING_LOOPS);
        assertEquals(config.worker().acceleration(), SimulatedWorker.ACCELERATION);
        assertEquals(config.worker().deceleration(), SimulatedWorker.DECELERATION);
        assertEquals(config.steering().forceConstant(), SimulatedWorker.STEERING_FORCE_CONSTANT);
        assertEquals(config.steering().returnForceConstant(), SimulatedWorker.RETURN_STEERING_FORCE_CONSTANT);
        assertEquals(config.steering().collisionSpeedFactor(), SimulatedWorker.COLLISION_SPEED_FACTOR);
        assertEquals(config.steering().approachAnimationLoops(), SimulatedWorker.APPROACH_ANIMATION_LOOPS);
        assertEquals(config.steering().rerouteThresholdLoops(), SimulatedWorker.REROUTE_THRESHOLD_LOOPS);
        assertEquals(config.minerals().obstacleRadius(), SimulatedWorker.MINERAL_PATCH_OBSTACLE_RADIUS);
        assertEquals(config.minerals().patchDistance(), MineralPatch.PATCH_DISTANCE);
    }
}
