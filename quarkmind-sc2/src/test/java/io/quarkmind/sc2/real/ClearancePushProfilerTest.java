package io.quarkmind.sc2.real;

import com.github.ocraft.s2client.protocol.data.Abilities;
import com.github.ocraft.s2client.protocol.data.Units;
import com.github.ocraft.s2client.protocol.observation.Observation;
import com.github.ocraft.s2client.protocol.response.ResponseGameInfo;
import com.github.ocraft.s2client.protocol.unit.Alliance;
import com.github.ocraft.s2client.protocol.unit.Tag;
import com.github.ocraft.s2client.protocol.unit.Unit;
import io.quarkmind.sc2.GameResult;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Refs #898 — how SC2 pushes a worker out to 1024 fp from a footprint. Many short rounds in one launch: create probes
 * at rest at chosen places, send each to its own patch, record a few loops, remove them, next round.
 *
 * <p>SC2 places a probe exactly to the fp when the others of the round are more than about 0.7 tiles away; nearer ones it
 * moves apart. The start each probe really had is the first recorded row.
 *
 * <ul>
 * <li>{@code -Dpush.file=F} one round per line: {@code dx:dy:patch,dx:dy:patch,...}, offsets in tiles from the nexus centre
 *     in the top base's frame (the bottom base is mirrored in y), patch index by distance from the nexus</li>
 * <li>{@code -Dpush.name=NAME} output file stem</li>
 * <li>{@code -Dpush.loops=14} loops recorded per round, from the command loop on</li>
 * </ul>
 */
@org.junit.jupiter.api.Tag("sc2")
class ClearancePushProfilerTest {

    private static final int SETTLE_LOOPS = 3;

    @Test
    void recordRounds() throws Exception {
        assumeTrue(QuarkusSC2Transport.isSC2Available(), "StarCraft II not installed — skipping live SC2 test");
        String             name   = System.getProperty("push.name", "push");
        int                loops  = Integer.getInteger("push.loops", 14);
        List<List<double[]>> rounds = new ArrayList<>();
        for (String line : Files.readAllLines(Path.of(System.getProperty("push.file")))) {
            if (line.isBlank()) {continue;}
            rounds.add(Stream.of(line.split(",")).map(s -> Stream.of(s.split(":")).mapToDouble(Double::parseDouble).toArray()).toList());
        }

        QuarkusSC2Transport transport = new QuarkusSC2Transport();
        transport.executablePathOverride = Optional.ofNullable(System.getProperty("starcraft.sc2.executable-path"));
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

        List<Map<String, Object>> rows    = new ArrayList<>();
        Map<Long, float[]>        patches = new LinkedHashMap<>();
        float[][]                 nexus   = {null};
        int[]                     loopRef = {0};
        int[]                     round   = {-1};   // -1 = clearing the map
        int[]                     since   = {0};    // loops since this round began
        java.util.Set<String>     enemyTypesSeen = new java.util.HashSet<>();

        transport.runGameLoop(new SC2FrameCallback() {
            @Override
            public void onGameStart(ResponseGameInfo info) {}

            @Override
            public void onStep(Observation obs) throws InterruptedException {
                var units = obs.getRaw().orElseThrow().getUnits();
                int loop  = loopRef[0]++;
                if (nexus[0] == null) {
                    for (Unit u : units) {if (u.getAlliance() == Alliance.SELF && u.getType() == Units.PROTOSS_NEXUS) {nexus[0] = at(u);}}
                    units.stream().filter(u -> u.getType().toString().contains("MINERAL_FIELD") && distance(at(u), nexus[0]) < 15)
                         .sorted(Comparator.comparingDouble(u -> distance(at(u), nexus[0]))).forEach(u -> patches.put(u.getTag().getValue(), at(u)));
                }
                if (loop < 22) {return;}
                for (Unit u : units) {
                    if (u.getAlliance() == Alliance.ENEMY && u.getType() instanceof Units et) {
                        enemyTypesSeen.add(et.toString());
                    }
                }
                List<Unit> probes = units.stream().filter(u -> u.getAlliance() == Alliance.SELF && u.getType() == Units.PROTOSS_PROBE).toList();
                int        s      = since[0]++;
                if (round[0] < 0) {
                    if (s == 0) {kill(transport, units.stream().filter(u -> u.getAlliance() == Alliance.ENEMY || probes.contains(u)).toList());}
                    if (s == 22) {next();}
                    return;
                }
                List<double[]> spawns = rounds.get(round[0]);
                if (s == 0) {
                    for (double[] spawn : spawns) {create(transport, spawnPoint(nexus[0], spawn));}
                } else if (s == 2) {
                    assertEquals(spawns.size(), probes.size(), "probes in round " + round[0]);
                    var commands = new ArrayList<ResolvedCommand>();
                    for (Unit p : probes) {
                        double[] own = spawns.stream().min(Comparator.comparingDouble(w -> distance(at(p), spawnPoint(nexus[0], w)))).orElseThrow();
                        commands.add(ResolvedCommand.targetUnit(p.getTag(), Abilities.HARVEST_GATHER, List.copyOf(patches.keySet()).get((int) own[2])));
                    }
                    transport.sendActions(commands);
                }
                if (s >= 2 && s < 2 + loops) {
                    for (Unit p : probes) {rows.add(row(round[0], loop, p));}
                }
                if (s == 2 + loops) {kill(transport, probes);}
                if (s == 2 + loops + SETTLE_LOOPS) {next();}
            }

            private void next() throws InterruptedException {
                round[0]++;
                since[0] = 0;
                if (round[0] == rounds.size()) {throw new InterruptedException("Done recording");}
            }

            @Override
            public void onGameEnd(GameResult result) {}
        });
        while (!transport.isRunning()) {Thread.sleep(50);}
        while (transport.isRunning()) {Thread.sleep(100);}

        assertEquals(rounds.size(), round[0], "rounds recorded");
        var out = new LinkedHashMap<String, Object>();
        out.put("scenario", name);
        out.put("map", "TorchesAIE_v4");
        out.put("rounds", rounds.size());
        out.put("thPosition", nexus[0]);
        out.put("patchPositions", patches);
        out.put("observations", rows);
        Path path = ProfilerRecordingWriter.write(transport.removeOpponent, name, nexus[0], out, enemyTypesSeen);
        System.out.printf("[ClearancePush-%s] %d rounds, %d observations to %s%n", name, rounds.size(), rows.size(), path);
    }

    private static Map<String, Object> row(int round, int loop, Unit p) {
        var m = new LinkedHashMap<String, Object>();
        m.put("round", round);
        m.put("gameLoop", loop);
        m.put("tag", p.getTag().getValue());
        m.put("x", p.getPosition().getX());
        m.put("y", p.getPosition().getY());
        m.put("orderTargetTag", p.getOrders().isEmpty() ? null : p.getOrders().get(0).getTargetedUnitTag().map(Tag::getValue).orElse(null));
        return m;
    }

    private static float[] at(Unit u) {
        return new float[]{u.getPosition().getX(), u.getPosition().getY()};
    }

    private static double distance(float[] a, float[] b) {
        return Math.hypot(a[0] - b[0], a[1] - b[1]);
    }

    private static float[] spawnPoint(float[] nexus, double[] spawn) {
        return new float[]{(float) (nexus[0] + spawn[0]), (float) (nexus[1] + (nexus[1] < 104 ? -spawn[1] : spawn[1]))};
    }

    private static void create(QuarkusSC2Transport transport, float[] at) throws InterruptedException {
        debug(transport, SC2APIProtocol.Debug.DebugCommand.newBuilder().setCreateUnit(
                SC2APIProtocol.Debug.DebugCreateUnit.newBuilder().setUnitType(84).setOwner(1).setQuantity(1)
                                                    .setPos(SC2APIProtocol.Common.Point2D.newBuilder().setX(at[0]).setY(at[1]).build()).build()).build());
    }

    private static void kill(QuarkusSC2Transport transport, List<Unit> units) throws InterruptedException {
        if (units.isEmpty()) {return;}
        var tags = SC2APIProtocol.Debug.DebugKillUnit.newBuilder();
        units.forEach(u -> tags.addTag(u.getTag().getValue()));
        debug(transport, SC2APIProtocol.Debug.DebugCommand.newBuilder().setKillUnit(tags.build()).build());
    }

    private static void debug(QuarkusSC2Transport transport, SC2APIProtocol.Debug.DebugCommand command) throws InterruptedException {
        transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder().addDebug(command).build());
    }
}
