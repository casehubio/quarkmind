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

## SC2 controlled arrival runs (2026-12-12 and 12-13, third to ninth pass)

Recorder `DockArrivalTimingProfilerTest` (test code only); recordings `profiler/timed-*`, `arrive-unq-p0`, `fill-*`, `fill6-*`, `clean-*`, `ctl-*`, `rot-p0-*`, `wait-p0-*`, `four-p3-*`, `cal-p3-*`, `aband-chain-*`, `x25-*`, `p3rot-q25-*`, `fix-p3-q25-*`, `p3chain-q25-*`, `fixunq-p3-q25-*`, `fix-p3-q24-*`, `fix-p3-q26-*`, `fix-p0-q25-*`. Details in §15b "Timed-arrival runs" and "Pre-occupied runs". All with exactly one worker at the dock.

**The one-occupant rule, measured (eighth and ninth pass, 2026-12-13):**

- **The arrival leaves when the loops left on the occupant's harvest, plus one if SC2 lists the arrival before the occupant in its unit list on the arrival loop, come to 26 or more** (and an acceptable patch exists; otherwise it stays). So 24 or fewer always stays, 26 or more always leaves, 25 follows the list.
- With the list recorded (32 recordings, every one-occupant arrival in them): **151 of 151.** 23 or fewer: 91 stays of 91. 24: 7 stays of 7, 4 of them listed first. 25: 24 of 24 by list order (11 leaves listed before, 13 stays listed after; p3 and p0, occupant queued or not, both bases). 26: 4 leaves of 4, 3 of them listed second. 27 or more: 25 leaves of 25.
- Without the list (every controlled recording, one launch per arrival): 24 or fewer stays in 261 of 271 (the 10 leaves are the "3 on its own patch, some patch has none" runs below); 26 or more leaves to an acceptable patch in 120 of 120 and stays in 7 of 7 when there is none.
- Exactly 25 goes either way whatever the occupant's history: 27 stays, 28 leaves in controlled runs (occupant arrived at an idle patch 4 and 8; queued once 4 and 3; queued behind a queued worker 19 and 17), 3 and 1 in the old recordings. 35 of these 59 were recorded without the list and cannot be checked against it.
- **Positions do not decide the 25 case:** with roles given by spawn slot (`-Dtrace.byslot=true`) all eleven probes' positions, carry flags and order targets are identical on every loop up to the arrival, launch after launch, and the outcomes split (p3: 3 and 3 top, 2 and 2 bottom; p0: 1 and 1 on each base). Which of the two has the lower tag, and facing, differ between those launches and do not sort them.
- The list: SC2 reorders it on every loop (never the same order twice in a recording; the mineral patches move in it too) and returns the same order when asked twice on one loop (260 of 260), so it belongs to the game loop. It is not a function of the loop number (no offset from −8 to +8 makes two launches agree) and it is not a result of the decision (leaves at 26 or more are listed after the occupant as often as before, 15 and 14). SC2 gave the unit indexes to the spawn slots differently in all 27 fixed-layout launches, so whether the order would repeat if the tags did is not known.
- Reading (inferred, not observable through the API): SC2 handles its units in that order within a loop, and an arrival handled before the occupant sees the occupant's remaining time one higher. All four corners agree with it (24 and 25 listed first, 25 and 26 listed second).
- Correction to earlier passes: "25 leaves behind an occupant that arrived at an idle patch or queued once (5 of 5)" was five leaves of a mixed case. Stays at 25 behind an unqueued occupant were already in `wait-p0-w90-11295` (loop 221, at p5) and `aband-chain-q20b` (loop 255, at p0); earlier counts read only T's first arrival in each controlled recording. All totals above are from every arrival in every controlled recording.
- Still unexplained, and not about this threshold: the one leave with no acceptable patch (`sustained-order-16w` loop 3640).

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

## SC2 target pick — which patch a leaving worker goes to (2026-12-13, tenth pass)

Recorder `DockPickSweepProfilerTest` (test code only): many arrivals per launch, one test probe each, every other patch unused. Recordings `profiler/sweep-pilot`, `sweep-c{0..4}-{top,bot}`. Full evidence, counts and exceptions: §15b "Target pick".

**Measured, 829 of 829 sweep arrivals** (407 top, 422 bottom, all eight origin patches):

1. Empty docks before a dock with one nearly finished worker, whatever the distance.
2. Then the lowest whole-number part of the straight-line distance from the worker's position on the arrival loop to the patch centre. Not the footprint edge, not centre to centre.
3. In the same whole number, a patch whose straight line is not blocked by another patch before one whose line is.
4. Then a fixed order of the patches, different at the two bases. Top: p1, p2, p6, p7, p5, p4, p3, with p0 somewhere before p4. Bottom: p3 and p5 before p4, p4 before p2 and p7, p2 before p6, p6 and p7 before p1, p3 before p0. Read off the recordings, not predicted. It is neither SC2's unit list order nor the unit tags.

**Old and controlled recordings:** 433 of 434 leaves where these steps give an answer. The one miss is `fix-p0-q25-b` loop 220 (the chosen patch has a harvester on its last loop and a second worker waiting; not explained).

What this pass left open (how a blocked patch is ranked, what produces the fixed order) is answered in the next section. The "+3.8" leave quoted here before was not about blocked lines: that patch had been mined recently.

SC2's own path distance was asked for all positions (`PathingDistanceProfilerTest`, `profiler/pathdist-top`, top base only) and does not explain the picks (70 misses of 407 at best). That test calls the transport's private `sendSync` by reflection; `QuarkusSC2Transport` is unchanged.

## SC2 target pick, continued — blocked patches, recent mining, tie order (2026-12-13, eleventh pass)

Evidence: §15b "Target pick, continued". Recordings `profiler/sweep-rank-*`, `sweep-map-p3-p4-top`, `sweep-mix*-p3-p4-top`, `sweep-pylon*-p3-p4-top`. Test code only; no emulator or transport change.

- **Clear patches: the rule stands.** 1,235 of 1,235 comparisons in the ranking runs.
- **New step, after "empty dock first" and before distance:** a patch mined in the last 151–189 loops ranks below one that was not, whatever the distance (144 of 144). In steady mining every patch is recently mined, so it matters while workers spread out. It explains three former exceptions, the 22 set-aside sweep arrivals and why the old "3 against none" leaves go to the empty patch.
- **Tie order:** a scan of the map, rows two cells high by map y, then x. All eleven newly seen pairs agree, three of them independent tests. One map only.
- **Blocked patches have no rule that positions can give.** A blocked patch counts as at least one whole number more than its straight distance, and the amount changes inside SC2 during a game: 78 arrivals at one identical position switch between p4 and p2. The switch follows the removal of a building (13 of 24 removals, 7 of 130 other steps, p = 4e-8). Reading, inferred: SC2 ranks by path length through its own map of walkable space and rebuilds that map when footprints change. No formula tried fits (best 33 failures of 1,158).
- Still unexplained: `fix-p0-q25-b` loop 220; switches that happen with no building of ours involved (one at loop 699–939 in four of four games).

## Immediate next step — on the user's "go"

The one-occupant threshold and the target pick are measured as far as SC2 lets them be. Nothing further is planned for them.

1. Next: the arrivals at a dock holding 2 or more (2 stays of 142; 12 leaves to a patch that is not acceptable). Start with the existing recordings, no SC2 run. The recent-mining step has not been applied to them yet.
2. Then the emulator change, after two decisions (below): the exactly-25 case, and blocked patches.
3. Optional, small: the exact length of the recent-mining memory (`-Dpick.holdoffset` stepped so the nearest patch was mined 150 to 190 loops earlier, one launch per base), and one ranking launch per base on another map for the tie order.
4. Optional, separate: a fixed `random_seed` in the create-game request, to see whether SC2's list order and the 25 outcomes then repeat from launch to launch. Needs an option on `QuarkusSC2Transport.createGame` (not emulator code, not test code; needs approval). Only useful if repeatable SC2 baselines are wanted; it does not change the rule.
5. Optional, small: two probes reaching an empty dock on the same loop with the list recorded, to see whether the one listed first is the one that stays. It would turn the "handled in list order" reading from an inference into an observation.

Decision 1 for the emulator change, not made: what the emulator does with a blocked patch. SC2's number for it is not reproducible from outside, so every choice is an approximation and needs explicit approval under the standing rules. Measured on the 714 picks in the ranking recordings that involve a blocked patch (a far higher share than in real mining, where 55 of 567 leaves do):

| A blocked patch counts as | Wrong picks of 714 | Basis |
|---|---|---|
| Walk distance round the patches, nothing added | 133 | Geometry, but below SC2's measured minimum |
| One whole number more than its straight distance (recommended) | 100 | The measured minimum; not tuned |
| Two whole numbers more | 55 | Chosen because it fits best: tuning |
| Walk distance plus 2.1 | 47 | Fitted constant |
| After every clear patch | 123 | Contradicted by the recordings |

Decision 2, not made: what the emulator does at exactly 25. SC2's outcome there follows an order that cannot be predicted from positions or timing, so one SC2 run cannot be matched arrival for arrival in that case (4 of the 416 one-occupant arrivals in the old recordings are at exactly 25). If the "handled in list order" reading is right, the implementation that follows from the measurement is to compare the occupant's remaining loops at the moment the arriving worker is stepped, so that the emulator's own update order settles 25 with no special case and no constant. Whether that order is fixed or reshuffled each loop, as SC2's list is, is the open choice.

Run a recorder: `mvn test -q -o -Psc2 -pl quarkmind-sc2 -Dtest=DockArrivalTimingProfilerTest -Dtrace.mode=unq|chain|chain2 -Dtrace.name=<stem> -Dtrace.rems=<loops left> -Dtrace.trials=1 -Dtrace.patch=<0|3> -Dtrace.fill=<0-7> -Dtrace.walkers=<n> [-Dtrace.walkat=75 with chain2] [-Dtrace.byslot=true] -Dstarcraft.sc2.executable-path=...`

The seventh-pass launches were `-Dtrace.mode=chain2 -Dtrace.patch=3 -Dtrace.rems=25 -Dtrace.fill=7 -Dtrace.walkers=1 -Dtrace.walkat=75 -Dtrace.trials=1`; the eighth-pass fixed-layout launches add `-Dtrace.byslot=true` (roles by spawn slot, so every probe starts from the same slot on every launch of a base). Ninth pass, all with `-Dtrace.byslot=true`: `-Dtrace.mode=unq -Dtrace.patch=3 -Dtrace.rems=25 -Dtrace.fill=7`; the eighth-pass command with `-Dtrace.rems=24` or `26`; and the eighth-pass command with `-Dtrace.patch=0 -Dtrace.walkat=84`. Every one landed on the planned loops left. Every recording made since then holds SC2's unit list order per loop: `patchObservations[].rawOrder` (tags of the probes and this base's patches in the order of the raw response), `rawOrderSameOnSecondRequest` on the first 20 loops after the command loop, and `bySlot` / `slotOrder` at the top level. `-Dtrace.links=N` (time T against a later harvest of the rotation) and `-Dtrace.aleave=true` (A is sent to the farthest patch after delivering) are in the recorder and have not been used in any recording.

Analysis scripts were in the session scratchpad and are not kept; the definitions needed to rebuild them are the bullet list at the top of the §15b subsection.

Sweep recorder: `mvn test -q -o -Psc2 -pl quarkmind-sc2 -Dtest=DockPickSweepProfilerTest -Dpick.name=<stem> -Dpick.file=<lines "patchIndex x y" in the top base's frame> [-Dpick.skipbase=top|bottom] -Dstarcraft.sc2.executable-path=...`. The points files were in the session scratchpad; every point used is in the recordings. Eleventh-pass options (all described in the class comment): `-Dpick.rank=6 -Dpick.offset=8` for a full ranking per point; `-Dpick.hold=0,5 -Dpick.rank=2 -Dpick.holdoffset=-100` for one pick per point with those patches passed over as recently mined; `-Dpick.gap=260` to let recent mining expire between points; `-Dpick.pathfrom=x,y` to store SC2's path distances; `-Dpick.pylon=x,y,N`. Keep a launch under about 20,000 loops: one run stopped making arrivals at loop 21,893 and waited without end until SC2 was killed (its data was saved). Probably the origin patch was mined out; not checked.

After the 2-or-more arrivals: replace the EM gate and pick together, then dock point (radius 0.375, first loop inside), then deposit point from the actual dock position (only if a recorded SC2 return leg confirms it).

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
- `quarkmind-sc2/src/test/java/io/quarkmind/sc2/real/` — recorders: `HarvestGatherOrderTraceProfilerTest`, `GroupHarvestGatherOrderTraceProfilerTest`, `SustainedMiningOrderTraceProfilerTest`, `HarvestInterruptProfilerTest`, `DockArrivalTimingProfilerTest`, `DockPickSweepProfilerTest`, `PathingDistanceProfilerTest`
- `quarkmind-sc2/src/test/resources/profiler/` — `gate1-*`, `group-*`, `side-*`, `sustained-order-16w`, `repeat-8w-p0-*`, `pick-*`, `interrupt-*`, `sweep-*`, `pathdist-top`
- Run a recorder (about 30 s): `mvn test -q -o -Psc2 -pl quarkmind-sc2 -Dtest=<class> -Dstarcraft.sc2.executable-path=$HOME/.quarkmind/sc2-96883/Versions/Base96883/SC2.app/Contents/MacOS/SC2`. The start base varies between launches; check `thPosition`.
