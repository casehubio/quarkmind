# Physics Config Extraction — Design Spec

**Issue:** #683 — Extract all physics constants to configuration file
**Branch:** `issue-683-extract-physics-constants`
**Date:** 2026-11-29

## Problem

Physics constants are scattered across 6 Java files with two independent default paths:
- `WorkerPhysicsConfig` has 18 `DEFAULT_*` constants used by unit tests via `defaults()`
- `WorkerPhysicsConfigProducer` has `@ConfigProperty(defaultValue=...)` strings used by Quarkus CDI
- Two values are **out of sync**: `gasHarvestDurationLoops` (32.0 vs 31.7) and `gasApproachDockingLoops` (0 vs 11.5)
- ~30 more constants are hardcoded in `SimulatedWorker`, `GasSlot`, `MineralPatch`, `WorkerSimulation`, `SC2Data`
- No YAML config file exists; every constant change requires recompilation

## Solution

Replace all scattered Java constants with a single `@ConfigMapping` interface backed by `application.yaml`. SmallRye Config reads the YAML in both CDI (Quarkus) and standalone (unit test) contexts.

## Architecture

### PhysicsConfig interface

```java
@ConfigMapping(prefix = "starcraft.physics")
public interface PhysicsConfig {

    Gas gas();
    Minerals minerals();
    Worker worker();
    Steering steering();
    Mule mule();
    Chrono chrono();
    Energy energy();
    Zerg zerg();

    interface Gas {
        @WithDefault("31.7") double harvestDurationLoops();
        @WithDefault("11.5") double approachDockingLoops();
        @WithDefault("4")    int    cargo();
        @WithDefault("6")    int    richCargo();
        @WithDefault("8.0")  double depositLockLoops();
        @WithDefault("0.0")  double depositCongestionPerWorker();
        @WithDefault("1.5")  float  buildingRadius();
        @WithDefault("5.0")  double interactionRadius();
        @WithDefault("3")    int    maxWorkersPerGeyser();
        @WithDefault("1")    int    maxInside();
    }

    interface Minerals {
        @WithDefault("22.0")   double miningDurationLoops();
        @WithDefault("5")      int    cargo();
        @WithDefault("7")      int    richCargo();
        @WithDefault("22.0")   double patchDockingOverheadLoops();
        @WithDefault("6.7")    float  closePatchDistance();
        @WithDefault("7.5")    float  farPatchDistance();
        @WithDefault("7.0")    float  patchDistance();
        @WithDefault("1500.0") double closePatchMinerals();
        @WithDefault("750.0")  double farPatchMinerals();
        @WithDefault("8")      int    patchesPerBase();
        @WithDefault("4")      int    closePatchesPerBase();
        @WithDefault("1")      int    maxMinersPerPatch();
        @WithDefault("0.5")    float  obstacleRadius();
        @WithDefault("1.0")    float  patchRadius();
    }

    interface Worker {
        @WithDefault("4.9")   double acceleration();
        @WithDefault("4.9")   double deceleration();
        @WithDefault("3.94")  double speed();
        @WithDefault("0.75")  double collisionRadius();
        @WithDefault("0.17")  double arrivalThreshold();
        @WithDefault("6.1")   double initialStaggerLoops();
        @WithDefault("7.0")   double postPickupLoops();
        @WithDefault("40.0")  double initialWalkDelayLoops();
        @WithDefault("4")     int    minMineralWorkersBeforeGas();
        @WithDefault("4")     int    maxTransferPerExpansion();
    }

    interface Steering {
        @WithDefault("1.5")  double forceConstant();
        @WithDefault("6.0")  double interactionRadius();
        @WithDefault("1.0")  double collisionSpeedFactor();
        @WithDefault("30.0") double rerouteThresholdLoops();
        @WithDefault("20.0") double approachAnimationLoops();
    }

    interface Mule {
        @WithDefault("25.0")  double cargo();
        @WithDefault("1452")  int    lifetimeLoops();
        @WithDefault("20.0")  double miningOverheadLoops();
    }

    interface Chrono {
        @WithDefault("50.0") double energyCost();
        @WithDefault("448")  int    durationLoops();
        @WithDefault("0.5")  double multiplier();
        @WithDefault("50.0") double nexusStartingEnergy();
    }

    interface Energy {
        @WithDefault("200.0")                double maxCasterEnergy();
        @WithDefault("0.025112")             double regenPerLoop();
        @WithDefault("50.0")                 double ocStartingEnergy();
        @WithDefault("50.0")                 double muleCalldownEnergyCost();
    }

    interface Zerg {
        @WithDefault("246") int larvaSpawnInterval();
        @WithDefault("202") int interceptorBuildTime();
    }
}
```

### application.yaml (physics section)

All values listed explicitly with comments referencing calibration source. Quarkus reads this at startup; SmallRye standalone reads it in unit tests. Profile overrides (`%test`, `%emulated`) work natively.

```yaml
starcraft:
  physics:
    gas:
      harvest-duration-loops: 31.7
      approach-docking-loops: 11.5
      cargo: 4
      rich-cargo: 6
      deposit-lock-loops: 8.0
      deposit-congestion-per-worker: 0.0
      building-radius: 1.5
      interaction-radius: 5.0
      max-workers-per-geyser: 3
      max-inside: 1
    minerals:
      mining-duration-loops: 22.0
      cargo: 5
      rich-cargo: 7
      patch-docking-overhead-loops: 22.0
      close-patch-distance: 6.7
      far-patch-distance: 7.5
      patch-distance: 7.0
      close-patch-minerals: 1500
      far-patch-minerals: 750
      patches-per-base: 8
      close-patches-per-base: 4
      max-miners-per-patch: 1
      obstacle-radius: 0.5
      patch-radius: 1.0
    worker:
      acceleration: 4.9
      deceleration: 4.9
      speed: 3.94
      collision-radius: 0.75
      arrival-threshold: 0.17
      initial-stagger-loops: 6.1
      post-pickup-loops: 7.0
      initial-walk-delay-loops: 40.0
      min-mineral-workers-before-gas: 4
      max-transfer-per-expansion: 4
    steering:
      force-constant: 1.5
      interaction-radius: 6.0
      collision-speed-factor: 1.0
      reroute-threshold-loops: 30.0
      approach-animation-loops: 20.0
    mule:
      cargo: 25
      lifetime-loops: 1452
      mining-overhead-loops: 20.0
    chrono:
      energy-cost: 50.0
      duration-loops: 448
      multiplier: 0.5
      nexus-starting-energy: 50.0
    energy:
      max-caster-energy: 200.0
      regen-per-loop: 0.025112
      oc-starting-energy: 50.0
      mule-calldown-energy-cost: 50.0
    zerg:
      larva-spawn-interval: 246
      interceptor-build-time: 202
```

### Standalone loader for unit tests

```java
public final class PhysicsConfigLoader {

    private static volatile PhysicsConfig cached;

    public static PhysicsConfig load() {
        if (cached != null) return cached;
        SmallRyeConfig config = new SmallRyeConfigBuilder()
                .withMapping(PhysicsConfig.class)
                .addDefaultSources()         // picks up application.yaml from classpath
                .addDefaultInterceptors()
                .build();
        cached = config.getConfigMapping(PhysicsConfig.class);
        return cached;
    }

    public static void reset() { cached = null; }
}
```

SmallRye's `addDiscoveredSources()` picks up the YAML config source via SPI (the `smallrye-config-source-yaml` JAR is already on the classpath). `@WithDefault` annotations provide fallbacks if the YAML is missing.

### Migration plan

**Files deleted:**
- `WorkerPhysicsConfig.java` — replaced by `PhysicsConfig`
- `WorkerPhysicsConfigProducer.java` — `@ConfigMapping` replaces manual CDI production

**Files modified:**
- `SimulatedWorker.java` — `configure(PhysicsConfig)` replaces `configure(WorkerPhysicsConfig)`. Static constants (`MINERAL_CARGO`, `COLLISION_RADIUS`, `ARRIVAL_THRESHOLD`, etc.) become reads from `PhysicsConfig`
- `WorkerSimulation.java` — static fields (`GAS_DEPOSIT_LOCK_LOOPS`, `TOWN_HALL_RADIUS`, `GAS_BUILDING_RADIUS`, etc.) initialised from `PhysicsConfig`
- `GasSlot.java` — `MAX_WORKERS`, `MAX_INSIDE` read from `PhysicsConfig`
- `MineralPatch.java` — all patch constants read from `PhysicsConfig`
- `SC2Data.java` — economy constants (`GAS_WORKERS_PER_BUILDING`, `MULE_LIFETIME_LOOPS`, `CHRONO_*`, `LARVA_*`, etc.) become delegates to `PhysicsConfig`
- `EmulatedGame.java` — `setGasDepositCongestionPerWorker()` and similar test-override methods adapt to new config
- ~100 test files — `WorkerPhysicsConfig.defaults()` → `PhysicsConfigLoader.load()`

**Constants NOT moved** (derived, not configurable):
- `COLLISION_DIAMETER` (= `collisionRadius * 2`) — computed
- `LOOP_DURATION` (= `1.0 / GAME_LOOPS_PER_SECOND`) — derived
- `LOOPS_PER_TICK`, `GAME_LOOPS_PER_SECOND` — fundamental timing, not physics
- `OPTIMAL_WORKERS_PER_BASE` (= `patchesPerBase * maxMinersPerPatch`) — derived
- `INITIAL_MINERALS`, `INITIAL_VESPENE`, `INITIAL_SUPPLY`, `INITIAL_SUPPLY_USED`, `INITIAL_PROBES` — game starting state, not physics
- `CASTER_ENERGY_REGEN_PER_LOOP` — currently computed as `0.5625/22.4`, will be stored as the computed value

**Test-override pattern:** Some tests (e.g. `DualRunCalibrationTest`) call `EmulatedGame.setGasDepositCongestionPerWorker(4.0)` to sweep values. These override methods remain — they write to the runtime fields that `configure()` initialised. The YAML value is the default; test overrides are transient.

### Protocol compliance

**PP-20261116-5f16ed (CDI defaults must match constants):** This protocol becomes obsolete — there is only one source of truth (the YAML / `@WithDefault`). The protocol should be updated to reference `PhysicsConfig` and note that the dual-path problem is resolved.

**PP-20261116-8ee9df (gas worker redistribution must call rebalanceGasWorkers):** Unaffected — the redistribution logic doesn't change.

## Testing strategy

1. All existing tests must pass with zero value changes (the YAML values match the current CDI defaults, which are the runtime-correct values)
2. `PhysicsConfigLoaderTest` — verifies standalone loading reads the YAML correctly
3. `PhysicsConfigConsistencyTest` — verifies every `@WithDefault` matches the corresponding YAML value (guards against drift)
4. Run the full dual-run calibration suite after migration to verify no regression

## Acceptance

- All physics constants in `application.yaml` under `starcraft.physics.*`
- `PhysicsConfig` `@ConfigMapping` interface is the sole API for reading constants
- No Java `DEFAULT_*` constants remain
- `PhysicsConfigLoader.load()` works without CDI
- All 3367+ existing tests pass
- Protocol PP-20261116-5f16ed updated

## References

- `WorkerPhysicsConfig.java` — current 18-constant record being replaced
- `WorkerPhysicsConfigProducer.java` — current CDI producer being eliminated
- `SimulatedWorker.java:6-62` — scattered constants moving to config
- `GasSlot.java:11-13` — gas slot constants
- `MineralPatch.java:9-20` — mineral patch constants
- `WorkerSimulation.java:16-24,76-77,155,197,242,291,418` — simulation constants
- `SC2Data.java:37-98` — economy constants
- `MilestoneConfig.java:9` — existing @ConfigMapping pattern in project
- `AnchorInterpolatorTest.java:125` — existing pattern for testing @ConfigMapping interfaces
- `docs/sc2-physics-constants.md` — calibration source documentation
- Protocol PP-20261116-5f16ed — CDI/constant sync rule (to be updated)
