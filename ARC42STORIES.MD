# QuarkMind — ARC42STORIES.MD

**Spec:** Arc42Stories v0.1
**Profile:** CaseHub — Application tier
**Profile ref:** `../parent/docs/arc42stories-casehub-profile.md` · fallback: `https://raw.githubusercontent.com/casehubio/parent/main/docs/arc42stories-casehub-profile.md`
**Prefix:** QM
**Status:** L1 conceptual + L2, L3, L4, L5, L6, L7 complete.

**How to read this document (2026-12-13):** chapters and layer entries (§9, and the decisions in §10) record what was built at the time and keep the names of that time. These have since been replaced:

| Named here | Today | Since |
|---|---|---|
| `caseEngine.createAndSolve()`, `CaseFileContext`, `casehub-core` | `QuarkMindCaseHub.signalAndAwaitSync()`, `MutableMapCaseContext`, `casehub-engine` | 2026-07-02 (#207) |
| `QuarkMindTaskRegistrar`, `TaskDefinitionRegistry` | `QuarkMindCaseHub` injects `Instance<TaskDefinition>`; `TickOrchestratorWorker` runs the plugins in ID-prefix order | 2026-07-02 (#207) |
| `StrategyTrustRouter`, `StrategyTrustObserver`, `StrategySelector` | `SC2StrategyRouterTask` writes `STRATEGY_SELECTED_ID`; each strategy's `activateIf()` compares it with its own ID | 2026-07-17 (#192) |
| `GameOutcomeRecorder` | `MilestoneOutcomeRecorder`, `AdvisoryMilestoneOutcomeRecorder` | 2026-07-05 (#191) |
| `RealSC2Client`, `MockGameObserver` and the other observer/dispatcher classes | `RealSC2Engine` with `QuarkusSC2Transport`, `MockEngine` | 2026-04-06, 2026-06 (#185) |
| "single module" | multi-module Maven build, see `MODULES.md`; the paths here are inside `quarkmind-sc2` | 2026-08-14 (#272) |

---

## §1 Introduction and Goals

### Description

QuarkMind is an **agentic harness for StarCraft II game AI** built on the CaseHub platform. It coordinates four specialist plugins — strategy, economics, tactics, scouting — via the CaseHub engine's blackboard and plugin dispatch. Each game tick, `GameTickExecutor` fills a `CaseFile` map with SC2 observation state and calls `QuarkMindCaseHub.signalAndAwaitSync()`, which runs the plugins in order against the shared blackboard. Plugins write their reasoning state back to the `CaseFile`; `AgentOrchestrator` drains the `IntentQueue` and issues SC2 commands.

QuarkMind has two distinct layers: the **harness layer** (`AgentOrchestrator`, `CaseFile`, plugin seam interfaces, foundation integration) and the **SC2 emulation layer** (`EmulatedGame`, `ReplayValidationHarness`, SC2 physics). This document covers the harness layer only. The SC2 emulation layer is domain-specific and is documented in `docs/DESIGN.md` and, for the worker economy, physics and calibration, in `docs/sc2-physics-constants.md`.

**GitHub:** `casehubio/quarkmind`

### Stakeholders

| Stakeholder | Interest |
|---|---|
| Game agent | Produces SC2 commands each tick via plugin coordination |
| Plugin authors | Implement specialist reasoning behind the `@CaseType("starcraft-game")` seam |
| Platform team | Validates CaseHub harness pattern at game-loop (22Hz) granularity |
| Architects / developers | Understand how to replicate the harness pattern in a different domain |

### Quality Goals

| Priority | Goal | Scenario |
|---|---|---|
| 1 | Plugin attribution | Every SC2 command traceable to the plugin that produced it |
| 2 | Formal DECLINE | A plugin outside its scope declares it structurally — no silent no-op |
| 3 | Content-driven dispatch | Plugins fire on blackboard conditions, not tick order |
| 4 | Trust-weighted routing | Repeated high-quality plugin outcomes earn dispatch priority |
| 5 | Game-loop latency | Full plugin dispatch completes within the 500ms tick interval |

### Artifact Schema

| Artifact type | Format | Example | Where it lives |
|---|---|---|---|
| Improvement log entry | `QM-NNN` | `QM-042` | `docs/PROGRESS.md` |
| Issue | `#NNN` or `casehubio/quarkmind#NNN` | `#155` | GitHub Issues |
| Garden entry | `GE-YYYYMMDD-XXXXXX` | `GE-20260418-9b272f` | `~/.hortora/garden/` |
| Protocol | `PP-YYYYMMDD-XXXXXX` | `PP-20260601-5fa812` | `casehub-parent/docs/protocols/` |
| ADR | `ADR-NNNN` | `ADR-0007` | `docs/adr/` |
| Blog entry | `YYYY-MM-DD-[initials]NN-title` | `2026-04-06-mdp01-day-zero` | workspace `blog/` |
| Design spec | `YYYY-MM-DD-topic-design` | `2026-05-30-terran-zerg-emulated-mechanics-design` | `docs/specs/` |

---

## §2 Constraints

### Platform

| Constraint | Value | Rationale |
|---|---|---|
| Java version | Java 21 (on Java 26 JVM) | Java 21 language features; JVM 26 for performance |
| Framework | Quarkus 3.39.3 | Ecosystem-wide version lock |
| Native target | GraalVM 25 | Production native image goal; non-native deps tracked in `NATIVE.md` |
| Build tool | Maven (not `./mvnw`) | Use system `mvn` |

```bash
JAVA_HOME=$(/usr/libexec/java_home -v 26) mvn clean install
```

### Architectural

- **Production-first constraint:** Before writing any class, apply: "Would this class exist in a production SC2 agent that does not include any later layer?" If no — do not build it.
- **Module structure:** the SC2 application is one Quarkus module, `quarkmind-sc2`, without an `api/`/`app/` split; the domain-neutral agency framework is in `quarkmind-core` (see `MODULES.md`). CDI displacement operates at the plugin level via `@CaseType` qualifier, not via `@DefaultBean`/`@Alternative` chain.
- **Harness/SC2 boundary:** Game knowledge (unit stats, build timings, physics) belongs in QuarkMind. Case lifecycle, binding conditions, trust, audit belong in the foundation.
- **Layering rule:** SC2 mechanics belong here. Foundation primitives (cases, commitments, trust, audit) are never re-implemented here.

### Dependencies

| Dependency | Status |
|---|---|
| `casehub-engine` + `casehub-engine-persistence-memory` | 0.4-SNAPSHOT from GitHub Packages or a local Maven install |
| `drools-quarkus` + `drools-ruleunits-api/impl` 10.1.0 | ✅ Native-compatible (Executable Model) |
| `quarkus-flow` | ✅ Quarkus-native |
| `ocraft-s2client-protocol` | 🔲 Not verified — protobuf-java + jackson only; no Vert.x/RxJava2 (#185 removed transport layer). Tracked in `NATIVE.md`. |
| `scelight-mpq` + `scelight-s2protocol` | ❌ JVM-only — tracked in `NATIVE.md` |
| `casehub-agency` | ✅ Pure Java — provides generic summarisation framework types (`io.casehub.agency.summarisation`): `EventLevel`, `LevelEvent`, `WindowPolicy`, `EventAccumulator`, `EventStreamBus`, `Summariser`, `SummarisationRunner`. Extracted via casehubio/agency#27. |

---

## §3 Context and Scope

```mermaid
C4Context
  title QuarkMind — System Context
  Person(agent, "Game Agent", "Issues SC2 commands each game tick via plugin coordination")

  System(quarkmind, "QuarkMind", "CaseHub harness for SC2 game AI — coordinates strategy, economics, tactics, scouting plugins via CaseEngine blackboard; issues real SC2 commands")

  System_Ext(sc2, "StarCraft II", "Real-time strategy game; issues commands via ocraft s2client protobuf API")
  System_Ext(foundation, "CaseHub Foundation", "casehub-engine, casehub-qhorus, casehub-ledger — harness primitives")
  System_Ext(emulated, "EmulatedGame / ReplayEngine", "SC2 physics simulation and replay playback — dev/test profiles only")

  Rel(agent, quarkmind, "game decisions")
  Rel(quarkmind, sc2, "SC2 commands via ocraft", "protobuf")
  Rel(quarkmind, foundation, "plugin dispatch, audit, messaging")
  Rel(quarkmind, emulated, "dev/test profiles — %emulated, %replay")
```

### Boundary Rules

**QuarkMind harness owns:** `AgentOrchestrator`, `GameStateTranslator`, `QuarkMindCaseFile` key constants, plugin seam interfaces (`StrategyTask`, `EconomicsTask`, `TacticsTask`, `ScoutingTask`), active plugin implementations, `IntentQueue` drain, SC2 command translation. Trust thresholds for game domains (when L6 lands).

**SC2 emulation layer owns:** `EmulatedGame`, `RaceModel`, `ReplayValidationHarness`, `ReplaySimulatedGame`, `SC2Data`, all SC2 physics — not part of the harness architecture record.

**Foundation owns:** case lifecycle, binding conditions, plugin DECLINE/FAILURE routing, inter-plugin messaging (qhorus), audit trail and trust scoring (ledger).

See `../parent/docs/PLATFORM.md` Capability Ownership table for the full boundary map.

---

## §4 Solution Strategy

### Core Architectural Patterns

| Pattern | QuarkMind expression |
|---|---|
| **Hexagonal** | Plugin seam interfaces in `agent/plugin/`; active implementations in `plugin/`; `SC2Engine` seam abstracts real/emulated/replay SC2 |
| **Strategy** | Each plugin seam accepts any `@CaseType("starcraft-game") @ApplicationScoped` implementation — swap without touching `AgentOrchestrator` |
| **Blackboard** | `CaseFile` per-tick shared state; all plugins read from and write to the same map; no direct inter-plugin calls |
| **Event-Driven** | `@Scheduled gameTick()` drives the loop; `@ObservesAsync` for any asynchronous plugin outcomes |

See `../parent/docs/ARCHITECTURE.md` for full pattern definitions and invariants.

### Layer Taxonomy

QuarkMind follows the CaseHub harness integration sequence with one deviation: `casehub-engine` was integrated first (L2), before qhorus and ledger. `casehub-work` is not used — there are no human task lifecycle requirements in a game agent.

| Layer | Foundation module | Reading order | Build status |
|---|---|---|---|
| Naive Game Loop | *(none — conceptual baseline)* | L1 | Conceptual only — never deployed |
| casehub-engine | `casehub-engine` + `casehub-persistence-memory` | L2 | ✅ complete (#28, #139) |
| casehub-qhorus | `casehub-qhorus` | L3 | ✅ complete (#155) |
| casehub-ledger | `casehub-ledger` (lightweight mode — casehubio/ledger#114) | L4 | ✅ complete (#156) |
| Adaptive plugin selection | `casehub-engine` binding conditions | L5 | ✅ complete (#157) |
| Trust routing | `casehub-ledger` + QuarkMind-native `StrategyTrustRouter` (Bayesian Beta CAPABILITY per opponent context; `casehub-engine-ledger` not used — no `casehub-engine` integration; EigenTrust inert, ADR-0009) | L6 | ✅ complete (#158) |
| Comparison baseline | *(none — analysis only)* | L7 | ✅ complete (#159) |

**Note on reading vs build order:** L2 was built first because the CaseEngine blackboard was the architectural priority. L3–L7 follow the CaseHub integration sequence. Layer ordering above is reading order (learning progression); build order is reflected in the blog entries.

### `@CaseType` CDI Qualification — the QuarkMind Displacement Pattern

QuarkMind has no `api/`/`app/` module split and does not use `@DefaultBean`. Plugin displacement uses `@CaseType("starcraft-game")` qualifier: `CaseEngine` selects the active implementation by qualifier match. Each layer adds or replaces a `@ApplicationScoped @CaseType("starcraft-game")` implementation behind the seam interface. `QuarkMindCaseHub` injects `Instance<TaskDefinition>`, which prevents Arc bean pruning.

```java
// Plugin seam — zero logic; extends TaskDefinition
public interface StrategyTask extends TaskDefinition {}

// Active implementation — @CaseType makes CaseEngine select it
@ApplicationScoped
@CaseType("starcraft-game")
public class DroolsStrategyTask implements StrategyTask { ... }
```

This differs from devtown's `@DefaultBean` pattern: there is no baseline bean that remains displaced — each layer ships exactly one active implementation per seam.

### Chapter Sequencing Rationale (summary — full rationale in §9.2)

- C1 before C2: blackboard (L2) is the runtime substrate; qhorus inter-plugin messaging depends on it
- C2 before C3: layer sequence — L3 (typed inter-plugin channels) precedes L4 (ledger) in delivery order; no runtime dependency between the broker and the auditor
- C3 before C4: layer sequence — L4 (ledger/outcome tracking) precedes L5 (adaptive plugin selection) in delivery order; no runtime dependency between `PluginOutcomeAuditor` and the requires()/activateIf() dispatch gates
- C4 before C5: C5 extends C4's `activateIf()` gate mechanism — `DroolsStrategyTask` gains `strategySelector.isSelected()` to enforce exactly-one-strategy-per-tick across competing implementations; the gate framework must exist before trust routing can add to it
- L2 built before L3–L7 in actual delivery: Chapter ordering is reading order, not build order

---

## §5 Building Block View

### Layer Architecture View

Current delivery state — L1 (conceptual) and L2 (complete). L3–L7 added as Chapters C2–C6 ship.

```mermaid
C4Container
  title QuarkMind — Layer Architecture (current delivery state: L2)

  Person(agent, "Game Agent", "Game decisions each tick")

  Container_Boundary(b1, "Layer: Naive Game Loop (L1 — conceptual baseline)") {
    Container(naive, "Hypothetical naive loop", "Java", "tick → observe → call each plugin directly → dispatch; no blackboard, no binding conditions")
  }

  Container_Boundary(b2, "Layer: casehub-engine (L2 — active)") {
    Container(orchestrator, "AgentOrchestrator", "Quarkus @Scheduled", "tick → translate → signalAndAwaitSync() → dispatch")
    Container(translator, "GameStateTranslator", "Pure Java", "GameState → Map<String,Object> CaseFile entries")
    Container(casefile, "QuarkMindCaseFile", "Pure Java constants", "All CaseFile key constants; game.* for observation, agent.* for reasoning")
    Container(registrar, "QuarkMindCaseHub", "Quarkus CDI", "Finds all plugins, orders them by ID prefix, runs them once per tick")
    Container(seams, "StrategyTask / EconomicsTask / TacticsTask / ScoutingTask", "CDI interfaces (agent/plugin/)", "Plugin seam interfaces extending TaskDefinition")
    Container(impls, "DroolsStrategyTask / FlowEconomicsTask / DroolsTacticsTask / DroolsScoutingTask", "@CaseType('starcraft-game')", "Active implementations — read/write CaseFile, populate IntentQueue")
  }

  Container_Boundary(b_sc2, "SC2 Engine Seam (all profiles)") {
    Container(sc2engine, "SC2Engine", "CDI interface", "tick() / observe() / dispatch() — unified seam; real/emulated/replay behind it")
  }

  Rel(agent, orchestrator, "gameTick() fires")
  Rel(orchestrator, sc2engine, "tick() + observe() + dispatch()")
  Rel(orchestrator, translator, "toMap(gameState)")
  Rel(orchestrator, impls, "via QuarkMindCaseHub.signalAndAwaitSync()")
  Rel(impls, casefile, "read game.* / write agent.*")
  Rel(registrar, seams, "injects at startup")
```

### QuarkVille Module Structure (quarkmind-ville)

First non-SC2 consumer of quarkmind-core agency SPIs. Client/server architecture — central Quarkus game server owns world state, AI agent clients connect via WebSocket.

```
quarkmind-ville/                          ← parent POM (aggregator)
├── quarkmind-ville-protocol/             ← shared message types
│   io.quarkmind.ville.protocol/
│     VilleIntent (sealed: Move, Talk, Rest, Emote) implements Intent
│     VillePerception implements WorldPerception
│     CharacterSnapshot, Position, VilleEvent
│     VilleClientMessage (sealed: Connect, IntentMessage, Thought)
│     VilleServerMessage (sealed: Perception, ObserverPerception, Result, ThoughtBroadcast)
├── quarkmind-ville-server/               ← game server (Quarkus)
│   io.quarkmind.ville.server/
│     WorldState, CharacterState, GameTick, VilleNeedDefinition
│     VilleSocket (@WebSocket /ws/ville), VilleServer (@ApplicationScoped)
│     PerceptionBuilder (range-filtered agent perception, observer perception)
├── quarkmind-ville-agent/                ← agent client (standalone)
│   io.quarkmind.ville.agent/
│     VilleWorldBridge implements WorldBridge<VillePerception, VilleIntent>
│     VilleAgencyLoop implements AgencyLoop (LLM-driven, no CaseEngine)
│     AgentRunner (main entry, virtual-thread multi-agent)
└── godot/                                ← Godot 4 visual client (observer)
```

quarkmind-core SPIs exercised: `WorldBridge`, `AgencyLoop`, `NeedState`, `NeedDefinition`, `DispositionNeedModifier`, `Intent`, `IntentQueue`, `AgencyContext`, `WorldPerception`.

### Package Structure of `quarkmind-sc2`

```
quarkmind-sc2/src/main/java/io/quarkmind/
  domain/              Plain Java records — no framework deps; always native-safe
  sc2/                 SC2Engine seam — IntentQueue, sealed Intent, game events
  sc2/real/            Live SC2: RealSC2Engine, QuarkusSC2Transport, SC2BotAgent, ObservationTranslator, ActionTranslator
  sc2/mock/            Mock SC2: SimulatedGame (scripted test oracle), MockEngine
  sc2/emulated/        Physics sim: EmulatedGame, EmulatedEngine, WorkerSimulation, RaceModel (SC2Data is in domain/)
  sc2/replay/          Replay: ReplayEngine, ReplaySimulatedGame, GameEventStream, AbilityMapping
  agent/               AgentOrchestrator, GameTickExecutor, QuarkMindCaseHub, GameStateTranslator, QuarkMindCaseFile
  agent/plugin/        Plugin seam interfaces (StrategyTask, EconomicsTask, TacticsTask, ScoutingTask)
  plugin/              Active plugin implementations
  plugin/drools/       Drools Rule Units: StrategyRuleUnit, TacticsRuleUnit, ScoutingRuleUnit, .drl files
  plugin/flow/         Quarkus Flow: EconomicsFlow, FlowEconomicsTask
  plugin/scouting/     Drools CEP scouting: DroolsScoutingTask, ScoutingSessionManager
  plugin/tactics/      GOAP planning + CDI strategy interfaces
  plugin/coaching/     Coach mode: CoachingTriggerBuilder, CoachingWorkerFactory, CoachingChannelBroker, CoachingComplianceEvaluator
  qa/                  QA REST endpoints — @UnlessBuildProfile("prod")
```

---

## §6 Runtime View

### Scenario — Per-tick blackboard dispatch (L2)

Each 500ms scheduler tick: `AgentOrchestrator` populates the `CaseFile` from SC2 observation state, dispatches all plugins via `caseEngine.createAndSolve()`, then drains `IntentQueue` to SC2 commands.

```mermaid
sequenceDiagram
  participant Sched as Quarkus Scheduler
  participant Orch as AgentOrchestrator
  participant SC2 as SC2Engine
  participant Trans as GameStateTranslator
  participant CE as CaseEngine
  participant Strat as DroolsStrategyTask
  participant Econ as FlowEconomicsTask
  participant Tact as DroolsTacticsTask
  participant Scout as BasicScoutingTask

  Sched->>Orch: gameTick() [concurrentExecution=SKIP]
  Orch->>SC2: tick()
  Orch->>SC2: observe()
  SC2-->>Orch: GameState
  Orch->>Trans: toMap(gameState)
  Trans-->>Orch: Map<String,Object> caseData [game.* keys]
  Orch->>CE: createAndSolve("starcraft-game", caseData, 5s)
  CE->>Strat: execute(CaseFile) [writes agent.strategy.current]
  CE->>Econ: execute(CaseFile) [reads ResourceBudget, writes spend decisions]
  CE->>Tact: execute(CaseFile) [reads agent.strategy.current, populates IntentQueue]
  CE->>Scout: execute(CaseFile) [writes agent.scouting.target]
  CE-->>Orch: CaseFile resolved
  Orch->>SC2: dispatch() [drains IntentQueue → ActionTranslator → SC2 commands]
```

**Not shown:** `@Scheduled(concurrentExecution = SKIP)` — if the previous tick's `createAndSolve()` has not completed, the next firing is silently skipped. This prevents tick accumulation under load.

### Scenario — Coach mode tick (game.mode = "coach")

In coach mode, `GameTickExecutor` gates off action plugins (strategy, tactics, economics, strategy-routing) via `activateIf()` predicates checking `game.mode`. Observation plugins (scouting, moment detection, summarisation) and commentary run in both modes. The coaching pipeline adds two per-tick operations: `CoachingComplianceEvaluator.evaluate()` checks open commitments against game state deltas, and `CoachingTriggerBuilder.build()` fires COMMAND triggers on coaching moments. Advisory triggers and milestone evaluation are suppressed.

---

## §7 Deployment View

```
Developer machine / CI:
  JAVA_HOME=$(/usr/libexec/java_home -v 26) mvn clean install

Quarkus profiles:
  %mock (default)  — SimulatedGame; no SC2 binary required
  %emulated        — EmulatedGame physics; Three.js visualizer at localhost:8080/visualizer.html
  %replay          — ReplayEngine (observe-only); agent loop against a .SC2Replay file
  %emulated-sc2    — RealSC2Engine against EmulatedSC2Server; no SC2 binary required
  %sc2             — RealSC2Engine via QuarkusSC2Transport; live SC2 binary required
  %coach           — mock engine, learned detector data mandatory; coach mode itself is quarkmind.game.mode=coach
  %test            — @QuarkusTest; scheduler disabled; gameTick() called directly
  %prod            — QA endpoints stripped (@UnlessBuildProfile("prod"))

Native image target:
  GraalVM 25; non-native deps (scelight) tracked in NATIVE.md
  ocraft-s2client-bot/api removed (#185); ocraft-s2client-protocol (protobuf + jackson) needs native verification
  Build: mvn package -Dnative (scelight blocks native; ocraft transport blocker eliminated by #185)

Electron wrapper (optional):
  electron/ (visualizer): npm start opens an OS window on a Quarkus that already runs on port 8080
  Starting Quarkus from electron/ or electron-app/ is broken: both look for a jar of the former single-module build (#932)
  Build jar for Electron: mvn package -DskipTests -Dquarkus.profile=replay
```

**Log rotation:** `%emulated` profile caps at 20M, 3 backups at `/tmp/quarkmind-emulated.log*`. Never redirect `quarkus:dev` stdout to a file without size limits — game loop logs every tick.

---

## §8 Crosscutting Concepts

### Protocol References

| Concern | Protocol / Reference |
|---|---|
| SC2 physics constants (train times, build times) | `docs/protocols/sc2data-train-times-require-calibration.md` — calibrate from replay data, not formula |
| Sealed Intent exhaustiveness | `GE-20260418-9b272f` — update `Intent.java` permits clause AND all switch expressions in one commit |
| Plugin seam placement | Seam interfaces in `agent/plugin/`; active implementations in `plugin/` |
| CaseFile key namespaces | `game.*` written by `GameStateTranslator` only; `agent.*` written by plugins only |
| Architectural patterns | `../parent/docs/ARCHITECTURE.md` |
| Capability ownership | `../parent/docs/PLATFORM.md` Capability Ownership table |
| Harness pattern | `../parent/docs/AGENTIC-HARNESS-GUIDE.md` |

### Anti-patterns

These have occurred in QuarkMind or are the most likely mistakes when extending the harness layer.

- **Arc bean pruning silences a plugin**
  - **Symptom:** the tick completes with no output from one plugin, and the startup log "Resolved N TaskDefinition implementations" counts one too few
  - **Cause:** Quarkus Arc removes beans as "unused" when no injection point matches them
  - **Fix:** keep the plugin a `TaskDefinition`: `QuarkMindCaseHub` injects `Instance<TaskDefinition>`, and that covers every seam

- **A plugin throws on every tick and nothing fails**
  - **Symptom:** one plugin has no effect; the log has `[TICK] Plugin … failed` on every tick
  - **Cause:** `TickOrchestratorWorker` logs a plugin exception and runs the rest of the chain
  - **Fix:** test plugins against a context built by `GameStateTranslator`, not a hand-built map. The economics plugin has been broken this way since 2026-11-04 (#865)

- **Concurrent tick execution stalls the game loop**
  - **Symptom:** Game loop threads accumulate; Drools evaluation or Flow execution delays cascade; memory pressure grows across ticks
  - **Cause:** `@Scheduled` without `concurrentExecution = SKIP` allows the next tick to fire before the previous one completes; at 500ms intervals, a slow plugin creates unbounded concurrency
  - **Fix:** `@Scheduled(every = "...", concurrentExecution = ConcurrentExecution.SKIP)` on `AgentOrchestrator.gameTick()`; this is non-negotiable at game-loop timing

- **Plugin writes to `game.*` CaseFile namespace**
  - **Symptom:** Observation state mutated mid-tick; downstream plugins in the same `createAndSolve()` cycle read stale or corrupted game state
  - **Cause:** Plugin writes to a `game.*` key that `GameStateTranslator` owns — next tick the translator overwrites it, but within-tick reads are corrupted
  - **Fix:** Plugins write only to `agent.*` keys; `GameStateTranslator` writes only to `game.*` keys; document each key in `QuarkMindCaseFile` with owner and readers

- **`ClassTooLargeException` on startup after large enum or switch change**
  - **Symptom:** `quarkus:dev` fails at augmentation with `ClassTooLargeException`
  - **Cause:** Quarkus generates a startup class that accumulates across enum additions and sealed switch expressions; stale augmentation cache exceeds JVM bytecode limit
  - **Fix:** Run `mvn clean` before `quarkus:dev`; clean removes the stale augmentation cache

---

## §9 Journeys and Chapters

### §9.1 Journey Overview

| Journey | Description | Chapters | Status |
|---|---|---|---|
| Game Agent Coordination | A StarCraft II agent coordinates specialist plugins via CaseHub harness — dispatching strategy, economics, tactics, and scouting on a shared blackboard each tick, with formal plugin obligations, outcome tracking, adaptive routing, and trust-weighted dispatch | 6 | In progress (C1 complete) |

### §9.2 Chapter Index

```mermaid
flowchart LR
  C1["C1: Blackboard Dispatch\nL1 + L2"]
  C2["C2: Plugin Intel Channels\n+ L3"]
  C3["C3: Outcome Tracking\n+ L4"]
  C4["C4: Adaptive Plugin Selection\n+ L5"]
  C5["C5: Trust-weighted Routing\n+ L6"]
  C6["C6: Comparison Baseline\nL7"]

  C1 --> C2 --> C3 --> C4 --> C5 --> C6

  style C1 fill:#90EE90,color:#000
  style C2 fill:#90EE90,color:#000
  style C3 fill:#90EE90,color:#000
  style C4 fill:#90EE90,color:#000
  style C5 fill:#90EE90,color:#000
  style C6 fill:#90EE90,color:#000
```

| # | Chapter | Journey | Layers touched | Delta | Status |
|---|---|---|---|---|---|
| 1 | Blackboard dispatch | Game Agent Coordination | L1, L2 | Conceptual, High | ✅ complete |
| 2 | Plugin Intel Channels | Game Agent Coordination | + L3 | Low | ✅ complete (#155, #177) |
| 3 | Outcome tracking | Game Agent Coordination | + L4 | Medium | ✅ complete (#156) |
| 4 | Adaptive plugin selection | Game Agent Coordination | + L5 | Medium | ✅ complete (#157) |
| 5 | Trust-weighted routing | Game Agent Coordination | + L6 | Medium | ✅ complete (#158) |
| 6 | Comparison baseline | Game Agent Coordination | L7 | Low | ✅ complete |

**Layer × Chapter matrix**

| Layer | C1 ✅ | C2 ✅ | C3 ✅ | C4 ✅ | C5 ✅ | C6 ✅ |
|---|---|---|---|---|---|---|
| L1 Naive Game Loop | High | — | — | — | — | — |
| L2 casehub-engine | High | Low | Low | Medium | Low | Low |
| L3 casehub-qhorus | — | Low | — | — | — | — |
| L4 casehub-ledger | — | — | Medium | Low | Medium | — |
| L5 Adaptive selection | — | — | — | Medium | Low | — |
| L6 Trust routing | — | — | — | — | High | — |
| L7 Comparison | — | — | — | — | — | Low |

L2 participates in every Chapter — it is the foundational dispatch layer. L3 and L5 are each additive (one Chapter at Low/Medium, stable thereafter). L4 participates in three Chapters — it provides the audit record (C3) and the trust data that C5 reads; C4's conditional dispatch gates depend on CaseFile key presence and broker state, not L4 attestations.

**Sequencing rationale:**
- C1 before C2: `caseEngine.createAndSolve()` (L2) is the runtime substrate; qhorus inter-plugin channels run on top of it
- C2 before C3: layer sequence — L3 (typed inter-plugin channels) precedes L4 (ledger) in the delivery sequence; no runtime dependency exists between the broker and `PluginOutcomeAuditor`
- C3 before C4: layer sequence — L4 (ledger) precedes L5 (adaptive plugin selection) in the delivery sequence; no runtime dependency exists between outcome tracking and the conditional dispatch gates
- C4 before C5: C5 extends C4's `activateIf()` gate mechanism — `DroolsStrategyTask` gains `strategySelector.isSelected()` in C5, enforcing exactly-one-strategy-per-tick when three implementations compete; the gate framework must exist before trust routing can add to it
- L2 built before L3–L7 in actual delivery: C1 completed first because the CaseEngine blackboard was the architectural priority

---

### §9.3 Chapter Entries

---

#### Chapter 1 — Blackboard Dispatch

**Journey:** Game Agent Coordination | **Sequence:** 1 of 6 | **Status:** ✅ complete
**Delivered:** 2026-04-06 (initial), formalised 2026-05-25 (#139) | **Issues:** #28, #139 | **Blog:** `blog/2026-04-06-mdp01-day-zero.md`; `blog/2026-04-06-mdp02-phase-0-mock-that-runs.md`

**What this delivers**
The game agent dispatches all four specialist plugins (strategy, economics, tactics, scouting) via a shared `CaseFile` blackboard every tick. Plugins read observation state from the blackboard and write reasoning state back — `StrategyTask` output is readable by `TacticsTask` within the same tick. Every SC2 command is traceable to the plugin that populated the `IntentQueue`. L1 is documented as the accountability gap baseline; no L1 code was deployed.

**Accountability gaps closed**
- No inter-plugin communication (L1 gap) → `CaseFile` blackboard via L2
- No formal plugin dispatch (L1 gap) → `caseEngine.createAndSolve()` manages task lifecycle via L2
- No outcome tracking → ✅ C3

**Layer Impact**
| Layer | Delta |
|---|---|
| L1 Naive Game Loop | High — conceptual baseline; gap comments establish what L2 closes |
| L2 casehub-engine | High — `AgentOrchestrator`, `GameStateTranslator`, `QuarkMindCaseFile`, four seam interfaces, four active plugins, `QuarkMindTaskRegistrar` |

---

#### Chapter 2 — Plugin Intel Channels

**Journey:** Game Agent Coordination | **Sequence:** 2 of 6 | **Status:** ✅ complete
**Delivered:** 2026-06-01, formalised 2026-06-04 (#177) | **Issues:** #155, #177 | **Blog:** `blog/2026-06-01-mdp01-phase5-complete.md`; `blog/2026-06-04-mdp01-three-cleanups-strategy-upgrade.md`

**What this delivers**
`ScoutingIntelBroker` dual-stack delivers typed scouting intel via two independent paths: a synchronous in-memory store (Stack 1) for plugin-to-plugin delivery, and a Qhorus channel (Stack 2, `quarkmind-scouting-intel`) for external advisory consumers (LLM advisors, Commentator). Plugins — `DroolsTacticsTask`, `DroolsStrategyTask`, `FlowEconomicsTask` — implement `ScoutingIntelConsumer` and read via `broker.current()` on Stack 1. `TacticsIntelCache` and `TacticsMessageBridge` removed; `MessageObserver` wiring eliminated.

**Accountability gaps closed**
- No typed inter-plugin intel delivery (L1 gap) → `ScoutingIntelBroker` Stack 1 synchronous in-memory delivery to plugin consumers

**Layer Impact**
| Layer | Delta |
|---|---|
| L3 casehub-qhorus | High — `ScoutingIntelBroker` dual-stack; `ScoutingIntelConsumer` interface; `quarkmind-scouting-intel` Qhorus channel (advisory); `TacticsIntelCache`, `TacticsMessageBridge` removed |
| L2 casehub-engine | Low — dispatch unchanged; plugin intel flows via broker alongside CaseFile |

**Known limitations / open gaps**
- Quality Goal 2 (Formal DECLINE) closed (#199): `PluginDispatchBroker` emits COMMAND+DECLINE on `quarkmind-plugin-dispatch` when a plugin's `activateIf()` gate returns false (requires() keys present); COMMAND+DONE when active. Phase 1: DONE is pre-execution; Phase 2 `SequenceWorker` (engine#484) corrects this.

---

#### Chapter 3 — Outcome Tracking

**Journey:** Game Agent Coordination | **Sequence:** 3 of 6 | **Status:** ✅ complete
**Delivered:** 2026-06-05 | **Issues:** #156 | **Blog:** `blog/2026-06-02-mdp03-eigentrust-inert-single-attestor.md`; `blog/2026-06-06-mdp01-layer4-ledger-integration.md`

**What this delivers**
Every plugin decision is recorded via casehub-ledger: plugins fire `PluginDecisionEvent` when their decision state changes, and `PluginOutcomeAuditor` observes asynchronously (`@ObservesAsync`) to write a ledger entry via `outcomeRecorder.record()`. Bayesian Beta trust scores accumulate per plugin over time. Writes are async non-blocking — game-loop latency is unaffected. In-memory backend used for mock and emulated profiles (lightweight mode — tamper-evident guarantees not needed for game agent decisions). EigenTrust inert; single-attestor mode is correct for this domain (ADR-0009).

**Accountability gaps closed**
- No audit trail (L1 gap) → casehub-ledger attestation per plugin decision via `PluginOutcomeAuditor`
- No outcome tracking (L1 gap) → Bayesian Beta trust scores accumulated per plugin via casehub-ledger

**Layer Impact**
| Layer | Delta |
|---|---|
| L4 casehub-ledger | High — `PluginOutcomeAuditor` (@ObservesAsync `PluginDecisionEvent`) writes ledger entries; Bayesian Beta trust scoring; async non-blocking writes; in-memory backend for dev profiles |
| L2 casehub-engine | Low — dispatch unchanged; L2 is the substrate whose plugin execution triggers `PluginDecisionEvent`, enabling async ledger recording |

---

#### Chapter 4 — Adaptive Plugin Selection

**Journey:** Game Agent Coordination | **Sequence:** 4 of 6 | **Status:** ✅ complete
**Delivered:** 2026-06-03 | **Issues:** #157 | **Blog:** `blog/2026-06-03-mdp01-layer5-adaptive-plugin-selection.md`; `blog/2026-06-04-mdp01-three-cleanups-strategy-upgrade.md`

**What this delivers**
Two structurally distinct gate mechanisms replace hardwired all-plugins-every-tick dispatch. (1) `requires()` — CaseFile key-presence ordering dependency: `ENEMY_ARMY_SIZE` on `DroolsStrategyTask` ensures scouting always runs before strategy in the CaseEngine re-evaluation loop. (2) `activateIf()` broker state gate — `broker.current(THREAT_POSITION).isPresent()` on `DroolsTacticsTask` skips tactics when no threat position is known; `broker.current(POSTURE).isPresent()` on `DroolsStrategyTask` suppresses strategy in early game until scouting has classified the enemy posture. The Pattern 2 broker gates were introduced by the #177 dual-stack redesign (delivered under C2), replacing the earlier CaseFile `NEAREST_THREAT` key gate from the initial #157 commit; they belong to the L5 story as the final form of the conditional skip pattern. `canActivate(CaseFile)` combines `requires()` and `activateIf()` via `testActivation()`. `GameTickExecutor` extracted from `AgentOrchestrator.gameTick()` to surface `CaseFile` state for testing.

**Accountability gaps closed**
- Fixed all-plugins-every-tick dispatch (L1 gap) → binding-condition dispatch via `requires()` + `activateIf()`

**Layer Impact**
| Layer | Delta |
|---|---|
| L5 Adaptive Plugin Selection | High — `requires()` ordering gates and `activateIf()` broker-state gates on all plugins; `GameTickExecutor` extraction |
| L2 casehub-engine | Medium — `AgentOrchestrator.gameTick()` refactored; `testActivation()` override pattern established across all plugins |

**Known limitations / open gaps**
- `canActivate(CaseFile)` in the installed poc casehub-core snapshot returns `true` unconditionally — does not call `testActivation()`. All four plugin classes explicitly override `canActivate()` with `testActivation(new CaseFileContext(caseFile))`, which evaluates both `requires()` and `activateIf()`. Overrides can be removed once the foundation corrects the default.

---

#### Chapter 5 — Trust-weighted Routing

**Journey:** Game Agent Coordination | **Sequence:** 5 of 6 | **Status:** ✅ complete
**Delivered:** 2026-06-10 | **Issues:** #158 | **Blog:** `blog/2026-06-12-mdp01-wiring-playerresult-to-trust.md`; `blog/2026-06-12-mdp02-trust-routing-is-degenerate-cbr.md`; `blog/2026-06-15-mdp01-casehub-engine-phase1.md`

**What this delivers**
Among three competing `StrategyTask` implementations (`DroolsStrategyTask`, `EarlyPressureStrategyTask`, `EconomicExpansionStrategyTask`), `StrategyTrustRouter` selects using opponent-context-keyed Bayesian Beta scores from casehub-ledger. A four-phase trust maturity model (BOOTSTRAP phaseScore=0.5, QUALIFIED threshold 0.838) ensures any candidate that has accumulated qualified outcomes beats any unproven one — correct cold-start behaviour without requiring prior game data. `strategy.drools` is the designated fallback, winning all ties and exempt from BORDERLINE exclusion. At game start, routing uses `STRATEGY_VS_UNKNOWN`; at the first mid-game checkpoint (when `DroolsScoutingTask` fires `EnemyPostureClassifiedEvent`), the router re-selects for the classified opponent context. `LedgerLifecycleAdapter` removed — it was clearing the in-memory ledger between games, capping trust accumulation at one decision.

**Accountability gaps closed**
- No per-outcome trust signal → `GameStopped` carries `GameResult`; WIN→ENDORSED, LOSS→CHALLENGED, TIE→SOUND, UNKNOWN→skipped; Bayesian Beta scores evolve from real game outcomes

C5 introduces a new architectural capability — opponent-context-keyed strategy selection — enabled by L4 trust data; this is not closure of an L1 gap.

**Layer Impact**
| Layer | Delta |
|---|---|
| L6 Trust Routing | High — `StrategyTrustRouter`, `StrategyTrustObserver`, `StrategySelector`, `GameOutcomeRecorder`; `EarlyPressureStrategyTask` and `EconomicExpansionStrategyTask` introduced; `DroolsStrategyTask.activateIf()` extended to add `strategySelector.isSelected(getId())` alongside the existing #177 POSTURE broker gate — enforces exactly one strategy fires per tick; four-phase trust maturity model; `strategy.drools` designated fallback |
| L4 casehub-ledger | Medium — `TrustGateService` drives routing decisions; trust scores read per opponent context |
| L2 casehub-engine | Low — Phase 1 migration (#193): `StrategyTrustRouter` implements `io.quarkmind.agent.TaskDefinition`; `execute(CaseContext)` writes selected strategy ID to `agent.strategy.selected.id` |

**Known limitations / open gaps**
- Phase 1 configuration: `StrategyTrustObserver` (CDI event observer) still drives selection; Phase 2 migration to `SequenceWorker` (engine#484) will make trust routing structural and event-log-visible
- Win/loss detection: mock, emulated, and replay profiles produce `UNKNOWN` and are skipped — correct, no meaningful win/loss signal outside real SC2. Trust scores only evolve from real SC2 games.

---

#### Chapter 6 — Comparison Baseline

**Journey:** Game Agent Coordination | **Sequence:** 6 of 6 | **Status:** ✅ complete
**Delivered:** 2026-06-16 | **Issues:** #159 | **Blog:** none

**What this delivers**
Analytical validation that the L1–L7 layer sequence delivered its stated capabilities. No new harness capability is added. Harness dispatch overhead is benchmarked against the 400ms P99 quality requirement (§11); EmulatedGame full-tick throughput establishes the physics layer baseline. Win-rate comparison is deferred — L1 has no production code (intentional conceptual baseline) and the SC2 game corpus is insufficient for meaningful Bayesian Beta deltas; see §9.4 Layer — Comparison Baseline for full rationale.

**Accountability gaps closed**
None. All accountability gaps were closed by L2–L6. C6 validates the closures; it does not introduce new ones.

**Layer Impact**
| Layer | Delta |
|---|---|
| L7 Comparison Baseline | Low — documentation and benchmarks only; no production code |

**Known limitations carried forward:**
- Phase 2 dispatch pending: poc CaseEngine in use. `signalAndAwaitSync` is wired: `GameTickExecutor` calls it through `QuarkMindCaseHub` (engine#483 closed). SequenceWorker (engine#484, closed in the engine) is not used here yet. Benchmark numbers are Phase 1 transitional
- C2–C5 §9.3 chapter entries: complete (#198)

**Refs:** §9.4 Layer — Comparison Baseline; `docs/benchmarks/2026-06-16-l7-harness.md`; `docs/benchmarks/2026-06-16-l7-emulated.md`

---

### §9.4 Layer Entries

---

### Layer — Naive Game Loop

**Participates in chapters:** C1
**Architectural patterns:** *(none — accountability gap baseline; no production code)*
**Key protocols:** *(none)*
**Design refs:** `LAYER-LOG.md §Layer 1`
**Issues:** #28 (CaseHub integration commit — L2 was the first production game loop)
**Navigation:** `git log --grep="#28" --oneline`
**Blog:** `blog/2026-04-06-mdp01-day-zero.md`
**Completed:** Conceptual only — never deployed as code

#### What it adds

**Before:** No CaseHub harness.
**After:** *(conceptual)* A `@Scheduled` game loop calls each plugin directly with the raw `GameState`. No shared blackboard; no per-tick state sharing between plugins; no adaptive dispatch; no outcome tracking.

This layer is the accountability gap baseline. It was never deployed — QuarkMind's first `AgentOrchestrator` already used `CaseEngine` (L2). The entry documents the coordination requirements that L2 closes and names the gaps that subsequent layers address.

What this layer cannot do:
- **No shared state** — each plugin receives only the raw `GameState`; `StrategyTask` output is invisible to `TacticsTask` within the same tick
- **No adaptive routing** — all four plugins fire every tick regardless of game state; `TacticsTask` runs even when no enemy units are present
- **No outcome tracking** — no record of which plugin made which decision or whether the resulting intent improved the game outcome
- **No resilience** — if `EconomicsTask` throws, the tick fails with no partial record

Not closed here: all four gaps. Each is closed by a subsequent layer.

#### Accountability gaps closed

None — this layer establishes the gaps.

| Gap established | What breaks | Closed by |
|---|---|---|
| No inter-plugin communication | `StrategyTask` intent not visible to `TacticsTask` same tick | L2 (`CaseFile` blackboard) |
| No adaptive dispatch | All plugins fire every tick; no capability-based selection | L5 (binding conditions) |
| No outcome tracking | No basis for trust scoring or performance comparison | L4 (ledger) |
| No formal DECLINE | Plugin outside scope silently fails or throws | L3 (qhorus DECLINE speech act) |

#### Key files

No production code for L1. Hypothetical naive loop for reference:

```java
// Hypothetical naive orchestrator — the pattern L2 replaced
@Scheduled(every = "${starcraft.tick.interval:500ms}")
void gameTick() {
    engine.tick();
    GameState state = engine.observe();   // raw snapshot, no blackboard

    strategyTask.solve(state);            // call order arbitrary; no declared dependencies
    scoutingTask.solve(state);            // cannot read strategyTask output this tick
    tacticsTask.solve(state);
    economicsTask.solve(state);

    engine.dispatch();
}
```

#### Key wiring

None — this layer has no production wiring.

#### Architectural decisions

**Why document L1 if it was never deployed:** L1 is the comparison baseline that makes each subsequent layer's value explicit. Without L1, the gap comments in LAYER-LOG.md lose their teaching anchor. The gap table above is the primary content of this layer entry — it names the coordination requirements that shaped the layer sequence.

#### Pattern introduced

*(none — accountability gap baseline)*

#### Pattern anchor

*(none)*

#### Gotchas

None specific to L1. No framework dependencies, no CDI, no shared state.

#### Pattern to replicate

Replicate the gap baseline in a different domain:

1. Define one plugin seam interface per agent concern (e.g. `StrategyTask`, `EconomicsTask`).
2. Write the naive loop: `tick → observe → call each seam directly with domain state → dispatch`.
3. Add gap comments naming the coordination requirement each gap represents — these become the audit record of what the harness closes.
4. Write unit tests for each plugin independently with plain `new`; no CDI or framework required.
5. Do NOT add inter-plugin communication at this layer — that is the gap L2 closes.

---

### Layer — casehub-engine

**Participates in chapters:** C1, C2, C3, C4, C5
**Architectural patterns:** Blackboard, Hexagonal (plugin seam interfaces as ports), Strategy (`@CaseType` qualifier selection)
**Key protocols:** `agent/plugin/` seam interfaces only; active implementations in `plugin/` — never invert; `game.*` / `agent.*` CaseFile namespace split
**Design refs:** `docs/superpowers/specs/` (initial design 2026-04-06)
**Issues:** #28 (CaseHub integration), #139 (formal documentation)
**Navigation:** `git log --grep="#139" --oneline`
**Blog:** `blog/2026-04-06-mdp01-day-zero.md`; `blog/2026-04-06-mdp02-phase-0-mock-that-runs.md`; `blog/2026-05-08-mdp01-clean-desk-bigger-picture.md` (harness framing)
**Completed:** 2026-04-06 (initial); formalised 2026-05-25

#### What it adds

**Before:** Naive game loop — direct plugin calls; no shared state between plugins within a tick.
**After:** `caseEngine.createAndSolve("starcraft-game", caseData, timeout)` dispatches all `@CaseType("starcraft-game")` plugins against a shared `CaseFile`; `GameStateTranslator` populates `game.*` keys from the SC2 observation; plugins read `game.*` and write `agent.*`.

What L2 adds:
- **Per-tick blackboard** — `CaseFile` shared state; `StrategyTask` writes `agent.strategy.current`; `TacticsTask` reads it in the same `createAndSolve()` cycle
- **Formal plugin dispatch** — `CaseEngine` manages task lifecycle; plugin exceptions are isolated per task
- **`@CaseType` qualification** — active implementation selected by qualifier; swap by providing a new `@ApplicationScoped @CaseType("starcraft-game")` bean
- **`QuarkMindCaseFile`** — all key constants in one class; raw string keys forbidden elsewhere

Not closed here: adaptive dispatch (L5), outcome tracking (L4), formal DECLINE (L3).

#### Accountability gaps closed

| Gap | What breaks without it | Closed by |
|---|---|---|
| No inter-plugin communication | `StrategyTask` output invisible to `TacticsTask` same tick | `CaseFile` blackboard — `game.*` / `agent.*` shared state |
| No formal plugin lifecycle | Plugin exception silently aborts the tick | `caseEngine.createAndSolve()` task lifecycle isolation |

#### Key files

- `agent/AgentOrchestrator.java` — `@Scheduled gameTick()`: tick → translate → `caseEngine.createAndSolve()` → dispatch; `concurrentExecution = SKIP`
- `agent/GameStateTranslator.java` — maps `GameState` to `Map<String, Object>` using `QuarkMindCaseFile` keys; writes only `game.*`
- `agent/QuarkMindCaseFile.java` — all `CaseFile` key constants; `game.*` for observation, `agent.*` for plugin reasoning
- `agent/QuarkMindTaskRegistrar.java` — injects all four plugin seams at startup; registers with `TaskDefinitionRegistry`; prevents Arc bean pruning
- `agent/plugin/StrategyTask.java` — plugin seam interface; extends `TaskDefinition`; no game logic
- `agent/plugin/EconomicsTask.java` — plugin seam interface
- `agent/plugin/TacticsTask.java` — plugin seam interface
- `agent/plugin/ScoutingTask.java` — plugin seam interface
- `plugin/DroolsStrategyTask.java` — `@ApplicationScoped @CaseType("starcraft-game")`; Drools Rule Units; reads `game.*`, writes `agent.strategy.current`
- `plugin/flow/FlowEconomicsTask.java` — `@ApplicationScoped @CaseType("starcraft-game")`; Quarkus Flow; reads `ResourceBudget`, writes spend decisions
- `plugin/DroolsTacticsTask.java` — `@ApplicationScoped @CaseType("starcraft-game")`; Drools + GOAP; reads `agent.strategy.current`, populates `IntentQueue`
- `plugin/scouting/DroolsScoutingTask.java` — `@ApplicationScoped @CaseType("starcraft-game")`; Drools CEP; writes `agent.scouting.target`

#### Key wiring

**`QuarkMindTaskRegistrar` prevents Arc bean pruning.** Quarkus Arc removes `@CaseType` beans as "unused" when no injection point references them by qualified type. `QuarkMindTaskRegistrar` injects each plugin via its typed seam interface (`@Inject @CaseType("starcraft-game") StrategyTask strategyTask`) and registers it with `TaskDefinitionRegistry` at startup. Without this registrar, `TaskDefinitionRegistry` is empty at runtime and `createAndSolve()` completes silently with no plugin output.

**`@Scheduled(concurrentExecution = SKIP)` is non-negotiable.** At 500ms tick intervals, Drools evaluation or Quarkus Flow execution can exceed the tick duration. Without `SKIP`, the scheduler accumulates concurrent tick executions that cascade into an unbounded thread pool. `SKIP` ensures each tick completes before the next fires — stalled ticks drop rather than stack.

**CaseFile key namespace split.** `game.*` keys are written exclusively by `GameStateTranslator` from SC2 observation state. `agent.*` keys are written exclusively by plugins as reasoning outputs. A plugin writing to `game.*` corrupts observation state for other plugins in the same tick. Document each key in `QuarkMindCaseFile` with its owner and readers.

**`casehub-persistence-memory` is a required runtime dependency.** `CaseEngine` injects `TaskRepository` and `CaseFileRepository` from the persistence module. Without it on the classpath, CDI startup fails. `quarkus.index-dependency` is also required — `casehub-persistence-memory` lacks `META-INF/jandex.idx`; Quarkus skips CDI scanning of jars without it.

**`@Scheduled(every = ...)` uses property placeholder.** `starcraft.tick.interval` defaults to 500ms in `application.properties`. The `%test` profile disables the scheduler entirely — `@QuarkusTest` calls `orchestrator.gameTick()` directly without timing coupling.

#### Architectural decisions

**Why `@CaseType` qualifier rather than `@DefaultBean` displacement:** QuarkMind uses a single Maven module with no `api/`/`app/` split. There are no downstream JPA consumers. `@DefaultBean` displacement targets the devtown pattern where a naive `@DefaultBean` service in `app/` is displaced by a more capable implementation in `review/`. QuarkMind has no equivalent module boundary; `@CaseType` qualification on the seam interface achieves the same selection without requiring a multi-module structure. Tradeoff: there is no always-present baseline bean — each layer must provide exactly one active implementation per seam.

**Why sealed `Intent` interface:** Compiler-enforced switch exhaustiveness. A new `Intent` subtype cannot silently fall through to a `default` no-op in `ActionTranslator` or elsewhere. When `Intent.java` permits clause changes, all switch expressions over `Intent` fail to compile — the compiler surfaces every unhandled case immediately. Tradeoff: adding a new Intent type requires updating all switch expressions in the same commit (documented: GE-20260418-9b272f).

**Why `GameStateTranslator` is a separate class from `AgentOrchestrator`:** `GameStateTranslator.toMap()` is independently unit-testable without constructing a `CaseEngine`. Tests for translator logic use plain `new GameStateTranslator()`. If translation logic lived in `AgentOrchestrator`, it would require a `@QuarkusTest` to test — significant boot overhead for pure data transformation.

#### Pattern introduced

**`@CaseType` CDI qualification** — one `@ApplicationScoped @CaseType("case-type-name")` implementation per plugin seam; `CaseEngine` selects by qualifier match; `QuarkMindTaskRegistrar` ensures beans survive Arc pruning.

#### Pattern anchor

`agent/AgentOrchestrator.java` (`gameTick()`) + `agent/QuarkMindTaskRegistrar.java` (injection and registration pattern)

#### Gotchas

- **Arc bean pruning**
  - **Symptom:** `caseEngine.createAndSolve()` completes with no plugin output; logs show no task executions; `TaskDefinitionRegistry.findAll()` returns empty
  - **Cause:** Arc removes `@CaseType` beans at build time when no injection point references them; the registry is populated at startup from injected beans only
  - **Fix:** Add `@Inject @CaseType("starcraft-game") StrategyTask strategyTask` in `QuarkMindTaskRegistrar` for each seam — one injection point per seam is sufficient

- **Concurrent tick accumulation**
  - **Symptom:** Thread pool grows over time; heap pressure increases; game loop falls behind real-time; multiple overlapping `createAndSolve()` calls visible in thread dumps
  - **Cause:** `@Scheduled` without `concurrentExecution = SKIP` fires the next tick before the previous completes; at 500ms intervals, any plugin exceeding tick duration creates compounding concurrency
  - **Fix:** `concurrentExecution = ConcurrentExecution.SKIP` on `gameTick()` — slow ticks drop; they do not stack

- **`game.*` / `agent.*` namespace violation**
  - **Symptom:** Downstream plugins in the same tick read stale or zero-value game state despite SC2 observation being non-zero; next tick restores correct values
  - **Cause:** A plugin wrote to a `game.*` key, which `GameStateTranslator` overwrites next tick — within-tick reads of that key are corrupted for other plugins
  - **Fix:** Audit all `CaseFile.put()` calls in plugins; any key starting with `game.` must move to `agent.` and be renamed accordingly

- **`ClassTooLargeException` after large enum or switch additions**
  - **Symptom:** `quarkus:dev` fails at augmentation phase with `ClassTooLargeException`
  - **Cause:** Quarkus augmentation generates a startup class that grows with each enum entry and sealed switch arm; stale cache exceeds JVM class size limit
  - **Fix:** `mvn clean` before `quarkus:dev` — removes stale augmentation output; no code change required

#### Pattern to replicate

Replicate the casehub-engine blackboard harness in a different domain:

1. Add `casehub-engine` and `casehub-persistence-memory` as runtime dependencies. Add `quarkus.index-dependency` for `casehub-persistence-memory` in `application.properties` — it lacks `jandex.idx`.
2. Create a `DomainCaseFile` class with one constant per `CaseFile` key. Namespace observation state as `domain.*` and plugin reasoning state as `agent.*`. Never use raw string keys elsewhere.
3. Create a `DomainStateTranslator` that maps your domain observation type to `Map<String, Object>` using `DomainCaseFile` constants. Write only `domain.*` keys here.
4. Define one plugin seam interface per agent concern, each extending `TaskDefinition`. Add no logic to the seam interfaces — they are ports only.
5. Implement each plugin as `@ApplicationScoped @CaseType("your-case-type")`. Plugins read from `CaseFile` and write to `CaseFile`; no direct inter-plugin calls.
6. Create a `DomainTaskRegistrar` that `@Inject`s each plugin via its typed seam interface and registers it with `TaskDefinitionRegistry` at startup. This is mandatory — without it, Arc removes the beans.
7. Wire `AgentOrchestrator`: `tick → translate → caseEngine.createAndSolve("your-case-type", caseData, timeout) → dispatch`.
8. Add `@Scheduled(concurrentExecution = SKIP)` if your domain has a fixed tick interval with latency requirements.
9. Write a `@QuarkusTest` that calls `orchestrator.tick()` directly with the scheduler disabled — verifies full plugin dispatch without timing coupling.

#### Phase 1 engine migration (#193)

All four seam interfaces (`StrategyTask`, `TacticsTask`, `EconomicsTask`, `ScoutingTask`) now extend both `io.casehub.core.TaskDefinition` (poc, retained for Phase 1 bridge compatibility) and `io.quarkmind.agent.TaskDefinition` (QuarkMind's own interface). Every plugin implementation adds `execute(CaseContext)`, `activateIf()`, `requires()`, and `produces()` — the canonical API for Phase 2. Bridge methods (`execute(CaseFile)`, `canActivate(CaseFile)`, `entryCriteria()`) delegate to the new implementations so the existing poc `CaseEngine.createAndSolve()` path continues to work unchanged until Phase 2. `CaseFileContext` adapter wraps a poc `CaseFile` as `CaseContext` for bridge use (Phase 1 shim, deleted in Phase 2). This migration is purely additive: no plugin behaviour changes, no poc dependency removal.

---

### Layer — casehub-qhorus

**Participates in chapters:** C2
**Completed:** ✅ complete (#155)

Dual-stack intel delivery: `ScoutingIntelBroker` serves as both typed in-memory store (Stack 1 — synchronous, for plugin consumers) and Qhorus channel coordinator (Stack 2 — async, for LLM advisory consumers). `DroolsTacticsTask` no longer implements `MessageObserver` — reads threat position from broker via constructor-injected `ScoutingIntelBroker`. `TacticsIntelCache` removed. New consumers: `DroolsStrategyTask` and `FlowEconomicsTask` implement `ScoutingIntelConsumer` and read from broker. `ScoutingIntelBroker.refreshAll()` hot-reloads subscription union (#178). Qhorus channel (`quarkmind-scouting-intel`) is the advisory surface for LLM advisors (#180) and Commentator/Coach (#181). `TacticsMessageBridge` deleted. Full Chapter entry at C2 close.

---

### Layer — casehub-ledger

**Participates in chapters:** C3, C4, C5
**Completed:** ✅ 2026-06-05 (#156)

🔲 Full entry at C3 close. Known scope: plugin outcome recording without cryptographic signing; Bayesian Beta trust scoring per plugin; async non-blocking writes at game-loop granularity; in-memory backend for mock/emulated profiles. Lightweight mode required — tamper-evident guarantees not needed for game agent decisions.

---

### Layer — Adaptive Plugin Selection

**Participates in chapters:** C4, C5
**Completed:** ✅ 2026-06-03 (#157, commit 2d1dce8)

`entryCriteria()` on each plugin declares the CaseFile keys that must be present before the plugin activates. The CaseEngine evaluates criteria after each task completes; newly written keys can unlock blocked tasks in the same tick (re-evaluation loop).

Two distinct uses of `entryCriteria()` emerged:

**Ordering dependency** — `ENEMY_ARMY_SIZE` on `StrategyTask`: scouting always writes this key (even as 0), so strategy always runs after scouting. The criterion enforces execution order without causing genuine skipping.

**Note on code/ARC alignment:** After #169, the code diverged from this documented graph by adding `ENEMY_POSTURE` and `TIMING_ATTACK_INCOMING` to `DroolsStrategyTask.entryCriteria()`. The dual-stack redesign (#177) restored alignment: strategy's `entryCriteria()` is `{READY, ENEMY_ARMY_SIZE}` and posture/timing are now read from the `ScoutingIntelBroker`. The code again matches this documented dependency graph.

**Conditional gate** — `broker.current(THREAT_POSITION).isPresent()` on `TacticsTask`: `DroolsScoutingTask` calls `broker.update(ThreatPosition)` only when enemies are visible. When no enemies are visible, the broker is empty and `DroolsTacticsTask.canActivate()` returns false. This replaced the former `NEAREST_THREAT` CaseFile key gate (#177, #179). `NEAREST_THREAT` constant and CaseFile write removed; intel flows via `ScoutingIntelBroker` only.

**Dependency graph (updated #177, #179):**
```
Scouting   {READY}                           → writes ENEMY_ARMY_SIZE; publishes to broker
Economics  {READY}                           → reads broker for ARMY_SIZE
Strategy   {READY, ENEMY_ARMY_SIZE} [order]  → writes STRATEGY; reads broker for POSTURE/TIMING
Tactics    {READY, STRATEGY}        [order]  → canActivate() also gates on
                                               broker.current(THREAT_POSITION).isPresent()
```

**Implementation finding:** `TaskDefinition.canActivate()` in the installed casehub-core snapshot unconditionally returns `true` — it does not evaluate `entryCriteria()`. All four plugin classes now explicitly override `canActivate()` with `entryCriteria().stream().allMatch(caseFile::contains)`. Overrides are documented with a comment referencing the defect; they can be removed once the foundation corrects the default.

**`GameTickExecutor`** was extracted from `AgentOrchestrator.gameTick()` to capture the `CaseFile` returned by `createAndSolve()` (previously discarded) and surface it via `AgentOrchestrator.getLastTickResult()`. Note: `createAndSolve()` returns the pre-solve CaseFile (translator-written keys only); plugin-written keys are absent from the returned reference. Tests for this layer call `canActivate()` directly on the injected CDI beans to verify gate semantics independently of the async solve.

Chapter entry: ✅ C4 (#198)

---

### Layer — Trust Routing

**Participates in chapters:** C5
**Completed:** ✅ 2026-06-10 (#158)

Three competing `StrategyTask` implementations now exist. At game start, `StrategyTrustRouter.select()` runs against all CDI-discovered strategy candidates for the `STRATEGY_VS_UNKNOWN` context. At the first mid-game checkpoint (when `DroolsScoutingTask` publishes a non-UNKNOWN `ENEMY_POSTURE` via `ScoutingIntelBroker`), the router re-selects for the classified opponent context (`vs.aggressive`, `vs.economic`, `vs.defensive`). `StrategySelector` holds the selection; each strategy's `canActivate()` gates on it — enforcing that exactly one fires per tick. (#300: `EnemyPostureClassifiedEvent` removed — posture now flows through `ScoutingIntelBroker` and the `TacticalPosture` cascade.)

`StrategyTrustRouter` implements the four-phase trust maturity model using `casehub-ledger`'s `TrustGateService` (not `casehub-engine-ledger` — QuarkMind uses `casehub-core`, not `casehub-engine`). `BOOTSTRAP` phase (phaseScore=0.5, below minimum QUALIFIED phaseScore of 0.838) ensures any qualified candidate beats any unproven one. The designated fallback (`strategy.drools`) wins all ties and is exempt from BORDERLINE exclusion.

`GameOutcomeRecorder` observes `GameStopped` synchronously — records the completed game's strategy and opponent context via `OutcomeRecorder.record()`; trust scores materialise via `IncrementalTrustUpdateObserver` at `TransactionPhase.AFTER_SUCCESS`. `LedgerLifecycleAdapter` was removed — it was clearing the in-memory ledger between games, capping `decisionCount` permanently at 1.

`GameStopped` carries a `GameResult` (WIN/LOSS/TIE/UNKNOWN) derived from the SC2 API `playerResult` at game end (#189). `GameOutcomeRecorder` maps WIN→ENDORSED (trust increases), LOSS→CHALLENGED (trust decreases), TIE→SOUND (neutral), UNKNOWN→skipped. Trust routing now receives directional signals from real games; Bayesian Beta scores evolve based on actual outcomes.

**Phase 1 migration (#193):** `StrategyTrustRouter` now implements `io.quarkmind.agent.TaskDefinition` with `getId() = "trust-routing"` and `execute(CaseContext ctx)` that writes the selected strategy ID to `agent.strategy.selected.id`. In Phase 1, `StrategyTrustObserver` (CDI event observer) still drives selection at game start and mid-game checkpoint; `execute()` writes the result to context for observability. In Phase 2, when `SequenceWorker` (engine#484) is available, the observer is deleted and the sequence step takes over entirely, making trust routing structural and event-log-visible.

Chapter entry: ✅ C5 (#198)

---

### Layer — Comparison Baseline

**Participates in chapters:** C6
**Completed:** ✅ 2026-06-16 (#159)

#### Column definitions

- **L1 Naive** — the conceptual baseline documented in §9.4 Naive Game Loop: a hypothetical SC2 bot calling plugins directly per tick, no CaseHub harness. No production code exists or was intended; its purpose is to name the accountability gaps L2–L6 close.
- **SC2 API bot (no coordination layer)** — any SC2 bot using the SC2 API without a coordination layer, regardless of client library. An analytical characterisation of the coordination-free pattern. QuarkMind removed ocraft-s2client-bot transport in #185 (replaced by `QuarkusSC2Transport`); "ocraft raw" would misrepresent both ocraft's callback model and QuarkMind's actual architecture.
- **QuarkMind L7** — full harness as built; Phase 1 bridge configuration (poc CaseEngine dispatch).

#### Capability comparison

| Dimension | L1 Naive | SC2 API bot (no coordination) | QuarkMind L7 |
|---|---|---|---|
| Plugin dispatch | Direct method calls per tick | Direct calls or callbacks | CaseEngine blackboard (`createAndSolve()`) |
| Inter-plugin state within tick | None | None | CaseFile pre-populated by GameStateTranslator; DroolsStrategyTask writes decision key back; downstream plugins (tactics, economics) read it in the same tick |
| Typed comms between plugins | None | None | casehub-qhorus channels |
| Formal out-of-scope signal | Silent no-op or throws | Silent no-op or throws | Typed inter-plugin channels (L3); DECLINE speech act wired via `PluginDispatchBroker` on `quarkmind-plugin-dispatch` channel (#199) |
| Audit trail | None | None | casehub-ledger attestation per plugin decision |
| Adaptive plugin selection | Fixed | Fixed | Binding-condition dispatch (L5) |
| Trust-weighted routing | None | None | Bayesian Beta strategy selection per opponent context (L6) |
| Outcome tracking | None | None | WIN→ENDORSED, LOSS→CHALLENGED, TIE→SOUND; UNKNOWN→skipped. Real SC2 games produce directional trust signals; mock/emulated/replay produce UNKNOWN and are skipped — correct, no meaningful win/loss in emulation |
| Observability | None | None | CaseFile key trace per tick; casehub-ledger attestation per decision; trust scores per strategy per opponent context; real-time GameState via WebSocket `/ws/gamestate` (dev/QA only — `@UnlessBuildProfile("prod")`) |

#### Latency

- **Configured agent tick interval:** 500ms (`starcraft.tick.interval=500ms`)
- **Quality requirement (§11):** P99 < 400ms (100ms headroom for SC2 I/O)
- **Harness dispatch overhead:** see `docs/benchmarks/2026-06-16-l7-harness.md` — Phase 1 bridge configuration; re-run at Phase 2 close
- **EmulatedGame full-tick throughput:** see `docs/benchmarks/2026-06-16-l7-emulated.md` — confirms physics tick rate is not a constraint on plain JUnit tests driving EmulatedGame directly
- **Aspirational 22Hz (45ms/tick):** Benchmark 1 answers this for the dispatch layer; Benchmark 2 answers it for the physics layer. Combined overhead not directly measured but can be inferred if both fit comfortably within 45ms individually.

#### Win-rate disposition

Win-rate comparison is explicitly deferred — not tractable at this time:

- **L1 has no production code** — intentional; L1 is a conceptual baseline naming accountability gaps, not a deployable harness.
- **Comparing to a different SC2 bot** measures strategy quality, not harness contribution. The coordination layer and strategy quality are orthogonal.
- **Insufficient SC2 game corpus** — L6 trust routing needs sufficient real-SC2 games for meaningful Bayesian Beta deltas; emulated games produce UNKNOWN outcomes (skipped by design).

Win-rate comparison remains a future item contingent on a sufficient real-SC2 game corpus and a baseline bot with comparable strategy quality.

#### Current state

Phase 1 migration complete (#193) — all plugins implement `io.quarkmind.agent.TaskDefinition` (`execute(CaseContext)`, `activateIf()`, `requires()`, `produces()`). Phase 2 is done as well since 2026-07-02 (#207): a tick runs through `QuarkMindCaseHub.signalAndAwaitSync()`, and `TickOrchestratorWorker` runs the plugins one after another. The poc `CaseEngine` is gone; `SequenceWorker` (engine#484) is not used. The benchmark numbers above were measured on 2026-06-16, before that change.

---

## §10 Architectural Decisions

ADR-0001 through ADR-0008 are captured in `docs/adr/`. Only cross-cutting decisions not captured inline in layer entries appear here.

### No casehub-work integration

**Date:** 2026-04-06
**Context:** CaseHub harness apps typically integrate `casehub-work` for human task lifecycle (WorkItem, SLA, escalation). QuarkMind coordinates machine plugins only — no human reviewers, no human task gates.
**Decision:** `casehub-work` is not integrated. QuarkMind skips L2 of the standard CaseHub taxonomy (casehub-work) and integrates casehub-qhorus as L3 instead.
**Consequences:** The layer taxonomy deviates from the CaseHub profile default. Plugin obligations are tracked via casehub-qhorus commitment lifecycle rather than WorkItem SLA. No `SlaBreachPolicy`, no `claimDeadline`, no escalation chain.

### QuarkMind's own TaskDefinition — not promoted to engine API

**Date:** 2026-06-14
**Context:** Phase 1 migration introduced `io.quarkmind.agent.TaskDefinition` as the plugin contract for the production `casehub-engine` API. This interface could have been placed in `casehub-engine-api` as a platform-level Java-native worker definition helper.
**Decision:** `TaskDefinition` stays in QuarkMind. The engine's `Worker(name, caps, Function<CaseContext, Map>)` is already Java-native and sufficient for engine consumers. `TaskDefinition` lacks the cross-domain evidence required for a platform API. If AML, clinical, or devtown find it useful, promotion is the right path then.
**Consequences:** Plugin authors in other domains do not get `TaskDefinition` as a convenience layer. QuarkMind retains ownership. The interface is deleted if Phase 2 shows it was never needed beyond the migration period.

### CaseFileContext as Phase 1 migration shim

**Date:** 2026-06-14
**Context:** Phase 1 adds `execute(CaseContext)` to all plugins while keeping the poc `CaseEngine.createAndSolve()` path working. A bridge is needed to convert a poc `CaseFile` to `CaseContext` for the new method signatures.
**Decision:** `CaseFileContext` wraps a poc `CaseFile` as `CaseContext` by pre-extracting all 18 `QuarkMindCaseFile.ALL_KEYS` values at construction. It is explicitly labelled a Phase 1 shim (Javadoc says "removed in Phase 2"). Only bridge methods use it; the new `execute(CaseContext)` implementations receive a real `CaseContextImpl` in tests.
**Consequences:** The bridge is transparent — behavior is identical through both paths. `STRATEGY_SELECTED_ID = "agent.strategy.selected.id"` was added to `QuarkMindCaseFile` as a constant (not a raw literal) so Phase 2's `SequenceWorker` predicates can reference it compile-safely.

### Single-module architecture

**Date:** 2026-04-06
**Context:** CaseHub application-tier apps (devtown, AML) use a `domain/`/`review-or-integration/`/`app/` three-tier module structure enforcing the dependency rule. QuarkMind has no downstream JPA consumers and no requirement for the dependency rule at module level.
**Decision:** Single Quarkus Maven module. CDI boundary is enforced by package placement (`agent/plugin/` for seam interfaces; `plugin/` for implementations) and by code convention, not module dependency rules.
**Consequences:** Cannot enforce the dependency rule via Maven `<scope>` exclusions. Package conventions are the only enforcement mechanism — they must be maintained by discipline. Simplifies build and dependency management significantly.

---

## §11 Quality Requirements

| Priority | Scenario | Metric |
|---|---|---|
| Game-loop latency | A full tick with all plugins completes within 500ms tick interval | P99 < 400ms (leave 100ms headroom for SC2 I/O) |
| Plugin attribution | Every `IntentQueue` entry traceable to the seam that produced it | 100% (enforced by `CaseFile` key ownership) |
| Test coverage | Harness layer tests run without a live SC2 binary | `mvn test` passes in `%mock` profile |
| Native compatibility | Non-native deps isolated behind CDI seams and tracked | `NATIVE.md` covers all JVM-only deps |

---

## §12 Risks and Technical Debt

| Risk / Debt | Severity | Notes |
|---|---|---|
| `casehubio/ledger#114` — lightweight ledger mode | ~~High~~ Resolved | Shipped 2026-06-02. `DefaultOutcomeRecorder @DefaultBean` available; wire with `casehub.ledger.trust-score.routing-enabled=true`. C3, C4, C5 unblocked. |
| ~~`ocraft-s2client-bot`~~ transport removed (#185) | ~~Medium~~ Low | Vert.x 3.x / RxJava2 transport replaced by `QuarkusSC2Transport`. `ocraft-s2client-protocol` (data types only) remains — needs GraalVM 25 native verification. Tracked in `NATIVE.md`. |
| `scelight-mpq` JVM-only | Medium | Replay parsing blocks native. Tracked in `NATIVE.md`. |
| `quarkmind-sc2` is one module — no compile-time dependency enforcement inside it | Low | Package conventions are the only guard against seam-interface contamination. Code review is the enforcement mechanism. |
| `DroolsStrategyTask` requires `@QuarkusTest` | Low | `DataSource.createStore()` initialised by Quarkus extension at build time; plain JUnit cannot instantiate it. Documented exception to the no-`@QuarkusTest`-for-unit-tests rule. |
| MULE calldown EGG spawn divergence | Low | `ZergRaceModel` spawns EGG in `onProductionCommitted` before morphing begins — visible divergence vs real SC2. Accepted as known divergence. |

---

## §13 Glossary

| Term | Definition |
|---|---|
| `AgentOrchestrator` | `@Scheduled` CDI bean; runs `gameTick()` every 500ms; owns the harness control loop |
| `CaseFile` | Per-tick shared blackboard map; `game.*` for SC2 observation, `agent.*` for plugin reasoning |
| `@CaseType` | CaseHub CDI qualifier on every plugin; `QuarkMindCaseHub` finds plugins by the type `TaskDefinition` |
| `QuarkMindCaseHub.signalAndAwaitSync()` | Runs one tick: all active plugins, in order, against the `CaseFile`; returns when they are done |
| `GameStateTranslator` | Maps `GameState` SC2 snapshot to `Map<String, Object>` using `QuarkMindCaseFile` constants |
| `IntentQueue` | Ordered queue of game decisions produced by plugins; drained to SC2 commands by `SC2Engine.dispatch()` |
| Plugin seam | CDI interface extending `TaskDefinition` in `agent/plugin/`; one per agent concern |
| `QuarkMindCaseFile` | All `CaseFile` key constants; raw string keys forbidden elsewhere in the codebase |
| `RaceModel` | Plugin seam for race-specific `EmulatedGame` mechanics (SC2 emulation layer — not harness) |
| `SC2Engine` | CDI interface unifying real/emulated/replay SC2 backends; `tick()` / `observe()` / `dispatch()` |
| `SimulatedGame` | Scripted stateful SC2 test oracle; updated when real SC2 surprises us; active in `%mock` profile |
| `EmulatedGame` | Physics simulation engine for development without a live SC2 binary (SC2 emulation layer — not harness) |
| Vertical Slice | A Chapter — one user-visible harness capability delivered end-to-end through whichever layers it requires |
| L1, L2, … | Layer numbering in reading order (learning progression); not build order |
| C1, C2, … | Chapter numbering in delivery sequence |
