# How SC2 finds a worker's way

Corner points, the path finder and the distance to footprints: what holds today, and what holds it. The rules of a single step and the table of tests are in `docs/sc2-physics-constants.md` §0. Ideas that failed: `docs/sc2-dead-ends.md`. What is still open, with the number of walks: `docs/sc2-worker-ladder.md`, "Where we are" and rung 1p. How it was found: `docs/benchmarks/sc2-path-finder-log.md`, history only.

fp = 1/4096 tile. P0 to P7 are the patches, G0 the geyser at (121.5, 166.5), G1 the one at (131.5, 156.5), nexus at (124.5, 159.5), all as on the top base; on the bottom base y becomes 208 - y. All evidence comes from recordings without an enemy and from one map.

## One path finder in place of the small rules

**One rule for every walk, out, home and from patch to patch (#916).** A mesh, a search, a funnel, smoothing by line of sight, and following the points. It stands twice: in Java (`BaseLayout` with the footprints and the ground, `GroundTriangles`, `PathFinder`, `SimulatedWorker.displacement`) and as a script, `profiler/path-finder.py`, in which ideas are tried first. `PathFinderTest` compares every aim and every step of both on all recorded walks. A change goes into both in one commit.

What is known to differ from SC2 is named where it belongs and listed in "Not settled" below.

*The mesh*

1. Triangles between the corners of all footprints and of the ground's edge (constrained Delaunay). The edge comes from the pathing grid SC2 gave us, in whole tiles. **Every inner corner of that edge is cut at 45 degrees, one tile along each wall**, so a staircase of single tiles becomes one slanted line through its outer corners.
2. **Where four or more corners lie on one circle, the one that came into the mesh last is cut off by itself**, as if the mesh was built corner by corner. The order:
   - Footprints as SC2 made them, which is the order of their unit numbers. Top base P3 P2 P4 P1 G0 P6 P7 P5 G1 P0 nexus; bottom base P3 P1 P0 P4 G0 P5 P2 P6 G1 P7 nexus.
   - The corners of a footprint as in SC2's `FootprintData.xml` (`Shape/Offsets`), seen on the map. Patch: lower left, upper left, upper right, lower right. Nexus and geyser: `OFFSETS` in the script.
   - Then the ground's edge, clockwise on the map.
3. The target can be walked through. **Its corners on the side of a patch made earlier are left out, and a triangle whose middle lies exactly on its side is shut.** One question, whose triangle is it, so gives what looks like another rule at each patch: P7's left side and P5's right side are shut, because their one triangle has its middle on the side; P6 stays open in the gap between P1 and P2, because the two triangles there have their middles 1/3 tile inside and outside; P4 keeps its corners, because it was made before P5 and P7. *Wrong at P0:* the rule shuts its right side, under P3, and SC2 goes in there from all starts right of P3 (fault "P0 side").

*The path*

1. A\* through the triangles, from edge to edge by the nearest point of the next shortened edge, plus the straight distance to the target's centre. A triangle is done when the first way to it comes up in the search. Every edge is shortened by 1280 fp at a footprint's corner, the target's too. *This measure is the best known and not SC2's:* on some ways SC2 goes round the other side of a patch (faults G1, K and S). Its choice is not the difference of two whole lengths either: from P3's left side to P6 and to P1, bottom base, the two ways differ by the same length, and SC2 turns at another start.
2. **The search ends in the triangle that holds the target's centre. Where the centre lies on an upright edge, at P4 and P6, that is the triangle to its right**, on both bases.
3. The path is pulled tight (funnel). Its points are ends of shortened edges; the place where the target is entered can be one of them and is a point like any other. Only the points of the finished path are pushed off the footprints in the way, to 1280 fp ("How the point is rounded" below).
4. Points nearer than 1024 fp to the worker are left out, and so is every point nearer than 1024 fp to the one before it. The point the worker is on its way to stays, unless it is the last one. "The last point" is the last one after this step.
5. From the worker on, a point goes when its neighbours see each other ("A clear line" below). The line to the target must pass the target's own corners at 1024 fp too, except when the point in question is the place of entry, which lies at such a corner.
6. When only the last point is left and the target is in sight, the worker goes straight there. This holds from the first loop on, also when it sets off.

*Walking*, on each loop, in this order:

1. The point is not farther away than the last step was long: the worker is there. Take the next point, also when the target is in sight already.
2. If not, it is on its way to the last point of the path as it was before smoothing, and the target is in sight: go there.
3. The line to what it steers for now is blocked: search again. If the new path only leaves this point out, stay on the old one.
4. The last point, not just taken, is nearer than 1024 fp: search again.

So only the *last* point is let go of early; every other one is kept until the worker arrives. *SC2 has exceptions, not explained and not in the script:* it lets go of P4's points about 1150 to 1220 fp away from P4 on the ways to P0, P1 and P3 (fault P), never on the ways to P5 and P7, and of P2's upper left point up to 670 fp away on the ways from P2 to P1 and P6 (fault "P2 point"). It then takes the next point before smoothing, and on the loop after it the way is searched again. On one walk from P1 to P2 it is the other way round: the script lets go of P6's upper right point one loop before SC2 (fault "P6 point").

*Setting off when sent on*

- By SC2, at a taken dock: from rest.
- By an order of ours in mid-walk: it keeps its speed and turns at once. The script does this; the game code does not yet, `PathFinderTest` leaves that one step out. SC2 itself is not known to send a worker on in mid-walk.

*The step.* Blend, speed and braking: `docs/sc2-physics-constants.md` §0. "Near" (no turning, within 1536 fp) is asked before "slow" (below 64 fp per loop). Then the worker is pushed off every patch in its way ("Nobody comes nearer" below). A step may not be longer than 720 fp:

- No push, but longer than 720, which rounding alone can do: always cut back to 720, never halved.
- Made longer by the push: SC2 halves it or cuts it back to 720, and pushes once more. Half means the middle between start and pushed end, rounded down on the map's axes. One of the two is right to the fp, but for 8 steps that are neither (`path-finder-facts.py`, `NEITHER`). *When SC2 does which is open* (fault G2c); the script always halves. Known: on each base the distance of the start from the corner parts the two (`path-finder-facts.py`, "too long"). Whether the step before was pushed decides nothing: that such a step is always halved was true only as long as the walks home were not counted; three home from P5 are cut back (#931).
- The next step starts from a speed of 720 at most, also when the push made the last one longer.

*Reading a recording:* whether SC2 went faster or braked is read from the length *after* the push. A push shortens a step as much as braking does.

## Corner points: what the path finder rests on

**The corner points lie on the edges of SC2's walking mesh** (`PathFinder`). A worker going round a corner steers for a point on the mesh edge that leaves this corner. `RecordedWalkReplayTest` and `PathFinderTest` hold every point of the table but the seventh.

| Corner (top base, tiles) | Point, fp from the corner | The mesh edge goes to |
|---|---|---|
| P0 lower right (126, 165) | (1280, 0) | P5 lower left (128, 165) |
| P0 upper right (126, 166) | (1280, 0) | P3 lower right (127, 166), along the lower side of P3 |
| P2 lower left (130, 161) | (0, -1280) | P1 upper left (130, 160) |
| P4 upper left (129, 165) | (-1280, 0) | P5 lower left (128, 165) |
| P7 upper left (130, 164) | (-1280, 0) | P4 lower left (129, 164) |
| Nexus right side, upper end (127, 160.5) | (1280, -210) | P1 upper left (130, 160) |
| Nexus top side, right end (125.5, 162) | (210, 1263) | P0 lower right (126, 165). *Undecided:* it fits a walk to a point on open ground, `nexus-obstacle-routing-bot-a`, which was never run through the path finder (rung 8) |
| P2 upper left (130, 162) | (-1280, -572) | the nexus |
| P4 lower left (129, 164) | (-635, -1112) and (-1112, -635) | the two upper right corners of the nexus |

- **How the point is rounded.** SC2 takes the direction from the left to the right end of the edge, as the worker crosses it, in 4096ths, times 1280, and rounds *down on the map's axes*. The left point is the left corner plus that, the right point the right corner minus that. So the same corner on the same edge gives places 1 fp apart, depending on the side it is passed on and on the base:

  | Corner, edge, real map | Corner on the left | Corner on the right |
  |---|---|---|
  | P2 lower left to the nexus, top base | (-1263, -211) | (-1263, -210) |
  | the same, bottom base | (-1263, 210) | (-1263, 211) |
  | P5 lower left to the nexus, bottom base | (-820, 983) | (-819, 984) |
  | P2 upper left to P4, top base | (-573, 1145) | (-572, 1146) |
  | P0 lower right to the nexus | (-211, -1280) on the top base | (-210, 1280) on the bottom base |

  After rounding, the point is pushed out until it is 1280 fp from the footprint, by *the same push that keeps a worker 1024 fp away* (`ClearancePush`), only farther and off one side only, the one its edge runs back along. An edge at 45 degrees gives 905 fp each way; between two sides the push makes that 906. *One exception, not explained:* P2's corner on the bottom base has 906 along the side where the script has 905 (fault "1 fp"; `path-finder-facts.py`, "points"). Lengths compared with 1024 fp are SC2's whole-number lengths.
- **The footprint shapes** are in SC2's data (`FootprintData.xml`, `Shape/Offsets`, SC2GameData): patch 2 x 1, nexus the octagon (±1, ±2.5), (±2.5, ±1). A free geyser has 16 corners, (±0.5, ±1), (±0.75, ±1.25), (±1.25, ±0.75), (±1, ±0.5): a square of 2 x 2 tiles with a slanted ear on each corner. With a building on it, it is an octagon (±0.75, ±1.5), (±1.5, ±0.75). **The data comes in layers, and a later one replaces an earlier one** (`liberty`, `swarm`, `void`, `voidmulti`): the geyser in `liberty.xml` is a plain square, `void.xml` replaces it. Always read all layers. Patch and nexus are not replaced. Every recorded walk holds patch, nexus and free geyser; the geyser with a building is SC2's data only.
- **What others say.** Blizzard's talk (GDC 2011), second-hand from gamedev.stackexchange 191954: A\* and a funnel on a constrained Delaunay triangulation; a unit stores only the next two steps of its path. The clone `liyihai-official/cis5603` (`sc2_pathing/sim/navmesh.py`) turns 1:1 cliff steps into 45 degree edges, as SC2 does; its corner points and those of jdxdev are wrong (`docs/sc2-dead-ends.md`, rows 56 and 57).
- The problem written out for others, with raw positions: `docs/sc2-mesh-question.md`.

**A clear line.** A straight line is walkable when it passes every footprint at more than 0.25 tiles (1024 fp), measured square to the line, up to the target's *centre*, also inside the target's footprint. The exact limit: SC2 takes the direction as a unit vector in 1/4096, multiplies it by 1024 rounding down, shifts the line sideways by that and asks on which side the corner is. That gives a limit between about 1023.8 and 1024.5 fp, depending on the direction. `LineClearanceTest` (the closest recorded places), `LoneWalkTest` (the centre), `break-rules.py` (1 fp more or less). *Not on record:* a line that *ends* exactly 1024 fp from a footprint.

**A point is reached when it is not farther away than the worker's last step was long.** Exact lengths, no whole fp: the closest calls are kept at 0.036 fp more than the step and dropped at 0.29 fp less, and dropped at exactly as far, 2 of 2 (`path-finder-facts.py`, "equal"; until 2026-12-29 the rule said "nearer") (`LoneWalkTest#letsGoOfACornerPointNotFartherThanItsLastStep`).

## What holds the path finder

**Settled: do not work it out again.** A session that doubts a rule runs `compare-walks.py <part>=0` first and needs a clean recording that speaks against it, not an argument.

**`profiler/compare-walks.py --check`, about 35 seconds, run in the Maven build by `PathFinderScriptTest`,** fails when

- a walk is wrong that is not in `profiler/path-finder-open.txt`, a listed one gets worse, or its fault has another name
- recordings are missing; those of `noenemy/` it reads are listed in `profiler/path-finder-recordings.txt`
- a finding in `profiler/path-finder-facts.py` does not hold: the head of that file lists them
- a failed idea has neither code nor a reason, or was counted with another state of the script
- the progress table in the ladder is not the one of today

**Every rule is needed.** `compare-walks.py --parts` switches each off or changes it and writes the exact walks won and lost to `profiler/path-finder-parts.txt`; it fails when a rule can go without a lost walk or a wrong loop more. Run it after a change of the script (two minutes). The names in that file:

| Part | What is changed |
|---|---|
| `arrive=0` | The next point is never taken on arrival |
| `smooth=none`, `smooth=back` | No smoothing; smoothing from the end backwards |
| `entry=0` | The place where the target is entered is no point |
| `rounding=away` | Points are rounded away from the corner, not down on the map's axes |
| `late=0` | Points are pushed off before the path is pulled tight |
| `near=1000`, `near=1060` | Another limit than 1024 fp for near points |
| `chain=0` | Points near the one before stay |
| `keep=0` | The point the worker is on its way to is left out when near |
| `research=0`, `stay=0` | Never search again when the line is blocked; search again even if only this point is left out |
| `made=0`, `middle=0` | The target's corners on an earlier patch stay; a triangle with its middle on the target's side stays open |
| `order=0` | Corners on one circle are cut from upper left to lower right on the map |
| `one=0` | The search may end in either of two triangles that hold the target's centre |
| `slant=0` | The inner corners of the ground's edge are not cut |
| `own=0` | The target's own corners do not count when points are left out |
| `sides=0` | The push goes off the whole footprint at once |
| `half=0`, `cut=0`, `cap=0` | A step too long by a push stays; one too long by rounding stays; the next step may start from more than 720 fp |

**A new finding becomes a check in `path-finder-facts.py` in the same commit;** one that stands only in a document is worked out again some day. Failed ideas are code in `path-finder-ideas.py`, run by `compare-walks.py --ideas`.

### Not settled

*Known to differ from SC2,* counted in the ladder under "Where we are": the measure of the search (G1, K, S), P0's right side, letting go at P4 and P2 and, on one walk, at P6, a step too long by a push, 906 fp at P2.

*Thin, or no walk tells:*

- The ground's edge after P3 and clockwise: one place on each base shows it. The cut between P1 and G1 is in no check.
- `own` rests on two walks, `cap` on loops of walks that are wrong anyway.
- That the place of entry is steered for although it is the last point left, home from P5: one loop of all walks, `p2p-rest-p5-p6-top` 141.
- The last point is let go of nearer than 1024 fp. Whether at exactly 1024 as well, no walk tells.
- Whether corners of *other* patches than the target are left out too when they lie on the side of an earlier one: no walk tells (`docs/sc2-dead-ends.md`, row 3).
- An inner corner of the cliffs between two long walls: the only one here, (113, 151), is far from every walk.
- The slanted sides of a nexus: no recorded corner point lies there. The script has code of its own for them.

## Nobody comes nearer than 1024 fp to a footprint

**`ClearancePush`.** When a step would end nearer than 1024 fp (0.25 tiles) to a patch that is not the worker's target, SC2 pushes the worker out. On its way to a patch the nexus pushes too, off its four flat sides and round their ends, each side alone (#935). No push off a geyser or a slanted side of the nexus is on record. Whole numbers only, no fitted constant:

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

- **It pushes off one side after the other**, once round the footprint as it lies on the map: bottom, right, top, left. Each side pushes along its own length and at its corners. Only the lower left corner, where the round begins and ends, is left to the left side: the bottom side does not push there. A worker beside a side and nearer than 1024 fp to its corner can so be pushed off that corner first and off the side afterwards, and then loses a few fp along the side. All other orders lose exact walks and win none (`docs/sc2-dead-ends.md`, row 65).
- It ends 1024.0 to 1025.4 fp from the corner. No recorded worker on its way comes nearer than 1024 fp to a patch that is not its target.
- Only the whole-fp end of our step counts, not where the step began.
- *What holds it:* `RecordedWalkReplayTest#everyLoopOfEveryWalkRecordedWithoutAnEnemy` and `LoneWalkTest` turn red with no push, or with one that ends one place further in (`break-rules.py`). `ClearancePushTest` holds 5230 ends round a corner in `profiler/corner-pushes.txt`. That SC2 has put a probe on each of these ends in a recording without an enemy is checked by `derived-files.py`; the *starts* that belong to them come partly from recordings with one.
- *Undecided:* that `near` stays the step's own end while `far` doubles. It shows only on ends deeper than 512 fp, and those rest on such starts; no recorded walk is pushed from that deep.
- *The nexus (#935).* A probe made by DebugCreate exactly 1024 fp right of the nexus's right side, sent to P0, keeps that distance on its first two loops while the coordinate along the side goes on as wished, and is then pushed round the side's upper end: the same push as off a patch. Seeds 1 and 3 give the same walk from the same place; on the bottom base (seed 2) no probe stands so. No worker on its way to a patch comes nearer than 1024 fp to the nexus. The push makes three steps of `debug-create-36w-top-a` exact (loop 46, to P0). *What holds it:* `compare-walks.py --check` ("nexus"), `RecordedWalkReplayTest`, `ClearancePushTest#theNexusPushesOffItsFlatSides` and `#theNexusPushesOnTheWayToAPatchOnly`.
- *Not on record:* a step that ends inside a footprint, a push off a slanted side of the nexus or off a geyser, and two footprints at once. The emulator then does nothing, does nothing, and takes them one after the other.

## The diagonal point

No rule of its own: a point on a mesh edge like any other. Where a neighbour's corner stands on the edge of the target patch, the edge from there to the target's far corner runs through the target at 45 degrees, and its point lies 906 fp beside and 906 fp past the corner. P0's corner has it on the way to P3 and P4's on the way to P5; P7's on the way to P4 on the top base only, because there the mesh is cut the other way. The funnel takes it when the straight line passes the corner nearer than 1280 * cos 22.5 = 1182.6 fp. `LoneWalkTest`; the cut inside P4: `path-finder-facts.py`, "mesh".
