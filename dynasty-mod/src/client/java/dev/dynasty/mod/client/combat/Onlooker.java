package dev.dynasty.mod.client.combat;

import dev.dynasty.combat.Act;
import dev.dynasty.combat.Casting;
import dev.dynasty.combat.CombatContent;
import dev.dynasty.combat.Fighter;
import dev.dynasty.combat.Move;
import dev.dynasty.combat.Moveset;
import dev.dynasty.combat.Weapon;
import dev.dynasty.combat.WeaponClass;
import dev.dynasty.combat.anim.Clip;
import dev.dynasty.combat.anim.Pose;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.WeaponItem;
import dev.dynasty.mod.combat.net.FighterState;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.terrain.people.Stop.Rest;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * What is seen of one fighter. Knows from the server (or, for the player at this screen, from the prediction) what the
 * fighter is doing, and turns that into a pose for any moment between two ticks.
 */
public final class Onlooker {
    private static final Map<String, Move> MOVES = new HashMap<>();
    /** Ticks a pose takes to flow into the next. */
    private static final float FADE = 2.2F;
    /** Ticks after the last blow until the weapon sinks. */
    private static final int WARY = 140;
    /** Blocks per tick at which people run rather than walk. */
    private static final double RUN = 0.24;

    static {
        for (Weapon w : Combat.content().weapons().values()) {
            Moveset m = w.moves();
            Stream.concat(m.sweeps().stream(), Stream.of(m.advance(), m.retreat(), m.heavy())).forEach(v -> MOVES.put(v.id(), v));
        }
    }

    private final class View {
        private final Pose last = new Pose();
        private final Pose from = new Pose();
        private int serial = -1;
        private float changed = -100;

        /** Lets a new action grow out of whatever was shown before it. */
        Pose flow(Pose now, float time) {
            if (serial != Onlooker.this.serial) {
                if (serial >= 0) {
                    from.set(last);
                    changed = time;
                }
                serial = Onlooker.this.serial;
            }
            float k = (time - changed) / FADE;
            if (k < 1 && k >= 0) {
                now.set(new Pose().set(from).blend(now, k * k * (3 - 2 * k)));
            }
            last.set(now);
            return now;
        }
    }

    private final LivingEntity body;
    private final View outside = new View();
    private final View inside = new View();

    private Act act = Act.READY;
    private Clip clip;
    private int tick;
    private boolean holding;
    private int serial;
    private int remoteSerial = -1;
    private int stamina = 100;
    private int poise = 100;

    private int age;
    private int calm = WARY;
    private float wary;
    private float waryBefore;
    private float phase;
    private float phaseBefore;
    private float speed;
    private float speedBefore;
    private float forward = 1;
    private float left;
    private float stopped = -100;
    private float stop;
    private Vec3 at;
    private int dying;
    private String pastime = "";
    private int busy;

    Onlooker(LivingEntity body) {
        this.body = body;
        this.at = body.position();
        this.clip = Combat.content().weapon("unarmed").moves().stance();
    }

    // ---- news

    void hear(FighterState s) {
        CombatContent c = Combat.content();
        Clip next = c.rules().clips().get(s.clip());
        if (next == null) {
            return;
        }
        if (s.serial() != remoteSerial || next != clip) {
            remoteSerial = s.serial();
            serial++;
        }
        act = s.act();
        clip = next;
        tick = s.tick();
        holding = s.holding();
        balance(s);
    }

    void balance(FighterState s) {
        stamina = s.stamina();
        poise = s.poise();
    }

    void follow(Fighter f) {
        if (f.serial() != remoteSerial || f.clip() != clip) {
            remoteSerial = f.serial();
            serial++;
        }
        act = f.act();
        clip = f.clip();
        tick = f.actTick();
        holding = f.isHolding();
    }

    /** A blow landed: time stands still for a moment, then catches up. */
    void impact(float ticks, float now) {
        stopped = now;
        stop = ticks;
    }

    void tick(boolean predicted) {
        age++;
        if (!predicted && !holding) {
            tick++;
        }
        String now = body instanceof HumanoidNpc npc && !npc.isAggressive() && act == Act.READY ? npc.pastime() : "";
        busy++;
        if (!now.equals(pastime)) {
            pastime = now;
            busy = 0;
            serial++;
        }
        if (!pastime.isEmpty()) {
            Craft.work(body, pastime, busy);
        }
        calm = act == Act.READY && !(body instanceof HumanoidNpc npc && npc.isAggressive()) ? calm + 1 : 0;
        waryBefore = wary;
        wary = Mth.approach(wary, calm < WARY ? 1 : 0, calm < WARY ? 0.34F : 0.08F);
        if (body.isDeadOrDying()) {
            dying++;
        }
        step();
    }

    private void step() {
        Vec3 now = body.position();
        Vec3 d = now.subtract(at);
        at = now;
        double v = Math.min(0.6, d.horizontalDistance());
        speedBefore = speed;
        speed = Mth.lerp(0.45F, speed, (float) v);
        if (v > 0.015) {
            double yaw = Math.toRadians(facing(1));
            forward = Mth.lerp(0.4F, forward, (float) ((-Math.sin(yaw) * d.x + Math.cos(yaw) * d.z) / v));
            left = Mth.lerp(0.4F, left, (float) ((Math.cos(yaw) * d.x + Math.sin(yaw) * d.z) / v));
        }
        // Blocks a full pair of steps covers.
        double stride = Mth.lerp(running(speed), 1.75, 3.1);
        phaseBefore = phase;
        phase += (float) (v / stride);
    }

    private static float running(float speed) {
        return Math.clamp((float) ((speed - 0.17) / (RUN - 0.17)), 0, 1);
    }

    // ---- what is seen

    /** @return whom this is about */
    public LivingEntity body() {
        return body;
    }

    /** @return what the fighter does */
    public Act act() {
        return act;
    }

    /** @return the attack under way; null if there is none */
    public Move move() {
        return act == Act.STRIKE ? MOVES.get(clip.name()) : null;
    }

    /** @return animation under way */
    public Clip clip() {
        return clip;
    }

    /** @return share of a spell's wind-up that has passed; above 1 once the spell has left the hand, below 0 if there is none */
    public double untilRelease() {
        return act == Act.CAST ? tick / (double) Casting.of("", clip, 1).release() : -1;
    }

    /** @return whether the left hand has to be free of a shield */
    public boolean isLeftHandBusy() {
        return act == Act.CAST || !pastime.isEmpty();
    }

    /** @return stamina, 0 to 100 */
    public int stamina() {
        return stamina;
    }

    /** @return balance, 0 to 100 */
    public int poise() {
        return poise;
    }

    /** @return share of a full draw, for the bow in hand */
    public float drawn() {
        return act == Act.DRAW ? Math.min(1, tick / (float) Fighter.FULL_DRAW) : 0;
    }

    /** @return ticks since this fighter came into view */
    public float clock(float partial) {
        return age + partial;
    }

    /**
     * @param partial share of the tick that has passed
     * @return where the whole body faces, in degrees: a fighter squares up to where it looks
     */
    public float facing(float partial) {
        float look = Mth.rotLerp(partial, body.yHeadRotO, body.yHeadRot);
        float idle = Mth.rotLerp(partial, body.yBodyRotO, body.yBodyRot);
        return body instanceof HumanoidNpc ? idle : Mth.rotLerp(Mth.lerp(partial, waryBefore, wary), idle, look);
    }

    /**
     * Seconds into the current clip.
     *
     * @param partial share of the tick that has passed
     * @return seconds
     */
    public double seconds(float partial) {
        if (act == Act.READY) {
            return clock(partial) / Move.TICKS;
        }
        float since = clock(partial) - stopped;
        float lag = since < 0 || since > 2 * stop ? 0 : since < stop ? since : 2 * stop - since;
        return Math.max(0, tick + (holding ? 0 : partial) - lag) / Move.TICKS;
    }

    /** @return whether this fighter is posed by DYNASTY rather than by Minecraft */
    public boolean isPosed() {
        if (body.isPassenger() || body.isSleeping() || body.isFallFlying() || body.isVisuallySwimming() || body.isSpectator()) {
            return false;
        }
        if (body instanceof HumanoidNpc || act != Act.READY || body.getMainHandItem().getItem() instanceof WeaponItem) {
            return true;
        }
        return body.getMainHandItem().isEmpty() && !body.isCrouching() && !body.isSwinging();
    }

    /**
     * The whole body as others see it.
     *
     * @param partial share of the tick that has passed
     * @return a new pose
     */
    public Pose pose(float partial) {
        Map<String, Clip> clips = Combat.content().rules().clips();
        Pose out = new Pose();
        if (dying > 0) {
            serial = -2 - remoteSerial;
            clips.get("death_1").sample((dying + partial) / Move.TICKS, out);
            return outside.flow(out, clock(partial));
        }
        float v = Mth.lerp(partial, speedBefore, speed);
        float moving = Math.clamp((v - 0.01F) / 0.06F, 0, 1);
        Pose legs = carry(clips, partial, gait(clips, partial, v, moving));
        Clip work = pastime.isEmpty() ? null : clips.get(pastime);
        if (work != null) {
            work.sample((busy + partial) / Move.TICKS + body.getId() % 7 * 0.31, out);
            if (((HumanoidNpc) body).rest() == Rest.STAND) {
                out.blendLegs(legs, moving);
            }
        } else if (act == Act.READY) {
            float w = Mth.lerp(partial, waryBefore, wary) * (1 - 0.9F * running(v));
            out.set(legs);
            if (w > 0) {
                out.blend(clip.sample(seconds(partial), new Pose()), w).blendLegs(legs, moving);
            }
        } else {
            clip.sample(seconds(partial), out);
            float pitch = body.getXRot(partial);
            switch (act) {
                case STRIKE, DRAW, LOOSE -> out.aim(pitch).blendLegs(legs, moving * 0.7F);
                case GUARD -> out.aim(pitch * 0.6F).blendLegs(legs, moving);
                case CAST -> out.aim(pitch * 0.8F).blendLegs(legs, moving);
                default -> {
                }
            }
        }
        return outside.flow(out, clock(partial));
    }

    private Pose gait(Map<String, Clip> clips, float partial, float v, float moving) {
        Pose p = clips.get("idle").sample(clock(partial) / Move.TICKS + body.getId() * 0.37, new Pose());
        if (moving <= 0) {
            return p;
        }
        float turn = Mth.lerp(partial, phaseBefore, phase);
        float side = Math.abs(left);
        Pose go = at("walk", clips, forward < -0.2F ? -turn : turn);
        go.blend(at("run", clips, turn), running(v) * (forward > 0.3F ? 1 : 0));
        if (side > 0.2F) {
            go.blend(at("strafe", clips, left > 0 ? turn : -turn), Math.clamp((side - 0.35F) / 0.4F, 0, 1));
        }
        return p.blend(go, moving);
    }

    /** How a weapon that is not needed is held while the body goes about its business. */
    private Pose carry(Map<String, Clip> clips, float partial, Pose p) {
        if (body.getMainHandItem().getItem() instanceof WeaponItem w && w.weapon().type() == WeaponClass.TWO_HANDED) {
            p.blendRightArm(clips.get("carry_two_handed").sample(clock(partial) / Move.TICKS, new Pose()), 1);
        }
        return p;
    }

    private static Pose at(String name, Map<String, Clip> clips, float turn) {
        Clip c = clips.get(name);
        return c.sample((turn - Math.floor(turn)) * c.length(), new Pose());
    }

    /**
     * Arms and weapon as the fighter itself sees them.
     *
     * @param partial share of the tick that has passed
     * @return a new pose
     */
    public Pose firstPerson(float partial) {
        Pose out = Combat.content().firstPerson().get(clip.name()).sample(seconds(partial), new Pose());
        return inside.flow(out, clock(partial));
    }

}
