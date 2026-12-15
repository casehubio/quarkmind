# Handoff — quarkmind

**Active: #876 (phase offset / switch rate investigation).** Branch: `issue-876-phase-offset-switch-rate`. Last updated 2026-12-15.

**Read first:** `docs/sc2-physics-constants.md` §0, then this HANDOFF's §876 findings and §Session discipline.

## Session discipline — MANDATORY

Two failure modes that caused multi-session hour losses. These are in CLAUDE.md Critical Gotchas and must be followed:

1. **Never re-derive established findings.** If the physics doc or a commit documents a value as "measured" or "verified," accept it as the starting point. It CAN be challenged — but only with evidence of superior or more correct physics, never with magic numbers or tuning. If you catch yourself computing a value already in the physics doc, STOP.

2. **Never trust data labels — always count.** Before using ANY SC2 recording: count unique worker tags, check the loop range, verify the count matches the filename. Print raw data rows (loop, tag, patch, state) before constructing ANY theory. If a theory requires "variance" or "jitter," that's a red flag — SC2 physics is usually simple and deterministic.

## #875 results (committed on issue-841 branch)

Three measured SC2 mechanics wired into buildPatchInfos: recentlyMined (170-loop window from harvest completion), claimed (rerouted in-flight workers via `w.rerouted` flag in `isAcceptable()`), evaluateArrival's `targetPatchIndex` replacing nearest-distance selection. Pinball eliminated (342 → 6 reroutes at 2.0 w/p). ArrivalDecisionTest passes.

## #876 findings — old mineral-Nw recordings mislabeled, but #850 baselines are correct

**Old recordings (superseded):** `mineral-16w` has 23 workers, `mineral-24w` has 30. These were replaced by #850's like-for-like recordings.

**#850 like-for-like recordings (current baselines):**

| File | target | actual | Status |
|------|--------|--------|--------|
| like-for-like-16w-run1 | 16 | 19 | WRONG — excluded from baseline |
| like-for-like-16w-run2 | 16 | 19 | WRONG — excluded from baseline |
| like-for-like-16w-run3 | 16 | **16** | **CORRECT — used for 3.40u** |
| like-for-like-16w-run4 | 16 | **16** | **CORRECT — used for 3.40u** |

**The 3.40u baseline at 2.0 w/p IS correct** (from run3/run4 with verified 16 workers). The accuracy gap is REAL:
- Pre-#875 EM: 3.39u (via 342 pinball reroutes — accidentally matched SC2)
- Post-#875 EM: 2.85u (6 reroutes — pinball eliminated, gap exposed)
- SC2: 3.40u (from like-for-like-16w run3/run4)

**The gap is -16% at true 2.0 w/p.** The reroute mechanics are wired correctly (#875), but the EM doesn't reroute enough in steady state (0% vs SC2's switch rate). The phase offset diagnostic shows workers converge to arriving with minerLr = 2-3 (dock almost empty).

**13% switch rate from sustained-order-16w** is from 23 workers (2.9 w/p), not true 2.0 w/p. At 2.9 w/p close patches have 3 workers → legitimate rerouting. Need to check SC2's actual switch rate at true 16w from the like-for-like run3/run4 recordings.

**PhysicsConfig @WithDefault synced:** approach 20→23, postPickup 7→8 (runtime values were already correct via application.properties).

## #876 session 2 findings (2026-12-15)

**Two code fixes landed:**
1. `assignWeightedPatch` → `assignToNearestPatchByDistance` — matches SC2 §0 ("nothing is checked before it sets out"). Improved 1.5 w/p (-2.6%), 3.0 w/p (+11.6%), 4.5 w/p (+7.9%).
2. `returnTarget` uses `w.position` (actual dock) instead of `miningTarget(patch, basePos)` — correct per SC2 physics, makes dock-face diversity self-sustaining.

**6 test failures** from the initial assignment change — tests check pre-tick distribution (all workers now assigned to same nearest patch). Need updating once spawn model is resolved.

**Per-patch geometry is essentially exact (±0.1u).** Raw analysis of run4 (118 trips) confirmed EM matches SC2 to hundredths on 6 of 7 occupied patches. The gap is entirely on p1, where SC2 workers dock on two different faces (west 2.28u + north 3.28u) while the EM docks all workers on the west face.

**Dock-face split on p1 — analyzed but not yet implementable:**
- 3 steady-state workers on p1: ...8274 (west face), ...1138 + ...8305 (north face, shared dock at 130.63, 160.33)
- ...1138 switches from west to north on trip 2 (loop 348): arrives at p1's west boundary with the west face EMPTY, turns north (facing 6.21→0.71→1.44, holds 1.44 = due north along outline)
- Cannot distinguish SC2 target reassignment from footprint pathfinding without order-trace fields (run4 lacks orderAbility/orderTargetTag)
- **Do not add dock-face code until an order-trace recording captures the exact approach**

**3.64u provenance resolved:**
- Physics doc 3.64u (23 trips) came from unpreserved extraction code (commit 63f7d9a4)
- like-for-like-16w-run4-run1.json yields 118 trips (116 steady-state), SL mean 3.015u, walked 3.103u
- Both values preserved in physics doc; reproduction script saved at `profiler/extract-walk-distances.py`

**Next: SC2 order-trace recording**

```bash
mvn test -pl quarkmind-sc2 -Psc2 \
  -Dtest="SustainedMiningOrderTraceProfilerTest#recordSustainedMiningOrderTrace" \
  -Dtrace.playbook=playbooks/cal-mineral-saturated-16w.yaml \
  -Dtrace.workers=16 \
  -Dtrace.stabTicks=10 \
  -Dtrace.measureTicks=70 \
  -Dtrace.name=order-trace-16w-dockface \
  -Dtrace.trials=1
```

Check loops 320–370 on p1: does orderTargetTag change between trips, or does the pathfinder route around the 2×1 footprint with one unchanged gather order?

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
7. **Correct baselines (from #850 like-for-like, verified worker counts):** 1.0=2.92u (8w), 1.5=2.99u (12w), 2.0=3.40u (16w run3/run4), 3.0=3.66u (24w), 4.5=3.43u (36w).
8. **Old mineral-Nw recordings are superseded.** mineral-16w has 23 workers, mineral-24w has 30. Use like-for-like recordings from #850 instead. Also: like-for-like-16w-run1/run2 have 19 workers — only run3/run4 (16 workers) are valid for 2.0 w/p.
