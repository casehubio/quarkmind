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

## Current Priority: Foundational Tick-Alignment (#617)

**The EmulatedGame must match SC2 tick-for-tick.** Compensation constants (mining efficiency factor, gas efficiency override) are forbidden — they mask foundational timing differences and create a treadmill where every physics change requires re-sweeping constants.

**Diagnostic findings (#618→#632, revised #752):** 240 of 305 ticks (78.7%) have per-tick mineral delivery mismatches between EM and SC2 in a controlled 12w economy-only scenario. Collision model changes (#623–#630) reduced mismatches by only 2 ticks. #752 diagnostic revealed the cadence variance assumption was inverted: controlled EM σ=0.85 vs SC2 σ=0.56 — EM is *more* variable, not less. In oracle replays, EM cycle σ=7-10 ticks, driven by expansion walk distances (σ=4-6) not physics uniformity. The rate MAPE gap is unlikely caused by cycle cadence. See `docs/benchmarks/cycle-variance-diagnostic.md`.

**The fix path:**
1. ~~Instrument SC2 observation for per-worker delivery events (orders, buffs, cargo)~~ Done (#621)
2. ~~Record per-worker SC2 baseline (position + task at every tick)~~ Done (#622)
3. Fix EM delivery timing to match SC2 per-tick cadence — #620 (mining cycle decomposition) is the next step
4. Remove efficiency factor (revert to 1.0) — totals must converge naturally

**Design rules for EmulatedGame physics:**
- **No approximations. Replicate SC2's actual mechanisms.** If SC2 uses rectangular tile footprints, use rectangular tile footprints. If SC2 uses per-loop simulation, simulate per-loop. If SC2 uses a flow-field pathfinder, don't substitute a formula. Every approximation — a radius for a rectangle, a formula for a simulation, a constant for a dynamic system — is a compensation by another name. It can never be exactly correct and it creates a treadmill of re-calibration. When you don't know how SC2 does something, investigate first. If investigation is infeasible, document the approximation explicitly as a known gap with an issue to replace it.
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
- Reference: `docs/sc2-physics-constants.md` — living reference for all simulation constants.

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

**Unit tests** (no Quarkus, fast):
- Instantiate classes directly via `new` — no CDI
- Tests: `SimulatedGameTest`, `ReplaySimulatedGameTest`, `IEM10JsonSimulatedGameTest`, `IEM10CommandExtractorTest`, `IEM10CommandExtractorSelectionDeltaTest`, `SelectionStateTest`, `ReplaySimulatedGameUnitTypeTest`, `ReplayEngineTest`, `BasicEconomicsTaskTest`, `DroolsStrategyTaskStaticTest`, `IntentQueueTest`, `MockPipelineTest`, `ScenarioLibraryTest`, `GameStateTranslatorTest`, `GameStateTest`, `DroolsTacticsTaskTest`, `DroolsScoutingTaskTest`, `BlinkMechanicsTest`, `GameStateInvariantTest`, `EmulatedGameTest`, `IntentExecutionListenerTest`, `ResearchIntentTest`, `TerranEmulatedGameTest`, `ZergEmulatedGameTest`, `TechTreeTest`, `EnemyBehaviorTest`, `PhysicsStateTest`, `PlayerStateTest`, `FixedBuildOrderStrategyTest`, `ReactiveStrategyTest`, `TerrainGridTest`, `AStarPathfinderTest`, `NavMeshLocateTest`, `NavMeshRampCostTest`, `NavMeshClearanceTest`, `ClearancePathfindingMovementTest`, `PathfindingMovementTest`, `SC2BotAgentTerrainTest`, `ObservationTranslatorTest`, `ObservationTranslatorIntegrationTest`, `ObservationTranslatorWorkerSnapshotTest`, `QuarkusSC2TransportTest`, `AbilityDiscoveryTest`, `AbilityMappingTest`, `ReplayCommandExtractorTest`, `TerranReplayCommandExtractorTest`, `ReplayValidationTest`, `ReplayValidationHarnessTest`, `ReplaySimulatedGameMovementTest`, `SC2DataTest`, `SC2TrainTimeCalibrationTest`, `SC2BuildTimeCalibrationTest`, `GameEventStreamTest`, `UnitOrderTrackerTest`, `DispositionAwareRoutingStrategyTest`, `EarlyPressureStrategyTaskTest`, `EarlyPressureStrategyTaskMigrationTest`, `EconomicExpansionStrategyTaskTest`, `RealSC2EngineTest`, `MultiGameControllerTest`, `MapCaseContextTest`, `PluginDispatchBrokerTest`, `EmulatedSC2ServerTest`, `GameStateRoundTripTest`, `EventAccumulatorTest`, `EventStreamBusTest`, `SummarisationRunnerTest`, `GamePhaseSummariserTest`, `GameArcSummariserTest`, `SummarisationPipelineTest`, `DroolsStrategyL2L3Test`, `AdvisoryWorkerFactoryTest`, `QuarkMindAdvisorRegistrarTest`, `AdvisoryTriggerBuilderTest`, `AdvisoryCompletionObserverTest`, `AdvisoryInvocationCounterTest`, `AdvisoryLatencyRecorderTest`, `DeferredAdvisoryEvaluatorTest`, `AdvisoryMilestoneOutcomeRecorderTest`, `AdvisoryMilestoneSessionTest`, `AdvisoryChannelBrokerTest`, `AdvisoryChannelBackendTest`, `QuarkMindTrustRoutingPolicyProviderTest`, `QuarkMindCaseHubTest`, `GameTickExecutorMigrationTest`, `TickOrchestratorWorkerTest`, `MilestoneSessionTest`, `FrameThresholdTriggerTest`, `GamePhaseTriggerTest`, `DominanceScoreTest`, `MultiFactorDominanceAssessorTest`, `MilestoneOutcomeRecorderTest`, `WorkbenchEventTest`, `WorkbenchEnricherTest`, `WorkbenchSerializationTest`, `EngagementOutcomeTest`, `MomentDetectionBattleTest`, `ReplayEnemyPositionUpdateTest`, `ReplayDataSmokeTest`, `CascadingPatternClassifierTest`, `EconomyTrackerTest`, `WorkerSimulationTest`, `WalkDistanceInstrumentationTest`, `WorkerSnapshotEmTest`, `DivergenceReportTest`
- Tests: (continued) `PatternConfidenceTest`, `DominanceWeightsTest`, `AnchorInterpolatorTest`, `TemporalDominanceWeightStrategyTest`, `SituationalDominanceWeightStrategyTest`, `DroolsDominanceWeightStrategyTest`, `UnitTypeTest`, `StrategyArchetypeTest`, `GamePhaseTest`, `ArchetypeCategoryTest`, `StrategyTaxonomyTest`, `StrategyTransitionTest`, `TimeBasedPhaseResolverTest`, `StateBasedPhaseResolverTest`, `PhaseResolverProducerTest`, `SC2GameCbrCaseTest`, `SC2CbrRetentionObserverTest`, `SC2AdvisoryCbrRetentionObserverTest`, `SC2ImplementationRoutingStrategyTest`, `SC2StrategyRouterTaskTest`, `ScoutingConvergenceEvaluatorTest`, `FeatureAlignmentTest`, `FeatureIndexMapsTest`, `OnnxClassificationCalibrationTest`
- Tests: (continued) `CoachingAdviceTest`, `CoachingDispositionTermTest`, `CoachingTriggerBuilderTest`, `CoachingSessionSelectorTest`, `CoachingWorkerFactoryTest`, `CoachingChannelBrokerTest`, `CoachingComplianceEvaluatorTest`, `CoachingStyleTest`, `CoachingAcknowledgmentHandlerTest`, `InlineCommentaryDispatcherTest`, `FewShotRetrieverTest`, `Point2dCentroidTest`, `UnitTypeWorkerTest`, `ExpansionLocationTest`, `TerrainGridRampTest`, `LocationResolverTest`, `CountDeltaTest`, `ArmyCentroidMovementTest`, `ExpansionPlacementTest`, `UnitsNearLocationTest`, `LlmPatternClassifierWorkerFactoryTest`, `ComplianceVerdictTest`, `ComplianceWorkerDispatcherTest`, `LlmComplianceWorkerFactoryTest`, `CbrLearningCurveEndpointTest`
- Detector tests: `DetectorOrchestratorTest`, `DetectorRegistryTest`, `SC2NetworkBuilderTest`, `DetectorCatalogTest`, `BinaryDetectorRunnerTest`, `PhaseWindowDecayTest`, `StrategyTransitionCptTest`, `UnifiedHypothesisTrackerFusionTest`, `ResponseExplanationTest`, `LearnedTopologyLoaderTest`
- Tests: (continued) `UpgradeTypeTest`, `AbilityDiscoveryCalibrationTest`, `StrippedReplayParseTest`, `StrippedReplayFeatureExtractorTest`, `StrippedReplayMorphTest`, `StrippedReplayEconomyTest`, `SelectionUnitLinkTrackerTest`, `LarvaTrainDiscoveryTest`, `TerranTrainDiscoveryTest`, `ProtossTrainDiscoveryTest`, `TrackerIntentExtractorIntentTest`, `TrackerIntentExtractorBuildingTagTest`
- Liquipedia calibration tests: `LiquipediaGasRateCalibrationTest`
- Playbook tests: `SC2PlaybookCalibrationTest`, `SC2DeliveryHandlerTest`, `ProtossRaceModelChronoTest`, `TerranRaceModelMuleTest`, `EmulatedGameChronoTest`, `ZergParallelTrainingTest`, `CalibrationBaselineTest`, `WorkerCadenceBaselineTest`, `DualRunCalibrationTest`, `ArmyPositionDualRunTest`
- Chat protocol tests: `ChatIntentTest`, `ChatPerceptionTest`
- Chat agent tests: `DiscordIdentityDetectorTest`, `DiscordEventSourceTest`, `DiscordGatewayMessageHistoryTest`, `ChatWorldBridgeTest`, `ChatAgencyLoopTest`, `ChatAgentEndToEndTest`, `ChatMemoryFacadeTest`, `ChatCharacterManagerTest`
- quarkmind-core chat tests: `AttentionClassifierTest`, `ChatDeltaReportTest`, `ChatObservationRendererTest`, `IdleReflectionTriggerTest`, `PersonalityEvolutionPipelineTest`
- QuarkVille unit tests: `VilleIntentTest`, `VillePerceptionTest`, `WorldStateTest`, `GameTickTest`, `PerceptionBuilderTest`, `VilleAgencyLoopTest`, `VilleWorldBridgeTest`
- Classifier Python tests: `test_upgrade_mapping_sync`, `test_feature_vector_dimensions`, `test_labelling_hybrid`, `test_era_stratification`, `test_reconstituted_ingest`, `test_reconstitution_validation`, `test_binary_catalog`, `test_train_binary`, `test_cross_version_validation`
- Package-private static methods on CDI beans are tested from the same package without CDI — make them `static` (not `private`) to enable this.

**Integration tests** (`@QuarkusTest`, full CDI context):
- Use `@Inject` to get beans; scheduler is disabled — call `orchestrator.gameTick()` directly
- Tests: `QaEndpointsTest`, `FullMockPipelineIT`, `DroolsStrategyTaskTest`, `EconomicsFlowTest`, `DroolsTacticsRuleUnitTest`, `DroolsTacticsTaskIT`, `DroolsScoutingRulesTest`, `DroolsScoutingTaskIT`, `LedgerAuditIT`, `TrustWeightedStrategyIT`, `StrategyOutcomeRecordIT`, `AdaptivePluginSelectionIT`, `MomentDetectionTaskTest`, `MomentBrokerIT`, `SummarisationPipelineIT`, `AdvisoryIntegrationIT`, `LlmComplianceIT`
- Tests: (continued) `PatternClassificationRuleUnitTest`, `PatternClassificationCalibrationTest`, `DominanceWeightRuleUnitTest`, `SC2CbrRetentionIT`, `SC2CbrRoutingIT`, `WorkbenchSocketIT`, `LlmPatternFallbackIT`, `CbrLearningCurveIT`, `PipelineSmokeIT`
- L6 @QuarkusTest note: `DroolsStrategyTaskTest`, `LedgerAuditIT`, `AdaptivePluginSelectionIT` inject `@CaseType("starcraft-game") DroolsStrategyTask` directly (not the `StrategyTask` interface) — three competing `StrategyTask` implementations make the interface injection ambiguous. Always use the concrete type when a specific strategy impl is the subject under test.
- QuarkVille integration tests: `VilleServerIT`, `EndToEndIT` — WebSocket connect/perception/intent/thought tests; use `@TestHTTPResource` for port resolution
- Flow integration tests emit to a SmallRye channel and assert after `Thread.sleep(300)` — the flow processes asynchronously

**Playwright render tests** (`@QuarkusTest` + `@Tag("browser")`, excluded from default surefire run — need Chromium installed):
- `VisualizerRenderTest` — asserts sprite counts
- `WorkbenchRenderTest` — asserts workbench shell rendering, tab switching, pattern page population, selection ring correlation, positions, HUD text, on-screen projection, and pixel colour via `window.__test` API
- **For tests that click specific sprites:** get the unit/building tag from `simulatedGame.snapshot()` *before* calling `engine.observe()`, then wait with `unitHasTag(tag)` / `buildingHasTag(tag)`.
- Install Chromium once: `mvn exec:java -pl quarkmind-sc2 -e -D exec.mainClass=com.microsoft.playwright.CLI -D exec.args="install chromium"`
- Run mock-mode visual tests: `mvn test -pl quarkmind-sc2 -Pplaywright`
- Excluded from default surefire run via `excludedGroups=benchmark,browser,report,diagnostic`

**Replay visual pixel tests** (`ReplayVisualizerIT`, `@Tag("browser")`):
- Run with: `mvn test -pl quarkmind-sc2 -Pplaywright-replay`
- **Run after any change to `visualizer.js`, `GameState`, or the domain model**

**Playbook calibration tests** (plain JUnit, economy validation):
- `SC2PlaybookCalibrationTest` — runs economy-only and mechanic-specific playbooks (19 total, all races) against EmulatedGame; asserts unit/building/upgrade counts at tick checkpoints
- `SC2DeliveryHandlerTest` — unit tests for all 7 playbook actions (train/build/research/morph/ability/calldown/assert)
- `ProtossRaceModelChronoTest`, `TerranRaceModelMuleTest`, `EmulatedGameChronoTest`, `ZergParallelTrainingTest` — race-specific ability and physics tests
- Run with: `mvn test -pl quarkmind-sc2 -Dtest=SC2PlaybookCalibrationTest`

**Dual-run calibration tests** (plain JUnit, tick-by-tick comparison with early exit):
- `CalibrationBaselineTest` — CalibrationSnapshot, CalibrationBaseline, CalibrationResult records with JSON serialisation round-trip
- `DualRunCalibrationTest` — loads recorded SC2 baseline JSON, runs same playbook against EmulatedGame, compares per-tick unit/building/upgrade counts with early exit on first divergence; includes self-baseline tests for all playbooks
- `PlaybookSC2RecorderTest` — `@Tag("sc2")`, excluded from default suite; drives real SC2 with a calibration playbook via `PlaybookSC2Adapter`, writes baseline JSON to `src/test/resources/calibration/`
- `ArmyPositionDualRunTest` — runs army a-move playbooks in EmulatedGame, compares per-tick unit positions against recorded SC2 baselines; 8 unit types (Stalker, Zealot, Immortal, Marine, Marauder, Zergling, Roach, Ultralisk) with P95 ≤ 5.5 tile gate
- Run offline calibration: `mvn test -pl quarkmind-sc2 -Dtest=DualRunCalibrationTest`
- Record SC2 baseline (requires SC2): `mvn test -pl quarkmind-sc2 -Dtest=PlaybookSC2RecorderTest -Dquarkus.profile=sc2`

**WebSocket integration tests** (`@QuarkusTest`, run in normal suite):
- `GameStateWebSocketTest` — connects via `java.net.http.WebSocket`, calls `engine.observe()` directly

**Replay divergence report** (`@Tag("report")`, excluded from default surefire run):
- `SC2DataAttributeCalibrationTest` — validates SC2Data.unitAttributes() against patch 5.0.16 ground truth (starcraft2.ai) for all 69 unit types; prints delta report with corrected entries on mismatch
- `CrossSourceConsistencyTest` — cross-validates SC2 data across independent sources: observation extractor LIGHT/ARMORED sets vs SC2Data, supply costs JSON vs SC2Data, CPT variable names vs detector catalog
- `ReplayValidationReportTest` — runs `ReplayValidationHarness` against the default AI Arena binary replay; prints full economic divergence report to stdout
- `IEM10MultiGameValidationTest` — runs `ReplayValidationHarness` across all 30 IEM10 JSON games; prints per-matchup aggregate divergence stats (PvT/PvZ/PvP)
- `StrippedReplayValidationTest` — compares Java StrippedReplayFeatureExtractor output against 118 Docker-restored oracle replays; prints per-type UnitBorn/UnitInit/Upgrade divergence
- `DivergenceBaselineReportTest` — runs `ReplayValidationHarness` against oracle (118) + HSC XXVII (61) replays; prints per-matchup divergence at 1-min intervals (minerals, vespene, units, buildings)
- `OracleAccuracyBaselineTest` — consolidated per-category accuracy report: units, buildings, upgrades, economy (PlayerStats MAPE) against 118 oracle replays; writes docs/benchmarks/oracle-accuracy-baseline.md
- `TrackerVsStrippedComparisonTest` — compares TrackerEventFeatureExtractor (ground truth) vs StrippedReplayFeatureExtractor (CmdEvent-based) output across 118 oracle replays; prints per-type UnitBorn deltas
- `EmulatedGameAccuracyBaselineTest` — per-type EmulatedGame accuracy (units, buildings, upgrades, economy) against 118 oracle replays at 1/3/5/7 min checkpoints; writes docs/benchmarks/emulated-game-accuracy-baseline.md; also runs `tournamentAccuracyBaseline` against 2025-2026 tournament datasets (20 replays per dataset, recursive walk); writes docs/benchmarks/tournament-accuracy-baseline.md
- `DivergenceRegressionTest` — tracker-driven (100% input coverage) regression test; asserts per-matchup unit and building deltas at 5-min checkpoint stay within baseline + 10% margin (oracle dataset); per-category accuracy thresholds for all 4 categories (units ≥70%, buildings ≥95%, upgrades ≥0%, economy MAPE ≤150%); cross-patch regression against tournament datasets (AI Arena, IEM, ASUS ROG) with per-dataset baselines
- `ReconstitutionExportTest` — runs ReplayFeatureExtractor (auto-detects tracker events for ground truth, falls back to CmdEvent reconstruction) across all replay datasets; writes reconstituted JSON with metadata to quarkmind-classifier/data/reconstituted/
- `DroolsCoarseLabelExportTest` — classifies reconstituted replays via heuristic archetype rules at 3min/5min; writes .label.json sidecars
- `UpgradeMappingGeneratorTest` — verifies quarkmind-classifier/src/upgrade_mapping.py matches Java UpgradeType enum (generated at build time by UpgradeMappingGenerator)
- `TrackerExtractorConsistencyTest` — verifies TrackerEventFeatureExtractor output is tautologically identical to raw Scelight tracker events across 118 oracle replays; asserts zero mismatches
- `ReconstitutionDeltaReportTest` — compares old reconstituted JSON (StrippedReplayFeatureExtractor) against fresh TrackerEventFeatureExtractor output for 118 oracle replays; reports per-category training data delta
- `RestorationFidelityTest` — compares Docker-restored replay tracker events against original full replays (AI Arena); guarded: only runs when `aiarena_protoss_restored/` exists
- `CrossPatchExtractionTest` — validates TrackerEventFeatureExtractor across tournament replays from different baseBuild versions (4.1→5.0); asserts ≥2 distinct patch versions
- `RestorationCoverageAuditTest` — scans all replay datasets (152K+ replays), reports per-dataset tracker vs stripped fallback coverage; writes docs/benchmarks/restoration-coverage.md
- `TrackerDrivenAccuracyBaselineTest` — tracker-event-driven EmulatedGame accuracy (units, buildings, upgrades, economy) against 118 oracle replays at 1/3/5/7 min checkpoints; asserts >99.7% unit accuracy at 5-min; writes docs/benchmarks/tracker-driven-accuracy-baseline.md
- `StandaloneEmulatedGameBaselineTest` — standalone EmulatedGame accuracy with ALL economy GT syncs disabled (buildings still injected); measures per-field economy error at 1/3/5/7 min checkpoints; writes docs/benchmarks/standalone-emulated-game-baseline.md
- `ContextResponsePriorExportTest` — processes reconstituted replays at 3-min and 5-min checkpoints; extracts game state context (economy/army/tech); learns context-dependent response CPTs with hierarchical smoothing (α=10.0); writes response-cpts-context-vs_*.json
- `StrategyTransitionExportTest` — processes reconstituted replays at 5 checkpoints (1,3,5,7,10 min); learns P(strategy_t|strategy_{t-1}) transition CPTs per matchup with hierarchical smoothing (α=10.0); taxonomy transitions boosted by 50 pseudo-observations; discovery threshold 5%; writes transition-cpts-vs_*.json
- `StructureLearningExportTest` — extracts per-phase per-matchup tabular data from reconstituted replays (observation variables) and CPT observation files (detector variables, collapsed to 2-state HIGH/LOW); runs PC algorithm and hill-climbing BIC structure learning on the combined variable set against hand-specified star baseline; compares using BIC model selection; exports winning topology as NetworkSpec JSON with drools_evidence augmentation and TopologyProvenance metadata to classifier/learned-topology-{phase}-vs-{race}.json
- `ReplayDivergenceScannerTest` — scans all oracle replays for Terran players, reports per-replay per-unit-type deltas at 1/3/5/7min checkpoints; identifies worst divergences for each unit type
- Run with: `mvn test -pl quarkmind-sc2 -Preport`

**Diagnostic tests** (`@Tag("diagnostic")`, excluded from default surefire run):
- `ReplayDivergenceTracerTest` — finds worst-divergence replay for a configurable unit type, re-runs with IntentExecutionListener to produce per-tick causal timeline of intent outcomes; configure TRACE_UNIT_TYPE to target different units
- `RejectionReasonDiagnosticTest` — per-unit-type rejection reason breakdown across all oracle replays; counts wrong_building_type, building_not_found, production_blocked, insufficient_resources, queue_full, defer_overflow per unit type
- `IEM10AbilityDiscoveryTest` — prints abilLink→unit correlation table across all 30 IEM10 games using narrow-window modal matching; documents how IEM10 2016 constants in `IEM10CommandExtractor` were derived
- `WarpInDiagnosticTest` — counts oracle UnitInit gateway events vs abilLink=214 CmdEvents and CmdUpdateTargetPointEvents across 118 oracle replays; validates warp-in coverage pipeline
- `AbilityMappingCoverageDiagnosticTest` — per-unit oracle vs java coverage across 118 oracle replays; used to identify abilCmdIndex mapping gaps
- `UnmappedAbilCmdIndexDiagnosticTest` — scans 500 ladder replays for abilLink+abilCmdIndex combinations not in AbilityMapping; discovered Thor, Ghost, VoidRay, Tempest, Sentry, DarkTemplar, Disruptor, Viper mappings
- `ZergSelectionDiagnosticTest` — counts Zerg Larva/Queen CmdEvents, Hatchery BuildCommands, and Probe production diagnostics across 118 oracle replays; validates selection-based multiplication
- `TrackerCorruptionDiagnosticTest` — traces SelectionDelta events showing tracker state accumulation from `removeMask=None` + addSubgroups pattern
- `ExpansionTransferDiagnosticTest` — expansion transfer mechanism analysis: isolation test (transfer delay=9 ticks at 31.1u), full playbook comparison EM vs SC2 baseline
- `AbilityDiscoveryCalibrationTest.discoverMorphAbilLinks` — discovers morph abilLinks via UnitTypeChangeEvent correlation; found Baneling=73, Ravager=309, BroodLord=194, Lurker=522, Overseer=221
- `AbilityDiscoveryCalibrationTest.discoverBuildingMorphAbilLinks` — tight-window building morph abilLink discovery (low confidence — bot replays don't emit building morph CmdEvents)
- `AbilityDiscoveryCalibrationTest.discoverMorphSourceUnitLinks` — discovers unitLink values for morph source units from UnitBorn tracker events
- `BarracksUnitLinkDiscoveryTest`, `UnitLinkDiscoveryTest` — discovers unitLink values for production buildings from SelectionDelta subgroups
- `MarineMultiplicationDiagnosticTest` — traces per-replay Marine over-counting from selection-based multiplication; validates multiplication cap
- `MuleAbilLinkDiscoveryTest` — discovers MULE calldown abilLink by correlating CmdEvents with oracle UnitBorn("MULE") events; feeds ABIL_MULE_CALLDOWN constant in AbilityMapping
- `AbilLinkGapDiscoveryTest` — correlates oracle UnitInit/UnitBorn events with CmdEvents to discover abilLinks for Baneling morph, CreepTumor spread, SupplyDepot/Pylon/MissileTurret builds; confirmed all building abilLinks correct, Baneling morph abilLink 73 wrong for V4_9_3
- `CmdEventGapDiagnosticTest` — counts CmdEvents vs oracle UnitBorn events across 118 replays; confirmed Blizzard API replays contain only ~43% of production CmdEvents; compares full (AI Arena) vs restored replay detection rates
- `QueenExtractionDiagnosticTest` — counts Queen TrainIntents vs oracle Queen counts across 118 replays; confirmed 37% CmdEvent capture × 44% intent acceptance = 17% effective Queen production rate
- `AutoSpawnCalibrationTest` — calibrates Larva spawn interval, Interceptor build time, and Inject Larva abilLink from oracle replays; feeds SC2Data.LARVA_SPAWN_INTERVAL and INTERCEPTOR_BUILD_TIME constants
- `AbilityDiscoveryCalibrationTest.dumpAllCmdEventsNearMissedUpgrades` — per-replay CmdEvent dump (including null-abilLink) within 5000 loops of each missed upgrade; discovered abilLinks 191 (HydraliskDen), 608 (DarkShrine), 69 (FleetBeacon) that standard correlation missed due to noise
- `TrackerTrainDiagnosticTest` — per-unit-type tracker-driven train intent rejection breakdown across 118 oracle replays; identifies building resolution failures and queue rejections
- `TrainDiagnosticTest` — train intent funnel diagnostic: counts intents created, accepted, rejected per unit type with rejection reasons
- `BuildingExpansionDiagnosticTest` — per-replay CC/Hatchery/Nexus building count comparison (GT vs EM) at all checkpoints; traces CC-related intents for worst-deficit replay
- `HellionDeficitDiagnosticTest` — per-replay Hellion deficit analysis: compares tracker-driven EmulatedGame Hellion count vs oracle at 5-min checkpoint
- `HellionTickTraceDiagnosticTest` — per-tick Hellion production trace: shows exact loop each Hellion intent enters queue, starts training, and completes
- `ReactorStateAtIntentTest` — traces Reactor detection state at each Factory/Starport train intent; validates per-building Reactor tag assignment
- `ReactorTagTraceDiagnosticTest` — per-replay Reactor UnitInit→building correlation trace; validates findNearestProductionBuilding matching
- `TickTimingDiagnosticTest` — per-tick timing diagnostic: shows intent arrival, queue entry, and completion loops for Factory/Starport units
- `ChronoBoostAbilLinkDiscoveryTest` — discovers Chrono Boost abilLink from game events across 65 Protoss oracle replays; found abilLink=716 (444 occurrences)
- `VespeneSpendingDiagnosticTest` — per-replay vespene spending breakdown (army + technology); correlates GT InProgress/Current/Lost with EM spending; identifies structural floor from PlayerStatsEvent update cadence
- `GasIncomeDiagnosticTest` — per-replay, per-race gas income variance; compares GT vespeneCollectionRate and vespeneCurrent against simulation; tracks gas slot count, gas worker count, cumulative gas income
- `GasBuildingExtractionDiagnosticTest` — four methods: `compareTrackerEventsVsExtractedIntents` (validates TrackerIntentExtractor gas building extraction completeness), `traceGasBuildingsThroughEmulatedGame` (traces gas buildings through EmulatedGame pipeline comparing GT/EM counts at 1/3/5/7-min checkpoints), `measureGeyserDistancesPerBase` (measures inter-geyser distances per base across oracle replays), `surveyGeyserAnglesAcrossMaps` (surveys geyser angular separation from TH across 51 maps — walk path separation analysis for cross-geyser collision feasibility)
- `EconomyDivergenceDiagnosticTest` — per-replay mineralsCurrent and vespeneCurrent divergence at 5/7-min checkpoints; top-20 worst replays with mineral/gas rates, workers, supply; per-race MAPE breakdown; error direction (over vs under)
- `MiningEfficiencyCalibrationTest` — sweeps per-race mineral mining efficiency factors (0.85–1.00) against 118 oracle replays; uses linear approximation from cumulative mineral income to find MAPE-minimising factor at 5/7-min checkpoints; calibrated values: Protoss=0.92, Zerg=0.95, Terran=1.0
- `OverheadAbsorptionSweepTest` — 3D sweep of deposit × mining × gas duration constants against oracle replays; measures mineral/vespene balance and rate MAPE at 5/7-min checkpoints; ranks top-10 triples and compares with current defaults (0, 12, 22)
- `RateAlgorithmAnalysisTest` — reverse-engineers SC2's rate computation algorithm from oracle replay PlayerStatsEvents; computes income from delta(totalMined), tests simple window vs EMA (11 alpha values) fit against reported mineralsCollectionRate/vespeneCollectionRate; includes per-interval trace for first 3 replays
- `GasWorkerCycleDiagnosticTest` — instruments gas workers through full harvest cycles measuring actual loop counts per phase (walk-to-geyser, wait-at-entry, inside-geyser, walk-to-TH, deposit); runs 3w single-geyser and 6w dual-geyser configurations; includes per-tick state trace
- `MineralPatchGeometryDiagnosticTest` — per-replay mineral patch center-to-center and edge-to-edge distances vs EM seeded constants (6.7/7.5); runs standalone baseline with replay vs seeded positions; reports per-checkpoint mineral rate MAPE delta; writes docs/benchmarks/mineral-patch-geometry.md
- `WorkerStartupTimingDiagnosticTest` — per-worker first mineral delivery timing: controlled 12w calibration (stagger vs no-stagger paths) compared against SC2 baseline; standalone oracle first-10-tick EM vs GT mineral balance; uses WorkerPhaseListener to track delivery loops
- `NavMeshVsAStarEconomyTest` — compares NavMesh funnel paths vs tile A* paths for worker economy routes on TorchesAIE; measures economy impact of NavMesh pathfinder on mineral income (12w, 16w baselines); documents walk distance deltas and NavMesh triangle failures
- `AStarPathSnapDiagnosticTest` — proves zero obstacle tiles at radius 0.3 for integer-x patch positions on TorchesAIE; measures tile-center walk distance discrepancy between 64×64 flat and 160×208 real grids
- Run with: `mvn test -pl quarkmind-sc2 -Pdiagnostic`

**Never use `@QuarkusTest` for tests that can be plain JUnit** — boot cost is significant.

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

## Blog Resources

### SC2 Image Index
`docs/sc2-image-index.md` is a living index of SC2 image URLs and assets. **Check it before searching the web for any SC2 image.** Contains Liquipedia URLs for all Protoss units and buildings, race icons, wallpaper collection links, and already-downloaded assets in `docs/blog/assets/`.

### Replay Index
`replays/replay-index.md` is a living index of SC2 replay datasets. Multiple datasets available: IEM10, AI Arena, IEM PyeongChang, ASUS ROG, DreamHack Dallas, Esports World Cup, FEL Cracow.

### SC2 Replay Data Sources
| Source | URL | What it has | Access |
|---|---|---|---|
| **Spawning Tool** | `https://lotv.spawningtool.com/replays/` | 3,400+ pages of replays with matchup/map/date filters; tournament replay packs on Google Drive | Browse free, API needs auth, replay packs free |
| **Spawning Tool Replay Packs** | `https://lotv.spawningtool.com/replaypacks/` | Curated tournament packs (HSC, DreamHack, IEM, etc.) 2015–2026 | Free download via Google Drive |
| **Liquipedia SC2** | `https://liquipedia.net/starcraft2/Main_Page` | Tournament brackets, player pages, VOD links, replay pack links | Free |
| **SC2EGSet (Zenodo)** | `https://zenodo.org/records/14963484` | 17,930 pre-processed tournament replays (JSON) | Free (CC BY 4.0) |
| **AI Arena** | `https://aiarena.net` | Bot vs bot ladder replays | Account required |
| **Blizzard API** | Developer portal | Bulk ladder replay metadata + download | API key required (available) |
| **sc2replaystats** | `https://sc2replaystats.com` | Ladder replays, player stats | Account + 10 1v1 ladder replays to unlock |
| **drop.sc** | `https://drop.sc` | Individual replay hosting | Free, low volume |

**Check Spawning Tool replay packs first** before searching for SC2 replay data — they curate every major tournament pack.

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
