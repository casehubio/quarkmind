# Handoff — quarkmind

## Status

Single-worker path tracing done for p0 and p2. Both match SC2 within 0.013u at endpoints. Single-worker geometry is solved. The open problem is multi-worker behavior at 2.0+ w/p.

**Gate A (p0, heading -85°):** dock Δ0.002u, deposit Δ0.010u, cycle 105=105. Done.
**Gate B (p2, heading -17°):** dock Δ0.013u, deposit Δ0.006u, cycle 110=110. Done.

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

### Next task — 2-worker contention trace

Single-worker geometry is validated. The open problem is what happens when 2 workers share resources — the first point where rerouting can occur.

**Start here:**
1. Open `mineral-16w-run1.json` (2.0 w/p, first saturation level with reroutes)
2. Find TWO workers that share the same home patch (one stays, one reroutes)
3. Extract both workers' per-loop (x,y)
4. Create a diagnostic test with just those 2 patches and 2 workers
5. Compare each worker's (x,y) path individually against SC2

**What to look at:**
- Does the EM assign both workers to the same patches as SC2?
- When one worker arrives at an occupied patch, does it reroute to the same alternative as SC2?
- At which exact (x,y) does the rerouted worker's path diverge from SC2?

### Key files

- `docs/sc2-physics-constants.md` §15b — all prior investigation results
- `quarkmind-sc2/src/test/resources/profiler/mineral-{8,12,16,24}w-run1.json` — SC2 per-loop positions
- `quarkmind-sc2/src/test/java/.../WalkDistanceInstrumentationTest.java` — diagnostic tests
- `quarkmind-sc2/src/main/java/.../SimulatedWorker.java` — `moveOneLoop()` movement
- `quarkmind-sc2/src/main/java/.../WorkerSimulation.java` — `returnTarget()`, reroute logic
