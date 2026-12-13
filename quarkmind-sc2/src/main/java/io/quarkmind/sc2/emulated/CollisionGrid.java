package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

class CollisionGrid {
    private final double cellSize;
    private final Map<Long, List<Integer>> cells = new HashMap<>();

    CollisionGrid(double cellSize) {
        this.cellSize = cellSize;
    }

    void rebuild(List<PhysicsBody> bodies) {
        cells.clear();
        for (int i = 0; i < bodies.size(); i++) {
            PhysicsBody b = bodies.get(i);
            double      r = b.collisionRadius();
            if (r <= 0) {continue;}
            double x     = b.position().x();
            double y     = b.position().y();
            int    minCx = (int) Math.floor((x - r) / cellSize);
            int    maxCx = (int) Math.floor((x + r) / cellSize);
            int    minCy = (int) Math.floor((y - r) / cellSize);
            int    maxCy = (int) Math.floor((y + r) / cellSize);
            for (int cx = minCx; cx <= maxCx; cx++) {
                for (int cy = minCy; cy <= maxCy; cy++) {
                    long key = ((long) cx << 32) | ((long) cy & 0xFFFFFFFFL);
                    cells.computeIfAbsent(key, k -> new ArrayList<>()).add(i);
                }
            }
        }
    }

    List<long[]> findOverlappingPairs(List<PhysicsBody> bodies) {
        Set<Long> seen = new HashSet<>();
        List<long[]> result = new ArrayList<>();
        for (List<Integer> cell : cells.values()) {
            for (int a = 0; a < cell.size(); a++) {
                for (int b = a + 1; b < cell.size(); b++) {
                    int i = cell.get(a);
                    int j = cell.get(b);
                    int lo = Math.min(i, j);
                    int hi = Math.max(i, j);
                    long pairKey = ((long) lo << 32) | ((long) hi & 0xFFFFFFFFL);
                    if (!seen.add(pairKey)) continue;
                    PhysicsBody ba = bodies.get(i);
                    PhysicsBody bb = bodies.get(j);
                    double dist = distance(ba.position(), bb.position());
                    double minDist = ba.collisionRadius() + bb.collisionRadius();
                    if (dist < minDist) {
                        result.add(new long[]{lo, hi});
                    }
                }
            }
        }
        result.sort((x, y) -> {
            int c = Long.compare(x[0], y[0]);
            return c != 0 ? c : Long.compare(x[1], y[1]);
        });
        return result;
    }

    private static double distance(Point2d a, Point2d b) {
        double dx = a.x() - b.x();
        double dy = a.y() - b.y();
        return Math.sqrt(dx * dx + dy * dy);
    }
}
