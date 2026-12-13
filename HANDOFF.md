# Handoff — quarkmind

Issue #840, branch `issue-840-initial-assignment-distribution`. Open, work in progress. Do not close #840, merge, or run work-end. Last updated 2026-12-13.

**Read first:** `docs/sc2-physics-constants.md` §0 "Auto-mining contention" (the SC2 rules and what the emulator does today, about one page). The evidence is in §15b.

## Where this stands

SC2's behaviour at an occupied mineral patch is measured. The emulator does not have it yet, and four tests are red because of that.

| Question | State |
|---|---|
| When can a worker's patch change | Measured: only on arrival at an occupied dock, 374 of 374 |
| Stay or leave, one worker at the dock | Measured: 151 of 151 with SC2's unit list recorded |
| Which patch, clear line to it | Measured: 829 of 829 sweep arrivals |
| Which patch, line blocked by another patch | No rule can be had from outside SC2; the emulator needs an approximation (decision 1) |
| Stay or leave, two or more at the dock | **Open**, #848: leaves in 140 of 142, 12 of those to a patch the one-worker rule would refuse |
| Two single leaves | Open, small, #855 |
| SC2 walk distances above 1.5 workers per patch | **Not usable as targets**, #850: the recordings hold 23 and 28 to 30 probes where the emulator runs 16 and 24 |

## Next session, in this order

1. **#848** — arrivals with two or more at the dock. Existing recordings only, no SC2 run. Stays on this branch, as part of #840.
2. **Two decisions** by the project owner, below.
3. **#849** — a test that puts the recorded SC2 arrivals through the emulator's own decision code. Written first, red.
4. **#840 itself** — replace the gate and the patch choice in `WorkerSimulation.stepOneMineralLoop` together. Done when #849 and the four red tests are green.
5. **#859** — workers do not mine when the physics engine is on. `%emulated` and `%emulated-sc2` run that way, so nothing calibrated so far reaches production. Every accuracy number comes from tests with the engine off.
6. **#860** — the replay baseline measures only 130 of 236 player runs. Until it covers the rest it cannot show whether #840 made games better or worse.
7. **#861** — new workers spawn 5.62u from the Nexus centre, SC2's 2.75u. Small, and it changes the first trip of every worker.
8. **#850** — like-for-like SC2 walk baselines (needs SC2 runs, ask first). Needed before #841 and #844 mean anything.
9. Then geometry, one change at a time: **#851** dock point, **#852** deposit point. Then the re-measurements #841, #844, #845.

The rest of the queue is in `.notes/.plan`. Before any plain `mvn test`, know that one untagged test, `MiningAnimationMeasurementTest#measureMiningAnimationDuration`, starts real SC2 where it is installed. Until #864 gives it the tag, run named tests only (`-Dtest=A,B`).

### Decision 1 — how far away a blocked patch counts

SC2 changes the amount during a game, so every choice is an approximation and needs explicit approval under the standing rules. Counted on the 714 picks in the ranking recordings that involve a blocked patch. That is a far higher share than in real mining, where 55 of 567 leaves do.

| A blocked patch counts as | Wrong picks of 714 | Basis |
|---|---|---|
| **One whole number more than its straight distance (recommended)** | 100 | The measured minimum; not tuned |
| Walk distance round the patches, nothing added | 133 | Geometry, but below SC2's measured minimum |
| Two whole numbers more | 55 | Chosen because it fits best: tuning |
| Walk distance plus 2.1 | 47 | Fitted constant |
| After every clear patch | 123 | Contradicted by the recordings |

### Decision 2 — what the emulator does at exactly 25 loops remaining

SC2 decides it by the order it handles units in that loop, which cannot be predicted. Recommended: compare the occupant's remaining loops at the moment the arriving worker is stepped. `WorkerSimulation` already shuffles its workers every loop, so 25 then goes either way with no special case and no constant. The cost: one emulator run cannot be matched with one SC2 run arrival by arrival at 25 (4 of 416 one-worker arrivals in the old recordings).

## State of the branch — four tests red on purpose

WIP commit `18c2164b` (not accepted) removed `homePatch`. Do not disable or tune these.

| Test | Why it is red |
|---|---|
| `DockRetargetTest#retargetedWorker_canBeRetargetedAgainAtTheNextDock` | No emulator worker is sent on twice in one trip (9–48 workers). SC2 chains up to 6 docks |
| `WalkDistanceInstrumentationTest#walkDistance_increasesWithSaturation` | The emulator has almost stopped retargeting, so 2.0 workers per patch no longer walk further than 1.0 |
| `WalkDistanceInstrumentationTest#walkDistance_matchesSC2ProfilerAt1_5and2_0wp` | Same, 2.0 assertion |
| `WalkDistanceInstrumentationTest#perTripPatchSelection_walkDistanceIncreasesAtModerateSaturation` | Same, 3.0 against 1.0 = 1.00x |

Cause: the emulator accepts only a patch with no miner and no lock. SC2 also sends workers to occupied patches.

The last three run on made-up, evenly spaced patches, and their expectations come from the SC2 numbers that #850 will replace. If the new rules pass #849 and one of these still fails, look at its expectation first, and say so; do not tune the rules to it.

## Gates for #840

`WalkDistanceInstrumentationTest#walkDistanceProfile_torchesAIE` and `#singleWorker_torchesAIE_perLoopTrace`, with `-Pdiagnostic`. That profile runs only tagged tests, so run `DockRetargetTest` separately without it.

| Gate | Value now |
|---|---|
| 1-probe cycle (read from the output; the test asserts nothing) | 105 loops |
| 1.0 workers per patch, unchanged to four decimals, 0 reroutes | 2.9009u, `[1,1,1,1,1,1,1,1]` |
| 1.5 workers per patch | 2.9542u, 0 reroutes, `[1,1,2,1,2,2,1,2]`. Measured before SC2's rule exists in the emulator. If reroutes appear, stop and report |
| 2.0 / 3.0 / 4.5 — information only | 2.9044u, 2.9115u, 2.9116u, 4 reroutes each |

## Standing rules for this work

- Evidence only: no invented rules, compensation constants, tuning or approximations. Existing tests may encode wrong logic; SC2 recordings decide.
- A rule counts when it explains every recorded arrival, or each exception is explained on its own. "Fits most" is a lead.
- Never infer a worker's patch from position; record the order target.
- Compare one worker's per-loop trace as raw (x, y). No theories from aggregates.
- No NavMesh or pathfinding changes; no mineral patches as NavMesh obstacles (#846).
- Outside descriptions of SC2 mining are leads to test, not evidence.
- Ask before running or recording anything in real SC2.

## Recording

Commands and options: `docs/guides/test-catalog.md` "Real-SC2 recorder tests" and the class comments of `DockArrivalTimingProfilerTest` and `DockPickSweepProfilerTest`. Two traps:

- `DockPickSweepProfilerTest` waits without end once the origin patch is mined out (seen at loop 21,893; 180 loads of 5). Keep a launch under about 20,000 loops until #853 is fixed.
- A probe pulled off with MOVE changes later decisions. One trial per launch for stay-or-leave recordings.

The scripts behind the counts were in the session scratchpad and are not in the repository. #849 replaces them.

## Found during the documentation check, filed

Not part of the mining work, but #865 means the agent itself does not play properly today.

| Issue | What |
|---|---|
| #865 | The live economics plugin throws on every tick since 2026-11-04: no probes, pylons or gas are ever ordered. Only the log shows it |
| #862 | 50 of 68 unit defence entries are placeholders |
| #863 | Gas slots are not rebalanced after a worker transfer |
| #864 | An untagged SC2 test, config defaults that differ from the properties file, small recorder faults |
| #866 | Trust scoring of strategies at milestones is a no-op |

## Noticed, not filed

- The `intellij-first` hook blocks some shell commands on `.md` and scratchpad files as if they were Java source.
- `mvn -Psc2` runs print "Wrote 82 upgrades to …upgrade_mapping.py".
- `.wrap-log.jsonl` is written by the wrap tooling and shows as modified.

## References

- `quarkmind-sc2/src/main/java/io/quarkmind/sc2/emulated/WorkerSimulation.java` — `stepOneMineralLoop` (arrival and retarget), `returnToPatchOrReassign`
- `quarkmind-sc2/src/test/java/io/quarkmind/sc2/emulated/DockRetargetTest.java`
- `quarkmind-sc2/src/test/java/io/quarkmind/sc2/real/` — recorders
- `quarkmind-sc2/src/test/resources/profiler/` — recordings; the list by experiment is in §15b "Data files"
- `docs/benchmarks/sc2-patch-selection-history.md` — superseded investigation record
