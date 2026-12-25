package dev.dynasty.mod.client.sound;

import dev.dynasty.mod.combat.DynastySounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;

/** Small sounds of paper, wood, wax and coin that answer the player's hand. */
public final class Chimes {
    private Chimes() {
    }

    /** Three blows on the anvil, and the piece rings true. */
    private static void forged() {
        for (int i = 0; i < 3; i++) {
            Minecraft.getInstance().getSoundManager().playDelayed(SimpleSoundInstance.forUI(
                    BuiltInRegistries.SOUND_EVENT.wrapAsHolder(DynastySounds.HAMMER), 0.94F + i * 0.06F, 0.8F), 1 + i * 8);
        }
        Minecraft.getInstance().getSoundManager().playDelayed(SimpleSoundInstance.forUI(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(DynastySounds.UI_DONE), 1, 0.7F), 28);
    }

    private static void play(SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), pitch, volume));
    }

    /** Something was chosen. */
    public static void click() {
        play(DynastySounds.UI_CLICK, 0.96F + (float) Math.random() * 0.08F, 0.6F);
    }

    /** Another spell was pointed at. */
    public static void tick() {
        play(DynastySounds.UI_TICK, 0.95F + (float) Math.random() * 0.1F, 0.5F);
    }

    /** The wheel of spells opens. */
    public static void open() {
        play(DynastySounds.UI_WHEEL, 1, 0.5F);
    }

    /** It cannot be done. */
    public static void refuse() {
        play(DynastySounds.UI_REFUSE, 1, 0.6F);
    }

    /** A page turns. */
    public static void page() {
        play(DynastySounds.PAGE, 0.94F + (float) Math.random() * 0.12F, 0.7F);
    }

    /** The first step into the world. */
    public static void begin() {
        play(DynastySounds.UI_BEGIN, 1, 0.9F);
    }

    /**
     * Somebody is heard to speak, without words.
     *
     * @param who anybody; everyone has a pitch of their own
     */
    public static void murmur(Entity who) {
        play(DynastySounds.Voice.MURMUR.of(who), 0.92F + Math.floorMod(who.getId() * 37, 14) / 100F + (float) Math.random() * 0.04F, 0.4F);
    }

    /** @param icon emblem of a piece of news */
    public static void notice(String icon) {
        switch (icon) {
            case "quest" -> play(DynastySounds.UI_QUEST, 1, 0.8F);
            case "done", "triumph" -> play(DynastySounds.UI_DONE, 1, 0.8F);
            case "forged" -> forged();
            case "enchanted" -> play(DynastySounds.UI_SPELL, 1.1F, 0.6F);
            case "level", "perk" -> play(DynastySounds.UI_LEVEL, 1, 0.8F);
            case "place" -> play(DynastySounds.UI_PLACE, 1, 0.7F);
            case "spell" -> play(DynastySounds.UI_SPELL, 1, 0.8F);
            case "lost" -> play(DynastySounds.UI_LOST, 1, 0.7F);
            case "coin" -> play(DynastySounds.COIN, 0.95F + (float) Math.random() * 0.1F, 0.5F);
            case "won" -> play(DynastySounds.UI_WON, 1, 0.8F);
            case "unmoved" -> play(DynastySounds.UI_UNMOVED, 1, 0.8F);
            case "approve", "favour" -> play(DynastySounds.UI_WARM, 1, 0.6F);
            case "disapprove", "slight", "honour_lost" -> play(DynastySounds.UI_COLD, 1, 0.6F);
            case "meal_bread", "meal_roast", "meal_stew", "meal_pie", "meal_feast" -> play(DynastySounds.UI_WARM, 0.92F, 0.6F);
            case "throne", "law" -> play(DynastySounds.UI_PLACE, 1, 0.8F);
            case "rite" -> play(DynastySounds.UI_SPELL, 0.84F, 0.7F);
            case "wedding" -> play(DynastySounds.UI_DONE, 1, 0.8F);
            case "crown" -> play(DynastySounds.UI_PLACE, 1.12F, 0.7F);
            default -> play(DynastySounds.UI_NOTE, 1, 0.5F);
        }
    }
}
