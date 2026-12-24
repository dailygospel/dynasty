package dev.dynasty.mod.war;

import dev.dynasty.combat.Blow;
import dev.dynasty.combat.Weapon;
import dev.dynasty.combat.battle.Field;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.mount.Warhorse;
import dev.dynasty.strategy.war.Toll;
import dev.dynasty.terrain.Curtain;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** All battles that are being fought in the world. */
public final class Battles {
    /** Keeps a battlefield awake from edge to edge, however far its players see. */
    static final TicketType TICKET = Registry.register(BuiltInRegistries.TICKET_TYPE, DynastyMod.id("battle"),
            new TicketType(80, TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION));
    /** Share of a blow that a player feels in the press of a battle, where a dozen people strike at them. */
    private static final double PRESS = 0.55;

    private static final List<FieldBattle> ALL = new ArrayList<>();
    private static BiConsumer<FieldBattle, Toll> listener = (b, t) -> { };

    private Battles() {
    }

    /** Hooks into the server. */
    public static void register() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.tickRateManager().runsNormally()) {
                ALL.removeIf(b -> !b.tick());
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> ALL.clear());
    }

    /** @param told is told how battles end that are on the campaign map */
    static void listen(BiConsumer<FieldBattle, Toll> told) {
        listener = told;
    }

    static void ended(FieldBattle b, Toll toll) {
        listener.accept(b, toll);
    }

    /**
     * Draws two hosts up across from each other.
     *
     * @param level level
     * @param id number on the campaign map; -1 if it is on no map
     * @param at middle of the field
     * @param dx way from the first side to the second
     * @param dz way from the first side to the second
     * @param one the first side
     * @param two the second side
     * @return the battle, which begins when somebody {@linkplain FieldBattle#sound sounds the horn}
     */
    public static FieldBattle begin(ServerLevel level, int id, BlockPos at, double dx, double dz, Muster one, Muster two) {
        FieldBattle b = new FieldBattle(level, id, at, dx, dz, one, two);
        ALL.add(b);
        return b;
    }

    /**
     * Draws a host up before somebody's walls.
     *
     * @param level level
     * @param id number on the campaign map; -1 if it is on no map
     * @param walls the walls
     * @param breached whether there is a hole in them
     * @param shut whether their gate holds
     * @param one those who storm them
     * @param two those who hold them
     * @return the battle
     */
    static FieldBattle storm(ServerLevel level, int id, Masonry walls, boolean breached, boolean shut, Muster one, Muster two) {
        Curtain c = walls.curtain();
        FieldBattle b = new FieldBattle(level, id, BlockPos.containing(c.x(), c.base(), c.z()), c.inX(), c.inZ(), one, two, walls, breached, shut);
        ALL.add(b);
        return b;
    }

    /** @return the battles being fought */
    public static List<FieldBattle> all() {
        return List.copyOf(ALL);
    }

    /** @param b a battle that is given up; everybody in it goes */
    public static void drop(FieldBattle b) {
        if (ALL.remove(b)) {
            b.disband();
        }
    }

    /**
     * @param p a player
     * @return the battle they take part in; null if none
     */
    public static FieldBattle of(ServerPlayer p) {
        for (FieldBattle b : ALL) {
            if (b.side(p) >= 0) {
                return b;
            }
        }
        return null;
    }

    /**
     * What a blow comes to in a battle.
     *
     * @param by who strikes
     * @param at whom
     * @param blow the blow, as it would land in a duel
     * @param with what it is struck with; null for an arrow
     * @return the blow as it lands
     */
    public static Blow tempered(LivingEntity by, LivingEntity at, Blow blow, Weapon with) {
        if (!(by instanceof HumanoidNpc npc) || npc.service() == null) {
            return blow;
        }
        if (at instanceof Player) {
            return new Blow(blow.damage().scaled(PRESS), blow.poiseDamage(), blow.guardDamage(), blow.heavy(), blow.missile(), blow.angle());
        }
        return at instanceof HumanoidNpc || at instanceof Warhorse ? Field.tempered(blow, with) : blow;
    }
}
