# How SC2 finds a worker's way

Corner points, the path finder and the distance to footprints. What is settled about them, and how it is shown. Part of the physics of the workers: start with `docs/sc2-physics-constants.md` §0, which has the rules of a single step and the table of tests. Ideas that failed: `docs/sc2-dead-ends.md`. What is still open: `docs/sc2-worker-ladder.md`, rung 1o. How it was found, chunk by chunk: `docs/benchmarks/sc2-path-finder-log.md`, history only.

## Corner points: what the path finder rests on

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

## One path finder in place of the small rules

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

## Nobody comes nearer than 1024 fp to a footprint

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

## The diagonal point

**Settled, rung 1i.** Where a neighbour's corner stands on the edge of the target patch there is one more point: 906 fp beside and 906 fp past the corner, inside the target.

- *What it is.* It lies on the straight line from the neighbour's corner to the target's far corner, 1280 fp along it. That line is an edge of SC2's walking mesh through the free half of the target, a square of 1 by 1 tile. (SC2's unit vector gives 905 both ways, 1279.9 fp from the corner; moved out to 1280 that is 906, see "How the point is rounded" above.)
- *When it is used.* When the straight line to it leaves the point beside the corner on the corner's side. That point is not needed then. The two are in line when the line passes the corner at 1280 * cos 22.5 = 1182.6 fp. Recorded: beside at 1179.3 and less, diagonal at 1186.0 and more, on both bases.
- *Where it exists.* P0's corner for P3, P4's for P5: always. P7's for P4: on the top base only. The square on P4 has a fourth corner standing on it, P5's, so the mesh can be cut either way there. On both bases SC2's cut runs from upper left to lower right on the map. On the top base that is the edge from P7's corner; on the bottom base it is the other one, and P7's corner has no diagonal point.
- The direction of the cut rests on one square on each of two bases. Another map may show more.
- Dead ends: patch creation order (tags); a full octagon round every corner (past P2 to P6 nine starts would then take a diagonal point and do not).

Evidence: `lone-s30-p4-b` and six walks among several workers became exact on every loop, and the recordings `corner-s1-a` to `corner-s3-c`, made to test this rule with starts on both sides of the limit, follow it.

A lone worker can have more than one stable cycle: on P0, bottom base, it settles at 105 loops from SC2's recorded deposit point and at 107 from the EM's spawn point. Compare cycles only from a recorded SC2 position.

---
