package dev.dynasty.combat;

import java.util.Map;

/**
 * What a fighter wears.
 *
 * @param id name in the data
 * @param resistances share of each damage type stopped, up to {@link #MOST}; absent means none
 * @param poise how much battering it takes to stagger the wearer
 */
public record Armour(String id, Map<DamageType, Double> resistances, double poise) {
    /** Nothing makes anyone invulnerable. */
    public static final double MOST = 0.8;

    /** Defensive copy. */
    public Armour {
        resistances = Map.copyOf(resistances);
        for (Map.Entry<DamageType, Double> e : resistances.entrySet()) {
            if (!(e.getValue() >= -1 && e.getValue() <= MOST)) {
                throw new IllegalArgumentException(id + ": resistance to " + e.getKey().key() + " is " + e.getValue());
            }
        }
        if (!(poise > 0)) {
            throw new IllegalArgumentException(id + ": poise must be positive");
        }
    }

    /**
     * @param type damage type
     * @return share stopped
     */
    public double resistance(DamageType type) {
        return resistances.getOrDefault(type, 0.0);
    }
}
