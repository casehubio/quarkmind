# SC2 worker ladder — what we work on, in which order

**Start every session here.** This file is the plan: order, use cases, decisions, open questions. The rules and their evidence are in `docs/sc2-physics-constants.md` §0 and `docs/sc2-path-finder.md`, everything that failed is in `docs/sc2-dead-ends.md`. Epic: #896.

**Goal.** Every worker stands where SC2 has it, on every loop, in whole 1/4096 tiles (fp), and decides as SC2 does. The economy follows from that. It is never tuned.

## Where we are

- **Order of work,** before the ladder from the top: first **#944** (play whole games of 8 to 36 workers loop by loop, with SC2's order, and hold the first difference: it shows which fault costs most), then **#927** (rung 3, a blocked line), **#902** (rung 2, stay or leave), **#904** (rung 4, 24 and 36 workers), **#940** and **#900** (rung 1k, where a new worker appears and its way from there), **#945** (the engine orders its workers by SC2's coin toss), then gas (**#901**, **#905**), then the ladder from the top. #944 and #945 have no rung of their own. Nor have these, which rung 11 needs: **#918** (train times, saving for a Hatchery: physics doc §9), **#929** and **#943** (research paid for twice).
- **Walking.** The game walks by SC2's path finder. One worker alone is exact to and from all 8 patches of both bases in every set-up (physics doc §0, "In which set-ups the walk is exact"). The walks still wrong each have a named fault (tables below, rung 1p). All but P6 point, P7 top, P0 gap and nexus side are set aside until there is new evidence.
- **The game start with 12 workers.** Given the order SC2 handled its workers in, which the recordings have, all 12 (bottom base) and 11 of 12 (top base) stand where SC2's do for 500 loops. The one left takes another way round, fault G1. With the emulator's own shuffle this hangs on its seed, because two workers land at P4 on one loop: over the seeds 42 to 51 the top base has 5094 or 5547 of 6000 loops right, the bottom base 5094 or 6000 (`GameStartTest`). A recorded order removes it: rungs 2 and 3 are compared on recordings that hold SC2's list. To foretell the list without a recording needs the start number (#938) and the pairs of draws (#934); no rung waits for them.
- **Whole games, loop by loop** (#944, `WholeGameTest`): with 8 workers, all sent to P0 at once, every worker stands where SC2's does on all 799 loops, on both bases. SC2 sends 7 of them on at the start, then each has a patch alone, so this says little about crowds. Two launches on each base without SC2's order (`debug-create-8w-far-*`, `debug-create-8w-mid-*`) cannot be played. With 16 workers, two launches on each base, 1099 loops, three of four games are equal on every loop. With 24 and 36 none is. What breaks each game first is in the table "Whole games" below, what all faults cost in the one after it. A blocked line, #927, costs most: 68 of 202 faults, in 20 of the 24 games that have any. It is the next in the order of work. With 12 workers one game from mid-game on, `mineral-12w-bot-a`, is equal on all 1098 loops.
- **Found by it and mended:** a worker that waits begins its harvest at its own turn, as soon as the miner has finished. The emulator let it begin at the turn of that miner, so one that landed in between could go the wrong way: SC2 was against it 16 of 16 times.
- **Found by it and mended:** the emulator paid for a delivery on the loop of the landing, SC2 pays one loop later. With 12 workers, Protoss and Terran, the minerals after 304 ticks are now SC2's 3415, with every seed tried.
- **Evidence.** Only recordings without an enemy count, at any loop (see "How to work"). They lie in `profiler/noenemy/`; the path finder's gate and the tests of the game code read all of them.
- **What holds it.** Every finding is a check and every failed idea is code: `path-finder-facts.py`, `decision-facts.py`, `path-finder-ideas.py`. Which test holds which rule: "Settled rules and the tests that hold them", physics doc §0.

**Progress.** `compare-walks.py --progress` prints these two tables and `--pin` writes them here; the gate fails when they are old. A level is reached at 0, not before. *Which test holds a level:* 1 to 3 `PathFinderScriptTest` (the script), 4 `PathFinderTest` (the game code steers and steps as the script on every recorded loop); the walks under one order also `RecordedWalkReplayTest` (the game code against SC2). `--progress` also prints how many walks are left out, and why; `path-finder-open.txt` holds these numbers, and the gate fails when they change. *Counted since 2026-12-29 (#931):* walks home after a trip on which SC2 sent the worker on, the way out to the first patch when SC2 then sends the worker on, and walks cut off by the end of a recording: on that day 19074 walks instead of 15163, 290 wrong instead of 268. That is honest counting, not a step back. A walk under one order that the end of a recording cut off does not count when a longer one begins the same way, and a stretch that is both a walk under one order and one after a new order counts once. *Not counted:* walks under 8 loops (after a new order under 3), those whose patch is not on record, and those already under way on the first row of the recording or after a gap in it: where such a worker set off is not on record, so neither is its path.

<!-- progress: written by compare-walks.py --pin -->
| Level | Reached when no walk is wrong any more | Wrong now | State |
|---|---|---|---|
| 1 | Nexus to patch and home | 87 of 13854 walks | 87 to go |
| 2 | Sent from patch to patch by the recorder | 8 of 230 | 8 to go |
| 3 | Sent on by SC2, up to 38 workers | 202 of 5332 | 202 to go |
| 4 | The same rules in the game code, small rules gone | 0 walks right in one and wrong in the other | **reached** |

| Fault | What is wrong | Walks | Loops | State |
|---|---|---|---|---|
| G2c | a step that is too long: cut back to 720 or halved | 49 | 49 | set aside |
| G1 | which way round a patch | 91 | 1090 | set aside |
| P | P4's corner point is let go of before the worker is there | 48 | 106 | set aside |
| S | out of P3: down round P0 or over P3, as G1 | 3 | 9 | set aside |
| 1 fp | P2's corner point on the bottom base lies 906 fp along, not 905; home from P6 SC2 so lets go of it a loop earlier | 11 | 11 | set aside |
| K | P3 to P4 from the right side of P3: which way round P5, as G1 | 36 | 231 | set aside |
| P0 side | P3 to P0: goes in by P0's right side, which the rule shuts; the same rule is right at P5 and P7 | 47 | 619 | set aside |
| P2 point | P2 to P1 and P6: P2's upper left corner point is let go of early, as P's, from 670 fp on | 6 | 6 | set aside |
| P6 point | P1 to P2: the script lets go of P6's upper right corner point one loop before SC2 does; the only walk that shows it | 1 | 2 | open |
| P7 top | home from P4: just inside P7's upper right corner SC2 pushes the worker straight up, the script off the right side first; ten loops later G2c | 1 | 2 | open |
| P0 gap | to P5 on the bottom base: halfway along the straight way SC2 turns for P0's lower corner, two walks at one place; on the top base the same starts go straight | 2 | 28 | open |
| nexus side | to P0 from a start close to the nexus: SC2 steers for the nexus's corner point (1280, -210), which the script's path leaves out | 1 | 14 | open |
| pushed | P1 to P7: right after a push off P2 SC2 lets go of its upper left corner point, the last one, 1024.18 fp away; without a push it keeps points as near (#936) | 1 | 1 | set aside |
| **All** | 19119 of 19416 recorded walks are exact | **297** | **2168** | |
<!-- end of progress -->

**Whole games.** The first loop on which a worker stands elsewhere than SC2's, with SC2's order of handling from the recording. After its first difference a game says nothing more. `WholeGameTest` holds the games and fails when a line here is missing or names another loop. The six games without a difference are not listed: `debug-create-8w-bot-a` and `-top-a`, `gather-16w-p0-long-bot-a`, `-bot-b` and `-top-b`, `mineral-12w-bot-a`. What all faults of these games are, not only the first: the table after this one.

| Game | First loop | What goes wrong | Fault |
|---|---|---|---|
| `gather-16w-p0-long-top-a` | 215 | sent from P3 to P4, by SC2 to P2 | a blocked line, #927 |
| `gather-24w-p0-long-top-a` | 227 | sent from P2 to P7, by SC2 to P4 | a blocked line, #927 |
| `gather-24w-p0-long-bot-a` | 248 | sent from P7 to P1, by SC2 to P0 | a blocked line, #927 |
| `gather-36w-p0-long-bot-a` | 270 | sent from P4 to P6, by SC2 to P3 | a blocked line, #927 |
| `gather-24w-p0-long-bot-b` | 406 | leaves at once, in SC2 one loop later | SC2's order comes a loop late, cause not known, #902 |
| `gather-24w-p0-long-top-b` | 490 | one step on the way from P2 to P6 | G2c |
| `clean-24w-early-seed1-top-a` | 446 | one step on the way from P2 to P1 | P2 point |
| `gather-36w-p0-long-bot-b` | 298 | one step on the way from P4 to P6 | 1 fp |
| `gather-36w-p0-long-top-a` | 53 | the first way to P0, up to 26 fp off | nexus side |
| `gather-36w-p0-long-top-b` | 53 | the same worker, the same way | nexus side |
| `debug-create-36w-top-a` | 53 | the same worker, the same way | nexus side |
| `debug-create-36w-bot-a` | 82 | sent from P0 to P7, by SC2 to P2 | a blocked line, #927 |
| `mineral-16w-bot-a` | 3518 | 23 workers, from loop 3302 on: sent from P1 to P6, by SC2 to P4 | a blocked line, #927 |
| `clean-24w-bot-a` | 2490 | from loop 2201 on: sent from P4 to P3 on loop 2478, by SC2 to P0; at first the way is the same | a blocked line, #927 |

**What the faults cost.** Every recording that can be played, played to its last loop: whoever goes wrong is noted and put where SC2 has it, so the next loop is judged with all others as in SC2. The 32 games have 202 faults, each with a name (`whole-game-faults.txt`; `WholeGameFaultsTest` holds it and these numbers). Eight games have none: 8 workers both, 16 workers `bot-a`, `bot-b` and `top-b`, 12 workers in mid-game, and two of the four starts with 12. The other 220 recordings are short scenes with 9 to 11 workers, in which the recorder sends some off later; 196 have no fault. One line for a walk, however many of its loops are wrong.

Played like this the games show the same faults as the lists of single decisions and single walks, each as often. Only the games show three more kinds: who mines first (3), a cargo that comes on another loop (3), and a fault that follows from another worker's (6). The last kind is always the same: the emulator sends the one whose turn is earlier on that loop to the very patch SC2 gives to the later one. `decision-facts.py` holds this and the name "blocked line" ("whole games: ...").

| Fault | Times | Games | In scenes | Rung |
|---|---|---|---|---|
| blocked line, #927 | 68 | 20 | 13 | 3 |
| G1 | 38 | 14 | 0 | 1p |
| P | 34 | 11 | 0 | 1p |
| G2c | 22 | 9 | 0 | 1p |
| SC2's order one loop late, #902 | 9 | 6 | 0 | 2 |
| 1 fp | 7 | 3 | 0 | 1p |
| P2 point | 6 | 6 | 0 | 1p |
| the pair of loop 5035, #902 | 3 | 1 | 0 | 2 |
| follows from another's fault on this loop | 2 | 2 | 4 | 2, 3 |
| an empty dock first, #927 | 1 | 1 | 0 | 3 |
| landed on one loop, #902 | 3 | 3 | 0 | 2 |
| nexus side | 3 | 3 | 0 | 1p |
| P6 point | 1 | 1 | 0 | 1p |
| P7 top | 1 | 1 | 0 | 1p |
| a harvest one loop late, #902 | 1 | 1 | 0 | 2 |
| not known, too near to the first row | 2 | 2 | 0 | 2, 3 |
| pushed | 1 | 1 | 0 | 1p |
| leaves with 24 or fewer left, #902 | 0 | 0 | 13 | 2 |

**Decisions, rungs 2 to 4.** The levels above are about walking. These are about staying, leaving and the choice of patch, smallest scenario first. `ArrivalDecisionTest` holds the table: it fails when a number here is not the one of today. A new kind of recording gets a level of its own.

<!-- decisions: held by ArrivalDecisionTest -->
| Level | Reached when no decision differs any more | Differs now | State |
|---|---|---|---|
| S1 | Stay or leave: one worker there, 24 loops or fewer left | 21 of 2953 | 21 to go |
| S2 | Stay or leave: one worker there, exactly 25 left | 0 of 154, 5 not known | 0 to go, 5 not known |
| S3 | Stay or leave: one worker there, 26 or more left | 0 of 5647, 48 not known | 0 to go, 48 not known |
| S4 | Stay or leave: two or more there | 1 of 4036, 19 not known | 1 to go, 19 not known |
| C1 | Which patch: 2 workers on the map | 0 of 168 | **reached** |
| C2 | Which patch: 3 to 5 workers | 18 of 362, 39 not known | 18 to go, 39 not known |
| C3 | Which patch: 6 to 8 workers | 43 of 580, 133 not known | 43 to go, 133 not known |
| C4 | Which patch: 9 to 12 workers | 23 of 680, 24 not known | 23 to go, 24 not known |
| C5 | Which patch: 13 workers or more | 77 of 2665, 46 not known | 77 to go, 46 not known |
| C0 | Which patch: sweeps, one worker mines and one arrives | 266 of 2920 | 266 to go |
<!-- end of decisions -->

**How the decisions are counted.** Each worker is judged alone, as it sees the others at its own turn, in the order SC2 handled them on that loop (`RecordedTurns`). Where a recording does not have that order, or ends before it shows how long a miner still needed, every possibility is tried; only when all lead to one decision is it compared with SC2. The rest is *not known*: it does not count as right, and a level with one is not reached. For the patch only the possibilities count in which the worker leaves, because SC2 did; whether it leaves is counted in S1 to S4.

`compare-walks.py --ways` sorts the wrong walks by way and by corner point. The walks under one order that are wrong in the game are listed in `walk-differences-noenemy.txt`.

- **No rule for a single walk.** The path finder is one rule for all walks. A walk that is still wrong waits for the reason; it gets no rule of its own.
- **All walking exact first, then the choice of patch, then the economy.** A pinned difference is an open gap, never an accepted result.

Update this section at the end of every session: next step, and what changed in the state above. Replace, do not add: what was found goes to the physics doc, what is left goes under its rung.

## The ladder

Work from the top, after what "Order of work" above puts first. One rung at a time. A rung is closed only when it equals SC2; anything less stays open with its exact number pinned in a test. `SettledRulesTest` fails when a closed rung has no rule in the physics doc, or an open rung has no issue.

| Rung | What | State | Issue | Test |
|---|---|---|---|---|
| 1a | Stopping line: first loop inside the outline | **Closed.** | — | `RecordedWalkReplayTest`, `LiveWorkerCycleTest` |
| 1b | Deposit: land in one loop, first step out in the next | **Closed.** | — | `LiveWorkerCycleTest` |
| 1c | Whole cycles on P1, straight and level | **Closed.** | — | `LiveWorkerCycleTest` |
| 1d | Rounding of a single step | **Closed.** | — | `RecordedWalkReplayTest`, `VelocityBlendTest` |
| 1e | Turning round a neighbour patch | **Closed.** | — | `RecordedWalkReplayTest`, `LoneWalkTest` |
| 1f | The 12-worker start | **Closed.** | — | `GameStartTest` |
| 1g | When a worker brakes | **Closed.** | — | `BrakeDecisionTest` |
| 1h | A line exactly 0.25 tiles from a corner | **Closed.** | — | `LoneWalkTest` |
| 1i | One worker: route, braking and corner points, all 8 patches | **Closed.** | — | `RecordedWalkReplayTest`, `LoneWalkTest` |
| 1m | Move workers by one set of walking rules everywhere, also with terrain and the physics engine on | **Closed.** | — | `OneWorkerEverySetUpTest`, `GameStartTest` |
| 1n | Record the recordings with a live opponent again, without one | **Closed.** The gas walks were left out: rung 1l | — | `RecordingScriptsTest`, `PathFinderScriptTest` |
| 1o | Find SC2's one rule for walking round corners, to replace our ten small ones | **Closed.** | — | `RecordedWalkReplayTest`, `PathFinderTest`, `PathFinderScriptTest` |
| 1j | Make the last 22 differing mineral walks exact | **Waits for fault P of 1p.** Of those 22 walks only `corner-s1` is left, 2 loops on each base | #898 | `RecordedWalkReplayTest` |
| 1p | Find what the path finder of 1o does not explain yet | **Set aside** until there is new evidence. How many walks, and which faults: "Where we are" | #923 | `RecordedWalkReplayTest`, `PathFinderScriptTest` |
| 1k | Prove every mineral path: from every patch to every other, home from every side, from the spawn place | **After 4.** All recorded. Not compared: the way from the spawn place; where the emulator puts a new worker comes before it (#940) | #900 | `RecordedWalkReplayTest` |
| 1l | Make the gas walk of one worker exact, for each geyser on both bases | Not started. Recording approved | #901 | to be written |
| 2 | Decide stay or leave exactly as SC2 for two workers on one patch | **Open, after 3.** Levels S1 to S4 | #902 | `ArrivalDecisionTest` |
| 2a | Let a worker leave a patch on the same loop as SC2 | **Closed.** | — | `NextHarvestTest`, `GameStartTest` |
| 3 | Share out 8, 12 and 16 workers over the patches exactly as SC2 | **Next after #944**, before 2: a choice can be compared wherever SC2 itself sends a worker on. Finished only after 2. Levels C0 and C2 to C5 | #927 | `ArrivalDecisionTest` |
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

Along the way, no rungs: #915 (limits in old tests, listed in `limits-left.txt`).

## Use cases per open rung

Smallest first. Tick a case only when it equals SC2 and a test holds it.

**1j — #898: Make the last 22 differing mineral walks exact**

- [ ] `walk-differences-noenemy.txt` is empty, or each line left has a written reason. Today every line has a named fault; `corner-s1` past P4 is fault P

**1p — #923: Find what the path finder of 1o does not explain yet**

- [ ] It is right on walks it was not made from: patch to patch (level 2, 1k); from the right of P3 most are wrong
- [ ] SC2 goes in by P0's right side from all 36 starts right of P3, on each base; our rule shuts that side

*How a chunk goes.* One point, one fault, few walks. (1) List its walks: `compare-walks.py --way P6 P4`. (2) Check our own reading of the recording first: two chunks were nothing else. (3) Take the worker that is alone, find what SC2 steers for on the wrong loop, then see whether the other walks say the same on both bases. (4) Before an idea is tried: look it up in `docs/sc2-dead-ends.md` "What does not work" and say which row it is closest to and what is different. (5) One idea, `compare-walks.py`, name every walk lost, then `compare-walks.py --pin` and `--check`; commit the list with the script. A failed one becomes a row there, and code in `path-finder-ideas.py`, in the same commit. After a change of the script `compare-walks.py --ideas` before `--pin`. (6) After two failed ideas take the next chunk.

*The faults.* The walks are sorted by the corner point the script steers for on the first wrong loop, because walks with one fault share it whatever their way. How many walks each fault has: "Where we are"; `path-finder-open.txt` names the fault of every walk. Rows are those of `docs/sc2-dead-ends.md` "What does not work". *Set aside* means at least two ideas failed: it needs a new one, not in that table.

| | Fault | Walks | What is wrong, and what is known | State |
|---|---|---|---|---|
| [ ] | **P6 point** | P1 to P2: `production-ramp-36w-bot-a` 3983 | The script lets go of P6's upper right corner point one loop before SC2 | Open: one walk only, not looked into |
| [ ] | **G1**, which way round | P4, P5 and P7 to P6, P2 to P6, P1 to P6, P0 to P3, P6 to P4 and P5, P7 to P4, and from right of P7 to P3 (`corner-s1-top-a`, two walks: SC2 goes over P5, the script below P7 and P4) | SC2 leaves the left way earlier than the script. From P4, P5 and P7 to P6 it does so at one value of the script's measure, another one on each base (`path-finder-facts.py`, "sides"). So a stretch all these ways share is measured wrongly: the gap between P1 and P2, or the way round between P2 and P7. Not the inside of P6 (row 5) | Set aside. Failed: rows 5, 6, 7, 37, 38, 51 and 52. **Closed to more forms of the measure:** about 680 were tried (rows 43 and 52) |
| [ ] | **K**, which way round P5 | P3 to P4 from the right side of P3: `sweep-map-p3-p4`, `corner-s1-top-a` 98 | As G1. SC2 goes over P5's top, though the open way below P5 is shorter by the script's measure, up to 1397 fp on the top base and 3292 on the bottom one ("over P5"). The way below is open: one worker of `corner-s1-bot-a` takes it | Set aside with G1. Failed: rows 6, 9, 36, 43 and 44 |
| [ ] | **S**, out of P3 down round P0 or over P3 | P3 to P7 on the top base, P3 to P6 on the bottom one | As G1. From P3's left side on the bottom base the two ways to P6 and to P1 differ by the same length, and SC2 turns at another start ("out of P3"). So the choice is not the difference of two whole lengths: how the search goes plays a part | Set aside with G1. Failed: rows 45 (the best idea so far for all three), 46 and 47 |
| [ ] | **P0 side** | P3 to P0: `p3-right-*`, 36 starts on each base; `like-for-like-24w-run2` 4541 | SC2 goes in by P0's right side, which our rule shuts; the same rule is right at P5 and P7. The shape alone cannot decide it: P0 with P3 and P4 with P5 are one picture turned by 180 degrees | Set aside. Failed: rows 48, 49 and 50. New evidence could come from the mineral lines at (102, 159.5) and (102, 48.5) |
| [ ] | **P**, P4's corner points let go of early | To P0 from P4 and P7, to P1 from P4 and P5, to P3 from outside | SC2 lets go for the next point before smoothing. To P0 and P1 one straight line beside P4 parts all 483 loops, both ways and both bases (56 let go); to P3 4 loops let go, 1150 to 1173 fp from P4, and it keeps the point nearer by and from 1721 fp on; to P5 and P7 never, though as near ("let go"). What makes the line is not known. After letting go the worker searches again on the next loop and can steer for the old point once more | Set aside. Failed: rows 26, 27, 29, 39, 40, 53 and 54 |
| [ ] | **P2 point** | P2 to P1 and P6 | As P, at another patch: SC2 lets go of P2's upper left corner point early, up to 670 fp away, and keeps it from 684 fp on (`path-finder-facts.py`, "P2 point") | Set aside with P |
| [ ] | **G2c**, a step made too long by the push | To P6 from P2, P4, P5 and P7, P6 to P1, and home from P5; one loop each | SC2 cuts it back to 720 fp or halves it, and both results are exact. The distance of the start from the corner parts the two, but at another number on each base, so it is no rule yet ("too long"). Whether the step before was pushed decides nothing (#931) | Set aside |
| [ ] | **P7 top** | Home from P4: `gather-36w-p0-long-top-a` 652 | 44 fp inside P7's upper right corner SC2 pushes the worker straight up; the script pushes it off the right side first, 6 fp to the left. The only recorded step known to speak against the order of the pushes (counted by hand, no test holds that) | Open: one walk only. Failed: row 67 |
| [ ] | **P0 gap** | To P5 on the bottom base: `corner-s1-bot-a` 46, starts (121.01, 161.96) and (119.26, 161.23) | Halfway along the straight way, at (123.79, 163.19) and (123.83, 163.22), SC2 turns for P0's lower corner point (-210, -1280), though it lies about 2000 fp beside the line. The script goes straight, and so does SC2 from the same two starts on the top base | Open: not looked into |
| [ ] | **nexus side** | To P0: `debug-create-36w-top-a` 46, start (127.22, 158.37) | The worker sets out beside the nexus, 1066 fp from it. SC2 steers for the nexus's corner point (1280, -210); the script's path begins with other points of that side and leaves it out. Loops 2 to 4 were the push off the nexus and are exact since #935; that the corner point explains the 14 still wrong, from loop 7 on, was not checked again | Open: one walk only |
| [ ] | **1 fp**, the last one | Past P2 on the bottom base, for example `like-for-like-24w` 3806; home from P6 | SC2 has P2's corner point 906 fp along, the script 905. Home from P6 SC2 so lets go of it one loop earlier, and the step is up to 86 fp off (#931). All corner points were moved by 1 fp each way (`path-finder-facts.py`, "points"): only this one is wrong | Set aside. Failed: rows 41 and 42 |

**The test for a new idea on G1, K and S:** one measure has to change over at 0 on every recorded place where SC2 chooses a way round: P4, P5 and P7 to P6, P1 to P6, P0 to P3, and P3 to P4 from the right of P3. The two numbers of each place are in `path-finder-facts.py` ("sides", "over P5", "last leg").

What each earlier chunk found: `docs/benchmarks/sc2-path-finder-log.md`.

**1k — #900: Prove every mineral path: from every patch to every other, home from every side, from the spawn place**

- [x] All 56 pairs of patches are on record on each base (`p2p-rest-*`, `p2p-sent-*`). P3 to P0 needs no walk from the dock on the nexus side
- [ ] From each patch to every other one: level 2 at 0
- [x] #931: the walks home after a trip on which SC2 sent the worker on are compared (`path-finder.py`, `read()` and `mined()`; `RecordedWalks#read`). 6 of them are wrong, each with a named fault, and the script says how many walks it leaves out and why
- [x] #931: the way out to the first patch when SC2 then sends the worker on, and walks cut off by the end of a recording, are compared. 17 of them are wrong: 12 show known faults, 2 are G1 at a new place, 3 are the new faults "P0 gap" and "nexus side"
- [x] #931: a point exactly as far away as the last step was long counts as reached, 2 of 2 in SC2 (`path-finder-facts.py`, "equal"); script and game asked for nearer until 2026-12-29. One walk more is exact, none is lost. That walk (`like-for-like-36w` 7273) is no evidence: it is a tie only because the script's point there is 1 fp off (fault 1 fp). With the point at its right place `production-ramp-36w-bot-a` 4774 is the one that needs the rule
- [x] #931: on the loop of a new order nothing brakes for the old patch. SC2 starts from rest, 4833 of 4833 (`path-finder-facts.py`, "from rest"), and so does the emulator (`NextHarvestTest`). The six cases that looked like braking are slow arrivals, where both give 40 fp
- [x] #931: why the longest walk to P4 and P6 is longer with 36 workers than with 8. All 9 long trips follow one on which the worker was sent on: it came from outside, mined on the far side of the patch (P4 right, P6 top), walked home to another place at the nexus and set off from there (`decision-facts.py`, "the longest trips start where a worker comes home from the far side")
- [ ] Home from every side of a patch a worker can stand on
- [ ] From the place where a new worker appears to each patch. SC2: (127.38, 47.34) on the bottom base, (126.63, 161.41) on the top one, no mirror image (`decision-facts.py`, "a new worker appears"). The emulator's place on the top base is about 0.2 tiles beside it, with SC2's own build times 0.84 tiles (physics doc §16). The walks are in `noenemy/first-delivery-timing-*`
- [ ] Record what is missing, one worker alone, then compare

**1l — #901: Make the gas walk of one worker exact, for each geyser on both bases**

- [ ] First of all make the recorder put the gas building ON the geyser (let a worker build it; a debug command puts it 3.2 to 3.6 tiles beside, so all gas recordings so far are useless), and name the geyser: the two are equally far away
- [ ] Record one worker alone on each of the 2 geysers, both bases, enemies removed
- [ ] Record the gas and two-base baselines again; then the two disabled gas comparisons of `DualRunCalibrationTest` come back
- [ ] Outline: the octagon of a gas building from `FootprintData.xml`, not a circle
- [ ] Where the worker goes in and comes out
- [ ] Loops inside: we use 31.7. SC2's number is undecided; the 32 written down so far was seen with a live enemy
- [ ] Way home and drop
- [ ] Replace the disabled `oneWorkerGasRate` by a comparison with the recording

**2 — #902: Decide stay or leave exactly as SC2 for two workers on one patch**

What SC2 does is counted by `decision-facts.py` ("its turn: ..."); where the emulator differs is listed in `arrival-differences-noenemy.txt`. The rules: physics doc §0, "Stay or leave".

- [x] Each worker sees the others as they stand at its own turn (#925). One rule in place of three
- [x] The emulator's rule "not to a patch with more workers in total" is out (#925): SC2 has none
- [x] 25 loops left (S2): nothing differs. Some are not known; the game follows a recorded order; SC2's generator is known (#857), its start number and the pairs of draws are not (#938, #934)
- [x] 26 or more left (S3): nothing differs, some are not known
- [ ] Two workers that land on one loop and wait: in SC2 the one that had its turn first on that loop mines first, 5 of 6 (`decision-facts.py`, "first come: landed on one loop"). The one against it, `production-ramp-36w-top-a` L5035, is the same pair as in the box "Two or more at the patch (S4)" below: one cause for both is likely. With the two turns swapped one of them is still wrong, so the order alone is not it
- [x] (#944) A waiting worker begins its harvest at its own turn, not at the turn of the miner that has finished (`SeenAtItsTurnTest#oneThatHasBegunBeforeTheMinersTurnIsNotWaitedFor`)
- [ ] 24 or fewer left (S1): in all 21 cases SC2 leaves for a patch without a worker. "Leave when three belong to the own patch and none to another" is **no rule**: in that situation SC2 leaves 18 times and stays 51 times (`decision-facts.py`, "against a patch without a worker"). A difference of three is none either ("4 against 1" stays, 123 of 123). What decides is not known; time seems to play a part
- [ ] Two or more at the patch (S4), 1 differs: `production-ramp-36w-top-a` L5035. SC2 stays, although another patch has fewer

**3 — #927: Share out 8, 12 and 16 workers over the patches exactly as SC2**

The rules of the choice: physics doc §0, "Which patch it goes to"; the checks: `decision-facts.py` ("choice: ...", "nothing acceptable: ...", "together: ..."), with the failed ideas beside them.

- [x] C1. Whole tiles to the centre, the line rule (`LineToPatchTest`), the scan of the map, what was mined just before
- [x] No acceptable patch left: the fewest workers, at the dock and sent there, then the nearest (`NothingAcceptableLeftTest`, #925)
- [x] Several workers sent on in one loop: the one SC2's unit list names first chooses first (`TwoSentOnInOneLoopTest`, #925). Without a recorded order the emulator shuffles (#857)
- [ ] **How much a blocked line counts.** The one large question left in C0 and C2 to C5: it has a part in nearly every wrong pick, in C0 in every one. At least one whole tile ("choice: blocked counts one more"). On the top base SC2 changes it at one and the same position, so there it cannot be computed from positions: set aside. **On the bottom base nothing speaks against a fixed amount** ("choice: one rank, bottom base"): begin there. A lead for more than one tile, counted by hand, no check holds it: in `cal-p3-a-*` two workers land together, and the first takes the clear line of 6.2 (top base 7.6) tiles, not the blocked one of 5.1
- [ ] **Levels C2 to C5, one at a time.** Every wrong choice left gets a named kind, as the walks have
- [ ] Empty dock first: the one choice against it, `production-ramp-36w-bot-a` L2232
- [x] (#944) 8 workers from the first loop of `debug-create-8w-bot-a` and `-top-a`, with SC2's order: equal on every loop (`WholeGameTest`)
- [x] (#944) The same with 16, `gather-16w-p0-long`: held by `WholeGameTest`, three of four games equal on every loop
- [ ] The fourth, `gather-16w-p0-long-top-a`, breaks at a blocked line (table "Whole games"). `gate1-8w-*` and `gate1-12w-*` do not have SC2's order. SC2's workers were created at once there, not by production; today's comparison of mean walks starts from other places
- [ ] Which patch a leaving worker takes, one leave at a time
- [ ] Chains of two and more
- [x] (#944) 12 workers from mid-game on, `mineral-12w-bot-a`, bottom base: equal on all 1098 loops (`WholeGameTest`)
- [ ] The start with 12 workers over whole games, and the top base in mid-game. With SC2's order there are only the first 500 loops (`start-12w-*`, held by `GameStartTest`): more needs a new recording
- [ ] Workers per patch after each cycle equal SC2 at 8, 12, 16

**4 — #904: Match SC2 at 24 and 36 workers, where being sent on cascades**

- [x] (#944) Start the emulator with the workers, places and order of `gather-24w-p0-long` and `gather-36w-p0-long` (both bases, no enemy) of `debug-create-36w` and of `clean-24w-early-seed1-top-a` on their first loop, and compare loop by loop: `WholeGameTest`, table "Whole games"
- [ ] Mend what costs these games most, in the order of the table "What the faults cost". Two launches from one start part on loops 61 to 91, because SC2's unit list differs from seed to seed, so the recorded order is needed (#938, #934)
- [x] When SC2 stays at a dock with two or more workers: when no other patch has fewer, at the dock and sent there (rung 2)
- [ ] Share of trips sent on. SC2's: `decision-facts.py`, "sent on during a trip"
- [ ] Workers per patch, SC2 against the emulator. SC2 without an enemy is nearly even: 24 workers on 8 patches, counted by the patch each was sent to last, stand 3 on each (`clean-24w-bot-a`) and 4, 3, 3, 3, 3, 3, 3, 2 (`clean-24w-top-a`). No test holds these numbers
- [ ] Does the emulator's mean walk jump when one worker is added or taken away, with 22 to 39 workers? Up to 2 tiles were seen before #924 and #925 changed who is sent on. Count again
- [ ] Replace the disabled `perTripPatchSelection_walkDistanceDropsAtHighSaturation`. It expects a shorter walk at 36 workers than at 24; that came from recordings since replaced

**5 — #905: Several workers on gas: who goes in, who waits, where**

- [ ] 2, 3 and 4 workers on one geyser
- [ ] Two geysers with 3 each
- [ ] Where a waiting worker stands and when it goes in
- [ ] Is there any lock at the nexus?
- [ ] On which loop SC2 pays for gas. The emulator pays on the landing; for minerals that was one loop early (#944)
- [ ] Totals at tick 304 with 3 and with 6 workers. SC2's are not known: in every recording so far the building stands beside the geyser (1l)

**6 — #906: Workers taken off or added: rebalancing as SC2 does it**

- [ ] One worker taken off a patch with 2 and with 3
- [ ] A worker taken off in the middle of a harvest: compare the emulator. SC2's side is settled, the harvest keeps nothing (`decision-facts.py`, "interrupted harvest")
- [ ] A worker taken off or killed on the very loop it lands at the nexus: the emulator loses its 5 minerals, for it pays one loop later (#944). What SC2 does is not recorded
- [ ] A worker killed (`noenemy/rebalance-kill1of4-bot-a` and `-top-a`: recorded, not looked into)
- [ ] Minerals to gas and back
- [ ] A new worker joining a full base
- [ ] A patch running out. The emulator lets a worker start on an empty patch: it stands there for a whole harvest and brings home 0 (`NextHarvestTest#aWorkerMinesAnEmptyPatchForAWholeHarvest`). What SC2 does is not recorded
- [ ] Workers sent to a new base, minerals and gas (#863)

**7 — #907: Walk to any point on open ground exactly as SC2**

- [ ] First #917: the NavMesh can be built for every building layout; today 37 of 236 replay runs crash there
- [ ] A walk that starts or ends away from the worker's own base still goes by the NavMesh, not by the path finder (from 1o; also 1l, 8 and 9)
- [ ] Straight walks in 8 directions, from rest
- [ ] On which loop a worker makes its first step after an order from outside, our bot's or a replay's: L, L + 1 or L + 2 (#941). Settled only for workers SC2 sends on itself, which step on the loop after their arrival (`NextHarvestTest`); can be read out of the recordings we have
- [ ] A new order while walking
- [ ] Turning back
- [ ] How a walk ends when the target is a point, not a building

**8 — #908: Walk round obstacles exactly as SC2: patches, geysers, nexus, other buildings, several in a row**

- [ ] First case: walks D and E of `docs/sc2-mesh-question.md`, round the nexus to a point on open ground. On record loop for loop (`noenemy/nexus-obstacle-routing-bot-a`), never run through the path finder
- [ ] All patches in the way
- [ ] The nexus, each side
- [ ] A geyser, free and with a building
- [ ] A 3x3 and a 2x2 building
- [ ] Two obstacles in a row
- [ ] A building placed while a worker walks

**9 — #909: Walk round cliffs, down ramps and through narrow places exactly as SC2**

- [ ] Along a cliff
- [ ] From a town hall to a far patch behind a cliff: the emulator's worker walks straight over it (two-base runs, Terran and Zerg). No test shows it yet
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
- [ ] A MULE loop by loop: its standing time was fitted to one total, so that total proves nothing about the MULE; its cargo of 25 is from SC2's data
- [ ] New workers of each race: where they appear

**11 — #911: Economies match SC2 without tuning**

- [ ] 4 to 40 workers, all three races, minerals and gas. The figures of today: physics doc, "Current Accuracy"; held by `DualRunCalibrationTest#mineralsAtTheLastTick`
- [ ] The first 40 ticks with 12 workers: all 40 have SC2's minerals, but only with 2 of the emulator's seeds 42 to 49; with the other 6 one tick differs, until the emulator follows SC2's order: the recorded one, or one foretold once the start number and the pairs are known (#938, #934) (`DualRunCalibrationTest#mineralsInTheFirst40Ticks`)
- [x] (#944) Pay for a delivery on SC2's loop: the one after the landing, on which the cargo goes too (`LiveWorkerCycleTest#paysOnTheLoopAfterTheLanding`)
- [ ] The same for gas (rung 5, #905: look SC2's loop up in the gas recordings) and for a MULE (rung 10, #910: needs a recording, #939). The emulator pays both on the landing
- [ ] With 23 and 31 workers the emulator earns 5.6% and 4.8% too much. Not to be tuned: who is sent on, and where to, rungs 2 to 4
- [ ] On made-up bases, and in tests with their own patches, the four small patches hold 750 minerals and the others 1500; in SC2 900 and 1800 (`decision-facts.py`, "minerals")
- [ ] Own build times, one base (`cal-single-base-probes`): SC2 3695. The emulator's total is only printed; pin it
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

**Hard gate: a recording with a live enemy is no evidence, at any loop.** Check `"opponentRemoved": true` in the file itself; a missing field counts as a live enemy. If a question is covered by such recordings only, it is undecided: ask for a new one. The full rule is the first critical gotcha in `CLAUDE.md`; repeat it in every prompt. The recordings named in the table below are those in `profiler/noenemy/`; files of the same name in `profiler/live-enemy/` had a live enemy.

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
- No limit or "close to" in a test unless it has a valid reason, written on that line. Where the emulator is not equal to SC2 the test asks for equality and is `@Disabled` with SC2's value, the emulator's value and the reason. Never put the emulator's own output in as the expected value to get a green test. The old limits still to go are in `limits-left.txt` (#915).
- Whatever is found goes into a test in the same commit: SC2's recording, the same situation in the emulator, equal output. Then a row in the table "Settled rules and the tests that hold them" (physics doc §0), which says what the test proves. A finding that only a script has seen is not settled.
- The ladder decides what is worked on. New findings go under "Found on the way" below, or get a rung and an issue of their own, and wait their turn; tests, tooling and documents are part of a rung, not work in their place. A session starts by naming its rung and ends by giving the number of exact routes before and after.
- When an idea for a rung fails, write it as a row in `docs/sc2-dead-ends.md` "Dead ends outside the path finder" (rungs 1o and 1p: a row in "What does not work" there, and code in `path-finder-ideas.py`) and go back to the smallest recording. After two failed ideas stop and say so.
- **Smallest fault first.** Sort what is wrong by the place it happens, not by where the worker goes, and begin with the fault that is smallest, shared by most walks and shown by a worker alone. Large faults often hide a second one behind them (P7's lower side was found behind the wrong way in).
- **Doubt our own reading before SC2.** Three of the first thirteen repairs of the path finder were no rule of SC2: a push taken for braking (114 walks), an old layer of the data (61), a worker that was already moving (3). Doubt the name of a chunk too: L was called a wrong point and was a wrong step. List what the wrong loops have in common, speed as well as place.
- One change at a time: one rung, one test that fails first, everything that already worked still green, commit, then the next.
- Look in `docs/sc2-recordings-index.md` first: the walk may already be on record. After recording, regenerate it. How to record: physics doc §0 "Recording SC2 Baselines"; the recorders: `docs/guides/test-catalog.md`. No recorder starts without a seed, `-Dstarcraft.sc2.random-seed=N`, and no SC2 run without the user's OK.
- One trial per launch, enemies killed, both bases. SC2 remembers which patches were mined within a launch (`decision-facts.py`, "choice: not mined just before"). Whether a MOVE order leaves anything behind is undecided: seen with a live enemy only.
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
| A recording with a live opponent is no evidence, at any loop (2026-12-28). `path-finder.py`, `sent-on-walks.py` and `compare-walks.py` do not read them | The opponent changes our workers' ways: at 7 of 19 places recorded twice two launches went different ways (counted once, 2026-12-23), without an opponent at none (`path-finder-facts.py`, "same way") |
| The recordings with a live opponent were made again before going on with 1o (done 2026-12-28, 870 files and all economy baselines). The old files lie in `live-enemy/` and nothing reads them | A rule must not rest on them |
| `walk-differences-noenemy.txt` may only get shorter; only a new recording may add a line | It is the measure of progress |
| The emulator's own output is never the expected value | A green test must mean equal to SC2 |
| No rule for a single walk (2026-12-28; before, the ten small corner rules were frozen) | Such rules worked on what was recorded and hid the mechanism. One path finder has replaced them |
| The path finder went into the game code with faults open (2026-12-28) | It won 103 walks and lost none. What is open is wrong in the old rules too, and a fault is now repaired once for both |
| `PathFinder.java` and `path-finder.py` change in one commit | Ideas are tried in the script; `PathFinderTest` fails when the two part |
| Open chunks are worked on smallest fault first; what needs a new idea is set aside (2026-12-27) | Large ones took two or three failed ideas each. The small ones since F2 won 58 walks and lost 2 |
| G1, K and S are closed to more forms of the measure (2026-12-28). They are opened again only with new evidence or another kind of explanation | About 680 forms were tried, none is right |
| The choice of patch comes before #918 (2026-12-28), and rung 3 before rung 2 | A choice can be compared wherever SC2 sends a worker on; the effect of train times is easier to measure once the workers go where SC2's go |
| Values such as train times and health may come from SC2's own data files (SC2GameData), but only where all its layers agree; where they differ, a recording first (2026-12-29) | The files are SC2's, but which layer counts is not written in them (physics doc §7 to §13) |
| `path-finder.py` is changed only with the result of `compare-walks.py` in the commit | An exact walk lost must not go unseen |
| Replaced models go to `docs/benchmarks/sc2-physics-history.md`, word for word | Nobody tries them again |

## Open questions

What SC2 does and we do not know. Each belongs to a rung and waits for it.

| Question | Rung |
|---|---|
| Why a way into the target by an inner corner is longer for SC2 than for the script, by one amount for each way (chunks G1, K and S). The last leg to the centre explains half of it, not all: row 45 | 1p |
| What lets go of P4's corner points between 1134 and 1222 fp, and of P2's up to 670 fp (chunk P) | 1p |
| When SC2 cuts a step made too long by a push back to 720 fp and when it halves it, after a step without a push (chunk G2c) | 1p |
| Which way the mesh is cut on another map | 9 |
| How the game's seed becomes the start number of the generator that orders SC2's unit list. The generator itself is known and held (Warcraft III's, physics doc §1b, #857); three start numbers are known, no function gives them (#938) | 2 |
| What draws the pairs of random numbers in the unit list, 13 to 16 in 600 loops. Ruled out: fidget timers of the 12 starting probes and the nexus; first delays of 160 + ((number × 320 or 321) >> 32) loops, from loop 0 or 1; all 32 units that can fidget. Open: a subset of them, another timer rule, another timed behaviour (#934, its "What to do") | 2 |
| What makes a worker leave with 24 loops or fewer left, 21 times (S1 above) | 2 |
| How long a mined patch is remembered: shown up to 93 loops (#854) | 3 |
| How much a blocked line counts in the choice of a patch (on the top base it changes at the same position, on the bottom base it was never seen to) | 3 |
| Whether SC2 has a lock between two gas drops; how waiting gas workers stand | 5 |
| How SC2 makes mesh edges from cliff tiles: inner corners are cut at 45 degrees (chunk T). Whether that holds between two long walls | 9 |
| How the opponent changes our workers' paths; whether revealing the map or killing cures it. 30 trial recordings, not in git: `~/.quarkmind/recordings/opponent-trials-2026-12-23/` | 12 |

What failed already: `docs/sc2-dead-ends.md`, for rungs 1o and 1p the table "What does not work", for everything else "Dead ends outside the path finder". Read it before trying an idea.

## Found on the way

Not on the ladder. Nobody works on these while a rung is open.

| What | Issue |
|---|---|
| Settings and constants that nothing reads (physics doc §19 lists all) | #856, #894 |
| The unit-list test rests on a recording and a map the repo cannot make again | #937 |
| Recorders: endless waits, cut-off runs saved as complete, Zerg army baseline | #853, #858, #817 |
| Small test and config faults, old names in tests | #864, #872 |
| Health and shields of 50 of 68 unit types are placeholders | #862 |
| Economics plugin throws on every tick | #865 |
| Larva, inject, Chrono Boost, energy and morphs do not run as in SC2 (rung 11 needs them) | #929 |
| Six building footprints differ from SC2, and army units see buildings a tile too wide (rungs 8 and 13 need them) | #930 |
| Our own CI does not compile, because the engine publishes no snapshot; the build of casehub-all shows whether our tests pass | #926 |
| 37 of 236 replay runs crash in the NavMesh triangulation. Mining never uses the NavMesh; rung 7 is the first that does, so it is done just before | #917 |
| Idle, scouting and building workers do not walk to where they are sent; they stand still. With the physics engine on they used to walk on to an old target (until 1m) | rung 7, #907 |

## Older issues

Written for models that are gone. Do not work from their text. All listed are open on GitHub (looked up on 2026-12-29).

| Issues | What to do |
|---|---|
| #874 | Superseded by #902 (rung 2) |
| #841, #845, #875, #877, #878 | Superseded by #927 (rung 3); its recordings decide |
| #844, #847, #879 | Superseded by #904 (rung 4). The premise of #847 was disproved |
| #782 | Superseded by #901 (rung 1l) |
| #834 | Superseded by #910 (rung 10) |
| #769 | Its steering was removed in #826; the mesh replaces it (rung 9) |
| #898, #923 (still open rungs) | The work stands, their texts are old: files, branches and the place of the failed ideas have changed. Go by rungs 1j and 1p here and by `docs/sc2-dead-ends.md` |
| #868, #869, #873 | Walk distance baselines. The route is the measure now; not needed |
