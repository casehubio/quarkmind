# SC2 recordings index

Per-loop recordings in `quarkmind-sc2/src/test/resources/profiler/` and its folder `noenemy/`. **Generated: do not edit.** Regenerate after adding a recording:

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

Which workers to send in a new recording, and when: `sc2-worker-ladder.md`, "How to work".

`index-recordings.py --walks` lists single walks with file, worker tag, loops, start and end, ready to compare with the emulator. Filters: `--alone`, `--max-workers N`, `--to P4` or `--to home`, `--from x,y`, `--base top`, `--file TEXT`.

## Complete walks on record

Recordings without an enemy only. Every loop recorded, one destination throughout. In brackets: different start points, both bases taken together. The columns are the most workers on the map during the walk.

| To | 1 | 2 | 3 to 5 | 6 to 12 | 13 or more |
|---|---|---|---|---|---|
| P0 | 61 (54) | 173 (81) | 422 (77) | 1139 (216) | 835 (492) |
| P1 | 62 (51) | 14 (14) | 118 (58) | 833 (210) | 732 (448) |
| P2 | 66 (58) | 33 (32) | 201 (95) | 916 (231) | 714 (467) |
| P3 | 62 (48) | 65 (47) | 253 (103) | 898 (194) | 895 (345) |
| P4 | 91 (71) | 63 (61) | 426 (132) | 863 (227) | 816 (292) |
| P5 | 56 (44) | 10 (10) | 416 (78) | 841 (195) | 802 (395) |
| P6 | 56 (50) | 28 (23) | 111 (40) | 765 (170) | 822 (330) |
| P7 | 54 (48) | 23 (20) | 275 (131) | 792 (217) | 815 (420) |
| home | 456 (373) | 294 (189) | 2164 (726) | 6095 (1615) | 8043 (4392) |

Patches, top base: P0 (125, 165.5), P1 (131, 159.5), P2 (131, 161.5), P3 (126, 166.5), P4 (130, 164.5), P5 (129, 165.5), P6 (132, 160.5), P7 (131, 163.5). Nexus (124.5, 159.5). Bottom base: y becomes 208 - y.

## Recordings

Workers: the most on the map on one loop; in brackets the number of different ones when that is more. Walks: complete ones, by destination. Orders: SC2's own target patch is recorded. "Same positions": another launch in which every worker was at the same place on every loop; its walks are counted once in the table above. Do not count it as more evidence. A name that ends in top or bot stands for all launches of that set-up on that base (`-a-run1.json`, `-b-run1.json` and so on); its loops and walks are those of all of them. "Part at loop N": the first loop on which two of the launches differ, whoever is where. "Equal": they never do.

Without orders the patch is worked out from the loop on which the worker stops. Tried on the recordings that do have orders: right 17842, wrong 0, uncertain 67. Uncertain walks are left out.

`worker-legs-p0-p7.txt` holds the lone walks of `one-worker-p0..p7` as steps per loop, for `RecordedLegReplayTest`; `derived-files.py` writes and checks it.

### One worker, one patch

One created probe, sent once to one patch, then left alone for whole mining cycles. p0..p7 cover every patch. The base for walking, rounding, braking, aim, stopping and deposit. `far` goes to P7, `mid` to P6. lone: from a chosen start tile.

| Recording | Base | Launches | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|---|
| `lone-s30-p4-bot` | bottom | 2 | 46-195 | 1 | yes | P4 x2, home x2 | equal |
| `lone-s30-p4-top` | top | 2 | 46-195 | 1 | yes | P4 x2, home x2 | equal |
| `one-worker-p0-bot` | bottom | 2 | 46-845 | 1 | yes | P0 x16, home x14 | equal |
| `one-worker-p0-top` | top | 2 | 46-845 | 1 | yes | P0 x16, home x14 | equal |
| `one-worker-p1-bot` | bottom | 2 | 46-845 | 1 | yes | P1 x16, home x14 | equal |
| `one-worker-p1-top` | top | 2 | 46-845 | 1 | yes | P1 x16, home x14 | equal |
| `one-worker-p2-bot` | bottom | 2 | 46-845 | 1 | yes | P2 x16, home x14 | equal |
| `one-worker-p2-top` | top | 2 | 46-845 | 1 | yes | P2 x16, home x14 | equal |
| `one-worker-p3-bot` | bottom | 2 | 46-845 | 1 | yes | P3 x14, home x12 | equal |
| `one-worker-p3-top` | top | 2 | 46-845 | 1 | yes | P3 x14, home x12 | equal |
| `one-worker-p4-bot` | bottom | 2 | 46-845 | 1 | yes | P4 x14, home x12 | equal |
| `one-worker-p4-top` | top | 2 | 46-845 | 1 | yes | P4 x14, home x12 | equal |
| `one-worker-p5-bot` | bottom | 2 | 46-845 | 1 | yes | P5 x14, home x12 | equal |
| `one-worker-p5-top` | top | 2 | 46-845 | 1 | yes | P5 x14, home x12 | equal |
| `one-worker-p6-bot` | bottom | 2 | 46-845 | 1 | yes | P6 x14, home x12 | equal |
| `one-worker-p6-top` | top | 2 | 46-845 | 1 | yes | P6 x14, home x12 | equal |
| `one-worker-p7-bot` | bottom | 2 | 46-845 | 1 | yes | P7 x14, home x12 | equal |
| `one-worker-p7-top` | top | 2 | 46-845 | 1 | yes | P7 x14, home x12 | equal |

### One worker, from patch to patch

p2p-KIND-pA-pB-base, one launch each (`PatchToPatchWalkProfilerTest`, #916). rest: created where a lone worker docks at patch A and sent to B. sent: walks from the nexus to A and is ordered to B on the loop it arrives at the dock; its order changes on the way, so that walk is not counted here as a complete one. It keeps its speed then, while a worker SC2 itself sends on at a dock starts again from rest.

| Recording | Base | Launches | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|---|
| `p2p-rest-p0-p1-bot` | bottom | 1 | 46-295 | 1 | yes | P1 x2, home x2 |  |
| `p2p-rest-p0-p1-top` | top | 1 | 46-295 | 1 | yes | P1 x2, home x2 |  |
| `p2p-rest-p0-p2-bot` | bottom | 1 | 46-295 | 1 | yes | P2 x2, home x2 |  |
| `p2p-rest-p0-p2-top` | top | 1 | 46-295 | 1 | yes | P2 x2, home x2 |  |
| `p2p-rest-p0-p3-bot` | bottom | 1 | 46-295 | 1 | yes | P3 x2, home x2 |  |
| `p2p-rest-p0-p3-top` | top | 1 | 46-295 | 1 | yes | P3 x2, home x2 |  |
| `p2p-rest-p0-p4-bot` | bottom | 1 | 46-295 | 1 | yes | P4 x2, home x2 |  |
| `p2p-rest-p0-p4-top` | top | 1 | 46-295 | 1 | yes | P4 x2, home x2 |  |
| `p2p-rest-p0-p5-bot` | bottom | 1 | 46-295 | 1 | yes | P5 x2, home x2 |  |
| `p2p-rest-p0-p5-top` | top | 1 | 46-295 | 1 | yes | P5 x2, home x2 |  |
| `p2p-rest-p0-p6-bot` | bottom | 1 | 46-295 | 1 | yes | P6 x2, home x1 |  |
| `p2p-rest-p0-p6-top` | top | 1 | 46-295 | 1 | yes | P6 x2, home x1 |  |
| `p2p-rest-p0-p7-bot` | bottom | 1 | 46-295 | 1 | yes | P7 x2, home x1 |  |
| `p2p-rest-p0-p7-top` | top | 1 | 46-295 | 1 | yes | P7 x2, home x1 |  |
| `p2p-rest-p1-p0-bot` | bottom | 1 | 46-295 | 1 | yes | P0 x2, home x2 |  |
| `p2p-rest-p1-p0-top` | top | 1 | 46-295 | 1 | yes | P0 x2, home x2 |  |
| `p2p-rest-p1-p2-bot` | bottom | 1 | 46-295 | 1 | yes | P2 x3, home x2 |  |
| `p2p-rest-p1-p2-top` | top | 1 | 46-295 | 1 | yes | P2 x3, home x2 |  |
| `p2p-rest-p1-p3-bot` | bottom | 1 | 46-295 | 1 | yes | P3 x2, home x1 |  |
| `p2p-rest-p1-p3-top` | top | 1 | 46-295 | 1 | yes | P3 x2, home x1 |  |
| `p2p-rest-p1-p4-bot` | bottom | 1 | 46-295 | 1 | yes | P4 x2, home x1 |  |
| `p2p-rest-p1-p4-top` | top | 1 | 46-295 | 1 | yes | P4 x2, home x2 |  |
| `p2p-rest-p1-p5-bot` | bottom | 1 | 46-295 | 1 | yes | P5 x2, home x1 |  |
| `p2p-rest-p1-p5-top` | top | 1 | 46-295 | 1 | yes | P5 x2, home x1 |  |
| `p2p-rest-p1-p6-bot` | bottom | 1 | 46-295 | 1 | yes | P6 x2, home x2 |  |
| `p2p-rest-p1-p6-top` | top | 1 | 46-295 | 1 | yes | P6 x2, home x2 |  |
| `p2p-rest-p1-p7-bot` | bottom | 1 | 46-295 | 1 | yes | P7 x2, home x2 |  |
| `p2p-rest-p1-p7-top` | top | 1 | 46-295 | 1 | yes | P7 x2, home x2 |  |
| `p2p-rest-p2-p0-bot` | bottom | 1 | 46-295 | 1 | yes | P0 x2, home x2 |  |
| `p2p-rest-p2-p0-top` | top | 1 | 46-295 | 1 | yes | P0 x2, home x2 | same positions as `p2p-rest-p2-p0-bot` |
| `p2p-rest-p2-p1-bot` | bottom | 1 | 46-295 | 1 | yes | P1 x3, home x2 |  |
| `p2p-rest-p2-p1-top` | top | 1 | 46-295 | 1 | yes | P1 x3, home x2 |  |
| `p2p-rest-p2-p3-bot` | bottom | 1 | 46-295 | 1 | yes | P3 x2, home x1 |  |
| `p2p-rest-p2-p3-top` | top | 1 | 46-295 | 1 | yes | P3 x2, home x1 | same positions as `p2p-rest-p2-p3-bot` |
| `p2p-rest-p2-p4-bot` | bottom | 1 | 46-295 | 1 | yes | P4 x2, home x2 |  |
| `p2p-rest-p2-p4-top` | top | 1 | 46-295 | 1 | yes | P4 x2, home x2 |  |
| `p2p-rest-p2-p5-bot` | bottom | 1 | 46-295 | 1 | yes | P5 x2, home x2 |  |
| `p2p-rest-p2-p5-top` | top | 1 | 46-295 | 1 | yes | P5 x2, home x2 |  |
| `p2p-rest-p2-p6-bot` | bottom | 1 | 46-295 | 1 | yes | P6 x2, home x2 |  |
| `p2p-rest-p2-p6-top` | top | 1 | 46-295 | 1 | yes | P6 x2, home x2 | same positions as `p2p-rest-p2-p6-bot` |
| `p2p-rest-p2-p7-bot` | bottom | 1 | 46-295 | 1 | yes | P7 x2, home x2 |  |
| `p2p-rest-p2-p7-top` | top | 1 | 46-295 | 1 | yes | P7 x2, home x2 |  |
| `p2p-rest-p3-p0-bot` | bottom | 1 | 46-295 | 1 | yes | P0 x2, home x2 |  |
| `p2p-rest-p3-p0-top` | top | 1 | 46-295 | 1 | yes | P0 x2, home x2 |  |
| `p2p-rest-p3-p1-bot` | bottom | 1 | 46-295 | 1 | yes | P1 x2, home x2 |  |
| `p2p-rest-p3-p1-top` | top | 1 | 46-295 | 1 | yes | P1 x2, home x2 |  |
| `p2p-rest-p3-p2-bot` | bottom | 1 | 46-295 | 1 | yes | P2 x2, home x2 |  |
| `p2p-rest-p3-p2-top` | top | 1 | 46-295 | 1 | yes | P2 x2, home x2 |  |
| `p2p-rest-p3-p4-bot` | bottom | 1 | 46-295 | 1 | yes | P4 x2, home x2 |  |
| `p2p-rest-p3-p4-top` | top | 1 | 46-295 | 1 | yes | P4 x2, home x2 |  |
| `p2p-rest-p3-p5-bot` | bottom | 1 | 46-295 | 1 | yes | P5 x2, home x2 |  |
| `p2p-rest-p3-p5-top` | top | 1 | 46-295 | 1 | yes | P5 x2, home x2 |  |
| `p2p-rest-p3-p6-bot` | bottom | 1 | 46-295 | 1 | yes | P6 x2, home x1 |  |
| `p2p-rest-p3-p6-top` | top | 1 | 46-295 | 1 | yes | P6 x2, home x1 |  |
| `p2p-rest-p3-p7-bot` | bottom | 1 | 46-295 | 1 | yes | P7 x2, home x2 |  |
| `p2p-rest-p3-p7-top` | top | 1 | 46-295 | 1 | yes | P7 x2, home x2 |  |
| `p2p-rest-p4-p0-bot` | bottom | 1 | 46-295 | 1 | yes | P0 x3, home x2 |  |
| `p2p-rest-p4-p0-top` | top | 1 | 46-295 | 1 | yes | P0 x3, home x2 | same positions as `p2p-rest-p4-p0-bot` |
| `p2p-rest-p4-p1-bot` | bottom | 1 | 46-295 | 1 | yes | P1 x2, home x2 |  |
| `p2p-rest-p4-p1-top` | top | 1 | 46-295 | 1 | yes | P1 x2, home x2 |  |
| `p2p-rest-p4-p2-bot` | bottom | 1 | 46-295 | 1 | yes | P2 x3, home x2 |  |
| `p2p-rest-p4-p2-top` | top | 1 | 46-295 | 1 | yes | P2 x3, home x2 |  |
| `p2p-rest-p4-p3-bot` | bottom | 1 | 46-295 | 1 | yes | P3 x2, home x2 |  |
| `p2p-rest-p4-p3-top` | top | 1 | 46-295 | 1 | yes | P3 x2, home x2 |  |
| `p2p-rest-p4-p5-bot` | bottom | 1 | 46-295 | 1 | yes | P5 x2, home x2 |  |
| `p2p-rest-p4-p5-top` | top | 1 | 46-295 | 1 | yes | P5 x2, home x2 |  |
| `p2p-rest-p4-p6-bot` | bottom | 1 | 46-295 | 1 | yes | P6 x2, home x2 |  |
| `p2p-rest-p4-p6-top` | top | 1 | 46-295 | 1 | yes | P6 x2, home x1 |  |
| `p2p-rest-p4-p7-bot` | bottom | 1 | 46-295 | 1 | yes | P7 x2, home x2 |  |
| `p2p-rest-p4-p7-top` | top | 1 | 46-295 | 1 | yes | P7 x2, home x2 | same positions as `p2p-rest-p4-p7-bot` |
| `p2p-rest-p5-p0-bot` | bottom | 1 | 46-295 | 1 | yes | P0 x3, home x2 |  |
| `p2p-rest-p5-p0-top` | top | 1 | 46-295 | 1 | yes | P0 x3, home x2 |  |
| `p2p-rest-p5-p1-bot` | bottom | 1 | 46-295 | 1 | yes | P1 x2, home x2 |  |
| `p2p-rest-p5-p1-top` | top | 1 | 46-295 | 1 | yes | P1 x2, home x2 |  |
| `p2p-rest-p5-p2-bot` | bottom | 1 | 46-295 | 1 | yes | P2 x2, home x2 |  |
| `p2p-rest-p5-p2-top` | top | 1 | 46-295 | 1 | yes | P2 x2, home x2 |  |
| `p2p-rest-p5-p3-bot` | bottom | 1 | 46-295 | 1 | yes | P3 x2, home x2 |  |
| `p2p-rest-p5-p3-top` | top | 1 | 46-295 | 1 | yes | P3 x2, home x2 |  |
| `p2p-rest-p5-p4-bot` | bottom | 1 | 46-295 | 1 | yes | P4 x2, home x2 |  |
| `p2p-rest-p5-p4-top` | top | 1 | 46-295 | 1 | yes | P4 x2, home x2 |  |
| `p2p-rest-p5-p6-bot` | bottom | 1 | 46-295 | 1 | yes | P6 x2, home x1 |  |
| `p2p-rest-p5-p6-top` | top | 1 | 46-295 | 1 | yes | P6 x2, home x1 |  |
| `p2p-rest-p5-p7-bot` | bottom | 1 | 46-295 | 1 | yes | P7 x2, home x2 |  |
| `p2p-rest-p5-p7-top` | top | 1 | 46-295 | 1 | yes | P7 x2, home x2 |  |
| `p2p-rest-p6-p0-bot` | bottom | 1 | 46-295 | 1 | yes | P0 x2, home x2 |  |
| `p2p-rest-p6-p0-top` | top | 1 | 46-295 | 1 | yes | P0 x2, home x2 |  |
| `p2p-rest-p6-p1-bot` | bottom | 1 | 46-295 | 1 | yes | P1 x2, home x2 |  |
| `p2p-rest-p6-p1-top` | top | 1 | 46-295 | 1 | yes | P1 x2, home x2 |  |
| `p2p-rest-p6-p2-bot` | bottom | 1 | 46-295 | 1 | yes | P2 x3, home x2 |  |
| `p2p-rest-p6-p2-top` | top | 1 | 46-295 | 1 | yes | P2 x3, home x2 |  |
| `p2p-rest-p6-p3-bot` | bottom | 1 | 46-295 | 1 | yes | P3 x2, home x1 |  |
| `p2p-rest-p6-p3-top` | top | 1 | 46-295 | 1 | yes | P3 x2, home x1 |  |
| `p2p-rest-p6-p4-bot` | bottom | 1 | 46-295 | 1 | yes | P4 x2, home x2 |  |
| `p2p-rest-p6-p4-top` | top | 1 | 46-295 | 1 | yes | P4 x2, home x2 |  |
| `p2p-rest-p6-p5-bot` | bottom | 1 | 46-295 | 1 | yes | P5 x2, home x1 |  |
| `p2p-rest-p6-p5-top` | top | 1 | 46-295 | 1 | yes | P5 x2, home x1 |  |
| `p2p-rest-p6-p7-bot` | bottom | 1 | 46-295 | 1 | yes | P7 x2, home x2 |  |
| `p2p-rest-p6-p7-top` | top | 1 | 46-295 | 1 | yes | P7 x2, home x2 |  |
| `p2p-rest-p7-p0-bot` | bottom | 1 | 46-295 | 1 | yes | P0 x2, home x2 |  |
| `p2p-rest-p7-p0-top` | top | 1 | 46-295 | 1 | yes | P0 x2, home x2 |  |
| `p2p-rest-p7-p1-bot` | bottom | 1 | 46-295 | 1 | yes | P1 x3, home x2 |  |
| `p2p-rest-p7-p1-top` | top | 1 | 46-295 | 1 | yes | P1 x3, home x2 |  |
| `p2p-rest-p7-p2-bot` | bottom | 1 | 46-295 | 1 | yes | P2 x3, home x2 |  |
| `p2p-rest-p7-p2-top` | top | 1 | 46-295 | 1 | yes | P2 x3, home x2 |  |
| `p2p-rest-p7-p3-bot` | bottom | 1 | 46-295 | 1 | yes | P3 x2, home x2 |  |
| `p2p-rest-p7-p3-top` | top | 1 | 46-295 | 1 | yes | P3 x2, home x2 |  |
| `p2p-rest-p7-p4-bot` | bottom | 1 | 46-295 | 1 | yes | P4 x2, home x2 |  |
| `p2p-rest-p7-p4-top` | top | 1 | 46-295 | 1 | yes | P4 x2, home x2 |  |
| `p2p-rest-p7-p5-bot` | bottom | 1 | 46-295 | 1 | yes | P5 x2, home x2 |  |
| `p2p-rest-p7-p5-top` | top | 1 | 46-295 | 1 | yes | P5 x2, home x2 |  |
| `p2p-rest-p7-p6-bot` | bottom | 1 | 46-295 | 1 | yes | P6 x2, home x1 |  |
| `p2p-rest-p7-p6-top` | top | 1 | 46-295 | 1 | yes | P6 x2, home x1 |  |
| `p2p-sent-p0-p1-bot` | bottom | 1 | 46-295 | 1 | yes | P1 x1, home x1 |  |
| `p2p-sent-p0-p1-top` | top | 1 | 46-295 | 1 | yes | P1 x1, home x1 |  |
| `p2p-sent-p0-p2-bot` | bottom | 1 | 46-295 | 1 | yes | P2 x1, home x1 |  |
| `p2p-sent-p0-p2-top` | top | 1 | 46-295 | 1 | yes | P2 x1, home x1 |  |
| `p2p-sent-p0-p3-bot` | bottom | 1 | 46-295 | 1 | yes | P3 x1, home x1 |  |
| `p2p-sent-p0-p3-top` | top | 1 | 46-295 | 1 | yes | P3 x1, home x1 |  |
| `p2p-sent-p0-p4-bot` | bottom | 1 | 46-295 | 1 | yes | P4 x1, home x1 |  |
| `p2p-sent-p0-p4-top` | top | 1 | 46-295 | 1 | yes | P4 x1, home x1 |  |
| `p2p-sent-p0-p5-bot` | bottom | 1 | 46-295 | 1 | yes | P5 x1, home x1 |  |
| `p2p-sent-p0-p5-top` | top | 1 | 46-295 | 1 | yes | P5 x1, home x1 |  |
| `p2p-sent-p0-p6-bot` | bottom | 1 | 46-295 | 1 | yes | P6 x1, home x1 |  |
| `p2p-sent-p0-p6-top` | top | 1 | 46-295 | 1 | yes | P6 x1, home x1 |  |
| `p2p-sent-p0-p7-bot` | bottom | 1 | 46-295 | 1 | yes | P7 x1, home x1 |  |
| `p2p-sent-p0-p7-top` | top | 1 | 46-295 | 1 | yes | P7 x1, home x1 |  |
| `p2p-sent-p1-p0-bot` | bottom | 1 | 46-295 | 1 | yes | P0 x1, home x1 |  |
| `p2p-sent-p1-p0-top` | top | 1 | 46-295 | 1 | yes | P0 x1, home x1 |  |
| `p2p-sent-p1-p2-bot` | bottom | 1 | 46-295 | 1 | yes | P2 x1, home x2 |  |
| `p2p-sent-p1-p2-top` | top | 1 | 46-295 | 1 | yes | P2 x1, home x2 |  |
| `p2p-sent-p1-p3-bot` | bottom | 1 | 46-295 | 1 | yes | P3 x1, home x1 |  |
| `p2p-sent-p1-p3-top` | top | 1 | 46-295 | 1 | yes | P3 x1, home x1 |  |
| `p2p-sent-p1-p4-bot` | bottom | 1 | 46-295 | 1 | yes | P4 x1, home x1 |  |
| `p2p-sent-p1-p4-top` | top | 1 | 46-295 | 1 | yes | P4 x1, home x1 |  |
| `p2p-sent-p1-p5-bot` | bottom | 1 | 46-295 | 1 | yes | P5 x1, home x1 |  |
| `p2p-sent-p1-p5-top` | top | 1 | 46-295 | 1 | yes | P5 x1, home x1 |  |
| `p2p-sent-p1-p6-bot` | bottom | 1 | 46-295 | 1 | yes | P6 x1, home x1 |  |
| `p2p-sent-p1-p6-top` | top | 1 | 46-295 | 1 | yes | P6 x1, home x1 |  |
| `p2p-sent-p1-p7-bot` | bottom | 1 | 46-295 | 1 | yes | P7 x1, home x1 |  |
| `p2p-sent-p1-p7-top` | top | 1 | 46-295 | 1 | yes | P7 x1, home x1 |  |
| `p2p-sent-p2-p0-bot` | bottom | 1 | 46-295 | 1 | yes | P0 x1, home x1 |  |
| `p2p-sent-p2-p0-top` | top | 1 | 46-295 | 1 | yes | P0 x1, home x1 |  |
| `p2p-sent-p2-p1-bot` | bottom | 1 | 46-295 | 1 | yes | P1 x1, home x2 |  |
| `p2p-sent-p2-p1-top` | top | 1 | 46-295 | 1 | yes | P1 x1, home x2 |  |
| `p2p-sent-p2-p3-bot` | bottom | 1 | 46-295 | 1 | yes | P3 x1, home x1 |  |
| `p2p-sent-p2-p3-top` | top | 1 | 46-295 | 1 | yes | P3 x1, home x1 |  |
| `p2p-sent-p2-p4-bot` | bottom | 1 | 46-295 | 1 | yes | P4 x1, home x1 |  |
| `p2p-sent-p2-p4-top` | top | 1 | 46-295 | 1 | yes | P4 x1, home x1 |  |
| `p2p-sent-p2-p5-bot` | bottom | 1 | 46-295 | 1 | yes | P5 x1, home x1 |  |
| `p2p-sent-p2-p5-top` | top | 1 | 46-295 | 1 | yes | P5 x1, home x1 |  |
| `p2p-sent-p2-p6-bot` | bottom | 1 | 46-295 | 1 | yes | P6 x1, home x1 |  |
| `p2p-sent-p2-p6-top` | top | 1 | 46-295 | 1 | yes | P6 x1, home x1 |  |
| `p2p-sent-p2-p7-bot` | bottom | 1 | 46-295 | 1 | yes | P7 x1, home x1 |  |
| `p2p-sent-p2-p7-top` | top | 1 | 46-295 | 1 | yes | P7 x1, home x1 |  |
| `p2p-sent-p3-p0-bot` | bottom | 1 | 46-295 | 1 | yes | P0 x1, P3 x1, home x2 |  |
| `p2p-sent-p3-p0-top` | top | 1 | 46-295 | 1 | yes | P0 x1, P3 x1, home x2 |  |
| `p2p-sent-p3-p1-bot` | bottom | 1 | 46-295 | 1 | yes | P1 x1, home x1 |  |
| `p2p-sent-p3-p1-top` | top | 1 | 46-295 | 1 | yes | P1 x1, home x1 |  |
| `p2p-sent-p3-p2-bot` | bottom | 1 | 46-295 | 1 | yes | P2 x1, home x1 |  |
| `p2p-sent-p3-p2-top` | top | 1 | 46-295 | 1 | yes | P2 x1, home x1 |  |
| `p2p-sent-p3-p4-bot` | bottom | 1 | 46-295 | 1 | yes | P4 x1, home x1 |  |
| `p2p-sent-p3-p4-top` | top | 1 | 46-295 | 1 | yes | P4 x1, home x1 |  |
| `p2p-sent-p3-p5-bot` | bottom | 1 | 46-295 | 1 | yes | P5 x1, home x1 |  |
| `p2p-sent-p3-p5-top` | top | 1 | 46-295 | 1 | yes | P5 x1, home x1 |  |
| `p2p-sent-p3-p6-bot` | bottom | 1 | 46-295 | 1 | yes | P6 x1, home x1 |  |
| `p2p-sent-p3-p6-top` | top | 1 | 46-295 | 1 | yes | P6 x1, home x1 |  |
| `p2p-sent-p3-p7-bot` | bottom | 1 | 46-295 | 1 | yes | P7 x1, home x1 |  |
| `p2p-sent-p3-p7-top` | top | 1 | 46-295 | 1 | yes | P7 x1, home x1 |  |
| `p2p-sent-p4-p0-bot` | bottom | 1 | 46-295 | 1 | yes | P0 x1, home x1 |  |
| `p2p-sent-p4-p0-top` | top | 1 | 46-295 | 1 | yes | P0 x1, home x1 |  |
| `p2p-sent-p4-p1-bot` | bottom | 1 | 46-295 | 1 | yes | P1 x1, home x1 |  |
| `p2p-sent-p4-p1-top` | top | 1 | 46-295 | 1 | yes | P1 x1, home x1 |  |
| `p2p-sent-p4-p2-bot` | bottom | 1 | 46-295 | 1 | yes | P2 x1, home x1 |  |
| `p2p-sent-p4-p2-top` | top | 1 | 46-295 | 1 | yes | P2 x1, home x1 |  |
| `p2p-sent-p4-p3-bot` | bottom | 1 | 46-295 | 1 | yes | P3 x1, home x1 |  |
| `p2p-sent-p4-p3-top` | top | 1 | 46-295 | 1 | yes | P3 x1, home x1 |  |
| `p2p-sent-p4-p5-bot` | bottom | 1 | 46-295 | 1 | yes | P5 x1, home x1 |  |
| `p2p-sent-p4-p5-top` | top | 1 | 46-295 | 1 | yes | P5 x1, home x1 |  |
| `p2p-sent-p4-p6-bot` | bottom | 1 | 46-295 | 1 | yes | P6 x1, home x1 |  |
| `p2p-sent-p4-p6-top` | top | 1 | 46-295 | 1 | yes | P6 x1, home x1 |  |
| `p2p-sent-p4-p7-bot` | bottom | 1 | 46-295 | 1 | yes | P7 x1, home x1 |  |
| `p2p-sent-p4-p7-top` | top | 1 | 46-295 | 1 | yes | P7 x1, home x1 |  |
| `p2p-sent-p5-p0-bot` | bottom | 1 | 46-295 | 1 | yes | P0 x1, home x1 |  |
| `p2p-sent-p5-p0-top` | top | 1 | 46-295 | 1 | yes | P0 x1, home x1 |  |
| `p2p-sent-p5-p1-bot` | bottom | 1 | 46-295 | 1 | yes | P1 x1, home x1 |  |
| `p2p-sent-p5-p1-top` | top | 1 | 46-295 | 1 | yes | P1 x1, home x1 |  |
| `p2p-sent-p5-p2-bot` | bottom | 1 | 46-295 | 1 | yes | P2 x1, home x1 |  |
| `p2p-sent-p5-p2-top` | top | 1 | 46-295 | 1 | yes | P2 x1, home x1 |  |
| `p2p-sent-p5-p3-bot` | bottom | 1 | 46-295 | 1 | yes | P3 x1, home x1 |  |
| `p2p-sent-p5-p3-top` | top | 1 | 46-295 | 1 | yes | P3 x1, home x1 |  |
| `p2p-sent-p5-p4-bot` | bottom | 1 | 46-295 | 1 | yes | P4 x1, home x2 |  |
| `p2p-sent-p5-p4-top` | top | 1 | 46-295 | 1 | yes | P4 x1, home x1 |  |
| `p2p-sent-p5-p6-bot` | bottom | 1 | 46-295 | 1 | yes | P6 x1, home x1 |  |
| `p2p-sent-p5-p6-top` | top | 1 | 46-295 | 1 | yes | P6 x1, home x1 |  |
| `p2p-sent-p5-p7-bot` | bottom | 1 | 46-295 | 1 | yes | P7 x1, home x1 |  |
| `p2p-sent-p5-p7-top` | top | 1 | 46-295 | 1 | yes | P7 x1, home x1 |  |
| `p2p-sent-p6-p0-bot` | bottom | 1 | 46-295 | 1 | yes | P0 x1, home x1 |  |
| `p2p-sent-p6-p0-top` | top | 1 | 46-295 | 1 | yes | P0 x1, home x1 |  |
| `p2p-sent-p6-p1-bot` | bottom | 1 | 46-295 | 1 | yes | P1 x1, home x2 |  |
| `p2p-sent-p6-p1-top` | top | 1 | 46-295 | 1 | yes | P1 x1, home x2 |  |
| `p2p-sent-p6-p2-bot` | bottom | 1 | 46-295 | 1 | yes | P2 x1, P6 x1, home x2 |  |
| `p2p-sent-p6-p2-top` | top | 1 | 46-295 | 1 | yes | P2 x1, P6 x1, home x2 |  |
| `p2p-sent-p6-p3-bot` | bottom | 1 | 46-295 | 1 | yes | P3 x1, home x1 |  |
| `p2p-sent-p6-p3-top` | top | 1 | 46-295 | 1 | yes | P3 x1, home x1 |  |
| `p2p-sent-p6-p4-bot` | bottom | 1 | 46-295 | 1 | yes | P4 x1, home x1 |  |
| `p2p-sent-p6-p4-top` | top | 1 | 46-295 | 1 | yes | P4 x1, home x1 |  |
| `p2p-sent-p6-p5-bot` | bottom | 1 | 46-295 | 1 | yes | P5 x1, home x1 |  |
| `p2p-sent-p6-p5-top` | top | 1 | 46-295 | 1 | yes | P5 x1, home x1 |  |
| `p2p-sent-p6-p7-bot` | bottom | 1 | 46-295 | 1 | yes | P7 x1, home x1 |  |
| `p2p-sent-p6-p7-top` | top | 1 | 46-295 | 1 | yes | P7 x1, home x1 |  |
| `p2p-sent-p7-p0-bot` | bottom | 1 | 46-295 | 1 | yes | P0 x1, home x1 |  |
| `p2p-sent-p7-p0-top` | top | 1 | 46-295 | 1 | yes | P0 x1, home x1 |  |
| `p2p-sent-p7-p1-bot` | bottom | 1 | 46-295 | 1 | yes | P1 x1, home x2 |  |
| `p2p-sent-p7-p1-top` | top | 1 | 46-295 | 1 | yes | P1 x1, home x2 |  |
| `p2p-sent-p7-p2-bot` | bottom | 1 | 46-295 | 1 | yes | P2 x1, home x2 |  |
| `p2p-sent-p7-p2-top` | top | 1 | 46-295 | 1 | yes | P2 x1, home x2 |  |
| `p2p-sent-p7-p3-bot` | bottom | 1 | 46-295 | 1 | yes | P3 x1, home x1 |  |
| `p2p-sent-p7-p3-top` | top | 1 | 46-295 | 1 | yes | P3 x1, home x1 |  |
| `p2p-sent-p7-p4-bot` | bottom | 1 | 46-295 | 1 | yes | P4 x1, home x1 |  |
| `p2p-sent-p7-p4-top` | top | 1 | 46-295 | 1 | yes | P4 x1, home x1 |  |
| `p2p-sent-p7-p5-bot` | bottom | 1 | 46-295 | 1 | yes | P5 x1, home x1 |  |
| `p2p-sent-p7-p5-top` | top | 1 | 46-295 | 1 | yes | P5 x1, home x1 |  |
| `p2p-sent-p7-p6-bot` | bottom | 1 | 46-295 | 1 | yes | P6 x1, home x1 |  |
| `p2p-sent-p7-p6-top` | top | 1 | 46-295 | 1 | yes | P6 x1, home x1 |  |

### From the right side of P3 to P0 and to P4

p3-right-NN-base, NN = 00 to 39: 40 starts from P3's lower right corner up its right side (#916). One or two probes, one to P0 and one to P4, each sent once. For which side of P0 SC2 goes in by, and where it changes from below P5 to over it.

| Recording | Base | Launches | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|---|
| `p3-right-00-bot` | bottom | 1 | 46-107 | 3 | yes | P0 x2 |  |
| `p3-right-00-top` | top | 1 | 46-107 | 3 | yes | P0 x2 |  |
| `p3-right-01-bot` | bottom | 1 | 46-107 | 3 | yes | P0 x2, P4 x1 |  |
| `p3-right-01-top` | top | 1 | 46-107 | 3 | yes | P0 x2, P4 x1 |  |
| `p3-right-02-bot` | bottom | 1 | 46-107 | 2 | yes | P0 x2 |  |
| `p3-right-02-top` | top | 1 | 46-107 | 2 | yes | P0 x2 |  |
| `p3-right-03-bot` | bottom | 1 | 46-107 | 2 | yes | P0 x2 |  |
| `p3-right-03-top` | top | 1 | 46-107 | 2 | yes | P0 x2 |  |
| `p3-right-04-bot` | bottom | 1 | 46-107 | 2 | yes | P0 x2 |  |
| `p3-right-04-top` | top | 1 | 46-107 | 2 | yes | P0 x2 |  |
| `p3-right-05-bot` | bottom | 1 | 46-107 | 2 | yes | P0 x2 |  |
| `p3-right-05-top` | top | 1 | 46-107 | 2 | yes | P0 x2 |  |
| `p3-right-06-bot` | bottom | 1 | 46-107 | 2 | yes | P0 x2 |  |
| `p3-right-06-top` | top | 1 | 46-107 | 2 | yes | P0 x2 |  |
| `p3-right-07-bot` | bottom | 1 | 46-107 | 2 | yes | P0 x2 |  |
| `p3-right-07-top` | top | 1 | 46-107 | 2 | yes | P0 x2 |  |
| `p3-right-08-bot` | bottom | 1 | 46-107 | 2 | yes | P0 x2 |  |
| `p3-right-08-top` | top | 1 | 46-107 | 2 | yes | P0 x2 |  |
| `p3-right-09-bot` | bottom | 1 | 46-107 | 2 | yes | P0 x2 |  |
| `p3-right-09-top` | top | 1 | 46-107 | 2 | yes | P0 x2 |  |
| `p3-right-10-bot` | bottom | 1 | 46-107 | 2 | yes | P0 x2 |  |
| `p3-right-10-top` | top | 1 | 46-107 | 2 | yes | P0 x2 |  |
| `p3-right-11-bot` | bottom | 1 | 46-107 | 2 | yes | P0 x2 |  |
| `p3-right-11-top` | top | 1 | 46-107 | 2 | yes | P0 x2 |  |
| `p3-right-12-bot` | bottom | 1 | 46-107 | 2 | yes | P0 x1 |  |
| `p3-right-12-top` | top | 1 | 46-107 | 2 | yes | P0 x1 |  |
| `p3-right-13-bot` | bottom | 1 | 46-107 | 2 | yes | P0 x2 |  |
| `p3-right-13-top` | top | 1 | 46-107 | 2 | yes | P0 x2 |  |
| `p3-right-14-bot` | bottom | 1 | 46-107 | 2 | yes | P0 x1 |  |
| `p3-right-14-top` | top | 1 | 46-107 | 2 | yes | P0 x1 |  |
| `p3-right-15-bot` | bottom | 1 | 46-107 | 2 | yes | P0 x1, P4 x1 |  |
| `p3-right-15-top` | top | 1 | 46-107 | 2 | yes | P0 x1, P4 x1 |  |
| `p3-right-16-bot` | bottom | 1 | 46-107 | 2 | yes | P0 x1, P4 x1 |  |
| `p3-right-16-top` | top | 1 | 46-107 | 2 | yes | P0 x1, P4 x1 |  |
| `p3-right-17-bot` | bottom | 1 | 46-107 | 2 | yes | P0 x1, P4 x1 |  |
| `p3-right-17-top` | top | 1 | 46-107 | 2 | yes | P0 x1, P4 x1 |  |
| `p3-right-18-bot` | bottom | 1 | 46-107 | 1 | yes | P0 x1 |  |
| `p3-right-18-top` | top | 1 | 46-107 | 1 | yes | P0 x1 |  |
| `p3-right-19-bot` | bottom | 1 | 46-107 | 1 | yes | P0 x1 |  |
| `p3-right-19-top` | top | 1 | 46-107 | 1 | yes | P0 x1 |  |
| `p3-right-20-bot` | bottom | 1 | 46-107 | 2 | yes | P4 x2 |  |
| `p3-right-20-top` | top | 1 | 46-107 | 2 | yes | P4 x2 |  |
| `p3-right-21-bot` | bottom | 1 | 46-107 | 2 | yes | P4 x2 |  |
| `p3-right-21-top` | top | 1 | 46-107 | 2 | yes | P4 x2 |  |
| `p3-right-22-bot` | bottom | 1 | 46-107 | 2 | yes | P4 x2 |  |
| `p3-right-22-top` | top | 1 | 46-107 | 2 | yes | P4 x2 |  |
| `p3-right-23-bot` | bottom | 1 | 46-107 | 2 | yes | P4 x2 |  |
| `p3-right-23-top` | top | 1 | 46-107 | 2 | yes | P4 x1 |  |
| `p3-right-24-bot` | bottom | 1 | 46-107 | 2 | yes | P4 x2 |  |
| `p3-right-24-top` | top | 1 | 46-107 | 2 | yes | P4 x2 |  |
| `p3-right-25-bot` | bottom | 1 | 46-107 | 2 | yes | P4 x2 |  |
| `p3-right-25-top` | top | 1 | 46-107 | 2 | yes | P4 x2 |  |
| `p3-right-26-bot` | bottom | 1 | 46-107 | 2 | yes | P4 x2 |  |
| `p3-right-26-top` | top | 1 | 46-107 | 2 | yes | P4 x1 |  |
| `p3-right-27-bot` | bottom | 1 | 46-107 | 2 | yes | P4 x2 |  |
| `p3-right-27-top` | top | 1 | 46-107 | 2 | yes | P4 x1 |  |
| `p3-right-28-bot` | bottom | 1 | 46-107 | 2 | yes | P4 x2 |  |
| `p3-right-28-top` | top | 1 | 46-107 | 2 | yes | P4 x1 |  |
| `p3-right-29-bot` | bottom | 1 | 46-107 | 2 | yes | P4 x2 |  |
| `p3-right-29-top` | top | 1 | 46-107 | 2 | yes | P4 x1 |  |
| `p3-right-30-bot` | bottom | 1 | 46-107 | 2 | yes | P4 x2 |  |
| `p3-right-30-top` | top | 1 | 46-107 | 2 | yes | P4 x1 |  |
| `p3-right-31-bot` | bottom | 1 | 46-107 | 2 | yes | P4 x2 |  |
| `p3-right-31-top` | top | 1 | 46-107 | 2 | yes | P4 x1 |  |
| `p3-right-32-bot` | bottom | 1 | 46-107 | 1 | yes | P4 x1 |  |
| `p3-right-32-top` | top | 1 | 46-107 | 1 | yes | P4 x1 |  |
| `p3-right-33-bot` | bottom | 1 | 46-107 | 1 | yes | P4 x1 |  |
| `p3-right-33-top` | top | 1 | 46-107 | 1 | yes | P4 x1 |  |
| `p3-right-34-bot` | bottom | 1 | 46-107 | 1 | yes | P4 x1 |  |
| `p3-right-34-top` | top | 1 | 46-107 | 1 | yes | P4 x1 |  |
| `p3-right-35-bot` | bottom | 1 | 46-107 | 1 | yes | P4 x1 |  |
| `p3-right-35-top` | top | 1 | 46-107 | 1 | yes | P4 x1 |  |
| `p3-right-36-bot` | bottom | 1 | 46-107 | 1 | yes | P4 x1 |  |
| `p3-right-36-top` | top | 1 | 46-107 | 1 | yes | P4 x1 |  |
| `p3-right-37-bot` | bottom | 1 | 46-107 | 1 | yes | P4 x1 |  |
| `p3-right-37-top` | top | 1 | 46-107 | 1 | yes | P4 x1 |  |
| `p3-right-38-bot` | bottom | 1 | 46-107 | 1 | yes | P4 x1 |  |
| `p3-right-38-top` | top | 1 | 46-107 | 1 | yes | P4 x1 |  |
| `p3-right-39-bot` | bottom | 1 | 46-107 | 1 | yes | P4 x1 |  |
| `p3-right-39-top` | top | 1 | 46-107 | 1 | yes | P4 x1 |  |

### One worker, other single runs

gate1-1w: P0 with order targets. walk-crossing: does a probe go round a neighbour patch. mineral-1w-facing: with facing.

| Recording | Base | Launches | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|---|
| `mineral-1w-facing-bot` | bottom | 1 | 2200-3299 | 1 | yes | P4 x8, home x9 |  |
| `mineral-1w-facing-top` | top | 1 | 2200-3299 | 1 | yes | P4 x9, home x9 |  |
| `walk-crossing-p1-bot` | bottom | 1 | 46-345 | 1 | yes | P3 x3, home x2 |  |
| `walk-crossing-p1-top` | top | 1 | 46-345 | 1 | yes | P3 x3, home x2 |  |

### Several workers at chosen starts, each to its own patch

For the corner points (physics doc, rung 1i): every start is chosen so that its line to the patch passes the neighbour's corner at a chosen distance (`-Dtrace.spawns`). Use the first walks; after that the workers meet at the patches. corner-s1-a: 10 of the 17 starts lie on the far side of the nexus and are of no use. corner-s3-c: second launch of corner-s3-b.

| Recording | Base | Launches | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|---|
| `corner-s1-bot` | bottom | 2 | 46-107 | 17 | yes | P3 x4, P4 x2, P5 x2 | equal |
| `corner-s1-top` | top | 2 | 46-107 | 17 | yes | P3 x4, P4 x2, P5 x4 | part at loop 86 |
| `corner-s2-bot` | bottom | 2 | 46-107 | 12 | yes | P4 x6 | part at loop 82 |
| `corner-s2-top` | top | 2 | 46-107 | 12 | yes | P4 x7 | part at loop 90 |
| `corner-s3-bot` | bottom | 2 | 46-107 | 9 | yes | P3 x4, P4 x2, P5 x2 | equal |
| `corner-s3-top` | top | 2 | 46-107 | 9 | yes | P3 x4, P4 x2, P5 x2 | equal |

### Many short rounds: probes created beside a patch corner

For the push out to 1024 fp from a footprint (physics doc, "Nobody comes nearer", #898; `ClearancePushProfilerTest`). Each row names its `round`; the probes are removed after every round, so no walk is complete. push-rest: 5 probes a round, 14 loops (the ones below P0 start on the wrong side and are of no use). push-alone: one probe a round, 20 loops. push-placed: 3 probes a round created inside the 1024 fp, one loop: where SC2 puts them.

| Recording | Base | Launches | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|---|
| `push-alone-bot` | bottom | 1 | 47-7008 | 1 (268) | yes | - | 267 breaks in the loops |
| `push-alone-top` | top | 1 | 47-7008 | 1 (268) | yes | - | 267 breaks in the loops |
| `push-placed-b` | bottom | 1 | 47-3050 | 3 (1290) | no | - | 429 breaks in the loops |
| `push-placed-bot` | bottom | 1 | 47-1853 | 3 (777) | no | - | 258 breaks in the loops |
| `push-placed-c` | top | 1 | 47-6501 | 3 (2769) | no | - | 922 breaks in the loops |
| `push-placed-top` | top | 1 | 47-1853 | 3 (777) | no | - | 258 breaks in the loops |
| `push-rest-bot` | bottom | 1 | 47-1980 | 5 (482) | yes | - | 96 breaks in the loops |
| `push-rest-top` | top | 1 | 47-1980 | 5 (482) | yes | - | 96 breaks in the loops |

### One worker, moved past an obstacle

MOVE orders back and forth past a mineral patch or the nexus. No mining.

| Recording | Base | Launches | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|---|
| `mineral-obstacle-routing-bot` | bottom | 1 | 110-911 | 1 | no | - | 5 walks to an uncertain patch left out |
| `mineral-obstacle-routing-top` | top | 1 | 110-911 | 1 | no | - | 5 walks to an uncertain patch left out |
| `nexus-obstacle-routing-bot` | bottom | 1 | 110-911 | 1 | no | - | 8 walks to an uncertain patch left out |
| `nexus-obstacle-routing-top` | top | 1 | 110-911 | 1 | no | - | 8 walks to an uncertain patch left out |

### One worker, pulled off a harvest

The number is the loops of harvest before a MOVE order (-1: none). Shows that progress is lost.

| Recording | Base | Launches | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|---|
| `interrupt-10-regather-bot` | bottom | 2 | 46-345 | 1 | yes | home x2 | equal |
| `interrupt-10-regather-top` | top | 2 | 46-345 | 1 | yes | home x2 | equal |
| `interrupt-25-regather-bot` | bottom | 2 | 46-345 | 1 | yes | home x2 | equal |
| `interrupt-25-regather-top` | top | 2 | 46-345 | 1 | yes | home x2 | equal |
| `interrupt-25-return-bot` | bottom | 2 | 46-345 | 1 | yes | - | equal |
| `interrupt-25-return-top` | top | 2 | 46-345 | 1 | yes | - | equal |
| `interrupt-40-regather-bot` | bottom | 2 | 46-345 | 1 | yes | home x2 | equal |
| `interrupt-40-regather-top` | top | 2 | 46-345 | 1 | yes | home x2 | equal |
| `interrupt--1-regather-bot` | bottom | 2 | 46-345 | 1 | yes | home x4 | equal |
| `interrupt--1-regather-top` | top | 2 | 46-345 | 1 | yes | home x4 | equal |

### The real game start

SC2's own 12 workers from loop 0, nothing sent by us. A check, not a source of rules.

| Recording | Base | Launches | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|---|
| `start-12w-bot` | bottom | 2 | 0-499 | 12 | yes | P0 x8, P1 x6, P2 x12, P3 x6, P4 x16, P5 x12, P6 x6, P7 x12, home x82 | equal |
| `start-12w-top` | top | 2 | 0-499 | 12 | yes | P0 x8, P1 x6, P2 x14, P3 x6, P4 x16, P5 x12, P6 x6, P7 x12, home x82 | equal |

### N workers sent to one patch on one loop

gate1: P0, one command each. group: one command for all. side: P1 to P7. repeat: five identical launches, to see what SC2 randomises. For who docks, who is sent on and to where.

| Recording | Base | Launches | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|---|
| `gate1-2w-p0-bot` | bottom | 2 | 46-545 | 2 | yes | P0 x10, P3 x6, home x14 | equal |
| `gate1-2w-p0-top` | top | 2 | 46-545 | 2 | yes | P0 x10, P3 x6, home x14 | equal |
| `gate1-3w-p0-bot` | bottom | 2 | 46-545 | 3 | yes | P0 x10, P3 x6, P5 x6, home x20 | equal |
| `gate1-3w-p0-top` | top | 2 | 46-545 | 3 | yes | P0 x10, P3 x6, P5 x6, home x20 | equal |
| `gate1-4w-p0-bot` | bottom | 2 | 46-545 | 4 | yes | P0 x10, P3 x6, P4 x6, P5 x6, home x26 | equal |
| `gate1-4w-p0-top` | top | 2 | 46-545 | 4 | yes | P0 x10, P3 x6, P4 x6, P5 x6, home x26 | equal |
| `gate1-5w-p0-bot` | bottom | 2 | 46-545 | 5 | yes | P0 x10, P3 x6, P4 x6, P5 x6, P7 x6, home x32 | part at loop 86 |
| `gate1-5w-p0-top` | top | 2 | 46-545 | 5 | yes | P0 x10, P3 x6, P4 x6, P5 x6, P7 x6, home x32 | equal |
| `gate1-8w-p0-bot` | bottom | 2 | 46-545 | 8 | yes | P0 x10, P1 x6, P2 x6, P3 x6, P4 x6, P5 x6, P6 x6, P7 x6, home x54 | part at loop 86 |
| `gate1-8w-p0-long-bot` | bottom | 2 | 46-1345 | 8 | yes | P0 x26, P1 x22, P2 x22, P3 x20, P4 x18, P5 x20, P6 x18, P7 x20, home x168 | part at loop 86 |
| `gate1-8w-p0-long-top` | top | 2 | 46-1345 | 8 | yes | P0 x26, P1 x22, P2 x22, P3 x20, P4 x18, P5 x20, P6 x18, P7 x20, home x168 | part at loop 79 |
| `gate1-8w-p0-top` | top | 2 | 46-545 | 8 | yes | P0 x10, P1 x6, P2 x6, P3 x6, P4 x6, P5 x6, P6 x6, P7 x6, home x54 | part at loop 79 |
| `gate1-9w-p0-bot` | bottom | 2 | 46-1045 | 9 | yes | P0 x38, P1 x16, P2 x16, P3 x14, P4 x14, P5 x14, P6 x14, P7 x14, home x142 | equal |
| `gate1-9w-p0-top` | top | 2 | 46-1045 | 9 | yes | P0 x38, P1 x16, P2 x16, P3 x14, P4 x14, P5 x14, P6 x14, P7 x14, home x144 | part at loop 79 |
| `gate1-12w-p0-bot` | bottom | 2 | 46-1045 | 12 | yes | P0 x37, P1 x16, P2 x16, P3 x28, P4 x20, P5 x28, P6 x19, P7 x14, home x183 | part at loop 73 |
| `gate1-12w-p0-top` | top | 2 | 46-1045 | 12 | yes | P0 x38, P1 x16, P2 x16, P3 x28, P4 x28, P5 x28, P6 x14, P7 x14, home x186 | part at loop 86 |
| `gate1-16w-p0-bot` | bottom | 2 | 46-1545 | 16 | yes | P0 x57, P1 x50, P2 x50, P3 x43, P4 x44, P5 x44, P6 x32, P7 x50, home x374 | part at loop 73 |
| `gate1-16w-p0-top` | top | 2 | 46-1545 | 16 | yes | P0 x57, P1 x36, P2 x50, P3 x44, P4 x44, P5 x44, P6 x50, P7 x43, home x375 | part at loop 79 |
| `gather-16w-p0-long-bot` | bottom | 2 | 46-1145 | 16 | yes | P0 x40, P1 x23, P2 x34, P3 x36, P4 x30, P5 x37, P6 x23, P7 x32, home x262 | part at loop 86 |
| `gather-16w-p0-long-top` | top | 2 | 46-1145 | 16 | yes | P0 x41, P1 x24, P2 x33, P3 x30, P4 x29, P5 x37, P6 x28, P7 x31, home x263 | part at loop 91 |
| `gather-24w-p0-long-bot` | bottom | 2 | 46-1145 | 24 | yes | P0 x30, P1 x19, P2 x14, P3 x38, P4 x40, P5 x40, P6 x38, P7 x39, home x331 | part at loop 76 |
| `gather-24w-p0-long-top` | top | 2 | 46-1145 | 24 | yes | P0 x26, P1 x19, P2 x13, P3 x40, P4 x35, P5 x33, P6 x39, P7 x40, home x330 | part at loop 76 |
| `gather-36w-p0-long-bot` | bottom | 2 | 46-1145 | 36 | yes | P0 x24, P1 x37, P2 x28, P3 x39, P4 x13, P5 x20, P6 x30, P7 x13, home x341 | part at loop 69 |
| `gather-36w-p0-long-top` | top | 2 | 46-1145 | 36 | yes | P0 x31, P1 x36, P2 x23, P3 x33, P4 x12, P5 x20, P6 x24, P7 x16, home x340 | part at loop 61 |
| `group-5w-p0-bot` | bottom | 2 | 46-545 | 5 | yes | P0 x10, P3 x6, P4 x6, P5 x6, P7 x6, home x32 | equal |
| `group-5w-p0-top` | top | 2 | 46-545 | 5 | yes | P0 x10, P3 x6, P4 x6, P5 x6, P7 x6, home x32 | equal |
| `group-8w-p0-bot` | bottom | 2 | 46-545 | 8 | yes | P0 x10, P1 x6, P2 x6, P3 x6, P4 x6, P5 x6, P6 x6, P7 x6, home x54 | part at loop 86 |
| `group-8w-p0-top` | top | 2 | 46-545 | 8 | yes | P0 x10, P1 x6, P2 x6, P3 x6, P4 x6, P5 x6, P6 x6, P7 x6, home x54 | part at loop 86 |
| `side-3w-p1-bot` | bottom | 2 | 46-345 | 3 | yes | P1 x6, P2 x4, P6 x2, home x12 | equal |
| `side-3w-p1-top` | top | 2 | 46-345 | 3 | yes | P1 x6, P2 x4, P6 x2, home x12 | equal |
| `side-3w-p2-bot` | bottom | 2 | 46-345 | 3 | yes | P1 x2, P2 x6, P4 x4, P7 x2, home x12 | part at loop 75 |
| `side-3w-p2-top` | top | 2 | 46-345 | 3 | yes | P1 x4, P2 x6, P7 x4, home x12 | equal |
| `side-3w-p3-bot` | bottom | 2 | 46-345 | 3 | yes | P0 x4, P3 x6, P5 x2, home x12 | equal |
| `side-3w-p3-top` | top | 2 | 46-345 | 3 | yes | P0 x4, P3 x8, P5 x2, home x12 | equal |
| `side-3w-p4-bot` | bottom | 2 | 46-345 | 3 | yes | P4 x6, P5 x4, P7 x4, home x12 | equal |
| `side-3w-p4-top` | top | 2 | 46-345 | 3 | yes | P4 x6, P5 x2, P7 x4, home x12 | equal |
| `side-3w-p5-bot` | bottom | 2 | 46-345 | 3 | yes | P3 x2, P4 x4, P5 x6, home x12 | equal |
| `side-3w-p5-top` | top | 2 | 46-345 | 3 | yes | P0 x4, P4 x4, P5 x6, home x12 | equal |
| `side-3w-p6-bot` | bottom | 2 | 46-345 | 3 | yes | P1 x4, P2 x4, P6 x8, home x12 | equal |
| `side-3w-p6-top` | top | 2 | 46-345 | 3 | yes | P1 x4, P2 x4, P6 x8, home x12 | equal |
| `side-3w-p7-bot` | bottom | 2 | 46-345 | 3 | yes | P2 x4, P4 x4, P7 x6, home x12 | equal |
| `side-3w-p7-top` | top | 2 | 46-345 | 3 | yes | P2 x4, P4 x4, P7 x6, home x12 | equal |
| `side-5w-p1-bot` | bottom | 2 | 46-345 | 5 | yes | P1 x6, P2 x4, P4 x2, P5 x2, P6 x4, home x20 | equal |
| `side-5w-p1-top` | top | 2 | 46-345 | 5 | yes | P1 x6, P2 x4, P4 x2, P6 x4, P7 x2, home x20 | part at loop 83 |
| `side-5w-p2-bot` | bottom | 2 | 46-345 | 5 | yes | P1 x4, P2 x6, P4 x4, P5 x2, P7 x4, home x20 | equal |
| `side-5w-p2-top` | top | 2 | 46-345 | 5 | yes | P1 x4, P2 x6, P4 x2, P6 x4, P7 x4, home x20 | equal |
| `side-5w-p3-bot` | bottom | 2 | 46-345 | 5 | yes | P0 x4, P2 x2, P3 x8, P4 x2, P5 x2, home x20 | part at loop 86 |
| `side-5w-p3-top` | top | 2 | 46-345 | 5 | yes | P0 x4, P2 x2, P3 x8, P4 x2, P5 x2, home x20 | equal |
| `side-5w-p4-bot` | bottom | 2 | 46-345 | 5 | yes | P2 x4, P3 x2, P4 x6, P5 x4, P7 x4, home x20 | equal |
| `side-5w-p4-top` | top | 2 | 46-345 | 5 | yes | P2 x4, P4 x6, P5 x2, P6 x2, P7 x4, home x19 | part at loop 82 |
| `side-5w-p5-bot` | bottom | 2 | 46-345 | 5 | yes | P0 x4, P2 x4, P3 x2, P4 x4, P5 x6, home x20 | equal |
| `side-5w-p5-top` | top | 2 | 46-345 | 5 | yes | P0 x4, P2 x2, P3 x2, P4 x4, P5 x6, P7 x1, home x20 | part at loop 85 |
| `side-5w-p6-bot` | bottom | 2 | 46-345 | 5 | yes | P1 x4, P2 x4, P4 x2, P6 x6, P7 x2, home x20 | equal |
| `side-5w-p6-top` | top | 2 | 46-345 | 5 | yes | P1 x4, P2 x4, P4 x2, P6 x8, P7 x2, home x20 | equal |
| `side-5w-p7-bot` | bottom | 2 | 46-345 | 5 | yes | P2 x4, P4 x4, P5 x2, P6 x2, P7 x6, home x20 | equal |
| `side-5w-p7-top` | top | 2 | 46-345 | 5 | yes | P2 x4, P4 x4, P5 x2, P6 x2, P7 x6, home x20 | equal |
| `side-7w-p0-bot` | bottom | 2 | 46-345 | 7 | yes | P0 x6, P2 x2, P3 x4, P4 x2, P5 x2, P6 x2, P7 x2, home x26 | part at loop 79 |
| `side-7w-p0-top` | top | 2 | 46-345 | 7 | yes | P0 x6, P1 x2, P2 x2, P3 x4, P4 x2, P5 x2, P7 x2, home x28 | part at loop 86 |
| `side-7w-p1-bot` | bottom | 2 | 46-345 | 7 | yes | P1 x6, P2 x4, P3 x2, P4 x2, P5 x2, P6 x4, P7 x2, home x28 | part at loop 83 |
| `side-7w-p1-top` | top | 2 | 46-345 | 7 | yes | P0 x2, P1 x6, P2 x4, P4 x2, P5 x2, P6 x4, P7 x2, home x28 | equal |
| `side-7w-p2-bot` | bottom | 2 | 46-345 | 7 | yes | P1 x4, P2 x6, P3 x2, P4 x4, P5 x2, P6 x4, P7 x4, home x28 | equal |
| `side-7w-p2-top` | top | 2 | 46-345 | 7 | yes | P0 x4, P1 x4, P2 x6, P4 x4, P5 x2, P6 x4, P7 x4, home x28 | part at loop 75 |
| `side-7w-p3-bot` | bottom | 2 | 46-345 | 7 | yes | P0 x4, P2 x2, P3 x8, P4 x2, P5 x2, P6 x2, P7 x2, home x26 | equal |
| `side-7w-p3-top` | top | 2 | 46-345 | 7 | yes | P0 x4, P1 x2, P2 x2, P3 x6, P4 x2, P5 x2, P6 x2, home x26 | equal |
| `side-7w-p4-bot` | bottom | 2 | 46-345 | 7 | yes | P0 x4, P2 x4, P3 x2, P4 x6, P5 x4, P6 x2, P7 x4, home x28 | part at loop 76 |
| `side-7w-p4-top` | top | 2 | 46-345 | 7 | yes | P0 x4, P2 x4, P3 x2, P4 x6, P5 x4, P6 x2, P7 x4, home x28 | equal |
| `side-7w-p5-bot` | bottom | 2 | 46-345 | 7 | yes | P0 x4, P2 x4, P3 x2, P4 x4, P5 x6, P6 x2, P7 x2, home x28 | equal |
| `side-7w-p5-top` | top | 2 | 46-345 | 7 | yes | P0 x4, P2 x4, P3 x2, P4 x4, P5 x6, P6 x2, P7 x2, home x26 | part at loop 85 |
| `side-7w-p6-bot` | bottom | 2 | 46-345 | 7 | yes | P1 x4, P2 x4, P3 x2, P4 x2, P5 x2, P6 x8, P7 x2, home x26 | part at loop 79 |
| `side-7w-p6-top` | top | 2 | 46-345 | 7 | yes | P0 x2, P1 x4, P2 x4, P4 x2, P5 x2, P6 x8, P7 x2, home x28 | equal |
| `side-7w-p7-bot` | bottom | 2 | 46-345 | 7 | yes | P0 x4, P2 x4, P3 x2, P4 x4, P5 x2, P6 x2, P7 x6, home x28 | equal |
| `side-7w-p7-top` | top | 2 | 46-345 | 7 | yes | P1 x4, P2 x4, P3 x2, P4 x4, P5 x2, P6 x2, P7 x6, home x28 | equal |
| `side-8w-p1-bot` | bottom | 2 | 46-545 | 8 | yes | P0 x6, P1 x10, P2 x8, P3 x6, P4 x6, P5 x6, P6 x6, P7 x6, home x54 | equal |
| `side-8w-p1-top` | top | 2 | 46-545 | 8 | yes | P0 x6, P1 x10, P2 x8, P3 x6, P4 x6, P5 x6, P6 x6, P7 x6, home x54 | part at loop 83 |
| `side-8w-p2-bot` | bottom | 2 | 46-545 | 8 | yes | P0 x6, P1 x8, P2 x10, P3 x6, P4 x6, P5 x6, P6 x6, P7 x6, home x56 | part at loop 75 |
| `side-8w-p2-top` | top | 2 | 46-545 | 8 | yes | P0 x8, P1 x8, P2 x10, P3 x6, P4 x6, P5 x6, P6 x6, P7 x6, home x56 | part at loop 75 |
| `side-8w-p3-bot` | bottom | 2 | 46-545 | 8 | yes | P0 x8, P1 x6, P2 x6, P3 x8, P4 x6, P5 x6, P6 x6, P7 x6, home x54 | equal |
| `side-8w-p3-top` | top | 2 | 46-545 | 8 | yes | P0 x8, P1 x6, P2 x6, P3 x8, P4 x6, P5 x6, P6 x6, P7 x6, home x56 | equal |
| `side-8w-p4-bot` | bottom | 2 | 46-545 | 8 | yes | P0 x8, P1 x6, P2 x7, P3 x6, P4 x8, P5 x6, P6 x6, P7 x6, home x58 | part at loop 76 |
| `side-8w-p4-top` | top | 2 | 46-545 | 8 | yes | P0 x8, P1 x6, P2 x6, P3 x6, P4 x8, P5 x6, P6 x6, P7 x6, home x58 | part at loop 76 |
| `side-8w-p5-bot` | bottom | 2 | 46-545 | 8 | yes | P0 x8, P1 x6, P2 x6, P3 x6, P4 x6, P5 x8, P6 x6, P7 x6, home x56 | equal |
| `side-8w-p5-top` | top | 2 | 46-545 | 8 | yes | P0 x8, P1 x6, P2 x6, P3 x6, P4 x6, P5 x8, P6 x6, P7 x6, home x58 | part at loop 85 |
| `side-8w-p6-bot` | bottom | 2 | 46-545 | 8 | yes | P0 x6, P1 x8, P2 x8, P3 x6, P4 x6, P5 x6, P6 x10, P7 x6, home x56 | equal |
| `side-8w-p6-top` | top | 2 | 46-545 | 8 | yes | P0 x6, P1 x8, P2 x8, P3 x6, P4 x6, P5 x6, P6 x10, P7 x6, home x56 | part at loop 79 |
| `side-8w-p7-bot` | bottom | 2 | 46-545 | 8 | yes | P0 x8, P1 x8, P2 x8, P3 x6, P4 x6, P5 x6, P6 x6, P7 x8, home x56 | equal |
| `side-8w-p7-top` | top | 2 | 46-545 | 8 | yes | P0 x8, P1 x8, P2 x8, P3 x6, P4 x6, P5 x6, P6 x6, P7 x8, home x56 | part at loop 77 |

### N created workers sent to one patch, or left to themselves

debug-create-Nw: to P0, -mid to P6, -far to P7, -pN to that patch. contention and reroute: 2, 3 and 4 workers on one patch. clean-Nw: N created workers.

| Recording | Base | Launches | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|---|
| `clean-8w-bot` | bottom | 1 | 2200-3299 | 8 | yes | P0 x11, P1 x10, P2 x10, P3 x8, P4 x8, P5 x8, P6 x8, P7 x8, home x76 |  |
| `clean-8w-top` | top | 1 | 2200-3299 | 8 | yes | P0 x11, P1 x10, P2 x10, P3 x8, P4 x8, P5 x9, P6 x8, P7 x9, home x75 |  |
| `clean-24w-bot` | bottom | 1 | 2200-3299 | 24 | yes | P0 x16, P1 x10, P2 x9, P3 x21, P4 x21, P5 x21, P6 x20, P7 x21, home x178 |  |
| `clean-24w-early-seed1-top` | top | 1 | 110-1209 | 24 | yes | P0 x17, P1 x12, P2 x6, P3 x21, P4 x19, P5 x19, P6 x18, P7 x20, home x165 |  |
| `clean-24w-top` | top | 1 | 2200-3299 | 24 | yes | P0 x13, P1 x11, P2 x9, P3 x21, P4 x19, P5 x19, P6 x21, P7 x22, home x176 |  |
| `contention-2w1p-bot` | bottom | 1 | 2200-4399 | 2 | yes | P0 x21, P3 x17, home x38 |  |
| `contention-2w1p-top` | top | 1 | 2200-4399 | 2 | yes | P0 x21, P3 x17, home x38 |  |
| `contention-3w1p-bot` | bottom | 1 | 2200-4399 | 3 | yes | P0 x21, P3 x17, P5 x18, home x56 |  |
| `contention-3w1p-top` | top | 1 | 2200-4399 | 3 | yes | P0 x21, P3 x17, P5 x18, home x56 |  |
| `debug-create-2w-bot` | bottom | 1 | 46-845 | 2 | yes | P0 x8, P3 x6, home x13 |  |
| `debug-create-2w-far-bot` | bottom | 1 | 46-845 | 2 | yes | P4 x6, P7 x7, home x12 |  |
| `debug-create-2w-far-top` | top | 1 | 46-845 | 2 | yes | P2 x6, P7 x7, home x13 |  |
| `debug-create-2w-mid-bot` | bottom | 1 | 46-845 | 2 | yes | P2 x6, P6 x8, home x13 |  |
| `debug-create-2w-mid-top` | top | 1 | 46-845 | 2 | yes | P2 x6, P6 x8, home x13 |  |
| `debug-create-2w-top` | top | 1 | 46-845 | 2 | yes | P0 x8, P3 x6, home x13 |  |
| `debug-create-3w-bot` | bottom | 1 | 46-845 | 3 | yes | P0 x8, P3 x6, P5 x6, home x19 |  |
| `debug-create-3w-far-bot` | bottom | 1 | 46-845 | 3 | yes | P2 x6, P4 x6, P7 x7, home x19 |  |
| `debug-create-3w-far-top` | top | 1 | 46-845 | 3 | yes | P2 x6, P4 x6, P7 x7, home x19 |  |
| `debug-create-3w-mid-bot` | bottom | 1 | 46-845 | 3 | yes | P1 x6, P2 x6, P6 x8, home x20 |  |
| `debug-create-3w-mid-top` | top | 1 | 46-845 | 3 | yes | P1 x6, P2 x6, P6 x8, home x20 |  |
| `debug-create-3w-top` | top | 1 | 46-845 | 3 | yes | P0 x8, P3 x6, P5 x5, home x19 |  |
| `debug-create-4w-bot` | bottom | 1 | 46-845 | 4 | yes | P0 x8, P3 x6, P4 x5, P5 x6, home x25 |  |
| `debug-create-4w-far-bot` | bottom | 1 | 46-845 | 4 | yes | P2 x6, P4 x6, P5 x6, P7 x7, home x25 |  |
| `debug-create-4w-far-top` | top | 1 | 46-845 | 4 | yes | P2 x6, P4 x6, P5 x5, P7 x7, home x25 |  |
| `debug-create-4w-mid-bot` | bottom | 1 | 46-845 | 4 | yes | P1 x6, P2 x6, P4 x5, P6 x8, home x26 |  |
| `debug-create-4w-mid-top` | top | 1 | 46-845 | 4 | yes | P1 x7, P2 x6, P6 x8, P7 x6, home x26 |  |
| `debug-create-4w-p1-bot` | bottom | 1 | 46-845 | 4 | yes | P1 x8, P2 x6, P4 x5, P6 x6, home x26 |  |
| `debug-create-4w-p1-top` | top | 1 | 46-845 | 4 | yes | P1 x8, P2 x6, P4 x5, P6 x6, home x26 |  |
| `debug-create-4w-p2-bot` | bottom | 1 | 46-845 | 4 | yes | P1 x6, P2 x8, P4 x6, P7 x6, home x26 |  |
| `debug-create-4w-p2-top` | top | 1 | 46-845 | 4 | yes | P1 x6, P2 x8, P6 x6, P7 x6, home x26 |  |
| `debug-create-4w-p3-bot` | bottom | 1 | 46-845 | 4 | yes | P0 x7, P3 x8, P4 x5, P5 x6, home x25 |  |
| `debug-create-4w-p3-top` | top | 1 | 46-845 | 4 | yes | P0 x7, P3 x7, P4 x5, P5 x6, home x25 |  |
| `debug-create-4w-p4-bot` | bottom | 1 | 46-725 | 4 | yes | P2 x5, P4 x6, P5 x5, P7 x5, home x20 |  |
| `debug-create-4w-p4-top` | top | 1 | 46-845 | 4 | yes | P2 x6, P4 x7, P5 x5, P7 x6, home x24 |  |
| `debug-create-4w-p5-bot` | bottom | 1 | 46-845 | 4 | yes | P0 x6, P3 x6, P4 x6, P5 x7, home x25 |  |
| `debug-create-4w-p5-top` | top | 1 | 46-845 | 4 | yes | P0 x6, P4 x6, P5 x7, P7 x6, home x25 |  |
| `debug-create-4w-top` | top | 1 | 46-845 | 4 | yes | P0 x8, P3 x6, P4 x5, P5 x5, home x25 |  |
| `debug-create-5w-bot` | bottom | 1 | 46-845 | 5 | yes | P0 x8, P3 x6, P4 x5, P5 x6, P7 x6, home x31 |  |
| `debug-create-5w-far-bot` | bottom | 1 | 46-845 | 5 | yes | P2 x6, P4 x6, P5 x6, P6 x5, P7 x7, home x31 |  |
| `debug-create-5w-far-top` | top | 1 | 46-845 | 5 | yes | P2 x6, P4 x6, P5 x5, P6 x5, P7 x7, home x31 |  |
| `debug-create-5w-mid-bot` | bottom | 1 | 46-845 | 5 | yes | P1 x7, P2 x6, P4 x5, P6 x8, P7 x6, home x32 |  |
| `debug-create-5w-mid-top` | top | 1 | 46-845 | 5 | yes | P1 x7, P2 x6, P4 x5, P6 x8, P7 x6, home x32 |  |
| `debug-create-5w-top` | top | 1 | 46-845 | 5 | yes | P0 x8, P3 x6, P4 x5, P5 x6, P7 x5, home x31 |  |
| `debug-create-6w-bot` | bottom | 1 | 46-845 | 6 | yes | P0 x8, P2 x6, P3 x6, P4 x5, P5 x6, P7 x6, home x37 |  |
| `debug-create-6w-far-bot` | bottom | 1 | 46-845 | 6 | yes | P2 x6, P3 x5, P4 x6, P5 x6, P6 x5, P7 x7, home x37 |  |
| `debug-create-6w-far-top` | top | 1 | 46-845 | 6 | yes | P1 x6, P2 x6, P4 x6, P5 x6, P6 x5, P7 x7, home x38 |  |
| `debug-create-6w-mid-bot` | bottom | 1 | 46-845 | 6 | yes | P1 x7, P2 x6, P4 x5, P5 x5, P6 x8, P7 x6, home x38 |  |
| `debug-create-6w-mid-top` | top | 1 | 46-845 | 6 | yes | P1 x6, P2 x6, P4 x6, P5 x5, P6 x8, P7 x6, home x38 |  |
| `debug-create-6w-top` | top | 1 | 46-845 | 6 | yes | P0 x8, P2 x6, P3 x6, P4 x5, P5 x6, P7 x5, home x37 |  |
| `debug-create-7w-bot` | bottom | 1 | 46-845 | 7 | yes | P0 x8, P2 x6, P3 x6, P4 x5, P5 x6, P6 x5, P7 x6, home x42 |  |
| `debug-create-7w-far-bot` | bottom | 1 | 46-845 | 7 | yes | P0 x6, P2 x6, P3 x6, P4 x6, P5 x6, P6 x5, P7 x7, home x44 |  |
| `debug-create-7w-far-top` | top | 1 | 46-845 | 7 | yes | P1 x6, P2 x6, P3 x5, P4 x6, P5 x6, P6 x5, P7 x7, home x44 |  |
| `debug-create-7w-mid-bot` | bottom | 1 | 46-845 | 7 | yes | P1 x6, P2 x6, P3 x5, P4 x5, P5 x5, P6 x8, P7 x6, home x44 |  |
| `debug-create-7w-mid-top` | top | 1 | 46-845 | 7 | yes | P0 x6, P1 x6, P2 x6, P4 x6, P5 x5, P6 x8, P7 x6, home x44 |  |
| `debug-create-7w-top` | top | 1 | 46-845 | 7 | yes | P0 x8, P1 x6, P2 x6, P3 x6, P4 x5, P5 x6, P7 x6, home x43 |  |
| `debug-create-8w-bot` | bottom | 1 | 46-845 | 8 | yes | P0 x8, P1 x6, P2 x6, P3 x6, P4 x5, P5 x6, P6 x5, P7 x6, home x49 |  |
| `debug-create-8w-far-bot` | bottom | 1 | 46-845 | 8 | yes | P0 x6, P1 x6, P2 x6, P3 x6, P4 x6, P5 x6, P6 x5, P7 x7, home x51 |  |
| `debug-create-8w-far-top` | top | 1 | 46-845 | 8 | yes | P0 x6, P1 x6, P2 x6, P3 x5, P4 x6, P5 x6, P6 x5, P7 x7, home x51 |  |
| `debug-create-8w-mid-bot` | bottom | 1 | 46-845 | 8 | yes | P0 x6, P1 x7, P2 x6, P3 x5, P4 x5, P5 x5, P6 x8, P7 x6, home x50 |  |
| `debug-create-8w-mid-top` | top | 1 | 46-845 | 8 | yes | P0 x6, P1 x6, P2 x6, P3 x5, P4 x5, P5 x5, P6 x8, P7 x6, home x50 |  |
| `debug-create-8w-top` | top | 1 | 46-845 | 8 | yes | P0 x8, P1 x6, P2 x6, P3 x6, P4 x5, P5 x6, P6 x5, P7 x6, home x48 |  |
| `debug-create-36w-bot` | bottom | 1 | 46-845 | 36 | yes | P0 x16, P1 x14, P2 x10, P3 x11, P4 x6, P5 x6, P6 x11, P7 x8, home x119 |  |
| `debug-create-36w-top` | top | 1 | 46-845 | 36 | yes | P0 x14, P1 x12, P2 x8, P3 x12, P4 x4, P5 x5, P6 x8, P7 x12, home x120 |  |
| `dock-slots-5w-p0-bot` | bottom | 1 | 46-545 | 5 | yes | P0 x5, P3 x3, P4 x3, P5 x3, P7 x3, home x16 |  |
| `dock-slots-5w-p0-top` | top | 1 | 46-545 | 5 | yes | P0 x5, P3 x3, P4 x3, P5 x3, P7 x3, home x16 |  |
| `redistrib-path-2w-p0-bot` | bottom | 1 | 46-345 | 2 | yes | P0 x3, P3 x1, home x4 |  |
| `redistrib-path-2w-p0-top` | top | 1 | 46-345 | 2 | yes | P0 x3, P3 x1, home x4 |  |
| `reroute-4w1p-bot` | bottom | 1 | 45-6710 | 4 | yes | P0 x64, P3 x54, P4 x52, P5 x54, home x223 |  |
| `reroute-4w1p-top` | top | 1 | 45-6710 | 4 | yes | P0 x63, P3 x54, P4 x53, P5 x55, home x225 |  |

### Some patches taken first, then N workers to one patch

The name gives the taken patches, the target and N.

| Recording | Base | Launches | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|---|
| `pre-p0p2-to-p1-4w-bot` | bottom | 1 | 544-1043 | 6 | yes | P0 x5, P1 x5, P2 x4, P4 x3, P5 x3, P6 x4, home x26 |  |
| `pre-p0p2-to-p1-4w-top` | top | 1 | 544-1043 | 6 | yes | P0 x5, P1 x5, P2 x4, P4 x3, P6 x4, P7 x4, home x26 |  |
| `pre-p0to3-to-p4-4w-bot` | bottom | 1 | 544-1043 | 8 | yes | P0 x5, P1 x4, P2 x4, P3 x3, P4 x4, P5 x4, P6 x3, P7 x4, home x35 |  |
| `pre-p0to3-to-p4-4w-top` | top | 1 | 544-1043 | 8 | yes | P0 x5, P1 x5, P2 x4, P3 x3, P4 x4, P5 x3, P6 x4, P7 x4, home x34 |  |
| `pre-p1x2-to-p0-4w-bot` | bottom | 1 | 544-1043 | 6 | yes | P0 x5, P1 x4, P2 x4, P3 x4, P4 x3, P5 x4, home x25 |  |
| `pre-p1x2-to-p0-4w-top` | top | 1 | 544-1043 | 6 | yes | P0 x5, P1 x5, P2 x4, P3 x4, P4 x3, P5 x3, home x25 |  |
| `pre-p1x2-to-p1-2w-bot` | bottom | 1 | 544-1043 | 4 | yes | P1 x5, P2 x4, P4 x3, P6 x3, home x17 |  |
| `pre-p1x2-to-p1-2w-top` | top | 1 | 544-1043 | 4 | yes | P1 x5, P2 x4, P4 x3, P6 x3, home x16 |  |
| `pre-p2p3-to-p4-4w-bot` | bottom | 1 | 544-1043 | 6 | yes | P0 x4, P2 x4, P3 x3, P4 x4, P5 x4, P7 x4, home x26 |  |
| `pre-p2p3-to-p4-4w-top` | top | 1 | 544-1043 | 6 | yes | P2 x4, P3 x3, P4 x4, P5 x3, P6 x4, P7 x4, home x24 |  |
| `pre-p3x1-to-p1-2w-bot` | bottom | 1 | 544-1043 | 3 | yes | P1 x5, P2 x4, P3 x3, home x14 |  |
| `pre-p3x1-to-p1-2w-top` | top | 1 | 544-1043 | 3 | yes | P1 x5, P2 x4, P3 x3, home x13 |  |
| `pre-p4p5-to-p3-4w-bot` | bottom | 1 | 544-1043 | 6 | yes | P0 x5, P2 x4, P3 x4, P4 x4, P5 x3, P7 x3, home x25 |  |
| `pre-p4p5-to-p3-4w-top` | top | 1 | 544-1043 | 6 | yes | P0 x5, P1 x4, P2 x4, P3 x4, P4 x3, P5 x3, home x25 |  |
| `pre-p5to7-to-p4-4w-bot` | bottom | 1 | 544-1043 | 7 | yes | P0 x4, P2 x4, P3 x4, P4 x4, P5 x3, P6 x3, P7 x4, home x30 |  |
| `pre-p5to7-to-p4-4w-top` | top | 1 | 544-1043 | 7 | yes | P0 x4, P2 x4, P3 x4, P4 x4, P5 x3, P6 x3, P7 x4, home x30 |  |

### Two workers: where does the second go

pick-pI-sS-baseN: patch I, start spot S. One leave per launch.

| Recording | Base | Launches | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|---|
| `pick-p0-s0-bot` | bottom | 2 | 46-195 | 2 | yes | P0 x4, home x4 | equal |
| `pick-p0-s0-top` | top | 2 | 46-195 | 2 | yes | P0 x4, home x4 | equal |
| `pick-p0-s1-bot` | bottom | 2 | 46-195 | 2 | yes | P0 x4, home x4 | equal |
| `pick-p0-s1-top` | top | 2 | 46-195 | 2 | yes | P0 x4, home x2 | equal |
| `pick-p0-s2-bot` | bottom | 2 | 46-195 | 2 | yes | P0 x4, home x4 | equal |
| `pick-p0-s2-top` | top | 2 | 46-195 | 2 | yes | P0 x4, home x4 | part at loop 75 |
| `pick-p1-s0-bot` | bottom | 2 | 46-195 | 2 | yes | P1 x4, home x4 | equal |
| `pick-p1-s0-top` | top | 2 | 46-195 | 2 | yes | P1 x4, home x4 | equal |
| `pick-p1-s1-bot` | bottom | 2 | 46-195 | 2 | yes | P1 x4, home x4 | equal |
| `pick-p1-s1-top` | top | 2 | 46-195 | 2 | yes | P1 x4, P2 x2, home x4 | equal |
| `pick-p1-s2-bot` | bottom | 2 | 46-195 | 2 | yes | P1 x4, home x4 | equal |
| `pick-p1-s2-top` | top | 2 | 46-195 | 2 | yes | P1 x4, home x4 | equal |
| `pick-p2-s0-bot` | bottom | 2 | 46-195 | 2 | yes | P2 x4, home x4 | part at loop 75 |
| `pick-p2-s0-top` | top | 2 | 46-195 | 2 | yes | P2 x4, home x4 | equal |
| `pick-p2-s1-bot` | bottom | 2 | 46-195 | 2 | yes | P1 x2, P2 x4, home x4 | equal |
| `pick-p2-s1-top` | top | 2 | 46-195 | 2 | yes | P1 x2, P2 x4, home x4 | equal |
| `pick-p2-s2-bot` | bottom | 2 | 46-195 | 2 | yes | P2 x4, home x4 | equal |
| `pick-p2-s2-top` | top | 2 | 46-195 | 2 | yes | P2 x4, home x4 | equal |
| `pick-p3-s0-bot` | bottom | 2 | 46-195 | 2 | yes | P3 x4, home x4 | equal |
| `pick-p3-s0-top` | top | 2 | 46-195 | 2 | yes | P3 x2, home x4 | equal |
| `pick-p3-s1-bot` | bottom | 2 | 46-195 | 2 | yes | P3 x2, home x4 | equal |
| `pick-p3-s1-top` | top | 2 | 46-195 | 2 | yes | P3 x2, home x4 | equal |
| `pick-p3-s2-bot` | bottom | 2 | 46-195 | 2 | yes | P0 x2, P3 x4, home x4 | part at loop 75 |
| `pick-p3-s2-top` | top | 2 | 46-195 | 2 | yes | P3 x4, home x4 | equal |
| `pick-p4-s0-bot` | bottom | 2 | 46-195 | 2 | yes | P4 x4, home x4 | equal |
| `pick-p4-s0-top` | top | 2 | 46-195 | 2 | yes | P4 x2, home x4 | equal |
| `pick-p4-s1-bot` | bottom | 2 | 46-195 | 2 | yes | P4 x4, home x4 | equal |
| `pick-p4-s1-top` | top | 2 | 46-195 | 2 | yes | P4 x2, home x4 | equal |
| `pick-p4-s2-bot` | bottom | 2 | 46-195 | 2 | yes | P4 x4, home x4 | equal |
| `pick-p4-s2-top` | top | 2 | 46-195 | 2 | yes | P4 x4, home x4 | equal |
| `pick-p5-s0-bot` | bottom | 2 | 46-195 | 2 | yes | P5 x2, home x4 | equal |
| `pick-p5-s0-top` | top | 2 | 46-195 | 2 | yes | P5 x2, home x4 | equal |
| `pick-p5-s1-bot` | bottom | 2 | 46-195 | 2 | yes | P5 x4, home x4 | equal |
| `pick-p5-s1-top` | top | 2 | 46-195 | 2 | yes | P5 x4, home x4 | equal |
| `pick-p5-s2-bot` | bottom | 2 | 46-195 | 2 | yes | P5 x4, home x4 | equal |
| `pick-p5-s2-top` | top | 2 | 46-195 | 2 | yes | P5 x4, home x4 | equal |
| `pick-p6-s0-bot` | bottom | 2 | 46-195 | 2 | yes | P6 x4, home x4 | equal |
| `pick-p6-s0-top` | top | 2 | 46-195 | 2 | yes | P6 x4, home x4 | equal |
| `pick-p6-s1-bot` | bottom | 2 | 46-195 | 2 | yes | P6 x4, home x4 | equal |
| `pick-p6-s1-top` | top | 2 | 46-195 | 2 | yes | P6 x4, home x4 | equal |
| `pick-p6-s2-bot` | bottom | 2 | 46-195 | 2 | yes | P6 x4, home x4 | equal |
| `pick-p6-s2-top` | top | 2 | 46-195 | 2 | yes | P6 x4, home x4 | equal |
| `pick-p7-s0-bot` | bottom | 2 | 46-195 | 2 | yes | P7 x2, home x4 | equal |
| `pick-p7-s0-top` | top | 2 | 46-195 | 2 | yes | P7 x4, home x4 | equal |
| `pick-p7-s1-bot` | bottom | 2 | 46-195 | 2 | yes | P7 x4, home x4 | equal |
| `pick-p7-s1-top` | top | 2 | 46-195 | 2 | yes | P7 x4, home x4 | equal |
| `pick-p7-s2-bot` | bottom | 2 | 46-195 | 2 | yes | P7 x2, home x4 | equal |
| `pick-p7-s2-top` | top | 2 | 46-195 | 2 | yes | P7 x2, home x4 | equal |

### Timed arrival at an occupied dock, other patches empty

A test worker arrives with a chosen number of loops left on the harvest. unq: the occupant found the patch idle. chain: it had queued.

| Recording | Base | Launches | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|---|
| `clean-chain-q10-bot` | bottom | 2 | 46-252 | 3 | yes | P0 x8, home x4 | part at loop 52 |
| `clean-chain-q10-top` | top | 2 | 46-246 | 3 | yes | P0 x7, home x4 | part at loop 238 |
| `clean-chain-q20-bot` | bottom | 2 | 46-242 | 3 | yes | P0 x7, home x4 | part at loop 52 |
| `clean-chain-q20-top` | top | 2 | 46-236 | 3 | yes | P0 x6, home x4 | equal |
| `timed-chain-r24-bot` | bottom | 2 | 46-234 | 3 | yes | P0 x6, home x4 | equal |
| `timed-chain-r24-top` | top | 2 | 46-238 | 3 | yes | P0 x6, home x4 | part at loop 52 |
| `timed-chain-r25-bot` | bottom | 4 | 46-237 | 3 | yes | P0 x12, home x8 | part at loop 52 |
| `timed-chain-r25-top` | top | 4 | 46-237 | 3 | yes | P0 x12, home x8 | part at loop 52 |
| `timed-chain-r26-bot` | bottom | 2 | 46-232 | 3 | yes | P0 x6, home x4 | part at loop 82 |
| `timed-chain-r26-top` | top | 2 | 46-230 | 3 | yes | P0 x6, home x4 | part at loop 52 |
| `timed-chain-r27-bot` | bottom | 2 | 46-235 | 3 | yes | P0 x6, home x4 | part at loop 52 |
| `timed-chain-r27-top` | top | 2 | 46-229 | 3 | yes | P0 x6, home x4 | part at loop 52 |
| `timed-unq-r22-bot` | bottom | 2 | 46-190 | 2 | yes | P0 x4, home x2 | part at loop 52 |
| `timed-unq-r22-top` | top | 2 | 46-188 | 2 | yes | P0 x4, home x2 | equal |
| `timed-unq-r23-bot` | bottom | 2 | 46-189 | 2 | yes | P0 x4, home x2 | part at loop 52 |
| `timed-unq-r23-top` | top | 2 | 46-193 | 2 | yes | P0 x4, home x2 | equal |
| `timed-unq-r24-bot` | bottom | 2 | 46-188 | 2 | yes | P0 x4, home x2 | part at loop 52 |
| `timed-unq-r24-top` | top | 2 | 46-192 | 2 | yes | P0 x4, home x2 | equal |
| `timed-unq-r25-bot` | bottom | 4 | 46-187 | 2 | yes | P0 x5, home x4 | part at loop 52 |
| `timed-unq-r25-top` | top | 4 | 46-191 | 2 | yes | P0 x5, home x4 | part at loop 52 |
| `timed-unq-r26-bot` | bottom | 2 | 46-186 | 2 | yes | P0 x2, home x2 | part at loop 52 |
| `timed-unq-r26-top` | top | 2 | 46-190 | 2 | yes | P0 x2, home x2 | part at loop 52 |

### Timed arrival, other patches taken

As before with a worker on 6 or 7 other patches. q/r: loops left at arrival. ctl and w1: one more worker still walking to the patch.

| Recording | Base | Launches | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|---|
| `ctl-unq-w1-a-bot` | bottom | 2 | 46-198 | 3 | yes | P0 x6, home x2 | part at loop 52 |
| `ctl-unq-w1-a-top` | top | 2 | 46-202 | 3 | yes | P0 x6, home x2 | equal |
| `ctl-unq-w1-b-bot` | bottom | 2 | 46-196 | 3 | yes | P0 x5, home x2 | part at loop 52 |
| `ctl-unq-w1-b-top` | top | 2 | 46-196 | 3 | yes | P0 x5, home x2 | part at loop 52 |
| `ctl-unq-w1-c-bot` | bottom | 2 | 46-198 | 3 | yes | P0 x6, home x2 | part at loop 52 |
| `ctl-unq-w1-c-top` | top | 2 | 46-189 | 3 | yes | P0 x6, home x2 | part at loop 71 |
| `ctl-unq-w1-d-bot` | bottom | 2 | 46-193 | 3 | yes | P0 x4, home x2 | part at loop 52 |
| `ctl-unq-w1-d-top` | top | 2 | 46-184 | 3 | yes | P0 x4, home x2 | equal |
| `fill6-chain-q12-bot` | bottom | 2 | 46-239 | 9 | yes | P0 x8, P1 x4, P2 x4, P3 x4, P4 x4, P5 x4, P6 x4, home x16 | part at loop 47 |
| `fill6-chain-q12-top` | top | 2 | 46-251 | 9 | yes | P0 x8, P1 x4, P2 x4, P3 x4, P4 x4, P5 x4, P6 x4, home x16 | part at loop 47 |
| `fill6-chain-q20-bot` | bottom | 2 | 46-247 | 9 | yes | P0 x6, P1 x4, P2 x4, P3 x4, P4 x4, P5 x4, P6 x4, home x16 | part at loop 47 |
| `fill6-chain-q20-top` | top | 2 | 46-247 | 9 | yes | P0 x6, P1 x4, P2 x4, P3 x4, P4 x4, P5 x4, P6 x4, home x16 | part at loop 47 |
| `fill-chain-a-bot` | bottom | 2 | 46-252 | 10 | yes | P0 x6, P1 x4, P2 x4, P3 x4, P4 x4, P5 x4, P6 x4, P7 x4, home x18 | part at loop 47 |
| `fill-chain-a-top` | top | 2 | 46-244 | 10 | yes | P0 x6, P1 x4, P2 x4, P3 x4, P4 x4, P5 x4, P6 x4, P7 x4, home x18 | part at loop 47 |
| `fill-chain-b-bot` | bottom | 2 | 46-249 | 10 | yes | P0 x7, P1 x4, P2 x4, P3 x4, P4 x4, P5 x4, P6 x4, P7 x4, home x18 | part at loop 47 |
| `fill-chain-b-top` | top | 2 | 46-244 | 10 | yes | P0 x6, P1 x4, P2 x4, P3 x4, P4 x4, P5 x4, P6 x4, P7 x4, home x18 | part at loop 47 |
| `fill-chain-q23-bot` | bottom | 2 | 46-235 | 10 | yes | P0 x6, P1 x4, P2 x4, P3 x4, P4 x4, P5 x4, P6 x4, P7 x4, home x18 | part at loop 47 |
| `fill-chain-q23-top` | top | 2 | 46-233 | 10 | yes | P0 x6, P1 x4, P2 x4, P3 x4, P4 x4, P5 x4, P6 x4, P7 x4, home x18 | part at loop 47 |
| `fill-chain-q24-bot` | bottom | 2 | 46-238 | 10 | yes | P0 x6, P1 x4, P2 x4, P3 x4, P4 x4, P5 x4, P6 x4, P7 x4, home x18 | part at loop 47 |
| `fill-chain-q24-top` | top | 2 | 46-231 | 10 | yes | P0 x6, P1 x4, P2 x4, P3 x4, P4 x4, P5 x4, P6 x4, P7 x4, home x18 | part at loop 47 |
| `fill-chain-q25-bot` | bottom | 4 | 46-242 | 10 | yes | P0 x12, P1 x8, P2 x8, P3 x8, P4 x8, P5 x8, P6 x8, P7 x8, home x36 | part at loop 47 |
| `fill-chain-q25-top` | top | 4 | 46-230 | 10 | yes | P0 x12, P1 x8, P2 x8, P3 x8, P4 x8, P5 x8, P6 x8, P7 x8, home x36 | part at loop 47 |
| `fill-chain-q26-bot` | bottom | 2 | 46-238 | 10 | yes | P0 x6, P1 x4, P2 x4, P3 x4, P4 x4, P5 x4, P6 x4, P7 x4, home x18 | part at loop 47 |
| `fill-chain-q26-top` | top | 2 | 46-227 | 10 | yes | P0 x6, P1 x4, P2 x4, P3 x4, P4 x4, P5 x4, P6 x4, P7 x4, home x18 | part at loop 47 |
| `fill-chain-w1-a-bot` | bottom | 2 | 46-251 | 11 | yes | P0 x7, P1 x4, P2 x4, P3 x4, P4 x4, P5 x4, P6 x4, P7 x4, home x18 | part at loop 47 |
| `fill-chain-w1-a-top` | top | 2 | 46-246 | 11 | yes | P0 x6, P1 x4, P2 x4, P3 x4, P4 x4, P5 x4, P6 x4, P7 x4, home x18 | part at loop 47 |
| `fill-unq-q24-bot` | bottom | 2 | 46-188 | 9 | yes | P0 x4, P1 x4, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x16 | part at loop 47 |
| `fill-unq-q24-top` | top | 2 | 46-192 | 9 | yes | P0 x4, P1 x4, P2 x3, P3 x2, P4 x2, P5 x2, P6 x2, P7 x3, home x16 | part at loop 47 |
| `fill-unq-q25-bot` | bottom | 4 | 46-196 | 9 | yes | P0 x7, P1 x7, P2 x7, P3 x4, P4 x5, P5 x4, P6 x4, P7 x4, home x32 | part at loop 47 |
| `fill-unq-q25-top` | top | 4 | 46-191 | 9 | yes | P0 x7, P1 x7, P2 x7, P3 x4, P4 x4, P5 x4, P6 x4, P7 x4, home x32 | part at loop 47 |
| `fill-unq-q26-bot` | bottom | 2 | 46-183 | 9 | yes | P0 x2, P1 x2, P2 x3, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x16 | part at loop 47 |
| `fill-unq-q26-top` | top | 2 | 46-183 | 9 | yes | P0 x2, P1 x4, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x16 | part at loop 47 |
| `fill-unq-w1-a-bot` | bottom | 2 | 46-200 | 10 | yes | P0 x6, P1 x4, P2 x4, P3 x3, P4 x3, P5 x2, P6 x2, P7 x4, home x16 | part at loop 47 |
| `fill-unq-w1-a-top` | top | 2 | 46-194 | 10 | yes | P0 x6, P1 x4, P2 x4, P3 x2, P4 x2, P5 x3, P6 x2, P7 x3, home x16 | part at loop 47 |
| `fill-unq-w1-b-bot` | bottom | 2 | 46-206 | 10 | yes | P0 x6, P1 x4, P2 x4, P3 x2, P4 x4, P5 x3, P6 x3, P7 x3, home x16 | part at loop 47 |
| `fill-unq-w1-b-top` | top | 2 | 46-207 | 10 | yes | P0 x6, P1 x4, P2 x4, P3 x4, P4 x4, P5 x4, P6 x4, P7 x4, home x16 | part at loop 47 |
| `fill-unq-w1-c-bot` | bottom | 2 | 46-193 | 10 | yes | P0 x6, P1 x4, P2 x4, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x16 | part at loop 47 |
| `fill-unq-w1-c-top` | top | 2 | 46-205 | 10 | yes | P0 x6, P1 x4, P2 x4, P3 x2, P4 x3, P5 x3, P6 x3, P7 x2, home x16 | part at loop 47 |
| `fill-unq-w1-d-bot` | bottom | 2 | 46-194 | 10 | yes | P0 x4, P1 x3, P2 x3, P3 x2, P4 x3, P5 x2, P6 x2, P7 x2, home x16 | part at loop 47 |
| `fill-unq-w1-d-top` | top | 2 | 46-199 | 10 | yes | P0 x4, P1 x4, P2 x3, P3 x3, P4 x3, P5 x2, P6 x2, P7 x3, home x16 | part at loop 47 |
| `fill-unq-w1-e-bot` | bottom | 2 | 46-193 | 10 | yes | P0 x4, P1 x4, P2 x3, P3 x2, P4 x3, P5 x2, P6 x2, P7 x2, home x16 | part at loop 47 |
| `fill-unq-w1-e-top` | top | 2 | 46-189 | 10 | yes | P0 x4, P1 x2, P2 x3, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x16 | part at loop 47 |
| `fill-unq-w2-a-bot` | bottom | 2 | 46-206 | 11 | yes | P0 x6, P1 x4, P2 x4, P3 x2, P4 x3, P5 x3, P6 x3, P7 x3, home x16 | part at loop 47 |
| `fill-unq-w2-a-top` | top | 2 | 46-206 | 11 | yes | P0 x6, P1 x4, P2 x4, P3 x2, P4 x3, P5 x3, P6 x4, P7 x3, home x16 | part at loop 47 |
| `fill-unq-w2-b-bot` | bottom | 2 | 46-200 | 11 | yes | P0 x6, P1 x4, P2 x3, P3 x2, P4 x3, P5 x2, P6 x3, P7 x3, home x16 | part at loop 47 |
| `fill-unq-w2-b-top` | top | 2 | 46-193 | 11 | yes | P0 x6, P1 x4, P2 x4, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x16 | part at loop 47 |
| `fill-unq-w2-c-bot` | bottom | 2 | 46-199 | 11 | yes | P0 x4, P1 x4, P2 x3, P3 x3, P4 x3, P5 x3, P6 x2, P7 x2, home x16 | part at loop 47 |
| `fill-unq-w2-c-top` | top | 2 | 46-187 | 11 | yes | P0 x4, P1 x3, P2 x3, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x16 | part at loop 47 |
| `fill-unq-w2-d-bot` | bottom | 2 | 46-181 | 11 | yes | P0 x4, P1 x2, P2 x2, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x15 | part at loop 47 |
| `fill-unq-w2-d-top` | top | 2 | 46-188 | 11 | yes | P0 x4, P1 x4, P2 x3, P3 x2, P4 x2, P5 x2, P6 x2, P7 x2, home x16 | part at loop 47 |

### The stay-or-leave limit at 24, 25 and 26 loops

Single launches at the limit. fix and p3chain: same start tile for every role on every launch. aband: a patch mined and then left. four: four workers. cal-p3: walk times only.

| Recording | Base | Launches | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|---|
| `aband-chain-q12-bot` | bottom | 2 | 46-407 | 10 | yes | P0 x8, P1 x8, P2 x7, P3 x8, P4 x6, P5 x6, P6 x5, P7 x2, home x37 | part at loop 47 |
| `aband-chain-q12-top` | top | 2 | 46-408 | 10 | yes | P0 x8, P1 x7, P2 x6, P3 x8, P4 x6, P5 x6, P6 x4, P7 x2, home x36 | part at loop 47 |
| `aband-chain-q20-bot` | bottom | 2 | 46-399 | 10 | yes | P0 x7, P1 x7, P2 x6, P3 x6, P4 x6, P5 x6, P6 x4, P7 x2, home x35 | part at loop 47 |
| `aband-chain-q20-top` | top | 2 | 46-404 | 10 | yes | P0 x6, P1 x6, P2 x7, P3 x7, P4 x6, P5 x6, P6 x5, P7 x2, home x36 | part at loop 47 |
| `cal-p3-a-bot` | bottom | 2 | 46-192 | 11 | yes | P3 x7, home x4 | part at loop 52 |
| `cal-p3-a-top` | top | 2 | 46-204 | 11 | yes | P3 x6, home x4 | part at loop 52 |
| `fix-p0-q25-bot` | bottom | 4 | 46-270 | 11 | yes | P0 x16, P1 x8, P2 x8, P3 x4, P4 x8, P5 x8, P6 x8, P7 x8, home x48 | part at loop 191 |
| `fix-p0-q25-top` | top | 4 | 46-276 | 11 | yes | P0 x14, P1 x8, P2 x8, P3 x6, P4 x8, P5 x8, P6 x8, P7 x8, home x48 | part at loop 197 |
| `fix-p3-q24-bot` | bottom | 2 | 46-276 | 11 | yes | P0 x4, P1 x4, P2 x4, P3 x10, P4 x4, P5 x4, P6 x4, P7 x4, home x26 | equal |
| `fix-p3-q24-top` | top | 2 | 46-282 | 11 | yes | P0 x4, P1 x4, P2 x4, P3 x12, P4 x4, P5 x4, P6 x4, P7 x4, home x26 | equal |
| `fix-p3-q25-bot` | bottom | 4 | 46-275 | 11 | yes | P0 x8, P1 x8, P2 x8, P3 x20, P4 x8, P5 x8, P6 x8, P7 x8, home x52 | part at loop 196 |
| `fix-p3-q25-top` | top | 4 | 46-281 | 11 | yes | P0 x8, P1 x8, P2 x8, P3 x23, P4 x8, P5 x8, P6 x8, P7 x8, home x52 | part at loop 202 |
| `fix-p3-q26-bot` | bottom | 2 | 46-274 | 11 | yes | P0 x4, P1 x4, P2 x4, P3 x10, P4 x4, P5 x4, P6 x4, P7 x4, home x26 | equal |
| `fix-p3-q26-top` | top | 2 | 46-280 | 11 | yes | P0 x4, P1 x4, P2 x4, P3 x10, P4 x4, P5 x4, P6 x4, P7 x4, home x26 | equal |
| `fixunq-p3-q25-bot` | bottom | 4 | 46-183 | 9 | yes | P0 x4, P1 x4, P2 x8, P3 x5, P4 x4, P5 x4, P6 x4, P7 x4, home x32 | part at loop 104 |
| `fixunq-p3-q25-top` | top | 4 | 46-189 | 9 | yes | P0 x8, P1 x8, P2 x8, P3 x6, P4 x4, P5 x4, P6 x4, P7 x4, home x32 | part at loop 110 |
| `four-p3-q20-bot` | bottom | 2 | 46-296 | 11 | yes | P0 x5, P1 x4, P2 x4, P3 x11, P4 x4, P5 x4, P6 x4, P7 x4, home x34 | part at loop 47 |
| `four-p3-q20-top` | top | 2 | 46-296 | 11 | yes | P0 x6, P1 x4, P2 x5, P3 x12, P4 x4, P5 x4, P6 x4, P7 x4, home x29 | part at loop 47 |
| `four-p3-q21-bot` | bottom | 2 | 46-290 | 11 | yes | P0 x4, P1 x6, P2 x4, P3 x10, P4 x4, P5 x4, P6 x4, P7 x4, home x30 | part at loop 47 |
| `four-p3-q21-top` | top | 2 | 46-285 | 11 | yes | P0 x4, P1 x4, P2 x4, P3 x11, P4 x4, P5 x4, P6 x4, P7 x4, home x29 | part at loop 47 |
| `four-p3-q22-bot` | bottom | 2 | 46-294 | 11 | yes | P0 x5, P1 x4, P2 x4, P3 x11, P4 x4, P5 x4, P6 x4, P7 x4, home x26 | part at loop 47 |
| `four-p3-q22-top` | top | 2 | 46-286 | 11 | yes | P0 x4, P1 x5, P2 x4, P3 x10, P4 x4, P5 x4, P6 x4, P7 x4, home x26 | part at loop 47 |
| `p3chain-q25-bot` | bottom | 4 | 46-245 | 10 | yes | P0 x8, P1 x8, P2 x8, P3 x16, P4 x8, P5 x8, P6 x8, P7 x8, home x36 | part at loop 47 |
| `p3chain-q25-top` | top | 4 | 46-240 | 10 | yes | P0 x8, P1 x8, P2 x8, P3 x14, P4 x8, P5 x8, P6 x8, P7 x8, home x36 | part at loop 47 |
| `p3rot-q25-bot` | bottom | 4 | 46-291 | 11 | yes | P0 x9, P1 x9, P2 x8, P3 x23, P4 x8, P5 x8, P6 x8, P7 x8, home x58 | part at loop 47 |
| `p3rot-q25-top` | top | 4 | 46-283 | 11 | yes | P0 x7, P1 x8, P2 x8, P3 x20, P4 x8, P5 x8, P6 x8, P7 x8, home x51 | part at loop 47 |
| `rot-p0-q24-bot` | bottom | 2 | 46-277 | 11 | yes | P0 x8, P1 x4, P2 x4, P3 x2, P4 x4, P5 x4, P6 x4, P7 x4, home x24 | part at loop 47 |
| `rot-p0-q24-top` | top | 2 | 46-284 | 11 | yes | P0 x8, P1 x4, P2 x4, P3 x4, P4 x4, P5 x4, P6 x4, P7 x4, home x26 | part at loop 47 |
| `rot-p0-q25-bot` | bottom | 4 | 46-283 | 11 | yes | P0 x14, P1 x8, P2 x8, P3 x8, P4 x8, P5 x8, P6 x8, P7 x8, home x48 | part at loop 47 |
| `rot-p0-q25-top` | top | 4 | 46-283 | 11 | yes | P0 x15, P1 x8, P2 x8, P3 x8, P4 x8, P5 x8, P6 x8, P7 x8, home x49 | part at loop 47 |
| `rot-p0-q26-bot` | bottom | 2 | 46-287 | 11 | yes | P0 x7, P1 x6, P2 x4, P3 x4, P4 x4, P5 x4, P6 x4, P7 x4, home x26 | part at loop 47 |
| `rot-p0-q26-top` | top | 2 | 46-282 | 11 | yes | P0 x6, P1 x4, P2 x4, P3 x4, P4 x4, P5 x4, P6 x4, P7 x4, home x25 | part at loop 47 |
| `wait-p0-w80-bot` | bottom | 4 | 46-288 | 11 | yes | P0 x15, P1 x8, P2 x8, P3 x8, P4 x8, P5 x8, P6 x8, P7 x8, home x54 | part at loop 47 |
| `wait-p0-w80-top` | top | 4 | 46-284 | 11 | yes | P0 x16, P1 x8, P2 x8, P3 x6, P4 x8, P5 x8, P6 x8, P7 x8, home x50 | part at loop 47 |
| `wait-p0-w86-bot` | bottom | 4 | 46-288 | 11 | yes | P0 x13, P1 x8, P2 x8, P3 x8, P4 x8, P5 x8, P6 x8, P7 x8, home x52 | part at loop 47 |
| `wait-p0-w86-top` | top | 4 | 46-288 | 11 | yes | P0 x14, P1 x8, P2 x8, P3 x8, P4 x8, P5 x8, P6 x8, P7 x8, home x51 | part at loop 47 |
| `wait-p0-w88-bot` | bottom | 4 | 46-288 | 11 | yes | P0 x15, P1 x9, P2 x8, P3 x8, P4 x8, P5 x8, P6 x8, P7 x8, home x51 | part at loop 47 |
| `wait-p0-w88-top` | top | 4 | 46-277 | 11 | yes | P0 x14, P1 x8, P2 x8, P3 x8, P4 x8, P5 x8, P6 x8, P7 x8, home x48 | part at loop 47 |
| `wait-p0-w90-bot` | bottom | 4 | 46-285 | 11 | yes | P0 x16, P1 x8, P2 x8, P3 x6, P4 x8, P5 x8, P6 x8, P7 x8, home x50 | part at loop 47 |
| `wait-p0-w90-top` | top | 4 | 46-288 | 11 | yes | P0 x14, P1 x8, P2 x8, P3 x8, P4 x8, P5 x8, P6 x8, P7 x8, home x51 | part at loop 47 |
| `x25-bot` | bottom | 4 | 46-288 | 11 | yes | P0 x16, P1 x8, P2 x8, P3 x7, P4 x8, P5 x8, P6 x8, P7 x8, home x52 | part at loop 47 |
| `x25-top` | top | 4 | 46-284 | 11 | yes | P0 x12, P1 x8, P2 x8, P3 x8, P4 x8, P5 x8, P6 x8, P7 x8, home x50 | part at loop 47 |

### Which patch is picked, many arrivals per launch

A new test worker per arrival, removed after it. Names give the origin patch and base. The rows cover only the time around each arrival. pathdist: SC2's own path distances.

| Recording | Base | Launches | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|---|
| `pathdist-bot` | - | 1 | - | - | - | - | no worker rows |
| `pathdist-top` | - | 1 | - | - | - | - | no worker rows |
| `sweep-c0-bot` | bottom | 1 | 294-10682 | 2 (92) | yes | - | 89 breaks in the loops |
| `sweep-c0-top` | top | 1 | 294-10671 | 2 (92) | yes | - | 89 breaks in the loops |
| `sweep-c1-bot` | bottom | 1 | 319-11465 | 2 (93) | yes | - | 89 breaks in the loops |
| `sweep-c1-top` | top | 1 | 319-11413 | 2 (93) | yes | - | 89 breaks in the loops |
| `sweep-c2-bot` | bottom | 1 | 318-11442 | 2 (94) | yes | - | 101 breaks in the loops |
| `sweep-c2-top` | top | 1 | 318-11432 | 2 (94) | yes | - | 101 breaks in the loops |
| `sweep-c3-bot` | bottom | 1 | 288-9983 | 2 (92) | yes | - | 89 breaks in the loops |
| `sweep-c3-top` | top | 1 | 288-9982 | 2 (92) | yes | - | 89 breaks in the loops |
| `sweep-c4-bot` | bottom | 1 | 284-6288 | 2 (59) | yes | - | 57 breaks in the loops |
| `sweep-c4-top` | top | 1 | 284-6286 | 2 (59) | yes | - | 57 breaks in the loops |
| `sweep-map-p3-p4-bot` | bottom | 1 | 439-21826 | 2 (90) | yes | - | 88 breaks in the loops |
| `sweep-map-p3-p4-top` | top | 1 | 439-21811 | 2 (90) | yes | - | 88 breaks in the loops |
| `sweep-mix2-p3-p4-bot` | bottom | 1 | 441-18672 | 2 (77) | yes | - | same positions as `sweep-mix-p3-p4-bot-a`; 75 breaks in the loops |
| `sweep-mix2-p3-p4-top` | top | 1 | 441-18656 | 2 (77) | yes | - | same positions as `sweep-mix-p3-p4-top-a`; 75 breaks in the loops |
| `sweep-mix-p3-p4-bot` | bottom | 1 | 441-18672 | 2 (77) | yes | - | 75 breaks in the loops |
| `sweep-mix-p3-p4-top` | top | 1 | 441-18656 | 2 (77) | yes | - | 75 breaks in the loops |
| `sweep-pilot-bot` | bottom | 1 | 294-1838 | 2 (16) | yes | - | 14 breaks in the loops |
| `sweep-pilot-top` | top | 1 | 294-1838 | 2 (16) | yes | - | 14 breaks in the loops |
| `sweep-pylon-near-p3-p4-bot` | bottom | 1 | 440-19159 | 2 (79) | yes | - | 77 breaks in the loops |
| `sweep-pylon-near-p3-p4-top` | top | 1 | 440-19142 | 2 (79) | yes | - | 77 breaks in the loops |
| `sweep-pylon-p3-p4-bot` | bottom | 1 | 440-19159 | 2 (79) | yes | - | same positions as `sweep-pylon-near-p3-p4-bot-a`; 77 breaks in the loops |
| `sweep-pylon-p3-p4-top` | top | 1 | 440-19142 | 2 (79) | yes | - | 77 breaks in the loops |
| `sweep-rank-ghost-p3-bot` | bottom | 1 | 317-18185 | 2 (71) | yes | - | 71 breaks in the loops |
| `sweep-rank-ghost-p3-top` | top | 1 | 317-18170 | 2 (71) | yes | - | 71 breaks in the loops |
| `sweep-rank-p0-bot` | bottom | 1 | 281-7545 | 8 (281) | yes | - | 69 breaks in the loops |
| `sweep-rank-p0-top` | top | 1 | 281-7544 | 8 (281) | yes | - | 69 breaks in the loops |
| `sweep-rank-p1-bot` | bottom | 1 | 286-7822 | 8 (281) | yes | - | 69 breaks in the loops |
| `sweep-rank-p1-top` | top | 1 | 286-7822 | 8 (281) | yes | - | 69 breaks in the loops |
| `sweep-rank-p2-bot` | bottom | 1 | 292-7831 | 8 (281) | yes | - | 69 breaks in the loops |
| `sweep-rank-p2-top` | top | 1 | 292-7831 | 8 (281) | yes | - | 69 breaks in the loops |
| `sweep-rank-p3-bot` | bottom | 1 | 317-8833 | 8 (281) | yes | - | 71 breaks in the loops |
| `sweep-rank-p3-top` | top | 1 | 317-8708 | 8 (281) | yes | - | 71 breaks in the loops |
| `sweep-rank-p4-bot` | bottom | 1 | 317-8961 | 8 (281) | yes | - | 69 breaks in the loops |
| `sweep-rank-p4-top` | top | 1 | 317-8937 | 8 (281) | yes | - | 69 breaks in the loops |
| `sweep-rank-p5-bot` | bottom | 1 | 313-8681 | 8 (281) | yes | - | 70 breaks in the loops |
| `sweep-rank-p5-top` | top | 1 | 313-8547 | 8 (281) | yes | - | 70 breaks in the loops |
| `sweep-rank-p6-bot` | bottom | 1 | 318-8919 | 8 (281) | yes | - | 76 breaks in the loops |
| `sweep-rank-p6-top` | top | 1 | 320-8920 | 8 (281) | yes | - | 76 breaks in the loops |
| `sweep-rank-p7-bot` | bottom | 1 | 309-8540 | 8 (281) | yes | - | 69 breaks in the loops |
| `sweep-rank-p7-top` | top | 1 | 311-8560 | 8 (281) | yes | - | 69 breaks in the loops |

### Full mineral lines

Production or a full line. For checks of the finished emulator only. The column Orders says which have order targets.

| Recording | Base | Launches | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|---|
| `first-delivery-timing-bot` | - | 1 | - | - | - | - | no worker rows |
| `first-delivery-timing-top` | - | 1 | - | - | - | - | no worker rows |
| `like-for-like-16w` | bottom | 1 | 1085-2844 | 19 | yes | P0 x31, P1 x30, P2 x21, P3 x21, P4 x37, P5 x22, P6 x21, P7 x24, home x242 | **name says 16 workers** |
| `like-for-like-16w-run2` | top | 1 | 1085-2844 | 19 | yes | P0 x27, P1 x28, P2 x24, P3 x27, P4 x38, P5 x26, P6 x24, P7 x25, home x242 | **name says 16 workers** |
| `like-for-like-24w` | bottom | 1 | 3253-5012 | 30 | yes | P0 x23, P1 x24, P2 x22, P3 x30, P4 x24, P5 x20, P6 x31, P7 x25, home x295 | **name says 24 workers** |
| `like-for-like-24w-run2` | top | 1 | 3253-5012 | 27 | yes | P0 x23, P1 x16, P2 x21, P3 x34, P4 x24, P5 x26, P6 x28, P7 x30, home x296 | **name says 24 workers** |
| `like-for-like-36w` | bottom | 1 | 6505-8264 | 39 | yes | P0 x31, P1 x35, P2 x32, P3 x30, P4 x14, P5 x25, P6 x31, P7 x10, home x300 | **name says 36 workers** |
| `like-for-like-36w-run2` | top | 1 | 6505-8264 | 39 | yes | P0 x27, P1 x29, P2 x33, P3 x31, P4 x29, P5 x21, P6 x27, P7 x32, home x300 | **name says 36 workers** |
| `mineral-4w-bot` | bottom | 1 | 2201-3300 | 4 | yes | P2 x10, P4 x9, P5 x9, P7 x9, home x36 |  |
| `mineral-4w-top` | top | 1 | 2201-3300 | 4 | yes | P2 x10, P4 x9, P5 x8, P7 x9, home x37 |  |
| `mineral-7w-bot` | bottom | 1 | 2201-3300 | 7 | yes | P0 x10, P2 x10, P3 x9, P4 x9, P5 x8, P6 x8, P7 x9, home x62 |  |
| `mineral-7w-top` | top | 1 | 2201-3300 | 7 | yes | P0 x10, P1 x11, P2 x10, P4 x9, P5 x8, P6 x8, P7 x9, home x64 |  |
| `mineral-8w-bot` | bottom | 1 | 2201-3300 | 8 | yes | P0 x10, P1 x11, P2 x10, P3 x9, P4 x9, P5 x8, P6 x8, P7 x9, home x71 |  |
| `mineral-8w-top` | top | 1 | 2201-3300 | 8 | yes | P0 x10, P1 x11, P2 x10, P3 x9, P4 x9, P5 x8, P6 x8, P7 x9, home x73 |  |
| `mineral-12w-bot` | bottom | 1 | 2201-3300 | 12 | yes | P0 x10, P1 x11, P2 x20, P3 x9, P4 x17, P5 x17, P6 x8, P7 x17, home x109 |  |
| `mineral-12w-top` | top | 1 | 2201-3300 | 12 | yes | P0 x10, P1 x11, P2 x20, P3 x9, P4 x17, P5 x18, P6 x8, P7 x18, home x112 |  |
| `mineral-16w-bot` | bottom | 1 | 3301-4400 | 23 | yes | P0 x14, P1 x11, P2 x13, P3 x22, P4 x24, P5 x22, P6 x21, P7 x23, home x179 | **name says 16 workers** |
| `mineral-16w-top` | top | 1 | 3301-4400 | 23 | yes | P0 x16, P1 x15, P2 x10, P3 x22, P4 x23, P5 x22, P6 x24, P7 x23, home x177 | **name says 16 workers** |
| `mineral-24w-bot` | bottom | 1 | 4401-5060 | 30 | yes | P0 x12, P1 x8, P2 x9, P3 x7, P4 x7, P5 x8, P6 x9, P7 x11, home x108 | **name says 24 workers** |
| `mineral-24w-top` | top | 1 | 4401-5060 | 30 | yes | P0 x11, P1 x8, P2 x9, P3 x13, P4 x5, P5 x6, P6 x9, P7 x10, home x108 | **name says 24 workers** |
| `mineral-36w-bot` | bottom | 1 | 6505-6710 | 36 | yes | P0 x4, P1 x2, P2 x2, P3 x2, P4 x1, P5 x2, P6 x4, P7 x3, home x29 |  |
| `mineral-36w-top` | top | 1 | 6505-6710 | 36 | yes | P0 x3, P1 x4, P2 x3, P3 x4, P4 x3, P5 x2, P6 x4, P7 x4, home x29 |  |
| `order-trace-16w-dockface` | top | 1 | 1085-2624 | 21 | yes | P0 x23, P1 x24, P2 x26, P3 x17, P4 x32, P5 x19, P6 x21, P7 x22, home x213 | **name says 16 workers** |
| `production-ramp-36w-bot` | bottom | 1 | 22-6601 | 36 | yes | P0 x101, P1 x98, P2 x97, P3 x109, P4 x98, P5 x101, P6 x93, P7 x92, home x1003 |  |
| `production-ramp-36w-top` | top | 1 | 22-6601 | 36 | yes | P0 x96, P1 x84, P2 x100, P3 x110, P4 x119, P5 x112, P6 x112, P7 x116, home x1009 |  |
| `rebalance-kill1of4-bot` | bottom | 1 | 70-6710 | 4 | yes | P4 x53, P5 x55, P7 x55, home x163 |  |
| `rebalance-kill1of4-top` | top | 1 | 70-6710 | 4 | yes | P4 x54, P5 x52, P7 x55, home x163 |  |
| `sustained-order-16w` | bottom | 1 | 3301-4400 | 23 | yes | P0 x13, P1 x15, P2 x9, P3 x23, P4 x23, P5 x22, P6 x23, P7 x22, home x176 | **name says 16 workers** |

### Not SC2 worker recordings

em-traces is output of the emulator. patch-geometry lists patch positions.

| Recording | Base | Launches | Loops | Workers | Orders | Walks | Note |
|---|---|---|---|---|---|---|---|
| `patch-geometry-torchesaie-bot` | - | 1 | - | - | - | - | no worker rows |
| `patch-geometry-torchesaie-top` | - | 1 | - | - | - | - | no worker rows |

## No evidence: a live enemy

**The 370 files in the folder `live-enemy/` prove nothing, at any loop** (hard gate in `CLAUDE.md`, #899): `opponentRemoved` is false or missing in them. In some of them the enemy changed our workers' ways. No script and no test reads that folder. Never derive, score, confirm or reject a rule on it. The files are kept so that older notes can be followed; every set-up was recorded again without an enemy. `em-traces-24w-torchesaie.json` is output of the emulator, not of SC2.
