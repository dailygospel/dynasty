package dev.dynasty.rpg.character;

import java.util.Map;

/**
 * A lasting gift of practice.
 *
 * @param id name in the data
 * @param skill skill it belongs to
 * @param pair which pair it belongs to, from 0; a pair opens once the one before it is complete
 * @param title display name
 * @param text what it does, as shown to the player
 * @param boons what it changes
 */
public record Perk(String id, Skill skill, int pair, String title, String text, Map<Boon, Double> boons) {
    /** Defensive copy. */
    public Perk {
        boons = Map.copyOf(boons);
    }
}
