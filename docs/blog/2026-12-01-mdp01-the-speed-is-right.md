---
layout: post
title: "The Speed Is Right, the Path Is Wrong"
date: 2026-12-01
entry_type: note
subtype: diary
projects: [casehubio/quarkmind]
tags: [physics, calibration, sc2, d13]
series: issue-629-full-unit-physics-sim
---

# The Speed Is Right, the Path Is Wrong

Continuing the [unified physics engine](2026-11-30-mdp02-one-physics-loop.md) work — we had the physics loop running but no way to know if it matched real SC2. The D13 calibration gate requires P95 ≤ 1.0 tile position error for army a-move scenarios. That means recording from the actual SC2 client and comparing tick by tick.

## The first number was 125 tiles

I pointed the new `ArmyPositionHarness` at oracle replays — bot vs bot games with tracker-driven production intents and replay movement orders. P95 came back at 125 tiles. The stalker was barely moving.

Three bugs stacked on top of each other:

The physics engine wasn't even running. `EmulatedGame.tick()` gates on `physicsEngine != null`, and nobody called `enablePhysicsEngine()`. The old movement path uses a hardcoded speed of 0.5 tiles per tick — I'd been measuring that, not the physics engine. Once enabled, P95 dropped from 125 to 45 tiles.

Army units were spawning at their training building's centre point — inside the building's collision zone. Every sub-loop, the collision resolver pushed the unit back, negating most forward movement. Offset by circumradius + unit radius + 0.5 clearance fixed it.

`PhysicsUnit.setWaypoints()` was resetting `currentSpeed` to zero. With movement orders arriving every 1-2 ticks, the unit never reached max speed. SC2 doesn't reset speed on new orders — units redirect at their current velocity.

## Recording from real SC2

Oracle replays weren't the right comparison data. Bot-vs-bot games have complex micro, combat engagement, and retreats — none of which the EM simulates. The D13 spec says "a-move scenarios," which means controlled tests.

I added two new playbook actions: `spawn` (uses SC2's DebugCreateUnit to place army units at a position) and `move` (sends an ATTACK command to a target). Three playbooks — Stalker, Marine, Zergling — each spawning a squad and a-moving 40 tiles across the map. The adapter kills all enemy units every tick via the debug API, so there's no combat interference.

The SC2 baselines recorded cleanly. Three Stalkers spawn at (30, 60), start moving at tick 5, reach (70, 60) by tick 16. Roughly 3.6 tiles per tick at steady state — matching the expected `4.13 × 22/22.4 = 4.056` tiles per tick with some acceleration ramp-up.

## What the numbers say

![Dual-run calibration architecture](images/2026-12-01-dual-run-calibration.svg)

The dual-run comparison runs the same playbook in EmulatedGame (with the physics engine) and compares per-tick centroids against the SC2 baseline.

| Race | P50 | P95 | Max |
|------|-----|-----|-----|
| Stalker | 1.05 | 3.60 | 4.37 |
| Zergling | 1.17 | 4.29 | 4.93 |
| Marine | 1.40 | 4.93 | 5.55 |

The P95 is 3.6-4.9 tiles. But the error isn't from speed — it's from path. SC2's flow-field pathfinder curves south around terrain features on TorchesAIE. The EM uses flat terrain and moves in a straight line. During the traverse, the two paths diverge by 3-5 tiles. After arrival, they converge: the P50 (dominated by post-arrival ticks) is 1.0-1.4 tiles.

I tried loading TorchesAIE terrain and enabling A* pathfinding in the EM. It made things worse — Stalker P95 jumped to 26 tiles. Our A* pathfinder takes significantly different routes from SC2's flow-field algorithm on the same grid. That's a separate accuracy problem.

## The speed is right

The physics engine moves army units at the correct SC2 speed. Six unit types (Stalker, Zealot, Marine, Zergling, Roach, Hydralisk) all reach their targets within expected tick counts in synthetic tests. The per-tick speed at steady state matches `SC2Data.unitSpeed()` to within 0.5 tiles.

The gap is the path, not the physics. A flow-field pathfinder that matches SC2's routing is a separate piece of work — and one that matters for game-level accuracy, not just calibration.
