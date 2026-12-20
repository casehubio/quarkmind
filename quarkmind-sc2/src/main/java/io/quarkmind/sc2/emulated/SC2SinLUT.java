package io.quarkmind.sc2.emulated;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;

/**
 * SC2's exact sin/cos values at integer degrees, extracted from the Galaxy
 * Sin()/Cos() functions via unit-position encoding.
 *
 * <p>91 entries (0°–90°). For sub-degree angles, linearly interpolates
 * between adjacent entries. When the LUT is available, {@link SC2Math#sin(int)}
 * uses it instead of the minimax polynomial fallback.
 */
public final class SC2SinLUT {

    private static final int SCALE = 4096;
    private static final int[] SIN_TABLE;
    private static final int[] COS_TABLE;
    private static final boolean LOADED;

    static {
        int[] sinTab = null;
        int[] cosTab = null;
        boolean loaded = false;
        try (InputStream is = SC2SinLUT.class.getResourceAsStream("/sc2-sin-cos-exact.csv")) {
            if (is != null) {
                sinTab = new int[91];
                cosTab = new int[91];
                BufferedReader reader = new BufferedReader(new InputStreamReader(is));
                String line;
                int count = 0;
                while ((line = reader.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty() || line.startsWith("angle")) continue;
                    String[] parts = line.split(",");
                    int deg = Integer.parseInt(parts[0].trim());
                    if (deg >= 0 && deg <= 90) {
                        sinTab[deg] = Integer.parseInt(parts[1].trim());
                        cosTab[deg] = Integer.parseInt(parts[2].trim());
                        count++;
                    }
                }
                loaded = count == 91;
                if (!loaded) {
                    System.err.printf("SC2SinLUT: expected 91 entries, got %d%n", count);
                    sinTab = null;
                    cosTab = null;
                }
            }
        } catch (IOException | NumberFormatException e) {
            System.err.println("SC2SinLUT: failed to load — " + e.getMessage());
            sinTab = null;
            cosTab = null;
        }
        SIN_TABLE = sinTab;
        COS_TABLE = cosTab;
        LOADED = loaded;
    }

    public static boolean isLoaded() {
        return LOADED;
    }

    /**
     * Sin lookup for angle in [0, 90] degrees (Q19.12 fixed-point).
     * Exact at integer degrees; linearly interpolates between entries.
     * Returns Q19.12 sin value, or -1 if LUT not loaded.
     */
    public static int lookup(int angleDegFixed) {
        if (!LOADED || angleDegFixed < 0 || angleDegFixed > SC2Math.DEG_90) return -1;
        int deg = angleDegFixed / SCALE;
        int frac = angleDegFixed % SCALE;
        if (frac == 0) return SIN_TABLE[deg];
        if (deg >= 90) return SIN_TABLE[90];
        int a = SIN_TABLE[deg];
        int b = SIN_TABLE[deg + 1];
        return a + (int) (((long) (b - a) * frac) / SCALE);
    }

    /**
     * Cos lookup for angle in [0, 90] degrees (Q19.12 fixed-point).
     */
    public static int lookupCos(int angleDegFixed) {
        if (!LOADED || angleDegFixed < 0 || angleDegFixed > SC2Math.DEG_90) return -1;
        int deg = angleDegFixed / SCALE;
        int frac = angleDegFixed % SCALE;
        if (frac == 0) return COS_TABLE[deg];
        if (deg >= 90) return COS_TABLE[90];
        int a = COS_TABLE[deg];
        int b = COS_TABLE[deg + 1];
        return a + (int) (((long) (b - a) * frac) / SCALE);
    }


    /**
     * Inverse sin lookup: given a sin value in [0, SCALE], returns the angle
     * in Q19.12 fixed-point degrees in [0, DEG_90].
     * Uses binary search on the sin table + linear interpolation for sub-degree.
     */
    public static int lookupAngle(int sinVal) {
        if (!LOADED) {return -1;}
        if (sinVal <= 0) {return 0;}
        if (sinVal >= SCALE) {return SC2Math.DEG_90;}
        int lo = 0, hi = 89;
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            if (SIN_TABLE[mid] <= sinVal) {lo = mid;} else {hi = mid - 1;}
        }
        int a    = SIN_TABLE[lo];
        int b    = SIN_TABLE[lo + 1];
        int frac = (b > a) ? (int) (((long) (sinVal - a) * SCALE) / (b - a)) : 0;
        return lo * SCALE + frac;
    }

    private SC2SinLUT() {}
}
