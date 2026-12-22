package dev.dynasty.combat;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * An amount of harm, by type.
 *
 * @param amounts points per type; absent means none
 */
public record Damage(Map<DamageType, Double> amounts) {
    /** No harm. */
    public static final Damage NONE = new Damage(Map.of());

    /** Defensive copy. */
    public Damage {
        EnumMap<DamageType, Double> m = new EnumMap<>(DamageType.class);
        m.putAll(amounts);
        amounts = Collections.unmodifiableMap(m);
    }

    /** @return points over all types */
    public double total() {
        return amounts.values().stream().mapToDouble(Double::doubleValue).sum();
    }

    /** @return the type that contributes most; blunt if there is no harm at all */
    public DamageType mainType() {
        return amounts.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(DamageType.BLUNT);
    }

    /**
     * @param factor multiplier
     * @return every amount multiplied
     */
    public Damage scaled(double factor) {
        EnumMap<DamageType, Double> m = new EnumMap<>(DamageType.class);
        amounts.forEach((t, v) -> m.put(t, v * factor));
        return new Damage(m);
    }

    /**
     * What gets through armour: {@code Σ amount × (1 − resistance)}.
     *
     * @param armour what the victim wears
     * @return points of health lost
     */
    public double against(Armour armour) {
        double sum = 0;
        for (Map.Entry<DamageType, Double> e : amounts.entrySet()) {
            sum += e.getValue() * (1 - armour.resistance(e.getKey()));
        }
        return sum;
    }
}
