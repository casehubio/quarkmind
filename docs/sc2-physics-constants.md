# SC2 Simulation Physics Constants

Living reference for every physics constant in QuarkMind's EmulatedGame simulation.
Each entry documents value, source, and confidence level.

**READ THIS DOC BEFORE DIAGNOSING ANY ECONOMY ACCURACY ISSUE.** Many problems have already been investigated, root-caused, and fixed. Check the index below before re-investigating.

## 0. Standing Rules, Hard Gates and SC2 Recording

Moved here from `CLAUDE.md` when that file became generated (`claude-md.yaml`). These are the permanent rules for all EmulatedGame physics work, the walk-distance hard gates, the remaining fix path, and how to record SC2 baselines. §15b "VERIFIED" holds the evidence for how SC2 workers choose patches; the auto-mining part below summarises it.

### EmulatedGame Design Rules

These rules are permanent — they apply to all EmulatedGame physics work, regardless of the current priority.

**Before any economy accuracy investigation, read this section and the "Resolved Issues — Quick Scan" index below it.** This document records all resolved issues, starting conditions, calibration results and known gaps. Many problems have been investigated and fixed in prior sessions.

- **No approximations. Replicate SC2's actual mechanisms.** If SC2 uses rectangular tile footprints, use rectangular tile footprints. If SC2 uses per-loop simulation, simulate per-loop. If SC2 uses a flow-field pathfinder, don't substitute a formula. Every approximation — a radius for a rectangle, a formula for a simulation, a constant for a dynamic system — is a compensation by another name. It can never be exactly correct and it creates a treadmill of re-calibration. When you don't know how SC2 does something, investigate first. If investigation is infeasible, document the approximation explicitly as a known gap with an issue to replace it.
- **SC2 profiler data before geometry changes.** Never change dock, deposit, or interaction geometry based on documentation alone ("§3 says circular"). Record per-loop SC2 positions at the affected heading angles and verify the actual geometry. Use `mineral-8w-run1.json` (8 workers at different headings) or record new data. See §20 "Validation Gates for Walk Geometry Changes".
- Never use compensation constants. If the EM doesn't match SC2, fix the root cause.
- Always use `double` arithmetic. No integer truncation in the income path.
- **Real SC2 is available.** The SC2 client is installed and `PlaybookSC2RecorderTest` drives it via the API. Always record controlled baselines from real SC2 — never approximate.
- **Calibrate from controlled SC2 dual-run baselines only.** Oracle replays (blizzard ladder, tournament packs) have combat, scouting, harass, variable builds — they confound physics with player behaviour and cannot isolate economy accuracy. Create isolated playbooks (economy-only, specific scenarios) and record SC2 baselines for them.
- **Debug-kill enemies in economy-focused recordings.** When recording SC2 baselines for economy calibration, use the debug API to kill all enemy units at game start. Enemy scouts, harass, and attacks confound economy measurements — the baseline must isolate economy physics from combat interference.
- **Use real maps and real terrain.** The TorchesAIE 160×208 pathing grid is recorded at `terrain/Torches AIE.pathgrid` and loaded via `MapTerrainCache`. The EM must run on the same map terrain as SC2 — flat grids, synthetic maps, or coordinate offsets create noise that masks real physics errors. If a comparison runs the EM on different terrain from SC2, the results are not valid for calibration.
- **Empirical over Liquipedia.** Liquipedia values are reference points for sanity-checking, not calibration targets. Liquipedia rates assume idealised conditions (close distances, no contention) that diverge 5-30%+ from real SC2 at standard map distances. When empirical SC2 data conflicts with Liquipedia, record both values and the delta in `docs/sc2-physics-constants.md`, but always use the empirical value.
- Per-tick delivery deltas must be exact multiples of 5 (mineral cargo). Non-5-multiples indicate a compensation factor artifact.
- SC2 randomises event processing order per game loop ([PySC2 docs](https://github.com/google-deepmind/pysc2/blob/master/docs/environment.md#determinism-and-randomness)). The EM shuffles worker processing order per loop via `Random(42)` in `WorkerSimulation` (#634): mineral workers and gas workers on every loop, and mineral workers once more at the end of a tick, when waiting workers take free patches. See §1b.
- **Rectangular footprints, not radii.** SC2 buildings and resources have rectangular tile footprints on the pathing grid — never radii. Use radii only where SC2 genuinely uses radii (unit-unit collision). For pathing grid obstacles, building collision (`enforceWall`), and edge-point calculations, use rectangular tile footprints from `SC2Data.buildingFootprint()`. See #733.
- **Mining workers do NOT collide with other workers.** SC2 per-loop recording (#826) confirmed: workers walk straight through other workers (0.131u closest approach vs 0.75u collision diameter, 10 consecutive cycles, both gather and return legs). The longer walks at moderate saturation come from workers being sent on to another patch when they reach an occupied dock (§15b VERIFIED). SC2 units route around terrain obstacles (buildings, mineral patches, walls) only; the EM deliberately leaves mineral patches out of its worker NavMesh, because adding them made accuracy worse (#846). All steering code (`applyApproachSteering`, `empiricalShape`, `returnShape`, K/R constants) has been removed (#826). See §15.
- **Isolate to minimum data before calibrating.** Always start physics debugging from one worker, no obstacles, per-loop trace. Add complexity incrementally: one obstacle, then two workers, then full saturation. Never calibrate aggregate statistics (mean walk distance across 36 workers) without first understanding single-worker behavior. Shape-function calibration from aggregate data wasted weeks — a single-worker-plus-obstacle trace revealed the fundamental model gap in minutes.
- **For non-determinism: incremental feature isolation, then collection ordering check.** Test progressively more complex scenarios (economy only → +training → +buildings → +expansion) until the divergence appears — the first failing scenario identifies the trigger. Run three instances, not two (the three-run pattern reveals whether it's a static leak, JIT, or identity-hash ordering). Then search for `IdentityHashMap`, `HashMap`/`HashSet` keyed by objects without `hashCode()` override, and `.values()`/`.keySet()` iteration on them. See §23 for the full methodology.

---

### Walk Distance Accuracy (TorchesAIE)

**1-probe cycle: SC2=105, EM=105.** Fixed in #881 by switching the walk-to-patch target from the rectangular Minkowski boundary (`rectEdgePointFp`, 0.875 tiles from patch center) to SC2's circular ability-range approach (`R_worker + R_patch + R_harvest = 0.85 tiles` from patch center). The 0.025 tile difference (~85 fp along the approach direction) adds the 25th walk step.

**SC2 walk distances (mean trip, deposit to pickup).** Like-for-like baselines (#850) with order targets, 2 launches each, filtered to loops with exactly the target worker count. Old `mineral-Nw` recordings had wrong worker counts at 2.0+ w/p and are superseded.

| w/p | Workers | SC2 mean | Trips | Bottom base | Top base | Source |
|---|---|---|---|---|---|---|
| 1.0 | 8 | 2.92u | 73 | — | 2.92u | `mineral-8w-run1` (original) |
| 1.5 | 12 | 2.96u | 107 | — | 2.96u | `mineral-12w-run1` (original) |
| 2.0 | 16 | 3.162u | 238 | 3.110u (120) | 3.214u (118) | `like-for-like-16w` run3+run4, `extract-walk-distances.py` |
| 3.0 | 24 | 3.948u | 589 | 3.916u (441) | 4.047u (148) | `like-for-like-24w` run3-6, `extract-walk-distances.py` |
| 4.5 | 36 | 4.296u | 284 | 4.359u (142) | 4.234u (142) | `like-for-like-36w` run3+run4, `extract-walk-distances.py` |

Inter-launch spread is 8–19% (SC2 randomises processing order per loop). Trip counts are low (271 valid loops per launch) because training overshoots despite `stop_at` — the Nexus queue produces 1–3 extra workers before the cap takes effect. More launches would narrow the confidence interval.

**Provenance note (commit 63f7d9a4, corrected 2026-12-15):** The original 3.40u figure was introduced in commit 5fd6b05b (#850) with no derivation from the actual recordings. Re-extraction with `profiler/extract-walk-distances.py` (deposit→pickup walked distance, filtered to loops with exactly 16 workers) yields: run3 (bottom base) 120 trips at 3.110u, run4 (top base) 118 trips at 3.214u, trip-weighted combined 3.162u. The table above now uses these verified numbers. The legacy 3.64u (23 trips) figure is preserved alongside — it came from unpreserved extraction code (commit 63f7d9a4) whose trip definition was not recorded. The discrepancy between 23 trips at 3.64u and 238 trips at 3.162u is unresolved.

**Old recordings superseded:** `mineral-16w-run1` had 23 probes (not 16), `mineral-24w-run1` had 28–30 (not 24), `mineral-36w-run1` was 206 loops (under two mining cycles). The old 3.48u/4.43u/3.39u targets are not comparable to the EM's 16/24/36 workers and should not be used.

**Debug bulk-spawn cross-validation (#850).** Separate benchmark: debug_create exact N workers at the Nexus, kill enemies, HARVEST_GATHER to nearest patch, 1100 loops per launch. Workers arrive simultaneously at one patch and SC2 redistributes — a different initial condition from production flow, producing a different steady-state distribution. Not an EM calibration target (EM simulates production flow), but validates SC2's walk physics independently and stress-tests simultaneous-influx handling (#848).

| w/p | Workers | Debug mean | Launches | Trips | Bottom | Top | vs Prod |
|---|---|---|---|---|---|---|---|
| 2.0 | 16 | 3.03u | 2 | 190 | 2.99u | 3.07u | -11% |
| 3.0 | 24 | 3.91u | 4 | 465 | 3.73–4.18u | 4.01u | +7% |
| 4.5 | 36 | 4.13u | 2 | 220 | 4.16u | 4.10u | +20% |

Production flow trains workers sequentially (~272 loops apart), so they fill close patches first and settle into staggered cycles. Debug bulk-spawn creates a simultaneous-arrival wave that forces a different patch distribution via dock collisions on the first loops. The divergence is largest at 4.5 w/p where contention dynamics dominate.

#### Walk physics — implemented and validated

- **Velocity-blend movement model (#885)** — SC2's movement is NOT `dir × speed`. Each loop: speed = clamp(length(v) ± 40, 40, 720); direction re-aimed toward target via heading blend (16·d + 15·normalise(v)); velocity = trunc(w·speed/4096); pos += v. The velocity IS the displacement — no separate scalar speed. Speed feeds back from truncated velocity magnitude (not N×40 off-axis). 15/16 heading decay; the exact rounding is in "How SC2 takes one step" below (#895). Target = patch centre for outbound, town hall centre for return. Validated: one worker is at SC2's exact position on every loop to and from all 8 patches. See `VelocityBlendTest`. F+Dock (`frac=step/dist`) is superseded. All 9 physics constants remain proven exact (#883). 1-probe cycle: SC2=105, EM=105 (#895: eliminated transition-loop overhead — first movement now happens in the phase-transition loop, matching SC2)
- **Chamfered-octagon deposit model (#852)** — `returnTarget` uses `depositEdgePoint(basePos, dockPos, NEXUS_HW, NEXUS_HH, WORKER_DEPOSIT_RADIUS, NEXUS_CHAMFER)`. SC2 5×5 town halls have chamfered corners; the deposit boundary is the Minkowski sum of a chamfered octagon (HW=HH=2.5, chamfer=1.5) with the worker deposit radius (0.375 = probe collision radius, #883). `depositEdgePoint` extends `rectEdgePoint` with a chamfer plane: `t = min(face_x, face_y, chamfer)`. RMSE=0.017u across 8 measured headings (was 0.076u circular). **NEXUS_CHAMFER=1.5 best fit (#871):** chamfer sweep (0.5–2.5 in 0.25 steps) confirms 1.5 is the unique minimum — RMSE=0.017u, next-best 1.25/1.75 at 0.11u. Verified in #871: uniquely determined from 8-heading deposit data, no alternative within 0.1u. The 0.017u residual is from per-heading overshoot variation, not chamfer imprecision (#883)
- **Return target uses dock direction** (#838) — deposit toward docking point (via `miningTarget`), not toward patch center. Confirmed by SC2 profiler: deposit heading matches dock heading at all 8 measured angles
- **Velocity at deposit** — workers start from v=(0,0) at deposit→walk transition (#885). SC2 recordings show first step = 40 fp magnitude (1 accel step from rest). The old model (preserve ACCEL_STEP_FP through deposit) is superseded
- **Total-path deceleration** — `moveOneLoop` computes `totalRemainingDist` through all NavMesh waypoints for the stopping distance check. Workers decelerate based on distance to final destination, not to intermediate triangle-boundary waypoints
- **Circular gather radius (#881)** — walk-to-patch target is a circular approach point from the patch center, not the rectangular Minkowski boundary. `miningTargetFp` computes: `R_gather = R_worker(0.375) + R_patch(0.375) + R_harvest(0.1) = 0.85 tiles` from patch center, projected along the worker→patch ray. SC2's `CAbilHarvest` uses unit-to-unit circular collision radii + ability Range, not the 2×1 pathing footprint. The rectangular boundary was at 0.875 tiles (HH+ARRIVAL_RADIUS); the circular is 0.025 tiles closer (~85 fp along approach), adding the 25th walk step. The measured SC2 dock is 28 fp further than the catalog sum (3510 vs 3482 fp from center) — likely a CAbilHarvest approach buffer to prevent truncation-induced out-of-range on arrival. The speed-gated arrival check (speed ≤ 2×decelStep) is a separate mechanism for low-speed proximity arrival

#### Auto-mining contention — what SC2 does and what the EM does (#840 implemented)

**§15b "VERIFIED" is the authority and holds the evidence; this is the summary. Updated 2026-12-13.** Always record order targets (`HarvestGatherOrderTraceProfilerTest`, `SustainedMiningOrderTraceProfilerTest`) — never infer a worker's patch from positions.

**SC2, verified from unit orders:**

**When a worker's patch changes**

- A worker always walks to the patch its order targets. Nothing is checked before it sets out and nothing changes mid-walk.
- Its target can change only on arrival at that patch's dock, and only if another worker is already there. The new target shows on the next loop (374 of 374). A worker that queues is never retargeted later.
- Arrival is the first loop within 0.375u of the 2×1 footprint, so the outline has rounded corners. The dock point is where the worker's own straight approach line crosses that outline, first loop inside. Workers sharing a patch have no separate dock slots.
- Retargets chain dock to dock (up to 6 hops in one trip).
- There is no home patch. The next trip targets the patch last mined.
- Harvest is a fixed 45-loop timer followed by an 8-loop pause. An interrupted harvest keeps nothing: no partial cargo, and the next harvest takes the full 45 loops. A worker in its pause does not count as an occupant.

**Stay or leave**

- *One worker at the dock:* **the arrival leaves when that worker's loops remaining, plus one if SC2 lists the arrival before it in its unit list on that loop, come to 26 or more, and an acceptable patch exists. Otherwise it stays.** So 24 or fewer stays, 26 or more leaves, and 25 goes either way. 151 of 151 arrivals where the list was recorded. Without the list, at 24 or fewer 173 of 173 stay in the old recordings and 261 of 271 in the controlled runs (the ten are the next-but-one bullet); at 26 or more with an acceptable patch 219 of 219 and 120 of 120 leave.
- *Acceptable* = no retargeted worker already walking to it, and its dock is empty or holds one worker with 24 or fewer loops remaining.
- At 24 or fewer the arrival still leaves when its own patch has 3 workers counting itself and some patch has none tied to it, mined before or not (8 clean leaves, always to that patch). 4 against 1 stays (3 runs), so it is not a difference of 3. A worker on its first walk to a patch does not count for it.
- At exactly 25 the outcome cannot be told from positions or timing. SC2 reorders its unit list on every loop and differently on every launch, and launches with identical positions go both ways (p3: 5 and 5; p0: 2 and 2).
- *Two or more workers at the dock:* **the arrival always leaves, regardless of the harvester's loops remaining. No threshold.** 191 arrivals with at least one prior occupant across all recordings: 189 leave, 2 stay. 60 of the 189 leaves have the harvester at ≤24 loops remaining (where the one-worker rule would stay). The 25-loop gate does not apply. Never to a busier patch (189 of 189). The 2 stays: `cal-p3-b` loop 124 (no acceptable patch — all other patches claimed or busy, forced stay) and `gate1-12w-p0` loop 85 (same-loop pair at a one-occupant dock, the exception below). 18 leaves go to a patch not acceptable by the one-worker definition — in every case no acceptable patch existed, so the worker goes to the best available anyway.
- One leave from a one-occupant dock is unexplained: `sustained-order-16w` loop 3640, to a patch with a worker waiting (#855).

**Which patch it goes to** — the first of these steps that separates the acceptable patches decides:

1. Empty dock before a dock with one nearly finished worker, whatever the distance.
2. A patch not mined in the last 151–189 loops before one that was (144 of 144). In steady mining every patch is recently mined, so this matters only while workers spread out.
3. Lowest whole-number part of the straight-line distance from the worker's position on the arrival loop to the patch **centre**. A patch whose line is blocked by another patch counts as at least one whole number more.
4. A scan of the map: rows two cells high by map y, then x. One map only.

829 of 829 sweep arrivals, 1,235 of 1,235 comparisons between clear patches in the ranking runs where step 2 does not decide, 433 of 434 leaves in the old and controlled recordings (the miss is `fix-p0-q25-b` loop 220, #855). **How much a blocked patch counts has no exact rule:** SC2 changes the amount during a game at an identical position, mostly when a building is removed (13 of 24 removals, 7 of 130 other steps). A leave never goes to a busier patch (374 of 374) and often goes to one that already has a worker at its dock.

**Recording traps**

- A probe pulled off with a MOVE order changes later stay-or-leave decisions at the patches it was tied to (what persists is not determined). Test setups that park probes with MOVE are not clean after the first trial.

**SC2, not determined:** two single leaves (#855); the exact length of the recently-mined memory and the tie order on another map (#854); what SC2's unit list order is inside the engine and whether a fixed random seed repeats it (#857). SC2's internal map of walkable space, which sets the rank of a blocked patch, is not available through the API.

**EM as built (#840 implemented, all four tests green):**

- **SC2 contention rules implemented.** On arrival at an occupied dock, the worker checks `occupant.phaseEndLoop - currentLoop`: if ≥ `CONTENTION_REMAINING_THRESHOLD` (25 loops), it leaves for another patch; if < 25, it stays and waits. The pick ranks every non-depleted patch (including occupied ones) by straight-line distance from the worker's position to the patch dock; a blocked line of sight uses `floor(distance) + 1` instead (`isLineBlockedByPatch`). Workers chain dock to dock — a worker retargeted to an occupied patch retargets again on arrival. **#848 measured:** at 2+ at dock SC2 always leaves (no threshold), but the EM's nearest-patch pick does not filter for less-busy patches, so applying the rule directly causes cascading reroutes at ≥3 w/p (walk distance 3.68 → 12.86u). The 2+ rule is deferred to #850, which must add a less-busy-patch filter to the pick before enabling it.
- Next trip targets the patch last mined (`returnToPatchOrReassign` keeps `assignedPatch`). `homePatch` no longer exists.
- No reroute from the base, and no later reroute while queued (the 30-loop secondary reroute is removed; `DockRetargetTest#queuedWorker_isNeverRetargetedLater`).
- **Dock point (#881, #851 superseded)** — computed per-walk as a circular approach point from the patch center at `R_gather = R_worker(0.375) + R_patch(0.375) + R_harvest(0.1)` along the worker→patch ray. Replaces the old fixed per-patch `rectEdgePoint` with radius 0.353. SC2's `CAbilHarvest` uses circular unit radii, not the 2×1 rectangular footprint. The measured SC2 dock distance (3510 fp from center) is 28 fp more than the catalog sum (3482 fp) — a constant CAbilHarvest approach buffer.
- **Balanced-first initial assignment** — `assignToNearestPatch` for the first `patchCount` workers (one per patch); `assignWeightedPatch` for the rest (worker-to-dock distance scoring from the rally position). Counts use `assignedPatch`.
- **8w distribution `[1,1,1,1,1,1,1,1]`**, **12w `[1,1,2,1,2,2,1,2]`** — SC2 profiler confirmed.
- **Rally-position spawn** (#840, #861 fixed) — `onInitialWorkers` and `onWorkerProducedAtBase` spawn at `rallySpawnPos` (Nexus edge towards the minerals), not at the base centre. `EmulatedGame` passes the base centre; `WorkerSimulation` applies the rally offset once.
- **Settings that do nothing** (#856) — `REROUTE_THRESHOLD_LOOPS` (`starcraft.physics.steering.reroute-threshold-loops`), `WAIT_ABSORPTION_THRESHOLD` and `MIN_APPROACH_AFTER_WAIT` are read by no simulation code. `RerouteDiagnosticTest` and parts of `ContentionCalibrationDiagnosticTest` still sweep them, so those sweeps show no difference whatever the value.
- **Physics engine path now mines (#859 fixed).** Two bugs prevented mining: `PhysicsEngine.moveOneLoop` nulled `targetPosition` on arrival so `isAtTarget()` never fired, and workers participated in collision resolution (radius 0.75) so they were pushed back from docks and deposit points. Fix: restore `targetPosition` in `stepOneLoop`, return 0 from `collisionRadius()`, skip radius-0 bodies in `CollisionGrid.rebuild`. Income rate on the physics path is lower than the non-physics path (~170 vs ~219 minerals in 20 ticks) due to movement model differences (no fixed-point decomposition, different decel formula). Calibration is #850+ work. All accuracy numbers in this document still come from runs with the engine off.

#### Hard Gates — Violation = Stop and Revert

**Gate 1 — SC2 data before geometry changes.** Never change dock, deposit, or interaction distance geometry without SC2 profiler data at the affected heading angles. Record per-loop SC2 positions and verify the actual geometry matches the proposed model.

**Gate 2 — 1.0 w/p ≤5% after any walk change.** At 1.0 w/p there are 0 reroutes — walk distance is pure geometry.

**Gate 3 — No regression at any validated saturation level.** A regression at ANY level is a hard stop — diagnose before committing.

**Gate 4 — 1-probe cycle must still be 105 after any walk change.** The most fundamental invariant.

**Gate 5 — Path first, timing second.** Verify spatial paths match SC2 (deposit/dock positions, walk trajectory) before comparing walk distances or timing. A walk distance match from wrong endpoints is coincidence, not correctness.

#### Physics ladder — work it from the bottom, one rung at a time

Rules: a test that fails first, no tolerance, then commit. A rung is closed only when it equals SC2; anything less stays open with its exact number pinned in a test. Do not work on a level while a rung below it is open.

| Rung | What | State (2026-12-23, #895) | Test |
|---|---|---|---|
| 1a | Stopping line: first loop inside the outline | **Closed.** SC2 workers miss it by as little as 4 fp and take another step; none stops outside | `LiveWorkerCycleTest` |
| 1b | Deposit: land in one loop, first step out in the next | **Closed.** The EM did both in one loop since `d381aed8`, which hid a walk that was then one loop too long | `LiveWorkerCycleTest` |
| 1c | Whole cycles on P1 (straight, level) | **Closed.** 471 of 471 loops at SC2's exact position | `LiveWorkerCycleTest` |
| 1d | Rounding of a single step | **Closed.** All 1884 leg steps and all 132476 different recorded steps that steer straight for their target are exact, and one worker is at SC2's exact position on every loop to and from all 8 patches. The loops still wrong in walks among several workers belong to 1j; the numbers are in `RecordedWalkReplayTest`. Near a corner point (P3) the worker turns at once, see the rule below | `VelocityBlendTest`, `RecordedLegReplayTest`, `LiveWorkerCycleTest`, `RecordedWalkReplayTest` |
| 1e | Turning round a neighbour patch | **Closed for a lone worker.** Every recorded turn (P3, P6, out and back) falls on SC2's loop, P6 is at SC2's exact position on 429 of 429 loops and P3 has SC2's cycles. P4 and P5 go straight: their drift is rounding, not turning. Rule below | `RecordedLegReplayTest`, `LiveWorkerCycleTest` |
| 1f | The 12-worker start | **Closed.** Positions, target and first loop equal SC2 for all 12 on both bases; all 12 first walks are exact from start to end on both bases. Minerals equal SC2 on 28 of the first 40 ticks and are 5 or 10 off on the others (ticks 20 and 40 are equal). Layout below | `GameStartTest`, `DualRunCalibrationTest` |
| 1g | When a worker brakes | **Closed for a lone worker.** 2141 of 2141 decisions equal SC2. Rule below | `BrakeDecisionTest`, `RecordedWalkReplayTest` |
| 1h | A line that reaches the target exactly 0.25 tiles from a neighbour's corner | **Closed: SC2 goes round.** Shown by one worker alone, from (3,0) to P4, where the line meets P4's footprint 0.25 tiles from P7's corner (`lone-s30-p4-a..d`, two launches per base, identical per base). On the bottom base it heads for the point beside the corner, on the top base for the diagonal point (rung 1i). Both walks are exact on every loop | `LoneWalkTest` |
| 1i | One worker: route, braking and corner points | **Closed.** All 2738 loops of the 85 recorded one-worker walks are exact. Rules below | `RecordedWalkReplayTest`, `LoneWalkTest` |
| 1j | Mineral paths: walks among several workers that differ | **Open, start here.** 22 of 4654 walks, 120 loops. Largest groups: to P6 (9 walks, mostly one loop each), to P0 (4, one or two loops each). 37 of the 68 that were open came from the live opponent, see below | `RecordedWalkReplayTest` |
| 1k | Mineral paths: every path there is | Not started. Recorded and exact so far: from the nexus and from chosen start tiles to each patch, and home. To list first, then compare or record: from each patch to every other one (56 pairs, sent on from a full patch), home from every side of a patch, from the place where new workers appear | `RecordedWalkReplayTest` |
| 1l | Gas paths: one worker, each of the two geysers, both bases | Not started. On record: `calibration/cal-gas-walk-perloop-3w.json`, three workers on the left geyser of the top base, every loop from 634 to 6709, no order targets, opponent alive. Missing: one worker alone, the right geyser, the bottom base (recording approved 2026-12-23) | the disabled `oneWorkerGasRate` compared with a rounded Liquipedia rate, to be replaced |
| 2 | Two workers on one patch | **Open, after 1j.** Stay or leave differs on 81 of 3807 recorded arrivals, 29 of them with exactly 25 loops left. The patch chosen differs too, see rung 4 | `ArrivalDecisionTest` |
| 3 | Sharing out: 8, 12, 16 workers. Sent to a patch, find it full, sent on, and the next one full as well | Waits for 1 and 2. One arrival goes against "a forced leave takes the patch with the fewest workers": `corner-s1-a` loop 98 | — |
| 4 | The same at 24 and 36 workers, where being sent on cascades | Waits for 1 to 3. Do not tune: SC2's pick rules are known (§15b). The emulator does not follow them everywhere: outside the `sweep-*` runs it picks another patch than SC2 on 121 of 685 leaves. Replace the disabled `walkDistanceDropsAtHighSaturation` by a comparison with the exact 24- and 36-worker recordings (they exist) | `DockFaceCalibrationTest` gate 7, `ArrivalDecisionTest` |
| 5 | Several workers on gas: one inside, the others wait; three and more per geyser | Waits for 1l and 2 | — |
| 6 | Rebalancing: workers are taken off minerals or gas, killed or added | Waits for 3 to 5. On record: `rebalance-kill1of4` (no order targets, opponent alive), `interrupt-*` (one worker pulled off a harvest) | — |
| 7 | Walking to any point on open ground (MOVE order) | Waits for 1. On record: the legs of the two recordings below | — |
| 8 | Round obstacles: patches, geysers, the nexus, other buildings, several in a row | Waits for 7. On record: `mineral-obstacle-routing`, `nexus-obstacle-routing` (bottom base, 802 loops each) | — |
| 9 | Round cliffs, down ramps, through narrow places | Waits for 8. Needs the walking mesh of the map | — |
| 10 | How a live opponent changes our workers' paths | Open question, last: only when all of the above is right without an opponent and the economy matches. What is known: "A live opponent changes our recordings" below | — |

**Which workers to send, and when.** A rule is read from the smallest run that shows it. Twelve workers at once are noise: they arrive together, wait on each other and are sent on, and one worker's odd loop cannot be told from another's effect.

| Step | Who is sent | When | Settles | Recordings |
|---|---|---|---|---|
| 1 | One worker, alone on the map, to one patch. Then restart SC2 and send it to the next patch, P0 to P7 | One order; it runs free for 3 or more cycles | Walking, rounding, braking, aim, stopping line, deposit: all of level 1 | `debug-create-1w-p0..p7`, `gate1-1w-p0` |
| 2 | Two workers to one patch | The second is timed to arrive with a chosen number of loops left on the first one's harvest | Wait or leave, and for which patch | `pick-p0..p7`, `x25-*`, `arrive-*` |
| 3 | Three, then five workers to one patch, restart for each patch | All on one loop from one spot: they arrive a few loops apart | Who gets the dock, who is sent on, and to where | `side-3w-p1..p7`, `side-5w-p0..p7`, `gate1-5w-p0`, `group-5w-p0` |
| 4 | Seven and eight workers to one patch, restart for each patch | As step 3 | The same with every patch in use | `side-7w-p0..p7`, `side-8w-p1..p7`, `repeat-8w-p0-a..e` |
| 5 | The real start: SC2 orders all 12 itself on loop 0 | Not ours to choose | Nothing. It is the check at the end | `start-12w-a..d` |

- A rule comes from step 1 to 4. A longer or fuller run may only confirm it. If the full run disagrees, go back to the smallest step that shows the difference; do not fit the full run.
- The measure is the route: every loop at SC2's exact position. Income and delivery counts say nothing about it; economy waits until the routes are exact.
- No limit or "close to" in a test unless it has a valid reason, written on that line. Where the emulator is not equal to SC2 the test asks for equality and is `@Disabled` with SC2's value, the emulator's value and the reason. Never put the emulator's own output in as the expected value to get a green test. Not done yet for the 233 limits in `limits-left.txt`.
- Whatever is found goes into a test in the same commit: SC2's recording, the same situation in the emulator, equal output. Then a row in the table below. A finding that only a script has seen is not settled.
- The ladder decides what is worked on. New findings get a rung of their own and wait their turn; tests, tooling and documents are part of a rung, not work in their place. A session starts by naming its rung and ends by giving the number of exact routes before and after.
- When an idea for a rung fails, write it under "dead ends" and go back to the smallest recording. After two failed ideas stop and say so.
- One change at a time: one rung, one test that fails first, everything that already worked still green, commit, then the next.
- Look in `docs/sc2-recordings-index.md` first: the walk may already be on record. After recording, regenerate it.
- One trial per launch, enemies killed, both bases. SC2 remembers earlier trials within a launch.
- Before using a recording count its worker tags, and count how many *different* situations it holds. The 391 one-worker loops of the `sweep-*` files that looked like evidence for the braking rule are one situation, recorded 391 times.

**Settled rules and the tests that hold them.** Nothing counts as settled without a row here. `SettledRulesTest` fails the build when a row names a test or a recording that does not exist, when the test is not part of the default suite, or when a closed rung above has no row. *Held* means: SC2's recording and the emulator's own code give the same answer, and changing the rule on purpose turns the test red. *Open* means they are not equal yet, and every loop or decision that differs is listed. No test here allows a tolerance: `SettledRulesTest` also fails when one of them uses a limit or a closeness, and when a limit is added to any other emulator or playbook test (`limits-left.txt` holds the old ones).

| Rung | Rule | State | Test | Recordings |
|---|---|---|---|---|
| 1a | A walk ends on the first loop inside the outline: footprint plus 0.375 | Held: ±1 fp is noticed | `RecordedWalkReplayTest#everyLoopOfEveryRecordedWalk` | every walk with a known destination |
| 1b | Lands on the deposit point in one loop, steps out in the next | Held | `LiveWorkerCycleTest#depositPointIsReachedBeforeTheFirstStepOut` | `debug-create-1w-p1` |
| 1b | The nexus outline has its corners cut by 1.5 | Held: ±1 fp is noticed | `RecordedWalkReplayTest#everyLoopOfEveryRecordedWalk` | every walk with a known destination |
| 1c | Whole cycles of a lone worker | Held: cycle lengths equal SC2 and every loop is at SC2's exact position, on all 8 patches | `LiveWorkerCycleTest#cycleLengthsEqualSC2`, `LiveWorkerCycleTest#loopsAtSC2sExactPosition` | `debug-create-1w*` |
| 1c | Cargo 46 loops after landing, next step 54 loops after landing | Held | `LiveWorkerCycleTest#getsTheCargoOnSC2sLoop`, `LiveWorkerCycleTest#standsAtThePatchAsLongAsSC2` | `debug-create-1w*` |
| 1d | Top speed 720, acceleration 40, heading blend 16:15, normalise bit by bit, turning at once within 1536 fp of a corner point | Held: every recorded one-worker step to the 8 patches is exact | `RecordedWalkReplayTest#everyLoopOfEveryRecordedWalk`, `RecordedLegReplayTest#singleStepDisplacements` | every walk with a known destination |
| 1e | A line nearer than 0.25 to a neighbour patch is not walked; the worker steers for a point 0.3125 beside or above a corner | Held: ±1 fp is noticed | `RecordedWalkReplayTest#everyLoopOfEveryRecordedWalk` | every walk with a known destination |
| 1j | On every second loop after setting off (1, 3, 5, ...) the worker looks along its line again. If it now comes within 1024 fp of a footprint, it chooses its route anew | Held | `RecordedWalkReplayTest#everyLoopOfEveryRecordedWalk` | `side-8w-p3`, `p3chain-q25-e`, `like-for-like-36w-run2`, `gate1-16w-p0`, `like-for-like-24w-run6` |
| 1j | On the way out, patches and the own nexus are gone round by the points on the mesh edges that leave their corners, first the one whose edge the worker crosses first | Held; of the nexus only the upper right corner is on record | `WalkingMeshTest#pointsRoundTheUpperRightCornerOfTheNexus`, `WalkingMeshTest#thePointBesideP2LiesOnTheEdgeToTheNexus`, `RecordedWalkReplayTest#everyLoopOfEveryRecordedWalk` | `fix-p0-q25-a`, `cal-p3-b`, `rot-p0-q25`, `p3rot-q25-b`, `like-for-like-36w-run3`, `like-for-like-36w-run4` |
| 1e | A moving worker drops the point when it is nearer than its last step was long | Held | `LoneWalkTest#letsGoOfACornerPointNearerThanItsLastStep`, `RecordedWalkReplayTest#everyLoopOfEveryRecordedWalk` | every walk with a known destination |
| 1e | A point above or below a corner is dropped once the line to the goal is clear; a point beside one only on the way to a patch, by the line to its centre | Held | `RecordedWalkReplayTest#everyLoopOfEveryRecordedWalk`, `LoneWalkTest#aPointBesideACornerIsLetGoWhenTheLineToTheCentreIsClear` | every walk with a known destination |
| 1f | The 12 start positions | Held | `GameStartTest#workersStandWhereSC2PutsThem` | `start-12w-*` |
| 1f | All 12 are sent to P4 on loop 0 and leave on loop 1 | Held | `GameStartTest#allAreSentToP4AndLeaveOnLoop1` | `start-12w-*` |
| 1f | Two launches from one base are the same until loop 47 | SC2 only | `GameStartTest#twoLaunchesAreTheSameUntilLoop47` | `start-12w-*` |
| 1f | The first walk of each of the 12 | Held: every loop of all 12 on both bases | `GameStartTest#loopsOfTheFirstWalkAtSC2sExactPosition` | `start-12w-*` |
| 1g | Brakes when position + velocity * n / 2 is inside the outline | Held: 1/256 fp per loop is noticed | `BrakeDecisionTest#brakesOnTheSameLoopsAsSC2`, `LoneWalkTest#brakesWhenTheStoppingPointIsInsideTheOutline`, `RecordedWalkReplayTest#everyLoopOfEveryRecordedWalk` | every walk with a known destination |
| 1h | A line that reaches the target exactly 0.25 from a neighbour's corner is not walked | Held | `LoneWalkTest#goesRoundACornerAtExactlyAQuarterTile`, `RecordedWalkReplayTest#everyLoopOfEveryRecordedWalk` | `lone-s30-p4-*` |
| 1h | A worker among 12 walks as it does alone, and a second launch is the same | SC2 only | `LoneWalkTest#amongTwelveItWalksAsItDoesAlone`, `LoneWalkTest#aSecondLaunchIsTheSame` | `lone-s30-p4-*`, `start-12w-*` |
| 1i | The route is chosen by the whole line to the centre of the patch | Held | `LoneWalkTest#theLineIsMeasuredToTheCentreOfThePatch`, `RecordedWalkReplayTest#everyLoopOfEveryRecordedWalk` | every walk with a known destination |
| 1i | The diagonal point, 906 fp beside and past a corner on the edge of the target | Held: ±1 fp is noticed | `LoneWalkTest#goesRoundACornerAtExactlyAQuarterTile`, `LoneWalkTest#loopsAtSC2sExactPosition`, `RecordedWalkReplayTest#everyLoopOfEveryRecordedWalk` | `lone-s30-p4-*`, `corner-s*` |
| 2 | Stay or leave at a taken dock | Open: every arrival that differs is listed, 81 of 3807. 29 of them have exactly 25 loops left, where SC2 goes either way and the rule is not known | `ArrivalDecisionTest#emDecisionMatchesSC2Arrivals` | every recording with orders except `like-for-like-*` |
| 2 | Which patch it goes to | Open: known for SC2 (§0 above), but the emulator often picks another. Every one that differs is listed | `ArrivalDecisionTest#emDecisionMatchesSC2Arrivals` | every recording with orders except `like-for-like-*` |

Not settled, because no recording decides it: a line that *passes* a neighbour at exactly 0.25.

`RecordedWalkReplayTest` reads every recording in the directory, so a new one is compared with the emulator by itself. Every loop and every arrival that still differs is listed on its own in `profiler/walk-differences.txt` and `profiler/arrival-differences.txt`. To check that a rule is really held, run `break-rules.py` (`docs/guides/test-catalog.md`).

**A live opponent changes our recordings (settled, 2026-12-23).** Every game is played against SC2's computer player. The recorders meant to kill it, but SC2 only gives us the units in sight, so its base lived on. Six games of 12 workers on the top base, with the opponent alive and hidden: from loop 898 or 899 on, four of them show other first three steps home from P6 (towards a point near (517100, 658535) instead of P1's corner point). One of the four changed back by loop 1023. Three games of 3300 loops with the opponent killed, one against each race: none.

- Now `QuarkusSC2Transport.removeOpponent`, set by the Maven profile `sc2`, reveals the map and kills everything but one town hall. Without any building it would lose and the game would end.
- *Without an opponent SC2 repeats itself exactly:* two launches on one base are equal on all 3300 loops for all 12 workers, or differ from loop 47 on by one swap of two workers.
- Of 1377 starting places recorded more than once, 12 gave two different walks. All 12 are home from P6 on the top base, before and after such a change.
- The eight long recordings with a playbook were made again: 43 of their walks differed from the emulator, now 6 do. The emulator was not changed.
- *Not known:* how the opponent does it. A building changing the walking mesh is likely, but not shown. With the opponent alive and the map revealed, six games on the top base against all three races showed nothing up to loop 1023, although it built in all of them. So it is also open whether revealing or killing is what cures it.
- *Dead ends:* our own workers' places at departure, the worker's own history, a pylon of ours, an idle worker.

**Where the routes stand (2026-12-23), and what not to try again.** One worker alone is exact to and from all 8 patches. So is every other recorded one-worker walk. Of all 4739 recorded walks 4717 are exact on every loop (149264 of 149384 loops). The other 22 are walks among several workers, rung 1j.

**How SC2 takes one step (settled, `VelocityBlend`).** Whole numbers only, no fitted constant:

```
normalise(x, y):                                length 1 = 4096
  n = x*x + y*y
  s = bits(floor(sqrt(n))) - 15
  q = floor(2^(31+s) / sqrt(n))                 1/length, 17 bits, rounded down
  t = x >> s (x << -s if s < 0)                 the vector at 15 bits; >> goes towards minus
  p = sum over the bits b of q that are 1:  (t >> k) << (k + b),  k = floor((16 - b) / 2), 0 for b > 16
  result = (p + 2^18) >> 19
length(x, y) = (n*q + 2^(30+s)) >> (31+s)       same q; just above a half it can round down

speed = clamp(length(v) + 40 or - 40, 40, 720)
d = normalise(aim - position)
u = d                 from rest, or when length(aim - position) - speed <= 1536
    0                 when |v|^2 < 4096
    normalise(v)      otherwise
w = normalise(16*d + 15*u)
v = w*speed/4096, cut towards zero;  position += v
```

- So `t` loses one more low bit after every two bits of `q`, always towards minus. That is what looked like a bias of 7/16 and like a shifted halfway point. Which known algorithm multiplies like this has not been identified.
- Evidence: 0 of 132476 different straight steps wrong, and all one-worker corner steps right. Held row by row in `VelocityBlendTest`: `profiler/all-straight-steps.csv.gz` and `profiler/normalise-decided-cases.csv` (the roundings that SC2's steps decide). Cutting two bits of `q` together instead of one leaves 93 wrong.
- The 1536 (0.375 tiles, the worker's radius) is measured to the fp: over 5752 recorded steps near P3's corner points SC2 turns at once with up to 1536.32 left after the step and still blends from 1536.96. A straight walk never gets that close to its aim, which is the centre of the patch or nexus.
- From rest `u = d` and `u = 0` differ on 2 of 3939 different straight steps and on starts home from P3; `u = d` is right on all of them. For a slow worker `u = 0` is right on all and `u = d` wrong on 6.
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

**Rule for braking (settled, rungs 1g and 1i).** Per loop, all in integers:

- SC2 brakes when the point `position + velocity * n / 2` lies inside the target's outline (footprint plus 1536 fp; the nexus with its cut corners).
- n = round(|velocity|) / 40, cut to a whole number, plus 1 when the worker is already braking.
- The direction to the target or to a corner point plays no part. Only the worker's own velocity counts.

Evidence: 0 wrong of 120538 different recorded decisions towards a target, 0 of 4245 last steps, 1 of 14427 while steering for a corner point (`like-for-like-24w-run2` to P1, whose destination is doubtful). At full speed n is 18 from 719.5 fp per loop and 17 below, so the braking distance is about 6480 or 6113.

The earlier form (distance towards the target's centre against rounded speed * n / 2) was wrong on 36 of the 120538. Dead ends: the unrounded speed with that same distance (33 wrong), and the distance along the new heading, after the blend (36 wrong).

**Rule for the start of the game (rung 1f).** The same in all four recordings, two per base:

- The 12 workers stand on whole tiles from the nexus centre, listed in the order SC2 creates them, x and y counted towards the minerals: (3,3) (3,2) (2,3) (3,1) (1,3) (3,0) (0,3) (3,-1) (-1,3) (3,-2) (-2,3) (3,-3).
- On loop 0 all of them already have the same order: harvest P4, the patch nearest to the first worker. P4 is also nearest to the middle of the mineral line; one map cannot tell which of the two decides.
- All take their first step on loop 1. There is no delay and no stagger. They spread out by picking another patch when they find the dock taken.
- The first loop on which two launches from the same base differ is 47, when two workers arrive together and either one may stay.

**Order of work (2026-12-23).** First the walks that still differ (1j). Then record the 138 recordings marked "opponent alive" again. Then the rest of the ladder and the economy. The opponent comes last.

**The corner points lie on the edges of SC2's walking mesh (found 2026-12-23, not yet in the emulator).** SC2 cuts the free ground into triangles between the corners of all footprints. A worker going round a corner steers for a point on the mesh edge that leaves this corner. Measured from all walks that start with such a turn (every point that explains each step to the fp):

| Corner (top base, tiles) | Point, fp from the corner | The mesh edge goes to | Walks used |
|---|---|---|---|
| P0 lower right (126, 165) | (1280, 0), the only one possible | P5 lower left (128, 165) | 119 to P3 |
| P0 upper right (126, 166) | (1280, 0), the only one | P5 upper left (128, 166) | 16 to P3 |
| P2 lower left (130, 161) | (0, -1280), the only one | P1 upper left (130, 160) | 15 to P6 |
| P4 upper left (129, 165) | (-1280, 0), the only one | P5 lower left (128, 165) | 14 to P5 |
| P7 upper left (130, 164) | (-1280, 0), the only one | P4 lower left (129, 164) | 8 to P4, bottom base |
| Nexus right side, upper end (127, 160.5) | (1280, -213), one of 35 possible on each base | P1 upper left (130, 160) | 6 to P0 and P3 |
| Nexus top side, right end (125.5, 162) | (210, 1263) fits, not the only one | P0 lower right? (126, 165) | 1, `nexus-obstacle-routing` |

- The diagonal point (906, 906) is on such an edge too.
- The nexus is an obstacle on the way out. The emulator does not have it in its list, and a worker that starts beside the nexus cuts through its corner. This is 6 of the 31 walks that differ.
- The footprint shapes are in SC2's data (`FootprintData.xml`, `Shape/Offsets`, SC2GameData): patch 2 x 1, nexus the octagon (+-1, +-2.5), (+-2.5, +-1). A free geyser is a square of 2 x 2 tiles, not 3 x 3. With a building on it, it is an octagon (+-0.75, +-1.5), (+-1.5, +-0.75).
- **Checked with a real mesh** (`profiler/walking-mesh.py`: constrained Delaunay triangles between the footprint corners, whole numbers, nothing fitted). All edges in the table are in it. The mesh can be cut two ways at P4 between P7 and P5, and that is where SC2 differs between the bases.
- The same script tries all mesh points on the 31 open walks, on the loops round each difference. In 25 every one of these loops is explained. Beside the nexus SC2 steers first for the edge to P1, then for the edge from the same corner to P2, then for the patch. In the other 6 some loops fit no point: `corner-s1-a`, `corner-s2-a`, `pick-p6-s2-bot1` (first walk), `like-for-like-16w-run2` home from P2, `like-for-like-24w-run6` to P1 and to P7. Many points were tried, so a match over one or two loops proves little; the long runs do.
- An edge that leaves the corner past the footprint's side gives a point 1280 from that side; one that leaves between the two sides gives a point 1280 from the corner. So the point is 1280 from the footprint.
- *What the references say (read again 2026-12-23).* Blizzard's talk (GDC 2011), as summed up in gamedev.stackexchange 191954: A* and a funnel on a constrained Delaunay triangulation, and a unit stores only the next two steps of its path. The clone `liyihai-official/cis5603` (`sc2_pathing/sim/navmesh.py`) shortens every triangle edge along itself by the radius: right at every patch, but (1263, -210) at the nexus where SC2 has (1280, -213). It also turns 1:1 cliff steps into 45 degree edges, to be checked on rung 9. The rule in jdxdev "RTS Pathfinding 3" (corner moved at right angles to the average of its two neighbouring edges) is wrong: (1276, -106) at P0 where only (1280, 0) fits.
- The problem written out for others, with raw positions: `docs/sc2-mesh-question.md`.
- *Open:* when exactly SC2 goes on to the next point. The first points of both routes round the nexus in `nexus-obstacle-routing` fit no edge to a known corner.
- This would also explain how a new building can change paths elsewhere: the mesh is cut again. Not shown.

**Rule for walking round a neighbour patch (rung 1e).** Read from the direction of SC2's own steps in 318 recordings (13105 walks):

- A straight line is walkable when it passes every footprint at more than 0.25 tiles (1024 fp), measured square to the line. When a worker chooses its route, the line counts up to the target's *centre*, also inside the target's footprint: 555 of 556 different recorded starts (rung 1i; measured to the edge, 8 are wrong). A line that ends at the target's footprint exactly 1024 from another is blocked (rung 1h). No recording has a line that passes at exactly 1024. At one corner of P1, 813 workers let go at 1023.8–1024.5 fp and were still holding at up to 1024.4. The spread of half a unit is not explained.
- Otherwise the worker steers for a point 0.3125 tiles beside, or above/below, a footprint corner. A scan of ±40 fp round these points finds no better place.
- **It drops the point when it is nearer than the worker's last step was long** (2026-12-23). 846 different switches on record, at speeds from 276 to 720 fp per loop, none against it. These are the groups in which the worker's steps show the switch itself. In the other 531 the point was given up earlier for another reason (the line is clear, or a mesh point comes next) or merely lay in line with the real aim. Two of those pass a point nearer than their step while seeming to head for it, both in `production-ramp-36w` with the opponent alive: at loop 3874 the steps rule the point out as the aim, at loop 5321 they also fit aims far beyond it. The closest calls: kept at 0.035 fp more than the step, dropped at 0.96 fp less. The earlier fixed 395 was the speed with which most workers come home round P0. A worker with 513 to 595 drops it at up to 570.
- **The second look** (2026-12-23). A straight line creeps nearer to a corner while the worker walks, because steps are rounded. SC2 notices, but only on every second loop after setting off. It turned on steps 13 (`side-8w-p3`, `p3chain-q25-e`), 17 (`production-ramp-36w`, opponent alive) and 23 (`like-for-like-36w-run2`). It walked on along a line under 1024 on steps 12, 12, 16 and, close to the corner, 24 (`gate1-16w-p0`, `like-for-like-24w-run6`). *Dead end:* looking on every loop; it breaks `like-for-like-24w-run6`. The look applies only to a leg that was clear when it began: the short leg between two points of one corner never is.
- **All corner points on the way out come from the mesh** (2026-12-23, `WalkingMesh#pointsOnTheWay`). Until then they were put exactly beside and above each corner; that is right only where the mesh edge is level or upright. With mesh points alone every walk out that was exact stays exact, and 15 more loops become so. The point beside P2's lower left corner is (-1263,-211), on the edge to the nexus, not (-1280,0). The true value is 210.5: a half is rounded away from the corner (39 runs of up to 40 steps). *Open:* 6 runs of 11 or 12 steps, workers sent on in mid-walk, fit 210. At the nexus both fit. *Open:* edges that the mesh could cut two ways are left out, except the diagonal of rung 1i. The way home still uses points beside and above. *Open:* edges that end at a cliff are missing. `corner-s1-a` starts behind the mineral line and goes round P4 along such an edge; it was wrong on 22 loops and is now wrong on 46 (rung 9).
- **The nexus on the way out** (2026-12-23, `WalkingMesh`). A new worker stands 1024 fp from the nexus; its line to P0 or P3 cuts the nexus corner. SC2 goes round it by the points (1280,-213) and (1263,211) from the corner (2.5,1), on the mesh edges to P1 and P2: 1280 fp from the footprint, from its side when the edge runs back along it, rounded up. The same rule gives the 906 of the diagonal point (905.1). 35 other recorded walks whose line cuts the corner are workers sent on in mid-walk; none goes straight past it.
- *Open:* near the first point SC2 changes to the second one early, on the way to P0 only: 2 loops of `rot-p0-q25`, 1 of `like-for-like-36w-run4` and their mirror images. First point let go at 976 and 766 fp (second at 1396 and 1189), kept at 1292 and 1355 (second at 1712 and 1777). On the way to P3 it is kept at 976 and 621. Only two different walks to P0 and one to P3 show it. At P2's corner, where the two points are 1660 apart, the change follows the speed rule in 32 of 32 cases.
- *Open:* a worker that stands still. The emulator skips a point within 395 fp then. One recorded start shows a skip (`corner-s2-a`, 378 fp); the limit is not known.
- *Dead end:* letting a footprint block a line only when the line comes nearer than the worker already is. It changes no walk; the worker of `corner-s2-a` starts 1024.2 fp from the corner, not inside the clearance.
- A point above or below a corner is also dropped as soon as the line to the goal is walkable. A point beside a corner is dropped on the way *to a patch* as soon as the whole line to the patch's centre is clear (rung 1i: four walks keep it at 1019 to 1024.4 fp and let go at 1026 to 1030). On the way *home* it is not dropped: 1047 of 1068 workers coming home round P0 kept it although the line was clear. Why is unknown, and nearly all the evidence for it is that one corner.

**The diagonal point (settled, rung 1i).** Where a neighbour's corner stands on the edge of the target patch there is one more point: 906 fp beside and 906 fp past the corner, inside the target.

- *What it is.* It lies on the straight line from the neighbour's corner to the target's far corner, 1280 fp along it. That line is an edge of SC2's walking mesh through the free half of the target, a square of 1 by 1 tile. (1280 * sin 45 = 905.1; only 906 fits, both ways. Why it is not 905 is unknown.)
- *When it is used.* When the straight line to it leaves the point beside the corner on the corner's side. That point is not needed then. The two are in line when the line passes the corner at 1280 * cos 22.5 = 1182.6 fp. Recorded: beside at 1179.3 and less, diagonal at 1186.0 and more, on both bases.
- *Where it exists.* P0's corner for P3, P4's for P5: always. P7's for P4: on the top base only. The square on P4 has a fourth corner standing on it, P5's, so the mesh can be cut either way there. On both bases SC2's cut runs from upper left to lower right on the map. On the top base that is the edge from P7's corner; on the bottom base it is the other one, and P7's corner has no diagonal point.
- The direction of the cut rests on one square on each of two bases. Another map may show more.
- Dead ends: patch creation order (tags); a full octagon round every corner (past P2 to P6 nine starts would then take a diagonal point and do not).

Evidence: `lone-s30-p4-b` and six walks among several workers became exact on every loop, and the recordings `corner-s1-a` to `corner-s3-c`, made to test this rule with starts on both sides of the limit, follow it.

Dead end: dropping a point beside a corner by the centre line on the way home too. It makes 232 more loops wrong, all home from P3 round P0.

Walks with a wrong aim somewhere: 1191 before, 227 after. 12 of the 227 are lone workers whose goal the checking script guessed wrong; the rest are workers in groups and belong to levels 2 to 4.

A lone worker can have more than one stable cycle: on P0, bottom base, it settles at 105 loops from SC2's recorded deposit point and at 107 from the EM's spawn point. Compare cycles only from a recorded SC2 position.

#### Remaining fix path

In working order (2026-12-13). The queue in `.notes/.plan` follows it.

| # | Issue | Scale | What | Blocked by |
|---|-------|-------|------|---|
| 1 | ~~**#848**~~ | S/Med | ~~SC2 measurement: when a worker leaves a dock that holds two or more~~ | Done — always leaves, no threshold |
| 2 | ~~**#840**~~ | M/High | ~~Put SC2's stay-or-leave rule and patch choice into the EM~~ | Done — four tests green |
| 3 | ~~**#849**~~ | M/Med | ~~A test that runs the recorded SC2 arrivals through the emulator's own decision code~~ | Done — ArrivalDecisionTest replays 3557 arrivals |
| 4 | **#850** | M/Med | Like-for-like SC2 walk baselines at 16, 24 and 36 workers, with order targets | Recordings done, doc updated. Test assertions and old-extraction analysis remain |
| 5 | ~~**#851**~~ | S/Med | ~~Dock point: radius 0.375, first loop inside, per-worker approach line~~ | Done — superseded by circular gather radius (#881). `miningTargetFp` uses `R_worker+R_patch+R_harvest` from patch center |
| 6 | **#852** | M/Med | Deposit point: SC2 varies 2.845–3.034u with heading, EM uses a fixed 2.874u | #851 |
| 7 | **#841**, **#844** | S/Low | Measure again at 2.0 and 3.0 w/p — now within 1% of SC2 baselines. Likely closeable. | #840 done, #850 baselines recorded |
| 8 | **#845** | S/Med | Return leg at 2.0 workers per patch | #850, #852 |
| 9 | **#834** | S/Low | Interaction distance on other town halls (CC, Hatchery) | #852 |
| 10 | **#782** | M/Med | Gas walk at several distances (gas 3 workers +22.5%) | SC2 runs |

Also from the 2026-12-13 audit: ~~**#859**~~ (fixed — physics engine mining), ~~**#860**~~ (fixed — baseline skips 88/106 runs; 18 NavMesh triangulation failures and SCV trace remain), ~~**#861**~~ (fixed — spawn offset). Small and separate: #856 (settings nothing reads), #853 and #858 (recorder faults), #854 (recent-mining length, tie order on a second map), #855 (two unexplained leaves), #857 (fixed random seed), #863 (gas slots after a worker transfer), #864 (small test and config faults), #865 (live economics plugin throws every tick). Not economy: #862 (unit health and shields are mostly placeholders).

**Closed:** #846 (NavMesh mineral patch obstacles — tried, made accuracy worse), #843 (NavMeshBuilder IdentityHashMap non-determinism), #842 (NavMesh hole boundaries), #831 (walk distance contention), #826 (reroute cascade), #830 (return-leg residual), #832 (approach animation stationary), #833 (patch facing 0° not 270°), #835 (mineral routing), #836 (Nexus routing), #837 (patch contention), #810 (NavMesh wall-graze DP), #813 (NavMesh spatial index), #815 (economy path comparison), #620 (delivery timing). **#847** (global redistribution, anchor and dead patches) is still open but its premise was disproved; superseded by #840.

---

### Recording SC2 Baselines

**Always record with `-Psc2`.** The profile also removes the opponent (see "A live opponent changes our recordings" above). Recordings marked "opponent alive" in `sc2-recordings-index.md` were made without that and are to be made again before a rule is drawn from their later loops.

**Record SC2 profiler data (per-loop worker positions for calibration):**
```bash
# SC2 profiler tests are tagged @Tag("sc2") — excluded from default surefire.
# Use the -Psc2 Maven profile to include them.
mvn test -Psc2 -pl quarkmind-sc2 -Dtest=WorkerPhysicsProfilerTest#profileDebugCreate1w
```
SC2 is launched automatically by `QuarkusSC2Transport.connect()` — it reads the executable path from `~/Library/Application Support/Blizzard/StarCraft II/ExecuteInfo.txt`, launches with `-listen 127.0.0.1 -port 8168 -displayMode 0`, and connects via WebSocket. **Do NOT launch Battle.net** — the test drives SC2 directly via the binary, not through the launcher. Maps must be in `~/.quarkmind/maps/` (e.g. `TorchesAIE_v4.SC2Map`). The SC2 binary is x86_64; Rosetta 2 is required on Apple Silicon. Output JSON files land in `src/test/resources/profiler/`.

**Known issue (2026-12-09):** SC2 retail builds Base98310+ broke API mode on macOS (s2client-proto#214). The binary exits with code 1 immediately from CLI. **Workaround:** A sideloaded Base96883 engine at `~/.quarkmind/sc2-96883/` restores API mode. The `%sc2` profile config points `starcraft.sc2.executable-path` at this engine automatically. Profiler tests accept `-Dstarcraft.sc2.executable-path=...` to override.

**If the sideloaded engine is missing (`~/.quarkmind/sc2-96883/` does not exist), rebuild it:**

```bash
# 1. Install mpsc2 in a temporary venv
python3 -m venv /tmp/mpsc2-env
/tmp/mpsc2-env/bin/pip install https://github.com/devindeng94/mpsc2/releases/download/v0.3.4a1/mpsc2-0.3.4a1-py3-none-any.whl

# 2. Patch compat_engine.py for the current retail build (mpsc2 was written for Base98310)
#    In /tmp/mpsc2-env/lib/python3.*/site-packages/mpsc2/compat_engine.py:
#    - Change SOURCE_BUILD to match your Versions/BaseXXXXX directory number
#    - Update SOURCE_SHA256 to: python3 -c "import hashlib; from pathlib import Path; print(hashlib.sha256(Path('/Applications/StarCraft II/Versions/BaseXXXXX/SC2.app/Contents/MacOS/SC2').read_bytes()).hexdigest())"
#    - Line ~174: change `!= '5.0.17.98310'` to `.startswith('5.0.17.')` (or match your .build.info version)
#    - In the verify() function (~line 213): add `if 'download' in item: return` as the first line

# 3. Prepare the compatibility engine
/tmp/mpsc2-env/bin/python -m mpsc2 prepare-macos-compat \
  --installation "/Applications/StarCraft II" \
  --destination ~/.quarkmind/sc2-96883
```

---

## Resolved Issues — Quick Scan

| Symptom | Root cause | Fix | Section |
|---|---|---|---|
| EM charges minerals for initial 12 workers | TrackerIntentExtractor recorded cost for game-setup spawns | `completesAtLoop > 0` guard in EmulatedGame (#751) | §8 |
| Acceleration scaling wrong (×1.4 not ×1.96) | Per-second² quantities need game-speed² | Corrected to ×1.96 (#585, #768) | §1 |
| Deceleration oscillation near targets | Continuous stopping distance v²/(2a) has boundary instability | Discrete stopping distance in SimulatedWorker (#827) | §2 |
| 1-probe cycle 103 loops vs SC2 105 | Fixed-point direction decomposition: per-loop movement truncated 2.2% | toFixed() on movement delta components (#831) | §21 |
| Gas entry at 39% instead of 60% | onFinalApproach used isAtFinalTarget (requires ARRIVAL_THRESHOLD) | Changed to waypoint-emptiness check (#827) | §4 |
| Worker pathing uses flat grid | Missing real terrain data | TorchesAIE pathing grid + NavMeshPathfinder (#733+) | §2b |
| Tick-quantized phase transitions mask bugs | Sub-tick remainder lost at phase boundaries | Sub-tick chaining pattern | §14 |
| Rectangular footprints treated as radii | Buildings/resources use tile footprints, not radii | SC2Data.buildingFootprint() (#733) | §13 |
| Walk extension modeled as worker-worker collision | SC2 workers walk through each other (0.131u, 10 cycles) | Remove applyApproachSteering entirely (#826) | §15 |
| Reroute cascade at 4.5 w/p (+75%) | Steering code modeled non-existent worker collision | Walk extension is from dock-to-dock retargeting on arrival (§15b VERIFIED) | §15 |
| Army units stuck at building edges | NavMesh hole boundary at tile centres, not tile edges | Grid walkability check in `PathfindingMovement.crossesUnwalkable` (#842). The 0.55 hole expansion added with it was set to 0 in `55a698ab` (#846) | §2b |
| EM non-deterministic between fresh instances | NavMeshBuilder `IdentityHashMap.values()` iteration order depends on `identityHashCode` | Iterate JTS `tris` list deterministically instead (#843) | §1b |
| Workers never mine with physics engine on | PhysicsEngine nulls `targetPosition` on arrival; collision resolution pushes workers back from docks/deposit | Restore target in `stepOneLoop`; `collisionRadius()` returns 0; skip radius-0 bodies in `CollisionGrid` (#859) | §0, §2b |
| Worker spawn 5.6u from Nexus instead of 2.9u | Rally offset applied twice — EmulatedGame and WorkerSimulation both computed it | Pass base centre from EmulatedGame; WorkerSimulation applies offset once (#861) | §0 |
| Baseline test silently skips 88 Zerg runs | Starting Larvae mismatch (replay 13 units, emulated 16); exception swallowed | Exclude LARVA from initial match; count and assert skipped runs (#860) | — |

## Current Accuracy

**Mineral walk, as the code stands (post #875/#876/#879).** `WalkDistanceInstrumentationTest#walkDistanceProfile_torchesAIE` (`-Pdiagnostic`). SC2's contention rules in the emulator: 25-loop gate, distance-ranked pick with `floor(d)+1` for blocked patches, `isAcceptable()` candidate filter, `workersAtDock`-based 2+-at-dock, `totalWorkers <= selfTotal` never-to-busier guard.

| w/p | EM workers | EM mean | SC2 (verified) | Delta | Reroutes | Distribution |
|---|---|---|---|---|---|---|
| 1.0 | 8 | 2.73u | 2.92u | -6.5% | 8 | [1,1,2,0,1,1,1,1] |
| 1.5 | 12 | 2.88u | 2.99u | -3.7% | 20 | [1,1,2,1,2,1,2,2] |
| 2.0 | 16 | 2.85u | 3.162u (3.110/3.214) | -9.8% | 28 | [2,2,2,2,2,2,2,2] |
| 3.0 | 24 | 4.29u | 3.948u (3.916/4.047) | +8.6% | 1000 | [4,4,5,2,4,2,2,1] |
| 4.5 | 36 | 4.20u | 4.296u (4.359/4.234) | -2.3% | 1475 | [6,5,6,4,6,3,3,3] |

**SC2 comparison (#850 like-for-like baselines, 4 launches for 24w/36w).** 1.0 and 1.5 use original `mineral-Nw`. 2.0/3.0/4.5 use verified like-for-like recordings with correct worker counts (parentheses: bottom/top base means). The EM numbers above reflect three evaluateArrival fixes (#879): isAcceptable candidate filter, workersAtDock for 2+-at-dock, totalWorkers <= selfTotal for 1-at-dock.

**SC2 switch rate at 24w (3.0 w/p, verified):** 14.1% (83/589 trips, 4 launches, like-for-like-24w run3-6). The EM's per-arrival leave rate matches SC2 (77.7% when lr≥26), but the EM enters lr≥26 on ~100% of trips vs SC2's 25% — driven by uneven distribution, not decision logic.

**Remaining +8.6% gap at 3.0 w/p:** The EM's distribution [4,4,5,2,4,2,2,1] creates longer cycles on busy patches (4×45=180 loops) while under-utilized patches run fast (1×105=105 loops). SC2 maintains bnd≈3 on all patches (mean cycle 139.2 loops vs EM's 164.0). The distribution is self-reinforcing: workers arrive at empty docks (during the 8-loop post-pickup pause) and mine without evaluateArrival firing, locking in the imbalance.

**Old SC2 targets superseded:** The `mineral-16w-run1` recording had 23 probes in the window (not 16), `mineral-24w-run1` had 28–30 (not 24), and `mineral-36w-run1` was 206 loops (under two mining cycles). The old targets (3.48u, 4.43u, 3.39u) are not comparable to what the EM runs and should not be used for calibration.

**Why two old extraction sets existed (#850 investigation):** Two sets of walk distances were extracted from the same `mineral-Nw` files at different times with different (unpreserved) code — Set A: 2.919/2.955/3.482/4.300/~2.98 (from #840 work), Set B: 2.92/2.99/3.48/4.43/3.39 (used in tests and physics doc). They agree at 8w and 16w where the data is clean (correct worker count, 1100 loops) but diverge at 12w/24w/36w where the recordings are flawed. The divergence grows with data-quality problems: 24w has 30 workers in 660 loops with 27.5% reroute rate; 36w has only 206 loops (9–16 trips). Neither set is more correct — both measure the wrong thing. The like-for-like recordings (#850) supersede both.

| Metric | SC2 | EM | Error | Status |
|---|---|---|---|---|
| Gas 3w (100 ticks) | 552 | 676 | +22.5% | Open #782. Measured before the timing constants changed on 2026-12-08; measure again |
| Gas 6w (100 ticks) | 1204 | 1316 | +9.3% | Open #782. Same |

**Resolved:** EM non-determinism (#843) was caused by `NavMeshBuilder` using `IdentityHashMap.values()` to collect triangles — iteration order depended on `System.identityHashCode()` which varies between JVM object allocations. Fix: iterate JTS's deterministic triangle list instead. All 22 self-baseline tests pass with zero divergence.

**Confidence levels:**
- **Calibrated** — validated against oracle replays, real SC2 API measurement, or dual-run comparison
- **Published** — from authoritative community source (Liquipedia, LotV balance data) but not independently validated
- **Estimated** — approximation from community values, needs calibration
- **Placeholder** — stub value, known incomplete or wrong

---

## 1. Game Timing

| Constant | Value | Source | Confidence |
|----------|-------|--------|------------|
| Game loops per second (Faster) | 22.4 | 16 Hz normal × 1.4 | **Published** — SC2 engine spec |
| Loops per tick | 22 | Engineering choice | N/A |
| Tick duration | 0.982s | 22 / 22.4 | Derived |
| Normal-to-Faster multiplier | 1.4× | SC2 engine spec | **Published** |

**Scaling rule:** SC2 data editor stores values at normal game speed (16 Hz). Unit speeds in community sources are pre-scaled ×1.4. Acceleration and other per-second² constants must be scaled by ×1.4² = ×1.96 (not ×1.4) because they are time-squared quantities — each factor of 1.4 in game speed applies twice. Per-second¹ quantities (turn rate) scale by ×1.4. Per-loop profiler validation (#768): measured acceleration = 4.84 u/s² = 2.5 × 1.936 (matches ×1.96 to within measurement noise). See #585 audit, corrected #768.

---

## 1b. Determinism and Randomness

SC2 is "mostly deterministic" with two documented randomness sources ([PySC2 environment docs](https://github.com/google-deepmind/pysc2/blob/master/docs/environment.md#determinism-and-randomness)):

| Source | Scope | Magnitude | Purpose |
|--------|-------|-----------|---------|
| **Update order** | Per game loop | Full event reordering | Cosmetic — makes groups of units look less robotic |
| **Weapon speed** | Per shot | −1 to +2 game steps | Cosmetic — desynchronizes firing in groups |

**Update order** randomizes the processing order of all events within a single game loop. For mining: which worker reaches a patch first, which deposits first, and patch acquisition priority all vary randomly per loop. Despite the randomization, SC2 mining cycles are remarkably uniform: σ=0.58 ticks (5 controlled games, tag-based measurement #634). The observation array reorders workers between ticks — index-based cycle tracking produces phantom transitions and inflated σ=2.54 (measurement bug, fixed in #634).

**Weapon speed** adds −1 to +2 game steps to the cooldown between shots. A 1v1 mirror matchup (e.g. Marine vs Marine) produces a random outcome. Affects combat only, not economy.

**Auto-targeting** is deterministic but complex — based on weapon scan distance, threat level, and assistance. Units prioritize enemies that can return fire, and healers raise their target's priority.

**Replays** work by saving the random seed alongside the action list. Same seed + same actions = identical game. This confirms the randomness is real but seeded.

**EM implementation status:** Worker processing order is shuffled per loop via `Random(42)` in `WorkerSimulation` (#634). Shuffled: mineral workers and gas workers on every loop, and mineral workers once more at the end of each tick for patch acquisition. Fixed seed ensures test determinism; `setSeed()` allows per-game variation. Controlled 12w cycle variance (#752 diagnostic): EM σ=0.85 vs SC2 σ=0.56 — EM is *more* variable than SC2 in controlled conditions. The EM's higher variance comes from walk-time jitter (steering deflection was removed in #826 — §15); SC2's tighter distribution reflects its navmesh A* + local routing behaviors (GDC 2011, James Anhalt). In oracle replays, EM cycle σ=7-10 ticks, dominated by expansion walk distances (σ=4-6). See `docs/benchmarks/cycle-variance-diagnostic.md`. Weapon speed randomness is not yet modeled.

**EM determinism guarantee (#843):** Two fresh `EmulatedGame` instances in the same JVM, with the same seed and same inputs, must produce identical results. This was broken by `NavMeshBuilder` using `IdentityHashMap<Tri, NavTriangle>` — `IdentityHashMap.values()` iterates in `System.identityHashCode()` order, which varies between object allocations. Each `new EmulatedGame()` builds a new NavMesh with new JTS `Tri` objects, so the triangle list had a different order, causing `SpatialIndex.locate()` to return different triangles for boundary points → different A* paths → different walk distances → phase-shifted mining cycles. Fix: iterate JTS's deterministic `tris` list instead of `triMap.values()`. **Rule: never use `IdentityHashMap.values()` or `IdentityHashMap.keySet()` where iteration order affects simulation state.** The same applies to any `HashMap`/`HashSet` keyed by objects that don't override `hashCode()` — use `LinkedHashMap`, iterate the source list, or sort by a deterministic criterion.

---

## 2. Worker Movement

| Constant | Value | Unit | Source | Confidence | Config property |
|----------|-------|------|--------|------------|-----------------|
| Worker max speed | 3.9375 | u/s | SC2 Normal 2.8125 × 1.4 Faster (#883) | **Proven** — exact fp 16128, zero truncation | `starcraft.physics.worker.speed` |
| Acceleration | 4.9 | u/s² | SC2 per-loop profiler (2.5 normal × 1.4² = 4.9; measured 4.84 σ=0.06, N=2239) | **Measured** — #768 per-loop profiler | `starcraft.physics.worker.acceleration` |
| Deceleration | 4.9 | u/s² | SC2 per-loop profiler (measured 4.96 σ=0.06, N=1851) | **Measured** — #768 per-loop profiler | `starcraft.physics.worker.deceleration` |
| Arrival threshold | 0.07 (was 0.17 until #831) | units | SC2 per-loop profiler: workers arrive at ~1.3 u/s, v²/(2a) = 1.3²/(2×4.9) = 0.17u | 0.17u is the measured stopping distance (#768). The EM threshold is 0.07 and, after a move, only counts at a speed of at most 2 deceleration steps (#831) | `starcraft.physics.worker.arrival-threshold` |

**Acceleration note (#768, cross-validated #777):** Corrected to 4.9 (SC2Mapster × 1.96, per-loop profiler validated). The ×1.4 scaling used since #578 was wrong for a per-second² quantity — the correct Faster-speed scaling is ×1.4² = ×1.96. SC2 per-loop velocity profiler (#768, 8w, TorchesAIE, 2239 acceleration + 1851 deceleration observations) directly measured: acceleration = 4.84 u/s² (σ=0.059), deceleration = 4.96 u/s² (σ=0.058). Both match the theoretical 2.5 × 1.96 = 4.9. The EM uses 4.9 for both. Historical: 3.5 from #578, temporarily 10.0 in #634. Cross-validated in #777 (6076 per-loop snapshots at Faster speed): acceleration phase Δv = 0.0096 u/loop² (loops 767-773), matching EM's 4.9/22.4² = 0.00977. Deceleration phase Δv = 0.0100 u/loop². The EM's `speed += ACCELERATION × LOOP_DURATION` with ACCELERATION=4.9 and LOOP_DURATION=1/22.4 is confirmed correct — no additional game-speed scaling is applied.

**Movement profile (#768):** Workers reach max speed (3.9375 u/s) after 1.58 units of acceleration (at a=4.9, distance = v²/(2a) = 3.9375²/9.8 = 1.58u). SC2 per-loop profiler shows trapezoidal velocity profile: 18 loops of acceleration (0→3.9375 u/s), 2-3 loops at max speed, 12 loops of deceleration (3.9375→1.3 u/s). Workers arrive at ~1.3 u/s (not zero), corresponding to a stopping distance of about 0.17u. Workers do not stop at intermediate waypoints; they decelerate by the total remaining path. This models SC2's navmesh pathfinding where workers fly through turns. Walk distances depend on the per-approach rectangular mining target (`rectEdgePoint` with Minkowski sum, `ARRIVAL_OUTLINE_RADIUS=0.375`, #851) and chamfered-octagon deposit target (`depositEdgePoint`, #852). The old formula CC − TH_RADIUS − MINERAL_PATCH_RADIUS is superseded.

**Unit speeds (36 types mapped):** Source: Liquipedia (Faster speed). Unmapped types use default 3.0 u/s.

---

## 2b. Army Movement and Pathfinding

### Unit speeds (36 types)

All speeds at Faster game speed (×1.4 pre-scaled). Source: Liquipedia. Unmapped types use `DEFAULT_UNIT_SPEED = 3.0`.

| Type | Speed (u/s) | | Type | Speed (u/s) |
|------|-----------|---|------|-----------|
| Probe | 3.9375 | | SCV | 3.9375 |
| Drone | 2.95 | | Zergling | 4.13 |
| Marine | 3.15 | | Marauder | 2.25 |
| Stalker | 4.13 | | Zealot | 3.15 |
| Immortal | 3.15 | | Colossus | 2.77 |
| Archon | 3.9375 | | Adept | 3.50 |
| Roach | 3.15 | | Hydralisk | 3.15 |
| Ultralisk | 4.13 | | Baneling | 3.50 |
| Phoenix | 5.61 | | Oracle | 5.61 |
| Void Ray | 3.50 | | Carrier | 1.97 |
| Tempest | 2.63 | | Mothership | 1.97 |
| Observer | 2.63 | | Medivac | 3.50 |
| Mutalisk | 5.61 | | Overlord | 1.40 |
| Overseer | 3.9375 | | Disruptor | 3.15 |
| Siege Tank | 3.15 | | Siege Tank (sieged) | 0 |
| Viking | 3.85 | | Viking (assault) | 2.75 |
| Liberator | 4.72 | | Liberator (AG) | 0 |
| Warp Prism | 4.13 | | Warp Prism (phasing) | 0 |

Confidence: **Published** — Liquipedia.

### Collision radii (17 types)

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

### Physics engine

Army units use the unified physics engine (`PhysicsEngine`, `EmulatedGame.unifiedPhysicsTick()`). Each `em.tick()` runs `LOOPS_PER_TICK` (22) sub-loops. Per sub-loop:

1. **Move** — each non-static body steps toward its target using trapezoidal velocity: accelerate at `a = 4.9 u/s²`, the same for every unit type (known gap: §20 archetypes), decelerate at final target, fly through intermediate waypoints without stopping.
2. **Callback** — worker simulation processes mineral/gas phases at game-loop granularity.
3. **Collision grid rebuild** — spatial hash of all bodies.
4. **Collision resolution** — overlapping body pairs are pushed apart by half the overlap distance. 2 iterations per loop.

Workers implement `PhysicsBody` via `SimulatedWorker` (#859 fixed — `targetPosition` restoration in `stepOneLoop`, collision radius 0, radius-0 bodies skipped in `CollisionGrid`). Army units implement it via `PhysicsUnit`, created lazily in `unifiedPhysicsTick()` via `friendlyPhysicsUnits.computeIfAbsent()`.

| Constant | Value | Source | Confidence |
|----------|-------|--------|------------|
| Sub-loops per tick | 22 (LOOPS_PER_TICK) | SC2 engine spec | **Published** |
| Collision iterations | 2 | Engineering choice | N/A |
| Loop duration | 1/22.4 seconds | Derived | Derived |

### Pathfinding architecture

Workers and army units use different pathfinding stacks:

| | Workers | Army |
|---|---------|------|
| **Pathfinder** | NavMesh funnel (`NavMeshPathfinder`, single zero-clearance mesh) | NavMesh funnel (`ClearancePathfindingMovement`, 7 per-radius meshes) |
| **Obstacle layer** | Mineral patches as circular obstacles (r=0.5) on `TerrainGrid`; portal walkability check in A* | NavMesh containment relaxation + building footprints via `enforceWall()` (#819) |
| **Movement** | `SimulatedWorker.moveOneLoop()` with the engine off (all accuracy tests); `PhysicsEngine.moveOneLoop()` with it on (production, #859 fixed) | `PhysicsUnit` waypoints via `PhysicsEngine` |

### NavMesh construction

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

### NavMesh pathfinding

`NavMeshPathfinder.findPath(from, to)`:

1. **Locate** — `SpatialIndex` grid lookup (O(1) amortised). 8×8 cell grid buckets triangles by AABB; `locate()` checks only the cell's candidates. TorchesAIE: 3.44 µs/lookup (linear scan) → 0.10 µs/lookup (spatial index), 34× speedup (#813).
2. **A\* over triangles** — edge cost = portal distance × sampled movement cost. `averageMovementCost()` samples `TerrainGrid.movementCost()` at 0.5u intervals along centroid-to-portal segments; RAMP tiles cost 1.5× (#806). Skips portals whose midpoints are unwalkable.
3. **Simple Stupid Funnel Algorithm** — produces smooth any-angle waypoints from the portal sequence. Orients portal left/right by cross-product against neighbor centroid.

### Clearance-aware movement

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

### NavMesh rebuild on obstacle changes

`ClearancePathfindingMovement.rebuildMeshes()` rebuilds all 7 meshes from the current `TerrainGrid` state (#811). `PathfindingMovement.rebuildMeshes()` rebuilds its single mesh (#819). Both called from `registerBuildingObstacle()`, `clearBuildingObstacle()`, and `setGeyserResources()` — whenever the terrain grid changes. `EmulatedGame.navMesh` is also rebuilt eagerly on building events (#819). The rebuilt meshes have holes where buildings/geysers are, producing correct navmesh-quality paths around obstacles without fallback. The worker pathfinder is not rebuilt for buildings: workers see them only through the `grid.isWalkable` check on portal midpoints.

Wall-graze (#810) is resolved by polygon inset in `NavMeshBuilder` — the `buffer(-clearance)` step shrinks the navigable area away from wall boundaries by the unit's collision radius. Remaining diagonal staircase corner clips (#819) are resolved by navmesh containment: `PathfindingMovement.crossesUnwalkable` checks both `mesh.locate()` and `grid.isWalkable()`, and `enforceWall` uses `navMesh.locate()` to relax false WALL hits at positions inside the navmesh.

**NavMesh boundary precision:** Douglas-Peucker simplification (ε=0.25) means the navmesh polygon boundary doesn't perfectly cover all walkable tiles at edges, and doesn't perfectly match building footprints at corners. `enforceWall` uses navmesh as a relaxation (override tile false positives when inside navmesh), not as a pure replacement. Building footprint checks (`insideFootprint`) are retained as a precision backstop.

### Army position accuracy (#812/#816)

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

---

## 3. Mineral Mining

**Calibration gap status (written after #826; the current status is in §0):**

| Gap | SC2 target | EM current | Status |
|-----|-----------|-----------|--------|
| Baseline walk (1.0 w/p, TorchesAIE) | 2.92u | 2.85u (-2.5%) | **Shifted** #851/#852 — per-approach dock (0.375) + chamfered deposit removed compensating errors; -0.073u baseline offset filed as #870 |
| Reroute cascade (4.5 w/p) | 3.39u | 2.96u (-12.7%) | **Superseded** by #840; `findBetterPatch` is no longer called (was 5.88u/+73%/1467 reroutes) |
| Contention walk (1.5-3.0 w/p) | 2.99-4.43u | 2.96-4.26u | **Superseded.** The #831 mechanisms (homePatch, timing-aware reroute, saturation-gated suppression) were removed on #840. Open: #840, then #850, #841, #844 |
| Approach animation walk | — | — | ✓ **Closed** #832 — SC2 workers do NOT move during approach. Per-loop data: worker stops at Minkowski boundary, sits motionless 53 loops (45 + 8, §21) (approach+mining+post-pickup), then picks up. EM model is correct |
| Steering model | — | removed | **Removed** #826 — SC2 workers walk straight lines, zero collision; walk extension is from patch selection, not steering |

**Minkowski rectangular mining targets (#826, #851):** Mining targets use `rectEdgePoint` — enlarged rectangular half-extents (patch_hw + worker_radius, patch_hh + worker_radius) = (1.375, 0.875) in the EM for 2×1 mineral patches (`ARRIVAL_OUTLINE_RADIUS` 0.375, #851; was 0.353 `WORKER_DOCK_RADIUS` before #851). Each worker's dock point is computed from its own approach direction (`miningTarget(patch, w.position)`) rather than the fixed base direction. Deposit targets use chamfered-octagon `depositEdgePoint` (#852) — `min(face_x, face_y, chamfer)` parametric with `NEXUS_CHAMFER=1.5` (best fit — chamfer sweep confirms unique minimum, #871). RMSE 0.017u across 8 headings (was 0.076u circular).

**SC2 API collision radii (recorded from live SC2 `getRadius()`):**

| Unit | API radius | Interaction distance (+ Probe 0.375u) |
|------|-----------|---------------------------------------|
| Probe | 0.375u | — |
| Nexus | 2.750u | 3.125u (the EM deposits on a circle of 2.874u; SC2 varies with heading, #852) |
| Mineral patch | 1.125u | 1.500u (= old MINERAL_PATCH_RADIUS; mining uses rect model, not circular sum) |
| Player-side TorchesAIE patches | facing 0.0 rad (0°) | 146/154 patches face 0° → PATCH_HW=1.0 along x, PATCH_HH=0.5 along y. Opponent's 8 patches face 4.7124 (270°) — y-mirror of player's base. EM only simulates player economy, so 0° is the operative facing |

**SC2 interaction distance rules (#834):** Pathfinding uses rectangular tile footprints (probe routes around Nexus at tile_edge + probe_radius, cutting corners). Mining uses rectangular mineral patch footprint + worker radius (Minkowski sum). Deposits are at 2.845–3.034u from the Nexus centre depending on heading (#852); the EM uses a circle of 2.874u. Different rules for different interactions.

| Constant | Code value | Real SC2 | Source | Confidence | Config property |
|----------|-----------|----------|--------|------------|-----------------|
| Mining duration | 22 loops (1 tick) | 22 loops | SC2 per-worker observation: position stable 1 tick (#631). Per-loop profiler (#763): approach+mine = 42.1 loops (σ=11.1, N=77); later per-loop traces give 45 (§21) | **Measured** — #631, validated #763 | `starcraft.physics.minerals.mining-duration-loops` |
| Approach docking | 24.0 loops (uniform) | 24 loops (46 with mining) | SC2 recording (`debug-create-1w-run1.json`): 46 loops of dock stationarity before cargo appears (loops 504–549). 24+22=46. Corrected from 23 in session 2 (#881). Uniform for all patches | **Proven** — SC2 per-loop recording (#881) | `starcraft.physics.steering.approach-animation-loops` |
| Reroute threshold | 30 loops | — | Must exceed docking overhead (22) to prevent rerouting at the moment a patch becomes available. At 22 loops, workers rerouted unnecessarily at 12w (#768) | **Does nothing** since #840: loaded, never read (#856) | `starcraft.physics.steering.reroute-threshold-loops` |
| Mineral cargo | 5 | 5 | Liquipedia | **Published** | — |
| Rich mineral cargo | 7 | 7 | Liquipedia | **Published** | — |
| Max miners per patch | 1 (active) | 1 | SC2 mechanics | **Published** | — |
| Patches per base | 8 | 8 | SC2 map standard | **Published** | — |
| Close patches per base | 4 | 4 | SC2 map standard | **Published** | — |
| Mining start delay | 1 tick | — | Dual-run calibration #401 | **Historical** — removed; workers leave on loop 1 (§0, rung 1f) | — |
| Patch docking overhead | 22 loops (1 tick) | 22 loops | SC2 per-worker cadence: contested − uncontested = 22 loops | **Calibrated** — #631 | `starcraft.physics.minerals.patch-docking-overhead-loops` |
| Post-pickup departure | 8 loops | 8 loops (σ=0) | Per-loop SC2 profiler: first measured as 7 loops after cargo flip (#763), corrected to 8 in `d8316424` (§21). Worker stays at the patch before departing. Deterministic — zero variance across 76 observations (#763) | **Measured** — #763 per-loop profiler | `starcraft.physics.worker.post-pickup-loops` |
| Deposit duration | 0 loops | 0 loops | SC2 deposit is instantaneous — worker moves 0.019u on the loop after dropping cargo (5 deposits verified). The previous 2-loop value was a compensation constant that happened to give 105 cycles with the wrong MAX_SPEED (3.15 zealot speed). With the correct MAX_SPEED (3.9375) and DEPOSIT=0, the cycle is 103 — the gap is from arrival snap, not deposit timing (#883) | **Proven** — SC2 `depositDuration_sc2AndEm` test | `starcraft.physics.worker.deposit-duration-loops` |
| Collision radius (code) | 0.75 | units | PySC2 unit size ~0.75 (diameter). SC2 API `getRadius()` returns 0.375 (geometric radius). Code stores 0.75 for historical reasons | **Calibrated** — #634 | `starcraft.physics.worker.collision-radius` |
| Worker dock radius | 0.375 | units | SC2's dock outline is the 2×1 patch footprint grown by 0.375 (first loop inside it, #851). `ARRIVAL_OUTLINE_RADIUS=0.375` replaced `WORKER_DOCK_RADIUS=0.353` in production (#851). The old 0.353 was measured on one approach line — it's the emergent stopping distance on that heading, not the fundamental radius. Each worker's dock is now per-approach: `miningTarget(patch, w.position)` uses `rectEdgePoint` with 0.375 from the worker's direction. `WORKER_DOCK_RADIUS` is dead in production (stale test references filed as #872) | **Measured** — 24/24 SC2 arrivals within 0.003u of approach line (#851) | `ARRIVAL_OUTLINE_RADIUS` (compile-time) |
| Worker deposit radius | 0.375 | units | Probe collision radius — same as ARRIVAL_OUTLINE_RADIUS. The 8-heading fit can't distinguish 0.374 from 0.375 (RMSE 0.0171 vs 0.0170). Using the proven SC2 API collision radius eliminates a free parameter (#883). Deposit model is chamfered-octagon (#852): `depositEdgePoint` with NEXUS_HW/HH=2.5, WORKER_DEPOSIT_RADIUS=0.375, NEXUS_CHAMFER=1.5. RMSE=0.017u across 8 headings. SC2 deposit distance varies ±6% with heading (2.845–3.034u). **NEXUS_CHAMFER=1.5 verified (#871):** uniquely determined, no alternative within 0.1u | **Proven** (deposit radius = probe collision radius, #883), **Verified** (chamfer, #871) | `starcraft.physics.geometry.worker-deposit-radius`, `starcraft.physics.geometry.nexus-chamfer` |
| Mineral patch interaction radius | 1.5 | units | **Historical** — was the circular edgePoint radius. Mining targets now use `rectEdgePoint` with enlarged half-extents (1.375, 0.875) = Minkowski sum of 2×1 patch + worker radius (#826). Constant still exists in code but `miningTarget()` no longer uses it | **Superseded** — #826 | `MINERAL_PATCH_RADIUS` (compile-time, dead) |
| Close patch distance | 7.0 | units | Synthetic layout: center-to-center distance for close patches. Adjusted from 6.7 after #825 to keep synthetic walks consistent with MINERAL_PATCH_RADIUS=1.5 | **Synthetic** | `CLOSE_PATCH_DISTANCE` (compile-time) |


**Mining cycle decomposition (#620→#631→#634→#661→#707→#763):** Per-loop SC2 profiler (#763, 8w, 77 cycles, 8 workers, TorchesAIE) measured the complete cycle at game-loop resolution:

**Superseded by `d8316424` and §21:** approach + mining = 45 loops (23 + 22) and post-pickup = 8. The 42 and 7 in this table and in findings 2 to 4 below were 3 and 1 loops too low.

| Phase | SC2 measured (#763) | EM current | Source |
|-------|-------------------|------------|--------|
| Walk to patch | 30 loops (σ=5.2, N=76) | ~30 loops | Per-loop profiler: position tracking |
| Approach + mining | 42.1 loops (σ=11.1, N=77) | 20+22=42 loops | Per-loop profiler: arrival→cargo flip |
| Post-pickup departure | 7.0 loops (σ=0, N=76) | 7 loops | Per-loop profiler: cargo flip→departure |
| Walk to base | 31 loops (σ=4.8, N=76) | ~31 loops | Per-loop profiler: position tracking |
| Deposit at TH | 2 loops (1-probe trace) | 2 loops | Per-loop profiler: 2-loop overshoot-reversal mechanism. 8w aggregate showed 0 — the 2 loops were hidden by measurement granularity |
| **Full cycle** | **~115 loops (5.2 ticks)** | **~115 loops** | Deposit→deposit |

**Key findings from per-loop measurement:**
1. **Deposit takes 2 loops** — the probe overshoots the Minkowski boundary, reverses, and deposits on the first outbound loop. This was invisible in 8w aggregate data but clear in 1-probe per-loop traces. The previous 12-loop `DEPOSIT_DURATION_LOOPS` (#661) was compensating for the missing post-pickup animation; the corrected value is 2.
2. **Post-pickup = 7 loops (σ=0)** — after the cargo flip, the worker stays at the patch exactly 7 more loops before departing. Deterministic — zero variance. Not previously modeled.
3. **Approach+mine = 42 loops** — validates the existing 20+22 decomposition. The aggregate-fit calibration got this right.
4. **No approach absorption** — SC2 16w profiler (183 cycles) shows waited workers get the full 20-loop approach on top of their wait time. `pre_pickup = wait + approach(20) + mine(22)`. The approach animation is a fixed 20 loops regardless of wait state.

**SC2 walk distance by saturation (#763 profiler):**

| Saturation | Walk to patch | Walk to base | Total walk | vs 8w |
|------------|--------------|-------------|-----------|-------|
| 8w (1 w/p) | 2.88u / 30 loops | 2.90u / 31 loops | 5.79u | baseline |
| 16w (2.9 w/p) | 3.46u / 37 loops | 3.12u / 32 loops | 6.57u | +13% |
| 36w (4.5 w/p) | 3.34u / 36 loops | 3.13u / 32 loops | 6.47u | +12% |

**SC2 contention walk extension (per-loop profiler, #772):** Walk distance is ASYMMETRIC — walk-to-patch increases dramatically at >2 w/p while walk-to-base stays nearly constant:

| w/p | Walk→patch | Δ vs 8w | Walk→base | Δ vs 8w | Accel |
|-----|-----------|---------|----------|---------|-------|
| 1.0 | 2.92u | — | 2.94u | — | 4.84 |
| 1.5 | 2.99u | +0.06 | 2.99u | +0.05 | 4.84 |
| 2.0 | 3.48u | +0.56 | 3.14u | +0.20 | 4.82 |
| 3.0 | **4.43u** | **+1.51** | 3.13u | +0.19 | 4.83 |
| 4.5 | 3.39u | +0.47 | 3.31u | +0.37 | 4.83 |

**⚠️ REINTERPRETATION (#826):** The walk extension data below is correct — SC2 walks ARE longer at moderate saturation. But the CAUSE is patch saturation cascade (retargeting on arrival at an occupied dock, §15b), NOT worker-worker collision/steering. SC2 per-loop recording confirmed workers walk straight through other workers (§15). The approach steering model that used this data (`applyApproachSteering`, `empiricalShape`, `returnShape`) was invalidated. The extension data is preserved as validation targets for the patch rerouting model.

SC2 walk extension is nonlinear: minimal at 1.5 w/p (+0.06u), significant at 2.0 w/p (+0.56u), dramatic at 3.0 w/p (+1.51u), then drops at 4.5 w/p (+0.47u — fewer reroutes, more waiting). Return-leg walk distance also increases monotonically with saturation (+0.05u to +0.37u). Acceleration is identical at all saturations (4.82-4.84 u/s²).

**SC2 auto-mining distribution (#826 clean-24w recording):** 24 debug-created probes on TorchesAIE produce distribution [6,5,3,3,3,2,2] on 7/8 patches. SC2 does NOT produce even distribution even with simultaneous creation — workers pile up at nearest patches. 15.8% of trips have patch switches. Walk extension at moderate saturation comes from workers walking to their assigned patch, finding it occupied and being retargeted on the next loop. A worker that queues is never retargeted (§15b). The indirection adds walk distance. Tracked in #840.

**EM walk distance validation (#826, pre-#851 — Minkowski rect mining 0.353 + circular deposit 2.874, TorchesAIE). Superseded by #851/#852; current numbers in HANDOFF.md:**

| w/p | SC2 (u) | EM (u) | Delta | Reroutes |
|-----|---------|--------|-------|----------|
| 1.0 | 2.92 | 2.91 | -0.2% | 0 |
| 1.5 | 2.99 | 2.80 | -6.3% | 0 |
| 2.0 | 3.48 | 2.93 | -15.8% | 0 |
| 3.0 | 4.43 | 2.95 | -33.4% | 0 |
| 4.5 | 3.39 | 2.96 | -12.7% | 0 |

The 1.0 w/p match (-0.2%) confirms baseline geometry is correct. Remaining gaps at 1.5-4.5 w/p are from missing contention walk extension (#840, #841, #844).

**Steering model — REMOVED in #826.** The following steering constants, functions, and tests were removed because SC2 profiler data confirmed workers walk straight lines with zero collision. Walk extension at moderate saturation comes from SC2 auto-mining patch selection dynamics (#831), not from steering forces. Removed: `applyApproachSteering()`, `empiricalShape()`, `returnShape()`, K_base/K_return/R constants, `COLLISION_SPEED_FACTOR`, `cumulativeDeflection`, `markActiveMinersAsObstacles()`, worker-worker collision resolution. Prior calibration data for K=0.5/R=2.0 (#829), K_return=0.10 (#828), and returnShape (#828) is historical.

**HISTORICAL, to the end of "Previous (K_return=0.02 with empiricalShape)".** This model and its config properties were removed in #826.

**EM walk distance validation (#786→#787→#825→#829, per-loop instrumentation, K=0.5, R=2.0, MINERAL_PATCH_RADIUS=1.5):**

| w/p | SC2 (u) | EM mean(u) | Delta | Status |
|-----|---------|-----------|-------|--------|
| 1.0 | 2.92 | 3.00 | +0.08u (+2.8%) | ✓ **Fixed** #825 (was +18%) |
| 1.5 | 2.99 | 3.15 | +0.16u (+5.5%) | ✓ within ±6% |
| 2.0 | 3.48 | 3.45 | -0.03u (-0.9%) | ✓ **Improved** #829 (was -4.9%) |
| 3.0 | 4.43 | 4.19 | -0.24u (-5.5%) | ✓ within ±6% |
| 4.5 | 3.39 | 5.94 | +2.55u (+75%) | #826 — reroute cascade |

**Baseline geometry fix (#825):** MINERAL_PATCH_RADIUS increased from 1.0 to 1.5. Workers start the mining animation ~0.5u before the physical patch edge, so the effective edgePoint radius is 1.5. Verified against real TorchesAIE positions (avg 7.08u center-to-center): EM walk = 2.97u vs SC2 = 2.92u (+1.7%). CLOSE_PATCH_DISTANCE adjusted from 6.7 to 7.0 to keep synthetic layout consistent.

**Previous values (K=1.5, R=6.0, MINERAL_PATCH_RADIUS=1.0):** 1.0 w/p +18%, 1.5 w/p +50%, 2.0 w/p +98%, 3.0 w/p +550%, 4.5 w/p +1093%. Four distinct problems: baseline geometry error at 1.0 w/p (#825 — mining interaction radius, now fixed), steering overdrive at 1.5-2.0 w/p (#787 — K_base/R tuning, fixed), return-leg extension (#789 — K_return, fixed), and reroute cascade at 4.5 w/p (#826 — architectural).

**Steering parameter sweep (#787→#829, K sweep, R=2.0 fixed, MINERAL_PATCH_RADIUS=1.5):** Revalidated (#829) after #825 increased MINERAL_PATCH_RADIUS from 1.0 to 1.5. Best fit K=0.50, R=2.0 (combined error 3.7% across 1.0-3.0 w/p). 2.0 w/p error improved from 4.7% to 0.9%. The larger patch radius shortens the total walk (mining target 0.5u closer to base), so stronger K compensates by producing more deflection per loop. At K=1.0, 3.0 w/p explodes to 24.6% — K=0.5 is the last safe value before the nonlinearity causes runaway extension. Original #787 sweep (40-combination K×R grid at RADIUS=1.0) found K=0.10, R=2.0 (combined error 7.6%).

**Steering avoidance model (#769→#828→#829):** Per-loop steering forces (SC2 uses navmesh A* + local steering, GDC 2011 James Anhalt). Approach-leg: `K_base × empiricalShape(w/p)` deflects approaching workers around occupied patches — peaked at 3.0 w/p, matching SC2's nonlinear contention curve. Return-leg: `K_return × returnShape(w/p)` deflects returning workers — monotonically increasing, matching SC2's walker-vs-walker avoidance. A* pre-routing via `markActiveMinersAsObstacles()` retained for global path planning.

| Constant | Value | Source | Confidence | Config property |
|----------|-------|--------|------------|-----------------|
| Steering force constant (K_base) | 0.5 | Revalidated (#829) after MINERAL_PATCH_RADIUS 1.0→1.5: 7-value K sweep across all saturations. Combined error 3.7% (was 4.2% at K=0.1). 2.0 w/p error 0.9% (was 4.7%). All saturations within ±6% | **Calibrated** — #829 (was 0.1, #787) | `starcraft.physics.steering.force-constant` |
| Return steering force constant (K_return) | 0.10 | Calibrated (#828): K sweep over 7 values, minimising combined walk-to-base error across all saturations. kEff at 2.0 w/p doubled (0.011→0.020) vs old K=0.02. Best combined error 0.661. Repulsion sources: all mineral workers at the base (broader than approach miners/waiters only) | **Calibrated** — #828 (was 0.02, #789) | `starcraft.physics.steering.return-force-constant` |
| Steering interaction radius (R) | 2.0 | Walk distance sweep calibration (#787): limits repulsion to immediate neighbors. Shared by approach and return steering | **Calibrated** — #787 (was 6.0, #769) | `starcraft.physics.steering.interaction-radius` |
| Max displacement per loop | 0.5u | Prevents oscillation | **Calibrated** — #769 | (compile-time) |

**Return-leg steering (#789, #828):** Extends `applyApproachSteering()` to also steer `RETURNING_MINERALS` workers. Repulsion sources are all mineral workers at the same base (mining, waiting, returning, approaching, depositing — excluding idle/scouting/building/transferring). Uses separate K_return=0.10 with dedicated `returnShape(w/p)` scaling (#828) and shared R=2.0. The return-leg shape function is calibrated from SC2 return-leg walk extension data, which is monotonically increasing (unlike the approach-leg `empiricalShape` which peaks at 3.0 w/p): `returnShape(1.0)=0, returnShape(1.5)=0.05, returnShape(2.0)=0.20, returnShape(3.0)=0.19, returnShape(4.5)=0.37`. Walk-to-base distance vs SC2 (#772 profiler data, K_return=0.10):

| w/p | EM walk→base | SC2 target | Delta | Extension vs baseline |
|-----|-------------|------------|-------|-----------------------|
| 1.0 | 2.86u | 2.94u | -0.08u (-2.6%) | baseline |
| 1.5 | 2.80u | 2.99u | -0.19u (-6.4%) | -0.06u (SC2: +0.05u) |
| 2.0 | 2.94u | 3.14u | -0.20u (-6.4%) | +0.08u (SC2: +0.20u) |
| 3.0 | 2.98u | 3.13u | -0.15u (-4.9%) | +0.12u (SC2: +0.19u) |
| 4.5 | 3.35u | 3.31u | +0.04u (+1.2%) | +0.49u (SC2: +0.37u) |

**Previous (K_return=0.02 with empiricalShape):** 2.0 w/p extension was +0.05u (SC2 +0.20u, -0.15u gap); 3.0 and 4.5 w/p were within ±0.03u. The dedicated `returnShape` function (#828) improved the shape match — the approach-leg `empiricalShape` peaked at 3.0 w/p, wrong for the monotonically increasing return extension. K_return increased 5× (0.02→0.10) to compensate for the smaller shape values (max 0.37 vs 1.51).

**Collision radius (#634):** 0.75 (diameter 1.5). PySC2 docs confirm SC2 unit size is ~0.75 game units. **Historical usage** — was used by `applyApproachSteering()` for worker-worker collision (removed in #826, §15). `WORKER_DOCK_RADIUS` (0.353) is now the active constant for Minkowski rect mining targets.

**Approach docking (#707→#763):** Approach docking is `APPROACH_ANIMATION_LOOPS` (23 loops; 20 until `d8316424`) — fixed for all workers regardless of wait state. Per-loop SC2 profiler (#763, 16w, 183 cycles) confirmed: waited workers get the full 20-loop approach on top of their wait time (`pre_pickup = wait + 20 + 22`). No absorption occurs. Walk path deviation emerges from obstacle-aware A* pathfinding (#707). **Historical:** wait-time absorption was implemented (#690) but the formula was a no-op (`max(20, 20-waited)` = 20 always). When fixed to `max(0, 20-waited)`, SC2 measurement disproved the absorption model — approach is a fixed animation, not consumed by wait time. The approach compensation stack (#655→#661→#679→#690→#714→#727) was replaced by obstacle-aware A* (#707) and the per-loop profiler validated the result.

**Speed mining and deceleration (#721, #768):** SC2 workers decelerate before reaching targets. Per-loop profiler (#768) shows a trapezoidal profile: workers briefly reach max speed (3.9375 u/s) even at standard distances (~3.5u edge-to-edge) because the corrected acceleration (4.9 u/s²) is high enough. Workers arrive at ~1.3 u/s (not zero), corresponding to the 0.17u stopping distance. Speed mining (issuing move commands to bypass deceleration) gives 10-12% income boost in real SC2. The deceleration overhead is a natural mechanism — a future QuarkMind agent could use speed mining as a legitimate optimisation.

**Effective mining/deposit radii (#690 investigation):** SC2 cadence data at 3 saturations shows workers stop at different effective distances from buildings, varying with saturation:

| Saturation | Workers | Mining radius | Deposit distance | Path deviation |
|------------|---------|---------------|-----------------|----------------|
| 8w (1/patch) | 8 | 1.215u | 3.755u | 0.863 |
| 12w (1.5/patch) | 12 | 1.291u | 3.765u | 0.836 |
| 16w (2/patch) | 13 | 1.623u | 3.559u | 0.905 |

Mining radius increases with saturation (contention effect — workers compete for approach angles). Per-patch mining radius varies 0.9–1.6u at 8w and 0.9–2.8u at 16w with no distance correlation — determined by rectangular patch geometry and approach angle, not distance. Fixed effective radius constants do not work across saturations; Minkowski rectangular mining targets (#826) model the angle-dependent stop distance correctly. Walk model gap at moderate saturation comes from SC2 auto-mining patch selection creating uneven distribution (#840), not pathfinding.

**Wait-then-reroute — REMOVED on #840, kept as history (#636, #768).** SC2 never retargets a queued worker (§15b). Workers waiting at an occupied patch for longer than `rerouteThresholdLoops` (default 30.0, config: `starcraft.physics.steering.reroute-threshold-loops`) scan for idle patches at the same base. Threshold must exceed `PATCH_DOCKING_OVERHEAD` (22 loops) — at 22, workers rerouted at exactly the moment the patch became available, causing unnecessary long walks at 12w (67 reroutes, max walk 329 loops). At 30, zero reroutes at 12w (#768). Reroutes only when estimated travel time < estimated remaining wait. Permanent reassignment — worker's `assignedPatch` is updated. 12w diagnostic shows 31 reroute events per 304 ticks (post-#655). At 2 workers/patch (16w optimal saturation), the lockout bypass (#655) means waiting workers start mining immediately when the active miner departs — wait time ≈ 22 loops, equal to but not exceeding the threshold, so no rerouting triggers. This is correct: SC2 workers at 2/patch alternate efficiently without rerouting (#662).

**Patch docking overhead:** After a miner departs a mineral patch, the patch is locked for 22 loops (1 tick) before the next worker can start. Measured from SC2 per-worker cadence data: contested cycles (deposit→pickup) take exactly 1 tick longer than uncontested cycles (88 vs 66 loops). In the EM the lock applies only to a worker that has not waited.

**Volume-based transfer investigation (#631):** SC2 mining is fixed-duration, all-or-nothing. Community sources document the occupation time as a fixed 1.99 seconds. SC2 observation data (clean 436-tick run) shows uniform cycle durations (mean=3.5, min=3, max=4 ticks) with no shortened cycles near depletion. Workers play the full mining animation regardless of remaining patch minerals, then pick up min(5, remaining) at the end. No rate-based transfer during the animation.

---

## 4. Gas Harvesting

| Constant | Code value | Real SC2 | Source | Confidence | Config property |
|----------|-----------|----------|--------|------------|-----------------|
| Gas harvest duration | 31.7 loops (1.415s) | 32 loops (1.43s) inside geyser | Liquipedia 1.415s; SC2 profiler confirms 32 loops inside (#665) | **Published** — Liquipedia + #665 | `starcraft.physics.gas.harvest-duration-loops` |
| Gas approach docking | 11.5 loops (0.51s) | (entry animation + path deviation) | Dual-run sweep against 3w/6w baselines (#689, was 12.5 in #677) | **Does nothing** since `87e11d11` (#777): loaded, never read. Was calibrated in #689 | `starcraft.physics.gas.approach-docking-loops` |
| Gas deposit congestion | 0.0 (removed) | — | SC2 dual-geyser shows no throughput penalty vs 2× single-geyser (#696). Previous 4.0 loops/worker penalized throughput that SC2 doesn't penalize | **Removed** — #696 | `starcraft.physics.gas.deposit-congestion-per-worker` |
| Gas deposit lock | 8.0 loops | — | Deposit lock prevents immediate re-entry | **Default** | `starcraft.physics.gas.deposit-lock-loops` |
| Gas building radius | 1.5u | 1.69u (Assimilator API radius), 1.5u (3×3 tile half-footprint) | Rectangular footprint per CLAUDE.md rule (#775). SC2 API `Unit.getRadius()`=1.69 is the collision radius, not the pathing edge | **Calibrated** — #775 | `GAS_BUILDING_RADIUS` (compile-time) |
| Gas cargo | 4 | 4 | Liquipedia | **Published** | — |
| Max workers per geyser | 3 | 3 | SC2 mechanics | **Published** | — |
| Gas geyser distance (seeded) | ~7.6u from town hall | — | SC2 dual-run (TorchesAIE_v4) | **Calibrated** — #597 | — |
| Gas geyser distance (SC2 API) | 5.7u and 8.5u | — | SC2 observation API | **Calibrated** — #602 | — |
| Inter-geyser distance (same base) | 4.0u (some maps) | — | Oracle replay analysis (451 pairs, 118 replays) | **Measured** — #671 | — |
| Geyser angular separation (from TH) | min 29.7° (Mothership LE) | — | Survey of 744 replays, 51 maps, 1488 base pairs | **Measured** — #693 | — |
| Walk path separation (closest) | ~2.0u (all maps) | — | Midpoint estimate across close-angle maps; > COLLISION_DIAMETER (1.5u) on all maps | **Measured** — #693 | — |
| Gas entry speed fraction | 0.6 (60% of max speed) | ~0.106 u/loop = 60% of max | SC2 per-loop data (#777): entry at 0.106 u/loop during deceleration | **Measured** — #784 | `starcraft.physics.gas.entry-speed-fraction` |
| Gas entry distance (derived) | 0.57u from gasTarget | — | Derived: (0.6 × MAX_SPEED)² / (2 × DECELERATION) = 2.364² / 9.8 | Derived from entry speed fraction | — |

**Edge-to-edge gas walks (#665, #672, #768, #775):** Gas workers walk to building edge points using reduced radii: `GAS_BUILDING_RADIUS - ARRIVAL_THRESHOLD = 1.43` and `TOWN_HALL_RADIUS - ARRIVAL_THRESHOLD = 2.68` (ARRIVAL_THRESHOLD=0.07). GAS_BUILDING_RADIUS uses the 3×3 tile half-footprint (1.5) per CLAUDE.md rectangular footprint rule (#775). SC2 API Unit.getRadius()=1.69 is the collision radius; the tile footprint is the correct edge-point basis. Nexus radius=2.75 (SC2 API).

**Gas harvest duration decomposition (#665, #677, #689, #695, #775):** SC2 profiler (per-game-loop tracking, `GasCycleProfilerTest`) confirms the time inside the geyser is exactly 32 loops (1.43s), range=32-32 across 50 cycles. The EM uses `GAS_HARVEST_DURATION_LOOPS=31.7` (Liquipedia's 1.415s). **Not in the code since `87e11d11` (#777); the rest of this paragraph is history.** The approach animation (`GAS_APPROACH_DOCKING_LOOPS=11.5`) ran OUTSIDE the geyser (#775): the worker stands at the geyser door for the approach duration before entering. The geyser is occupied only during harvest (31.7 loops), not harvest+docking. The approach timer starts on arrival and runs in parallel with any geyser wait — if a worker queues while the geyser is occupied, the approach completes during the wait (natural absorption). This prevents geyser rotation degradation for multi-worker configurations while adding correct per-trip overhead for walk-limited (1w/2w) scenarios.

**SC2 gas cycle decomposition (#665, #682, #684 — TorchesAIE_v4, 3w on 1 geyser):**

| Phase | SC2 observed | EM (post-#784) | EM (post-#775) | EM (#682) |
|-------|-------------|----------------|----------------|-----------|
| Walk to geyser | 46 loops (2.1 ticks) | ~46 loops (entry at 0.57u from target) | ~30 loops (a=4.9, r=1.5) | 34 loops |
| Approach at door | (implicit in walk) | 0 (removed in `87e11d11`) | 11.5 loops (outside) | 0 |
| Wait at entry | (implicit in walk) | ~6 loops | ~6 loops | 2 loops |
| Inside geyser | 32 loops (1.5 ticks) | 31.7 loops (harvest only) | 31.7 loops (harvest only) | 32 loops |
| Walk to base | 52 loops (2.4 ticks) | ~47 loops (starts from rest, full decel) | ~30 loops (a=4.9, r=1.5) | 36 loops |
| Deposit | (included in walk) | 2 loops today (0 until `423e2515`) | 0 loops (#768) | 12 loops |
| **Full cycle** | **~131 loops (6.0 ticks)** | **~109 loops (est.)** | **~109 loops (est.)** | 116 loops |

**EM (#775) outside-approach model — removed in `87e11d11`, history:** `GAS_APPROACH_DOCKING_LOOPS=11.5` now models entry animation OUTSIDE the geyser — the worker stands at the geyser door for 11.5 loops before entering. The geyser is occupied only during harvest (31.7 loops), not harvest+docking. The approach timer starts on arrival and runs concurrently with any geyser wait — natural absorption when workers queue. For 3w rotation at close distances, workers wait long enough to absorb the full approach. Result: 3w at 5u = +1.6% vs Liquipedia (was -3.7%), 1w at 5u = +16.2% (was +25.2%). DualRun 3w at 7.62u = -17.5% (was -12.5% — radius increase added walk time). Gas deposit congestion model removed (#696). Deposit lock: a lock of 0 to 16 loops does not change 6w output (#698, closed).

**Deceleration-aware geyser entry (#784, fixed #827):** SC2 per-loop data (#777) shows gas workers enter the geyser at ~60% of max speed (0.106 u/loop = 2.37 u/s) during the deceleration phase. The geyser absorbs the worker before it fully stops, saving ~6 loops per approach vs the return walk (which requires near-stop at the deposit). The EM models this via `GAS_ENTRY_SPEED_FRACTION=0.6`: when the worker is on its final approach segment (no waypoints remaining) and within `entryDist = (0.6 × MAX_SPEED)² / (2 × DECELERATION) = 0.57u` of the gasTarget, it enters the geyser immediately. Worker speed is reset to 0 on geyser exit. #827 fixed two bugs: (1) the deceleration decision used continuous stopping distance v²/(2a) which oscillated at the boundary — replaced with discrete stopping distance; (2) the `onFinalApproach` check used `isAtFinalTarget()` (requires dist ≤ ARRIVAL_THRESHOLD, 0.17u then), preventing entry until the worker had nearly stopped — changed to check waypoint emptiness directly. Post-fix: EM entry speed = 61% of max (was 39%), matching SC2's 60%. Deferred: #782 (record gas walks at multiple distances) would validate whether the entry speed fraction varies with geyser distance.

**Remaining gas over-production (#827 status):** DualRunCalibrationTest gas 3w shows EM over-produces by 22.5% (SC2=552, EM=676 at 100 ticks). Real terrain pathing is confirmed working (NavMesh on TorchesAIE). Walk distances are NOT the cause — the gap is in gas cycle phase duration calibration. Recording SC2 per-tick gas worker positions (#777) would reveal which phase is too fast. The 676 was measured before the timing constants changed on 2026-12-08, which gas also uses.

**Gas walk ARRIVAL_THRESHOLD compensation (#672):** Gas walk targets use reduced building radius (`GAS_BUILDING_RADIUS - ARRIVAL_THRESHOLD` and `TOWN_HALL_RADIUS - ARRIVAL_THRESHOLD`) so the ARRIVAL_THRESHOLD stopping distance lands the worker at the actual building edge.

**#682 dual-geyser gas surplus — serial geyser access:** The root cause of the 6w surplus was the EM allowing all 3 workers inside the geyser simultaneously (`MAX_WORKERS=3` in `canEnter`). Liquipedia confirms: "Only one worker can be inside the building collecting at any one time, but multiple workers can be queued up to mine from it." Fix: `GasSlot.MAX_INSIDE=1` serialises geyser access — workers queue outside and enter one at a time. Combined with per-loop gas worker processing (matching SC2's unified per-loop model), gas worker shuffle, and per-base deposit lock (8 loops).

**#689→#696 dual-geyser asymmetry — congestion model removed:** The original #689 congestion model (4.0 loops per extra worker) was designed to explain a dual-geyser throughput penalty. But SC2 5-run data (#688) shows dual-geyser is *more* efficient than 2× single-geyser (mean 1140 vs 2×552=1104 = +3.3% bonus). The congestion model was fighting reality — removed in #696, improving 6w gas from −10.9% to −2.8% vs mean. The per-base deposit lock is not the cause of the rest: 0 to 16 loops give the same output (#698, closed).

**Liquipedia reconciliation (https://liquipedia.net/starcraft2/Resources):**

**Empirical-first principle:** Where SC2 recordings or oracle replay data conflict with Liquipedia, we follow empirical. Liquipedia values are reference points for sanity-checking, not calibration targets. Liquipedia rates assume idealised conditions (close distances, no contention) that don't match real SC2 games — e.g., mineral and gas rates diverge 5-30%+ at standard map distances. Record both values and the delta; never silently replace empirical with Liquipedia.

**Speed conversion:** Liquipedia times are real seconds at Faster speed (22.4 game loops/s). Convert: `loops = seconds * 22.4`. All EM constants are in game loops.

#### Gas — Liquipedia vs EM

| Parameter | Liquipedia | Loops | EM value | Delta | Rationale |
|-----------|-----------|-------|----------|-------|-----------|
| Inside geyser time | 1.415s | 31.7 | 31.7 (`GAS_HARVEST_DURATION_LOOPS`) | 0% | Direct match. SC2 profiler confirms 32 loops inside (#665) |
| Gas cargo | 4 | — | 4 (`GAS_CARGO`) | 0% | Direct match |
| Serial access | 1 at a time | — | 1 (`GasSlot.MAX_INSIDE`) | 0% | Direct match (#682) |
| Max gas rate | 169.61/min | 31.7/delivery | — | — | Theoretical (zero walk time) |
| 1w gas rate | 61/min | 88.1/delivery | 58.0 at 5u | -4.9% | Walk-limited; matches at close distance (#685) |
| 2w gas rate | 123/min | 43.7/delivery | 116.7 at 5u | -5.1% | Walk-limited; matches at close distance (#685) |
| 3w gas rate | 163/min | 33.0/delivery | 165.6 at 5u | +1.6% | Rotation-limited: workers queue at entrance, docking overlaps with wait time (#695). Matches Liquipedia |
| 2x3w gas rate | 325/min | 16.5/delivery | 330.5 at 5u | +1.7% | Follows from 3w fix. 0% throughput loss at 5u (#695) |

#### Minerals — Liquipedia vs EM

| Parameter | Liquipedia | Loops | EM value | Delta | Rationale |
|-----------|-----------|-------|----------|-------|-----------|
| Occupy time | 1.99s | 44.6 | mining(22)+approach(23)=45 | ~0% | Liquipedia measures total time at patch; EM decomposes into mining animation + approach docking |
| Pause before return | 0.3571s | 8.0 | post-pickup=8 loops | 0% | Liquipedia measures patch pause; the EM's post-pickup departure is the same 8 loops. The deposit is a separate 2 loops. Previous deposit=12 was compensating for missing post-pickup |
| Mineral cargo | 5 (7 rich) | — | 5 (`MINERAL_CARGO`) | 0% | Direct match |
| Max rate / 8 fields | 1206/min | — | — | — | Theoretical (zero walk time) |
| 16w rate | ~925/min | — | ~912 at tick 304 | -1.4% | Dual-run calibration (#661) |
| 24w rate | ~1140/min | — | ~1108 at tick 304 | -2.8% | Dual-run calibration (#661) |

#### MULE — Liquipedia vs EM (trip-based)

| Parameter | Liquipedia | EM (trip-based) | Delta | Source |
|-----------|-----------|-----------------|-------|--------|
| Cargo per trip | 25 | 25 (`MULE_MINERAL_CARGO`) | 0% | **Empirically verified** (#726): 25 gives +1.4% vs SC2, 30 gives +12.3%. 13 trips × 25 = 325 min/lifetime |
| Mining overhead | — | 20 loops (`MULE_MINING_OVERHEAD_LOOPS`) | — | Calibrated from SC2 dual-run MULE isolation baseline (#717) |
| Total yield | 225 minerals | ~263 (3615-3352 worker baseline at tick 305) | **+17%** | EM trip-based at standard distances; Liquipedia assumes ideal short distance |
| Isolation delta | — | -0.1% (EM=3560 vs SC2=3565) | — | MULE isolation playbook (#717, improved by #766 tile-center snap fix) |
| Lifetime | 64s | 1452 loops (64.8s) | +1.3% | SC2 dual-run calibration (#613) |
| Mining model | trip-based | trip-based (walk→mine→deposit→repeat) | — | Replaced flat rate (#717); uses WorkerSimulation movement physics |

**Gas rate MAPE improvement (#675):** vespeneCollectionRate MAPE at 5-min dropped from 29.9% to 15.3% (aggregate, 236 player runs). Per-race: Protoss 16.1→15.2%, Terran 24.0→13.2%, Zerg 31.8→25.4%. Zerg residual is variance-driven (per-replay cycle differences), not systematic bias.

**Seeded geyser positions (all races):** (15,11) and (11,15) relative to town hall at (8,8) = 7.6u symmetric. **SC2 API positions (#602):** real geysers on TorchesAIE_v4 are asymmetric — 5.7u and 8.5u from Nexus center (avg 7.1u). All 10 calibration baselines now include 32 geyser positions (full map); `DualRunCalibrationTest` filters to the 2 within 12u of the town hall.

**Inter-geyser distances (#671):** Across 118 oracle replays (451 geyser pairs), 8.9% of pairs are less than 5.0u apart. The dominant cluster is at exactly 4.0u — two geysers on the same axis separated by 4 tiles. Min=0.0 (rebuilt geysers), P5=4.0, median=14.9, max=164.8. The old position-based gas slot dedup (`distance < 5.0`) rejected the second geyser at these bases, causing 14% gas building under-count at 5-min. Fixed by tag-based dedup in #671.

**Geyser angular separation survey (#693):** Across 744 replays (51 maps, 1488 base pairs), 8/51 maps have close-angle geysers (<40° from TH center). Tightest: Mothership LE at 29.7° (4.0u inter-geyser), Turbo Cruise '84 LE at 31.9° (4.0u). However, the minimum walk path separation at the midpoint is ~2.0u across all maps — above the 1.5u COLLISION_DIAMETER. Walk collision between cross-geyser workers is not physically possible on any map in the ladder/tournament pool. The congestion model (#689, later removed in #696) was the correct mechanism for the dual-geyser asymmetry.

---

## 5. Mineral Patch Geometry

| Constant | Value | Source | Confidence | In code |
|----------|-------|--------|------------|---------|
| Close patch distance | avg 6.6 units | Oracle replay mineral positions | **Calibrated** — #567 | — |
| Far patch distance | avg 7.6 units | Oracle replay mineral positions | **Calibrated** — #567 | — |
| Default close patch distance | 7.0 units | #651 measured 6.7 on TorchesAIE_v4; raised to 7.0 with the larger patch radius in #825 | **Calibrated** — #651, #825 | `MineralPatch.CLOSE_PATCH_DISTANCE` |
| Default far patch distance | 7.5 units | SC2 API positions (TorchesAIE_v4 mean of 4 far patches) | **Calibrated** — #651 | `MineralPatch.FAR_PATCH_DISTANCE` |
| Patch distance (config) | 7.0 units | SC2 dual-run calibration sweep — used by explicit `setMineralPatchResources()` | **Calibrated** — #599 | `starcraft.physics.minerals.patch-distance` |
| SC2 API distances (TorchesAIE_v4) | 6.0–7.6u (center-to-center), mean 7.08u | SC2 observation API | **Calibrated** — #605 | — |
| Close patch minerals | 1500 | SC2 standard | **Published** | — |
| Far patch minerals | 750 | SC2 standard | **Published** | — |

**SC2 API patch positions (#605):** All 10 calibration baselines now include exact mineral patch positions from the SC2 observation API (154 patches per map). The DualRunCalibrationTest injects these via `setMineralPatchResources()` before `reset()`, so the EM uses real distances instead of the default 7.0u uniform distance. TorchesAIE_v4 starting base patches are 6.02, 6.50, 6.80, 7.16, 7.43, 7.50, 7.57 and 7.63u from the Nexus centre, in line with the oracle replay averages. (An earlier version of this section said 3.0–5.9u; that does not match `profiler/patch-geometry-torchesaie.json`.)

---

## 6. Mining Efficiency Factors

**Factor removed (#623).** Edge-to-edge walk distances, decomposed mining phases (approach=24, mine=22, post-pickup=8, deposit=0), transition loop cost (#661), and worker stagger (6.1 loops) produce correct mineral totals without compensation. Collision speed factor disabled (1.0) since #661. Lateral dodge collision model replaced by per-loop steering avoidance (#769), subsequently removed in #826 — walk extension comes from SC2 auto-mining patch selection (#840), not worker collision (§15). All races use factor 1.0.

Previous per-race factors (Protoss=0.997, Terran/Zerg=0.984) were from oracle replay MAPE sweep, which conflated worker allocation differences with physics. The dual-run isolates physics and shows no race-specific difference.

### Saturation curve accuracy (TorchesAIE, real terrain, fresh SC2 baselines, #768)

Measured before the timing constants changed on 2026-12-08; measure again before relying on it.

| Workers | w/patch | SC2 minerals | EM minerals | Mineral Δ |
|---------|---------|-------------|------------|-----------|
| 4w | 0.5 | 1165 | 1290 | **+10.7%** |
| 6w | 0.8 | 1745 | 1795 | **+2.9%** |
| 8w | 1.0 | 2315 | 2380 | **+2.8%** |
| 10w | 1.3 | 2870 | 2875 | **+0.2%** |
| 12w | 1.5 | 3410 | 3300 | **-3.2%** |

Sweet spot: 6-12w within ±3%. 10w near-exact (+0.2%). 4w outlier (+10.7%) position-dependent — baseline at different spawn position with different patch geometry.

**Previous results (pre-#768, offset coordinates, a=3.5):** 4w +3.6%, 6w +2.7%, 8w −0.2%, 10w +1.8%, 12w −0.3%.

### SC2 dual-run gas calibration (fresh baselines, #768)

Gas baselines re-recorded from SC2. Re-swept in #771 (closed): 3w −12.5%, 6w −13.6%. Approach docking has been unused since `87e11d11`.

**MULE trip-based mining (#717).** Replaced flat-rate MULE income (277.8 min/min) with trip-based mining: MULEs walk to nearest mineral patch, harvest 25 minerals per trip (`MULE_MINERAL_CARGO`), walk back to town hall, deposit, repeat until expiry. Uses WorkerSimulation movement physics but doesn't claim patches or participate in collision resolution. Mining overhead calibrated at 20 loops (`MULE_MINING_OVERHEAD_LOOPS`) to match SC2 baseline. Delta reduced from +3.4% to +1.4%.

**6w gas multi-run variance (#688, #696):** 5 SC2 runs produce bimodal vespene at tick 304: {1044, 1204, 1204, 1044, 1204}. Mean=1140, σ=78.4, CV=6.88%. Baseline updated from outlier (1012) to run-2 (1204, dominant mode) in #696. SC2's random worker-to-geyser assignment creates two distinct outcomes per game — the EM tracks the lower mode (1044), suggesting its worker-to-geyser routing matches the less-efficient SC2 pattern. Baselines in `calibration/multi-run/cal-gas-dual-6w-run-{1..5}.json`.

**#661 base cycle speed fix** — four changes (all values since superseded):
1. **Transition loop cost**: mining→returning and depositing→mining transitions in `stepOneMineralLoop` now consume 1 game loop each (previously zero-cost via `while(!loopConsumed)` chaining). Matches SC2's per-loop transition processing.
2. **Approach docking recalibrated**: 11.5→24.5 loops. Measured from 8w SC2 cadence data: outbound half-cycle is +12 loops slower than EM. The increased approach absorbs the positioning overhead that straight-line walks don't capture.
3. **Deposit duration recalibrated**: 7→12 loops. Measured from 8w cadence: return half-cycle gap = +2.6 loops.
4. **Collision speed factor disabled**: 0.96→1.0. The transition loop cost provides correct cycle timing across all saturation levels; the collision-based compensation that previously masked the fast base cycle is no longer needed.

Previously (pre-#655): 12w +0.6%, 16w −20.2%, 24w −13.4%. The compound collision model penalised 16w workers with 5+ overlapping neighbours per loop, reducing throughput far beyond SC2's actual contention.

**Per-phase cycle decomposition (#768), historical; the stationary phases are now 23+22+8 = 53 loops (§21):** `WorkerPhaseListener` instrumentation at 8w (a=4.9, threshold=0.17, TorchesAIE, real terrain):

| Phase | EM mean | SC2 reference | Notes |
|-------|---------|---------------|-------|
| Walk to patch | 29.4 (σ=6.8) | 30 | Intermediate waypoint fly-through |
| Mining (approach+mine+post-pickup) | 49.0 (σ=0) | 49 | Fixed: 20+22+7 |
| Walk to base | 31.2 (σ=8.2) | 31 | Symmetric with walk to patch |
| **Total cycle** | **110** | **110** | **Exact match** |

At 12w (1.5 w/p): walk(34)+wait(8)+mine(49)+walk_back(36)=127 loops. SC2 profiler shows identical acceleration at all saturations — the difference is walk DISTANCE (from SC2 auto-mining patch selection creating uneven distribution and rerouting, #840), not speed. Steering model (#769) was removed in #826.

### Saturation curve (SC2 dual-run, Protoss, TorchesAIE_v4)

| Workers | Workers/patch | Rate/worker/min | Efficiency |
|---------|---------------|----------------|------------|
| 1-16 | ≤2.0 | 57.0 | 100% |
| 20 | 2.5 | 50.9 | 89.3% |
| 23 | 2.9 | 47.7 | 83.7% |
| 24 | 3.0 | 46.8 | 82.1% |
| 30 | 3.8 | 37.5 | 65.7% |

**Saturation model calibrated** — SC2-measured acceleration (4.9 u/s², #768), intermediate waypoint fly-through (#768), arrival threshold (0.07u, #831), approach animation (23 loops), post-pickup departure (8 loops), deposit (2 loops), patch docking overhead (22 loops), lockout bypass for waiting workers (#655), obstacle-aware A* pathfinding (#707), and Minkowski rectangular mining targets (#826). Steering avoidance model (K/R, #769) was removed in #826 — walk extension comes from SC2 auto-mining patch selection (#840), not worker-worker collision.

**Low-saturation boundary validation (#721→#727):** SC2 dual-run at 4w/6w/10w exposed a data error: the #721 finding had SC2/EM columns swapped. The EM actually *over*-produces at low saturation (EM walks straight lines, SC2 curves). The flat bonus was correct in direction (adding overhead) but wrong in shape (uniform across all densities ≤1 w/p). Fixed in #727 with inverse-density scaling. Post-#727 deltas: 4w +3.6% (was +10.7%), 6w +2.7% (was +5.3%), 8w −0.2%, 10w +1.8%, 12w −0.3%.

---

## 7. Race Mechanics

### Protoss — Chrono Boost

| Constant | Value | Source | Confidence |
|----------|-------|--------|------------|
| Energy cost | 50 | SC2 mechanics | **Published** |
| Duration | 448 loops (20s) | SC2 mechanics | **Published** |
| Speed multiplier | 0.5 (50% faster) | SC2 mechanics | **Published** |
| Nexus starting energy | 50 | SC2 mechanics | **Published** |
| Max caster energy | 200 | SC2 mechanics | **Published** |
| Energy regen | 0.5625/s ÷ 22.4 per loop | SC2 mechanics | **Published** |
| Gateway warp-in | 80 loops (3.6s) | SC2 mechanics | **Published** |

### Terran — MULE & Orbital Command

| Constant | Value | Source | Confidence |
|----------|-------|--------|------------|
| MULE lifetime | 1452 loops (64.8s) | SC2 dual-run MULE isolation | **Calibrated** — #613 |
| MULE cargo | 25 minerals/trip | Liquipedia consensus | **Published** — #717 |
| MULE mining overhead | 20 loops | Calibrated from SC2 dual-run MULE isolation | **Calibrated** — #717 |
| MULE calldown energy | 50 | SC2 mechanics | **Published** |
| OC starting energy | 50 | SC2 mechanics | **Published** |
| Addon mineral cost | 50 | SC2 mechanics | **Published** |
| Reactor gas cost | 50 | SC2 mechanics | **Published** |
| Tech Lab gas cost | 25 | SC2 mechanics | **Published** |

### Zerg — Larva & Inject

| Constant | Value | Source | Confidence |
|----------|-------|--------|------------|
| Larva spawn interval | 246 loops (~11s) | Community | **Estimated** — pending AutoSpawnCalibrationTest |
| Larva regen loops | 245 | ZergRaceModel | **Estimated** |
| Max larva per hatchery | 3 | SC2 mechanics | **Published** |
| Max inject larva | 19 | SC2 mechanics | **Published** |
| Inject larva count | 4 | SC2 mechanics | **Published** |
| Inject energy cost | 25 | SC2 mechanics | **Published** |
| Interceptor build time | 202 loops (~9s) | Community | **Estimated** — pending AutoSpawnCalibrationTest |

---

## 8. Initial State

| Constant | Protoss | Terran | Zerg | Source | Confidence |
|----------|---------|--------|------|--------|------------|
| Starting minerals | 50 | 50 | 50 | SC2 standard | **Published** |
| Starting vespene | 0 | 0 | 0 | SC2 standard | **Published** |
| Starting supply | 15 | 15 | 14 | SC2 standard | **Published** |
| Starting supply used | 12 | 12 | 12 | SC2 standard | **Published** |
| Starting workers | 12 | 12 | 12 | SC2 standard | **Published** |
| Starting base | Nexus | CC | Hatchery | SC2 standard | **Published** |

**Starting entity costs (#751):** Starting workers and buildings at game loop 0 are free — `EmulatedGame.startTraining()` skips `recordTrainSpending` when `completesAtLoop == 0`, and `handleBuildingBorn()` skips `recordBuildSpending` when `loop == 0`. Previously, TrackerIntentExtractor-driven starting workers recorded 600 minerals (12 × 50) and starting town halls recorded 400 minerals of false economy spending at tick 0.

---

## 9. Production Timing

### Train Times (67 unit types)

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

### Build Times (53 building types)

| Status | Count | Source | Test |
|--------|-------|--------|------|
| **Empirical** | 34 | AI Arena replays | SC2BuildTimeCalibrationTest |
| **Calibrated** | 3 | Oracle replays | — |
| Estimated | 15 | Community (ticks × 22) | — |
| Same-as | 1 | Derived | — |

### Upgrade Times (82 upgrades)

All from LotV balance data (game_seconds × 22.4). Confidence: **Published**. Fallback: 100s × 22.4 = 2240 loops.

### Upgrade Costs (82 upgrades)

All from LotV balance data. Confidence: **Published**.

---

## 10. Supply

| Constant | Value | Source | Confidence |
|----------|-------|--------|------------|
| Nexus / CC / OC / PF supply | 15 | SC2 standard | **Published** |
| Pylon / Supply Depot supply | 8 | SC2 standard | **Published** |
| Hatchery / Lair / Hive supply | 6 | SC2 standard | **Published** |
| Overlord / Overseer supply | 8 | SC2 standard | **Published** |
| Max supply | 200 | SC2 standard | **Published** |

Unit supply costs: all 67 unit types mapped. Source: LotV balance data. Confidence: **Published**.

---

## 11. Unit Stats

### Hit Points / Shields / Armour (68 unit types)

| Status | Count | Notes |
|--------|-------|-------|
| **Filled in** | 18 | Hand-entered HP/Shield/Armour values, not checked against SC2; Probe 45/20, Observer 100/20, Void Ray 100/100 and SCV armour 1 look wrong (#862) (Probe, Zealot, Stalker, Immortal, Zergling, Roach, Hydralisk, Queen, Marine, Marauder, SCV, Drone, Overlord, Observer, Void Ray, Mule, Egg, Larva) |
| **Placeholder** | 50 | Default 100/0/0 — known incomplete (#862) |

Building health: all 53 types mapped with real values. Confidence: **Published** (SC2 balance data).

### Unit Attributes — LIGHT / ARMORED / BIOLOGICAL / etc. (68 unit types)

All from patch 5.0.16 ground truth (starcraft2.ai). Confidence: **Calibrated** — validated by SC2DataAttributeCalibrationTest against 68 entries including `UNKNOWN`.

---

## 12. Combat

### Combat Stats (68 unit types)

| Status | Count | Notes |
|--------|-------|-------|
| **Calibrated** | 10 | Real damage/cooldown/range (Marine 6/1/5.0, Marauder 10/2/5.0+10 vs Armored, Stalker 13/1/5.0+4 vs Armored, Zealot 8/2/0.5, Immortal 20/2/5.5+3 vs Armored, Queen 20/2/5.0, Zergling 5/1/0.5, Roach 9/2/4.0, Hydralisk 12/1/5.0, SCV 5/2/0.5) |
| **Placeholder** | 55 | Default 5/2/3.0 — stub values, Probe and Drone included (#862) |
| Non-combatant | 3 | 0/MAX/0 (Mule, Egg, Larva) |

Combat cooldowns are in simulation ticks (not SC2 data editor values) — no game-speed scaling needed.

### Blink (Stalker only)

| Constant | Value | Source | Confidence |
|----------|-------|--------|------------|
| Blink range | 8.0 tiles | SC2 mechanics | **Published** |
| Blink cooldown | 21 ticks (~20.6s at 0.982 s per tick; the code comment assumes 500 ms) | SC2 mechanics | **Published** |
| Shield restore on blink | 40 | SC2 mechanics | **Published** |

### Sight Ranges (68 unit types + all buildings)

Most defaulted to 9. Probe is 8, Stalker 10, Assimilators 6; Creep Tumors and Stasis Trap 0. Confidence: **Estimated** — not individually validated.

---

## 13. Building Footprints

All building types mapped to rectangular tile footprints via `SC2Data.buildingFootprint(BuildingType)` (#736), returning an immutable `SC2Data.Footprint(width, height)` record (#740) with `halfWidth()`/`halfHeight()` helpers. `enforceWall()` uses `insideFootprint()` — axis-aligned rectangle containment check, tile-inclusive boundaries. The deprecated `buildingRadius()` was removed in #748 (zero callers remained after #740).

| Footprint | Half-extents | Examples |
|-----------|-------------|----------|
| 5×5 (Large) | 2.5 × 2.5 | Nexus, CC, Hatchery |
| 4×4 | 2.0 × 2.0 | Ultralisk Cavern |
| 3×3 (Medium) | 1.5 × 1.5 | Gateway, Barracks, Spawning Pool, Evolution Chamber, Nydus Canal, Assimilator, Refinery, Extractor |
| 2×2 (Small) | 1.0 × 1.0 | Pylon, Supply Depot, Photon Cannon, Spine/Spore Crawler |
| 1×1 (Tiny) | 0.5 × 0.5 | Creep Tumor |

Confidence: **Published** (SC2 data editor). Evolution Chamber corrected 2×2→3×3 (#738). Gas buildings (Assimilator/Refinery/Extractor/Assimilator_Rich) corrected 2×2→3×3 (#738) — matches 3×3 geyser footprint (#742). Nydus Canal corrected 2×2→3×3 (#750) — SC2 data editor Footprint3x3.

**Rectangular vs circular collision (#736):** The rectangular footprint differs from the old circular radius at diagonal positions — the rectangle extends to sqrt(hw²+hh²) at corners while the circle boundary is constant at max(hw,hh). For a 5×5 Nexus at (8,8): a unit at (10,10) is inside the rectangle (10 ≤ 10.5) but outside the circle (distance=2.83 > 2.5). This is correct SC2 behaviour — buildings occupy rectangular tiles, not circles.

**Mineral patch obstacles:** Circular obstacles (radius 0.5, `MINERAL_PATCH_OBSTACLE_RADIUS`) on the pathing grid for A* pathfinding (#766). Increased from 0.3 to 0.5 because all TorchesAIE patches have integer x-coordinates — at radius 0.3, the nearest tile center in x is 0.5 away (exceeding the radius), so zero tiles were marked. At 0.5, each patch marks 2 tiles. Converting to 2×1 rectangular footprint was tested (#733) but caused +4.1% MULE regression — the 2×1 rectangle blocks twice as many tiles.

---

## 14. Insights and Derived Physics

The constants above combine with the simulation mechanics to produce emergent behaviour. These derived values explain *why* the economy numbers are what they are.

### Mining cycle breakdown

Per-loop SC2 profiler (#763, 8w, TorchesAIE, mean of 76-77 observations per phase):

The phase lengths 42, 7 and 0 below are the first measurement. Later per-loop traces (§21) give 45, 8 and 2, and the EM uses those.

| Phase | SC2 loops | SC2 σ | Seconds | Notes |
|-------|----------|-------|---------|-------|
| Walk to patch | 30 | 5.2 | 1.34 | Trapezoidal velocity profile (2–3 loops at max speed, §2) |
| Approach + mine | 42 | 11.1 | 1.88 | Fixed 20-loop approach animation + 22-loop mining extraction |
| Post-pickup departure | 7 | 0 | 0.31 | Deterministic departure animation before walking back |
| Walk to base | 31 | 4.8 | 1.38 | Same profile, slightly asymmetric due to patch geometry |
| Deposit at TH | 0 | 0 | 0 | Instantaneous — cargo drops in the arrival loop |
| **Total cycle** | **~115** | **8.4** | **~5.1** | **5 minerals per trip** |

Walk σ reflects close-patch vs far-patch distance variation (4-6u). Approach+mine σ reflects the same — longer walks to far patches produce slightly different deceleration profiles that shift the arrival timing.

**Per-worker income:** 5 minerals × (22.4 loops/sec × 60 sec / 115 loops) = **58.4 minerals/min** per worker at 8w.

### Saturation curve mechanics

With `MAX_MINERS=1`, the approach+mining+post-pickup duration (23+22+8=53 loops) controls patch occupancy. A patch is occupied 53/115 = **~46%** of each cycle. Two workers per patch alternate efficiently — one mines while the other walks. The approach+mine+post-pickup phase (53 loops) approximately fills the time the other worker spends walking (61 loops), producing near-zero contention at 2 workers/patch.

**EM steady-state per-worker rate (#763 diagnostic, 100-tick warmup, TorchesAIE):**

| Workers | EM rate | SC2 reference | EM vs SC2 |
|---------|---------|--------------|-----------|
| 12w (1.5 w/p) | 0.925/w/tick | 0.95/w/tick | -3% |
| 16w (2.0 w/p) | 0.872/w/tick | 0.88/w/tick | -1% |
| 36w (4.5 w/p) | 0.458/w/tick | ~0.37/w/tick | +24% |

Steady-state rates match SC2 at moderate saturation and exceed SC2 at high saturation. **Historical note:** worker-worker collision (removed in #826) added 8% walk overhead at 36w. Post-#826, the EM over-produces at high saturation because the contention walk extension from SC2 auto-mining patch selection is not yet modeled (#840).

### Gas cycle breakdown

Three workers per geyser, serial access (`GasSlot.MAX_INSIDE=1`, #682). Workers queue outside and enter one at a time, matching Liquipedia: "Only one worker can be inside the building collecting at any one time." Measured by `GasWorkerCycleDiagnosticTest` (#684).

| Phase | Loops | Ticks | Notes |
|-------|-------|-------|-------|
| Walk to geyser | ~30 | 1.4 | Edge-to-edge, acceleration model |
| Approach at door | — | — | Not modelled since `87e11d11` (was 11.5 loops outside the geyser, #775) |
| Wait at entry | ~6 | 0.3 | Serial access queue (avg, 3w) |
| Inside geyser | 31.7 | 1.4 | Harvest only — docking is outside (#775) |
| Walk to base | ~30 | 1.4 | Edge-to-edge, acceleration model |
| Deposit | 2 | 0.1 | Same as minerals (§21) |
| **Total cycle** | **~109** | **~4.9** | 4 gas per trip |

**Rotation-limited cycle:** At 3 workers, the theoretical minimum cycle is 3×inside = 3×31.7 = 95.1 loops (geyser occupation time is 31.7 loops per worker, not 43.2 — approach docking is outside the geyser since #775). Actual ~109 loops includes walk and approach overhead.

**Historical** (current: +22.5% and +9.3%, see Current Accuracy, themselves due for a new measurement). **Dual-run accuracy (post-#689):** 3w vespene -1.4% (EM=544 vs SC2=552), 6w vespene +0.4% (EM=1016 vs SC2=1012 single-run). Against 5-run mean (1140, #688): -10.9%. SC2 6w gas is bimodal: {1044, 1204}, CV=6.88% (#688). Mineral accuracy: 3w -2.1%, 6w -2.8%.

### Tick-boundary quantisation

The simulation's 22-loop tick creates a time resolution of 0.982 seconds. Before sub-tick chaining, state transitions (arrive→mine, mine→return, return→deposit) wasted the remaining loops in the tick — up to 22 loops lost per transition, 3 transitions per cycle, potentially 15% of cycle time evaporated at tick boundaries.

Sub-tick chaining (implemented in #578 for movement, #583 for mining, #584 for gas) tracks `loopsRemaining` within each tick and chains transitions immediately. This eliminated the dead time but also exposed physics constant errors that the quantisation had been masking — calibration sweeps that previously showed wide plateaus of identical output now show distinct values at each constant.

**Production completions** also use loop precision (#601). `PendingCompletion` tracks `completesAtLoop` and `fireCompletions` compares against `gameFrame * LOOPS_PER_TICK`. Training/building/research completions fire in the first tick whose loop range includes the completion loop — no truncation. Probe training cadence: [13, 12, 13, 12, 12] (was [12, 12, 13, 12, 12] with tick-level integer division).

**General principle:** In any tick-based simulation, if a calibration sweep shows plateaus where different constant values produce identical output, the time resolution is too coarse to express the constant. Fix the resolution before calibrating the constant.

### Cumulative drift

Small per-cycle rate errors compound through production feedback loops. The pinned single-base test (12→36 worker ramp) shows -29.9% at tick 304 (#768). The gap accumulates during the 20-28 worker range (2.5-3.5 w/p) where the EM's per-worker rate diverges from SC2 due to missing contention walk extension. SC2's auto-mining patch selection (#840) adds walk distance (+1.51u at 3 w/p, peak) by retargeting workers when they reach an occupied dock. The steering model (#769) was removed in #826 — SC2 workers walk straight lines with zero collision (§15). Per-loop walk distance instrumentation (#786) revealed three distinct gaps, all now resolved or re-attributed: baseline geometry (#825 — fixed, 1.0 w/p -0.2%), reroute cascade (#826 — fixed, 1467→0 reroutes), and contention walk extension (open in #840, then #841 and #844). See §3 and §15.

### Per-race efficiency factors — removed

Factor removed in #623. With decomposed mining phases (mine=22, approach=24, post-pickup=8, deposit=0), SC2-measured acceleration (4.9 u/s², #768), intermediate waypoint fly-through, edge-to-edge walk distances, and obstacle-aware A* paths (#707), no compensation factor is needed. Saturation curve accuracy (#768): 6w +2.9%, 8w +2.8%, 10w +0.2%, 12w −3.2%.

### The overhead gap — decomposed (#620→#631)

The previous lumped mining constant absorbed three distinct phases. These are now separately modeled from SC2 per-worker observation data (1366 cargo transitions):

| Component | Loops | Source | Status |
|-----------|-------|--------|--------|
| Mining animation | 22 | SC2 per-worker observation: position stable 1 tick | **Modeled** — `mining-duration-loops=22` |
| Approach animation at patch | 24.0 | SC2 recording: 46 loops stationary = 24+22 (#881) | **Proven** — `approach-animation-loops=24.0` |
| Post-pickup departure | 8.0 | Per-loop traces (§21) | **Modeled** — `post-pickup-loops=8.0` |
| Deposit at town hall | 0 | SC2 deposit is instantaneous (#883). Previous 2-loop value was a compensation constant | **Proven** — `deposit-duration-loops=0` |
| **Total per-cycle overhead** | **55.0** | | |

Post-#727 (density-dependent path deviation): 4w +3.6%, 6w +2.7%, 8w −0.2%, 10w +1.8%, 12w −0.3%. Historical: 8w was +4.3% post-#661, reduced to +0.4% by #714 bonus, then −0.2% by #727 inverse-density scaling.

**Patch affinity (#620):** The next trip targets the patch last mined (§15b Finding 4). Routing is not the cadence bottleneck — the root cause is per-trip walk distance variance from SC2 auto-mining patch selection creating uneven distribution and rerouting (#840).

### Per-patch approach docking — history

**#636→#679:** Per-patch approach docking evolved through `APPROACH_DISTANCE_SCALE` (#653, removed), per-patch formula with `PATH_DEVIATION_SCALE=0.4` and `PATH_DEVIATION_BASE=4.5` (#679), and density-dependent scaling (#727). **All removed in #707** — obstacle-aware A* pathfinding makes path deviation emerge from simulation, not constants. Current approach docking is `APPROACH_ANIMATION_LOOPS=24.0` only, uniform for all patches. See §3 for details.

**Delivery quantisation (finding):** Uniform phase constants produce discrete delivery counts because workers synchronise. Worker stagger (6.1 loops) breaks the phase relationship to hit the SC2 target.

### Rate computation algorithm

SC2 mineral rates are quantised at exactly 28 minerals/min (`MINERAL_CARGO(5) × LOOPS_PER_MINUTE(1344) / 240 = 28`), implying SC2 counts discrete deliveries in a **240-loop sliding window**. The EM now uses a matching 240-loop (11-tick) sliding window in EconomyTracker (#676). Previously used EMA (α=0.25 minerals, α=0.35 gas), which compensated for delivery timing errors but diverged from SC2's quantised signal. Physics improvements (#656, #661, #707, #733) tightened delivery timing enough that the sliding window now outperforms EMA at all checkpoints.

EconomyTracker uses a 240-loop (11-tick) sliding window (`WINDOW_TICKS = ceil(240/22) = 11`). Rate = `windowIncome × LOOPS_PER_MINUTE / windowDuration`. The window advances every tick, overwriting the oldest slot in a circular buffer. The ~0.83% rate effect from tick quantisation (242 loops actual vs 240 theoretical) is accepted per the "no compensation constants" rule.

**Historical:** EMA (α=0.25 minerals, α=0.35 gas) was used before #676. At 7-min, EMA produced 38.6% mineral MAPE vs sliding window's 38.2% — a small improvement. At 1-min, the window is dramatically better (54.2% → 21.6%) because EMA's lag suppresses early-game rate signals.

### Snapshot-aligned spending (#579)

SC2 reports spending via PlayerStatsEvents every 160 game loops (~7 seconds). The EM now aligns spending snapshots to these boundaries: `EconomyTracker` maintains "reported" spending fields flushed at each 160-loop boundary. `currentStats()` returns reported values, matching SC2's reporting lag. Impact: mineralsUsedCurrentTechnology improved from 16.7% to 15.4% MAPE, vespeneUsedCurrentTechnology from 41.0% to 39.7% MAPE. Remaining gap is structural — EM production decisions differ from oracle replay build orders.

### Rate measurement cadence

SC2 emits PlayerStatsEvents every 160 game loops (7.14 seconds) — confirmed empirically across 118 oracle replays (96.8% of 9183 intervals are exactly 160 loops). `starcraft.economy.rate-interval-loops` (default 160) sets only the interval of the spending snapshot, which fires every 8 ticks (176 loops). The rate window is the separate 240-loop window above.

Diagnostic (#590) measured the cadence contribution (pre-EMA, simple window) by comparing MAPE at 154-loop (old 7-tick) vs 160-loop (new) windows. Cadence alignment is not the dominant factor — income physics deficit (#591) drives rate MAPE. The EMA switch (#593) supersedes these simple-window measurements.

### Initial worker stagger

**Removed (2026-12-23, #895).** SC2 has none: all 12 workers leave on loop 1 (§0, rung 1f). The two values, a stagger of 6.1 loops (#578, #609) and a delay of 40 loops (#619), had been tuned until the first deliveries and the balance at tick 304 looked right. They made up for the single spawn point the EM had instead of SC2's 12 tiles.

### Worker management constants

| Constant | Value | Effect |
|----------|-------|--------|
| `MAX_TRANSFER_PER_EXPANSION` | 4 | Workers auto-transferred when a new base completes |
| `MIN_MINERAL_WORKERS_BEFORE_GAS` | 4 | Gas workers won't be assigned if mineral count drops below this — lowered from 8 to 4 (#675); players assign gas at expansions with 7+ workers |
| `OPTIMAL_WORKERS_PER_BASE` | 8 | `PATCHES_PER_BASE × MAX_MINERS` — first saturation tier |
| `PROBE_BUILD_ROUND_TRIP_TICKS` | 7 | Protoss worker returns to mining after 7 ticks when warping a building |
| Builder pause (Terran) | ceil(buildDuration / LOOPS_PER_TICK) | SCV paused for full building construction time (#601) |
| Builder pause (Zerg) | 0 | Drone consumed — no pause mechanic |

### Expansion transfer mechanics (#614)

When a new town hall completes, `rebalanceMineralWorkersAcrossBases()` transfers up to `MAX_TRANSFER_PER_EXPANSION=4` workers from the most saturated existing base to the new base. Workers are set to `TRANSFERRING` state and physically walk to the new base using the standard acceleration model — they produce no income during transit.

| Metric | Value | Source |
|--------|-------|--------|
| Workers transferred | 4 | Capped by `MAX_TRANSFER_PER_EXPANSION` |
| Transfer walk time | 9 ticks (8.8s) | `ExpansionTransferDiagnosticTest` — 31.1u at 3.9375 u/s |
| First worker arrives | tick +7 | Workers arrive staggered over ticks +7 to +9 |
| All workers arrived | tick +9 | 31.1u distance, trapezoidal velocity profile |

Walk time scales linearly with main-to-expansion distance: 9 ticks at 31.1u, ~6 ticks at ~20u (close natural), ~12 ticks at ~40u (far third). Real SC2 natural expansions are typically 20-40 units from the main base.

**New probes mine at their training Nexus.** After transfer, both Nexuses train probes continuously. Each new Probe mines at its training base. Over a 305-tick playbook run, this produced main=19, exp=43 (62 total) — heavy expansion saturation.

**SC2 behavioral difference:** In the SC2 debug-API baseline, workers do NOT auto-transfer — all workers stay at the main base. The EM models real player behavior (transferring 3-5 workers on expansion). This causes expected income divergence: SC2=2550, EM=5825 at tick 305 in the cal-expansion-transfer playbook. The gap is from better worker distribution and faster supply cap, not a physics error.

`countWorkersPerBase(Race, List<Building>, List<Unit>)` uses snapshot unit positions (from PlayerState) and does NOT reflect `SimulatedWorker` internal positions. To measure expansion worker distribution accurately, use `workerSnapshots()` with proximity calculation.

**Gas rebalancing on mineral sync (#675):** `syncMineralWorkersFromGt()` redistributes mineral workers between bases each tick, but previously never checked if expansion gas slots needed workers. Added `rebalanceGasWorkers()` call at the end of `syncMineralWorkersFromGt()` so that undersaturated gas slots at any base are filled whenever the mineral worker count allows (respects `MIN_MINERAL_WORKERS_BEFORE_GAS=4` guard).

### Gas worker estimation (#615)

| Constant | Value | Source | Confidence |
|----------|-------|--------|------------|
| GAS_PER_WORKER_PER_MIN | 38.0 (test code only) | Decomposition sweep across 118 oracle replays | 34.0 was the result of the #639 sweep; every test that defines the constant uses 38.0 |

Estimates gas worker count from GT vespeneCollectionRate: `round(gtRate / 38.0)`. The #639 sweep (its test no longer exists) covered 30–60 and found income MAPE floors at 15.2% in the 30–44 range. Value 34 minimises combined income MAPE (15.4%) and rate MAPE (25.1%). Previous value (54) systematically under-estimated worker count, adding ~5% unnecessary rate error. The remaining 25% is the structural floor.

### Race-specific production mechanics

| Race | Mechanic | Value | Notes |
|------|----------|-------|-------|
| Zerg | Parallel production | true | Multiple hatcheries can train simultaneously |
| Zerg | Zergling twin spawn | 2 per train | One train intent produces 2 Zerglings; supply cost is 1.0 per train (2 × 0.5) — fixed #580 |
| All | Gas efficiency factor | 1.0 (default) | `RaceModel.gasEfficiencyFactor()` seam — no race overrides |

### Known constant discrepancy

`LARVA_REGEN_LOOPS=245` (ZergRaceModel) and `LARVA_SPAWN_INTERVAL=246` (SC2Data) represent the same mechanic — larva auto-spawn interval — with a 1-loop difference. Both are estimated from community sources. Should be unified once calibrated against oracle data.

---

## 15. Worker-Worker Collision — DOES NOT EXIST (#826)

**SC2 mining workers do not collide with other workers.** Per-loop SC2 recording (`cal-worker-collision-obstacle.json`, #826): one miner and one stationary obstacle probe at (127, 162). The miner passes within 0.131-0.177u of the obstacle every cycle (collision diameter = 0.75u), on BOTH gather and return legs, 10 consecutive cycles. Zero avoidance, zero deflection, zero routing around the obstacle.

All steering code has been removed from production (#826):

| Component | Disposition |
|-----------|-------------|
| `applyApproachSteering()` | **Removed** — 209 lines of steering + collision code |
| `empiricalShape(w/p)`, `returnShape(w/p)` | **Removed** — data preserved in `steering/ApproachSteeringReference.java` |
| K_base, K_return, R, COLLISION_SPEED_FACTOR | **Removed** from SimulatedWorker and PhysicsConfig |
| `cumulativeDeflection` field | **Removed** |
| Worker-worker collision resolution | **Removed from `WorkerSimulation` only.** With the physics engine on (`EmulatedEngine`, `EmulatedSC2Server`) workers are still collision bodies and move with `PhysicsEngine` code, without the #827 and #831 fixes (#859) |
| `markActiveMinersAsObstacles()` | **Removed** |
| Config: `force-constant`, `interaction-radius`, `collision-speed-factor` | **Removed** from application.properties |

**What actually causes walk extension at moderate saturation — SC2 auto-mining patch selection (#840):**

A worker is retargeted when it arrives at an occupied dock, on the next loop or not at all (§15b Finding 2). That adds walk distance.

| w/p | Workers | Source | Switch rate | Notes |
|-----|---------|--------|-------------|-------|
| 1.0 | 8 | position-inferred | 0% | 1 worker per patch |
| 1.5 | 12 | position-inferred | 0% | Stagger prevents overlap |
| 2.0 | 16 | like-for-like run3+run4 | 1.7% (2/118) | Near-zero at true 2.0 w/p |
| 3.0 | 24 | like-for-like run3-6 (verified) | **14.1% (83/589)** | 4 launches, all 24 workers per loop |
| 4.5 | 36 | position-inferred | 0% | All patches equally full |

The earlier 27% at "3.0 w/p" was from sustained-order-16w which has 23 workers (2.875 w/p), not true 3.0 w/p. The verified 24w rate is 14.1%.

SC2 auto-mining experiments (all confirmed):
- **Workers walk straight lines** (except round a neighbour patch, on P3 and P6: §0, rung 1e) — zero direction changes at all saturations (0, 0, 6, 2 out of hundreds of trips)
- **Workers are patch-loyal** — killing 1 of 4 workers: 3 survivors stay on exact same patches, empty patch stays empty
- **SC2 auto-distributes on initial assignment** — 4 workers right-clicked to 1 patch → distributed to 4 different patches. Not immediate: each walks to the commanded patch and is retargeted at its dock (§15b VERIFIED, Finding 1)
- ~~Patch switches have 62+ loops of stops — worker arrives, waits at occupied patch, then walks to alternative~~ — superseded by order-tag data: a retarget happens within 1–3 loops of arrival; a worker that waits is not retargeted (§15b VERIFIED, Finding 2)

**EM gap:** returning to the patch last mined is what SC2 does. The gap is the EM's condition for leaving a dock and its choice of patch (#840, §0).

**SC2 worker routing around terrain obstacles:**

SC2 workers route around buildings, mineral patches, and walls — but NOT other workers. The existing 36w profiler data (`mineral-36w-run1.json`) shows direction changes consistent with per-loop A* recalculation around terrain obstacles: decelerate at direction change → accelerate in new direction → decelerate at next turn. This is consistent with SC2's flow-field pathfinder (GDC 2011, James Anhalt) recalculating direction per game loop.

**Building routing — done (#836):** see §15b "Obstacle routing experiments".

**Discovery methodology (#826):** Starting from aggregate walk distance statistics (mean across 36 workers) and calibrating shape functions against them wasted weeks. A single-worker per-loop trace with one stationary obstacle revealed the fundamental model gap in minutes. The rule: always isolate to the minimum case first.

---

## 15b. Auto-Mining Patch Selection — measured in SC2, not yet in the emulator (#840)

§0 "Auto-mining contention" has the rules on one page and what the EM does today. This section holds the evidence, in the order it was gathered, so later passes correct earlier ones; each correction is marked where it applies. `docs/benchmarks/sc2-patch-selection-history.md` holds the earlier work that this replaced (home patches, per-trip selection, the first target-selection rules), none of it current.

### VERIFIED — patch retargeting mechanism (SC2 order-tag recordings, 2026-12-12, #840)

**This subsection is the authority for §15b.** Everything in it is read directly from SC2's own per-loop unit orders (`orders[0].ability` + `orders[0].targetUnitTag`), not inferred from positions, headings or walk distances. It replaces every position-derived account, including those in the history file.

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

Every probe's order stays on p0 for the whole walk. Each retargeted probe decelerates normally onto p0's south face (last step 0.056 u/loop, gap 0.000u), and its order target changes 1–2 loops after arrival; it is already accelerating toward the new patch on the next loop. There is no waiting period before the retarget.

**Group command gives the same result.** The rows above send N single-unit commands on one loop. Sending ONE `ActionRawUnitCommand` carrying all N unit tags (what "select N probes, right-click a mineral" produces — `GroupHarvestGatherOrderTraceProfilerTest`, `group-{5,8}w-p0-run1.json`) behaves identically: all N orders target p0, the first arrival keeps it, the other 4 (N=5) / 7 (N=8) are retargeted at p0's dock at the same loops and positions as the single-unit runs, 0 at source. 8 probes again end one per patch on all 8.

**Dock position on arrival (before any retarget) — each probe has its own, on the straight line from where it started to the patch centre.** 5 probes to p0 (centre (125.0,165.5), footprint south edge y=165.000), `group-5w-p0` and `gate1-5w-p0` identical:

| Start | Arrives | Dock position | Below footprint S edge | Line start→centre at that y | Lateral error | Outcome |
|---|---|---|---|---|---|---|
| (126.848,162.055) | +30 | (125.463,164.639) | 0.361 | x=125.462 | +0.001 | keeps p0 |
| (126.110,161.753) | +32 | (125.253,164.656) | 0.344 | x=125.250 | +0.003 | → p3 |
| (126.848,161.367) | +33 | (125.385,164.644) | 0.356 | x=125.383 | +0.003 | → p5 |
| (127.223,160.617) | +39 | (125.394,164.641) | 0.359 | x=125.391 | +0.003 | → p4 or p7 |
| (127.537,161.367) | +39 | (125.534,164.630) | 0.370 | x=125.534 | +0.000 | → p7 or p4 |

The 8-probe run gives the same: all 8 dock points lie within 0.003u of the start→centre line, 0.344–0.370u below the footprint edge, spread over x=125.25–125.65. The probes do not converge on one dock point and do not queue behind each other; each walks its own straight line to p0's centre, stops at the footprint edge plus 0.344–0.370u, and is retargeted from that exact point. The two probes arriving on loop +39 swap targets (p4/p7) between runs. **The stop depth is the Minkowski boundary (footprint + probe radius 0.375) crossed in discrete steps.** In all 24 arrivals checked (`group-8w-p0`, `gate1-16w-p0`) the probe is outside 0.375u on the loop before arrival (depth 0.376–0.417) and inside on the arrival loop (0.344–0.373), having moved one decelerating step of 0.010–0.074u. It stops on the first loop it is inside the boundary — the dock point is the first per-loop position on the start→centre line that lies within the Minkowski rectangle, not the exact intersection. The 0.344–0.370u spread is that one-step overshoot, and the 0.353 and 0.365 "dock radius" values at the end of §15b fall inside that range (the p7 value of 0.234 there does not, and is not explained by this).

Over the full recordings (first trip and all later trips): 27/27 retargets in `gate1-16w-p0`, and 49/49 retargets in production-flow `sustained-order-16w`, occur at gap 0.000u from the old target. Zero retargets occur at the deposit point or anywhere along a walk.

**Finding 2 — A retarget only happens on arrival at a dock where another worker is already standing. Arriving at an occupied dock does not always retarget.**

In `sustained-order-16w` (23 probes on 8 patches, 1100 loops): 197 arrivals at a dock with another worker already there → 49 retargeted (within 1–3 loops), 148 stayed and queued. No retarget was observed at an unoccupied dock, and none later than 3 loops after arrival. In `gate1-16w-p0` the three workers that ended on p3 each arrive at an occupied dock on every trip for ~1000 loops, wait ~17 loops each time, and are never retargeted.

**What decides stay or leave** with one worker at the dock is the loops remaining on that worker's harvest and whether an acceptable patch exists: "Stay vs leave with exactly one worker at the dock — rule from loops remaining" and "Pre-occupied runs" below.

**Stay vs retarget by how many workers are already at the dock (counted 2026-12-12 from existing order-tag recordings).** Per arrival at a dock; "at the dock" = gather order targeting that patch, not carrying, within 0.02u of the patch's Minkowski outline; "retargeted" = order target changes within the next 3 loops.

| Recording | 0 at dock: stay / retarget | 1 at dock: stay / retarget | 2+ at dock: stay / retarget |
|---|---|---|---|
| `sustained-order-16w` | 37 / 0 | 160 / 41 | 0 / 8 |
| `gate1-9w-p0` | 76 / 0 | 1 / 4 | 0 / 3 |
| `gate1-12w-p0` | 90 / 0 | 11 / 4 | 0 / 6 |
| `gate1-16w-p0` | 141 / 0 | 56 / 14 | 0 / 13 |
| **Total** | **344 / 0** | **228 / 63** | **0 / 30** |

- Two or more workers already at the dock: the arrival is always retargeted here (30 of 30); over all recordings it leaves in 140 of 142 (below).
- Exactly one already there: stays in 228, retargeted in 63. What separates them is measured below.
- Unoccupied dock: never retargeted.

**The new target is often an occupied dock.** Of the 93 retargets above, 51 went to a patch with nobody at its dock and 42 to a patch with at least one worker at its dock (35 when no other dock was empty, 7 although an empty dock existed). By workers at the new dock, for arrivals with 1 already there: 0 → 28, 1 → 34, 2 → 1; for arrivals with 2+ already there: 0 → 23, 1 → 7. So SC2 does not restrict the new target to free patches. How it chooses is under "Target pick" below.

**Repeated launches (2026-12-12, `repeat-8w-p0-{a..e}`).** The same scenario retargets on the same loops and hands out the same set of patches on each loop in every launch on a base. Two probes that arrive on the same loop can swap patches between launches. The first attempts at a target-selection rule, which this and the single-probe runs (`pick-*`) were made for, are in the history file.

**Never to a busier patch (2026-12-12).** Over all 374 retargets at a dock in the order-tag recordings, counting for each patch the other workers targeting it plus those carrying back from it: the new patch has fewer workers than the old one (old count includes the retargeting worker) in 360, the same number in 14, and more in 0.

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
- **Bases, not pooled:** every stay above is from the top base (`sustained`, `gate1`). The bottom-base recordings contribute 82 arrivals, all with 25 or more remaining and an acceptable patch, all leaves (82 of 82). The stay branch has no bottom-base evidence, for or against.
- **Two or more at the dock — #848, all recordings (2026-12-13).** With the corrected arrival definition, an arrival that finds two or more at the dock (counting same-loop arrivals) leaves in 189 of 191 (prior occupant present) across all order-tag recordings — old (`gate1`, `group`, `side`, `repeat`, `pick`, `sustained`: 140 of 142) and controlled (`fill-*`, `ctl-*`, `fix-*`, `four-*`, `p3rot-*`, `cal-*`, `aband-*`: 49 of 49). 3 more arrivals where all occupants are same-loop (1 stay, 2 leave). **The 25-loop gate does not apply:** 60 of the 189 leaves have the harvester (non-same-loop occupant) at ≤24 loops remaining, covering every value from 1 to 24 — leaves at 1 (3), 2 (2), 5 (1), 6 (3), 8 (2), 9 (7), 11 (3), 12 (3), 13 (1), 14 (6), 15 (1), 16 (11), 17 (10), 19 (3), 20 (1), 21 (1), 24 (2). The other 129 leave at ≥25.
  - **The 2 stays (prior occupant):** (1) `cal-p3-b` loop 124: 4 at the dock, all 7 other patches either claimed (retargeted walker) or holding 1 worker with 37 lr (>24). No acceptable patch by any definition. Forced stay. (2) `gate1-12w-p0` loop 85: same-loop pair at a dock with one harvester at 33 lr. The exception documented above (line 1287). One empty unclaimed patch exists at (132.0, 160.5); the other same-loop arrival takes it on loop 86.
  - **18 leaves to patches not acceptable by the one-worker definition:** in every case no acceptable patch (1-worker def) existed — all other patches were claimed, busy, or held a worker with >24 lr. In the original 142: ten go to a claimed patch (every other patch claimed too), one to a single worker with 33 remaining (`sustained-order-16w` loop 3492), one to a worker that arrived on the same loop. In the controlled runs: 6 more of the same kind, all forced. `p3rot-q25-h` loop 203 and `sustained-order-16w` loop 3991 have acceptable patches available but go to a worker with 46 lr — both targets are recently mined, which may interact with the pick at 2+ at dock; only 2 cases.
  - **Forced leaves go to a patch with the fewest workers (#895):** in 15 of 15 leaves the arrival-decision replay classifies as forced (`ArrivalDecisionTest`), SC2 picked a patch with the fewest workers on it; in 8 of them the counts differed between patches (`gate1-12w-p0`, `gate1-16w-p0`), in the other 7 they were equal.
  - **Never to a busier patch:** 189 of 189 leaves go to a patch with fewer total workers (at dock + walking + carrying) than the arrival patch. 0 to a patch with the same number. 0 to a busier patch. Consistent with the global observation (374 of 374 all retargets).
  - **The rule at 2+ at dock, as far as the recordings show:** an arrival at a dock with two or more other workers always leaves, using the standard pick rules, regardless of the harvester's loops remaining. When no patch meets the one-worker acceptability definition, it goes to the best available anyway (closest less-busy patch). The only exception is the same-loop pair case at gate1-12w-p0 loop 85.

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

- **With a third worker tied to the patch the arrival leaves at 13, 14 and 20 loops left.** "24 or fewer → stays" is therefore not the whole rule. In these runs p0 has three workers counting the arrival (A, B, T) and the patch moved to has none.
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
- **What the reading above still rests on.** That the list order is the order in which SC2 handles units within a loop is an inference: it explains why one extra loop goes with being listed first, and all four corners (24 and 25 listed first, 25 and 26 listed second) agree with it, but the API shows nothing of SC2's internals. A direct check not yet recorded: two probes reaching an empty dock on the same loop (one stays and one leaves in 13 of 13 pairs in the old recordings) with the list recorded — whether the one listed first is the one that stays. None of the 32 recordings with the list contains such a pair.
- **Not known, and not needed for the rule:** whether SC2's list order repeats from launch to launch when the unit tags repeat or when a fixed `random_seed` is given in the create-game request. The second needs an option on `QuarkusSC2Transport.createGame` (not emulator code, not test code; needs approval) and is only worth doing if repeatable SC2 baselines are wanted.
- **For the emulator (decision not made):** at exactly 25 SC2's outcome depends on an order that the recordings do not let anyone predict from positions or timing, so one SC2 run cannot be matched arrival for arrival there. In the old recordings 4 of the 416 one-occupant arrivals are at exactly 25.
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

- **At 24 or fewer loops left the arrival stays, unless its own patch has 3 workers counting itself and some patch has none; then it leaves to that patch** (6 clean leaves, to the patch with none each time; 27 stays otherwise).
- **It is not a difference of 3**: 4 against 1 stays (3 runs). This replaces the "3 fewer workers" wording used in the fourth pass.
- **"None" means no worker tied to the patch now; a patch that was mined earlier and then left counts as none** (sixth pass, `aband-chain-q20`, `-q12`: the p7 miner harvests once (900 → 895), on delivering is given a gather command to another patch at loop 162, nobody else targets p7; about 150 loops later the arrival at p0 — 3 workers, 20 and 12 loops left — leaves to p7). `aband-chain-q20b` also leaves to p7, but there the p0 occupant is a pre-placed miner that moved itself to p0 and B had moved away, so it is a third consistent case rather than a repeat.
- Not recorded: 3 against none where the patch with none is not acceptable (its dock busy cannot happen with none tied; claimed by a retargeted worker can).
- **A worker on its first walk to a patch does not count for it** (3 stays at 2-plus-a-walker against unused patches; had the walker counted these would be 3 against 0). A worker that has mined the patch and is carrying back or walking back to it does count.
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

Definitions: position = the worker's on the arrival loop (first loop within 0.375u of the 2×1 footprint; the new order target shows on the next loop). Line = straight segment from that position to the candidate patch's centre. A line is *blocked* when it enters another patch's 2×1 footprint and comes back out onto open ground before reaching the candidate; the footprint is the bare 2×1, not grown by the worker's radius, and its edge counts as part of the patch.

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

The one miss: `fix-p0-q25-b` loop 220, p5 → p0. At p0 the harvester has one loop left and a second worker, retargeted there three loops earlier, is already at the dock waiting. Not explained. Same kind of situation as `sustained-order-16w` loop 3640.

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
4. **A blocked patch is ranked by a number that SC2 changes during the game, so its rank cannot be computed from positions.**
   - It counts as at least the next whole number above its straight distance (none of the 158 cases where a blocked patch was taken before a clear one needs less), which is why a clear patch in the same whole number wins (step 3 above). Examples: p4 from p3 (top) at 3.64–3.82 counts as 6 in `sweep-rank-p3-top` but as 5 or less at 3.63–3.72 in most arrivals of `sweep-mix-p3-p4-top`; p7 from p1 (top) counts as 5 at 3.31–4.05, 6 at 4.39–4.78 and 7 or 8 at 4.95; p7 from p2 (top) counts as 4 at 2.67–3.05.
   - Not a separate tier after the clear patches: blocked patches rank between clear ones. Not a fixed addition: p4 from p3 needs +2.36 or more at (126.548, 165.648), p7 from p1 less than +2.0 at (129.652, 159.680). Not a whole-number step: +3 for the first, +1 for the second.
   - Not the way round the other patches: with footprints grown by 0 to 0.75 and the best single addition, 33 of 1,158 comparisons fail at best (every comparison with at least one blocked patch, first position of each run left out). Not SC2's own queried path distance to any of ten points round the patch plus a constant: 18 failures at best, with only 413 of those comparisons usable. These additions were fitted; **not findings, must not be implemented**.
   - **At one identical position the pick changes during a game.** Of 38 arrivals repeated at the same position to the last digit, 15 in `sweep-mix-p3-p4-top` and 12 in `sweep-mix2-p3-p4-top` pick p4 once and p2 once. The picks come in blocks: in the first game p4 for 2 arrivals, p2 for 4, p4 for 41, p2 for 1, p4 for 18, p2 for 10. The clear patch p2 does not move (6.07 to 6.15 throughout), so it is p4's number that crosses 6.
   - **Removing a building often sets it off.** With a pylon added and removed every three arrivals at one position, the pick flipped on 13 of 24 removals, 1 of 26 additions and 6 of 104 other steps (two runs; removal against the rest, p = 4e-8). The pylon was asked for 18.5 and 6.6 cells from the arrival point, on no worker's path. At the same steps in the two games without a pylon the pick flipped 3 times in 24 (against 13 of 24, p = 0.0025, though those games used several positions). Shown for a pylon killed by debug command, at two spots, for one arrival position. Flips without a pylon of ours also occur, one of them between loops 698 and 939 in all four of these games. What causes those is not known; the opponent's own buildings are neither prevented nor recorded (the recorder kills only enemies in view), so they are a candidate.
   - SC2's path distance to a point east of p7 from a fixed start also switches between two values (7.081 and 7.111) during these games, and on 10 of 24 pylon removals against 7 of 130 other steps in the pylon games, sometimes on the same arrival as the pick (4 of 5 pick flips in the first game, 2 of 6 in the second). The two are related but one does not predict the other.
   - Reading (inferred): SC2 ranks by the length of a path through its own map of walkable space, which for a clear line is the straight distance. It rebuilds that map when a building goes away, and the rebuilt map can give a blocked patch a slightly different length. (Adding the near pylon changed SC2's queried distances as well, but flipped the pick only once in 26.) The map is not available through the API.
   - It matters when a blocked patch competes with a farther one near a whole number. Of 567 leaves in the old and controlled recordings, 55 depend on a blocked patch at all.
5. **Remaining single leaves:** `fix-p0-q25-b` loop 220 (p5 over p0) is still not explained. `side-5w-p6` loop 83 (p4 over a nearer blocked p7) matches what the ranking run at p6 bottom shows at its first position only, and is consistent with item 4.

Smallest recordings for what is left: the memory length, one launch per base with `-Dpick.holdoffset` stepped so that the nearest patch was mined 150 to 190 loops earlier; the tie order on another map, one ranking launch per base.

**Finding 3 — Retargets chain dock to dock.** A retargeted worker walks to the new patch's dock; if it is retargeted again, that also happens at that dock. Observed chains within one trip (order targets): `p0>p4>p0>p5>p0>p3>p1` (6 hops), `p0>p5>p0>p2>p0`, `p2>p1>p6>p1`, `p3>p5>p4>p5`, `p0>p3>p5>p4>p3`. Chains can return to a patch already visited in the same trip.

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

**Where the EM differs from the verified mechanism (updated 2026-12-13, #840 implemented):**

| EM behaviour | SC2 (verified) |
|---|---|
| ✅ Next trip targets the patch last mined | Next trip targets the patch last mined (Finding 4) |
| ✅ Dock-to-dock chaining — retargets to occupied patches | Dock-to-dock chains, up to 6 hops (Finding 3) |
| ✅ Retarget on arrival or not at all | Retarget within 1–3 loops of arrival or not at all (Finding 2) |
| ✅ Gate: `CONTENTION_REMAINING_THRESHOLD` (25 loops) — leave if occupant has ≥25 loops remaining, stay if <25; evaluated at the moment the arriving worker is stepped (shuffle each loop) | Exactly 1 at the dock → leaves when the occupant has 26+ loops remaining, or 25 and SC2 handles the arrival first; otherwise stays. 2+ at the dock → always leaves (189 of 191 with prior occupant; 2 stays explained — #848 verified) |
| ✅ 2+ at dock: leave to a patch with fewer `workersAtDock` (0/193 SC2 leaves to targetAtDock >= selfAtDock, #879) | 2+ at dock → always leaves to a less-crowded dock |
| ✅ 1-at-dock candidate filter: `isAcceptable() && totalWorkers <= selfTotal` (#879). Candidates must be acceptable AND not busier than the source. 0/154 SC2 24w leaves go to totalWorkers > selfTotal | Never to a busier patch (0/374 more, 360 fewer, 14 same). Acceptable = not claimed, dock empty or 1 worker with ≤24 lr |
| ✅ Pick: nearest by straight-line distance to dock; `floor(d)+1` for blocked lines of sight (`isLineBlockedByPatch`) | Rank: empty docks first, then patches not mined in the last 151–189 loops, then lowest whole number of the straight-line distance worker → patch centre, then the map-scan order ("Target pick"). SC2's blocked-patch amount varies during a game |
| Dock = fixed per-patch point, radius 0.353, snap | Per-worker approach line, radius 0.375, first loop inside (#851) |

**Open — what is still to find in SC2:** (1) `sustained-order-16w` loop 3640 and `fix-p0-q25-b` loop 220 (#855); (2) the exact length of the recently-mined memory, between 151 and 189 loops, and the tie order on another map (#854); (3) what the unit list order is inside SC2 and whether a fixed seed repeats it (#857). Not open: the rank of a patch with a blocked line cannot be computed from positions ("Target pick", eleventh pass) — the EM uses `floor(d)+1`, which is the measured lower bound (100 of 714 wrong picks). **Closed:** #848 (2+ at dock always leaves, no threshold — 189 of 191 with prior occupant, 2 stays explained).

**Data files (all in `quarkmind-sc2/src/test/resources/profiler/`):** `gate1-{2,3,4,5,8,9,12,16}w-p0`, `gate1-8w-p0-long`, `group-{5,8}w-p0`, `side-{3,5,7,8}w-p{0..7}`, `sustained-order-16w`, `repeat-8w-p0-{a..e}` (repeatability), `pick-p{0..7}-s{0,1,2}-{top,bot}{n}` (single retargeting probe), `interrupt-{-1,10,25,40}-regather` and `interrupt-25-return` (interrupted harvest), `sweep-pilot` and `sweep-c{0..4}-{top,bot}` (target pick, dock-position sweeps), `sweep-rank-p{0..7}-{top,bot}`, `sweep-rank-ghost-p3-top`, `sweep-map-p3-p4-top`, `sweep-mix-p3-p4-top`, `sweep-mix2-p3-p4-top`, `sweep-pylon-p3-p4-top`, `sweep-pylon-near-p3-p4-top` (target pick, eleventh pass), `pathdist-top` (SC2's own path distances), `order-trace-16w-dockface` (dock-face investigation, #876). Recorders: `DockPickSweepProfilerTest`, `PathingDistanceProfilerTest`, `HarvestGatherOrderTraceProfilerTest` (with `-Dtrace.spawnDx/-Dtrace.spawnDy`), `GroupHarvestGatherOrderTraceProfilerTest`, `SustainedMiningOrderTraceProfilerTest`, `HarvestInterruptProfilerTest`. The start base is not fixed between SC2 launches — check `thPosition` (y≈159.5 top, y≈48.5 bottom) before comparing runs.

### Dock-face variation from two-hop arrival bounce (VERIFIED, #876, 2026-12-15)

**Dock-face diversity on a 2×1 mineral patch is a side effect of the existing evaluateArrival rules, not a separate dock-face mechanism.** A worker that is redirected away from an occupied patch and then back approaches from a different angle, docking on a different face. No NavMesh, dock-face code, or mid-walk reassignment is involved — both redirects fire at dock arrival on the 0.375u Minkowski boundary.

**Evidence: worker ...3985 on patch (131.0, 46.5), bottom base, `order-trace-16w-dockface-run1.json` (23 workers, TH at (124.5, 48.5)).**

Recording command:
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
- **Hop 2** fires at p48's south Minkowski boundary (y = 48.0 − 0.5 − 0.375 = 47.125; observed at y = 47.63-47.64 on p48's rounded Minkowski outline). ...3985 switches p48→p46 at (130.23, 47.63) and (130.21, 47.62) — right at p48's south boundary with ...8273 occupying p48's dock.
- The 17-loop (3519 − 3502) and 19-loop (3906 − 3887) gap between hops is the walk time from p46's west dock to p48's south boundary (0.89u straight line plus turn and acceleration). During that walk, the p46 occupant's minerLr drops from ≥ 26 to ≤ 24, making p46 acceptable again.
- **North-face docking follows from approach geometry.** From (130.23, 47.63) the closest point on p46's 0.375u Minkowski outline is on the north edge (y = 46.5 + 0.5 + 0.375 = 47.375; observed y = 47.37–47.38), and `returnTarget(w.position)` preserves that dock on subsequent trips.

**Threshold precision:** the evaluateArrival rules use ≤ 24 stay (acceptable), ≥ 26 leave, with == 25 as a tie-break decided by SC2's internal unit list order (see "Pre-occupied runs" eighth and ninth passes above).

**Relation to the top-base p1 dock-face gap (#876 session 1–2).** In earlier position-only recordings (run3/run4, top base, no orderTargetTag), three workers on patch p1 (131.0, 159.5) showed a 2:1 north:west dock-face split, with worker ...1138 switching from west to north face at loop 348. That recording lacks `orderTargetTag` and cannot distinguish a target change from pathfinding. The two-hop bounce verified here on the bottom base at (131.0, 46.5) — same patch dimensions, same Minkowski geometry, same evaluateArrival rules — is consistent with the top-base p1 observation rather than directly observed there.

**EM status:** the EM's existing `evaluateArrival` already models two-hop bounces when both docks are occupied. `assignToNearestPatchByDistance` sets initial targets (§0); arrival rerouting provides the same mechanism that produces dock-face diversity in SC2. No new emulator code is required for this finding.

### Pickup positions and patch facing (#832, #833)

**SC2 pickup positions (#832 investigation, confirmed stationary):** Workers decelerate to a complete stop at the patch outline, then sit motionless until the harvest is done (carrying shows 46 loops after the arrival loop) and for the 8-loop pause after it. Zero movement during approach animation. Per-loop data:
- Narrow-side approach: stops at 0.856u from patch center (Minkowski predicts 0.875u, Δ=2.2%)
- Wide-side approach: stops at 1.452u from patch center (Minkowski predicts 1.375u, Δ=5.6%)

**Patch facing (#833 investigation):** Player-side TorchesAIE patches face 0° (146/154), opponent's 8 face 270° (y-mirror). EM's fixed PATCH_HW=1.0 along x, PATCH_HH=0.5 along y is correct for 0° facing. Multi-map recording tests added for AcropolisLE, TritonLE — requires SC2 client.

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

**EM implications:**
1. **No deceleration at turns.** Workers maintain full speed around obstacles. The EM should not model speed reduction during direction changes.
2. **Clearance distance = half-extent + ~0.34u** (slightly less than probe radius 0.375). The routing uses a collision boundary slightly smaller than the full probe radius.
3. **Path extension is 13-15%.** The EM has no mineral patches in its worker NavMesh: adding them made walk accuracy worse (#846).
4. **SC2 chooses the side with more open space.** Always routes right (away from Nexus) for mineral patches.

Data: `profiler/mineral-obstacle-routing-run1.json`, `profiler/nexus-obstacle-routing-run1.json`.

### Per-loop path comparison, EM against SC2 (one worker, #840)

One worker alone, so patch selection plays no part. Recorded before the `homePatch` removal; the one-worker walk and the 105-loop cycle have not changed since.

**Per-loop path comparison (1 worker, p0, heading -85°, bottom base TorchesAIE):**
- Dock: EM 0.002u from SC2 (124.929, 43.353 vs 124.927, 43.353)
- Deposit: EM 0.010u from SC2 (2.884u vs 2.874u from TH center)
- Return leg: 0.002–0.046u per loop (excellent)
- Approach leg: 0.003–0.117u per loop (remaining gap from deposit timing — EM starts 1 accel step behind SC2)
- Cycle length: both 105 loops (match)

**Per-loop path comparison (1 worker, p2, heading -17°, bottom base TorchesAIE):**
- Dock: EM 0.013u from SC2 (129.647, 46.916 vs 129.635, 46.922)
- Deposit (cycle-start position): EM 0.006u from SC2 — EM d=3.007u vs SC2 d=3.001u from TH
- EM deposit TARGET: 2.874u (circular model) — but EM actually stops at 3.007u
- Approach leg (deposit→dock): 0.006–0.123u per loop. EM 1 accel step behind SC2 (same as p0)
- Return leg (dock→deposit): 0.001–0.207u per loop. Max delta at idx 105 from deceleration timing
- Cycle length: both 110 loops (match)

**Key finding — deposit distance discrepancy is from the deposit TARGET, compensated by stopping mechanics:**
1. EM targets 2.874u (circular), SC2 stops at 3.001u — the circular target is 0.127u too close to TH
2. The extra 0.127u "runway" gives the EM 1 more acceleration step on the return leg (EM decelerates 1 loop later than SC2)
3. The higher speed from the extra accel step + residual speed carries the EM past its target to 3.007u — coincidentally matching SC2's 3.001u
4. The deceleration timing difference produces the 0.207u max delta mid-cycle, but positions converge at cycle boundaries
5. This compensation is heading-dependent — it works for p2 but won't generalise to all headings

**Deceleration fix:** `moveOneLoop` now computes `totalRemainingDist` through all NavMesh waypoints for the stopping distance check. Previously, intermediate waypoints disabled deceleration (workers flew at max speed through collinear triangle-boundary waypoints and snapped to target).

**Deposit residual speed:** After DEPOSITING_MINERALS phase ends, worker preserves 1 acceleration step (0.219 u/s) into the approach walk. SC2 starts at ~0.428 u/s (2 steps — 1 preserved + 1 from first-loop acceleration).

**Deposit heading investigation (per-loop path comparison resolves mechanism):**

SC2 deposit distance varies with heading. The EM uses a fixed circular 2.874u. Measured from 8w bottom base profiler (all return legs confirmed straight, P/SL=1.0):

| Heading | Patch | SC2 Dep Dist | Circular | Delta |
|---------|-------|-------------|----------|-------|
| -85° | p0 | 2.874 | 2.874 | +0.000 |
| -53° | p5 | 2.877 | 2.874 | +0.003 |
| -42° | p4 | 2.845 | 2.874 | -0.029 |
| 0° | p1 | 2.861 | 2.874 | -0.013 |
| -8° | p6 | 2.906 | 2.874 | +0.032 |
| -32° | p7 | 2.927 | 2.874 | +0.053 |
| -17° | p2 | 3.001 | 2.874 | +0.127 |
| -74° | p3 | 3.034 | 2.874 | +0.160 |

6/8 headings within ±0.053u. Two outliers at ~17° and ~73° (near-axis headings perpendicular to Nexus face) show +0.13-0.16u. Models tested and rejected: rounded rectangle (RMSE 0.47), rect+offset along heading (0.41), rect perpendicular offset (0.37), face-scaled circle (0.47). All rectangular variants overshoot at diagonal headings.

**Resolution (Gate B, implemented #852):** Per-loop comparison confirmed the mechanism is the deposit TARGET, not stopping mechanics. The circular model was replaced with a chamfered-octagon model: `depositEdgePoint` with `NEXUS_CHAMFER=1.5` (Minkowski sum of chamfered 5×5 footprint + 0.375 worker radius). RMSE dropped from 0.076u (circular) to 0.017u across all 8 headings. The chamfer explains all three angle groups: face-normal (2.861–2.906u), near-corner face (3.001–3.034u), and diagonal/chamfer (2.845–2.927u). `NEXUS_CHAMFER=1.5` confirmed as unique minimum by chamfer sweep 0.5–2.5 (#871); next-best alternatives (1.25, 1.75) have 6.5× worse RMSE.

**Dock radius varies by heading:** Reverse-engineered from SC2 8w profiler: y-edge exit (patches p0, p5) R≈0.353, x-edge exit (patches p2, p4) R≈0.365, p7 R≈0.234 (possibly obstructed by p4). The EM uses the constant R=0.353. **Superseded as a model (2026-12-12):** the radius is 0.375 and the worker stops on the first loop inside it, 0.344 to 0.370u out (Finding 1), which covers 0.353 and 0.365. The p7 value is not explained. Per-loop dock trace: EM (129.647, 46.916) vs SC2 (129.635, 46.922) = 0.013u on p2.

---

## 16. Not Yet Modeled

Explicit gaps between the simulation and real SC2. Each gap's impact on economy accuracy is noted.

### Close/far patch income differential in unit tests

Real SC2 close patches (4-6 units from town hall) yield ~40% more per-worker income than far patches (7-9 units) due to shorter round trips. The model uses per-map ground truth positions for replay mode (correctly variable distances), but unit tests use variable distances (close=7.0u, far=7.5u) calibrated from SC2 API positions (#651). Oracle replay baselines are not affected.

### Building morph unavailability

Building morphs (Hatchery→Lair→Hive, CC→OC/PF) are tracked via tracker events and the building type is updated immediately. The morph period during which the building is functionally unavailable (can't produce units, reduced or absent capabilities) is not simulated. Impact: minor for economy — these morphs are infrequent and short relative to game duration.

### Worker pathing and terrain — NavMesh (#707, #734, #843)

Workers use NavMesh pathfinding (`NavMeshPathfinder`, built in `EmulatedGame.setTerrainGrid()`) with mineral patches registered as circular obstacles (radius 0.5, `MINERAL_PATCH_OBSTACLE_RADIUS`, increased from 0.3 in #766) on `TerrainGrid`. The A* over NavMesh triangles checks portal midpoint walkability via `grid.isWalkable()`, so obstacle changes affect routing without requiring NavMesh rebuild. Workers compute waypoint paths via `NavMeshPathfinder.findPath()` once per route and follow waypoints using existing `moveOneLoop()` acceleration physics. (Historical: workers previously used tile-based `AStarPathfinder` (#707); switched to NavMesh pathfinding when `setTerrainGrid()` was updated to build a NavMesh.) The final waypoint in the smoothed path is replaced with the actual target position (#766), so workers walk to their intended edge-point destination instead of the nearest tile center. Without this, the integer truncation in `findPath()` snaps goal positions to tile centers, and the half-integer coordinate offset between grid sizes (64×64 flat vs 160×208 TorchesAIE) causes different tile-boundary crossings, producing inconsistent walk distances. The per-patch approach docking formula (#656) and density-dependent scaling (#727) have been replaced by this physical obstacle routing. Path deviation emerges from simulation, not constants.

**Obstacle tile marking (#766):** Obstacle radius increased from 0.3 to 0.5 because all TorchesAIE mineral patches have integer x-coordinates (0.5 from any tile center in x). At radius 0.3, zero tiles were marked and obstacle-aware A* was a no-op. At radius 0.5, each patch marks 2 tiles, enabling A*-based path deviation. `enforceWall()` decoupled from the obstacle layer (checks `heightAt()==WALL` instead of `isWalkable()`) so mineral patch obstacles only affect worker A* routing, not army combat movement.

**Default terrain (#734):** `EmulatedGame()` constructor wires `TerrainGrid.emulatedMap()` (64×64) by default — all tests get obstacle-aware worker pathfinding without explicit setup. `setTerrainGrid()` overrides the default for real SC2 maps.

**Terrain grid auto-sizing (#756):** `setMineralPatchResources()` auto-sizes the terrain grid when seeded patches exceed the current grid dimensions. Real SC2 maps have mineral patches at coordinates up to (162, 150) — far beyond the 64×64 emulated map. Before #756, `AStarPathfinder.nearestWalkable()` clamped out-of-bounds coordinates to the grid edge, producing garbage A* paths at expansion bases. The fix creates a flat walkable grid (`TerrainGrid.flatMap()`) covering all patch positions plus 16-tile margin. This improved mineralsCollectionRate MAPE by 5-12pp at 1-5 min checkpoints.

**Fog decoupling (#734):** Fog-of-war visibility filtering is controlled by `fogEnabled` (default false), independent of terrain. Previously gated on `terrainGrid != null`, which coupled pathfinding terrain with snapshot visibility filtering. Production profiles (`EmulatedEngine`, `EmulatedSC2Server`) enable fog explicitly.

**Building collision (#736, #743, #766):** `enforceWall()` checks terrain walls via `heightAt()==WALL` and building footprints via `insideFootprint()` — see §13. Army units cannot enter WALL tiles or building footprints (complete or incomplete). Workers are not affected by `enforceWall()` — they use the pathing grid obstacle layer for A* routing. `enforceWall` checks all buildings via `insideFootprint()` (entry-only: blocks if unit is outside and tries to enter). The `isWalkable` skip for obstacle-registered buildings was removed in #766 to decouple army movement from the worker obstacle layer. Initial buildings are registered as obstacles on `reset()`.

**Army building obstacles (#731, #811):** Buildings are registered as rectangular obstacles on `TerrainGrid` via `markRectangularObstacle()` from the moment construction starts (incomplete buildings block pathing, matching SC2). `enforceWall()` remains as a safety net for edge cases. All 7 navmeshes are rebuilt when a building is placed or destroyed — `MovementStrategy.rebuildMeshes()` rebuilds meshes from the modified terrain grid and clears all cached waypoints. Building obstacles are cleared on `reset()` via `clearAllObstacles()`.

**Resource obstacles (#732, #742, #811):** Vespene geysers are registered as 3×3 rectangular obstacles (half-extents 1.5) on `TerrainGrid` via `setGeyserResources()`. The 3×3 footprint matches gas buildings (Assimilator/Refinery/Extractor) confirmed as 3×3 in the SC2 data editor (#738). Mineral patches are already registered as circular obstacles (radius 0.5) by `WorkerSimulation` on the shared grid — army A* routes around both. Geyser registration triggers `rebuildMeshes()` to update all 7 navmeshes. Geyser obstacles are cleared and re-registered when `setGeyserResources()` is called, and cleared on `reset()` via `clearAllObstacles()`.

### Larva spawn calibration

Larva spawn interval (246 loops) and inject larva count (4 per inject) are estimated from community sources. `AutoSpawnCalibrationTest` exists but hasn't been run against sufficient oracle data to calibrate. Impact: affects Zerg unit production timing, not mineral/gas income directly.

### Chrono Boost interaction model

Whether multiple Chrono Boosts on the same building stack additively, refresh the timer, or are rejected. Currently modeled as a 50% speed multiplier for 448 loops (single application). Real SC2: a second Chrono Boost refreshes the timer (resets to 20 seconds). Impact: affects Protoss production timing for key units (early Stalkers, Immortals).

### Geyser entrance queuing

GasSlot supports configurable entrance queuing via `ENTRY_LOCK_DURATION` (default 0 = no extra lock; entry is still one at a time, `MAX_INSIDE=1`). When > 0, workers queue at the geyser entrance — only one enters per lock period. However, a 2D sweep (lock 0-20 × harvest 14-28) against 3w and 6w baselines (#639) showed **entrance queuing has no practical effect** — workers never arrive at the geyser simultaneously because walk cycle stagger keeps them apart. The 3w/6w gas gap is not from entrance contention but from per-geyser walk-distance rate interaction: no single gas harvest value satisfies both 3w (optimal at 16 loops) and 6w (optimal at 26 loops). Harvest was 26 then, the best compromise; it is 31.7 now. Sweep-test gas-only gaps: 3w -6.5%, 6w -0.4%. Dual-run gaps after #689: 3w vespene -1.4%, 6w vespene +0.4%. Impact: vespeneCollectionRate MAPE at 25.1% is a structural floor (#639 decomposition) — from per-worker gas harvest physics, integer worker count rounding, and PlayerStatsEvent cadence mismatch.

### ~~Rally point walk time~~ — MODELED (#763)

Newly produced workers spawn at the **town hall edge toward the mineral centroid** (TOWN_HALL_RADIUS from center), matching SC2's rally behavior. SC2 per-loop profiler (#767) confirmed probes spawn at (126.6, 161.4) = 2.75u from Nexus center toward mineral line. Implemented via `workerRallySpawnPos()` in EmulatedGame — applies to regular production, pinned injection, and base injection. **Known fault (#861):** initial and injected workers get the offset twice and start 5.62u from the centre. Impact: marginal for the pinned test gap (the dominant gap is per-worker rate at 2-3 w/p, not first-walk distance).

### Also not modelled

- SC2's stay-or-leave rule and patch choice at an occupied dock: measured, not yet in the EM (#840, §0).
- Acceleration per unit type (§20) and facing (§22).
- Random weapon speed (§1b).
- A working worker economy with the unified physics engine on (#859).

---

## 17. Economy Calibration

### Standing rules

1. **Real SC2 is available.** The SC2 client is installed. `PlaybookSC2RecorderTest` drives it via the API. Always record controlled baselines from real SC2 — never approximate or guess.
2. **Use controlled SC2 recordings, not oracle replays.** Oracle replays (blizzard ladder, tournament packs) have combat, scouting, harass, variable builds on dozens of different maps. They confound physics with player behaviour. Create isolated economy-only playbooks and record SC2 baselines for them.
3. **Debug-kill enemies in economy-focused recordings.** When recording SC2 baselines for economy calibration, use the debug API to kill all enemy units at game start. Enemy scouts, harass, and attacks confound economy measurements — the baseline must isolate economy physics from combat interference.
4. **Use real maps and real terrain.** The EM must run on the same map and terrain as SC2. Flat grids, synthetic maps, and coordinate offsets all create noise that masks real physics errors. If the comparison isn't apples-to-apples, the numbers are not valid for calibration.

### Methodology — pinned calibration (primary)

Two calibration modes, both on real TorchesAIE terrain (160×208 pathing grid cached at `terrain/Torches AIE.pathgrid`):

1. **Fixed-worker dual-run** (`calibrate()`): Playbook-driven, real terrain, real coordinates. EM runs the same playbook as SC2 with supply-triggered builds. Validates per-worker mining physics.
2. **Pinned build order** (`pinnedCalibrate()`): Replays SC2's exact build timings (probe completions, building placements at recorded positions) into the EM. Eliminates production feedback loop — isolates economy accuracy from build-order divergence. Building positions recorded in `*-buildings.json`.

**Snapshot fix:** EM's `snapshot()` excludes workers in BUILDING state (task=BUILDING during Protoss warp). Matches SC2's reporting — probe counts align without workarounds.

### Pinned calibration results (TorchesAIE, real terrain, fresh SC2 baselines, #768)

| Scenario | SC2 minerals | EM minerals | Δ | Probes | Note |
|----------|-------------|------------|---|--------|------|
| Single-base probes (tick 304) | 3700 | 2595 | **-29.9%** (−26.2% after #770; not measured since the 2026-12-08 timing change) | 36/36 | Dominant gap from missing contention walk extension at 2-3 w/p (#840) |

**Per-loop SC2 profiler (#763):** `WorkerPhysicsProfilerTest` recorded workers at per-game-loop resolution on TorchesAIE: 8w (8800 obs, 77 cycles), 16w (25300 obs, 183 cycles), 36w (7416 obs, 37 cycles). Measured constants replace aggregate-fit values:

Superseded values (§21 has the current ones: deposit 2, post-pickup 8, approach 23, approach + mine 45):

- **deposit = 0 loops (σ=0)** — SC2 deposits cargo in the same loop the worker arrives at TH. No dwell time.
- **post-pickup = 7 loops (σ=0)** — worker stays at patch 7 loops after cargo flip before departing. Deterministic.
- **approach = 20 loops always** — SC2 16w data: waited workers get full approach on top of their wait. No absorption.
- **approach+mine = 42.1 loops (σ=11.1)** — validates existing 20+22=42 decomposition.

**Previous deposit=12 was compensating for the missing post-pickup=7.** The two were coupled: removing deposit=12 without adding post-pickup=7 produces -93%. With both measured values, steady-state rates are correct.

**The -16.4% pinned gap is from A* first-walk inefficiency, not steady-state physics.** Fixed-worker comparison: Fixed 36w (all workers from tick 0) = +0.8% vs SC2, confirming per-worker physics is correct. Pinned (12→36 gradual injection, no buildings) = -10.8% vs SC2. The gap is **430 minerals = ~18 minerals per injected worker** (~3.6 delivery cycles lost).

Per-worker injection trace (unit-200, tick 14): first delivery takes 10 ticks (steady-state is 5). The A* path from base center (124.5, 159.5) routes through waypoint (121.5, 158.5) — the OPPOSITE direction — before reaching the actual mineral patch at (124.9, 164.5). The indirect route around mineral patch obstacles adds ~5 extra ticks per injected worker. 24 workers × 5 ticks × ~1-2 minerals/tick ≈ 240-480 minerals, accounting for the 430-mineral gap.

Building effects add ~340 minerals to the gap (300 cost + 40 worker-pause income loss). Rally exit point (2.75u head start from spawning at Nexus edge vs center) is negligible (~12 minerals across 24 workers). Cost deduction timing (EM deducts at training completion, SC2 at training start) affects intermediate balances but cancels at the final tick.

**SC2 first-delivery measurement (#767):** `WorkerPhysicsProfilerTest.profileFirstDeliveryTiming` recorded 24 newly-produced probes on TorchesAIE. All spawn at **(126.6, 161.4)** — the Nexus edge toward the mineral line, NOT the building center. First-delivery timing increases with saturation:

| Saturation | SC2 loops (ticks) | EM loops (ticks) | Delta |
|-----------|------------------|-----------------|-------|
| 12-19w | 139-151 (6.3-6.9) | ~220 (10) | -3.5t |
| 24-27w | 142-166 (6.5-7.5) | ~220 (10) | -3t |
| 32-36w | 173-205 (7.9-9.3) | ~220 (10) | -1.5t |
| **Mean** | **170 (7.7)** | **~220 (10)** | **-2.3t** |

Two outliers: 257 loops (11.7t) and 228 loops (10.4t) — likely contention events. Data in `profiler/first-delivery-timing-run1.json`.

**Fixes attempted and reverted:**
1. **Building footprint 6×6→5×5** — tile-center check is geometrically correct (SC2 buildings are 5×5) but breaks dual-run baselines: 8w overshoots from +0.4% to +12.9%. The 6×6 zone provides walk overhead that empirically matches SC2. Reverted.
2. **Rally exit point** — SC2 probes confirmed to spawn at Nexus edge (126.6, 161.4 on TorchesAIE). But spawning at the edge without recalibrating constants breaks baselines. Reverted.

Historical: #768 is closed and both have since landed.

**Fix applied and kept:**
- **Real building positions** — `cal-single-base-probes-buildings.json` recorded from SC2. The pinned test now uses real Pylon positions instead of (30, 30). Improved from -16.4% to -15.1%.

**Calibration regression (#768):** fresh SC2 baselines reveal the branch code overshoots at low saturation:

| Baseline | SC2 | EM | Delta | On main |
|----------|-----|-----|-------|---------|
| 8w | 2335 | 2635 | **+12.9%** | +0.4% |
| 12w | 3415 | 3325 | **-2.6%** | -0.3% |

Root cause: #766 tile-center snap fix (`smoothed.set(size-1, target)`) and obstacle radius 0.3→0.5 improved waypoint precision but shifted mining rates. **This regression must be fixed before any pinned test gap work can be validated.** See #768.

**Gap analysis before #768 (historical):**
- **~560 minerals** total gap (3710 - 3150)
- Building positions now correct — building methodology no longer a factor
- First-walk timing (2.3 ticks slow per worker) — needs rally exit point (blocked on #768)
- Contention model during transitions — needs investigation after rates are correct

**Previous:** single-base -9.3% (pre-#766), -6.2% (post-#766 pre-#763).

**Per-base tracking:** `CalibrationSnapshot.workersPerBase` captures per-town-hall `assignedHarvesters` from SC2 observation API. `PlaybookSC2Adapter.extractWorkersPerBase()` reads this from raw observation units. `pinnedCalibrate()` uses per-base data (when available) to inject workers at the correct Nexus via `injectWorkerAtBase()`. Existing baselines without per-base data fall back to main Nexus injection.

### Fixed-worker dual-run results (TorchesAIE, real terrain, fresh SC2 baselines, #768)

All baselines re-recorded from SC2 this session. Calibrate method uses real TorchesAIE terrain with actual SC2 patch positions.

See §6 saturation curve for the accuracy table.

### Completed accuracy work

| Phase | Issues | Key results |
|-------|--------|-------------|
| Gap decomposition (#744-#747) | #744, #745, #746, #676, #747 | 240-loop sliding window replaces EMA; starting worker cost bug found |
| Variance (#751-#755) | #751, #752, #753, #754, #755 | Cadence variance assumption inverted (EM σ=0.85 > SC2 σ=0.56); starting entity spending fixed |
| Terrain + distribution (#756-#761) | #756, #757, #758, #759, #760, #761 | Terrain grid auto-sizing; saturation-aware worker assignment; spending leaks fixed; MapTerrainCache; TorchesAIE pathing grid; building position recording; pinned calibration; snapshot building-worker exclusion. #760 is still open on GitHub |
| Worker distribution (#762) | #762 | Fixed two-base +80%→-5.2%: workers mine at training Nexus, auto-transfer disabled in pinned calibration, per-base tracking in CalibrationSnapshot |
| Real terrain baselines (#764) | #764 | Re-recorded all 13 baselines from SC2 with per-base workersPerBase data; revealed +6-19% A* pathfinding discrepancy on real terrain |
| A* tile-center snap fix (#766) | #766 | Root cause: integer truncation snaps targets to tile centers; half-integer offset changes tile-boundary crossings. Fix: replace final waypoint with actual target. MULE +1.4%→-0.1%. Secondary: obstacle radius 0.3 marks zero tiles on TorchesAIE (integer-x patch positions) |
| enforceWall decoupling (#766) | #766 | Decoupled army movement from worker obstacle layer; `enforceWall` checks `heightAt()==WALL`; obstacle radius 0.3→0.5 marks 2 tiles per patch on TorchesAIE; 12w +4.8%→+1.0%, MULE +1.4%→-0.7% |
| Steering avoidance (#769) | #769 | Per-loop steering forces replaced lateral dodge collision model; saturation-aware K via empiricalShape(). **Subsequently removed in #826** — SC2 workers walk straight lines; walk extension is from auto-mining patch selection (#840). #769 is still open on GitHub |
| Walk distance instrumentation (#786) | #786 | Per-loop position tracking in WorkerSimulation; accumulates forward movement, steering displacement, and collision push; revealed 3 distinct walk distance gaps (baseline +18%, steering +50-98%, reroute +550-1093%) |
| NavMesh containment (#819) | #819, #785 | enforceWall uses navMesh.locate() to relax false wall collisions; crossesUnwalkable uses navMesh containment instead of tile truncation; cumulative deflection A* recompute implemented (#785) |

### Open gaps — plan to address

| Gap | Evidence | Root cause | Fix path | Priority |
|-----|----------|-----------|----------|----------|
| ~~**Deposit duration was fictional**~~ | Fixed in #763 | Per-loop SC2 profiler: deposit = 0 loops (σ=0), not 12. The 12-loop value compensated for the missing 7-loop post-pickup departure animation | Measured: deposit=0, post-pickup=7 | **Done** — pinned single-base -1.1%, two-base +1.1% |
| ~~**High-saturation pinned test gap**~~ | Fixed in #763 | Root cause was the deposit/post-pickup compensation. Approach+mine=42 matches SC2 | Same fix — measured constants, not swept | **Done** — from -6.2%/-8.5% to -1.1%/+1.1% |
| ~~**Calibration regression from #766**~~ | Fixed in #768 | Acceleration ×1.4 → ×1.96, waypoint fly-through, threshold 0.17u, reroute 30, dodge 0.10 | Cycle timing matches SC2 exactly (110 loops). 8w: 0.0%-2.8%, 10w: +0.2% | **Done** — #768 |
| ~~**A* first-walk + rally exit**~~ | Fixed in #763 | Workers now spawn at Nexus edge toward mineral centroid (2.75u from center). SC2 profiler confirmed spawn position | Marginal pinned improvement (−30.7%→−29.9%); dominant gap is per-worker rate at 2-3 w/p | **Done** — #763 |
| **Contention walk distance** | Quantified in #786, partially fixed in #825/#826 | Baseline geometry fixed (#825, 1.0 w/p -0.2%). Reroute cascade fixed (#826, 1467→0 reroutes). Remaining gaps at 1.5-4.5 w/p from SC2 auto-mining patch selection creating uneven distribution (#831) | #840, then #850, #841, #844 | **Partially fixed** — 1.0 w/p converged, 2.0–4.5 w/p open (#840) |
| **Initial stagger recalibration** | Stagger 6.1 calibrated with a=3.5. With a=4.9, optimal value may differ | Workers accelerate faster, reaching patches sooner | Re-sweep against SC2 multi-run data (#770) | **Done** — #770 closed, 6.1 confirmed |
| **Gas docking re-sweep** | GAS_APPROACH_DOCKING_LOOPS=11.5 calibrated with a=3.5 | Faster walks may shift gas cycle timing | Re-sweep with a=4.9 (#771) | **Done** — #771 closed; the constant is unused now |
| **Gas worker estimation in standalone mode** | Standalone test uses `GAS_PER_WORKER_PER_MIN=38.0` from GT rate | Estimation, not observation. GT proximity counting is unreliable (#758) | For pinned calibration: record gas worker count from SC2 and inject at exact ticks. For standalone: estimation is acceptable | **Low** — gas rate is accurate in dual-run |
| **Terran/Zerg multi-base playbooks** | Only Protoss expansion tested | No controlled multi-base data for other races | Record cal-two-base-economy-terran.yaml and cal-two-base-economy-zerg.yaml from SC2 | **Done** — both recorded and run in `DualRunCalibrationTest` |
| **Multiple map support** | Only TorchesAIE pathing grid recorded | Different maps have different patch distances and terrain | Record pathing grids for 2-3 ladder maps. Run controlled playbooks on each | **Low** — TorchesAIE is sufficient for physics calibration |

### Rate algorithm

240-loop sliding window (11 ticks), matching SC2's quantisation (#676). See §14 for details.

### Gas harvest recalibration (#606, #615, #639, #689, #695)

Gas harvest duration: 31.7 loops / 1.415s (Liquipedia; SC2 profiler confirms 32 loops inside geyser, #665). Gas approach docking: 11.5 loops, unused since `87e11d11` (recalibrated #689, #695).

---

## 17b. Calibration Coverage Summary

| Category | Total | Calibrated | Published | Estimated | Placeholder |
|----------|-------|------------|-----------|-----------|-------------|
| Worker physics | 7 | 7 | — | — | — |
| Mining constants | 9 | 5 | 4 | — | — |
| Gas constants | 4 | 2 | 2 | — | — |
| Race mechanics | 17 | 1 | 12 | 4 | — |
| Train times | 67 | 25 | 2 | 6 | 34 |
| Build times | 53 | 37 | — | 15 | 1 |
| Upgrade times | 82 | — | 82 | — | — |
| Unit HP/shields (filled in, not checked: #862) | 68 | 18 | — | — | 50 |
| Unit attributes | 68 | 68 | — | — | — |
| Combat stats | 68 | 10 | — | — | 55+3 |
| Unit speeds | 36 | — | 36 | — | — |
| Building health | 53 | — | 53 | — | — |

**Overall: 173 calibrated, 191 published, 25 estimated, 143 placeholder.**

---

## 18. Key Calibration Tests

| Test | What it measures | Run with |
|------|-----------------|----------|
| MiningDurationCalibrationTest | Saturation curves + oracle MAPE sweep | `-Preport` |
| MiningAnimationMeasurementTest | Real SC2 mining animation via API | `-Dtest=MiningAnimationMeasurementTest` |
| GasHarvestCalibrationTest | Gas harvest duration sweep + oracle MAPE | `-Preport` |
| StandaloneEmulatedGameBaselineTest | Full economy MAPE, all fields | `-Preport` |
| DivergenceRegressionTest | Regression thresholds (units/buildings/economy) | `-Preport` |
| SC2TrainTimeCalibrationTest | Unit train times vs oracle replays | `-Preport` |
| SC2BuildTimeCalibrationTest | Building build times vs AI Arena replays | `-Preport` |
| SC2DataAttributeCalibrationTest | Unit attributes vs patch 5.0.16 ground truth | `-Preport` |
| SC2PlaybookCalibrationTest | Playbook economy validation | default suite |
| DualRunCalibrationTest | Tick-by-tick EmulatedGame vs SC2 baseline | default suite |
| MiningEfficiencyCalibrationTest | Per-race mining factor sweep | `-Pdiagnostic` |
| AutoSpawnCalibrationTest | Larva spawn interval, interceptor build time | `-Pdiagnostic` |
| RateCadenceDiagnosticTest | PlayerStatsEvent cadence + rate MAPE at different windows | `-Pdiagnostic` |
| ExpansionTransferDiagnosticTest | Expansion transfer delay, worker distribution per base | `-Pdiagnostic` |
| ContentionCalibrationDiagnosticTest | Per-phase cycle timing (8w/12w), saturation curve accuracy, acceleration/threshold/reroute/dodge/stagger sweeps, waypoint counts, regression isolation. The reroute sweep has no effect (#856) | `-Pdiagnostic` |
| ApproachDockingSweepTest | Phase duration, stagger, distance scale, gas harvest, and docking overhead sweeps | `-Pdiagnostic` |
| GasWorkerCycleDiagnosticTest | Per-phase gas cycle timing: walk, wait, inside, return, deposit | `-Pdiagnostic` |
| CycleVarianceDiagnosticTest | Per-worker cycle σ: EM vs SC2 controlled + oracle replay phase decomposition | `-Pdiagnostic` |
| WalkDistanceInstrumentationTest | Per-loop walk-to-patch distance at all saturations vs SC2 profiler | `-Pdiagnostic` (profile test), default suite (unit tests; three are red on purpose until #840 is done) |
| WorkerPhaseInstrumentationTest | Per-phase cycle timing, delivery validation | default suite |
| DockRetargetTest | Dock retargeting, queued workers, next trip to the patch last mined; one test red on purpose until #840 is done | default suite |
| PhysicsConfigLoaderTest, PhysicsConfigConsistencyTest | The configured values reach the simulation | default suite |
| ArmyPositionDualRunTest | Army positions against SC2 recordings | default suite |
| MorphTimeCalibrationTest | Morph times from replays | `-Pdiagnostic` |
| Recorders against real SC2 | Worker order targets, dock arrivals, patch choice, path distances, gas cycle: the list is in `docs/guides/test-catalog.md` | `-Psc2` |

---

## 19. Quarkus Config Properties

Worker physics and economy constants — override without recompiling:

```properties
# application.properties or -D flags
starcraft.physics.minerals.mining-duration-loops=22.0        # SC2 observed — restored in #634
starcraft.physics.gas.harvest-duration-loops=31.7   # Liquipedia 1.415s; SC2 profiler confirms 32 loops (#665)
starcraft.physics.gas.approach-docking-loops=11.5   # no effect since 87e11d11 (#777)
starcraft.physics.worker.deposit-duration-loops=0           # SC2 deposit is instantaneous (#883)
starcraft.physics.steering.approach-animation-loops=24.0     # with mining 46 loops at the patch (24+22, #881)
starcraft.physics.minerals.obstacle-radius=0.5  # A* pathing grid obstacle radius for mineral patches; 0.3→0.5 in #766
# starcraft.physics.steering.force-constant — REMOVED in #826 (steering model invalidated by SC2 profiler)
# starcraft.physics.steering.interaction-radius — REMOVED in #826
starcraft.physics.worker.acceleration=4.9                  # SC2Mapster × 1.96 — per-loop profiler validated (#768)
starcraft.physics.worker.deceleration=4.9                  # SC2Mapster × 1.96 — per-loop profiler validated (#768)
starcraft.physics.minerals.patch-docking-overhead-loops=22.0
starcraft.physics.minerals.patch-distance=7.0
starcraft.physics.worker.post-pickup-loops=8.0                # post-cargo-flip departure animation; per-loop traces (§21)
starcraft.physics.steering.reroute-threshold-loops=30.0   # no effect since #840 (#856)
# starcraft.physics.steering.collision-speed-factor — REMOVED in #826
# starcraft.physics.gas.interaction-radius — REMOVED (replaced by entry-speed-fraction, #784)
starcraft.physics.gas.entry-speed-fraction=0.6           # deceleration-aware geyser entry (#784)
starcraft.physics.minerals.patch-radius=1.5             # no effect: nothing reads it
starcraft.physics.worker.arrival-threshold=0.07         # only counts at low speed (#831)
starcraft.physics.gas.deposit-lock-loops=8.0
starcraft.physics.geometry.patch-hw=1.0                # mineral patch 2×1 half-width (exact fp 4096, #883)
starcraft.physics.geometry.patch-hh=0.5                # mineral patch 2×1 half-height (exact fp 2048, #883)
starcraft.physics.geometry.nexus-hw=2.5                # nexus 5×5 half-width (exact fp 10240, #883)
starcraft.physics.geometry.nexus-hh=2.5                # nexus 5×5 half-height (exact fp 10240, #883)
starcraft.physics.geometry.arrival-outline-radius=0.375 # probe collision radius (exact fp 1536, #883)
starcraft.physics.geometry.worker-deposit-radius=0.375  # = probe collision radius (exact fp 1536, #883)
starcraft.physics.geometry.nexus-chamfer=1.5           # 5×5 chamfer (exact fp 6144, verified #871)
starcraft.physics.geometry.worker-dock-radius=0.353    # historical — not used in production
starcraft.economy.rate-interval-loops=160
```

`application.properties` is what counts, for the app and for plain tests. Four `@WithDefault` values in `PhysicsConfig` still differ from it: 0.17, 7, 0 and 20 for the arrival threshold, post-pickup, deposit and approach (#864). Only properties read in `SimulatedWorker.configure()` have an effect.

**Static-field constants (not Quarkus config — set in code):**
- `SimulatedWorker.COLLISION_RADIUS` (0.75, was 0.375) — worker collision detection radius; calibrated #634
- `MineralPatch.CLOSE_PATCH_DISTANCE` (7.0f) — default close patch distance for first 4 patches; #651, raised from 6.7 in #825
- `MineralPatch.FAR_PATCH_DISTANCE` (7.5f) — default far patch distance for last 4 patches; calibrated #651 from SC2 API positions
- ~~`MineralPatch.PATH_DEVIATION_SCALE`~~ — **removed** in #707 (obstacle-aware A* replaced per-patch path delay formula)
- ~~`MineralPatch.PATH_DEVIATION_BASE`~~ — **removed** in #707
- `SimulatedWorker.ARRIVAL_THRESHOLD` (0.07) — SC2 per-loop profiler: workers arrive at ~1.3 u/s, v²/(2a) = 0.17u stopping distance (#768); threshold lowered with the speed gate in #831
- `SimulatedWorker.POST_PICKUP_LOOPS` (8.0) — post-cargo-flip departure animation; per-loop traces (§21); config: `starcraft.physics.worker.post-pickup-loops`
- ~~`WorkerSimulation.LOW_SATURATION_DODGE_SCALE`~~ — **removed** in #769 (per-loop steering replaced lateral dodge)
- `GasSlot.MAX_INSIDE` (1) — max workers inside gas building simultaneously; Liquipedia: "Only one worker can be inside the building collecting at any one time" (#682)
- `GasSlot.ENTRY_LOCK_DURATION` (default 0) — gas entrance queuing lock duration in loops
- `WorkerSimulation.GAS_DEPOSIT_LOCK_LOOPS` (8.0) — per-base gas deposit serialisation lock in loops; prevents simultaneous gas deposits at the same town hall; calibrated #682 by sweep against 6w dual-geyser baseline (lock 6–9 optimal, cliff at 13+)
- `NavMeshBuilder.EPSILON` (0.25) — Douglas-Peucker contour simplification epsilon; limits passage narrowing to 0.5 tiles total; see §2b
- `ClearancePathfindingMovement` per-radius meshes — 7 meshes via `polygon.buffer(-clearance)`, one per distinct collision radius (0.375–1.0); #805
- `NavMesh.SpatialIndex` cell size (8 tiles) — O(1) point location via grid-bucketed triangles; #813

---

## 20. SC2 Engine Architecture

### Fixed-Point Arithmetic (20.12)

SC2 uses 32-bit signed fixed-point (fixed32): 1 sign bit, 19 integer bits, 12 fractional bits. Smallest increment: 1/4096 = 0.000244u. All positions, velocities, radii, and angles use this representation. Deterministic — no IEEE 754 rounding mode variance.

**Impact on EM:** The EM uses `double` (53-bit mantissa). The primary source of per-loop speed difference is **direction decomposition**: SC2 truncates each movement vector component to fixed-point (12-bit fractional), reducing the effective per-loop distance by ~2.2% for non-axis-aligned headings. For a ~-85° heading: accel components (3, -39) fp give |v| = sqrt(1530)/4096 = 97.8% of theoretical. Fixed via `toFixed()` on movement delta components in `moveOneLoop()` / `moveLoops()` (#831). Speed truncation has zero effect (the accel step 0.21875 is exactly representable in 20.12 fixed-point).

**Lookup-table trigonometry:** SC2 uses deterministic fixed-point approximations/lookup tables for sin, cos, atan2, sqrt — not hardware FPU. Players have measured slight directional speed asymmetries (diagonal movement rounding varies by quadrant) caused by fixed-point vector normalization truncating toward zero.

### Simulation Rate

16 game-ticks per game-second at all speeds. At Faster (1.4x): 22.4 real-time loops/second, dt = 1/22.4s. Editor values (speed, acceleration) are in game-seconds. All unit stats in the SC2 editor are converted into per-tick fixed-point increments at this rate. Per-loop physics at Faster: dv = acceleration / 22.4, dx = v / 22.4. Matches EM's GAME_LOOPS_PER_SECOND = 22.4.

### Minkowski Edge Pathfinding

SC2 uses Minkowski sum for all pathfinding collision:

1. **Obstacle inflation**: The Minkowski sum of a map obstacle (mineral patch, building, cliff) and a unit's pathing radius pushes the obstacle's edges outward by that radius.
2. **Point-based pathfinding**: Once obstacles are inflated to their Minkowski edges, the pathfinder treats each unit as a single geometric point moving through the modified navigation mesh.
3. **Rounded corners**: Pushing edges outward via Minkowski sum naturally rounds off sharp corners, allowing units to glide smoothly around terrain.
4. **Collision resolution**: Beyond static geometry, Minkowski differences are used in physics (GJK algorithm) to calculate minimum separation vectors when dynamic units collide.

### Dual-Radius Collision

SC2 units use distinct radii for different collision layers:

- **Pathing Radius (Radius)**: Hard collision for terrain/building clearance. Used as the Minkowski offset in the funnel algorithm. Probe: 0.375.
- **Separation Radius**: Soft outer boundary for the Boids steering layer. Air units use this to clump tightly while moving and spread when idle. Ground units use it for gentle lateral steering before hard physical collision. Workers have unique separation/clumping tolerances. Removed from EM in #826.
- **Push Priority**: Collision resolution is strictly asymmetric based on unit state:
  - Moving friendly pushes idle friendly out of the way
  - Hold Position / Attacking units act as immovable anchors (high push resistance) — friendlies flow around them
  - Enemy units never cooperatively push — they act as hard obstacles

### Per-Tick Order of Operations

1. **Path re-evaluation**: Check if unit reached its first lookahead waypoint (within a fixed arrival tolerance, NOT distance == 0) or if dynamic buildings invalidated the local triangle corridor.
2. **Desired velocity + Boids steering**: Compute seek vector toward next waypoint, blend in separation/alignment forces from neighbors within Separation Radius, skip avoidance for friendly units moving in parallel at matching speeds.
3. **Turn rate + acceleration clamping**: Rotate unit's current facing angle toward desired velocity vector, capped by `TurnRate * dt`. Apply Acceleration or Deceleration. Note: many SC2 units (like Marines) have massive acceleration (1000) — reaching top speed in a single tick. Units like Siege Tanks or Mutalisks ramp up and drift. TurnRate is distinct from TurningRadius (stationary turn vs moving turn/banking).
4. **Position integration + hard collision pass**: Advance position by `velocity * dt`, then run iterative circle-circle and circle-wall depenetration so no two hard collision radii or terrain Minkowski edges overlap at tick end.

**EM status:** Facing angle is **decoupled from velocity** for standard ground units (Group A). Workers accelerate directly along the path vector regardless of facing — the 3-loop turn visible in facing data is cosmetic. Facing should still be tracked as a separate state variable for future weapon arc and air unit support. See §22.

### Unit Movement Archetypes

Units share underlying movement archetypes in UnitData.xml:

**Standard ground infantry (instant acceleration):** Marine, Zergling, Zealot, Marauder, Hydralisk. Acceleration ~1000 (top speed in 1 tick), TurnRate ~999.84. Once one unit matches, all in the group match using only XML stats.

**Standard ground vehicles (ramped acceleration):** Siege Tank, Hellion, Immortal, Stalker, Colossus. Lower acceleration/deceleration curves, wider pathing radii (0.625-1.375). Tests deceleration math and clearance-aware A*.

**Standard flying units:** Mutalisk, Viking, Phoenix, Banshee. Ignore terrain CDT meshes entirely, rely on SeparationRadius boids and turn-rate banking.

**Outlier units with special movement:**
- **Workers (SCV, Probe, Drone)**: Unique separation/clumping tolerances, specific deceleration smoothing when approaching resource nodes or build sites. Standard acceleration (4.9) but may have different approach physics.
- **Reaper, Colossus**: Cliff-traversal flags (Mover definitions ignoring cliff edges in CDT navmesh while still colliding with buildings).
- **Interceptor, Locust**: Interceptors use leash-based orbital steering around Carrier, Locusts use timed lifespan aggression steering.

### Verification Methodology

**4-stage unit gauntlet** — run each unit type through isolated scenarios. The first scenario that fails identifies which math subsystem is wrong:

1. **Straight-line acceleration/deceleration (open field)**: Tests speed, acceleration, deceleration, and fixed-point step truncation (1/4096). If a unit diverges here, velocity integration or stopping distance formula doesn't match.
2. **180-degree turnaround (open field)**: Tests TurnRate, stationary turn vs moving turn (TurningRadius), angle representation. Units with high turn rates pass; slow-turning units fail here.
3. **Single-corner pathing (past a 2x2 building)**: Tests Radius (Minkowski offset in funnel) and waypoint arrival tolerance. If a unit cuts corners differently, funnel corner-offset geometry or Radius lookup is off.
4. **Pairwise pushing (2 units through a choke)**: Tests SeparationRadius, PushPriority, and parallel-movement boids filtering.

**Automated diff metrics** — when comparing EM log against SC2 replay log, compute per tick:
- **Position error (dx, dy in 1/4096 units)**: Check if error is 0, constant +/-1 (rounding direction mismatch: floor vs round-to-nearest), or growing linearly (speed/trig lookup mismatch).
- **First divergent tick (T_fail)**: The exact frame where error > 0. Looking at what the unit is doing on T_fail - 1 (starting a turn, clearing a building vertex, touching SeparationRadius) immediately isolates the buggy function.
- **Angle error (d_theta)**: Compare facing angles in raw fixed-point units to separate turning bugs from linear speed bugs.

**Single-unit isolation first**: Record a replay where a single unit walks around an obstacle. Dump (x, y) per game loop via s2protocol or PySC2. Tune funnel corner offset and turn/acceleration math until a single unit matches to 1/4096 before testing multi-unit groups.

### Validation Gates for Walk Geometry Changes

**These are hard stops, not guidelines. The full list is in §0 "Hard Gates".**

Any change to dock position, deposit position, interaction distance, or movement geometry must pass ALL gates before the change is committed:

1. **SC2 profiler data at the affected heading angles.** Not "§3 says X" — actual per-loop (x, y) data from SC2 showing where the worker stops/docks at the heading angle in question. The existing 8w profiler (`mineral-8w-run1.json`) has 8 workers at different headings — use it. If the needed heading isn't covered, record new data.

2. **1-probe cycle = 105.** Run `WalkDistanceInstrumentationTest#singleWorker_torchesAIE_perLoopTrace`. If it's not 105, the physics are broken.

3. **1.0 w/p within Gate 2 (≤5%) and unchanged per worker to four decimals.** Run the 1.0 w/p diagnostic and check ALL 8 workers individually. At 0 reroutes, every worker's walk distance is pure geometry — any shift means the geometry is wrong. Do not proceed to multi-probe until this holds.

4. **No regression at any previously-validated saturation level.** If 1.5 improves but 2.0 regresses, the change is wrong or incomplete. Diagnose the regression before committing.

### Diagnosing Per-Loop Movement Gaps for Any Unit

When the EM's loop count doesn't match SC2 for a unit, the gap is usually from one of three sources: (1) direction decomposition truncation, (2) arrival/decel onset mechanism, or (3) facing-coupled movement. The diagnostic below identifies which, in order.

**Phase 1 — Isolate and record.** Record per-loop (gameLoop, x, y) for a single unit in SC2 (debug-kill everything else). Record the EM's trace for the same walk. Compare loop counts side-by-side. Identify WHICH phase is off (accel, decel, or arrival).

**Phase 2 — Examine per-loop position deltas.** Compute dx, dy between consecutive SC2 loops. Convert to fixed-point: `dx_fp = round(dx × 4096)`. Look for integer-multiple patterns. For the Probe (#831), this revealed:

```
loop k:  dx_fp = k × 3,  dy_fp = k × (-39)
```

This tells you: the velocity accumulates fixed-point acceleration components, and the accel vector components are (3, -39) fp. The magnitude `sqrt(9 + 1521) = 39.115` vs the theoretical 40 gives the truncation factor (97.8%).

If deltas DON'T follow integer multiples, the unit may have per-loop heading recomputation, facing-coupled movement (Group B in §22), or other physics. The delta pattern itself tells you which mechanism SC2 uses.

**Phase 3 — Rule out formula-based explanations.** Before implementing, test whether changing the decel formula (`discreteStopDist`) fixes the gap. For the Probe, we tested `discreteStopDist(speed - decelStep)` — it matched SC2's trigger distance (0.992u ≈ 0.994u) but didn't change the EM's decel onset loop because the EM's higher speed/distance values cross the threshold on the same iteration regardless. The lesson: a formula change that works at SC2's speed values may have no effect at the EM's speed values.

**Phase 4 — Simulate with candidate fixes.** Write a Python simulation of the walk (accel → decel → arrival) with and without the candidate fix. Vary the arrival threshold to find which combination of movement-truncation + threshold gives the SC2 loop count. For the Probe:

| Configuration | Loops | Notes |
|---|---|---|
| EM before #831 (double, threshold 0.17) | 23-24 | Baseline |
| + fp direction decomposition only | 24 | +1 from truncation, but threshold absorbs it |
| + fp direction + threshold ≤ 0.01 | 26 | Matches SC2 — truncation + overshoot arrival |
| + fp direction + speed-gated threshold (≤ 2 decel steps) | 25-26 | Matches SC2 in actual EM |

This simulation step catches interactions between movement truncation and arrival mechanisms before touching the Java code.

**Phase 5 — Watch for side effects.** When implementing:
- **Position drift:** per-loop truncation accumulates directional error. Snap position to `targetPosition` on arrival to prevent cycle-over-cycle drift.
- **Speed bleed-through:** if the calling code detects arrival via `isAtTarget()` (threshold-based) instead of `moveOneLoop()` return value, the speed may not be zeroed. Zero it explicitly at phase transitions.
- **Arrival mechanism interaction:** `ARRIVAL_THRESHOLD` can mask the loop-count improvement from truncation. Gate the threshold on low speed so the probe decelerates fully before snapping.

### Implementation Recipe

Once the diagnostic identifies fixed-point direction decomposition as the cause:

1. **Truncate movement deltas:** `moveX = (float) toFixed(stepDist × dirX)`, `moveY = (float) toFixed(stepDist × dirY)` in both `moveOneLoop()` and `moveLoops()`.

2. **Gate post-move arrival threshold:** only fire when `currentSpeed ≤ DECELERATION × LOOP_DURATION × 2` (nearly stopped). This prevents mid-decel early termination.

3. **Snap position on all arrival paths:** set `position = targetPosition` whenever the unit arrives — overshoot, threshold, or calling-code detection.

4. **Zero speed at phase transitions:** `setTargetWithPath()` should zero speed unconditionally. Any calling-code arrival detection (`isAtTarget()` gate) should also zero speed.

5. **Verify:** run the 1-unit diagnostic. The cycle should match SC2's loop count. Only then add more units.

**Key insight:** The accel step in position units (e.g., 40 fp for Probe at Faster speed) is a small fixed-point number. Decomposing it into x/y components via `int(40 × cos(heading))` and `int(40 × sin(heading))` truncates each component, reducing the vector magnitude. The magnitude loss is proportionally larger for small numbers (the accel step) than for large numbers (the velocity at speed), so the per-loop truncation IS the dominant source of the speed difference between EM and SC2.

---

## 21. Per-Unit Trace Comparisons

Methodology: isolate 1 unit, record per-loop SC2 traces, generate matching EM traces, compare side by side until every loop matches. Only then add more units.

### Probe — Mineral Mining (TorchesAIE, nearest patch)

**SC2 data:** `profiler/mineral-8w-run1.json` worker tag 4356571137 — TOP face of patch (125.0, 42.5), TH (124.5, 48.5). 1 worker per patch, 0% contention. 9 consecutive cycles, all exactly 105 loops.

**Also:** `profiler/mineral-1w-facing-run1.json` — 1 Probe on a more distant patch (~3.3u walk), all others debug-killed. 1100 observations with facing angle. Confirmed facing decoupling, deceleration overshoot mechanism, and interaction radii.

**Geometry (after WORKER_DOCK_RADIUS / WORKER_DEPOSIT_RADIUS fix):**

| Property | SC2 | EM | Delta |
|----------|-----|-----|-------|
| Deposit position | (124.742, 45.636) | (124.738, 45.647) | 0.012u |
| Dock position | (124.927, 43.353) | (124.929, 43.353) | 0.002u |
| Walk heading (outbound) | -85.5° | -85.3° | 0.2° |
| Walk heading (return) | +94.6° | +94.7° | 0.1° |

**SC2 reference cycle (worker 4356571137, all 9 cycles identical):**

| Phase | SC2 | EM | Delta | Notes |
|-------|-----|-----|-------|-------|
| WALK_OUT | 25 | 24 | -1 | SC2 overshoots dock by 87 fp; EM snaps to target (#883) |
| MINE (approach+mine, not carrying) | 46 | 46 | 0 | Matched: APPROACH_ANIMATION=24 + MINING=22 |
| POST_PICKUP (carrying, stationary) | 8 | 8 | 0 | Matched |
| WALK_BACK | 26 | 25 | -1 | Same snap-vs-overshoot gap as WALK_OUT |
| DEPOSIT | 0 | 0 | 0 | SC2 deposit is instantaneous (#883) |
| **TOTAL** | **105** | **103** | **-2** | Gap from arrival snap, not constants (#883) |

The 2-loop gap is from the EM snapping to the target on the final movement step (`position = targetPosition` when `stepFp >= distFp`). SC2 takes the full deceleration step past the boundary — the dock is 87 fp inside the Minkowski boundary (`arrivalOvershoot_sc2`). Each walk is 1 loop short. The fix requires removing the snap AND fixing per-step direction decomposition drift — both coupled through fixed-point truncation. Applying the overshoot alone produces 102 (worse). All 9 physics constants are proven exact (#883), so the gap is in the arrival mechanism, not the constants.

**Mining constants (sigma=0 across all workers):** Approach+Mine = 45 loops, Post-Pickup = 8 loops.

**2-loop gap — RESOLVED via fixed-point direction decomposition (#831):**

**Root cause:** SC2 decomposes the per-loop movement vector into fixed-point (20.12) x/y components, truncating each toward zero. For the probe's ~-85° heading, the per-loop accel vector truncates from 40 fp to (ax=3, ay=-39) fp, giving |v| = sqrt(1530)/4096 = 0.009550 u/loop instead of the theoretical 0.009766 — a 2.2% reduction. Over 16 accel loops, this accumulates: the probe covers less distance during accel and each decel step covers less distance, requiring 1 extra decel loop per walk leg.

**Evidence:** SC2 profiler per-loop position deltas (worker 4356571137) confirm: dx = k × 3/4096, dy = k × (-39)/4096 for accel loop k. The delta components are integer multiples of fixed-point acceleration components, not floating-point ratios.

**Fix:** `toFixed()` on each movement delta component in `moveOneLoop()` and `moveLoops()`. Each `(stepDist × dir_x)` and `(stepDist × dir_y)` is truncated to 12-bit fractional before adding to position.

**Result:** 1-probe cycle: 103 → **105** loops. Walk phases: 25 + 53 + 25 + 2 = 105 (was 24 + 53 + 24 + 2 = 103). Both walk legs gain 1 loop from the reduced per-loop movement.

**What was investigated and ruled out:**
- `discreteStopDist(speed - decel_step)` (next-loop formula): doesn't change decel onset loop — EM triggers at same loop regardless
- Position-only fixed-point truncation: insufficient — only 0.03% effect vs needed 2.2%
- Speed fixed-point truncation: accel step (0.21875) is exactly representable in 20.12, so speed truncation has zero effect
- Continuous formula `v²/(2a)`: overshoots by 5+ loops
- Turn rate: facing is decoupled from velocity for ground units (§22)

---

## 22. Facing Angle — Decoupled from Velocity

**Source:** `profiler/mineral-1w-facing-run1.json` — 1 Probe, all others debug-killed, TorchesAIE, 1100 per-loop observations with facing.

### Key Finding

SC2 ground units have **two independent systems**: the velocity vector (controls position) and the facing angle (controls visual orientation and weapon arcs). For standard ground units including workers, velocity ignores facing — the probe accelerates directly along the path vector from loop 1 regardless of its facing angle.

**Empirical evidence:** At the deposit-to-walk transition, the probe's facing rotates from 140.2° to 320.2° (180°) over 3 loops. But the actual movement direction (computed from position deltas) is toward the target from the first loop. Path extension from the facing rotation: 0.00% outbound, 0.58% return. The 0.58% is likely fixed-point vector truncation, not turn radius.

### TurnRate

| Property | Value | Source |
|----------|-------|--------|
| TurnRate | 999.84°/game-second | Empirical — first turn step = 62.5°/loop × 16 loops/game-s = 1000°/s |
| Per-loop cap | 62.49°/loop (4467 fp) | 999.84 / 16 |
| 180° turn | 3 loops | Observed — consistent across all 8 cycles |

**Per-loop turn pattern (all 8 cycles identical):**

| Step | Facing delta | Speed | Notes |
|------|-------------|-------|-------|
| 1 | 62.5° (Turn A) / 65.1° (Turn B) | 0.0095 | First step — full TurnRate cap |
| 2 | 57.4° | 0.0192 | Below TurnRate — target angle updating as probe moves |
| 3 | 57.6° | 0.0289 | Arrives at target facing |
| 4+ | 0° | increasing | Facing stable, acceleration continues |

Steps 2-3 are below the TurnRate cap (62.5°) because the target angle (atan2 toward destination) shifts slightly as the probe's position changes during the turn.

### Group A: Facing-Decoupled Units (velocity ignores facing)

All workers (Probe, SCV, Drone), standard ground infantry and casters, hover/strafe ground units. These accelerate directly along the path vector regardless of facing. The EM does not need to model facing for position accuracy.

### Group B: Facing-Coupled Units (velocity depends on facing)

Banking air units (Mutalisk, Phoenix, Viking, Banshee, Carrier, etc.) — air movers have TurnRate and TurningRadius/banking physics that constrain velocity direction. Wheeled/tracked vehicles (Hellion, Cyclone, Siege Tank) — penalize sharp direction changes. These require facing-coupled movement when emulated.

### EM Implementation

**Not implemented:** `SimulatedWorker` has no facing. When it is needed, track it as a separate state variable: `facing += clamp(targetAngle - facing, -turnRatePerLoop, +turnRatePerLoop)` per loop. Do NOT couple it to velocity or position — facing is cosmetic for Group A units. Required later for weapon arc checks (units cannot fire until facing is within weapon's Arc tolerance).

### Deceleration at Base vs Patch

Per-loop SC2 data reveals two distinct arrival mechanisms:

**At the base (deposit):** SC2 deposit is instantaneous — the worker moves 0.019u on the loop after dropping cargo (5 deposits verified, `depositDuration_sc2AndEm`). `DEPOSIT_DURATION_LOOPS=0`. The previous 2-loop value was a compensation constant that produced 105 cycles with the wrong MAX_SPEED (3.15 zealot speed). With the correct MAX_SPEED (3.9375) and DEPOSIT=0, the cycle is 103 — the gap is from arrival snap, not deposit timing (#883).

**At the patch (dock):** The probe decelerates normally, then speed jumps from 0.054 u/loop to 0.000 in a single loop — a sudden "docking snap" that zeroes residual speed. No overshoot. The probe stops exactly at the dock position. The EM models this via `ARRIVAL_THRESHOLD`.

**Patch-side deceleration — RESOLVED.** The EM's decel onset fires at the same loop as SC2 (both at 16 accel loops). The 2-loop difference was NOT from the discreteStopDist formula — it was from fixed-point direction decomposition making each per-loop movement 2.2% shorter, so the probe needs 1 extra decel loop per walk leg. See "2-loop gap — RESOLVED" above.

---

## 23. Investigation Methodology

Patterns that have saved weeks and patterns that have wasted them, distilled from #826, #831, #843, and earlier physics debugging sessions.

### Triage: where to start

| Symptom | First check | Common trap |
|---------|------------|-------------|
| Mineral delivery divergence between EM instances | §1b determinism — `IdentityHashMap`, `HashMap` with identity keys, non-deterministic collection iteration | Assuming "same code = same output" without checking collection ordering |
| Economy gap at specific saturation | §0 "Walk Distance Accuracy" — which w/p? A trip to the patch last mined, or a retargeted one? Record order targets | Calibrating aggregate statistics before understanding single-worker behavior |
| Per-tick delivery mismatch vs SC2 | §14 tick-boundary quantization, §21 per-loop trace | Tweaking constants instead of tracing the actual per-loop position sequence |
| Walk distance wrong at all saturations | §2 movement physics — acceleration, arrival threshold, direction decomposition | Changing geometry (radii, distances) when the physics engine is the problem |
| Walk distance wrong at high saturation only | §15b auto-mining patch selection — reroute rate and mechanism | Adding steering/collision forces (removed in #826 — SC2 workers don't collide) |

### Rule 1: Isolate to minimum data first

**Always start from 1 worker, 1 obstacle, per-loop trace. Never calibrate from aggregate statistics.**

Shape-function calibration from 36-worker aggregate data wasted weeks (#826). A single-worker-plus-obstacle per-loop trace revealed the fundamental model gap (zero worker-worker collision) in minutes. The pattern:

1. 1 worker, 0 obstacles → verify basic cycle
2. 1 worker, 1 obstacle → verify routing
3. 2 workers → verify interaction (or lack thereof)
4. Full saturation → verify aggregate matches

Each step MUST pass before proceeding. If step 1 fails, steps 2-4 are meaningless.

### Rule 2: Incremental feature isolation for non-determinism

When the EM produces different results between runs, isolate which FEATURE triggers the divergence by testing progressively more complex scenarios (#843 methodology):

1. Base economy (12 workers, no actions) → deterministic?
2. + Continuous training → deterministic?
3. + Chrono Boost → deterministic?
4. + Single building → deterministic?
5. + Multiple buildings → deterministic?
6. + Expansion → deterministic?

The first scenario that fails identifies the trigger. Then disable individual subsystems within that scenario (e.g., pathfinder on/off) to pinpoint the root cause.

### Rule 3: Check collection ordering before anything else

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

### Rule 4: Three-run pattern analysis

When testing determinism, always run THREE instances, not two:

| Pattern | Meaning |
|---------|---------|
| run1 unique, run2==run3 | First run changes state that persists (static leak) |
| run2 unique, run1==run3 | Alternating — probably JIT compilation or cache warming |
| All three different | True non-determinism (identity hash codes, timing) |
| Inconsistent across test executions | Collection ordering — identity hash codes change with each JVM object allocation sequence |

The inconsistent pattern across test executions was the key clue for #843 — it ruled out static leaks (which would be consistent) and pointed toward identity-hash-dependent ordering (which varies with allocation history).

### Rule 5: JIT is rarely the answer

Before blaming the JIT compiler: Java 17+ uses strict floating-point by default (JEP 306). Test with `-Xint` (interpreter only). If the problem persists in interpreter mode, the JIT is not the cause. #843 was confirmed NOT JIT-related via `-Xint`.

### Anti-patterns

| Anti-pattern | Sessions wasted | Better approach |
|-------------|----------------|----------------|
| Calibrating shape functions from aggregate walk data | 3+ weeks (#826) | Single-worker per-loop trace |
| Adding compensation constants to match totals | Multiple sessions | Fix root cause physics |
| Assuming formulas can replace per-loop simulation | 1 week | Simulate per-loop, compare per-loop |
| Investigating at full complexity (46+ probes, 2 bases) | Multiple sessions (#843) | Start with 1 worker, escalate |
| Searching for mutable statics when the pattern is inconsistent | Hours (#843) | Check collection ordering first |
