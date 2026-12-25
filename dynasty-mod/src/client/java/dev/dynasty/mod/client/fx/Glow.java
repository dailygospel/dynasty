package dev.dynasty.mod.client.fx;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import dev.dynasty.mod.DynastyMod;
import java.util.Arrays;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** How light and smoke reach the screen: soft pictures from one sheet, added to what is behind them or laid over it. */
public final class Glow {
    /** Pictures on the sheet. */
    public enum Cell {
        GLOW, STAR, RING, EMBER, SHARD, SMOKE, CLOUD, STREAK, FLAME_1, FLAME_2, FLAME_3, FLAKE, DROP, WISP, MOTE, ARC,
        /** A circle of imperial signs. */
        SIGNS,
        /** A ring of force. */
        SURGE;

        private float u() {
            return this == SIGNS ? 0 : this == SURGE ? 0.5F : ordinal() % 8 / 8F;
        }

        private float v() {
            return ordinal() >= SIGNS.ordinal() ? 0.5F : ordinal() / 8 / 8F;
        }

        private float side() {
            return ordinal() >= SIGNS.ordinal() ? 0.5F : 0.125F;
        }
    }

    /** Pictures that move, filmed by tools/art/fluid.py. */
    public enum Film {
        /** A fireball: bursts, rolls up, goes out in smoke. */
        BURST(0, 32),
        /** A flame that burns for ever. */
        FLAME(32, 16),
        /** A cloud that unfolds. */
        CLOUD(48, 16);

        private final int first;
        private final int length;

        Film(int first, int length) {
            this.first = first;
            this.length = length;
        }

        /**
         * @param share how much of the film has passed, from 0 to 1; what burns for ever starts anew after 1
         * @return number of the picture on the sheet
         */
        int at(float share) {
            int i = (int) (share * length);
            return first + (this == FLAME ? Math.floorMod(i, length) : Math.clamp(i, 0, length - 1));
        }
    }

    private enum Kind { LIGHT, MIST, FIRE, VAPOUR }

    private record Key(Kind kind, @Nullable OitStage stage) {
    }

    /** Light: brightens what is behind it. */
    public static final RenderType LIGHT = type("dynasty_light", Kind.LIGHT, "magic");
    /** Smoke and mist: covers what is behind it. */
    public static final RenderType MIST = type("dynasty_mist", Kind.MIST, "magic");
    /** The air a blade has cut: light that is drawn out along its way. */
    public static final RenderType CUT = type("dynasty_cut", Kind.LIGHT, "cut");
    /** Burning gas: hides what is behind it, or it would bleach out before a bright sky. */
    public static final RenderType FIRE = type("dynasty_fire", Kind.FIRE, "flame");
    /** The same gas gone cold. */
    public static final RenderType VAPOUR = type("dynasty_vapour", Kind.VAPOUR, "flame");

    /** Blueprints: the outline of a block, drawn with light and thinly washed. */
    public static final RenderType PLAN = type("dynasty_plan", Kind.MIST, "plan");

    // A shader pack does not run our own shader, which turns heat into colours: these have their colours painted in.
    private static final RenderType PAINTED_FIRE = type("dynasty_painted_fire", Kind.FIRE, "flame_fire");
    private static final RenderType PAINTED_LEY = type("dynasty_painted_ley", Kind.FIRE, "flame_ley");
    private static final RenderType PAINTED_VAPOUR = type("dynasty_painted_vapour", Kind.VAPOUR, "flame_cold");

    // A pack also draws light far brighter, and reckons it as in nature: a faint haze would be a solid disc.
    private static final RenderType DIMMED_LIGHT = type("dynasty_dimmed_light", Kind.LIGHT, "magic_dimmed");
    private static final RenderType DIMMED_CUT = type("dynasty_dimmed_cut", Kind.LIGHT, "cut_dimmed");
    /** How bright the strongest light may be under a shader pack by night. By day the pack's eye narrows, and light needs all it has. */
    private static final double FULL = 0.88;
    /** How much of the sun reaches the onlooker, from 0 to 1. */
    private static float day;

    private Glow() {
    }

    /** @return what draws the cut of a blade right now */
    public static RenderType cut() {
        return ShaderPacks.inUse() ? DIMMED_CUT : CUT;
    }

    /** Looks once a picture how bright it is around the onlooker. */
    static void look(ClientLevel level, Vec3 eye) {
        day = Math.clamp(1 - level.getSkyDarken() / 11F, 0, 1) * level.getBrightness(LightLayer.SKY, BlockPos.containing(eye)) / 15F;
    }

    /**
     * The colour a light needs right now to look as faint as it is meant to.
     *
     * @param argb colour and strength
     * @return the same without a shader pack, darker with one
     */
    public static int dimmed(int argb) {
        if (!ShaderPacks.inUse()) {
            return argb;
        }
        double f = Mth.lerp(day, FULL * Math.pow((argb >>> 24) / 255.0, 0.3), 1);
        return argb & 0xFF000000 | (int) ((argb >> 16 & 255) * f) << 16 | (int) ((argb >> 8 & 255) * f) << 8 | (int) ((argb & 255) * f);
    }

    private static RenderType type(String name, Kind kind, String picture) {
        return RenderType.create(name, RenderSetup.builder(stage -> pipeline(new Key(kind, stage)))
                .withTexture("Sampler0", DynastyMod.id("textures/fx/" + picture + ".png")).sortOnUpload().createRenderSetup());
    }

    private static RenderPipeline pipeline(Key key) {
        return ShaderPacks.known(key.kind == Kind.LIGHT || key.kind == Kind.FIRE, RenderPipelines.dynamicPipeline(key, "dynasty_magic", k -> {
            RenderPipeline.Builder b = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
                    .withVertexShader(DynastyMod.id("core/magic"))
                    .withFragmentShader(DynastyMod.id("core/magic"))
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .withCull(false)
                    .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false));
            boolean light = k.kind == Kind.LIGHT;
            switch (k.kind) {
                case LIGHT -> b.withShaderDefine("HOT");
                case FIRE -> b.withShaderDefine("BURNING");
                case VAPOUR -> b.withShaderDefine("COLD");
                case MIST -> {
                }
            }
            return RenderPipelines.finishDynamicPipeline(b, "dynasty_magic", true, k.stage,
                    plain -> plain.withColorTargetState(new ColorTargetState(light ? BlendFunction.LIGHTNING : BlendFunction.TRANSLUCENT)),
                    oit -> {
                        if (light) {
                            oit.withShaderDefine("OIT_ADDITIVE");
                        }
                    }, null, k.kind.name().toLowerCase(java.util.Locale.ROOT));
        }));
    }

    /** Quads waiting to be drawn together. */
    public static final class Batch {
        private float[] at = new float[512 * 20];
        private int[] colours = new int[512];
        private int count;

        /** Forgets all quads. */
        public void clear() {
            count = 0;
        }

        /**
         * Adds a picture.
         *
         * @param cell picture
         * @param c its middle
         * @param right half its width
         * @param up half its height
         * @param argb colour and strength
         */
        public void add(Cell cell, Vector3f c, Vector3f right, Vector3f up, int argb) {
            add(cell.u(), cell.v(), cell.side(), 0.5F / 512, c, right, up, argb);
        }

        /**
         * Adds a picture of a film.
         *
         * @param film film
         * @param share how much of it has passed
         * @param c its middle
         * @param right half its width
         * @param up half its height
         * @param argb colour and strength
         */
        public void add(Film film, float share, Vector3f c, Vector3f right, Vector3f up, int argb) {
            int i = film.at(share);
            add(i % 8 / 8F, i / 8 / 8F, 0.125F, 0.5F / 1024, c, right, up, argb);
        }

        /**
         * Adds a whole picture, for sheets that hold only one.
         *
         * @param c its middle
         * @param right half its width
         * @param up half its height
         * @param argb colour and strength
         */
        public void whole(Vector3f c, Vector3f right, Vector3f up, int argb) {
            add(0, 0, 1, 0, c, right, up, argb);
        }

        private void add(float u, float v, float side, float inset, Vector3f c, Vector3f right, Vector3f up, int argb) {
            if (argb >>> 24 == 0) {
                return;
            }
            if (count == colours.length) {
                at = Arrays.copyOf(at, at.length * 2);
                colours = Arrays.copyOf(colours, count * 2);
            }
            int i = count * 20;
            float u0 = u + inset;
            float v0 = v + inset;
            float u1 = u + side - inset;
            float v1 = v + side - inset;
            i = corner(i, c, right, up, -1, 1, u0, v0);
            i = corner(i, c, right, up, -1, -1, u0, v1);
            i = corner(i, c, right, up, 1, -1, u1, v1);
            corner(i, c, right, up, 1, 1, u1, v0);
            colours[count++] = argb;
        }

        private int corner(int i, Vector3f c, Vector3f right, Vector3f up, int a, int b, float u, float v) {
            at[i] = c.x + right.x * a + up.x * b;
            at[i + 1] = c.y + right.y * a + up.y * b;
            at[i + 2] = c.z + right.z * a + up.z * b;
            at[i + 3] = u;
            at[i + 4] = v;
            return i + 5;
        }

        /**
         * Hands all quads over for drawing and starts anew.
         *
         * @param type one of the kinds above
         * @param stack where the quads are
         * @param out collector
         */
        public void submit(RenderType type, PoseStack stack, SubmitNodeCollector out) {
            if (count == 0) {
                return;
            }
            float[] p = Arrays.copyOf(at, count * 20);
            int[] c = Arrays.copyOf(colours, count);
            count = 0;
            if (type == FIRE && ShaderPacks.inUse()) {
                painted(PAINTED_FIRE, Hues.FIRE.body(), p, c, stack, out);
                painted(PAINTED_LEY, Hues.LEY.body(), p, c, stack, out);
                return;
            }
            if (type == LIGHT && ShaderPacks.inUse()) {
                for (int i = 0; i < c.length; i++) {
                    c[i] = dimmed(c[i]);
                }
                out.submitCustomGeometry(stack, DIMMED_LIGHT, (pose, buffer) -> draw(p, c, pose, buffer));
                return;
            }
            RenderType kind = type == VAPOUR && ShaderPacks.inUse() ? PAINTED_VAPOUR : type;
            out.submitCustomGeometry(stack, kind, (pose, buffer) -> draw(p, c, pose, buffer));
        }

        /** Hands over the flames that are closer to this colour, which their picture already has, than to the other one. */
        private static void painted(RenderType type, int body, float[] p, int[] c, PoseStack stack, SubmitNodeCollector out) {
            boolean blue = isBlue(body);
            int[] left = new int[c.length];
            boolean any = false;
            for (int i = 0; i < c.length; i++) {
                if (isBlue(c[i]) == blue) {
                    left[i] = c[i] & 0xFF000000 | share(c[i], body, 16) | share(c[i], body, 8) | share(c[i], body, 0);
                    any = true;
                }
            }
            if (any) {
                out.submitCustomGeometry(stack, type, (pose, buffer) -> draw(p, left, pose, buffer));
            }
        }

        private static boolean isBlue(int rgb) {
            return (rgb & 255) > (rgb >> 16 & 255);
        }

        /** What a colour channel has to be multiplied with to get from the painted colour to the wanted one. */
        private static int share(int wanted, int painted, int shift) {
            return Math.min(255, (wanted >> shift & 255) * 255 / Math.max(1, painted >> shift & 255)) << shift;
        }

        private static void draw(float[] p, int[] c, PoseStack.Pose pose, VertexConsumer buffer) {
            for (int q = 0; q < c.length; q++) {
                if (c[q] >>> 24 == 0) {
                    continue;
                }
                for (int i = q * 20; i < q * 20 + 20; i += 5) {
                    buffer.addVertex(pose, p[i], p[i + 1], p[i + 2]).setUv(p[i + 3], p[i + 4]).setColor(c[q]);
                }
            }
        }
    }
}
