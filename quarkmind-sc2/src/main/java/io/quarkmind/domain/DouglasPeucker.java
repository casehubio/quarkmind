package io.quarkmind.domain;

import java.util.ArrayList;
import java.util.List;

public final class DouglasPeucker {

    public static List<Point2d> simplify(List<Point2d> points, double epsilon) {
        if (points.size() <= 2) return new ArrayList<>(points);
        boolean[] keep = new boolean[points.size()];
        keep[0] = true;
        keep[points.size() - 1] = true;
        simplifyRange(points, 0, points.size() - 1, epsilon, keep);
        List<Point2d> result = new ArrayList<>();
        for (int i = 0; i < points.size(); i++) {
            if (keep[i]) result.add(points.get(i));
        }
        return result;
    }

    private static void simplifyRange(List<Point2d> points, int start, int end,
                                       double epsilon, boolean[] keep) {
        if (end - start < 2) return;
        double maxDist = 0;
        int maxIdx = start;
        Point2d a = points.get(start), b = points.get(end);
        for (int i = start + 1; i < end; i++) {
            double d = perpendicularDistance(points.get(i), a, b);
            if (d > maxDist) { maxDist = d; maxIdx = i; }
        }
        if (maxDist > epsilon) {
            keep[maxIdx] = true;
            simplifyRange(points, start, maxIdx, epsilon, keep);
            simplifyRange(points, maxIdx, end, epsilon, keep);
        }
    }

    private static double perpendicularDistance(Point2d p, Point2d a, Point2d b) {
        double dx = b.x() - a.x(), dy = b.y() - a.y();
        double len2 = dx * dx + dy * dy;
        if (len2 < 1e-10) {
            return Math.sqrt((p.x() - a.x()) * (p.x() - a.x()) +
                             (p.y() - a.y()) * (p.y() - a.y()));
        }
        double t = ((p.x() - a.x()) * dx + (p.y() - a.y()) * dy) / len2;
        t = Math.max(0, Math.min(1, t));
        double projX = a.x() + t * dx, projY = a.y() + t * dy;
        return Math.sqrt((p.x() - projX) * (p.x() - projX) +
                         (p.y() - projY) * (p.y() - projY));
    }
}
