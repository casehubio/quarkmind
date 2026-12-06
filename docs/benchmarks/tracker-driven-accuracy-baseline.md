# Tracker-Driven EmulatedGame Accuracy Baseline — 2026-12-05

**Dataset:** Oracle (118 replays, v4.9.3)
**Processed:** 118 replays, 130 player runs
**Method:** Tracker-event-driven (100% input coverage)

---

## 1-minute checkpoint

### Units — Per-Type

| Type | GT | Emulated | Accuracy |
|---|---|---|---|
| PROBE | 872 | 849 | 97.4% |
| SCV | 964 | 868 | 90.0% |
| **TOTAL** | 1836 | 1717 | **93.5%** |

### Buildings — Per-Type

| Type | GT | Emulated | Accuracy |
|---|---|---|---|
| NEXUS | 55 | 55 | 100.0% |
| PYLON | 56 | 56 | 100.0% |
| ASSIMILATOR | 6 | 6 | 100.0% |
| COMMAND_CENTER | 62 | 62 | 100.0% |
| SUPPLY_DEPOT | 62 | 62 | 100.0% |
| REFINERY | 25 | 25 | 100.0% |
| **TOTAL** | 266 | 266 | **100.0%** |

### Upgrades

Accuracy: 100.0% (0/0)

### Economy — Aggregate Error

| Field | GT (sum) | Em (sum) | Error% |
|---|---|---|---|
| mineralsCurrent | 12293 | 12293 | 0.0% |
| vespeneCurrent | 156 | 156 | 0.0% |
| mineralsCollectionRate | 84107 | 84107 | 0.0% |
| vespeneCollectionRate | 864 | 864 | 0.0% |
| foodMade | 2691 | 2691 | 0.0% |
| foodUsed | 1908 | 1908 | 0.0% |
| workersActiveCount | 1817 | 1817 | 0.0% |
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
| MARINE | 77 | 77 | 100.0% |
| MARAUDER | 2 | 2 | 100.0% |
| WIDOW_MINE | 2 | 2 | 100.0% |
| SCV | 1225 | 1129 | 92.2% |
| REAPER | 40 | 40 | 100.0% |
| HELLION | 5 | 5 | 100.0% |
| **TOTAL** | 2551 | 2440 | **95.6%** |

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
| **TOTAL** | 896 | 896 | **100.0%** |

### Upgrades

Accuracy: 100.0% (1/1)

| Upgrade | GT | Matched | Accuracy |
|---|---|---|---|
| PunisherGrenades | 1 | 1 | 100.0% |

### Economy — Aggregate Error

| Field | GT (sum) | Em (sum) | Error% |
|---|---|---|---|
| mineralsCurrent | 27971 | 27971 | 0.0% |
| vespeneCurrent | 15592 | 15592 | 0.0% |
| mineralsCollectionRate | 96772 | 96772 | 0.0% |
| vespeneCollectionRate | 26633 | 26633 | 0.0% |
| foodMade | 4149 | 4149 | 0.0% |
| foodUsed | 2857 | 2857 | 0.0% |
| workersActiveCount | 2340 | 2340 | 0.0% |
| mineralsUsedCurrentArmy | 14050 | 14050 | 0.0% |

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
| **TOTAL** | 3314 | 3204 | **96.7%** |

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
| ORACLE_STASIS_TRAP | 1 | 1 | 100.0% |
| **TOTAL** | 1396 | 1396 | **100.0%** |

### Upgrades

Accuracy: 100.0% (52/52)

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

### Economy — Aggregate Error

| Field | GT (sum) | Em (sum) | Error% |
|---|---|---|---|
| mineralsCurrent | 33972 | 33972 | 0.0% |
| vespeneCurrent | 25929 | 25929 | 0.0% |
| mineralsCollectionRate | 112577 | 112577 | 0.0% |
| vespeneCollectionRate | 32258 | 32258 | 0.0% |
| foodMade | 5415 | 5415 | 0.0% |
| foodUsed | 4102 | 4102 | 0.0% |
| workersActiveCount | 2687 | 2687 | 0.0% |
| mineralsUsedCurrentArmy | 57025 | 57025 | 0.0% |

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
| **TOTAL** | 3447 | 3400 | **98.6%** |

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
| **TOTAL** | 1579 | 1579 | **100.0%** |

### Upgrades

Accuracy: 100.0% (97/97)

| Upgrade | GT | Matched | Accuracy |
|---|---|---|---|
| AdeptPiercingAttack | 2 | 2 | 100.0% |
| BansheeCloak | 3 | 3 | 100.0% |
| BattlecruiserEnableSpecializations | 2 | 2 | 100.0% |
| BlinkTech | 8 | 8 | 100.0% |
| Charge | 2 | 2 | 100.0% |
| CycloneLockOnDamageUpgrade | 2 | 2 | 100.0% |
| DarkTemplarBlinkUpgrade | 1 | 1 | 100.0% |
| DrillClaws | 1 | 1 | 100.0% |
| ExtendedThermalLance | 1 | 1 | 100.0% |
| HiSecAutoTracking | 1 | 1 | 100.0% |
| HighCapacityBarrels | 1 | 1 | 100.0% |
| ProtossGroundWeaponsLevel1 | 3 | 3 | 100.0% |
| PunisherGrenades | 5 | 5 | 100.0% |
| ShieldWall | 8 | 8 | 100.0% |
| Stimpack | 19 | 19 | 100.0% |
| TerranInfantryArmorsLevel1 | 5 | 5 | 100.0% |
| TerranInfantryWeaponsLevel1 | 9 | 9 | 100.0% |
| WarpGateResearch | 24 | 24 | 100.0% |

### Economy — Aggregate Error

| Field | GT (sum) | Em (sum) | Error% |
|---|---|---|---|
| mineralsCurrent | 49664 | 49664 | 0.0% |
| vespeneCurrent | 30337 | 30337 | 0.0% |
| mineralsCollectionRate | 103388 | 103388 | 0.0% |
| vespeneCollectionRate | 33154 | 33154 | 0.0% |
| foodMade | 5945 | 5945 | 0.0% |
| foodUsed | 4666 | 4666 | 0.0% |
| workersActiveCount | 2609 | 2609 | 0.0% |
| mineralsUsedCurrentArmy | 91450 | 91450 | 0.0% |

