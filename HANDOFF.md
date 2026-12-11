# Handoff — quarkmind

## Status

**Single-worker geometry:** DONE. Gates A and B confirmed within 0.013u at endpoints.
**Multi-worker rerouting:** SC2 reroute chain confirmed — dock-to-dock bouncing with no mid-walk changes. EM reroute mechanism triggers correctly. The reroute chain at alternative docks needs implementation.

**Gate A (p0, heading -85°):** dock Δ0.002u, deposit Δ0.010u, cycle 105=105. Done.
**Gate B (p2, heading -17°):** dock Δ0.013u, deposit Δ0.006u, cycle 110=110. Done.
**Gate C (reroute mechanism):** EM correctly walks to home, detects occupied, reroutes to ALT. Done.
**Gate D (reroute chain):** SC2 bounces dock-to-dock (HOME→p2→ALT→p2→ALT = 9.2u). EM currently walks directly to first available (1.3u). Chain reroute at full (2/2) docks needed.

## SC2 reroute model (corrected 2026-12-11)

**Key rule: no mid-walk changes.** SC2 workers always complete their walk to the current target dock. Reroute decisions happen ONLY on arrival at a dock. The physics doc's "mid_walk" and "from_base" classifications were wrong — all reroutes are at_patch.

**SC2 reroute chain (mineral-16w-run1.json, tag 4354736129, trip 5):**
1. Deposit at TH (loop 3719)
2. Walk to HOME dock — always walks home first (loop 3744)
3. HOME occupied (2+ miners) → walk to nearest available dock
4. Arrive at **p2 dock** (loop 3777, d=0.88u from dock) → p2 full (2/2) → walk to next
5. Arrive at **ALT dock** (loop 3796, d=0.65u from dock) → ALT full (2/2) → walk to next
6. Arrive at **p2 dock** (loop 3824, d=0.29u from dock) → p2 full → walk to next
7. Arrive at **ALT dock** (loop 3851, d=0.72u from dock) → ALT has room → mine

Total: 4 dock arrivals, 117 loops, 9.2u path. Direct HOME→ALT would be 1.73u.

**EM gap:** Currently picks the nearest available (empty) patch at HOME arrival and walks directly there in 1 step. Needs to check at each alternative dock: if full (2/2 miners), walk to next nearest available dock.

**Attempted and reverted:** Per-loop re-evaluation (too aggressive, 228 reroutes, +21% walk). Arrival-at-full check (doubled reroutes to 176, +28.7% walk). Both create cascading bounces at 2.0 w/p where ALL patches have miners. The `findAvailableReroutePatch` requires `miners.isEmpty()` — too strict when there's always 1 miner per patch.

**Next:** Change reroute target selection to find patches with ROOM (`miners.size() < MAX_MINERS`) instead of EMPTY (`miners.isEmpty()`). SC2's condition is "is there a docking slot free" not "is the patch completely empty."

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

### Next task — implement arrival-at-dock reroute chain

The EM currently reroutes once at HOME dock and walks directly to the first available (empty) patch. SC2 uses a dock-to-dock chain: arrive at a dock → if full (2/2 miners) → walk to the next dock → repeat until one has room.

**The change:** In `WorkerSimulation.stepOneMineralLoop()`, when a worker arrives at an alternative patch dock (not HOME) and the patch is full (`miners.size() >= MAX_MINERS`), redirect to the nearest patch WITH ROOM (`miners.size() < MAX_MINERS`), not necessarily empty.

**Key insight:** The reroute target selection currently requires `miners.isEmpty()`. SC2 checks for a free SLOT (room for 1 more miner), not an empty patch. Change the selection criterion from "empty" to "has room."

**Attempted and reverted this session:**
1. Per-loop re-evaluation: too aggressive (228 reroutes, +21% walk). SC2 never redirects mid-walk.
2. Arrival-at-full chain + `findEmptyPatch` (miners.isEmpty): 176 reroutes, +28.7%. Doubles reroute count.
3. Arrival-at-full chain + `findPatchWithRoom` (miners.size < MAX_MINERS): same result (176, +28.7%). Both empty and has-room produce cascading bounces because the worker bounces to a patch that ALSO becomes full by arrival.

**Key observation:** Baseline 2.0 w/p accuracy is already +5.5% (3.67u vs 3.48u SC2). The reroute rate matches SC2 (14% vs 12%). Adding dock-to-dock chains doubles reroutes and makes walks too long. The existing single-step reroute (HOME→first available) is closer to correct at 2.0 w/p.

**What to try next:** The reroute path is too short because the worker NavMesh has NO mineral patch obstacles — workers walk straight through patches (1.3u direct). SC2 routes around patches (9.2u, confirmed by Minkowski face analysis). Prior session (#846, commit e5960efa) tried adding mineral patch holes to the worker NavMesh but it regressed 3.0 w/p from 3.84u to 2.91u — the obstacle geometry (0.55-tile expansion from #842) merges adjacent 2×1 patches and makes docks unreachable. The fix is to add mineral obstacles with SMALLER expansion (or no expansion — raw 2×1 footprints). `mineralPatchHoles()` already exists in `EmulatedGame` but is not called by `rebuildWorkerNavMesh()`. The two-NavMesh separation from e5960efa was correct — the problem was the obstacle SIZE, not the concept.

**Prerequisite:** Verify in SC2 that the reroute path really does route around mineral patches (record a 3-worker scenario and trace per-loop positions through the mineral line). The existing 16w data strongly suggests it (all 6 turn points on Minkowski faces within 0.03u) but a controlled recording would be definitive.

**Completed:**
- ✅ Identified SC2 reroute chain: HOME→p2→ALT→p2→ALT (dock-to-dock, 9.2u)
- ✅ Corrected physics doc: no mid-walk or from-base reroutes, all are at_patch
- ✅ Created `TwoWorkerRerouteDiagnosticTest` — per-loop tracing with NavMesh
- ✅ EM reroute mechanism triggers correctly at HOME dock
- ✅ Identified SC2 dock arrivals at turn points (d=0.29-0.88u from dock positions)

### Key files

- `docs/sc2-physics-constants.md` §15b — all prior investigation results
- `quarkmind-sc2/src/test/resources/profiler/mineral-{8,12,16,24}w-run1.json` — SC2 per-loop positions
- `quarkmind-sc2/src/test/java/.../WalkDistanceInstrumentationTest.java` — diagnostic tests
- `quarkmind-sc2/src/main/java/.../SimulatedWorker.java` — `moveOneLoop()` movement
- `quarkmind-sc2/src/main/java/.../WorkerSimulation.java` — `returnTarget()`, reroute logic
