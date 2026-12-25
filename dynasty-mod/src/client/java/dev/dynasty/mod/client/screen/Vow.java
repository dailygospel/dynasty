package dev.dynasty.mod.client.screen;

import net.minecraft.client.Minecraft;

/** The moment an oath is sworn: the player kneels, and nobody says a word until the hall has answered. */
public final class Vow {
    /** Ticks after the first stroke of the bell at which the blade touches a shoulder; the sound has it there. */
    public static final int BLADE = 22;
    /** Ticks after which the hall answers; the sound has that, too. */
    public static final int ANSWER = 52;
    /** Ticks after which somebody speaks again. */
    public static final int SILENCE = 116;
    /** Ticks after which the last light is gone. */
    public static final int LENGTH = 160;
    /** How far the eyes sink, in blocks: low enough to look up to a lord, high enough to see over a table. */
    private static final double DEPTH = 0.42;

    /** What is sworn. */
    public enum Kind {
        /** An oath to a crown, on one's knee. */
        OATH,
        /** One puts on a crown oneself. */
        CROWN,
        /** Two people promise each other everything. */
        WEDDING
    }

    private static Kind kind = Kind.OATH;
    private static int age = -1;
    private static float knee;
    private static float before;

    private Vow() {
    }

    /** @param what what is sworn just now */
    public static void begin(Kind what) {
        kind = what;
        age = 0;
    }

    /** @return what was sworn last */
    public static Kind kind() {
        return kind;
    }

    /** Ends it at once. */
    public static void clear() {
        age = -1;
        knee = 0;
        before = 0;
    }

    /** Somebody would rather go on. */
    static void hurry() {
        age = Math.max(age, SILENCE);
    }

    /** Goes on; called every tick. */
    public static void tick(Minecraft client) {
        if (age >= 0 && !client.isPaused()) {
            age = age >= LENGTH ? -1 : age + 1;
        }
        before = knee;
        boolean down = kind == Kind.OATH && isSilent() && client.gui.screen() instanceof TalkScreen;
        knee = Math.clamp(knee + (down ? 0.055F : -0.05F), 0, 1);
    }

    /** @return whether everybody holds their breath */
    static boolean isSilent() {
        return age >= 0 && age < SILENCE;
    }

    /**
     * @param partial share of a tick
     * @return ticks since the oath; negative if there is none
     */
    public static float age(float partial) {
        return age < 0 ? -1 : age + partial;
    }

    /**
     * @param partial share of a tick
     * @return how far down on the knee the player is, 0 to 1
     */
    static float knee(float partial) {
        float k = before + (knee - before) * partial;
        return k * k * (3 - 2 * k);
    }

    /**
     * @param partial share of a tick
     * @return how far the eyes have sunk, in blocks
     */
    public static double sunk(float partial) {
        return DEPTH * knee(partial);
    }
}
