package io.quarkmind.sc2.real;

import com.github.ocraft.s2client.protocol.data.Units;
import com.github.ocraft.s2client.protocol.observation.Observation;
import com.github.ocraft.s2client.protocol.observation.raw.ObservationRaw;
import com.github.ocraft.s2client.protocol.response.ResponseGameInfo;
import com.github.ocraft.s2client.protocol.unit.Alliance;
import io.quarkmind.domain.SC2Data;
import io.quarkmind.sc2.GameResult;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Refs #840 — production-flow sustained mining recorder with per-loop ORDER trace.
 *
 * Same scenario shape as WorkerPhysicsProfilerTest.recordScenario (playbook-driven worker
 * production, then a measurement window), but records each probe's first order ability
 * and target unit tag on every loop. The order target is SC2's own statement of which
 * patch a worker is heading to — reroutes and "home patch" are read directly instead of
 * being inferred from positions.
 *
 * System properties:
 *   -Dtrace.playbook=PATH   (default playbooks/cal-mineral-saturated-16w.yaml)
 *   -Dtrace.workers=N       worker count that opens the window (default 16)
 *   -Dtrace.stabTicks=T     minimum ticks before the window opens (default 150)
 *   -Dtrace.measureTicks=T  window length in ticks (default 50)
 *   -Dtrace.name=NAME       output file stem (default sustained-order-{N}w)
 */
@Tag("sc2")
class SustainedMiningOrderTraceProfilerTest {

    private static final Set<Units> MINERAL_FIELDS = Set.of(
            Units.NEUTRAL_MINERAL_FIELD, Units.NEUTRAL_MINERAL_FIELD750,
            Units.NEUTRAL_RICH_MINERAL_FIELD, Units.NEUTRAL_RICH_MINERAL_FIELD750);

    @Test
    void recordSustainedMiningOrderTrace() throws Exception {
        assumeTrue(QuarkusSC2Transport.isSC2Available(),
                   "StarCraft II not installed — skipping live SC2 test");

        String playbook      = System.getProperty("trace.playbook", "playbooks/cal-mineral-saturated-16w.yaml");
        int    targetWorkers = Integer.getInteger("trace.workers", 16);
        int    stabTicks     = Integer.getInteger("trace.stabTicks", 150);
        int    measureTicks  = Integer.getInteger("trace.measureTicks", 50);
        String name          = System.getProperty("trace.name", "sustained-order-" + targetWorkers + "w");

        QuarkusSC2Transport transport = new QuarkusSC2Transport();
        transport.executablePathOverride = java.util.Optional.ofNullable(System.getProperty("starcraft.sc2.executable-path"));
        transport.sc2Port                = 8168;
        transport.mapName                = "TorchesAIE_v4";
        transport.difficultyStr          = "VERY_EASY";
        transport.aiRaceStr              = "RANDOM";
        transport.botRaceStr             = "PROTOSS";
        transport.connectRetryCount      = 60;
        transport.connectRetryIntervalMs = 5000;
        transport.connect();
        transport.createGame();
        transport.joinGame();

        List<Map<String, Object>> obsList        = new ArrayList<>();
        Map<Long, float[]>        patchPositions = new LinkedHashMap<>();
        float[][]                 thPos          = {null};
        int[]                     loopRef        = {0};
        int[]                     measureStart   = {-1};
        int[]                     workerCountRef = {0};

        PlaybookSC2Adapter adapter = new PlaybookSC2Adapter(transport, playbook);

        transport.runGameLoop(new SC2FrameCallback() {
            @Override
            public void onGameStart(ResponseGameInfo gameInfo) {
                adapter.onGameStart(gameInfo);
            }

            @Override
            public void onStep(Observation obs) throws InterruptedException {
                adapter.onStep(obs);
                ObservationRaw raw      = obs.getRaw().orElseThrow();
                var            allUnits = raw.getUnits();

                int workerCount = 0;
                for (var u : allUnits) {
                    if (!(u.getType() instanceof Units type)) {continue;}
                    if (MINERAL_FIELDS.contains(type)) {
                        patchPositions.putIfAbsent(u.getTag().getValue(),
                                                   new float[]{u.getPosition().getX(), u.getPosition().getY()});
                    }
                    if (u.getAlliance() != Alliance.SELF) {continue;}
                    if (type == Units.PROTOSS_NEXUS && thPos[0] == null) {
                        thPos[0] = new float[]{u.getPosition().getX(), u.getPosition().getY()};
                    }
                    if (type == Units.PROTOSS_PROBE) {workerCount++;}
                }
                workerCountRef[0] = workerCount;

                if (workerCount >= targetWorkers && measureStart[0] < 0
                    && loopRef[0] > stabTicks * SC2Data.LOOPS_PER_TICK) {
                    measureStart[0] = loopRef[0];
                    System.out.printf("[SustainedOrderTrace-%s] window starts at loop %d, %d workers%n",
                                      name, loopRef[0], workerCount);
                }

                if (measureStart[0] >= 0
                    && loopRef[0] < measureStart[0] + measureTicks * SC2Data.LOOPS_PER_TICK) {
                    for (var u : allUnits) {
                        if (u.getAlliance() != Alliance.SELF) {continue;}
                        if (!(u.getType() instanceof Units ut) || ut != Units.PROTOSS_PROBE) {continue;}
                        var m = new LinkedHashMap<String, Object>();
                        m.put("gameLoop", loopRef[0]);
                        m.put("tag", u.getTag().getValue());
                        m.put("x", u.getPosition().getX());
                        m.put("y", u.getPosition().getY());
                        m.put("facing", u.getFacing());
                        m.put("carrying", u.getBuffs().stream().anyMatch(b -> b.toString().contains("CARRY")));
                        m.put("orderCount", u.getOrders().size());
                        if (!u.getOrders().isEmpty()) {
                            var order = u.getOrders().get(0);
                            m.put("orderAbility", String.valueOf(order.getAbility()));
                            m.put("orderTargetTag", order.getTargetedUnitTag().map(t -> t.getValue()).orElse(null));
                            var wp = order.getTargetedWorldSpacePosition();
                            m.put("orderTargetX", wp.isPresent() ? wp.get().getX() : null);
                            m.put("orderTargetY", wp.isPresent() ? wp.get().getY() : null);
                        }
                        obsList.add(m);
                    }
                }

                if (measureStart[0] >= 0
                    && loopRef[0] >= measureStart[0] + measureTicks * SC2Data.LOOPS_PER_TICK) {
                    throw new InterruptedException("Done recording");
                }
                loopRef[0]++;
            }

            @Override
            public void onGameEnd(GameResult result) {
                adapter.onGameEnd(result);
            }
        });

        while (!transport.isRunning()) {Thread.sleep(50);}
        while (transport.isRunning()) {Thread.sleep(100);}

        assertFalse(obsList.isEmpty(), "Should have recorded per-loop data");
        assertTrue(measureStart[0] >= 0,
                   "Should have reached target worker count (" + targetWorkers + "), last seen: " + workerCountRef[0]);

        var basePatches = new LinkedHashMap<Long, float[]>();
        for (var e : patchPositions.entrySet()) {
            if (Math.hypot(e.getValue()[0] - thPos[0][0], e.getValue()[1] - thPos[0][1]) < 15) {
                basePatches.put(e.getKey(), e.getValue());
            }
        }

        var out = new LinkedHashMap<String, Object>();
        out.put("scenario", name);
        out.put("map", "TorchesAIE_v4");
        out.put("playbook", playbook);
        out.put("targetWorkers", targetWorkers);
        out.put("measurementStartLoop", measureStart[0]);
        out.put("commandLoop", measureStart[0]);
        out.put("measurementTicks", measureTicks);
        out.put("thPosition", thPos[0]);
        out.put("patchPositions", basePatches);
        out.put("totalObservations", obsList.size());
        out.put("observations", obsList);

        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        java.nio.file.Path outPath = java.nio.file.Path.of(System.getProperty("user.dir"))
                                                       .resolve("src/test/resources/profiler/" + name + "-run1.json");
        java.nio.file.Files.createDirectories(outPath.getParent());
        mapper.writeValue(outPath.toFile(), out);
        System.out.printf("[SustainedOrderTrace-%s] Wrote %d observations to %s%n", name, obsList.size(), outPath);
    }
}
