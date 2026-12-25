package dev.dynasty.strategy.holding;

import dev.dynasty.content.Trait;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * A law of a whole realm. It touches every holding of it, whoever holds it, and no two lords think the same of it.
 *
 * @param id name in the data
 * @param subject what it is about; a realm has one law at the most on each subject
 * @param title display name
 * @param boons what it changes in every holding
 * @param levy how many follow the call to arms compared with old custom
 * @param likes what lords of a character think of it, above 0 if they are for it
 */
public record Law(String id, String subject, String title, Boons boons, double levy, Map<Trait, Double> likes) {
    /** Sorted defensive copy; checks ranges. */
    public Law {
        Map<Trait, Double> m = new EnumMap<>(Trait.class);
        m.putAll(likes);
        likes = Collections.unmodifiableMap(m);
        if (!(levy >= 0.5 && levy <= 2) || likes.isEmpty()) {
            throw new IllegalArgumentException("Nobody would argue about the law '" + id + "'");
        }
    }

    /**
     * @param traits somebody's character
     * @return how much they are for it; negative if against
     */
    public double pleases(Collection<Trait> traits) {
        return traits.stream().mapToDouble(t -> likes.getOrDefault(t, 0.0)).sum();
    }
}
