package dev.dynasty.rpg.company;

/**
 * Somebody with a story of their own.
 *
 * @param id name in the data
 * @param name display name
 * @param title what they are
 * @param role how they fight, by its name in {@code roles.json}
 * @param text a few words about them
 */
public record CompanionProfile(String id, String name, String title, String role, String text) {
}
