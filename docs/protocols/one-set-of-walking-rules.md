---
id: PP-20261224-7e9545
title: "Workers walk by one set of rules, and every way of running the emulator is tested against SC2"
type: rule
scope: repo
applies_to: "quarkmind-sc2 emulated: SimulatedWorker, WorkerSimulation, PhysicsEngine, EmulatedGame"
severity: critical
refs:
  - docs/sc2-worker-ladder.md
  - docs/sc2-physics-constants.md
  - docs/sc2-path-finder.md
violation_hint: 'A second method that computes a step, a target or a stop for a worker; or a walk change checked only in WorkerSimulation alone; or a test with its own table of patch and nexus places or its own outline sizes'
created: 2026-12-24
---

There is one place that knows how a worker takes a step. Nothing copies it, and nothing switches between two versions. A change of target, outline or step is checked in every set-up the emulator runs in: worker code alone, with map terrain, and with the physics engine on. `OneWorkerEverySetUpTest` and `GameStartTest` do that against SC2's recordings.

**Tests copy nothing either.** A test that replays a recorded walk lets the game set the worker off (`WorkerSimulation.setOff`): target, outline and path are the game's. A table of places in a test may say which patch a recording means, never where a walk leads or ends. When nothing turns red after a rule is broken on purpose, first ask whether the test looks at the game at all, before writing down that the recordings do not tell (#914: moved by 1 fp, a patch turned nothing red, although 20 brakings and 22 ends of recorded walks were wrong with it).

**Not followed yet (2026-12-29, #933):** `BrakeDecisionTest` (own places and own outline sizes) and `PatchToPatchWalkTest` (own places). `RecordedWalkReplayTest` holds the same rules without a copy.

Why: on 2026-12-23 the walk was exact on 3573 of 3573 loops in the first set-up and on 1 of 3573 in the last, because the engine held an older copy and no test compared it with SC2. Rung 1m (#897) removed that copy on 2026-12-24; all set-ups are exact since. The numbers of 2026-12-23 come from recordings with a live enemy; since 2026-12-28 the tests read recordings without one, `noenemy/one-worker-p*` (8 patches, both bases) and `noenemy/start-12w-*`.
