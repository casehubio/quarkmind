# SC2 Simulation Physics Constants

What SC2's physics does, what the emulator does, and what holds each of the two. The tables of the numbered sections give value, source and confidence.

**Read this before looking into any difference in the economy.** Many of them are solved: see §0 and "Resolved Issues — Quick Scan". What was tried and failed is in `docs/sc2-dead-ends.md`, models that were replaced and old results in `docs/benchmarks/sc2-physics-history.md` and `docs/benchmarks/sc2-physics-history-2026-12-29.md`. When a section and §0 disagree, §0 is right and the section is a mistake to be fixed.

**Evidence.** A recording with a live enemy is no evidence, at any loop (`CLAUDE.md`, first gotcha). Those files lie in `profiler/live-enemy/` and `calibration/live-enemy/`; no test and no script reads them. A count marked *old recordings* had an enemy in most of its files: it tells how a rule was found and proves nothing. What no recording without an enemy shows stands in "Findings that no test holds".

**Units.** A *fp* is SC2's smallest step, 1/4096 of a tile. A *loop* is one SC2 game loop, 22.4 per second. *EM* is our emulator. *w/p* is workers per patch. P0 to P7 are the eight patches of TorchesAIE by distance from the nexus; their places: "The patches of TorchesAIE" in "Auto-mining contention".

## 0. Standing Rules, Hard Gates and SC2 Recording

The permanent rules for all physics work, how SC2's workers walk and choose patches, what the emulator does today, and how to record SC2. What is worked on, and in which order: `docs/sc2-worker-ladder.md`.

### EmulatedGame Design Rules

These rules are permanent. They apply to all physics work, whatever is worked on.

- **No approximations: replicate what SC2 does.** SC2 simulates loop by loop, so the emulator does too; a radius in place of a shape or a formula in place of a simulation can never be exact. Never use a constant that makes up for an error elsewhere: fix the cause. When SC2's way is not known, investigate first. When that is not possible, write the approximation down as a known gap with an issue.
- **SC2 recordings before geometry changes:** Gate 1 below. Look in `docs/sc2-recordings-index.md` first, then record.
- **A worker's walk is whole fp** (`SC2Fixed`, `VelocityBlend`): the step, the outline it ends at and the choice of a patch. Not yet: whether a worker has reached a waypoint of the NavMesh or its place at a geyser is asked in `double` (`SimulatedWorker.isAtTarget`), and the walk lengths we print are sums in `double`. Income is `double` and is rounded nowhere. `PhysicsEngine` computes in `double`, for army units only (#913).
- **Calibrate from controlled recordings of real SC2 only.** The client is installed; the recorders are listed in `docs/guides/test-catalog.md`. Replays from ladder or tournaments have combat, scouting and other builds in them and cannot single out the economy.
- **No live enemy in a recording.** Reveal the map, then kill everything of the enemy but one town hall, on every loop, by debug command. The Maven profile `sc2` does it (`QuarkusSC2Transport.removeOpponent`). Killing at the start alone is not enough: SC2 gives us only the units in sight, so an unseen base lives on. The file must hold `"opponentRemoved": true`; the baselines of the economy do too (`CalibrationBaselinesTest`).
- **Use real maps and real terrain.** The pathing grid of TorchesAIE is recorded in `terrain/Torches AIE.pathgrid` and loaded by `MapTerrainCache`. A comparison on other terrain than SC2's proves nothing.
- **Measured over published.** Liquipedia's rates assume ideal conditions. They are for a rough check. When they differ from a recording, write down both and use the recording.
- **A delivery is a whole cargo:** 5 minerals, 7 from a rich patch, or what was left in the patch. Any other amount means that a factor is at work somewhere.
- **SC2 handles its units in a new order on every loop** (§1b). The emulator shuffles its mineral workers and its gas workers on every loop with `Random(42)` (`WorkerSimulation`, #634).
- **Real shapes, not radii.** The shapes are in SC2's data (`FootprintData.xml`): a patch is a rectangle of 2 by 1 tiles, a nexus an octagon, a free geyser a square with ears (§13, `docs/sc2-path-finder.md`). `SC2Data.buildingFootprint()` gives only the rectangle of whole tiles that a building takes on the pathing grid. Radii are for what SC2 itself does with radii: units against units, and a worker's distance to a footprint.
- **Mining workers do not collide with each other** (§15). Their walks are longer in a crowd because they are sent on from a taken dock. They do go round footprints (`docs/sc2-path-finder.md`).
- **Start with the least:** one worker, nothing in its way, loop by loop. Then one thing more at a time. Never fit a mean over many workers (§23 "Rule 1: Isolate to minimum data first").
- **Two runs of the emulator that differ:** §23, rules 2 to 4.

---

### External sources — check these before working a mechanism out

**Standing rule: before working out from recordings how SC2 moves, turns, finds a path, pushes or rounds, look here first, and add what you find.** SC2's recordings decide; a source only gives ideas and names.

*StarCraft II: measured, reverse-engineered or official*

| Source | What it gave us | Not looked at yet |
|---|---|---|
| **SC2 Math blog**: https://sc2math.wordpress.com ([SCV acceleration](https://sc2math.wordpress.com/2010/09/10/scv-acceleration/), [game tick](https://sc2math.wordpress.com/2010/09/05/game-tick/), [units](https://sc2math.wordpress.com/2010/08/27/units/)) | Top step 720 fp, 40 fp faster or slower per loop. Equal to the emulator | Its other posts |
| **sc2-arcade-watcher**, file formats: https://github.com/sc2-arcade-watcher/sc2-file-format-docs | Has notes on ground movement and pathing | Those notes, for path finding |
| **Simulating Starcraft**: https://walnut356.github.io/posts/simulating-starcraft-p1/ and [part 2](https://walnut356.github.io/posts/simulating-starcraft-p2/) | Fixed point with 12 fractional bits | Movement, if later parts exist |
| **cis5603**, a clone measured through the API: https://github.com/liyihai-official/cis5603 (`docs/en/fixed-point.rst`, `sc2_pathing/sim/navmesh.py`) | Positions are multiples of 1/4096. Shortens each triangle edge along itself: right at the patches, wrong at the nexus. Turns the steps of a cliff into slanted edges: right | — |
| **SC2GameData**: https://github.com/SC2Mapster/SC2GameData (`UnitData.xml`, `FootprintData.xml`; read all layers, `void.xml` replaces parts of `liberty.xml`) | Footprint shapes, unit speeds, acceleration; the order of a footprint's corners, which decides how the mesh is cut | Fields on path finding; `Shape/Borders` |
| **Galaxy reference**: https://mapster.talv.space/galaxy/reference and https://mapster.talv.space/data/class_c_unit.html | `SquareRoot` and its fixed type; meaning of the unit fields | Pathing functions |
| **SC2Mapster**: [square root thread](https://web.archive.org/web/20190720204110/https://www.sc2mapster.com/forums/general/general-chat/232596-starcraft-2-square-root-function-behaviour), [type Fixed](https://sc2mapster.fandom.com/wiki/Types/Fixed), [chat logs](https://infobot.rikers.org/%23sc2mapster/) | Script square root is exact, cut down to 1/4096 | — |
| **SC2 editor guides**: https://s2editor-guides.readthedocs.io ([maths functions](https://s2editor-guides.readthedocs.io/New_Tutorials/03_Trigger_Editor/045_Math_Functions/)) | Rounding of script reals; does not apply to unit steps | — |
| **Blizzard's API**: https://github.com/Blizzard/s2client-proto (`docs/protocol.md`), https://github.com/Blizzard/s2client-api, [PySC2 on randomness](https://github.com/google-deepmind/pysc2/blob/master/docs/environment.md#determinism-and-randomness) | Same seed, same game; positions are fixed point | — |
| **Warcraft III's random generator**: https://github.com/more-strive/war3rs/blob/main/docs/old/adr/0007-original-prng-parity.md, https://github.com/huntergregal/PyJASSPrng | Algorithm, seeding and table. SC2's `RandomInt` and its unit list use the same (#857, §1b). Their table was read out of Blizzard's program, and the second source has no licence. Our own table in the repo is worked out of SC2's numbers by `random-table.py` (`docs/sc2-random-generator.md`) | How SC2 gets the start number from the game's seed |
| **TeamLiquid**: https://tl.net/forum/starcraft-2/258268-acceleration-and-deceleration | Timed trips, no formula | Other threads on path finding |
| **Liquipedia**, speeds: https://liquipedia.net/starcraft2/Speed | For a rough check only | — |

*Path finding*

| Source | What it gave us | Not looked at yet |
|---|---|---|
| **Blizzard's talk, GDC 2011**, "AI Navigation: It's Not a Solved Problem - Yet": https://gdcvault.com/play/1014514 | Heard from the free video, by machine transcript, so single words may be wrong. See "What Blizzard said" below | The slides |
| Summaries: https://gamedev.stackexchange.com/questions/191954, https://howtorts.github.io/2014/01/06/pathing-literature-review.html, https://gamedev.net/forums/topic/648438-how-to-do-starcraft-2-pathfinding/ | The above | — |
| **Triangulation A* (TA*)**, Demyen and Buro 2006: [thesis](https://era.library.ualberta.ca/items/3075ea07-5eb5-44e9-b863-ae898bf00fe1/view/0b3f3ece-223f-4006-aeab-c497f5f8aa59/MR22249.pdf), [source](https://skatgame.net/mburo/tastar-aiw.tgz) | Its co-author writes that SC2 uses [a variant of it](http://drops.dagstuhl.de/opus/volltexte/2013/4333/pdf/4.pdf) (section 2.4). Same mesh and funnel; it goes round corners in arcs, SC2 in straight pieces. Its lower bound does not fit (`docs/sc2-dead-ends.md`, row 6) | Its search cost, for the open question which way round a patch (rung 1p) |
| **Kallmann**, dynamic constrained Delaunay: [PDF](https://infoscience.epfl.ch/record/100269/files/Kallmann_and_al_Geometric_Modeling_03.pdf) | Puts footprints in one by one. With four corners on one circle the cut depends on the order they go in: so it is in SC2, the order decides every cut (`docs/sc2-path-finder.md`) | — |
| **Detour**: https://github.com/recastnavigation/recastnavigation (`DetourPathCorridor.cpp`) | Also leaves out points near the unit, but at 0.01, and it smooths forwards | — |
| **jdxdev**, RTS path finding: https://www.jdxdev.com/blog/2021/07/06/rts-pathfinding-2-dynamic-navmesh-with-constrained-delaunay-triangles/ ([all posts](https://www.jdxdev.com/blog/author/jdtec/)) | Its way of moving corner points by the radius does not fit SC2 | — |
| **Funnel**: http://digestingduck.blogspot.com/2010/03/simple-stupid-funnel-algorithm.html, https://gabdube.github.io/articles/navmesh_pathfinding/navmesh_pathfinding.html | The funnel | — |

*Brood War, the older engine. Ideas only: its step uses 256 directions and does not carry over*

| Source | What it gave us | Not looked at yet |
|---|---|---|
| **OpenBW**: https://github.com/OpenBW/openbw (`bwgame.h`, `util.h`); in Go: https://github.com/marianogappa/openbw-go | How speed and direction are kept; its multiply rounds down | Its path code: storing a path, taking the next point, searching again |
| **Inside Brood War**: https://marianogappa.github.io/inside-brood-war/ | — | All of it, for path finding |
| https://github.com/Cralex/starcraft-broodwar (Rust), https://makingcomputerdothings.com/brood-war-api-the-comprehensive-guide-unit-movement-and-worker-behavios/ | — | Both |

*What Blizzard said (James Anhalt, GDC 2011, https://www.gdcvault.com/play/1014514, about minute 3 to 15 and 56).* Constrained Delaunay triangulation. Terrain goes in first, then the footprints of buildings; when a building dies the stored mesh is taken and all buildings are put in again. The target's footprint is marked as the goal for the search. Every corner is grown by the unit's radius, then the funnel runs. A unit stores only the next two steps of its path. Before any path finding there is one straight line test to the target. Units collide with the same mesh, in fixed point. This agrees with our path finder. It does not say how points are smoothed or when the next point is taken; the recordings do (`docs/sc2-path-finder.md`). The link https://www.gdcvault.com/play/1012369/, given in older notes, is a different talk.

Notes on what each source said about rounding: `docs/specs/issue-841-cached-vs-per-loop-direction/2026-12-22-direction-investigation-notes.md`. Sources for replay data (Spawning Tool, SC2EGSet, AI Arena): `quarkmind-sc2/replays/replay-index.md`.

---

### Walk Distance Accuracy (TorchesAIE)

**One worker alone is exact:** SC2's position on every loop, to and from all 8 patches (`LiveWorkerCycleTest`). Mean walks are only a check on many workers at once. They say nothing about the route.

**SC2's mean walk, from the drop at the nexus to the cargo, as far as walked.** All workers made by debug command on loop 44 and sent to P0 on loop 46, 1000 to 1300 loops, two launches on each base, no enemy; the number of workers never changes. *Sent on* are the trips on which SC2 sent the worker to another patch: the mean grows with their number. The longest trip without that is 3.573u with 8 workers and 3.624u with 36, both to P5; to P4 and P6 the longest grows more, by 0.22u and 0.26u. All 9 such trips, 8 to P6 and one to P4, follow one on which the worker was sent on: it then mines on the far side of the patch, walks home to another place at the nexus, and its next trip starts there. That holds for these far sides, not for every worker sent on ("the longest trips start where a worker comes home from the far side", 9 of 9). The table is held by `decision-facts.py` ("mean walk as in the table", "8 workers: sent on during a trip" and so on, "longest trip without being sent on"); `check-docs.py` compares the two means of each row with it.

| w/p | Workers | SC2 mean | Trips | Sent on | Bottom base | Top base | Recordings in `noenemy/` |
|---|---|---|---|---|---|---|---|
| 1.0 | 8 | 2.925u | 306 | 0 | 2.923u | 2.928u | `gate1-8w-p0-long-*` |
| 1.5 | 12 | 3.005u | 340 | 2 | 3.036u | 2.975u | `gate1-12w-p0-*` |
| 2.0 | 16 | 3.067u | 480 | 11 | 3.056u | 3.078u | `gather-16w-p0-long-*` |
| 3.0 | 24 | 4.035u | 588 | 136 | 4.064u | 4.006u | `gather-24w-p0-long-*` |
| 4.5 | 36 | 4.363u | 568 | 267 | 4.323u | 4.403u | `gather-36w-p0-long-*` |

- **No target for the emulator.** Start the emulator from the recording's first loop, with the same workers in the same places, and compare loop by loop. How the workers came to be there does not matter.
- **Older numbers in the code prove nothing:** 2.92, 2.99, 3.162, 3.948 and 4.296u (`WalkDistanceInstrumentationTest`, `RerouteDiagnosticTest`) are from recordings with a live enemy.
- **Two launches from the same start are equal until two workers reach a dock together.** Then SC2's order of its units decides, and that hangs on the seed (§1b). From there on compare each decision from SC2's own state just before it. The 12 workers of the real start never part in 500 loops (`GameStartTest#twoLaunchesAreTheSame`); 8 to 36 workers all sent to P0 do, and the means of two launches differ by up to 0.28 tiles (24 workers, bottom base: 4.203 and 3.926; "two launches, one base: means apart").
- **File names are no worker counts:** `noenemy/mineral-16w-*` has 23 probes, `noenemy/mineral-24w-*` 28 to 30.

#### How a worker walks

The rules in one place. All in whole fp, one loop at a time (`SimulatedWorker.moveOneLoop`). The rung leads to the test, in "Settled rules and the tests that hold them". How the way round footprints is found: `docs/sc2-path-finder.md`.

| What | Rule | Rung |
|---|---|---|
| Target | The *centre* of the patch, or of the nexus on the way home | 1i |
| Aim | The target. When the straight line there comes within 1024 fp of another footprint: the next point of SC2's path (`PathFinder`) | 1e, 1h, 1o |
| On the way | The worker looks along its line on every loop. Comes the line within 1024 fp of a footprint now, it searches a new path; it stays on the old one when the new path only leaves out the point it is going to | 1j, 1o |
| Letting go of a point | When it is not farther away than the last step was long. Only the last point of the path also when the line to the target's centre is clear, or within 1024 fp; then the worker searches again | 1e, 1o |
| Speed | 40 fp per loop faster or slower each loop, at least 40, at most 720. A step that comes out longer than 720, if only by rounding, as (5, 720), is cut back: unit vector times 720, rounded down on the map's axes | 1d, 1o |
| Direction | 16 parts new direction, 15 parts old one, made to length 1 by SC2's own rounding ("How SC2 takes one step") | 1d |
| Push | Off every patch in its way to 1024 fp, one side after the other. Longer than 720 by that push: half the step, pushed again. (Sometimes SC2 cuts it back to 720 instead; when is open) | 1o |
| After a push | The way really covered is the worker's speed and direction for the next step, 720 at most. So a push makes it slower too | 1o |
| Brakes | When `position + velocity * n / 2` lies inside the target's outline, n being the loops it needs to stop ("Rule for braking") | 1g |
| Outline | Footprint grown by 1536 fp (0.375 tiles, the worker's radius) with round corners. The nexus footprint has its corners cut by 6144 fp (1.5 tiles) | 1a, 1b |
| End of the walk | The first loop inside the outline. The worker stands where that step ended | 1a |
| At the patch | Cargo 46 loops after landing, first step home 54 loops after landing | 1c |
| At the nexus | First step out on the loop after the landing, from rest. On that loop too the cargo is gone and the minerals grow, 15947 of 15947 and 20 of 20 (`decision-facts.py`); the emulator does the same since 2026-12-31 (#944) | 1b |
| Sent on by SC2 at a taken dock | First step on the loop after the arrival, from rest | 2a, 1o |
| Given another target before it has come to rest | It keeps its speed and turns at once: the first step goes straight for the new aim, nothing of the old direction in it. Only an order of ours does that, in mid-walk or on the loop it arrives; SC2 sends a worker on at a taken dock only. **The emulator does not do this yet:** there it starts from rest (`WorkerSimulation.setTargetWithPathFp`) | 1o, script only (`PathFinderScriptTest`) |

There is no dock point and there are no slots at a dock: where a worker stops follows from where it came from. Workers that share a patch and come from different places stop at different places.

#### How SC2 takes one step

Settled, `VelocityBlend`. Whole numbers only, no fitted constant:

```
normalise(x, y):                                length 1 = 4096
  n = x*x + y*y
  s = bits(floor(sqrt(n))) - 15
  q = floor(2^(31+s) / sqrt(n))                 1/length, 17 bits, rounded down
  t = x >> s (x << -s if s < 0)                 the vector at 15 bits; >> goes towards minus
  p = sum over the bits b of q that are 1:  (t >> k) << (k + b),  k = floor((16 - b) / 2), 0 for b > 16
  result = (p + 2^18) >> 19
length(x, y) = (n*q + 2^(30+s)) >> (31+s)       same q; just above a half it can round down

speed = clamp(min(length(v), 720) + 40 or - 40, 40, 720)
d = normalise(aim - position)
u = d                 from rest, or when length(aim - position) - speed <= 1536
    0                 when |v|^2 < 4096, and not that near
    normalise(v)      otherwise
w = normalise(16*d + 15*u)
v = w*speed/4096, cut towards zero;  position += v      then pushed or cut back: "How a worker walks"
```

- So `t` loses one more low bit after every two bits of `q`, always towards minus. Which known algorithm multiplies like this has not been identified.
- "Near" (the last step ends within 1536 fp of the aim) is asked before "slow": near the point `u = d` holds for a slow worker too. A straight walk never gets that close to its aim, which is the centre of the patch or nexus.
- *Held by* every exact walk of `RecordedWalkReplayTest`; `break-rules.py` changes 720, 40, 16:15, 1536, the order of near and slow and the lost bits by the smallest amount, and each turns a test red. The step needs the velocity and the aim, nothing else: no hidden state shows.
- `VelocityBlendTest` holds the step also row by row: 80633 different straight steps (`profiler/all-straight-steps.csv.gz`) and 2412 roundings that such steps decide (`profiler/normalise-decided-cases.csv`), none wrong. `derived-files.py --check` finds every row in a recording without an enemy; the 51843 steps and 2125 roundings that had none were taken out (#928).
- `UnitData.xml` (SC2GameData, liberty.sc2mod) gives the Probe `Acceleration` 2.5, `LateralAcceleration` 46 and `TurningRate` 999.8437, and no `Deceleration`. Not needed for one worker's steps.
- *What failed:* `docs/sc2-dead-ends.md`, area "One step"; as code, with its counts: `step-ideas.py`.

#### Rule for braking

Settled, rungs 1g and 1i. Per loop, all in integers:

- SC2 brakes when the point `position + velocity * n / 2` lies inside the target's outline (footprint plus 1536 fp; the nexus with its cut corners).
- n = round(|velocity|) / 40, cut to a whole number, plus 1 when the worker is already braking. At full speed n is 18 from 719.5 fp per loop and 17 below, so the braking distance is about 6480 or 6113.
- The direction to the target or to a corner point plays no part. Only the worker's own velocity counts.
- On the loop on which its order names another patch nothing brakes: a worker SC2 sends on starts from rest, 4833 of 4833 that came with 89 to 519 fp per loop (`path-finder-facts.py`, "from rest"). Six slow ones (up to 64 fp per loop) had been read as "still brakes for the old patch"; at that speed both give a step of 40 fp. The emulator does the same (`NextHarvestTest`, #931).
- *Reading it from a recording:* a push off a footprint makes a step shorter too. So compare the length of SC2's step with that of our step after the push, faster and braking, before calling it braking.
- *Held by* `BrakeDecisionTest#brakesOnTheSameLoopsAsSC2`, every decision of its recordings; 1/256 fp is noticed. `step-ideas.py` asks the rule for 326922 decisions, every one in the recordings without an enemy that the step itself shows, none wrong. *What failed:* `docs/sc2-dead-ends.md`, area "Braking".

#### Rule for the start of the game

Rung 1f. The same in all four recordings, two per base:

- The 12 workers stand on whole tiles from the nexus centre, x and y counted towards the minerals, listed in the order SC2 creates them: (3,3) (3,2) (2,3) (3,1) (1,3) (3,0) (0,3) (3,-1) (-1,3) (3,-2) (-2,3) (3,-3).
- On loop 0 all of them already have the same order: harvest P4, the patch nearest to the first worker. P4 is also nearest to the middle of the mineral line; one map cannot tell which of the two decides.
- All take their first step on loop 1. There is no delay and no stagger. They spread out by picking another patch when they find the dock taken.
- Two launches are the same on all 500 loops. Held by `GameStartTest`.

#### In which set-ups the walk is exact, and where these rules are not used

**In every set-up a lone worker is at SC2's position on every loop**, on all 8 patches of both bases (rung 1m, `noenemy/one-worker-p*`):

| Set-up | Test |
|---|---|
| Worker code alone (`WorkerSimulation`) | `LiveWorkerCycleTest`, `RecordedWalkReplayTest` |
| With the TorchesAIE terrain grid and its NavMesh | `OneWorkerEverySetUpTest#withTerrain` |
| With the physics engine, no terrain | `OneWorkerEverySetUpTest#withThePhysicsEngine` |
| The whole game with both, as in **production** (`EmulatedEngine`, `EmulatedSC2Server`) | `OneWorkerEverySetUpTest#inTheWholeGame` |

- *Physics engine.* Workers and MULEs are not bodies of the engine. They take their step in `WorkerSimulation.stepOneLoop` by `SimulatedWorker.moveOneLoop`, with the engine on or off. The engine moves army units only, by its own formula in `double` (#913).
- *NavMesh.* A worker whose nearest base is its own walks to minerals and home by the rules above. Only a worker that comes from another base gets a NavMesh path (`WorkerSimulation.setTargetWithPathFp`).

Not by these rules yet:

- Gas walks, transfers between bases and open ground: the NavMesh gives the way, the step is the worker's (rungs 1l, 7).
- **Cliffs.** A town hall that is not at a mineral line gets every patch within 12 tiles. The edge of the ground is part of the path finder's mesh, but no such walk is compared with SC2: rung 9.

#### Auto-mining contention: what SC2 does and what the emulator does

When a worker changes its patch, whether it stays at a taken dock, and which patch it goes to instead. This is the one home of these rules. They are counted on recordings without an enemy by `profiler/decision-facts.py`, which the build runs (`RecordingScriptsTest#sc2DecidesAsWritten`). Words in brackets and quotes below are the names of its findings; it prints how often each holds. Ideas that failed: `docs/sc2-dead-ends.md` "Dead ends outside the path finder". How the rules were found: `docs/benchmarks/sc2-patch-choice-evidence.md`.

**The patches of TorchesAIE.** P0 to P7, by the distance of their centres from the nexus. Top base, nexus (124.5, 159.5); on the bottom base, nexus (124.5, 48.5), x is the same and y is 208 minus y.

| P0 | P1 | P2 | P3 | P4 | P5 | P6 | P7 |
|---|---|---|---|---|---|---|---|
| (125, 165.5) | (131, 159.5) | (131, 161.5) | (126, 166.5) | (130, 164.5) | (129, 165.5) | (132, 160.5) | (131, 163.5) |

`profiler/arrival-differences-noenemy.txt` numbers them by their tags instead: its P0, P1, ... P7 are p3 p1 p0 p4 p5 p2 p6 p7 on the bottom base and p3 p2 p4 p1 p6 p7 p5 p0 on the top base ("patch numbers").

**When a worker's patch changes**

- A worker walks to the patch its order names. Nothing is checked before it sets out, and nothing changes on the way.
- The order changes only when the worker arrives at a dock that another worker holds ("target"). The new patch shows on the next loop, seldom one loop later ("next loop"). A worker that has stayed is never sent on later.
- A worker that finds the next dock taken too can be sent on again, up to 12 times in one trip on record (`clean-24w-bot-a`, from loop 2618; "sent on 12 times in one trip"). If it stands at that patch already, this comes two loops after the first order ("sent on again").
- There is no home patch. The next trip goes to the patch mined last ("next trip").
- There are no slots at a dock. Where a worker stops follows from its own steps ("How a worker walks").
- A patch is free on the loop its miner has the cargo, though the miner stands there for 8 loops more ("next harvest", "pause"). Whoever landed first mines next ("first come"). Of two that landed on one loop it is the one that had its turn first on that loop, 5 of 6 ("first come: landed on one loop"); the one against it is not explained, so the emulator still goes by the turn when the patch is free, right in 2 of the 6. It begins at its own turn on that loop, also when the miner has its turn later (#944; against it: "its turn: the next one begins at the turn of the miner", 0 of 16). One harvest is a loop late, not explained: `production-ramp-36w-bot-a` L2031. A harvest that is broken off keeps nothing ("interrupted harvest"). All lengths: §3.

**Stay or leave**

| At the dock | SC2 | Finding |
|---|---|---|
| Nobody any more: the miner there has finished | The arriving worker stays | "its turn: nobody there any more" |
| One worker, 25 loops or fewer left, or it has not begun | It stays, but for 20 cases, see below (21 with the one whose list order was not recorded) | "its turn: 25 or fewer left" |
| One worker, 26 or more left | It leaves exactly when an acceptable patch exists | "its turn: 26 or more left" |
| Two or more | It leaves exactly when another patch has fewer, those at the dock and those sent there counted alike | "its turn: two or more there" |

- *Acceptable:* no worker that was sent on is walking there, and the dock is empty or holds one worker with 25 loops or fewer left.
- *Each worker sees the others as they stand at its own turn.* SC2 handles the workers one after another, in the order of its unit list, which is new on every loop (§1b). Those before the arriving worker in the list stand as on this loop, with their new orders; those after it stand as one loop earlier. A miner that gets its cargo on this loop and comes first is not there any more. Of two workers that reach an empty dock together the one listed first stays.
- *Exactly 25 left* needs no rule of its own: listed before the miner the worker sees 26 and leaves if it can, listed after it it sees 25 and stays. `SeenAtItsTurnTest` has the smallest case: `fix-p0-q25-top-a` and `-b`, loop 220, everything alike but the list, and SC2 decides differently.
- *A patch without a worker, open (#902).* In 20 cases a worker leaves although the miner has 25 loops or fewer left. In all of them no worker at all belongs to some other patch; one that was mined and then left by its workers counts as such. But that is no rule: with 3 workers on its own patch, itself counted, SC2 leaves 18 times and stays 51 times; with any other number it leaves 2 times (`aband-chain-q20-bot-a` L281, `clean-chain-q10-top-b` L237) and stays 42 times ("against a patch without a worker"). What decides is not known. It is not a difference of 3 workers: with 4 against 1 SC2 always stays ("4 against 1").
- *Against the rule for two or more,* open: `production-ramp-36w-top-a` L5035, SC2 stays.
- *A recording that begins in the middle of a game* does not say who was sent on before its first row. A decision that hangs on it is not counted.

**Which patch it goes to.** Of the acceptable patches, the first of these steps that tells two apart decides:

1. An empty dock before one with a nearly finished worker, whatever the distance ("choice: empty dock first"). Against it, open: `production-ramp-36w-bot-a` L2232.
2. A patch not mined just before, before one that was ("choice: not mined just before"). Shown for patches mined up to 93 loops before. How much longer SC2 remembers is undecided: only recordings with a live enemy have such a case (#854). In steady mining every patch was mined just before, so this matters only while the workers spread out.
3. The lowest whole number of tiles from the worker to the *centre* of the patch ("choice: whole number"). A patch with a blocked line counts at least one more ("choice: clear before blocked", "choice: blocked counts one more").
4. A scan of the map: rows two tiles high by y, then by x, the lowest first ("choice: scan of the map"). Seen on one map only (#854).

A line is *blocked* when it goes through the footprint of a patch, the worker's own too, and comes out on open ground before the target. A line that goes from a footprint straight into the target is clear (`LineToPatchTest`). Only patches are looked at, in the emulator and in the count; whether the nexus or a geyser blocks a line too has not been asked.

**How much a blocked line counts is not known (#927).** It has a part in every wrong pick of the sweeps (idea "rules"). On the bottom base nothing speaks against one fixed rank for each position. On the top base 24 of 71 ranks contradict it ("choice: one rank, top base"), 23 of them only between two launches ("choice: no one rank, between two launches"), so no rule by position can hold there. Within a game the pick changes mostly when a building is removed: 11 of 24 removals, 2 of 130 other steps ("a building removed: ...", "no building removed: ..."). SC2's own map of walkable ground cannot be read through the API.

**No acceptable patch left.** A worker that finds two or more at the dock then goes to the patch with the fewest workers, those at the dock and those sent there counted alike ("nothing acceptable: fewest workers"). Workers on their usual way there or at the nexus do not count. Of patches with equally many it takes the nearest, by steps 3 and 4 ("nothing acceptable: the nearest of them"). Whether a patch mined just before comes last here too is undecided: no leave tells. Smallest case: `NothingAcceptableLeftTest`.

**Several workers sent on in one loop.** SC2 handles them one after another, and each sees where those before it were sent, so no two go to one patch ("together: two patches"). The one the unit list names first comes first. Which worker gets which patch therefore does not follow from the places: from the same situation each worker gets the same patch again in 46 cases and not in 43 ("together: the same worker to the same patch"). Smallest case: `TwoSentOnInOneLoopTest`.

**Recording traps.** Always record order targets (`HarvestGatherOrderTraceProfilerTest`, `SustainedMiningOrderTraceProfilerTest`) and never infer a worker's patch from positions. Use one trial per launch: a probe pulled off with a MOVE order seemed to change later decisions. That was seen with a live enemy only and is undecided.

**EM as built** (`WorkerSimulation.evaluateArrival` and what calls it)

- *Same as SC2:* when the order changes, the next trip, the four rows of the table (`WorkerSimulation.landed`, `loopsLeft`, `buildPatchInfos`), the choice of patch but for the two numbers below, and the patch that is free on the loop of the cargo (`NextHarvestTest`). A worker sent on takes its first step on the loop after its arrival; one that need not walk mines from the second loop on.
- *The order of the workers* is not SC2's: the emulator shuffles them on every loop. How SC2 makes its list out of the seed is not known (§1b, #857). Given the recorded order (`WorkerSimulation.turnOrder`) it decides as SC2 does (`SeenAtItsTurnTest`).
- *Not in the emulator:* the 20 leaves for a patch without a worker, because the condition is not known.
- *Two numbers are not SC2's own.* A mined patch is remembered for 170 loops: any number from 94 to 189 gives the same picks in the sweeps. A blocked line counts one more: that is only the least it can count (`LineToPatch`).
- *Start:* 12 workers on SC2's 12 tiles, all sent to P4 on loop 0 (`GameStartTest`).
- *New workers* appear at another place than in SC2 (rung 1k). SC2: (127.38, 47.34) on the bottom base and (126.63, 161.41) on the top base, within a few fp, and the one is not the mirror image of the other ("a new worker appears"). The emulator's place on the top base is about 0.2 tiles beside it, in runs with SC2's own build times 0.84 tiles, at (127.38, 161.79) (§16).
- *How often it differs from SC2* on recorded arrivals: `ArrivalDecisionTest` counts it, and `profiler/arrival-differences-noenemy.txt` names every case. Each worker is judged alone, as it sees the others at its turn (`RecordedTurns`). "Not known" there means that the recording lacks SC2's order, ends before it shows how long a miner still needed, or begins while somebody is on the way, and more than one decision is possible. Nearly all wrong patches have a blocked line; what is known of them: `docs/sc2-worker-ladder.md`, rung 3.
- *Settings that do nothing:* §19.

#### Hard Gates — Violation = Stop and Revert

**Gate 1 — SC2 data before geometry changes.** Never change dock, deposit, or interaction geometry without SC2's per-loop positions at the affected heading angles.

**Gate 2 — No exact loop is lost.** `RecordedWalkReplayTest`, `LiveWorkerCycleTest` and `PathFinderScriptTest` stay green, and `profiler/walk-differences-noenemy.txt` gets no longer; only a new recording may add a line. One worker stays exact on all 8 patches.

**Gate 3 — No regression at any saturation level.** `ArrivalDecisionTest` (`profiler/arrival-differences-noenemy.txt`) and `DualRunCalibrationTest#mineralsAtTheLastTick` compare what is checked against SC2. A regression at any level is a hard stop: diagnose before committing.

**Gate 4 — Path first, timing second.** Positions must match SC2 before walk distances, cycle lengths or income are compared. A right total from a wrong route is coincidence.

#### Settled rules and the tests that hold them

**`docs/sc2-worker-ladder.md`** says what is worked on, in which order, with the use cases of every rung, the decisions, the open questions and the issues. The rung numbers in this document are the ones there.

Nothing counts as settled without a row here. `SettledRulesTest` fails the build when a row names a test or a recording that does not exist, when the recording had a live enemy, when the test is not part of the default suite, or when a closed rung of the ladder has no row. *Held* means: SC2's recording and the emulator's own code give the same answer, and changing the rule on purpose turns the test red. *Open* means they are not equal yet, and every loop or decision that differs is listed. No test here allows a tolerance: `SettledRulesTest` also fails when one of them uses a limit or a closeness, and when a limit is added to any other emulator or playbook test (`limits-left.txt` holds the old ones).

| Rung | Rule | State | Test | Recordings |
|---|---|---|---|---|
| 1a | A walk ends on the first loop inside the outline: footprint plus 0.375 | Held: ±1 fp is noticed | `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy` | every walk recorded without an enemy |
| 1a | The worker steers for the centre of the patch or nexus, not for a point on its edge | Held: 1 fp beside it is noticed | `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy`, `PathFinderTest#steersAndStepsAsTheScriptOnEveryRecordedLoop` | every walk recorded without an enemy |
| 1b | Lands on the deposit point in one loop, steps out in the next | Held | `LiveWorkerCycleTest#depositPointIsReachedBeforeTheFirstStepOut` | `noenemy/one-worker-p1-top-a` |
| 1b | The nexus outline has its corners cut by 1.5 | Held: ±1 fp is noticed | `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy` | every walk recorded without an enemy |
| 1c | Whole cycles of a lone worker | Held: cycle lengths equal SC2 and every loop is at SC2's exact position, on all 8 patches of both bases | `LiveWorkerCycleTest#cycleLengthsEqualSC2`, `LiveWorkerCycleTest#loopsAtSC2sExactPosition` | `noenemy/one-worker-p*` |
| 1c | Cargo 46 loops after landing, next step 54 loops after landing | Held | `LiveWorkerCycleTest#getsTheCargoOnSC2sLoop`, `LiveWorkerCycleTest#standsAtThePatchAsLongAsSC2` | `noenemy/one-worker-p*` |
| 2a | A patch is free on the loop the cargo appears; who landed first mines next; the miner stands 8 loops longer | Held: one loop later is noticed | `NextHarvestTest#aPatchIsFreeOnTheLoopTheCargoAppears`, `NextHarvestTest#theMinerStandsEightLoopsWithItsCargo`, `RecordingScriptsTest#sc2DecidesAsWritten` | `noenemy/start-12w-*` |
| 2a | A worker sent on makes its first step on the loop after its arrival, from rest however fast it came; one that need not walk mines one loop later | Held | `NextHarvestTest#aWorkerSentOnStepsOnTheLoopAfterItsArrival`, `NextHarvestTest#aWorkerSentOnWalksAsInTheRecording`, `GameStartTest#afterTheFirstWalkMostWorkersAreExactAndTheOthersGoElsewhere` | `noenemy/start-12w-*`, `noenemy/p3-right-26-top-a` |
| 3 | A line to a patch is blocked when it goes through the footprint of a patch, the worker's own too, and comes out on open ground before the target | Held for the emulator and counted in SC2: clear before blocked at the same whole number 315 to 0. How much a blocked line counts is not known | `LineToPatchTest#theWorkersOwnPatchBlocksToo`, `LineToPatchTest#aLineThatLeavesAFootprintStraightIntoTheTargetIsClear`, `LineToPatchTest#aLineThatComesOutOnOpenGroundBeforeTheTargetIsBlocked`, `ArrivalDecisionTest#emDecisionMatchesSC2ArrivalsWithoutAnEnemy`, `RecordingScriptsTest#sc2DecidesAsWritten` | `noenemy/sweep-*` |
| 1d | Top speed 720, acceleration 40, heading blend 16:15, normalise bit by bit, turning at once within 1536 fp of a corner point | Held: every recorded one-worker step to the 8 patches is exact | `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy` | every walk recorded without an enemy |
| 1e | A line nearer than 0.25 to a neighbour patch is not walked. SC2 shifts the line sideways by 0.25, in whole fp rounded down, and asks on which side the corner is | Held: 0.07 fp is noticed | `LineClearanceTest#tooCloseExactlyWhereSc2KeepsTheCornerPoint`, `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy` | every walk recorded without an enemy |
| 1j | While walking, the worker looks along its line again. If it now comes within 1024 fp of a footprint, it chooses its route anew | Held | `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy` | every walk recorded without an enemy |
| 1j | Patches and the own nexus are gone round by the points on the mesh edges that leave their corners, rounded down on the map's axes | Held; of the nexus only the upper right corner is on record | `PathFinderTest#steersAndStepsAsTheScriptOnEveryRecordedLoop`, `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy` | every walk recorded without an enemy |
| 1e | A moving worker drops the point when it is not farther away than its last step was long | Held | `LoneWalkTest#letsGoOfACornerPointNotFartherThanItsLastStep`, `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy` | every walk recorded without an enemy |
| 1e, 1o | Only the last point of a path is let go of early: once the line to the target's centre is clear, or within 1024 fp with a new search | Held | `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy`, `LoneWalkTest#aPointBesideACornerIsLetGoWhenTheLineToTheCentreIsClear` | every walk recorded without an enemy |
| 1f | The 12 start positions | Held | `GameStartTest#workersStandWhereSC2PutsThem` | `noenemy/start-12w-*` |
| 1f | All 12 are sent to P4 on loop 0 and leave on loop 1 | Held | `GameStartTest#allAreSentToP4AndLeaveOnLoop1` | `noenemy/start-12w-*` |
| 1f | Two launches from one base are the same on all 500 loops, for all 12 workers | SC2 only | `GameStartTest#twoLaunchesAreTheSame` | `noenemy/start-12w-*` |
| 1f | The first walk of each of the 12 | Held: every loop of all 12 on both bases | `GameStartTest#loopsOfTheFirstWalkAtSC2sExactPosition` | `noenemy/start-12w-*` |
| 1g | Brakes when position + velocity * n / 2 is inside the outline | Held: 1/256 fp per loop is noticed | `BrakeDecisionTest#brakesOnTheSameLoopsAsSC2`, `LoneWalkTest#brakesWhenTheStoppingPointIsInsideTheOutline`, `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy` | every walk recorded without an enemy |
| 1h | A line that reaches the target exactly 0.25 from a neighbour's corner is not walked | Held | `LoneWalkTest#goesRoundACornerAtExactlyAQuarterTile`, `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy` | `noenemy/lone-s30-p4-*` |
| 1h | A worker among 12 walks as it does alone, and a second launch is the same | SC2 only | `LoneWalkTest#amongTwelveItWalksAsItDoesAlone`, `LoneWalkTest#aSecondLaunchIsTheSame` | `noenemy/lone-s30-p4-*`, `noenemy/start-12w-*` |
| 1i | The route is chosen by the whole line to the centre of the patch | Held | `LoneWalkTest#theLineIsMeasuredToTheCentreOfThePatch`, `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy` | every walk recorded without an enemy |
| 1i | The diagonal point, 906 fp beside and past a corner on the edge of the target. No rule of its own: the path finder gives it, this is a check of it | Held: ±1 fp is noticed | `LoneWalkTest#goesRoundACornerAtExactlyAQuarterTile`, `LoneWalkTest#loopsAtSC2sExactPosition`, `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy` | `noenemy/lone-s30-p4-*`, `noenemy/corner-s*` |
| 1m | The walk is the same in every set-up: with terrain, with the physics engine, and in the whole game with both. No NavMesh for mining at the worker's own base | Held: every loop of a lone worker to all 8 patches of both bases; the 12-worker start equals the worker code alone. Putting the NavMesh back turns P5 and the start on the bottom base red | `OneWorkerEverySetUpTest#withThePhysicsEngine`, `OneWorkerEverySetUpTest#withTerrain`, `OneWorkerEverySetUpTest#inTheWholeGame`, `GameStartTest#theWholeGameWalksAsTheWorkerCodeAlone` | `noenemy/one-worker-p*`, `noenemy/start-12w-*` |
| 1o | SC2's path finder: mesh, search, funnel, smoothing, four walking rules; how a worker starts that is sent on. The game code and the script steer and step alike on every recorded loop | Held for the way it stands in the script; the walks still wrong are open in rung 1p, every walk that is not exact is listed with its fault in `path-finder-open.txt` | `PathFinderScriptTest#everyFindingHoldsAndNoWalkIsLost`, `PathFinderTest#steersAndStepsAsTheScriptOnEveryRecordedLoop` | every recording without an opponent; of `noenemy/` those in `path-finder-recordings.txt` |
| 1o | SC2 made the footprints in one order on every launch; it cuts the mesh in that order; from the same place it always goes the same way; where it changes from one way round a patch to the other; where it lets go of P4's points; where four corner points lie to the fp | SC2 only | `PathFinderScriptTest#everyFindingHoldsAndNoWalkIsLost` | every recording without an opponent; of `noenemy/` those in `path-finder-recordings.txt` |
| 1n | No recording used as evidence has a live enemy, each has the base, patches, workers and loops it should have, and what is left of the enemy has no effect: launches against different races are the same on every loop | SC2 only | `RecordingScriptsTest#theRecordingsAreInOrder` | every recording in `path-finder-recordings.txt` |
| 2 | An order changes only on arrival at a taken dock; the next trip goes to the patch mined last; each worker sees the others as they stand at its own turn, and by that it stays or leaves; a harvest broken off keeps nothing; P0, P1, P2 and P4 hold 1800 minerals, the others 900 | SC2 only | `RecordingScriptsTest#sc2DecidesAsWritten` | every recording in `path-finder-recordings.txt` |
| 2 | A worker sees the others as they stand at its own turn: who mines with 25 loops left or fewer, or has not begun, is waited for; who has finished is not there | Held, on SC2's places. The order of the turns is given to the emulator | `SeenAtItsTurnTest#with25LeftItStaysWhenTheMinerWasHandledBefore`, `SeenAtItsTurnTest#with25LeftItLeavesWhenTheMinerComesAfter`, `SeenAtItsTurnTest#aMinerThatHasFinishedIsNotThereAnyMore`, `SeenAtItsTurnTest#oneThatHasNotBegunIsWaitedFor` | `noenemy/fix-p0-q25-top-a`, `noenemy/fix-p0-q25-top-b`, `noenemy/ctl-unq-w1-c-bot-b`, `noenemy/ctl-unq-w1-c-top-b` |
| 2 | Stay or leave at a taken dock | Open: every arrival that differs is listed, 22 of 12790; 72 are not known | `ArrivalDecisionTest#emDecisionMatchesSC2ArrivalsWithoutAnEnemy` | every recording with orders and without an enemy |
| 2 | Which patch it goes to | Open: the emulator picks another patch on 161 of 4455 choices outside the sweeps, nearly always a blocked line; 242 more are not known. Every one is listed | `ArrivalDecisionTest#emDecisionMatchesSC2ArrivalsWithoutAnEnemy` | every recording with orders and without an enemy |
| 2 | With 25 loops or fewer left and a patch without any worker SC2 stays or leaves, both with 3 on its own patch and with other numbers; with 4 on its own and 1 on another it always stays. So neither "3 against none" nor a difference of 3 is the rule | SC2 only | `RecordingScriptsTest#sc2DecidesAsWritten` | every recording in `path-finder-recordings.txt` |
| 2 | On the top base another patch is taken from the same place after a building was removed, in 11 of 24 cases, otherwise in 2 of 130. On the bottom base never (0 of 154). Why is not known | SC2 only | `RecordingScriptsTest#sc2DecidesAsWritten` | every recording in `path-finder-recordings.txt` |
| 1k | A new worker appears at (127.38, 47.34) on the bottom base and (126.63, 161.41) on the top base, or up to 13 fp beside it. The emulator puts it elsewhere | SC2 only | `RecordingScriptsTest#sc2DecidesAsWritten` | every recording in `path-finder-recordings.txt` |
| 13 | Eight kinds of army units: top speed, how near two of them come, and that they have full speed at once; a miner walks through a standing worker | SC2 only | `RecordingScriptsTest#otherUnitsInSC2AreAsWritten` | `../calibration/cal-army-*`, `../calibration/cal-worker-collision-obstacle` |
| 3 | One order for five workers and five single orders give the same game; 24 workers made at once end with 2 to 4 on each patch | SC2 only | `RecordingScriptsTest#otherUnitsInSC2AreAsWritten` | `noenemy/group-5w-p0-bot-a`, `noenemy/gate1-5w-p0-bot-a`, `noenemy/clean-24w-*` |
| 1b | The cargo goes and the player's minerals grow on the loop after the landing at the nexus | Held | `LiveWorkerCycleTest#paysOnTheLoopAfterTheLanding`; SC2's side: `RecordingScriptsTest#sc2DecidesAsWritten` | every recording in `path-finder-recordings.txt`; the minerals `noenemy/interrupt-*` only |
| 1b | At the nexus the facing turns on 3 loops, that of the drop and the next two. 10249 drops, 2 against it: our recorder gave another order in the turn. The walk does not hang on it | SC2 only | `RecordingScriptsTest#sc2DecidesAsWritten` | every recording in `path-finder-recordings.txt` that has the facing |
| 3 | The mean walks with 8, 12, 16, 24 and 36 workers, how many are sent on during a trip, and that a trip without that is never longer than 3.62 tiles | SC2 only | `RecordingScriptsTest#sc2DecidesAsWritten` | every recording in `path-finder-recordings.txt` |

**What the rows prove, and what not.** *Held* rows are shown for one kind of worker (Probe) on one map, both bases. The walks that are not exact are listed in `walk-differences-noenemy.txt`; how many there are says `docs/sc2-worker-ladder.md`, "Where we are". A recording of `noenemy/` counts once `path-finder-recordings.txt` names it.

#### Findings that no test holds

Called measured somewhere in this document, but nothing turns red when they are wrong. Do not build on one before it is held.

| Finding | Where | Why there is no test | What it needs |
|---|---|---|---|
| How long SC2 remembers that a patch was mined, beyond 93 loops | §0 "Auto-mining contention" | No choice without an enemy has a patch mined 94 to 175 loops before. "151 to 189" was counted with a live enemy. That the sweeps cannot tell is held: 94, 170 and 189 loops give 266 wrong picks, 80 gives 358, 200 gives 278 (`decision-facts.py`, `IDEAS`) | A recording made for it, #854 |
| A worker that lands where others wait but nobody mines (the miner was taken off) decides like any other | §0 | An assumption: it follows from the rules, no recording shows it. The emulator does it so (`WorkerSimulation.landed`) | A recording |
| A mined-out patch does not block a line | §0 | An assumption of the emulator (`LineToPatchTest#aPatchThatIsMinedOutDoesNotBlock`); no recording without an enemy shows a patch at 0 minerals | A recording, rung 6 |
| Which random numbers make SC2's order of its workers | §1b | Found on 2026-12-30; the table and one game's list are held, see §1b. Not held: these counts, made by hand. Of 314 decisions that are "not known" 301 lie in recordings without the order, 264 of them in 150 games whose seed is known | Those games recorded again with the list, and for foretelling without a recording the start number, #938; the pairs of draws, #934 |
| The rule of the list with every unit in it; the snapshots on loops 0 to 2; where new units come into it | §1b | The four recordings that list every unit are 6 MB each and lie in `.notes`, not in the repo. For workers and patches the rule is held | A smaller file made from them, #857 |
| What a worker does when its patch runs out while it waits or walks there | §0 | Not recorded in SC2. That the emulator's worker mines the empty patch for a whole harvest is pinned as a fault (`NextHarvestTest#aWorkerMinesAnEmptyPatchForAWholeHarvest`) | A recording, rung 6 |
| 32 loops inside a geyser, geyser distances, 1044 or 1204 gas with 6 workers | §4 | In every recording the gas building stands beside the geyser, not on it, so the way is too long | New recordings, rung 1l |
| Who mines next when the miner dies or is taken off: the one that landed first, as at a normal handover | §0 | The emulator does it (`NextHarvestTest#whoLandedFirstMinesNextWhenTheMinerDies`); for SC2 only the normal handover is counted | A count on `rebalance-kill1of4-*`; with two waiting probably a new recording, rung 6 |
| Standing time of a MULE; its cargo of 25 | §4 | The time was fitted to one total, the cargo is from SC2's data; the test compares the emulator with itself | A recording, rung 10 |
| A probe pulled off by a MOVE order changes later decisions at the patches it was tied to | §0 "Auto-mining contention" | Seen with a live enemy only (`arrive-unq-p0`, `timed-unq-a`): undecided. One trial per launch avoids the question | A recording, if ever needed |
| SC2 creates the 12 workers of the start in the order given in "Rule for the start of the game" | §0 | Seen in all four recordings `start-12w-*` by the tags; the test holds the places, not the order | A line in `GameStartTest` |
| Speeds and radii of the units that are not recorded; train, build and upgrade times; health; energy; sight | §2b, §7 to §12 | Taken from SC2's data or from replays, not from a controlled recording. The two calibration tests for times assert only that there is a result | Recordings, #918, #862 and #913 |
| Light, armoured and the like for each unit; combat values | §11, §12 | Its test runs with `-Preport` only; no source for the combat values | Not on the ladder |
| SC2 reports its rates every 160 loops | §14 | `RateCadenceDiagnosticTest` runs with `-Pdiagnostic` only | Rung 11 |
| The same seed gives the same game, start base and enemy's race | §1b | Seen in three launches; they are not in the repo | Two launches with one seed kept as recordings, #857 |
| The list rule with every unit in the list | §1b | The recordings lie in `.notes` | With #857 |
| A worker at a nearly empty patch needs the full time and gets min(5, what is left) | §3 | An assumption of the emulator | A recording, rung 6 |
| Walks round a building that stands in the way | `docs/sc2-path-finder.md` | Recorded without an enemy (`noenemy/mineral-obstacle-routing-*`, `noenemy/nexus-obstacle-routing-*`), not replayed | Rung 8 |
| SC2 moves no worker to a new base by itself | §14 | Seen in one recording, `cal-expansion-transfer` | Rung 11 |
| The first delivery of a new worker | §17 | A count, two launches | Rung 1k |
| The steps of a turn: 62.5, 57.4, 57.6 degrees | §22 | Read off by hand; that it takes 3 loops is held | Rung 13 |
| Corner points on the slanted sides of the nexus | `docs/sc2-path-finder.md` | Only the two walks round the nexus to open ground touch them, and no script replays those: walks D and E of `docs/sc2-mesh-question.md`, `noenemy/nexus-obstacle-routing-bot-a` | Rung 8, no new recording |
| For a push only the end of the step counts; a probe created too near is put at the same place; other probes change nothing | `docs/sc2-path-finder.md` | Read off once; `corner-pushes.txt` holds the ends, not where they came from | A check on the `push-*` recordings |
| What SC2 does with a step that ends inside a footprint, with a push off a slanted side of the nexus or off a geyser, and off two footprints at once. The push off the nexus's flat sides is on record (#935) | `docs/sc2-path-finder.md` | Not on record | A recording, rung 8 |
| Whether a line that ends exactly 1024 fp from a footprint is free, and whether the last point is let go of below or at 1024 fp | `docs/sc2-path-finder.md` | Five loops are decided by the limit: SC2 keeps points 1023.936, 1024.056, 1024.129 and 1024.500 fp away; in `clean-24w-early-seed1-top-a` it lets go of one 1024.178 fp away, the only one of the five right after a push. No form of the distance parts them (dead ends, rows 69 to 72, #935) | Whether SC2 lets go after a pushed step: the walks of the faults "P" and "P2 point", #935 |
| The totals of gas | §4, `docs/calibration-catalogue.md` | Printed, not asserted | Rungs 1l and 11 |

#### What holds our own tools

No rules of SC2, but the evidence above rests on them:

- *The emulator repeats itself* (#843): two fresh games in one JVM are the same on every loop, and a mesh built twice has its triangles in the same order. `TwoFreshGamesTest`; with the old fault put back it turns red.
- *A recorder writes no file when an enemy lives on:* a unit seen on a third loop (the kill takes two), a second town hall, or nothing seen at all. `EnemyWatchTest`.

**Shown by breaking them.** `profiler/break-rules.py` changes each rule in the game code by the smallest amount and runs only tests that read recordings without an enemy. All but one turn a test red. The one is an *assumption*, not a rule: whether a line that *ends* exactly 1024 fp from a footprint is walked. No recorded line does. (A line that *passes* a corner at the limit is another thing, and held.)

#### A live opponent changes our recordings

Every game is played against SC2's computer player. While it lives, our workers take other ways: from about loop 898 on some games show other first steps home from P6, and two launches of the 12-worker start part on loop 47. Without it two launches of the start are equal on all 500 loops (`GameStartTest#twoLaunchesAreTheSame`), and from the same place SC2 always goes the same way (`path-finder-facts.py`, "same way"). How the opponent does it is not known and need not be: no recording with one is used. What the recorders do about it: "No live enemy in a recording" above.

**What is left of the enemy has no effect.** One town hall stays, or the game would end. It trains one unit from the minerals it starts with, a probe or SCV at loop 290, an egg at about 245, later larvae. SC2 carries a kill out one loop later, so such a unit is seen on two loops. Launches against different races, where that happens on different loops, are equal on every loop. Launches of one set-up do part, but always before loop 239, when no such unit has been there yet: then the order of the units decides who is first at a dock. Held by `check-recordings.py`; the recorders list each enemy unit with its loops (`enemyKilled`) and write no file when one is there for longer (`EnemyWatch`).

#### Moved to files of their own (#928)

- **Corner points, path finder, nobody nearer than 1024 fp:** `docs/sc2-path-finder.md`.
- **Every idea that failed:** `docs/sc2-dead-ends.md`. Look there before trying one.
- **The log of the path finder, chunk by chunk:** `docs/benchmarks/sc2-path-finder-log.md`, history only.

### Recording SC2 Baselines

**The rules.**

- *Always with `-Psc2`.* The profile removes the enemy and points to the engine that still serves the API. A recording with a live enemy is no evidence, at any loop.
- *Always with a seed:* `-Dstarcraft.sc2.random-seed=N`. Without one a recorder does not start (`docs/protocols/sc2-recordings-need-a-known-seed.md`).
- *Name one method.* A whole recorder class overwrites every file it makes.
- *Afterwards:* `check-recordings.py --all`, commit, `compare-walks.py --ideas`, then `--pin`, `index-recordings.py`.

```bash
# Recorders are tagged @Tag("sc2") and run with this profile only.
mvn test -Psc2 -pl quarkmind-sc2 -Dstarcraft.sc2.random-seed=1 -Dtest=WorkerPhysicsProfilerTest#profileDebugCreate1w
```

Which recorder records what: `docs/guides/test-catalog.md`. The profiler recorders write to `src/test/resources/profiler/noenemy/` and refuse when an enemy lives on (`ProfilerRecordingWriter`, `EnemyWatch`). The exception is `PatchToPatchWalkProfilerTest`: it writes to `profiler/` itself and notes `opponentRemoved`, but does not look for a living enemy.

**The engine.** The retail builds from Base98310 on have no working API on macOS (s2client-proto#214): the binary ends at once with code 1. The recorders use the engine Base96883 at `~/.quarkmind/sc2-96883/`; the profile sets `starcraft.sc2.executable-path` to it, and `-Dstarcraft.sc2.executable-path=...` overrides that. Only when no path is set does `QuarkusSC2Transport.connect()` read `~/Library/Application Support/Blizzard/StarCraft II/ExecuteInfo.txt`. It starts the binary itself (`-listen 127.0.0.1 -port 8168 -displayMode 0`) and connects by WebSocket: do not start Battle.net. Maps lie in `~/.quarkmind/maps/` (`TorchesAIE_v4.SC2Map`). The binary is x86_64, so Apple Silicon needs Rosetta 2.

**If `~/.quarkmind/sc2-96883/` does not exist, build it again:**

```bash
# 1. Install mpsc2 in a temporary venv
python3 -m venv /tmp/mpsc2-env
/tmp/mpsc2-env/bin/pip install https://github.com/devindeng94/mpsc2/releases/download/v0.3.4a1/mpsc2-0.3.4a1-py3-none-any.whl

# 2. Patch compat_engine.py for the current retail build (mpsc2 was written for Base98310)
#    In /tmp/mpsc2-env/lib/python3.*/site-packages/mpsc2/compat_engine.py:
#    - Change SOURCE_BUILD to match your Versions/BaseXXXXX directory number
#    - Update SOURCE_SHA256 to: python3 -c "import hashlib; from pathlib import Path; print(hashlib.sha256(Path('/Applications/StarCraft II/Versions/BaseXXXXX/SC2.app/Contents/MacOS/SC2').read_bytes()).hexdigest())"
#    - Line ~174: change `!= '5.0.17.98310'` to `.startswith('5.0.17.')` (or match your .build.info version)
#    - In the verify() function (~line 213): add `if 'download' in item: return` as the first line

# 3. Prepare the compatibility engine
/tmp/mpsc2-env/bin/python -m mpsc2 prepare-macos-compat \
  --installation "/Applications/StarCraft II" \
  --destination ~/.quarkmind/sc2-96883
```

---

## Resolved Issues — Quick Scan

Solved. Look here before working on one of these again. Ideas that failed: `docs/sc2-dead-ends.md`.

| What you see | What it was | Read | Held by |
|---|---|---|---|
| The first 12 workers cost minerals | The cost of units that are there at the start was booked (#751) | §8 | – |
| A worker speeds up or brakes 1.4 times too slowly | Acceleration goes with the square of the game speed: ×1.96, not ×1.4 (#585, #768) | §1 | `LiveWorkerCycleTest` |
| A lone worker's cycle is 1 or 2 loops off, brakes early or late, a step is 1 fp off | A fitted stop, a dock point or another rounding in place of SC2's rules (#895) | §0 "How SC2 takes one step" | `RecordedWalkReplayTest` |
| Phase lengths that fit a cycle or a total only when tuned | A constant that makes up for a wrong route | §3 "Phases of a harvest" | `LiveWorkerCycleTest` |
| Two recordings of one scenario differ | A live enemy, or another seed (#895, #857) | §0 "A live opponent changes our recordings", §1b | `RecordingScriptsTest` |
| The 12 workers start one after the other | A made-up delay for a single place to appear (#895) | §0, rung 1f | `GameStartTest` |
| With the physics engine or the map, workers walk differently or never mine | Workers were bodies of the engine, and a NavMesh path lay over the route (#897) | §0, rung 1m | `OneWorkerEverySetUpTest` |
| Walks get longer with more workers, as if workers got in each other's way | Workers do not collide. They are sent on from a taken dock (#826) | §15, §0 "Auto-mining contention" | `RecordingScriptsTest#sc2DecidesAsWritten` |
| The emulator earns too little with 23 and more workers | A lock on the patch after its miner has left. SC2 has none (#924) | §3 | `NextHarvestTest` |
| Two fresh games in one JVM differ | The order of an `IdentityHashMap` (#843) | §1b | `TwoFreshGamesTest` |
| New workers appear 5.6 tiles from the nexus centre | The offset was added twice (#861) | §16 "Place where new workers appear" | – |
| Workers met buildings and patches as circles | They have footprints in tiles, not radii (#733). With the physics engine on, army units still meet every building as a circle (§2b) | §13 | – |
| Army units stick at the edges of buildings | The NavMesh ends at tile centres, not at tile edges (#842) | §2b "Walls and footprints" | – |
| Zerg replays vanish from an accuracy run without a word | The replay starts without the larvae, the emulator with them; the exception was swallowed (#860) | – | – |

## Current Accuracy

What is measured, by which test, and what the test pins. Nothing here is tuned. A difference is an open gap, not an accepted result.

| What | Test | Pinned today |
|---|---|---|
| Walks under one order | `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy` | 13895 of 13988 exact on every loop; the other 93 stand in `walk-differences-noenemy.txt` |
| One worker alone, whole cycles | `LiveWorkerCycleTest` | exact on all 8 patches of both bases |
| Stay or leave at a taken dock | `ArrivalDecisionTest#emDecisionMatchesSC2ArrivalsWithoutAnEnemy` | 22 of 12790 differ, 72 more are not known; listed in `arrival-differences-noenemy.txt` |
| Which patch a worker is sent on to | the same | 161 of 4455 differ, 242 more are not known |
| Whole games from the first loop, in SC2's order of handling | `WholeGameTest#theFirstLoopThatDiffers` | 8 workers, both bases, loops 47 to 845: every worker on SC2's place on every loop, 6392 of 6392 each, with cargo and without as SC2's. 12 workers from mid-game on, bottom base, loops 2203 to 3300: 13176 of 13176. 16 workers, two launches on each base, loops 47 to 1145: three games equal, 17584 of 17584 places each. The fourth and those with 23, 24 and 36 workers differ from some loop on, ladder, table "Whole games" |
| Every fault of every game up to its last loop, whoever goes wrong being put right | `WholeGameFaultsTest` | 32 games and 220 short scenes, 202 and 30 faults, each with a name: `whole-game-faults.txt`, with the reason why the other 619 recordings are left out. The lists of single decisions and walks have the same ones, each as often; only the games show who mines first, three cargos on another loop and six faults that follow from another worker's on the same loop. What they cost: ladder, table "What the faults cost" |
| The start with 12 workers, in SC2's order of handling | `GameStartTest#afterTheFirstWalkMostWorkersAreExactAndTheOthersGoElsewhere` | equal on 6000 of 6000 worker loops (bottom base) and 5547 of 6000 (top base: one worker goes round P6 the other way, rung 1p) |
| The same in the emulator's own order | `GameStartTest#whoOfTwoThatLandTogetherIsSentOnHangsOnTheSeed` | those numbers or 5094, by the seed |
| Minerals of 12 workers, tick by tick | `DualRunCalibrationTest#mineralsInTheFirst40Ticks` | all 40 ticks equal with the emulator's seed 42; with most other seeds one tick differs (#857) |
| Minerals after 304 ticks | `DualRunCalibrationTest#mineralsAtTheLastTick` | the table below |

**Minerals after 304 ticks**, the same with the physics engine off and on:

| Playbook | Workers at the end | SC2 | Emulator | Difference |
|---|---|---|---|---|
| 4w | 4 | 1165 | 1165 | 0 |
| 6w | 6 | 1735 | 1750 | +0.9% |
| 8w | 8 | 2315 | 2275 | −1.7% |
| 10w | 10 | 2860 | 2875 | +0.5% |
| 12w Protoss | 12 | 3415 | 3415 | 0 |
| 12w Terran | 12 | 3415 | 3415 | 0 |
| 12w Zerg | 12 | 3460 | 3410 | −1.4% |
| 16w | 23 | 4345 | 4590 | +5.6% |
| 24w | 31 | 4065 | 4260 | +4.8% |
| 32w | 36 | 3725 | 3785 | +1.6% |
| 40w | 36 | 3705 | 3285 | −11.3% |
| MULE (`cal-mule-isolation`) | 36 and a MULE | 3555 | 3475 | −2.3% |

- *The MULE* lands on the town hall's edge, 0.375 tiles out towards the minerals (`WorkerSimulation.rallySpawnPos`). That is an assumption: SC2's place is not recorded (#939). Before #935 it started inside the Orbital Command and gave 3560, right for the wrong reason. The town hall now pushes a worker on its way to a patch, and that held the MULE there.
- *How to read it.* Go by the workers at the end, not by the name of the playbook. Equal totals can hide errors that cancel each other. The totals are those of one seed of the emulator's shuffle: over the seeds 42 to 49 the rows with 23 and more workers spread by 15 to 30 minerals, the one with the MULE by 60 (3475 to 3535, mean 3514), so a smaller step says nothing. The rows with 4, 8, 10 and 12 Protoss or Terran workers are the same with all eight seeds.
- *Open:* why the emulator earns too much with 23 and 31 workers; why 32w and 40w, both with 36 workers at the end, differ by 500 in the emulator and by 20 in SC2 (lead: the course of production or the choice of patch, not the walk); why 12w Zerg is lower. Rungs 2 to 4 and 11.

**Printed, not pinned.** No number is given here, because nothing turns red when it changes:

| What | Test | What it can tell |
|---|---|---|
| Minerals and gas with SC2's own build times, one and two bases | the four `pinned*` tests of `DualRunCalibrationTest`; they assert nothing | One base: production with probes only. The two-base runs say little about walks: SC2's second town hall stands 10 to 12 tiles from the nearest patch, at no mineral line, while the emulator gives it the patches within 12 tiles or makes some up. Rung 11 |
| Gas with 3 and 6 workers | `DualRunCalibrationTest#totalsAtTheLastTick` (`-Pdiagnostic`) | Nothing yet: in every recording the gas building stands beside its geyser (§4) |
| Mean walk to the patch by number of workers | `WalkDistanceInstrumentationTest#walkDistanceProfile_torchesAIE` (`-Pdiagnostic`) | Not like for like: other starting places and another stretch of time than SC2's. SC2's own means are in §0, held by `decision-facts.py`, "mean walk as in the table" |

**Confidence levels** used in the tables below:

- **Exact**: SC2's recordings and the emulator agree to the fp and the loop, and a test in the table "Settled rules" (§0) holds it
- **Calibrated**: counted in SC2 recordings without an enemy
- **SC2 data**: taken from the game's data files (SC2GameData, §0 "External sources"), not seen in a recording
- **Published**: from a community source such as Liquipedia, not checked
- **Fitted**: chosen so that a total comes out right. Proves nothing
- **Estimated**: a guess from community values
- **Undecided**: seen with a live enemy only, or in a recording that went wrong. To be recorded again
- **Placeholder**: known to be incomplete or wrong

---

## 1. Game Timing

| Constant | Value | Source |
|----------|-------|--------|
| Game loops per second at speed Faster | 22.4 | 16 × 1.4, **Published** |
| Loops per tick | 22 | Our own choice; SC2 has no ticks |
| Length of a tick | 0.982 s | 22 / 22.4 |

**At Faster a real second has 1.4 times as much game in it.** So a time from SC2's data files is divided by 1.4, a speed is multiplied by 1.4, an acceleration by 1.96. From the files straight to loops, without this factor: §20 "Simulation Rate".

The acceleration takes the factor twice, because it is per second and per second. *Held:* a worker's 2.8125 and 2.5 give 720 fp per loop and 40 fp per loop and loop, which every exact walk needs (`RecordedWalkReplayTest`). Speeds in community sources often have the factor 1.4 already, but not always: check each one. The Marauder's 2.25 in the emulator does not have it (§2b).

---

## 1b. Determinism and Randomness

**The same seed and the same orders give the same game.** Three launches with seed 1 were equal in every position, order and list on all 3411 loops; one with seed 2 parted on loop 0 (#857). The seed also decides the start base and the enemy's race. No test holds this: the repeated launches are not in the repo.

SC2 has two sources of chance ([PySC2](https://github.com/google-deepmind/pysc2/blob/master/docs/environment.md#determinism-and-randomness)):

| Source | How often | How much |
|--------|-------|-----------|
| **Order of handling** | On every loop | All units in a new order |
| **Weapon speed** | On every shot | −1 to +2 loops of cooldown. Published, not checked; the emulator has none (§16) |

**The order of handling.** PySC2 calls it cosmetic. In mining it decides who stays, who is sent on and to which patch (§0 "Auto-mining contention").

- The order in which the raw observation lists the units is the order in which SC2 handles them. *Held* by `SeenAtItsTurnTest`, and by the findings "its turn: ..." of `decision-facts.py`.
- From one loop to the next SC2 goes through the list once. About every second unit is put to the front, each before the one put there last; the others keep their order. So the new list is the moved ones in reverse, then the rest. *Held:* "unit list: to the front or not". An example, seed 1, loops 0 and 1 (P patches, w workers): `P0 P1 P2 P3 P4 w0 w1 w2 w3 w4 w5 w6 w7 w8 w9 w10 w11 P5 P6 P7` becomes `P6 w11 w5 w1 P4 P3 P2 P0 | P1 w0 w2 w3 w4 w6 w7 w8 w9 w10 P5 P7`.
- Which units are moved looks like the toss of a coin for each: 49.99% are. The coin hangs on the seed.
- From loop 1 to 2 of a recording the list is turned *twice*. *Held:* "unit list: turned twice when the enemy goes". It is the loop on which our recorder removes the enemy; whether that is the cause is not shown, no recording removes it on another loop. Whoever follows the random numbers has to count one round more there.
- Asking twice on one loop gives the same list. *Held:* "unit list: the same when asked twice".
- **The generator is found (#857, 2026-12-30).** It is Warcraft III's: four counters step through a table of 256 bytes, their words are summed up in a 32 bit number. The table is worked out of our own games, and *held* by `RandomTableTest`; how, and what the sources gave: `docs/sc2-random-generator.md`. The method: [algorithm and seeding](https://github.com/more-strive/war3rs/blob/main/docs/old/adr/0007-original-prng-parity.md). A map script that calls `GameSetSeed` and `RandomInt` gives exactly its numbers, 640 of 640 in each of two games. One difference: SC2 also gives out the first number after the seed, which Warcraft III throws away.
- *The toss is the lowest bit of the next number:* 1 goes to the front, 0 stays. **30 units that SC2 never lists stand in the list and draw too** (tag numbers 195 to 224, made after the map's own 195 units and before the players'). So the numbers do not match the units one by one: whoever counts must put them in. At the start the newest unit stands first; one turn comes before loop 0. Foretold so, every list of seeds 1 to 4 is right, unit for unit, on loops 0 to 66 (seeds 1 and 2: to 67; then the recorder makes workers; counted on the recordings in `.notes`, no test), and on loops 0 to 168 of a game of seed 1 without a recorder's workers (held by `UnitListTossTest`). For seeds 1 and 2 the start was worked out of 40 numbers of `RandomInt` in another game of the same seed; for seeds 3 and 4 out of the list on loop 0, so there only loops 1 to 66 are foretold.
- *The hidden 30 are most likely the beacons of the computer player:* SC2's data has 15 kinds, and there are two players. Not shown by a recording.
- *New units stand in front of the list before the turn, the newest first, and draw like all others.* The order worked out for the 24 workers of loop 68 is that of their making in all four games.
- *The list has a generator of its own.* Drawing 1 or 7 numbers more in a script changes no list on 246 loops. `GameSetSeed` sets both anew, and the list's then starts from the given number itself.
- *Other things draw from the list's generator as well.* When their numbers are counted from the recording, all four games can be followed to their end on loop 599, unit for unit, and five games on maps with a script to loop 249. That is followed and not foretold. Counted were: 280 numbers before the first turn (seeds 1, 2 and 4, enemy Zerg; seed 3, Terran, not known), 22 between loop 0 and 1 (Terran 12), 3 for each worker made by the recorder (72 for 24, four games), 1 for an SCV the enemy trains, 1 on the loop on which the enemy's egg or larva shows (on the next loops 1 to 4 more, not the same in every game), and then
- *Open (#934): pairs of single numbers, one on each of two loops in a row,* 13 to 16 pairs in 600 loops, the first on loop 169 to 234. Another seed has them on other loops. In one seed they stay on their loops up to 248 when the workers are others, when a script draws more numbers, and when the script sets the seed anew on loop 30: so no number drawn after loop 30 decides when the first ones come. A number drawn before can: up to loop 248 every pair could still have been set at the start. No unit is made in them: no tag number is used up. The computer player does not make them either: seed 1 on a map whose script does not start it has 12 of the 16 pairs on the same loops, among them all of the first 8, up to loop 351. The other 4 are gone, and others come, the first clear one on loop 357. The two games differ in the computer player and in the workers (12 and 24), so what moves the later pairs cannot be told from them.
- *Open (#938):* how the game's seed becomes the start number. It is not the seed itself: seed 1 starts from 0x50bbab98, seed 2 from 0x2765ab1d, seed 3 from 0xded82bf9 (seed 3, enemy Terran, with 275 draws before the first turn: its list is foretold right on loops 0 to 67; of the counts 0 to 4999 only 275 fits loop 0). No known function gives it (`docs/sc2-dead-ends.md`, "Unit list"). Until that and the pairs are known, a list can be foretold only from a known start and only until the next unknown draw. The toss of the first unit in the list can never be read: moved or not, it stands at the same place. Recordings with every unit in the list, seeds 1 to 4, 600 loops each, lie in `.notes/plans/2026-12-29-925-seen-at-its-turn/every-unit` (`-Dstarcraft.sc2.list-all-until=600`); the rule above holds in them on 2392 of 2392 rounds, not counting the double turn from loop 1 to 2 in each; counted on those files only, no test holds the count. *Held by* `UnitListTossTest` is one other game: loops 0 to 168, seed 1, on the ListRandom-draw0 map, with no recorder workers. 519443 tosses can be read, 260107 of them moved to the front.
- *Two things to know when reading those four recordings (#857, 2026-12-30; no test holds them).* On loops 0 to 2 the scenery out of sight, 185 units, stands first in the list as snapshots. They keep their order and get other tags on loop 3; only the 23 units behind them are turned. And units made later (24 workers on loop 68, one enemy unit now and then) stand side by side between the ones moved to the front and the others, 11 of 11 times. So they stood in front of the list before the turn, see "New units" above.

**The emulator** shuffles its mineral workers and its gas workers on every loop (`Random(42)` in `WorkerSimulation`, #634). `setSeed()` gives another order; `WorkerSimulation.turnOrder` lets it follow a recorded one; `JassGenerator.toss()` is SC2's rule, but only tests use it: the emulator does not follow SC2's list yet. On any single loop the shuffle has the same odds as SC2's rule: of two workers either is first with 1/2, whatever the order was before, and with more every order has the same share in the long run (worked out by going through all tosses of 2, 3 and 4 units; no test holds it). Only the step from one loop to the next differs: with three units 2 of the 6 orders cannot come next.

**24-worker comparison (#857, 2026-12-30).** The emulator with the recorded turn order and SC2's starting positions against `profiler/noenemy/clean-24w-early-seed1-top-a-run1.json`: `WholeGameTest` holds the first loop that differs, 446. The one start that was wrong was the push off the nexus (#935, `docs/sc2-path-finder.md`). The recording is held since 2026-12-31 (`path-finder-recordings.txt`, #944): 7 of its walks are wrong, all sent on by SC2, each with a named fault (`path-finder-open.txt`).

**Two fresh games must be the same (#843).** Same JVM, same seed, same orders: same result on every loop. *Held by* `TwoFreshGamesTest`. The rule for the code: never go through the values or keys of an `IdentityHashMap`, nor through a `HashMap` or `HashSet` whose keys have no `hashCode()` of their own, where the order reaches the state of the game. Use the source list, a `LinkedHashMap`, or sort. So `NavMeshBuilder` collects its triangles from the list of the triangulator, not from its map.

---

## 2. Worker Movement

The rules are in §0 "How SC2 takes one step" and `docs/sc2-path-finder.md`. The constants:

| Constant | Exact value | In tiles and seconds | Confidence | In code |
|----------|-------|------|------------|-----------------|
| Top speed | 720 fp per loop | 3.9375 per second (2.8125 in the data) | **Exact** | `VelocityBlend.CAP` |
| Acceleration and braking | 40 fp per loop, per loop | 4.9 per second, per second (2.5 in the data) | **Exact** | `VelocityBlend.ACCEL` |
| Direction blend | 16 new : 15 old | – | **Exact** | `VelocityBlend.step` |
| Turns at once when a step ends this near the aim | 1536 fp | 0.375 | **Exact** | `VelocityBlend.TURN_AT_ONCE` |
| A line is walkable when it passes a footprint at more than | 1024 fp | 0.25 | **Exact**, with the shift in whole fp (§0, rung 1e) | `PathFinder.CLEARANCE_FP` |
| Point of a path, from the footprint | 1280 fp | 0.3125 | **Exact** | `PathFinder.RADIUS_FP` |

- From rest to top speed takes 18 loops and 1.7 tiles, braking 1.5 to 1.6 tiles. Workers land while still moving; they do not come to rest first.
- Shown for the Probe. SC2's data gives SCV, Drone and MULE the same speed and acceleration; none of them is recorded loop by loop.
- The settings for speed, acceleration and deceleration do not change the walk: §19.

**Speeds of all other units:** §2b.

---

## 2b. Army Movement and Pathfinding

**In SC2 army units on the ground are at full speed at once.** Their acceleration in the data is 1000. In the recordings seven of eight types have full speed on the first tick they walk; only the Ultralisk is a little slower on it (3.66 of 4.13). *Held by* `unit-facts.py`. Workers (2.5) and flyers (1.06 to 3.5) speed up slowly. **The emulator differs:** it gives every army unit the 4.9 of a worker (`PhysicsUnit`).

### Unit speeds (36 types)

Per second at Faster. *Source:* `UnitData.xml` of SC2GameData, × 1.4. The layers that count are liberty, swarm, void and balancemulti: they give patches of 1800 and 900 minerals, as recorded, voidmulti does not. *Counted* in `cal-army-amove-*.json` and `cal-army-navmesh-*.json` (no enemy): 3.15 for Marine, Marauder, Zealot, Immortal and Roach, 4.13 for Stalker, Zergling and Ultralisk: 576 and 756 fp per loop. *Held by* `unit-facts.py`; the other types are not recorded.

**The emulator (`SC2Data`) has another speed than SC2 for 11 types:**

| Type | SC2 | Emulator | | Type | SC2 | Emulator |
|------|---|---|---|------|---|---|
| Marauder | **3.15**, recorded | 2.25 | | Drone, when not mining | 3.94 | 2.95 |
| Colossus | 3.15 | 2.77 | | Viking (assault) | 3.15 | 2.75 |
| Phoenix | 5.95 | 5.61 | | Void Ray | 3.85 | 3.50 |
| Carrier | 2.63 | 1.97 | | Tempest | 3.15 | 2.63 |
| Mothership | 2.63 | 1.97 | | Overlord | 0.90 | 1.40 |
| Overseer | 2.63 | 3.94 | | | | |

**The same in both, but for rounding:**

| Speed | Types |
|---|---|
| 0 | Siege Tank (sieged), Liberator (AG), Warp Prism (phasing) |
| 2.63 | Observer |
| 3.15 | Marine, Zealot, Immortal, Roach, Hydralisk, Disruptor, Siege Tank |
| 3.50 | Adept, Baneling, Medivac |
| 3.85 | Viking |
| 3.94 | Probe, SCV, Archon |
| 4.13 | Stalker, Zergling, Ultralisk, Warp Prism |
| 4.72 | Liberator |
| 5.6 | Oracle, Mutalisk |

Types without an entry get `DEFAULT_UNIT_SPEED`, 3.0. Mining workers of all races use §2, not this table.

### Collision radii (17 types)

*Source:* the field `Radius` of the same file. Where it is missing, 0.5 is assumed (Zealot, Roach, Adept, Disruptor). *Counted* in the same recordings: the smallest distance between two units of one type is twice the radius less 0.0625, for all eight types. Zealots and Roaches stand 0.938 apart, which gives 0.5 for both. *Held by* `unit-facts.py` for the eight types marked "recorded".

| Type | SC2 | Emulator | | Type | SC2 | Emulator |
|------|---|---|---|------|---|---|
| Probe, SCV, Drone | 0.375 | 0.375 | | Marine | 0.375, recorded | 0.375 |
| Zergling | 0.375, recorded | 0.375 | | Baneling | 0.375 | 0.375 |
| Zealot | 0.5, recorded | 0.5 | | Adept | 0.5 | 0.5 |
| Marauder | 0.5625, recorded | 0.5625 | | Stalker | 0.625, recorded | 0.625 |
| Immortal | 0.75, recorded | 0.75 | | Ultralisk | 1.0, recorded | 1.0 |
| **Roach** | **0.5**, recorded | 0.625 | | **Hydralisk** | **0.625** | 0.375 |
| **Archon** | **1.0** | 0.625 | | **Colossus** | **1.0** | 0.875 |
| **Disruptor** | **0.5**, assumed | 0.625 | | Default | – | 0.375 |

**The emulator differs for the five in bold.** For Roach and Hydralisk it has the field `InnerRadius` in place of `Radius`. For the Disruptor the voidmulti layer says 0.625, so that one is open.

### Physics engine

For army units only (`PhysicsEngine`, `EmulatedGame.unifiedPhysicsTick()`), all in `double`. Workers and MULEs are no bodies of it (§0, rung 1m). In each of the 22 loops of a tick:

1. **Move.** Each body takes a step towards its target: it speeds up and brakes with 4.9 and passes the points on its way without stopping.
2. **Workers.** The worker simulation takes its step (`SimulatedWorker.moveOneLoop`).
3. **Collision.** Two units that overlap are pushed apart, each by half the overlap; a unit that overlaps a building is pushed by all of it. A building is a circle here through the corners of its footprint, 3.54 tiles for one of 5×5, which is too wide at the sides (#930). Twice per loop (our own choice; what is said about SC2: §20 "Ideas from community sources").

### Pathfinding architecture

| | Workers | Army |
|---|---------|------|
| **Path** | Mining at the own base: SC2's path finder (`PathFinder`) and nothing else. Gas walks, transfers and workers from another base: `NavMeshPathfinder` on one mesh without clearance | `ClearancePathfindingMovement`, seven meshes, one for each radius |
| **Obstacles** | Mining: the footprints of the other patches, of the own nexus and of the geysers, and the edge of the ground. NavMesh: see below; buildings do not rebuild the worker's mesh, workers see them only where the middle of a triangle edge is not walkable | Buildings from the start of construction, geysers, patches |
| **Step** | `SimulatedWorker.moveOneLoop()` in every set-up | `PhysicsUnit` by `PhysicsEngine` |

`PathfindingMovement`, with its method `crossesUnwalkable`, is used by tests only. What a test shows with it says nothing about the game.

**SC2 does not grow obstacles by the size of the unit.** It cuts the ground between plain footprints into triangles and lets a worker of radius 0.375 pass at 0.25 (§20 "Paths and obstacles", `docs/sc2-path-finder.md`). Our meshes for army units are grown. What difference that makes for an army has not been compared.

### NavMesh construction

`NavMeshBuilder.build(grid, epsilon, clearance)`:

1. `ContourTracer` follows the edges between walkable and unwalkable tiles.
2. `DouglasPeucker` simplifies them by at most `NavMeshBuilder.EPSILON`, 0.25. A passage can get 0.5 tiles narrower by it, and the edge of the mesh fits neither the tiles nor the footprints exactly.
3. With a clearance the walkable area is shrunk by it (`buffer(-clearance)`). A gap narrower than twice the clearance is gone.
4. JTS cuts what is left into triangles, and neighbours are joined by portals.
5. `SpatialIndex` sorts the triangles into cells of 8 × 8 tiles, so that a point is found quickly.

**What is on the grid:**

- The map: `setTerrainGrid()` (#734). Without one a flat grid of 64 × 64 tiles (`TerrainGrid.emulatedMap()`), or a larger flat one when patches lie outside it (#756).
- Buildings: their footprint as a rectangle, from the start of construction (#731, #811).
- Geysers: 3 × 3 tiles (#732, #742). A free geyser is smaller in SC2 (§13).
- Patches: circles of radius 0.5 (`MINERAL_PATCH_OBSTACLE_RADIUS`, #766). SC2 has rectangles; mining walks do not use this grid.

When a building or geyser comes or goes, all seven army meshes are built again and the ways laid so far are dropped (`rebuildMeshes()`).

### NavMesh pathfinding

`NavMeshPathfinder.findPath(from, to)` finds the triangles of both points, searches with A\* from edge to edge (ramps cost 1.5 times as much, #806; portals whose middle is not walkable are left out) and pulls the way tight with the funnel algorithm. The last point is the exact target, not the middle of its tile.

### Clearance-aware movement

`ClearancePathfindingMovement` has one mesh for each radius of the emulator's table: 0.375, 0.5, 0.5625, 0.625, 0.75, 0.875 and 1.0 (`SC2Data.distinctCollisionRadii()`). Without a way the unit stays where it is, unless the target is within 1.5 tiles: then it walks straight there. A point on the way is reached within 0.17 tiles with the physics engine on, as in the game (`PhysicsUnit`), and within 0.1 without it (`ClearancePathfindingMovement.advance()`).

### Walls and footprints

`enforceWall` stops an army unit that would step into a wall tile or into the footprint of a building; one that stands inside a footprint may leave it. A wall tile does not count where the mesh says the place is free, because the edges of tiles are coarser than the mesh. Workers are not checked.

### Army position accuracy (#812/#816)

`ArmyPositionDualRunTest` compares the middle of a group of units with SC2's, tick by tick. SC2's side is on TorchesAIE without an enemy.

| Half | The emulator's side | What it pins |
|---|---|---|
| `...AMoveVsSC2`, 8 types | A **flat** map of 200 × 200 tiles | 95% of the ticks within 5.5 tiles |
| `...NavMeshTorchesAIE`, 8 types | TorchesAIE, units where SC2 has them, but with `PathfindingMovement`, **which the game does not use** | 95% of the ticks within 1.5 tiles, counting only ticks on which both groups are within 2 tiles of the target |

So neither half shows that an army walks as in SC2. The first passes with a Marauder that is 29% too slow. The second cannot see a wrong route or speed: on the way there the groups are up to 6 to 14 tiles apart, depending on the type (95% of the ticks). Why is not known; speed, acceleration and the mesh all differ. Zergling, Roach and Ultralisk are disabled in the second half because their old recordings held larvae; the recordings of today are good, but their first snapshot is from before the units are there, and the test starts from the first one (#913).

---

## 3. Mineral Mining

How a worker walks and stops: §0. When it stays, leaves, and where it goes: §0 "Auto-mining contention". This section has the harvest and its times.

| Constant | Value | Confidence | Setting or code |
|----------|-----------|------------|-----------------|
| Outline of a patch | 2×1 tiles grown by 0.375, round corners | **Exact**, rung 1a | `starcraft.physics.geometry.patch-hw`, `patch-hh`, `arrival-outline-radius` |
| Outline of the nexus | 5×5 tiles, corners cut by 1.5, grown by 0.375 | **Exact**, rung 1b; the octagon is also in SC2's `FootprintData.xml` | `starcraft.physics.geometry.nexus-hw`, `nexus-hh`, `nexus-chamfer`, `worker-deposit-radius` |
| Miners per patch at a time | 1 | **Exact**, "next harvest" of `decision-facts.py` | `MineralPatch.MAX_MINERS` |
| Minerals per trip | 5, rich patches 7 | **SC2 data**; the 5 also by `DualRunCalibrationTest#mineralsInTheFirst40Ticks` | `starcraft.physics.minerals.cargo`, `rich-cargo` |
| Patches per base | 8: 4 with 1800 and 4 with 900 minerals | **Calibrated**, §5 | `MineralPatch` |

### Phases of a harvest

| Phase | Loops | Held by | Setting |
|---|---|---|---|
| From landing to the cargo | 46 | `LiveWorkerCycleTest#getsTheCargoOnSC2sLoop` | `starcraft.physics.steering.approach-animation-loops` 24 and `starcraft.physics.minerals.mining-duration-loops` 22. SC2 has one timer; the split is ours |
| From the cargo to the first step home | 8 | `LiveWorkerCycleTest#standsAtThePatchAsLongAsSC2`, "pause" of `decision-facts.py` | `starcraft.physics.worker.post-pickup-loops` |
| At the nexus | 0: on the loop after the landing it pays, has no cargo any more and steps out (§0, #944). In the emulator a MULE and a worker with gas still pay on the landing: SC2's loop is not looked up for them | `LiveWorkerCycleTest#depositPointIsReachedBeforeTheFirstStepOut`, `#paysOnTheLoopAfterTheLanding` | `starcraft.physics.worker.deposit-duration-loops` |
| **Together** | **54** | | |

- **The patch is free on the loop the cargo appears,** 8 loops before the miner walks. There is no lock after it. *Held by* `NextHarvestTest#aPatchIsFreeOnTheLoopTheCargoAppears` and "next harvest".
- **A harvest that is broken off keeps nothing.** *Held by* "interrupted harvest". That a worker at a nearly empty patch needs the full time and then gets min(5, what is left) is an assumption of the emulator (#631): no recording without an enemy has a patch near 0. Rung 6.
- SC2's data has a harvest time of 2.786 (44.6 loops) and a delay of 0.5 (8 loops). Liquipedia's 1.99 s and 0.357 s are the same numbers. The recordings show 46, and they count.

### Cycle lengths

One worker alone, from drop to drop, once the cycle repeats. A cycle is the 54 loops at the patch and both walks. *Held by* `LiveWorkerCycleTest#cycleLengthsEqualSC2`.

| Patch | P0 | P1 | P2 | P3 | P4 | P5 | P6 | P7 |
|---|---|---|---|---|---|---|---|---|
| Loops | 105 | 109 | 109 | 121 | 119 | 121 | 124 | 120 |

- *The first cycle* can be 1 to 2 loops longer.
- *Income of a worker alone:* 5 × 1344 / cycle, so 64 a minute on P0 and 54 on P6.
- *Several on one patch:* a worker takes up its patch for 46 loops. Two fit with time to spare. Three need 138 loops, more than any cycle has: they have to wait or leave.
- *The most a patch can give* is 5 × 1344 / 46 = 146 minerals a minute, 1169 for eight.

### Many workers

- **Trips on which a worker is sent on from a taken dock**, all workers made at once: 8 workers 0 of 306, 12 workers 2 of 340, 16 workers 11 of 480, 24 workers 136 of 588, 36 workers 267 of 568. *Held by* "N workers: sent on during a trip". That is what makes walks longer; workers do not collide (§15).
- **SC2 spreads its workers evenly.** With 24 workers every patch has 2 to 4 at the end of all six recordings (`clean-24w-*`, `gather-24w-p0-long-*`). *Held by* `unit-facts.py` for `clean-24w-*`: 3 on each patch on the bottom base, 4, six times 3, and 2 on the top base.
- *Not used:* move orders that avoid the braking are said to earn 10 to 12% more ("speed mining", community figure, not checked).

---

## 4. Gas Harvesting

**Nothing about SC2's gas walk is shown yet.** The older recordings had a live enemy. In those made again without one (`cal-gas-*`) the gas building does not stand on the geyser: the recorder creates it by a debug command, SC2 finds the ground taken and puts it on the nearest free place, 3 tiles right and 2 below. So the way is too long and SC2's gas too low. `CalibrationBaselinesTest#theseGasBuildingsStandBesideTheirGeyser` holds that, and both gas comparisons of `DualRunCalibrationTest` are disabled (#901). To be recorded again on rung 1l, with a building that a worker builds.

| Constant | Emulator | SC2 | Confidence | Setting or code |
|----------|-----------|----------|------------|-----------------|
| Time inside | 31.7 loops, in effect 32: the worker comes out on the next whole loop | 1.981 in the data, × 16 = 31.7. Counted as 32, with a live enemy only | **SC2 data** | `starcraft.physics.gas.harvest-duration-loops` |
| Gas per trip | 4 | 4 | **SC2 data** | `starcraft.physics.gas.cargo` |
| Workers inside at a time | 1 | 1 | **Published** | `GasSlot.MAX_INSIDE` |
| Workers per geyser | 3 | 3 | **Published** | – |
| Going in | at 60% of the top speed, 0.57 tiles before the target point | not known | **Fitted** to one recording with a live enemy, at one distance | `starcraft.physics.gas.entry-speed-fraction` |
| Lock at the drop | 8 loops for each base: no two gas workers drop within them | never seen | **Placeholder** | `starcraft.physics.gas.deposit-lock-loops` |
| Shape of the gas building | a circle of 1.5 | an octagon (`docs/sc2-path-finder.md` "Corner points: what the path finder rests on") | **Placeholder**, wrong shape | `GAS_BUILDING_RADIUS_FP` |
| Geysers | where the map has them; without a map at (+7, −3) and (−3, +7) from the town hall, 7.62 tiles away | both at 7.62 tiles, on both start bases of TorchesAIE | **Calibrated**, no test | – |

One geyser can give at most 4 × 1344 / 32 = 168 gas a minute.

**What the emulator does on a gas trip.** Its steps are SC2's (`VelocityBlend`), the ends of its walks are not:

1. The worker walks to the point 1.43 tiles from the geyser's centre, on the line to the town hall. It is the same point for every worker. The way comes from the NavMesh.
2. Within 0.57 tiles of that point it goes in, if nobody is inside. Otherwise it waits at the door. How SC2's workers wait there is not recorded.
3. After 32 loops it comes out where it went in, from rest, with 4 gas.
4. It walks to the point 2.68 tiles from the nexus centre, on the line to the geyser, and drops the gas at once, unless the lock holds it back.

The 1.43 and 2.68 are the radius of the building less the arrival threshold (1.5 and 2.75 less 0.07).

**Undecided:** how long a cycle takes in SC2, whether two geysers give less than twice one, and whether the emulator earns too much. Each number we had came from a live enemy or from the misplaced building. Liquipedia gives 61, 123 and 163 gas a minute for 1, 2 and 3 workers at a short distance (https://liquipedia.net/starcraft2/Resources); `LiquipediaGasRateCalibrationTest` compares with that until there are recordings.

#### MULE (trip-based)

No recording shows a MULE loop by loop (rung 10).

| | Emulator | SC2's data | Confidence of the emulator's value |
|---|---|---|---|
| Minerals per trip | 25 (`MULE_MINERAL_CARGO`) | 25 | **SC2 data** |
| At the patch until the cargo | 66 loops: the 46 of a worker and 20 more (`MULE_MINING_OVERHEAD_LOOPS`) | 2.05 times a worker's time, which would be about 91 loops | **Fitted** to one total (#717), with the MULE starting inside the Orbital Command; since #935 it starts outside, so the fit no longer stands (#939) |
| Life | 1452 loops (`MULE_LIFETIME_LOOPS`) | 90 seconds, 1440 loops | **Undecided**: read off whole ticks, 66 of them (#613) |

It walks to the nearest patch, mines beside a worker without taking the dock, and brings the minerals home until its time is over. Its playbook comes within 0.1% of SC2 today (§Current Accuracy). That proves none of the values: 36 workers earn most of that total.

---

## 5. Mineral Patch Geometry

**The eight patches of a start base of TorchesAIE**, from the nexus centre to the patch centre, the same on both bases:

| P0 | P1 | P2 | P3 | P4 | P5 | P6 | P7 |
|---|---|---|---|---|---|---|---|
| 6.02 | 6.50 | 6.80 | 7.16 | 7.43 | 7.50 | 7.57 | 7.63 |

- **Minerals:** P0, P1, P2 and P4 hold 1800, the others 900. *Held by* `RecordingScriptsTest#sc2DecidesAsWritten`, "minerals". P3 is nearer than P4, so it is not simply the four nearest.
- **The emulator differs: 1500 and 750**, in `MineralPatch` and in the amounts written into the calibration files. It matters once a patch runs out: a small one in constant use lasts about 6900 loops, 5 minutes.
- **Facing:** SC2 reports 270 degrees for every patch of the map. It says nothing about the footprint: all are 2 wide and 1 high. *Held by* "patches face 270 degrees" and by every exact walk.
- **In the emulator:** the calibration files have the places of all 154 patches and 32 geysers of the map, and `DualRunCalibrationTest` uses those within 12 tiles of the town hall. Where a map gives none, the patches are those of the top start base (`MineralPatch.madeUp`, #916).
- *Radii SC2's API reports*, not used for mining: Probe 0.375, nexus 2.75, patch 1.125.

---

## 6. Mining Efficiency Factors

**There are none, and none may be added.** (`RaceModel.miningEfficiencyFactor()` and `gasEfficiencyFactor()` still exist and give 1.0 for every race.) Totals come from the walks and the harvest time alone. The factors per race that were here once made up for wrong walks (#623, `docs/sc2-dead-ends.md`). Totals by number of workers: §Current Accuracy.

---

## 7. Race Mechanics

**How to read "SC2's data" in §7 to §13.** It means SC2GameData (§0 "External sources"), a dump of the game's data files. It is *data, not a recording*. It has layers, and a later one replaces values of an earlier one: `liberty`, `swarm`, `void`, `voidmulti`, `balancemulti` (the last is a balance test). The layer stands behind a value. Our SC2 (Base96883) may belong to another patch than the newest layer: a larva takes 13.3 s in `voidmulti`, 15 s in `liberty`, and the recordings show 15. Times in the data are editor seconds: **loops = editor seconds × 16**, never seconds × 22.4.

*Published* means: from a public source, not checked in a recording. **Differs** means: the emulator has another value than SC2's data or a recording; the game is to be corrected, not the text.

### Protoss — Chrono Boost

| Constant | Emulator | SC2 | Source | Confidence |
|----------|-------|-------|--------|------------|
| Energy cost | 50 | 50 | SC2 mechanics | **Published** |
| Duration | 448 loops (20 s) | 28 editor s = 448 loops | SC2's data, `voidmulti` | **Published** |
| Effect | what is left of the running training takes half the time, also past the 448 loops; so do trainings started within them | works 1.5 times as fast while it lasts, so 448 loops do the work of 672 | SC2's data, `voidmulti` (`ChronoBoostEnergyCost`) | **Differs** |
| Second Chrono Boost on the same building | accepted: 448 loops anew, and the rest of the training is halved again | not known | `EmulatedGame`, `ProtossRaceModel` | Not recorded |
| Nexus starting energy, most energy | 50, 200 | 50, 200 | SC2's data, `voidmulti` | **Published** |
| Energy regeneration | 0.5625 / 22.4 = 0.0251 per loop | 0.5625 per editor second = 0.0352 per loop: 50 energy in 1422 loops, the emulator needs 1991 | SC2's data, `liberty`; the same for Nexus, Orbital Command and Queen | **Differs** |
| Gateway warp-in | 80 loops | 80 (`liberty`), 90 (`voidmulti`), 256 (`balancemulti`) | SC2's data | Undecided, not recorded |

### Terran — MULE & Orbital Command

| Constant | Emulator | Source | Confidence |
|----------|-------|--------|------------|
| MULE lifetime | 1452 loops = 66 ticks | Read off whole ticks of a dual run (#613). SC2's data: 90 editor s = 1440 loops (`liberty`) | Undecided until a MULE is recorded loop by loop |
| MULE cargo | 25 minerals | §4 "MULE (trip-based)"; SC2's data | **SC2 data** |
| MULE standing time | 66 loops | the same | Fitted, to a start that no longer holds (#939) |
| MULE calldown energy, Orbital Command starting energy | 50, 50 | SC2 mechanics | **Published** |
| Addon minerals; gas of Reactor and Tech Lab | 50; 50 and 25 | SC2 mechanics | **Published** |

### Zerg — Larva & Inject

| Constant | Emulator | SC2 | Source | Confidence |
|----------|-------|-------|--------|------------|
| A larva appears every | 245 loops (`ZergRaceModel`); 246 when stripped replays are read (`SC2Data.LARVA_SPAWN_INTERVAL`) | **240 loops**, without exception | `decision-facts.py`, "a larva every 240 loops": the hatchery left to the enemy, recordings without an enemy otherwise. 15 editor s in `liberty` | **Differs** |
| Larvae by themselves, with injects | 3, 19 | 3, 19 | SC2's data, `liberty` | **Published** |
| Larvae per inject | 4; 3 when stripped replays are read | 3 (`voidmulti`), 4 (`liberty`) | SC2's data | **Differs** |
| Delay of an inject | none: the larvae are there at once; 457 loops when stripped replays are read | 40 editor s = 640 loops (`liberty`) | SC2's data | **Differs** |
| Inject energy cost | 25; every Queen injects by herself as soon as she has it | 25 | SC2 mechanics | **Published** |
| Interceptor build time | 202 loops, used only when stripped replays are read | 192 (`voidmulti`), 128 (`liberty`) | SC2's data | Undecided |

---

## 8. Initial State

| Constant | Protoss | Terran | Zerg | Source | Confidence |
|----------|---------|--------|------|--------|------------|
| Starting minerals | 50 | 50 | 50 | SC2 standard | **Published** |
| Starting vespene | 0 | 0 | 0 | SC2 standard | **Published** |
| Starting supply | 15 | 15 | 14 | SC2 standard | **Published** |
| Starting supply used | 12 | 12 | 12 | SC2 standard | **Published** |
| Starting workers | 12 | 12 | 12 | SC2 standard | **Published** |
| Starting base | Nexus | CC | Hatchery | SC2 standard | **Published** |

**What stands at loop 0 costs nothing (#751):** `EmulatedGame.startTraining()` books no spending when `completesAtLoop == 0`, `handleBuildingBorn()` none when `loop == 0`.

---

## 9. Production Timing

### Train Times (67 unit types)

`SC2Data.trainTimeInLoops`. 25 values come from replays, 2 from Liquipedia (Lurker, Ghost), 6 are estimates, 4 are taken from another unit or are 0, 30 have the default of 672 loops.

**No test holds a single value.** `SC2TrainTimeCalibrationTest` and `MorphTimeCalibrationTest` print the comparison with the replays; they assert only that there is a result.

**From replays, and equal to SC2's data:** Probe and SCV 272, Zealot 608, Immortal 880, Phoenix 560, Hellion and Widow Mine 480, Reaper, Cyclone and Siege Tank 720, Medivac and Viking 672, Thor, Banshee and Liberator 960, Battlecruiser 1440, Brood Lord 542, Overseer 267. Equal to an older layer, so a matter of the patch: Observer 480 (`swarm`; 400 in `voidmulti`), Raven 960 (`liberty`; 768 in `voidmulti`).

**Called calibrated and wrong.** The test looks only near real seconds × 22.4. Where the true time lies outside that window it takes the most frequent wrong pair:

| Unit | Emulator | SC2's data | Window of the test |
|---|---|---|---|
| Marine | 554 | **400** (25 editor s, `liberty`, changed by no later layer) | 538 to 588 |
| Marauder | 781 | **480** (30 editor s, `liberty`, changed by no later layer) | 732 to 782 |
| Stalker | 676, 5 observations | 672 (`liberty`), 608 (`voidmulti`) | 673 to 723 |

Not settled: Ravager 271 from 62 morphs, 12 editor s = 192 loops in layer `void`; Baneling 322, no time found in the data.

**Morphs of units take no time in the emulator** (`EmulatedGame.handleMorph`): the new unit is there at once. **Differs.**

### Build Times (53 building types)

`SC2Data.buildTimeInLoops`. 34 values come from AI Arena replays (`SC2BuildTimeCalibrationTest`), 3 from other replays, 15 are estimates, 1 is taken from another building. The 34 equal editor seconds × 16 of SC2's data in every case but one: the Spire has 1600 (`liberty`), 1478 in `voidmulti`.

**The estimates are wrong where the data has a value.** They are whole ticks × 22:

| Building | Emulator | SC2's data | | Building | Emulator | SC2's data |
|---|---|---|---|---|---|---|
| Dark Shrine | 1562 | 1600 | | Greater Spire | 1562 | 1600 |
| Templar Archives | 814 | 800 | | Baneling Nest | 946 | 960 |
| Orbital Command | 550 | 560 | | Nydus Network | 462 | 800 |
| Planetary Fortress | 660 | 800 | | Nydus Canal | 242 | 320 |
| Sensor Tower | 352 | 400 | | Ultralisk Cavern | 1012 | 1040 |
| Ghost Academy | 550 | 640 | | Lair, Hive | 1254, 1254 | 1280, 1600 |

(All from layer `liberty`. The Stasis Trap has 67; 90 in `voidmulti`.)

### Upgrade Times (82 upgrades)

`SC2Data.upgradeTimeInLoops`: whole real seconds × 22.4, cut off; 2240 loops for an upgrade without a value. Confidence: **Estimated**. Five of the 82 equal SC2's data. For most the difference is rounding, at most 10 loops: the three levels of Terran and Zerg are 2553, 3046 and 3516 against 2560, 3040 and 3520. Further off:

| Upgrade | Emulator | SC2's data |
|---|---|---|
| Combat Shield | 2240 | 1760 (`liberty`) |
| Zergling speed | 1590 | 1760 (`liberty`) |
| Glial Reconstitution, Chitinous Plating | 1276 | 1760 (`liberty`) |
| Centrifugal Hooks | 963 | 1600 (`voidmulti`) |
| Battlecruiser specialisations | 963 | 2240 (`voidmulti`), 960 (`liberty`) |
| Cyclone lock on | 1769 | 2240 (`voidmulti`) |
| Dark Templar Blink | 2710 | 2240 (`voidmulti`) |
| Warp Gate | 2553 | 2240 (`voidmulti`), 2560 (`swarm`) |
| Banshee speed | 2710 | 1770 (`voidmulti`), 2720 (`balancemulti`) |
| Grooved Spines, Muscular Augments | 1590 | 1120 and 1440 (`voidmulti`), 1600 (`balancemulti`) |
| Protoss ground weapons, armour, shields, level 1 to 3 | 2553, 3046, 3516 | 2720, 3240, 3760 (`voidmulti`), 2880, 3440, 4000 (`balancemulti`) |
| Protoss air weapons and armour, level 1 to 3 | 2553, 3046, 3516 | 2880, 3440, 4000 (`voidmulti`) |

### Upgrade Costs (82 upgrades)

From LotV balance data. Confidence: **Published**. Not compared with SC2's data one by one.

---

## 10. Supply

| Constant | Value | Source | Confidence |
|----------|-------|--------|------------|
| Nexus / CC / OC / PF supply | 15 | SC2 standard | **Published** |
| Pylon / Supply Depot supply | 8 | SC2 standard | **Published** |
| Hatchery / Lair / Hive supply | 6 | SC2 standard | **Published** |
| Overlord / Overseer supply | 8 | SC2 standard | **Published** |
| Max supply | 200 | SC2 standard | **Published** |

Supply costs of units: all 67 types are mapped, from LotV balance data. Confidence: **Published**.

- For Brood Lord (2), Ravager (1) and Lurker (1) the value is what the morph *adds*. The unit takes 4, 3 and 3 (SC2's data, `liberty`). `EmulatedGame.handleMorph` adds nothing, so the emulator counts them too low. **Differs.**
- Tempest 4 (`swarm`), 5 in `balancemulti`.

---

## 11. Unit Stats

### Hit Points / Shields / Armour (68 unit types)

18 types have values entered by hand; 50 have the default 100/0/0 (#862). No test compares them with SC2.

- *Equal to SC2's data:* Zealot, Stalker, Immortal, Zergling, Roach, Hydralisk, Queen, Marine, Marauder, Drone, Overlord, MULE.
- *Different* (health/shields, emulator against data): Probe 45/20 against 20/20, Observer 100/20 against 40/30 (`voidmulti`; 40/20 in `liberty`), Void Ray 100/100 against 150/100, armour of the SCV 1 against 0, armour of Larva and Egg 0 against 10.

**Building health:** all 53 types are mapped. Ten differ from SC2's data:

| Building | Emulator | SC2's data | | Building | Emulator | SC2's data |
|---|---|---|---|---|---|---|
| Nexus | 1500 | 1000 (`swarm`) | | Starport | 1000 | 1300 (`liberty`) |
| Cybernetics Core | 500 | 550 (`liberty`) | | Spawning Pool | 750 | 1000 (`swarm`) |
| Assimilator, also the rich one | 450 | 300 (`voidmulti`) | | Spore Crawler | 400 | 300 (`voidmulti`) |
| Robotics Facility | 500 | 450 (`liberty`) | | Nydus Canal | 250 | 300 (`voidmulti`) |
| Forge | 550 | 400 (`swarm`) | | | | |

Protoss buildings have shields in SC2, as many as health. The emulator has none.

### Unit Attributes — LIGHT / ARMORED / BIOLOGICAL / etc. (68 unit types)

From patch 5.0.16 (starcraft2.ai). `SC2DataAttributeCalibrationTest` compares all 68 entries, but only with `-Preport`: nothing in the default suite holds them.

---

## 12. Combat

### Combat Stats (68 unit types)

10 types have values of their own, 55 have the default 5/2/3.0 (damage, cooldown in ticks, range; Probe and Drone too, #862), 3 have no weapon (MULE, Egg, Larva). Confidence: **Estimated**, no test compares them with SC2.

| Unit | Emulator: damage / ticks / range | SC2's data: damage / loops / range |
|---|---|---|
| Marine | 6 / 1 / 5.0 | 6 / 13.8 / 5 |
| Marauder | 10, +10 armoured / 2 / 5.0 | 10, +10 / 24 / **6** |
| Stalker | 13, +4 armoured / 1 / 5.0 | 13, **+5** / 30 / **6** (`voidmulti`) |
| Zealot | 8 / 2 / 0.5 | **2 × 8** / 19 / **0.1** |
| Immortal | 20, +3 armoured / 2 / 5.5 | 20, **+30** / 25.6 (`voidmulti`) / **6** (`swarm`) |
| Queen | 20 / 2 / 5.0 | **2 × 4** / 16 against the ground (`swarm`, no range given there); another weapon against the air, range 7 (`liberty`) |
| Zergling | 5 / 1 / 0.5 | 5 / 11 / **0.1** |
| Roach | 9 / 2 / 4.0 | **16** / 32 / 4 (`swarm`) |
| Hydralisk | 12 / 1 / 5.0 | 12 / 13.2 / 5 |
| SCV | 5 / 2 / 0.5 | 5 / 24 / **0.2** (`voidmulti`) |

Cooldowns are whole ticks of 22 loops. That is too coarse for periods of 11 to 32 loops.

### Blink (Stalker only)

| Constant | Emulator | SC2's data (`liberty`) |
|----------|-------|--------|
| Range | 8.0 tiles | 8 |
| Cooldown | 21 ticks = 462 loops | 10 editor s = **160 loops**. **Differs** |
| Shield restored | 40 | no such effect found; Blink only moves the unit. **Differs** |

### Sight Ranges (68 unit types + all buildings)

Mostly the default 9; Probe 8, Stalker 10, Assimilators 6, Creep Tumors and Stasis Trap 0. Confidence: **Estimated**. SC2's data has Assimilator 9, SCV, Drone and Zergling 8, Marauder 10, Nexus and Command Center 11, Creep Tumor 10 and Stasis Trap 7 (both `voidmulti`).

---

## 13. Building Footprints

`SC2Data.buildingFootprint(BuildingType)` returns a rectangle, `SC2Data.Footprint(width, height)`, for every type. `EmulatedGame.insideFootprint()` keeps army units out of it, by whole tiles; the tile on the upper and right edge counts too, so a 5×5 building with its centre at x.5 covers 6×6 tiles.

| Footprint | Buildings in the emulator | SC2's data (`FootprintData.xml`, `liberty`) |
|-----------|-------------|----------|
| 5×5 | Nexus, Command Center, Hatchery and what they become | Hatchery, Lair, Hive **6×5** |
| 4×4 | Ultralisk Cavern | **3×3**; no building looked up has 4×4 |
| 3×3 | Gateway, Barracks, Spawning Pool, Evolution Chamber, Nydus Canal, gas buildings, Spire, Greater Spire, Dark Shrine | Spires and Dark Shrine **2×2**, the others equal |
| 2×2 | Pylon, Supply Depot, Photon Cannon, Spine and Spore Crawler, Sensor Tower | Sensor Tower **1×1** |
| 1×1 | Creep Tumor | equal |

**SC2's shapes are not all rectangles.** The nexus and a gas building are octagons, a free geyser is a 2×2 square with slanted ears: shapes in §4 and `docs/sc2-path-finder.md`. The emulator uses the octagon of the nexus and the real geyser when workers mine (§0). The army's path uses the rectangles above and marks a free geyser as 3×3.

**Mineral patches** are 2×1 tiles, for mining workers exactly that. On the NavMesh a patch is a circle (§2b).

---

## 14. Insights and Derived Physics

### Mining cycle breakdown

The parts of a cycle, its length for each patch, the income of one worker and how many fit on a patch: §3.

### Gas cycle breakdown

Not known: every recording so far has its gas building beside the geyser (§4). With 3 workers these recordings give 131 loops for a cycle with a live enemy and 140 to 143 without one. Neither says anything about a building in its right place.

### Tick-boundary quantisation

A tick is 22 loops, but what a worker does is timed by the loop: arriving, mining, leaving and dropping chain within a tick (#578, #583, #584). Training, building and research finish in the first tick whose loops hold the end (`PendingCompletion`, #601).

*Not so for workers on their way to another base:* they stop at each waypoint and lose the rest of the tick (`tickTransferringWorker`, read in the code, not measured).

### Rate computation algorithm

SC2's mineral rates come in steps of 28 a minute. That is what 5 minerals in a window of 240 loops give: 5 × 1344 / 240 = 28. So SC2 *probably* counts the deliveries of the last 240 loops. No test compares this with recorded deliveries.

`EconomyTracker` does it so, with 11 ticks = 242 loops: income of the window × 1344 / length of the window.

### Snapshot-aligned spending (#579)

SC2 reports a player's statistics every 160 loops in replays (`RateCadenceDiagnosticTest`, with `-Pdiagnostic` only). `EconomyTracker` reports spending the same way: on the first tick at or after 160 loops, which is every 176 loops. The setting `rate-interval-loops` (§19) sets this and nothing else.

### Initial worker stagger

None: all 12 workers leave on loop 1 (`GameStartTest#allAreSentToP4AndLeaveOnLoop1`).

### Worker management constants

Rules of the emulator, not of SC2:

| Constant | Value | Effect |
|----------|-------|--------|
| `MAX_TRANSFER_PER_EXPANSION` | 4 | Workers sent to a new base at once |
| `MIN_MINERAL_WORKERS_BEFORE_GAS` | 4 | When workers are shared out again, nobody goes to gas if fewer than 4 would be left on minerals. A gas building that has just been finished takes up to 3 workers without asking |
| `PROBE_BUILD_ROUND_TRIP_TICKS` | 7 | A Probe mines again 7 ticks after it was sent to build |
| Builder pause (Terran) | build time, in whole ticks rounded up | The SCV is away while it builds (#601) |
| Builder pause (Zerg) | 0 | `handleBuild` does not take the Drone away |

### Expansion transfer mechanics (#614)

- **SC2 moves nobody.** In `cal-expansion-transfer` (no enemy) all workers stay at the main base to the last tick; it ends with 2625 minerals. No test holds this.
- **The emulator does**, as a player would: when a town hall is finished, up to 4 workers walk there from the fullest base and earn nothing on the way. A comparison with SC2 has to switch it off (`setAutoTransferEnabled`).
- **A new worker** goes to the base with the fewest workers for its patches. In runs with SC2's own build times it stays at the base that trained it.
- `countWorkersPerBase()` counts by the positions of the snapshot, not by those of `SimulatedWorker`. For workers per base use `workerSnapshots()`.
- `rebalanceGasWorkers()` runs at the end of `syncMineralWorkersFromGt()`, so gas at every base is filled up (#675).

### Gas worker estimation (#615)

Used by tests that replay games: gas workers = `round(gtRate / GAS_PER_WORKER_PER_MIN)`, with SC2's gas rate from the replay. The constant is 38.0, in `VespeneRateDecompositionTest` 34.0. An estimate, not a rate of SC2; dual runs do not use it. `VespeneRateDecompositionTest#sweepGasPerWorkerConstant` sweeps it.

### Race-specific production mechanics

| Race | Mechanic | Value | Notes |
|------|----------|-------|-------|
| Zerg | Parallel production | true | Several hatcheries train at the same time |
| Zerg | Zergling twin spawn | 2 per train | Supply 1.0 per train (2 × 0.5), #580 |
| All | Gas efficiency factor | 1.0 | `RaceModel.gasEfficiencyFactor()`, no race overrides it |

---

## 15. Worker-Worker Collision — DOES NOT EXIST (#826)

**Mining workers walk through each other and through a standing worker.** Held by every exact walk in a crowd: `RecordedWalkReplayTest` moves each worker as if it were alone. Seen directly in `cal-worker-collision-obstacle.json` (no enemy): a miner passes a standing Probe 21 times at 0.12 to 0.18 tiles, on the way out and home, for ten cycles, and does not turn aside (`unit-facts.py`). Two radii are 0.75.

The emulator has no steering and no collision for workers, and they are no bodies of the physics engine (#897). They go round footprints, not round each other (§0).

**What makes walks longer when patches fill up:** workers sent on at a taken dock. How often, for 8 to 36 workers: `decision-facts.py`, "N workers: sent on during a trip". Rules: §0 "Auto-mining contention".

**Discovery methodology:** one miner and one standing worker, recorded loop by loop, showed in minutes what mean distances of 36 workers had hidden for weeks. See §23.

---

## 15b. Auto-Mining Patch Selection

What SC2 does is in §0 "Auto-mining contention", counted by `profiler/decision-facts.py`. How it was found, in the order it was found: `docs/benchmarks/sc2-patch-choice-evidence.md`, history only.

---

## 16. Not Yet Modeled

What SC2 does and the emulator does not. Wrong *values* are in §7 to §13.

### Building morph unavailability

A morph that is ordered (Lair, Hive, Orbital Command, Planetary Fortress, Greater Spire) makes the building incomplete until its build time is over. A morph replayed from tracker events is there at once.

### Worker pathing: two systems

Mining at the own base has SC2's route (`PathFinder`: the footprints and the ground within 16 tiles of the town hall, §0). Gas walks, transfers and workers coming from another base use the NavMesh of §2b, asked once for each route. Its triangles do not lie on the footprint corners as SC2's do, so these walks cannot be exact. Workers that are idle, scouting or building do not walk to where they are sent; they stand still. Planned: one mesh for all (rungs 1l, 7 to 9).

### Geyser entrance queuing

One worker inside at a time (`GasSlot.MAX_INSIDE`), the others wait at the door. How SC2's workers wait has not been recorded loop by loop (rung 5).

### Place where new workers appear

| | Bottom base | Top base |
|---|---|---|
| SC2 | (127.38, 47.34) | (126.63, 161.41) |
| From the middle of the nexus | (+2.88, −1.16) | (+2.13, +1.91) |

48 new Probes, each at one of three places 11 to 13 fp apart (`decision-facts.py`, "a new worker appears"). **One base is not the mirror image of the other.**

The emulator puts a new worker on the line from the nexus to the middle of the minerals: on a circle of 2.75 round the nexus (`EmulatedGame.workerRallySpawnPos`), in runs with SC2's own build times on the 5×5 square grown by 0.375 (`WorkerSimulation.rallySpawnPos`). The latter is (127.38, 161.79) on the top base, 0.84 tiles from SC2's place. **Differs** (rung 1k). The 12 workers of the start stand on SC2's 12 tiles.

### Also not modelled

- SC2's own order of its workers on each loop; the emulator shuffles in its own way (§1b, #857).
- When SC2 leaves for a patch without a worker although it could wait (§0 "Auto-mining contention", #902).
- Cliffs between a town hall and a far patch: workers walk straight over them (rung 9). The part of the walking mesh that belongs to cliffs, ramps and other buildings (rungs 8, 9).
- Time and supply of a unit's morph (§9, §10), the delay of an inject (§7), shields of buildings (§11), warp-in at different speeds (§7).
- Acceleration per unit type (§20) and facing (§22).
- Random weapon speed (§1b).

---

## 17. Economy Calibration

### Standing rules

§0 "EmulatedGame Design Rules" and "Recording SC2 Baselines": real SC2, controlled recordings, no enemy, the same map on both sides. How the enemy is removed: `docs/protocols/sc2-recordings-reveal-map-before-killing-opponent.md`.

### Methodology — pinned calibration (primary)

Two kinds of comparison in `DualRunCalibrationTest`, both on the terrain of TorchesAIE (`terrain/Torches AIE.pathgrid`):

1. **Fixed workers** (`calibrate()`): the emulator runs the playbook SC2 ran. Compares mining.
2. **SC2's own build times** (`pinnedCalibrate()`): each Probe and building appears when and where SC2 had it (`*-buildings.json`), so that a small error does not grow through production. New workers appear at the base where SC2 counted them (`CalibrationSnapshot.workersPerBase`), or at the main base when the recording does not say.

A snapshot of the emulator leaves out workers that are building. SC2 does so while a Probe warps in a building; the emulator does it for all races.

A total that agrees says little: workers with the same phases fall into step, and the total jumps by whole deliveries.

### Results

Current numbers: §Current Accuracy.

**First delivery of a new worker in SC2:** 120 to 272 loops after it appears, without a clear trend from 13 to 31 workers, and 185 to 251 with 32 to 36 (`noenemy/first-delivery-timing-top-a`, `-bot-a`, one launch on each base). A count; no test holds it. The emulator has not been compared (rung 1k).

### Open gaps

- Which walks and decisions still differ: the ladder, `docs/sc2-worker-ladder.md`. Do not tune totals.
- Only TorchesAIE has a pathing grid (#760). One map is enough until its routes are exact.

---

## 17b. Calibration Coverage Summary

What is compared with SC2, against which data: `docs/calibration-catalogue.md`. Values of units and buildings: §7 to §13. Rules for workers: §0 "Settled rules and the tests that hold them".

---

## 18. Key Calibration Tests

Which tests exist, what they measure and how to run them: `docs/guides/test-catalog.md`. Which test holds which rule: §0 "Settled rules and the tests that hold them".

---

## 19. Quarkus Config Properties

`application.properties` is what counts, for the app and for plain tests.

**With effect:**

```properties
starcraft.physics.minerals.mining-duration-loops=22.0          # §3
starcraft.physics.steering.approach-animation-loops=24.0       # §3
starcraft.physics.worker.post-pickup-loops=8.0                 # §3
starcraft.physics.worker.deposit-duration-loops=0              # §3
starcraft.physics.minerals.cargo=5                             # rich-cargo=7
starcraft.physics.worker.speed=3.9375                          # gas entry distance only
starcraft.physics.minerals.obstacle-radius=0.5                 # patches on the NavMesh grid, §2b
starcraft.physics.geometry.patch-hw=1.0                        # exact fp 4096
starcraft.physics.geometry.patch-hh=0.5                        # exact fp 2048
starcraft.physics.geometry.nexus-hw=2.5                        # exact fp 10240
starcraft.physics.geometry.nexus-hh=2.5                        # exact fp 10240
starcraft.physics.geometry.nexus-chamfer=1.5                   # exact fp 6144
starcraft.physics.geometry.arrival-outline-radius=0.375        # exact fp 1536
starcraft.physics.geometry.worker-deposit-radius=0.375         # exact fp 1536
starcraft.physics.gas.harvest-duration-loops=31.7              # §4
starcraft.physics.gas.cargo=4
starcraft.physics.gas.entry-speed-fraction=0.6
starcraft.physics.gas.deposit-lock-loops=8.0
starcraft.physics.worker.arrival-threshold=0.07                # gas, transfers and open ground only
starcraft.physics.worker.deceleration=4.9                      # gas entry distance only
```

`rate-interval-loops` with the prefix `starcraft.economy.` (spending snapshot, §14) is not in `application.properties`; the default 160 is in `EconomyConfigProducer`.

**No effect:** the value is loaded or declared, but nothing in the simulation uses it (#856).

| Property | Value | What decides instead |
|---|---|---|
| `minerals.patch-distance` | 7.0 | nothing |
| `worker.acceleration` | 4.9 | `VelocityBlend.ACCEL`; `PhysicsUnit` has its own 4.9 for army units (since #897) |
| `worker.collision-radius` | 0.75 | Workers do not collide (§15) |
| `worker.min-mineral-workers-before-gas`, `worker.max-transfer-per-expansion` | 4, 4 | Constants in the code, §14 |
| `gas.approach-docking-loops` | 11.5 | nothing |
| `gas.deposit-congestion-per-worker` | 0 | nothing while the drop takes 0 loops: it would lengthen the drop, which is then skipped |
| `gas.rich-cargo` | 6 | nothing: rich geysers give 4 like the others |
| `gas.building-radius`, `gas.max-workers-per-geyser`, `gas.max-inside` | 1.5, 3, 1 | `GAS_BUILDING_RADIUS_FP`, `GasSlot` |
| `minerals.patch-radius`, `close-patch-distance`, `far-patch-distance`, `close-patch-minerals`, `far-patch-minerals`, `patches-per-base`, `close-patches-per-base`, `max-miners-per-patch` | – | `MineralPatch` |
| `steering.reroute-threshold-loops` | 30 | nothing |
| `geometry.worker-dock-radius` | 0.353 | nothing (tests only, #872) |

(The names have the prefix `starcraft.physics.`; all of them stand in `application.properties`.) Two `@WithDefault` values in `PhysicsConfig` differ from the file: the arrival threshold 0.17 against 0.07 and the approach 23 against 24 (#864). They would only count if the file did not set them.

**Constants in the code, not in the config:**
- `VelocityBlend.CAP`, `ACCEL`, `TURN_AT_ONCE`; `PathFinder.CLEARANCE_FP`, `RADIUS_FP`: §0, §2
- `BaseLayout.REACH`: the ground 16 tiles round the town hall. Ours, not SC2's. Said to change no recorded walk between 14 and 24; no check holds that
- `WorkerSimulation.WORTH_WAITING_LOOPS` (25 loops) and `RECENTLY_MINED_WINDOW` (170 loops): §0 "EM as built"
- `MineralPatch.madeUp`: the patches where the map gives none, §5
- `GasSlot.MAX_INSIDE` (1), `GasSlot.ENTRY_LOCK_DURATION` (0): §4
- `SimulatedWorker.ARR_THRESH_FP`: 0.07 a second time, fixed; the setting does not change it
- NavMesh of the army: §2b
- Left over from older models, no effect: `ACCEL_STEP_FP`, `DECEL_STEP_FP`, `DT_FP`, `discreteStopDist`, `PATCH_GATHER_RADIUS_FP`, `HARVEST_RANGE_FP`, `WORKER_DOCK_RADIUS`, `DEPOSIT_DISTANCE`, `WAIT_ABSORPTION_THRESHOLD`, `WorkerSimulation.MIN_APPROACH_AFTER_WAIT`, `TILE_CENTER_SNAP`, `WAYPOINT_SPEED_RESET`, `WAYPOINT_SPEED_FACTOR` (#856, #894, #872), `OPTIMAL_WORKERS_PER_BASE`, `MINING_START_DELAY_TICKS`

---

## 20. SC2 Engine Architecture

### Fixed-Point Arithmetic (20.12)

SC2 uses 32-bit signed fixed point: 1 sign bit, 19 bits before and 12 after the point. The smallest step is 1/4096 = 0.000244 tiles, "1 fp". Recorded positions times 4096 come out whole.

The walk of a worker uses whole fp from start to end: one normalise that multiplies by the inverse length bit by bit, no angle, no sine table. The speed is the length of the last step, so rounding feeds back into the speed. Rule and evidence: §0 "How SC2 takes one step"; held by `VelocityBlendTest` and `RecordedWalkReplayTest`.

**Sine and cosine table:** `SC2SinLUT` holds 91 values taken from SC2 (`sc2-sin-cos-exact.csv`). The walk of a worker does not use it.

### Simulation Rate

SC2 runs 16 loops per editor second at every game speed, and 22.4 loops per real second at Faster. From values of the editor:

| Value in the editor | Per loop | Example |
|---|---|---|
| Speed (tiles per second) | / 16 | Probe 2.8125: 720 fp |
| Acceleration (per second twice) | / 256 | Probe 2.5: 40 fp |
| Rate (energy, turning) | / 16 | 999.84° per second: 62.5° |
| Time (seconds) | × 16 | Marine 25 s: 400 loops |

With real seconds at Faster the numbers are 22.4 in place of 16, *but only for values already scaled* by 1.4 (speeds, rates) or 1.96 (acceleration), see §1. Mixing the two is what is wrong in the energy (§7), the Marine and the upgrade times (§9).

### Paths and obstacles

Measured for mining workers: §0 and `docs/sc2-path-finder.md`. Whether units of other sizes keep other distances is not known.

### Unit Movement Archetypes

From SC2's data (`UnitData.xml`, `liberty` unless said otherwise), not from recordings:

| Group | Acceleration | Turning rate (degrees per editor second) |
|---|---|---|
| Marine, Marauder, Reaper, Zealot, Stalker, Zergling, Roach, Hydralisk, Ravager, Queen | 1000: top speed on the first loop | 999.84 |
| Hellion, Immortal, Colossus | 1000 | not looked up |
| Siege Tank, Thor | 1000 | 360 |
| Probe, SCV, Drone | 2.5 (`LateralAcceleration` 46) | 999.84 |
| Mutalisk, Phoenix, Banshee | 3.5 (`void`), 3.25, 3.25 | 1499.94 |
| Viking, Corruptor | 2.6, 3 (`voidmulti`) | 999.84 |
| Brood Lord, Tempest | 1.06, 3 (`voidmulti`) | not looked up |

So **of the units looked up only workers and flyers gather speed.** The emulator gives every army unit 4.9 (`PhysicsUnit`). **Differs** for every army unit on the ground.

### Ideas from community sources

Not checked against recordings. For the army, later:

- Units have a radius for terrain and hard contact, and a wider one (`SeparationRadius`) that only steers. Mining workers use neither against each other (§15).
- A moving unit pushes an idle one of its own side away; one that holds its position or attacks is not pushed; enemies never make room.
- Order of work in one loop: look at the path again, steer, turn and change speed, move, push apart.
- Flyers ignore the walking mesh. Reaper and Colossus cross cliffs. Interceptors circle round their Carrier.

### Diagnosing a walk that differs, for any unit

What worked for the Probe, in this order. The first step that fails is the one to work on.

1. **One unit, no enemy (`opponentRemoved`), one launch per walk.** Record (loop, x, y). Turn positions into whole fp: `round(x * 4096)`. They come out whole.
2. **Steps, not totals.** Put SC2's position and velocity into the emulator, let it take one step, compare. An error of 1 fp is rounding, a larger one is aim, speed or braking. Do not carry on with the emulator's own position: one early error then spoils all later loops.
3. **Speed.** The length of the step tells whether SC2 sped up, held or braked on that loop. For a new unit read off acceleration and top speed on a straight, level walk first.
4. **Aim.** From the step and the old velocity work out which points the unit can be steering for. One loop allows many points, a run of loops only one.
5. **When it changes its mind.** Collect all recorded switches, with those that were *not* taken just before. The rule must split them without exception.
6. **Then write the rule, with a test that compares every loop.** No tolerance: 1 fp is a finding.

For a new unit record four walks: straight over open ground, turning back, round one building, and two units through a gap. Which one differs first tells which rule is missing.

---

## 21. Per-Unit Trace Comparisons

One lone Probe is at SC2's exact position on every loop, on all 8 patches of both bases (`LiveWorkerCycleTest#loopsAtSC2sExactPosition`); state of all rules: §0 "Settled rules and the tests that hold them". It is never moved to a dock point: it takes its full last step and stops inside the outline, on P0 of the bottom base 87 fp inside, on P0 of the top base 129.

No other unit has been compared loop by loop. Method: §20 "Diagnosing a walk that differs, for any unit".

---

## 22. Facing Angle — Decoupled from Velocity

**A Probe's walk does not depend on its facing.** It moves in the right direction from the first loop while the facing still turns. Held by every exact walk: none of them knows the facing (`RecordedWalkReplayTest`).

**It turns round in 3 loops** at the nexus (`decision-facts.py`, "a turn at the nexus takes 3 loops"). The steps, in `noenemy/mineral-1w-facing-top-a` and `-bot-a`, at patch and nexus, read off by hand, no test:

| Loop | Turns by | Speed |
|------|-------------|-------|
| 1 | 62.5° at the patch, 65° at the nexus | 0.0095 |
| 2 | 57.4° | 0.0192 |
| 3 | 57.6° | 0.0289 |
| 4 and later | 0° | rising |

`UnitData.xml` gives a turning rate of 999.84° per editor second, 62.49° per loop. That is near the largest step but no hard limit: 65° occurs on every trip home. Why the second and third step are smaller is not known.

**Other units: undecided.** Only the Probe is recorded. Community sources say that infantry walks like it, and that flyers and vehicles are bound to their facing.

**The emulator has no facing** (`SimulatedWorker`). It will be needed for weapons, which fire only within an angle. It must not enter the position of a worker.

---

## 23. Investigation Methodology

### Triage: where to start

| Symptom | First check |
|---------|------------|
| One worker's walk differs | §0: `RecordedWalkReplayTest`, then §20 "Diagnosing a walk that differs" |
| Right in the walk tests, wrong in the game | §0 "In which set-ups the walk is exact"; run `OneWorkerEverySetUpTest` |
| Walks right, income wrong with many workers | §0 "Auto-mining contention": who stays, who leaves, where to. Record the orders |
| Two runs of the emulator differ | Rule 3 below, and §1b |

### Rule 1: Isolate to minimum data first

**Start from one worker, recorded loop by loop. Never calibrate from totals or means.** One worker; then one worker and one obstacle; then two workers; then many. A step that is not exact makes the later ones meaningless.

### Rule 2: Incremental feature isolation for non-determinism

When two runs of the emulator differ, add one feature at a time: 12 workers alone, then training, Chrono Boost, one building, several, a second base. The first that differs has the cause. Then switch off parts within it.

### Rule 3: Check collection ordering before anything else

**Runs that differ within one JVM almost always come from the order of a collection.**

| Collection type | Safe to go through? | Why |
|----------------|--------------------|----|
| `ArrayList`, `LinkedHashMap`, `LinkedHashSet` | Yes | Insertion order |
| `TreeMap`, `TreeSet`, `EnumMap`, `EnumSet` | Yes | Sorted |
| `HashMap`, `HashSet` with `String` or `Integer` keys | Yes | Hash codes are the same every time |
| `HashMap`, `HashSet` with objects without their own `hashCode()` | **NO** | `System.identityHashCode()` changes from object to object |
| `IdentityHashMap` | **NO** | The same |
| Made with `of` or `copyOf` of `Map` and `Set` | **NO** | The order changes from one JVM to the next |

`TwoFreshGamesTest` holds that two fresh games in one JVM are equal (#843).

### Rule 4: Three-run pattern analysis

Run three times, not twice. Only the first differs: the first run leaves something behind (a static). All differ, or another one each time: order of a collection (Rule 3).

### Rule 5: JIT is rarely the answer

Run with `-Xint`. If the runs still differ, it is not the JIT. Java 17 and later calculate `double` strictly (JEP 306).

What has been tried and failed: `docs/sc2-dead-ends.md`.
