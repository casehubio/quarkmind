package io.quarkmind.sc2.emulated;

/**
 * SC2 20.12 fixed-point arithmetic. 1-bit sign, 19-bit integer, 12-bit fractional.
 * Smallest increment: 1/4096 = 0.000244u. Matches SC2's internal representation
 * for all positions, velocities, radii, and angles (physics doc §Fixed-Point).
 */
public final class SC2Fixed {
    public static final int SHIFT = 12;
    public static final int SCALE = 1 << SHIFT;

    public static int fromDouble(double val) {
        return (int) (val * SCALE);
    }

    public static int fromFloat(float val) {
        return (int) (val * SCALE);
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

    public static int multiply(int a, int b) {
        return (int) (((long) a * (long) b) >> SHIFT);
    }

    public static int divide(int a, int b) {
        return (int) (((long) a << SHIFT) / b);
    }

    public static int sqrt(int a) {
        if (a <= 0) return 0;
        long val = (long) a << SHIFT;
        long r = (long) Math.sqrt(val);
        return (int) r;
    }

    public static int max(int a, int b) {
        return Math.max(a, b);
    }

    public static int min(int a, int b) {
        return Math.min(a, b);
    }

    private SC2Fixed() {}
}
