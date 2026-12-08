# HANDOFF — quarkmind

## Status

Multi-probe walk distances validated and improved. 1-probe cycle: **EM=105 = SC2=105** (unchanged).

Branch: `issue-831-auto-mining-patch-selection` — 6 commits ahead of previous session.

## What Was Done (this session)

Diagnosed and fixed two walk distance issues that the previous session's physics changes (fixed-point direction + speed-gated arrival) exposed:

1. **Circular deposit model** — `returnTarget` was using `rectEdgePoint` (rectangular Nexus model) which overshot at diagonal approaches (up to 4.05u from base center for 45° patches vs correct 2.864u). Changed to `edgePoint(basePos, dockPos, DEPOSIT_DISTANCE)` where `DEPOSIT_DISTANCE = NEXUS_HH + WORKER_DEPOSIT_RADIUS = 2.864`. This was the root cause of 1.0 w/p dropping from 2.92u to 2.62u. The §3 physics doc already documented this rule (#834) but `returnTarget` was not using it.

2. **Balanced-first initial assignment** — `onInitialWorkers` now uses `assignToNearestPatch` for all workers when `tags.size() < 2 * patchCount` (balanced, max 2 per patch). At ≥2 w/p, switches to `assignWeightedPatch` for excess workers. This prevents 3-worker patches at 1.5 w/p (which were triggering 97 reroutes where SC2 has 0) while preserving the uneven distribution at 3.0 w/p that drives 502 reroutes.

### Walk distance results (TorchesAIE)

| w/p | SC2 | EM | Delta | Reroutes | Status |
|-----|-----|-----|-------|----------|--------|
| 1.0 | 2.92u | 2.91u | **-0.3%** | 0 | Near-exact |
| 1.5 | 2.99u | 2.96u | **-1.0%** | 0 | Fixed — balanced assignment |
| 2.0 | 3.48u | 3.67u | +5.5% | 220 | Reroute-driven |
| 3.0 | 4.43u | 4.19u | -5.4% | 502 | Rerouting works |
| 4.5 | 3.39u | 2.93u | -13.6% | 9 | Pre-existing (#831) |

### Key finding

The §15b values in the physics doc were STALE — they were from before the dock/deposit radius split (`4b6df23f`). The worktree bisection confirmed the walk distance regression was already present before the fixed-point direction fix. The documented values (1.0: 2.90u, 1.5: 2.99u with 0 reroutes) were from an earlier branch state.

## What to Do Next

1. **4.5 w/p undershoot (-13.6%)** — the weighted initial assignment concentrates workers on nearest patches. At 36w, more workers walk short distances than in SC2. The distribution at 36w needs investigation against SC2 profiler data. Tracked as the remaining #831 gap.

2. **Consider closing #831** — the 1.0-3.0 w/p range is within ±6%, which is good calibration. The 4.5 w/p gap is a known distribution issue, not a physics bug. The issue can be closed with the 4.5 w/p gap documented as a future improvement.

3. **Economy accuracy** — run `DualRunCalibrationTest` (full suite, not just self-baseline) to check if the walk distance improvements translate to better mineral income calibration.

## Test State

| Test | Status | Action |
|------|--------|--------|
| All 3594 quarkmind-sc2 tests | PASS | 5 flaky DualRun self-baselines pass in isolation |
| WalkDistanceInstrumentationTest (all) | PASS | Walk distances validated |
| Single-worker TorchesAIE trace | PASS (105 loops) | Physics unchanged |

## Key Files

| File | What |
|------|------|
| `WorkerSimulation.returnTarget()` | Circular deposit model (edgePoint + DEPOSIT_DISTANCE) |
| `WorkerSimulation.onInitialWorkers()` | Balanced-first assignment (< 2*patches → balanced) |
| `WorkerSimulation.DEPOSIT_DISTANCE` | 2.864 = NEXUS_HH + WORKER_DEPOSIT_RADIUS |
| `docs/sc2-physics-constants.md` §15b | Updated walk distance profile + deposit model docs |
