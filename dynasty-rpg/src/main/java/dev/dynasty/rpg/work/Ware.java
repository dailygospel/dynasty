package dev.dynasty.rpg.work;

import java.util.stream.Stream;

/**
 * Something a shop sells that is not a trade good.
 *
 * @param item item id with an optional {@code *count}; empty if it is no thing
 * @param spell spell taught; empty if it is no lesson
 * @param horse kind of horse; empty if it is none
 * @param price pence
 */
public record Ware(String item, String spell, String horse, long price) {
    /** Checks that it is one of the three. */
    public Ware {
        if (Stream.of(item, spell, horse).filter(s -> !s.isEmpty()).count() != 1 || price <= 0) {
            throw new IllegalArgumentException("A ware is a thing, a lesson or a horse, at a price: " + item + spell + horse);
        }
    }
}
