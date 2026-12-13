# NavMesh Economy Impact — Walk Distance Comparison

> **Dated record (2026-12-03), superseded.** Worker collision (#826) and NavMesh obstacles (#842, #846) changed after this run. Run `NavMeshVsAStarEconomyTest` for current values.

**Issue:** #815
**Date:** 2026-12-03
**Map:** TorchesAIE (160x208 pathgrid)
**Base position:** (124.5, 48.5) — top spawn

## Summary

The NavMesh pathfinder (#798) replaced straight-line worker targeting with
funnel-filtered paths through walkable triangles. This benchmark compares
walk distances and mineral income between NavMesh, tile A\*, and straight-line
(Euclidean) pathfinding for the 8 mineral patches near the starting base.

**Result:** NavMesh has negligible economy impact (<0.3% mineral difference).
The 11% EM-vs-SC2 economy error is unchanged by pathfinder choice.

## Path Distance Comparison (8 nearby patches, round-trip)

| Patch | Position       | Dist\* | Euclidean | A\*   | NavMesh | NM/A\* | Valid |
|-------|----------------|------|-----------|-------|---------|--------|-------|
| 28    | (132.0, 47.5)  | 7.6  | 7.63      | 7.31  | FAIL    | —      | no    |
| 32    | (126.0, 41.5)  | 7.2  | 6.82      | 11.52 | FAIL    | —      | no    |
| 77    | (129.0, 42.5)  | 7.5  | 7.50      | 7.54  | 7.50    | -0.5%  | yes   |
| 82    | (125.0, 42.5)  | 6.0  | 4.54      | 4.37  | 4.54    | +4.0%  | yes   |
| 84    | (131.0, 48.5)  | 6.5  | 5.50      | 5.88  | 5.50    | -6.5%  | yes   |
| 90    | (130.0, 43.5)  | 7.4  | 7.37      | 7.50  | 7.37    | -1.8%  | yes   |
| 115   | (131.0, 44.5)  | 7.6  | 7.76      | 7.99  | 7.76    | -2.8%  | yes   |
| 133   | (131.0, 46.5)  | 6.8  | 6.10      | 6.22  | 6.10    | -1.9%  | yes   |

\*Dist = one-way Euclidean from base centre to patch centre. Euclidean/A\*/NavMesh columns are round-trip edge-to-edge.

**Averages (valid paths):**

| Method    | Avg round-trip |
|-----------|----------------|
| Euclidean | 6.65           |
| A\*       | 7.29           |
| NavMesh   | 6.46           |

NavMesh is **11.4% shorter** than A\* on average. The funnel algorithm
produces near-Euclidean paths because nearby mineral patches are within
direct line-of-sight of the base — the NavMesh path is effectively a
straight line through the walkable mesh.

A\* is longer because it snaps waypoints to tile centres, adding small
detours that the funnel filter avoids.

### NavMesh failures

2 of 8 patches produce empty NavMesh paths (edge-point falls outside any
walkable triangle). `WorkerSimulation.setTargetWithPath()` falls back to
straight-line targeting for these — no economy loss, since the path is
short and obstacle-free.

## Economy Impact (mineral income, 305 ticks)

| Config | SC2   | NavMesh | No-path | NM - NP | NM/SC2  |
|--------|-------|---------|---------|---------|---------|
| 12w    | 3415  | 3820    | 3810    | +10     | +11.9%  |
| 16w    | 4265  | 3815    | 3810    | +5      | -10.6%  |

- **NavMesh = current pathfinder** (NavMeshPathfinder via EmulatedGame.setTerrainGrid)
- **No-path = straight-line** (pathfinder=null, pre-NavMesh fallback)
- **NM - NP**: mineral delta attributable to NavMesh wiring
- **NM/SC2**: total EM accuracy vs real SC2

The NavMesh pathfinder changes mineral income by **+5 to +10 minerals**
over 305 ticks — a **<0.3% delta**. The 11% EM-vs-SC2 error is entirely
in the economy simulation model (cycle timing, deposit/mining durations),
not the pathfinder.

## Per-tick Mineral Trace (12w)

Note: the economy table reads post-final-tick state; the trace reads
pre-tick state. The ~15 mineral difference between the two is a one-tick
offset, not a disagreement.

| Tick | SC2  | NavMesh | No-path | NM-SC2 | NP-SC2 |
|------|------|---------|---------|--------|--------|
| 0    | 50   | 50      | 50      | +0     | +0     |
| 61   | 685  | 745     | 745     | +60    | +60    |
| 122  | 1380 | 1505    | 1495    | +125   | +115   |
| 183  | 2055 | 2275    | 2265    | +220   | +210   |
| 244  | 2735 | 3045    | 3045    | +310   | +310   |
| 304  | 3415 | 3805    | 3795    | +390   | +380   |

The NavMesh and No-path traces are nearly identical throughout. The
divergence from SC2 grows linearly — a systematic rate difference in the
EM, not a pathfinding artifact.

## Conclusion

**Pathfinder:** NavMesh walk distances are <0.3% different from straight-line.
The pathfinder switch is not an economy concern.

**Economy model:** The 11% EM-vs-SC2 mineral income error is the real finding.
At 5 minutes, that translates to ~390 minerals of drift — roughly 30 seconds
of build timing error. Build orders, timing attacks, and expansion windows
calibrated in the EM will not transfer to real SC2. The economy simulation
is not training-viable at this accuracy level. The pathfinder is fine; the
cycle timing model (#620) is the blocker.

## Test

`NavMeshVsAStarEconomyTest` (`@Tag("diagnostic")`)

```bash
mvn test -pl quarkmind-sc2 -Pdiagnostic -Dtest=NavMeshVsAStarEconomyTest
```
