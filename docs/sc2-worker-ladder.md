# SC2 worker ladder — what we work on, in which order

**Start every session here.** This file is the plan: order, use cases, decisions, open questions. The rules and their evidence are in `docs/sc2-physics-constants.md` §0. Epic: #896.

**Goal.** Every worker stands where SC2 has it, on every loop, in whole 1/4096 tiles (fp), and decides as SC2 does. The economy follows from that. It is never tuned.

## Where we are (2026-12-26)

- **Score: 8 of 8, now also in the real game.** One worker is exact on all 8 patches in every set-up. Of all 4744 recorded walks 4740 are exact, 4717 before rung 1j began.

  | Exact loops of 3573 | Before rung 1m | Now |
  |---|---|---|
  | Worker code alone | 3573 | 3573 |
  | With map terrain | 3148 | 3573 |
  | With the physics engine | 1 | 3573 |
  | The whole game with both | 1 | 3573 |

- **Rung 1m is closed (#897).** Economy measured again, nothing tuned: 6 workers now equal SC2 at tick 304, 8, 12 (Protoss), 16, 24 and 32 are a little nearer, gas with 6 workers was further off (+9.0%, was +3.0%; now +4.0%). Physics doc, "Current Accuracy".
- **Rung 1j (#898): 4 of 22 walks left, 60 loops; it waits for 1o.** The rules for going round corners were each switched off and tested: some rest on 1 to 4 walks, and one (395 fp) is a guess. Physics doc §0, "How well each rule for going round corners is supported". SC2's push out to 1024 fp from a footprint is exact and in the emulator: physics doc §0, "Nobody comes nearer". The way home goes by the mesh, and the exact limit at which a line is clear is known: physics doc §0, "Rule for walking round a neighbour patch". The branch `wip/895-way-home-mesh` is used up.
- **Order (decided 2026-12-24):** all walking exact first, then patch choice and economy. A pinned difference is an open gap, never an accepted result.
- **Open gaps that moved:** `DualRunCalibrationTest#mineralsInTheFirst40Ticks` has 29 of 40 ticks equal; 28 before rung 1j. On the other 11 the emulator is 5 or 10 minerals behind, never ahead. Cause not known. In the 12-worker recordings workers leave SC2's track early, probably because they go to other patches; not checked worker by worker.
- **With many workers single numbers jump:** on the real base the mean walk with 36 workers went from 3.61 to 5.11 tiles with rung 1m (SC2 4.30, workers created at once), but one worker more or less moves it by up to 2 tiles, before and after. Averages: 33 to 39 workers 4.49 before and 4.73 now, 22 to 26 workers 4.46 and 4.31. The walks themselves changed by 0.2 tiles at most. Open for rung 2.
- **Economy at tick 304, measured again 2026-12-25** on `5194c552`, nothing tuned: 6 workers equal, 12 workers (Protoss) 20 minerals behind (40 before rung 1j, 5 for some hours in between). The gaps to SC2 stay: up to 4% at 4 to 12 workers, 7 to 31% above. The two rules removed after that change no recorded walk; the totals were not measured once more. Physics doc, "Current Accuracy".
- **SC2's mean walks at 16, 24 and 36 workers** (3.16, 3.95, 4.30 tiles) come from workers created at once, not from production as the physics doc said. That makes them no worse as a target: with the same start on both sides the behaviour must be the same. Today's comparison does not start the emulator from the recording; rungs 3 and 4 must.
- **Rung 1o (#916): one rule is found, in a script.** `profiler/path-finder.py`: mesh, funnel, smoothing by line of sight, following the points. Without any of the ten small rules it leaves the same 4 walks open, on 25 loops instead of 60. Physics doc §0, "One path finder in place of the small rules". The next steps are at the end of this list. Until then the small rules stay as they are, frozen: no new one, not even for the 4 open walks (decided 2026-12-25).
- **The test on new walks failed (2026-12-26).** 224 recordings of one worker alone from every patch to every other, both bases (`p2p-*`). The unchanged script is wrong on 30 of 108 such walks from rest and on 840 of 3558 older walks on which SC2 sent a worker on. The game code is worse on both (41 and 1310). Walks from the nexus and normal mining stay exact. Physics doc §0, "First test on walks it was not made from".
- **Repair begun (2026-12-26), stopped after two failed ideas.** Both were about when SC2 lets go of the last point before the target. Neither script nor game code was changed. Physics doc §0, "Dead ends of the repair".
- **Next:** the repair in small chunks, listed under 1o further down. Chunks A to E are solved but for P6 to P4. Since 2026-12-26 the search is an ordinary A\*, which also explains how SC2 goes into P0. The mesh now ends at the real edge of the ground. The ways to P7 (F) are open and set aside after two more failed ideas. The path is pulled tight first and its points pushed off the footprints afterwards (D2). The geyser now has its real shape (H). How SC2 cuts the mesh where several corners lie on one circle (I) is known at six places, but not the rule behind it, and it is not the main cause. F and I are set aside; the target's own corners now count (F2). G1 is half explained by I and set aside. G2b is solved: the push goes side by side. D3 and G2a are solved, G2c is half solved and set aside. **Next: G3**, then the count over the walks SC2 sent on. The path finder goes into the game code only once it is repaired. `RecordedWalkReplayTest` is red until the 52 new open walks are listed in `walk-differences.txt`. After #916 comes #918 (train times, saving for a Hatchery), before the rest of the ladder.
- **Working branch:** `issue-916-one-rule-round-corners`, cut from `main` on 2026-12-26. Everything before it is on `main`.

Update this section at the end of every session: score, exact walks before and after, next step.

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
| 1j | Make the last 22 differing mineral walks exact | **Waits for 1o.** Open: 4 of 4744 walks, 60 loops | #898 | `RecordedWalkReplayTest` |
| 1o | Find SC2's one rule for walking round corners, to replace our ten small ones | **The script is not yet right.** Exact on all but 4 walks from the nexus and home, wrong on about a quarter of the walks from patch to patch. The small rules stay until then, frozen | #916 | `RecordedWalkReplayTest` |
| 1n | Record the 138 recordings with a live opponent again, without one | Not started | #899 | `RecordedWalkReplayTest`, `ArrivalDecisionTest` |
| 1k | Prove every mineral path: from every patch to every other, home from every side, from the spawn place | Not started. Exact so far: from the nexus and from chosen tiles to each patch, and home | #900 | `RecordedWalkReplayTest` |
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
- [ ] `like-for-like-24w-run6` to P7: 1 loop, 1 fp; which way a corner point is rounded
- [ ] `like-for-like-24w-run6` to P1: 2 loops, 1 fp; steers for another point for two loops
- [ ] `corner-s2-a`: 11 loops, up to 19 fp; goes by P2's upper left point from its third step
- [ ] `corner-s1-a`: 46 loops; goes along a cliff edge, rung 9
- [ ] `walk-differences.txt` is empty, or each line left has a written reason

**1o — #916: Find SC2's one rule for walking round corners, to replace our ten small ones**

- [ ] One rule, the same on the way out and on the way home, with no constant fitted to a recording
- [ ] It gives every exact walk of today, loop by loop
- [ ] It is right on walks it was not made from: patch to patch (1k). Tested 2026-12-26: wrong on 30 of 108 from rest, 840 of 3558 sent on by SC2
- [ ] The small rules and the guess of 395 fp are deleted, not kept beside it

*The repair in small chunks (2026-12-26).* The 30 wrong walks of `p2p-rest-*`, one worker alone, sorted by their first wrong loop. One chunk at a time. A chunk is done when its walks are exact and no walk that is exact today is lost.

- [x] A: P6 to P3, P4, P5, P7 (8 walks): on loop 14 the script dropped the point P2SW(-1263,-211) 989 fp ahead, SC2 keeps it. Solved 2026-12-26: a new search keeps the point the worker is on its way to. 6 walks are exact with chunk B; P6 to P4 is off by 1 fp on one or two loops
- [x] B: 1 fp. P6 to P0 and P1 to P7, top base, three walks of chunk A and one loop of P3 to P4. Solved 2026-12-26: SC2 rounds a corner point down on the map's axes, from the left to the right end of the edge. 122 walks became exact, 104 of them net among those SC2 sent on
- [x] C: P0 to P3 and P2 to P6 (4 walks): exact since 2026-12-26. The script took a step shortened by a push for braking. 114 walks became exact, none was lost
- [x] D: the sides of the target. P0 to P5 exact since 2026-12-26: one rule for the sides of nexus and patch, 71 walks more exact, 3 lost (P5 to P0)
- [x] D2: P3 to P4 (2 walks): exact since 2026-12-26; the points are pushed off the footprints only after the path is pulled tight. 64 walks won, 19 lost
- [x] H: P0 to P3 and P1 to P6: the geyser had the shape of an old data layer. 61 walks won, 13 lost
- [ ] I: how SC2 cuts the mesh where four or more corners lie on one circle: SC2's cuts are read off at six places (physics doc §0, chunk I). The order of creation gives 8 of 12 at best (144 variants, dead end). Worth more than the first count said: it decides about half of G1 as well. None to P7. Set aside
- [x] D3: when SC2 searches again: a point that is not the last is let go of on arrival, not before. 13 walks won, none lost (physics doc §0, chunk D3)
- [x] E: P5 to P0 (2 walks): exact since 2026-12-26, with A\* and target corners that are not pushed; 62 walks more exact, 7 lost
- [x] F2: the target's own corners count when points are left out, and "target in sight, go" holds from the first loop: 8 walks won, 2 lost (physics doc §0, chunk F2)
- [ ] F: P0, P3, P5 to P7 (6 walks): SC2 goes in by P7's lower side, the script by the left one. The points it steers for are known to the fp (physics doc §0, chunk F, with seven dead ends; the cut between P2 and P7 is not the cause). With that side closed and SC2's own cut at P2–P7, 124 walks are exact with F2, so the points are understood; only **why SC2 does not take the left side** is open. Not the measure of length: every one tried sends all 113 deciding walks in by the left side, so SC2's mesh must differ there (chunk F3); the order of creation does not close it either. Set aside
- [ ] G: P4, P5 and P7 to P6. Read off 2026-12-26: 94 walks wrong, on both bases
  - [ ] G1: 42 walks: SC2 goes between P2 and P7, the script left of P2, never the other way about. 33 of them on the top base (P4 18, P5 10, P7 5), 9 on the bottom base (P4 3, P5 1, P7 5). It is a comparison of two lengths with a clean tipping point. SC2's own cuts (chunk I) explain about half, nearly all of the bottom base; P4 and P5 on the top base stay, two ideas failed (physics doc §0, chunk G1). Set aside: it needs the rule of chunk I first
  - [x] G2b: the step along P7's left side: SC2 pushes a worker off one side of a footprint after the other. 19 walks won, none lost, 18 of them on ways other than to P6 (physics doc §0, "Nobody comes nearer")
  - [x] G2a: when the push stretches a step too far, SC2 takes half of it. 15 walks won, none lost (physics doc §0, chunk G2a)
  - [ ] G2c: a pushed step longer than 720 fp is cut back to 720 (20 loops) or halved (57), every one of them. Open: when SC2 does which; worth 4 walks (physics doc §0, chunk G2c). Set aside
  - [ ] **Next.** G3: 10 walks: both go left of P2, mostly one loop wrong. 3 of them solved with G2a
  - [ ] 24 walks of too few loops to tell the way (23 of 3 steps, 1 other): look at them again after G1
- [ ] Then the 840 walks on which SC2 sent a worker on, counted again: 732 after A and B, 624 after C, 564 after D, 513 after E, 507 with the real edge of the ground, 466 after D2, 420 after H, 414 after F2, 395 after G2b, 382 after D3, 367 after G2a

**1n — #899: Record the 138 recordings with a live opponent again, without one**

- [ ] List them in groups by recorder, with the question each one answers; drop those nobody needs
- [ ] Record each group again with the opponent removed (Maven profile `sc2` does it)
- [ ] Count workers and check the base in each new file before using it
- [ ] Regenerate the index; compare the differences before and after

**1k — #900: Prove every mineral path: from every patch to every other, home from every side, from the spawn place**

- [x] List all paths and mark which are on record: 56 pairs of patches on each base. All are, since 2026-12-26 (`p2p-rest-*`, `p2p-sent-*`); P3 to P0 needs no walk
- [ ] From each patch to every other one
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
- [ ] The lock of 22 loops after a miner leaves: a fitted number, never seen in SC2

**3 — #903: Share out 8, 12 and 16 workers over the patches exactly as SC2**

- [ ] Start the emulator from the first loop of `like-for-like-16w` run 3 and 4 and compare loop by loop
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

- [ ] 4 to 40 workers, all three races, minerals and gas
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
- When an idea for a rung fails, write it under "dead ends" in the physics doc and go back to the smallest recording. After two failed ideas stop and say so.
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
| The 138 recordings with a live opponent are made again, after the 22 differing walks | The same differences need not be explained twice |
| `walk-differences.txt` may only get shorter; only a new recording may add a line | It is the measure of progress |
| The emulator's own output is never the expected value | A green test must mean equal to SC2 |
| The small corner rules are frozen until 1o has found the one rule behind them | They work on what is recorded, but some rest on 1 to 4 walks of one map; more of them would hide the mechanism |
| Replaced models go to `docs/benchmarks/sc2-physics-history.md`, word for word | Nobody tries them again |

## Open questions

What SC2 does and we do not know. Each belongs to a rung and waits for it.

| Question | Rung |
|---|---|
| Why SC2 takes only one more point round the nexus corner, although two more mesh edges leave it; what it does between 977 and 1040 fp from a point | 1j |
| Why "first point first" holds on the way out (4 walks) and not on the way home (3 walks) | 1j |
| When a standing worker skips a corner point (seen at 271 fp; our limit of 395 is a guess), and why it goes by a third corner's point from its third step but not on its first (`corner-s2-a`) | 1j |
| Why workers passing P2 from below head for (1263, 210) at its lower left corner and those from above for (1263, 211) | 1j |
| Why `like-for-like-24w-run6` to P1 steers for P1's upper left point on steps 17 and 18 only | 1j |
| Which way the mesh is cut on another map | 9 |
| What decides at exactly 25 loops left; whether a fixed random seed repeats it (#857) | 2 |
| Two leaves nobody can explain (#855); how long a mined patch is remembered (#854) | 2, 3 |
| Whether the lock of 22 loops after a miner leaves exists at all | 2 |
| How much a blocked line counts in the choice of a patch (it changes at the same position) | 3 |
| Whether SC2 has a lock between two gas drops; how waiting gas workers stand | 5 |
| How SC2 makes mesh edges from cliff tiles | 9 |
| How the opponent changes our workers' paths; whether revealing the map or killing cures it. 30 trial recordings, not in git: `~/.quarkmind/recordings/opponent-trials-2026-12-23/` | 12 |

What failed already: "dead ends" in physics doc §0. Read them before trying an idea.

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

Written for models that are gone. Do not work from their text.

| Issues | What to do |
|---|---|
| #884, #885, #886, #887, #889, #890, #892, #895 | Reached: one worker is exact, the outline replaced the circle. Close when the branch lands |
| #880, #893 | Look done: the tests they name pass, the worker walk is whole fp. Check, then close when the branch lands |
| #882 | Was marked done while its code sat on a branch of its own that never landed. Brought in on 2026-12-25: distances for choosing patches, bases, gas and builders are whole fp. Close when the branch lands. Army movement (`EmulatedGame.stepToward`) stays in `double`: #913 |
| #874 | Superseded by #902 (rung 2) |
| #848 | Answered and closed: with two or more at the patch the newcomer leaves |
| #841, #845, #875, #877, #878 | Superseded by #903 (rung 3); its recordings decide |
| #844, #847, #879 | Superseded by #904 (rung 4). The premise of #847 was disproved |
| #782 | Superseded by #901 (rung 1l) |
| #834 | Superseded by #910 (rung 10) |
| #769 | Its steering was removed in #826; the mesh replaces it (rung 9) |
| #868, #869, #873 | Walk distance baselines. The route is the measure now; not needed |
