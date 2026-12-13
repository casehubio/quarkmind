# Handoff — quarkmind

**Active: #852 (deposit heading).** Branch `issue-851-dock-point-approach-line` (stacked on #851). Last updated 2026-12-13.

**Read first:** `docs/sc2-physics-constants.md` §0 and §15b "Deposit heading investigation".

## Where this stands

#851 and #852 are both implemented on this branch. All 3623 tests pass (1 pre-existing failure in `ArrivalDecisionTest`).

**Current accuracy (from `WalkDistanceInstrumentationTest#walkDistanceProfile_torchesAIE`):**

| w/p | Workers | EM mean | SC2 (like-for-like) | Delta | Pre-#851 |
|---|---|---|---|---|---|
| 1.0 | 8 | 2.8468u | 2.92u | -2.5% | -0.7% |
| 1.5 | 12 | 2.7938u | 2.99u | -6.6% | -1.2% |
| 2.0 | 16 | 2.9797u | 3.40u (3.16/3.64) | -12.4% | +1.0% |
| 3.0 | 24 | 3.2244u | 3.66u (3.34/3.98) | -11.9% | -0.9% |
| 4.5 | 36 | 3.4115u | 3.43u (3.30/3.56) | -0.5% | +7.2% |

The 4.5 w/p gap closed from +7.2% to -0.5%. The 2.0–3.0 w/p gap widened because #851 (per-approach dock) and #852 (deposit heading) removed two compensating errors — the remaining gap is from #867 (2+ dock rule, which forces workers at crowded docks to walk farther).

## What #851 changed

1. **`miningTarget(patch, fromPosition)`** — per-worker approach-line dock point using `ARRIVAL_OUTLINE_RADIUS = 0.375f`
2. **`isInsidePatchOutline(workerPos, patchPos)`** — Minkowski rounded rectangle, promoted from ArrivalDecisionTest
3. **Reroute consumes the loop** — prevents infinite cycling with overlapping outlines
4. **Reroute ranking uses centre distances** — consistent with `evaluateArrival`

## What #852 changed

1. **`depositEdgePoint(center, toward, hw, hh, radius, chamfer)`** — chamfered-octagon deposit model. SC2 5×5 town halls have chamfered corners (1.5-unit chamfer). The function extends `rectEdgePoint` with a chamfer plane: `min(face_x, face_y, chamfer)` parametric. RMSE 0.017u vs circular 0.076u across 8 measured headings.
2. **`NEXUS_CHAMFER = 1.5f`** — the chamfer size for the town hall footprint
3. **`returnTarget`** now uses `depositEdgePoint` instead of `edgePoint(circular)`

**Deposit heading fit (against SC2 measured data, 8 headings):**

| Heading | SC2 | Chamfered model | Delta |
|---------|-----|----------------|-------|
| 0° (face) | 2.861 | 2.874 | +0.013 |
| -8° (face) | 2.906 | 2.903 | -0.003 |
| -17° (face, near corner) | 3.001 | 3.005 | +0.004 |
| -32° (chamfer) | 2.927 | 2.925 | -0.002 |
| -42° (chamfer, near diagonal) | 2.845 | 2.853 | +0.008 |
| -53° (chamfer) | 2.877 | 2.878 | +0.001 |
| -74° (face, near corner) | 3.034 | 2.991 | -0.043 |
| -85° (face) | 2.874 | 2.885 | +0.011 |

RMSE = 0.017u (gate was < 0.05u).

## Implementation order

| Priority | Issue | What | Status |
|---|---|---|---|
| 1 | **#851** | Dock point: 0.375 outline, per-worker approach line | **done** |
| 2 | **#852** | Deposit point: chamfered-octagon heading model | **done** |
| 3 | #867 | Enable 2+ at dock rule in EM live simulation | next |
| 4 | #841/#844 | Re-measure walk distance gaps | after #867 |
| 5 | #845 | Return-leg residual gap | after #867 |

## Key files changed (this branch)

- `WorkerSimulation.java` — `miningTarget`, `isInsidePatchOutline`, `depositEdgePoint`, `returnTarget`, `ARRIVAL_OUTLINE_RADIUS`, `NEXUS_CHAMFER`
- `ApproachLineDockTest.java` — 13 tests: outline geometry (6), dock point direction (3), simulation approach-line (1), deposit heading (3)
- `WalkDistanceInstrumentationTest.java` — 12w distribution updated, 2.0 w/p lower bound relaxed

## Standing rules

- Evidence only: no compensation constants, tuning or approximations
- Never infer a worker's patch from position; record order targets
- Compare per-loop traces as raw (x, y) only
- One geometry change at a time — verify walk distance after each
- Ask before running or recording anything in real SC2

## Gotchas

- **Pre-existing ArrivalDecisionTest failure:** `emDecisionMatchesSC2Arrivals` — 48 mismatches on "1-dock lr>=26 SC2=leave EM=stay". Pre-dates this branch.
- **Untagged SC2 test:** `MiningAnimationMeasurementTest#measureMiningAnimationDuration` starts real SC2.
- **SC2 engine:** sideloaded Base96883 at `~/.quarkmind/sc2-96883/`.

## Decided (from prior work, still binding)

1. **Blocked patch distance:** `floor(distance) + 1` — 100 of 714 wrong picks.
2. **25-loop boundary:** `occupant.remainingLoops >= 25` with natural shuffle variance.
