package dev.dynasty.combat;

import java.util.Locale;

/** What hurts. Armour answers each type differently. */
public enum DamageType {
    /** Edges. Stopped by mail. */
    SLASH,
    /** Points and arrows. Stopped by plate. */
    PIERCE,
    /** Weight. Felt through anything rigid. */
    BLUNT,
    /** Flame. */
    FIRE,
    /** Cold. */
    FROST,
    /** Raw ley energy. */
    ARCANE;

    /** @return name in data files */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
