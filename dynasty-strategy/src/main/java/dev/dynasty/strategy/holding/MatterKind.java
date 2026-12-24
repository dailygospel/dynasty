package dev.dynasty.strategy.holding;

import java.util.List;
import java.util.Map;

/**
 * Something that can happen in a holding, and what its lord can do about it.
 *
 * @param id name in data and language files
 * @param weight how often it comes up compared with others
 * @param when what has to be the case
 * @param choices what can be done; the last one costs nothing and is what happens when nobody decides
 */
public record MatterKind(String id, double weight, List<Demand> when, List<Choice> choices) {
    /**
     * One way to deal with it.
     *
     * @param id name in language files
     * @param coin pence it costs its lord
     * @param goods what it takes from the lord's stores, by good
     * @param skill what helps: {@code martial}, {@code stewardship}, {@code diplomacy} or {@code learning}
     * @param outcomes what may come of it
     */
    public record Choice(String id, long coin, Map<String, Integer> goods, String skill, List<Outcome> outcomes) {
        /** Defensive copies. */
        public Choice {
            goods = java.util.Collections.unmodifiableMap(new java.util.TreeMap<>(goods));
            outcomes = List.copyOf(outcomes);
        }
    }

    /**
     * One way it can end.
     *
     * @param id name in language files
     * @param weight how likely it is compared with the others
     * @param good whether skill makes it likelier
     * @param prosperity added at once
     * @param loyalty added at once
     * @param security added at once
     * @param coin pence the people hand their lord; negative if it goes the other way
     * @param people share of the people who come; negative for those who die or leave
     * @param food share of the food in store that is gained, or lost
     * @param soldiers who join the garrison, or are lost
     * @param goods what is put into the lord's stores, by good
     */
    public record Outcome(String id, double weight, boolean good, double prosperity, double loyalty, double security, long coin, double people,
                          double food, int soldiers, Map<String, Integer> goods) {
        /** Defensive copy. */
        public Outcome {
            goods = java.util.Collections.unmodifiableMap(new java.util.TreeMap<>(goods));
        }
    }

    /** Defensive copies. */
    public MatterKind {
        when = List.copyOf(when);
        choices = List.copyOf(choices);
        if (choices.size() < 2 || choices.getLast().coin() != 0 || !choices.getLast().goods().isEmpty()) {
            throw new IllegalArgumentException(id + " needs a choice, and a last one that costs nothing");
        }
    }
}
