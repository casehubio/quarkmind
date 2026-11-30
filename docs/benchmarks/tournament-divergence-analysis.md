# Tournament Divergence Analysis — 2026-11-30

**Context:** #385 (child of #384) — accuracy baseline against 2025-2026 tournament replays
**Datasets:** 7 tournament datasets, 140 replays (20 per dataset, capped), ~180 player runs
**Method:** EmulatedGame (non-tracker-driven) at 1/3/5/7 min checkpoints

## Datasets Processed

| Dataset | Replays | Player Runs | Patch Era |
|---------|---------|-------------|-----------|
| HSC XXVII 2025 | 20 | 22 | 5.0.13-14 |
| HSC XXVIII 2026 | 20 | 30 | 5.0.14 |
| DreamHack Dallas 2025 | 20 | 28 | 5.0.13-14 |
| EWC 2025 | 20 | 24 | 5.0.13-14 |
| FEL Cracow 2025 | 20 | 32 | 5.0.13-14 |
| IEM PyeongChang 2018 | 20 | 17 | 4.1 |
| ASUS ROG 2020 | 20 | 27 | 4.11 |

HSC XXIX 2026 — dataset directory not present on disk; will be included when available.

## Top 5 Divergence Sources (5-minute checkpoint, all datasets combined)

### 1. Workers (PROBE + SCV) — largest absolute gap

| Type | GT | EM | Delta | Accuracy |
|------|----|----|-------|----------|
| PROBE | 4195 | 2292 | 1903 | 54.6% |
| SCV | 2433 | 1141 | 1292 | 46.9% |

Workers dominate the divergence. The EM consistently under-produces workers because
building production (the prerequisite for training workers) is itself under-counted —
buildings that the EM doesn't track can't produce workers. This is a cascade from
divergence source #3-5 below.

### 2. MARINE — 22.0% accuracy (472 GT, 104 EM)

Barracks under-count (#5) cascades into Marine under-production. Factory/Starport
units (Hellion, Medivac, Viking) show similar patterns but lower absolute counts.

### 3. PYLON — 27.8% accuracy (471 GT, 131 EM)

Pylon is the most-built Protoss building and the highest-volume building divergence.
The EM misses Pylons because CmdEvent coverage for building commands is ~43% in
non-tracker-driven mode.

### 4. ASSIMILATOR / REFINERY — 14.8% / 20.4% accuracy

Gas buildings are systematically under-counted across all races. This feeds into
vespene income divergence at later checkpoints.

### 5. SUPPLY_DEPOT / BARRACKS / FACTORY / STARPORT — 3-16% accuracy

Terran production chain buildings are nearly absent in the EM. ORBITAL_COMMAND
shows 0% accuracy (139 GT, 0 EM) — the morph from CC is not being triggered.

## Cross-Patch Regression (tracker-driven, DivergenceRegressionTest)

Tracker-driven mode (100% input coverage) shows near-perfect accuracy across all datasets:

| Dataset | Unit Acc | Bldg Acc | Upg Acc | Econ MAPE |
|---------|----------|----------|---------|-----------|
| AI Arena (4.9.3) | 100.0% | 100.0% | 100.0% | 0.0% |
| HSC XXVII 2025 | 100.0% | 100.0% | 100.0% | 0.0% |
| HSC XXVIII 2026 | 100.0% | 100.0% | 100.0% | 0.0% |
| DreamHack Dallas 2025 | 100.0% | 100.0% | 100.0% | 0.0% |
| EWC 2025 | 95.6% | 100.0% | 100.0% | 0.0% |
| FEL Cracow 2025 | 100.0% | 100.0% | 100.0% | 0.0% |
| IEM PyeongChang 2018 | 96.7% | 100.0% | 90.0% | 0.0% |
| ASUS ROG 2020 | 98.1% | 100.0% | 100.0% | 0.0% |

**Conclusion:** The EM physics are sound when given complete input. The divergence
in non-tracker mode is an input coverage problem (CmdEvent extraction captures ~43%
of production events), not a physics problem. No cross-patch regressions detected.

## Implications for Phase 2 Calibration

The non-tracker-driven baseline reveals the gap between what the EM *can* do (tracker-driven:
~100%) and what it achieves with partial input (~50-70% at 5-min). The gap is entirely
in input extraction, not physics. Priority calibration work should focus on:

1. Building command extraction improvements (highest leverage — cascades to units)
2. Worker training intent coverage
3. Gas building detection
4. Terran morph detection (CC→OC, Hellion→Hellbat, etc.)
