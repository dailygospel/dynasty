package dev.dynasty.mod.client.mount;

import dev.dynasty.combat.mounted.Gallop;
import dev.dynasty.mod.client.fx.Clash;
import dev.dynasty.mod.client.mount.Gaits.Move;
import dev.dynasty.mod.mount.Horses;
import dev.dynasty.mod.mount.Warhorse;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * How one horse moves, seen from outside. Its hooves keep step with the ground it covers; it leans into a bend, bows its neck
 * into it, and rises and falls with the slope. Whoever sits on it is carried along by its back.
 */
public final class Canter {
    private static final Map<Warhorse, Canter> ALL = new WeakHashMap<>();
    /** Shares of a stride by which the clips lie apart, so that the same hoof comes down at the same time. */
    private static final double TROTS = -0.45;
    private static final double GALLOPS = -0.48;
    /** Between these it changes from a walk to a trot, and from a trot to a gallop, in blocks per tick. */
    private static final float[] TROT = {0.14F, 0.2F};
    private static final float[] RUN = {0.27F, 0.34F};
    /** Blocks from which the dust of hooves is still seen. */
    private static final int DUST = 60;
    /** Ticks a flinch takes. */
    private static final int FLINCH = 12;

    private final Warhorse horse;
    private Vec3 at;
    private float yaw;
    private final Glide speed = new Glide();
    private final Glide going = new Glide();
    private final Glide trot = new Glide();
    private final Glide run = new Glide();
    private final Glide bend = new Glide();
    private final Glide slope = new Glide();
    private final Glide air = new Glide();
    private final Glide rise = new Glide();
    private final Glide stir = new Glide();
    private final Glide phase = new Glide();
    private int age;
    private int flinch = 100;
    private boolean leftwards;
    private int down;
    private Move pastime = Move.IDLE;
    private int until;
    private float posedAt = Float.NaN;
    private Matrix4f[] posed;

    /** A number that is followed from tick to tick. */
    private static final class Glide {
        private float before;
        private float now;

        void to(float want, float share) {
            before = now;
            now += (want - now) * share;
        }

        float at(float partial) {
            return Mth.lerp(partial, before, now);
        }
    }

    private Canter(Warhorse horse) {
        this.horse = horse;
        at = horse.position();
        yaw = horse.getYRot();
        age = horse.getId() * 37 % 400;
    }

    /**
     * @param horse a horse in sight
     * @return how it moves
     */
    public static Canter of(Warhorse horse) {
        return ALL.computeIfAbsent(horse, Canter::new);
    }

    /** Moves every horse in sight on by a tick. @param client the game */
    public static void tick(Minecraft client) {
        ALL.keySet().removeIf(h -> h.isRemoved() || h.level() != client.level);
        if (client.level != null && !client.isPaused()) {
            ALL.values().forEach(Canter::tick);
        }
    }

    private void tick() {
        age++;
        flinch++;
        posedAt = Float.NaN;
        Vec3 now = horse.position();
        Vec3 d = now.subtract(at);
        at = now;
        if (horse.isDeadOrDying()) {
            down++;
            return;
        }
        double a = Math.toRadians(horse.getYRot());
        float along = (float) Math.clamp(-Math.sin(a) * d.x + Math.cos(a) * d.z, -0.3, 0.9);
        float turned = Mth.wrapDegrees(horse.getYRot() - yaw);
        yaw = horse.getYRot();
        speed.to(along, 0.4F);
        float v = Math.abs(speed.now);
        // On the spot it steps around instead of spinning like a top.
        float shuffle = v < 0.03F ? Math.min(0.05F, Math.abs(turned) * 0.012F) : 0;
        going.to(v > 0.012F || shuffle > 0.01F ? 1 : 0, 0.3F);
        trot.to(Math.clamp((v - TROT[0]) / (TROT[1] - TROT[0]), 0, 1), 0.3F);
        run.to(Math.clamp((v - RUN[0]) / (RUN[1] - RUN[0]), 0, 1), 0.3F);
        double stride = Mth.lerp(run.now, Mth.lerp(trot.now, 1.75, 2.5), 3.1 + 5 * Math.max(0, v - 0.3));
        phase.before = phase.now;
        phase.now += (float) ((along < 0 && v < 0.12F ? -v : v + shuffle) / stride);
        tread(v);
        if (phase.now > 64) {
            phase.now -= 64;
            phase.before -= 64;
        }
        bend.to(Math.clamp(turned / 7, -1, 1) * Math.min(1, 0.35F + v * 2.5F), 0.22F);
        boolean flies = !horse.onGround() && !horse.isInWater() && Math.abs(d.y) > 0.05 && horse.level().noCollision(horse.getBoundingBox().move(0, -0.55, 0));
        air.to(flies ? 1 : 0, flies ? 0.5F : 0.4F);
        rise.to((float) Math.clamp(d.y, -0.7, 0.7), 0.5F);
        slope.to(v > 0.05F && !flies ? (float) Math.clamp(Math.atan2(d.y, Math.max(0.12, d.horizontalDistance())), -0.45, 0.45) : 0, 0.18F);
        if (horse.hurtTime == horse.hurtDuration - 1 && horse.hurtDuration > 0) {
            flinch = 0;
            leftwards = horse.getRandom().nextBoolean();
        }
        pass();
    }

    /** Four times in a stride a hoof comes down, by turns before and behind the saddle. */
    private void tread(float v) {
        int beat = (int) Math.floor(phase.now * 4);
        if (beat != (int) Math.floor(phase.before * 4) && v > 0.16F && near()) {
            Clash.hoof(horse, (beat & 1) == 0 ? 0.75 : -0.7, v);
        }
    }

    private boolean near() {
        return horse.distanceToSqr(Minecraft.getInstance().gameRenderer.mainCamera().position()) < DUST * DUST;
    }

    /** A horse that has nothing to do looks about, or for something to eat. */
    private void pass() {
        if (going.now > 0.2F || horse.isVehicle() && pastime == Move.GRAZE) {
            pastime = Move.IDLE;
            until = age + 60;
        } else if (age > until) {
            int dice = horse.getRandom().nextInt(6);
            pastime = dice == 0 ? Move.LOOK : dice < 3 && !horse.isVehicle() ? Move.GRAZE : Move.IDLE;
            until = age + 120 + horse.getRandom().nextInt(260);
        }
        stir.to(pastime == Move.IDLE ? 0 : 1, 0.09F);
    }

    private Move stirring = Move.LOOK;

    /**
     * @param partial share of the tick that has passed
     * @return where every bone of the horse has gone from its place at rest, in its own space
     */
    public Matrix4f[] bones(float partial) {
        if (posed != null && posedAt == partial) {
            return posed;
        }
        posedAt = partial;
        Gaits g = Gaits.all();
        double now = age + partial;
        Gaits.Pose p = g.pose().blend(Move.IDLE, now / g.length(Move.IDLE), 1);
        if (down > 0) {
            p.blend(Move.DEATH, (down + partial) / (g.length(Move.DEATH) * 1.15), Math.min(1, (down + partial) / 4));
            return posed = p.bones();
        }
        if (pastime != Move.IDLE) {
            stirring = pastime;
        }
        float w = stir.at(partial);
        if (w > 0.01F) {
            p.blend(stirring, now / g.length(stirring), w);
        }
        float go = going.at(partial);
        if (go > 0.01F) {
            double turn = phase.at(partial);
            float t = trot.at(partial);
            float r = run.at(partial);
            Gaits.Pose way = g.pose().blend(Move.WALK, turn, 1);
            if (t > 0.01F) {
                way.blend(Move.TROT, turn + TROTS, t);
            }
            if (r > 0.01F) {
                way.blend(Move.GALLOP, turn + GALLOPS, r);
            }
            for (int i = 0; i < p.turns.length; i++) {
                p.turns[i].nlerp(way.turns[i], go);
            }
            p.root.lerp(way.root, go);
        }
        float up = air.at(partial);
        if (up > 0.01F) {
            float height = p.root.y;
            p.blend(Move.JUMP, Mth.clampedMap(rise.at(partial), 0.4F, -0.5F, 0.36F, 0.62F), up);
            // How high it is, the horse itself decides.
            p.root.y = height;
        }
        if (flinch < FLINCH) {
            float f = (flinch + partial) / FLINCH;
            p.blend(leftwards ? Move.HIT_L : Move.HIT_R, f, 0.75F * Mth.sin((float) Math.PI * Math.min(1, f)) * (1 - 0.6F * go));
        }
        float b = bend.at(partial);
        int root = g.bone("root");
        p.turns[root].rotateLocalZ(b * 0.16F * Math.min(1, Math.abs(speed.at(partial)) * 3)).rotateLocalX(-slope.at(partial) * 0.75F);
        for (String s : new String[] {"neck", "crest", "head"}) {
            p.turns[g.bone(s)].rotateLocalY(-b * 0.17F).rotateLocalX(slope.at(partial) * 0.12F);
        }
        p.turns[g.bone("dock")].rotateLocalY(b * 0.2F);
        p.turns[g.bone("tail")].rotateLocalZ(0.1F * Mth.sin((float) now * 0.11F));
        return posed = p.bones();
    }

    /** @return blocks per tick along its own heading */
    public float speed(float partial) {
        return speed.at(partial);
    }

    /** @return ticks since it fell; 0 for one that lives */
    public int down() {
        return down;
    }

    /** @return 0 below a charge, 1 at full tilt */
    public float charging(float partial) {
        return Math.clamp((speed.at(partial) - (float) Gallop.WALK * 1.4F) / 0.12F, 0, 1);
    }

    /**
     * Carries a rider along with the horse's back.
     *
     * @param rider anybody
     * @param partial share of the tick that has passed
     * @return from where the rider would stand, in the axes of the world, to where they sit; null if they do not ride
     */
    public static Matrix4f carry(LivingEntity rider, float partial) {
        Entity e = rider.getVehicle();
        if (!(e instanceof Warhorse horse)) {
            return null;
        }
        float size = Horses.size(horse.steed());
        Vec3 h = horse.getPosition(partial);
        Vec3 r = rider.getPosition(partial);
        float yaw = (float) Math.toRadians(-horse.getYRot(partial));
        Matrix4f back = new Matrix4f(of(horse).bones(partial)[Gaits.all().bone("barrel")]);
        back.setTranslation(back.m30() / 16, back.m31() / 16, back.m32() / 16);
        return new Matrix4f().translation((float) (h.x - r.x), (float) (h.y - r.y), (float) (h.z - r.z)).rotateY(yaw).scale(size).mul(back)
                .translate(0, (float) (r.y - h.y) / size, 0).scale(1 / size).rotateY(-yaw);
    }
}
