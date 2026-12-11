# Handoff — quarkmind

## Last Session

Reverted rectangular deposit model to circular — 8-heading walk RMSE confirmed circular 6.8× more accurate (0.069u vs 0.473u). Corrected SC2 walk target from 2.92u to 2.829u via per-worker extraction from profiler data. Bottom base patch positions were wrong (mirror image); corrected from profiler. 1.0 w/p walk distance converged at -0.1% (EM 2.826u vs SC2 2.829u). Closed #846.

## Immediate Next Step

Re-extract SC2 walk targets at 1.5-4.5 w/p from profiler data. The gaps at higher saturations may be from the same target error that inflated the 1.0 w/p target from 2.829u to 2.92u.

## Method — read this before doing anything

The last session wasted time on three wrong hypotheses before finding the actual problems. What worked was: **trace the exact data, pixel by pixel, before proposing any change.**

Rules for this next session:

1. **Extract SC2 numbers from profiler data first.** Load `mineral-12w-run1.json` (or whatever files exist for 12/16/24/36 workers). For each worker, extract per-loop positions during walk-to-patch segments. Sum Euclidean distances between consecutive positions. Report SC2 per-worker walk distances. That is the SC2 target — not a number from the physics doc, not an estimate, not a value from an earlier session.

2. **Run the EM on the SAME patch positions.** The profiler data contains actual patch positions (look at `patchPositions` in the JSON). Use the 8 nearest to the base. Do not use hardcoded positions from test code — the test code had wrong positions for the bottom base.

3. **Compare per-worker, not just means.** A mean can hide errors. If worker A is +20% and worker B is -20%, the mean looks fine but both are wrong. Report the per-worker SC2 vs EM walk distance.

4. **Do not change any code until the numbers are in front of you.** No hypotheses about what might be wrong. No "the redistribution algorithm needs recalibration." Get the measurements, then decide.

5. **One change at a time.** If a code change is needed, make one change, re-measure, commit. Not two changes, not "while we're at it."

The 1.0 w/p convergence (-0.1%) came from fixing two measurement errors, not from changing physics code. The higher-saturation gaps may have the same root cause.

## References

- `docs/sc2-physics-constants.md` §15b — walk distance profile table, deposit model validation
- `quarkmind-sc2/src/test/resources/profiler/` — SC2 per-loop profiler data files
- `quarkmind-sc2/src/test/java/.../WalkDistanceInstrumentationTest.java` — `walkDistance_bottomBase_8workers` is the validated test (correct positions, circular deposit, -0.1%)
- `docs/blog/2026-12-11-mdp01-two-wrong-numbers.md` — session diary
