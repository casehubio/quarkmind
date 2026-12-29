package io.quarkmind.sc2.real;

import com.github.ocraft.s2client.protocol.data.Units;
import com.github.ocraft.s2client.protocol.observation.Observation;
import com.github.ocraft.s2client.protocol.observation.raw.ObservationRaw;
import com.github.ocraft.s2client.protocol.response.ResponseGameInfo;
import com.github.ocraft.s2client.protocol.unit.Alliance;
import io.quarkmind.sc2.GameResult;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Records the initial 12-worker startup from loop 0. SC2's own initial probes,
 * no debug-create. Captures positions + order targets every loop.
 *
 * <ul>
 * <li>{@code -Dtrace.name=NAME} output file stem (default start-12w)</li>
 * </ul>
 *
 * Run with: mvn test -Psc2 -Dtest="StartupMiningProfilerTest#recordStartup"
 */
@Tag("sc2")
class StartupMiningProfilerTest {

    private static final Set<Units> MINERAL_FIELDS = Set.of(
            Units.NEUTRAL_MINERAL_FIELD, Units.NEUTRAL_MINERAL_FIELD750,
            Units.NEUTRAL_LAB_MINERAL_FIELD, Units.NEUTRAL_LAB_MINERAL_FIELD750,
            Units.NEUTRAL_RICH_MINERAL_FIELD, Units.NEUTRAL_RICH_MINERAL_FIELD750,
            Units.NEUTRAL_BATTLE_STATION_MINERAL_FIELD,
            Units.NEUTRAL_BATTLE_STATION_MINERAL_FIELD750,
            Units.NEUTRAL_PURIFIER_MINERAL_FIELD, Units.NEUTRAL_PURIFIER_MINERAL_FIELD750,
            Units.NEUTRAL_PURIFIER_RICH_MINERAL_FIELD, Units.NEUTRAL_PURIFIER_RICH_MINERAL_FIELD750);

    @Test
    void recordStartup() throws Exception {
        String name = System.getProperty("trace.name", "start-12w");
        recordStartup(name);
    }

    private void recordStartup(String name) throws Exception {
        assumeTrue(QuarkusSC2Transport.isSC2Available(),
                   "StarCraft II not installed — skipping live SC2 test");

        QuarkusSC2Transport transport = new QuarkusSC2Transport();
        transport.executablePathOverride = java.util.Optional.ofNullable(System.getProperty("starcraft.sc2.executable-path"));
        transport.sc2Port                = Integer.getInteger("starcraft.sc2.port", 8168);
        transport.mapName                = "TorchesAIE_v4";
        transport.difficultyStr          = "VERY_EASY";
        transport.aiRaceStr              = "RANDOM";
        transport.botRaceStr             = "PROTOSS";
        transport.connectRetryCount      = 60;
        transport.connectRetryIntervalMs = 5000;
        transport.connect();
        transport.createGame();
        transport.joinGame();

        int measurementLoops = 500;

        List<Map<String, Object>> obsList        = new ArrayList<>();
        Map<Long, float[]>        patchPositions = new LinkedHashMap<>();
        float[][]                 thPos          = {null};
        int[]                     loopRef        = {0};
        boolean[]                 enemiesKilled  = {false};
        EnemyWatch                enemy          = new EnemyWatch();
        ListOrder                 listOrder      = new ListOrder(transport);

        transport.runGameLoop(new SC2FrameCallback() {
            @Override
            public void onGameStart(ResponseGameInfo info) {
                System.out.printf("[%s] Game started on %s%n", name, info.getMapName());
            }

            @Override
            public void onStep(Observation obs) throws InterruptedException {
                ObservationRaw raw      = obs.getRaw().orElseThrow();
                int            loop     = loopRef[0]++;
                var            allUnits = raw.getUnits();

                for (var u : allUnits) {
                    if (!(u.getType() instanceof Units type)) continue;
                    if (MINERAL_FIELDS.contains(type)) {
                        patchPositions.putIfAbsent(u.getTag().getValue(),
                                new float[]{u.getPosition().getX(), u.getPosition().getY()});
                    }
                    if (u.getAlliance() == Alliance.SELF && type == Units.PROTOSS_NEXUS && thPos[0] == null) {
                        thPos[0] = new float[]{u.getPosition().getX(), u.getPosition().getY()};
                    }
                }

                if (loop >= 5) {
                    enemy.look(loop, allUnits);
                }
                listOrder.look(loop, patchPositions.entrySet().stream()
                                                   .filter(p -> thPos[0] != null && Math.hypot(p.getValue()[0] - thPos[0][0], p.getValue()[1] - thPos[0][1]) < 15)
                                                   .map(Map.Entry::getKey).toList());

                if (!enemiesKilled[0] && loop >= 1) {
                    var killBuilder = SC2APIProtocol.Debug.DebugKillUnit.newBuilder();
                    int killCount = 0;
                    for (var u : allUnits) {
                        if (u.getAlliance() == Alliance.ENEMY) {
                            killBuilder.addTag(u.getTag().getValue());
                            killCount++;
                        }
                    }
                    if (killCount > 0) {
                        transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder()
                                .addDebug(SC2APIProtocol.Debug.DebugCommand.newBuilder()
                                        .setKillUnit(killBuilder.build()).build())
                                .build());
                    }
                    enemiesKilled[0] = true;
                }

                if (loop < measurementLoops) {
                    for (var u : allUnits) {
                        if (u.getAlliance() != Alliance.SELF) continue;
                        if (!(u.getType() instanceof Units ut) || ut != Units.PROTOSS_PROBE) continue;
                        var m = new LinkedHashMap<String, Object>();
                        m.put("gameLoop", loop);
                        m.put("tag", u.getTag().getValue());
                        m.put("x", u.getPosition().getX());
                        m.put("y", u.getPosition().getY());
                        m.put("carrying", u.getBuffs().stream().anyMatch(b -> b.toString().contains("CARRY")));
                        m.put("orderCount", u.getOrders().size());
                        if (!u.getOrders().isEmpty()) {
                            var order = u.getOrders().get(0);
                            m.put("orderAbility", String.valueOf(order.getAbility()));
                            m.put("orderTargetTag", order.getTargetedUnitTag().map(t -> t.getValue()).orElse(null));
                        }
                        obsList.add(m);
                    }
                }

                if (loop >= measurementLoops) {
                    throw new InterruptedException("Done recording");
                }
            }

            @Override
            public void onGameEnd(GameResult result) {
                System.out.printf("[%s] Game ended: %s, %d observations%n", name, result, obsList.size());
            }
        });

        while (!transport.isRunning()) Thread.sleep(50);
        while (transport.isRunning()) Thread.sleep(100);

        assertFalse(obsList.isEmpty(), "Should have recorded per-loop data");

        var basePatches = new LinkedHashMap<Long, float[]>();
        if (thPos[0] != null) {
            for (var e : patchPositions.entrySet()) {
                if (Math.hypot(e.getValue()[0] - thPos[0][0], e.getValue()[1] - thPos[0][1]) < 15) {
                    basePatches.put(e.getKey(), e.getValue());
                }
            }
        }

        var out = new LinkedHashMap<String, Object>();
        out.put("scenario", name);
        out.put("map", "TorchesAIE_v4");
        out.put("measurementStartLoop", -1);
        out.put("measurementLoops", measurementLoops);
        out.put("thPosition", thPos[0]);
        out.put("patchPositions", basePatches);
        out.put("totalObservations", obsList.size());
        out.put("observations", obsList);

        var outPath = ProfilerRecordingWriter.write(transport.removeOpponent, name, thPos[0], listOrder.addTo(out), enemy);
        System.out.printf("[%s] Wrote %d observations to %s%n", name, obsList.size(), outPath);
    }
}
