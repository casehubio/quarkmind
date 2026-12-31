# SC2 physics constants — replaced models and old results

**Nothing in this file is current.** It holds the parts of `docs/sc2-physics-constants.md` that were replaced, moved here word for word on 2026-12-23 (#895; the document as of `6cd66571`). What SC2 does and what the emulator does today is in that document. References such as "below", "above" or "§3" mean the old document. It exists so that nobody tries these models again, and so that the measurements in it are not lost.

| Part | Why it was replaced |
|---|---|
| The 105-loop cycle explained by a circular gather radius (#881) | The target is the patch centre and the walk ends inside the grown footprint (rung 1a); the circle gave 105 loops by luck |
| Walk physics as described before the ladder (#852, #881, #885) | Edge targets, dock direction and the circle are gone from the walk; the step, the outline and the braking rule are exact now |
| EM as built, and hard gates, before #895 | The rule for two or more workers is in the emulator since #879; the start and the assignment were replaced on rung 1f; the gates were looser than what holds today |
| Count of walks with a wrong aim, before the mesh | A count from before the walking mesh; `profiler/walk-differences.txt` is the list now |
| Walk distance baselines as described until 2026-12-25 (last part of this file) | The rows for 16, 24 and 36 workers were called production, but their workers were created at once |
| Remaining fix path (2026-12-13 to 12-17) | Finished or taken over by the ladder |
| Dual-run table, worker settings and gas workers of November (last part of this file) | Counted with a live enemy, or the setting is gone |
| Current Accuracy, as of 2026-12-17 | Measured before the exact walk; one explanation in it (uneven spread at 24 workers) did not hold |
| §2 Worker movement as a trapezoid (#768, #831) | SC2 changes the speed by exactly 40 fp per loop and brakes by the outline, not by a stopping distance |
| §3 Mineral mining: gap table, constants, cycle measurements, steering model | The steering model had no basis in SC2 (#826); cycle parts of 20, 42, 7, 2 and 12 loops were wrong; walk targets are no longer edge points |
| §4 Gas constants before 2026-12-23 | Rows about settings that do nothing or about a building radius that SC2 does not have |
| §4 Gas walk and cycle models (#665 to #827) | The approach at the geyser door and the congestion model were removed; the emulator's phase times there belong to older walks |
| §4 Liquipedia tables with emulator rates (before 2026-12-08) | Rates of an older emulator; they say nothing about today's |
| §6 Efficiency factors, saturation curves and per-phase tables (#655 to #768) | Totals from older emulators, and efficiency factors that no longer exist |
| §13 Patch obstacles and earlier footprint sizes | SC2's footprints are not all rectangles or 3x3 |
| §14 Mining and gas cycle breakdowns, saturation mechanics (#763, #684) | Average cycles of 8 workers (115 loops); each patch has its own exact cycle |
| §14 Cumulative drift, efficiency factors, overhead gap, approach docking | The sum of 55 was wrong (24 + 22 + 8 = 54); the rest described removed factors |
| §15 Table of removed steering code | A list of code that is gone |
| §15b Table "Where the EM differs" (2026-12-17) | Repeats the code of one day; §0 "EM as built" is kept up instead |
| §15b Obstacle routing implications and per-loop comparison EM against SC2 (before #895) | The emulator is now exact on these walks; clearance and corner points are known |
| §16 Worker pathing through NavMesh and terrain grid (#707 to #766) | Mining walks use the footprints and the walking mesh |
| §16 Geyser entrance queuing sweep, rally point walk time | Harvest 26 and the double rally offset (#861) are gone |
| §17 Calibration results, completed work and open gaps (#763 to #840) | Every number was measured on an older emulator; several "root causes" were later disproved |
| §19 Config listing before 2026-12-23 | Named settings as working that do nothing, and four differing defaults where there are two |
| §20 Direction decomposition with cut components (#831) | SC2 does not cut the parts of a movement towards zero; it loses bits while multiplying by the inverse length |
| §20 Minkowski edge pathfinding, general description | Described growing obstacles by the unit's radius; the recordings show plain footprints and corner points on triangle edges |
| §20 Validation gates, diagnosing steps and recipe of the model of #831 | Snap to the target, `toFixed` and the arrival threshold are no longer part of the walk |
| §21 Probe trace with the 2-loop gap (#831, #883) | The gap of 2 loops is closed; the walk is exact |
| §22 Deceleration at base vs patch | One rule, not two: the walk ends on the first loop inside the outline |
| The ladder as of 2026-12-23 | Moved to `docs/sc2-worker-ladder.md` on 2026-12-24; closed rungs are one line there. Old rung 10 (opponent) is rung 12 now |

---

## The 105-loop cycle explained by a circular gather radius (#881)

##### Walk Distance Accuracy (TorchesAIE)

**1-probe cycle: SC2=105, EM=105.** Fixed in #881 by switching the walk-to-patch target from the rectangular Minkowski boundary (`rectEdgePointFp`, 0.875 tiles from patch center) to SC2's circular ability-range approach (`R_worker + R_patch + R_harvest = 0.85 tiles` from patch center). The 0.025 tile difference (~85 fp along the approach direction) adds the 25th walk step.

---

## Walk physics as described before the ladder (#852, #881, #885)

###### Walk physics — implemented and validated

- **Velocity-blend movement model (#885)** — SC2's movement is NOT `dir × speed`. Each loop: speed = clamp(length(v) ± 40, 40, 720); direction re-aimed toward target via heading blend (16·d + 15·normalise(v)); velocity = trunc(w·speed/4096); pos += v. The velocity IS the displacement — no separate scalar speed. Speed feeds back from truncated velocity magnitude (not N×40 off-axis). 15/16 heading decay; the exact rounding is in "How SC2 takes one step" below (#895). Target = patch centre for outbound, town hall centre for return. Validated: one worker is at SC2's exact position on every loop to and from all 8 patches. See `VelocityBlendTest`. F+Dock (`frac=step/dist`) is superseded. All 9 physics constants remain proven exact (#883). 1-probe cycle: SC2=105, EM=105 (#895: eliminated transition-loop overhead — first movement now happens in the phase-transition loop, matching SC2)
- **Chamfered-octagon deposit model (#852)** — `returnTarget` uses `depositEdgePoint(basePos, dockPos, NEXUS_HW, NEXUS_HH, WORKER_DEPOSIT_RADIUS, NEXUS_CHAMFER)`. SC2 5×5 town halls have chamfered corners; the deposit boundary is the Minkowski sum of a chamfered octagon (HW=HH=2.5, chamfer=1.5) with the worker deposit radius (0.375 = probe collision radius, #883). `depositEdgePoint` extends `rectEdgePoint` with a chamfer plane: `t = min(face_x, face_y, chamfer)`. RMSE=0.017u across 8 measured headings (was 0.076u circular). **NEXUS_CHAMFER=1.5 best fit (#871):** chamfer sweep (0.5–2.5 in 0.25 steps) confirms 1.5 is the unique minimum — RMSE=0.017u, next-best 1.25/1.75 at 0.11u. Verified in #871: uniquely determined from 8-heading deposit data, no alternative within 0.1u. The 0.017u residual is from per-heading overshoot variation, not chamfer imprecision (#883)
- **Return target uses dock direction** (#838) — deposit toward docking point (via `miningTarget`), not toward patch center. Confirmed by SC2 profiler: deposit heading matches dock heading at all 8 measured angles
- **Velocity at deposit** — workers start from v=(0,0) at deposit→walk transition (#885). SC2 recordings show first step = 40 fp magnitude (1 accel step from rest). The old model (preserve ACCEL_STEP_FP through deposit) is superseded
- **Total-path deceleration** — `moveOneLoop` computes `totalRemainingDist` through all NavMesh waypoints for the stopping distance check. Workers decelerate based on distance to final destination, not to intermediate triangle-boundary waypoints
- **Circular gather radius (#881)** — walk-to-patch target is a circular approach point from the patch center, not the rectangular Minkowski boundary. `miningTargetFp` computes: `R_gather = R_worker(0.375) + R_patch(0.375) + R_harvest(0.1) = 0.85 tiles` from patch center, projected along the worker→patch ray. SC2's `CAbilHarvest` uses unit-to-unit circular collision radii + ability Range, not the 2×1 pathing footprint. The rectangular boundary was at 0.875 tiles (HH+ARRIVAL_RADIUS); the circular is 0.025 tiles closer (~85 fp along approach), adding the 25th walk step. The measured SC2 dock is 28 fp further than the catalog sum (3510 vs 3482 fp from center) — likely a CAbilHarvest approach buffer to prevent truncation-induced out-of-range on arrival. The speed-gated arrival check (speed ≤ 2×decelStep) is a separate mechanism for low-speed proximity arrival

---

## EM as built, and hard gates, before #895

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

###### Hard Gates — Violation = Stop and Revert

**Gate 1 — SC2 data before geometry changes.** Never change dock, deposit, or interaction distance geometry without SC2 profiler data at the affected heading angles. Record per-loop SC2 positions and verify the actual geometry matches the proposed model.

**Gate 2 — 1.0 w/p ≤5% after any walk change.** At 1.0 w/p there are 0 reroutes — walk distance is pure geometry.

**Gate 3 — No regression at any validated saturation level.** A regression at ANY level is a hard stop — diagnose before committing.

**Gate 4 — 1-probe cycle must still be 105 after any walk change.** The most fundamental invariant.

**Gate 5 — Path first, timing second.** Verify spatial paths match SC2 (deposit/dock positions, walk trajectory) before comparing walk distances or timing. A walk distance match from wrong endpoints is coincidence, not correctness.

---

## Count of walks with a wrong aim, before the mesh

Walks with a wrong aim somewhere: 1191 before, 227 after. 12 of the 227 are lone workers whose goal the checking script guessed wrong; the rest are workers in groups and belong to levels 2 to 4.

---

## Remaining fix path (2026-12-13 to 12-17)

###### Remaining fix path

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

## Current Accuracy, as of 2026-12-17

#### Current Accuracy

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

---

## §2 Worker movement as a trapezoid (#768, #831)

#### 2. Worker Movement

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

## §3 Mineral mining: gap table, constants, cycle measurements, steering model

#### 3. Mineral Mining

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

## §4 Gas constants before 2026-12-23

| Gas harvest duration | 31.7 loops (1.415s) | 32 loops (1.43s) inside geyser | Liquipedia 1.415s; SC2 profiler confirms 32 loops inside (#665) | **Published** — Liquipedia + #665 | `starcraft.physics.gas.harvest-duration-loops` |
| Gas approach docking | 11.5 loops (0.51s) | (entry animation + path deviation) | Dual-run sweep against 3w/6w baselines (#689, was 12.5 in #677) | **Does nothing** since `87e11d11` (#777): loaded, never read. Was calibrated in #689 | `starcraft.physics.gas.approach-docking-loops` |
| Gas deposit congestion | 0.0 (removed) | — | SC2 dual-geyser shows no throughput penalty vs 2× single-geyser (#696). Previous 4.0 loops/worker penalized throughput that SC2 doesn't penalize | **Removed** — #696 | `starcraft.physics.gas.deposit-congestion-per-worker` |
| Gas deposit lock | 8.0 loops | — | Deposit lock prevents immediate re-entry | **Default** | `starcraft.physics.gas.deposit-lock-loops` |
| Gas building radius | 1.5u | 1.69u (Assimilator API radius), 1.5u (3×3 tile half-footprint) | Rectangular footprint per CLAUDE.md rule (#775). SC2 API `Unit.getRadius()`=1.69 is the collision radius, not the pathing edge | **Calibrated** — #775 | `GAS_BUILDING_RADIUS` (compile-time) |

---

## §4 Gas walk and cycle models (#665 to #827)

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

---

## §4 Liquipedia tables with emulator rates (before 2026-12-08)

| 1w gas rate | 61/min | 88.1/delivery | 58.0 at 5u | -4.9% | Walk-limited; matches at close distance (#685) |
| 2w gas rate | 123/min | 43.7/delivery | 116.7 at 5u | -5.1% | Walk-limited; matches at close distance (#685) |
| 3w gas rate | 163/min | 33.0/delivery | 165.6 at 5u | +1.6% | Rotation-limited: workers queue at entrance, docking overlaps with wait time (#695). Matches Liquipedia |
| 2x3w gas rate | 325/min | 16.5/delivery | 330.5 at 5u | +1.7% | Follows from 3w fix. 0% throughput loss at 5u (#695) |

###### Minerals — Liquipedia vs EM

| Parameter | Liquipedia | Loops | EM value | Delta | Rationale |
|-----------|-----------|-------|----------|-------|-----------|
| Occupy time | 1.99s | 44.6 | mining(22)+approach(23)=45 | ~0% | Liquipedia measures total time at patch; EM decomposes into mining animation + approach docking |
| Pause before return | 0.3571s | 8.0 | post-pickup=8 loops | 0% | Liquipedia measures patch pause; the EM's post-pickup departure is the same 8 loops. The deposit is a separate 2 loops. Previous deposit=12 was compensating for missing post-pickup |
| Mineral cargo | 5 (7 rich) | — | 5 (`MINERAL_CARGO`) | 0% | Direct match |
| Max rate / 8 fields | 1206/min | — | — | — | Theoretical (zero walk time) |
| 16w rate | ~925/min | — | ~912 at tick 304 | -1.4% | Dual-run calibration (#661) |
| 24w rate | ~1140/min | — | ~1108 at tick 304 | -2.8% | Dual-run calibration (#661) |

###### MULE — Liquipedia vs EM (trip-based)

| Parameter | Liquipedia | EM (trip-based) | Delta | Source |
|-----------|-----------|-----------------|-------|--------|
| Cargo per trip | 25 | 25 (`MULE_MINERAL_CARGO`) | 0% | **Empirically verified** (#726): 25 gives +1.4% vs SC2, 30 gives +12.3%. 13 trips × 25 = 325 min/lifetime |
| Mining overhead | — | 20 loops (`MULE_MINING_OVERHEAD_LOOPS`) | — | Calibrated from SC2 dual-run MULE isolation baseline (#717) |
| Total yield | 225 minerals | ~263 (3615-3352 worker baseline at tick 305) | **+17%** | EM trip-based at standard distances; Liquipedia assumes ideal short distance |
| Isolation delta | — | -0.1% (EM=3560 vs SC2=3565) | — | MULE isolation playbook (#717, improved by #766 tile-center snap fix) |
| Lifetime | 64s | 1452 loops (64.8s) | +1.3% | SC2 dual-run calibration (#613) |
| Mining model | trip-based | trip-based (walk→mine→deposit→repeat) | — | Replaced flat rate (#717); uses WorkerSimulation movement physics |

---

## §6 Efficiency factors, saturation curves and per-phase tables (#655 to #768)

#### 6. Mining Efficiency Factors

**Factor removed (#623).** Edge-to-edge walk distances, decomposed mining phases (approach=24, mine=22, post-pickup=8, deposit=0), transition loop cost (#661), and worker stagger (6.1 loops) produce correct mineral totals without compensation. Collision speed factor disabled (1.0) since #661. Lateral dodge collision model replaced by per-loop steering avoidance (#769), subsequently removed in #826 — walk extension comes from SC2 auto-mining patch selection (#840), not worker collision (§15). All races use factor 1.0.

Previous per-race factors (Protoss=0.997, Terran/Zerg=0.984) were from oracle replay MAPE sweep, which conflated worker allocation differences with physics. The dual-run isolates physics and shows no race-specific difference.

##### Saturation curve accuracy (TorchesAIE, real terrain, fresh SC2 baselines, #768)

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

##### SC2 dual-run gas calibration (fresh baselines, #768)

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

##### Saturation curve (SC2 dual-run, Protoss, TorchesAIE_v4)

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

## §13 Patch obstacles and earlier footprint sizes

Confidence: **Published** (SC2 data editor). Evolution Chamber corrected 2×2→3×3 (#738). Gas buildings (Assimilator/Refinery/Extractor/Assimilator_Rich) corrected 2×2→3×3 (#738) — matches 3×3 geyser footprint (#742). Nydus Canal corrected 2×2→3×3 (#750) — SC2 data editor Footprint3x3.

**Rectangular vs circular collision (#736):** The rectangular footprint differs from the old circular radius at diagonal positions — the rectangle extends to sqrt(hw²+hh²) at corners while the circle boundary is constant at max(hw,hh). For a 5×5 Nexus at (8,8): a unit at (10,10) is inside the rectangle (10 ≤ 10.5) but outside the circle (distance=2.83 > 2.5). This is correct SC2 behaviour — buildings occupy rectangular tiles, not circles.

**Mineral patch obstacles:** Circular obstacles (radius 0.5, `MINERAL_PATCH_OBSTACLE_RADIUS`) on the pathing grid for A* pathfinding (#766). Increased from 0.3 to 0.5 because all TorchesAIE patches have integer x-coordinates — at radius 0.3, the nearest tile center in x is 0.5 away (exceeding the radius), so zero tiles were marked. At 0.5, each patch marks 2 tiles. Converting to 2×1 rectangular footprint was tested (#733) but caused +4.1% MULE regression — the 2×1 rectangle blocks twice as many tiles.

---

## §14 Mining and gas cycle breakdowns, saturation mechanics (#763, #684)

##### Mining cycle breakdown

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

##### Saturation curve mechanics

With `MAX_MINERS=1`, the approach+mining+post-pickup duration (23+22+8=53 loops) controls patch occupancy. A patch is occupied 53/115 = **~46%** of each cycle. Two workers per patch alternate efficiently — one mines while the other walks. The approach+mine+post-pickup phase (53 loops) approximately fills the time the other worker spends walking (61 loops), producing near-zero contention at 2 workers/patch.

**EM steady-state per-worker rate (#763 diagnostic, 100-tick warmup, TorchesAIE):**

| Workers | EM rate | SC2 reference | EM vs SC2 |
|---------|---------|--------------|-----------|
| 12w (1.5 w/p) | 0.925/w/tick | 0.95/w/tick | -3% |
| 16w (2.0 w/p) | 0.872/w/tick | 0.88/w/tick | -1% |
| 36w (4.5 w/p) | 0.458/w/tick | ~0.37/w/tick | +24% |

Steady-state rates match SC2 at moderate saturation and exceed SC2 at high saturation. **Historical note:** worker-worker collision (removed in #826) added 8% walk overhead at 36w. Post-#826, the EM over-produces at high saturation because the contention walk extension from SC2 auto-mining patch selection is not yet modeled (#840).

##### Gas cycle breakdown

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

---

## §14 Cumulative drift, efficiency factors, overhead gap, approach docking

##### Cumulative drift

Small per-cycle rate errors compound through production feedback loops. The pinned single-base test (12→36 worker ramp) shows -29.9% at tick 304 (#768). The gap accumulates during the 20-28 worker range (2.5-3.5 w/p) where the EM's per-worker rate diverges from SC2 due to missing contention walk extension. SC2's auto-mining patch selection (#840) adds walk distance (+1.51u at 3 w/p, peak) by retargeting workers when they reach an occupied dock. The steering model (#769) was removed in #826 — SC2 workers walk straight lines with zero collision (§15). Per-loop walk distance instrumentation (#786) revealed three distinct gaps, all now resolved or re-attributed: baseline geometry (#825 — fixed, 1.0 w/p -0.2%), reroute cascade (#826 — fixed, 1467→0 reroutes), and contention walk extension (open in #840, then #841 and #844). See §3 and §15.

##### Per-race efficiency factors — removed

Factor removed in #623. With decomposed mining phases (mine=22, approach=24, post-pickup=8, deposit=0), SC2-measured acceleration (4.9 u/s², #768), intermediate waypoint fly-through, edge-to-edge walk distances, and obstacle-aware A* paths (#707), no compensation factor is needed. Saturation curve accuracy (#768): 6w +2.9%, 8w +2.8%, 10w +0.2%, 12w −3.2%.

##### The overhead gap — decomposed (#620→#631)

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

##### Per-patch approach docking — history

**#636→#679:** Per-patch approach docking evolved through `APPROACH_DISTANCE_SCALE` (#653, removed), per-patch formula with `PATH_DEVIATION_SCALE=0.4` and `PATH_DEVIATION_BASE=4.5` (#679), and density-dependent scaling (#727). **All removed in #707** — obstacle-aware A* pathfinding makes path deviation emerge from simulation, not constants. Current approach docking is `APPROACH_ANIMATION_LOOPS=24.0` only, uniform for all patches. See §3 for details.

**Delivery quantisation (finding):** Uniform phase constants produce discrete delivery counts because workers synchronise. Worker stagger (6.1 loops) breaks the phase relationship to hit the SC2 target.

---

## §15 Table of removed steering code

All steering code has been removed from production (#826):

| Component | Disposition |
|-----------|-------------|
| `applyApproachSteering()` | **Removed** — 209 lines of steering + collision code |
| `empiricalShape(w/p)`, `returnShape(w/p)` | **Removed** — data was kept in `steering/ApproachSteeringReference.java`, deleted in #928 (last in commit `b3aaeb99`): counted with a live enemy, read by nothing |
| K_base, K_return, R, COLLISION_SPEED_FACTOR | **Removed** from SimulatedWorker and PhysicsConfig |
| `cumulativeDeflection` field | **Removed** |
| Worker-worker collision resolution | **Removed from `WorkerSimulation` only.** With the physics engine on (`EmulatedEngine`, `EmulatedSC2Server`) workers are still collision bodies and move with `PhysicsEngine` code, without the #827 and #831 fixes (#859) |
| `markActiveMinersAsObstacles()` | **Removed** |
| Config: `force-constant`, `interaction-radius`, `collision-speed-factor` | **Removed** from application.properties |

---

## §15b Table "Where the EM differs" (2026-12-17)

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

---

## §15b Obstacle routing implications and per-loop comparison EM against SC2 (before #895)

**EM implications:**
1. **No deceleration at turns.** Workers maintain full speed around obstacles. The EM should not model speed reduction during direction changes.
2. **Clearance distance = half-extent + ~0.34u** (slightly less than probe radius 0.375). The routing uses a collision boundary slightly smaller than the full probe radius.
3. **Path extension is 13-15%.** The EM has no mineral patches in its worker NavMesh: adding them made walk accuracy worse (#846).
4. **SC2 chooses the side with more open space.** Always routes right (away from Nexus) for mineral patches.

Data: `profiler/mineral-obstacle-routing-run1.json`, `profiler/nexus-obstacle-routing-run1.json`.

##### Per-loop path comparison, EM against SC2 (one worker, #840)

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

## §16 Worker pathing through NavMesh and terrain grid (#707 to #766)

##### Worker pathing and terrain — NavMesh (#707, #734, #843)

Workers use NavMesh pathfinding (`NavMeshPathfinder`, built in `EmulatedGame.setTerrainGrid()`) with mineral patches registered as circular obstacles (radius 0.5, `MINERAL_PATCH_OBSTACLE_RADIUS`, increased from 0.3 in #766) on `TerrainGrid`. The A* over NavMesh triangles checks portal midpoint walkability via `grid.isWalkable()`, so obstacle changes affect routing without requiring NavMesh rebuild. Workers compute waypoint paths via `NavMeshPathfinder.findPath()` once per route and follow waypoints using existing `moveOneLoop()` acceleration physics. (Historical: workers previously used tile-based `AStarPathfinder` (#707); switched to NavMesh pathfinding when `setTerrainGrid()` was updated to build a NavMesh.) The final waypoint in the smoothed path is replaced with the actual target position (#766), so workers walk to their intended edge-point destination instead of the nearest tile center. Without this, the integer truncation in `findPath()` snaps goal positions to tile centers, and the half-integer coordinate offset between grid sizes (64×64 flat vs 160×208 TorchesAIE) causes different tile-boundary crossings, producing inconsistent walk distances. The per-patch approach docking formula (#656) and density-dependent scaling (#727) have been replaced by this physical obstacle routing. Path deviation emerges from simulation, not constants.

**Obstacle tile marking (#766):** Obstacle radius increased from 0.3 to 0.5 because all TorchesAIE mineral patches have integer x-coordinates (0.5 from any tile center in x). At radius 0.3, zero tiles were marked and obstacle-aware A* was a no-op. At radius 0.5, each patch marks 2 tiles, enabling A*-based path deviation. `enforceWall()` decoupled from the obstacle layer (checks `heightAt()==WALL` instead of `isWalkable()`) so mineral patch obstacles only affect worker A* routing, not army combat movement.

**Default terrain (#734):** `EmulatedGame()` constructor wires `TerrainGrid.emulatedMap()` (64×64) by default — all tests get obstacle-aware worker pathfinding without explicit setup. `setTerrainGrid()` overrides the default for real SC2 maps.

**Terrain grid auto-sizing (#756):** `setMineralPatchResources()` auto-sizes the terrain grid when seeded patches exceed the current grid dimensions. Real SC2 maps have mineral patches at coordinates up to (162, 150) — far beyond the 64×64 emulated map. Before #756, `AStarPathfinder.nearestWalkable()` clamped out-of-bounds coordinates to the grid edge, producing garbage A* paths at expansion bases. The fix creates a flat walkable grid (`TerrainGrid.flatMap()`) covering all patch positions plus 16-tile margin. This improved mineralsCollectionRate MAPE by 5-12pp at 1-5 min checkpoints.

---

## §16 Geyser entrance queuing sweep, rally point walk time

##### Geyser entrance queuing

GasSlot supports configurable entrance queuing via `ENTRY_LOCK_DURATION` (default 0 = no extra lock; entry is still one at a time, `MAX_INSIDE=1`). When > 0, workers queue at the geyser entrance — only one enters per lock period. However, a 2D sweep (lock 0-20 × harvest 14-28) against 3w and 6w baselines (#639) showed **entrance queuing has no practical effect** — workers never arrive at the geyser simultaneously because walk cycle stagger keeps them apart. The 3w/6w gas gap is not from entrance contention but from per-geyser walk-distance rate interaction: no single gas harvest value satisfies both 3w (optimal at 16 loops) and 6w (optimal at 26 loops). Harvest was 26 then, the best compromise; it is 31.7 now. Sweep-test gas-only gaps: 3w -6.5%, 6w -0.4%. Dual-run gaps after #689: 3w vespene -1.4%, 6w vespene +0.4%. Impact: vespeneCollectionRate MAPE at 25.1% is a structural floor (#639 decomposition) — from per-worker gas harvest physics, integer worker count rounding, and PlayerStatsEvent cadence mismatch.

##### ~~Rally point walk time~~ — MODELED (#763)

Newly produced workers spawn at the **town hall edge toward the mineral centroid** (TOWN_HALL_RADIUS from center), matching SC2's rally behavior. SC2 per-loop profiler (#767) confirmed probes spawn at (126.6, 161.4) = 2.75u from Nexus center toward mineral line. Implemented via `workerRallySpawnPos()` in EmulatedGame — applies to regular production, pinned injection, and base injection. **Known fault (#861):** initial and injected workers get the offset twice and start 5.62u from the centre. Impact: marginal for the pinned test gap (the dominant gap is per-worker rate at 2-3 w/p, not first-walk distance).

##### Also not modelled

- SC2's stay-or-leave rule and patch choice at an occupied dock: measured, not yet in the EM (#840, §0).
- Acceleration per unit type (§20) and facing (§22).
- Random weapon speed (§1b).
- A working worker economy with the unified physics engine on (#859).

---

## §17 Calibration results, completed work and open gaps (#763 to #840)

##### Pinned calibration results (TorchesAIE, real terrain, fresh SC2 baselines, #768)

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

##### Fixed-worker dual-run results (TorchesAIE, real terrain, fresh SC2 baselines, #768)

All baselines re-recorded from SC2 this session. Calibrate method uses real TorchesAIE terrain with actual SC2 patch positions.

See §6 saturation curve for the accuracy table.

##### Completed accuracy work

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

##### Open gaps — plan to address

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

##### Rate algorithm

240-loop sliding window (11 ticks), matching SC2's quantisation (#676). See §14 for details.

##### Gas harvest recalibration (#606, #615, #639, #689, #695)

Gas harvest duration: 31.7 loops / 1.415s (Liquipedia; SC2 profiler confirms 32 loops inside geyser, #665). Gas approach docking: 11.5 loops, unused since `87e11d11` (recalibrated #689, #695).

---

## §19 Config listing before 2026-12-23

Worker physics and economy constants — override without recompiling:

```properties
### application.properties or -D flags
starcraft.physics.minerals.mining-duration-loops=22.0        # SC2 observed — restored in #634
starcraft.physics.gas.harvest-duration-loops=31.7   # Liquipedia 1.415s; SC2 profiler confirms 32 loops (#665)
starcraft.physics.gas.approach-docking-loops=11.5   # no effect since 87e11d11 (#777)
starcraft.physics.worker.deposit-duration-loops=0           # SC2 deposit is instantaneous (#883)
starcraft.physics.steering.approach-animation-loops=24.0     # with mining 46 loops at the patch (24+22, #881)
starcraft.physics.minerals.obstacle-radius=0.5  # A* pathing grid obstacle radius for mineral patches; 0.3→0.5 in #766
### starcraft.physics.steering.force-constant — REMOVED in #826 (steering model invalidated by SC2 profiler)
### starcraft.physics.steering.interaction-radius — REMOVED in #826
starcraft.physics.worker.acceleration=4.9                  # SC2Mapster × 1.96 — per-loop profiler validated (#768)
starcraft.physics.worker.deceleration=4.9                  # SC2Mapster × 1.96 — per-loop profiler validated (#768)
starcraft.physics.minerals.patch-docking-overhead-loops=22.0
starcraft.physics.minerals.patch-distance=7.0
starcraft.physics.worker.post-pickup-loops=8.0                # post-cargo-flip departure animation; per-loop traces (§21)
starcraft.physics.steering.reroute-threshold-loops=30.0   # no effect since #840 (#856)
### starcraft.physics.steering.collision-speed-factor — REMOVED in #826
### starcraft.physics.gas.interaction-radius — REMOVED (replaced by entry-speed-fraction, #784)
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

---

## §20 Direction decomposition with cut components (#831)

**Impact on EM:** The EM uses `double` (53-bit mantissa). The primary source of per-loop speed difference is **direction decomposition**: SC2 truncates each movement vector component to fixed-point (12-bit fractional), reducing the effective per-loop distance by ~2.2% for non-axis-aligned headings. For a ~-85° heading: accel components (3, -39) fp give |v| = sqrt(1530)/4096 = 97.8% of theoretical. Fixed via `toFixed()` on movement delta components in `moveOneLoop()` / `moveLoops()` (#831). Speed truncation has zero effect (the accel step 0.21875 is exactly representable in 20.12 fixed-point).

**Lookup-table trigonometry:** SC2 uses deterministic fixed-point approximations/lookup tables for sin, cos, atan2, sqrt — not hardware FPU. Players have measured slight directional speed asymmetries (diagonal movement rounding varies by quadrant) caused by fixed-point vector normalization truncating toward zero.

---

## §20 Minkowski edge pathfinding, general description

##### Minkowski Edge Pathfinding

SC2 uses Minkowski sum for all pathfinding collision:

1. **Obstacle inflation**: The Minkowski sum of a map obstacle (mineral patch, building, cliff) and a unit's pathing radius pushes the obstacle's edges outward by that radius.
2. **Point-based pathfinding**: Once obstacles are inflated to their Minkowski edges, the pathfinder treats each unit as a single geometric point moving through the modified navigation mesh.
3. **Rounded corners**: Pushing edges outward via Minkowski sum naturally rounds off sharp corners, allowing units to glide smoothly around terrain.
4. **Collision resolution**: Beyond static geometry, Minkowski differences are used in physics (GJK algorithm) to calculate minimum separation vectors when dynamic units collide.

---

## §20 Validation gates, diagnosing steps and recipe of the model of #831

**Single-unit isolation first**: Record a replay where a single unit walks around an obstacle. Dump (x, y) per game loop via s2protocol or PySC2. Tune funnel corner offset and turn/acceleration math until a single unit matches to 1/4096 before testing multi-unit groups.

##### Validation Gates for Walk Geometry Changes

**These are hard stops, not guidelines. The full list is in §0 "Hard Gates".**

Any change to dock position, deposit position, interaction distance, or movement geometry must pass ALL gates before the change is committed:

1. **SC2 profiler data at the affected heading angles.** Not "§3 says X" — actual per-loop (x, y) data from SC2 showing where the worker stops/docks at the heading angle in question. The existing 8w profiler (`mineral-8w-run1.json`) has 8 workers at different headings — use it. If the needed heading isn't covered, record new data.

2. **1-probe cycle = 105.** Run `WalkDistanceInstrumentationTest#singleWorker_torchesAIE_perLoopTrace`. If it's not 105, the physics are broken.

3. **1.0 w/p within Gate 2 (≤5%) and unchanged per worker to four decimals.** Run the 1.0 w/p diagnostic and check ALL 8 workers individually. At 0 reroutes, every worker's walk distance is pure geometry — any shift means the geometry is wrong. Do not proceed to multi-probe until this holds.

4. **No regression at any previously-validated saturation level.** If 1.5 improves but 2.0 regresses, the change is wrong or incomplete. Diagnose the regression before committing.

##### Diagnosing Per-Loop Movement Gaps for Any Unit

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

##### Implementation Recipe

Once the diagnostic identifies fixed-point direction decomposition as the cause:

1. **Truncate movement deltas:** `moveX = (float) toFixed(stepDist × dirX)`, `moveY = (float) toFixed(stepDist × dirY)` in both `moveOneLoop()` and `moveLoops()`.

2. **Gate post-move arrival threshold:** only fire when `currentSpeed ≤ DECELERATION × LOOP_DURATION × 2` (nearly stopped). This prevents mid-decel early termination.

3. **Snap position on all arrival paths:** set `position = targetPosition` whenever the unit arrives — overshoot, threshold, or calling-code detection.

4. **Zero speed at phase transitions:** `setTargetWithPath()` should zero speed unconditionally. Any calling-code arrival detection (`isAtTarget()` gate) should also zero speed.

5. **Verify:** run the 1-unit diagnostic. The cycle should match SC2's loop count. Only then add more units.

**Key insight:** The accel step in position units (e.g., 40 fp for Probe at Faster speed) is a small fixed-point number. Decomposing it into x/y components via `int(40 × cos(heading))` and `int(40 × sin(heading))` truncates each component, reducing the vector magnitude. The magnitude loss is proportionally larger for small numbers (the accel step) than for large numbers (the velocity at speed), so the per-loop truncation IS the dominant source of the speed difference between EM and SC2.

---

## §21 Probe trace with the 2-loop gap (#831, #883)

##### Probe — Mineral Mining (TorchesAIE, nearest patch)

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

## §22 Deceleration at base vs patch

##### Deceleration at Base vs Patch

Per-loop SC2 data reveals two distinct arrival mechanisms:

**At the base (deposit):** SC2 deposit is instantaneous — the worker moves 0.019u on the loop after dropping cargo (5 deposits verified, `depositDuration_sc2AndEm`). `DEPOSIT_DURATION_LOOPS=0`. The previous 2-loop value was a compensation constant that produced 105 cycles with the wrong MAX_SPEED (3.15 zealot speed). With the correct MAX_SPEED (3.9375) and DEPOSIT=0, the cycle is 103 — the gap is from arrival snap, not deposit timing (#883).

**At the patch (dock):** The probe decelerates normally, then speed jumps from 0.054 u/loop to 0.000 in a single loop — a sudden "docking snap" that zeroes residual speed. No overshoot. The probe stops exactly at the dock position. The EM models this via `ARRIVAL_THRESHOLD`.

**Patch-side deceleration — RESOLVED.** The EM's decel onset fires at the same loop as SC2 (both at 16 accel loops). The 2-loop difference was NOT from the discreteStopDist formula — it was from fixed-point direction decomposition making each per-loop movement 2.2% shorter, so the probe needs 1 extra decel loop per walk leg. See "2-loop gap — RESOLVED" above.

---

## The ladder as of 2026-12-23

| Rung | What | State (2026-12-23, #895) | Test |
|---|---|---|---|
| 1a | Stopping line: first loop inside the outline | **Closed.** SC2 workers miss it by as little as 4 fp and take another step; none stops outside | `LiveWorkerCycleTest` |
| 1b | Deposit: land in one loop, first step out in the next | **Closed.** The EM did both in one loop since `da4d3ea6`, which hid a walk that was then one loop too long | `LiveWorkerCycleTest` |
| 1c | Whole cycles on P1 (straight, level) | **Closed.** 471 of 471 loops at SC2's exact position | `LiveWorkerCycleTest` |
| 1d | Rounding of a single step | **Closed.** All 1884 leg steps and all 132476 different recorded steps that steer straight for their target are exact, and one worker is at SC2's exact position on every loop to and from all 8 patches. The loops still wrong in walks among several workers belong to 1j; the numbers are in `RecordedWalkReplayTest`. Near a corner point (P3) the worker turns at once, see the rule below | `VelocityBlendTest`, `RecordedLegReplayTest`, `LiveWorkerCycleTest`, `RecordedWalkReplayTest` |
| 1e | Turning round a neighbour patch | **Closed for a lone worker.** Every recorded turn (P3, P6, out and back) falls on SC2's loop, P6 is at SC2's exact position on 429 of 429 loops and P3 has SC2's cycles. P4 and P5 go straight: their drift is rounding, not turning. Rule below | `RecordedLegReplayTest`, `LiveWorkerCycleTest` |
| 1f | The 12-worker start | **Closed.** Positions, target and first loop equal SC2 for all 12 on both bases; all 12 first walks are exact from start to end on both bases. Minerals equal SC2 on 28 of the first 40 ticks and are 5 or 10 off on the others (ticks 20 and 40 are equal). Layout below | `GameStartTest`, `DualRunCalibrationTest` |
| 1g | When a worker brakes | **Closed for a lone worker.** 2141 of 2141 decisions equal SC2. Rule below | `BrakeDecisionTest`, `RecordedWalkReplayTest` |
| 1h | A line that reaches the target exactly 0.25 tiles from a neighbour's corner | **Closed: SC2 goes round.** Shown by one worker alone, from (3,0) to P4, where the line meets P4's footprint 0.25 tiles from P7's corner (`lone-s30-p4-a..d`, two launches per base, identical per base). On the bottom base it heads for the point beside the corner, on the top base for the diagonal point (rung 1i). Both walks are exact on every loop | `LoneWalkTest` |
| 1i | One worker: route, braking and corner points | **Closed.** All 2738 loops of the 85 recorded one-worker walks are exact. Rules below | `RecordedWalkReplayTest`, `LoneWalkTest` |
| 1j | Mineral paths: walks among several workers that differ | **Open, start here.** 22 of 4654 walks, 120 loops. Largest groups: to P6 (9 walks, mostly one loop each), to P0 (4, one or two loops each). 37 of the 68 that were open came from the live opponent, see below | `RecordedWalkReplayTest` |
| 1k | Mineral paths: every path there is | Not started. Recorded and exact so far: from the nexus and from chosen start tiles to each patch, and home. To list first, then compare or record: from each patch to every other one (56 pairs, sent on from a full patch), home from every side of a patch, from the place where new workers appear | `RecordedWalkReplayTest` |
| 1l | Gas paths: one worker, each of the two geysers, both bases | Not started. Today a gas walk ends at a fixed distance from the building's centre, not at an outline (§4). On record: `calibration/cal-gas-walk-perloop-3w.json`, three workers on the left geyser of the top base, every loop from 634 to 6709, no order targets, opponent alive. Missing: one worker alone, the right geyser, the bottom base (recording approved 2026-12-23) | the disabled `oneWorkerGasRate` compared with a rounded Liquipedia rate, to be replaced |
| 1m | The same walk wherever the emulator runs: on map terrain and with the physics engine on | Open, found 2026-12-23. On terrain P5 of the bottom base is wrong on all 425 loops; with the engine on 1 of 3573 loops is right. See "Where the emulator does not use these rules" above. Its place in the order is not decided | none yet: the walk tests run without terrain and engine |
| 2 | Two workers on one patch | **Open, after 1j.** Stay or leave differs on 81 of 3807 recorded arrivals, 29 of them with exactly 25 loops left. The patch chosen differs too, see rung 4 | `ArrivalDecisionTest` |
| 3 | Sharing out: 8, 12, 16 workers. Sent to a patch, find it full, sent on, and the next one full as well | Waits for 1 and 2. One arrival goes against "a forced leave takes the patch with the fewest workers": `corner-s1-a` loop 98 | — |
| 4 | The same at 24 and 36 workers, where being sent on cascades | Waits for 1 to 3. Do not tune: SC2's pick rules are known (§15b). The emulator does not follow them everywhere: outside the `sweep-*` runs it picks another patch than SC2 on 136 of 727 leaves. Replace the disabled `walkDistanceDropsAtHighSaturation` by a comparison with the exact 24- and 36-worker recordings (they exist) | `DockFaceCalibrationTest` gate 7, `ArrivalDecisionTest` |
| 5 | Several workers on gas: one inside, the others wait; three and more per geyser | Waits for 1l and 2 | — |
| 6 | Rebalancing: workers are taken off minerals or gas, killed or added | Waits for 3 to 5. On record: `rebalance-kill1of4` (no order targets, opponent alive), `interrupt-*` (one worker pulled off a harvest) | — |
| 7 | Walking to any point on open ground (MOVE order) | Waits for 1. On record: the legs of the two recordings below | — |
| 8 | Round obstacles: patches, geysers, the nexus, other buildings, several in a row | Waits for 7. On record: `mineral-obstacle-routing`, `nexus-obstacle-routing` (bottom base, 802 loops each) | — |
| 9 | Round cliffs, down ramps, through narrow places | Waits for 8. Needs the walking mesh of the map | — |
| 10 | How a live opponent changes our workers' paths | Open question, last: only when all of the above is right without an opponent and the economy matches. What is known: "A live opponent changes our recordings" below | — |

---

## Walk distance baselines as described until 2026-12-25

Moved here word for word from §0 of the physics doc. Two things in it are wrong. The rows for 16, 24 and 36 workers are not production: the recordings (run 3 and later) hold workers created at once by debug command, so the two tables below count the same files with different filters. And the "unresolved" 3.64u over 23 trips was the top base of the *production* recordings `like-for-like-16w` run 2, as first made (`5fd6b05b`, table of that commit: 3.40u = 25 trips at 3.16u and 23 at 3.64u).

**One worker alone is exact:** SC2's position on every loop, to and from all 8 patches (rung 1i below). Walk distances are only a check on many workers at once. They say nothing about the route.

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

---

## Corner rules removed on 2026-12-25 (#898)

Moved here from §0 of the physics doc. Each rule was switched off and all 4739 recorded walks were replayed: without these two every walk comes out the same.

**1. Looking along the line on every second loop only.** Now the emulator looks on every loop. What the old text calls a dead end is wrong since the exact limit of a clear line is known (2026-12-24). The old text:

- **The second look** (2026-12-23). A straight line creeps nearer to a corner while the worker walks, because steps are rounded. SC2 notices, but only on every second loop after setting off. It turned on steps 13 (`side-8w-p3`, `p3chain-q25-e`), 17 (`production-ramp-36w`, opponent alive) and 23 (`like-for-like-36w-run2`). It walked on along a line under 1024 on steps 12, 12, 16 and, close to the corner, 24 (`gate1-16w-p0`, `like-for-like-24w-run6`). *Dead end:* looking on every loop; it breaks `like-for-like-24w-run6`. The look applies only to a leg that was clear when it began: the short leg between two points of one corner never is.

The row in the table "Settled rules and the tests that hold them":

| 1j | On every second loop after setting off (1, 3, 5, ...) the worker looks along its line again. If it now comes within 1024 fp of a footprint, it chooses its route anew | Held | `RecordedWalkReplayTest#everyLoopOfEveryRecordedWalk` | `side-8w-p3`, `p3chain-q25-e`, `like-for-like-36w-run2`, `gate1-16w-p0`, `like-for-like-24w-run6` |

**2. A separate test when setting off home.** When the line to the nexus's centre passed a corner of the nexus too close, `chooseHeading` asked whether the line to the nearest point of the nexus was open and then went straight. The rule for letting go asks the same on the same loop, so the result is the same without it.

---

## The ten small rules for going round corners, in the game code until 2026-12-28 (#916)

Moved here from §0 of the physics doc, word for word. One path finder has replaced them (`PathFinder`): 171 of 9804 walks were wrong with them, 68 are with it, and no exact walk was lost. "The game code" and "the emulator" below mean the code of that time; the classes and tests named (`WalkingMesh`, `WalkingMeshTest`) are gone.

#### Corner points and the ten small rules, as the game code has them

*Up to "One path finder" this describes the game code of today. Several points marked "open" here are answered by the path finder, which replaces these rules: 210 or 211 at P2 (rounding down on the axes of the map), first point first, the 395 fp, letting go within 1024 fp, one more point round the corner. See the table there.*

**The corner points lie on the edges of SC2's walking mesh** (in the emulator for the way out and the way home, `WalkingMesh`). SC2 cuts the free ground into triangles between the corners of all footprints. A worker going round a corner steers for a point on the mesh edge that leaves this corner. Measured from all walks that start with such a turn (every point that explains each step to the fp):

| Corner (top base, tiles) | Point, fp from the corner | The mesh edge goes to | Walks used |
|---|---|---|---|
| P0 lower right (126, 165) | (1280, 0), the only one possible | P5 lower left (128, 165) | 119 to P3 |
| P0 upper right (126, 166) | (1280, 0), the only one | P5 upper left (128, 166) | 16 to P3 |
| P2 lower left (130, 161) | (0, -1280), the only one | P1 upper left (130, 160) | 15 to P6 |
| P4 upper left (129, 165) | (-1280, 0), the only one | P5 lower left (128, 165) | 14 to P5 |
| P7 upper left (130, 164) | (-1280, 0), the only one | P4 lower left (129, 164) | 8 to P4, bottom base |
| Nexus right side, upper end (127, 160.5) | (1280, -210), one of 35 possible on each base; y from -204 to -214 fits | P1 upper left (130, 160) | 6 to P0 and P3 |
| Nexus top side, right end (125.5, 162) | (210, 1263) fits, not the only one | P0 lower right? (126, 165) | 1, `nexus-obstacle-routing` |

- The diagonal point (906, 906) is on such an edge too.
- **How the point is rounded (2026-12-26, #916, in `path-finder.py`; the game code still has the way below).** SC2 takes the direction from the left to the right end of the edge, as the worker crosses it, in 4096ths, times 1280, and rounds *down on the map's axes*. The left point is the left corner plus that, the right point the right corner minus that. So the same corner on the same edge gives places 1 fp apart, depending on the side it is passed on and on the base:

  | Corner, edge, real map | Corner on the left | Corner on the right |
  |---|---|---|
  | P2 lower left to the nexus, top base | (-1263, -211) | (-1263, -210), 345 of 345 loops |
  | the same, bottom base | (-1263, 210), 292 of 292 | (-1263, 211) |
  | P5 lower left to the nexus, bottom base | (-820, 983), 211 of 211 | (-819, 984), 232 of 232 |
  | P2 upper left to P4, top base | (-573, 1145) | (-572, 1146), 143 of 143 |
  | P0 lower right to the nexus | (-211, -1280) on the top base, 729 of 729 | (-210, 1280) on the bottom base, 741 of 741 |

  This is one rule for both kinds of edge below, and it explains the points that were open there. After rounding, the point is pushed out until it is 1280 fp from the footprint: *the same push that keeps a worker 1024 fp away* (`ClearancePush`), only farther. The two kinds of edge need no code of their own (2026-12-26: no loop of 8978 walks changes). Only the slanted sides of a nexus do; nothing is recorded there. Lengths compared with 1024 fp are SC2's whole-number lengths.
- **The older way (2026-12-25, `WalkingMesh#pointOnEdge`; the rounding was the best of several ways tried, not proven).** SC2's unit vector of the edge, in 4096ths, times 1280.
  - *The edge leaves between the two sides:* each part is rounded up, away from the corner. If that is still nearer than 1280 fp, the point is moved out by the same search as a worker that ends too near. Recorded: (635.0, 1111.25) as (635, 1112), (572.5, 1145.0) as (573, 1145), (1262.5, 210.3) as (1263, 211), and at 45 degrees (905, 905) as (906, 906).
  - *The edge runs back along an upright or level side:* 1280 across the side, and along it the unit vector's part, cut. P2's upper left corner on the edge to the nexus gives (-1280, -572), not (-1280, -640): only -572 to -566 fits 17 steps of `corner-s2-a` and `like-for-like-24w-run6`, and all 51 recorded runs toward the point fit -572.
  - *Open:* workers that pass P2 from below head for (1263, 210) at its lower left corner, 27 of 27 runs on both bases. Workers from above head for (1263, 211), 170 of 177. The emulator uses 211 for both; that is the one wrong loop of `like-for-like-24w-run6` to P7. P5's lower left corner is as unclear: (820, 984) on the top base, (820, 983) for some runs on the bottom one.
  - *Dead ends:* rounding up the exact value (gives 636 where 635 is recorded), rounding to nearest, cutting, and one point with a fraction of an fp for all runs of an edge.
  - Nothing is recorded for the slanted sides of a nexus. `profiler/walking-mesh.py` still computes the points in the older way, up to 3 fp beside these.
- The nexus is an obstacle on the way out, for a worker that starts beside it. In the emulator since `a3122f3c`, see "The nexus on the way out" below.
- The footprint shapes are in SC2's data (`FootprintData.xml`, `Shape/Offsets`, SC2GameData): patch 2 x 1, nexus the octagon (+-1, +-2.5), (+-2.5, +-1). A free geyser has 16 corners, (±0.5, ±1), (±0.75, ±1.25), (±1.25, ±0.75), (±1, ±0.5): a square of 2 x 2 tiles with a slanted ear on each corner. With a building on it, it is an octagon (+-0.75, +-1.5), (+-1.5, +-0.75). **The data comes in layers, and a later one replaces an earlier one** (`liberty`, `swarm`, `void`, `voidmulti`): the plain square, given here until 2026-12-26, is the one of `liberty.xml`; `void.xml` replaces it. Always read all layers. Patch and nexus are not replaced.
- **Checked with a real mesh** (`profiler/walking-mesh.py`: constrained Delaunay triangles between the footprint corners, whole numbers, nothing fitted). All edges in the table are in it. The mesh can be cut two ways at P4 between P7 and P5, and that is where SC2 differs between the bases.
- The same script tries all mesh points on the walks that differ, on the loops round each difference. When 31 walks were open, 25 of them were explained on every one of these loops. Beside the nexus SC2 steers first for the edge to P1, then for the edge from the same corner to P2, then for the patch. In the other 6 some loops fit no point: `corner-s1-a`, `corner-s2-a`, `pick-p6-s2-bot1` (first walk), `like-for-like-16w-run2` home from P2, `like-for-like-24w-run6` to P1 and to P7. Of these six, four walks are still open: `corner-s1-a`, `corner-s2-a` and the two of `like-for-like-24w-run6`. (`aband-chain-q20b` to P6 was no difference: on its first loop SC2's order named P7, and the step heads for P7. In 6196 of 6199 recorded starts the first order is already the final one; in the other three the first step follows the first order. `RecordedWalks` reads it since 2026-12-25.) Many points were tried, so a match over one or two loops proves little; the long runs do.
- An edge that leaves the corner past the footprint's side gives a point 1280 from that side; one that leaves between the two sides gives a point 1280 from the corner. So the point is 1280 from the footprint.
- *What the references say (read again 2026-12-23).* Blizzard's talk (GDC 2011), as summed up in gamedev.stackexchange 191954: A* and a funnel on a constrained Delaunay triangulation, and a unit stores only the next two steps of its path. The clone `liyihai-official/cis5603` (`sc2_pathing/sim/navmesh.py`) shortens every triangle edge along itself by the radius: right at every patch, but (1263, -210) at the nexus where SC2 has (1280, -210). It also turns 1:1 cliff steps into 45 degree edges; SC2 does too (chunk T). The rule in jdxdev "RTS Pathfinding 3" (corner moved at right angles to the average of its two neighbouring edges) is wrong: (1276, -106) at P0 where only (1280, 0) fits.
- The problem written out for others, with raw positions: `docs/sc2-mesh-question.md`.
- *Open:* the first points of both routes round the nexus in `nexus-obstacle-routing` fit no edge to a known corner. (When SC2 goes on to the next point is known now, see the rule below.)
- This would also explain how a new building can change paths elsewhere: the mesh is cut again. Not shown.

**Rule for walking round a neighbour patch (rung 1e).** Read from the direction of SC2's own steps in 318 recordings (13105 walks):

- A straight line is walkable when it passes every footprint at more than 0.25 tiles (1024 fp), measured square to the line. When a worker chooses its route, the line counts up to the target's *centre*, also inside the target's footprint: 555 of 556 different recorded starts (rung 1i; measured to the edge, 8 are wrong). A line that ends at the target's footprint exactly 1024 from another is blocked (rung 1h). The exact limit (2026-12-24, rung 1j): SC2 takes the direction as a unit vector in 1/4096, multiplies it by the clearance rounding down, shifts the line sideways by that and asks on which side the corner is. That gives a limit near 1023.8 fp on the way to P6 and 1024.5 on the way home, and it fits all 441 different positions round P1, P3 and P4 where a worker kept its point or let go. The exact distance does not fit, nor do 2688 forms of the cross product in 20.12.
- Otherwise the worker steers for the point on a mesh edge that leaves a footprint corner, 0.3125 tiles from the footprint (below).
- **It lets go of the point early when the line to the target's centre is clear** (2026-12-24, one rule for all points). Four workers braking on their way to P6 let go although the line was only 975 to 996 fp from P2's corner. For a few hours that was read as "a corner within the last step does not count"; the 1024 fp rule below explains these four and the nexus walks too, so that rule is gone. On the way home (settled 2026-12-25) it lets go when the line to the centre is clear of the patches and the line to the *nearest point* of the nexus is open, as when setting off: 76 of 76 recorded cases let go, 232 of 232 held on. That made `like-for-like-16w-run2` exact. Setting off has one more way to go straight, a line to the centre that is also clear of the nexus's own corners. Leaving that out for setting off is a dead end: `like-for-like-36w-run3` home from P2 (loop 671) then starts wrong.
- **It drops the point when it is nearer than the worker's last step was long** (2026-12-23). 846 different switches on record, at speeds from 276 to 720 fp per loop, none against it. These are the groups in which the worker's steps show the switch itself. In the other 531 the point was given up earlier for another reason (the line is clear, or a mesh point comes next) or merely lay in line with the real aim. Two of those pass a point nearer than their step while seeming to head for it, both in `production-ramp-36w` with the opponent alive: at loop 3874 the steps rule the point out as the aim, at loop 5321 they also fit aims far beyond it. The closest calls: kept at 0.035 fp more than the step, dropped at 0.96 fp less. The earlier fixed 395 was the speed with which most workers come home round P0. A worker with 513 to 595 drops it at up to 570.
- **Looking again while walking** (2026-12-23, simplified 2026-12-25). A straight line creeps nearer to a corner while the worker walks, because steps are rounded. When it comes too near, the worker chooses its route anew. Three walks need this: `side-8w-p3`, `p3chain-q25-e`, `like-for-like-36w-run2`. The rule used to say "on every second loop only", because some workers seemed to walk on along a line that was too near. With the exact limit of a clear line that is no longer so: looking on every loop gives the same result on all recorded walks. The look applies only to a leg that was clear when it began: the short leg between two points of one corner never is.
- **All corner points come from the mesh** (2026-12-23, `WalkingMesh#pointsOnTheWay`; way home 2026-12-24). Until then they were put exactly beside and above each corner; that is right only where the mesh edge is level or upright. With mesh points alone every walk out that was exact stays exact, and 15 more loops become so. The point beside P2's lower left corner is (-1263,-211), on the edge to the nexus, not (-1280,0). How the points are rounded: see "How the point is rounded" above. *Open:* edges that the mesh could cut two ways are left out, except the diagonal of rung 1i. On the way home the patch the worker leaves is part of the mesh, and "first point first" does not hold: all three walks where it would decide (`side-5w-p3`, `fixunq-p3-q25-a`, `like-for-like-16w-run2` from P2) go to the cheapest point. On the way out all four such walks go to the first one. Why is not known. *Open:* edges that end at a cliff are missing. `corner-s1-a` starts behind the mineral line and goes round P4 along such an edge; it was wrong on 22 loops and is now wrong on 46 (rung 9).
- **The nexus on the way out** (2026-12-23, `WalkingMesh`). A new worker stands 1024 fp from the nexus; its line to P0 or P3 cuts the nexus corner. SC2 goes round it by the points (1280,-210) and (1263,211) from the corner (2.5,1), on the mesh edges to P1 and P2: 1280 fp from the footprint, from its side when the edge runs back along it. The same rule gives the 906 of the diagonal point. 35 other recorded walks whose line cuts the corner are workers sent on in mid-walk; none goes straight past it.
- **Setting off home when the nexus's own corner is in the way** (2026-12-24). When the line to the centre is clear of the patches and of the nexus's own corners, SC2 goes straight, also at 1049 fp from P1. When only a corner of the nexus is too close, the line to the *nearest point* of the nexus decides: if it cuts a mesh edge between a patch's corner and the point 1280 fp along it, the worker goes round that corner, otherwise it goes straight. All 275 different starts of this kind follow it. It decides only three, all home from P3: `fill-unq-q26` and `fill-chain-d` (mirror images) pass P0 at 1210 fp on that line and go round, `pick-p3-s1-bot1` at 1289 goes straight. In the emulator this is no rule of its own any more: the corner point is chosen and let go on the same loop by the rule for letting go. *Thin:* nothing is on record between 1210 and 1289.
- **Letting go of the last corner point on the way out** (2026-12-24). SC2 lets go of it within 1024 fp, also when the line to the target is not clear yet: kept at 1040 and more, let go at 977 and less; between the two nothing is on record. Not when another corner follows (kept down to 574) and not on the way home (kept down to 397): there the length of the last step decides. Then comes the point on the next mesh edge round the same corner, one only, under the same rule, and then the target: `rot-p0-q25`, `p3rot-q25-b`, `like-for-like-36w-run3`, `-run4`. No such second point when its edge ends at the target itself: `like-for-like-24w-run6` to P7 and P1. *Thin:* the second point rests on two different walks and their mirror images. The nexus corner has two more edges (to (130,162) and (129,164)) that SC2 does not use. That a unit stores only two steps of its path (GDC talk) would explain it, but is not shown.
- *Open:* a worker that stands still. The emulator skips a point within 395 fp then. One recorded start shows a skip (`corner-s2-a`, 271 fp from the point as it is computed now, 378 from the older one); the limit is not known. The 395 is a guess: no exact walk needs it.
- *Open:* a third corner beside the way (2026-12-25). The worker of `corner-s2-a` to P4 (loop 46) skips P2's lower left point. Its first step fits the point after that, (531200, 671744), and not P2's upper left point (531200, 662980). Its third step fits only the upper left point. *Tried and taken out:* "between two corner points the way goes by a third point when the leg passes between that corner and its point". It makes loops 3 to 13 right and changes no other walk, but loop 1, which was exact, becomes wrong by 1 fp. On the leg from where the worker stands the rule does not hold at all: `like-for-like-24w-run6` to P1 (loop 784) passes the same point 2.7 fp inside and does not go there.
- *Answered (2026-12-27):* that same walk to P1 seemed to steer for P1's upper left point on steps 17 and 18. It steers for P2's lower left point all the time; the two steps were longer than 720 fp by rounding and were cut back (chunk L below).
- *Dead end:* letting a footprint block a line only when the line comes nearer than the worker already is. It changes no walk; the worker of `corner-s2-a` starts 1024.2 fp from the corner, not inside the clearance.

**How well each rule for going round corners is supported (2026-12-25).** Each rule was switched off alone and all 4739 recorded walks were replayed. The count is the number of exact walks that then go wrong. All recordings come from two bases of one map.

| Rule | Exact walks that need it | Standing |
|---|---|---|
| Drop a point nearer than the last step | 480 (294 out, 186 home) | Solid |
| First the point whose edge is crossed first, on the way out | 39 | Solid on the way out. On the way home the opposite holds (3 walks), so this describes an effect, not SC2's mechanism |
| Diagonal points | 17 | Solid |
| Let go of the last point within 1024 fp, way out only | 9 | Observed; recorded only at 977 and less, 1040 and more. Why only on the way out is not known |
| One more point round the same corner | 4 | Thin |
| Which way the square at P4 is cut | 4 | Thin: a reading of this map, not a rule for others |
| Look along the line again while walking | 3 | Thin |
| Setting off home, straight when the line to the centre is clear | 1 | Thin |
| Push out to 1024 fp | 1 | Solid: 5230 recorded ends |
| Corner points rounded up | 1 or 2 | Not proven. Rounding to nearest breaks 1 walk and mends another, cutting breaks 2 and mends 1; 27 of 27 runs past P2 from below contradict rounding up |
| No second point when its edge ends at the target | 0 | Thin: without it the two open walks of `like-for-like-24w-run6` get worse on 1 and 4 more loops |
| Skip a point within 395 fp from rest | 0 | **A guess, not SC2.** Fitted to one start that is still wrong. Has to go |

Removed on the same day because no recorded walk needs them: looking along the line on every second loop only (now on every loop), and the separate nexus test when setting off home. Their old text is in `docs/benchmarks/sc2-physics-history.md`.

Not switched off in this test: letting go early when the way is open, and the clearance of 1024 fp itself. Both rest on their own counts above (76 and 232 decisions; 441 positions).

What this means: the step, the braking, the stop at the outline and the push out are one rule each, without special cases (recorded for Probes on one map; SCV and Drone are rung 10). The choice of corner points is not like that yet: it is a set of observed effects, with different rules for the way out and the way home. SC2 very likely has one path finder. Finding it is rung 1o (#916); a search over the mesh triangles and a funnel is the first candidate, and it must give these effects without being told. Until then the rules above are frozen.

## From the branches of 2026-11-11 and 2026-11-12 (on main since 2026-12-31, #942)

Word for word from commits 18ff746d8 (#612), 46261dea8 (#642) and 6906f5021 (#639), written for the physics document of that time and never on main until now.

### SC2 dual-run calibration results (TorchesAIE_v4, Base96883)

| Baseline | SC2 minerals | EM minerals | Delta | SC2 vespene | EM vespene | Delta |
|----------|-------------|------------|-------|-------------|------------|-------|
| 12w Protoss (tick 304) | 3460 | 3459 | **−0.03%** | — | — | — |
| 12w Terran (tick 304) | 3415 | match | **~0%** | — | — | — |
| 12w Zerg (tick 304) | 3415 | match | **~0%** | — | — | — |
| 16w saturation (tick 304) | 4260 | 4539 | +6.6% | — | — | — |
| 24w saturation (tick 304) | 3725 | diverged tick 62 | — | — | — | — |
| Gas 3w (tick 304) | 3885 | 4086 | +5.2% | 596 | 644 | +8.1% |
| Gas 6w (tick 304) | 3430 | — | — | 876 | — | — |
| MULE isolation (tick 304) | 3415 | diverged tick 25 | — | — | — | — |

12w Protoss: EM now undershoots by 1 mineral (3459 vs 3460, −0.03%). Previously exact match — the worker stagger (#609) introduced a sub-mineral timing shift.

16w gap at 6.6%: root cause is the EM trains 23 Probes (not 16 — continuous to supply cap). EM and SC2 have different Probe arrival timing even at identical per-worker rates. Investigation needed: per-tick Probe count comparison between EM and SC2 baseline.

24w divergence at tick 62: unit count mismatch (units.PROBE expected=15 actual=17). The EM trains Probes faster than SC2 at high saturation, causing the structural divergence before mineral comparison is meaningful.

MULE divergence at tick 25: unit count mismatch (units.SCV expected=12 actual=14). The EM trains SCVs from the start; the SC2 baseline's MULE isolation playbook uses debug API building placement, which interacts differently with the default SCV training queue.

Gas 3w at 8.1% vespene delta: EM over-produces gas. Gas harvest duration (22 loops) absorbs per-cycle overhead, but 3w-per-geyser scheduling produces more gas than SC2's actual animation timing allows.

*Today:* no evidence. SC2's side was recorded with a live enemy, and the emulator has changed since. Today's numbers are pinned in `DualRunCalibrationTest`.

### Worker settings and how they were wired (#642)

```properties
starcraft.worker.patch-docking-overhead-loops=34.0
starcraft.worker.patch-distance=7.0
```

**CDI scope:** `WorkerPhysicsConfig` and `EconomyConfig` are Java records produced via `@Produces @Singleton`. The `@Singleton` pseudo-scope is required — records are final and cannot be proxied by CDI's normal scopes (`@ApplicationScoped`). Fixed in #642.

*Today:* `WorkerPhysicsConfig` and its producer are gone since 466e8e658 (#683), replaced by `PhysicsConfig`. The docking setting lived on there under another name until 1372e138c (#924); neither exists today. For `EconomyConfig` the sentence still holds: `EconomyConfigProducer`.

### Gas workers in tests that replay games (#639)

**Gas worker estimation constant:** `GAS_PER_WORKER_PER_MIN=34` — used in test harnesses to estimate gas worker count from GT vespeneCollectionRate. Calibrated via sweep across 118 oracle replays (#639): income MAPE floors at 15.2% in the 30-44 range; 34 minimises both income MAPE (15.4%) and rate MAPE (25.1%). Previous value (54) caused systematic worker under-estimation and added ~5% unnecessary rate error.

| Field | MAPE | SC2 | Standing |
|---|---|---|---|
| vespeneCollectionRate | 25.1% | — | At structural floor — GAS_PER_WORKER_PER_MIN recalibrated 54→34 (#639) |

| Test | What it measures | How to run |
|---|---|---|
| VespeneRateDecompositionTest | Vespene rate MAPE decomposition (income vs algorithm) + GAS_PER_WORKER_PER_MIN sweep | `-Pdiagnostic` |

*Today:* the constant is 38.0 in all these tests but `VespeneRateDecompositionTest`, which still sweeps it. See `docs/benchmarks/economy-structural-floor.md`, paragraph 10.
