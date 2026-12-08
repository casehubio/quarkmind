# HANDOFF — quarkmind

## Status

1-probe cycle: **EM=103 vs SC2=105**. Gap is exactly 2 loops — both in WALK_OUT (EM 24 vs SC2 26). Walk-back matches (EM 24+2 deposit = 26 = SC2 26). Mining matches (53 = 53).

## The Single Remaining Problem

The EM's `discreteStopDist` formula triggers deceleration **1.17u** from the dock target. SC2 triggers at **~1.05u**. That 0.12u difference = 1 extra cruise-speed loop, which cascades: the EM decelerates from a lower peak (it had 1 fewer accel loop), arriving in 9 decel loops vs SC2's 11. Net: EM saves 2 loops.

Both probes have 15 accel loops. Both reach similar peak speeds (EM 3.50 u/s, SC2 3.45 u/s). The difference is entirely in the deceleration trigger point.

**The code:** `SimulatedWorker.moveOneLoop()` line 289:
```java
if (dist <= discreteStopDist(currentSpeed, DECELERATION, LOOP_DURATION)) {
    currentSpeed = Math.max(0, currentSpeed - DECELERATION * LOOP_DURATION);
```

**What was tried and failed:**
- Continuous formula `v²/(2a)`: gives 1.25u — LARGER than discrete (1.17u), triggers EARLIER, adds 5+ loops
- Delayed onset by 1 step (`dist <= speed*dt + discreteStopDist`): gives ~1.33u — far too large, adds 6+ loops
- Neither is in the right range. SC2's trigger at ~1.05u is SMALLER than both formulas

## What to Do Next

**Step 1: Get the exact SC2 deceleration onset distance for the reference patch.**

Record 1 probe on the NEAREST patch (125.0, 42.5) with facing data. The existing `mineral-1w-facing-run1.json` has the probe on a distant patch (3.3u walk). We need data for the 2.3u walk specifically. Use `traceProbe1w_facing` test but modify to send the probe to the nearest patch via HARVEST_GATHER command, not auto-assignment.

The 8-worker data (`mineral-8w-run1.json`, worker 4356571137) has the reference walk but WITHOUT facing data. It shows the per-loop positions but the SC2 deceleration onset happened between observed speed 0.1538→0.1438 — the first decel step. Compute the exact distance-to-dock at that transition.

**Step 2: Understand what stopping criterion gives 1.05u.**

The EM's `discreteStopDist(speed)` = sum of `(speed - k*decel_step) * dt` for k=1..N. This computes the total distance the probe will travel while decelerating. SC2 uses something different that gives a shorter distance.

Hypotheses to test:
1. **SC2 uses `discreteStopDist(speed - decel_step)`** — checks stopping from NEXT loop's speed, not current. This gives a smaller distance (the first decel step is excluded). Compute: `discreteStopDist(3.50 - 0.21875) = discreteStopDist(3.28125)` and check if it's ~1.05u.
2. **SC2 computes in fixed-point with truncation** — the per-step distances truncate to fixed-point, giving a shorter total.
3. **SC2 uses a velocity-squared formula** but with the per-loop dv instead of continuous: `speed * (speed - dv) / (2 * dv * loops_per_sec)` or similar.

**Step 3: Implement and verify.**

Change `moveOneLoop` line 289 to use the correct formula. Run the 1-probe diagnostic. The cycle should go from 103 to 105.

## Methodology Rules

- **1 probe only.** Debug-kill enemies and 11 of 12 probes.
- **Per-loop traces.** Compare EM and SC2 side by side, loop by loop.
- **No compensation constants.** The fix must be the actual SC2 mechanism.
- **Read `docs/sc2-physics-constants.md` §21-§22** before changing anything — it has the full per-loop data and all failed attempts documented.

## Key Files

| File | What |
|------|------|
| `SimulatedWorker.moveOneLoop()` | Movement + decel onset (line 289) |
| `SimulatedWorker.discreteStopDist()` | Current stopping formula (line 216) |
| `WorkerSimulation.stepOneMineralLoop()` | Walk/mine/deposit state machine |
| `WalkDistanceInstrumentationTest#singleWorker_torchesAIE_perLoopTrace` | 1-probe EM diagnostic |
| `WorkerPhysicsProfilerTest#traceProbe1w_facing` | 1-probe SC2 recorder (with facing) |
| `profiler/mineral-1w-facing-run1.json` | 1-probe SC2 data (distant patch, 3.3u walk) |
| `profiler/mineral-8w-run1.json` | 8-probe SC2 data (worker 4356571137 = reference) |
| `docs/sc2-physics-constants.md` §21-§22 | Full analysis and per-loop data |

## Run Commands

```bash
# 1-probe EM diagnostic trace
mvn test -pl quarkmind-sc2 -Dtest=WalkDistanceInstrumentationTest#singleWorker_torchesAIE_perLoopTrace -Pdiagnostic

# 1-probe SC2 recorder (needs SC2 running)
mvn test -pl quarkmind-sc2 -Psc2 -Dtest=WorkerPhysicsProfilerTest#traceProbe1w_facing
```
