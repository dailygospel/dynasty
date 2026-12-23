package dev.dynasty.rpg;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import dev.dynasty.persistence.SectionCodec;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/** Every player's saga, by who they are. */
public final class Sagas {
    /** The section they are saved in. The state it takes is a finished copy, so it can be written on another thread. */
    public static final SectionCodec<JsonElement> CODEC = new SectionCodec<>() {
        @Override
        public String sectionId() {
            return "sagas";
        }

        @Override
        public int currentVersion() {
            return 1;
        }

        @Override
        public JsonElement encode(JsonElement value) {
            return value;
        }

        @Override
        public JsonElement decode(JsonElement data) {
            read(data);
            return data;
        }

        @Override
        public Optional<JsonElement> whenMissing() {
            return Optional.of(new Sagas().write());
        }
    };
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private final Map<String, Saga> byPlayer;

    /** Nobody has set out yet. */
    public Sagas() {
        this(new TreeMap<>());
    }

    private Sagas(Map<String, Saga> byPlayer) {
        this.byPlayer = byPlayer;
    }

    /**
     * @param player who
     * @return their saga, begun if need be
     */
    public Saga of(String player) {
        return byPlayer.computeIfAbsent(player, p -> new Saga());
    }

    /** @return a copy fit for saving */
    public JsonElement write() {
        return GSON.toJsonTree(byPlayer, new TypeToken<TreeMap<String, Saga>>() { }.getType());
    }

    /**
     * @param data what {@link #write} returned
     * @return the sagas
     * @throws IllegalArgumentException if it is malformed
     */
    public static Sagas read(JsonElement data) {
        try {
            return new Sagas(GSON.fromJson(data, new TypeToken<TreeMap<String, Saga>>() { }.getType()));
        } catch (JsonParseException e) {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
    }

    /**
     * @param saga one player's saga
     * @return it alone, to be sent to that player
     */
    public static JsonElement single(Saga saga) {
        return GSON.toJsonTree(saga);
    }

    /**
     * @param data what {@link #single} returned
     * @return the saga
     */
    public static Saga single(JsonElement data) {
        return GSON.fromJson(data, Saga.class);
    }
}
