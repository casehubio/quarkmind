# SC2 Simulation Physics Constants

Living reference for every physics constant in QuarkMind's EmulatedGame simulation.
Each entry documents value, source, and confidence level.

**READ THIS DOC BEFORE DIAGNOSING ANY ECONOMY ACCURACY ISSUE.** Many problems have already been investigated, root-caused, and fixed. Check the index below before re-investigating.

**Everything here is meant to be true of the code and the recordings as of 2026-12-28.** On that day the whole document was read against the code, the tests and the recordings. Two things are kept as they were on their day, and say so: the log of the path finder in §0, and the chain of evidence in §15b. Models that were replaced, and the calibration results that belonged to them, are in `docs/benchmarks/sc2-physics-history.md`. When a section and §0 disagree, §0 is right and the section is a mistake to be fixed.

**Evidence.** A recording with a live enemy is no evidence, at any loop (`CLAUDE.md`, first gotcha). Since 2026-12-28 the walking rules, the 12-worker start and what SC2 decides at a dock are shown by recordings without one ("Settled rules and the tests that hold them"). A count marked *old recordings* had an enemy in most of its files: it tells how a rule was found and proves nothing. Those files lie in `profiler/live-enemy/` and `calibration/live-enemy/`; no test and no script reads them, and every set-up was recorded again without an enemy (#899).

**Units.** A *fp* is SC2's smallest step, 1/4096 of a tile. A *loop* is one SC2 game loop, 22.4 per second. *EM* is our emulator. *w/p* is workers per patch. P0 to P7 are the eight patches by distance from the nexus (list in §15b).

## 0. Standing Rules, Hard Gates and SC2 Recording

The permanent rules for all EmulatedGame physics work, how SC2 workers walk and choose patches, what the emulator does today, and how to record SC2. What is worked on, and in which order: `docs/sc2-worker-ladder.md`. §15b "VERIFIED" holds the evidence for how SC2 workers choose patches.

### EmulatedGame Design Rules

These rules are permanent — they apply to all EmulatedGame physics work, regardless of the current priority.

**Before any economy accuracy investigation, read this section and the "Resolved Issues — Quick Scan" index below it.** This document records all resolved issues, starting conditions, calibration results and known gaps. Many problems have been investigated and fixed in prior sessions.

- **No approximations. Replicate SC2's actual mechanisms.** If SC2 uses rectangular tile footprints, use rectangular tile footprints. If SC2 uses per-loop simulation, simulate per-loop. If SC2 uses a flow-field pathfinder, don't substitute a formula. Every approximation — a radius for a rectangle, a formula for a simulation, a constant for a dynamic system — is a compensation by another name. It can never be exactly correct and it creates a treadmill of re-calibration. When you don't know how SC2 does something, investigate first. If investigation is infeasible, document the approximation explicitly as a known gap with an issue to replace it.
- **SC2 recordings before geometry changes.** Never change dock, deposit, or interaction geometry based on documentation alone. Look in `docs/sc2-recordings-index.md` for per-loop positions at the affected angles, or record them. See Gate 1 below.
- Never use compensation constants. If the EM doesn't match SC2, fix the root cause.
- **Worker positions, speeds and distances are whole fp, never `double`** (`SC2Fixed`, `VelocityBlend`). Income is `double`, with no whole-number rounding anywhere in the income path. The physics engine (`PhysicsEngine`) still computes in `double`, for army units only (#913).
- **Real SC2 is available.** The SC2 client is installed and `PlaybookSC2RecorderTest` drives it via the API. Always record controlled baselines from real SC2 — never approximate.
- **Calibrate from controlled SC2 dual-run baselines only.** Oracle replays (blizzard ladder, tournament packs) have combat, scouting, harass, variable builds — they confound physics with player behaviour and cannot isolate economy accuracy. Create isolated playbooks (economy-only, specific scenarios) and record SC2 baselines for them.
- **No live enemy in a recording.** Reveal the map, then kill everything of the enemy but one town hall, on every loop, by debug command. The Maven profile `sc2` does it (`QuarkusSC2Transport.removeOpponent`). Killing at the start alone is not enough: SC2 gives us only the units in sight, so an unseen base lives on. The file must hold `"opponentRemoved": true`. Recordings for economies (`calibration/`, `multi-run/`) do not have it yet: `PlaybookSC2RecorderTest` has to write it before they are made again.
- **Use real maps and real terrain.** The TorchesAIE 160×208 pathing grid is recorded at `terrain/Torches AIE.pathgrid` and loaded via `MapTerrainCache`. The EM must run on the same map terrain as SC2 — flat grids, synthetic maps, or coordinate offsets create noise that masks real physics errors. If a comparison runs the EM on different terrain from SC2, the results are not valid for calibration.
- **Empirical over Liquipedia.** Liquipedia values are reference points for sanity-checking, not calibration targets. Liquipedia rates assume idealised conditions (close distances, no contention) that diverge 5-30%+ from real SC2 at standard map distances. When empirical SC2 data conflicts with Liquipedia, record both values and the delta in `docs/sc2-physics-constants.md`, but always use the empirical value.
- Per-tick delivery deltas must be exact multiples of 5 (mineral cargo). Non-5-multiples indicate a compensation factor artifact.
- SC2 randomises event processing order per game loop ([PySC2 docs](https://github.com/google-deepmind/pysc2/blob/master/docs/environment.md#determinism-and-randomness)). The EM shuffles worker processing order per loop via `Random(42)` in `WorkerSimulation` (#634): mineral workers and gas workers on every loop, and mineral workers once more at the end of a tick, when waiting workers take free patches. See §1b.
- **Rectangular footprints, not radii.** SC2 buildings and resources have rectangular tile footprints on the pathing grid — never radii. Use radii only where SC2 genuinely uses radii (unit-unit collision). For pathing grid obstacles, building collision (`enforceWall`), and edge-point calculations, use rectangular tile footprints from `SC2Data.buildingFootprint()`. See #733.
- **Mining workers do NOT collide with other workers.** SC2 per-loop recording (#826) confirmed: workers walk straight through other workers (0.131u closest approach vs 0.75u collision diameter, 10 consecutive cycles, both gather and return legs). The longer walks at moderate saturation come from workers being sent on to another patch when they reach an occupied dock (§15b VERIFIED). Workers do go round footprints: patches, buildings, walls. The emulator does this for the neighbour patches and the worker's own nexus by SC2's own path finder (`PathFinder`, rung 1o). See §15.
- **Isolate to minimum data before calibrating.** Always start physics debugging from one worker, no obstacles, per-loop trace. Add complexity incrementally: one obstacle, then two workers, then full saturation. Never calibrate aggregate statistics (mean walk distance across 36 workers) without first understanding single-worker behavior. Shape-function calibration from aggregate data wasted weeks — a single-worker-plus-obstacle trace revealed the fundamental model gap in minutes.
- **For non-determinism: incremental feature isolation, then collection ordering check.** Test progressively more complex scenarios (economy only → +training → +buildings → +expansion) until the divergence appears — the first failing scenario identifies the trigger. Run three instances, not two (the three-run pattern reveals whether it's a static leak, JIT, or identity-hash ordering). Then search for `IdentityHashMap`, `HashMap`/`HashSet` keyed by objects without `hashCode()` override, and `.values()`/`.keySet()` iteration on them. See §23 for the full methodology.

---

### External sources — check these before working a mechanism out

**Standing rule: before working out from recordings how SC2 moves, turns, finds a path, pushes or rounds, look here first, and add what you find.** SC2's recordings decide; a source only gives ideas and names. The list was saved once on 2026-12-22, on a branch that never reached this one, and was found again on 2026-12-25.

*StarCraft II: measured, reverse-engineered or official*

| Source | What it gave us | Not looked at yet |
|---|---|---|
| **SC2 Math blog**: https://sc2math.wordpress.com ([SCV acceleration](https://sc2math.wordpress.com/2010/09/10/scv-acceleration/), [game tick](https://sc2math.wordpress.com/2010/09/05/game-tick/), [units](https://sc2math.wordpress.com/2010/08/27/units/)) | Top step 720 fp, 40 fp faster or slower per loop. Equal to the emulator | Its other posts |
| **sc2-arcade-watcher**, file formats: https://github.com/sc2-arcade-watcher/sc2-file-format-docs | Has notes on ground movement and pathing | Those notes, for path finding |
| **Simulating Starcraft**: https://walnut356.github.io/posts/simulating-starcraft-p1/ and [part 2](https://walnut356.github.io/posts/simulating-starcraft-p2/) | Fixed point with 12 fractional bits | Movement, if later parts exist |
| **cis5603**, a clone measured through the API: https://github.com/liyihai-official/cis5603 (`docs/en/fixed-point.rst`, `sc2_pathing/sim/navmesh.py`) | Positions are multiples of 1/4096. Shortens each triangle edge along itself: right at the patches, wrong where an edge runs back along a side. Turns the steps of a cliff into slanted edges: right (chunk T) | — |
| **SC2GameData**: https://github.com/SC2Mapster/SC2GameData (`UnitData.xml`, `FootprintData.xml`; read all layers, `void.xml` replaces parts of `liberty.xml`) | Footprint shapes, unit speeds, acceleration; the order of a footprint's corners, which decides how the mesh is cut (chunk I) | Fields on path finding; `Shape/Borders` |
| **Galaxy reference**: https://mapster.talv.space/galaxy/reference and https://mapster.talv.space/data/class_c_unit.html | `SquareRoot` and its fixed type; meaning of the unit fields | Pathing functions |
| **SC2Mapster**: [square root thread](https://web.archive.org/web/20190720204110/https://www.sc2mapster.com/forums/general/general-chat/232596-starcraft-2-square-root-function-behaviour), [type Fixed](https://sc2mapster.fandom.com/wiki/Types/Fixed), [chat logs](https://infobot.rikers.org/%23sc2mapster/) | Script square root is exact, cut down to 1/4096 | — |
| **SC2 editor guides**: https://s2editor-guides.readthedocs.io ([maths functions](https://s2editor-guides.readthedocs.io/New_Tutorials/03_Trigger_Editor/045_Math_Functions/)) | Rounding of script reals; does not apply to unit steps | — |
| **Blizzard's API**: https://github.com/Blizzard/s2client-proto (`docs/protocol.md`), https://github.com/Blizzard/s2client-api, [PySC2 on randomness](https://github.com/google-deepmind/pysc2/blob/master/docs/environment.md#determinism-and-randomness) | Same seed, same game; positions are fixed point | — |
| **TeamLiquid**: https://tl.net/forum/starcraft-2/258268-acceleration-and-deceleration | Timed trips, no formula | Other threads on path finding |
| **Liquipedia**, speeds: https://liquipedia.net/starcraft2/Speed | For a rough check only | — |

*Path finding*

| Source | What it gave us | Not looked at yet |
|---|---|---|
| **Blizzard's talk, GDC 2011**, "AI Navigation: It's Not a Solved Problem - Yet": https://gdcvault.com/play/1014514 (older notes of ours give https://www.gdcvault.com/play/1012369/) | Heard on 2026-12-25 from the free video, by machine transcript, so single words may be wrong. See "What Blizzard said" below | The slides; how points are smoothed is not said |
| Summaries: https://gamedev.stackexchange.com/questions/191954, https://howtorts.github.io/2014/01/06/pathing-literature-review.html, https://gamedev.net/forums/topic/648438-how-to-do-starcraft-2-pathfinding/ | The above | — |
| **Triangulation A* (TA*)**, Demyen and Buro 2006: [thesis](https://era.library.ualberta.ca/items/3075ea07-5eb5-44e9-b863-ae898bf00fe1/view/0b3f3ece-223f-4006-aeab-c497f5f8aa59/MR22249.pdf), [source](https://skatgame.net/mburo/tastar-aiw.tgz) | Its co-author writes that SC2 uses [a variant of it](http://drops.dagstuhl.de/opus/volltexte/2013/4333/pdf/4.pdf) (section 2.4). Same mesh and funnel; it goes round corners in arcs, SC2 in straight pieces | Its search cost, for the open question which way round (G1). Its lower bound failed (row 6) |
| **Kallmann**, dynamic constrained Delaunay: [PDF](https://infoscience.epfl.ch/record/100269/files/Kallmann_and_al_Geometric_Modeling_03.pdf) | Puts footprints in one by one. With four corners on one circle the cut depends on the order they go in | Answered: the order decides every cut (chunk I) |
| **Detour**: https://github.com/recastnavigation/recastnavigation (`DetourPathCorridor.cpp`) | Also leaves out points near the unit, but at 0.01, and it smooths forwards | — |
| **jdxdev**, RTS path finding: https://www.jdxdev.com/blog/2021/07/06/rts-pathfinding-2-dynamic-navmesh-with-constrained-delaunay-triangles/ ([all posts](https://www.jdxdev.com/blog/author/jdtec/)) | Its way of moving corner points by the radius does not fit SC2 | — |
| **Funnel**: http://digestingduck.blogspot.com/2010/03/simple-stupid-funnel-algorithm.html, https://gabdube.github.io/articles/navmesh_pathfinding/navmesh_pathfinding.html | The funnel | — |

*Brood War, the older engine. Ideas only: its step uses 256 directions and does not carry over*

| Source | What it gave us | Not looked at yet |
|---|---|---|
| **OpenBW**: https://github.com/OpenBW/openbw (`bwgame.h`, `util.h`); in Go: https://github.com/marianogappa/openbw-go | How speed and direction are kept; its multiply rounds down | Its path code: storing a path, taking the next point, searching again |
| **Inside Brood War**: https://marianogappa.github.io/inside-brood-war/ | — | All of it, for path finding |
| https://github.com/Cralex/starcraft-broodwar (Rust), https://makingcomputerdothings.com/brood-war-api-the-comprehensive-guide-unit-movement-and-worker-behavios/ | — | Both |

*What Blizzard said (James Anhalt, GDC 2011, https://www.gdcvault.com/play/1014514, about minute 3 to 15 and 56).* Constrained Delaunay triangulation. Terrain goes in first, then the footprints of buildings; when a building dies the stored mesh is taken and all buildings are put in again. The target's footprint is marked as the goal for the search. Every corner is grown by the unit's radius, then the funnel runs. A unit stores only the next two steps of its path. Before any path finding there is one straight line test to the target. Units collide with the same mesh, in fixed point. This agrees with the path finder of #916. It does not say how points are smoothed or when the next point is taken. The other link, 1012369, is a different talk.

Notes on what each source said about rounding: `docs/specs/issue-841-cached-vs-per-loop-direction/2026-12-22-direction-investigation-notes.md`. Sources for replay data (Spawning Tool, SC2EGSet, AI Arena): `quarkmind-sc2/replays/replay-index.md`.

---

### Walk Distance Accuracy (TorchesAIE)

**One worker alone is exact:** SC2's position on every loop, to and from all 8 patches (rung 1i below). Walk distances are only a check on many workers at once. They say nothing about the route.

**SC2 walk distances without an enemy (mean trip, from the drop at the nexus to the cargo, as far as walked).** Counted on 2026-12-28. All workers made by debug command on loop 44 and sent to P0 on loop 46, 1000 to 1300 loops, two launches on each base; the number of workers never changes.

| w/p | Workers | SC2 mean | Trips | Bottom base | Top base | Recordings in `noenemy/` |
|---|---|---|---|---|---|---|
| 1.0 | 8 | 2.925u | 306 | 2.923u | 2.928u | `gate1-8w-p0-long-*` |
| 1.5 | 12 | 3.005u | 340 | 3.036u | 2.975u | `gate1-12w-p0-*` |
| 2.0 | 16 | 3.067u | 480 | 3.056u | 3.078u | `gather-16w-p0-long-*` |
| 3.0 | 24 | 4.035u | 588 | 4.064u | 4.006u | `gather-24w-p0-long-*` |
| 4.5 | 36 | 4.363u | 568 | 4.323u | 4.403u | `gather-36w-p0-long-*` |

- **The targets in the code are older:** 2.92, 2.99, 3.162, 3.948 and 4.296u (`ApproachSteeringReference`, `WalkDistanceInstrumentationTest`, `RerouteDiagnosticTest`). They were counted the same way on recordings with a live enemy (`mineral-8w`, `mineral-12w`, `like-for-like-*` run 3 to 6). They differ from the table by up to 3%. They hold no rule and are not worth changing before rungs 3 and 4 compare decision by decision. *No test holds the table above; it is a count.*
- *From production* (the nexus trains them, `like-for-like-*` run 1 and 2, no enemy): 3.06u with 16 workers, 3.44u with 24, 3.54u with 36. Only 271 loops of each launch have exactly that many workers, 18 to 30 trips.
- **How the workers came does not matter, only that both sides start the same** (decided 2026-12-25). Start the emulator from the recording's first loop, with the same workers in the same places, and compare loop by loop, not mean against mean.
- **SC2 does not repeat itself for ever.** Two launches with the same start are equal at first and part when two workers reach a dock together: between loop 61 and 91 with 8 to 36 workers all sent to P0, never for the 12 workers of the real start (500 loops, `GameStartTest#twoLaunchesAreTheSame`). Up to that loop the emulator must be equal; from there each decision is compared from SC2's own state just before it. The means of two launches of one kind differ by up to 7%.
- File names are no worker counts: `mineral-16w-run1` had 23 probes, `mineral-24w-run1` 28 to 30.

#### How a worker walks

The rules in one place. Evidence, tests and dead ends are further down in this section, under the rung in brackets. All in whole fp, one loop at a time (`SimulatedWorker.moveOneLoop`).

| What | Rule | Rung |
|---|---|---|
| Target | The *centre* of the patch, or of the nexus on the way home | 1i |
| Aim | The target, or the next point of SC2's path when the straight line there comes within 1024 fp of another footprint (`PathFinder`). All details: "One path finder in place of the small rules" below | 1e, 1h, 1o |
| Letting go of a point | When it is nearer than the last step was long. Only the last point of the path also when the line to the target's centre is clear, or within 1024 fp; then the worker searches again | 1e, 1o |
| Speed | 40 fp per loop faster or slower each loop, at least 40, at most 720. A step that comes out longer than 720, if only by rounding, as (5, 720), is cut back, pushed off a footprint or not: unit vector times 720, rounded down on the map's axes (chunk L below) | 1d, 1o |
| Push | Off every patch in its way to 1024 fp, one side after the other. Longer than 720 by that push: half the step, pushed again. The next step starts from 720 at most | 1o |
| Direction | 16 parts new direction, 15 parts old one, made to length 1 by SC2's own rounding | 1d |
| Brakes | When `position + velocity * n / 2` lies inside the target's outline, n being the loops it needs to stop | 1g |
| Outline | Footprint grown by 1536 fp (0.375 tiles, the worker's radius) with round corners. The nexus footprint has its corners cut by 6144 fp (1.5 tiles) | 1a, 1b |
| End of the walk | The first loop inside the outline. The worker stands where that step ended; it is not moved to a dock point | 1a |
| At the patch | Cargo 46 loops after landing, first step home 54 loops after landing | 1c |
| At the nexus | Drops the cargo on landing, first step out on the next loop, from rest | 1b |

There is no dock point: where a worker stops follows from where it came from. That is also why workers sharing a patch stop at different places (§15b Finding 6).

#### In which set-ups the walk is exact, and where these rules are not used

**Measured 2026-12-24 (rung 1m, #897), again 2026-12-25, one worker, the eight recordings `debug-create-1w-p0..p7`, 3573 loops.** The game adds two things to the worker code: map terrain with a NavMesh, and the physics engine. Until #897 both spoiled the walk.

| Set-up | Before | Now | Test |
|---|---|---|---|
| Worker code alone (`WorkerSimulation`) | 3573 | 3573 of 3573 | `LiveWorkerCycleTest`, `RecordedWalkReplayTest` |
| With the TorchesAIE terrain grid and its NavMesh | 3148 | 3573 of 3573 | `OneWorkerEverySetUpTest#withTerrain` |
| With the physics engine, no terrain | 1 | 3573 of 3573 | `OneWorkerEverySetUpTest#withThePhysicsEngine` |
| The whole game with both, as in **production** (`EmulatedEngine`, `EmulatedSC2Server`) | 1 | 3573 of 3573 | `OneWorkerEverySetUpTest#inTheWholeGame` |

- *Physics engine.* Workers and MULEs are not bodies of the engine. They take their step in `WorkerSimulation.stepOneLoop` by `SimulatedWorker.moveOneLoop`, with the engine on or off. The engine moves army units only, by its own formula in `double` (#913).
- *NavMesh.* A worker whose nearest base is its own walks to minerals and home by the rules above. Only a worker that comes from another base gets a NavMesh path (`WorkerSimulation.setTargetWithPathFp`).

Not by these rules yet:

- Gas walks, transfers between bases and open ground: the NavMesh gives the way, the step is the worker's (rungs 1l, 7).
- **Cliffs.** A town hall that is not at a mineral line gets every patch within 12 tiles, and its workers now walk there straight, also over a cliff edge. In the pinned two-base recordings this concerns 2 of 11 patches of the second base (Terran) and 2 of 2 (Zerg), all more than 10 tiles away; at the start base patches are 6.0 to 7.6 away. Rung 9.

#### Auto-mining contention — what SC2 does and what the EM does (#840 implemented)

**§15b "VERIFIED" is the authority and holds the evidence; this is the summary.** Always record order targets (`HarvestGatherOrderTraceProfilerTest`, `SustainedMiningOrderTraceProfilerTest`) — never infer a worker's patch from positions.

**SC2, verified from unit orders:**

**When a worker's patch changes**

- A worker always walks to the patch its order targets. Nothing is checked before it sets out and nothing changes mid-walk.
- Its target can change only on arrival at that patch's dock, and only if another worker is already there: 7178 of 7178 changes. The new target shows on the next loop (7159) or the one after (19, 18 of them with 16 or more workers created). A worker that queues is never sent on later.
- Arrival is the first loop within 0.375u of the 2×1 footprint, so the outline has rounded corners. The dock point is where the worker's own straight approach line crosses that outline, first loop inside. Workers sharing a patch have no separate dock slots.
- Retargets chain dock to dock (up to 6 hops in one trip).
- There is no home patch. The next trip targets the patch last mined (15648 of 15648).
- Harvest is a fixed timer: 45 loops after the first loop at rest, so the cargo shows 46 loops after landing. Then an 8-loop pause. An interrupted harvest keeps nothing: no partial cargo, and the next harvest takes the full time (20 recordings, broken off after 10, 25 and 40 loops). A worker in its pause does not count as an occupant: **the patch is free on the loop the cargo appears.** The next cargo there comes 46 loops after that, or after the next worker has landed, whichever is later (13243 of 13244; against it `production-ramp-36w-bot-a` 2031, one loop late, not explained). First come, first served (1618 of 1618). The pause lasts 8 loops, whoever mines beside it (16727 of 16727). All three are held by `decision-facts.py`.

**Stay or leave**

Counted on recordings without an enemy by `profiler/decision-facts.py`, in the build by `RecordingScriptsTest#sc2DecidesAsWritten`:

| At the dock | SC2 | For / against |
|---|---|---|
| Nobody any more: the miner there has finished | The arriving worker stays | 40 / 0 |
| One worker, 25 loops or fewer left, or it has not begun | It stays | 2457 / 20 |
| One worker, 26 or more left | It leaves exactly when an acceptable patch exists | 1754 / 0 |
| Two or more | It leaves exactly when another patch has fewer, those at the dock and those sent there counted alike | 2924 / 1 |

- **Each worker sees the others as they stand at its own turn (#925, 2026-12-29).** The table counts that way. SC2 handles its workers one after another, in the order of its unit list, new on every loop (§1b). Those the list names before the arriving worker stand as this row of the recording has them, with the orders the next row shows; those after it stand as one loop earlier. A miner whose cargo shows one loop later has finished: it is not there. *Counted against SC2 itself where the list was recorded:* 7175 of 7196 decisions. Everybody seen as on the row: 165 wrong. As one loop earlier: 302. The list read the other way round: 430 (`IDEAS`, "its turn: ..."). So the list is the order of the work, and not only an order of display.
- *Acceptable* = no worker that was sent on is already walking to it, and its dock is empty or holds one worker with 25 or fewer loops left, seen at the turn.
- *The one exception:* `production-ramp-36w-top-a` L5035 (two or more there; SC2 stays). Open. The 20 are "3 against none", next line.
- *Where a recording begins in the middle of a game* some workers are walking to a patch on its first row, and no row tells whether they come from the nexus or were sent on from another patch. Only who was sent on counts there, so a decision that hangs on it is not counted, and in `ArrivalDecisionTest` it is "not known". Where the first steps tell it (a worker gains 40 fp per loop from a stand) it was the second: in `clean-24w-bot-a` L2201, `clean-24w-top-a` L2228, `mineral-24w-top-a` L4405 and `mineral-36w-bot-a` L6542 the patch the emulator chose had a worker coming from another dock.
- *3 against none:* all 21 leaves at 24 or fewer go to a patch that has no worker at all; in 18 of them its own patch has 3, itself counted, in 3 it does not. In old recordings 4 against 1 stays, so it is not a difference of 3. A worker on its first walk to a patch does not count for it.
- *Exactly 25 left on the row* is no case of its own any more: listed before the miner the worker sees 26 and leaves (66 of 73; in the other 7 no patch was acceptable), listed after it it sees 25 and stays (74 of 74). The smallest proof: `fix-p0-q25-top-a` and `-b`, loop 220, every worker at the same place with the same order, only the list differs, and SC2 decides differently (`SeenAtItsTurnTest`).
- *Two or more at the dock.* Until 2026-12-28 this said "always leaves, 189 of 191", from recordings with at most 23 workers. Then it was "nearly always up to 17 workers, every second time with 24 and 36" (751 of 776, 1465 of 3203). Both were the rule in the table: with few workers some patch nearly always has fewer. Two stays never explained, `ctl-unq-w1-c-bot-b` L135 and `fill-chain-w1-a-bot-a` L181, are the same rule: one of the two there had just finished (`SeenAtItsTurnTest#aMinerThatHasFinishedIsNotThereAnyMore`).
- "A leave never goes to a busier patch" (374 of 374, old recordings) is **not a rule of SC2**: without an enemy it goes to one in all 8 arrivals on which such a rule would decide (dead ends, "Choice of patch"). (For a leave without an acceptable patch see "Which patch it goes to" below.)
- One leave from a one-occupant dock is unexplained: `sustained-order-16w` loop 3640 (first version of that file, see the note at the start of §15b), to a patch with a worker waiting (#855).

**Which patch it goes to** — the first of these steps that separates the acceptable patches decides:

1. Empty dock before a dock with one nearly finished worker, whatever the distance.
2. A patch not mined just before, before one that was. Shown up to 93 loops back without an enemy (1076 of 1076); the older "151–189 loops" (144 of 144) was counted with a live enemy and is undecided. In steady mining every patch is recently mined, so this matters only while workers spread out.
3. Lowest whole-number part of the straight-line distance from the worker's position on the arrival loop to the patch **centre**. A patch whose line is blocked by another patch counts as at least one whole number more.
4. A scan of the map: rows two cells high by map y, then x. One map only.

*Counted without an enemy (2026-12-29, `decision-facts.py`, findings "choice: ..."), the patch taken against each one passed over:* step 1 holds in 292 of 293 choices, each worker seen at its own turn; the one against it is `production-ramp-36w-bot-a` L2232, open. (Seen as on the row of the arrival 12 went against it.) Where some patch is acceptable SC2 takes an acceptable one, 1594 of 1594. The other steps are counted in the sweeps, where one worker mines and one arrives, and nothing goes against them: step 2 in 1076 choices, step 3 in 4594 pairs with clear lines, clear before blocked at the same whole number in 315, step 4 in 358. The worker's own patch blocks a line too, and a line that leaves a footprint straight into the target's is clear. **How much a blocked patch counts is not known, and the two bases differ.** On the top base SC2 changes it during a game at an identical position, mostly when a building is removed (11 of 24 removals, 2 of 130 other steps, §15b). On the bottom base it was never seen to change. In the sweeps the choices bound the rank of one blocked patch from one exact position on both sides in 71 cases on the top base, and 24 of them contradict one fixed rank; on the bottom base in 46 cases, and none does (`decision-facts.py`, findings "choice: one rank, ..."). So a rule by position is ruled out for the top base only.

**No acceptable patch left** (2026-12-29, `decision-facts.py`, findings "nothing acceptable: ..."). A worker that finds two or more at the dock leaves all the same. It goes to the patch with the **fewest workers: those at the dock and those sent there and still on their way, counted alike**; workers on their usual way there or at the nexus do not count. Where the numbers differ this holds in 1091 of 1091 leaves. Of patches with equally many it takes the nearest, by the steps 3 and 4 above: 1286 of 1286 pairs with clear lines. Whether a patch that was mined just before comes last there too, no leave tells. The smallest case is the start with 12 workers: on loop 50 P5 has a miner and P3 a worker on its way; SC2 takes P5, the nearer one (`NothingAcceptableLeftTest`). Of the 1135 leaves the whole rule gives SC2's patch in 1104; a blocked line has a part in the other 31. *Until the review of 2026-12-29* the others were seen as on the row of the arrival: 29 and 41 cases went against the two steps, a miner with 1 loop left seemed to count at times, and from a dock with one worker the rule seemed to fail (20 of 59). At its own turn a worker never leaves one worker when no patch is acceptable.

**Several workers sent on in one loop** (2026-12-29, `decision-facts.py`, findings "together: ..."). SC2 handles them one after another, and each sees where those before it were sent: no two go to one patch (444 pairs, 0 against). **Which worker gets which patch does not follow from the places:** of 89 situations recorded more than once, every worker on the map at the same place with the same order, each worker gets the same patch again in 46 and not in 43. Which patches are handed out is the same in 85 of 89. The one SC2's list names first comes first (§1b); how SC2 makes that list is not known (#857). The smallest case, three workers, is `TwoSentOnInOneLoopTest`; the game does the same there.

**Recording traps**

- A probe pulled off with a MOVE order changes later stay-or-leave decisions at the patches it was tied to (what persists is not determined). Test setups that park probes with MOVE are not clean after the first trial.

**SC2, not determined:** two single leaves (#855); the exact length of the recently-mined memory and the tie order on another map (#854); which random numbers toss the coin for SC2's unit list (§1b, #857). SC2's internal map of walkable space, which sets the rank of a blocked patch, is not available through the API.

**EM as built** (`WorkerSimulation.evaluateArrival` and what calls it):

- *Same as SC2:* the target changes only on arrival at a taken dock, never at the base, never on the way, never while waiting. A worker sent on can be sent on again. The next trip goes to the patch last mined.
- *Stay or leave, same as SC2 (#925):* the three rules of the table above, each worker as it sees the others at its turn (`WorkerSimulation.landed`, `loopsLeft`, `buildPatchInfos`). **The order itself is not SC2's:** the emulator shuffles on every loop; how SC2 makes its order out of the seed is not known (§1b, #857). Given the recorded order (`WorkerSimulation.turnOrder`) it decides as SC2 does. An older rule stood beside them until 2026-12-29, "not to a patch with more workers in total than its own": SC2 has none, see the dead ends.
- *Not in the emulator:* "3 against none" (leave at 25 or fewer when a patch has nobody).
- *Which patch:* acceptable ones first, then the fewest workers at the dock and sent there (among acceptable ones: empty dock first), then, among acceptable ones only, not mined in the last 170 loops, then the whole number of the distance to the centre (one more when the line is blocked), then the map scan. A line is blocked when it goes through a footprint, that of the worker's own patch too, and comes out on open ground before the target (`LineToPatch`, since 2026-12-29 as SC2 does it). Two numbers here are not SC2's own: SC2's memory of a mined patch is at least 93 loops long, and the sweeps give the same picks with any number from 94 to 189 ("151 to 189" was counted with a live enemy), and "one more" is only the least a blocked line counts.
- *Handover, same as SC2 (#924):* the patch is free on the loop its miner has the cargo. Whoever landed there first mines from that loop on; the miner stands 8 loops longer and then walks. A worker that lands at a free patch mines at once. There is no lock.
- *Sent on, same as SC2 (#924, #925):* arrival and decision on loop n, first step on n + 1. One that stands at the next patch already does not walk and mines from n + 2 on (10 of 10, "sent on again").
- *Start:* 12 workers on SC2's 12 tiles, all sent to P4 on loop 0 (rung 1f). New workers appear at the nexus edge towards the minerals. The exact place is not checked against SC2 (rung 1k).
- *How often it differs from SC2, on recorded arrivals without an enemy:* stay or leave on 22 of 12548, and 72 more are not known (696 before #925). The patch: 159 of 4358 choices outside the `sweep-*` runs, and 242 more are not known. Each worker is judged alone, as it sees the others at its turn (`RecordedTurns`). Not known means: the recording does not have SC2's order, or ends before it shows how long a miner still needed, or begins while somebody is on its way, and more than one decision is possible. **Of the 159 wrong patches 153 were looked at line by line, and in 150 our pick or SC2's has a blocked line**: how much a blocked line counts is the one large question left. The other 3: `gate1-12w-p0-bot-b` L137, `mineral-36w-bot-a` L6542, `production-ramp-36w-bot-a` L2232. The 6 not looked at are in `order-trace-16w-dockface-run1` and `sustained-order-16w-run1`. In the sweeps 266 of 2920, 460 before it; in all 266 our pick has a blocked line, 204 of them on the top base and 62 on the bottom base. The 25 picks that were right before and are not now are listed by name in the ladder, rung 3. The rows of those recordings have gaps, and until 2026-12-29 the test did not see what was mined in them: it said 1355. 895 of those were our reading. The files name the workers that held a patch under `trials` (`holders`, `arriveLoop`), and their cargo came 46 loops after they landed (890 lines); a probe that finished its harvest in a gap was dated by the first row after it, up to 24 loops late (5 lines). `RecordedHarvests` reads both now. `pickedTag` is no harvest: most of those probes were removed two loops after they arrived. **The numbers P0 to P7 in that list are not those of this document:** they follow the order of the patches' tags. In the sweeps P0, P1, ... P7 of the list are p3 p1 p0 p4 p5 p2 p6 p7 on the bottom base and p3 p2 p4 p1 p6 p7 p5 p0 on the top base (850 of 850 recordings, `decision-facts.py`, "patch numbers"). Every single one is in `profiler/arrival-differences-noenemy.txt`.
- *Settings that do nothing* (#856): listed in §19. `RerouteDiagnosticTest` and parts of `ContentionCalibrationDiagnosticTest` still sweep some of them, so those sweeps show no difference whatever the value.

#### Hard Gates — Violation = Stop and Revert

**Gate 1 — SC2 data before geometry changes.** Never change dock, deposit, or interaction geometry without SC2's per-loop positions at the affected heading angles.

**Gate 2 — No exact loop is lost.** `RecordedWalkReplayTest` and `LiveWorkerCycleTest` stay green, and `profiler/walk-differences-noenemy.txt` gets no longer; only a new recording may add a line. One worker stays exact on all 8 patches. This replaces the older gates "105-loop cycle" and "1.0 w/p within 5%", which are looser.

**Gate 3 — No regression at any saturation level** already checked against SC2 (`profiler/arrival-differences-noenemy.txt`, the tables in "Current Accuracy"). A regression at any level is a hard stop: diagnose before committing.

**Gate 4 — Path first, timing second.** Positions must match SC2 before walk distances, cycle lengths or income are compared. A right total from a wrong route is coincidence.

#### Physics ladder — moved to its own file

**`docs/sc2-worker-ladder.md`** says what is worked on, in which order, with the use cases of every rung, the decisions, the open questions and the issues. The rung numbers in this document are the ones there.

**Settled rules and the tests that hold them.** Nothing counts as settled without a row here. `SettledRulesTest` fails the build when a row names a test or a recording that does not exist, when the recording had a live enemy, when the test is not part of the default suite, or when a closed rung of the ladder has no row. *Held* means: SC2's recording and the emulator's own code give the same answer, and changing the rule on purpose turns the test red. *Open* means they are not equal yet, and every loop or decision that differs is listed. No test here allows a tolerance: `SettledRulesTest` also fails when one of them uses a limit or a closeness, and when a limit is added to any other emulator or playbook test (`limits-left.txt` holds the old ones).

| Rung | Rule | State | Test | Recordings |
|---|---|---|---|---|
| 1a | A walk ends on the first loop inside the outline: footprint plus 0.375 | Held: ±1 fp is noticed | `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy` | every walk recorded without an enemy |
| 1b | Lands on the deposit point in one loop, steps out in the next | Held | `LiveWorkerCycleTest#depositPointIsReachedBeforeTheFirstStepOut` | `noenemy/one-worker-p1-top-a` |
| 1b | The nexus outline has its corners cut by 1.5 | Held: ±1 fp is noticed | `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy` | every walk recorded without an enemy |
| 1c | Whole cycles of a lone worker | Held: cycle lengths equal SC2 and every loop is at SC2's exact position, on all 8 patches of both bases | `LiveWorkerCycleTest#cycleLengthsEqualSC2`, `LiveWorkerCycleTest#loopsAtSC2sExactPosition` | `noenemy/one-worker-p*` |
| 1c | Cargo 46 loops after landing, next step 54 loops after landing | Held | `LiveWorkerCycleTest#getsTheCargoOnSC2sLoop`, `LiveWorkerCycleTest#standsAtThePatchAsLongAsSC2` | `noenemy/one-worker-p*` |
| 2a | A patch is free on the loop the cargo appears; who landed first mines next; the miner stands 8 loops longer | Held: one loop later is noticed | `NextHarvestTest#aPatchIsFreeOnTheLoopTheCargoAppears`, `NextHarvestTest#theMinerStandsEightLoopsWithItsCargo`, `RecordingScriptsTest#sc2DecidesAsWritten` | `noenemy/start-12w-*` |
| 2a | A worker sent on makes its first step on the loop after its arrival; one that need not walk mines one loop later | Held | `NextHarvestTest#aWorkerSentOnStepsOnTheLoopAfterItsArrival`, `GameStartTest#afterTheFirstWalkMostWorkersAreExactAndTheOthersGoElsewhere` | `noenemy/start-12w-*` |
| 3 | A line to a patch is blocked when it goes through a footprint, the worker's own patch too, and comes out on open ground before the target | Held for the emulator and counted in SC2: clear before blocked at the same whole number 315 to 0. How much a blocked line counts is not known | `LineToPatchTest#theWorkersOwnPatchBlocksToo`, `LineToPatchTest#aLineThatLeavesAFootprintStraightIntoTheTargetIsClear`, `LineToPatchTest#aLineThatComesOutOnOpenGroundBeforeTheTargetIsBlocked`, `ArrivalDecisionTest#emDecisionMatchesSC2ArrivalsWithoutAnEnemy`, `RecordingScriptsTest#sc2DecidesAsWritten` | `noenemy/sweep-*` |
| 1d | Top speed 720, acceleration 40, heading blend 16:15, normalise bit by bit, turning at once within 1536 fp of a corner point | Held: every recorded one-worker step to the 8 patches is exact | `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy` | every walk recorded without an enemy |
| 1e | A line nearer than 0.25 to a neighbour patch is not walked. SC2 shifts the line sideways by 0.25, in whole fp rounded down, and asks on which side the corner is | Held: 0.07 fp is noticed | `LineClearanceTest#tooCloseExactlyWhereSc2KeepsTheCornerPoint`, `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy` | every walk recorded without an enemy |
| 1j | While walking, the worker looks along its line again. If it now comes within 1024 fp of a footprint, it chooses its route anew | Held | `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy` | every walk recorded without an enemy |
| 1j | Patches and the own nexus are gone round by the points on the mesh edges that leave their corners, rounded down on the map's axes | Held; of the nexus only the upper right corner is on record | `PathFinderTest#steersAndStepsAsTheScriptOnEveryRecordedLoop`, `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy` | every walk recorded without an enemy |
| 1e | A moving worker drops the point when it is nearer than its last step was long | Held | `LoneWalkTest#letsGoOfACornerPointNearerThanItsLastStep`, `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy` | every walk recorded without an enemy |
| 1e, 1o | Only the last point of a path is let go of early: once the line to the target's centre is clear, or within 1024 fp with a new search | Held | `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy`, `LoneWalkTest#aPointBesideACornerIsLetGoWhenTheLineToTheCentreIsClear` | every walk recorded without an enemy |
| 1f | The 12 start positions | Held | `GameStartTest#workersStandWhereSC2PutsThem` | `noenemy/start-12w-*` |
| 1f | All 12 are sent to P4 on loop 0 and leave on loop 1 | Held | `GameStartTest#allAreSentToP4AndLeaveOnLoop1` | `noenemy/start-12w-*` |
| 1f | Two launches from one base are the same on all 500 loops, for all 12 workers. With a live enemy they parted on loop 47 | SC2 only | `GameStartTest#twoLaunchesAreTheSame` | `noenemy/start-12w-*` |
| 1f | The first walk of each of the 12 | Held: every loop of all 12 on both bases | `GameStartTest#loopsOfTheFirstWalkAtSC2sExactPosition` | `noenemy/start-12w-*` |
| 1g | Brakes when position + velocity * n / 2 is inside the outline | Held: 1/256 fp per loop is noticed | `BrakeDecisionTest#brakesOnTheSameLoopsAsSC2`, `LoneWalkTest#brakesWhenTheStoppingPointIsInsideTheOutline`, `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy` | every walk recorded without an enemy |
| 1h | A line that reaches the target exactly 0.25 from a neighbour's corner is not walked | Held | `LoneWalkTest#goesRoundACornerAtExactlyAQuarterTile`, `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy` | `noenemy/lone-s30-p4-*` |
| 1h | A worker among 12 walks as it does alone, and a second launch is the same | SC2 only | `LoneWalkTest#amongTwelveItWalksAsItDoesAlone`, `LoneWalkTest#aSecondLaunchIsTheSame` | `noenemy/lone-s30-p4-*`, `noenemy/start-12w-*` |
| 1i | The route is chosen by the whole line to the centre of the patch | Held | `LoneWalkTest#theLineIsMeasuredToTheCentreOfThePatch`, `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy` | every walk recorded without an enemy |
| 1i | The diagonal point, 906 fp beside and past a corner on the edge of the target | Held: ±1 fp is noticed | `LoneWalkTest#goesRoundACornerAtExactlyAQuarterTile`, `LoneWalkTest#loopsAtSC2sExactPosition`, `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy` | `noenemy/lone-s30-p4-*`, `noenemy/corner-s*` |
| 1m | The walk is the same in every set-up: with terrain, with the physics engine, and in the whole game with both. No NavMesh for mining at the worker's own base | Held: every loop of a lone worker to all 8 patches of both bases; the 12-worker start equals the worker code alone. Putting the NavMesh back turns P5 and the start on the bottom base red | `OneWorkerEverySetUpTest#withThePhysicsEngine`, `OneWorkerEverySetUpTest#withTerrain`, `OneWorkerEverySetUpTest#inTheWholeGame`, `GameStartTest#theWholeGameWalksAsTheWorkerCodeAlone` | `noenemy/one-worker-p*`, `noenemy/start-12w-*` |
| 1o | SC2's path finder: mesh, search, funnel, smoothing, four walking rules. The game code and the script steer and step alike on every recorded loop | Open: every walk that is not exact is listed with its fault in `path-finder-open.txt` | `PathFinderScriptTest#everyFindingHoldsAndNoWalkIsLost`, `PathFinderTest#steersAndStepsAsTheScriptOnEveryRecordedLoop` | every recording without an opponent; of `noenemy/` those in `path-finder-recordings.txt` |
| 1o | SC2 made the footprints in one order on every launch; it cuts the mesh in that order; from the same place it always goes the same way (879 of 879); where it changes from one way round a patch to the other; where it lets go of P4's points; where four corner points lie to the fp | SC2 only | `PathFinderScriptTest#everyFindingHoldsAndNoWalkIsLost` | every recording without an opponent; of `noenemy/` those in `path-finder-recordings.txt` |
| 1n | No recording used as evidence has a live enemy, each has the base, patches, workers and loops it should have, and what is left of the enemy has no effect: launches against different races are the same on every loop | SC2 only | `RecordingScriptsTest#theRecordingsAreInOrder` | every recording in `path-finder-recordings.txt` |
| 2 | An order changes only on arrival at a taken dock; the next trip goes to the patch mined last; each worker sees the others as they stand at its own turn, and by that it stays or leaves; a harvest broken off keeps nothing; P0, P1, P2 and P4 hold 1800 minerals, the others 900 | SC2 only | `RecordingScriptsTest#sc2DecidesAsWritten` | every recording in `path-finder-recordings.txt` |
| 2 | A worker sees the others as they stand at its own turn: who mines with 25 loops left or fewer, or has not begun, is waited for; who has finished is not there | Held, on SC2's places. The order of the turns is given to the emulator | `SeenAtItsTurnTest#with25LeftItStaysWhenTheMinerWasHandledBefore`, `SeenAtItsTurnTest#with25LeftItLeavesWhenTheMinerComesAfter`, `SeenAtItsTurnTest#aMinerThatHasFinishedIsNotThereAnyMore`, `SeenAtItsTurnTest#oneThatHasNotBegunIsWaitedFor` | `noenemy/fix-p0-q25-top-a`, `noenemy/fix-p0-q25-top-b`, `noenemy/ctl-unq-w1-c-bot-b`, `noenemy/ctl-unq-w1-c-top-b` |
| 2 | Stay or leave at a taken dock | Open: every arrival that differs is listed, 22 of 12548; 72 are not known | `ArrivalDecisionTest#emDecisionMatchesSC2ArrivalsWithoutAnEnemy` | every recording with orders and without an enemy |
| 2 | Which patch it goes to | Open: the emulator picks another patch on 159 of 4358 choices outside the sweeps, nearly always a blocked line; 242 more are not known. Every one is listed | `ArrivalDecisionTest#emDecisionMatchesSC2ArrivalsWithoutAnEnemy` | every recording with orders and without an enemy |


**What the rows prove, and what not.** *Held* rows are shown for one kind of worker (Probe) on one map, both bases. `RecordedWalkReplayTest` and `ArrivalDecisionTest` read recordings without an enemy only: 9736 of 9804 walks exact on every loop, the other 68 listed in `walk-differences-noenemy.txt`. A recording of `noenemy/` counts once `path-finder-recordings.txt` names it.

**Findings that no test holds.** Called measured somewhere in this document, but nothing turns red when they are wrong. Do not build on one before it is held.

| Finding | Where | Why there is no test | What it needs |
|---|---|---|---|
| How long SC2 remembers that a patch was mined, beyond 93 loops | §15b | No choice without an enemy has a patch mined 94 to 175 loops before. "151 to 189" was counted with a live enemy. That the sweeps cannot tell is held: 94, 170 and 189 loops give 266 wrong picks, 80 gives 358, 200 gives 278 (`decision-facts.py`, `IDEAS`) | A recording made for it, #854 |
| Removing a building changes how much a blocked line counts: 11 of 24 removals on the top base, 0 of 24 on the bottom base | §15b | Counted by a script outside the build | The count as a check, #927 |
| A worker that lands where others wait but nobody mines (the miner was taken off) decides like any other | §0 | An assumption: it follows from the rules, no recording shows it. The emulator does it so (`WorkerSimulation.landed`) | A recording |
| A mined-out patch does not block a line | §0 | An assumption of the emulator (`LineToPatchTest#aPatchThatIsMinedOutDoesNotBlock`); no recording without an enemy shows a patch at 0 minerals | A recording, rung 6 |
| Which random numbers make SC2's order of its workers | §1b | The order decides who is sent on and where to. Recorded it can be followed, not foretold. Of 314 decisions that are "not known" most hang on it | #857 |
| What a worker does when its patch runs out while it waits or walks there | §0 | Not recorded in SC2. That the emulator's worker mines the empty patch for a whole harvest is pinned as a fault (`NextHarvestTest#aWorkerMinesAnEmptyPatchForAWholeHarvest`) | A recording, rung 6 |
| 32 loops inside a geyser, geyser distances, 1044 or 1204 gas with 6 workers | §4 | Recorded with a live enemy or from replays | New recordings, rung 1l |
| Who mines next when the miner dies or is taken off: the one that landed first, as at a normal handover | §0 | The emulator does it (`NextHarvestTest#whoLandedFirstMinesNextWhenTheMinerDies`); for SC2 only the normal handover is counted | A count on `rebalance-kill1of4-*`; with two waiting probably a new recording, rung 6 |
| Cargo and standing time of a MULE | §4 | Fitted to one total; its test compares the emulator with itself | A recording, rung 10 |
| Distances of the patches on TorchesAIE | §5 | Geometry, no test on the numbers | Low value: every exact walk depends on the positions |
| Where new workers appear, their first delivery | §16 | Recorded with a live enemy | A new recording, rung 1k |
| Dock faces after two hops, routes round obstacles, distances at the drop | §15b | Recorded with a live enemy, not made again | Rungs 4 and 8 |
| Turning takes 3 loops | §22 | Counted by hand. That the position ignores the facing is held by every exact walk | Low value |
| Light, armoured and the like for each unit; combat values | §11, §12 | Its test runs with `-Preport` only; no source for the combat values | Not on the ladder |
| SC2 reports its rates every 160 loops | §14 | `RateCadenceDiagnosticTest` runs with `-Pdiagnostic` only | Rung 11 |
| The mean walk distances, and the totals of gas | §0, `docs/calibration-catalogue.md` | Printed, not asserted. The totals of minerals with 4 to 36 workers are pinned since 2026-12-29 (`DualRunCalibrationTest#mineralsAtTheLastTick`) | Rungs 1l, 3, 4 and 11 |

**What holds our own tools.** No rules of SC2, but the evidence above rests on them:

- *The emulator repeats itself* (#843): two fresh games in one JVM are the same on every loop, and a mesh built twice has its triangles in the same order. `TwoFreshGamesTest`; with the old fault put back it turns red.
- *A recorder writes no file when an enemy lives on:* a unit seen on a third loop (the kill takes two), a second town hall, or nothing seen at all. `EnemyWatchTest`.

**Shown by breaking them.** `profiler/break-rules.py` changes each of 76 rules in the game code by the smallest amount and runs only tests that read recordings without an enemy: 75 turn a test red (all run on 2026-12-29 with #925). The last one is an *assumption*, not a rule: whether a line that *ends* exactly 1024 fp from a footprint is walked. No recorded line does. (A line that *passes* a corner at the limit is another thing, and held.)

**A live opponent changes our recordings (settled, 2026-12-23).** Every game is played against SC2's computer player. The recorders meant to kill it, but SC2 only gives us the units in sight, so its base lived on. Six games of 12 workers on the top base, with the opponent alive and hidden: from loop 898 or 899 on, four of them show other first three steps home from P6 (towards a point near (517100, 658535) instead of P1's corner point). One of the four changed back by loop 1023. Three games of 3300 loops with the opponent killed, one against each race: none.

- Now `QuarkusSC2Transport.removeOpponent`, set by the Maven profile `sc2`, reveals the map and kills everything but one town hall. Without any building it would lose and the game would end.
- *Without an opponent SC2 repeats itself far longer:* two launches of the 12-worker start are equal on all 500 loops recorded (`GameStartTest#twoLaunchesAreTheSame`), long games on all 3300 or up to one swap of two workers. With one they parted on loop 47.
- Of 1377 starting places recorded more than once, 12 gave two different walks. All 12 are home from P6 on the top base, before and after such a change. Of walks sent on from patch to patch 7 of 19 such places split, all with a live opponent after loop 400; without one 879 of 879 go the same way (`path-finder-facts.py`).
- The eight long recordings with a playbook were made again: 43 of their walks differed from the emulator, now 6 do. The emulator was not changed.
- **What is left of the enemy has no effect (2026-12-28, 674 files of #899).** Its town hall trains one unit from the minerals it starts with, a probe or SCV at loop 290, an egg at about 245, later larvae. SC2 carries a kill out one loop later, so such a unit is seen on two loops (290 and 291). Launches against different races, where that happens on different loops, are equal on every loop: 58 pairs that run past loop 300. Launches of one set-up do part, 277 of 434 pairs, but always before loop 239, when no such unit has been there yet, and as often against one race as against two: then chance decides who is first at a dock. `check-recordings.py` holds this; the recorders list each enemy unit with its loops (`enemyKilled`) and write no file when one is there for longer (`EnemyWatch`).
- *Dead end:* "a kill works before the next step, so nobody sees the unit twice". The first recorder with that rule refused every launch that ran past loop 290 to its end.
- *Not known:* how the opponent does it. A building changing the walking mesh is likely, but not shown. One launch (`sweep-c3-bot`) uses two points at P1's lower right corner that belong to two different cuts of the mesh. With the opponent alive and the map revealed, six games on the top base against all three races showed nothing up to loop 1023, although it built in all of them. So it is also open whether revealing or killing is what cures it.
- *Dead ends:* our own workers' places at departure, the worker's own history, a pylon of ours, an idle worker.

**Where the routes stand (2026-12-28), and what not to try again.** One worker that mines is exact to and from all 8 patches on both bases. Of 9804 walks under one order, recorded without an enemy, the game code gives 9736 exactly on every loop, since SC2's path finder is in it (9633 before). Of the other 68, 62 are the starts right of P3 (`p3-right-*`), 3 walks from patch to patch (`p2p-*`), 2 starts behind the mineral line (`corner-s1`, both bases) and one walk to P0 (`mineral-16w-bot-a`). Each has a named fault in `path-finder-open.txt` (rung 1o).

**How SC2 takes one step (settled, `VelocityBlend`).** Whole numbers only, no fitted constant:

```
normalise(x, y):                                length 1 = 4096
  n = x*x + y*y
  s = bits(floor(sqrt(n))) - 15
  q = floor(2^(31+s) / sqrt(n))                 1/length, 17 bits, rounded down
  t = x >> s (x << -s if s < 0)                 the vector at 15 bits; >> goes towards minus
  p = sum over the bits b of q that are 1:  (t >> k) << (k + b),  k = floor((16 - b) / 2), 0 for b > 16
  result = (p + 2^18) >> 19
length(x, y) = (n*q + 2^(30+s)) >> (31+s)       same q; just above a half it can round down

speed = clamp(length(v) + 40 or - 40, 40, 720)
d = normalise(aim - position)
u = d                 from rest, or when length(aim - position) - speed <= 1536
    0                 when |v|^2 < 4096, and not that near
    normalise(v)      otherwise
w = normalise(16*d + 15*u)
v = w*speed/4096, cut towards zero;  position += v
```

- So `t` loses one more low bit after every two bits of `q`, always towards minus. That is what looked like a bias of 7/16 and like a shifted halfway point. Which known algorithm multiplies like this has not been identified.
- Evidence: 0 of 132476 different straight steps wrong, and all one-worker corner steps right. Held row by row in `VelocityBlendTest`: `profiler/all-straight-steps.csv.gz` and `profiler/normalise-decided-cases.csv` (the roundings that SC2's steps decide). Cutting two bits of `q` together instead of one leaves 93 wrong.
- The 1536 (0.375 tiles, the worker's radius) is measured to the fp: over 5752 recorded steps near P3's corner points SC2 turns at once with up to 1536.32 left after the step and still blends from 1536.96. A straight walk never gets that close to its aim, which is the centre of the patch or nexus.
- From rest `u = d` and `u = 0` differ on 2 of 3939 different straight steps and on starts home from P3; `u = d` is right on all of them. For a slow worker farther off `u = 0` is right on all and `u = d` wrong on 6. **Near the point `u = d` holds for a slow worker too** (2026-12-28, two steps decide, both `u = d`, none against). `VelocityBlend` and the script had the slow case first; the script is right now, `VelocityBlend` is not yet.
- No hidden state shows: 132908 different straight inputs never gave two different steps.
- `UnitData.xml` (SC2GameData, liberty.sc2mod) gives the Probe `Acceleration` 2.5, `LateralAcceleration` 46 and `TurningRate` 999.8437, and no `Deceleration`. Not needed for one worker's steps.

*Dead ends:*

- P3's corner point is not misplaced. A scan of ±60 fp round it leaves most misses: 118 to 81 and 151 to 122 on the way out, 303 to 289 and 266 to 250 on the way home, and for the far point no other place is better. The best places lie along the walking direction and differ from leg to leg, so they are not a position.
- The dead ends on rounding below were tried before the rule above was found. They are kept so that nobody tries them again.
- Another rounding bias than 7, blend 16:14, top speed 719 or acceleration 41: all worse (`break-rules.py`).
- The 7/16 is not a truncated 15/16. Decaying the old heading first, in whole fp (`h*15/16` or `h - h/16`, cut or rounded), then adding the aim and normalising with plain rounding, misses 42 or more of the 1715 different straight one-worker steps, and 25 or more when the 7/16 is kept as well; the present rule misses 19. Every combination of rounding, cutting and flooring for the heading, the aim and the result was tried. (An earlier version of this line said 98. That count had the wrong brake flag on the last step of every walk.)
- Scaling the vector to a fixed number of bits (12 to 24) before a whole-number square root and division, in all three places: 14784 variants, none exact. The best misses 9 straight steps but 20 at corners (now 16), too little to tell from luck among so many.
- One normalise function for the aim, the old heading and the blend, all with the 7/16, is close but not it. Straight misses go from 19 to 14 and exact straight walks from 34 to 39 of 50, but 5 steps that were right become wrong (P7 out 13, P7 home 13 and 17, P5 out 18, P3 out 17) and corner misses go from 16 to 18. Not adopted. P1 stays exact.
- `d` is not spoilt by a coarse length. Lengths with 0 to 8 extra bits and stored reciprocals of 24 to 39 bits, each cut, rounded or rounded up, leave as many wrong limits as exact rounding does (9 at best against 10, of 1725). Dropping 1 to 6 bits of the offset first is worse. Counted with a script on the first two steps of all recordings, many-worker ones included.
- The aim vector does not drop low bits as the blend does: keeping 10 to 14 bits of it is worse than keeping all 15.
- A whole-number length with a plain division, on vectors scaled to 15 bits: 16 straight and 18 corner misses. The length has to come from the full, unshifted vector.
- Reaching the 17-bit `q` through a rounded-down square root in another order (root of a cut `1/n`, `1/length` from a cut length, a cut `n`, or `length/n`), 960 variants: none is better than 7 straight and 14 corner misses.
- Floating point: 32-bit and 64-bit square root, the fast inverse square root with 1 to 3 passes, and inverses with 11 to 20 mantissa bits, rounded or cut. The best gets 170 of the 2822 blends and 39 of the 1715 aims wrong. A float's error also shrinks with the component, and here small components lose as much as large ones.
- Two fitted rounding constants (486/1024 for the aim and old heading, 503/1024 for the blend): 6 and 19 wrong in the file of decided cases, but 565 of 132476 steps, and P6 is exact in only 4 of 7 walks.
- A lookup table or interpolation for the length or its inverse. On the decided cases plain rounding misses 52 times (15 blend, 37 aim), and all 52 times SC2 is lower, towards minus: 18 on positive components, 34 on negative ones. A wrong length would move positive and negative components in opposite directions, so the cause is not in the length. It is a loss towards minus, as an arithmetic right shift of a signed value gives. The length error that (-16797, -133) would need (0.21%) breaks 59 of the 1785 right steps within 1% of its length.
- Dropping more low bits, `s = e+2` (4 bits of the blend, 2 of a long aim) and rounding to nearest: gets 9 of 11 picked edge cases right, but 440 of the 2822 blends, 291 of the 1715 aims and 6680 of 132476 steps wrong. `s = e+1`: 168, 71 and 2285.
- Keeping the blend's two low bits: with an exact length and plain rounding 2429 of 132476 steps are wrong, against 1023 when they are dropped.
- A whole-number length with a plain division (`c*4096/len`, cut or to nearest, length down or to nearest), also with the blend divided by 31, 16, 4 or 2 before the second normalise: 4352 variants. The best gets 37 of the 1715 straight one-worker steps wrong and 3608 of 132476 in all recordings; cutting everywhere gets 294 and 19034.
- `q` itself being off: adding any offset from -1 to +1 before rounding it down makes more steps wrong, for the aim and the blend alike; for the old heading nothing between -1 and +1 helps. So the inverse length is not an approximation.
- Cutting the aim to 14 bits when it is longer than 16384 fp: looked right on 503 aims, but 33 of 38 deciding odd components keep their low bit.
- Multiplying in high and low halves with a part dropped, 211878 variants: the best misses 2 of the 2822 blends but 34 of the 1715 aims, against 37 for plain rounding. Luck.
- A target point with a fixed fraction of an fp: the shift needed is not the same for one target.
- Using the aim for both parts of the blend below |v| = 64: 18 slow steps wrong, against 15 for the aim alone.
- Rounding the blend's two dropped bits to nearest, with .5 down as the SC2 editor guide gives for script reals: 16 straight and 17 corner misses at best, against 7 and 14 for dropping them. For the final rounding of a component or the speed, .5 up or .5 down makes no difference: no exact .5 occurs in the one-worker steps.
- The older models (cached direction, sub-pixel carry, Brood War length, sine table) are in `docs/specs/issue-841-cached-vs-per-loop-direction/2026-12-22-direction-investigation-notes.md`.

**Rule for braking (settled, rungs 1g and 1i).** Per loop, all in integers:

- SC2 brakes when the point `position + velocity * n / 2` lies inside the target's outline (footprint plus 1536 fp; the nexus with its cut corners).
- n = round(|velocity|) / 40, cut to a whole number, plus 1 when the worker is already braking.
- The direction to the target or to a corner point plays no part. Only the worker's own velocity counts.

Evidence: 0 wrong of 120538 different recorded decisions towards a target, 0 of 4245 last steps, 1 of 14427 while steering for a corner point (`like-for-like-24w-run2` to P1, whose destination is doubtful). At full speed n is 18 from 719.5 fp per loop and 17 below, so the braking distance is about 6480 or 6113.

The earlier form (distance towards the target's centre against rounded speed * n / 2) was wrong on 36 of the 120538. Dead ends: the unrounded speed with that same distance (33 wrong), and the distance along the new heading, after the blend (36 wrong).

**Rule for the start of the game (rung 1f).** The same in all four recordings, two per base:

- The 12 workers stand on whole tiles from the nexus centre, listed in the order SC2 creates them, x and y counted towards the minerals: (3,3) (3,2) (2,3) (3,1) (1,3) (3,0) (0,3) (3,-1) (-1,3) (3,-2) (-2,3) (3,-3).
- On loop 0 all of them already have the same order: harvest P4, the patch nearest to the first worker. P4 is also nearest to the middle of the mineral line; one map cannot tell which of the two decides.
- All take their first step on loop 1. There is no delay and no stagger. They spread out by picking another patch when they find the dock taken.
- The first loop on which two launches from the same base differ is 47, when two workers arrive together and either one may stay.

#### Moved to files of their own (#928)

- **Corner points, path finder, nobody nearer than 1024 fp:** `docs/sc2-path-finder.md`.
- **Every idea that failed:** `docs/sc2-dead-ends.md`. Look there before trying one.
- **The log of the path finder, chunk by chunk:** `docs/benchmarks/sc2-path-finder-log.md`, history only.

### Recording SC2 Baselines

**Always record with `-Psc2`.** The profile also removes the opponent (see "A live opponent changes our recordings" above). The files under "No evidence: a live enemy" in `sc2-recordings-index.md` were made without that: draw no rule from them, at any loop. After recording: `check-recordings.py --all`, commit, `compare-walks.py --ideas`, then `--pin`, `index-recordings.py`.

**Record SC2 profiler data (per-loop worker positions for calibration):**
```bash
# SC2 profiler tests are tagged @Tag("sc2") — excluded from default surefire.
# Use the -Psc2 Maven profile to include them.
mvn test -Psc2 -pl quarkmind-sc2 -Dtest=WorkerPhysicsProfilerTest#profileDebugCreate1w
```
SC2 is launched automatically by `QuarkusSC2Transport.connect()` — it reads the executable path from `~/Library/Application Support/Blizzard/StarCraft II/ExecuteInfo.txt`, launches with `-listen 127.0.0.1 -port 8168 -displayMode 0`, and connects via WebSocket. **Do NOT launch Battle.net** — the test drives SC2 directly via the binary, not through the launcher. Maps must be in `~/.quarkmind/maps/` (e.g. `TorchesAIE_v4.SC2Map`). The SC2 binary is x86_64; Rosetta 2 is required on Apple Silicon. Most recorders write to `src/test/resources/profiler/noenemy/` and refuse to write when an enemy lives on (`ProfilerRecordingWriter`, `EnemyWatch`). `WorkerPhysicsProfilerTest`, `PathingDistanceProfilerTest`, `SustainedMiningOrderTraceProfilerTest` and `PatchToPatchWalkProfilerTest` still write to `profiler/` without that check, and the first two do not write `opponentRemoved` at all: change them before using them.

**Known issue (2026-12-09):** SC2 retail builds Base98310+ broke API mode on macOS (s2client-proto#214). The binary exits with code 1 immediately from CLI. **Workaround:** A sideloaded Base96883 engine at `~/.quarkmind/sc2-96883/` restores API mode. The `%sc2` profile config points `starcraft.sc2.executable-path` at this engine automatically. Profiler tests accept `-Dstarcraft.sc2.executable-path=...` to override.

**If the sideloaded engine is missing (`~/.quarkmind/sc2-96883/` does not exist), rebuild it:**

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

| Symptom | Root cause | Fix | Section |
|---|---|---|---|
| EM charges minerals for initial 12 workers | TrackerIntentExtractor recorded cost for game-setup spawns | `completesAtLoop > 0` guard in EmulatedGame (#751) | §8 |
| Acceleration scaling wrong (×1.4 not ×1.96) | Per-second² quantities need game-speed² | Corrected to ×1.96 (#585, #768) | §2 |
| Worker brakes too early, too late or wavers | Any formula from distance and speed. SC2 looks whether the point where it would stop lies inside the outline | `SimulatedWorker` brakes on that point (#895). Replaces the discrete stopping distance of #827 | §0, rung 1g |
| 1-probe cycle 103 or 107 loops vs SC2 105 | Wrong step rounding, wrong end of the walk, both hidden by a snap to the dock point | `VelocityBlend` and the outline (#895). Replaces the cut movement parts of #831 and the circular radius of #881 | §0, rungs 1a to 1d |
| Rounding of a step off by 1 fp | SC2 multiplies by the inverse length bit by bit and loses low bits towards minus | `VelocityBlend.normalise` (#895) | §0 "How SC2 takes one step" |
| Recording changes after loop 850 or so, two launches differ | A live opponent | Opponent killed by the profile `sc2` (#895) | §0 "A live opponent changes our recordings" |
| 12 workers start one after the other | A made-up delay for a single spawn point | 12 start tiles, all leave on loop 1 (#895) | §0, rung 1f |
| Gas entry at 39% instead of 60% | onFinalApproach used isAtFinalTarget (requires ARRIVAL_THRESHOLD) | Changed to waypoint-emptiness check (#827) | §4 |
| Worker pathing uses flat grid | Missing real terrain data | TorchesAIE pathing grid + NavMeshPathfinder (#733+) | §2b |
| Tick-quantized phase transitions mask bugs | Sub-tick remainder lost at phase boundaries | Sub-tick chaining pattern | §14 |
| Rectangular footprints treated as radii | Buildings/resources use tile footprints, not radii | SC2Data.buildingFootprint() (#733) | §13 |
| Walk extension modeled as worker-worker collision | SC2 workers walk through each other (0.131u, 10 cycles) | Remove applyApproachSteering entirely (#826) | §15 |
| Reroute cascade at 4.5 w/p (+75%) | Steering code modeled non-existent worker collision | Walk extension is from dock-to-dock retargeting on arrival (§15b VERIFIED) | §15 |
| Army units stuck at building edges | NavMesh hole boundary at tile centres, not tile edges | Grid walkability check in `PathfindingMovement.crossesUnwalkable` (#842). The 0.55 hole expansion added with it was set to 0 in `55a698ab` (#846) | §2b |
| Steps, deposits or stops tuned to a cycle length | A constant that makes up for a wrong route: deposit 2 or 12, approach 20 or 23, post-pickup 7, stagger 6.1 | All measured: 24 + 22 + 8 and deposit 0, no stagger (#763, #881, #883, #895) | §3 |
| EM non-deterministic between fresh instances | NavMeshBuilder `IdentityHashMap.values()` iteration order depends on `identityHashCode` | Iterate JTS `tris` list deterministically instead (#843) | §1b |
| Workers never mine with physics engine on | PhysicsEngine nulls `targetPosition` on arrival; collision resolution pushes workers back from docks/deposit | Workers are no bodies of the engine, they walk by `SimulatedWorker.moveOneLoop` (#897). Replaces the restored target and the collision radius 0 of #859 | §0, §2b |
| Workers walk differently in the game than in the walk tests | The engine held an older copy of the step, and a NavMesh path was laid over the route (P5, bottom base) | One step for all set-ups, no NavMesh for mining at the own base (#897) | §0, rung 1m |
| New workers appear 5.6u from the nexus centre | Rally offset applied twice — EmulatedGame and WorkerSimulation both computed it | Pass base centre from EmulatedGame; WorkerSimulation applies offset once (#861). Where they appear today: §16 | §16 |
| Baseline test silently skips 88 Zerg runs | Starting Larvae mismatch (replay 13 units, emulated 16); exception swallowed | Exclude LARVA from initial match; count and assert skipped runs (#860) | — |

## Current Accuracy

**Taken again on 2026-12-28 after a patch became free on SC2's loop (#924)**, against recordings without an enemy: the route table, the balances, the runs with SC2's own build times and the mean walks. Nothing was tuned. The text below on older runs: **Measured on 2026-12-25**, on TorchesAIE terrain. The routes and the balances with a fixed number of workers are from `5194c552`, 4 walks of rung 1j open; there "before" is after the push out to 1024 fp, earlier the same day. The mean walks are from `172c01d6` and were not measured again. Nothing was tuned. In the tables with a fixed number of workers and gas every number is the same with the physics engine off and on (`DualRunCalibrationTest#totalsAtTheLastTick`, `-Pdiagnostic`, prints both). The pinned runs and the walk distances were measured with the engine off. Elsewhere "before" is 2026-12-24 after rung 1m, `e9e4476e`; between the two only the way round corners changed.

**Route** (the measure that counts, `RecordedWalkReplayTest`, no terrain):

| | Exact | Of |
|---|---|---|
| One worker alone, patches | 8 | 8 |
| Recorded walks under one order | 9736 | 9804 |
| Loops of these walks | 304553 | 305286 |
| Stay or leave at a taken dock | 11948 | 12644 |

**Minerals, fixed number of workers, balance at tick 304** (playbooks `cal-mineral-*`; the first column is the name, the second the workers really there at the end):

| Playbook | Workers | SC2 | EM | Difference | EM before #924 |
|---|---|---|---|---|---|
| 4w | 4 | 1165 | 1165 | 0 | 1165 |
| 6w | 6 | 1735 | 1755 | +1.2% | 1745 |
| 8w | 8 | 2315 | 2275 | −1.7% | 2270 |
| 10w | 10 | 2860 | 2875 | +0.5% | 2865 |
| 12w Protoss | 12 | 3415 | 3425 | +0.3% | 3370 |
| 12w Terran | 12 | 3415 | 3425 | +0.3% | 3370 |
| 12w Zerg | 12 | 3460 | 3415 | −1.3% | 3410 |
| 16w | 23 | 4345 | 4615 | +6.2% | 3945 |
| 24w | 31 | 4065 | 4250 | +4.6% | 3525 |
| 32w | 36 | 3725 | 3790 | +1.7% | 3060 |
| 40w | 36 | 3705 | 3285 | −11.3% | 2565 |
| MULE alone (`cal-mule-isolation`) | 36 and a MULE | 3555 | 3560 | +0.1% | 2885 |

These totals are one seed of the emulator's shuffle (42). Over eight seeds, before and after the line rule of #903 (2026-12-29): 16w 4610 to 4650 (mean 4627) and 4610 to 4655 (4634); 24w 4235 to 4260 (4251) and 4240 to 4260 (4253); MULE 3540 to 3580 (3558) and 3540 to 3560 (3547); up to 12 workers at most 10 apart. So the rule changed no total by more than the shuffle does, and a step smaller than that says nothing. The table holds the numbers since each worker sees the others at its own turn and the rule about workers in total is gone (#925, 2026-12-29). Over the seeds 42 to 49: 6w 1745 or 1755, Zerg 3410 or 3415, 16w 4600 to 4630 (mean 4618), 24w 4230 to 4260 (4249), 32w 3770 to 3790 (3778), 40w 3275 to 3295 (3285), MULE 3545 to 3585 (3570); 4, 8, 10 and 12 workers do not move. The rule for "no acceptable patch left" before it took 12w Zerg from 3440 to 3410 where SC2 has 3460: more than the shuffle did there. Why is open.

Until this day the race models of Terran and Zerg put the town hall at (8, 8) whatever place they were given. Their runs, and the MULE's, stood on made-up patches off the map, so no older number of theirs says anything about SC2's base (`GameStartTest#everyRaceStartsWhereItIsTold`).

**What #924 changed.** A patch is free on the loop its miner has the cargo (before: 8 loops later, and for a worker that had not waited 30 loops later), and a worker sent on steps on the loop of its decision. The fitted lock of 22 loops had hidden the other side: with 23 and 31 workers the emulator now earns too much, not too little. The lock had covered that fault. Where it comes from is not known; who is sent on, and where to, still differs from SC2 (rungs 2 to 4). The lock is not to come back for it.

**The start with 12 workers:** on all 6000 loops (bottom) and 5547 of 6000 (top) a worker stands exactly where SC2's does (#925, 2026-12-29), when the emulator handles the workers in the order SC2 did, which the recordings have; before #925 on 4664 and 4016. All 12 and 11 of the 12 are exact on all 500 loops (`GameStartTest#afterTheFirstWalkMostWorkersAreExactAndTheOthersGoElsewhere`). Without SC2's order the emulator's own shuffle gives either these numbers or 5094 loops on both bases: two workers land together on loop 46, and the one handled first gets the free patch (`#whoOfTwoThatLandTogetherIsSentOnHangsOnTheSeed`). All of the first 40 ticks have SC2's minerals with 2 of the emulator's seeds 42 to 49, among them 42, which it uses; with the other 6 one tick differs. Before #925 it was 30 of 40 (`DualRunCalibrationTest#mineralsInTheFirst40Ticks`). What is left with SC2's order:

- *Another way,* top base only: one goes to the right patch, P6, but round the other side (fault G1 of rung 1p).

**Minerals and gas with SC2's own build times** (`pinned*` tests of `DualRunCalibrationTest`; last tick of the recording, 304 for one base, 449 for two):

| Playbook | Minerals SC2 | EM | | Gas SC2 | EM | Workers SC2 / EM |
|---|---|---|---|---|---|---|
| One base, probes only | 3695 | 3590 | −2.8% | – | – | 36 / 36 |
| Two bases, Protoss | 3560 | 2510 | −29.5% | 1700 | 1220 | 75 / 75 |
| Two bases, Terran | 2440 | 2050 | −16.0% | 1072 | 1024 | 73 / 73 |
| Two bases, Zerg | 3000 | 3355 | +11.8% | 1304 | 1496 | 77 / 77 |

The SC2 gas of the two-base runs is no evidence (building beside the geyser, §4). Against the old recordings the emulator had 2115, 6374 and 3765 minerals: it follows SC2's build times, which are others now. Terran had 4785 and Zerg 2615 minerals until they stood at the right place. Before #924 it was 3070 for one base, then 2030, 1670 and 2920.

The two-base numbers say little about the worker walk. The second town hall of these recordings does not stand at a mineral line, and SC2 lists no worker mining there at the end. The emulator gives it every patch within 12 tiles: none for Protoss (it then makes up 8), 11 for Terran, 2 for Zerg. At the end it has 46 (Terran) and 49 (Zerg) of its workers mining there. Rung 11. (Counted when Terran and Zerg stood at the wrong place; not again.)

**No evidence (2026-12-28): in all these gas recordings the building stands beside the geyser, see §4 "What SC2 does, as far as recorded".** **Gas, fixed workers, at tick 304** (earlier versions of this document said 100 ticks, which was wrong): 3 workers SC2 552, EM 672 (+21.7%). 6 workers SC2 1204, EM 1252 (+4.0%; 1312 before the push out to 1024 fp, 1240 before #897; not traced: gas walks are rung 1l). SC2 itself gives 1044 or 1204 for 6 workers (five runs, #688).

**Mean walk to the patch** (`WalkDistanceInstrumentationTest#walkDistanceProfile_torchesAIE`, `-Pdiagnostic`):

| w/p | Workers | EM | SC2 (§0) | Difference | Sent on | Spread at the end, P0 to P7 |
|---|---|---|---|---|---|---|
| 1.0 | 8 | 2.935u | 2.92u | +0.5% | 6 | [1,1,1,1,2,1,0,1] |
| 1.5 | 12 | 2.881u | 2.96u | −2.7% | 11 | [2,1,2,1,2,1,1,2] |
| 2.0 | 16 | 2.933u | 3.162u | −7.2% | 26 | [2,2,2,2,2,2,2,2] |
| 3.0 | 24 | 3.692u | 3.948u | −6.5% | 430 | [6,6,6,0,6,0,0,0], small patches empty |
| 4.5 | 36 | 6.852u | 4.296u | +59.5% | 2179 | [9,9,9,0,9,0,0,0], small patches empty |

The emulator also starts with all workers at once, all sent to one patch, but not yet from the places and the loop of the recordings, and its trips are counted from loop 2200 to 8800, SC2's from loop 46 to 1145 with the first trips. So this table is not a like-for-like comparison, and with many workers its numbers jump: at 36 the mean fell from 4.997 to 4.358 with the push out to 1024 fp, which changes few steps, and rose to 5.046 with the path finder, which made 103 recorded walks exact and none wrong. **Since #924 the last two rows say nothing about walks:** the four small patches run out before loop 8800, and all workers go to the other four. The test gives them 750 minerals, and with that many workers every patch yields 870 to 950 in the time. SC2 gives them 900 (`decision-facts.py`, "minerals"). The one that counts starts the emulator from the recording (§0, rungs 3 and 4).

At 24 workers the emulator sent a worker on (counted 2026-12-24, not again) during 61% of its trips (766 of 1257), SC2 during 14.1% (83 of 589, `like-for-like-24w` run 3 to 6). Its workers are mostly spread evenly, 3 on each patch, so an uneven spread is not the cause, as an earlier version of this section said. The cause is open: rungs 2 to 4.

**Confidence levels** used in the tables below:
- **Exact** — SC2's recordings and the emulator agree to the fp and the loop, and a test in the table "Settled rules" (§0) holds it
- **Calibrated** — validated against oracle replays, real SC2 API measurement, or dual-run comparison
- **Published** — from authoritative community source (Liquipedia, LotV balance data) but not independently validated
- **Estimated** — approximation from community values, needs calibration
- **Placeholder** — stub value, known incomplete or wrong

---

## 1. Game Timing

| Constant | Value | Source | Confidence |
|----------|-------|--------|------------|
| Game loops per second (Faster) | 22.4 | 16 Hz normal × 1.4 | **Published** — SC2 engine spec |
| Loops per tick | 22 | Engineering choice | N/A |
| Tick duration | 0.982s | 22 / 22.4 | Derived |
| Normal-to-Faster multiplier | 1.4× | SC2 engine spec | **Published** |

**Scaling rule:** SC2 data editor stores values at normal game speed (16 Hz). Unit speeds in community sources are pre-scaled ×1.4. Acceleration and other per-second² constants must be scaled by ×1.4² = ×1.96 (not ×1.4) because they are time-squared quantities — each factor of 1.4 in game speed applies twice. Per-second¹ quantities (turn rate) scale by ×1.4. Per-loop profiler validation (#768): the acceleration of a worker is exactly 40 fp per loop, per loop = 4.9 u/s² = 2.5 × 1.96. See #585 audit, corrected #768.

---

## 1b. Determinism and Randomness

SC2 is "mostly deterministic" with two documented randomness sources ([PySC2 environment docs](https://github.com/google-deepmind/pysc2/blob/master/docs/environment.md#determinism-and-randomness)):

| Source | Scope | Magnitude | Purpose |
|--------|-------|-----------|---------|
| **Update order** | Per game loop | Full event reordering | Cosmetic — makes groups of units look less robotic |
| **Weapon speed** | Per shot | −1 to +2 game steps | Cosmetic — desynchronizes firing in groups |

**Update order** randomizes the processing order of all events within a single game loop. For mining: which worker reaches a patch first, which deposits first, and patch acquisition priority all vary randomly per loop. Despite the randomization, SC2 mining cycles are remarkably uniform: σ=0.58 ticks (5 controlled games, tag-based measurement #634). The observation array reorders workers between ticks — index-based cycle tracking produces phantom transitions and inflated σ=2.54 (measurement bug, fixed in #634).

**How SC2 orders its units, and the seed (2026-12-29, #857).** The order the raw observation lists the units in is the order SC2 handles them in. From one loop to the next SC2 goes through the list once: about every second unit is put to the front, each before the last one put there, the others keep their order. So the new list is the moved ones in reverse, then the rest. This holds on 204426 of 204426 loops in the 371 recordings with the list (`decision-facts.py`, "unit list: to the front or not"); 49.99% of the units are moved, like the toss of a coin for each. Rows, seed 1, loops 0 and 1 (P patches, w workers): `P0 P1 P2 P3 P4 w0 w1 w2 w3 w4 w5 w6 w7 w8 w9 w10 w11 P5 P6 P7` becomes `P6 w11 w5 w1 P4 P3 P2 P0 | P1 w0 w2 w3 w4 w6 w7 w8 w9 w10 P5 P7`. **One exception, explained:** from loop 1 to 2 of a recording the list is turned *twice*, 43 of 43 recordings that have it from the start (`decision-facts.py`, "unit list: turned twice when the enemy goes"; of 172 lists shuffled at random none looks so). That is the loop on which our recorder removes the enemy. The workers make one step there as always. Whoever follows the random numbers has to count one round more there. The same holds with every unit in the list (209 from loop 5 on, 4 seeds, 600 loops each).

The coin hangs on the game's random seed (`random_seed` in the create-game request, `-Dstarcraft.sc2.random-seed`). Three launches with seed 1 were equal in everything recorded on all 3411 loops, seed 2 parted on loop 0. The seed also decides start base and enemy race. Rule for recordings: `docs/protocols/sc2-recordings-need-a-known-seed.md`. **Open:** which generator tosses the coin and how it starts from the seed. Recordings with every unit in the list, seeds 1 to 4, 600 loops each, lie in `.notes/plans/2026-12-29-925-seen-at-its-turn/every-unit` (`-Dstarcraft.sc2.list-all-until=600`). The toss of the first unit in the list can never be read: moved or not, it stands at the same place. Until then the emulator can follow a recorded order, but not foretell it.

**Weapon speed** adds −1 to +2 game steps to the cooldown between shots. A 1v1 mirror matchup (e.g. Marine vs Marine) produces a random outcome. Affects combat only, not economy.

**Auto-targeting** is deterministic but complex — based on weapon scan distance, threat level, and assistance. Units prioritize enemies that can return fire, and healers raise their target's priority.

**Replays** work by saving the random seed alongside the action list. Same seed + same actions = identical game. This confirms the randomness is real but seeded.

**EM implementation status:** Worker processing order is shuffled per loop via `Random(42)` in `WorkerSimulation` (#634). Shuffled: mineral workers and gas workers on every loop, and mineral workers once more at the end of each tick for patch acquisition. Fixed seed ensures test determinism; `setSeed()` allows per-game variation. SC2's own variation is small: without an opponent two launches of the 12-worker start are equal on all 3300 loops, or differ by one swap of two workers (§0). Where many workers are sent to one patch, launches part as soon as two of them reach a dock together. Weapon speed randomness is not yet modelled. Older variance figures are in `docs/benchmarks/cycle-variance-diagnostic.md`.

**EM determinism guarantee (#843, held by `TwoFreshGamesTest`):** Two fresh `EmulatedGame` instances in the same JVM, with the same seed and same inputs, must produce identical results. This was broken by `NavMeshBuilder` using `IdentityHashMap<Tri, NavTriangle>` — `IdentityHashMap.values()` iterates in `System.identityHashCode()` order, which varies between object allocations. Each `new EmulatedGame()` builds a new NavMesh with new JTS `Tri` objects, so the triangle list had a different order, causing `SpatialIndex.locate()` to return different triangles for boundary points → different A* paths → different walk distances → phase-shifted mining cycles. Fix: iterate JTS's deterministic `tris` list instead of `triMap.values()`. **Rule: never use `IdentityHashMap.values()` or `IdentityHashMap.keySet()` where iteration order affects simulation state.** The same applies to any `HashMap`/`HashSet` keyed by objects that don't override `hashCode()` — use `LinkedHashMap`, iterate the source list, or sort by a deterministic criterion.

---

## 2. Worker Movement

The rules are in §0 "How a worker walks" and "How SC2 takes one step". The constants:

| Constant | Exact value | In tiles and seconds | Confidence | In code |
|----------|-------|------|------------|-----------------|
| Top speed | 720 fp per loop | 3.9375 u/s (Probe 2.8125 at normal speed × 1.4) | **Exact** | `VelocityBlend.CAP` |
| Acceleration and braking | 40 fp per loop, per loop | 4.9 u/s² (2.5 at normal speed × 1.96) | **Exact** | `VelocityBlend.ACCEL` |
| Direction blend | 16 new : 15 old | – | **Exact** | `VelocityBlend.step` |
| Turns at once when a step ends this near the aim | 1536 fp | 0.375 | **Exact** | `VelocityBlend.TURN_AT_ONCE` |
| A line is walkable when it passes a footprint at more than | 1024 fp | 0.25 | **Exact**, with the shift in whole fp (§0, rung 1e) | `PathFinder.CLEARANCE_FP` |
| Point of a path, from the footprint | 1280 fp | 0.3125 | **Exact** | `PathFinder.RADIUS_FP` |

- From rest to top speed takes 18 loops and 1.7 tiles, braking 1.5 to 1.6 tiles. Workers land while still moving; they do not come to rest first.
- Changing `starcraft.physics.worker.speed`, `acceleration` or `deceleration` does not change the walk in any set-up. The acceleration does nothing at all since #897 (army units have their own 4.9 in `PhysicsUnit`). The speed and the deceleration still set the gas entry distance (§4).
- `ARRIVAL_THRESHOLD` (0.07) only counts for targets without an outline: gas buildings, transfers to another base, points on open ground.
- The cross-check of 4.9 u/s² against 6076 recorded loops (#768, #777) is in the history file.

**Unit speeds (36 types mapped):** §2b.

---

## 2b. Army Movement and Pathfinding

### Unit speeds (36 types)

All speeds at Faster game speed (×1.4 pre-scaled). Source: Liquipedia. Unmapped types use `DEFAULT_UNIT_SPEED = 3.0`.

| Type | Speed (u/s) | | Type | Speed (u/s) |
|------|-----------|---|------|-----------|
| Probe | 3.9375 | | SCV | 3.94 |
| Drone | 2.95 (looks wrong: SC2's three workers are equally fast) | | Zergling | 4.13 |
| Marine | 3.15 | | Marauder | 2.25 |
| Stalker | 4.13 | | Zealot | 3.15 |
| Immortal | 3.15 | | Colossus | 2.77 |
| Archon | 3.94 | | Adept | 3.50 |
| Roach | 3.15 | | Hydralisk | 3.15 |
| Ultralisk | 4.13 | | Baneling | 3.50 |
| Phoenix | 5.61 | | Oracle | 5.61 |
| Void Ray | 3.50 | | Carrier | 1.97 |
| Tempest | 2.63 | | Mothership | 1.97 |
| Observer | 2.63 | | Medivac | 3.50 |
| Mutalisk | 5.61 | | Overlord | 1.40 |
| Overseer | 3.94 | | Disruptor | 3.15 |
| Siege Tank | 3.15 | | Siege Tank (sieged) | 0 |
| Viking | 3.85 | | Viking (assault) | 2.75 |
| Liberator | 4.72 | | Liberator (AG) | 0 |
| Warp Prism | 4.13 | | Warp Prism (phasing) | 0 |

Confidence: **Published** — Liquipedia. Not checked against SC2. Mining workers of all races use the worker speed of §2, not this table.

### Collision radii (17 types)

| Type | Radius | | Type | Radius |
|------|--------|---|------|--------|
| Probe/SCV/Drone | 0.375 | | Marine | 0.375 |
| Zergling | 0.375 | | Hydralisk | 0.375 |
| Marauder | 0.5625 | | Zealot | 0.5 |
| Stalker | 0.625 | | Roach | 0.625 |
| Archon | 0.625 | | Disruptor | 0.625 |
| Immortal | 0.75 | | Colossus | 0.875 |
| Ultralisk | 1.0 | | Adept | 0.5 |
| Baneling | 0.375 | | Default | 0.375 |

Source: SC2 data editor. Confidence: **Published**.

### Physics engine

Army units use the unified physics engine (`PhysicsEngine`, `EmulatedGame.unifiedPhysicsTick()`). Each `em.tick()` runs `LOOPS_PER_TICK` (22) sub-loops. Per sub-loop:

1. **Move** — each non-static body steps toward its target using trapezoidal velocity: accelerate at `a = 4.9 u/s²`, the same for every unit type (known gap: §20 archetypes), decelerate at final target, fly through intermediate waypoints without stopping. All in `double`.
2. **Callback** — worker simulation processes mineral/gas phases at game-loop granularity.
3. **Collision grid rebuild** — spatial hash of all bodies.
4. **Collision resolution** — overlapping body pairs are pushed apart by half the overlap distance. 2 iterations per loop.

Workers and MULEs are not among the bodies: they take their step in 2 by SC2's rules (`SimulatedWorker.moveOneLoop`, §0, #897) and collide with nothing. Army units implement `PhysicsBody` via `PhysicsUnit`, created lazily in `unifiedPhysicsTick()` via `friendlyPhysicsUnits.computeIfAbsent()`.

| Constant | Value | Source | Confidence |
|----------|-------|--------|------------|
| Sub-loops per tick | 22 (LOOPS_PER_TICK) | SC2 engine spec | **Published** |
| Collision iterations | 2 | Engineering choice | N/A |
| Loop duration | 1/22.4 seconds | Derived | Derived |

### Pathfinding architecture

Workers and army units use different pathfinding stacks:

| | Workers | Army |
|---|---------|------|
| **Pathfinder** | Mining at the own base: SC2's path finder (`PathFinder`) and nothing else (#897, #916). Gas walks, transfers and workers coming from another base: NavMesh funnel (`NavMeshPathfinder`, single zero-clearance mesh) | NavMesh funnel (`ClearancePathfindingMovement`, 7 per-radius meshes) |
| **Obstacle layer** | Mining walks: footprints of the other patches and the own nexus. NavMesh: portals whose middle is not walkable are skipped; patches are circles (r=0.5) on `TerrainGrid` | NavMesh containment relaxation + building footprints via `enforceWall()` (#819) |
| **Movement** | `SimulatedWorker.moveOneLoop()` in every set-up, physics engine on or off (#897) | `PhysicsUnit` waypoints via `PhysicsEngine` |

### NavMesh construction

`NavMeshBuilder.build(grid, epsilon, clearance)` constructs the navigation mesh:

1. `ContourTracer.trace(grid)` — traces walkable/unwalkable boundaries from the terrain grid (Moore neighborhood + flood fill).
2. `DouglasPeucker.simplify(contour, epsilon)` — simplifies outer and hole contours. Epsilon controls maximum deviation from true boundary.
3. `polygon.buffer(-clearance)` — Minkowski difference: erodes the walkable polygon by the unit's collision radius. Gaps narrower than 2× clearance disappear. When `clearance=0`, this step is skipped.
4. JTS `ConstrainedDelaunayTriangulator` — triangulates the simplified (and eroded) polygon with holes. When buffer produces multiple geometry components, each is triangulated independently.
5. Portal adjacency — builds `NavTriangle.Portal` connections between adjacent triangles.
6. `SpatialIndex.build()` — 8×8 cell grid buckets triangles by AABB for O(1) point location.

| Constant | Value | Source | Confidence | Location |
|----------|-------|--------|------------|----------|
| DP epsilon | 0.25 | Engineering choice — ε=0.25 limits passage narrowing to 0.5 tiles total | N/A | `NavMeshBuilder.EPSILON` |
| Spatial index cell size | 8 tiles | Engineering choice | N/A | `NavMesh.CELL_SIZE` |
| Build time (TorchesAIE) | ~2ms per mesh | Measured | N/A | `NavMeshBuilder.build()` |

The `build(grid)` overload uses the default epsilon and zero clearance. The `build(grid, epsilon)` overload accepts a custom epsilon. The `build(grid, epsilon, clearance)` overload adds polygon erosion for clearance-aware pathfinding. Overloads that take a `List<RectHole>` add rectangular holes; only tests use them.

**Determinism (#843):** `NavMeshBuilder` internally maps JTS `Tri` objects to `NavTriangle` via `IdentityHashMap` for O(1) adjacency lookup. The final triangle list MUST be collected by iterating the JTS `tris` list (deterministic order from the triangulator), NOT by iterating `triMap.values()` (identity-hash-dependent order). See §1b for the full determinism rule.

### NavMesh pathfinding

`NavMeshPathfinder.findPath(from, to)`:

1. **Locate** — `SpatialIndex` grid lookup (O(1) amortised). 8×8 cell grid buckets triangles by AABB; `locate()` checks only the cell's candidates. TorchesAIE: 3.44 µs/lookup (linear scan) → 0.10 µs/lookup (spatial index), 34× speedup (#813).
2. **A\* over triangles** — edge cost = portal distance × sampled movement cost. `averageMovementCost()` samples `TerrainGrid.movementCost()` at 0.5u intervals along centroid-to-portal segments; RAMP tiles cost 1.5× (#806). Skips portals whose midpoints are unwalkable.
3. **Simple Stupid Funnel Algorithm** — produces smooth any-angle waypoints from the portal sequence. Orients portal left/right by cross-product against neighbor centroid.

### Clearance-aware movement

`ClearancePathfindingMovement` replaces `PathfindingMovement` as the production movement strategy (#805). It holds one `NavMeshPathfinder` per distinct SC2 collision radius — 7 meshes total, each built with `polygon.buffer(-clearance)` to erode the walkable area by the unit's radius. `pathfinderFor(radius)` selects the mesh via `TreeMap.ceilingEntry()`.

SC2 computes per-cell clearance values on the pathing grid — each cell knows the maximum unit radius that can traverse it. The Minkowski difference (`polygon.buffer(-clearance)`) is the NavMesh equivalent: it computes the set of positions where a circle of radius R fits entirely within the walkable polygon. No approximation binning — each distinct radius gets its own mesh.

| Radius | Units |
|--------|-------|
| 0.375 | Probe, SCV, Drone, Marine, Zergling, Hydralisk, Baneling |
| 0.5 | Zealot, Adept |
| 0.5625 | Marauder |
| 0.625 | Stalker, Roach, Archon, Disruptor |
| 0.75 | Immortal |
| 0.875 | Colossus |
| 1.0 | Ultralisk |

There is no tile A* fallback. If the navmesh path is empty (unreachable target), the unit stays put unless within 1.5 tiles of the target (final approach via direct movement).

| Constant | Value | Source | Confidence | Location |
|----------|-------|--------|------------|----------|
| Clearance radii | 7 distinct values (0.375–1.0) | SC2 data | **Calibrated** | `SC2Data.distinctCollisionRadii()` |
| Waypoint arrival threshold | 0.1 tiles | Engineering choice | N/A | `ClearancePathfindingMovement.advance()` |
| Default collision radius | 0.375 | SC2 data | **Calibrated** | `SC2Data.DEFAULT_COLLISION_RADIUS` |

### NavMesh rebuild on obstacle changes

`ClearancePathfindingMovement.rebuildMeshes()` rebuilds all 7 meshes from the current `TerrainGrid` state (#811). `PathfindingMovement.rebuildMeshes()` rebuilds its single mesh (#819). Both called from `registerBuildingObstacle()`, `clearBuildingObstacle()`, and `setGeyserResources()` — whenever the terrain grid changes. `EmulatedGame.navMesh` is also rebuilt eagerly on building events (#819). The rebuilt meshes have holes where buildings/geysers are, producing correct navmesh-quality paths around obstacles without fallback. The worker pathfinder is not rebuilt for buildings: workers see them only through the `grid.isWalkable` check on portal midpoints.

Wall-graze (#810) is resolved by polygon inset in `NavMeshBuilder` — the `buffer(-clearance)` step shrinks the navigable area away from wall boundaries by the unit's collision radius. Remaining diagonal staircase corner clips (#819) are resolved by navmesh containment: `PathfindingMovement.crossesUnwalkable` checks both `mesh.locate()` and `grid.isWalkable()`, and `enforceWall` uses `navMesh.locate()` to relax false WALL hits at positions inside the navmesh.

**NavMesh boundary precision:** Douglas-Peucker simplification (ε=0.25) means the navmesh polygon boundary doesn't perfectly cover all walkable tiles at edges, and doesn't perfectly match building footprints at corners. `enforceWall` uses navmesh as a relaxation (override tile false positives when inside navmesh), not as a pure replacement. Building footprint checks (`insideFootprint`) are retained as a precision backstop.

### Army position accuracy (#812/#816)

Measured by `ArmyPositionDualRunTest` — EM a-move on TorchesAIE vs recorded SC2 baseline. Aligned-spawn test seeds EM with SC2's actual unit positions, separating routing accuracy from spawn offset.

**D13 flat-terrain gate (P95 ≤ 5.5 tiles):** 8 unit types on 200×200 flat terrain.

| Unit | P95 | | Unit | P95 |
|------|-----|---|------|-----|
| Stalker | 3.60 | | Marine | 3.31 |
| Marauder | 4.93 | | Zealot | 3.45 |
| Immortal | 3.22 | | Zergling | 2.71 |
| Roach | 3.33 | | Ultralisk | 4.10 |

**NavMesh TorchesAIE gate (arrival P95 ≤ 1.5 tiles):** Aligned-spawn, arrival window (both centroids within 2 tiles of target).

| Unit | Arrival P95 | Transit P95 | Status |
|------|------------|------------|--------|
| Stalker | 0.869 | 5.676 | Pass |
| Marine | 0.555 | 11.252 | Pass |
| Immortal | 0.927 | 5.529 | Pass |
| Zealot | 1.325 | 5.641 | Pass |
| Marauder | 1.019 | 10.344 | Pass (#819 navmesh containment) |
| Zergling | — | — | Blocked (#817 Zerg recording) |
| Roach | — | — | Blocked (#817 Zerg recording) |
| Ultralisk | — | — | Blocked (#817 Zerg recording) |

Transit P95 reflects expected route divergence between navmesh funnel and SC2's flow-field pathfinder — the funnel takes geometrically shorter paths while SC2 arcs wide with wall clearance.

---

## 3. Mineral Mining

How a worker walks, stops, stays or leaves: §0. Current accuracy: §Current Accuracy. This section holds the constants.

| Constant | Value | Source | Confidence | Where |
|----------|-----------|--------|------------|-----------------|
| Mining duration | 22 loops | With the approach 46 loops from landing to cargo, the same on all 8 patches | **Exact** as a sum | `starcraft.physics.minerals.mining-duration-loops` |
| Approach at the patch | 24 loops | The same 46 loops. SC2 has one timer; the split 24 + 22 is ours | **Exact** as a sum | `starcraft.physics.steering.approach-animation-loops` |
| Pause after the cargo appears | 8 loops | First step home 54 loops after landing (#763, corrected in `d8316424`) | **Exact** | `starcraft.physics.worker.post-pickup-loops` |
| Deposit | 0 loops | Cargo gone on landing, first step out on the next loop (#883, #895) | **Exact** | `starcraft.physics.worker.deposit-duration-loops` |
| Outline of a patch | 2×1 tiles grown by 0.375, round corners | Rung 1a | **Exact** | `starcraft.physics.geometry.patch-hw`, `patch-hh`, `arrival-outline-radius` |
| Outline of the nexus | 5×5 tiles, corners cut by 1.5, grown by 0.375 | Rung 1b. The octagon is also in SC2's data (`FootprintData.xml`) | **Exact** | `starcraft.physics.geometry.nexus-hw`, `nexus-hh`, `nexus-chamfer`, `worker-deposit-radius` |
| Patch free again | On the loop the miner has its cargo | 13243 of 13244 harvests (#924) | **Exact** | no setting |
| Mineral cargo | 5, rich 7 | Liquipedia | **Published** | `starcraft.physics.minerals.cargo`, `rich-cargo` |
| Miners per patch at a time | 1 | SC2 mechanics | **Published** | `MineralPatch.MAX_MINERS` |
| Patches per base | 8, of them 4 close | SC2 map standard | **Published** | `MineralPatch` |

**Where the time of one cycle goes** (one worker, P0, 105 loops): 25 out, 54 standing at the patch, 26 home, 0 at the nexus. The other patches differ only in the walks: 109 to 124 loops (table in §14).

**SC2 API radii** (`getRadius()` of the live game; not used for mining): Probe 0.375, Nexus 2.75, mineral patch 1.125.

**Patch facing (#833):** 146 of the 154 patches of TorchesAIE lie along x (2 wide, 1 high), the opponent's 8 are turned by 270°, which gives the same footprint only if mirrored. The emulator uses 2 wide, 1 high for all.

**What makes walks longer when patches fill up:** workers are sent on when they arrive at a taken dock (§0, §15b). Not collision, not steering (§15). The return walk gets a little longer too, because workers then come home from other patches.

**SC2's spread is not even.** 24 workers created at once settle at [6,5,3,3,3,2,2] on 7 of 8 patches (`clean-24w`, #826), with 15.8% of trips to another patch than the last.

**A harvest is all or nothing (#631).** The time is the same however little is left in the patch; at the end the worker takes min(5, what is left).

**Speed mining.** SC2 workers brake before the patch and the nexus. Move orders that avoid the braking earn 10 to 12% more in real SC2 (community figure). A QuarkMind agent could use that.

---

## 4. Gas Harvesting

| Constant | Code value | Real SC2 | Source | Confidence | Config property |
|----------|-----------|----------|--------|------------|-----------------|
| Gas harvest duration | 31.7 loops (1.415s) | 32 loops (1.43s) inside geyser | Liquipedia 1.415s; SC2 profiler confirms 32 loops inside, 50 of 50 cycles (#665). **SC2's own value is 32. Ours is a rounded published time, but takes 32 loops as well, because the worker comes out on the first whole loop after it.** To be settled on rung 1l | **Published** — Liquipedia + #665 | `starcraft.physics.gas.harvest-duration-loops` |
| Gas approach docking | 11.5 loops | – | – | **Does nothing** since `87e11d11` (#777): loaded, never read | `starcraft.physics.gas.approach-docking-loops` |
| Gas deposit congestion | 0.0 | – | SC2's two geysers show no loss against two single ones (#696) | **Off** | `starcraft.physics.gas.deposit-congestion-per-worker` |
| Gas deposit lock | 8.0 loops per base | – | Two gas workers cannot drop within 8 loops at one nexus. Never seen in SC2; 0 to 16 loops give the same 6-worker total (#698) | **Not measured** | `starcraft.physics.gas.deposit-lock-loops` |
| Gas building radius | 1.5u | Footprint: octagon (±0.75,±1.5),(±1.5,±0.75); free geyser 16 corners, see §0 (`FootprintData.xml`, layer `void`) | The emulator stops gas workers on a *circle* of this radius. SC2's API radius 1.69 is something else | **Wrong shape**, rung 1l | `GAS_BUILDING_RADIUS_FP` (compile-time) |
| Gas cargo | 4 | 4 | Liquipedia | **Published** | — |
| Max workers per geyser | 3 | 3 | SC2 mechanics | **Published** | — |
| Gas geyser distance (seeded) | ~7.6u from town hall | — | SC2 dual-run (TorchesAIE_v4) | **Calibrated** — #597 | — |
| Gas geyser distance (SC2 API) | 5.7u and 8.5u | — | SC2 observation API | **Calibrated** — #602 | — |
| Inter-geyser distance (same base) | 4.0u (some maps) | — | Oracle replay analysis (451 pairs, 118 replays) | **Measured** — #671 | — |
| Geyser angular separation (from TH) | min 29.7° (Mothership LE) | — | Survey of 744 replays, 51 maps, 1488 base pairs | **Measured** — #693 | — |
| Walk path separation (closest) | ~2.0u (all maps) | — | Midpoint estimate across close-angle maps; > COLLISION_DIAMETER (1.5u) on all maps | **Measured** — #693 | — |
| Gas entry speed fraction | 0.6 (60% of max speed) | ~0.106 u/loop = 60% of max | SC2 per-loop data (#777): entry at 0.106 u/loop during deceleration | **Measured** — #784, one distance only (#782) | `starcraft.physics.gas.entry-speed-fraction` |
| Gas entry distance (derived) | 0.57u from the target point | — | (0.6 × 3.9375)² / (2 × 4.9) | Derived from entry speed fraction | — |

**How the emulator does a gas trip today.** The gas walk does *not* follow the exact rules of §0 yet (rung 1l). Its steps are SC2's (`VelocityBlend`), its ends are not:

1. The worker walks to the point 1.43u from the geyser's centre on the line from where it stands, on a path of the NavMesh, and without an outline.
2. Within 0.57u of that point it goes in, if nobody is inside. One worker inside at a time (`GasSlot.MAX_INSIDE`, #682), others wait at the door.
3. After 32 loops (31.7, up to the next whole loop) it comes out at the place where it went in, from rest, with 4 gas.
4. It walks to the point 2.68u from the nexus centre on the line to the geyser and drops the gas at once, unless another gas worker did so in the last 8 loops.

The 1.43 and 2.68 are building radius minus arrival threshold (1.5 and 2.75 minus 0.07).

**Every gas recording so far has its building in the wrong place (found 2026-12-28).** The recorder creates it by a debug command on the geyser. SC2 finds that ground taken and puts it on the nearest free place: 3 tiles right and 2 below the geyser at both start bases. The workers go in at (133.58, 156.30), on the far side of the geyser at (131.5, 156.5). Their way is too long, and SC2's gas too low: 114 a minute with 3 workers, where Liquipedia gives 163. The emulator puts its building on the geyser. So neither the 131 loops below nor the emulator's surplus of 22 to 31% says anything about its gas walk, and both gas comparisons of `DualRunCalibrationTest` are disabled. Two more faults of the old recorder: the first three workers of SC2's unordered list went to each building, so 4 of 6 new `cal-gas-dual-6w` files have 5 gas workers, not 6 (fixed, `PlaybookGasWorkersTest`); and the two geysers of a start base are equally far away, so chance decides which one is taken. Held by `CalibrationBaselinesTest#theseGasBuildingsStandBesideTheirGeyser`. To be recorded again on rung 1l, with a building that a worker builds.

**What SC2 does, as far as recorded** (TorchesAIE_v4, 3 workers on one geyser, `GasCycleProfilerTest`, #665, #682, #777): 46 loops to the geyser, 32 inside in every one of 50 cycles, 52 home with the drop, about 131 together. The emulator's cycle is shorter, which fits its surplus of 21.7% with 3 workers. Which part is too short has not been compared loop by loop. These recordings were made with a live enemy, so they are no evidence; they have to be made again for rung 1l.

**Two geysers:** SC2 gives 1044 or 1204 gas for 6 workers at tick 304 (five runs, #688), 3.3% more on average than twice one geyser.

**Empirical first.** Liquipedia (https://liquipedia.net/starcraft2/Resources) assumes short distances and no waiting. Where SC2's recordings differ, they count. Times there are real seconds at Faster speed: `loops = seconds * 22.4`.

#### Gas — Liquipedia vs EM

| Parameter | Liquipedia | Loops | EM value | Delta | Rationale |
|-----------|-----------|-------|----------|-------|-----------|
| Inside geyser time | 1.415s | 31.7 | 31.7 (`GAS_HARVEST_DURATION_LOOPS`), 32 in effect | 0% | Direct match. SC2 profiler confirms 32 loops inside (#665) |
| Gas cargo | 4 | — | 4 (`GAS_CARGO`) | 0% | Direct match |
| Serial access | 1 at a time | — | 1 (`GasSlot.MAX_INSIDE`) | 0% | Direct match (#682) |
| Max gas rate | 169.61/min | 31.7/delivery | — | — | Theoretical (zero walk time) |
| Rate of 1, 2, 3 workers | 61, 123, 163/min | – | not measured since the walk changed | – | For a geyser at short distance. `LiquipediaGasRateCalibrationTest` compares with it; to be replaced on rung 1l |

#### Minerals — Liquipedia vs EM

| Parameter | Liquipedia | Loops | EM value | Delta | Rationale |
|-----------|-----------|-------|----------|-------|-----------|
| Occupy time | 1.99s | 44.6 | 46 from landing to cargo | – | SC2's recordings show 46. Liquipedia counts from another point or rounds |
| Pause before return | 0.3571s | 8.0 | post-pickup 8 loops | 0% | Direct match |
| Mineral cargo | 5 (7 rich) | — | 5 (`MINERAL_CARGO`) | 0% | Direct match |
| Max rate / 8 fields | 1206/min | — | — | — | Theoretical (zero walk time) |

#### MULE (trip-based)

| Parameter | Value | Source |
|-----------|-----------|--------|
| Cargo per trip | 25 (`MULE_MINERAL_CARGO`) | Fitted to the total of one playbook (#726), agrees with Liquipedia's 225 per MULE at short distance |
| Standing time at the patch | 66 loops: the 46 of a worker and 20 more (`MULE_MINING_OVERHEAD_LOOPS`) | Fitted to the same total (#717) |
| Lifetime | 1452 loops (64.8s); Liquipedia 64s | Dual run (#613) |
| How it mines | Walks to the nearest patch, mines beside a worker without taking the dock, brings the minerals home, until it expires | #717 |

Both fitted values made up for worker walks that were wrong at the time. The playbook they were fitted to is now 18.8% too low, workers and MULE together (§Current Accuracy). No per-loop recording of a MULE exists.

**Gas rate MAPE improvement (#675):** vespeneCollectionRate MAPE at 5-min dropped from 29.9% to 15.3% (aggregate, 236 player runs). Per-race: Protoss 16.1→15.2%, Terran 24.0→13.2%, Zerg 31.8→25.4%. Zerg residual is variance-driven (per-replay cycle differences), not systematic bias.

**Seeded geyser positions (all races):** (15,11) and (11,15) relative to town hall at (8,8) = 7.6u symmetric. **SC2 API positions (#602):** real geysers on TorchesAIE_v4 are asymmetric — 5.7u and 8.5u from Nexus center (avg 7.1u). All 10 calibration baselines now include 32 geyser positions (full map); `DualRunCalibrationTest` filters to the 2 within 12u of the town hall.

**Inter-geyser distances (#671):** Across 118 oracle replays (451 geyser pairs), 8.9% of pairs are less than 5.0u apart. The dominant cluster is at exactly 4.0u — two geysers on the same axis separated by 4 tiles. Min=0.0 (rebuilt geysers), P5=4.0, median=14.9, max=164.8. The old position-based gas slot dedup (`distance < 5.0`) rejected the second geyser at these bases, causing 14% gas building under-count at 5-min. Fixed by tag-based dedup in #671.

**Geyser angular separation survey (#693):** Across 744 replays (51 maps, 1488 base pairs), 8/51 maps have close-angle geysers (<40° from TH center). Tightest: Mothership LE at 29.7° (4.0u inter-geyser), Turbo Cruise '84 LE at 31.9° (4.0u). However, the minimum walk path separation at the midpoint is ~2.0u across all maps — above the 1.5u COLLISION_DIAMETER. Walk collision between cross-geyser workers is not physically possible on any map in the ladder/tournament pool. The congestion model (#689, later removed in #696) was the correct mechanism for the dual-geyser asymmetry.

---

## 5. Mineral Patch Geometry

| Constant | Value | Source | Confidence | In code |
|----------|-------|--------|------------|---------|
| Close patch distance | avg 6.6 units | Oracle replay mineral positions | **Calibrated** — #567 | — |
| Far patch distance | avg 7.6 units | Oracle replay mineral positions | **Calibrated** — #567 | — |
| Patches where the map gives none | Those of the top start base of TorchesAIE, on the grid beside the town hall | Recorded positions; until #916 made up at 7.0 and 7.5 tiles, overlapping and off the grid | **Calibrated** — #916 | `MineralPatch.madeUp` |
| Patch distance (config) | 7.0 units | Does nothing: loaded, and read by tests only | No effect | `starcraft.physics.minerals.patch-distance` |
| SC2 API distances (TorchesAIE_v4) | 6.0–7.6u (center-to-center), mean 7.08u | SC2 observation API | **Calibrated** — #605 | — |
| Close patch minerals | 1500 in the emulator, **1800 in SC2** | `patchObservations` of 288 recordings without an enemy, P0, P1, P2 and P4 (`RecordingScriptsTest#sc2DecidesAsWritten`) | **Wrong in the emulator** (`MineralPatch`, `WorkerSimulation`) | — |
| Far patch minerals | 750 in the emulator, **900 in SC2** | the same, P3, P5, P6 and P7 | **Wrong in the emulator**. Matters once patches run out, after about 10 minutes | — |

**SC2 API patch positions (#605):** All 10 calibration baselines now include exact mineral patch positions from the SC2 observation API (154 patches per map). The DualRunCalibrationTest injects these via `setMineralPatchResources()` before `reset()`, so the EM uses real distances instead of the default 7.0u uniform distance. TorchesAIE_v4 starting base patches are 6.02, 6.50, 6.80, 7.16, 7.43, 7.50, 7.57 and 7.63u from the Nexus centre, in line with the oracle replay averages. (An earlier version of this section said 3.0–5.9u; that does not match `profiler/patch-geometry-torchesaie.json`.)

---

## 6. Mining Efficiency Factors

**There are none, and none may be added.** The per-race factors (0.984 to 0.997) were removed in #623. Totals come from the walks and the harvest time alone. Current totals by number of workers: §Current Accuracy.

**SC2's own income by number of workers** (Protoss, TorchesAIE_v4, dual-run playbooks; good for orientation only, the opponent was alive and it is not on record how the workers were counted):

| Workers | Workers/patch | Rate/worker/min | Efficiency |
|---------|---------------|----------------|------------|
| 1-16 | ≤2.0 | 57.0 | 100% |
| 20 | 2.5 | 50.9 | 89.3% |
| 23 | 2.9 | 47.7 | 83.7% |
| 24 | 3.0 | 46.8 | 82.1% |
| 30 | 3.8 | 37.5 | 65.7% |

**Gas with 6 workers** varies between launches in SC2: {1044, 1204, 1204, 1044, 1204} at tick 304 (`calibration/multi-run/cal-gas-dual-6w-run-{1..5}.json`, #688). The baseline was the more frequent 1204. No evidence: the buildings stand beside their geysers (§4).

---

## 7. Race Mechanics

### Protoss — Chrono Boost

| Constant | Value | Source | Confidence |
|----------|-------|--------|------------|
| Energy cost | 50 | SC2 mechanics | **Published** |
| Duration | 448 loops (20s) | SC2 mechanics | **Published** |
| Speed multiplier | 0.5 (50% faster) | SC2 mechanics | **Published** |
| Nexus starting energy | 50 | SC2 mechanics | **Published** |
| Max caster energy | 200 | SC2 mechanics | **Published** |
| Energy regen | 0.5625/s ÷ 22.4 per loop | SC2 mechanics | **Published** |
| Gateway warp-in | 80 loops (3.6s) | SC2 mechanics | **Published** |

### Terran — MULE & Orbital Command

| Constant | Value | Source | Confidence |
|----------|-------|--------|------------|
| MULE lifetime | 1452 loops (64.8s) | SC2 dual-run MULE isolation | **Calibrated** — #613 |
| MULE cargo | 25 minerals/trip | Fitted to the same playbook, agrees with Liquipedia | **Calibrated** — #717, #726 |
| MULE mining overhead | 20 loops | Fitted to the total of the MULE playbook, with worker walks that were wrong then (§4) | **Calibrated** — #717, due for a new measurement |
| MULE calldown energy | 50 | SC2 mechanics | **Published** |
| OC starting energy | 50 | SC2 mechanics | **Published** |
| Addon mineral cost | 50 | SC2 mechanics | **Published** |
| Reactor gas cost | 50 | SC2 mechanics | **Published** |
| Tech Lab gas cost | 25 | SC2 mechanics | **Published** |

### Zerg — Larva & Inject

| Constant | Value | Source | Confidence |
|----------|-------|--------|------------|
| Larva spawn interval | 246 loops (~11s) | Community | **Estimated** — pending AutoSpawnCalibrationTest |
| Larva regen loops | 245 | ZergRaceModel | **Estimated** |
| Max larva per hatchery | 3 | SC2 mechanics | **Published** |
| Max inject larva | 19 | SC2 mechanics | **Published** |
| Inject larva count | 4 | SC2 mechanics | **Published** |
| Inject energy cost | 25 | SC2 mechanics | **Published** |
| Interceptor build time | 202 loops (~9s) | Community | **Estimated** — pending AutoSpawnCalibrationTest |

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

**Starting entity costs (#751):** Starting workers and buildings at game loop 0 are free — `EmulatedGame.startTraining()` skips `recordTrainSpending` when `completesAtLoop == 0`, and `handleBuildingBorn()` skips `recordBuildSpending` when `loop == 0`. Previously, TrackerIntentExtractor-driven starting workers recorded 600 minerals (12 × 50) and starting town halls recorded 400 minerals of false economy spending at tick 0.

---

## 9. Production Timing

### Train Times (67 unit types)

| Status | Count | Source | Test |
|--------|-------|--------|------|
| **Calibrated** | 25 | Oracle replays (SC2TrainTimeCalibrationTest, MorphTimeCalibrationTest) | SC2TrainTimeCalibrationTest |
| Published | 2 | Liquipedia (Lurker, Ghost) | — |
| Estimated | 6 | Community (seconds × 22.4) | — |
| Uncalibrated | 30 | Default 672 loops (30s) | — |
| Same-as / auto | 4 | Derived | — |

Calibrated Protoss: Probe (272, 756 obs), Zealot (608, 42 obs), Stalker (676, 5 obs — low confidence), Immortal (880, 26 obs), Observer (480, 19 obs), Phoenix (560, 12 obs).
Calibrated Terran: Marine (554, 180 obs), Marauder (781), SCV (272, 1443 obs), Siege Tank (720, 188 obs), and 11 more.
Calibrated Zerg morphs: Baneling (322, 166 obs), Ravager (271, 62 obs), Brood Lord (542, 6 obs), Overseer (267, 13 obs).

### Build Times (53 building types)

| Status | Count | Source | Test |
|--------|-------|--------|------|
| **Empirical** | 34 | AI Arena replays | SC2BuildTimeCalibrationTest |
| **Calibrated** | 3 | Oracle replays | — |
| Estimated | 15 | Community (ticks × 22) | — |
| Same-as | 1 | Derived | — |

### Upgrade Times (82 upgrades)

All from LotV balance data (game_seconds × 22.4). Confidence: **Published**. Fallback: 100s × 22.4 = 2240 loops.

### Upgrade Costs (82 upgrades)

All from LotV balance data. Confidence: **Published**.

---

## 10. Supply

| Constant | Value | Source | Confidence |
|----------|-------|--------|------------|
| Nexus / CC / OC / PF supply | 15 | SC2 standard | **Published** |
| Pylon / Supply Depot supply | 8 | SC2 standard | **Published** |
| Hatchery / Lair / Hive supply | 6 | SC2 standard | **Published** |
| Overlord / Overseer supply | 8 | SC2 standard | **Published** |
| Max supply | 200 | SC2 standard | **Published** |

Unit supply costs: all 67 unit types mapped. Source: LotV balance data. Confidence: **Published**.

---

## 11. Unit Stats

### Hit Points / Shields / Armour (68 unit types)

| Status | Count | Notes |
|--------|-------|-------|
| **Filled in** | 18 | Hand-entered HP/Shield/Armour values, not checked against SC2; Probe 45/20, Observer 100/20, Void Ray 100/100 and SCV armour 1 look wrong (#862) (Probe, Zealot, Stalker, Immortal, Zergling, Roach, Hydralisk, Queen, Marine, Marauder, SCV, Drone, Overlord, Observer, Void Ray, Mule, Egg, Larva) |
| **Placeholder** | 50 | Default 100/0/0 — known incomplete (#862) |

Building health: all 53 types mapped with real values. Confidence: **Published** (SC2 balance data).

### Unit Attributes — LIGHT / ARMORED / BIOLOGICAL / etc. (68 unit types)

All from patch 5.0.16 ground truth (starcraft2.ai). Confidence: **Calibrated** — validated by SC2DataAttributeCalibrationTest against 68 entries including `UNKNOWN`.

---

## 12. Combat

### Combat Stats (68 unit types)

| Status | Count | Notes |
|--------|-------|-------|
| **Calibrated** | 10 | Real damage/cooldown/range (Marine 6/1/5.0, Marauder 10/2/5.0+10 vs Armored, Stalker 13/1/5.0+4 vs Armored, Zealot 8/2/0.5, Immortal 20/2/5.5+3 vs Armored, Queen 20/2/5.0, Zergling 5/1/0.5, Roach 9/2/4.0, Hydralisk 12/1/5.0, SCV 5/2/0.5) |
| **Placeholder** | 55 | Default 5/2/3.0 — stub values, Probe and Drone included (#862) |
| Non-combatant | 3 | 0/MAX/0 (Mule, Egg, Larva) |

Combat cooldowns are in simulation ticks (not SC2 data editor values) — no game-speed scaling needed.

### Blink (Stalker only)

| Constant | Value | Source | Confidence |
|----------|-------|--------|------------|
| Blink range | 8.0 tiles | SC2 mechanics | **Published** |
| Blink cooldown | 21 ticks (~20.6s at 0.982 s per tick; the code comment assumes 500 ms) | SC2 mechanics | **Published** |
| Shield restore on blink | 40 | SC2 mechanics | **Published** |

### Sight Ranges (68 unit types + all buildings)

Most defaulted to 9. Probe is 8, Stalker 10, Assimilators 6; Creep Tumors and Stasis Trap 0. Confidence: **Estimated** — not individually validated.

---

## 13. Building Footprints

All building types mapped to rectangular tile footprints via `SC2Data.buildingFootprint(BuildingType)` (#736), returning an immutable `SC2Data.Footprint(width, height)` record (#740) with `halfWidth()`/`halfHeight()` helpers. `enforceWall()` uses `insideFootprint()` — axis-aligned rectangle containment check, tile-inclusive boundaries.

| Footprint | Half-extents | Examples |
|-----------|-------------|----------|
| 5×5 (Large) | 2.5 × 2.5 | Nexus, CC, Hatchery |
| 4×4 | 2.0 × 2.0 | Ultralisk Cavern |
| 3×3 (Medium) | 1.5 × 1.5 | Gateway, Barracks, Spawning Pool, Evolution Chamber, Nydus Canal, Assimilator, Refinery, Extractor |
| 2×2 (Small) | 1.0 × 1.0 | Pylon, Supply Depot, Photon Cannon, Spine/Spore Crawler |
| 1×1 (Tiny) | 0.5 × 0.5 | Creep Tumor |

Confidence: **Published** (SC2 data editor), as rectangles. Evolution Chamber, gas buildings (#738) and Nydus Canal (#750) were 2×2 until then.

**SC2's real shapes are not all rectangles** (`FootprintData.xml`, SC2GameData, read 2026-12-23). The nexus is an octagon with the corners (±1, ±2.5), (±2.5, ±1). A gas building is an octagon with (±0.75, ±1.5), (±1.5, ±0.75). A *free* geyser is a 2×2 square with slanted ears, 16 corners (§0; corrected 2026-12-26, the square alone is the older layer `liberty.xml`), not 3×3. The emulator uses the octagon for the nexus when workers mine (§0). Everything else, army movement included, still uses the rectangles above, and a free geyser is marked as 3×3. Other buildings have not been looked up.

**Mineral patches** are 2×1 tiles. For mining workers the emulator uses exactly that (§0). For the NavMesh each patch is still a circle of radius 0.5 on the terrain grid (`MINERAL_PATCH_OBSTACLE_RADIUS`, #766), which marks 2 tiles. Mining at the own base no longer uses it (#897). Paths from another base, gas walks and army units still do, until rung 8.

---

## 14. Insights and Derived Physics

The constants above combine with the simulation mechanics to produce emergent behaviour. These derived values explain *why* the economy numbers are what they are.

### Mining cycle breakdown

One worker, from SC2's recordings and equal in the emulator (`LiveWorkerCycleTest`), from drop to drop once the cycle repeats (the first one can be 1 to 2 loops longer, and one on P6 took 125): a cycle is 54 loops standing at the patch plus both walks. P0 105 loops, P1 and P2 109, P3 121, P4 119, P5 121, P6 124, P7 120.

**Income of one worker alone:** 5 minerals × 1344 loops per minute / cycle = 64 per minute on P0, 54 on P6.

**Sharing a patch.** One worker occupies its patch for 46 loops of the cycle, counted to the cargo (one in its pause does not block, §0). Two workers therefore fit on a patch with time to spare, three need 138 of 105 to 124 loops and have to wait or leave.

### Gas cycle breakdown

See §4. SC2: about 131 loops with 3 workers on one geyser. The geyser itself allows one trip per 32 loops.

### Tick-boundary quantisation

The simulation's 22-loop tick creates a time resolution of 0.982 seconds. Before sub-tick chaining, state transitions (arrive→mine, mine→return, return→deposit) wasted the remaining loops in the tick — up to 22 loops lost per transition, 3 transitions per cycle, potentially 15% of cycle time evaporated at tick boundaries.

Sub-tick chaining (implemented in #578 for movement, #583 for mining, #584 for gas) tracks `loopsRemaining` within each tick and chains transitions immediately. This eliminated the dead time but also exposed physics constant errors that the quantisation had been masking — calibration sweeps that previously showed wide plateaus of identical output now show distinct values at each constant.

**Production completions** also use loop precision (#601). `PendingCompletion` tracks `completesAtLoop` and `fireCompletions` compares against `gameFrame * LOOPS_PER_TICK`. Training/building/research completions fire in the first tick whose loop range includes the completion loop — no truncation. Probe training cadence: [13, 12, 13, 12, 12] (was [12, 12, 13, 12, 12] with tick-level integer division).

**General principle:** In any tick-based simulation, if a calibration sweep shows plateaus where different constant values produce identical output, the time resolution is too coarse to express the constant. Fix the resolution before calibrating the constant.

### Cumulative drift

Small errors per cycle add up through production: fewer minerals, later workers, fewer minerals. That is why the pinned tests replay SC2's own build times. Their gap today is in §Current Accuracy.

### Phases of the harvest

| Phase | Loops | Set by |
|-----------|-------|--------|
| From landing to cargo | 46 | `approach-animation-loops` 24 + `mining-duration-loops` 22 |
| From cargo to the first step home | 8 | `post-pickup-loops` |
| At the nexus | 0 | `deposit-duration-loops` |
| **Together** | **54** | |

Earlier values (approach 11.5, 20, 23; post-pickup 0, 7; deposit 12, 7, 2) each made up for a mistake elsewhere. They are in the history file.

**Finding on calibration:** with the same phase lengths for all workers, deliveries fall into step, and a total at one tick jumps by whole deliveries. A total that matches says little.

### Rate computation algorithm

SC2 mineral rates are quantised at exactly 28 minerals/min (`MINERAL_CARGO(5) × LOOPS_PER_MINUTE(1344) / 240 = 28`), implying SC2 counts discrete deliveries in a **240-loop sliding window**. The EM now uses a matching 240-loop (11-tick) sliding window in EconomyTracker (#676). Previously used EMA (α=0.25 minerals, α=0.35 gas), which compensated for delivery timing errors but diverged from SC2's quantised signal. Physics improvements (#656, #661, #707, #733) tightened delivery timing enough that the sliding window now outperforms EMA at all checkpoints.

EconomyTracker uses a 240-loop (11-tick) sliding window (`WINDOW_TICKS = ceil(240/22) = 11`). Rate = `windowIncome × LOOPS_PER_MINUTE / windowDuration`. The window advances every tick, overwriting the oldest slot in a circular buffer. The ~0.83% rate effect from tick quantisation (242 loops actual vs 240 theoretical) is accepted per the "no compensation constants" rule.

**Historical:** EMA (α=0.25 minerals, α=0.35 gas) was used before #676. At 7-min, EMA produced 38.6% mineral MAPE vs sliding window's 38.2% — a small improvement. At 1-min, the window is dramatically better (54.2% → 21.6%) because EMA's lag suppresses early-game rate signals.

### Snapshot-aligned spending (#579)

SC2 reports spending via PlayerStatsEvents every 160 game loops (~7 seconds). The EM now aligns spending snapshots to these boundaries: `EconomyTracker` maintains "reported" spending fields flushed on the first tick at or after 160 loops, which in effect is every 176 loops. `currentStats()` returns reported values, matching SC2's reporting lag. Impact: mineralsUsedCurrentTechnology improved from 16.7% to 15.4% MAPE, vespeneUsedCurrentTechnology from 41.0% to 39.7% MAPE. Remaining gap is structural — EM production decisions differ from oracle replay build orders.

### Rate measurement cadence

SC2 emits PlayerStatsEvents every 160 game loops (7.14 seconds) — confirmed empirically across 118 oracle replays (96.8% of 9183 intervals are exactly 160 loops). `starcraft.economy.rate-interval-loops` (default 160) sets only the interval of the spending snapshot, which fires every 8 ticks (176 loops). The rate window is the separate 240-loop window above.

Diagnostic (#590) measured the cadence contribution (pre-EMA, simple window) by comparing MAPE at 154-loop (old 7-tick) vs 160-loop (new) windows. Cadence alignment is not the dominant factor — income physics deficit (#591) drives rate MAPE. The EMA switch (#593) supersedes these simple-window measurements.

### Initial worker stagger

**Removed (2026-12-23, #895).** SC2 has none: all 12 workers leave on loop 1 (§0, rung 1f). The two values, a stagger of 6.1 loops (#578, #609) and a delay of 40 loops (#619), had been tuned until the first deliveries and the balance at tick 304 looked right. They made up for the single spawn point the EM had instead of SC2's 12 tiles.

### Worker management constants

| Constant | Value | Effect |
|----------|-------|--------|
| `MAX_TRANSFER_PER_EXPANSION` | 4 | Workers auto-transferred when a new base completes |
| `MIN_MINERAL_WORKERS_BEFORE_GAS` | 4 | Gas workers won't be assigned if mineral count drops below this — lowered from 8 to 4 (#675); players assign gas at expansions with 7+ workers |
| `OPTIMAL_WORKERS_PER_BASE` | 8 | `PATCHES_PER_BASE × MAX_MINERS` — first saturation tier |
| `PROBE_BUILD_ROUND_TRIP_TICKS` | 7 | Protoss worker returns to mining after 7 ticks when warping a building |
| Builder pause (Terran) | ceil(buildDuration / LOOPS_PER_TICK) | SCV paused for full building construction time (#601) |
| Builder pause (Zerg) | 0 | Drone consumed — no pause mechanic |

### Expansion transfer mechanics (#614)

When a new town hall completes, `rebalanceMineralWorkersAcrossBases()` transfers up to `MAX_TRANSFER_PER_EXPANSION=4` workers from the most saturated existing base to the new base. Workers are set to `TRANSFERRING` state and physically walk to the new base using the standard acceleration model — they produce no income during transit.

| Metric | Value | Source |
|--------|-------|--------|
| Workers transferred | 4 | Capped by `MAX_TRANSFER_PER_EXPANSION` |
| Transfer walk time | 9 ticks (8.8s) | `ExpansionTransferDiagnosticTest` — 31.1u at 3.9375 u/s |
| First worker arrives | tick +7 | Workers arrive staggered over ticks +7 to +9 |
| All workers arrived | tick +9 | 31.1u distance, trapezoidal velocity profile |

Walk time scales linearly with main-to-expansion distance: 9 ticks at 31.1u, ~6 ticks at ~20u (close natural), ~12 ticks at ~40u (far third). Real SC2 natural expansions are typically 20-40 units from the main base.

**New probes mine at their training Nexus.** After transfer, both Nexuses train probes continuously. Each new Probe mines at its training base. Over a 305-tick playbook run, this produced main=19, exp=43 (62 total) — heavy expansion saturation.

**SC2 behavioral difference:** In the SC2 debug-API baseline, workers do NOT auto-transfer — all workers stay at the main base. The EM models real player behavior (transferring 3-5 workers on expansion). This causes an expected difference in income. SC2 has 3530 minerals at tick 304 in `cal-expansion-transfer`; the emulator was last measured on an older recording (5825 against 2550).

`countWorkersPerBase(Race, List<Building>, List<Unit>)` uses snapshot unit positions (from PlayerState) and does NOT reflect `SimulatedWorker` internal positions. To measure expansion worker distribution accurately, use `workerSnapshots()` with proximity calculation.

**Gas rebalancing on mineral sync (#675):** `syncMineralWorkersFromGt()` redistributes mineral workers between bases each tick, but previously never checked if expansion gas slots needed workers. Added `rebalanceGasWorkers()` call at the end of `syncMineralWorkersFromGt()` so that undersaturated gas slots at any base are filled whenever the mineral worker count allows (respects `MIN_MINERAL_WORKERS_BEFORE_GAS=4` guard).

### Gas worker estimation (#615)

| Constant | Value | Source | Confidence |
|----------|-------|--------|------------|
| GAS_PER_WORKER_PER_MIN | 38.0 (test code only) | Decomposition sweep across 118 oracle replays | 34.0 was the result of the #639 sweep; every test that defines the constant uses 38.0 |

Estimates gas worker count from GT vespeneCollectionRate: `round(gtRate / 38.0)`. The #639 sweep (its test no longer exists) covered 30–60 and found income MAPE floors at 15.2% in the 30–44 range. Value 34 minimises combined income MAPE (15.4%) and rate MAPE (25.1%). Previous value (54) systematically under-estimated worker count, adding ~5% unnecessary rate error. The remaining 25% is the structural floor.

### Race-specific production mechanics

| Race | Mechanic | Value | Notes |
|------|----------|-------|-------|
| Zerg | Parallel production | true | Multiple hatcheries can train simultaneously |
| Zerg | Zergling twin spawn | 2 per train | One train intent produces 2 Zerglings; supply cost is 1.0 per train (2 × 0.5) — fixed #580 |
| All | Gas efficiency factor | 1.0 (default) | `RaceModel.gasEfficiencyFactor()` seam — no race overrides |

### Known constant discrepancy

`LARVA_REGEN_LOOPS=245` (ZergRaceModel) and `LARVA_SPAWN_INTERVAL=246` (SC2Data) represent the same mechanic — larva auto-spawn interval — with a 1-loop difference. Both are estimated from community sources. Should be unified once calibrated against oracle data.

---

## 15. Worker-Worker Collision — DOES NOT EXIST (#826)

**SC2 mining workers do not collide with other workers.** Per-loop SC2 recording (`cal-worker-collision-obstacle.json`, #826): one miner and one stationary obstacle probe at (127, 162). The miner passes within 0.131-0.177u of the obstacle every cycle (collision diameter = 0.75u), on BOTH gather and return legs, 10 consecutive cycles. Zero avoidance, zero deflection, zero routing around the obstacle.

All steering and collision code for workers was removed in #826 (the calibration data is kept in `steering/ApproachSteeringReference.java`). Workers are not bodies of the physics engine either (#897), so nothing pushes them.

**What actually causes walk extension at moderate saturation — SC2 auto-mining patch selection (#840):**

A worker is retargeted when it arrives at an occupied dock, on the next loop or not at all (§15b Finding 2). That adds walk distance.

| w/p | Workers | Source | Switch rate | Notes |
|-----|---------|--------|-------------|-------|
| 2.0 | 16 | like-for-like run3+run4, created at once | 1.7% (2/118) | Near-zero at true 2.0 w/p |
| 3.0 | 24 | like-for-like run3-6, created at once (verified) | **14.1% (83/589)** | 4 launches, all 24 workers per loop |

The earlier 27% at "3.0 w/p" was from sustained-order-16w which has 23 workers (2.875 w/p), not true 3.0 w/p. The verified 24w rate is 14.1%.

SC2 auto-mining experiments (all confirmed):
- **Workers walk straight lines**, except round a corner (§0, rungs 1e to 1j; for a lone worker that is on P3 and P6) — zero direction changes at all saturations (0, 0, 6, 2 out of hundreds of trips)
- **Workers are patch-loyal** — killing 1 of 4 workers: 3 survivors stay on exact same patches, empty patch stays empty
- **SC2 auto-distributes on initial assignment** — 4 workers right-clicked to 1 patch → distributed to 4 different patches. Not immediate: each walks to the commanded patch and is retargeted at its dock (§15b VERIFIED, Finding 1)
- ~~Patch switches have 62+ loops of stops — worker arrives, waits at occupied patch, then walks to alternative~~ — superseded by order-tag data: a retarget shows on the loop after arrival; a worker that waits is not retargeted (§15b VERIFIED, Finding 2)

**In the emulator:** returning to the patch last mined, and leaving only on arrival at a taken dock, are the same as SC2. Where stay-or-leave and the choice of patch still differ: §0 "EM as built".

**Routes round terrain:** SC2 workers go round buildings, mineral patches and walls, not round other workers. How is known for mining walks (§0, rungs 1e to 1j): corner points on the walking mesh, the direction corrected on every loop. Workers do not slow down at a corner. For free walking round buildings and cliffs it is still to be compared (rungs 7 to 9). First recordings: §15b "Obstacle routing experiments".

**Discovery methodology (#826):** Starting from aggregate walk distance statistics (mean across 36 workers) and calibrating shape functions against them wasted weeks. A single-worker per-loop trace with one stationary obstacle revealed the fundamental model gap in minutes. The rule: always isolate to the minimum case first.

---

## 15b. Auto-Mining Patch Selection

What SC2 does is in §0 "Auto-mining contention", counted by `profiler/decision-facts.py`. How it was found, in the order it was found: `docs/benchmarks/sc2-patch-choice-evidence.md`, history only.

---

## 16. Not Yet Modeled

Explicit gaps between the simulation and real SC2. Each gap's impact on economy accuracy is noted.

### Close and far patches

On TorchesAIE one worker needs 105 loops on the nearest patch and 124 on P6, so the nearest gives 18% more. (An earlier version said about 40%; the recordings do not show that.) With real maps the emulator uses the real patch positions. Unit tests without a map use made-up ones at 7.0u and 7.5u (#651).

### Building morph unavailability

Building morphs (Hatchery→Lair→Hive, CC→OC/PF) are tracked via tracker events and the building type is updated immediately. The morph period during which the building is functionally unavailable (can't produce units, reduced or absent capabilities) is not simulated. Impact: minor for economy — these morphs are infrequent and short relative to game duration.

### Worker pathing: two systems

Mining at the own base has SC2's route from `PathFinder`: the footprints and the ground within 16 tiles of the town hall (§0, #897, #916). A patch that is mined out is taken out of the mesh; that is not recorded. Without terrain the ground is open on all sides. Gas walks, transfers to another base and workers coming from another base use only the NavMesh (`NavMeshPathfinder.findPath()`, asked once per route). Its triangles do not lie on the footprint corners as SC2's do, so these walks cannot be exact. Workers that are idle, scouting or building do not walk to where they are sent; they stand still. Planned: one mesh for all (rungs 1l, 7 to 9).

The NavMesh part, as it is today:

- `EmulatedGame()` starts with `TerrainGrid.emulatedMap()` (64×64); `setTerrainGrid()` sets a real map (#734). `setMineralPatchResources()` makes a flat, larger grid when patches lie outside (#756).
- Patches are circles of radius 0.5 on the grid (#766), portals whose middle is not walkable are skipped, and buildings do not rebuild the worker's mesh (§2b).
- The last waypoint is the exact target, not the middle of its tile (#766).

**Fog decoupling (#734):** Fog-of-war visibility filtering is controlled by `fogEnabled` (default false), independent of terrain. Previously gated on `terrainGrid != null`, which coupled pathfinding terrain with snapshot visibility filtering. Production profiles (`EmulatedEngine`, `EmulatedSC2Server`) enable fog explicitly.

**Building collision (#736, #743, #766):** `enforceWall()` checks terrain walls via `heightAt()==WALL` and building footprints via `insideFootprint()` — see §13. Army units cannot enter WALL tiles or building footprints (complete or incomplete). Workers are not affected by `enforceWall()`. `enforceWall` checks all buildings via `insideFootprint()` (entry-only: blocks if unit is outside and tries to enter). The `isWalkable` skip for obstacle-registered buildings was removed in #766 to decouple army movement from the worker obstacle layer. Initial buildings are registered as obstacles on `reset()`.

**Army building obstacles (#731, #811):** Buildings are registered as rectangular obstacles on `TerrainGrid` via `markRectangularObstacle()` from the moment construction starts (incomplete buildings block pathing, matching SC2). `enforceWall()` remains as a safety net for edge cases. All 7 navmeshes are rebuilt when a building is placed or destroyed — `MovementStrategy.rebuildMeshes()` rebuilds meshes from the modified terrain grid and clears all cached waypoints. Building obstacles are cleared on `reset()` via `clearAllObstacles()`.

**Resource obstacles (#732, #742, #811):** Vespene geysers are registered as 3×3 rectangular obstacles (half-extents 1.5) on `TerrainGrid` via `setGeyserResources()`. The 3×3 footprint matches gas buildings (Assimilator/Refinery/Extractor) 3×3 in the SC2 data editor (#738); a free geyser is really smaller, with 16 corners (§13). Mineral patches are already registered as circular obstacles (radius 0.5) by `WorkerSimulation` on the shared grid — army A* routes around both. Geyser registration triggers `rebuildMeshes()` to update all 7 navmeshes. Geyser obstacles are cleared and re-registered when `setGeyserResources()` is called, and cleared on `reset()` via `clearAllObstacles()`.

### Larva spawn calibration

Larva spawn interval (246 loops) and inject larva count (4 per inject) are estimated from community sources. `AutoSpawnCalibrationTest` exists but hasn't been run against sufficient oracle data to calibrate. Impact: affects Zerg unit production timing, not mineral/gas income directly.

### Chrono Boost interaction model

Whether multiple Chrono Boosts on the same building stack additively, refresh the timer, or are rejected. Currently modeled as a 50% speed multiplier for 448 loops (single application). Real SC2: a second Chrono Boost refreshes the timer (resets to 20 seconds). Impact: affects Protoss production timing for key units (early Stalkers, Immortals).

### Geyser entrance queuing

One worker inside at a time (`GasSlot.MAX_INSIDE=1`); the others wait at the door. `GasSlot.ENTRY_LOCK_DURATION` (default 0) could add a lock; sweeps showed no effect (#639). How SC2 workers wait at a geyser has not been recorded loop by loop (rung 5).

### Place where new workers appear

New workers appear on the edge of the nexus towards the middle of the minerals, on the 5×5 square grown by 0.375 and without its cut corners (`rallySpawnPos`): (127.38, 161.79) on the top base. SC2, bottom base: all 24 new probes at (127.38, 47.34) (`profiler/first-delivery-timing-run1.json`, live enemy, so no evidence yet). That is (127.38, 160.66) on the top base, about 1.1 tiles away. To be compared to the fp on rung 1k. The 12 workers of the start stand on SC2's 12 tiles (rung 1f).

### Also not modelled

- One contention rule: "3 against none" (§0, #902). And SC2's own order of its workers on each loop, which the emulator shuffles in its own way (§1b, #857).
- Cliffs between a town hall and a far patch: workers walk straight over them (§0, rung 9).
- Acceleration per unit type (§20) and facing (§22).
- Random weapon speed (§1b).
- The part of the walking mesh that belongs to cliffs, ramps and other buildings (rungs 8, 9).

---

## 17. Economy Calibration

### Standing rules

1. **Real SC2 is available.** The SC2 client is installed. `PlaybookSC2RecorderTest` drives it via the API. Always record controlled baselines from real SC2 — never approximate or guess.
2. **Use controlled SC2 recordings, not oracle replays.** Oracle replays (blizzard ladder, tournament packs) have combat, scouting, harass, variable builds on dozens of different maps. They confound physics with player behaviour. Create isolated economy-only playbooks and record SC2 baselines for them.
3. **Debug-kill enemies in economy-focused recordings.** When recording SC2 baselines for economy calibration, use the debug API to kill all enemy units at game start. Enemy scouts, harass, and attacks confound economy measurements — the baseline must isolate economy physics from combat interference.
4. **Use real maps and real terrain.** The EM must run on the same map and terrain as SC2. Flat grids, synthetic maps, and coordinate offsets all create noise that masks real physics errors. If the comparison isn't apples-to-apples, the numbers are not valid for calibration.

### Methodology — pinned calibration (primary)

Two calibration modes, both on real TorchesAIE terrain (160×208 pathing grid cached at `terrain/Torches AIE.pathgrid`):

1. **Fixed-worker dual-run** (`calibrate()`): Playbook-driven, real terrain, real coordinates. EM runs the same playbook as SC2 with supply-triggered builds. Validates per-worker mining physics.
2. **Pinned build order** (`pinnedCalibrate()`): Replays SC2's exact build timings (probe completions, building placements at recorded positions) into the EM. Eliminates production feedback loop — isolates economy accuracy from build-order divergence. Building positions recorded in `*-buildings.json`.

**Snapshot fix:** EM's `snapshot()` excludes workers in BUILDING state (task=BUILDING during Protoss warp). Matches SC2's reporting — probe counts align without workarounds.

### Results

Current numbers: §Current Accuracy. Older result tables and the list of finished calibration work are in the history file. None of them holds for today's code.

**First delivery of a new worker in SC2 (#767):** 24 new probes, 139 to 151 loops with 12 to 19 workers on the base, 142 to 166 with 24 to 27, 173 to 205 with 32 to 36 (`profiler/first-delivery-timing-run1.json`). To be compared again on rung 1k.

**Per-base tracking:** `CalibrationSnapshot.workersPerBase` captures per-town-hall `assignedHarvesters` from SC2 observation API. `PlaybookSC2Adapter.extractWorkersPerBase()` reads this from raw observation units. `pinnedCalibrate()` uses per-base data (when available) to inject workers at the correct Nexus via `injectWorkerAtBase()`. Existing baselines without per-base data fall back to main Nexus injection.

### Open gaps

| Gap | Where it belongs |
|-----|----------|
| Totals up to 4% too low up to 12 workers (6 workers equal), 7 to 31% too low above, two bases far off | The ladder: every walk exact (1j, 1n, 1k, 1l), then sharing out (2 to 4), several workers on gas (5) and rebalancing (6). Do not tune totals |
| Gas worker estimation in standalone mode uses `GAS_PER_WORKER_PER_MIN=38.0` from the recorded rate | §14. An estimate; dual runs do not use it |
| Only TorchesAIE has a pathing grid | #760. One map is enough until its routes are exact |

### Rate algorithm

240-loop sliding window (11 ticks), matching SC2's quantisation (#676). See §14 for details.

---

## 17b. Calibration Coverage Summary

| Category | Total | Exact, measured or calibrated | Published | Estimated | Placeholder |
|----------|-------|------------|-----------|-----------|-------------|
| Worker walk, harvest and deposit | rungs 1a to 1i, 1m | all exact for one worker, in every set-up (§0) | — | — | — |
| Gas constants | §4 | none exact; the deposit lock was never measured and the building outline has the wrong shape | — | — | — |
| Race mechanics | 22 | 2 (MULE lifetime and overhead, due again) | 17 | 3 | — |
| Train times | 67 | 25 | 2 | 6 | 34 |
| Build times | 53 | 37 | — | 15 | 1 |
| Upgrade times | 82 | — | 82 | — | — |
| Unit HP/shields (filled in, not checked: #862) | 68 | 18 | — | — | 50 |
| Unit attributes | 68 | 68 | — | — | — |
| Combat stats | 68 | 10 | — | — | 55+3 |
| Unit speeds | 36 | — | 36 | — | — |
| Building health | 53 | — | 53 | — | — |

---

## 18. Key Calibration Tests

**Workers: exact against SC2, no tolerance** (default suite unless said otherwise)

| Test | What it measures | Run with |
|------|-----------------|----------|
| RecordedWalkReplayTest | Every loop of every recorded walk with a known destination (`profiler/walk-differences-noenemy.txt`) | default suite |
| LiveWorkerCycleTest | Whole cycles of one worker on all 8 patches | default suite |
| LoneWalkTest | One worker from chosen start tiles: corner points, limits of the route rule | default suite |
| OneWorkerEverySetUpTest | One worker on all 8 patches with terrain, with the physics engine, and in the whole game with both | default suite |
| LineClearanceTest | The recorded positions nearest to the limit at which a line passes a corner too close | default suite |
| GameStartTest | The 12 workers of the start | default suite |
| BrakeDecisionTest | Every recorded decision to brake | default suite |
| VelocityBlendTest, RecordedLegReplayTest | Single steps, and legs round P3 and P6 | default suite |
| PathFinderTest | The path finder in Java against the script: every aim and step of all recorded walks | default suite |
| PathLayoutTest | The path finder where no recording is: a patch mined out, ground and geysers known late, made-up bases | default suite |
| ArrivalDecisionTest | Every recorded arrival at a taken dock: stay or leave, and which patch (`profiler/arrival-differences-noenemy.txt`) | default suite |
| SettledRulesTest | Every settled rule in §0 has a test and a recording, no new limits | default suite |

**Everything else**

| Test | What it measures | Run with |
|------|-----------------|----------|
| MiningDurationCalibrationTest | Saturation curves + oracle MAPE sweep | `-Preport` |
| MiningAnimationMeasurementTest | Real SC2 mining animation via API | `-Psc2 -Dtest=MiningAnimationMeasurementTest` |
| GasHarvestCalibrationTest | Gas harvest duration sweep + oracle MAPE | `-Preport` |
| StandaloneEmulatedGameBaselineTest | Full economy MAPE, all fields | `-Preport` |
| DivergenceRegressionTest | Regression thresholds (units/buildings/economy) | `-Preport` |
| SC2TrainTimeCalibrationTest | Unit train times vs oracle replays | default suite, one of two tests `-Preport` |
| SC2BuildTimeCalibrationTest | Building build times vs AI Arena replays | default suite |
| SC2DataAttributeCalibrationTest | Unit attributes vs patch 5.0.16 ground truth | `-Preport` |
| SC2PlaybookCalibrationTest | Playbook economy validation | default suite |
| DualRunCalibrationTest | Tick-by-tick EmulatedGame vs SC2 baseline | default suite, 8 sweeps and traces `-Pdiagnostic` |
| MiningEfficiencyCalibrationTest | Per-race mining factor sweep | `-Pdiagnostic` |
| AutoSpawnCalibrationTest | Larva spawn interval, interceptor build time | `-Pdiagnostic` |
| RateCadenceDiagnosticTest | PlayerStatsEvent cadence + rate MAPE at different windows | `-Pdiagnostic` |
| ExpansionTransferDiagnosticTest | Expansion transfer delay, worker distribution per base | `-Pdiagnostic` |
| ContentionCalibrationDiagnosticTest | Per-phase cycle timing (8w/12w), saturation curve accuracy, acceleration/threshold/reroute/dodge/stagger sweeps, waypoint counts, regression isolation. The reroute sweep has no effect (#856) | `-Pdiagnostic` |
| ApproachDockingSweepTest | Phase duration, stagger, distance scale and gas harvest sweeps | `-Pdiagnostic` |
| GasWorkerCycleDiagnosticTest | Per-phase gas cycle timing: walk, wait, inside, return, deposit | `-Pdiagnostic` |
| CycleVarianceDiagnosticTest | Per-worker cycle σ: EM vs SC2 controlled + oracle replay phase decomposition | `-Pdiagnostic` |
| WalkDistanceInstrumentationTest | Mean walk to the patch at all saturations vs SC2 | `-Pdiagnostic` (profile test), default suite (unit tests) |
| WorkerPhaseInstrumentationTest | Per-phase cycle timing, delivery validation | default suite, one of two tests `-Pdiagnostic` |
| DockRetargetTest | Dock retargeting, queued workers, next trip to the patch last mined | default suite |
| PhysicsConfigLoaderTest, PhysicsConfigConsistencyTest | The configured values reach the simulation | default suite |
| ArmyPositionDualRunTest | Army positions against SC2 recordings | default suite |
| MorphTimeCalibrationTest | Morph times from replays | `-Pdiagnostic` |
| Recorders against real SC2 | Worker order targets, dock arrivals, patch choice, path distances, gas cycle: the list is in `docs/guides/test-catalog.md` | `-Psc2` |

---

## 19. Quarkus Config Properties

Worker physics and economy constants. `application.properties` is what counts, for the app and for plain tests. All values as of 2026-12-25.

**With effect:**

```properties
starcraft.physics.minerals.mining-duration-loops=22.0          # §3
starcraft.physics.steering.approach-animation-loops=24.0       # with mining 46 loops from landing to cargo
starcraft.physics.worker.post-pickup-loops=8.0                 # §3
starcraft.physics.worker.deposit-duration-loops=0              # §3
starcraft.physics.minerals.cargo=5                             # rich-cargo=7
starcraft.physics.worker.speed=3.9375                          # gas entry distance only
starcraft.physics.minerals.obstacle-radius=0.5                 # patches on the NavMesh grid, §13
starcraft.physics.geometry.patch-hw=1.0                        # exact fp 4096
starcraft.physics.geometry.patch-hh=0.5                        # exact fp 2048
starcraft.physics.geometry.nexus-hw=2.5                        # exact fp 10240
starcraft.physics.geometry.nexus-hh=2.5                        # exact fp 10240
starcraft.physics.geometry.nexus-chamfer=1.5                   # exact fp 6144
starcraft.physics.geometry.arrival-outline-radius=0.375        # exact fp 1536
starcraft.physics.geometry.worker-deposit-radius=0.375         # exact fp 1536
starcraft.physics.gas.harvest-duration-loops=31.7              # SC2 shows 32, §4
starcraft.physics.gas.cargo=4
starcraft.physics.gas.entry-speed-fraction=0.6
starcraft.physics.gas.deposit-lock-loops=8.0
starcraft.physics.gas.deposit-congestion-per-worker=0
starcraft.physics.worker.arrival-threshold=0.07                # gas, transfers and open ground only
starcraft.physics.worker.deceleration=4.9                      # gas entry distance only
```

`starcraft.economy.rate-interval-loops` (spending snapshot, §14) is not in `application.properties`; the default 160 is in `EconomyConfigProducer`.

**No effect:** the value is loaded or declared, but nothing in the simulation uses it (#856).

| Property | Value | What decides instead |
|---|---|---|
| `minerals.patch-distance` | 7.0 | nothing (made-up layouts have their own 7.0 and 7.5) |
| `worker.acceleration` | 4.9 | `VelocityBlend.ACCEL`; `PhysicsUnit` has its own 4.9 for army units (since #897) |
| `worker.collision-radius` | 0.75 | Workers do not collide (§15) |
| `worker.min-mineral-workers-before-gas`, `worker.max-transfer-per-expansion` | 4, 4 | Constants in the code, §14 |
| `gas.approach-docking-loops` | 11.5 | nothing |
| `gas.rich-cargo` | 6 | nothing: rich geysers give 4 like the others |
| `gas.building-radius`, `gas.max-workers-per-geyser`, `gas.max-inside` | 1.5, 3, 1 | `GAS_BUILDING_RADIUS_FP`, `GasSlot` |
| `minerals.patch-radius`, `close-patch-distance`, `far-patch-distance`, `close-patch-minerals`, `far-patch-minerals`, `patches-per-base`, `close-patches-per-base`, `max-miners-per-patch` | – | `MineralPatch` |
| `steering.reroute-threshold-loops` | 30 | nothing |
| `geometry.worker-dock-radius` | 0.353 | nothing (tests only, #872) |

(The names have the prefix `starcraft.physics.`; all of them stand in `application.properties`.) Two `@WithDefault` values in `PhysicsConfig` differ from the file: the arrival threshold 0.17 against 0.07 and the approach 23 against 24 (#864). They would only count if the file did not set them.

**Constants in the code, not in the config:**
- `VelocityBlend.CAP`, `ACCEL`, `TURN_AT_ONCE`: 720, 40 and 1536 fp (§2)
- `PathFinder.CLEARANCE_FP`, `RADIUS_FP`: 1024 and 1280 fp (§0, rung 1o)
- `BaseLayout.REACH`: the ground 16 tiles round the town hall. No constant of SC2; no recorded walk differs between 14 and 24
- `WorkerSimulation.CONTENTION_REMAINING_THRESHOLD` (25 loops) and `RECENTLY_MINED_WINDOW` (170 loops): §0 "EM as built"
- `MineralPatch.madeUp`: the patches of TorchesAIE's top start base, where the map gives none (unit tests), #916. `starcraft.physics.minerals.close-patch-distance` and `far-patch-distance` are read by nothing
- `GasSlot.MAX_INSIDE` (1), `GasSlot.ENTRY_LOCK_DURATION` (0): §4, §16
- Left over from older models, no effect on the walk: `ACCEL_STEP_FP`, `DECEL_STEP_FP`, `DT_FP`, `discreteStopDist`, `PATCH_GATHER_RADIUS_FP`, `HARVEST_RANGE_FP`, `WORKER_DOCK_RADIUS`, `DEPOSIT_DISTANCE`, `WAIT_ABSORPTION_THRESHOLD`, `MIN_APPROACH_AFTER_WAIT`, `TILE_CENTER_SNAP`, `WAYPOINT_SPEED_RESET`, `WAYPOINT_SPEED_FACTOR` (#856, #894, #872)
- `NavMeshBuilder.EPSILON` (0.25) — Douglas-Peucker contour simplification epsilon; limits passage narrowing to 0.5 tiles total; see §2b
- `ClearancePathfindingMovement` per-radius meshes — 7 meshes via `polygon.buffer(-clearance)`, one per distinct collision radius (0.375–1.0); #805
- `NavMesh.SpatialIndex` cell size (8 tiles) — O(1) point location via grid-bucketed triangles; #813

---

## 20. SC2 Engine Architecture

### Fixed-Point Arithmetic (20.12)

SC2 uses 32-bit signed fixed-point (fixed32): 1 sign bit, 19 integer bits, 12 fractional bits. Smallest increment: 1/4096 = 0.000244u. All positions, velocities, radii, and angles use this representation. Deterministic — no IEEE 754 rounding mode variance.

**In the emulator:** the walk of a worker uses whole fp from start to end. How SC2 rounds one step is known exactly and written down in §0 "How SC2 takes one step": one normalise that multiplies by the inverse length bit by bit, no angle, no sine table. The speed is the length of the last step, so rounding feeds back into the speed. The earlier explanation (each part of the movement cut towards zero, `toFixed`) came near but was not it.

**Sine and cosine table:** `SC2SinLUT` holds 91 values taken from SC2 (`sc2-sin-cos-exact.csv`). The walk of a worker does not use it.

### Simulation Rate

16 game-ticks per game-second at all speeds. At Faster (1.4x): 22.4 real-time loops/second, dt = 1/22.4s. Editor values (speed, acceleration) are in game-seconds. All unit stats in the SC2 editor are converted into per-tick fixed-point increments at this rate. Per-loop physics at Faster: dv = acceleration / 22.4, dx = v / 22.4. Matches EM's GAME_LOOPS_PER_SECOND = 22.4.

### Paths and obstacles

Measured for mining workers (§0, rungs 1e to 1j): SC2 cuts the free ground into triangles between the corners of the *plain* footprints. It does not grow the obstacles first. A line may pass a corner at more than 0.25 tiles, whatever the worker's radius of 0.375, and a worker going round a corner steers for a point on a triangle edge, 0.3125 tiles from the footprint. Only the end of the walk uses the footprint grown by the radius. Whether other unit sizes use other distances is not known.

### Dual-Radius Collision

*From here to "Unit Movement Archetypes": general descriptions from community sources, not checked against recordings, except where a section is named.*

SC2 units use distinct radii for different collision layers:

- **Pathing Radius (Radius)**: Hard collision for terrain/building clearance. Probe: 0.375.
- **Separation Radius**: Soft outer boundary for the Boids steering layer. Air units use this to clump tightly while moving and spread when idle. Ground units use it for gentle lateral steering before hard physical collision. Mining workers do not use it (§15).
- **Push Priority**: Collision resolution is strictly asymmetric based on unit state:
  - Moving friendly pushes idle friendly out of the way
  - Hold Position / Attacking units act as immovable anchors (high push resistance) — friendlies flow around them
  - Enemy units never cooperatively push — they act as hard obstacles

### Per-Tick Order of Operations

1. **Path re-evaluation**: Check if unit reached its first lookahead waypoint or if dynamic buildings invalidated the local triangle corridor. For workers measured: a point is dropped when it is nearer than the last step was long, and the line is looked at again on every second loop (§0).
2. **Desired velocity + Boids steering**: Compute seek vector toward next waypoint, blend in separation/alignment forces from neighbors within Separation Radius, skip avoidance for friendly units moving in parallel at matching speeds.
3. **Turn rate + acceleration clamping**: Rotate unit's current facing angle toward desired velocity vector, capped by `TurnRate * dt`. Apply Acceleration or Deceleration. Note: many SC2 units (like Marines) have massive acceleration (1000) — reaching top speed in a single tick. Units like Siege Tanks or Mutalisks ramp up and drift. TurnRate is distinct from TurningRadius (stationary turn vs moving turn/banking).
4. **Position integration + hard collision pass**: Advance position by `velocity * dt`, then run iterative circle-circle and circle-wall depenetration so no two hard collision radii or terrain Minkowski edges overlap at tick end.

**EM status:** Facing angle is **decoupled from velocity** for standard ground units (Group A). Workers accelerate directly along the path vector regardless of facing — the 3-loop turn visible in facing data is cosmetic. Facing should still be tracked as a separate state variable for future weapon arc and air unit support. See §22.

### Unit Movement Archetypes

Units share underlying movement archetypes in UnitData.xml:

**Standard ground infantry (instant acceleration):** Marine, Zergling, Zealot, Marauder, Hydralisk. Acceleration ~1000 (top speed in 1 tick), TurnRate ~999.84. Once one unit matches, all in the group match using only XML stats.

**Standard ground vehicles (ramped acceleration):** Siege Tank, Hellion, Immortal, Stalker, Colossus. Lower acceleration/deceleration curves, wider pathing radii (0.625-1.375). Tests deceleration math and clearance-aware A*.

**Standard flying units:** Mutalisk, Viking, Phoenix, Banshee. Ignore terrain CDT meshes entirely, rely on SeparationRadius boids and turn-rate banking.

**Outlier units with special movement:**
- **Workers (SCV, Probe, Drone)**: `UnitData.xml` gives the Probe `Acceleration` 2.5, `LateralAcceleration` 46, `TurningRate` 999.84. The walk is exact without anything special near patches or build sites (§0).
- **Reaper, Colossus**: Cliff-traversal flags (Mover definitions ignoring cliff edges in CDT navmesh while still colliding with buildings).
- **Interceptor, Locust**: Interceptors use leash-based orbital steering around Carrier, Locusts use timed lifespan aggression steering.

### Verification Methodology

**4-stage unit gauntlet** — run each unit type through isolated scenarios. The first scenario that fails identifies which math subsystem is wrong:

1. **Straight-line acceleration/deceleration (open field)**: Tests speed, acceleration, deceleration, and the rounding of a step. If a unit diverges here, the step or the braking rule doesn't match.
2. **180-degree turnaround (open field)**: Tests TurnRate, stationary turn vs moving turn (TurningRadius), angle representation. Units with high turn rates pass; slow-turning units fail here.
3. **Single-corner pathing (past a 2x2 building)**: Tests the clearance, the corner points and when they are let go. If a unit cuts corners differently, one of the three is off.
4. **Pairwise pushing (2 units through a choke)**: Tests SeparationRadius, PushPriority, and parallel-movement boids filtering.

**Automated diff metrics** — when comparing EM log against SC2 replay log, compute per tick:
- **Position error (dx, dy in 1/4096 units)**: Check if error is 0, constant +/-1 (rounding direction mismatch: floor vs round-to-nearest), or growing linearly (speed/trig lookup mismatch).
- **First divergent tick (T_fail)**: The exact frame where error > 0. Looking at what the unit is doing on T_fail - 1 (starting a turn, clearing a building vertex, touching SeparationRadius) immediately isolates the buggy function.
- **Angle error (d_theta)**: Compare facing angles in raw fixed-point units to separate turning bugs from linear speed bugs.

**Single-unit isolation first**: Record a single unit walking round an obstacle, loop by loop. Match it to 1/4096 before testing groups.

### Validation Gates for Walk Geometry Changes

The gates are in §0 "Hard Gates".

### Diagnosing a walk that differs, for any unit

What worked for the Probe, in this order. The first step that fails is the one to work on.

1. **One unit, enemies killed, one launch per walk.** Record (loop, x, y). Turn positions into whole fp: `round(x * 4096)`. They come out whole.
2. **Steps, not totals.** Put SC2's position and velocity into the emulator, let it take one step, compare. An error of 1 fp is rounding, a larger one is aim, speed or braking. Do not carry on with the emulator's own position: one early error then spoils all later loops.
3. **Speed.** The length of the step tells whether SC2 sped up, held or braked on that loop. For a new unit read off acceleration and top speed on a straight, level walk first.
4. **Aim.** From the step and the old velocity work out which points the unit can be steering for. One loop allows many points, a run of loops only one.
5. **When it changes its mind.** Collect all recorded switches, with those that were *not* taken just before. The rule must split them without exception.
6. **Then write the rule, with a test that compares every loop.** No tolerance: 1 fp is a finding.

Dead ends of this method: fitting a constant to a loop count, comparing walk distances, and formulas for the stopping distance.

---

## 21. Per-Unit Trace Comparisons

Methodology: isolate 1 unit, record per-loop SC2 traces, generate matching EM traces, compare side by side until every loop matches. Only then add more units.

### Probe — Mineral Mining (TorchesAIE)

**Done.** One probe is at SC2's exact position on every loop, on all 8 patches: 3573 of 3573 loops of `debug-create-1w-p0..p7` (`LiveWorkerCycleTest`). Cycle lengths: §14. Example, P0: 25 loops out, 54 standing, 26 home, 105 together.

- The probe is never moved to a dock point. It takes its full last step and stops inside the outline, on P0 87 fp inside.
- `profiler/mineral-1w-facing-run1.json` has one probe with its facing angle, 1100 loops (§22).

### Other units

None compared loop by loop yet. Method: §20 "Diagnosing a walk that differs, for any unit".

---

## 22. Facing Angle — Decoupled from Velocity

**Source:** `profiler/mineral-1w-facing-run1.json` — 1 Probe, all others debug-killed, TorchesAIE, 1100 per-loop observations with facing.

### Key Finding

SC2 ground units have **two independent systems**: the velocity vector (controls position) and the facing angle (controls visual orientation and weapon arcs). For standard ground units including workers, velocity ignores facing — the probe accelerates directly along the path vector from loop 1 regardless of its facing angle.

**Empirical evidence:** At the deposit-to-walk transition, the probe's facing rotates from 140.2° to 320.2° (180°) over 3 loops. But the actual movement direction (computed from position deltas) is toward the target from the first loop. The exact walk needs no facing at all (§0).

### TurnRate

| Property | Value | Source |
|----------|-------|--------|
| TurnRate | 999.84°/game-second | Empirical — first turn step = 62.5°/loop × 16 loops/game-s = 1000°/s |
| Usual largest step | 62.47° per loop, near 999.84 / 16 = 62.49. Not a hard cap: 64.5° and 65.3° occur too | `one-worker-p0-*-a` and `-p6-*-a` in `noenemy/`, counted by hand, no test |
| 180° turn | 3 loops | Observed — consistent across all 8 cycles |

**Per-loop turn pattern (all 8 cycles identical):**

| Step | Facing delta | Speed | Notes |
|------|-------------|-------|-------|
| 1 | 62.5° (Turn A) / 65.1° (Turn B) | 0.0095 | First step — full TurnRate cap |
| 2 | 57.4° | 0.0192 | Below TurnRate — target angle updating as probe moves |
| 3 | 57.6° | 0.0289 | Arrives at target facing |
| 4+ | 0° | increasing | Facing stable, acceleration continues |

Steps 2-3 are below the TurnRate cap (62.5°) because the target angle (atan2 toward destination) shifts slightly as the probe's position changes during the turn.

### Group A: Facing-Decoupled Units (velocity ignores facing)

All workers (Probe, SCV, Drone), standard ground infantry and casters, hover/strafe ground units. These accelerate directly along the path vector regardless of facing. The EM does not need to model facing for position accuracy.

### Group B: Facing-Coupled Units (velocity depends on facing)

Banking air units (Mutalisk, Phoenix, Viking, Banshee, Carrier, etc.) — air movers have TurnRate and TurningRadius/banking physics that constrain velocity direction. Wheeled/tracked vehicles (Hellion, Cyclone, Siege Tank) — penalize sharp direction changes. These require facing-coupled movement when emulated.

### EM Implementation

**Not implemented:** `SimulatedWorker` has no facing. When it is needed, track it as a separate state variable: `facing += clamp(targetAngle - facing, -turnRatePerLoop, +turnRatePerLoop)` per loop. Do NOT couple it to velocity or position — facing is cosmetic for Group A units. Required later for weapon arc checks (units cannot fire until facing is within weapon's Arc tolerance).

### Stopping at the nexus and at the patch

The same rule for both: the worker brakes when it would otherwise stop beyond the outline, and the walk ends on the first loop inside (§0, rungs 1a, 1g). What looks like a sudden stop at the patch is the walk ending while the worker still moves.

---

## 23. Investigation Methodology

Patterns that have saved weeks and patterns that have wasted them, distilled from #826, #831, #843, and earlier physics debugging sessions.

### Triage: where to start

| Symptom | First check | Common trap |
|---------|------------|-------------|
| Mineral delivery divergence between EM instances | §1b determinism — `IdentityHashMap`, `HashMap` with identity keys, non-deterministic collection iteration | Assuming "same code = same output" without checking collection ordering |
| Economy gap at specific saturation | §0 "Walk Distance Accuracy" — which w/p? A trip to the patch last mined, or a retargeted one? Record order targets | Calibrating aggregate statistics before understanding single-worker behavior |
| Per-tick delivery mismatch vs SC2 | §14 tick-boundary quantization, §21 per-loop trace | Tweaking constants instead of tracing the actual per-loop position sequence |
| One worker's walk differs | §0: `RecordedWalkReplayTest`, then §20 "Diagnosing a walk that differs" | Changing geometry (radii, distances) or constants before looking at single steps |
| Right in the walk tests, wrong in the game | §0 "In which set-ups the walk is exact": terrain and physics engine; run `OneWorkerEverySetUpTest` | Looking for the fault in the walk rules |
| Walk distance wrong at high saturation only | §15b auto-mining patch selection — reroute rate and mechanism | Adding steering/collision forces (removed in #826 — SC2 workers don't collide) |

### Rule 1: Isolate to minimum data first

**Always start from 1 worker, 1 obstacle, per-loop trace. Never calibrate from aggregate statistics.**

Shape-function calibration from 36-worker aggregate data wasted weeks (#826). A single-worker-plus-obstacle per-loop trace revealed the fundamental model gap (zero worker-worker collision) in minutes. The pattern:

1. 1 worker, 0 obstacles → verify basic cycle
2. 1 worker, 1 obstacle → verify routing
3. 2 workers → verify interaction (or lack thereof)
4. Full saturation → verify aggregate matches

Each step MUST pass before proceeding. If step 1 fails, steps 2-4 are meaningless.

### Rule 2: Incremental feature isolation for non-determinism

When the EM produces different results between runs, isolate which FEATURE triggers the divergence by testing progressively more complex scenarios (#843 methodology):

1. Base economy (12 workers, no actions) → deterministic?
2. + Continuous training → deterministic?
3. + Chrono Boost → deterministic?
4. + Single building → deterministic?
5. + Multiple buildings → deterministic?
6. + Expansion → deterministic?

The first scenario that fails identifies the trigger. Then disable individual subsystems within that scenario (e.g., pathfinder on/off) to pinpoint the root cause.

### Rule 3: Check collection ordering before anything else

**Non-determinism between JVM object lifetimes is almost always collection ordering.**

| Collection type | Safe for iteration? | Why |
|----------------|--------------------|----|
| `ArrayList` | Yes | Insertion order |
| `LinkedHashMap` | Yes | Insertion order |
| `LinkedHashSet` | Yes | Insertion order |
| `HashMap` with `String`/`Integer` keys | Yes | Hash codes are deterministic |
| `HashMap` with object keys (no `hashCode()` override) | **NO** | Uses `System.identityHashCode()` — varies between allocations |
| `IdentityHashMap` | **NO** | Always identity-hash-ordered |
| `HashSet` with object elements (no `hashCode()` override) | **NO** | Same as HashMap with object keys |
| `TreeMap` / `TreeSet` | Yes | Comparator order |
| `EnumSet` / `EnumMap` | Yes | Ordinal order |

When debugging non-determinism: search for `IdentityHashMap`, `HashMap<SomeClass`, and `HashSet<SomeClass` where `SomeClass` doesn't override `hashCode()`. Check `.values()`, `.keySet()`, `.entrySet()` iteration and any stream operations on them.

### Rule 4: Three-run pattern analysis

When testing determinism, always run THREE instances, not two:

| Pattern | Meaning |
|---------|---------|
| run1 unique, run2==run3 | First run changes state that persists (static leak) |
| run2 unique, run1==run3 | Alternating — probably JIT compilation or cache warming |
| All three different | True non-determinism (identity hash codes, timing) |
| Inconsistent across test executions | Collection ordering — identity hash codes change with each JVM object allocation sequence |

The inconsistent pattern across test executions was the key clue for #843 — it ruled out static leaks (which would be consistent) and pointed toward identity-hash-dependent ordering (which varies with allocation history).

### Rule 5: JIT is rarely the answer

Before blaming the JIT compiler: Java 17+ uses strict floating-point by default (JEP 306). Test with `-Xint` (interpreter only). If the problem persists in interpreter mode, the JIT is not the cause. #843 was confirmed NOT JIT-related via `-Xint`.

### Anti-patterns

| Anti-pattern | Sessions wasted | Better approach |
|-------------|----------------|----------------|
| Calibrating shape functions from aggregate walk data | 3+ weeks (#826) | Single-worker per-loop trace |
| Adding compensation constants to match totals | Multiple sessions | Fix root cause physics |
| Assuming formulas can replace per-loop simulation | 1 week | Simulate per-loop, compare per-loop |
| Investigating at full complexity (46+ probes, 2 bases) | Multiple sessions (#843) | Start with 1 worker, escalate |
| Searching for mutable statics when the pattern is inconsistent | Hours (#843) | Check collection ordering first |
