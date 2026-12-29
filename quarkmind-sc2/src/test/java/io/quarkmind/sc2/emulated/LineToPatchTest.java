package io.quarkmind.sc2.emulated;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What it proves: which lines to a patch count as blocked, read off the choices SC2 made in {@code sweep-c0}, top base, without an enemy.
 * A worker lands at p2, which is taken, and nothing was mined just before. p1, p6 and p7 are then at the same whole number of tiles
 * (2), and of those with a clear line SC2 takes the first in the order p1, p6, p7. So its choice tells which lines are clear.
 * That the rule holds on all 2920 choices is counted by {@code decision-facts.py}.
 */
class LineToPatchTest {

    private static JsonNode recording;

    @BeforeAll
    static void readTheRecording() throws IOException {
        recording = new ObjectMapper().readTree(Path.of("src/test/resources/profiler/noenemy/sweep-c0-top-a-run1.json").toFile());
        assertThat(recording.path("opponentRemoved").asBoolean()).as("no enemy lived").isTrue();
    }

    /** Loop 744: SC2 takes p1, the first of the three. */
    @Test
    void aLineThatMeetsNoFootprintIsClear() {
        assertThat(takenBySc2(744)).isEqualTo(1);
        assertThat(blocked(744, 1)).isFalse();
    }

    /** Loop 527: SC2 passes p1 over. The line cuts the corner of p2, the patch the worker stands at. */
    @Test
    void theWorkersOwnPatchBlocksToo() {
        assertThat(takenBySc2(527)).isNotEqualTo(1);
        assertThat(blocked(527, 1)).isTrue();
    }

    /** Loop 527 again: SC2 takes p6. The line goes through p2, but p2 and p6 touch and it goes from one straight into the other. */
    @Test
    void aLineThatLeavesAFootprintStraightIntoTheTargetIsClear() {
        assertThat(takenBySc2(527)).isEqualTo(6);
        assertThat(blocked(527, 6)).isFalse();
    }

    /** Loop 635, 0.28 tiles further down: the line leaves p2 just beside p6, and SC2 takes p7, the last of the three. */
    @Test
    void aLineThatComesOutOnOpenGroundBeforeTheTargetIsBlocked() {
        assertThat(takenBySc2(635)).isEqualTo(7);
        assertThat(blocked(635, 6)).isTrue();
        assertThat(blocked(635, 1)).isTrue();
        assertThat(blocked(635, 7)).isFalse();
    }

    @Test
    void aLineAlongAnAxisIsJudgedLikeAnyOther() {
        int[][] upwards = {tiles(10, 10), tiles(10, 12)};
        int[][] beside  = {tiles(12, 10), tiles(10, 12)};

        assertThat(LineToPatch.isBlocked(10 * 4096, 8 * 4096, upwards, 1)).isTrue();
        assertThat(LineToPatch.isBlocked(10 * 4096, 8 * 4096, beside, 1)).isFalse();
    }

    @Test
    void theEdgeBelongsToTheFootprint() {
        int[][] centres = {tiles(11, 10), tiles(10, 12)};

        assertThat(LineToPatch.isBlocked(10 * 4096, 8 * 4096, centres, 1)).as("along the left edge").isTrue();
        assertThat(LineToPatch.isBlocked(10 * 4096 - 1, 8 * 4096, new int[][]{tiles(11, 10), {10 * 4096 - 1, 12 * 4096}}, 1)).as("1 fp beside it").isFalse();
    }

    @Test
    void aPatchBehindTheTargetDoesNotBlock() {
        assertThat(LineToPatch.isBlocked(10 * 4096, 8 * 4096, new int[][]{tiles(10, 14), tiles(10, 12)}, 1)).isFalse();
    }

    /** An assumption, not SC2's: no recording without an enemy shows a patch at 0 minerals. */
    @Test
    void aPatchThatIsMinedOutDoesNotBlock() {
        assertThat(LineToPatch.isBlocked(10 * 4096, 8 * 4096, new int[][]{null, tiles(10, 12)}, 1)).isFalse();
    }

    private static int[] tiles(final int x, final int y) {
        return new int[]{x * 4096, y * 4096};
    }

    private static boolean blocked(final int loop, final int patch) {
        JsonNode at      = row(loop);
        int[][]  centres = new int[8][];
        for (int i = 0; i < 8; i++) {
            JsonNode c = recording.get("patchPositions").get(recording.get("patchOrder").get(i).asText());
            centres[i] = new int[]{fp(c.get(0)), fp(c.get(1))};
        }
        return LineToPatch.isBlocked(fp(at.get("x")), fp(at.get("y")), centres, patch);
    }

    private static int takenBySc2(final int loop) {
        long taken = trial(loop).get("pickedTag").asLong();
        for (int i = 0; i < 8; i++) {if (recording.get("patchOrder").get(i).asLong() == taken) {return i;}}
        throw new IllegalStateException("not a patch: " + taken);
    }

    private static JsonNode trial(final int loop) {
        for (JsonNode t : recording.get("trials")) {if (t.get("arriveLoop").asInt() == loop) {return t;}}
        throw new IllegalStateException("nobody arrives on loop " + loop);
    }

    private static JsonNode row(final int loop) {
        long worker = trial(loop).get("tTag").asLong();
        for (JsonNode r : recording.get("observations")) {
            if (r.get("gameLoop").asInt() == loop && r.get("tag").asLong() == worker) {return r;}
        }
        throw new IllegalStateException("no row of the worker on loop " + loop);
    }

    private static int fp(final JsonNode tiles) {
        return SC2Fixed.fromFloat((float) tiles.asDouble());
    }
}
