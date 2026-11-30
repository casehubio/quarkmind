package io.quarkmind.domain;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class BalanceDataGeneratorTest {

    @Test
    void generateBaselineRoundTrips() {
        ObjectNode root = buildBaseline();
        BalanceData bd = BalanceData.loadFromJson(root);

        for (UnitType t : UnitType.values()) {
            assertEquals(SC2Data.trainTimeInLoops(t), bd.trainTimeInLoops(t), "trainTime mismatch: " + t);
            assertEquals(SC2Data.mineralCost(t), bd.mineralCost(t), "mineralCost mismatch: " + t);
            assertEquals(SC2Data.gasCost(t), bd.gasCost(t), "gasCost mismatch: " + t);
            assertEquals((int) SC2Data.supplyCost(t), bd.supplyCost(t), "supplyCost mismatch: " + t);
            assertEquals(SC2Data.maxHealth(t), bd.maxHealth(t), "maxHealth mismatch: " + t);
            assertEquals(SC2Data.maxShields(t), bd.maxShields(t), "maxShields mismatch: " + t);
            assertEquals(SC2Data.unitSpeed(t), bd.unitSpeed(t), "speed mismatch: " + t);
        }

        for (BuildingType t : BuildingType.values()) {
            assertEquals(SC2Data.buildTimeInLoops(t), bd.buildTimeInLoops(t), "buildTime mismatch: " + t);
            assertEquals(SC2Data.mineralCost(t), bd.mineralCost(t), "building mineralCost mismatch: " + t);
            assertEquals(SC2Data.maxBuildingHealth(t), bd.maxBuildingHealth(t), "building maxHealth mismatch: " + t);
        }

        for (UpgradeType t : UpgradeType.values()) {
            assertEquals(SC2Data.upgradeTimeInLoops(t), bd.upgradeTimeInLoops(t), "upgradeTime mismatch: " + t);
            assertEquals(SC2Data.upgradeMineralCost(t), bd.upgradeMineralCost(t), "upgradeMineralCost mismatch: " + t);
            assertEquals(SC2Data.upgradeVespeneCost(t), bd.upgradeGasCost(t), "upgradeGasCost mismatch: " + t);
        }

        for (UnitType t : UnitType.values()) {
            assertEquals(SC2Data.sightRange(t), bd.sightRange(t), "sightRange mismatch: " + t);
            assertEquals(SC2Data.unitAttributes(t), bd.unitAttributes(t), "attributes mismatch: " + t);
        }
    }

    @Test
    @Tag("report")
    void writeBaselineJson() throws Exception {
        ObjectMapper mapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
        ObjectNode root = buildBaseline();

        Path out = Path.of("src/main/resources/balance/baselines/v5_0_16.json");
        java.nio.file.Files.createDirectories(out.getParent());
        mapper.writeValue(out.toFile(), root);
        assertTrue(java.nio.file.Files.exists(out));
    }

    static ObjectNode buildBaseline() {
        ObjectMapper mapper = new ObjectMapper();
        ObjectNode root = mapper.createObjectNode();
        root.put("version", "v5_0_16");

        ObjectNode trainTimes = root.putObject("trainTimes");
        for (UnitType t : UnitType.values()) {
            trainTimes.put(t.name(), SC2Data.trainTimeInLoops(t));
        }

        ObjectNode buildTimes = root.putObject("buildTimes");
        for (BuildingType t : BuildingType.values()) {
            buildTimes.put(t.name(), SC2Data.buildTimeInLoops(t));
        }

        ObjectNode mineralCosts = root.putObject("mineralCosts");
        ObjectNode gasCosts = root.putObject("gasCosts");
        ObjectNode supplyCosts = root.putObject("supplyCosts");
        for (UnitType t : UnitType.values()) {
            mineralCosts.put(t.name(), SC2Data.mineralCost(t));
            gasCosts.put(t.name(), SC2Data.gasCost(t));
            supplyCosts.put(t.name(), (int) SC2Data.supplyCost(t));
        }

        ObjectNode maxHealth = root.putObject("maxHealth");
        ObjectNode maxShields = root.putObject("maxShields");
        for (UnitType t : UnitType.values()) {
            maxHealth.put(t.name(), SC2Data.maxHealth(t));
            maxShields.put(t.name(), SC2Data.maxShields(t));
        }

        ObjectNode maxBuildingHealth = root.putObject("maxBuildingHealth");
        ObjectNode mineralCostsBuilding = root.putObject("mineralCostsBuilding");
        for (BuildingType t : BuildingType.values()) {
            maxBuildingHealth.put(t.name(), SC2Data.maxBuildingHealth(t));
            mineralCostsBuilding.put(t.name(), SC2Data.mineralCost(t));
        }

        ObjectNode unitSpeeds = root.putObject("unitSpeeds");
        for (UnitType t : UnitType.values()) {
            unitSpeeds.put(t.name(), SC2Data.unitSpeed(t));
        }

        ObjectNode upgradeTimes = root.putObject("upgradeTimes");
        ObjectNode upgradeMineralCosts = root.putObject("upgradeMineralCosts");
        ObjectNode upgradeGasCosts = root.putObject("upgradeGasCosts");
        for (UpgradeType t : UpgradeType.values()) {
            upgradeTimes.put(t.name(), SC2Data.upgradeTimeInLoops(t));
            upgradeMineralCosts.put(t.name(), SC2Data.upgradeMineralCost(t));
            upgradeGasCosts.put(t.name(), SC2Data.upgradeVespeneCost(t));
        }

        ObjectNode combatStats = root.putObject("combatStats");
        for (UnitType t : UnitType.values()) {
            UnitCombatStats cs = SC2Data.unitCombatStats(t);
            if (cs != null) {
                ObjectNode entry = combatStats.putObject(t.name());
                entry.put("damage", cs.damagePerAttack());
                entry.put("cooldown", cs.attackCooldownInTicks());
                entry.put("range", cs.attackRange());
                if (!cs.bonusDamageVs().isEmpty()) {
                    ObjectNode bonus = entry.putObject("bonusDamageVs");
                    cs.bonusDamageVs().forEach((attr, dmg) -> bonus.put(attr.name(), dmg));
                }
            }
        }

        ObjectNode unitDefenses = root.putObject("unitDefenses");
        for (UnitType t : UnitType.values()) {
            UnitDefenses ud = SC2Data.unitDefenses(t);
            if (ud != null) {
                ObjectNode entry = unitDefenses.putObject(t.name());
                entry.put("maxHealth", ud.maxHealth());
                entry.put("maxShields", ud.maxShields());
                entry.put("armour", ud.armour());
            }
        }

        ObjectNode unitAttributes = root.putObject("unitAttributes");
        for (UnitType t : UnitType.values()) {
            java.util.Set<UnitAttribute> attrs = SC2Data.unitAttributes(t);
            if (attrs != null && !attrs.isEmpty()) {
                var arr = unitAttributes.putArray(t.name());
                attrs.forEach(a -> arr.add(a.name()));
            }
        }

        ObjectNode sightRanges = root.putObject("sightRanges");
        for (UnitType t : UnitType.values()) {
            sightRanges.put(t.name(), SC2Data.sightRange(t));
        }

        ObjectNode gasCostsBuilding = root.putObject("gasCostsBuilding");
        for (BuildingType t : BuildingType.values()) {
            gasCostsBuilding.put(t.name(), SC2Data.gasCost(t));
        }

        ObjectNode economyLifecycle = root.putObject("economyLifecycle");
        economyLifecycle.put("muleLifetimeLoops", SC2Data.MULE_LIFETIME_LOOPS);
        economyLifecycle.put("muleCargo", SC2Data.MULE_MINERAL_CARGO);
        economyLifecycle.put("muleMiningOverheadLoops", SC2Data.MULE_MINING_OVERHEAD_LOOPS);
        economyLifecycle.put("chronoEnergyCost", SC2Data.CHRONO_BOOST_ENERGY_COST);
        economyLifecycle.put("chronoDurationLoops", SC2Data.CHRONO_BOOST_DURATION_LOOPS);
        economyLifecycle.put("chronoMultiplier", SC2Data.CHRONO_BOOST_MULTIPLIER);
        economyLifecycle.put("nexusStartingEnergy", SC2Data.NEXUS_STARTING_ENERGY);
        economyLifecycle.put("maxCasterEnergy", SC2Data.MAX_CASTER_ENERGY);
        economyLifecycle.put("energyRegenPerLoop", SC2Data.CASTER_ENERGY_REGEN_PER_LOOP);
        economyLifecycle.put("ocStartingEnergy", SC2Data.OC_STARTING_ENERGY);
        economyLifecycle.put("muleCalldownEnergyCost", SC2Data.MULE_CALLDOWN_ENERGY_COST);
        economyLifecycle.put("larvaSpawnInterval", SC2Data.LARVA_SPAWN_INTERVAL);
        economyLifecycle.put("interceptorBuildTime", SC2Data.INTERCEPTOR_BUILD_TIME);

        return root;
    }
}
