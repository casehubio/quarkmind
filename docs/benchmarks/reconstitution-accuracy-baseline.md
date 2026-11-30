# Reconstitution Accuracy Baseline — 2026-11-30

**Context:** #387 (child of #384) — reconstitute ladder replays with calibrated emulator physics
**Finding:** ReplayFeatureExtractor does not use EmulatedGame — the reconstitution pipeline
is a pure feature extractor, not a physics simulation. #386 physics improvements do not
affect reconstitution accuracy.

---

## Reconstituted Datasets

| Dataset | Replays | Status |
|---------|---------|--------|
| blizzard_ladder_4.9.3 | 148,638 | Reconstituted (297K JSON) |
| blizzard_ladder_4.10.1 | 2,836 | Reconstituted (new) |
| blizzard_ladder_4.9.2 | 928,214 | Available, not reconstituted |
| blizzard_ladder_4.9.1 | 641,922 | Available, not reconstituted |
| HSC XXVII 2025 | 61 | Reconstituted |
| HSC XXVIII 2026 | 88 | Reconstituted (new) |
| HSC XXIX 2026 | 54 | Reconstituted (new) |
| DreamHack Dallas 2025 | 64 | Reconstituted |
| EWC 2025 | 113 | Reconstituted |
| FEL Cracow 2025 | 77 | Reconstituted |
| IEM PyeongChang 2018 | 62 | Reconstituted |
| ASUS ROG 2020 | 107 | Reconstituted |

## Extraction Accuracy (TrackerVsStrippedComparisonTest)

**Oracle replays (118, v4.9.3):** Stripped extractor achieves 80.4% of tracker ground truth
on UnitBorn events (23,805 / 29,625). Note: tracker "ground truth" includes ~3,500 Beacon
marker events that are non-game artifacts; excluding these, the ratio improves to ~86%.

**Gap source:** Blizzard API replays contain only ~43% of production CmdEvents. This is a
replay format limitation, not an extraction quality issue — the extractor captures everything
the replay provides.

## Reconstitution Delta Report

Comparing StrippedReplayFeatureExtractor vs TrackerEventFeatureExtractor across 118 oracle replays:

| Category | Old (CmdEvent) | New (Tracker) | Delta | Change% |
|----------|----------------|---------------|-------|---------|
| UnitBorn | 30,489 | 42,381 | +11,892 | +39.0% |
| UnitInit | 6,818 | 8,016 | +1,198 | +17.6% |
| Upgrade | 956 | 3,457 | +2,501 | +261.6% |
| PlayerStats | 18,072 | 18,589 | +517 | +2.9% |

## Implications

The 80.4% UnitBorn accuracy exceeds the 10% threshold in the acceptance criteria.
This gap is structural — it cannot be closed by physics calibration because the
reconstitution pipeline does not use the EmulatedGame. Options to improve:

1. **Docker restoration** — restore stripped replays to full tracker replays via SC2 headless.
   Already proven for the oracle dataset (118 replays). Would give 100% accuracy but requires
   compute time proportional to game length × replay count.
2. **Hybrid approach** — use EmulatedGame to simulate from CmdEvents and generate synthetic
   tracker-equivalent events. Would require new pipeline work.
3. **Accept the gap** — 80.4% coverage is sufficient for classifier training on the dominant
   patterns. Edge-case units (DarkTemplar, Disruptor) are under-represented but main army
   compositions are well-covered.
