# Handoff — quarkmind

## Last Session

Three fixes, all with TDD, full suite green (3603 tests, 0 failures):

1. **Removed geometric dead-patch detection** — SC2 profiler confirms 8w distribution [1,1,1,1,1,1,1,1]. EM was incorrectly killing p6 → [1,2,1,1,1,1,0,1]. Also eliminated 97 spurious reroutes at 1.5 w/p.

2. **Fixed weighted assignment scoring** — changed from deposit-to-dock distance to worker-to-dock distance. SC2 assigns from rally point, not deposit point. 12w distribution now matches SC2: [1,1,2,1,2,2,1,2] (doubles the 4 patches nearest to rally).

3. **Fixed reroute selection** — changed from straight-line `distanceTo(p.position)` to `rerouteDistance()` using NavMesh pathfinder. SC2 picks nearest patch by walk distance, not straight-line.

**SC2 walk targets re-extracted from profiler** — old targets were approximately correct:

| w/p | Old Target | Profiler | 
|-----|-----------|---------|
| 1.0 | 2.92 | 2.919 |
| 1.5 | 2.99 | 2.955 |
| 2.0 | 3.48 | 3.482 |
| 3.0 | 4.43 | 4.300 |

## Immediate Next Step

**Investigate heading-dependent deposit distance.**

SC2 deposit distance varies from 2.845 to 3.034 with heading. The EM uses a fixed circular 2.874. 6 of 8 headings fit within ±0.053u. Two outliers at ~17° and ~73° show +0.13-0.16u — these are headings nearly perpendicular to a Nexus face.

Data (from 8w bottom base profiler, all return legs confirmed straight P/SL=1.0):

| Heading | Patch | SC2 Dep Dist | Circ (2.874) | Delta |
|---------|-------|-------------|-------------|-------|
| -85° | p0 | 2.874 | 2.874 | +0.000 |
| -53° | p5 | 2.877 | 2.874 | +0.003 |
| -42° | p4 | 2.845 | 2.874 | -0.029 |
| 0° | p1 | 2.861 | 2.874 | -0.013 |
| -8° | p6 | 2.906 | 2.874 | +0.032 |
| -32° | p7 | 2.927 | 2.874 | +0.053 |
| -17° | p2 | 3.001 | 2.874 | +0.127 |
| -74° | p3 | 3.034 | 2.874 | +0.160 |

**Models tested and rejected:**
- Rounded rectangle (Minkowski sum rect+circle): RMSE 0.47 — overshoots at diagonal
- Rectangular exit + offset: RMSE 0.37-0.41 — same problem
- Face-scaled circle (R/max(cos,sin)): RMSE 0.47

The user's insight: "SC2 does simple things once you figure it out." The two outlier headings (~17° and ~73°) are where the approach is nearly perpendicular to a Nexus face. Something in SC2's arrival/stopping mechanics creates this. Return legs are straight (no NavMesh deflection).

## Path Verification Status

| w/p | Paths Verified | Status |
|-----|---------------|--------|
| 1.0 | Deposit/dock match within 0.003-0.016u, identical straight lines | ✓ except deposit heading variation |
| 1.5 | 0 reroutes, all straight, distribution matches SC2 | ✓ same deposit caveat |
| 2.0+ | Not traced yet — reroute paths need per-loop comparison | Pending |

## References

- `docs/sc2-physics-constants.md` §15b — walk distance, deposit model
- `/tmp/deposit_heading.py` — deposit distance vs heading extraction script
- `quarkmind-sc2/src/test/resources/profiler/mineral-8w-run1.json` — 8 headings, 1 worker per patch
- `WalkDistanceInstrumentationTest.java` — TDD tests for distribution and reroute
