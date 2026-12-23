package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Walks every uninterrupted leg of the debug-create-1w-p0..p7 recordings and compares it with SC2.
 *
 * <p>Resource line: patch, out|back, start x y (fp), target centre x y (tiles), neighbour count, neighbour
 * centres (tiles), loop count, then SC2's displacement per loop (fp).
 */
class RecordedLegReplayTest {

    /** Legs whose loop count does not match SC2 yet. Remove entries as causes are found; never add one. */
    private static final List<String> KNOWN_LOOP_MISMATCHES = List.of();

    private record Leg(String name, int startX, int startY, float targetX, float targetY, int[][] boxes, int[][] sc2) {}

    @Test
    void freeRunLoopCounts() throws Exception {
        List<String> mismatches = new ArrayList<>();
        int exactDocks = 0;
        for (Leg leg : legs()) {
            SimulatedWorker w     = worker(leg);
            int             loops = 1;
            while (!w.moveOneLoop() && loops < 200) {loops++;}
            if (loops != leg.sc2.length) {
                mismatches.add("%s: %+d".formatted(leg.name, loops - leg.sc2.length));
            }
            int x = leg.startX, y = leg.startY;
            for (int[] d : leg.sc2) {
                x += d[0];
                y += d[1];
            }
            if (w.posXFp == x && w.posYFp == y) {exactDocks++;}
        }
        assertEquals(KNOWN_LOOP_MISMATCHES, mismatches);
        assertEquals(60, exactDocks, "docks matching SC2 to the last bit, of 60");
    }

    /** One loop at a time from SC2's own state, so errors cannot accumulate or cancel. */
    @Test
    void singleStepDisplacements() throws Exception {
        int exact = 0, total = 0;
        for (Leg leg : legs()) {
            SimulatedWorker w = worker(leg);
            int             x = leg.startX, y = leg.startY, vx = 0, vy = 0;
            for (int[] d : leg.sc2) {
                int   op  = VelocityBlend.lengthRounded(d[0], d[1]) > VelocityBlend.lengthRounded(vx, vy) - 20 ? 1 : -1;
                w.velXFp = vx;
                w.velYFp = vy;
                int[] aim = w.computeAim(x, y);
                int[] v   = VelocityBlend.step(vx, vy, aim[0] - x, aim[1] - y, op);
                if (v[0] == d[0] && v[1] == d[1]) {exact++;}
                total++;
                vx = d[0];
                vy = d[1];
                x += vx;
                y += vy;
            }
        }
        assertEquals(1884, total);
        assertEquals(1884, exact, "exact displacements, of 1884");
    }

    /**
     * The loop on which SC2 stops steering for a corner point and steers for the goal, read from the direction of its
     * own steps. Every other leg goes straight. A wrong aim shows as a step tens of fp off; rounding is at most 1 fp.
     */
    @Test
    void turnsForTheGoalOnTheSameLoopAsSC2() throws Exception {
        java.util.Map<String, Integer> sc2Turns = java.util.Map.of("P3 out", 25, "P3 back", 11, "P6 out", 13, "P6 back", 4);
        List<String> expected = new ArrayList<>(), actual = new ArrayList<>();
        for (Leg leg : legs()) {
            SimulatedWorker w    = worker(leg);
            int             x    = leg.startX, y = leg.startY;
            List<Integer>   turn = new ArrayList<>();
            int[]           last = null;
            for (int i = 0; i < leg.sc2.length; i++) {
                int[] aim = w.computeAim(x, y);
                if (last != null && !java.util.Arrays.equals(last, aim)) {turn.add(i);}
                last = aim;
                w.velXFp = leg.sc2[i][0];
                w.velYFp = leg.sc2[i][1];
                x += leg.sc2[i][0];
                y += leg.sc2[i][1];
            }
            Integer sc2Turn = sc2Turns.get(leg.name.substring(0, leg.name.indexOf(" #")));
            expected.add(leg.name + " " + (sc2Turn == null ? List.of() : List.of(sc2Turn)));
            actual.add(leg.name + " " + turn);
        }
        assertEquals(expected, actual);
    }

    private static SimulatedWorker worker(Leg leg) {
        SimulatedWorker w = new SimulatedWorker(leg.name, new Point2d(leg.startX / 4096f, leg.startY / 4096f), 0);
        w.targetPosition = new Point2d(leg.targetX, leg.targetY);
        w.syncTargetFpFromPosition();
        if (leg.name.contains("out")) {
            w.setOutline(WorkerSimulation.PATCH_HW_FP, WorkerSimulation.PATCH_HH_FP,
                         WorkerSimulation.ARRIVAL_OUTLINE_RADIUS_FP, 0);
        } else {
            w.setOutline(WorkerSimulation.NEXUS_HW_FP, WorkerSimulation.NEXUS_HH_FP,
                         WorkerSimulation.WORKER_DEPOSIT_RADIUS_FP, WorkerSimulation.NEXUS_CHAMFER_FP);
        }
        w.setNeighbourBoxes(leg.boxes);
        w.resetVelocity();
        return w;
    }

    private static List<Leg> legs() throws Exception {
        List<Leg> legs = new ArrayList<>();
        java.util.Map<String, Integer> count = new java.util.HashMap<>();
        try (InputStream in = RecordedLegReplayTest.class.getResourceAsStream("/profiler/worker-legs-p0-p7.txt")) {
            for (String line : new String(in.readAllBytes()).lines().toList()) {
                Scanner s    = new Scanner(line);
                String  kind = s.next() + " " + s.next();
                int     sx   = s.nextInt(), sy = s.nextInt();
                float   tx   = Float.parseFloat(s.next()), ty = Float.parseFloat(s.next());
                int[][] boxes = new int[s.nextInt()][];
                for (int i = 0; i < boxes.length; i++) {
                    boxes[i] = new int[]{SC2Fixed.fromString(s.next()), SC2Fixed.fromString(s.next()),
                                         WorkerSimulation.PATCH_HW_FP,
                                         WorkerSimulation.PATCH_HH_FP};
                }
                int[][] sc2 = new int[s.nextInt()][];
                for (int i = 0; i < sc2.length; i++) {sc2[i] = new int[]{s.nextInt(), s.nextInt()};}
                legs.add(new Leg(kind + " #" + (count.merge(kind, 1, Integer::sum) - 1), sx, sy, tx, ty, boxes, sc2));
            }
        }
        return legs;
    }
}
