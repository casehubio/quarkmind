# HANDOFF — quarkmind

## Last Session

Continued 1-probe physics alignment. Major findings, two fixes, gap reduced from 5 to 2 loops.

**Findings:**
1. **Facing is cosmetic** — velocity ignores facing for ground units. TurnRate = 999.84°/s (62.5°/loop). §22 added.
2. **Fixed-point truncation is negligible** — ACCEL × dt = 0.21875 exactly representable in 20.12.
3. **Deceleration overshoot at base** — SC2 probes overshoot Minkowski boundary by ~0.035u, reverse, deposit on first outbound loop. Speed pattern: 0.0164→0.0095→0.0192→0.0095(deposit). For the nearest patch, the deposit is instant — speed resets from 0.0549 to 0.0095 in 1 loop.
4. **Worker interaction radii differ** — SC2's probe-to-patch dock distance = 0.353u from footprint edge (not 0.375 pathing radius). Probe-to-base deposit distance = 0.364u.
5. **SC2 reference walk (patch 125.0, 42.5)**: 15 accel + 11 decel = 26 loops per leg. EM: 15 accel + 9 decel = 24 loops. The 2-loop gap per leg is from `discreteStopDist` starting deceleration 1-2 loops earlier than SC2.

**Fixes applied:**
- `DEPOSIT_DURATION_LOOPS = 2` — models the overshoot-reversal-deposit mechanism
- Split `WORKER_GEOM_RADIUS` into `WORKER_DOCK_RADIUS=0.353` (patch) and `WORKER_DEPOSIT_RADIUS=0.364` (base)
- Fixed stale `PhysicsConfigLoaderTest` assertions

**Current state: EM=103 vs SC2=105 (2-loop gap)**

**Remaining 2-loop gap:** From deceleration onset timing. The EM's `discreteStopDist` formula starts decelerating 1-2 loops earlier than SC2. SC2's walk has 11 decel loops vs EM's 9. Attempts to fix:
- Continuous formula `v²/(2a)`: overshoots by 5 loops (108 total)
- Delayed onset by 1 step: overshoots by 6 loops (109 total)
- Neither is right — the correct fix requires understanding SC2's exact stopping distance computation, likely involving fixed-point arithmetic and the SC2 Mover system's internal deceleration trigger.

## Immediate Next Step

1. **Record 1 probe on NEAREST patch** (125.0, 42.5) with facing + per-loop position data to get exact deceleration profiles for the reference geometry. The current 1-probe facing data has the probe on a different patch.
2. **Compare EM vs SC2 deceleration loop-by-loop** — use `/tmp/side_by_side.py` to overlay the speed profiles and identify the exact loop where deceleration onset differs.
3. **Investigate SC2's Mover deceleration** — the SC2 engine may use a different stopping distance criterion (e.g., checking against next-loop position rather than current, or using a minimum deceleration distance).
4. After closing the 2-loop gap: proceed to 2 probes and contention physics.

## References

- `docs/sc2-physics-constants.md` §20–§22
- `profiler/mineral-1w-facing-run1.json` — 1-probe with facing (different patch)
- `profiler/mineral-8w-run1.json` — 8-probe, worker 4356571137 = §21 reference
- `/tmp/side_by_side.py` — trace comparison script
