package dev.dynasty.mod.stage;

import dev.dynasty.combat.Outcome;
import dev.dynasty.mod.campaign.CampaignManager;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.entity.Purpose;
import dev.dynasty.mod.net.Line;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.mod.saga.Heroes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/**
 * Hob, who teaches whoever asks him how to stay alive. He fights with one player at a time and only after both have agreed
 * to it, holds back, and stops before anybody is hurt in earnest.
 */
public final class Sparring implements Purpose {
    /** Share of a real blow that his have. */
    private static final double HELD_BACK = 0.4;
    /** Share of a player's health at which he lowers his blade, and what they have after a moment's rest. */
    private static final float ENOUGH = 0.4F;
    private static final double YARD = 15;
    /** Stage of the first story in which he counts what he is shown. */
    private static final double DRILL = 2;

    private ServerPlayer pupil;
    /** Whether the bout was part of the lesson when he last looked. */
    private boolean taught;

    @Override
    public String talk(HumanoidNpc who, ServerPlayer player) {
        return "hob";
    }

    @Override
    public boolean truce(HumanoidNpc who, LivingEntity other) {
        return other != pupil;
    }

    @Override
    public double restraint() {
        return HELD_BACK;
    }

    @Override
    public void provoked(HumanoidNpc who, LivingEntity by) {
        if (pupil == null && by instanceof ServerPlayer p && p.distanceTo(who) < YARD) {
            pupil = p;
            who.setPermanentlyInvulnerable(false);
            who.setOpen(false);
            who.setTarget(p);
        }
    }

    @Override
    public boolean spared(HumanoidNpc who, LivingEntity by) {
        who.setHealth(who.getMaxHealth());
        if (pupil != null && !drilling(pupil)) {
            Heroes.of(pupil).notice("done", Line.of("dynasty.notice.spar.won"), Line.of("dynasty.notice.spar.won.text"));
            stop(who);
        }
        return true;
    }

    @Override
    public void tick(HumanoidNpc who) {
        if (pupil == null) {
            return;
        }
        Hero h = Heroes.of(pupil);
        if (h == null || pupil.isRemoved() || !pupil.isAlive() || pupil.distanceTo(who) > YARD * 1.6) {
            stop(who);
        } else if (h.value("quest:arrival") > DRILL && taught) {
            h.notice("done", Line.of("dynasty.notice.spar.taught"), Line.of("dynasty.notice.spar.taught.text"));
            stop(who);
        } else if (pupil.getHealth() < pupil.getMaxHealth() * ENOUGH) {
            h.notice("hint", Line.of("dynasty.notice.spar.enough"), Line.of("dynasty.notice.spar.enough.text"));
            pupil.setHealth(pupil.getMaxHealth());
            stop(who);
        } else {
            taught = drilling(pupil);
        }
    }

    private void stop(HumanoidNpc who) {
        pupil = null;
        taught = false;
        who.setTarget(null);
        who.setLastHurtByMob(null);
        who.setHealth(who.getMaxHealth());
        who.setPermanentlyInvulnerable(true);
        who.setOpen(true);
    }

    private static boolean drilling(ServerPlayer p) {
        return Heroes.of(p) instanceof Hero h && h.value("quest:arrival") == DRILL;
    }

    /**
     * A blow was struck; if it was part of a lesson, it counts.
     *
     * @param attacker by whom; may be null
     * @param victim at whom
     * @param o what came of it
     */
    public static void struck(LivingEntity attacker, LivingEntity victim, Outcome o) {
        if (attacker instanceof ServerPlayer p && isPupil(victim, p) && o.result() != Outcome.Result.BLOCKED && o.result() != Outcome.Result.PERFECT_BLOCK) {
            Heroes.of(p).hear("spar:hit");
        } else if (victim instanceof ServerPlayer p && isPupil(attacker, p) && (o.result() == Outcome.Result.BLOCKED || o.result() == Outcome.Result.PERFECT_BLOCK)) {
            Heroes.of(p).hear("spar:block");
        }
    }

    /**
     * Somebody dashed; if it was during a lesson, it counts.
     *
     * @param p who
     */
    public static void dodged(ServerPlayer p) {
        if (CampaignManager.campaign() != null && Cast.here("hob") instanceof HumanoidNpc hob && isPupil(hob, p) && hob.distanceTo(p) < 6) {
            Heroes.of(p).hear("spar:dodge");
        }
    }

    private static boolean isPupil(LivingEntity teacher, ServerPlayer p) {
        return teacher instanceof HumanoidNpc npc && npc.purpose() instanceof Sparring s && s.pupil == p;
    }
}
