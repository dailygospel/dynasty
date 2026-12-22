package dev.dynasty.rpg.company;

/**
 * A kind of soldier for hire.
 *
 * @param id name in the data
 * @param title display name
 * @param role how they fight, by its name in {@code roles.json}
 * @param tier rank, from 1
 * @param bounty pence to hire one
 * @param wage pence per day
 * @param next what they can become; empty at the top
 * @param experience fights it takes to be ready for that, in points
 * @param promotion pence it costs
 */
public record Troop(String id, String title, String role, int tier, long bounty, long wage, String next, int experience, long promotion) {
}
