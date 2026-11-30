# BalanceData Extraction Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> subagent-driven-development (recommended) or executing-plans to
> implement this plan task-by-task. Each task follows TDD
> (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Focal issue:** #402 — Extend BalanceData for behavioral parameters
**Issue group:** #402

**Goal:** Extract all Blizzard balance values from the SC2Data monolith into BalanceData — a sparse JSON overlay system with per-patch delta chaining. Move economy lifecycle constants from PhysicsConfig to BalanceData.

**Architecture:** BalanceData is an immutable class holding `EnumMap<K, V>` per category. Each accessor falls back to SC2Data via `getOrDefault`. Baseline JSON is generated from current SC2Data by a test. Per-patch delta files contain only changed values, chained by build number. PhysicsConfig retains only empirically calibrated worker simulation parameters.

**Tech Stack:** Java 21, Quarkus (SmallRye Config), Jackson (JSON), JUnit 5

## Global Constraints

- SC2Data constants remain as fallback values — no deletion
- BalanceData.baseline() must return values identical to SC2Data for all categories
- All 3457+ existing tests must pass after each batch
- Domain model (`io.quarkmind.domain`) is plain Java — no CDI annotations
- `UpgradeCost` is private in SC2Data — BalanceData stores mineral/gas costs in separate maps
- `UnitCombatStats.bonusDamageVs` is `Map<UnitAttribute, Integer>` — needs nested JSON deserialization
- `UnitAttributes` are `Set<UnitAttribute>` — JSON as string arrays

---

## Batch 1: BalanceData core with original 10 categories

### Task 1: Create BalanceData with core overlay pattern and baseline generator

**Files:**
- Create: `quarkmind-sc2/src/main/java/io/quarkmind/domain/BalanceData.java`
- Create: `quarkmind-sc2/src/main/resources/balance/baselines/v5_0_16.json`
- Test: `quarkmind-sc2/src/test/java/io/quarkmind/domain/BalanceDataTest.java`
- Test: `quarkmind-sc2/src/test/java/io/quarkmind/domain/BalanceDataGeneratorTest.java`

**Interfaces:**
- Consumes: `SC2Data` static methods (trainTimeInLoops, buildTimeInLoops, mineralCost, gasCost, supplyCost, maxHealth, maxShields, maxBuildingHealth, unitSpeed)
- Produces: `BalanceData.baseline()`, `BalanceData.resolve(int baseBuild)`, all 10 accessor methods with SC2Data fallback

- [ ] **Step 1: Write failing test — baseline loading returns SC2Data values**

```java
// BalanceDataTest.java
package io.quarkmind.domain;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BalanceDataTest {

    @Test
    void baselineTrainTimesMatchSC2Data() {
        BalanceData bd = BalanceData.baseline();
        assertEquals(SC2Data.trainTimeInLoops(UnitType.MARINE), bd.trainTimeInLoops(UnitType.MARINE));
        assertEquals(SC2Data.trainTimeInLoops(UnitType.ZEALOT), bd.trainTimeInLoops(UnitType.ZEALOT));
        assertEquals(SC2Data.trainTimeInLoops(UnitType.ZERGLING), bd.trainTimeInLoops(UnitType.ZERGLING));
    }

    @Test
    void baselineBuildTimesMatchSC2Data() {
        BalanceData bd = BalanceData.baseline();
        assertEquals(SC2Data.buildTimeInLoops(BuildingType.BARRACKS), bd.buildTimeInLoops(BuildingType.BARRACKS));
        assertEquals(SC2Data.buildTimeInLoops(BuildingType.GATEWAY), bd.buildTimeInLoops(BuildingType.GATEWAY));
    }

    @Test
    void baselineCostsMatchSC2Data() {
        BalanceData bd = BalanceData.baseline();
        assertEquals(SC2Data.mineralCost(UnitType.MARINE), bd.mineralCost(UnitType.MARINE));
        assertEquals(SC2Data.gasCost(UnitType.STALKER), bd.gasCost(UnitType.STALKER));
        assertEquals(SC2Data.supplyCost(UnitType.MARINE), bd.supplyCost(UnitType.MARINE));
    }

    @Test
    void baselineHealthMatchesSC2Data() {
        BalanceData bd = BalanceData.baseline();
        assertEquals(SC2Data.maxHealth(UnitType.MARINE), bd.maxHealth(UnitType.MARINE));
        assertEquals(SC2Data.maxShields(UnitType.ZEALOT), bd.maxShields(UnitType.ZEALOT));
    }

    @Test
    void baselineSpeedsMatchSC2Data() {
        BalanceData bd = BalanceData.baseline();
        assertEquals(SC2Data.unitSpeed(UnitType.MARINE), bd.unitSpeed(UnitType.MARINE));
        assertEquals(SC2Data.unitSpeed(UnitType.PROBE), bd.unitSpeed(UnitType.PROBE));
    }

    @Test
    void unknownUnitFallsBackToSC2Data() {
        BalanceData bd = BalanceData.empty("test");
        assertEquals(SC2Data.trainTimeInLoops(UnitType.MARINE), bd.trainTimeInLoops(UnitType.MARINE));
    }

    @Test
    void overlayOverridesBase() {
        BalanceData base = BalanceData.baseline();
        int originalTime = base.trainTimeInLoops(UnitType.MARINE);

        BalanceData delta = BalanceData.fromTrainTimeOverride(UnitType.MARINE, 999);
        BalanceData merged = base.withOverlay(delta);

        assertEquals(999, merged.trainTimeInLoops(UnitType.MARINE));
        assertEquals(base.trainTimeInLoops(UnitType.ZEALOT), merged.trainTimeInLoops(UnitType.ZEALOT));
    }

    @Test
    void baselineIsCached() {
        assertSame(BalanceData.baseline(), BalanceData.baseline());
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn test -pl quarkmind-sc2 -Dtest=BalanceDataTest -q`
Expected: FAIL — BalanceData class does not exist

- [ ] **Step 3: Implement BalanceData.java**

Port the design pattern from issue-365. The class is in `io.quarkmind.domain` (plain Java, no CDI).

```java
package io.quarkmind.domain;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class BalanceData {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Map<String, BalanceData> CACHE = new ConcurrentHashMap<>();

    private final String version;
    private final EnumMap<UnitType, Integer> trainTimes;
    private final EnumMap<BuildingType, Integer> buildTimes;
    private final EnumMap<UnitType, Integer> mineralCosts;
    private final EnumMap<UnitType, Integer> gasCosts;
    private final EnumMap<UnitType, Integer> supplyCosts;
    private final EnumMap<UnitType, Integer> maxHealth;
    private final EnumMap<UnitType, Integer> maxShields;
    private final EnumMap<BuildingType, Integer> maxBuildingHealth;
    private final EnumMap<BuildingType, Integer> mineralCostsBuilding;
    private final EnumMap<UnitType, Double> unitSpeeds;

    private BalanceData(String version,
                        EnumMap<UnitType, Integer> trainTimes,
                        EnumMap<BuildingType, Integer> buildTimes,
                        EnumMap<UnitType, Integer> mineralCosts,
                        EnumMap<UnitType, Integer> gasCosts,
                        EnumMap<UnitType, Integer> supplyCosts,
                        EnumMap<UnitType, Integer> maxHealth,
                        EnumMap<UnitType, Integer> maxShields,
                        EnumMap<BuildingType, Integer> maxBuildingHealth,
                        EnumMap<BuildingType, Integer> mineralCostsBuilding,
                        EnumMap<UnitType, Double> unitSpeeds) {
        this.version = version;
        this.trainTimes = trainTimes;
        this.buildTimes = buildTimes;
        this.mineralCosts = mineralCosts;
        this.gasCosts = gasCosts;
        this.supplyCosts = supplyCosts;
        this.maxHealth = maxHealth;
        this.maxShields = maxShields;
        this.maxBuildingHealth = maxBuildingHealth;
        this.mineralCostsBuilding = mineralCostsBuilding;
        this.unitSpeeds = unitSpeeds;
    }

    public String version() { return version; }

    // --- Accessors with SC2Data fallback ---

    public int trainTimeInLoops(UnitType type) {
        return trainTimes.getOrDefault(type, SC2Data.trainTimeInLoops(type));
    }

    public int trainTimeInTicks(UnitType type) {
        return trainTimeInLoops(type) / SC2Data.LOOPS_PER_TICK;
    }

    public int buildTimeInLoops(BuildingType type) {
        return buildTimes.getOrDefault(type, SC2Data.buildTimeInLoops(type));
    }

    public int mineralCost(UnitType type) {
        return mineralCosts.getOrDefault(type, SC2Data.mineralCost(type));
    }

    public int gasCost(UnitType type) {
        return gasCosts.getOrDefault(type, SC2Data.gasCost(type));
    }

    public int supplyCost(UnitType type) {
        return supplyCosts.getOrDefault(type, (int) SC2Data.supplyCost(type));
    }

    public int maxHealth(UnitType type) {
        return maxHealth.getOrDefault(type, SC2Data.maxHealth(type));
    }

    public int maxShields(UnitType type) {
        return maxShields.getOrDefault(type, SC2Data.maxShields(type));
    }

    public int maxBuildingHealth(BuildingType type) {
        return maxBuildingHealth.getOrDefault(type, SC2Data.maxBuildingHealth(type));
    }

    public int mineralCost(BuildingType type) {
        return mineralCostsBuilding.getOrDefault(type, SC2Data.mineralCost(type));
    }

    public double unitSpeed(UnitType type) {
        return unitSpeeds.getOrDefault(type, SC2Data.unitSpeed(type));
    }

    // --- Overlay merge ---

    public BalanceData withOverlay(BalanceData delta) {
        return new BalanceData(
            delta.version,
            merge(this.trainTimes, delta.trainTimes),
            mergeBldg(this.buildTimes, delta.buildTimes),
            merge(this.mineralCosts, delta.mineralCosts),
            merge(this.gasCosts, delta.gasCosts),
            merge(this.supplyCosts, delta.supplyCosts),
            merge(this.maxHealth, delta.maxHealth),
            merge(this.maxShields, delta.maxShields),
            mergeBldg(this.maxBuildingHealth, delta.maxBuildingHealth),
            mergeBldg(this.mineralCostsBuilding, delta.mineralCostsBuilding),
            mergeDouble(this.unitSpeeds, delta.unitSpeeds));
    }

    // --- Factory methods ---

    public static BalanceData baseline() {
        return CACHE.computeIfAbsent("v5_0_16", k -> loadFromClasspath("balance/baselines/v5_0_16.json"));
    }

    public static BalanceData resolve(int baseBuild) {
        String version = resolveVersion(baseBuild);
        return CACHE.computeIfAbsent(version, k -> buildForVersion(version));
    }

    public static BalanceData empty(String version) {
        return new BalanceData(version,
            new EnumMap<>(UnitType.class), new EnumMap<>(BuildingType.class),
            new EnumMap<>(UnitType.class), new EnumMap<>(UnitType.class),
            new EnumMap<>(UnitType.class), new EnumMap<>(UnitType.class),
            new EnumMap<>(UnitType.class), new EnumMap<>(BuildingType.class),
            new EnumMap<>(BuildingType.class), new EnumMap<>(UnitType.class));
    }

    static BalanceData fromTrainTimeOverride(UnitType type, int loops) {
        var map = new EnumMap<UnitType, Integer>(UnitType.class);
        map.put(type, loops);
        BalanceData bd = empty("override");
        return new BalanceData("override", map, bd.buildTimes, bd.mineralCosts,
            bd.gasCosts, bd.supplyCosts, bd.maxHealth, bd.maxShields,
            bd.maxBuildingHealth, bd.mineralCostsBuilding, bd.unitSpeeds);
    }

    public static void clearCache() { CACHE.clear(); }

    // --- JSON loading ---

    public static BalanceData loadFromClasspath(String resourcePath) {
        try (InputStream is = BalanceData.class.getClassLoader().getResourceAsStream(resourcePath)) {
            if (is == null) return empty("fallback");
            return loadFromJson(MAPPER.readTree(is));
        } catch (IOException e) {
            return empty("fallback");
        }
    }

    public static BalanceData loadFromFile(Path path) throws IOException {
        return loadFromJson(MAPPER.readTree(path.toFile()));
    }

    static BalanceData loadFromJson(JsonNode root) {
        String version = root.has("version") ? root.get("version").asText() : "unknown";
        var tt = readUnitIntMap(root, "trainTimes");
        var bt = readBuildingIntMap(root, "buildTimes");
        var mc = readUnitIntMap(root, "mineralCosts");
        var gc = readUnitIntMap(root, "gasCosts");
        var sc = readUnitIntMap(root, "supplyCosts");
        var hp = readUnitIntMap(root, "maxHealth");
        var sh = readUnitIntMap(root, "maxShields");
        var bh = readBuildingIntMap(root, "maxBuildingHealth");
        var bm = readBuildingIntMap(root, "mineralCostsBuilding");
        var sp = readUnitDoubleMap(root, "unitSpeeds");

        if (root.has("changes")) {
            JsonNode changes = root.get("changes");
            overrideUnitInt(tt, changes, "trainTimes");
            overrideBuildingInt(bt, changes, "buildTimes");
            overrideUnitInt(mc, changes, "mineralCosts");
            overrideUnitInt(gc, changes, "gasCosts");
            overrideUnitInt(sc, changes, "supplyCosts");
            overrideUnitInt(hp, changes, "maxHealth");
            overrideUnitInt(sh, changes, "maxShields");
            overrideBuildingInt(bh, changes, "maxBuildingHealth");
            overrideBuildingInt(bm, changes, "mineralCostsBuilding");
            overrideUnitDouble(sp, changes, "unitSpeeds");
        }

        return new BalanceData(version, tt, bt, mc, gc, sc, hp, sh, bh, bm, sp);
    }

    // --- Version resolution ---

    private static final int[][] VERSION_MAP = {
        {75689,  0},   // v4.9.3
        {88500,  11},  // v5.0.11
        {90500,  12},  // v5.0.12
        {93000,  13},  // v5.0.13
        {94000,  14},  // v5.0.14
        {95000,  15},  // v5.0.15
        {96000,  16},  // v5.0.16
        {Integer.MAX_VALUE, 17},
    };

    private static final String[] PATCH_CHAIN = {
        "v5_0_11", "v5_0_12", "v5_0_13", "v5_0_14", "v5_0_15", "v5_0_16", "v5_0_17"
    };

    static String resolveVersion(int baseBuild) {
        int patchNum = 0;
        for (int[] entry : VERSION_MAP) {
            if (baseBuild <= entry[0]) { patchNum = entry[1]; break; }
        }
        return patchNum == 0 ? "v4_9_3" : "v5_0_" + patchNum;
    }

    private static BalanceData buildForVersion(String version) {
        BalanceData result = baseline();
        if ("v5_0_16".equals(version)) return result;
        for (String patch : PATCH_CHAIN) {
            BalanceData delta = tryLoadClasspath("balance/patches/" + patch + ".json");
            if (delta != null) result = result.withOverlay(delta);
            if (patch.equals(version)) break;
        }
        return result;
    }

    private static BalanceData tryLoadClasspath(String path) {
        try (InputStream is = BalanceData.class.getClassLoader().getResourceAsStream(path)) {
            if (is == null) return null;
            return loadFromJson(MAPPER.readTree(is));
        } catch (IOException e) { return null; }
    }

    // --- EnumMap readers ---

    private static EnumMap<UnitType, Integer> readUnitIntMap(JsonNode root, String field) {
        var map = new EnumMap<UnitType, Integer>(UnitType.class);
        JsonNode node = root.get(field);
        if (node == null) return map;
        node.fields().forEachRemaining(e -> {
            try { map.put(UnitType.valueOf(e.getKey()), e.getValue().asInt()); }
            catch (IllegalArgumentException ignored) {}
        });
        return map;
    }

    private static EnumMap<BuildingType, Integer> readBuildingIntMap(JsonNode root, String field) {
        var map = new EnumMap<BuildingType, Integer>(BuildingType.class);
        JsonNode node = root.get(field);
        if (node == null) return map;
        node.fields().forEachRemaining(e -> {
            try { map.put(BuildingType.valueOf(e.getKey()), e.getValue().asInt()); }
            catch (IllegalArgumentException ignored) {}
        });
        return map;
    }

    private static EnumMap<UnitType, Double> readUnitDoubleMap(JsonNode root, String field) {
        var map = new EnumMap<UnitType, Double>(UnitType.class);
        JsonNode node = root.get(field);
        if (node == null) return map;
        node.fields().forEachRemaining(e -> {
            try { map.put(UnitType.valueOf(e.getKey()), e.getValue().asDouble()); }
            catch (IllegalArgumentException ignored) {}
        });
        return map;
    }

    private static void overrideUnitInt(EnumMap<UnitType, Integer> target, JsonNode changes, String field) {
        JsonNode node = changes.get(field);
        if (node == null) return;
        node.fields().forEachRemaining(e -> {
            try { target.put(UnitType.valueOf(e.getKey()), e.getValue().asInt()); }
            catch (IllegalArgumentException ignored) {}
        });
    }

    private static void overrideBuildingInt(EnumMap<BuildingType, Integer> target, JsonNode changes, String field) {
        JsonNode node = changes.get(field);
        if (node == null) return;
        node.fields().forEachRemaining(e -> {
            try { target.put(BuildingType.valueOf(e.getKey()), e.getValue().asInt()); }
            catch (IllegalArgumentException ignored) {}
        });
    }

    private static void overrideUnitDouble(EnumMap<UnitType, Double> target, JsonNode changes, String field) {
        JsonNode node = changes.get(field);
        if (node == null) return;
        node.fields().forEachRemaining(e -> {
            try { target.put(UnitType.valueOf(e.getKey()), e.getValue().asDouble()); }
            catch (IllegalArgumentException ignored) {}
        });
    }

    private static EnumMap<UnitType, Integer> merge(EnumMap<UnitType, Integer> base, EnumMap<UnitType, Integer> over) {
        var r = new EnumMap<>(base); r.putAll(over); return r;
    }

    private static EnumMap<BuildingType, Integer> mergeBldg(EnumMap<BuildingType, Integer> base, EnumMap<BuildingType, Integer> over) {
        var r = new EnumMap<>(base); r.putAll(over); return r;
    }

    private static EnumMap<UnitType, Double> mergeDouble(EnumMap<UnitType, Double> base, EnumMap<UnitType, Double> over) {
        var r = new EnumMap<>(base); r.putAll(over); return r;
    }
}
```

- [ ] **Step 4: Write baseline JSON generator test**

```java
// BalanceDataGeneratorTest.java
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
    void generateBaselineRoundTrips() throws Exception {
        ObjectMapper mapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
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

        BalanceData bd = BalanceData.loadFromJson(root);
        for (UnitType t : UnitType.values()) {
            assertEquals(SC2Data.trainTimeInLoops(t), bd.trainTimeInLoops(t), "trainTime mismatch: " + t);
            assertEquals(SC2Data.mineralCost(t), bd.mineralCost(t), "mineralCost mismatch: " + t);
            assertEquals(SC2Data.unitSpeed(t), bd.unitSpeed(t), "speed mismatch: " + t);
        }
    }

    @Test
    @Tag("report")
    void writeBaselineJson() throws Exception {
        ObjectMapper mapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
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

        ObjectNode health = root.putObject("maxHealth");
        ObjectNode shields = root.putObject("maxShields");
        for (UnitType t : UnitType.values()) {
            health.put(t.name(), SC2Data.maxHealth(t));
            shields.put(t.name(), SC2Data.maxShields(t));
        }

        ObjectNode bldgHealth = root.putObject("maxBuildingHealth");
        ObjectNode bldgMineral = root.putObject("mineralCostsBuilding");
        for (BuildingType t : BuildingType.values()) {
            bldgHealth.put(t.name(), SC2Data.maxBuildingHealth(t));
            bldgMineral.put(t.name(), SC2Data.mineralCost(t));
        }

        ObjectNode speeds = root.putObject("unitSpeeds");
        for (UnitType t : UnitType.values()) {
            speeds.put(t.name(), SC2Data.unitSpeed(t));
        }

        Path out = Path.of("quarkmind-sc2/src/main/resources/balance/baselines/v5_0_16.json");
        java.nio.file.Files.createDirectories(out.getParent());
        mapper.writeValue(out.toFile(), root);
        assertTrue(java.nio.file.Files.exists(out));
    }
}
```

- [ ] **Step 5: Generate baseline JSON**

Run: `mvn test -pl quarkmind-sc2 -Dtest=BalanceDataGeneratorTest#writeBaselineJson -Preport -q`

This writes `balance/baselines/v5_0_16.json`.

- [ ] **Step 6: Run all BalanceData tests**

Run: `mvn test -pl quarkmind-sc2 -Dtest=BalanceDataTest,BalanceDataGeneratorTest -q`
Expected: PASS — all tests green

- [ ] **Step 7: Commit**

```bash
git add quarkmind-sc2/src/main/java/io/quarkmind/domain/BalanceData.java
git add quarkmind-sc2/src/main/resources/balance/
git add quarkmind-sc2/src/test/java/io/quarkmind/domain/BalanceDataTest.java
git add quarkmind-sc2/src/test/java/io/quarkmind/domain/BalanceDataGeneratorTest.java
git commit -m "feat(#402): add BalanceData with 10-category JSON overlay and baseline generator

Sparse EnumMap overlay on SC2Data with per-patch delta chaining.
Baseline JSON generated from current SC2Data values.

Refs #402"
```

---

## Batch 2: Upgrade categories + consumer wiring

### Task 2: Add upgrade times/costs to BalanceData

**Files:**
- Modify: `quarkmind-sc2/src/main/java/io/quarkmind/domain/BalanceData.java`
- Modify: `quarkmind-sc2/src/test/java/io/quarkmind/domain/BalanceDataTest.java`
- Modify: `quarkmind-sc2/src/test/java/io/quarkmind/domain/BalanceDataGeneratorTest.java`
- Modify: `quarkmind-sc2/src/main/resources/balance/baselines/v5_0_16.json` (regenerated)

**Interfaces:**
- Consumes: `SC2Data.upgradeTimeInLoops(UpgradeType)`, `SC2Data.upgradeMineralCost(UpgradeType)`, `SC2Data.upgradeVespeneCost(UpgradeType)`
- Produces: `BalanceData.upgradeTimeInLoops(UpgradeType)`, `BalanceData.upgradeMineralCost(UpgradeType)`, `BalanceData.upgradeGasCost(UpgradeType)`

- [ ] **Step 1: Write failing tests for upgrade accessors**

Add to BalanceDataTest.java:

```java
@Test
void baselineUpgradeTimesMatchSC2Data() {
    BalanceData bd = BalanceData.baseline();
    assertEquals(SC2Data.upgradeTimeInLoops(UpgradeType.STIMPACK), bd.upgradeTimeInLoops(UpgradeType.STIMPACK));
    assertEquals(SC2Data.upgradeTimeInLoops(UpgradeType.WARP_GATE_RESEARCH), bd.upgradeTimeInLoops(UpgradeType.WARP_GATE_RESEARCH));
}

@Test
void baselineUpgradeCostsMatchSC2Data() {
    BalanceData bd = BalanceData.baseline();
    assertEquals(SC2Data.upgradeMineralCost(UpgradeType.STIMPACK), bd.upgradeMineralCost(UpgradeType.STIMPACK));
    assertEquals(SC2Data.upgradeVespeneCost(UpgradeType.STIMPACK), bd.upgradeGasCost(UpgradeType.STIMPACK));
}
```

- [ ] **Step 2: Add upgrade EnumMaps and accessors to BalanceData**

Add 3 new fields: `upgradeTimes`, `upgradeMineralCosts`, `upgradeGasCosts` (all `EnumMap<UpgradeType, Integer>`). Add constructor parameters, accessors with SC2Data fallback, merge/overlay/JSON loading for the new maps. Add `readUpgradeIntMap` reader (same pattern as `readUnitIntMap` but keyed on `UpgradeType`).

```java
public int upgradeTimeInLoops(UpgradeType type) {
    return upgradeTimes.getOrDefault(type, SC2Data.upgradeTimeInLoops(type));
}

public int upgradeMineralCost(UpgradeType type) {
    return upgradeMineralCosts.getOrDefault(type, SC2Data.upgradeMineralCost(type));
}

public int upgradeGasCost(UpgradeType type) {
    return upgradeGasCosts.getOrDefault(type, SC2Data.upgradeVespeneCost(type));
}
```

- [ ] **Step 3: Update baseline generator to include upgrades**

Add to BalanceDataGeneratorTest.writeBaselineJson:

```java
ObjectNode upgradeTimes = root.putObject("upgradeTimes");
ObjectNode upgradeMineralCosts = root.putObject("upgradeMineralCosts");
ObjectNode upgradeGasCosts = root.putObject("upgradeGasCosts");
for (UpgradeType t : UpgradeType.values()) {
    upgradeTimes.put(t.name(), SC2Data.upgradeTimeInLoops(t));
    upgradeMineralCosts.put(t.name(), SC2Data.upgradeMineralCost(t));
    upgradeGasCosts.put(t.name(), SC2Data.upgradeVespeneCost(t));
}
```

- [ ] **Step 4: Regenerate baseline JSON and run tests**

Run: `mvn test -pl quarkmind-sc2 -Dtest=BalanceDataGeneratorTest#writeBaselineJson -Preport -q`
Then: `mvn test -pl quarkmind-sc2 -Dtest=BalanceDataTest -q`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add quarkmind-sc2/src/main/java/io/quarkmind/domain/BalanceData.java
git add quarkmind-sc2/src/main/resources/balance/baselines/v5_0_16.json
git add quarkmind-sc2/src/test/java/io/quarkmind/domain/BalanceDataTest.java
git add quarkmind-sc2/src/test/java/io/quarkmind/domain/BalanceDataGeneratorTest.java
git commit -m "feat(#402): add upgrade times/costs to BalanceData

3 new categories: upgradeTimes, upgradeMineralCosts, upgradeGasCosts.
Accessors fall back to SC2Data when JSON value absent.

Refs #402"
```

---

## Batch 3: Combat, defense, attributes, sight ranges

### Task 3: Add combat stats, defenses, attributes, sight ranges, and building gas costs

**Files:**
- Modify: `quarkmind-sc2/src/main/java/io/quarkmind/domain/BalanceData.java`
- Modify: `quarkmind-sc2/src/test/java/io/quarkmind/domain/BalanceDataTest.java`
- Modify: `quarkmind-sc2/src/test/java/io/quarkmind/domain/BalanceDataGeneratorTest.java`
- Modify: `quarkmind-sc2/src/main/resources/balance/baselines/v5_0_16.json` (regenerated)

**Interfaces:**
- Consumes: `SC2Data.unitCombatStats(UnitType)`, `SC2Data.maxHealth(UnitType)` / `maxShields` / `armour`, `SC2Data.unitAttributes(UnitType)`, `SC2Data.sightRange(UnitType)`, `SC2Data.gasCost(BuildingType)`
- Produces: `BalanceData.unitCombatStats(UnitType)`, `BalanceData.unitDefenses(UnitType)`, `BalanceData.unitAttributes(UnitType)`, `BalanceData.sightRange(UnitType)`, `BalanceData.gasCost(BuildingType)`

- [ ] **Step 1: Write failing tests**

Add to BalanceDataTest.java:

```java
@Test
void baselineCombatStatsMatchSC2Data() {
    BalanceData bd = BalanceData.baseline();
    UnitCombatStats expected = SC2Data.unitCombatStats(UnitType.MARINE);
    UnitCombatStats actual = bd.unitCombatStats(UnitType.MARINE);
    assertEquals(expected.damagePerAttack(), actual.damagePerAttack());
    assertEquals(expected.attackCooldownInTicks(), actual.attackCooldownInTicks());
    assertEquals(expected.attackRange(), actual.attackRange());
}

@Test
void baselineDefensesMatchSC2Data() {
    BalanceData bd = BalanceData.baseline();
    assertEquals(SC2Data.armour(UnitType.MARINE), bd.unitDefenses(UnitType.MARINE).armour());
}

@Test
void baselineAttributesMatchSC2Data() {
    BalanceData bd = BalanceData.baseline();
    assertEquals(SC2Data.unitAttributes(UnitType.MARINE), bd.unitAttributes(UnitType.MARINE));
}

@Test
void baselineSightRangesMatchSC2Data() {
    BalanceData bd = BalanceData.baseline();
    assertEquals(SC2Data.sightRange(UnitType.MARINE), bd.sightRange(UnitType.MARINE));
}
```

- [ ] **Step 2: Add fields, accessors, JSON readers for all new categories**

New fields: `combatStats` (`EnumMap<UnitType, UnitCombatStats>`), `unitDefenses` (`EnumMap<UnitType, UnitDefenses>`), `unitAttributes` (`EnumMap<UnitType, Set<UnitAttribute>>`), `sightRanges` (`EnumMap<UnitType, Integer>`), `gasCostsBuilding` (`EnumMap<BuildingType, Integer>`).

Combat stats JSON reader:
```java
private static EnumMap<UnitType, UnitCombatStats> readCombatStats(JsonNode root) {
    var map = new EnumMap<UnitType, UnitCombatStats>(UnitType.class);
    JsonNode node = root.get("combatStats");
    if (node == null) return map;
    node.fields().forEachRemaining(e -> {
        try {
            UnitType type = UnitType.valueOf(e.getKey());
            JsonNode v = e.getValue();
            Map<UnitAttribute, Integer> bonus = new java.util.EnumMap<>(UnitAttribute.class);
            if (v.has("bonusDamageVs")) {
                v.get("bonusDamageVs").fields().forEachRemaining(b -> {
                    try { bonus.put(UnitAttribute.valueOf(b.getKey()), b.getValue().asInt()); }
                    catch (IllegalArgumentException ignored) {}
                });
            }
            map.put(type, new UnitCombatStats(
                v.get("damage").asInt(), v.get("cooldown").asInt(),
                (float) v.get("range").asDouble(), bonus));
        } catch (IllegalArgumentException ignored) {}
    });
    return map;
}
```

Attributes JSON reader:
```java
private static EnumMap<UnitType, java.util.Set<UnitAttribute>> readAttributes(JsonNode root) {
    var map = new EnumMap<UnitType, java.util.Set<UnitAttribute>>(UnitType.class);
    JsonNode node = root.get("unitAttributes");
    if (node == null) return map;
    node.fields().forEachRemaining(e -> {
        try {
            UnitType type = UnitType.valueOf(e.getKey());
            var attrs = java.util.EnumSet.noneOf(UnitAttribute.class);
            e.getValue().forEach(a -> {
                try { attrs.add(UnitAttribute.valueOf(a.asText())); }
                catch (IllegalArgumentException ignored) {}
            });
            map.put(type, attrs);
        } catch (IllegalArgumentException ignored) {}
    });
    return map;
}
```

Accessors:
```java
public UnitCombatStats unitCombatStats(UnitType type) {
    return combatStats.getOrDefault(type, SC2Data.unitCombatStats(type));
}

public UnitDefenses unitDefenses(UnitType type) {
    return unitDefensesMap.getOrDefault(type, SC2Data.unitDefenses(type));
}

public java.util.Set<UnitAttribute> unitAttributes(UnitType type) {
    return unitAttributesMap.getOrDefault(type, SC2Data.unitAttributes(type));
}

public int sightRange(UnitType type) {
    return sightRanges.getOrDefault(type, SC2Data.sightRange(type));
}

public int gasCost(BuildingType type) {
    return gasCostsBuilding.getOrDefault(type, SC2Data.gasCost(type));
}
```

- [ ] **Step 3: Update baseline generator, regenerate JSON**

Add combat stats, defenses, attributes, sight ranges, building gas costs to the generator. Regenerate `v5_0_16.json`.

- [ ] **Step 4: Run all tests**

Run: `mvn test -pl quarkmind-sc2 -Dtest=BalanceDataTest,BalanceDataGeneratorTest -q`
Expected: PASS

- [ ] **Step 5: Run full test suite to verify no regressions**

Run: `mvn test -pl quarkmind-sc2 -q`
Expected: 3457+ tests PASS

- [ ] **Step 6: Commit**

```bash
git add quarkmind-sc2/src/main/java/io/quarkmind/domain/BalanceData.java
git add quarkmind-sc2/src/main/resources/balance/baselines/v5_0_16.json
git add quarkmind-sc2/src/test/java/io/quarkmind/domain/BalanceDataTest.java
git add quarkmind-sc2/src/test/java/io/quarkmind/domain/BalanceDataGeneratorTest.java
git commit -m "feat(#402): add combat stats, defenses, attributes, sight ranges to BalanceData

5 new categories with SC2Data fallback. Complex JSON deserialization
for UnitCombatStats (nested bonusDamageVs) and UnitAttributes (string arrays).

Refs #402"
```

---

## Batch 4: Economy lifecycle migration + PhysicsConfig trim

### Task 4: Add economy lifecycle to BalanceData and trim PhysicsConfig

**Files:**
- Modify: `quarkmind-sc2/src/main/java/io/quarkmind/domain/BalanceData.java`
- Modify: `quarkmind-sc2/src/main/java/io/quarkmind/sc2/emulated/PhysicsConfig.java`
- Modify: `quarkmind-sc2/src/main/java/io/quarkmind/sc2/emulated/PhysicsConfigLoader.java`
- Modify: `quarkmind-sc2/src/main/java/io/quarkmind/sc2/emulated/SimulatedWorker.java`
- Modify: `quarkmind-sc2/src/main/resources/application.properties`
- Modify: `quarkmind-sc2/src/test/java/io/quarkmind/sc2/emulated/PhysicsConfigLoaderTest.java`
- Modify: `quarkmind-sc2/src/test/java/io/quarkmind/sc2/emulated/PhysicsConfigConsistencyTest.java`
- Modify: `quarkmind-sc2/src/test/java/io/quarkmind/domain/BalanceDataTest.java`
- Modify: `quarkmind-sc2/src/test/java/io/quarkmind/domain/BalanceDataGeneratorTest.java`
- Modify: `quarkmind-sc2/src/main/resources/balance/baselines/v5_0_16.json` (regenerated)

**Interfaces:**
- Consumes: `SC2Data.MULE_LIFETIME_LOOPS`, `SC2Data.CHRONO_BOOST_DURATION_LOOPS`, etc. (13 constants)
- Produces: `BalanceData.muleLifetimeLoops()`, `BalanceData.chronoDurationLoops()`, etc. (13 accessors)

- [ ] **Step 1: Write failing tests for economy lifecycle accessors**

Add to BalanceDataTest.java:

```java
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
```

- [ ] **Step 2: Add economyLifecycle map and accessors to BalanceData**

Add field `Map<String, Double> economyLifecycle` with well-known string keys. Add 13 typed accessors:

```java
public int muleLifetimeLoops() {
    return economyLifecycle.getOrDefault("muleLifetimeLoops",
        (double) SC2Data.MULE_LIFETIME_LOOPS).intValue();
}

public double muleCargo() {
    return economyLifecycle.getOrDefault("muleCargo", SC2Data.MULE_MINERAL_CARGO);
}

public double muleMiningOverheadLoops() {
    return economyLifecycle.getOrDefault("muleMiningOverheadLoops", SC2Data.MULE_MINING_OVERHEAD_LOOPS);
}

public double chronoEnergyCost() {
    return economyLifecycle.getOrDefault("chronoEnergyCost", SC2Data.CHRONO_BOOST_ENERGY_COST);
}

public int chronoDurationLoops() {
    return economyLifecycle.getOrDefault("chronoDurationLoops",
        (double) SC2Data.CHRONO_BOOST_DURATION_LOOPS).intValue();
}

public double chronoMultiplier() {
    return economyLifecycle.getOrDefault("chronoMultiplier", SC2Data.CHRONO_BOOST_MULTIPLIER);
}

public double nexusStartingEnergy() {
    return economyLifecycle.getOrDefault("nexusStartingEnergy", SC2Data.NEXUS_STARTING_ENERGY);
}

public double maxCasterEnergy() {
    return economyLifecycle.getOrDefault("maxCasterEnergy", SC2Data.MAX_CASTER_ENERGY);
}

public double energyRegenPerLoop() {
    return economyLifecycle.getOrDefault("energyRegenPerLoop", SC2Data.CASTER_ENERGY_REGEN_PER_LOOP);
}

public double ocStartingEnergy() {
    return economyLifecycle.getOrDefault("ocStartingEnergy", SC2Data.OC_STARTING_ENERGY);
}

public double muleCalldownEnergyCost() {
    return economyLifecycle.getOrDefault("muleCalldownEnergyCost", SC2Data.MULE_CALLDOWN_ENERGY_COST);
}

public int larvaSpawnInterval() {
    return economyLifecycle.getOrDefault("larvaSpawnInterval",
        (double) SC2Data.LARVA_SPAWN_INTERVAL).intValue();
}

public int interceptorBuildTime() {
    return economyLifecycle.getOrDefault("interceptorBuildTime",
        (double) SC2Data.INTERCEPTOR_BUILD_TIME).intValue();
}
```

Add JSON reader for economyLifecycle (flat `Map<String, Double>`). Update baseline generator.

- [ ] **Step 3: Remove Mule/Chrono/Energy/Zerg from PhysicsConfig**

Remove these 4 nested interfaces from PhysicsConfig.java:
- `Mule` (cargo, lifetimeLoops, miningOverheadLoops)
- `Chrono` (energyCost, durationLoops, multiplier, nexusStartingEnergy)
- `Energy` (maxCasterEnergy, regenPerLoop, ocStartingEnergy, muleCalldownEnergyCost)
- `Zerg` (larvaSpawnInterval, interceptorBuildTime)

Remove the 4 accessor methods from PhysicsConfig:
- `Mule mule()`
- `Chrono chrono()`
- `Energy energy()`
- `Zerg zerg()`

PhysicsConfig retains: `Gas gas()`, `Minerals minerals()`, `Worker worker()`, `Steering steering()`.

- [ ] **Step 4: Remove economy properties from application.properties**

Remove all `starcraft.physics.mule.*`, `starcraft.physics.chrono.*`, `starcraft.physics.energy.*`, `starcraft.physics.zerg.*` entries (13 lines).

- [ ] **Step 5: Update PhysicsConfigLoaderTest**

Remove all assertions referencing `config.mule()`, `config.chrono()`, `config.energy()`, `config.zerg()`.

- [ ] **Step 6: Update PhysicsConfigConsistencyTest**

Remove the `configMatchesSC2DataConstants()` test entirely (it verified economy lifecycle values in PhysicsConfig — those are now in BalanceData). The `configurePopulatesSimulatedWorkerFields()` test stays (it tests worker simulation physics).

- [ ] **Step 7: Regenerate baseline JSON and run all tests**

Regenerate: `mvn test -pl quarkmind-sc2 -Dtest=BalanceDataGeneratorTest#writeBaselineJson -Preport -q`
Then: `mvn test -pl quarkmind-sc2 -q`
Expected: All tests PASS

- [ ] **Step 8: Commit**

```bash
git add quarkmind-sc2/src/main/java/io/quarkmind/domain/BalanceData.java
git add quarkmind-sc2/src/main/java/io/quarkmind/sc2/emulated/PhysicsConfig.java
git add quarkmind-sc2/src/main/resources/application.properties
git add quarkmind-sc2/src/main/resources/balance/baselines/v5_0_16.json
git add quarkmind-sc2/src/test/java/io/quarkmind/domain/BalanceDataTest.java
git add quarkmind-sc2/src/test/java/io/quarkmind/domain/BalanceDataGeneratorTest.java
git add quarkmind-sc2/src/test/java/io/quarkmind/sc2/emulated/PhysicsConfigLoaderTest.java
git add quarkmind-sc2/src/test/java/io/quarkmind/sc2/emulated/PhysicsConfigConsistencyTest.java
git commit -m "feat(#402): move economy lifecycle to BalanceData, trim PhysicsConfig

MULE/Chrono/Energy/Larva constants move from PhysicsConfig to BalanceData.
PhysicsConfig retains only worker simulation physics (Gas, Minerals,
Worker, Steering). BalanceData is now the sole source for Blizzard
balance values.

Refs #402"
```

---

## References

- [2026-11-30-balance-data-extraction-design.md] — design spec this plan implements
- [issue-365-emulator-accuracy-pipeline:BalanceData.java] — original design pattern (ported)
- [SC2Data.java] — 1454-line monolith being overlaid
- [PhysicsConfig.java] — #683, Mule/Chrono/Energy/Zerg sections being removed
- [EmulatedGame.java:1243] — upgrade consumer to wire in future follow-up
- [TerranRaceModel.java:122] — MULE_LIFETIME_LOOPS consumer
- [ProtossRaceModel.java:73,81] — CHRONO_BOOST_DURATION_LOOPS consumer
- [GitHub #402] — focal issue
- [GitHub #365] — original BalanceData design (closed, never landed)
