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

### Breakthrough: F+Dock matches steps 1-3

The fraction method (`frac = step/dist; moveComp = dComp * frac`) toward SC2's actual dock arrival position (511701, 177577) matches steps 1-3 EXACTLY:
- Step 1: frac=52, moveY = -9273*52/4096 = -117 ✓
- Step 2: frac=70, moveY = -9156*70/4096 = -156 ✓
- Step 3: frac=89, moveY = -9034*89/4096 = -195 ✓

Step 0 gives -77 (SC2: -78) because frac=34 is one less than needed. Steps 4+ drift as the fraction truncation pattern shifts.

**Hypothesis: SC2 caches the previous cycle's dock position.** The worker's first cycle docked at (511701, 177577). On the second cycle, SC2 reuses this as the walk target. This would explain why the dock arrival position (which is the Minkowski boundary + overshoot) works as the target — it IS the target SC2 uses, cached from the previous arrival.

**Testable predictions:**
1. The FIRST cycle's walk (from rally to patch) should use a DIFFERENT target (computed Minkowski edge, not cached), producing different deltas
2. At different saturation levels, dock positions shift (different worker approach angles give different overshoots), and each walk should target the PREVIOUS cycle's specific dock position

### What remains

1. **Test the cached-dock hypothesis** — Compare first-cycle vs second-cycle walk deltas from the profiler. If the first cycle uses a different direction, the caching hypothesis is confirmed.

2. **Fix the step 0 mismatch** — The fraction method gives step 0 = -77 instead of -78. This might be from a combined computation (like `move = dx * step / dist` as a single long division instead of two separate FP operations).

3. **Fix deposit arrival overshoot** — The deposit snap causes a (12, 45) fp starting position offset. Required regardless of direction fix.

4. **Record more walks at different angles** — Validate that the fraction+cached-dock approach works across different patch/base geometries.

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
