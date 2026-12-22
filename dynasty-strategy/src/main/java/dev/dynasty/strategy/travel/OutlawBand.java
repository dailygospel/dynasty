package dev.dynasty.strategy.travel;

/**
 * Outlaws living in a hideout.
 *
 * @param hideout position in {@code ContinentMap.pointsOfInterest()}
 * @param strength how many can fight; 0 while the camp stands empty
 * @param quietUntil first day on which new people may join
 */
public record OutlawBand(int hideout, int strength, long quietUntil) {
    /** A band never grows beyond this. */
    public static final int MOST = 9;
    /** Days a beaten camp stays empty. */
    public static final int QUIET = 5;
}
