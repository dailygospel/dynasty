package dev.dynasty.rpg.chronicle;

import java.util.ArrayList;
import java.util.List;

/**
 * Something the player put away, and where.
 *
 * @param x block x
 * @param y block y
 * @param z block z
 * @param near name of the settlement it is in, or of the nearest one
 * @param within whether it is in that settlement
 * @param things what of its contents is the player's
 */
public record Stash(int x, int y, int z, String near, boolean within, List<Thing> things) {
    /** Defensive copy. */
    public Stash {
        things = List.copyOf(things);
    }

    /**
     * Things of one kind.
     *
     * @param id item id
     * @param grade number of the grade it is made in
     * @param name text key of the name it has of its own; empty if it has none
     * @param count how many
     */
    public record Thing(String id, int grade, String name, int count) {
        /**
         * @param o other things
         * @return whether they are the same but for their number
         */
        public boolean isLike(Thing o) {
            return id.equals(o.id) && grade == o.grade && name.equals(o.name);
        }

        /**
         * @param n how many
         * @return that many of these
         */
        public Thing times(int n) {
            return new Thing(id, grade, name, n);
        }
    }

    /** @return the name by which it is asked for */
    public String key() {
        return x + "," + y + "," + z;
    }

    /** @return how many things there are */
    public int count() {
        return things.stream().mapToInt(Thing::count).sum();
    }

    /**
     * @param things things in any order, the same kind possibly more than once
     * @return one entry for each kind, in the order they first came
     */
    public static List<Thing> sorted(List<Thing> things) {
        List<Thing> out = new ArrayList<>();
        for (Thing t : things) {
            int i = 0;
            while (i < out.size() && !out.get(i).isLike(t)) {
                i++;
            }
            if (i < out.size()) {
                out.set(i, t.times(out.get(i).count + t.count));
            } else {
                out.add(t);
            }
        }
        return out;
    }

    /**
     * Whose is what in a chest that others may use as well: what the player puts in is theirs. What they take out they take from
     * their own first, and they never own more than there is.
     *
     * @param mine what was theirs before they opened it
     * @param before what was in it then
     * @param after what is in it now
     * @return what is theirs now
     */
    public static List<Thing> settle(List<Thing> mine, List<Thing> before, List<Thing> after) {
        List<Thing> out = new ArrayList<>();
        for (Thing t : sorted(after)) {
            int n = Math.clamp((long) of(mine, t) + t.count - of(before, t), 0, t.count);
            if (n > 0) {
                out.add(t.times(n));
            }
        }
        return out;
    }

    private static int of(List<Thing> things, Thing kind) {
        return things.stream().filter(kind::isLike).mapToInt(Thing::count).sum();
    }
}
