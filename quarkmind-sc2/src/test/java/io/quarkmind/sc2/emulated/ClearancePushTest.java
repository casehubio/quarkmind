package io.quarkmind.sc2.emulated;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** SC2's push out to 1024 fp from a footprint (#898), against recorded SC2 positions only. */
class ClearancePushTest {

    private static final int[] BOX = {131 * 4096, 159 * 4096 + 2048, 4096, 2048};   // P1 on the top base

    @Test
    void roundACornerEveryRecordedEndIsExact() throws IOException {
        List<String> wrong = new ArrayList<>();
        int          pairs = 0;
        for (int[] p : recordedPushes()) {
            pairs++;
            for (int sx = -1; sx <= 1; sx += 2) {
                for (int sy = -1; sy <= 1; sy += 2) {
                    int   cx  = BOX[0] + sx * BOX[2], cy = BOX[1] + sy * BOX[3];
                    int[] end = ClearancePush.outOf(cx + sx * p[0], cy + sy * p[1], BOX);
                    int   ex  = (end[0] - cx) * sx, ey = (end[1] - cy) * sy;
                    if (ex != p[2] || ey != p[3]) {wrong.add("corner %d,%d: (%d, %d) SC2 (%d, %d) ours (%d, %d)".formatted(sx, sy, p[0], p[1], p[2], p[3], ex, ey));}
                }
            }
        }
        assertThat(pairs).isEqualTo(5230);
        assertThat(wrong).as("%d wrong", wrong.size()).isEmpty();
    }

    /** Beside a flat side only the coordinate across it changes: every such push in push-rest-a and push-alone-a. */
    @Test
    void besideAFlatSideOnlyTheCoordinateAcrossItChanges() {
        int left = BOX[0] - BOX[2], top = BOX[1] + BOX[3];
        assertThat(ClearancePush.outOf(left - 700, BOX[1] + 311, BOX)).containsExactly(left - 1024, BOX[1] + 311);
        assertThat(ClearancePush.outOf(BOX[0] - 77, top + 1023, BOX)).containsExactly(BOX[0] - 77, top + 1024);
    }

    @Test
    void atTheClearanceAndBeyondNothingMoves() {
        int left = BOX[0] - BOX[2], top = BOX[1] + BOX[3];
        assertThat(ClearancePush.outOf(left - 1024, BOX[1], BOX)).containsExactly(left - 1024, BOX[1]);
        assertThat(ClearancePush.outOf(left - 850, top + 572, BOX)).containsExactly(left - 850, top + 572);   // 1024.54 fp, a recorded end
    }

    /**
     * The nexus pushes off its flat sides as a patch does, each side alone (#935). Worker 4355522562 of
     * {@code noenemy/clean-24w-early-seed1-top-a-run1.json}, sent to P0 from 1024 fp right of the nexus on the top base: where the
     * emulator's step would end, and SC2's next position, on loops 111 to 113. The third end is pushed round the side's upper end.
     */
    @Test
    void theNexusPushesOffItsFlatSides() {
        int[] right = {509952 + 10240, 653312, 0, 4096, 1};   // the nexus at (124.5, 159.5), its right side
        assertThat(ClearancePush.outOf(521200, 657284, right)).containsExactly(521216, 657284);
        assertThat(ClearancePush.outOf(521185, 657353, right)).containsExactly(521216, 657353);
        assertThat(ClearancePush.outOf(521193, 657459, right)).containsExactly(521215, 657459);
    }

    /** On its way to a patch a worker is kept off the nexus's four flat sides; on its way home not. The slanted sides push off nothing. */
    @Test
    void theNexusPushesOnTheWayToAPatchOnly() {
        int x = 56 * 4096, y = 40 * 4096;
        var patch  = BaseLayout.Footprint.patch(50 * 4096, 50 * 4096);
        var nexus  = BaseLayout.Footprint.townHall(x, y);
        var layout = BaseLayout.of(List.of(patch, nexus), null);
        assertThat(layout.to(patch).patches()).isDeepEqualTo(new int[][]{
                {x, y - 10240, 4096, 0, 1}, {x + 10240, y, 0, 4096, 1}, {x, y + 10240, 4096, 0, 1}, {x - 10240, y, 0, 4096, 1}});
        assertThat(layout.to(nexus).patches()).isDeepEqualTo(new int[][]{patch.box()});
    }

    private static List<int[]> recordedPushes() throws IOException {
        try (InputStream in = ClearancePushTest.class.getResourceAsStream("/profiler/corner-pushes.txt")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().filter(l -> !l.startsWith("#"))
                    .map(l -> java.util.Arrays.stream(l.split(" ")).mapToInt(Integer::parseInt).toArray()).toList();
        }
    }
}
