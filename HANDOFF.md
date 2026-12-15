# Handoff — quarkmind

**Active: #877 → #878 → #879 (walk distance calibration chain).** Branch: `issue-876-phase-offset-switch-rate`. Last updated 2026-12-15.

**Read first:** `docs/sc2-physics-constants.md` §0 and §15b "Dock-face variation from two-hop arrival bounce", then this HANDOFF.

## Session discipline — MANDATORY

Two failure modes that caused multi-session hour losses. These are in CLAUDE.md Critical Gotchas and must be followed:

1. **Never re-derive established findings.** If the physics doc or a commit documents a value as "measured" or "verified," accept it as the starting point. It CAN be challenged — but only with evidence of superior or more correct physics, never with magic numbers or tuning. If you catch yourself computing a value already in the physics doc, STOP.

2. **Never trust data labels — always count.** Before using ANY SC2 recording: count unique worker tags, check the loop range, verify the count matches the filename. Print raw data rows (loop, tag, patch, state) before constructing ANY theory. If a theory requires "variance" or "jitter," that's a red flag — SC2 physics is usually simple and deterministic.

## #876 closed — dock-face variation is a two-hop arrival bounce (2026-12-15)

**Finding:** Dock-face diversity is a side effect of the existing evaluateArrival rules, not a separate dock-face mechanism. Verified on `order-trace-16w-dockface-run1.json` (bottom base, 23 workers): worker ...3985 on patch (131.0, 46.5) shows 7 pickups — 3 north-face docks perfectly correlated with two-hop arrival bounces (p46→p48→p46), 4 west-face docks with no target change. Both hops fire at the Minkowski boundary.

- Hop 1: occupant minerLr 28/33 (≥26 → leave)
- Hop 2: occupant minerLr 11/14 (≤24 → acceptable, worker returns)
- North-face docking follows from approach geometry: from (130.2, 47.6) the nearest point on p46's outline is on the north edge (y≈47.375)

No new emulator code required. Documented in physics doc §15b.

**Run4 loop 348** (top-base p1 dock-face switch): consistent with this two-hop bounce mechanism rather than directly observed — run4 lacks `orderTargetTag`.

## Current walk distance profile (after #875/#876)

| w/p | EM | SC2 | Delta | Reroutes | Distribution |
|-----|-----|-----|-------|----------|-------------|
| 1.0 | 2.73u | 2.92u | -6.5% | 17 | [1,1,2,0,1,1,1,1] |
| 1.5 | 2.91u | 2.99u | -2.6% | 34 | [1,1,2,1,2,2,2,1] |
| 2.0 | 2.85u | 3.40u | **-16.2%** | 86 | [2,2,2,2,2,2,2,2] |
| 3.0 | 4.56u | 3.66u | **+24.5%** | 1710 | [4,4,5,2,4,1,3,1] |
| 4.5 | 3.78u | 3.43u | +10.2% | 11700 | [6,6,6,3,6,3,3,3] |

**Root cause:** evaluateArrival converges to even distributions; SC2 settles on uneven [3,2,2,3,2,2,0,2] at 2.0 w/p. Even spread eliminates dock contention (too low at 2.0 w/p), while over-rerouting at 3.0+ w/p produces excessive walk extension.

## 15 test failures (5 unique)

- RedistributionTest (6): initial distribution tests expect pre-tick spread; `assignToNearestPatchByDistance` puts all on nearest, redistribution happens via evaluateArrival over ticks
- WalkDistanceInstrumentationTest (6): distribution, walk distances, reroute rates all shifted
- ApproachLineDockTest (1): rerouted worker target not on approach line (sinAngle=-0.1088)
- DualRunCalibrationTest (2): gas baseline 25.36% error; early tick mineral spread -60

## Issue chain (implementation order)

1. **#877** — Fix production-flow redistribution: workers added during gameplay all stay on nearest patch (only 1 patch used)
2. **#878** — Fix steady-state distribution convergence: EM converges to even, SC2 is uneven at 2.0 w/p
3. **#879** — Fix over-rerouting at 3.0+ w/p: 1710 reroutes vs expected ~551
4. **#880** — Fix remaining test failures (ApproachLineDock, DualRunCalibration) — may self-resolve after #877/#878
5. **#865** — Economics plugin tick error (supply type, independent)
6. **#841/#844** — superseded by #877-#879 chain; comments updated with new numbers

## #875 results (committed on issue-841 branch, cherry-picked)

Three measured SC2 mechanics wired into buildPatchInfos: recentlyMined (170-loop window from harvest completion), claimed (rerouted in-flight workers via `w.rerouted` flag in `isAcceptable()`), evaluateArrival's `targetPatchIndex` replacing nearest-distance selection. Pinball eliminated (342 → 6 reroutes at 2.0 w/p). ArrivalDecisionTest passes.

## Code changes on this branch

1. `assignWeightedPatch` → `assignToNearestPatchByDistance` — matches SC2 §0
2. `returnTarget` uses `w.position` (actual dock) instead of `miningTarget(patch, basePos)`
3. Physics doc §15b: dock-face variation subsection + `order-trace-16w-dockface` data file
4. `profiler/extract-walk-distances.py` — reproduction script for 118-trip baseline

## Standing rules

- Evidence only: no compensation constants, tuning or approximations
- Never infer a worker's patch from position; record order targets
- Compare per-loop traces as raw (x, y) only
- One geometry change at a time — verify walk distance after each
- Ask before running or recording anything in real SC2
- Never update a test baseline from an estimate — measure it

## Decided (still binding) — do NOT re-derive

1. **Blocked patch distance:** `floor(distance) + 1` — 100 of 714 wrong picks.
2. **25-loop boundary:** ≤24 stay, ≥26 leave, ==25 tie-break by SC2 unit list order.
3. **Post-harvest pause workers don't count as dock occupants** — 97/97 SC2 cases (#840).
4. **Sort order validated:** emptyDock > notRM > wholeDistance > mapScan — 829/829 sweep arrivals.
5. **Dock phase constants (measured, all Faster-speed):** approach=23, mining=22, post-pickup=8 loops. Total at dock=53.
6. **SC2 auto-mining is a mineral-lock system** — workers return to their assigned patch each trip. Switching happens only via dock arrival reroute (evaluateArrival).
7. **Correct baselines (from #850 like-for-like, verified worker counts):** 1.0=2.92u (8w), 1.5=2.99u (12w), 2.0=3.40u (16w run3/run4), 3.0=3.66u (24w), 4.5=3.43u (36w).
8. **Old mineral-Nw recordings are superseded.** mineral-16w has 23 workers, mineral-24w has 30. Use like-for-like recordings from #850 instead.
9. **Dock-face variation is from two-hop arrival bounce** — not a separate mechanism. Verified on (131.0, 46.5): 7/7 trips perfectly correlated with evaluateArrival cascades. No dock-face code needed.

## Gotchas

- **Like-for-like files excluded from ArrivalDecisionTest** — these profiler files produce 897 2+-dock disagrees at moderate saturation (#874). Re-include when evaluateArrival heuristic is refined.
- **SC2 engine:** sideloaded Base96883 at `~/.quarkmind/sc2-96883/`. Use `-Psc2` for recorder tests.
- **Untagged SC2 test:** `MiningAnimationMeasurementTest#measureMiningAnimationDuration` starts real SC2.
- **Filename trap:** `order-trace-16w-dockface-run1.json` has 23 workers (2.875 w/p), not 16.
