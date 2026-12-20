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

### What remains

The 38 fp dirY gap is consistent and unexplained. SC2's movement algorithm likely uses a different internal representation or computation not covered by standard approaches. Next steps:

1. **Search for SC2 engine movement documentation** — SC2 modding community, s2client-proto, Galaxy VM internals, Brood War movement system (predecessor). The ~1% direction reduction might come from a lookup table, angular quantization scheme, or non-Euclidean distance approximation that reduces the effective direction magnitude.

2. **Record more walks at different angles** — the current data is from a nearly-vertical walk (~85.3° from horizontal). Testing different approach angles would reveal whether the ~1% reduction is constant (suggesting a systematic bias like a distance approximation) or angle-dependent (suggesting angular quantization).

3. **Fix deposit arrival overshoot first** — the deposit snap causes a (12, 45) fp starting position offset. Even though fixing this alone doesn't match the deltas, it's a prerequisite for the coupled overshoot+direction fix. The EM starts 45 fp below SC2's walk start, which shifts the dock target by 4 fp in X.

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
