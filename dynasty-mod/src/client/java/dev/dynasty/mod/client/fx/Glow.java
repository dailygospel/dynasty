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
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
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

    private record Key(boolean light, @Nullable OitStage stage) {
    }

    /** Light: brightens what is behind it. */
    public static final RenderType LIGHT = type("dynasty_light", true);
    /** Smoke and mist: covers what is behind it. */
    public static final RenderType MIST = type("dynasty_mist", false);

    /** Where the sheet is plain white, the middle of {@link Cell#STAR}: for shapes that need no picture. */
    public static final float PLAIN_U = 0.1875F;
    /** See {@link #PLAIN_U}. */
    public static final float PLAIN_V = 0.0625F;

    private Glow() {
    }

    private static RenderType type(String name, boolean light) {
        return RenderType.create(name, RenderSetup.builder(stage -> pipeline(new Key(light, stage)))
                .withTexture("Sampler0", DynastyMod.id("textures/fx/magic.png")).sortOnUpload().createRenderSetup());
    }

    private static RenderPipeline pipeline(Key key) {
        return ShaderPacks.known(key.light, RenderPipelines.dynamicPipeline(key, "dynasty_magic", k -> {
            RenderPipeline.Builder b = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
                    .withVertexShader(DynastyMod.id("core/magic"))
                    .withFragmentShader(DynastyMod.id("core/magic"))
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .withCull(false)
                    .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false));
            if (k.light) {
                b.withShaderDefine("HOT");
            }
            return RenderPipelines.finishDynamicPipeline(b, "dynasty_magic", true, k.stage,
                    plain -> plain.withColorTargetState(new ColorTargetState(k.light ? BlendFunction.LIGHTNING : BlendFunction.TRANSLUCENT)),
                    oit -> {
                        if (k.light) {
                            oit.withShaderDefine("OIT_ADDITIVE");
                        }
                    }, null, k.light ? "light" : "mist");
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
            if (argb >>> 24 == 0) {
                return;
            }
            if (count == colours.length) {
                at = Arrays.copyOf(at, at.length * 2);
                colours = Arrays.copyOf(colours, count * 2);
            }
            int i = count * 20;
            float inset = 0.5F / 512;
            float u0 = cell.u() + inset;
            float v0 = cell.v() + inset;
            float u1 = cell.u() + cell.side() - inset;
            float v1 = cell.v() + cell.side() - inset;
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
         * @param type {@link #LIGHT} or {@link #MIST}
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
            out.submitCustomGeometry(stack, type, (pose, buffer) -> draw(p, c, pose, buffer));
        }

        private static void draw(float[] p, int[] c, PoseStack.Pose pose, VertexConsumer buffer) {
            for (int q = 0; q < c.length; q++) {
                for (int i = q * 20; i < q * 20 + 20; i += 5) {
                    buffer.addVertex(pose, p[i], p[i + 1], p[i + 2]).setUv(p[i + 3], p[i + 4]).setColor(c[q]);
                }
            }
        }
    }
}
