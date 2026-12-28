package io.quarkmind.sc2.emulated;

import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * SC2's walking mesh: the constrained Delaunay triangles between the corners of all footprints and of the ground's edge, in whole
 * numbers, grown from edge to edge (#916).
 *
 * <p>Where four or more corners lie on one circle, the mesh is as if it was built corner by corner: a new corner on the circle of a
 * triangle leaves it as it is. So the corner that came last is cut off first. Footprints come in the order SC2 made them, corners in
 * the order of its {@code FootprintData.xml}, then the ground's edge, clockwise.
 */
final class GroundTriangles {

    private record Edge(int from, int to) {}

    private final int                lowX, lowY;
    private final long               divisor;   // common to all places, seen from the lowest: small numbers for the circle test
    private final long[][]           corners;   // the places in these numbers, in the order they came into the mesh
    private final List<int[]>        places = new ArrayList<>();
    private final Map<Long, Integer> number = new HashMap<>();
    private final Set<Edge>          sides  = new HashSet<>();   // both directions
    private final Set<Edge>          border = new HashSet<>();   // both directions, a part of sides
    private final byte[][]           seen;      // 0 not asked, 1 yes, 2 no
    private final boolean            small;     // the circle test fits in a long

    /** All triangles, each counter-clockwise, those inside footprints too. */
    static List<int[][]> of(BaseLayout layout, List<int[]> without) {return new GroundTriangles(layout, without).grow(layout);}

    private GroundTriangles(BaseLayout layout, List<int[]> without) {
        Set<Long> left = new HashSet<>();
        for (int[] c : without) {left.add(key(c));}
        for (BaseLayout.Footprint f : layout.footprints()) {for (int[] c : f.made()) {add(c, left);}}
        for (int[][] line : layout.ground()) {for (int i = line.length; i-- > 0; ) {add(line[i], left);}}
        List<int[]> all = new ArrayList<>(without);
        all.addAll(places);
        lowX = all.stream().mapToInt(p -> p[0]).min().orElse(0);
        lowY = all.stream().mapToInt(p -> p[1]).min().orElse(0);
        long common = 0;
        for (int[] p : all) {common = gcd(gcd(common, p[0] - (long) lowX), p[1] - (long) lowY);}
        divisor = Math.max(1, common);
        corners = places.stream().map(this::scaled).toArray(long[][]::new);
        small   = all.stream().map(this::scaled).allMatch(p -> p[0] < 1 << 13 && p[1] < 1 << 13);
        seen    = new byte[corners.length][corners.length];
        for (BaseLayout.Footprint f : layout.footprints()) {addSides(f.ring(), sides);}
        for (int[][] line : layout.ground()) {addSides(line, border);}
        sides.addAll(border);
    }

    private long[] scaled(int[] p) {return new long[]{(p[0] - (long) lowX) / divisor, (p[1] - (long) lowY) / divisor};}

    private void add(int[] c, Set<Long> without) {
        if (!without.contains(key(c)) && number.putIfAbsent(key(c), places.size()) == null) {places.add(c);}
    }

    /** A side may carry corners of a neighbour that touches it: it is then several edges. */
    private void addSides(int[][] ring, Set<Edge> to) {
        for (int i = 0; i < ring.length; i++) {
            long[] a = scaled(ring[i]), b = scaled(ring[(i + 1) % ring.length]);
            List<Integer> on = new ArrayList<>();
            for (int p = 0; p < corners.length; p++) {if (on(a, b, corners[p])) {on.add(p);}}
            on.sort(Comparator.comparingLong(p -> Math.abs(corners[p][0] - a[0]) + Math.abs(corners[p][1] - a[1])));
            for (int k = 1; k < on.size(); k++) {
                to.add(new Edge(on.get(k - 1), on.get(k)));
                to.add(new Edge(on.get(k), on.get(k - 1)));
            }
        }
    }

    private List<int[][]> grow(BaseLayout layout) {
        List<int[][]> found = new ArrayList<>();
        Set<Edge>     done  = new HashSet<>();
        Deque<Edge>   todo  = new ArrayDeque<>();
        for (int[][] line : layout.ground()) {
            for (int i = 0; i < line.length; i++) {
                Integer a = number.get(key(line[i])), b = number.get(key(line[(i + 1) % line.length]));
                if (a != null && b != null && border.contains(new Edge(a, b))) {todo.add(new Edge(a, b));}
            }
        }
        while (!todo.isEmpty()) {
            Edge e = todo.pop();
            if (!done.add(e)) {continue;}
            int a = e.from, b = e.to, best = -1;
            for (int c = 0; c < corners.length; c++) {
                if (turn(corners[a], corners[b], corners[c]) > 0 && (best < 0 || inCircle(a, b, best, c)) && sees(a, c) && sees(b, c)) {best = c;}
            }
            if (best < 0) {continue;}   // beyond the edge of the ground
            found.add(new int[][]{places.get(a), places.get(b), places.get(best)});
            done.add(new Edge(b, best));
            done.add(new Edge(best, a));
            for (Edge next : new Edge[]{new Edge(b, a), new Edge(best, b), new Edge(a, best)}) {if (!border.contains(next)) {todo.push(next);}}
        }
        return found;
    }

    private boolean sees(int a, int b) {
        if (seen[a][b] == 0) {seen[a][b] = seen[b][a] = (byte) (looks(a, b) ? 1 : 2);}
        return seen[a][b] == 1;
    }

    private boolean looks(int a, int b) {
        if (sides.contains(new Edge(a, b))) {return true;}
        for (Edge s : sides) {
            if (s.from < s.to && cross(corners[a], corners[b], corners[s.from], corners[s.to])) {return false;}
        }
        for (int p = 0; p < corners.length; p++) {
            if (p != a && p != b && on(corners[a], corners[b], corners[p])) {return false;}
        }
        return true;
    }

    /**
     * Whether d lies inside the circle through a, b and c, which turn left. On the circle: as if every corner lay a trace outside, the later
     * it came the more, and far more than all before it.
     */
    private boolean inCircle(int a, int b, int c, int d) {
        int[]    v = {a, b, c};
        long[][] m = new long[3][];
        for (int i = 0; i < 3; i++) {
            long x = corners[v[i]][0] - corners[d][0], y = corners[v[i]][1] - corners[d][1];
            m[i] = new long[]{x, y, x * x + y * y};
        }
        // what one unit of height at a, b and c adds; at d it is less all three
        long[] weight = {m[1][0] * m[2][1] - m[1][1] * m[2][0], m[0][1] * m[2][0] - m[0][0] * m[2][1], m[0][0] * m[1][1] - m[0][1] * m[1][0]};
        int    sign   = small ? Long.signum(m[0][2] * weight[0] + m[1][2] * weight[1] + m[2][2] * weight[2])
                              : big(m[0][2], weight[0]).add(big(m[1][2], weight[1])).add(big(m[2][2], weight[2])).signum();
        for (int bound = Integer.MAX_VALUE; sign == 0; ) {
            int last = -1;
            for (int p : new int[]{a, b, c, d}) {if (p < bound) {last = Math.max(last, p);}}
            if (last < 0) {return false;}
            sign  = Long.signum(last == a ? weight[0] : last == b ? weight[1] : last == c ? weight[2] : -(weight[0] + weight[1] + weight[2]));
            bound = last;
        }
        return sign > 0;
    }

    private static BigInteger big(long a, long b) {return BigInteger.valueOf(a).multiply(BigInteger.valueOf(b));}

    private static long turn(long[] a, long[] b, long[] c) {return (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]);}

    private static boolean on(long[] a, long[] b, long[] p) {
        return turn(a, b, p) == 0 && Math.min(a[0], b[0]) <= p[0] && p[0] <= Math.max(a[0], b[0])
               && Math.min(a[1], b[1]) <= p[1] && p[1] <= Math.max(a[1], b[1]);
    }

    private static boolean cross(long[] a, long[] b, long[] c, long[] d) {
        return Long.signum(turn(a, b, c)) * Long.signum(turn(a, b, d)) < 0 && Long.signum(turn(c, d, a)) * Long.signum(turn(c, d, b)) < 0;
    }

    private static long key(int[] p) {return (long) p[0] << 32 | p[1] & 0xffffffffL;}

    private static long gcd(long a, long b) {return b == 0 ? a : gcd(b, a % b);}
}
