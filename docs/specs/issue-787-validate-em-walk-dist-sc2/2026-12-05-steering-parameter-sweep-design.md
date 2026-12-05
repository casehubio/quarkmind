# Steering Parameter Sweep — #787

## Problem

The #786 per-loop walk distance instrumentation revealed that EM walk-to-patch distances at 1.5 and 2.0 w/p are 50% and 98% too long respectively. The steering model (#769) was calibrated against economy impact, not walk distances directly. Now that walk distances are instrumented, we can calibrate directly.

| w/p | SC2 (u) | EM (u) | Error |
|-----|---------|--------|-------|
| 1.5 | 2.99 | 4.47 | +50% |
| 2.0 | 3.48 | 6.89 | +98% |

## Scope

1.5–2.0 w/p only. The 1.0 w/p error is a geometry issue (#825, steering is off). The 3.0+ w/p error is an architectural reroute cascade (#826). Neither is addressable by parameter tuning.

## Design

### Sweep test

Add a `@Tag("diagnostic")` method `steeringParameterSweep` to `WalkDistanceInstrumentationTest`. The sweep:

1. Iterates K_base over [0.1, 0.2, 0.3, 0.5, 0.75, 1.0, 1.25, 1.5]
2. Iterates R over [2.0, 3.0, 4.0, 5.0, 6.0]
3. For each (K, R) pair:
   - Sets `SimulatedWorker.STEERING_FORCE_CONSTANT = K`
   - Sets `SimulatedWorker.STEERING_INTERACTION_RADIUS = R`
   - Runs `meanWalkDistance(12)` (1.5 w/p) and `meanWalkDistance(16)` (2.0 w/p)
   - Records walk distances and error vs SC2 targets
4. Restores defaults via `SimulatedWorker.configure(PhysicsConfigLoader.load())`
5. Prints ranked results: best (K, R) pairs by combined error at 1.5 and 2.0 w/p
6. Also prints walk distance at 8w (1.0 w/p) for the top candidates — must remain unchanged (steering off)

### Success criteria

- Walk distance at 1.5 w/p within ±10% of 2.99u (2.69–3.29u)
- Walk distance at 2.0 w/p within ±10% of 3.48u (3.13–3.83u)
- Walk distance at 1.0 w/p unchanged from baseline (steering not active)
- Economy impact at 1.0, 1.5, 2.0 w/p has not regressed vs current

### Deliverables

1. Diagnostic sweep test with results printed
2. Updated `PhysicsConfig.Steering` defaults if sweep finds viable parameters
3. Updated `docs/sc2-physics-constants.md` with new calibrated values
4. If no (K, R) pair matches both saturations: document finding, file issue for `empiricalShape()` recalibration

## References

- `WalkDistanceInstrumentationTest.java` — existing instrumentation and SC2 targets
- `WorkerSimulation.java:758-854` — `applyApproachSteering()` implementation
- `WorkerSimulation.java:202-208` — `empiricalShape()` curve
- `PhysicsConfig.java:128-143` — Steering config interface
- `SimulatedWorker.java:26-27,78-79` — mutable static fields for K and R
- `docs/sc2-physics-constants.md:266-310` — SC2 profiler walk distance data and steering model docs
