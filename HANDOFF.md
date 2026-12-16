# Handoff — quarkmind

**Branch:** `issue-876-phase-offset-switch-rate`. Last updated 2026-12-16.

**Read first:** `docs/sc2-physics-constants.md` §0, §15b, and this HANDOFF.

## Session discipline — MANDATORY

1. **Never re-derive established findings.** Use the physics doc.
2. **Never trust data labels — always count.** Print raw rows before constructing theory.
3. **Never accept hardcoded baselines without tracing to source recording.** Run `extract-walk-distances.py`, verify worker count per loop.
4. **Read diagnostic data row by row against the frozen spec** before theorizing. Aggregates hide bugs visible in row 1.
5. **Identify the problem first, then design the minimal reproducer.** Do not run full-saturation diagnostics (24w, 36w) to find a bug — large worker counts introduce reroute cascades, phase drift, and distribution noise that obscure the root cause. Instead: (a) state the specific hypothesis ("the EM's deceleration is too aggressive, cutting 2 loops per walk leg"), (b) build the smallest test that isolates it (1 worker, 1 patch, 1 round trip, per-loop trace), (c) verify the hypothesis row by row, (d) only THEN check the fix against full saturation. The 135−108=27≥26 reroute cliff was proven by arithmetic on 1-worker cycle time, not by observing 1000 reroutes at 24w.

## What was done this session

### Three spec-compliance fixes in evaluateArrival (all committed, all verified against ArrivalDecisionTest 3,680 arrivals)

1. **isAcceptable() filter on 1-at-dock candidates** (commit `2b01eeef`): The leave decision checked `isAcceptable()` but the candidate list added ALL patches. Workers went to unacceptable targets (atDock=2, harvLr=45). Fix: `if (!patches[i].isAcceptable()) continue;` in the 1-at-dock candidate loop. 3.0 w/p reroutes 1710→1215.

2. **2+-at-dock uses workersAtDock not totalWorkers** (commit `07163dc3`): The 2+-at-dock path compared `totalWorkers` for "less busy." Verified: 0/193 real SC2 2+ leaves pick targetAtDock >= selfAtDock. Fix: both leave check and candidate filter use `workersAtDock < occupants`. 4.5 w/p reroutes 9263→1475.

3. **1-at-dock enforces never-to-busier** (commit `38821a05`): Added `totalWorkers <= selfTotal` to both shouldLeave and candidate filter. Verified: 0/154 SC2 24w steady-state leaves go to target.totalWorkers > selfTotal. Zero new ArrivalDecisionTest disagrees. Currently no practical effect at 3.0 w/p — all targets already satisfy the constraint.

### Baselines corrected (all committed)

All three SC2 walk distance baselines from commit 5fd6b05b were unverified and wrong (computed from recordings with wrong worker counts):

| w/p | Was | Verified | Source |
|-----|-----|----------|--------|
| 2.0 | 3.40u | **3.162u** | like-for-like-16w run3 (120 trips) + run4 (118 trips), `extract-walk-distances.py` |
| 3.0 | 3.66u | **3.948u** | like-for-like-24w run3-6 (589 trips), all 24 workers |
| 4.5 | 3.43u | **4.296u** | like-for-like-36w run3-4 (284 trips), all 36 workers |

### ArrivalDecisionTest improved (committed)

`totalWorkers` now includes carrying workers via `lastMinedPatch` tracking, matching the frozen spec ("targeting it plus those carrying back from it") and the EM's `buildPatchInfos` (which counts via `assignedPatch`).

### #876 closed

Dock-face variation proven as two-hop evaluateArrival bounce. Documented in physics doc §15b.

## Current walk distance profile

| w/p | EM | SC2 (verified) | Delta | Reroutes | Distribution |
|-----|-----|----------------|-------|----------|-------------|
| 1.0 | 2.73u | 2.92u | -6.5% | 8 | [1,1,2,0,1,1,1,1] |
| 1.5 | 2.88u | 2.99u | -3.7% | 20 | [1,1,2,1,2,1,2,2] |
| 2.0 | 2.85u | 3.162u | -9.8% | 28 | [2,2,2,2,2,2,2,2] |
| 3.0 | 4.29u | 3.948u | +8.6% | 1000 | [4,4,5,2,4,2,2,1] |
| 4.5 | 4.20u | 4.296u | -2.3% | 1475 | [6,5,6,4,6,3,3,3] |

## Root cause of remaining +8.6% gap at 3.0 w/p

The reroute DECISION logic is now correct:
- SC2's 1-dock lr≥26 leave rate is 77.7% (115/148). EM's is similar (~75%).
- SC2's per-trip switch rate is 14.1% (83/589). EM's is ~75% — but this is because the EM ENTERS 1-dock lr≥26 on ~100% of trips vs SC2's 25%.

**The gap is in HOW OFTEN workers arrive at lr≥26, not in WHAT HAPPENS when they do.**

Verified data:
- SC2 harvesterLr distribution at 24w: peaks at lr 11-24 (50.5%). Workers arrive mid-cycle.
- EM harvesterLr distribution at 24w: peaks at lr 0-10 (48.1%). Workers arrive late-cycle.
- SC2 mean cycle: 139.2 loops. EM: 164.0 loops (+24.8 loops).
- Cycle breakdown: return walk is identical (~32 loops). The gap is in outbound walk (+16.7) and dock wait (+16.1), driven by the uneven distribution [4,4,5,2,4,2,2,1].
- Workers accumulate on busy patches because they arrive at empty docks (during the 8-loop post-pickup pause) and mine without evaluateArrival firing.

**The uneven distribution is self-reinforcing.** Once [4,4,5,2,4,2,2,1] forms, workers on 4-5 worker patches wait longer (4×45=180 loop cycle), while 1-2 worker patches run fast (1×105=105 loops). The initial assignment from `assignToNearestPatchByDistance` creates the uneven distribution; existing evaluateArrival rules maintain it because occ=0 arrivals always mine without evaluation.

**Next step:** Understand why SC2's initial redistribution (also from bulk spawn in like-for-like recordings) produces bnd≈3 on all patches while the EM's produces [4,4,5,2,4,2,2,1]. The minimum reproduction: 8 workers assigned to 1 patch, 7 empty patches. Trace the first 8 reroutes to see which patches get filled and in what order. The pick logic (emptyDock > notRecentlyMined > distance > mapScan) may produce a different order than SC2.

## Test failures (15 → 5 on this branch)

| Test | Before | After | Status |
|------|--------|-------|--------|
| RedistributionTest (6 tests) | 6 fail | **0 fail** | Fixed — runTicks before checking |
| WalkDistanceInstrumentationTest (6 tests) | 6 fail | ~4 fail | Baselines corrected; some thresholds still off |
| ApproachLineDockTest (1 test) | 1 fail | 1 fail | Rerouted worker target geometry |
| DualRunCalibrationTest (2 tests) | 2 fail | 2 fail | Gas 25.4% error, early tick spread |

## Standing rules

- Evidence only: no compensation constants, tuning or approximations
- Never infer a worker's patch from position; record order targets
- Compare per-loop traces as raw (x, y) only
- One geometry change at a time — verify walk distance after each
- Ask before running or recording anything in real SC2
- Never update a test baseline from an estimate — measure it

## Decided (still binding) — do NOT re-derive

1. Blocked patch distance: `floor(distance) + 1`
2. Leave threshold: ≤24 stay, ≥26 leave, ==25 tie-break by SC2 unit list order
3. Post-harvest pause workers don't count as dock occupants (97/97)
4. Sort order: emptyDock > notRM > wholeDistance > mapScan (829/829)
5. Dock phase constants: approach=23, mining=22, post-pickup=8 (53 total)
6. SC2 auto-mining is a mineral-lock system — switching via dock arrival reroute only
7. Verified baselines: 1.0=2.92u, 1.5=2.99u, 2.0=3.162u, 3.0=3.948u, 4.5=4.296u
8. Dock-face variation from two-hop arrival bounce (§15b, #876)
9. 2+-at-dock "less busy" = fewer workersAtDock (0/193 targetAtDock >= selfAtDock)
10. 1-at-dock never to busier: target.totalWorkers <= selfTotal (0/154 at 24w, 0/374 global)
11. SC2 24w switch rate: 14.1% (83/589, 4 launches). EM's decision logic matches SC2 at the per-arrival level.
