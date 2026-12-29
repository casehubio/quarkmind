# SC2 physics: every idea that failed

**Look here before trying an idea.** Two lists: the path finder, and everything else. A failed idea is written here in the commit in which it failed, and as code where code can run it.

## What does not work: every failed idea for the path finder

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

## Dead ends outside the path finder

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
