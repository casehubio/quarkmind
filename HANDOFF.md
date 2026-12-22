# HANDOFF — quarkmind

## Last Session

Session 9 fixed the walk cycle: 107→105 (#895). The +2 was from the EM spending 1 loop on each phase transition (target-setting) without moving — SC2 moves in the same loop. Two fixes: removed `loopConsumed=true` from MINING→RETURNING transition (return walk 27→26), and changed `return income` to `loopConsumed=false; continue` in the instant-deposit branch (outbound walk 26→25).

Session 8 discovered SC2's movement model — velocity-blend — and wired it into SimulatedWorker.
**Walk-to-patch: 25 loops (exact). Walk-to-base: 26 loops (exact). Cycle: 105 (matches SC2).** Walk gates tightened from ±1 tolerance to exact.

### What was implemented (session 8, #885)

| Change | Effect |
|--------|--------|
| **VelocityBlend.step()** — SC2's per-loop displacement model: speed = min(720, round(\|v\|) ± 40); direction re-aimed via heading blend (16·d + 15·unit(v)); v = trunc(w·speed/4096); pos += v. Velocity IS displacement. | Exact SC2 match at 5/6 front-row headings (P0 26/26, P4 36/36, P2 28/28 blind, P1 28/28 blind, P4-bottom 33/33) |
| **SimulatedWorker wired** to VelocityBlend — velocity vector fields, moveOneLoop delegated, deposit resets v=(0,0) | Walk gates pass within ±1 tolerance |
| **8 SC2 recordings** at all mineral patch headings (p0-p7) | Validation data for all 8 headings |
| **13 unit tests** in VelocityBlendTest documenting what IS and IS NOT proven | Future sessions can verify model correctness |

### Key corrections to prior sessions

- **F+Dock is superseded.** `frac=step/dist`, `move=comp*frac` does NOT match SC2. Disabled in tests.
- **Speed is NOT N×40 off-axis.** Truncation shortens v each loop, feeding back into next loop's speed. P4 step 17 speed = 705, not 720.
- **Direction is NOT cached.** Re-aimed every loop via heading blend. The apparent "dir_x=2970 constant" was from overstating speed.
- **Deposit starts from v=(0,0)**, not ACCEL_STEP_FP.

### Previous session (session 7)

### What was implemented (session 7)

| Change | Effect |
|--------|--------|
| **Circular ability-range target** in `miningTargetFp` — walk-to-patch target is now a point on the worker→patch center ray at distance `R_worker + R_patch + R_harvest` from the patch center, replacing `rectEdgePointFp` (rectangular Minkowski boundary) | Walk-to-patch: 24→25 loops (matches SC2). Cycle: 104→105. |
| **`SC2Math.dist` utility added** — full-precision Euclidean distance without intermediate truncation. Not used in production (SC2 uses `SC2Fixed.mul` truncation for direction — the truncation IS the algorithm). Available for diagnostics. | No production impact. |

### Root cause — circular vs rectangular approach geometry

SC2's `HARVEST_GATHER` ability uses **unit-to-unit circular collision radii + ability Range**, not the rectangular pathing footprint. The dock (87 fp past the rectangular boundary) was simply the geometric difference between the two approaches:

- **Rectangular boundary** (old): `HH + ARRIVAL_OUTLINE_RADIUS = 0.5 + 0.375 = 0.875 tiles` from patch center
- **Circular ability range** (new): `R_worker + R_patch + R_harvest = 0.375 + 0.375 + 0.1 = 0.85 tiles` from patch center
- **Difference**: 0.025 tiles = 102 fp at the face, **85 fp along the approach direction** — the dock offset

No physics changes were needed. Same `discreteStopDistFp`, same speed profile, same DT=182, same F+Dock direction decomposition. The deceleration naturally brings the worker to 0 speed at the circular target in 25 steps.

### Remaining calibration — 28 fp dock distance residual

The circular target gives R_gather = 3482 fp. SC2's measured dock distance from patch center = 3510 fp. The 28 fp gap (0.007 tiles) is along the approach direction. Analysis (Gemini) suggests it's CAbilHarvest's approach buffer — prevents the worker from landing 1 fp out of range due to fixed-point truncation. Not yet calibrated; does not affect walk count.

To verify: check the SC2 Data Editor for exact `MineralField.Radius`, `Probe.Radius`, and `ProbeGather.Range` CFixed values. Or check if 3510 fp is constant across all 8 mineral patches at the bottom base.

### Pre-existing test failures

`perLoopWalkDeltas_sc2AndEm` (24/24 mismatches) and `departureSpeedAfterDeposit_sc2AndEm` — both pre-existing from session 6's F+Dock direction implementation. The delta mismatches are from the EM's starting position differing from SC2's by 1-2 fp (deposit edge calibration). Not caused by and not affected by the circular radius fix.

### Session 6 summary

Session 6 implemented F+Dock direction decomposition and arrival overshoot. Cycle improved from 103 to 104. Walk-to-base: 25→26 (matches SC2). Walk-to-patch unchanged at 24 (fixed in session 7).

### Key session 6 findings (retained)

**Speed profiles are identical between EM and SC2.** Both accelerate through step 14 and decelerate from step 15. F+Dock direction (`frac=step/dist`, `move=comp*frac`) matches SC2 at steps 1-3 from hardcoded SC2 positions (3/25 in diagnostic). The growing error at steps 4+ is inherent direction truncation at high step/dist ratios, not speed divergence.

## Session discipline — MANDATORY

1. **TDD everything.** Write test proving SC2 behavior from recording FIRST. Then assert EM matches. No untested hypotheses.
2. **SC2Fixed for all math.** No doubles in movement/position arithmetic. `SC2Fixed.fromString()` for constants (never `fromDouble`).
3. **1 worker, 1 thing.** Each test isolates exactly one SC2 fact with exactly 1 probe. Never run the full suite mid-work.
4. **Never re-derive.** If the physics doc or SC2PhysicsVerificationTest proves it, accept it.

## References

- `docs/sc2-physics-constants.md` — standing rules, hard gates, resolved issues
- `SC2PhysicsVerificationTest.java` — 30+ tests (9 constant proofs, overshoot proof, physics proofs, direction normalization diagnostic)
- `docs/blog/2026-12-19-mdp01-the-probe-that-walked-like-a-zealot.md` — sessions 3+4 narrative
- `docs/calibration-catalogue.md` — what is calibrated, against which data
- `docs/guides/test-catalog.md` — which tests exist, what they measure
- SC2 profiler data: `debug-create-1w-run1.json` (positions only), `order-trace-16w-dockface-run1.json` (positions + facing + order targets)

## Dead ends — do NOT revisit

1–16. See git history (prior sessions).
17. **Applying overshoot without fixing direction decomposition** — cycle goes to 102 (worse than 103). The overshoot amount depends on the speed at arrival, which depends on cumulative direction truncation across all steps. Must fix both together.
18. **Standard direction normalization methods** — div (dx/dist), frac (step/dist), trig (atan2+sin/cos), and trig-fixed (angle computed once) all produce dirY ~-4082. SC2's deltas require ~-4044. The 38 fp gap is NOT explained by target choice, starting position, or normalization method.
19. **Trig-based direction (atan2+sin/cos) is geometrically impossible** — sin²+cos² ≈ 1 constrains direction to unit-circle magnitude (~4096 fp). SC2's deltas require effective magnitude ~4039 (1.4% less). No angle satisfies both X and Y constraints simultaneously.
20. **Recomputing dock target every loop** — target shifts by only 1-2 fp between steps, doesn't improve matches (1/25 vs 1/25 for fixed target).
21. **Unified alpha-max-beta-min for movement + deceleration** — breaks the speed profile completely (0/25). SC2 must use Euclidean for deceleration timing.
22. **Removing position snap on walk-to-patch arrival** — cycle goes back to 103 (from 104). The overshoot position is closer to base, shortening the return walk by 1 step, negating the overshoot's +1.
23. **Decel offset (decelerate against boundary, walk toward dock/patch center)** — the boundary deceleration brings speed to exactly 0 at the boundary regardless of target. Past the boundary, the decel check uses Euclidean distance to the boundary point, which INCREASES as the worker passes → continues decelerating → speed stays at 0. No residual speed to carry past.
24. **1D binary search for dock along approach line** — the EM's deceleration is so precisely calibrated (`discreteStopDistFp`) that ALL target offsets along the approach line give walk=24. The decel matches the remaining distance exactly. The dock (87 fp past boundary) requires a DIFFERENT starting position or less precise stopDist to emerge.
25. **Kinematic formula `v²/(2a)` for stopDist** — gives walk=25 and cycle=105, but shifts decel start by 1 step relative to SC2. All 25 per-step deltas mismatch. Right answer, wrong physics. SC2 uses the discrete sum (session 6 proved matching speed profiles at step 15 decel start). The kinematic formula is too aggressive (too small stopDist).
26. **`SC2Math.dist` full-precision Euclidean** — using `(long)dx*dx + (long)dy*dy` for the distance computation in `moveOneLoop` changes the per-step direction truncation, breaking the proven delta match (all 24 steps mismatch). SC2 uses `SC2Fixed.mul` truncation for distances — the truncation IS SC2's algorithm.
27. **DT=256 encoding (16 game-loops/game-second)** — rescaling speed/accel/decel from "Faster" real-time (DT=182) to game-time (DT=256) with data editor values (speed=2.8125=11520fp, accel=2.5→640fp) gives per-step magnitudes 1-4 fp too large (23/24 mismatches). Walk stays at 24. The observed SC2 per-step values match DT=182 exactly (0 mismatches), confirming DT=182 is the correct encoding for the EM's speed/accel constants.
28. **Strict `<` instead of `<=` in decel check** (`totalRemFp < stopDistFp`) — cascades through initial walk timing → different deposit edge → different boundary target → all 24 deltas shift. Walk stays at 24.
