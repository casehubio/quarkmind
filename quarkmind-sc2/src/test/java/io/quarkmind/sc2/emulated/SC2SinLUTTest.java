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

    @Test
    void atan2Lut_cardinalDirections() {
        if (!SC2SinLUT.isLoaded()) {return;}
        assertEquals(0, SC2Math.atan2(0, 4096));
        assertEquals(SC2Math.DEG_90, SC2Math.atan2(4096, 0));
        assertEquals(SC2Math.DEG_180, SC2Math.atan2(0, -4096));
        assertEquals(-SC2Math.DEG_90, SC2Math.atan2(-4096, 0));
    }

    @Test
    void atan2Lut_45degrees() {
        if (!SC2SinLUT.isLoaded()) {return;}
        int angle = SC2Math.atan2(1000, 1000);
        int diff  = Math.abs(angle - SC2Math.DEG_45);
        assertTrue(diff <= 200,
                   "atan2(1000,1000) should be ~45° (tolerance for sqrt truncation), got " +
                   SC2Fixed.toDouble(angle) + "° (diff=" + diff + " fp)");
    }

    @Test
    void atan2Lut_roundTrip() {
        if (!SC2SinLUT.isLoaded()) {return;}
        int[] testAngles = {
                0, SC2Math.DEG_45, SC2Math.DEG_90,
                30 * 4096, 60 * 4096, 85 * 4096,
                10 * 4096, 75 * 4096
        };
        for (int angleFp : testAngles) {
            int s         = SC2Math.sin(angleFp);
            int c         = SC2Math.cos(angleFp);
            int recovered = SC2Math.atan2(s, c);
            int diff      = Math.abs(recovered - angleFp);
            assertTrue(diff <= 4096,
                       "Round-trip atan2(sin(a),cos(a)) for " + SC2Fixed.toDouble(angleFp) +
                       "°: expected ~" + angleFp + " got " + recovered + " (diff=" + diff + " fp)");
        }
    }

    @Test
    void lookupAngle_inversesLookup() {
        if (!SC2SinLUT.isLoaded()) {return;}
        for (int deg = 0; deg <= 90; deg++) {
            int sinVal    = SC2Math.sin(deg * 4096);
            int recovered = SC2SinLUT.lookupAngle(sinVal);
            int expected  = deg * 4096;
            assertTrue(Math.abs(recovered - expected) <= 1,
                       "lookupAngle(sin(" + deg + "°)) = " + recovered + ", expected " + expected);
        }
    }
}
