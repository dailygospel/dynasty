package dev.dynasty.content;

/**
 * Strategic terrain types. The ordinal is stored in saved continent grids, so only ever append.
 */
public enum Terrain {
    /** Sea outside the continent. */
    OCEAN,
    /** Inland water. */
    LAKE,
    /** Shoreline strip. */
    COAST,
    /** Open, fertile farmland. */
    HEARTLAND,
    /** Broadleaf and mixed forest. */
    TEMPERATE_FOREST,
    /** High moor and hill country. */
    HIGHLAND,
    /** Peaks. */
    MOUNTAIN,
    /** Dry grassland. */
    STEPPE,
    /** Wetland. */
    MARSH,
    /** Cold open land. */
    TUNDRA,
    /** Hot, dry frontier. */
    ARID,
    /** Forest saturated by ley energy. */
    ENCHANTED_WOODS,
    /** Land scarred by the Sundering. */
    BLIGHTED;

    /** @return whether the terrain is water */
    public boolean isWater() {
        return this == OCEAN || this == LAKE;
    }

    /** @return the key used in content files */
    public String key() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
