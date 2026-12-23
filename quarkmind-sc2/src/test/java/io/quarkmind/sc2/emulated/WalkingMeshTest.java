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
     * steer for the first point, on the mesh edge to P1, and then for the second, on the edge to P2. Of the second the
     * recordings show (1263,210) or (1263,211): the true value is 210.5, both fit.
     */
    @Test
    void pointsRoundTheUpperRightCornerOfTheNexus() {
        String found = onTheWayTo(0, false, RecordedWalks.NEXUS[0] + 5 * T / 2, RecordedWalks.NEXUS[1] + T);
        assertTrue(found.contains("(1280,-213)"), found);
        assertTrue(found.contains("(1263,211)"), found);
    }

    /** {@code p3rot-q25-b} and {@code like-for-like-36w-run3} are the same walks on the bottom base. */
    @Test
    void theBottomBaseIsTheMirrorImage() {
        String found = onTheWayTo(0, true, RecordedWalks.NEXUS[0] + 5 * T / 2, RecordedWalks.MIRROR - RecordedWalks.NEXUS[1] - T);
        assertTrue(found.contains("(1280,213)"), found);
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

    /** 1280 fp from the corner along a 45 degree edge is 905.1 both ways. SC2 steers for 906 (rung 1i): it rounds up. */
    @Test
    void theDistanceAlongAnEdgeIsRoundedUp() {
        int[][] square = {{0, 0}, {T, 0}, {T, T}, {0, T}};
        assertEquals("[5002, 5002]", Arrays.toString(WalkingMesh.pointOnEdge(square, 2, new int[]{3 * T, 3 * T})));
    }

    /** An edge that leaves a corner along the footprint's own side: 1280 fp is measured from that side, not from the corner. */
    @Test
    void theDistanceIsMeasuredFromTheFootprint() {
        int[][] square = {{0, 0}, {T, 0}, {T, T}, {0, T}};
        assertEquals("[5376, 3883]", Arrays.toString(WalkingMesh.pointOnEdge(square, 2, new int[]{7 * T, 0})));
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
