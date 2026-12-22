package dev.dynasty.mod.combat;

import dev.dynasty.mod.DynastyMod;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;

/** Sounds of a fight. Made by {@code tools/gen_sounds.py}. */
public final class DynastySounds {
    /** A light blade through the air. */
    public static final SoundEvent SWING = sound("combat.swing");
    /** A heavy one. */
    public static final SoundEvent SWING_HEAVY = sound("combat.swing_heavy");
    /** A blade in flesh and cloth. */
    public static final SoundEvent HIT = sound("combat.hit");
    /** The same, but worse. */
    public static final SoundEvent HIT_HEAVY = sound("combat.hit_heavy");
    /** A blow on a wooden shield. */
    public static final SoundEvent BLOCK_WOOD = sound("combat.block_wood");
    /** Steel on steel. */
    public static final SoundEvent BLOCK_STEEL = sound("combat.block_steel");
    /** A blow turned at the last moment. */
    public static final SoundEvent PERFECT = sound("combat.perfect");
    /** A guard beaten down. */
    public static final SoundEvent GUARD_BREAK = sound("combat.guard_break");
    /** Steel on stone or timber. */
    public static final SoundEvent WALL = sound("combat.wall");
    /** A heavy attack is ready. */
    public static final SoundEvent WARNING = sound("combat.warning");
    /** A dash. */
    public static final SoundEvent DODGE = sound("combat.dodge");
    /** Out of breath. */
    public static final SoundEvent EXHAUSTED = sound("combat.exhausted");
    /** A bow being drawn. */
    public static final SoundEvent BOW_DRAW = sound("combat.bow_draw");
    /** A bow string let go. */
    public static final SoundEvent BOW_LOOSE = sound("combat.bow_loose");
    /** An arrow in wood or earth. */
    public static final SoundEvent ARROW_HIT = sound("combat.arrow_hit");

    private DynastySounds() {
    }

    /** Forces class init. */
    public static void register() {
    }

    private static SoundEvent sound(String name) {
        var id = DynastyMod.id(name);
        return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
    }
}
