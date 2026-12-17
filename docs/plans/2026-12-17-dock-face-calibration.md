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
- No changes to pick-target sort order (829/829, frozen)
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

## Batch 2: Multi-worker contention (3 workers, 1 patch, isolated)

These gates test whether 3 workers can share a single patch without rerouting. This is where dock-face splitting matters. No other patches exist — workers either stay or have nowhere to go.

### Task 3: Gate 3 — 3 workers on p-4 (far patch, should stay)

3 workers on a far patch should all stay (lr < 25) because the cycle is long enough. This gate verifies contention mechanics work correctly when they SHOULD work.

**Files:**
- Modify: `DockFaceCalibrationTest.java`

- [ ] **Step 1: Write Gate 3 test — 3 workers, p-4 only, count reroute attempts**

Create a simulation with ONLY p-4 available (or use all patches but assign all 3 workers to p-4). Run 200 ticks. Measure:
- Number of reroute attempts (via `rerouteCallback`)
- Steady-state cycle time per worker (should be ~135 loops with wait time)
- lr on each arrival (should be < 25)

```java
@Tag("diagnostic")
@Test
void gate3_threeWorkers_p4_noReroutes() {
    // 3 workers on p-4 (far patch, 121-loop 1-worker cycle)
    // 3 × 45 = 135. 135 - 121 = 14 -> lr = 14 <= 24, should STAY
    // Pass condition: 0 reroute attempts in steady state (loop > 400)
}
```

- [ ] **Step 2: Run test, verify it passes**

Expected: PASS with 0 reroutes after settling. If fails, the cycle arithmetic is wrong — investigate before proceeding.

- [ ] **Step 3: Commit**

```
wip(#879): Gate 3 — 3 workers p-4 zero reroutes verified
```

### Task 4: Gate 4 — 3 workers on p-0 (close patch, current behavior)

This gate DOCUMENTS the current failure. 3 workers on p-0 with the EM's current dock-face routing. Expected: excessive reroutes because all 3 dock on the short face (104-loop cycle, lr = 31 ≥ 26).

**Files:**
- Modify: `DockFaceCalibrationTest.java`

- [ ] **Step 1: Write Gate 4 test — 3 workers, p-0 only, document current lr**

Measure:
- Which dock face each worker uses (print the dock target position)
- lr on each arrival
- Number of reroute attempts
- Whether all 3 workers dock on the same face

```java
@Tag("diagnostic")
@Test
void gate4_threeWorkers_p0_currentBehavior() {
    // 3 workers on p-0 (close patch, 104-loop 1-worker cycle)
    // EXPECTED TO FAIL: all 3 on south face, lr = 31 >= 26
    // This test DOCUMENTS the problem, not asserts correctness
    // Print: dock face per worker, lr on each arrival, reroute count
}
```

- [ ] **Step 2: Run test, record the current dock faces and lr values**

Expected: all 3 workers dock at the same position (south face ~(125, 164.6)). lr ≥ 26 on most arrivals.

- [ ] **Step 3: Commit**

```
wip(#879): Gate 4 — 3 workers p-0 documents single-face problem
```

### Task 5: Gate 4b — Compare SC2's dock faces on p-0 (read-only)

Extract the SC2 dock face data for the equivalent patch from `like-for-like-24w-run6-run1.json`. This provides the target that the fix must match.

**Files:**
- None (read-only analysis script in /tmp)

- [ ] **Step 1: Extract SC2 dock faces for p-0 equivalent in run6**

Print: dock position per worker, which face (south/east/west), walk distance from base. Already done this session — the data shows south face (5.15u from center) and east face (6.39u from center).

- [ ] **Step 2: Record SC2 reference values in the test as comments**

Add to Gate 4 test: SC2 reference dock faces, expected walk distances per face, expected lr values.

- [ ] **Step 3: Commit**

```
wip(#879): Gate 4b — SC2 dock face reference for p-0 documented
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

### Task 7: Gate 5 — 3 workers on p-0 with fix, verify lr < 25

Re-run the 3-worker p-0 test with the dock-face fix applied.

- [ ] **Step 1: Write Gate 5 assertion**

```java
@Test
void gate5_threeWorkers_p0_withDockFaceSplit() {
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
