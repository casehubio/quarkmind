package io.quarkmind.sc2.emulated;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.quarkmind.domain.Point2d;
import io.quarkmind.domain.Resource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Where a worker goes when every patch is taken: to the one with the fewest workers, those at the dock and those sent there counted alike, and of
 * several to the nearest. Three workers of {@code start-12w-bot-a}, no enemy, twelve workers on the map, each sent on from p4 alone in its loop.
 * That it holds over all recordings, and what speaks against it, is counted by {@code decision-facts.py}, "nothing acceptable: ...".
 */
class NothingAcceptableLeftTest {

    private static final int P4 = 4;

    private static JsonNode recording;

    @BeforeAll
    static void readTheRecording() throws IOException {
        recording = new ObjectMapper().readTree(Path.of("src/test/resources/profiler/noenemy/start-12w-bot-a-run1.json").toFile());
        assertThat(recording.path("opponentRemoved").asBoolean()).as("no enemy lived").isTrue();
    }

    /** Loop 50. One worker each: mining at p5 and p7, on the way to the other five. p5 is the nearest, 1.4 tiles; the nearest empty dock is 3.5 away. */
    @Test
    void aWorkerOnItsWayCountsLikeOneAtTheDock() {
        WorkerSimulation.PatchInfo[] patches = patches(new int[]{0, 0, 0, 0, 2, 1, 0, 1}, new int[]{1, 1, 1, 1, 0, 0, 1, 0});

        assertThat(takenBySc2(50)).isEqualTo(5);
        assertThat(pick(50, patches)).isEqualTo(5);
    }

    /** Loop 54. The one of loop 50 is on its way to p5, so that has two. p7 has one and is the nearest. */
    @Test
    void theNextOneGoesToTheNextPatch() {
        WorkerSimulation.PatchInfo[] patches = patches(new int[]{0, 0, 0, 0, 2, 1, 0, 1}, new int[]{1, 1, 1, 1, 0, 1, 1, 0});

        assertThat(takenBySc2(54)).isEqualTo(7);
        assertThat(pick(54, patches)).isEqualTo(7);
    }

    /** Loop 57. p7 (1.4 tiles) and p5 (1.9) have two each, p2 has one: 2.6 tiles, and its line is blocked. */
    @Test
    void theNumberOfWorkersCountsBeforeTheDistance() {
        WorkerSimulation.PatchInfo[] patches = patches(new int[]{0, 0, 1, 0, 2, 1, 0, 1}, new int[]{1, 1, 0, 1, 0, 1, 1, 1});

        assertThat(takenBySc2(57)).isEqualTo(2);
        assertThat(pick(57, patches)).isEqualTo(2);
    }

    /** p0 to p7. Whoever mines has 30 loops left, too many for its patch to be acceptable. */
    private static WorkerSimulation.PatchInfo[] patches(final int[] atDock, final int[] sentThere) {
        List<Resource>               all   = TorchesAIE.patches(true);
        WorkerSimulation.PatchInfo[] infos = new WorkerSimulation.PatchInfo[8];
        for (int i = 0; i < 8; i++) {
            Point2d centre = all.get(i).position();
            infos[i] = new WorkerSimulation.PatchInfo(SC2Fixed.fromFloat(centre.x()), SC2Fixed.fromFloat(centre.y()), false, atDock[i],
                                                      atDock[i] == 0 ? Double.NaN : 30, sentThere[i], atDock[i] + sentThere[i], false);
        }
        return infos;
    }

    private static int pick(final int loop, final WorkerSimulation.PatchInfo[] patches) {
        JsonNode at = sentOnFromP4(loop);
        return WorkerSimulation.evaluateArrival(new Point2d((float) at.get("x").asDouble(), (float) at.get("y").asDouble()), P4, patches).targetPatchIndex();
    }

    private static int takenBySc2(final int loop) {
        return patch(row(loop + 1, sentOnFromP4(loop).get("tag").asLong()));
    }

    /** The one worker that is on its way to p4 on this loop and to another patch on the next. */
    private static JsonNode sentOnFromP4(final int loop) {
        JsonNode found = null;
        for (JsonNode r : recording.get("observations")) {
            if (r.get("gameLoop").asInt() != loop || r.get("carrying").asBoolean() || patch(r) != P4 || patch(row(loop + 1, r.get("tag").asLong())) == P4) {continue;}
            assertThat(found).as("only one is sent on").isNull();
            found = r;
        }
        assertThat(found).as("one is sent on").isNotNull();
        return found;
    }

    private static JsonNode row(final int loop, final long worker) {
        for (JsonNode r : recording.get("observations")) {
            if (r.get("gameLoop").asInt() == loop && r.get("tag").asLong() == worker) {return r;}
        }
        throw new IllegalStateException("no row of the worker on loop " + loop);
    }

    private static int patch(final JsonNode row) {
        JsonNode       centre = recording.get("patchPositions").get(row.get("orderTargetTag").asText());
        List<Resource> all    = TorchesAIE.patches(true);
        for (int i = 0; i < 8; i++) {
            if (all.get(i).position().equals(new Point2d((float) centre.get(0).asDouble(), (float) centre.get(1).asDouble()))) {return i;}
        }
        throw new IllegalStateException("not a patch: " + centre);
    }
}
