package io.quarkmind.domain;

import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.LinearRing;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.triangulate.polygon.ConstrainedDelaunayTriangulator;
import org.locationtech.jts.triangulate.tri.Tri;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public final class NavMeshBuilder {

    private static final double EPSILON = 0.25;
    private static final double HOLE_EXPANSION = 0;
    private static final double RECT_HOLE_INSET = 0.4;

    public record RectHole(float cx, float cy, float hw, float hh) {}


    public static NavMesh build(TerrainGrid grid) {
        return build(grid, EPSILON, 0);
    }

    public static NavMesh build(TerrainGrid grid, List<RectHole> rectHoles) {
        return build(grid, EPSILON, 0, rectHoles);
    }

    public static NavMesh build(TerrainGrid grid, double epsilon) {
        return build(grid, epsilon, 0);
    }

    public static NavMesh build(TerrainGrid grid, double epsilon, double clearance) {
        return build(grid, epsilon, clearance, List.of());
    }

    public static NavMesh build(TerrainGrid grid, double epsilon, double clearance, List<RectHole> rectHoles) {
        ContourTracer.ContourResult contour = ContourTracer.trace(grid);
        if (contour.outerBoundaries().isEmpty()) {
            return new NavMesh(List.of(), grid.width(), grid.height());
        }

        GeometryFactory           gf           = new GeometryFactory();
        List<NavMesh.NavTriangle> allTriangles = new ArrayList<>();

        for (List<Point2d> outer : contour.outerBoundaries()) {
            List<Point2d> simplified = DouglasPeucker.simplify(outer, epsilon);
            if (simplified.size() < 3) {continue;}

            LinearRing outerRing = gf.createLinearRing(toClosedRing(simplified));

            org.locationtech.jts.geom.Geometry outerGeom = gf.createPolygon(outerRing);
            List<LinearRing>                   holeRings = new ArrayList<>();
            for (List<Point2d> hole : contour.holes()) {
                List<Point2d> simplifiedHole = DouglasPeucker.simplify(hole, epsilon);
                if (simplifiedHole.size() < 3) {continue;}
                LinearRing holeRing = gf.createLinearRing(toClosedRing(simplifiedHole));
                if (HOLE_EXPANSION > 0) {
                    Polygon holePoly = gf.createPolygon(holeRing);
                    org.locationtech.jts.geom.Geometry expanded = holePoly.buffer(HOLE_EXPANSION, 1);
                    if (expanded.isEmpty() || !(expanded instanceof Polygon ep)) {continue;}
                    holeRing = (LinearRing) ep.getExteriorRing();
                }
                if (outerGeom.contains(gf.createPolygon(holeRing))) {
                    holeRings.add(holeRing);
                }
            }

            for (RectHole rh : rectHoles) {
                double hw = rh.hw() - RECT_HOLE_INSET;
                double hh = rh.hh() - RECT_HOLE_INSET;
                if (hw <= 0 || hh <= 0) continue;
                Coordinate[] coords = new Coordinate[] {
                    new Coordinate(rh.cx() - hw, rh.cy() - hh),
                    new Coordinate(rh.cx() + hw, rh.cy() - hh),
                    new Coordinate(rh.cx() + hw, rh.cy() + hh),
                    new Coordinate(rh.cx() - hw, rh.cy() + hh),
                    new Coordinate(rh.cx() - hw, rh.cy() - hh),
                };
                LinearRing ring = gf.createLinearRing(coords);
                if (outerGeom.contains(gf.createPolygon(ring))) {
                    holeRings.add(ring);
                }
            }

            Polygon polygon = gf.createPolygon(outerRing,
                                               holeRings.toArray(new LinearRing[0]));

            org.locationtech.jts.geom.Geometry navigable = clearance > 0
                                                           ? polygon.buffer(-clearance, 1)
                                                           : polygon;
            if (navigable.isEmpty()) {continue;}

            for (int gi = 0; gi < navigable.getNumGeometries(); gi++) {
                org.locationtech.jts.geom.Geometry component = navigable.getGeometryN(gi);
                if (!(component instanceof Polygon navPoly)) {continue;}
                if (navPoly.isEmpty()) {continue;}

                ConstrainedDelaunayTriangulator cdt  = new ConstrainedDelaunayTriangulator(navPoly);
                List<Tri>                       tris = cdt.getTriangles();

                Map<Tri, NavMesh.NavTriangle> triMap = new IdentityHashMap<>();
                for (Tri tri : tris) {
                    Coordinate c0 = tri.getCoordinate(0);
                    Coordinate c1 = tri.getCoordinate(1);
                    Coordinate c2 = tri.getCoordinate(2);
                    NavMesh.NavTriangle nt = new NavMesh.NavTriangle(
                            new Point2d((float) c0.x, (float) c0.y),
                            new Point2d((float) c1.x, (float) c1.y),
                            new Point2d((float) c2.x, (float) c2.y));
                    triMap.put(tri, nt);
                }

                for (Tri tri : tris) {
                    NavMesh.NavTriangle  nt      = triMap.get(tri);
                    List<NavMesh.Portal> portals = new ArrayList<>();
                    for (int edge = 0; edge < 3; edge++) {
                        Tri adj = tri.getAdjacent(edge);
                        if (adj != null) {
                            NavMesh.NavTriangle adjNt = triMap.get(adj);
                            if (adjNt != null) {
                                Coordinate es = tri.getCoordinate(edge);
                                Coordinate ee = tri.getCoordinate((edge + 1) % 3);
                                portals.add(new NavMesh.Portal(
                                        new Point2d((float) es.x, (float) es.y),
                                        new Point2d((float) ee.x, (float) ee.y),
                                        adjNt));
                            }
                        }
                    }
                    nt.setPortals(portals.toArray(new NavMesh.Portal[0]));
                }

                for (Tri tri : tris) {
                    allTriangles.add(triMap.get(tri));
                }
            }
        }

        return new NavMesh(allTriangles, grid.width(), grid.height());
    }


    private static Coordinate[] toClosedRing(List<Point2d> points) {
        Coordinate[] coords = new Coordinate[points.size() + 1];
        for (int i = 0; i < points.size(); i++) {
            coords[i] = new Coordinate(points.get(i).x(), points.get(i).y());
        }
        coords[points.size()] = coords[0];
        return coords;
    }
}
