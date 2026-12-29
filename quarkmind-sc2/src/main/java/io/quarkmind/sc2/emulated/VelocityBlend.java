package io.quarkmind.sc2.emulated;

/**
 * SC2's per-loop velocity-blend movement model.
 *
 * <p>Each loop the engine computes a new velocity vector that IS the displacement:
 * <ol>
 *   <li>speed = clamp(length(v) ± ACCEL, ACCEL, CAP)</li>
 *   <li>d = normalise(target - pos) — re-aimed every loop</li>
 *   <li>u = normalise(v); d from rest and close to a corner point; zero when |v|² < ONE</li>
 *   <li>w = normalise(16·d + 15·u)</li>
 *   <li>v = trunc(w · speed / 4096) — v IS the displacement</li>
 *   <li>pos += v</li>
 * </ol>
 *
 * <p>One {@link #normalise} serves all three places and {@link #length} uses the same inverse length. Checked on every
 * recorded step that steers straight for its target: every different one is equal (#895, VelocityBlendTest).
 */
public final class VelocityBlend {

    static final int ONE   = 4096;
    static final int CAP   = 720;
    static final int ACCEL = 40;
    /** 0.375 tiles, the worker's radius. Recorded: turns at once with 1536 fp left after the step, still blends with 1537. */
    static final int TURN_AT_ONCE = 1536;

    static long isqrt(long n) {
        if (n <= 0) return 0;
        long r = (long) Math.sqrt((double) n);
        while (r * r > n) r--;
        while ((r + 1) * (r + 1) <= n) r++;
        return r;
    }

    /** Length of (x, y), rounded to nearest. */
    static int lengthRounded(int x, int y) {
        return (int) ((isqrt(4L * x * x + 4L * y * y) + 1) / 2);
    }

    /** How far a vector of squared length n is shifted right (left if negative) to make its length 15 bits. */
    private static int scale(long n) {
        return 64 - Long.numberOfLeadingZeros(isqrt(n)) - 15;
    }

    /** floor(2^(31+s) / sqrt(n)), 17 bits. */
    private static long inverseLength(long n, int s) {
        if (s <= 0) {return isqrt((1L << (62 + 2 * s)) / n);}
        long whole = (1L << 62) / n, rest = (1L << 62) % n;
        return isqrt((whole << (2 * s)) + (rest << (2 * s)) / n);
    }

    /** Length of the old velocity as SC2 gets it, from the same inverse length: just above a half it can round down. */
    static int length(int x, int y) {
        long n = (long) x * x + (long) y * y;
        if (n == 0) {return 0;}
        int s = scale(n);
        return (int) ((n * inverseLength(n, s) + (1L << (30 + s))) >> (31 + s));
    }

    /** (x, y) scaled to length 4096. */
    static int[] normalise(long x, long y) {
        long n = x * x + y * y;
        if (n == 0) {return new int[]{0, 0};}
        int  s = scale(n);
        long q = inverseLength(n, s);
        return new int[]{timesInverse(s >= 0 ? x >> s : x << -s, q), timesInverse(s >= 0 ? y >> s : y << -s, q)};
    }

    /** t·q one bit of q at a time, from the top. After every two bits t loses its lowest bit, towards minus. Then to nearest. */
    private static int timesInverse(long t, long q) {
        long p = 0;
        for (int bit = 17; bit >= 0; bit--) {
            if ((q >> bit & 1) != 0) {
                int lost = bit > 16 ? 0 : (16 - bit) / 2;
                p += (t >> lost) << (lost + bit);
            }
        }
        return (int) ((p + (1L << 18)) >> 19);
    }

    /**
     * Compute one loop's displacement.
     *
     * @param vx  previous loop's displacement x (0 on first loop)
     * @param vy  previous loop's displacement y (0 on first loop)
     * @param toX remaining x to the point steered for (aim_x - pos_x)
     * @param toY remaining y to the point steered for (aim_y - pos_y)
     * @param op  +1 accelerate, -1 brake
     * @return new velocity = this loop's displacement {vx, vy}
     */
    public static int[] step(int vx, int vy, int toX, int toY, int op) {
        int   speed = Math.clamp(Math.min(CAP, length(vx, vy)) + op * ACCEL, ACCEL, CAP);   // from CAP at most, also when a push made the last step longer
        int[] d     = normalise(toX, toY);
        int[] u     = oldHeading(vx, vy, d, length(toX, toY) - speed);
        int[] w     = normalise(16L * d[0] + 15L * u[0], 16L * d[1] + 15L * u[1]);
        return new int[]{w[0] * speed / ONE, w[1] * speed / ONE};   // integer division cuts towards zero
    }

    /**
     * A step longer than CAP, if only because its longer part was rounded to CAP, as (5, 720) is: SC2 makes it CAP long, the unit
     * vector times CAP, rounded down on the map's axes (#916, chunk L).
     */
    static int[] cutBack(int x, int y) {
        if ((long) x * x + (long) y * y <= (long) CAP * CAP) {return new int[]{x, y};}
        int[] unit = normalise(x, y);
        return new int[]{unit[0] * CAP >> 12, unit[1] * CAP >> 12};
    }

    /** The new heading d from rest, and when this step ends within {@link #TURN_AT_ONCE} of the point steered for; else nothing when slow. */
    private static int[] oldHeading(int vx, int vy, int[] d, int leftAfterStep) {
        if (vx == 0 && vy == 0 || leftAfterStep <= TURN_AT_ONCE) {return d;}
        return (long) vx * vx + (long) vy * vy < ONE ? new int[]{0, 0} : normalise(vx, vy);
    }

    private VelocityBlend() {}
}
