package dev.dynasty.mod.client.ui;

import dev.dynasty.mod.DynastyMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;

/** Dusk over the Ostrane, painted by {@code tools/art/title.py}: layers that drift apart, mist, and sparks on the wind. */
public final class Backdrop {
    private static final String[] LAYERS = {"sky", "far", "mid", "near", "front"};
    private static final float[] DEPTH = {0.10F, 0.22F, 0.42F, 0.72F, 1.0F};
    private static final int WIDE = 512;
    private static final int TALL = 288;
    /** How much larger than the screen the picture is, so that its layers have room to move. */
    private static final float ROOM = 1.045F;
    private static final int SPARKS = 46;

    private Backdrop() {
    }

    private static Identifier picture(String name) {
        return DynastyMod.id("textures/gui/title/" + name + ".png");
    }

    /** @return how large a pixel of a picture is drawn, in pixels of the interface: always a whole number of the window's own, so that all are alike */
    private static float texel(float wanted, boolean atLeast) {
        int scale = Minecraft.getInstance().getWindow().getGuiScale();
        return Math.max(1, atLeast ? Mth.ceil(wanted * scale) : Mth.floor(wanted * scale)) / (float) scale;
    }

    private static float snap(float at) {
        int scale = Minecraft.getInstance().getWindow().getGuiScale();
        return Math.round(at * scale) / (float) scale;
    }

    /** Fills the screen with the landscape. */
    public static void draw(GuiGraphicsExtractor g, int width, int height) {
        float time = (Util.getMillis() % 3_600_000L) / 1000F;
        float texel = texel(Math.max(width * ROOM / WIDE, height * ROOM / TALL), true);
        float w = WIDE * texel;
        float h = TALL * texel;
        float sway = Mth.sin(time * 0.055F);
        float rise = Mth.sin(time * 0.041F + 1);
        for (int i = 0; i < LAYERS.length; i++) {
            float spare = w - w / ROOM;
            float dx = snap((width - w) / 2 + sway * spare * 0.48F * DEPTH[i]);
            float dy = snap((height - h) / 2 + rise * (h - h / ROOM) * 0.22F * DEPTH[i] + (h - h / ROOM) * 0.2F);
            var pose = g.pose();
            pose.pushMatrix();
            pose.translate(dx, dy);
            pose.scale(texel);
            g.blit(GuiPipeline.TEXTURED, picture(LAYERS[i]), 0, 0, 0, 0, WIDE, TALL, WIDE, TALL);
            pose.popMatrix();
        }
        sparks(g, width, height, time, texel);
        Skin.sprite(g, "panel/vignette", 0, 0, width, height);
    }

    /** Sparks from a fire somewhere below the picture. */
    private static void sparks(GuiGraphicsExtractor g, int width, int height, float time, float texel) {
        var pose = g.pose();
        for (int i = 0; i < SPARKS; i++) {
            float a = Mth.frac(i * 0.618034F);
            float b = Mth.frac(i * 0.754877F);
            float life = 9 + 8 * b;
            float t = Mth.frac(time / life + a);
            float x = Mth.frac(b + 0.10F * t + 0.012F * Mth.sin(time * (0.7F + a) + i * 2)) * width;
            float y = height * (1.04F - (0.35F + 0.5F * a) * t);
            float glow = Mth.sin(t * Mth.PI) * (0.55F + 0.45F * Mth.sin(time * (3 + 4 * b) + i));
            if (glow > 0.02F) {
                pose.pushMatrix();
                pose.translate(snap(x), snap(y));
                pose.scale(texel);
                // Brighter in four steps, and one pixel of the picture in size; the nearest have a glow around them.
                int step = Mth.ceil(glow * 4);
                if (b > 0.6F) {
                    g.fill(-1, 0, 2, 1, ARGB.color(22 * step, 0xFF8A3C));
                    g.fill(0, -1, 1, 2, ARGB.color(22 * step, 0xFF8A3C));
                }
                g.fill(0, 0, 1, 1, ARGB.color(Math.min(255, 64 * step), 0xFFCB7A));
                pose.popMatrix();
            }
        }
    }

    /** The name of the game in chiselled gold. */
    public static void logo(GuiGraphicsExtractor g, int middle, int top, int width) {
        var pose = g.pose();
        pose.pushMatrix();
        float texel = texel(width / 320F, false);
        pose.translate(snap(middle - 160 * texel), snap(top));
        pose.scale(texel);
        g.blit(GuiPipeline.TEXTURED, picture("logo"), 0, 0, 0, 0, 320, 80, 320, 80);
        pose.popMatrix();
    }
}
