# quarkmind -- Contributor Guide

> Internals, architecture, and extension points for quarkmind platform contributors.

**GitHub:** [casehubio/quarkmind](https://github.com/casehubio/quarkmind)

---

## Module Structure

### What It Owns

- **SC2 domain model:** game state, units, buildings, actions, intents; `SC2Data` -- all game constants (costs, timings, ranges, armour, attributes); `UnitCosts` exhaustive `EnumMap`; `UnitCombatStats`, `UnitDefenses`, `UnitAttribute`
- **Plugin seam interfaces:** `StrategyTask`, `EconomicsTask`, `TacticsTask`, `ScoutingTask` -- each extends QuarkMind's own `TaskDefinition` interface (`io.quarkmind.agency.task`, in quarkmind-core)
- **Plugin implementations** (all three strategies are live and the router selects one; for the other seams the first one named is live, and the `Basic*` class is used by tests only):
  - Strategy: `DroolsStrategyTask` (primary Drools Rule Units), `EarlyPressureStrategyTask`, `EconomicExpansionStrategyTask` (competing L6 strategies)
  - Economics: `FlowEconomicsTask` (Quarkus Flow), `BasicEconomicsTask` (Java). Currently broken: it throws on every tick (#865)
  - Tactics: `DroolsTacticsTask` (Drools + GOAP), `BasicTacticsTask` (Java)
  - Scouting: `DroolsScoutingTask` (Drools CEP + `CascadingPatternClassifier`), `BasicScoutingTask` (Java)
- **Strategy routing:** `SC2StrategyRouterTask` (CBR-based), `DispositionAwareRoutingStrategy`, `QuarkMindTrustRoutingPolicyProvider`
- **`QuarkMindCaseFile`** -- 45 CaseFile key constants covering observation state, resource budget, agent strategy, intel, commentary triggers, coaching triggers, LLM fallback, CBR and temporal prediction
- **SC2 engine seam:** `SC2Engine` interface; `IntentQueue`; `GameStarted`/`GameStopped` CDI events; sealed `Intent` interface (12 permits: `BuildIntent`, `TrainIntent`, `AttackIntent`, `MoveIntent`, `BlinkIntent`, `MuleCalldownIntent`, `ResearchIntent`, `MorphIntent`, `AbilityIntent`, `UnitDiedIntent`, `BuildingBornIntent`, `BuildingDiedIntent`); `TimedIntent`
- **Mock, emulated, replay, emulated-sc2, and real SC2 profiles**
- **`EmulatedGame`** -- full physics simulation: per-worker mining simulated game loop by game loop (`WorkerSimulation`, `SimulatedWorker`, `MineralPatch`, `GasSlot`), parallel training queues, sub-tick train timing, building cost deduction, vespene harvesting, combat (damage, armour, Hardened Shield), blink mechanics, auto-engage, visibility grid (`VisibilityGrid`, `TileVisibility`), building collision with rectangular footprints (#733), enemy AI (`EnemyBehavior`, `TechTree`, `ReactiveStrategy`)
- **`RaceModel`** plugin seam for multi-race `EmulatedGame`: `ProtossRaceModel`, `TerranRaceModel` (MULE calldown and expiry; the MULE mines like a worker), `ZergRaceModel` (larva regen, EGG morphing, Queen energy + auto-inject); `RaceModelFactory`
- **`ReplayValidationHarness`** -- replay ground truth vs `EmulatedGame` per-tick economic divergence
- **`IEM10CommandExtractor`** -- extracts `List<TimedIntent>` from SC2EGSet JSON `gameEvents` using IEM10-era abilLink constants
- **Pathfinding:** `NavMesh`, `NavMeshBuilder`, `NavMeshPathfinder` (triangulated mesh, funnel paths) for gas walks and other worker walks; `BaseLayout`, `GroundTriangles` and `PathFinder` (SC2's own path finder, #916) for walks to and from minerals. `profiler/path-finder.py` is the same in Python: change both together, `PathFinderTest` compares them on every recorded loop; `ClearancePathfindingMovement` (paths by unit radius, #805) for army units. `TerrainGrid` (HIGH/LOW/RAMP/WALL height model), `AStarPathfinder` and `PathfindingMovement` are the older tile-based movement; only tests use them now
- **Three.js 3D visualiser:** 65+ unit/building sprites across all 3 races, fog of war, terrain shading, click-to-inspect panel, replay scrub control, Electron wrapper
- **Hierarchical event summarisation:** `MomentDetectionTask` (Drools rule unit), `GamePhaseSummariser`, `GameArcSummariser`; four-level temporal abstraction: raw ticks -> moments -> phases -> arcs. Pre-positioned for `casehub-agency` migration.
- **LLM advisory team:** 12 `AgentDescriptor` configurations in `QuarkMindAgentRegistrar`: 6 advisory (crisis/strategic/economic x 2 dispositions), 4 commentary (reactive/narrative x 2 dispositions), 2 coaching (directive/socratic). `DispositionAwareRoutingStrategy`, `AdvisoryWorkerFactory`, trust scoring via `AdvisoryMilestoneOutcomeRecorder`.
- **Commentary system:** `CommentaryWorkerFactory` creates reactive + narrative workers; `CommentaryAccumulator` manages output accumulation; `CommentaryTriggerBuilder` generates triggers from game events; `NarrativeContextHolder` maintains cross-tick narrative state
- **Coaching system:** `CoachingWorkerFactory`, `CoachingTriggerBuilder`, `CoachingComplianceEvaluator` (position-based verification: `ArmyCentroidMovement`, `ExpansionPlacement`, `UnitsNearLocation`, `LocationResolver`), `CoachingSessionSelector`, `CoachingEffectivenessTrustRecorder`
- **Enemy strategy classifier:** `CascadingPatternClassifier` (three-tier cascade: Drools → Bayesian fusion → LLM) + `PatternClassificationRuleUnit` (Drools CEP); `ConfidenceRevision` (decay, counter-indication, multi-archetype publishing); `AssessmentSource` tags tier origin (DROOLS/FUSION/LLM); `HypothesisTrackerFusion` fuses the binary ONNX detector outputs and carries the result from one assessment to the next; `DetectorOrchestrator` (Bayesian Junction Tree, `EvidenceFusionEngine`) is used only with `quarkmind.classifier.fusion.mode=detector`; neither gets the Drools markers; race guards prevent false positives in cross-race matchups
- **Dominance assessment:** `MultiFactorDominanceAssessor` (economy, tech, army value, base count, map control); `DominanceWeightStrategy` SPI with `TemporalDominanceWeightStrategy`, `SituationalDominanceWeightStrategy` (deprecated), `DroolsDominanceWeightStrategy` (DRL rule-driven); `WeightContext`, `WeightModifier`
- **Strategy taxonomy:** `StrategyTaxonomy` -- 69 `StrategyArchetype` entries across all 3 races, 3 game phases, 6 categories; matchup-keyed counter data (`CounterEntry`, `CounterInfo`)
- **Dynamic phase detection:** `StateBasedPhaseResolver` implements `PhaseResolver`; resolves `GamePhase` from supply thresholds, expansion count, tech tier presence, and game time
- **CBR integration:** `SC2StrategyRouterTask` queries `CbrRecordStore` for past game experiences; `SC2GameCbrCase` captures matchup + game state features; `SC2CbrRetentionObserver` records outcomes
- **EmulatedSC2Server:** SC2 protocol wrapper over `EmulatedGame` -- bidirectional translators (`GameStateToProtobuf`, `ProtobufToIntent`), walkability bitmap encoding, full `ResponseObservation` round-trip
- **Map terrain extraction:** `MapDownloader`, `SC2MapCache`, `SC2MapTerrainExtractor` -- download and parse SC2 map files for terrain grid data

### Code Organisation

`quarkmind-sc2` only. For the other modules see `MODULES.md`.

```
quarkmind-sc2/src/main/java/io/quarkmind/
  domain/              Plain Java records and enums -- no framework deps;
                       NavMesh*, ContourTracer, DouglasPeucker, AStarPathfinder
  sc2/                 SC2Engine seam, IntentQueue, events, sealed Intent, SC2WebSocketCodec
  sc2/intent/          the 12 Intent types (listed above), TimedIntent
  sc2/real/            Live SC2 -- QuarkusSC2Transport, RealSC2Engine, SC2BotAgent,
                       ObservationTranslator, ActionTranslator, SC2DebugScenarioRunner
  sc2/emulated/        EmulatedGame, EmulatedEngine, RaceModel (Protoss/Terran/Zerg),
                       EnemyBehavior, ReactiveStrategy, FixedBuildOrderStrategy,
                       EnemyStrategyLibrary, PlayerState, PlayerBehavior, VisibilityGrid,
                       DamageCalculator, PhysicsState, PathfindingMovement,
                       ClearancePathfindingMovement; worker economy: WorkerSimulation,
                       MineralPatch, GasSlot, EconomyConfig; how a worker walks:
                       SimulatedWorker, VelocityBlend, ClearancePush, PathFinder with
                       BaseLayout and GroundTriangles; which patch it is sent on to:
                       WorkerSimulation, LineToPatch;
                       PhysicsEngine, PhysicsBody, PhysicsConfig, PhysicsConfigLoader
  sc2/emulated/server/ EmulatedSC2Server, GameStateToProtobuf, ProtobufToIntent
  sc2/mock/            SimulatedGame, MockEngine, ReplaySimulatedGame, IEM10CommandExtractor,
                       IEM10JsonSimulatedGame
  sc2/mock/scenario/   ScenarioLibrary -- living specification of SC2 behaviour
  sc2/replay/          ReplayEngine, ReplayCommandExtractor, ReplayValidationHarness,
                       GameEventStream, AbilityMapping, DivergenceReport, UnitOrderTracker
  sc2/playbook/        SC2PlaybookRunner, SC2DeliveryHandler, *Baseline and *Snapshot records --
                       recorded SC2 games that the calibration tests replay
  sc2/map/             MapDownloader, SC2MapCache, SC2MapTerrainExtractor
  agent/               AgentOrchestrator, GameStateTranslator, GameTickExecutor,
                       QuarkMindCaseHub, QuarkMindCaseFile, TickOrchestratorWorker,
                       PluginDispatchBroker, PluginOutcomeAuditor, GameSession, ResourceBudget
  agent/plugin/        StrategyTask, EconomicsTask, TacticsTask, ScoutingTask,
                       ScoutingIntelConsumer, ScoutingIntelPayload, ScoutingIntelType,
                       MomentDetectionSeam, SummarisationTickable
  agent/cbr/           SC2StrategyRouterTask, SC2GameCbrCase, SC2CbrRetentionObserver,
                       SC2CbrSchemaRegistrar, SC2ImplementationRoutingStrategy,
                       TemporalCbrTask (a live plugin, runs last), TimelineSampler,
                       SC2AdvisoryCbrRetentionObserver
  agent/               DominanceAssessor, MultiFactorDominanceAssessor,
                       DominanceWeightStrategy, DroolsDominanceWeightStrategy,
                       SituationalDominanceWeightStrategy, TemporalDominanceWeightStrategy,
                       WeightContext, WeightModifier,
                       DispositionAwareRoutingStrategy, StrategyTaxonomy,
                       StateBasedPhaseResolver, PhaseResolverProducer,
                       MilestoneOutcomeRecorder, AdvisoryMilestoneOutcomeRecorder, MilestoneConfig,
                       MilestoneTrigger, MilestoneEvent,
                       ScoutingIntelBroker, PluginDecisionEvent, AdvisoryTriggerBuilder
  plugin/              DroolsStrategyTask, BasicEconomicsTask, BasicScoutingTask,
                       BasicTacticsTask, DroolsTacticsTask,
                       EarlyPressureStrategyTask, EconomicExpansionStrategyTask
  plugin/advisory/     AdvisoryChannelBroker, AdvisoryChannelBackend,
                       AdvisoryWorkerFactory, QuarkMindAgentRegistrar (12 agents),
                       CompletionCallback
  plugin/coaching/     CoachingWorkerFactory, CoachingChannelBroker, CoachingTriggerBuilder,
                       CoachingComplianceEvaluator, CoachingSessionSelector,
                       CoachingEffectivenessTrustRecorder, CoachingDispositionRegistrar,
                       position verification: ArmyCentroidMovement, ExpansionPlacement,
                       UnitsNearLocation, LocationResolver, LocationReference,
                       CoachingAdvice, CoachingUrgencyTier, CoachingDomain
  plugin/commentary/   CommentaryWorkerFactory, CommentaryChannelBroker,
                       CommentaryChannelBackend, CommentaryAccumulator,
                       CommentaryTriggerBuilder, NarrativeContextHolder,
                       CommentaryType, Commentary
  plugin/drools/       StrategyRuleUnit, TacticsRuleUnit, DominanceWeightRuleUnit,
                       AdvisoryFact
  plugin/flow/         EconomicsFlow, FlowEconomicsTask, EconomicsDecisionService,
                       EconomicsLifecycle, GameStateTick
  plugin/scouting/     DroolsScoutingTask, CascadingPatternClassifier,
                       StrategyFeatureExtractor, CascadeResult,
                       PatternClassificationRuleUnit, ScoutingRuleUnit,
                       ConfidenceRevision, EvidenceMarker, ScoutingSessionManager,
                       events: EnemyArmyNearBase, EnemyExpansionSeen, EnemyUnitFirstSeen
  sc2/detector/        DetectorOrchestrator, DetectorRegistry, SC2NetworkBuilder,
                       HypothesisTrackerFusion, DetectorCatalogConfig, FeatureTier
  plugin/summarisation/ MomentDetectionTask, MomentDetectionRuleUnit, MomentBroker,
                       MomentConsumer, GameMoment, GameMomentType, GamePhaseSummariser,
                       GameArc, GameArcSummariser, SummarisationLifecycle, TacticalPosture
  plugin/tactics/      GoapPlanner, GoapAction, WorldState,
                       FocusFireStrategy, LowestHpFocusFireStrategy,
                       OverkillRedirectFocusFireStrategy,
                       KiteStrategy, DirectKiteStrategy, TerrainAwareKiteStrategy
  qa/                  QA REST endpoints, GameStateBroadcaster, GameStateSocket,
                       SpriteProxyResource -- dev/test only (@UnlessBuildProfile("prod"))
  qa/workbench/        WorkbenchSocket, WorkbenchBroadcaster, WorkbenchEnricher, payloads
```

Two Electron window wrappers are at the repo root: `electron/` (live visualizer) and `electron-app/` (replay viewer). Both still look for a jar of the former single-module build in `target/` at the repo root, so neither can start Quarkus any more. `npm start` in `electron/` opens a window on a Quarkus that already runs on port 8080.

**Drools rule files (6):**

| File | Rule Unit | Purpose |
|------|-----------|---------|
| `StarCraftStrategy.drl` | `StrategyRuleUnit` | Posture-driven strategy assessment |
| `StarCraftTactics.drl` | `TacticsRuleUnit` | Unit group classification for GOAP |
| `DroolsScoutingTask.drl` | `ScoutingRuleUnit` | CEP scouting event processing |
| `PatternClassification.drl` | `PatternClassificationRuleUnit` | Enemy strategy detection with race guards |
| `DominanceWeightAdjustment.drl` | `DominanceWeightRuleUnit` | Rule-driven dominance weight resolution |
| `MomentDetectionTask.drl` | `MomentDetectionRuleUnit` | Significant game moment detection |

## Internal Architecture

### Agentic Harness Structure

| Layer | CaseHub primitive | QuarkMind expression |
|-------|-------------------|---------------------|
| Agent coordination | `casehub-engine` CaseHub runtime | `QuarkMindCaseHub extends CaseHub` with `signalAndAwaitSync` per tick; `TickOrchestratorWorker` runs the plugins one after another in the calling thread (`executeInline()`), then the result is signalled to the engine |
| Plugin tasks | `TaskDefinition` (QuarkMind-owned) | `StrategyTask`, `EconomicsTask`, `TacticsTask`, `ScoutingTask` |
| Plugin dispatch | `PluginDispatchBroker` | DECLINE/DONE on plugin activation transitions; writable context with delta tracking via `MutableMapCaseContext` |
| Adaptive selection | Binding conditions | Plugin selection based on game state in CaseFile; `requires()` + `activateIf()` two-stage gate |
| Durable execution | Quarkus Flow | `FlowEconomicsTask` -- build order execution with retry |
| Rule-based reasoning | Drools 10.1.0 | `DroolsStrategyTask`, `DroolsTacticsTask`, `DroolsScoutingTask`, `CascadingPatternClassifier`, `DroolsDominanceWeightStrategy` |
| Bayesian evidence fusion | `casehub-neocortex-inference-bayes` | `HypothesisTrackerFusion` fuses the binary detector outputs and carries the result to the next assessment; `DetectorOrchestrator` with `EvidenceFusionEngine` is the other mode; `DetectorRegistry` manages detector catalog |
| Typed advisory channel | `casehub-qhorus` | `ScoutingIntelBroker` publishes to `quarkmind-scouting-intel`; plugins read the latest intel with `current()`; coaching channel separate |
| Trust-weighted routing | `casehub-ledger` | Four-phase Bayesian Beta maturity; `MilestoneOutcomeRecorder` records each strategy at game end; `AdvisoryMilestoneOutcomeRecorder` also records the LLM advisors at milestones during the game. Strategy milestones are still a no-op (#866) |
| CBR experience learning | `casehub-neocortex` | `SC2StrategyRouterTask` queries `CbrRecordStore`; `SC2CbrRetentionObserver` records game outcomes with strategy features |
| Agent personalities | `casehub-eidos` | 12 `AgentDescriptor` configurations with `ConscientiousnessTerm` disposition traits; `DispositionAwareRoutingStrategy` composes trust + disposition |
| Event summarisation | `casehub-agency` | `MomentDetectionTask` (Drools) -> `GamePhaseSummariser` -> `GameArcSummariser`; four-level temporal abstraction |

### Layer Taxonomy

The layered structure applies to the agentic harness -- not to the SC2 emulation layer, which is domain-specific.

| Layer | Adds | Status |
|-------|------|--------|
| 1 | Naive game loop -- direct plugin calls, no CaseHub | complete (conceptual) |
| 2 | casehub-engine blackboard -- shared state between plugins | complete |
| 3 | casehub-qhorus -- typed inter-plugin communication (dual-stack) | complete |
| 4 | casehub-ledger -- audit trail for agent decisions | complete |
| 5 | Adaptive plugin selection -- binding conditions | complete |
| 6 | Trust routing -- four-phase Bayesian Beta; game-end trust for strategies, milestone trust for advisors | complete |
| 7 | Comparison vs naive game AI | complete |

### casehub-engine Phase 2 Migration

`QuarkMindCaseHub extends CaseHub` with `signalAndAwaitSync` per tick. `TickOrchestratorWorker` runs the plugins one after another in the calling thread (`executeInline()`), then the result is signalled to the engine. `MutableMapCaseContext` provides writable context with delta tracking. `casehub-poc` dependency removed. `MapCaseContext` provides read-only snapshot for cross-tick safety.

### Plugin System Internals

Each plugin seam is a CDI interface extending `TaskDefinition`. Swap an implementation by providing a new `@ApplicationScoped @CaseType("starcraft-game")` bean -- no wiring changes elsewhere. `QuarkMindCaseHub` injects `Instance<TaskDefinition>`, which also keeps Arc from removing the beans as unused, and sorts what it finds by the prefix of `getId()`: `scouting.` → `strategy-routing.` → `strategy.` → `tactics.` → `economics.` → `summarisation.`. Other prefixes run last.

If a plugin throws, `TickOrchestratorWorker` logs the error and runs the rest of the chain. A plugin that fails on every tick shows up only in the log (#865).

**R&D Framework Assignments:**

| Task | Class | Framework | Approach |
|---|---|---|---|
| `StrategyTask` | `DroolsStrategyTask` | Drools 10.1.0 Rule Units | Forward-chaining DRL rules write `STRATEGY` key to CaseFile; Java dispatches intents. The rules are compiled when the application runs (`RuleUnitProducer`). |
| `EconomicsTask` | `FlowEconomicsTask` | Quarkus Flow 0.13.0 | Per-tick Flow instance via `@Incoming` + `startInstance(tick)`. Single `consume()` step calls all four decisions sequentially (budget reset prevention). |
| `TacticsTask` | `DroolsTacticsTask` | Drools + custom Java GOAP | Drools classifies unit groups (rule phase 1); Java A* finds cheapest action plan per group (rule phase 2). First action dispatched as `AttackIntent`/`MoveIntent`. |
| `ScoutingTask` | `DroolsScoutingTask` | Drools CEP + Java-managed buffers | Fresh `RuleUnitInstance` per tick from Java `Deque` buffers. Avoids Drools Fusion STREAM mode incompatibility. |

**Competing strategy implementations (L6):** `EarlyPressureStrategyTask`, `EconomicExpansionStrategyTask` -- selected by `SC2StrategyRouterTask`, which writes `STRATEGY_SELECTED_ID`; each strategy's `activateIf()` compares it with its own ID.

**Tactics strategies (CDI seam):**
- Focus fire: `FocusFireStrategy` (base), `LowestHpFocusFireStrategy`, `OverkillRedirectFocusFireStrategy`
- Kiting: `KiteStrategy` (interface), `DirectKiteStrategy`, `TerrainAwareKiteStrategy` (configurable via `quarkmind.tactics.kite.strategy` property)

### Enemy Strategy Classifier

`CascadingPatternClassifier` orchestrates a three-tier cascade: Drools (fast, deterministic) → Bayesian fusion (fast, learned) → LLM (slow, flexible). `PatternClassificationRuleUnit` fires Drools CEP rules to produce evidence markers. If Drools confidence exceeds the threshold (0.7), the cascade resolves immediately. Otherwise, `HypothesisTrackerFusion` fuses the binary detector outputs (or `DetectorOrchestrator`, a Bayesian Junction Tree, with `quarkmind.classifier.fusion.mode=detector`). If fusion confidence exceeds its threshold (0.5), it resolves. Otherwise, an async LLM fallback triggers. Each assessment is tagged with `AssessmentSource` (DROOLS/FUSION/LLM). Rules are race-guarded to prevent false positives. `ConfidenceRevision` applies temporal decay and counter-indication suppression. Classification accuracy calibrated at >= 70% against IEM10 replay dataset. After cumulative update, the classifier detects strategy transitions via dominant-archetype tracking with hysteresis (`TRANSITION_MIN_CONFIDENCE`, `TRANSITION_GAP_MARGIN`). Transitions are emitted as `StrategyTransition` records, enriched with curated `TransitionPath` coaching text from `strategy-taxonomy.yaml`, and published through `ScoutingIntelPayload.TransitionDetected` to coaching, advisory, workbench, and CBR consumers.

### Dominance Assessment Pipeline

1. `MultiFactorDominanceAssessor` computes per-factor scores: economy, tech, army value, base count, map control
2. `DominanceWeightStrategy` SPI resolves factor weights per game phase and situation
3. `DroolsDominanceWeightStrategy` uses DRL rules (`DominanceWeightAdjustment.drl`) for weight resolution
4. `WeightModifier` records enable rule-based weight adjustments with `WeightContext` (game frame, phase, pattern assessments)

### Coach Mode Pipeline

Active when `quarkmind.game.mode=coach`. The `%coach` profile alone does not set it. Human plays; AI observes and advises.

1. `CoachingTriggerBuilder` detects coaching-worthy moments from game state changes
2. `CoachingSessionSelector` picks appropriate coaching agent based on `CoachingUrgencyTier` and disposition
3. `CoachingWorkerFactory` creates LLM workers with game state context + `StrategyTaxonomy` counter data
4. `CoachingComplianceEvaluator` verifies compliance with position-based predicates:
   - `ArmyCentroidMovement` -- did army move in advised direction?
   - `ExpansionPlacement` -- was expansion built at advised location?
   - `UnitsNearLocation` -- are units positioned near advised location?
5. `CoachingEffectivenessTrustRecorder` writes trust attestations based on compliance verification outcomes

### Commentary System

Dual-pattern narration: reactive (immediate game event commentary) and narrative (contextual story-arc narration). `CommentaryTriggerBuilder` generates triggers; `CommentaryAccumulator` manages output; `NarrativeContextHolder` maintains cross-tick narrative state. Two `CommentaryType` modes with separate output keys.

### Hierarchical Event Summarisation

Four-level temporal abstraction pipeline:

1. **Raw ticks** -- per-tick game state
2. **Moments** -- `MomentDetectionTask` (Drools rule unit) detects significant events (`GameMoment` with `GameMomentType`); `MomentBroker` publishes to `MomentConsumer` subscribers
3. **Phases** -- `GamePhaseSummariser` aggregates moments into phase summaries
4. **Arcs** -- `GameArcSummariser` detects narrative arcs across phases

Pre-positioned for `casehub-agency` migration.

## Emulation Engine

### Engine Architecture

`EmulatedGame` is a physics referee: holds `PlayerState friendly` + `PlayerState enemy`; both players share the same `applyIntent(Intent, PlayerState)` and `IntentQueue` drain path. Race-specific mechanics are fully delegated to a `RaceModel` plugin.

| Component | Role |
|-----------|------|
| `EmulatedGame` | Central physics simulation; `tick()` runs 22 game loops: worker simulation (income comes from worker deliveries), movement, combat, production |
| `EmulatedEngine` | `SC2Engine` wrapping `EmulatedGame`; active on `@IfBuildProfile("emulated")`; wires `EnemyBehavior` at `joinGame()` using race + strategy from `EmulatedConfig` |
| `WorkerSimulation` | Mining and gas for one player: patch choice, waiting, harvest, deposit. The rules SC2 follows and where this differs are in `docs/sc2-physics-constants.md` §0 |
| `PhysicsEngine` | Continuous-space movement with collision for army units; switched on by `EmulatedEngine` and `EmulatedSC2Server`. Workers are not part of it: they walk by `SimulatedWorker.moveOneLoop` and mine the same with the engine on or off (#897) |
| `PlayerState` | Per-player state: units, buildings, completed upgrades, minerals, vespene, supply. Production queues, pending completions and movement and combat maps are in `PhysicsState`. The staging area is in `EnemyBehavior`. |
| `PlayerBehavior` | Interface: `tick(GameState, IntentQueue)` -- drives decisions for one player per tick |
| `EnemyBehavior` | `implements PlayerBehavior`; owns production loop, tech-tree gating, attack launch, retreat, strategy switching |
| `RaceModel` | Plugin seam for race-specific `EmulatedGame` behaviour. Methods: `seedInitialState`, `tickPassive`, `canProduce` (takes `PlayerStateView`, returns `ProductionDecision`: PROCEED/BLOCKED — structurally read-only, #165), `onProductionCommitted`, `onUnitSpawned`, `onCalldown` (default no-op; handles direct ability-use spawns e.g. MULE; receives full `PlayerState`), `trainCount` (default 1; `ZergRaceModel` returns 2 for ZERGLING), `onBuildingComplete`, `handleAbility` (Chrono Boost, MULE calldown), `trainingSpeedMultiplier`, `buildWorkerPauseTicks`, `workerType`, `townHallTypes`. Forward-compatible with #74 (pluggable races). |
| `ProtossRaceModel` | `RaceModel` for Protoss: seeds 12 Probes + NEXUS; `canProduce` always returns PROCEED, the other production methods are no-op; Nexus energy regen in `tickPassive`, spent on Chrono Boost. |
| `TerranRaceModel` | `RaceModel` for Terran: seeds 12 SCVs + CC; `canProduce` always returns PROCEED (no larva gate); MULE calldown via `MuleCalldownIntent` → `handleMuleCalldown` → `onCalldown` (spawns MULE at OC position, registers expiry); the MULE mines as a worker and expires in `tickPassive`. |
| `ZergRaceModel` | `RaceModel` for Zerg: seeds 12 Drones + HATCHERY + OVERLORD (supply=14); larva counter per hatchery with 245-loop regen; EGG unit spawned on morph commit (FIFO queue per hatchery); Queen energy regen + auto-inject in `tickPassive`. Overlord supply is not here: `EmulatedGame` adds it from `SC2Data.unitSupplyProvided`. |
| `EnemyStrategyLibrary` | Static registry of 9 named strategies (3 Protoss, 3 Zerg, 3 Terran) + `REACTIVE`; `forName(String)` and `randomForRace(Race)` return fresh instances |
| `EnemyStrategy` | Interface: `name()`, `race()`, `mineralsPerTick()`, `attackConfig()`, `nextUnit(obs)`, `shouldSwitch(obs)` |
| `FixedBuildOrderStrategy` | Loops a fixed `List<UnitType>`, never switches |
| `ReactiveStrategy` | `EnemyStrategy` implementation: re-evaluates every N frames, counter-picks based on dominant friendly unit type |
| `TechTree` | Domain class: static prerequisite graph for all three races; `canTrain(unit, builtSet)` and `nextRequired(unit, builtSet)` |
| `DamageCalculator` | Combat damage computation with armour and Hardened Shield |
| `VisibilityGrid` | Per-tile visibility tracking (`TileVisibility`); fog of war |
| `PhysicsState` | Physics simulation state container |

### Combat Model

Two-pass simultaneous combat resolution prevents order-dependency:
1. **Collect phase**: for every unit (friendly and enemy), if an opponent is within weapon range, accumulate effective damage. No explicit `AttackIntent` required -- units fire automatically at the nearest in-range opponent each tick (auto-engage).
2. **Apply phase**: subtract from health (shields first for Protoss), remove units at HP <= 0.

### Emulation Stages (E1-E6 Complete)

What each stage brought and what has replaced it since: `docs/roadmap-sc2-engine.md`, Phase 5.

### EmulatedSC2Server

SC2 protocol wrapper over `EmulatedGame` for `%emulated-sc2` profile. Bidirectional translators:
- `GameStateToProtobuf` -- converts `EmulatedGame` state to SC2 `ResponseObservation`
- `ProtobufToIntent` -- converts SC2 protobuf actions to `Intent` objects

Enables full agent stack testing against emulated physics using the real SC2 protocol -- without a live SC2 binary.

## Replay Infrastructure

| Component | Role |
|-----------|------|
| `ReplayEngine` | `SC2Engine` for `%replay` profile -- observe-only, records agent intents |
| `ReplaySimulatedGame` | Replay-driven variant driven from real `.SC2Replay` tracker events (PlayerStats, UnitBorn, UnitDied, UnitInit, UnitDone, UnitPositions) |
| `GameEventStream` | Thin MPQ reader: `events(Path) -> List<Event>` |
| `AbilityMapping` | Stateful `CmdEvent` -> `Intent` translator; owns selection state per player |
| `ReplayCommandExtractor` | Orchestrates `GameEventStream` + `AbilityMapping` -> `ReplayCommandStream` |
| `ReplayValidationHarness` | Per-tick economic divergence comparison: replay ground truth vs `EmulatedGame` |
| `IEM10CommandExtractor` | Extracts `List<TimedIntent>` from SC2EGSet JSON `gameEvents` using IEM10-era abilLink constants |
| `DivergenceReport` | Per-tick divergence metrics |
| `UnitOrderTracker` | Tracks unit production orders across replay events |

**IEM10 validation:** Measured on 30 IEM10 games, providing statistical coverage across PvT, PvZ, PvP matchups. `ReplayValidationTest` holds `firstUnitDivergenceTick >= 14` and `maxUnitDelta <= 3` on one AI Arena replay.

## Visualizer

Three.js 3D visualizer renders game state each tick, served over WebSocket, in a browser or an Electron window.

| Component | Role |
|-----------|------|
| `GameStateBroadcaster` | `SC2Engine` frame listener; pushes JSON to all WebSocket clients per tick |
| `visualizer.js` | Three.js WebGL: 3D terrain, directional canvas-2D sprite textures, fog of war, health tinting, unit/building inspect panel overlay, SC2-style and free-orbit camera |
| `visualizer.html` | Loads `blocks/workbench-blocks.js` (Vite-built Lit components), three.min.js, and visualizer.js; Quinoa manages the webui build |
| `src/main/webui/` | Vite + Lit project: `qm-pattern-page`, `qm-coaching-page`, `qm-strategy-page`, `qm-commentary-page` render inside `<blocks-detail-pane>` Shadow DOM |
| `WorkbenchSocket` | WebSocket endpoint (`/ws/workbench`); pushes pattern/strategy/coaching/commentary events and commentary history-on-connect |
| `electron/main.js` | With `npm start`: opens an OS window on a running Quarkus. Starting Quarkus itself (`npm run start:app`) is broken, see Code Organisation |

**Renderer migration:** PixiJS 8 (E1-E13) replaced by Three.js (E14) for 3D orbiting camera, terrain height, directional sprite sheets.

**Canvas testing:** `window.__test` semantic API exposed from `visualizer.js` -- provides semantic assertions (sprite counts, positions, panel text, pixel samples) for Playwright E2E tests.

## Dependencies

### Depends On

```
quarkmind
  -> casehub-engine + casehub-engine-api      (CaseHub runtime, CaseContext, CaseDefinition)
  -> casehub-engine-ledger                    (TrustCandidateClassifier, TrustWeightedAgentStrategy)
  -> casehub-engine-planning                  (WritablePanelImpl, CaseContextImpl)
  -> casehub-engine-persistence-memory        (in-memory SPIs: CaseInstanceRepository, EventLogRepository, etc.)
  -> casehub-engine-scheduler-quartz          (JobScheduler SPI for engine runtime)
  -> casehub-qhorus + casehub-qhorus-api      (advisory channel; messaging persistence)
  -> casehub-ledger + casehub-ledger-api      (trust scoring, outcome recording)
  -> casehub-ledger-persistence-memory        (in-memory trust store for game-loop speed)
  -> casehub-eidos + casehub-eidos-api + vocab (agent descriptors, disposition traits, ConscientiousnessTerm)
  -> casehub-eidos-memory                     (in-memory agent registry stubs)
  -> casehub-neocortex-memory-cbr-inmem       (in-memory CBR store for strategy learning)
  -> casehub-neocortex-inference-*            (ONNX detectors; -bayes: evidence fusion)
  -> casehub-agency                           (reusable summarisation framework)
  -> casehub-platform + casehub-platform-api  (identity, preferences, MockPreferenceProvider)
  -> casehub-platform-agent-claude, -router, -config (LLM access)
  -> quarkus-quinoa                           (web UI build of the workbench)
  -> Drools 10.1.0                            (rule-based reasoning: strategy, tactics, scouting, pattern classification, dominance weights, moment detection)
  -> Quarkus Flow 0.13.0                      (durable economics build order execution)
  -> ocraft-s2client-protocol 0.4.21          (SC2 protobuf types; no Vert.x/RxJava2 -- bot jar removed)
  -> jts-core 1.19.0                          (NavMesh triangulation)
  -> LangChain4j                              (LLM integration for advisory/commentary/coaching)
  -> quarkus-smallrye-fault-tolerance          (@Fallback on the SC2 connection)
  -> quarkus-messaging                         (SmallRye Reactive Messaging -- in-memory channel to EconomicsFlow)
  -> quarkus-jdbc-h2                           (H2 for qhorus named datasource)
  -> Playwright 1.49.0                         (E2E visualizer testing, test scope)
```

### Depended On By

None -- QuarkMind is a leaf application. No other CaseHub module depends on it.

## Testing

Which tests exist, what each measures and how to run the SC2 recorders: `docs/guides/test-catalog.md`.

- **Unit tests** (plain JUnit, no CDI): domain records, `SimulatedGame`, `EmulatedGame` (all race models), `IntentQueue`, `MockPipelineTest`, `ScenarioLibrary`, `GameStateTranslator`, `TerrainGrid`, `AStarPathfinder`, `PathfindingMovement`, `AbilityMapping`, `ReplayCommandExtractor`, `IEM10CommandExtractor`, `SC2TrainTimeCalibrationTest`, `SC2BuildTimeCalibrationTest`, coaching position verification, commentary accumulation, pattern classification, dominance weight calculation
- **Integration tests** (`@QuarkusTest`; the `*IT` classes are skipped unless you pass `-DskipITs=false`): `QaEndpointsTest`, `FullMockPipelineIT`, `AdaptivePluginSelectionIT`, `TrustWeightedStrategyIT`, `StrategyOutcomeRecordIT`, `LedgerAuditIT`, `FlowEconomicsTaskIT`, `DroolsScoutingTaskIT`, `DroolsTacticsTaskIT`, `AdvisoryIntegrationIT`, `CommentaryIntegrationIT`, `CoachingIntegrationIT`, `SummarisationPipelineIT`, `MomentBrokerIT`
- **Drools Rule Unit tests** (`@QuarkusTest` required -- `RuleUnitProducer` makes the rule units as CDI beans): `DroolsStrategyTaskTest`, `DroolsTacticsRuleUnitTest`, `DroolsScoutingRulesTest`, `PatternClassificationRuleUnitTest`, `DominanceWeightRuleUnitTest`
- **Replay divergence report** (`@Tag("report")`, `mvn test -pl quarkmind-sc2 -Preport`): `ReplayValidationReportTest` -- excluded from default run
- **Benchmark tests** (`@Tag("benchmark")`, `mvn test -pl quarkmind-sc2 -Pbenchmark`): `EmulatedGameBenchmarkTest`, `GameLoopBenchmarkTest`; `TickTimings` record in `AgentOrchestrator` exposes per-phase breakdown
- **Diagnostic tests** (`@Tag("diagnostic")`, `-Pdiagnostic`) and **real-SC2 recorders** (`@Tag("sc2")`, `-Psc2`; needs the sideloaded SC2, see `docs/sc2-physics-constants.md` §0 Recording SC2 Baselines)
- **Playwright E2E tests** (`@Tag("browser")`): sprite counts/positions/health tinting/death; panel inspect; pixel-colour sampling for minerals, geysers, creep; fog; `window.__test` semantic API
- **Pattern classification calibration**: `PatternClassificationCalibrationTest` asserts at least 70% for rushes and air threats. `ScoutingCalibrationTest` prints enemy unit counts per matchup. Both run with `-Pbenchmark`
- **IEM10 multi-game validation**: `IEM10MultiGameValidationTest` -- cross-validated across 30 games

**Testing rules:**
- Never use `@QuarkusTest` for tests that can be plain JUnit
- Exception: Drools Rule Unit tests require CDI (they inject beans of `RuleUnitProducer`)
- WebSocket tests: `java.net.http.WebSocket` (not Tyrus -- classloader conflict with Quarkus)

## Current State

**Emulation accuracy:** one worker walks and mines exactly as in SC2, also with map terrain and the physics engine on (#897); many workers, gas and the economy do not match yet (#896, order in `docs/sc2-worker-ladder.md`). Current figures, rules and open gaps: `docs/sc2-physics-constants.md`.

- Sub-tick train timing via `TimedIntent` with `completionLoop`; `firstUnitDivergenceTick >= 14`, `maxUnitDelta <= 3` (`ReplayValidationTest`, one replay); measured on 30 IEM10 games
- Per-worker mining simulation, one game loop at a time
- Multi-race support: Protoss, Terran (MULE), Zerg (larva/Queen/EGG)
- Parallel training queues per building with supply reservation
- Auto-engage combat; building collision with rectangular footprints
- NavMesh pathfinding with funnel paths
- `PhysicsEngine` moves army units only. Workers walk by `SimulatedWorker.moveOneLoop` in every set-up (`docs/sc2-physics-constants.md` §0)

**Harness layer:** Layers 1-7 complete. 12 LLM agent configurations. CBR strategy routing. 69-archetype strategy taxonomy with matchup-keyed counter data. Dynamic phase resolution. Trust scoring at game end for strategies and at milestones for LLM advisors. The economics plugin throws on every tick (#865).

**Classifier:** Drools CEP pattern detection with confidence revision (decay, counter-indication, multi-archetype publishing). Race-guarded rules. >= 70% accuracy against IEM10 dataset.

**Coaching:** Position-based compliance verification (army movement, expansion placement, unit positioning). Trust recording for coaching effectiveness.

**Commentary:** Dual-pattern narration (reactive + narrative) with narrative context tracking.

## Design Documents

- **`ARC42STORIES.MD`** (project root) -- permanent architecture record, sections 1-13 per the Arc42Stories CaseHub Profile. Covers the harness layer only; SC2 emulation is domain-specific.
- **`docs/adr/`** -- 10 architecture decision records (INDEX.md for full list):
  - ADR-0001: Quarkus Flow placement
  - ADR-0002: Two-pass simultaneous combat resolution
  - ADR-0003: `attackingUnits` Set semantics (superseded -- removed)
  - ADR-0004: Flow single `consume()` step for economics
  - ADR-0005: `SC2Data` shared constants in `domain/`
  - ADR-0006: `EmulatedGame`/`SimulatedGame` separation
  - ADR-0007: `RaceModel` plugin seam
  - ADR-0008: `RaceModel.canProduce` readonly and MULE intent extraction
  - ADR-0009: EigenTrust skip single attestor
  - ADR-0010: Bayesian evidence fusion replaces multi-class ONNX
- **`docs/DESIGN.md`** -- comprehensive design document
- **`docs/plugin-guide.md`** -- plugin developer guide
- **`docs/running.md`** -- all run modes, REST API reference, scenarios
- **`docs/sc2-worker-ladder.md`** -- what is worked on in the emulator, in which order, and how far it is
- **`docs/sc2-physics-constants.md`** -- how SC2 workers, movement and mining behave, the rules for changing the emulator, current accuracy
- **`docs/sc2-path-finder.md`** -- how SC2 finds a worker's way round corners
- **`docs/sc2-dead-ends.md`** -- every idea that failed; look here before trying one
- **`docs/sc2-recordings-index.md`** -- which SC2 recordings exist and what each holds
- **`docs/calibration-catalogue.md`** -- what is calibrated, against which data, with which numbers
- **`docs/guides/emulator-calibration-process.md`** -- how unit production is calibrated against replays
- **`docs/guides/test-catalog.md`** -- every test group and recorder
- **`MODULES.md`**, **`NATIVE.md`** (project root) -- modules; native-image status of each dependency
- **`docs/specs/`** -- design specs for individual features
