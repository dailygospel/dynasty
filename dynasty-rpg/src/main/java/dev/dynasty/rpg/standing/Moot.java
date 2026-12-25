package dev.dynasty.rpg.standing;

import dev.dynasty.content.Trait;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.realm.Clan;
import dev.dynasty.strategy.realm.Lord;
import dev.dynasty.strategy.realm.StateView;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;
import java.util.function.ToIntFunction;

/**
 * What the lords of a realm say to something their crown means to do. The crown can overrule them, but not for nothing.
 *
 * @param voices every house but the royal one
 */
public record Moot(List<Voice> voices) {
    /** Influence it takes to have the lords agree to a law. */
    public static final int LAW = 40;
    /** What a lord's regard for the crown changes by if they had their way, if they did not mind much, and if they were overruled. */
    public static final int PLEASED = 3;
    /** See {@link #PLEASED}. */
    public static final int GRUDGING = -3;
    /** See {@link #PLEASED}. */
    public static final int OVERRULED = -10;
    /** Opinion that weighs as much as one trait. */
    private static final double FAVOUR = 40;
    /** Who likes a war, before they know against whom. */
    private static final Map<Trait, Double> WAR = Map.of(Trait.WRATHFUL, 1.0, Trait.AMBITIOUS, 0.8, Trait.CRUEL, 0.4, Trait.GREEDY, 0.3, Trait.CAUTIOUS, -1.0, Trait.PATIENT, -0.6,
            Trait.GENEROUS, -0.5, Trait.SCHOLARLY, -0.6, Trait.HONOURABLE, -0.3);

    /**
     * One of them.
     *
     * @param lord who
     * @param land holdings of their house; each counts, and so does the house itself
     * @param mind above 0 if they are for it
     */
    public record Voice(LordId lord, int land, double mind) {
        /** @return whether they are for it; who does not care says yes */
        public boolean aye() {
            return mind >= 0;
        }

        private int weight() {
            return 1 + land;
        }
    }

    /** Defensive copy. */
    public Moot {
        voices = List.copyOf(voices);
    }

    /**
     * @param s world
     * @param crown whose lords are asked
     * @param likes what somebody of a character thinks of it
     * @param opinion what a lord thinks of whoever wears the crown, -100 to 100
     * @return what they say
     */
    public static Moot ask(StateView s, KingdomId crown, ToDoubleFunction<Set<Trait>> likes, ToIntFunction<LordId> opinion) {
        List<Voice> all = new ArrayList<>();
        for (Clan c : s.clansOf(crown)) {
            Lord l = s.lords().get(c.head());
            if (!c.extinct() && !c.player() && l.alive()) {
                all.add(new Voice(l.id(), s.holdings(c.id()).size(), likes.applyAsDouble(l.traits()) + opinion.applyAsInt(l.id()) / FAVOUR));
            }
        }
        return new Moot(all);
    }

    /**
     * @param traits somebody's character
     * @return what they think of a war
     */
    public static double war(Set<Trait> traits) {
        return traits.stream().mapToDouble(t -> WAR.getOrDefault(t, 0.0)).sum();
    }

    /** @return whether those who are for it outweigh the others */
    public boolean carried() {
        return voices.stream().mapToInt(v -> v.aye() ? v.weight() : -v.weight()).sum() >= 0;
    }

    /**
     * @param influence what it takes with the lords' consent
     * @return what it takes as things are
     */
    public int price(int influence) {
        return carried() ? influence : 2 * influence;
    }

    /**
     * @param v one of them
     * @return how their regard for the crown changes if it goes ahead
     */
    public int mark(Voice v) {
        return v.aye() ? PLEASED : carried() ? GRUDGING : OVERRULED;
    }
}
