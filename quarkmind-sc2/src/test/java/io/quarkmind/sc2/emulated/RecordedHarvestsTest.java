package io.quarkmind.sc2.emulated;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What it proves: harvests that fall into a gap between the rows of a {@code sweep-*} recording are dated as SC2 made them. Every number
 * is read off a recording without an enemy.
 */
class RecordedHarvestsTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** sweep-mix-p3-p4, top base, first trial: a holder lands at p0 on loop 344, the probe SC2 sends on to p4 arrives on loop 455. */
    @Test
    void aHoldersHarvestEnds46LoopsAfterItLanded() throws IOException {
        JsonNode recording = recording("sweep-mix-p3-p4-top-a-run1.json");
        long     p0        = patch(recording, 0);

        assertThat(new RecordedHarvests(recording).lastByAHolder(p0, 455)).hasValue(344 + 46);
    }

    @Test
    void aHarvestThatIsNotOverYetDoesNotCount() throws IOException {
        JsonNode         recording = recording("sweep-mix-p3-p4-top-a-run1.json");
        RecordedHarvests harvests  = new RecordedHarvests(recording);
        long             p0        = patch(recording, 0);

        assertThat(harvests.lastByAHolder(p0, 389)).isEmpty();
        assertThat(harvests.lastByAHolder(p0, 390)).hasValue(390);
    }

    /** The second trial of the same recording has its holders land on loop 589. */
    @Test
    void ofTwoHarvestsTheLaterOneCounts() throws IOException {
        JsonNode recording = recording("sweep-mix-p3-p4-top-a-run1.json");

        assertThat(new RecordedHarvests(recording).lastByAHolder(patch(recording, 0), 698)).hasValue(589 + 46);
    }

    /** sweep-c0, top base, first trial: SC2 sends the probe to p7, and it is removed two loops later. Nobody ever mines p7 there. */
    @Test
    void aPatchThatAProbeWasOnlySentToWasNotMined() throws IOException {
        JsonNode recording = recording("sweep-c0-top-a-run1.json");

        assertThat(recording.get("trials").get(0).get("pickedTag").asLong()).isEqualTo(patch(recording, 7));
        assertThat(new RecordedHarvests(recording).lastByAHolder(patch(recording, 7), 416)).isEmpty();
    }

    @Test
    void aHolderThatNeverLandedMinedNothing() throws IOException {
        JsonNode recording = MAPPER.readTree("""
                {"trials": [{"holders": [{"patchTag": 7, "arriveLoop": -1}]}]}""");

        assertThat(new RecordedHarvests(recording).lastByAHolder(7, 1000)).isEmpty();
    }

    @Test
    void aRecordingWithoutTrialsHasNoHolders() throws IOException {
        assertThat(new RecordedHarvests(MAPPER.readTree("{}")).lastByAHolder(7, 1000)).isEmpty();
    }

    /**
     * sweep-c2, bottom base: a probe stands at p2 when SC2 sends it there on loop 5031 and is left to finish. The next row is that of
     * loop 5102 and shows the cargo, but the harvest was over on loop 5077.
     */
    @Test
    void aHarvestThatEndsBetweenTwoRowsIsDatedFromTheLanding() {
        assertThat(RecordedHarvests.cargoLoop(5102, 5031, 5031)).isEqualTo(5077);
    }

    @Test
    void aHarvestThatEndsOnARowIsDatedByThatRow() {
        assertThat(RecordedHarvests.cargoLoop(343, 342, 297)).isEqualTo(343);
    }

    @Test
    void withoutALandingTheFirstRowWithCargoCounts() {
        assertThat(RecordedHarvests.cargoLoop(5102, 5031, null)).isEqualTo(5102);
    }

    private static JsonNode recording(final String file) throws IOException {
        JsonNode recording = MAPPER.readTree(Path.of("src/test/resources/profiler/noenemy", file).toFile());
        assertThat(recording.path("opponentRemoved").asBoolean()).as("no enemy lived in " + file).isTrue();
        return recording;
    }

    /** The patch that the documents call p0, p1, ... p7: by distance to the town hall. */
    private static long patch(final JsonNode recording, final int number) {
        return recording.get("patchOrder").get(number).asLong();
    }
}
