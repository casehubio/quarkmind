package io.quarkmind.domain;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class BalanceDataTest {

    @AfterEach
    void clearCache() {
        BalanceData.clearCache();
    }

    @Test
    void baselineTrainTimesMatchSC2Data() {
        BalanceData bd = BalanceData.baseline();
        for (UnitType t : UnitType.values()) {
            assertEquals(SC2Data.trainTimeInLoops(t), bd.trainTimeInLoops(t), "trainTime mismatch: " + t);
        }
    }

    @Test
    void baselineBuildTimesMatchSC2Data() {
        BalanceData bd = BalanceData.baseline();
        for (BuildingType t : BuildingType.values()) {
            assertEquals(SC2Data.buildTimeInLoops(t), bd.buildTimeInLoops(t), "buildTime mismatch: " + t);
        }
    }

    @Test
    void baselineCostsMatchSC2Data() {
        BalanceData bd = BalanceData.baseline();
        for (UnitType t : UnitType.values()) {
            assertEquals(SC2Data.mineralCost(t), bd.mineralCost(t), "mineralCost mismatch: " + t);
            assertEquals(SC2Data.gasCost(t), bd.gasCost(t), "gasCost mismatch: " + t);
            assertEquals((int) SC2Data.supplyCost(t), bd.supplyCost(t), "supplyCost mismatch: " + t);
        }
    }

    @Test
    void baselineHealthMatchesSC2Data() {
        BalanceData bd = BalanceData.baseline();
        for (UnitType t : UnitType.values()) {
            assertEquals(SC2Data.maxHealth(t), bd.maxHealth(t), "maxHealth mismatch: " + t);
            assertEquals(SC2Data.maxShields(t), bd.maxShields(t), "maxShields mismatch: " + t);
        }
    }

    @Test
    void baselineSpeedsMatchSC2Data() {
        BalanceData bd = BalanceData.baseline();
        for (UnitType t : UnitType.values()) {
            assertEquals(SC2Data.unitSpeed(t), bd.unitSpeed(t), "speed mismatch: " + t);
        }
    }

    @Test
    void unknownUnitFallsBackToSC2Data() {
        BalanceData bd = BalanceData.empty("test");
        assertEquals(SC2Data.trainTimeInLoops(UnitType.MARINE), bd.trainTimeInLoops(UnitType.MARINE));
        assertEquals(SC2Data.unitSpeed(UnitType.PROBE), bd.unitSpeed(UnitType.PROBE));
    }

    @Test
    void overlayOverridesBase() {
        BalanceData base = BalanceData.baseline();
        BalanceData delta = BalanceData.withSingleOverride("trainTimes", UnitType.MARINE, 999);
        BalanceData merged = base.withOverlay(delta);

        assertEquals(999, merged.trainTimeInLoops(UnitType.MARINE));
        assertEquals(base.trainTimeInLoops(UnitType.ZEALOT), merged.trainTimeInLoops(UnitType.ZEALOT));
    }

    @Test
    void overlayPreservesNonOverriddenValues() {
        BalanceData base = BalanceData.baseline();
        BalanceData delta = BalanceData.withSingleOverride("trainTimes", UnitType.MARINE, 999);
        BalanceData merged = base.withOverlay(delta);

        assertEquals(base.mineralCost(UnitType.MARINE), merged.mineralCost(UnitType.MARINE));
        assertEquals(base.unitSpeed(UnitType.MARINE), merged.unitSpeed(UnitType.MARINE));
    }

    @Test
    void baselineIsCached() {
        assertSame(BalanceData.baseline(), BalanceData.baseline());
    }

    @Test
    void versionResolution() {
        assertEquals("v4_9_3", BalanceData.resolveVersion(75000));
        assertEquals("v4_9_3", BalanceData.resolveVersion(75689));
        assertEquals("v5_0_11", BalanceData.resolveVersion(75690));
        assertEquals("v5_0_16", BalanceData.resolveVersion(96000));
    }

    @Test
    void buildingCostsMatchSC2Data() {
        BalanceData bd = BalanceData.baseline();
        for (BuildingType t : BuildingType.values()) {
            assertEquals(SC2Data.mineralCost(t), bd.mineralCost(t), "building mineralCost mismatch: " + t);
            assertEquals(SC2Data.maxBuildingHealth(t), bd.maxBuildingHealth(t), "building maxHealth mismatch: " + t);
        }
    }

    @Test
    void baselineUpgradeTimesMatchSC2Data() {
        BalanceData bd = BalanceData.baseline();
        for (UpgradeType t : UpgradeType.values()) {
            assertEquals(SC2Data.upgradeTimeInLoops(t), bd.upgradeTimeInLoops(t), "upgradeTime mismatch: " + t);
        }
    }

    @Test
    void baselineUpgradeCostsMatchSC2Data() {
        BalanceData bd = BalanceData.baseline();
        for (UpgradeType t : UpgradeType.values()) {
            assertEquals(SC2Data.upgradeMineralCost(t), bd.upgradeMineralCost(t), "upgradeMineralCost mismatch: " + t);
            assertEquals(SC2Data.upgradeVespeneCost(t), bd.upgradeGasCost(t), "upgradeGasCost mismatch: " + t);
        }
    }

}
