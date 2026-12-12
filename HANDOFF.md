# Handoff — quarkmind

## Status

**Single-worker geometry:** DONE. Gates A and B confirmed within 0.013u.
**Multi-worker rerouting:** Mechanisms documented but need systematic SC2 verification. Session 2026-12-11/12 added SC2 recordings but also introduced contradictory claims into the docs. Next session must verify each claim against SC2 data before making code changes.

## HARD RULE FOR NEXT SESSION

**Do NOT make code changes until the SC2 mechanisms are verified.** This session tried 3 implementation approaches (all reverted) based on wrong theories. The next session must:
1. Read the physics doc §15b thoroughly
2. Design SC2 experiments to verify specific claims
3. Run SC2 experiments
4. Only then propose code changes

## Current accuracy

| w/p | SC2 | EM | Error | Status |
|-----|-----|-----|-------|--------|
| 1.0 | 2.92u | 2.90u | -0.7% | Converged |
| 1.5 | 2.99u | 2.96u | -1.0% | Converged |
| 2.0 | 3.48u | 3.56u | +2.3% | Near-converged |
| 3.0 | 4.43u | 3.84u | **-13.3%** | Too few reroutes |
| 4.5 | 3.39u | 2.92u | **-13.9%** | Distribution too even |

## What needs SC2 verification

The physics doc §15b documents two SC2 mechanisms. Both need systematic verification with controlled SC2 recordings to confirm they are correct and that the EM matches:

### 1. Initial HARVEST_GATHER redistribution (§15b "debug-create" section)

**Documented claim:** When N probes are sent to one patch via HARVEST_GATHER, SC2 immediately redistributes excess to other patches. Workers walk straight to their assigned patch — some never visit the target patch.

**Already recorded (2026-12-09):** debug-create-{1-8}w-run1.json

**Needs verification:**
- Do ALL excess workers get reassigned at source, or do some walk to the target and get redirected at dock? The 5-probe test (2026-12-12) showed a mix: 2 redirected at source, 2 redirected at dock, 1 stayed.
- What is the dock slot geometry? Two workers at the same patch dock at different positions (1.33u apart in the 5-probe test). How are these positions computed?
- Send 3, 4, 5, 6, 7, 8 probes to the SAME patch (not nearest — specific patch) and record per-loop positions from loop 0. For each worker: does it touch the target dock or go straight to its reassigned patch?

### 2. Sustained auto-mining rerouting (§15b "lazy redistribution" section)

**Documented claim:** During sustained mining, workers always walk to their home patch first. If home is occupied on arrival, they walk to the nearest available alternative. Home patch is sticky.

**Already recorded:** mineral-{8,12,16,24,36}w-run1.json, clean-24w-run1.json

**Needs verification:**
- At 3.0 w/p, SC2 has 29% reroute rate. The EM has only 5 reroutes. Why? Is the initial distribution wrong, or is the reroute trigger wrong?
- The reroute type classification (at_patch 70%, mid_walk 17%, from_base 13%) was questioned but never verified. Do any sustained-mining reroutes skip the home patch?
- When a rerouted worker arrives at the alternative and it's also full, does it bounce to the next dock? (The W1 trip 5 outlier had 6 stops — is this dock-to-dock bouncing?)

### 3. Dock position geometry

**New finding (2026-12-12):** Two workers at the same patch dock at different positions on different Minkowski faces (1.33u apart). The 36w data shows 2-3 dock clusters per patch with 0.3-1.2u between clusters.

**Needs:** Systematic recording — send 2, 3, 4, 5+ probes to the same patch, record exactly where each docks. Determine the algorithm for dock position assignment.

## SC2 recordings from this session

| File | What it shows |
|------|--------------|
| walk-crossing-p1-run1.json | 1 probe to p1: walks straight through p0 Minkowski zone. Mineral patches NOT pathfinding obstacles. |
| redistrib-path-2w-p0-run1.json | 2 probes to p0: one stays, one redirected at dock (d=0.159u, 114° turn). |
| dock-slots-5w-p0-run1.json | 5 probes to p0: 1 stays, 2 redirected at dock, 2 redirected at source. Mixed source/dock redistribution. |
| clean-24w-run1.json | 24w sustained mining: 15 workers with 3+ stops. Dock arrivals at 0.077-0.175u from computed docks. |

## What NOT to do

- Do NOT add mineral patches as NavMesh obstacles for worker movement. SC2 workers walk straight through patches (#846, plus 1-probe SC2 test confirms). Already tried, confirmed regression.
- Do NOT add per-loop re-evaluation during walks. Workers walk straight, direction changes only at dock arrivals. Already tried, 228 reroutes, +21% regression.
- Do NOT add dock-to-dock reroute chains without first verifying the dock-bouncing mechanism in SC2. Already tried 3 approaches, all regressed 2.0 w/p.
- Do NOT build theories from one outlier trip. The W1 trip 5 (6 direction changes, 9.2u) is one of only 6 trips with any direction changes out of hundreds.

## Key files

- `docs/sc2-physics-constants.md` §15b — documented mechanisms (needs cleanup from this session's edits)
- `quarkmind-sc2/src/test/resources/profiler/` — all SC2 recordings
- `quarkmind-sc2/src/test/java/.../WorkerPhysicsProfilerTest.java` — SC2 profiler tests
- `quarkmind-sc2/src/main/java/.../WorkerSimulation.java` — EM reroute logic
