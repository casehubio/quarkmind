# Handoff — quarkmind

## Last Session

Reverted rectangular deposit model to circular — 8-heading walk RMSE confirmed circular 6.8× more accurate (0.069u vs 0.473u). Rectangular was validated on a single near-axis patch where both models converge; it regressed oblique angles dramatically. Corrected SC2 walk target from 2.92u to 2.829u via per-worker extraction from profiler data (`mineral-8w-run1.json`). The previous target was an earlier estimate, not extracted per-worker. Bottom base patch positions were also wrong (mirror image); corrected from profiler. 1.0 w/p walk distance converged at -0.1% (EM 2.826u vs SC2 2.829u). Closed #846 (NavMesh mineral patch obstacles).

## Immediate Next Step

Re-extract SC2 walk targets at 1.5-4.5 w/p from profiler data at those saturations (`mineral-12w-run1.json`, `mineral-16w-run1.json`, etc. if they exist). The 2-4.5 w/p gaps in the walkDistanceProfile test may be from the same target measurement error that inflated the 1.0 w/p target. Cannot assess redistribution accuracy until targets are correct.

## References

- `docs/sc2-physics-constants.md` §15b — walk distance profile table, deposit model validation
- `quarkmind-sc2/src/test/resources/profiler/mineral-8w-run1.json` — SC2 per-loop profiler data (bottom base)
- `docs/blog/2026-12-11-mdp01-two-wrong-numbers.md` — session diary
