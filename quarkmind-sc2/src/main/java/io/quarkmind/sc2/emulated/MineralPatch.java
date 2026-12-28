package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;

import java.util.ArrayList;
import java.util.List;

class MineralPatch {
    static final double CLOSE_PATCH_MINERALS   = 1500.0;
    static final double FAR_PATCH_MINERALS     = 750.0;
    static float  PATCH_DISTANCE         = 7.0f;
    static final int    PATCHES_PER_BASE       = 8;
    static final int    CLOSE_PATCHES_PER_BASE = 4;

    final   String  tag;   // SC2's, or null; numbers grow in the order in which the patches were made
    final   Point2d position;
    final   int     posXFp;
    final   int     posYFp;
    final   int     baseIndex;
    private double  remainingMinerals;
    static final int MAX_MINERS = 1;
    final List<SimulatedWorker> miners = new ArrayList<>(MAX_MINERS);
    final boolean rich;
    double lockEndLoop;
    double lastMinedLoop = Double.NEGATIVE_INFINITY;
    double distanceToBase;
    double approachDockingLoops = SimulatedWorker.APPROACH_ANIMATION_LOOPS;


    MineralPatch(Point2d position, int baseIndex, double initialMinerals, boolean rich) {this(null, position, baseIndex, initialMinerals, rich);}

    MineralPatch(String tag, Point2d position, int baseIndex, double initialMinerals, boolean rich) {
        this.tag               = tag;
        this.position          = position;
        this.posXFp            = SC2Fixed.fromFloat(position.x());
        this.posYFp            = SC2Fixed.fromFloat(position.y());
        this.baseIndex         = baseIndex;
        this.remainingMinerals = initialMinerals;
        this.rich              = rich;
    }

    MineralPatch(Point2d position, int baseIndex, double initialMinerals) {
        this(position, baseIndex, initialMinerals, false);
    }


    boolean isDepleted() {
        return remainingMinerals <= 0;
    }

    double harvest(double amount) {
        double harvested = Math.min(amount, remainingMinerals);
        remainingMinerals -= harvested;
        return harvested;
    }

    double remainingMinerals() {
        return remainingMinerals;
    }

    boolean isIdle(double currentLoop) {
        return miners.isEmpty() && currentLoop >= lockEndLoop;
    }


    static void computeApproachDocking(List<MineralPatch> patches, Point2d basePos) {
        int baseXFp = SC2Fixed.fromFloat(basePos.x());
        int baseYFp = SC2Fixed.fromFloat(basePos.y());
        for (MineralPatch p : patches) {
            int dxFp = p.posXFp - baseXFp;
            int dyFp = p.posYFp - baseYFp;
            p.distanceToBase       = SC2Fixed.toDouble(SC2Math.sqrt(SC2Fixed.mul(dxFp, dxFp) + SC2Fixed.mul(dyFp, dyFp)));
            p.approachDockingLoops = SimulatedWorker.APPROACH_ANIMATION_LOOPS;
        }
    }

    /**
     * The top start base of TorchesAIE seen from its town hall, the four patches with more minerals first. SC2 stands its patches on
     * the grid with room between them. Off the grid and overlapping, as they were made up here until #916, they are a base SC2 cannot
     * have, and a worker can get stuck in it. So they stand on the grid here too, also when the town hall does not: SC2 puts a town
     * hall on the middle of a tile, many tests put theirs on a corner.
     */
    private static final float[][] FROM_TOWN_HALL = {{0.5f, 6}, {6.5f, 0}, {6.5f, 2}, {5.5f, 5}, {1.5f, 7}, {4.5f, 6}, {7.5f, 1}, {6.5f, 4}};
    /** The place of each in the order in which SC2 made them. */
    private static final String[]  MADE           = {"8", "4", "2", "3", "1", "7", "5", "6"};

    static Point2d[] patchPositions(Point2d townHallPos) {
        Point2d[] positions = new Point2d[PATCHES_PER_BASE];
        for (int i = 0; i < PATCHES_PER_BASE; i++) {
            positions[i] = new Point2d((float) Math.floor(townHallPos.x()) + 0.5f + FROM_TOWN_HALL[i][0], (float) Math.floor(townHallPos.y()) + 0.5f + FROM_TOWN_HALL[i][1]);
        }
        return positions;
    }

    /** The patches of a base where the map gives none. */
    static List<MineralPatch> madeUp(Point2d townHallPos, int baseIndex) {
        Point2d[]          positions = patchPositions(townHallPos);
        List<MineralPatch> patches   = new ArrayList<>();
        for (int i = 0; i < PATCHES_PER_BASE; i++) {
            patches.add(new MineralPatch(MADE[i], positions[i], baseIndex, i < CLOSE_PATCHES_PER_BASE ? CLOSE_PATCH_MINERALS : FAR_PATCH_MINERALS, false));
        }
        return patches;
    }
}
