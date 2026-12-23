package dev.dynasty.mod.campaign;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import dev.dynasty.persistence.SectionCodec;
import dev.dynasty.terrain.LandModel;
import java.util.Optional;

/**
 * Remembers by which edition of the settlement plans a world is being built, see {@link LandModel#LAYOUT}. Otherwise an
 * update would move houses in a town that already stands.
 */
final class LayoutCodec implements SectionCodec<Integer> {
    static final LayoutCodec INSTANCE = new LayoutCodec();

    private LayoutCodec() {
    }

    @Override
    public String sectionId() {
        return "layout";
    }

    @Override
    public int currentVersion() {
        return 1;
    }

    @Override
    public JsonElement encode(Integer value) {
        return new JsonPrimitive(value);
    }

    @Override
    public Integer decode(JsonElement data) {
        int layout = data.getAsInt();
        if (layout < 1 || layout > LandModel.LAYOUT) {
            throw new IllegalArgumentException("Unknown settlement plans " + layout);
        }
        return layout;
    }

    /** Campaigns from before this was written down have the first edition. */
    @Override
    public Optional<Integer> whenMissing() {
        return Optional.of(1);
    }
}
