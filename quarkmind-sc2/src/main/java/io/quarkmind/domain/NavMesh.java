package io.quarkmind.domain;

import java.util.ArrayList;
import java.util.List;

public record NavMesh(List<NavTriangle> triangles, int width, int height, SpatialIndex index) {

    private static final int CELL_SIZE = 8;

    public NavMesh(List<NavTriangle> triangles, int width, int height) {
        this(triangles, width, height, SpatialIndex.build(triangles, width, height, CELL_SIZE));
    }

    public static final class NavTriangle {
        private final Point2d a, b, c;
        private final Point2d  centroid;
        private       Portal[] portals;

        public NavTriangle(Point2d a, Point2d b, Point2d c) {
            this.a        = a;
            this.b        = b;
            this.c        = c;
            this.centroid = new Point2d(
                    (float) ((a.x() + b.x() + c.x()) / 3.0),
                    (float) ((a.y() + b.y() + c.y()) / 3.0));
            this.portals  = new Portal[0];
        }

        public Point2d a()                {return a;}

        public Point2d b()                {return b;}

        public Point2d c()                {return c;}

        public Point2d centroid()         {return centroid;}

        public Portal[] portals()         {return portals;}

        void setPortals(Portal[] portals) {this.portals = portals;}

        public boolean contains(Point2d p) {
            double  d1     = sign(p, a, b);
            double  d2     = sign(p, b, c);
            double  d3     = sign(p, c, a);
            boolean hasNeg = (d1 < 0) || (d2 < 0) || (d3 < 0);
            boolean hasPos = (d1 > 0) || (d2 > 0) || (d3 > 0);
            return !(hasNeg && hasPos);
        }

        float minX() {return Math.min(a.x(), Math.min(b.x(), c.x()));}

        float maxX() {return Math.max(a.x(), Math.max(b.x(), c.x()));}

        float minY() {return Math.min(a.y(), Math.min(b.y(), c.y()));}

        float maxY() {return Math.max(a.y(), Math.max(b.y(), c.y()));}

        private static double sign(Point2d p1, Point2d p2, Point2d p3) {
            return (p1.x() - p3.x()) * (p2.y() - p3.y())
                   - (p2.x() - p3.x()) * (p1.y() - p3.y());
        }
    }

    public record Portal(Point2d left, Point2d right, NavTriangle neighbor) {
        public Point2d midpoint() {
            return new Point2d((left.x() + right.x()) / 2f, (left.y() + right.y()) / 2f);
        }
    }

    static final class SpatialIndex {
        private final NavTriangle[][] cells;
        private final int             cols;
        private final int             cellSize;

        private SpatialIndex(NavTriangle[][] cells, int cols, int cellSize) {
            this.cells    = cells;
            this.cols     = cols;
            this.cellSize = cellSize;
        }

        static SpatialIndex build(List<NavTriangle> triangles, int width, int height, int cellSize) {
            int cols = (width + cellSize - 1) / cellSize;
            int rows = (height + cellSize - 1) / cellSize;
            @SuppressWarnings("unchecked")
            List<NavTriangle>[] buckets = new List[cols * rows];

            for (NavTriangle t : triangles) {
                int minCol = Math.max(0, (int) (t.minX() / cellSize));
                int maxCol = Math.min(cols - 1, (int) (t.maxX() / cellSize));
                int minRow = Math.max(0, (int) (t.minY() / cellSize));
                int maxRow = Math.min(rows - 1, (int) (t.maxY() / cellSize));
                for (int r = minRow; r <= maxRow; r++) {
                    for (int c = minCol; c <= maxCol; c++) {
                        int idx = r * cols + c;
                        if (buckets[idx] == null) {buckets[idx] = new ArrayList<>();}
                        buckets[idx].add(t);
                    }
                }
            }

            NavTriangle[][] cells = new NavTriangle[cols * rows][];
            for (int i = 0; i < buckets.length; i++) {
                cells[i] = buckets[i] == null ? new NavTriangle[0] : buckets[i].toArray(new NavTriangle[0]);
            }
            return new SpatialIndex(cells, cols, cellSize);
        }

        NavTriangle locate(Point2d point) {
            int col = (int) (point.x() / cellSize);
            int row = (int) (point.y() / cellSize);
            if (col < 0 || row < 0) {return null;}
            int idx = row * cols + col;
            if (idx < 0 || idx >= cells.length) {return null;}
            for (NavTriangle t : cells[idx]) {
                if (t.contains(point)) {return t;}
            }
            return null;
        }
    }

    public NavTriangle locate(Point2d point) {
        return index.locate(point);
    }
}
