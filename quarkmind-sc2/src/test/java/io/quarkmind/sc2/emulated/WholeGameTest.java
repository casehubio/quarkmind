package io.quarkmind.sc2.emulated;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Whole games, loop by loop (#944). The emulator gets from the recording the state of each worker on the first row and SC2's order of the workers on
 * every loop. Of a game that begins when all are at work the state takes some later rows to read: who mines, until when, and which of two that wait
 * mines first. From there on it plays alone: nothing is put right on the way.
 *
 * <p>What it proves: up to the loop named here every worker stands where SC2's does, to the fp. What it does not prove: anything about the loops
 * after it, for one wrong decision changes what all the others find: those faults are in {@link WholeGameFaultsTest}. No enemy lived in these
 * recordings, the file says so.
 */
class WholeGameTest {

    /**
     * Pinned exactly. The first loop that differs may only become later, and each has its fault named: the table "Whole games" in
     * docs/sc2-worker-ladder.md. The mineral-* and clean-24w-bot games begin when all are at work already. Four more of that kind are not here,
     * mineral-16w-top-a, clean-24w-top-a and both mineral-36w: a worker that is on its way on the first row goes wrong at once, for no row shows
     * which corner points it still has before it. After it a game says nothing about SC2, so the number of places is no measure of how good the emulator is.
     */
    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', textBlock = """
            debug-create-8w-bot-a | loops 47 to 845: 8 of 8 workers exact, 6392 of 6392 places; none differs; cargo: 0 differ
            debug-create-8w-top-a | loops 47 to 845: 8 of 8 workers exact, 6392 of 6392 places; none differs; cargo: 0 differ
            gather-16w-p0-long-bot-a | loops 47 to 1145: 16 of 16 workers exact, 17584 of 17584 places; none differs; cargo: 0 differ
            gather-16w-p0-long-bot-b | loops 47 to 1145: 16 of 16 workers exact, 17584 of 17584 places; none differs; cargo: 0 differ
            gather-16w-p0-long-top-a | loops 47 to 1145: 10 of 16 workers exact, 13066 of 17584 places; first on loop 215: 4356571138 SC2 Row[at=Pos[x=517449, y=678443], carrying=false, patch=2] EM Row[at=Pos[x=517454, y=678449], carrying=false, patch=4]; cargo: 0 differ
            gather-16w-p0-long-top-b | loops 47 to 1145: 16 of 16 workers exact, 17584 of 17584 places; none differs; cargo: 0 differ
            gather-24w-p0-long-bot-a | loops 47 to 1145: 6 of 24 workers exact, 15076 of 26376 places; first on loop 248: 4355522562 SC2 Row[at=Pos[x=533242, y=185777], carrying=false, patch=0] EM Row[at=Pos[x=533251, y=185823], carrying=false, patch=1]; cargo: 0 differ
            gather-24w-p0-long-bot-b | loops 47 to 1145: 11 of 24 workers exact, 23561 of 26376 places; first on loop 406: 4355522562 SC2 Row[at=Pos[x=530962, y=184156], carrying=false, patch=7] EM Row[at=Pos[x=530927, y=184138], carrying=false, patch=0]; cargo: 0 differ
            gather-24w-p0-long-top-a | loops 47 to 1145: 6 of 24 workers exact, 14299 of 26376 places; first on loop 227: 4354998274 SC2 Row[at=Pos[x=531142, y=660649], carrying=false, patch=4] EM Row[at=Pos[x=531142, y=660648], carrying=false, patch=7]; cargo: 0 differ
            gather-24w-p0-long-top-b | loops 47 to 1145: 9 of 24 workers exact, 20022 of 26376 places; first on loop 490: 4354211842 SC2 Row[at=Pos[x=541632, y=663909], carrying=false, patch=6] EM Row[at=Pos[x=541457, y=664211], carrying=false, patch=6]; cargo: 0 differ
            gather-36w-p0-long-bot-a | loops 47 to 1145: 4 of 36 workers exact, 19010 of 39564 places; first on loop 270: 4362076161 SC2 Row[at=Pos[x=531159, y=181746], carrying=false, patch=3] EM Row[at=Pos[x=531198, y=181790], carrying=false, patch=6]; cargo: 0 differ
            gather-36w-p0-long-bot-b | loops 47 to 1145: 24 of 36 workers exact, 36295 of 39564 places; first on loop 298: 4362076161 SC2 Row[at=Pos[x=541482, y=187788], carrying=false, patch=6] EM Row[at=Pos[x=541481, y=187788], carrying=false, patch=6]; cargo: 0 differ
            gather-36w-p0-long-top-a | loops 47 to 1145: 2 of 36 workers exact, 26058 of 39564 places; first on loop 53: 4363386881 SC2 Row[at=Pos[x=521259, y=649731], carrying=false, patch=0] EM Row[at=Pos[x=521258, y=649731], carrying=false, patch=0]; cargo: 0 differ
            gather-36w-p0-long-top-b | loops 47 to 1145: 1 of 36 workers exact, 14545 of 39564 places; first on loop 53: 4363386881 SC2 Row[at=Pos[x=521259, y=649731], carrying=false, patch=0] EM Row[at=Pos[x=521258, y=649731], carrying=false, patch=0]; cargo: 0 differ
            debug-create-36w-bot-a | loops 47 to 845: 7 of 36 workers exact, 16411 of 28764 places; first on loop 82: 4361814017 SC2 Row[at=Pos[x=516992, y=177295], carrying=false, patch=2] EM Row[at=Pos[x=516995, y=177289], carrying=false, patch=7]; cargo: 0 differ
            debug-create-36w-top-a | loops 47 to 845: 4 of 36 workers exact, 15937 of 28764 places; first on loop 53: 4363386881 SC2 Row[at=Pos[x=521259, y=649731], carrying=false, patch=0] EM Row[at=Pos[x=521258, y=649731], carrying=false, patch=0]; cargo: 0 differ
            mineral-12w-bot-a | loops 2203 to 3300: 12 of 12 workers exact, 13176 of 13176 places; none differs; cargo: 0 differ
            mineral-16w-bot-a | loops 3303 to 4400: 10 of 23 workers exact, 16570 of 25254 places; first on loop 3518: 4355260417 SC2 Row[at=Pos[x=530985, y=197945], carrying=false, patch=4] EM Row[at=Pos[x=530990, y=197946], carrying=false, patch=6]; cargo: 0 differ
            clean-24w-bot-a | loops 2202 to 3299: 5 of 24 workers exact, 15853 of 26352 places; first on loop 2490: 4355260418 SC2 Row[at=Pos[x=528115, y=181329], carrying=false, patch=0] EM Row[at=Pos[x=528149, y=181228], carrying=false, patch=3]; cargo: 0 differ
            clean-24w-early-seed1-top-a | loops 111 to 1209: 6 of 24 workers exact, 19210 of 26376 places; first on loop 446: 4356308994 SC2 Row[at=Pos[x=531261, y=662927], carrying=false, patch=1] EM Row[at=Pos[x=531189, y=662946], carrying=false, patch=1]; cargo: 0 differ
            """)
    void theFirstLoopThatDiffers(final String recording, final String expected) throws IOException {
        String found = new RecordedGame(recording).play().firstDifference();
        assertEquals(expected, found);
        var differs = java.util.regex.Pattern.compile("first on loop (\\d+)").matcher(found);
        if (differs.find()) {
            assertThat(java.nio.file.Files.readAllLines(Path.of("../docs/sc2-worker-ladder.md"))).as("the ladder names the fault")
                    .anyMatch(line -> line.startsWith("| `" + recording + "` | " + differs.group(1) + " | "));
        }
    }
}
