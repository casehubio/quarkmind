package io.quarkmind.sc2.emulated;

/**
 * SC2's per-loop velocity-blend movement model.
 *
 * <p>Each loop the engine computes a new velocity vector that IS the displacement:
 * <ol>
 *   <li>speed = clamp(round(|v|) ± ACCEL, ACCEL, CAP)</li>
 *   <li>d = unit(target - pos) — re-aimed every loop</li>
 *   <li>w = unitBlend(16·d + 15·unit(v)) — heading blend (skip when |v|² &lt; ONE)</li>
 *   <li>v = trunc(w · speed / 4096) — v IS the displacement</li>
 *   <li>pos += v</li>
 * </ol>
 *
 * <p>The 15/16 heading decay is well-supported (95.4% of 1,358 corner ticks).
 * The bias 7 in unitBlend is empirical — no known mechanism.
 *
 * <p>Discovered via SC2 profiler recordings at 8 mineral patch headings.
 * Validated: 97.8% exact on front-row patches (182/185 steps).
 */
public final class VelocityBlend {

    static final int ONE   = 4096;
    static final int CAP   = 720;
    static final int ACCEL = 40;
    static final int BLEND_BIAS = 7;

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

    /** round(c × 4096 / sqrt(n)) — standard unit-vector component. */
    static int unitComp(long c, long n) {
        if (n <= 0) return 0;
        long r = (isqrt(4 * c * c * ONE * ONE / n) + 1) / 2;
        return (int) (c < 0 ? -r : r);
    }

    /**
     * Blend-quality unit-vector component.
     * floor to 1/65536, add bias/16 of an fp LSB, floor to 1/4096 (signed).
     */
    static int unitBlend(long c, long n) {
        return unitBlend(c, n, BLEND_BIAS);
    }

    static int unitBlend(long c, long n, int bias) {
        if (n <= 0) return 0;
        long t  = (c * c) << 16;
        long hi = t / n;
        long r  = t % n;
        long sq = (hi << 16) + (r << 16) / n;
        long m  = isqrt(sq);
        boolean exact = m * m == sq && (r << 16) % n == 0;
        long g = c < 0 ? (exact ? -m : -m - 1) : m;
        return (int) ((g + bias) >> 4);
    }

    /**
     * Compute one loop's displacement.
     *
     * @param vx  previous loop's displacement x (0 on first loop)
     * @param vy  previous loop's displacement y (0 on first loop)
     * @param toX remaining x to target (target_x - pos_x)
     * @param toY remaining y to target (target_y - pos_y)
     * @param op  +1 accelerate, -1 brake
     * @return new velocity = this loop's displacement {vx, vy}
     */
    public static int[] step(int vx, int vy, int toX, int toY, int op) {
        int speed = Math.max(ACCEL, Math.min(CAP, lengthRounded(vx, vy) + op * ACCEL));

        long n  = (long) toX * toX + (long) toY * toY;
        long v2 = (long) vx * vx + (long) vy * vy;

        int wx = unitComp(toX, n);
        int wy = unitComp(toY, n);

        if (v2 >= ONE) {
            long bx = 16L * wx + 15L * unitComp(vx, v2);
            long by = 16L * wy + 15L * unitComp(vy, v2);
            long b2 = bx * bx + by * by;
            if (b2 > 0) {
                wx = unitBlend(bx, b2);
                wy = unitBlend(by, b2);
            }
        }

        int nvx = wx >= 0 ? (int) ((long) wx * speed / ONE) : (int) -((long) (-wx) * speed / ONE);
        int nvy = wy >= 0 ? (int) ((long) wy * speed / ONE) : (int) -((long) (-wy) * speed / ONE);
        return new int[]{nvx, nvy};
    }

    private VelocityBlend() {}
}
