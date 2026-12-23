package dev.dynasty.combat.battle;

/**
 * How a body should move during one tick.
 *
 * @param x blocks east
 * @param z blocks south
 * @param yaw where to look, degrees
 * @param pitch where to look, degrees, positive down
 * @param heading where the legs point: those of the horse, for riders
 * @param run whether the legs run
 */
public record Motion(double x, double z, double yaw, double pitch, double heading, boolean run) {
    /**
     * @param yaw where to look
     * @return standing still
     */
    static Motion still(double yaw) {
        return new Motion(0, 0, yaw, 0, yaw, false);
    }
}
