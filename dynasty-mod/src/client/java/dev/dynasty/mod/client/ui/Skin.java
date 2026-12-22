package dev.dynasty.mod.client.ui;

import dev.dynasty.mod.DynastyMod;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;

/** Colours and sprites every DYNASTY screen shares. */
public final class Skin {
    /** Headings and accents. */
    public static final int GOLD = 0xFFD9B25F;
    /** Text on dark ground. */
    public static final int PARCHMENT = 0xFFE8DCC0;
    /** Quiet text on dark ground. */
    public static final int DIM = 0xFFA8946F;
    /** Text on parchment. */
    public static final int INK = 0xFF3A2A1C;

    private static final int BACK_TOP = 0xFF1B1410;
    private static final int BACK_BOTTOM = 0xFF3A2A1C;

    private Skin() {
    }

    /** The backdrop behind menus. */
    public static void backdrop(GuiGraphicsExtractor g, int width, int height) {
        g.fillGradient(0, 0, width, height, BACK_TOP, BACK_BOTTOM);
    }

    /** A sheet of parchment with a gilded edge. */
    public static void parchment(GuiGraphicsExtractor g, int x, int y, int width, int height) {
        sprite(g, "panel/parchment", x, y, width, height);
    }

    /** An iron frame, 4 pixels thick, drawn over whatever it holds. */
    public static void frame(GuiGraphicsExtractor g, int x, int y, int width, int height) {
        sprite(g, "panel/frame", x, y, width, height);
    }

    static void sprite(GuiGraphicsExtractor g, String name, int x, int y, int width, int height) {
        g.blitSprite(GuiPipeline.TEXTURED, Identifier.fromNamespaceAndPath(DynastyMod.MOD_ID, name), x, y, width, height);
    }
}
