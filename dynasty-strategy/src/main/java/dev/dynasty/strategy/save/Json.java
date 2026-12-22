package dev.dynasty.strategy.save;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.TypeAdapter;
import com.google.gson.TypeAdapterFactory;
import com.google.gson.reflect.TypeToken;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonWriter;
import dev.dynasty.content.GameContent;
import dev.dynasty.content.Good;
import dev.dynasty.core.id.DynastyId;
import dev.dynasty.strategy.economy.GoodVector;
import dev.dynasty.strategy.id.ClanId;
import dev.dynasty.strategy.id.KingdomId;
import dev.dynasty.strategy.id.LordId;
import dev.dynasty.strategy.id.RegionId;
import dev.dynasty.strategy.id.SettlementId;
import dev.dynasty.strategy.realm.Clan;
import java.io.IOException;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.IntFunction;
import java.util.function.ToIntFunction;

/**
 * Gson setup for strategic records: compact ids, and goods stored by name rather than position. Optionals are arrays of
 * zero or one element, because Gson drops null fields when writing and would hand them back as null on load.
 */
final class Json {
    private Json() {
    }

    static Gson create(GameContent content) {
        return new GsonBuilder().disableHtmlEscaping().enableComplexMapKeySerialization()
                .registerTypeAdapter(RegionId.class, id(RegionId::value, RegionId::new))
                .registerTypeAdapter(SettlementId.class, id(SettlementId::value, SettlementId::new))
                .registerTypeAdapter(KingdomId.class, id(KingdomId::value, KingdomId::new))
                .registerTypeAdapter(ClanId.class, id(ClanId::value, ClanId::new))
                .registerTypeAdapter(LordId.class, id(LordId::value, LordId::new))
                .registerTypeAdapter(DynastyId.class, new DynastyIdAdapter())
                .registerTypeAdapter(GoodVector.class, new GoodVectorAdapter(content))
                .registerTypeAdapter(OptionalLong.class, new OptionalLongAdapter())
                .registerTypeAdapterFactory(new OptionalFactory())
                .registerTypeAdapterFactory(new ClanFactory())
                .create();
    }

    private static <T> TypeAdapter<T> id(ToIntFunction<T> value, IntFunction<T> create) {
        return new TypeAdapter<>() {
            @Override
            public void write(JsonWriter out, T v) throws IOException {
                out.value(value.applyAsInt(v));
            }

            @Override
            public T read(JsonReader in) throws IOException {
                return create.apply(in.nextInt());
            }
        };
    }

    private static final class DynastyIdAdapter extends TypeAdapter<DynastyId> {
        @Override
        public void write(JsonWriter out, DynastyId v) throws IOException {
            out.value(v.toString());
        }

        @Override
        public DynastyId read(JsonReader in) throws IOException {
            return DynastyId.parse(in.nextString());
        }
    }

    private static final class OptionalLongAdapter extends TypeAdapter<OptionalLong> {
        @Override
        public void write(JsonWriter out, OptionalLong v) throws IOException {
            out.beginArray();
            if (v.isPresent()) {
                out.value(v.getAsLong());
            }
            out.endArray();
        }

        @Override
        public OptionalLong read(JsonReader in) throws IOException {
            in.beginArray();
            OptionalLong v = in.hasNext() ? OptionalLong.of(in.nextLong()) : OptionalLong.empty();
            in.endArray();
            return v;
        }
    }

    private static final class OptionalFactory implements TypeAdapterFactory {
        @Override
        @SuppressWarnings("unchecked")
        public <T> TypeAdapter<T> create(Gson gson, TypeToken<T> type) {
            if (type.getRawType() != Optional.class) {
                return null;
            }
            Type inner = ((ParameterizedType) type.getType()).getActualTypeArguments()[0];
            return (TypeAdapter<T>) optional(gson.getAdapter(TypeToken.get(inner)));
        }

        private static <E> TypeAdapter<Optional<E>> optional(TypeAdapter<E> inner) {
            return new TypeAdapter<>() {
                @Override
                public void write(JsonWriter out, Optional<E> v) throws IOException {
                    out.beginArray();
                    if (v.isPresent()) {
                        inner.write(out, v.get());
                    }
                    out.endArray();
                }

                @Override
                public Optional<E> read(JsonReader in) throws IOException {
                    in.beginArray();
                    Optional<E> v = in.hasNext() ? Optional.of(inner.read(in)) : Optional.empty();
                    in.endArray();
                    return v;
                }
            };
        }
    }

    /** Marks only the houses somebody plays: worlds without one read as they did before there were any. */
    private static final class ClanFactory implements TypeAdapterFactory {
        @Override
        @SuppressWarnings("unchecked")
        public <T> TypeAdapter<T> create(Gson gson, TypeToken<T> type) {
            if (type.getRawType() != Clan.class) {
                return null;
            }
            TypeAdapter<Clan> plain = gson.getDelegateAdapter(this, TypeToken.get(Clan.class));
            TypeAdapter<JsonObject> tree = gson.getAdapter(JsonObject.class);
            return (TypeAdapter<T>) new TypeAdapter<Clan>() {
                @Override
                public void write(JsonWriter out, Clan v) throws IOException {
                    JsonObject o = plain.toJsonTree(v).getAsJsonObject();
                    if (!v.player()) {
                        o.remove("player");
                    }
                    tree.write(out, o);
                }

                @Override
                public Clan read(JsonReader in) throws IOException {
                    return plain.read(in);
                }
            };
        }
    }

    /** Writes {@code {"dynasty:grain": 1234}} with zeroes left out, so adding goods never breaks old saves. */
    private static final class GoodVectorAdapter extends TypeAdapter<GoodVector> {
        private final GameContent content;

        GoodVectorAdapter(GameContent content) {
            this.content = content;
        }

        @Override
        public void write(JsonWriter out, GoodVector v) throws IOException {
            out.beginObject();
            for (Good g : content.goods()) {
                if (v.get(g) != 0) {
                    out.name(g.id().toString()).value(v.get(g));
                }
            }
            out.endObject();
        }

        @Override
        public GoodVector read(JsonReader in) throws IOException {
            long[] values = new long[content.goods().size()];
            in.beginObject();
            while (in.hasNext()) {
                String name = in.nextName();
                Good g = content.good(DynastyId.parse(name))
                        .orElseThrow(() -> new JsonParseException("Unknown good in save: " + name));
                values[g.index()] = in.nextLong();
            }
            in.endObject();
            return GoodVector.of(values);
        }
    }
}
