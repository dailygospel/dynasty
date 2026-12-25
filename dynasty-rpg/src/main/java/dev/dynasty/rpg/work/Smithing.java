package dev.dynasty.rpg.work;

import dev.dynasty.combat.Grade;
import dev.dynasty.rpg.standing.Rank;
import java.util.Collections;
import java.util.Map;
import java.util.Optional;

/**
 * What a smith asks for to better a piece of gear, and the pieces that have a story.
 *
 * @param steps how each grade above plain is reached
 * @param pieces what can be bettered, by item id
 * @param storied pieces with a name and a history, by id
 */
public record Smithing(Map<Grade, Step> steps, Map<String, Piece> pieces, Map<String, Storied> storied) {
    /**
     * The way to a grade.
     *
     * @param material item id of the metal it takes
     * @param count how much of it, for a piece of the smallest bulk
     * @param rank what somebody must be before a smith does such work for them
     * @param price share of the piece's worth that the work costs
     */
    public record Step(String material, int count, Rank rank, double price) {
        /** Nothing is for free. */
        public Step {
            if (material.isEmpty() || count < 1 || !(price > 0)) {
                throw new IllegalArgumentException("Nobody works for " + count + " " + material + " at " + price);
            }
        }
    }

    /**
     * Something a smith can work on.
     *
     * @param worth price of a plain one, in pence
     * @param bulk how much more metal it takes than the smallest pieces
     */
    public record Piece(long worth, int bulk) {
        /** Checks ranges. */
        public Piece {
            if (worth <= 0 || bulk < 1) {
                throw new IllegalArgumentException("A piece of " + bulk + " worth " + worth);
            }
        }
    }

    /**
     * A piece that somebody has carried before.
     *
     * @param item item id
     * @param grade how well it is made
     * @param title its name
     * @param text its history in a line or two
     */
    public record Storied(String item, Grade grade, String title, String text) {
    }

    /**
     * What it takes to better one piece.
     *
     * @param to the grade it will have
     * @param material item id of the metal
     * @param count how much of it
     * @param rank what one must be
     * @param price pence
     */
    public record Work(Grade to, String material, int count, Rank rank, long price) {
        /**
         * @param who what somebody is
         * @param metal how much of the material they carry
         * @param purse pence they have
         * @return why the smith does not start: {@code rank}, {@code metal} or {@code coin}; empty if he does
         */
        public String refusal(Rank who, int metal, long purse) {
            return who.compareTo(rank) < 0 ? "rank" : metal < count ? "metal" : purse < price ? "coin" : "";
        }
    }

    /** Checks that every grade can be reached and every story is about something real. */
    public Smithing {
        steps = Collections.unmodifiableMap(steps);
        pieces = Collections.unmodifiableMap(pieces);
        storied = Collections.unmodifiableMap(storied);
        for (Grade g : Grade.values()) {
            // What comes after a Masterwork is not a smith's business.
            if (g != Grade.PLAIN && g.compareTo(Grade.MASTERWORK) <= 0 && !steps.containsKey(g)) {
                throw new IllegalArgumentException("No smith knows how to make anything " + g.key());
            }
        }
        for (Map.Entry<String, Storied> s : storied.entrySet()) {
            if (!pieces.containsKey(s.getValue().item())) {
                throw new IllegalArgumentException(s.getKey() + ": no smith can work on " + s.getValue().item());
            }
        }
    }

    /**
     * @param item item id
     * @param now grade it has
     * @return what it takes to better it; empty if it cannot get any better, or is nothing a smith works on
     */
    public Optional<Work> work(String item, Grade now) {
        Piece p = pieces.get(item);
        return p == null ? Optional.empty() : now.next().map(to -> {
            Step s = steps.get(to);
            return new Work(to, s.material(), s.count() * p.bulk(), s.rank(), Math.round(p.worth() * s.price()));
        });
    }
}
