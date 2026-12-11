# Handoff — quarkmind

## Status

**Single-worker geometry:** DONE. Gates A and B confirmed within 0.013u at endpoints.
**Multi-worker rerouting:** Root cause identified. EM reroute mechanism triggers correctly, but reroute PATH is too short — SC2 uses dynamic per-loop re-evaluation, EM uses one-shot selection.

**Gate A (p0, heading -85°):** dock Δ0.002u, deposit Δ0.010u, cycle 105=105. Done.
**Gate B (p2, heading -17°):** dock Δ0.013u, deposit Δ0.006u, cycle 110=110. Done.
**Gate C (reroute mechanism):** EM correctly walks to home, detects occupied, reroutes to ALT. Done.
**Gate D (reroute path):** SC2 reroute 9.2u/117 loops vs EM 1.3u/17 loops — 7x gap. Root cause identified below.

## Root cause — reroute path too short

**SC2 reroute behavior (observed in mineral-16w-run1.json, tag 4354736129, trip 5):**
1. Worker deposits at TH, walks to HOME patch (24 loops)
2. Arrives at HOME dock, finds it occupied → redirects
3. **Dynamic per-loop re-evaluation:** SC2 re-evaluates the target every loop. When ALT is occupied (and it always is at 2.0 w/p — ALT has 1-2 miners continuously), the worker heads toward p2, finds THAT occupied, comes back toward ALT, finds it still occupied, goes back toward p2, etc.
4. Three direction reversals, 117 loops, 9.2u total path
5. Eventually ALT frees (a miner picks up and leaves), worker gets a slot

**EM reroute behavior:**
1. Worker arrives at HOME dock, finds it occupied → picks the nearest available patch ONCE
2. If ALT has `miners.isEmpty()`, it's considered available → worker walks directly there
3. Direct path: 17 loops, 1.3u

**The gap:** SC2 checks occupancy dynamically as the worker walks. If the target becomes occupied mid-walk, the worker redirects. The EM picks the target once at the HOME dock and commits to it.

**The fix:** Implement per-loop re-evaluation during reroute walks — when the worker is walking toward an alternative patch and that patch becomes occupied (miner enters), re-evaluate and redirect to the next best option. This is NOT simple distance re-evaluation — it requires checking `miners.isEmpty()` on the target patch every loop during the walk.

**Evidence:** SC2 profiler shows ALT patch always has 1-2 miners during the reroute window (workers 4354998273, 4356046849, 4366008321 cycle through). W1 approaches ALT at loop 3795 (d=1.25u) but reverses because ALT is occupied. Approaches again at loop 3851 and finally gets a slot.

## Orientation — READ BEFORE DOING ANYTHING

<HARD-GATE>
**Step 0: Read the docs.** Before writing any code or running any test:

1. Read `CLAUDE.md` — Walk Distance Accuracy section and EmulatedGame Design Rules
2. Read `docs/sc2-physics-constants.md` §15b — the full walk distance section
</HARD-GATE>

### The methodology — individual probe path tracing

This is the ONLY method that works. Everything else has failed and wasted weeks.

**The method:**
1. Pick ONE worker from SC2 profiler data (by tag ID)
2. Extract that worker's per-loop (x,y) from the JSON
3. Run the EM with the SAME single patch setup
4. Print both (x,y) streams side by side
5. Look at WHERE they differ — which (x,y), which loop
6. If they diverge: make ONE fix, re-run, re-compare

**RED FLAGS — if you catch yourself doing any of these, STOP:**

| You're about to... | Instead... |
|---|---|
| Run `mvn test -pl quarkmind-sc2` (full suite) | Run `mvn test -Dtest=SpecificTestName -Pdiagnostic` |
| Compute a mean walk distance | Look at one worker's exact (x,y) path |
| Compute a percentage (economy %, reroute %, error %) | Count which individual worker diverged and at which (x,y) |
| Analyze speed profiles or deceleration timing | Ask "is the EM worker at the wrong (x,y)?" |
| Compute distance-to-TH or distance-to-target | Compare raw (x,y) positions |
| Run 8+ workers to see aggregate behavior | Run 1-2 workers and trace their individual paths |
| Propose a geometry model (circular, rectangular, etc.) | Show per-loop trace evidence first |
| Summarize findings as "X% error" or "Y loops late" | Summarize as "worker is at (a,b), should be at (c,d)" |

**Why aggregates fail:** Walk distance at 2.0+ w/p is dominated by which individual worker reroutes to which alternative patch. An aggregate mean hides which worker's path is wrong. A 5% aggregate error could be 1 worker with a 40% wrong path and 7 that are perfect. Weeks were wasted calibrating shape functions against aggregate statistics. A single-worker trace found the real model gap in minutes. See `docs/sc2-physics-constants.md` §15b "Isolate to minimum data".

### Next task — implement per-loop reroute re-evaluation

Root cause identified: EM's one-shot reroute selection produces 1.3u paths, SC2's dynamic per-loop re-evaluation produces 9.2u paths (7x longer). The fix is in `WorkerSimulation.stepOneMineralLoop()`.

**The change:**
When a worker is walking toward an alternative patch (rerouted, `assignedPatch != homePatch`), check on each loop whether the target patch is still available (`miners.isEmpty()` and lock expired). If the target becomes occupied mid-walk:
1. Stop (speed = 0)
2. Re-evaluate: find the nearest available patch from current position
3. If none available, walk back to HOME and wait (the SC2 worker bounces back and forth)
4. If a new alternative is found, redirect there

**Constraints:**
- Only re-evaluate when walking to an ALTERNATIVE (not home). Home-bound walks always complete.
- Re-evaluation should use `rerouteDistance()` (NavMesh) for patch selection, not Euclidean
- Speed resets to 0 on each redirect (SC2 profiler shows 0.214 u/s at each turn point)
- `homePatch` never changes during re-evaluation

**Validation:**
- Run `TwoWorkerRerouteDiagnosticTest` — reroute path should be longer
- Compare reroute cycle length (EM vs SC2 117 loops)
- Do NOT run the full test suite or compute aggregate walk distances

**Completed:**
- ✅ Identified SC2 workers sharing HOME: tags 4354736129, 4356308993, 4362862593
- ✅ Created `TwoWorkerRerouteDiagnosticTest` — 4 workers, 2 patches, all 8 as obstacles
- ✅ EM reroute mechanism triggers correctly (6 reroutes in 40 ticks)
- ✅ Extracted SC2 per-loop reroute path (tag 4354736129, trip 5, loops 3719-3929)
- ✅ Identified root cause: SC2 re-evaluates per-loop, EM selects once

### Key files

- `docs/sc2-physics-constants.md` §15b — all prior investigation results
- `quarkmind-sc2/src/test/resources/profiler/mineral-{8,12,16,24}w-run1.json` — SC2 per-loop positions
- `quarkmind-sc2/src/test/java/.../WalkDistanceInstrumentationTest.java` — diagnostic tests
- `quarkmind-sc2/src/main/java/.../SimulatedWorker.java` — `moveOneLoop()` movement
- `quarkmind-sc2/src/main/java/.../WorkerSimulation.java` — `returnTarget()`, reroute logic
