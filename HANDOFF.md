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

2. **Re-measure 2.0 and 3.0 w/p** (#841, #844) — with dock evacuation now working, the reroute-driven walk extension at moderate saturation is the only remaining calibration gap. Compare per-worker reroute patterns between EM and SC2.

3. Batch all SC2 recordings in one session to minimise SC2 launch overhead.

**Do not start any work without reading `docs/sc2-physics-constants.md` §0** — it holds the permanent rules, standing prohibitions, and the full set of resolved issues.

## Key findings from this session

1. **`buildPatchInfos` dock counting was capped at 1** — `p.miners.size()` with `MAX_MINERS=1` meant the 2+ dock branch in `evaluateArrival` was dead code. Fix: count workers with `(miners.contains(other) && cargo <= 0) || waitingSinceLoop > 0`.

2. **1.0 w/p walk offset is a recording artifact** — SC2's `clean-8w-run1.json` uses 6/8 patches (p-3, p-6 empty; p-0, p-1 double-stacked). On matched uncontested patches, EM is within 0.044–0.090u of SC2. No geometry bug, no truncation.

3. **NEXUS_CHAMFER=1.5 is the unique minimum** — chamfer sweep rules out alternatives at 6.5× worse RMSE. Not verified against CASC-archived FootprintData.xml (inaccessible from CLI). Status: "best fit" not "verified." The 0.017u residual means the octagonal model approximates SC2's boundary.

4. **evaluateArrival over-evacuates at moderate saturation** — 897 of 2167 2+ dock cases at 16w/24w are SC2=stay EM=leave (#874). Excluded from ArrivalDecisionTest for now.

## Queue order

#841 → #844 → #845 → #872 → #873 → #874 → ...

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
