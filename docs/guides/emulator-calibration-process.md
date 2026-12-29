# Emulator Calibration Process

Repeatable divergence → diagnose → fix → validate cycle for EmulatedGame accuracy.

## Overview

The tracker-driven accuracy baseline (`TrackerDrivenAccuracyBaselineTest`) measures how accurately EmulatedGame reproduces real SC2 unit production when given perfect tracker-event inputs. Divergences indicate EmulatedGame physics bugs — the unit WAS produced in the real game but EmulatedGame failed to produce it (or produced extra units).

This page covers unit production only. Worker economy is calibrated against per-loop recordings of real SC2: the rules, hard gates and recording steps are in `docs/sc2-physics-constants.md` §0, the recorder tests in `docs/guides/test-catalog.md`, the per-loop recordings in `docs/sc2-recordings-index.md`, and the per-tick ones in `docs/calibration-catalogue.md`.

## Tools

### ReplayDivergenceScannerTest (`@Tag("report")`)

Scans all oracle replays, reports per-replay per-unit-type deltas at 1/3/5/7min checkpoints. Identifies which replays have the worst divergences for each unit type.

```bash
mvn test -pl quarkmind-sc2 -Preport -Dtest=ReplayDivergenceScannerTest
```

**Output:** Ranked table of divergence entries (replay hash, player, unit type, checkpoint, GT vs Em count, delta). Summary by unit type at 5min.

**Key insight:** Positive deltas (Em > GT) indicate a missed death event or overproduction. Negative deltas (Em < GT) indicate production physics bugs.

### ReplayDivergenceTracerTest (`@Tag("diagnostic")`)

Takes the worst-divergence replay for a configured unit type, re-runs it with an `IntentExecutionListener` to produce a per-tick causal timeline.

```bash
mvn test -pl quarkmind-sc2 -Pdiagnostic -Dtest=ReplayDivergenceTracerTest
```

Configure `TRACE_UNIT_TYPE` in the test to target different unit types. The tracer finds the worst underproduction replay automatically.

**Output:** Intent execution timeline (tick, building tag, success/fail, rejection reason), per-minute GT vs Em comparison, train diagnostics, first divergence tick with surrounding events.

### IntentExecutionListener

Callback interface on EmulatedGame that fires when a TrainIntent is processed or rejected. Captures the resolved building tag and rejection reason. Null-safe — no overhead when no listener is registered.

Rejection reasons: `building_not_found`, `wrong_building_type`, `production_blocked`, `insufficient_resources`, `queue_full`.

## The Cycle

1. **Run the scanner** to identify which unit types and replays have divergences
2. **Configure the tracer** with the target unit type, run it
3. **Read the causal timeline** — find the first divergence tick and the surrounding intent events
4. **Diagnose the root cause** from the rejection reason and building state
5. **Fix the emulator physics** (or TrackerIntentExtractor if the issue is building tag resolution)
6. **Run TrackerDrivenAccuracyBaselineTest** to verify improvement
7. **Run DualRunCalibrationTest and SC2PlaybookCalibrationTest** for regression checks

## What is settled

- **Production the tracker proves skips the economy gates.** A `TrainIntent` or `ResearchIntent` made from tracker events carries `trackerDriven`: SC2 did build the unit, so the emulator does not check whether it could be paid (#485, #490).
- **The tracker's completion loop is used, not one derived from the queue.** `TrainIntent` carries `completionLoop` (#492). When the replay says when something happened, use that; an own model, such as the order of the queue, only fills the gaps. Taking the queue order for a limit of the method was wrong once.
- **A unit that dies in the replay is removed** (`UnitDiedIntent`, #493). Too many units therefore mean a missed death event or a production fault. The accuracy `min(em, gt)` is capped at the replay's number.
- **An intent for a building of another type waits, it is not dropped** (#485).
- **Train times:** 21 come from 118 oracle replays (v4.9.3) and 4 from morphs in replays; 30 units still have the placeholder 672 (#918). A value from replays is not proven: Marine (554) and Marauder (781) contradict SC2's own data (400 and 480), because the test looks only near the time it expects (physics doc §9).

## Where it stands

Not at 100%, and `TrackerDrivenAccuracyBaselineTest` is red. Measured 2026-12-25: 97.8% (4934 of 5045 units at 5 min; the test asks for more than 99%) on 199 of 236 player runs. The other 37 runs stop because the NavMesh triangulation throws ("Unable to find a convex corner", #917); the test counts them and fails on them. Of the 111 missing units 96 are SCVs and 14 Probes. Not measured again since SC2's path finder came into the game code (#916).

## Protocol

Per `calibration-milestones-are-waypoints`: accuracy targets are waypoints, not destinations. When a target is reached (or diminishing returns are hit), assess what the data revealed and replan — don't declare victory.
