# Handoff — issue-402-extend-balancedata-behavioral-params

## Branch state

On `issue-402-extend-balancedata-behavioral-params`, rebased on main. Clean working tree. All 3,481 tests pass.

## What this session did

Two refactorings that split the SC2Data monolith (1454 lines of hardcoded constants) into two clean abstractions:

### #683 — PhysicsConfig extraction (landed on main)

Replaced `WorkerPhysicsConfig` (18-field record with DEFAULT_* constants) and `WorkerPhysicsConfigProducer` (CDI @ConfigProperty producer with drifted defaults) with a single `PhysicsConfig` @ConfigMapping interface. 4 nested sections: Gas, Minerals, Worker, Steering. All physics constants in `application.properties` under `starcraft.physics.*`. `PhysicsConfigLoader` for standalone loading in unit tests. Protocol PP-20261116-5f16ed marked obsolete (dual-path problem resolved).

### #402 — BalanceData extraction (on branch, needs landing)

Created `BalanceData.java` — sparse EnumMap overlay on SC2Data with per-patch JSON delta chaining. 19 categories covering train times, build times, costs, HP, shields, speeds, upgrades, combat stats, defenses, attributes, sight ranges, building gas costs, and economy lifecycle. Baseline JSON (v5_0_16) generated from current SC2Data. Economy lifecycle constants (MULE, Chrono, Energy, Larva) moved from PhysicsConfig to BalanceData. PhysicsConfig trimmed to 4 sections.

Review fixes applied: v4_9_3 patch fallthrough bug, missing changes-node handling for combat/defense/attribute overrides.

## Issues filed

| Issue | Status | Notes |
|-------|--------|-------|
| #790 | Open | Wire EmulatedGame to read upgrades from BalanceData |
| #791 | Open | Wire TerranRaceModel MULE lifetime from BalanceData |
| #792 | Open | Wire ProtossRaceModel Chrono Boost from BalanceData |
| #793 | Open | Wire StrippedReplayFeatureExtractor Larva spawn from BalanceData |

## Landing state

#683 landed on main via manual rebase (`.work-progress` lifecycle file conflicts resolved). #402's BalanceData commits are rebased on main but NOT yet merged — the work-end pipeline's land step was disrupted by `.work-progress` conflicts. **Next session should run `work end` to land #402.**

## Key files

| File | What |
|------|------|
| `quarkmind-sc2/src/main/java/io/quarkmind/domain/BalanceData.java` | 19-category sparse overlay with JSON loading |
| `quarkmind-sc2/src/main/java/io/quarkmind/sc2/emulated/PhysicsConfig.java` | @ConfigMapping (4 sections: Gas, Minerals, Worker, Steering) |
| `quarkmind-sc2/src/main/resources/balance/baselines/v5_0_16.json` | Generated baseline |
| `quarkmind-sc2/src/test/java/io/quarkmind/domain/BalanceDataTest.java` | 20 tests covering all categories |
| `quarkmind-sc2/src/test/java/io/quarkmind/domain/BalanceDataGeneratorTest.java` | Baseline generator + round-trip test |
| `docs/blog/2026-11-30-mdp01-splitting-the-monolith.md` | Diary entry |
