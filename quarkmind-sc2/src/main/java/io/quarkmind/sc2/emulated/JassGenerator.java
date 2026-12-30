package io.quarkmind.sc2.emulated;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * SC2's random generator, worked out by {@code random-table.py} from our recordings (#857).
 * Algorithm, seeding and table: {@code docs/sc2-random-generator.md}.
 */
public class JassGenerator {

    private static final int[] W = {
        0x00BE8D17, 0x915E3364, 0x86A77F4C, 0x43CC226F, 0xF3D339EC, 0x660E2471, 0x06250247, 0xDF381318,
        0xFA7A92F7, 0xC4F5E3EF, 0x53F04A11, 0xBC20DE5A, 0xA63B321A, 0x23E5D83F, 0x980C357C, 0x589056E7,
        0xE8E9FB40, 0x9B9C4214, 0xCD761EBD, 0xA9AE4D5F, 0xE2528249, 0x75417D21, 0x453457D0, 0x5D0D308A,
        0x9437A016, 0x9744CB81, 0x1C6C63E1, 0xF4364BC1, 0xA2CA2B3D, 0x27C93CC8, 0x886DB465, 0x688F01D1,
        0xFFA4461F, 0xB6B7DDC7, 0x8EF29EAF, 0x2FD5B012, 0x7EC6107B, 0x78B83E54, 0x74FC50D4, 0xBA057767,
        0x9D2EE4AA, 0xD9B30307, 0x6AC2892A, 0x0B85EE1B, 0xCE87D7B9, 0x159FEBBB, 0x62EAB5FE, 0x26935BC0,
        0x9560C5E0, 0xF18B83B1, 0xDB80ADED, 0x611D5928, 0x048C69A1, 0xF6A36BF9, 0x0872092D, 0xF8ACE684,
        0xCF9AABC3, 0x0AB25C3A, 0xDAD29619, 0xA579316E, 0xBFFD480F, 0x00000000, 0x00000000, 0x00000000,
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

}
