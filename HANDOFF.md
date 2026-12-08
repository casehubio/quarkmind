# HANDOFF — quarkmind

## Status

1-probe cycle: **EM=105 = SC2=105**. Exact match. Fixed-point direction decomposition closed the 2-loop gap.

## What Was Done

**Root cause:** SC2 decomposes each per-loop movement vector into fixed-point (20.12) x/y components, truncating toward zero. For the probe's ~-85° heading, the accel vector truncates from 40 fp to (ax=3, ay=-39) fp, giving |v| = sqrt(1530)/4096 = 0.009550 u/loop instead of the EM's 0.009766 — a 2.2% per-loop reduction. Over 16 accel loops, this accumulates: less distance during accel and shorter decel steps, requiring 1 extra decel loop per walk leg.

**Fix:** `toFixed()` on each movement delta component in `SimulatedWorker.moveOneLoop()` and `moveLoops()` (commit 23de0cca). Both walk phases gain 1 loop: 24→25 each. Cycle: 25 + 53 + 25 + 2 = 105.

**What was investigated and ruled out:**
- `discreteStopDist(speed - decel_step)` (HANDOFF hypothesis): doesn't change decel onset — EM triggers at same loop regardless, because the speed/dist values happen to cross the threshold on the same iteration
- Position-only fixed-point truncation: 0.03% effect, insufficient
- Speed fixed-point truncation: accel step 0.21875 is exactly representable in 20.12, zero effect
- Continuous formula v²/(2a): wrong direction (+5 loops)

## Remaining Work

| # | Issue | Scale | What |
|---|-------|-------|------|
| 1 | **#831** | S/Med | Multi-probe validation — run calibration at 1.5, 2.0, 3.0, 4.5 w/p with the fix |
| 2 | **#834** | S/Low | Validate interaction distance rules on other building types (CC, Hatchery) |
| 3 | **#782** | M/Med | Record gas walk at multiple distances (gas 3w +22.5%) |
| 4 | **#620** | M/Med | Fix EM delivery timing to match SC2 per-tick cadence |

## Key Files

| File | What |
|------|------|
| `SimulatedWorker.moveOneLoop()` | Per-loop movement with fp direction decomposition |
| `SimulatedWorker.moveLoops()` | Batch movement (same fix) |
| `SimulatedWorker.toFixed()` | 20.12 fixed-point truncation |
| `docs/sc2-physics-constants.md` §20-§21 | Full analysis and resolution |
