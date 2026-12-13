# Handoff — quarkmind

Issue #840, branch `issue-840-initial-assignment-distribution`. Open, WIP. Do not close #840, merge, or run work-end.

## Last session (2026-12-12)

Set out to implement three SC2-verified changes in the EM worker simulation. Two landed (30-loop secondary reroute removed; `homePatch` removed as WIP). The work then turned to finding what SC2 actually does when a worker arrives at an occupied dock, because the EM's reroute gate and pick turned out not to be SC2's and nothing verified exists to replace them. No rule was invented; everything recorded is from real SC2 stepped loop by loop with unit order targets.

**Read first:** `docs/sc2-physics-constants.md` §0 "Auto-mining contention — what SC2 does and what the EM does" (one-page summary of both), then §15b "VERIFIED — patch retargeting mechanism" (the evidence).

## Measurement session (2026-12-12, second session) — one-occupant stay-or-leave rule

SC2 measurement only, existing recordings, no emulator change, no SC2 run. Evidence and every exception are in physics doc §15b "Stay vs leave with exactly one worker at the dock — rule from loops remaining".

**The rule as far as the recordings determine it:** an arrival that finds exactly one worker at the dock stays if that worker has 24 or fewer loops left on its harvest (173 of 173). With 25 or more left it leaves if an acceptable patch exists (220 of 223) and stays if none does (19 of 20); the patch it moves to is acceptable in 220 of 221 leaves. Acceptable = no retargeted worker already walking to it, and its dock is empty or holds one worker with 24 or fewer loops left.

Read with the controlled runs in the next section, which changed three things said here: an occupant that queued gets no extra loop; exactly 25 is its own case that goes either way (so "25 or more" above reads "26 or more": 219 of 219 leave with an acceptable patch); the stay branch now has bottom-base evidence.

**412 of 416 in these recordings; the four that do not fit:**

- Three stays at exactly 25 loops left with an acceptable patch available (`sustained-order-16w` loops 3466, 3927, 3973). These are ordinary outcomes of the exactly-25 case (next section, eighth pass), like the one leave at 25 (`gate1-16w-p0` loop 253). SC2's unit list was not recorded in them, so they cannot be checked against the list-order rule.
- One leave to a patch with a worker waiting (`sustained-order-16w` loop 3640); that patch's harvester finishes on the very loop the order changes. Not explained.

**Also found:**

- Arrival = first loop within 0.375u of the 2×1 footprint (rounded corners). With that, the retarget shows on the next loop in 374 of 374. The square-cornered 1.375 × 0.875 rectangle with a 0.02u tolerance used before puts 39 corner approaches 2–4 loops early.
- An arrival during the previous harvester's 8-loop pause stays (97 of 97); a pausing worker is not an occupant.
- Every stay is top-base. Bottom-base recordings hold only leaves (82 of 82), so the stay branch has no bottom-base evidence.
- With two or more at the dock the arrival leaves in 140 of 142 (corrected arrival definition), and 12 of those leaves go to a patch that is not acceptable by the definition above — leaving a longer queue uses weaker conditions.
- Number that did not reproduce: §15b old table, row "0–4 loops, no less-busy patch" was 13 / 2; the recount is 3 / 2 (annotated in place). Both headline counts (153 of 157, 188 of 208) reproduce.

## SC2 controlled arrival runs (2026-12-12 and 12-13, third to eighth pass)

Recorder `DockArrivalTimingProfilerTest` (test code only); recordings `profiler/timed-*`, `arrive-unq-p0`, `fill-*`, `fill6-*`, `clean-*`, `ctl-*`, `rot-p0-*`, `wait-p0-*`, `four-p3-*`, `cal-p3-*`, `aband-chain-*`, `x25-*`, `p3rot-q25-*`, `fix-p3-q25-*`, `p3chain-q25-*`. Details in §15b "Timed-arrival runs" and "Pre-occupied runs". All with exactly one worker at the dock.

**The one-occupant rule as it stands (eighth pass, 2026-12-13):**

- 24 or fewer loops left: stays (211 of 221 single-launch arrivals; the 10 leaves are the "3 on its own patch, some patch has none" runs below). 26 or more: leaves to an acceptable patch (98 of 98) and stays if there is none (7 of 7). Both bases.
- **Exactly 25 goes either way, whatever the occupant's history: 23 stays, 23 leaves** in controlled runs (occupant arrived at an idle patch 2 and 5; queued once 4 and 3; queued behind a queued worker 17 and 15), 3 and 1 in the old recordings.
- **What separates them is SC2's own unit list on the arrival loop: listed before the occupant → leaves, listed after → stays. 15 of 15** where the list was recorded (`fix-p3-q25-a..j`, `p3chain-q25-a..e`: 6 leaves, 9 stays, both bases). On the loops before and after, the same comparison sorts nothing; of 153 pairs of units on 5 loops it is the only one that separates all 15.
- SC2 reorders that list on every loop (3309 loops, never the same order twice in a recording; the mineral patches move in it too), differently on every launch, and returns the same order when asked twice on one loop (260 of 260). So it belongs to the game loop, and nothing else recorded predicts it.
- **Positions do not decide it:** with roles given by spawn slot (`-Dtrace.byslot=true`) all eleven probes' positions, carry flags and order targets are identical on every loop up to the arrival, launch after launch, and the outcomes split 3 and 3 on the top base, 2 and 2 on the bottom. Tags and facing differ between those launches and do not sort them.
- In those 15 recordings every other one-occupant arrival behaves the same whichever way it is listed: 48 stays of 48 at 24 or fewer, 7 leaves of 7 at 28 and 30.
- Reading (not measured): SC2 handles its units in a different order each loop, and an arrival handled before the occupant sees the occupant's remaining time one higher — a single fixed threshold, with 25 the value where the order inside the loop tips it.
- Not recorded with the list yet: an occupant that arrived at an idle patch; p0; 24 left with the arrival listed first; 26 left with it listed second. The 35 arrivals at exactly 25 recorded without the list (31 controlled, 4 old) cannot be checked.
- Correction to earlier passes: "25 leaves behind an occupant that arrived at an idle patch or queued once (5 of 5)" was five leaves of a mixed case. Stays at 25 behind an unqueued occupant were already in `wait-p0-w90-11295` (loop 221, at p5) and `aband-chain-q20b` (loop 255, at p0); earlier counts read only T's first arrival in each controlled recording. The exactly-25 and the 24-or-fewer / 26-or-more totals above are from every arrival in every controlled recording.

**Also established in the controlled runs (third to seventh pass; all still stand, the 25 counts are the ones before the eighth pass):**

- Exactly 25 behind an occupant that queued behind a queued worker, fifth to seventh pass: 12 stays and 10 leaves with roles by tag (p0 7 and 6, p3 5 and 4; mixed at both bases), plus the 3 old stays in `sustained-order-16w` (the same situation: a three-worker rotation). In `wait-p0-w84-24686` (stay) and `wait-p0-w84-2644` (leave) the arriving probe's rows are identical for its last 42 loops and the occupant's for 29.
- At 24 or fewer the arrival still leaves when its own patch has 3 workers counting itself and some patch has none: 6 leaves, to that patch even when farthest. **4 against 1 stays** (3 runs on p3), so it is not a difference of 3.
- A worker on its first walk to a patch does not count for it (3 runs); one that has mined it and is carrying or walking back does.
- "None" means no worker tied to the patch now: a patch mined once and then left counts (`aband-chain-*`, 2 clean leaves to it plus 1 consistent).
- Sixth pass on the 25 case (`x25-*`, every per-unit API field recorded each loop): controlled total 7 stays, 6 leaves; no field, position, step, loop parity or tag order separates them. In every controlled p0 run A is walking past the p0 dock (just retargeted to p3) when T arrives; the old rotation stays have nobody passing.
- Seventh pass (`p3rot-q25-a..j`, ten launches of the same case on p3, where nobody passes the dock): 5 stays, 4 leaves, 1 stay with no acceptable patch. So the passing probe is not the cause. Also checked and not sorting the 22 runs: the arriving probe's approach and facing, how soon A arrives after T, the state of the nearest and of every other patch, spawn-slot order of the four probes.
- Two raw-row details for the emulator later: a staying probe turns to face the patch centre on the loop after arrival; a leaving probe is already moving on that loop in 12 of 13, and in `p3rot-q25-f` it faces the patch first and stands still for two more loops. A patch whose own worker reaches its dock on the decision loop was chosen once (`rot-p0-q25c`) and not chosen once (`x25-b`).
- Recordings before `fix-p3-q25-*` do not hold SC2's own unit order (the client library returns units as an unordered set), and in them tags were always in the same role order.
- A probe pulled off with MOVE changes later decisions. Single-trial runs issue no MOVE; use `-Dtrace.trials=1`.
- Arrival timing is exact for patches 0 and 3 (walk-time tables per spawn position in the recorder). File names with `q<NN>` carry the real loops-left; older names do not. `cal-p3-*` are calibration only.

## Immediate next step — needs a decision

The one-occupant rule: 24 or fewer stays (unless 3 on its own patch and some patch has none); 26 or more leaves to an acceptable patch, stays if none; exactly 25 follows SC2's unit list order on the arrival loop (15 of 15 where recorded) and is otherwise unpredictable, an even split.

1. Recommended — record the cases the list-order rule has not been checked on (needs approval; about 17 launches, about 15 minutes, no code change): (a) an occupant that arrived at an idle patch, `-Dtrace.mode=unq -Dtrace.patch=3 -Dtrace.rems=25 -Dtrace.fill=7`, about 5 launches; (b) the eighth-pass command with `-Dtrace.rems=24` and with `26`, about 4 launches each, to catch 24 with the arrival listed first and 26 with it listed second; (c) the eighth-pass command with `-Dtrace.patch=0`, about 4 launches. The emulator's gate will be built on this rule, and these are the only corners of it not seen with the list.
2. Or go straight to the tie-break among near-equal patches (below). Reasonable if the 15 of 15 is taken as enough; the three gaps above then stay open.
3. Separate and optional: a fixed `random_seed` in the create-game request, to see whether SC2's list order and these outcomes then repeat from launch to launch. Needs an option on `QuarkusSC2Transport.createGame` (not emulator code, not test code). Only useful if repeatable SC2 baselines are wanted; it does not change the rule.

A decision the emulator change will need, not made: what the emulator does at exactly 25. SC2's outcome there depends on an order that nothing in the emulator's model predicts, so a single SC2 run cannot be matched arrival for arrival in that case (4 of the 416 one-occupant arrivals in the old recordings are at exactly 25).

Run a recorder: `mvn test -q -o -Psc2 -pl quarkmind-sc2 -Dtest=DockArrivalTimingProfilerTest -Dtrace.mode=unq|chain|chain2 -Dtrace.name=<stem> -Dtrace.rems=<loops left> -Dtrace.trials=1 -Dtrace.patch=<0|3> -Dtrace.fill=<0-7> -Dtrace.walkers=<n> [-Dtrace.walkat=75 with chain2] [-Dtrace.byslot=true] -Dstarcraft.sc2.executable-path=...`

The seventh-pass launches were `-Dtrace.mode=chain2 -Dtrace.patch=3 -Dtrace.rems=25 -Dtrace.fill=7 -Dtrace.walkers=1 -Dtrace.walkat=75 -Dtrace.trials=1`; the eighth-pass fixed-layout launches add `-Dtrace.byslot=true` (roles by spawn slot, so every probe starts from the same slot on every launch of a base). Every recording made since then holds SC2's unit list order per loop: `patchObservations[].rawOrder` (tags of the probes and this base's patches in the order of the raw response), `rawOrderSameOnSecondRequest` on the first 20 loops after the command loop, and `bySlot` / `slotOrder` at the top level. `-Dtrace.links=N` (time T against a later harvest of the rotation) and `-Dtrace.aleave=true` (A is sent to the farthest patch after delivering) are in the recorder and have not been used in any recording.

Analysis scripts were in the session scratchpad and are not kept; the definitions needed to rebuild them are the bullet list at the top of the §15b subsection.

Then: the tie-break among near-equal patches (dense sweep of dock positions on p2, p4, p7 at both bases with `-Dtrace.spawnDx/-Dtrace.spawnDy`; lead, not verified: straight-line distance to patch centre rounded down, ties to lower patch tag — only misses are from p2). Then arrivals at a dock holding 2 or more (2 stays of 142 with the corrected arrival definition; 12 leaves to a patch that is not acceptable).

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
- `DockArrivalTimingProfilerTest`: `TRAVEL_P0` has no row for the top-base spawn slot (127.25, 159.88), so a probe from that slot is timed with the default 35 loops; each loop's probe rows are written in hash order, not SC2's order (SC2's order is in `rawOrder`); `fix-p3-q25-a` and `-b` were recorded before `rawOrderSameOnSecondRequest` was added and do not have it.
- The `intellij-first` hook blocks `sed` and Python edits of `.md` and scratchpad files as if they were source files; `ide_diagnostics` timed out once (compiled with `mvn test-compile` instead).

## References

- `docs/sc2-physics-constants.md` — §0 (rules, hard gates, recording SC2 baselines), §15b VERIFIED
- `quarkmind-sc2/src/main/java/io/quarkmind/sc2/emulated/WorkerSimulation.java` — arrival/retarget logic in `stepOneMineralLoop`, `returnToPatchOrReassign`
- `quarkmind-sc2/src/test/java/io/quarkmind/sc2/emulated/DockRetargetTest.java`
- `quarkmind-sc2/src/test/java/io/quarkmind/sc2/real/` — recorders: `HarvestGatherOrderTraceProfilerTest`, `GroupHarvestGatherOrderTraceProfilerTest`, `SustainedMiningOrderTraceProfilerTest`, `HarvestInterruptProfilerTest`
- `quarkmind-sc2/src/test/resources/profiler/` — `gate1-*`, `group-*`, `side-*`, `sustained-order-16w`, `repeat-8w-p0-*`, `pick-*`, `interrupt-*`
- Run a recorder (about 30 s): `mvn test -q -o -Psc2 -pl quarkmind-sc2 -Dtest=<class> -Dstarcraft.sc2.executable-path=$HOME/.quarkmind/sc2-96883/Versions/Base96883/SC2.app/Contents/MacOS/SC2`. The start base varies between launches; check `thPosition`.
