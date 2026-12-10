# Handoff — quarkmind

## Branch state

On `issue-840-initial-assignment-distribution`. #840 active, in progress.

## What was done this session

**#840 — SC2 redistribution algorithm investigation.** Mapped SC2's mineral patch assignment through 40+ controlled experiments using the sideloaded Base96883 engine.

### Key findings

1. **SC2 initial assignment is balanced** — 1 per patch through 7 workers. The weighted assignment approach was wrong. `assignToNearestPatch` is correct for the first patchCount workers.

2. **Redistribution is global** — SC2 rebalances ALL workers when new ones arrive. Pre-existing workers can move. All starting conditions converge to [2,1,1,1,1,1,1,0] at 8 workers.

3. **Redistribution follows inter-patch distance** — from p0, the order is p3(1.41u), p5(4.00u), p4(5.10u), p7(6.32u), p2(7.21u), p1(8.49u). p6(8.60u) is never used.

4. **The EM's NavMesh doesn't treat mineral patches as obstacles** — workers walk straight through patches (walk/straight ratio = 1.000). SC2 routes around them (13-15% extension). This is the fundamental gap blocking accurate redistribution.

5. **NavMesh expansion too aggressive for minerals** — the 0.55-tile expansion designed for buildings merges adjacent mineral patches, making some unreachable. Needs a smaller expansion factor.

### Code changes

- `WorkerSimulation.java`: simplified assignment (balanced first round + weighted excess), removed from-base reroute, changed k from 0.3 to 1.0, production workers spawn at rally position
- `QuarkusSC2Transport.java`: added `executablePathOverride` for sideloaded engine
- `NavMeshDistanceTest.java`: new diagnostic for inter-patch walking distances
- `WorkerPhysicsProfilerTest.java`: added `recordDebugCreateByIndex` and `recordCombinatorialRedistribution` methods
- `docs/sc2-physics-constants.md`: updated §15b with redistribution data tables

### Issues filed

- **#846** (S/Med) — NavMesh mineral patch obstacles
- **#847** (M/High) — SC2 global redistribution algorithm (depends on #846)

## What to do next

Sequence: #846 → #847 → verify #840 accuracy. See `.notes/queue/840-assignment-distribution/WORK-NOTES.md` for the detailed step-by-step plan.
