# Handoff — quarkmind

Issue #840, branch `issue-840-initial-assignment-distribution`. Open, WIP. Do not close #840, merge, or run work-end.

## Last session (2026-12-12)

Set out to implement three SC2-verified changes in the EM worker simulation. Two landed (30-loop secondary reroute removed; `homePatch` removed as WIP). The work then turned to finding what SC2 actually does when a worker arrives at an occupied dock, because the EM's reroute gate and pick turned out not to be SC2's and nothing verified exists to replace them. No rule was invented; everything recorded is from real SC2 stepped loop by loop with unit order targets.

**Read first:** `docs/sc2-physics-constants.md` §0 "Auto-mining contention — what SC2 does and what the EM does" (one-page summary of both), then §15b "VERIFIED — patch retargeting mechanism" (the evidence).

## Immediate next step

Find the exact stay-or-leave threshold for an arrival at a dock holding exactly one worker, from the existing recordings (no new SC2 runs needed).

- Measure per arrival: loops remaining on the occupant's harvest = loop at which the occupant's `carrying` turns on, minus the arrival loop. Use this, not the occupant's time at the dock — an occupant that queued first started its harvest later than it docked.
- Harvest is a fixed 45 loops, then an 8-loop pause before the worker moves (verified, `interrupt-*` recordings). Check separately what an arrival during the 8-loop pause does.
- Split by whether a less-busy patch exists (some other patch with at least 2 fewer workers). Current table, by occupant's time at dock: 45+ loops → stays 153 of 157; under 30 loops with a less-busy patch → leaves 188 of 208; the middle is mixed.
- Start from one arrival's per-loop trace, not from the aggregate.
- Starting script (session scratchpad, may be gone): logic is reproduced in §15b "Stay vs leave with exactly one worker at the dock"; "at the dock" = gather order on that patch, not carrying, within 0.02u of the patch outline (half-extents 1.375 × 0.875).

Then: the tie-break among near-equal patches (dense sweep of dock positions on p2, p4, p7 at both bases with `-Dtrace.spawnDx/-Dtrace.spawnDy`; lead, not verified: straight-line distance to patch centre rounded down, ties to lower patch tag — only misses are from p2). Then the 5 unexamined stays with 2+ at the dock.

Only after SC2 gives both rules: replace the EM gate and pick together, then dock point (radius 0.375, first loop inside), then deposit point from the actual dock position (only if a recorded SC2 return leg confirms it).

## State of the branch — four tests red on purpose

WIP commit `18c2164b` (not accepted) removed `homePatch`. Do not disable or tune these; they go green when the SC2 gate and pick exist.

| Test | Why it is red |
|---|---|
| `DockRetargetTest#retargetedWorker_canBeRetargetedAgainAtTheNextDock` | No EM worker is retargeted twice in one trip (9–48 workers). SC2 chains up to 6 hops |
| `WalkDistanceInstrumentationTest#walkDistance_increasesWithSaturation` | The EM has almost stopped retargeting, so 2.0 w/p no longer walks further than 1.0 |
| `WalkDistanceInstrumentationTest#walkDistance_matchesSC2ProfilerAt1_5and2_0wp` | Same, 2.0 w/p assertion |
| `WalkDistanceInstrumentationTest#perTripPatchSelection_walkDistanceIncreasesAtModerateSaturation` | Same, 3.0 vs 1.0 = 1.00x |

Cause: the EM pick accepts only a patch with no miner and no lock; SC2 also retargets to occupied patches.

## Gates in use for #840

`WalkDistanceInstrumentationTest#walkDistanceProfile_torchesAIE` and `#singleWorker_torchesAIE_perLoopTrace`, run with `-Pdiagnostic` (that profile runs only tagged tests — run `DockRetargetTest` separately without it).

| Gate | Value now |
|---|---|
| 1-probe cycle (read from output; the test asserts nothing) | 105 |
| 1.0 w/p, unchanged to four decimals, 0 reroutes | 2.9009u / 0 `[1,1,1,1,1,1,1,1]` |
| 1.5 w/p walk distance unchanged to four decimals; reroutes appearing = stop and report | 2.9542u / 0 `[1,1,2,1,2,2,1,2]` |
| 2.0 / 3.0 / 4.5 w/p — information only | 2.9044u / 4, 2.9115u / 4, 2.9116u / 4 |

Before any change this session the rows were 2.9009 / 2.9542 / 3.6735 (175 reroutes) / 2.9129 / 2.9120. Two sets of SC2 targets exist and are not reconciled: physics doc §0 has 2.919 / 2.955 / 3.482 / 4.300 / ~2.98; the test has 2.92 / 2.99 / 3.48 / 4.43 / 3.39. The "2.0" and "3.0" SC2 windows held 23 and 30 probes; the EM runs 16 and 24.

## Standing rules for this work

- Evidence only: no invented rules, compensation constants, tuning, or approximations. Existing tests may encode wrong logic; SC2 recordings decide.
- One worker's per-loop trace compared as raw (x,y); no theories from aggregates.
- Never infer a worker's patch from position — record the order target.
- No NavMesh or pathfinding changes; no mineral patches as NavMesh obstacles (#846).
- External descriptions of SC2 mining (wikis, AI summaries) are leads to test, not evidence. Checked so far: harvest timing (about 2.0 s + 0.357 s pause) and "never to a busier patch" hold; "always leaves if any patch is empty" and "nearest by footprint-edge distance" do not.

## Noticed, not fixed

- `REROUTE_THRESHOLD_LOOPS` and its config property are no longer read by any reroute code.
- `singleWorker_torchesAIE_perLoopTrace` has a stale header comment (123-loop cycle) and no assertion.
- `DockRetargetTest.recordTrips` has an unused local map `previous`.
- `.wrap-log.jsonl` has been modified and uncommitted since before the session.

## References

- `docs/sc2-physics-constants.md` — §0 (rules, hard gates, recording SC2 baselines), §15b VERIFIED
- `quarkmind-sc2/src/main/java/io/quarkmind/sc2/emulated/WorkerSimulation.java` — arrival/retarget logic in `stepOneMineralLoop`, `returnToPatchOrReassign`
- `quarkmind-sc2/src/test/java/io/quarkmind/sc2/emulated/DockRetargetTest.java`
- `quarkmind-sc2/src/test/java/io/quarkmind/sc2/real/` — recorders: `HarvestGatherOrderTraceProfilerTest`, `GroupHarvestGatherOrderTraceProfilerTest`, `SustainedMiningOrderTraceProfilerTest`, `HarvestInterruptProfilerTest`
- `quarkmind-sc2/src/test/resources/profiler/` — `gate1-*`, `group-*`, `side-*`, `sustained-order-16w`, `repeat-8w-p0-*`, `pick-*`, `interrupt-*`
- Run a recorder (about 30 s): `mvn test -q -o -Psc2 -pl quarkmind-sc2 -Dtest=<class> -Dstarcraft.sc2.executable-path=$HOME/.quarkmind/sc2-96883/Versions/Base96883/SC2.app/Contents/MacOS/SC2`. The start base varies between launches; check `thPosition`.
