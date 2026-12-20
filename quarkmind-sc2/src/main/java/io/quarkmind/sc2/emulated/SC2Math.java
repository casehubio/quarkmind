package io.quarkmind.sc2.emulated;

/**
 * Deterministic integer-only math for SC2 fixed-point. No IEEE 754 anywhere.
 * All inputs and outputs are Q19.12 fixed-point (SC2Fixed values).
 *
 * <p><b>FAIL-FAST POLICY:</b> Every function in this class must produce values
 * bit-identical to SC2's Galaxy engine. No approximations, no polynomial
 * fallbacks, no "close enough." If the SC2 sin/cos LUT is not loaded,
 * sin/cos/atan2 throw immediately rather than return approximate values.
 * An approximate result that silently passes through corrupts every downstream
 * calculation — direction decomposition, walk deltas, arrival positions — and
 * the error compounds across hundreds of loops. Fail-fast surfaces the problem
 * at the source instead of producing plausible-but-wrong simulation output.
 *
 * <p>sqrt uses binary digit-by-digit (integer-only, deterministic).
 * sin/cos use SC2's exact LUT extracted from the Galaxy engine via unit-position encoding.
 * atan2 inverts the sin LUT (binary search + linear interpolation).
 */
public final class SC2Math {
    private static final int SHIFT = 12;
    private static final int SCALE = 4096;

    public static final int DEG_45  = 184320;
    public static final int DEG_90  = 368640;
    public static final int DEG_135 = 552960;
    public static final int DEG_180 = 737280;
    public static final int DEG_270 = 1105920;
    public static final int DEG_360 = 1474560;

    public static int sqrt(int fixed) {
        if (fixed <= 0) return 0;
        long val = ((long) fixed) << SHIFT;
        long res = 0;
        long bit = 1L << 46;
        while (bit > val) bit >>= 2;
        while (bit != 0) {
            if (val >= res + bit) {
                val -= res + bit;
                res = (res >> 1) + bit;
            } else {
                res >>= 1;
            }
            bit >>= 2;
        }
        return (int) res;
    }

    /**
     * Euclidean distance in Q19.12 fixed-point without intermediate truncation.
     * Standard SC2Fixed.mul truncates small-value squares to zero (e.g., 18² >> 12 = 0).
     * This method uses full-precision 64-bit squaring before the sqrt.
     *
     * <p><b>Not used in production movement code.</b> SC2 uses SC2Fixed.mul truncation
     * for distance in direction decomposition — the truncation IS SC2's algorithm.
     * This method is for diagnostics and dock distance verification.
     */
    public static int dist(int dxFp, int dyFp) {
        long sumSq = (long) dxFp * dxFp + (long) dyFp * dyFp;
        if (sumSq <= 0) {return 0;}
        long res = 0;
        long bit = 1L << 46;
        while (bit > sumSq) {bit >>= 2;}
        while (bit != 0) {
            if (sumSq >= res + bit) {
                sumSq -= res + bit;
                res = (res >> 1) + bit;
            } else {
                res >>= 1;
            }
            bit >>= 2;
        }
        return (int) res;
    }


    /**
     * SC2-exact sin from the extracted LUT. Fails fast if the LUT is not loaded —
     * no polynomial fallback. See class Javadoc for rationale.
     */
    public static int sin(int angleDegFixed) {
        int angle = angleDegFixed % DEG_360;
        if (angle < 0) {angle += DEG_360;}
        int sign = 1;
        if (angle >= DEG_180) {
            angle -= DEG_180;
            sign = -1;
        }
        if (angle > DEG_90) {angle = DEG_180 - angle;}
        if (angle == 0) {return 0;}
        if (angle == DEG_90) {return sign * SCALE;}

        int lut = SC2SinLUT.lookup(angle);
        if (lut < 0) {throw new IllegalStateException("SC2 sin LUT not loaded — exact SC2 values required");}
        return sign * lut;
    }

    public static int cos(int angleDegFixed) {
        return sin(angleDegFixed + DEG_90);
    }

    /**
     * atan2 derived from the SC2 sin LUT by inverse lookup. Fails fast if the
     * LUT is not loaded. Uses the smaller of |y|/dist or |x|/dist for the
     * inverse-sin search to maximise precision near axis-aligned directions.
     */
    public static int atan2(int y, int x) {
        if (x == 0 && y == 0) {return 0;}
        if (!SC2SinLUT.isLoaded()) {
            throw new IllegalStateException("SC2 sin LUT not loaded — exact SC2 values required");
        }
        int absX = Math.abs(x);
        int absY = Math.abs(y);
        int dist = sqrt(SC2Fixed.mul(absX, absX) + SC2Fixed.mul(absY, absY));
        if (dist == 0) {return 0;}
        int angle;
        if (absY <= absX) {
            int sinVal = SC2Fixed.div(absY, dist);
            angle = SC2SinLUT.lookupAngle(sinVal);
        } else {
            int cosVal = SC2Fixed.div(absX, dist);
            angle = DEG_90 - SC2SinLUT.lookupAngle(cosVal);
        }
        if (x < 0) {angle = DEG_180 - angle;}
        if (y < 0) {angle = -angle;}
        return angle;
    }

    private SC2Math() {}
}
