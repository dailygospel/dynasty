package dev.dynasty.mod.saga;

import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.net.Line;
import dev.dynasty.rpg.story.Dialogue;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Begins conversations, with people and with things that have something to say. */
public final class Talks {
    private Talks() {
    }

    /**
     * @param player who speaks up
     * @param who to whom
     */
    public static void begin(ServerPlayer player, HumanoidNpc who) {
        Hero hero = Heroes.of(player);
        if (hero == null || !hero.isMade() || hero.talk() != null || who.partner() != null) {
            return;
        }
        Dialogue d = Talk.find(who.purpose().talk(who, player));
        if (d == null) {
            return;
        }
        String name = who.getCustomName() == null ? "" : who.getCustomName().getString();
        Talk t = new Talk(hero, d, who, who.position(), Line.plain(name), Line.of("dynasty.role." + who.role().id()), () -> Deeds.leave(hero, who));
        hero.talk(t);
        t.open();
    }

    /**
     * @param player who looks
     * @param dialogue what there is to read or decide
     * @param at where it is
     * @param gone makes it disappear
     */
    public static void look(ServerPlayer player, String dialogue, Vec3 at, Runnable gone) {
        Hero hero = Heroes.of(player);
        if (hero == null || !hero.isMade() || hero.talk() != null) {
            return;
        }
        Talk t = new Talk(hero, Talk.find(dialogue), null, at, Line.of("dynasty.thing." + dialogue), Line.of("dynasty.thing." + dialogue + ".title"), gone);
        hero.talk(t);
        t.open();
    }
}
