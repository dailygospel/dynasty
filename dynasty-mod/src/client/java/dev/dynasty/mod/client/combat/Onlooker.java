package dev.dynasty.mod.client.combat;

import dev.dynasty.combat.Act;
import dev.dynasty.combat.Fighter;
import dev.dynasty.combat.Casting;
import dev.dynasty.combat.CombatContent;
import dev.dynasty.combat.Move;
import dev.dynasty.combat.Moveset;
import dev.dynasty.combat.Swing;
import dev.dynasty.combat.Weapon;
import dev.dynasty.combat.WeaponClass;
import dev.dynasty.combat.anim.Bone;
import dev.dynasty.combat.anim.Clip;
import dev.dynasty.combat.anim.Pose;
import dev.dynasty.mod.client.fx.Clash;
import dev.dynasty.mod.client.render.Bowstring;
import dev.dynasty.mod.client.mount.Canter;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.WeaponItem;
import dev.dynasty.mod.combat.net.FighterState;
import dev.dynasty.mod.entity.HumanoidNpc;
import dev.dynasty.mod.mount.Warhorse;
import dev.dynasty.terrain.people.Stop.Rest;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

/**
 * What is seen of one fighter. Knows from the server (or, for the player at this screen, from the prediction) what the
 * fighter is doing, and turns that into a pose for any moment between two ticks.
 */
public final class Onlooker {
    private static final Map<String, Move> MOVES = new HashMap<>();
    /** Ticks a pose takes to flow into the next. */
    private static final float FADE = 2.2F;
    /** Ticks between two breaths of dust from somebody in the thick of a battle. */
    private static final int HAZE = 44;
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
    private String spell = "";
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
    private float lowered;
    private float loweredBefore;
    private int dying;
    private String pastime = "";
    private int busy;
    /** Radians the trunk is bent ahead and to the left by blows, and how far the fists are pushed in. */
    private final Spring bent = new Spring(0.3F, 0.34F);
    private final Spring swayed = new Spring(0.3F, 0.34F);
    private final Spring pushed = new Spring(0.36F, 0.4F);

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
        spell = s.spell();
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
        spell = f.casting() == null ? "" : f.casting().id();
        tick = f.actTick();
        holding = f.isHolding();
    }

    /** A blow landed: time stands still for a moment, then catches up. */
    void impact(float ticks, float now) {
        stopped = now;
        stop = ticks;
    }

    /**
     * A blow is felt: the body gives way.
     *
     * @param way where it is pushed
     * @param force degrees the view of a player would be kicked
     * @param caught whether arms and weapon took the blow
     */
    void struck(Vec3 way, float force, boolean caught) {
        double yaw = Math.toRadians(facing(1));
        double ahead = -Math.sin(yaw) * way.x + Math.cos(yaw) * way.z;
        double side = Math.cos(yaw) * way.x + Math.sin(yaw) * way.z;
        float k = Math.min(0.62F, force * (caught ? 0.09F : 0.24F));
        bent.push((float) Math.clamp(ahead, -1, 1) * k);
        swayed.push((float) Math.clamp(side, -1, 1) * k);
        pushed.push(caught ? force * 0.55F : force * 0.3F);
    }

    /**
     * Where the blade of an attack goes at this moment.
     *
     * @param otherwise answer if there is no blade
     * @return a direction of length 1
     */
    public Vec3 cut(Vec3 otherwise) {
        Move move = move();
        if (move == null || !(body.getMainHandItem().getItem() instanceof WeaponItem w)) {
            return otherwise;
        }
        double t = Math.clamp(seconds(1), move.activeStart() / (double) Move.TICKS, move.activeEnd() / (double) Move.TICKS);
        Vector3d a = tip(move, w.weapon(), t - 0.04);
        Vector3d d = tip(move, w.weapon(), t).sub(a);
        return d.lengthSquared() < 1e-4 ? otherwise : new Vec3(d.x, d.y, d.z).normalize();
    }

    private Vector3d tip(Move move, Weapon weapon, double seconds) {
        double size = body instanceof HumanoidNpc npc ? npc.role().size() : 1;
        var stand = new Swing.Stand(body.getX(), body.getY(), body.getZ(), aimed(1), body.getXRot(), size);
        return Swing.blade(Combat.content().rules().clips().get(move.id()).sample(seconds, new Pose()).aim(body.getXRot()), move.hand(), weapon, stand).tip();
    }

    /** What feet and weapons do to the ground. */
    private void dust() {
        if (body instanceof HumanoidNpc npc && npc.ranks() > 0 && npc.isAggressive() && age % HAZE == npc.getId() % HAZE && act != Act.READY) {
            Clash.haze(body);
        }
        if (act == Act.DODGE && (tick == 1 || tick == 6)) {
            Clash.scuff(body, body.getDeltaMovement().scale(-0.4), 1);
        }
        Move move = move();
        if (move == null) {
            return;
        }
        if (tick == move.activeStart() && move.lunge() > 0) {
            Clash.scuff(body, body.getLookAngle().scale(-0.06), move.heavy() ? 1 : 0.5);
        }
        if (move.heavy() && tick == move.activeEnd() - 1 && body.getMainHandItem().getItem() instanceof WeaponItem w) {
            Vector3d tip = tip(move, w.weapon(), move.activeEnd() / (double) Move.TICKS);
            Clash.slam(body, new Vec3(tip.x, tip.y, tip.z), w.weapon().type() == WeaponClass.TWO_HANDED ? 1 : 0.6);
        }
    }

    void tick(boolean predicted) {
        bent.tick();
        swayed.tick();
        pushed.tick();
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
            Craft.fall(body, dying);
        } else {
            dust();
        }
        loweredBefore = lowered;
        lowered = Mth.approach(lowered, couches() ? 1 : 0, couches() ? 0.12F : 0.08F);
        step();
    }

    /** A lance comes down when there is somebody to ride at and the horse runs. */
    private boolean couches() {
        return body.getVehicle() instanceof Warhorse horse && act == Act.READY && Canter.of(horse).speed(1) > 0.2F
                && body.getMainHandItem().getItem() instanceof WeaponItem w && w.weapon().couched()
                && (!(body instanceof HumanoidNpc npc) || npc.isAggressive());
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
        double stride = Mth.lerp(running(speed), 1.7, 3.7);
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

    /** @return id of the spell being cast; empty if there is none */
    public String spell() {
        return spell;
    }

    /** @return share of a spell's wind-up that has passed; above 1 once the spell has left the hand, below 0 if there is none */
    public double untilRelease() {
        return act == Act.CAST ? tick / (double) Casting.of("", clip, 1).release() : -1;
    }

    /** @return whether the left hand has to be free of a shield */
    public boolean isLeftHandBusy() {
        return act == Act.CAST || !pastime.isEmpty() || body instanceof HumanoidNpc npc && !npc.bears().isEmpty();
    }

    /** @return stamina, 0 to 100 */
    public int stamina() {
        return stamina;
    }

    /** @return balance, 0 to 100 */
    public int poise() {
        return poise;
    }

    /**
     * @param partial share of the tick that has passed
     * @return what the string of the bow in hand does
     */
    public Bowstring.Look string(float partial) {
        return act == Act.DRAW ? Bowstring.drawing(seconds(partial)) : act == Act.LOOSE ? Bowstring.loosed(seconds(partial)) : Bowstring.Look.STILL;
    }

    /**
     * @param partial share of the tick that has passed
     * @return how far the bow in hand is bent, 0 to 1
     */
    public float drawn(float partial) {
        return act == Act.DRAW && string(partial).held() ? Bowstring.pull(clip.sample(seconds(partial), new Pose())) : 0;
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
        if (body.getVehicle() instanceof Warhorse horse) {
            return horse.getYRot(partial);
        }
        float look = Mth.rotLerp(partial, body.yHeadRotO, body.yHeadRot);
        float idle = Mth.rotLerp(partial, body.yBodyRotO, body.yBodyRot);
        return body instanceof HumanoidNpc ? idle : Mth.rotLerp(Mth.lerp(partial, waryBefore, wary), idle, look);
    }

    /**
     * @param partial share of the tick that has passed
     * @return where blows go, in degrees: whoever stands strikes the way their body faces, a rider the way they look
     */
    public float aimed(float partial) {
        return isRiding() ? Mth.rotLerp(partial, body.yHeadRotO, body.yHeadRot) : facing(partial);
    }

    /** @return whether this fighter sits on a horse */
    public boolean isRiding() {
        return body.getVehicle() instanceof Warhorse;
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
        if (isRiding()) {
            return true;
        }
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
            clips.get("death_" + (1 + Craft.death(body))).sample((dying + partial) / Move.TICKS, out);
            return outside.flow(out, clock(partial));
        }
        if (body.getVehicle() instanceof Warhorse horse) {
            return reel(outside.flow(bear(clips, partial, ride(clips, Canter.of(horse), partial)), clock(partial)), partial);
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
                case STRIKE -> out.aim(pitch).blendLegs(legs, moving * 0.7F);
                case DRAW, LOOSE -> out.level(pitch).blendLegs(legs, moving * 0.7F);
                case GUARD -> out.aim(pitch * 0.6F).blendLegs(legs, moving);
                case CAST -> out.aim(pitch * 0.8F).blendLegs(legs, moving);
                default -> {
                }
            }
        }
        return reel(outside.flow(bear(clips, partial, out), clock(partial)), partial);
    }

    /** Whoever carries a standard has one arm for everything else. */
    private Pose bear(Map<String, Clip> clips, float partial, Pose p) {
        return body instanceof HumanoidNpc npc && !npc.bears().isEmpty() ? p.blendLeftArm(clips.get("bear_standard").sample(clock(partial) / Move.TICKS, new Pose()), 1) : p;
    }

    /**
     * @param partial share of the tick that has passed
     * @return degrees by which a standard in the hand leans ahead; 90 once its bearer has let go of it
     */
    public float tilt(float partial) {
        if (dying > 0) {
            float fall = Math.clamp((dying + partial - 5) / 17, 0, 1);
            return 6 + 84 * fall * fall;
        }
        return 4 + 13 * (body.getVehicle() instanceof Warhorse horse ? Canter.of(horse).charging(partial) : running(Mth.lerp(partial, speedBefore, speed)));
    }

    /** In the saddle: the legs hold on, the back gives with the horse, and the arms do what they would do on foot. */
    private Pose ride(Map<String, Clip> clips, Canter horse, float partial) {
        double now = clock(partial) / Move.TICKS + body.getId() * 0.37;
        Weapon w = body.getMainHandItem().getItem() instanceof WeaponItem i ? i.weapon() : null;
        float fast = horse.charging(partial);
        Pose saddle = clips.get("ride").sample(now, new Pose());
        // Whoever gallops stands in the stirrups and leans over the neck.
        saddle.shift(Bone.HIPS).add(0, 0.5F * fast, 0.6F * fast);
        float yaw = Mth.wrapDegrees(aimed(partial) - facing(partial));
        Pose out = new Pose();
        if (act == Act.READY || act == Act.GUARD && w != null && w.couched() && fast > 0.5F) {
            String held = w == null ? "ride" : hasShaft(w) ? "ride_lance"
                    : w.type() == WeaponClass.BOW ? "ride_bow" : w.type() == WeaponClass.TWO_HANDED ? "carry_two_handed" : "ride_one_handed";
            clips.get(held).sample(now, out);
            float down = Mth.lerp(partial, loweredBefore, lowered);
            if (down > 0) {
                out.blend(clips.get("ride_couched").sample(now, new Pose()), down * down * (3 - 2 * down));
            }
            out.sit(saddle, Math.clamp(yaw, -70, 70) * 0.25F);
        } else {
            clip.sample(seconds(partial), out);
            float pitch = body.getXRot(partial);
            switch (act) {
                case STRIKE -> out.aim(pitch);
                case DRAW, LOOSE -> out.level(pitch);
                case GUARD -> out.aim(pitch * 0.6F);
                case CAST -> out.aim(pitch * 0.8F);
                default -> {
                }
            }
            out.sit(saddle, Math.clamp(yaw, -115, 115));
        }
        out.turn(Bone.TORSO).rotateLocalX(0.2F * fast);
        out.turn(Bone.HEAD).rotateLocalX(-0.12F * fast);
        return out;
    }

    /** Bends a pose under the blows of the last moments. */
    private Pose reel(Pose p, float partial) {
        float ahead = bent.at(partial);
        float side = swayed.at(partial);
        if (Math.abs(ahead) + Math.abs(side) < 1e-3F) {
            return p;
        }
        p.turn(Bone.TORSO).rotateLocalX(ahead * 0.5F).rotateLocalZ(-side * 0.5F);
        p.turn(Bone.CHEST).rotateLocalX(ahead * 0.6F).rotateLocalZ(-side * 0.5F).rotateLocalY(side * 0.7F);
        // The head comes last.
        p.turn(Bone.HEAD).rotateLocalX(-ahead * 0.5F).rotateLocalZ(side * 0.8F);
        p.shift(Bone.HIPS).add(side * 2.5F, -Math.abs(ahead) * 1.2F, ahead * 3);
        return p;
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
        String held = !(body.getMainHandItem().getItem() instanceof WeaponItem w) ? null
                : hasShaft(w.weapon()) ? "carry_spear" : w.weapon().type() == WeaponClass.TWO_HANDED ? "carry_two_handed" : null;
        if (held != null) {
            p.blendRightArm(clips.get(held).sample(clock(partial) / Move.TICKS, new Pose()), 1);
        }
        return p;
    }

    /** Whether a weapon is a spear or a lance, which nobody carries point down. */
    private static boolean hasShaft(Weapon w) {
        return w.couched() || w.type() == WeaponClass.ONE_HANDED && w.reach() > 1.6;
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
        inside.flow(out, clock(partial));
        // Steps are felt in the arms, a run brings the weapon down, and a blow that is caught drives the fists back.
        float v = Mth.lerp(partial, speedBefore, speed);
        float moving = Math.clamp((v - 0.01F) / 0.1F, 0, 1) * (isRiding() ? 0.7F : 1);
        float step = Mth.lerp(partial, phaseBefore, phase) * Mth.TWO_PI;
        float calm = act == Act.READY ? 1 - Mth.lerp(partial, waryBefore, wary) : 0;
        float run = act == Act.READY && !isRiding() ? running(v) : 0;
        float back = pushed.at(partial);
        float x = Mth.sin(step) * 0.45F * moving + swayed.at(partial) * 6;
        float y = -Math.abs(Mth.cos(step)) * 0.5F * moving - run * 1.5F - calm * 1.1F - Math.abs(back) * 0.35F;
        for (Bone arm : new Bone[] {Bone.ARM_R, Bone.ARM_L}) {
            out.shift(arm).add(x, y, -back);
        }
        out.turn(Bone.HAND_R).rotateLocalX(run * 0.35F + calm * 0.2F - back * 0.05F);
        return out;
    }

}
