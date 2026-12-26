package dev.dynasty.mod.client.fx;

import dev.dynasty.mod.client.fx.Glow.Cell;
import dev.dynasty.mod.client.fx.Glow.Film;
import dev.dynasty.mod.client.prefs.Pref;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** One speck of light or smoke, or one ring on the ground: where it is, where it goes and how it fades. */
public final class Mote {
    /** Light larger than this, in blocks, that is gone within so many ticks is a flash. Who asked for none sees this much of it. */
    private static final float GLARE = 0.4F;
    private static final int BRIEF = 14;
    private static final float SOFTENED = 0.3F;

    private enum Facing {
        EYE, STREAK, FLAT, UPRIGHT, BEAM
    }

    final Cell cell;
    final Film film;
    final boolean mist;
    /** Whether it is one of the clouds that hang over a battle, of which there are only so many. */
    boolean haze;
    private float pace = 1;
    private float lead;
    private double x;
    private double y;
    private double z;
    private double px;
    private double py;
    private double pz;
    private double vx;
    private double vy;
    private double vz;
    private double drag = 1;
    private double lift;
    private double shake;
    private double floor = Double.NEGATIVE_INFINITY;
    private double whirl;
    private Vec3 pull;
    private double grip;
    private Entity with;
    private float from = 0.1F;
    private float to;
    private float ease = 1;
    private int rgb = 0xFFFFFF;
    private int late = 0xFFFFFF;
    private float strength = 1;
    private float rise = 0.12F;
    private float roll;
    private float spin;
    private float stretch;
    private Vector3f along;
    private Facing facing = Facing.EYE;
    private int life = 20;
    private int age;
    private int wait;

    Mote(Cell cell, Film film, boolean mist, Vec3 at) {
        this.cell = cell;
        this.film = film;
        this.mist = mist;
        x = at.x;
        y = at.y;
        z = at.z;
        px = x;
        py = y;
        pz = z;
    }

    /** Sets how often a film is shown during its life, and the share of it that is skipped at first. */
    public Mote play(double times, double skipped) {
        pace = (float) times;
        lead = (float) skipped;
        return this;
    }

    /** Sets how fast it goes, in blocks per tick. */
    public Mote fly(double dx, double dy, double dz) {
        vx = dx;
        vy = dy;
        vz = dz;
        return this;
    }

    /** Sets how fast it goes. */
    public Mote fly(Vec3 v) {
        return fly(v.x, v.y, v.z);
    }

    /** Sets the share of speed it keeps every tick. */
    public Mote drag(double share) {
        drag = share;
        return this;
    }

    /** Lets it rise, or fall if negative. */
    public Mote lift(double perTick) {
        lift = perTick;
        return this;
    }

    /** Lets it flutter. */
    public Mote shake(double amount) {
        shake = amount;
        return this;
    }

    /** Sets a height it cannot fall below. */
    public Mote floor(double height) {
        floor = height;
        return this;
    }

    /** Pulls it towards a place, circling. */
    public Mote pull(Vec3 to, double strength, double circling) {
        pull = to;
        grip = strength;
        whirl = circling;
        return this;
    }

    /** Lets it go wherever somebody goes. */
    public Mote with(Entity somebody) {
        with = somebody;
        return this;
    }

    /** Sets its size at first and at last, in blocks from the middle to the edge. */
    public Mote size(double first, double last) {
        from = (float) first;
        to = (float) last;
        return this;
    }

    /** Grows fast at first and slowly later (above 1), or the other way round. */
    public Mote ease(double power) {
        ease = (float) power;
        return this;
    }

    /** Sets its colour. */
    public Mote tint(int first, int last) {
        rgb = first;
        late = last;
        return this;
    }

    /** Sets how strong it is, 0 to 1, and the share of its life in which it gets there. */
    public Mote strength(double most, double fadeIn) {
        strength = (float) most;
        rise = (float) fadeIn;
        return this;
    }

    /** Turns it. */
    public Mote roll(double start, double perTick) {
        roll = (float) start;
        spin = (float) perTick;
        return this;
    }

    /** Draws it out along the way it flies. */
    public Mote streak(double length) {
        facing = Facing.STREAK;
        stretch = (float) length;
        return this;
    }

    /** Lets it reach from where it is to another place; its size is then half its width. */
    public Mote beam(Vec3 to) {
        facing = Facing.BEAM;
        along = new Vec3(to.x - x, to.y - y, to.z - z).scale(0.5).toVector3f();
        x += along.x;
        y += along.y;
        z += along.z;
        px = x;
        py = y;
        pz = z;
        return this;
    }

    /** Lays it on the ground. */
    public Mote flat() {
        facing = Facing.FLAT;
        return this;
    }

    /** Stands it up, turning only sideways to face the eye. */
    public Mote upright(double height) {
        facing = Facing.UPRIGHT;
        stretch = (float) height;
        return this;
    }

    /** Sets how many ticks it lasts. */
    public Mote life(int ticks) {
        life = Math.max(1, ticks);
        return this;
    }

    /** Lets it wait before it is seen. */
    public Mote after(int ticks) {
        wait = ticks;
        return this;
    }

    /** @return whether it is still there */
    boolean tick(net.minecraft.util.RandomSource random) {
        if (wait > 0) {
            wait--;
            return true;
        }
        px = x;
        py = y;
        pz = z;
        if (with != null) {
            x += with.getX() - with.xo;
            y += with.getY() - with.yo;
            z += with.getZ() - with.zo;
        }
        if (pull != null) {
            double dx = pull.x - x;
            double dy = pull.y - y;
            double dz = pull.z - z;
            vx += dx * grip - dz * whirl;
            vy += dy * grip;
            vz += dz * grip + dx * whirl;
        }
        if (shake > 0) {
            vx += random.nextGaussian() * shake;
            vy += random.nextGaussian() * shake * 0.5;
            vz += random.nextGaussian() * shake;
        }
        vy += lift;
        x += vx;
        y += vy;
        z += vz;
        if (y < floor) {
            y = floor;
            vy *= -0.35;
            vx *= 0.6;
            vz *= 0.6;
        }
        vx *= drag;
        vy *= drag;
        vz *= drag;
        roll += spin;
        return ++age < life;
    }

    void draw(Glow.Batch batch, Vec3 eye, Quaternionf camera, float partial, float light) {
        if (wait > 0) {
            return;
        }
        float t = Math.clamp((age + partial) / life, 0, 1);
        // A film knows itself how it ends.
        float a = strength * (t < rise ? t / rise : film == null ? 1 - (t - rise) / (1 - rise) : Math.min(1, (1 - t) * 4));
        float k = ease == 1 ? t : 1 - (float) Math.pow(1 - t, ease);
        float s = Mth.lerp(k, from, to);
        if (a <= 0.004F || s <= 0) {
            return;
        }
        if (!mist && film == null && s > GLARE && life <= BRIEF && !Pref.FLASH.isOn()) {
            a *= SOFTENED;
        }
        Vector3f c = new Vector3f((float) (Mth.lerp(partial, px, x) - eye.x), (float) (Mth.lerp(partial, py, y) - eye.y),
                (float) (Mth.lerp(partial, pz, z) - eye.z));
        Vector3f right;
        Vector3f up;
        float turn = roll + spin * partial;
        switch (facing) {
            case FLAT -> {
                right = new Vector3f(Mth.cos(turn) * s, 0, Mth.sin(turn) * s);
                up = new Vector3f(Mth.sin(turn) * s, 0, -Mth.cos(turn) * s);
            }
            case STREAK -> {
                Vector3f way = new Vector3f((float) vx, (float) vy, (float) vz);
                float v = way.length();
                if (v < 1e-4F) {
                    return;
                }
                way.div(v);
                right = new Vector3f(way).mul(s + v * stretch);
                up = way.cross(c, new Vector3f());
                if (up.lengthSquared() < 1e-6F) {
                    return;
                }
                up.normalize(s);
            }
            case BEAM -> {
                right = new Vector3f(along);
                up = along.cross(c, new Vector3f());
                if (up.lengthSquared() < 1e-6F) {
                    return;
                }
                up.normalize(s);
            }
            case UPRIGHT -> {
                right = new Vector3f(-c.z, 0, c.x);
                if (right.lengthSquared() < 1e-6F) {
                    return;
                }
                right.normalize(s);
                up = new Vector3f(0, s * stretch, 0);
            }
            default -> {
                // Pictures made of pixels stand upright like those of all other particles; they turn by quarters.
                turn = Math.round(turn / Mth.HALF_PI) * Mth.HALF_PI;
                right = new Vector3f(Mth.cos(turn) * s, Mth.sin(turn) * s, 0).rotate(camera);
                up = new Vector3f(-Mth.sin(turn) * s, Mth.cos(turn) * s, 0).rotate(camera);
            }
        }
        // Whatever comes too close to the eye would fill the picture.
        float near = film == Film.CLOUD ? Math.clamp((c.length() - Math.max(0.25F, 0.4F * s)) / Math.max(0.6F, 0.8F * s), 0, 1)
                : Math.clamp((c.length() - 0.25F) / 0.6F, 0, 1);
        int colour = ARGB.srgbLerp(t, rgb | 0xFF000000, late | 0xFF000000);
        if (mist) {
            colour = ARGB.scaleRGB(colour, light);
        }
        int argb = ARGB.color(Math.clamp((int) (a * near * 255), 0, 255), colour);
        if (film == null) {
            batch.add(cell, c, right, up, argb);
        } else {
            batch.add(film, lead + t * pace, c, right, up, argb);
        }
    }

    Vec3 at() {
        return new Vec3(x, y, z);
    }
}
