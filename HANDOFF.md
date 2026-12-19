# Handoff — quarkmind

**Branch:** `issue-876-phase-offset-switch-rate`. Last updated 2026-12-19 (session 3).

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

### 6. Sin LUT extraction — DONE

91 exact SC2 fixed-point sin/cos values (0°–90°) extracted from SC2's Galaxy Sin()/Cos() via unit-position encoding.

**Three issues fixed during extraction:**
1. **mpq_create only copied 15 of 192 files** → SC2 crashed on game init. Built `mpq_clone` (`/tmp/mpq_clone`) that copies ALL files from source map except binary `Triggers`, then replaces `MapScript.galaxy`.
2. **TorchesAIE terrain displaced units** → switched to Flat128.SC2Map (completely flat terrain).
3. **Probe-zealot collision** at same x when sin(α) ≈ cos(α) → separated probes (y=60+sin) and zealots (y=90+cos) to different Y bands.

**Result:** `sc2-sin-cos-exact.csv` in both `src/test/resources/` and `src/main/resources/`. `SC2SinLUT` loads it on classpath; `SC2Math.sin()/cos()` uses LUT automatically. Integer-degree lookups are exact; sub-degree angles use linear interpolation.

**SC2 sideloaded install works fine** — previous "damaged" error was caused by the incomplete map, not the installation.

**To re-extract** (if needed):
1. Launch: `SC2PATH=~/.quarkmind/sc2-96883 ~/.quarkmind/sc2-96883/Versions/Base96883/SC2.app/Contents/MacOS/SC2 -listen 127.0.0.1 -port 8170 -displayMode 0`
2. Build map: `/tmp/mpq_clone "/Applications/StarCraft II/Maps/Melee/Flat128.SC2Map" ~/.quarkmind/maps/SinExtract.SC2Map /tmp/sin_extract_positions.galaxy`
3. Run: `mvn test -pl quarkmind-sc2 -Psc2 -Dtest="SinTableExtractorTest#extractSinCosTable" -Dstarcraft.sc2.port=8170 -Dstarcraft.sc2.skip-launch=true`

## Session 3 — what was done

### 7. MAX_SPEED_FP was zealot speed (3.15), not probe speed (3.94)

`MAX_SPEED_FP = fromString("3.15") = 12902` was a copy-paste bug — 3.15 is the zealot speed. SC2Data.unitSpeed(PROBE) = 3.94 → 16138 fp. Fixed to `fromDouble(MAX_SPEED)`.

**Evidence:** SC2 recording shows triangular speed profile: 16 accel steps to peak 630 fp, 10 decel steps. Peak speed = 16 × ACCEL_STEP = 14320 fp > 12902 (old cap). The EM was showing a trapezoidal profile capped at 573 fp.

**Consequence:** Cycle time broke: 105 → 103 loops. The old MAX_SPEED was a compensation constant — capping speed too early happened to give the right total. The deceleration trigger needs investigation.

### 8. SC2Fixed infrastructure for edge points

- `rectEdgePointFp` / `depositEdgePointFp` — pure SC2Fixed arithmetic, no doubles
- `targetXFp` / `targetYFp` fields on SimulatedWorker — avoids float round-trip
- `miningTargetFp` / `returnTargetFp` / `depositTargetFp` — all mineral/deposit callers migrated
- `setTargetWithPathFp` — sets fp target directly
- `moveOneLoop` reads `targetXFp`/`targetYFp` instead of converting from float each loop
- Gas/transfer paths still use old float `setTargetWithPath` — part of #882

### 9. TDD tests for physics constants (5 tests)

- `accelerationStep_sc2` — magnitude increments ~39 fp/step
- `maxSpeed_emNotCappedTooEarly` — SC2 reaches 14320, EM must not cap below
- `decelStepEqualsAccelStep_sc2` — decel decrements match accel within direction artifact
- `dockBoundaryProof_sc2` — dock is first loop inside 0.375u Minkowski boundary
- `depositBoundaryConstraint_sc2` — deposit boundary consistent with R=0.374

### 10. Issue #883 created — TDD proof of all SC2 physics constants

9 constants to verify to exact SC2 fixed-point precision, ordered easiest to hardest. See issue body for the full table.

## What to do NEXT SESSION

**Start with #883 — prove every constant. Do NOT investigate the deceleration trigger or walk deltas until all 9 constants are proven exact.** The deceleration problem may resolve itself once the constants are right. Investigating it now would be re-deriving on top of unproven foundations.

Work through #883's table in order (1→9). Items 1-4 are trivial (SC2 source data). Items 5-7 need recording analysis. Items 8-9 are hardest.

### #881 Per-loop walk delta precision — ACTIVE, NOT FINISHED

24 of 25 deltas still mismatch. Root causes identified:
1. **Deposit position 44 fp off in Y** — from `depositEdgePoint` in double (now has fp version but constants may be wrong)
2. **Dock target 87 fp off in Y** — from `rectEdgePoint` in double with potentially wrong radius
3. **MAX_SPEED was wrong** — fixed, but broke cycle time (105→103)
4. **Deceleration trigger** — `discreteStopDistFp` doesn't match SC2's deceleration timing with correct max speed

**Prerequisite:** #883 — every constant must be proven exact before the deltas can match. Do not touch deceleration until #883 is done.

### #883 TDD proof of all SC2 physics constants

| # | Constant | Status |
|---|---|---|
| 1 | PATCH_HW/HH | SC2 source, TDD test written |
| 2 | NEXUS_HW/HH | SC2 source, TDD test written |
| 3 | ARRIVAL_OUTLINE_RADIUS | SC2 API, TDD test written |
| 4 | DT_FP | Computed, needs TDD |
| 5 | ACCEL_STEP_FP | TDD test written |
| 6 | MAX_SPEED_FP | Fixed, exact fp TBD |
| 7 | DECEL_STEP_FP | TDD test (consistent ±2 fp) |
| 8 | WORKER_DEPOSIT_RADIUS | MEDIUM — range [0.354, 0.408] |
| 9 | NEXUS_CHAMFER | LOW — best fit only |

### #882 Full SC2Fixed migration (remaining doubles)

## Key files

| File | What |
|------|------|
| `SC2PhysicsVerificationTest.java` | 21 tests — the regression firewall (5 new TDD constant proofs) |
| `SC2FixedTest.java` | 12 tests for fixed-point arithmetic |
| `SC2Fixed.java` | 20.12 fixed-point: fromString, mul, div, sqrt |
| `SC2Math.java` | Integer-only sqrt, sin/cos/atan2 (polynomial fallback) |
| `SC2SinLUT.java` | LUT loader — 91 entries from sc2-sin-cos-exact.csv, interpolates sub-degree |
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
13. **Minimal mpq_create (15 files)** — only copying essential terrain/metadata files crashes SC2 on game init. The game needs almost ALL files from the source map (data, attributes, game strings). Use `mpq_clone` which copies everything except Triggers.
14. **TorchesAIE for sin extraction** — terrain features displace ground units from their Galaxy-specified positions. Use Flat128 (completely flat) instead.
16. **MAX_SPEED_FP=3.15 as a "working" value** — was a compensation constant. The 105-loop cycle matched because the wrong speed cap produced the right total by accident. The correct value (3.94) gives 103 loops. The deceleration trigger must be fixed, not the speed.
15. **Probe+Zealot at same x position** — collision displaces both when sin(α) ≈ cos(α). Separate to different Y bands (30+ units apart).
12. **Binary Triggers file** — must be EXCLUDED from custom SC2Maps for Galaxy source to compile at runtime. Including it makes SC2 run the pre-compiled triggers, ignoring any changes to MapScript.galaxy.
