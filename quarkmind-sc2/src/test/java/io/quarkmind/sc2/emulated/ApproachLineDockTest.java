package io.quarkmind.sc2.emulated;

import io.quarkmind.domain.Point2d;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * #851 — dock point geometry: per-worker approach line, 0.375 outline.
 */
class ApproachLineDockTest {

    static final float PATCH_HW = 1.0f;
    static final float PATCH_HH = 0.5f;
    static final float OUTLINE_R = 0.375f;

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
}
