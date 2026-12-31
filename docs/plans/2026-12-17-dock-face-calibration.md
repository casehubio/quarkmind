# Dock-Face Calibration Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use
> executing-plans to implement this plan task-by-task. Each task follows
> TDD (test-driven-development) and uses ide-tooling for structural
> editing. Steps use checkbox (`- [ ]`) syntax for tracking.

**Spec:** This session's analysis (HANDOFF.md §Rejection-side analysis, §Metastability collapse)
**Focal issue:** #879 — walk distance calibration at 3.0 w/p
**Issue group:** #879, #876

**Goal:** Fix the 3.0 w/p walk distance gap (+8.6%) by modelling SC2's dock-face splitting, where workers on the same mineral patch dock at different faces.

**Architecture:** SC2 workers approaching a mineral patch dock at the nearest edge of the 2×1 rectangle. When 3 workers share a close patch (e.g., p-0 at 2.26u south face), SC2 puts some workers on the long face (3.28u east/west, ~124-loop cycle) instead of all on the short face (2.26u, ~104-loop cycle). This keeps lr = 135 - 124 = 11 ≤ 24 (stay) instead of lr = 135 - 104 = 31 ≥ 26 (leave). The EM's `miningTarget()` always computes the edge point from the worker's current position, so all workers approaching from the base get the same face. The fix is in how dock targets are computed.

**Tech Stack:** Java 21, Quarkus 3.39.3, JUnit 5

## Global Constraints

- No changes to `evaluateArrival` (99.97% match, frozen)
- No changes to `assignToNearestPatchByDistance` (frozen §0)
- No changes to `returnToPatchOrReassign` (§15b Finding 4, frozen)
- No changes to pick-target sort order (829/829, frozen; counted with a live enemy, so no evidence: `docs/benchmarks/sc2-patch-choice-evidence.md`, "The reroute target that was thrown away")
- `DEPOSIT_DURATION_LOOPS = 2` (measured, frozen)
- `ARRIVAL_THRESHOLD = 0.07` (frozen)
- Every gate must pass before the next starts
- Each gate is ONE isolated test, not a diagnostic sweep
- This plan is a living document — adjust gates as we learn

## How gates work

Each gate has:
- **Setup:** exact worker count, patch count, what to measure
- **SC2 reference:** the specific recording and expected values
- **Pass condition:** numeric threshold
- **If fails:** what to investigate (not "run more diagnostics")

A gate PASSES when the EM's measured value matches SC2's reference within the stated threshold. No gate can be skipped. If a gate fails, the fix goes into the gate's task — do not move forward.

**Each gate produces a permanent unit test** (not a diagnostic print). The test asserts the pass condition so future changes cannot regress the behavior.

**Initial assignment contamination (Gates 2b, 3, 4):** When spawning N workers with a second patch available, workers may split during initial settling (e.g., Worker 2 hits p-0 with lr ≥ 26 and jumps to empty p-3, giving [1,1] instead of [2,0]). To force all workers onto the target patch: either pre-occupy p-3 with a dummy miner during settling, or verify the assignment after settling and re-assign if needed. Each gate documents its exact setup.

---

## Batch 1: Single-worker foundations (1 worker, 1 patch, zero contention)

These gates verify that the EM's walk physics and cycle time match SC2 on individual patches with no worker interactions. All SC2 reference data comes from existing recordings.

### Task 1: Gate 1 — 1 worker on p-0 (close patch, south face)

Verify the EM's cycle time on the closest patch. SC2 reference: `debug-create-1w-run1.json` (p-2 on bottom base, equivalent geometry).

**Files:**
- Create: `quarkmind-sc2/src/test/java/io/quarkmind/sc2/emulated/DockFaceCalibrationTest.java`

**Produces:** A test class that will accumulate all gate tests. Gate 1 test method.

- [ ] **Step 1: Write Gate 1 test — 1 worker, p-0, measure cycle time**

Create `DockFaceCalibrationTest` with a test that:
1. Creates a WorkerSimulation with TORCHES_PATCHES (top base)
2. Spawns exactly 1 worker
3. Assigns it to p-0 (125.0, 165.5)
4. Runs 150 ticks
5. Measures: outbound walk distance, return walk distance, cycle time (deposit→deposit)
6. Prints all three values
7. Asserts cycle time within 3 loops of SC2 reference (105 loops from debug-create-1w on equivalent patch)

```java
@Tag("diagnostic")
@Test
void gate1_singleWorker_p0_cycleTime() {
    // 1 worker on p-0 (125.0, 165.5), measure cycle time
    // SC2 reference: 105-loop cycle on equivalent close patch (debug-create-1w, p-2 bottom)
    // Pass condition: cycle within 3 loops of reference
}
```

- [ ] **Step 2: Run test, verify it passes**

Run: `mvn test -pl quarkmind-sc2 -Pdiagnostic -Dtest="DockFaceCalibrationTest#gate1_singleWorker_p0_cycleTime"`
Expected: PASS. Record the actual cycle time and walk distances.

- [ ] **Step 3: Commit**

```
wip(#879): Gate 1 — 1 worker p-0 cycle time verified
```

### Task 2: Gate 2 — 1 worker on p-4 (far patch)

Same as Gate 1 but on a far patch. Verifies cycle time scales correctly with distance.

**Files:**
- Modify: `DockFaceCalibrationTest.java`

- [ ] **Step 1: Write Gate 2 test — 1 worker, p-4, measure cycle time**

```java
@Tag("diagnostic")
@Test
void gate2_singleWorker_p4_cycleTime() {
    // 1 worker on p-4 (130.0, 164.5), measure cycle time
    // SC2 reference: 121-loop cycle on equivalent far patch (clean-8w)
    // Pass condition: cycle within 3 loops of reference
}
```

- [ ] **Step 2: Run test, verify it passes**

Expected: PASS. Far patch cycle should be ~121 loops.

- [ ] **Step 3: Commit**

```
wip(#879): Gate 2 — 1 worker p-4 cycle time verified
```

---

## Batch 2: Multi-worker contention (2-3 workers, 1-2 patches)

Build up worker count incrementally. 2 workers first (trivial, zero-wait), then 3 workers on a far patch (should stay), then 3 workers on a close patch with a neighbor (where the dock-face problem becomes visible).

### Task 3: Gate 2b — 2 workers on p-0 (close patch, zero contention)

2 workers on p-0. With 2 × 45 = 90 dock loops and 104-loop cycle, lr = 90 - 104 = negative — dock is always empty when the second worker arrives. This verifies 2-worker interleaving before testing 3.

**Files:**
- Modify: `DockFaceCalibrationTest.java`

- [ ] **Step 1: Write Gate 2b test — 2 workers, p-0 + p-3 (neighbor), assert lr and zero reroutes**

Use p-0 + p-3 (so evaluateArrival has a reroute target if needed). Assign both workers to p-0 manually. Measure lr on each arrival and reroute count.

```java
@Tag("diagnostic")
@Test
void gate2b_twoWorkers_p0_zeroWait() {
    // 2 workers on p-0, p-3 available as neighbor
    // 2 × 45 = 90, cycle = 104 -> dock always empty on return
    // Pass condition: 0 reroutes, all arrival lr <= 0 or empty dock
}
```

- [ ] **Step 2: Run test, verify 0 reroutes and empty-dock arrivals**

- [ ] **Step 3: Commit**

```
wip(#879): Gate 2b — 2 workers p-0 zero-wait interleaving verified
```

### Task 4: Gate 3 — 3 workers on p-4 (far patch, should stay)

3 workers on a far patch should all stay (lr < 25). Give p-0 as a neighbor so evaluateArrival can reroute if lr ≥ 26.

**Files:**
- Modify: `DockFaceCalibrationTest.java`

- [ ] **Step 1: Write Gate 3 test — 3 workers on p-4 + p-0 neighbor, assert lr ≤ 24**

```java
@Tag("diagnostic")
@Test
void gate3_threeWorkers_p4_staysLocked() {
    // 3 workers on p-4 (far patch, 121-loop 1-worker cycle), p-0 as neighbor
    // 3 × 45 = 135. 135 - 121 = 14 -> lr = 14 <= 24, should STAY
    // Pass condition: 0 reroutes in steady state (loop > 400), all arrival lr <= 24
}
```

- [ ] **Step 2: Run test, verify 0 reroutes**

- [ ] **Step 3: Commit**

```
wip(#879): Gate 3 — 3 workers p-4 stays locked, lr ≤ 24
```

### Task 5: Gate 4 — 3 workers on p-0 + neighbor, lr ≤ 24 (THE HARD GATE)

This is the gate that matters. 3 workers on p-0 with p-3 as neighbor. The gate does NOT pass until all steady-state arrivals have lr ≤ 24 and there are zero reroutes. This is where the fix lives — do not move to Gate 5 until this passes.

**Pass condition:** 0 reroutes in steady state (loop > 400), ALL arrival lr ≤ 24.

**Current behavior (before fix):** all 3 on south face (2.26u), lr = 31 ≥ 26, reroutes present. Gate FAILS.

**SC2 reference:** run6 p-0 shows south face (5.15u from center) + east face (6.39u from center). SC2 lr ≈ 11 on close patches. Zero reroutes.

**Before writing any fix:** verify what SC2 actually does with 3 workers on a close patch. Check `debug-create-3w-run1.json` or the existing run4 p-1 data. Does SC2 mine on different faces simultaneously (MAX_MINERS > 1 per face)? Or queue on a single dock? The fix must match SC2's observed behavior.

**Files:**
- Modify: `DockFaceCalibrationTest.java`
- Modify: `WorkerSimulation.java` (the fix — `miningTarget()` or dock model)

- [ ] **Step 1: Write Gate 4 test — 3 workers on p-0 + p-3, assert lr ≤ 24**

```java
@Tag("diagnostic")
@Test
void gate4_threeWorkers_p0_allLrBelow25() {
    // 3 workers on p-0 (close patch), p-3 as neighbor
    // Pass condition: 0 reroutes, ALL steady-state arrival lr <= 24
    // THIS GATE BLOCKS — do not proceed until it passes
}
```

- [ ] **Step 2: Run test — expected to FAIL on current code**

Record: dock face per worker, lr on each arrival, reroute count.

- [ ] **Step 3: Investigate SC2's dock mechanism on close patches**

Check existing recordings. How does SC2 keep 3 workers on a close patch? Answer determines the fix.

- [ ] **Step 4: Implement fix — make Gate 4 pass**

The fix goes here. One change, re-run Gate 4. Iterate until it passes.

- [ ] **Step 5: Re-run Gates 1, 2, 2b, 3 — all must still pass**

No regressions. If any prior gate breaks, the fix is wrong.

- [ ] **Step 6: Commit**

```
feat(#879): Gate 4 — 3 workers p-0 lr ≤ 24 (dock-face fix)
```

---

## Batch 3: Dock-face fix (the actual code change)

One targeted change to `miningTarget()` or the dock-face routing, then re-verify Gates 3 and 4.

### Task 6: Implement dock-face splitting

**Files:**
- Modify: `quarkmind-sc2/src/main/java/io/quarkmind/sc2/emulated/WorkerSimulation.java` — `miningTarget()` or dock assignment logic

The fix must make `miningTarget()` return different dock faces for different workers on the same patch, matching SC2's observed behavior. The exact mechanism needs investigation during Gate 4b (how does SC2 decide which face?), but likely: the dock face depends on the worker's approach trajectory after the two-hop evaluateArrival bounce (§15b, #876).

- [ ] **Step 1: Implement the dock-face change**

Exact implementation TBD — depends on what Gate 4b reveals about SC2's face-selection rule. This step will be refined after Batch 2 completes.

- [ ] **Step 2: Re-run Gate 3 — must still pass (0 reroutes on far patch)**

- [ ] **Step 3: Re-run Gate 4 — workers should now use multiple dock faces**

Pass condition: at least 2 of 3 workers dock on a face with walk distance ≥ 3.0u (not all on the 2.25u short face).

- [ ] **Step 4: Commit**

```
feat(#879): implement dock-face splitting for multi-worker patches
```

### Task 7: Gate 5 — 3 workers on p-0 + neighbor, verify lr ≤ 24

Re-run Gate 4's exact setup (p-0 + p-3 neighbor) with the dock-face fix applied. Same test, different expected result.

- [ ] **Step 1: Write Gate 5 assertion**

```java
@Test
void gate5_threeWorkers_p0_withDockFaceSplit() {
    // Same setup as Gate 4: 3 workers on p-0, p-3 as neighbor
    // After fix: 2 workers on long face (~124-loop cycle), 1 on short face
    // lr = 135 - 124 = 11 <= 24 -> STAY
    // Pass condition: 0 reroute attempts in steady state
}
```

- [ ] **Step 2: Run test, verify 0 reroutes**

- [ ] **Step 3: Commit**

```
wip(#879): Gate 5 — 3 workers p-0 zero reroutes with dock-face split
```

---

## Batch 4: Scale up (only after Batch 3 passes)

### Task 8: Gate 6 — 8 workers, 8 patches (1 w/p), distribution check

**Files:**
- Modify: `DockFaceCalibrationTest.java`

- [ ] **Step 1: Write Gate 6 test**

8 workers, 1 per patch. Measure: distribution (should be [1,1,1,1,1,1,1,1]), per-patch cycle time, MeanDirect walk distance.

Pass condition: distribution [1,1,1,1,1,1,1,1] (all patches covered), MeanDirect within 10% of SC2 reference.

- [ ] **Step 2: Run, verify**

- [ ] **Step 3: Commit**

### Task 9: Gate 7 — 24 workers, 8 patches (3 w/p), switch rate

**Files:**
- Modify: `DockFaceCalibrationTest.java`

- [ ] **Step 1: Write Gate 7 test**

24 workers, full TorchesAIE geometry. Measure in loops 400-1145 (SC2 window):
- Switch rate
- MeanDirect
- MeanAll

Pass condition: switch rate < 25% (down from 44.6%, toward SC2's 14%). MeanAll within 10% of SC2's 3.948u.

- [ ] **Step 2: Run, verify**

- [ ] **Step 3: If fails, investigate — do NOT jump to 36w or other configurations**

Go back to the smallest gate that might explain the failure. Add a new gate between 5 and 7 if needed (e.g., Gate 6.5: 12 workers, 1.5 w/p).

- [ ] **Step 4: Commit**

### Task 10: Verify existing test suite

- [ ] **Step 1: Run full test suite**

```
mvn test -pl quarkmind-sc2
```

Pass condition: 3623 pass, 0 fail (same as baseline).

- [ ] **Step 2: Run ArrivalDecisionTest specifically**

Must still pass at 99.97% match.

- [ ] **Step 3: Update walk distance baselines if they changed**

The walkDistanceProfile test baselines may need updating. Only update with measured values, never estimates.

- [ ] **Step 4: Final commit**

```
feat(#879): dock-face splitting calibrated — walk distance gap closed
```

---

## References

- `HANDOFF.md` — dead ends, frozen components, session analysis
- `docs/sc2-physics-constants.md` §0, §15b — standing rules, verified mechanism
- `WorkerSimulation.java:110-113` — `miningTarget()` (dock face computation)
- `MineralPatch.java:60-65` — `computeApproachDocking()`
- `like-for-like-24w-run6-run1.json` — SC2 top-base 24w reference (run6 thPosition = 124.5, 159.5)
- `debug-create-1w-run1.json` — SC2 1-worker reference
- `clean-8w-run1.json` — SC2 8-worker reference
- GitHub #879 — walk distance calibration
- GitHub #876 — dock-face variation (two-hop evaluateArrival bounce)
