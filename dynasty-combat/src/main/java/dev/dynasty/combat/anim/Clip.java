package dev.dynasty.combat.anim;

import java.util.EnumMap;
import java.util.Map;
import org.joml.Quaternionf;

/**
 * An animation made ready for sampling: turns are quaternions, so that a pose between two keys is the shortest way from one
 * to the other instead of whatever three separate angles happen to make.
 */
public final class Clip {
    private record Turns(double[] times, Quaternionf[] values) {
    }

    private final KeyframeAnimation source;
    private final Map<Bone, Turns> turns = new EnumMap<>(Bone.class);
    private final Map<Bone, KeyframeAnimation.Track> shifts = new EnumMap<>(Bone.class);

    /**
     * @param source animation as read from a file
     * @throws IllegalArgumentException if it moves a bone the skeleton does not have
     */
    public Clip(KeyframeAnimation source) {
        this.source = source;
        source.bones().forEach((name, channels) -> {
            Bone bone = Bone.byKey(name);
            if (bone == null) {
                throw new IllegalArgumentException(source.name() + " moves an unknown bone '" + name + "'");
            }
            KeyframeAnimation.Track t = channels.rotation();
            if (t.times().length > 0) {
                Quaternionf[] q = new Quaternionf[t.times().length];
                for (int i = 0; i < q.length; i++) {
                    q[i] = fromFile(t.values()[i]);
                }
                turns.put(bone, new Turns(t.times(), q));
            }
            if (channels.position().times().length > 0) {
                shifts.put(bone, channels.position());
            }
        });
    }

    /** Files use Bedrock's axes, which are body space turned half around X. */
    private static Quaternionf fromFile(float[] degrees) {
        return new Quaternionf().rotationZYX((float) -Math.toRadians(degrees[2]), (float) -Math.toRadians(degrees[1]),
                (float) Math.toRadians(degrees[0]));
    }

    /** @return name in the file */
    public String name() {
        return source.name();
    }

    /** @return length in seconds */
    public double length() {
        return source.length();
    }

    /**
     * @param name marker on the timeline
     * @return its time in seconds
     * @throws IllegalArgumentException if the animation has no such marker
     */
    public double marker(String name) {
        return source.markerTime(name).orElseThrow(() -> new IllegalArgumentException(name() + " has no '" + name + "' marker"));
    }

    /**
     * @param name marker on the timeline
     * @return whether the animation has it
     */
    public boolean hasMarker(String name) {
        return source.markerTime(name).isPresent();
    }

    /**
     * Poses the skeleton. Bones the animation leaves alone return to rest.
     *
     * @param seconds time since the start; wraps if the animation loops, else holds the last pose
     * @param out receives the pose
     * @return {@code out}
     */
    public Pose sample(double seconds, Pose out) {
        double t = source.localTime(Math.max(0, seconds));
        out.reset();
        for (Map.Entry<Bone, Turns> e : turns.entrySet()) {
            double[] times = e.getValue().times;
            Quaternionf[] values = e.getValue().values;
            Quaternionf q = out.turn(e.getKey());
            int i = index(times, t);
            if (i < 0) {
                q.set(values[0]);
            } else if (i == times.length - 1) {
                q.set(values[i]);
            } else {
                values[i].slerp(values[i + 1], (float) ((t - times[i]) / (times[i + 1] - times[i])), q);
            }
        }
        float[] v = new float[3];
        for (Map.Entry<Bone, KeyframeAnimation.Track> e : shifts.entrySet()) {
            e.getValue().sample(t, v);
            out.shift(e.getKey()).set(v[0], v[1], -v[2]);
        }
        return out;
    }

    private static int index(double[] times, double t) {
        int i = -1;
        while (i + 1 < times.length && times[i + 1] <= t) {
            i++;
        }
        return i;
    }
}
