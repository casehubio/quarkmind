# Standalone EmulatedGame Accuracy Baseline — 2026-12-05

**Dataset:** Oracle (118 replays, v4.9.3)
**Processed:** 118 replays, 199 player runs
**Method:** Tracker-event-driven inputs, ALL economy GT syncs disabled
**Buildings:** Tracker-driven (BuildIntent, MorphIntent, BuildingBornIntent)

**Disabled GT syncs:** syncMineralWorkersFromGt, setMineralsForHarness, setVespeneForHarness, syncGasRateFromGt, syncMineralRateFromGt, syncVespeneRateFromGt, setSupplyCapForHarness, setSupplyUsedForHarness, setWorkerCountForHarness, syncSpendingFromGt

---

## 1-minute checkpoint

### Units — Per-Type

| Type | GT | Emulated | Accuracy |
|---|---|---|---|
| PROBE | 872 | 189 | 21.7% |
| DRONE | 830 | 209 | 25.2% |
| OVERLORD | 99 | 47 | 47.5% |
| SCV | 964 | 130 | 13.5% |
| **TOTAL** | 2765 | 575 | **20.8%** |

### Buildings — Per-Type

| Type | GT | Emulated | Accuracy |
|---|---|---|---|
| NEXUS | 55 | 55 | 100.0% |
| PYLON | 56 | 56 | 100.0% |
| ASSIMILATOR | 6 | 6 | 100.0% |
| COMMAND_CENTER | 62 | 62 | 100.0% |
| SUPPLY_DEPOT | 62 | 62 | 100.0% |
| REFINERY | 25 | 25 | 100.0% |
| HATCHERY | 52 | 52 | 100.0% |
| EXTRACTOR | 4 | 4 | 100.0% |
| **TOTAL** | 322 | 322 | **100.0%** |

### Upgrades

Accuracy: 100.0% (0/0)

### Economy — Per-Field Error

| Field | GT (sum) | EM (sum) | Abs Error (sum) | MAPE |
|---|---|---|---|---|
| mineralsCurrent | 16973 | 50 | 16923 | 99.7% |
| vespeneCurrent | 192 | 240 | 104 | 54.2% |
| mineralsCollectionRate | 122695 | 25655 | 97040 | 79.1% |
| vespeneCollectionRate | 1020 | 1189 | 533 | 52.3% |
| foodMade | 3779 | 3387 | 408 | 10.8% |
| foodUsed | 2730 | 811 | 1919 | 70.3% |
| workersActiveCount | 2587 | 528 | 2059 | 79.6% |
| mineralsUsedCurrentArmy | 0 | 0 | 0 | 0.0% |
| mineralsUsedCurrentEconomy | 218000 | 47675 | 170325 | 78.1% |
| mineralsUsedCurrentTechnology | 0 | 0 | 0 | 0.0% |
| vespeneUsedCurrentArmy | 0 | 0 | 0 | 0.0% |
| vespeneUsedCurrentEconomy | 0 | 0 | 0 | 0.0% |
| vespeneUsedCurrentTechnology | 0 | 0 | 0 | 0.0% |

## 3-minute checkpoint

### Units — Per-Type

| Type | GT | Emulated | Accuracy |
|---|---|---|---|
| PROBE | 1123 | 520 | 46.3% |
| ZEALOT | 26 | 26 | 100.0% |
| STALKER | 21 | 21 | 100.0% |
| ADEPT | 23 | 23 | 100.0% |
| SENTRY | 2 | 2 | 100.0% |
| ADEPT_PHASE_SHIFT | 5 | 5 | 100.0% |
| ZERGLING | 212 | 212 | 100.0% |
| ROACH | 4 | 4 | 100.0% |
| QUEEN | 61 | 61 | 100.0% |
| DRONE | 892 | 455 | 51.0% |
| OVERLORD | 123 | 82 | 66.7% |
| BANELING | 1 | 1 | 100.0% |
| MARINE | 77 | 77 | 100.0% |
| MARAUDER | 2 | 2 | 100.0% |
| WIDOW_MINE | 2 | 2 | 100.0% |
| SCV | 1225 | 449 | 36.7% |
| REAPER | 40 | 40 | 100.0% |
| HELLION | 5 | 5 | 100.0% |
| **TOTAL** | 3844 | 1987 | **51.7%** |

### Buildings — Per-Type

| Type | GT | Emulated | Accuracy |
|---|---|---|---|
| NEXUS | 66 | 66 | 100.0% |
| PYLON | 133 | 133 | 100.0% |
| GATEWAY | 81 | 81 | 100.0% |
| CYBERNETICS_CORE | 43 | 43 | 100.0% |
| ASSIMILATOR | 95 | 95 | 100.0% |
| STARGATE | 2 | 2 | 100.0% |
| FORGE | 9 | 9 | 100.0% |
| TWILIGHT_COUNCIL | 6 | 6 | 100.0% |
| PHOTON_CANNON | 6 | 6 | 100.0% |
| COMMAND_CENTER | 32 | 32 | 100.0% |
| ORBITAL_COMMAND | 43 | 43 | 100.0% |
| SUPPLY_DEPOT | 126 | 126 | 100.0% |
| BARRACKS | 109 | 109 | 100.0% |
| ENGINEERING_BAY | 8 | 8 | 100.0% |
| MISSILE_TURRET | 1 | 1 | 100.0% |
| BUNKER | 5 | 5 | 100.0% |
| FACTORY | 30 | 30 | 100.0% |
| STARPORT | 2 | 2 | 100.0% |
| REFINERY | 99 | 99 | 100.0% |
| HATCHERY | 81 | 81 | 100.0% |
| SPAWNING_POOL | 43 | 43 | 100.0% |
| EVOLUTION_CHAMBER | 1 | 1 | 100.0% |
| ROACH_WARREN | 4 | 4 | 100.0% |
| BANELING_NEST | 1 | 1 | 100.0% |
| SPINE_CRAWLER | 2 | 2 | 100.0% |
| EXTRACTOR | 47 | 47 | 100.0% |
| CREEP_TUMOR | 3 | 3 | 100.0% |
| **TOTAL** | 1078 | 1078 | **100.0%** |

### Upgrades

Accuracy: 100.0% (3/3)

| Upgrade | GT | Matched | Accuracy |
|---|---|---|---|
| PunisherGrenades | 1 | 1 | 100.0% |
| zerglingmovementspeed | 2 | 2 | 100.0% |

### Economy — Per-Field Error

| Field | GT (sum) | EM (sum) | Abs Error (sum) | MAPE |
|---|---|---|---|---|
| mineralsCurrent | 38339 | 0 | 38339 | 100.0% |
| vespeneCurrent | 19945 | 21607 | 5442 | 27.3% |
| mineralsCollectionRate | 136153 | 41992 | 94161 | 69.2% |
| vespeneCollectionRate | 32522 | 34820 | 4756 | 14.6% |
| foodMade | 5627 | 5299 | 404 | 7.2% |
| foodUsed | 4098 | 2362 | 1736 | 42.4% |
| workersActiveCount | 3199 | 1424 | 1775 | 55.5% |
| mineralsUsedCurrentArmy | 28800 | 26375 | 2875 | 10.0% |
| mineralsUsedCurrentEconomy | 306550 | 143850 | 162700 | 53.1% |
| mineralsUsedCurrentTechnology | 52225 | 46550 | 5975 | 11.4% |
| vespeneUsedCurrentArmy | 3975 | 3500 | 475 | 11.9% |
| vespeneUsedCurrentEconomy | 0 | 0 | 0 | 0.0% |
| vespeneUsedCurrentTechnology | 4225 | 3225 | 1250 | 29.6% |

## 5-minute checkpoint

### Units — Per-Type

| Type | GT | Emulated | Accuracy |
|---|---|---|---|
| PROBE | 1244 | 758 | 60.9% |
| ZEALOT | 48 | 48 | 100.0% |
| STALKER | 46 | 46 | 100.0% |
| IMMORTAL | 9 | 9 | 100.0% |
| OBSERVER | 9 | 9 | 100.0% |
| VOID_RAY | 2 | 2 | 100.0% |
| ADEPT | 17 | 17 | 100.0% |
| SENTRY | 6 | 6 | 100.0% |
| PHOENIX | 7 | 7 | 100.0% |
| ORACLE | 7 | 7 | 100.0% |
| WARP_PRISM | 2 | 2 | 100.0% |
| WARP_PRISM_PHASING | 1 | 1 | 100.0% |
| ZERGLING | 327 | 326 | 99.7% |
| ROACH | 50 | 50 | 100.0% |
| QUEEN | 84 | 84 | 100.0% |
| RAVAGER | 12 | 12 | 100.0% |
| DRONE | 1051 | 726 | 69.1% |
| OVERLORD | 197 | 172 | 87.3% |
| BANELING | 10 | 10 | 100.0% |
| MARINE | 276 | 276 | 100.0% |
| MARAUDER | 25 | 25 | 100.0% |
| MEDIVAC | 7 | 7 | 100.0% |
| SIEGE_TANK | 8 | 8 | 100.0% |
| SIEGE_TANK_SIEGED | 18 | 18 | 100.0% |
| VIKING | 2 | 2 | 100.0% |
| RAVEN | 1 | 1 | 100.0% |
| BANSHEE | 2 | 2 | 100.0% |
| CYCLONE | 7 | 7 | 100.0% |
| LIBERATOR | 2 | 2 | 100.0% |
| WIDOW_MINE | 27 | 27 | 100.0% |
| SCV | 1480 | 762 | 51.5% |
| REAPER | 26 | 26 | 100.0% |
| HELLION | 34 | 34 | 100.0% |
| LIBERATOR_AG | 1 | 1 | 100.0% |
| **TOTAL** | 5045 | 3490 | **69.2%** |

### Buildings — Per-Type

| Type | GT | Emulated | Accuracy |
|---|---|---|---|
| NEXUS | 70 | 70 | 100.0% |
| PYLON | 187 | 187 | 100.0% |
| GATEWAY | 117 | 117 | 100.0% |
| CYBERNETICS_CORE | 41 | 41 | 100.0% |
| ASSIMILATOR | 106 | 106 | 100.0% |
| ROBOTICS_FACILITY | 23 | 23 | 100.0% |
| STARGATE | 10 | 10 | 100.0% |
| FORGE | 8 | 8 | 100.0% |
| TWILIGHT_COUNCIL | 21 | 21 | 100.0% |
| PHOTON_CANNON | 14 | 14 | 100.0% |
| SHIELD_BATTERY | 12 | 12 | 100.0% |
| DARK_SHRINE | 3 | 3 | 100.0% |
| ROBOTICS_BAY | 1 | 1 | 100.0% |
| COMMAND_CENTER | 20 | 20 | 100.0% |
| ORBITAL_COMMAND | 71 | 71 | 100.0% |
| PLANETARY_FORTRESS | 1 | 1 | 100.0% |
| SUPPLY_DEPOT | 192 | 192 | 100.0% |
| BARRACKS | 159 | 159 | 100.0% |
| ENGINEERING_BAY | 24 | 24 | 100.0% |
| ARMORY | 2 | 2 | 100.0% |
| MISSILE_TURRET | 19 | 19 | 100.0% |
| BUNKER | 15 | 15 | 100.0% |
| FACTORY | 94 | 94 | 100.0% |
| STARPORT | 51 | 51 | 100.0% |
| FUSION_CORE | 3 | 3 | 100.0% |
| REFINERY | 131 | 131 | 100.0% |
| HATCHERY | 63 | 63 | 100.0% |
| LAIR | 11 | 11 | 100.0% |
| SPAWNING_POOL | 35 | 35 | 100.0% |
| EVOLUTION_CHAMBER | 6 | 6 | 100.0% |
| ROACH_WARREN | 16 | 16 | 100.0% |
| BANELING_NEST | 10 | 10 | 100.0% |
| SPINE_CRAWLER | 16 | 16 | 100.0% |
| SPORE_CRAWLER | 8 | 8 | 100.0% |
| HYDRALISK_DEN | 1 | 1 | 100.0% |
| INFESTATION_PIT | 1 | 1 | 100.0% |
| EXTRACTOR | 69 | 69 | 100.0% |
| CREEP_TUMOR | 45 | 45 | 100.0% |
| ORACLE_STASIS_TRAP | 1 | 1 | 100.0% |
| **TOTAL** | 1677 | 1677 | **100.0%** |

### Upgrades

Accuracy: 100.0% (79/79)

| Upgrade | GT | Matched | Accuracy |
|---|---|---|---|
| AdeptPiercingAttack | 2 | 2 | 100.0% |
| BlinkTech | 1 | 1 | 100.0% |
| Charge | 2 | 2 | 100.0% |
| HiSecAutoTracking | 1 | 1 | 100.0% |
| HighCapacityBarrels | 1 | 1 | 100.0% |
| PunisherGrenades | 3 | 3 | 100.0% |
| ShieldWall | 2 | 2 | 100.0% |
| Stimpack | 5 | 5 | 100.0% |
| TerranInfantryWeaponsLevel1 | 1 | 1 | 100.0% |
| WarpGateResearch | 34 | 34 | 100.0% |
| ZergMeleeWeaponsLevel1 | 1 | 1 | 100.0% |
| overlordspeed | 1 | 1 | 100.0% |
| zerglingmovementspeed | 25 | 25 | 100.0% |

### Economy — Per-Field Error

| Field | GT (sum) | EM (sum) | Abs Error (sum) | MAPE |
|---|---|---|---|---|
| mineralsCurrent | 49918 | 0 | 49918 | 100.0% |
| vespeneCurrent | 33675 | 47252 | 17965 | 53.3% |
| mineralsCollectionRate | 156615 | 78684 | 79065 | 50.5% |
| vespeneCollectionRate | 40209 | 43693 | 5458 | 13.6% |
| foodMade | 7389 | 7173 | 376 | 5.1% |
| foodUsed | 5704 | 4354 | 1368 | 24.0% |
| workersActiveCount | 3720 | 2246 | 1474 | 39.6% |
| mineralsUsedCurrentArmy | 82725 | 84200 | 7325 | 8.9% |
| mineralsUsedCurrentEconomy | 364575 | 233100 | 131475 | 36.1% |
| mineralsUsedCurrentTechnology | 94550 | 96700 | 10550 | 11.2% |
| vespeneUsedCurrentArmy | 21450 | 22600 | 2150 | 10.0% |
| vespeneUsedCurrentEconomy | 150 | 1250 | 1100 | 733.3% |
| vespeneUsedCurrentTechnology | 20300 | 26175 | 7075 | 34.9% |

## 7-minute checkpoint

### Units — Per-Type

| Type | GT | Emulated | Accuracy |
|---|---|---|---|
| PROBE | 1158 | 852 | 73.6% |
| ZEALOT | 15 | 15 | 100.0% |
| STALKER | 23 | 23 | 100.0% |
| IMMORTAL | 20 | 20 | 100.0% |
| COLOSSUS | 2 | 2 | 100.0% |
| DARK_TEMPLAR | 2 | 2 | 100.0% |
| OBSERVER | 13 | 13 | 100.0% |
| VOID_RAY | 10 | 10 | 100.0% |
| ADEPT | 8 | 8 | 100.0% |
| SENTRY | 5 | 5 | 100.0% |
| PHOENIX | 5 | 5 | 100.0% |
| ORACLE | 10 | 10 | 100.0% |
| WARP_PRISM | 6 | 6 | 100.0% |
| WARP_PRISM_PHASING | 2 | 2 | 100.0% |
| ZERGLING | 250 | 248 | 99.2% |
| ROACH | 181 | 181 | 100.0% |
| HYDRALISK | 9 | 9 | 100.0% |
| SWARM_HOST | 6 | 6 | 100.0% |
| QUEEN | 82 | 82 | 100.0% |
| RAVAGER | 10 | 10 | 100.0% |
| DRONE | 1020 | 800 | 78.4% |
| OVERLORD | 229 | 213 | 93.0% |
| OVERSEER | 8 | 7 | 87.5% |
| BANELING | 24 | 24 | 100.0% |
| CHANGELING | 1 | 1 | 100.0% |
| MARINE | 466 | 466 | 100.0% |
| MARAUDER | 43 | 43 | 100.0% |
| MEDIVAC | 34 | 34 | 100.0% |
| SIEGE_TANK | 27 | 27 | 100.0% |
| SIEGE_TANK_SIEGED | 43 | 43 | 100.0% |
| VIKING | 8 | 8 | 100.0% |
| RAVEN | 3 | 3 | 100.0% |
| BANSHEE | 4 | 4 | 100.0% |
| BATTLECRUISER | 5 | 5 | 100.0% |
| CYCLONE | 7 | 7 | 100.0% |
| LIBERATOR | 6 | 6 | 100.0% |
| WIDOW_MINE | 30 | 30 | 100.0% |
| SCV | 1466 | 931 | 63.5% |
| REAPER | 8 | 8 | 100.0% |
| HELLION | 17 | 17 | 100.0% |
| **TOTAL** | 5266 | 4186 | **79.5%** |

### Buildings — Per-Type

| Type | GT | Emulated | Accuracy |
|---|---|---|---|
| NEXUS | 59 | 59 | 100.0% |
| PYLON | 211 | 211 | 100.0% |
| GATEWAY | 127 | 127 | 100.0% |
| CYBERNETICS_CORE | 28 | 28 | 100.0% |
| ASSIMILATOR | 100 | 100 | 100.0% |
| ROBOTICS_FACILITY | 21 | 21 | 100.0% |
| STARGATE | 15 | 15 | 100.0% |
| FORGE | 19 | 19 | 100.0% |
| TWILIGHT_COUNCIL | 18 | 18 | 100.0% |
| PHOTON_CANNON | 8 | 8 | 100.0% |
| SHIELD_BATTERY | 14 | 14 | 100.0% |
| DARK_SHRINE | 3 | 3 | 100.0% |
| FLEET_BEACON | 1 | 1 | 100.0% |
| ROBOTICS_BAY | 4 | 4 | 100.0% |
| COMMAND_CENTER | 11 | 11 | 100.0% |
| ORBITAL_COMMAND | 73 | 73 | 100.0% |
| SUPPLY_DEPOT | 259 | 259 | 100.0% |
| BARRACKS | 178 | 178 | 100.0% |
| ENGINEERING_BAY | 36 | 36 | 100.0% |
| ARMORY | 8 | 8 | 100.0% |
| MISSILE_TURRET | 34 | 34 | 100.0% |
| BUNKER | 18 | 18 | 100.0% |
| SENSOR_TOWER | 3 | 3 | 100.0% |
| GHOST_ACADEMY | 2 | 2 | 100.0% |
| FACTORY | 108 | 108 | 100.0% |
| STARPORT | 77 | 77 | 100.0% |
| FUSION_CORE | 6 | 6 | 100.0% |
| REFINERY | 138 | 138 | 100.0% |
| HATCHERY | 41 | 41 | 100.0% |
| LAIR | 26 | 26 | 100.0% |
| SPAWNING_POOL | 27 | 27 | 100.0% |
| EVOLUTION_CHAMBER | 22 | 22 | 100.0% |
| ROACH_WARREN | 18 | 18 | 100.0% |
| BANELING_NEST | 11 | 11 | 100.0% |
| SPINE_CRAWLER | 14 | 14 | 100.0% |
| SPORE_CRAWLER | 16 | 16 | 100.0% |
| HYDRALISK_DEN | 5 | 5 | 100.0% |
| INFESTATION_PIT | 2 | 2 | 100.0% |
| NYDUS_NETWORK | 1 | 1 | 100.0% |
| NYDUS_CANAL | 1 | 1 | 100.0% |
| EXTRACTOR | 88 | 88 | 100.0% |
| CREEP_TUMOR | 102 | 102 | 100.0% |
| **TOTAL** | 1953 | 1953 | **100.0%** |

### Upgrades

Accuracy: 100.0% (130/130)

| Upgrade | GT | Matched | Accuracy |
|---|---|---|---|
| AdeptPiercingAttack | 2 | 2 | 100.0% |
| BansheeCloak | 3 | 3 | 100.0% |
| BattlecruiserEnableSpecializations | 2 | 2 | 100.0% |
| BlinkTech | 8 | 8 | 100.0% |
| CentrificalHooks | 1 | 1 | 100.0% |
| Charge | 2 | 2 | 100.0% |
| CycloneLockOnDamageUpgrade | 2 | 2 | 100.0% |
| DarkTemplarBlinkUpgrade | 1 | 1 | 100.0% |
| DrillClaws | 1 | 1 | 100.0% |
| ExtendedThermalLance | 1 | 1 | 100.0% |
| GlialReconstitution | 3 | 3 | 100.0% |
| HiSecAutoTracking | 1 | 1 | 100.0% |
| HighCapacityBarrels | 1 | 1 | 100.0% |
| ProtossGroundWeaponsLevel1 | 3 | 3 | 100.0% |
| PunisherGrenades | 5 | 5 | 100.0% |
| ShieldWall | 8 | 8 | 100.0% |
| Stimpack | 19 | 19 | 100.0% |
| TerranInfantryArmorsLevel1 | 5 | 5 | 100.0% |
| TerranInfantryWeaponsLevel1 | 9 | 9 | 100.0% |
| TunnelingClaws | 1 | 1 | 100.0% |
| WarpGateResearch | 24 | 24 | 100.0% |
| ZergGroundArmorsLevel1 | 2 | 2 | 100.0% |
| ZergMeleeWeaponsLevel1 | 1 | 1 | 100.0% |
| ZergMissileWeaponsLevel1 | 4 | 4 | 100.0% |
| overlordspeed | 2 | 2 | 100.0% |
| zerglingmovementspeed | 19 | 19 | 100.0% |

### Economy — Per-Field Error

| Field | GT (sum) | EM (sum) | Abs Error (sum) | MAPE |
|---|---|---|---|---|
| mineralsCurrent | 67817 | 0 | 67817 | 100.0% |
| vespeneCurrent | 39372 | 68101 | 30677 | 77.9% |
| mineralsCollectionRate | 143430 | 94940 | 50592 | 35.3% |
| vespeneCollectionRate | 44201 | 47394 | 5451 | 12.3% |
| foodMade | 8197 | 7919 | 374 | 4.6% |
| foodUsed | 6534 | 5458 | 1092 | 16.7% |
| workersActiveCount | 3576 | 2583 | 993 | 27.8% |
| mineralsUsedCurrentArmy | 127875 | 126150 | 6175 | 4.8% |
| mineralsUsedCurrentEconomy | 363900 | 262600 | 101300 | 27.8% |
| mineralsUsedCurrentTechnology | 110875 | 113175 | 16550 | 14.9% |
| vespeneUsedCurrentArmy | 44825 | 44225 | 1900 | 4.2% |
| vespeneUsedCurrentEconomy | 0 | 2550 | 2550 | 0.0% |
| vespeneUsedCurrentTechnology | 28975 | 38575 | 11000 | 38.0% |

