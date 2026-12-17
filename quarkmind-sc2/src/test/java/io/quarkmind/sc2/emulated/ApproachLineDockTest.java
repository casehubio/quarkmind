package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * #851 — dock point geometry: per-worker approach line, 0.375 outline.
 */
class ApproachLineDockTest {

    static final float PATCH_HW = WorkerSimulation.PATCH_HW;
    static final float PATCH_HH = WorkerSimulation.PATCH_HH;
    static final float OUTLINE_R = WorkerSimulation.ARRIVAL_OUTLINE_RADIUS;

    // ── isInsidePatchOutline: face edges ──

    @Test
    void insideOutline_workerJustInsideBottomFace() {
        Point2d patch = new Point2d(8.0f, 10.0f);
        Point2d worker = new Point2d(8.0f, 10.0f - PATCH_HH - 0.37f);
        assertThat(WorkerSimulation.isInsidePatchOutline(worker, patch))
                .as("0.37u below bottom face is inside the 0.375 outline")
                .isTrue();
    }

    @Test
    void insideOutline_workerJustOutsideBottomFace() {
        Point2d patch = new Point2d(8.0f, 10.0f);
        Point2d worker = new Point2d(8.0f, 10.0f - PATCH_HH - 0.38f);
        assertThat(WorkerSimulation.isInsidePatchOutline(worker, patch))
                .as("0.38u below bottom face is outside the 0.375 outline")
                .isFalse();
    }

    @Test
    void insideOutline_workerJustInsideRightFace() {
        Point2d patch = new Point2d(8.0f, 10.0f);
        Point2d worker = new Point2d(8.0f + PATCH_HW + 0.37f, 10.0f);
        assertThat(WorkerSimulation.isInsidePatchOutline(worker, patch))
                .as("0.37u right of right face is inside the 0.375 outline")
                .isTrue();
    }

    @Test
    void insideOutline_workerJustOutsideRightFace() {
        Point2d patch = new Point2d(8.0f, 10.0f);
        Point2d worker = new Point2d(8.0f + PATCH_HW + 0.38f, 10.0f);
        assertThat(WorkerSimulation.isInsidePatchOutline(worker, patch))
                .as("0.38u right of right face is outside the 0.375 outline")
                .isFalse();
    }

    // ── isInsidePatchOutline: rounded corners ──

    @Test
    void insideOutline_cornerJustInside() {
        Point2d patch = new Point2d(8.0f, 10.0f);
        float cornerDist = OUTLINE_R * 0.70f;
        Point2d worker = new Point2d(8.0f + PATCH_HW + cornerDist, 10.0f + PATCH_HH + cornerDist);
        assertThat(WorkerSimulation.isInsidePatchOutline(worker, patch))
                .as("diagonal distance 0.70*R from corner is inside the rounded corner")
                .isTrue();
    }

    @Test
    void insideOutline_cornerJustOutside() {
        Point2d patch = new Point2d(8.0f, 10.0f);
        float cornerDist = OUTLINE_R * 0.72f;
        Point2d worker = new Point2d(8.0f + PATCH_HW + cornerDist, 10.0f + PATCH_HH + cornerDist);
        assertThat(WorkerSimulation.isInsidePatchOutline(worker, patch))
                .as("diagonal distance 0.72*R from corner is outside the rounded corner")
                .isFalse();
    }

    // ── Dock point: per-approach direction ──

    @Test
    void dockPoint_fromAbove_landsOnTopFace() {
        Point2d patch = new Point2d(8.0f, 10.0f);
        Point2d fromAbove = new Point2d(8.0f, 14.0f);
        Point2d dock = WorkerSimulation.rectEdgePoint(patch, fromAbove, PATCH_HW, PATCH_HH, OUTLINE_R);
        assertThat(dock.y()).as("top face of expanded outline").isCloseTo(10.875f, org.assertj.core.data.Offset.offset(0.01f));
        assertThat(dock.x()).as("centred on patch x").isCloseTo(8.0f, org.assertj.core.data.Offset.offset(0.01f));
    }

    @Test
    void dockPoint_fromRight_landsOnRightFace() {
        Point2d patch = new Point2d(8.0f, 10.0f);
        Point2d fromRight = new Point2d(14.0f, 10.0f);
        Point2d dock = WorkerSimulation.rectEdgePoint(patch, fromRight, PATCH_HW, PATCH_HH, OUTLINE_R);
        assertThat(dock.x()).as("right face of expanded outline").isCloseTo(9.375f, org.assertj.core.data.Offset.offset(0.01f));
        assertThat(dock.y()).as("centred on patch y").isCloseTo(10.0f, org.assertj.core.data.Offset.offset(0.01f));
    }

    @Test
    void dockPoint_fromAboveVsFromRight_differentPositions() {
        Point2d patch = new Point2d(8.0f, 10.0f);
        Point2d dockFromAbove = WorkerSimulation.rectEdgePoint(patch, new Point2d(8.0f, 14.0f), PATCH_HW, PATCH_HH, OUTLINE_R);
        Point2d dockFromRight = WorkerSimulation.rectEdgePoint(patch, new Point2d(14.0f, 10.0f), PATCH_HW, PATCH_HH, OUTLINE_R);
        assertThat(dockFromAbove.distanceTo(dockFromRight))
                .as("dock points from different directions are different positions")
                .isGreaterThan(0.5f);
    }

// ── Simulation: per-approach dock target ──

    static final Point2d                                      TORCHES_BASE    = DockRetargetTest.TORCHES_BASE;
    static final java.util.List<io.quarkmind.domain.Resource> TORCHES_PATCHES = DockRetargetTest.TORCHES_PATCHES;

    record RerouteRecord(String worker, Point2d posAtReroute, MineralPatch toPatch, Point2d targetAfterReroute) {}

    /**
     * A rerouted worker's target must be on its approach line (from reroute origin toward
     * the patch centre), not on the base→patch line. This distinguishes per-approach dock
     * points from the old fixed base-direction dock.
     */
    @Test
    void rerouted_worker_target_is_on_approach_line() {
        var sim = new WorkerSimulation();
        sim.onTownHallCompleted("nexus", TORCHES_BASE, TORCHES_PATCHES);

        java.util.Map<String, MineralPatch> prevTarget = new java.util.HashMap<>();
        java.util.Map<String, Point2d>      prevPos    = new java.util.HashMap<>();
        java.util.List<RerouteRecord>       reroutes   = new java.util.ArrayList<>();

        sim.setPerLoopCallback((gameLoop, tag, pos, speed, task, tgt) -> {
            SimulatedWorker w    = sim.worker(tag);
            MineralPatch    prev = prevTarget.get(tag);
            if (task == WorkerTask.MINING_MINERALS && prev != null && w.assignedPatch != prev
                && prevPos.get(tag) != null && tgt != null) {
                reroutes.add(new RerouteRecord(tag, prevPos.get(tag), w.assignedPatch, tgt));
            }
            prevTarget.put(tag, w.assignedPatch);
            prevPos.put(tag, pos);
        });

        sim.onInitialWorkers(java.util.stream.IntStream.rangeClosed(1, 24).mapToObj(i -> "w-" + i).toList(),
                             TORCHES_BASE, "nexus");
        for (int t = 0; t < 400; t++) {
            sim.tick(t * (double) io.quarkmind.domain.SC2Data.LOOPS_PER_TICK);
        }

        assertThat(reroutes).as("at least one reroute must occur with 24 workers").isNotEmpty();

        for (RerouteRecord r : reroutes) {
            Point2d patchPos = r.toPatch.position;
            double  bx       = r.posAtReroute.x() - patchPos.x();
            double  by       = r.posAtReroute.y() - patchPos.y();
            double  bMag     = Math.sqrt(bx * bx + by * by);
            if (bMag < 0.5) continue;
            double  ax       = r.targetAfterReroute.x() - patchPos.x();
            double  ay       = r.targetAfterReroute.y() - patchPos.y();
            double  cross    = ax * by - ay * bx;
            double  aMag     = Math.sqrt(ax * ax + ay * ay);
            double  sinAngle = (aMag > 0.001 && bMag > 0.001) ? cross / (aMag * bMag) : 0;

            double absSin = Math.abs(sinAngle);
            boolean onApproachLine = absSin < 0.12;
            boolean onRotatedFace = Math.abs(absSin - 1.0) < 0.12;
            assertThat(onApproachLine || onRotatedFace)
                    .as("worker %s rerouted from %s to patch %s — target %s must be on approach line or rotated dock face (sinAngle=%.4f)",
                        r.worker, r.posAtReroute, patchPos, r.targetAfterReroute, sinAngle)
                    .isTrue();
        }
    }

// ── Deposit heading: chamfered octagon model ──

    /**
     * SC2 measured deposit distances from Nexus center, 8w bottom base profiler (mineral-8w-run1).
     */
    static final double[] SC2_DEPOSIT_DIST = {2.874, 2.877, 2.845, 2.861, 2.906, 2.927, 3.001, 3.034};
    /**
     * Heading angles (degrees from x-axis) corresponding to each patch's return direction.
     */
    static final double[] HEADINGS_DEG     = {-85, -53, -42, 0, -8, -32, -17, -74};

    @Test
    void depositDistance_p2_matchesSC2WithinTolerance() {
        Point2d base    = new Point2d(0f, 0f);
        double  heading = Math.toRadians(-17);
        Point2d toward  = new Point2d(10f * (float) Math.cos(heading), 10f * (float) Math.sin(heading));
        Point2d deposit = WorkerSimulation.depositEdgePoint(base, toward,
                                                            WorkerSimulation.NEXUS_HW, WorkerSimulation.NEXUS_HH,
                                                            WorkerSimulation.WORKER_DEPOSIT_RADIUS, WorkerSimulation.NEXUS_CHAMFER);
        double dist = base.distanceTo(deposit);
        assertThat(dist)
                .as("deposit distance at p2 (heading -17°): SC2=3.001")
                .isCloseTo(3.001, org.assertj.core.data.Offset.offset(0.05));
    }

    @Test
    void depositDistance_p3_matchesSC2WithinTolerance() {
        Point2d base    = new Point2d(0f, 0f);
        double  heading = Math.toRadians(-74);
        Point2d toward  = new Point2d(10f * (float) Math.cos(heading), 10f * (float) Math.sin(heading));
        Point2d deposit = WorkerSimulation.depositEdgePoint(base, toward,
                                                            WorkerSimulation.NEXUS_HW, WorkerSimulation.NEXUS_HH,
                                                            WorkerSimulation.WORKER_DEPOSIT_RADIUS, WorkerSimulation.NEXUS_CHAMFER);
        double dist = base.distanceTo(deposit);
        assertThat(dist)
                .as("deposit distance at p3 (heading -74°): SC2=3.034")
                .isCloseTo(3.034, org.assertj.core.data.Offset.offset(0.05));
    }

    @Test
    void depositModel_chamferedOctagonRMSE_belowGate() {
        Point2d base     = new Point2d(0f, 0f);
        double  sumSqErr = 0;
        for (int i = 0; i < 8; i++) {
            double  heading = Math.toRadians(HEADINGS_DEG[i]);
            Point2d toward  = new Point2d(10f * (float) Math.cos(heading), 10f * (float) Math.sin(heading));
            Point2d deposit = WorkerSimulation.depositEdgePoint(base, toward,
                                                                WorkerSimulation.NEXUS_HW, WorkerSimulation.NEXUS_HH,
                                                                WorkerSimulation.WORKER_DEPOSIT_RADIUS, WorkerSimulation.NEXUS_CHAMFER);
            double modelDist = base.distanceTo(deposit);
            double err       = modelDist - SC2_DEPOSIT_DIST[i];
            sumSqErr += err * err;
        }
        double rmse = Math.sqrt(sumSqErr / 8);
        assertThat(rmse)
                .as("chamfered octagon RMSE across 8 headings (gate: <0.05u)")
                .isLessThan(0.05);
    }
}
