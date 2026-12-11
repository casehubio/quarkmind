# Handoff — quarkmind

## Last Session

Gate B complete (p2 per-loop path comparison), full suite green:

**Gate B result (1 worker on p2, heading -17°):**
- Dock: 0.013u delta — EM (129.647, 46.916) vs SC2 (129.635, 46.922)
- Deposit (cycle-start position): 0.006u delta — EM d=3.007u vs SC2 d=3.001u
- EM deposit TARGET: 2.874u (circular) — but actual stop at 3.007u due to deceleration overshoot
- Approach leg: 0.006–0.123u per loop (1 accel step behind, same pattern as p0)
- Return leg: 0.001–0.207u per loop (SC2 decelerates 1 loop earlier; max delta at idx 105)
- Cycle length: both 110 loops (exact match)

**Key finding:** The deposit distance discrepancy (+0.127u off circular) is from the deposit TARGET geometry. The circular model gives a target 0.127u too close to TH, which gives the EM 1 extra acceleration step on the return leg. The overshoot + residual speed coincidentally carries the EM to 3.007u ≈ SC2's 3.001u. Mid-cycle path divergence (0.207u max) is the visible signature — deceleration timing differs but endpoints converge.

**Previous session:** Gate A done (p0, heading -85°) — dock 0.002u, deposit 0.010u, cycle 105=105. Two physics fixes: total-path deceleration, deposit residual speed.

## Orientation — READ BEFORE DOING ANYTHING

<HARD-GATE>
**Step 0: Read the docs.** Before writing any code, running any test, or proposing any hypothesis:

1. Read `CLAUDE.md` — the Walk Distance Accuracy section and the EmulatedGame Design Rules
2. Read `docs/sc2-physics-constants.md` §15b — the full walk distance section including per-loop comparison results for BOTH p0 and p2

If you skip these, you WILL re-investigate solved problems. Multiple sessions have done this. The physics MD documents every approach tried and every result found. Check the resolved-issues index FIRST.
</HARD-GATE>

### What we are doing

Matching EM worker paths to SC2 profiler paths — position by position, not by aggregate timing.

### Method — hard gates

<HARD-GATE>
**Gate A — DONE for p0.** 1-worker p0 (heading -85°) per-loop path matches SC2 within 0.002–0.117u. Circular deposit target matches SC2 exactly at this heading. Do NOT re-investigate.

**Gate B — DONE for p2.** 1-worker p2 (heading -17°) per-loop path matches SC2 within 0.006–0.207u. Deposit target is 0.127u off (circular model) but stopping mechanics compensate — actual positions match within 0.006u. Mid-cycle deceleration timing differs by 1 loop. Do NOT re-investigate unless a later change breaks it.

**Gate C — NEXT: p3 (heading -74°, +0.160u delta).** The other outlier heading. Verify whether the same compensation pattern holds. If it does, the circular model is acceptable for now and we can move to multi-worker path comparison. If it doesn't, the deceleration timing mismatch needs fixing.

**Gate D — Path first, timing never.** Compare POSITIONS (deposit x/y, dock x/y, per-loop x/y). Do NOT compute walk distance means, economy deltas, timing percentages, or aggregate statistics.

**Gate E — SC2 profiler is ground truth.** Extract exact paths from profiler JSON.

**Gate F — One change at a time.** Make ONE change, re-trace, compare, commit.
</HARD-GATE>

### Current task

**Gate C: p3 per-loop path comparison.** p3 is at heading -74° (nearly opposite to p2's -17°). It has the largest deposit delta (+0.160u off circular). The question is whether the EM's stopping mechanics compensate at this heading too.

**SC2 p3 worker data (from mineral-8w-run1.json):**
- Patch: (126.0, 42.5) on bottom base — VERIFY tag and position from profiler data
- SC2 Dep Dist: 3.034u (circular 2.874, delta +0.160u)

**Approach:** Copy `perLoopPathComparison_1worker_p2_bottomBase`, change to p3 patch and tag. Compare positions.

**Decision point after Gate C:**
- If compensation holds → circular model is "good enough" for all headings, move to multi-worker comparison at 2.0+ w/p
- If compensation fails → need to investigate the deposit target model (but NOT rectangular variants — all tested and rejected)

### What NOT to do

- Do NOT re-investigate p0 or p2
- Do NOT run all workers at once and compare means
- Do NOT propose rectangular deposit models — all tested and rejected
- Do NOT skip reading the physics MD

### Key files

- `docs/sc2-physics-constants.md` §15b — walk distance, deposit heading data, per-loop comparison results for p0 AND p2
- `quarkmind-sc2/src/test/resources/profiler/mineral-8w-run1.json` — 8 workers, per-loop positions
- `quarkmind-sc2/src/test/java/.../WalkDistanceInstrumentationTest.java` — diagnostic tests `perLoopPathComparison_1worker_p0_bottomBase` and `perLoopPathComparison_1worker_p2_bottomBase`
- `quarkmind-sc2/src/main/java/.../SimulatedWorker.java` — `moveOneLoop()` with totalRemainingDist fix
- `quarkmind-sc2/src/main/java/.../WorkerSimulation.java` — `returnTarget()`, deposit residual speed
