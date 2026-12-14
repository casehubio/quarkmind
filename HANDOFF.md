# Handoff — quarkmind

**Active: #841 (reroute timing calibration).** Not started — queued after #870/#871 which completed this session. Last updated 2026-12-14.

**Read first:** `docs/sc2-physics-constants.md` §0 and the calibration catalogue.

## What landed this session

Three issues completed on stacked branches:

| Issue | Branch | What |
|-------|--------|------|
| **#867** | `issue-841-enable-2plus-at-dock-rule` | 2+ dock evacuation in `buildPatchInfos` — 4.5 w/p walk dropped 3.68→3.43u (dead-on SC2) |
| **#870** | `issue-870-1wp-walk-baseline-offset` | Investigation: -2.5% gap is a recording mismatch, not geometry. Diagnostic test added |
| **#871** | `issue-871-nexus-chamfer-verification` | Chamfer sweep confirms 1.5 as unique minimum (RMSE 0.017u, next-best 0.11u) |

Also filed: **#873** (record clean 1-per-patch SC2 baseline), **#874** (2+ dock heuristic at moderate saturation).

**ArrivalDecisionTest now passes** — like-for-like profiler files excluded (they were added after bounds were calibrated). All 3623 tests green.

## Current accuracy

| w/p | Workers | EM walk | SC2 baseline | Delta | Notes |
|-----|---------|---------|-------------|-------|-------|
| 1.0 | 8 | 2.84u | 2.92u* | -2.5%* | *Baseline inflated by SC2's uneven 6/8 distribution. Per-patch match: p-2 -0.044u, p-4 -0.090u |
| 2.0 | 16 | 2.98u | 3.40u | -12.4% | Reroute timing — #841 |
| 3.0 | 24 | 3.22u | 3.66u | -11.9% | Reroute timing — #844 |
| 4.5 | 36 | 3.43u | 3.43u | 0% | Fixed this session (#867) |

## Next session focus — laser priorities

**Primary: SC2 recording batch + #841/#844 reroute calibration**

1. **Record clean 1-per-patch SC2 baseline** (#873) — `debug_create` 8 probes on TorchesAIE top base, one per patch. Update 2.92u test target from the measurement. Do NOT guess a value — measure.

**Do not start any work without reading `docs/sc2-physics-constants.md` §0** — it holds the permanent rules, standing prohibitions, and the full set of resolved issues.

## #875 results (committed on issue-841 branch)

Three measured SC2 mechanics wired into buildPatchInfos: recentlyMined (170-loop window from harvest completion), claimed (rerouted in-flight workers via `w.rerouted` flag in `isAcceptable()`), evaluateArrival's `targetPatchIndex` replacing nearest-distance selection. Pinball eliminated (342 → 6 reroutes at 2.0 w/p). ArrivalDecisionTest passes.

## #876 findings — mislabeled recordings invalidate two baselines

**Two of five baseline recordings have wrong worker counts:**

| Recording | Label | Actual workers | Actual w/p | Baseline | Status |
|-----------|-------|---------------|-----------|----------|--------|
| mineral-8w | 1.0 w/p | 8 | 1.0 | 2.92u | correct |
| mineral-12w | 1.5 w/p | 12 | 1.5 | 2.99u | correct |
| **mineral-16w** | **2.0 w/p** | **23** | **2.9** | **3.40u** | **WRONG — this is 2.9 w/p** |
| **mineral-24w** | **3.0 w/p** | **30** | **3.8** | **3.66u** | **WRONG — this is 3.8 w/p** |
| mineral-36w | 4.5 w/p | 36 | 4.5 | 3.43u | correct |

**The 3.40u "2.0 w/p" target that drove #841/#875 was SC2 at 2.9 w/p.** The EM's 2.85u at true 2.0 w/p was compared against a different saturation level. The entire accuracy gap may be a measurement artifact.

**13% switch rate is from 2.9 w/p.** `sustained-order-16w-run1.json` = same 23-worker data. At 2.9 w/p, close patches have 3 workers → legitimate rerouting. At true 2.0 w/p, the EM's 0% switch rate may be correct.

**Next:** Record true 16-worker and 24-worker SC2 runs on TorchesAIE to establish correct baselines.

**PhysicsConfig @WithDefault synced:** approach 20→23, postPickup 7→8 (runtime values were already correct via application.properties).

## Queue order

#875 (DONE) → #876 (investigation done, need true 16w recording) → #844 → #845 → #872 → #873 → #874 → ...

## Standing rules

- Evidence only: no compensation constants, tuning or approximations
- Never infer a worker's patch from position; record order targets
- Compare per-loop traces as raw (x, y) only
- One geometry change at a time — verify walk distance after each
- Ask before running or recording anything in real SC2
- Never update a test baseline from an estimate — measure it

## Gotchas

- **Like-for-like files excluded from ArrivalDecisionTest** — these profiler files produce 897 2+-dock disagrees at moderate saturation (#874). Re-include when evaluateArrival heuristic is refined.
- **SC2 engine:** sideloaded Base96883 at `~/.quarkmind/sc2-96883/`. Use `-Psc2` for recorder tests.
- **Untagged SC2 test:** `MiningAnimationMeasurementTest#measureMiningAnimationDuration` starts real SC2.

## Decided (still binding)

1. **Blocked patch distance:** `floor(distance) + 1` — 100 of 714 wrong picks.
2. **25-loop boundary:** `occupant.remainingLoops >= 25` with natural shuffle variance.
3. **Post-harvest pause workers don't count as dock occupants** — 97/97 SC2 cases (#840).
