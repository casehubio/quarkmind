# CLAUDE.md

**Name:** quarkmind

## Project Type

**Type:** java

## Agentic Harness Goals

**Read first:** `https://raw.githubusercontent.com/casehubio/parent/main/docs/AGENTIC-HARNESS-GUIDE.md`

**Primary goal:** Living lab — a working testbed demonstrating that the CaseHub agentic harness pattern holds outside regulated enterprise domains, at millisecond game-loop granularity. The SC2 layer is domain-specific; the harness underneath (CaseFile blackboard, plugin coordination, adaptive agent selection) is the same pattern as AML, clinical, and devtown.

**Secondary goal:** Reference implementation for the CaseHub platform — demonstrating the harness pattern at game-loop granularity for cross-domain replication and architectural documentation via `ARC42STORIES.MD`.

**ARC42STORIES.MD** (project root) is the sole architecture record — §1–§13 per the Arc42Stories CaseHub Profile. `LAYER-LOG.md` has been retired (#166).

---

## Repository Purpose

**QuarkMind** — a Quarkus-based StarCraft II agent platform and CaseHub living lab. An agentic harness for game AI: coordinates plugin agents (strategy, economics, tactics, scouting) via CaseHub's case engine and blackboard. Intelligence is provided by swappable plugins; the platform provides scaffolding, SC2 connection, and the CaseHub control loop.

**CaseHub application family member** — registered alongside casehub-aml, casehub-clinical, and casehub-devtown as a living lab proving the harness pattern outside regulated enterprise domains. See [APPLICATIONS.md](https://raw.githubusercontent.com/casehubio/parent/main/docs/APPLICATIONS.md).

Deep-dive: `https://raw.githubusercontent.com/casehubio/parent/main/docs/repos/quarkmind.md`

See `docs/specs/` for the design spec and `docs/library-research.md` for the library evaluation log.

---

## Layering Rule

This is an application, not a framework. If the capability requires SC2 game knowledge — unit stats, building costs, game loop mechanics, replay parsing — it belongs here. If it is purely about cases, commitments, trust, or audit records, it belongs in the foundation. Never re-implement foundation primitives here.

---

## EmulatedGame Design Rules

These rules are permanent — they apply to all EmulatedGame physics work, regardless of the current priority.

**Before any economy accuracy investigation, read `docs/sc2-physics-constants.md` first.** It documents all resolved issues, starting conditions, calibration results, and known gaps. Many problems have been investigated and fixed in prior sessions — check the resolved-issues index at the top of the doc before re-investigating.

- **No approximations. Replicate SC2's actual mechanisms.** If SC2 uses rectangular tile footprints, use rectangular tile footprints. If SC2 uses per-loop simulation, simulate per-loop. If SC2 uses a flow-field pathfinder, don't substitute a formula. Every approximation — a radius for a rectangle, a formula for a simulation, a constant for a dynamic system — is a compensation by another name. It can never be exactly correct and it creates a treadmill of re-calibration. When you don't know how SC2 does something, investigate first. If investigation is infeasible, document the approximation explicitly as a known gap with an issue to replace it.
- **SC2 profiler data before geometry changes.** Never change dock, deposit, or interaction geometry based on documentation alone ("§3 says circular"). Record per-loop SC2 positions at the affected heading angles and verify the actual geometry. Use `mineral-8w-run1.json` (8 workers at different headings) or record new data. See `docs/sc2-physics-constants.md` §20 "Validation Gates".
- Never use compensation constants. If the EM doesn't match SC2, fix the root cause.
- Always use `double` arithmetic. No integer truncation in the income path.
- **Real SC2 is available.** The SC2 client is installed and `PlaybookSC2RecorderTest` drives it via the API. Always record controlled baselines from real SC2 — never approximate.
- **Calibrate from controlled SC2 dual-run baselines only.** Oracle replays (blizzard ladder, tournament packs) have combat, scouting, harass, variable builds — they confound physics with player behaviour and cannot isolate economy accuracy. Create isolated playbooks (economy-only, specific scenarios) and record SC2 baselines for them.
- **Debug-kill enemies in economy-focused recordings.** When recording SC2 baselines for economy calibration, use the debug API to kill all enemy units at game start. Enemy scouts, harass, and attacks confound economy measurements — the baseline must isolate economy physics from combat interference.
- **Use real maps and real terrain.** The TorchesAIE 160×208 pathing grid is recorded at `terrain/Torches AIE.pathgrid` and loaded via `MapTerrainCache`. The EM must run on the same map terrain as SC2 — flat grids, synthetic maps, or coordinate offsets create noise that masks real physics errors. If a comparison runs the EM on different terrain from SC2, the results are not valid for calibration.
- **Empirical over Liquipedia.** Liquipedia values are reference points for sanity-checking, not calibration targets. Liquipedia rates assume idealised conditions (close distances, no contention) that diverge 5-30%+ from real SC2 at standard map distances. When empirical SC2 data conflicts with Liquipedia, record both values and the delta in `docs/sc2-physics-constants.md`, but always use the empirical value.
- Per-tick delivery deltas must be exact multiples of 5 (mineral cargo). Non-5-multiples indicate a compensation factor artifact.
- SC2 randomises event processing order per game loop ([PySC2 docs](https://github.com/google-deepmind/pysc2/blob/master/docs/environment.md#determinism-and-randomness)). The EM shuffles worker processing order per loop via `Random(42)` in `WorkerSimulation` (#634) — three shuffle points: mineral worker step, patch acquisition, collision resolution. See `docs/sc2-physics-constants.md` §1b.
- **Rectangular footprints, not radii.** SC2 buildings and resources have rectangular tile footprints on the pathing grid — never radii. Use radii only where SC2 genuinely uses radii (unit-unit collision). For pathing grid obstacles, building collision (`enforceWall`), and edge-point calculations, use rectangular tile footprints from `SC2Data.buildingFootprint()`. See #733.
- **Mining workers do NOT collide with other workers.** SC2 per-loop recording (#826) confirmed: workers walk straight through other workers (0.131u closest approach vs 0.75u collision diameter, 10 consecutive cycles, both gather and return legs). Walk extension at moderate saturation (2.0-3.0 w/p) is from SC2 auto-mining patch selection — workers that arrive at occupied patches wait then switch to less-saturated patches, adding walk distance. Workers route around terrain obstacles (buildings, mineral patches, walls) only. All steering code (`applyApproachSteering`, `empiricalShape`, `returnShape`, K/R constants) has been removed (#826). See §15 in `docs/sc2-physics-constants.md`.
- **Isolate to minimum data before calibrating.** Always start physics debugging from one worker, no obstacles, per-loop trace. Add complexity incrementally: one obstacle, then two workers, then full saturation. Never calibrate aggregate statistics (mean walk distance across 36 workers) without first understanding single-worker behavior. Shape-function calibration from aggregate data wasted weeks — a single-worker-plus-obstacle trace revealed the fundamental model gap in minutes.

---

## Current Priority: Walk Distance Contention (#831)

**Status:** SC2 auto-mining mechanism verified via per-loop trace comparison. Saturation-based reroute suppression implemented: `REROUTE_MIN_COWORKERS=2` gates all three reroute paths by `countHomeWorkers`. **1.5 w/p fixed from +31.8% to +0.0%. 2.0 w/p fixed from +32.8% to +1.1%. 3.0 w/p improved to +5.6%.** Anti-cascade confirmed at 4.5 w/p. Remaining gap at 4.5 w/p (-15%) from weighted initial assignment. See `docs/sc2-physics-constants.md` §15b for the full investigation state.

### Methodology — MANDATORY for this work

**Trace routes and angles, not just aggregate statistics.** Per-loop position traces from both EM and SC2 reveal geometric differences that aggregate metrics hide. This session proved: matching reroute rate (29% vs 28%) and home walk distance (3.15u vs 3.48u) while the away walk geometry was fundamentally wrong (V-shape 7.03u vs direct 4.88u).

The pattern that works: 1 worker + 1 obstacle → per-loop trace → understand the mechanism → add complexity. The pattern that wastes weeks: 24+ workers → aggregate mean → calibrate a shape function → wrong model.

### Hard Gates — Violation = Stop and Revert

These are not guidelines. They are stop-conditions. If any gate fails, stop, diagnose, and fix before proceeding.

**Gate 1 — SC2 data before geometry changes.** Never change dock, deposit, or interaction distance geometry without SC2 profiler data at the affected heading angles. "§3 says circular" is not validation — record per-loop SC2 positions for a worker at the heading angle in question and verify the actual deposit/dock position matches the proposed model. Rectangular vs circular vs Minkowski — only empirical data resolves this.

**Gate 2 — 1.0 w/p must be exact after any walk change.** After any change to movement, deposit model, dock geometry, or arrival logic: run 1.0 w/p and verify ALL 8 workers individually. At 1.0 w/p there are 0 reroutes and 0 contention — walk distance is pure geometry. If the mean shifts from 0.0% to anything else, the geometry is wrong. Do not proceed to multi-probe.

**Gate 3 — No regression at any validated saturation level.** If a change improves 1.5 w/p but worsens 2.0 w/p, the change is wrong or incomplete. A regression at ANY level that was previously calibrated is a hard stop — diagnose why before committing.

**Gate 4 — 1-probe cycle must still be 105 after any walk change.** Run the single-worker TorchesAIE trace after every change. If the cycle drifts from 105, the physics are broken. This is the most fundamental invariant.

### Walk distance gaps (TorchesAIE, current)

| w/p | SC2 | EM | Delta | Status |
|-----|-----|-----|-------|--------|
| 1.0 | 2.92u | 2.91u | **-0.3%** | Near-exact — circular deposit + fp direction |
| 1.5 | 2.99u | 2.96u | **-1.0%** | Fixed — balanced assignment, 0 reroutes |
| 2.0 | 3.48u | 3.67u | **+5.5%** | Reroute-driven walk extension |
| 3.0 | 4.43u | 4.19u | **-5.4%** | Reroute rate close, slight undershoot |
| 4.5 | 3.39u | 2.93u | -13.6% | Anti-cascade working |

### What's implemented

- **`homePatch`** on `SimulatedWorker` — stable home assignment, set at initial assignment, unchanged by per-trip rerouting
- **Timing-aware from-base reroute** in `returnToPatchOrReassign` — if home miner will still be mining on arrival (`miner.phaseEndLoop > currentLoop + walkLoops`), walk directly to nearest available alternative
- **Arrival-time reroute** — on arrival at occupied home (`miners` not empty), immediately reroute to nearest available; only reroute FROM home (not alternatives), preventing cascade
- **Secondary wait reroute** — after `REROUTE_THRESHOLD_LOOPS` (30) of waiting at home, re-check for alternatives (matches SC2 bimodal wait: 1-loop instant or 58-93 loop wait)
- **Deposit-time count rebalancing removed** — `returnToPatchOrReassign` no longer evens out distribution
- **Saturation-based reroute suppression** — `REROUTE_MIN_COWORKERS=2`: all three reroute paths gated by `countHomeWorkers >= 2` (3+ workers sharing home patch). At ≤2 workers per patch, workers wait (SC2: 0% switch at 1.5 w/p). Uses `homePatch` count not `assignedPatch` to avoid negative feedback loop
- **Return target uses dock direction** (#838) — `returnTarget` now computes base edge toward docking point (via `miningTarget`), not toward patch center. Matches SC2 deposit position within 0.02u
- **Circular deposit model** — `returnTarget` uses `edgePoint(basePos, dockPos, DEPOSIT_DISTANCE)` where `DEPOSIT_DISTANCE = NEXUS_HH + WORKER_DEPOSIT_RADIUS = 2.864`. Rectangular model overshot at diagonal approaches (up to 4.05u from center vs correct 2.864u). Matches §3 rule (#834)
- **Balanced-first initial assignment** — `onInitialWorkers` uses `assignToNearestPatch` for all workers when total < 2×patches (balanced, max 2 per patch). At ≥2 w/p, `assignWeightedPatch` for excess workers. Prevents 3-worker patches at 1.5 w/p while preserving reroute-driving distribution at 3.0 w/p
- **Residual speed at deposit** (#839) — workers preserve 1 acceleration step of speed (4.9/22.4 u/s) through deposit→walk transition instead of zeroing. Matches SC2 profiler showing ~0.22 u/s residual
- **Fixed-point direction decomposition** (#831) — movement deltas truncated to 20.12 fixed-point per component, matching SC2's vector decomposition. Reduces per-loop distance by ~2.2%, adding 1 decel loop per walk leg. 1-probe cycle: 103→105 (exact SC2 match)

### SC2 experiments completed

- **#835** (closed) — Mineral obstacle routing: smooth curves, no deceleration, clearance = half-extent + 0.34u, path extension 13.3%
- **#836** (closed) — Nexus obstacle routing: same mechanism, scales with obstacle size, path extension 15.2%
- **#837** (closed) — Patch contention: initial assignment is permanent for explicit HARVEST_GATHER; sustained mining uses per-trip selection (29% switch rate at 3.0 w/p)
- **Reroute mechanism** — 70% at-patch arrival, 17% mid-walk, 13% from-base. Bimodal wait at patch: 1 loop or 58-93 loops

### Remaining fix path

| # | Issue | Scale | What |
|---|-------|-------|------|
| 1 | **#831** | S/Med | 4.5 w/p undershoot (-15%) — weighted assignment concentrates workers on nearest patches |
| 2 | **#834** | S/Low | Validate interaction distance rules on other building types (CC, Hatchery) |
| 3 | **#782** | M/Med | Record gas walk at multiple distances (gas 3w +22.5%) |
| 4 | **#620** | M/Med | Fix EM delivery timing to match SC2 per-tick cadence |

**Closed:** #826 (reroute cascade), #830 (return-leg residual), #832 (approach animation stationary), #833 (patch facing 0° not 270°), #835 (mineral routing), #836 (Nexus routing), #837 (patch contention)

---

## Platform Docs
- [Platform Index](https://raw.githubusercontent.com/casehubio/parent/main/docs/INDEX.md) — discovery index (start here)
- [Building Platform](https://raw.githubusercontent.com/casehubio/parent/main/docs/guides/building-platform.md) — platform contributor guide

## Repo Guide

This repo owns its own documentation, synced to parent via CI:
- `docs/guides/consumer-guide.md` — for app builders: modules, APIs, quick start
- `docs/guides/contributor-guide.md` — for platform builders: architecture, SPIs, internals

Update the relevant guide in the same session when implementation changes modules, SPIs, or public APIs. Do not defer — drift compounds.

Read `docs/guides/consumer-guide.md` for app-level work. Only read `docs/guides/contributor-guide.md` when modifying this repo's internals or extension points.

## Reference Documents

| Document | What it covers |
|----------|---------------|
| `https://raw.githubusercontent.com/casehubio/parent/main/docs/repos/quarkmind.md` | QuarkMind domain ownership, harness layers, dependencies |
| `https://raw.githubusercontent.com/casehubio/parent/main/docs/AGENTIC-HARNESS-GUIDE.md` | The agentic harness pattern QuarkMind demonstrates — read before any harness-layer design decision |
| `../parent/docs/repos/casehub-engine.md` | CaseFile blackboard, TaskDefinition, adaptive plugin dispatch |

---

## Design Phase References

Read these **before designing**, not after. The concern column tells you when each applies.

### Domain model and game AI design

| Concern | Read first |
|---------|-----------|
| Designing a new entity, record, or SC2 domain concept | `quarkmind.md` — does QuarkMind already own it? `PLATFORM.md` capability ownership table — does the foundation own it? |
| Adding a new `Intent` subtype (sealed `Intent permits ...`) | Update `Intent.java` permits clause AND every switch expression over `Intent` in the same commit — GE-20260418-9b272f; sealed-type exhaustiveness breaks across the codebase the moment the permits clause changes |
| SC2 physics constants (train times, costs, armour, income) | Calibrate from replay data, not from formula — protocol `docs/protocols/sc2data-train-times-require-calibration.md`; run `SC2TrainTimeCalibrationTest` |
| Economy accuracy diagnosis or investigation | **Read `docs/sc2-physics-constants.md` FIRST** — check resolved-issues index before investigating. Many issues have been root-caused and fixed in prior sessions. Run `DualRunCalibrationTest` for current accuracy numbers |
| SC2 unit attributes (LIGHT/ARMORED/BIOLOGICAL/etc.) | Calibrate from game data — protocol `docs/protocols/sc2data-unit-attributes-require-calibration.md`; run `SC2DataAttributeCalibrationTest` (report profile) |
| Plugin seam placement (`agent/plugin/` vs `plugin/`) | Seam *interfaces* in `agent/plugin/`; active *implementations* in `plugin/`. Never add game logic to the seam interfaces. |

### Foundation integration

| Concern | Read first |
|---------|-----------|
| casehub-engine (CaseFile, TaskDefinition, `AgentOrchestrator`) | `../parent/docs/repos/casehub-engine.md` |
| casehub-qhorus (typed COMMAND/RESPONSE between plugin agents) | `../parent/docs/repos/casehub-qhorus.md` |
| casehub-ledger (audit trail for agent decisions, trust scoring) | `../parent/docs/repos/casehub-ledger.md` |
| Drools (strategy, tactics, scouting rule engines) | `docs/library-research.md` — Drools evaluation and integration rationale |
| Quarkus Flow (durable economics execution) | ADR-0001 in `docs/adr/` — placement decision |
| Boundary check — game domain or foundation? | `PLATFORM.md` application tier rule |

### Testing

| Concern | Read first |
|---------|-----------|
| Unit test vs `@QuarkusTest` | Testing Patterns in this CLAUDE.md — never `@QuarkusTest` for tests that can be plain JUnit; boot cost is significant |
| EmulatedGame physics change | Run `mvn test -pl quarkmind-sc2 -Pbenchmark` before and after — `GameLoopBenchmarkTest`; paste results in `docs/benchmarks/` |
| Replay validation accuracy | Run `mvn test -pl quarkmind-sc2 -Preport` for the full divergence report before closing any issue that changes EmulatedGame physics |
| Playwright visual tests | `mvn test -pl quarkmind-sc2 -Pplaywright` — requires Chromium; run after any change to `visualizer.js`, `GameState`, or the domain model |

---

## Architecture Record

`ARC42STORIES.MD` (project root) is the permanent architecture record — §1–§13 per the Arc42Stories CaseHub Profile. Migration from `LAYER-LOG.md` is complete (#166).

**Harness/SC2 boundary:** `ARC42STORIES.MD` covers the harness layer only (`AgentOrchestrator`, `CaseFile`, plugin seam interfaces, foundation integration). The SC2 emulation layer (`EmulatedGame`, `ReplayValidationHarness`, SC2 physics) is domain-specific and outside the architecture record scope.

---

## Development Commands

**Build (all modules):**
```bash
mvn compile
```

**Build (SC2 only):**
```bash
mvn compile -pl quarkmind-sc2
```

**Test (all modules):**
```bash
mvn test
```

**Test (SC2 only):**
```bash
mvn test -pl quarkmind-sc2
```

**Test (core only):**
```bash
mvn test -pl quarkmind-core
```

**Test (QuarkVille — all modules):**
```bash
mvn test -pl quarkmind-ville
```

**Test (QuarkVille server only):**
```bash
mvn test -pl quarkmind-ville/quarkmind-ville-server
```

**Run (QuarkVille server):**
```bash
mvn quarkus:dev -pl quarkmind-ville/quarkmind-ville-server
# WebSocket endpoint at ws://localhost:8090/ws/ville
```

**Test (Chat — all modules):**
```bash
mvn test -pl quarkmind-chat/quarkmind-chat-protocol,quarkmind-chat/quarkmind-chat-agent
```

**Test (Chat agent only):**
```bash
mvn test -pl quarkmind-chat/quarkmind-chat-agent
```

**Test (single class):**
```bash
mvn test -pl quarkmind-sc2 -Dtest=SimulatedGameTest -q
```

**Setup (classifier venv):**
```bash
cd quarkmind-classifier && python3 -m venv .venv && .venv/bin/pip install -e '.[dev]'
```

**Test (classifier):**
```bash
cd quarkmind-classifier && PYTHONPATH=. .venv/bin/python3 -m pytest tests/ -v
```

**Train (classifier — requires data in data/combined/):**
```bash
cd quarkmind-classifier && PYTHONPATH=. .venv/bin/python3 -m src.run_pipeline --data combined
```

**Train binary detectors (classifier — requires data in data/full/):**
```bash
cd quarkmind-classifier && PYTHONPATH=. .venv/bin/python3 -m src.train_binary --data full
```

**Compare binary vs multi-class (classifier — requires trained models in models/ and output/detectors/):**
```bash
cd quarkmind-classifier && PYTHONPATH=. .venv/bin/python3 -m src.compare_detectors --data full
```

**Coverage gap analysis (classifier — requires reconstituted data in data/reconstituted/):**
```bash
cd quarkmind-classifier && PYTHONPATH=. .venv/bin/python3 -m src.coverage_gaps
```

**Cross-version validation (classifier — requires tournament data and ONNX models):**
```bash
cd quarkmind-classifier && PYTHONPATH=. .venv/bin/python3 -m src.cross_version_validation --write-report
```

**Reconstitute replays (classifier — requires reconstituted data in data/reconstituted/):**
```bash
cd quarkmind-classifier && PYTHONPATH=. .venv/bin/python3 -m src.reconstitution_pipeline
```

**Run (mock mode, no SC2 needed):**
```bash
mvn quarkus:dev -pl quarkmind-sc2
# Game loop starts automatically on boot (MockStartupBean)
```

**Run (replay mode, no SC2 needed):**
```bash
mvn quarkus:dev -pl quarkmind-sc2 -Dquarkus.profile=replay
# Default replay: Nothing_4720936.SC2Replay — override with -Dstarcraft.replay.file=...
```

**Build jar for Electron viewer (must use replay profile — @IfBuildProfile("replay") is build-time):**
```bash
mvn package -pl quarkmind-sc2 -DskipTests -Dquarkus.profile=replay -q
```

**Launch Electron viewer:**
```bash
cd electron-app && npm start
```

**Rebuild webui (Lit components only — Quinoa auto-rebuilds on `quarkus:dev`):**
```bash
cd quarkmind-sc2/src/main/webui && npm run build
```

**NEVER redirect Quarkus server stdout to a file without size limits.**
The game loop logs every tick; an overnight run fills the disk.
- Wrong: `mvn quarkus:dev ... > /tmp/server.log 2>&1 &`
- Right: `mvn quarkus:dev ...` (console only — Ctrl+C to stop)
- Right for background: `mvn quarkus:dev ... > /dev/null 2>&1 &`
- If you need logs in background: use the profile's `quarkus.log.file.*` config (already rotation-capped at 4G globally).

**Run (emulated physics, no SC2 needed):**
```bash
mvn quarkus:dev -pl quarkmind-sc2 -Dquarkus.profile=emulated
# Opens visualizer at http://localhost:8080/visualizer.html
# Logs to /tmp/quarkmind-emulated.log (rotation configured — max 20M, 3 backups)
```

**Stopping emulated mode / cleaning log files:**
```bash
# Always kill Java BEFORE deleting log files.
# Deleting /tmp/quarkmind-emulated.log while Java has it open leaves an invisible
# open file descriptor — disk space is not freed until the JVM exits.
# Symptoms: du shows nothing, but df shows disk full. Visible via: lsof -c java | grep deleted
pkill -f 'quarkus:dev' && sleep 2 && rm -f /tmp/quarkmind-emulated.log*
```

**Run (real SC2):**
```bash
mvn quarkus:dev -pl quarkmind-sc2 -Dquarkus.profile=sc2
```

**Run (real SC2, multi-game — plays N games in sequence):**
```bash
mvn quarkus:dev -pl quarkmind-sc2 -Dquarkus.profile=sc2 -Dstarcraft.sc2.game-count=10
# Logs to /tmp/quarkmind-sc2.log — each game result logged as [MultiGame]
# Replays saved by SC2 to ~/Library/Application Support/Blizzard/StarCraft II/Accounts/*/Replays/
```

**If `quarkus:dev` fails with `ClassTooLargeException`:** run `mvn clean` first. Occurs after large additions to enums or switch statements cause the Quarkus-generated startup class to exceed JVM bytecode limits. Clean removes the stale augmentation cache.

## Quarkus Profiles

| Profile | SC2 needed | Purpose |
|---|---|---|
| `%mock` (default) | No | Development and unit testing against SimulatedGame |
| `%emulated` | No | Physics simulation — EmulatedGame with real mechanics (movement, combat, enemy active AI) |
| `%emulated-sc2` | No | Full-stack testing — SC2 protocol over EmulatedGame physics |
| `%replay` | No | Agent loop against a real `.SC2Replay` — observe-only |
| `%sc2` | Yes | Real SC2 integration |
| `%test` | No | @QuarkusTest — scheduler disabled |
| `%coach` | No | Coach mode — human plays, AI observes and advises via coaching pipeline |
| `%prod` | — | Production — QA endpoints stripped |

## Testing Patterns

**Full test catalog:** `docs/guides/test-catalog.md` — complete listing of all unit, integration, playwright, playbook, calibration, report, and diagnostic tests with descriptions and run commands.

**Key conventions:**
- **Unit tests** — instantiate classes directly via `new`, no CDI. Package-private static methods on CDI beans are tested from the same package — make them `static` (not `private`).
- **Integration tests** (`@QuarkusTest`) — use `@Inject`; scheduler is disabled — call `orchestrator.gameTick()` directly. L6 note: inject concrete `DroolsStrategyTask` (not `StrategyTask` interface) when testing a specific strategy impl.
- **Playwright render tests** — `@Tag("browser")`, excluded from default run. Install Chromium once: `mvn exec:java -pl quarkmind-sc2 -e -D exec.mainClass=com.microsoft.playwright.CLI -D exec.args="install chromium"`. Run: `mvn test -pl quarkmind-sc2 -Pplaywright`.
- **Playbook calibration** — `SC2PlaybookCalibrationTest` runs economy-only playbooks against EM; `DualRunCalibrationTest` compares against recorded SC2 baselines.
- **Report tests** (`-Preport`) — accuracy baselines, divergence reports, feature extraction. Excluded from default run.
- **Diagnostic tests** (`-Pdiagnostic`) — deep-dive per-worker, per-tick traces for specific issues. Excluded from default run.
- Excluded from default surefire run via `excludedGroups=benchmark,browser,report,diagnostic`
- **Never use `@QuarkusTest` for tests that can be plain JUnit** — boot cost is significant.

## Native Quarkus — Policy

**Native mode is the end goal, but pragmatism comes first.**

Non-native dependencies and implementations are acceptable at any phase provided they are:
1. **Self-contained** — encapsulated behind a CDI interface or plugin seam
2. **Decoupled** — the rest of the system is unaware of the non-native implementation detail
3. **Tracked** — recorded in `NATIVE.md` with a note on what would be needed to replace them

**Do not block progress on native compatibility. Do block native builds from shipping until `NATIVE.md` shows all critical dependencies resolved.**

See `NATIVE.md` for the per-dependency compatibility tracker.

## Code Organisation

```
quarkmind/                           <- parent POM
├── quarkmind-core/                  <- agency framework (SPIs, needs, intents)
│   src/main/java/io/quarkmind/agency/
│     AgencyLoop, AgencyContext, AgencyPhase
│     spi/          WorldBridge<P,I>, WorldPerception
│     intent/       Intent (marker), IntentQueue<I>
│     needs/        NeedState, NeedDefinition, DispositionNeedModifier
│     task/         TaskDefinition (plugin contract — requires/activateIf/execute/produces)
│     context/      MapCaseContext (read-only), MutableMapCaseContext (writable + mutations)
│     milestone/    MilestoneTracker, MilestoneSession (fire-once tracking)
│     session/      AgencySession (UUID session identity)
│     spatial/      NavigationSPI, VisibilitySPI<E>, SpatialMemory
│     interaction/  InteractionTrigger, InteractionPipeline, TriggerEvent
│     moment/       MomentDetector, MomentEvent
│     llm/          LlmRequestQueue, LlmRequest, LlmPriority
├── quarkmind-sc2/                   <- StarCraft II (all SC2-specific code)
│   src/main/java/io/quarkmind/
│     domain/              Plain Java records — no framework deps
│     sc2/                 SC2Engine seam — IntentQueue, sealed Intent, SC2WebSocketCodec
│     sc2/real/            Live SC2 — QuarkusSC2Transport, SC2BotAgent, ObservationTranslator
│     sc2/emulated/server/ EmulatedSC2Server — SC2 protocol over EmulatedGame
│     sc2/mock/            SimulatedGame, MockGameObserver, ScenarioLibrary
│     sc2/detector/        DetectorOrchestrator, DetectorRegistry, SC2NetworkBuilder, TemporalAssessmentTracker
│     agent/               QuarkMindCaseHub, QuarkMindCaseFile, GameStateTranslator, AgentOrchestrator
│     agent/plugin/        Plugin seam interfaces (StrategyTask, EconomicsTask, etc.)
│     agent/cbr/           SC2GameCbrCase, SC2CbrRetentionObserver, SC2StrategyRouterTask
│     plugin/              DroolsStrategyTask, FlowEconomicsTask, DroolsTacticsTask
│     plugin/scouting/     DroolsScoutingTask, PatternClassificationRuleUnit
│     plugin/tactics/      GOAP planning + CDI strategy interfaces
│     plugin/coaching/     CoachingTriggerBuilder, CoachingWorkerFactory, CoachingStyle
│     plugin/flow/         EconomicsFlow, EconomicsDecisionService
│     qa/                  QA REST endpoints (@UnlessBuildProfile("prod"))
│     playbook/            SC2PlaybookRunner, SC2DeliveryHandler (7 actions: train/build/research/morph/ability/calldown/assert)
│     qa/workbench/        WorkbenchSocket, CoachingAcknowledgmentHandler
│   src/main/webui/        Vite + Lit components (Quinoa-managed)
│     workbench/           qm-pattern-page, qm-coaching-page, qm-strategy-page, qm-commentary-page
├── quarkmind-ville/                 <- QuarkVille — Sims-like 3D life simulation
│   ├── quarkmind-ville-protocol/    <- shared message types (VilleIntent, VillePerception)
│   ├── quarkmind-ville-server/      <- game server (world state, game tick, WebSocket)
│   ├── quarkmind-ville-agent/       <- agent client (AgencyLoop, WorldBridge, LLM)
│   └── godot/                       <- Godot 4 visual client
├── quarkmind-chat/                  <- Platform-agnostic chat bot harness (#279)
│   ├── quarkmind-chat-protocol/     <- shared types (ChatIntent, ChatPerception, WakeReason)
│   └── quarkmind-chat-agent/        <- agency loop, world bridge, Discord adapters, multi-character manager
│       CharacterContext             <- per-character identity + perception state
│       ChatCharacterManager         <- manages N characters, routes ticks per agentId
│       ChatAgencyLoop               <- stateless loop — reactive (LLM) + proactive (InnerLifeOrchestrator)
│       CharacterConfig              <- per-character config record (agentId, token, channels)
├── quarkmind-classifier/              <- SC2 strategy classifier training pipeline
│   src/                               config, train, model, normalize, feature_engineering,
│                                      sc2egset_extractor, labelling/, fog_of_war, dataset
│   tests/                             pytest test suite (76 tests)
│   docker/sc2-restore/                SC2 headless tracker restoration tooling
├── quarkmind-dataset/               <- Python data pipeline for commentary training dataset (#249)
│   src/                             parse_replays, extract_state, extract_subtitles, align, segment, pipeline, estimate_offsets, catalog, curate_iem10, vod_matcher, catalog_builder, download_sc2egset, quality_scorer, batch_pipeline, export_examples, embed
│   catalog/                         tournament-catalog.yaml, matches/ (replay→VOD mapping)
│   tests/                           pytest test suite (102 tests)
├── quarkmind-minecraft/             <- Minecraft agent (stub)
├── quarkmind-evennia/               <- MUD agent (stub)
├── quarkmind-sonaria/               <- Roblox/Sonaria agent (stub)
└── quarkmind-godot-mcp/             <- Godot EditorPlugin MCP (stub)
```

## Plugin Architecture

Each plugin seam (`StrategyTask`, `EconomicsTask`, `TacticsTask`, `ScoutingTask`) is a CDI interface extending both the poc's `io.casehub.core.TaskDefinition` (Phase 1 bridge) and QuarkMind's own `io.quarkmind.agent.TaskDefinition` (new engine API). Implementations provide `execute(CaseContext)`, `activateIf()`, `requires()`, `produces()` alongside Phase 1 bridge methods that delegate to them. Swap an implementation by providing a new `@ApplicationScoped @CaseType("starcraft-game")` bean — no wiring changes elsewhere. The Phase 1 bridge `canActivate(CaseFile)` delegates to `testActivation(new CaseFileContext(caseFile))` — a default method on `TaskDefinition` that combines `requires()` key-presence and `activateIf()` extra gates, mirroring Phase 2 SequenceWorker semantics. For unit tests, construct a `CaseContext` via `new MapCaseContext(Map.of(...))` — a plain read-only `CaseContext` backed by a map, no database or CaseFile needed. For tests that need full CaseFile lifecycle: `new CaseFileContext(new InMemoryCaseFileRepository().create("starcraft-game", data, PropagationContext.createRoot()))`. `activateIf()` must only declare CDI-injected gates (selector, broker); key-presence gates belong in `requires()`. See protocol PP-20260603-cefed9.

## Writing Style Guide

**The writing style guide at `~/claude-workspace/writing-styles/blog-technical.md` is mandatory for all blog and diary entries.** Load it in full before drafting. Complete the pre-draft voice classification (I / we / Claude-named) before generating any prose.

## Architecture Decision Records

`docs/adr/` holds ADRs for significant architectural choices. Reference ADR-0001 (Quarkus Flow placement) when deciding where new framework integrations belong.

## Performance Benchmarking

Six benchmark tests run via `mvn test -pl quarkmind-sc2 -Pbenchmark`:
- `GameLoopBenchmarkTest` — per-phase tick timings across the full plugin chain (MockEngine, %test profile). Run before/after any change that could affect game loop latency; paste results into `docs/benchmarks/`.
- `EmulatedGameBenchmarkTest` — EmulatedGame full-tick throughput with realistic combat load (PROTOSS_4GATE, A* pathfinding active). Plain JUnit — measures physics tick rate, not harness dispatch. Package: `io.quarkmind.sc2.emulated`. Run via `mvn test -pl quarkmind-sc2 -Pbenchmark -Dtest=EmulatedGameBenchmarkTest`.
- `ScoutingCalibrationTest` — runs all replay datasets to 3-min mark and prints enemy unit count statistics per matchup.
- `PatternClassificationCalibrationTest` — `@QuarkusTest` that runs `PatternClassificationRuleUnit` against AI Arena + IEM10 replays, asserts >= 70% accuracy for rush and air-threat archetypes at 3-min mark.
- `ExpansionLocationCalibrationTest` — validates `CLUSTER_RADIUS=12.0` against 59 replays (30 IEM10 + 29 AI Arena); asserts each map produces 4-20 expansion locations.
- `MapControlCalibrationTest` — validates `EXPANSION_CONTROL_RADIUS=10.0` against IEM10 + AI Arena replays; measures base-building-to-expansion-centroid distances, asserts >= 90% match rate.

**When to run `GameLoopBenchmarkTest`:**
- Adding or modifying a plugin
- Changing `AgentOrchestrator.gameTick()` or `caseEngine.createAndSolve()` timeout
- Adding new Drools rules or growing the fact base significantly
- Any change to `EmulatedGame.tick()` physics
- After a dependency upgrade (Drools, Quarkus Flow, CaseHub)

## Key Conventions

- **Domain model** (`domain/`) must remain plain Java — no CDI, no Quarkus imports, no framework dependencies.
- **SC2 interfaces** (`sc2/`) are contracts only — no implementation logic.
- **QA endpoints** (`qa/`) carry `@UnlessBuildProfile("prod")` — they must never appear in production.
- **`SimulatedGame`** is the living specification of SC2 behaviour. When real SC2 surprises us, update `SimulatedGame` to replicate the quirk and write a test.
- **`QuarkMindCaseFile`** holds all CaseFile key constants. Never use raw string keys elsewhere.
- **CaseFile key namespaces:** `game.*` for SC2 observation state, `agent.*` for plugin-written reasoning state.
- **Commit attribution:** Do not add `Co-Authored-By` trailers to commits.

## Project Artifacts

| Path | What it is |
|------|------------|
| `CLAUDE.md` | Project conventions (build, test, naming) |
| `docs/adr/` | Architecture decision records |
| `docs/DESIGN.md` | Design document |
| `docs/protocols/` | Quarkmind-specific standing rules (SC2 domain) — platform protocols are in casehubio/garden/docs/protocols/ |

## Work Tracking

**Issue tracking:** enabled
**GitHub repo:** casehubio/quarkmind
**Changelog:** GitHub Releases (run `gh release create --generate-notes` at milestones)

**Automatic behaviours (Claude follows these at all times in this project):**
- **Before implementation begins** — check if an active issue or epic exists. If not, run issue-workflow Phase 1 to create one **before writing any code**.
- **Before writing any code** — check if an issue exists. If not, draft one and assess epic placement before starting.
- **Before any commit** — run issue-workflow Phase 3 to confirm issue linkage.
- **All commits should reference an issue** — `Refs #N` (ongoing) or `Closes #N` (done). If the user explicitly says to skip, ask once to confirm before proceeding.

---

## Reference Only — Lookup When Needed

### Blog Resources

**SC2 Image Index:** `docs/sc2-image-index.md` — Liquipedia URLs for all Protoss units/buildings, race icons, assets in `docs/blog/assets/`. Check before searching the web.

**Replay Index:** `replays/replay-index.md` — IEM10, AI Arena, IEM PyeongChang, ASUS ROG, DreamHack Dallas, Esports World Cup, FEL Cracow datasets.

### SC2 Replay Data Sources
| Source | URL | What it has | Access |
|---|---|---|---|
| **Spawning Tool** | `https://lotv.spawningtool.com/replays/` | 3,400+ pages with filters; tournament packs on Google Drive | Free |
| **Spawning Tool Replay Packs** | `https://lotv.spawningtool.com/replaypacks/` | Curated tournament packs 2015–2026 | Free (Google Drive) |
| **Liquipedia SC2** | `https://liquipedia.net/starcraft2/Main_Page` | Brackets, players, VODs, replay pack links | Free |
| **SC2EGSet (Zenodo)** | `https://zenodo.org/records/14963484` | 17,930 pre-processed tournament replays (JSON) | Free (CC BY 4.0) |
| **AI Arena** | `https://aiarena.net` | Bot vs bot ladder replays | Account required |
| **Blizzard API** | Developer portal | Bulk ladder replay metadata + download | API key required (available) |
| **sc2replaystats** | `https://sc2replaystats.com` | Ladder replays, player stats | Account + 10 1v1 games |
| **drop.sc** | `https://drop.sc` | Individual replay hosting | Free, low volume |

**Check Spawning Tool replay packs first** before searching for SC2 replay data.
