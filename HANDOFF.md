# HANDOFF — quarkmind

## Last Session

Session 4 proved all 9 SC2 physics constants to exact fixed-point precision (#883) and discovered the root cause of the 103-loop cycle: **the EM snaps to the target on arrival, but SC2 takes the full deceleration step past the boundary** — the dock is 87 fp inside the Minkowski boundary. The overshoot fix alone gives 102 (worse) because the deceleration profile diverges through fixed-point direction truncation accumulation. The fix is coupled: overshoot + correct per-step direction = correct arrival position.

## Immediate Next Step

Investigate why the EM's per-loop walk deltas diverge from SC2's after step 0. Both engines use identical constants (proven), but direction decomposition in fixed-point doesn't preserve vector magnitude exactly, and the error accumulates differently when the starting/ending positions differ by the 87 fp overshoot. The per-loop deltas test (`perLoopWalkDeltas_sc2AndEm`) has the SC2 reference data. Start by comparing the EM's direction components (dirXFp, dirYFp) against what SC2's deltas imply.

## Session discipline — MANDATORY

1. **TDD everything.** Write test proving SC2 behavior from recording FIRST. Then assert EM matches. No untested hypotheses.
2. **SC2Fixed for all math.** No doubles in movement/position arithmetic. `SC2Fixed.fromString()` for constants (never `fromDouble`).
3. **1 worker, 1 thing.** Each test isolates exactly one SC2 fact with exactly 1 probe. Never run the full suite mid-work.
4. **Never re-derive.** If the physics doc or SC2PhysicsVerificationTest proves it, accept it.

## References

- `docs/sc2-physics-constants.md` — standing rules, hard gates, resolved issues
- `SC2PhysicsVerificationTest.java` — 30 tests (9 constant proofs, overshoot proof, physics proofs)
- `docs/blog/2026-12-19-mdp01-the-probe-that-walked-like-a-zealot.md` — sessions 3+4 narrative
- `docs/calibration-catalogue.md` — what is calibrated, against which data
- `docs/guides/test-catalog.md` — which tests exist, what they measure

## Dead ends — do NOT revisit

1–16. See git history (prior sessions).
17. **Applying overshoot without fixing direction decomposition** — cycle goes to 102 (worse than 103). The overshoot amount depends on the speed at arrival, which depends on cumulative direction truncation across all steps. Must fix both together.
