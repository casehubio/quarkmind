package io.quarkmind.domain;

import java.util.*;

public final class ContourTracer {

    public record ContourResult(
        List<List<Point2d>> outerBoundaries,
        List<List<Point2d>> holes
    ) {}

    private static final int[][] DIRS4 = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
    private static final int[][] MOORE = {
        {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}
    };

    public static ContourResult trace(TerrainGrid grid) {
        int w = grid.width(), h = grid.height();

        List<List<Point2d>> outers = new ArrayList<>();
        List<List<Point2d>> holes = new ArrayList<>();

        boolean[][] visitedWalkable = new boolean[w][h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (grid.isWalkable(x, y) && !visitedWalkable[x][y]) {
                    Set<Long> region = floodFill(grid, x, y, true, visitedWalkable, w, h);
                    List<Point2d> boundary = traceMooreBoundary(grid, region, true, w, h);
                    if (boundary.size() >= 3) outers.add(boundary);
                }
            }
        }

        boolean[][] visitedNonWalkable = new boolean[w][h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (!grid.isWalkable(x, y) && !visitedNonWalkable[x][y]) {
                    Set<Long> region = new HashSet<>();
                    boolean touchesBorder = floodFillWithBorderCheck(
                        grid, x, y, visitedNonWalkable, region, w, h);
                    if (!touchesBorder && region.size() >= 1) {
                        List<Point2d> boundary = traceMooreBoundary(grid, region, false, w, h);
                        if (boundary.size() >= 3) holes.add(boundary);
                    }
                }
            }
        }

        return new ContourResult(outers, holes);
    }

    private static Set<Long> floodFill(TerrainGrid grid, int sx, int sy,
                                        boolean walkable, boolean[][] visited, int w, int h) {
        Set<Long> region = new HashSet<>();
        Deque<int[]> stack = new ArrayDeque<>();
        stack.push(new int[]{sx, sy});
        visited[sx][sy] = true;
        while (!stack.isEmpty()) {
            int[] c = stack.pop();
            region.add(key(c[0], c[1]));
            for (int[] d : DIRS4) {
                int nx = c[0] + d[0], ny = c[1] + d[1];
                if (nx >= 0 && nx < w && ny >= 0 && ny < h
                    && !visited[nx][ny] && grid.isWalkable(nx, ny) == walkable) {
                    visited[nx][ny] = true;
                    stack.push(new int[]{nx, ny});
                }
            }
        }
        return region;
    }

    private static boolean floodFillWithBorderCheck(TerrainGrid grid, int sx, int sy,
                                                     boolean[][] visited, Set<Long> region,
                                                     int w, int h) {
        boolean touchesBorder = false;
        Deque<int[]> stack = new ArrayDeque<>();
        stack.push(new int[]{sx, sy});
        visited[sx][sy] = true;
        while (!stack.isEmpty()) {
            int[] c = stack.pop();
            region.add(key(c[0], c[1]));
            if (c[0] == 0 || c[0] == w - 1 || c[1] == 0 || c[1] == h - 1) {
                touchesBorder = true;
            }
            for (int[] d : DIRS4) {
                int nx = c[0] + d[0], ny = c[1] + d[1];
                if (nx >= 0 && nx < w && ny >= 0 && ny < h
                    && !visited[nx][ny] && !grid.isWalkable(nx, ny)) {
                    visited[nx][ny] = true;
                    stack.push(new int[]{nx, ny});
                }
            }
        }
        return touchesBorder;
    }

    private static List<Point2d> traceMooreBoundary(TerrainGrid grid, Set<Long> region,
                                                     boolean isWalkable, int w, int h) {
        int startX = -1, startY = -1;
        for (long k : region) {
            int x = keyX(k), y = keyY(k);
            if (isBorderTile(x, y, region)) {
                if (startX == -1 || y < startY || (y == startY && x < startX)) {
                    startX = x;
                    startY = y;
                }
            }
        }
        if (startX == -1) return List.of();

        List<Point2d> boundary = new ArrayList<>();
        int cx = startX, cy = startY;
        int dir = 0;
        boolean first = true;

        do {
            boundary.add(new Point2d(cx + 0.5f, cy + 0.5f));
            int backtrack = (dir + 4) % 8;
            boolean found = false;
            for (int i = 1; i <= 8; i++) {
                int nd = (backtrack + i) % 8;
                int nx = cx + MOORE[nd][0];
                int ny = cy + MOORE[nd][1];
                if (region.contains(key(nx, ny)) && isBorderTile(nx, ny, region)) {
                    dir = nd;
                    cx = nx;
                    cy = ny;
                    found = true;
                    break;
                }
            }
            if (!found) break;
            first = false;
        } while (cx != startX || cy != startY);

        return boundary;
    }

    private static boolean isBorderTile(int x, int y, Set<Long> region) {
        for (int[] d : DIRS4) {
            if (!region.contains(key(x + d[0], y + d[1]))) return true;
        }
        return false;
    }

    private static long key(int x, int y) { return ((long) x << 32) | (y & 0xFFFFFFFFL); }
    private static int keyX(long k) { return (int) (k >> 32); }
    private static int keyY(long k) { return (int) (k & 0xFFFFFFFFL); }
}
