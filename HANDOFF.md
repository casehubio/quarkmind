# Handoff — quarkmind

## Branch state

On `main`. All work landed and pushed. No active branch.

## What was built this session

1. **#828 — Return-leg shape function.** Added `returnShape(w/p)` — piecewise linear from SC2 return-leg profiler data (#772). Monotonically increasing (unlike peaked `empiricalShape`). K_return recalibrated 0.02→0.10 via 7-value sweep. Effective force at 2.0 w/p doubled (kEff 0.011→0.020).

2. **#829 — Approach K revalidation.** K_base revalidated 0.1→0.5 after MINERAL_PATCH_RADIUS 1.0→1.5 (#825). Full-saturation sweep confirms K=0.5 as best fit: combined error 3.7% (was 4.2%), 2.0 w/p error 0.9% (was 4.7%).

## Filed

- **#830** — Return-leg 2.0 w/p residual gap. EM extension +0.08u vs SC2 +0.20u. Shape function is correct but the repulsive steering model can't produce enough extension at moderate saturation — may need path-occupancy repulsion or SC2 per-loop position recording at 2.0 w/p.

## Queue (calibration-first order)

1. **#826** — Reroute cascade at 4.5 w/p (+75%, M/High) — biggest remaining mineral gap
2. **#830** — Return-leg 2.0 w/p residual (S/Med) — steering physics limitation
3. **#782** — Record gas walk at multiple distances (M/Med) — gas calibration

## Calibration state

| Domain | Saturation | Error | Status |
|--------|-----------|-------|--------|
| Mineral approach | 1.0-3.0 w/p | ±6% | Converged |
| Mineral approach | 4.5 w/p | +75% | #826 reroute cascade |
| Mineral return | 2.0 w/p | -6.4% | #830 steering limitation |
| Mineral return | 3.0-4.5 w/p | ±5% | Converged |
| Gas | 3w | +22.5% | #782 distance recording needed |

## Notes

- 3 pre-existing test failures (army pathfinding: #822/#823/#824)
- Diagnostic sweep tests added: `returnLegKSweep`, `approachKSweep_allSaturations`
- The work pipeline's base tracking got confused by a manual rebase — use the pipeline's native stacking in future
