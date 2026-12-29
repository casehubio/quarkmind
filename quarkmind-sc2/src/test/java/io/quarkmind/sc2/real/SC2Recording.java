package io.quarkmind.sc2.real;

import SC2APIProtocol.Raw;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.ocraft.s2client.protocol.observation.Observation;
import com.github.ocraft.s2client.protocol.response.ResponseGameInfo;
import com.github.ocraft.s2client.protocol.unit.Alliance;
import com.github.ocraft.s2client.protocol.unit.Unit;
import io.quarkmind.sc2.GameResult;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * One launch of SC2 that records something: joins the game, watches the enemy on every loop, and writes only what no live enemy
 * can have changed (hard gate in CLAUDE.md, #899).
 *
 * <ul>
 * <li>{@code -Dstarcraft.sc2.port=8168} for several SC2s at once, each on its own port</li>
 * <li>{@code -Dstarcraft.sc2.base=top|bottom} SC2 chooses the base: a launch on the other one ends at once, writes nothing and is
 *     reported as skipped</li>
 * <li>{@code -Dstarcraft.sc2.random-seed=1} the seed SC2 gets for the game; without it SC2 picks one (#857)</li>
 * <li>{@code -Dstarcraft.sc2.list-order=true} also writes on every loop in which order SC2 lists the workers and patches, as
 *     {@code patchObservations} (#925)</li>
 * <li>{@code -Dstarcraft.sc2.list-all-until=600} with it: before that loop also the whole list, every unit SC2 names ({@code everyUnit}),
 *     and type, side and place of each when it first shows ({@code firstSeen}) (#857)</li>
 * <li>{@code -Dstarcraft.sc2.recordings-dir=/some/folder} for a trial that is not to be counted with the others</li>
 * </ul>
 */
final class SC2Recording {

    private static final Set<String> BULKY      = Set.of("patchObservations", "observations", "probes", "transits");
    private static final Set<Integer> WORKERS   = Set.of(84, 45, 104);   // probe, SCV, drone
    private static final Set<String> TOWN_HALLS = Set.of("PROTOSS_NEXUS", "TERRAN_COMMAND_CENTER", "ZERG_HATCHERY");

    final         QuarkusSC2Transport transport = new QuarkusSC2Transport();
    private final EnemyWatch          enemy     = new EnemyWatch();
    private final Map<Long, float[]>  patches   = new LinkedHashMap<>();
    private final List<Map<String, Object>> listOrder = new ArrayList<>();
    private final Set<Long>           seen      = new java.util.HashSet<>();
    private       float[]             townHall;
    private volatile boolean          otherBase, over;

    static SC2Recording start(String race) {return start(race, "TorchesAIE_v4");}

    static SC2Recording start(String race, String map) {return start(race, map, "RANDOM");}

    static SC2Recording start(String race, String map, String opponent) {
        assumeTrue(QuarkusSC2Transport.isSC2Available(), "StarCraft II not installed — skipping live SC2 test");
        var recording = new SC2Recording();
        var transport = recording.transport;
        transport.executablePathOverride = Optional.ofNullable(System.getProperty("starcraft.sc2.executable-path"));
        transport.sc2Port                = Integer.getInteger("starcraft.sc2.port", 8168);
        transport.mapName                = map;
        transport.difficultyStr          = "VERY_EASY";
        transport.aiRaceStr              = opponent;
        transport.botRaceStr             = race;
        transport.connectRetryCount      = 600;
        transport.connectRetryIntervalMs = 500;
        transport.connect();
        transport.createGame();
        transport.joinGame();
        return recording;
    }

    /** Runs the game until the recorder ends it. */
    void run(SC2FrameCallback recorder) throws InterruptedException {
        String wanted = System.getProperty("starcraft.sc2.base", "");
        transport.runGameLoop(new SC2FrameCallback() {
            private int loop;

            @Override
            public void onGameStart(ResponseGameInfo info) {recorder.onGameStart(info);}

            @Override
            public void onStep(Observation obs) throws InterruptedException {
                var units = obs.getRaw().orElseThrow().getUnits();
                if (townHall == null) {
                    lookAround(units);
                    otherBase = townHall != null && !wanted.isEmpty() && wanted.equals("top") != isTop(townHall);
                    if (otherBase) {throw new InterruptedException("the other base");}
                }
                if (loop >= 22) {enemy.look(loop, units);}
                if (Boolean.getBoolean("starcraft.sc2.list-order")) {listOrder.add(listOrder(obs.getGameLoop()));}
                loop++;
                recorder.onStep(obs);
            }

            @Override
            public void onGameEnd(GameResult result) {
                recorder.onGameEnd(result);
                over = true;
            }
        });
        while (!transport.isRunning() && !over) {Thread.sleep(20);}
        while (transport.isRunning()) {Thread.sleep(50);}
        assumeTrue(!otherBase, "SC2 started on the other base, nothing recorded");
    }

    /**
     * What SC2 lists on this loop, in SC2's own order, which the unit set of the client library does not keep: our workers and the patches
     * of the base, and what is left in each patch. Same form as the recorders of the taken dock write it.
     */
    private Map<String, Object> listOrder(int gameLoop) throws InterruptedException {
        var order    = new ArrayList<Long>();
        var minerals = new LinkedHashMap<Long, Integer>();
        var everyUnit = new ArrayList<Long>();
        var firstSeen = new LinkedHashMap<Long, String>();
        for (var u : transport.requestObservation().getObservation().getRawData().getUnitsList()) {
            everyUnit.add(u.getTag());
            if (seen.add(u.getTag())) {firstSeen.put(u.getTag(), u.getUnitType() + " " + u.getAlliance() + " " + u.getPos().getX() + " " + u.getPos().getY());}
            if (patches.containsKey(u.getTag())) {
                minerals.put(u.getTag(), u.getMineralContents());
                order.add(u.getTag());
            } else if (u.getAlliance() == Raw.Alliance.Self && WORKERS.contains(u.getUnitType())) {order.add(u.getTag());}
        }
        var row = new LinkedHashMap<String, Object>();
        row.put("gameLoop", gameLoop);
        row.put("minerals", minerals);
        row.put("rawOrder", order);
        if (gameLoop < Integer.getInteger("starcraft.sc2.list-all-until", 0)) {
            row.put("everyUnit", everyUnit);
            if (!firstSeen.isEmpty()) {row.put("firstSeen", firstSeen);}
        }
        return row;
    }

    private void lookAround(Collection<Unit> units) {
        for (Unit u : units) {
            if (u.getAlliance() == Alliance.SELF && TOWN_HALLS.contains(u.getType().toString())) {townHall = at(u);}
        }
        if (townHall == null) {return;}
        for (Unit u : units) {
            float[] at = at(u);
            if (u.getType().toString().contains("MINERAL_FIELD") && Math.hypot(at[0] - townHall[0], at[1] - townHall[1]) < 15) {
                patches.put(u.getTag().getValue(), at);
            }
        }
    }

    private static boolean isTop(float[] townHall) {return townHall[1] > 104;}

    /** The unit's position. */
    private static float[] at(Unit u) {return new float[]{u.getPosition().getX(), u.getPosition().getY()};}

    /** The unit the first order aims at: SC2's own word for where a worker is going. Null without one. */
    static Long target(Unit u) {
        return u.getOrders().isEmpty() ? null : u.getOrders().get(0).getTargetedUnitTag().map(com.github.ocraft.s2client.protocol.unit.Tag::getValue).orElse(null);
    }

    /** Writes a recording into profiler/noenemy/, named after its "scenario" and the base. */
    Path write(Map<String, ?> output) throws IOException {
        if (!listOrder.isEmpty()) {
            output = new LinkedHashMap<String, Object>(output);
            ((Map<String, Object>) output).put("patchObservations", listOrder);
        }
        return ProfilerRecordingWriter.write(transport.removeOpponent, (String) output.get("scenario"), townHall,
                                             arrange(output, townHall, patches), enemy);
    }

    /** The facts first, the rows last; one base and its own patches, whatever the recorder has seen of the map. */
    static LinkedHashMap<String, Object> arrange(Map<String, ?> output, float[] townHall, Map<Long, float[]> patches) {
        var out = new LinkedHashMap<String, Object>();
        out.put("scenario", output.get("scenario"));
        out.put("map", output.containsKey("map") ? output.get("map") : "TorchesAIE_v4");
        output.forEach((k, v) -> {if (!BULKY.contains(k) && !k.equals("thPositions")) {out.putIfAbsent(k, v);}});
        out.remove("patchPositions");
        out.put("thPosition", townHall);
        out.put("patchPositions", patches);
        output.forEach((k, v) -> {if (BULKY.contains(k)) {out.put(k, v);}});
        return out;
    }

    /** Writes a baseline of calibration/, marked as recorded without an enemy. */
    void writeBaseline(Path file, String json) throws IOException {writeBaseline(file, json, transport.removeOpponent, enemy);}

    static void writeBaseline(Path file, String json, boolean opponentRemoved, EnemyWatch enemy) throws IOException {
        if (!opponentRemoved) {throw new IllegalStateException("removeOpponent is false — the recording is useless. Use -Psc2.");}
        if (enemy.alive() != null) {throw new IllegalStateException("a live enemy, the recording is useless: " + enemy.alive());}
        var        mapper = new ObjectMapper();
        ObjectNode marked = mapper.createObjectNode().put("opponentRemoved", true);
        marked.put("randomSeed", Integer.getInteger("starcraft.sc2.random-seed"));
        marked.set("enemySeen", mapper.valueToTree(enemy.types()));
        marked.set("enemyKilled", mapper.valueToTree(enemy.killed()));
        marked.setAll((ObjectNode) mapper.readTree(json));
        Files.createDirectories(file.getParent());
        Files.writeString(file, mapper.writerWithDefaultPrettyPrinter().writeValueAsString(marked));
    }
}
