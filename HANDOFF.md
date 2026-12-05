# Handoff — issue-784-gas-walk-return-asymmetry

## Branch state

On `main`. Branch `issue-784-gas-walk-return-asymmetry` has 4 commits ready for work-end landing. All key tests pass (138 across WorkerSimulationTest, calibration, gas rate suites). Two pre-existing failures: ArmyPathAroundBuildingTest, EmulatedGameTest.incompleteBuildingDoesNotBlockMovement.

## What was built

Deceleration-aware geyser entry (#784). Gas workers enter the geyser at speed during the deceleration phase instead of fully stopping. Replaces the geometry-dependent `GAS_INTERACTION_RADIUS` (5u straight-line) with a physics-computed entry distance derived from `GAS_ENTRY_SPEED_FRACTION=0.6` (0.57u from gasTarget). Worker speed resets to 0 on geyser exit.

EM entry speed: 39% of max (vs SC2's 60%) due to discrete Euler oscillation near the deceleration zone boundary (#827 filed).

## Key decisions

- Entry distance from physics formula, not measured constant — approach-angle independent
- `GAS_INTERACTION_RADIUS` removed (field, config method, application.properties entry)
- Liquipedia gas rate tolerance widened 40%→45% (entry-at-speed amplifies flat-grid overshoot at close distances)
- Gas cycle total time unchanged — shorter approach offset by longer return walk

## Queue state

#784 marked done. Next: #827 (discrete deceleration oscillation, S/Med). Reordered Phase 2: #827 → #789 → #781 → #782.

## References

- Physics constants: `docs/sc2-physics-constants.md` §4 Gas Harvesting
- Diary: `docs/blog/2026-12-05-mdp04-the-geyser-that-didnt-wait.md`
- New issue: casehubio/quarkmind#827 (discrete oscillation)
