# Handoff — quarkmind

## Last Session

Three fixes, all with TDD, full suite green (3603 tests, 0 failures):

1. **Removed geometric dead-patch detection** — SC2 assigns evenly at 1.0 w/p [1,1,1,1,1,1,1,1]
2. **Fixed weighted assignment scoring** — worker-to-dock distance from rally, not deposit-to-dock. 12w now [1,1,2,1,2,2,1,2]
3. **Fixed reroute selection** — uses NavMesh walk distance via `rerouteDistance()`, not straight-line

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
**Gate A — Start with 1 worker.** Verify the EM produces the same spatial path as SC2 for a single worker on a single patch. Same deposit position, same dock position, same per-loop positions. Do NOT add more workers until the 1-worker path matches.

**Gate B — Add workers one at a time.** After 1-worker passes, add worker 2. Verify both paths. Then worker 3. Each worker must walk the same spatial route as SC2 before adding the next.

**Gate C — Path first, timing never.** Compare POSITIONS (deposit x/y, dock x/y, per-loop x/y). Do NOT compute walk distance means, economy deltas, timing percentages, or aggregate statistics. If you're computing a mean or a percentage, you've violated this gate. The only numbers that matter are per-loop (x, y) coordinates.

**Gate D — SC2 profiler is ground truth.** The profiler JSON files in `src/test/resources/profiler/` contain per-loop positions for every worker. Extract the exact path from these files. Compare the EM's path against it. Do not use numbers from the physics doc or from earlier sessions — extract fresh from profiler data every time.

**Gate E — One change at a time.** If the path doesn't match, make ONE change, re-trace the path, compare again. Not two changes. Not "while we're at it." Commit after each change.
</HARD-GATE>

### Current task

**Heading-dependent deposit distance.** The EM deposits at a fixed 2.874u from base center (circular model). SC2 varies from 2.845 to 3.034 depending on heading. Two headings (~17° and ~73°) show +0.13-0.16u more than circular. The data is in the physics MD deposit heading table.

The circular model is the best fit so far (RMSE 0.076u). Rounded rectangle, rectangular variants, and face-scaled models all tested and rejected (RMSE 0.37-0.47). The answer is likely something simple in SC2's arrival mechanics that we haven't figured out yet.

**Approach:** Start with 1 worker on p0 (heading -85°, deposit matches circular). Trace the EM per-loop path and overlay it on the SC2 profiler per-loop data. Verify exact position match. Then try p2 (heading -17°, deposit is +0.127u off) — see where the paths diverge.

### What NOT to do

- Do NOT run all workers at once and compare means
- Do NOT look at economy income or delivery timing
- Do NOT compute walk distance percentages across saturations
- Do NOT propose changes to reroute algorithms until single-worker paths match
- Do NOT skip reading the physics MD — it documents models already tested

### Key files

- `docs/sc2-physics-constants.md` §15b — walk distance, deposit heading data
- `quarkmind-sc2/src/test/resources/profiler/mineral-8w-run1.json` — 8 workers, per-loop positions
- `quarkmind-sc2/src/test/java/.../WalkDistanceInstrumentationTest.java` — TDD tests
- `quarkmind-sc2/src/main/java/.../WorkerSimulation.java` — the EM code
