package dev.dynasty.mod.client.prefs;

/**
 * Decides how much splendour a machine can afford: takes some away when pictures come too slowly for a while, and gives it back
 * when there is time to spare. Knows nothing of the game, so that it can be tested.
 */
final class Governor {
    /** How often it can take something away. */
    static final int MOST = 4;
    /** Pictures may come this much more slowly than they should before anything is done. */
    private static final double SLACK = 0.93;
    /** Seconds of slow pictures after which something is taken away. */
    private static final double PATIENCE = 2;
    /** Seconds of good ones after which something is given back for a trial, at first and at most. */
    private static final double TRIAL = 12;
    private static final double LONGEST_TRIAL = 400;
    /** A trial that fails within this many seconds was a mistake. */
    private static final double PROBATION = 20;

    private int level;
    private double slow;
    private double good;
    private double wait = TRIAL;
    private double since = Double.POSITIVE_INFINITY;

    /**
     * Looks at the pictures of the last while.
     *
     * @param seconds how long that was
     * @param pictures how many there were
     * @param target how many there should be in a second; 0 for no matter
     * @return how much is taken away now, from 0 to {@link #MOST}
     */
    int look(double seconds, int pictures, int target) {
        if (target <= 0) {
            forget();
            return 0;
        }
        since += seconds;
        if (pictures / seconds < target * SLACK) {
            good = 0;
            slow += seconds;
            if (slow >= PATIENCE && level < MOST) {
                level++;
                slow = 0;
                // What was just given back was too much. The next trial has to wait longer, or it would go up and down for ever.
                wait = since < PROBATION ? Math.min(wait * 2, LONGEST_TRIAL) : wait;
                since = Double.POSITIVE_INFINITY;
            }
        } else {
            slow = Math.max(0, slow - seconds);
            good += seconds;
            if (good >= wait && level > 0) {
                level--;
                good = 0;
                since = 0;
            } else if (since > 2 * PROBATION && since < Double.POSITIVE_INFINITY) {
                wait = TRIAL;
            }
        }
        return level;
    }

    /** Starts anew. */
    void forget() {
        level = 0;
        slow = 0;
        good = 0;
        wait = TRIAL;
        since = Double.POSITIVE_INFINITY;
    }
}
