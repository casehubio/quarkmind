package io.quarkmind.sc2.emulated;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every expected point is one that recorded SC2 workers steer for (physics doc §0, "SC2's walking mesh"). */
class WalkingMeshTest {

    private static final int T = 4096;

    /**
     * The upper right corner of the nexus, (2.5, 1) from its centre. {@code rot-p0-q25} and {@code like-for-like-36w-run4}
     * steer for the first point, for the mesh edge to P1, and then for the second, on the edge to P2. Of the first the
     * recordings show (1280,-204) to (1280,-214), of the second (1263,208) to (1263,217): the rule for both comes from P2.
     */
    @Test
    void pointsRoundTheUpperRightCornerOfTheNexus() {
        String found = onTheWayTo(0, false, RecordedWalks.NEXUS[0] + 5 * T / 2, RecordedWalks.NEXUS[1] + T);
        assertTrue(found.contains("(1280,-210)"), found);
        assertTrue(found.contains("(1263,211)"), found);
    }

    /** {@code p3rot-q25-b} and {@code like-for-like-36w-run3} are the same walks on the bottom base. */
    @Test
    void theBottomBaseIsTheMirrorImage() {
        String found = onTheWayTo(0, true, RecordedWalks.NEXUS[0] + 5 * T / 2, RecordedWalks.MIRROR - RecordedWalks.NEXUS[1] - T);
        assertTrue(found.contains("(1280,210)"), found);
        assertTrue(found.contains("(1263,-211)"), found);
    }

    /**
     * The lower left corner of P2, on the edge to the nexus. All 30 first steps of {@code pick-p6-s2-bot1} head for this point;
     * with 210 instead of 211 three of them come out wrong.
     */
    @Test
    void thePointBesideP2LiesOnTheEdgeToTheNexus() {
        String found = onTheWayTo(6, true, RecordedWalks.PATCHES[2][0] - T, RecordedWalks.MIRROR - RecordedWalks.PATCHES[2][1] + T / 2);
        assertTrue(found.contains("(-1263,211)"), found);
    }

    /** P0's upper right corner stands on the lower edge of P3, the target. 411 recorded walks to P3 steer for this point on it. */
    @Test
    void anEdgeOfTheTargetCanBeWalkedAlong() {
        String found = onTheWayTo(3, false, RecordedWalks.PATCHES[0][0] + T, RecordedWalks.PATCHES[0][1] + T / 2);
        assertTrue(found.contains("(1280,0)"), found);
    }

    /**
     * The edge from P2's upper left corner to P7's lower left one ends at the target when the target is P7, and not when it is P0.
     * {@code like-for-like-24w-run6} to P7 goes round that corner and does not steer for the point on this edge.
     */
    @Test
    void tellsWhichEdgesEndAtTheTarget() {
        int cornerX = RecordedWalks.PATCHES[2][0] - T, cornerY = RecordedWalks.PATCHES[2][1] + T / 2;
        for (int target : new int[]{7, 0}) {
            List<int[][]> obstacles = new ArrayList<>();
            for (int i = 0; i < RecordedWalks.PATCHES.length; i++) {if (i != target) {obstacles.add(box(i, false));}}
            obstacles.add(WorkerSimulation.townHall(RecordedWalks.NEXUS[0], RecordedWalks.NEXUS[1]));
            List<int[]> toP7 = WalkingMesh.pointsOnTheWay(box(target, false), obstacles).stream()
                                          .filter(p -> p[2] == cornerX && p[3] == cornerY && p[0] == cornerX && p[1] == cornerY + 1280).toList();
            assertEquals(1, toP7.size());
            assertEquals(target == 7 ? 1 : 0, toP7.get(0)[4]);
        }
    }

    /**
     * An edge that runs back almost along a side may end before it is 1280 fp away from that side: then it has no point. On the
     * made-up base, whose patches stand on no grid, such points lay up to 30 tiles outside the base and workers walked there.
     */
    @Test
    void noPointLiesBeyondTheEndOfItsEdge() {
        WorkerSimulation sim = new WorkerSimulation();
        sim.onTownHallCompleted("b", new io.quarkmind.domain.Point2d(50, 50));
        List<int[][]> boxes = new ArrayList<>();
        for (var p : sim.bases().get(0).patches()) {
            boxes.add(WalkingMesh.box(Math.round(p.position.x() * T), Math.round(p.position.y() * T), T, T / 2));
        }
        int[][] nexus = WorkerSimulation.townHall(50 * T, 50 * T);
        List<int[]> corners = new ArrayList<>(Arrays.asList(nexus));
        boxes.forEach(b -> corners.addAll(Arrays.asList(b)));
        int left = corners.stream().mapToInt(c -> c[0]).min().getAsInt() - 1280, right = corners.stream().mapToInt(c -> c[0]).max().getAsInt() + 1280;
        int low  = corners.stream().mapToInt(c -> c[1]).min().getAsInt() - 1280, high = corners.stream().mapToInt(c -> c[1]).max().getAsInt() + 1280;
        for (int target = 0; target < boxes.size(); target++) {
            List<int[][]> obstacles = new ArrayList<>(boxes);
            obstacles.remove(target);
            obstacles.add(nexus);
            assertEquals(List.of(), WalkingMesh.pointsOnTheWay(boxes.get(target), obstacles).stream()
                                               .filter(p -> p[0] < left || p[0] > right || p[1] < low || p[1] > high).map(Arrays::toString).toList());
        }
    }

    /**
     * Going round a corner leads towards the target, never back. Not from a recording: on the made-up base two of these walks once
     * went back, one to a point before the edge the worker had crossed, one to a point beyond the target.
     */
    @Test
    void aWorkerDoesNotTurnBackAtACorner() {
        WorkerSimulation sim = new WorkerSimulation();
        sim.onTownHallCompleted("b", new io.quarkmind.domain.Point2d(50, 50));
        List<int[][]> boxes = new ArrayList<>();
        for (var p : sim.bases().get(0).patches()) {
            boxes.add(new int[][]{{Math.round(p.position.x() * T), Math.round(p.position.y() * T), T, T / 2}});
        }
        for (int[] walk : new int[][]{{7, 5, 182745, 219398, 1}, {5, 7, 192585, 229460, -1}}) {
            int[]           to = boxes.get(walk[1])[0];
            SimulatedWorker w  = new SimulatedWorker("w", new io.quarkmind.domain.Point2d(0, 0), 0);
            w.targetPosition = new io.quarkmind.domain.Point2d(to[0] / 4096f, to[1] / 4096f);
            w.syncTargetFpFromPosition();
            w.setOutline(WorkerSimulation.PATCH_HW_FP, WorkerSimulation.PATCH_HH_FP, WorkerSimulation.ARRIVAL_OUTLINE_RADIUS_FP, 0);
            w.setObstacles(boxes.stream().filter(b -> b[0] != to).map(b -> b[0]).toArray(int[][]::new), WorkerSimulation.townHall(50 * T, 50 * T));
            w.resetVelocity();
            w.posXFp = walk[2];
            w.posYFp = walk[3];
            boolean       arrived = false;
            List<Integer> back    = new ArrayList<>();
            for (int loop = 1; !arrived && loop < 100; loop++) {
                int x = w.posXFp;
                arrived = w.moveOneLoop();
                if ((w.posXFp - x) * walk[4] < 0) {back.add(loop);}
            }
            assertEquals(List.of(), back, "loops on which it turns back from P" + walk[0] + " to P" + walk[1]);
            assertTrue(arrived);
        }
    }

    /** 1280 fp from the corner along a 45 degree edge is 905.1 both ways. SC2 steers for 906 (rung 1i): it rounds up. */
    @Test
    void theDistanceAlongAnEdgeIsRoundedUp() {
        int[][] square = {{0, 0}, {T, 0}, {T, T}, {0, T}};
        assertEquals("[5002, 5002]", Arrays.toString(WalkingMesh.pointOnEdge(square, 2, new int[]{3 * T, 3 * T})));
    }

    /**
     * The lower left corner of P4, on the edges to the two corners of the nexus: 1280 fp along them is (635.06, 1111.35) and
     * (1111.35, 635.06). SC2 multiplies its own unit vector, (2032, 3556) in 4096ths, and rounds up: (635.0, 1111.25). Of the
     * recorded runs of 8 and more steps toward these points 63 of 65 and 196 of 202 fit it on every step but the first two and the
     * last, more than any other whole fp.
     */
    @Test
    void thePointIsAMultipleOfTheUnitVector() {
        int[][] p4 = box(4, false);
        int     nx = RecordedWalks.NEXUS[0], ny = RecordedWalks.NEXUS[1];
        int[]   a  = WalkingMesh.pointOnEdge(p4, 0, new int[]{nx + 5 * T / 2, ny + T}), b = WalkingMesh.pointOnEdge(p4, 0, new int[]{nx + T, ny + 5 * T / 2});
        assertEquals("(-635,-1112) (-1112,-635)", "(" + (a[0] - p4[0][0]) + "," + (a[1] - p4[0][1]) + ") (" + (b[0] - p4[0][0]) + "," + (b[1] - p4[0][1]) + ")");
    }

    /**
     * The upper left corner of P2, on the edge to P4's lower left one: 1280 fp along it is (572.43, 1144.87). The first eight steps
     * of {@code like-for-like-16w-run2} home from P2 (loop 2755) head for (573, 1145): each part is rounded away from the corner.
     */
    @Test
    void eachPartOfThePointIsRoundedAwayFromTheCorner() {
        int[][] p2 = box(2, false), p4 = box(4, false);
        int[]   p  = WalkingMesh.pointOnEdge(p2, 3, p4[0]);
        assertEquals("(-573,1145)", "(" + (p[0] - p2[3][0]) + "," + (p[1] - p2[3][1]) + ")");
    }

    /**
     * The upper left corner of P2, on the edge to the nexus, which runs back along P2's left side: 1280 fp along the edge is
     * (1144.87, 572.43), and that is moved straight out to 1280 fp from the side. {@code corner-s2-a} (steps 2 to 12) and
     * {@code like-for-like-24w-run6} to P7 (steps 14 to 19) head for (1280, y) with y from 566 to 572, and for nothing else.
     */
    @Test
    void anEdgeBackAlongTheSideGivesAPointMovedStraightOut() {
        String found = onTheWayTo(7, false, RecordedWalks.PATCHES[2][0] - T, RecordedWalks.PATCHES[2][1] + T / 2);
        assertTrue(found.contains("(-1280,-572)"), found);
    }

    /** An edge that leaves a corner along the footprint's own side: 1280 fp is measured from that side, not from the corner. */
    @Test
    void theDistanceIsMeasuredFromTheFootprint() {
        int[][] square = {{0, 0}, {T, 0}, {T, T}, {0, T}};
        assertEquals("[5376, 3886]", Arrays.toString(WalkingMesh.pointOnEdge(square, 2, new int[]{7 * T, 0})));
    }

    /** The points at this corner, seen from the corner. */
    private static String onTheWayTo(int patch, boolean bottom, int cornerX, int cornerY) {
        List<int[][]> obstacles = new ArrayList<>();
        for (int i = 0; i < RecordedWalks.PATCHES.length; i++) {if (i != patch) {obstacles.add(box(i, bottom));}}
        obstacles.add(WorkerSimulation.townHall(RecordedWalks.NEXUS[0], bottom ? RecordedWalks.MIRROR - RecordedWalks.NEXUS[1] : RecordedWalks.NEXUS[1]));
        return WalkingMesh.pointsOnTheWay(box(patch, bottom), obstacles).stream().filter(p -> p[2] == cornerX && p[3] == cornerY)
                          .map(p -> "(" + (p[0] - cornerX) + "," + (p[1] - cornerY) + ")").collect(Collectors.joining(" "));
    }

    private static int[][] box(int patch, boolean bottom) {
        int[] p = RecordedWalks.PATCHES[patch];
        return WalkingMesh.box(p[0], bottom ? RecordedWalks.MIRROR - p[1] : p[1], T, T / 2);
    }
}
