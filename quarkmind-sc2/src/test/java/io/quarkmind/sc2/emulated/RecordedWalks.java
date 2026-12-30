package io.quarkmind.sc2.emulated;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * Every walk to a patch or home in the SC2 recordings, read from the rows. File names are not trusted.
 *
 * <p>A walk starts from rest or from the deposit point, and ends on the last loop before the
 * worker stands still, its cargo changes or its order names another patch (from the second loop on), or where the recording breaks off.
 * The rest of the way after a new order is not here: {@code sent-on-walks.py} and {@link PathFinderTest} hold it. Recordings without orders are used only when they
 * hold one worker, which goes to the patch it was sent to; with several, the destination is not on record.
 * A walk recorded twice loop for loop counts once, with the fewest workers it was seen with; one cut off that begins as a longer one does not count.
 * A worker already under way on its first row, or on the first after a gap, is left out: where it set off is not on record.
 */
final class RecordedWalks {

    static final int         HOME    = -1;
    static final int         MIRROR  = 208 * 4096;
    /** TorchesAIE, top base, in fp12. The bottom base is the same with y mirrored to 208 - y. */
    static final int[][]     PATCHES = {{512000, 677888}, {536576, 653312}, {536576, 661504}, {516096, 681984},
                                        {532480, 673792}, {528384, 677888}, {540672, 657408}, {536576, 669696}};
    private static final Path DIR    = Path.of("src/test/resources/profiler");

    /**
     * @param patch   the patch walked to, or walked home from
     * @param at      SC2's position on every loop, the start first
     * @param workers the most workers on the map on any loop of the walk
     * @param firstPatch the patch the order names on the first loop. In 6 of 6910 recorded starts it is another one: SC2 sends
     *                   the worker on after one step, and that step heads for the first patch (aband-chain-q12, -q20, -q20b)
     * @param ended   false when the recording breaks off on the way: where SC2 stops is then not on record
     */
    record Walk(String file, long tag, int firstLoop, boolean bottom, boolean home, int patch, int workers, int[][] at, int firstPatch, boolean ended) {
        Walk(String file, long tag, int firstLoop, boolean bottom, boolean home, int patch, int workers, int[][] at) {
            this(file, tag, firstLoop, bottom, home, patch, workers, at, patch, true);
        }

        String name() {return file + " worker " + tag + " loop " + firstLoop + (home ? " home from P" : " to P") + patch;}

        /** The emulator's worker with this walk's target, set off by WorkerSimulation. */
        SimulatedWorker worker() {return worker(patch);}

        SimulatedWorker workerOnFirstLoop() {return worker(firstPatch);}

        private SimulatedWorker worker(int patch) {
            SimulatedWorker w = new SimulatedWorker("w", new io.quarkmind.domain.Point2d(0, 0), 0);
            GAME[bottom ? 1 : 0].setOff(w, home ? HOME : patch);
            return w;
        }
    }

    /** The emulator at the top and at the bottom base. It sets every replayed worker off itself: no copy here of where a walk leads and ends. */
    private static final WorkerSimulation[] GAME = {game(false), game(true)};

    private static WorkerSimulation game(boolean bottom) {
        WorkerSimulation sim = new WorkerSimulation();
        sim.setGeysers(TorchesAIE.geysers(bottom));
        sim.onTownHallCompleted("nexus", TorchesAIE.nexus(bottom), TorchesAIE.patches(bottom));
        sim.setTerrainGrid(TorchesAIE.terrain());
        return sim;
    }

    private record Row(int loop, int x, int y, boolean carrying, long order) {}

    /**
     * Only the recordings in which no enemy lived: the file itself says {@code "opponentRemoved": true}. A recording with a live enemy is no
     * evidence, at any loop (CLAUDE.md, first gotcha). Of {@code noenemy/} those that path-finder-recordings.txt lists, so that a recording
     * session that is still writing changes nothing.
     */
    static List<Walk> withoutEnemy() throws Exception {
        List<Path> files = new ArrayList<>();
        try (Stream<Path> s = Files.list(DIR)) {
            s.filter(p -> p.toString().endsWith(".json") && !p.getFileName().toString().startsWith("em-")).forEach(files::add);
        }
        Files.readAllLines(DIR.resolve("path-finder-recordings.txt")).stream().filter(l -> !l.isBlank() && !l.startsWith("#"))
             .forEach(l -> files.add(DIR.resolve(l.strip())));
        return different(files.stream().sorted().toList());
    }

    private static List<Walk> different(List<Path> files) {
        List<Walk> found = new ArrayList<>(files.parallelStream().map(p -> read(p)).flatMap(List::stream).toList());
        found.sort(Comparator.comparingInt(Walk::workers).thenComparing(Walk::file).thenComparingLong(Walk::tag).thenComparingInt(Walk::firstLoop));
        Map<String, Walk> different = new java.util.LinkedHashMap<>();
        for (Walk w : found) {different.putIfAbsent(w.bottom + " " + w.home + w.patch + Arrays.deepToString(w.at), w);}
        // One the end of a recording cut off counts only when no longer one begins the same way: it says nothing that one does not.
        Map<String, List<Walk>> sameStart = new HashMap<>();
        for (Walk w : different.values()) {sameStart.computeIfAbsent(start(w), k -> new ArrayList<>()).add(w);}
        return different.values().stream().filter(w -> w.ended || sameStart.get(start(w)).stream().noneMatch(
                o -> o.at.length > w.at.length && Arrays.deepEquals(Arrays.copyOf(o.at, w.at.length), w.at))).toList();
    }

    private static String start(Walk w) {return w.bottom + " " + w.home + w.patch + Arrays.deepToString(Arrays.copyOf(w.at, 9));}

    private static List<Walk> read(Path path) {
        JsonNode root;
        try {
            root = new ObjectMapper().readTree(path.toFile());
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        if (!root.path("opponentRemoved").asBoolean()) {return List.of();}
        JsonNode rows = root.get("observations");
        if (rows == null || rows.isEmpty() || !rows.get(0).has("carrying") || !rows.get(0).has("tag")) {return List.of();}
        String               file    = path.getFileName().toString().replaceAll("(-run1)?\\.json$", "");
        boolean              bottom  = rows.get(rows.size() / 2).get("y").asDouble() < 104;
        boolean              orders  = false;
        Map<Integer, Integer> onMap  = new HashMap<>();
        Map<Long, List<Row>> workers = new TreeMap<>();
        for (JsonNode o : rows) {
            long order = o.path("orderTargetTag").asLong();
            orders |= order != 0;
            int loop = o.get("gameLoop").asInt();
            onMap.merge(loop, 1, Integer::sum);
            workers.computeIfAbsent(o.get("tag").asLong(), t -> new ArrayList<>())
                   .add(new Row(loop, fp(o.get("x")), fp(o.get("y")), o.get("carrying").asBoolean(), order));
        }
        Map<Long, Integer> patchOf = new HashMap<>();
        if (root.has("patchPositions")) {
            root.get("patchPositions").fields().forEachRemaining(e -> {
                JsonNode v = e.getValue();
                int      x = fp(v.isArray() ? v.get(0) : v.get("x")), y = fp(v.isArray() ? v.get(1) : v.get("y"));
                for (int i = 0; i < PATCHES.length; i++) {
                    if (PATCHES[i][0] == x && PATCHES[i][1] == (bottom ? MIRROR - y : y)) {patchOf.put(Long.parseLong(e.getKey()), i);}
                }
            });
        }
        // Several workers and no orders: one sent on in mid-walk cannot be told from one that was not.
        if (!orders && workers.size() > 1) {return List.of();}
        int        told = workers.size() == 1 && !orders ? root.path("targetPatchIndex").asInt(-1) : -1;
        List<Walk> out  = new ArrayList<>();
        for (var worker : workers.entrySet()) {
            List<Row> r = worker.getValue();
            for (int i = 0; i < r.size() - 1; ) {
                if (!startsAt(r, i)) {
                    i++;
                    continue;
                }
                int     j        = i + 1;
                boolean carrying = r.get(j).carrying;
                while (j + 1 < r.size() && r.get(j + 1).loop == r.get(j).loop + 1 && moved(r, j + 1) && r.get(j + 1).carrying == carrying
                       && (carrying || j < i + 2 || r.get(j + 1).order == r.get(j).order)) {j++;}
                boolean ended = j + 1 < r.size() && r.get(j + 1).loop == r.get(j).loop + 1;
                int     patch = -1;
                if (!carrying) {
                    patch = orders ? patchOf.getOrDefault(r.get(j).order, -1) : told;
                } else if (!ended || !r.get(j + 1).carrying) {
                    patch = mined(r, i, orders, patchOf, told);
                }
                int firstPatch = carrying || !orders ? patch : patchOf.getOrDefault(r.get(i + 1).order, -1);
                if (patch >= 0 && firstPatch >= 0 && j - i >= 8) {
                    int[][] at   = new int[j - i + 1][];
                    int     most = 0;
                    for (int k = i; k <= j; k++) {
                        at[k - i] = new int[]{r.get(k).x, r.get(k).y};
                        most      = Math.max(most, onMap.get(r.get(k).loop));
                    }
                    out.add(new Walk(file, worker.getKey(), r.get(i).loop, bottom, carrying, patch, most, at, firstPatch, ended));
                }
                i = j;
            }
        }
        return out;
    }

    private static boolean startsAt(List<Row> r, int i) {
        if (r.get(i + 1).loop != r.get(i).loop + 1 || !moved(r, i + 1)) {return false;}
        if (i == 0) {
            // no row before it: a first step of one loop's acceleration shows that it stood still
            return VelocityBlend.lengthRounded(r.get(1).x - r.get(0).x, r.get(1).y - r.get(0).y) <= VelocityBlend.ACCEL;
        }
        // The cargo flag clears one loop after the worker lands on the deposit point, when it has already taken its first step out.
        return r.get(i).loop == r.get(i - 1).loop + 1 && (!moved(r, i) || r.get(i + 1).carrying != r.get(i).carrying);
    }

    /**
     * The patch the cargo on row i came from: the one the order named on the last loop without cargo. Not the one the worker walked to: SC2 can
     * have sent it on since, also without a step, when it stands at the next patch already (P3 to P0, P6 to P2). -1 when it is not on record.
     */
    private static int mined(List<Row> r, int i, boolean orders, Map<Long, Integer> patchOf, int told) {
        while (i >= 0 && r.get(i).carrying) {i--;}
        if (i < 0 || r.get(i + 1).loop != r.get(i).loop + 1) {return -1;}
        return orders ? patchOf.getOrDefault(r.get(i).order, -1) : told;
    }

    private static boolean moved(List<Row> r, int i) {return r.get(i).x != r.get(i - 1).x || r.get(i).y != r.get(i - 1).y;}

    private static int fp(JsonNode v) {return (int) Math.round(v.asDouble() * 4096);}

    private RecordedWalks() {}
}
