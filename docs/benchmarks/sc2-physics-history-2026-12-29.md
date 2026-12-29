# SC2 physics: what the audit of 2026-12-29 took out (#928)

**Nothing in this file is current. Do not take a number, a rule or a pointer from here.** It holds, word for word, the passages of `docs/sc2-physics-constants.md` and its sister documents that were stale, said twice, contradicted by a recording without an enemy, or counted with a live enemy. Section numbers mean the documents as they were before. What holds today: `docs/sc2-physics-constants.md`; ideas that failed: `docs/sc2-dead-ends.md`. Models replaced before that day: `docs/benchmarks/sc2-physics-history.md`.

It exists so that a measurement can be found again. Before using one, count it again on recordings without an enemy.

## Part A. §0: standing rules, walks, the step, tables of rules

### Taken out of the physics document by reader A (#928)

**History. Nothing here is a rule, and no count here is evidence:** many were made on recordings with a live enemy. Each piece stands as it stood, word for word, whole paragraphs even when only a part of them left.

#### From the physics document, head and first paragraph of §0

*Why it left:* Dates of a check on 2026-12-28, "every set-up was recorded again" (not so), and §15b as the evidence (it is history now; `decision-facts.py` counts today).

Living reference for every physics constant in QuarkMind's EmulatedGame simulation.
Each entry documents value, source, and confidence level.

**READ THIS DOC BEFORE DIAGNOSING ANY ECONOMY ACCURACY ISSUE.** Many problems have already been investigated, root-caused, and fixed. Check the index below before re-investigating.

**Everything here is meant to be true of the code and the recordings as of 2026-12-28.** On that day the whole document was read against the code, the tests and the recordings. Two things are kept as they were on their day, and say so: the log of the path finder in §0, and the chain of evidence in §15b. Models that were replaced, and the calibration results that belonged to them, are in `docs/benchmarks/sc2-physics-history.md`. When a section and §0 disagree, §0 is right and the section is a mistake to be fixed.

**Evidence.** A recording with a live enemy is no evidence, at any loop (`CLAUDE.md`, first gotcha). Since 2026-12-28 the walking rules, the 12-worker start and what SC2 decides at a dock are shown by recordings without one ("Settled rules and the tests that hold them"). A count marked *old recordings* had an enemy in most of its files: it tells how a rule was found and proves nothing. Those files lie in `profiler/live-enemy/` and `calibration/live-enemy/`; no test and no script reads them, and every set-up was recorded again without an enemy (#899).

**Units.** A *fp* is SC2's smallest step, 1/4096 of a tile. A *loop* is one SC2 game loop, 22.4 per second. *EM* is our emulator. *w/p* is workers per patch. P0 to P7 are the eight patches by distance from the nexus (list in §15b).

###### 0. Standing Rules, Hard Gates and SC2 Recording

The permanent rules for all EmulatedGame physics work, how SC2 workers walk and choose patches, what the emulator does today, and how to record SC2. What is worked on, and in which order: `docs/sc2-worker-ladder.md`. §15b "VERIFIED" holds the evidence for how SC2 workers choose patches.

#### From the physics document, §0 "EmulatedGame Design Rules"

*Why it left:* Said twice (no compensation constants, geometry, Real SC2), told as stories (#826, shape functions, three runs: §15 and §23 have them), or no longer true: baselines without `opponentRemoved`, only multiples of 5, a second shuffle at the end of a tick, all footprints rectangles, everything in fp.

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

#### From the physics document, §0 "External sources", first paragraph

*Why it left:* The second half tells how the list was lost and found.

**Standing rule: before working out from recordings how SC2 moves, turns, finds a path, pushes or rounds, look here first, and add what you find.** SC2's recordings decide; a source only gives ideas and names. The list was saved once on 2026-12-22, on a branch that never reached this one, and was found again on 2026-12-25.

#### From the physics document, §0 "External sources", two rows

*Why it left:* Chunk names of the log; the place at the nexus is told in `docs/sc2-path-finder.md`.

| **cis5603**, a clone measured through the API: https://github.com/liyihai-official/cis5603 (`docs/en/fixed-point.rst`, `sc2_pathing/sim/navmesh.py`) | Positions are multiples of 1/4096. Shortens each triangle edge along itself: right at the patches, wrong where an edge runs back along a side. Turns the steps of a cliff into slanted edges: right (chunk T) | — |
| **SC2GameData**: https://github.com/SC2Mapster/SC2GameData (`UnitData.xml`, `FootprintData.xml`; read all layers, `void.xml` replaces parts of `liberty.xml`) | Footprint shapes, unit speeds, acceleration; the order of a footprint's corners, which decides how the mesh is cut (chunk I) | Fields on path finding; `Shape/Borders` |

#### From the physics document, §0 "External sources", the talk

*Why it left:* The second link is another talk; how points are smoothed is known from the recordings now.

| **Blizzard's talk, GDC 2011**, "AI Navigation: It's Not a Solved Problem - Yet": https://gdcvault.com/play/1014514 (older notes of ours give https://www.gdcvault.com/play/1012369/) | Heard on 2026-12-25 from the free video, by machine transcript, so single words may be wrong. See "What Blizzard said" below | The slides; how points are smoothed is not said |

#### From the physics document, §0 "External sources", two rows on path finding

*Why it left:* Chunk names of the log.

| **Triangulation A* (TA*)**, Demyen and Buro 2006: [thesis](https://era.library.ualberta.ca/items/3075ea07-5eb5-44e9-b863-ae898bf00fe1/view/0b3f3ece-223f-4006-aeab-c497f5f8aa59/MR22249.pdf), [source](https://skatgame.net/mburo/tastar-aiw.tgz) | Its co-author writes that SC2 uses [a variant of it](http://drops.dagstuhl.de/opus/volltexte/2013/4333/pdf/4.pdf) (section 2.4). Same mesh and funnel; it goes round corners in arcs, SC2 in straight pieces | Its search cost, for the open question which way round (G1). Its lower bound failed (row 6) |
| **Kallmann**, dynamic constrained Delaunay: [PDF](https://infoscience.epfl.ch/record/100269/files/Kallmann_and_al_Geometric_Modeling_03.pdf) | Puts footprints in one by one. With four corners on one circle the cut depends on the order they go in | Answered: the order decides every cut (chunk I) |

#### From the physics document, §0 "What Blizzard said"

*Why it left:* Last sentences only.

*What Blizzard said (James Anhalt, GDC 2011, https://www.gdcvault.com/play/1014514, about minute 3 to 15 and 56).* Constrained Delaunay triangulation. Terrain goes in first, then the footprints of buildings; when a building dies the stored mesh is taken and all buildings are put in again. The target's footprint is marked as the goal for the search. Every corner is grown by the unit's radius, then the funnel runs. A unit stores only the next two steps of its path. Before any path finding there is one straight line test to the target. Units collide with the same mesh, in fixed point. This agrees with the path finder of #916. It does not say how points are smoothed or when the next point is taken. The other link, 1012369, is a different talk.

#### From the physics document, §0 "Walk Distance Accuracy", first paragraphs

*Why it left:* Rung number and date only.

**One worker alone is exact:** SC2's position on every loop, to and from all 8 patches (rung 1i below). Walk distances are only a check on many workers at once. They say nothing about the route.

**SC2 walk distances without an enemy (mean trip, from the drop at the nexus to the cargo, as far as walked).** Counted on 2026-12-28. All workers made by debug command on loop 44 and sent to P0 on loop 46, 1000 to 1300 loops, two launches on each base; the number of workers never changes.

#### From the physics document, §0 "Walk Distance Accuracy", table and notes

*Why it left:* The numbers from production rest on 18 to 30 trips, and two launches of one kind differ by up to 20%. The old targets are named shorter. "No test holds the table" is no longer true.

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

#### From the physics document, §0 "How a worker walks"

*Why it left:* Pointers into the log. New rows: on the way, after a push, sent on, given another target.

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

#### From the physics document, §0 "In which set-ups the walk is exact"

*Why it left:* The 3573 loops are of `debug-create-1w-p*`, recorded with a live enemy; the tests read `noenemy/one-worker-p*`. The column "Before" is of #897. The patches of the second base (2 of 11, 2 of 2) were counted when Terran and Zerg stood at the wrong place, and "walks there straight" is of the time before the path finder was in the game.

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

#### From the physics document, §0 "Hard Gates"

*Why it left:* Gate 2 told which gates it replaced; gate 3 named tables that nothing holds.

**Gate 1 — SC2 data before geometry changes.** Never change dock, deposit, or interaction geometry without SC2's per-loop positions at the affected heading angles.

**Gate 2 — No exact loop is lost.** `RecordedWalkReplayTest` and `LiveWorkerCycleTest` stay green, and `profiler/walk-differences-noenemy.txt` gets no longer; only a new recording may add a line. One worker stays exact on all 8 patches. This replaces the older gates "105-loop cycle" and "1.0 w/p within 5%", which are looser.

**Gate 3 — No regression at any saturation level** already checked against SC2 (`profiler/arrival-differences-noenemy.txt`, the tables in "Current Accuracy"). A regression at any level is a hard stop: diagnose before committing.

**Gate 4 — Path first, timing second.** Positions must match SC2 before walk distances, cycle lengths or income are compared. A right total from a wrong route is coincidence.

#### From the physics document, §0 "Settled rules", row 1f

*Why it left:* Loop 47 is of recordings with a live enemy.

| 1f | Two launches from one base are the same on all 500 loops, for all 12 workers. With a live enemy they parted on loop 47 | SC2 only | `GameStartTest#twoLaunchesAreTheSame` | `noenemy/start-12w-*` |

#### From the physics document, §0 "Settled rules", row 1i

*Why it left:* It read as if it were a rule of its own.

| 1i | The diagonal point, 906 fp beside and past a corner on the edge of the target | Held: ±1 fp is noticed | `LoneWalkTest#goesRoundACornerAtExactlyAQuarterTile`, `LoneWalkTest#loopsAtSC2sExactPosition`, `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy` | `noenemy/lone-s30-p4-*`, `noenemy/corner-s*` |

#### From the physics document, §0 "Settled rules", rows 1o

*Why it left:* A count of the day (879 of 879); `compare-walks.py --check` prints the one of today.

| 1o | SC2's path finder: mesh, search, funnel, smoothing, four walking rules. The game code and the script steer and step alike on every recorded loop | Open: every walk that is not exact is listed with its fault in `path-finder-open.txt` | `PathFinderScriptTest#everyFindingHoldsAndNoWalkIsLost`, `PathFinderTest#steersAndStepsAsTheScriptOnEveryRecordedLoop` | every recording without an opponent; of `noenemy/` those in `path-finder-recordings.txt` |
| 1o | SC2 made the footprints in one order on every launch; it cuts the mesh in that order; from the same place it always goes the same way (879 of 879); where it changes from one way round a patch to the other; where it lets go of P4's points; where four corner points lie to the fp | SC2 only | `PathFinderScriptTest#everyFindingHoldsAndNoWalkIsLost` | every recording without an opponent; of `noenemy/` those in `path-finder-recordings.txt` |

#### From the physics document, §0 "Settled rules", last row, and "What the rows prove, and what not"

*Why it left:* Only the counts of exact walks left (9736 of 9804, 68).

| 2 | Which patch it goes to | Open: the emulator picks another patch on 159 of 4358 choices outside the sweeps, nearly always a blocked line; 242 more are not known. Every one is listed | `ArrivalDecisionTest#emDecisionMatchesSC2ArrivalsWithoutAnEnemy` | every recording with orders and without an enemy |


**What the rows prove, and what not.** *Held* rows are shown for one kind of worker (Probe) on one map, both bases. `RecordedWalkReplayTest` and `ArrivalDecisionTest` read recordings without an enemy only: 9736 of 9804 walks exact on every loop, the other 68 listed in `walk-differences-noenemy.txt`. A recording of `noenemy/` counts once `path-finder-recordings.txt` names it.

**Findings that no test holds.** Called measured somewhere in this document, but nothing turns red when they are wrong. Do not build on one before it is held.

#### From the physics document, §0 "Findings that no test holds", row

*Why it left:* Held now by `decision-facts.py`, "a building removed: ...".

| Removing a building changes how much a blocked line counts: 11 of 24 removals on the top base, 0 of 24 on the bottom base | §15b | Counted by a script outside the build | The count as a check, #927 |

#### From the physics document, §0 "Findings that no test holds", row

*Why it left:* The reason was wrong: there are gas recordings without an enemy, but the building stands in the wrong place.

| 32 loops inside a geyser, geyser distances, 1044 or 1204 gas with 6 workers | §4 | Recorded with a live enemy or from replays | New recordings, rung 1l |

#### From the physics document, §0 "Findings that no test holds", four rows

*Why it left:* Distances of the patches: `check-recordings.py` fails when a patch or the nexus is not at its place. New workers and turning: `decision-facts.py` holds them. Dock faces, routes round obstacles, distances at the drop: `mineral-obstacle-routing-*` and `nexus-obstacle-routing-*` were recorded again without an enemy and are compared on every loop.

| Distances of the patches on TorchesAIE | §5 | Geometry, no test on the numbers | Low value: every exact walk depends on the positions |
| Where new workers appear, their first delivery | §16 | Recorded with a live enemy | A new recording, rung 1k |
| Dock faces after two hops, routes round obstacles, distances at the drop | §15b | Recorded with a live enemy, not made again | Rungs 4 and 8 |
| Turning takes 3 loops | §22 | Counted by hand. That the position ignores the facing is held by every exact walk | Low value |

#### From the physics document, §0 "Findings that no test holds", row

*Why it left:* The mean walks are held by `decision-facts.py`, the totals of minerals by `DualRunCalibrationTest#mineralsAtTheLastTick`.

| The mean walk distances, and the totals of gas | §0, `docs/calibration-catalogue.md` | Printed, not asserted. The totals of minerals with 4 to 36 workers are pinned since 2026-12-29 (`DualRunCalibrationTest#mineralsAtTheLastTick`) | Rungs 1l, 3, 4 and 11 |

#### From the physics document, §0 "Shown by breaking them", "A live opponent changes our recordings", "Where the routes stand"

*Why it left:* How it was found, counts of the day (879 of 879, 674 files, 43 walks, now 6), two dead ends that belong into `docs/sc2-dead-ends.md`, and the score of 2026-12-28, which the ladder gives.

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

#### From the physics document, §0 "How SC2 takes one step", evidence and dead ends

*Why it left:* Counts from recordings of which most had a live enemy, and the 21 ways of rounding that were tried before the rule was found. The older rule they are measured against ("the present rule misses 19") is not in the code any more. "`VelocityBlend` is not yet" was mended with #916.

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

#### From the physics document, §0 "Rule for braking", evidence

*Why it left:* Counts from recordings of which most had a live enemy; `like-for-like-24w-run2` was made again since.

**Rule for braking (settled, rungs 1g and 1i).** Per loop, all in integers:

- SC2 brakes when the point `position + velocity * n / 2` lies inside the target's outline (footprint plus 1536 fp; the nexus with its cut corners).
- n = round(|velocity|) / 40, cut to a whole number, plus 1 when the worker is already braking.
- The direction to the target or to a corner point plays no part. Only the worker's own velocity counts.

Evidence: 0 wrong of 120538 different recorded decisions towards a target, 0 of 4245 last steps, 1 of 14427 while steering for a corner point (`like-for-like-24w-run2` to P1, whose destination is doubtful). At full speed n is 18 from 719.5 fp per loop and 17 below, so the braking distance is about 6480 or 6113.

The earlier form (distance towards the target's centre against rounded speed * n / 2) was wrong on 36 of the 120538. Dead ends: the unrounded speed with that same distance (33 wrong), and the distance along the new heading, after the blend (36 wrong).

#### From the physics document, §0 "Rule for the start of the game", last line

*Why it left:* Wrong without an enemy: two launches do not differ on loop 47, they are equal on all 500 loops (`GameStartTest#twoLaunchesAreTheSame`).

- The 12 workers stand on whole tiles from the nexus centre, listed in the order SC2 creates them, x and y counted towards the minerals: (3,3) (3,2) (2,3) (3,1) (1,3) (3,0) (0,3) (3,-1) (-1,3) (3,-2) (-2,3) (3,-3).
- On loop 0 all of them already have the same order: harvest P4, the patch nearest to the first worker. P4 is also nearest to the middle of the mineral line; one map cannot tell which of the two decides.
- All take their first step on loop 1. There is no delay and no stagger. They spread out by picking another patch when they find the dock taken.
- The first loop on which two launches from the same base differ is 47, when two workers arrive together and either one may stay.

## Part B. The path finder, the mesh question and its dead ends

### Taken out by reader B (#928)

Word for word. "Path finder document" is `docs/sc2-path-finder.md`, "mesh question" is `docs/sc2-mesh-question.md`, both as of commit 60b10af7. Numbers are those of their day, many counted with a live enemy: they prove nothing. What holds today is printed by `profiler/compare-walks.py --check`.

#### Path finder document, "Corner points", first lines and table

*Why it left:* history of the ten small rules; the edge of P0 upper right was wrong (it goes to P3); the numbers of walks were counted with a live enemy; the nexus top side is undecided.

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

#### Path finder document, "How the point is rounded"

*Why it left:* numbers of loops and the date; the exception at P2 was missing.

- **How the point is rounded (2026-12-26, #916).** SC2 takes the direction from the left to the right end of the edge, as the worker crosses it, in 4096ths, times 1280, and rounds *down on the map's axes*. The left point is the left corner plus that, the right point the right corner minus that. So the same corner on the same edge gives places 1 fp apart, depending on the side it is passed on and on the base:

  | Corner, edge, real map | Corner on the left | Corner on the right |
  |---|---|---|
  | P2 lower left to the nexus, top base | (-1263, -211) | (-1263, -210), 345 of 345 loops |
  | the same, bottom base | (-1263, 210), 292 of 292 | (-1263, 211) |
  | P5 lower left to the nexus, bottom base | (-820, 983), 211 of 211 | (-819, 984), 232 of 232 |
  | P2 upper left to P4, top base | (-573, 1145) | (-572, 1146), 143 of 143 |
  | P0 lower right to the nexus | (-211, -1280) on the top base, 729 of 729 | (-210, 1280) on the bottom base, 741 of 741 |

  After rounding, the point is pushed out until it is 1280 fp from the footprint: *the same push that keeps a worker 1024 fp away* (`ClearancePush`), only farther. The two kinds of edge need no code of their own (2026-12-26: no loop of 8978 walks changes). Only the slanted sides of a nexus do; nothing is recorded there. Lengths compared with 1024 fp are SC2's whole-number lengths.

#### Path finder document, footprint shapes and references

*Why it left:* history of our own mistake about the geyser; the two wrong rules of others are rows 56 and 57 of the dead ends.

- The footprint shapes are in SC2's data (`FootprintData.xml`, `Shape/Offsets`, SC2GameData): patch 2 x 1, nexus the octagon (+-1, +-2.5), (+-2.5, +-1). A free geyser has 16 corners, (±0.5, ±1), (±0.75, ±1.25), (±1.25, ±0.75), (±1, ±0.5): a square of 2 x 2 tiles with a slanted ear on each corner. With a building on it, it is an octagon (+-0.75, +-1.5), (+-1.5, +-0.75). **The data comes in layers, and a later one replaces an earlier one** (`liberty`, `swarm`, `void`, `voidmulti`): the plain square, given here until 2026-12-26, is the one of `liberty.xml`; `void.xml` replaces it. Always read all layers. Patch and nexus are not replaced.
- *What the references say (read again 2026-12-23).* Blizzard's talk (GDC 2011), as summed up in gamedev.stackexchange 191954: A* and a funnel on a constrained Delaunay triangulation, and a unit stores only the next two steps of its path. The clone `liyihai-official/cis5603` (`sc2_pathing/sim/navmesh.py`) shortens every triangle edge along itself by the radius: right at every patch, but (1263, -210) at the nexus where SC2 has (1280, -210). It also turns 1:1 cliff steps into 45 degree edges; SC2 does too (chunk T). The rule in jdxdev "RTS Pathfinding 3" (corner moved at right angles to the average of its two neighbouring edges) is wrong: (1276, -106) at P0 where only (1280, 0) fits.

#### Path finder document, the clear line

*Why it left:* old counts, dead ends in the text, and a line that ends exactly 1024 fp away was told as recorded.

- A straight line is walkable when it passes every footprint at more than 0.25 tiles (1024 fp), measured square to the line. When a worker chooses its route, the line counts up to the target's *centre*, also inside the target's footprint: 555 of 556 different recorded starts (rung 1i; measured to the edge, 8 are wrong). A line that ends at the target's footprint exactly 1024 from another is blocked (rung 1h). The exact limit (2026-12-24, rung 1j): SC2 takes the direction as a unit vector in 1/4096, multiplies it by the clearance rounding down, shifts the line sideways by that and asks on which side the corner is. That gives a limit near 1023.8 fp on the way to P6 and 1024.5 on the way home, and it fits all 441 different positions round P1, P3 and P4 where a worker kept its point or let go. The exact distance does not fit, nor do 2688 forms of the cross product in 20.12.

#### Path finder document, when a point is dropped

*Why it left:* counted with a live enemy, two examples from such a recording; "none against it" is wrong at P4 and P2; the fixed 395 is row 59 of the dead ends.

- **It drops the point when it is nearer than the worker's last step was long** (2026-12-23). 846 different switches on record, at speeds from 276 to 720 fp per loop, none against it. These are the groups in which the worker's steps show the switch itself. In the other 531 the point was given up earlier for another reason (the line is clear, or a mesh point comes next) or merely lay in line with the real aim. Two of those pass a point nearer than their step while seeming to head for it, both in `production-ramp-36w` with the opponent alive: at loop 3874 the steps rule the point out as the aim, at loop 5321 they also fit aims far beyond it. The closest calls: kept at 0.035 fp more than the step, dropped at 0.96 fp less. The earlier fixed 395 was the speed with which most workers come home round P0. A worker with 513 to 595 drops it at up to 570.

#### Path finder document, "One path finder", state and path

*Why it left:* dates, chunk names and what was before; two rules were missing (the triangle that holds the centre, straight to the target also when setting off).

**Rung 1o, #916, found 2026-12-25, in the game code since 2026-12-28.** It stands twice: in Java (`BaseLayout` with the footprints and the ground, `GroundTriangles`, `PathFinder`, `SimulatedWorker.displacement`) and as a script, `profiler/path-finder.py`, in which ideas are tried first. `PathFinderTest` compares every aim and every step of both on all recorded walks, those sent on to another patch too; a change goes into both in one commit. It needs none of the ten small rules the game code had before. It is the way games usually do it: a mesh, a funnel, smoothing by line of sight, and following the points.

*State:* the levels and the open faults stand in one table, written by a script: `docs/sc2-worker-ladder.md`, "Where we are". No other place gives today's score. Recordings with a live opponent are not read since 2026-12-28 ("Only recordings without an opponent" in the log). Counts with a date, here, in the log and in "What does not work", are those of their day: up to 8978 walks before 2026-12-28, 5679 of them with an opponent, 3299 on that day, 9280 with the new files. This part says how the rule stands now; the log after it says how each part was found, with the dead ends.

*The path*, one way for every search, out and home:

1. Triangles between the corners of all footprints and of the ground's edge (constrained Delaunay). The edge comes from the pathing grid SC2 gave us, in whole tiles (since 2026-12-26; before, a coarse frame drawn by hand). **Every inner corner of that edge is cut at 45 degrees, one tile along each wall** (since 2026-12-28, chunk T), so a staircase of single tiles becomes one slanted line through its outer corners. The target can be walked through. **Its corners on the side of a patch made earlier are left out, and a triangle whose middle lies exactly on its side is shut** (since 2026-12-28, chunk F). **Where four or more corners lie on one circle, the one that came into the mesh last is cut off by itself** (since 2026-12-28, chunk I): footprints in the order SC2 made them, corners in the order of its `FootprintData.xml`, then the ground's edge.
2. A\* through the triangles, pulled tight (funnel). It goes from edge to edge by the nearest point of the next (shortened) edge, adds the straight distance to the target, and a triangle is done when the first way to it comes up in the search, as in any A\* (since 2026-12-28; before, it was done as soon as a neighbour had seen it). Every edge is shortened by 1280 fp at a footprint's corner, the target's too. So the place where the target is entered can be a point of the path. It is a point like any other (since 2026-12-28, rows 28 and 29 in the small table; before, the worker steered for the centre instead, and the point was kept out of step 4). Only the points of the finished path are pushed off the footprints in the way, to 1280 fp (since 2026-12-26, chunk D2 below; before, the ends of the edges were pushed first and the path pulled tight round them).
3. Points nearer than 1024 fp to the worker are left out, and so is every point nearer than 1024 fp to the one before it (the second half since 2026-12-27, chunk O). Not the point the worker is on its way to, unless it is the last one (chunk A). "The last point" is the last one after this step.
4. A point goes when its neighbours see each other (the clear line of rung 1e). The line must pass the target's own corners at 1024 fp too (since 2026-12-26, chunk F2), except when the point in question is the place of entry, which lies at such a corner. From the worker on (since 2026-12-27, chunk P).

#### Path finder document, "Walking" and "The step"

*Why it left:* dates and chunk names; the exceptions at P4 and P2 were missing.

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

#### Path finder document, table of the small rules

*Why it left:* the small rules are gone from the game code.

| Small rule | Why it appears |
|---|---|
| First point first on the way out, the cheapest on the way home | Funnel and smoothing; there is no difference between out and home |
| Diagonal points | Funnel. The point lies on an edge inside the target |
| Letting go within 1024 fp, way out only | Only the *last* point is let go there. On the way home from P3 the entry into the nexus follows, so it is not the last |
| One more point round the corner, only one | The three points at the nexus corner lie within 1024 fp of each other, so the first counts as the last and is let go of early. The new search leaves out points within 1024 fp; the third is 1010 fp away |
| No second point when its edge ends at the target | Smoothing |
| Looking again while walking | A blocked leg is searched again |
| A point within 395 fp skipped from rest | Points within 1024 fp are left out |

#### Path finder document, "Settled" and "Not settled"

*Why it left:* the time was wrong (15 seconds; it is about a minute); P0 rests on 66 starts now, not on one walk.

**Settled: do not work these out again.** Every line of the next table is a rule of the script, with the walks that are lost without it. A session that doubts one runs `compare-walks.py <part>=0` first (15 seconds) and needs a clean recording that speaks against it, not an argument.

**What holds them: `profiler/compare-walks.py --check`, run in the Maven build by `PathFinderScriptTest`.** It fails when

- a walk is wrong that is not in `profiler/path-finder-open.txt`, a listed one gets worse, or its fault has another name
- recordings are missing; those of `noenemy/` it reads are listed in `profiler/path-finder-recordings.txt`
- a finding in `profiler/path-finder-facts.py` does not hold: the order in which SC2 made the footprints (from the unit numbers), the cuts of the mesh with the open and shut sides, SC2 going the same way from the same place, and where it changes from one way round to the other
- the progress table in the ladder is not the one of today

`compare-walks.py --parts` switches off every rule in turn and fails when no walk needs it. All of this was tried on 2026-12-28 by breaking it: each rule switched off, each finding made wrong. **A new finding becomes a check in `path-finder-facts.py` in the same commit;** one that stands only in this document is worked out again some day. Failed ideas are code in `path-finder-ideas.py`, run by `compare-walks.py --ideas`; "What does not work" says why each was tried.

*Not settled, each on one or two walks:* P0's corner (126, 166), left out by the rule, one walk against it; the ground's edge after P3 and clockwise, one place on each base; the cut between P1 and the lower geyser, one walk each way.

#### Path finder document, table of the parts

*Why it left:* written by a script now: `profiler/path-finder-parts.txt`.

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

#### Path finder document, "What limits it"

*Why it left:* the first line is wrong (66 walks from P3 to P0 are recorded); old recordings with a live enemy; solved walks.

*What limits it.*

- No walk is needed from P3 to P0, nor from P6 to P1 (`rest`) or P2 (`sent`): the worker already stands inside the outline of the second patch. At P6 that depends on the side it stands on.
- *Thin.* The rule was worked out on recordings from one map.
- *Where four or more corners lie on one circle*, five places on both bases show SC2's cuts. That the ground's edge comes after P3 and runs clockwise rests on two of them.
- *Still open:* (`corner-s2-a` 46 and `like-for-like-24w-run6` to P7 are exact since 2026-12-26, `like-for-like-24w-run6` to P1 since 2026-12-27.) `corner-s1-a` 2 loops instead of 46, both past P4 (22 before chunk T: the cliffs were the cause after all); it is fault P. `p2p-rest-p5-p6-top` 141 is exact since 2026-12-28.
- *What failed:* the table "What does not work" below.

#### Path finder document, "Nobody comes nearer", order of the sides

*Why it left:* how it was found, old counts, the table of cases; the other orders are row 65 of the dead ends.

- **It pushes off one side after the other (found 2026-12-27, chunk G2b; `ClearancePush` and the script).** The sides are taken once round the footprint as it lies on the map: bottom, right, top, left. Each side pushes along its own length and at its corners. Only the lower left corner, where the round begins and ends, is left to the left side: the bottom side does not push there. (Until 2026-12-28 the rule said that no side pushes at the corner it shares with the side before. For the other three corners that changes nothing, at none of the 63 million places on and round a patch: whoever was pushed off a corner is far enough from it already.) So every corner is handled once, as above; but a worker beside a side and nearer than 1024 fp to its corner can be pushed off that corner first and off the side afterwards, and then loses a few fp along the side:

  | Corner on the map | Beside the left or right side | Beside the top or bottom side |
  |---|---|---|
  | Upper left | corner first (25 loops) | side only (13) |
  | Lower left | side only (19) | side only (5), corner first (1) |
  | Lower right | corner first (4) | not on record |
  | Upper right | side only (4) | not on record |

  It is the same on both bases when the map's own axes are used, which is why it looked like a difference between bases. Example, `corner-s3-b` 86, loop 11: 876 fp off the side and 265 from P7's corner, SC2 is 31 fp behind the plain push, the rule gives 31. 19 walks exact, none lost. *Not checked apart:* the placed probes (`push-placed-*`) do not hold the place that was asked for. Order: 24 orders with both corners at each side win up to 21 and lose at least 5; of six orders with one corner each this one leaves the fewest wrong loops. Only "top or bottom before left, bottom before right" is really shown.
  A corner point of the mesh is pushed off one side only, the one its edge runs back along: P7's lower left corner + (-1280, 905), not 906.

#### Path finder document, "Nobody comes nearer", evidence

*Why it left:* counted with a live enemy; the failed forms are in the dead ends, "Pushed off".

- So SC2 searches by halving, in whole fp, and keeps the last place outside. It ends 1024.0 to 1025.4 fp from the corner.
- *Evidence without an enemy:* with no push, or a push ending one place further in, `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy` and `LoneWalkTest` turn red (`break-rules.py`).
- *Evidence, older recordings:* all 5230 recorded different step ends round a corner are exact, held in `ClearancePushTest` (`profiler/corner-pushes.txt`, from `push-rest-a`, `push-alone-a`, `push-placed-a` to `-c`; `ClearancePushProfilerTest`, bottom and top base). The deepest starts 233 fp from the corner. `near` stays the step's own end while `far` doubles: moving it along is wrong on 10 of the 28 ends deeper than 512 fp.
- *On older recordings, not used to find the rule:* right on 409 of 499 different pushes with one possible aim. The aim is worked out by a script there; whether the other 90 have a wrong aim or show something else has not been checked.
- Of the 4081 recorded positions nearer than 1100 fp to a patch or the nexus (worker walking to another patch, third loop of its order or later), none is nearer than 1024.
- Only the whole-fp end of our step counts, not where the step began: 32 step ends were reached from more than one start, SC2's end was the same every time. A probe created inside 1024 fp goes to the same place as one that walks there (180 of 180). Other probes nearby change nothing.
- *In the emulator* it made 6 of the then 73 wrong loops exact, with them the walk `pick-p6-s2-bot1`, and none wrong. It matters most for workers sent on in mid-walk, who cut corners.
- *Not on record:* a step that ends inside a footprint, a push off the nexus, and two footprints at once. The emulator then does nothing, does nothing, and takes them one after the other.
- *Dead ends:* every form of position times a factor or direction times a distance, with SC2's own multiply, once or repeated: at most 5077 of 5230 right. They came close because halving gives sums of 1/2, 1/4, 1/8 ... of the place.

#### Path finder document, "The diagonal point"

*Why it left:* no rule of its own any more; the order in which the patches were made was called a dead end here and is the rule; the cut from upper left to lower right is not.

**Settled, rung 1i.** Where a neighbour's corner stands on the edge of the target patch there is one more point: 906 fp beside and 906 fp past the corner, inside the target.

- *What it is.* It lies on the straight line from the neighbour's corner to the target's far corner, 1280 fp along it. That line is an edge of SC2's walking mesh through the free half of the target, a square of 1 by 1 tile. (SC2's unit vector gives 905 both ways, 1279.9 fp from the corner; moved out to 1280 that is 906, see "How the point is rounded" above.)
- *When it is used.* When the straight line to it leaves the point beside the corner on the corner's side. That point is not needed then. The two are in line when the line passes the corner at 1280 * cos 22.5 = 1182.6 fp. Recorded: beside at 1179.3 and less, diagonal at 1186.0 and more, on both bases.
- *Where it exists.* P0's corner for P3, P4's for P5: always. P7's for P4: on the top base only. The square on P4 has a fourth corner standing on it, P5's, so the mesh can be cut either way there. On both bases SC2's cut runs from upper left to lower right on the map. On the top base that is the edge from P7's corner; on the bottom base it is the other one, and P7's corner has no diagonal point.
- The direction of the cut rests on one square on each of two bases. Another map may show more.
- Dead ends: patch creation order (tags); a full octagon round every corner (past P2 to P6 nine starts would then take a diagonal point and do not).

Evidence: `lone-s30-p4-b` and six walks among several workers became exact on every loop, and the recordings `corner-s1-a` to `corner-s3-c`, made to test this rule with starts on both sides of the limit, follow it.

A lone worker can have more than one stable cycle: on P0, bottom base, it settles at 105 loops from SC2's recorded deposit point and at 107 from the EM's spawn point. Compare cycles only from a recorded SC2 position.

#### Mesh question, state

*Why it left:* old totals.

The single step is solved. Given the point the worker steers for (the "aim"), my rule gives the next position exactly. So I can work backwards: for each recorded loop I can list every aim that would give SC2's step. **What was missing is the rule that chooses the aim.** Most of it is found now (2026-12-27): a constrained Delaunay mesh, an ordinary A\*, a funnel, and leaving out points by line of sight. What is left are the questions at the end.

As a script this is exact on every loop of 10646 of 10813 recorded walks (2026-12-28), on 6501 of 6503 between the main building and the minerals. The others are nearly all from one mineral patch to another. Only games without a live opponent count.

#### Mesh question, the ground

*Why it left:* history.

- Geysers, centres (121.5, 166.5) and (131.5, 156.5), 16 corners each: (+-0.5, +-1), (+-0.75, +-1.25), (+-1.25, +-0.75), (+-1, +-0.5) (from SC2's FootprintData.xml, layer void; until 2026-12-26 this said squares of 2 x 2, the shape of the older layer liberty)
- The edge of the walkable ground follows the tiles of the pathing grid, but every inner corner is cut at 45 degrees, one tile along each wall (found 2026-12-28; 90 loops of two walks fit points on edges to (137, 166) and (132, 171), to the fp)
- The patch or nexus a worker is sent to does not block it, but its corners are still corners of the mesh. Except: a corner of the target patch on the side of a patch that was created earlier is left out, and a triangle whose middle (mean of its corners) lies exactly on the target's side is shut (found 2026-12-28, 62 walks won, 2 lost)

#### Mesh question, table of points

*Why it left:* numbers of walks, partly with a live enemy.

| Corner | Point | Mesh edge leads to | Certainty |
|---|---|---|---|
| P0 lower right (126, 165) | (1280, 0) | P5 (128, 165) | the only possible value, 119 walks |
| P0 upper right (126, 166) | (1280, 0) | along the lower side of P3 | the only value, 16 walks |
| P2 lower left (130, 161) | (0, -1280) | P1 (130, 160) | the only value, 15 walks |
| P4 upper left (129, 165) | (-1280, 0) | along the lower side of P5 | the only value, 14 walks |
| P7 upper left (130, 164) | (-1280, 0) | along the lower side of P4 | the only value, 8 walks, mirrored base |
| P2 upper left (130, 162) | (-1280, -572) | the nexus | the only value that fits all 51 runs |
| P2 lower left (130, 161) | (-1263, -211) from above, (-1263, -210) from below | the nexus | 170 of 177 and 27 of 27 runs |
| P4 lower left (129, 164) | (-635, -1112) and (-1112, -635) | the two upper right corners of the nexus | 63 of 65 and 196 of 202 runs |
| P0 upper right, on the way to P3 | (906, 906), not 905 | P3's far corner (127, 167) | exact |
| Nexus right side, upper end (127, 160.5) | (1280, -210); y from -204 to -214 fits | P1 (130, 160) | walks A, B, C below |

#### Mesh question, "What does not fit"

*Why it left:* counted with a live enemy; P0 rests on 66 starts now.

1. **Which side of the target is open: nearly solved** (2026-12-28). SC2 never enters P7 by its left side, nor P5 by its right one, though that is shorter; it does enter P4 and P6 by such sides. The two rules under "The ground" give all of it but one walk, P3 to P0, which goes in by P0's right side, where the same triangle should be shut.
2. **Ties: solved** (2026-12-28). Where four or more corners lie on one circle, SC2's cuts are those of a mesh built corner by corner, where a new corner exactly on the circle of a triangle leaves it alone. Footprints come in the order of their unit numbers (this base P3 P2 P4 P1 geyser P6 P7 P5 geyser P0 nexus, mirrored base P3 P1 P0 P4 geyser P5 P2 P6 geyser P7 nexus), corners in the order of `Shape/Offsets` in SC2's FootprintData.xml, then the edge of the ground, clockwise. This gives every cut that a point tells.
3. **A step that is too long.** The push that keeps a worker 1024 fp away from a footprint can make a step longer than the top speed of 720 fp. (A step that is longer by rounding alone, without a push, is always cut back, 74 loops.) After a push SC2 does one of two things, both exact in whole fp: it cuts the step back to 720 along its direction (20 loops), or takes the middle between start and pushed end (57 loops). Starts nearer than 1025.7 fp to the corner are all halved, starts from 1033.5 fp on are all cut; between them both occur.
4. **Round the main building (walks D and E), move orders to a point.** On walk D the first aim lies on a line that passes the corner (123.5, 46), in the coordinates of that walk, at 1266 fp, less than 1280. If the point is 1280 from the corner, it lies 21.2 degrees from the vertical. No mesh edge I know leaves the corner in that direction. On walk E, round the open side at corner (125.5, 51), it would be 2.9 to 3.0 degrees. Not looked at again since the rules above were found.

#### Mesh question, "What I tried", two lines

*Why it left:* counted with a live enemy.

- For the way into P7: eleven measures of length, searching from the target, a surcharge for such sides, closing them all (289 walks to P4 lost), Demyen's lower bound, the order of building.
- Other workers do not seem to matter: of 1377 starting places recorded more than once, only 12 gave two different walks, and those had another cause.

#### Mesh question, the step rule

*Why it left:* the slow case was missing, so the second step of a walk that turns came out wrong.

```
speed = clamp(min(length(v), 720) + 40, or - 40 when braking; 40 .. 720)
d = normalise(aim - position)
u = d                 from rest, or when length(aim - position) - speed <= 1536
    normalise(v)      otherwise
v = cut(normalise(16*d + 15*u) * speed / 4096)
if x*x + y*y of v > 720*720:   v = normalise(v) * 720 >> 12       (5, 720) becomes (4, 720)
position = position + v
```

#### Mesh question, questions 1 and 2

*Why it left:* P0 rests on 66 starts now; more ways are wrong than those to P6, and the other measure is the worse one today.

1. Is it known that an engine leaves out a corner that lies on an edge already in the mesh, and decides by a triangle's middle whose it is? That gives the shut sides of P7 and P5 and the open ones of P4 and P6, but one walk from P3 to P0 speaks against it.
2. Which length does the A\* compare? The mesh is known now, but SC2 still goes the other way round a patch than an A\* that measures to the nearest point of each edge, nearly always on the way to P6. Measuring to where the straight line to the target meets the edge is better, not right.

#### Dead ends, "What does not work", first lines and rows 3, 4, 10, 15, 19, 24, 26, 27, 32 and 33

*Why it left:* rows without a clean count say so now or were counted again; the first lines did not name them. Rows as of commit 60b10af7, word for word.


**Read this before trying an idea, and name the row it is closest to.** It is the only list of failed ideas for rungs 1o and 1p; the log below points here by number. **The ideas are code: `profiler/path-finder-ideas.py`.** `compare-walks.py --ideas` (a minute) runs each on the script of today and writes `profiler/path-finder-ideas.txt`; today's won and lost stand there, the numbers below are those of the day an idea was tried. An idea that has become right shows itself there: six did. The gate fails when the ideas were counted with another state of the script, and when a row here has neither code nor a reason why it has none. An idea comes in here with its numbers, and there with its code, in the same commit in which it fails. Trying one again needs a reason why the result can be different now, and the new result goes into the same row.

**Every number here from before 2026-12-28, and those of that day unless they say otherwise, count walks with a live opponent, which are no evidence.** An idea that lost very many walks is most likely still wrong; one that lost a few may have been thrown out by them. Those rows were tried again without an opponent on 2026-12-28 (chunk U): row 3 was half right, rows 5, 7, 11, 12, 18, 25 and 29 stay wrong.

Won and lost are exact walks, on the day of the test. "P7's pocket" is the inner corner where a patch stands against its neighbour: P7's left side under P4, P4's left side under P5, P0's right side under P3, P3's lower side beside P0.

| No. | Idea | Result | Tried |
|---|---|---|---|
| 3 | A corner of the target that lies on the side of a patch made earlier is left out, and every triangle across the target's side is shut | The first half is right (table below). The second half, for every such triangle, loses 606 walks at P6 (44 / 606). Corners left out of every footprint, not only the target: 62 / 944 | 2026-12-27, U |
| 4 | A fixed extra cost for a pocket | P4 takes the side from 1594 fp on, P7 not even at 2545. At P6 the limit is another for each start | "choice of side", F3 |
| 10 | The outer frame of the mesh moved in seven ways | Changes no walk. Cutting the inner corners of the real edge is something else and right (chunk T) | "choice of side" |
| 15 | Turning any other cut, for the ways to P6 | 673 variants; on the top base never fewer than 26 of the walks go the wrong way | G1 |
| 19 | Take the new path only when it puts a point in between, or when its first point is in sight | 84 and 85 lost | D2 |
| 24 | The line must cross every shortened edge of the mesh | 923 lost | F2 |
| 26 | A footprint the worker already stands close to does not block the line | To the target: SC2 keeps its point on more than 2000 such loops. To the next point: it keeps P2's point at 1024 to 1095 fp with everything in sight. "Only when the line comes nearer than the worker is" changes no walk | **Twice**: rung 1e, P |
| 27 | The triangle the worker is in decides | Some let go on entering it, others one loop later | P |
| 32 | Halve the speed before the step; work back from the push to the step's end; cut again until it is short enough | 3 of 57 right; 200 to 500 places fit each loop; SC2 stops after one cut | G2c |
| 33 | One number that decides between cut and halved | 56 measures, none without an exception. One splits all 77 loops (how near the footprint the unpushed step passes), but its limit can be anywhere from 1003 to 1014 fp | **Twice**: G2c, from Q |

## Part C. §1 to §6: recording, solved issues, accuracy, movement, minerals, gas

### What left part 4 of the physics document (#928, reader C)

Word for word as it stood on 2026-12-29 in `docs/sc2-physics-constants.md`, from "Recording SC2 Baselines" to §6. **History only: nothing here holds for today.** Where one line of a table or passage changed, the old line is here. Many of the counts come from recordings with a live enemy and are no evidence.

#### §0 "Recording SC2 Baselines"

*Why it left:* No word about the seed, and the list of recorders without a check for a live enemy was out of date.

**Always record with `-Psc2`.** The profile also removes the opponent (see "A live opponent changes our recordings" above). The files under "No evidence: a live enemy" in `sc2-recordings-index.md` were made without that: draw no rule from them, at any loop. After recording: `check-recordings.py --all`, commit, `compare-walks.py --ideas`, then `--pin`, `index-recordings.py`.

**Record SC2 profiler data (per-loop worker positions for calibration):**
```bash
### SC2 profiler tests are tagged @Tag("sc2") — excluded from default surefire.
### Use the -Psc2 Maven profile to include them.
mvn test -Psc2 -pl quarkmind-sc2 -Dtest=WorkerPhysicsProfilerTest#profileDebugCreate1w
```
SC2 is launched automatically by `QuarkusSC2Transport.connect()` — it reads the executable path from `~/Library/Application Support/Blizzard/StarCraft II/ExecuteInfo.txt`, launches with `-listen 127.0.0.1 -port 8168 -displayMode 0`, and connects via WebSocket. **Do NOT launch Battle.net** — the test drives SC2 directly via the binary, not through the launcher. Maps must be in `~/.quarkmind/maps/` (e.g. `TorchesAIE_v4.SC2Map`). The SC2 binary is x86_64; Rosetta 2 is required on Apple Silicon. Most recorders write to `src/test/resources/profiler/noenemy/` and refuse to write when an enemy lives on (`ProfilerRecordingWriter`, `EnemyWatch`). `WorkerPhysicsProfilerTest`, `PathingDistanceProfilerTest`, `SustainedMiningOrderTraceProfilerTest` and `PatchToPatchWalkProfilerTest` still write to `profiler/` without that check, and the first two do not write `opponentRemoved` at all: change them before using them.

**Known issue (2026-12-09):** SC2 retail builds Base98310+ broke API mode on macOS (s2client-proto#214). The binary exits with code 1 immediately from CLI. **Workaround:** A sideloaded Base96883 engine at `~/.quarkmind/sc2-96883/` restores API mode. The `%sc2` profile config points `starcraft.sc2.executable-path` at this engine automatically. Profiler tests accept `-Dstarcraft.sc2.executable-path=...` to override.

**If the sideloaded engine is missing (`~/.quarkmind/sc2-96883/` does not exist), rebuild it:**

#### "Resolved Issues — Quick Scan"

*Why it left:* The index keeps only what stops somebody from working on a solved thing again, each with the place to read and its test.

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

#### "Current Accuracy": when each table was measured, and the route table

*Why it left:* Dates and commits of older code; stay or leave was counted before #925.

**Taken again on 2026-12-28 after a patch became free on SC2's loop (#924)**, against recordings without an enemy: the route table, the balances, the runs with SC2's own build times and the mean walks. Nothing was tuned. The text below on older runs: **Measured on 2026-12-25**, on TorchesAIE terrain. The routes and the balances with a fixed number of workers are from `5194c552`, 4 walks of rung 1j open; there "before" is after the push out to 1024 fp, earlier the same day. The mean walks are from `172c01d6` and were not measured again. Nothing was tuned. In the tables with a fixed number of workers and gas every number is the same with the physics engine off and on (`DualRunCalibrationTest#totalsAtTheLastTick`, `-Pdiagnostic`, prints both). The pinned runs and the walk distances were measured with the engine off. Elsewhere "before" is 2026-12-24 after rung 1m, `e9e4476e`; between the two only the way round corners changed.

**Route** (the measure that counts, `RecordedWalkReplayTest`, no terrain):

| | Exact | Of |
|---|---|---|
| One worker alone, patches | 8 | 8 |
| Recorded walks under one order | 9736 | 9804 |
| Loops of these walks | 304553 | 305286 |
| Stay or leave at a taken dock | 11948 | 12644 |

**Minerals, fixed number of workers, balance at tick 304** (playbooks `cal-mineral-*`; the first column is the name, the second the workers really there at the end):

#### "Current Accuracy": minerals with a fixed number of workers

*Why it left:* The column "before #924", older sets of seeds and the story of the lock. The numbers of today stayed.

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

#### "Current Accuracy": the start with 12 workers

*Why it left:* Totals before #925 and the same fact twice. The numbers of today stand in the table.

**The start with 12 workers:** on all 6000 loops (bottom) and 5547 of 6000 (top) a worker stands exactly where SC2's does (#925, 2026-12-29), when the emulator handles the workers in the order SC2 did, which the recordings have; before #925 on 4664 and 4016. All 12 and 11 of the 12 are exact on all 500 loops (`GameStartTest#afterTheFirstWalkMostWorkersAreExactAndTheOthersGoElsewhere`). Without SC2's order the emulator's own shuffle gives either these numbers or 5094 loops on both bases: two workers land together on loop 46, and the one handled first gets the free patch (`#whoOfTwoThatLandTogetherIsSentOnHangsOnTheSeed`). All of the first 40 ticks have SC2's minerals with 2 of the emulator's seeds 42 to 49, among them 42, which it uses; with the other 6 one tick differs. Before #925 it was 30 of 40 (`DualRunCalibrationTest#mineralsInTheFirst40Ticks`). What is left with SC2's order:

- *Another way,* top base only: one goes to the right patch, P6, but round the other side (fault G1 of rung 1p).

#### "Current Accuracy": SC2's own build times

*Why it left:* Printed, not pinned by any test, and changed since. The numbers of workers at the second base were counted when Terran and Zerg stood at the wrong place.

**Minerals and gas with SC2's own build times** (`pinned*` tests of `DualRunCalibrationTest`; last tick of the recording, 304 for one base, 449 for two):

| Playbook | Minerals SC2 | EM | | Gas SC2 | EM | Workers SC2 / EM |
|---|---|---|---|---|---|---|
| One base, probes only | 3695 | 3590 | −2.8% | – | – | 36 / 36 |
| Two bases, Protoss | 3560 | 2510 | −29.5% | 1700 | 1220 | 75 / 75 |
| Two bases, Terran | 2440 | 2050 | −16.0% | 1072 | 1024 | 73 / 73 |
| Two bases, Zerg | 3000 | 3355 | +11.8% | 1304 | 1496 | 77 / 77 |

The SC2 gas of the two-base runs is no evidence (building beside the geyser, §4). Against the old recordings the emulator had 2115, 6374 and 3765 minerals: it follows SC2's build times, which are others now. Terran had 4785 and Zerg 2615 minerals until they stood at the right place. Before #924 it was 3070 for one base, then 2030, 1670 and 2920.

The two-base numbers say little about the worker walk. The second town hall of these recordings does not stand at a mineral line, and SC2 lists no worker mining there at the end. The emulator gives it every patch within 12 tiles: none for Protoss (it then makes up 8), 11 for Terran, 2 for Zerg. At the end it has 46 (Terran) and 49 (Zerg) of its workers mining there. Rung 11. (Counted when Terran and Zerg stood at the wrong place; not again.)

#### "Current Accuracy": gas with 3 and 6 workers

*Why it left:* SC2 numbers with a live enemy.

**No evidence (2026-12-28): in all these gas recordings the building stands beside the geyser, see §4 "What SC2 does, as far as recorded".** **Gas, fixed workers, at tick 304** (earlier versions of this document said 100 ticks, which was wrong): 3 workers SC2 552, EM 672 (+21.7%). 6 workers SC2 1204, EM 1252 (+4.0%; 1312 before the push out to 1024 fp, 1240 before #897; not traced: gas walks are rung 1l). SC2 itself gives 1044 or 1204 for 6 workers (five runs, #688).

#### "Current Accuracy": mean walk to the patch

*Why it left:* SC2 numbers with a live enemy, emulator numbers of older code, and the text itself says that unlike things are compared. The share of trips sent on was counted with a live enemy.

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

#### "Current Accuracy": confidence levels

*Why it left:* "Calibrated" allowed replays and runs with a live enemy.

- **Exact** — SC2's recordings and the emulator agree to the fp and the loop, and a test in the table "Settled rules" (§0) holds it
- **Calibrated** — validated against oracle replays, real SC2 API measurement, or dual-run comparison
- **Published** — from authoritative community source (Liquipedia, LotV balance data) but not independently validated
- **Estimated** — approximation from community values, needs calibration
- **Placeholder** — stub value, known incomplete or wrong

#### §1 "Game Timing"

*Why it left:* Said shorter; "community speeds are pre-scaled" is not always true.

| Constant | Value | Source | Confidence |
|----------|-------|--------|------------|
| Game loops per second (Faster) | 22.4 | 16 Hz normal × 1.4 | **Published** — SC2 engine spec |
| Loops per tick | 22 | Engineering choice | N/A |
| Tick duration | 0.982s | 22 / 22.4 | Derived |
| Normal-to-Faster multiplier | 1.4× | SC2 engine spec | **Published** |

**Scaling rule:** SC2 data editor stores values at normal game speed (16 Hz). Unit speeds in community sources are pre-scaled ×1.4. Acceleration and other per-second² constants must be scaled by ×1.4² = ×1.96 (not ×1.4) because they are time-squared quantities — each factor of 1.4 in game speed applies twice. Per-second¹ quantities (turn rate) scale by ×1.4. Per-loop profiler validation (#768): the acceleration of a worker is exactly 40 fp per loop, per loop = 4.9 u/s² = 2.5 × 1.96. See #585 audit, corrected #768.

#### §1b "Determinism and Randomness"

*Why it left:* Rewritten with the rule first. The variance of cycles (#634) was counted with a live enemy, auto-targeting had no source, there is no second shuffle at the end of a tick, and the story of #843 is told.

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

#### §2 "Worker Movement"

*Why it left:* Settings are told in §19.

The rules are in §0 "How a worker walks" and "How SC2 takes one step". The constants:

| Constant | Exact value | In tiles and seconds | Confidence | In code |
|----------|-------|------|------------|-----------------|
| Top speed | 720 fp per loop | 3.9375 u/s (Probe 2.8125 at normal speed × 1.4) | **Exact** | `VelocityBlend.CAP` |
| Acceleration and braking | 40 fp per loop, per loop | 4.9 u/s² (2.5 at normal speed × 1.96) | **Exact** | `VelocityBlend.ACCEL` |

- Changing `starcraft.physics.worker.speed`, `acceleration` or `deceleration` does not change the walk in any set-up. The acceleration does nothing at all since #897 (army units have their own 4.9 in `PhysicsUnit`). The speed and the deceleration still set the gas entry distance (§4).
- `ARRIVAL_THRESHOLD` (0.07) only counts for targets without an outline: gas buildings, transfers to another base, points on open ground.
- The cross-check of 4.9 u/s² against 6076 recorded loops (#768, #777) is in the history file.

**Unit speeds (36 types mapped):** §2b.

#### §2b: table of unit speeds

*Why it left:* From Liquipedia, 11 of them wrong. Compared with SC2's data and recordings now.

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

#### §2b: table of collision radii

*Why it left:* Five differ from SC2's data.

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

#### §2b "Physics engine"

*Why it left:* Said shorter.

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

#### §2b: pathfinding architecture, NavMesh construction and pathfinding

*Why it left:* Said shorter; speeds of the code on one machine and numbers of issues that are done.

Workers and army units use different pathfinding stacks:

| | Workers | Army |
|---|---------|------|
| **Pathfinder** | Mining at the own base: SC2's path finder (`PathFinder`) and nothing else (#897, #916). Gas walks, transfers and workers coming from another base: NavMesh funnel (`NavMeshPathfinder`, single zero-clearance mesh) | NavMesh funnel (`ClearancePathfindingMovement`, 7 per-radius meshes) |
| **Obstacle layer** | Mining walks: footprints of the other patches and the own nexus. NavMesh: portals whose middle is not walkable are skipped; patches are circles (r=0.5) on `TerrainGrid` | NavMesh containment relaxation + building footprints via `enforceWall()` (#819) |
| **Movement** | `SimulatedWorker.moveOneLoop()` in every set-up, physics engine on or off (#897) | `PhysicsUnit` waypoints via `PhysicsEngine` |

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

`NavMeshPathfinder.findPath(from, to)`:

1. **Locate** — `SpatialIndex` grid lookup (O(1) amortised). 8×8 cell grid buckets triangles by AABB; `locate()` checks only the cell's candidates. TorchesAIE: 3.44 µs/lookup (linear scan) → 0.10 µs/lookup (spatial index), 34× speedup (#813).
2. **A\* over triangles** — edge cost = portal distance × sampled movement cost. `averageMovementCost()` samples `TerrainGrid.movementCost()` at 0.5u intervals along centroid-to-portal segments; RAMP tiles cost 1.5× (#806). Skips portals whose midpoints are unwalkable.
3. **Simple Stupid Funnel Algorithm** — produces smooth any-angle waypoints from the portal sequence. Orients portal left/right by cross-product against neighbor centroid.

#### §2b "Clearance-aware movement"

*Why it left:* SC2 does not grow obstacles and has no clearance for each cell. The table of radii stood here a second time.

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

#### §2b "NavMesh rebuild on obstacle changes"

*Why it left:* Told how it became what it is, and named a class the game does not use. The passage is now part of "NavMesh construction" and "Walls and footprints".

###### NavMesh rebuild on obstacle changes

`ClearancePathfindingMovement.rebuildMeshes()` rebuilds all 7 meshes from the current `TerrainGrid` state (#811). `PathfindingMovement.rebuildMeshes()` rebuilds its single mesh (#819). Both called from `registerBuildingObstacle()`, `clearBuildingObstacle()`, and `setGeyserResources()` — whenever the terrain grid changes. `EmulatedGame.navMesh` is also rebuilt eagerly on building events (#819). The rebuilt meshes have holes where buildings/geysers are, producing correct navmesh-quality paths around obstacles without fallback. The worker pathfinder is not rebuilt for buildings: workers see them only through the `grid.isWalkable` check on portal midpoints.

Wall-graze (#810) is resolved by polygon inset in `NavMeshBuilder` — the `buffer(-clearance)` step shrinks the navigable area away from wall boundaries by the unit's collision radius. Remaining diagonal staircase corner clips (#819) are resolved by navmesh containment: `PathfindingMovement.crossesUnwalkable` checks both `mesh.locate()` and `grid.isWalkable()`, and `enforceWall` uses `navMesh.locate()` to relax false WALL hits at positions inside the navmesh.

**NavMesh boundary precision:** Douglas-Peucker simplification (ε=0.25) means the navmesh polygon boundary doesn't perfectly cover all walkable tiles at edges, and doesn't perfectly match building footprints at corners. `enforceWall` uses navmesh as a relaxation (override tile false positives when inside navmesh), not as a pure replacement. Building footprint checks (`insideFootprint`) are retained as a precision backstop.

#### §2b "Army position accuracy"

*Why it left:* Numbers of older code that no test pins, and a reason (a flow field in SC2) that is wrong.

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

#### §3 "Mineral Mining"

*Why it left:* Patch facing and the spread of 24 workers rested on recordings with a live enemy. The constants are in new tables.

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

#### §4: table of gas constants

*Why it left:* Geyser distances were wrong, several rows did nothing or were about collision, which workers do not have.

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

#### §4: gas trip, recordings, two geysers

*Why it left:* The target point was described wrongly. The counts are from recordings with a live enemy or with the building beside the geyser.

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

#### §4 "Gas — Liquipedia vs EM"

*Why it left:* The same constants a second time.

###### Gas — Liquipedia vs EM

| Parameter | Liquipedia | Loops | EM value | Delta | Rationale |
|-----------|-----------|-------|----------|-------|-----------|
| Inside geyser time | 1.415s | 31.7 | 31.7 (`GAS_HARVEST_DURATION_LOOPS`), 32 in effect | 0% | Direct match. SC2 profiler confirms 32 loops inside (#665) |
| Gas cargo | 4 | — | 4 (`GAS_CARGO`) | 0% | Direct match |
| Serial access | 1 at a time | — | 1 (`GasSlot.MAX_INSIDE`) | 0% | Direct match (#682) |
| Max gas rate | 169.61/min | 31.7/delivery | — | — | Theoretical (zero walk time) |
| Rate of 1, 2, 3 workers | 61, 123, 163/min | – | not measured since the walk changed | – | For a geyser at short distance. `LiquipediaGasRateCalibrationTest` compares with it; to be replaced on rung 1l |

#### §4 "Minerals — Liquipedia vs EM"

*Why it left:* The same constants a second time; one sentence is left in §3.

###### Minerals — Liquipedia vs EM

| Parameter | Liquipedia | Loops | EM value | Delta | Rationale |
|-----------|-----------|-------|----------|-------|-----------|
| Occupy time | 1.99s | 44.6 | 46 from landing to cargo | – | SC2's recordings show 46. Liquipedia counts from another point or rounds |
| Pause before return | 0.3571s | 8.0 | post-pickup 8 loops | 0% | Direct match |
| Mineral cargo | 5 (7 rich) | — | 5 (`MINERAL_CARGO`) | 0% | Direct match |
| Max rate / 8 fields | 1206/min | — | — | — | Theoretical (zero walk time) |

#### §4 "MULE (trip-based)"

*Why it left:* "18.8% too low" was older code; SC2's own data is set beside the values now.

| Parameter | Value | Source |
|-----------|-----------|--------|
| Cargo per trip | 25 (`MULE_MINERAL_CARGO`) | Fitted to the total of one playbook (#726), agrees with Liquipedia's 225 per MULE at short distance |
| Standing time at the patch | 66 loops: the 46 of a worker and 20 more (`MULE_MINING_OVERHEAD_LOOPS`) | Fitted to the same total (#717) |
| Lifetime | 1452 loops (64.8s); Liquipedia 64s | Dual run (#613) |
| How it mines | Walks to the nearest patch, mines beside a worker without taking the dock, brings the minerals home, until it expires | #717 |

Both fitted values made up for worker walks that were wrong at the time. The playbook they were fitted to is now 18.8% too low, workers and MULE together (§Current Accuracy). No per-loop recording of a MULE exists.

#### §4: gas rate error, seeded and real geyser positions, distances and angles between geysers

*Why it left:* Statistics of replays and of older code. Real geysers are 7.62 tiles away, both of them. Workers do not collide, so angles between geysers do not matter.

**Gas rate MAPE improvement (#675):** vespeneCollectionRate MAPE at 5-min dropped from 29.9% to 15.3% (aggregate, 236 player runs). Per-race: Protoss 16.1→15.2%, Terran 24.0→13.2%, Zerg 31.8→25.4%. Zerg residual is variance-driven (per-replay cycle differences), not systematic bias.

**Seeded geyser positions (all races):** (15,11) and (11,15) relative to town hall at (8,8) = 7.6u symmetric. **SC2 API positions (#602):** real geysers on TorchesAIE_v4 are asymmetric — 5.7u and 8.5u from Nexus center (avg 7.1u). All 10 calibration baselines now include 32 geyser positions (full map); `DualRunCalibrationTest` filters to the 2 within 12u of the town hall.

**Inter-geyser distances (#671):** Across 118 oracle replays (451 geyser pairs), 8.9% of pairs are less than 5.0u apart. The dominant cluster is at exactly 4.0u — two geysers on the same axis separated by 4 tiles. Min=0.0 (rebuilt geysers), P5=4.0, median=14.9, max=164.8. The old position-based gas slot dedup (`distance < 5.0`) rejected the second geyser at these bases, causing 14% gas building under-count at 5-min. Fixed by tag-based dedup in #671.

**Geyser angular separation survey (#693):** Across 744 replays (51 maps, 1488 base pairs), 8/51 maps have close-angle geysers (<40° from TH center). Tightest: Mothership LE at 29.7° (4.0u inter-geyser), Turbo Cruise '84 LE at 31.9° (4.0u). However, the minimum walk path separation at the midpoint is ~2.0u across all maps — above the 1.5u COLLISION_DIAMETER. Walk collision between cross-geyser workers is not physically possible on any map in the ladder/tournament pool. The congestion model (#689, later removed in #696) was the correct mechanism for the dual-geyser asymmetry.

#### §5 "Mineral Patch Geometry"

*Why it left:* Averages of replays that nothing uses, and values that do nothing. The eight distances stayed.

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

#### §6 "Mining Efficiency Factors"

*Why it left:* Income by number of workers and gas with 6 workers: recorded with a live enemy.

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

#### Numbers of 2026-12-29 that tests print and do not pin

*Why here:* run on that day with the code of `60b10af7` for the audit. They replace the tables above, but nothing turns red when they change, so the document gives none.

- SC2's own build times (`DualRunCalibrationTest`, `pinned*`), minerals emulator against SC2: one base 3610 against 3695 (−2.3%), two bases Protoss 2420 against 3560 (−32.0%), Terran 2080 against 2440 (−14.8%), Zerg 3350 against 3000 (+11.7%). Gas: 1220 against 1700, 1024 against 1072, 1492 against 1304.
- Gas after 304 ticks, building beside the geyser in SC2: 3 workers 676 against 516, 6 workers 1248 against 1000.
- Mean walk of the emulator with 8, 12, 16, 24 and 36 workers: 2.935, 2.990, 2.932, 3.795, 4.043 tiles, with 6, 10, 14, 517 and 858 workers sent on.
- `ArmyPositionDualRunTest`, 95% of the ticks within, on the flat map: Stalker 3.572, Marine 4.936, Marauder 4.692, Zealot 5.034, Immortal 4.336, Zergling 4.262, Roach 5.131, Ultralisk 4.058. On TorchesAIE, near the target and on the way: Stalker 0.691 and 11.092, Marine 1.049 and 5.688, Immortal 0.989 and 11.058, Zealot 1.345 and 5.663, Marauder 0.720 and 14.162.

## Part D. §7 to §23: races, units, config, engine, method

### What left §7 to §23 of the physics document (#928, 2026-12-29)

Word for word as it stood. A passage is given whole when most of it went, otherwise only the lines that went or were rewritten.
Numbers here are of their day; some rest on recordings with a live enemy and prove nothing.

#### §7 "Protoss — Chrono Boost"

*Why it left:* Emulator and SC2 now stand side by side, with the layer of the data; the larva interval is counted (240).

| Constant | Value | Source | Confidence |
|----------|-------|--------|------------|
| Energy cost | 50 | SC2 mechanics | **Published** |
| Duration | 448 loops (20s) | SC2 mechanics | **Published** |
| Speed multiplier | 0.5 (50% faster) | SC2 mechanics | **Published** |
| Nexus starting energy | 50 | SC2 mechanics | **Published** |
| Max caster energy | 200 | SC2 mechanics | **Published** |
| Energy regen | 0.5625/s ÷ 22.4 per loop | SC2 mechanics | **Published** |
| Gateway warp-in | 80 loops (3.6s) | SC2 mechanics | **Published** |

#### §7 "Terran — MULE & Orbital Command"

*Why it left:* Emulator and SC2 now stand side by side, with the layer of the data; the larva interval is counted (240).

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

#### §7 "Zerg — Larva & Inject"

*Why it left:* Emulator and SC2 now stand side by side, with the layer of the data; the larva interval is counted (240).

| Constant | Value | Source | Confidence |
|----------|-------|--------|------------|
| Larva spawn interval | 246 loops (~11s) | Community | **Estimated** — pending AutoSpawnCalibrationTest |
| Larva regen loops | 245 | ZergRaceModel | **Estimated** |
| Max larva per hatchery | 3 | SC2 mechanics | **Published** |
| Max inject larva | 19 | SC2 mechanics | **Published** |
| Inject larva count | 4 | SC2 mechanics | **Published** |
| Inject energy cost | 25 | SC2 mechanics | **Published** |
| Interceptor build time | 202 loops (~9s) | Community | **Estimated** — pending AutoSpawnCalibrationTest |

#### §8 "Initial State"

*Why it left:* The second sentence told what was before #751.

**Starting entity costs (#751):** Starting workers and buildings at game loop 0 are free — `EmulatedGame.startTraining()` skips `recordTrainSpending` when `completesAtLoop == 0`, and `handleBuildingBorn()` skips `recordBuildSpending` when `loop == 0`. Previously, TrackerIntentExtractor-driven starting workers recorded 600 minerals (12 × 50) and starting town halls recorded 400 minerals of false economy spending at tick 0.

#### §9 "Train Times (67 unit types)"

*Why it left:* Marine, Marauder and Stalker are not calibrated; the estimates and the upgrade times differ from the data.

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

#### §9 "Build Times (53 building types)"

*Why it left:* Marine, Marauder and Stalker are not calibrated; the estimates and the upgrade times differ from the data.

| Status | Count | Source | Test |
|--------|-------|--------|------|
| **Empirical** | 34 | AI Arena replays | SC2BuildTimeCalibrationTest |
| **Calibrated** | 3 | Oracle replays | — |
| Estimated | 15 | Community (ticks × 22) | — |
| Same-as | 1 | Derived | — |

#### §9 "Upgrade Times (82 upgrades)"

*Why it left:* Marine, Marauder and Stalker are not calibrated; the estimates and the upgrade times differ from the data.

All from LotV balance data (game_seconds × 22.4). Confidence: **Published**. Fallback: 100s × 22.4 = 2240 loops.

#### §9 "Upgrade Costs (82 upgrades)"

*Why it left:* Marine, Marauder and Stalker are not calibrated; the estimates and the upgrade times differ from the data.

All from LotV balance data. Confidence: **Published**.

#### §10 "Supply"

*Why it left:* What a morph adds is not what the unit costs.

Unit supply costs: all 67 unit types mapped. Source: LotV balance data. Confidence: **Published**.

#### §11 "Hit Points / Shields / Armour (68 unit types)"

*Why it left:* The values are compared with the data now.

| Status | Count | Notes |
|--------|-------|-------|
| **Filled in** | 18 | Hand-entered HP/Shield/Armour values, not checked against SC2; Probe 45/20, Observer 100/20, Void Ray 100/100 and SCV armour 1 look wrong (#862) (Probe, Zealot, Stalker, Immortal, Zergling, Roach, Hydralisk, Queen, Marine, Marauder, SCV, Drone, Overlord, Observer, Void Ray, Mule, Egg, Larva) |
| **Placeholder** | 50 | Default 100/0/0 — known incomplete (#862) |

Building health: all 53 types mapped with real values. Confidence: **Published** (SC2 balance data).

#### §11 "Unit Attributes — LIGHT / ARMORED / BIOLOGICAL / etc. (68 unit types)"

*Why it left:* The values are compared with the data now.

All from patch 5.0.16 ground truth (starcraft2.ai). Confidence: **Calibrated** — validated by SC2DataAttributeCalibrationTest against 68 entries including `UNKNOWN`.

#### §12 "Combat Stats (68 unit types)"

*Why it left:* "Calibrated" and "Published" did not hold.

| Status | Count | Notes |
|--------|-------|-------|
| **Calibrated** | 10 | Real damage/cooldown/range (Marine 6/1/5.0, Marauder 10/2/5.0+10 vs Armored, Stalker 13/1/5.0+4 vs Armored, Zealot 8/2/0.5, Immortal 20/2/5.5+3 vs Armored, Queen 20/2/5.0, Zergling 5/1/0.5, Roach 9/2/4.0, Hydralisk 12/1/5.0, SCV 5/2/0.5) |
| **Placeholder** | 55 | Default 5/2/3.0 — stub values, Probe and Drone included (#862) |
| Non-combatant | 3 | 0/MAX/0 (Mule, Egg, Larva) |

Combat cooldowns are in simulation ticks (not SC2 data editor values) — no game-speed scaling needed.

#### §12 "Blink (Stalker only)"

*Why it left:* "Calibrated" and "Published" did not hold.

| Constant | Value | Source | Confidence |
|----------|-------|--------|------------|
| Blink range | 8.0 tiles | SC2 mechanics | **Published** |
| Blink cooldown | 21 ticks (~20.6s at 0.982 s per tick; the code comment assumes 500 ms) | SC2 mechanics | **Published** |
| Shield restore on blink | 40 | SC2 mechanics | **Published** |

#### §12 "Sight Ranges (68 unit types + all buildings)"

*Why it left:* "Calibrated" and "Published" did not hold.

Most defaulted to 9. Probe is 8, Stalker 10, Assimilators 6; Creep Tumors and Stasis Trap 0. Confidence: **Estimated** — not individually validated.

#### §13 "Building Footprints"

*Why it left:* The table was not that of the data editor; the shapes of nexus and geyser are told in §0, §4 and sc2-path-finder.md.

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

#### §14 "Insights and Derived Physics"

*Why it left:* History, told twice, or replaced by a shorter text; the phases are in §3.

The constants above combine with the simulation mechanics to produce emergent behaviour. These derived values explain *why* the economy numbers are what they are.

#### §14 "Mining cycle breakdown"

*Why it left:* History, told twice, or replaced by a shorter text; the phases are in §3.

One worker, from SC2's recordings and equal in the emulator (`LiveWorkerCycleTest`), from drop to drop once the cycle repeats (the first one can be 1 to 2 loops longer, and one on P6 took 125): a cycle is 54 loops standing at the patch plus both walks. P0 105 loops, P1 and P2 109, P3 121, P4 119, P5 121, P6 124, P7 120.

**Income of one worker alone:** 5 minerals × 1344 loops per minute / cycle = 64 per minute on P0, 54 on P6.

**Sharing a patch.** One worker occupies its patch for 46 loops of the cycle, counted to the cargo (one in its pause does not block, §0). Two workers therefore fit on a patch with time to spare, three need 138 of 105 to 124 loops and have to wait or leave.

#### §14 "Gas cycle breakdown"

*Why it left:* History, told twice, or replaced by a shorter text; the phases are in §3.

See §4. SC2: about 131 loops with 3 workers on one geyser. The geyser itself allows one trip per 32 loops.

#### §14 "Tick-boundary quantisation"

*Why it left:* History, told twice, or replaced by a shorter text; the phases are in §3.

The simulation's 22-loop tick creates a time resolution of 0.982 seconds. Before sub-tick chaining, state transitions (arrive→mine, mine→return, return→deposit) wasted the remaining loops in the tick — up to 22 loops lost per transition, 3 transitions per cycle, potentially 15% of cycle time evaporated at tick boundaries.

Sub-tick chaining (implemented in #578 for movement, #583 for mining, #584 for gas) tracks `loopsRemaining` within each tick and chains transitions immediately. This eliminated the dead time but also exposed physics constant errors that the quantisation had been masking — calibration sweeps that previously showed wide plateaus of identical output now show distinct values at each constant.

**Production completions** also use loop precision (#601). `PendingCompletion` tracks `completesAtLoop` and `fireCompletions` compares against `gameFrame * LOOPS_PER_TICK`. Training/building/research completions fire in the first tick whose loop range includes the completion loop — no truncation. Probe training cadence: [13, 12, 13, 12, 12] (was [12, 12, 13, 12, 12] with tick-level integer division).

**General principle:** In any tick-based simulation, if a calibration sweep shows plateaus where different constant values produce identical output, the time resolution is too coarse to express the constant. Fix the resolution before calibrating the constant.

#### §14 "Cumulative drift"

*Why it left:* History, told twice, or replaced by a shorter text; the phases are in §3.

Small errors per cycle add up through production: fewer minerals, later workers, fewer minerals. That is why the pinned tests replay SC2's own build times. Their gap today is in §Current Accuracy.

#### §14 "Phases of the harvest"

*Why it left:* History, told twice, or replaced by a shorter text; the phases are in §3.

| Phase | Loops | Set by |
|-----------|-------|--------|
| From landing to cargo | 46 | `approach-animation-loops` 24 + `mining-duration-loops` 22 |
| From cargo to the first step home | 8 | `post-pickup-loops` |
| At the nexus | 0 | `deposit-duration-loops` |
| **Together** | **54** | |

Earlier values (approach 11.5, 20, 23; post-pickup 0, 7; deposit 12, 7, 2) each made up for a mistake elsewhere. They are in the history file.

**Finding on calibration:** with the same phase lengths for all workers, deliveries fall into step, and a total at one tick jumps by whole deliveries. A total that matches says little.

#### §14 "Rate computation algorithm"

*Why it left:* History, told twice, or replaced by a shorter text; the phases are in §3.

SC2 mineral rates are quantised at exactly 28 minerals/min (`MINERAL_CARGO(5) × LOOPS_PER_MINUTE(1344) / 240 = 28`), implying SC2 counts discrete deliveries in a **240-loop sliding window**. The EM now uses a matching 240-loop (11-tick) sliding window in EconomyTracker (#676). Previously used EMA (α=0.25 minerals, α=0.35 gas), which compensated for delivery timing errors but diverged from SC2's quantised signal. Physics improvements (#656, #661, #707, #733) tightened delivery timing enough that the sliding window now outperforms EMA at all checkpoints.

EconomyTracker uses a 240-loop (11-tick) sliding window (`WINDOW_TICKS = ceil(240/22) = 11`). Rate = `windowIncome × LOOPS_PER_MINUTE / windowDuration`. The window advances every tick, overwriting the oldest slot in a circular buffer. The ~0.83% rate effect from tick quantisation (242 loops actual vs 240 theoretical) is accepted per the "no compensation constants" rule.

**Historical:** EMA (α=0.25 minerals, α=0.35 gas) was used before #676. At 7-min, EMA produced 38.6% mineral MAPE vs sliding window's 38.2% — a small improvement. At 1-min, the window is dramatically better (54.2% → 21.6%) because EMA's lag suppresses early-game rate signals.

#### §14 "Snapshot-aligned spending (#579)"

*Why it left:* History, told twice, or replaced by a shorter text; the phases are in §3.

SC2 reports spending via PlayerStatsEvents every 160 game loops (~7 seconds). The EM now aligns spending snapshots to these boundaries: `EconomyTracker` maintains "reported" spending fields flushed on the first tick at or after 160 loops, which in effect is every 176 loops. `currentStats()` returns reported values, matching SC2's reporting lag. Impact: mineralsUsedCurrentTechnology improved from 16.7% to 15.4% MAPE, vespeneUsedCurrentTechnology from 41.0% to 39.7% MAPE. Remaining gap is structural — EM production decisions differ from oracle replay build orders.

#### §14 "Rate measurement cadence"

*Why it left:* History, told twice, or replaced by a shorter text; the phases are in §3.

SC2 emits PlayerStatsEvents every 160 game loops (7.14 seconds) — confirmed empirically across 118 oracle replays (96.8% of 9183 intervals are exactly 160 loops). `starcraft.economy.rate-interval-loops` (default 160) sets only the interval of the spending snapshot, which fires every 8 ticks (176 loops). The rate window is the separate 240-loop window above.

Diagnostic (#590) measured the cadence contribution (pre-EMA, simple window) by comparing MAPE at 154-loop (old 7-tick) vs 160-loop (new) windows. Cadence alignment is not the dominant factor — income physics deficit (#591) drives rate MAPE. The EMA switch (#593) supersedes these simple-window measurements.

#### §14 "Initial worker stagger"

*Why it left:* History, told twice, or replaced by a shorter text; the phases are in §3.

**Removed (2026-12-23, #895).** SC2 has none: all 12 workers leave on loop 1 (§0, rung 1f). The two values, a stagger of 6.1 loops (#578, #609) and a delay of 40 loops (#619), had been tuned until the first deliveries and the balance at tick 304 looked right. They made up for the single spawn point the EM had instead of SC2's 12 tiles.

#### §14 "Worker management constants"

*Why it left:* History, told twice, or replaced by a shorter text; the phases are in §3.

| Constant | Value | Effect |
|----------|-------|--------|
| `MAX_TRANSFER_PER_EXPANSION` | 4 | Workers auto-transferred when a new base completes |
| `MIN_MINERAL_WORKERS_BEFORE_GAS` | 4 | Gas workers won't be assigned if mineral count drops below this — lowered from 8 to 4 (#675); players assign gas at expansions with 7+ workers |
| `OPTIMAL_WORKERS_PER_BASE` | 8 | `PATCHES_PER_BASE × MAX_MINERS` — first saturation tier |
| `PROBE_BUILD_ROUND_TRIP_TICKS` | 7 | Protoss worker returns to mining after 7 ticks when warping a building |
| Builder pause (Terran) | ceil(buildDuration / LOOPS_PER_TICK) | SCV paused for full building construction time (#601) |
| Builder pause (Zerg) | 0 | Drone consumed — no pause mechanic |

#### §14 "Expansion transfer mechanics (#614)"

*Why it left:* History, told twice, or replaced by a shorter text; the phases are in §3.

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

#### §14 "Gas worker estimation (#615)"

*Why it left:* History, told twice, or replaced by a shorter text; the phases are in §3.

| Constant | Value | Source | Confidence |
|----------|-------|--------|------------|
| GAS_PER_WORKER_PER_MIN | 38.0 (test code only) | Decomposition sweep across 118 oracle replays | 34.0 was the result of the #639 sweep; every test that defines the constant uses 38.0 |

Estimates gas worker count from GT vespeneCollectionRate: `round(gtRate / 38.0)`. The #639 sweep (its test no longer exists) covered 30–60 and found income MAPE floors at 15.2% in the 30–44 range. Value 34 minimises combined income MAPE (15.4%) and rate MAPE (25.1%). Previous value (54) systematically under-estimated worker count, adding ~5% unnecessary rate error. The remaining 25% is the structural floor.

#### §14 "Race-specific production mechanics"

*Why it left:* History, told twice, or replaced by a shorter text; the phases are in §3.

| Race | Mechanic | Value | Notes |
|------|----------|-------|-------|
| Zerg | Parallel production | true | Multiple hatcheries can train simultaneously |
| Zerg | Zergling twin spawn | 2 per train | One train intent produces 2 Zerglings; supply cost is 1.0 per train (2 × 0.5) — fixed #580 |
| All | Gas efficiency factor | 1.0 (default) | `RaceModel.gasEfficiencyFactor()` seam — no race overrides |

#### §14 "Known constant discrepancy"

*Why it left:* History, told twice, or replaced by a shorter text; the phases are in §3.

`LARVA_REGEN_LOOPS=245` (ZergRaceModel) and `LARVA_SPAWN_INTERVAL=246` (SC2Data) represent the same mechanic — larva auto-spawn interval — with a 1-loop difference. Both are estimated from community sources. Should be unified once calibrated against oracle data.

#### §15 "Worker-Worker Collision — DOES NOT EXIST (#826)"

*Why it left:* Numbers from recordings with a live enemy, or told in §0 "Auto-mining contention".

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

#### §16 "Not Yet Modeled"

*Why it left:* Out of date, or modelled after all; the NavMesh, walls and obstacles are told in §2b.

Explicit gaps between the simulation and real SC2. Each gap's impact on economy accuracy is noted.

#### §16 "Close and far patches"

*Why it left:* Out of date, or modelled after all; the NavMesh, walls and obstacles are told in §2b.

On TorchesAIE one worker needs 105 loops on the nearest patch and 124 on P6, so the nearest gives 18% more. (An earlier version said about 40%; the recordings do not show that.) With real maps the emulator uses the real patch positions. Unit tests without a map use made-up ones at 7.0u and 7.5u (#651).

#### §16 "Building morph unavailability"

*Why it left:* Out of date, or modelled after all; the NavMesh, walls and obstacles are told in §2b.

Building morphs (Hatchery→Lair→Hive, CC→OC/PF) are tracked via tracker events and the building type is updated immediately. The morph period during which the building is functionally unavailable (can't produce units, reduced or absent capabilities) is not simulated. Impact: minor for economy — these morphs are infrequent and short relative to game duration.

#### §16 "Worker pathing: two systems"

*Why it left:* Out of date, or modelled after all; the NavMesh, walls and obstacles are told in §2b.

Mining at the own base has SC2's route from `PathFinder`: the footprints and the ground within 16 tiles of the town hall (§0, #897, #916). A patch that is mined out is taken out of the mesh; that is not recorded. Without terrain the ground is open on all sides. Gas walks, transfers to another base and workers coming from another base use only the NavMesh (`NavMeshPathfinder.findPath()`, asked once per route). Its triangles do not lie on the footprint corners as SC2's do, so these walks cannot be exact. Workers that are idle, scouting or building do not walk to where they are sent; they stand still. Planned: one mesh for all (rungs 1l, 7 to 9).

The NavMesh part, as it is today:

- `EmulatedGame()` starts with `TerrainGrid.emulatedMap()` (64×64); `setTerrainGrid()` sets a real map (#734). `setMineralPatchResources()` makes a flat, larger grid when patches lie outside (#756).
- Patches are circles of radius 0.5 on the grid (#766), portals whose middle is not walkable are skipped, and buildings do not rebuild the worker's mesh (§2b).
- The last waypoint is the exact target, not the middle of its tile (#766).

**Fog decoupling (#734):** Fog-of-war visibility filtering is controlled by `fogEnabled` (default false), independent of terrain. Previously gated on `terrainGrid != null`, which coupled pathfinding terrain with snapshot visibility filtering. Production profiles (`EmulatedEngine`, `EmulatedSC2Server`) enable fog explicitly.

**Building collision (#736, #743, #766):** `enforceWall()` checks terrain walls via `heightAt()==WALL` and building footprints via `insideFootprint()` — see §13. Army units cannot enter WALL tiles or building footprints (complete or incomplete). Workers are not affected by `enforceWall()`. `enforceWall` checks all buildings via `insideFootprint()` (entry-only: blocks if unit is outside and tries to enter). The `isWalkable` skip for obstacle-registered buildings was removed in #766 to decouple army movement from the worker obstacle layer. Initial buildings are registered as obstacles on `reset()`.

**Army building obstacles (#731, #811):** Buildings are registered as rectangular obstacles on `TerrainGrid` via `markRectangularObstacle()` from the moment construction starts (incomplete buildings block pathing, matching SC2). `enforceWall()` remains as a safety net for edge cases. All 7 navmeshes are rebuilt when a building is placed or destroyed — `MovementStrategy.rebuildMeshes()` rebuilds meshes from the modified terrain grid and clears all cached waypoints. Building obstacles are cleared on `reset()` via `clearAllObstacles()`.

**Resource obstacles (#732, #742, #811):** Vespene geysers are registered as 3×3 rectangular obstacles (half-extents 1.5) on `TerrainGrid` via `setGeyserResources()`. The 3×3 footprint matches gas buildings (Assimilator/Refinery/Extractor) 3×3 in the SC2 data editor (#738); a free geyser is really smaller, with 16 corners (§13). Mineral patches are already registered as circular obstacles (radius 0.5) by `WorkerSimulation` on the shared grid — army A* routes around both. Geyser registration triggers `rebuildMeshes()` to update all 7 navmeshes. Geyser obstacles are cleared and re-registered when `setGeyserResources()` is called, and cleared on `reset()` via `clearAllObstacles()`.

#### §16 "Larva spawn calibration"

*Why it left:* Out of date, or modelled after all; the NavMesh, walls and obstacles are told in §2b.

Larva spawn interval (246 loops) and inject larva count (4 per inject) are estimated from community sources. `AutoSpawnCalibrationTest` exists but hasn't been run against sufficient oracle data to calibrate. Impact: affects Zerg unit production timing, not mineral/gas income directly.

#### §16 "Chrono Boost interaction model"

*Why it left:* Out of date, or modelled after all; the NavMesh, walls and obstacles are told in §2b.

Whether multiple Chrono Boosts on the same building stack additively, refresh the timer, or are rejected. Currently modeled as a 50% speed multiplier for 448 loops (single application). Real SC2: a second Chrono Boost refreshes the timer (resets to 20 seconds). Impact: affects Protoss production timing for key units (early Stalkers, Immortals).

#### §16 "Geyser entrance queuing"

*Why it left:* Out of date, or modelled after all; the NavMesh, walls and obstacles are told in §2b.

One worker inside at a time (`GasSlot.MAX_INSIDE=1`); the others wait at the door. `GasSlot.ENTRY_LOCK_DURATION` (default 0) could add a lock; sweeps showed no effect (#639). How SC2 workers wait at a geyser has not been recorded loop by loop (rung 5).

#### §16 "Place where new workers appear"

*Why it left:* Out of date, or modelled after all; the NavMesh, walls and obstacles are told in §2b.

New workers appear on the edge of the nexus towards the middle of the minerals, on the 5×5 square grown by 0.375 and without its cut corners (`rallySpawnPos`): (127.38, 161.79) on the top base. SC2, bottom base: all 24 new probes at (127.38, 47.34) (`profiler/first-delivery-timing-run1.json`, live enemy, so no evidence yet). That is (127.38, 160.66) on the top base, about 1.1 tiles away. To be compared to the fp on rung 1k. The 12 workers of the start stand on SC2's 12 tiles (rung 1f).

#### §16 "Also not modelled"

*Why it left:* Out of date, or modelled after all; the NavMesh, walls and obstacles are told in §2b.

- One contention rule: "3 against none" (§0, #902). And SC2's own order of its workers on each loop, which the emulator shuffles in its own way (§1b, #857).
- Cliffs between a town hall and a far patch: workers walk straight over them (§0, rung 9).
- Acceleration per unit type (§20) and facing (§22).
- Random weapon speed (§1b).
- The part of the walking mesh that belongs to cliffs, ramps and other buildings (rungs 8, 9).

#### §17 "Standing rules"

*Why it left:* Told in §0, or old totals.

1. **Real SC2 is available.** The SC2 client is installed. `PlaybookSC2RecorderTest` drives it via the API. Always record controlled baselines from real SC2 — never approximate or guess.
2. **Use controlled SC2 recordings, not oracle replays.** Oracle replays (blizzard ladder, tournament packs) have combat, scouting, harass, variable builds on dozens of different maps. They confound physics with player behaviour. Create isolated economy-only playbooks and record SC2 baselines for them.
3. **Debug-kill enemies in economy-focused recordings.** When recording SC2 baselines for economy calibration, use the debug API to kill all enemy units at game start. Enemy scouts, harass, and attacks confound economy measurements — the baseline must isolate economy physics from combat interference.
4. **Use real maps and real terrain.** The EM must run on the same map and terrain as SC2. Flat grids, synthetic maps, and coordinate offsets all create noise that masks real physics errors. If the comparison isn't apples-to-apples, the numbers are not valid for calibration.

#### §17 "Methodology — pinned calibration (primary)"

*Why it left:* Told in §0, or old totals.

Two calibration modes, both on real TorchesAIE terrain (160×208 pathing grid cached at `terrain/Torches AIE.pathgrid`):

1. **Fixed-worker dual-run** (`calibrate()`): Playbook-driven, real terrain, real coordinates. EM runs the same playbook as SC2 with supply-triggered builds. Validates per-worker mining physics.
2. **Pinned build order** (`pinnedCalibrate()`): Replays SC2's exact build timings (probe completions, building placements at recorded positions) into the EM. Eliminates production feedback loop — isolates economy accuracy from build-order divergence. Building positions recorded in `*-buildings.json`.

**Snapshot fix:** EM's `snapshot()` excludes workers in BUILDING state (task=BUILDING during Protoss warp). Matches SC2's reporting — probe counts align without workarounds.

#### §17 "Results"

*Why it left:* Told in §0, or old totals.

Current numbers: §Current Accuracy. Older result tables and the list of finished calibration work are in the history file. None of them holds for today's code.

**First delivery of a new worker in SC2 (#767):** 24 new probes, 139 to 151 loops with 12 to 19 workers on the base, 142 to 166 with 24 to 27, 173 to 205 with 32 to 36 (`profiler/first-delivery-timing-run1.json`). To be compared again on rung 1k.

**Per-base tracking:** `CalibrationSnapshot.workersPerBase` captures per-town-hall `assignedHarvesters` from SC2 observation API. `PlaybookSC2Adapter.extractWorkersPerBase()` reads this from raw observation units. `pinnedCalibrate()` uses per-base data (when available) to inject workers at the correct Nexus via `injectWorkerAtBase()`. Existing baselines without per-base data fall back to main Nexus injection.

#### §17 "Open gaps"

*Why it left:* Told in §0, or old totals.

| Gap | Where it belongs |
|-----|----------|
| Totals up to 4% too low up to 12 workers (6 workers equal), 7 to 31% too low above, two bases far off | The ladder: every walk exact (1j, 1n, 1k, 1l), then sharing out (2 to 4), several workers on gas (5) and rebalancing (6). Do not tune totals |
| Gas worker estimation in standalone mode uses `GAS_PER_WORKER_PER_MIN=38.0` from the recorded rate | §14. An estimate; dual runs do not use it |
| Only TorchesAIE has a pathing grid | #760. One map is enough until its routes are exact |

#### §17 "Rate algorithm"

*Why it left:* Told in §0, or old totals.

240-loop sliding window (11 ticks), matching SC2's quantisation (#676). See §14 for details.

#### §17b "Calibration Coverage Summary"

*Why it left:* Said "calibrated" of values that are not; the counts are in §9 to §12.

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

#### §18 "Key Calibration Tests"

*Why it left:* The list is in docs/guides/test-catalog.md; every test named here is there.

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

#### §19 "Quarkus Config Properties"

*Why it left:* One setting moved to "No effect", one constant has another name, the NavMesh went to §2b.

Worker physics and economy constants. `application.properties` is what counts, for the app and for plain tests. All values as of 2026-12-25.

starcraft.physics.steering.approach-animation-loops=24.0       # with mining 46 loops from landing to cargo
starcraft.physics.minerals.obstacle-radius=0.5                 # patches on the NavMesh grid, §13
starcraft.physics.gas.harvest-duration-loops=31.7              # SC2 shows 32, §4
starcraft.physics.gas.deposit-congestion-per-worker=0

`starcraft.economy.rate-interval-loops` (spending snapshot, §14) is not in `application.properties`; the default 160 is in `EconomyConfigProducer`.

| Property | Value | What decides instead |
|---|---|---|
| `minerals.patch-distance` | 7.0 | nothing (made-up layouts have their own 7.0 and 7.5) |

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

#### §20 "Fixed-Point Arithmetic (20.12)"

*Why it left:* Workers are told in §0, community text is cut to a list, ground vehicles do not gather speed.

SC2 uses 32-bit signed fixed-point (fixed32): 1 sign bit, 19 integer bits, 12 fractional bits. Smallest increment: 1/4096 = 0.000244u. All positions, velocities, radii, and angles use this representation. Deterministic — no IEEE 754 rounding mode variance.

**In the emulator:** the walk of a worker uses whole fp from start to end. How SC2 rounds one step is known exactly and written down in §0 "How SC2 takes one step": one normalise that multiplies by the inverse length bit by bit, no angle, no sine table. The speed is the length of the last step, so rounding feeds back into the speed. The earlier explanation (each part of the movement cut towards zero, `toFixed`) came near but was not it.

**Sine and cosine table:** `SC2SinLUT` holds 91 values taken from SC2 (`sc2-sin-cos-exact.csv`). The walk of a worker does not use it.

#### §20 "Simulation Rate"

*Why it left:* Workers are told in §0, community text is cut to a list, ground vehicles do not gather speed.

16 game-ticks per game-second at all speeds. At Faster (1.4x): 22.4 real-time loops/second, dt = 1/22.4s. Editor values (speed, acceleration) are in game-seconds. All unit stats in the SC2 editor are converted into per-tick fixed-point increments at this rate. Per-loop physics at Faster: dv = acceleration / 22.4, dx = v / 22.4. Matches EM's GAME_LOOPS_PER_SECOND = 22.4.

#### §20 "Paths and obstacles"

*Why it left:* Workers are told in §0, community text is cut to a list, ground vehicles do not gather speed.

Measured for mining workers (§0, rungs 1e to 1j): SC2 cuts the free ground into triangles between the corners of the *plain* footprints. It does not grow the obstacles first. A line may pass a corner at more than 0.25 tiles, whatever the worker's radius of 0.375, and a worker going round a corner steers for a point on a triangle edge, 0.3125 tiles from the footprint. Only the end of the walk uses the footprint grown by the radius. Whether other unit sizes use other distances is not known.

#### §20 "Dual-Radius Collision"

*Why it left:* Workers are told in §0, community text is cut to a list, ground vehicles do not gather speed.

*From here to "Unit Movement Archetypes": general descriptions from community sources, not checked against recordings, except where a section is named.*

SC2 units use distinct radii for different collision layers:

- **Pathing Radius (Radius)**: Hard collision for terrain/building clearance. Probe: 0.375.
- **Separation Radius**: Soft outer boundary for the Boids steering layer. Air units use this to clump tightly while moving and spread when idle. Ground units use it for gentle lateral steering before hard physical collision. Mining workers do not use it (§15).
- **Push Priority**: Collision resolution is strictly asymmetric based on unit state:
  - Moving friendly pushes idle friendly out of the way
  - Hold Position / Attacking units act as immovable anchors (high push resistance) — friendlies flow around them
  - Enemy units never cooperatively push — they act as hard obstacles

#### §20 "Per-Tick Order of Operations"

*Why it left:* Workers are told in §0, community text is cut to a list, ground vehicles do not gather speed.

1. **Path re-evaluation**: Check if unit reached its first lookahead waypoint or if dynamic buildings invalidated the local triangle corridor. For workers measured: a point is dropped when it is nearer than the last step was long, and the line is looked at again on every second loop (§0).
2. **Desired velocity + Boids steering**: Compute seek vector toward next waypoint, blend in separation/alignment forces from neighbors within Separation Radius, skip avoidance for friendly units moving in parallel at matching speeds.
3. **Turn rate + acceleration clamping**: Rotate unit's current facing angle toward desired velocity vector, capped by `TurnRate * dt`. Apply Acceleration or Deceleration. Note: many SC2 units (like Marines) have massive acceleration (1000) — reaching top speed in a single tick. Units like Siege Tanks or Mutalisks ramp up and drift. TurnRate is distinct from TurningRadius (stationary turn vs moving turn/banking).
4. **Position integration + hard collision pass**: Advance position by `velocity * dt`, then run iterative circle-circle and circle-wall depenetration so no two hard collision radii or terrain Minkowski edges overlap at tick end.

**EM status:** Facing angle is **decoupled from velocity** for standard ground units (Group A). Workers accelerate directly along the path vector regardless of facing — the 3-loop turn visible in facing data is cosmetic. Facing should still be tracked as a separate state variable for future weapon arc and air unit support. See §22.

#### §20 "Unit Movement Archetypes"

*Why it left:* Workers are told in §0, community text is cut to a list, ground vehicles do not gather speed.

Units share underlying movement archetypes in UnitData.xml:

**Standard ground infantry (instant acceleration):** Marine, Zergling, Zealot, Marauder, Hydralisk. Acceleration ~1000 (top speed in 1 tick), TurnRate ~999.84. Once one unit matches, all in the group match using only XML stats.

**Standard ground vehicles (ramped acceleration):** Siege Tank, Hellion, Immortal, Stalker, Colossus. Lower acceleration/deceleration curves, wider pathing radii (0.625-1.375). Tests deceleration math and clearance-aware A*.

**Standard flying units:** Mutalisk, Viking, Phoenix, Banshee. Ignore terrain CDT meshes entirely, rely on SeparationRadius boids and turn-rate banking.

**Outlier units with special movement:**
- **Workers (SCV, Probe, Drone)**: `UnitData.xml` gives the Probe `Acceleration` 2.5, `LateralAcceleration` 46, `TurningRate` 999.84. The walk is exact without anything special near patches or build sites (§0).
- **Reaper, Colossus**: Cliff-traversal flags (Mover definitions ignoring cliff edges in CDT navmesh while still colliding with buildings).
- **Interceptor, Locust**: Interceptors use leash-based orbital steering around Carrier, Locusts use timed lifespan aggression steering.

#### §20 "Verification Methodology"

*Why it left:* Workers are told in §0, community text is cut to a list, ground vehicles do not gather speed.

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

#### §20 "Validation Gates for Walk Geometry Changes"

*Why it left:* Workers are told in §0, community text is cut to a list, ground vehicles do not gather speed.

The gates are in §0 "Hard Gates".

#### §20 "Diagnosing a walk that differs, for any unit"

*Why it left:* Workers are told in §0, community text is cut to a list, ground vehicles do not gather speed.

1. **One unit, enemies killed, one launch per walk.** Record (loop, x, y). Turn positions into whole fp: `round(x * 4096)`. They come out whole.

Dead ends of this method: fitting a constant to a loop count, comparing walk distances, and formulas for the stopping distance.

#### §21 "Per-Unit Trace Comparisons"

*Why it left:* Told in §0 and §14.

Methodology: isolate 1 unit, record per-loop SC2 traces, generate matching EM traces, compare side by side until every loop matches. Only then add more units.

#### §21 "Probe — Mineral Mining (TorchesAIE)"

*Why it left:* Told in §0 and §14.

**Done.** One probe is at SC2's exact position on every loop, on all 8 patches: 3573 of 3573 loops of `debug-create-1w-p0..p7` (`LiveWorkerCycleTest`). Cycle lengths: §14. Example, P0: 25 loops out, 54 standing, 26 home, 105 together.

- The probe is never moved to a dock point. It takes its full last step and stops inside the outline, on P0 87 fp inside.
- `profiler/mineral-1w-facing-run1.json` has one probe with its facing angle, 1100 loops (§22).

#### §21 "Other units"

*Why it left:* Told in §0 and §14.

None compared loop by loop yet. Method: §20 "Diagnosing a walk that differs, for any unit".

#### §22 "Facing Angle — Decoupled from Velocity"

*Why it left:* Its recording had a live enemy; the reason for the smaller steps was a guess.

**Source:** `profiler/mineral-1w-facing-run1.json` — 1 Probe, all others debug-killed, TorchesAIE, 1100 per-loop observations with facing.

#### §22 "Key Finding"

*Why it left:* Its recording had a live enemy; the reason for the smaller steps was a guess.

SC2 ground units have **two independent systems**: the velocity vector (controls position) and the facing angle (controls visual orientation and weapon arcs). For standard ground units including workers, velocity ignores facing — the probe accelerates directly along the path vector from loop 1 regardless of its facing angle.

**Empirical evidence:** At the deposit-to-walk transition, the probe's facing rotates from 140.2° to 320.2° (180°) over 3 loops. But the actual movement direction (computed from position deltas) is toward the target from the first loop. The exact walk needs no facing at all (§0).

#### §22 "TurnRate"

*Why it left:* Its recording had a live enemy; the reason for the smaller steps was a guess.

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

#### §22 "Group A: Facing-Decoupled Units (velocity ignores facing)"

*Why it left:* Its recording had a live enemy; the reason for the smaller steps was a guess.

All workers (Probe, SCV, Drone), standard ground infantry and casters, hover/strafe ground units. These accelerate directly along the path vector regardless of facing. The EM does not need to model facing for position accuracy.

#### §22 "Group B: Facing-Coupled Units (velocity depends on facing)"

*Why it left:* Its recording had a live enemy; the reason for the smaller steps was a guess.

Banking air units (Mutalisk, Phoenix, Viking, Banshee, Carrier, etc.) — air movers have TurnRate and TurningRadius/banking physics that constrain velocity direction. Wheeled/tracked vehicles (Hellion, Cyclone, Siege Tank) — penalize sharp direction changes. These require facing-coupled movement when emulated.

#### §22 "EM Implementation"

*Why it left:* Its recording had a live enemy; the reason for the smaller steps was a guess.

**Not implemented:** `SimulatedWorker` has no facing. When it is needed, track it as a separate state variable: `facing += clamp(targetAngle - facing, -turnRatePerLoop, +turnRatePerLoop)` per loop. Do NOT couple it to velocity or position — facing is cosmetic for Group A units. Required later for weapon arc checks (units cannot fire until facing is within weapon's Arc tolerance).

#### §22 "Stopping at the nexus and at the patch"

*Why it left:* Its recording had a live enemy; the reason for the smaller steps was a guess.

The same rule for both: the worker brakes when it would otherwise stop beyond the outline, and the walk ends on the first loop inside (§0, rungs 1a, 1g). What looks like a sudden stop at the patch is the walk ending while the worker still moves.

#### §23 "Investigation Methodology"

*Why it left:* Shortened; the stories are in the dead ends.

Patterns that have saved weeks and patterns that have wasted them, distilled from #826, #831, #843, and earlier physics debugging sessions.

#### §23 "Triage: where to start"

*Why it left:* Shortened; the stories are in the dead ends.

| Symptom | First check | Common trap |
|---------|------------|-------------|
| Mineral delivery divergence between EM instances | §1b determinism — `IdentityHashMap`, `HashMap` with identity keys, non-deterministic collection iteration | Assuming "same code = same output" without checking collection ordering |
| Economy gap at specific saturation | §0 "Walk Distance Accuracy" — which w/p? A trip to the patch last mined, or a retargeted one? Record order targets | Calibrating aggregate statistics before understanding single-worker behavior |
| Per-tick delivery mismatch vs SC2 | §14 tick-boundary quantization, §21 per-loop trace | Tweaking constants instead of tracing the actual per-loop position sequence |
| One worker's walk differs | §0: `RecordedWalkReplayTest`, then §20 "Diagnosing a walk that differs" | Changing geometry (radii, distances) or constants before looking at single steps |
| Right in the walk tests, wrong in the game | §0 "In which set-ups the walk is exact": terrain and physics engine; run `OneWorkerEverySetUpTest` | Looking for the fault in the walk rules |
| Walk distance wrong at high saturation only | §15b auto-mining patch selection — reroute rate and mechanism | Adding steering/collision forces (removed in #826 — SC2 workers don't collide) |

#### §23 "Rule 1: Isolate to minimum data first"

*Why it left:* Shortened; the stories are in the dead ends.

**Always start from 1 worker, 1 obstacle, per-loop trace. Never calibrate from aggregate statistics.**

Shape-function calibration from 36-worker aggregate data wasted weeks (#826). A single-worker-plus-obstacle per-loop trace revealed the fundamental model gap (zero worker-worker collision) in minutes. The pattern:

1. 1 worker, 0 obstacles → verify basic cycle
2. 1 worker, 1 obstacle → verify routing
3. 2 workers → verify interaction (or lack thereof)
4. Full saturation → verify aggregate matches

Each step MUST pass before proceeding. If step 1 fails, steps 2-4 are meaningless.

#### §23 "Rule 2: Incremental feature isolation for non-determinism"

*Why it left:* Shortened; the stories are in the dead ends.

When the EM produces different results between runs, isolate which FEATURE triggers the divergence by testing progressively more complex scenarios (#843 methodology):

1. Base economy (12 workers, no actions) → deterministic?
2. + Continuous training → deterministic?
3. + Chrono Boost → deterministic?
4. + Single building → deterministic?
5. + Multiple buildings → deterministic?
6. + Expansion → deterministic?

The first scenario that fails identifies the trigger. Then disable individual subsystems within that scenario (e.g., pathfinder on/off) to pinpoint the root cause.

#### §23 "Rule 3: Check collection ordering before anything else"

*Why it left:* Shortened; the stories are in the dead ends.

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

#### §23 "Rule 4: Three-run pattern analysis"

*Why it left:* Shortened; the stories are in the dead ends.

When testing determinism, always run THREE instances, not two:

| Pattern | Meaning |
|---------|---------|
| run1 unique, run2==run3 | First run changes state that persists (static leak) |
| run2 unique, run1==run3 | Alternating — probably JIT compilation or cache warming |
| All three different | True non-determinism (identity hash codes, timing) |
| Inconsistent across test executions | Collection ordering — identity hash codes change with each JVM object allocation sequence |

The inconsistent pattern across test executions was the key clue for #843 — it ruled out static leaks (which would be consistent) and pointed toward identity-hash-dependent ordering (which varies with allocation history).

#### §23 "Rule 5: JIT is rarely the answer"

*Why it left:* Shortened; the stories are in the dead ends.

Before blaming the JIT compiler: Java 17+ uses strict floating-point by default (JEP 306). Test with `-Xint` (interpreter only). If the problem persists in interpreter mode, the JIT is not the cause. #843 was confirmed NOT JIT-related via `-Xint`.

#### §23 "Anti-patterns"

*Why it left:* Shortened; the stories are in the dead ends.

| Anti-pattern | Sessions wasted | Better approach |
|-------------|----------------|----------------|
| Calibrating shape functions from aggregate walk data | 3+ weeks (#826) | Single-worker per-loop trace |
| Adding compensation constants to match totals | Multiple sessions | Fix root cause physics |
| Assuming formulas can replace per-loop simulation | 1 week | Simulate per-loop, compare per-loop |
| Investigating at full complexity (46+ probes, 2 bases) | Multiple sessions (#843) | Start with 1 worker, escalate |
| Searching for mutable statics when the pattern is inconsistent | Hours (#843) | Check collection ordering first |

## Part E. §0 "Auto-mining contention" and the dead ends outside the path finder

### Taken out of the current text by reader E (#928, 2026-12-29)

Word for word. "Physics document" is `docs/sc2-physics-constants.md` as of commit 60b10af7. Numbers here are those of their day; what holds today is printed by `profiler/decision-facts.py`. Statements about old recordings were counted with a live enemy and prove nothing.

#### Physics document §0 "Auto-mining contention", title and first lines

*Why it left:* the script is the authority, not the old §15b; "implemented" is history.

###### Auto-mining contention — what SC2 does and what the EM does (#840 implemented)

**§15b "VERIFIED" is the authority and holds the evidence; this is the summary.** Always record order targets (`HarvestGatherOrderTraceProfilerTest`, `SustainedMiningOrderTraceProfilerTest`) — never infer a worker's patch from positions.

#### Physics document §0 "Auto-mining contention", "When a worker's patch changes"

*Why it left:* counts are printed by the script; the harvest lengths have their home in §3; the dock point on the straight line was wrong; 6 hops was counted with a live enemy (12 without).

- A worker always walks to the patch its order targets. Nothing is checked before it sets out and nothing changes mid-walk.
- Its target can change only on arrival at that patch's dock, and only if another worker is already there: 7178 of 7178 changes. The new target shows on the next loop (7159) or the one after (19, 18 of them with 16 or more workers created). A worker that queues is never sent on later.
- Arrival is the first loop within 0.375u of the 2×1 footprint, so the outline has rounded corners. The dock point is where the worker's own straight approach line crosses that outline, first loop inside. Workers sharing a patch have no separate dock slots.
- Retargets chain dock to dock (up to 6 hops in one trip).
- There is no home patch. The next trip targets the patch last mined (15648 of 15648).
- Harvest is a fixed timer: 45 loops after the first loop at rest, so the cargo shows 46 loops after landing. Then an 8-loop pause. An interrupted harvest keeps nothing: no partial cargo, and the next harvest takes the full time (20 recordings, broken off after 10, 25 and 40 loops). A worker in its pause does not count as an occupant: **the patch is free on the loop the cargo appears.** The next cargo there comes 46 loops after that, or after the next worker has landed, whichever is later (13243 of 13244; against it `production-ramp-36w-bot-a` 2031, one loop late, not explained). First come, first served (1618 of 1618). The pause lasts 8 loops, whoever mines beside it (16727 of 16727). All three are held by `decision-facts.py`.

#### Physics document §0 "Auto-mining contention", "Stay or leave"

*Why it left:* the counts of that day, the four games read by their first steps, "3 against none" as if it were a rule, the history of "always leaves" and of "never to a busier patch", and a leave (loop 3640) of a recording with a live enemy.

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

#### Physics document §0 "Auto-mining contention", "Which patch it goes to"

*Why it left:* counts and how they were counted before the turn was known.

**Which patch it goes to** — the first of these steps that separates the acceptable patches decides:

1. Empty dock before a dock with one nearly finished worker, whatever the distance.
2. A patch not mined just before, before one that was. Shown up to 93 loops back without an enemy (1076 of 1076); the older "151–189 loops" (144 of 144) was counted with a live enemy and is undecided. In steady mining every patch is recently mined, so this matters only while workers spread out.
3. Lowest whole-number part of the straight-line distance from the worker's position on the arrival loop to the patch **centre**. A patch whose line is blocked by another patch counts as at least one whole number more.
4. A scan of the map: rows two cells high by map y, then x. One map only.

*Counted without an enemy (2026-12-29, `decision-facts.py`, findings "choice: ..."), the patch taken against each one passed over:* step 1 holds in 292 of 293 choices, each worker seen at its own turn; the one against it is `production-ramp-36w-bot-a` L2232, open. (Seen as on the row of the arrival 12 went against it.) Where some patch is acceptable SC2 takes an acceptable one, 1594 of 1594. The other steps are counted in the sweeps, where one worker mines and one arrives, and nothing goes against them: step 2 in 1076 choices, step 3 in 4594 pairs with clear lines, clear before blocked at the same whole number in 315, step 4 in 358. The worker's own patch blocks a line too, and a line that leaves a footprint straight into the target's is clear. **How much a blocked patch counts is not known, and the two bases differ.** On the top base SC2 changes it during a game at an identical position, mostly when a building is removed (11 of 24 removals, 2 of 130 other steps, §15b). On the bottom base it was never seen to change. In the sweeps the choices bound the rank of one blocked patch from one exact position on both sides in 71 cases on the top base, and 24 of them contradict one fixed rank; on the bottom base in 46 cases, and none does (`decision-facts.py`, findings "choice: one rank, ..."). So a rule by position is ruled out for the top base only.

#### Physics document §0 "Auto-mining contention", "No acceptable patch left"

*Why it left:* counts, the case told in words (it is a test), and what was thought before the review.

**No acceptable patch left** (2026-12-29, `decision-facts.py`, findings "nothing acceptable: ..."). A worker that finds two or more at the dock leaves all the same. It goes to the patch with the **fewest workers: those at the dock and those sent there and still on their way, counted alike**; workers on their usual way there or at the nexus do not count. Where the numbers differ this holds in 1091 of 1091 leaves. Of patches with equally many it takes the nearest, by the steps 3 and 4 above: 1286 of 1286 pairs with clear lines. Whether a patch that was mined just before comes last there too, no leave tells. The smallest case is the start with 12 workers: on loop 50 P5 has a miner and P3 a worker on its way; SC2 takes P5, the nearer one (`NothingAcceptableLeftTest`). Of the 1135 leaves the whole rule gives SC2's patch in 1104; a blocked line has a part in the other 31. *Until the review of 2026-12-29* the others were seen as on the row of the arrival: 29 and 41 cases went against the two steps, a miner with 1 loop left seemed to count at times, and from a dock with one worker the rule seemed to fail (20 of 59). At its own turn a worker never leaves one worker when no patch is acceptable.

#### Physics document §0 "Auto-mining contention", "Several workers sent on in one loop"

*Why it left:* counts; that SC2's way to make the list is not known stands in §1b.

**Several workers sent on in one loop** (2026-12-29, `decision-facts.py`, findings "together: ..."). SC2 handles them one after another, and each sees where those before it were sent: no two go to one patch (444 pairs, 0 against). **Which worker gets which patch does not follow from the places:** of 89 situations recorded more than once, every worker on the map at the same place with the same order, each worker gets the same patch again in 46 and not in 43. Which patches are handed out is the same in 85 of 89. The one SC2's list names first comes first (§1b); how SC2 makes that list is not known (#857). The smallest case, three workers, is `TwoSentOnInOneLoopTest`; the game does the same there.

#### Physics document §0 "Auto-mining contention", "Recording traps" and "SC2, not determined"

*Why it left:* the MOVE effect was seen with a live enemy only; of the two single leaves one is explained and one was recorded with a live enemy.

**Recording traps**

- A probe pulled off with a MOVE order changes later stay-or-leave decisions at the patches it was tied to (what persists is not determined). Test setups that park probes with MOVE are not clean after the first trial.

**SC2, not determined:** two single leaves (#855); the exact length of the recently-mined memory and the tie order on another map (#854); which random numbers toss the coin for SC2's unit list (§1b, #857). SC2's internal map of walkable space, which sets the rank of a blocked patch, is not available through the API.

#### Physics document §0 "Auto-mining contention", "EM as built"

*Why it left:* what was so until 2026-12-29, totals that `ArrivalDecisionTest` prints, and the faults of our own reading.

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

#### `docs/sc2-dead-ends.md` "Dead ends outside the path finder", the whole table before the correction

*Why it left:* counts made with a live enemy, pointers to the old §15b, one row doubled in the table of the path finder; every idea still has its row.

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

## Part F. Ladder, calibration catalogue and process, test catalog, contributor guide, roadmap

### What left the ladder, the guides and CLAUDE.md in #928

**History. Nothing here is a rule, and no count here is evidence:** some were made with a live enemy. The text is word for word as it stood on 2026-12-29 before the clean-up; a line stands here whole even when only a part of it changed. Titles say where it stood and why it left.

### docs/sc2-worker-ladder.md

#### The head and "Where we are" of 2026-12-28 and -29

*Lines 3 to 71. Told day by day how far it was. What holds is in the tables written by the scripts; "23 of 24 with seed 42" was wrong (it is SC2's recorded order), "57 of 100 seeds" and the timings are held by nothing.*

**Start every session here.** This file is the plan: order, use cases, decisions, open questions. The rules and their evidence are in `docs/sc2-physics-constants.md` §0. Epic: #896.

#### Where we are (2026-12-28)

**Rung 1o (#916): SC2's path finder is in the game code since 2026-12-28.** The ten small corner rules, the guessed 395 fp and `WalkingMesh` are gone. Game and script (`profiler/path-finder.py`) steer and step alike on every loop of all 15163 recorded walks (`PathFinderTest`), so a fault is repaired once, in both, in one commit.

- **What the move brought:** of 9804 walks under one order 68 are wrong, before 171; 103 won, no exact walk lost; wrong loops 733, before 2595. On 29 of the 68, all from the right of P3 to P0 and wrong before too, more loops are wrong than before (fault "P0 side"). A step costs a tenth of the time it did (2 instead of 19 microseconds); a mesh is built once for each target, about 10 ms. New with it: a patch that is mined out is no longer in the way (not recorded), geysers and the edge of the ground count.
- **The game start (rung 2a, #924):** all 12 workers (bottom) and 11 of 12 (top) stand where SC2's do on all 500 recorded loops since #925 (2026-12-29), before 9 and 7. **That is with the emulator's seed 42.** Two workers land at P4 on one loop, and the shuffle decides which of them is sent on; with 57 of 100 seeds it is the other one than in SC2, and on both bases the workers stand right on 5094 of 6000 loops. The one left on the top base goes to the right patch another way round: rung 1p.
- **Evidence.** Only recordings without an enemy count, at any loop (see "How to work"). They were made again for #899 on both bases: 674 files in `profiler/noenemy/`, all read by the path finder's gate and by the tests of the game code.
- **Solved:** how SC2 cuts the mesh (corner by corner, in the order it made the footprints), why it never goes in by P7's left side, points near each other, steps that are too long by rounding, three of the four 1 fp corner points, in which triangle of the target the search ends (36 walks). From the same place SC2 always goes the same way.
- **Set aside, each after two or more failed ideas:** G1, K and S (one fault: which way round, 122 of the 268 wrong walks), G2c, P (it holds the last 2 walks of level 1), the last 1 fp corner point (7 walks past it).
- **Nothing small is left.** The single walks are read off: six are G1, one is P2's corner point let go of one loop early. The recording for P0's side is made (`p3-right-*`, 40 starts, both bases): SC2 goes in there from every start, so our rule is wrong at P0, and three ideas for the reason failed. It also shows where SC2 changes over in K. The old recordings with a live enemy are all replaced and out of reach (#899). Chunk P was tried once more and is set aside; its limit at P4 is now known as one line, and the same fault was found at P2. **Next:** the faults left are all set aside but one single walk ("P6 point"), each until there is new evidence. So #916 is closed, they are rung 1p (#923), and the order below goes on.
- **Every finding is a check and every failed idea is code:** `path-finder-facts.py`, `decision-facts.py`, `path-finder-ideas.py`. What holds which rule: "Settled rules and the tests that hold them", physics doc §0. What failed: "What does not work" and "Dead ends outside the path finder", same section.

**Whole starts, loop by loop:** 12 workers: 23 of 24 exact for 500 loops, both bases, with seed 42; fewer with more than half of the seeds (`GameStartTest`). 8, 16, 24 and 36 workers: recorded, not compared yet (boxes under rungs 3 and 4).

`--ways` sorts the wrong walks by way and by corner point. Until 2026-12-28 the score was counted on 3299 walks ("53 of 3299"), before that on 8978 with recordings of a live opponent; neither can be compared with this one.

- **Game code:** one worker is exact on all 8 patches of both bases in every set-up (physics doc §0, "In which set-ups the walk is exact"). Of 9804 walks under one order, recorded without an enemy, 9736 are exact; the other 68 are listed in `walk-differences-noenemy.txt`: 62 from the right of P3 (`p3-right-*`), 3 from patch to patch, `corner-s1` on both bases and one walk of `mineral-16w-bot-a`.

- **Order (decided 2026-12-24):** all walking exact first, then patch choice and economy. A pinned difference is an open gap, never an accepted result. Rung 2a (#924, workers that left one loop late) was put before #918 on 2026-12-28 and is done. Then, also decided on 2026-12-28, the choice of patch before #918: rung 3 (#903) first, because it has a fresh lead and holds most of what still differs at the game start, then rung 2 (#902), then #918 (train times, saving for a Hatchery: its effect is easier to measure once the workers go where SC2's go), then the rest of the ladder.
- **Working branch:** `issue-925-choice-of-patch-3-and-more`, cut from `main` on 2026-12-29. Everything before it (#916, #924, #903) is on `main`.

Update this section at the end of every session: score before and after, next step. Replace, do not add: what was found goes to the physics doc, what is left goes under its rung.

#### How the decisions are counted: what C2 said before

*Line 60. The second half is history of one day.*

**How the decisions are counted (since 2026-12-29, #925).** Each worker is judged alone, as it sees the others at its own turn, in the order SC2 handled them on that loop (`RecordedTurns`). Where a recording does not have that order, or ends before it shows how long a miner still needed, every possibility is tried; only when all lead to one decision is it compared with SC2. The rest is *not known*: it does not count as right, and a level with one is not reached. For the patch only the possibilities count in which the worker leaves, because SC2 did; whether it leaves is counted in S1 to S4. Workers sent on together were one choice until then, and are one each now: C2 said 14 and says 18 for the same loops.

#### Rows of the table of rungs

*Lines 89 to 109. Numbers that the tables under "Where we are" hold; 1n is closed (#899), its gas walks are rung 1l.*

| 1j | Make the last 22 differing mineral walks exact | **Waits for fault P of 1p.** Open: `corner-s1` on both bases, 2 loops each; everything else is exact with the path finder | #898 | `RecordedWalkReplayTest` |
| 1p | Find what the path finder of 1o does not explain yet | **Set aside** until there is new evidence. 268 of 15163 walks wrong; the faults: "Where we are" | #923 | `RecordedWalkReplayTest`, `PathFinderScriptTest` |
| 1n | Record the recordings with a live opponent again, without one (370 files, 165 set-ups) | **Recorded**: 674 files, checked, in the path finder's gate and in the tests of the game code. Left: `rebalance-kill1of4`, `first-delivery-timing` and the gas walks were not made again (rungs 6, 1k, 1l); `corner-pushes.txt` and the cases of `LineClearanceTest` still come from old files; nor were the economies (`calibration/`, `multi-run/`), rung 11 | #899 | `RecordingScriptsTest`, `PathFinderScriptTest` |
| 1k | Prove every mineral path: from every patch to every other, home from every side, from the spawn place | Recorded; compared under 1o. The spawn place is missing | #900 | `RecordedWalkReplayTest` |
| 2 | Decide stay or leave exactly as SC2 for two workers on one patch | Open. 22 of 12548 arrivals differ, 72 not known | #902 | `ArrivalDecisionTest` |
| 3 | Share out 8, 12 and 16 workers over the patches exactly as SC2 | **Next, after #857** (#903 and #925 are done), before 2: a choice can be compared wherever SC2 itself sends a worker on. Finished only after 2. 159 of 4358 choices of patch differ, 242 more are not known (outside the sweeps) | #927 | `ArrivalDecisionTest` |

Along the way, no rungs: #914 (three red tests that check the old walk), #915 (233 limits in old tests).

#### Use cases of closed rung 1m (#897)

*Lines 115 to 121. Closed on 2026-12-24.*

**1m — #897: Move workers by one set of walking rules everywhere, also with terrain and the physics engine on** (closed 2026-12-24)

- [x] One worker, 8 patches, engine on, no terrain: every loop equals SC2 (`OneWorkerEverySetUpTest#withThePhysicsEngine`)
- [x] The same with TorchesAIE terrain, engine off (`#withTerrain`)
- [x] The same with both on, as in the real game (`#inTheWholeGame`)
- [x] `physicsHandlesMovement` and the engine's own formula for workers are gone
- [x] The 12-worker start with both on equals the run without them (`GameStartTest#theWholeGameWalksAsTheWorkerCodeAlone`)

#### Use cases of 1j (#898) that are done

*Lines 125 to 134. Ticked before #925; the old walks were recorded with a live enemy.*

- [x] Way home by SC2's walking mesh, as the way out already is
- [x] When SC2 lets go of a corner point early near the nexus (`rot-p0-q25`, `like-for-like-36w-run4`)
- [x] To P6: 9 walks, mostly one loop each
- [x] Home from P3 with a clear line, SC2 goes round P0 all the same: `fill-unq-q26`, `fill-chain-d`
- [x] SC2 pushes a worker out to 1024 fp from a footprint (`ClearancePushTest`, 5230 recorded ends)
- [x] When SC2 lets go of a corner point on the way home (`like-for-like-16w-run2`)

*The 4 walks that were open here were recorded with a live enemy, so they are no evidence. Of the same starts without one `corner-s2` is exact with the path finder on both bases; `corner-s1` is wrong on 2 loops on each, past P4: fault P.*

- [ ] `walk-differences-noenemy.txt` is empty, or each line left has a written reason

#### Use cases of closed rung 1o (#916), with what came into the game code

*Lines 136 to 178. Closed on 2026-12-28. The one open box, walks away from the worker's own base, is under rung 7 now.*

**1o — #916: Find SC2's one rule for walking round corners, to replace our ten small ones**

- [x] One rule, the same on the way out and on the way home, with no constant fitted to a recording
- [x] It gives every exact walk of the game code before it, loop by loop
- [x] The small rules and the guess of 395 fp are deleted, not kept beside it

*Done:* A, B, C, D, E, D2, H, F2, G2b, D3, G2a, G3, L, M, N, O, J1, J2, Q (it was G2c), T, F, I, U (the failed ideas tried again without an opponent: row 3 half right, seven stay wrong), three of four 1 fp walks (by taking two exceptions out), the ordinary A\* once more, and the real edge of the ground. What each found and lost: table at the head of the log, physics doc §0, "How the path finder was repaired".

*In the game code since 2026-12-28*, `SC2Fixed` and whole fp only, in package `io.quarkmind.sc2.emulated`:

- [x] `BaseLayout` (footprints in the order SC2 made them, the ground round the town hall), `GroundTriangles` (the mesh), `PathFinder` (search, funnel, smoothing, and `Walk`, the four rules for following the points)
- [x] `SimulatedWorker`: aim from the path, `displacement` for step and push; the ten small rules are out
- [x] `VelocityBlend`: a step longer than 720 fp by rounding is cut back, the next starts from 720 at most, "near" before "slow"
- [x] `ClearancePush`: off one side after the other; a pushed step longer than 720 fp is halved
- [x] `RecordedWalkReplayTest`: where the worker took SC2's step it knows itself whether it braked; a push shortens a step too
- [x] `PathFinderTest` compares every aim and step with the script; `PathLayoutTest` what no recording shows; `break-rules.py` breaks the new rules
- [ ] A walk that starts or ends away from the worker's own base still goes by the NavMesh (rungs 1l, 7 to 9)

#### Rung 1p: boxes, chunks and set-aside faults as they stood

*Lines 144 to 166. Two tables are one now; numbers that `path-finder-facts.py` holds are named there. "20 starts on each base" was wrong, it is 33.*

- [ ] It is right on walks it was not made from: patch to patch (1k), 216 of 224; from the right of P3 most are wrong
- [ ] SC2 goes in by P0's right side from all 33 starts right of P3, on each base; our rule shuts that side. These 29 walks were wrong before 1o too, and are the only ones on which more loops are wrong since

*How a chunk goes.* One point, one fault, few walks. (1) List its walks: `compare-walks.py --way P6 P4`. (2) Check our own reading of the recording first: chunks C and G3 were nothing else. (3) Take the worker that is alone, find what SC2 steers for on the wrong loop, then see whether the other walks say the same on both bases. (4) Before an idea is tried: look it up in "What does not work" (physics doc §0) and say which row it is closest to and what is different. (5) One idea, `compare-walks.py`, name every walk lost, then `compare-walks.py --pin` and `--check`; commit the list with the script. A failed one becomes a row there, and code in `path-finder-ideas.py`, in the same commit. After a change of the script `compare-walks.py --ideas` before `--pin`. (6) After two failed ideas take the next chunk.

*Open, in working order.* Only recordings without an opponent count. The walks are sorted by the corner point the script steers for on the first wrong loop, because walks with one fault share it whatever their way. How many walks each fault has stands in the table under "Where we are"; `path-finder-open.txt` names the fault of every walk.

| | Chunk | Walks | What is wrong | Start with |
| [ ] | **S** Out of P3: down round P0 or over P3, a choice of way round as G1 | P3 to P7 top 2, P3 to P6 bottom 1 | 3 walks of 3 loops, up to 125 fp | **Set aside with G1 and K**, the same fault. SC2's choice at the 4 starts of each base is held by "out of P3". Failed: rows 45 (the best idea so far for all three), 46 and 47 |
| [ ] | **P0 side** P3 to P0 | `p3-right-*`, 20 starts on each base; `like-for-like-24w-run2` 4541 | SC2 goes in by P0's right side, which our rule shuts; the same rule is right at P5 and P7 | **Set aside.** "P0's right side is open", physics doc §0. Failed: rows 48, 49 and 50. New evidence could come from the mineral lines at (102, 159.5) and (102, 48.5) |
| [ ] | **P2 point** P2 to P1 and P6 | 5 walks, one loop each, both bases | SC2 lets go of P2's upper left corner point early, 463 to 670 fp away, and keeps it from 684 fp on; the script lets go on arrival | Set aside with P: the same fault at another patch |
| [ ] | **P6 point** P1 to P2 | `production-ramp-36w-bot-a` 3983, 2 loops | The script lets go of P6's upper right corner point one loop before SC2 | Open: one walk only, not looked into |

*Set aside: needs a new idea first.* New means: not in "What does not work" (physics doc §0). Each has at least two failed ideas there.

| | Chunk | Walks | Why it stands still |
| [ ] | **G1**, with **P0 to P3** and most of **R**: which way round | P4, P5 and P7 to P6, P2 to P6, P0 to P3, P1 to P6; since 2026-12-28 also P6 to P4 and P5, and P7 to P4 (4 walks on the top base, SC2 goes round the other side of P2 or P7) | SC2 leaves the left way earlier than the script: from P4, P5 and P7 to P6 always at the same value of the script's measure, about -450 fp on the top base and -1150 on the bottom one (since the search ends in the right triangle of P6; before that -1100 and -1800). So a stretch all these ways share is measured wrongly: the gap between P1 and P2, or the way round between P2 and P7. Not the inside of P6 (row 5). Failed on the new mesh: rows 5, 6, 7, 37, 38, 51 and 52. **Closed to more forms of the measure (decided 2026-12-28):** about 680 forms of the measure were tried (rows 43 and 52, "Chunk K" in the log), none is right. Open it again only with new evidence or another kind of explanation; the same for K and S |
| [ ] | **K** P3 to P4 from the right side of P3 | `sweep-map-p3-p4` 18 walks, both bases; `corner-s1-top-a` 98 | The same fault as G1: SC2 goes over P5's top, though the open way below P5 is up to 1211 fp shorter by the script's measure. All four families have in common that the way SC2 avoids goes in by an inner corner of the target. SC2 changes over between -549 and -228 fp on the top base and between -2099 and -1948 on the bottom one, fp from the height of P3's centre. Failed: rows 6, 9, 36, 43 and 44 |
| [ ] | **G2c** Cut back to 720 fp or halved | to P6 from P2, P4, P5 and P7, and P6 to P1; one loop each | Both results are exact, when SC2 does which is not known. The start of the unpushed step decides it without an exception, but gives no number |
| [ ] | **P** P4's corner points, let go of early | to P0 from P4 and P7, to P1 from P4 and P5, to P3 from outside. **The last 2 walks of level 1** | SC2 lets go for the next point before smoothing, and only at P4. To P0 and P1 one straight line beside P4 parts all 437 loops, both ways and both bases (56 let go); to P3 4 loops let go. What makes the line is not known. Failed: rows 26, 27, 29, 39, 40, 53 and 54. **Set aside** until there is new evidence |
| [ ] | **1 fp**, the last one | `like-for-like-24w` 3806 | P2's corner point on the bottom base lies 906 fp along, SC2 has 905. All corner points were moved by 1 fp each way (`points` in `path-finder-facts.py`): only this one is wrong. Failed: rows 41 and 42 |

#### Use cases of closed rung 1n (#899)

*Lines 180 to 187. Closed on 2026-12-29. The open box is done: the ten cases of `LineClearanceTest` occur in clean files, and each end of a push is seen in one (`derived-files.py`).*

**1n — #899: Record the recordings with a live opponent again, without one**

- [x] List them in groups by recorder, with the question each one answers; drop those nobody needs: 296 of 370 files are replaced, 74 left out
- [x] Record each group again with the opponent removed (Maven profile `sc2` does it)
- [x] Count workers and check the base in each new file before using it: `profiler/check-recordings.py`, in the Maven build too (`RecordingScriptsTest`)
- [x] The tests of the game code read them: `RecordedWalkReplayTest`, `ArrivalDecisionTest`, `LiveWorkerCycleTest`, `OneWorkerEverySetUpTest`, `GameStartTest`, `LoneWalkTest`, `BrakeDecisionTest`
- [ ] The pushes (`ClearancePushTest`, from `noenemy/push-*`) and the cases of `LineClearanceTest`
- [x] Regenerate the index; compare the differences before and after: of the walks new to the path finder 47 are wrong, 46 of known kinds, one not looked into

#### Rung 1k: what was still to be recorded

*Lines 191 to 194. The spawn place is on record without an enemy, and a check holds it.*

- [x] List all paths and mark which are on record: 56 pairs of patches on each base. All are, since 2026-12-26 (`p2p-rest-*`, `p2p-sent-*`); P3 to P0 needs no walk
- [ ] From each patch to every other one: 8 of 224 walks of a lone worker are still wrong (1p)

- [ ] From the place where a new worker appears (SC2 on the bottom base: 127.38, 47.34, recorded with a live enemy; to be recorded again) to each patch

#### Rung 1l: numbers corrected

*Lines 199 to 204. 3 tiles were 3.2 to 3.6; 32 loops inside were seen with a live enemy.*

- [ ] First of all make the recorder put the gas building ON the geyser (let a worker build it; a debug command puts it 3 tiles beside, so all gas recordings so far are useless), and name the geyser: the two are equally far away

- [ ] Loops inside: SC2 shows 32, we use 31.7

#### Rung 2: boxes with the counts before and after #925

*Lines 210 to 220. The counts are history; "3 against none" is no rule. The box about mean walks is under rung 4.*

*What SC2 does is counted on recordings without an enemy (`decision-facts.py`); what the emulator does differently is listed in `arrival-differences-noenemy.txt`, 22 arrivals, levels S1 to S4 in "Where we are":*

- [x] **Each worker sees the others as they stand at its own turn (2026-12-29, #925).** One rule in place of three, SC2 against itself 7175 of 7196 (physics doc §0, "Stay or leave"). It solved S2 (72 to 0), S3 (182 to 4) and S4 (421 to 1)
- [x] **The rule "not to a patch with more workers in total" is out (2026-12-29).** SC2 has none: it decides 8 arrivals, and SC2 goes against it on all 8 (physics doc, dead ends). S3 4 to 2, C4 26 to 23, C5 79 to 77. No pick was lost
- [x] **Who is on its way when a recording begins (2026-12-29), our reading:** no row tells whether such a worker was sent there, so what hangs on it is not known. S3 2 to 0, C5 77 to 75, 16 decisions more are not known. And who stands at a dock on the first row did not arrive there: 83 arrivals fewer, 2 of them were "not known"

- [x] 25 loops left: 0 of 152 differ, 5 are not known. The game follows a recorded order; how SC2 makes it is #857
- [ ] 24 or fewer left, 21 differ: "3 against none", which the emulator does not have
- [x] 26 or more left: 0 of 5565 differ, 48 are not known
- [ ] Two or more at the patch, 1 differs: `production-ramp-36w-top-a` L5035. SC2 leaves when another patch has fewer, those at the dock and those sent there
- [ ] With 22 to 39 workers the mean walk jumps by up to 2 tiles when one worker is added or taken away, before and after rung 1m, although the walks themselves changed by 0.2 at most

#### Use cases of closed rung 2a (#924)

*Lines 222 to 226. Closed on 2026-12-28.*

**2a — #924: Let a worker leave a patch on the same loop as SC2**

- [x] A worker sent on from a taken patch makes its first step on the loop after its arrival
- [x] The first miner left late because the patch was still taken when it came back: SC2 frees a patch on the loop the cargo appears, 8 loops before the miner walks, and locks nothing after it
- [x] Two faults, not one, and in every run with more than one worker at a patch, not only at the game start

#### Rung 3: boxes with the counts of 2026-12-29

*Lines 228 to 247. Before and after of one day. The two open boxes about blocked lines are one now; the 9 picks "by our reading" are solved.*

**3 — #927: Share out 8, 12 and 16 workers over the patches exactly as SC2** (levels C0 and C1 were #903; how a worker sees the others, and what it does when no patch is worth going to, was #925; both done on 2026-12-29. Before #927 comes #857, the order in which SC2 handles its workers)

- [ ] **Levels C2 to C5, one at a time.** C0 and C1 are done, see below. Every wrong choice left gets a named kind, as the walks have
- [x] **Level C2 sorted, our reading (2026-12-29):** of its 60 wrong picks 11 had a blocked line only, 36 were two or more workers sent on in one loop, 13 both, none neither. The game was right with those sent on together, the test judged each alone (`TwoSentOnInOneLoopTest`, the smallest case). C2 is 14 now, a blocked line in each: 11 sent on alone, 3 groups; 2 groups are not known
- [x] **Who comes first of several workers sent on in one loop (2026-12-29):** the one SC2's unit list names first. Where the list was not recorded it stays not known
- [x] SC2's own rules for the choice are checks in `decision-facts.py` (2026-12-29), counted on `noenemy/sweep-*`: none has a case against it. The failed ideas are counted beside them (`IDEAS`)
- [x] Empty dock first: 292 of 293, each worker seen at its own turn (2026-12-29). Before, seen as on the row, 13 of 309 went against it
- [ ] The one against it: `production-ramp-36w-bot-a` L2232

- [x] **Two workers that land at one patch on one loop (2026-12-29):** the one the list names first. The four 12-worker starts were recorded again with it, same seeds, same rows; with that order the emulator sends on the right one on both bases (`GameStartTest`). Without a recorded order it still shuffles (#857)
- [x] **Level C0, our reading (2026-12-29):** 1355 became 460, no new line. The test did not know what was mined between the recorded rows (`RecordedHarvests`, physics doc §0 "How often it differs from SC2")
- [x] **The line rule (2026-12-29):** a line is blocked when it goes through a footprint, that of the worker's own patch too, and comes out on open ground before the target. The emulator had neither half (`LineToPatch`, `LineToPatchTest`). C0 460 to 266, C1 5 to 0, C2 74 to 60, C3 214 to 188, C4 93 to 89, C5 435 to 377
- [ ] **25 picks that were right before the line rule and are not now.** Nothing in them speaks against the rule: they were right by a wrong rule. In 16 a blocked line decides, and how much one counts is not known: `sweep-rank-p5-bot-a` L6620 L7467 L8314, `sweep-rank-p5-top-a` L7472 L8305, `corner-s2-bot-a` and `-b` L82, `debug-create-36w-bot-a` L267, `gather-16w-p0-long-top-b` L285, `gather-36w-p0-long-bot-a` L269, `production-ramp-36w-top-a` L4643, `side-7w-p5-bot-a` and `-b` L83, `side-7w-p5-top-b` L84, `side-8w-p5-top-a` and `-b` L83. The other 9 were our reading, solved (#925): two workers are sent on in one loop, and the second sees that the best patch is given away: `cal-p3-a-bot-a` L112, `cal-p3-a-bot-b` L111, `debug-create-36w-bot-a` L85, `gate1-9w-p0-bot-a` and `-b` L85, `gather-36w-p0-long-bot-a` and `-b` L85, `side-8w-p4-top-a` and `-b` L79
- [ ] **Level C0, the 266 left:** our pick has a blocked line in every one. On the top base (204) SC2 changes how much it counts at one and the same position, so it cannot be computed from positions: set aside. **On the bottom base (62) nothing speaks against a fixed amount** (0 of 46 exact positions contradict one, top base 24 of 71): open, a lead for #927
- [x] **No acceptable patch left (2026-12-29):** the worker goes to the patch with the fewest workers, those at the dock and those sent there counted alike, then to the nearest (`NothingAcceptableLeftTest`, the smallest case; `decision-facts.py`, "nothing acceptable: ..."). The emulator counted everybody who belongs to a patch and then put an empty dock first. C4 60 to 34, C5 260 to 192, the 12-worker start exact on the bottom base. Lost, right before: `clean-24w-bot-a` L3296, `clean-24w-top-a` L2680, `production-ramp-36w-top-a` L3588, a blocked line in each
- [x] **30 leaves went against "the fewest workers":** 0 now (`arrival-not-fewest-noenemy.txt` is empty). They were our reading: all were seen as on the row of the arrival
- [x] **The worker sees every other one as it stands at its own turn (2026-12-29).** In the game, in `decision-facts.py` ("its turn: ...") and foretold on 6 games it had not seen before. C4 34 to 26, C5 192 to 79, S2 to S4 see rung 2. **9 picks right before and wrong now**, each with a blocked line: `cal-p3-a-bot-a` L109, `-bot-b` L108, `-top-a` and `-top-b` L116 (right by luck: both orders were tried, and SC2 had the one we get wrong), `debug-create-36w-bot-a` L537, `debug-create-36w-top-a` L370, `mineral-16w-bot-a` L3517, `production-ramp-36w-top-a` L4867, `wait-p0-w88-top-b` L215
- [ ] **The one large question left in C2 to C5: how much a blocked line counts.** 150 of the 153 wrong patches looked at have one. Evidence that it is more than one tile: `cal-p3-a-*`, two workers land together, and the first takes the clear line of 6.2 (top base 7.6) tiles, not the blocked one of 5.1. On the top base it cannot be computed from positions (C0, set aside); the bottom base is the place to begin
- [x] The lead for level C4 of 2026-12-28, solved by the box above: at the game start the workers that come to P4 on loops 51, 55 and 58, when all 8 patches are taken, go to P5, P7 and P2 in SC2, on both bases: near patches at which somebody mines. The emulator sends them to P3, P2 and P0 (bottom) and P2, P6 and P0 (top). It puts an empty dock before the distance (`Candidate::emptyDock`). That SC2 does so is on record for *acceptable* patches (physics doc §15b, 36 of 38, partly from old recordings with a live enemy, so to be counted again); here every patch is taken or has a worker on its way, and for those nothing is on record. To be counted on all recorded arrivals first (`ArrivalDecisionTest`). The fourth worker that differs on the top base goes to the right patch, P6, another way round: probably fault G1 of rung 1p

#### Rung 4: when two launches part, and workers per patch

*Lines 254 to 258. They part because SC2's unit list differs by seed (#857), so there is no decision to find: joined to the first box. [6,5,3,3,3,2,2] was counted with a live enemy.*

- [ ] Start the emulator with the workers, places and order of `gather-24w-p0-long` and `gather-36w-p0-long` (both bases, no enemy) on their first loop, and compare loop by loop, first difference first

- [ ] Two launches from one start part on loop 76 (24 workers) and 61 or 69 (36): find the decision in which SC2 differs from itself
- [ ] Share of trips sent on
- [ ] Workers per patch: SC2 is uneven, for example [6,5,3,3,3,2,2] on 7 patches

#### Rungs 5, 6, 9, 10, 11: single boxes with old numbers

*Lines 267 to 321. Gas totals from a building beside its geyser; rebalance-kill1of4 is recorded without an enemy; totals that changed or that a test holds.*

- [ ] Totals at tick 304: SC2 552 with 3 workers, 1044 or 1204 with 6

- [ ] A worker taken off in the middle of a harvest (`interrupt-*`)
- [ ] A worker killed (`rebalance-kill1of4`, still with a live enemy: to be recorded again)

- [ ] From a town hall to a far patch behind a cliff: since 1m the worker walks straight over it (pinned two-base runs, Terran and Zerg)

- [ ] A MULE loop by loop: its cargo and standing time were fitted to one total. That total is 3565 against 3555 now, which proves nothing about the MULE

- [ ] 4 to 40 workers, all three races, minerals and gas. The figures of today: physics doc, "Current Accuracy"
- [ ] The first 40 ticks with 12 workers: all 40 have SC2's minerals since #925, before 30, but only with 2 of the emulator's seeds 42 to 49; with the other 6 one tick differs, until SC2's order is known (#857) (`DualRunCalibrationTest#mineralsInTheFirst40Ticks`)
- [ ] With 23 and 31 workers the emulator earns 6.1% and 4.6% too much since #924 took the fitted lock away. Not to be tuned: who is sent on, and where to, rungs 2 to 4
- [ ] On made-up bases, and in tests with their own patches, the four small patches hold 750 minerals and the others 1500; in SC2 900 and 1800
- [ ] Own build times, one base: 3695 against 3590 now

#### "How to work": single sentences

*Lines 343 to 365. Pointers to moved passages; the wrong place of the old files; a number that changes; MOVE orders are undecided.*

**Hard gate: a recording with a live enemy is no evidence, at any loop.** Check `"opponentRemoved": true` in the file itself; a missing field counts as a live enemy. If a question is covered by such recordings only, it is undecided: ask for a new one. The full rule is the first critical gotcha in `CLAUDE.md`; repeat it in every prompt. The recordings named in the table below are those in `profiler/noenemy/`; files of the same name beside that folder had a live enemy.

- No limit or "close to" in a test unless it has a valid reason, written on that line. Where the emulator is not equal to SC2 the test asks for equality and is `@Disabled` with SC2's value, the emulator's value and the reason. Never put the emulator's own output in as the expected value to get a green test. Not done yet for the 233 limits in `limits-left.txt`.

- When an idea for a rung fails, write it as a row in "Dead ends outside the path finder" in the physics doc (rungs 1o and 1p: a row in "What does not work", and code in `path-finder-ideas.py`) and go back to the smallest recording. After two failed ideas stop and say so.

- One trial per launch, enemies killed, both bases. SC2 remembers earlier trials within a launch.

#### Decided: one row with a count

*Line 380. 879 is more today; the check has the number.*

| A recording with a live opponent is no evidence, at any loop (2026-12-28). `path-finder.py`, `sent-on-walks.py` and `compare-walks.py` do not read them | The opponent changes our workers' ways: at 7 of 19 places recorded twice two launches went different ways, without an opponent at none of 879 |

#### Open questions that are answered or were wrong

*Lines 398 to 411. P's fault is at P2 too; two or more at the dock is answered (rung 2); the two leaves of #855 are no evidence.*

| What lets go of P4's corner points between 1134 and 1222 fp, and only there (chunk P) | 1p |
| When SC2 cuts a pushed step back to 720 fp and when it halves it (chunk G2c) | 1p |
| When a worker stays at a dock that holds two or more, with 24 and 36 workers | 4 |
| Two leaves nobody can explain (#855); how long a mined patch is remembered (#854) | 2, 3 |

Answered by the path finder and no longer asked: why SC2 never goes in by P7's left side (the middle of that triangle lies on the side), the entry into the nexus (a point like any other), first point first, only one more point round the nexus corner, 210 or 211 at P2, the limits of 395 fp and of 977 to 1040 fp (table in physics doc §0, "One path finder in place of the small rules").

What failed already: for rungs 1o and 1p the table "What does not work" in physics doc §0, for everything else "Dead ends outside the path finder" below it, which names the passage with the numbers. Read them before trying an idea.

#### Found on the way: two rows

*Lines 420 to 421. The patches stand under rung 11 already; `PlaybookSC2RecorderTest` does write `opponentRemoved`.*

| Patches start with 1500 and 750 minerals in the emulator, with 1800 and 900 in SC2 (`decision-facts.py`) | rung 11, #911 |
| `PlaybookSC2RecorderTest` does not write `opponentRemoved`: change it before the economies are recorded again | rung 11, #911 |

#### Older issues: closed ones

*Lines 431 to 439. Closed on GitHub, or superseded by another rung now.*

Written for models that are gone. Do not work from their text. State looked up on GitHub on 2026-12-27; all listed are open unless marked. The branch they waited for landed on `main` on 2026-12-25.

| #884, #885, #886, #887, #889, #890, #892, #895 | Reached: one worker is exact, the outline replaced the circle. Closed on 2026-12-27, evidence in each issue |
| #880 | Looks done: the tests it names passed on 2026-12-25. Check, then close (#893 is closed) |
| #882 | Was marked done while its code sat on a branch of its own that never landed. Brought in on 2026-12-25: distances for choosing patches, bases, gas and builders are whole fp. Closed on 2026-12-27. Army movement (`EmulatedGame.stepToward`) stays in `double`: #913 |
| #841, #845, #875, #877, #878 | Superseded by #903 (rung 3); its recordings decide |

### docs/calibration-catalogue.md

#### What each line said before

*Lines 3 to 145. Corrected: which totals a test holds, the MULE total, cal-worker-speed-single, where buildings stand, numbering.*

**Recorded again without an enemy (#899, 2026-12-28).** Every file says `"opponentRemoved": true`, and `CalibrationBaselinesTest` holds that; the old files lie in `calibration/live-enemy/`, nothing reads them. **The gas numbers are still no evidence:** the gas building stands beside its geyser in every gas and two-base file (physics doc §4, #901). `cal-army-navmesh-zergling`, `-roach` and `-ultralisk` hold Larva and Overlord instead of the unit; their tests are disabled. **Which default test holds a number:** 12 workers `WorkersAlwaysArriveTest` (2% at tick 300) and `DualRunCalibrationTest#mineralsInTheFirst40Ticks`; army positions `ArmyPositionDualRunTest`. The two gas comparisons of `DualRunCalibrationTest` are disabled (#901). **All other totals below are held by no test:** they are printed, or only the number of workers is asserted.

| `cal-worker-speed-single` | Protoss | 122 | Single worker trip timing measurement |

MULEs mine by trips (25 minerals, 20-loop overhead, #717). Both were fitted to one total, which the emulator now misses by 18.8%. `MuleCargoVerificationTest` only checks that the emulator uses its own constant.

Buildings go through the normal build lifecycle (`BuildIntent`) at a placeholder position, because the EM does not use SC2's placement (#716).

5. **Mineral depletion** — playbook exists (900 ticks) but no SC2 recording
6. **Gas saturation** — dual gas with training (more realistic than economy-only gas playbooks)

### docs/guides/emulator-calibration-process.md

#### "Known Patterns" and "The false floor lesson"

*Lines 53 to 85. All resolved long ago. What still holds stands in "What is settled"; the numbers in "Where it stands".*

#### Known Patterns

##### wrong_building_type — RESOLVED (#485)

TrackerIntentExtractor's `lookupBuildingTag()` used to resolve intents to the wrong building type. Fixed in #485 via type-aware lookup (filters selection tags by building type map from tracker events) and `trackerDriven` flag on TrainIntent (skips economy gates for tracker-proven production). Wrong_building_type rejections now defer instead of dropping.

##### insufficient_resources on tracker-driven intents — RESOLVED (#485)

Tracker-driven intents that correctly matched a building via `lookupBuildingTag()` were not marked as tracker-driven, causing them to hit economy gates. Fixed by adding `trackerDriven` field to `TrainIntent` record — set by TrackerIntentExtractor, read by EmulatedGame to skip economy checks.

##### Overproduction from combat deaths — RESOLVED (#493)

Tracker UnitDied events are extracted as `UnitDiedIntent` and remove the unit. Overproduction now points to a missed death event or a production bug. The `min(em, gt)` accuracy metric caps at GT.

##### insufficient_resources on tracker-driven research — RESOLVED (#490)

Same pattern as #485 but for `ResearchIntent`. Tracker-derived upgrades hit economy gates in `handleResearch()`. Fixed by adding `trackerDriven` field to `ResearchIntent` — skips resource checks for tracker-proven research. Upgrade accuracy improved from 75% to 100% at 3min.

##### Uncalibrated train times — 22 RESOLVED (#487), about 20 units still placeholders (#918)

22 formula-derived train times (N×22.4) replaced with empirical values from 118 oracle replays (v4.9.3). Oracle calibration uses abilLink-based modal approach across all races. AI Arena calibration test remains as cross-source comparison but no longer asserts SC2Data values — oracle is authoritative. Marauder accuracy improved to 100% at 5min (+1 unit).

#### The false floor lesson

**Current state: not 100%, and the test is red.** Measured 2026-12-25: 97.8% (4934 of 5045 units at 5 min; the test asks for more than 99%) on 199 of 236 player runs. The other 37 runs stop because the NavMesh triangulation throws ("Unable to find a convex corner", #917); the test counts them and fails on them. Of the 111 missing units 96 are SCVs and 14 Probes. The 88 Zerg runs that were skipped until 2026-12-13 count again (#860). The text below describes 2026-11-04, when all 236 runs passed.

Tracker-driven unit accuracy reached 100% (6807/6807 at 5min) in #492. The path there included a wrong turn worth documenting.

At 99.9%, a tick quantization diagnostic (#489) showed zero recovery at +2 ticks. The root cause appeared to be building queue ordering — the emulator's `shortestQueue` assignment put 4 units on different buildings than the real player used, causing them to complete late. This was documented as a "structural floor."

The conclusion was wrong. The emulator was re-deriving completion times from queue position when the tracker event already contained the exact completion loop. The fix: pass the original `completionLoop` through `TrainIntent` and pin the completion tick to the tracker value instead of computing it from queue position. Fourteen lines of change, 4 units recovered.

**The lesson:** when you have ground truth (tracker events), use it. Let approximations (queue ordering) fill gaps where ground truth doesn't exist. Don't let them overwrite ground truth where it does. A thorough diagnostic that reasons about the approximation layer can produce a confident, well-evidenced, wrong answer.

### docs/guides/test-catalog.md

#### Entries as they stood

*Lines 18 to 199. Corrected: counts that change with every recording, which recorders refuse a live enemy, which recordings a test reads.*

- Worker economy, physics and NavMesh tests: `SC2PhysicsVerificationTest` (40 tests, 2 disabled as superseded, 1 diagnostic; reads recordings without an enemy. The tests that hold SC2's rules are in "Settled rules", physics doc §0), `DockRetargetTest`, `RedistributionTest`, `PhysicsEngineTest`, `PhysicsUnitTest`, `PhysicsConfigLoaderTest`, `PhysicsConfigConsistencyTest`, `PhysicsMovementCalibrationTest`, `ResourceObstacleTest`, `BuildingObstacleTest`, `ObstaclePathTest`, `ArmyPathAroundBuildingTest`, `NavMeshBuilderTest`, `NavMeshPathfinderTest`, `ContourTracerTest`, `DouglasPeuckerTest`, `CollisionGridTest`, `MuleCargoVerificationTest`, `EmulatedGameGasIncomeTest`, `EmulatedGameAMoveTest`, `MapTerrainCacheTest`, `SC2PlaybookRunnerTest`, `SC2DeliveryHandlerVespeneAssertTest`

- `RecordedWalkReplayTest` — every recorded SC2 walk with a known destination, loop by loop, against the emulator's own step. Recordings without an enemy only: 9736 of 9804 walks exact, the rest listed in `walk-differences-noenemy.txt`, 68 lines. It takes files of `noenemy/` once `path-finder-recordings.txt` names them (`compare-walks.py --pin`).
- `ArrivalDecisionTest` — every recorded arrival at a taken dock against the emulator's own decision, each worker as it sees the others at its turn (`RecordedTurns`). 22 of 12548 stay or leave differently, 72 are not known; every one is listed (`arrival-differences-noenemy.txt`). It also holds the levels S1 to S4 and C0 to C5 in the ladder. `arrival-not-fewest-noenemy.txt`: forced to leave, SC2 or the emulator did not take the patch with the fewest workers, at the dock and sent there; empty. `-Darrivals.write=true` writes today's lists to `target/arrivals/`. `NothingAcceptableLeftTest` holds the smallest case, three workers of the 12-worker start

- `TwoSentOnInOneLoopTest` — the smallest case of two workers sent on in one loop (`side-3w-p3-bot-a`, three workers): SC2 sends them to two patches, the emulator to the same two. One test for each fact, half a second. Which of the two goes where is not proven: SC2 does it both ways

- `RecordingScriptsTest` — needs `python3`: runs `check-recordings.py`, `decision-facts.py`, `index-recordings.py --check` and `derived-files.py --check` (the text files made from recordings hold what the clean ones say)

- `GameStartTest`, `LoneWalkTest`, `BrakeDecisionTest`, `LiveWorkerCycleTest`, `RecordedLegReplayTest` — level 1 of the ladder (`docs/sc2-worker-ladder.md`): the emulator's walk against SC2 loop by loop, no tolerance. They read `noenemy/`, except `RecordedLegReplayTest`, whose data comes from `debug-create-1w` (live enemy). They run `WorkerSimulation` alone, except `GameStartTest#theWholeGameWalksAsTheWorkerCodeAlone`. `OneWorkerEverySetUpTest` runs one worker with terrain, with the physics engine and in the whole game with both, to all 8 patches. Open gaps are pinned at their exact number: raise it when it improves, never lower it. Which workers to send when recording more: "Which workers to send, and when" in the same section
- `PathFinderTest` — the path finder in Java against `profiler/path-finder.py`: what the worker steers for and where its step ends, on every loop of all 15163 recorded walks, those sent on to another patch too (12 s, needs `python3`). A change of one without the other turns it red

- `profiler/walking-mesh.py` (script, needs numpy) — SC2's walking mesh rebuilt from the footprints: `--edges` lists its edges, without options it says which mesh points explain each walk in `walk-differences-noenemy.txt`. It still computes the points in the older way, up to 3 fp beside `PathFinder`

- `profiler/sent-on-walks.py` (script, a few seconds, plain Python) — the rules of `path-finder.py` on walks whose order changes on the way, which no test reads (#916). Shows which way of starting fits the first step. `python3 sent-on-walks.py p2p-sent` takes only files with that text in the name
- `profiler/decision-facts.py` — what SC2 itself decides at a taken dock, counted on recordings without an enemy: when an order changes, when a worker stays or leaves, what the unit list decides, when the next harvest at a patch starts and whose it is, what a broken off harvest keeps, how many minerals a patch holds. Each finding says what it proves and has its exact count for and against; `--show` names every case against it. A new finding about decisions goes in here in the commit that reports it

- `EnemyWatchTest`, `ProfilerRecordingWriterTest` — a recorder refuses to write a file in which an enemy unit lived on (#899)

- `ArmyPositionDualRunTest` — runs army a-move playbooks in EmulatedGame, compares per-tick unit positions against recorded SC2 baselines (none holds `opponentRemoved`); on flat ground 8 unit types (Stalker, Zealot, Immortal, Marine, Marauder, Zergling, Roach, Ultralisk) with P95 ≤ 5.5 tiles; with the NavMesh on TorchesAIE 5 types, arrival P95 ≤ 1.5 (Zergling, Roach and Ultralisk are disabled)

- `PatchToPatchWalkTest` — from P2 to P1, P6 and P7 the worker takes the short way

- The order-trace, dock, pathing and `WorkerPhysicsProfilerTest` recorders read `starcraft.sc2.executable-path`. Seven write to `profiler/noenemy/` and refuse a live enemy: `HarvestGatherOrderTrace…`, `GroupHarvestGatherOrderTrace…`, `HarvestInterrupt…`, `DockArrivalTiming…`, `DockPickSweep…`, `ClearancePush…`, `StartupMiningProfilerTest`. `SustainedMining…`, `PatchToPatchWalk…`, `WorkerPhysics…` and `PathingDistance…` still write to `profiler/` without that check; the last two do not write `opponentRemoved`: change them before recording. The others use the engine named in SC2's `ExecuteInfo.txt`

- `TrackerDrivenAccuracyBaselineTest` — tracker-event-driven EmulatedGame accuracy (units, buildings, upgrades, economy) against 118 oracle replays at 1/3/5/7 min checkpoints; asserts >99.0% unit accuracy at 5-min (red, measured 2026-12-25: 97.8%, and 37 of 236 runs stop in the NavMesh triangulation); writes docs/benchmarks/tracker-driven-accuracy-baseline.md

- Worker economy diagnostics: `RerouteDiagnosticTest`, `TwoWorkerRerouteDiagnosticTest`, `PatchAssignmentDiagnosticTest`, `WorkerDistributionDiagnosticTest`, `CycleVarianceDiagnosticTest`, `CycleDecompositionTest`, `CycleOutlierDiagnosticTest`, `PatchCycleCorrelationTest`, `WorkerCadenceComparisonTest`, `WorkerPhaseInstrumentationTest`, `ContentionCalibrationDiagnosticTest`, `MiningCycleDiagnosticTest`, `MiningIncomeCalibrationTest`, `MuleIncomeCalibrationTest`, `ApproachDockingSweepTest`, `EdgeToEdgeCalibrationTest`, `ObstacleRadiusSweepTest`, `NavMeshDistanceTest`; also some methods of `WalkDistanceInstrumentationTest`, `WorkerSimulationTest` and `RedistributionTest`

### docs/guides/contributor-guide.md

#### Table rows, stages E1 to E6 and one sentence on red tests

*Lines 59 to 360. The tables stood in two or three documents. The fuller rows of DESIGN.md are here now, the stages in the roadmap.*

                       SimulatedWorker, MineralPatch, GasSlot, EconomyConfig;

| `EmulatedEngine` | `SC2Engine` CDI bean for `%emulated` profile |
| `RaceModel` | Plugin seam: `seedInitialState`, `tickPassive`, `canProduce` (returns `ProductionDecision`: PROCEED/BLOCKED), `onProductionCommitted`, `onUnitSpawned`, `onCalldown`, `trainCount` |
| `ProtossRaceModel` | Seeds 12 Probes + NEXUS; all production methods no-op |
| `TerranRaceModel` | Seeds 12 SCVs + CC; MULE calldown via `MuleCalldownIntent` and expiry; the MULE mines as a worker, 25 minerals per trip |
| `ZergRaceModel` | Seeds 12 Drones + HATCHERY + OVERLORD; larva regen (245-loop), EGG morphing, Queen energy + auto-inject |
| `EnemyStrategyLibrary` | Static registry of 9 named strategies (3 per race) + `REACTIVE`; `forName(String)` returns fresh instance |
| `ReactiveStrategy` | Re-evaluates every N frames, counter-picks based on dominant friendly unit type |
| `TechTree` | Prerequisite graph for all 3 races; `canTrain(unit, builtSet)` and `nextRequired(unit, builtSet)` |
| Stage | What | Status |
|---|---|---|
| E1 | Unit movement, probe mining, build times, infrastructure | Complete |
| E2 | Vector-based movement, scripted enemy wave, cost deduction, live config panel | Complete |
| E3 | Shields, two-pass simultaneous combat, damage tables, unit death | Complete |
| E4 | Enemy active AI -- symmetric `PlayerState` x 2, `EnemyBehavior`, 9 strategies + REACTIVE, `TechTree` | Complete |
| E5 | Pathfinding + terrain -- A* on tile map, terrain-aware edge costs (RAMP=1.5x), sub-tile LOS path smoothing. Since replaced by NavMesh paths | Complete |
| E6 | Building collision -- originally circular; rectangular footprints since #733 (`SC2Data.buildingFootprint()`) | Complete |

Which tests exist, what each measures and how to run the SC2 recorders: `docs/guides/test-catalog.md`. Some tests are red on purpose while the worker calibration goes on, see #914 in `docs/sc2-worker-ladder.md`.

### docs/DESIGN.md

#### Parts of the emulation engine, stages E1 to E6, next step

*Lines 59 to 310. Moved to the contributor guide and the roadmap.*

| `EnemyStrategy` | Interface — see §Mock Infrastructure |
| `TechTree` | Prerequisite graph — see §Mock Infrastructure |
| `EmulatedGame` | Physics referee: holds `PlayerState friendly` + `PlayerState enemy`; both players share the same `applyIntent(Intent, PlayerState)` and `IntentQueue` drain path. Race-specific mechanics (initial state, larva regen, MULE calldown, Queen energy+inject, Overlord supply) are fully delegated to a `RaceModel` plugin — default is `ProtossRaceModel`; set via `setPlayerRaceModel(RaceModel)` before `reset()`. `applyIntent(TimedIntent)` preserves the absolute game loop for sub-tick completion precision; `startTraining` and `handleBuild` both keep the absolute game loop of completion (`completesAtLoop`). `handleTrain()` uses a two-phase production check: `canProduce(PlayerStateView)` (structurally read-only, returns `ProductionDecision`, before resource deduction) then `onProductionCommitted()` (after deduction) — eliminates the ordering hazard where larva was consumed before the resource check. `handleMuleCalldown()` handles `MuleCalldownIntent` — validates OC present+complete, delegates to `playerRaceModel.onCalldown()`. `tick()` runs `WorkerSimulation` for 22 game loops, where income comes from worker deliveries, then calls `playerRaceModel.tickPassive()` for race-specific passive mechanics. Harness injection paths: `injectReplayBuilding`, `injectReplayBuildingWithCost`, `markReplayBuildingComplete`, `setSupplyCapForHarness`, `setVespeneForHarness`. `drainBuildingQueues` propagates the previous unit's absolute completion loop to the next queued unit via `buildingCompletionAtLoop`, preserving sub-tick precision across queued training. |
| `RaceModel` | Plugin seam for race-specific `EmulatedGame` behaviour. Methods: `seedInitialState`, `tickPassive`, `canProduce` (takes `PlayerStateView`, returns `ProductionDecision`: PROCEED/BLOCKED — structurally read-only, #165), `onProductionCommitted`, `onUnitSpawned`, `onCalldown` (default no-op; handles direct ability-use spawns e.g. MULE; receives full `PlayerState`), `trainCount` (default 1; `ZergRaceModel` returns 2 for ZERGLING). Forward-compatible with #74 (pluggable races). |
| `ProtossRaceModel` | `RaceModel` for Protoss: seeds 12 Probes + NEXUS; all production methods no-op. |
| `TerranRaceModel` | `RaceModel` for Terran: seeds 12 SCVs + CC; `canProduce` always returns PROCEED (no larva gate); MULE calldown via `MuleCalldownIntent` → `handleMuleCalldown` → `onCalldown` (spawns MULE at OC position, registers expiry); the MULE mines as a worker and expires in `tickPassive`. |
| `ZergRaceModel` | `RaceModel` for Zerg: seeds 12 Drones + HATCHERY + OVERLORD (supply=14); larva counter per hatchery with 245-loop regen; EGG unit spawned on morph commit (FIFO queue per hatchery); Queen energy regen + auto-inject in `tickPassive`; Overlord supply via `onUnitSpawned`. |
| `PlayerState` | Per-player state: units, buildings, completed upgrades, minerals, vespene, supply. Production queues, pending completions and movement and combat maps are in `PhysicsState`. The staging area is in `EnemyBehavior`. |
| `PlayerBehavior` | Interface: `tick(GameState, IntentQueue)` — drives decisions for one player per tick |
| `EnemyBehavior` | `implements PlayerBehavior`; owns production loop, tech-tree gating, attack launch, retreat, strategy switching |
| `EnemyStrategy` | Interface: `name()`, `race()`, `mineralsPerTick()`, `attackConfig()`, `nextUnit(obs)`, `shouldSwitch(obs)` |
| `FixedBuildOrderStrategy` | `EnemyStrategy` implementation: loops a fixed `List<UnitType>`, never switches |
| `ReactiveStrategy` | `EnemyStrategy` implementation: re-evaluates every N frames, counter-picks based on dominant friendly unit type |
| `EnemyStrategyLibrary` | Static registry of 9 named strategies (3 Protoss, 3 Zerg, 3 Terran) + `REACTIVE`; `forName(String)` and `randomForRace(Race)` return fresh instances |
| `TechTree` | Domain class: static prerequisite graph for all three races; `canTrain(unit, builtSet)` and `nextRequired(unit, builtSet)` |
| `EmulatedEngine` | `SC2Engine` wrapping `EmulatedGame`; active on `@IfBuildProfile("emulated")`; wires `EnemyBehavior` at `joinGame()` using race + strategy from `EmulatedConfig` |
| Stage | What | Status |
| E1 | Unit movement, probe mineral harvesting, build times, `EmulatedGame`/`EmulatedEngine` infrastructure | ✅ Complete |
| E2 | Vector-based movement, scripted enemy wave at frame 200, full intent handling, cost deduction, `EmulatedConfig` live config panel | ✅ Complete |
| E3 | Shields/maxShields on `Unit`, two-pass simultaneous combat resolution, `SC2Data.damagePerTick`/`attackRange`/`maxShields`, unit death | ✅ Complete |
| E4 | Enemy active AI — `PlayerState`×2 symmetric architecture, `EnemyBehavior`, `EnemyStrategyLibrary` (9 strategies + REACTIVE), `TechTree`, `ReactiveStrategy` | ✅ Complete |
| E5 | Pathfinding + terrain — A* on tile map, terrain-aware edge costs (RAMP=1.5×), sub-tile LOS path smoothing, SC2BotAgent CDI bean with `TerrainProvider` injection. Superseded by NavMesh paths (#805) | ✅ Complete |
| E6 | Building collision — `enforceWall()` extended with circular building footprints; `SC2Data.buildingRadius(BuildingType)`; entry-only semantics; always active (independent of terrain grid). Superseded by rectangular footprints, `SC2Data.buildingFootprint()` (#733) | ✅ Complete |

- **Calibration queue** — the worker ladder, now at #916; order and reasons in `docs/sc2-worker-ladder.md`

### docs/roadmap-sc2-engine.md

#### Stages, tolerances and open question on movement

*Lines 4 to 145. Movement is exact by decision. The tolerances were used by no test.*

**Updated:** 2026-12-13  

| E1 | Unit movement, mineral harvest, build times, core infrastructure | ✅ |
| E2 | Vector movement, scripted enemy wave, full intent handling, `EmulatedConfig` | ✅ |
| E3 | Shields, two-pass simultaneous combat, unit death | ✅ |
| E4 | Symmetric `PlayerState`×2, `EnemyBehavior`, 9 strategies + `ReactiveStrategy`, `TechTree` | ✅ |
| E5 | A* pathfinding, terrain-aware edge costs, sub-tile LOS path smoothing | ✅ |
| E6 | Building collision — circular footprint radii, entry-only semantics | ✅ |

resulting state to `ReplaySimulatedGame` (the ground truth), and assert within
defined tolerances. This validates the engine incrementally and enables

| Movement | Near-deterministic | Within 0.5 tiles per unit |
| Combat | Approximately deterministic (control RNG) | Within 10% HP |

- Replays the baseline cannot run: 37 of 236 player runs, the NavMesh triangulation throws

- Phase 6 tolerance thresholds — what's "close enough" for movement and combat?
  Depends on the use case (plugin evaluation vs physics correctness).

### CLAUDE.md

#### Index rows and gotchas as they stood

*Lines 89 to 146. Pointers to moved passages; which recorders refuse an enemy; what is held about earlier trials. The same in claude-md.yaml.*

| SC2 worker patch retargeting (verified mechanism) | `docs/sc2-physics-constants.md` | §15b VERIFIED — patch retargeting mechanism |
| Worker contention — what SC2 does vs what the EM does (one page) | `docs/sc2-physics-constants.md` | §0 Auto-mining contention |
| Ideas for the walking path that failed, with numbers — **look an idea up here before trying it** | `docs/sc2-physics-constants.md` | §0 What does not work |
| Every other idea that failed (one step, braking, phases, choice of patch, gas, economy) — **look here before trying one** | `docs/sc2-physics-constants.md` | §0 Dead ends outside the path finder |

- **HARD GATE: an SC2 recording with a live enemy is NO evidence — MANDATORY.** Not at any loop, not "only as a hint", not when nothing else is recorded. An enemy changes our workers' ways: two launches went opposite ways from one place, and 56 walks were hunted as faults that exist only in such recordings (#916, 2026-12-28). Before using a recording, open the file and check `"opponentRemoved": true`; a missing field counts as a live enemy, whatever the file name, the loop number or an older document says. Never derive, score, confirm or reject a rule on such a recording, and never count its walks. All old files with a live enemy lie in `profiler/live-enemy/` and `calibration/live-enemy/`; no script or test reads them, and none may. Is a question covered by such recordings only: it is undecided; stop and ask for a new recording (Maven profile `sc2` removes the enemy, the recorders that write to `profiler/noenemy/` refuse a file in which one lives on; the others do not check, see `docs/guides/test-catalog.md`; and `profiler/check-recordings.py` checks all files). A number or a failed idea in the documents that was counted with them is to be counted again before anything is built on it. Do not delete the old files. **Repeat this gate in every prompt: work notes, handoffs, and the prompt of every subagent, which does not see this file.** Protocol: `docs/protocols/sc2-recordings-reveal-map-before-killing-opponent.md`.

- **Walks to minerals follow §0 of the physics doc, nothing else.** The target is the CENTRE of the patch or nexus; the walk ends on the first loop inside the footprint grown by 0.375 tiles with round corners (`setOutline`). There is no dock point, no snap and no circular ability range (`PATCH_GATHER_RADIUS_FP` and `HARVEST_RANGE_FP` belong to that older model and do nothing). The step is `VelocityBlend` (40 fp per loop faster or slower, at most 720). `RecordedWalkReplayTest` compares every recorded loop: a change may never add a line to `profiler/walk-differences-noenemy.txt`; only a new recording may. Round corners workers go by one path finder, SC2's own (#916, physics doc §0). It stands twice: `PathFinder.java` in the game and `profiler/path-finder.py`, where ideas are tried first. Change both in one commit; `PathFinderTest` compares them on every recorded loop. Add no rule for a single walk, not even to close an open one. **After every change of `path-finder.py` run `python3 quarkmind-sc2/src/test/resources/profiler/compare-walks.py --check`**: it holds the exact walks and every finding about SC2's path finder (`path-finder-facts.py`); `PathFinderScriptTest` runs it in the Maven build. What it holds is settled: do not work it out again. **A new finding becomes a check there in the same commit, a failed idea becomes code in `path-finder-ideas.py` (`compare-walks.py --ideas` runs them all; the gate fails without it), and every wrong walk has a named fault.** What SC2 decides at a taken dock is held the same way by `profiler/decision-facts.py` (`RecordingScriptsTest`). How far we are: `compare-walks.py --progress`; no document gives a score of its own.

- **Never infer a worker's mineral patch from positions.** Record SC2 order targets with `HarvestGatherOrderTraceProfilerTest` / `SustainedMiningOrderTraceProfilerTest`. See physics doc §15b VERIFIED.

- **SC2 remembers earlier trials inside one launch.** A probe pulled off with a MOVE order changes later decisions, and a patch mined in the last 151–189 loops ranks behind one that was not. Use one trial per launch for stay-or-leave recordings (`-Dtrace.trials=1`).

### docs/protocols/sc2-recordings-reveal-map-before-killing-opponent.md

#### Which recorders check

*Line 16. Out of date since `SC2Recording`.*

SC2 lists only the units in sight, so killing what the first observation shows leaves the opponent's base alive in the fog, and our own workers can then take other paths, at any loop: two launches of the 12-worker start parted on loop 47. Use `QuarkusSC2Transport.removeOpponent` (Maven profile `sc2`): it reveals the map and then kills everything but one town hall, since a player without buildings loses and the game ends. One trial per launch. The recorders that write through `ProfilerRecordingWriter` list every enemy unit with its loops and refuse to write a file in which one lives on (`EnemyWatch`). `SustainedMiningOrderTraceProfilerTest` and `PatchToPatchWalkProfilerTest` only copy the option into `opponentRemoved`. `WorkerPhysicsProfilerTest`, `PathingDistanceProfilerTest` and `PlaybookSC2RecorderTest` do not write the field, so their files are no evidence; `profiler/check-recordings.py` checks all files, in the Maven build too (`RecordingScriptsTest`). The files under "No evidence: a live enemy" in `docs/sc2-recordings-index.md` are none, at any loop: never derive, score or reject a rule on them (#899). Check `opponentRemoved` in the file itself. A missing field counts as a live opponent. Hard gate in `CLAUDE.md`, to be repeated in every prompt.

