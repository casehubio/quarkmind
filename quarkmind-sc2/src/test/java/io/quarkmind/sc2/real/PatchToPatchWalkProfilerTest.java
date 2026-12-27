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
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Refs #916, #900 — one worker alone walks from every mineral patch to every other one, on both bases. One trial per SC2 launch.
 *
 * <ul>
 * <li>{@code rest}: the probe is created where a lone worker docks at patch A, and sent to B</li>
 * <li>{@code sent}: the probe walks from the nexus to A and gets the order for B on the loop it arrives at the dock, as SC2 does
 *     when the dock is taken</li>
 * </ul>
 *
 * <p>SC2 chooses the base, so a launch takes the next missing pair of the base it finds itself on. A pair whose file exists is
 * not recorded again: a stopped run goes on where it was. A run cut short is not saved.
 *
 * <ul>
 * <li>{@code -Dwalks.launches=1} the most SC2 launches</li>
 * <li>{@code -Dwalks.parallel=1} SC2 processes at once, each with its own port from 8168 on</li>
 * <li>{@code -Dwalks.loops=250} loops recorded from the first order on</li>
 * </ul>
 */
@org.junit.jupiter.api.Tag("sc2")
class PatchToPatchWalkProfilerTest {

    /** Top base; the bottom base is the same with y mirrored to 208 - y. */
    private static final double[][] PATCHES = {{125, 165.5}, {131, 159.5}, {131, 161.5}, {126, 166.5}, {130, 164.5}, {129, 165.5}, {132, 160.5}, {131, 163.5}};
    /** Where the lone worker of debug-create-1w-* and walk-crossing-patch-1w-p1 came to rest at each patch. */
    private static final double[][] DOCKS   = {{124.92773, 164.65649}, {129.64355, 159.51172}, {129.64331, 161.08276}, {126.32227, 165.63721},
                                               {129.04004, 163.62695}, {128.36572, 164.65503}, {130.63037, 160.36060}, {129.74512, 162.72754}};
    /** 3 tiles from the nexus towards the minerals, where the other recorders create their probes. */
    private static final double[]   AT_NEXUS = {126.848, 161.367};
    private static final Path       DIR      = Path.of(System.getProperty("user.dir")).resolve("src/test/resources/profiler");

    private record Trial(boolean bottom, boolean sent, int from, int to) {
        String name() {return "p2p-" + (sent ? "sent" : "rest") + "-p" + from + "-p" + to + (bottom ? "-bot" : "-top");}

        Path file() {return DIR.resolve(name() + "-run1.json");}
    }

    private final Set<Trial>    missing  = new LinkedHashSet<>();
    private final AtomicInteger launches = new AtomicInteger();

    @Test
    void recordMissingPairs() throws Exception {
        assumeTrue(QuarkusSC2Transport.isSC2Available(), "StarCraft II not installed — skipping live SC2 test");
        int most = Integer.getInteger("walks.launches", 1), parallel = Integer.getInteger("walks.parallel", 1);
        for (int from = 0; from < PATCHES.length; from++) {
            for (int to = 0; to < PATCHES.length; to++) {
                for (boolean sent : new boolean[]{false, true}) {
                    for (boolean bottom : new boolean[]{false, true}) {
                        Trial t = new Trial(bottom, sent, from, to);
                        if (from != to && !Files.exists(t.file())) {missing.add(t);}
                    }
                }
            }
        }
        List<Future<?>> all = new ArrayList<>();
        try (var pool = Executors.newFixedThreadPool(parallel)) {
            for (int k = 0; k < parallel; k++) {
                int port = 8168 + 10 * k;
                all.add(pool.submit(() -> {
                    while (left() > 0 && launches.incrementAndGet() <= most) {
                        try {
                            launch(port);
                        } catch (RuntimeException e) {
                            System.out.printf("[P2P] launch on port %d failed: %s%n", port, e.getMessage());
                        }
                    }
                    return null;
                }));
            }
        }
        for (Future<?> f : all) {f.get();}
        System.out.printf("[P2P] %d pairs still missing%n", left());
        assertTrue(Files.isDirectory(DIR));
    }

    private int left() {synchronized (missing) {return missing.size();}}

    private Trial take(boolean bottom) {
        synchronized (missing) {
            Optional<Trial> next = missing.stream().filter(t -> t.bottom == bottom).findFirst();
            next.ifPresent(missing::remove);
            return next.orElse(null);
        }
    }

    private void launch(int port) throws Exception {
        int                 loops     = Integer.getInteger("walks.loops", 250);
        QuarkusSC2Transport transport = new QuarkusSC2Transport();
        transport.executablePathOverride = Optional.ofNullable(System.getProperty("starcraft.sc2.executable-path"));
        transport.sc2Port                = port;
        transport.mapName                = "TorchesAIE_v4";
        transport.difficultyStr          = "VERY_EASY";
        transport.aiRaceStr              = "RANDOM";
        transport.botRaceStr             = "PROTOSS";
        transport.connectRetryCount      = 240;
        transport.connectRetryIntervalMs = 500;
        try {
            transport.connect();
            transport.createGame();
            transport.joinGame();
        } catch (RuntimeException e) {
            transport.shutdown();   // else the next launch finds this SC2 on the port and cannot stop it
            throw e;
        }

        List<Map<String, Object>> rows    = new ArrayList<>();
        Map<Long, float[]>        patches = new LinkedHashMap<>();
        float[][]                 nexus   = {null};
        Trial[]                   trial   = {null};
        int[]                     loopRef = {0};
        int[]                     order   = {-1, -1};   // loops of the first and the second order

        transport.runGameLoop(new SC2FrameCallback() {
            @Override
            public void onGameStart(ResponseGameInfo info) {}

            @Override
            public void onStep(Observation obs) throws InterruptedException {
                var units = obs.getRaw().orElseThrow().getUnits();
                int loop  = loopRef[0]++;
                if (nexus[0] == null) {
                    for (Unit u : units) {if (u.getAlliance() == Alliance.SELF && u.getType() == Units.PROTOSS_NEXUS) {nexus[0] = at(u);}}
                    boolean bottom = nexus[0][1] < 104;
                    units.stream().filter(u -> u.getType().toString().contains("MINERAL_FIELD")).filter(u -> index(at(u), bottom) >= 0)
                         .forEach(u -> patches.put(u.getTag().getValue(), at(u)));
                    trial[0] = take(bottom);
                    if (trial[0] == null) {throw new InterruptedException("nothing missing on this base");}
                }
                Trial      t      = trial[0];
                List<Unit> probes = units.stream().filter(u -> u.getAlliance() == Alliance.SELF && u.getType() == Units.PROTOSS_PROBE).toList();
                if (loop == 22) {
                    var tags = SC2APIProtocol.Debug.DebugKillUnit.newBuilder();
                    probes.forEach(u -> tags.addTag(u.getTag().getValue()));
                    debug(transport, SC2APIProtocol.Debug.DebugCommand.newBuilder().setKillUnit(tags.build()).build());
                } else if (loop == 44) {
                    double[] p = t.sent ? AT_NEXUS : DOCKS[t.from];
                    debug(transport, SC2APIProtocol.Debug.DebugCommand.newBuilder().setCreateUnit(
                            SC2APIProtocol.Debug.DebugCreateUnit.newBuilder().setUnitType(84).setOwner(1).setQuantity(1)
                                    .setPos(SC2APIProtocol.Common.Point2D.newBuilder().setX((float) p[0])
                                                                         .setY((float) (t.bottom ? 208 - p[1] : p[1])).build()).build()).build());
                }
                if (loop < 46) {return;}
                if (probes.size() != 1) {throw new InterruptedException(probes.size() + " probes on the map");}
                Unit probe = probes.get(0);
                if (loop == 46) {
                    send(transport, probe, t.sent ? t.from : t.to, t.bottom);
                    order[0] = loop;
                } else if (t.sent && order[1] < 0 && docked(at(probe), t)) {
                    send(transport, probe, t.to, t.bottom);
                    order[1] = loop;
                }
                rows.add(row(loop, probe));
                if (rows.size() == loops) {throw new InterruptedException("Done recording");}
            }

            private void send(QuarkusSC2Transport to, Unit probe, int patch, boolean bottom) throws InterruptedException {
                long tag = patches.entrySet().stream().filter(e -> index(e.getValue(), bottom) == patch).findFirst().orElseThrow().getKey();
                to.sendActions(List.of(ResolvedCommand.targetUnit(probe.getTag(), Abilities.HARVEST_GATHER, tag)));
            }

            @Override
            public void onGameEnd(GameResult result) {}
        });
        for (int i = 0; i < 1500 && !transport.isRunning() && loopRef[0] == 0; i++) {Thread.sleep(20);}   // it may already be over
        while (transport.isRunning()) {Thread.sleep(50);}
        for (int i = 0; i < 200 && portOpen(port); i++) {Thread.sleep(100);}   // the next launch must not find this SC2

        Trial t = trial[0];
        if (t == null) {return;}
        if (rows.size() != loops || patches.size() != PATCHES.length || t.sent && order[1] < 0) {
            System.out.printf("[P2P] %s cut short: %d rows, %d patches, orders %d %d%n", t.name(), rows.size(), patches.size(), order[0], order[1]);
            synchronized (missing) {missing.add(t);}
            return;
        }
        var out = new LinkedHashMap<String, Object>();
        out.put("scenario", t.name());
        out.put("map", "TorchesAIE_v4");
        out.put("opponentRemoved", transport.removeOpponent);
        out.put("fromPatchIndex", t.from);
        out.put("targetPatchIndex", t.to);
        out.put("commandLoop", order[0]);
        out.put("secondOrderLoop", order[1]);
        out.put("thPosition", nexus[0]);
        out.put("patchPositions", patches);
        out.put("observations", rows);
        new com.fasterxml.jackson.databind.ObjectMapper().writeValue(t.file().toFile(), out);
        System.out.printf("[P2P] %s: %d rows, orders on loops %d %d%n", t.name(), rows.size(), order[0], order[1]);
    }

    /** Inside the outline of the patch it was sent to first: footprint plus 1536 fp, round corners. */
    private static boolean docked(float[] at, Trial t) {
        double[] p  = PATCHES[t.from];
        long     x  = Math.round(at[0] * 4096.0), y = Math.round((t.bottom ? 208 - (double) at[1] : at[1]) * 4096);
        long     dx = Math.max(0, Math.abs(x - Math.round(p[0] * 4096)) - 4096), dy = Math.max(0, Math.abs(y - Math.round(p[1] * 4096)) - 2048);
        return dx * dx + dy * dy <= 1536 * 1536;
    }

    private static int index(float[] at, boolean bottom) {
        for (int i = 0; i < PATCHES.length; i++) {
            if (PATCHES[i][0] == at[0] && PATCHES[i][1] == (bottom ? 208 - at[1] : at[1])) {return i;}
        }
        return -1;
    }

    private static Map<String, Object> row(int loop, Unit p) {
        var m = new LinkedHashMap<String, Object>();
        m.put("gameLoop", loop);
        m.put("tag", p.getTag().getValue());
        m.put("x", p.getPosition().getX());
        m.put("y", p.getPosition().getY());
        m.put("facing", p.getFacing());
        m.put("carrying", p.getBuffs().stream().anyMatch(b -> b.toString().contains("CARRY")));
        m.put("orderTargetTag", p.getOrders().isEmpty() ? null : p.getOrders().get(0).getTargetedUnitTag().map(Tag::getValue).orElse(null));
        return m;
    }

    private static float[] at(Unit u) {return new float[]{u.getPosition().getX(), u.getPosition().getY()};}

    private static boolean portOpen(int port) {
        try (var s = new java.net.Socket()) {
            s.connect(new java.net.InetSocketAddress("127.0.0.1", port), 200);
            return true;
        } catch (java.io.IOException e) {
            return false;
        }
    }

    private static void debug(QuarkusSC2Transport transport, SC2APIProtocol.Debug.DebugCommand command) throws InterruptedException {
        transport.sendDebug(SC2APIProtocol.Sc2Api.RequestDebug.newBuilder().addDebug(command).build());
    }
}
