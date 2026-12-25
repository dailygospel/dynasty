package dev.dynasty.rpg.company;

import dev.dynasty.content.TroopKind;
import java.util.List;

/**
 * A kind of soldier for hire.
 *
 * @param id name in the data
 * @param title display name
 * @param role how they fight, by its name in {@code roles.json}
 * @param tier rank, from 1
 * @param bounty pence to hire one
 * @param wage pence per day
 * @param culture people they come from, by culture id
 * @param kind what they are to a host
 * @param next what they can become; empty at the top, and a choice if there are two
 * @param experience fights it takes to be ready for that, in points
 * @param promotion pence it costs
 * @param order an order of their own that trains them and lends them out; empty for the soldiers of a people
 */
public record Troop(String id, String title, String role, String culture, TroopKind kind, int tier, long bounty, long wage, List<String> next, int experience, long promotion, String order) {
    /** Defensive copy. */
    public Troop {
        next = List.copyOf(next);
    }
}
