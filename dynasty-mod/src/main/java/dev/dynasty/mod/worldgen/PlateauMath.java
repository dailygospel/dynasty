package dev.dynasty.mod.worldgen;

/**
 * Pure math for settlement plateaus, kept free of Minecraft types so it is unit-testable.
 *
 * <p>Inside {@code radius} the terrain is fully replaced by a flat surface at {@code surfaceY}; between
 * {@code radius} and {@code radius + falloff} it blends smoothly back into natural terrain.
 */
public final class PlateauMath {
    /** Density gradient per block of the plateau (matches the rough steepness of vanilla terrain density). */
    public static final float DENSITY_PER_BLOCK = 1.0F / 8.0F;

    private PlateauMath() {
    }

    /**
     * Blend weight of the plateau at horizontal distance {@code dist} from the centre.
     *
     * @param dist horizontal distance in blocks
     * @param radius fully flat radius
     * @param falloff blend width beyond the radius
     * @return 1 inside the radius, 0 beyond radius + falloff, smoothstep in between
     */
    public static float weight(double dist, int radius, int falloff) {
        if (dist <= radius) {
            return 1.0F;
        }
        if (falloff <= 0 || dist >= radius + falloff) {
            return 0.0F;
        }
        double t = 1.0 - (dist - radius) / falloff;
        return (float) (t * t * (3.0 - 2.0 * t));
    }

    /**
     * Plateau density: positive (solid) below the surface, negative (air) above.
     *
     * @param blockY sample height
     * @param surfaceY plateau top
     * @return density
     */
    public static float plateauDensity(int blockY, int surfaceY) {
        return (surfaceY - blockY + 0.5F) * DENSITY_PER_BLOCK;
    }

    /**
     * Final density at a point.
     *
     * @param natural vanilla density at the point
     * @param dx x offset from centre
     * @param dz z offset from centre
     * @param blockY sample height
     * @param surfaceY plateau top
     * @param radius flat radius
     * @param falloff blend width
     * @return blended density
     */
    public static float blend(float natural, int dx, int dz, int blockY, int surfaceY, int radius, int falloff) {
        float w = weight(Math.sqrt((double) dx * dx + (double) dz * dz), radius, falloff);
        if (w <= 0.0F) {
            return natural;
        }
        return natural + (plateauDensity(blockY, surfaceY) - natural) * w;
    }
}
