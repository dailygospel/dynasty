package dev.dynasty.rpg.work;

/**
 * Something a shop sells that is not a trade good.
 *
 * @param item item id with an optional {@code *count}; empty for lessons
 * @param spell spell taught; empty for things
 * @param price pence
 */
public record Ware(String item, String spell, long price) {
    /** Checks that it is one or the other. */
    public Ware {
        if (item.isEmpty() == spell.isEmpty() || price <= 0) {
            throw new IllegalArgumentException("A ware is a thing or a lesson, at a price: " + item + spell);
        }
    }
}
