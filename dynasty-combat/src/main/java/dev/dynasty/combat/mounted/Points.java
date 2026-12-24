package dev.dynasty.combat.mounted;

/**
 * A horse in numbers from 1 to 100, for whoever has to choose one. 100 is the best that is bred of any kind.
 *
 * @param speed how fast it gallops
 * @param start how soon it does
 * @param health how much it takes to bring it down
 * @param charge how hard it hits
 */
public record Points(int speed, int start, int health, int charge) {
    /** What a horse is built for. */
    public enum Purpose {
        /** Riding people down. */
        CHARGE,
        /** Standing its ground among them. */
        FRONT,
        /** Outrunning everybody. */
        CHASE,
        /** Being gone before the answer comes. */
        SKIRMISH,
        /** Long ways and hard knocks. */
        ROAD,
        /** A bit of everything. */
        RIDING;

        /** @return its name in the language file */
        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /**
     * @param s horse
     * @return its points
     */
    public static Points of(Steed s) {
        return new Points(rate(s.speed(), 0.32, 0.584), rate(s.acceleration(), 0.006, 0.0144), rate(s.health(), 70, 196), rate(s.weight(), 0.7, 1.553));
    }

    private static int rate(double value, double none, double best) {
        return Math.clamp(Math.round(100 * (value - none) / (best - none)), 1, 100);
    }

    /** @return what it is good for */
    public Purpose purpose() {
        if (health + charge > 115) {
            return charge >= health ? Purpose.CHARGE : Purpose.FRONT;
        }
        if (speed >= 78) {
            return Purpose.CHASE;
        }
        if (start >= 65) {
            return Purpose.SKIRMISH;
        }
        return health >= 32 ? Purpose.ROAD : Purpose.RIDING;
    }
}
