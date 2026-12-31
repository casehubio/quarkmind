package io.quarkmind.sc2.emulated;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A recorded game of SC2 and the same game played by the emulator. The emulator gets from the recording the state of every worker at the start, SC2's
 * order of the workers on every loop, and what somebody outside decides: a new worker, an order the recorder gives.
 */
final class RecordedGame {

    record Pos(int x, int y) {}

    /** What a row says of one worker; {@code patch} is the one its order names, -1 for none. */
    record Row(Pos at, boolean carrying, int patch) {}

    /** Where the emulator went wrong and was put right. {@code kind}: "walk", "patch", "stay or leave", "order one loop late", "who mines first", "cargo". */
    record Fault(String kind, int loop, String worker, String what) {}

    private static final int HARVEST = 46;   // loops from its begin to the cargo

    final TreeMap<Integer, Map<String, Row>> sc2 = new TreeMap<>();   // by loop, then by worker
    final Map<Integer, Map<String, Row>>     em  = new HashMap<>();
    final int                                start;                   // the loop whose rows the emulator is given; it plays from the next one on
    final List<String>                       fromOutside = new ArrayList<>();   // loop and worker: SC2 has an order that is no decision at a dock, so the recorder gave it

    private final Map<Integer, List<String>> order = new HashMap<>();   // SC2's, by loop
    private final boolean                    bottom;
    private       WorkerSimulation           sim;
    private       int                        now;

    RecordedGame(final String recording) throws IOException {this(new ObjectMapper().readTree(Path.of("src/test/resources/profiler/noenemy/" + recording + "-run1.json").toFile()));}

    RecordedGame(final JsonNode root) {
        assertThat(whyNot(root)).as("it can be played").isNull();
        bottom = root.get("thPosition").get(1).asDouble() < 104;
        read(root);
        boolean rest = sc2.firstEntry().getValue().values().stream().allMatch(r -> r.patch < 0 && !r.carrying);
        start = sc2.firstKey() + (rest ? 0 : 1);   // on the first row of a game under way no speed can be read
    }

    /** Why a recording cannot be played as a whole game, or null. */
    static String whyNot(final JsonNode root) {
        if (!root.path("opponentRemoved").asBoolean()) {return "a live enemy";}
        JsonNode rows = root.path("observations");
        if (rows.isEmpty() || !rows.get(0).has("x") || !rows.get(0).has("tag") || !rows.get(0).has("carrying")) {return "no rows of places and cargo";}
        Set<String>  workers = new HashSet<>();
        Set<Integer> loops   = new java.util.TreeSet<>();
        for (JsonNode o : rows) {
            workers.add(o.get("tag").asText());
            loops.add(o.get("gameLoop").asInt());
        }
        if (workers.size() < 8) {return "fewer than 8 workers";}
        Set<Integer> listed = new HashSet<>();
        for (JsonNode o : root.path("patchObservations")) {if (o.has("rawOrder")) {listed.add(o.get("gameLoop").asInt());}}
        if (listed.isEmpty()) {return "SC2's order of the workers is not in it";}
        if (loops.size() <= java.util.Collections.max(loops) - java.util.Collections.min(loops)) {return "loops are missing";}
        return listed.containsAll(loops) ? null : "SC2's order is missing on some loops";
    }

    private void read(final JsonNode root) {
        Map<Pos, Integer>  places  = new HashMap<>();
        Map<Long, Integer> patches = new HashMap<>();
        TorchesAIE.patches(bottom).forEach(p -> places.put(new Pos(fp(p.position().x()), fp(p.position().y())), places.size()));
        root.get("patchPositions").properties().forEach(p -> patches.put(Long.parseLong(p.getKey()), places.get(new Pos(fp(p.getValue().get(0)), fp(p.getValue().get(1))))));
        assertThat(patches.values()).as("the patches of the map").containsExactlyInAnyOrder(0, 1, 2, 3, 4, 5, 6, 7);
        for (JsonNode o : root.get("observations")) {
            sc2.computeIfAbsent(o.get("gameLoop").asInt(), l -> new TreeMap<>())
               .put(o.get("tag").asText(), new Row(new Pos(fp(o.get("x")), fp(o.get("y"))), o.get("carrying").asBoolean(), patches.getOrDefault(o.path("orderTargetTag").asLong(), -1)));
        }
        for (JsonNode list : root.get("patchObservations")) {
            order.put(list.get("gameLoop").asInt(), list.path("rawOrder").valueStream().map(JsonNode::asText).toList());
        }
    }

    private Row row(final int loop, final String worker) {
        Map<String, Row> rows = sc2.get(loop);
        return rows == null ? null : rows.get(worker);
    }

    private void begin() {
        List<String> tags = List.copyOf(sc2.get(start).keySet());
        sim = new WorkerSimulation();
        sim.setTerrainGrid(TorchesAIE.terrain());   // some corner points hang on the edge of the ground
        sim.setGeysers(TorchesAIE.geysers(bottom));
        sim.onTownHallCompleted("nexus", TorchesAIE.nexus(bottom), TorchesAIE.patches(bottom));
        sim.onInitialWorkers(tags, TorchesAIE.nexus(bottom), "nexus");
        workers().forEach(w -> takeOver(w, start));
        sim.turnOrder = all -> {
            List<String> turns = order.get(now);
            assertThat(turns).as("SC2's order has every worker").containsAll(all.stream().map(SimulatedWorker::tag).toList());
            all.sort(Comparator.comparingInt(w -> turns.indexOf(w.tag())));
        };
    }

    private List<SimulatedWorker> workers() {return List.copyOf(sim.allWorkers());}

    private List<MineralPatch> patches() {return sim.bases().get(0).patches();}

    private int patch(final SimulatedWorker w) {return patches().indexOf(w.assignedPatch);}

    /**
     * Gives a worker the state it has in SC2 after {@code loop}, read from the rows round it, also from those to come: they show who mines at a dock and
     * until when. What no row tells is left out: whether one on its way was sent on, and which patch was mined shortly before the first row.
     */
    private void takeOver(final SimulatedWorker w, final int loop) {
        String t    = w.tag();
        Row    row  = row(loop, t), last = row(loop - 1, t);
        int    from = loop, until = loop, end = loop + 1;   // it stands here from, until; the first loop with cargo or for another patch
        while (row(from - 1, t) != null && row(from - 1, t).at.equals(row.at)) {from--;}
        while (row(until + 1, t) != null && row(until + 1, t).at.equals(row.at)) {until++;}
        while (row(end, t) != null && row(end, t).carrying == row.carrying && row(end, t).patch == row.patch) {end++;}
        Row then = row(end, t);
        patches().forEach(p -> p.miners.remove(w));
        put(w, row.at);
        stand(w);
        w.rerouted         = false;
        w.waitingSinceLoop = 0;
        w.walkStartLoop    = 0;
        w.cargo            = row.carrying ? SimulatedWorker.MINERAL_CARGO : 0;
        int patch = row.carrying ? minedAt(t, loop) : row.patch >= 0 ? row.patch : row(loop + 1, t) == null ? -1 : row(loop + 1, t).patch;
        w.assignedPatch = patch < 0 ? null : patches().get(patch);
        w.task          = patch < 0 ? WorkerTask.IDLE : row.carrying ? WorkerTask.RETURNING_MINERALS : WorkerTask.MINING_MINERALS;
        if (patch < 0) {return;}
        sim.setOff(w, row.carrying ? -1 : patch);
        boolean there = w.gapToOutlineFp(row.at.x - w.targetXFp, row.at.y - w.targetYFp) == 0;
        if (!there || !row.carrying && row.patch < 0) {
            if (row.carrying && until > loop) {
                w.walkStartLoop = until + 1;   // it stands at the patch with its cargo
            } else if (last != null) {
                w.velXFp = row.at.x - last.at.x;
                w.velYFp = row.at.y - last.at.y;
            }
            return;
        }
        stand(w);
        w.landedLoop = from;
        if (row.carrying) {
            w.task         = WorkerTask.DEPOSITING_MINERALS;
            w.phaseEndLoop = loop + 1;
        } else if (then != null && then.carrying && end - HARVEST <= loop) {
            w.assignedPatch.miners.add(w);
            w.phaseEndLoop = end;
        } else if (then != null && !then.carrying && then.patch >= 0 && end == loop + 1 && from == loop) {
            order(w, then.patch, false, loop);
        } else {
            w.waitingSinceLoop = Math.max(1, from);
            w.landedLoop       = from + end * 1e-6;   // of two that wait since the first row the one mines first that has its cargo first
        }
    }

    /** The patch the cargo comes from; when the recording began on the way home the one it goes to next, which is the same (decision-facts.py, "next trip"). */
    private int minedAt(final String worker, final int loop) {
        for (int l = loop; row(l, worker) != null; l--) {if (row(l, worker).patch >= 0) {return row(l, worker).patch;}}
        for (int l = loop; row(l, worker) != null; l++) {if (row(l, worker).patch >= 0) {return row(l, worker).patch;}}
        return -1;
    }

    private static void stand(final SimulatedWorker w) {
        w.clearOutline();
        w.resetVelocity();
        w.setTarget(w.position());
    }

    private static void put(final SimulatedWorker w, final Pos at) {
        w.posXFp = at.x;
        w.posYFp = at.y;
        w.syncPositionFromFp();
    }

    private void step(final int loop) {
        now = loop;
        sim.preparePhysicsTick(loop);
        sim.stepOneLoop(loop);
    }

    /** From the start on alone: nothing is put right. For games in which nobody comes, goes or gets an order from outside. */
    RecordedGame play() {
        assertThat(sc2.values()).as("the same workers all the time").allMatch(row -> row.keySet().equals(sc2.get(start).keySet()));
        begin();
        for (int loop = start + 1; loop <= sc2.lastKey(); loop++) {
            step(loop);
            Map<String, Row> row = new HashMap<>();
            for (SimulatedWorker w : sim.allWorkers()) {row.put(w.tag(), new Row(new Pos(w.posXFp, w.posYFp), w.cargo > 0, patch(w)));}
            em.put(loop, row);
        }
        return this;
    }

    /**
     * From the start on, and whoever goes wrong is noted and put where SC2 has it, with SC2's step and SC2's order. So every loop is judged with all
     * others as SC2 had them up to the loop before. Two things cannot be put right afterwards: a landing, for the worker decides there, and which of two
     * that landed on one loop mines first, for that shows 46 loops later. Then the game is played again and put right in time.
     */
    List<Fault> playOn() {
        Set<String> known = new HashSet<>();
        while (true) {
            List<Fault> faults = new ArrayList<>();
            String      again  = playOn(known, faults);
            if (again == null) {return faults;}
            assertThat(known.add(again)).as("it is put right at the second go: " + again).isTrue();
        }
    }

    /** One go. {@code known}: "lands" or "mines first", the loop of the landing and the worker, from the goes before. Gives the next of these, or null at the end. */
    private String playOn(final Set<String> known, final List<Fault> faults) {
        begin();
        fromOutside.clear();
        Map<String, Integer> sent    = new HashMap<>();   // by worker: the loop its walk or its stand began, one before the row that shows it
        Set<String>          bad     = new HashSet<>();   // walks with a fault, one is noted for each; and those taken over on the way, which are not judged
        Set<String>          outside = new HashSet<>();   // workers that get an order from the recorder on the next loop
        for (SimulatedWorker w : workers()) {
            sent.put(w.tag(), start);
            if (w.velXFp != 0 || w.velYFp != 0) {bad.add(start + w.tag());}
        }
        for (int loop = start + 1; loop <= sc2.lastKey(); loop++) {
            int                  l     = loop;
            Map<String, Row>     here  = sc2.get(loop), before = sc2.get(loop - 1), after = sc2.getOrDefault(loop + 1, here);
            Map<String, Boolean> lands = new HashMap<>();
            Map<String, Integer> own   = new HashMap<>();
            workers().stream().map(SimulatedWorker::tag).filter(t -> !here.containsKey(t)).forEach(sim::onWorkerDied);
            for (SimulatedWorker w : workers()) {
                Row row = here.get(w.tag()), last = before.get(w.tag());
                if (row.patch != last.patch || row.carrying != last.carrying) {sent.put(w.tag(), loop - 1);}
                if (outside.contains(w.tag())) {w.task = WorkerTask.IDLE;}
                own.put(w.tag(), patch(w));
                if (w.task == WorkerTask.IDLE || w.outlineHwFp == 0 || w.walkStartLoop > loop) {continue;}   // it stands; the last: at the patch it was just sent to
                lands.put(w.tag(), w.gapToOutlineFp(row.at.x - w.targetXFp, row.at.y - w.targetYFp) == 0);
                if (!known.contains("lands " + loop + " " + w.tag())) {continue;}
                if (bad.add(sent.get(w.tag()) + w.tag())) {faults.add(walk(w, loop, sent, row));}
                if (lands.get(w.tag())) {put(w, row.at);} else {w.walkStartLoop = loop + 1;}
            }
            step(loop);
            for (SimulatedWorker w : workers()) {
                String again = "mines first " + (int) w.landedLoop + " " + w.tag();
                if (w.task != WorkerTask.IDLE && here.get(w.tag()).carrying && w.cargo == 0 && !known.contains(again)) {return again;}
            }
            for (SimulatedWorker w : workers()) {
                String t    = w.tag();
                Row    row  = here.get(t), next = after.getOrDefault(t, row);
                if (w.task == WorkerTask.IDLE) {   // nothing to judge: it has no order, or one from outside
                    boolean moves = outside.remove(t);
                    takeOver(w, loop);
                    if (moves) {
                        fromOutside.add("loop " + loop + " | " + t);
                        bad.add(sent.get(t) + t);
                    }
                    continue;
                }
                boolean landed = w.landedLoop == loop && w.task == WorkerTask.MINING_MINERALS || w.task == WorkerTask.DEPOSITING_MINERALS;
                boolean equal  = row.at.equals(new Pos(w.posXFp, w.posYFp));
                if (lands.containsKey(t) && (landed != lands.get(t) || landed && !equal)) {return "lands " + loop + " " + t;}
                if (row.carrying != w.cargo > 0) {
                    faults.add(new Fault("cargo", loop, t, row.carrying ? "SC2 has it, the emulator not" : "the emulator has it, SC2 not"));
                    takeOver(w, loop);
                    continue;
                }
                if (!equal) {
                    if (!lands.containsKey(t)) {
                        faults.add(new Fault("stands", loop, t, "SC2 " + row + " EM " + w.posXFp + " " + w.posYFp));
                        takeOver(w, loop);
                        continue;
                    }
                    if (bad.add(sent.get(t) + t)) {faults.add(walk(w, loop, sent, row));}
                    put(w, row.at);
                    w.velXFp = row.at.x - before.get(t).at.x;
                    w.velYFp = row.at.y - before.get(t).at.y;
                }
                if (loop == sc2.lastKey()) {continue;}   // what SC2 decided here no row shows
                if (!row.carrying && !next.carrying && next.patch != patch(w)) {
                    if (next.patch >= 0 && (int) w.landedLoop >= loop - 1) {decided(w, loop, own.get(t), next.patch, faults);} else {outside.add(t);}
                } else if (known.contains("mines first " + loop + " " + t)) {
                    faults.add(new Fault("who mines first", loop, t, "at P" + next.patch));
                    w.landedLoop -= .5;
                }
            }
            for (String t : here.keySet()) {
                if (before.containsKey(t)) {continue;}
                sim.onWorkerProduced(t, TorchesAIE.nexus(bottom));
                workers().stream().filter(w -> w.tag().equals(t)).forEach(w -> takeOver(w, l));
                sent.put(t, loop);
                bad.add(loop + t);   // its first walk is not judged: how a new worker sets off is not known (#900, #940)
            }
        }
        return null;
    }

    private Fault walk(final SimulatedWorker w, final int loop, final Map<String, Integer> sent, final Row row) {
        return new Fault("walk", loop, w.tag(), "from loop " + sent.get(w.tag()) + (row.patch < 0 ? " home" : " to P" + row.patch));
    }

    /** SC2 sent the worker to another patch than the emulator or left it where it is. Its order one loop late is one fault, not two. */
    private void decided(final SimulatedWorker w, final int loop, final int own, final int to, final List<Fault> faults) {
        String from = "from P" + own + ", ", em = "EM P" + patch(w);
        Fault  held = faults.stream().filter(f -> f.kind.equals("stay or leave") && f.loop == loop - 1 && f.worker.equals(w.tag())).findFirst().orElse(null);
        if (to == own) {
            faults.add(new Fault("stay or leave", loop, w.tag(), from + em + ", SC2 stays"));
        } else if (held != null) {
            String before = held.what.substring(from.length(), held.what.indexOf(", SC2"));
            faults.set(faults.indexOf(held), new Fault("order one loop late", loop - 1, w.tag(), from + "to P" + to));
            if (!before.equals("EM P" + to)) {faults.add(new Fault("patch", loop - 1, w.tag(), from + before + ", SC2 P" + to));}
        } else {
            faults.add(new Fault(patch(w) == own ? "stay or leave" : "patch", loop, w.tag(), from + em + ", SC2 P" + to));
        }
        order(w, to, to == own, loop);
    }

    /** What SC2 decided for a worker at a dock: it waits there, or it is sent on to that patch. */
    private void order(final SimulatedWorker w, final int to, final boolean stays, final int loop) {
        patches().forEach(p -> p.miners.remove(w));
        w.assignedPatch    = patches().get(to);
        w.rerouted         = !stays;
        w.waitingSinceLoop = stays ? loop : 0;
        w.walkStartLoop    = 0;
        stand(w);
        if (stays) {return;}
        sim.setOff(w, to);
        if (w.gapToOutlineFp(w.posXFp - w.targetXFp, w.posYFp - w.targetYFp) == 0) {w.walkStartLoop = loop + 2;}
    }

    /** The place of every worker on every loop after the start, and of the first loop that differs every worker that does. The cargo is compared up to that loop. */
    String firstDifference() {
        int                  last  = sc2.lastKey(), workers = sc2.get(start).size(), same = 0, cargo = 0;
        Map<String, Integer> wrong = new TreeMap<>();   // by worker: its first loop that differs
        for (int loop = start + 1; loop <= last; loop++) {
            for (var w : sc2.get(loop).entrySet()) {
                Row own = em.get(loop).get(w.getKey());
                if (own.at.equals(w.getValue().at)) {same++;} else {wrong.putIfAbsent(w.getKey(), loop);}
                if (wrong.isEmpty() && own.carrying != w.getValue().carrying) {cargo++;}
            }
        }
        int          at  = wrong.values().stream().mapToInt(l -> l).min().orElse(0);
        List<String> who = wrong.keySet().stream().filter(t -> wrong.get(t) == at).map(t -> t + " SC2 " + sc2.get(at).get(t) + " EM " + em.get(at).get(t)).toList();
        return "loops %d to %d: %d of %d workers exact, %d of %d places; %s; cargo: %d differ".formatted(start + 1, last, workers - wrong.size(), workers,
                same, (last - start) * workers, at == 0 ? "none differs" : "first on loop " + at + ": " + String.join(", ", who), cargo);
    }

    private static int fp(final JsonNode v) {return (int) Math.round(v.asDouble() * 4096);}

    private static int fp(final double v) {return (int) Math.round(v * 4096);}
}
