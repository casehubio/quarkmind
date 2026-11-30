package io.quarkmind.domain;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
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


    @Test
    void baselineCombatStatsMatchSC2Data() {
        BalanceData bd = BalanceData.baseline();
        for (UnitType t : UnitType.values()) {
            UnitCombatStats expected = SC2Data.unitCombatStats(t);
            UnitCombatStats actual   = bd.unitCombatStats(t);
            if (expected == null) {
                assertNull(actual, "unexpected combatStats for: " + t);
            } else {
                assertNotNull(actual, "missing combatStats for: " + t);
                assertEquals(expected.damagePerAttack(), actual.damagePerAttack(), "damage mismatch: " + t);
                assertEquals(expected.attackCooldownInTicks(), actual.attackCooldownInTicks(), "cooldown mismatch: " + t);
                assertEquals(expected.attackRange(), actual.attackRange(), "range mismatch: " + t);
            }
        }
    }

    @Test
    void baselineDefensesMatchSC2Data() {
        BalanceData bd = BalanceData.baseline();
        for (UnitType t : UnitType.values()) {
            UnitDefenses expected = SC2Data.unitDefenses(t);
            UnitDefenses actual   = bd.unitDefenses(t);
            if (expected == null) {
                assertNull(actual, "unexpected defenses for: " + t);
            } else {
                assertNotNull(actual, "missing defenses for: " + t);
                assertEquals(expected.maxHealth(), actual.maxHealth(), "HP mismatch: " + t);
                assertEquals(expected.maxShields(), actual.maxShields(), "shields mismatch: " + t);
                assertEquals(expected.armour(), actual.armour(), "armour mismatch: " + t);
            }
        }
    }

    @Test
    void baselineAttributesMatchSC2Data() {
        BalanceData bd = BalanceData.baseline();
        for (UnitType t : UnitType.values()) {
            assertEquals(SC2Data.unitAttributes(t), bd.unitAttributes(t), "attributes mismatch: " + t);
        }
    }

    @Test
    void baselineSightRangesMatchSC2Data() {
        BalanceData bd = BalanceData.baseline();
        for (UnitType t : UnitType.values()) {
            assertEquals(SC2Data.sightRange(t), bd.sightRange(t), "sightRange mismatch: " + t);
        }
    }

    @Test
    void baselineBuildingGasCostsMatchSC2Data() {
        BalanceData bd = BalanceData.baseline();
        for (BuildingType t : BuildingType.values()) {
            assertEquals(SC2Data.gasCost(t), bd.gasCost(t), "building gasCost mismatch: " + t);
        }
    }

    @Test
    void baselineEconomyLifecycleMatchesSC2Data() {
        BalanceData bd = BalanceData.baseline();
        assertEquals(SC2Data.MULE_LIFETIME_LOOPS, bd.muleLifetimeLoops());
        assertEquals(SC2Data.MULE_MINERAL_CARGO, bd.muleCargo());
        assertEquals(SC2Data.MULE_MINING_OVERHEAD_LOOPS, bd.muleMiningOverheadLoops());
        assertEquals(SC2Data.CHRONO_BOOST_ENERGY_COST, bd.chronoEnergyCost());
        assertEquals(SC2Data.CHRONO_BOOST_DURATION_LOOPS, bd.chronoDurationLoops());
        assertEquals(SC2Data.CHRONO_BOOST_MULTIPLIER, bd.chronoMultiplier());
        assertEquals(SC2Data.NEXUS_STARTING_ENERGY, bd.nexusStartingEnergy());
        assertEquals(SC2Data.MAX_CASTER_ENERGY, bd.maxCasterEnergy());
        assertEquals(SC2Data.CASTER_ENERGY_REGEN_PER_LOOP, bd.energyRegenPerLoop(), 0.000001);
        assertEquals(SC2Data.OC_STARTING_ENERGY, bd.ocStartingEnergy());
        assertEquals(SC2Data.MULE_CALLDOWN_ENERGY_COST, bd.muleCalldownEnergyCost());
        assertEquals(SC2Data.LARVA_SPAWN_INTERVAL, bd.larvaSpawnInterval());
        assertEquals(SC2Data.INTERCEPTOR_BUILD_TIME, bd.interceptorBuildTime());
    }
}
