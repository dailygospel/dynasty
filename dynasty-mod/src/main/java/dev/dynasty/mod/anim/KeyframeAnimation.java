package dev.dynasty.mod.anim;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.Reader;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * A keyframe animation in the Bedrock/Blockbench animation JSON format, the same files GeckoLib reads.
 *
 * <p>Pure Java (Gson only) so it is unit-testable and usable server-side for hitbox timing. Supported: constant
 * vectors, keyframe maps with array or {@code {"pre"/"post"/"vector"}} values, linear interpolation, timeline
 * markers. Not supported in M0: Molang expressions, catmull-rom/bezier easing (sampled linearly).
 *
 * @param name animation key in the file
 * @param length length in seconds
 * @param loop whether the animation loops
 * @param bones per-bone channels
 * @param timeline marker name by time in seconds
 */
public record KeyframeAnimation(String name, double length, boolean loop, Map<String, BoneChannels> bones,
                                Map<Double, String> timeline) {
    /** Defensive copies. */
    public KeyframeAnimation {
        bones = Map.copyOf(bones);
        timeline = Map.copyOf(timeline);
    }

    /**
     * Parses every animation in a file.
     *
     * @param reader JSON source
     * @return animations by name
     * @throws IllegalArgumentException on malformed or unsupported content
     */
    public static Map<String, KeyframeAnimation> parseFile(Reader reader) {
        JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
        Map<String, KeyframeAnimation> out = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("animations").entrySet()) {
            out.put(e.getKey(), parse(e.getKey(), e.getValue().getAsJsonObject()));
        }
        return out;
    }

    static KeyframeAnimation parse(String name, JsonObject o) {
        double length = o.has("animation_length") ? o.get("animation_length").getAsDouble() : 0.0;
        boolean loop = o.has("loop") && o.get("loop").isJsonPrimitive() && o.get("loop").getAsJsonPrimitive().isBoolean()
                && o.get("loop").getAsBoolean();
        Map<String, BoneChannels> bones = new HashMap<>();
        if (o.has("bones")) {
            for (Map.Entry<String, JsonElement> b : o.getAsJsonObject("bones").entrySet()) {
                JsonObject bo = b.getValue().getAsJsonObject();
                bones.put(b.getKey(), new BoneChannels(
                        Track.parse(bo.get("rotation"), name + "/" + b.getKey() + "/rotation"),
                        Track.parse(bo.get("position"), name + "/" + b.getKey() + "/position")));
                for (BoneChannels c : bones.values()) {
                    length = Math.max(length, Math.max(c.rotation().lastTime(), c.position().lastTime()));
                }
            }
        }
        Map<Double, String> timeline = new HashMap<>();
        if (o.has("timeline")) {
            for (Map.Entry<String, JsonElement> t : o.getAsJsonObject("timeline").entrySet()) {
                timeline.put(Double.parseDouble(t.getKey()), t.getValue().getAsString());
            }
        }
        return new KeyframeAnimation(name, length, loop, bones, timeline);
    }

    /** @return bone names animated by this animation */
    public Set<String> boneNames() {
        return bones.keySet();
    }

    /**
     * @param marker timeline marker name
     * @return the time of the first marker with that name
     */
    public Optional<Double> markerTime(String marker) {
        return timeline.entrySet().stream().filter(e -> e.getValue().equals(marker)).map(Map.Entry::getKey).sorted().findFirst();
    }

    /**
     * Maps wall time since start to animation time: wraps if looping, clamps otherwise.
     *
     * @param elapsedSeconds time since start
     * @return animation time
     */
    public double localTime(double elapsedSeconds) {
        if (length <= 0) {
            return 0;
        }
        return loop ? elapsedSeconds % length : Math.min(elapsedSeconds, length);
    }

    /**
     * @param elapsedSeconds time since start
     * @return whether a non-looping animation has finished
     */
    public boolean isFinished(double elapsedSeconds) {
        return !loop && elapsedSeconds >= length;
    }

    /**
     * Rotation and position channels of one bone.
     *
     * @param rotation degrees, Bedrock axes
     * @param position pixels, Bedrock axes
     */
    public record BoneChannels(Track rotation, Track position) {
    }

    /**
     * A vector track: keyframe times (seconds, ascending) and values.
     *
     * @param times keyframe times
     * @param values keyframe values, {@code [n][3]}
     */
    public record Track(double[] times, float[][] values) {
        /** An empty track sampling to zero. */
        public static final Track EMPTY = new Track(new double[0], new float[0][]);

        static Track parse(JsonElement e, String where) {
            if (e == null) {
                return EMPTY;
            }
            if (e.isJsonArray() || e.isJsonPrimitive()) {
                return new Track(new double[] {0}, new float[][] {vec(e, where)});
            }
            Map<Double, float[]> frames = new java.util.TreeMap<>();
            JsonObject o = e.getAsJsonObject();
            if (o.has("vector")) {
                return new Track(new double[] {0}, new float[][] {vec(o.get("vector"), where)});
            }
            for (Map.Entry<String, JsonElement> kf : o.entrySet()) {
                JsonElement v = kf.getValue();
                if (v.isJsonObject()) {
                    JsonObject vo = v.getAsJsonObject();
                    v = vo.has("post") ? vo.get("post") : vo.has("vector") ? vo.get("vector") : vo.get("pre");
                }
                frames.put(Double.parseDouble(kf.getKey()), vec(v, where + "@" + kf.getKey()));
            }
            double[] times = frames.keySet().stream().mapToDouble(Double::doubleValue).toArray();
            return new Track(times, frames.values().toArray(new float[0][]));
        }

        private static float[] vec(JsonElement e, String where) {
            if (e == null) {
                throw new IllegalArgumentException("Missing vector at " + where);
            }
            if (e.isJsonPrimitive()) {
                float f = number(e, where);
                return new float[] {f, f, f};
            }
            JsonArray a = e.getAsJsonArray();
            if (a.size() != 3) {
                throw new IllegalArgumentException("Expected 3 components at " + where);
            }
            return new float[] {number(a.get(0), where), number(a.get(1), where), number(a.get(2), where)};
        }

        private static float number(JsonElement e, String where) {
            if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isNumber()) {
                throw new IllegalArgumentException("Molang expressions are not supported yet (at " + where + "): " + e);
            }
            return e.getAsFloat();
        }

        double lastTime() {
            return times.length == 0 ? 0 : times[times.length - 1];
        }

        /**
         * Samples with linear interpolation, holding the first/last value outside the keyed range.
         *
         * @param t time in seconds
         * @param out destination, length 3
         * @return {@code out}
         */
        public float[] sample(double t, float[] out) {
            if (times.length == 0) {
                out[0] = out[1] = out[2] = 0;
                return out;
            }
            if (t <= times[0]) {
                System.arraycopy(values[0], 0, out, 0, 3);
                return out;
            }
            int last = times.length - 1;
            if (t >= times[last]) {
                System.arraycopy(values[last], 0, out, 0, 3);
                return out;
            }
            int i = 0;
            while (times[i + 1] < t) {
                i++;
            }
            float f = (float) ((t - times[i]) / (times[i + 1] - times[i]));
            for (int k = 0; k < 3; k++) {
                out[k] = values[i][k] + (values[i + 1][k] - values[i][k]) * f;
            }
            return out;
        }
    }
}
