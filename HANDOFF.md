# HANDOFF — quarkmind

## Last Session

Session 5 conducted a systematic investigation of the per-loop walk delta divergence (#881). **Finding: SC2's internal direction decomposition does NOT use any standard normalization method.** Tested 12 combinations (4 methods × 3 targets) against SC2's exact per-loop positions from profiler data. Best result: 3/25 matches (`B(frac)+Dock-arrv`). The EM's `dirY` is consistently ~-4082 while SC2's deltas imply ~-4044 (38 fp less, ~1% difference in direction magnitude). This gap is uniform across all tested approaches.

### What was eliminated

| Hypothesis | Result | Evidence |
|-----------|--------|----------|
| `rectEdgePoint` using doubles | Already migrated to FP | `miningTargetFp` → `rectEdgePointFp` in production path |
| Div-based vs trig (atan2+sin/cos) normalization | Both produce same results | Diagnostic test: DIV and TRIG columns identical for steps 0-10 |
| Wrong dock target (Minkowski edge vs center vs arrival) | No target matches | 3 targets tested, all produce ~-4082 dirY |
| Starting position offset from deposit snap | Not the cause (contributes 4 fp X difference in target) | Using SC2's actual per-loop positions still doesn't match |
| Fixed direction (compute once, hold for walk) | Doesn't help | `Tf` method tested, same results |
| `frac = step/dist` instead of `dir = dx/dist` | Slightly better for dock arrival target (3/25) but not close | Tested as method B |

### Progress: alpha-max-beta-min distance approximation — 8/25 matches

Built LUT-based atan2 (inverts SC2's exact sin table). Then proved atan2+sin/cos is IMPOSSIBLE for SC2's deltas: `sin²+cos²≈1` constrains direction to unit-circle, but SC2's deltas have sub-unit magnitude (~0.985). SC2 uses an algebraic method.

**Beta sweep discovery:** `dist = max(|dx|,|dy|) + (min(|dx|,|dy|)*17) >> 7` with single-expression move `moveComp = comp * step / dist` gives **8/25** exact matches. All 8 are in the acceleration phase (steps 0-13). Deceleration phase (14-24) diverges with growing Y error (1 fp at step 14, 11 fp at step 24).

**Pattern:**
- Acceleration (steps 0-13): 8/13 exact, remaining 5 off by 1 in X or Y
- Deceleration (steps 14-24): consistently too-negative Y, error grows linearly
- The growing decel error suggests the worker is walking "past" where SC2 stops — the ARRIVAL mechanism is coupled with the direction computation

**Also tested:**
- Recomputing dock target every loop from current position → 1/25 (worse)
- Unified alpha-max-beta-min for movement + decel → 0/25 (breaks speed profile)
- F+Dock (fraction method) matches steps 1-3 exactly (3/25) but can't match step 0

### Core algorithm: F+Dock (algebraic fraction method)

The fraction method (`frac = step*4096/dist; moveComp = comp*frac/4096`) with the dock arrival target matches steps 1-3 EXACTLY (3 consecutive). The double-truncation (div then mul) naturally produces the ~1.4% sub-unit magnitude seen in SC2's data. This is the primary line of investigation — the vector math is solved for the steady-state walk. The remaining divergence at step 0 and steps 4+ is about **movement lifecycle state transitions**, not the fraction computation itself.

The beta=17/128 sweep (8/25 scattered matches) is secondary evidence — it may be overfitting one angle. F+Dock's 3 consecutive matches are a stronger signal for the core algorithm.

### What remains — two investigations

**Investigation 1: Step 0 divergence (walk start transition)**

F+Dock gives step 0 moveY = -77, SC2 gives -78. The fraction `frac=34` is one less than needed. This is likely a **movement lifecycle effect on the first tick** after the order starts:
- **Turn rate / partial-tick turn delay:** SC2 probes have turnRate=999.8°/s. On the exact frame a Harvest order starts, SC2 may apply a partial-tick turn, changing the effective step or direction on tick 0.
- **Order latency:** the transition from DEPOSITING to WALKING_TO_PATCH may consume a sub-loop interval, reducing the effective step on the first movement tick.
- **Initial speed:** the EM sets `currentSpeed = ACCEL_STEP_FP` after deposit. SC2 may set speed differently (e.g., 0, then accel on the same loop — giving a different stepFp on tick 0).

**Method:** Compare SC2's first-step delta (loop 478→479: (3,-39)) with the EM's first step. Check if the EM produces the same delta. If not, the speed/direction at walk start differs. Also check if method D (single expression `dy*step/dist`) matches step 0 while F matches steps 1+ — that would indicate a computation mode switch at walk start.

**Investigation 2: Steps 4+ divergence (approach/arrival transition)**

F+Dock's Y error grows from 1 fp at step 4 to 18+ fp at step 24. This is likely a **deceleration or arrival mechanism** effect:
- **Arrival clamping:** as the worker enters the Minkowski outline, SC2 may clamp the final step to land on the dock point rather than taking the full computed step.
- **Deceleration profile:** SC2's deceleration near the dock may differ from the EM's `discreteStopDistFp` formula — SC2 might start decelerating earlier or use a different braking curve.
- **Separation/repulsion:** SC2 may add a small correction vector near the dock (though the 1-worker case should have no other units to repel from).

**Method:** Compare the SPEED PROFILE between SC2 and EM step-by-step. From SC2's delta magnitudes, derive the effective stepFp at each loop and compare with the EM's speed ramp. If the speed profiles match but deltas diverge, the arrival clamping is the cause. If speeds diverge too, the deceleration formula is wrong.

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
