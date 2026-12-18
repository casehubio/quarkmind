package io.quarkmind.sc2.emulated;

/**
 * SC2 20.12 fixed-point arithmetic. 1-bit sign, 19-bit integer, 12-bit fractional.
 * Smallest increment: 1/4096 = 0.000244u.
 *
 * <p>All positions, velocities, radii, and angles in SC2 use this representation.
 * Truncation toward zero matches Galaxy script. Overflow wraps silently (Java int).
 *
 * <p>Uses {@code / SCALE} not {@code >> SHIFT} — division truncates toward zero
 * for negative values, matching SC2. Right-shift rounds toward negative infinity.
 *
 * <p>No fromDouble — IEEE 754 cannot represent most decimals exactly. SC2 parses
 * from XML strings directly to fixed-point. Use {@link #fromString(String)}.
 */
public final class SC2Fixed {
    public static final int SHIFT = 12;
    public static final int SCALE = 4096;
    public static final int ONE   = 4096;
    public static final int ZERO  = 0;

    public static int fromString(String decimalStr) {
        return new java.math.BigDecimal(decimalStr)
                       .multiply(java.math.BigDecimal.valueOf(SCALE))
                       .setScale(0, java.math.RoundingMode.DOWN)
                       .intValue();
    }

    public static int fromInt(int val) {
        return val << SHIFT;
    }

    // Boundary converters for values already in the fixed-point pipeline
// (positions/speeds truncated by toFixed). NOT for parsing raw data — use fromString.
    static int fromFloat(float val) {
        return Math.round(val * SCALE);
    }

    static int fromDouble(double val) {
        return (int) Math.round(val * SCALE);
    }


    public static int toInt(int fixed) {
        return fixed / SCALE;
    }

    public static double toDouble(int fixed) {
        return (double) fixed / SCALE;
    }

    public static float toFloat(int fixed) {
        return (float) fixed / SCALE;
    }

    public static int add(int a, int b) {
        return a + b;
    }

    public static int sub(int a, int b) {
        return a - b;
    }

    public static int mul(int a, int b) {
        return (int) (((long) a * (long) b) / SCALE);
    }

    public static int div(int a, int b) {
        return (int) (((long) a * SCALE) / b);
    }

    public static int sqrt(int a) {
        return SC2Math.sqrt(a);
    }

    public static int max(int a, int b) {
        return Math.max(a, b);
    }

    public static int min(int a, int b) {
        return Math.min(a, b);
    }

    public static int abs(int a) {
        return Math.abs(a);
    }

    private SC2Fixed() {}
}
