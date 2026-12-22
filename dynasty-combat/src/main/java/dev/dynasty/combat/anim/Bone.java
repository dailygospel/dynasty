package dev.dynasty.combat.anim;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/** The standard humanoid skeleton (ASSET_GUIDELINES.md §4). A parent always comes before its children. */
public enum Bone {
    /** Feet on the ground. */
    ROOT(null, 0, 0),
    /** Pelvis; carries everything. */
    HIPS(ROOT, 0, 12),
    /** Belly. */
    TORSO(HIPS, 0, 12),
    /** Ribcage. */
    CHEST(TORSO, 0, 17),
    /** Neck. */
    NECK(CHEST, 0, 24),
    /** Head. */
    HEAD(NECK, 0, 24),
    /** Right upper arm. */
    ARM_R(CHEST, -6, 22),
    /** Right forearm. */
    FOREARM_R(ARM_R, -6, 17),
    /** Right fist, around the grip. */
    HAND_R(FOREARM_R, -6, 13),
    /** Left upper arm. */
    ARM_L(CHEST, 6, 22),
    /** Left forearm. */
    FOREARM_L(ARM_L, 6, 17),
    /** Left fist. */
    HAND_L(FOREARM_L, 6, 13),
    /** Right thigh. */
    LEG_R(HIPS, -2, 12),
    /** Right shin. */
    SHIN_R(LEG_R, -2, 6),
    /** Right foot. */
    FOOT_R(SHIN_R, -2, 1.5F),
    /** Left thigh. */
    LEG_L(HIPS, 2, 12),
    /** Left shin. */
    SHIN_L(LEG_L, 2, 6),
    /** Left foot. */
    FOOT_L(SHIN_L, 2, 1.5F);

    private static final Map<String, Bone> BY_KEY = new HashMap<>();

    static {
        for (Bone b : values()) {
            BY_KEY.put(b.key(), b);
        }
    }

    private final Bone parent;
    private final Vector3f pivot;

    Bone(Bone parent, float x, float y) {
        this.parent = parent;
        this.pivot = new Vector3f(x, y, 0);
    }

    /** @return the bone this one hangs from; null for the root */
    public Bone parent() {
        return parent;
    }

    /** @return where the bone turns, at rest, in body space */
    public Vector3fc pivot() {
        return pivot;
    }

    /** @return name in model and animation files */
    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** @return whether it belongs to a leg, which walking may take over from an attack */
    public boolean isLeg() {
        return ordinal() >= LEG_R.ordinal();
    }

    /**
     * @param key name in a file
     * @return the bone; null if there is none
     */
    public static Bone byKey(String key) {
        return BY_KEY.get(key);
    }
}
