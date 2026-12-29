# SC2 worker ladder — what we work on, in which order

**Start every session here.** This file is the plan: order, use cases, decisions, open questions. The rules and their evidence are in `docs/sc2-physics-constants.md` §0. Epic: #896.

**Goal.** Every worker stands where SC2 has it, on every loop, in whole 1/4096 tiles (fp), and decides as SC2 does. The economy follows from that. It is never tuned.

## Where we are (2026-12-28)

**Rung 1o (#916): SC2's path finder is in the game code since 2026-12-28.** The ten small corner rules, the guessed 395 fp and `WalkingMesh` are gone. Game and script (`profiler/path-finder.py`) steer and step alike on every loop of all 15163 recorded walks (`PathFinderTest`), so a fault is repaired once, in both, in one commit.

- **What the move brought:** of 9804 walks under one order 68 are wrong, before 171; 103 won, no exact walk lost; wrong loops 733, before 2595. On 29 of the 68, all from the right of P3 to P0 and wrong before too, more loops are wrong than before (fault "P0 side"). A step costs a tenth of the time it did (2 instead of 19 microseconds); a mesh is built once for each target, about 10 ms. New with it: a patch that is mined out is no longer in the way (not recorded), geysers and the edge of the ground count.
- **The game start (rung 2a, #924):** all 12 workers (bottom) and 11 of 12 (top) stand where SC2's do on all 500 recorded loops since #925 (2026-12-29), before 9 and 7. **That is with the emulator's seed 42.** Two workers land at P4 on one loop, and the shuffle decides which of them is sent on; with 57 of 100 seeds it is the other one than in SC2, and on both bases the workers stand right on 5094 of 6000 loops. The one left on the top base goes to the right patch another way round: rung 1p.
- **Evidence.** Only recordings without an enemy count, at any loop (see "How to work"). They were made again for #899 on both bases: 674 files in `profiler/noenemy/`, all read by the path finder's gate and by the tests of the game code.
- **Solved:** how SC2 cuts the mesh (corner by corner, in the order it made the footprints), why it never goes in by P7's left side, points near each other, steps that are too long by rounding, three of the four 1 fp corner points, in which triangle of the target the search ends (36 walks). From the same place SC2 always goes the same way.
- **Set aside, each after two or more failed ideas:** G1, K and S (one fault: which way round, 122 of the 268 wrong walks), G2c, P (it holds the last 2 walks of level 1), the last 1 fp corner point (7 walks past it).
- **Nothing small is left.** The single walks are read off: six are G1, one is P2's corner point let go of one loop early. The recording for P0's side is made (`p3-right-*`, 40 starts, both bases): SC2 goes in there from every start, so our rule is wrong at P0, and three ideas for the reason failed. It also shows where SC2 changes over in K. The old recordings with a live enemy are all replaced and out of reach (#899). Chunk P was tried once more and is set aside; its limit at P4 is now known as one line, and the same fault was found at P2. **Next:** the faults left are all set aside but one single walk ("P6 point"), each until there is new evidence. So #916 is closed, they are rung 1p (#923), and the order below goes on.
- **Every finding is a check and every failed idea is code:** `path-finder-facts.py`, `decision-facts.py`, `path-finder-ideas.py`. What holds which rule: "Settled rules and the tests that hold them", physics doc §0. What failed: "What does not work" and "Dead ends outside the path finder", same section.

**Progress.** `compare-walks.py --progress` prints these two tables and `--pin` writes them here; the gate fails when they are old. A level is reached at 0, not before.

<!-- progress: written by compare-walks.py --pin -->
| Level | Reached when no walk is wrong any more | Wrong now | State |
|---|---|---|---|
| 1 | Nexus to patch and home | 65 of 9696 walks | 65 to go |
| 2 | One worker alone, patch to patch | 8 of 224 | 8 to go |
| 3 | Sent on by SC2, up to 38 workers | 195 of 5243 | 195 to go |
| 4 | The same rules in the game code, small rules gone | 0 walks right in one and wrong in the other | **reached** |

| Fault | What is wrong | Walks | Loops | State |
|---|---|---|---|---|
| G2c | a step that is too long: cut back to 720 or halved | 44 | 44 | set aside |
| G1 | which way round a patch | 88 | 1045 | set aside |
| P | P4's corner point is let go of before the worker is there | 46 | 102 | set aside |
| S | out of P3: down round P0 or over P3, as G1 | 3 | 9 | set aside |
| 1 fp | P2's corner point on the bottom base lies 906 fp along, not 905 | 9 | 9 | set aside |
| K | P3 to P4 from the right side of P3: which way round P5, as G1 | 31 | 182 | set aside |
| P0 side | P3 to P0: goes in by P0's right side, which the rule shuts; the same rule is right at P5 and P7 | 41 | 554 | set aside |
| P2 point | P2 to P1 and P6: P2's upper left corner point is let go of early, as P's, from 670 fp on | 5 | 5 | set aside |
| P6 point | P1 to P2: the script lets go of P6's upper right corner point one loop before SC2 does; the only walk that shows it | 1 | 2 | open |
| **All** | 14895 of 15163 recorded walks are exact | **268** | **1952** | |
<!-- end of progress -->

**Decisions, rungs 2 to 4.** The levels above are about walking. These are about staying, leaving and the choice of patch, smallest scenario first. `ArrivalDecisionTest` holds the table: it fails when a number here is not the one of today. A new kind of recording gets a level of its own.

<!-- decisions: held by ArrivalDecisionTest -->
| Level | Reached when no decision differs any more | Differs now | State |
|---|---|---|---|
| S1 | Stay or leave: one worker there, 24 loops or fewer left | 21 of 2821 | 21 to go |
| S2 | Stay or leave: one worker there, exactly 25 left | 72 of 154 | 72 to go |
| S3 | Stay or leave: one worker there, 26 or more left | 182 of 5642 | 182 to go |
| S4 | Stay or leave: two or more there | 421 of 4027 | 421 to go |
| C1 | Which patch: 2 workers on the map | 0 of 168 | **reached** |
| C2 | Which patch: 3 to 5 workers | 14 of 297, 2 not known | 14 to go, 2 not known |
| C3 | Which patch: 6 to 8 workers | 43 of 416, 10 not known | 43 to go, 10 not known |
| C4 | Which patch: 9 to 12 workers | 34 of 638 | 34 to go |
| C5 | Which patch: 13 workers or more | 192 of 2355, 15 not known | 192 to go, 15 not known |
| C0 | Which patch: sweeps, one worker mines and one arrives | 266 of 2920 | 266 to go |
<!-- end of decisions -->

**How the choice of patch is counted (since 2026-12-29, #925).** Nothing is guessed. A worker sent on alone is one choice: its patch. Workers sent on together in one loop are one choice too: the patches handed out, not who gets which, because SC2 itself does that both ways from the same places. Our rules run through every order; only when each order hands out the same patches is that compared with SC2. The rest is *not known*: it does not count as right, and a level with one is not reached. Before, each worker was judged as if nobody else had been sent on, and C2 to C5 said 60, 188, 89 and 377.

**Whole starts, loop by loop:** 12 workers: 23 of 24 exact for 500 loops, both bases, with seed 42; fewer with more than half of the seeds (`GameStartTest`). 8, 16, 24 and 36 workers: recorded, not compared yet (boxes under rungs 3 and 4).

`--ways` sorts the wrong walks by way and by corner point. Until 2026-12-28 the score was counted on 3299 walks ("53 of 3299"), before that on 8978 with recordings of a live opponent; neither can be compared with this one.

- **Game code:** one worker is exact on all 8 patches of both bases in every set-up (physics doc §0, "In which set-ups the walk is exact"). Of 9804 walks under one order, recorded without an enemy, 9736 are exact; the other 68 are listed in `walk-differences-noenemy.txt`: 62 from the right of P3 (`p3-right-*`), 3 from patch to patch, `corner-s1` on both bases and one walk of `mineral-16w-bot-a`.
- **No rule for a single walk.** The path finder is one rule for all walks. A walk that is still wrong waits for the reason; it gets no rule of its own.
- **Order (decided 2026-12-24):** all walking exact first, then patch choice and economy. A pinned difference is an open gap, never an accepted result. Rung 2a (#924, workers that left one loop late) was put before #918 on 2026-12-28 and is done. Then, also decided on 2026-12-28, the choice of patch before #918: rung 3 (#903) first, because it has a fresh lead and holds most of what still differs at the game start, then rung 2 (#902), then #918 (train times, saving for a Hatchery: its effect is easier to measure once the workers go where SC2's go), then the rest of the ladder.
- **Working branches:** `issue-916-one-rule-round-corners`, cut from `main` on 2026-12-26, and `issue-924-leave-on-sc2s-loop` on top of it. Everything before them is on `main`.

Update this section at the end of every session: score before and after, next step. Replace, do not add: what was found goes to the physics doc, what is left goes under its rung.

## The ladder

Work from the top. One rung at a time. A rung is closed only when it equals SC2; anything less stays open with its exact number pinned in a test. `SettledRulesTest` fails when a closed rung has no rule in the physics doc, or an open rung has no issue.

| Rung | What | State | Issue | Test |
|---|---|---|---|---|
| 1a | Stopping line: first loop inside the outline | **Closed.** | — | `LiveWorkerCycleTest` |
| 1b | Deposit: land in one loop, first step out in the next | **Closed.** | — | `LiveWorkerCycleTest` |
| 1c | Whole cycles on P1, straight and level | **Closed.** | — | `LiveWorkerCycleTest` |
| 1d | Rounding of a single step | **Closed.** | — | `RecordedWalkReplayTest`, `VelocityBlendTest` |
| 1e | Turning round a neighbour patch | **Closed.** | — | `RecordedWalkReplayTest`, `LoneWalkTest` |
| 1f | The 12-worker start | **Closed.** | — | `GameStartTest` |
| 1g | When a worker brakes | **Closed.** | — | `BrakeDecisionTest` |
| 1h | A line exactly 0.25 tiles from a corner | **Closed.** | — | `LoneWalkTest` |
| 1i | One worker: route, braking and corner points, all 8 patches | **Closed.** | — | `RecordedWalkReplayTest`, `LoneWalkTest` |
| 1m | Move workers by one set of walking rules everywhere, also with terrain and the physics engine on | **Closed.** | — | `OneWorkerEverySetUpTest`, `GameStartTest` |
| 1j | Make the last 22 differing mineral walks exact | **Waits for fault P of 1p.** Open: `corner-s1` on both bases, 2 loops each; everything else is exact with the path finder | #898 | `RecordedWalkReplayTest` |
| 1o | Find SC2's one rule for walking round corners, to replace our ten small ones | **Closed.** | — | `RecordedWalkReplayTest`, `PathFinderTest`, `PathFinderScriptTest` |
| 1p | Find what the path finder of 1o does not explain yet | **Set aside** until there is new evidence. 268 of 15163 walks wrong; the faults: "Where we are" | #923 | `RecordedWalkReplayTest`, `PathFinderScriptTest` |
| 1n | Record the recordings with a live opponent again, without one (370 files, 165 set-ups) | **Recorded**: 674 files, checked, in the path finder's gate and in the tests of the game code. Left: `rebalance-kill1of4`, `first-delivery-timing` and the gas walks were not made again (rungs 6, 1k, 1l); `corner-pushes.txt` and the cases of `LineClearanceTest` still come from old files; nor were the economies (`calibration/`, `multi-run/`), rung 11 | #899 | `RecordingScriptsTest`, `PathFinderScriptTest` |
| 1k | Prove every mineral path: from every patch to every other, home from every side, from the spawn place | Recorded; compared under 1o. The spawn place is missing | #900 | `RecordedWalkReplayTest` |
| 1l | Make the gas walk of one worker exact, for each geyser on both bases | Not started. Recording approved | #901 | to be written |
| 2 | Decide stay or leave exactly as SC2 for two workers on one patch | Open. 696 of 12644 arrivals differ | #902 | `ArrivalDecisionTest` |
| 2a | Let a worker leave a patch on the same loop as SC2 | **Closed.** | — | `NextHarvestTest`, `GameStartTest` |
| 3 | Share out 8, 12 and 16 workers over the patches exactly as SC2 | **Next**, before 2: a choice can be compared wherever SC2 itself sends a worker on. Finished only after 2. 283 of 3874 choices of patch differ, 27 more are not known (outside the sweeps) | #925 | `ArrivalDecisionTest` |
| 4 | Match SC2 at 24 and 36 workers, where being sent on cascades | Waits for 3 | #904 | `ArrivalDecisionTest` |
| 5 | Several workers on gas: who goes in, who waits, where | Waits for 1l and 2 | #905 | to be written |
| 6 | Workers taken off or added: rebalancing as SC2 does it | Waits for 3 to 5 | #906 | to be written |
| 7 | Walk to any point on open ground exactly as SC2 | Waits for 1 | #907 | to be written |
| 8 | Walk round obstacles exactly as SC2: patches, geysers, nexus, other buildings, several in a row | Waits for 7 | #908 | to be written |
| 9 | Walk round cliffs, down ramps and through narrow places exactly as SC2 | Waits for 8 | #909 | to be written |
| 10 | The same for SCV and Drone, Command Center and Hatchery, and the MULE | Waits for 1 to 9 | #910 | to be written |
| 11 | Economies match SC2 without tuning | Waits for all above | #911 | `DualRunCalibrationTest` |
| 12 | How a live opponent changes our workers' paths | Last for workers, by decision | #912 | to be written |
| 13 | Move army units by the same walking rules as workers | After the workers, under #629 | #913 | to be written |

Along the way, no rungs: #914 (three red tests that check the old walk), #915 (233 limits in old tests).

## Use cases per open rung

Smallest first. Tick a case only when it equals SC2 and a test holds it.

**1m — #897: Move workers by one set of walking rules everywhere, also with terrain and the physics engine on** (closed 2026-12-24)

- [x] One worker, 8 patches, engine on, no terrain: every loop equals SC2 (`OneWorkerEverySetUpTest#withThePhysicsEngine`)
- [x] The same with TorchesAIE terrain, engine off (`#withTerrain`)
- [x] The same with both on, as in the real game (`#inTheWholeGame`)
- [x] `physicsHandlesMovement` and the engine's own formula for workers are gone
- [x] The 12-worker start with both on equals the run without them (`GameStartTest#theWholeGameWalksAsTheWorkerCodeAlone`)

**1j — #898: Make the last 22 differing mineral walks exact**

- [x] Way home by SC2's walking mesh, as the way out already is
- [x] When SC2 lets go of a corner point early near the nexus (`rot-p0-q25`, `like-for-like-36w-run4`)
- [x] To P6: 9 walks, mostly one loop each
- [x] Home from P3 with a clear line, SC2 goes round P0 all the same: `fill-unq-q26`, `fill-chain-d`
- [x] SC2 pushes a worker out to 1024 fp from a footprint (`ClearancePushTest`, 5230 recorded ends)
- [x] When SC2 lets go of a corner point on the way home (`like-for-like-16w-run2`)

*The 4 walks that were open here were recorded with a live enemy, so they are no evidence. Of the same starts without one `corner-s2` is exact with the path finder on both bases; `corner-s1` is wrong on 2 loops on each, past P4: fault P.*

- [ ] `walk-differences-noenemy.txt` is empty, or each line left has a written reason

**1o — #916: Find SC2's one rule for walking round corners, to replace our ten small ones**

- [x] One rule, the same on the way out and on the way home, with no constant fitted to a recording
- [x] It gives every exact walk of the game code before it, loop by loop
- [x] The small rules and the guess of 395 fp are deleted, not kept beside it

**1p — #923: Find what the path finder of 1o does not explain yet**

- [ ] It is right on walks it was not made from: patch to patch (1k), 216 of 224; from the right of P3 most are wrong
- [ ] SC2 goes in by P0's right side from all 33 starts right of P3, on each base; our rule shuts that side. These 29 walks were wrong before 1o too, and are the only ones on which more loops are wrong since

*How a chunk goes.* One point, one fault, few walks. (1) List its walks: `compare-walks.py --way P6 P4`. (2) Check our own reading of the recording first: chunks C and G3 were nothing else. (3) Take the worker that is alone, find what SC2 steers for on the wrong loop, then see whether the other walks say the same on both bases. (4) Before an idea is tried: look it up in "What does not work" (physics doc §0) and say which row it is closest to and what is different. (5) One idea, `compare-walks.py`, name every walk lost, then `compare-walks.py --pin` and `--check`; commit the list with the script. A failed one becomes a row there, and code in `path-finder-ideas.py`, in the same commit. After a change of the script `compare-walks.py --ideas` before `--pin`. (6) After two failed ideas take the next chunk.

*Open, in working order.* Only recordings without an opponent count. The walks are sorted by the corner point the script steers for on the first wrong loop, because walks with one fault share it whatever their way. How many walks each fault has stands in the table under "Where we are"; `path-finder-open.txt` names the fault of every walk.

| | Chunk | Walks | What is wrong | Start with |
|---|---|---|---|---|
| [ ] | **S** Out of P3: down round P0 or over P3, a choice of way round as G1 | P3 to P7 top 2, P3 to P6 bottom 1 | 3 walks of 3 loops, up to 125 fp | **Set aside with G1 and K**, the same fault. SC2's choice at the 4 starts of each base is held by "out of P3". Failed: rows 45 (the best idea so far for all three), 46 and 47 |
| [ ] | **P0 side** P3 to P0 | `p3-right-*`, 20 starts on each base; `like-for-like-24w-run2` 4541 | SC2 goes in by P0's right side, which our rule shuts; the same rule is right at P5 and P7 | **Set aside.** "P0's right side is open", physics doc §0. Failed: rows 48, 49 and 50. New evidence could come from the mineral lines at (102, 159.5) and (102, 48.5) |
| [ ] | **P2 point** P2 to P1 and P6 | 5 walks, one loop each, both bases | SC2 lets go of P2's upper left corner point early, 463 to 670 fp away, and keeps it from 684 fp on; the script lets go on arrival | Set aside with P: the same fault at another patch |
| [ ] | **P6 point** P1 to P2 | `production-ramp-36w-bot-a` 3983, 2 loops | The script lets go of P6's upper right corner point one loop before SC2 | Open: one walk only, not looked into |

*Set aside: needs a new idea first.* New means: not in "What does not work" (physics doc §0). Each has at least two failed ideas there.

| | Chunk | Walks | Why it stands still |
|---|---|---|---|
| [ ] | **G1**, with **P0 to P3** and most of **R**: which way round | P4, P5 and P7 to P6, P2 to P6, P0 to P3, P1 to P6; since 2026-12-28 also P6 to P4 and P5, and P7 to P4 (4 walks on the top base, SC2 goes round the other side of P2 or P7) | SC2 leaves the left way earlier than the script: from P4, P5 and P7 to P6 always at the same value of the script's measure, about -450 fp on the top base and -1150 on the bottom one (since the search ends in the right triangle of P6; before that -1100 and -1800). So a stretch all these ways share is measured wrongly: the gap between P1 and P2, or the way round between P2 and P7. Not the inside of P6 (row 5). Failed on the new mesh: rows 5, 6, 7, 37, 38, 51 and 52. **Closed to more forms of the measure (decided 2026-12-28):** about 680 forms of the measure were tried (rows 43 and 52, "Chunk K" in the log), none is right. Open it again only with new evidence or another kind of explanation; the same for K and S |
| [ ] | **K** P3 to P4 from the right side of P3 | `sweep-map-p3-p4` 18 walks, both bases; `corner-s1-top-a` 98 | The same fault as G1: SC2 goes over P5's top, though the open way below P5 is up to 1211 fp shorter by the script's measure. All four families have in common that the way SC2 avoids goes in by an inner corner of the target. SC2 changes over between -549 and -228 fp on the top base and between -2099 and -1948 on the bottom one, fp from the height of P3's centre. Failed: rows 6, 9, 36, 43 and 44 |
| [ ] | **G2c** Cut back to 720 fp or halved | to P6 from P2, P4, P5 and P7, and P6 to P1; one loop each | Both results are exact, when SC2 does which is not known. The start of the unpushed step decides it without an exception, but gives no number |
| [ ] | **P** P4's corner points, let go of early | to P0 from P4 and P7, to P1 from P4 and P5, to P3 from outside. **The last 2 walks of level 1** | SC2 lets go for the next point before smoothing, and only at P4. To P0 and P1 one straight line beside P4 parts all 437 loops, both ways and both bases (56 let go); to P3 4 loops let go. What makes the line is not known. Failed: rows 26, 27, 29, 39, 40, 53 and 54. **Set aside** until there is new evidence |
| [ ] | **1 fp**, the last one | `like-for-like-24w` 3806 | P2's corner point on the bottom base lies 906 fp along, SC2 has 905. All corner points were moved by 1 fp each way (`points` in `path-finder-facts.py`): only this one is wrong. Failed: rows 41 and 42 |

*Done:* A, B, C, D, E, D2, H, F2, G2b, D3, G2a, G3, L, M, N, O, J1, J2, Q (it was G2c), T, F, I, U (the failed ideas tried again without an opponent: row 3 half right, seven stay wrong), three of four 1 fp walks (by taking two exceptions out), the ordinary A\* once more, and the real edge of the ground. What each found and lost: table at the head of the log, physics doc §0, "How the path finder was repaired".

*In the game code since 2026-12-28*, `SC2Fixed` and whole fp only, in package `io.quarkmind.sc2.emulated`:

- [x] `BaseLayout` (footprints in the order SC2 made them, the ground round the town hall), `GroundTriangles` (the mesh), `PathFinder` (search, funnel, smoothing, and `Walk`, the four rules for following the points)
- [x] `SimulatedWorker`: aim from the path, `displacement` for step and push; the ten small rules are out
- [x] `VelocityBlend`: a step longer than 720 fp by rounding is cut back, the next starts from 720 at most, "near" before "slow"
- [x] `ClearancePush`: off one side after the other; a pushed step longer than 720 fp is halved
- [x] `RecordedWalkReplayTest`: where the worker took SC2's step it knows itself whether it braked; a push shortens a step too
- [x] `PathFinderTest` compares every aim and step with the script; `PathLayoutTest` what no recording shows; `break-rules.py` breaks the new rules
- [ ] A walk that starts or ends away from the worker's own base still goes by the NavMesh (rungs 1l, 7 to 9)

**1n — #899: Record the recordings with a live opponent again, without one**

- [x] List them in groups by recorder, with the question each one answers; drop those nobody needs: 296 of 370 files are replaced, 74 left out
- [x] Record each group again with the opponent removed (Maven profile `sc2` does it)
- [x] Count workers and check the base in each new file before using it: `profiler/check-recordings.py`, in the Maven build too (`RecordingScriptsTest`)
- [x] The tests of the game code read them: `RecordedWalkReplayTest`, `ArrivalDecisionTest`, `LiveWorkerCycleTest`, `OneWorkerEverySetUpTest`, `GameStartTest`, `LoneWalkTest`, `BrakeDecisionTest`
- [ ] The pushes (`ClearancePushTest`, from `noenemy/push-*`) and the cases of `LineClearanceTest`
- [x] Regenerate the index; compare the differences before and after: of the walks new to the path finder 47 are wrong, 46 of known kinds, one not looked into

**1k — #900: Prove every mineral path: from every patch to every other, home from every side, from the spawn place**

- [x] List all paths and mark which are on record: 56 pairs of patches on each base. All are, since 2026-12-26 (`p2p-rest-*`, `p2p-sent-*`); P3 to P0 needs no walk
- [ ] From each patch to every other one: 8 of 224 walks of a lone worker are still wrong (1p)
- [ ] Home from every side of a patch a worker can stand on
- [ ] From the place where a new worker appears (SC2 on the bottom base: 127.38, 47.34, recorded with a live enemy; to be recorded again) to each patch
- [ ] Record what is missing, one worker alone, then compare

**1l — #901: Make the gas walk of one worker exact, for each geyser on both bases**

- [ ] First of all make the recorder put the gas building ON the geyser (let a worker build it; a debug command puts it 3 tiles beside, so all gas recordings so far are useless), and name the geyser: the two are equally far away
- [ ] Record one worker alone on each of the 2 geysers, both bases, enemies removed
- [ ] Record the gas and two-base baselines again; then the two disabled gas comparisons of `DualRunCalibrationTest` come back
- [ ] Outline: the octagon of a gas building from `FootprintData.xml`, not a circle
- [ ] Where the worker goes in and comes out
- [ ] Loops inside: SC2 shows 32, we use 31.7
- [ ] Way home and drop
- [ ] Replace the disabled `oneWorkerGasRate` by a comparison with the recording

**2 — #902: Decide stay or leave exactly as SC2 for two workers on one patch**

*What SC2 does is counted on recordings without an enemy (`decision-facts.py`); what the emulator does differently is listed in `arrival-differences-noenemy.txt`, 696 arrivals, levels S1 to S4 in "Where we are":*

- [ ] 25 loops left, 72 differ: SC2 leaves when its unit list names the arriving worker first (121 of 122), we always leave. The list order is not known in advance (#857)
- [ ] 24 or fewer left, 21 differ: "3 against none", which the emulator does not have
- [ ] 26 or more left, 182 differ: not looked into. In 60 leaves with one worker at the dock no patch is acceptable by our definition, and SC2 leaves all the same; then it takes the patch with the fewest workers only 20 times (`decision-facts.py`, "nothing acceptable, one at the dock"). So the definition may be wrong there
- [ ] Two or more at the patch, 421 differ: SC2 nearly always leaves with up to 17 workers (751 of 776), but stays on 1738 of 3203 with 24 and 36. When is not known; that part belongs to rung 4
- [ ] With 22 to 39 workers the mean walk jumps by up to 2 tiles when one worker is added or taken away, before and after rung 1m, although the walks themselves changed by 0.2 at most

**2a — #924: Let a worker leave a patch on the same loop as SC2**

- [x] A worker sent on from a taken patch makes its first step on the loop after its arrival
- [x] The first miner left late because the patch was still taken when it came back: SC2 frees a patch on the loop the cargo appears, 8 loops before the miner walks, and locks nothing after it
- [x] Two faults, not one, and in every run with more than one worker at a patch, not only at the game start

**3 — #925: Share out 8, 12 and 16 workers over the patches exactly as SC2** (levels C0 and C1 were #903, done on 2026-12-29)

- [ ] **Levels C2 to C5, one at a time.** C0 and C1 are done, see below. Every wrong choice left gets a named kind, as the walks have
- [x] **Level C2 sorted, our reading (2026-12-29):** of its 60 wrong picks 11 had a blocked line only, 36 were two or more workers sent on in one loop, 13 both, none neither. The game was right with those sent on together, the test judged each alone (`TwoSentOnInOneLoopTest`, the smallest case). C2 is 14 now, a blocked line in each: 11 sent on alone, 3 groups; 2 groups are not known
- [ ] **Who comes first of several workers sent on in one loop:** not known, SC2 does it both ways from the same places (physics doc §0, "Several workers sent on in one loop"). Holds back 27 choices of C2 to C5
- [x] SC2's own rules for the choice are checks in `decision-facts.py` (2026-12-29), counted on `noenemy/sweep-*`: none has a case against it. The failed ideas are counted beside them (`IDEAS`)
- [ ] Empty dock first: 13 of 309 go against it, all with 10 or more workers. One idea failed (`IDEAS`, "memory before empty dock"). Belongs to levels C4 and C5
- [ ] Start the emulator from the first loop of `gate1-8w-p0-long`, `gate1-12w-p0` and `gather-16w-p0-long` (both bases, no enemy) and compare loop by loop. SC2's workers were created at once there, not by production; today's comparison of mean walks starts from other places
- [ ] Which patch a leaving worker takes, one leave at a time
- [ ] **Two workers that land at one patch on one loop:** which one is sent on. The emulator shuffles; in SC2 the start with 12 workers always goes the same way ((-1,3) leaves, (3,-1) stays, both bases, both launches). Every score of a start hangs on it (`GameStartTest#whoOfTwoThatLandTogetherIsSentOnHangsOnTheSeed`), so judge a change with more than one seed until it is found. Belongs with SC2's order of units (#857)
- [x] **Level C0, our reading (2026-12-29):** 1355 became 460, no new line. The test did not know what was mined between the recorded rows (`RecordedHarvests`, physics doc §0 "How often it differs from SC2")
- [x] **The line rule (2026-12-29):** a line is blocked when it goes through a footprint, that of the worker's own patch too, and comes out on open ground before the target. The emulator had neither half (`LineToPatch`, `LineToPatchTest`). C0 460 to 266, C1 5 to 0, C2 74 to 60, C3 214 to 188, C4 93 to 89, C5 435 to 377
- [ ] **25 picks that were right before the line rule and are not now.** Nothing in them speaks against the rule: they were right by a wrong rule. In 16 a blocked line decides, and how much one counts is not known: `sweep-rank-p5-bot-a` L6620 L7467 L8314, `sweep-rank-p5-top-a` L7472 L8305, `corner-s2-bot-a` and `-b` L82, `debug-create-36w-bot-a` L267, `gather-16w-p0-long-top-b` L285, `gather-36w-p0-long-bot-a` L269, `production-ramp-36w-top-a` L4643, `side-7w-p5-bot-a` and `-b` L83, `side-7w-p5-top-b` L84, `side-8w-p5-top-a` and `-b` L83. The other 9 were our reading, solved (#925): two workers are sent on in one loop, and the second sees that the best patch is given away: `cal-p3-a-bot-a` L112, `cal-p3-a-bot-b` L111, `debug-create-36w-bot-a` L85, `gate1-9w-p0-bot-a` and `-b` L85, `gather-36w-p0-long-bot-a` and `-b` L85, `side-8w-p4-top-a` and `-b` L79
- [ ] **Level C0, the 266 left:** our pick has a blocked line in every one. On the top base (204) SC2 changes how much it counts at one and the same position, so it cannot be computed from positions: set aside. **On the bottom base (62) nothing speaks against a fixed amount** (0 of 46 exact positions contradict one, top base 24 of 71): open, a lead for #925
- [x] **No acceptable patch left (2026-12-29):** the worker goes to the patch with the fewest workers, those at the dock and those sent there counted alike, then to the nearest (`NothingAcceptableLeftTest`, the smallest case; `decision-facts.py`, "nothing acceptable: ..."). The emulator counted everybody who belongs to a patch and then put an empty dock first. C4 60 to 34, C5 260 to 192, the 12-worker start exact on the bottom base. Lost, right before: `clean-24w-bot-a` L3296, `clean-24w-top-a` L2680, `production-ramp-36w-top-a` L3588, a blocked line in each
- [ ] **30 leaves go against "the fewest workers"** (`arrival-not-fewest-noenemy.txt`, 1106 for it). In 21 some patch has a miner with exactly 1 loop left; that it no longer counts is not the rule (`IDEAS`, "one loop left is gone"), SC2 does it both ways. Four are without such a miner and with every harvest known: `clean-24w-top-a` L3253, `gather-36w-p0-long-top-a` L583, `mineral-24w-top-a` L4591, `production-ramp-36w-bot-a` L6306; a second worker arrives on that loop in each
- [ ] **A strong lead, no check yet: the worker sees every other one as it stands at its own turn (2026-12-29).** SC2 takes a patch that we call not acceptable although an acceptable one is there 13 times in C4 and 62 in C5 (sent on alone), and nearly always when its miner has 25, 46 or 1 loops left; never at 45. One rule covers them, and the settled one for exactly 25 left: *in the order of SC2's unit list, a worker handled before the arriving one stands as recorded on this loop, one handled after it still as on the loop before; orders already given are seen.* Limit 25 at its turn. A miner whose cargo shows on the next loop is gone, and one that waits has not begun. Replayed on the 4125 arrivals with the list recorded (outside the sweeps 2 to 11 workers on the map, no more): exactly 25 left 122 of 122 (today 63), two or more at the dock 103 of 103 (today 97), 26 or more 533 of 534, choice of patch in C4 463 of 495 (today 446), C0 to C2 unchanged. Of the 32 left in C4 15 are leaves on which by this rule it stays (13 of them "3 against none"), 15 have a blocked line, one lies at the end of a recording, and `fix-p0-q25-top-b` L220 is open. The proof in small: `fix-p0-q25-top-a` and `-b`, loop 220, every worker at the same place with the same order, only the list differs, and SC2 decides differently. Lost, right today: `p3rot-q25-top-c` L194, `fill-chain-q26-bot-a` L199 (both: the one at the dock had only just been given its order), `wait-p0-w88-top-b` L215 (blocked line). **Then foretold on games it had not seen (2026-12-29):** 6 seeds, 24 workers, the rule unchanged. Exactly 25 left 19 of 19 (today 11), 26 or more 389 of 392 (today 364), two or more at the dock 153 of 153 (today 142), 24 or fewer 824 of 824, which patch 485 of 500 (today 429). Nothing right today is lost. Of the 15 wrong patches 10 have a blocked line, 4 lie at the very start or end of the recording, and one is open (seed 4, loop 2812: SC2 leaves at 34 left for a patch whose miner has 26 left). *What was not proven before that:* the form was corrected twice on the old recordings, which have at most 11 workers outside the sweeps. Needs a check in `decision-facts.py` first. Would solve level S2 (#902) as well
- [x] The lead for level C4 of 2026-12-28, solved by the box above: at the game start the workers that come to P4 on loops 51, 55 and 58, when all 8 patches are taken, go to P5, P7 and P2 in SC2, on both bases: near patches at which somebody mines. The emulator sends them to P3, P2 and P0 (bottom) and P2, P6 and P0 (top). It puts an empty dock before the distance (`Candidate::emptyDock`). That SC2 does so is on record for *acceptable* patches (physics doc §15b, 36 of 38, partly from old recordings with a live enemy, so to be counted again); here every patch is taken or has a worker on its way, and for those nothing is on record. To be counted on all recorded arrivals first (`ArrivalDecisionTest`). The fourth worker that differs on the top base goes to the right patch, P6, another way round: probably fault G1 of rung 1p
- [ ] Chains of two and more
- [ ] `corner-s1-top-a` and `-b` loop 98: go against "the patch with the fewest workers" (among the 30 above)
- [ ] The start with 12 workers over whole games
- [ ] Workers per patch after each cycle equal SC2 at 8, 12, 16

**4 — #904: Match SC2 at 24 and 36 workers, where being sent on cascades**

- [ ] Start the emulator with the workers, places and order of `gather-24w-p0-long` and `gather-36w-p0-long` (both bases, no enemy) on their first loop, and compare loop by loop, first difference first
- [ ] When SC2 stays at a dock with two or more workers: 1738 of 3203 arrivals, never explained
- [ ] Two launches from one start part on loop 76 (24 workers) and 61 or 69 (36): find the decision in which SC2 differs from itself
- [ ] Share of trips sent on
- [ ] Workers per patch: SC2 is uneven, for example [6,5,3,3,3,2,2] on 7 patches
- [ ] Replace the disabled `perTripPatchSelection_walkDistanceDropsAtHighSaturation`. It expects a shorter walk at 36 workers than at 24; that came from recordings since replaced

**5 — #905: Several workers on gas: who goes in, who waits, where**

- [ ] 2, 3 and 4 workers on one geyser
- [ ] Two geysers with 3 each
- [ ] Where a waiting worker stands and when it goes in
- [ ] Is there any lock at the nexus?
- [ ] Totals at tick 304: SC2 552 with 3 workers, 1044 or 1204 with 6

**6 — #906: Workers taken off or added: rebalancing as SC2 does it**

- [ ] One worker taken off a patch with 2 and with 3
- [ ] A worker taken off in the middle of a harvest (`interrupt-*`)
- [ ] A worker killed (`rebalance-kill1of4`, still with a live enemy: to be recorded again)
- [ ] Minerals to gas and back
- [ ] A new worker joining a full base
- [ ] A patch running out. The emulator lets a worker start on an empty patch: it stands there for a whole harvest and brings home 0 (`NextHarvestTest#aWorkerMinesAnEmptyPatchForAWholeHarvest`). What SC2 does is not recorded
- [ ] Workers sent to a new base, minerals and gas (#863)

**7 — #907: Walk to any point on open ground exactly as SC2**

- [ ] First #917: the NavMesh can be built for every building layout; today 37 of 236 replay runs crash there
- [ ] Straight walks in 8 directions, from rest
- [ ] A new order while walking
- [ ] Turning back
- [ ] How a walk ends when the target is a point, not a building

**8 — #908: Walk round obstacles exactly as SC2: patches, geysers, nexus, other buildings, several in a row**

- [ ] All patches in the way
- [ ] The nexus, each side
- [ ] A geyser, free and with a building
- [ ] A 3x3 and a 2x2 building
- [ ] Two obstacles in a row
- [ ] A building placed while a worker walks

**9 — #909: Walk round cliffs, down ramps and through narrow places exactly as SC2**

- [ ] Along a cliff
- [ ] From a town hall to a far patch behind a cliff: since 1m the worker walks straight over it (pinned two-base runs, Terran and Zerg)
- [ ] Down and up a ramp
- [ ] Between a building and a cliff
- [ ] Between two buildings
- [ ] To the natural base
- [ ] All of it on a second map (#760)

**10 — #910: The same for SCV and Drone, Command Center and Hatchery, and the MULE**

- [ ] One SCV on all 8 patches
- [ ] One Drone on all 8 patches
- [ ] Outline of Command Center and Hatchery
- [ ] Drone speed: our table says 2.95, the other workers have 3.94
- [ ] A MULE loop by loop: its cargo and standing time were fitted to one total. That total is 3565 against 3555 now, which proves nothing about the MULE
- [ ] New workers of each race: where they appear

**11 — #911: Economies match SC2 without tuning**

- [ ] 4 to 40 workers, all three races, minerals and gas. The figures of today: physics doc, "Current Accuracy"
- [ ] The first 40 ticks with 12 workers: 39 are equal since #925, before 30; on tick 30 the emulator is one load ahead (`DualRunCalibrationTest#mineralsInTheFirst40Ticks`). Not looked into
- [ ] With 23 and 31 workers the emulator earns 6.1% and 4.6% too much since #924 took the fitted lock away. Not to be tuned: who is sent on, and where to, rungs 2 to 4
- [ ] On made-up bases, and in tests with their own patches, the four small patches hold 750 minerals and the others 1500; in SC2 900 and 1800
- [ ] Own build times, one base: 3695 against 3590 now
- [ ] Two bases, all three races. The second town hall of today's recordings does not stand at a mineral line: record them again at the real natural base
- [ ] Exact worker counts written down for every playbook
- [ ] Every limit in these tests replaced by equality

**12 — #912: How a live opponent changes our workers' paths**

- [ ] Opponent alive, not revealed: does it come back?
- [ ] Is it revealing the map or killing that cures it?
- [ ] Does a new building of the opponent cut the mesh anew?
- [ ] Then the rule in the emulator

**13 — #913: Move army units by the same walking rules as workers**

- [ ] One Zealot alone on open ground, loop by loop
- [ ] A slow turner alone (Siege Tank)
- [ ] Round one building
- [ ] Which clearance other sizes use
- [ ] Then type by type

## How to work

**Hard gate: a recording with a live enemy is no evidence, at any loop.** Check `"opponentRemoved": true` in the file itself; a missing field counts as a live enemy. If a question is covered by such recordings only, it is undecided: ask for a new one. The full rule is the first critical gotcha in `CLAUDE.md`; repeat it in every prompt. The recordings named in the table below are those in `profiler/noenemy/`; files of the same name beside that folder had a live enemy.

**Which workers to send, and when.** A rule is read from the smallest run that shows it. Twelve workers at once are noise: they arrive together, wait on each other and are sent on, and one worker's odd loop cannot be told from another's effect.

| Step | Who is sent | When | Settles | Recordings |
|---|---|---|---|---|
| 1 | One worker, alone on the map, to one patch. Then restart SC2 and send it to the next patch, P0 to P7 | One order; it runs free for 3 or more cycles | Walking, rounding, braking, aim, stopping line, deposit: all of level 1 | `one-worker-p0..p7` |
| 2 | Two workers to one patch | The second is timed to arrive with a chosen number of loops left on the first one's harvest | Wait or leave, and for which patch | `pick-p0..p7`, `x25`, `wait-p0-*`, `timed-unq-*` |
| 3 | Three, then five workers to one patch, restart for each patch | All on one loop from one spot: they arrive a few loops apart | Who gets the dock, who is sent on, and to where | `side-3w-p1..p7`, `side-5w-p0..p7`, `gate1-5w-p0`, `group-5w-p0` |
| 4 | Seven and eight workers to one patch, restart for each patch | As step 3 | The same with every patch in use | `side-7w-p0..p7`, `side-8w-p1..p7`, `gate1-8w-p0` |
| 5 | The real start: SC2 orders all 12 itself on loop 0 | Not ours to choose | Nothing. It is the check at the end | `start-12w` |

- A rule comes from step 1 to 4. A longer or fuller run may only confirm it. If the full run disagrees, go back to the smallest step that shows the difference; do not fit the full run.
- The measure is the route: every loop at SC2's exact position. Income and delivery counts say nothing about it; economy waits until the routes are exact.
- No limit or "close to" in a test unless it has a valid reason, written on that line. Where the emulator is not equal to SC2 the test asks for equality and is `@Disabled` with SC2's value, the emulator's value and the reason. Never put the emulator's own output in as the expected value to get a green test. Not done yet for the 233 limits in `limits-left.txt`.
- Whatever is found goes into a test in the same commit: SC2's recording, the same situation in the emulator, equal output. Then a row in the table "Settled rules and the tests that hold them" (physics doc §0), which says what the test proves. A finding that only a script has seen is not settled.
- The ladder decides what is worked on. New findings go under "Found on the way" below, or get a rung and an issue of their own, and wait their turn; tests, tooling and documents are part of a rung, not work in their place. A session starts by naming its rung and ends by giving the number of exact routes before and after.
- When an idea for a rung fails, write it as a row in "Dead ends outside the path finder" in the physics doc (rungs 1o and 1p: a row in "What does not work", and code in `path-finder-ideas.py`) and go back to the smallest recording. After two failed ideas stop and say so.
- **Smallest fault first.** Sort what is wrong by the place it happens, not by where the worker goes, and begin with the fault that is smallest, shared by most walks and shown by a worker alone. Large faults often hide a second one behind them (P7's lower side was found behind the wrong way in).
- **Doubt our own reading before SC2.** Three of the first thirteen repairs of the path finder were no rule of SC2: a push taken for braking (114 walks), an old layer of the data (61), a worker that was already moving (3). Doubt the name of a chunk too: L was called a wrong point and was a wrong step. List what the wrong loops have in common, speed as well as place.
- One change at a time: one rung, one test that fails first, everything that already worked still green, commit, then the next.
- Look in `docs/sc2-recordings-index.md` first: the walk may already be on record. After recording, regenerate it.
- One trial per launch, enemies killed, both bases. SC2 remembers earlier trials within a launch.
- Before using a recording count its worker tags, and count how many *different* situations it holds. The 391 one-worker loops of the `sweep-*` files that looked like evidence for the braking rule are one situation, recorded 391 times.

**Stop and ask** when two ideas for a rung have failed, when a recording seems to be missing, or when a number in the documents does not come out again.

## Decided

| Decision | Why |
|---|---|
| Exact only: whole fp, no tolerance, no fitted constant | Every fitted number hid a wrong rule |
| Minerals and gas without an opponent first, economies next, the opponent last | One cause at a time |
| Workers steer for the centre of the patch and stop at the outline | Recorded, on every walk. A wrong stop is never cured by moving the target back to the edge |
| One set of walking rules for all units. Workers now, army when one unit has been recorded alone | Two copies drifted apart: the tests ran one, the game the other |
| Corner points come from SC2's walking mesh, each step kept only when every exact walk stays exact | Points beside and above a corner are right only where the mesh edge is level or upright |
| Recorders kill the opponent by debug command, one trial per launch, both bases | A live opponent and earlier trials change what our workers do |
| A recording with a live opponent is no evidence, at any loop (2026-12-28). `path-finder.py`, `sent-on-walks.py` and `compare-walks.py` do not read them | The opponent changes our workers' ways: at 7 of 19 places recorded twice two launches went different ways, without an opponent at none of 879 |
| The recordings with a live opponent were made again before going on with 1o (done 2026-12-28, 870 files and all economy baselines). The old files lie in `live-enemy/` and nothing reads them | A rule must not rest on them |
| `walk-differences-noenemy.txt` may only get shorter; only a new recording may add a line | It is the measure of progress |
| The emulator's own output is never the expected value | A green test must mean equal to SC2 |
| No rule for a single walk (2026-12-28; before, the ten small corner rules were frozen) | Such rules worked on what was recorded and hid the mechanism. One path finder has replaced them |
| The path finder went into the game code with faults open (2026-12-28) | It won 103 walks and lost none. What is open is wrong in the old rules too, and a fault is now repaired once for both |
| `PathFinder.java` and `path-finder.py` change in one commit | Ideas are tried in the script; `PathFinderTest` fails when the two part |
| Open chunks are worked on smallest fault first; what needs a new idea is set aside (2026-12-27) | Large ones took two or three failed ideas each. The small ones since F2 won 58 walks and lost 2 |
| `path-finder.py` is changed only with the result of `compare-walks.py` in the commit | An exact walk lost must not go unseen |
| Replaced models go to `docs/benchmarks/sc2-physics-history.md`, word for word | Nobody tries them again |

## Open questions

What SC2 does and we do not know. Each belongs to a rung and waits for it.

| Question | Rung |
|---|---|
| Why a way into the target by an inner corner is longer for SC2 than for the script, by one amount for each way (chunks G1, K and S). The last leg to the centre explains half of it, not all: row 45 | 1p |
| What lets go of P4's corner points between 1134 and 1222 fp, and only there (chunk P) | 1p |
| When SC2 cuts a pushed step back to 720 fp and when it halves it (chunk G2c) | 1p |
| Which way the mesh is cut on another map | 9 |
| Which random numbers toss the coin that orders SC2's unit list. Known: a fixed seed repeats it, and how the list changes from loop to loop (physics doc §1b, #857) | 2 |
| When a worker stays at a dock that holds two or more, with 24 and 36 workers | 4 |
| Two leaves nobody can explain (#855); how long a mined patch is remembered (#854) | 2, 3 |
| How much a blocked line counts in the choice of a patch (on the top base it changes at the same position, on the bottom base it was never seen to) | 3 |
| Whether SC2 has a lock between two gas drops; how waiting gas workers stand | 5 |
| How SC2 makes mesh edges from cliff tiles: inner corners are cut at 45 degrees (chunk T). Whether that holds between two long walls | 9 |
| How the opponent changes our workers' paths; whether revealing the map or killing cures it. 30 trial recordings, not in git: `~/.quarkmind/recordings/opponent-trials-2026-12-23/` | 12 |

Answered by the path finder and no longer asked: why SC2 never goes in by P7's left side (the middle of that triangle lies on the side), the entry into the nexus (a point like any other), first point first, only one more point round the nexus corner, 210 or 211 at P2, the limits of 395 fp and of 977 to 1040 fp (table in physics doc §0, "One path finder in place of the small rules").

What failed already: for rungs 1o and 1p the table "What does not work" in physics doc §0, for everything else "Dead ends outside the path finder" below it, which names the passage with the numbers. Read them before trying an idea.

## Found on the way

Not on the ladder. Nobody works on these while a rung is open.

| What | Issue |
|---|---|
| Settings and constants that nothing reads (physics doc §19 lists all) | #856, #894 |
| Patches start with 1500 and 750 minerals in the emulator, with 1800 and 900 in SC2 (`decision-facts.py`) | rung 11, #911 |
| `PlaybookSC2RecorderTest` does not write `opponentRemoved`: change it before the economies are recorded again | rung 11, #911 |
| Recorders: endless waits, cut-off runs saved as complete, Zerg army baseline | #853, #858, #817 |
| Small test and config faults, old names in tests | #864, #872 |
| Health and shields of 50 of 68 unit types are placeholders | #862 |
| Economics plugin throws on every tick | #865 |
| 37 of 236 replay runs crash in the NavMesh triangulation. Mining never uses the NavMesh; rung 7 is the first that does, so it is done just before | #917 |
| Idle, scouting and building workers do not walk to where they are sent; they stand still. With the physics engine on they used to walk on to an old target (until 1m) | rung 7, #907 |

## Older issues

Written for models that are gone. Do not work from their text. State looked up on GitHub on 2026-12-27; all listed are open unless marked. The branch they waited for landed on `main` on 2026-12-25.

| Issues | What to do |
|---|---|
| #884, #885, #886, #887, #889, #890, #892, #895 | Reached: one worker is exact, the outline replaced the circle. Closed on 2026-12-27, evidence in each issue |
| #880 | Looks done: the tests it names passed on 2026-12-25. Check, then close (#893 is closed) |
| #882 | Was marked done while its code sat on a branch of its own that never landed. Brought in on 2026-12-25: distances for choosing patches, bases, gas and builders are whole fp. Closed on 2026-12-27. Army movement (`EmulatedGame.stepToward`) stays in `double`: #913 |
| #874 | Superseded by #902 (rung 2) |
| #841, #845, #875, #877, #878 | Superseded by #903 (rung 3); its recordings decide |
| #844, #847, #879 | Superseded by #904 (rung 4). The premise of #847 was disproved |
| #782 | Superseded by #901 (rung 1l) |
| #834 | Superseded by #910 (rung 10) |
| #769 | Its steering was removed in #826; the mesh replaces it (rung 9) |
| #868, #869, #873 | Walk distance baselines. The route is the measure now; not needed |
