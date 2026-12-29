package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;

/**
 * Workers sent on in one loop. One is handled after the other, and each sees where those before it were sent. In which order only SC2's unit list tells, where it was recorded, and SC2
 * does it both ways from the same places. So nothing is chosen here: the emulator's rules run through every order, and what comes out is which
 * patches are handed out, not to whom. Only when every order hands out the same patches can that be compared with SC2.
 */
final class SentOnTogether {

    static final int STAYS = -1;

    /** {@code sees}: the patches as this worker finds them when the given workers (tag to patch) have been sent on already. */
    record Arrival(long tag, Point2d at, int from, Function<Map<Long, Integer>, WorkerSimulation.PatchInfo[]> sees) {}

    /** The patches handed out, in rising order, one list for each different result. */
    static Set<String> patchesHandedOut(final List<Arrival> workers) {
        Set<String> results = new TreeSet<>();
        everyOrder(workers, Map.of(), results);
        return results;
    }

    /** Patches in rising order, as {@link #patchesHandedOut} writes them. */
    static String written(final java.util.Collection<Integer> patches) {
        return patches.stream().sorted().map(p -> p == STAYS ? "stay" : "P" + p).collect(java.util.stream.Collectors.joining("+"));
    }

    private static void everyOrder(final List<Arrival> left, final Map<Long, Integer> decided, final Set<String> results) {
        if (left.isEmpty()) {
            results.add(written(decided.values()));
            return;
        }
        for (Arrival next : left) {
            Map<Long, Integer> sentOn = new HashMap<>(decided);
            sentOn.values().removeIf(p -> p == STAYS);
            WorkerSimulation.ArrivalDecision decision = WorkerSimulation.evaluateArrival(next.at, next.from, next.sees.apply(sentOn));
            Map<Long, Integer>               then     = new HashMap<>(decided);
            then.put(next.tag, decision.leave() ? decision.targetPatchIndex() : STAYS);
            List<Arrival> others = new ArrayList<>(left);
            others.remove(next);
            everyOrder(others, then, results);
        }
    }

    private SentOnTogether() {}
}
