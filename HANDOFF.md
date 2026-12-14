# Handoff — quarkmind

**Active: #876 (phase offset / switch rate investigation).** Branch: `issue-876-phase-offset-switch-rate`. Last updated 2026-12-14.

**Read first:** `docs/sc2-physics-constants.md` §0, then this HANDOFF's §876 findings and §Session discipline.

## Session discipline — MANDATORY

Two failure modes that caused multi-session hour losses. These are in CLAUDE.md Critical Gotchas and must be followed:

1. **Never re-derive established findings.** If the physics doc or a commit documents a value as "measured" or "verified," accept it as the starting point. It CAN be challenged — but only with evidence of superior or more correct physics, never with magic numbers or tuning. If you catch yourself computing a value already in the physics doc, STOP.

2. **Never trust data labels — always count.** Before using ANY SC2 recording: count unique worker tags, check the loop range, verify the count matches the filename. Print raw data rows (loop, tag, patch, state) before constructing ANY theory. If a theory requires "variance" or "jitter," that's a red flag — SC2 physics is usually simple and deterministic.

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

## Decided (still binding) — do NOT re-derive

1. **Blocked patch distance:** `floor(distance) + 1` — 100 of 714 wrong picks.
2. **25-loop boundary:** `occupant.remainingLoops >= 25` with natural shuffle variance.
3. **Post-harvest pause workers don't count as dock occupants** — 97/97 SC2 cases (#840).
4. **Sort order validated:** emptyDock > notRM > wholeDistance > mapScan — 829/829 sweep arrivals (#841 investigation).
5. **Dock phase constants (measured, all Faster-speed):** approach=23, mining=22, post-pickup=8 loops. Total at dock=53. Verified by PhysicsConfigLoaderTest, application.properties, and per-loop SC2 profiler. `@WithDefault` annotations synced.
6. **SC2 auto-mining is a mineral-lock system** — workers return to their assigned patch each trip. Switching happens only via dock arrival reroute (evaluateArrival). Confirmed by LetaBot research and physics doc §15b.
7. **Baseline recordings with CORRECT worker counts:** mineral-8w (8), mineral-12w (12), mineral-36w (36). Baselines: 2.92u, 2.99u, 3.43u.
8. **Baseline recordings with WRONG worker counts:** mineral-16w (23 workers, NOT 16), mineral-24w (30 workers, NOT 24). The 3.40u and 3.66u baselines are from ~2.9 and ~3.8 w/p respectively. DO NOT USE for 2.0 or 3.0 w/p comparisons.
