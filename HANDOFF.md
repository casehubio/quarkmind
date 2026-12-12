# Handoff — quarkmind

## Status

**Single-worker geometry:** DONE. Gates A and B confirmed within 0.013u at endpoints.
**Multi-worker rerouting:** EM reroute mechanism triggers correctly. Remaining gaps are reroute RATE at 3.0+ w/p and away walk DISTANCE.

**Gate A (p0, heading -85°):** dock Δ0.002u, deposit Δ0.010u, cycle 105=105. Done.
**Gate B (p2, heading -17°):** dock Δ0.013u, deposit Δ0.006u, cycle 110=110. Done.
**Gate C (reroute mechanism):** EM correctly walks to home, detects occupied, reroutes to ALT. Done.

## Current accuracy (from CLAUDE.md and RerouteDiagnosticTest)

| w/p | SC2 | EM | Error | Reroutes | Gap cause |
|-----|-----|-----|-------|----------|-----------|
| 1.0 | 2.92u | 2.90u | -0.7% | 0 | Converged |
| 1.5 | 2.99u | 2.96u | -1.0% | 0 | Converged |
| 2.0 | 3.48u | 3.56u | +2.3% | 88 | Near-converged |
| 3.0 | 4.43u | 3.84u | **-13.3%** | 5 | Too few reroutes |
| 4.5 | 3.39u | 2.92u | **-13.9%** | 5 | Distribution too even |

## What SC2 does (verified from profiler data)

1. **Workers walk straight lines.** Zero direction changes at 1.0 and 1.5 w/p. Only 6 out of hundreds at 3.0 w/p. Workers do NOT route around mineral patches during mining.
2. **EM correctly matches this.** Worker NavMesh has no mineral patch obstacles. Workers walk straight. #846 confirmed adding mineral obstacles REGRESSES accuracy.
3. **Reroute is arrival-time contention.** Worker deposits → walks HOME → if HOME occupied → walks to nearest available alternative (straight line).
4. **homePatch is sticky.** Next trip, worker walks HOME again regardless.
5. **Reroute rates scale with saturation:** 0% at ≤1.5 w/p, 12% at 2.0, 29% at 3.0, ~0% at 4.5.
6. **Away walks are 32-43% longer** than home walks (4.41u vs 3.33u at 2.0 w/p).

## Open question — mid_walk and from_base reroutes

The physics doc §15b classifies 30% of rerouted trips as "mid_walk" (4) or "from_base" (3) based on heading analysis. These have shorter walks (3.1u) than at_patch reroutes (6.88u). If real, they explain why EM away walk is 44% too long at 24w (EM 7.03u vs SC2 4.88u) — the EM sends ALL reroutes via HOME.

**NOT VERIFIED IN SC2.** A previous session (2026-12-11) incorrectly reclassified these as at_patch, then as obstacle-routing waypoints. Neither conclusion was validated. The classification needs SC2 verification before acting on it.

## What to do next

1. **Verify mid_walk/from_base in SC2.** Record a controlled 16w or 24w scenario. Track specific workers that reroute. Do any walk directly to the alternative from TH (from_base)? Do any change heading mid-walk (mid_walk)? This determines whether the EM needs from-base rerouting.
2. **Investigate 3.0 w/p reroute rate.** Only 5 reroutes where SC2 has 29%. The distribution at 3.0 w/p should be uneven (SC2: [6,6,5,5,5,3,0,0]) but the EM's balanced-first assignment + weighted excess may produce too-even distribution, preventing contention.
3. **Do NOT add mineral obstacles to worker NavMesh.** Already tried in #846, confirmed regression.
4. **Do NOT add dock-to-dock reroute chains.** Tried 3 approaches this session (2026-12-11), all regressed 2.0 w/p from +5.5% to +21-29%.

## Session 2026-12-11 implementation attempts (all reverted)

| Approach | Result | Why it failed |
|----------|--------|--------------|
| Per-loop re-evaluation mid-walk | 228 reroutes, +21% | Too aggressive — fires every loop |
| Arrival-at-full chain + empty check | 176 reroutes, +28.7% | Cascading bounces |
| Arrival-at-full chain + has-room check | 176 reroutes, +28.7% | Same cascade |

All reverted. Baseline restored: 88 reroutes, +5.5% at 2.0 w/p.

## Orientation — READ BEFORE DOING ANYTHING

<HARD-GATE>
**Step 0: Read the docs.** Before writing any code or running any test:

1. Read `CLAUDE.md` — Walk Distance Accuracy section and EmulatedGame Design Rules
2. Read `docs/sc2-physics-constants.md` §15b — the full walk distance section
</HARD-GATE>

### The methodology — individual probe path tracing

This is the ONLY method that works. Everything else has failed and wasted weeks.

**The method:**
1. Pick ONE worker from SC2 profiler data (by tag ID)
2. Extract that worker's per-loop (x,y) from the JSON
3. Run the EM with the SAME single patch setup
4. Print both (x,y) streams side by side
5. Look at WHERE they differ — which (x,y), which loop
6. If they diverge: make ONE fix, re-run, re-compare

**RED FLAGS — if you catch yourself doing any of these, STOP:**

| You're about to... | Instead... |
|---|---|
| Run `mvn test -pl quarkmind-sc2` (full suite) | Run `mvn test -Dtest=SpecificTestName -Pdiagnostic` |
| Compute a mean walk distance | Look at one worker's exact (x,y) path |
| Compute a percentage (economy %, reroute %, error %) | Count which individual worker diverged and at which (x,y) |
| Run 8+ workers to see aggregate behavior | Run 1-2 workers and trace their individual paths |
| Propose a geometry model or theory | Show per-loop trace evidence first |
| Add mineral patches as NavMesh obstacles | Already tried (#846), confirmed regression |
| Add dock-to-dock reroute chains | Already tried (3 approaches), all regressed |

### Key files

- `docs/sc2-physics-constants.md` §15b — all prior investigation results
- `quarkmind-sc2/src/test/resources/profiler/mineral-{8,12,16,24}w-run1.json` — SC2 per-loop positions
- `quarkmind-sc2/src/test/java/.../TwoWorkerRerouteDiagnosticTest.java` — reroute per-loop tracing
- `quarkmind-sc2/src/test/java/.../WalkDistanceInstrumentationTest.java` — single-worker path comparison
- `quarkmind-sc2/src/main/java/.../WorkerSimulation.java` — `returnToPatchOrReassign()`, reroute logic

### Key files

- `docs/sc2-physics-constants.md` §15b — all prior investigation results
- `quarkmind-sc2/src/test/resources/profiler/mineral-{8,12,16,24}w-run1.json` — SC2 per-loop positions
- `quarkmind-sc2/src/test/java/.../WalkDistanceInstrumentationTest.java` — diagnostic tests
- `quarkmind-sc2/src/main/java/.../SimulatedWorker.java` — `moveOneLoop()` movement
- `quarkmind-sc2/src/main/java/.../WorkerSimulation.java` — `returnTarget()`, reroute logic
