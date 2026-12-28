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
 * Every complete walk to a patch or home in the SC2 recordings, read from the rows. File names are not trusted.
 *
 * <p>A walk starts from rest or from the deposit point, and ends on the last loop before the
 * worker stands still or its cargo changes. Its order names one patch from the second loop on. Recordings without orders are used only when they
 * hold one worker, which goes to the patch it was sent to; with several, the destination is not on record.
 * A walk recorded twice loop for loop counts once, with the fewest workers it was seen with.
 */
final class RecordedWalks {

    static final int         HOME    = -1;
    static final int         MIRROR  = 208 * 4096;
    static final int[]       NEXUS   = {509952, 653312};
    /** TorchesAIE, top base, in fp12. The bottom base is the same with y mirrored to 208 - y. */
    static final int[][]     PATCHES = {{512000, 677888}, {536576, 653312}, {536576, 661504}, {516096, 681984},
                                        {532480, 673792}, {528384, 677888}, {540672, 657408}, {536576, 669696}};
    /** One-worker recordings whose file does not say where the worker was sent. It is the only patch it can have docked at. */
    private static final Map<String, Integer> SENT_TO = Map.of(
            "debug-create-1w", 0, "debug-create-1w-far", 7, "debug-create-1w-mid", 6, "mineral-1w-facing", 4, "walk-crossing-patch-1w-p1", 6);
    private static final Path DIR    = Path.of("src/test/resources/profiler");

    /**
     * @param patch   the patch walked to, or walked home from
     * @param at      SC2's position on every loop, the start first
     * @param workers the most workers on the map on any loop of the walk
     * @param firstPatch the patch the order names on the first loop. In 3 of 6199 recorded starts it is another one: SC2 sends
     *                   the worker on after one step, and that step heads for the first patch (aband-chain-q12, -q20, -q20b)
     */
    record Walk(String file, long tag, int firstLoop, boolean bottom, boolean home, int patch, int workers, int[][] at, int firstPatch) {
        Walk(String file, long tag, int firstLoop, boolean bottom, boolean home, int patch, int workers, int[][] at) {
            this(file, tag, firstLoop, bottom, home, patch, workers, at, patch);
        }

        String name() {return file + " worker " + tag + " loop " + firstLoop + (home ? " home from P" : " to P") + patch;}

        /** The emulator's worker with this walk's target, set up as WorkerSimulation does it. */
        SimulatedWorker worker() {return worker(patch);}

        SimulatedWorker workerOnFirstLoop() {return worker(firstPatch);}

        private SimulatedWorker worker(int patch) {
            SimulatedWorker w      = new SimulatedWorker("w", new io.quarkmind.domain.Point2d(0, 0), 0);
            int[]           target = home ? NEXUS : PATCHES[patch];
            w.targetPosition = new io.quarkmind.domain.Point2d(target[0] / 4096f, (bottom ? MIRROR - target[1] : target[1]) / 4096f);
            w.syncTargetFpFromPosition();
            if (home) {
                w.setOutline(WorkerSimulation.NEXUS_HW_FP, WorkerSimulation.NEXUS_HH_FP,
                             WorkerSimulation.WORKER_DEPOSIT_RADIUS_FP, WorkerSimulation.NEXUS_CHAMFER_FP);
            } else {
                w.setOutline(WorkerSimulation.PATCH_HW_FP, WorkerSimulation.PATCH_HH_FP, WorkerSimulation.ARRIVAL_OUTLINE_RADIUS_FP, 0);
            }
            List<int[]> boxes = new ArrayList<>();
            for (int i = 0; i < PATCHES.length; i++) {
                if (home || i != patch) {
                    boxes.add(new int[]{PATCHES[i][0], bottom ? MIRROR - PATCHES[i][1] : PATCHES[i][1],
                                        WorkerSimulation.PATCH_HW_FP, WorkerSimulation.PATCH_HH_FP});
                }
            }
            w.setObstacles(boxes.toArray(new int[0][]), home ? null : WorkerSimulation.townHall(NEXUS[0], bottom ? MIRROR - NEXUS[1] : NEXUS[1]));
            w.resetVelocity();
            return w;
        }
    }

    private record Row(int loop, int x, int y, boolean carrying, long order) {}

    static List<Walk> all() throws Exception {
        List<Path> files;
        try (Stream<Path> s = Files.list(DIR)) {
            files = s.filter(p -> p.toString().endsWith(".json") && !p.getFileName().toString().startsWith("em-")).sorted().toList();
        }
        return different(files, false);
    }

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
        return different(files.stream().sorted().toList(), true);
    }

    private static List<Walk> different(List<Path> files, boolean onlyWithoutEnemy) {
        List<Walk> found = new ArrayList<>(files.parallelStream().map(p -> read(p, onlyWithoutEnemy)).flatMap(List::stream).toList());
        found.sort(Comparator.comparingInt(Walk::workers).thenComparing(Walk::file).thenComparingLong(Walk::tag).thenComparingInt(Walk::firstLoop));
        Map<String, Walk> different = new java.util.LinkedHashMap<>();
        for (Walk w : found) {different.putIfAbsent(w.bottom + " " + w.home + w.patch + Arrays.deepToString(w.at), w);}
        return List.copyOf(different.values());
    }

    private static List<Walk> read(Path path, boolean onlyWithoutEnemy) {
        JsonNode root;
        try {
            root = new ObjectMapper().readTree(path.toFile());
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        if (onlyWithoutEnemy && !root.path("opponentRemoved").asBoolean()) {return List.of();}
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
        int        told = workers.size() == 1 && !orders ? root.path("targetPatchIndex").asInt(SENT_TO.getOrDefault(file, -1)) : -1;
        List<Walk> out  = new ArrayList<>();
        for (var worker : workers.entrySet()) {
            List<Row> r    = worker.getValue();
            int       from = -1;   // the patch the cargo came from
            for (int i = 0; i < r.size() - 1; ) {
                if (!startsAt(r, i)) {
                    i++;
                    continue;
                }
                int     j        = i + 1;
                boolean carrying = r.get(j).carrying;
                while (j + 1 < r.size() && r.get(j + 1).loop == r.get(j).loop + 1 && moved(r, j + 1) && r.get(j + 1).carrying == carrying) {j++;}
                boolean ended = j + 1 < r.size() && r.get(j + 1).loop == r.get(j).loop + 1;
                int     patch = -1;
                if (ended && carrying && !r.get(j + 1).carrying) {
                    patch = from;
                } else if (ended && !carrying) {
                    patch = goal(r.subList(i + 1, j + 1), orders, patchOf, told);
                    from  = patch;
                }
                int firstPatch = carrying || !orders ? patch : patchOf.getOrDefault(r.get(i + 1).order, -1);
                if (patch >= 0 && firstPatch >= 0 && j - i >= 8) {
                    int[][] at   = new int[j - i + 1][];
                    int     most = 0;
                    for (int k = i; k <= j; k++) {
                        at[k - i] = new int[]{r.get(k).x, r.get(k).y};
                        most      = Math.max(most, onMap.get(r.get(k).loop));
                    }
                    out.add(new Walk(file, worker.getKey(), r.get(i).loop, bottom, carrying, patch, most, at, firstPatch));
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

    /** The patch the order names on every loop after the first, or the one the only worker was sent to. -1 when there is no such patch. */
    private static int goal(List<Row> walk, boolean orders, Map<Long, Integer> patchOf, int told) {
        if (!orders) {return told;}
        long order = walk.get(walk.size() - 1).order;
        return walk.stream().skip(1).allMatch(q -> q.order == order) ? patchOf.getOrDefault(order, -1) : -1;
    }

    private static boolean moved(List<Row> r, int i) {return r.get(i).x != r.get(i - 1).x || r.get(i).y != r.get(i - 1).y;}

    private static int fp(JsonNode v) {return (int) Math.round(v.asDouble() * 4096);}

    private RecordedWalks() {}
}
