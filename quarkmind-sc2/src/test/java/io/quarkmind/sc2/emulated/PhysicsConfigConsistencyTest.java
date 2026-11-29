package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.SC2Data;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PhysicsConfigConsistencyTest {

    @Test
    void configMatchesSC2DataConstants() {
        PhysicsConfig config = PhysicsConfigLoader.load();

        assertEquals(SC2Data.GAS_WORKERS_PER_BUILDING, config.gas().maxWorkersPerGeyser());
        assertEquals(SC2Data.MULE_LIFETIME_LOOPS, config.mule().lifetimeLoops());
        assertEquals(SC2Data.MULE_MINERAL_CARGO, config.mule().cargo());
        assertEquals(SC2Data.MULE_MINING_OVERHEAD_LOOPS, config.mule().miningOverheadLoops());
        assertEquals(SC2Data.CHRONO_BOOST_ENERGY_COST, config.chrono().energyCost());
        assertEquals(SC2Data.CHRONO_BOOST_DURATION_LOOPS, config.chrono().durationLoops());
        assertEquals(SC2Data.CHRONO_BOOST_MULTIPLIER, config.chrono().multiplier());
        assertEquals(SC2Data.NEXUS_STARTING_ENERGY, config.chrono().nexusStartingEnergy());
        assertEquals(SC2Data.MAX_CASTER_ENERGY, config.energy().maxCasterEnergy());
        assertEquals(SC2Data.CASTER_ENERGY_REGEN_PER_LOOP, config.energy().regenPerLoop(), 0.000001);
        assertEquals(SC2Data.OC_STARTING_ENERGY, config.energy().ocStartingEnergy());
        assertEquals(SC2Data.MULE_CALLDOWN_ENERGY_COST, config.energy().muleCalldownEnergyCost());
        assertEquals(SC2Data.LARVA_SPAWN_INTERVAL, config.zerg().larvaSpawnInterval());
        assertEquals(SC2Data.INTERCEPTOR_BUILD_TIME, config.zerg().interceptorBuildTime());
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
        assertEquals(config.steering().collisionSpeedFactor(), SimulatedWorker.COLLISION_SPEED_FACTOR);
        assertEquals(config.steering().approachAnimationLoops(), SimulatedWorker.APPROACH_ANIMATION_LOOPS);
        assertEquals(config.steering().rerouteThresholdLoops(), SimulatedWorker.REROUTE_THRESHOLD_LOOPS);
        assertEquals(config.minerals().obstacleRadius(), SimulatedWorker.MINERAL_PATCH_OBSTACLE_RADIUS);
        assertEquals(config.minerals().patchDistance(), MineralPatch.PATCH_DISTANCE);
    }
}
