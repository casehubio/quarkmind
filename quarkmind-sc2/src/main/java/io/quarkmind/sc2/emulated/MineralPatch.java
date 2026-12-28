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
    static final float CLOSE_PATCH_DISTANCE = 7.0f;
    static final float  FAR_PATCH_DISTANCE     = 7.5f;

    final   String  tag;   // SC2's, null when the patch was made up here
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

    static Point2d[] patchPositions(Point2d townHallPos) {
        Point2d[] positions = new Point2d[PATCHES_PER_BASE];
        for (int i = 0; i < PATCHES_PER_BASE; i++) {
            double angle = Math.PI * (0.2 + 0.6 * i / (PATCHES_PER_BASE - 1));
            float  dist  = i < CLOSE_PATCHES_PER_BASE ? CLOSE_PATCH_DISTANCE : FAR_PATCH_DISTANCE;
            float  px    = townHallPos.x() + (float) (dist * Math.cos(angle));
            float  py    = townHallPos.y() + (float) (dist * Math.sin(angle));
            positions[i] = new Point2d(px, py);
        }
        return positions;
    }
}
