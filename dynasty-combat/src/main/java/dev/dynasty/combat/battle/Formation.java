package dev.dynasty.combat.battle;

/** How a group stands. */
public enum Formation {
    /** Ranks with room to swing. */
    LINE(1.45, 1.6, 1.7, 1),
    /** Shoulder to shoulder, shields up: slow, hard to break and nearly safe from arrows. */
    WALL(1.0, 1.15, 1.0, 0.5),
    /** Far apart, so that arrows find gaps and horses find nobody. */
    LOOSE(3.0, 2.8, 6, 1.1),
    /** A point that opens a line; for riders. */
    WEDGE(2.6, 2.7, 4, 1);

    private final double beside;
    private final double behind;
    private final double leash;
    private final double pace;

    Formation(double beside, double behind, double leash, double pace) {
        this.beside = beside;
        this.behind = behind;
        this.leash = leash;
        this.pace = pace;
    }

    /** @return blocks somebody may leave their place to strike */
    public double leash() {
        return leash;
    }

    /** @return share of the usual walking speed at which the whole of it moves */
    public double pace() {
        return pace;
    }

    /**
     * @param count people
     * @return ranks they stand in
     */
    public int ranks(int count) {
        return switch (this) {
            case LOOSE -> count < 8 ? 1 : 2;
            case WEDGE -> (int) Math.ceil((Math.sqrt(8.0 * count + 1) - 1) / 2);
            default -> count < 7 ? 1 : count < 28 ? 2 : 3;
        };
    }

    /**
     * Lays out places, front rank first, each rank from left to right.
     *
     * @param count people
     * @param scale room each needs compared to somebody on foot
     * @return for each, blocks to the right of the middle and blocks behind the front
     */
    public double[][] places(int count, double scale) {
        double[][] out = new double[count][];
        int ranks = ranks(count);
        int n = 0;
        if (this == WEDGE) {
            for (int r = 0; r < ranks; r++) {
                for (int i = 0; i <= r && n < count; i++) {
                    out[n++] = new double[] {(i - r / 2.0) * beside * scale, r * behind * scale};
                }
            }
            return out;
        }
        int wide = (count + ranks - 1) / ranks;
        for (int r = 0; r < ranks; r++) {
            int here = Math.min(wide, count - n);
            for (int i = 0; i < here; i++) {
                // Every other rank looks through the gaps of the one before.
                double shift = r % 2 == 1 && here == wide ? 0.25 : 0;
                out[n++] = new double[] {(i - (here - 1) / 2.0 + shift) * beside * scale, r * behind * scale};
            }
        }
        return out;
    }

    /**
     * @param count people
     * @param scale room each needs compared to somebody on foot
     * @return blocks from the first to the last in a rank
     */
    public double width(int count, double scale) {
        int ranks = ranks(count);
        return this == WEDGE ? (ranks - 1) * beside * scale : ((count + ranks - 1) / ranks - 1) * beside * scale;
    }
}
