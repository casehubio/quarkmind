# quarkmind -- Consumer Guide

> StarCraft II game AI application and CaseHub agentic harness living lab.

**GitHub:** [casehubio/quarkmind](https://github.com/casehubio/quarkmind)
**Tier:** Application -- Living Lab

---

## Purpose

QuarkMind is a Quarkus application that plays StarCraft II (Protoss) as a plugin platform. It coordinates plugin agents (strategy, economics, tactics, scouting) via CaseHub's case engine and blackboard, with Drools for rule-based reasoning and Quarkus Flow for durable task execution.

The application serves as a living lab -- a testbed for CaseHub, Drools, and Quarkus Flow integration patterns in a real-time domain. The SC2 game loop is domain-specific; the CaseHub harness underneath (CaseFile blackboard, plugin coordination, adaptive agent selection, trust-weighted routing, CBR experience learning) uses the same foundation as AML, clinical, and devtown.

Its primary value in the application family is as a **proof of generality**: the same harness pattern that coordinates AML investigation specialists and clinical trial monitors also coordinates real-time game AI agents -- without changing the foundation. QuarkMind demonstrates that the harness holds outside regulated enterprise domains, across diverse timing characteristics (game AI operates at millisecond tick granularity vs days for case management).

**Note:** Transferred from `mdproctor/quarkmind` to `casehubio/quarkmind`. Participates in the casehubio CI pipeline via overunity.

## Module Structure

QuarkMind is a multi-module Maven project (8 root modules, 13 including sub-modules; `quarkmind-chat` and its two sub-modules build only with `-Pchat`). It has evolved from a single SC2 agent into a multi-game AI platform proving the CaseHub harness pattern across diverse game environments.

| Module | What it is |
|--------|-----------|
| `quarkmind-core` | Agency framework — SPIs, needs, intents, tasks, spatial, interaction, moment detection, LLM request queue. Domain-agnostic; reused by all game modules |
| `quarkmind-sc2` | StarCraft II agent — full game AI with Drools CEP, GOAP planning, CBR routing, physics simulation (EmulatedGame), replay validation, commentary/coaching pipelines, Electron visualizer |
| `quarkmind-ville` | QuarkVille — Sims-like 3D life simulation (parent module with 3 sub-modules) |
| `quarkmind-ville-protocol` | Shared types (VilleIntent, VillePerception) between server and agent |
| `quarkmind-ville-server` | Game server — world state, game tick, WebSocket endpoint |
| `quarkmind-ville-agent` | Agent client — AgencyLoop, WorldBridge, LLM integration |
| `quarkmind-chat` | Platform-agnostic chat bot harness — multi-character management, inner life orchestration |
| `quarkmind-chat-protocol` | Shared chat types (`ChatIntent`, `ChatPerception`, `WakeReason`) |
| `quarkmind-chat-agent` | Agent — agency loop, character manager, memory, Discord adapter |
| `quarkmind-minecraft` | Minecraft agent (stub — planned) |
| `quarkmind-evennia` | MUD/text-adventure agent via Evennia (stub — planned) |
| `quarkmind-sonaria` | Roblox/Sonaria agent (stub — planned) |
| `quarkmind-godot-mcp` | Godot EditorPlugin MCP server (stub — planned) |

### quarkmind-sc2 — Key structural areas

| Area | What it covers |
|------|---------------|
| `domain/` | SC2 domain model — game state, units, buildings, actions, intents; `SC2Data` (all game constants); `StrategyArchetype` (69 archetypes across all 3 races and 3 phases); `TechTree` prerequisite graph; `PhaseResolver` |
| `agent/` | CaseHub intelligence layer — `QuarkMindCaseFile` keys, `GameStateTranslator`, `AgentOrchestrator`, `QuarkMindCaseHub`, `TickOrchestratorWorker` |
| `agent/plugin/` | Plugin seam interfaces — `StrategyTask`, `EconomicsTask`, `TacticsTask`, `ScoutingTask` |
| `agent/cbr/` | CBR strategy routing — `SC2StrategyRouterTask`, `SC2GameCbrCase` |
| `plugin/advisory/` | LLM advisory team — 12 eidos agent descriptors |
| `plugin/coaching/` | Coach mode — position-based verification |
| `plugin/commentary/` | Commentator mode — dual-pattern narration |
| `plugin/scouting/` | Drools CEP scouting — `CascadingPatternClassifier`, enemy strategy detection |
| `plugin/tactics/` | GOAP planning — focus fire and kite strategies |
| `sc2/emulated/` | Full physics simulation — `EmulatedGame`, `RaceModel` plugin seam |
| `sc2/replay/` | Replay engine — validation harness, feature extraction |
| `sc2/real/` | Live SC2 connection |

## Key Consumer APIs

### Plugin Seam Interfaces

Each plugin extends QuarkMind's `TaskDefinition` interface (`io.quarkmind.agency.task`, in quarkmind-core):

- **`StrategyTask`** -- high-level strategic decisions (expand, attack, defend)
- **`EconomicsTask`** -- build order execution and resource management
- **`TacticsTask`** -- unit micro and combat engagement
- **`ScoutingTask`** -- intelligence gathering and threat assessment

`TaskDefinition` provides: `getId()`, `getName()`, `requires()` (CaseFile key prerequisites), `activateIf()` (CDI-injected runtime gate), `execute(CaseContext)`, `produces()` (documentation only), and `testActivation(CaseContext)`.

### Domain Types

- **`QuarkMindCaseFile`** -- all CaseFile key constants (45 keys: observation state, resource budget, agent strategy, intel, commentary and coaching triggers, LLM fallback, CBR, temporal prediction); never use raw string keys
- **`Intent`** (sealed interface) -- exhaustive set of game actions: `BuildIntent`, `TrainIntent`, `AttackIntent`, `MoveIntent`, `BlinkIntent`, `MuleCalldownIntent`, `ResearchIntent`, `MorphIntent`, `AbilityIntent`, `UnitDiedIntent`, `BuildingBornIntent`, `BuildingDiedIntent`; switch exhaustiveness enforced at compile time
- **`TimedIntent`** -- an `Intent` tagged with its absolute game loop for sub-tick completion precision
- **`SC2Data`** -- all game constants: damage per attack, attack range, supply cost, shield values, building health, mineral costs, train and build times (from recorded games; which ones are calibrated is listed in `docs/calibration-catalogue.md`), upgrade times (`upgradeTimeInLoops(UpgradeType)`, 100 seconds when no time is stored), unit costs (`UnitCosts` exhaustive `EnumMap`), rectangular building footprints. Mining income is not a constant: it comes from simulated worker trips
- **`GameState`** -- per-tick snapshot: minerals, vespene, supply, unit lists, enemy buildings, mineral patches, geysers, game frame
- **`StrategyArchetype`** -- 69-entry enum across all 3 races (Protoss/Terran/Zerg) x 3 phases (EARLY/MID/LATE) x 6 categories (RUSH/TIMING/HARASS/MACRO/TECH/COMPOSITION)
- **`PatternAssessment`** -- archetype classification with confidence score, detection frame, and rationale
- **`DominanceScore`** -- multi-factor dominance assessment (overall score + per-factor breakdown)
- **`GamePhase`** -- enum: EARLY, MID, LATE
- **`PhaseResolver`** -- interface for game phase detection; `StateBasedPhaseResolver` uses supply, expansion count, tech tier, and time thresholds
- **`TechTree`** -- prerequisite graph for all three races; `canTrain(unit, builtSet)` and `nextRequired(unit, builtSet)`
- **`Race`** -- enum: PROTOSS, ZERG, TERRAN

### SC2 Engine Seam

`SC2Engine` is the unified CDI interface for all game modes. Methods: `connect()`, `joinGame()`, `leaveGame()`, `isConnected()`, `tick()`, `observe()` (returns `GameState`), `dispatch()`, `lastOutcome()`, `addFrameListener()`, `getMapName()`, `getMapWidth()`, `getMapHeight()`, `opponentRace()`, `opponentType()`, `opponentDifficulty()`, `opponentPlayerId()`.

Four implementations:
- `MockEngine` -- `SimulatedGame`-backed; clock owned by the engine
- `EmulatedEngine` -- physics simulation with `EmulatedGame`, workers mining included
- `RealSC2Engine` -- `QuarkusSC2Transport` virtual-thread loop; clock owned by transport
- `ReplayEngine` -- observe-only against `.SC2Replay` files

### Scouting Intel System

`ScoutingIntelBroker` publishes intel to `quarkmind-scouting-intel` via `casehub-qhorus`. Intel types defined in `ScoutingIntelType`: threat position, posture, timing alert, army size, build order, pattern assessment, strategy transition, and response recommendation. Consumers implement `ScoutingIntelConsumer` with `ScoutingIntelPreferences` to declare interest. `StrategyTaxonomy.transitionPath(from, to)` looks up curated coaching advice for known archetype transitions (e.g., Marine Rush → Bio Timing) from `strategy-taxonomy.yaml`.

### LLM Advisory and Coaching

`QuarkMindAgentRegistrar` registers 12 `AgentDescriptor` configurations with eidos disposition traits:

- **Advisory agents (6):** Crisis (aggressive + conservative), Strategic (bold + measured), Economic (expansion + defensive)
- **Commentary agents (4):** Reactive commentator (energetic + analytical), Narrative narrator (dramatic + tactical)
- **Coaching agents (2):** Directive coach + Socratic coach

All use Claude through the platform's `ChatModel`. The model is set in `agent-config.yaml`, see Claude for Commentary and Coaching. `DispositionAwareRoutingStrategy` composes trust classification with game-context disposition scoring.

### CBR Strategy Routing

`SC2StrategyRouterTask` integrates case-based reasoning for strategy selection via `casehub-neocortex` CBR. `SC2GameCbrCase` captures game state features; `SC2CbrRetentionObserver` records outcomes for learning across games.

### Quarkus Profiles

| Profile | SC2 needed | Purpose |
|---------|-----------|---------|
| `%mock` (default) | No | Development and unit testing against `SimulatedGame` |
| `%emulated` | No | Physics simulation with `EmulatedGame`; Three.js visualizer active |
| `%emulated-sc2` | No | Full-stack testing -- SC2 protocol over `EmulatedGame` via `EmulatedSC2Server` |
| `%replay` | No | Agent loop against a real `.SC2Replay` file; observe-only, intents recorded not applied |
| `%sc2` | Yes | Real SC2 integration via `QuarkusSC2Transport` |
| `%coach` | No | Mock engine, with the learned detector data mandatory. Coach mode itself is a setting, `quarkmind.game.mode=coach`, and works with any engine profile: human plays, AI observes and advises |
| `%test` | No | Same as mock; scheduler disabled |
| `%prod` | -- | QA endpoints stripped (`@UnlessBuildProfile("prod")`) |

The game starts by itself in every profile except `%test` and `%prod`. HTTP port: 8091 for `%replay`, 8092 for `%sc2`, 8080 for the others.

### QA REST API

Available in all non-prod profiles. Key endpoints:

| Endpoint | Method | Purpose |
|----------|--------|---------|
| `/sc2/casefile` | GET | Current game state -- minerals, supply, units, buildings |
| `/sc2/intents/dispatched` | GET | The last 100 intents sent to the game |
| `/sc2/intents/pending` | GET | Pending intents in the queue |
| `/sc2/frame` | GET | Frame counter and connection status |
| `/sc2/debug/scenario/{name}` | POST | Trigger a named test scenario (mock and sc2 mode) |
| `/sc2/start` | POST | Start game loop |
| `/sc2/stop` | POST | Stop game loop |

Replay controls, emulated config, terrain, CBR statistics and the WebSockets are listed in `docs/running.md`.

### Quick Start

Prerequisites: Java 21+, Maven 3.9+, and the CaseHub artifacts from GitHub Packages (needs a GitHub token for the server `github` in `~/.m2/settings.xml`) or installed locally from the casehubio repos.

```bash
# Once, from the repo root
mvn install -DskipTests

# Mock mode (no SC2 needed)
mvn quarkus:dev -pl quarkmind-sc2

# Replay mode
mvn quarkus:dev -pl quarkmind-sc2 -Dquarkus.profile=replay

# Emulated mode (physics + visualizer)
mvn quarkus:dev -pl quarkmind-sc2 -Dquarkus.profile=emulated

# Real SC2
mvn quarkus:dev -pl quarkmind-sc2 -Dquarkus.profile=sc2
```

## Dependencies

```
quarkmind
  -> casehub-engine + casehub-engine-api    (CaseFile blackboard, CaseHub runtime, Worker dispatch)
  -> casehub-engine-ledger                  (TrustCandidateClassifier, trust-weighted routing)
  -> casehub-engine-planning                (WritablePanelImpl, CaseContextImpl)
  -> casehub-engine-persistence-memory      (in-memory SPIs for game-loop ticks)
  -> casehub-engine-scheduler-quartz        (JobScheduler SPI)
  -> casehub-qhorus + casehub-qhorus-api    (advisory channel for LLM observers)
  -> casehub-ledger + casehub-ledger-api    (trust-weighted strategy routing)
  -> casehub-ledger-persistence-memory      (in-memory trust store)
  -> casehub-eidos + casehub-eidos-api      (agent descriptors, disposition traits)
  -> casehub-eidos-vocab                    (ConscientiousnessTerm vocabulary)
  -> casehub-eidos-memory                   (in-memory agent registry stubs)
  -> casehub-neocortex-memory-cbr-inmem     (in-memory CBR for strategy learning)
  -> casehub-neocortex-inference-*          (ONNX detectors; -bayes: evidence fusion)
  -> casehub-agency                         (reusable summarisation framework)
  -> casehub-platform + casehub-platform-api (identity, preferences)
  -> casehub-platform-agent-claude, -router, -config (LLM access)
  -> quarkus-quinoa                         (web UI build of the workbench)
  -> jts-core                               (NavMesh triangulation)
  -> Drools 10.1.0                          (rule-based strategy, tactics, scouting, pattern classification, dominance weights)
  -> Quarkus Flow 0.13.0                    (durable economics build order execution)
  -> ocraft-s2client-protocol 0.4.21        (SC2 protobuf types)
  -> LangChain4j                            (LLM integration for advisory/commentary/coaching)
  -> Playwright 1.49.0                      (E2E visualizer testing, test scope)
```

## Chat Agency System (quarkmind-chat)

Multi-character AI orchestration for Discord-based social gameplay.

### ChatAgencyLoop

Core orchestration loop managing multi-character AI agents in Discord channels. Stateless design with `CharacterContext` per character (thread-safe via `ConcurrentHashMap.newKeySet()` for `participatedThreadIds`). Bounded buffers for message history and identity detection.

### Chat Protocol

- `ChatIntent` sealed interface + `ChatPerception` + `WakeReason` — core chat abstractions
- `AttentionClassifier`, `ChatDeltaReport`, `OutputGovernor`, `ProactiveDecisionGate` (quarkmind-core) — perception pipeline
- `ChatObservationRenderer` (quarkmind-core), `ChatPerceptionBridge`, `ChatWorldBridge` — between the chat platform and the agent
- `DiscordEventSource`, `DiscordIdentityDetector` — Discord adapter

### Character Management

`ChatCharacterManager` orchestrates multiple AI characters with distinct personalities.

### Personality Evolution

`ReflectionDispositionActivator` (SPI) and `PersonalityEvolutionPipeline` in quarkmind-core let personalities change with reflections. The needs, channel pacing and LLM reflection classes that were in quarkmind-chat were replaced in #282 by the social-cognition classes of casehub-agency (`InnerLifeOrchestrator`).

### Memory Integration

- `ChatMemoryFacade` — recall, ingest, `scoreImportance`
- `IdleReflectionTrigger` — triggers reflection during idle periods
- Commentary-CBR integration for narrating learning from past games

### Workbench UI (in quarkmind-sc2, not in the chat module)

The workbench (`quarkmind-sc2/src/main/webui`) migrated to Lit web components via blocks-ui integration. Commentary pipeline and Playwright test suite rewritten for the new component architecture.

---

## Claude for Commentary and Coaching

Commentary, coaching and advice ask Claude through the platform's `ChatModel`. By default that is Claude on Google Vertex AI (`casehub.platform.agent.default-backend=vertex`). Name your project in `quarkmind-sc2/agent-config.yaml`; git ignores the file, because this repository is public:

```yaml
providers:
  - vendor: vertex
    project: my-gcp-project
    location: global
    model: claude-sonnet-5

defaults:
  backend: vertex
```

Sign in once with `gcloud auth application-default login`. No API key is needed.

- Set `model`: the platform's default, `claude-sonnet-4-20250514`, is not found on Vertex.
- A model has to be enabled for the project, and quotas differ per location. "Publisher model was not found" means the first, status 429 the second.
- `defaults.backend` and `casehub.platform.agent.default-backend` must name the same backend.
- `~/.casehub/agent-config.yaml` is read too. The project's file wins, per vendor as a whole and not per line.

Without the file the app starts and reports its Claude workers as ready, but every call fails.

Commentary also has a switch, `quarkmind.commentary.enabled`. It is on in the `replay` profile only.

With the file in place, the integration tests (`mvn verify -DskipITs=false`) make real calls that cost money (#921).

## What It Does NOT Do

Everything below belongs in the foundation:

- Trust scoring computation (casehub-ledger)
- Agent disposition personality model (casehub-eidos)
- CBR case memory storage (casehub-neocortex)
- Commitment lifecycle (casehub-qhorus)
- Event summarisation framework (casehub-agency)
- Human task inbox (casehub-work -- not applicable at game AI tick granularity)
