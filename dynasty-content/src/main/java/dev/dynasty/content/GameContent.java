package dev.dynasty.content;

import dev.dynasty.core.id.DynastyId;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/** An immutable, fully validated content set. All lists have a stable order (sorted by id). */
public final class GameContent {
    private final List<Good> goods;
    private final List<Recipe> recipes;
    private final Map<Terrain, TerrainProfile> terrains;
    private final List<Culture> cultures;
    private final Map<String, String> text;
    private final Map<DynastyId, Good> goodsById = new TreeMap<>();
    private final Map<DynastyId, Culture> culturesById = new TreeMap<>();

    GameContent(List<Good> goods, List<Recipe> recipes, Map<Terrain, TerrainProfile> terrains, List<Culture> cultures,
                Map<String, String> text) {
        this.goods = List.copyOf(goods);
        this.recipes = List.copyOf(recipes);
        this.terrains = Collections.unmodifiableMap(new TreeMap<>(terrains));
        this.cultures = List.copyOf(cultures);
        this.text = Collections.unmodifiableMap(new TreeMap<>(text));
        goods.forEach(g -> goodsById.put(g.id(), g));
        cultures.forEach(c -> culturesById.put(c.id(), c));
    }

    /**
     * Loads the content shipped with DYNASTY.
     *
     * @return validated content
     * @throws ContentException listing every problem if anything is invalid
     */
    public static GameContent loadBundled() {
        return new ContentLoader(ContentLoader::readBundled).load();
    }

    /** @return goods; a good's position equals its {@link Good#index()} */
    public List<Good> goods() {
        return goods;
    }

    /** @return workshop recipes */
    public List<Recipe> recipes() {
        return recipes;
    }

    /** @return profile per land terrain */
    public Map<Terrain, TerrainProfile> terrains() {
        return terrains;
    }

    /** @return cultures */
    public List<Culture> cultures() {
        return cultures;
    }

    /** @return display text templates by key, with {@code {0}}-style arguments */
    public Map<String, String> text() {
        return text;
    }

    /**
     * @param id good id
     * @return the good, if known
     */
    public Optional<Good> good(DynastyId id) {
        return Optional.ofNullable(goodsById.get(id));
    }

    /**
     * @param id culture id
     * @return the culture
     * @throws IllegalArgumentException if unknown
     */
    public Culture culture(DynastyId id) {
        Culture c = culturesById.get(id);
        if (c == null) {
            throw new IllegalArgumentException("Unknown culture: " + id);
        }
        return c;
    }
}
