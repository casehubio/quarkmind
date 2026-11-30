package io.quarkmind.domain;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.EnumMap;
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
    private final EnumMap<UpgradeType, Integer> upgradeTimes;
    private final EnumMap<UpgradeType, Integer> upgradeMineralCosts;
    private final EnumMap<UpgradeType, Integer> upgradeGasCosts;
    private final EnumMap<UnitType, UnitCombatStats> combatStats;
    private final EnumMap<UnitType, UnitDefenses> unitDefensesMap;
    private final EnumMap<UnitType, java.util.Set<UnitAttribute>> unitAttributesMap;
    private final EnumMap<UnitType, Integer> sightRanges;
    private final EnumMap<BuildingType, Integer> gasCostsBuilding;
    private final java.util.Map<String, Double>  economyLifecycle;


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
                        EnumMap<UnitType, Double> unitSpeeds,
                        EnumMap<UpgradeType, Integer> upgradeTimes,
                        EnumMap<UpgradeType, Integer> upgradeMineralCosts,
                        EnumMap<UpgradeType, Integer> upgradeGasCosts,
                        EnumMap<UnitType, UnitCombatStats> combatStats,
                        EnumMap<UnitType, UnitDefenses> unitDefensesMap,
                        EnumMap<UnitType, java.util.Set<UnitAttribute>> unitAttributesMap,
                        EnumMap<UnitType, Integer> sightRanges,
                        EnumMap<BuildingType, Integer> gasCostsBuilding,
                        java.util.Map<String, Double> economyLifecycle) {
        this.version              = version;
        this.trainTimes           = trainTimes;
        this.buildTimes           = buildTimes;
        this.mineralCosts         = mineralCosts;
        this.gasCosts             = gasCosts;
        this.supplyCosts          = supplyCosts;
        this.maxHealth            = maxHealth;
        this.maxShields           = maxShields;
        this.maxBuildingHealth    = maxBuildingHealth;
        this.mineralCostsBuilding = mineralCostsBuilding;
        this.unitSpeeds           = unitSpeeds;
        this.upgradeTimes         = upgradeTimes;
        this.upgradeMineralCosts  = upgradeMineralCosts;
        this.upgradeGasCosts      = upgradeGasCosts;
        this.combatStats          = combatStats;
        this.unitDefensesMap      = unitDefensesMap;
        this.unitAttributesMap    = unitAttributesMap;
        this.sightRanges          = sightRanges;
        this.gasCostsBuilding     = gasCostsBuilding;
        this.economyLifecycle     = economyLifecycle;
    }

    public String version() { return version; }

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

    public int upgradeTimeInLoops(UpgradeType type) {
        return upgradeTimes.getOrDefault(type, SC2Data.upgradeTimeInLoops(type));
    }

    public int upgradeMineralCost(UpgradeType type) {
        return upgradeMineralCosts.getOrDefault(type, SC2Data.upgradeMineralCost(type));
    }

    public int upgradeGasCost(UpgradeType type) {
        return upgradeGasCosts.getOrDefault(type, SC2Data.upgradeVespeneCost(type));
    }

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

    public int muleLifetimeLoops() {
        return economyLifecycle.getOrDefault("muleLifetimeLoops", (double) SC2Data.MULE_LIFETIME_LOOPS).intValue();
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
        return economyLifecycle.getOrDefault("chronoDurationLoops", (double) SC2Data.CHRONO_BOOST_DURATION_LOOPS).intValue();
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
        return economyLifecycle.getOrDefault("larvaSpawnInterval", (double) SC2Data.LARVA_SPAWN_INTERVAL).intValue();
    }

    public int interceptorBuildTime() {
        return economyLifecycle.getOrDefault("interceptorBuildTime", (double) SC2Data.INTERCEPTOR_BUILD_TIME).intValue();
    }


    public BalanceData withOverlay(BalanceData delta) {
        var mergedEcon = new java.util.HashMap<>(this.economyLifecycle);
        mergedEcon.putAll(delta.economyLifecycle);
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
                mergeDouble(this.unitSpeeds, delta.unitSpeeds),
                mergeUpgrade(this.upgradeTimes, delta.upgradeTimes),
                mergeUpgrade(this.upgradeMineralCosts, delta.upgradeMineralCosts),
                mergeUpgrade(this.upgradeGasCosts, delta.upgradeGasCosts),
                mergeCombat(this.combatStats, delta.combatStats),
                mergeDefenses(this.unitDefensesMap, delta.unitDefensesMap),
                mergeAttributes(this.unitAttributesMap, delta.unitAttributesMap),
                merge(this.sightRanges, delta.sightRanges),
                mergeBldg(this.gasCostsBuilding, delta.gasCostsBuilding),
                mergedEcon);
    }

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
                               new EnumMap<>(BuildingType.class), new EnumMap<>(UnitType.class),
                               new EnumMap<>(UpgradeType.class), new EnumMap<>(UpgradeType.class),
                               new EnumMap<>(UpgradeType.class),
                               new EnumMap<>(UnitType.class), new EnumMap<>(UnitType.class),
                               new EnumMap<>(UnitType.class), new EnumMap<>(UnitType.class),
                               new EnumMap<>(BuildingType.class),
                               java.util.Map.of());
    }

    static BalanceData withSingleOverride(String category, UnitType type, int value) {
        BalanceData bd = empty("override");
        switch (category) {
            case "trainTimes" -> bd.trainTimes.put(type, value);
            case "mineralCosts" -> bd.mineralCosts.put(type, value);
            case "gasCosts" -> bd.gasCosts.put(type, value);
            case "supplyCosts" -> bd.supplyCosts.put(type, value);
            case "maxHealth" -> bd.maxHealth.put(type, value);
            case "maxShields" -> bd.maxShields.put(type, value);
            default -> throw new IllegalArgumentException("Unknown category: " + category);
        }
        return bd;
    }

    public static void clearCache() { CACHE.clear(); }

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
        var    tt      = readUnitIntMap(root, "trainTimes");
        var    bt      = readBuildingIntMap(root, "buildTimes");
        var    mc      = readUnitIntMap(root, "mineralCosts");
        var    gc      = readUnitIntMap(root, "gasCosts");
        var    sc      = readUnitIntMap(root, "supplyCosts");
        var    hp      = readUnitIntMap(root, "maxHealth");
        var    sh      = readUnitIntMap(root, "maxShields");
        var    bh      = readBuildingIntMap(root, "maxBuildingHealth");
        var    bm      = readBuildingIntMap(root, "mineralCostsBuilding");
        var    sp      = readUnitDoubleMap(root, "unitSpeeds");
        var    ut      = readUpgradeIntMap(root, "upgradeTimes");
        var    umc     = readUpgradeIntMap(root, "upgradeMineralCosts");
        var    ugc     = readUpgradeIntMap(root, "upgradeGasCosts");
        var    cs      = readCombatStats(root);
        var    ud      = readDefenses(root);
        var    ua      = readAttributes(root);
        var    sr      = readUnitIntMap(root, "sightRanges");
        var    bgc     = readBuildingIntMap(root, "gasCostsBuilding");
        var    econ    = readEconomyLifecycle(root);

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
            overrideUpgradeInt(ut, changes, "upgradeTimes");
            overrideUpgradeInt(umc, changes, "upgradeMineralCosts");
            overrideUpgradeInt(ugc, changes, "upgradeGasCosts");
            overrideUnitInt(sr, changes, "sightRanges");
            overrideBuildingInt(bgc, changes, "gasCostsBuilding");
            overrideEconomyLifecycle(econ, changes);
            overrideCombatStats(cs, changes);
            overrideDefenses(ud, changes);
            overrideAttributes(ua, changes);
        }

        return new BalanceData(version, tt, bt, mc, gc, sc, hp, sh, bh, bm, sp, ut, umc, ugc, cs, ud, ua, sr, bgc, econ);
    }

    private static final int[][] VERSION_MAP = {
            {75689, 0},
            {88500, 11},
            {90500, 12},
            {93000, 13},
            {94000, 14},
            {95000, 15},
            {96000, 16},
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
        if ("v5_0_16".equals(version) || "v4_9_3".equals(version)) {return result;}
        for (String patch : PATCH_CHAIN) {
            BalanceData delta = tryLoadClasspath("balance/patches/" + patch + ".json");
            if (delta != null) {result = result.withOverlay(delta);}
            if (patch.equals(version)) {break;}
        }
        return result;
    }

    private static BalanceData tryLoadClasspath(String path) {
        try (InputStream is = BalanceData.class.getClassLoader().getResourceAsStream(path)) {
            if (is == null) return null;
            return loadFromJson(MAPPER.readTree(is));
        } catch (IOException e) { return null; }
    }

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

    private static EnumMap<UpgradeType, Integer> readUpgradeIntMap(JsonNode root, String field) {
        var      map  = new EnumMap<UpgradeType, Integer>(UpgradeType.class);
        JsonNode node = root.get(field);
        if (node == null) {return map;}
        node.fields().forEachRemaining(e -> {
            try {
                map.put(UpgradeType.valueOf(e.getKey()), e.getValue().asInt());
            } catch (IllegalArgumentException ignored) {}
        });
        return map;
    }

    private static void overrideUpgradeInt(EnumMap<UpgradeType, Integer> target, JsonNode changes, String field) {
        JsonNode node = changes.get(field);
        if (node == null) {return;}
        node.fields().forEachRemaining(e -> {
            try {
                target.put(UpgradeType.valueOf(e.getKey()), e.getValue().asInt());
            } catch (IllegalArgumentException ignored) {}
        });
    }

    private static EnumMap<UpgradeType, Integer> mergeUpgrade(EnumMap<UpgradeType, Integer> base, EnumMap<UpgradeType, Integer> over) {
        var r = new EnumMap<>(base);
        r.putAll(over);
        return r;
    }

    private static EnumMap<UnitType, UnitCombatStats> readCombatStats(JsonNode root) {
        var      map  = new EnumMap<UnitType, UnitCombatStats>(UnitType.class);
        JsonNode node = root.get("combatStats");
        if (node == null) {return map;}
        node.fields().forEachRemaining(e -> {
            try {
                UnitType                              type  = UnitType.valueOf(e.getKey());
                JsonNode                              v     = e.getValue();
                java.util.Map<UnitAttribute, Integer> bonus = new EnumMap<>(UnitAttribute.class);
                if (v.has("bonusDamageVs")) {
                    v.get("bonusDamageVs").fields().forEachRemaining(b -> {
                        try {
                            bonus.put(UnitAttribute.valueOf(b.getKey()), b.getValue().asInt());
                        } catch (IllegalArgumentException ignored) {}
                    });
                }
                map.put(type, new UnitCombatStats(
                        v.get("damage").asInt(), v.get("cooldown").asInt(),
                        (float) v.get("range").asDouble(), bonus));
            } catch (IllegalArgumentException ignored) {}
        });
        return map;
    }

    private static EnumMap<UnitType, UnitDefenses> readDefenses(JsonNode root) {
        var      map  = new EnumMap<UnitType, UnitDefenses>(UnitType.class);
        JsonNode node = root.get("unitDefenses");
        if (node == null) {return map;}
        node.fields().forEachRemaining(e -> {
            try {
                UnitType type = UnitType.valueOf(e.getKey());
                JsonNode v    = e.getValue();
                map.put(type, new UnitDefenses(
                        v.get("maxHealth").asInt(), v.get("maxShields").asInt(), v.get("armour").asInt()));
            } catch (IllegalArgumentException ignored) {}
        });
        return map;
    }

    private static EnumMap<UnitType, java.util.Set<UnitAttribute>> readAttributes(JsonNode root) {
        var      map  = new EnumMap<UnitType, java.util.Set<UnitAttribute>>(UnitType.class);
        JsonNode node = root.get("unitAttributes");
        if (node == null) {return map;}
        node.fields().forEachRemaining(e -> {
            try {
                UnitType type  = UnitType.valueOf(e.getKey());
                var      attrs = java.util.EnumSet.noneOf(UnitAttribute.class);
                e.getValue().forEach(a -> {
                    try {attrs.add(UnitAttribute.valueOf(a.asText()));} catch (IllegalArgumentException ignored) {}
                });
                map.put(type, attrs);
            } catch (IllegalArgumentException ignored) {}
        });
        return map;
    }

    private static EnumMap<UnitType, UnitCombatStats> mergeCombat(EnumMap<UnitType, UnitCombatStats> base, EnumMap<UnitType, UnitCombatStats> over) {
        var r = new EnumMap<>(base);
        r.putAll(over);
        return r;
    }

    private static EnumMap<UnitType, UnitDefenses> mergeDefenses(EnumMap<UnitType, UnitDefenses> base, EnumMap<UnitType, UnitDefenses> over) {
        var r = new EnumMap<>(base);
        r.putAll(over);
        return r;
    }

    private static EnumMap<UnitType, java.util.Set<UnitAttribute>> mergeAttributes(EnumMap<UnitType, java.util.Set<UnitAttribute>> base, EnumMap<UnitType, java.util.Set<UnitAttribute>> over) {
        var r = new EnumMap<>(base);
        r.putAll(over);
        return r;
    }

    private static java.util.Map<String, Double> readEconomyLifecycle(JsonNode root) {
        var      map  = new java.util.HashMap<String, Double>();
        JsonNode node = root.get("economyLifecycle");
        if (node == null) {return map;}
        node.fields().forEachRemaining(e -> map.put(e.getKey(), e.getValue().asDouble()));
        return map;
    }

    private static void overrideEconomyLifecycle(java.util.Map<String, Double> target, JsonNode changes) {
        JsonNode node = changes.get("economyLifecycle");
        if (node == null) {return;}
        node.fields().forEachRemaining(e -> target.put(e.getKey(), e.getValue().asDouble()));
    }

    private static void overrideCombatStats(EnumMap<UnitType, UnitCombatStats> target, JsonNode changes) {
        JsonNode node = changes.get("combatStats");
        if (node == null) {return;}
        node.fields().forEachRemaining(e -> {
            try {
                UnitType                              type  = UnitType.valueOf(e.getKey());
                JsonNode                              v     = e.getValue();
                java.util.Map<UnitAttribute, Integer> bonus = new EnumMap<>(UnitAttribute.class);
                if (v.has("bonusDamageVs")) {
                    v.get("bonusDamageVs").fields().forEachRemaining(b -> {
                        try {
                            bonus.put(UnitAttribute.valueOf(b.getKey()), b.getValue().asInt());
                        } catch (IllegalArgumentException ignored) {}
                    });
                }
                target.put(type, new UnitCombatStats(
                        v.get("damage").asInt(), v.get("cooldown").asInt(),
                        (float) v.get("range").asDouble(), bonus));
            } catch (IllegalArgumentException ignored) {}
        });
    }

    private static void overrideDefenses(EnumMap<UnitType, UnitDefenses> target, JsonNode changes) {
        JsonNode node = changes.get("unitDefenses");
        if (node == null) {return;}
        node.fields().forEachRemaining(e -> {
            try {
                UnitType type = UnitType.valueOf(e.getKey());
                JsonNode v    = e.getValue();
                target.put(type, new UnitDefenses(
                        v.get("maxHealth").asInt(), v.get("maxShields").asInt(), v.get("armour").asInt()));
            } catch (IllegalArgumentException ignored) {}
        });
    }

    private static void overrideAttributes(EnumMap<UnitType, java.util.Set<UnitAttribute>> target, JsonNode changes) {
        JsonNode node = changes.get("unitAttributes");
        if (node == null) {return;}
        node.fields().forEachRemaining(e -> {
            try {
                UnitType type  = UnitType.valueOf(e.getKey());
                var      attrs = java.util.EnumSet.noneOf(UnitAttribute.class);
                e.getValue().forEach(a -> {
                    try {attrs.add(UnitAttribute.valueOf(a.asText()));} catch (IllegalArgumentException ignored) {}
                });
                target.put(type, attrs);
            } catch (IllegalArgumentException ignored) {}
        });
    }
}
