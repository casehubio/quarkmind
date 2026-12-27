# SC2 recordings index

Per-loop recordings in `quarkmind-sc2/src/test/resources/profiler/`. **Generated: do not edit.** Regenerate after adding a recording:

```bash
python3 quarkmind-sc2/src/test/resources/profiler/index-recordings.py
```

The numbers are counted from the rows; only the text under each heading is written by hand (in the script). Start here before asking for a new recording. Per-tick economy recordings are in `calibration-catalogue.md`.

## Which one do I need

| Question | Recordings | Lookup |
|---|---|---|
| How a worker walks, brakes, stops, deposits | One worker, one patch | `--walks --alone --to P4` |
| The same walk seen again, to tell rule from chance | repeat, group, side | `--walks --to P4 --from 126.848,161.367` |
| Who gets a dock when several arrive | N workers sent to one patch on one loop |  |
| Whether a worker waits or leaves | Timed arrival, both kinds; the limit at 24 to 26 |  |
| Which patch it goes to next | pick, sweep |  |
| Whether the finished emulator is right | The real game start, then full mineral lines |  |

Which workers to send in a new recording, and when: `sc2-physics-constants.md` §0.

`index-recordings.py --walks` lists single walks with file, worker tag, loops, start and end, ready to compare with the emulator. Filters: `--alone`, `--max-workers N`, `--to P4` or `--to home`, `--from x,y`, `--base top`, `--file TEXT`.

## Complete walks on record

Every loop recorded, one destination throughout. In brackets: different start points, both bases taken together. The columns are the most workers on the map during the walk.

| To | 1 | 2 | 3 to 5 | 6 to 12 | 13 or more |
|---|---|---|---|---|---|
| P0 | 52 (45) | 98 (28) | 169 (43) | 432 (130) | 539 (344) |
| P1 | 56 (45) | 13 (13) | 46 (33) | 313 (134) | 487 (344) |
| P2 | 55 (50) | 23 (22) | 138 (58) | 372 (155) | 496 (370) |
| P3 | 49 (41) | 36 (32) | 118 (76) | 399 (137) | 611 (296) |
| P4 | 61 (45) | 8 (8) | 191 (74) | 358 (154) | 570 (292) |
| P5 | 46 (35) | 10 (10) | 140 (42) | 347 (131) | 527 (306) |
| P6 | 49 (43) | 12 (12) | 36 (27) | 302 (123) | 564 (288) |
| P7 | 48 (42) | 13 (13) | 113 (49) | 327 (153) | 543 (338) |
| home | 393 (330) | 230 (143) | 959 (409) | 2488 (1043) | 5071 (3074) |

Patches, top base: P0 (125, 165.5), P1 (131, 159.5), P2 (131, 161.5), P3 (126, 166.5), P4 (130, 164.5), P5 (129, 165.5), P6 (132, 160.5), P7 (131, 163.5). Nexus (124.5, 159.5). Bottom base: y becomes 208 - y.

## Recordings

Workers: the most on the map on one loop; in brackets the number of different ones when that is more. Walks: complete ones, by destination. Orders: SC2's own target patch is recorded. "Same positions": another launch in which every worker was at the same place on every loop; its walks are counted once in the table above. Do not count it as more evidence.

"Opponent alive": made before 2026-12-23, when the recorders did not kill the computer player out of sight, and running past loop 400. It starts to build at about loop 420, and from about loop 850 that can change how our workers walk (physics doc, rung 1j). To be recorded again. Shorter recordings end before it builds anything.

Without orders the patch is worked out from the loop on which the worker stops. Tried on the recordings that do have orders: right 5922, wrong 0, uncertain 114. Uncertain walks are left out.

`worker-legs-p0-p7.txt` holds the lone walks of `debug-create-1w-p0..p7` as steps per loop, for `RecordedLegReplayTest`.

### One worker, one patch

One created probe, sent once to one patch, then left alone for whole mining cycles. p0..p7 cover every patch. The base for walking, rounding, braking, aim, stopping and deposit. `far` goes to P7, `mid` to P6. lone: from a chosen start tile.

| Recording | Base | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|
| `debug-create-1w-far` | top | 344-843 | 1 | no | P7 x4, home x4 | opponent alive |
| `debug-create-1w-mid` | bottom | 344-843 | 1 | no | P6 x4, home x4 | opponent alive |
| `debug-create-1w-p0` | top | 344-843 | 1 | no | P0 x5, home x5 | opponent alive |
| `debug-create-1w-p1` | top | 344-843 | 1 | no | P1 x5, home x5 | opponent alive |
| `debug-create-1w-p1-run2` | bottom | 344-843 | 1 | no | P1 x5, home x5 | opponent alive |
| `debug-create-1w-p2` | top | 344-843 | 1 | no | P2 x5, home x5 | opponent alive |
| `debug-create-1w-p3` | top | 344-843 | 1 | no | P3 x4, home x4 | opponent alive |
| `debug-create-1w-p4` | bottom | 344-843 | 1 | no | P4 x4, home x4 | opponent alive |
| `debug-create-1w-p4-run2` | top | 344-843 | 1 | no | P4 x4, home x4 | opponent alive |
| `debug-create-1w-p5` | bottom | 344-843 | 1 | no | P5 x4, home x4 | opponent alive |
| `debug-create-1w-p6` | bottom | 344-843 | 1 | no | P6 x4, home x4 | opponent alive; same positions as `debug-create-1w-mid` |
| `debug-create-1w-p7` | bottom | 344-843 | 1 | no | P7 x4, home x4 | opponent alive |
| `debug-create-1w` | bottom | 344-843 | 1 | no | P0 x5, home x5 | opponent alive |
| `lone-s30-p4-a` | bottom | 46-195 | 1 | yes | P4 x1, home x1 |  |
| `lone-s30-p4-b` | top | 46-195 | 1 | yes | P4 x1, home x1 |  |
| `lone-s30-p4-c` | top | 46-195 | 1 | yes | P4 x1, home x1 | same positions as `lone-s30-p4-b` |
| `lone-s30-p4-d` | bottom | 46-195 | 1 | yes | P4 x1, home x1 | same positions as `lone-s30-p4-a` |

### One worker, from patch to patch

p2p-KIND-pA-pB-base, one launch each (`PatchToPatchWalkProfilerTest`, #916). rest: created where a lone worker docks at patch A and sent to B. sent: walks from the nexus to A and is ordered to B on the loop it arrives at the dock; its order changes on the way, so that walk is not counted here as a complete one. It keeps its speed then, while a worker SC2 itself sends on at a dock starts again from rest.

| Recording | Base | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|
| `p2p-rest-p0-p1-bot` | bottom | 46-295 | 1 | yes | P1 x2, home x2 |  |
| `p2p-rest-p0-p1-top` | top | 46-295 | 1 | yes | P1 x2, home x2 |  |
| `p2p-rest-p0-p2-bot` | bottom | 46-295 | 1 | yes | P2 x2, home x2 |  |
| `p2p-rest-p0-p2-top` | top | 46-295 | 1 | yes | P2 x2, home x2 |  |
| `p2p-rest-p0-p3-bot` | bottom | 46-295 | 1 | yes | P3 x2, home x2 |  |
| `p2p-rest-p0-p3-top` | top | 46-295 | 1 | yes | P3 x2, home x2 |  |
| `p2p-rest-p0-p4-bot` | bottom | 46-295 | 1 | yes | P4 x2, home x2 |  |
| `p2p-rest-p0-p4-top` | top | 46-295 | 1 | yes | P4 x2, home x2 |  |
| `p2p-rest-p0-p5-bot` | bottom | 46-295 | 1 | yes | P5 x2, home x2 |  |
| `p2p-rest-p0-p5-top` | top | 46-295 | 1 | yes | P5 x2, home x2 |  |
| `p2p-rest-p0-p6-bot` | bottom | 46-295 | 1 | yes | P6 x2, home x1 |  |
| `p2p-rest-p0-p6-top` | top | 46-295 | 1 | yes | P6 x2, home x1 |  |
| `p2p-rest-p0-p7-bot` | bottom | 46-295 | 1 | yes | P7 x2, home x1 |  |
| `p2p-rest-p0-p7-top` | top | 46-295 | 1 | yes | P7 x2, home x1 |  |
| `p2p-rest-p1-p0-bot` | bottom | 46-295 | 1 | yes | P0 x2, home x2 |  |
| `p2p-rest-p1-p0-top` | top | 46-295 | 1 | yes | P0 x2, home x2 |  |
| `p2p-rest-p1-p2-bot` | bottom | 46-295 | 1 | yes | P2 x3, home x2 |  |
| `p2p-rest-p1-p2-top` | top | 46-295 | 1 | yes | P2 x3, home x2 |  |
| `p2p-rest-p1-p3-bot` | bottom | 46-295 | 1 | yes | P3 x2, home x1 |  |
| `p2p-rest-p1-p3-top` | top | 46-295 | 1 | yes | P3 x2, home x1 |  |
| `p2p-rest-p1-p4-bot` | bottom | 46-295 | 1 | yes | P4 x2, home x1 |  |
| `p2p-rest-p1-p4-top` | top | 46-295 | 1 | yes | P4 x2, home x2 |  |
| `p2p-rest-p1-p5-bot` | bottom | 46-295 | 1 | yes | P5 x2, home x1 |  |
| `p2p-rest-p1-p5-top` | top | 46-295 | 1 | yes | P5 x2, home x1 |  |
| `p2p-rest-p1-p6-bot` | bottom | 46-295 | 1 | yes | P6 x2, home x2 |  |
| `p2p-rest-p1-p6-top` | top | 46-295 | 1 | yes | P6 x2, home x2 |  |
| `p2p-rest-p1-p7-bot` | bottom | 46-295 | 1 | yes | P7 x2, home x2 |  |
| `p2p-rest-p1-p7-top` | top | 46-295 | 1 | yes | P7 x2, home x2 |  |
| `p2p-rest-p2-p0-bot` | bottom | 46-295 | 1 | yes | P0 x2, home x2 |  |
| `p2p-rest-p2-p0-top` | top | 46-295 | 1 | yes | P0 x2, home x2 | same positions as `p2p-rest-p2-p0-bot` |
| `p2p-rest-p2-p1-bot` | bottom | 46-295 | 1 | yes | P1 x3, home x2 |  |
| `p2p-rest-p2-p1-top` | top | 46-295 | 1 | yes | P1 x3, home x2 |  |
| `p2p-rest-p2-p3-bot` | bottom | 46-295 | 1 | yes | P3 x2, home x1 |  |
| `p2p-rest-p2-p3-top` | top | 46-295 | 1 | yes | P3 x2, home x1 | same positions as `p2p-rest-p2-p3-bot` |
| `p2p-rest-p2-p4-bot` | bottom | 46-295 | 1 | yes | P4 x2, home x2 |  |
| `p2p-rest-p2-p4-top` | top | 46-295 | 1 | yes | P4 x2, home x2 |  |
| `p2p-rest-p2-p5-bot` | bottom | 46-295 | 1 | yes | P5 x2, home x2 |  |
| `p2p-rest-p2-p5-top` | top | 46-295 | 1 | yes | P5 x2, home x2 |  |
| `p2p-rest-p2-p6-bot` | bottom | 46-295 | 1 | yes | P6 x2, home x2 |  |
| `p2p-rest-p2-p6-top` | top | 46-295 | 1 | yes | P6 x2, home x2 | same positions as `p2p-rest-p2-p6-bot` |
| `p2p-rest-p2-p7-bot` | bottom | 46-295 | 1 | yes | P7 x2, home x2 |  |
| `p2p-rest-p2-p7-top` | top | 46-295 | 1 | yes | P7 x2, home x2 |  |
| `p2p-rest-p3-p0-bot` | bottom | 46-295 | 1 | yes | P0 x2, home x2 |  |
| `p2p-rest-p3-p0-top` | top | 46-295 | 1 | yes | P0 x2, home x2 |  |
| `p2p-rest-p3-p1-bot` | bottom | 46-295 | 1 | yes | P1 x2, home x2 |  |
| `p2p-rest-p3-p1-top` | top | 46-295 | 1 | yes | P1 x2, home x2 |  |
| `p2p-rest-p3-p2-bot` | bottom | 46-295 | 1 | yes | P2 x2, home x2 |  |
| `p2p-rest-p3-p2-top` | top | 46-295 | 1 | yes | P2 x2, home x2 |  |
| `p2p-rest-p3-p4-bot` | bottom | 46-295 | 1 | yes | P4 x2, home x2 |  |
| `p2p-rest-p3-p4-top` | top | 46-295 | 1 | yes | P4 x2, home x2 |  |
| `p2p-rest-p3-p5-bot` | bottom | 46-295 | 1 | yes | P5 x2, home x2 |  |
| `p2p-rest-p3-p5-top` | top | 46-295 | 1 | yes | P5 x2, home x2 |  |
| `p2p-rest-p3-p6-bot` | bottom | 46-295 | 1 | yes | P6 x2, home x1 |  |
| `p2p-rest-p3-p6-top` | top | 46-295 | 1 | yes | P6 x2, home x1 |  |
| `p2p-rest-p3-p7-bot` | bottom | 46-295 | 1 | yes | P7 x2, home x2 |  |
| `p2p-rest-p3-p7-top` | top | 46-295 | 1 | yes | P7 x2, home x2 |  |
| `p2p-rest-p4-p0-bot` | bottom | 46-295 | 1 | yes | P0 x3, home x2 |  |
| `p2p-rest-p4-p0-top` | top | 46-295 | 1 | yes | P0 x3, home x2 | same positions as `p2p-rest-p4-p0-bot` |
| `p2p-rest-p4-p1-bot` | bottom | 46-295 | 1 | yes | P1 x2, home x2 |  |
| `p2p-rest-p4-p1-top` | top | 46-295 | 1 | yes | P1 x2, home x2 |  |
| `p2p-rest-p4-p2-bot` | bottom | 46-295 | 1 | yes | P2 x3, home x2 |  |
| `p2p-rest-p4-p2-top` | top | 46-295 | 1 | yes | P2 x3, home x2 |  |
| `p2p-rest-p4-p3-bot` | bottom | 46-295 | 1 | yes | P3 x2, home x2 |  |
| `p2p-rest-p4-p3-top` | top | 46-295 | 1 | yes | P3 x2, home x2 |  |
| `p2p-rest-p4-p5-bot` | bottom | 46-295 | 1 | yes | P5 x2, home x2 |  |
| `p2p-rest-p4-p5-top` | top | 46-295 | 1 | yes | P5 x2, home x2 |  |
| `p2p-rest-p4-p6-bot` | bottom | 46-295 | 1 | yes | P6 x2, home x2 |  |
| `p2p-rest-p4-p6-top` | top | 46-295 | 1 | yes | P6 x2, home x1 |  |
| `p2p-rest-p4-p7-bot` | bottom | 46-295 | 1 | yes | P7 x2, home x2 |  |
| `p2p-rest-p4-p7-top` | top | 46-295 | 1 | yes | P7 x2, home x2 | same positions as `p2p-rest-p4-p7-bot` |
| `p2p-rest-p5-p0-bot` | bottom | 46-295 | 1 | yes | P0 x3, home x2 |  |
| `p2p-rest-p5-p0-top` | top | 46-295 | 1 | yes | P0 x3, home x2 |  |
| `p2p-rest-p5-p1-bot` | bottom | 46-295 | 1 | yes | P1 x2, home x2 |  |
| `p2p-rest-p5-p1-top` | top | 46-295 | 1 | yes | P1 x2, home x2 |  |
| `p2p-rest-p5-p2-bot` | bottom | 46-295 | 1 | yes | P2 x2, home x2 |  |
| `p2p-rest-p5-p2-top` | top | 46-295 | 1 | yes | P2 x2, home x2 |  |
| `p2p-rest-p5-p3-bot` | bottom | 46-295 | 1 | yes | P3 x2, home x2 |  |
| `p2p-rest-p5-p3-top` | top | 46-295 | 1 | yes | P3 x2, home x2 |  |
| `p2p-rest-p5-p4-bot` | bottom | 46-295 | 1 | yes | P4 x2, home x2 |  |
| `p2p-rest-p5-p4-top` | top | 46-295 | 1 | yes | P4 x2, home x2 |  |
| `p2p-rest-p5-p6-bot` | bottom | 46-295 | 1 | yes | P6 x2, home x1 |  |
| `p2p-rest-p5-p6-top` | top | 46-295 | 1 | yes | P6 x2, home x1 |  |
| `p2p-rest-p5-p7-bot` | bottom | 46-295 | 1 | yes | P7 x2, home x2 |  |
| `p2p-rest-p5-p7-top` | top | 46-295 | 1 | yes | P7 x2, home x2 |  |
| `p2p-rest-p6-p0-bot` | bottom | 46-295 | 1 | yes | P0 x2, home x2 |  |
| `p2p-rest-p6-p0-top` | top | 46-295 | 1 | yes | P0 x2, home x2 |  |
| `p2p-rest-p6-p1-bot` | bottom | 46-295 | 1 | yes | P1 x2, home x2 |  |
| `p2p-rest-p6-p1-top` | top | 46-295 | 1 | yes | P1 x2, home x2 |  |
| `p2p-rest-p6-p2-bot` | bottom | 46-295 | 1 | yes | P2 x3, home x2 |  |
| `p2p-rest-p6-p2-top` | top | 46-295 | 1 | yes | P2 x3, home x2 |  |
| `p2p-rest-p6-p3-bot` | bottom | 46-295 | 1 | yes | P3 x2, home x1 |  |
| `p2p-rest-p6-p3-top` | top | 46-295 | 1 | yes | P3 x2, home x1 |  |
| `p2p-rest-p6-p4-bot` | bottom | 46-295 | 1 | yes | P4 x2, home x2 |  |
| `p2p-rest-p6-p4-top` | top | 46-295 | 1 | yes | P4 x2, home x2 |  |
| `p2p-rest-p6-p5-bot` | bottom | 46-295 | 1 | yes | P5 x2, home x1 |  |
| `p2p-rest-p6-p5-top` | top | 46-295 | 1 | yes | P5 x2, home x1 |  |
| `p2p-rest-p6-p7-bot` | bottom | 46-295 | 1 | yes | P7 x2, home x2 |  |
| `p2p-rest-p6-p7-top` | top | 46-295 | 1 | yes | P7 x2, home x2 |  |
| `p2p-rest-p7-p0-bot` | bottom | 46-295 | 1 | yes | P0 x2, home x2 |  |
| `p2p-rest-p7-p0-top` | top | 46-295 | 1 | yes | P0 x2, home x2 |  |
| `p2p-rest-p7-p1-bot` | bottom | 46-295 | 1 | yes | P1 x3, home x2 |  |
| `p2p-rest-p7-p1-top` | top | 46-295 | 1 | yes | P1 x3, home x2 |  |
| `p2p-rest-p7-p2-bot` | bottom | 46-295 | 1 | yes | P2 x3, home x2 |  |
| `p2p-rest-p7-p2-top` | top | 46-295 | 1 | yes | P2 x3, home x2 |  |
| `p2p-rest-p7-p3-bot` | bottom | 46-295 | 1 | yes | P3 x2, home x2 |  |
| `p2p-rest-p7-p3-top` | top | 46-295 | 1 | yes | P3 x2, home x2 |  |
| `p2p-rest-p7-p4-bot` | bottom | 46-295 | 1 | yes | P4 x2, home x2 |  |
| `p2p-rest-p7-p4-top` | top | 46-295 | 1 | yes | P4 x2, home x2 |  |
| `p2p-rest-p7-p5-bot` | bottom | 46-295 | 1 | yes | P5 x2, home x2 |  |
| `p2p-rest-p7-p5-top` | top | 46-295 | 1 | yes | P5 x2, home x2 |  |
| `p2p-rest-p7-p6-bot` | bottom | 46-295 | 1 | yes | P6 x2, home x1 |  |
| `p2p-rest-p7-p6-top` | top | 46-295 | 1 | yes | P6 x2, home x1 |  |
| `p2p-sent-p0-p1-bot` | bottom | 46-295 | 1 | yes | P1 x1, home x1 |  |
| `p2p-sent-p0-p1-top` | top | 46-295 | 1 | yes | P1 x1, home x1 |  |
| `p2p-sent-p0-p2-bot` | bottom | 46-295 | 1 | yes | P2 x1, home x1 |  |
| `p2p-sent-p0-p2-top` | top | 46-295 | 1 | yes | P2 x1, home x1 |  |
| `p2p-sent-p0-p3-bot` | bottom | 46-295 | 1 | yes | P3 x1, home x1 |  |
| `p2p-sent-p0-p3-top` | top | 46-295 | 1 | yes | P3 x1, home x1 |  |
| `p2p-sent-p0-p4-bot` | bottom | 46-295 | 1 | yes | P4 x1, home x1 |  |
| `p2p-sent-p0-p4-top` | top | 46-295 | 1 | yes | P4 x1, home x1 |  |
| `p2p-sent-p0-p5-bot` | bottom | 46-295 | 1 | yes | P5 x1, home x1 |  |
| `p2p-sent-p0-p5-top` | top | 46-295 | 1 | yes | P5 x1, home x1 |  |
| `p2p-sent-p0-p6-bot` | bottom | 46-295 | 1 | yes | P6 x1, home x1 |  |
| `p2p-sent-p0-p6-top` | top | 46-295 | 1 | yes | P6 x1, home x1 |  |
| `p2p-sent-p0-p7-bot` | bottom | 46-295 | 1 | yes | P7 x1, home x1 |  |
| `p2p-sent-p0-p7-top` | top | 46-295 | 1 | yes | P7 x1, home x1 |  |
| `p2p-sent-p1-p0-bot` | bottom | 46-295 | 1 | yes | P0 x1, home x1 |  |
| `p2p-sent-p1-p0-top` | top | 46-295 | 1 | yes | P0 x1, home x1 |  |
| `p2p-sent-p1-p2-bot` | bottom | 46-295 | 1 | yes | P2 x1, home x2 |  |
| `p2p-sent-p1-p2-top` | top | 46-295 | 1 | yes | P2 x1, home x2 |  |
| `p2p-sent-p1-p3-bot` | bottom | 46-295 | 1 | yes | P3 x1, home x1 |  |
| `p2p-sent-p1-p3-top` | top | 46-295 | 1 | yes | P3 x1, home x1 |  |
| `p2p-sent-p1-p4-bot` | bottom | 46-295 | 1 | yes | P4 x1, home x1 |  |
| `p2p-sent-p1-p4-top` | top | 46-295 | 1 | yes | P4 x1, home x1 |  |
| `p2p-sent-p1-p5-bot` | bottom | 46-295 | 1 | yes | P5 x1, home x1 |  |
| `p2p-sent-p1-p5-top` | top | 46-295 | 1 | yes | P5 x1, home x1 |  |
| `p2p-sent-p1-p6-bot` | bottom | 46-295 | 1 | yes | P6 x1, home x1 |  |
| `p2p-sent-p1-p6-top` | top | 46-295 | 1 | yes | P6 x1, home x1 |  |
| `p2p-sent-p1-p7-bot` | bottom | 46-295 | 1 | yes | P7 x1, home x1 |  |
| `p2p-sent-p1-p7-top` | top | 46-295 | 1 | yes | P7 x1, home x1 |  |
| `p2p-sent-p2-p0-bot` | bottom | 46-295 | 1 | yes | P0 x1, home x1 |  |
| `p2p-sent-p2-p0-top` | top | 46-295 | 1 | yes | P0 x1, home x1 |  |
| `p2p-sent-p2-p1-bot` | bottom | 46-295 | 1 | yes | P1 x1, home x2 |  |
| `p2p-sent-p2-p1-top` | top | 46-295 | 1 | yes | P1 x1, home x2 |  |
| `p2p-sent-p2-p3-bot` | bottom | 46-295 | 1 | yes | P3 x1, home x1 |  |
| `p2p-sent-p2-p3-top` | top | 46-295 | 1 | yes | P3 x1, home x1 |  |
| `p2p-sent-p2-p4-bot` | bottom | 46-295 | 1 | yes | P4 x1, home x1 |  |
| `p2p-sent-p2-p4-top` | top | 46-295 | 1 | yes | P4 x1, home x1 |  |
| `p2p-sent-p2-p5-bot` | bottom | 46-295 | 1 | yes | P5 x1, home x1 |  |
| `p2p-sent-p2-p5-top` | top | 46-295 | 1 | yes | P5 x1, home x1 |  |
| `p2p-sent-p2-p6-bot` | bottom | 46-295 | 1 | yes | P6 x1, home x1 |  |
| `p2p-sent-p2-p6-top` | top | 46-295 | 1 | yes | P6 x1, home x1 |  |
| `p2p-sent-p2-p7-bot` | bottom | 46-295 | 1 | yes | P7 x1, home x1 |  |
| `p2p-sent-p2-p7-top` | top | 46-295 | 1 | yes | P7 x1, home x1 |  |
| `p2p-sent-p3-p0-bot` | bottom | 46-295 | 1 | yes | P0 x1, P3 x1, home x2 |  |
| `p2p-sent-p3-p0-top` | top | 46-295 | 1 | yes | P0 x1, P3 x1, home x2 |  |
| `p2p-sent-p3-p1-bot` | bottom | 46-295 | 1 | yes | P1 x1, home x1 |  |
| `p2p-sent-p3-p1-top` | top | 46-295 | 1 | yes | P1 x1, home x1 |  |
| `p2p-sent-p3-p2-bot` | bottom | 46-295 | 1 | yes | P2 x1, home x1 |  |
| `p2p-sent-p3-p2-top` | top | 46-295 | 1 | yes | P2 x1, home x1 |  |
| `p2p-sent-p3-p4-bot` | bottom | 46-295 | 1 | yes | P4 x1, home x1 |  |
| `p2p-sent-p3-p4-top` | top | 46-295 | 1 | yes | P4 x1, home x1 |  |
| `p2p-sent-p3-p5-bot` | bottom | 46-295 | 1 | yes | P5 x1, home x1 |  |
| `p2p-sent-p3-p5-top` | top | 46-295 | 1 | yes | P5 x1, home x1 |  |
| `p2p-sent-p3-p6-bot` | bottom | 46-295 | 1 | yes | P6 x1, home x1 |  |
| `p2p-sent-p3-p6-top` | top | 46-295 | 1 | yes | P6 x1, home x1 |  |
| `p2p-sent-p3-p7-bot` | bottom | 46-295 | 1 | yes | P7 x1, home x1 |  |
| `p2p-sent-p3-p7-top` | top | 46-295 | 1 | yes | P7 x1, home x1 |  |
| `p2p-sent-p4-p0-bot` | bottom | 46-295 | 1 | yes | P0 x1, home x1 |  |
| `p2p-sent-p4-p0-top` | top | 46-295 | 1 | yes | P0 x1, home x1 |  |
| `p2p-sent-p4-p1-bot` | bottom | 46-295 | 1 | yes | P1 x1, home x1 |  |
| `p2p-sent-p4-p1-top` | top | 46-295 | 1 | yes | P1 x1, home x1 |  |
| `p2p-sent-p4-p2-bot` | bottom | 46-295 | 1 | yes | P2 x1, home x1 |  |
| `p2p-sent-p4-p2-top` | top | 46-295 | 1 | yes | P2 x1, home x1 |  |
| `p2p-sent-p4-p3-bot` | bottom | 46-295 | 1 | yes | P3 x1, home x1 |  |
| `p2p-sent-p4-p3-top` | top | 46-295 | 1 | yes | P3 x1, home x1 |  |
| `p2p-sent-p4-p5-bot` | bottom | 46-295 | 1 | yes | P5 x1, home x1 |  |
| `p2p-sent-p4-p5-top` | top | 46-295 | 1 | yes | P5 x1, home x1 |  |
| `p2p-sent-p4-p6-bot` | bottom | 46-295 | 1 | yes | P6 x1, home x1 |  |
| `p2p-sent-p4-p6-top` | top | 46-295 | 1 | yes | P6 x1, home x1 |  |
| `p2p-sent-p4-p7-bot` | bottom | 46-295 | 1 | yes | P7 x1, home x1 |  |
| `p2p-sent-p4-p7-top` | top | 46-295 | 1 | yes | P7 x1, home x1 |  |
| `p2p-sent-p5-p0-bot` | bottom | 46-295 | 1 | yes | P0 x1, home x1 |  |
| `p2p-sent-p5-p0-top` | top | 46-295 | 1 | yes | P0 x1, home x1 |  |
| `p2p-sent-p5-p1-bot` | bottom | 46-295 | 1 | yes | P1 x1, home x1 |  |
| `p2p-sent-p5-p1-top` | top | 46-295 | 1 | yes | P1 x1, home x1 |  |
| `p2p-sent-p5-p2-bot` | bottom | 46-295 | 1 | yes | P2 x1, home x1 |  |
| `p2p-sent-p5-p2-top` | top | 46-295 | 1 | yes | P2 x1, home x1 |  |
| `p2p-sent-p5-p3-bot` | bottom | 46-295 | 1 | yes | P3 x1, home x1 |  |
| `p2p-sent-p5-p3-top` | top | 46-295 | 1 | yes | P3 x1, home x1 |  |
| `p2p-sent-p5-p4-bot` | bottom | 46-295 | 1 | yes | P4 x1, home x2 |  |
| `p2p-sent-p5-p4-top` | top | 46-295 | 1 | yes | P4 x1, home x1 |  |
| `p2p-sent-p5-p6-bot` | bottom | 46-295 | 1 | yes | P6 x1, home x1 |  |
| `p2p-sent-p5-p6-top` | top | 46-295 | 1 | yes | P6 x1, home x1 |  |
| `p2p-sent-p5-p7-bot` | bottom | 46-295 | 1 | yes | P7 x1, home x1 |  |
| `p2p-sent-p5-p7-top` | top | 46-295 | 1 | yes | P7 x1, home x1 |  |
| `p2p-sent-p6-p0-bot` | bottom | 46-295 | 1 | yes | P0 x1, home x1 |  |
| `p2p-sent-p6-p0-top` | top | 46-295 | 1 | yes | P0 x1, home x1 |  |
| `p2p-sent-p6-p1-bot` | bottom | 46-295 | 1 | yes | P1 x1, home x2 |  |
| `p2p-sent-p6-p1-top` | top | 46-295 | 1 | yes | P1 x1, home x2 |  |
| `p2p-sent-p6-p2-bot` | bottom | 46-295 | 1 | yes | P2 x1, P6 x1, home x2 |  |
| `p2p-sent-p6-p2-top` | top | 46-295 | 1 | yes | P2 x1, P6 x1, home x2 |  |
| `p2p-sent-p6-p3-bot` | bottom | 46-295 | 1 | yes | P3 x1, home x1 |  |
| `p2p-sent-p6-p3-top` | top | 46-295 | 1 | yes | P3 x1, home x1 |  |
| `p2p-sent-p6-p4-bot` | bottom | 46-295 | 1 | yes | P4 x1, home x1 |  |
| `p2p-sent-p6-p4-top` | top | 46-295 | 1 | yes | P4 x1, home x1 |  |
| `p2p-sent-p6-p5-bot` | bottom | 46-295 | 1 | yes | P5 x1, home x1 |  |
| `p2p-sent-p6-p5-top` | top | 46-295 | 1 | yes | P5 x1, home x1 |  |
| `p2p-sent-p6-p7-bot` | bottom | 46-295 | 1 | yes | P7 x1, home x1 |  |
| `p2p-sent-p6-p7-top` | top | 46-295 | 1 | yes | P7 x1, home x1 |  |
| `p2p-sent-p7-p0-bot` | bottom | 46-295 | 1 | yes | P0 x1, home x1 |  |
| `p2p-sent-p7-p0-top` | top | 46-295 | 1 | yes | P0 x1, home x1 |  |
| `p2p-sent-p7-p1-bot` | bottom | 46-295 | 1 | yes | P1 x1, home x2 |  |
| `p2p-sent-p7-p1-top` | top | 46-295 | 1 | yes | P1 x1, home x2 |  |
| `p2p-sent-p7-p2-bot` | bottom | 46-295 | 1 | yes | P2 x1, home x2 |  |
| `p2p-sent-p7-p2-top` | top | 46-295 | 1 | yes | P2 x1, home x2 |  |
| `p2p-sent-p7-p3-bot` | bottom | 46-295 | 1 | yes | P3 x1, home x1 |  |
| `p2p-sent-p7-p3-top` | top | 46-295 | 1 | yes | P3 x1, home x1 |  |
| `p2p-sent-p7-p4-bot` | bottom | 46-295 | 1 | yes | P4 x1, home x1 |  |
| `p2p-sent-p7-p4-top` | top | 46-295 | 1 | yes | P4 x1, home x1 |  |
| `p2p-sent-p7-p5-bot` | bottom | 46-295 | 1 | yes | P5 x1, home x1 |  |
| `p2p-sent-p7-p5-top` | top | 46-295 | 1 | yes | P5 x1, home x1 |  |
| `p2p-sent-p7-p6-bot` | bottom | 46-295 | 1 | yes | P6 x1, home x1 |  |
| `p2p-sent-p7-p6-top` | top | 46-295 | 1 | yes | P6 x1, home x1 |  |

### One worker, other single runs

gate1-1w: P0 with order targets. walk-crossing: does a probe go round a neighbour patch. mineral-1w-facing: with facing.

| Recording | Base | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|
| `gate1-1w-p0` | top | 46-145 | 1 | yes | P0 x1 |  |
| `mineral-1w-facing` | bottom | 2200-3299 | 1 | no | P4 x9, home x9 | opponent alive |
| `walk-crossing-p1` | top | 46-345 | 1 | no | P3 x3, home x2 |  |
| `walk-crossing-patch-1w-p1` | top | 46-345 | 1 | no | P6 x3, home x2 |  |

### Several workers at chosen starts, each to its own patch

For the corner points (physics doc, rung 1i): every start is chosen so that its line to the patch passes the neighbour's corner at a chosen distance (`-Dtrace.spawns`). Use the first walks; after that the workers meet at the patches. corner-s1-a: 10 of the 17 starts lie on the far side of the nexus and are of no use. corner-s3-c: second launch of corner-s3-b.

| Recording | Base | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|
| `corner-s1-a` | top | 46-107 | 17 | yes | P3 x2, P4 x1, P5 x2 |  |
| `corner-s2-a` | top | 46-107 | 12 | yes | P4 x4 |  |
| `corner-s3-a` | top | 46-107 | 9 | yes | P3 x2, P4 x1, P5 x1 |  |
| `corner-s3-b` | bottom | 46-107 | 9 | yes | P3 x2, P4 x1, P5 x1 |  |
| `corner-s3-c` | bottom | 46-107 | 9 | yes | P3 x2, P4 x1, P5 x1 | same positions as `corner-s3-b` |

### Many short rounds: probes created beside a patch corner

For the push out to 1024 fp from a footprint (physics doc, "Nobody comes nearer", #898; `ClearancePushProfilerTest`). Each row names its `round`; the probes are removed after every round, so no walk is complete. push-rest: 5 probes a round, 14 loops (the ones below P0 start on the wrong side and are of no use). push-alone: one probe a round, 20 loops. push-placed: 3 probes a round created inside the 1024 fp, one loop: where SC2 puts them. The three -a files say "opponent alive" only because the recorder did not write the field yet; the profile removed it.

| Recording | Base | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|
| `push-alone-a` | bottom | 47-7008 | 1 (268) | yes | - | opponent alive; 267 breaks in the loops |
| `push-placed-a` | bottom | 47-1853 | 3 (777) | no | - | opponent alive; 258 breaks in the loops |
| `push-placed-b` | bottom | 47-3050 | 3 (1290) | no | - | 429 breaks in the loops |
| `push-placed-c` | top | 47-6501 | 3 (2769) | no | - | 922 breaks in the loops |
| `push-rest-a` | bottom | 47-1980 | 5 (482) | yes | - | opponent alive; 96 breaks in the loops |

### One worker, moved past an obstacle

MOVE orders back and forth past a mineral patch or the nexus. No mining. Rows under `positions`.

| Recording | Base | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|
| `mineral-obstacle-routing` | bottom | 110-911 | 1 | no | - | opponent alive |
| `nexus-obstacle-routing` | bottom | 110-911 | 1 | no | - | opponent alive |

### One worker, pulled off a harvest

The number is the loops of harvest before a MOVE order (-1: none). Shows that progress is lost.

| Recording | Base | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|
| `interrupt-10-regather` | top | 46-345 | 1 | yes | home x1 |  |
| `interrupt-25-regather` | bottom | 46-345 | 1 | yes | home x1 |  |
| `interrupt-25-return` | top | 46-345 | 1 | yes | - |  |
| `interrupt-40-regather` | bottom | 46-345 | 1 | yes | home x1 |  |
| `interrupt--1-regather` | bottom | 46-345 | 1 | yes | home x2 |  |

### The real game start

SC2's own 12 workers from loop 0, nothing sent by us. A check, not a source of rules.

| Recording | Base | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|
| `start-12w-a` | top | 0-499 | 12 | yes | P0 x4, P1 x3, P2 x7, P3 x3, P4 x8, P5 x6, P6 x3, P7 x6, home x41 | opponent alive |
| `start-12w-b` | bottom | 0-499 | 12 | yes | P0 x4, P1 x3, P2 x6, P3 x3, P4 x8, P5 x6, P6 x3, P7 x6, home x41 | opponent alive |
| `start-12w-c` | bottom | 0-499 | 12 | yes | P0 x4, P1 x3, P2 x6, P3 x3, P4 x8, P5 x6, P6 x3, P7 x6, home x41 | opponent alive |
| `start-12w-d` | top | 0-499 | 12 | yes | P0 x4, P1 x3, P2 x7, P3 x3, P4 x8, P5 x6, P6 x3, P7 x6, home x41 | opponent alive |

### N workers sent to one patch on one loop

gate1: P0, one command each. group: one command for all. side: P1 to P7. repeat: five identical launches, to see what SC2 randomises. For who docks, who is sent on and to where.

| Recording | Base | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|
| `gate1-2w-p0` | top | 46-545 | 2 | yes | P0 x5, P3 x3, home x7 | opponent alive |
| `gate1-3w-p0` | top | 46-545 | 3 | yes | P0 x5, P3 x3, P5 x3, home x10 | opponent alive |
| `gate1-4w-p0` | top | 46-545 | 4 | yes | P0 x5, P3 x3, P4 x3, P5 x3, home x13 | opponent alive |
| `gate1-5w-p0` | top | 46-545 | 5 | yes | P0 x5, P3 x3, P4 x3, P5 x3, P7 x3, home x16 | opponent alive |
| `gate1-8w-p0-long` | top | 46-1345 | 8 | yes | P0 x13, P1 x11, P2 x11, P3 x10, P4 x9, P5 x10, P6 x9, P7 x10, home x84 | opponent alive |
| `gate1-8w-p0` | top | 46-545 | 8 | yes | P0 x5, P1 x3, P2 x3, P3 x3, P4 x3, P5 x3, P6 x3, P7 x3, home x27 | opponent alive |
| `gate1-9w-p0` | top | 46-1045 | 9 | yes | P0 x19, P1 x8, P2 x8, P3 x7, P4 x7, P5 x7, P6 x7, P7 x7, home x72 | opponent alive |
| `gate1-12w-p0` | top | 46-1045 | 12 | yes | P0 x19, P1 x8, P2 x8, P3 x14, P4 x14, P5 x14, P6 x7, P7 x7, home x93 | opponent alive |
| `gate1-16w-p0` | top | 46-1545 | 16 | yes | P0 x28, P1 x12, P2 x25, P3 x27, P4 x22, P5 x21, P6 x21, P7 x22, home x183 | opponent alive |
| `group-5w-p0` | top | 46-545 | 5 | yes | P0 x5, P3 x3, P4 x3, P5 x3, P7 x3, home x16 | opponent alive; same positions as `dock-slots-5w-p0` |
| `group-8w-p0` | top | 46-545 | 8 | yes | P0 x5, P1 x3, P2 x3, P3 x3, P4 x3, P5 x3, P6 x3, P7 x3, home x27 | opponent alive |
| `repeat-8w-p0-a` | top | 46-545 | 8 | yes | P0 x5, P1 x3, P2 x3, P3 x3, P4 x3, P5 x3, P6 x3, P7 x3, home x27 | opponent alive |
| `repeat-8w-p0-b` | top | 46-545 | 8 | yes | P0 x5, P1 x3, P2 x3, P3 x3, P4 x3, P5 x3, P6 x3, P7 x3, home x27 | opponent alive; same positions as `repeat-8w-p0-a` |
| `repeat-8w-p0-c` | bottom | 46-545 | 8 | yes | P0 x5, P1 x3, P2 x3, P3 x3, P4 x3, P5 x3, P6 x3, P7 x3, home x27 | opponent alive |
| `repeat-8w-p0-d` | top | 46-545 | 8 | yes | P0 x5, P1 x3, P2 x3, P3 x3, P4 x3, P5 x3, P6 x3, P7 x3, home x27 | opponent alive; same positions as `group-8w-p0` |
| `repeat-8w-p0-e` | bottom | 46-545 | 8 | yes | P0 x5, P1 x3, P2 x3, P3 x3, P4 x3, P5 x3, P6 x3, P7 x3, home x27 | opponent alive |
| `side-3w-p1` | bottom | 46-345 | 3 | yes | P1 x3, P2 x2, P6 x1, home x6 |  |
| `side-3w-p2` | bottom | 46-345 | 3 | yes | P1 x2, P2 x3, P4 x2, home x6 |  |
| `side-3w-p3` | bottom | 46-345 | 3 | yes | P0 x2, P3 x3, P5 x1, home x6 |  |
| `side-3w-p4` | bottom | 46-345 | 3 | yes | P4 x3, P5 x2, P7 x2, home x6 |  |
| `side-3w-p5` | top | 46-345 | 3 | yes | P0 x2, P4 x2, P5 x3, home x6 |  |
| `side-3w-p6` | top | 46-345 | 3 | yes | P1 x2, P2 x2, P6 x4, home x6 |  |
| `side-3w-p7` | top | 46-345 | 3 | yes | P2 x2, P4 x2, P7 x3, home x6 |  |
| `side-5w-p0` | bottom | 46-345 | 5 | yes | P0 x3, P3 x2, P4 x1, P5 x1, P7 x1, home x10 |  |
| `side-5w-p1` | top | 46-345 | 5 | yes | P1 x3, P2 x2, P4 x1, P6 x2, P7 x1, home x10 |  |
| `side-5w-p2` | top | 46-345 | 5 | yes | P1 x2, P2 x3, P4 x1, P6 x2, P7 x2, home x10 |  |
| `side-5w-p3` | bottom | 46-345 | 5 | yes | P0 x2, P2 x1, P3 x4, P4 x1, P5 x1, home x10 |  |
| `side-5w-p4` | bottom | 46-345 | 5 | yes | P2 x2, P3 x1, P4 x3, P5 x2, P7 x2, home x10 |  |
| `side-5w-p5` | bottom | 46-345 | 5 | yes | P0 x2, P2 x2, P3 x1, P4 x2, P5 x3, home x10 |  |
| `side-5w-p6` | bottom | 46-345 | 5 | yes | P1 x2, P2 x2, P4 x1, P6 x4, P7 x1, home x10 |  |
| `side-5w-p7` | bottom | 46-345 | 5 | yes | P2 x2, P4 x2, P5 x1, P6 x1, P7 x3, home x10 |  |
| `side-7w-p0` | bottom | 46-345 | 7 | yes | P0 x3, P2 x1, P3 x2, P4 x1, P5 x1, P6 x1, P7 x1, home x13 |  |
| `side-7w-p1` | bottom | 46-345 | 7 | yes | P1 x3, P2 x2, P3 x1, P4 x1, P5 x1, P6 x2, P7 x1, home x14 |  |
| `side-7w-p2` | bottom | 46-345 | 7 | yes | P1 x2, P2 x3, P3 x1, P4 x2, P5 x1, P6 x2, P7 x2, home x14 |  |
| `side-7w-p3` | bottom | 46-345 | 7 | yes | P0 x2, P2 x1, P3 x4, P4 x1, P5 x1, P6 x1, P7 x1, home x13 |  |
| `side-7w-p4` | bottom | 46-345 | 7 | yes | P0 x2, P2 x2, P3 x1, P4 x3, P5 x2, P6 x1, P7 x2, home x13 |  |
| `side-7w-p5` | bottom | 46-345 | 7 | yes | P0 x2, P2 x2, P3 x1, P4 x2, P5 x3, P6 x1, P7 x1, home x14 |  |
| `side-7w-p6` | top | 46-345 | 7 | yes | P0 x1, P1 x2, P2 x2, P4 x1, P5 x1, P6 x4, P7 x1, home x14 |  |
| `side-7w-p7` | top | 46-345 | 7 | yes | P1 x2, P2 x2, P3 x1, P4 x2, P5 x1, P6 x1, P7 x3, home x14 |  |
| `side-8w-p1` | bottom | 46-545 | 8 | yes | P0 x3, P1 x5, P2 x4, P3 x3, P4 x3, P5 x3, P6 x3, P7 x3, home x27 | opponent alive |
| `side-8w-p2` | top | 46-545 | 8 | yes | P0 x4, P1 x4, P2 x5, P3 x3, P4 x3, P5 x3, P6 x3, P7 x3, home x28 | opponent alive |
| `side-8w-p3` | bottom | 46-545 | 8 | yes | P0 x4, P1 x3, P2 x3, P3 x4, P4 x3, P5 x3, P6 x3, P7 x3, home x27 | opponent alive |
| `side-8w-p4` | top | 46-545 | 8 | yes | P0 x4, P1 x3, P2 x3, P3 x3, P4 x4, P5 x3, P6 x3, P7 x3, home x29 | opponent alive |
| `side-8w-p5` | bottom | 46-545 | 8 | yes | P0 x4, P1 x3, P2 x3, P3 x3, P4 x3, P5 x4, P6 x3, P7 x3, home x28 | opponent alive |
| `side-8w-p6` | top | 46-545 | 8 | yes | P0 x3, P1 x4, P2 x4, P3 x3, P4 x3, P5 x3, P6 x5, P7 x3, home x28 | opponent alive |
| `side-8w-p7` | bottom | 46-545 | 8 | yes | P0 x4, P1 x4, P2 x4, P3 x3, P4 x3, P5 x3, P6 x3, P7 x4, home x28 | opponent alive |

### N created workers, older recorder

As above but without order targets: which patch a worker is heading for is not recorded.

| Recording | Base | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|
| `clean-8w` | top | 2200-3299 | 8 | no | P0 x11, P1 x10, P2 x10, P3 x8, P4 x8, P5 x9, P6 x8, P7 x9, home x75 | opponent alive |
| `clean-24w` | top | 2200-3299 | 24 | no | P0 x19, P1 x16, P2 x19, P3 x25, P4 x23, P5 x23, P6 x29, P7 x22, home x178 | opponent alive |
| `contention-2w1p` | top | 2200-4399 | 2 | no | P0 x21, P3 x17, home x38 | opponent alive |
| `contention-3w1p` | top | 2200-4399 | 3 | no | P0 x21, P3 x17, P5 x18, home x56 | opponent alive |
| `debug-create-2w-far` | top | 344-843 | 2 | no | P2 x4, P7 x4, home x9 | opponent alive |
| `debug-create-2w-mid` | bottom | 344-843 | 2 | no | P2 x4, P6 x4, home x9 | opponent alive |
| `debug-create-2w` | bottom | 344-843 | 2 | no | P0 x5, P3 x4, home x8 | opponent alive |
| `debug-create-3w-far` | top | 344-843 | 3 | no | P2 x4, P4 x4, P7 x4, home x13 | opponent alive |
| `debug-create-3w-mid` | bottom | 344-843 | 3 | no | P1 x4, P2 x4, P6 x4, home x14 | opponent alive |
| `debug-create-3w` | top | 344-843 | 3 | no | P0 x5, P3 x4, P5 x3, home x12 | opponent alive |
| `debug-create-4w-far` | bottom | 344-843 | 4 | no | P2 x4, P4 x4, P5 x4, P7 x4, home x17 | opponent alive |
| `debug-create-4w-mid` | bottom | 344-843 | 4 | no | P1 x4, P2 x4, P4 x3, P6 x4, home x18 | opponent alive |
| `debug-create-4w-p0` | bottom | 344-843 | 4 | no | P0 x5, P3 x4, P4 x3, P5 x4, home x16 | opponent alive |
| `debug-create-4w-p1` | top | 344-843 | 4 | no | P1 x5, P2 x4, P4 x3, P6 x4, home x17 | opponent alive |
| `debug-create-4w-p2` | bottom | 344-843 | 4 | no | P1 x4, P2 x5, P4 x4, P7 x4, home x18 | opponent alive |
| `debug-create-4w-p3` | bottom | 344-843 | 4 | no | P0 x5, P3 x4, P4 x3, P5 x4, home x17 | opponent alive |
| `debug-create-4w-p4` | bottom | 344-843 | 4 | no | P2 x4, P4 x4, P5 x4, P7 x4, home x16 | opponent alive |
| `debug-create-4w-p5` | bottom | 344-843 | 4 | no | P0 x4, P3 x4, P4 x4, P5 x4, home x17 | opponent alive |
| `debug-create-4w-p6` | bottom | 344-843 | 4 | no | P1 x4, P2 x4, P4 x3, P6 x4, home x18 | opponent alive; same positions as `debug-create-4w-mid` |
| `debug-create-4w-p7` | bottom | 344-843 | 4 | no | P2 x4, P4 x4, P5 x4, P7 x4, home x17 | opponent alive; same positions as `debug-create-4w-far` |
| `debug-create-4w` | bottom | 344-843 | 4 | no | P0 x5, P3 x4, P4 x3, P5 x4, home x16 | opponent alive; same positions as `debug-create-4w-p0` |
| `debug-create-5w-far` | bottom | 344-843 | 5 | no | P2 x4, P4 x4, P5 x4, P6 x3, P7 x4, home x21 | opponent alive |
| `debug-create-5w-mid` | top | 344-843 | 5 | no | P1 x5, P2 x4, P4 x3, P6 x4, P7 x4, home x22 | opponent alive |
| `debug-create-5w` | top | 344-843 | 5 | no | P0 x5, P3 x4, P4 x3, P5 x4, P7 x3, home x20 | opponent alive |
| `debug-create-6w-far` | bottom | 344-843 | 6 | no | P2 x4, P3 x3, P4 x4, P5 x4, P6 x3, P7 x4, home x25 | opponent alive |
| `debug-create-6w-mid` | bottom | 344-843 | 6 | no | P1 x5, P2 x4, P4 x3, P5 x4, P6 x4, P7 x4, home x26 | opponent alive |
| `debug-create-6w` | bottom | 344-843 | 6 | no | P0 x5, P2 x4, P3 x4, P4 x3, P5 x4, P7 x3, home x24 | opponent alive |
| `debug-create-7w-far` | bottom | 344-843 | 7 | no | P0 x4, P2 x4, P3 x3, P4 x4, P5 x4, P6 x3, P7 x4, home x30 | opponent alive |
| `debug-create-7w-mid` | bottom | 344-843 | 7 | no | P1 x4, P2 x4, P3 x4, P4 x3, P5 x3, P6 x4, P7 x4, home x30 | opponent alive |
| `debug-create-7w` | bottom | 344-843 | 7 | no | P0 x5, P2 x4, P3 x4, P4 x3, P5 x4, P6 x4, P7 x3, home x27 | opponent alive |
| `debug-create-8w-far` | top | 344-843 | 8 | no | P0 x4, P1 x4, P2 x4, P3 x3, P4 x4, P5 x4, P6 x3, P7 x4, home x35 | opponent alive |
| `debug-create-8w-mid` | top | 344-843 | 8 | no | P0 x4, P1 x4, P2 x4, P3 x4, P4 x3, P5 x3, P6 x4, P7 x4, home x34 | opponent alive |
| `debug-create-8w` | top | 344-843 | 8 | no | P0 x5, P1 x4, P2 x4, P3 x4, P4 x3, P5 x4, P6 x4, P7 x4, home x31 | opponent alive |
| `debug-create-36w` | bottom | 344-843 | 36 | no | P0 x6, P1 x11, P2 x9, P3 x15, P4 x10, P5 x9, P6 x10, P7 x10, home x81 | opponent alive |
| `dock-slots-5w-p0` | top | 46-545 | 5 | no | P0 x5, P3 x4, P4 x4, P5 x4, P7 x4, home x16 | opponent alive |
| `redistrib-path-2w-p0` | top | 46-345 | 2 | no | P0 x3, P3 x2, home x4 |  |
| `reroute-4w1p` | bottom | 45-6710 | 4 | no | P0 x63, P3 x54, P4 x53, P5 x55, home x223 | opponent alive |

### Some patches taken first, then N workers to one patch

The name gives the taken patches, the target and N. No order targets.

| Recording | Base | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|
| `pre-p0p2-to-p1-4w` | bottom | 544-1043 | 6 | no | P0 x5, P1 x5, P2 x4, P4 x3, P5 x3, P6 x4, home x26 | opponent alive |
| `pre-p0to3-to-p4-4w` | bottom | 544-1043 | 8 | no | P0 x5, P1 x5, P2 x4, P3 x3, P4 x4, P5 x4, P6 x3, P7 x4, home x35 | opponent alive |
| `pre-p1x2-to-p0-4w` | top | 544-1043 | 6 | no | P0 x5, P1 x5, P2 x4, P3 x4, P4 x3, P5 x3, home x25 | opponent alive |
| `pre-p1x2-to-p1-2w` | bottom | 544-1043 | 4 | no | P1 x5, P2 x4, P4 x3, P6 x3, home x17 | opponent alive |
| `pre-p2p3-to-p4-4w` | bottom | 544-1043 | 6 | no | P0 x4, P2 x4, P3 x3, P4 x4, P5 x4, P7 x4, home x26 | opponent alive |
| `pre-p3x1-to-p1-2w` | bottom | 544-1043 | 3 | no | P1 x5, P2 x4, P3 x3, home x14 | opponent alive |
| `pre-p4p5-to-p3-4w` | bottom | 544-1043 | 6 | no | P0 x5, P2 x4, P3 x4, P4 x3, P5 x3, P7 x3, home x25 | opponent alive |
| `pre-p5to7-to-p4-4w` | top | 544-1043 | 7 | no | P0 x4, P2 x4, P3 x4, P4 x4, P5 x3, P6 x4, P7 x4, home x29 | opponent alive |

### Two workers: where does the second go

pick-pI-sS-baseN: patch I, start spot S. One leave per launch.

| Recording | Base | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|
| `pick-p0-s0-bot1` | bottom | 46-195 | 2 | yes | P0 x2, home x2 |  |
| `pick-p0-s0-bot2` | bottom | 46-195 | 2 | yes | P0 x2, home x2 | same positions as `pick-p0-s0-bot1` |
| `pick-p0-s0-top1` | top | 46-195 | 2 | yes | P0 x2, home x2 |  |
| `pick-p0-s1-bot1` | bottom | 46-195 | 2 | yes | P0 x2, home x2 |  |
| `pick-p0-s1-top1` | top | 46-195 | 2 | yes | P0 x2, home x1 |  |
| `pick-p0-s2-bot1` | bottom | 46-195 | 2 | yes | P0 x2, home x2 |  |
| `pick-p0-s2-top1` | top | 46-195 | 2 | yes | P0 x2, home x2 |  |
| `pick-p1-s0-bot1` | bottom | 46-195 | 2 | yes | P1 x2, home x2 |  |
| `pick-p1-s0-top1` | top | 46-195 | 2 | yes | P1 x2, home x2 |  |
| `pick-p1-s1-bot1` | bottom | 46-195 | 2 | yes | P1 x2, home x2 |  |
| `pick-p1-s1-top1` | top | 46-195 | 2 | yes | P1 x2, P2 x1, home x2 |  |
| `pick-p1-s2-bot1` | bottom | 46-195 | 2 | yes | P1 x2, home x2 |  |
| `pick-p1-s2-bot2` | bottom | 46-195 | 2 | yes | P1 x2, home x2 | same positions as `pick-p1-s2-bot1` |
| `pick-p1-s2-bot3` | bottom | 46-195 | 2 | yes | P1 x2, home x2 | same positions as `pick-p1-s2-bot1` |
| `pick-p1-s2-top1` | top | 46-195 | 2 | yes | P1 x2, home x2 |  |
| `pick-p2-s0-bot1` | bottom | 46-195 | 2 | yes | P2 x2, home x2 |  |
| `pick-p2-s0-bot2` | bottom | 46-195 | 2 | yes | P2 x2, home x2 |  |
| `pick-p2-s0-top1` | top | 46-195 | 2 | yes | P2 x2, home x2 |  |
| `pick-p2-s1-bot1` | bottom | 46-195 | 2 | yes | P2 x2, home x2 |  |
| `pick-p2-s1-bot2` | bottom | 46-195 | 2 | yes | P2 x2, home x2 | same positions as `pick-p2-s1-bot1` |
| `pick-p2-s1-bot3` | bottom | 46-195 | 2 | yes | P2 x2, home x2 | same positions as `pick-p2-s1-bot1` |
| `pick-p2-s1-bot4` | bottom | 46-195 | 2 | yes | P1 x1, P2 x2, home x2 |  |
| `pick-p2-s2-bot1` | bottom | 46-195 | 2 | yes | P2 x2, home x2 |  |
| `pick-p2-s2-top1` | top | 46-195 | 2 | yes | P2 x2, home x2 |  |
| `pick-p3-s0-bot1` | bottom | 46-195 | 2 | yes | P3 x2, home x2 |  |
| `pick-p3-s0-top1` | top | 46-195 | 2 | yes | P3 x2, home x2 |  |
| `pick-p3-s1-bot1` | bottom | 46-195 | 2 | yes | P3 x1, home x2 |  |
| `pick-p3-s1-bot2` | bottom | 46-195 | 2 | yes | P3 x1, home x2 | same positions as `pick-p3-s1-bot1` |
| `pick-p3-s1-bot3` | bottom | 46-195 | 2 | yes | P3 x1, home x2 | same positions as `pick-p3-s1-bot1` |
| `pick-p3-s1-bot4` | bottom | 46-195 | 2 | yes | P3 x1, home x2 | same positions as `pick-p3-s1-bot1` |
| `pick-p3-s2-bot1` | bottom | 46-195 | 2 | yes | P0 x1, P3 x3, home x2 |  |
| `pick-p3-s2-top1` | top | 46-195 | 2 | yes | P3 x2, home x2 |  |
| `pick-p4-s0-bot1` | bottom | 46-195 | 2 | yes | P4 x2, home x2 |  |
| `pick-p4-s0-bot2` | bottom | 46-195 | 2 | yes | P4 x2, home x2 | same positions as `pick-p4-s0-bot1` |
| `pick-p4-s0-bot3` | bottom | 46-195 | 2 | yes | P4 x2, home x2 | same positions as `pick-p4-s0-bot1` |
| `pick-p4-s0-top1` | top | 46-195 | 2 | yes | P4 x1, home x2 |  |
| `pick-p4-s1-bot1` | bottom | 46-195 | 2 | yes | P4 x2, home x2 |  |
| `pick-p4-s1-bot2` | bottom | 46-195 | 2 | yes | P4 x2, home x2 | same positions as `pick-p4-s1-bot1` |
| `pick-p4-s1-top1` | top | 46-195 | 2 | yes | P4 x1, home x2 |  |
| `pick-p4-s2-top1` | top | 46-195 | 2 | yes | P4 x2, home x2 |  |
| `pick-p4-s2-top2` | top | 46-195 | 2 | yes | P4 x2, home x2 | same positions as `pick-p4-s2-top1` |
| `pick-p4-s2-top3` | top | 46-195 | 2 | yes | P4 x2, home x2 | same positions as `pick-p4-s2-top1` |
| `pick-p4-s2-top4` | top | 46-195 | 2 | yes | P4 x2, home x2 | same positions as `pick-p4-s2-top1` |
| `pick-p5-s0-bot1` | bottom | 46-195 | 2 | yes | P5 x1, home x2 |  |
| `pick-p5-s0-top1` | top | 46-195 | 2 | yes | P5 x1, home x2 |  |
| `pick-p5-s1-bot1` | bottom | 46-195 | 2 | yes | P5 x2, home x2 |  |
| `pick-p5-s1-top1` | top | 46-195 | 2 | yes | P5 x2, home x2 |  |
| `pick-p5-s2-bot1` | bottom | 46-195 | 2 | yes | P5 x2, home x2 |  |
| `pick-p5-s2-top1` | top | 46-195 | 2 | yes | P5 x2, home x2 |  |
| `pick-p5-s2-top2` | top | 46-195 | 2 | yes | P5 x2, home x2 | same positions as `pick-p5-s2-top1` |
| `pick-p6-s0-top1` | top | 46-195 | 2 | yes | P6 x2, home x2 |  |
| `pick-p6-s0-top2` | top | 46-195 | 2 | yes | P6 x2, home x2 | same positions as `pick-p6-s0-top1` |
| `pick-p6-s0-top3` | top | 46-195 | 2 | yes | P6 x2, home x2 | same positions as `pick-p6-s0-top1` |
| `pick-p6-s0-top4` | top | 46-195 | 2 | yes | P6 x2, home x2 | same positions as `pick-p6-s0-top1` |
| `pick-p6-s1-top1` | top | 46-195 | 2 | yes | P6 x2, home x2 |  |
| `pick-p6-s1-top2` | top | 46-195 | 2 | yes | P6 x2, home x2 | same positions as `pick-p6-s1-top1` |
| `pick-p6-s1-top3` | top | 46-195 | 2 | yes | P6 x2, home x2 | same positions as `pick-p6-s1-top1` |
| `pick-p6-s1-top4` | top | 46-195 | 2 | yes | P6 x2, home x2 | same positions as `pick-p6-s1-top1` |
| `pick-p6-s2-bot1` | bottom | 46-195 | 2 | yes | P6 x2, home x2 |  |
| `pick-p6-s2-top1` | top | 46-195 | 2 | yes | P6 x2, home x2 |  |
| `pick-p6-s2-top2` | top | 46-195 | 2 | yes | P6 x2, home x2 | same positions as `pick-p6-s2-top1` |
| `pick-p7-s0-bot1` | bottom | 46-195 | 2 | yes | P7 x1, home x2 |  |
| `pick-p7-s0-top1` | top | 46-195 | 2 | yes | P7 x2, home x2 |  |
| `pick-p7-s1-bot1` | bottom | 46-195 | 2 | yes | P7 x2, home x2 |  |
| `pick-p7-s1-top1` | top | 46-195 | 2 | yes | P7 x2, home x2 |  |
| `pick-p7-s1-top2` | top | 46-195 | 2 | yes | P7 x2, home x2 | same positions as `pick-p7-s1-top1` |
| `pick-p7-s2-bot1` | bottom | 46-195 | 2 | yes | P7 x1, home x2 |  |
| `pick-p7-s2-top1` | top | 46-195 | 2 | yes | P7 x1, home x2 |  |

### Timed arrival at an occupied dock, other patches empty

A test worker arrives with a chosen number of loops left on the harvest. unq: the occupant found the patch idle. chain: it had queued.

| Recording | Base | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|
| `arrive-unq-p0` | bottom | 46-1965 | 2 | yes | P0 x19, home x18 | opponent alive |
| `clean-chain-q10` | bottom | 46-252 | 3 | yes | P0 x4, home x2 |  |
| `clean-chain-q20` | bottom | 46-242 | 3 | yes | P0 x3, home x2 |  |
| `timed-chain-cal` | bottom | 46-526 | 3 | yes | P0 x4, home x6 | opponent alive |
| `timed-chain-r24` | top | 46-314 | 3 | yes | P0 x2, home x3 |  |
| `timed-chain-r25` | bottom | 46-316 | 3 | yes | P0 x2, home x3 |  |
| `timed-chain-r26` | bottom | 46-305 | 3 | yes | P0 x2, home x3 |  |
| `timed-chain-r27` | bottom | 46-313 | 3 | yes | P0 x2, home x3 |  |
| `timed-unq-a` | bottom | 46-3047 | 2 | yes | P0 x16, home x30 | opponent alive |
| `timed-unq-r22` | top | 46-264 | 2 | yes | P0 x2, home x2 |  |
| `timed-unq-r23` | top | 46-264 | 2 | yes | P0 x2, home x2 |  |
| `timed-unq-r24` | top | 46-263 | 2 | yes | P0 x2, home x2 |  |
| `timed-unq-r25` | bottom | 46-254 | 2 | yes | P0 x2, home x2 |  |
| `timed-unq-r26` | top | 46-262 | 2 | yes | P0 x1, home x2 |  |
| `timed-unq-xa` | top | 46-263 | 2 | yes | P0 x1, home x2 |  |
| `timed-unq-xb` | top | 46-261 | 2 | yes | P0 x2, home x2 |  |
| `timed-unq-xc` | top | 46-262 | 2 | yes | P0 x1, home x2 | same positions as `timed-unq-r26` |
| `timed-unq-xd` | top | 46-262 | 2 | yes | P0 x1, home x2 | same positions as `timed-unq-r26` |
| `timed-unq-xe` | bottom | 46-258 | 2 | yes | P0 x2, home x2 |  |
| `timed-unq-xf` | top | 46-263 | 2 | yes | P0 x2, home x2 |  |

### Timed arrival, other patches taken

As before with a worker on 6 or 7 other patches. q/r: loops left at arrival. ctl and w1: one more worker still walking to the patch.

| Recording | Base | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|
| `ctl-unq-w1-a` | bottom | 46-207 | 3 | yes | P0 x3, home x2 |  |
| `ctl-unq-w1-b` | bottom | 46-201 | 3 | yes | P0 x3, home x1 |  |
| `ctl-unq-w1-c` | top | 46-198 | 3 | yes | P0 x3, home x1 |  |
| `ctl-unq-w1-d` | top | 46-193 | 3 | yes | P0 x2, home x1 |  |
| `fill6-chain-q12` | top | 46-243 | 9 | yes | P0 x4, P1 x2, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, home x8 |  |
| `fill6-chain-q20` | top | 46-242 | 9 | yes | P0 x3, P1 x2, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, home x8 |  |
| `fill-chain-a` | top | 46-232 | 10 | yes | P0 x3, P1 x2, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x9 |  |
| `fill-chain-b` | top | 46-239 | 10 | yes | P0 x3, P1 x2, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x9 |  |
| `fill-chain-c` | top | 46-226 | 10 | yes | P0 x3, P1 x2, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x9 |  |
| `fill-chain-d` | bottom | 46-225 | 10 | yes | P0 x3, P1 x2, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x9 |  |
| `fill-chain-e` | top | 46-225 | 10 | yes | P0 x3, P1 x2, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x9 |  |
| `fill-chain-q23` | top | 46-233 | 10 | yes | P0 x3, P1 x2, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x9 |  |
| `fill-chain-q24` | bottom | 46-234 | 10 | yes | P0 x3, P1 x2, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x9 |  |
| `fill-chain-q24b` | bottom | 46-231 | 10 | yes | P0 x3, P1 x2, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x9 |  |
| `fill-chain-q25` | top | 46-230 | 10 | yes | P0 x3, P1 x2, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x9 |  |
| `fill-chain-q25b` | bottom | 46-242 | 10 | yes | P0 x2, P1 x2, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x9 |  |
| `fill-chain-q26` | bottom | 46-223 | 10 | yes | P0 x3, P1 x2, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x9 |  |
| `fill-chain-w1-a` | top | 46-241 | 11 | yes | P0 x4, P1 x2, P2 x2, P3 x1, P4 x2, P5 x2, P6 x2, P7 x2, home x9 |  |
| `fill-unq-q24` | bottom | 46-192 | 9 | yes | P0 x2, P1 x2, P2 x2, P3 x1, P4 x1, P5 x1, P6 x1, P7 x1, home x8 |  |
| `fill-unq-q25` | top | 46-185 | 9 | yes | P0 x1, P1 x1, P2 x2, P3 x1, P4 x1, P5 x1, P6 x1, P7 x1, home x8 |  |
| `fill-unq-q26` | top | 46-190 | 9 | yes | P0 x1, P1 x2, P2 x1, P3 x1, P4 x1, P5 x1, P6 x1, P7 x1, home x8 |  |
| `fill-unq-w1-a` | top | 46-205 | 10 | yes | P0 x3, P1 x2, P2 x2, P3 x1, P4 x2, P5 x1, P6 x2, P7 x2, home x8 |  |
| `fill-unq-w1-b` | bottom | 46-184 | 10 | yes | P0 x2, P1 x2, P2 x2, P3 x1, P4 x1, P5 x1, P6 x1, P7 x1, home x8 |  |
| `fill-unq-w1-c` | top | 46-196 | 10 | yes | P0 x3, P1 x2, P2 x2, P3 x1, P4 x1, P5 x1, P6 x1, P7 x1, home x8 |  |
| `fill-unq-w1-d` | bottom | 46-185 | 10 | yes | P0 x2, P1 x2, P2 x1, P3 x1, P4 x1, P5 x1, P6 x1, P7 x1, home x8 |  |
| `fill-unq-w1-e` | bottom | 46-172 | 10 | yes | P0 x2, P1 x1, P2 x1, P3 x1, P4 x1, P5 x1, P6 x1, P7 x1, home x7 |  |
| `fill-unq-w2-a` | bottom | 46-190 | 11 | yes | P0 x3, P1 x2, P2 x2, P3 x1, P4 x1, P5 x1, P6 x1, P7 x1, home x8 |  |
| `fill-unq-w2-b` | bottom | 46-180 | 11 | yes | P0 x2, P1 x2, P2 x1, P3 x1, P4 x1, P5 x1, P6 x1, P7 x1, home x8 |  |
| `fill-unq-w2-c` | top | 46-176 | 11 | yes | P0 x2, P1 x1, P2 x1, P3 x1, P4 x1, P5 x1, P6 x1, P7 x1, home x8 |  |
| `fill-unq-w2-d` | top | 46-172 | 11 | yes | P0 x2, P1 x1, P2 x1, P3 x1, P4 x1, P5 x1, P6 x1, P7 x1, home x6 |  |

### The stay-or-leave limit at 24, 25 and 26 loops

Single launches at the limit. fix and p3chain: same start tile for every role on every launch. aband: a patch mined and then left. four: four workers. cal-p3: walk times only.

| Recording | Base | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|
| `aband-chain-q12` | top | 46-398 | 10 | yes | P0 x4, P1 x4, P2 x3, P3 x3, P4 x3, P5 x3, P6 x3, P7 x1, home x18 |  |
| `aband-chain-q20` | bottom | 46-392 | 10 | yes | P0 x3, P1 x3, P2 x3, P3 x3, P4 x3, P5 x3, P6 x3, P7 x1, home x18 |  |
| `aband-chain-q20b` | bottom | 46-386 | 10 | yes | P0 x2, P1 x3, P2 x3, P3 x3, P4 x3, P5 x3, P6 x2, P7 x1, home x18 |  |
| `cal-p3-a` | bottom | 46-196 | 11 | yes | P3 x3, home x2 |  |
| `cal-p3-b` | bottom | 46-199 | 11 | yes | P3 x3, home x1 |  |
| `cal-p3-c` | top | 46-199 | 11 | yes | P3 x3, home x2 |  |
| `fix-p0-q25-a` | top | 46-276 | 11 | yes | P0 x4, P1 x2, P2 x2, P3 x1, P4 x2, P5 x2, P6 x2, P7 x2, home x12 |  |
| `fix-p0-q25-b` | top | 46-276 | 11 | yes | P0 x3, P1 x2, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x12 |  |
| `fix-p0-q25-c` | bottom | 46-270 | 11 | yes | P0 x4, P1 x2, P2 x2, P3 x1, P4 x2, P5 x2, P6 x2, P7 x2, home x12 |  |
| `fix-p0-q25-d` | bottom | 46-270 | 11 | yes | P0 x4, P1 x2, P2 x2, P3 x1, P4 x2, P5 x2, P6 x2, P7 x2, home x12 |  |
| `fix-p3-q24-a` | top | 46-282 | 11 | yes | P0 x2, P1 x2, P2 x2, P3 x6, P4 x2, P5 x2, P6 x2, P7 x2, home x13 |  |
| `fix-p3-q24-b` | top | 46-282 | 11 | yes | P0 x2, P1 x2, P2 x2, P3 x6, P4 x2, P5 x2, P6 x2, P7 x2, home x13 | same positions as `fix-p3-q24-a` |
| `fix-p3-q24-c` | top | 46-282 | 11 | yes | P0 x2, P1 x2, P2 x2, P3 x6, P4 x2, P5 x2, P6 x2, P7 x2, home x13 | same positions as `fix-p3-q24-a` |
| `fix-p3-q24-d` | top | 46-282 | 11 | yes | P0 x2, P1 x2, P2 x2, P3 x6, P4 x2, P5 x2, P6 x2, P7 x2, home x13 | same positions as `fix-p3-q24-a` |
| `fix-p3-q25-a` | bottom | 46-275 | 11 | yes | P0 x2, P1 x2, P2 x2, P3 x5, P4 x2, P5 x2, P6 x2, P7 x2, home x13 |  |
| `fix-p3-q25-b` | top | 46-281 | 11 | yes | P0 x2, P1 x2, P2 x2, P3 x6, P4 x2, P5 x2, P6 x2, P7 x2, home x13 |  |
| `fix-p3-q25-c` | bottom | 46-275 | 11 | yes | P0 x2, P1 x2, P2 x2, P3 x5, P4 x2, P5 x2, P6 x2, P7 x2, home x13 |  |
| `fix-p3-q25-d` | top | 46-281 | 11 | yes | P0 x2, P1 x2, P2 x2, P3 x6, P4 x2, P5 x2, P6 x2, P7 x2, home x13 | same positions as `fix-p3-q25-b` |
| `fix-p3-q25-e` | bottom | 46-275 | 11 | yes | P0 x2, P1 x2, P2 x2, P3 x5, P4 x2, P5 x2, P6 x2, P7 x2, home x13 | same positions as `fix-p3-q25-a` |
| `fix-p3-q25-f` | top | 46-281 | 11 | yes | P0 x2, P1 x2, P2 x2, P3 x5, P4 x2, P5 x2, P6 x2, P7 x2, home x13 |  |
| `fix-p3-q25-g` | top | 46-281 | 11 | yes | P0 x2, P1 x2, P2 x2, P3 x6, P4 x2, P5 x2, P6 x2, P7 x2, home x13 | same positions as `fix-p3-q25-b` |
| `fix-p3-q25-h` | top | 46-281 | 11 | yes | P0 x2, P1 x2, P2 x2, P3 x5, P4 x2, P5 x2, P6 x2, P7 x2, home x13 | same positions as `fix-p3-q25-f` |
| `fix-p3-q25-i` | bottom | 46-275 | 11 | yes | P0 x2, P1 x2, P2 x2, P3 x5, P4 x2, P5 x2, P6 x2, P7 x2, home x13 | same positions as `fix-p3-q25-c` |
| `fix-p3-q25-j` | top | 46-281 | 11 | yes | P0 x2, P1 x2, P2 x2, P3 x5, P4 x2, P5 x2, P6 x2, P7 x2, home x13 | same positions as `fix-p3-q25-f` |
| `fix-p3-q26-a` | bottom | 46-274 | 11 | yes | P0 x2, P1 x2, P2 x2, P3 x5, P4 x2, P5 x2, P6 x2, P7 x2, home x13 |  |
| `fix-p3-q26-b` | top | 46-280 | 11 | yes | P0 x2, P1 x2, P2 x2, P3 x5, P4 x2, P5 x2, P6 x2, P7 x2, home x13 |  |
| `fix-p3-q26-c` | bottom | 46-274 | 11 | yes | P0 x2, P1 x2, P2 x2, P3 x5, P4 x2, P5 x2, P6 x2, P7 x2, home x13 | same positions as `fix-p3-q26-a` |
| `fix-p3-q26-d` | bottom | 46-274 | 11 | yes | P0 x2, P1 x2, P2 x2, P3 x5, P4 x2, P5 x2, P6 x2, P7 x2, home x13 | same positions as `fix-p3-q26-a` |
| `fixunq-p3-q25-a` | top | 46-189 | 9 | yes | P0 x2, P1 x2, P2 x2, P3 x2, P4 x1, P5 x1, P6 x1, P7 x1, home x8 |  |
| `fixunq-p3-q25-b` | bottom | 46-183 | 9 | yes | P0 x1, P1 x1, P2 x2, P3 x1, P4 x1, P5 x1, P6 x1, P7 x1, home x8 |  |
| `fixunq-p3-q25-c` | bottom | 46-183 | 9 | yes | P0 x1, P1 x1, P2 x2, P3 x1, P4 x1, P5 x1, P6 x1, P7 x1, home x8 | same positions as `fixunq-p3-q25-b` |
| `fixunq-p3-q25-d` | bottom | 46-183 | 9 | yes | P0 x1, P1 x1, P2 x2, P3 x1, P4 x1, P5 x1, P6 x1, P7 x1, home x8 | same positions as `fixunq-p3-q25-b` |
| `fixunq-p3-q25-e` | top | 46-189 | 9 | yes | P0 x2, P1 x2, P2 x2, P3 x2, P4 x1, P5 x1, P6 x1, P7 x1, home x8 | same positions as `fixunq-p3-q25-a` |
| `four-p3-q20` | top | 46-296 | 11 | yes | P0 x3, P1 x2, P2 x2, P3 x5, P4 x2, P5 x2, P6 x2, P7 x2, home x15 |  |
| `four-p3-q21` | top | 46-287 | 11 | yes | P0 x2, P1 x2, P2 x2, P3 x6, P4 x2, P5 x2, P6 x2, P7 x2, home x14 |  |
| `four-p3-q22` | bottom | 46-275 | 11 | yes | P0 x2, P1 x2, P2 x2, P3 x5, P4 x2, P5 x2, P6 x2, P7 x2, home x13 |  |
| `p3chain-q25-a` | bottom | 46-240 | 10 | yes | P0 x2, P1 x2, P2 x2, P3 x4, P4 x2, P5 x2, P6 x2, P7 x2, home x9 |  |
| `p3chain-q25-b` | bottom | 46-245 | 10 | yes | P0 x2, P1 x2, P2 x2, P3 x4, P4 x2, P5 x2, P6 x2, P7 x2, home x9 |  |
| `p3chain-q25-c` | bottom | 46-240 | 10 | yes | P0 x2, P1 x2, P2 x2, P3 x4, P4 x2, P5 x2, P6 x2, P7 x2, home x9 |  |
| `p3chain-q25-d` | bottom | 46-233 | 10 | yes | P0 x2, P1 x2, P2 x2, P3 x4, P4 x2, P5 x2, P6 x2, P7 x2, home x9 |  |
| `p3chain-q25-e` | top | 46-240 | 10 | yes | P0 x2, P1 x2, P2 x2, P3 x3, P4 x2, P5 x2, P6 x2, P7 x2, home x9 |  |
| `p3rot-q25-a` | bottom | 46-279 | 11 | yes | P0 x2, P1 x2, P2 x2, P3 x5, P4 x2, P5 x2, P6 x2, P7 x2, home x13 |  |
| `p3rot-q25-b` | bottom | 46-281 | 11 | yes | P0 x2, P1 x2, P2 x2, P3 x5, P4 x2, P5 x2, P6 x2, P7 x2, home x15 |  |
| `p3rot-q25-c` | top | 46-283 | 11 | yes | P0 x2, P1 x2, P2 x2, P3 x6, P4 x2, P5 x2, P6 x2, P7 x2, home x13 |  |
| `p3rot-q25-d` | top | 46-279 | 11 | yes | P0 x2, P1 x2, P2 x2, P3 x5, P4 x2, P5 x2, P6 x2, P7 x2, home x13 |  |
| `p3rot-q25-e` | bottom | 46-291 | 11 | yes | P0 x2, P1 x3, P2 x2, P3 x6, P4 x2, P5 x2, P6 x2, P7 x2, home x16 |  |
| `p3rot-q25-f` | bottom | 46-291 | 11 | yes | P0 x3, P1 x2, P2 x2, P3 x6, P4 x2, P5 x2, P6 x2, P7 x2, home x16 |  |
| `p3rot-q25-g` | bottom | 46-291 | 11 | yes | P0 x2, P1 x2, P2 x2, P3 x5, P4 x2, P5 x2, P6 x2, P7 x2, home x16 |  |
| `p3rot-q25-h` | top | 46-275 | 11 | yes | P0 x2, P1 x2, P2 x2, P3 x5, P4 x2, P5 x2, P6 x2, P7 x2, home x12 |  |
| `p3rot-q25-i` | top | 46-286 | 11 | yes | P0 x2, P1 x2, P2 x2, P3 x5, P4 x2, P5 x2, P6 x2, P7 x2, home x13 |  |
| `p3rot-q25-j` | bottom | 46-286 | 11 | yes | P0 x2, P1 x2, P2 x2, P3 x5, P4 x2, P5 x2, P6 x2, P7 x2, home x14 |  |
| `rot-p0-q24` | bottom | 46-277 | 11 | yes | P0 x4, P1 x2, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x12 |  |
| `rot-p0-q25` | top | 46-270 | 11 | yes | P0 x4, P1 x2, P2 x2, P3 x1, P4 x2, P5 x2, P6 x2, P7 x2, home x12 |  |
| `rot-p0-q25b` | top | 46-283 | 11 | yes | P0 x3, P1 x2, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x12 |  |
| `rot-p0-q25c` | bottom | 46-288 | 11 | yes | P0 x3, P1 x2, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x15 |  |
| `rot-p0-q26` | bottom | 46-273 | 11 | yes | P0 x3, P1 x2, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x12 |  |
| `rot-p0-q26b` | top | 46-275 | 11 | yes | P0 x3, P1 x2, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x11 |  |
| `rot-p0-q26c` | bottom | 46-271 | 11 | yes | P0 x3, P1 x2, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x12 |  |
| `wait-p0-w80-124` | top | 46-283 | 11 | yes | P0 x3, P1 x2, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x12 |  |
| `wait-p0-w84-2644` | top | 46-270 | 11 | yes | P0 x4, P1 x2, P2 x2, P3 x1, P4 x2, P5 x2, P6 x2, P7 x2, home x12 |  |
| `wait-p0-w84-24686` | top | 46-272 | 11 | yes | P0 x4, P1 x2, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x12 |  |
| `wait-p0-w86-8955` | top | 46-274 | 11 | yes | P0 x4, P1 x2, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x12 |  |
| `wait-p0-w88-18874` | bottom | 46-274 | 11 | yes | P0 x4, P1 x2, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x12 |  |
| `wait-p0-w90-11295` | top | 46-270 | 11 | yes | P0 x3, P1 x2, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x12 |  |
| `x25-a` | top | 46-277 | 11 | yes | P0 x3, P1 x2, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x12 |  |
| `x25-b` | top | 46-283 | 11 | yes | P0 x4, P1 x2, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x12 |  |
| `x25-c` | bottom | 46-276 | 11 | yes | P0 x4, P1 x2, P2 x2, P3 x1, P4 x2, P5 x2, P6 x2, P7 x2, home x12 |  |
| `x25-d` | bottom | 46-288 | 11 | yes | P0 x4, P1 x3, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x15 |  |

### Which patch is picked, many arrivals per launch

A new test worker per arrival, removed after it. Names give the origin patch and base. The rows cover only the time around each arrival. pathdist: SC2's own path distances.

| Recording | Base | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|
| `pathdist-top` | - | - | - | - | - | no worker rows |
| `sweep-c0-bot` | bottom | 294-10682 | 2 (92) | yes | - | opponent alive; 89 breaks in the loops |
| `sweep-c0-top` | top | 294-10671 | 2 (92) | yes | - | opponent alive; 89 breaks in the loops |
| `sweep-c1-bot` | bottom | 319-11465 | 2 (93) | yes | - | opponent alive; 89 breaks in the loops |
| `sweep-c1-top` | top | 319-11413 | 2 (93) | yes | - | opponent alive; 89 breaks in the loops |
| `sweep-c2-bot` | bottom | 318-11131 | 2 (94) | yes | - | opponent alive; 89 breaks in the loops |
| `sweep-c2-top` | top | 318-11122 | 2 (94) | yes | - | opponent alive; 89 breaks in the loops |
| `sweep-c3-bot` | bottom | 288-9983 | 2 (92) | yes | - | opponent alive; 89 breaks in the loops |
| `sweep-c3-top` | top | 288-9982 | 2 (92) | yes | - | opponent alive; 89 breaks in the loops |
| `sweep-c4-bot` | bottom | 284-6288 | 2 (59) | yes | - | opponent alive; 57 breaks in the loops |
| `sweep-c4-top` | top | 284-6286 | 2 (59) | yes | - | opponent alive; 57 breaks in the loops |
| `sweep-map-p3-p4-top` | top | 439-21811 | 2 (90) | yes | - | opponent alive; 88 breaks in the loops |
| `sweep-mix2-p3-p4-top` | top | 441-18656 | 2 (77) | yes | - | opponent alive; 75 breaks in the loops |
| `sweep-mix-p3-p4-top` | top | 441-18656 | 2 (77) | yes | - | opponent alive; 75 breaks in the loops |
| `sweep-pilot` | bottom | 294-1838 | 2 (16) | yes | - | opponent alive; 14 breaks in the loops |
| `sweep-pylon-near-p3-p4-top` | top | 440-19142 | 2 (79) | yes | - | opponent alive; 77 breaks in the loops |
| `sweep-pylon-p3-p4-top` | top | 440-19142 | 2 (79) | yes | - | opponent alive; 77 breaks in the loops |
| `sweep-rank-ghost-p3-top` | top | 317-18170 | 2 (71) | yes | - | opponent alive; 71 breaks in the loops |
| `sweep-rank-p0-bot` | bottom | 281-7545 | 8 (281) | yes | - | opponent alive; 69 breaks in the loops |
| `sweep-rank-p0-top` | top | 281-7544 | 8 (281) | yes | - | opponent alive; 69 breaks in the loops |
| `sweep-rank-p1-bot` | bottom | 286-7822 | 8 (281) | yes | - | opponent alive; 69 breaks in the loops |
| `sweep-rank-p1-top` | top | 286-7822 | 8 (281) | yes | - | opponent alive; 69 breaks in the loops |
| `sweep-rank-p2-bot` | bottom | 292-7831 | 8 (281) | yes | - | opponent alive; 69 breaks in the loops |
| `sweep-rank-p2-top` | top | 292-7831 | 8 (281) | yes | - | opponent alive; 69 breaks in the loops |
| `sweep-rank-p3-bot` | bottom | 317-8833 | 8 (281) | yes | - | opponent alive; 71 breaks in the loops |
| `sweep-rank-p3-top` | top | 317-8708 | 8 (281) | yes | - | opponent alive; 71 breaks in the loops |
| `sweep-rank-p4-bot` | bottom | 317-8961 | 8 (281) | yes | - | opponent alive; 69 breaks in the loops |
| `sweep-rank-p4-top` | top | 317-8937 | 8 (281) | yes | - | opponent alive; 69 breaks in the loops |
| `sweep-rank-p5-bot` | bottom | 313-8681 | 8 (281) | yes | - | opponent alive; 70 breaks in the loops |
| `sweep-rank-p5-top` | top | 313-8547 | 8 (281) | yes | - | opponent alive; 70 breaks in the loops |
| `sweep-rank-p6-bot` | bottom | 318-8919 | 8 (281) | yes | - | opponent alive; 76 breaks in the loops |
| `sweep-rank-p6-top` | top | 320-8908 | 8 (281) | yes | - | opponent alive; 76 breaks in the loops |
| `sweep-rank-p7-bot` | bottom | 309-8540 | 8 (281) | yes | - | opponent alive; 69 breaks in the loops |
| `sweep-rank-p7-top` | top | 311-8560 | 8 (281) | yes | - | opponent alive; 69 breaks in the loops |

### Full mineral lines

Production or a full line. For checks of the finished emulator only. Like-for-like and sustained have order targets, the others do not.

| Recording | Base | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|
| `first-delivery-timing` | - | - | - | - | - | no worker rows |
| `like-for-like-16w` | bottom | 1085-2844 | 19 | yes | P0 x31, P1 x30, P2 x21, P3 x21, P4 x37, P5 x22, P6 x21, P7 x24, home x242 | **name says 16 workers** |
| `like-for-like-16w-run2` | top | 1085-2844 | 19 | yes | P0 x27, P1 x28, P2 x24, P3 x27, P4 x38, P5 x26, P6 x24, P7 x25, home x242 | **name says 16 workers** |
| `like-for-like-16w-run3` | bottom | 46-1145 | 16 | yes | P0 x20, P1 x8, P2 x17, P3 x20, P4 x15, P5 x16, P6 x15, P7 x16, home x131 | opponent alive |
| `like-for-like-16w-run4` | top | 46-1145 | 16 | yes | P0 x20, P1 x8, P2 x17, P3 x18, P4 x15, P5 x14, P6 x14, P7 x16, home x131 | opponent alive |
| `like-for-like-24w` | bottom | 3253-5012 | 30 | yes | P0 x23, P1 x24, P2 x22, P3 x30, P4 x24, P5 x20, P6 x31, P7 x25, home x295 | **name says 24 workers** |
| `like-for-like-24w-run2` | top | 3253-5012 | 27 | yes | P0 x23, P1 x16, P2 x21, P3 x34, P4 x24, P5 x26, P6 x28, P7 x30, home x296 | **name says 24 workers** |
| `like-for-like-24w-run3` | bottom | 46-1145 | 24 | yes | P0 x16, P1 x8, P2 x4, P3 x20, P4 x18, P5 x19, P6 x19, P7 x20, home x164 | opponent alive |
| `like-for-like-24w-run4` | bottom | 46-1145 | 24 | yes | P0 x13, P1 x7, P2 x11, P3 x20, P4 x20, P5 x19, P6 x20, P7 x19, home x166 | opponent alive |
| `like-for-like-24w-run5` | bottom | 46-1145 | 24 | yes | P0 x14, P1 x12, P2 x9, P3 x20, P4 x18, P5 x19, P6 x19, P7 x20, home x166 | opponent alive |
| `like-for-like-24w-run6` | top | 46-1145 | 24 | yes | P0 x18, P1 x12, P2 x12, P3 x21, P4 x19, P5 x21, P6 x18, P7 x20, home x165 | opponent alive |
| `like-for-like-36w` | bottom | 6505-8264 | 39 | yes | P0 x31, P1 x35, P2 x32, P3 x30, P4 x14, P5 x25, P6 x31, P7 x10, home x300 | **name says 36 workers** |
| `like-for-like-36w-run2` | top | 6505-8264 | 39 | yes | P0 x27, P1 x29, P2 x33, P3 x31, P4 x29, P5 x21, P6 x27, P7 x32, home x300 | **name says 36 workers** |
| `like-for-like-36w-run3` | bottom | 46-1145 | 36 | yes | P0 x20, P1 x19, P2 x16, P3 x18, P4 x5, P5 x9, P6 x15, P7 x8, home x170 | opponent alive |
| `like-for-like-36w-run4` | top | 46-1145 | 36 | yes | P0 x16, P1 x16, P2 x12, P3 x20, P4 x10, P5 x13, P6 x12, P7 x14, home x170 | opponent alive |
| `mineral-4w` | bottom | 2201-3300 | 4 | no | P2 x10, P4 x9, P5 x9, P7 x9, home x37 | opponent alive |
| `mineral-7w` | bottom | 2201-3300 | 7 | no | P0 x10, P2 x10, P3 x9, P4 x9, P5 x8, P6 x8, P7 x9, home x64 | opponent alive |
| `mineral-8w` | bottom | 2201-3300 | 8 | no | P0 x10, P1 x11, P2 x10, P3 x9, P4 x9, P5 x8, P6 x8, P7 x9, home x71 | opponent alive |
| `mineral-12w` | top | 2201-3300 | 12 | no | P0 x10, P1 x11, P2 x20, P3 x9, P4 x17, P5 x18, P6 x8, P7 x18, home x112 | opponent alive |
| `mineral-16w` | top | 3301-4400 | 23 | no | P0 x17, P1 x21, P2 x20, P3 x29, P4 x24, P5 x22, P6 x23, P7 x23, home x178 | **name says 16 workers**; opponent alive |
| `mineral-24w` | bottom | 4401-5060 | 30 | no | P0 x14, P1 x14, P2 x14, P3 x13, P4 x10, P5 x16, P6 x13, P7 x12, home x110 | **name says 24 workers**; opponent alive |
| `mineral-36w` | bottom | 6505-6710 | 36 | no | P0 x1, P1 x3, P2 x4, P3 x5, P4 x4, P5 x3, P6 x6, P7 x4, home x29 | opponent alive |
| `order-trace-16w-dockface` | top | 1085-2624 | 21 | yes | P0 x23, P1 x24, P2 x26, P3 x17, P4 x32, P5 x19, P6 x21, P7 x22, home x213 | **name says 16 workers** |
| `production-ramp-36w` | bottom | 22-6601 | 36 | no | P0 x120, P1 x120, P2 x121, P3 x126, P4 x137, P5 x122, P6 x125, P7 x129, home x1003 | opponent alive |
| `rebalance-kill1of4` | bottom | 70-6710 | 4 | no | P2 x60, P4 x53, P7 x55, home x170 | opponent alive |
| `sustained-order-16w` | bottom | 3301-4400 | 23 | yes | P0 x13, P1 x15, P2 x9, P3 x23, P4 x23, P5 x22, P6 x23, P7 x22, home x176 | **name says 16 workers** |

### Not SC2 worker recordings

em-traces is output of the emulator. patch-geometry lists patch positions.

| Recording | Base | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|
| `em-traces-24w-torchesaie` | - | - | - | - | - | no worker rows |
| `patch-geometry-torchesaie` | - | - | - | - | - | no worker rows |
