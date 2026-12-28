package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.TerrainGrid;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * What stands round one town hall, and the ground it stands on: all that {@link PathFinder} has to know (#916). On the map, in
 * whole fp.
 *
 * <p>The order of the footprints is the order in which SC2 made them (their unit numbers). It decides how the mesh is cut where
 * four or more corners lie on one circle, and which corners of a target are left out.
 */
final class BaseLayout {

    /** The ground reaches this many tiles from the town hall, to each side. On TorchesAIE no walk differs between 14 and 24. */
    private static final int REACH = 16;
    private static final int TILE  = SC2Fixed.ONE;

    enum Kind {PATCH, GEYSER, TOWN_HALL}

    /**
     * @param ring the corners counter-clockwise
     * @param made the same corners in the order of SC2's {@code FootprintData.xml}
     */
    record Footprint(Kind kind, int x, int y, int[][] ring, int[][] made) {

        static Footprint patch(int x, int y) {
            int w = WorkerSimulation.PATCH_HW_FP, h = WorkerSimulation.PATCH_HH_FP;
            return new Footprint(Kind.PATCH, x, y, at(x, y, 1, new int[][]{{-w, -h}, {w, -h}, {w, h}, {-w, h}}),
                                 at(x, y, 1, new int[][]{{-w, -h}, {-w, h}, {w, h}, {w, -h}}));
        }

        static Footprint townHall(int x, int y) {
            int w = WorkerSimulation.NEXUS_HW_FP, h = WorkerSimulation.NEXUS_HH_FP, a = w - WorkerSimulation.NEXUS_CHAMFER_FP, b = h - WorkerSimulation.NEXUS_CHAMFER_FP;
            return new Footprint(Kind.TOWN_HALL, x, y, at(x, y, 1, new int[][]{{-a, -h}, {a, -h}, {w, -b}, {w, b}, {a, h}, {-a, h}, {-w, b}, {-w, -b}}),
                                 at(x, y, 1, new int[][]{{-a, -h}, {-w, -b}, {-w, b}, {-a, h}, {a, h}, {w, b}, {w, -b}, {a, -h}}));
        }

        /** FootprintGeyserRounded: a square of 2 x 2 tiles with a slanted ear on each corner. In quarter tiles. */
        static Footprint geyser(int x, int y) {
            return new Footprint(Kind.GEYSER, x, y,
                                 at(x, y, TILE / 4, new int[][]{{2, -4}, {3, -5}, {5, -3}, {4, -2}, {4, 2}, {5, 3}, {3, 5}, {2, 4},
                                                                {-2, 4}, {-3, 5}, {-5, 3}, {-4, 2}, {-4, -2}, {-5, -3}, {-3, -5}, {-2, -4}}),
                                 at(x, y, TILE / 4, new int[][]{{-2, -4}, {2, -4}, {-2, 4}, {2, 4}, {-4, -2}, {-4, 2}, {4, -2}, {4, 2},
                                                                {-5, 3}, {-3, 5}, {-5, -3}, {3, 5}, {-3, -5}, {5, 3}, {3, -5}, {5, -3}}));
        }

        private static int[][] at(int x, int y, int unit, int[][] corners) {
            for (int[] c : corners) {
                c[0] = x + c[0] * unit;
                c[1] = y + c[1] * unit;
            }
            return corners;
        }

        /** Centre and half sizes, as {@link ClearancePush} takes them. Of a patch only. */
        int[] box() {return new int[]{x, y, WorkerSimulation.PATCH_HW_FP, WorkerSimulation.PATCH_HH_FP};}

        /** Whether the middle of a tile lies under it. */
        private boolean covers(int tileX, int tileY) {
            int px = tileX * TILE + TILE / 2, py = tileY * TILE + TILE / 2, left = px, right = px, low = py, high = py;
            for (int[] c : ring) {
                left  = Math.min(left, c[0]);
                right = Math.max(right, c[0]);
                low   = Math.min(low, c[1]);
                high  = Math.max(high, c[1]);
            }
            return left < px && px < right && low < py && py < high;
        }
    }

    private final List<Footprint>             footprints;
    private final List<int[][]>               ground;
    private final Map<Footprint, PathFinder>  finders = new IdentityHashMap<>();

    private BaseLayout(List<Footprint> footprints, List<int[][]> ground) {
        this.footprints = List.copyOf(footprints);
        this.ground     = ground;
    }

    /**
     * @param inOrderMade the town hall, one, and the patches and geysers round it
     * @param terrain     null when the ground is not known: then it is open on all sides
     */
    static BaseLayout of(List<Footprint> inOrderMade, TerrainGrid terrain) {
        return new BaseLayout(inOrderMade, outlines(inOrderMade, terrain));
    }

    /** The same ground when a patch is mined out. */
    BaseLayout without(Footprint minedOut) {
        return new BaseLayout(footprints.stream().filter(f -> f != minedOut).toList(), ground);
    }

    List<Footprint> footprints() {return footprints;}

    /** The outlines of the ground, corners in order with the ground on the left. */
    List<int[][]> ground() {return ground;}

    Footprint townHall() {return footprints.stream().filter(f -> f.kind == Kind.TOWN_HALL).findFirst().orElseThrow();}

    /** The way to one of the footprints. The mesh is built once, when it is first asked for. */
    synchronized PathFinder to(Footprint target) {return finders.computeIfAbsent(target, t -> new PathFinder(this, t));}

    // ---- the ground ----

    /**
     * Whole tiles that a worker can reach from the town hall, the tiles under footprints among them. Every inner corner of the
     * outline is cut at 45 degrees, one tile along each wall, as SC2 does it (physics doc §0, chunk T).
     */
    private static List<int[][]> outlines(List<Footprint> footprints, TerrainGrid terrain) {
        Footprint   hall  = footprints.stream().filter(f -> f.kind == Kind.TOWN_HALL).findFirst().orElseThrow();
        int         hx    = Math.floorDiv(hall.x, TILE), hy = Math.floorDiv(hall.y, TILE);
        Set<Long>   tiles = new HashSet<>();
        Deque<int[]> todo = new ArrayDeque<>(List.of(new int[]{hx, hy}));
        while (!todo.isEmpty()) {
            int[] t = todo.pop();
            int   x = t[0], y = t[1];
            if (Math.abs(x - hx) > REACH || Math.abs(y - hy) > REACH || tiles.contains(key(x, y))) {continue;}
            if (terrain != null && terrain.heightAt(x, y) == TerrainGrid.Height.WALL && footprints.stream().noneMatch(f -> f.covers(x, y))) {continue;}
            tiles.add(key(x, y));
            Collections.addAll(todo, new int[]{x + 1, y}, new int[]{x - 1, y}, new int[]{x, y + 1}, new int[]{x, y - 1});
        }
        Map<Long, List<int[]>> sides = new TreeMap<>();   // from a corner of a tile to the next one, the ground on the left
        for (long k : tiles) {
            int x = x(k), y = y(k);
            if (!tiles.contains(key(x, y - 1))) {side(sides, x, y, x + 1, y);}
            if (!tiles.contains(key(x + 1, y))) {side(sides, x + 1, y, x + 1, y + 1);}
            if (!tiles.contains(key(x, y + 1))) {side(sides, x + 1, y + 1, x, y + 1);}
            if (!tiles.contains(key(x - 1, y))) {side(sides, x, y + 1, x, y);}
        }
        List<int[][]> out = new ArrayList<>();
        while (!sides.isEmpty()) {
            long        start = sides.keySet().iterator().next();
            List<int[]> line  = new ArrayList<>(List.of(new int[]{x(start), y(start)}));
            for (int[] next = follow(sides, line); next != null; next = follow(sides, line)) {line.add(next);}
            line.remove(line.size() - 1);   // the start again
            List<int[]> cut = bends(line, false);
            cut = bends(cut, true);
            if (cut.size() > 2) {out.add(cut.stream().map(p -> new int[]{p[0] * TILE, p[1] * TILE}).toArray(int[][]::new));}
        }
        return List.copyOf(out);
    }

    /** Where two tiles of ground meet at a corner only, the outline turns left and stays at its own tile. */
    private static int[] follow(Map<Long, List<int[]>> sides, List<int[]> line) {
        int[]       at   = line.get(line.size() - 1);
        List<int[]> next = sides.get(key(at[0], at[1]));
        if (next == null) {return null;}
        int pick = 0;
        if (next.size() > 1 && line.size() > 1) {
            int[] before = line.get(line.size() - 2);
            pick = turn(before, at, next.get(0)) > 0 ? 0 : 1;
        }
        int[] to = next.remove(pick);
        if (next.isEmpty()) {sides.remove(key(at[0], at[1]));}
        return to;
    }

    private static void side(Map<Long, List<int[]>> sides, int x0, int y0, int x1, int y1) {
        sides.computeIfAbsent(key(x0, y0), k -> new ArrayList<>(2)).add(new int[]{x1, y1});
    }

    /** The places where the line turns; or, on a line with a place on every tile, all but the inner corners. */
    private static List<int[]> bends(List<int[]> line, boolean onlyTurns) {
        List<int[]> out = new ArrayList<>();
        for (int i = 0, n = line.size(); i < n; i++) {
            int turn = turn(line.get((i + n - 1) % n), line.get(i), line.get((i + 1) % n));
            if (onlyTurns ? turn != 0 : turn >= 0) {out.add(line.get(i));}
        }
        return out;
    }

    private static int turn(int[] a, int[] b, int[] c) {return Integer.signum((b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]));}

    private static long key(int x, int y) {return (long) x << 32 | y & 0xffffffffL;}

    private static int x(long key) {return (int) (key >> 32);}

    private static int y(long key) {return (int) key;}
}
