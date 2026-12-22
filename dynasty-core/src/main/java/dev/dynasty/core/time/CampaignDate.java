package dev.dynasty.core.time;

/**
 * A calendar position derived from a strategic tick count.
 *
 * <p>1 strategic tick = 1 hour; {@value #HOURS_PER_DAY} hours/day; {@value #DAYS_PER_SEASON} days/season;
 * 4 seasons/year. Years and days are 1-based for display; hour is 0-based.
 *
 * @param year year, starting at 1
 * @param season season
 * @param dayOfSeason day within season, 1..{@value #DAYS_PER_SEASON}
 * @param hour hour of day, 0..23
 */
public record CampaignDate(long year, Season season, int dayOfSeason, int hour) {
    /** Hours in a day. */
    public static final int HOURS_PER_DAY = 24;
    /** Days in a season. */
    public static final int DAYS_PER_SEASON = 28;
    /** Days in a year. */
    public static final int DAYS_PER_YEAR = DAYS_PER_SEASON * 4;
    /** Ticks (hours) in a year. */
    public static final long TICKS_PER_YEAR = (long) DAYS_PER_YEAR * HOURS_PER_DAY;

    /** Validates ranges. */
    public CampaignDate {
        if (year < 1 || dayOfSeason < 1 || dayOfSeason > DAYS_PER_SEASON || hour < 0 || hour >= HOURS_PER_DAY) {
            throw new IllegalArgumentException("Invalid date: y" + year + " " + season + " d" + dayOfSeason + " h" + hour);
        }
    }

    /**
     * Converts a non-negative tick count to a date.
     *
     * @param tick strategic ticks since campaign start
     * @return the date
     */
    public static CampaignDate fromTick(long tick) {
        if (tick < 0) {
            throw new IllegalArgumentException("tick < 0: " + tick);
        }
        long year = tick / TICKS_PER_YEAR + 1;
        long inYear = tick % TICKS_PER_YEAR;
        int dayOfYear = (int) (inYear / HOURS_PER_DAY);
        int hour = (int) (inYear % HOURS_PER_DAY);
        Season season = Season.values()[dayOfYear / DAYS_PER_SEASON];
        return new CampaignDate(year, season, dayOfYear % DAYS_PER_SEASON + 1, hour);
    }

    /** @return the tick this date corresponds to */
    public long toTick() {
        long dayOfYear = (long) season.ordinal() * DAYS_PER_SEASON + (dayOfSeason - 1);
        return (year - 1) * TICKS_PER_YEAR + dayOfYear * HOURS_PER_DAY + hour;
    }

    /** @return absolute day index since campaign start, 0-based */
    public long absoluteDay() {
        return toTick() / HOURS_PER_DAY;
    }
}
