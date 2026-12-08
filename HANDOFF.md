# HANDOFF — quarkmind

## Status

1-probe cycle: **EM=105 = SC2=105**. Exact match. Walk phases: 25 + 53 + 25 + 2 = 105.

Branch: `issue-831-auto-mining-patch-selection` — 4 commits ahead of previous session.

## What Was Done (this session)

Fixed the 2-loop cycle gap (103→105) via two mechanisms:

1. **Fixed-point direction decomposition** — `toFixed()` on each movement delta component in `moveOneLoop()` and `moveLoops()`. SC2 truncates per-loop movement vectors to 20.12 fixed-point, reducing effective distance by ~2.2% for non-axis-aligned headings. This adds 1 decel loop per walk leg.

2. **Speed-gated arrival threshold** — the post-move `ARRIVAL_THRESHOLD` check was causing mid-decel early termination (1 loop early per walk). Gated it on `currentSpeed ≤ 2 × decelStep` so the probe decelerates until overshoot, matching SC2's "docking snap". Also: position snap on all arrival paths, speed-zeroing in `setTargetWithPath()`, and `moveOneLoop()` return value for WALK_TO_PATCH arrival detection instead of secondary `isAtTarget()`.

## What to Do Next

**Goal:** Validate multi-probe accuracy at 1.5, 2.0, 3.0, 4.5 w/p.

**Step 1 — Regenerate the DualRun self-baseline.** The economy timing changed (1 extra loop per walk), so `DualRunCalibrationTest.selfBaselineTwoBaseProduction` needs its baseline regenerated. This is not a bug — it's expected from the cycle change. Run:
```bash
mvn test -pl quarkmind-sc2 -Dtest=DualRunCalibrationTest#selfBaselineTwoBaseProduction -Pdiagnostic
```
Check if the test has a baseline-regeneration mode or if the baseline JSON needs manual update.

**Step 2 — Run multi-probe walk distance calibration.** The 1-probe cycle matches, but multi-probe walk distances may have shifted from the fp direction truncation and arrival changes. Run:
```bash
mvn test -pl quarkmind-sc2 -Dtest=WalkDistanceInstrumentationTest -Pdiagnostic
```
Compare the EM walk distances at 1.0, 1.5, 2.0, 3.0, 4.5 w/p against the SC2 reference values in CLAUDE.md. The 1.0 w/p value should be close to 2.92u (was exact before, may have shifted slightly from arrival mechanism change).

**Step 3 — If multi-probe accuracy regressed**, investigate whether the reroute timing changed. The reroute logic uses walk-time estimates (`miner.phaseEndLoop > currentLoop + walkLoops`) — the extra loop per walk changes these estimates, potentially altering reroute decisions at higher saturation.

**Step 4 — Do NOT touch the 1-probe fix.** The fix is correct and matches SC2. Any multi-probe issues are from reroute/contention timing, not from the physics.

## Test State

| Test | Status | Action |
|------|--------|--------|
| WalkDistanceInstrumentationTest#singleWorker_torchesAIE_perLoopTrace | PASS (105 loops) | None |
| DualRunCalibrationTest.selfBaselineTwoBaseProduction | FAIL (expected) | Regenerate baseline |
| PhysicsConfigLoaderTest | FAIL (pre-existing) | Not related |
| ArmyPathAroundBuildingTest | FAIL (pre-existing) | Not related |
| EmulatedGameTest.incompleteBuildingDoesNotBlockMovement | FAIL (pre-existing) | Not related |
| ArmyPositionDualRunTest.zealotNavMeshTorchesAIE | FAIL (pre-existing) | Not related |

## Key Methodology (read `docs/sc2-physics-constants.md` §20)

The physics doc now has the full diagnostic methodology (5 phases) and implementation recipe (5 steps) for replicating the fixed-point direction decomposition fix across other unit types. Read §20 "Diagnosing Per-Loop Movement Gaps for Any Unit" before starting any new unit physics work.

## Key Files

| File | What |
|------|------|
| `SimulatedWorker.moveOneLoop()` | Per-loop movement with fp direction + speed-gated threshold |
| `SimulatedWorker.moveLoops()` | Batch movement (same fix) |
| `WorkerSimulation.setTargetWithPath()` | Speed zeroing on target set |
| `WorkerSimulation.stepOneMineralLoop()` | Arrival detection, speed-zeroing, moveOneLoop-based arrival for WALK_TO_PATCH |
| `docs/sc2-physics-constants.md` §20-§21 | Full analysis, diagnostic methodology, implementation recipe |
