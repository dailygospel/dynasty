package dev.dynasty.mod.saga;

import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.work.Hired;
import dev.dynasty.rpg.story.Dialogue;
import dev.dynasty.rpg.work.Contract;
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
        String usual = who.purpose().talk(who, player);
        Hero hero = Heroes.of(player);
        if (hero == null || !hero.isMade() || usual.isEmpty()) {
            return;
        }
        if (who.purpose() instanceof Hired h) {
            // Whoever is here because of somebody else's work has nothing to say.
            hero.saga().contracts().stream().filter(w -> w.id().equals(h.work().id())).findFirst().ifPresent(w -> begin(player, who, usual, w));
            return;
        }
        Contract about = Counters.meant(hero, who).orElse(null);
        begin(player, who, about == null ? usual : about.kind() == Contract.Kind.LETTER ? "letter" : "watch", about);
    }

    /**
     * @param player who changes the subject
     * @param who to whom they go on talking
     */
    static void aside(ServerPlayer player, HumanoidNpc who) {
        begin(player, who, who.purpose().talk(who, player));
    }

    /**
     * @param player who is spoken to
     * @param who by whom
     * @param dialogue what about
     */
    static void begin(ServerPlayer player, HumanoidNpc who, String dialogue) {
        begin(player, who, dialogue, null);
    }

    private static void begin(ServerPlayer player, HumanoidNpc who, String dialogue, Contract about) {
        Hero hero = Heroes.of(player);
        if (hero == null || !hero.isMade() || hero.talk() != null || who.partner() != null) {
            return;
        }
        Dialogue d = Talk.find(dialogue);
        if (d == null) {
            return;
        }
        String name = who.getCustomName() == null ? "" : who.getCustomName().getString();
        String title = who.purpose().title() == null ? "dynasty.role." + who.role().id() : who.purpose().title();
        Talk t = new Talk(hero, d, who, who.position(), Line.plain(name), Line.of(title), () -> Deeds.leave(hero, who), about);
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
        look(player, dialogue, at, Line.of("dynasty.thing." + dialogue), gone, null);
    }

    /**
     * @param player who has found something
     * @param about the work it belongs to
     * @param name what it is
     * @param at where it is
     * @param gone makes it disappear
     */
    public static void find(ServerPlayer player, Contract about, Line name, Vec3 at, Runnable gone) {
        look(player, "found", at, name, gone, about);
    }

    private static void look(ServerPlayer player, String dialogue, Vec3 at, Line name, Runnable gone, Contract about) {
        Hero hero = Heroes.of(player);
        if (hero == null || !hero.isMade() || hero.talk() != null) {
            return;
        }
        Talk t = new Talk(hero, Talk.find(dialogue), null, at, name, Line.of("dynasty.thing." + dialogue + ".title"), gone, about);
        hero.talk(t);
        t.open();
    }
}
