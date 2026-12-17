package io.quarkmind.sc2.emulated;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for SC2's exact sin lookup table.
 * When the LUT is loaded (from sc2-sin-lut.csv), verifies known values.
 * When not loaded, verifies the polynomial fallback is reasonable.
 */
class SC2SinLUTTest {

    @Test
    void lutLoadStatus() {
        System.out.printf("SC2SinLUT loaded: %s%n", SC2SinLUT.isLoaded());
        if (!SC2SinLUT.isLoaded()) {
            System.out.println("LUT not found at classpath:/sc2-sin-lut.csv");
            System.out.println("To generate: run docs/sc2-sin-lut-extractor.galaxy in SC2 editor,");
            System.out.println("then convert bank XML to CSV with SC2SinLUTConverter");
        }
    }

    @Test
    void sinBoundaryValues() {
        // sin(0°) = 0, sin(90°) = 1.0 = 4096
        assertEquals(0, SC2Math.sin(SC2Math.DEG_360));
        assertEquals(0, SC2Math.sin(0));
        assertEquals(SC2Fixed.ONE, SC2Math.sin(SC2Math.DEG_90));
        assertEquals(0, SC2Math.sin(SC2Math.DEG_180));
        assertEquals(-SC2Fixed.ONE, SC2Math.sin(SC2Math.DEG_270));
    }

    @Test
    void cosBoundaryValues() {
        assertEquals(SC2Fixed.ONE, SC2Math.cos(0));
        assertEquals(0, SC2Math.cos(SC2Math.DEG_90));
        assertEquals(-SC2Fixed.ONE, SC2Math.cos(SC2Math.DEG_180));
        assertEquals(0, SC2Math.cos(SC2Math.DEG_270));
    }

    @Test
    void sin45_isqrt2Over2() {
        // sin(45°) = sqrt(2)/2 ≈ 0.7071 → fixed = 2896
        int sin45 = SC2Math.sin(SC2Math.DEG_45);
        // Polynomial: should be close to 2896
        assertTrue(Math.abs(sin45 - 2896) <= 2,
                "sin(45°) should be ~2896 (sqrt(2)/2 in Q19.12), got " + sin45);
    }

    @Test
    void sinCosIdentity_unitCircle() {
        // sin²(x) + cos²(x) should be very close to 1.0 (4096) for any angle
        int[] angles = {SC2Math.DEG_45, SC2Fixed.fromString("30") * 4096,
                        SC2Fixed.fromString("60") * 4096, SC2Fixed.fromString("15") * 4096};
        for (int a : angles) {
            int s = SC2Math.sin(a);
            int c = SC2Math.cos(a);
            // sin²+cos² in fixed: mul(s,s) + mul(c,c) should be ~4096
            int sum = SC2Fixed.mul(s, s) + SC2Fixed.mul(c, c);
            assertTrue(Math.abs(sum - SC2Fixed.ONE) <= 3,
                    "sin²+cos²=" + sum + " for angle " + SC2Fixed.toDouble(a) + "° (expected ~4096)");
        }
    }

    @Test
    void lutUsedWhenAvailable() {
        if (!SC2SinLUT.isLoaded()) {
            System.out.println("SKIP: LUT not loaded — run Galaxy script to extract SC2 sin table");
            return;
        }
        // With LUT loaded, sin values come from SC2's exact engine
        int val = SC2SinLUT.lookup(SC2Math.DEG_45);
        assertTrue(val >= 0, "LUT lookup should return valid value for 45°");
        assertEquals(val, SC2Math.sin(SC2Math.DEG_45),
                "SC2Math.sin must use LUT when loaded");
    }
}
