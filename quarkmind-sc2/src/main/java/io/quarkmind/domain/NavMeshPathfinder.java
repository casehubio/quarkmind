package io.quarkmind.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

public final class NavMeshPathfinder {

    private final NavMesh mesh;
    private final TerrainGrid grid;

    public NavMeshPathfinder(NavMesh mesh, TerrainGrid grid) {
        this.mesh = mesh;
        this.grid = grid;
    }

    public NavMesh mesh() {return mesh;}


    public List<Point2d> findPath(Point2d from, Point2d to) {
        NavMesh.NavTriangle startTri = mesh.locate(from);
        NavMesh.NavTriangle goalTri  = mesh.locate(to);
        if (startTri == null || goalTri == null) {return List.of();}
        if (startTri == goalTri) {return List.of(to);}

        List<NavMesh.Portal> portalSequence = aStarTriangles(startTri, goalTri, to);
        if (portalSequence == null) {return List.of();}

        return funnelFilter(from, to, portalSequence);
    }


    private List<NavMesh.Portal> aStarTriangles(NavMesh.NavTriangle start,
                                                  NavMesh.NavTriangle goal,
                                                  Point2d goalPoint) {
        record Node(NavMesh.NavTriangle tri, double g, NavMesh.Portal portal, Node parent) {}

        Map<NavMesh.NavTriangle, Double> best = new HashMap<>();
        PriorityQueue<Node> open = new PriorityQueue<>(
            Comparator.comparingDouble(n -> n.g() + heuristic(n.tri(), goalPoint)));
        open.add(new Node(start, 0, null, null));
        best.put(start, 0.0);

        while (!open.isEmpty()) {
            Node cur = open.poll();
            if (cur.tri() == goal) {
                List<NavMesh.Portal> portals = new ArrayList<>();
                for (Node n = cur; n.portal() != null; n = n.parent()) {
                    portals.add(n.portal());
                }
                Collections.reverse(portals);
                return portals;
            }

            if (cur.g() > best.getOrDefault(cur.tri(), Double.MAX_VALUE)) continue;

            for (NavMesh.Portal portal : cur.tri().portals()) {
                Point2d mid = portal.midpoint();
                if (!grid.isWalkable((int) mid.x(), (int) mid.y())) continue;

                double edgeCost = portalDistance(cur.tri(), portal)
                    * averageMovementCost(cur.tri().centroid(), mid);
                double newG = cur.g() + edgeCost;

                if (newG < best.getOrDefault(portal.neighbor(), Double.MAX_VALUE)) {
                    best.put(portal.neighbor(), newG);
                    open.add(new Node(portal.neighbor(), newG, portal, cur));
                }
            }
        }
        return null;
    }

    private double heuristic(NavMesh.NavTriangle tri, Point2d goal) {
        Point2d c = tri.centroid();
        return Math.sqrt((c.x() - goal.x()) * (c.x() - goal.x()) +
                         (c.y() - goal.y()) * (c.y() - goal.y()));
    }

    private double portalDistance(NavMesh.NavTriangle from, NavMesh.Portal portal) {
        Point2d fc = from.centroid();
        Point2d pm = portal.midpoint();
        return Math.sqrt((fc.x() - pm.x()) * (fc.x() - pm.x()) +
                         (fc.y() - pm.y()) * (fc.y() - pm.y()));
    }

    private double averageMovementCost(Point2d a, Point2d b) {
        double dx = b.x() - a.x(), dy = b.y() - a.y();
        double dist = Math.sqrt(dx * dx + dy * dy);
        if (dist < 0.5) return grid.movementCost((int) a.x(), (int) a.y());
        int samples = Math.max(2, (int) (dist / 0.5));
        double totalCost = 0;
        for (int i = 0; i <= samples; i++) {
            double t = (double) i / samples;
            int sx = (int) (a.x() + t * dx), sy = (int) (a.y() + t * dy);
            totalCost += grid.movementCost(sx, sy);
        }
        return totalCost / (samples + 1);
    }

    private List<Point2d> funnelFilter(Point2d start, Point2d end,
                                        List<NavMesh.Portal> portals) {
        List<Point2d> path = new ArrayList<>();

        List<Point2d[]> portalList = new ArrayList<>();
        portalList.add(new Point2d[]{start, start});
        for (NavMesh.Portal p : portals) {
            Point2d l = p.left(), r = p.right();
            Point2d mid = p.midpoint();
            Point2d nc = p.neighbor().centroid();
            double cross = (nc.x() - mid.x()) * (r.y() - l.y())
                         - (nc.y() - mid.y()) * (r.x() - l.x());
            if (cross < 0) { Point2d tmp = l; l = r; r = tmp; }
            portalList.add(new Point2d[]{l, r});
        }
        portalList.add(new Point2d[]{end, end});

        Point2d apex = start;
        Point2d left = start, right = start;
        int apexIdx = 0, leftIdx = 0, rightIdx = 0;

        for (int i = 1; i < portalList.size(); i++) {
            Point2d newLeft = portalList.get(i)[0];
            Point2d newRight = portalList.get(i)[1];

            if (triarea2(apex, right, newRight) <= 0) {
                if (apex.equals(right) || triarea2(apex, left, newRight) > 0) {
                    right = newRight;
                    rightIdx = i;
                } else {
                    path.add(left);
                    apex = left;
                    apexIdx = leftIdx;
                    left = apex;
                    right = apex;
                    leftIdx = apexIdx;
                    rightIdx = apexIdx;
                    i = apexIdx;
                    continue;
                }
            }

            if (triarea2(apex, left, newLeft) >= 0) {
                if (apex.equals(left) || triarea2(apex, right, newLeft) < 0) {
                    left = newLeft;
                    leftIdx = i;
                } else {
                    path.add(right);
                    apex = right;
                    apexIdx = rightIdx;
                    left = apex;
                    right = apex;
                    leftIdx = apexIdx;
                    rightIdx = apexIdx;
                    i = apexIdx;
                    continue;
                }
            }
        }

        // The goal can itself be a funnel corner; a repeated goal would look like a waypoint before the final target.
        if (path.isEmpty() || !path.getLast().equals(end)) {path.add(end);}
        return path;
    }

    private static double triarea2(Point2d a, Point2d b, Point2d c) {
        return (b.x() - a.x()) * (c.y() - a.y()) - (c.x() - a.x()) * (b.y() - a.y());
    }
}
