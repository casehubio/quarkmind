# HANDOFF — quarkmind

## Last Session

Continued 1-probe physics alignment. Recorded per-loop SC2 facing data with a new profiler test, analyzed turn mechanism, corrected gap analysis, and identified the true root cause.

**Key findings:**

1. **Facing is cosmetic** — decoupled from velocity for all standard ground units. TurnRate = 999.84°/s (62.5°/loop, empirically measured). A 180° turn takes 3 loops but happens CONCURRENTLY with acceleration. Probe moves in target direction from loop 1 regardless of facing. Path extension: 0.00% outbound, 0.58% return.

2. **Fixed-point truncation is negligible** — ACCEL × dt = 0.21875, exactly representable in 20.12 fixed-point. Only MAX_SPEED truncation exists (3.15 → 3.149902), accumulating ~0.004u over 30 cruise loops. Zero impact on cycle count.

3. **5-loop gap** (EM=100 vs SC2=105) caused by **deceleration overshoot at base**:
   - SC2 probes decelerate toward the base, overshoot the Minkowski boundary by ~0.035u
   - Speed pattern at base: ...0.0164, 0.0095, **0.0192**, **0.0095**(deposit) — the probe decelerates to 1 accel step, continues 1 more loop (approaching), then deposits on the next loop (now moving outward)
   - EM stops early at ARRIVAL_THRESHOLD (0.07u) and immediately redirects, skipping 2 loops of overshoot-reversal per walk leg
   - Secondary: dock distance error of 0.022u (SC2 uses ~0.353 interaction radius vs EM's 0.375)

4. **SC2 game data confirmed** — Probe empirical values match community-extracted data. Nexus uses octagonal contour (8-point hull) but doesn't affect this approach angle.

**What was done:**
- Added `traceProbe1w_facing` test — records 1-probe per-loop facing from SC2
- Recorded `profiler/mineral-1w-facing-run1.json` (1100 observations)
- Added §22 to sc2-physics-constants.md (facing decoupling, turn rate, Group A/B, decel overshoot)
- Updated §21 (corrected cycle from 103→100, gap from 2→5, identified geometry as root cause)
- Fixed stale PhysicsConfigLoaderTest assertions

## Immediate Next Step

1. **Implement deceleration overshoot model.** The EM's `moveOneLoop` stops early at ARRIVAL_THRESHOLD and snaps to target when `stepDist >= dist`. SC2 probes continue through the target, overshoot, reverse direction, and the deposit/mining action triggers on the outbound loop. The fix requires changing the arrival detection to match SC2's overshoot-reversal mechanism. Key code: `SimulatedWorker.moveOneLoop()` lines 280-329 and `WorkerSimulation.stepOneLoop_mineral()` lines 755-790.

2. **Record 1 probe on NEAREST patch** (125.0, 42.5) with facing data to get exact deposit/dock positions for the §21 reference geometry. The current 1-probe data has the probe on a different (more distant) patch.

3. After closing the gap: proceed to 2 probes on same patch and verify contention physics.

## Methodology Reminder

- 1 probe at a time. Debug-kill all enemies and 11 of 12 probes.
- Per-loop traces from both EM and SC2. Compare side by side.
- Do NOT use compensation constants. Replicate the actual mechanism.

## References

- `docs/sc2-physics-constants.md` §20–§22 — engine architecture, per-unit traces, facing analysis
- `profiler/mineral-1w-facing-run1.json` — 1-probe SC2 per-loop data with facing
- `profiler/mineral-8w-run1.json` — 8-probe SC2 per-loop data (no facing)
- `/tmp/side_by_side.py` — side-by-side SC2 vs EM trace comparison script
- `.notes/JOURNAL.md` — session journal
