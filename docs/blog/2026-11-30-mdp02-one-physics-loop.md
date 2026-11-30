---
layout: post
title: "One Physics Loop to Rule Them All"
date: 2026-11-30
entry_type: note
subtype: diary
projects: [casehubio/quarkmind]
tags: [physics, emulation, sc2, architecture]
series: issue-629-full-unit-physics-sim
---

# One Physics Loop to Rule Them All

SC2 runs one physics simulation for every unit on the map. Workers, Marines, Ultralisks — they all step through the same per-loop pipeline: accelerate, move, collide, repeat. Twenty-two times per game tick, every unit participates in the same collision space.

The EmulatedGame had two separate systems. Workers got the full treatment — per-loop kinematic movement with acceleration, flow-field steering, pairwise collision. Two hundred issues of calibration work went into making worker mineral delivery match SC2 tick-for-tick. Army units got something else entirely: one step per tick, constant speed 0.5, no acceleration, no unit-unit collision. A Marine walking through a mineral line passed through workers like a ghost.

![Before and after — two movement systems become one](images/physics-before-after.svg)

The gap was clear. The fix was not.

## The calibration trap

The obvious approach — extract a `PhysicsEngine` and have everything use it — runs straight into 200+ issues of worker calibration. Worker physics is calibrated against dual-run SC2 baselines. Every constant (acceleration 4.9 u/s², arrival threshold 0.17 tiles, collision radius 0.75) was measured from real SC2 recordings. Touching any of it risks regression.

I decided on full delegation — the PhysicsEngine would own movement, acceleration, collision, and steering for all entity types. WorkerSimulation becomes a pure state machine. The safety net: dual-run calibration baselines already exist, recorded from controlled SC2 sessions. If the refactored code produces different results, the baselines catch it immediately.

But full delegation in one shot would be reckless. Three phases, each gated by calibration:

1. **Army kinematic movement** — army units gain acceleration, per-unit-type speeds, and collision. Workers unchanged. All existing baselines must pass.
2. **Cross-entity collision** — workers and army collide with each other and with buildings.
3. **Worker movement extraction** — WorkerSimulation delegates movement to PhysicsEngine, keeping only the state machine.

This entry covers Phase 1.

## PhysicsBody — one interface for everything

The engine needs to treat workers, army units, and buildings uniformly. `PhysicsBody` is the abstraction:

```java
public interface PhysicsBody {
    Point2d position();
    void setPosition(Point2d position);
    double collisionRadius();
    double maxSpeed();
    double acceleration();
    // ...
    boolean isStatic();
}
```

Three implementations: `SimulatedWorker` (already mutable — natural fit), `PhysicsUnit` (mutable adapter for immutable `Unit` records), and `StaticBody` (buildings — collision target only, no-op movement). The engine doesn't know what it's moving. It just reads speed, applies acceleration, resolves collisions.

The interesting constraint: `Unit` is an immutable record. Every tick, army unit positions are reconstructed as new `Unit` instances from `PhysicsUnit` state. `PhysicsUnit` persists across ticks to maintain kinematic state — without persistence, a Marine would re-accelerate from rest every tick, moving at ~65% of its correct speed.

## Per-unit-type speeds from SC2Data

Army units previously shared a single hardcoded `unitSpeed = 0.5`. SC2Data already had 28 unit speeds (Zealot 3.15, Stalker 4.13, Ultralisk 4.13 tiles/sec), but nothing consumed them for movement. `PhysicsUnit` reads speed directly from SC2Data per unit type.

Collision radii were new — 17 entries from the SC2 data editor, ranging from 0.375 (Marine, Zergling) to 1.0 (Ultralisk). These feed the CollisionGrid for spatial partitioning.

## The opt-in pattern

Here's where the design decision matters most. The PhysicsEngine changes army movement from instant-velocity to kinematic acceleration. Every existing test that expects a unit to move a fixed distance per tick would break — 20 of 128 EmulatedGameTest cases failed on the first attempt.

The fix: `enablePhysicsEngine()` as an explicit opt-in. Production paths (EmulatedEngine, EmulatedSC2Server) call it. Existing tests use the old `moveFriendlyUnits()` path by default. Zero regression. The old path stays until Phase 3, when workers move to the engine and the entire old path can be removed.

## What it looks like

The tick sequence went from:

```
workerSimulation.tick()     ← workers (22 loops)
moveFriendlyUnits()         ← army (1 step)
moveEnemyUnits()            ← enemy (1 step)
resolveCombat()
```

To:

```
workerSimulation.tick()     ← workers (unchanged)
physicsEngine.stepAllLoops()← army (22 loops, kinematic)
resolveCombat()
```

Both friendly and enemy army units participate in a single `stepAllLoops()` call. The `LoopCallback` fires between movement and collision on each loop — the army callback manages A* waypoints and arrival detection.

CollisionGrid uses uniform spatial hashing (cell size = 2.0 tiles, covering the largest collision diameter). O(N) amortized pair detection with deterministic creation-time ordering — matching SC2's processing order for reproducible collision resolution. Proportional pushback pushes overlapping pairs apart by half the overlap distance, iterated twice per loop.

## The numbers

4503 ticks/sec on the benchmark (target >1000). All 52 DualRunCalibrationTest baselines green. All 19 playbooks green. 3503 existing tests pass unchanged.

The PhysicsEngine is running. Army units accelerate, decelerate, and collide for the first time. Workers don't notice. That's the point — when Phase 3 moves workers into the same engine, the pipeline is already proven.
