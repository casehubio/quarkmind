# SC2 patch selection — superseded investigation record

**Nothing in this file is current.** It holds the investigation steps and experiments behind `docs/sc2-physics-constants.md` §15b that later recordings replaced, moved here unchanged on 2026-12-13 (#840). The rules SC2 follows are in that document: §0 "Auto-mining contention" (summary) and §15b "VERIFIED" (evidence). Read this only to see what was tried, or to find an old recording. "Above", "below" and "VERIFIED subsection" in the text mean places in that document.

Why each part was replaced:

| Part | Replaced by |
|---|---|
| Everything with a "home patch", per-trip selection, from-base or mid-walk reroutes, or a wait before rerouting | SC2 order targets: a worker's target changes only on arrival at an occupied dock, and the next trip goes to the patch last mined (Findings 1–4) |
| Away rates, home and away walks, patches used per worker count | Derived from positions. The dock on p3 lies inside p0's outline, so position data counts p3 workers as p0 workers (Finding 6). Total walk lengths do not depend on that |
| "2.0 w/p" and "3.0 w/p" labels | The `mineral-16w` window holds 23 probes, `mineral-24w` 28 to 30 |
| First target-selection rules (fewest workers, Manhattan distance between centres) | The measured order: empty dock, not mined recently, whole-number distance to the centre, map scan ("Target pick") |
| Occupant's time at the dock as the stay-or-leave measure | Loops remaining on the occupant's harvest |
| "What we've built", "What we tried", "Implementation state" | The emulator no longer has `homePatch`, a secondary reroute or dead-patch detection. §0 "EM as built" is current |

Recordings named here are in `quarkmind-sc2/src/test/resources/profiler/`.

---

## Target selection: first three attempts (2026-12-12)

**Target selection — candidate rules scored, none verified (2026-12-12).** Every retarget at a dock in all order-tag recordings (`gate1-*`, `group-*`, `side-*`, `sustained-order-16w`; 260 retargets in 42 files; state taken on the loop before the order changes). Each rule picks the patch with the lowest count, then the lowest distance; "tie-ok" counts the choice as explained when it is among equal best candidates.

| Rule (count, then distance) | The 93 above: tie-ok / unique | All 260: tie-ok / unique |
|---|---|---|
| Distance only, Manhattan between patch centres | 38 / 11 | 94 / 29 |
| Distance only, Euclidean from the worker | 30 / 30 | 68 / 68 |
| Fewest workers targeting, then Manhattan between centres | 61 / 51 | 187 / 127 |
| Fewest workers targeting, then Euclidean from the worker | 58 / 58 | 165 / 165 |
| Fewest workers at dock, then Manhattan between centres | 48 / 29 | 111 / 52 |
| Fewest targeting or returning from that patch, then Manhattan between centres | 60 / 52 | 177 / 120 |

Ignoring distance: the chosen patch is one with the fewest workers at its dock in 254 of 260 retargets (87 of the 93), and one with the fewest workers targeting it in 243 of 260 (76 of the 93; the other 17 chose a patch with 1 or 2 more than the minimum). When the choice was a minimum-targeting patch, 2 to 7 patches were tied at that minimum in 212 of 243 cases, and no distance measure tried explains the choice among them. Identical setups have produced different choices between runs (the two probes arriving on loop +39 swap p4/p7 between `group-5w-p0` and `gate1-5w-p0`), so the choice among equal candidates may not be repeatable; this has not been tested by repeating a recording.

**Conclusion: there is no verified selection rule.** "Fewest workers, then nearest" explains about 70%. Do not implement it as SC2 behaviour.

**Repeatability test (2026-12-12) — the choice is NOT random among equal candidates.** The `gate1-8w-p0` scenario (8 probes, one `HARVEST_GATHER` to p0) recorded five more times: `profiler/repeat-8w-p0-{a,b,c,d,e}-run1.json`. Runs a, b, d spawned at the top base like the original; runs c and e spawned at the bottom base (the start location is not fixed between launches), so patch labels in c and e are not comparable with the top-base runs.

Top base, four runs (original, a, b, d), by probe start position — order target and loops after the command:

| Probe start | original | a | b | d |
|---|---|---|---|---|
| (126.10,162.49) | keeps p0 | keeps p0 | keeps p0 | keeps p0 |
| (126.85,162.06) | p3 @31 | p3 @31 | p3 @31 | p3 @31 |
| (126.11,161.75) | p4 @33 | p4 @33 | p4 @33 | **p5** @33 |
| (127.60,162.12) | p5 @33 | p5 @33 | p5 @33 | **p4** @33 |
| (126.85,161.37) | p7 @34 | p7 @34 | p7 @34 | p7 @34 |
| (127.22,160.62) | **p2** @40 | p1 @40 | p1 @40 | p1 @40 |
| (127.54,161.37) | **p1** @40 | p2 @40 | p2 @40 | p2 @40 |
| (127.97,160.62) | p6 @45 | p6 @45 | p6 @45 | p6 @45 |

- Every retarget happens on the same loop in every run.
- A probe that is the only one retargeted on its loop gets the same patch in every run (p3, p7, p6), even though 7, 4 and 1 patches respectively had no worker targeting them at that moment.
- Two probes retargeted on the same loop always receive the same two patches between them, but which probe gets which differs between runs (loop 33 in run d, loop 40 in the original).
- The two bottom-base runs agree with each other in the same way: identical except that the loop-33 pair is swapped.

**What the misses show (2026-12-12, read one worker at a time).** Same-loop retargets hide the processing order, so the cleanest cases are retargets that are alone on their loop and choose a patch nobody targets: 114 across all order-tag recordings.

- Nearest untargeted patch by Manhattan distance between patch centres, from the patch the worker was sent to, explains 106 of the 114 (ties counted as explained; 74 are unique predictions). Manhattan from the worker's position explains 98, Euclidean between centres 93.
- The 8 misses all have one shape: the nearest untargeted patch is passed over, the second-nearest is taken, and the passed-over patch goes to another probe later. In 6 of the 8 the passed-over patch is p7; 7 of the 8 are bottom-base recordings. Cases: `gate1-16w-p0` +30 (p0→p2, p7 passed over), `side-5w-p3` +43, `side-5w-p5` +40, `side-5w-p6` +38, `side-7w-p1` and `side-8w-p1` +33, `side-7w-p2` +26, `side-8w-p7` +34.
- The passed-over patch is not held by an earlier arrival: in `side-5w-p6` the probe that later takes p7 reaches the dock three loops after p7 was passed over.
- **The rule is not mirror-symmetric between the two bases.** `side-7w-p2` (bottom) and `side-8w-p2` (top): the first retarget is on loop +26 in both, from the mirror-image worker position (129.625, 161.751), with all seven other patches untargeted — bottom chooses p4, top chooses p6. `repeat-8w-p0` with the same 8 probes: top hands out p1 and p2 on loop +40 then p6; bottom hands out p2 and p6 then p1. Whatever breaks the choice depends on something that differs between the bases (real map coordinates or the patches' unit order), not only on distances.
- **The worker's position matters, not only the origin patch.** From p7 at the top base the first pick is p4 in `side-3w-p7` and p2 in `side-7w-p7`.

No rule is verified. The next experiment has to control the worker's dock position and the base, one retargeting probe at a time.

**Single-probe pick experiment (2026-12-12): `profiler/pick-p{0..7}-s{0,1,2}-{top,bot}{n}-run1.json`, 68 recordings.** Two probes sent to one patch; the first keeps it, the second is the only probe retargeted and every other patch is untargeted. `s0/s1/s2` are spawn offsets (0,0), (+1.5,0), (0,+1.5) in the top base's frame (`-Dtrace.spawnDx/-Dtrace.spawnDy` on `HarvestGatherOrderTraceProfilerTest`), so the retargeted probe docks at different points. Coordinates below are in the top base's frame; the bottom base is the mirror image in y.

| Origin | Pick | Notes |
|---|---|---|
| p0 | p3 in 7 of 7 | both bases, all three spawn points |
| p3 | p0 in 8 of 8 | both bases |
| p5 | p4 in 7 of 7 | both bases |
| p1 | p2 in 8 of 8 | both bases; p6 is equally near by Manhattan and nearer in a straight line between centres |
| p6 | p2 in 11 of 11 | both bases; p1 is equally near |
| p4 | top: p7 from (129.139,163.644) and (129.540,163.636), p5 from (128.890,163.681). Bottom: p5 from (129.139,163.644) and (129.505,163.643) | same mirrored position (129.139,163.644) gives p7 at the top and p5 at the bottom |
| p7 | top: p2 from (129.699,162.830) and (130.188,162.636), p4 from (129.665,163.073). Bottom: p4 from (129.699,162.830), (129.950,162.655), (129.641,163.522) | same mirrored position (129.699,162.830) gives p2 at the top and p4 at the bottom |
| p2 | top: p1 from y=161.453, p6 from y=161.951. Bottom: p1 from y=161.430 and 161.453, p4 from y=161.684 and 161.787, p7 from y=162.163 (worker x≈129.64 throughout) | p4 is not among the Manhattan-nearest from p2's centre |

- A given base and worker position always gives the same pick (every repeat agrees).
- Where one patch is clearly nearest (p0, p3, p5) it is always picked.
- Where two or more are about equally near, the pick depends on the worker's position **and on the base**, in a way that is not the mirror image.
- Rules scored against these 68 picks, in real map coordinates: Manhattan from the worker to the patch centre 62; nearest by Manhattan between centres, ties allowed, 63. The best of about 38,000 combinations tried (reference point, distance measure, rounding of the distance, two tie-breaks) is "straight-line distance from the worker to the patch centre, rounded down to a whole number, ties to the lower real y" at 65 of 68; its 3 misses are all from p2. A rule found by search over that many combinations and still missing cases is a lead, **not verified** — do not implement it. (Superseded 2026-12-13 by "Target pick", tenth pass: the distance part held; the missing part was the blocked line, and the tie-break is neither real y nor the tag.)

## Stay or leave by the occupant's time at the dock (2026-12-12, first pass)

**Stay vs leave with exactly one worker at the dock — the occupant's time at the dock is the main variable (2026-12-12).** All order-tag recordings (`gate1`, `group`, `side`, `repeat`, `pick`, `sustained`), arrivals at a dock holding exactly one other worker. "Less-busy patch exists" = some other patch has at least 2 fewer workers (targeting or carrying back from it) than this patch counting the arrival.

| Occupant already at dock for | Less-busy patch exists: stay / leave | No less-busy patch: stay / leave |
|---|---|---|
| 0–4 loops | 13 / 93 | 3 / 2 (was written 13 / 2; a recount gives 3, and the stay total of 235 only adds up with 3) |
| 5–9 | 2 / 63 | 5 / 8 |
| 10–14 | 4 / 18 | 4 / 10 |
| 15–19 | 0 / 10 | 5 / 3 |
| 20–24 | 1 / 4 | 3 / 4 |
| 25–29 | — | 1 / 4 |
| 30–34 | 2 / 2 | 4 / 1 |
| 35–39 | — | 15 / 2 |
| 40–44 | 1 / 0 | 19 / 1 |
| 45–49 | 30 / 0 | 108 / 0 |
| 50–54 | 2 / 0 | 13 / 4 |

- Occupant at the dock 45 loops or more (its harvest is nearly finished): the arrival stays in 153 of 157.
- Occupant at the dock under 30 loops and a less-busy patch exists: the arrival leaves in 188 of 208.
- This replaces the earlier statement that both outcomes occur "with the occupant at similar points in its harvest" — that was not measured per arrival. The exact threshold, and the mixed rows (30–44 loops; early occupant with no less-busy patch), are **not determined**.
- Across all these recordings an arrival with 2 or more already at the dock leaves in 130 of 135 (30 of 30 in the four recordings tabulated above). The 5 stays have not been examined individually.
- **SUPERSEDED as the measure (same day, second pass):** the occupant's time at the dock mixes two cases, because an occupant that queued first started harvesting later than it docked. The table above reproduces (153 of 157 and 188 of 208) but is not the rule. Use the next subsection.

## Recording proposed to settle the threshold (since made)

**Smallest SC2 recording that would settle exceptions 1–3** (needs approval — no SC2 run was made for this): three probes on one patch with every other patch empty, so the occupant has always queued; send the third probe so that it arrives with 24, 25, 26 and 27 loops remaining (four runs, about 30 s each, same base). Stay at 25 and leave at 26 confirms the extra loop; leave at 25 means something else held the three stays. The matching two-probe sweep (occupant arrives at an idle patch; second probe arrives at 23, 24, 25, 26 remaining) would turn the single stay at 24 and single leave at 25 into a measured boundary. Both need a recorder option to delay the second command; no emulator change.

## What repeated launches show (paragraph that followed the first attempts)

So the set of patches handed out on each loop repeats exactly; only the pairing within a loop varies, which is what a per-loop processing order that differs between runs would produce (§1b). Leaves that share a loop with another leave have not been tested against a processing order. In this scenario the order handed out (p3, then p4 and p5, then p7, then p1 and p2, then p6) is increasing centre distance from p0, as Finding 5 already notes; that ordering does not hold across all 260 retargets.

## Per-trip patch selection (position data, #831)

> **SUPERSEDED (2026-12-12):** "each return trip, SC2 re-evaluates which patch" is wrong. The return trip always targets the patch last mined; the patch only changes at a dock arrival. See the VERIFIED subsection above (Findings 1 and 4).

Walk extension at moderate saturation comes from **per-trip patch selection**: each return trip, SC2 re-evaluates which patch the worker should mine from. At moderate saturation (2-3 w/p), 12-29% of trips go to non-home patches, adding 32-42% walk distance on those trips. The nonlinear curve (peaks at 3.0 w/p, drops at 4.5 w/p) comes from rerouting OPPORTUNITY: at moderate saturation some patches are occupied and workers detour, at high saturation all patches are equally full so there's no better alternative.

## SC2 debug-create redistribution (1-8 workers, TorchesAIE, #840)

> **NOT REPRODUCED (2026-12-12):** these tables were derived from positions in a window starting 300 loops after the command. The order-tag recording of the same experiment (`gate1-8w-p0`, `gate1-8w-p0-long`) gives 8 workers → one per patch on all 8 patches, stable for 1300 loops — not `[2,1,1,1,1,1,1,0]`, and the farthest patch IS assigned. The 1–7 worker rows (one per patch) agree with the order-tag data for N=2,3,4,5. The redistribution happens at the target patch's dock, not "immediately". See the VERIFIED subsection (Findings 1, 5, 6); the p0/p3 corner ambiguity in Finding 6 is a known way for position-only attribution to miscount.

**Experiment:** debug-create N probes near the mineral line, send all to the NEAREST mineral patch via `HARVEST_GATHER`. Record which patches SC2 redistributes them to. Recorded 2026-12-09 via sideloaded Base96883 engine.

| Workers | SC2 distribution (sorted) | Patches used | Reroute% | Base |
|---------|--------------------------|-------------|----------|------|
| 1 | [1,0,0,0,0,0,0,0] | 1/8 | 0% | top |
| 2 | [1,1,0,0,0,0,0,0] | 2/8 | 0% | top |
| 3 | [1,1,1,0,0,0,0,0] | 3/8 | 0% | bottom |
| 4 | [1,1,1,1,0,0,0,0] | 4/8 | 0% | top |
| 5 | [1,1,1,1,1,0,0,0] | 5/8 | 0% | bottom |
| 6 | [1,1,1,1,1,1,0,0] | 6/8 | 0% | top |
| 7 | [1,1,1,1,1,1,1,0] | 7/8 | 0% | top |
| 8 | [2,1,1,1,1,1,1,0] | 7/8 | 0% | bottom |

**Key finding: SC2 perfectly distributes 1 per patch** through 7 workers, even when all are sent to the same patch. It NEVER puts 2 workers on a patch when empty patches exist. Only at 8w does one patch get a 2nd worker — and even then, the 8th patch (farthest from TH) stays empty.

**Redistribution order** (which patches SC2 picks, nearest to farthest from TH):
1. (125.0, 42.5/165.5) — TH dist 6.02u — always first
2. (126.0, 41.5/166.5) — TH dist 7.16u — second (not second-nearest by TH dist)
3. (129.0, 42.5/165.5) — TH dist 7.50u
4. (130.0, 43.5/164.5) — TH dist 7.43u
5. (131.0, 163.5/44.5) — TH dist 7.63u
6. (131.0, 46.5/161.5) — TH dist 6.80u
7. (131.0, 48.5/159.5) — TH dist 6.50u
8. (132.0, 47.5/160.5) — TH dist 7.57u — NEVER assigned at ≤8w

The redistribution order does NOT match TH distance order. SC2 uses a different criterion — possibly distance from the rally/mineral line, or distance from the target patch.

**Implication:** Initial assignment in the EM should use balanced assignment (`assignToNearestPatch`) for all workers through at least 8. The concentration seen at higher saturations (24w: [6,5,3,3,3,3,0,0]) comes from a later mechanism, NOT initial assignment.

**Data files:** `profiler/debug-create-{1,2,3,4,5,6,7,8}w-run1.json`

## Cross-target redistribution (NEAREST / SECOND_FROM_END / FARTHEST, #840)

> **UNVERIFIED (2026-12-12):** position-derived, same method as the table above that was not reproduced. No order-tag recording exists yet for non-p0 targets. Treat the distributions and the four "algorithm observations" below as unconfirmed until re-recorded with `HarvestGatherOrderTraceProfilerTest -Dtrace.patch=N`.

Same experiment, but workers are sent to different target patches. Reveals how SC2's redistribution depends on distance.

**SECOND_FROM_END target** (d=6.5 from TH):

| Workers | Distribution | Patches used | Key observation |
|---------|-------------|-------------|----------------|
| 1 | [1,0,...] | 1/8 | Stays on target (d=6.5) |
| 2 | [1,1,...] | 2/8 | Splits: d=6.5 and d=6.8 (adjacent) |
| 3 | **[2,1,...]** | 2/8 | **Target keeps 2**, 1 moves to d=7.4 |
| 4-8 | [2,1,1,...1] | 3-7/8 | Target stays at 2, rest spread 1 each |

**FARTHEST target** (d=7.6 from TH):

| Workers | Distribution | Patches used | Key observation |
|---------|-------------|-------------|----------------|
| 1 | [1,0,...] | 1/8 | Stays on target (d=7.6) |
| 2 | [1,1,...] | 2/8 | 2nd moves far: d=7.6 and d=6.8 |
| 3-7 | [1,1,...1] | 3-7/8 | All on separate patches |
| 8 | [2,1,...1,0] | 7/8 | d=6.5 gets 2, d=7.6 stays at 1 |

**Cross-target convergence at 8w:** All three starting conditions produce **identical** steady-state: [2,1,1,1,1,1,1,0] with the d=6.5 patch having 2 workers and d=7.6 (farthest) having 0. The initial target patch does NOT determine the long-term distribution.

**Redistribution algorithm observations:**
1. SC2 redistributes to maintain ≤2 workers per patch capacity
2. The NEAREST patch (d=6.0) is aggressively redistributed — 2nd worker moves away immediately. But SECOND_FROM_END (d=6.5) keeps 2 workers at 3w. This suggests the redistribution threshold depends on patch distance or patch capacity relative to neighbors.
3. The farthest patch (d=7.6) is never doubled — not even at 8w. Workers are preferentially moved away from far patches toward nearer ones.
4. The d=6.5 patch is the preferred "2-worker patch" in all three experiments — it accumulates the first doubling regardless of starting position.

**Data files:** `profiler/debug-create-{1-8}w-{mid,far}-run1.json`

## What we've built

**Balanced initial assignment:** `onInitialWorkers` uses `assignToNearestPatch` for the first patchCount workers (balanced, 1 per patch). `onWorkerProducedAtBase` uses the same balanced assignment until all patches have a home worker, then switches to `assignWeightedPatch` with `ASSIGNMENT_DISTANCE_WEIGHT = 1.0` for excess workers. This matches SC2's behavior: balanced through 7 workers, with concentration emerging only at higher counts.

## What we tried and why it failed

**Weighted assignment for all workers (k=0.3):** Produced extreme concentration on the nearest 2 patches — [0,3,12,0,10,5,0,6] at 36w. Workers 1-2 both went to the nearest patch because k=0.3 penalty (0.3u per worker) was smaller than the distance gap to the next patch. SC2 profiler data shows SC2 distributes 1 per patch — the weighted approach was wrong for the first patchCount workers.

**Weighted assignment for all workers (k=1.0):** Better — [2,2,1,1,1,1,0,0] at 8w matches SC2 shape. But overflows to all 8 patches by 12w, while SC2 uses only 6 through 30w. The k=1.0 penalty isn't strong enough to keep far patches empty once near patches each have 2+ workers.

**Temporary per-trip rerouting:** Changed `findBetterPatch` to only change walk target without updating `assignedPatch` (home patch stays fixed). Workers always return to home patch, reroute each time it's occupied. Combined with removing count-based deposit rebalancing in `returnToPatchOrReassign`.

**Result:** Walk distance exploded at 4.5 w/p (7.51u vs SC2 3.39u). Workers on crowded home patches (6-8 workers in weighted distribution) rerouted every trip. The reroute walk (home→wait→alternative) adds ~4u per trip.

## The core tension

| Mechanism | Walk extension | Cascade risk |
|-----------|---------------|--------------|
| Uneven initial + no rebalancing | High (rerouting every trip) | **Cascades** at 4.5 w/p |
| Uneven initial + deposit rebalancing | None (evens out in 1-2 cycles) | Safe |
| Even initial + no rebalancing | None (no rerouting trigger) | Safe |

SC2 produces 27% reroute rate at 3.0 w/p and 0% at 4.5 w/p. The EM needs a mechanism that creates per-trip walk extension without cascading. The concentration at higher saturations comes from a mechanism other than initial assignment — it may be from home-patch migration during sustained mining or from a capacity-aware redistribution that only triggers at ≥2 w/p.

## Experiment results — initial assignment contention (#837)

> **SUPERSEDED (2026-12-12):** not "immediately" and not a separate mechanism. Every worker walks to the commanded patch and is retargeted on arrival at its dock; sustained mining uses the same dock-arrival retargeting. The steady-state assignments in the tables below are consistent with the order-tag data. See the VERIFIED subsection (Findings 1, 4).

**When workers are explicitly sent to the same patch, SC2 immediately distributes them to alternatives.** This applies to explicit `HARVEST_GATHER` commands only — sustained mining behaves differently (see below).

**2 workers, 1 patch:**

| Worker | Assigned patch | Switch rate | Avg cycle |
|--------|---------------|------------|-----------|
| 3986 | Target (125.0, 165.5) | 0% | 105.0 loops (4.7t) |
| 1138 | Neighbor (1.41u away) | 0% (permanent) | 121.4 loops (5.4t) |

**3 workers, 1 patch:**

| Worker | Assigned patch | Switch rate | Avg cycle |
|--------|---------------|------------|-----------|
| 2562 | Target (125.0, 165.5) | 0% | 105.0 loops (4.7t) |
| 418 | Neighbor (1.41u away) | 0% (permanent) | 121.4 loops (5.4t) |
| 4706 | Next-nearest (4.00u away) | 0% (permanent) | 119.0 loops (5.3t) |

**Caveat:** This experiment used explicit `HARVEST_GATHER` to a single patch. The permanent assignment observed here is specific to this scenario. During sustained auto-mining at higher saturation, workers DO switch patches between cycles (see §Sustained mining analysis below).

Data: `profiler/contention-2w1p-run1.json`, `profiler/contention-3w1p-run1.json`.

## Sustained mining analysis (8w, 16w, 24w profiler data)

**Workers switch patches during sustained mining. The assignment is NOT permanent at scale.** Analysis of existing profiler data at 1.0, 2.0, and 3.0 w/p reveals per-trip patch selection that scales with saturation.

**8w — 1.0 w/p (baseline):**

| Metric | Value |
|--------|-------|
| Workers / patches used | 8 / 7 (2 workers share nearest patch) |
| Patch switch rate | **0%** — zero switches across 71 trips |
| Mean walk distance | 2.92u (σ=0.53u across workers, 0.01u within-worker) |

Baseline confirmed: at 1.0 w/p, workers permanently mine from one patch with deterministic walk distance.

**16w — 2.0 w/p:**

| Metric | Value |
|--------|-------|
| Workers that switch patches | 8 of 23 (35%) |
| Trips to non-home patch | 22 of 183 (**12.0%**) |
| Mean walk (home trips) | 3.33u |
| Mean walk (away trips) | 4.41u (**+32%**) |
| Distribution (sorted) | [5, 3, 3, 3, 3, 3, 3, 0] — 2 patches unused |

Switching pattern: **alternating home/alternative** (A-B-A-B). Workers repeatedly return to home patch then visit an alternative. This is NOT permanent reassignment — it is cycle-to-cycle selection.

**24w — 3.0 w/p:**

| Metric | Value |
|--------|-------|
| Workers that switch patches | 21 of 30 (70%) |
| Trips to non-home patch | 26 of 91 (**28.6%** — matches previously reported 27%) |
| Mean walk (home trips) | 3.95u |
| Mean walk (away trips) | 5.62u (**+43%**) |
| Mean walk (all trips) | **4.43u** — matches SC2 measured 4.43u exactly |
| Distribution (sorted) | [6, 6, 5, 5, 5, 3, 0, 0] — 2 patches unused |

Walk distance is bimodal: mode at ~2.5u (direct-to-nearest) and ~3.5u (normal mining), with long tail from rerouted trips (some hitting 8-14u, suggesting walk-toward-home-then-detour).

**Saturation scaling:**

| w/p | Switch rate | Walk home | Walk away | Walk mean | Patches used |
|-----|-----------|-----------|-----------|-----------|-------------|
| 1.0 | 0% | 2.92u | — | 2.92u | 7/8 |
| 2.0 | 12% | 3.33u | 4.41u (+32%) | 3.46u | 6/8 |
| 3.0 | 29% | 3.95u | 5.62u (+43%) | 4.43u | 6/8 |
| 4.5 | ~0% | ~3.4u | — | 3.39u | 8/8 (all equally full) |

Data: `profiler/mineral-8w-run1.json`, `profiler/mineral-16w-run1.json`, `profiler/mineral-24w-run1.json`.

## Synthesis — the SC2 auto-mining mechanism

> **SUPERSEDED (2026-12-12):** there is no per-trip selection and no "home patch" separate from the patch last mined, and explicit `HARVEST_GATHER` does not use a different mechanism. See the VERIFIED subsection (Findings 1–4). Steps 3–5 and the "Why the contention experiment was misleading" paragraph below are wrong.

SC2 uses **per-trip patch selection**, not permanent assignment:

1. Worker deposits at TH, turns to walk back toward its home patch
2. If home patch is available → mines from it (walk distance = normal)
3. If home patch is occupied → detours to nearest available alternative (walk distance = +32-43%)
4. The alternative varies by cycle based on current occupancy
5. Workers have a stable "home" patch they prefer, but deviate on 12-29% of trips depending on saturation

**Why the contention experiment (#837) was misleading:** Explicit `HARVEST_GATHER` to a single patch triggers SC2's initial assignment logic (permanent distribution). During sustained mining, SC2's auto-mining uses a different mechanism — reactive per-trip selection based on current patch availability. Both mechanisms exist in SC2; the sustained mining one drives the walk distance gap.

**Key calibration targets for the EM:**

| w/p | Reroute rate | Home walk | Away walk | Mean walk | 2 patches unused |
|-----|-------------|-----------|-----------|-----------|------------------|
| 1.0 | 0% | 2.92u | — | 2.92u | 1/8 |
| 2.0 | 12% | 3.33u | 4.41u | 3.46u | 2/8 |
| 3.0 | 29% | 3.95u | 5.62u | 4.43u | 2/8 |
| 4.5 | ~0% | ~3.4u | — | 3.39u | 0/8 |

## Reroute mechanism breakdown (per-loop trace analysis)

> **SUPERSEDED (2026-12-12):** the `mid_walk` and `from_base` classes are not supported by SC2 order data. In the order-tag recordings 76/76 retargets (49 production-flow, 27 explicit-command) occur at the dock of the patch being targeted; none at the deposit point, none mid-walk. The "wait 58-93 loops then depart" class is also not seen: every retarget is within 1–3 loops of arrival. This table came from heading analysis of position-only data. The 24w scenario itself has not been re-recorded with order tags.

Detailed per-loop heading analysis of 24w SC2 profiler data classified 23 rerouted trips:

| Type | Count | % | Walk (u) | Mechanism |
|------|-------|---|----------|-----------|
| **at_patch** | 16 | 70% | 6.88u | Walk to home → occupied → walk to alternative → mine |
| **mid_walk** | 4 | 17% | 3.12u | Redirect heading mid-walk (SC2 internal reassignment) |
| **from_base** | 3 | 13% | 3.09u | Head directly toward alternative from deposit position |

**Key context:** SC2 workers walk straight lines (confirmed: 0, 0, 6, 2 direction changes out of hundreds of trips at 1.0, 1.5, 3.0, 4.5 w/p — see §15 above). The vast majority of rerouted trips are straight walks to the alternative. The mid_walk and from_base classifications come from heading analysis — the mechanism behind them is not fully understood. They may represent SC2 internal auto-mining reassignment that doesn't follow the lazy-redistribution model, or they may be misclassifications. **Do not build theories on them without SC2 verification.**

Wait distribution is **bimodal**: 8 trips depart in 1 loop (alternative available), 5 wait 58-93 loops (all patches busy). Mean wait 30.8 loops — close to `REROUTE_THRESHOLD_LOOPS = 30`.

Data: per-loop heading analysis of `profiler/mineral-24w-run1.json`.

**NOTE (2026-12-12):** A previous session (2026-12-11) added extensive analysis of one outlier reroute trip (mineral-16w-run1.json, tag 4354736129, trip 5) that showed 3 direction changes and 9.2u path length. This trip is one of the rare 6 direction changes at 3.0 w/p — an outlier, not representative. That session incorrectly concluded the direction changes were from obstacle routing around mineral patches, but this contradicts the §15 "workers walk straight lines" finding. The EM correctly does NOT include mineral patches as NavMesh obstacles for worker movement — matching SC2's straight-line behavior. Prior #846 confirmed adding mineral obstacles to the worker NavMesh regresses accuracy.

## EM vs SC2 trace comparison

Per-loop position traces recorded from both EM and SC2 at 24w on TorchesAIE (`profiler/em-traces-24w-torchesaie.json` vs `profiler/mineral-24w-run1.json`):

| Metric | SC2 | EM |
|--------|-----|-----|
| Away rate | 28.3% | 31.2% |
| Mean home walk | 3.48u | 3.15u |
| **Mean away walk** | **4.88u** | **7.03u** |

Reroute rate matches. Home walk matches. **Away walk is 44% too long** because EM sends 100% of reroutes via home (V-shaped path: base → home → alternative), while SC2 sends ~30% directly to the alternative (straight path: base → alternative). The from-base reroutes (3.1u instead of 7u) pull SC2's blended away walk from 7u down to 4.9u. **This interpretation depends on the mid_walk/from_base classification being correct — verify in SC2 before implementing from-base rerouting.**

> **SUPERSEDED (2026-12-12):** verified — SC2 does not send workers from base directly to an alternative on a trip where they are retargeted. What does exist is Finding 4: after a retarget, the NEXT trip goes straight from the deposit point to the patch last mined, which the EM's sticky `homePatch` does not do. Do not implement from-base rerouting; the "30% direct" explanation above is wrong.

## SC2 lazy redistribution mechanism (#840 investigation)

> **PARTLY SUPERSEDED (2026-12-12):** arrival-time contention is confirmed (steps 1–2 correct). Step 3 is wrong about the wait — a retarget happens within 1–3 loops of arrival, otherwise the worker queues and is not retargeted. Step 4 is wrong — there is no sticky home; the next trip targets the patch last mined. The "A-B-A-B" bullet is real in position data but is explained by Finding 4, not by a sticky home. See the VERIFIED subsection.

SC2 uses **arrival-time contention**, not assignment-time slot reservation. Workers don't check whether their home patch is occupied before walking — they always walk home first. Contention is resolved on arrival:

1. Worker deposits at TH, walks toward home patch (no occupancy check)
2. If home is free on arrival → mine normally
3. If home is occupied → wait briefly, then reroute to nearest available alternative
4. Home patch stays sticky — next trip, worker walks to home again (may or may not contend)

This creates walk extension because rerouted trips walk: base → home (full distance) + wait + home → alternative (extra distance). The extension is proportional to the fraction of trips that encounter contention.

**Key SC2 profiler confirmation (existing data):**
- 8w, 12w: zero switching — workers alternate cleanly at ≤2 w/p
- 16w: 8/23 workers switch patches. Arrival walks of 11-14u observed (walk to home → find occupied → walk to distant alternative). Switching workers alternate home/alternative per trip (A-B-A-B pattern)
- Mean walk at 16w: 3.47u (12% reroute rate × +32% per rerouted trip)

**What we tried and what it revealed (#840):**

| Approach | Result | Why |
|----------|--------|-----|
| Count-first production assignment | Walk stays flat ~2.9u at all saturations, 0 reroutes | Even distribution prevents contention |
| Nearest-distance production assignment | All workers pile on 1 patch, cascade → 5.3u walks | No redistribution mechanism |
| Nearest + homePatch adoption on reroute | Initial cascade works, but new workers pile on nearest again | Adoption eliminates ongoing contention |
| **Weighted initial + no from-base reroute + sticky home** | 2.0 w/p improved to +2.3%, mechanism confirmed working | Correct direction, needs distribution tuning |

## Implementation state

**What's built:**
- `homePatch` field on `SimulatedWorker` — stable home assignment, sticky across trips
- `returnToPatchOrReassign` — always walks to home patch (#840: from-base reroute removed). SC2 workers don't check occupancy before walking
- Arrival-time reroute — on arrival at occupied home, reroute to nearest available by **walk distance** (`rerouteDistance` uses NavMesh pathfinder). `homePatch` unchanged. Only reroutes FROM home (not alternatives, preventing cascade)
- Secondary wait reroute — after `REROUTE_THRESHOLD_LOOPS` (30) of waiting at home, re-check via walk distance. `homePatch` unchanged
- **Saturation-based reroute suppression** — `REROUTE_MIN_COWORKERS = 2`: reroute paths gated by `countHomeWorkers >= 2`. At ≤2 workers per patch, workers wait (SC2: 0% switch at 1.5 w/p)
- **Circular deposit model** — `returnTarget` uses `edgePoint(basePos, dockPos, DEPOSIT_DISTANCE)` where `DEPOSIT_DISTANCE = 2.874`. Circular RMSE=0.076u across 8 headings. SC2 varies 2.845–3.034u with heading — not yet modelled (see deposit heading investigation below)
- **Balanced-first initial assignment** — `assignToNearestPatch` for first `patchCount` workers (all patches, 1 per patch); `assignWeightedPatch` for excess (worker-to-dock distance scoring from rally/spawn position)
- **No dead-patch detection** — removed. SC2 profiler confirms all 8 patches get workers at 1.0 w/p
- **Rally-position spawn** — `onWorkerProducedAtBase` spawns at `rallySpawnPos` (Nexus edge toward minerals), not base center

**SC2 walk targets (profiler extraction — per-worker, all saturations):**

| w/p | Workers | SC2 | Source |
|-----|---------|-----|--------|
| 1.0 | 8 | 2.919u | mineral-8w-run1.json (73 trips) |
| 1.5 | 12 | 2.955u | mineral-12w-run1.json (107 trips, 0 reroutes) |
| 2.0 | 16 | 3.482u | mineral-16w-run1.json (173 trips, 12.7% reroute) |
| 3.0 | 24 | 4.300u | mineral-24w-run1.json (102 trips, 27.5% reroute) |
| 4.5 | 36 | ~2.98u | mineral-36w-run1.json (16 trips — sparse, unreliable) |

**SC2 distributions (profiler confirmed):**
- 8w: [1,1,1,1,1,1,1,1] — 1 per patch, all patches used
- 12w: [1,1,2,1,2,2,1,2] — doubles the 4 patches nearest to rally point (p2, p4, p5, p7)

**#831 closed.** Physics layer validated: 1-probe cycle = 105 (exact SC2 match), reroute suppression correct (0% at 1.5 w/p).

**#840 in progress.** Distribution, reroute selection, deceleration, and deposit residual speed fixed. Per-loop path comparison done for p0 (Gate A) and p2 (Gate B). Remaining: per-loop path verification at 2.0+ w/p.
