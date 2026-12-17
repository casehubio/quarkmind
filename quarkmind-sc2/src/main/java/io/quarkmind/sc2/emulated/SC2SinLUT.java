package io.quarkmind.sc2.emulated;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;

/**
 * SC2's exact sin lookup table — 368,641 entries covering 0° to 90° in 1/4096 steps.
 * Extracted from SC2 via Galaxy script ({@code docs/sc2-sin-lut-extractor.galaxy}).
 *
 * <p>When the LUT is available, {@link SC2Math#sin(int)} uses direct lookup for
 * zero-drift bit-identical trig. Without it, falls back to minimax polynomial.
 */
public final class SC2SinLUT {

    static final int ENTRIES = 368641;
    private static final int[] TABLE;
    private static final boolean LOADED;

    static {
        int[] table = null;
        boolean loaded = false;
        try (InputStream is = SC2SinLUT.class.getResourceAsStream("/sc2-sin-lut.csv")) {
            if (is != null) {
                table = new int[ENTRIES];
                BufferedReader reader = new BufferedReader(new InputStreamReader(is));
                int idx = 0;
                String line;
                while ((line = reader.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty()) continue;
                    for (String val : line.split(",")) {
                        val = val.trim();
                        if (!val.isEmpty() && idx < ENTRIES) {
                            table[idx++] = Integer.parseInt(val);
                        }
                    }
                }
                loaded = idx == ENTRIES;
                if (!loaded) {
                    System.err.printf("SC2SinLUT: expected %d entries, got %d — falling back to polynomial%n", ENTRIES, idx);
                    table = null;
                }
            }
        } catch (IOException | NumberFormatException e) {
            System.err.println("SC2SinLUT: failed to load — " + e.getMessage());
            table = null;
        }
        TABLE = table;
        LOADED = loaded;
    }

    public static boolean isLoaded() {
        return LOADED;
    }

    /**
     * Sin lookup for angle in [0, 90] degrees (Q19.12 fixed-point).
     * Returns Q19.12 sin value, or -1 if LUT not loaded.
     */
    public static int lookup(int angleDegFixed) {
        if (!LOADED || angleDegFixed < 0 || angleDegFixed > SC2Math.DEG_90) return -1;
        return TABLE[angleDegFixed];
    }

    private SC2SinLUT() {}
}
