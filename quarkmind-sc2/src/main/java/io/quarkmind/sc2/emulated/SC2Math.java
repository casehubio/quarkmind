package io.quarkmind.sc2.emulated;

/**
 * Deterministic integer-only math for SC2 fixed-point. No IEEE 754 anywhere.
 * sqrt uses binary digit-by-digit. sin/cos/atan2 use minimax polynomials.
 * All inputs and outputs are Q19.12 fixed-point (SC2Fixed values).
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

        // Use SC2's exact LUT when available
        int lut = SC2SinLUT.lookup(angle);
        if (lut >= 0) {return sign * lut;}

        // Fallback: minimax polynomial (not bit-identical to SC2)
        long t    = ((long) angle << 28) / DEG_90;
        long t2   = (t * t) >> 28;
        long c1   = 421657428L, c3 = -173399672L, c5 = 21392320L;
        long poly = c3 + ((c5 * t2) >> 28);
        poly = c1 + ((poly * t2) >> 28);
        long result = (t * poly) >> 28;
        return sign * (int) (result >> 16);
    }

    public static int cos(int angleDegFixed) {
        return sin(angleDegFixed + DEG_90);
    }

    public static int atan2(int y, int x) {
        if (x == 0 && y == 0) {return 0;}
        if (SC2SinLUT.isLoaded()) {return atan2Lut(y, x);}
        long absX = Math.abs((long) x);
        long absY = Math.abs((long) y);
        long angle;
        if (absX >= absY) {
            angle = atanOctantDeg((absY << 28) / absX);
        } else {
            angle = DEG_90 - atanOctantDeg((absX << 28) / absY);
        }
        if (x < 0) {angle = DEG_180 - angle;}
        if (y < 0) {angle = -angle;}
        return (int) angle;
    }

    private static int atan2Lut(int y, int x) {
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


    private static long atanOctantDeg(long r) {
        long r2 = (r * r) >> 28;
        long a1 = 15380218880L, a3 = -5126738944L, a5 = 3076043776L;
        long a7 = -2197174272L, a9 = 1026201600L;
        long poly = a7 + ((a9 * r2) >> 28);
        poly = a5 + ((poly * r2) >> 28);
        poly = a3 + ((poly * r2) >> 28);
        poly = a1 + ((poly * r2) >> 28);
        return ((r * poly) >> 28) >> 16;
    }

    private SC2Math() {}
}
