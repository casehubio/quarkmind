# Tracker-Driven EmulatedGame Accuracy Baseline — 2026-12-25

**Dataset:** Oracle (118 replays, v4.9.3)
**Processed:** 118 replays, 199 of 236 player runs (37 skipped)

### Skipped Runs

| Reason | Count |
|---|---|
| IllegalStateException: Unable to find a convex corner | 37 |

**Method:** Tracker-event-driven (100% input coverage)

---

## 1-minute checkpoint

### Units — Per-Type

| Type | GT | Emulated | Accuracy |
|---|---|---|---|
| PROBE | 872 | 849 | 97.4% |
| DRONE | 830 | 830 | 100.0% |
| OVERLORD | 99 | 99 | 100.0% |
| SCV | 964 | 868 | 90.0% |
| **TOTAL** | 2765 | 2646 | **95.7%** |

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

### Economy — Aggregate Error

| Field | GT (sum) | Em (sum) | Error% |
|---|---|---|---|
| mineralsCurrent | 16973 | 16973 | 0.0% |
| vespeneCurrent | 192 | 192 | 0.0% |
| mineralsCollectionRate | 122695 | 122695 | 0.0% |
| vespeneCollectionRate | 1020 | 1020 | 0.0% |
| foodMade | 3779 | 3779 | 0.0% |
| foodUsed | 2730 | 2730 | 0.0% |
| workersActiveCount | 2587 | 2587 | 0.0% |
| mineralsUsedCurrentArmy | 0 | 0 | 0.0% |

## 3-minute checkpoint

### Units — Per-Type

| Type | GT | Emulated | Accuracy |
|---|---|---|---|
| PROBE | 1123 | 1108 | 98.7% |
| ZEALOT | 26 | 26 | 100.0% |
| STALKER | 21 | 21 | 100.0% |
| ADEPT | 23 | 23 | 100.0% |
| SENTRY | 2 | 2 | 100.0% |
| ADEPT_PHASE_SHIFT | 5 | 5 | 100.0% |
| ZERGLING | 212 | 212 | 100.0% |
| ROACH | 4 | 4 | 100.0% |
| QUEEN | 61 | 61 | 100.0% |
| DRONE | 892 | 892 | 100.0% |
| OVERLORD | 123 | 123 | 100.0% |
| BANELING | 1 | 1 | 100.0% |
| MARINE | 77 | 77 | 100.0% |
| MARAUDER | 2 | 2 | 100.0% |
| WIDOW_MINE | 2 | 2 | 100.0% |
| SCV | 1225 | 1129 | 92.2% |
| REAPER | 40 | 40 | 100.0% |
| HELLION | 5 | 5 | 100.0% |
| **TOTAL** | 3844 | 3733 | **97.1%** |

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

### Economy — Aggregate Error

| Field | GT (sum) | Em (sum) | Error% |
|---|---|---|---|
| mineralsCurrent | 38339 | 38339 | 0.0% |
| vespeneCurrent | 19945 | 19945 | 0.0% |
| mineralsCollectionRate | 136153 | 136153 | 0.0% |
| vespeneCollectionRate | 32522 | 32522 | 0.0% |
| foodMade | 5627 | 5619 | 0.1% |
| foodUsed | 4098 | 4098 | 0.0% |
| workersActiveCount | 3199 | 3199 | 0.0% |
| mineralsUsedCurrentArmy | 28800 | 28800 | 0.0% |

## 5-minute checkpoint

### Units — Per-Type

| Type | GT | Emulated | Accuracy |
|---|---|---|---|
| PROBE | 1244 | 1230 | 98.9% |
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
| DRONE | 1051 | 1051 | 100.0% |
| OVERLORD | 197 | 197 | 100.0% |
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
| SCV | 1480 | 1384 | 93.5% |
| REAPER | 26 | 26 | 100.0% |
| HELLION | 34 | 34 | 100.0% |
| LIBERATOR_AG | 1 | 1 | 100.0% |
| **TOTAL** | 5045 | 4934 | **97.8%** |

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

### Economy — Aggregate Error

| Field | GT (sum) | Em (sum) | Error% |
|---|---|---|---|
| mineralsCurrent | 49918 | 49918 | 0.0% |
| vespeneCurrent | 33675 | 33675 | 0.0% |
| mineralsCollectionRate | 156615 | 156615 | 0.0% |
| vespeneCollectionRate | 40209 | 40209 | 0.0% |
| foodMade | 7389 | 7381 | 0.1% |
| foodUsed | 5704 | 5704 | 0.0% |
| workersActiveCount | 3720 | 3720 | 0.0% |
| mineralsUsedCurrentArmy | 82725 | 82725 | 0.0% |

## 7-minute checkpoint

### Units — Per-Type

| Type | GT | Emulated | Accuracy |
|---|---|---|---|
| PROBE | 1158 | 1154 | 99.7% |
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
| ZERGLING | 250 | 249 | 99.6% |
| ROACH | 181 | 181 | 100.0% |
| HYDRALISK | 9 | 9 | 100.0% |
| SWARM_HOST | 6 | 6 | 100.0% |
| QUEEN | 82 | 82 | 100.0% |
| RAVAGER | 10 | 10 | 100.0% |
| DRONE | 1020 | 1020 | 100.0% |
| OVERLORD | 229 | 229 | 100.0% |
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
| SCV | 1466 | 1423 | 97.1% |
| REAPER | 8 | 8 | 100.0% |
| HELLION | 17 | 17 | 100.0% |
| **TOTAL** | 5266 | 5217 | **99.1%** |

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

### Economy — Aggregate Error

| Field | GT (sum) | Em (sum) | Error% |
|---|---|---|---|
| mineralsCurrent | 67817 | 67817 | 0.0% |
| vespeneCurrent | 39372 | 39372 | 0.0% |
| mineralsCollectionRate | 143430 | 143430 | 0.0% |
| vespeneCollectionRate | 44201 | 44201 | 0.0% |
| foodMade | 8197 | 8197 | 0.0% |
| foodUsed | 6534 | 6534 | 0.0% |
| workersActiveCount | 3576 | 3576 | 0.0% |
| mineralsUsedCurrentArmy | 127875 | 127875 | 0.0% |

