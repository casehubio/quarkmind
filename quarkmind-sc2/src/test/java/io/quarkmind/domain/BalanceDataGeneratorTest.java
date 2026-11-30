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
    }

    @Test
    @Tag("report")
    void writeBaselineJson() throws Exception {
        ObjectMapper mapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
        ObjectNode root = buildBaseline();

        Path out = Path.of("quarkmind-sc2/src/main/resources/balance/baselines/v5_0_16.json");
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

        return root;
    }
}
