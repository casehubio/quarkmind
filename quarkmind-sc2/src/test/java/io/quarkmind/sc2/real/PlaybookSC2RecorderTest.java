package io.quarkmind.sc2.real;

import io.quarkmind.sc2.playbook.CalibrationBaseline;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;

@Tag("sc2")
class PlaybookSC2RecorderTest {

    @Test
    void recordProtossProbeEconomy() throws Exception {
        SC2Recording recording = SC2Recording.start("PROTOSS");
        QuarkusSC2Transport transport = recording.transport;

        PlaybookSC2Adapter adapter = new PlaybookSC2Adapter(
            transport, "playbooks/economy-only-protoss.yaml");

        recording.run(adapter);


        assertFalse(adapter.snapshots().isEmpty(), "Should have recorded snapshots");
        System.out.printf("[Recorder] Captured %d snapshots%n", adapter.snapshots().size());

        CalibrationBaseline baseline = adapter.buildBaseline(transport.baseBuild());
        String json = baseline.toJson();

        Path output = Path.of("src/test/resources/calibration/protoss-probe-economy.json");
        recording.writeBaseline(output, json);
        System.out.printf("[Recorder] Baseline written to %s (%d bytes)%n",
            output, json.length());
    }

    @Test
    void recordCalMineralBaseline12w() throws Exception {
        recordPlaybook("PROTOSS", "playbooks/cal-mineral-baseline-12w.yaml", "calibration/cal-mineral-baseline-12w.json");
    }

    @Test
    void recordCalMineralSaturated16w() throws Exception {
        recordPlaybook("PROTOSS", "playbooks/cal-mineral-saturated-16w.yaml", "calibration/cal-mineral-saturated-16w.json");
    }

    @Test
    void recordCalMineralSaturated24w() throws Exception {
        recordPlaybook("PROTOSS", "playbooks/cal-mineral-saturated-24w.yaml", "calibration/cal-mineral-saturated-24w.json");
    }

    @Test
    void recordCalMineralSaturated32w() throws Exception {
        recordPlaybook("PROTOSS", "playbooks/cal-mineral-saturated-32w.yaml", "calibration/cal-mineral-saturated-32w.json");
    }

    @Test
    void recordCalMineralSaturated40w() throws Exception {
        recordPlaybook("PROTOSS", "playbooks/cal-mineral-saturated-40w.yaml", "calibration/cal-mineral-saturated-40w.json");
    }


    @Test
    void recordCalGasBaseline3w() throws Exception {
        recordPlaybook("PROTOSS", "playbooks/cal-gas-baseline-3w.yaml", "calibration/cal-gas-baseline-3w.json");
    }

    @Test
    void recordCalGasWorkerCadence3w() throws Exception {
        SC2Recording recording = SC2Recording.start("PROTOSS");
        QuarkusSC2Transport transport = recording.transport;

        PlaybookSC2Adapter adapter = new PlaybookSC2Adapter(
                transport, "playbooks/cal-gas-baseline-3w.yaml");

        recording.run(adapter);


        assertFalse(adapter.workerCadenceSnapshots().isEmpty(),
                    "Should have recorded worker cadence snapshots");
        assertFalse(adapter.snapshots().isEmpty(),
                    "Should have recorded calibration snapshots");

        io.quarkmind.sc2.playbook.WorkerCadenceBaseline cadenceBaseline =
                adapter.buildWorkerCadenceBaseline(transport.baseBuild());
        String cadenceJson   = cadenceBaseline.toJson();
        Path   cadenceOutput = Path.of("src/test/resources/calibration/cal-gas-worker-cadence-3w.json");
        recording.writeBaseline(cadenceOutput, cadenceJson);
        System.out.printf("[Recorder] Gas worker cadence baseline written to %s (%d bytes)%n",
                          cadenceOutput, cadenceJson.length());

        CalibrationBaseline calBaseline = adapter.buildBaseline(transport.baseBuild());
        String              calJson     = calBaseline.toJson();
        Path                calOutput   = Path.of("src/test/resources/calibration/cal-gas-baseline-3w.json");
        recording.writeBaseline(calOutput, calJson);
        System.out.printf("[Recorder] Gas calibration baseline written to %s (%d bytes)%n",
                          calOutput, calJson.length());

        System.out.printf("[Recorder] Both baselines from same game run — %d ticks%n",
                          adapter.snapshots().size());
    }

    @Test
    void recordGasWalkPerLoop3w() throws Exception {
        SC2Recording recording = SC2Recording.start("PROTOSS");
        QuarkusSC2Transport transport = recording.transport;

        PlaybookSC2Adapter adapter = new PlaybookSC2Adapter(
                transport, "playbooks/cal-gas-baseline-3w.yaml");
        adapter.setRecordGasWalkPerLoop(true);

        recording.run(adapter);


        assertFalse(adapter.gasWalkSnapshots().isEmpty(),
                    "Should have recorded per-loop gas walk snapshots");

        io.quarkmind.sc2.playbook.GasWalkBaseline gasWalkBaseline =
                adapter.buildGasWalkBaseline(transport.baseBuild());
        String gasWalkJson   = gasWalkBaseline.toJson();
        Path   gasWalkOutput = Path.of("src/test/resources/calibration/cal-gas-walk-perloop-3w.json");
        recording.writeBaseline(gasWalkOutput, gasWalkJson);
        System.out.printf("[Recorder] Gas walk per-loop baseline written to %s (%d bytes, %d loops)%n",
                          gasWalkOutput, gasWalkJson.length(), gasWalkBaseline.loopCount());
    }


    @Test
    void recordCalGasDual6w() throws Exception {
        recordPlaybook("PROTOSS", "playbooks/cal-gas-dual-6w.yaml", "calibration/cal-gas-dual-6w.json");
    }

    @Test
    void recordCalMineralBaselineTerran() throws Exception {
        recordPlaybook("TERRAN", "playbooks/cal-mineral-baseline-terran.yaml", "calibration/cal-mineral-baseline-terran.json");
    }

    @Test
    void recordCalMuleIsolation() throws Exception {
        recordPlaybook("TERRAN", "playbooks/cal-mule-isolation.yaml", "calibration/cal-mule-isolation.json");
    }

    @Test
    void recordCalMineralBaselineZerg() throws Exception {
        recordPlaybook("ZERG", "playbooks/cal-mineral-baseline-zerg.yaml", "calibration/cal-mineral-baseline-zerg.json");
    }

    @Test
    void recordCalExpansionTransfer() throws Exception {
        recordPlaybook("PROTOSS", "playbooks/cal-expansion-transfer.yaml", "calibration/cal-expansion-transfer.json");
    }

    @Test
    void recordCalWorkerSpeedSingle() throws Exception {
        recordPlaybook("PROTOSS", "playbooks/cal-worker-speed-single.yaml", "calibration/cal-worker-speed-single.json");
    }

    @Test
    void recordCalWorkerCadence12w() throws Exception {
        SC2Recording recording = SC2Recording.start("PROTOSS");
        QuarkusSC2Transport transport = recording.transport;

        PlaybookSC2Adapter adapter = new PlaybookSC2Adapter(
                transport, "playbooks/cal-mineral-baseline-12w.yaml");

        recording.run(adapter);


        assertFalse(adapter.workerCadenceSnapshots().isEmpty(),
                    "Should have recorded worker cadence snapshots");
        assertFalse(adapter.snapshots().isEmpty(),
                    "Should have recorded calibration snapshots");

        io.quarkmind.sc2.playbook.WorkerCadenceBaseline cadenceBaseline =
                adapter.buildWorkerCadenceBaseline(transport.baseBuild());
        String cadenceJson   = cadenceBaseline.toJson();
        Path   cadenceOutput = Path.of("src/test/resources/calibration/cal-worker-cadence-12w.json");
        recording.writeBaseline(cadenceOutput, cadenceJson);
        System.out.printf("[Recorder] Worker cadence baseline written to %s (%d bytes)%n",
                          cadenceOutput, cadenceJson.length());

        CalibrationBaseline calBaseline = adapter.buildBaseline(transport.baseBuild());
        String              calJson     = calBaseline.toJson();
        Path                calOutput   = Path.of("src/test/resources/calibration/cal-mineral-baseline-12w.json");
        recording.writeBaseline(calOutput, calJson);
        System.out.printf("[Recorder] Calibration baseline written to %s (%d bytes)%n",
                          calOutput, calJson.length());

        System.out.printf("[Recorder] Both baselines from same game run — %d ticks%n",
                          adapter.snapshots().size());
    }

    @Test
    void recordCalWorkerCadence16w() throws Exception {
        SC2Recording recording = SC2Recording.start("PROTOSS");
        QuarkusSC2Transport transport = recording.transport;

        PlaybookSC2Adapter adapter = new PlaybookSC2Adapter(
                transport, "playbooks/cal-mineral-saturated-16w.yaml");

        recording.run(adapter);


        assertFalse(adapter.workerCadenceSnapshots().isEmpty(),
                    "Should have recorded worker cadence snapshots");
        assertFalse(adapter.snapshots().isEmpty(),
                    "Should have recorded calibration snapshots");

        io.quarkmind.sc2.playbook.WorkerCadenceBaseline cadenceBaseline =
                adapter.buildWorkerCadenceBaseline(transport.baseBuild());
        String cadenceJson   = cadenceBaseline.toJson();
        Path   cadenceOutput = Path.of("src/test/resources/calibration/cal-worker-cadence-16w.json");
        recording.writeBaseline(cadenceOutput, cadenceJson);
        System.out.printf("[Recorder] Worker cadence baseline written to %s (%d bytes)%n",
                          cadenceOutput, cadenceJson.length());

        CalibrationBaseline calBaseline = adapter.buildBaseline(transport.baseBuild());
        String              calJson     = calBaseline.toJson();
        Path                calOutput   = Path.of("src/test/resources/calibration/cal-mineral-saturated-16w.json");
        recording.writeBaseline(calOutput, calJson);
        System.out.printf("[Recorder] Calibration baseline written to %s (%d bytes)%n",
                          calOutput, calJson.length());

        System.out.printf("[Recorder] Both baselines from same game run — %d ticks%n",
                          adapter.snapshots().size());
    }


    @Test
    void recordCalMineralBaseline8w() throws Exception {
        SC2Recording recording = SC2Recording.start("PROTOSS");
        QuarkusSC2Transport transport = recording.transport;

        PlaybookSC2Adapter adapter = new PlaybookSC2Adapter(
                transport, "playbooks/cal-mineral-baseline-8w.yaml");

        recording.run(adapter);


        assertFalse(adapter.workerCadenceSnapshots().isEmpty(),
                    "Should have recorded worker cadence snapshots");
        assertFalse(adapter.snapshots().isEmpty(),
                    "Should have recorded calibration snapshots");

        io.quarkmind.sc2.playbook.WorkerCadenceBaseline cadenceBaseline =
                adapter.buildWorkerCadenceBaseline(transport.baseBuild());
        String cadenceJson   = cadenceBaseline.toJson();
        Path   cadenceOutput = Path.of("src/test/resources/calibration/cal-worker-cadence-8w.json");
        recording.writeBaseline(cadenceOutput, cadenceJson);
        System.out.printf("[Recorder] Worker cadence baseline written to %s (%d bytes)%n",
                          cadenceOutput, cadenceJson.length());

        CalibrationBaseline calBaseline = adapter.buildBaseline(transport.baseBuild());
        String              calJson     = calBaseline.toJson();
        Path                calOutput   = Path.of("src/test/resources/calibration/cal-mineral-baseline-8w.json");
        recording.writeBaseline(calOutput, calJson);
        System.out.printf("[Recorder] Calibration baseline written to %s (%d bytes)%n",
                          calOutput, calJson.length());

        System.out.printf("[Recorder] Both baselines from same game run — %d ticks%n",
                          adapter.snapshots().size());
    }

    @Test
    void recordCalMineralBaseline4w() throws Exception {
        recordPlaybook("PROTOSS", "playbooks/cal-mineral-baseline-4w.yaml", "calibration/cal-mineral-baseline-4w.json");
    }

    @Test
    void recordCalMineralBaseline6w() throws Exception {
        recordPlaybook("PROTOSS", "playbooks/cal-mineral-baseline-6w.yaml", "calibration/cal-mineral-baseline-6w.json");
    }

    @Test
    void recordCalMineralBaseline10w() throws Exception {
        recordPlaybook("PROTOSS", "playbooks/cal-mineral-baseline-10w.yaml", "calibration/cal-mineral-baseline-10w.json");
    }

    @Test
    void recordCalTwoBaseEconomy() throws Exception {
        recordPlaybook("PROTOSS", "playbooks/cal-two-base-economy.yaml", "calibration/cal-two-base-economy.json");
    }

    @Test
    void recordCalSingleBaseProbes() throws Exception {
        recordPlaybook("PROTOSS", "playbooks/cal-single-base-probes.yaml", "calibration/cal-single-base-probes.json");
    }

    @Test
    void recordCalTwoBaseEconomyTerran() throws Exception {
        recordPlaybook("TERRAN", "playbooks/cal-two-base-economy-terran.yaml", "calibration/cal-two-base-economy-terran.json");
    }

    @Test
    void recordCalTwoBaseEconomyZerg() throws Exception {
        recordPlaybook("ZERG", "playbooks/cal-two-base-economy-zerg.yaml", "calibration/cal-two-base-economy-zerg.json");
    }


    /** One of several runs of the same playbook: {@code -Dtrace.run=1..5}, one per launch. */
    @Test
    void recordMultiRunCadence12w() throws Exception {
        int          run       = Integer.getInteger("trace.run", 1);
        SC2Recording recording = SC2Recording.start("PROTOSS");
        var          adapter   = new PlaybookSC2Adapter(recording.transport, "playbooks/cal-mineral-baseline-12w.yaml");
        recording.run(adapter);
        assertFalse(adapter.workerCadenceSnapshots().isEmpty(), "should have recorded worker cadence snapshots");
        recording.writeBaseline(Path.of("src/test/resources/calibration/multi-run/cal-worker-cadence-12w-run-" + run + ".json"),
                                adapter.buildWorkerCadenceBaseline(recording.transport.baseBuild()).toJson());
    }

    /** One of several runs of the same playbook: {@code -Dtrace.run=1..5}, one per launch. */
    @Test
    void recordMultiRunGasDual6w() throws Exception {
        int          run       = Integer.getInteger("trace.run", 1);
        SC2Recording recording = SC2Recording.start("PROTOSS");
        var          adapter   = new PlaybookSC2Adapter(recording.transport, "playbooks/cal-gas-dual-6w.yaml");
        recording.run(adapter);
        assertFalse(adapter.snapshots().isEmpty(), "should have recorded snapshots");
        recording.writeBaseline(Path.of("src/test/resources/calibration/multi-run/cal-gas-dual-6w-run-" + run + ".json"),
                                adapter.buildBaseline(recording.transport.baseBuild()).toJson());
    }

    @Test
    void recordWorkerCollisionObstacle() throws Exception {
        SC2Recording recording = SC2Recording.start("PROTOSS");
        QuarkusSC2Transport transport = recording.transport;

        record LoopSnapshot(int loop, String tag, float x, float y, String action) {}
        java.util.List<LoopSnapshot> snapshots   = new java.util.ArrayList<>();
        int[]              loopCounter = {0};
        boolean[]          setupDone   = {false};
        long[]             minerTag    = {-1};
        long[]             obstacleTag = {-1};

        recording.run(new SC2FrameCallback() {
            @Override
            public void onGameStart(com.github.ocraft.s2client.protocol.response.ResponseGameInfo info) {
                System.out.println("[Collision] Game started on " + info.getMapName());
            }

            @Override
            public void onStep(com.github.ocraft.s2client.protocol.observation.Observation obs) throws InterruptedException {
                int loop = loopCounter[0]++;

                var allUnits = obs.getRaw().orElseThrow().getUnits();
                var probes = allUnits.stream()
                                     .filter(u -> u.getAlliance() == com.github.ocraft.s2client.protocol.unit.Alliance.SELF)
                                     .filter(u -> {
                                         var t = u.getType();
                                         return t instanceof com.github.ocraft.s2client.protocol.data.Units e &&
                                                e == com.github.ocraft.s2client.protocol.data.Units.PROTOSS_PROBE;
                                     })
                                     .toList();

                if (!setupDone[0] && loop >= 22) {
                    if (probes.size() > 1) {
                        minerTag[0] = probes.get(0).getTag().getValue();
                        var debugKill = SC2APIProtocol.Debug.DebugKillUnit.newBuilder();
                        for (int i = 1; i < probes.size(); i++) {
                            debugKill.addTag(probes.get(i).getTag().getValue());
                        }
                        transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                                                                              .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                                                                                                         .setKillUnit(debugKill.build()).build())
                                                                              .build());

                        float minerX = probes.get(0).getPosition().getX();
                        float minerY = probes.get(0).getPosition().getY();
                        System.out.printf("[Collision] loop %d: kept miner tag=%d at (%.1f, %.1f), killed %d others%n",
                                          loop, minerTag[0], minerX, minerY, probes.size() - 1);
                    }
                    setupDone[0] = true;
                }

                if (setupDone[0] && obstacleTag[0] < 0 && loop >= 200) {
                    float obstX = 127.0f;
                    float obstY = 162.0f;
                    transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                                                                          .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                                                                                                     .setCreateUnit(SC2APIProtocol.Debug.DebugCreateUnit.newBuilder()
                                                                                                                                                                        .setUnitType(84) // Probe
                                                                                                                                                                        .setOwner(1)
                                                                                                                                                                        .setQuantity(1)
                                                                                                                                                                        .setPos(SC2APIProtocol.Common.Point2D.newBuilder().setX(obstX).setY(obstY).build())
                                                                                                                                                                        .build())
                                                                                                                     .build())
                                                                          .build());
                    obstacleTag[0] = 0;
                    System.out.printf("[Collision] loop %d: spawned obstacle probe at (%.1f, %.1f)%n", loop, obstX, obstY);
                }

                if (setupDone[0] && obstacleTag[0] == 0 && probes.size() >= 2) {
                    for (var p : probes) {
                        if (p.getTag().getValue() != minerTag[0]) {
                            obstacleTag[0] = p.getTag().getValue();
                            try {
                                transport.sendActions(java.util.List.of(new ResolvedCommand(
                                        com.github.ocraft.s2client.protocol.unit.Tag.of(obstacleTag[0]),
                                        com.github.ocraft.s2client.protocol.data.Abilities.HOLD_POSITION,
                                        java.util.Optional.empty())));
                            } catch (Exception e) {
                                transport.sendActions(java.util.List.of(new ResolvedCommand(
                                        com.github.ocraft.s2client.protocol.unit.Tag.of(obstacleTag[0]),
                                        com.github.ocraft.s2client.protocol.data.Abilities.STOP,
                                        java.util.Optional.empty())));
                            }
                            System.out.printf("[Collision] loop %d: obstacle probe tag=%d, issued hold position%n",
                                              loop, obstacleTag[0]);
                            break;
                        }
                    }
                }

                if (loop >= 200) {
                    for (var p : probes) {
                        String action = p.getOrders().isEmpty() ? "IDLE" :
                                        p.getOrders().get(0).getAbility().toString();
                        snapshots.add(new LoopSnapshot(loop, String.valueOf(p.getTag().getValue()),
                                                       p.getPosition().getX(), p.getPosition().getY(), action));
                    }
                }

                if (loop > 1500) {
                    throw new InterruptedException("Done recording");
                }
            }

            @Override
            public void onGameEnd(io.quarkmind.sc2.GameResult result) {
                System.out.printf("[Collision] Game ended: %s, %d snapshots%n", result, snapshots.size());
            }
        });


        System.out.println("\n=== SC2 Worker Collision Obstacle — Per-Loop Positions ===");
        System.out.printf("%-6s | %-10s | %-18s | %-20s%n", "Loop", "Tag", "Position", "Action");
        System.out.println("-".repeat(70));

        String minerTagStr = String.valueOf(minerTag[0]);
        String obstTagStr  = String.valueOf(obstacleTag[0]);

        for (var snap : snapshots) {
            String role = snap.tag().equals(minerTagStr) ? " [MINER]" :
                          snap.tag().equals(obstTagStr) ? " [OBSTACLE]" : "";
            System.out.printf("%-6d | %-10s | (%7.2f, %7.2f) | %-20s%s%n",
                              snap.loop(), snap.tag(), snap.x(), snap.y(), snap.action(), role);
        }

        Path output = Path.of("src/test/resources/calibration/cal-worker-collision-obstacle.json");
        Files.createDirectories(output.getParent());
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        recording.writeBaseline(output, mapper.writerWithDefaultPrettyPrinter().writeValueAsString(
                java.util.Map.of("minerTag", minerTag[0], "obstacleTag", obstacleTag[0],
                                 "obstaclePosition", java.util.Map.of("x", 127.0, "y", 162.0),
                                 "snapshots", snapshots.stream().map(s ->
                                                                             java.util.Map.of("loop", s.loop(), "tag", s.tag(),
                                                                                              "x", s.x(), "y", s.y(), "action", s.action())
                                                                    ).toList())));
        System.out.printf("\n[Collision] Data written to %s (%d snapshots)%n", output, snapshots.size());
    }

    @Test
    void recordWorkerRoutingAroundBuilding() throws Exception {
        SC2Recording recording = SC2Recording.start("PROTOSS");
        QuarkusSC2Transport transport = recording.transport;

        record LoopObs(int loop, long tag, float x, float y, boolean carrying) {}
        java.util.List<LoopObs> snapshots   = new java.util.ArrayList<>();
        int[]                   loopCounter = {0};
        boolean[]               pylonBuilt  = {false};
        boolean[]               setupDone   = {false};

        recording.run(new SC2FrameCallback() {
            @Override
            public void onGameStart(com.github.ocraft.s2client.protocol.response.ResponseGameInfo info) {
                System.out.println("[Building] Game started on " + info.getMapName());
            }

            @Override
            public void onStep(com.github.ocraft.s2client.protocol.observation.Observation obs) throws InterruptedException {
                int loop = loopCounter[0]++;

                if (!pylonBuilt[0] && loop >= 22) {
                    transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                                                                          .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                                                                                                     .setCreateUnit(SC2APIProtocol.Debug.DebugCreateUnit.newBuilder()
                                                                                                                                                                        .setUnitType(60) // Pylon
                                                                                                                                                                        .setOwner(1)
                                                                                                                                                                        .setQuantity(1)
                                                                                                                                                                        .setPos(SC2APIProtocol.Common.Point2D.newBuilder().setX(128f).setY(48.5f).build())
                                                                                                                                                                        .build())
                                                                                                                     .build())
                                                                          .build());
                    pylonBuilt[0] = true;
                    System.out.printf("[Building] loop %d: spawned Pylon at (128.0, 48.5) — blocking path to east patches%n", loop);
                }

                if (!setupDone[0] && loop >= 44) {
                    var allUnits = obs.getRaw().orElseThrow().getUnits();
                    var probes = allUnits.stream()
                                         .filter(u -> u.getAlliance() == com.github.ocraft.s2client.protocol.unit.Alliance.SELF)
                                         .filter(u -> u.getType() instanceof com.github.ocraft.s2client.protocol.data.Units e &&
                                                      e == com.github.ocraft.s2client.protocol.data.Units.PROTOSS_PROBE)
                                         .toList();
                    if (probes.size() > 1) {
                        var debugKill = SC2APIProtocol.Debug.DebugKillUnit.newBuilder();
                        for (int i = 1; i < probes.size(); i++) {
                            debugKill.addTag(probes.get(i).getTag().getValue());
                        }
                        transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                                                                              .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                                                                                                         .setKillUnit(debugKill.build()).build())
                                                                              .build());
                        System.out.printf("[Building] loop %d: kept 1 miner, killed %d others%n", loop, probes.size() - 1);
                    }
                    setupDone[0] = true;
                }

                if (loop >= 44) {
                    var allUnits = obs.getRaw().orElseThrow().getUnits();
                    for (var u : allUnits) {
                        if (u.getAlliance() != com.github.ocraft.s2client.protocol.unit.Alliance.SELF) {continue;}
                        if (!(u.getType() instanceof com.github.ocraft.s2client.protocol.data.Units e &&
                              e == com.github.ocraft.s2client.protocol.data.Units.PROTOSS_PROBE)) {continue;}
                        boolean carrying = u.getBuffs().stream().anyMatch(b -> b.toString().contains("CARRY"));
                        snapshots.add(new LoopObs(loop, u.getTag().getValue(), u.getPosition().getX(), u.getPosition().getY(), carrying));
                    }
                }

                if (loop > 2000) {
                    throw new InterruptedException("Done recording");
                }
            }

            @Override
            public void onGameEnd(io.quarkmind.sc2.GameResult result) {
                System.out.printf("[Building] Game ended: %s, %d snapshots%n", result, snapshots.size());
            }
        });


        System.out.println("\n=== SC2 Worker Routing Around Building ===");
        System.out.println("Pylon at (128.0, 48.5) — blocking direct path TH(124.5,48.5) → patch(131,48.5)");
        System.out.printf("%-6s | %-18s | %-5s | %-6s%n", "Loop", "Position", "Carry", "Move");
        System.out.println("-".repeat(50));

        float prevX = 0, prevY = 0;
        for (var snap : snapshots) {
            float move = 0;
            if (prevX != 0) {
                move = (float) Math.sqrt((snap.x() - prevX) * (snap.x() - prevX) + (snap.y() - prevY) * (snap.y() - prevY));
            }
            String carry = snap.carrying() ? "CARRY" : "";
            System.out.printf("%-6d | (%7.2f, %7.2f) | %-5s | %6.3f%n",
                              snap.loop(), snap.x(), snap.y(), carry, move);
            prevX = snap.x();
            prevY = snap.y();
        }

        Path output = Path.of("src/test/resources/calibration/cal-worker-building-routing.json");
        Files.createDirectories(output.getParent());
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        recording.writeBaseline(output, mapper.writerWithDefaultPrettyPrinter().writeValueAsString(
                java.util.Map.of("pylonPosition", java.util.Map.of("x", 128.0, "y", 48.5),
                                 "snapshots", snapshots.stream().map(s ->
                                                                             java.util.Map.of("loop", s.loop(), "tag", s.tag(),
                                                                                              "x", s.x(), "y", s.y(), "carrying", s.carrying())
                                                                    ).toList())));
        System.out.printf("\n[Building] Data written to %s (%d snapshots)%n", output, snapshots.size());
    }


    private void recordPlaybook(String race, String playbookResource, String outputPath) throws Exception {
        SC2Recording recording = SC2Recording.start(race);
        QuarkusSC2Transport transport = recording.transport;

        PlaybookSC2Adapter adapter = new PlaybookSC2Adapter(
                transport, playbookResource);

        recording.run(adapter);


        assertFalse(adapter.snapshots().isEmpty(), "Should have recorded snapshots");
        System.out.printf("[Recorder] %s: Captured %d snapshots%n", playbookResource, adapter.snapshots().size());

        CalibrationBaseline baseline = adapter.buildBaseline(transport.baseBuild());
        String              json     = baseline.toJson();

        Path output = Path.of("src/test/resources/" + outputPath);
        recording.writeBaseline(output, json);
        System.out.printf("[Recorder] Baseline written to %s (%d bytes)%n",
                          output, json.length());

        if (adapter.capturedTerrain() != null && adapter.capturedMapName() != null) {
            Path terrainDir = Path.of("src/test/resources/terrain");
            io.quarkmind.sc2.replay.MapTerrainCache.save(terrainDir, adapter.capturedMapName(), adapter.capturedTerrain());
            System.out.printf("[Recorder] Terrain cached to terrain/%s.pathgrid%n", adapter.capturedMapName());
        }
        if (!adapter.capturedBuildingPositions().isEmpty()) {
            String bldgJson = new com.fasterxml.jackson.databind.ObjectMapper()
                .writerWithDefaultPrettyPrinter()
                .writeValueAsString(adapter.capturedBuildingPositions());
            Path bldgPath = Path.of("src/test/resources/" + outputPath.replace(".json", "-buildings.json"));
            Files.writeString(bldgPath, bldgJson);
            System.out.printf("[Recorder] Building positions written to %s%n", bldgPath);
        }
    }

    // --- #798/#812 NavMesh calibration (positions with 3-tile clear radius) ---

    @Test
    void recordNavMeshStalker() throws Exception {
        recordArmyPlaybook("PROTOSS", "playbooks/cal-army-navmesh-stalker.yaml",
            "calibration/cal-army-navmesh-stalker.json", new float[]{20, 97}, new float[]{58, 108});
    }

    @Test
    void recordNavMeshMarine() throws Exception {
        recordArmyPlaybook("TERRAN", "playbooks/cal-army-navmesh-marine.yaml",
            "calibration/cal-army-navmesh-marine.json", new float[]{20, 97}, new float[]{58, 108});
    }

    @Test
    void recordNavMeshMarauder() throws Exception {
        recordArmyPlaybook("TERRAN", "playbooks/cal-army-navmesh-marauder.yaml",
            "calibration/cal-army-navmesh-marauder.json", new float[]{20, 97}, new float[]{58, 108});
    }

    @Test
    void recordNavMeshZergling() throws Exception {
        recordArmyPlaybook("ZERG", "playbooks/cal-army-navmesh-zergling.yaml",
            "calibration/cal-army-navmesh-zergling.json", new float[]{20, 97}, new float[]{58, 108});
    }

    @Test
    void recordNavMeshRoach() throws Exception {
        recordArmyPlaybook("ZERG", "playbooks/cal-army-navmesh-roach.yaml",
            "calibration/cal-army-navmesh-roach.json", new float[]{20, 97}, new float[]{58, 108});
    }

    @Test
    void recordNavMeshUltralisk() throws Exception {
        recordArmyPlaybook("ZERG", "playbooks/cal-army-navmesh-ultralisk.yaml",
            "calibration/cal-army-navmesh-ultralisk.json", new float[]{20, 97}, new float[]{58, 108});
    }

    @Test
    void recordNavMeshZealot() throws Exception {
        recordArmyPlaybook("PROTOSS", "playbooks/cal-army-navmesh-zealot.yaml",
            "calibration/cal-army-navmesh-zealot.json", new float[]{20, 97}, new float[]{58, 108});
    }

    @Test
    void recordNavMeshImmortal() throws Exception {
        recordArmyPlaybook("PROTOSS", "playbooks/cal-army-navmesh-immortal.yaml",
            "calibration/cal-army-navmesh-immortal.json", new float[]{20, 97}, new float[]{58, 108});
    }

    // --- D13 Army position calibration ---

    @Test
    void recordArmyAMoveStalker() throws Exception {
        recordArmyPlaybook("PROTOSS", "playbooks/cal-army-amove-stalker.yaml",
            "calibration/cal-army-amove-stalker.json", new float[]{30, 60}, new float[]{70, 60});
    }

    @Test
    void recordArmyAMoveMarine() throws Exception {
        recordArmyPlaybook("TERRAN", "playbooks/cal-army-amove-marine.yaml",
            "calibration/cal-army-amove-marine.json", new float[]{30, 60}, new float[]{70, 60});
    }

    @Test
    void recordArmyAMoveZergling() throws Exception {
        recordArmyPlaybook("ZERG", "playbooks/cal-army-amove-zergling.yaml",
            "calibration/cal-army-amove-zergling.json", new float[]{30, 60}, new float[]{70, 60});
    }

    @Test
    void recordArmyAMoveZealot() throws Exception {
        recordArmyPlaybook("PROTOSS", "playbooks/cal-army-amove-zealot.yaml",
            "calibration/cal-army-amove-zealot.json", new float[]{30, 60}, new float[]{70, 60});
    }

    @Test
    void recordArmyAMoveImmortal() throws Exception {
        recordArmyPlaybook("PROTOSS", "playbooks/cal-army-amove-immortal.yaml",
            "calibration/cal-army-amove-immortal.json", new float[]{30, 60}, new float[]{70, 60});
    }

    @Test
    void recordArmyAMoveMarauder() throws Exception {
        recordArmyPlaybook("TERRAN", "playbooks/cal-army-amove-marauder.yaml",
            "calibration/cal-army-amove-marauder.json", new float[]{30, 60}, new float[]{70, 60});
    }

    @Test
    void recordArmyAMoveRoach() throws Exception {
        recordArmyPlaybook("ZERG", "playbooks/cal-army-amove-roach.yaml",
            "calibration/cal-army-amove-roach.json", new float[]{30, 60}, new float[]{70, 60});
    }

    @Test
    void recordArmyAMoveUltralisk() throws Exception {
        recordArmyPlaybook("ZERG", "playbooks/cal-army-amove-ultralisk.yaml",
            "calibration/cal-army-amove-ultralisk.json", new float[]{30, 60}, new float[]{70, 60});
    }

    private void recordArmyPlaybook(String race, String playbookResource, String outputPath,
                                     float[] spawnPos, float[] moveTarget) throws Exception {
        SC2Recording recording = SC2Recording.start(race);
        QuarkusSC2Transport transport = recording.transport;

        PlaybookSC2Adapter adapter = new PlaybookSC2Adapter(transport, playbookResource);
        adapter.setRecordArmyPositions(true);

        recording.run(adapter);


        System.out.printf("[Recorder] %s: %d army position snapshots%n",
            playbookResource, adapter.armyPositionSnapshots().size());

        assertFalse(adapter.armyPositionSnapshots().isEmpty(),
            "Should have recorded army position snapshots");

        io.quarkmind.sc2.playbook.ArmyMovementBaseline baseline =
            adapter.buildArmyMovementBaseline(transport.baseBuild(), spawnPos, moveTarget);

        Path output = Path.of("src/test/resources/" + outputPath);
        recording.writeBaseline(output, baseline.toJson());
        System.out.printf("[Recorder] Army baseline written to %s%n", output);

        for (var snap : adapter.armyPositionSnapshots()) {
            if (!snap.units().isEmpty()) {
                System.out.printf("  tick %3d: %d units", snap.tick(), snap.units().size());
                for (var u : snap.units()) {
                    System.out.printf("  %s(%.1f,%.1f)", u.type(), u.x(), u.y());
                }
                System.out.println();
            }
        }
    }
}
