package dev.dynasty.mod.war;

import dev.dynasty.core.id.DynastyId;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.realm.StateView;

/**
 * Under which colours a crown marches. The oldest crown of a people bears the arms of that people; every one that came after it
 * bears the same sign in other colours, as younger houses do. Whatever has arms on it, from a shield to a tent, is kept in both.
 */
public final class Heraldry {
    /** What the arms of a younger house end with. */
    private static final String YOUNGER = "_cadet";

    private Heraldry() {
    }

    /**
     * @param s the realm
     * @param crown a crown
     * @param culture a people whose clothes its soldiers wear
     * @return its arms: name of a culture without namespace, and an ending for a younger house
     */
    public static String arms(StateView s, KingdomId crown, DynastyId culture) {
        boolean younger = s.kingdoms().values().stream().anyMatch(k -> k.culture().equals(culture) && k.id().value() < crown.value());
        return culture.path() + (younger ? YOUNGER : "");
    }

    /**
     * @param arms the arms of a house
     * @return those of the other house of the same people
     */
    static String other(String arms) {
        return arms.endsWith(YOUNGER) ? arms.substring(0, arms.length() - YOUNGER.length()) : arms + YOUNGER;
    }
}
