package dev.dynasty.mod.client.mount;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.dynasty.mod.DynastyMod;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.ShortBuffer;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The skeleton of a horse and everything it can do, as written by {@code tools/anim/horse.py}. Body space is that of people:
 * pixels, Y up, the nose towards +Z.
 */
public final class Gaits {
    /** Everything a horse has been seen to do. */
    public enum Move {
        /** Stands. */ IDLE, /** Looks about. */ LOOK, /** Has its nose in the grass. */ GRAZE, /** Four beats. */ WALK, /** Two. */ TROT, /** Three and none. */ GALLOP,
        /** Over a wall. */ JUMP, /** Flinches to its left. */ HIT_L, /** To its right. */ HIT_R, /** Goes down. */ DEATH
    }

    /**
     * A horse that stands about.
     *
     * @param seconds since it began to
     * @return where every bone has gone from its place at rest
     */
    public static Matrix4f[] standing(double seconds) {
        Gaits g = all();
        return g.pose().blend(Move.IDLE, seconds * 20 / g.length(Move.IDLE), 1).bones();
    }

    /** A pose under way: every bone's turn against the one before it, and where the root is. */
    public final class Pose {
        final Quaternionf[] turns = new Quaternionf[parents.length];
        final Vector3f root = new Vector3f();
        private final Quaternionf passing = new Quaternionf();

        private Pose() {
            for (int i = 0; i < turns.length; i++) {
                turns[i] = new Quaternionf();
            }
        }

        /**
         * Goes some of the way to a moment of a clip.
         *
         * @param move what it does
         * @param at share of the clip, 0 to 1; one that goes round may be given any number
         * @param share how much of it, 1 for all
         * @return this
         */
        Pose blend(Move move, double at, float share) {
            Clip c = clips.get(move);
            double f = c.loop ? (at - Math.floor(at)) * c.frames : Math.clamp(at, 0, 1) * (c.frames - 1);
            int a = Math.min((int) f, c.frames - 1);
            int b = c.loop ? (a + 1) % c.frames : Math.min(a + 1, c.frames - 1);
            float k = (float) (f - a);
            int n = turns.length;
            for (int i = 0; i < n; i++) {
                Quaternionf q = c.turn(a * n + i, b * n + i, k, passing);
                if (share >= 1) {
                    turns[i].set(q);
                } else {
                    turns[i].nlerp(q, share);
                }
            }
            root.lerp(new Vector3f(c.shift(a, b, k, 0), c.shift(a, b, k, 1), c.shift(a, b, k, 2)), Math.min(1, share));
            return this;
        }

        /** @return where every bone has gone from its place at rest */
        Matrix4f[] bones() {
            Matrix4f[] at = new Matrix4f[parents.length];
            for (int i = 0; i < at.length; i++) {
                float[] p = pivots[i];
                Matrix4f m;
                if (parents[i] < 0) {
                    m = new Matrix4f().translation(root);
                } else {
                    float[] from = pivots[parents[i]];
                    m = new Matrix4f(at[parents[i]]).translate(p[0] - from[0], p[1] - from[1], p[2] - from[2]);
                }
                at[i] = m.rotate(turns[i]);
            }
            for (int i = 0; i < at.length; i++) {
                at[i].translate(-pivots[i][0], -pivots[i][1], -pivots[i][2]);
            }
            return at;
        }
    }

    private static final class Clip {
        private final boolean loop;
        private final int frames;
        private final double length;
        private final short[] turns;
        private final short[] shifts;

        Clip(JsonObject o) {
            loop = o.get("loop").getAsBoolean();
            frames = o.get("frames").getAsInt();
            length = o.get("length").getAsDouble();
            turns = shorts(o.get("turns").getAsString());
            shifts = shorts(o.get("shifts").getAsString());
        }

        private static short[] shorts(String s) {
            ShortBuffer b = ByteBuffer.wrap(Base64.getDecoder().decode(s)).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
            short[] out = new short[b.remaining()];
            b.get(out);
            return out;
        }

        /** The tools write a turn as w, x, y, z. */
        Quaternionf turn(int a, int b, float k, Quaternionf out) {
            float side = 0;
            for (int j = 0; j < 4; j++) {
                side += (float) turns[a * 4 + j] * turns[b * 4 + j];
            }
            float l = side < 0 ? -k : k;
            return out.set(mix(a * 4 + 1, b * 4 + 1, k, l), mix(a * 4 + 2, b * 4 + 2, k, l), mix(a * 4 + 3, b * 4 + 3, k, l), mix(a * 4, b * 4, k, l)).normalize();
        }

        private float mix(int a, int b, float k, float l) {
            return turns[a] * (1 - k) + turns[b] * l;
        }

        float shift(int a, int b, float k, int axis) {
            return (shifts[a * 3 + axis] * (1 - k) + shifts[b * 3 + axis] * k) / 256;
        }
    }

    private static Gaits all;

    private final int[] parents;
    private final float[][] pivots;
    private final Map<String, Integer> names = new HashMap<>();
    private final Map<Move, Clip> clips = new HashMap<>();

    private Gaits(JsonObject o) {
        JsonArray bones = o.getAsJsonArray("bones");
        parents = new int[bones.size()];
        pivots = new float[bones.size()][3];
        for (int i = 0; i < parents.length; i++) {
            JsonArray b = bones.get(i).getAsJsonArray();
            names.put(b.get(0).getAsString(), i);
            parents[i] = b.get(1).getAsInt();
            for (int k = 0; k < 3; k++) {
                pivots[i][k] = b.get(2 + k).getAsFloat();
            }
        }
        for (Move m : Move.values()) {
            clips.put(m, new Clip(o.getAsJsonObject("clips").getAsJsonObject(m.name().toLowerCase(java.util.Locale.ROOT))));
        }
    }

    /** @return what is known of horses, read when the first one comes into view */
    static Gaits all() {
        if (all == null) {
            try (Reader in = Minecraft.getInstance().getResourceManager().openAsReader(DynastyMod.id("horses/horse.animation.json"))) {
                all = new Gaits(JsonParser.parseReader(in).getAsJsonObject());
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        return all;
    }

    Pose pose() {
        return new Pose();
    }

    int bone(String name) {
        return names.get(name);
    }

    /** @return ticks it takes */
    double length(Move move) {
        return clips.get(move).length * 20;
    }
}
