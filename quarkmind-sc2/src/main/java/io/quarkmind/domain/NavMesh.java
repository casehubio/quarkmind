package io.quarkmind.domain;

import java.util.List;

public record NavMesh(List<NavTriangle> triangles, int width, int height) {

    public static final class NavTriangle {
        private final Point2d a, b, c;
        private final Point2d centroid;
        private Portal[] portals;

        public NavTriangle(Point2d a, Point2d b, Point2d c) {
            this.a = a;
            this.b = b;
            this.c = c;
            this.centroid = new Point2d(
                (float) ((a.x() + b.x() + c.x()) / 3.0),
                (float) ((a.y() + b.y() + c.y()) / 3.0));
            this.portals = new Portal[0];
        }

        public Point2d a() { return a; }
        public Point2d b() { return b; }
        public Point2d c() { return c; }
        public Point2d centroid() { return centroid; }
        public Portal[] portals() { return portals; }
        void setPortals(Portal[] portals) { this.portals = portals; }

        public boolean contains(Point2d p) {
            double d1 = sign(p, a, b);
            double d2 = sign(p, b, c);
            double d3 = sign(p, c, a);
            boolean hasNeg = (d1 < 0) || (d2 < 0) || (d3 < 0);
            boolean hasPos = (d1 > 0) || (d2 > 0) || (d3 > 0);
            return !(hasNeg && hasPos);
        }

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

    public NavTriangle locate(Point2d point) {
        for (NavTriangle t : triangles) {
            if (t.contains(point)) return t;
        }
        return null;
    }
}
