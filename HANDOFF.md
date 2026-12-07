# Handoff — quarkmind

## Branch state

On `issue-826-reroute-cascade-high-saturation`. 21 commits ahead of main. All committed, nothing staged.

## What was built this session

**#826 — Remove worker collision model: DONE. #831 — SC2 auto-mining patch selection: CREATED.**

### Steering model removed (production + tests)

- Removed `applyApproachSteering()` (209 lines), `empiricalShape()`, `returnShape()`, `markActiveMinersAsObstacles()`, K/R/COLLISION_SPEED_FACTOR constants, `cumulativeDeflection` field, worker-worker collision resolution — 307 lines production, 714 lines tests
- Removed steering config from `PhysicsConfig.Steering` (kept `rerouteThresholdLoops`, `approachAnimationLoops`)
- Removed steering properties from `application.properties`
- Deleted `SteeringForceSweepTest.java` entirely
- Production compiles and 10/12 walk distance tests pass (2 fail on expected walk extension that steering was providing)

### SC2 experiments — 5 recordings from real SC2

1. **4w profiler** (`mineral-4w-run1.json`) — 4 workers, 50 ticks, TorchesAIE. Mean walk 3.11u. Zero patch changes.
2. **7w profiler** (`mineral-7w-run1.json`) — 7 workers, 50 ticks. Mean walk 3.02u. Zero patch changes.
3. **4-workers-1-patch** (`reroute-4w1p-run1.json`) — all 4 sent to same mineral via HARVEST_GATHER. SC2 immediately distributed to 4 different patches. Zero subsequent changes.
4. **Kill-1-of-4** (`rebalance-kill1of4-run1.json`) — killed 1 at tick 80. 3 survivors stayed on exact same patches. Empty patch stayed empty. SC2 does NOT actively rebalance.
5. **24w patch-switch timing analysis** (from existing `mineral-24w-run1.json`) — 27% of trips have patch switches, every switch has 62+ loops of stops (waiting at occupied patch before switching).

### Key findings — walk extension mechanism

| Finding | Source | Implication |
|---------|--------|-------------|
| Workers walk straight lines | 12w: 0 direction changes, 24w: 6/137 trips | No mid-walk rerouting |
| Workers are patch-loyal | Kill experiment: 0 rebalancing | No active redistribution |
| 27% patch switches at 3.0 w/p | 24w profiler: 31/113 trips | Workers switch after waiting at occupied patch |
| 0% switches at 1.5 and 4.5 w/p | 12w, 36w profiler | Stagger prevents contention (1.5), nowhere to go (4.5) |
| SC2 auto-distributes on assignment | 4w1p experiment | Least-saturated patch selection |
| EM produces 0 reroutes at all saturations | Diagnostic test | Even initial distribution → no imbalance → no switches |

### Implementation attempts (reverted or in progress)

- Mid-walk reroute: cascading bouncing at all saturations — reverted
- Immediate reroute on arrival: cascading at 1.5 w/p — reverted
- `findBetterPatch` with worker-count comparison: works at 4.5 w/p (triggers rerouting) but cascades; at 1.0-3.0 w/p no effect because even distribution
- `returnToPatchOrReassign` now calls `assignToNearestPatch` when patch is over-saturated — but even distribution means no patch is ever over-saturated

## What's next (#831)

The EM's even initial distribution (all workers at once) prevents rerouting. SC2's 27% reroute rate at 3.0 w/p comes from uneven distribution created by staggered worker production.

**To proceed:**
1. Run SC2 experiments for open questions: nearest-least-saturated selection? Mid-mining or after cycle? Cargo kept?
2. Model staggered worker arrival in the walk distance test (inject workers one at a time, not all at once)
3. Implement auto-mining patch selection: on deposit, assign to least-saturated patch
4. Validate incrementally: 4w, 7w, 8w, 12w, 16w, 24w, 36w vs SC2 profiler data
5. The existing `findBetterPatch` with worker-count comparison is close to correct — the trigger condition needs tuning (currently only fires at 4.5 w/p where it shouldn't, and doesn't fire at 3.0 w/p where it should)

## Critical context

- `findBetterPatch` now compares assigned worker counts (not idle check). Reroutes to patches with fewer assigned workers.
- `returnToPatchOrReassign` calls `assignToNearestPatch` when current patch has more workers than least-saturated. At even distribution, never triggers.
- `countAssignedWorkers` uses static assignment count (all workers with `assignedPatch == p`). Dynamic counting (excluding returning workers) caused cascading at 1.5 w/p.
- `rerouteCount` field on `WorkerSimulation` tracks reroutes for diagnostics.
- `findIdlePatch` method added (nearest idle patch by distance) — currently unused but available.
- The 7w playbook (`cal-mineral-baseline-7w.yaml`) was created this session.

## Queue

1. **#826** — Reroute cascade (M/High) ← active, steering removed, auto-mining gap identified (#831)
2. **#831** — SC2 auto-mining patch selection (M/High) ← new, fix path documented
3. **#830** — Return-leg 2.0 w/p residual (S/Med) — now invalid, was steering limitation
4. **#782** — Record gas walk multiple distances (M/Med)
