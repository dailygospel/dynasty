package dev.dynasty.combat.mounted;

/**
 * How a horse moves: it takes time to gather speed, and the faster it goes the wider it turns. The same rules move the
 * horses of soldiers and those of players.
 */
public final class Gallop {
    /** Slower than this it walks. */
    public static final double WALK = 0.13;
    /** Faster than this it gallops, and a couched lance goes through armour. */
    public static final double CHARGE = 0.3;
    private static final double BRAKE = 0.028;
    private static final double COAST = 0.006;

    private Gallop() {
    }

    /**
     * @param steed horse
     * @param speed blocks per tick now
     * @param wish share of its best speed that the rider asks for; negative to step back
     * @return blocks per tick after this tick
     */
    public static double speed(Steed steed, double speed, double wish) {
        double want = wish < 0 ? -0.07 : steed.speed() * Math.min(1, wish);
        if (want > speed) {
            // The last of the speed comes slowest.
            double left = 1 - 0.55 * Math.max(0, speed) / steed.speed();
            return Math.min(want, speed + steed.acceleration() * left);
        }
        return Math.max(want, speed - (wish <= 0 ? BRAKE : BRAKE * 0.5 + COAST));
    }

    /**
     * @param speed blocks per tick
     * @return most degrees it can turn in a tick
     */
    public static double turn(double speed) {
        double s = Math.abs(speed);
        return s < 0.08 ? 9 : Math.max(2.1, 9 - (s - 0.08) * 19);
    }

    /**
     * Turns a heading towards another.
     *
     * @param yaw degrees now
     * @param want degrees wished
     * @param speed blocks per tick
     * @return degrees after this tick
     */
    public static double turn(double yaw, double want, double speed) {
        double most = turn(speed);
        return yaw + Math.clamp(Math.IEEEremainder(want - yaw, 360), -most, most);
    }
}
