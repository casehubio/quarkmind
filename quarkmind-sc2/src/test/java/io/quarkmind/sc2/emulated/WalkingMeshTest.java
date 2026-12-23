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
     * steer for the first point, on the mesh edge to P1, and then for the second, on the edge to P2.
     */
    @Test
    void pointsRoundTheUpperRightCornerOfTheNexus() {
        int         cornerX = RecordedWalks.NEXUS[0] + 5 * T / 2, cornerY = RecordedWalks.NEXUS[1] + T;
        List<int[]> points  = pointsRoundTheNexus(false);
        String      found   = at(points, cornerX, cornerY);
        assertTrue(found.contains("(1280,-213)"), found);
        assertTrue(found.contains("(1263,210)"), found);
    }

    /** {@code p3rot-q25-b} and {@code like-for-like-36w-run3} are the same walks on the bottom base. */
    @Test
    void theBottomBaseIsTheMirrorImage() {
        int    cornerX = RecordedWalks.NEXUS[0] + 5 * T / 2, cornerY = RecordedWalks.MIRROR - RecordedWalks.NEXUS[1] - T;
        String found   = at(pointsRoundTheNexus(true), cornerX, cornerY);
        assertTrue(found.contains("(1280,213)"), found);
        assertTrue(found.contains("(1263,-210)"), found);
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

    private static List<int[]> pointsRoundTheNexus(boolean bottom) {
        List<int[][]> others = new ArrayList<>();
        for (int[] p : RecordedWalks.PATCHES) {
            others.add(WalkingMesh.box(p[0], bottom ? RecordedWalks.MIRROR - p[1] : p[1], T, T / 2));
        }
        int y = bottom ? RecordedWalks.MIRROR - RecordedWalks.NEXUS[1] : RecordedWalks.NEXUS[1];
        return WalkingMesh.pointsRound(WalkingMesh.octagon(RecordedWalks.NEXUS[0], y, 5 * T / 2, 5 * T / 2, 3 * T / 2), others);
    }

    private static String at(List<int[]> points, int cornerX, int cornerY) {
        return points.stream().filter(p -> p[2] == cornerX && p[3] == cornerY)
                     .map(p -> "(" + (p[0] - cornerX) + "," + (p[1] - cornerY) + ")").collect(Collectors.joining(" "));
    }
}
