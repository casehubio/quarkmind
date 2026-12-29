package io.quarkmind.sc2.emulated;

/** The straight line from a worker to the centre of a mineral patch, among the footprints of the other patches. */
final class LineToPatch {

    private LineToPatch() {}

    /** The part of the line inside one footprint, both ends as fractions of the line's length. Denominators are positive. */
    private record Inside(long enter, long enterOf, long leave, long leaveOf) {}

    /**
     * Whether another footprint blocks the line: the line goes through it and comes out on open ground before it is at the target. The
     * patch the worker stands at blocks like any other. Footprints that touch leave no open ground between them. SC2's own choices show
     * it, none goes against it (physics doc §0 "Auto-mining contention", {@code decision-facts.py}). Exact: fractions are compared, not
     * divided. All coordinates in fp (1/4096 tile).
     *
     * @param centres the centre {x, y} of every patch, that of the worker's own patch and of the target too; null when it is mined out
     * @param target  index of the patch the line goes to
     */
    static boolean isBlocked(final int fromX, final int fromY, final int[][] centres, final int target) {
        Inside[] parts = new Inside[centres.length];
        for (int i = 0; i < centres.length; i++) {
            if (centres[i] != null) {parts[i] = inside(fromX, fromY, centres[target][0] - fromX, centres[target][1] - fromY, centres[i]);}
        }
        for (int i = 0; i < parts.length; i++) {
            if (i != target && parts[i] != null && comesOutBeforeTheTarget(parts, i, target)) {return true;}
        }
        return false;
    }

    private static boolean comesOutBeforeTheTarget(final Inside[] parts, final int patch, final int target) {
        long out = parts[patch].leave, outOf = parts[patch].leaveOf;
        if (compare(out, outOf, parts[target].enter, parts[target].enterOf) >= 0) {return false;}
        for (int i = 0; i < parts.length; i++) {
            if (i != patch && parts[i] != null && compare(parts[i].enter, parts[i].enterOf, out, outOf) <= 0
                && compare(out, outOf, parts[i].leave, parts[i].leaveOf) < 0) {return false;}
        }
        return true;
    }

    /** Null when the line does not meet the footprint. Its edge belongs to it. */
    private static Inside inside(final int fromX, final int fromY, final int wayX, final int wayY, final int[] centre) {
        Inside alongX = between(centre[0] - WorkerSimulation.PATCH_HW_FP - fromX, centre[0] + WorkerSimulation.PATCH_HW_FP - fromX, wayX);
        Inside alongY = between(centre[1] - WorkerSimulation.PATCH_HH_FP - fromY, centre[1] + WorkerSimulation.PATCH_HH_FP - fromY, wayY);
        if (alongX == null || alongY == null) {return null;}
        boolean xEntersLast  = compare(alongX.enter, alongX.enterOf, alongY.enter, alongY.enterOf) >= 0;
        boolean xLeavesFirst = compare(alongX.leave, alongX.leaveOf, alongY.leave, alongY.leaveOf) <= 0;
        Inside  enters       = xEntersLast ? alongX : alongY;
        Inside  leaves       = xLeavesFirst ? alongX : alongY;
        if (compare(enters.enter, enters.enterOf, leaves.leave, leaves.leaveOf) > 0) {return null;}
        return new Inside(enters.enter, enters.enterOf, leaves.leave, leaves.leaveOf);
    }

    /** The part of the line on which one coordinate lies between two limits, given from the line's start; null when no part does. */
    private static Inside between(final long low, final long high, final long way) {
        if (way == 0) {return low <= 0 && high >= 0 ? new Inside(0, 1, 1, 1) : null;}
        long length = Math.abs(way);
        long enter  = Math.max(0, way > 0 ? low : -high);
        long leave  = Math.min(length, way > 0 ? high : -low);
        return enter <= leave ? new Inside(enter, length, leave, length) : null;
    }

    private static int compare(final long a, final long of, final long b, final long ofB) {
        return Long.compare(a * ofB, b * of);
    }
}
