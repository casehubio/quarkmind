# Handoff — quarkmind

**Active: #851 (dock point geometry).** Branch `issue-851-dock-point-approach-line`. Last updated 2026-12-13.

**Read first:** `docs/sc2-physics-constants.md` §0 — walk distance table, debug benchmark, and auto-mining contention summary. The evidence is in §15b.

## Where this stands

#851 is implemented: `miningTarget` now computes per-worker approach-line dock points using `ARRIVAL_OUTLINE_RADIUS` (0.375) instead of the fixed base-direction `WORKER_DOCK_RADIUS` (0.353). All 3620 tests pass (1 pre-existing failure in `ArrivalDecisionTest`).

**Current accuracy (from `WalkDistanceInstrumentationTest#walkDistanceProfile_torchesAIE`):**

| w/p | Workers | EM mean | SC2 (like-for-like) | Delta | Status | Was |
|---|---|---|---|---|---|---|
| 1.0 | 8 | 2.8840u | 2.92u | -1.2% | ✅ | -0.7% |
| 1.5 | 12 | 2.8323u | 2.99u | -5.3% | ⚠️ | -1.2% |
| 2.0 | 16 | 3.0171u | 3.40u (3.16/3.64) | -11.3% | ⚠️ | +1.0% |
| 3.0 | 24 | 3.3450u | 3.66u (3.34/3.98) | -8.6% | ⚠️ | -0.9% |
| 4.5 | 36 | 3.3860u | 3.43u (3.30/3.56) | -1.3% | ✅ | +7.2% |

The 2.0–3.0 w/p gap widened because rerouted workers now dock on the near face (shorter walks), and the old far-face dock was partially compensating for unmodeled geometry in #852 (deposit heading) and #867 (2+ dock rule). The 4.5 w/p gap closed from +7.2% to -1.3%.

## What #851 changed

1. **`miningTarget(patch, fromPosition)`** — takes the worker's position instead of `baseIndex`. Computes the dock point on the patch outline in the direction of the worker's approach. Uses `ARRIVAL_OUTLINE_RADIUS = 0.375f` (the SC2-measured outline distance) instead of `WORKER_DOCK_RADIUS = 0.353f`.

2. **`isInsidePatchOutline(workerPos, patchPos)`** — Minkowski sum of 2×1 rect with 0.375 circle (rounded corners). Promoted from `ArrivalDecisionTest.within()`. Used for the reroute-to-nearby-patch guard.

3. **Reroute consumes the loop** — `loopConsumed = true` after reroute. With per-approach docks, adjacent patches can have overlapping outlines. A rerouted worker within `ARRIVAL_THRESHOLD` (0.07u) of the new dock would re-evaluate immediately, causing an infinite while loop. The reroute now consumes one loop.

4. **Reroute ranking uses centre distances** — the reroute patch selection uses `w.position.distanceTo(p.position)` (consistent with `evaluateArrival`), not dock distances. Near-face dock distances would over-prefer adjacent patches.

5. **Deposit direction preserved** — `returnTarget` passes `basePos` (not `w.position`) to `miningTarget`, keeping the deposit edge on the base-facing side.

**Not implemented:** Outline-based arrival gate (`isInsidePatchOutline` as the arrival check replacing `isAtTarget`). The 0.375 outline zone is much larger than `ARRIVAL_THRESHOLD` (0.07u), causing workers to "arrive" ~0.3u early on every trip and breaking walk distances. The current `isAtTarget` with the per-approach dock point gives SC2-correct docking positions via the target snap.

## Key files changed

- `WorkerSimulation.java` — `miningTarget`, `isInsidePatchOutline`, `ARRIVAL_OUTLINE_RADIUS`, reroute loop, `findBetterPatch`
- `ApproachLineDockTest.java` — 10 new tests: outline geometry (6), dock point direction (3), simulation approach-line verification (1)
- `WalkDistanceInstrumentationTest.java` — 12w initial distribution updated (p1/p5 swap due to 0.353→0.375 dock distance shift)

## Implementation order

One geometry change at a time — isolate each change's effect on walk distance:

| Priority | Issue | What | Scale | Blocked by |
|---|---|---|---|---|
| 1 | **#851** | Dock point: 0.375 outline, per-worker approach line | S | — | **done** |
| 2 | #852 | Deposit point: heading-dependent 2.845–3.034u | M | — |
| 3 | #867 | Enable 2+ at dock rule in EM live simulation | S | — |
| 4 | #841/#844 | Re-measure walk distance gaps | S | #851, #852 |
| 5 | #845 | Return-leg residual gap | S | #867 |
| 6 | #868 | Bulk-spawn EM benchmark (validate simultaneous-influx) | S | — |
| 7 | #869 | More production-flow SC2 launches (data quality) | S | — |

## SC2 walk distance data

**Production-flow baselines (#850):** 2 launches each at 16/24/36w using fixed-count playbooks. Workers trained sequentially via Nexus. Thin data (25–28 trips per filtered launch) but correct worker counts.

**Debug bulk-spawn cross-validation (#850):** 8 launches using debug_create with kill-enemies. Exact worker counts, 190–465 trips. Different steady-state distribution from production flow. See physics doc §0 for the benchmark table.

**Recordings at `src/test/resources/profiler/`:**
- `like-for-like-{16,24,36}w-run{1,2}-run1.json` — production-flow
- `like-for-like-{16,24,36}w-run{3,4,5,6}-run1.json` — debug bulk-spawn
- `mineral-{8,12}w-run1.json` — original 1.0/1.5 w/p (correct counts)

## Standing rules

- Evidence only: no compensation constants, tuning or approximations
- Never infer a worker's patch from position; record order targets
- Compare per-loop traces as raw (x, y) only
- One geometry change at a time — verify walk distance after each
- Ask before running or recording anything in real SC2

## Gotchas

- **Untagged SC2 test:** `MiningAnimationMeasurementTest#measureMiningAnimationDuration` starts real SC2 where installed. Run named tests only until #864 tags it.
- **SC2 engine:** sideloaded Base96883 at `~/.quarkmind/sc2-96883/`. Retail builds Base98310+ broke API mode on macOS.
- **SC2 remembers earlier trials:** one trial per launch for stay-or-leave recordings.
- **Pre-existing ArrivalDecisionTest failure:** `emDecisionMatchesSC2Arrivals` fails with 48 mismatches (threshold ≤2) on "1-dock lr>=26 SC2=leave EM=stay (acceptable-patch edge cases)". Pre-dates #851; not caused by this change.

## Decided (from prior work, still binding)

1. **Blocked patch distance:** `floor(distance) + 1` — 100 of 714 wrong picks, measured minimum.
2. **25-loop boundary:** `occupant.remainingLoops >= 25` with natural shuffle variance.

## Found during earlier documentation check, filed

| Issue | What |
|---|---|
| #865 | Economics plugin throws on every tick — no probes/pylons/gas ordered |
| #862 | 50 of 68 unit defence entries are placeholders |
| #863 | Gas slots not rebalanced after worker transfer |
| #864 | Untagged SC2 test, config defaults differ from properties |
| #866 | Strategy milestone trust scoring is a no-op |
