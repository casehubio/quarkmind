# Handoff — quarkmind

## Last Session

Extracted SC2 walk targets from profiler data at all saturations. Per-patch walk geometry confirmed correct (deposit/dock match SC2 within 0.003-0.016u, identical straight-line paths). The "corrected" 2.829u target was wrong — the original 2.92u was correct all along (profiler extraction gives 2.919u). The mean difference was entirely distribution, not walk physics.

**Fixed:** Removed geometric dead-patch detection algorithm (`computeDeadPatches`). SC2 profiler (mineral-8w-run1.json) confirms 8 workers on 8 patches with 1 per patch — no patch is "dead" at 1.0 w/p. The EM was producing [1,2,1,1,1,1,0,1] instead of [1,1,1,1,1,1,1,1]. Removal also fixed 97 spurious reroutes at 1.5 w/p (now 0, matching SC2). Full suite green (3602 tests, 0 failures).

**TDD tests added:**
- `initialDistribution_8workers_allPatchesGetOneWorker` — asserts [1,1,1,1,1,1,1,1]
- `zeroRerouteRate_12workers_atOnePointFiveWP` — asserts 0 reroutes at 1.5 w/p
- Updated `RedistributionTest` assertions from "p6 is dead" to "all patches used"

**SC2 walk targets re-extracted from profiler:**

| w/p | Old Target | Profiler Extraction | Status |
|-----|-----------|-------------------|--------|
| 1.0 | 2.92 (prev session wrongly said 2.829) | 2.919 | Old target was correct |
| 1.5 | 2.99 | 2.955 | Correct within 1.2% |
| 2.0 | 3.48 | 3.482 | Correct within 0.1% |
| 3.0 | 4.43 | 4.300 | Close, 2.9% off |
| 4.5 | 3.39 | 2.983 | Sparse data (16 trips), unreliable |

## Immediate Next Step

**Fix reroute selection to use walk distance, not straight-line.**

Lines 715 and 741 in `WorkerSimulation.java` use `w.position.distanceTo(p.position)` (straight-line Euclidean) to pick which patch to reroute to. SC2 profiler shows non-straight reroute paths (P/SL up to 4.86 at 2.0 w/p) — workers walk around mineral obstacles. SC2 picks the nearest patch by **walk distance** (pathfinding), not straight-line.

The walk itself (`setTargetWithPath`) already uses the NavMesh pathfinder. Only the **selection** of which patch is "nearest" is wrong.

**Fix:**
1. Add `rerouteDistance(Point2d from, Point2d to)` method to `WorkerSimulation` — returns pathfinder distance when available, falls back to straight-line
2. Replace `w.position.distanceTo(p.position)` at lines 715 and 741 with `rerouteDistance(w.position, miningTarget(p, w.baseIndex))`
3. TDD: test that `rerouteDistance` returns different values from straight-line on TorchesAIE with NavMesh

**IntelliJ MCP disconnected during this session** — the test was drafted but couldn't be inserted. Resume with IntelliJ MCP or use Edit directly.

## Method

Read `docs/sc2-physics-constants.md` before making any changes. The physics MD documents what's been tried and resolved — multiple sessions have re-investigated solved problems.

## References

- `docs/sc2-physics-constants.md` §15b — walk distance profile, reroute mechanism
- `WorkerSimulation.java` lines 704-750 — arrival reroute and secondary reroute code
- `WalkDistanceInstrumentationTest.java` — TDD tests for distribution and reroute rate
- `RedistributionTest.java` — distribution tests (updated: no dead patches)
