# Design Decisions — #769 Worker Contention Pathfinding

## D1: SC2 pathfinding mechanism

**Choice:** Navmesh A* + local steering behaviors (not flow fields)
**Alternatives:**
- Flow-field pathfinding — web research revealed the "flow field" attribution came from student research pages that confused StarCraft 2 with Supreme Commander 2
- Potential-field navigation — academic approach (ResearchGate papers) but no evidence SC2 uses this internally
**Rationale:** James Anhalt's GDC 2011 talk confirmed SC2 uses constrained Delaunay triangulation navmesh with A* + funnel filter for global paths, then local steering behaviors (separation, avoidance, flocking) for collision avoidance. The walk distance extensions our profiler measures are from the steering layer routing workers around occupied patches, not a flow field.
**Trade-offs:** We're implementing a simplified steering model, not the full navmesh+CDT system. The full system is unnecessary — our A* already handles global routing; we only need the local avoidance layer.
**Sources:** [GDC 2011 — "AI Navigation: It's Not a Solved Problem, Yet"](https://www.gdcvault.com/play/1012369/), [How to RTS pathing review](https://howtorts.github.io/2014/01/06/pathing-literature-review.html), [jdxdev blog](https://www.jdxdev.com/blog/author/jdtec/), [GameDev.net SC2 pathfinding thread](https://gamedev.net/forums/topic/648438-how-to-do-starcraft-2-pathfinding/)
**Exploration:** deep-analysis
**Status:** captured

## D2: Implementation approach

**Choice:** Per-loop steering forces applied during mineral worker movement
**Alternatives:**
- Waypoint injection from steering sample — cheaper per loop but doesn't react to workers moving during approach; less physically accurate
- Potential field grid (sub-tile) — true potential field on a 20×20 grid per base; over-engineered for the problem (14,400 potential contributions per base per tick)
**Rationale:** Per-loop steering is the closest to SC2's actual architecture (local steering behaviors applied per game loop). Naturally produces asymmetric walk extensions (approach has workers near patches, return doesn't). Walk distance emerges from physics, not a lookup table. O(n²) cost is negligible at mineral-worker counts (n ≤ 36 per base, <1300 pairs).
**Trade-offs:** Needs calibration — must tune repulsive force magnitude to match profiler data. Could oscillate if force is too strong. No guarantee of convergence without empirical tuning.
**Sources:** SC2 profiler data (#772): walk-to-patch +1.51u at 3 w/p, walk-to-base flat. docs/sc2-physics-constants.md §3.
**Exploration:** quick
**Status:** captured

## D3: Worker scope

**Choice:** Mineral workers on approach leg (WALKING_TO_PATCH) only
**Alternatives:**
- All economy workers (mineral + gas) — no profiler data for gas worker contention
- All units near mineral lines — risks overfitting to unmeasured cases
**Rationale:** SC2 profiler data covers mineral workers only. Walk-to-patch shows dramatic saturation-dependent extension (+1.51u at 3 w/p); walk-to-base stays flat (+0.19u). Gas workers have their own walk model (#777). Smallest blast radius, most testable.
**Trade-offs:** Gas workers and army units near mineral lines don't get steering. If gas workers show contention effects, that's a separate issue.
**Sources:** SC2 profiler data (#772 §walk extension by saturation), docs/sc2-physics-constants.md §3.
**Exploration:** quick
**Status:** captured

## D4: Success criteria

**Choice:** Walk-to-patch distances within ±10% of SC2 profiler measurements at each saturation level
**Alternatives:**
- Match per-worker mineral rates (±3%) — harder because rate errors compound from multiple sources
- Improve over current model (no threshold) — too vague, can't verify
**Rationale:** Mechanistic target — get the walk distances right and the rates follow. The profiler data gives us per-saturation walk-to-patch distances: 2.92u (1.0 w/p), 2.99u (1.5), 3.48u (2.0), 4.43u (3.0), 3.39u (4.5). Walk-to-base should stay flat (~2.94–3.31u). These are the calibration targets.
**Trade-offs:** ±10% is generous — the profiler data has σ=5.2 on walk distance, so ±10% of mean is well within natural variance. Tighter targets risk overfitting.
**Sources:** SC2 profiler data (#772), docs/sc2-physics-constants.md §3 "SC2 contention walk extension."
**Depends on:** D6 (walk distances depend on which workers generate repulsion)
**Exploration:** quick
**Status:** captured

## D5: Replace vs layer on existing collision model

**Choice:** Replace entirely — remove `resolveAllMineralCollisions()` and `insertApproachDetour()`
**Alternatives:**
- Layer steering on top of collision — two concerns (collision prevents overlap, steering extends paths), but adds complexity
- Replace dodge only, keep collision skeleton — partial cleanup
**Rationale:** One mechanism instead of three overlapping ones (lateral dodge + speed factor + empirical detour). The speed factor is already 1.0 (disabled). The dodge mechanism is documented as wrong (displacement vs routing). Clean architecture — steering produces the right walk distances via path deflection.
**Trade-offs:** If steering alone doesn't prevent worker overlap, we might need to re-add minimal collision. The existing model is a safety net. Can add back if needed.
**Refinement (decision review):** Retain a minimal hard-collision clamp that prevents position overlap (enforce minimum separation at collision radius) *without* applying lateral displacement or speed reduction. This is a position clamp, not the full dodge model. It prevents visual stacking at ≥2 w/p while letting steering own path extension.
**Sources:** WorkerSimulation.java lines 685-771 (resolveAllMineralCollisions), lines 190-218 (insertApproachDetour).
**Exploration:** quick
**Status:** captured

## D6: Repulsion source model

**Choice:** Active miners + waiters only repel approaching workers
**Alternatives:**
- All nearby workers — simpler but causes walker-vs-walker oscillation and over-extends paths
- Patch-centered repulsion — simpler geometry (8 fixed points) but ignores actual worker positions
**Rationale:** Matches SC2 observation: routing happens around occupied patches (where workers are mining/waiting), not around traffic in the lane. Only workers with `task == MINING_MINERALS` who are in the patch's `miners` list, or waiting workers (`waitingSinceLoop > 0`), generate repulsive force. Inverse-linear decay within interaction radius (~2u).
**Trade-offs:** Walkers can still overlap each other. In SC2, walker-walker avoidance exists but produces minimal path extension (<0.19u on return leg). Acceptable omission.
**Sources:** SC2 profiler data (#772): return leg flat despite walkers present. Approach leg extends because of occupied patches.
**Exploration:** quick
**Depends on:** D2 (per-loop steering approach), D3 (approach leg only)
**Status:** captured
