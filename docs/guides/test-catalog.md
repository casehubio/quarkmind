# Test Catalog

The main tests by category (not exhaustive: about 480 test files exist) and how to run them.

---

## Testing Patterns

**Unit tests** (no Quarkus, fast):
- Instantiate classes directly via `new` — no CDI
- Tests: `SimulatedGameTest`, `ReplaySimulatedGameTest`, `IEM10JsonSimulatedGameTest`, `IEM10CommandExtractorTest`, `IEM10CommandExtractorSelectionDeltaTest`, `SelectionStateTest`, `ReplaySimulatedGameUnitTypeTest`, `ReplayEngineTest`, `BasicEconomicsTaskTest`, `DroolsStrategyTaskStaticTest`, `IntentQueueTest`, `MockPipelineTest`, `ScenarioLibraryTest`, `GameStateTranslatorTest`, `GameStateTest`, `DroolsTacticsTaskTest`, `DroolsScoutingTaskTest`, `BlinkMechanicsTest`, `GameStateInvariantTest`, `EmulatedGameTest`, `IntentExecutionListenerTest`, `ResearchIntentTest`, `TerranEmulatedGameTest`, `ZergEmulatedGameTest`, `TechTreeTest`, `EnemyBehaviorTest`, `PhysicsStateTest`, `PlayerStateTest`, `FixedBuildOrderStrategyTest`, `ReactiveStrategyTest`, `TerrainGridTest`, `AStarPathfinderTest`, `NavMeshLocateTest`, `NavMeshRampCostTest`, `NavMeshClearanceTest`, `ClearancePathfindingMovementTest`, `PathfindingMovementTest`, `SC2BotAgentTerrainTest`, `ObservationTranslatorTest`, `ObservationTranslatorIntegrationTest`, `ObservationTranslatorWorkerSnapshotTest`, `QuarkusSC2TransportTest`, `AbilityDiscoveryTest`, `AbilityMappingTest`, `ReplayCommandExtractorTest`, `TerranReplayCommandExtractorTest`, `ReplayValidationTest`, `ReplayValidationHarnessTest`, `ReplaySimulatedGameMovementTest`, `SC2DataTest`, `SC2TrainTimeCalibrationTest`, `SC2BuildTimeCalibrationTest`, `GameEventStreamTest`, `UnitOrderTrackerTest`, `DispositionAwareRoutingStrategyTest`, `EarlyPressureStrategyTaskTest`, `EarlyPressureStrategyTaskMigrationTest`, `EconomicExpansionStrategyTaskTest`, `RealSC2EngineTest`, `MultiGameControllerTest`, `MapCaseContextTest`, `PluginDispatchBrokerTest`, `EmulatedSC2ServerTest`, `GameStateRoundTripTest`, `GamePhaseSummariserTest`, `GameArcSummariserTest`, `SummarisationPipelineTest`, `DroolsStrategyL2L3Test`, `AdvisoryWorkerFactoryTest`, `QuarkMindAgentRegistrarTest`, `AdvisoryTriggerBuilderTest`, `AdvisoryCompletionObserverTest`, `AdvisoryInvocationCounterTest`, `LlmWorkerLatencyRecorderTest`, `DeferredAdvisoryEvaluatorTest`, `AdvisoryMilestoneOutcomeRecorderTest`, `AdvisoryMilestoneSessionTest`, `AdvisoryChannelBrokerTest`, `AdvisoryChannelBackendTest`, `QuarkMindTrustRoutingPolicyProviderTest`, `QuarkMindCaseHubTest`, `GameTickExecutorMigrationTest`, `TickOrchestratorWorkerTest`, `MilestoneSessionTest`, `FrameThresholdTriggerTest`, `GamePhaseTriggerTest`, `DominanceScoreTest`, `MultiFactorDominanceAssessorTest`, `MilestoneOutcomeRecorderTest`, `WorkbenchEventTest`, `WorkbenchEnricherTest`, `WorkbenchSerializationTest`, `EngagementOutcomeTest`, `MomentDetectionBattleTest`, `ReplayEnemyPositionUpdateTest`, `ReplayDataSmokeTest`, `CascadingPatternClassifierTest`, `EconomyTrackerTest`, `WorkerSimulationTest`, `WalkDistanceInstrumentationTest`, `WorkerSnapshotEmTest`, `DivergenceReportTest`
- Tests: (continued) `PatternConfidenceTest`, `DominanceWeightsTest`, `AnchorInterpolatorTest`, `TemporalDominanceWeightStrategyTest`, `SituationalDominanceWeightStrategyTest`, `DroolsDominanceWeightStrategyTest`, `UnitTypeTest`, `StrategyArchetypeTest`, `GamePhaseTest`, `ArchetypeCategoryTest`, `StrategyTaxonomyTest`, `StrategyTransitionTest`, `TimeBasedPhaseResolverTest`, `StateBasedPhaseResolverTest`, `PhaseResolverProducerTest`, `SC2GameCbrCaseTest`, `SC2CbrRetentionObserverTest`, `SC2AdvisoryCbrRetentionObserverTest`, `SC2ImplementationRoutingStrategyTest`, `SC2StrategyRouterTaskTest`, `ScoutingConvergenceEvaluatorTest`, `FeatureAlignmentTest`, `FeatureIndexMapsTest`
- Tests: (continued) `CoachingAdviceTest`, `CoachingDispositionTermTest`, `CoachingTriggerBuilderTest`, `CoachingSessionSelectorTest`, `CoachingWorkerFactoryTest`, `CoachingChannelBrokerTest`, `CoachingComplianceEvaluatorTest`, `CoachingStyleTest`, `CoachingAcknowledgmentHandlerTest`, `InlineCommentaryDispatcherTest`, `FewShotRetrieverTest`, `Point2dCentroidTest`, `UnitTypeWorkerTest`, `ExpansionLocationTest`, `TerrainGridRampTest`, `LocationResolverTest`, `CountDeltaTest`, `ArmyCentroidMovementTest`, `ExpansionPlacementTest`, `UnitsNearLocationTest`, `LlmPatternClassifierWorkerFactoryTest`, `ComplianceVerdictTest`, `ComplianceWorkerDispatcherTest`, `LlmComplianceWorkerFactoryTest`, `CbrLearningCurveEndpointTest`
- Detector tests: `DetectorOrchestratorTest`, `DetectorRegistryTest`, `SC2NetworkBuilderTest`, `DetectorCatalogTest`, `BinaryDetectorRunnerTest`, `PhaseWindowDecayTest`, `StrategyTransitionCptTest`, `UnifiedHypothesisTrackerFusionTest`, `ResponseExplanationTest`, `LearnedTopologyLoaderTest`
- Tests: (continued) `UpgradeTypeTest`, `AbilityDiscoveryCalibrationTest`, `StrippedReplayParseTest`, `StrippedReplayFeatureExtractorTest`, `StrippedReplayMorphTest`, `StrippedReplayEconomyTest`, `SelectionUnitLinkTrackerTest`, `LarvaTrainDiscoveryTest`, `TerranTrainDiscoveryTest`, `ProtossTrainDiscoveryTest`, `TrackerIntentExtractorIntentTest`, `TrackerIntentExtractorBuildingTagTest`
- Liquipedia calibration tests: `LiquipediaGasRateCalibrationTest`
- Playbook tests: `SC2PlaybookCalibrationTest`, `SC2DeliveryHandlerTest`, `ProtossRaceModelChronoTest`, `TerranRaceModelMuleTest`, `EmulatedGameChronoTest`, `ZergParallelTrainingTest`, `CalibrationBaselineTest`, `WorkerCadenceBaselineTest`, `DualRunCalibrationTest`, `ArmyPositionDualRunTest`
- Worker economy, physics and NavMesh tests: `SC2PhysicsVerificationTest` (31 tests: 9 constant proofs, cycle=105 assertion, walk loop counts, per-step delta match, dock position, overshoot, deposit distance, departure speed; the definitive SC2 physics match suite), `DockRetargetTest`, `RedistributionTest`, `PhysicsEngineTest`, `PhysicsUnitTest`, `PhysicsConfigLoaderTest`, `PhysicsConfigConsistencyTest`, `PhysicsMovementCalibrationTest`, `ResourceObstacleTest`, `BuildingObstacleTest`, `ObstaclePathTest`, `ArmyPathAroundBuildingTest`, `NavMeshBuilderTest`, `NavMeshPathfinderTest`, `ContourTracerTest`, `DouglasPeuckerTest`, `CollisionGridTest`, `MuleCargoVerificationTest`, `EmulatedGameGasIncomeTest`, `EmulatedGameAMoveTest`, `MapTerrainCacheTest`, `SC2PlaybookRunnerTest`, `SC2DeliveryHandlerVespeneAssertTest`
- Chat protocol tests: `ChatIntentTest`, `ChatPerceptionTest`
- Chat agent tests: `DiscordIdentityDetectorTest`, `DiscordEventSourceTest`, `DiscordGatewayMessageHistoryTest`, `ChatWorldBridgeTest`, `ChatAgencyLoopTest`, `ChatAgentEndToEndTest`, `ChatMemoryFacadeTest`, `ChatCharacterManagerTest`
- quarkmind-core chat tests: `AttentionClassifierTest`, `ChatDeltaReportTest`, `ChatObservationRendererTest`, `IdleReflectionTriggerTest`, `PersonalityEvolutionPipelineTest`
- QuarkVille unit tests: `VilleIntentTest`, `VillePerceptionTest`, `WorldStateTest`, `GameTickTest`, `PerceptionBuilderTest`, `VilleAgencyLoopTest`, `VilleWorldBridgeTest`
- Classifier Python tests: `test_upgrade_mapping_sync`, `test_feature_vector_dimensions`, `test_labelling_hybrid`, `test_era_stratification`, `test_reconstituted_ingest`, `test_reconstitution_validation`, `test_binary_catalog`, `test_train_binary`, `test_cross_version_validation`
- Package-private static methods on CDI beans are tested from the same package without CDI — make them `static` (not `private`) to enable this.

**Integration tests** (`@QuarkusTest`, full CDI context):
- `*IT` classes are skipped by default, also by `mvn verify` (`skipITs=true` in the root `pom.xml`). Run them with `mvn verify -pl quarkmind-sc2 -DskipITs=false`
- Use `@Inject` to get beans; scheduler is disabled — call `orchestrator.gameTick()` directly
- Tests: `QaEndpointsTest`, `FullMockPipelineIT`, `DroolsStrategyTaskTest`, `EconomicsFlowTest`, `DroolsTacticsRuleUnitTest`, `DroolsTacticsTaskIT`, `DroolsScoutingRulesTest`, `DroolsScoutingTaskIT`, `LedgerAuditIT`, `TrustWeightedStrategyIT`, `StrategyOutcomeRecordIT`, `AdaptivePluginSelectionIT`, `MomentDetectionTaskTest`, `MomentBrokerIT`, `SummarisationPipelineIT`, `AdvisoryIntegrationIT`, `LlmComplianceIT`
- Tests: (continued) `PatternClassificationRuleUnitTest`, `DominanceWeightRuleUnitTest`, `SC2CbrRetentionIT`, `SC2CbrRoutingIT`, `WorkbenchSocketIT`, `LlmPatternFallbackIT`, `CbrLearningCurveIT`, `PipelineSmokeIT`
- L6 @QuarkusTest note: `DroolsStrategyTaskTest`, `LedgerAuditIT`, `AdaptivePluginSelectionIT` inject `@CaseType("starcraft-game") DroolsStrategyTask` directly (not the `StrategyTask` interface) — three competing `StrategyTask` implementations make the interface injection ambiguous. Always use the concrete type when a specific strategy impl is the subject under test.
- QuarkVille integration tests: `VilleServerIT`, `EndToEndIT` — WebSocket connect/perception/intent/thought tests; use `@TestHTTPResource` for port resolution
- Flow integration tests emit to a SmallRye channel and assert after `Thread.sleep(300)` — the flow processes asynchronously

**Playwright render tests** (`@QuarkusTest` + `@Tag("browser")`, excluded from default surefire run — need Chromium installed):
- `VisualizerRenderTest` — asserts sprite counts
- `WorkbenchRenderTest` — asserts workbench shell rendering, tab switching, pattern page population, selection ring correlation, positions, HUD text, on-screen projection, and pixel colour via `window.__test` API
- **For tests that click specific sprites:** get the unit/building tag from `simulatedGame.snapshot()` *before* calling `engine.observe()`, then wait with `unitHasTag(tag)` / `buildingHasTag(tag)`.
- Install Chromium once: `mvn exec:java -pl quarkmind-sc2 -e -D exec.mainClass=com.microsoft.playwright.CLI -D exec.args="install chromium"`
- Run mock-mode visual tests: `mvn test -pl quarkmind-sc2 -Pplaywright`
- Excluded from default surefire run via `excludedGroups=benchmark,browser,report,diagnostic,sc2`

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
- `DualRunCalibrationTest` — loads recorded SC2 baseline JSON, runs same playbook against EmulatedGame, compares per-tick unit/building/upgrade counts with early exit on first divergence; 22 self-baseline tests, 20 `dualRun*` tests (they print the divergence; only the two gas ones assert, ≤25%) and 4 `pinned*` tests; 8 methods are tagged `diagnostic`, among them `totalsAtTheLastTick`, which prints the minerals and gas tables of the physics doc with the engine off and on
- `LineClearanceTest` — the positions of SC2 workers nearest to the limit at which a line passes a corner too close
- `RecordedWalkReplayTest` — every recorded SC2 walk with a known destination, loop by loop, against the emulator's own step. New recordings are picked up by themselves; every loop that differs, by 1 fp or more, is listed in `profiler/walk-differences.txt`
- `ArrivalDecisionTest` — every recorded arrival at a taken dock against the emulator's own decision; the ones that differ are listed in `profiler/arrival-differences.txt`
- `SettledRulesTest` — fails when a rule in the table "Settled rules and the tests that hold them" (`docs/sc2-physics-constants.md` §0) has no test in the default suite or no recording, when one of those tests allows a tolerance, or when a new limit appears in any emulator or playbook test (`limits-left.txt`)
- `break-rules.py` (in `profiler/`, not part of the build) — changes each rule on purpose and reports the ones no test notices. Run it after adding, changing or removing a rule, and change its list too: `python3 quarkmind-sc2/src/test/resources/profiler/break-rules.py`
- `GameStartTest`, `LoneWalkTest`, `BrakeDecisionTest`, `LiveWorkerCycleTest`, `RecordedLegReplayTest` — level 1 of the ladder (`docs/sc2-worker-ladder.md`): the emulator's walk against SC2 loop by loop, no tolerance. They run `WorkerSimulation` alone, except `GameStartTest#theWholeGameWalksAsTheWorkerCodeAlone`. `OneWorkerEverySetUpTest` runs one worker with terrain, with the physics engine and in the whole game with both, to all 8 patches. Open gaps are pinned at their exact number: raise it when it improves, never lower it. Which workers to send when recording more: "Which workers to send, and when" in the same section
- `WalkingMeshTest` — the corner points on the edges of SC2's walking mesh, each one a point that recorded workers steer for, and how they are computed
- `ClearancePushProfilerTest` (`@Tag("sc2")`) — many short rounds in one launch: probes created at rest at chosen places, a few loops recorded, removed (#898). Options: `-Dpush.file=<one round per line: dx:dy:patch,...>`, `-Dpush.name=...`, `-Dpush.loops=14`. Keep the probes of a round more than 0.7 tiles apart, or SC2 moves them
- `ClearancePushTest` — SC2's push out to 1024 fp from a footprint against 5230 recorded ends (`profiler/corner-pushes.txt`), at all four corners (#898)
- `profiler/clearance-pushes.py` (script) — every recorded step on which SC2 pushed a worker out to 1024 fp from a patch corner, with the step's end without the push (#898)
- `profiler/walking-mesh.py` (script, needs numpy) — SC2's walking mesh rebuilt from the footprints: `--edges` lists its edges, without options it says which mesh points explain each walk in `walk-differences.txt`. It still computes the points in the older way, up to 3 fp beside `WalkingMesh`
- `profiler/path-finder.py` (script, a few seconds, plain Python) — the one path finder for walking round corners against every recorded walk, outside the game code (#916). `--ablate` switches off or changes each of its parts, `near=1000` and the like change one
- `PlaybookSC2RecorderTest` — `@Tag("sc2")`, excluded from default suite; drives real SC2 with a calibration playbook via `PlaybookSC2Adapter`, writes baseline JSON to `src/test/resources/calibration/`
- `ArmyPositionDualRunTest` — runs army a-move playbooks in EmulatedGame, compares per-tick unit positions against recorded SC2 baselines; 8 unit types (Stalker, Zealot, Immortal, Marine, Marauder, Zergling, Roach, Ultralisk) with P95 ≤ 5.5 tile gate
- Run offline calibration: `mvn test -pl quarkmind-sc2 -Dtest=DualRunCalibrationTest`
- Record one SC2 baseline (requires SC2): `mvn test -Psc2 -pl quarkmind-sc2 -Dtest=PlaybookSC2RecorderTest#recordCalMineralBaseline12w`. Always name one method: running the whole class overwrites every baseline

**Real-SC2 recorder tests** (`@Tag("sc2")`, package `io.quarkmind.sc2.real`, excluded from default surefire run — need the sideloaded Base96883 engine, see `docs/sc2-physics-constants.md` §0 Recording SC2 Baselines):
- `HarvestGatherOrderTraceProfilerTest` — N debug-created probes, each sent to one patch by its own command; records per-loop position, facing, carry and order target (#840). Options: `-Dtrace.workers=2 -Dtrace.patch=0 -Dtrace.loops=500 -Dtrace.spawnDx=0 -Dtrace.spawnDy=0 -Dtrace.name=...`; or `-Dtrace.spawns=dx:dy:patch,...`, one probe per entry at its own start and to its own patch
- `GroupHarvestGatherOrderTraceProfilerTest` — same, but one command carries all N probes (#840). Options: `-Dtrace.workers=5 -Dtrace.patch=0 -Dtrace.loops=500`
- `SustainedMiningOrderTraceProfilerTest` — playbook-driven production, then a measurement window with order targets (#840). Options: `-Dtrace.playbook=playbooks/cal-mineral-saturated-16w.yaml -Dtrace.workers=16 -Dtrace.stabTicks=150 -Dtrace.measureTicks=50`. Also `-Dtrace.others=true` (log every other unit), `-Dtrace.opponent=ZERG`, `-Dtrace.showMap=true` (leave the opponent alive and in sight), `-Dtrace.create=300:PROTOSS_PYLON:60:60`
- `HarvestInterruptProfilerTest` — one probe pulled off mid-harvest, then sent to regather or return (#840). Options: `-Dtrace.interruptAfter=25` (-1 = never), `-Dtrace.then=regather|return`, `-Dtrace.loops=300`
- `DockArrivalTimingProfilerTest` — a probe arrives at an occupied dock with a chosen number of loops left on the occupant's harvest (#840). Options: `-Dtrace.mode=unq|chain|chain2`, `-Dtrace.rems=21,...,29`, `-Dtrace.trials=18` (use 1 for clean runs), `-Dtrace.patch=0` (timing is exact only for patches 0 and 3); more in the class javadoc
- `DockPickSweepProfilerTest` — which patch a leaving probe picks from given dock points, many arrivals per game (#840). Requires `-Dpick.file=<lines of "patchIndex x y">`; options `-Dpick.name=sweep -Dpick.offset=10 -Dpick.skipbase=top|bottom`; more in the class javadoc. Keep one launch under about 20,000 loops
- `PathingDistanceProfilerTest` — SC2's own path distance (RequestQueryPathing) from given points to every patch (#840). Requires `-Dpath.file=<lines of "x y">`; option `-Dpath.name=pathdist`
- `WorkerPhysicsProfilerTest` — per-loop positions and cargo for 4–36 workers, debug-created workers, contention, obstacles and patch geometry (#763). Mostly no order targets: do not infer a worker's patch from it
- `GasCycleProfilerTest` — gas worker cycle and phase breakdown; prints to stdout, writes no file (#665)
- `MorphInvestigationTest` — result of the Command Center to Orbital morph when idle, busy or after a cancel
- `MiningAnimationMeasurementTest` — mining animation duration and volume-based transfer (#583). `measureMiningAnimationDuration` is not tagged `sc2`, so a plain `mvn test` starts SC2 on a machine that has it (#864)
- Run with: `mvn test -q -o -Psc2 -pl quarkmind-sc2 -Dtest=<class>#<method> -Dstarcraft.sc2.executable-path=$HOME/.quarkmind/sc2-96883/Versions/Base96883/SC2.app/Contents/MacOS/SC2`
- The order-trace, dock, pathing and `WorkerPhysicsProfilerTest` recorders read `starcraft.sc2.executable-path` and write to `src/test/resources/profiler/`. The others use the engine named in SC2's `ExecuteInfo.txt`
- The start base varies between launches: check `thPosition` and compare recordings from the same base only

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
- `TrackerDrivenAccuracyBaselineTest` — tracker-event-driven EmulatedGame accuracy (units, buildings, upgrades, economy) against 118 oracle replays at 1/3/5/7 min checkpoints; asserts >99.0% unit accuracy at 5-min (red, measured 2026-12-25: 97.8%, and 37 of 236 runs stop in the NavMesh triangulation); writes docs/benchmarks/tracker-driven-accuracy-baseline.md
- `StandaloneEmulatedGameBaselineTest` — standalone EmulatedGame accuracy with ALL economy GT syncs disabled (buildings still injected); measures per-field economy error at 1/3/5/7 min checkpoints; writes docs/benchmarks/standalone-emulated-game-baseline.md
- `ContextResponsePriorExportTest` — processes reconstituted replays at 3-min and 5-min checkpoints; extracts game state context (economy/army/tech); learns context-dependent response CPTs with hierarchical smoothing (α=10.0); writes response-cpts-context-vs_*.json
- `StrategyTransitionExportTest` — processes reconstituted replays at 5 checkpoints (1,3,5,7,10 min); learns P(strategy_t|strategy_{t-1}) transition CPTs per matchup with hierarchical smoothing (α=10.0); taxonomy transitions boosted by 50 pseudo-observations; discovery threshold 5%; writes transition-cpts-vs_*.json
- `StructureLearningExportTest` — extracts per-phase per-matchup tabular data from reconstituted replays (observation variables) and CPT observation files (detector variables, collapsed to 2-state HIGH/LOW); runs PC algorithm and hill-climbing BIC structure learning on the combined variable set against hand-specified star baseline; compares using BIC model selection; exports winning topology as NetworkSpec JSON with drools_evidence augmentation and TopologyProvenance metadata to classifier/learned-topology-{phase}-vs-{race}.json
- `ReplayDivergenceScannerTest` — scans all oracle replays for Terran players, reports per-replay per-unit-type deltas at 1/3/5/7min checkpoints; identifies worst divergences for each unit type
- `GasHarvestCalibrationTest`, `MiningDurationCalibrationTest` — gas and mineral harvest duration calibration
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
- `MiningEfficiencyCalibrationTest` — sweeps per-race mineral mining efficiency factors (0.85–1.00) against 118 oracle replays; uses linear approximation from cumulative mineral income to find MAPE-minimising factor at 5/7-min checkpoints; historical result: Protoss=0.92, Zerg=0.95, Terran=1.0; the EM now uses 1.0 for every race
- `OverheadAbsorptionSweepTest` — 3D sweep of deposit × mining × gas duration constants against oracle replays; measures mineral/vespene balance and rate MAPE at 5/7-min checkpoints; ranks top-10 triples and compares with a hard-coded (0, 12, 22), the defaults at #592; today's values are 0 / 22 / 31.7 (`docs/sc2-physics-constants.md` §19)
- `RateAlgorithmAnalysisTest` — reverse-engineers SC2's rate computation algorithm from oracle replay PlayerStatsEvents; computes income from delta(totalMined), tests simple window vs EMA (11 alpha values) fit against reported mineralsCollectionRate/vespeneCollectionRate; includes per-interval trace for first 3 replays
- `GasWorkerCycleDiagnosticTest` — instruments gas workers through full harvest cycles measuring actual loop counts per phase (walk-to-geyser, wait-at-entry, inside-geyser, walk-to-TH, deposit); runs 3w single-geyser and 6w dual-geyser configurations; includes per-tick state trace
- `MineralPatchGeometryDiagnosticTest` — per-replay mineral patch center-to-center and edge-to-edge distances vs EM seeded constants (7.0/7.5); runs standalone baseline with replay vs seeded positions; reports per-checkpoint mineral rate MAPE delta; writes docs/benchmarks/mineral-patch-geometry.md
- `WorkerStartupTimingDiagnosticTest` — per-worker first mineral delivery timing: controlled 12w calibration on two start paths (`reset` and `resetForHarness`; the printed names "stagger" and "no-stagger" are old, there is no stagger since #895) compared against SC2 baseline; standalone oracle first-10-tick EM vs GT mineral balance; uses WorkerPhaseListener to track delivery loops
- `NavMeshVsAStarEconomyTest` — compares NavMesh funnel paths vs tile A* paths for worker economy routes on TorchesAIE; measures economy impact of NavMesh pathfinder on mineral income (12w, 16w baselines); documents walk distance deltas and NavMesh triangle failures
- `AStarPathSnapDiagnosticTest` — proves zero obstacle tiles at radius 0.3 for integer-x patch positions on TorchesAIE; measures tile-center walk distance discrepancy between 64×64 flat and 160×208 real grids
- Worker economy diagnostics: `RerouteDiagnosticTest`, `TwoWorkerRerouteDiagnosticTest`, `PatchAssignmentDiagnosticTest`, `WorkerDistributionDiagnosticTest`, `CycleVarianceDiagnosticTest`, `CycleDecompositionTest`, `CycleOutlierDiagnosticTest`, `PatchCycleCorrelationTest`, `WorkerCadenceComparisonTest`, `WorkerPhaseInstrumentationTest`, `ContentionCalibrationDiagnosticTest`, `MiningCycleDiagnosticTest`, `MiningIncomeCalibrationTest`, `MuleIncomeCalibrationTest`, `ApproachDockingSweepTest`, `EdgeToEdgeCalibrationTest`, `ObstacleRadiusSweepTest`, `NavMeshDistanceTest`; also some methods of `WalkDistanceInstrumentationTest`, `WorkerSimulationTest` and `RedistributionTest`
- **An untagged test named in `-Dtest` under this profile is silently skipped and the build is green.** Run it separately, without the profile
- Run with: `mvn test -pl quarkmind-sc2 -Pdiagnostic`

**Never use `@QuarkusTest` for tests that can be plain JUnit** — boot cost is significant.

---

## Performance Benchmarking

14 benchmark classes run via `mvn test -pl quarkmind-sc2 -Pbenchmark`:
- `GameLoopBenchmarkTest` — per-phase tick timings across the full plugin chain (MockEngine, %test profile). Run before/after any change that could affect game loop latency; paste results into `docs/benchmarks/`.
- `EmulatedGameBenchmarkTest` — EmulatedGame full-tick throughput with realistic combat load (PROTOSS_4GATE, A* pathfinding active). Plain JUnit — measures physics tick rate, not harness dispatch. Package: `io.quarkmind.sc2.emulated`. Run via `mvn test -pl quarkmind-sc2 -Pbenchmark -Dtest=EmulatedGameBenchmarkTest`.
- `ScoutingCalibrationTest` — runs all replay datasets to 3-min mark and prints enemy unit count statistics per matchup.
- `PatternClassificationCalibrationTest` — `@QuarkusTest` that runs `PatternClassificationRuleUnit` against AI Arena + IEM10 replays, asserts >= 70% accuracy for rush and air-threat archetypes at 3-min mark.
- `ExpansionLocationCalibrationTest` — validates `CLUSTER_RADIUS=12.0` against 59 replays (30 IEM10 + 29 AI Arena); asserts each map produces 4-20 expansion locations.
- `MapControlCalibrationTest` — validates `EXPANSION_CONTROL_RADIUS=10.0` against IEM10 + AI Arena replays; measures base-building-to-expansion-centroid distances, asserts >= 90% match rate.
- Also: `CascadeLatencyBenchmarkTest`, `CascadeValidationCalibrationTest`, `HypothesisTrackerCalibrationTest`, `OnnxClassificationCalibrationTest`, `ResponseSelectionCalibrationTest`, `SpatialCalibrationTest`, `TemporalMatchingCalibrationTest`, and one method of `ReplayScenarioValidationTest`

**When to run `GameLoopBenchmarkTest`:**
- Adding or modifying a plugin
- Changing `AgentOrchestrator.gameTick()` or `caseEngine.createAndSolve()` timeout
- Adding new Drools rules or growing the fact base significantly
- Any change to `EmulatedGame.tick()` physics
- After a dependency upgrade (Drools, Quarkus Flow, CaseHub)
