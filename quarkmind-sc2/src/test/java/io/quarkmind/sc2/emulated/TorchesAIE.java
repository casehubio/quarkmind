package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.Resource;
import io.quarkmind.domain.TerrainGrid;
import io.quarkmind.sc2.emulated.BaseLayout.Footprint;
import io.quarkmind.sc2.replay.MapTerrainCache;

import java.util.ArrayList;
import java.util.List;

/**
 * The start bases of TorchesAIE as SC2 has them: patches P0 to P7, the two geysers, the ground. The bottom base is the top one with y
 * mirrored to 208 - y, except for the order in which SC2 made the resources: that is another one on each base (their unit
 * numbers, the same in every recording).
 */
final class TorchesAIE {

    private static final float[][] PATCHES = {{125, 165.5f}, {131, 159.5f}, {131, 161.5f}, {126, 166.5f},
                                              {130, 164.5f}, {129, 165.5f}, {132, 160.5f}, {131, 163.5f}};
    private static final float[][] GEYSERS = {{121.5f, 166.5f}, {131.5f, 156.5f}};
    private static final List<String> MADE_TOP    = List.of("P3", "P2", "P4", "P1", "G0", "P6", "P7", "P5", "G1", "P0");
    private static final List<String> MADE_BOTTOM = List.of("P3", "P1", "P0", "P4", "G0", "P5", "P2", "P6", "G1", "P7");

    private static final TerrainGrid  GRID   = MapTerrainCache.loadFromClasspath("terrain/Torches AIE.pathgrid").orElseThrow();
    private static final BaseLayout[] LAYOUT = {layout(false, GRID), layout(true, GRID)};

    static Point2d nexus(boolean bottom) {return at(124.5f, 159.5f, bottom);}

    /** P0 to P7 in this order. Their tags grow in the order SC2 made them. */
    static List<Resource> patches(boolean bottom) {return resources("P", PATCHES, bottom);}

    static List<Resource> geysers(boolean bottom) {return resources("G", GEYSERS, bottom);}

    /** Marks may be set on it: a new one for each user. */
    static TerrainGrid terrain() {return MapTerrainCache.loadFromClasspath("terrain/Torches AIE.pathgrid").orElseThrow();}

    static BaseLayout layout(boolean bottom) {return LAYOUT[bottom ? 1 : 0];}

    static PathFinder toPatch(boolean bottom, int patch) {return layout(bottom).to(footprint(layout(bottom), "P" + patch, bottom));}

    static PathFinder home(boolean bottom) {return layout(bottom).to(layout(bottom).townHall());}

    /** To the patch or the nexus with its centre there. */
    static PathFinder to(float x, float y) {
        BaseLayout layout = layout(y < 104);
        return layout.to(layout.footprints().stream().filter(f -> f.x() == fp(x) && f.y() == fp(y)).findFirst().orElseThrow());
    }

    private static BaseLayout layout(boolean bottom, TerrainGrid grid) {
        List<Footprint> made = new ArrayList<>();
        for (String name : bottom ? MADE_BOTTOM : MADE_TOP) {
            Point2d p = position(name, bottom);
            made.add(name.charAt(0) == 'P' ? Footprint.patch(fp(p.x()), fp(p.y())) : Footprint.geyser(fp(p.x()), fp(p.y())));
        }
        made.add(Footprint.townHall(fp(nexus(bottom).x()), fp(nexus(bottom).y())));
        return BaseLayout.of(made, grid);
    }

    private static Footprint footprint(BaseLayout layout, String name, boolean bottom) {
        Point2d p = position(name, bottom);
        return layout.footprints().stream().filter(f -> f.x() == fp(p.x()) && f.y() == fp(p.y())).findFirst().orElseThrow();
    }

    private static List<Resource> resources(String kind, float[][] places, boolean bottom) {
        List<Resource> out = new ArrayList<>();
        for (int i = 0; i < places.length; i++) {
            int made = (bottom ? MADE_BOTTOM : MADE_TOP).indexOf(kind + i);
            out.add(new Resource(String.valueOf(made + 1), at(places[i][0], places[i][1], bottom), 1500, false));
        }
        return out;
    }

    private static Point2d position(String name, boolean bottom) {
        float[] p = (name.charAt(0) == 'P' ? PATCHES : GEYSERS)[name.charAt(1) - '0'];
        return at(p[0], p[1], bottom);
    }

    private static Point2d at(float x, float y, boolean bottom) {return new Point2d(x, bottom ? 208 - y : y);}

    private static int fp(float v) {return SC2Fixed.fromFloat(v);}

    private TorchesAIE() {}
}
