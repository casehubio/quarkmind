# Expand DominanceWeightAdjustment.drl Rule Set — Design Spec

**Issue:** #242
**Date:** 2026-08-09
**Status:** Approved
**Prerequisite:** #240 (Drools-based DominanceWeightStrategy — implemented)

## Context

#240 shipped `DominanceWeightAdjustment.drl` with rules for 4 of 6 archetype
categories (RUSH, MACRO, and specific-archetype rules for BIO_TIMING/MECH_PUSH
and BANSHEE_HARASS). TIMING and HARASS used specific enum matching; TECH and
COMPOSITION had no rules at all. Combined signal rules covered 4 combinations.

The initial delta values were estimates. This issue normalises the rule set to
category-level matching across all 6 `ArchetypeCategory` values, adds
domain-justified combined signal rules, and validates directional correctness.

## Design Decisions

1. **Category-level rules for all categories** — every `ArchetypeCategory`
   gets a 2-tier confidence rule (high ≥0.6, moderate ≥0.3). This replaces
   specific enum matching for TIMING (was push-only) and HARASS (was
   banshee-only). New archetypes added to any category automatically get
   weight responses.

2. **Replace specific rules, not layer** — the existing push and banshee
   rules are deleted and replaced by TIMING and HARASS category rules with
   the same high-confidence deltas. No salience overrides, no fallback
   pattern.

3. **Combined signals: domain-justified only** — not every category×posture
   combination gets a rule. Only combinations where SC2 domain knowledge
   says the intersection meaningfully changes the response.

4. **Directional validation only** — tests assert the right dimensions
   move in the right direction. No outcome-based tuning from replays.
   The calibration infrastructure validates pattern classification
   accuracy, not weight quality; weight correctness is a domain-knowledge
   judgment validated by directional unit tests.

5. **No new signals to DominanceWeightRuleUnit** — the rule unit's input
   surface (`patternStore` + `tacticalPostureStore`) is sufficient. Game
   frame / temporal position is already captured in the anchor-interpolated
   baseline.

6. **Per-category deduplication** — `DroolsDominanceWeightStrategy.resolve()`
   deduplicates pattern assessments before inserting into the DataStore:
   keep only the highest-confidence assessment per `ArchetypeCategory`.
   Without this, N same-category assessments fire the category rule N
   times and combined rules N times, producing extreme weight distortion
   (e.g., 3 COMPOSITION assessments → army 67% after normalisation).
   The DRL rules stay simple — they assume one assessment per category.

7. **Confidence threshold regression is intentional** — the old push
   rule fired at ≥0.5, old banshee at ≥0.3, old macro at ≥0.5. The new
   2-tier system uses ≥0.6 (high) and ≥0.3 (moderate). Assessments at
   0.3–0.6 now get weaker deltas than before (e.g., BIO_TIMING at 0.55
   gets moderate-tier deltas instead of old full-strength push deltas).
   This is accepted: at mid-confidence the classifier is uncertain, and
   a proportionally weaker response is appropriate. The old single-tier
   thresholds were initial estimates with no calibration basis.

8. **Scope: category expansion and directional validation only** — issue
   #242 also mentions "tune delta values from replay data" and "validate
   expanded rules improve win rate." Those require outcome-based feedback
   signals that don't exist yet. This spec delivers the structural
   expansion (categories, combined signals, dedup). Replay-based tuning
   is deferred — update issue #242 body to reflect partial delivery.

## Archetype Response Rules (12 rules)

Each category has two confidence tiers. All match via
`archetype().category() == ArchetypeCategory.<CAT>`.

### RUSH (unchanged)

| Tier | Economy | Army | Tech | Bases |
|------|---------|------|------|-------|
| High (≥0.6) | −0.10 | +0.15 | −0.05 | 0.00 |
| Moderate (≥0.3, <0.6) | −0.05 | +0.08 | −0.03 | 0.00 |

### TIMING (replaces push-specific rule)

| Tier | Economy | Army | Tech | Bases |
|------|---------|------|------|-------|
| High (≥0.6) | −0.10 | +0.10 | +0.05 | −0.05 |
| Moderate (≥0.3, <0.6) | −0.05 | +0.05 | +0.03 | −0.03 |

Covers: TERRAN_BIO_TIMING, TERRAN_MECH_PUSH, ZERG_RAVAGER_PUSH,
PROTOSS_BLINK_STALKER, PROTOSS_IMMORTAL_PUSH, TERRAN_CYCLONE_PUSH.
Tech positive because timing attacks exploit a specific tech advantage.

### HARASS (replaces banshee-specific rule)

| Tier | Economy | Army | Tech | Bases |
|------|---------|------|------|-------|
| High (≥0.6) | −0.10 | +0.05 | +0.10 | −0.05 |
| Moderate (≥0.3, <0.6) | −0.05 | +0.03 | +0.05 | −0.03 |

Covers: TERRAN_BANSHEE_HARASS, TERRAN_REAPER_HARASS, PROTOSS_DT_HARASS,
PROTOSS_ORACLE_HARASS, PROTOSS_ADEPT_HARASS, TERRAN_DROP_HARASS,
ZERG_MUTALISK_HARASS, PROTOSS_WARP_PRISM_HARASS, TERRAN_MINE_DROP.
Tech weight high because countering harass typically needs detection or
specific counter-tech.

### MACRO (adds moderate tier)

| Tier | Economy | Army | Tech | Bases |
|------|---------|------|------|-------|
| High (≥0.6) | +0.08 | −0.10 | +0.05 | −0.03 |
| Moderate (≥0.3, <0.6) | +0.05 | −0.05 | +0.03 | −0.03 |

### TECH (new)

| Tier | Economy | Army | Tech | Bases |
|------|---------|------|------|-------|
| High (≥0.6) | −0.05 | −0.05 | +0.15 | −0.05 |
| Moderate (≥0.3, <0.6) | −0.03 | −0.03 | +0.08 | −0.02 |

Covers: TERRAN_BC_TRANSITION, TERRAN_GHOST_NUKE, ZERG_VIPER_SUPPORT,
PROTOSS_MOTHERSHIP_FLEET. Enemy investing in high tech — we need counter-tech.

### COMPOSITION (new)

| Tier | Economy | Army | Tech | Bases |
|------|---------|------|------|-------|
| High (≥0.6) | −0.05 | +0.10 | +0.05 | −0.10 |
| Moderate (≥0.3, <0.6) | −0.03 | +0.05 | +0.03 | −0.05 |

Covers: MARINE_TANK, BATTLE_MECH, ROACH_HYDRA, LING_BANE, STALKER_COLOSSUS,
CHARGELOT_ARCHON, and all other COMPOSITION archetypes. Army weight up for
engagement, bases down (expansion risk increases against formed armies).

## Phase Modifier Rules (4 rules — unchanged)

| Phase | Economy | Army | Tech | Bases |
|-------|---------|------|------|-------|
| DEFENSIVE_HOLD | −0.10 | +0.15 | −0.05 | 0.00 |
| EARLY_AGGRESSION | −0.05 | +0.10 | −0.05 | 0.00 |
| EARLY_MACRO | +0.10 | −0.10 | +0.05 | −0.05 |
| MID_SKIRMISH | −0.05 | +0.10 | −0.05 | 0.00 |

TRANSITIONING remains intentionally no-op.

## Combined Signal Rules (9 rules)

### Migrated (4 — category matching replaces specific enums)

| Rule | Condition | Economy | Army | Tech | Bases |
|------|-----------|---------|------|------|-------|
| Rush + DEFENSIVE_HOLD | RUSH ≥0.5 + DEFENSIVE_HOLD | 0.00 | +0.05 | 0.00 | 0.00 |
| Macro + EARLY_MACRO | MACRO ≥0.5 + EARLY_MACRO | +0.05 | 0.00 | 0.00 | 0.00 |
| Timing + MID_SKIRMISH | TIMING ≥0.5 + MID_SKIRMISH | 0.00 | +0.05 | +0.03 | 0.00 |
| Rush + EARLY_AGGRESSION | RUSH ≥0.5 + EARLY_AGGRESSION | +0.03 | +0.03 | 0.00 | 0.00 |

### New (5 — domain-justified)

| Rule | Condition | Economy | Army | Tech | Bases | SC2 Rationale |
|------|-----------|---------|------|------|-------|---------------|
| Harass + DEFENSIVE_HOLD | HARASS ≥0.5 + DEFENSIVE_HOLD | +0.05 | 0.00 | +0.03 | 0.00 | Under harass while defending — shore up economy (harass damages workers) and invest in detection. |
| Harass + EARLY_MACRO | HARASS ≥0.5 + EARLY_MACRO | 0.00 | 0.00 | +0.05 | 0.00 | Opponent harassing while we're greedy — pure tech for anti-harass tools. |
| Tech + EARLY_MACRO | TECH ≥0.5 + EARLY_MACRO | +0.03 | 0.00 | +0.05 | 0.00 | Both sides teching up — double down on tech race, slight econ to fund it. |
| Composition + MID_SKIRMISH | COMPOSITION ≥0.5 + MID_SKIRMISH | 0.00 | +0.05 | 0.00 | −0.03 | Opponent has formed composition and we're skirmishing — commit to army, defer expansion. |
| Composition + DEFENSIVE_HOLD | COMPOSITION ≥0.5 + DEFENSIVE_HOLD | 0.00 | +0.08 | +0.03 | 0.00 | Opponent army at our base — max army and tech for defence. |

## File Changes

**Modified files:**

| File | Change |
|------|--------|
| `DominanceWeightAdjustment.drl` | Replace 4 archetype rules with 12 category rules (6×2 tiers). Migrate 4 combined rules to category matching. Add 5 new combined rules. Net: 13→25 rules. |
| `DominanceWeightRuleUnitTest.java` | Rename push/banshee tests. Add 12 new tests for new categories and combined signals. |

| `DroolsDominanceWeightStrategy.java` | Add per-category dedup in `resolve()` before inserting assessments into DataStore. |
| `DroolsDominanceWeightStrategyTest.java` | Add dedup unit test. |

**No new files.**

## Testing

All tests in `DominanceWeightRuleUnitTest` — `@QuarkusTest` (requires Drools
`RuleUnit` CDI injection).

**Renamed tests:**
- `pushArchetype_emitsTechAndArmyBoost` → `timingArchetype_emitsTechAndArmyBoost`
- `combinedSignal_pushAndMidSkirmish_stacksModifiers` → `combinedSignal_timingAndMidSkirmish_stacksModifiers`

**New tests (12):**

| Test | Input | Asserts |
|------|-------|---------|
| `moderateConfidenceHarass_emitsSmallerBoost` | TERRAN_REAPER_HARASS @ 0.4 | techDelta > 0, < high-conf |
| `timingBelowThreshold_noModifier` | PROTOSS_BLINK_STALKER @ 0.29 | no timing modifier |
| `techArchetype_boostsTech` | TERRAN_BC_TRANSITION @ 0.6 | techDelta > 0, armyDelta < 0 |
| `moderateConfidenceTech_emitsSmallerBoost` | ZERG_VIPER_SUPPORT @ 0.4 | techDelta > 0, < high-conf |
| `compositionArchetype_boostsArmy` | TERRAN_MARINE_TANK @ 0.6 | armyDelta > 0, basesDelta < 0 |
| `moderateConfidenceComposition_emitsSmallerBoost` | ZERG_ROACH_HYDRA @ 0.4 | armyDelta > 0, < high-conf |
| `moderateConfidenceMacro_emitsSmallerBoost` | ZERG_MACRO @ 0.4 | economyDelta > 0, < high-conf |
| `combinedSignal_harassAndDefensiveHold` | BANSHEE_HARASS @ 0.6 + DEFENSIVE_HOLD | economyDelta positive from combined |
| `combinedSignal_harassAndEarlyMacro` | DT_HARASS @ 0.6 + EARLY_MACRO | techDelta stacks above category-only |
| `combinedSignal_techAndEarlyMacro` | BC_TRANSITION @ 0.6 + EARLY_MACRO | techDelta stacks, economyDelta positive |
| `combinedSignal_compositionAndMidSkirmish` | MARINE_TANK @ 0.6 + MID_SKIRMISH | armyDelta stacks above category-only |
| `combinedSignal_compositionAndDefensiveHold` | STALKER_COLOSSUS @ 0.6 + DEFENSIVE_HOLD | armyDelta stacks, techDelta positive |

| `sameCategoryDedup_highestConfidenceWins` | 3× COMPOSITION (0.7, 0.6, 0.5) | only 1 modifier fires (highest conf) |
| `crossCategoryStacking_allFireIndependently` | RUSH@0.7 + COMPOSITION@0.6 + HARASS@0.5 | 3 category modifiers (one per category) |

**Dedup tests** (in `DroolsDominanceWeightStrategyTest`):

| Test | Input | Asserts |
|------|-------|---------|
| `resolve_deduplicatesPerCategory` | 3 COMPOSITION assessments (0.7, 0.6, 0.4) | DataStore receives 1 COMPOSITION entry (0.7) |
| `resolve_keepsHighestPerCategoryAcrossCategories` | 2 RUSH (0.8, 0.5) + 1 TIMING (0.6) | DataStore receives 1 RUSH (0.8) + 1 TIMING (0.6) |

**Test pattern:** every new category gets high-confidence, moderate-confidence,
and below-threshold tests. Every new combined rule gets a stacking test.
Same-category dedup is tested at both the strategy level (Java) and the
rule unit level (DRL confirms single-assessment-per-category produces
expected modifiers).
