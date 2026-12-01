package io.quarkmind.domain;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DouglasPeuckerTest {

    @Test
    void straightLineCollapsesToEndpoints() {
        List<Point2d> line = List.of(
            new Point2d(0, 0), new Point2d(1, 0), new Point2d(2, 0),
            new Point2d(3, 0), new Point2d(4, 0));
        List<Point2d> result = DouglasPeucker.simplify(line, 0.5);
        assertEquals(2, result.size(), "Collinear points should collapse");
        assertEquals(new Point2d(0, 0), result.get(0));
        assertEquals(new Point2d(4, 0), result.get(1));
    }

    @Test
    void preservesCornerOnLShape() {
        List<Point2d> lshape = List.of(
            new Point2d(0, 0), new Point2d(5, 0), new Point2d(5, 3),
            new Point2d(2, 3), new Point2d(2, 5), new Point2d(0, 5));
        List<Point2d> result = DouglasPeucker.simplify(lshape, 0.5);
        assertEquals(lshape.size(), result.size(), "All corners are significant");
    }

    @Test
    void twoPointsUnchanged() {
        List<Point2d> line = List.of(new Point2d(0, 0), new Point2d(10, 10));
        List<Point2d> result = DouglasPeucker.simplify(line, 1.0);
        assertEquals(2, result.size());
    }

    @Test
    void reducesTorchesAIEVertices() {
        var opt = io.quarkmind.sc2.replay.MapTerrainCache.loadFromClasspath("terrain/Torches AIE.pathgrid");
        assertTrue(opt.isPresent());
        ContourTracer.ContourResult contour = ContourTracer.trace(opt.get());
        List<Point2d> outer = contour.outerBoundaries().get(0);
        int original = outer.size();
        List<Point2d> simplified = DouglasPeucker.simplify(outer, 0.25);
        assertTrue(simplified.size() < original,
            String.format("Should reduce vertices: %d → %d", original, simplified.size()));
        assertTrue(simplified.size() >= 10, "Should retain enough vertices for shape");
        System.out.printf("TorchesAIE outer: %d → %d vertices (%.0f%% reduction)%n",
            original, simplified.size(), 100.0 * (1 - (double) simplified.size() / original));
    }
}
