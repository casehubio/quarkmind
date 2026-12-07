# Handoff — quarkmind

## Branch state

On `issue-831-auto-mining-patch-selection`. Clean. Multiple branches exist from prior issues on this queue — #826 (done), #832 (done/closed), #833 (done/closed).

## Where you are

You're solving walk distance gaps at moderate saturation. At 1.0 workers/patch the EM matches SC2 to -0.2%. At 2.0-3.0 w/p the EM walks are 15-33% too short. The gap comes from SC2 auto-mining: workers that arrive at an occupied patch wait, then walk to an alternative, adding distance. The EM doesn't reproduce this per-trip rerouting pattern.

## What's already built

**Weighted initial assignment (k=0.3):** `onInitialWorkers` distributes excess workers (beyond 1 per patch) using `score = distance + 0.3 × assigned_count`. Produces [6,5,4,3,2,2,1,1] at 24w vs SC2's [6,5,4,3,3,2,1,0]. All 78 economy tests pass. The initial distribution matches SC2 — the problem is what happens AFTER.

**Deposit rebalancing:** `returnToPatchOrReassign` checks if the worker's patch has more workers than the minimum and reassigns. This prevents cascade at high saturation but also prevents persistent unevenness.

**Wait-then-reroute:** `findBetterPatch` fires after 30 loops of waiting at an occupied patch. Currently does permanent reassignment.

## What was tried and failed

**Temporary per-trip rerouting:** Kept `assignedPatch` as a fixed home, only changed walk target on reroute. Workers always returned to home after deposit. Result: **cascade at 4.5 w/p — 7.51u vs SC2 3.39u.** Workers on crowded home patches (6-8 workers) rerouted every trip. Reverted.

**The core tension:** Uneven distribution is needed for walk extension, but uneven distribution causes cascade at high saturation. Even distribution prevents both.

## What you don't know yet

You don't know HOW SC2 workers select patches. The aggregate data (27% reroute rate at 3.0 w/p) doesn't reveal the per-worker decision process. You need to observe individual workers making individual decisions.

## What to do next — in this exact order

**Read `docs/sc2-physics-constants.md` §15b first.** It has the full investigation state, everything tried, and the experiment plan.

**Do not skip to multi-worker experiments.** The methodology that works: 1 worker, 1 obstacle, per-loop trace. The methodology that wastes weeks: 24+ workers, aggregate statistics, shape-function calibration.

### Step 1: Observe routing geometry (#835)

Place 1 probe beside a mineral patch. Right-click to a target that forces routing around the patch. Record per-loop positions. Extract the heading angle at every loop.

**What you're looking for:** Does the worker edge-follow the rectangle (sharp angle changes at tile boundaries) or curve around it (smooth angle changes)? Does it decelerate into turns? This determines whether the EM needs smooth-curve path deviation or sharp waypoint routing.

### Step 2: Observe Nexus routing (#836)

Same as step 1 but routing around the 5×5 Nexus. Compare angle profiles. Does routing scale with obstacle size?

### Step 3: Observe contention decisions (#837)

2 workers on 1 patch. Then 3 workers on 1 patch. Watch what happens per-loop across 10+ cycles. Does the waiting worker reroute? After how many loops? Does it return to its home patch next trip?

**This is the experiment that reveals the patch selection model.** Everything before it is preparation.

### Step 4: Model the mechanism (#831)

Only after steps 1-3, propose a model and implement it. Test against 4w, 8w, 12w, 24w, 36w profiler data.

## Critical context

- SC2 is installed at `/Applications/StarCraft II/`. Recording tests are in `WorkerPhysicsProfilerTest`. Use `recordPatchGeometry()` as a template.
- Workers walk straight lines (zero collision with other workers, confirmed per-loop). Walk extension is entirely from patch selection dynamics.
- Approach animation is stationary (workers stop at Minkowski boundary, sit motionless 46 loops, pick up cargo). Don't re-investigate this.
- Patch facing on player-side TorchesAIE is 0° (not 270° as older docs said). EM's fixed orientation is correct.
- The physics doc has 14 stale steering references that were fixed this session. If you see references to steering K/R/force-constant as current, something was missed — they were removed in #826.

## Queue

1. **#831** — SC2 auto-mining patch selection (M/High) ← active, weighted assignment done, rerouting blocked
2. **#835** — 1-worker mineral obstacle routing (S/Low) — prerequisite for #831
3. **#836** — 1-worker Nexus obstacle routing (S/Low) — prerequisite for #831
4. **#837** — 2-3 worker patch contention (S/Med) — prerequisite for #831
5. **#834** — SC2 interaction distance rules (S/Low)
6. **#782** — Record gas walk multiple distances (M/Med)
