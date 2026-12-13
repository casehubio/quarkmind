# Handoff — quarkmind

Issue #840, branch `issue-840-initial-assignment-distribution`. Open, WIP. Do not close #840, merge, or run work-end.

## Last session (2026-12-12)

Set out to implement three SC2-verified changes in the EM worker simulation. Two landed (30-loop secondary reroute removed; `homePatch` removed as WIP). The work then turned to finding what SC2 actually does when a worker arrives at an occupied dock, because the EM's reroute gate and pick turned out not to be SC2's and nothing verified exists to replace them. No rule was invented; everything recorded is from real SC2 stepped loop by loop with unit order targets.

**Read first:** `docs/sc2-physics-constants.md` §0 "Auto-mining contention — what SC2 does and what the EM does" (one-page summary of both), then §15b "VERIFIED — patch retargeting mechanism" (the evidence).

## Measurement session (2026-12-12, second session) — one-occupant stay-or-leave rule

SC2 measurement only, existing recordings, no emulator change, no SC2 run. Evidence and every exception are in physics doc §15b "Stay vs leave with exactly one worker at the dock — rule from loops remaining".

**The rule as far as the recordings determine it:** an arrival that finds exactly one worker at the dock stays if that worker has 24 or fewer loops left on its harvest (173 of 173). With 25 or more left it leaves if an acceptable patch exists (220 of 223) and stays if none does (19 of 20); the patch it moves to is acceptable in 220 of 221 leaves. Acceptable = no retargeted worker already walking to it, and its dock is empty or holds one worker with 24 or fewer loops left.

Read with the controlled runs in the next section, which changed three things said here: an occupant that queued once gets no extra loop; the three stays at 25 are the undetermined doubly-queued case; the stay branch now has bottom-base evidence.

**Not a rule to implement yet — 412 of 416, four exceptions:**

- Three stays at exactly 25 loops left with an acceptable patch available (`sustained-order-16w` loops 3466, 3927, 3973). In all three the occupant had queued first. Giving a queued occupant one extra loop explains all three and breaks nothing else, but it is fitted to those three. The one leave at 25 (`gate1-16w-p0` loop 253) has an occupant that arrived at an idle patch.
- One leave to a patch with a worker waiting (`sustained-order-16w` loop 3640); that patch's harvester finishes on the very loop the order changes. Not explained.

**Also found:**

- Arrival = first loop within 0.375u of the 2×1 footprint (rounded corners). With that, the retarget shows on the next loop in 374 of 374. The square-cornered 1.375 × 0.875 rectangle with a 0.02u tolerance used before puts 39 corner approaches 2–4 loops early.
- An arrival during the previous harvester's 8-loop pause stays (97 of 97); a pausing worker is not an occupant.
- Every stay is top-base. Bottom-base recordings hold only leaves (82 of 82), so the stay branch has no bottom-base evidence.
- With two or more at the dock the arrival leaves in 140 of 142 (corrected arrival definition), and 12 of those leaves go to a patch that is not acceptable by the definition above — leaving a longer queue uses weaker conditions.
- Number that did not reproduce: §15b old table, row "0–4 loops, no less-busy patch" was 13 / 2; the recount is 3 / 2 (annotated in place). Both headline counts (153 of 157, 188 of 208) reproduce.

## SC2 controlled arrival runs (2026-12-12 and 12-13, third to seventh pass)

Recorder `DockArrivalTimingProfilerTest` (test code only); recordings `profiler/timed-*`, `arrive-unq-p0`, `fill-*`, `fill6-*`, `clean-*`, `ctl-*`, `rot-p0-*`, `wait-p0-*`, `four-p3-*`, `cal-p3-*`, `aband-chain-*`, `x25-*`, `p3rot-q25-*`. Details in §15b "Timed-arrival runs" and "Pre-occupied runs". All with exactly one worker at the dock.

- 24 or fewer loops left: stays. 26 or more: leaves (to an acceptable patch; stays if there is none). Both bases, every controlled run.
- Exactly 25: leaves behind an occupant that arrived at an idle patch (3 controlled + 1 old) and behind one that queued behind such a worker (2).
- **Exactly 25 behind an occupant that queued behind a queued worker is undetermined**: 12 stays and 10 leaves in controlled runs (p0 7 and 6, p3 5 and 4; mixed at both bases), plus the 3 old stays in `sustained-order-16w` (which are this same situation: a three-worker rotation). In `wait-p0-w84-24686` (stay) and `wait-p0-w84-2644` (leave) the arriving probe's rows are identical for its last 42 loops and the occupant's for 29. What was recorded per loop does not contain the deciding variable.
- At 24 or fewer the arrival still leaves when its own patch has 3 workers counting itself and some patch has none: 6 leaves, to that patch even when farthest. **4 against 1 stays** (3 runs on p3), so it is not a difference of 3.
- A worker on its first walk to a patch does not count for it (3 runs); one that has mined it and is carrying or walking back does.
- "None" means no worker tied to the patch now: a patch mined once and then left counts (`aband-chain-*`, 2 clean leaves to it plus 1 consistent).
- Sixth pass on the 25 case (`x25-*`, every per-unit API field recorded each loop): controlled total 7 stays, 6 leaves; no field, position, step, loop parity or tag order separates them. In every controlled p0 run A is walking past the p0 dock (just retargeted to p3) when T arrives; the old rotation stays have nobody passing.
- Seventh pass (`p3rot-q25-a..j`, ten launches of the same case on p3, where nobody passes the dock): 5 stays, 4 leaves, 1 stay with no acceptable patch. So the passing probe is not the cause. Also checked and not sorting the 22 runs: the arriving probe's approach and facing, how soon A arrives after T, the state of the nearest and of every other patch, spawn-slot order of the four probes.
- Two raw-row details for the emulator later: a staying probe turns to face the patch centre on the loop after arrival; a leaving probe is already moving on that loop in 12 of 13, and in `p3rot-q25-f` it faces the patch first and stands still for two more loops. A patch whose own worker reaches its dock on the decision loop was chosen once (`rot-p0-q25c`) and not chosen once (`x25-b`).
- The recordings do not hold SC2's own unit order (the client library returns units as an unordered set), and tags were always in the same role order.
- A probe pulled off with MOVE changes later decisions. Single-trial runs issue no MOVE; use `-Dtrace.trials=1`.
- Arrival timing is exact for patches 0 and 3 (walk-time tables per spawn position in the recorder). File names with `q<NN>` carry the real loops-left; older names do not. `cal-p3-*` are calibration only.

## Immediate next step — needs a decision

The one-occupant rule is measured except for one case: exactly 25 loops left behind an occupant that queued behind a queued worker (12 stays, 10 leaves, nothing recorded separates them). Everything else: 24 or fewer stays unless 3 on its own patch and some patch has none; 26 or more leaves to an acceptable patch, stays if none; 25 leaves behind an occupant that arrived at an idle patch or queued once (5 of 5).

1. Recommended — find out what kind of thing decides the 25 case (needs approval, about 10 launches, recorder change only): give roles by spawn slot instead of by tag, so that on a given base all eleven probes' rows repeat exactly from launch to launch, and record SC2's unit list order from the raw response. Same outcome on every launch of a base → it is decided by the other probes' positions and timing; move one probe at a time to find which. Mixed with identical rows → SC2's unit order (then recorded) or its random number stream; a fixed `random_seed` in the create-game request separates those (needs an option on `QuarkusSC2Transport.createGame`, not emulator code but not test code either).
2. Optional with 1: five more launches of `-Dtrace.mode=chain` at 25 on p3, because "25 leaves behind an occupant that queued once" rests on 5 runs.
3. Or stop measuring this case. The emulator's behaviour for it would then be a choice, not a measurement, and is not made yet.

Run a recorder: `mvn test -q -o -Psc2 -pl quarkmind-sc2 -Dtest=DockArrivalTimingProfilerTest -Dtrace.mode=unq|chain|chain2 -Dtrace.name=<stem> -Dtrace.rems=<loops left> -Dtrace.trials=1 -Dtrace.patch=<0|3> -Dtrace.fill=<0-7> -Dtrace.walkers=<n> [-Dtrace.walkat=75 with chain2] -Dstarcraft.sc2.executable-path=...`

The seventh-pass launches were `-Dtrace.mode=chain2 -Dtrace.patch=3 -Dtrace.rems=25 -Dtrace.fill=7 -Dtrace.walkers=1 -Dtrace.walkat=75 -Dtrace.trials=1`. `-Dtrace.links=N` (time T against a later harvest of the rotation) and `-Dtrace.aleave=true` (A is sent to the farthest patch after delivering) are in the recorder and have not been used in any recording.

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
- `DockArrivalTimingProfilerTest`: `TRAVEL_P0` has no row for the top-base spawn slot (127.25, 159.88), so a probe from that slot is timed with the default 35 loops; each loop's probe rows are written in hash order, not SC2's order.

## References

- `docs/sc2-physics-constants.md` — §0 (rules, hard gates, recording SC2 baselines), §15b VERIFIED
- `quarkmind-sc2/src/main/java/io/quarkmind/sc2/emulated/WorkerSimulation.java` — arrival/retarget logic in `stepOneMineralLoop`, `returnToPatchOrReassign`
- `quarkmind-sc2/src/test/java/io/quarkmind/sc2/emulated/DockRetargetTest.java`
- `quarkmind-sc2/src/test/java/io/quarkmind/sc2/real/` — recorders: `HarvestGatherOrderTraceProfilerTest`, `GroupHarvestGatherOrderTraceProfilerTest`, `SustainedMiningOrderTraceProfilerTest`, `HarvestInterruptProfilerTest`
- `quarkmind-sc2/src/test/resources/profiler/` — `gate1-*`, `group-*`, `side-*`, `sustained-order-16w`, `repeat-8w-p0-*`, `pick-*`, `interrupt-*`
- Run a recorder (about 30 s): `mvn test -q -o -Psc2 -pl quarkmind-sc2 -Dtest=<class> -Dstarcraft.sc2.executable-path=$HOME/.quarkmind/sc2-96883/Versions/Base96883/SC2.app/Contents/MacOS/SC2`. The start base varies between launches; check `thPosition`.
