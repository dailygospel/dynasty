package dev.dynasty.mod.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PlateauMathTest {
    @Test
    void weightIsOneInsideZeroOutsideAndMonotonicBetween() {
        assertEquals(1.0F, PlateauMath.weight(0, 48, 40));
        assertEquals(1.0F, PlateauMath.weight(48, 48, 40));
        assertEquals(0.0F, PlateauMath.weight(88, 48, 40));
        float prev = 1.0F;
        for (int d = 48; d <= 88; d++) {
            float w = PlateauMath.weight(d, 48, 40);
            assertTrue(w <= prev + 1e-6F, "non-increasing at " + d);
            prev = w;
        }
    }

    @Test
    void insideRadiusSurfaceIsExactlyAtSurfaceY() {
        // Solid at surfaceY, air at surfaceY + 1, regardless of natural terrain.
        for (float natural : new float[] {-5F, 0F, 5F}) {
            assertTrue(PlateauMath.blend(natural, 10, 10, 90, 90, 48, 40) > 0, "solid at surface");
            assertTrue(PlateauMath.blend(natural, 10, 10, 91, 90, 48, 40) < 0, "air above surface");
        }
    }

    @Test
    void outsideFalloffIsUntouched() {
        assertEquals(3.25F, PlateauMath.blend(3.25F, 200, 0, 64, 90, 48, 40));
    }
}
