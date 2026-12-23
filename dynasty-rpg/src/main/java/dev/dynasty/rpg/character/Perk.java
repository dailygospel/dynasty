package dev.dynasty.rpg.character;

import java.util.Map;

/**
 * A lasting gift of practice.
 *
 * @param id name in the data
 * @param skill skill it belongs to
 * @param title display name
 * @param text what it does, as shown to the player
 * @param boons what it changes
 */
public record Perk(String id, Skill skill, String title, String text, Map<Boon, Double> boons) {
    /** Defensive copy. */
    public Perk {
        boons = Map.copyOf(boons);
    }
}
