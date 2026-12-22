package dev.dynasty.rpg.character;

import java.util.List;
import java.util.Map;

/**
 * Who the wanderer was before the story begins.
 *
 * @param id name in the data
 * @param title display name
 * @param text a few lines of history
 * @param attributes points on top of the ordinary
 * @param skills skill values to start with; others start at {@link Sheet#UNTRAINED}
 * @param spells spells known
 * @param items items carried, as item ids with an optional {@code *count}
 * @param purse pence
 */
public record Background(String id, String title, String text, Map<Attribute, Integer> attributes, Map<Skill, Integer> skills,
                         List<String> spells, List<String> items, long purse) {
    /** Defensive copies. */
    public Background {
        attributes = Map.copyOf(attributes);
        skills = Map.copyOf(skills);
        spells = List.copyOf(spells);
        items = List.copyOf(items);
    }
}
