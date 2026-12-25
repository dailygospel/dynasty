package dev.dynasty.mod.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.dynasty.combat.Move;
import dev.dynasty.combat.Swing;
import dev.dynasty.combat.Weapon;
import dev.dynasty.combat.anim.Clip;
import dev.dynasty.combat.anim.Pose;
import dev.dynasty.mod.client.combat.Onlooker;
import dev.dynasty.mod.client.combat.Onlookers;
import dev.dynasty.mod.client.mount.Canter;
import dev.dynasty.mod.client.fx.Glow;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.mod.combat.Enchanted;
import dev.dynasty.mod.combat.WeaponItem;
import dev.dynasty.mod.entity.HumanoidNpc;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelSubmitContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** The gleam a blade leaves in the air, drawn along the very path the server strikes along. */
public final class Trail {
    /** Seconds the gleam lasts behind the blade. */
    private static final double TAIL = 0.17;
    /** The same behind an enchanted blade. */
    private static final double LONG = 0.27;
    private static final int STEPS = 20;
    private static final double AFTER = 0.08;

    private record Edge(Vector3f base, Vector3f tip) {
    }

    private interface Blade {
        Edge at(Pose pose);
    }

    private Trail() {
    }

    /** Draws the gleam of everybody but the player who sees through their own eyes. */
    public static void submit(LevelSubmitContext context) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) {
            return;
        }
        float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        Vec3 eye = context.levelState().cameraRenderState.pos;
        for (Onlooker o : Onlookers.all()) {
            if (o.body() == client.player && client.options.getCameraType().isFirstPerson() || o.move() == null || o.body().isInvisible()) {
                continue;
            }
            Weapon weapon = weapon(o);
            if (weapon == null) {
                continue;
            }
            Vec3 at = o.body().getPosition(partial).subtract(eye);
            double size = o.body() instanceof HumanoidNpc npc ? npc.role().size() : 1;
            var stand = new Swing.Stand(at.x, at.y, at.z, o.aimed(partial), o.body().getXRot(partial), size);
            Move move = o.move();
            Matrix4f seat = Canter.carry(o.body(), partial);
            draw(o, partial, Combat.content().rules().clips().get(move.id()), context.poseStack(), context.submitNodeCollector(), pose -> {
                Swing.Blade b = Swing.blade(pose.aim((float) stand.pitch()), move.hand(), weapon, stand);
                return new Edge(carried(seat, at, new Vector3f(b.base().lerp(b.tip(), 0.15))), carried(seat, at, new Vector3f(b.tip())));
            }, 0.85F);
        }
    }

    /** A rider's blade goes up and down with the horse. */
    private static Vector3f carried(Matrix4f seat, Vec3 at, Vector3f p) {
        return seat == null ? p : seat.transformPosition(p.sub((float) at.x, (float) at.y, (float) at.z)).add((float) at.x, (float) at.y, (float) at.z);
    }

    /** Draws the gleam of the player's own blade. The stack stands in the model's space, as for the arms. */
    static void ownBlade(Onlooker self, float partial, PoseStack stack, SubmitNodeCollector out) {
        Weapon weapon = weapon(self);
        Move move = self.move();
        if (move == null || weapon == null) {
            return;
        }
        draw(self, partial, Combat.content().firstPerson().get(move.id()), stack, out, pose -> {
            Matrix4f m = pose.transform(move.hand(), new Matrix4f());
            float px = (float) (16 / Swing.SCALE);
            return new Edge(model(m, (float) Mth.lerp(0.2, weapon.haft(), weapon.reach()) * px), model(m, (float) weapon.reach() * px));
        }, 0.6F);
    }

    private static Vector3f model(Matrix4f hand, float along) {
        Vector3f p = hand.transformPosition(new Vector3f(0, 0, along));
        return new Vector3f(p.x / 16, (24 - p.y) / 16, -p.z / 16);
    }

    private static Weapon weapon(Onlooker o) {
        return o.body().getMainHandItem().getItem() instanceof WeaponItem w ? w.weapon() : null;
    }

    private static void draw(Onlooker o, float partial, Clip clip, PoseStack stack, SubmitNodeCollector out, Blade blade, float strength) {
        Move move = o.move();
        double now = o.seconds(partial);
        var marks = Enchanted.blade(o.body());
        double tail = marks.isEmpty() ? TAIL : LONG;
        double from = Math.max(now - tail, move.activeStart() / (double) Move.TICKS - 0.03);
        double to = Math.min(now, move.activeEnd() / (double) Move.TICKS + 0.02);
        if (to <= from || now > to + AFTER) {
            return;
        }
        List<Edge> edges = new ArrayList<>();
        List<Float> glow = new ArrayList<>();
        for (int i = 0; i <= STEPS; i++) {
            double t = Mth.lerp(i / (double) STEPS, from, to);
            edges.add(blade.at(clip.sample(t, new Pose())));
            float fresh = (float) Math.clamp(1 - (now - t) / (tail + AFTER), 0, 1);
            glow.add(fresh * fresh * strength * (move.heavy() ? 1.5F : 1));
        }
        // An enchanted blade burns in the air in its own colour.
        int tint = !marks.isEmpty() ? deep(marks.getLast().enchantment().colour()) : move.heavy() ? 0xFFD9A0 : 0xDCE8FF;
        double head = Math.max(to - from, 1e-3) / tail;
        out.submitCustomGeometry(stack, Glow.CUT, (pose, buffer) -> {
            // Light only ever adds to what is behind it, so a colour has to be laid twice to hold its own against the sky.
            for (int k = 0; k < STEPS * (marks.isEmpty() ? 1 : 2); k++) {
                int i = k % STEPS;
                Edge a = edges.get(i);
                Edge b = edges.get(i + 1);
                float ga = glow.get(i);
                float gb = glow.get(i + 1);
                float ua = (float) (1 - head * (1 - i / (double) STEPS));
                float ub = (float) (1 - head * (1 - (i + 1) / (double) STEPS));
                vertex(buffer, pose, a.base, tint, ga, ua, 1);
                vertex(buffer, pose, b.base, tint, gb, ub, 1);
                vertex(buffer, pose, b.tip, tint, gb, ub, 0);
                vertex(buffer, pose, a.tip, tint, ga, ua, 0);
            }
        });
    }

    /** The same colour with less white in it. */
    private static int deep(int rgb) {
        int r = rgb >> 16 & 255;
        int g = rgb >> 8 & 255;
        int b = rgb & 255;
        return r * r / 255 << 16 | g * g / 255 << 8 | b * b / 255;
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, Vector3f p, int rgb, float alpha, float u, float v) {
        buffer.addVertex(pose, p.x, p.y, p.z).setUv(Math.clamp(u, 0.01F, 0.99F), Mth.lerp(v, 0.02F, 0.98F))
                .setColor(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, Math.clamp((int) (alpha * 255), 0, 255));
    }
}
