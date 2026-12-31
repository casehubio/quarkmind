# How SC2's choice of patch was found (§15b of the physics document until 2026-12-29)

**History. Nothing in this file is a rule, and no count in it is evidence unless its line says "without an enemy".** What SC2 does is in `docs/sc2-physics-constants.md` §0 "Auto-mining contention", counted by `profiler/decision-facts.py`; what failed is in `docs/sc2-dead-ends.md`.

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
| 24 or fewer left stays, 26 or more leaves; 3 workers against none leaves earlier | Holds, with 25 as the limit at the worker's own turn (§0 "Stay or leave") [#928: "3 workers against none" does not hold: 18 leave, 51 stay.] | the same, `ArrivalDecisionTest#emDecisionMatchesSC2ArrivalsWithoutAnEnemy` |
| At exactly 25 the unit list decides | Holds, 140 of 147, in the other 7 no patch is acceptable. It is no rule of its own: the list says whose turn is first | the same |
| Two or more at the dock: always leaves | **Only when another patch has fewer**, at the dock and sent there: 2924 of 2925 | the same |
| The next trip goes to the patch mined last | Holds, 15648 of 15648 | the same |
| A harvest that is broken off keeps nothing | Holds, 20 of 20 | the same |
| Which patch it goes to: nearest by whole number, clear before blocked, not mined just before, scan of the map | Holds in the sweeps, no case against it (2920 choices). Empty dock first: 292 of 293 at its own turn | the same as the first line; where the emulator differs stands in `arrival-differences-noenemy.txt` |
| At one position the pick changes between launches | **Not seen**, 0 of 38 positions (`sweep-mix`) [#928: That is within one game. Between two launches of the top base, `sweep-map` and `sweep-mix`, 23 of 38 differ; bottom base 0 of 38.] | no test |
| Removing a building sets that off | **Top base only**, 11 of 24 removals; bottom base 0 of 24 [#928: Counted by the script today, "a building removed: ...".] | no test |
| SC2's path distance switches between 7.081 and 7.111 | Holds, top base [#928: Counted by the script today, 11 of 24 removals and 0 of 130 other steps.] | no test |
| Dock-face variation, pickup positions, routes round obstacles, place of dropping | Not recorded again [#928: Routes round obstacles were recorded again (`noenemy/*-obstacle-routing-*`). Where workers land and drop is held by `RecordedWalkReplayTest`.] | no test |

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

The 8-probe run gives the same: all 8 dock points lie within 0.003u of the start→centre line, 0.344–0.370u below the footprint edge, spread over x=125.25–125.65. The probes do not converge on one dock point and do not queue behind each other; each walks its own straight line to p0's centre, stops at the footprint edge plus 0.344–0.370u, and is retargeted from that exact point. The two probes arriving on loop +39 swap targets (p4/p7) between runs. **The stop depth is the Minkowski boundary (footprint + probe radius 0.375) crossed in discrete steps.** In all 24 arrivals checked (`group-8w-p0`, `gate1-16w-p0`) the probe is outside 0.375u on the loop before arrival (depth 0.376–0.417) and inside on the arrival loop (0.344–0.373), having moved one decelerating step of 0.010–0.074u. It stops on the first loop it is inside the boundary — the dock point is the first per-loop position on the start→centre line that lies within the Minkowski rectangle, not the exact intersection. The 0.344–0.370u spread is that one-step overshoot, and the 0.353 and 0.365 "dock radius" values at the end of §15b fall inside that range (the p7 value of 0.234 there does not, and is not explained by this). [#928: The outline has round corners, it is no rectangle, and the walk ends on the first loop inside it.]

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
- **Two or more at the dock — #848, all recordings (2026-12-13).** With the corrected arrival definition, an arrival that finds two or more at the dock (counting same-loop arrivals) leaves in 189 of 191 (prior occupant present) across all order-tag recordings — old (`gate1`, `group`, `side`, `repeat`, `pick`, `sustained`: 140 of 142) and controlled (`fill-*`, `ctl-*`, `fix-*`, `four-*`, `p3rot-*`, `cal-*`, `aband-*`: 49 of 49). 3 more arrivals where all occupants are same-loop (1 stay, 2 leave). **The 25-loop gate does not apply:** 60 of the 189 leaves have the harvester (non-same-loop occupant) at ≤24 loops remaining, covering every value from 1 to 24 — leaves at 1 (3), 2 (2), 5 (1), 6 (3), 8 (2), 9 (7), 11 (3), 12 (3), 13 (1), 14 (6), 15 (1), 16 (11), 17 (10), 19 (3), 20 (1), 21 (1), 24 (2). The other 129 leave at ≥25. [#928: False with 24 and 36 workers: SC2 leaves only when another patch has fewer workers, §0 "Stay or leave".]
  - **The 2 stays (prior occupant):** (1) `cal-p3-b` loop 124: 4 at the dock, all 7 other patches either claimed (retargeted walker) or holding 1 worker with 37 lr (>24). No acceptable patch by any definition. Forced stay. (2) `gate1-12w-p0` loop 85: same-loop pair at a dock with one harvester at 33 lr. The exception documented above. One empty unclaimed patch exists at (132.0, 160.5); the other same-loop arrival takes it on loop 86.
  - **18 leaves to patches not acceptable by the one-worker definition:** in every case no acceptable patch (1-worker def) existed — all other patches were claimed, busy, or held a worker with >24 lr. In the original 142: ten go to a claimed patch (every other patch claimed too), one to a single worker with 33 remaining (`sustained-order-16w` loop 3492), one to a worker that arrived on the same loop. In the controlled runs: 6 more of the same kind, all forced. `p3rot-q25-h` loop 203 and `sustained-order-16w` loop 3991 have acceptable patches available but go to a worker with 46 lr — both targets are recently mined, which may interact with the pick at 2+ at dock; only 2 cases.
  - **Forced leaves go to a patch with the fewest workers (#895):** in 15 of 15 leaves the arrival-decision replay classifies as forced (`ArrivalDecisionTest`), SC2 picked a patch with the fewest workers on it; in 8 of them the counts differed between patches (`gate1-12w-p0`, `gate1-16w-p0`), in the other 7 they were equal.
  - **Never to a busier patch (withdrawn 2026-12-29, see the dead ends):** 189 of 189 leaves go to a patch with fewer total workers (at dock + walking + carrying) than the arrival patch. 0 to a patch with the same number. 0 to a busier patch. Consistent with the global observation (374 of 374 all retargets).
  - **The rule at 2+ at dock, as far as the recordings show:** an arrival at a dock with two or more other workers always leaves, using the standard pick rules, regardless of the harvester's loops remaining. **(Corrected 2026-12-28: only with up to 17 workers on the map.)** When no patch meets the one-worker acceptability definition, it goes to the best available anyway (closest less-busy patch). The only exception is the same-loop pair case at gate1-12w-p0 loop 85. [#928: Not so, also with few workers: it leaves only when another patch has fewer. It goes to the patch with the fewest at the dock and sent there, then to the nearest.]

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

- **With a third worker tied to the patch the arrival leaves at 13, 14 and 20 loops left.** "24 or fewer → stays" is therefore not the whole rule. In these runs p0 has three workers counting the arrival (A, B, T) and the patch moved to has none. [#928: No rule: without an enemy the same set-ups also stay, 18 leaves and 51 stays in this state (#902).]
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
- **What the reading above still rests on.** That the list order is the order in which SC2 handles units within a loop is an inference: it explains why one extra loop goes with being listed first, and all four corners (24 and 25 listed first, 25 and 26 listed second) agree with it, but the API shows nothing of SC2's internals. A direct check not yet recorded: two probes reaching an empty dock on the same loop (one stays and one leaves in 13 of 13 pairs in the old recordings) with the list recorded — whether the one listed first is the one that stays. None of the 32 recordings with the list contains such a pair. [#928: Recorded since: 7175 of 7196 decisions without an enemy fit the list as the order of work. Of 19 pairs that reached an empty dock on one loop, in 18 the one listed first stays; the 19th stood there already.]
- **Answered 2026-12-29:** a fixed `random_seed` repeats the list order on every loop, and how the list changes from loop to loop is known (§1b, #857).
- **For the emulator (decided: it always leaves at exactly 25):** at exactly 25 SC2's outcome depends on an order that the recordings do not let anyone predict from positions or timing, so one SC2 run cannot be matched arrival for arrival there. In the old recordings 4 of the 416 one-occupant arrivals are at exactly 25. [#928: Not so any more: the emulator has one limit, 25 or fewer as seen at the worker's own turn, so at 25 it leaves or stays by its order.]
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

- **At 24 or fewer loops left the arrival stays, unless its own patch has 3 workers counting itself and some patch has none; then it leaves to that patch** (6 clean leaves, to the patch with none each time; 27 stays otherwise). [#928: No rule. Without an enemy SC2 leaves 18 times in this state and stays 51 times, §0 "Stay or leave", #902.]
- **It is not a difference of 3**: 4 against 1 stays (3 runs). This replaces the "3 fewer workers" wording used in the fourth pass.
- **"None" means no worker tied to the patch now; a patch that was mined earlier and then left counts as none** (sixth pass, `aband-chain-q20`, `-q12`: the p7 miner harvests once (900 → 895), on delivering is given a gather command to another patch at loop 162, nobody else targets p7; about 150 loops later the arrival at p0 — 3 workers, 20 and 12 loops left — leaves to p7). `aband-chain-q20b` also leaves to p7, but there the p0 occupant is a pre-placed miner that moved itself to p0 and B had moved away, so it is a third consistent case rather than a repeat.
- Not recorded: 3 against none where the patch with none is not acceptable (its dock busy cannot happen with none tied; claimed by a retargeted worker can).
- **A worker on its first walk to a patch does not count for it** (3 stays at 2-plus-a-walker against unused patches; had the walker counted these would be 3 against 0). A worker that has mined the patch and is carrying back or walking back to it does count. [#928: It does not part the cases: a third worker that had mined at the patch before is there in all 18 leaves and in 14 stays.]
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

Definitions: position = the worker's on the arrival loop (first loop within 0.375u of the 2×1 footprint; the new order target shows on the next loop). Line = straight segment from that position to the candidate patch's centre. A line is *blocked* when it enters another patch's 2×1 footprint and comes back out onto open ground before reaching the candidate; the footprint is the bare 2×1, not grown by the worker's radius, and its edge counts as part of the patch. [#928: The footprint of the worker's own patch blocks too. Without that 460 of 2920 picks are wrong, with it 266.]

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
4. **A blocked patch is ranked by a number that SC2 changes during the game, so its rank cannot be computed from positions.** (Counted again without an enemy this is so on the top base only; the bottom base is open, see §0 "Auto-mining contention".) [#928: Counted without an enemy: 24 of 71 ranks on the top base contradict a fixed one, 23 of them between two launches and 1 within a game with a building.]
   - It counts as at least the next whole number above its straight distance (none of the 158 cases where a blocked patch was taken before a clear one needs less), which is why a clear patch in the same whole number wins (step 3 above). Examples: p4 from p3 (top) at 3.64–3.82 counts as 6 in `sweep-rank-p3-top` but as 5 or less at 3.63–3.72 in most arrivals of `sweep-mix-p3-p4-top`; p7 from p1 (top) counts as 5 at 3.31–4.05, 6 at 4.39–4.78 and 7 or 8 at 4.95; p7 from p2 (top) counts as 4 at 2.67–3.05.
   - Not a separate tier after the clear patches: blocked patches rank between clear ones. Not a fixed addition: p4 from p3 needs +2.36 or more at (126.548, 165.648), p7 from p1 less than +2.0 at (129.652, 159.680). Not a whole-number step: +3 for the first, +1 for the second.
   - Not the way round the other patches: with footprints grown by 0 to 0.75 and the best single addition, 33 of 1,158 comparisons fail at best (every comparison with at least one blocked patch, first position of each run left out). Not SC2's own queried path distance to any of ten points round the patch plus a constant: 18 failures at best, with only 413 of those comparisons usable. These additions were fitted; **not findings, must not be implemented**.
   - **At one identical position the pick changes during a game.** Of 38 arrivals repeated at the same position to the last digit, 15 in `sweep-mix-p3-p4-top` and 12 in `sweep-mix2-p3-p4-top` pick p4 once and p2 once. The picks come in blocks: in the first game p4 for 2 arrivals, p2 for 4, p4 for 41, p2 for 1, p4 for 18, p2 for 10. The clear patch p2 does not move (6.07 to 6.15 throughout), so it is p4's number that crosses 6. [#928: Not seen without an enemy: 0 of 38 positions in each of the four `sweep-mix` files. Between the launches `sweep-map` and `sweep-mix` of the top base 23 of 38 common positions differ.]
   - **Removing a building often sets it off.** With a pylon added and removed every three arrivals at one position, the pick flipped on 13 of 24 removals, 1 of 26 additions and 6 of 104 other steps (two runs; removal against the rest, p = 4e-8). The pylon was asked for 18.5 and 6.6 cells from the arrival point, on no worker's path. At the same steps in the two games without a pylon the pick flipped 3 times in 24 (against 13 of 24, p = 0.0025, though those games used several positions). Shown for a pylon killed by debug command, at two spots, for one arrival position. Flips without a pylon of ours also occur, one of them between loops 698 and 939 in all four of these games. What causes those is not known. The opponent was alive in these recordings. Without one it happens on the top base only (11 of 24 removals, 0 of 26 additions, 2 of 104 other steps) and never on the bottom base.
   - SC2's path distance to a point east of p7 from a fixed start also switches between two values (7.081 and 7.111) during these games, and on 10 of 24 pylon removals against 7 of 130 other steps in the pylon games, sometimes on the same arrival as the pick (4 of 5 pick flips in the first game, 2 of 6 in the second). The two are related but one does not predict the other.
   - Reading (inferred): SC2 ranks by the length of a path through its own map of walkable space, which for a clear line is the straight distance. It rebuilds that map when a building goes away, and the rebuilt map can give a blocked patch a slightly different length. (Adding the near pylon changed SC2's queried distances as well, but flipped the pick only once in 26.) The map is not available through the API.
   - It matters when a blocked patch competes with a farther one near a whole number. Of 567 leaves in the old and controlled recordings, 55 depend on a blocked patch at all.
5. **Remaining single leaves:** `fix-p0-q25-b` loop 220 (p5 over p0) is still not explained. `side-5w-p6` loop 83 (p4 over a nearer blocked p7) matches what the ranking run at p6 bottom shows at its first position only, and is consistent with item 4. [#928: The first is explained: the unit list decides, `SeenAtItsTurnTest`.]

Smallest recordings for what is left: the memory length, one launch per base with `-Dpick.holdoffset` stepped so that the nearest patch was mined 150 to 190 loops earlier; the tie order on another map, one ranking launch per base.

**Finding 3 — Retargets chain dock to dock.** A retargeted worker walks to the new patch's dock; if it is retargeted again, that also happens at that dock. Observed chains within one trip (order targets): `p0>p4>p0>p5>p0>p3>p1` (6 hops), `p0>p5>p0>p2>p0`, `p2>p1>p6>p1`, `p3>p5>p4>p5`, `p0>p3>p5>p4>p3`. Chains can return to a patch already visited in the same trip. [#928: Without an enemy up to 12 changes in one trip: `clean-24w-bot-a`, from loop 2618.]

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

**Open — what is still to find in SC2:** (1) `sustained-order-16w` loop 3640 and `fix-p0-q25-b` loop 220 (#855); (2) the exact length of the recently-mined memory, at least 93 loops ("151 to 189" was counted with a live enemy), and the tie order on another map (#854); (3) which random numbers toss the coin for the unit list (§1b, #857). (4) how much a blocked line counts on the bottom base, where nothing contradicts a fixed amount (#925). Not open: on the top base the rank of a patch with a blocked line cannot be computed from positions ("Target pick", eleventh pass) — the EM uses `floor(d)+1`, which is the measured lower bound (100 of 714 wrong picks). **Answered:** #848 (2+ at dock always leaves, no threshold — 189 of 191 with prior occupant, 2 stays explained). [#928: Of (1) nothing is left: loop 3640 was recorded with a live enemy, loop 220 is explained by the unit list. The answer given here to #848, that two or more at the dock always means leaving, is wrong. What is open today stands in §0 "Auto-mining contention".]

**Data files** (in `quarkmind-sc2/src/test/resources/profiler/`; they had a live enemy and are no evidence, except `sustained-order-16w` and `order-trace-16w-dockface`. Most were made again on both bases as `profiler/noenemy/<set-up>-<top or bot>-<letter>-run1.json`; `pathdist-top` was not): `gate1-{2,3,4,5,8,9,12,16}w-p0`, `gate1-8w-p0-long`, `group-{5,8}w-p0`, `side-{3,5,7,8}w-p{0..7}`, `sustained-order-16w`, `repeat-8w-p0-{a..e}` (repeatability), `pick-p{0..7}-s{0,1,2}-{top,bot}{n}` (single retargeting probe), `interrupt-{-1,10,25,40}-regather` and `interrupt-25-return` (interrupted harvest), `sweep-pilot` and `sweep-c{0..4}-{top,bot}` (target pick, dock-position sweeps), `sweep-rank-p{0..7}-{top,bot}`, `sweep-rank-ghost-p3-top`, `sweep-map-p3-p4-top`, `sweep-mix-p3-p4-top`, `sweep-mix2-p3-p4-top`, `sweep-pylon-p3-p4-top`, `sweep-pylon-near-p3-p4-top` (target pick, eleventh pass), `pathdist-top` (SC2's own path distances), `order-trace-16w-dockface` (recorded for the dock-face investigation, #876; its evidence is in `sustained-order-16w`, see there). Recorders: `DockPickSweepProfilerTest`, `PathingDistanceProfilerTest`, `HarvestGatherOrderTraceProfilerTest` (with `-Dtrace.spawnDx/-Dtrace.spawnDy`), `GroupHarvestGatherOrderTraceProfilerTest`, `SustainedMiningOrderTraceProfilerTest`, `HarvestInterruptProfilerTest`. The start base is not fixed between SC2 launches — check `thPosition` (y≈159.5 top, y≈48.5 bottom) before comparing runs. [#928: `pathdist` was made again too: `noenemy/pathdist-top-a-run1.json` and `pathdist-bot-a-run1.json`.]

### The reroute target that was thrown away (#841, 2026-12-14; counted with a live enemy, no evidence)

Branch `issue-841-reroute-timing-calib-mod-sat`, commits c226a56d to b81bc3e7.

- **The fault in the emulator of the time.** `evaluateArrival` worked out a target patch with the sort emptyDock > notRM > wholeDistance > mapScan. The caller threw it away and took the nearest patch by distance. Workers bounced between busy patches: 290 reroutes at 2.0 workers per patch.
- **`recentlyMined` and `claimed`** were hard-coded false.
- **The fix.** #875 wired all three (794e3555 on that branch, on main as 1bb1fab93). The emulator does it today in another form: §0 "Auto-mining contention" and `decision-facts.py`.
- **"829 of 829 arrivals follow the sort"** was counted on sweep recordings with a live enemy, and so was "of 1030 disagreements in ArrivalDecisionTest, 897 come from the test, which cannot see recently mined patches". Neither number is evidence.
- **`boundPatch`**, by which a worker on its way home counts at the patch it mined last, came to main two days later in 059128e47 (#879) under another name; today it is `belong` in `ArrivalDecisionTest`.
- **The analysis of the wrong patches** (c226a56d9, 9659d6d42) is on main since 2026-12-31 as `ArrivalDecisionTest#wrongPatchesByWhatTheyDifferIn`, written for today's emulator and for recordings without an enemy.

**The notes of 2026-12-14, word for word** (commits 6b18d50ec, 92d050353, 05569081e and b81bc3e75, on main since 2026-12-31, #942). Every number of SC2 in them was counted with a live enemy and is no evidence; the emulator is that of the day; the phase lengths were settled later (physics document §0).

- **Reroute target selection bug (#841 investigation).** `evaluateArrival` computes a SC2-matching target (`targetPatchIndex`) using the validated sort (emptyDock > notRM > wholeDistance > mapScan), but the calling code (lines 823–832) discards it and picks the nearest patch by raw distance. This creates a "pinball" effect — workers bounce between nearby busy patches, 290 reroutes at 2.0 w/p (36% switch rate) vs SC2's 12%. Using evaluateArrival's target drops reroutes to 6 (<1%) because `buildPatchInfos` hardcodes `recentlyMined = false` and `claimed = false`, so evaluateArrival's sort degenerates to `emptyDock > distance > mapScan` with no spreading force. At 2.0 w/p on TorchesAIE: EM walks 2.98u vs SC2 3.40u (−12.4%), distribution [2,2,3,1,2,2,2,2] with p-2 as a black hole. Fix requires: (1) track recentlyMined (~170 loops, #854) and claimed in buildPatchInfos, (2) wire evaluateArrival's targetPatchIndex into the reroute code, (3) verify switch rate.
- **ArrivalDecisionTest pick accuracy is 63% (1780/2810) but 897 of 1030 disagreements are test harness artifacts.** Sweep recordings don't capture FINISHING observations, so the test can't see recently-mined state from prior trials. The 133 non-sweep disagreements are the real signal.

#### Root cause (#841 investigation, 2026-12-14)

Three linked bugs drive the −12.4% walk distance gap at 2.0 w/p on TorchesAIE:

1. **Reroute target discarded** (WorkerSimulation lines 823–832): `evaluateArrival()` computes SC2-matching `targetPatchIndex` using the validated sort (emptyDock > notRM > wholeDistance > mapScan), but calling code discards it and picks nearest patch by raw distance. Creates pinball rerouting — 290 reroutes at 2.0 w/p (36% switch rate) vs SC2's 12%.

2. **recentlyMined hardcoded false** (`buildPatchInfos` line 1182): EM never tracks which patches were mined in the last ~170 loops. The spreading force that drives SC2's 12% switch rate never fires.

3. **claimed hardcoded false** (same line): In-flight retargeted workers walking toward a patch are invisible to the acceptable-patch check.

**Sort order is correct.** 829 of 829 controlled sweep arrivals validated `emptyDock > notRM > wholeDistance > mapScan`. The 1030 pick disagreements in ArrivalDecisionTest are 87% test harness artifacts (sweep FINISHING observations not recorded — test can't reconstruct recentlyMined state from prior trials).

#### Current accuracy

| w/p | Workers | EM walk | SC2 baseline | Delta | Notes |
|-----|---------|---------|-------------|-------|-------|
| 1.0 | 8 | 2.84u | 2.92u* | -2.5%* | *Baseline inflated by SC2's uneven 6/8 distribution |
| 2.0 | 16 | 2.98u | 3.40u | -12.4% | Root cause known — #875 |
| 3.0 | 24 | 3.62u | 3.66u | -1.1% | Same root cause — may resolve with #875 |
| 4.5 | 36 | 4.01u | 3.43u | +16.8% | p-2 black hole from nearest-distance reroute |

#### Implementation order

```
#841 (investigation — done on branch)
  → #875 Wire evaluateArrival target + track recentlyMined/claimed (S/Med)
    → #876 Analyze 133 non-sweep disagreements + verify switch rate (S/Low)
      → #844 Re-measure 3.0 w/p — same root cause, may already be fixed (S/Low)
```

#### Possibly stale issues

- **#874** (evaluateArrival 2+ dock heuristic) — the 897 `twoStayDisagree` from like-for-like recordings may be a PatchInfo reconstruction artifact (same class as the 897 sweep pick disagreements). Re-evaluate after #875.
- **#844** — numbers in description are pre-#867. TorchesAIE 3.0 w/p is now −1.1%, not −3.8%.

#### #875 results (2026-12-14)

**Committed:** `794e3555` — recentlyMined, claimed, targetPatchIndex wired.

Pinball eliminated (342 → 6-10 reroutes at 2.0 w/p). ArrivalDecisionTest passes. Three walk distance tests fail — reroute trigger rate too low (workers arrive when minerLr < 25).

**Post-fix accuracy (TorchesAIE, stabilized):**

| w/p | Workers | EM walk | SC2 baseline | Delta | Reroutes | Distribution |
|-----|---------|---------|-------------|-------|----------|-------------|
| 1.0 | 8 | 2.85u | 2.92u | -2.5% | 0 | [1,1,1,1,1,1,1,1] |
| 2.0 | 16 | 2.85u | 3.40u | -16.2% | 6 | [2,2,2,2,2,2,2,2] |
| 3.0 | 24 | 4.68u | 3.66u | +27.6% | 1807 | [4,4,4,1,4,4,2,1] |
| 4.5 | 36 | 4.24u | 3.43u | +23.7% | 10182 | [6,6,6,4,5,3,3,3] |

**Why only 6 reroutes at 2.0 w/p:** EM's deterministic timing. With approach=20, mining=22, postPickup=7, total at-dock=49 loops. Workers alternate every ~80 loops (half of ~159 round trip). Worker B arrives ~25 loops after A starts mining → minerLr = 42 - 25 = 17 < 25. The 1-at-dock trigger never fires in steady state. SC2's natural timing variance (acceleration, paths) drifts workers into the lr >= 25 window.

#### #876 — first check: harvest duration constant

**CRITICAL LEAD:** The EM uses miningDuration=22 loops + postPickup=7 loops (29 loops of dock time before departure). SC2 recordings show 45-loop harvest + 8-loop pause (53 loops total). If the EM's 22-loop mining duration is Normal-speed (16 loops/s) instead of Faster-speed (22.4 loops/s), the unit conversion error alone explains the trigger rate gap: at 45 loops mining, minerLr on arrival would be ~37 (>= 25), triggering the reroute. Check `miningDurationLoops=22` and `postPickupLoops=7` against measured SC2 Faster-speed harvest data.

*The lead was wrong, as the next note says:*

#### #876 — phase offset investigation

**Constants verified correct.** PhysicsConfigLoaderTest confirms runtime values: approach=23, mining=22, post-pickup=8, total at-dock=53. `@WithDefault` annotations were stale (20/7) but harmless — SmallRye loads application.properties from classpath. Defaults synced to 23.0/8.0 for consistency.

**Why only 6 reroutes at 2.0 w/p:** Not wrong constants. Workers arrive at arbitrary phase offsets relative to the patch's existing miner. After initial spreading reroutes, a worker bouncing from a close patch (~140-loop round trip) to a far patch (~170-loop round trip) arrives at an arbitrary offset — not half the period. Whether it hits the minerLr >= 25 window depends on this offset.

**First check:** Dump the phase offset distribution `(arrivalLoopB - arrivalLoopA) mod roundTrip` at 2.0 w/p in SC2 recordings vs EM. This histogram reveals whether SC2's 12% switch rate comes from initial arrival phase offsets (workers landing within 0-20 loops behind an active miner) or from per-trip duration variance (deceleration/turn loops).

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
- **Hop 2** fires at p48's south Minkowski boundary (y = 48.0 − 0.5 − 0.375 = 47.125; observed at y = 47.63-47.64 on p48's rounded Minkowski outline). ...3985 switches p48→p46 at (130.23, 47.63) and (130.21, 47.62) — right at p48's south boundary with ...8273 occupying p48's dock. [#928: The patch ends at y = 48.0, so the outline is at 48.0 - 0.375 = 47.625, which is what was observed.]
- The 17-loop (3519 − 3502) and 19-loop (3906 − 3887) gap between hops is the walk time from p46's west dock to p48's south boundary (0.89u straight line plus turn and acceleration). During that walk, the p46 occupant's minerLr drops from ≥ 26 to ≤ 24, making p46 acceptable again.
- **North-face docking follows from approach geometry.** From (130.23, 47.63) the closest point on p46's 0.375u Minkowski outline is on the north edge (y = 46.5 + 0.5 + 0.375 = 47.375; observed y = 47.37–47.38). [#928: A worker does not go for the closest point of the outline. It walks towards the centre of the patch and stops on the first loop inside the outline.]

**Threshold precision:** the evaluateArrival rules use ≤ 24 stay (acceptable), ≥ 26 leave, with == 25 as a tie-break decided by SC2's internal unit list order (see "Pre-occupied runs" eighth and ninth passes above). [#928: One limit today: 25 or fewer, as seen at the worker's own turn.]

**Relation to the top-base p1 dock-face gap (#876 session 1–2).** In earlier position-only recordings (run3/run4, top base, no orderTargetTag), three workers on patch p1 (131.0, 159.5) showed a 2:1 north:west dock-face split, with worker ...1138 switching from west to north face at loop 348. That recording lacks `orderTargetTag` and cannot distinguish a target change from pathfinding. The two-hop bounce verified here on the bottom base at (131.0, 46.5) — same patch dimensions, same Minkowski geometry, same evaluateArrival rules — is consistent with the top-base p1 observation rather than directly observed there.

**EM status:** the emulator models such bounces with the same arrival rules, and a worker's place at the patch follows from where it comes from (§0). No separate code is needed.

### Pickup positions and patch facing (#832, #833)

**SC2 pickup positions (#832 investigation, confirmed stationary):** The walk ends on the first loop inside the outline, while the worker is still moving (§0, rung 1a). From then on it does not move until the harvest is done (carrying shows 46 loops after the arrival loop) and for the 8-loop pause after it. Per-loop data:
- Narrow-side approach: stops at 0.856u from patch center (the outline lies at 0.875u; the walk ends on the first loop INSIDE it, up to one step further in, §0 rung 1a. No gap in the model)
- Wide-side approach: stops at 1.452u from patch center (Minkowski predicts 1.375u, Δ=5.6%) [#928: No gap in the model either: that worker stands beside the middle of the long side, and the distance is to the centre of the patch, not to its footprint.]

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
2. **The clearance from a footprint is not half the worker's width.** The nearest distances above, about 0.34u from the footprint, come from cutting between two corner points. The rule itself is §0, rung 1e: a line may pass at more than 0.25u, corner points lie 0.3125u from the footprint. [#928: Without an enemy the nearest is 0.267 from a corner of the patch, on both bases.]
3. **The side SC2 takes** (always away from the nexus here) has to come out of the shortest way through the mesh. Not yet compared with the emulator: rung 8.

Both recordings are from the bottom base, 802 loops, with the opponent alive. [#928: Made again without an enemy on both bases: `noenemy/mineral-obstacle-routing-*` and `nexus-obstacle-routing-*`. At the nexus the top base is the mirror image of the bottom base.]

Data: `profiler/mineral-obstacle-routing-run1.json`, `profiler/nexus-obstacle-routing-run1.json`.

### How far from the nexus workers drop their cargo

Measured at the 8 patches of the bottom base (`mineral-8w-run1.json`), distance from the nexus centre: P0 2.874u, P1 2.861, P2 3.001, P3 3.034, P4 2.845, P5 2.877, P6 2.906, P7 2.927. The differences come from the cut corners of the nexus outline (§0). Models that failed: a circle, a rounded rectangle, a rectangle with an offset.

---
