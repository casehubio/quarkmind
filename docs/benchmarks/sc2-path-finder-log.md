# How the path finder was repaired: the log

**History. Nothing in this file is a rule, and no count in it is evidence:** most were made on recordings with a live enemy. What holds is in `docs/sc2-path-finder.md`, what failed in `docs/sc2-dead-ends.md`, what is open in `docs/sc2-worker-ladder.md`.

# How the path finder was repaired: the log, chunk by chunk

What each chunk found. Its failed ideas are in `docs/sc2-dead-ends.md`, by number. The counts are those of their day; for today's run `profiler/compare-walks.py --ways`. The order of what is still open is in `docs/sc2-worker-ladder.md`, rung 1p.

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
| G3 | Our reading: three workers were sent on while they moved [by our recorder, not by SC2: note at chunk G3] | 3 / 0 |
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

## First test on walks it was not made from (2026-12-26)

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
- A worker SC2 sends on at a dock starts again from rest. (Three were sent on in mid-walk and kept their speed: chunk G3 below.) [Wrong, found 2026-12-29: that was the recorder's order, not SC2's.] One that we order on in mid-walk keeps its speed and turns at once. In 352 of the 3558 no way of starting gives the first step, so its aim is wrong there too.
- *Seen, not explained.* From P0 to P5 SC2 walks up to the point below P0's lower right corner and takes the next point on arrival; the script lets go of it as soon as the target is in sight. From P7 to P6 SC2 steers for a point below P7's lower left corner that is not on the script's way. From P0 and P3 to P7 no mesh point of the script fits on many loops. 207 of the 840 are off by 1 fp only, mostly at points never needed before, so the rounding of points is wrong there.

## When SC2 lets go of the last point (measured before the repair)

**When SC2 lets go of the last point although the target is in sight (2026-12-26, measured, not explained).** Counted over all 8978 walks, only loops on which SC2's step fits the point or the target and not both, before arrival at the point. "Goes for the target" is the first such loop after one that fits the point:

| Way | SC2 keeps the point | SC2 goes for the target |
|---|---|---|
| P0SE(-210,-1280) to P5 | 83 loops, 54 walks | 1 loop, at 511 fp with a step of 511: arrival |
| P2SW(-1263,-211) to P3 | 3 loops, 3 walks | 0 |
| P4SW(-635,-1112) to P0 | 5 loops, 4 walks | 2 loops, 2 walks |
| the 12 other ways where it is seen | 0 | 306 loops |

P4SW to P0 is the smallest contradiction: same point, same target. SC2 lets go at (-43,-1131) and (-3,-1124) from the corner (`side-7w-p4`, `like-for-like-24w-run3`) and keeps the point at (19,-1262), (49,-1219), (51,-1233), (156,-1253) and (446,-1359).

*Failed ideas:* 21, and the shortened sides (right since chunk D).

## Chunk A: a new search keeps the point the worker is on its way to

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

## Chunk B: points are rounded down on the axes of the map

*Chunk B, 1 fp (2026-12-26): most of it solved.* The new rounding (above, "How the point is rounded"):

| `path-finder.py` and `sent-on-walks.py` | Before | After |
|---|---|---|
| From rest, patch to patch (108) | 27 wrong, 230 loops | 22 wrong, 219 loops |
| Ordered on by us (108), after the first step | 32 wrong, 213 loops | 23 wrong, 204 loops |
| Sent on by SC2 (3558), after the first step | 836 wrong, 3690 loops | 732 wrong, 3478 loops |

122 walks became exact and 35 more have fewer wrong loops; one is lost by one loop (`like-for-like-36w-run4` to P7, loop 15: SC2 lets go of the last point at 1024.2 fp). "At most 1024" for the last point and "less than 1024" at the start would keep it, but one walk each is too little for two different limits. `path-finder.py rounding=away` rounds both parts away from the corner instead: 36 of 5312 walks differ, on 270 loops, against 29 on 255 (counted before chunk C).

*Left:* 123 walks are off by 1 fp only. Towards P7's upper left point (-1280, 0) about loops 18 to 21, 52 loops (it was not the point but the step, chunk L below); towards points on edges to geysers (P0, P1, P3), where the shape of the free geyser was wrong (solved in chunk H below); towards P4's lower left point at the start.

## Chunk C: a step shortened by a push is not braking

*Chunk C, one loop wrong (2026-12-26): our reading of the recording was wrong, not the path.* Both scripts read from the length of SC2's step whether it went faster or braked. A push off a corner shortens a step too (P0 to P3, loop 15: 546, then 543), and that was taken for braking. `next_place` now compares the lengths after the push.

| `path-finder.py` and `sent-on-walks.py` | Before | After |
|---|---|---|
| From rest, patch to patch (108) | 22 wrong, 219 loops | 18 wrong, 215 loops |
| Ordered on by us (108), after the first step | 23 wrong, 204 loops | 21 wrong, 202 loops |
| Sent on by SC2 (3558), after the first step | 732 wrong, 3478 loops | 624 wrong, 3301 loops |

114 walks became exact, 45 more have fewer wrong loops, none is lost. P0 to P3 and P2 to P6 are exact. `RecordedWalkReplayTest` lets the emulator choose the speed itself, but it reads the braking *state* before each loop the same old way: check that when the path finder moves into the game code. P3 to P4 is something else: on loop 19 SC2 already steers for the target while the script steers for a point on an edge to the target patch itself. That belongs to chunk D.

## Chunk D and E: the sides of the target, and the ordinary A\*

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

## Chunk D2: first pull the path tight, then push its points off

*Chunk D2, solved (2026-12-26): first pull the path tight, then push its points off the footprints.* From P3 to P4, SC2's path has one point, P5's lower left corner point, then the centre; the script put in a second one, P5's corner + (905, -1280). Along the edge alone that point lies at (905, -905), which is not in the way of the path; only the push put it there. The walks past P7's lower left corner to P4 show the same from both sides: started far enough left (x up to -681 from the corner) the point (-905, 905) is not in the way, and SC2 leaves it out; started further right (x from -574) it is in the way, and SC2 steers for the pushed point (-1280, 905). One order of steps for every edge; the exception "not pushed at the target's corners" is gone, because the target is not in the way.

| `path-finder.py` and `sent-on-walks.py` | Before | After |
|---|---|---|
| From rest, patch to patch (108) | 14 wrong, 224 loops | 12 wrong, 218 loops |
| Ordered on by us (108), after the first step | 15 wrong, 192 loops | 13 wrong, 181 loops |
| Sent on by SC2 (3558), after the first step | 507 wrong, 3324 loops | 466 wrong, 2999 loops |

64 walks won, among them `corner-s2-a` 46 and `fix-p0-q25-a` 46. 19 lost: P7 to P4 `like-for-like-24w` 3285, 3655, 3747, 4068, `like-for-like-36w-run3` 281, `pick-p7-s1-bot1` 71; P2 to P4 `like-for-like-24w` 4552, `like-for-like-24w-run2` 4145, `like-for-like-36w-run3` 604; P5 to P2 `like-for-like-24w` 4722, `like-for-like-24w-run4` 783, `like-for-like-36w-run3` 1132; P7 to P6 `sweep-rank-p7-bot` 4133, 5799, 6632; P0 to P3 `sweep-c4-top` 2502, `sweep-c4-bot` 2503; P3 to P7 `sweep-rank-p3-top` 2635; P4 to P6 `sweep-rank-p4-bot` 6457. 57 walks that were wrong before have more wrong loops, 67 fewer.

*Open (D3), solved 2026-12-27, see chunk D3 below: when SC2 searches again.* Past P7 to P4 (13 walks, 9 of them lost here) the line to the corner point is blocked by P7 itself for some loops. The script searches again and gets a path without the point, because from there the unpushed point is no longer in the way; SC2 stays with the point. Before, the new search gave the same point, so this did not show. Failed ideas: 18 to 20.

## Chunk H: the real shape of the geyser

*Chunk H, solved (2026-12-26): the geyser had the wrong shape.* On walks from P0 to P3 past P0's left corners, SC2 steers for P0's corner + (-1280, 0) at the upper one and + (-1280, 181 to 185) at the lower one: the edges of the mesh run exactly level, and with a slope of 1 in 7. Both end at corners of the geyser's real shape in `void.xml` (above), (122.5, 166) and (122.25, 165.25); the square has neither. No rule was added.

| `path-finder.py` and `sent-on-walks.py` | Before | After |
|---|---|---|
| From rest, patch to patch (108) | 12 wrong, 218 loops | the same |
| Ordered on by us (108), after the first step | 13 wrong, 181 loops | the same |
| Sent on by SC2 (3558), after the first step | 466 wrong, 2999 loops | 420 wrong, 2951 loops |

61 walks won: P1 to P6 21, P1 to the other patches 19, P0 to P3 14, P3 to P4 4, P3 to P5, P6 and P7 1 each. 13 lost, all of 4 positions. By 1 fp: `sweep-rank-ghost-p3-top` 1546, 3366, 3606, 4700, 5186, 5426, `sweep-rank-p3-top` 695, 1060, 1665. By more: `sweep-rank-p3-top` 3485, `sweep-rank-p3-bot` 938 and 3489, `sweep-c3-top` 1716.

*Open: how SC2 cuts the mesh where more than four corners lie on one circle.* The 9 walks lost by 1 fp are all on the top base, from P3. The script has an edge there from P0's upper left corner to the geyser's (122.5, 167); SC2 does not. On the bottom base our tie rule leaves that edge out, and the walks from the same places are right. Five corners lie on that circle: P0's and the geyser's (122.75, 165.75), (122.5, 166), (122.5, 167), (122.75, 167.25).

## Chunk I, first try (2026-12-26): solved later

The cuts read off here came half from walks won and lost, and from recordings with a live opponent. Two lessons: a cut changes the way the search takes as well as the points, so read a cut off from points only SC2 can be steering for; and the lead noted then, "the cut goes to the corner of the neighbour that was created first", was right. The rule: "How SC2 cuts the mesh", at the end of this log. *Failed ideas:* 5, 11 to 15.

## Chunk F2: the target's own corners count when points are left out

*Chunk F2 (2026-12-26): the target's own corners count when points are left out; P7's lower side.* The mesh gives two points at P7's lower left corner: A = P7SW(0,-1280) and B = P7SW(1145,-573). From P0 SC2 steers for B, from P3 for A. Leaving out from the end backwards gives both, if B stays: the line from A to P7's centre passes P7's own corner at about 994 fp. So **a point is left out only if the line passes the target's corners at 1024 fp too**. And the rule "last point, target in sight: go there" holds from the first loop on, not from the second. In the script (part `own`): 458 walks wrong before, 452 now. Won 8 (P7 to P0 6, P4 to P0 2), lost 2, both P4 to P0: `side-7w-p4` loop 79 from its loop 10, `like-for-like-24w-run2` loop 3413 from its loop 12. The 5312 walks from rest do not change.

*Where it counts most is behind another fault.* The script enters P7 by the left side, against P4. With that side closed by hand, and the cut at P2–P7 as SC2 has it (chunk I), the same rule makes 124 walks exact and loses the same 2: 458 to 336 walks, 3645 to 1920 wrong loops; P0 to P7 55 of 57, P3 to P7 23 of 29, P5 to P7 20 of 37. Without the cut it is 61. Neither is in the script: a closed side for one patch is no rule.

*Closed sides are not the rule.* P4's left side against P5 has the same shape as P7's against P4, only moved, and SC2 walks through it: closed, 289 walks are lost. P6: 582 lost. P3: 15 won and 35 lost, all from P0, so it depends on where the worker starts. P1, P2, P5 and P4's right side: no walk decides.

*Failed ideas:* 1, 2, 6, 7, 23, 24, and leaving out from the start forwards (right since chunk P).

## Chunk F and F3, first tries (2026-12-26 and 27): solved later

Every measure of length tried sent all 113 walks to P7 in by the side; SC2 goes round, up to 2545 fp longer, and still takes P4's left side from 1594 fp on. So it was no question of length: SC2's mesh had to differ. It does: "Why SC2 never goes in by P7's left side" and "How SC2 cuts the mesh", at the end of this log. *Failed ideas:* 1 to 14.

*Left over, chunk K (2026-12-28).* P3 to P4 from behind the mineral line, 5400 to 5600 fp to the right of P3's centre: SC2 goes over the top of P5 (its upper right corner), the script below P5 and in by P4's left side. With that side shut 91 others are lost. *Read off since: "Chunk K" at the end of this log.* One walk without an opponent showed it, `corner-s1-top-a` 98. *Since `sweep-map-p3-p4` was recorded without one, 28 do, 14 on the top base and 13 on the bottom one beside it: a real fault, the same on both.*

## Chunk G1, open: to P6 between P2 and P7, or left of P2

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

## Chunk G2 and G2b: two faults on the way to P6

*Chunk G2 (2026-12-27): two faults, not one.* (a) From loop 26 on, past P2's upper right corner, SC2 stays with its corner point P2NE(1280,-905) until it arrives, though the line to it is blocked by that corner; the script searches again and takes the next point 2 or 3 loops early. That is chunk D3, next. (b) On loops 11 and 12, held at P7's left side: the push goes side by side ("Nobody comes nearer", below the log). Solved: in the script (part `sides`) 452 walks wrong before, 433 now, 19 won, none lost.

## Chunk D3: a point that is not the last is let go of on arrival

*Chunk D3, solved (2026-12-27): a point that is not the last is let go of on arrival, not before.* All 289 loops on which the line to the point is blocked and a new search gives another point were listed, with what SC2 does. Is it not the last point, and does the new path only leave it out: SC2 stays, 80 of 80 clear loops (P2NE(1280,-905) 62, P7SW(-1280,905) 18). Is it the last point: SC2 searches again and goes to the target, 99 of 99. Does the new path put a point in between: it searches again. So it is the rule already known, "only the last point is let go of early"; the script broke it, because the new search dropped the point. In the script (part `stay`): 433 walks wrong before, 420 now, 13 won (P2 to P4 7, P7 to P4 6), none lost, 3417 wrong loops instead of 3610.

*Beside it:* `Net.route` took points out of the list it remembers for a place, so asking twice gave two answers. It works on a copy now. No earlier result changes: nothing asked twice before.

## Chunk G2a: half a step when the push stretches it too far

*Chunk G2a, half solved (2026-12-27): when the push stretches a step too far, SC2 takes half of it.* On 57 loops of all walks to P6 the worker suddenly loses speed, from about 710 to 390 fp per loop, 54 at P2's upper right corner and 3 at its lower left one. It happens nowhere else in the recordings. The place is the middle between the start and the pushed end of the step, rounded down on the map's axes and pushed off once more: 55 of 57 to the fp, the other 2 are 1 fp off. No full step fits a half by chance. In the script (part `half`): 420 walks wrong before, 405 now, 15 won, none lost, 40 more with fewer wrong loops.

## Chunk G2c, open: cut back to 720 fp or halved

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

## P0 to P3, open: which side of P0

*Open, P0 to P3:* which side of P0 SC2 goes round. The same fault as G1; the tipping points of both bases, without an opponent, are in "Recorded again without an opponent". The numbers that stood here came from recordings with one.

## Chunk G3: three wrong first steps were our reading

*Chunk G3 (2026-12-27): three wrong first steps were our reading.* In `aband-chain-q12` 162, `aband-chain-q20` 162 and `aband-chain-q20b` 158 a worker leaves the nexus towards one patch, takes one step of 40 fp, and is then sent to P6 by SC2 while it moves. The check let it start from rest, so 39 fp were missing. With the speed it had, all three first steps are exact. Of the 3558 walks SC2 sent on these are the only ones that begin with a step of 79 fp. So SC2 itself can send a worker on in mid-walk; it keeps its speed then, as after our own order. [Wrong, found 2026-12-29: the recorder sent these workers to P6. The six files without an enemy say so, `abandonTag` and `abandonTo`. SC2 is not known to send a worker on in mid-walk.]

## Chunk L, with M: a step longer than 720 fp by rounding alone is cut back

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

## Chunk N: on arrival the next point comes first

*3 of 4 walks solved (2026-12-27).* Home from P6, loop 27: the worker arrives at P2's upper left point (0, 1280). The script went straight for the nexus. SC2 steers for (-573, 1145) at the same corner, the first point of a search made from that place. The line to the next point of the old path is blocked there.

So on the loop of arrival SC2 takes the next point, and if the line to it is blocked it searches again. Whether the *target* is in sight counts from the next loop on: from P7 to P0 four workers arrive at P4's lower left point with P0 in sight and still steer for P0's lower right point for one loop. All four rules were known; only their order was wrong. 373 walks wrong before, 370 now, none lost.

*Solved (2026-12-28), one walk:* `p2p-rest-p5-p6-top` 141, loop 27. The new path has only the place left at which the nexus is entered, (-905, 905) from its corner, and the line to the nexus's centre is blocked. SC2 steers for that place. The script had two exceptions for this point: the worker never steered for it, and step 4 never took it out. Without both it is a point like any other: nearly always the point before it sees the centre, so step 4 takes it out, and here it stays. Won 1, lost 0. *Thin:* this is the only loop of all walks on which it stays and matters.

*Failed ideas:* 28 and 29.

## Chunk O, with J1 and J2: points near the one before are left out

*Solved (2026-12-27).* From P1, P2 and P6 to P3, SC2 keeps P2's lower left point (-1263, -210) until the worker arrives. The script let go of it 522 to 997 fp before, on all 10 walks. It had two meanings of "the last point": last before smoothing for "the target is in sight", last after smoothing for "nearer than 1024 fp". Before smoothing P0's diagonal point follows, 26000 fp further on, so P2's point is not the last.

With the first meaning for both rules the 10 walks came right, and 4 exact ones to P0 were lost: the nexus corner, where SC2 does let go within 1024 fp although two more points follow. Those two lie 421 and 795 fp from the first one. So **step 3 works along the whole path: a point nearer than 1024 fp to the one before is left out**, as it is when it is that near to the worker. At the nexus corner the first point is the last one then, and nothing is lost.

In the script (part `chain`): 370 walks wrong before, 289 now, 81 won, none lost. Most of them were not meant: P4 and P7 to P5 43 (chunks J1 and J2 but for 4 walks to P1, which are chunk P now; the two points of P4's lower left corner lie 675 fp apart), P5 to P7 9, P3 to the other patches 17. The limit is now well supported: 1000 fp loses 45 walks, 1060 loses 73.

*Simpler as well:* smoothing need no longer go "from the end backwards"; that had been needed because points stood too close together.

*Beside it:* 19 walks that were wrong before have more wrong loops, 17 of them to P7. SC2 has one more point there, at P7's own corner (chunk F). Without it the script takes P4's point for the last and lets go of it too early.

## Chunk P, open: P4's corner points are let go of early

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

## Chunk T: the inner corners of the ground's edge are cut

*Solved (2026-12-28).* From P6 to P5 along the cliff (`like-for-like-24w-run2` 3985 and 4537, opponent killed) SC2 steers for P7's upper right corner + (1189, 476) and then for P5's upper right corner + (475, 1188). All 48 and 42 loops fit to the fp. The first point lies on a mesh edge to (137, 166), the second on one to (132, 171). Both places are in the middle of a straight wall in our edge of the ground, exactly one tile from an inner corner, (137, 165) and (131, 171). The points on the edges to these inner corners themselves are wrong on nearly every loop.

So SC2 cuts an inner corner of the cliff's edge at 45 degrees, one tile along each wall. On a staircase of single tiles the cuts join into one slanted line. The clone `cis5603` turns such steps into slanted edges as well.

In the script (part `slant`): 289 walks wrong before and now, 2876 loops before, 2798 now. Walks that had no part in finding it: `corner-s1-a` 46 to P3 22 wrong loops before, 2 now; `like-for-like-16w-run2` 1292 from P6 to P1 22 before, 1 now. Won: `sweep-rank-p3-top` 3485, P3 to P7. Lost: `sweep-rank-ghost-p3-top` 6763, P3 to P7. These two start at the same place and SC2 goes different ways (next entry), so one of them is always wrong.

*Not shown:* an inner corner with two long walls. The only one on this map, (113, 151), is far from every walk.

## Chunks R, S and P0 to P3: the recordings contradict each other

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

## Only recordings without an opponent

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

## The 1 fp walks: three of four solved, by taking exceptions out

*Found 2026-12-28.* Four walks were wrong by 1 fp on one loop. They were expected to be one way of rounding; they are three faults, and two of them were exceptions of ours.

- **A slow worker near its point turns at once like any other.** `side-7w-p1-bot-a` 76, loop 37, and `pick-p7-s0-bot-a` 78, loop 18: 40 fp per loop, 1536 and 1511 fp left after the step. We asked "slow?" before "near?". Of 9926 different slow steps two tell the orders apart near a point, and both want this one.
- **A step longer than 720 fp is cut back, pushed or not.** `gather-24w-p0-long-bot-b` 247, loop 20: P2 pushes the step to (587, 417), 720.04 long. Chunk L's cut makes it (586, 416), which is SC2's step. The script cut only steps that were not pushed, and rounded 720.04 to 720 before asking whether it was too long.
- *Open, set aside:* `like-for-like-24w` 3806, loop 5. P2's corner point on the bottom base lies at (1280, 906) from the corner, not 905: 10 steps or more fit only 906, none only 905. P2's on the top base and P7's on both have 905. The edge runs at 45 degrees, the unit vector is 2896 both ways and 1280 times that is 905.0 exactly, so rounding does not make the difference. Two ideas, rows 41 and 42. `path-finder-facts.py`, "points", holds the four places.

Won 3, lost 0.

## Recorded again without an opponent: R, S and P0 to P3 are real, and SC2 does not contradict itself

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

## Why SC2 never goes in by P7's left side: the triangle there has its middle on the side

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

## How SC2 cuts the mesh: corner by corner, in the order it made the footprints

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

## G1 on the mesh as it is now: the measure is wrong by a constant, not by its shape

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

## One triangle holds the target: the right one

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

## Chunk S: out of P3 is a choice of way round too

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

## Chunk K: P3 to P4 is a choice of way round too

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

## P0's right side is open: the rule about the middle is not the whole truth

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
