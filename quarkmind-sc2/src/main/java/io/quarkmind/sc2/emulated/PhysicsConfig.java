package io.quarkmind.sc2.emulated;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

@ConfigMapping(prefix = "starcraft.physics")
public interface PhysicsConfig {

    Gas gas();

    Minerals minerals();

    Worker worker();

    Steering steering();

    Geometry geometry();

    interface Geometry {
        @WithDefault("1.0")
        double patchHw();

        @WithDefault("0.5")
        double patchHh();

        @WithDefault("2.5")
        double nexusHw();

        @WithDefault("2.5")
        double nexusHh();

        @WithDefault("0.375")
        double arrivalOutlineRadius();

        @WithDefault("0.375")
        double workerDepositRadius();

        @WithDefault("1.5")
        double nexusChamfer();

        @WithDefault("0.353")
        double workerDockRadius();
    }


    interface Gas {
        @WithDefault("31.7")
        double harvestDurationLoops();

        @WithDefault("11.5")
        double approachDockingLoops();

        @WithDefault("4")
        int cargo();

        @WithDefault("6")
        int richCargo();

        @WithDefault("8.0")
        double depositLockLoops();

        @WithDefault("0.0")
        double depositCongestionPerWorker();

        @WithDefault("1.5")
        float buildingRadius();

        @WithDefault("0.6")
        double entrySpeedFraction();


        @WithDefault("3")
        int maxWorkersPerGeyser();

        @WithDefault("1")
        int maxInside();
    }

    interface Minerals {
        @WithDefault("22.0")
        double miningDurationLoops();

        @WithDefault("5")
        int cargo();

        @WithDefault("7")
        int richCargo();

        @WithDefault("22.0")
        double patchDockingOverheadLoops();

        @WithDefault("7.0")
        float closePatchDistance();

        @WithDefault("7.5")
        float farPatchDistance();

        @WithDefault("7.0")
        float patchDistance();

        @WithDefault("1500.0")
        double closePatchMinerals();

        @WithDefault("750.0")
        double farPatchMinerals();

        @WithDefault("8")
        int patchesPerBase();

        @WithDefault("4")
        int closePatchesPerBase();

        @WithDefault("1")
        int maxMinersPerPatch();

        @WithDefault("0.5")
        float obstacleRadius();

        @WithDefault("1.5")
        float patchRadius();
    }

    interface Worker {
        @WithDefault("4.9")
        double acceleration();

        @WithDefault("4.9")
        double deceleration();

        @WithDefault("3.9375")
        double speed();

        @WithDefault("0.75")
        double collisionRadius();

        @WithDefault("0.17")
        double arrivalThreshold();

        @WithDefault("6.1")
        double initialStaggerLoops();

        @WithDefault("8.0")
        double postPickupLoops();

        @WithDefault("40.0")
        double initialWalkDelayLoops();

        @WithDefault("0")
        double depositDurationLoops();

        @WithDefault("4")
        int minMineralWorkersBeforeGas();

        @WithDefault("4")
        int maxTransferPerExpansion();
    }

    interface Steering {
        @WithDefault("30.0")
        double rerouteThresholdLoops();

        @WithDefault("23.0")
        double approachAnimationLoops();
    }
}
