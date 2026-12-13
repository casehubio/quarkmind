package io.quarkmind.sc2.real;

import com.github.ocraft.s2client.protocol.data.Units;
import com.github.ocraft.s2client.protocol.observation.Observation;
import com.github.ocraft.s2client.protocol.response.ResponseGameInfo;
import com.github.ocraft.s2client.protocol.unit.Alliance;
import io.quarkmind.sc2.GameResult;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Refs #840 — asks SC2 for its own path distance (RequestQueryPathing) from given points to every
 * mineral patch of the start base. Nothing is ordered, created or removed; the query does not step
 * the game.
 *
 *   -Dpath.file=PATH   lines "x y" in the top base's frame (mirrored in y at the bottom base)
 *   -Dpath.name=NAME   output file stem
 *
 * For every point and patch the end points asked for are: the patch centre ("c"), the point where
 * the straight line from the start to the centre meets the 2x1 footprint grown by 0.4 ("l"), and
 * eight points round the footprint at 0.4 ("w","e","s","n" mid-faces and "sw","se","nw","ne"
 * corners, in the top base's frame). SC2 answers 0 when it has no path to a point.
 *
 * The same queries are also made once from each of the twelve starting probes, by unit tag and by
 * position, to show whether the unit's size changes the answer.
 *
 * The pathing request is sent through the transport's private send method by reflection, so that the
 * production transport does not need a method only this test uses.
 */
@Tag("sc2")
class PathingDistanceProfilerTest {

    private static final Set<Units> MINERAL_FIELDS = Set.of(
            Units.NEUTRAL_MINERAL_FIELD, Units.NEUTRAL_MINERAL_FIELD750,
            Units.NEUTRAL_RICH_MINERAL_FIELD, Units.NEUTRAL_RICH_MINERAL_FIELD750);

    private static final float  MIRROR_Y = 208f;
    private static final double GROW     = 0.4;
    private static final int    BATCH    = 1500;

    private record End(String kind, float x, float y) {}

    private record Ask(int point, int patch, String kind, float ex, float ey, SC2APIProtocol.Query.RequestQueryPathing q) {}

    @Test
    void recordPathingDistances() throws Exception {
        assumeTrue(QuarkusSC2Transport.isSC2Available(),
                   "StarCraft II not installed — skipping live SC2 test");

        String        name   = System.getProperty("path.name", "pathdist");
        List<float[]> points = new ArrayList<>();
        for (String line : java.nio.file.Files.readAllLines(java.nio.file.Path.of(System.getProperty("path.file")))) {
            String s = line.trim();
            if (s.isEmpty() || s.startsWith("#")) {continue;}
            String[] f = s.split("\\s+");
            points.add(new float[]{Float.parseFloat(f[0]), Float.parseFloat(f[1])});
        }
        assertFalse(points.isEmpty(), "points file has no points");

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

        var send = QuarkusSC2Transport.class.getDeclaredMethod(
                "sendSync", SC2APIProtocol.Sc2Api.Request.class, Duration.class);
        send.setAccessible(true);

        Map<Long, float[]>        patchPositions = new LinkedHashMap<>();
        List<Long>                basePatches    = new ArrayList<>();
        List<Map<String, Object>> fromPoints     = new ArrayList<>();
        List<Map<String, Object>> fromProbes     = new ArrayList<>();
        float[][]                 thPos          = {null};
        Exception[]               failure        = {null};

        transport.runGameLoop(new SC2FrameCallback() {
            int     loopCount;
            boolean bottom;

            @Override
            public void onGameStart(ResponseGameInfo info) {}

            private float my(float y) {return bottom ? MIRROR_Y - y : y;}

            /** End points for one patch, real map coordinates; names are in the top base's frame. */
            private List<End> ends(float sx, float sy, float[] c) {
                var    out = new ArrayList<End>();
                double hx  = 1.0 + GROW, hy = 0.5 + GROW;
                float  up  = bottom ? -1f : 1f;
                out.add(new End("c", c[0], c[1]));
                double ux = sx - c[0], uy = sy - c[1];
                double t  = Math.min(Math.abs(ux) < 1e-9 ? 1e9 : hx / Math.abs(ux), Math.abs(uy) < 1e-9 ? 1e9 : hy / Math.abs(uy));
                t = Math.min(t, 1.0);
                out.add(new End("l", (float) (c[0] + ux * t), (float) (c[1] + uy * t)));
                out.add(new End("w", (float) (c[0] - hx), c[1]));
                out.add(new End("e", (float) (c[0] + hx), c[1]));
                out.add(new End("s", c[0], (float) (c[1] - up * hy)));
                out.add(new End("n", c[0], (float) (c[1] + up * hy)));
                out.add(new End("sw", (float) (c[0] - hx), (float) (c[1] - up * hy)));
                out.add(new End("se", (float) (c[0] + hx), (float) (c[1] - up * hy)));
                out.add(new End("nw", (float) (c[0] - hx), (float) (c[1] + up * hy)));
                out.add(new End("ne", (float) (c[0] + hx), (float) (c[1] + up * hy)));
                return out;
            }

            private SC2APIProtocol.Common.Point2D pt(float x, float y) {
                return SC2APIProtocol.Common.Point2D.newBuilder().setX(x).setY(y).build();
            }

            private List<Float> ask(List<Ask> asks) throws Exception {
                var out = new ArrayList<Float>();
                for (int i = 0; i < asks.size(); i += BATCH) {
                    var rq = SC2APIProtocol.Query.RequestQuery.newBuilder();
                    for (Ask a : asks.subList(i, Math.min(asks.size(), i + BATCH))) {rq.addPathing(a.q());}
                    var resp = (SC2APIProtocol.Sc2Api.Response) send.invoke(
                            transport, SC2APIProtocol.Sc2Api.Request.newBuilder().setQuery(rq.build()).build(),
                            Duration.ofSeconds(60));
                    for (var p : resp.getQuery().getPathingList()) {out.add(p.getDistance());}
                }
                return out;
            }

            private void store(List<Ask> asks, List<Float> dist, List<Map<String, Object>> rows) {
                for (int i = 0; i < asks.size(); i++) {
                    Ask a = asks.get(i);
                    rows.get(a.point()).computeIfAbsent("p" + a.patch(), k -> new LinkedHashMap<String, Object>());
                    @SuppressWarnings("unchecked")
                    var m = (Map<String, Object>) rows.get(a.point()).get("p" + a.patch());
                    m.put(a.kind(), List.of(a.ex(), a.ey(), dist.get(i)));
                }
            }

            @Override
            public void onStep(Observation obs) throws InterruptedException {
                int loop = loopCount++;
                var raw  = obs.getRaw().orElseThrow();
                for (var u : raw.getUnits()) {
                    if (!(u.getType() instanceof Units type)) {continue;}
                    if (MINERAL_FIELDS.contains(type)) {
                        patchPositions.putIfAbsent(u.getTag().getValue(),
                                                   new float[]{u.getPosition().getX(), u.getPosition().getY()});
                    }
                    if (u.getAlliance() == Alliance.SELF && type == Units.PROTOSS_NEXUS && thPos[0] == null) {
                        thPos[0] = new float[]{u.getPosition().getX(), u.getPosition().getY()};
                    }
                }
                if (loop < 30) {return;}
                bottom = thPos[0][1] < 100;
                for (var e : patchPositions.entrySet()) {
                    if (Math.hypot(e.getValue()[0] - thPos[0][0], e.getValue()[1] - thPos[0][1]) < 15) {basePatches.add(e.getKey());}
                }
                basePatches.sort(java.util.Comparator.comparingDouble((Long t) -> Math.hypot(
                        patchPositions.get(t)[0] - thPos[0][0], patchPositions.get(t)[1] - thPos[0][1])).thenComparingLong(t -> t));
                try {
                    // From the given points.
                    var asks = new ArrayList<Ask>();
                    for (int i = 0; i < points.size(); i++) {
                        float sx = points.get(i)[0], sy = my(points.get(i)[1]);
                        var   m  = new LinkedHashMap<String, Object>();
                        m.put("x", points.get(i)[0]);
                        m.put("y", points.get(i)[1]);
                        fromPoints.add(m);
                        for (int p = 0; p < basePatches.size(); p++) {
                            for (End e : ends(sx, sy, patchPositions.get(basePatches.get(p)))) {
                                asks.add(new Ask(i, p, e.kind(), e.x(), my(e.y()),
                                                 SC2APIProtocol.Query.RequestQueryPathing.newBuilder()
                                                         .setStartPos(pt(sx, sy)).setEndPos(pt(e.x(), e.y())).build()));
                            }
                        }
                    }
                    store(asks, ask(asks), fromPoints);

                    // From the starting probes, by tag and by position.
                    for (boolean byTag : new boolean[]{true, false}) {
                        var rows = new ArrayList<Map<String, Object>>();
                        asks.clear();
                        int i = 0;
                        for (var u : raw.getUnits()) {
                            if (u.getAlliance() != Alliance.SELF || u.getType() != Units.PROTOSS_PROBE) {continue;}
                            float sx = u.getPosition().getX(), sy = u.getPosition().getY();
                            var   m  = new LinkedHashMap<String, Object>();
                            m.put("tag", u.getTag().getValue());
                            m.put("byTag", byTag);
                            m.put("radius", u.getRadius());
                            m.put("x", sx);
                            m.put("y", my(sy));
                            rows.add(m);
                            for (int p = 0; p < basePatches.size(); p++) {
                                for (End e : ends(sx, sy, patchPositions.get(basePatches.get(p)))) {
                                    var q = SC2APIProtocol.Query.RequestQueryPathing.newBuilder().setEndPos(pt(e.x(), e.y()));
                                    if (byTag) {q.setUnitTag(u.getTag().getValue());} else {q.setStartPos(pt(sx, sy));}
                                    asks.add(new Ask(i, p, e.kind(), e.x(), my(e.y()), q.build()));
                                }
                            }
                            i++;
                        }
                        store(asks, ask(asks), rows);
                        fromProbes.addAll(rows);
                    }
                } catch (Exception e) {
                    failure[0] = e;
                }
                throw new InterruptedException("Done recording");
            }

            @Override
            public void onGameEnd(GameResult result) {}
        });

        while (!transport.isRunning()) {Thread.sleep(50);}
        while (transport.isRunning()) {Thread.sleep(100);}
        if (failure[0] != null) {throw failure[0];}
        assertFalse(fromPoints.isEmpty(), "Should have path distances");

        var base = new LinkedHashMap<Long, float[]>();
        for (long t : basePatches) {base.put(t, patchPositions.get(t));}
        var out = new LinkedHashMap<String, Object>();
        out.put("scenario", name);
        out.put("map", "TorchesAIE_v4");
        out.put("thPosition", thPos[0]);
        out.put("patchPositions", base);
        out.put("patchOrder", basePatches);
        out.put("fromPoints", fromPoints);
        out.put("fromProbes", fromProbes);

        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        java.nio.file.Path outPath = java.nio.file.Path.of(System.getProperty("user.dir"))
                                                       .resolve("src/test/resources/profiler/" + name + "-"
                                                                + (thPos[0][1] < 100 ? "bot" : "top") + "-run1.json");
        java.nio.file.Files.createDirectories(outPath.getParent());
        mapper.writeValue(outPath.toFile(), out);
        System.out.printf("[Path-%s] %d points, %s base, written to %s%n", name, fromPoints.size(),
                          thPos[0][1] < 100 ? "bottom" : "top", outPath);
    }
}
