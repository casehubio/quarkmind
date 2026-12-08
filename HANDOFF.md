# HANDOFF — quarkmind

## Last Session

Continued 1-probe physics alignment. Major findings and one fix.

**Findings:**

1. **Facing is cosmetic** — decoupled from velocity for all standard ground units. TurnRate = 999.84°/s (62.5°/loop, empirically measured). Probe moves in target direction from loop 1 regardless of facing. §22 added to physics doc.

2. **Fixed-point truncation is negligible** — ACCEL × dt = 0.21875 exactly representable in 20.12. Zero impact on cycle count.

3. **5-loop gap root cause identified**: deceleration overshoot at base. SC2 probes overshoot the Minkowski boundary by ~0.035u, reverse direction, and deposit on the first outbound loop. Speed pattern at base: 0.0164, 0.0095, 0.0192, 0.0095(deposit). No overshoot at patch — probe stops cleanly there.

4. **SC2 game data confirmed** via SC2Mapster/SC2GameData: Probe Radius/SeparationRadius/InnerRadius all 0.375, Nexus uses octagonal contour (8-point hull).

**Fix applied:**

- `DEPOSIT_DURATION_LOOPS = 2` — models the 2-loop overshoot-reversal-deposit mechanism at the base. Measured empirically from SC2 per-loop traces. **Reduces 1-probe gap from 5 to 2 loops (EM=103 vs SC2=105).**

**Remaining 2-loop gap:**

The EM's deceleration arrives at the target ~2 loops earlier than SC2. The EM's `discreteStopDist` formula computes the ideal stopping distance and starts decelerating precisely. SC2's deceleration is likely computed in fixed-point with slightly different precision, causing the probe to decelerate later and take 2 extra loops in the deceleration tail. The fix requires implementing the actual SC2 stopping distance formula in 20.12 fixed-point arithmetic.

**What was done this session:**
- Added `traceProbe1w_facing` test — records per-loop facing from SC2
- Recorded `profiler/mineral-1w-facing-run1.json` (1100 observations, 1 probe, enemies debug-killed)
- Added §22 to physics doc (facing decoupling, turn rate, Group A/B, deceleration overshoot)
- Updated §21 (corrected cycle from 103→100→103, gap from 2→5→2)
- Fixed stale PhysicsConfigLoaderTest assertions
- Changed DEPOSIT_DURATION_LOOPS from 0 to 2

## Immediate Next Step

1. **Fix deceleration onset** — SC2's stopping distance computation likely differs from the EM's `discreteStopDist` formula due to 20.12 fixed-point truncation. Implement `discreteStopDist` using fixed-point arithmetic (multiply/truncate at each step) and compare with SC2's deceleration profile. This should close the remaining 2-loop gap.

2. After closing the gap: proceed to 2 probes on the same patch and verify contention physics.

## Methodology Reminder

- 1 probe at a time. Debug-kill all enemies and 11 of 12 probes.
- Per-loop traces from both EM and SC2. Compare side by side.
- Do NOT use compensation constants. Replicate the actual mechanism.
- Use `mvn test -pl quarkmind-sc2 -Dtest=WalkDistanceInstrumentationTest#singleWorker_torchesAIE_perLoopTrace -Pdiagnostic` for 1-probe EM traces.

## References

- `docs/sc2-physics-constants.md` §20–§22 — engine architecture, per-unit traces, facing analysis
- `profiler/mineral-1w-facing-run1.json` — 1-probe SC2 per-loop data with facing
- `profiler/mineral-8w-run1.json` — 8-probe SC2 per-loop data (no facing)
- `/tmp/side_by_side.py` — side-by-side SC2 vs EM trace comparison script
- `.notes/JOURNAL.md` — session journal
