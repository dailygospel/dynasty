package dev.dynasty.mod.stage;

import dev.dynasty.combat.Role;
import dev.dynasty.mod.combat.DynastySounds;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.Purpose;
import dev.dynasty.mod.magic.Magic;
import dev.dynasty.mod.magic.SpellFx;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import dev.dynasty.terrain.people.Stop.Rest;
import java.util.EnumSet;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

/**
 * Somebody in a story who talks as long as they are let and fights if it comes to that. They do not die of it: whoever beats them
 * decides what becomes of them, and that they were beaten is remembered as a flag.
 */
public final class Duellist implements Purpose {
    private final String talk;
    private final String title;
    private final String flag;
    private final Predicate<Hero> may;
    private boolean war;

    /**
     * @param talk what they have to say
     * @param title what people call them; null if their role says it
     * @param flag what is remembered once they are beaten
     * @param may whom they will fight
     */
    public Duellist(String talk, String title, String flag, Predicate<Hero> may) {
        this.talk = talk;
        this.title = title;
        this.flag = flag;
        this.may = may;
    }

    @Override
    public String talk(HumanoidNpc who, ServerPlayer player) {
        return war ? "" : talk;
    }

    @Override
    public String title() {
        return title;
    }

    @Override
    public Role.Side side(HumanoidNpc who) {
        return war ? Role.Side.OUTLAW : Role.Side.CROWN;
    }

    @Override
    public boolean truce(HumanoidNpc who, LivingEntity other) {
        // A duel is between two. The company stands back, and so does the town guard.
        return !war || other instanceof HumanoidNpc;
    }

    @Override
    public boolean hostile(HumanoidNpc who, LivingEntity other) {
        return war && other instanceof Player;
    }

    @Override
    public void provoked(HumanoidNpc who, LivingEntity by) {
        Hero h = by instanceof ServerPlayer p ? Heroes.of(p) : null;
        // Whatever they have to settle is settled once.
        if (war || h == null || !h.isMade() || !may.test(h) || h.saga().flags().contains(flag)) {
            return;
        }
        war = true;
        who.setOpen(false);
        who.setPermanentlyInvulnerable(false);
        who.setHealth(who.getMaxHealth());
        who.pose("", Rest.STAND);
        who.setTarget(by);
        ServerLevel level = (ServerLevel) who.level();
        if (!who.role().spells().isEmpty()) {
            Magic.show(level, new SpellFx(SpellFx.Kind.WRAP, "star", who.getId(), who.position(), 1));
            Magic.sound(level, who.position(), DynastySounds.WARD, 1);
        } else {
            Magic.sound(level, who.position(), DynastySounds.HORN_SHORT, 0.8F);
        }
    }

    @Override
    public void tick(HumanoidNpc who) {
        // Whoever runs away or falls has not settled anything; they wait to be spoken to again.
        if (war && who.tickCount % 40 == 0 && who.level().players().stream().noneMatch(p -> p.isAlive() && !p.isSpectator() && p.distanceTo(who) < 48)) {
            calm(who);
            who.setHealth(who.getMaxHealth());
            who.pose("", Rest.STAND);
        }
    }

    private void calm(HumanoidNpc who) {
        war = false;
        who.setPermanentlyInvulnerable(true);
        who.setTarget(null);
        who.setOpen(true);
    }

    @Override
    public boolean spared(HumanoidNpc who, LivingEntity by) {
        Hero h = Heroes.victor(who, by);
        if (h == null) {
            who.setHealth(who.getMaxHealth() * 0.3F);
            return true;
        }
        who.setHealth(1);
        calm(who);
        kneel(who, this);
        h.saga().flags().add(flag);
        return true;
    }

    /**
     * They have had enough, and stay where they are.
     *
     * @param who who
     * @param why what they are there for from now on
     */
    static void kneel(HumanoidNpc who, Purpose why) {
        who.pose("yield", Rest.STAND);
        who.give(why, new Goal() {
            {
                setFlags(EnumSet.of(Flag.MOVE));
            }

            @Override
            public boolean canUse() {
                return true;
            }
        });
    }
}
