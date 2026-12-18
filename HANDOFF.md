# Handoff — quarkmind

**Branch:** `issue-876-phase-offset-switch-rate`. Last updated 2026-12-18.

**Read first:** `docs/sc2-physics-constants.md` §0, §Fixed-Point. Then this HANDOFF.

## Session discipline — MANDATORY

1. **TDD everything.** Write test proving SC2 behavior from recording FIRST. Then assert EM matches. No untested hypotheses — the dock-face splitting fix wasted days because nobody wrote a test proving SC2 has dock faces (it doesn't).
2. **SC2Fixed for all math.** No doubles in movement/position arithmetic. SC2 uses 20.12 fixed-point (1 sign, 19 integer, 12 fractional bits). `SC2Fixed.fromString()` for constants (never `fromDouble` — IEEE 754 introduces off-by-one before fixed-point math starts). `SC2Fixed.mul`/`div` use `/ SCALE` (truncate toward zero), NOT `>> SHIFT` (rounds toward -∞ for negatives).
3. **1 worker, 1 thing.** Each test isolates exactly one SC2 fact with exactly 1 probe. Never run the full 3600+ test suite mid-work — run only the specific test method.
4. **Never re-derive.** If the physics doc or SC2PhysicsVerificationTest proves it, accept it.

## What was done this session

### 1. Dock-face splitting: disproven and locked by test

Prior sessions hypothesised "SC2 splits workers across dock faces" to explain the 44.6% switch rate at 3.0 w/p. A 90° rotation fix was implemented, tested at 24 workers — switch rate got WORSE (73.6%). The user confirmed: SC2 workers have no facing direction, it's just a visual animation. The dock position is the Minkowski intersection of the worker's approach line with the 2×1 patch outline — which `rectEdgePoint` already computes correctly.

**Evidence from SC2 24-worker recording (like-for-like-24w-run6):**
- 4 patches with 3+ workers tested
- Same-direction workers dock within 0.008–0.297u of each other (approach-angle variance from different deposit positions)
- Retargeted worker on patch (129,163.5) docks 0.78u away — different approach angle, different dock point
- Face splitting would produce 1.0u+ spread

**Tests that prevent re-derivation:**
- `noDockFaceSplitting_sc2` — asserts spread < 0.3u across 4 patches from SC2 recording
- `noDockFaceSplitting_em` — 3 workers on same patch, spread = 0.000u

### 2. APPROACH_ANIMATION_LOOPS 23→24

SC2 recording (`debug-create-1w-run1.json`) shows 46 loops of dock stationarity before cargo appears (loops 504–549, every cycle). EM had 23+22=45. Changing approach from 23 to 24 gives 24+22=46, matching SC2 exactly. EM cycle went from 104 to 105 loops = SC2 exact.

### 3. Fixed-point precision migration — the root cause of the walk gap

The EM's `currentSpeed` was `double`. The acceleration step computed as `4.9 / 22.4 = 0.21875` in double = 896 in fixed-point. SC2's fixed-point division: `SC2Fixed.div(fromString("4.9"), fromString("22.4"))` = 895. That 1-LSB speed difference (896 vs 895) made every walk step slightly larger, covering the same distance in 1 fewer loop. DEPOSIT_DURATION=2 was compensating for this — an artificial 2-loop pause that happened to make the cycle match 105.

**What changed:**

| Component | Before | After |
|-----------|--------|-------|
| `currentSpeed` type | `double` | `int` (SC2Fixed) |
| Accel step value | 896 fp (double) | 895 fp (SC2Fixed.div) |
| `DEPOSIT_DURATION_LOOPS` | 2 (compensation constant) | 0 (SC2 proven instantaneous) |
| `useFixedPoint` flag | conditional (`if (useFixedPoint)`) | removed — truncation unconditional |
| `discreteStopDist` | double arithmetic | SC2Fixed arithmetic |
| Direction normalization | `double dx/dist` | `SC2Fixed.div(dxFp, distFp)` |
| Distance computation | `float Math.sqrt` | `SC2Math.sqrt` (integer binary) |
| Position storage | `float` only (Point2d) | `int posXFp, posYFp` fields + float sync |
| Cycle time | 105 (with DEPOSIT=2 compensation) | 105 (no compensation, DEPOSIT=0) |
| Walk step count | 24 (1 short) | 25 (matches SC2) |

### 4. SC2Fixed and SC2Math classes

`SC2Fixed` — 20.12 fixed-point arithmetic matching SC2's Galaxy script engine:
- `fromString(String)` — parses via BigDecimal, truncates toward zero. No `fromDouble` for constants.
- `fromFloat`/`fromDouble` — boundary converters only, for values already in the fixed-point pipeline
- `mul(a, b)` → `(int)(((long)a * b) / 4096)` — `/` not `>>` for correct negative truncation
- `div(a, b)` → `(int)(((long)a * 4096) / b)`
- `sqrt` delegates to `SC2Math.sqrt`

`SC2Math` — deterministic integer-only math (no IEEE 754 anywhere):
- `sqrt` — binary digit-by-digit on 64-bit long, bit-exact across platforms
- `sin`/`cos` — minimax polynomial fallback (NOT bit-identical to SC2 yet — needs LUT)
- `atan2` — polynomial approximation with octant reduction

12 TDD tests verify: `fromString` exact parsing, truncation direction for negatives, `mul`/`div` precision, `sqrt` correctness, overflow wrapping, probe speed from XML, accel step = 895 not 896.

### 5. SC2PhysicsVerificationTest — 16 tests proving SC2 physics

Every test loads SC2 recording data, extracts the SC2 value, runs the EM with identical geometry, asserts match:

| Test | SC2 value | EM value | Status |
|------|-----------|----------|--------|
| Cycle = 105 loops | 105 | 105 | PASS |
| Dock stationarity = 46 loops | 46 | 46 (24+22) | PASS |
| Post-pickup = 8 loops | 8 | 8 | PASS |
| Walk to patch = 25 loops | 25 | 25 | PASS |
| Walk to base = 26 loops | 26 | 26 | PASS |
| Dock position (Minkowski) | (124.927, 43.354) | (124.927, 43.375) | 0.021u delta |
| No dock-face splitting | spread < 0.3u | 0.000u | PASS |
| Deposit = 0 loops | 0 | 0 | PASS |
| Departure speed | 0.4278 u/s | 0.4333 u/s | 1 LSB delta |
| Movement deltas are 1/4096 | all integer | all integer | PASS |
| Step 0 delta = (6,-78) | (6,-78) | (6,-78) | PASS |
| Steps 1-24 deltas | exact integers | 1-2 LSB drift | FAIL |

### 6. Sin LUT extraction — approach proven, blocked by SC2 installation

**4 attempts, each failure led to the next approach:**

1. **SC2 Editor GUI** — version conflict with sideloaded Base96883 engine. Editor wouldn't launch.
2. **MPQ injection** (modify existing TorchesAIE) — StormLib didn't update MPQ v3 hash/block tables correctly. File wrote but couldn't be read back.
3. **MPQ creation** (new archive, copy essential files, add Galaxy script) — Map loaded in SC2. Galaxy script didn't execute because binary `Triggers` file (copied from original) overrides the Galaxy source — SC2 runs pre-compiled triggers, ignores modified source.
4. **MPQ without binary Triggers** — Excluded `Triggers` file. SC2 compiled `MapScript.galaxy` at runtime (PROVEN — melee init triggers fired, probes spawned). But `BankLoad`/`BankSave` silently failed because headless s2client has no authenticated player profile.

**Working approach (attempt 5, infrastructure ready):**
- Galaxy script creates units at positions encoding sin values: `UnitCreate(1, "Probe", 0, 1, Point(angle, Sin(angle)), 0.0)`
- Java reads positions from `ObservationRaw`: `Math.round(unit.getPos().getY() * 4096)` = exact SC2 sin value
- No banks needed. 91 values (0°–90°) in a single game session.
- **Blocked:** sideloaded SC2 (Base96883) reports "damaged installation." Needs repair/re-download.

**Infrastructure ready:**
- `SinTableExtractorTest.java` — connects to SC2, creates game with SinExtract map, reads unit positions
- `SC2SinLUT.java` — loads table from `sc2-sin-lut.csv`, `SC2Math.sin()` uses LUT when available
- `SC2SinLUTConverter.java` — converts bank XML to CSV (for bank approach if editor becomes available)
- `docs/sc2-sin-lut-extractor.galaxy` — Galaxy script for both bank and unit-position approaches
- `/tmp/mpq_create` — C tool using StormLib to create SC2Map without binary Triggers

## What is NOT done

### Per-loop walk delta precision (1-2 LSB drift on steps 1-24)

Step 0 matches SC2 exactly: `(6,-78)`. Steps 1+ drift by 1-2 fp units per step. Root cause: `rectEdgePoint` computes the dock target position in `double`, placing it 86 fp units (0.021u) from SC2's exact position in Y. The EM walks toward a slightly wrong target, so direction normalization produces different (moveX, moveY) on every step.

**Fix:** Migrate `rectEdgePoint` and `depositEdgePoint` to SC2Fixed arithmetic. Same pattern as the `currentSpeed` migration — convert the internal math from double to SC2Fixed.div/SC2Fixed.mul. The per-loop delta test (`perLoopWalkDeltas_sc2AndEm`) is the specification: when all 25 deltas match SC2's exact values, the fix is complete.

### Sin LUT from SC2

1. Repair sideloaded SC2 at `~/.quarkmind/sc2-96883/` (re-download Base96883 if needed)
2. Launch: `~/.quarkmind/sc2-96883/Versions/Base96883/SC2.app/Contents/MacOS/SC2 -listen 127.0.0.1 -port 8170 -displayMode 0`
3. Run: `mvn test -pl quarkmind-sc2 -Psc2 -Dtest="SinTableExtractorTest#extractSinCosTable" -Dstarcraft.sc2.port=8170 -Dstarcraft.sc2.skip-launch=true`
4. Output: `src/test/resources/sc2-sin-cos-exact.csv`
5. `SC2Math.sin()` automatically switches to LUT when file is present

### Full SC2Fixed migration (remaining doubles)

Fields still using `double` that should be `int` (SC2Fixed):
- `rectEdgePoint` / `depositEdgePoint` — dock and deposit position computation
- Position stored as `Point2d(float, float)` — should be `int posXFp, posYFp` (fields added, partially wired)
- Speed constants in `WorkerSimulation` (deposit speed initializers) — partially migrated

## Key files

| File | What |
|------|------|
| `SC2PhysicsVerificationTest.java` | 16 tests — the regression firewall |
| `SC2FixedTest.java` | 12 tests for fixed-point arithmetic |
| `SC2Fixed.java` | 20.12 fixed-point: fromString, mul, div, sqrt |
| `SC2Math.java` | Integer-only sqrt, sin/cos/atan2 (polynomial fallback) |
| `SC2SinLUT.java` | LUT loader (empty until SC2 extraction) |
| `SinTableExtractorTest.java` | Extracts sin/cos from SC2 via unit positions |
| `DockFaceCalibrationTest.java` | Gates 1-5: cycle, dock, face splitting |
| `SimulatedWorker.java` | `currentSpeed` is `int`, `posXFp`/`posYFp` fields, SC2Fixed movement |
| `application.properties` | `APPROACH_ANIMATION=24`, `DEPOSIT_DURATION=0` |
| `docs/sc2-sin-lut-extractor.galaxy` | Galaxy script for sin LUT extraction |

## Dead ends — do NOT revisit

1-6. See git history (prior sessions).
7. **Dock-face splitting** — SC2 has no facing direction. Workers dock at the Minkowski intersection of their approach line. Disproven by SC2 24-worker recording (spread < 0.3u on 4 patches). Tests `noDockFaceSplitting_sc2` and `noDockFaceSplitting_em` lock this.
8. **Departure speed gap** — SC2 and EM both produce ~0.43 u/s (2 accel steps) on the first walk step after deposit. Not the cause of walk delta differences. The cause is the dock target position (rectEdgePoint double vs SC2 fixed-point).
9. **DEPOSIT_DURATION=2** — was a compensation constant, not a measured SC2 value. SC2 deposit is instantaneous (5 deposits verified, worker moves 0.019u on the loop after dropping cargo). The 2-loop value compensated for the double→fp speed gap (896 vs 895). Now DEPOSIT=0 with correct SC2Fixed speed.
10. **Sin LUT via SC2 banks** — headless s2client has no authenticated player profile. BankLoad/BankSave silently fail. Use unit-position-encoding instead.
11. **MPQ injection via StormLib on existing maps** — StormLib doesn't correctly update MPQ v3 hash/block tables when replacing files. Create a new MPQ v1 from scratch instead.
12. **Binary Triggers file** — must be EXCLUDED from custom SC2Maps for Galaxy source to compile at runtime. Including it makes SC2 run the pre-compiled triggers, ignoring any changes to MapScript.galaxy.
