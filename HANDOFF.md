# Handoff — issue-827-discrete-decel-oscilla

## Branch state

On `issue-827-discrete-decel-oscilla`. Three issues completed on this branch (#827, #789, #825), all waiting for `work end` to land. Active item is #828 (return-leg empiricalShape undershoot at 2.0 w/p), not yet started. Three pre-existing test failures: ArmyPathAroundBuildingTest, EmulatedGameTest.incompleteBuildingDoesNotBlockMovement, ArmyPositionDualRunTest.zealotNavMeshTorchesAIE.

## What was built this session

1. **#789 — Return-leg walker steering.** Extended `applyApproachSteering()` to steer RETURNING_MINERALS workers. Repulsion sources: all mineral workers at the same base. K_return=0.02 calibrated against SC2 profiler data: +0.21u at 3.0 w/p (SC2 +0.19u), +0.40u at 4.5 w/p (SC2 +0.37u). Added `walkToBaseAccum` accumulator and `onWalkToBaseComplete` listener callback.

2. **#825 — Baseline walk distance fix.** MINERAL_PATCH_RADIUS increased from 1.0 to 1.5. Workers start mining animation ~0.5u before the physical patch edge. Walk distance at 1.0 w/p dropped from 3.44u to 3.00u (+2.7% vs SC2's 2.92u). CLOSE_PATCH_DISTANCE adjusted 6.7→7.0 and application.properties synced.

3. **Review fixes.** Config defaults synchronised (PhysicsConfig, application.properties). Two new tests: walkToBaseComplete fires, return steering zero-deflection at 1.0 w/p.

## Issues filed

- **#828** — Return-leg empiricalShape function undershoots at 2.0 w/p (S/Med)
- **#829** — Revalidate approach steering K after MINERAL_PATCH_RADIUS change (S/Low)
- **#781** — Closed as obsolete (replaced by #784 physics-based geyser entry)
- Comment on **#826** — reroute cascade worsened from +46% to +89% after radius change

## Key decisions

- MINERAL_PATCH_RADIUS=1.5 is the mining interaction distance, not the physical patch half-width. Calibrated from real TorchesAIE positions: edge-to-edge walk = 2.97u vs SC2 2.92u.
- Return-leg K_return may need recalibration after the radius change — filed as #829.
- empiricalShape is shared between approach and return steering. The return-leg extension shape is monotonically increasing (not peak-at-3.0 like approach). Refinement is #828.

## Queue state

Done items waiting for landing: #827, #789, #825.
Active (not started): #828 — Return-leg empiricalShape undershoot at 2.0 w/p.
Queue order: #828 → #829 → #826 → #782.

## Important for next session

- **Re-verify return steering calibration** after the MINERAL_PATCH_RADIUS change. The K_return=0.02 was calibrated at R=1.0, then R was changed to 1.5. The diagnostic at the new radius showed correct walk distances, but the return-leg walk distance diagnostic should be re-run to confirm.
- The 4.5 w/p reroute cascade (#826) got worse (+46%→+89%) because shorter baseline walks leave more cycles for the cascade to compound. This is the remaining large gap.
