package io.quarkmind.sc2.emulated;

/**
 * Nobody ends a loop nearer than {@link SimulatedWorker#PATH_CLEARANCE_FP} to a footprint that is not its target: SC2 pushes it out.
 * Beside a flat side only the coordinate across it changes. Round a corner SC2 searches along the ray from the corner, in whole
 * fp: it doubles the distance until that is far enough, then halves between where the step ended and there. All 5230 recorded
 * ends are exact (#898).
 */
final class ClearancePush {

    private static final int CLEARANCE_FP = SimulatedWorker.PATH_CLEARANCE_FP;

    private ClearancePush() {}

    /**
     * Where a worker at (x, y) ends up beside the box {centre x, y, half width, half height}. Inside the box it stays: not recorded.
     */
    static int[] outOf(int x, int y, int[] box) {
        int dx = x - box[0], dy = y - box[1];
        int ox = Math.max(0, Math.abs(dx) - box[2]), oy = Math.max(0, Math.abs(dy) - box[3]);
        if (ox == 0 && oy == 0 || farEnough(ox, oy, CLEARANCE_FP)) {return new int[]{x, y};}
        int[] out = ox == 0 ? new int[]{0, CLEARANCE_FP} : oy == 0 ? new int[]{CLEARANCE_FP, 0} : roundTheCorner(ox, oy, CLEARANCE_FP);
        return new int[]{x + Integer.signum(dx) * (out[0] - ox), y + Integer.signum(dy) * (out[1] - oy)};
    }

    /**
     * (x, y) seen from the corner, both positive, moved out to {@code distance}. The search always starts at the step's own end,
     * however often the distance doubled. A corner point of the walking mesh is moved out in the same way.
     */
    static int[] roundTheCorner(int x, int y, int distance) {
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
