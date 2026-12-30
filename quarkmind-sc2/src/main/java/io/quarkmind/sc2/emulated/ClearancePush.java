package io.quarkmind.sc2.emulated;

/**
 * Nobody ends a loop nearer than {@link PathFinder#CLEARANCE_FP} to a footprint that is not its target: SC2 pushes it out.
 * Beside a flat side only the coordinate across it changes. Round a corner SC2 searches along the ray from the corner, in whole
 * fp: it doubles the distance until that is far enough, then halves between where the step ended and there. All 5230 recorded
 * ends are exact (#898).
 */
final class ClearancePush {

    private static final int CLEARANCE_FP = PathFinder.CLEARANCE_FP;

    private ClearancePush() {}

    /**
     * Where a worker at (x, y) ends up beside the box {centre x, y, half width, half height}. SC2 pushes it off one side after the
     * other, once round the box: bottom, right, top, left. The lower left corner, where the round begins and ends, belongs to the
     * left side: the bottom one does not push there (#916, chunk G2b). Inside the box it stays: not recorded.
     *
     * <p>A box with a fifth number is one flat side of the nexus, a box of no width or no height: it pushes alone, off its length
     * and round its ends (#935). The nexus's slanted sides push off nothing: no worker is recorded that near one.
     */
    static int[] outOf(int x, int y, int[] box) {
        int   left = box[0] - box[2], right = box[0] + box[2], low = box[1] - box[3], high = box[1] + box[3];
        int[] p    = {x, y};
        if (box.length == 5) {return off(p, left, right, low, high, CLEARANCE_FP);}
        if (left < x && x < right && low < y && y < high) {return p;}
        if (x >= left) {p = off(p, left, right, low, low, CLEARANCE_FP);}
        p = off(p, right, right, low, high, CLEARANCE_FP);
        p = off(p, left, right, high, high, CLEARANCE_FP);
        return off(p, left, left, low, high, CLEARANCE_FP);
    }

    /** p moved out to {@code distance} from a box, or from a side of one, by the nearest way. On or inside it p stays. */
    static int[] off(int[] p, int left, int right, int low, int high, int distance) {
        int ox = Math.max(0, Math.max(left - p[0], p[0] - right)), oy = Math.max(0, Math.max(low - p[1], p[1] - high));
        if (ox == 0 && oy == 0 || farEnough(ox, oy, distance)) {return p;}
        int[] out = ox == 0 ? new int[]{0, distance} : oy == 0 ? new int[]{distance, 0} : roundTheCorner(ox, oy, distance);
        return new int[]{p[0] + (p[0] < left ? ox - out[0] : out[0] - ox), p[1] + (p[1] < low ? oy - out[1] : out[1] - oy)};
    }

    /**
     * (x, y) seen from the corner, both positive, moved out to {@code distance}. The search always starts at the step's own end,
     * however often the distance doubled. A corner point of the walking mesh is moved out in the same way.
     */
    private static int[] roundTheCorner(int x, int y, int distance) {
        if (farEnough(x, y, distance)) {return new int[]{x, y};}
        int nearX = x, nearY = y, farX = 2 * x, farY = 2 * y;
        while (!farEnough(farX, farY, distance)) {
            farX *= 2;
            farY *= 2;
        }
        while (true) {
            int midX = nearX + farX >> 1, midY = nearY + farY >> 1;
            if (farEnough(midX, midY, distance)) {
                if (midX == farX && midY == farY) {break;}
                farX = midX;
                farY = midY;
            } else {
                if (midX == nearX && midY == nearY) {break;}
                nearX = midX;
                nearY = midY;
            }
        }
        return new int[]{farX, farY};
    }

    private static boolean farEnough(int x, int y, int distance) {return (long) x * x + (long) y * y >= (long) distance * distance;}
}
