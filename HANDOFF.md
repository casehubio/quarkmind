# HANDOFF — quarkmind

## Last Session

Session 6 implemented F+Dock direction decomposition and arrival overshoot. **Cycle improved from 103 to 104.** Walk-to-base now matches SC2 at 26 loops. Walk-to-patch still 1 short (24 vs 25).

### What was implemented

| Change | Effect |
|--------|--------|
| **F+Dock direction** in `moveOneLoop` and `moveLoops` — `frac=step/dist`, `move=comp*frac` replaces `dir=comp/dist`, `move=step*dir` | Matches SC2 steps 1-3 exactly from SC2 positions (3/25 in diagnostic). Double-truncation naturally produces the ~1.4% sub-unit magnitude. |
| **Arrival overshoot** — when `stepFp >= distFp` on final target, take full fractional step past target. Zero speed. Arrival deferred to next loop via speed-zero check. | Walk-to-base: 25→26 loops (matches SC2). Walk-to-patch unchanged at 24. |
| **Near-arrival snap removed** — no early snap when `distFp-stepFp <= arrThresh`. `distFp <= 0` guard added. | Was a compensation mechanism intercepting natural overshoot. |
| **Return-walk speed fix** — unconditional `ACCEL_STEP_FP` replaces `min(preArrivalSpeed, ACCEL_STEP_FP)` | Overshoot zeroes speed; the min gave 0 for the return walk start. |

### Investigation 1 — Step 0 divergence: CONFIRMED

D (div method) matches step 0 but not steps 1-3. F (fraction method) matches steps 1-3 but not step 0. From the diagnostic test:

| Step | SC2 | D | F | E5r8 |
|------|-----|---|---|------|
| 0 | (6,-78) | (6,-78)✓ | (6,-77) | (6,-78)✓ |
| 1 | (9,-117) | (9,-118) | (9,-117)✓ | (9,-117)✓ |
| 2 | (12,-156) | (12,-158) | (12,-156)✓ | (12,-157) |
| 3 | (15,-195) | (15,-197) | (15,-195)✓ | (15,-195)✓ |

The difference at step 0: D's `mul(79, -4083) = -78.75 → -78`, F's `mul(-9351, 34) = -77.62 → -77`. The intermediate value `frac=34` is 1 too low to match SC2. Possibly a first-step timing or speed difference in SC2 that shifts the fraction by 1 on the first tick.

### Investigation 2 — Steps 4+ divergence: Speed profiles match, direction truncation grows

**Key finding: speed profiles are identical between EM and SC2.** Both accelerate through step 14 and decelerate from step 15. The deceleration timing matches perfectly. The growing error is NOT from speed divergence.

The error grows because the step/dist ratio increases as the worker approaches the target:

| Step | step/dist | SC2 mag | EM step | Ratio |
|------|-----------|---------|---------|-------|
| 0 | 0.8% | 78 | 79 | 99.0% |
| 10 | 7.0% | 471 | 477 | 98.9% |
| 20 | 26.0% | 387 | 397 | 97.6% |
| 24 | 107.7% | 224 | 238 | 94.4% |

At step 24, the step EXCEEDS the remaining distance (107.7%). This is the overshoot. The direction truncation error grows proportionally with step/dist, from 1% to 5.6%.

**No single-distance formula can produce SC2's deltas at steps 4+.** For step 4, SC2's (18, -235) requires the intermediate value to satisfy incompatible X and Y constraints simultaneously — no integer frac or distance value satisfies both. This means SC2 either uses a different algorithm at high step/dist, or has intermediate precision we can't replicate with 20.12 fixed-point.

### Walk-to-patch gap — root cause

Walk-to-patch = 24 loops (need 25). The EM's target is the Minkowski boundary at 177664 fp. SC2's dock is at 177577 fp — **87 fp past the boundary** toward the patch center. The EM walks 87 fp less distance.

F+Dock's slightly more efficient direction decomposition brings the worker to the boundary 1 step sooner than D, negating the overshoot's +1 step. The two effects cancel: F+Dock −1 + overshoot +1 = 0 change.

**Removing the snap** (letting the worker stay at the overshoot position) was tried: the return walk shortens by the overshoot distance, losing the walk-to-base's +1. Net result: back to 103.

**Next investigation needed:** The dock position (87 fp past boundary) must emerge from the physics. Either:
1. The EM's target needs to be the dock (not boundary), computed by running the first cycle and storing the overshoot position
2. Or there's a different arrival mechanism — SC2 may target the dock from the previous cycle, not the boundary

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
