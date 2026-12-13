# Handoff — quarkmind

**Active: #851 (dock point geometry).** Branch `issue-851-dock-point-approach-line`, just created. Last updated 2026-12-13.

**Read first:** `docs/sc2-physics-constants.md` §0 — walk distance table, debug benchmark, and auto-mining contention summary. The evidence is in §15b.

## Where this stands

Mining walk distance calibration is in the geometry phase. Contention rules are measured and implemented (#840/#848/#849, all landed). Like-for-like SC2 baselines exist (#850, landed). The EM matches SC2 within 1% at 2.0 and 3.0 w/p. The 4.5 w/p 7.2% overshoot is from the deferred 2+ dock rule (#867).

**Current accuracy (from `WalkDistanceInstrumentationTest#walkDistanceProfile_torchesAIE`):**

| w/p | Workers | EM mean | SC2 (like-for-like) | Delta | Status |
|---|---|---|---|---|---|
| 1.0 | 8 | 2.9009u | 2.92u | -0.7% | ✅ |
| 1.5 | 12 | 2.9542u | 2.96u | -1.2% | ✅ |
| 2.0 | 16 | 3.4337u | 3.40u (3.16/3.64) | +1.0% | ✅ |
| 3.0 | 24 | 3.6261u | 3.66u (3.34/3.98) | -0.9% | ✅ |
| 4.5 | 36 | 3.6784u | 3.43u (3.30/3.56) | +7.2% | #867 |

The ~1% residuals at 2.0 and 3.0 w/p come from geometry approximations: the EM sends every worker to one fixed dock point per patch (on the base→patch line, radius 0.353), whereas SC2 stops each worker on its own approach line at the patch outline. #851 and #852 target these geometry sources.

## What #851 is — dock point geometry

**Problem:** The EM uses one fixed dock point per patch: `rectEdgePoint(patchPos, basePos, WORKER_DOCK_RADIUS)`. Every worker walks to the same point regardless of approach direction. SC2 stops each worker on the first loop it's inside the 0.375 patch outline, on the line the worker walked in on.

**Evidence (from #851 issue, 24 of 24 arrivals):**
- 0.376–0.417u outside on the loop before arrival
- 0.344–0.373u inside on the arrival loop
- Within 0.003u of the approach line from start to patch centre

**Why it matters for walk distance:** A worker rerouted from patch p0 to patch p4 arrives on a different face than a worker coming from the base. The fixed-point model puts all workers at the same dock, which shifts the distribution of walk-to-patch distances. At 2.0+ w/p where rerouting is common, this geometry error compounds.

**Implementation approach:**
1. Replace the fixed `miningTarget` with a per-arrival dock point: when a worker starts walking to a patch, compute the intersection of its approach line with the 0.375 outline of the 2×1 patch footprint
2. The arrival check changes from "distance to target ≤ threshold" to "position inside the 0.375-expanded footprint AND speed ≤ docking snap"
3. Preserve the existing `rectEdgePoint` for initial assignment (before the first trip) and for deposit-direction calculations

**Key files:**
- `WorkerSimulation.java` — `returnToPatchOrReassign`, `stepOneMineralLoop`, `edgePoint`, `rectEdgePoint`
- `SimulatedWorker.java` — `targetPosition`, `miningTarget`
- `WalkDistanceInstrumentationTest.java` — walk distance assertions
- `DockRetargetTest.java` — dock arrival tests

## Implementation order

One geometry change at a time — isolate each change's effect on walk distance:

| Priority | Issue | What | Scale | Blocked by |
|---|---|---|---|---|
| 1 | **#851** | Dock point: 0.375 outline, per-worker approach line | S | — |
| 2 | #852 | Deposit point: heading-dependent 2.845–3.034u | M | — |
| 3 | #867 | Enable 2+ at dock rule in EM live simulation | S | — |
| 4 | #841/#844 | Re-measure walk distance gaps (now +1%/-0.9%, likely closeable) | S | #851, #852 |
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
