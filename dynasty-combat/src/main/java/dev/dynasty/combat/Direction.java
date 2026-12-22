package dev.dynasty.combat;

/** Where a fighter is moving when it acts, relative to where it looks. */
public enum Direction {
    /** Standing still. */
    NONE(0, 0),
    /** Forward. */
    FORWARD(1, 0),
    /** Backward. */
    BACK(-1, 0),
    /** To the left. */
    LEFT(0, 1),
    /** To the right. */
    RIGHT(0, -1);

    private final int forward;
    private final int left;

    Direction(int forward, int left) {
        this.forward = forward;
        this.left = left;
    }

    /** @return 1 ahead, -1 behind, 0 neither */
    public int forward() {
        return forward;
    }

    /** @return 1 to the left, -1 to the right, 0 neither */
    public int left() {
        return left;
    }

    /**
     * Sideways wins over ahead, so that circling an enemy while closing in still counts as circling.
     *
     * @param forward movement ahead
     * @param left movement to the left
     * @return the nearest direction
     */
    public static Direction of(double forward, double left) {
        if (Math.abs(left) > 0.1 && Math.abs(left) >= Math.abs(forward) * 0.9) {
            return left > 0 ? LEFT : RIGHT;
        }
        return forward > 0.1 ? FORWARD : forward < -0.1 ? BACK : NONE;
    }
}
