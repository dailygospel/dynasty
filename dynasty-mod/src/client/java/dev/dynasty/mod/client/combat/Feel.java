package dev.dynasty.mod.client.combat;

import dev.dynasty.mod.client.fx.Clash;
import dev.dynasty.mod.client.prefs.Pref;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.net.CombatFx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Makes a blow felt: a held breath, a body that gives way, a kick of the view along the way the blade went. */
public final class Feel {
    private static final Spring PITCH = new Spring(0.42F, 0.42F);
    private static final Spring YAW = new Spring(0.42F, 0.42F);
    private static final Spring ROLL = new Spring(0.34F, 0.36F);

    private static float rumble;

    private Feel() {
    }

    static void tick() {
        if (rumble > 0.04F) {
            RandomSource r = RandomSource.create();
            kick((r.nextFloat() - 0.5F) * rumble, (r.nextFloat() - 0.3F) * rumble);
        }
        rumble = 0;
        PITCH.tick();
        YAW.tick();
        ROLL.tick();
    }

    /**
     * @param partial share of the tick that has passed
     * @return degrees the view is knocked down (negative: up)
     */
    public static float pitch(float partial) {
        return PITCH.at(partial) * scale();
    }

    /**
     * @param partial share of the tick that has passed
     * @return degrees the view is knocked to the right
     */
    public static float yaw(float partial) {
        return YAW.at(partial) * scale();
    }

    /**
     * @param partial share of the tick that has passed
     * @return degrees the view is tilted
     */
    public static float roll(float partial) {
        return ROLL.at(partial) * scale();
    }

    /** Goes by the settings for being shaken, Minecraft's and ours, for those whom it makes ill. */
    private static float scale() {
        return Minecraft.getInstance().options.damageTiltStrength().get().floatValue() * Pref.SHAKE.share();
    }

    /** Kicks the view: to the right and down, in degrees. */
    private static void kick(double right, double down) {
        YAW.push((float) right);
        PITCH.push((float) down);
        ROLL.push((float) (right * 0.9));
    }

    /**
     * Shakes the view.
     *
     * @param degrees how hard; what is hardly felt is left out
     */
    public static void shake(float degrees) {
        if (degrees > 0.15F) {
            float d = Math.min(degrees, 6);
            float side = RandomSource.create().nextBoolean() ? 1 : -1;
            kick(d * 0.5F * side, d);
        }
    }

    /**
     * Lets the ground tremble for a tick. However much runs by, only the nearest is felt.
     *
     * @param degrees how hard
     */
    public static void rumble(float degrees) {
        rumble = Math.max(rumble, Math.min(degrees, 0.8F));
    }

    static void show(Minecraft client, CombatFx fx) {
        ClientLevel level = client.level;
        if (level == null || client.player == null) {
            return;
        }
        Entity attacker = level.getEntity(fx.attacker());
        Entity victim = level.getEntity(fx.victim());
        boolean mine = attacker == client.player && !fx.missile();
        boolean me = victim == client.player;
        if (mine) {
            OwnFight.met(fx.kind());
        }
        Vec3 away = attacker != null ? fx.at().subtract(attacker.getEyePosition()).normalize() : new Vec3(0, 0.2, 0);
        Onlooker striker = attacker == null || fx.missile() ? null : Onlookers.of(attacker);
        Vec3 way = striker == null ? away : striker.cut(away);
        Clash.show(level, fx, victim, away, way);
        double hard = switch (fx.kind()) {
            case FLESH -> fx.heavy() ? 3.4 : 1.7;
            case BLOCK -> fx.heavy() ? 3 : 1.8;
            case PERFECT -> 4;
            case BROKEN -> 4.5;
            case SEAR -> 2;
            case WALL -> 1.2;
            case WARNING -> 0;
            case LANCE -> 5;
        };
        if (mine) {
            // The eye follows the blade; where that is stopped, it bounces.
            boolean stopped = fx.kind() != CombatFx.Kind.FLESH;
            Vec3 look = client.player.getLookAngle();
            Vec3 right = new Vec3(-look.z, 0, look.x).normalize();
            double back = stopped ? -0.7 : 1;
            kick(way.dot(right) * hard * back, (0.35 - way.y) * hard * (stopped ? -0.6 : 0.8));
        } else if (me) {
            Vec3 right = new Vec3(0, 1, 0).cross(client.player.getLookAngle()).normalize().scale(-1);
            kick(away.add(way).dot(right) * hard * 0.9, -hard * 0.9);
        }
        float hold = switch (fx.kind()) {
            case FLESH -> fx.heavy() ? 2.6F : 1.4F;
            case BLOCK -> 1.4F;
            case PERFECT, BROKEN -> 3;
            default -> 0;
        };
        if (hold > 0 && !fx.missile()) {
            still(attacker, hold);
            still(victim, hold);
        }
        if (victim != null && Combat.fights(victim) && Onlookers.of(victim) instanceof Onlooker o) {
            o.struck(away.add(way.scale(0.6)), (float) hard * (fx.missile() ? 0.7F : 1), fx.kind() == CombatFx.Kind.BLOCK || fx.kind() == CombatFx.Kind.PERFECT);
        }
        if (striker != null && (fx.kind() == CombatFx.Kind.BLOCK || fx.kind() == CombatFx.Kind.PERFECT || fx.kind() == CombatFx.Kind.WALL)) {
            striker.struck(way.scale(-1), (float) hard * 0.6F, true);
        }
    }

    private static void still(Entity who, float ticks) {
        if (who != null && Combat.fights(who) && Onlookers.of(who) instanceof Onlooker o) {
            o.impact(ticks, o.clock(0));
        }
    }
}
