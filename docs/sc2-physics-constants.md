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

#### Corner points: what the path finder rests on

*Readings of SC2's own steps. The rule made from them is "One path finder in place of the small rules" below. Until 2026-12-28 the game code had ten small rules instead; their text, with these readings in it, is in `docs/benchmarks/sc2-physics-history.md`, "The ten small rules for going round corners".*

**The corner points lie on the edges of SC2's walking mesh** (`PathFinder`). SC2 cuts the free ground into triangles between the corners of all footprints. A worker going round a corner steers for a point on the mesh edge that leaves this corner. Measured from all walks that start with such a turn (every point that explains each step to the fp):

| Corner (top base, tiles) | Point, fp from the corner | The mesh edge goes to | Walks used |
|---|---|---|---|
| P0 lower right (126, 165) | (1280, 0), the only one possible | P5 lower left (128, 165) | 119 to P3 |
| P0 upper right (126, 166) | (1280, 0), the only one | P5 upper left (128, 166) | 16 to P3 |
| P2 lower left (130, 161) | (0, -1280), the only one | P1 upper left (130, 160) | 15 to P6 |
| P4 upper left (129, 165) | (-1280, 0), the only one | P5 lower left (128, 165) | 14 to P5 |
| P7 upper left (130, 164) | (-1280, 0), the only one | P4 lower left (129, 164) | 8 to P4, bottom base |
| Nexus right side, upper end (127, 160.5) | (1280, -210), one of 35 possible on each base; y from -204 to -214 fits | P1 upper left (130, 160) | 6 to P0 and P3 |
| Nexus top side, right end (125.5, 162) | (210, 1263) fits, not the only one | P0 lower right? (126, 165) | 1, `nexus-obstacle-routing` |
- **How the point is rounded (2026-12-26, #916).** SC2 takes the direction from the left to the right end of the edge, as the worker crosses it, in 4096ths, times 1280, and rounds *down on the map's axes*. The left point is the left corner plus that, the right point the right corner minus that. So the same corner on the same edge gives places 1 fp apart, depending on the side it is passed on and on the base:

  | Corner, edge, real map | Corner on the left | Corner on the right |
  |---|---|---|
  | P2 lower left to the nexus, top base | (-1263, -211) | (-1263, -210), 345 of 345 loops |
  | the same, bottom base | (-1263, 210), 292 of 292 | (-1263, 211) |
  | P5 lower left to the nexus, bottom base | (-820, 983), 211 of 211 | (-819, 984), 232 of 232 |
  | P2 upper left to P4, top base | (-573, 1145) | (-572, 1146), 143 of 143 |
  | P0 lower right to the nexus | (-211, -1280) on the top base, 729 of 729 | (-210, 1280) on the bottom base, 741 of 741 |

  After rounding, the point is pushed out until it is 1280 fp from the footprint: *the same push that keeps a worker 1024 fp away* (`ClearancePush`), only farther. The two kinds of edge need no code of their own (2026-12-26: no loop of 8978 walks changes). Only the slanted sides of a nexus do; nothing is recorded there. Lengths compared with 1024 fp are SC2's whole-number lengths.
- The footprint shapes are in SC2's data (`FootprintData.xml`, `Shape/Offsets`, SC2GameData): patch 2 x 1, nexus the octagon (+-1, +-2.5), (+-2.5, +-1). A free geyser has 16 corners, (±0.5, ±1), (±0.75, ±1.25), (±1.25, ±0.75), (±1, ±0.5): a square of 2 x 2 tiles with a slanted ear on each corner. With a building on it, it is an octagon (+-0.75, +-1.5), (+-1.5, +-0.75). **The data comes in layers, and a later one replaces an earlier one** (`liberty`, `swarm`, `void`, `voidmulti`): the plain square, given here until 2026-12-26, is the one of `liberty.xml`; `void.xml` replaces it. Always read all layers. Patch and nexus are not replaced.
- *What the references say (read again 2026-12-23).* Blizzard's talk (GDC 2011), as summed up in gamedev.stackexchange 191954: A* and a funnel on a constrained Delaunay triangulation, and a unit stores only the next two steps of its path. The clone `liyihai-official/cis5603` (`sc2_pathing/sim/navmesh.py`) shortens every triangle edge along itself by the radius: right at every patch, but (1263, -210) at the nexus where SC2 has (1280, -210). It also turns 1:1 cliff steps into 45 degree edges; SC2 does too (chunk T). The rule in jdxdev "RTS Pathfinding 3" (corner moved at right angles to the average of its two neighbouring edges) is wrong: (1276, -106) at P0 where only (1280, 0) fits.
- The problem written out for others, with raw positions: `docs/sc2-mesh-question.md`.
- A straight line is walkable when it passes every footprint at more than 0.25 tiles (1024 fp), measured square to the line. When a worker chooses its route, the line counts up to the target's *centre*, also inside the target's footprint: 555 of 556 different recorded starts (rung 1i; measured to the edge, 8 are wrong). A line that ends at the target's footprint exactly 1024 from another is blocked (rung 1h). The exact limit (2026-12-24, rung 1j): SC2 takes the direction as a unit vector in 1/4096, multiplies it by the clearance rounding down, shifts the line sideways by that and asks on which side the corner is. That gives a limit near 1023.8 fp on the way to P6 and 1024.5 on the way home, and it fits all 441 different positions round P1, P3 and P4 where a worker kept its point or let go. The exact distance does not fit, nor do 2688 forms of the cross product in 20.12.
- **It drops the point when it is nearer than the worker's last step was long** (2026-12-23). 846 different switches on record, at speeds from 276 to 720 fp per loop, none against it. These are the groups in which the worker's steps show the switch itself. In the other 531 the point was given up earlier for another reason (the line is clear, or a mesh point comes next) or merely lay in line with the real aim. Two of those pass a point nearer than their step while seeming to head for it, both in `production-ramp-36w` with the opponent alive: at loop 3874 the steps rule the point out as the aim, at loop 5321 they also fit aims far beyond it. The closest calls: kept at 0.035 fp more than the step, dropped at 0.96 fp less. The earlier fixed 395 was the speed with which most workers come home round P0. A worker with 513 to 595 drops it at up to 570.

#### One path finder in place of the small rules

**Rung 1o, #916, found 2026-12-25, in the game code since 2026-12-28.** It stands twice: in Java (`BaseLayout` with the footprints and the ground, `GroundTriangles`, `PathFinder`, `SimulatedWorker.displacement`) and as a script, `profiler/path-finder.py`, in which ideas are tried first. `PathFinderTest` compares every aim and every step of both on all recorded walks, those sent on to another patch too; a change goes into both in one commit. It needs none of the ten small rules the game code had before. It is the way games usually do it: a mesh, a funnel, smoothing by line of sight, and following the points.

*State:* the levels and the open faults stand in one table, written by a script: `docs/sc2-worker-ladder.md`, "Where we are". No other place gives today's score. Recordings with a live opponent are not read since 2026-12-28 ("Only recordings without an opponent" in the log). Counts with a date, here, in the log and in "What does not work", are those of their day: up to 8978 walks before 2026-12-28, 5679 of them with an opponent, 3299 on that day, 9280 with the new files. This part says how the rule stands now; the log after it says how each part was found, with the dead ends.

*The path*, one way for every search, out and home:

1. Triangles between the corners of all footprints and of the ground's edge (constrained Delaunay). The edge comes from the pathing grid SC2 gave us, in whole tiles (since 2026-12-26; before, a coarse frame drawn by hand). **Every inner corner of that edge is cut at 45 degrees, one tile along each wall** (since 2026-12-28, chunk T), so a staircase of single tiles becomes one slanted line through its outer corners. The target can be walked through. **Its corners on the side of a patch made earlier are left out, and a triangle whose middle lies exactly on its side is shut** (since 2026-12-28, chunk F). **Where four or more corners lie on one circle, the one that came into the mesh last is cut off by itself** (since 2026-12-28, chunk I): footprints in the order SC2 made them, corners in the order of its `FootprintData.xml`, then the ground's edge.
2. A\* through the triangles, pulled tight (funnel). It goes from edge to edge by the nearest point of the next (shortened) edge, adds the straight distance to the target, and a triangle is done when the first way to it comes up in the search, as in any A\* (since 2026-12-28; before, it was done as soon as a neighbour had seen it). Every edge is shortened by 1280 fp at a footprint's corner, the target's too. So the place where the target is entered can be a point of the path. It is a point like any other (since 2026-12-28, rows 28 and 29 in the small table; before, the worker steered for the centre instead, and the point was kept out of step 4). Only the points of the finished path are pushed off the footprints in the way, to 1280 fp (since 2026-12-26, chunk D2 below; before, the ends of the edges were pushed first and the path pulled tight round them).
3. Points nearer than 1024 fp to the worker are left out, and so is every point nearer than 1024 fp to the one before it (the second half since 2026-12-27, chunk O). Not the point the worker is on its way to, unless it is the last one (chunk A). "The last point" is the last one after this step.
4. A point goes when its neighbours see each other (the clear line of rung 1e). The line must pass the target's own corners at 1024 fp too (since 2026-12-26, chunk F2), except when the point in question is the place of entry, which lies at such a corner. From the worker on (since 2026-12-27, chunk P).

*Walking*, on each loop (in this order since 2026-12-27, chunk N; before, arrival came last):

1. The point is nearer than the last step was long: the worker is there. Take the next point, also when the target is in sight already.
2. If not, it is on its way to the last point of the path as it was before smoothing, and the target is in sight: go there.
3. The line to what it steers for now is blocked: search again. If the new path only leaves this point out, stay on the old one (since 2026-12-27, chunk D3).
4. The last point, not just taken, is nearer than 1024 fp: search again.

In short: only the *last* point is let go of early; every other one is kept until the worker arrives.

*The step.* Blend, speed and braking as settled above; "near" (no turning, within 1536 fp) is asked before "slow" (below 64 fp per loop). Then the worker is pushed off every footprint in its way, one side after the other (chunk G2b, "Nobody comes nearer" below). A step may not be longer than the top step of 720 fp:

- No push, but longer than 720, which rounding alone can do: always cut back to 720, never halved (since 2026-12-27, chunk L).
- Made longer by the push: SC2 halves it or cuts it back to 720 in the same way, and pushes once more (chunks G2a and G2c; when it does which is open, the script always halves).
- The next step starts from a speed of 720 at most, also when the push made the last one longer (up to 727; since 2026-12-27, chunk G2c).

| Small rule | Why it appears |
|---|---|
| First point first on the way out, the cheapest on the way home | Funnel and smoothing; there is no difference between out and home |
| Diagonal points | Funnel. The point lies on an edge inside the target |
| Letting go within 1024 fp, way out only | Only the *last* point is let go there. On the way home from P3 the entry into the nexus follows, so it is not the last |
| One more point round the corner, only one | The three points at the nexus corner lie within 1024 fp of each other, so the first counts as the last and is let go of early. The new search leaves out points within 1024 fp; the third is 1010 fp away |
| No second point when its edge ends at the target | Smoothing |
| Looking again while walking | A blocked leg is searched again |
| A point within 395 fp skipped from rest | Points within 1024 fp are left out |

**Settled: do not work these out again.** Every line of the next table is a rule of the script, with the walks that are lost without it. A session that doubts one runs `compare-walks.py <part>=0` first (15 seconds) and needs a clean recording that speaks against it, not an argument.

**What holds them: `profiler/compare-walks.py --check`, run in the Maven build by `PathFinderScriptTest`.** It fails when

- a walk is wrong that is not in `profiler/path-finder-open.txt`, a listed one gets worse, or its fault has another name
- recordings are missing; those of `noenemy/` it reads are listed in `profiler/path-finder-recordings.txt`
- a finding in `profiler/path-finder-facts.py` does not hold: the order in which SC2 made the footprints (from the unit numbers), the cuts of the mesh with the open and shut sides, SC2 going the same way from the same place, and where it changes from one way round to the other
- the progress table in the ladder is not the one of today

`compare-walks.py --parts` switches off every rule in turn and fails when no walk needs it. All of this was tried on 2026-12-28 by breaking it: each rule switched off, each finding made wrong. **A new finding becomes a check in `path-finder-facts.py` in the same commit;** one that stands only in this document is worked out again some day. Failed ideas are code in `path-finder-ideas.py`, run by `compare-walks.py --ideas`; "What does not work" says why each was tried.

*Not settled, each on one or two walks:* P0's corner (126, 166), left out by the rule, one walk against it; the ground's edge after P3 and clockwise, one place on each base; the cut between P1 and the lower geyser, one walk each way.

| Part switched off or changed (2026-12-28; `compare-walks.py --parts`) | Exact walks lost, of 10006 | Wrong loops, against 1083 with the rule |
|---|---|---|
| Take the next point on arrival: never (`arrive=0`) | 1424 | +20259 |
| No smoothing (`smooth=none`) | 2640 | +24324 |
| Entry into the nexus is no point (`entry=0`) | 618, 2 won | +3317 |
| Points rounded away from the corner, not on the map's axes (`rounding=away`) | 210 | +314 |
| Points pushed off before the path is pulled tight (`late=0`) | 214, 5 won | +1485 |
| 1024 fp for near points: 1000 or 1060 | 57 or 85 | +92 or +109 |
| Points near the one before stay (`chain=0`) | 219 | +1868 |
| A step longer than 720 fp by rounding stays (`cut=0`) | 43 | +97 |
| Never search again when the line is blocked (`research=0`) | 63 | +1601 |
| Search again even if only this point is left out (`stay=0`) | 40 | +277 |
| The target's corners on an earlier patch stay in the mesh (`made=0`) | 155, 16 won | +2188 |
| A triangle with its middle on the target's side stays open (`middle=0`) | 138, 3 won | +2228 |
| Corners on one circle cut from upper left to lower right on the map (`order=0`) | 104, 21 won | +944 |
| Push off the whole footprint at once (`sides=0`) | 27 | +29 |
| The point the worker is on its way to is left out when near (`keep=0`) | 9 | +10 |
| Never halve a step (`half=0`) | 25 | +72 |
| The target's own corners do not count (`own=0`) | 2 | -12 |
| The inner corners of the ground's edge are not cut (`slant=0`) | 1, 1 won | +158 |
| The next step may start from more than 720 fp (`cap=0`) | 0 | +15 |
| Smoothing from the end backwards (`smooth=back`) | 57 | +1657 |

*What limits it.*

- No walk is needed from P3 to P0, nor from P6 to P1 (`rest`) or P2 (`sent`): the worker already stands inside the outline of the second patch. At P6 that depends on the side it stands on.
- *Thin.* The rule was worked out on recordings from one map.
- *Where four or more corners lie on one circle*, five places on both bases show SC2's cuts. That the ground's edge comes after P3 and runs clockwise rests on two of them.
- *Still open:* (`corner-s2-a` 46 and `like-for-like-24w-run6` to P7 are exact since 2026-12-26, `like-for-like-24w-run6` to P1 since 2026-12-27.) `corner-s1-a` 2 loops instead of 46, both past P4 (22 before chunk T: the cliffs were the cause after all); it is fault P. `p2p-rest-p5-p6-top` 141 is exact since 2026-12-28.
- *What failed:* the table "What does not work" below.

#### What does not work: every failed idea for the path finder

**Read this before trying an idea, and name the row it is closest to.** It is the only list of failed ideas for rungs 1o and 1p; the log below points here by number. **The ideas are code: `profiler/path-finder-ideas.py`.** `compare-walks.py --ideas` (a minute) runs each on the script of today and writes `profiler/path-finder-ideas.txt`; today's won and lost stand there, the numbers below are those of the day an idea was tried. An idea that has become right shows itself there: six did. The gate fails when the ideas were counted with another state of the script, and when a row here has neither code nor a reason why it has none. An idea comes in here with its numbers, and there with its code, in the same commit in which it fails. Trying one again needs a reason why the result can be different now, and the new result goes into the same row.

**Every number here from before 2026-12-28, and those of that day unless they say otherwise, count walks with a live opponent, which are no evidence.** An idea that lost very many walks is most likely still wrong; one that lost a few may have been thrown out by them. Those rows were tried again without an opponent on 2026-12-28 (chunk U): row 3 was half right, rows 5, 7, 11, 12, 18, 25 and 29 stay wrong.

Won and lost are exact walks, on the day of the test. "P7's pocket" is the inner corner where a patch stands against its neighbour: P7's left side under P4, P4's left side under P5, P0's right side under P3, P3's lower side beside P0.

*Which side of the target SC2 goes in by* (chunk F, P0 to P3)

| No. | Idea | Result | Tried |
|---|---|---|---|
| 1 | A side that stands against another footprint is shut | SC2 uses such sides at P6, and at P4 from P3 (55 walks). Shut one target at a time, won / lost: P4's left side 0 / 289, P6 0 / 582, P3 15 / 35. With every side shut that touches a neighbour: P0 0 / 19, P4 0 / 398, P5 0 / 255, P3 4 / 647, P6 28 / 602. One side at a time on 2026-12-28: P7's left 60 / 1, P4's left 15 / 91 (the 15 are all of chunk K), P0's right 0 / 1, P5's lower 0 / 255, P5's right 0 / 0 (but see chunk F: SC2 does not use it). The same without an opponent: P7's left 14 / 0, P4's left 0 / 10, P0's right 0 / 1, P5's lower 0 / 72, P5's right 0 / 0. So it stays wrong | **5 times**: D, "choice of side", F2, 2026-12-27, 2026-12-28 |
| 2 | All of them but P6's, or P7's alone | 129 / 62, and 59 / 0 (119 / 0 together with the cut between P2 and P7). A special case, so not allowed, however good the numbers | D, F2, 2026-12-27 |
| 3 | A corner of the target that lies on the side of a patch made earlier is left out, and every triangle across the target's side is shut | The first half is right (table below). The second half, for every such triangle, loses 606 walks at P6 (44 / 606). Corners left out of every footprint, not only the target: 62 / 944 | 2026-12-27, U |
| 4 | A fixed extra cost for a pocket | P4 takes the side from 1594 fp on, P7 not even at 2545. At P6 the limit is another for each start | "choice of side", F3 |
| 5 | The target patch as one open area, as the nexus is | 4 / 43. Without an opponent 0 / 42, 38 of them to P3. None of the 467 walks to P6 changes, so the error of G1 does not lie inside the target | **Twice**: I, U |

*Another measure of length* (chunks F, G1, P0 to P3)

| No. | Idea | Result | Tried |
|---|---|---|---|
| 6 | Another way of measuring in A\*: funnel, path pulled tight, middles of edges, centres of triangles, nearest points, number of triangles, Demyen's lower bound; to the centre or to the side; the first or the best way to a triangle | None makes SC2's side of P7 the shorter one. 70 to 145 of 370 sampled walks wrong; the measures that depend on triangles lose 153 to 482. Best: centres by the middles of the edges, 104 / 65. Without an opponent (2026-12-28), 37 forms on 595 walks where SC2 chooses a side, won / lost: middles of the edges 51 / 47, where the straight line to the target crosses the edge 32 / 10 and 3 / 20 on a third of all others, from the target back 33 / 22 and 2 / 25; distance as the longer axis plus a part of the shorter 1 / 4. None meets the four tipping points. On the mesh cut as SC2 does (chunk I), 30 forms: where the line to the target meets the edge 28 / 10, on all walks 28 / 21; no other is worth it. With chunk K, about 550 forms on 212 places in four families (log, "Chunk K"): none changes over at 0 in every family | **9 times**: "choice of side" b, d and g, F2, F3, G1, K |
| 7 | The way so far measured as the tight path up to the edge | 20 / 6 (P0 to P3 and to P6). Without an opponent and on the mesh of chunk I 15 / 236; together with row 5 15 / 272. So it is a dead end after all | **Twice**: F2, U |
| 8 | More weight on the straight distance to the target (1.5, 2, 4 times), or that distance alone | 5 to 15 won, 17 to 64 lost of every third walk. *Less* weight, since the search ends in one triangle: 0.75 times 29 / 7, 0.5 times 42 / 16, none at all 54 / 27; see row 45 | **Twice**: "choice of side", S |
| 9 | Searching from the target to the worker | 181 of 464 wrong, 138 without it. On the mesh of today by nearest points it does not even part SC2's choices to P6 on either base | **Twice**: F3, K |
| 10 | The outer frame of the mesh moved in seven ways | Changes no walk. Cutting the inner corners of the real edge is something else and right (chunk T) | "choice of side" |

*Where the mesh is cut when four or more corners lie on one circle* (chunk I)

| No. | Idea | Result | Tried |
|---|---|---|---|
| 11 | One diagonal for both bases, mirrored: upper left to lower right | 4 / 20; on the bottom base again 9 / 29. 25 of the 29 by another way, 4 to P4 by a point, so it is really wrong inside P4. Without an opponent 8 / 28, and 72 / 29 after the first cause of chunk F; the rule is the order of building (chunk I) | **Twice**: I, 2026-12-27 |
| 12 | The same, lower left to upper right | 12 / 11, 5 of them whole walks to P4. Without an opponent 18 / 17, 16 of the lost ones on the top base | I |
| 13 | The order in which SC2 made the patches, alone | Right, together with the geysers and the order of the corners (table below). It cannot shut P7's side: there is only one Delaunay triangulation round it | I, I again |
| 14 | Turning the cut between P2 and P7 alone | No walk to P7 changes as long as the script goes in by the left side | **4 times**: D, "choice of side" g, I, 2026-12-27 |
| 15 | Turning any other cut, for the ways to P6 | 673 variants; on the top base never fewer than 26 of the walks go the wrong way | G1 |
| 16 | Reading a cut off from walks won and lost | A cut changes the way the search takes as well as the points, so this gave a wrong result at P2 and P7. Read it off from points that exist with one cut only | I, 2026-12-27 |

*Which points are left out, and when one is let go of* (chunks A, D2, D3, F2, N, O, P)

| No. | Idea | Result | Tried |
|---|---|---|---|
| 17 | A near point is left out only if it is the last | 80 to 429 lost, four variants | A |
| 18 | Never search again; only when the line *becomes* blocked; only when it crosses a footprint; only when no point is left | Each wins 13 and loses 20 to 24. Without an opponent: never again 0 / 63, only when no point is left 0 / 49 | **Twice**: A and D2, U |
| 19 | Take the new path only when it puts a point in between, or when its first point is in sight | 84 and 85 lost | D2 |
| 20 | Only points the worker steers for count as the last one | 302 lost, 242 of them on the way home | D2 |
| 21 | Let go once the path pulled afresh from the worker is straight | It is still bent on the loops on which SC2 lets go as well | before A |
| 22 | Let go when the line to the *nearest point* of the target is clear | Right at P0, wrong at P6 | before A |
| 23 | The target's own corners count while walking too | 761 lost | F2 |
| 24 | The line must cross every shortened edge of the mesh | 923 lost | F2 |
| 25 | Smoothing before the near points are left out | Wins the first step of `corner-s2-a`, loses the start home from P2 in `like-for-like-16w-run2`. Without an opponent 0 / 161 (points too near each other left out after smoothing) | **Twice**: before A, U |
| 26 | A footprint the worker already stands close to does not block the line | To the target: SC2 keeps its point on more than 2000 such loops. To the next point: it keeps P2's point at 1024 to 1095 fp with everything in sight. "Only when the line comes nearer than the worker is" changes no walk | **Twice**: rung 1e, P |
| 27 | The triangle the worker is in decides | Some let go on entering it, others one loop later | P |
| 29 | On arrival go for the target at once when it is in sight | 4 lost, P7 to P0. Without an opponent 0 / 2, P7 to P0, `sustained-order-16w` 4262 and `like-for-like-24w` 4553; 12 wrong loops fewer, all in fault P | **Twice**: N, 2026-12-28 |

*The step* (chunks G2a, G2c, L)

| No. | Idea | Result | Tried |
|---|---|---|---|
| 30 | Speed may grow to 760, every such step is cut back to 720 | 1 / 1608 | L |
| 31 | A step made too long by a push is always cut back, never halved | 4 / 15 | G2c |
| 32 | Halve the speed before the step; work back from the push to the step's end; cut again until it is short enough | 3 of 57 right; 200 to 500 places fit each loop; SC2 stops after one cut | G2c |
| 33 | One number that decides between cut and halved | 56 measures, none without an exception. One splits all 77 loops (how near the footprint the unpushed step passes), but its limit can be anywhere from 1003 to 1014 fp | **Twice**: G2c, from Q |
| 34 | `normalise` with the edge the other way round, for 210 or 211 at P2 | The same value | before A |
| 35 | The triangle the worker starts in decides which way round the patch it leaves | Of four tipping points (P0 to P3, P1 to P6, both bases) one lies on an edge of the mesh, three inside a triangle | recorded again |
| 36 | The search goes to another point of the target than its centre | P3 and P6, both bases, 44 points of the footprint each: the centre is best three times. Only for P6 on the top base a point 0.25 tiles to the right is better (23 / 2), on the bottom base the same point is worse (5 / 7). On the mesh of today, only for the length: a point about 0.25 tiles to the right leaves 3 of 115 choices wrong on the top base and 3 of 97 on the bottom one, but not the same point on both. Each patch would need its own, and at P6 two numbers meet two conditions: a fit, not taken. What was right in it: the triangle right of the centre is the goal, "One triangle holds the target" in the log | **Twice**: G1, K |
| 37 | The point of each edge that gives the shortest way from the last point over it to the target | On all 9280 clean walks 15 / 27. Measured to where the straight line meets the edge (row 6), it is 28 / 21 on all of them: the 28 / 10 were on a part | G1 on the new mesh |
| 38 | The two corners of P6 in the gap between P1 and P2 stay in the mesh, or one of them | Both: 14 / 17. One: the gap is shut, 42 / 612. The cut in the gap the other way: see chunk I | G1 on the new mesh |
| 39 | Smoothing takes out only points the worker itself sees past, never a later one | 0 / 48: P5 to P7 20, P6 to P3 15, others 13 | P |
| 40 | Fault P by one distance from P4: let go within about 1226 fp when the line to the next point passes P4 by 795 fp or more | Fits all 24 let go loops at P4, but 265 loops of the same kind keep the point: P2 137, P0 73, P7 24, P4 19, P5 6, P6 6 | P |
| 41 | A corner point is pushed off the whole patch, one side after the other, as a worker is | 1 / 7. All 7 lost go past P7's corner on the bottom base (upper left on the map), where it gives 906 and SC2 has 905 | the 1 fp walks |
| 42 | The same, starting with the left side | 1 / 0, since 2026-12-28 7 / 0 (six more walks past the same corner, P2's on the bottom base, that went the wrong way before), and still not taken: it fits four corners with four orders to choose from, and workers are pushed off the top before the left at that very corner (25 loops). A second order for points would describe the four places, not the mechanism | the 1 fp walks |
| 43 | The way is measured over edges shortened by another clearance than the 1280 fp of the points (a Probe has more than one radius) | 1536: 2 / 10. Nine clearances from 0 to 2048 fp on the 212 places where SC2 chooses a side: none brings the change-over to 0 in every family ("Chunk K" in the log). Again since the search ends in one triangle: 1024 fp 34 / 13, 896 fp 37 / 16. Ten of the 13 are P5 to P2, where the ways differ by 7 to 130 fp | **Twice**: K, S |
| 44 | The way is measured over edge ends that are pushed off the footprints, as the points are | 7 / 26. But it is the only form in which all errors have one sign: the way in by the inner corner is too cheap, by 82 to 2103 fp | K |
| 45 | The straight distance to the target counts at least 1536 fp (the 0.375 tiles by which the outline of a walk's end is grown) | **The best idea so far for G1, K and S, and still wrong**: 48 / 7, 549 wrong loops fewer. Any number from 1472 to 1664 does nearly the same; 1024: 20 / 0, 1280: 38 / 2, 2048: 52 / 11. It was found by going through numbers, and it cannot be the mechanism: "What the last leg can and cannot explain" in the log. Lost: P4 to P6 top 4, P1 to P6 bottom 2, P0 to P3 top 1 | S |
| 46 | The search closes edges, not triangles | 1 / 0, `sweep-rank-ghost-p3-bot-a` 7251 (P3 to P6). Not taken: the two ways differ by 25 fp there, and the measure is wrong by hundreds, so this one walk proves nothing. Each direction of an edge on its own: 1 / 2 | S |
| 47 | The search ends as soon as it reaches the target's triangle, not when that triangle is next | 1 / 36. As soon as it is within 1536 fp of the centre: 33 / 563 | S |
| 48 | A triangle whose middle lies on the target's side is shut on the left side only | 41 / 0, 528 wrong loops fewer, **and wrong all the same**: P5's right side is open then, and the two walks that pass it (`like-for-like-24w-run2` 3985 and 4537) lose the 21 loops from loop 25 on, all exact today. They were wrong before for another reason, so they do not count as lost | P0 side |
| 49 | Corners are left out of the four small patches (750 minerals: P3, P5, P6, P7) when they lie on the side of a big one, whatever the order | 49 / 31: P0 to P3 from P0's left side goes in by P3's left side. With P3 taken out by hand: 41 / 0, but that is a special case. SC2's data give both kinds the same footprint | P0 side |
| 50 | The middle is rounded, so that it falls beside the side at P0 and on it at P5 and P7 | 31 ways of rounding (whole fp, 1365 or 1366 for a third, 32 bit), all orders of the corners: none parts x = 125 and 126 from 130 | P0 side |
| 51 | The search runs from the target to the worker, closing triangles on its way, and ends in the worker's triangle | 22 forms on the 1439 walks where SC2 chooses a way round: nearest point, line or middle of the edge; ending when the triangle is next, or as soon as it is touched; triangles or edges closed; three clearances. The best 23 / 75, the worst 28 / 188. Row 9 had compared whole lengths only. Tried because two change-overs on the bottom base lie on an edge of the mesh (P3 to P4 on the line between P3's and P5's corners, P0 to P3); those on the top base do not | **Twice**: 9, G1 |
| 52 | One more cost, with one weight for all ways and both bases: for each triangle, turn, corner point, narrow edge, wall, small triangle, width, first or last leg, distance in x or in y | 105 pairs of a measure and a cost, 161 weights each, on 247 places where SC2 chooses. The best leaves 26 wrong (the last leg counts about half, close to rows 8 and 45), 52 at one cost for each triangle. No cost for a narrow gap or a wall does better than 50 | G1 |
| 53 | The line at which SC2 lets go of P4's point goes through two gate ends, so the funnel decides by the side the worker is on | No pair among about 330 points (shortened, pushed and raw corners) gives a line near it, to P0 or P1, on either base | P |
| 54 | SC2 lets go of P4's point by a length, an angle or a clearance to mesh points that the ways to P0 and P1 share | 135 points, all pairs. Three of about 45000 quantities part the 437 loops, all of far points and with limits that mean nothing | P |
| 55 | A point is reached when its distance, in whole fp to nearest, is less than the last step's | 2 exact walks lost (P6 to P4 `production-ramp-36w-bot-a` 3880, P0 to P3 `debug-create-36w-top-a` 89), none won: SC2 compares the exact lengths (or their squares). The search is not that sharp: lengths in whole fp rounded down and places on an edge to nearest give the same step on every loop as floating point | game code |

*Called a dead end once, right today.* A failure counts for the script of its day. These six failed because something else was still wrong:

| Idea | Failed | Became right |
|---|---|---|
| A corner of the target on the side of an earlier patch is left out (was row 3) | 67 / 2 and 8 / 1, one lost walk with a live opponent | Chunk U, together with the triangle whose middle lies on the side |
| Steer for the place where the target is entered, as for any other point (was row 28) | 315 and 318 lost; with "only while the centre is not in sight" 1 / 0, one loop of all walks | 2026-12-28: that point must be smoothed like any other as well. It was the only one kept out of step 4. 1 / 0, and two exceptions fewer |
| The mesh is cut in the order SC2 made the patches (was row 13) | 144 orders, at best 8 of 12 cuts | Chunk I again: with the geysers in the order, the corners as in SC2's data, and cuts read off without an opponent |
| Leaving out points from the worker on instead of from the end | F2: 158 lost | Chunk P, after chunk O had removed the points that stand too close together |
| "The last point" is judged on the path before smoothing, for both rules | D2: 13 / 4 | Chunk O |
| The target's sides are shortened by 1280 fp as well | Before A: 68 / 1307, but the test had a mistake: a corner of P0 lies on P3's outline and was taken for the entrance | Chunk D |

*Tried again on the script of today:* every idea that has code, `profiler/path-finder-ideas.txt`. Rows without code are named in `path-finder-ideas.py` with the reason.

#### Dead ends outside the path finder

Every other idea that failed, in one place. "Where" names the passage with the numbers. **Look here before trying one.** *Guard* is what notices when somebody does it again: a test that goes red, or nothing.

| Area | Idea that failed | Why | Where | Guard |
|---|---|---|---|---|
| Evidence | Using a recording with a live enemy, "only the first loops" or "only as a hint" | 56 walks were hunted that exist only there | "A live opponent changes our recordings" | `RecordingScriptsTest`, `SettledRulesTest`, `EnemyWatchTest` |
| Evidence | Reading a worker's patch from its position | P0 and P3 overlap at one corner; "two docks at P0" were two patches | §15b Finding 6 | none |
| Evidence | Fitting to mean walk distances (shape functions, 36 workers) | Weeks lost; one worker loop by loop showed the fault in minutes | §15 "Discovery methodology" | none |
| One step | Another rounding bias, blend 16:14, top speed 719, acceleration 41 | Each loses exact walks | "How SC2 takes one step" | `RecordedWalkReplayTest`, `LiveWorkerCycleTest`; `break-rules.py` breaks them on purpose |
| One step | Floating point, sine table, cached direction, sub-pixel carry, square root to fewer bits, plain division, dropping more or fewer low bits, high and low halves | Wrong on 9 to 440 of 2822 blends | the same, "Dead ends" (18 entries) | `VelocityBlendTest`, `RecordedWalkReplayTest` |
| One step | P3's corner point is misplaced | No other point within 60 fp is better | the same | `RecordedWalkReplayTest` |
| Braking | Distance to the target's centre against speed * n / 2; the unrounded speed; the distance along the new heading | 36, 33 and 36 of 120538 wrong | "Rule for braking" | `BrakeDecisionTest` |
| Going round | Rounding a corner point up, to nearest, or cutting it; one point with a fraction | 636 where 635 is recorded | "How the point is rounded" | `PathFinderScriptTest` |
| Going round | A footprint blocks a line only if the line comes nearer than the worker is | Changes no walk | "Rule for walking round a neighbour patch" | `path-finder-ideas.py` |
| Going round | The exact distance, or the cross product in 20.12, as the limit of a clear line | 2688 forms, none fits 441 positions | the same | `LineClearanceTest` |
| Going round | A corner within the last step does not count; looking again on every second loop only; a separate nexus test when setting off home | Each explained by a simpler rule | the same, and the history file | `RecordedWalkReplayTest` |
| Pushed off | The place times a factor, or a direction times a distance; one push off the whole footprint | At most 5077 of 5230 ends right; loses 27 walks | "Nobody comes nearer than 1024 fp" | `ClearancePushTest`, `compare-walks.py --parts` |
| Going round | A full octagon round every corner in place of the diagonal point | Nine starts from P2 to P6 would take a point SC2 does not | "The diagonal point" | `LoneWalkTest`, `RecordedWalkReplayTest` |
| Phases | Fitted lengths: approach 11.5, 20 or 23, after the harvest 0 or 7, drop 12, 7 or 2, stagger of 6.1 loops, first delay of 40 | Each made up for a mistake elsewhere: a wrong route, or one spawn point in place of twelve | §14 "Phases of the harvest", "Initial worker stagger" | `LiveWorkerCycleTest`, `GameStartTest` |
| Phases | A fixed dock radius between 0.344 and 0.370 | It is the outline at 0.375, crossed in whole steps | §15b Finding 1 | `RecordedWalkReplayTest` |
| Phases | A lock of 22 loops on a patch after its miner has left; the patch taken until the miner walks | Fitted to delivery counts (#631). SC2 frees the patch 8 loops before the miner walks. The lock hid that the emulator earns too much with 23 and 31 workers | "Auto-mining contention", #924 | `NextHarvestTest`, `RecordingScriptsTest#sc2DecidesAsWritten`; `break-rules.py` |
| Phases | A circle, a rounded rectangle or a shifted rectangle for the place of dropping | It is the nexus outline with cut corners | §15b "How far from the nexus" | `RecordedWalkReplayTest` |
| Many workers | Collision or steering between mining workers | SC2 has none; they walk through each other | §15 | `RecordedWalkReplayTest` |
| Many workers | Slots at the dock | Workers of one patch use the same point | §15b Finding 6 | `RecordedWalkReplayTest` |
| Stay or leave | One loop more for a worker that queued; "3 workers fewer" as the rule | Fitted to three cases; 4 against 1 stays | §15b, fifth pass and "It is not a difference of 3" | none |
| Stay or leave | At 25 left: spawn place, way in, loop number, tags, facing, buffs, cooldown, shield, order progress, the other patches; the list one loop before or after | Same positions, opposite results | §15b, sixth to ninth pass | `RecordingScriptsTest#sc2DecidesAsWritten` holds the rule that is right |
| Stay or leave | The unit list as a function of the loop | No offset from -8 to 8 makes two launches agree | §15b, ninth pass | none |
| Stay or leave | "Two or more at the dock: always leaves"; or: leaves when another dock has fewer, without those sent there | False with 24 and 36 workers; the second 318 of 7196 wrong, the rule 21 | "Auto-mining contention" | `RecordingScriptsTest#sc2DecidesAsWritten` (`IDEAS`) |
| Stay or leave | All others seen as on the row of the arrival, all as one loop earlier, or by the list turned round | 165, 302 and 430 of 7196 wrong, each at its own turn 21 | the same | the same |
| Choice of patch | Not to a patch to which more workers belong than to its own, itself counted (in the emulator from 2026-12-16, #879, to 2026-12-29) | It decides 8 arrivals, and SC2 goes to the forbidden patch in all 8: `corner-s1-bot-a` and `-b` L83 (no list order recorded, every order gives the same), `fix-p0-q25-top-b` L220, `production-ramp-36w-bot-a` L4090, `production-ramp-36w-top-a` L3559 and L4075, `wait-p0-w90-top-d` L228, `x25-top-d` L227. The one that seemed to speak for it, `clean-24w-bot-a` L2201, was our reading: a worker had been sent there before the recording began | "Auto-mining contention" | `SeenAtItsTurnTest#oneThatComesFromTheNexusDoesNotCount` |
| Choice of patch | Home patches; the nearest patch nobody targets; a new choice on every trip | The next trip goes to the patch mined last | §15b Finding 5, history of patch selection | `RecordingScriptsTest#sc2DecidesAsWritten` |
| Choice of patch | Exact distance (119 of 829 wrong), to the edge (160), between centres (278), SC2's own path query (151) | The whole-number distance fits | §15b "Target pick"; exact distance without an enemy: 428 of 2920 wrong | `RecordingScriptsTest#sc2DecidesAsWritten` (`IDEAS`) for the exact distance |
| Choice of patch | Ties by unit list or by tag | First in 83, last in 79 of 184. Without an enemy: 442, 421 and 327 of 2920 wrong, with the scan of the map 266 | the same | `RecordingScriptsTest#sc2DecidesAsWritten` (`IDEAS`) |
| Choice of patch | "Not mined just before" ahead of "empty dock first" | Would explain most of the 13 choices against the empty dock, but goes wrong on 68 of 69 where the two disagree | §0 "Auto-mining contention" | `RecordingScriptsTest#sc2DecidesAsWritten` (`IDEAS`) |
| Choice of patch | A blocked patch ranks by the length of the way there, whole tiles, from the path finder of #916: pulled tight, or as the search adds it up from edge to edge | 357 and 312 of 2920 wrong, the rule 266; bottom base alone 95 and 86, the rule 62. On that base both are too short, on 88 and 63 of 899 places, and never too long. A constant on top would be fitted (see the row above) | §0 "Auto-mining contention" | `RecordingScriptsTest#sc2DecidesAsWritten` (`IDEAS`) |
| Choice of patch | No acceptable patch left: everybody who belongs to a patch counts, then an empty dock first (the emulator until 2026-12-29) | 172 of 1135 wrong, the rule 31 | §0 "No acceptable patch left" | `RecordingScriptsTest#sc2DecidesAsWritten` (`IDEAS`) |
| Choice of patch | No acceptable patch left: a patch nobody was sent to comes first | 229 of 1135 wrong, the rule 31. *Seen as on the row, no longer counted:* a miner with 1 loop left does not count, 90 of 1180 wrong, the rule 86; at its own turn such a miner is gone or not, by the list. | §0 "No acceptable patch left" | `RecordingScriptsTest#sc2DecidesAsWritten` (`IDEAS`) |
| Choice of patch | Of two workers sent on in one loop the nearer one, or the one with the lower tag, comes first | From the same places SC2 does it both ways, 43 of 89; read with our rules 116 nearer and 141 farther, 141 lower and 136 higher tag. The first row of the unit list: 5 for, 4 against | §0 "Several workers sent on in one loop" | `RecordingScriptsTest#sc2DecidesAsWritten` for the places |
| Method | Judging workers sent on in one loop by the order of handling that fits SC2 best | Turns "not known" into "right": 335 of 389 groups fit, but only 317 without choosing | the same | `TwoSentOnInOneLoopTest`, `ArrivalDecisionTest` |
| Choice of patch | The worker's own patch never blocks, and every other footprint on the line does | 460 of 2920 wrong, the rule 266. The emulator did it until 2026-12-29 | §0 "Auto-mining contention" | `RecordingScriptsTest#sc2DecidesAsWritten` (`IDEAS`) |
| Choice of patch | A line from one footprint straight into the next comes out on open ground | 443 of 2920 wrong, the rule 266 | the same | the same |
| Choice of patch | A line that only touches a corner or runs along an edge does not meet the footprint | 268 of 2920 wrong, the rule 266: two choices speak against it | the same | the same |
| Choice of patch | A fixed addition for a blocked patch (2.15 to 2.25, whole numbers), or the way round grown footprints | Fitted; 6 and 33 misses. Without an enemy the best addition, 2.2, is wrong on 176 of 2920 | the same | `RecordingScriptsTest#sc2DecidesAsWritten` (`IDEAS`) |
| Gas | Congestion at the drop; a lock of 0 to 16 loops; an entry lock; collision between the workers of two geysers | No effect, or never seen in SC2 | §4, §16 "Geyser entrance queuing" | none |
| Economy | Factors per race; tuning totals | Made up for wrong walks | §6, §17 | none |
| Economy | An exponential mean for the rates; the report cadence as the cause of their error; 34 or 54 gas per worker and minute | Worse at 1 minute; not the main cause; a floor of 25% | §14 | none |
| Army | Growing the holes of the NavMesh by 0.55 | Set back to 0; a walkability check does it | "Resolved Issues", §2b | none |
| Method | Blaming the JIT for runs that differ | The same with `-Xint` | §23 Rule 5 | none |
| Method | Fitting a constant to a loop count; comparing walk distances; formulas for the stopping distance | Hide the step on which the walk goes wrong | §20 "Diagnosing a walk that differs" | none |

#### How the path finder was repaired: the log, chunk by chunk

What each chunk found. Its failed ideas are in the table above, by number. The counts are those of their day; for today's run `profiler/compare-walks.py --ways`. The order of what is still open is in `docs/sc2-worker-ladder.md`, rung 1o.

| Chunk | Found | Walks won / lost |
|---|---|---|
| A | A new search keeps the point the worker is on its way to | 7 / 0 |
| B | Corner points are rounded down on the axes of the map | 122 / 1 |
| C | Our reading: a step shortened by a push is not braking | 114 / 0 |
| D | One rule for the sides of nexus and patch; only the last point is let go of on sight | 71 / 3 |
| E | An ordinary A\*, and corners of the target that are not pushed | 62 / 7 |
| – | The real edge of the ground instead of a frame drawn by hand | 9 / 4 |
| D2 | First pull the path tight, then push its points off the footprints | 64 / 19 |
| H | The geyser has the shape of `void.xml` | 61 / 13 |
| F2 | The target's own corners count when points are left out | 8 / 2 |
| G2b | SC2 pushes off one side of a footprint after the other ("Nobody comes nearer", below) | 19 / 0 |
| D3 | A point that is not the last is let go of on arrival only | 13 / 0 |
| G2a | Half a step when the push makes it longer than 720 fp | 15 / 0 |
| G3 | Our reading: three workers were sent on while they moved | 3 / 0 |
| L, M | A step longer than 720 fp by rounding alone is cut back to 720 | 29 / 0 |
| N | On arrival the next point comes first, then the look whether the way is clear | 3 / 0 |
| O, J1, J2 | Points nearer than 1024 fp to the one before are left out; one meaning of "the last point" | 81 / 0 |
| P | Points are left out from the worker on, not from the end; the rest is open | 0 / 0, 7 loops fewer |
| T | The inner corners of the ground's edge are cut at 45 degrees | 1 / 1, 78 loops fewer |
| E again | A triangle is done when it comes up in the search, not when it is first seen | 5 / 1, 16 loops more |
| F, first cause | The target's corners on the side of an earlier patch are left out; a triangle with its middle on the target's side is shut | 62 / 2 |
| I, and F's second cause | Corners on one circle: cut as if the mesh was built corner by corner, in SC2's order | 97 / 21 |
| R, S, P0 to P3 | Real, shown by recordings without an opponent; those with one contradicted each other. P0 to P3 and most of R are the same fault as G1 | – |
| G1, G2c, K, P | Open, read off as far as it goes | – |

##### First test on walks it was not made from (2026-12-26)

**First test on walks it was not made from (2026-12-26): not exact.** The script was not changed. "Wrong" means at least one loop differs from SC2 by 1 fp or more.

| Walks | Different walks | Wrong, script | Wrong, game code |
|---|---|---|---|
| `p2p-rest-*`: one worker alone, from the dock of patch A to patch B, from rest | 108 | 30 (247 loops) | 41 (609 loops) |
| The walks home in the same recordings | 217 | 5 | 11 |
| The later walks out from the nexus in them, and to patch A | 248 | 0 | 0 |
| `p2p-sent-*`: one worker alone, ordered on to B as it arrives at A, after its first step | 108 | 32 (223 loops) | 43 (572 loops) |
| Workers SC2 itself sends on at a taken dock, in the older recordings, after the first step | 3558 | 840 (3759 loops) | 1310 (9711 loops) |

- The last row was on record all along. Neither `path-finder.py` nor `RecordedWalkReplayTest` reads such walks, because their order changes on the way. `profiler/sent-on-walks.py` does. Without a live opponent the share is no better: 454 of 1323.
- So "4 of 4744 open" is true only of walks under one order: from the nexus to a patch, and home.
- A worker SC2 sends on at a dock starts again from rest. (Three were sent on in mid-walk and kept their speed: chunk G3 below.) One that we order on in mid-walk keeps its speed and turns at once. In 352 of the 3558 no way of starting gives the first step, so its aim is wrong there too.
- *Seen, not explained.* From P0 to P5 SC2 walks up to the point below P0's lower right corner and takes the next point on arrival; the script lets go of it as soon as the target is in sight. From P7 to P6 SC2 steers for a point below P7's lower left corner that is not on the script's way. From P0 and P3 to P7 no mesh point of the script fits on many loops. 207 of the 840 are off by 1 fp only, mostly at points never needed before, so the rounding of points is wrong there.

##### When SC2 lets go of the last point (measured before the repair)

**When SC2 lets go of the last point although the target is in sight (2026-12-26, measured, not explained).** Counted over all 8978 walks, only loops on which SC2's step fits the point or the target and not both, before arrival at the point. "Goes for the target" is the first such loop after one that fits the point:

| Way | SC2 keeps the point | SC2 goes for the target |
|---|---|---|
| P0SE(-210,-1280) to P5 | 83 loops, 54 walks | 1 loop, at 511 fp with a step of 511: arrival |
| P2SW(-1263,-211) to P3 | 3 loops, 3 walks | 0 |
| P4SW(-635,-1112) to P0 | 5 loops, 4 walks | 2 loops, 2 walks |
| the 12 other ways where it is seen | 0 | 306 loops |

P4SW to P0 is the smallest contradiction: same point, same target. SC2 lets go at (-43,-1131) and (-3,-1124) from the corner (`side-7w-p4`, `like-for-like-24w-run3`) and keeps the point at (19,-1262), (49,-1219), (51,-1233), (156,-1253) and (446,-1359).

*Failed ideas:* 21, and the shortened sides (right since chunk D).

##### Chunk A: a new search keeps the point the worker is on its way to

*Chunk A, the wrong point is solved (2026-12-26); 1 fp is left, chunk B.* From P6 to P3, P4, P5 and P7 the script searches again on loop 14 and leaves out P2SW(-1263,-211), 989 fp ahead, because it is nearer than 1024. SC2 keeps it. From P6 to P0, where it is the last point, SC2 lets go of it at that distance. Leaving out only the *last* point within 1024 fp removes the large error of loop 14 on all 8 walks, but it is not SC2's rule:

| Near point left out only if it is the last | Exact walks lost |
|---|---|
| at every search | 429 |
| at every search, tested after smoothing | 86 |
| only when searching again on the way | 308 |
| only when searching again, tested after smoothing | 80 |

Many of the walks lost start beside a corner and go wrong on loops 1 to 4. There SC2 does leave out a near point that is not the last. The difference is whether the worker is already on its way to that point. When SC2 searches again and the path still begins with the point the worker steers for, it keeps it; "last" is judged on the path before smoothing. Never searching again instead loses 3 to 56 exact walks: from the nexus to P3 (`side-8w-p3`, loop 14) SC2 does take up a new corner point on the way.

| `path-finder.py` and `sent-on-walks.py` | Before | After |
|---|---|---|
| From rest, patch to patch (108) | 30 wrong, 247 loops | 27 wrong, 230 loops |
| Ordered on by us (108), after the first step | 32 wrong, 223 loops | 32 wrong, 213 loops |
| Sent on by SC2 (3558), after the first step | 840 wrong, 3759 loops | 836 wrong, 3690 loops |

7 walks became exact and 51 more have fewer wrong loops; none has more. `path-finder.py keep=0` switches it off.

##### Chunk B: points are rounded down on the axes of the map

*Chunk B, 1 fp (2026-12-26): most of it solved.* The new rounding (above, "How the point is rounded"):

| `path-finder.py` and `sent-on-walks.py` | Before | After |
|---|---|---|
| From rest, patch to patch (108) | 27 wrong, 230 loops | 22 wrong, 219 loops |
| Ordered on by us (108), after the first step | 32 wrong, 213 loops | 23 wrong, 204 loops |
| Sent on by SC2 (3558), after the first step | 836 wrong, 3690 loops | 732 wrong, 3478 loops |

122 walks became exact and 35 more have fewer wrong loops; one is lost by one loop (`like-for-like-36w-run4` to P7, loop 15: SC2 lets go of the last point at 1024.2 fp). "At most 1024" for the last point and "less than 1024" at the start would keep it, but one walk each is too little for two different limits. `path-finder.py rounding=away` rounds both parts away from the corner instead: 36 of 5312 walks differ, on 270 loops, against 29 on 255 (counted before chunk C).

*Left:* 123 walks are off by 1 fp only. Towards P7's upper left point (-1280, 0) about loops 18 to 21, 52 loops (it was not the point but the step, chunk L below); towards points on edges to geysers (P0, P1, P3), where the shape of the free geyser was wrong (solved in chunk H below); towards P4's lower left point at the start.

##### Chunk C: a step shortened by a push is not braking

*Chunk C, one loop wrong (2026-12-26): our reading of the recording was wrong, not the path.* Both scripts read from the length of SC2's step whether it went faster or braked. A push off a corner shortens a step too (P0 to P3, loop 15: 546, then 543), and that was taken for braking. `next_place` now compares the lengths after the push.

| `path-finder.py` and `sent-on-walks.py` | Before | After |
|---|---|---|
| From rest, patch to patch (108) | 22 wrong, 219 loops | 18 wrong, 215 loops |
| Ordered on by us (108), after the first step | 23 wrong, 204 loops | 21 wrong, 202 loops |
| Sent on by SC2 (3558), after the first step | 732 wrong, 3478 loops | 624 wrong, 3301 loops |

114 walks became exact, 45 more have fewer wrong loops, none is lost. P0 to P3 and P2 to P6 are exact. `RecordedWalkReplayTest` lets the emulator choose the speed itself, but it reads the braking *state* before each loop the same old way: check that when the path finder moves into the game code. P3 to P4 is something else: on loop 19 SC2 already steers for the target while the script steers for a point on an edge to the target patch itself. That belongs to chunk D.

##### Chunk D and E: the sides of the target, and the ordinary A\*

*Chunk D, the sides of the target (2026-12-26): one rule for nexus and patch.* While a corner point is ahead and the line to the target's centre is clear, SC2 holds on to the point when that line enters the target less than 1280 fp from the end of a side, and goes when it is more. Loops, before arrival:

| Way | Side | SC2 | Line enters, from the side's end |
|---|---|---|---|
| P0 to home | level | holds, 291 | 737 to 814 |
| P2 to home | slanted | holds, 10 | 1017 to 1092 |
| P0 to P5 | upright | holds, 84 | 975 to 1013 |
| P1 and P2 to P6 | upright | goes, 154 | 1540 to 1598 |
| P1 to home | upright | goes, 102 | 2686 to 2695 |
| to P0, P1, P2, P3, P4, P5, P7 | level | goes, 51 | 1950 to 2914 |

So the entrance is a point of the path, and *only the last point is let go of on sight*. P2 to P3 (6 loops held, 2719 to 2726) follows from the same rule: P0's corner point comes after it. The special treatment of the nexus is gone from the script.

| `path-finder.py` and `sent-on-walks.py` | Before | After |
|---|---|---|
| From rest, patch to patch (108) | 18 wrong, 215 loops | 16 wrong, 249 loops |
| Ordered on by us (108), after the first step | 21 wrong, 202 loops | 17 wrong, 208 loops |
| Sent on by SC2 (3558), after the first step | 624 wrong, 3301 loops | 564 wrong, 3592 loops |

71 walks became exact, 3 were lost, all from P5 to P0. 69 walks that were wrong before have more wrong loops now: P0 to P7 (39) and to P0 (30).

*Open, P0's side.* P0's right side behaves as if it were shortened by about 223 fp at its lower end, not 1280: from P4 SC2 holds at 199 to 222 and goes at 224 to 231 (7 loops), and from P5 it goes at 942 to 1007. P3 stands directly on P0's upper side and on the upper end of that right side, so the mesh is probably cut differently there. Not explained; no number was put into the script.

*Found since (2026-12-26, chunk F): the 223 fp are no shortening. SC2 goes in by another side.* Read off by trying every corner point on SC2's first leg:

| Way | SC2 steers for | Which is | Walks (of those where any corner point fits) |
|---|---|---|---|
| P0 to P7 | P7's lower left corner + (1145, -573) | 1280 along the mesh edge to P2's upper right corner | 39 of 40 |
| P3 to P7 | P7's lower left corner + (0, -1280) | 1280 along the mesh edge to P2's upper left corner | 13 of 13 |
| P5 to P0 | P0's lower right corner + (-210, -1262) | 1280 along the mesh edge to the nexus' upper right corner | 12 of 17 |

So (1) mesh edges that end at a corner of the *target* are shortened by 1280 too, but the point is not pushed away from the target; (2) SC2 enters P7 and P0 by the lower side, not by the side that stands against P4 or P3; (3) the last such point is not smoothed away.

With (1), (3) and all touching sides but P6's shut, 129 more walks are exact (P5 to P0 32, P0 to P7 23, P3 to P7 19, P5 to P7 16, P0 to P3 11, P7 to P0 10, P3 to P4 9, P4 to P0 7, P4 to P7 2), and 62 are lost, 55 of them P3 to P4. *Not adopted:* "all but P6" is a special case.

*Solved for P0 (2026-12-26): the side comes out of the search, no rule about sides is needed.* SC2 does not take the shortest way of all. An ordinary A\* fits: from the worker to the nearest point of the next edge, from there to the nearest point of the one after, plus the straight distance to the target; the first way to reach a triangle counts. Together with (1) it is in the script; each alone gains little (A\* 21 walks, (1) next to nothing).

| `path-finder.py` and `sent-on-walks.py` | Before | After |
|---|---|---|
| From rest, patch to patch (108) | 16 wrong, 249 loops | 14 wrong, 224 loops |
| Ordered on by us (108), after the first step | 17 wrong, 208 loops | 15 wrong, 192 loops |
| Sent on by SC2 (3558), after the first step | 564 wrong, 3592 loops | 513 wrong, 3326 loops |

62 walks became exact (P5 to P0 30, P4 and P7 to P0 11, to P6 14, others 7), 7 were lost: `sweep-rank-p7-top` 1645 and 2480 and `corner-s2-a` to P6, `sweep-c4-top` 3866 and `sweep-c4-bot` 3867 to P3, `sweep-rank-ghost-p3-top` 2880 and `sweep-rank-p3-bot` 1788 to P2. 35 walks that were wrong before have more wrong loops.

(3) was left out here as too little for a rule of its own. It is no rule of its own: the target's corners count like all others (chunk F2, below), and since then it is in the script.

*The real edge of the ground (2026-12-26)* replaces two things that were made up: the coarse frame, and the cut between nexus and P1 that was set by hand for the top base. 9 walks won (3 P1 to P6, 2 each P3 to P7, P6 and P2), 4 lost: `fix-p0-q25-a` 46 (1 fp, 10 loops; the walk the cut had been set for), `sweep-rank-ghost-p3-top` 4943, `sweep-rank-p3-bot` 2638 and 3489. 12 walks that were wrong before have more wrong loops. Sent on by SC2, after the first step: 507 wrong of 3558, on 3324 loops; the other two lines of the table do not change.

*Open, P7.* A\* still goes in by P7's left side, SC2 by the lower one (P0, P3 and P5 to P7, 123 of the walks still wrong).

*The cut of the mesh between P2 and P7* looked like the lead, but turning it on one base or on both makes no difference with A\* on the real ground (row 14 above). The four corners lie on one circle, so it can be cut either way. From P5 to P6, SC2 goes left round P2 on the bottom base and right on the top base from the same place. Each way is as long on one base as on the other; only the cut differs. From P4 to P6 the choice flips within 47 fp (top) and 71 fp (bottom) of starting place.

##### Chunk D2: first pull the path tight, then push its points off

*Chunk D2, solved (2026-12-26): first pull the path tight, then push its points off the footprints.* From P3 to P4, SC2's path has one point, P5's lower left corner point, then the centre; the script put in a second one, P5's corner + (905, -1280). Along the edge alone that point lies at (905, -905), which is not in the way of the path; only the push put it there. The walks past P7's lower left corner to P4 show the same from both sides: started far enough left (x up to -681 from the corner) the point (-905, 905) is not in the way, and SC2 leaves it out; started further right (x from -574) it is in the way, and SC2 steers for the pushed point (-1280, 905). One order of steps for every edge; the exception "not pushed at the target's corners" is gone, because the target is not in the way.

| `path-finder.py` and `sent-on-walks.py` | Before | After |
|---|---|---|
| From rest, patch to patch (108) | 14 wrong, 224 loops | 12 wrong, 218 loops |
| Ordered on by us (108), after the first step | 15 wrong, 192 loops | 13 wrong, 181 loops |
| Sent on by SC2 (3558), after the first step | 507 wrong, 3324 loops | 466 wrong, 2999 loops |

64 walks won, among them `corner-s2-a` 46 and `fix-p0-q25-a` 46. 19 lost: P7 to P4 `like-for-like-24w` 3285, 3655, 3747, 4068, `like-for-like-36w-run3` 281, `pick-p7-s1-bot1` 71; P2 to P4 `like-for-like-24w` 4552, `like-for-like-24w-run2` 4145, `like-for-like-36w-run3` 604; P5 to P2 `like-for-like-24w` 4722, `like-for-like-24w-run4` 783, `like-for-like-36w-run3` 1132; P7 to P6 `sweep-rank-p7-bot` 4133, 5799, 6632; P0 to P3 `sweep-c4-top` 2502, `sweep-c4-bot` 2503; P3 to P7 `sweep-rank-p3-top` 2635; P4 to P6 `sweep-rank-p4-bot` 6457. 57 walks that were wrong before have more wrong loops, 67 fewer.

*Open (D3), solved 2026-12-27, see chunk D3 below: when SC2 searches again.* Past P7 to P4 (13 walks, 9 of them lost here) the line to the corner point is blocked by P7 itself for some loops. The script searches again and gets a path without the point, because from there the unpushed point is no longer in the way; SC2 stays with the point. Before, the new search gave the same point, so this did not show. Failed ideas: 18 to 20.

##### Chunk H: the real shape of the geyser

*Chunk H, solved (2026-12-26): the geyser had the wrong shape.* On walks from P0 to P3 past P0's left corners, SC2 steers for P0's corner + (-1280, 0) at the upper one and + (-1280, 181 to 185) at the lower one: the edges of the mesh run exactly level, and with a slope of 1 in 7. Both end at corners of the geyser's real shape in `void.xml` (above), (122.5, 166) and (122.25, 165.25); the square has neither. No rule was added.

| `path-finder.py` and `sent-on-walks.py` | Before | After |
|---|---|---|
| From rest, patch to patch (108) | 12 wrong, 218 loops | the same |
| Ordered on by us (108), after the first step | 13 wrong, 181 loops | the same |
| Sent on by SC2 (3558), after the first step | 466 wrong, 2999 loops | 420 wrong, 2951 loops |

61 walks won: P1 to P6 21, P1 to the other patches 19, P0 to P3 14, P3 to P4 4, P3 to P5, P6 and P7 1 each. 13 lost, all of 4 positions. By 1 fp: `sweep-rank-ghost-p3-top` 1546, 3366, 3606, 4700, 5186, 5426, `sweep-rank-p3-top` 695, 1060, 1665. By more: `sweep-rank-p3-top` 3485, `sweep-rank-p3-bot` 938 and 3489, `sweep-c3-top` 1716.

*Open: how SC2 cuts the mesh where more than four corners lie on one circle.* The 9 walks lost by 1 fp are all on the top base, from P3. The script has an edge there from P0's upper left corner to the geyser's (122.5, 167); SC2 does not. On the bottom base our tie rule leaves that edge out, and the walks from the same places are right. Five corners lie on that circle: P0's and the geyser's (122.75, 165.75), (122.5, 166), (122.5, 167), (122.75, 167.25).

##### Chunk I, first try (2026-12-26): solved later

The cuts read off here came half from walks won and lost, and from recordings with a live opponent. Two lessons: a cut changes the way the search takes as well as the points, so read a cut off from points only SC2 can be steering for; and the lead noted then, "the cut goes to the corner of the neighbour that was created first", was right. The rule: "How SC2 cuts the mesh", at the end of this log. *Failed ideas:* 5, 11 to 15.

##### Chunk F2: the target's own corners count when points are left out

*Chunk F2 (2026-12-26): the target's own corners count when points are left out; P7's lower side.* The mesh gives two points at P7's lower left corner: A = P7SW(0,-1280) and B = P7SW(1145,-573). From P0 SC2 steers for B, from P3 for A. Leaving out from the end backwards gives both, if B stays: the line from A to P7's centre passes P7's own corner at about 994 fp. So **a point is left out only if the line passes the target's corners at 1024 fp too**. And the rule "last point, target in sight: go there" holds from the first loop on, not from the second. In the script (part `own`): 458 walks wrong before, 452 now. Won 8 (P7 to P0 6, P4 to P0 2), lost 2, both P4 to P0: `side-7w-p4` loop 79 from its loop 10, `like-for-like-24w-run2` loop 3413 from its loop 12. The 5312 walks from rest do not change.

*Where it counts most is behind another fault.* The script enters P7 by the left side, against P4. With that side closed by hand, and the cut at P2–P7 as SC2 has it (chunk I), the same rule makes 124 walks exact and loses the same 2: 458 to 336 walks, 3645 to 1920 wrong loops; P0 to P7 55 of 57, P3 to P7 23 of 29, P5 to P7 20 of 37. Without the cut it is 61. Neither is in the script: a closed side for one patch is no rule.

*Closed sides are not the rule.* P4's left side against P5 has the same shape as P7's against P4, only moved, and SC2 walks through it: closed, 289 walks are lost. P6: 582 lost. P3: 15 won and 35 lost, all from P0, so it depends on where the worker starts. P1, P2, P5 and P4's right side: no walk decides.

*Failed ideas:* 1, 2, 6, 7, 23, 24, and leaving out from the start forwards (right since chunk P).

##### Chunk F and F3, first tries (2026-12-26 and 27): solved later

Every measure of length tried sent all 113 walks to P7 in by the side; SC2 goes round, up to 2545 fp longer, and still takes P4's left side from 1594 fp on. So it was no question of length: SC2's mesh had to differ. It does: "Why SC2 never goes in by P7's left side" and "How SC2 cuts the mesh", at the end of this log. *Failed ideas:* 1 to 14.

*Left over, chunk K (2026-12-28).* P3 to P4 from behind the mineral line, 5400 to 5600 fp to the right of P3's centre: SC2 goes over the top of P5 (its upper right corner), the script below P5 and in by P4's left side. With that side shut 91 others are lost. *Read off since: "Chunk K" at the end of this log.* One walk without an opponent showed it, `corner-s1-top-a` 98. *Since `sweep-map-p3-p4` was recorded without one, 28 do, 14 on the top base and 13 on the bottom one beside it: a real fault, the same on both.*

##### Chunk G1, open: to P6 between P2 and P7, or left of P2

*Chunk G1 (2026-12-26): to P6 between P2 and P7, or left of P2 and in by the gap at P1.* SC2's way was read off by forcing the script down each way in turn; 369 of 446 walks on which the worker was sent on, or went from patch to patch, fit one way better. The number is how much longer the way between P2 and P7 is, in fp, by the script's measure:

| From, base | The script's cuts: SC2 goes between | goes left | SC2's cuts (chunk I): between | left |
|---|---|---|---|---|
| P4, top | up to 2218, one 2443 | from 2349 | up to 1384, one 1608 | from 1515 |
| P4, bottom | up to 836 | from 945 | up to 520 | from 629 |
| P5, top | up to 3804 | from 3804 | up to 2970 | from 2970 |
| P5, bottom | one of 1363 | from 1363 | one of 1046 | from 1046 |

So the choice is a comparison of two lengths, with one clean tipping point per start patch and base. The script's own is 0: it goes left too often, mostly on the top base.

*SC2's cuts explain about half.* 47 walks go the wrong way in the script. With the cut inside P6 as SC2 has it 33 (8 walks to P6 won, none lost), with all three of chunk I 29 (12 won, 2 lost). On the bottom base 2 to 3 are left. On the top base 26 to 27, of them P4 16 and P5 5. Not in the script: the cuts are read off place by place, the rule behind them is not known.

*Failed ideas:* 6 with SC2's cuts (path pulled tight: 28 go the wrong way, not 29; middles of the edges 59; whole path tight 41) and 15. What makes the way left of P2 dearer on the top base by another 870 fp or so is open.

*Six more walks (2026-12-28)*, counted as single ones before: P2 to P6 4 (top base) and P7 to P6 2 start above P2 or P7; SC2 goes between the two patches, straight for P2's upper right corner + (0, 1280), the script left of P2. Five of them were recorded with the opponent killed.

##### Chunk G2 and G2b: two faults on the way to P6

*Chunk G2 (2026-12-27): two faults, not one.* (a) From loop 26 on, past P2's upper right corner, SC2 stays with its corner point P2NE(1280,-905) until it arrives, though the line to it is blocked by that corner; the script searches again and takes the next point 2 or 3 loops early. That is chunk D3, next. (b) On loops 11 and 12, held at P7's left side: the push goes side by side ("Nobody comes nearer", below the log). Solved: in the script (part `sides`) 452 walks wrong before, 433 now, 19 won, none lost.

##### Chunk D3: a point that is not the last is let go of on arrival

*Chunk D3, solved (2026-12-27): a point that is not the last is let go of on arrival, not before.* All 289 loops on which the line to the point is blocked and a new search gives another point were listed, with what SC2 does. Is it not the last point, and does the new path only leave it out: SC2 stays, 80 of 80 clear loops (P2NE(1280,-905) 62, P7SW(-1280,905) 18). Is it the last point: SC2 searches again and goes to the target, 99 of 99. Does the new path put a point in between: it searches again. So it is the rule already known, "only the last point is let go of early"; the script broke it, because the new search dropped the point. In the script (part `stay`): 433 walks wrong before, 420 now, 13 won (P2 to P4 7, P7 to P4 6), none lost, 3417 wrong loops instead of 3610.

*Beside it:* `Net.route` took points out of the list it remembers for a place, so asking twice gave two answers. It works on a copy now. No earlier result changes: nothing asked twice before.

##### Chunk G2a: half a step when the push stretches it too far

*Chunk G2a, half solved (2026-12-27): when the push stretches a step too far, SC2 takes half of it.* On 57 loops of all walks to P6 the worker suddenly loses speed, from about 710 to 390 fp per loop, 54 at P2's upper right corner and 3 at its lower left one. It happens nowhere else in the recordings. The place is the middle between the start and the pushed end of the step, rounded down on the map's axes and pushed off once more: 55 of 57 to the fp, the other 2 are 1 fp off. No full step fits a half by chance. In the script (part `half`): 420 walks wrong before, 405 now, 15 won, none lost, 40 more with fewer wrong loops.

##### Chunk G2c, open: cut back to 720 fp or halved

*Chunk G2c (2026-12-27): 720 fp is the limit, and there are two ways back under it.* On every loop on which the worker does not brake and the push makes the step longer than 720 fp, SC2 does one of two things, 77 of 77 (two more loops, P3 to P7, have a wrong way, chunk F):

| What SC2 does | Loops | To the fp | How |
|---|---|---|---|
| Cuts the step back to 720 | 20 | 20 | the unit vector from the start to the pushed end, times 720, rounded down on the map's axes, then pushed off again (that can make it up to 726.8 long, and it stays so) |
| Takes half of it | 57 | 55, two 1 fp off | the middle between start and pushed end, rounded down, then pushed off again |

*Open: when it does which.* Starts nearer than 1025.7 fp to the corner are all halved, starts from 1033.5 on are all cut; between them it is mixed: (556,865) from P2's corner is cut, (515,890) is halved, both 1028.3 fp away. The best single measure of 56 tried is the angle between the line from the corner and the cut step: halved up to 110.99 degrees, cut from 111.00, with one exception, (-71,1031) at 111.25, halved. Second are the start's distance and how near the cut step passes (959 fp), two exceptions each. No known number lies at any of these limits, so none is used.

*In the script:* always half. Always cutting loses 15 walks and wins 4.

*Looked at again (2026-12-27, from chunk Q, whose four larger walks are this).* Three things are new:

- After a cut step SC2 goes on from 720 fp, not from the 724 to 727 the push made of it: braking, the next step is 679 long. In the script (part `cap`): no walk won or lost, 11 wrong loops fewer.
- A worker that was pushed on the loop before is always halved (49 of 49). After a free step 16 are cut and 6 halved, so this is not the whole rule. On 6 loops the step before is not explained.
- One measure splits all 77 loops without an exception, (-71,1031) included: how near the footprint the worker is shortly after it sets out along its *unpushed* step. But the place can be anywhere from 25 to 44 fp along the step, with the limit going from 1014 down to 1003 fp, and no known number lies there. So it says where to look (does the worker run into the footprint at the very start of the step?), not what the rule is, and it is not used.

With the choice read off the recording 10 walks would come right now: P5 to P6 four (bottom base), P7 to P6 four, P7 to P1 one, and since chunk T P6 to P1 one (`like-for-like-16w-run2` 1292, loop 22: pushed to 760 fp, cut back, to the fp).

*Failed ideas:* 30 to 33.

##### P0 to P3, open: which side of P0

*Open, P0 to P3:* which side of P0 SC2 goes round. The same fault as G1; the tipping points of both bases, without an opponent, are in "Recorded again without an opponent". The numbers that stood here came from recordings with one.

##### Chunk G3: three wrong first steps were our reading

*Chunk G3 (2026-12-27): three wrong first steps were our reading.* In `aband-chain-q12` 162, `aband-chain-q20` 162 and `aband-chain-q20b` 158 a worker leaves the nexus towards one patch, takes one step of 40 fp, and is then sent to P6 by SC2 while it moves. The check let it start from rest, so 39 fp were missing. With the speed it had, all three first steps are exact. Of the 3558 walks SC2 sent on these are the only ones that begin with a step of 79 fp. So SC2 itself can send a worker on in mid-walk; it keeps its speed then, as after our own order.

##### Chunk L, with M: a step longer than 720 fp by rounding alone is cut back

*Solved (2026-12-27).* The chunk was called "1 fp off at P7's upper left point". The point is right: of the 246 walks that steer for it to P4, 225 fit it on every loop, and no place beside it fits more. The wrong loops are all steps at top speed. In the walks from P1 they are loops 18 to 23, exactly the six loops at 720 fp.

SC2's top step is 720 fp in length, not 720 along the longer axis. (5, 720) is 720.02 fp long. SC2 cuts it back: unit vector times 720, rounded down on the map's axes. That is the cut of chunk G2c, known there after a push only.

| Our step | Cut back, before rounding | SC2 |
|---|---|---|
| (5, 720) | 4.92 | 4 |
| (6, 720) | 5.98 | 5 |
| (9, 720) | 8.96 | 8 |
| (2, 720) | 1.93 | 1 |
| (7, 720), (4, 720) | 7.03, 4.04 | 7, 4 |
| (-10, -720) | -10.02 | -11 |
| (12, 719) | not longer than 720 | 12 |

On 76 loops the cut changes a step that was not pushed. SC2 has the cut step on 74 of them (counted with chunk N in the script). The other 2, one loop each of two walks from P6 to P5, fit neither step; there the script steers for the wrong point. On no loop does SC2 keep the longer step. In the script (part `cut`): 402 walks wrong before, 373 now, 29 won (P6 to P4 13, P1 to P4 6, P4 to P1 5, five others), none lost. One of them is `like-for-like-24w-run6` 784 to P1, open in the game code.

*Why it stayed hidden.* The cut changes a step only when it runs almost along an axis; 1 fp there looks like the rounding of a point.

*Left:* of L two walks, 1 fp on one loop at 40 to 80 fp per loop (`pick-p7-s0-bot1` 78 loop 18, `side-7w-p1` 76 loop 37); of M one of three steps, `sweep-rank-p5-top` 6877.

*Failed idea:* 30.

##### Chunk N: on arrival the next point comes first

*3 of 4 walks solved (2026-12-27).* Home from P6, loop 27: the worker arrives at P2's upper left point (0, 1280). The script went straight for the nexus. SC2 steers for (-573, 1145) at the same corner, the first point of a search made from that place. The line to the next point of the old path is blocked there.

So on the loop of arrival SC2 takes the next point, and if the line to it is blocked it searches again. Whether the *target* is in sight counts from the next loop on: from P7 to P0 four workers arrive at P4's lower left point with P0 in sight and still steer for P0's lower right point for one loop. All four rules were known; only their order was wrong. 373 walks wrong before, 370 now, none lost.

*Solved (2026-12-28), one walk:* `p2p-rest-p5-p6-top` 141, loop 27. The new path has only the place left at which the nexus is entered, (-905, 905) from its corner, and the line to the nexus's centre is blocked. SC2 steers for that place. The script had two exceptions for this point: the worker never steered for it, and step 4 never took it out. Without both it is a point like any other: nearly always the point before it sees the centre, so step 4 takes it out, and here it stays. Won 1, lost 0. *Thin:* this is the only loop of all walks on which it stays and matters.

*Failed ideas:* 28 and 29.

##### Chunk O, with J1 and J2: points near the one before are left out

*Solved (2026-12-27).* From P1, P2 and P6 to P3, SC2 keeps P2's lower left point (-1263, -210) until the worker arrives. The script let go of it 522 to 997 fp before, on all 10 walks. It had two meanings of "the last point": last before smoothing for "the target is in sight", last after smoothing for "nearer than 1024 fp". Before smoothing P0's diagonal point follows, 26000 fp further on, so P2's point is not the last.

With the first meaning for both rules the 10 walks came right, and 4 exact ones to P0 were lost: the nexus corner, where SC2 does let go within 1024 fp although two more points follow. Those two lie 421 and 795 fp from the first one. So **step 3 works along the whole path: a point nearer than 1024 fp to the one before is left out**, as it is when it is that near to the worker. At the nexus corner the first point is the last one then, and nothing is lost.

In the script (part `chain`): 370 walks wrong before, 289 now, 81 won, none lost. Most of them were not meant: P4 and P7 to P5 43 (chunks J1 and J2 but for 4 walks to P1, which are chunk P now; the two points of P4's lower left corner lie 675 fp apart), P5 to P7 9, P3 to the other patches 17. The limit is now well supported: 1000 fp loses 45 walks, 1060 loses 73.

*Simpler as well:* smoothing need no longer go "from the end backwards"; that had been needed because points stood too close together.

*Beside it:* 19 walks that were wrong before have more wrong loops, 17 of them to P7. SC2 has one more point there, at P7's own corner (chunk F). Without it the script takes P4's point for the last and lets go of it too early.

##### Chunk P, open: P4's corner points are let go of early

*Read off again after the recordings of 2026-12-28 (no live enemy), held by `path-finder-facts.py`, "let go".* Past a corner of P4, with another point to come, SC2 lets go of P4's point long before the worker is there: 60 loops, against 24 known before.

- *To P0 and to P1 it is one straight line.* The two ways are mirror images of each other at P4's lower left corner (P7 closes the side on the one, P5 on the other). With u the way along P4's side from that corner and d the distance from the side, SC2 lets go below d = 1218.3 + 0.0069 u and keeps the point above it. All 437 loops fit, 56 let go and 381 kept, both ways and both bases. The free band is less than 1 fp wide; slopes from 0.0065 to 0.0083 fit.
- *To P3, from outside past the upper right corner,* it lets go at 1150 and 1173 and keeps the point at 1124 and nearer (4 loops let go; the worker starts 1024 from P4 and moves away).
- *It goes to the next point before smoothing.* At the upper right corner that is (572, 1146), which step 4 of the script takes out. So SC2 still has that point.
- *The next loop searches again,* because the line past P4 is blocked, and steers for the old point once more. So the worker changes its mind on every loop: from P5 to P1 on loops 9, 10 and 11, to P3 on loops 10, 11 and 12. This is no second fault.
- *At P4 only on these ways.* 19 loops at P4 look the same (as near, the next point as clear) and keep the point, 16 of them on the way to P5 and P7. To P6 was not counted, because G1 is wrong there.
- *Also at P2's upper left corner, from P2 to P1 and P6* (found 2026-12-28 in the new recordings, both bases; held by "P2 point"). Five walks let go of it 463 to 670 fp away, all others keep it from 684 fp on. The script lets go on arrival. Whether P4's line and this limit have one cause is not known; it is the new evidence for the next attempt at chunk P.
- *Not at P3.* From P3 to P0 the workers let go of P3's lower right point within 1024 fp of it (farthest 987, nearest kept 1040). The script has that rule already.
- *What makes the line is not known.* It goes through no two points of our mesh (row 53), and no length or clearance to a mesh point gives it (row 54). The line was read off the recordings, so it is not put into the script.

*Failed ideas:* 26, 27, 29, 39, 40, 53 and 54. Set aside again on 2026-12-28 after the last two.

*Not a counter-example:* P4 and P5 to P6 keep the point at (-1198,80) and (-1185,5). SC2 does not steer for the script's next point there (chunk G1), so what it could have seen is not known.

*Found beside it:* from P5 to P2 (`like-for-like-36w-run3` 1132) SC2 leaves out P5's upper left point (-1280, 0) from the first step on. Leaving points out from the worker on gives that, from the end backwards does not. In the script: no walk won or lost, 7 wrong loops fewer; it is the only walk that tells the two apart.

##### Chunk T: the inner corners of the ground's edge are cut

*Solved (2026-12-28).* From P6 to P5 along the cliff (`like-for-like-24w-run2` 3985 and 4537, opponent killed) SC2 steers for P7's upper right corner + (1189, 476) and then for P5's upper right corner + (475, 1188). All 48 and 42 loops fit to the fp. The first point lies on a mesh edge to (137, 166), the second on one to (132, 171). Both places are in the middle of a straight wall in our edge of the ground, exactly one tile from an inner corner, (137, 165) and (131, 171). The points on the edges to these inner corners themselves are wrong on nearly every loop.

So SC2 cuts an inner corner of the cliff's edge at 45 degrees, one tile along each wall. On a staircase of single tiles the cuts join into one slanted line. The clone `cis5603` turns such steps into slanted edges as well.

In the script (part `slant`): 289 walks wrong before and now, 2876 loops before, 2798 now. Walks that had no part in finding it: `corner-s1-a` 46 to P3 22 wrong loops before, 2 now; `like-for-like-16w-run2` 1292 from P6 to P1 22 before, 1 now. Won: `sweep-rank-p3-top` 3485, P3 to P7. Lost: `sweep-rank-ghost-p3-top` 6763, P3 to P7. These two start at the same place and SC2 goes different ways (next entry), so one of them is always wrong.

*Not shown:* an inner corner with two long walls. The only one on this map, (113, 151), is far from every walk.

##### Chunks R, S and P0 to P3: the recordings contradict each other

*Found 2026-12-28.* 19 starting places of walks sent on are recorded more than once, in different launches. At 7 of them SC2 goes a different way in each. All 14 walks were recorded with a live opponent, after loop 400:

| Way, base | Goes one way | Goes the other way |
|---|---|---|
| P1 to P6, bottom | `sweep-c2-bot` 7748 | `sweep-rank-p1-bot` 5747 |
| P1 to P6, top | `sweep-rank-p1-top` 5747 | `sweep-c2-top` 7739 |
| P3 to P2, top | `sweep-rank-ghost-p3-top` 1058 and 2880 | `sweep-rank-p3-top` 695 and 1665 |
| P3 to P6, top | `sweep-rank-ghost-p3-top` 1786 | `sweep-rank-p3-top` 1060 |
| P3 to P7, top | `sweep-rank-ghost-p3-top` 4943 and 6763 | `sweep-rank-p3-top` 2635 and 3485 |

So no rule that knows only the place can be right on these walks. What that leaves of three chunks:

| Chunk | Wrong walks | Of them doubtful | Nearest clean start to a wrong one |
|---|---|---|---|
| R, P1 to P6 | 9 | 9 | 1479 fp |
| P0 to P3 | 24 | 24 | 0 to 225 fp for three of them (exact there), 2176 fp or more for the others |
| S, out of P3 from the left, with I's three walks | 8 | 8 | more than 7600 fp |

*R is two faults.* Six walks: SC2 goes right round P1, the script left. SC2's tipping point lies between -2846 and -2246 fp from P1's centre in `sweep-c2-top`, between -3477 and -2693 in `sweep-c3-top`, and beyond -3033 in `sweep-rank-p1-top`: another one in each launch. Three walks, 1 fp: SC2 steers for P1's lower right corner + (0, -1280), the script for (251, -1256). `sweep-c3-bot` shows both, the first at loop 1933, the second at 2915. Five corners lie on one circle there, P1's and four of the geyser, as at P0's upper left corner (chunk I). So within one launch the mesh itself seems to have been cut anew.

No idea was tried. *Doubtful* and *clean* in this entry go by loop 400; the next entry goes further.

##### Only recordings without an opponent

*Decided 2026-12-28.* A recording in which an opponent lives is no evidence, at any loop. `path-finder.py` and `sent-on-walks.py` read only files with `opponentRemoved`, and `compare-walks.py` takes its walks from them. Of 467 files with walks 232 are left, of 8978 walks 3299.

| | With all recordings | Without an opponent |
|---|---|---|
| Wrong walks | 289 of 8978 | 86 of 3299 |
| Wrong loops | 2798 | 1107 |
| Places walks sent on start from, recorded more than once, that go different ways | 7 of 19 | none of 2 |

- Chunks R, S, P0 to P3 and K had no wrong walk left: 19 walks P1 to P6, 15 P0 to P3 and 8 P3 to P4 were all right. None of them started where the wrong ones did. Recorded again there, R, S and P0 to P3 are wrong again (next entry).
- K looked as if SC2 avoided P4's left side. Without an opponent all 8 walks P3 to P4 need that side: shut, they are lost.
- Chunk T stays: it was read off from two walks without an opponent. Only the walk it won and the one it lost had one.
- Every part of the script still wins walks or loops (`smooth=back` only since the first cause of chunk F is solved).
- *Not checked:* how far the settled rules (step, braking, push, corner points) and the ten small rules the game code had until 2026-12-28 rest on such recordings. Their counts above include them.

##### The 1 fp walks: three of four solved, by taking exceptions out

*Found 2026-12-28.* Four walks were wrong by 1 fp on one loop. They were expected to be one way of rounding; they are three faults, and two of them were exceptions of ours.

- **A slow worker near its point turns at once like any other.** `side-7w-p1-bot-a` 76, loop 37, and `pick-p7-s0-bot-a` 78, loop 18: 40 fp per loop, 1536 and 1511 fp left after the step. We asked "slow?" before "near?". Of 9926 different slow steps two tell the orders apart near a point, and both want this one.
- **A step longer than 720 fp is cut back, pushed or not.** `gather-24w-p0-long-bot-b` 247, loop 20: P2 pushes the step to (587, 417), 720.04 long. Chunk L's cut makes it (586, 416), which is SC2's step. The script cut only steps that were not pushed, and rounded 720.04 to 720 before asking whether it was too long.
- *Open, set aside:* `like-for-like-24w` 3806, loop 5. P2's corner point on the bottom base lies at (1280, 906) from the corner, not 905: 10 steps or more fit only 906, none only 905. P2's on the top base and P7's on both have 905. The edge runs at 45 degrees, the unit vector is 2896 both ways and 1280 times that is 905.0 exactly, so rounding does not make the difference. Two ideas, rows 41 and 42. `path-finder-facts.py`, "points", holds the four places.

Won 3, lost 0.

##### Recorded again without an opponent: R, S and P0 to P3 are real, and SC2 does not contradict itself

*Found 2026-12-28*, on the first 219 files of #899 in `profiler/noenemy/` (72 of priority 1, the others of priority 2, which was still being recorded). The three scripts do not read that folder yet, so these walks are not in the 3299.

- **SC2 goes the same way every time.** 522 places of workers sent on (same place, speed, target and base) are recorded in two files or more. None goes two ways. Place, speed and target are enough for a rule.
- *The contradictions came from the opponent.* Of 1428 such places that are in the old files as well, 18 differ there by more than 2 fp: P1 to P6 3, P0 to P3 6, out of P3 9. Among them are the places of the entry "the recordings contradict each other".
- **The faults are real all the same.** The entry above took R, S and P0 to P3 for gone, because no clean walk was wrong. No clean walk had started there. Now they have, and the script is wrong again: P0 to P3 18 walks, P1 to P6 8, out of P3 to P7 18 and to P1 1. Of these 19, 17 are chunk F (12 of them cut off after three steps, so only 1 or 2 fp off) and 2 are S.
- *K shrinks to one walk:* P3 to P4 27 right, 1 wrong (`corner-s1-top-a` 98).
- On the 72 files of priority 1: 65 of 1441 walks wrong, 215 loops; under one order 2 of 222, both to P3 past P4.

**P0 to P3 and most of R are the fault of G1: which way round.** SC2 goes left or right round the patch it leaves, with one clean tipping point for each base. Starts below the patch, counted from its centre, in fp along x:

| Way, base | SC2 goes left up to | goes right from | Left way shorter by, script's measure, at these two |
|---|---|---|---|
| P0 to P3, top | -4773 | -4658 | 1624, 1396 |
| P0 to P3, bottom | -4444 | -4247 | 1069, 737 |
| P1 to P6, top | -2846 | -2693 | 863, 429 |
| P1 to P6, bottom | -3181 | -3031 | 928, 590 |

The script changes over where the difference is 0. SC2 leaves the left way earlier in all four cases, as in G1, where the way left of P2 is dearer for SC2 as well. The bases are mirror images but tip at different places, so what SC2 compares depends on how the mesh is cut, not on the ground alone. No single surcharge fits: 1396 to 1624 and 737 to 1069 do not meet.

*Measured again on these starts, none fits all four:* path pulled tight, the same pushed off, middles of the edges, centres of the triangles (row 6). The middles tip in the right gap for P0 to P3 on the bottom base only. *Failed ideas:* 35, 36, and 6, 11 and 12 again.

*In the script (2026-12-28): the ordinary A\*.* Until now a triangle was done as soon as a neighbour had seen it, so a worse way to it could win. Now it is done when its first way comes up, as in any A\*. On the 3299 walks: won 0, lost 0, 16 wrong loops more, 8 each in `like-for-like-24w-run2` 3985 and 4537 (P6 to P5, chunk F, wrong before as well). On the new recordings: won 5 (P0 to P3 4, P3 to P1 1), lost 1, `sweep-rank-ghost-p3-bot-a` 7251, P3 to P6. So P0 to P3 has 14 wrong walks left.

*Where a new idea could start.* For three of the four tipping points a surcharge of 737 to 863 fp on the left way would do, as it would for P4 to P6 on the bottom base (836 to 945); P0 to P3 on the top base (1396 to 1624) and P4 and P5 to P6 there (2218 and more) need more. It is always the left way and mostly the top base that is dearer for SC2 than for us. A surcharge is no rule (row 4), but the mesh or the measure has to give these numbers.

##### Why SC2 never goes in by P7's left side: the triangle there has its middle on the side

*Solved 2026-12-28 (chunk U, row 3; the first cause of chunk F).* Two things about the target patch, the same for all patches and both bases, without a number:

1. **A corner of the target that lies on the side of a patch made earlier is left out of the mesh.** Made earlier: SC2's order, by the unit numbers, top P3 P2 P4 P1 P6 P7 P5 P0, bottom P3 P1 P0 P4 P5 P2 P6 P7, the same in all 464 recordings looked at. It concerns P7 (130, 164), P5 (130, 165), P0 (126, 166) and P6 (131, 160) and (131, 161).
2. **A triangle whose middle (the mean of its corners) lies exactly on the target's side cannot be walked through.**

Without its corner, P7 has one triangle across its left side: P7's lower left corner and both ends of P4's lower side. Its middle has x = 130, which is P7's side to the fp. The same holds at P5 and at P0. At P6 two corners are left out; the two triangles of the gap between P1 and P2 have their middles 1/3 tile inside and outside P6, so they stay open, and SC2 does walk in there. P4's corners stay, because P4 was made before P5 and P7; SC2 uses P4's left side. So one question, whose triangle is it, gives what looked like a different rule for each patch.

| Clean walks, 9280 (3299 and the 240 new files) | Wrong | Loops | Won / lost |
|---|---|---|---|
| Before | 260 | 2977 | |
| Corner left out | 255 | 2935 | 5 / 0 |
| Middle on the side alone | 260 | 2977 | 0 / 0 |
| Both | 200 | 1938 | 62 / 2 |

Of the 3299: 86 wrong before, 71 now, won 16, lost 1; 1123 wrong loops before, 754 now. All 26 wrong walks from P0 to P7 on the top base are right.

*Lost:* `like-for-like-24w-run2` 4541, P3 to P0, 7 of 19 loops: SC2 goes straight in by P0's right side, along P3's lower side. **It speaks against the rule at P0**; 40 more starts say the same since ("P0's right side is open" below). `sweep-rank-ghost-p3-top-a` 6763, P3 to P7, goes the other way round P3 (chunk S).

*How far it is shown:* P7 by 57 walks on both bases, P5 by two walks (26 loops), P6 by hundreds. At P0 it is wrong.

*Tried beside it, won / lost:* corners on the side of any patch, not only of an earlier one: 5 / 4 without the second point, 72 / 67 with it. Corners of every footprint left out, not only the target's: 62 / 944; except those on the target's own side: 47 / 495. So obstacles keep all their corners.

*Why it took so long.* Row 3 was given up on 2026-12-27 because its mild form lost one walk, `sweep-rank-p2-bot` 525, recorded with a live opponent; and its other form shut every triangle across the side, which loses 606 walks at P6.

*Left of chunk F:* the cut between P2 and P7 on the bottom base; solved in the next entry.

##### How SC2 cuts the mesh: corner by corner, in the order it made the footprints

*Solved 2026-12-28 (chunk I, with the second cause of chunk F; row 13).* Where four or more corners lie on one circle, a mesh can be cut in more than one way. SC2's cuts are those of a mesh built corner by corner, when a new corner that lies exactly on the circle of a triangle leaves that triangle as it is. So of the corners on a circle the one that came last is cut off by itself. In the script: every corner counts as if it lay a trace outside its circle, the later it came the more. The order:

1. **The footprints in the order SC2 made them**, by unit number, the same in the six clean recordings `like-for-like-*` (their rows `others` hold the geysers): top P3 P2 P4 P1 G0 P6 P7 P5 G1 P0 nexus, bottom P3 P1 P0 P4 G0 P5 P2 P6 G1 P7 nexus. G0 is the geyser at (121.5, 166.5), G1 the one at (131.5, 156.5).
2. **The corners of one footprint in the order of SC2's own data** (`FootprintData.xml`, `Shape/Offsets`). Patch: lower left, upper left, upper right, lower right on the map. That order was worked out from the walks first and then found in the file.
3. **The ground's edge after P3, clockwise on the map.** This is the thin part: two places tell, one on each base, both behind P3, and there were two yes-or-no choices to make.

| Place, corners as on the top base | SC2, top | SC2, bottom | Lost with the other cut, top / bottom |
|---|---|---|---|
| P2 and P7, on the way to P7 | P7SW–P2NE | P7SW–P2NE | 45 / 67 |
| Inside P4, on the way to P4 | P4NW–P7NW | P4SW–P5SE | 4 / 4 |
| Nexus and P1 | N(127, 160.5)–P1SW | N(127, 158.5)–P1NW | 4 / 2 |
| P0 and G0 | no edge from P0 to (122.5, 166) | that edge | 9 / 6 |
| P3 and the ground's edge | (122, 173)–P3NE | P3NW–(130, 173) | 9 / 9 (gives point 3) |

G0 was made before P0 on the top base and after it on the bottom one: that is why the two differ. "Upper left to lower right on the map" was right by chance at all these places but P2 and P7, bottom.

| All 9280 clean walks | Wrong | Loops | Won / lost |
|---|---|---|---|
| Before | 200 | 1938 | |
| Order of footprints and corners, the ground first | 133 | 1113 | 97 / 30 |
| The ground after the footprints, clockwise | 124 | 1086 | 97 / 21 |
| The ground after them, anticlockwise | 142 | 1140 | 97 / 39 |

Of the 3299: 71 wrong before, 53 now, won 24, lost 6; 754 wrong loops before, 563 now. **No walk from P0, P3, P4 or P5 to P7 is wrong any more on the bottom base; chunk F is closed.**

*Lost, all 21 on the way to P6, all because the worker goes the other way round (G1):* old files `p2p-rest-p7-p6-bot` 46, `like-for-like-24w` 3768, 4141, 4275 and 4361, `like-for-like-36w` 7099; new files `sweep-c2-bot-a` 9258, `sweep-c2-top-a` 10556, `sweep-c3-top-a` 514, 1716 and 2915, `side-5w-p7-bot-a` 82, `side-8w-p4-bot-a` 81, `corner-s1-bot-a` 90, `corner-s2-bot-a` 89, `corner-s3-bot-a` 90, `start-12w-bot-a` 40, `gather-36w-p0-long-bot-a` 276, 359, 634 and 735.

*What speaks against it.* The gap between P1 and P2, on the way to P6, bottom base: cut the other way by hand, 2 walks fewer are wrong (122) and 274 loops fewer. No point tells there, only the way taken. In the map's own directions, patches, order and corners round that gap are the same on both bases, so no order of building can cut it differently; more likely the cut makes up for the wrong measure of length. *Not decided:* G1 and P1, one walk each way.

*Why it failed before (row 13).* 144 orders were tried, of patches and corners, against a list of 12 cuts, half of them read off from the ways to P6 and with a live opponent. The geysers' place in the order was not known.

*The measures of length once more on this mesh (row 6).* The places where the four tipping points were read off are cut otherwise now. 30 forms on 595 walks with a choice and every third of the others. One is better than the script: **measured to the place where the straight line from the last point to the target meets the next edge: 28 won, 10 lost.** On all walks it is 28 / 21, so it is no rule either.

##### G1 on the mesh as it is now: the measure is wrong by a constant, not by its shape

*2026-12-28, open.* Every clean place where SC2 chose a side on the way to P6, on the mesh of chunk I. The number is how much longer the way left round P2 and in by the gap at P1 is than the way between P2 and P7, in fp, by the script's own measure (nearest point of each edge, then the centre). The script goes left below 0:

| From, base | SC2 goes left up to | SC2 goes right from | Places |
|---|---|---|---|
| P4, top | -1188 | -1039 | 26 |
| P5, top | -2626 | -1039 | 13 |
| P7, top | never | -64 | 19 |
| P4, bottom | -1930 | -1668 | 21 |
| P5, bottom | -2236 | never | 9 |
| P7, bottom | never | -1247 | 11 |
| P2, bottom | -3627 | -2297 | 4, **against it** |

**One limit for each base fits all 99 places from P4, P5 and P7:** between -1188 and -1039 on the top base, between -1930 and -1668 on the bottom one. So the measure changes from place to place as SC2's does, and is wrong by a constant. A constant comes from a stretch that all these ways share: the gap between P1 and P2 with the way into P6, or the way round between P2 and P7. The two bases differ there by one cut only, in the gap. P2 does not fit; its starts lie above P2, so part of the way is another one. No number is taken from this: a constant put in by hand is no rule.

*P0 and P1:* the four tipping points on this mesh are, left up to / right from: P0 to P3 top -1625 / -1397, bottom -893 / -561; P1 to P6 top -1746 / -1322, bottom +199 / +537. Three of the four lie inside a triangle of the mesh, one (P0 to P3, bottom) on an edge.

##### One triangle holds the target: the right one

*2026-12-28, in the script (part `one`).* The centres of P4 and P6 lie on an upright edge of the mesh, so two triangles hold them. The script ended its search in either; SC2 ends it in one. Each of the two alone, exact walks won / lost:

| Target | Only the left triangle | Only the right triangle |
|---|---|---|
| P4, top | 1 / 0 | 3 / 0 |
| P4, bottom | 0 / 1 | 6 / 0 |
| P6, top | 0 / 8 | 13 / 0 |
| P6, bottom | 0 / 0 | 14 / 2 |

The right one is better in all four cases, by one rule for both patches and both bases. The centres of the other patches lie inside one triangle, so nothing changes there. Together 36 / 2, and 398 wrong loops fewer: 133 walks wrong, not 167.

*Lost, both P1 to P6 on the bottom base, both by the choice of way round (G1):* `sweep-c2-bot-a` 10457 and `sweep-c3-bot-a` 409. SC2 goes left round P1 there, the script right.

*What it does to G1 and K.* The measure is less wrong, not right. The way in by the inner corner less the other one, SC2 takes the first up to / the second from: P3 to P4 -1211 top, -508 bottom; P0 to P3 -1625 / -1397 and -893 / -561, as before; P1 to P6 -1096 / -671 and 849 / 1187; P4, P5 and P7 to P6 -538 / -389 and -1280 / -1017. The table in "G1 on the mesh as it is now" holds the numbers of the day it was written.

*Tried with it:* row 47. The start in one triangle only: no walk changes.

##### Chunk S: out of P3 is a choice of way round too

*2026-12-28.* The 3 wrong walks start on the left side of P3, where the way down round P0 and the way up over P3 are nearly as long. The 4 starts on each base, by their height over P3's centre in fp:

| To | SC2 goes down round P0 | SC2 goes over P3 | Way down less way over, script |
|---|---|---|---|
| P7, top | -106, 291 | 826, 1221 | 691, 1296; 2093, 2711 |
| P6, bottom | none | -106, 292, 829, 1223 | 143, 752, 1535, 2158 |
| P1, bottom | -106, 292 | 829, 1223 | 143, 752; 1535, 2158 |

To P6 and to P1 on the bottom base the two ways differ by the same amount, and SC2 still chooses differently. So the choice is not the difference of two whole lengths: it depends on how the search goes through the triangles, the first way to a triangle closing it. The script's search does that and is right on P1's four walks, though the pure lengths are not. `path-finder-facts.py`, "out of P3", holds SC2's choice at these starts.

*So the test of chunk K asked too little:* it compared whole lengths. The forms of measure were run again, this time inside the search: seven points on the edge, four metrics, three clearances; four ways of closing triangles or edges. Better than today only by less weight on the rest of the way (rows 8 and 45) or a smaller clearance (row 43).

*What the last leg can and cannot explain.* "At least 1536 fp" says that the last leg, from the last edge to the centre, is cheaper in the script than in SC2 when it is short. The way so far up to the edge of the target's last triangle, without any last leg, way in by the inner corner less the other one; SC2 takes the first up to / the second from:

| From, to | Top | Bottom | Last leg, inner corner / other |
|---|---|---|---|
| P3 to P4 | never / 436 | never / 309 | 768 / 2415 and 640 / 1458 |
| P3 to P7, over P3 / down | -69 / 728 | -1291 / never | 1458 / 3482 |
| P1 to P6 | -406 / 18 | 2496 / 2834 | 768 / 1458 and 768 / 2415 |
| P4, P5 and P7 to P6 | 1109 / 1258 | -590 / -327 | 768 / 2415 and 768 / 1458 |
| P0 to P3 | -2931 / -2703 | -2198 / -1867 | 2763 / 1458 |

Five of the ten change over at 0, five do not, and those are off in both directions. P1 to P6 on the bottom base and P4 to P6 on the top one have the same last legs and change over 1200 fp apart or more. So the way so far is wrong as well, and no rule for the last leg alone can be right.

*Tried from the way so far on 2026-12-28 (second session):* rows 51 and 52, both failed, so G1 stays set aside.

*Set aside with G1 and K.* Next time start from the way so far, on P0 to P3 and P1 to P6: there the whole difference comes from the way round one patch, and in three of the four cases (not P1 to P6, top) the way the script finds too cheap is the one on the outer side, by the edge of the ground.

##### Chunk K: P3 to P4 is a choice of way round too

*2026-12-28, set aside with G1.* The 28 wrong walks are 28 different starts, all close together on the right side of P3 (5458 to 5625 fp right of its centre, -228 to 779 above it). SC2 goes over P5's top from all 29 clean starts there; the 29th (`sweep-map-p3-p4-bot-a` 12352) is right in the script, because from there the way over P5 is the shorter one by its measure.

- **The way below P5 is open.** One worker takes the gap between P3 and P5 (`corner-s1-bot-a` 91, P3 to P1), exactly as the script does. So nothing is shut, and row 1 cannot be the answer. SC2 goes over P5 although that is up to 1803 fp longer on the top base and 1073 fp on the bottom one.
- *Where SC2 changes over is not recorded.* The nearest start from which it goes below P5 lies under P3, 4172 fp right and 3521 fp below its centre. Between that and the starts on the right side there is nothing.
- `corner-s1-top-a` 98 is not recorded to its end: 9 steps, then the recording stops.

*One test for all these choices.* 212 clean places where SC2 takes one of two ways: P4, P5 and P7 to P6 (99), P0 to P3 (42), P1 to P6 (42), P3 to P4 (29). A right measure has to change over at 0 in every family on both bases. The way in by an inner corner less the other one, SC2 takes the first up to / the second from:

| Measure | P3 to P4 top, bottom | P0 to P3 top, bottom | P1 to P6 top, bottom | to P6 top, bottom |
|---|---|---|---|---|
| The script | -1803, -1073 | -1625 / -1397, -893 / -561 | -1746 / -1322, 199 / 537 | -1188 / -1039, -1930 / -1668 |
| Edge ends pushed off the footprints (row 44) | -2103, -1170 | -1326 / -1087, -484 / -152 | -2094 / -1756, -424 / -82 | -1698 / -1567, -2093 / -1826 |

- About 550 forms went through it: the point taken on each edge, the ends of the edge, the metric, the clearance, the direction of the search. None changes over at 0 everywhere. Of the first 350 forms 31 part every family at some value; all but four of them search forwards over shortened edges, by the nearest point or by where the line to the target crosses. The second kind is off by more than 6000 fp for P3 to P4, the first by at most 2300. So the script's kind of measure is the best one, and its error is a constant for each way, as found for P6.
- In all four families the way SC2 avoids goes in by an *inner corner*, where the target stands against a neighbour: P3's left side on P0, P4's left side under P5, P6's between P1 and P2. With pushed ends the script finds that way too cheap in all eight cases.
- No surcharge is taken from this (row 4): the eight constants differ.
- **Where SC2 changes over (recorded 2026-12-28, `p3-right-*`, both bases, no enemy).** From starts 5575 fp right of P3's centre: top base below P5 up to -549 fp from the centre's height and over P5 from -228 on; bottom base below up to -2099, over from -1948 on. So the bases differ here too, by 1400 to 1870 fp, as at P6. At -1948 the way over P5 is 3292 fp longer by the script's measure, and SC2 takes it. 10 or 11 loops of the starts from -1948 to 252 on the bottom base are wrong for that reason.

*The numbers of the script in this table and the 1803 and 1073 above are those before "One triangle holds the target"; with it they are 1211 and 508, and 19 of the 28 walks are left.*

*Failed ideas:* 43, 44, and 6, 9 and 36 once more. `path-finder-facts.py`, "over P5", holds them and the change-over. The scripts of the test: `.notes/queue/916-one-rule-round-corners/scripts/`, `lib.py`, `fam.py` and `m1.py`.

*Tried and failed:* rows 37 and 38, and 5 and 7 again (chunk U). Row 5 takes every edge out of the target and changes no walk of G1, so the constant does not come from inside P6. What is left is the gap between P1 and P2, or the way round between P2 and P7.

##### P0's right side is open: the rule about the middle is not the whole truth

*2026-12-28, set aside after three failed ideas (rows 48 to 50).* Forty starts on each base at P3's lower right corner and right side (`p3-right-*`, one trial per launch, no enemy). All 33 starts to P0 on each base end at P0's right side, from the lower side of P3 to 1201 fp above the height of its centre. The script shuts that side and goes round below, 20 starts per base.

| Side that stands against a neighbour | x | In SC2 | Seen in |
|---|---|---|---|
| P7's left, under P4 | 130 | shut | 57 walks |
| P5's right, above P4 | 130 | shut | nobody of 987 ends there; two walks pass it, exact on 21 loops only when it is shut |
| P0's right, under P3 | 126 | **open** | 66 of 66 starts |
| P3's left, above P0 | 125 | open | P0 to P3 from P0's left side, 31 walks |

- P0 and P3 on one side, P4 and P5 on the other: the same shape, turned by 180 degrees, and SC2 treats them differently. So the shape alone cannot decide.
- Keeping P0's corner (126, 166) in the mesh, or opening the triangle, both give 41 walks and lose none. It is not in the script: a rule for one patch is no rule.
- **Do not trust "won 41, lost 0" alone.** Row 48 had it and was wrong: a walk that is wrong already cannot be lost, only its loops show it.
- *What could decide:* the same shape in another mineral line. The bases at (102, 159.5) and (102, 48.5) have small and big patches in other places.

`path-finder-facts.py`, "side doors", holds the two sides.

#### Nobody comes nearer than 1024 fp to a footprint

**Settled 2026-12-25, `ClearancePush`.** When a step would end nearer than 1024 fp (0.25 tiles) to a footprint that is not the worker's target, SC2 pushes the worker out. Whole numbers only, no fitted constant:

```
(x, y) = where the cut step ends, seen from the nearest point of the footprint, both counted away from it
beside a flat side:   the coordinate across the side becomes 1024, the one along it stays
round a corner:
  near = (x, y);  far = 2 * (x, y);  while far is inside 1024: far = 2 * far
  repeat: mid = (near + far) >> 1    on each axis
          mid outside (x*x + y*y >= 1024*1024): far = mid, otherwise near = mid
  until mid is the point it would replace;   the worker ends at far
the next step starts there, with the distance really covered as its velocity
```

- **It pushes off one side after the other (found 2026-12-27, chunk G2b; `ClearancePush` and the script).** The sides are taken once round the footprint as it lies on the map: bottom, right, top, left. Each side pushes along its own length and at its corners. Only the lower left corner, where the round begins and ends, is left to the left side: the bottom side does not push there. (Until 2026-12-28 the rule said that no side pushes at the corner it shares with the side before. For the other three corners that changes nothing, at none of the 63 million places on and round a patch: whoever was pushed off a corner is far enough from it already.) So every corner is handled once, as above; but a worker beside a side and nearer than 1024 fp to its corner can be pushed off that corner first and off the side afterwards, and then loses a few fp along the side:

  | Corner on the map | Beside the left or right side | Beside the top or bottom side |
  |---|---|---|
  | Upper left | corner first (25 loops) | side only (13) |
  | Lower left | side only (19) | side only (5), corner first (1) |
  | Lower right | corner first (4) | not on record |
  | Upper right | side only (4) | not on record |

  It is the same on both bases when the map's own axes are used, which is why it looked like a difference between bases. Example, `corner-s3-b` 86, loop 11: 876 fp off the side and 265 from P7's corner, SC2 is 31 fp behind the plain push, the rule gives 31. 19 walks exact, none lost. *Not checked apart:* the placed probes (`push-placed-*`) do not hold the place that was asked for. Order: 24 orders with both corners at each side win up to 21 and lose at least 5; of six orders with one corner each this one leaves the fewest wrong loops. Only "top or bottom before left, bottom before right" is really shown.
  A corner point of the mesh is pushed off one side only, the one its edge runs back along: P7's lower left corner + (-1280, 905), not 906.
- So SC2 searches by halving, in whole fp, and keeps the last place outside. It ends 1024.0 to 1025.4 fp from the corner.
- *Evidence without an enemy:* with no push, or a push ending one place further in, `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy` and `LoneWalkTest` turn red (`break-rules.py`).
- *Evidence, older recordings:* all 5230 recorded different step ends round a corner are exact, held in `ClearancePushTest` (`profiler/corner-pushes.txt`, from `push-rest-a`, `push-alone-a`, `push-placed-a` to `-c`; `ClearancePushProfilerTest`, bottom and top base). The deepest starts 233 fp from the corner. `near` stays the step's own end while `far` doubles: moving it along is wrong on 10 of the 28 ends deeper than 512 fp.
- *On older recordings, not used to find the rule:* right on 409 of 499 different pushes with one possible aim. The aim is worked out by a script there; whether the other 90 have a wrong aim or show something else has not been checked.
- Of the 4081 recorded positions nearer than 1100 fp to a patch or the nexus (worker walking to another patch, third loop of its order or later), none is nearer than 1024.
- Only the whole-fp end of our step counts, not where the step began: 32 step ends were reached from more than one start, SC2's end was the same every time. A probe created inside 1024 fp goes to the same place as one that walks there (180 of 180). Other probes nearby change nothing.
- *In the emulator* it made 6 of the then 73 wrong loops exact, with them the walk `pick-p6-s2-bot1`, and none wrong. It matters most for workers sent on in mid-walk, who cut corners.
- *Not on record:* a step that ends inside a footprint, a push off the nexus, and two footprints at once. The emulator then does nothing, does nothing, and takes them one after the other.
- *Dead ends:* every form of position times a factor or direction times a distance, with SC2's own multiply, once or repeated: at most 5077 of 5230 right. They came close because halving gives sums of 1/2, 1/4, 1/8 ... of the place.

#### The diagonal point

**Settled, rung 1i.** Where a neighbour's corner stands on the edge of the target patch there is one more point: 906 fp beside and 906 fp past the corner, inside the target.

- *What it is.* It lies on the straight line from the neighbour's corner to the target's far corner, 1280 fp along it. That line is an edge of SC2's walking mesh through the free half of the target, a square of 1 by 1 tile. (SC2's unit vector gives 905 both ways, 1279.9 fp from the corner; moved out to 1280 that is 906, see "How the point is rounded" above.)
- *When it is used.* When the straight line to it leaves the point beside the corner on the corner's side. That point is not needed then. The two are in line when the line passes the corner at 1280 * cos 22.5 = 1182.6 fp. Recorded: beside at 1179.3 and less, diagonal at 1186.0 and more, on both bases.
- *Where it exists.* P0's corner for P3, P4's for P5: always. P7's for P4: on the top base only. The square on P4 has a fourth corner standing on it, P5's, so the mesh can be cut either way there. On both bases SC2's cut runs from upper left to lower right on the map. On the top base that is the edge from P7's corner; on the bottom base it is the other one, and P7's corner has no diagonal point.
- The direction of the cut rests on one square on each of two bases. Another map may show more.
- Dead ends: patch creation order (tags); a full octagon round every corner (past P2 to P6 nine starts would then take a diagonal point and do not).

Evidence: `lone-s30-p4-b` and six walks among several workers became exact on every loop, and the recordings `corner-s1-a` to `corner-s3-c`, made to test this rule with starts on both sides of the limit, follow it.

A lone worker can have more than one stable cycle: on P0, bottom base, it settles at 105 loops from SC2's recorded deposit point and at 107 from the EM's spawn point. Compare cycles only from a recorded SC2 position.

---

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

## 15b. Auto-Mining Patch Selection — measured in SC2 (#840)

§0 "Auto-mining contention" has the rules on one page and what the EM does today; the rules are in the emulator with the exceptions named there. This section holds the evidence, in the order it was gathered, so later passes correct earlier ones; each correction is marked where it applies. `docs/benchmarks/sc2-patch-selection-history.md` holds the earlier work that this replaced (home patches, per-trip selection, the first target-selection rules), none of it current.

**Which version of a recording.** `sustained-order-16w-run1.json` was made three times under one name, and every loop number and count of it in this section belongs to an older version. Look the rows up in git, not in the file of today:

| Version | Base | Changes of patch | Cited in |
|---|---|---|---|
| `b59521a3` (2026-12-12) | top | 49 | Findings 1 to 4, all passes, loops 3466, 3492, 3494, 3640, 3927, 3973, 3991 (#855) |
| `5fd6b05b` (2026-12-13) | bottom | 58 | "Dock-face variation", loops 3502, 3519, 3887, 3906 |
| `58250703` (2026-12-23, today's file, no opponent) | bottom | 64 | `ArrivalDecisionTest`, `RecordedWalkReplayTest` |

`git show b59521a3:quarkmind-sc2/src/test/resources/profiler/sustained-order-16w-run1.json` prints one. The other recordings made again on 2026-12-23 are the six `like-for-like-*` run 1 and 2 and `order-trace-16w-dockface`.

### Evidence without an enemy: what of this section holds

The counts in the rest of §15b come from recordings with a live enemy, except where a line says otherwise. They show how the rules were found and prove nothing. The set-ups were recorded again without an enemy on 2026-12-28, on both bases (`profiler/noenemy/`). What was counted there:

| Finding below | Without an enemy | Held by |
|---|---|---|
| Finding 1: a target changes only at the dock of the patch the worker walks to | Holds, 7178 of 7178 | `RecordingScriptsTest#sc2DecidesAsWritten` |
| Finding 2: only when another worker is there, and it shows on the next loop | Holds, 7159 of 7178; the other 19 one loop later | the same |
| 24 or fewer left stays, 26 or more leaves; 3 workers against none leaves earlier | Holds, with 25 as the limit at the worker's own turn (§0 "Stay or leave") | the same, `ArrivalDecisionTest#emDecisionMatchesSC2ArrivalsWithoutAnEnemy` |
| At exactly 25 the unit list decides | Holds, 140 of 147, in the other 7 no patch is acceptable. It is no rule of its own: the list says whose turn is first | the same |
| Two or more at the dock: always leaves | **Only when another patch has fewer**, at the dock and sent there: 2924 of 2925 | the same |
| The next trip goes to the patch mined last | Holds, 15648 of 15648 | the same |
| A harvest that is broken off keeps nothing | Holds, 20 of 20 | the same |
| Which patch it goes to: nearest by whole number, clear before blocked, not mined just before, scan of the map | Holds in the sweeps, no case against it (2920 choices). Empty dock first: 292 of 293 at its own turn | the same as the first line; where the emulator differs stands in `arrival-differences-noenemy.txt` |
| At one position the pick changes between launches | **Not seen**, 0 of 38 positions (`sweep-mix`) | no test |
| Removing a building sets that off | **Top base only**, 11 of 24 removals; bottom base 0 of 24 | no test |
| SC2's path distance switches between 7.081 and 7.111 | Holds, top base | no test |
| Dock-face variation, pickup positions, routes round obstacles, place of dropping | Not recorded again | no test |

### VERIFIED — patch retargeting mechanism (SC2 order-tag recordings, 2026-12-12, #840)

**This subsection is the authority for §15b, as far as the table above confirms it.** Everything in it is read directly from SC2's own per-loop unit orders (`orders[0].ability` + `orders[0].targetUnitTag`), not inferred from positions, headings or walk distances. It replaces every position-derived account, including those in the history file.

Recorders: `HarvestGatherOrderTraceProfilerTest` (debug-create N probes, one `HARVEST_GATHER` to a single patch, recorded from the command loop) and `SustainedMiningOrderTraceProfilerTest` (playbook production flow, same scenario as `mineral-16w`). "At dock" below means the probe's position is on the Minkowski rectangle of the patch its order currently targets (patch footprint 2×1 expanded by probe radius 0.375 — gap 0.000u). Patch indices are by town-hall distance, top base: p0 (125.0,165.5), p1 (131.0,159.5), p2 (131.0,161.5), p3 (126.0,166.5), p4 (130.0,164.5), p5 (129.0,165.5), p6 (132.0,160.5), p7 (131.0,163.5).

**Finding 1 — Every retarget happens at the dock of the patch the worker was targeting. None at source, none mid-walk.**

N probes all sent to p0 (`gate1-{N}w-p0-run1.json`), first trip only:

| N | Accepted at p0 dock (never retargeted) | Retargeted AT p0 dock | Retargeted at source / mid-walk |
|---|---|---|---|
| 2 | 1 | 1 | 0 |
| 3 | 1 | 2 | 0 |
| 4 | 1 | 3 | 0 |
| 5 | 1 | 4 | 0 |
| 8 | 1 | 7 | 0 |
| 9 | 2 (second one queues, waits 28 loops) | 7 | 0 |
| 12 | 2 | 10 | 0 |
| 16 | 2 | 14 | 0 |

Every probe's order stays on p0 for the whole walk. Each retargeted probe decelerates normally onto p0's south face (last step 0.056 u/loop, gap 0.000u), and its order target changes on the loop after arrival (measured with the round outline, see below); it is already accelerating toward the new patch on the next loop. There is no waiting period before the retarget.

**Group command gives the same result.** The rows above send N single-unit commands on one loop. Sending ONE `ActionRawUnitCommand` carrying all N unit tags (what "select N probes, right-click a mineral" produces — `GroupHarvestGatherOrderTraceProfilerTest`, `group-{5,8}w-p0-run1.json`) behaves identically: all N orders target p0, the first arrival keeps it, the other 4 (N=5) / 7 (N=8) are retargeted at p0's dock at the same loops and positions as the single-unit runs, 0 at source. 8 probes again end one per patch on all 8.

**Dock position on arrival (before any retarget) — each probe has its own, on the straight line from where it started to the patch centre.** 5 probes to p0 (centre (125.0,165.5), footprint south edge y=165.000), `group-5w-p0` and `gate1-5w-p0` identical:

| Start | Arrives | Dock position | Below footprint S edge | Line start→centre at that y | Lateral error | Outcome |
|---|---|---|---|---|---|---|
| (126.848,162.055) | +30 | (125.463,164.639) | 0.361 | x=125.462 | +0.001 | keeps p0 |
| (126.110,161.753) | +32 | (125.253,164.656) | 0.344 | x=125.250 | +0.003 | → p3 |
| (126.848,161.367) | +33 | (125.385,164.644) | 0.356 | x=125.383 | +0.003 | → p5 |
| (127.223,160.617) | +39 | (125.394,164.641) | 0.359 | x=125.391 | +0.003 | → p4 or p7 |
| (127.537,161.367) | +39 | (125.534,164.630) | 0.370 | x=125.534 | +0.000 | → p7 or p4 |

The 8-probe run gives the same: all 8 dock points lie within 0.003u of the start→centre line, 0.344–0.370u below the footprint edge, spread over x=125.25–125.65. The probes do not converge on one dock point and do not queue behind each other; each walks its own straight line to p0's centre, stops at the footprint edge plus 0.344–0.370u, and is retargeted from that exact point. The two probes arriving on loop +39 swap targets (p4/p7) between runs. **The stop depth is the Minkowski boundary (footprint + probe radius 0.375) crossed in discrete steps.** In all 24 arrivals checked (`group-8w-p0`, `gate1-16w-p0`) the probe is outside 0.375u on the loop before arrival (depth 0.376–0.417) and inside on the arrival loop (0.344–0.373), having moved one decelerating step of 0.010–0.074u. It stops on the first loop it is inside the boundary — the dock point is the first per-loop position on the start→centre line that lies within the Minkowski rectangle, not the exact intersection. The 0.344–0.370u spread is that one-step overshoot, and the 0.353 and 0.365 "dock radius" values at the end of §15b fall inside that range (the p7 value of 0.234 there does not, and is not explained by this).

Over the full recordings (first trip and all later trips): 27/27 retargets in `gate1-16w-p0`, and 49/49 retargets in production-flow `sustained-order-16w`, occur at gap 0.000u from the old target. Zero retargets occur at the deposit point or anywhere along a walk.

**Finding 2 — A retarget only happens on arrival at a dock where another worker is already standing. Arriving at an occupied dock does not always retarget.**

In `sustained-order-16w` (23 probes on 8 patches, 1100 loops): 197 arrivals at a dock with another worker already there → 49 retargeted (on the next loop with the round outline, see below), 148 stayed and queued. No retarget was observed at an unoccupied dock, and none later than 3 loops after arrival. In `gate1-16w-p0` the three workers that ended on p3 each arrive at an occupied dock on every trip for ~1000 loops, wait ~17 loops each time, and are never retargeted.

**What decides stay or leave** with one worker at the dock is the loops remaining on that worker's harvest and whether an acceptable patch exists: "Stay vs leave with exactly one worker at the dock — rule from loops remaining" and "Pre-occupied runs" below.

**Stay vs retarget by how many workers are already at the dock (counted 2026-12-12 from existing order-tag recordings).** Per arrival at a dock; "at the dock" = gather order targeting that patch, not carrying, within 0.02u of the patch's Minkowski outline; "retargeted" = order target changes within the next 3 loops.

| Recording | 0 at dock: stay / retarget | 1 at dock: stay / retarget | 2+ at dock: stay / retarget |
|---|---|---|---|
| `sustained-order-16w` | 37 / 0 | 160 / 41 | 0 / 8 |
| `gate1-9w-p0` | 76 / 0 | 1 / 4 | 0 / 3 |
| `gate1-12w-p0` | 90 / 0 | 11 / 4 | 0 / 6 |
| `gate1-16w-p0` | 141 / 0 | 56 / 14 | 0 / 13 |
| **Total** | **344 / 0** | **228 / 63** | **0 / 30** |

- Two or more workers already at the dock: the arrival is always retargeted here (30 of 30); over the recordings of that time it leaves in 140 of 142 (below). Not so with 24 and 36 workers, see the table above.
- Exactly one already there: stays in 228, retargeted in 63. What separates them is measured below.
- Unoccupied dock: never retargeted.

**The new target is often an occupied dock.** Of the 93 retargets above, 51 went to a patch with nobody at its dock and 42 to a patch with at least one worker at its dock (35 when no other dock was empty, 7 although an empty dock existed). By workers at the new dock, for arrivals with 1 already there: 0 → 28, 1 → 34, 2 → 1; for arrivals with 2+ already there: 0 → 23, 1 → 7. So SC2 does not restrict the new target to free patches. How it chooses is under "Target pick" below.

**Repeated launches (2026-12-12, `repeat-8w-p0-{a..e}`).** The same scenario retargets on the same loops and hands out the same set of patches on each loop in every launch on a base. Two probes that arrive on the same loop can swap patches between launches. The first attempts at a target-selection rule, which this and the single-probe runs (`pick-*`) were made for, are in the history file.

**Never to a busier patch (2026-12-12). Withdrawn 2026-12-29: not a rule of SC2, see the dead ends; most of these recordings had a live enemy or no check for one.** Over all 374 retargets at a dock in the order-tag recordings, counting for each patch the other workers targeting it plus those carrying back from it: the new patch has fewer workers than the old one (old count includes the retargeting worker) in 360, the same number in 14, and more in 0.

**Stay vs leave with exactly one worker at the dock — rule from loops remaining (2026-12-12, second pass; existing recordings only).** All order-tag recordings (`gate1`, `group`, `side`, `repeat`, `pick`, `sustained`), read per arrival.

Definitions used here (two of them correct the ones above):

- **Arrival loop A** = the first loop the worker is within 0.375u of the footprint of the patch its order targets (footprint 2×1; so the outline has **rounded corners**, not the square-cornered 1.375 × 0.875 rectangle). With this outline the order change of every retarget appears on loop A+1: **374 of 374**. With the square-cornered rectangle 39 of the 374 appear 2–4 loops after "arrival", all of them corner approaches. The worker is still moving on loop A (its last decelerating step), so a retargeted worker never comes to rest (one counter-example in the controlled runs, `p3rot-q25-f`, under "Pre-occupied runs", seventh pass).
- **At the dock** = gather order on that patch, not carrying, has arrived (as above) on an earlier loop and not left.
- **Loops remaining** = the loop the occupant's `carrying` turns on, minus A. A worker whose carry comes 46 loops after its own arrival loop did not wait (1307 harvests; none is shorter than 46). A worker that queued carries 46 loops after the previous harvester's carry turned on (184 of 184 where a previous carry falls inside its wait; 25 longer harvests have no such carry — the worker ahead left instead — and were not examined).
- **Claimed patch** = a worker that was retargeted on its current trip is walking to it and has not arrived.
- **Acceptable patch** = not claimed, and either nobody at its dock or exactly one worker there with 24 or fewer loops remaining. Workers walking to a patch on an ordinary trip (not retargeted) and workers carrying back from it do not make it unacceptable.

**Read with the SC2 timed-arrival runs further down:** 24 or fewer stays and 26 or more leaves in every controlled run; exactly 25 goes either way whatever the occupant's history (27 stays, 28 leaves in controlled runs), and where SC2's unit list was recorded its order on the arrival loop separates all 24 (eighth and ninth pass under "Pre-occupied runs"). So the "25 or more" in the rule and table below reads "26 or more", with 25 as its own case. At 24 or fewer the arrival still leaves when its own patch has 3 workers and some patch has none (4 against 1 stays). Exceptions 1–3 below are that 25 case, not exceptions to a clean rule.

**The rule, as far as the recordings determine it:** an arrival that finds exactly one worker at the dock stays if that worker has 24 or fewer loops remaining. With 25 or more remaining it leaves if an acceptable patch exists, and it always goes to an acceptable patch; if none exists it stays.

416 arrivals with exactly one worker already at the dock (workers arriving on the same loop are counted separately below):

| Case | Stay | Leave |
|---|---|---|
| Occupant has 24 or fewer loops remaining | 173 | 0 |
| 25 or more remaining, an acceptable patch exists | 3 | 220 |
| 25 or more remaining, no acceptable patch | 19 | 1 |

412 of 416 follow the rule. This is **a rule with four individually described exceptions, one of which is not explained** — not yet a rule to implement.

- **The patch moved to is acceptable in 220 of 221 leaves**: nobody at its dock in 188, a single worker with 24 or fewer loops remaining in 32 (remaining 1–24; four cases at exactly 24, none above).
- **The 19 stays with no acceptable patch**, each checked: in 6 no other patch has an empty dock or a single worker with 24 or fewer remaining; in 13 the only such patches are claimed. `gate1-9w-p0` loop 90 is the clearest: occupant has 28 remaining, all seven other patches have an empty dock and one retargeted worker walking to each → stays. The same arrival in `gate1-8w-p0` (same loop, same 28 remaining, p6 with nobody) leaves to p6. In `sustained-order-16w` loop 3494 the arrival stays (31 remaining) although p0 has a single unclaimed worker with 25 remaining; unclaimed single-worker patches with 27 remaining are passed over in four more stays. A patch with two at its dock is passed over even when its harvester is nearly done (`gate1-16w-p0` loop 133: other docks at 4, 13 and 22 remaining, each with a second worker waiting → stays).
- **Where the threshold sits:** stays reach 24 remaining (`sustained`, `gate1`; one arrival at exactly 24, the next at 22), leaves start at 25 (`gate1-16w-p0` loop 253: occupant arrived at an idle p4 on loop 232, carry on at 278, arrival on 253 → leaves to p5). On the target side the same number appears: accepted at 24 (4), refused at 25 (1).
- **Exceptions 1–3 — three stays at exactly 25 remaining with an acceptable patch available, all with an occupant that had queued** (`sustained-order-16w`): loop 3466 W3 at p4 (p0 has an empty dock, unclaimed); loop 3927 W20 at p2 (p1 has one worker with 1 remaining; p4 and p7 with 24); loop 3973 W19 at p2 (p1 with 13 remaining; p4 and p7 with 24). In all three the previous harvester's carry turned on exactly 21 loops before the arrival. The only leave at 25 remaining (`gate1-16w-p0` loop 253 above) has an occupant that arrived at an idle patch 21 loops earlier. **Giving a queued occupant one extra loop (stay at 25 or fewer) makes all three follow the rule and breaks no other arrival** — but it is fitted to these three and is not verified. There is no queued-occupant arrival at 26 remaining, and only one at 27 (no acceptable patch, so it decides nothing).
- **Exception 4 — one leave to a patch with two at its dock** (`sustained-order-16w` loop 3640, W20 at p1, 35 remaining → p6). p6's harvester (W7) turns carrying on loop 3641, the same loop W20's order changes, and W9 is waiting behind it. No other patch was acceptable. Not explained; it is the only arrival in the set where a harvest ends on the decision loop with a worker waiting.
- **Arrival during the previous harvester's 8-loop pause** (it is carrying and still standing at the dock): with nobody else at the dock the arrival stays in 97 of 97, at every point of the pause (0–7 loops in). A worker in its pause does not count as an occupant. When a queued worker has just taken over as well (10 arrivals), the one-occupant rule above applies to that worker: 8 leave, 2 stay with no acceptable patch. More generally an arrival at a dock with no other gathering worker stays in 1475 of 1475.
- **Not scored as arrivals:** two workers reaching an empty dock on the same loop — one stays and one leaves in 13 of 13 pairs (and one of three in the single triple). When two arrive on the same loop at a dock that already holds one harvester (all with 33 or more remaining), both leave in 55 of 56 pairs; the exception is `gate1-12w-p0` loop 85, where one of the two stays.
- **Bases, not pooled:** every stay above is from the top base (`sustained`, `gate1`). The bottom-base recordings contribute 82 arrivals, all with 25 or more remaining and an acceptable patch, all leaves (82 of 82). The stay branch had no bottom-base evidence then; it has since 2026-12-28.
- **Two or more at the dock — #848, all recordings (2026-12-13).** With the corrected arrival definition, an arrival that finds two or more at the dock (counting same-loop arrivals) leaves in 189 of 191 (prior occupant present) across all order-tag recordings — old (`gate1`, `group`, `side`, `repeat`, `pick`, `sustained`: 140 of 142) and controlled (`fill-*`, `ctl-*`, `fix-*`, `four-*`, `p3rot-*`, `cal-*`, `aband-*`: 49 of 49). 3 more arrivals where all occupants are same-loop (1 stay, 2 leave). **The 25-loop gate does not apply:** 60 of the 189 leaves have the harvester (non-same-loop occupant) at ≤24 loops remaining, covering every value from 1 to 24 — leaves at 1 (3), 2 (2), 5 (1), 6 (3), 8 (2), 9 (7), 11 (3), 12 (3), 13 (1), 14 (6), 15 (1), 16 (11), 17 (10), 19 (3), 20 (1), 21 (1), 24 (2). The other 129 leave at ≥25.
  - **The 2 stays (prior occupant):** (1) `cal-p3-b` loop 124: 4 at the dock, all 7 other patches either claimed (retargeted walker) or holding 1 worker with 37 lr (>24). No acceptable patch by any definition. Forced stay. (2) `gate1-12w-p0` loop 85: same-loop pair at a dock with one harvester at 33 lr. The exception documented above. One empty unclaimed patch exists at (132.0, 160.5); the other same-loop arrival takes it on loop 86.
  - **18 leaves to patches not acceptable by the one-worker definition:** in every case no acceptable patch (1-worker def) existed — all other patches were claimed, busy, or held a worker with >24 lr. In the original 142: ten go to a claimed patch (every other patch claimed too), one to a single worker with 33 remaining (`sustained-order-16w` loop 3492), one to a worker that arrived on the same loop. In the controlled runs: 6 more of the same kind, all forced. `p3rot-q25-h` loop 203 and `sustained-order-16w` loop 3991 have acceptable patches available but go to a worker with 46 lr — both targets are recently mined, which may interact with the pick at 2+ at dock; only 2 cases.
  - **Forced leaves go to a patch with the fewest workers (#895):** in 15 of 15 leaves the arrival-decision replay classifies as forced (`ArrivalDecisionTest`), SC2 picked a patch with the fewest workers on it; in 8 of them the counts differed between patches (`gate1-12w-p0`, `gate1-16w-p0`), in the other 7 they were equal.
  - **Never to a busier patch (withdrawn 2026-12-29, see the dead ends):** 189 of 189 leaves go to a patch with fewer total workers (at dock + walking + carrying) than the arrival patch. 0 to a patch with the same number. 0 to a busier patch. Consistent with the global observation (374 of 374 all retargets).
  - **The rule at 2+ at dock, as far as the recordings show:** an arrival at a dock with two or more other workers always leaves, using the standard pick rules, regardless of the harvester's loops remaining. **(Corrected 2026-12-28: only with up to 17 workers on the map.)** When no patch meets the one-worker acceptability definition, it goes to the best available anyway (closest less-busy patch). The only exception is the same-loop pair case at gate1-12w-p0 loop 85.

**Timed-arrival runs in SC2 (2026-12-12, third pass) — `DockArrivalTimingProfilerTest`, `profiler/timed-*` and `arrive-unq-p0`.** Fresh debug-created probes, one patch (p0), every other patch empty and never used. Loops left and outcome are read from each recording, not from the planned value in the file name (travel time depends on which spawn slot a probe gets, so the planned value is off by up to 11 loops).

Two probes — A harvests p0 after arriving at an idle patch, T arrives (one trial per launch, plus trial 0 of the two multi-trial runs):

| Base | Loops left on A's harvest → outcome |
|---|---|
| Top | 13 stay (`timed-unq-r24`, `-xf`), 14 stay (`-xb`), 23 stay (`-r22`), 24 stay (`-r23`), 26 leave (`-xa`), 27 leave (`-r26`, `-xc`, `-xd`) |
| Bottom | 15 stay (`-r25`), 16 stay (`arrive-unq-p0` trial 0), 21 stay (`timed-unq-a` trial 0), 24 stay (`-xe`) |

- 11 stays at 24 or fewer, 4 leaves at 26 or more, none out of place. The stay branch now has bottom-base evidence (4 stays, one at exactly 24). No run landed on 25; the only arrival at 25 behind an occupant that did not queue is still `gate1-16w-p0` loop 253 (leaves).
- Every leave goes to p3.

Three probes — A harvests, B arrives next, T arrives while B harvests and A is away (carrying back, or just delivered):

| Recording | Base | B | Loops left on B's harvest | Outcome |
|---|---|---|---|---|
| `timed-chain-r24` | Top | arrived one loop after A's carry (did not queue) | 13 | leaves → p3 |
| `timed-chain-r27` | Bottom | did not queue | 14 | leaves → p3 |
| `timed-chain-r25` | Bottom | queued behind A | 20 | leaves → p3 |
| `timed-chain-r26` | Bottom | queued behind A | 26 | leaves → p3 |
| `timed-chain-cal` trial 0 | Bottom | queued behind A | 29 | leaves → p3 |

- **With a third worker tied to the patch the arrival leaves at 13, 14 and 20 loops left.** "24 or fewer → stays" is therefore not the whole rule. In these runs p0 has three workers counting the arrival (A, B, T) and the patch moved to has none.
- This does not contradict the 173 stays above: counting the workers tied to a patch (targeting it or carrying back from it), no stay at 24 or fewer in the earlier recordings had an acceptable patch with 3 or more fewer workers than its own patch including the arrival — the largest surplus is 2 (24 arrivals). The two-probe stays here are also surplus 2 (2 against 0).
- Both follow-up questions (what makes it leave, and the queued-occupant threshold) are answered in "Pre-occupied runs" below.
- Caveat on `timed-chain-r24` (13 left): A delivered on the loop T arrived and the recorder sent A a MOVE on that same loop, so that row is not clean. `timed-chain-r27` and `-r25` are clean (A still carrying).

**Moving a probe away with a MOVE order leaves something behind (recorder artefact, and a finding).** In `arrive-unq-p0` the waiting T was moved away three loops after each arrival; the identical arrival (same position, 16 loops left) stays on trial 0 and leaves on the next 17. In `timed-unq-a` no probe is interrupted while waiting or harvesting — each is moved to its parking point only after delivering — and still trial 0 stays (21 left) while the next 14 leave at 16–27 left, alternating p3, p5, p3, p5. So a probe that has been pulled off with MOVE (while waiting, or on its ordinary walk back after a delivery) changes later decisions at the patches it was tied to. What state persists was not determined. Consequences: only the first trial after a launch is clean; one launch per trial is the only safe design; and the alternation suggests the moved probe still counts on the patch it last mined.

**Pre-occupied runs in SC2 (2026-12-12, fourth pass) — `profiler/fill-*`, `fill6-*`, `clean-*`, `ctl-*` (32 recordings).** Same recorder with `-Dtrace.fill=N` (N more probes each sent once to its own patch, never touched) and `-Dtrace.walkers=K` (K probes sent to p0 after T, still on their first walk to it when T arrives). One launch per arrival; no MOVE order is issued in any of these runs. The recorder now times arrivals from a table of measured walk times per spawn position (same position gave the same loop count every time), so the loops-left in the `q<NN>` file names is what happened; in the other names it is not. Every row below has exactly one worker at the p0 dock when T arrives.

Time boundary, every other patch holding one worker (`fill=7`):

| Occupant | Stays at (loops left) | Leaves at (loops left) |
|---|---|---|
| Arrived at an idle patch | 2, 13, 17, 20, 20, 24 | 25, 25, 26, 29, 38, 38 |
| Queued behind A first (A away carrying) | 16, 23, 24, 24 | 25, 25, 26, 31, 36, 37 |
| No acceptable patch (every other dock holds a harvester with 25 or more left) | 33, 40 | — |

- **The boundary is 24 / 25 for both kinds of occupant**, at both bases (queued: stay at 24 `fill-chain-q24`, `-q24b` bottom; leave at 25 `-q25` top, `-q25b` bottom. Not queued: stay at 24 `fill-unq-q24` bottom; leave at 25 `fill-unq-w1-b` bottom, `fill-unq-q25` top). **Corrected by the eighth pass below:** these four leaves at 25 are four outcomes of a case that goes either way. Stays at exactly 25 exist behind both kinds of occupant (queued once: `p3chain-q25-a..d`; not queued: two arrivals in recordings already made, missed here because only T's first arrival was read in each). The boundary is stay at 24, leave at 26, with 25 its own case.
- **An occupant that queued behind a worker that arrived at an idle patch gets no extra loop** (stay at 24, leave at 25, above). Still true as far as it goes: the occupant's history changes nothing at 24, 25 or 26.
- **Exactly 25 behind an occupant that queued behind a queued worker is NOT determined** (resolved as far as it can be in the eighth pass below: every kind of occupant is mixed at 25, and SC2's unit list order separates the outcomes) (fifth pass, `rot-p0-*`, `wait-p0-*`; `-Dtrace.mode=chain2`: A harvests, B queues, C queues behind B, T arrives while C harvests alone; one worker on every other patch). 24 left: stays (1). 26 left: leaves (3, both bases). **25 left: 4 stays, 5 leaves** (fifth-pass count; totals after the seventh pass are below). How long C waited does not sort them (waited 4, 6, 8, 8 → stay; 2, 8, 12, 17, 17 → leave). `rot-p0-q25` (stay) and `wait-p0-w84-2644` (leave) have the same base and identical arrival, carry and retarget loops for A, B, C and T; only the seven pre-placed miners on other patches differ, and no reading of their state (dock empty, loops left, distance of the returning miner) separates the nine runs. So the per-loop observation as recorded does not contain what decides this case.
- The three stays at exactly 25 in `sustained-order-16w` are this same situation: at loops 3927 and 3973 the arrival is a worker returning to the patch it just mined in a continuous three-worker rotation (W13, W19, W20 on p2), and at loop 3466 it is a worker coming from another patch behind an occupant in such a rotation (W0, W12, W17 on p4). They are no longer counted as exceptions to a clean rule; they are 3 more stays in the undetermined case (7 stays, 5 leaves in all).
- **Sixth pass — the observation has no field that decides it.** Four more launches (`x25-a..d`: 1 leave, 3 stays; controlled total now 7 stays, 6 leaves) with every per-unit field the API gives written each loop: all orders with progress, buffs, buff time remaining and max, weapon cooldown, active flag, shield, engaged target, plus each patch's mineral contents and the town hall's assigned-harvester count. Around the arrival loop they are identical between stays and leaves (order progress and buff times are empty for probes; no second order; minerals and harvester count equal). Also ruled out from positions: the arriving probe's last two steps and distance from the outline (the same approach, 0.0027 outside then 0.0188 inside, both stays and leaves), the positions of the arrival, the occupant and the probe walking past, the arrival loop modulo 2, 4, 8, 16 and 32, and tag order (the arrival always has the highest tag).
- One thing common to every controlled p0 run of this case and worth knowing: A, back from delivering, reaches the p0 dock 5–8 loops before T, is retargeted to p3, and is still inside p0's outline walking along it when T arrives. That is a property of p0 (carry-to-return 59 loops). It does not sort stays from leaves, but it means the controlled case is not the same picture as the old rotation stays, where nobody is passing.
- **Seventh pass — the same case on p3, with nobody passing the dock, is mixed too** (`p3rot-q25-a..j`, ten launches: `-Dtrace.mode=chain2 -Dtrace.patch=3 -Dtrace.rems=25 -Dtrace.fill=7 -Dtrace.walkers=1 -Dtrace.walkat=75`). Every launch landed on exactly 25 left behind C, which had waited 17 loops behind B. Only C and T are inside p3's outline: A, back from delivering, is still 0.36–0.79 outside it and reaches the dock 6–10 loops after T; B is carrying away 0.96–0.99 outside; the p0 miner is 0.96–1.08 outside. Top base: stay `-c`, `-d`, `-h`; leave `-i` (→ p5). Bottom base: stay `-e`, `-j`; leave `-b` (→ p5), `-f`, `-g` (→ p0). `-a` stays with no acceptable patch (every other dock holds a harvester with 26 or more left) and decides nothing. **5 stays and 4 leaves with an acceptable patch available**, so the probe walking past the p0 dock is not what makes this case mixed.
- **Controlled total at exactly 25 behind an occupant that queued behind a queued worker: 12 stays, 10 leaves** (p0 7 and 6, p3 5 and 4; top base 7 and 6, bottom 5 and 4), 15 and 10 with the three old rotation stays. Around it: 24 left stays (1 run), 26 left leaves (3 runs, p0 only), and in the old recordings 28–29 left behind a deeper chain leaves whenever an acceptable patch exists (7 of 7).
- Checked on those 22 runs as raw rows, none of it sorts stays from leaves:
  - The arriving probe's own approach — distance outside the footprint on loops A−1 and A, last step length, facing on loop A, the turn needed to face the patch centre. In `wait-p0-w84-24686` (stay) and `wait-p0-w84-2644` (leave) T's rows (position, facing, order) are identical for the 42 loops up to and including its arrival, and C's for the 29 loops since it reached the dock; A is 0.02 and B 0.2 away from where they are in the other run, and the seven other miners are at different points of their trips.
  - `p3rot-q25-e` (stay), `-f` and `-g` (leave): same base, same arrival and carry loops for A (98, 144), B (132, 190), C (173, 236) and T (211); C's rows in `-e` and `-f` are identical for 61 loops.
  - How soon A arrives after T on p3: stays 6, 8, 8, 9, 9 loops; leaves 9, 9, 10, 10.
  - The other patches: whether the nearest one is acceptable, how many are acceptable, how far the returning miner is from an empty dock (p5 seen from p0, top base: leaves with that miner 0.01, 0.29, 0.56 and 1.05 outside; stays with it 0.31, 0.57 and 1.07 outside).
  - Spawn-slot order of A, B, C and T, pair by pair (nearer the spawn point, lower x, lower y).
- Two details from those rows, recorded for the emulator's arrival handling later:
  - On a stay the arrival turns to face the patch centre on loop A+1 and does not move (13 of 13 at 25, and the stay at 24). On a leave it has already started to move on A+1 (first step 0.0095–0.0097) in 9 of the 10 leaves at 25 and all 3 at 26. In `p3rot-q25-f` it instead turns to face p3 on A+1 exactly as a staying probe does, with its order already targeting p0, and stands still on A, A+1 and A+2 — one counter-example to "a retargeted worker never comes to rest".
  - A patch whose own worker reaches its dock on the decision loop: `rot-p0-q25c` leaves to such a patch (p6, the farthest from p0; every other patch had a harvester with 28 or more left or was claimed), and in `x25-b` such a patch (p5) was the only acceptable one and the arrival stayed.
- Up to the seventh pass SC2's own unit order had not been recorded: the client library hands units over as an unordered set, and tags were always in the same order (A < B < C < the other miners < T) because the recorder gave roles by tag. Which spawn slot a tag gets does vary between launches: the new probes reuse the unit indexes of the killed starting probes (12 indexes for 11 probes), in an order that is not the same each time.
- After the seventh pass three explanations were open for exactly 25 behind an occupant that queued behind a queued worker: (1) the positions and timing of the other probes through some mechanism not yet seen; (2) SC2's internal unit order; (3) SC2's random number stream. The eighth pass was the recording designed to tell them apart.
- **Eighth pass (2026-12-13) — same positions on every launch, SC2's unit list recorded: positions do not decide exactly 25, and the list order on the arrival loop separates every recorded case.** Recorder additions (test code only): `-Dtrace.byslot=true` gives the roles by spawn slot instead of by tag, so on a given base every probe starts from the same slot on every launch; and each loop the recorder writes the order in which SC2's raw response lists the probes and this base's patches (`rawOrder` in `patchObservations`; `bySlot` and `slotOrder` at the top level). Recordings: `fix-p3-q25-a..j` (ten launches of the seventh-pass command with `-Dtrace.byslot=true`) and `p3chain-q25-a..e` (five launches of `-Dtrace.mode=chain -Dtrace.patch=3 -Dtrace.rems=25 -Dtrace.fill=7`, roles by tag: the occupant queued once).
  - **Identical positions, opposite outcomes.** All ten `fix-p3-q25` launches landed on exactly 25 left behind C with acceptable patches available (p4, p5, p6; also p7 on the bottom base). Top base, six launches: the position (4 decimals), carry flag and order target of all eleven probes are identical on every loop from the command loop to T's arrival loop. Stays `-b`, `-d`, `-g`; leaves `-f`, `-h`, `-j` (all → p5). Bottom base, four launches, identical in the same way: stays `-a`, `-e`; leaves `-c`, `-i` (→ p5). So the positions and timing of the other probes do not decide it — explanation (1) is out.
  - What does differ between those launches, and does not sort them: unit tags (with roles by slot the tags differ per launch; T's unit index is below C's in stays `-a`, `-b`, `-e`, `-g` and in leaves `-f`, `-j`, above it in stay `-d` and in leaves `-c`, `-h`, `-i`) and facing (each probe spawns with a different facing on each launch; T's facing on its arrival loop takes one of three values per base — top 1.939, 2.027, 2.031 — and 2.031 is a stay in `-b`, `-g` and a leave in `-h`, 2.027 a stay in `-d` and a leave in `-j`).
  - **An occupant that queued once is mixed too:** `p3chain-q25-a..d` stay (bottom base), `-e` leaves (top, → p0), all at exactly 25 with every other patch acceptable.
  - **An occupant that arrived at an idle patch is mixed too — in recordings already made.** Reading every arrival in the controlled recordings instead of only T's first: `wait-p0-w90-11295` loop 221 (T, retargeted away from p0, reaches p5, whose own miner arrived at the idle dock 21 loops earlier and has 25 left; nobody else near; T stays although p1, p2, p3, p4 and p7 are acceptable) and `aband-chain-q20b` loop 255 (the p6 miner, retargeted away from p6 on loop 204, reaches p0, where A arrived at the idle dock 21 loops earlier and has 25 left; it stays although p1–p7 are acceptable). Leaves in the same situation: `fill-unq-q25`, `fill-unq-w1-b`, `p3rot-q25-h` loop 224 (A, retargeted away from p3, at p5 — the same dock and base as the first stay), and `cal-p3-a`, `cal-p3-c` (calibration launches with eight more probes on their first walk to the same patch). So the earlier "25 leaves behind an occupant that arrived at an idle patch or queued once (5 of 5)" was five leaves of a mixed case.
  - **Totals at exactly 25 at this pass (the ninth pass below adds to them), one launch per arrival, with a patch to go to: 23 stays, 23 leaves** — occupant arrived at an idle patch 2 and 5; queued once 4 and 3; queued behind a queued worker 17 and 15 (p0 7 and 6, p3 10 and 9). Old recordings: 3 stays, 1 leave. Not counted: two leaves in the multi-trial `timed-unq-a` (after MOVE parking) and `p3rot-q25-a` (no acceptable patch).
  - **SC2's unit list.** The raw response lists 206–207 units. The order of the probes and patches within it is different on every loop of every recording (3309 loops, no order repeated within a recording), is never ascending by tag, and moves the mineral patches as well (the eight patches are in a different order from the loop before in 3275 of 3294 loops). A second request on the same loop returns the same order (260 of 260 loops checked), so the order belongs to the game loop, not to the request. It does not repeat between launches: on the same loop of two launches with identical positions the eight patches are never in the same order (0 of 1375 loops on the top base, 0 of 1468 on the bottom). Whether T is listed before or after the occupant flips from one loop to the next half the time (1643 of 3294).
  - **T listed before the occupant on the arrival loop → leave; listed after → stay: 15 of 15** (6 leaves, all listed before; 9 stays, all listed after; `fix-p3-q25-*` and `p3chain-q25-*`, both bases, occupant queued once or twice). On the neighbouring loops the same comparison does not sort them (A−1: listed before → 4 stays, 5 leaves; after → 5 stays, 1 leave. A+1: before → 5 and 2; after → 4 and 4). Of the 153 pairs that can be formed from T, the occupant, the worker the occupant queued behind, the eight patches and the seven other miners, on each of the loops A−2 to A+2, T-and-occupant on loop A is the only pair whose order separates all 15; the next best pair on any of those loops gets 14. For an order unrelated to the outcome the chance of 15 of 15 is 1 in 16 384.
  - One pair as raw rows — `fix-p3-q25-b` (stay) and `-h` (leave), top base, arrival loop 201 in both. Loops A−3 to A are the same in the two recordings: T at (126.5220,165.5388), (126.5032,165.5813), (126.4885,165.6147), (126.4778,165.6392), facing 2.031 throughout; the occupant standing at (126.3574,165.6335), facing 1.963. On loop A SC2 lists T 12th and the occupant 9th (counting from 0, of the 19 probes and patches) in `-b`, and T 2nd and the occupant 12th in `-h`. On A+1 in `-b` T has not moved, faces 2.078, order still p3; in `-h` T is at (126.4873,165.6387), facing 1.037, order p5.
  - **Away from 25 the list order plays no part, as far as it has been recorded.** Every arrival at a dock holding one worker in those 15 recordings (70 arrivals, any probe, any patch): 24 or fewer left → 48 stays of 48 (26 listed before the occupant, 22 after; all with acceptable patches available; the only one at exactly 24 is listed after). 28 and 30 left → 7 leaves of 7 (4 listed before, 3 after). No arrival at 24 listed before the occupant, and none at 26 or 27 at all, is in these 15 recordings (the ninth pass below records both). Without the list, exactly 24 left stays in 8 of 8 and exactly 26 left leaves in 9 of 9 (one launch per arrival, plus the one old arrival at 24), which would be very unusual if the order mattered there (1 in 256 and 1 in 512).
  - **Every controlled recording, every arrival at a dock holding one worker, one launch per arrival (at this pass):** 24 or fewer → 211 stays and 10 leaves, the ten being the "3 on its own patch, some patch has none" runs described above (the 8 clean ones, plus `timed-chain-r24` and `aband-chain-q20b`, both flagged where they are described); 26 or more → 98 leaves of 98 when an acceptable patch exists and 7 stays of 7 when none does; 25 → as above.
  - **Reading, not measured:** SC2 goes through its units in a different order on each loop and the list shows that order; an arrival handled before the occupant on that loop sees the occupant's remaining time before it is counted down for the loop, one higher than an arrival handled after it. That would make the comparison a single fixed threshold, with 25 the one value where the order inside the loop tips it. What is measured is only that the list order goes with the outcome; the API shows nothing else of SC2's internal order.
- **Ninth pass (2026-12-13) — the corners not yet recorded with the list: 17 launches, every one as the list rule says.** All with `-Dtrace.byslot=true` (same positions on every launch of a base) and the list recorded; no code change. Every launch landed on the planned loops left.
  - **An occupant that arrived at an idle patch, 25 left** (`fixunq-p3-q25-a..e`: `-Dtrace.mode=unq -Dtrace.patch=3 -Dtrace.rems=25 -Dtrace.fill=7`; A reached the idle dock 21 loops before T; five to seven other patches acceptable): T listed after A → stay (`-a`, `-e`, top base); listed before → leave to p0 (`-b`, `-c`, `-d`, bottom base). 5 of 5.
  - **p0, 25 left behind an occupant that queued behind a queued worker** (`fix-p0-q25-a..d`: the eighth-pass command with `-Dtrace.patch=0 -Dtrace.walkat=84`; p4–p7 acceptable): top base `-a` listed after → stay, `-b` listed before → leave (→ p5); bottom base `-c` listed before → leave (→ p5), `-d` listed after → stay. 4 of 4, and on each base the two launches have identical positions for all eleven probes on every loop up to the arrival. As rows, `-a` and `-b`, arrival loop 196: T at (125.7275,164.6035) then (125.7048,164.6316), the occupant at (125.3855,164.6436), in both; on loop A SC2 lists T 17th and the occupant 3rd in `-a`, T 9th and the occupant 12th in `-b`; on A+1 `-a` has not moved and `-b` is at (125.7141,164.6340) with its order on p5.
  - **24 left, listed before the occupant → still stays** (`fix-p3-q24-a..d`: the eighth-pass command with `-Dtrace.rems=24`, all four on the top base, p5 acceptable): `-a`, `-c`, `-d` listed before, `-b` listed after, four stays. A fourth arrival at 24 listed before is in `fix-p0-q25-c` (loop 234, at p4): stays.
  - **26 left, listed after the occupant → still leaves** (`fix-p3-q26-a..d`: the same with `-Dtrace.rems=26`): `-a`, `-c`, `-d` (bottom base) listed after, `-b` (top) listed before, four leaves, all → p5.
  - **Exactly 25 with the list, all recordings: listed before → leave, listed after → stay, 24 of 24** (11 leaves, 13 stays): on p3 behind an occupant that queued (15), on p3 behind one that did not (5), on p0 (4); both bases. On the loops next to the arrival the same comparison still sorts nothing (A−1: listed before → 6 stays, 7 leaves; after → 7 stays, 4 leaves. A+1: before → 5 and 3; after → 8 and 8).
  - **Every one-occupant arrival in the 32 recordings that hold the list (151 arrivals, any probe, any patch):** 23 or fewer left → 91 stays of 91 (53 listed before the occupant, 38 after); 24 → 7 stays of 7 (4 before, 3 after); 25 → 24 of 24 by list order; 26 → 4 leaves of 4 (1 before, 3 after); 27 or more → 25 leaves of 25 (13 before, 12 after). An acceptable patch exists in all 151. **So: the arrival leaves when loops left, plus one if SC2 lists it before the occupant on the arrival loop, is 26 or more — 151 of 151.**
  - **The list order is not a result of the decision.** If leaving put the arrival ahead of the occupant in the list, leaves at 26 or more would be listed before; they are listed after as often as before (15 and 14). Stays at 24 or fewer are listed before in 57 and after in 41. Only at 25 do order and outcome go together.
  - More about the list itself: it is not a fresh shuffle each loop — in `fix-p3-q25-b` about a quarter of neighbouring pairs are neighbours in the same order on the next loop and another quarter are neighbours reversed (1131 and 1106 of 4230), and over all 32 recordings a unit's position in the list rises from one loop to the next in 60% of steps (median 5 places), falls in 32% (median 9 places) and is unchanged in 7%. No loop offset from −8 to +8 makes the patch order of two launches of a base agree (1 match in about 170 000 comparisons), so it is not a function of the game loop. In all 27 fixed-layout launches SC2 gave the unit indexes to the spawn slots differently (27 different assignments), so the recordings cannot say whether the order would repeat if the tags did.
  - **Totals at exactly 25 after this pass, one launch per arrival, with a patch to go to: 27 stays, 28 leaves** — occupant arrived at an idle patch 4 and 8; queued once 4 and 3; queued behind a queued worker 19 and 17 (p0 9 and 8, p3 10 and 9). Old recordings 3 and 1. 24 of these 59 have the list.
  - **Every controlled recording, every arrival at a dock holding one worker, one launch per arrival, after this pass:** 24 or fewer → 261 stays and the same 10 leaves ("3 on its own patch, some patch has none"); 26 or more → 120 leaves of 120 when an acceptable patch exists and 7 stays of 7 when none does.
- **The rule for one worker at the dock, as measured:** the arrival leaves when the loops left on the occupant's harvest, plus one if SC2 lists the arrival before the occupant on the arrival loop, come to 26 or more — provided an acceptable patch exists; otherwise it stays. So 24 or fewer always stays, 26 or more always leaves, and 25 follows the list. One addition that is not part of this rule: at 24 or fewer it still leaves when its own patch has 3 workers counting itself and some patch has none.
- **How far that is verified.** With the list recorded: 151 of 151 one-occupant arrivals, including 24 of 24 at exactly 25 (p3 and p0, occupant queued or not, both bases), 24 listed first (4 of 4) and 26 listed second (3 of 3). Without the list: every arrival at 24 or fewer and at 26 or more agrees (old recordings 173 of 173 and 219 of 219; controlled as above); the 35 arrivals at exactly 25 recorded without the list (31 controlled, 4 old) cannot be checked and none contradicts it, since both outcomes occur in every group. Still unexplained from before, and not about this threshold: the one leave with no acceptable patch (`sustained-order-16w` loop 3640, exception 4 above).
- **What the reading above still rests on.** That the list order is the order in which SC2 handles units within a loop is an inference: it explains why one extra loop goes with being listed first, and all four corners (24 and 25 listed first, 25 and 26 listed second) agree with it, but the API shows nothing of SC2's internals. A direct check not yet recorded: two probes reaching an empty dock on the same loop (one stays and one leaves in 13 of 13 pairs in the old recordings) with the list recorded — whether the one listed first is the one that stays. None of the 32 recordings with the list contains such a pair.
- **Answered 2026-12-29:** a fixed `random_seed` repeats the list order on every loop, and how the list changes from loop to loop is known (§1b, #857).
- **For the emulator (decided: it always leaves at exactly 25):** at exactly 25 SC2's outcome depends on an order that the recordings do not let anyone predict from positions or timing, so one SC2 run cannot be matched arrival for arrival there. In the old recordings 4 of the 416 one-occupant arrivals are at exactly 25.
- Every leave goes to an acceptable patch (dock empty, or one harvester with 24 or fewer left — twice exactly 24). With no acceptable patch the arrival stays at 33 and 40 left.

Worker count, arrival at 24 or fewer loops left:

| Workers on p0 counting the arrival | Other patches | Loops left → outcome |
|---|---|---|
| 2 | none used | 13–24 stay (11, earlier table) |
| 2, plus 1 on its first walk to p0 | none used | 11, 18, 23 stay (`ctl-unq-w1-b/c/d`) |
| 2, plus 1 or 2 on their first walk | one worker each | 2, 20, 20 stay; 17 stay with two walkers (`fill-unq-w1-*`, `-w2-a`) |
| 3 (third has mined p0 and is carrying or walking back) | one worker each | 16, 23, 24, 24 stay (`fill-chain-b`, `-q23`, `-q24`, `-q24b`); 13 stay (`fill-chain-w1-a`) |
| 3 (same) | none used | 10, 14, 20, 20 leave → p3 (`clean-chain-q10`, `timed-chain-r27`, `-r25`, `clean-chain-q20`) |
| 3 (same) | six with one worker, p7 unused (`fill=6`) | 12, 20 leave → **p7**, the unused patch and the farthest (`fill6-chain-q12`, `-q20`) |

| 4 (two have mined p3: one carrying, one walking back 5 loops out; third alone at the dock) — on **p3**, `four-p3-q20/q21/q22` | one worker each | 20, 21, 22 stay (both bases; acceptable patches were available each time) |

- **At 24 or fewer loops left the arrival stays, unless its own patch has 3 workers counting itself and some patch has none; then it leaves to that patch** (6 clean leaves, to the patch with none each time; 27 stays otherwise).
- **It is not a difference of 3**: 4 against 1 stays (3 runs). This replaces the "3 fewer workers" wording used in the fourth pass.
- **"None" means no worker tied to the patch now; a patch that was mined earlier and then left counts as none** (sixth pass, `aband-chain-q20`, `-q12`: the p7 miner harvests once (900 → 895), on delivering is given a gather command to another patch at loop 162, nobody else targets p7; about 150 loops later the arrival at p0 — 3 workers, 20 and 12 loops left — leaves to p7). `aband-chain-q20b` also leaves to p7, but there the p0 occupant is a pre-placed miner that moved itself to p0 and B had moved away, so it is a third consistent case rather than a repeat.
- Not recorded: 3 against none where the patch with none is not acceptable (its dock busy cannot happen with none tied; claimed by a retargeted worker can).
- **A worker on its first walk to a patch does not count for it** (3 stays at 2-plus-a-walker against unused patches; had the walker counted these would be 3 against 0). A worker that has mined the patch and is carrying back or walking back to it does count.
- The 4-against-1 case needs a patch whose carry-to-return time is 69 loops or more, so that a three-worker rotation holds (on p0 it is 59 and the returning worker meets a harvester with 33 left and leaves). p3 is 75–76 at both bases. `cal-p3-*` are calibration launches for p3 walk times (all probes sent to p3 at once); not arrival evidence.

**An interrupted harvest keeps nothing (VERIFIED 2026-12-12).** `HarvestInterruptProfilerTest`, one probe, nothing else mining, `profiler/interrupt-{-1,10,25,40}-regather-run1.json` and `interrupt-25-return-run1.json`. Loops counted from the probe coming to rest at the dock:

| Run | First stay at dock | Carry buff when pulled off | Second stay at dock until carry buff |
|---|---|---|---|
| Not interrupted | carry buff at +45 | — | — |
| MOVE away at +10, then gather again | 10 loops | none | 45 loops (+81 → +126) |
| MOVE away at +25, then gather again | 25 loops | none | 45 loops (+98 → +143) |
| MOVE away at +40, then gather again | 40 loops | none | 45 loops (+113 → +158) |
| MOVE away at +25, then `HARVEST_RETURN` | 25 loops | none | order not accepted (probe stays idle), minerals stay at 50 |

The harvest is a fixed 45-loop timer that restarts from zero; there is no partial cargo and no stored progress. The `CARRY_MINERAL_FIELD_MINERALS` buff appears only when the 45 loops complete, the probe then stays at rest 8 more loops before moving, and a delivery is always 5. So the only per-worker harvest state is "loops into the current 45", and it is lost when the worker leaves the patch.

**Target pick — which acceptable patch a leaving worker goes to (2026-12-13, tenth pass).** `DockPickSweepProfilerTest`: one keeper mines the origin patch, every other patch is unused, and a test probe is created, sent to the origin patch, leaves on arrival and is removed. Each arrival gives one pick from one exact position. `profiler/sweep-pilot` (bottom, p2) and `sweep-c{0..4}-{top,bot}`: 851 arrivals, 22 set aside (below), 829 used (407 top, 422 bottom) at 820 positions, all eight origin patches at both bases.

Definitions: position = the worker's on the arrival loop (first loop within 0.375u of the 2×1 footprint; the new order target shows on the next loop). Line = straight segment from that position to the candidate patch's centre. A line is *blocked* when it enters another patch's 2×1 footprint and comes back out onto open ground before reaching the candidate; the footprint is the bare 2×1, not grown by the worker's radius, and its edge counts as part of the patch.

The pick, in this order:

1. **An empty dock before a nearly finished worker.** Where a patch with one worker at 24 or fewer loops left ranked better by steps 2–4 than every empty one, the empty one was chosen in 36 of 38 (old and controlled recordings; example `gate1-16w-p0` loop 377, p0 at 7.65u over p1 at 0.91u with 12 left). The two others are not exceptions to it: in `gate1-16w-p0` loop 232 the chosen patch's worker arrived on that same loop, in `wait-p0-w90-11295` loop 230 it had one loop left.
2. **Lowest whole-number part of the straight-line distance to the patch centre.** One patch alone in the lowest whole number: 516 of 516. The pick changes where the distance crosses a whole number, for example p5 → p0 at the top between 2.981 and 3.032, p4 → p7 at the top between 1.998 and 2.018, p2 → p4 at the bottom between 2.996 and 3.023.
3. **In the same whole number, a clear line before a blocked one.** This alone settles 129 of 129. At p2 bottom two positions 0.022u apart, in the same whole number for every patch, give p7 where its line just clears the patch corner (129.628, 161.449) and p1 where it does not (129.642, 161.433); the same happens for p6 at (129.647, 161.084) and (129.635, 161.103).
4. **What is still tied follows a fixed order of the patches, different at each base.** 184 arrivals; every pair of patches seen tied always went the same way (15 pairs top, 12 bottom, counting the old recordings). Top: p1, p2, p6, p7, p5, p4, p3, with p0 somewhere before p4. Bottom: p3 and p5 before p4, p4 before p2 and p7, p2 before p6, p6 and p7 before p1, p3 before p0. This order was read off the recordings; pairs not listed were not seen tied in this pass. The eleventh pass below gives the rule behind it.

Other measures on the same 829 arrivals, with the same order for ties: exact distance to the centre 119 misses; distance to the footprint edge 160 (whole number 153); distance between patch centres 278; whole number without the blocked-line step 114. SC2's own path distance (`RequestQueryPathing`, `profiler/pathdist-top`, all 829 positions, bottom positions mirrored) does not explain the picks either: best of six forms 70 misses of 407 top, 81 of 422 bottom.

What does not settle a tie: SC2's unit list order on the arrival loop (the pick is listed first of the tied patches in 83 and last in 79 of 184) and the unit tags (lowest tag in 139 of 184; top p0 beats p4 and p1 beats p2 against the tags). At the bottom the order is ascending real y; at the top it is not (p0 beats p4, p2 beats p6, p5 beats p4). One form fits both bases: rows two units high in real y, then x. It was found after looking at the pairs; the eleventh pass below tested it on pairs it was not fitted to.

**Old and controlled recordings.** 628 leaves in 219 recordings. Set aside: 33 in runs with probes moved by MOVE, 10 "3 against none" leaves, 18 with no acceptable patch by the definition above. Of the other 567:

| | Leaves |
|---|---|
| The steps above give the pick | 433 of 434 |
| They give it on one reading of what happens on that same loop (another worker arriving, finishing or retargeting on the arrival loop). Allowed for, not evidence | 78 |
| A patch with a blocked line is nearer than every clear one, or only blocked ones are left: the steps above do not say (next paragraph) | 55 |

The one miss: `fix-p0-q25-b` loop 220, p5 → p0. At p0 the harvester has one loop left and a second worker, retargeted there three loops earlier, is already at the dock waiting. That recording has a live enemy and is no evidence. Without one the same loop is recorded twice, `fix-p0-q25-top-a` and `-b`: the same places, and SC2 goes two ways, by the order of its list (2026-12-29, #925, `SeenAtItsTurnTest`). Same kind of situation as `sustained-order-16w` loop 3640.

**How far a blocked patch counts (as of the tenth pass; measured in the eleventh pass below).** In the sweeps a blocked patch was never in a lower whole number than the pick, so they do not test it. In the 55 leaves above the pick is a clear patch in 18 and a blocked one in 37, so a blocked patch is not excluded, it ranks as if farther away. What the cleanest ones require:

| Recording | From | Blocked patch | Lost to / beat | Counts as straight distance plus |
|---|---|---|---|---|
| `side-5w-p5` bottom loop 85 | p5 | p7 2.90 | lost to clear p2 4.12 | at least 1.1 |
| `side-8w-p7` bottom loop 79 | p7 | p1 3.34 | lost to clear p3 5.47 | at least 1.7 |
| `cal-p3-c` top loop 115 | p3 | p4 3.88 | lost to clear p2 6.28 | at least 2.1 |
| `cal-p3-a` bottom loop 115 | p3 | p4 3.88 | beat clear p2 6.28 | less than 3.1 |
| `sweep-c2-bot` | p1 | p2 2.53 | beat clear p4 5.15 | less than 2.5 |
| ~~`aband-chain-q20b` bottom loop 203~~ | p6 | p7 3.16 | lost to clear p0 7.63 | nothing: p7 had been mined 86 loops earlier and p0 never (eleventh pass, item 2) |
| `side-5w-p6` bottom loop 83 | p6 | p7 2.89 | lost to blocked p4 3.92 | — |

No single addition satisfies the last row (p4 is 1.03 farther than p7). Adding 2.15–2.25 to a path round the corners leaves 6 misses, three of which are the `aband-chain` leaves explained by recent mining; that number was fitted, so it is **not a finding and must not be implemented**. (This paragraph used the sixth row as well until the eleventh pass; that row says nothing about blocked lines.)

Set aside in the sweeps: 22 arrivals (origins p3 and p6) where the previous test probe was removed while already harvesting at the patch it had picked; that patch was then passed over by the next arrival. Explained in the next block: a recently mined patch ranks last.

**Target pick, continued — recently mined patches, and what a blocked patch counts (2026-12-13, eleventh pass).** Ranking runs: at one dock position the patch just picked is held by a fresh worker and another test probe arrives at the same spot, until SC2 has ranked all seven patches. `profiler/sweep-rank-p{0..7}-{top,bot}` (ten positions per patch, both bases), `sweep-rank-ghost-p3-top` (the passed-over patches were mined about 60 loops earlier and nobody stands there), `sweep-map-p3-p4-top` (89 arrivals at 85 positions; the run ended early because the origin patch was mined out, 180 loads of 5), `sweep-mix-p3-p4-top` and `sweep-mix2-p3-p4-top` (the same 38 positions twice per game, with SC2's path distances asked on every arrival loop), `sweep-pylon-p3-p4-top` and `sweep-pylon-near-p3-p4-top` (one position 78 times while a pylon is added and removed).

1. **The rule for clear patches holds.** 1,235 comparisons between two patches that both have a clear line: no contradiction. The first arrival at each position after the first is left out, because there the recent-mining step (item 2) decides, not distance.
2. **A patch mined recently ranks below one that was not, whatever the distance.** In the ranking runs the first arrival at each new position went to the one patch not used in the round before in 144 of 144 (72 per base), with the others empty and last mined 70 to 94 loops earlier. With `-Dpick.gap=260` the effect is gone (`sweep-rank-ghost-p3-top`, nearest patch first at all ten positions; the last harvest on those patches had ended at least 424 loops earlier). Whether being mined several times counts for more than once is not known: every recorded arrival had a patch to go to that was not recently mined. It still applies 129 and 151 loops after the last harvest ended (`aband-chain` loop 249, `aband-chain-q20b` loop 268) and no longer at 189, 192 and 198 (old "3 against none" leaves), so it lasts between 151 and 189 loops. The exact length, and whether it runs from the start or the end of the harvest, is not measured. An empty dock still comes first: empty, then not recently mined, then distance. It explains `aband-chain-q12` loop 199, `-q20` loop 199 and `-q20b` loop 203 (p7 passed over for p0). With one worker or more per patch every patch is mined again within about 105 loops, so in steady mining all patches count as recently mined and this does not separate them; it matters while workers are still spreading out.
3. **The tie order is a scan of the map: rows two cells high in real map y (edges at even y), lowest first, then x.** Top: p1, p2, p6, p7, p0, p5, p4, p3. Bottom: p3, p0, p5, p4, p7, p2, p6, p1. This was a lead fitted to the tenth-pass pairs. The ranking runs show eleven pairs not seen before (top 2>0, 2>5, 6>0, 6>3; bottom 0>2, 0>4, 0>6, 3>2, 5>2, 7>2, 7>6) and all eleven agree; three of them are independent of each other and of the earlier pairs. Nine pairs per base were never seen tied. Most follow from pairs that were; p0 with p5 and p7 at the top, and p5 with p0 and p3 at the bottom, do not, so three full orders per base fit the recordings and the scan rule is what picks one. One map only (#854).
4. **A blocked patch is ranked by a number that SC2 changes during the game, so its rank cannot be computed from positions.** (Counted again without an enemy this is so on the top base only; the bottom base is open, see §0 "Auto-mining contention".)
   - It counts as at least the next whole number above its straight distance (none of the 158 cases where a blocked patch was taken before a clear one needs less), which is why a clear patch in the same whole number wins (step 3 above). Examples: p4 from p3 (top) at 3.64–3.82 counts as 6 in `sweep-rank-p3-top` but as 5 or less at 3.63–3.72 in most arrivals of `sweep-mix-p3-p4-top`; p7 from p1 (top) counts as 5 at 3.31–4.05, 6 at 4.39–4.78 and 7 or 8 at 4.95; p7 from p2 (top) counts as 4 at 2.67–3.05.
   - Not a separate tier after the clear patches: blocked patches rank between clear ones. Not a fixed addition: p4 from p3 needs +2.36 or more at (126.548, 165.648), p7 from p1 less than +2.0 at (129.652, 159.680). Not a whole-number step: +3 for the first, +1 for the second.
   - Not the way round the other patches: with footprints grown by 0 to 0.75 and the best single addition, 33 of 1,158 comparisons fail at best (every comparison with at least one blocked patch, first position of each run left out). Not SC2's own queried path distance to any of ten points round the patch plus a constant: 18 failures at best, with only 413 of those comparisons usable. These additions were fitted; **not findings, must not be implemented**.
   - **At one identical position the pick changes during a game.** Of 38 arrivals repeated at the same position to the last digit, 15 in `sweep-mix-p3-p4-top` and 12 in `sweep-mix2-p3-p4-top` pick p4 once and p2 once. The picks come in blocks: in the first game p4 for 2 arrivals, p2 for 4, p4 for 41, p2 for 1, p4 for 18, p2 for 10. The clear patch p2 does not move (6.07 to 6.15 throughout), so it is p4's number that crosses 6.
   - **Removing a building often sets it off.** With a pylon added and removed every three arrivals at one position, the pick flipped on 13 of 24 removals, 1 of 26 additions and 6 of 104 other steps (two runs; removal against the rest, p = 4e-8). The pylon was asked for 18.5 and 6.6 cells from the arrival point, on no worker's path. At the same steps in the two games without a pylon the pick flipped 3 times in 24 (against 13 of 24, p = 0.0025, though those games used several positions). Shown for a pylon killed by debug command, at two spots, for one arrival position. Flips without a pylon of ours also occur, one of them between loops 698 and 939 in all four of these games. What causes those is not known. The opponent was alive in these recordings. Without one it happens on the top base only (11 of 24 removals, 0 of 26 additions, 2 of 104 other steps) and never on the bottom base.
   - SC2's path distance to a point east of p7 from a fixed start also switches between two values (7.081 and 7.111) during these games, and on 10 of 24 pylon removals against 7 of 130 other steps in the pylon games, sometimes on the same arrival as the pick (4 of 5 pick flips in the first game, 2 of 6 in the second). The two are related but one does not predict the other.
   - Reading (inferred): SC2 ranks by the length of a path through its own map of walkable space, which for a clear line is the straight distance. It rebuilds that map when a building goes away, and the rebuilt map can give a blocked patch a slightly different length. (Adding the near pylon changed SC2's queried distances as well, but flipped the pick only once in 26.) The map is not available through the API.
   - It matters when a blocked patch competes with a farther one near a whole number. Of 567 leaves in the old and controlled recordings, 55 depend on a blocked patch at all.
5. **Remaining single leaves:** `fix-p0-q25-b` loop 220 (p5 over p0) is still not explained. `side-5w-p6` loop 83 (p4 over a nearer blocked p7) matches what the ranking run at p6 bottom shows at its first position only, and is consistent with item 4.

Smallest recordings for what is left: the memory length, one launch per base with `-Dpick.holdoffset` stepped so that the nearest patch was mined 150 to 190 loops earlier; the tie order on another map, one ranking launch per base.

**Finding 3 — Retargets chain dock to dock.** A retargeted worker walks to the new patch's dock; if it is retargeted again, that also happens at that dock. Observed chains within one trip (order targets): `p0>p4>p0>p5>p0>p3>p1` (6 hops), `p0>p5>p0>p2>p0`, `p2>p1>p6>p1`, `p3>p5>p4>p5`, `p0>p3>p5>p4>p3`. Chains can return to a patch already visited in the same trip.

**Finding 4 — There is no separate "home patch". The next trip targets the patch last mined.** In `sustained-order-16w`, 179/179 trips begin with the gather order targeting the patch the worker picked up from on the previous trip, and 186/186 pickups happen at the final order target of the trip. The A-B-A-B alternation seen in position data is two things: chains that end back on the starting patch (`p1>p6>p1`), and workers that are retargeted between two neighbouring patches on consecutive trips (`p2>p1`, then `p1>p2`, …). In the explicit-command recordings the same rule holds (e.g. `gate1-16w-p0` W14: `p0 p0 p0 p0>p3>p5>p4>p3 p3 p3 …`).

**Finding 5 — First-trip redistribution from one patch (observed order, p0 target).** The first probe to reach p0's dock keeps it. Later arrivals are retargeted one by one to patches no other worker is targeting yet. In the 5w, 8w, 9w and 12w runs the order of assignment was p3, p5, p4, p7, p2, p1, p6 — increasing centre distance from p0 (1.41, 4.00, 5.10, 6.32, 7.21, 8.49, 8.60u) — with probes arriving on the same loop taking adjacent entries in either order. The 16w run breaks that order once (p2 assigned one loop before p7), so "nearest untargeted patch by centre distance" is an approximation of the observed order, not a verified rule. Once every patch has one targeting worker (N≥9), one arrival stays at p0 as a queued second worker and further arrivals are retargeted to p3, p5, p4, … as second workers. Results by order target:

| N | Workers per patch p0..p7 after redistribution |
|---|---|
| 2 | [1,0,0,1,0,0,0,0] |
| 3 | [1,0,0,1,0,1,0,0] |
| 4 | [1,0,0,1,1,1,0,0] |
| 5 | [1,0,0,1,1,1,0,1] |
| 8 | [1,1,1,1,1,1,1,1] — stable for 1300 loops (`gate1-8w-p0-long`) |
| 9 | [2,1,1,1,1,1,1,1] |
| 12 | [2,1,1,2,2,2,1,1] |
| 16 | [2,1,2,3,2,2,2,2] after further retargets up to loop +452, then no retargets for 1000 loops |

**Finding 6 — Workers sharing a patch use the same dock point. There are no per-worker dock slots.** Steady-state pickup positions of workers sharing a patch differ by ≤0.035u and are on the same face in every case (9w p0: (124.926,164.638) vs (124.925,164.628); 12w p4: both (129.053,163.639); 16w p3, three workers: all (126.323,165.64±0.01)). Dock position depends on where the worker walked from: a probe arriving at p4 from p0's dock stops on p4's west face (128.630,164.552), and from the deposit point on p4's south face (129.04,163.63).

The earlier "two workers on p0 docking 1.33u apart on different faces" observation was two different patches: the p0 worker at (125.463,164.639) and the worker retargeted to **p3**, which mines at (126.33,165.65). That point is on p3's south face and also inside p0's Minkowski rectangle (the two rectangles overlap at that corner), so position-only analysis attributes it to p0. Any position-only patch attribution near the p0/p3 corner is unreliable — use order tags.

**Finding 7 — `mineral-16w-run1.json` position trace agrees (Gate 2).** Worker 4354736129, every speed minimum over 1100 loops: each is either the deposit point (2.87–3.03u from the Nexus centre) or on a patch Minkowski rectangle (gap ≤0.016u). The multi-stop trip (loops 3745–3939) is p0 south face → p5 west face → p0 east face → p4 west face → p0 east face → (126.327,165.659) pickup: a dock-to-dock chain, 3 loops at each intermediate dock. No stop is away from a dock. Worker 4362862593's multi-stop trip is the same shape (p2 → p1 → p7 → p1 → p0 pickup).

**Scenario labelling caveat:** the `mineral-16w` playbook window contains **23** probes, all with mineral gather orders (2.9 w/p, not 2.0), and `mineral-24w` contains 30 distinct probes. Tables that label these "2.0 w/p" and "3.0 w/p", here and in the history file, use the playbook name, not the measured worker count.

**Where the EM differs from the verified mechanism:** §0 "EM as built".

**Open — what is still to find in SC2:** (1) `sustained-order-16w` loop 3640 and `fix-p0-q25-b` loop 220 (#855); (2) the exact length of the recently-mined memory, at least 93 loops ("151 to 189" was counted with a live enemy), and the tie order on another map (#854); (3) which random numbers toss the coin for the unit list (§1b, #857). (4) how much a blocked line counts on the bottom base, where nothing contradicts a fixed amount (#925). Not open: on the top base the rank of a patch with a blocked line cannot be computed from positions ("Target pick", eleventh pass) — the EM uses `floor(d)+1`, which is the measured lower bound (100 of 714 wrong picks). **Answered:** #848 (2+ at dock always leaves, no threshold — 189 of 191 with prior occupant, 2 stays explained).

**Data files** (in `quarkmind-sc2/src/test/resources/profiler/`; they had a live enemy and are no evidence, except `sustained-order-16w` and `order-trace-16w-dockface`. Most were made again on both bases as `profiler/noenemy/<set-up>-<top or bot>-<letter>-run1.json`; `pathdist-top` was not): `gate1-{2,3,4,5,8,9,12,16}w-p0`, `gate1-8w-p0-long`, `group-{5,8}w-p0`, `side-{3,5,7,8}w-p{0..7}`, `sustained-order-16w`, `repeat-8w-p0-{a..e}` (repeatability), `pick-p{0..7}-s{0,1,2}-{top,bot}{n}` (single retargeting probe), `interrupt-{-1,10,25,40}-regather` and `interrupt-25-return` (interrupted harvest), `sweep-pilot` and `sweep-c{0..4}-{top,bot}` (target pick, dock-position sweeps), `sweep-rank-p{0..7}-{top,bot}`, `sweep-rank-ghost-p3-top`, `sweep-map-p3-p4-top`, `sweep-mix-p3-p4-top`, `sweep-mix2-p3-p4-top`, `sweep-pylon-p3-p4-top`, `sweep-pylon-near-p3-p4-top` (target pick, eleventh pass), `pathdist-top` (SC2's own path distances), `order-trace-16w-dockface` (recorded for the dock-face investigation, #876; its evidence is in `sustained-order-16w`, see there). Recorders: `DockPickSweepProfilerTest`, `PathingDistanceProfilerTest`, `HarvestGatherOrderTraceProfilerTest` (with `-Dtrace.spawnDx/-Dtrace.spawnDy`), `GroupHarvestGatherOrderTraceProfilerTest`, `SustainedMiningOrderTraceProfilerTest`, `HarvestInterruptProfilerTest`. The start base is not fixed between SC2 launches — check `thPosition` (y≈159.5 top, y≈48.5 bottom) before comparing runs.

### Dock-face variation from two-hop arrival bounce (VERIFIED, #876, 2026-12-15)

**Dock-face diversity on a 2×1 mineral patch is a side effect of the existing evaluateArrival rules, not a separate dock-face mechanism.** A worker that is redirected away from an occupied patch and then back approaches from a different angle, docking on a different face. No NavMesh, dock-face code, or mid-walk reassignment is involved — both redirects fire at dock arrival on the 0.375u Minkowski boundary.

**Evidence: worker ...3985 on patch (131.0, 46.5), bottom base, `sustained-order-16w-run1.json` in its version `5fd6b05b` (23 workers, TH at (124.5, 48.5)).** (Until 2026-12-25 this section named `order-trace-16w-dockface-run1.json`. That file is from the top base with 21 workers and ends at loop 2624.)

Command of the recording `order-trace-16w-dockface`, made for the same question:
```
mvn test -pl quarkmind-sc2 -Psc2 \
  -Dtest="SustainedMiningOrderTraceProfilerTest#recordSustainedMiningOrderTrace" \
  -Dtrace.playbook=playbooks/cal-mineral-saturated-16w.yaml \
  -Dtrace.workers=16 -Dtrace.stabTicks=10 -Dtrace.measureTicks=70 \
  -Dtrace.name=order-trace-16w-dockface -Dtrace.trials=1
```

Seven pickups on (131.0, 46.5), all with `orderTargetTag=4329832449` at the moment of pickup:

| Trip | Dock face | Dock position | Target cascade | Occupant | Occupant minerLr at Hop 1 | Occupant minerLr at Hop 2 |
|------|-----------|---------------|----------------|----------|--------------------------|--------------------------|
| 1 | West | (129.64, 47.05) | None | — | — | — |
| 2 | **North** | (130.41, 47.37) | p46→p48 (loop 3502) → p46 (loop 3519) | ...5441 (pickup 3530) | 28 (≥ 26 → leave) | 11 (≤ 24 → acceptable) |
| 3 | West | (129.64, 47.05) | None | — | — | — |
| 4 | West | (129.65, 46.95) | None | — | — | — |
| 5 | **North** | (130.39, 47.38) | p46→p48 (loop 3887) → p46 (loop 3906) | ...5425 (pickup 3920) | 33 (≥ 26 → leave) | 14 (≤ 24 → acceptable) |
| 6 | West | (129.64, 47.05) | None | — | — | — |
| 7 | **North** | (130.22, 47.35) | p46→p47→p48→...→p46 | — | — | — |

Perfect correlation: 3 of 3 north-face docks follow a two-hop bounce through (131.0, 48.5); 4 of 4 west-face docks have no target change.

**Geometry of the two hops** (p46 at (131.0, 46.5), p48 at (131.0, 48.5)):

- **Hop 1** fires at p46's west Minkowski boundary (x = 131.0 − 1.0 − 0.375 = 129.625). ...3985 switches p46→p48 at (129.65, 46.95) and (129.66, 46.93) — right at the boundary with an occupant at the dock.
- **Hop 2** fires at p48's south Minkowski boundary (y = 48.0 − 0.5 − 0.375 = 47.125; observed at y = 47.63-47.64 on p48's rounded Minkowski outline). ...3985 switches p48→p46 at (130.23, 47.63) and (130.21, 47.62) — right at p48's south boundary with ...8273 occupying p48's dock.
- The 17-loop (3519 − 3502) and 19-loop (3906 − 3887) gap between hops is the walk time from p46's west dock to p48's south boundary (0.89u straight line plus turn and acceleration). During that walk, the p46 occupant's minerLr drops from ≥ 26 to ≤ 24, making p46 acceptable again.
- **North-face docking follows from approach geometry.** From (130.23, 47.63) the closest point on p46's 0.375u Minkowski outline is on the north edge (y = 46.5 + 0.5 + 0.375 = 47.375; observed y = 47.37–47.38).

**Threshold precision:** the evaluateArrival rules use ≤ 24 stay (acceptable), ≥ 26 leave, with == 25 as a tie-break decided by SC2's internal unit list order (see "Pre-occupied runs" eighth and ninth passes above).

**Relation to the top-base p1 dock-face gap (#876 session 1–2).** In earlier position-only recordings (run3/run4, top base, no orderTargetTag), three workers on patch p1 (131.0, 159.5) showed a 2:1 north:west dock-face split, with worker ...1138 switching from west to north face at loop 348. That recording lacks `orderTargetTag` and cannot distinguish a target change from pathfinding. The two-hop bounce verified here on the bottom base at (131.0, 46.5) — same patch dimensions, same Minkowski geometry, same evaluateArrival rules — is consistent with the top-base p1 observation rather than directly observed there.

**EM status:** the emulator models such bounces with the same arrival rules, and a worker's place at the patch follows from where it comes from (§0). No separate code is needed.

### Pickup positions and patch facing (#832, #833)

**SC2 pickup positions (#832 investigation, confirmed stationary):** The walk ends on the first loop inside the outline, while the worker is still moving (§0, rung 1a). From then on it does not move until the harvest is done (carrying shows 46 loops after the arrival loop) and for the 8-loop pause after it. Per-loop data:
- Narrow-side approach: stops at 0.856u from patch center (the outline lies at 0.875u; the walk ends on the first loop INSIDE it, up to one step further in, §0 rung 1a. No gap in the model)
- Wide-side approach: stops at 1.452u from patch center (Minkowski predicts 1.375u, Δ=5.6%)

**Patch facing (#833 investigation):** Player-side TorchesAIE patches face 0° (146/154), opponent's 8 face 270° (y-mirror). The fixed half sizes 1.0 along x and 0.5 along y are right for 0° facing. Recording tests for AcropolisLE and TritonLE exist and need SC2.

### Obstacle routing experiments (#835, #836)

**Routing geometry is smooth curves with no deceleration.** SC2 workers maintain constant speed (0.1757 u/loop = 3.9375 u/s at Faster) through direction changes around both mineral patches and the Nexus. No speed penalty at turns.

**Mineral patch routing (#835):** 10 back-and-forth transits across the rightmost patch at (132.0, 47.5). Probe starts at (132.0, 44.5), targets (132.0, 50.5) — crossing the patch's y-extent.

| Metric | Value |
|--------|-------|
| Min distance to patch center | 1.34u (expected Minkowski: 1.0 + 0.375 = 1.375, Δ=2.5%) |
| Max lateral deviation (x) | 1.34u |
| Routing side | Always RIGHT (positive x, away from Nexus) |
| Path/straight ratio | 1.133 (13.3% extension) |
| Speed through turns | Constant 0.1757 u/loop |
| Turn profile | Heading changes 2-12° per loop over ~18 loops — gradual arc |
| Determinism | All 10 transits produce identical paths |

**Nexus routing (#836):** 8 back-and-forth transits from (118.5, 48.5) to (130.5, 48.5) across the Nexus at (124.5, 48.5).

| Metric | Value |
|--------|-------|
| Min distance to Nexus center | 2.843u (expected: 2.5 + 0.375 = 2.875, Δ=1.1%) |
| Max lateral deviation (y) | 2.85u |
| Routing side | Below (rightward transits), Above (leftward transits) |
| Path/straight ratio | 1.152 (15.2% extension) |
| Speed through turns | Constant 0.1757 u/loop |
| Determinism | All transits produce identical paths per direction |

**Comparison — same mechanism, scales with obstacle size:**

| Metric | Mineral (2×1) | Nexus (5×5) |
|--------|--------------|-------------|
| Min dist to center | 1.34u | 2.84u |
| Expected (half-extent + 0.375) | 1.375u | 2.875u |
| Delta | -2.5% | -1.1% |
| Path extension | 13.3% | 15.2% |

**What follows:**
1. **No slowing down at corners.** The emulator does not either.
2. **The clearance from a footprint is not half the worker's width.** The nearest distances above, about 0.34u from the footprint, come from cutting between two corner points. The rule itself is §0, rung 1e: a line may pass at more than 0.25u, corner points lie 0.3125u from the footprint.
3. **The side SC2 takes** (always away from the nexus here) has to come out of the shortest way through the mesh. Not yet compared with the emulator: rung 8.

Both recordings are from the bottom base, 802 loops, with the opponent alive.

Data: `profiler/mineral-obstacle-routing-run1.json`, `profiler/nexus-obstacle-routing-run1.json`.

### How far from the nexus workers drop their cargo

Measured at the 8 patches of the bottom base (`mineral-8w-run1.json`), distance from the nexus centre: P0 2.874u, P1 2.861, P2 3.001, P3 3.034, P4 2.845, P5 2.877, P6 2.906, P7 2.927. The differences come from the cut corners of the nexus outline (§0). Models that failed: a circle, a rounded rectangle, a rectangle with an offset.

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
