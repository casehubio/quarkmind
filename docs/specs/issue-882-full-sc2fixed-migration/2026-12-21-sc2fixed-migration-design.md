# Full SC2Fixed Migration — Remaining Doubles in Movement Pipeline

**Issue:** casehubio/quarkmind#882
**Branch:** issue-882-full-sc2fixed-migration
**Date:** 2026-12-21

## Goal

Eliminate all spatial `double`/`float` arithmetic from `WorkerSimulation.java` and `EmulatedGame.java` so the only arithmetic style visible for spatial operations is SC2Fixed. This prevents LLMs from copying the wrong pattern when extending the codebase — consistency makes the right pattern obvious.

## Scope

### Migrate to SC2Fixed

**WorkerSimulation.java:**

1. **Delete dead code:** `rectEdgePoint` (double, line 99) and `depositEdgePoint` (double, line 146) — Fp versions exist
2. **`rallySpawnPos` (line 551):** Replace `rectEdgePoint` call with `rectEdgePointFp`
3. **Config knobs:** `WAIT_ABSORPTION_THRESHOLD`, `MIN_APPROACH_AFTER_WAIT`, `WAYPOINT_SPEED_FACTOR` — convert to SC2Fixed int constants
4. **`workerDistancePerTick` (line 257)** — convert to SC2Fixed
5. **Speed init (line 327):** `SC2Data.unitSpeed` result to SC2Fixed
6. **Gas entry speed/distance (lines 1102-1104):** `entrySpeed`, `entryDist`, `distToTarget` — SC2Fixed arithmetic
7. **All `distanceTo` / `bestDist` patterns** in patch selection, rerouting, nearest-base — compute from Fp fields using `SC2Math.sqrt(SC2Fixed.mul(dx,dx) + SC2Fixed.mul(dy,dy))`. Use actual distance (not squared) for consistency.
8. **Contention math:** `CONTENTION_REMAINING_THRESHOLD` (line 1254), `harvesterLr`, `assignmentDistanceWeight` — SC2Fixed where spatial
9. **`GAS_DEPOSIT_LOCK_LOOPS` (line 261), `GAS_DEPOSIT_CONGESTION_PER_WORKER` (line 262)** — these are loop-count-adjacent but stored as double; keep as double (temporal, not spatial)

**EmulatedGame.java:**

10. **`MINERAL_PATCH_SEARCH_RADIUS` (line 167)** — SC2Fixed
11. **`unitSpeed` (line 199)** — SC2Fixed
12. **`stepToward` (line 1664)** — full SC2Fixed migration
13. **`distance` helper (line 1692)** — SC2Fixed
14. **Building clearance calculations (lines 409, 414, 946)** — SC2Fixed
15. **Rally point / addon position calculations (lines 1071-1077, 1191-1200)** — SC2Fixed

### Stays as double (with reason)

| Field | Reason |
|-------|--------|
| Income accumulation (`mineralIncome`, `gasIncome`, `cargo`, `delivered`, `cumulativeGasIncome`, `TickIncome`) | Design rule: "Always use double arithmetic. No integer truncation in the income path." |
| Loop counters (`currentTickStartLoop`, `tickEndLoop`, `currentLoop`, `walkStartLoop`, `phaseEndLoop`) | Integer temporal quantities, not 20.12 spatial. SC2Fixed semantically wrong. |
| `LoopCallback.afterMove(double currentLoop)` | Loop counter interface |
| `INITIAL_WALK_DELAY_LOOPS` | Loop count |
| `GAS_DEPOSIT_LOCK_LOOPS`, `GAS_DEPOSIT_CONGESTION_PER_WORKER` | Loop-count-adjacent temporal values |

## Approach

Same TDD pattern as prior SC2Fixed migrations (`currentSpeed`, `rectEdgePointFp`, `depositEdgePointFp`):

1. For each field/method, write a test asserting the SC2Fixed result matches the previous double result (or improves precision where the double was imprecise)
2. Migrate the production code
3. Verify existing tests still pass

## Decisions

- **D1:** Use actual SC2Fixed distance (`SC2Math.sqrt`) for all distance comparisons, not squared distance — consistency over micro-optimization
- **D2:** Income and loop counters stay double; all spatial doubles migrate to SC2Fixed

## References

- `docs/sc2-physics-constants.md` §0 — design rules, standing constraints
- `docs/sc2-physics-constants.md` §20 — SC2Fixed arithmetic specification
- `SC2Fixed.java`, `SC2Math.java` — fixed-point implementation
- casehubio/quarkmind#881 — prior rectEdgePoint migration (closed)
- casehubio/quarkmind#883 — TDD proof of SC2 physics constants
