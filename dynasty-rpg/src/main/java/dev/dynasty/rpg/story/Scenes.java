package dev.dynasty.rpg.story;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Where the stories of the six peoples take place, who and what is there, and what has to be fought for: everything about them
 * that is neither said nor written in the journal.
 *
 * @param places places by name
 * @param parts people and things by name
 * @param fights fights by name
 */
public record Scenes(Map<String, Place> places, Map<String, Part> parts, Map<String, Fight> fights) {
    /** Said of a place under the land: where whoever kept it fell, not where its door is. */
    public static final String END = "/end";

    /** What a place is. */
    public enum Kind {
        /** Somewhere in a settlement of one people. */
        INDOORS,
        /** Open ground outside a settlement. */
        OPEN,
        /** A place under the land. */
        DELVE
    }

    /**
     * One place.
     *
     * @param id name
     * @param kind what it is
     * @param culture whose settlement it is in; empty unless it is indoors
     * @param site the settlement it is preferably in: a village, a castle or a town; empty unless it is indoors
     * @param spots buildings and the kind of spot in them, the best first, each as {@code building/kind/number}; empty unless it is indoors
     * @param near the place whose settlement it is around; empty if it is indoors
     * @param delve which kind of place under the land; empty unless it is one
     * @param set what is built there: a beacon, a camp; empty unless it is open ground
     */
    public record Place(String id, Kind kind, String culture, String site, List<String> spots, String near, String delve, String set) {
        /** Copies the list. */
        public Place {
            spots = List.copyOf(spots);
        }

        /** @return what is heard of whoever has ended what kept a place under the land */
        public String event() {
            return "clear:" + id;
        }
    }

    /**
     * Somebody or something that is only there while a story needs it.
     *
     * @param id name
     * @param when what has to be so; one of these lists is enough
     * @param at where, a place or the end of one
     * @param right blocks to the right of that
     * @param back blocks behind it
     * @param role what they are; empty for a thing
     * @param name what they are called; empty for a thing
     * @param title name of what people call them in the language file; empty if their role says it
     * @param item what lies there; empty for somebody
     * @param talk what they talk about, or what there is to read
     * @param clip how they stand or sit
     * @param sits whether they sit
     * @param tough how much more they can take than others like them, if it comes to blows
     * @param woman whether somebody whose clothes do not say so is a woman
     */
    public record Part(String id, List<List<Check>> when, String at, int right, int back, String role, String name, String title, String item, String talk, String clip, boolean sits, double tough, boolean woman) {
        /** Copies the list. */
        public Part {
            when = List.copyOf(when);
        }

        /** @return the flag that remembers that somebody has beaten them */
        public String beaten() {
            return id + "_beaten";
        }

        /** @return the flag that remembers that somebody has taken it */
        public String taken() {
            return id + "_taken";
        }

        /**
         * @param facts what is so
         * @return whether the story needs them
         */
        public boolean due(Facts facts) {
            return when.stream().anyMatch(all -> all.stream().allMatch(c -> c.holds(facts)));
        }

        /** @return whether they fight if it comes to that */
        public boolean fights() {
            return tough > 0;
        }
    }

    /**
     * One of those who come.
     *
     * @param role what they are
     * @param name what they are called; empty for one of many
     * @param tough how much more they can take than others of their kind
     * @param woman whether somebody whose clothes do not say so is a woman
     */
    public record Comer(String role, String name, double tough, boolean woman) {
        /**
         * @param text role, and for somebody in particular {@code |name|tough}, and for some of them {@code |woman}
         * @return who that is
         */
        public static Comer parse(String text) {
            String[] w = text.split("\\|");
            return new Comer(w[0], w.length > 1 ? w[1] : "", w.length > 2 ? Double.parseDouble(w[2]) : 1, w.length > 3 && w[3].equals("woman"));
        }
    }

    /**
     * Two lines at the edge of the screen.
     *
     * @param title the headline
     * @param text more about it
     */
    public record Word(String title, String text) {
    }

    /**
     * Those who come at once.
     *
     * @param word what is said when they do
     * @param who who
     */
    public record Wave(Word word, List<Comer> who) {
        /** Copies the list. */
        public Wave {
            who = List.copyOf(who);
        }
    }

    /**
     * Somebody has to stand their ground somewhere. Whoever does is told {@code hold:<id>}.
     *
     * @param id name
     * @param when what has to be so
     * @param at where
     * @param arrival whether it begins as soon as somebody gets there, instead of when somebody gives the word
     * @param mercy whether nobody dies in it
     * @param hue colour in which they rise out of the ground; empty if they walk
     * @param ready what is said before it begins
     * @param lost what is said if it was for nothing
     * @param waves who comes
     * @param more who comes besides if somebody has brought friends
     * @param beside who stands with the player
     */
    public record Fight(String id, List<Check> when, String at, boolean arrival, boolean mercy, String hue, Word ready, Word lost, List<Wave> waves, List<String> more, List<Comer> beside) {
        /** Copies the lists. */
        public Fight {
            when = List.copyOf(when);
            waves = List.copyOf(waves);
            more = List.copyOf(more);
            beside = List.copyOf(beside);
        }

        /** @return what is heard of whoever has won it */
        public String event() {
            return "hold:" + id;
        }
    }

    /** Keeps the order of the file. */
    public Scenes {
        places = Collections.unmodifiableMap(places);
        parts = Collections.unmodifiableMap(parts);
        fights = Collections.unmodifiableMap(fights);
        for (Place p : places.values()) {
            require(p.kind == Kind.INDOORS ? !p.culture.isEmpty() && !p.site.isEmpty() && !p.spots.isEmpty() : places.containsKey(p.near) && places.get(p.near).kind == Kind.INDOORS, p.id + " is nowhere");
            require((p.kind == Kind.DELVE) != p.delve.isEmpty() && (p.kind == Kind.OPEN) != p.set.isEmpty(), p.id + " is not that kind of place");
        }
        for (Part p : parts.values()) {
            require(place(places, p.at) != null && (!p.at.endsWith(END) || place(places, p.at).kind == Kind.DELVE), p.id + " is at '" + p.at + "', and there is no such place");
            require(p.role.isEmpty() != p.item.isEmpty() && p.role.isEmpty() == p.name.isEmpty(), p.id + " is neither somebody nor something");
            require(!p.when.isEmpty() && !p.talk.isEmpty(), p.id + " is there for nothing");
        }
        for (Fight f : fights.values()) {
            require(place(places, f.at) != null && !f.waves.isEmpty(), f.id + " takes place nowhere");
        }
    }

    private static void require(boolean ok, String message) {
        if (!ok) {
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * @param at a place, or the end of one
     * @return the place; null if there is none like that
     */
    public Place place(String at) {
        return place(places, at);
    }

    private static Place place(Map<String, Place> all, String at) {
        return all.get(at.endsWith(END) ? at.substring(0, at.length() - END.length()) : at);
    }

    /** @return the flags that are left behind when somebody is beaten or something is taken */
    public Set<String> flags() {
        Set<String> out = new HashSet<>();
        parts.values().stream().filter(Part::fights).forEach(p -> out.add(p.beaten()));
        parts.values().stream().filter(p -> p.role.isEmpty()).forEach(p -> out.add(p.taken()));
        return out;
    }

    /** @return what the world tells whoever has won a fight, or ended what kept a place under the land */
    public Set<String> events() {
        Set<String> out = new HashSet<>();
        fights.values().forEach(f -> out.add(f.event()));
        places.values().stream().filter(p -> p.kind == Kind.DELVE).forEach(p -> out.add(p.event()));
        return out;
    }
}
