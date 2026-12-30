package io.quarkmind.sc2.emulated;

import io.quarkmind.sc2.emulated.BaseLayout.Footprint;
import io.quarkmind.sc2.emulated.BaseLayout.Kind;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * SC2's way to one target round a base: one path finder for all walks to minerals and home (#916, docs/sc2-path-finder.md "One path finder").
 * Whole fp, no constants but SC2's own: 1024 fp is the clearance to a footprint, 1280 fp the worker's inner radius.
 *
 * <ol>
 *   <li>Triangles between all corners ({@link GroundTriangles}). The target can be walked through, every other footprint not. Corners
 *       of a target patch on the side of a footprint made earlier are left out; a triangle whose middle lies exactly on the
 *       target's side is shut.</li>
 *   <li>A* from edge to edge by the nearest point, every edge shortened by 1280 fp at a footprint's corner; then pulled tight
 *       (funnel). Only the points of the finished path are pushed off the footprints, to 1280 fp.</li>
 *   <li>Points nearer than 1024 fp to the worker or to the point before are left out.</li>
 *   <li>A point goes when its neighbours see each other past all footprints at 1024 fp.</li>
 * </ol>
 *
 * <p>{@link Walk} holds the four rules by which a worker follows the points. {@code profiler/path-finder.py} is the same in Python;
 * {@code PathFinderTest} holds both together on every recorded walk.
 */
final class PathFinder {

    /** A line is walkable when it passes every footprint at more than this, 0.25 tiles. */
    static final int CLEARANCE_FP = SC2Fixed.fromString("0.25");
    /** A worker's inner radius, 0.3125 tiles: so far from a footprint lie the points of a path. */
    static final int RADIUS_FP    = SC2Fixed.fromString("0.3125");

    /** An edge that can be crossed into another triangle, shortened, seen from this side. */
    private record Door(int cell, int[] left, int[] right) {}

    /** The way so far in the search, by the nearest point of each edge. */
    private record Reached(long estimate, int count, int cell, Reached before, Door through, int[] at, long gone) implements Comparable<Reached> {
        @Override
        public int compareTo(Reached o) {return estimate != o.estimate ? Long.compare(estimate, o.estimate) : Integer.compare(count, o.count);}
    }

    /** The points still to be passed, and the last one of the path before it was smoothed. */
    private record Route(List<int[]> way, int[] last) {}

    private final int[]           target;
    private final int[][]         own;                         // corners of the target
    private final List<Footprint> closed;
    private final int[][]         patches;                     // boxes the worker is kept off
    private final Map<Long, int[]> pushed  = new HashMap<>();   // the end of a shortened edge, and where it lies once pushed off the footprint
    private final Set<Long>       entries = new HashSet<>();   // where the target can be entered at the end of one of its sides
    private final int[][][]       cells;
    private final List<List<Door>> doors   = new ArrayList<>();
    private final int             goal;                        // the triangle that holds the target's centre

    PathFinder(BaseLayout layout, Footprint to) {
        target  = new int[]{to.x(), to.y()};
        own     = to.ring();
        closed  = layout.footprints().stream().filter(f -> f != to).toList();
        List<int[]> boxes = new ArrayList<>(closed.stream().filter(f -> f.kind() == Kind.PATCH).map(Footprint::box).toList());
        if (to.kind() != Kind.TOWN_HALL) {   // on its way to a patch the nexus pushes too, off its flat sides (#935)
            closed.stream().filter(f -> f.kind() == Kind.TOWN_HALL).forEach(f -> boxes.addAll(flatSides(f.ring())));
        }
        patches = boxes.toArray(int[][]::new);
        for (int i = 0; i < own.length; i++) {
            int[] a = own[i], b = own[(i + 1) % own.length];
            for (boolean left : new boolean[]{true, false}) {
                entries.add(key(end(a, b, left)));
                entries.add(key(end(b, a, left)));
            }
        }
        boolean       home = to.kind() == Kind.TOWN_HALL;
        List<int[][]> open = new ArrayList<>();
        for (int[][] t : GroundTriangles.of(layout, home ? List.of() : cornersOnEarlierSides(layout, to))) {
            if (closed.stream().noneMatch(f -> holdsMiddle(f.ring(), t)) && !(home ? holdsMiddle(own, t) : middleOnSide(own, t))) {open.add(t);}
        }
        if (home) {open.add(own);}
        cells = open.toArray(int[][][]::new);
        goal  = cellOfTheCentre();
        joinCells();
    }

    int[][] patches() {return patches;}

    /** The sides of a ring that lie along an axis, each as a box of no width or height, marked by a fifth number (ClearancePush). */
    private static List<int[]> flatSides(int[][] ring) {
        List<int[]> out = new ArrayList<>();
        for (int i = 0; i < ring.length; i++) {
            int[] a = ring[i], b = ring[(i + 1) % ring.length];
            if (a[0] == b[0] || a[1] == b[1]) {
                out.add(new int[]{(a[0] + b[0]) / 2, (a[1] + b[1]) / 2, Math.abs(a[0] - b[0]) / 2, Math.abs(a[1] - b[1]) / 2, 1});
            }
        }
        return out;
    }

    // ---- the mesh ----

    private static List<int[]> cornersOnEarlierSides(BaseLayout layout, Footprint to) {
        List<int[]> out = new ArrayList<>();
        for (Footprint f : layout.footprints()) {
            if (f == to) {break;}
            for (int i = 0; i < f.ring().length; i++) {
                for (int[] c : to.ring()) {if (on(f.ring()[i], f.ring()[(i + 1) % f.ring().length], c)) {out.add(c);}}
            }
        }
        return out;
    }

    /** Whether the middle of a triangle lies inside the footprint: an odd number of sides lies to the right of it. */
    private static boolean holdsMiddle(int[][] ring, int[][] t) {
        int[]   m      = middleTimesThree(t);
        boolean inside = false;
        for (int i = 0; i < ring.length; i++) {
            int[] a = timesThree(ring[i]), b = timesThree(ring[(i + 1) % ring.length]);
            if (a[1] > m[1] != b[1] > m[1] && turn(a, b, m) > 0 == b[1] > a[1]) {inside = !inside;}
        }
        return inside;
    }

    private static boolean middleOnSide(int[][] ring, int[][] t) {
        int[] m = middleTimesThree(t);
        for (int i = 0; i < ring.length; i++) {if (on(timesThree(ring[i]), timesThree(ring[(i + 1) % ring.length]), m)) {return true;}}
        return false;
    }

    private static int[] middleTimesThree(int[][] t) {return new int[]{t[0][0] + t[1][0] + t[2][0], t[0][1] + t[1][1] + t[2][1]};}

    private static int[] timesThree(int[] p) {return new int[]{3 * p[0], 3 * p[1]};}

    /** When the centre lies on an upright edge, the triangle to its right. -1 when there is none. */
    private int cellOfTheCentre() {
        int  best  = -1;
        long right = Long.MIN_VALUE;
        for (int i = 0; i < cells.length; i++) {
            long x = Arrays.stream(cells[i]).mapToLong(p -> p[0]).sum();
            if (x > right && inside(cells[i], target)) {
                best  = i;
                right = x;
            }
        }
        return best;
    }

    private void joinCells() {
        record Edge(long from, long to) {}
        Map<Edge, Integer> edges = new HashMap<>();
        for (int i = 0; i < cells.length; i++) {
            for (int k = 0; k < cells[i].length; k++) {edges.put(new Edge(key(cells[i][k]), key(cells[i][(k + 1) % cells[i].length])), i);}
        }
        for (int[][] cell : cells) {
            List<Door> out = new ArrayList<>();
            for (int k = 0; k < cell.length; k++) {
                int[]   a = cell[k], b = cell[(k + 1) % cell.length];
                Integer beyond = edges.get(new Edge(key(b), key(a)));
                if (beyond == null) {continue;}
                int[] right = end(a, b, false), left = end(b, a, true);
                if ((long) (left[0] - right[0]) * (b[0] - a[0]) + (long) (left[1] - right[1]) * (b[1] - a[1]) > 0) {out.add(new Door(beyond, left, right));}
            }
            doors.add(out);
        }
    }

    private static boolean inside(int[][] cell, int[] p) {
        for (int i = 0; i < cell.length; i++) {if (turn(cell[i], cell[(i + 1) % cell.length], p) < 0) {return false;}}
        return true;
    }

    /** The end at a of the edge from a to b, shortened when a footprint has its corner there; the target's too, but nobody is pushed off that. */
    private int[] end(int[] a, int[] b, boolean left) {
        int[][] best = {a, a};
        long    far  = 0;
        for (Footprint f : closed) {
            for (int i = 0; i < f.ring().length; i++) {
                if (!Arrays.equals(f.ring()[i], a)) {continue;}
                int[][] p = cornerPoint(f.ring(), i, b, left);
                if (square(p[0], a) > far) {
                    far  = square(p[0], a);
                    best = p;
                }
            }
        }
        for (int i = 0; i < own.length; i++) {
            if (!Arrays.equals(own[i], a)) {continue;}
            int[] p = cornerPoint(own, i, b, left)[0];
            if (square(p, a) > far) {
                far  = square(p, a);
                best = new int[][]{p, p};
            }
        }
        pushed.put(key(best[0]), best[1]);
        return best[0];
    }

    /**
     * 1280 fp along the edge from corner i to {@code to}, and the same pushed out to 1280 fp from the footprint, as a worker is pushed out
     * to 1024. SC2 takes the direction from the left end of the edge to the right one, as the worker crosses it, times 1280, and rounds
     * down on the map's axes: left end plus that, right end minus that.
     */
    static int[][] cornerPoint(int[][] ring, int i, int[] to, boolean left) {
        int[] c    = ring[i];
        long  dx   = to[0] - c[0], dy = to[1] - c[1];
        int   sign = left ? 1 : -1;
        int[] unit = VelocityBlend.normalise(sign * dx, sign * dy);
        int[] p    = {c[0] + sign * (unit[0] * RADIUS_FP >> 12), c[1] + sign * (unit[1] * RADIUS_FP >> 12)};
        int[] n    = c;   // the nearest part of the footprint: the side the edge runs back along, or else the corner itself
        for (int step : new int[]{ring.length - 1, 1}) {
            int[] next = ring[(i + step) % ring.length];
            if (dx * (next[0] - c[0]) + dy * (next[1] - c[1]) > 0) {n = next;}
        }
        long sx = n[0] - c[0], sy = n[1] - c[1];
        if (sx != 0 && sy != 0) {   // a slanted side, not recorded: 1280 fp from the side, or along it when the edge is the side
            long area = Math.abs(dx * sy - dy * sx);
            if (area != 0) {
                p[0] = c[0] + Long.signum(dx) * offTheSlant(Math.abs(dx), sx * sx + sy * sy, area);
                p[1] = c[1] + Long.signum(dy) * offTheSlant(Math.abs(dy), sx * sx + sy * sy, area);
            }
            return new int[][]{p, p};
        }
        return new int[][]{p, ClearancePush.off(p, Math.min(c[0], n[0]), Math.max(c[0], n[0]), Math.min(c[1], n[1]), Math.max(c[1], n[1]), RADIUS_FP)};
    }

    /** part * 1280 * length of the side / area, rounded down. */
    private static int offTheSlant(long part, long sideSq, long area) {
        BigInteger v = BigInteger.valueOf(part * RADIUS_FP), a = BigInteger.valueOf(area);
        return v.multiply(v).multiply(BigInteger.valueOf(sideSq)).divide(a.multiply(a)).sqrt().intValueExact();
    }

    // ---- the search ----

    /** The points of the way from pos, pushed off the footprints. Of all ways to a triangle the one that comes up first counts. */
    private List<int[]> search(int[] pos) {
        PriorityQueue<Reached> open  = new PriorityQueue<>();
        boolean[]              done  = new boolean[cells.length];
        int                    count = 0;
        for (int i = 0; i < cells.length; i++) {if (inside(cells[i], pos)) {open.add(new Reached(0, count++, i, null, null, pos, 0));}}
        while (!open.isEmpty()) {
            Reached r = open.poll();
            if (done[r.cell]) {continue;}
            done[r.cell] = true;
            if (r.cell == goal) {return offTheFootprints(funnel(pos, r));}
            for (Door d : doors.get(r.cell)) {
                if (done[d.cell]) {continue;}
                int[] at   = nearest(r.at, d.left, d.right);
                long  gone = r.gone + distance(r.at, at);
                open.add(new Reached(gone + distance(at, target), count++, d.cell, r, d, at, gone));
            }
        }
        return new ArrayList<>();
    }

    private List<int[]> offTheFootprints(List<int[]> path) {
        List<int[]> out = new ArrayList<>();
        for (int[] p : path) {
            int[] q = pushed.getOrDefault(key(p), p);
            if (!Arrays.equals(p, target) && (out.isEmpty() || !Arrays.equals(out.getLast(), q))) {out.add(q);}
        }
        return out;
    }

    /** The place on a to b nearest to p, to the nearest fp. */
    private static int[] nearest(int[] p, int[] a, int[] b) {
        long dx = b[0] - a[0], dy = b[1] - a[1], lengthSq = dx * dx + dy * dy;
        long t  = Math.clamp((p[0] - a[0]) * dx + (p[1] - a[1]) * dy, 0, lengthSq);
        return new int[]{a[0] + (int) Math.floorDiv(2 * t * dx + lengthSq, 2 * lengthSq), a[1] + (int) Math.floorDiv(2 * t * dy + lengthSq, 2 * lengthSq)};
    }

    /** The shortest line through the edges crossed on the way. */
    private List<int[]> funnel(int[] pos, Reached end) {
        LinkedList<int[][]> gates = new LinkedList<>(List.of(new int[][][]{{target, target}}));
        for (Reached r = end; r.through != null; r = r.before) {gates.addFirst(new int[][]{r.through.left, r.through.right});}
        List<int[][]> gate = new ArrayList<>(gates);
        List<int[]>   path = new ArrayList<>();
        int[]         apex = pos, left = pos, right = pos;
        int           li   = -1, ri = -1;
        for (int i = 0; i < gate.size(); i++) {
            int[]   l = gate.get(i)[0], r = gate.get(i)[1];
            boolean noRight = Arrays.equals(right, apex), noLeft = Arrays.equals(left, apex);
            if (noRight || turn(apex, right, r) >= 0) {
                if (noRight || noLeft || turn(apex, left, r) < 0) {
                    right = r;
                    ri    = i;
                } else {
                    path.add(left);
                    apex  = left;
                    i     = li;
                    right = apex;
                    ri    = li;
                    continue;
                }
            }
            noRight = Arrays.equals(right, apex);
            if (noLeft || turn(apex, left, l) <= 0) {
                if (noLeft || noRight || turn(apex, right, l) > 0) {
                    left = l;
                    li   = i;
                } else {
                    path.add(right);
                    apex = right;
                    i    = ri;
                    left = apex;
                    li   = ri;
                }
            }
        }
        return path;
    }

    // ---- the path ----

    /** @param to what the worker steers for already, null when it sets off */
    private Route route(int[] pos, int[] to) {
        List<int[]> way = search(pos), thin = thin(way);
        if (way.isEmpty() || to == null || !Arrays.equals(way.getFirst(), to) || thin.size() == 1) {
            while (!way.isEmpty() && near(way.getFirst(), pos)) {way.removeFirst();}
            thin = thin(way);
        }
        int[] last = thin.isEmpty() ? null : thin.getLast();
        for (int i = 0; i < thin.size(); ) {
            int[]   from = i == 0 ? pos : thin.get(i - 1), next = i + 1 < thin.size() ? thin.get(i + 1) : target;
            // a place of entry lies at the target's own corner, so that one does not count
            if (entries.contains(key(thin.get(i))) ? clear(from, next) : sees(from, next)) {thin.remove(i);} else {i++;}
        }
        return !thin.isEmpty() && Arrays.equals(thin.getFirst(), last) && clear(pos, target) ? new Route(new ArrayList<>(), last) : new Route(thin, last);
    }

    private static List<int[]> thin(List<int[]> way) {
        List<int[]> out = new ArrayList<>();
        for (int[] p : way) {if (out.isEmpty() || !near(p, out.getLast())) {out.add(p);}}
        return out;
    }

    private static boolean near(int[] a, int[] b) {return VelocityBlend.length(a[0] - b[0], a[1] - b[1]) < CLEARANCE_FP;}

    // ---- a clear line ----

    /** Whether the line passes all footprints but the target at more than {@link #CLEARANCE_FP}. */
    boolean clear(int[] a, int[] b) {
        for (Footprint f : closed) {if (blocks(a, b, f.ring())) {return false;}}
        return true;
    }

    /** As {@link #clear}, and on a line to the target its own corners count as well. */
    private boolean sees(int[] a, int[] b) {
        if (Arrays.equals(b, target) && !Arrays.equals(a, b)) {for (int[] c : own) {if (passesWithin(c, a, b)) {return false;}}}
        return clear(a, b);
    }

    private static boolean passesWithin(int[] p, int[] a, int[] b) {
        long dx = b[0] - a[0], dy = b[1] - a[1], along = (p[0] - a[0]) * dx + (p[1] - a[1]) * dy, limit = (long) CLEARANCE_FP * CLEARANCE_FP, turn = turn(a, b, p);
        if (along <= 0) {return square(a, p) < limit;}
        if (along >= dx * dx + dy * dy) {return square(b, p) < limit;}
        return turn < 1L << 31 && turn > -1L << 31 && turn * turn < limit * (dx * dx + dy * dy);   // farther than any limit otherwise
    }

    /** Whether the line from a to b crosses the shape, ends in it, or comes too near to it. Where it starts does not count. */
    static boolean blocks(int[] a, int[] b, int[][] ring) {
        boolean left = false, right = false;
        for (int i = 0; i < ring.length; i++) {
            int[] p = ring[i], q = ring[(i + 1) % ring.length];
            long  side = turn(p, q, b);
            left |= side > 0;
            right |= side < 0;
            if (square(b, p) <= (long) CLEARANCE_FP * CLEARANCE_FP || cornerTooClose(b, p, q) || cornerTooClose(p, a, b)) {return true;}
            if (Long.signum(turn(a, b, p)) * Long.signum(turn(a, b, q)) < 0 && Long.signum(turn(p, q, a)) * Long.signum(side) < 0) {return true;}
        }
        return !(left && right);
    }

    /**
     * Whether the line from a to b passes the point within the clearance, its ends not counted. SC2 shifts the line sideways by the
     * clearance, the shift in whole fp, and asks on which side of it the point lies: all 441 recorded positions round P1, P3 and P4
     * where a worker kept its corner point or let go of it, 0.07 fp apart at the limit (#898).
     */
    private static boolean cornerTooClose(int[] p, int[] a, int[] b) {
        long dx = b[0] - a[0], dy = b[1] - a[1], along = (p[0] - a[0]) * dx + (p[1] - a[1]) * dy;
        if (along <= 0 || along >= dx * dx + dy * dy) {return false;}
        int[] unit = VelocityBlend.normalise(dx, dy);
        int   side = turn(a, b, p) > 0 ? 1 : -1;
        int   sx   = -side * (unit[1] * CLEARANCE_FP >> 12), sy = side * (unit[0] * CLEARANCE_FP >> 12);   // rounds down, also below zero
        return side * turn(new int[]{a[0] + sx, a[1] + sy}, new int[]{b[0] + sx, b[1] + sy}, p) <= 0;
    }

    // ---- following it ----

    Walk walk() {return new Walk();}

    /** One worker on its way. The path is searched when it sets off, and again on any loop on which the line is no longer clear. */
    final class Walk {

        private List<int[]> way;    // null before the first loop
        private int[]       last;

        /**
         * What the worker steers for from here: the next point, or the target's centre.
         *
         * @param lastStepSq the square of the length of its last step; exact, in whole fp four exact walks are lost
         */
        int[] aim(int x, int y, long lastStepSq) {
            int[] pos = {x, y};
            if (way == null) {
                take(route(pos, null));
                return aim();
            }
            boolean toPoint = !Arrays.equals(aim(), target), there = toPoint && square(pos, way.getFirst()) <= lastStepSq;
            if (there) {
                way.removeFirst();   // the next point first, also when the target is in sight already
            } else if (atLast() && clear(pos, target)) {
                way.clear();
            }
            if (!clear(pos, aim()) && !leadsPastThis(pos)) {
                take(route(pos, aim()));
            } else if (!there && atLast() && !Arrays.equals(aim(), target) && near(way.getFirst(), pos)) {
                take(route(pos, null));
            }
            return aim();
        }

        private int[] aim() {return way.isEmpty() ? target : way.getFirst();}

        private boolean atLast() {return !way.isEmpty() && Arrays.equals(way.getFirst(), last);}

        /** A new search only leaves out points that are still to come: the worker stays on its path, a point is let go of on arrival. */
        private boolean leadsPastThis(int[] pos) {
            List<int[]> now = route(pos, aim()).way;
            return !now.isEmpty() && way.stream().skip(1).anyMatch(p -> Arrays.equals(p, now.getFirst()));
        }

        private void take(Route r) {
            way  = r.way;
            last = r.last;
        }
    }

    // ---- whole numbers ----

    private static long square(int[] a, int[] b) {
        long dx = a[0] - b[0], dy = a[1] - b[1];
        return dx * dx + dy * dy;
    }

    /** In whole fp, rounded down. */
    private static long distance(int[] a, int[] b) {return VelocityBlend.isqrt(square(a, b));}

    private static long turn(int[] a, int[] b, int[] c) {return (long) (b[0] - a[0]) * (c[1] - a[1]) - (long) (b[1] - a[1]) * (c[0] - a[0]);}

    private static boolean on(int[] a, int[] b, int[] p) {
        return turn(a, b, p) == 0 && Math.min(a[0], b[0]) <= p[0] && p[0] <= Math.max(a[0], b[0]) && Math.min(a[1], b[1]) <= p[1] && p[1] <= Math.max(a[1], b[1]);
    }

    private static long key(int[] p) {return (long) p[0] << 32 | p[1] & 0xffffffffL;}
}
