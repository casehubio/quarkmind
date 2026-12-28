# SC2 worker ladder — what we work on, in which order

**Start every session here.** This file is the plan: order, use cases, decisions, open questions. The rules and their evidence are in `docs/sc2-physics-constants.md` §0. Epic: #896.

**Goal.** Every worker stands where SC2 has it, on every loop, in whole 1/4096 tiles (fp), and decides as SC2 does. The economy follows from that. It is never tuned.

## Where we are (2026-12-28)

**Working on rung 1o (#916): repairing the one path finder that will replace the ten small corner rules.** It is a script, `profiler/path-finder.py`, and not in the game code yet. Found last: the cliff's edge has its inner corners cut (chunk T). **No chunk is left in working order.** R, S and P0 to P3 (41 walks) cannot be decided from what is recorded: a live opponent, and two launches go different ways from one place. Next: record those places without an opponent (to be approved), then the 16 single walks.

| Path finder, walks with at least one wrong loop | All | First test, 2026-12-26 | Now |
|---|---|---|---|
| One order throughout: nexus to patch, and home | 5204 | 9 | 2 |
| `p2p-rest-*`: one worker alone, patch to patch, from rest | 108 | 30 | 10 |
| `p2p-sent-*`: the same, ordered on as it arrives | 108 | 32 | 11 |
| Sent on by SC2 itself | 3558 | 840 | 266 |
| **All** | **8978** | | **289, on 2798 loops; 152 of them doubtful** |

The first test left out the first step of a worker sent on; counted that way the last line but one is 264 now. `profiler/compare-walks.py --ways` prints the table of today, sorted by way and by corner point. 11 of the 8978 walks are counted twice, 1 of them wrong. *Doubtful:* recorded with a live opponent, after loop 400.

- **Game code:** one worker is exact on all 8 patches in every set-up (physics doc §0, "In which set-ups the walk is exact"). Of all 5312 recorded walks under one order 5256 are exact. The other 56 are listed in `walk-differences.txt`: 4 walks among several workers (rung 1j), and 52 of one worker that came with the recordings from patch to patch (41 to a patch, 11 home). They wait for the path finder.
- **The small rules are frozen** until the path finder takes over: no new one, not even for the 4 open walks. Some rest on 1 to 4 walks, one (395 fp) is a guess (physics doc §0, "Corner points and the ten small rules").
- **Order (decided 2026-12-24):** all walking exact first, then patch choice and economy. A pinned difference is an open gap, never an accepted result. After #916 comes #918 (train times, saving for a Hatchery), then the rest of the ladder.
- **Working branch:** `issue-916-one-rule-round-corners`, cut from `main` on 2026-12-26. Everything before it is on `main`.

Update this section at the end of every session: score before and after, next step. Replace, do not add: what was found goes to the physics doc, what is left goes under its rung.

## The ladder

Work from the top. One rung at a time. A rung is closed only when it equals SC2; anything less stays open with its exact number pinned in a test. `SettledRulesTest` fails when a closed rung has no rule in the physics doc, or an open rung has no issue.

| Rung | What | State | Issue | Test |
|---|---|---|---|---|
| 1a | Stopping line: first loop inside the outline | **Closed.** | — | `LiveWorkerCycleTest` |
| 1b | Deposit: land in one loop, first step out in the next | **Closed.** | — | `LiveWorkerCycleTest` |
| 1c | Whole cycles on P1, straight and level | **Closed.** | — | `LiveWorkerCycleTest` |
| 1d | Rounding of a single step | **Closed.** | — | `VelocityBlendTest`, `RecordedLegReplayTest` |
| 1e | Turning round a neighbour patch | **Closed.** | — | `RecordedLegReplayTest` |
| 1f | The 12-worker start | **Closed.** | — | `GameStartTest` |
| 1g | When a worker brakes | **Closed.** | — | `BrakeDecisionTest` |
| 1h | A line exactly 0.25 tiles from a corner | **Closed.** | — | `LoneWalkTest` |
| 1i | One worker: route, braking and corner points, all 8 patches | **Closed.** | — | `RecordedWalkReplayTest`, `LoneWalkTest` |
| 1m | Move workers by one set of walking rules everywhere, also with terrain and the physics engine on | **Closed.** | — | `OneWorkerEverySetUpTest`, `GameStartTest` |
| 1j | Make the last 22 differing mineral walks exact | **Waits for 1o.** Open: 4 walks, 60 loops. The 52 lines `p2p-*` belong to 1o | #898 | `RecordedWalkReplayTest` |
| 1o | Find SC2's one rule for walking round corners, to replace our ten small ones | **Being worked on.** The script is right on 8689 of 8978 walks: all but 2 from the nexus and home, more than nine tenths from patch to patch | #916 | `RecordedWalkReplayTest` |
| 1n | Record the 138 recordings with a live opponent again, without one | Not started | #899 | `RecordedWalkReplayTest`, `ArrivalDecisionTest` |
| 1k | Prove every mineral path: from every patch to every other, home from every side, from the spawn place | Recorded; compared under 1o. The spawn place is missing | #900 | `RecordedWalkReplayTest` |
| 1l | Make the gas walk of one worker exact, for each geyser on both bases | Not started. Recording approved | #901 | to be written |
| 2 | Decide stay or leave exactly as SC2 for two workers on one patch | Open. 81 of 3807 arrivals differ | #902 | `ArrivalDecisionTest` |
| 3 | Share out 8, 12 and 16 workers over the patches exactly as SC2 | Waits for 2. 136 of 727 choices of patch differ (outside the sweeps) | #903 | `ArrivalDecisionTest` |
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

*The 4 open walks. No small rule is added for them; they are done when the path finder is in the game code and gives them.*

| Walk | Game code | Path finder (script) |
|---|---|---|
| `like-for-like-24w-run6` to P7 | 1 loop, 1 fp | exact |
| `corner-s2-a` | 11 loops, up to 19 fp | exact |
| `like-for-like-24w-run6` to P1, loop 784 | 2 loops, 1 fp | exact since chunk L |
| `corner-s1-a` | 46 loops | 2 loops, past P4 (22 before chunk T) |

- [ ] `walk-differences.txt` is empty, or each line left has a written reason

**1o — #916: Find SC2's one rule for walking round corners, to replace our ten small ones**

- [ ] One rule, the same on the way out and on the way home, with no constant fitted to a recording
- [ ] It gives every exact walk of today, loop by loop
- [ ] It is right on walks it was not made from: patch to patch (1k)
- [ ] The small rules and the guess of 395 fp are deleted, not kept beside it

*How a chunk goes.* One point, one fault, few walks. (1) List its walks: `compare-walks.py --way P6 P4`. (2) Check our own reading of the recording first: chunks C and G3 were nothing else. (3) Take the worker that is alone, find what SC2 steers for on the wrong loop, then see whether the other walks say the same on both bases. (4) Before an idea is tried: look it up in "What does not work" (physics doc §0) and say which row it is closest to and what is different. (5) One idea, `compare-walks.py`, name every walk lost, commit. A failed one becomes a row there in the same commit. (6) After two failed ideas take the next chunk.

*Open, in working order.* The walks are sorted by the corner point the script steers for on the first wrong loop, because walks with one fault share it whatever their way. Two points, P4's (-635, -1112) and P2's (-1263, -211), hold 193 of the 289; nearly all of these are set aside (F, G1). First come small faults that many walks share and a worker alone shows: most likely a detail is missing there, not an idea. That is a judgement; when a chunk turns out to need a new idea, move it to "set aside". Look at the column "doubtful" of `compare-walks.py --ways` first: a chunk with doubtful walks only cannot be decided.

| | Chunk | Walks | What is wrong | Start with |
|---|---|---|---|---|
| [ ] | The single walks | 16, half of them doubtful | mostly one loop, 1 to 80 fp | `pick-p7-s0-bot1` 78 and `side-7w-p1` 76 (1 fp, one loop), then `like-for-like-24w` 3806, 4722 and 4828, `like-for-like-36w` 6739 |

*Cannot be decided from what is recorded: needs recordings without an opponent.* No idea has failed here. Log: "Chunks R, S and P0 to P3".

| | Chunk | Walks | What to record |
|---|---|---|---|
| [ ] | **R** P1 to P6, from below P1 | 9 | Starts from -3500 to -1500 fp from P1's centre, 3450 to 3550 below it. Which way round P1, and which of two points at its lower right corner |
| [ ] | **P0 to P3**, from the left of P0 and from below | 24 | Starts from -5700 to -3600 fp from P0's centre. Which side of P0; needs I as well |
| [ ] | **S** Out of P3 to P1, P2, P6 and P7, from the left of P3 | 8, with the three of I | Starts at -5500 to -5600 fp from P3's centre, 1250 above it to 150 below |

*Set aside: needs a new idea first.* New means: not in "What does not work" (physics doc §0). Each has at least two failed ideas there.

| | Chunk | Walks | Why it stands still |
|---|---|---|---|
| [ ] | **F** P0, P3, P5 and P4 to P7; P6 to P5 | 124 | Two causes: SC2 never goes in by P7's left side, and between P2 and P7 it cuts the mesh from P7's lower left to P2's upper right corner on both bases, whatever the target. With both by hand 119 walks come right and none is lost. Two more ideas failed on the clean path (2026-12-27). Why P7's side is shut and P4's and P0's are not is not known. P5's right side is shut as well (P6 to P5, 2 walks, 2026-12-28) |
| [ ] | **K** P3 to P4, from behind the mineral line | 15 | The same question as F: SC2 goes over the top of P5, the script in by P4's left side. 14 are doubtful, `corner-s1-a` 98 is not |
| [ ] | **I** How SC2 cuts the mesh where four or more corners lie on one circle | None of its own: its three, P3 past P0 to P2 and P6, are contradicted by another launch (S). Decides half of G1 | The rule is not known: 144 orders of building and both fixed diagonals failed. The cuts in the log were read off from walks won and lost, which mixes the cut with the choice of way; read them again by the points |
| [ ] | **G1** P2, P4, P5, P7 to P6: between P2 and P7, or left of P2 | 71, 24 of them only three steps long: too few to tell the way | SC2 compares two lengths, with one clean tipping point for each start and base. The other cut seen at P2 and P7 "on the way to P6" was really this choice. Needs the length SC2 compares |
| [ ] | **G2c** Cut back to 720 fp or halved | 10: P5 to P6 4, P7 to P6 4, P7 to P1 1, P6 to P1 1, one loop each | both results are exact, when SC2 does which is not known. The start of the unpushed step decides it without an exception, but gives no number |
| [ ] | **P** P4's lower left points, let go of early | 12: to P0 8 (P4 5, P7 3), to P1 4 (P4 3, P5 1); two walks P5 to P2 look alike | SC2 lets go within about 1220 fp of P4, though the point is not the last, and keeps P2's point at 1024 fp. What differs is not known |

The 16 single walks: four are what is left of chunk Q, 1 fp each at P2's upper right corner, two are what L left (1 fp each), one is what N left (`p2p-rest-p5-p6-top` 141, alone, one loop; a lead is in the log), one is `corner-s1-a` to P3, 2 loops.

*Done:* A, B, C, D, E, D2, H, F2, G2b, D3, G2a, G3, L, M, N, O, J1, J2, Q (it was G2c), T, and the real edge of the ground. What each found and lost: table at the head of the log, physics doc §0, "How the path finder was repaired".

*Into the game code (step 3, not begun; when the chunks in working order are done or have moved to "set aside").* `SC2Fixed` only, in package `io.quarkmind.sc2.emulated`:

- [ ] `WalkingMesh`: the triangles up to the real edge of the ground with its inner corners cut (T), the geyser's real shape, A\* and the funnel, the points pushed off afterwards and rounded down on the map's axes
- [ ] `SimulatedWorker`: the four rules for following the points, in place of the ten small ones; also for a worker sent on in mid-walk, which keeps its speed
- [ ] `VelocityBlend`: a step longer than 720 fp by rounding alone is cut back to 720 (chunk L), and the next step starts from 720 at most (G2c). It has nothing to do with corners, so it can go in before the rest
- [ ] `ClearancePush`: off one side after the other (G2b); a pushed step longer than 720 fp is halved or cut back (G2a, G2c). `outOf` still pushes off the whole box
- [ ] `RecordedWalkReplayTest` reads whether SC2 braked from the length of the step; a push shortens it too (chunk C)
- [ ] No new line in `walk-differences.txt`; `OneWorkerEverySetUpTest`, `GameStartTest` and `break-rules.py` run as well

**1n — #899: Record the 138 recordings with a live opponent again, without one**

- [ ] List them in groups by recorder, with the question each one answers; drop those nobody needs
- [ ] Record each group again with the opponent removed (Maven profile `sc2` does it)
- [ ] Count workers and check the base in each new file before using it
- [ ] Regenerate the index; compare the differences before and after

**1k — #900: Prove every mineral path: from every patch to every other, home from every side, from the spawn place**

- [x] List all paths and mark which are on record: 56 pairs of patches on each base. All are, since 2026-12-26 (`p2p-rest-*`, `p2p-sent-*`); P3 to P0 needs no walk
- [ ] From each patch to every other one: 21 of 216 walks of a lone worker are still wrong in the path finder (1o), 84 in the game code
- [ ] Home from every side of a patch a worker can stand on
- [ ] From the place where a new worker appears (SC2 on the top base: 126.6, 161.4) to each patch
- [ ] Record what is missing, one worker alone, then compare

**1l — #901: Make the gas walk of one worker exact, for each geyser on both bases**

- [ ] Record one worker alone on each of the 2 geysers, both bases, enemies removed
- [ ] Outline: the octagon of a gas building from `FootprintData.xml`, not a circle
- [ ] Where the worker goes in and comes out
- [ ] Loops inside: SC2 shows 32, we use 31.7
- [ ] Way home and drop
- [ ] Replace the disabled `oneWorkerGasRate` by a comparison with the recording

**2 — #902: Decide stay or leave exactly as SC2 for two workers on one patch**

- [ ] 25 loops left: SC2 goes either way, we always leave (29 of the 81)
- [ ] Fewer than 25 and more than 25 left (42 of the 81)
- [ ] Two or more at the patch: SC2 always leaves, we only when a patch with fewer workers exists (10 of the 81)
- [ ] "3 against none", which the emulator does not have
- [ ] With 22 to 39 workers the mean walk jumps by up to 2 tiles when one worker is added or taken away, before and after rung 1m, although the walks themselves changed by 0.2 at most
- [ ] The lock of 22 loops after a miner leaves: a fitted number, never seen in SC2

**3 — #903: Share out 8, 12 and 16 workers over the patches exactly as SC2**

- [ ] Start the emulator from the first loop of `like-for-like-16w` run 3 and 4 and compare loop by loop. SC2's workers were created at once there, not by production; today's comparison of mean walks starts from other places
- [ ] Which patch a leaving worker takes, one leave at a time
- [ ] Chains of two and more
- [ ] `corner-s1-a` loop 98: goes against "the patch with the fewest workers"
- [ ] The start with 12 workers over whole games
- [ ] Workers per patch after each cycle equal SC2 at 8, 12, 16

**4 — #904: Match SC2 at 24 and 36 workers, where being sent on cascades**

- [ ] Start the emulator with the workers, places and order of `like-for-like-24w` run 3 to 6 and `-36w` run 3 and 4 on their first loop, and compare loop by loop, first difference first
- [ ] Three launches from one start (24 workers, run 3 to 5) are equal for 27 loops only: find the decision in which SC2 differs from itself on loops 73 and 76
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
- [ ] A worker killed (`rebalance-kill1of4`, to be made again)
- [ ] Minerals to gas and back
- [ ] A new worker joining a full base
- [ ] A patch running out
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
- [ ] A MULE loop by loop: its cargo and standing time were fitted to one total, which is now 22% too low
- [ ] New workers of each race: where they appear

**11 — #911: Economies match SC2 without tuning**

- [ ] 4 to 40 workers, all three races, minerals and gas. The figures of today: physics doc, "Current Accuracy"
- [ ] The first 40 ticks with 12 workers: 29 are equal, on the other 11 the emulator is 5 or 10 minerals behind, never ahead (`DualRunCalibrationTest#mineralsInTheFirst40Ticks`)
- [ ] Own build times, one base: 3700 against 3090 now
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

**Which workers to send, and when.** A rule is read from the smallest run that shows it. Twelve workers at once are noise: they arrive together, wait on each other and are sent on, and one worker's odd loop cannot be told from another's effect.

| Step | Who is sent | When | Settles | Recordings |
|---|---|---|---|---|
| 1 | One worker, alone on the map, to one patch. Then restart SC2 and send it to the next patch, P0 to P7 | One order; it runs free for 3 or more cycles | Walking, rounding, braking, aim, stopping line, deposit: all of level 1 | `debug-create-1w-p0..p7`, `gate1-1w-p0` |
| 2 | Two workers to one patch | The second is timed to arrive with a chosen number of loops left on the first one's harvest | Wait or leave, and for which patch | `pick-p0..p7`, `x25-*`, `arrive-*` |
| 3 | Three, then five workers to one patch, restart for each patch | All on one loop from one spot: they arrive a few loops apart | Who gets the dock, who is sent on, and to where | `side-3w-p1..p7`, `side-5w-p0..p7`, `gate1-5w-p0`, `group-5w-p0` |
| 4 | Seven and eight workers to one patch, restart for each patch | As step 3 | The same with every patch in use | `side-7w-p0..p7`, `side-8w-p1..p7`, `repeat-8w-p0-a..e` |
| 5 | The real start: SC2 orders all 12 itself on loop 0 | Not ours to choose | Nothing. It is the check at the end | `start-12w-a..d` |

- A rule comes from step 1 to 4. A longer or fuller run may only confirm it. If the full run disagrees, go back to the smallest step that shows the difference; do not fit the full run.
- The measure is the route: every loop at SC2's exact position. Income and delivery counts say nothing about it; economy waits until the routes are exact.
- No limit or "close to" in a test unless it has a valid reason, written on that line. Where the emulator is not equal to SC2 the test asks for equality and is `@Disabled` with SC2's value, the emulator's value and the reason. Never put the emulator's own output in as the expected value to get a green test. Not done yet for the 233 limits in `limits-left.txt`.
- Whatever is found goes into a test in the same commit: SC2's recording, the same situation in the emulator, equal output. Then a row in the table "Settled rules and the tests that hold them" (physics doc §0). A finding that only a script has seen is not settled.
- The ladder decides what is worked on. New findings go under "Found on the way" below, or get a rung and an issue of their own, and wait their turn; tests, tooling and documents are part of a rung, not work in their place. A session starts by naming its rung and ends by giving the number of exact routes before and after.
- When an idea for a rung fails, write it under "dead ends" in the physics doc (rung 1o: a row in "What does not work") and go back to the smallest recording. After two failed ideas stop and say so.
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
| The 138 recordings with a live opponent are made again, after 1o | The same differences need not be explained twice |
| `walk-differences.txt` may only get shorter; only a new recording may add a line | It is the measure of progress |
| The emulator's own output is never the expected value | A green test must mean equal to SC2 |
| The small corner rules are frozen until 1o has found the one rule behind them | They work on what is recorded, but some rest on 1 to 4 walks of one map; more of them would hide the mechanism |
| Open chunks are worked on smallest fault first; what needs a new idea is set aside (2026-12-27) | Large ones took two or three failed ideas each. The small ones since F2 won 58 walks and lost 2 |
| `path-finder.py` is changed only with the result of `compare-walks.py` in the commit | An exact walk lost must not go unseen |
| Replaced models go to `docs/benchmarks/sc2-physics-history.md`, word for word | Nobody tries them again |

## Open questions

What SC2 does and we do not know. Each belongs to a rung and waits for it.

| Question | Rung |
|---|---|
| Why SC2 never goes in by P7's left and P5's right side, although it does so at P4's left one (chunks F, F3, K) | 1o |
| How SC2 cuts the mesh where four or more corners lie on one circle (chunk I); it decides part of the ways to P6, P3 and P4 | 1o |
| When SC2 cuts a pushed step back to 720 fp and when it halves it (chunk G2c) | 1o |
| Whether a worker steers for the place where it enters the nexus as long as the centre is out of sight: one loop on record (chunk N) | 1o |
| Which way the mesh is cut on another map | 9 |
| What decides at exactly 25 loops left; whether a fixed random seed repeats it (#857) | 2 |
| Two leaves nobody can explain (#855); how long a mined patch is remembered (#854) | 2, 3 |
| Whether the lock of 22 loops after a miner leaves exists at all | 2 |
| How much a blocked line counts in the choice of a patch (it changes at the same position) | 3 |
| Whether SC2 has a lock between two gas drops; how waiting gas workers stand | 5 |
| How SC2 makes mesh edges from cliff tiles: inner corners are cut at 45 degrees (chunk T). Whether that holds between two long walls | 9 |
| How the opponent changes our workers' paths; whether revealing the map or killing cures it. 30 trial recordings, not in git: `~/.quarkmind/recordings/opponent-trials-2026-12-23/` | 12 |

Answered by the path finder and no longer asked: first point first, only one more point round the nexus corner, 210 or 211 at P2, the limits of 395 fp and of 977 to 1040 fp (table in physics doc §0, "One path finder in place of the small rules").

What failed already: for rung 1o the table "What does not work" in physics doc §0, for the settled rules "dead ends" beside each rule. Read them before trying an idea.

## Found on the way

Not on the ladder. Nobody works on these while a rung is open.

| What | Issue |
|---|---|
| Settings and constants that nothing reads (physics doc §19 lists all) | #856, #894 |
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
