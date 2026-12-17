# Handoff — quarkmind

**Branch:** `issue-876-phase-offset-switch-rate`. Last updated 2026-12-17.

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

## Dead ends — do NOT revisit

These were investigated, tried, and reverted this session. Each is proven wrong with data.

1. **Lookahead braking in moveOneLoop (ed4d160d, REVERTED).** Added `nextSpeed * dt + discreteStopDist(nextSpeed)` check before accelerating. Correct physics (SC2's 2.30u walk = 27 loops matches EM's 2.34u = 27 loops after fix). But it changed walk distances at ALL saturations — 1.0 w/p improved (-6.5% → -2.1%) while 3.0 w/p regressed (+8.6% → +21.9%) and 4.5 w/p regressed (-2.3% → -18.9%). The braking fix is correct but PREMATURE — apply only after the reroute rate is fixed.

2. **Spread initial assignment (0e979b6f, REVERTED).** Changed `onInitialWorkers` from `assignToNearestPatchByDistance` to `assignToNearestPatch`. Violated frozen §0 ("nothing checked before setting out, nothing changes mid-walk"). Synchronized all workers into the same phase at tick 0. Regressed 3.0 w/p and 4.5 w/p. `assignToNearestPatchByDistance` is the frozen mechanic — SC2 also starts all-on-nearest and redistributes via dock reroutes.

3. **135−108=27≥26 reroute cliff arithmetic.** The 108-loop cycle is for 1.0 w/p (2.34u walk). At 3.0 w/p, workers walk ~4u, giving ~123-loop cycles. 135−123=12≤24 → stays. The cliff arithmetic does NOT explain the 3.0 w/p reroutes. SC2's 2.30u walk also takes 27 loops (matching the EM exactly for the same distance).

4. **isAtTarget(0.07) as a -4 loop/leg bug.** At speed 1.31 u/s, 0.07u = 1.19 loops — not 4. The -4 loop/leg gap between EM (27) and SC2 (~31) on the cycle diagnostic was from DISTANCE (2.34u vs 2.92u), not arrival threshold.

5. **ArrivalDecisionTest 20 stay-disagrees as cause of 3.0 w/p gap.** All 20 have lr ≥ 45 (occupant hasn't started mining — approach phase). These are from controlled recordings (pick-*, fill-*, gate1-*), NOT from 24w production flow. 0/20 affect 3.0 w/p. evaluateArrival is 99.97% faithful (2860/2861 lr≥26 leaves, 193/193 2+-dock leaves).

6. **Settling window contaminating the walk mean.** `walkDistanceProfile_torchesAIE` already filters to loop ≥ 2200 (`stabilisationLoops = 100 * LOOPS_PER_TICK`). The settling burst adds only +0.11u to the mean (4.41u all-loops vs 4.30u ≥ 2000). NOT the cause of the +8.6% gap.

## Scope of the remaining problem — do NOT over-complicate

The model is mostly correct. Do not add heuristics, thresholds, or kinematic patches.

**What works (freeze these):**
- evaluateArrival: 99.97% match (2860/2861 lr≥26, 193/193 2+-dock). Do not modify.
- assignToNearestPatchByDistance: frozen §0. Do not replace.
- returnToPatchOrReassign: §15b Finding 4. Preserves assignedPatch correctly.
- Mean(direct) = 2.929u matches EdgeEdge = 2.921u to 0.008u. Geometry is correct.
- p-0 (0 reroutes, 169 trips) and p-1 (13 reroutes, 170 trips): completely locked in.
- 4.5 w/p: -2.3% (solved).

**What's broken:** 2-3 workers playing hot-potato on p-2..p-7, generating 385 rerouted trips out of 1150 steady-state trips. This single mechanism accounts for the entire +8.6% gap at 3.0 w/p.

### Hot-potato ring (proven by HotPotatoTraceTest)

Workers bounce through far patches in a ring (e.g., w-8: p-5→p-3→stays→p-7→p-2→p-5→p-7→p-5→p-6→stays×2→p-4) while p-0 and p-1 sit locked in. RerFROM ≈ RerTO on every patch (symmetric swaps):

| Patch | Direct | RerFROM | RerTO | EdgeEdge |
|-------|--------|---------|-------|----------|
| p-0 | 169 | 0 | 1 | 2.26u (close) |
| p-1 | 157 | 13 | 14 | 2.25u (close) |
| p-2 | 107 | 62 | 64 | 2.36u (close) |
| p-3 | 60 | 59 | 59 | 3.33u (far) |
| p-4 | 101 | 64 | 65 | 3.28u (far) |
| p-5 | 59 | 60 | 59 | 3.53u (far) |
| p-6 | 64 | 56 | 54 | 3.28u (far) |
| p-7 | 48 | 71 | 69 | 3.09u (far) |

### 2.0 w/p: -9.8% (EM 2.85u vs SC2 3.162u)

Zero steady-state reroutes. Distribution [2,2,2,2,2,2,2,2]. SC2 run4 has DIFFERENT distribution ([3,2,2,3,2,2,0,2]) with extra workers on north-face patches (3.28u each). Gap is from SC2 distribution difference, not EM logic.

### Rejection-side analysis (commit 6b9cac96 — DONE)

HotPotatoTraceTest now wires `rerouteCallback` to capture full rejection chains per trip: fromPatch, workersAtDock, harvesterLr, totalWorkers at each hop.

**Finding 1 — mechanism is 1-dock lr ≥ 25, not 2+-dock evacuation.** ~90% of rejection events have dk=1. Only 5 out of ~30 total rejection events across 3 top workers have dk=2. RejLr ranges from 25 to 44 — broader than the "26-28 close-patch cliff."

**Finding 2 — multi-hop chains are common.** 7 of 24 rerouted trips involve 2-4 hops. Example: w-1 Trip 6 chains through 4 patches: p-7(lr=31)→p-1(dk=2,lr=23)→p-2(dk=2,lr=20)→p-7(lr=25)→lands at p-4. walkDist=8.722u.

**Finding 3 — 9.120u mystery solved.** w-8 Trip 10 is a double-reroute bounceback: p-6(dk=1,lr=42)→p-4(dk=1,lr=32)→back to p-6. NOT obstacle pathing. Worker bounced out and back, registering as "direct" (start==end) with 3× edge-to-edge walk.

### SC2 chain analysis (DONE)

Analyzed SC2 like-for-like-24w run3-6 (loop range 46-1145, 24 workers per loop).

**SC2 does chain.** 213 retarget events across 500 trips (loop ≥ 400). 65% of events are part of chains. Example: p-5→p-1→p-5→p-4 across 150 loops.

**But SC2 chains damp.** Only 73/500 trips = 14.6% end at a different patch than they started. Chains are mostly bouncebacks — workers get rerouted and come back. EM: 385/1150 = 33.5% end-to-end switch rate.

**SC2 switch rate reproduces correctly.** At loop ≥ 400: 14.6% (73/500), consistent with the 14.1% (83/589) in the physics doc.

### Root cause identified: distribution imbalance

SC2 per-patch worker distribution (8 snapshots per run, 4 runs):
- **max-min = 0-2.** Most snapshots: [3,3,3,3,3,3,3,3]. Worst case: one patch at 4, one at 2.
- Distribution is **dynamically flat** — it fluctuates ±1 around 3 but never drifts.

EM per-patch worker distribution:
- **max-min = 4.** Locked at [4,4,5,2,4,2,2,1] in steady state.
- Over-saturated patches (4-5 workers) have tight cycle spacing → lr 8-12 on arrival → workers always stay (< 25).
- Under-saturated patches (1-2 workers) have empty docks on arrival → workers always stay.
- Distribution is **self-reinforcing** — once locked, neither surplus nor deficit corrects.

Physics doc line 229 confirms: "the EM enters lr≥26 on ~100% of trips vs SC2's 25% — driven by uneven distribution, not decision logic."

### Metastability collapse (commit 11e69ee9 — DONE)

Distribution-over-time trace (HotPotatoTraceTest#distributionOverTime_3wp) reveals the EM does NOT start unbalanced — it starts balanced and COLLAPSES:

| Phase | Loops | Distribution | Max-Min | Reroutes/interval |
|-------|-------|-------------|---------|-------------------|
| Initial burst | 0-110 | [0,1,18,0,2,0,1,2] | 18 | 6 |
| Settling | 110-660 | Rapidly equalizes | 3→0 | 27→14 |
| Balanced churn | 660-7700 | [3,3,3,3,3,3,3,3] | 0-2 | 14→130 (increasing!) |
| Phase transition | 7700-8800 | Collapses | 0→4 | 123→91 |
| Locked | 8800+ | [4,4,5,2,4,2,2,1] | 4 | 0 |

**Key finding:** The distribution is PERFECT [3,3,3,3,3,3,3,3] at loop 7700 with max-min=0. It collapses to [4,4,5,2,4,2,2,1] by loop 8800. SC2 recordings only cover loop 46-1145, where the EM also looks balanced. The collapse happens later — SC2 may or may not collapse, but we can't tell from 1100-loop recordings.

### Phase-disruption feedback loop (commit 9ded9458 — DONE)

Arrival LR histogram during balanced phase (loop 2200-5500, 388 reroute events):
- Peak at lr=29-32 (approach phase collision) — workers arriving 21-24 loops after the occupant docked
- With 3 workers per patch and ~140-loop cycle, ideal inter-arrival = 47 loops → lr=6 (stay)
- Workers are NOT evenly spaced in phase despite balanced assignment counts

**Root mechanism:** Rerouting injects workers into a patch at a time determined by the SOURCE patch's cycle, not the DESTINATION's natural spacing. This creates phase collisions (two workers arriving close together), which triggers more rerouting, disrupting more phases. The feedback loop sustains a ~25% reroute rate even with perfect [3,3,3,3,3,3,3,3] distribution, until a fluctuation creates an absorbing state.

**Why the EM collapses but SC2 may not:** The EM's shorter walk (-6.5% to -9.8% at 1.0-2.0 w/p) means shorter cycles and tighter inter-arrival gaps. This provides less margin against phase collisions — a 20% timing variance on a 42-loop gap hits lr=25 more easily than on a 47-loop gap. The EM's weaker damping lets the feedback loop run hotter, increasing the chance of finding an absorbing state.

### Root cause identified: dock-face splitting (this session)

**1-worker walk physics is correct.** debug-create-1w vs EM on p-2: 52 walk loops each, 4.600u vs 4.669u (1.5%). DEPOSIT_DURATION_LOOPS = 2 is correct (SC2 p-4/p-5/p-6 cycles match EM within 0-3 loops on matching dock faces). No changes needed to SimulatedWorker.java or ARRIVAL_THRESHOLD.

**SC2 vs EM switch rate in same window (loops 400-1145, top base run6):**
- SC2: 13.7% switch rate, MeanDirect = 3.269u
- EM: 44.6% switch rate, MeanDirect = 3.107u (later corrected: 2.937u at stagger 1.4)

**The dock-face split is the missing physics.** SC2 run6 p-0 (125.0, 165.5) shows workers docking on MULTIPLE faces:
- South face: walkFromBase = 5.15u (317 observations)
- East face: walkFromBase = 6.39u (57 observations, Worker 4356833282)

With the east-face walk (~3.4u per leg, ~131-loop cycle), lr = 135 - 131 = 4 ≤ 24 → STAY.
The EM's `miningTarget()` always returns the same edge point (south face, 2.26u, 104-loop cycle), so lr = 135 - 104 = 31 ≥ 26 → LEAVE.

**The metastability collapse, phase-disruption feedback, and reroute chains are all SYMPTOMS of the dock-face problem.** Close patches cycle too fast (104 loops instead of ~124) because all workers use the short face, creating lr ≥ 26 on every third arrival, which triggers rerouting cascades.

### Next session — gated calibration plan

**Plan:** `docs/plans/2026-12-17-dock-face-calibration.md`

Execute the 8-gate plan. Each gate is a permanent unit test. No gate can be skipped.

| Gate | What | Workers | Patches | Batch |
|------|------|---------|---------|-------|
| 1 | 1 worker, p-0, cycle time | 1 | p-0 | 1 |
| 2 | 1 worker, p-4, cycle time | 1 | p-4 | 1 |
| 2b | 2 workers, p-0, zero-wait | 2 | p-0 + p-3 | 2 |
| 3 | 3 workers, p-4, stays locked | 3 | p-4 + p-0 | 2 |
| 4 | 3 workers, p-0, expose lr ≥ 26 | 3 | p-0 + p-3 | 2 |
| 5 | 3 workers, p-0, fix verified | 3 | p-0 + p-3 | 3 |
| 6 | 8 workers, distribution | 8 | 8 | 4 |
| 7 | 24 workers, switch rate | 24 | 8 | 4 |

**Principle: keep the model simple.** The fix is in `miningTarget()` dock-face routing, not in adding heuristics or compensation constants.

## Current walk distance profile (07163dc3 baseline — all tests pass)

| w/p | EM | SC2 (verified) | Delta | Reroutes | Distribution |
|-----|-----|----------------|-------|----------|-------------|
| 1.0 | 2.73u | 2.92u | -6.5% | 8 | [1,1,2,0,1,1,1,1] |
| 1.5 | 2.88u | 2.99u | -3.7% | 20 | [1,1,2,1,2,1,2,2] |
| 2.0 | 2.85u | 3.162u | -9.8% | 28 | [2,2,2,2,2,2,2,2] |
| 3.0 | 4.29u | 3.948u | +8.6% | 1000 | [4,4,5,2,4,2,2,1] |
| 4.5 | 4.20u | 4.296u | -2.3% | 1475 | [6,5,6,4,6,3,3,3] |

## Tests

**3623 pass, 0 fail, 3 skipped.** ArrivalDecisionTest (3,680 SC2 arrivals): pass.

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
12. `assignToNearestPatchByDistance` is frozen §0 for `onInitialWorkers` — do not replace with spread assignment.
13. `DEPOSIT_DURATION_LOOPS = 2` is measured from SC2 1-probe traces (commit 423e2515) — do not change.
14. `ARRIVAL_THRESHOLD = 0.07` — at speed 1.31 u/s this is 1.19 loops, not a multi-loop bug.
15. `walkDistanceProfile_torchesAIE` measurement window starts at loop 2200 (`stabilisationLoops = 100 * LOOPS_PER_TICK`) — the reported means are already steady-state.
16. The lookahead braking fix (`nextSpeed * dt + discreteStopDist(nextSpeed)`) is correct physics but must wait until the reroute rate is fixed — it amplifies the reroute problem at 3.0/4.5 w/p.
