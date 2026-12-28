package io.quarkmind.sc2.emulated;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * SC2's walking mesh round one base: the constrained Delaunay triangulation of the footprint corners, in whole numbers.
 *
 * <p>A worker that has to go round a corner steers for a point on a mesh edge leaving that corner, {@link #SHIFT_FP} from the
 * footprint (physics doc §0, #895). {@code profiler/walking-mesh.py} is the same mesh with the check against the recordings.
 *
 * <p>Footprints are convex, given by their corners in order, in fp. Where four corners lie on one circle the mesh can be cut
 * two ways; such edges are left out, because no recording tells in general which way SC2 cuts.
 */
final class WalkingMesh {

    /** A worker's inner radius, 0.3125 tiles. */
    static final int SHIFT_FP = SC2Fixed.fromString("0.3125");
    /** The mesh is closed off this far outside the footprints. Edges to this frame are never returned. */
    private static final long FRAME_FP = 30L * 4096;

    private record Edge(int from, int to) {}

    private final long[][]  corners;     // relative to the first one, divided by their common divisor
    private final Set<Edge> sides = new HashSet<>();
    private final int       frame;       // corners from this index on belong to the frame
    private final boolean   small;       // the circle test fits in a long

    private WalkingMesh(List<int[]> points, List<int[]> sidePairs) {
        long minX = Long.MAX_VALUE, minY = Long.MAX_VALUE, maxX = Long.MIN_VALUE, maxY = Long.MIN_VALUE;
        for (int[] p : points) {
            minX = Math.min(minX, p[0]);
            minY = Math.min(minY, p[1]);
            maxX = Math.max(maxX, p[0]);
            maxY = Math.max(maxY, p[1]);
        }
        frame   = points.size();
        corners = new long[frame + 4][];
        for (int i = 0; i < frame; i++) {corners[i] = new long[]{points.get(i)[0] - minX, points.get(i)[1] - minY};}
        long w = maxX - minX + FRAME_FP, h = maxY - minY + FRAME_FP;
        corners[frame]     = new long[]{-FRAME_FP, -FRAME_FP};
        corners[frame + 1] = new long[]{w, -FRAME_FP};
        corners[frame + 2] = new long[]{w, h};
        corners[frame + 3] = new long[]{-FRAME_FP, h};
        long divisor = 0, largest = 0;
        for (long[] c : corners) {divisor = gcd(gcd(divisor, Math.abs(c[0])), Math.abs(c[1]));}
        for (long[] c : corners) {
            c[0] /= divisor;
            c[1] /= divisor;
            largest = Math.max(largest, Math.max(Math.abs(c[0]), Math.abs(c[1])));
        }
        small = largest < 1 << 13;
        for (int[] s : sidePairs) {addSide(s[0], s[1]);}
    }

    /** A side may carry corners of a neighbour that touches it: it is then several mesh edges. */
    private void addSide(int a, int b) {
        for (int p = 0; p < frame; p++) {
            if (p != a && p != b && between(a, b, p)) {
                addSide(a, p);
                addSide(p, b);
                return;
            }
        }
        sides.add(new Edge(a, b));
        sides.add(new Edge(b, a));
    }

    static int[][] box(int x, int y, int hw, int hh) {
        return new int[][]{{x - hw, y - hh}, {x + hw, y - hh}, {x + hw, y + hh}, {x - hw, y + hh}};
    }

    /** A box with its corners cut off at 45 degrees, {@code cut} from each corner. */
    static int[][] octagon(int x, int y, int hw, int hh, int cut) {
        return new int[][]{{x - hw + cut, y - hh}, {x + hw - cut, y - hh}, {x + hw, y - hh + cut}, {x + hw, y + hh - cut},
                           {x + hw - cut, y + hh}, {x - hw + cut, y + hh}, {x - hw, y + hh - cut}, {x - hw, y - hh + cut}};
    }

    /** The mesh of a base changes only when a patch is mined out, so few are needed. Emptied when it grows large. */
    private static final Map<List<Integer>, List<int[]>> KNOWN = new ConcurrentHashMap<>();

    /**
     * The points at which a worker on its way to {@code target} goes round the obstacles, each as {x, y, corner x, corner y,
     * 1 when the edge ends at a corner of the target}. The target is no obstacle: a corner standing on its edge has points along that edge too.
     */
    static List<int[]> pointsOnTheWay(int[][] target, List<int[][]> obstacles) {
        List<Integer> key = new ArrayList<>();
        for (int[] c : target) {for (int v : c) {key.add(v);}}
        for (int[][] o : obstacles) {for (int[] c : o) {for (int v : c) {key.add(v);}}}
        if (KNOWN.size() > 1000) {KNOWN.clear();}
        return KNOWN.computeIfAbsent(key, k -> findPoints(target, obstacles));
    }

    private static List<int[]> findPoints(int[][] target, List<int[][]> obstacles) {
        List<int[][]> all = new ArrayList<>(obstacles);
        all.add(target);
        List<int[]> points = new ArrayList<>(), index = new ArrayList<>(), found = new ArrayList<>();
        WalkingMesh mesh   = mesh(all, points, index);
        int[]       own    = index.get(all.size() - 1);
        Set<Edge>   open   = new HashSet<>();
        for (Edge s : mesh.sides) {
            for (int i = 0; i < own.length; i++) {
                int a = own[i], b = own[(i + 1) % own.length];
                if ((s.from == a || s.from == b || mesh.between(a, b, s.from)) && (s.to == a || s.to == b || mesh.between(a, b, s.to))) {open.add(s);}
            }
        }
        for (int f = 0; f < obstacles.size(); f++) {
            for (int i = 0; i < index.get(f).length; i++) {
                for (int to : mesh.edgesFrom(index.get(f)[i], open)) {
                    if (!alongOwnSide(obstacles.get(f), i, points.get(to))) {
                        boolean atTarget = Arrays.stream(own).anyMatch(o -> o == to);
                        int[]   p        = point(obstacles.get(f), i, points.get(to), atTarget);
                        if (!beyondTheEnd(p, points.get(to))) {found.add(p);}
                    }
                }
            }
        }
        return found;
    }

    /** An edge that ends before it is {@link #SHIFT_FP} away from the footprint has no point to steer for. */
    private static boolean beyondTheEnd(int[] p, int[] to) {
        return Math.abs(p[0] - p[2]) > Math.abs(to[0] - p[2]) || Math.abs(p[1] - p[3]) > Math.abs(to[1] - p[3]);
    }

    /** Where obstacle and target share a side, the edge never gets away from the obstacle: nobody goes round it there. */
    private static boolean alongOwnSide(int[][] footprint, int corner, int[] to) {
        int[] c = footprint[corner];
        for (int step : new int[]{1, footprint.length - 1}) {
            int[] n  = footprint[(corner + step) % footprint.length];
            long  sx = n[0] - c[0], sy = n[1] - c[1], dx = to[0] - c[0], dy = to[1] - c[1];
            if (dx * sy == dy * sx && dx * sx + dy * sy > 0) {return true;}
        }
        return false;
    }

    private static int[] point(int[][] footprint, int corner, int[] to, boolean atTarget) {
        int[] p = pointOnEdge(footprint, corner, to);
        return new int[]{p[0], p[1], footprint[corner][0], footprint[corner][1], atTarget ? 1 : 0};
    }

    /** Fills {@code points} with the different corners and {@code indices} with each shape's corners as places in it. */
    private static WalkingMesh mesh(List<int[][]> shapes, List<int[]> points, List<int[]> indices) {
        List<int[]> sides = new ArrayList<>();
        for (int[][] shape : shapes) {
            int[] index = new int[shape.length];
            indices.add(index);
            for (int i = 0; i < shape.length; i++) {
                int k = 0;
                while (k < points.size() && !Arrays.equals(points.get(k), shape[i])) {k++;}
                if (k == points.size()) {points.add(shape[i]);}
                index[i] = k;
            }
            for (int i = 0; i < shape.length; i++) {sides.add(new int[]{index[i], index[(i + 1) % shape.length]});}
        }
        return new WalkingMesh(points, sides);
    }

    /**
     * The point for the mesh edge from a footprint's corner to {@code to}, {@link #SHIFT_FP} from the footprint: that far along the
     * edge, and when the edge runs back along a side, moved from there straight out until it is that far from the side. Recorded
     * for corners and for upright and level sides. For the slanted sides of a nexus nothing is recorded; there the point is still
     * taken on the edge itself.
     */
    static int[] pointOnEdge(int[][] footprint, int corner, int[] to) {
        int[] c    = footprint[corner];
        long  dx   = to[0] - c[0], dy = to[1] - c[1];
        int[] unit = VelocityBlend.normalise(dx, dy);
        for (int step : new int[]{1, footprint.length - 1}) {
            int[] n  = footprint[(corner + step) % footprint.length];
            long  sx = n[0] - c[0], sy = n[1] - c[1];
            if (dx * sx + dy * sy <= 0) {continue;}
            if (sx == 0) {return new int[]{c[0] + Long.signum(dx) * SHIFT_FP, c[1] + unit[1] * SHIFT_FP / 4096};}
            if (sy == 0) {return new int[]{c[0] + unit[0] * SHIFT_FP / 4096, c[1] + Long.signum(dy) * SHIFT_FP};}
            return along(c, dx, dy, Math.abs(dx * sy - dy * sx), sx * sx + sy * sy);
        }
        int[] p = fromTheCorner(unit);
        return new int[]{c[0] + p[0], c[1] + p[1]};
    }

    /**
     * SHIFT_FP along an edge that leaves the corner between its two sides: SC2's unit vector times SHIFT_FP, each part rounded up,
     * and moved out like a worker that ends too near when that is still less than SHIFT_FP. Recorded: (635.0, 1111.25) is walked
     * to as (635, 1112), (572.5, 1145.0) as (573, 1145), (1262.5, 210.3) as (1263, 211), and at 45 degrees (905, 905), which is
     * 1279.9 long, as (906, 906). The rounding is the best of several ways tried, not proven: workers that pass P2 from below, 27 of 27 runs, head for (1263, 210), see physics doc §0.
     */
    static int[] fromTheCorner(int[] unit) {
        int[] p = ClearancePush.off(new int[]{(Math.abs(unit[0]) * SHIFT_FP + 4095) / 4096, (Math.abs(unit[1]) * SHIFT_FP + 4095) / 4096}, 0, 0, 0, 0, SHIFT_FP);
        return new int[]{Integer.signum(unit[0]) * p[0], Integer.signum(unit[1]) * p[1]};
    }

    /** On an edge back along a slanted side, each part rounded up. Not recorded. */
    private static int[] along(int[] c, long dx, long dy, long reach, long lengthSq) {
        return new int[]{c[0] + Long.signum(dx) * roundedUp(Math.abs(dx), reach, lengthSq), c[1] + Long.signum(dy) * roundedUp(Math.abs(dy), reach, lengthSq)};
    }

    /** The first whole number that is at least part * SHIFT_FP * sqrt(lengthSq) / reach. */
    private static int roundedUp(long part, long reach, long lengthSq) {
        int v = (int) (part * SHIFT_FP * Math.sqrt((double) lengthSq) / reach);   // only a first guess; the two loops make it exact
        while (v > 0 && farEnough(v - 1, part, reach, lengthSq)) {v--;}
        while (!farEnough(v, part, reach, lengthSq)) {v++;}
        return v;
    }

    private static boolean farEnough(long v, long part, long reach, long lengthSq) {
        BigInteger have = BigInteger.valueOf(v).multiply(BigInteger.valueOf(reach)), need = BigInteger.valueOf(part * SHIFT_FP);
        return have.multiply(have).compareTo(need.multiply(need).multiply(BigInteger.valueOf(lengthSq))) >= 0;
    }

    /** The corners joined to this one by a mesh edge across open ground, leaving out the edges that could be cut the other way. */
    private List<Integer> edgesFrom(int a, Set<Edge> openSides) {
        int           n     = corners.length;
        boolean[]     sure  = new boolean[n];
        List<Integer> seen  = new ArrayList<>();
        for (int b = 0; b < n; b++) {if (b != a && sees(a, b)) {seen.add(b);}}
        for (int i = 0; i < seen.size(); i++) {
            for (int k = i + 1; k < seen.size(); k++) {
                int b = seen.get(i), c = seen.get(k);
                if (orient(a, b, c) != 0 && sees(b, c) && emptyCircle(a, b, c)) {sure[b] = sure[c] = true;}
            }
        }
        List<Integer> to = new ArrayList<>();
        for (int b = 0; b < frame; b++) {
            Edge e = new Edge(a, b);
            if (sides.contains(e) ? openSides.contains(e) : sure[b]) {to.add(b);}
        }
        return to;
    }

    /** No corner that the triangle can see lies in the circle through it, nor on it. */
    private boolean emptyCircle(int a, int b, int c) {
        for (int d = 0; d < corners.length; d++) {
            if (d == a || d == b || d == c || inCircle(a, b, c, d) < 0) {continue;}
            if (!hidden(a, b, c, d)) {return false;}
        }
        return true;
    }

    private boolean hidden(int a, int b, int c, int d) {
        if (sees(d, a) && sees(d, b) && sees(d, c)) {return false;}
        long[] middle = {corners[a][0] + corners[b][0] + corners[c][0], corners[a][1] + corners[b][1] + corners[c][1]};
        long[] from   = tripled(d);
        for (Edge s : sides) {
            if (cross(from, middle, tripled(s.from), tripled(s.to))) {return true;}
        }
        return false;
    }

    private long[] tripled(int i) {return new long[]{3 * corners[i][0], 3 * corners[i][1]};}

    private boolean sees(int a, int b) {
        if (sides.contains(new Edge(a, b))) {return true;}
        for (Edge s : sides) {
            if (s.from < s.to && cross(corners[a], corners[b], corners[s.from], corners[s.to])) {return false;}
        }
        for (int p = 0; p < corners.length; p++) {
            if (p != a && p != b && between(a, b, p)) {return false;}
        }
        return true;
    }

    private boolean between(int a, int b, int p) {
        long[] u = corners[a], v = corners[b], q = corners[p];
        return orient(a, b, p) == 0 && Math.min(u[0], v[0]) <= q[0] && q[0] <= Math.max(u[0], v[0])
               && Math.min(u[1], v[1]) <= q[1] && q[1] <= Math.max(u[1], v[1]);
    }

    private long orient(int a, int b, int c) {return orient(corners[a], corners[b], corners[c]);}

    private static long orient(long[] a, long[] b, long[] c) {return (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]);}

    private static boolean cross(long[] a, long[] b, long[] c, long[] d) {
        return Long.signum(orient(a, b, c)) * Long.signum(orient(a, b, d)) < 0 && Long.signum(orient(c, d, a)) * Long.signum(orient(c, d, b)) < 0;
    }

    /** Above 0: d lies inside the circle through a, b and c. 0: on it. */
    private int inCircle(int a, int b, int c, int d) {
        long[][] m = new long[3][];
        int[]    v = {a, b, c};
        for (int i = 0; i < 3; i++) {
            long x = corners[v[i]][0] - corners[d][0], y = corners[v[i]][1] - corners[d][1];
            m[i] = new long[]{x, y, x * x + y * y};
        }
        long p = m[1][0] * m[2][1] - m[1][1] * m[2][0], q = m[0][0] * m[2][1] - m[0][1] * m[2][0], r = m[0][0] * m[1][1] - m[0][1] * m[1][0];
        int  s = small ? Long.signum(m[0][2] * p - m[1][2] * q + m[2][2] * r)
                       : big(m[0][2], p).subtract(big(m[1][2], q)).add(big(m[2][2], r)).signum();
        return orient(a, b, c) > 0 ? s : -s;
    }

    private static BigInteger big(long a, long b) {return BigInteger.valueOf(a).multiply(BigInteger.valueOf(b));}

    private static long gcd(long a, long b) {return b == 0 ? a : gcd(b, a % b);}
}
