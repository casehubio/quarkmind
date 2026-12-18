# Handoff — quarkmind

**Branch:** `issue-876-phase-offset-switch-rate`. Last updated 2026-12-18.

**Read first:** `docs/sc2-physics-constants.md` §0, §Fixed-Point. Then this HANDOFF.

## Session discipline — MANDATORY

1. **TDD everything.** Write test proving SC2 behavior first. Then assert EM matches. No untested hypotheses.
2. **SC2Fixed for all math.** No doubles in movement/position arithmetic. SC2 uses 20.12 fixed-point.
3. **1 worker, 1 thing.** Each test isolates exactly what it proves. Never run the full suite mid-work.
4. **Never re-derive.** If the physics doc or SC2PhysicsVerificationTest proves it, accept it.

## What was done this session

### Dock-face splitting: disproven and locked

Hypothesis from prior sessions: "SC2 splits workers across dock faces." WRONG. SC2 has no facing direction — dock position is just the Minkowski intersection of the approach line with the patch outline (rectEdgePoint). The EM already computes this correctly.

**Tests that prevent re-derivation:**
- `noDockFaceSplitting_sc2` — 24-worker SC2 recording, 4 patches tested, spread < 0.3u
- `noDockFaceSplitting_em` — 3 workers on same patch, spread = 0.000u

### Fixed-point precision migration (the real fix)

| Change | Before | After |
|--------|--------|-------|
| `APPROACH_ANIMATION_LOOPS` | 23 | 24 (SC2 measured: 46-loop dock stationarity) |
| `currentSpeed` field type | `double` (896 fp) | `int` (895 fp, SC2Fixed) |
| `DEPOSIT_DURATION_LOOPS` | 2 (compensation) | 0 (SC2 proven instantaneous) |
| `useFixedPoint` flag | conditional | removed — truncation unconditional |
| Movement arithmetic | mixed double/float/int | SC2Fixed.div, SC2Fixed.mul, SC2Math.sqrt |
| Cycle time | 105 (with compensation) | 105 (no compensation) |

### SC2Fixed and SC2Math classes (new)

- `SC2Fixed` — 20.12 fixed-point: `fromString` (BigDecimal, no double), `mul`/`div` (truncate toward zero via `/SCALE` not `>>SHIFT`), `sqrt` delegates to SC2Math
- `SC2Math` — integer-only binary sqrt, minimax polynomial sin/cos/atan2 (fallback until LUT extracted)
- `SC2SinLUT` — loader infrastructure for exact SC2 sin table (empty, needs SC2 extraction)
- 12 TDD tests for SC2Fixed arithmetic

### SC2PhysicsVerificationTest — 16 tests

Every SC2 physics fact proven from recordings, EM asserted to match:
- Cycle = 105, dock stationarity = 46, post-pickup = 8, walks = 25+26
- Dock position = Minkowski intersection, no face splitting
- Deposit = 0 (instantaneous), departure speed matches
- Per-loop walk deltas: step 0 exact (6,-78), steps 1+ have 1-2 LSB drift

### Sin LUT extraction: approach proven, blocked by SC2 installation

- **What works:** Galaxy scripts compile when binary `Triggers` file is excluded from SC2Map. Unit-position-encoding: Galaxy creates units at (angle, sin(angle)), Java reads from ObservationRaw.
- **What's blocked:** Sideloaded SC2 (Base96883) reports "damaged installation." Needs repair.
- **Infrastructure ready:** `SinTableExtractorTest`, `SC2SinLUTConverter`, `SC2SinLUT` loader.

## What is NOT done

### Per-loop walk delta precision (1-2 LSB drift on steps 1-24)

Step 0 matches SC2 exactly: `(6,-78)`. Steps 1+ drift by 1-2 fp units because `rectEdgePoint` computes the dock position in `double`, placing it 86 fp units from SC2's value. The EM walks toward a slightly wrong target.

**Fix:** Migrate `rectEdgePoint` and `depositEdgePoint` to SC2Fixed arithmetic. Same pattern as `currentSpeed` migration.

### Sin LUT from SC2

Repair sideloaded SC2, then run `SinTableExtractorTest`. The Galaxy script creates Probes at `(angle, Sin(angle))` — Java reads positions via `ObservationRaw`. ~91 values in 1 game session.

## Key files

- `SC2PhysicsVerificationTest.java` — 16 tests, the regression firewall
- `SC2FixedTest.java` — 12 tests for fixed-point arithmetic
- `SC2Fixed.java` / `SC2Math.java` — fixed-point arithmetic + integer-only math
- `SC2SinLUT.java` / `SinTableExtractorTest.java` — LUT infrastructure
- `DockFaceCalibrationTest.java` — gates 1-5 (cycle, dock, face splitting)
- `docs/sc2-sin-lut-extractor.galaxy` — Galaxy script for LUT extraction
- `SimulatedWorker.java` — `currentSpeed` is now `int`, movement uses SC2Fixed
- `application.properties` — `APPROACH_ANIMATION=24`, `DEPOSIT_DURATION=0`

## Dead ends — do NOT revisit

1-6. See git history (prior sessions).
7. **Dock-face splitting** — SC2 has no facing direction. Workers dock at the Minkowski intersection of their approach line. Disproven by SC2 24-worker recording (spread < 0.3u). Tests lock this.
8. **Departure speed gap** — SC2 and EM both produce ~0.43 u/s (2 accel steps). Not the cause of walk delta differences.
