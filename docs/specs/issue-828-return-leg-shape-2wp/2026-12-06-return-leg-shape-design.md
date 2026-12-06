# Return-leg Shape Function — Design Spec

## Problem

The return-leg steering in `applyApproachSteering()` (line 921) computes effective force as `K_return × empiricalShape(w/p)`. The `empiricalShape` function was calibrated from approach-leg SC2 walk extension data and peaks at 3.0 w/p. SC2's return-leg walk extension is monotonically increasing — a fundamentally different shape. At 2.0 w/p, `empiricalShape(2.0) = 0.56` produces kEff = 0.011, yielding +0.05u walk extension vs SC2's +0.20u.

## SC2 Data

Return-leg walk extension from SC2 per-loop profiler (#772):

| w/p | SC2 return extension | empiricalShape value | Gap |
|-----|---------------------|---------------------|-----|
| 1.0 | 0 (baseline) | 0 | — |
| 1.5 | +0.05u | 0.06 | small |
| 2.0 | +0.20u | 0.56 | EM undershoots — shape ramps too slowly |
| 3.0 | +0.19u | 1.51 | K_return compensates — within ±0.03u |
| 4.5 | +0.37u | 1.51 (capped) | K_return compensates — within ±0.03u |

## Solution

### 1. Add `returnShape(w/p)` function

New static method in `WorkerSimulation`, parallel to `empiricalShape`. Piecewise linear interpolation over the SC2 return-leg data points:

```java
static double returnShape(double workersPerPatch) {
    if (workersPerPatch <= 1.0) return 0;
    if (workersPerPatch <= 1.5) return 0.05 * (workersPerPatch - 1.0) / 0.5;
    if (workersPerPatch <= 2.0) return 0.05 + (0.20 - 0.05) * (workersPerPatch - 1.5) / 0.5;
    if (workersPerPatch <= 3.0) return 0.20 + (0.19 - 0.20) * (workersPerPatch - 2.0) / 1.0;
    if (workersPerPatch <= 4.5) return 0.19 + (0.37 - 0.19) * (workersPerPatch - 3.0) / 1.5;
    return 0.37;
}
```

Note: The 3.0→2.0 w/p dip (0.20 → 0.19) is real SC2 data — the return extension flattens briefly before continuing to rise at 4.5 w/p. The piecewise linear interpolation preserves this.

### 2. Replace `empiricalShape` call in return steering

Line 921: change `returnK * empiricalShape(wpatch)` to `returnK * returnShape(wpatch)`.

### 3. Recalibrate K_return

The current K_return = 0.02 was calibrated with `empiricalShape`. With `returnShape`, the shape values are much smaller (max 0.37 vs 1.51), so K_return will need to increase proportionally.

Calibration approach: use the existing walk distance diagnostic test to sweep K_return values, targeting SC2 return-leg walk extensions at all 5 saturation levels simultaneously.

### 4. Update physics doc

Add `returnShape` data points and calibration results to `docs/sc2-physics-constants.md` §3.

## Testing

- Unit test: `returnShape` interpolation values at all 5 data points and between them
- Walk distance diagnostic: verify return-leg walk extension at 1.0, 1.5, 2.0, 3.0, 4.5 w/p after recalibration
- Regression: approach-leg walk distance unchanged (different function, different code path)

## References

- SC2 per-loop profiler data (#772) — return-leg walk extension measurements
- `WorkerSimulation.java:208` — existing `empiricalShape` function
- `WorkerSimulation.java:921` — return steering kEff computation
- `PhysicsConfig.java:133-134` — K_return default (0.02)
- `docs/sc2-physics-constants.md` §3 — walk distance tables
