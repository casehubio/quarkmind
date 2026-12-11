# Handoff — quarkmind

## Last Session

Three fixes, full suite green (3604 tests, 0 failures):

1. **Deceleration based on total remaining path distance** — `moveOneLoop()` now computes totalRemainingDist through all NavMesh waypoints. Previously intermediate waypoints disabled deceleration; workers flew at max speed and snapped to target. Max per-loop delta dropped from 0.49u to 0.12u.
2. **Deposit residual speed** — after DEPOSITING_MINERALS phase ends, worker preserves 1 acceleration step (0.219 u/s) into the approach walk. SC2 starts at ~0.43 u/s.
3. **Test tolerance for synthetic patches** — two assertions flaky on equidistant synthetic patches now allow 0.1% tolerance. Real property validated by TorchesAIE tests.

**Gate A result (1 worker on p0, heading -85°):**
- Dock: 0.002u delta
- Deposit: 0.010u delta (EM 2.884u, SC2 2.874u)
- Return leg per-loop: 0.002–0.046u (excellent)
- Approach leg per-loop: 0.003–0.117u (remaining gap from deposit timing — 1 accel step behind SC2 at cycle start)
- Cycle length: both 105 loops (match)

## Orientation — READ BEFORE DOING ANYTHING

<HARD-GATE>
**Step 0: Read the docs.** Before writing any code, running any test, or proposing any hypothesis:

1. Read `CLAUDE.md` — the Walk Distance Accuracy section and the EmulatedGame Design Rules
2. Read `docs/sc2-physics-constants.md` §15b — the full walk distance section including implementation state, deposit heading investigation, and the deposit heading data table

If you skip these, you WILL re-investigate solved problems. Multiple sessions have done this. The physics MD documents every approach tried and every result found. Check the resolved-issues index FIRST.
</HARD-GATE>

### What we are doing

Matching EM worker paths to SC2 profiler paths — position by position, not by aggregate timing.

### Method — hard gates

<HARD-GATE>
**Gate A — DONE for p0.** 1-worker p0 (heading -85°) per-loop path matches SC2 within 0.002–0.117u. The remaining 0.117u approach gap is from a known deposit timing offset (EM starts 1 accel step behind). Do NOT re-investigate p0 unless a later change breaks it.

**Gate B — NEXT: p2.** Add the p2 worker (heading -17°, deposit is +0.127u off). Compare per-loop positions. The deposit distance varies: SC2 deposits at 3.001u from TH center, EM deposits at 2.874u (circular model). Find where the paths diverge. Do NOT add more workers until p2 is understood.

**Gate C — Path first, timing never.** Compare POSITIONS (deposit x/y, dock x/y, per-loop x/y). Do NOT compute walk distance means, economy deltas, timing percentages, or aggregate statistics. If you're computing a mean or a percentage, you've violated this gate.

**Gate D — SC2 profiler is ground truth.** The profiler JSON files in `src/test/resources/profiler/` contain per-loop positions for every worker. Extract the exact path from these files. Do not use numbers from the physics doc — extract fresh from profiler data every time.

**Gate E — One change at a time.** If the path doesn't match, make ONE change, re-trace the path, compare again. Not two changes. Not "while we're at it." Commit after each change.
</HARD-GATE>

### Current task

**Heading-dependent deposit distance (Gate B: p2).** The EM deposits at a fixed 2.874u from base center (circular model). SC2 varies from 2.845 to 3.034 depending on heading. Two headings (~17° and ~73°) show +0.13-0.16u more than circular.

**SC2 p2 worker data (from mineral-8w-run1.json, tag 4356046849):**
- Patch: (131.0, 46.5), heading -17° from TH (124.5, 48.5)
- Dock: (129.6353, 46.9219), dist_to_patch = 1.428u
- Deposit: (127.3677, 47.6145), dist_to_TH = 3.001u (EM circular = 2.874, Δ = +0.127u)
- Cycle: 110 loops (vs 105 for p0 — extra walk from larger deposit distance)

**Approach:** Use the existing diagnostic test `perLoopPathComparison_1worker_p0_bottomBase` as a template. Create a p2 version that registers only p2 as a patch, extracts p2 worker data from the 8w profiler, and compares per-loop positions. The divergence will show whether the deposit TARGET is different (geometry model) or the ARRIVAL at the target is different (stopping mechanics).

**Models tested and rejected (from physics MD):** rounded rectangle (RMSE 0.47), rect+offset (0.41), rect perpendicular (0.37), face-scaled circle (0.47). All rectangular variants overshoot at diagonal headings. The pattern suggests SC2's arrival/stopping mechanics, not simple geometry.

### What NOT to do

- Do NOT run all workers at once and compare means
- Do NOT look at economy income or delivery timing
- Do NOT propose rectangular deposit models — they've been tested and rejected
- Do NOT skip reading the physics MD — it documents models already tested

### Key files

- `docs/sc2-physics-constants.md` §15b — walk distance, deposit heading data, per-loop comparison results
- `quarkmind-sc2/src/test/resources/profiler/mineral-8w-run1.json` — 8 workers, per-loop positions
- `quarkmind-sc2/src/test/java/.../WalkDistanceInstrumentationTest.java` — diagnostic test `perLoopPathComparison_1worker_p0_bottomBase`
- `quarkmind-sc2/src/main/java/.../SimulatedWorker.java` — `moveOneLoop()` with totalRemainingDist fix
- `quarkmind-sc2/src/main/java/.../WorkerSimulation.java` — `returnTarget()`, deposit residual speed
