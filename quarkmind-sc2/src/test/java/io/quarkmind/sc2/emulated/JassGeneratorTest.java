package io.quarkmind.sc2.emulated;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Verify the JASS generator against SC2 recordings (#857).
 *
 * <p>The recorded values come from ListRandom-numbers maps where a Galaxy script
 * calls GameSetSeed(s) then RandomInt(0, 1073741823) forty times. With hi = 2^30-1,
 * RandomInt returns step >> 2 (the top 30 bits of the sum).
 */
class JassGeneratorTest {

    private static final int BIG = 1073741823; // 2^30 - 1

    /** First 10 RandomInt(0, BIG) values after GameSetSeed(0), from the recording. */
    private static final int[] SEED_0 = {
        95396522, 781087256, 746059096, 451893431, 604229089,
        931238323, 654773912, 34652523, 90247325, 456665753
    };

    /** First 10 after GameSetSeed(1). */
    private static final int[] SEED_1 = {
        260912217, 991517183, 936584947, 193268894, 496404207,
        955464512, 24007280, 208942341, 385211396, 697443505
    };

    /** First 10 after GameSetSeed(12345). */
    private static final int[] SEED_12345 = {
        672350465, 203831071, 685906701, 993317173, 652371130,
        802168750, 571126846, 570688071, 195476502, 1047333637
    };

    /** After GameSetSeed(12345), RandomInt(0, 1000000) × 10, from the recording. */
    private static final int[] SEED_12345_MILLION = {
        626175, 189832, 638801, 925099, 607568,
        747078, 531903, 531495, 182051, 975406
    };

    @Test
    void seed0_matchesRecording() {
        var gen = new JassGenerator(0);
        for (int i = 0; i < SEED_0.length; i++) {
            assertEquals(SEED_0[i], gen.randomInt(0, BIG), "step " + (i + 1));
        }
    }

    @Test
    void seed1_matchesRecording() {
        var gen = new JassGenerator(1);
        for (int i = 0; i < SEED_1.length; i++) {
            assertEquals(SEED_1[i], gen.randomInt(0, BIG), "step " + (i + 1));
        }
    }

    @Test
    void seed12345_matchesRecording() {
        var gen = new JassGenerator(12345);
        for (int i = 0; i < SEED_12345.length; i++) {
            assertEquals(SEED_12345[i], gen.randomInt(0, BIG), "step " + (i + 1));
        }
    }

    @Test
    void seed12345_million_matchesRecording() {
        var gen = new JassGenerator(12345);
        for (int i = 0; i < SEED_12345_MILLION.length; i++) {
            assertEquals(SEED_12345_MILLION[i], gen.randomInt(0, 1000000), "step " + (i + 1));
        }
    }

    @Test
    void setSeed_resetsState() {
        var gen = new JassGenerator(0);
        gen.randomInt(0, BIG);
        gen.randomInt(0, BIG);
        gen.setSeed(0);
        assertEquals(SEED_0[0], gen.randomInt(0, BIG));
    }

    @Test
    void negativeSeed_treatedAsUnsigned() {
        // seed -1 = 0xFFFFFFFF unsigned
        var gen = new JassGenerator(-1);
        // First value from seed -1 recording
        assertEquals(453405982, gen.randomInt(0, BIG));
    }
}
