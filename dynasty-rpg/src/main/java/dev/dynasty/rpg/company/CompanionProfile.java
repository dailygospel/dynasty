package dev.dynasty.rpg.company;

import java.util.Map;
import java.util.Set;

/**
 * Somebody with a story of their own.
 *
 * @param id name in the data
 * @param name display name
 * @param title what they are
 * @param role how they fight, by its name in {@code roles.json}
 * @param text a few words about them
 * @param quest story of their own
 * @param likes kinds of deeds that win them over
 * @param dislikes kinds of deeds that put them off
 * @param talents what they are good at when they look after a place, by name: martial, stewardship, diplomacy, learning; 9 is ordinary
 */
public record CompanionProfile(String id, String name, String title, String role, String text, String quest, Set<Leaning> likes, Set<Leaning> dislikes,
                               Map<String, Integer> talents) {
    /** What a deed says about whoever does it. */
    public enum Leaning {
        /** Sparing somebody. */
        MERCY,
        /** Hurting somebody who need not be hurt. */
        CRUELTY,
        /** Standing where others would run. */
        COURAGE,
        /** Taking what one can get. */
        GREED,
        /** Giving without being asked. */
        CHARITY,
        /** Telling the truth when it costs something. */
        HONESTY,
        /** Getting there by a side door. */
        GUILE,
        /** Wanting to know. */
        LEARNING,
        /** Bending the knee. */
        LOYALTY,
        /** Bending to nobody. */
        FREEDOM;

        /** @return name in data and text keys */
        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** What a deed they like or dislike changes. */
    public static final int STEP = 6;
    /** Approval of somebody who has only just joined. */
    public static final int STRANGER = 10;
    /** From here on they speak of what weighs on them. */
    public static final int TRUST = 16;
    /** From here on they would follow anywhere, and fight like it. */
    public static final int DEVOTION = 50;
    /** Below this they leave. */
    public static final int ENOUGH = -30;

    /** Defensive copies. */
    public CompanionProfile {
        likes = Set.copyOf(likes);
        dislikes = Set.copyOf(dislikes);
        talents = Map.copyOf(talents);
        if (likes.stream().anyMatch(dislikes::contains)) {
            throw new IllegalArgumentException(id + " cannot make up their mind");
        }
    }

    /**
     * @param deed what was done
     * @return by how much it changes their approval
     */
    public int feels(Leaning deed) {
        return likes.contains(deed) ? STEP : dislikes.contains(deed) ? -STEP : 0;
    }
}
