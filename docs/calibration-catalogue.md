# Calibration Recordings Catalogue

**No enemy (#899).** Every economy and army baseline says `"opponentRemoved": true`, and `CalibrationBaselinesTest` holds that. The `*-buildings.json` files and `protoss-probe-economy-fixture` have no such field: they hold building places and a test fixture, no evidence of what workers do. The files with a live enemy lie in `calibration/live-enemy/`, nothing reads them. **The gas numbers are still no evidence:** the gas building stands beside its geyser in every gas and two-base file (physics doc §4, #901). In `cal-army-navmesh-zergling`, `-roach` and `-ultralisk` the unit appears only after the first snapshot, which holds Larva and Overlord; the test takes the start place from the first one, so these three are disabled (#817). **Which default test holds a number:** the minerals of the 12 recordings with a fixed number of workers, all three races, and of the MULE run `DualRunCalibrationTest#mineralsAtTheLastTick` (SC2's total and ours); 12 workers also `#mineralsInTheFirst40Ticks` and `WorkersAlwaysArriveTest` (2% at tick 300); army positions `ArmyPositionDualRunTest`. The two gas comparisons of `DualRunCalibrationTest` are disabled (#901). **Held by no test:** the totals of gas, two bases, expansion and `cal-single-base-probes`. They are printed, or only the number of workers is asserted.

**Map:** TorchesAIE_v4 (all recordings)
**Location:** `quarkmind-sc2/src/test/resources/calibration/`
**Test:** `DualRunCalibrationTest` (plain JUnit, offline — no SC2 needed)

Army recordings (`cal-army-*`) are used by `ArmyPositionDualRunTest`. `*-buildings.json` files are building-position sidecars, not recordings. Per-loop worker traces are separate, in `quarkmind-sc2/src/test/resources/profiler/` (index: `docs/sc2-recordings-index.md`).

---

## Recordings

### Single-run (28 files, plus 16 army recordings)

EM totals are not kept here: run `mvn test -pl quarkmind-sc2 -Pdiagnostic -Dtest=DualRunCalibrationTest#totalsAtTheLastTick`. Current accuracy: docs/sc2-physics-constants.md §Current Accuracy.

| Recording | Playbook | Race | Ticks | SC2 final | Calibrating issue |
|---|---|---|---|---|---|
| `cal-mineral-baseline-4w` | cal-mineral-baseline-4w | Protoss | 305 | 1165 min | — |
| `cal-mineral-baseline-6w` | cal-mineral-baseline-6w | Protoss | 305 | 1735 min | — |
| `cal-mineral-baseline-8w` | cal-mineral-baseline-8w | Protoss | 305 | 2315 min | #661, #705 |
| `cal-mineral-baseline-10w` | cal-mineral-baseline-10w | Protoss | 305 | 2860 min | — |
| `cal-mineral-baseline-12w` | cal-mineral-baseline-12w | Protoss | 305 | 3415 min | #605, #609 |
| `cal-mineral-baseline-terran` | cal-mineral-baseline-terran | Terran | 305 | 3415 min | #604, #600 |
| `cal-mineral-baseline-zerg` | cal-mineral-baseline-zerg | Zerg | 305 | 3460 min | #604, #600 |
| `cal-mineral-saturated-16w` | cal-mineral-saturated-16w | Protoss | 305 | 4345 min | #655 |
| `cal-mineral-saturated-24w` | cal-mineral-saturated-24w | Protoss | 305 | 4065 min | #604 |
| `cal-mineral-saturated-32w` | cal-mineral-saturated-32w | Protoss | 305 | 3725 min | — |
| `cal-mineral-saturated-40w` | cal-mineral-saturated-40w | Protoss | 305 | 3705 min | — |
| `cal-single-base-probes` | cal-single-base-probes | Protoss | 305 | 3695 min | — |
| `cal-two-base-economy` | cal-two-base-economy | Protoss | 450 | 3560 min / 1700 gas | #762 |
| `cal-two-base-economy-terran` | cal-two-base-economy-terran | Terran | 450 | 2440 min / 1072 gas | #762 |
| `cal-two-base-economy-zerg` | cal-two-base-economy-zerg | Zerg | 450 | 3000 min / 1304 gas | #762 |
| `cal-gas-baseline-3w` | cal-gas-baseline-3w | Protoss | 305 | 516 gas | #695, #677 |
| `cal-gas-dual-6w` | cal-gas-dual-6w | Protoss | 305 | 1000 gas | #696, #688 |
| `cal-mule-isolation` | cal-mule-isolation | Terran | 305 | 3555 min | #711, #604, #598 |
| `cal-expansion-transfer` | cal-expansion-transfer | Protoss | 305 | 2625 min | #554, #614 |
| `cal-worker-speed-single` | cal-worker-speed-single | Protoss | 122 | 1370 min | #574 |
| `cal-worker-cadence-8w` | (cadence data for 8w) | Protoss | 305 | — | #661 |
| `cal-worker-cadence-12w` | (cadence data for 12w) | Protoss | 305 | — | #622, #634 |
| `cal-worker-cadence-16w` | (cadence data for 16w) | Protoss | 305 | — | — |
| `cal-gas-worker-cadence-3w` | (gas cadence data for 3w) | Protoss | 305 | — | — |
| `cal-gas-walk-perloop-3w` | (per-loop gas walk, 6076 loops) | Protoss | — | — | — |
| `cal-worker-building-routing` | (per-loop, loops 44–2001) | Protoss | — | — | — |
| `cal-worker-collision-obstacle` | (per-loop, loops 200–1501; hand-coded recorder) | Protoss | — | — | — |
| `protoss-probe-economy-fixture` | (test fixture) | Protoss | 5 | 98 min | — |

### Multi-run (10 files, 2 sets)

| Playbook | Runs | Race | Ticks | SC2 range | Purpose | Issue |
|---|---|---|---|---|---|---|
| `cal-gas-dual-6w` | 5 | Protoss | 305 | 860–1208 gas | Gas between launches. Runs 1 to 3 and the single file have 5 gas workers, runs 4 and 5 have 6: a fault of the old recorder (#901) | #688 |
| `cal-worker-cadence-12w` | 5 | Protoss | 305 | (cadence) | Per-worker delivery timing variance across runs | #622, #634 |

---

## Playbooks (57: 16 army, 28 other `cal-*`, 13 others)

### With SC2 recordings (36: the 20 below and 16 `cal-army-*`)

| Playbook | Race | Ticks | What it tests |
|---|---|---|---|
| `cal-mineral-baseline-12w` | Protoss | 305 | 12-worker mineral rate, economy-only |
| `cal-mineral-baseline-8w` | Protoss | 305 | 8-worker mineral rate (1/patch, 4 killed at start) |
| `cal-mineral-baseline-terran` | Terran | 305 | Terran 12-SCV mineral rate |
| `cal-mineral-baseline-zerg` | Zerg | 305 | Zerg 12-Drone mineral rate |
| `cal-mineral-saturated-16w` | Protoss | 305 | Continuous training, 23 workers at the end |
| `cal-mineral-saturated-24w` | Protoss | 305 | Continuous training, 31 workers at the end |
| `cal-gas-baseline-3w` | Protoss | 305 | 3 workers on 1 geyser, rest minerals |
| `cal-gas-dual-6w` | Protoss | 305 | 6 workers on 2 geysers (3/geyser) |
| `cal-mule-isolation` | Terran | 305 | MULE income with workers and Orbital Command |
| `cal-expansion-transfer` | Protoss | 305 | Expand at 20 supply, measure transfer delay |
| `cal-worker-speed-single` | Protoss | 122 | 12 workers for 122 ticks, the same as `cal-mineral-baseline-12w`. No single worker, whatever the name says |
| `cal-mineral-baseline-4w` | Protoss | 305 | 4-worker mineral rate (0.5/patch) |
| `cal-mineral-baseline-6w` | Protoss | 305 | 6-worker mineral rate (0.75/patch) |
| `cal-mineral-baseline-10w` | Protoss | 305 | 10-worker mineral rate (1.25/patch) |
| `cal-mineral-saturated-32w` | Protoss | 305 | Continuous training, 36 workers at the end |
| `cal-mineral-saturated-40w` | Protoss | 305 | Continuous training, 36 workers at the end |
| `cal-single-base-probes` | Protoss | 305 | Single base with continuous Probe production |
| `cal-two-base-economy` | Protoss | 450 | Two-base minerals and gas |
| `cal-two-base-economy-terran` | Terran | 450 | Two-base minerals and gas |
| `cal-two-base-economy-zerg` | Zerg | 450 | Two-base minerals and gas |

The second town hall of the two-base recordings does not stand at a mineral line, so they say little about two-base income.

### Without SC2 recordings (21)

`cal-mineral-fixed-16w`, `-24w` and `-36w` (Protoss, 500 ticks: train to that supply, then stop) and `cal-mineral-saturated-36w` (36 workers, continuous training) belong here too, besides the 17 in the table.

| Playbook | Race | Ticks | What it tests | Priority |
|---|---|---|---|---|
| `chrono-boost-economy` | Protoss | 183 | Chrono Boost on Nexus + Probe training | High |
| `inject-larva` | Zerg | 183 | Larvae inject + Drone training | High |
| `gas-saturation` | Protoss | 183 | Dual Assimilator with continuous training | Medium |
| `economy-only-protoss` | Protoss | 310 | Full economy (Chrono, expand, Pylons) | Low |
| `economy-only-terran` | Terran | 310 | Full economy (expand, Orbital, MULEs) | Low |
| `economy-only-zerg` | Zerg | 310 | Full economy (Overlords, Queens, expand) | Low |
| `mule-income` | Terran | 183 | MULE income (shorter than cal-mule-isolation) | Low |
| `upgrade-research` | Protoss | 450 | Upgrade research timing | Low |
| `two-base-production` | Protoss | 310 | Two-base Gateway + Zealot production | Low |
| `test-deferred-research` | Protoss | 450 | Deferred research timing | Test-only |
| `test-expansion-no-chrono` | Protoss | 310 | Expansion without Chrono Boost | Test-only |
| `test-expansion-reservation` | Protoss | 183 | Expansion mineral reservation | Test-only |
| `test-train-probes` | Protoss | 60 | Simple Probe training checkpoint | Test-only |
| `cal-mineral-depletion` | Protoss | 900 | Mineral patch depletion, volume-based transfer | Medium |
| `cal-mineral-baseline-7w` | Protoss | 305 | 7-worker rate (used by `WorkerPhysicsProfilerTest#profileMineralWorkers7w`) | Low |
| `cal-mineral-reroute-2w1p` | Protoss | 150 | Two workers on one patch | Low |
| `cal-worker-collision-obstacle` | Protoss | 50 | Worker path past an obstacle (the JSON of this name comes from a hand-coded recorder) | Test-only |

---

## Notes

MULEs mine by trips (25 minerals, 20-loop overhead, #717). The overhead was fitted to one total, the cargo is from SC2's data. That the emulator comes within 0.1% of the total proves nothing about the MULE (rung 10). `MuleCargoVerificationTest` only checks that the emulator uses its own constant.

Buildings go through the normal build lifecycle (`BuildIntent`). The `pinned*` tests of `DualRunCalibrationTest` put them where SC2 did (from the `*-buildings.json` file); the `dualRun*` tests use a placeholder position (#716).

---

## Coverage gaps

### Race coverage

| Category | Protoss | Terran | Zerg |
|---|---|---|---|
| Mineral baseline (12w) | cal-mineral-baseline-12w | cal-mineral-baseline-terran | cal-mineral-baseline-zerg |
| Mineral saturation (16w to 40w) | cal-mineral-saturated-{16w,24w,32w,40w} | — | — |
| Gas (3w single) | cal-gas-baseline-3w | — | — |
| Gas (6w dual) | cal-gas-dual-6w | — | — |
| Worker cadence | cal-worker-cadence-{8w,12w,16w}, cal-gas-worker-cadence-3w | — | — |
| MULE/Chrono/Inject | — | cal-mule-isolation | — |
| Expansion transfer | cal-expansion-transfer | — | — |
| Two-base economy | cal-two-base-economy | cal-two-base-economy-terran | cal-two-base-economy-zerg |

### Missing recordings (priority-ordered)

1. **Gas and two-base economy with the gas building on its geyser** — first change the recorder (#901)
2. **Terran/Zerg gas** — only inside the two-base recordings, no isolated gas recording; gas physics may differ by race
3. **Chrono Boost economy** — Chrono timing has no SC2 ground truth
4. **Inject Larva** — Zerg larvae mechanics have no SC2 ground truth
5. **Terran/Zerg worker cadence** — cadence variance may differ by worker unit
6. **Mineral depletion** — playbook exists (900 ticks) but no SC2 recording
7. **Gas saturation** — dual gas with training (more realistic than economy-only gas playbooks)
