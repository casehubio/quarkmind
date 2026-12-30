package io.quarkmind.sc2.emulated;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * SC2's random generator, measured from recordings (#857).
 *
 * <p>The table is one of 8 observationally equivalent solutions (global byte XOR null space).
 * All 8 produce identical generator output. Verified against 640 recorded RandomInt values
 * (480 BIG + 80 MILLION + 80 COIN) from 12 seeds.
 *
 * <p>Corrected step function: wrap at {@code < 0}, add full modulus (47/53/59/61).
 * SC2 does not advance during GameSetSeed (no WC3-style initial step).
 */
public class JassGenerator {

    private static final int[] W = {
        0xAA1427BD, 0x3BF499CE, 0x2C0DD5E6, 0xE96688C5, 0x59799346, 0xCCA48EDB, 0xAC8FA8ED, 0x7592B9B2,
        0x50D0385D, 0x6E5F4945, 0xF95AE0BB, 0x168A74F0, 0x0C9198B0, 0x894F7295, 0x32A69FD6, 0xF23AFC4D,
        0x424351EA, 0x3136E8BE, 0x67DCB417, 0x0304E7F5, 0x48F828E3, 0xDFEBD78B, 0xEF9EFD7A, 0xF7A79A20,
        0x3E9D0ABC, 0x3DEE612B, 0xB6C6C94B, 0x5E9CE16B, 0x08608197, 0x8D639662, 0x22C71ECF, 0xC225AB7B,
        0x550EECB5, 0x1C1D776D, 0x24583405, 0x857F1AB8, 0xD46CBAD1, 0xD21294FE, 0xDE56FA7E, 0x10AFDDCD,
        0x37844E00, 0x7319A9AD, 0xC0682380, 0xA12F44B1, 0x642D7D13, 0xBF354111, 0xC8401F54, 0x8C39F16A,
        0x3FCA6F4A, 0x5B21291B, 0x712A0747, 0xCBB7F382, 0xAE26C30B, 0x5C09C153, 0xA2D8A387, 0x52064C2E,
        0x65300169, 0xA018F690, 0x70783CB3, 0x0FD39BC4, 0x1557E2A5, 0x00000000, 0x00000000, 0x00000000,
    };

    private int a, b, c, d;
    private int sum;

    public JassGenerator(int seed) {
        setSeed(seed);
    }

    public void setSeed(int seed) {
        int s = seed;
        a = Integer.remainderUnsigned(s, 47);
        b = Integer.remainderUnsigned(s, 53);
        c = Integer.remainderUnsigned(s, 59);
        d = Integer.remainderUnsigned(s, 61);
        sum = s;
    }

    public int step() {
        a -= 1; if (a < 0) a += 47;
        b -= 3; if (b < 0) b += 53;
        c -= 6; if (c < 0) c += 59;
        d -= 7; if (d < 0) d += 61;
        sum += Integer.rotateLeft(W[c], 3) ^ Integer.rotateLeft(W[b], 2) ^ W[d] ^ Integer.rotateLeft(W[a], 1);
        return sum;
    }

    public int randomInt(int lo, int hi) {
        int s = step();
        int range = hi - lo + 1;
        return lo + (int) ((Integer.toUnsignedLong(s) * Integer.toUnsignedLong(range)) >>> 32);
    }


    /**
     * SC2's unit-list toss (§1b): each unit draws one number; bit 0 = 1 goes to front
     * (reversed), bit 0 = 0 stays. The front units end up in reverse draw order.
     */
    public <T> void toss(List<T> list) {
        List<T> front = new ArrayList<>();
        List<T> rest  = new ArrayList<>();
        for (T item : list) {
            if ((step() & 1) != 0) {front.add(item);} else {rest.add(item);}
        }
        Collections.reverse(front);
        list.clear();
        list.addAll(front);
        list.addAll(rest);
    }

    /**
     * Fisher-Yates shuffle using this generator's RandomInt.
     * Used by WorkerSimulation for worker processing order (#857).
     */
    public <T> void shuffle(List<T> list) {
        for (int i = list.size() - 1; i >= 1; i--) {
            int j = randomInt(0, i);
            Collections.swap(list, i, j);
        }
    }
}
