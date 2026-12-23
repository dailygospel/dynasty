package dev.dynasty.rpg.story;

import java.util.Collection;
import java.util.List;

/**
 * Something a player could do next, offered for as long as it makes sense. Leads are no stories: nothing is lost by passing them over.
 *
 * @param id name
 * @param when when it is worth doing
 * @param text what to do, in a few words
 * @param how where to begin and what comes of it
 * @param mark place it begins at, as in a {@link Quest.Goal}; empty if it has none
 */
public record Lead(String id, List<Check> when, String text, String how, String mark) {
    /** Copies the list. */
    public Lead {
        when = List.copyOf(when);
    }

    /**
     * @param all every lead there is, the most important first
     * @param facts what is the case
     * @return those that are worth following now
     */
    public static List<Lead> open(Collection<Lead> all, Facts facts) {
        return all.stream().filter(l -> l.when.stream().allMatch(c -> c.holds(facts))).toList();
    }
}
