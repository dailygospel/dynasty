package dev.dynasty.mod.client.ui;

import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.client.prefs.Pref;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;

/** Colours, sprites and ways of writing every DYNASTY screen shares. */
public final class Skin {
    /** Headings and accents. */
    public static final int GOLD = 0xFFD9B25F;
    /** Text on dark ground. */
    public static final int PARCHMENT = 0xFFE8DCC0;
    /** Quiet text on dark ground. */
    public static final int DIM = 0xFFA8946F;
    /** Text on parchment. */
    public static final int INK = 0xFF3A2A1C;
    /** Quiet text on parchment. */
    public static final int FADED = 0xFF6A5236;
    /** Headings on parchment. */
    public static final int WAX = 0xFF8E1F1C;

    private Skin() {
    }

    /** @return what is good, on parchment */
    public static int good() {
        return Pref.COLOURS.isOn() ? 0xFF1D4F91 : 0xFF3F6B2A;
    }

    /** @return what is bad, on parchment */
    public static int bad() {
        return Pref.COLOURS.isOn() ? 0xFFA34A00 : WAX;
    }

    /** @return what is good, on dark ground */
    public static int fair() {
        return Pref.COLOURS.isOn() ? 0xFF8CC4F5 : 0xFF9CC98A;
    }

    /** @return what is bad, on dark ground */
    public static int foul() {
        return Pref.COLOURS.isOn() ? 0xFFF5A742 : 0xFFE8907A;
    }

    /** The backdrop behind menus. */
    public static void backdrop(GuiGraphicsExtractor g, int width, int height) {
        Backdrop.draw(g, width, height);
        g.fill(0, 0, width, height, 0x960E0808);
    }

    /** Dims the world behind a screen, more towards the edges. */
    public static void veil(GuiGraphicsExtractor g, int width, int height) {
        g.fill(0, 0, width, height, 0x8C120C08);
        sprite(g, "panel/vignette", 0, 0, width, height);
    }

    /** A sheet of parchment with a gilded edge. */
    public static void parchment(GuiGraphicsExtractor g, int x, int y, int width, int height) {
        g.fill(x + 3, y + 4, x + width + 3, y + height + 4, 0x60000000);
        sprite(g, "panel/parchment", x, y, width, height);
    }

    /** A dark oak board in an iron frame. */
    public static void board(GuiGraphicsExtractor g, int x, int y, int width, int height) {
        sprite(g, "panel/board", x, y, width, height);
    }

    /** An iron frame, 4 pixels thick, drawn over whatever it holds. */
    public static void frame(GuiGraphicsExtractor g, int x, int y, int width, int height) {
        sprite(g, "panel/frame", x, y, width, height);
    }

    /** A sunken place on parchment, for something that is chosen or pointed at. */
    public static void well(GuiGraphicsExtractor g, int x, int y, int width, int height, boolean chosen, boolean lit) {
        g.fill(x, y, x + width, y + height, chosen ? 0x50A8752A : lit ? 0x30A8752A : 0x14A8752A);
        g.outline(x, y, width, height, chosen ? 0xFFA8752A : lit ? 0xC0A8752A : 0x60A8752A);
    }

    /** A thin line that ends in points, with a diamond in the middle. */
    public static void rule(GuiGraphicsExtractor g, int x, int y, int width, int colour) {
        int clear = colour & 0xFFFFFF;
        int half = width / 2;
        for (int i = 0; i < 12; i++) {
            int a = i * width / 24;
            int c = ARGB.color((int) ((colour >>> 24) * (i + 1) / 12F), clear);
            g.fill(x + a, y, x + (i + 1) * width / 24, y + 1, c);
            g.fill(x + width - (i + 1) * width / 24, y, x + width - a, y + 1, c);
        }
        g.fill(x + half - 1, y - 1, x + half + 1, y + 2, colour);
        g.fill(x + half - 2, y, x + half + 2, y + 1, colour);
    }

    /** One of the engraved emblems from {@code tools/gen_icons.py}. */
    public static void emblem(GuiGraphicsExtractor g, String name, int x, int y, int size) {
        emblem(g, name, x, y, size, -1);
    }

    /**
     * One of the engraved emblems, tinted. A pixel of it is always whole pixels of the interface: it is drawn 12, 16 or 32 wide,
     * whichever comes closest, in the middle of the room it is given.
     */
    public static void emblem(GuiGraphicsExtractor g, String name, int x, int y, int size, int tint) {
        int whole = size < 14 ? 12 : size < 26 ? 16 : 32;
        int off = Math.floorDiv(size - whole, 2);
        g.blitSprite(GuiPipeline.TEXTURED, id((whole == 12 ? "emblem/12/" : "emblem/") + name), x + off, y + off, whole, whole, tint);
    }

    /** What lies behind words over the world. Whoever wants to read more easily has it dark. */
    public static void plate(GuiGraphicsExtractor g, int x, int y, int width, int height, int tint) {
        if (Pref.GROUND.isOn()) {
            g.fill(x + 1, y + 1, x + width - 1, y + height - 1, ARGB.color((tint >>> 24) * 225 / 255, 0x0C0807));
        }
        sprite(g, "hud/plate", x, y, width, height, tint);
    }

    /** Any sprite. */
    public static void sprite(GuiGraphicsExtractor g, String name, int x, int y, int width, int height) {
        g.blitSprite(GuiPipeline.TEXTURED, id(name), x, y, width, height);
    }

    /** Any sprite, tinted. */
    public static void sprite(GuiGraphicsExtractor g, String name, int x, int y, int width, int height, int tint) {
        g.blitSprite(GuiPipeline.TEXTURED, id(name), x, y, width, height, tint);
    }

    private static Identifier id(String name) {
        return Identifier.fromNamespaceAndPath(DynastyMod.MOD_ID, name);
    }

    // ---- writing

    private static Font font() {
        return Minecraft.getInstance().font;
    }

    /** Writes on parchment, without a shadow. */
    public static void ink(GuiGraphicsExtractor g, Component text, int x, int y, int colour) {
        g.text(font(), text, x, y, colour, false);
    }

    /** Writes on dark ground, with a shadow. */
    public static void text(GuiGraphicsExtractor g, Component text, int x, int y, int colour) {
        g.text(font(), text, x, y, colour, true);
    }

    /** Writes in the middle. */
    public static void centred(GuiGraphicsExtractor g, Component text, int x, int y, int colour, boolean shadow) {
        g.text(font(), text, x - font().width(text) / 2, y, colour, shadow);
    }

    /** Writes so that the text ends at a place. */
    public static void right(GuiGraphicsExtractor g, Component text, int x, int y, int colour, boolean shadow) {
        g.text(font(), text, x - font().width(text), y, colour, shadow);
    }

    /**
     * Writes a paragraph.
     *
     * @return where the next line would go
     */
    public static int paragraph(GuiGraphicsExtractor g, Component text, Lettering type, int x, int y, int width, int colour, boolean shadow) {
        for (FormattedCharSequence line : lines(text, type, width)) {
            g.text(font(), line, x, y, colour, shadow);
            y += type.line();
        }
        return y;
    }

    /** Breaks a paragraph into lines. */
    public static List<FormattedCharSequence> lines(Component text, Lettering type, int width) {
        return font().split(type.of(text), width);
    }

    /**
     * Makes a text fit on one line: in the first of several typefaces in which it does, or cut off in the last of them.
     *
     * @param text a text
     * @param width room for it
     * @param types typefaces, the finest first
     * @return the text as it can be written
     */
    public static Component fit(Component text, int width, Lettering... types) {
        for (Lettering type : types) {
            Component whole = type.of(text);
            if (width(whole) <= width) {
                return whole;
            }
        }
        Lettering last = types[types.length - 1];
        String part = text.getString();
        while (part.length() > 1 && width(last.plain(part + "\u2026")) > width) {
            part = part.substring(0, part.length() - 1).stripTrailing();
        }
        return last.plain(part + "\u2026");
    }

    /** Width of a text. */
    public static int width(Component text) {
        return font().width(text);
    }
}
