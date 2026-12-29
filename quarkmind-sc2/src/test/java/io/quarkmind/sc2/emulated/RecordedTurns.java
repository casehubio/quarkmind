package io.quarkmind.sc2.emulated;

import com.fasterxml.jackson.databind.JsonNode;
import io.quarkmind.domain.Point2d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * A recording as each worker sees it at its turn. SC2 handles its units one after another, on every loop in a new order, which it shows as the
 * order of its unit list ({@code rawOrder}, physics doc §1b). A worker sees those handled before it as the row of this loop has them, with the
 * orders the next row shows, and those handled after it as they were one loop earlier. Where the order was not recorded nothing is chosen:
 * every order that matters is tried, and only when all lead to one decision can it be compared with SC2.
 */
final class RecordedTurns {

    static final int STAYS = -1;

    private static final int HARVEST          = 46;   // from the landing to the cargo
    private static final int MOST_CASES       = 100_000;
    private static final double SHORT         = 1.5;   // no recorded number: how long is open, but it is worth waiting for

    /** One way it can go: the patch it is sent to or {@link #STAYS}, and the patches as it saw them. */
    record Way(int to, WorkerSimulation.PatchInfo[] seen) {}

    private enum Doing {MINES, WAITS, IS_SENT, HAS_FINISHED, NOTHING}

    /** What another worker does at a patch, as seen from one turn. {@code left}: loops until its cargo shows, NaN when no row tells. */
    private record Seen(Doing doing, int patch, double left) {
        static final Seen NOTHING = new Seen(Doing.NOTHING, -1, 0);

        /** Whether it makes a difference to anybody that it is seen so and not otherwise. */
        boolean differsFrom(final Seen other) {
            return doing != other.doing || patch != other.patch || left <= WorkerSimulation.WORTH_WAITING_LOOPS != other.left <= WorkerSimulation.WORTH_WAITING_LOOPS;
        }

        /** Where no row tells how long it still mines it may be short or long. Only the shortest at a patch counts, so one open question for each will do. */
        List<Seen> possible(final Set<Integer> open) {
            if (!Double.isNaN(left)) {return List.of(this);}
            Seen isLong = new Seen(doing, patch, HARVEST);
            return open.contains(patch) ? List.of(isLong) : List.of(new Seen(doing, patch, SHORT), isLong);
        }
    }

    private final List<Integer>                        loops;
    private final List<Map<Long, ArrivalDecisionTest.WS>> rows;
    private final List<Long>                           patches;
    private final Point2d[]                            centres;
    private final Map<Integer, Map<Long, Integer>>     order = new HashMap<>();
    private final Map<Long, TreeSet<Integer>>          cargo = new HashMap<>();   // the index of every first row with cargo
    private final Map<Long, TreeSet<Integer>>          saidByTheRecorder = new HashMap<>();   // the loops of the cargo of those that landed at a free patch
    private final Map<Long, Integer>                   reckoned          = new HashMap<>();   // the loop of the cargo that comes after the last row

    RecordedTurns(final JsonNode recording, final List<Integer> loops, final List<Map<Long, ArrivalDecisionTest.WS>> rows, final List<Long> patches, final Point2d[] centres) {
        this.loops   = loops;
        this.rows    = rows;
        this.patches = patches;
        this.centres = centres;
        for (JsonNode list : recording.path("patchObservations")) {
            if (!list.has("rawOrder")) {continue;}
            Map<Long, Integer> places = new HashMap<>();
            for (JsonNode tag : list.get("rawOrder")) {places.put(tag.asLong(), places.size());}
            order.put(list.get("gameLoop").asInt(), places);
        }
        for (JsonNode trial : recording.path("trials")) {
            landedAtAFreePatch(trial.path("keeperTag"), trial.path("keeperArrive"));
            for (JsonNode holder : trial.path("holders")) {landedAtAFreePatch(holder.path("tag"), holder.path("arriveLoop"));}
        }
        for (int i = 0; i < rows.size(); i++) {
            for (var w : rows.get(i).entrySet()) {
                ArrivalDecisionTest.WS before = i == 0 ? null : rows.get(i - 1).get(w.getKey());
                if (w.getValue().carrying() && (before == null || !before.carrying())) {cargo.computeIfAbsent(w.getKey(), k -> new TreeSet<>()).add(i);}
            }
        }
        reckonTheLastCargos();
    }

    private void landedAtAFreePatch(final JsonNode worker, final JsonNode loop) {
        if (loop.asInt(-1) >= 0) {saidByTheRecorder.computeIfAbsent(worker.asLong(), k -> new TreeSet<>()).add(loop.asInt() + HARVEST);}
    }

    /**
     * What the emulator does with a worker that has landed at a taken patch on this row: one way when the order is recorded or does not matter,
     * else each that some order leads to.
     *
     * @param total       the workers that belong to each patch, without this one
     * @param minedLately whether each patch was mined in the last loops
     */
    List<Way> ways(final int row, final long worker, final int from, final int[] total, final boolean[] minedLately) {
        Map<Long, Integer> places    = order.getOrDefault(loops.get(row), Map.of());
        List<Seen>         seen      = new ArrayList<>();
        List<List<Seen>>   undecided = new ArrayList<>();
        Set<Integer>       open      = new HashSet<>();   // patches of which it is open how long their miner needs
        for (long other : rows.get(row).keySet()) {
            if (other == worker) {continue;}
            boolean    listed = places.containsKey(other) && places.containsKey(worker);
            List<Seen> can    = new ArrayList<>();
            for (boolean handledBefore : listed ? new boolean[]{places.get(other) < places.get(worker)} : new boolean[]{true, false}) {
                for (Seen one : seen(other, row, handledBefore).possible(open)) {
                    if (can.stream().allMatch(one::differsFrom)) {can.add(one);}
                }
            }
            if (walksSinceTheFirstRow(other, row)) {can.add(new Seen(Doing.IS_SENT, patches.indexOf(rows.get(0).get(other).target()), 0));}
            can.stream().filter(s -> s.left == SHORT).forEach(s -> open.add(s.patch));
            if (can.size() == 1) {seen.add(can.get(0));} else {undecided.add(can);}
        }
        int all = undecided.stream().mapToInt(List::size).reduce(1, Math::multiplyExact);
        if (all > MOST_CASES) {throw new IllegalStateException(all + " cases to try, loop " + loops.get(row));}
        Map<Integer, Way> ways = new java.util.TreeMap<>();
        for (int c = 0; c < all; c++) {
            List<Seen> others = new ArrayList<>(seen);
            int        rest   = c;
            for (List<Seen> can : undecided) {
                others.add(can.get(rest % can.size()));
                rest /= can.size();
            }
            WorkerSimulation.PatchInfo[]     infos    = infos(others, total, minedLately);
            ArrivalDecisionTest.WS           at       = rows.get(row).get(worker);
            WorkerSimulation.ArrivalDecision decision = WorkerSimulation.evaluateArrival(new Point2d(at.x(), at.y()), from, infos);
            int                              to       = decision.leave() ? decision.targetPatchIndex() : STAYS;
            ways.putIfAbsent(to, new Way(to, infos));
        }
        return List.copyOf(ways.values());
    }

    /**
     * Another worker at the turn of one that has landed on this row. Handled before it: as this row has it, with the order the next one shows.
     * Handled after it: both one row earlier. Where the row beside this one is missing, this one serves for it.
     */
    private Seen seen(final long worker, final int row, final boolean handledBefore) {
        int now = handledBefore ? row : row - 1, told = now + 1;
        if (now < 0 || told >= rows.size() || loops.get(told) != loops.get(now) + 1) {now = told = row;}
        ArrivalDecisionTest.WS is = rows.get(now).get(worker), gets = rows.get(told).get(worker);
        if (is == null || gets == null) {return Seen.NOTHING;}
        int     at    = is.target() == null ? -1 : patches.indexOf(is.target());
        double  left  = loopsToTheCargo(worker, now);
        if (at >= 0 && !is.carrying() && left == 1) {return new Seen(Doing.HAS_FINISHED, at, 0);}   // SC2 shows the cargo one loop after the harvest is over
        if (at >= 0 && is.atDock() && Objects.equals(is.target(), gets.target()) && !justSentWhereItStands(worker, now)) {
            return left > HARVEST ? new Seen(Doing.WAITS, at, 0) : new Seen(Doing.MINES, at, left);
        }
        int to = gets.target() == null ? -1 : patches.indexOf(gets.target());
        return to >= 0 && !gets.carrying() && gets.retargeted() ? new Seen(Doing.IS_SENT, to, 0) : Seen.NOTHING;
    }

    /**
     * On its way to a patch when the recording begins, in the middle of a game, and still on that walk. Whether it comes from the nexus or was sent
     * on from another patch is not in the recording, and only one that was sent on counts at the patch it goes to.
     */
    private boolean walksSinceTheFirstRow(final long worker, final int row) {
        if (loops.get(0) == 0) {return false;}   // the start of the game: nobody was sent on yet
        for (int i = 0; i <= row; i++) {
            ArrivalDecisionTest.WS first = rows.get(0).get(worker), is = rows.get(i).get(worker);
            if (first == null || is == null || is.carrying() || is.atDock() || !patches.contains(first.target()) || !Objects.equals(is.target(), first.target())) {return false;}
        }
        return true;
    }

    /**
     * After how many loops the worker has its cargo; NaN when the recording does not tell. It shows on a row, or, where rows are missing, the
     * recorder has written when the one that mines had landed.
     */
    double loopsToTheCargo(final long worker, final int row) {
        int     now   = loops.get(row);
        Integer shows = cargo.getOrDefault(worker, new TreeSet<>()).higher(row);
        if (shows != null && loops.get(shows) == loops.get(shows - 1) + 1) {return loops.get(shows) - now;}
        Integer said = saidByTheRecorder.getOrDefault(worker, new TreeSet<>()).higher(now);
        if (said != null && said - now <= HARVEST) {return said - now;}
        return stillThereAtTheEnd(worker, row) && reckoned.containsKey(worker) ? reckoned.get(worker) - now : Double.NaN;
    }

    private boolean stillThereAtTheEnd(final long worker, final int row) {
        ArrivalDecisionTest.WS now = rows.get(row).get(worker), last = rows.get(rows.size() - 1).get(worker);
        return cargo.getOrDefault(worker, new TreeSet<>()).higher(row) == null && last != null && Objects.equals(now.target(), last.target());
    }

    /**
     * Who stands at a patch when the recording ends has its cargo 46 loops after it was there, or after the last cargo at that patch, whichever
     * is later, and first come is first served. That is SC2's rule, held by {@code decision-facts.py} ("next harvest", "first come").
     */
    private void reckonTheLastCargos() {
        int last = rows.size() - 1;
        if (loops.get(last) - loops.get(0) != last) {return;}   // rows are missing
        Map<Long, Integer> there     = new HashMap<>(), lastCargo = new HashMap<>();
        for (int i = 0; i <= last; i++) {
            for (var w : rows.get(i).entrySet()) {
                long                   tag = w.getKey();
                ArrivalDecisionTest.WS is  = w.getValue(), was = i == 0 ? null : rows.get(i - 1).get(tag);
                if (was != null && is.carrying() && !was.carrying() && was.target() != null) {lastCargo.put(was.target(), loops.get(i));}
                if (!is.atDock()) {there.remove(tag);}
                else if (was == null || !was.atDock() || !Objects.equals(was.target(), is.target())) {
                    there.put(tag, i == 0 ? Integer.MIN_VALUE : loops.get(i) + (justSentWhereItStands(tag, i) ? 1 : 0));
                }
            }
        }
        for (long patch : patches) {
            List<Long> queue = there.keySet().stream().filter(t -> rows.get(last).get(t) != null && Objects.equals(rows.get(last).get(t).target(), patch))
                                    .sorted(java.util.Comparator.comparing(there::get)).toList();
            if (queue.isEmpty() || there.get(queue.get(0)) == Integer.MIN_VALUE) {continue;}   // there from the first row on: nobody knows since when
            int free = lastCargo.getOrDefault(patch, Integer.MIN_VALUE);
            for (long tag : queue) {
                free = Math.max(there.get(tag), free) + HARVEST;
                if (free <= loops.get(last)) {throw new IllegalStateException("the cargo should have shown on loop " + free);}
                reckoned.put(tag, free);
            }
        }
    }

    /**
     * Whether the worker is at its patch from this row on. One that was sent on to a patch where it stood already is there one loop after its order.
     * Who stands there on the first row landed at some time before, and what it decided then is not in the recording.
     */
    boolean landsOn(final int row, final long worker) {
        if (row == 0) {return false;}
        ArrivalDecisionTest.WS is = rows.get(row).get(worker), was = rows.get(row - 1).get(worker);
        if (!is.atDock() || justSentWhereItStands(worker, row)) {return false;}
        return was == null || !was.atDock() || !Objects.equals(was.target(), is.target()) || justSentWhereItStands(worker, row - 1);
    }

    /** Sent on to a patch at which it stands already: it takes one loop until it is there. */
    private boolean justSentWhereItStands(final long worker, final int row) {
        ArrivalDecisionTest.WS was = row == 0 ? null : rows.get(row - 1).get(worker), is = rows.get(row).get(worker);
        return was != null && is.retargeted() && !Objects.equals(was.target(), is.target()) && was.x() == is.x() && was.y() == is.y();   // one step into it is a walk
    }

    private WorkerSimulation.PatchInfo[] infos(final List<Seen> others, final int[] total, final boolean[] minedLately) {
        WorkerSimulation.PatchInfo[] infos = new WorkerSimulation.PatchInfo[patches.size()];
        for (int p = 0; p < infos.length; p++) {
            int     atDock   = 0, sent = 0;
            double  left     = Double.NaN;
            boolean mines    = false, finished = false;
            for (Seen other : others) {
                if (other.patch != p) {continue;}
                switch (other.doing) {
                    case MINES -> {
                        atDock++;
                        mines = true;
                        if (!(left <= other.left) && !Double.isNaN(other.left)) {left = other.left;}
                    }
                    case WAITS -> atDock++;
                    case IS_SENT -> sent++;
                    case HAS_FINISHED -> finished = true;
                    case NOTHING -> {}
                }
            }
            infos[p] = new WorkerSimulation.PatchInfo(SC2Fixed.fromFloat(centres[p].x()), SC2Fixed.fromFloat(centres[p].y()), false, atDock,
                                                      mines ? left : 0, sent, total[p], minedLately[p] || finished);
        }
        return infos;
    }
}
