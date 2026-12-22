package dev.dynasty.combat;

/**
 * How well something blocks.
 *
 * @param arc degrees covered, centred on where the fighter faces
 * @param stability share of a blow's force the arm does not feel; the rest costs stamina
 * @param leak share of the damage that comes through a block
 * @param stopsArrows whether it can catch a missile
 */
public record Guard(double arc, double stability, double leak, boolean stopsArrows) {
    /** Checks ranges. */
    public Guard {
        if (!(arc > 0 && arc <= 360 && stability >= 0 && stability < 1 && leak >= 0 && leak <= 1)) {
            throw new IllegalArgumentException("Not a guard: " + arc + ", " + stability + ", " + leak);
        }
    }
}
