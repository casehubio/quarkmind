package io.quarkmind.sc2.emulated;

import org.junit.jupiter.api.Test;

import static io.quarkmind.sc2.emulated.SC2Fixed.add;
import static io.quarkmind.sc2.emulated.SC2Fixed.div;
import static io.quarkmind.sc2.emulated.SC2Fixed.fromInt;
import static io.quarkmind.sc2.emulated.SC2Fixed.fromString;
import static io.quarkmind.sc2.emulated.SC2Fixed.mul;
import static io.quarkmind.sc2.emulated.SC2Fixed.sqrt;
import static io.quarkmind.sc2.emulated.SC2Fixed.sub;
import static io.quarkmind.sc2.emulated.SC2Fixed.toDouble;
import static io.quarkmind.sc2.emulated.SC2Fixed.toInt;
import static org.junit.jupiter.api.Assertions.assertEquals;

class SC2FixedTest {

    @Test
    void fromString_exactDecimal() {
        assertEquals(3525, fromString("0.8608"));
        assertEquals(4096, fromString("1.0"));
        assertEquals(2048, fromString("0.5"));
        assertEquals(0, fromString("0"));
    }

    @Test
    void fromString_truncatesTowardZero() {
        // 0.3 * 4096 = 1228.8 → truncates to 1228
        assertEquals(1228, fromString("0.3"));
        // -0.3 * 4096 = -1228.8 → truncates toward zero = -1228
        assertEquals(-1228, fromString("-0.3"));
    }

    @Test
    void fromInt_shiftsLeft12() {
        assertEquals(4096, fromInt(1));
        assertEquals(8192, fromInt(2));
        assertEquals(-4096, fromInt(-1));
    }

    @Test
    void toInt_truncatesTowardZero() {
        assertEquals(1, toInt(4096));
        assertEquals(1, toInt(5000));
        assertEquals(0, toInt(4095));
        assertEquals(-1, toInt(-4096));
        assertEquals(0, toInt(-4095));
    }

    @Test
    void add_sub() {
        int a = fromString("1.5");
        int b = fromString("0.25");
        assertEquals(fromString("1.75"), add(a, b));
        assertEquals(fromString("1.25"), sub(a, b));
    }

    @Test
    void mul_truncatesTowardZero() {
        int a = fromString("2.0");
        int b = fromString("3.0");
        assertEquals(fromString("6.0"), mul(a, b));

        // 0.3 * 0.3 = 0.09; fixed: 1228 * 1228 / 4096 = 368
        // 368 / 4096 = 0.08984375 (truncated from 0.09)
        assertEquals(368, mul(fromString("0.3"), fromString("0.3")));
    }

    @Test
    void mul_negativesTruncateTowardZero() {
        // -1228 * 1228 / 4096 = -368 (truncated toward zero, not -369)
        int result = mul(fromString("-0.3"), fromString("0.3"));
        assertEquals(-368, result);
    }

    @Test
    void div_truncatesTowardZero() {
        int a = fromString("6.0");
        int b = fromString("2.0");
        assertEquals(fromString("3.0"), div(a, b));

        // 1 / 3 = 0.333... → 1365/4096 = 0.333251953125
        assertEquals(1365, div(fromString("1.0"), fromString("3.0")));
    }

    @Test
    void sqrt_matchesFixedPoint() {
        // sqrt(4.0) = 2.0
        assertEquals(fromString("2.0"), sqrt(fromString("4.0")));

        // sqrt(2.0) ≈ 1.4142... → 5792/4096 = 1.4140625
        int r = sqrt(fromString("2.0"));
        assertEquals(5792, r);
    }

    @Test
    void probeSpeed_fromXML() {
        // SC2 probe speed from XML: "3.15"
        // 3.15 * 4096 = 12902.4 → truncated to 12902
        int speed = fromString("3.15");
        assertEquals(12902, speed);
        // 12902 / 4096 = 3.14990234375
        assertEquals(3.14990234375, toDouble(speed), 1e-10);
    }

    @Test
    void accelStep_exactlyRepresentable() {
        // 4.9 → fromString = 20070 (4.9 * 4096 = 20070.4 → 20070)
        // 22.4 → fromString = 91750 (22.4 * 4096 = 91750.4 → 91750)
        // div(20070, 91750) = (20070 * 4096) / 91750 = 895
        int accel       = fromString("4.9");
        int loopsPerSec = fromString("22.4");
        int step        = div(accel, loopsPerSec);
        assertEquals(895, step);
        // 895 / 4096 = 0.218505859375 (not exactly 0.21875 — fixed-point truncation)
        assertEquals(0.218505859375, toDouble(step), 1e-12);
    }

    @Test
    void overflowWraps() {
        int big = fromInt(524287);  // Max 19-bit integer
        int one = fromInt(1);
        // Should wrap silently, matching SC2
        int wrapped = add(big, one);
        assertEquals(fromInt(-524288), wrapped);
    }
}
