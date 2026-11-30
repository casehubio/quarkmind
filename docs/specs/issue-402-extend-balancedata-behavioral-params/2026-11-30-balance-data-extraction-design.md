# BalanceData Extraction — Design Spec

**Issue:** #402 — Extend BalanceData for behavioral parameters
**Branch:** `issue-402-extend-balancedata-behavioral-params`
**Date:** 2026-11-30

## Problem

`SC2Data` is a 1454-line monolith of hardcoded constants. Every balance value Blizzard changes between patches requires a code change and recompilation. This blocks accurate multi-patch replay validation.

Additionally, `PhysicsConfig` (#683) currently holds economy lifecycle constants (MULE, Chrono, Energy, Larva) that are Blizzard balance values, not empirical calibration parameters. They belong in BalanceData.

## Solution

Port the BalanceData design pattern from `issue-365-emulator-accuracy-pipeline` (never merged, properly closed) — sparse `EnumMap` overlay on `SC2Data` with per-patch JSON delta chaining. Write fresh against current SC2Data. Extend with upgrade, combat, and economy lifecycle categories.

## Architecture

### BalanceData — ported from issue-365

The existing design pattern is sound and ports directly:

- **Immutable class** with `EnumMap<K, V>` per category
- **`getOrDefault` fallback** — each accessor reads from the overlay map first, falls back to SC2Data
- **`withOverlay(BalanceData delta)`** — merges delta maps on top of base (sparse: only changed values in delta)
- **`VERSION_MAP`** — maps SC2 `baseBuild` integers to version strings
- **`PATCH_CHAIN`** — ordered list of patch versions; `buildForVersion()` chains deltas from baseline through target
- **`ConcurrentHashMap` cache** — memoizes resolved versions
- **JSON loading** — `loadFromClasspath()`, `loadFromFile()`, `loadFromJson()` with graceful fallback to SC2Data defaults

### New categories (beyond issue-365's original 10)

The original 10 categories from issue-365 are ported as-is:

| # | Category | Key type | Value type |
|---|----------|----------|------------|
| 1 | trainTimes | UnitType | int (loops) |
| 2 | buildTimes | BuildingType | int (loops) |
| 3 | mineralCosts | UnitType | int |
| 4 | gasCosts | UnitType | int |
| 5 | supplyCosts | UnitType | int |
| 6 | maxHealth | UnitType | int |
| 7 | maxShields | UnitType | int |
| 8 | maxBuildingHealth | BuildingType | int |
| 9 | mineralCostsBuilding | BuildingType | int |
| 10 | unitSpeeds | UnitType | double |

New categories added:

| # | Category | Key type | Value type | Source in SC2Data |
|---|----------|----------|------------|-------------------|
| 11 | upgradeTimes | UpgradeType | int (loops) | `UPGRADE_TIMES` EnumMap |
| 12 | upgradeMineralCosts | UpgradeType | int | `UPGRADE_COSTS` + `UPGRADE_COSTS_2` |
| 13 | upgradeGasCosts | UpgradeType | int | `UPGRADE_COSTS` + `UPGRADE_COSTS_2` |
| 14 | gasCostsBuilding | BuildingType | int | `gasCost(BuildingType)` switch |
| 15 | unitAttributes | UnitType | `Set<UnitAttribute>` | `UNIT_ATTRIBUTES` EnumMap |
| 16 | combatStats | UnitType | `CombatStats` record | `UNIT_COMBAT_STATS` EnumMap |
| 17 | unitDefenses | UnitType | `UnitDefenses` record | `UNIT_DEFENSES` EnumMap |
| 18 | sightRanges | UnitType | int | `UNIT_SIGHT_RANGES` EnumMap |
| 19 | economyLifecycle | String | double | MULE, Chrono, Energy, Larva constants |

### Economy lifecycle (category 19)

A flat `Map<String, Double>` with well-known keys:

```java
"muleLifetimeLoops", "muleCargo", "muleMiningOverheadLoops",
"chronoEnergyCost", "chronoDurationLoops", "chronoMultiplier",
"nexusStartingEnergy", "maxCasterEnergy", "energyRegenPerLoop",
"ocStartingEnergy", "muleCalldownEnergyCost",
"larvaSpawnInterval", "interceptorBuildTime"
```

Accessors delegate to this map with SC2Data fallbacks:

```java
public int muleLifetimeLoops() {
    return economyLifecycle.getOrDefault("muleLifetimeLoops",
        (double) SC2Data.MULE_LIFETIME_LOOPS).intValue();
}
```

### JSON structure

Baseline JSON generated from current SC2Data by `BalanceDataGeneratorTest`. Structure:

```json
{
  "version": "v5_0_16",
  "trainTimes": { "MARINE": 560, "ZEALOT": 600, ... },
  "buildTimes": { "BARRACKS": 1456, ... },
  "upgradeTimes": { "STIMPACK": 2688, ... },
  "upgradeMineralCosts": { "STIMPACK": 100, ... },
  "upgradeGasCosts": { "STIMPACK": 100, ... },
  "combatStats": { "MARINE": { "damage": 6, "cooldown": 15, "range": 5.0 }, ... },
  "economyLifecycle": { "muleLifetimeLoops": 1452, "chronoDurationLoops": 448, ... },
  ...
}
```

Patch delta files contain only changed values:

```json
{
  "version": "v5_0_14",
  "changes": {
    "maxHealth": { "GHOST": 100 },
    "unitSpeeds": { "MOTHERSHIP": 2.62 }
  }
}
```

### PhysicsConfig trim

Remove 4 sections from PhysicsConfig that move to BalanceData:
- `Mule` (cargo, lifetimeLoops, miningOverheadLoops)
- `Chrono` (energyCost, durationLoops, multiplier, nexusStartingEnergy)
- `Energy` (maxCasterEnergy, regenPerLoop, ocStartingEnergy, muleCalldownEnergyCost)
- `Zerg` (larvaSpawnInterval, interceptorBuildTime)

PhysicsConfig retains only: Gas, Minerals, Worker, Steering — the empirically calibrated simulation parameters.

Update:
- `PhysicsConfigConsistencyTest` — remove SC2Data cross-checks for moved constants
- `PhysicsConfigLoaderTest` — remove assertions for moved sections
- `application.properties` — remove `starcraft.physics.mule.*`, `chrono.*`, `energy.*`, `zerg.*`

### Consumer migration

`EmulatedGame` and other consumers that read from `SC2Data` directly (e.g., `SC2Data.MULE_LIFETIME_LOOPS`, `SC2Data.upgradeTimeInLoops()`) are updated to read from a `BalanceData` instance. The `BalanceData` instance is resolved from the replay's `baseBuild` for replay mode, or `baseline()` for live/emulated mode.

SC2Data constants remain as fallback values — they are not deleted. BalanceData accessors fall back to them when the JSON doesn't contain an override.

## Files

**New:**
- `BalanceData.java` — in `io.quarkmind.domain`
- `balance/baselines/v5_0_16.json` — generated baseline
- `balance/patches/v5_0_*.json` — patch deltas (ported from issue-365 where applicable, extended)
- `BalanceDataGeneratorTest.java` — generates baseline JSON from SC2Data
- `BalanceDataTest.java` — loading, overlay, version resolution, accessor fallbacks

**Modified:**
- `PhysicsConfig.java` — remove Mule, Chrono, Energy, Zerg sections
- `PhysicsConfigLoader.java` — no change (loads remaining sections)
- `PhysicsConfigInitializer.java` — no change
- `PhysicsConfigLoaderTest.java` — remove assertions for moved sections
- `PhysicsConfigConsistencyTest.java` — remove SC2Data cross-checks for moved constants
- `application.properties` — remove `starcraft.physics.{mule,chrono,energy,zerg}.*` entries
- `EmulatedGame.java` — accept `BalanceData`, read upgrade/economy values from it
- `SimulatedWorker.java` — `configure()` reads economy lifecycle from BalanceData instead of PhysicsConfig

**Not modified:**
- `SC2Data.java` — constants remain as fallback values; no structural changes

## Testing strategy

1. `BalanceDataTest` — JSON loading, overlay merge, version resolution, getOrDefault fallbacks
2. `BalanceDataGeneratorTest` — generates baseline JSON, verifies round-trip (generate → load → compare with SC2Data)
3. All existing tests pass — BalanceData.baseline() returns values identical to SC2Data defaults
4. `PhysicsConfigLoaderTest` / `PhysicsConfigConsistencyTest` — updated for trimmed PhysicsConfig
5. Run full dual-run calibration suite after migration

## Acceptance

- BalanceData with 19 categories, sparse JSON overlay, per-patch delta chaining
- Baseline JSON generated from current SC2Data
- Economy lifecycle moved from PhysicsConfig to BalanceData
- EmulatedGame reads from BalanceData
- SC2Data fallbacks preserved
- PhysicsConfig trimmed to 4 sections (Gas, Minerals, Worker, Steering)
- All 3457+ tests pass

## References

- `issue-365-emulator-accuracy-pipeline:BalanceData.java` — original design pattern (ported)
- `SC2Data.java` — 1454 lines of hardcoded constants (fallback source)
- `PhysicsConfig.java` — #683, sections being moved to BalanceData
- `docs/sc2-physics-constants.md` — calibration source documentation
- Protocol PP-20261116-5f16ed — marked obsolete by #683
