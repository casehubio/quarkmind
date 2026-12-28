package io.quarkmind.sc2.real;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import com.github.ocraft.s2client.protocol.data.Abilities;
import com.github.ocraft.s2client.protocol.observation.Observation;
import com.github.ocraft.s2client.protocol.response.ResponseGameInfo;
import com.github.ocraft.s2client.protocol.unit.Alliance;
import com.github.ocraft.s2client.protocol.unit.Tag;
import io.quarkmind.domain.Building;
import io.quarkmind.domain.BuildingType;
import io.quarkmind.domain.GameState;
import io.quarkmind.domain.Race;
import io.quarkmind.domain.UnitType;
import io.quarkmind.sc2.GameResult;
import io.quarkmind.sc2.playbook.CalibrationBaseline;
import io.quarkmind.sc2.playbook.CalibrationSnapshot;
import io.quarkmind.sc2.playbook.SC2PlaybookRunner;
import org.jboss.logging.Logger;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class PlaybookSC2Adapter implements SC2FrameCallback {

    private static final Logger log = Logger.getLogger(PlaybookSC2Adapter.class);
    private static final ObjectMapper YAML = new ObjectMapper(new YAMLFactory());
    private static final java.util.Map<String, BuildingType> MORPH_BUILDING_NAMES = java.util.Map.of(
            "OrbitalCommand", BuildingType.ORBITAL_COMMAND,
            "PlanetaryFortress", BuildingType.PLANETARY_FORTRESS,
            "Lair", BuildingType.LAIR,
            "Hive", BuildingType.HIVE,
            "GreaterSpire", BuildingType.GREATER_SPIRE
    );

    private final QuarkusSC2Transport transport;
    private final List<SC2PlaybookRunner.PlaybookStep> steps;
    private final boolean[] fired;
    private final int durationTicks;
    private final Race race;
    private final String playbookName;

    private final List<CalibrationSnapshot> snapshots = new ArrayList<>();
    private final java.util.Set<String> assignedGasBuildings = new java.util.HashSet<>();
    private final java.util.Set<String> sentToGas = new java.util.HashSet<>();
    private final java.util.Set<Long> usedLarvaThisTick = new java.util.HashSet<>();
    private final List<io.quarkmind.sc2.playbook.WorkerCadenceSnapshot> workerCadenceSnapshots = new ArrayList<>();
    private final List<io.quarkmind.sc2.playbook.GasWalkSnapshot> gasWalkSnapshots = new ArrayList<>();
    private final List<io.quarkmind.sc2.playbook.ArmyPositionSnapshot> armyPositionSnapshots = new ArrayList<>();
    private final java.util.Set<String> trackedGasWorkerTags = new java.util.HashSet<>();
    private boolean recordGasWalkPerLoop;
    private boolean recordArmyPositions;

    private int gameLoop = 0;
    private int tick = -1;
    private int buildIndex = 0;
    private int gasIndex = 0;
    private int pendingMorphStepIndex = -1;
    private BuildingType pendingMorphTargetType;
    private List<CalibrationBaseline.PatchPosition> capturedMineralPatches;
    private List<CalibrationBaseline.GeyserPosition> capturedGeyserPositions;
    private float[] capturedBasePosition;
    private io.quarkmind.domain.TerrainGrid capturedTerrain;
    private String capturedMapName;
    private final java.util.Map<String, float[]> capturedBuildingPositions = new java.util.LinkedHashMap<>();
    private final java.util.Set<String> seenBuildingTags = new java.util.HashSet<>();
    private static final java.util.Set<com.github.ocraft.s2client.protocol.data.Units> TOWN_HALLS = java.util.Set.of(
            com.github.ocraft.s2client.protocol.data.Units.PROTOSS_NEXUS,
            com.github.ocraft.s2client.protocol.data.Units.TERRAN_COMMAND_CENTER,
            com.github.ocraft.s2client.protocol.data.Units.TERRAN_ORBITAL_COMMAND,
            com.github.ocraft.s2client.protocol.data.Units.TERRAN_PLANETARY_FORTRESS,
            com.github.ocraft.s2client.protocol.data.Units.ZERG_HATCHERY,
            com.github.ocraft.s2client.protocol.data.Units.ZERG_LAIR,
            com.github.ocraft.s2client.protocol.data.Units.ZERG_HIVE
                                                                                                                    );


    public PlaybookSC2Adapter(QuarkusSC2Transport transport, String playbookResource) {
        this.transport = transport;
        String yaml = SC2PlaybookRunner.loadResource(playbookResource);
        JsonNode root;
        try { root = YAML.readTree(yaml); }
        catch (Exception e) { throw new RuntimeException("Failed to parse playbook", e); }

        this.steps = SC2PlaybookRunner.parseSteps(root);
        this.fired = new boolean[steps.size()];
        this.race = SC2PlaybookRunner.resolveRace(root);
        this.durationTicks = SC2PlaybookRunner.resolveDuration(root, steps);
        this.playbookName = playbookResource
            .replaceAll(".*/", "")
            .replace(".yaml", "")
            .replace(".yml", "");
    }

    @Override
    public void onGameStart(ResponseGameInfo info) {
        info.getStartRaw().ifPresent(startRaw -> {
            var pg = startRaw.getPathingGrid();
            capturedTerrain = io.quarkmind.domain.TerrainGrid.fromPathingGrid(
                    pg.getData(), pg.getSize().getX(), pg.getSize().getY());
            capturedMapName = info.getMapName();
            log.infof("[Recorder] Terrain captured — %dx%d pathing grid, map=%s",
                      pg.getSize().getX(), pg.getSize().getY(), capturedMapName);
        });
        log.infof("[Recorder] Game started — recording %d ticks for %s", durationTicks, playbookName);
    }

    @Override
    public void onStep(Observation obs) throws InterruptedException {
            int emTick = gameLoop / io.quarkmind.domain.SC2Data.LOOPS_PER_TICK;
            if (emTick >= durationTicks) {
                transport.quit();
                return;
            }

            if (recordGasWalkPerLoop) {
                recordGasWorkersThisLoop(obs);
            }

            boolean newTick = emTick > tick;
            if (newTick) {
                tick = emTick;
                GameState state = ObservationTranslator.translate(obs, null);
                CalibrationSnapshot snap = CalibrationSnapshot.from(tick, state);
                int[] perBase = extractWorkersPerBase(obs);
                snapshots.add(perBase != null ? snap.withWorkersPerBase(perBase) : snap);
                workerCadenceSnapshots.add(ObservationTranslator.extractWorkerCadence(
                        tick, obs.getRaw().orElseThrow().getUnits()));

                if (recordArmyPositions) {
                    List<io.quarkmind.sc2.playbook.ArmyPositionSnapshot.ArmyUnitSnapshot> armyUnits = new ArrayList<>();
                    for (io.quarkmind.domain.Unit u : state.myUnits()) {
                        if (io.quarkmind.domain.SC2Data.isWorker(u.type())) continue;
                        armyUnits.add(new io.quarkmind.sc2.playbook.ArmyPositionSnapshot.ArmyUnitSnapshot(
                            u.tag(), u.type(), u.position().x(), u.position().y()));
                    }
                    if (!armyUnits.isEmpty()) {
                        armyPositionSnapshots.add(new io.quarkmind.sc2.playbook.ArmyPositionSnapshot(tick, armyUnits));
                    }
                }

                if (capturedMineralPatches == null && state.mineralPatches() != null) {
                    capturedMineralPatches = state.mineralPatches().stream()
                        .map(r -> new CalibrationBaseline.PatchPosition(
                            r.position().x(), r.position().y(), r.remaining(), r.rich()))
                        .toList();
                }
                if (capturedGeyserPositions == null && state.geysers() != null) {
                    capturedGeyserPositions = state.geysers().stream()
                        .map(r -> new CalibrationBaseline.GeyserPosition(
                            r.position().x(), r.position().y(), r.remaining()))
                        .toList();
                }
                if (capturedBasePosition == null) {
                    state.myBuildings().stream()
                        .filter(b -> b.isComplete())
                        .findFirst()
                        .ifPresent(b -> capturedBasePosition = new float[]{b.position().x(), b.position().y()});
                }
                for (var b : state.myBuildings()) {
                    if (!seenBuildingTags.contains(b.tag())) {
                        seenBuildingTags.add(b.tag());
                        capturedBuildingPositions.put(
                            b.type().name() + "-" + tick,
                            new float[]{b.position().x(), b.position().y()});
                    }
                }

                killEnemyUnits(obs);
                usedLarvaThisTick.clear();

                int                   supplyUsed = (int) state.supplyUsed();
                List<ResolvedCommand> commands   = new ArrayList<>();

                if (pendingMorphStepIndex >= 0) {
                    if (findBuildingTag(state, pendingMorphTargetType) != null) {
                        fired[pendingMorphStepIndex] = true;
                        log.infof("[Recorder] tick %d: morph to %s confirmed", tick, pendingMorphTargetType);
                        pendingMorphStepIndex = -1;
                        pendingMorphTargetType = null;
                    }
                }

                for (int i = 0; i < steps.size(); i++) {
                    SC2PlaybookRunner.PlaybookStep step = steps.get(i);
                    boolean canFire = step.shouldFire(tick, supplyUsed)
                                      && (!fired[i] || step.loop());
                    if (!canFire) continue;

                    if ("morph".equals(step.action())) {
                        if (pendingMorphStepIndex >= 0) continue;
                        translateMorphDebug(step, state);
                        String morphTarget = (String) step.params().get("morph");
                        String sourceStr = (String) step.params().get("source");
                        pendingMorphStepIndex = i;
                        pendingMorphTargetType = resolveBuildingType(morphTarget != null ? morphTarget : sourceStr);
                        log.infof("[Recorder] tick %d (loop %d): morph %s via debug API supply=%d/%d",
                                  tick, gameLoop, pendingMorphTargetType, supplyUsed, (int) state.supply());
                        continue;
                    }

                    if ("kill".equals(step.action())) {
                        int count = Integer.parseInt((String) step.params().get("kill"));
                        UnitType workerType = workerForRace(race);
                        List<io.quarkmind.domain.Unit> workers = state.myUnits().stream()
                            .filter(u -> u.type() == workerType)
                            .limit(count)
                            .toList();
                        if (!workers.isEmpty()) {
                            var debugReq = SC2APIProtocol.Debug.DebugKillUnit.newBuilder();
                            workers.forEach(w -> debugReq.addTag(Long.parseLong(w.tag())));
                            try {
                                transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                                    .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                        .setKillUnit(debugReq.build()).build())
                                    .build());
                            } catch (InterruptedException e) {
                                Thread.currentThread().interrupt();
                            }
                            fired[i] = true;
                            log.infof("[Recorder] tick %d: killed %d workers via debug API", tick, workers.size());
                        }
                        continue;
                    }

                    if ("spawn".equals(step.action())) {
                        translateSpawnDebug(step);
                        fired[i] = true;
                        log.infof("[Recorder] tick %d: spawn %s via debug API", tick, step.params().get("spawn"));
                        continue;
                    }

                    if ("move".equals(step.action())) {
                        translateMoveCommand(step, state, commands);
                        fired[i] = true;
                        log.infof("[Recorder] tick %d: move %s to target", tick, step.params().get("move"));
                        continue;
                    }

                    ResolvedCommand cmd = translateStep(step, state);
                    if (cmd != null) {
                        commands.add(cmd);
                    }
                    if (cmd != null || "build".equals(step.action())) {
                        fired[i] = true;
                        log.infof("[Recorder] tick %d (loop %d): %s supply=%d/%d",
                                  tick, gameLoop, step.action(), supplyUsed, (int) state.supply());
                    }
                }

                assignWorkersToGas(state, commands);

                if (!commands.isEmpty()) {
                    transport.sendActions(commands);
                }
            }
        gameLoop++;
    }

    @Override
    public void onGameEnd(GameResult result) {
        log.infof("[Recorder] Game ended — %d snapshots captured, result=%s", snapshots.size(), result);
    }

    public CalibrationBaseline buildBaseline(String sc2Build) {
        return new CalibrationBaseline(
            playbookName, race.name(), sc2Build,
            Instant.now().toString(), snapshots.size(),
            List.copyOf(snapshots),
            capturedMineralPatches,
            capturedGeyserPositions,
            capturedBasePosition
        );
    }

    public List<CalibrationSnapshot> snapshots() {
        return List.copyOf(snapshots);
    }

    public List<io.quarkmind.sc2.playbook.WorkerCadenceSnapshot> workerCadenceSnapshots() {
        return List.copyOf(workerCadenceSnapshots);
    }

    public io.quarkmind.domain.TerrainGrid capturedTerrain() {return capturedTerrain;}

    public String capturedMapName()                          {return capturedMapName;}

    public java.util.Map<String, float[]> capturedBuildingPositions() {return java.util.Collections.unmodifiableMap(capturedBuildingPositions);}


    public io.quarkmind.sc2.playbook.WorkerCadenceBaseline buildWorkerCadenceBaseline(String sc2Build) {
        return new io.quarkmind.sc2.playbook.WorkerCadenceBaseline(
                playbookName, race.name(), sc2Build,
                java.time.Instant.now().toString(),
                workerCadenceSnapshots.size(),
                List.copyOf(workerCadenceSnapshots)
        );
    }

    public void setRecordGasWalkPerLoop(boolean enabled) {
        this.recordGasWalkPerLoop = enabled;
    }

    public List<io.quarkmind.sc2.playbook.GasWalkSnapshot> gasWalkSnapshots() {
        return List.copyOf(gasWalkSnapshots);
    }

    public void setRecordArmyPositions(boolean enabled) {
        this.recordArmyPositions = enabled;
    }

    public List<io.quarkmind.sc2.playbook.ArmyPositionSnapshot> armyPositionSnapshots() {
        return List.copyOf(armyPositionSnapshots);
    }

    public io.quarkmind.sc2.playbook.ArmyMovementBaseline buildArmyMovementBaseline(String sc2Build,
            float[] spawnPos, float[] moveTarget) {
        return io.quarkmind.sc2.playbook.ArmyMovementBaseline.create(
            playbookName, race.name(), sc2Build, spawnPos, moveTarget,
            List.copyOf(armyPositionSnapshots));
    }

    public io.quarkmind.sc2.playbook.GasWalkBaseline buildGasWalkBaseline(String sc2Build) {
        return new io.quarkmind.sc2.playbook.GasWalkBaseline(
                playbookName, race.name(), sc2Build,
                java.time.Instant.now().toString(),
                gasWalkSnapshots.size(),
                List.copyOf(gasWalkSnapshots),
                capturedGeyserPositions,
                capturedBasePosition
        );
    }

    private void recordGasWorkersThisLoop(Observation obs) {
        var allUnits = obs.getRaw().orElseThrow().getUnits();
        io.quarkmind.sc2.playbook.WorkerCadenceSnapshot allWorkers =
                ObservationTranslator.extractWorkerCadence(gameLoop, allUnits);

        List<io.quarkmind.sc2.playbook.WorkerSnapshot> gasWorkers = new ArrayList<>();
        for (io.quarkmind.sc2.playbook.WorkerSnapshot ws : allWorkers.workers()) {
            if (ws.action() == io.quarkmind.domain.WorkerAction.GATHERING_GAS
                || ws.action() == io.quarkmind.domain.WorkerAction.RETURNING_GAS) {
                trackedGasWorkerTags.add(ws.tag());
            }
            if (trackedGasWorkerTags.contains(ws.tag())) {
                gasWorkers.add(ws);
            }
        }
        if (!gasWorkers.isEmpty()) {
            gasWalkSnapshots.add(new io.quarkmind.sc2.playbook.GasWalkSnapshot(gameLoop, gasWorkers));
        }
    }


    private int[] extractWorkersPerBase(Observation obs) {
        var rawUnits = obs.getRaw().orElseThrow().getUnits();
        var townHalls = rawUnits.stream()
                                .filter(u -> u.getAlliance() == com.github.ocraft.s2client.protocol.unit.Alliance.SELF)
                                .filter(u -> {
                                    var t = u.getType();
                                    return t instanceof com.github.ocraft.s2client.protocol.data.Units e && TOWN_HALLS.contains(e);
                                })
                                .filter(u -> u.getBuildProgress() >= 1.0f)
                                .sorted(java.util.Comparator.comparingLong(u -> u.getTag().getValue()))
                                .toList();
        if (townHalls.isEmpty()) {return null;}
        int[] result = new int[townHalls.size()];
        for (int i = 0; i < townHalls.size(); i++) {
            result[i] = townHalls.get(i).getAssignedHarvesters().orElse(0);
        }
        return result;
    }


    @SuppressWarnings("unchecked")
    private void translateSpawnDebug(SC2PlaybookRunner.PlaybookStep step) {
        UnitType type = UnitType.valueOf((String) step.params().get("spawn"));
        int count = step.params().containsKey("count") ? Integer.parseInt(String.valueOf(step.params().get("count"))) : 1;
        List<Number> pos = (List<Number>) step.params().get("position");
        float x = pos != null ? pos.get(0).floatValue() : 15f;
        float y = pos != null ? pos.get(1).floatValue() : 10f;

        int sc2TypeId = mapUnitToSC2TypeId(type);
        if (sc2TypeId < 0) {
            throw new IllegalArgumentException("Cannot map " + type + " to SC2 unit type ID for spawn — add to mapUnitToSC2TypeId()");
        }
        var createBuilder = SC2APIProtocol.Debug.DebugCreateUnit.newBuilder()
            .setUnitType(sc2TypeId)
            .setOwner(1)
            .setQuantity(count)
            .setPos(SC2APIProtocol.Common.Point2D.newBuilder().setX(x).setY(y).build());

        try {
            transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                    .setCreateUnit(createBuilder.build()).build())
                .build());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static int mapUnitToSC2TypeId(UnitType type) {
        return switch (type) {
            case ZEALOT -> 73;
            case STALKER -> 74;
            case ADEPT -> 311;
            case IMMORTAL -> 83;
            case COLOSSUS -> 4;
            case ARCHON -> 141;
            case MARINE -> 48;
            case MARAUDER -> 51;
            case ZERGLING -> 105;
            case ROACH -> 110;
            case HYDRALISK -> 107;
            case BANELING -> 9;
            case ULTRALISK -> 109;
            default -> -1;
        };
    }

    @SuppressWarnings("unchecked")
    private void translateMoveCommand(SC2PlaybookRunner.PlaybookStep step, GameState state,
                                       List<ResolvedCommand> commands) {
        UnitType type = UnitType.valueOf((String) step.params().get("move"));
        List<Number> target = (List<Number>) step.params().get("target");
        if (target == null || target.size() < 2) {
            log.warnf("[Recorder] move requires target: [x, y]");
            return;
        }
        float tx = target.get(0).floatValue();
        float ty = target.get(1).floatValue();
        var targetPoint = Optional.of(com.github.ocraft.s2client.protocol.spatial.Point2d.of(tx, ty));
        for (io.quarkmind.domain.Unit u : state.myUnits()) {
            if (u.type() == type) {
                commands.add(new ResolvedCommand(Tag.of(Long.parseLong(u.tag())), Abilities.ATTACK, targetPoint));
            }
        }
    }

    private ResolvedCommand translateStep(SC2PlaybookRunner.PlaybookStep step, GameState state) {
        return switch (step.action()) {
                case "train" -> translateTrain(step, state);
                case "build" -> translateBuild(step, state);
                case "morph" -> null;
                case "calldown" -> translateCalldown(step, state);
                case "assert" -> null;
                default -> {
                    log.warnf("[Recorder] Unsupported action for SC2 recording: %s", step.action());
                    yield null;
                }
        };
    }

    private ResolvedCommand translateTrain(SC2PlaybookRunner.PlaybookStep step, GameState state) {
        UnitType unitType = UnitType.valueOf((String) step.params().get("train"));
        Abilities ability = ActionTranslator.mapTrainAbility(unitType);
        if (ability == null) return null;

        int mineralCost = io.quarkmind.domain.SC2Data.mineralCost(unitType);
        if (state.minerals() < mineralCost) {
            return null;
        }
        int gasCost = io.quarkmind.domain.SC2Data.gasCost(unitType);
        if (gasCost > 0 && state.vespene() < gasCost) {
            return null;
        }
        double supplyCost = io.quarkmind.domain.SC2Data.supplyCost(unitType);
        if (supplyCost > 0 && state.supplyUsed() + supplyCost > state.supply()) {
            return null;
        }

        if (isZergLarvaUnit(unitType)) {
            Tag larvaTag = findAvailableLarva(state);
            if (larvaTag == null) {
                return null;
            }
            usedLarvaThisTick.add(larvaTag.getValue());
            return new ResolvedCommand(larvaTag, ability, Optional.empty());
        }

        BuildingType producerType = findProducerType(unitType);
        if (producerType == null) return null;

        Tag producerTag = findBuildingTag(state, producerType);
        if (producerTag == null) {
            log.debugf("[Recorder] No %s found for training %s", producerType, unitType);
            return null;
        }
        return new ResolvedCommand(producerTag, ability, Optional.empty());
    }

    private Tag findAvailableLarva(GameState state) {
        return state.myUnits().stream()
                .filter(u -> u.type() == UnitType.LARVA)
                .filter(u -> !usedLarvaThisTick.contains(Long.parseLong(u.tag())))
                .findFirst()
                .map(u -> Tag.of(Long.parseLong(u.tag())))
                .orElse(null);
    }

    private static boolean isZergLarvaUnit(UnitType type) {
        return switch (type) {
            case DRONE, OVERLORD, ZERGLING, ROACH, HYDRALISK, MUTALISK,
                 CORRUPTOR, INFESTOR, SWARM_HOST, VIPER, ULTRALISK -> true;
            default -> false;
        };
    }

    private ResolvedCommand translateBuild(SC2PlaybookRunner.PlaybookStep step, GameState state) {
            BuildingType bt = BuildingType.valueOf((String) step.params().get("build"));

            if (bt == BuildingType.ASSIMILATOR || bt == BuildingType.REFINERY || bt == BuildingType.EXTRACTOR) {
                return translateGasBuildingDebug(bt, state);
            }

            io.quarkmind.domain.Point2d basePos = findBasePosition(state);
            if (basePos == null) {
                log.infof("[Recorder] No base found for build placement");
                return null;
            }

            float offsetX = -8f - (buildIndex % 3) * 4f;
            float offsetY = 8f + (buildIndex / 3) * 4f;
            buildIndex++;

            int sc2UnitType = mapToSC2UnitTypeId(bt);
            if (sc2UnitType < 0) {
                log.infof("[Recorder] No SC2 unit type ID for %s", bt);
                return null;
            }

            try {
                SC2APIProtocol.Debug.DebugCreateUnit createUnit = SC2APIProtocol.Debug.DebugCreateUnit.newBuilder()
                                                                                                      .setUnitType(sc2UnitType)
                                                                                                      .setOwner(1)
                                                                                                      .setPos(SC2APIProtocol.Common.Point2D.newBuilder()
                                                                                                                                           .setX(basePos.x() + offsetX)
                                                                                                                                           .setY(basePos.y() + offsetY)
                                                                                                                                           .build())
                                                                                                      .setQuantity(1)
                                                                                                      .build();
                SC2APIProtocol.Sc2Api.RequestDebug debugReq = SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                                                                                                .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                                                                                                                           .setCreateUnit(createUnit)
                                                                                                                                           .build())
                                                                                                .build();
                transport.sendDebug(debugReq);
                log.infof("[Recorder] DEBUG CREATE %s at (%.1f, %.1f) — base=(%.1f, %.1f)",
                          bt, basePos.x() + offsetX, basePos.y() + offsetY, basePos.x(), basePos.y());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        return null;
    }

    private ResolvedCommand translateGasBuildingDebug(BuildingType bt, GameState state) {
        var geysers = state.geysers();
        if (geysers == null || gasIndex >= geysers.size()) {
            log.debugf("[Recorder] No geyser available at index %d", gasIndex);
            return null;
        }
        io.quarkmind.domain.Point2d basePos = findBasePosition(state);
        if (basePos == null) return null;
        var sortedGeysers = geysers.stream()
            .sorted(java.util.Comparator.comparingDouble(g ->
                Math.pow(g.position().x() - basePos.x(), 2) + Math.pow(g.position().y() - basePos.y(), 2)))
            .toList();
        if (gasIndex >= sortedGeysers.size()) return null;
        var geyser = sortedGeysers.get(gasIndex);
        gasIndex++;
        int sc2UnitType = mapToSC2UnitTypeId(bt);
        if (sc2UnitType < 0) {
            log.infof("[Recorder] No SC2 unit type ID for gas building %s", bt);
            return null;
        }
        try {
            SC2APIProtocol.Debug.DebugCreateUnit createUnit = SC2APIProtocol.Debug.DebugCreateUnit.newBuilder()
                .setUnitType(sc2UnitType)
                .setOwner(1)
                .setPos(SC2APIProtocol.Common.Point2D.newBuilder()
                    .setX(geyser.position().x())
                    .setY(geyser.position().y())
                    .build())
                .setQuantity(1)
                .build();
            SC2APIProtocol.Sc2Api.RequestDebug debugReq = SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                    .setCreateUnit(createUnit)
                    .build())
                .build();
            transport.sendDebug(debugReq);
            log.infof("[Recorder] DEBUG CREATE %s at geyser (%.1f, %.1f) — base=(%.1f, %.1f)",
                      bt, geyser.position().x(), geyser.position().y(), basePos.x(), basePos.y());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return null;
    }

    private ResolvedCommand translateGasBuilding(Tag workerTag, Abilities ability, GameState state) {
        var geysers = state.geysers();
        if (geysers == null || gasIndex >= geysers.size()) {
            log.debugf("[Recorder] No geyser available at index %d", gasIndex);
            return null;
        }

        io.quarkmind.domain.Point2d basePos = findBasePosition(state);
        if (basePos == null) {return null;}

        var sortedGeysers = geysers.stream()
                                   .sorted(java.util.Comparator.comparingDouble(g ->
                                                                                        Math.pow(g.position().x() - basePos.x(), 2) + Math.pow(g.position().y() - basePos.y(), 2)))
                                   .toList();

        if (gasIndex >= sortedGeysers.size()) {return null;}

        var geyser = sortedGeysers.get(gasIndex);
        gasIndex++;
        long geyserTag = Long.parseLong(geyser.tag());
        log.infof("[Recorder] Gas build: worker=%s ability=%s geyser=%s at (%.1f, %.1f)",
                  workerTag, ability, geyserTag, geyser.position().x(), geyser.position().y());
        return ResolvedCommand.targetUnit(workerTag, ability, geyserTag);
    }

    private void translateMorphDebug(SC2PlaybookRunner.PlaybookStep step, GameState state) {
        String sourceStr   = (String) step.params().get("source");
        String morphTarget = (String) step.params().get("morph");
        if (sourceStr == null) {
            log.warnf("[Recorder] morph step missing 'source' param");
            return;
        }
        BuildingType sourceType = resolveBuildingType(sourceStr);
        BuildingType targetType = resolveBuildingType(morphTarget != null ? morphTarget : sourceStr);

        Building sourceBuilding = state.myBuildings().stream()
            .filter(b -> b.type() == sourceType && b.isComplete())
            .findFirst().orElse(null);
        if (sourceBuilding == null) {
            log.debugf("[Recorder] No %s found for morph to %s", sourceType, targetType);
            return;
        }

        int sc2TargetType = mapToSC2UnitTypeId(targetType);
        if (sc2TargetType < 0) {
            log.warnf("[Recorder] No SC2 unit type ID for morph target %s", targetType);
            return;
        }

        try {
            long sourceTag = Long.parseLong(sourceBuilding.tag());
            SC2APIProtocol.Debug.DebugKillUnit kill = SC2APIProtocol.Debug.DebugKillUnit.newBuilder()
                .addTag(sourceTag).build();
            SC2APIProtocol.Debug.DebugCreateUnit create = SC2APIProtocol.Debug.DebugCreateUnit.newBuilder()
                .setUnitType(sc2TargetType)
                .setOwner(1)
                .setPos(SC2APIProtocol.Common.Point2D.newBuilder()
                    .setX(sourceBuilding.position().x())
                    .setY(sourceBuilding.position().y())
                    .build())
                .setQuantity(1)
                .build();
            SC2APIProtocol.Sc2Api.RequestDebug debugReq = SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder().setKillUnit(kill).build())
                .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder().setCreateUnit(create).build())
                .build();
            transport.sendDebug(debugReq);
            log.infof("[Recorder] DEBUG MORPH %s -> %s at (%.1f, %.1f)",
                      sourceType, targetType, sourceBuilding.position().x(), sourceBuilding.position().y());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private ResolvedCommand translateCalldown(SC2PlaybookRunner.PlaybookStep step, GameState state) {
        String calldownType = (String) step.params().get("calldown");
        if (!"MULE".equals(calldownType)) {
            log.warnf("[Recorder] Unsupported calldown type: %s", calldownType);
            return null;
        }
        Tag ocTag = findBuildingTag(state, BuildingType.ORBITAL_COMMAND);
        if (ocTag == null) {
            log.debugf("[Recorder] No Orbital Command found for MULE calldown");
            return null;
        }
        var minerals = state.mineralPatches();
        if (minerals == null || minerals.isEmpty()) {return null;}
        io.quarkmind.domain.Point2d basePos = findBasePosition(state);
        if (basePos == null) {return null;}
        var nearest = minerals.stream()
                              .min(java.util.Comparator.comparingDouble(m ->
                                                                                Math.pow(m.position().x() - basePos.x(), 2) + Math.pow(m.position().y() - basePos.y(), 2)))
                              .orElse(null);
        if (nearest == null) {return null;}
        com.github.ocraft.s2client.protocol.spatial.Point2d pos =
                com.github.ocraft.s2client.protocol.spatial.Point2d.of(
                        nearest.position().x(), nearest.position().y());
        return new ResolvedCommand(ocTag, Abilities.EFFECT_CALL_DOWN_MULE, Optional.of(pos));
    }

    private io.quarkmind.domain.Point2d findBasePosition(GameState state) {
        BuildingType baseType = switch (race) {
            case PROTOSS -> BuildingType.NEXUS;
            case TERRAN -> BuildingType.COMMAND_CENTER;
            case ZERG -> BuildingType.HATCHERY;
        };
        return state.myBuildings().stream()
                    .filter(b -> b.type() == baseType || b.type() == BuildingType.ORBITAL_COMMAND
                                 || b.type() == BuildingType.PLANETARY_FORTRESS
                                 || b.type() == BuildingType.LAIR || b.type() == BuildingType.HIVE)
                    .map(Building::position)
                    .findFirst()
                    .orElse(null);
    }


    private void assignWorkersToGas(GameState state, List<ResolvedCommand> commands) {
        Abilities harvestAbility = switch (race) {
            case PROTOSS -> Abilities.HARVEST_GATHER_PROBE;
            case TERRAN  -> Abilities.HARVEST_GATHER_SCV;
            case ZERG    -> Abilities.HARVEST_GATHER_DRONE;
        };
        UnitType workerType = workerForRace(race);
        for (Building b : state.myBuildings()) {
            if (!b.isComplete()) continue;
            if (!io.quarkmind.domain.SC2Data.isGasBuilding(b.type())) continue;
            if (assignedGasBuildings.contains(b.tag())) continue;
            assignedGasBuildings.add(b.tag());
            long gasTag = Long.parseLong(b.tag());
            List<String> workers = gasWorkers(state.myUnits(), workerType, sentToGas);
            for (String w : workers) {
                commands.add(ResolvedCommand.targetUnit(Tag.of(Long.parseLong(w)), harvestAbility, gasTag));
            }
            log.infof("[Recorder] tick %d: assigned workers %s to gas %s (tag=%s)",
                      tick, workers, b.type(), b.tag());
        }
    }

    /**
     * The three workers for one more gas building: the oldest ones not sent to gas yet, which are added to {@code sent}.
     * SC2 hands out its units in no fixed order, so the first three of the list may be the ones already on gas (#899).
     */
    static List<String> gasWorkers(List<io.quarkmind.domain.Unit> mine, UnitType workerType, java.util.Set<String> sent) {
        List<String> chosen = mine.stream()
            .filter(u -> u.type() == workerType && !sent.contains(u.tag()))
            .map(io.quarkmind.domain.Unit::tag)
            .sorted(java.util.Comparator.comparingLong(Long::parseLong))
            .limit(3)
            .toList();
        sent.addAll(chosen);
        return chosen;
    }

    private Tag findBuildingTag(GameState state, BuildingType type) {
        return state.myBuildings().stream()
            .filter(b -> matchesBuildingType(b.type(), type) && b.isComplete())
            .findFirst()
            .map(b -> Tag.of(Long.parseLong(b.tag())))
            .orElse(null);
    }

    private static boolean matchesBuildingType(BuildingType actual, BuildingType requested) {
        if (actual == requested) return true;
        if (requested == BuildingType.COMMAND_CENTER
            && (actual == BuildingType.ORBITAL_COMMAND || actual == BuildingType.PLANETARY_FORTRESS)) return true;
        if (requested == BuildingType.HATCHERY
            && (actual == BuildingType.LAIR || actual == BuildingType.HIVE)) return true;
        return false;
    }

    private Tag findUnitTag(GameState state, UnitType type) {
        return state.myUnits().stream()
            .filter(u -> u.type() == type)
            .findFirst()
            .map(u -> Tag.of(Long.parseLong(u.tag())))
            .orElse(null);
    }

    private static UnitType workerForRace(Race race) {
        return switch (race) {
            case PROTOSS -> UnitType.PROBE;
            case TERRAN -> UnitType.SCV;
            case ZERG -> UnitType.DRONE;
        };
    }

    private static BuildingType findProducerType(UnitType unitType) {
        return switch (unitType) {
            case PROBE -> BuildingType.NEXUS;
            case SCV -> BuildingType.COMMAND_CENTER;
            case ZEALOT, STALKER, ADEPT, SENTRY, DARK_TEMPLAR, HIGH_TEMPLAR ->
                BuildingType.GATEWAY;
            case MARINE, MARAUDER, REAPER, GHOST -> BuildingType.BARRACKS;
            case HELLION, HELLBAT, SIEGE_TANK, CYCLONE, THOR -> BuildingType.FACTORY;
            case MEDIVAC, VIKING, RAVEN, BANSHEE, BATTLECRUISER, LIBERATOR -> BuildingType.STARPORT;
            case DRONE -> BuildingType.HATCHERY;
            case QUEEN -> BuildingType.HATCHERY;
            case OVERLORD -> BuildingType.HATCHERY;
            case ZERGLING, ROACH, HYDRALISK, MUTALISK, CORRUPTOR, INFESTOR, SWARM_HOST, VIPER, ULTRALISK -> BuildingType.HATCHERY;
            default -> null;
        };
    }

    private static int mapToSC2UnitTypeId(BuildingType bt) {
        return switch (bt) {
            case PYLON -> 60;
            case NEXUS -> 59;
            case GATEWAY -> 62;
            case CYBERNETICS_CORE -> 72;
            case FORGE -> 63;
            case ASSIMILATOR -> 61;
            case SUPPLY_DEPOT -> 19;
            case COMMAND_CENTER -> 18;
            case BARRACKS -> 21;
            case ENGINEERING_BAY -> 22;
            case REFINERY -> 20;
            case ORBITAL_COMMAND -> 132;
            case PLANETARY_FORTRESS -> 130;
            case HATCHERY -> 86;
            case SPAWNING_POOL -> 89;
            case EXTRACTOR -> 88;
            default -> -1;
        };
    }

    private static BuildingType resolveBuildingType(String name) {
        BuildingType mapped = MORPH_BUILDING_NAMES.get(name);
        return mapped != null ? mapped : BuildingType.valueOf(name);
    }

    private void killEnemyUnits(Observation obs) {
        obs.getRaw().ifPresent(raw -> {
            List<Long> enemyTags = raw.getUnits().stream()
                    .filter(u -> u.getAlliance() == Alliance.ENEMY)
                    .map(u -> u.getTag().getValue())
                    .toList();
            if (enemyTags.isEmpty()) return;
            try {
                SC2APIProtocol.Debug.DebugKillUnit.Builder kill = SC2APIProtocol.Debug.DebugKillUnit.newBuilder();
                enemyTags.forEach(kill::addTag);
                transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                        .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder().setKillUnit(kill.build()).build())
                        .build());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
    }

}
