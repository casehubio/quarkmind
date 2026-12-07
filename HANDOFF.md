# Handoff — quarkmind

## Branch state

On `issue-826-reroute-cascade-high-saturation`. 9 commits ahead of main. All committed, nothing staged.

## What was built this session

**#826 — Reroute cascade at high saturation — Investigation complete, fundamental model gap found.**

### Key finding: SC2 mining workers do NOT collide with other workers

SC2 per-loop recording confirmed: a miner passes within 0.131u of a stationary obstacle probe (collision diameter = 0.75u), 10 consecutive cycles, both gather and return legs. Zero avoidance.

This invalidates the entire approach steering model (`applyApproachSteering`, `empiricalShape`, `returnShape`, K/R constants). The walk extension at moderate saturation (2.0-3.0 w/p) comes from **patch saturation cascade** — workers arriving at full patches rerouting to idle ones — not worker-worker collision.

### Diagnostic infrastructure built

1. `PerLoopCallback` on `WorkerSimulation` — per-game-loop position tracing
2. `singleWorkerTrajectory_oneCompleteCycle` — baseline single-worker mining cycle
3. `singleWorkerWithStationaryObstacle_pathDiagnostic` — EM walks through obstacle (no physics)
4. `physicsEngine_singleWorkerWithObstacle_trajectory` — EM with physics: reactive sliding around obstacle
5. `fourWorkersOnePatch_saturationCascade` — 4 workers assigned to 1 patch
6. `recordWorkerCollisionObstacle` — SC2 recording: miner + stationary obstacle (ground truth)
7. `recordWorkerRoutingAroundBuilding` — SC2 recording: miner + Pylon blocking path (needs spawn fix)

### Steering code preserved

`steering/ApproachSteeringReference.java` — SC2 calibration data (empiricalShape, returnShape) and constants (K_base=0.5, K_return=0.10, R=2.0). Validation targets for any replacement model.

### Documentation updated

- CLAUDE.md: new Current Priority section with ordered fix path, design rules for worker collision and minimum-data debugging
- docs/sc2-physics-constants.md: new §15 Worker-Worker Collision — DOES NOT EXIST, resolved-issues entries, §3 reinterpretation warning

## Fix path (next session, in order)

1. **Remove `applyApproachSteering()` and worker-worker collision** from WorkerSimulation — disable steering and collision code between workers
2. **Verify walk distances at all saturations** without steering — the patch rerouting cascade (`findBetterPatch`) should produce the walk extension naturally
3. **If walks don't match SC2**, the gap is in patch assignment/rerouting logic
4. **Fix building routing SC2 test** — spawn detection needed (current test places Pylon at y=48.5 but worker spawns at y≈164 on some TorchesAIE spawns)
5. **Record SC2 building routing** — verify per-loop A* recalculation vs pre-planned routing
6. **Remove return-leg steering** (#830 is now invalid)
7. **Re-measure gas overproduction** (#777) — may be affected by collision removal
8. **Fix EM delivery timing** — #620

## Critical context for next session

- The empiricalShape/returnShape data points ARE real SC2 measurements — the walk extension at moderate saturation is real. But the CAUSE is patch rerouting cascade, not worker collision. Any model must still match those walk distances.
- The building routing SC2 test captured data but the Pylon was at the wrong spawn position. Need to detect base position from initial observation and place Pylon relative to it.
- 36w profiler data (`mineral-36w-run1.json`) shows direction changes in worker trajectories consistent with per-loop A* recalculation around terrain obstacles (mineral patches). Workers decelerate at direction changes, re-accelerate in new direction.
- The existing `findBetterPatch` mechanism in WorkerSimulation handles patch rerouting (workers at full patches search for idle patches after 30 loops). This is the mechanism that should produce the walk extension.

## Queue

1. **#826** — Reroute cascade (M/High) ← active, investigation complete, implementation next
2. **#830** — Return-leg 2.0 w/p residual (S/Med) — now invalid, was steering limitation
3. **#782** — Record gas walk multiple distances (M/Med)
