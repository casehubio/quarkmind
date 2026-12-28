package io.quarkmind.sc2.emulated;

import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * SC2 against the emulator on every loop of every recorded walk with a known destination ({@link RecordedWalks}).
 *
 * <p>On each loop the emulator's worker is put on SC2's position, speed and braking state, and its own
 * {@link SimulatedWorker#moveOneLoop()} takes one step. That step is compared with SC2's next position, so an error
 * cannot carry over to the next loop or cancel another. A new recording is picked up by itself.
 *
 * <p>No tolerance: a loop on which the emulator differs, by 1 fp or more, fails the test unless that very loop is listed
 * in {@code walk-differences.txt} with that very difference. The list holds the open gaps. A change of the emulator may only
 * remove entries; only a new recording may add some.
 */
class RecordedWalkReplayTest {

    private static final int[]    WORKERS = {1, 2, 5, 12, Integer.MAX_VALUE};
    private static final String[] LABEL   = {"1", "2", "3-5", "6-12", "13+"};

    /** What the emulator got wrong on the loops of one walk. */
    private static final class Verdict {
        int loops, exact, rounding, turn, brake, stop;
        final StringBuilder differences = new StringBuilder();

        void add(Verdict o) {
            loops += o.loops;
            exact += o.exact;
            rounding += o.rounding;
            turn += o.turn;
            brake += o.brake;
            stop += o.stop;
        }
    }

    @Test
    void everyLoopOfEveryRecordedWalk() throws Exception {
        compare(RecordedWalks.all(), "walk-differences.txt", """
                1: 670 walks, 21416 loops, exact 20713, off by 1 fp 56, direction 621, braking 26, stop 0
                2: 152 walks, 4674 loops, exact 4674, off by 1 fp 0, direction 0, braking 0, stop 0
                3-5: 222 walks, 7041 loops, exact 7041, off by 1 fp 0, direction 0, braking 0, stop 0
                6-12: 1364 walks, 43401 loops, exact 43390, off by 1 fp 0, direction 11, braking 0, stop 0
                13+: 2904 walks, 91108 loops, exact 91059, off by 1 fp 3, direction 33, braking 13, stop 0""");
    }

    /**
     * What it proves: the settled rules of the step, braking, the clear line, the corner points, the push and the stop give SC2's position on every
     * loop, shown only by recordings in which no enemy lived. The test above reads the old recordings too, most of them with a live
     * enemy, which are no evidence. The list has the same rule: a change of the emulator never adds a line.
     */
    @Test
    void everyLoopOfEveryWalkRecordedWithoutAnEnemy() throws Exception {
        compare(RecordedWalks.withoutEnemy(), "walk-differences-noenemy.txt", """
                1: 772 walks, 24659 loops, exact 23956, off by 1 fp 56, direction 621, braking 26, stop 0
                2: 158 walks, 4883 loops, exact 4873, off by 1 fp 7, direction 3, braking 0, stop 0
                3-5: 361 walks, 11443 loops, exact 11443, off by 1 fp 0, direction 0, braking 0, stop 0
                6-12: 2080 walks, 65788 loops, exact 65776, off by 1 fp 1, direction 11, braking 0, stop 0
                13+: 3240 walks, 101485 loops, exact 101374, off by 1 fp 1, direction 83, braking 27, stop 0""");
    }

    private void compare(List<RecordedWalks.Walk> recorded, String list, String expected) throws Exception {
        Verdict[]    total       = new Verdict[WORKERS.length];
        int[]        walks       = new int[WORKERS.length];
        List<String> differences = new ArrayList<>();
        for (RecordedWalks.Walk walk : recorded) {
            int band = 0;
            while (walk.workers() > WORKERS[band]) {band++;}
            Verdict v = replay(walk);
            if (total[band] == null) {total[band] = new Verdict();}
            total[band].add(v);
            walks[band]++;
            if (!v.differences.isEmpty()) {differences.add(walk.workers() + " on map, " + walk.name() + ":" + v.differences);}
        }
        List<String> actual = new ArrayList<>();
        for (int b = 0; b < total.length; b++) {
            Verdict v = total[b];
            actual.add("%s: %d walks, %d loops, exact %d, off by 1 fp %d, direction %d, braking %d, stop %d".formatted(
                    LABEL[b], walks[b], v.loops, v.exact, v.rounding, v.turn, v.brake, v.stop));
        }
        List<String> known;
        try (InputStream in = getClass().getResourceAsStream("/profiler/" + list)) {
            known = new String(in.readAllBytes()).lines().filter(l -> !l.isBlank() && !l.startsWith("#")).toList();
        }
        assertEquals(String.join("\n", known), String.join("\n", differences));
        assertEquals(expected, String.join("\n", actual));
    }

    private static Verdict replay(RecordedWalks.Walk walk) {
        Verdict         v       = new Verdict();
        SimulatedWorker w       = walk.workerOnFirstLoop();
        int[][]         at      = walk.at();
        int             last    = at.length - 1, vx = 0, vy = 0;
        boolean         braking = false;
        for (int i = 0; i < last; i++) {
            if (i == 1 && walk.firstPatch() != walk.patch()) {w = walk.worker();}   // sent on after its first step
            put(w, at[i], vx, vy, braking);
            if (i > 0 && docked(w)) {
                v.stop++;   // SC2 walked on
                v.differences.append(" ").append(i).append(":stops");
            }
            if (w.targetPosition == null || docked(w)) {continue;}
            boolean arrived = w.moveOneLoop();
            int     dx      = at[i + 1][0] - at[i][0], dy = at[i + 1][1] - at[i][1];
            int     emX     = w.posXFp - at[i][0], emY = w.posYFp - at[i][1];
            int     speed   = VelocityBlend.lengthRounded(vx, vy), next = VelocityBlend.lengthRounded(dx, dy);
            int     off     = Math.max(Math.abs(emX - dx), Math.abs(emY - dy));
            v.loops++;
            if (off > 0) {v.differences.append(" ").append(i + 1).append(":").append(emX - dx).append(",").append(emY - dy);}
            if (off == 0) {v.exact++;}
            else if (off == 1) {v.rounding++;}
            else if (Math.abs(VelocityBlend.lengthRounded(emX, emY) - next) > VelocityBlend.ACCEL / 2) {v.brake++;}
            else {v.turn++;}
            // Not braking gives min(speed + 40, 720); braking 40 less, but never below 40. So 60 to 40 is braking too.
            braking = speed > 0 && next < Math.min(speed + VelocityBlend.ACCEL, 720) - VelocityBlend.ACCEL / 2;
            vx      = dx;
            vy      = dy;
            if (arrived && i + 1 < last) {
                // It took a step SC2 did not and docked. Go on from SC2's position with the same route.
                w = walk.worker();
                for (int k = 0; k <= i; k++) {w.computeAim(at[k][0], at[k][1]);}
            }
        }
        SimulatedWorker end = walk.worker();
        put(end, at[last], vx, vy, braking);
        if (!docked(end)) {
            v.stop++;   // SC2 stopped here
            v.differences.append(" ").append(last).append(":goes on");
        }
        return v;
    }

    private static void put(SimulatedWorker w, int[] at, int vx, int vy, boolean braking) {
        w.posXFp  = at[0];
        w.posYFp  = at[1];
        w.velXFp  = vx;
        w.velYFp  = vy;
        w.braking = braking;
    }

    private static boolean docked(SimulatedWorker w) {return w.gapToOutlineFp(w.posXFp - w.targetXFp, w.posYFp - w.targetYFp) == 0;}
}
