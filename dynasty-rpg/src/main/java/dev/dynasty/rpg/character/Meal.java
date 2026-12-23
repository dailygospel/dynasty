package dev.dynasty.rpg.character;

import java.util.List;

/**
 * Something eaten before a fight that is felt for a while after. Nobody starves without one.
 *
 * @param id id
 * @param place place among all meals; a higher one is the better meal
 * @param items what counts as this meal, by item id; empty for the plainest, which is any other food
 * @param minutes how long it lasts
 * @param mending how many times as fast wounds close out of danger
 * @param health points of health on top of the usual
 * @param stamina points of stamina on top of the usual
 */
public record Meal(String id, int place, List<String> items, int minutes, double mending, double health, double stamina) {
    private static final int MINUTE = 1200;

    /** Checks that nobody is worse off for having eaten. */
    public Meal {
        if (minutes <= 0 || mending < 1 || health < 0 || stamina < 0) {
            throw new IllegalArgumentException("A meal does good, for a while: " + id);
        }
        items = List.copyOf(items);
    }

    /** @return ticks it lasts */
    public long ticks() {
        return (long) minutes * MINUTE;
    }
}
