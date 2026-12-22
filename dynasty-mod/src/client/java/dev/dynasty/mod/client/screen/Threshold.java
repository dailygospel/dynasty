package dev.dynasty.mod.client.screen;

import dev.dynasty.mod.client.ui.Backdrop;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.Skin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

/** What is seen while the world opens: the land at dusk, how far things are, and something worth knowing. */
public final class Threshold {
    private static final int SAYINGS = 12;
    private static final long EACH = 6500;
    private static final int BAR = 220;

    private Threshold() {
    }

    /** Draws the background. */
    public static void back(GuiGraphicsExtractor g) {
        Backdrop.draw(g, g.guiWidth(), g.guiHeight());
        g.fillGradient(0, g.guiHeight() / 2, g.guiWidth(), g.guiHeight(), 0x00000000, 0xC0080506);
    }

    /**
     * Draws the rest.
     *
     * @param progress share of the world that is ready
     */
    public static void draw(GuiGraphicsExtractor g, float progress) {
        Font font = Minecraft.getInstance().font;
        int middle = g.guiWidth() / 2;
        int height = g.guiHeight();
        Backdrop.logo(g, middle, height / 10, Math.min(260, g.guiWidth() / 2));
        long now = Util.getMillis();
        float in = (now % EACH) / (float) EACH;
        int seen = (int) (255 * Math.clamp(Math.min(in * 9, (1 - in) * 9), 0, 1));
        if (seen > 8) {
            Component saying = Component.translatable("dynasty.saying." + now / EACH % SAYINGS);
            int y = height - 74;
            for (var line : Skin.lines(saying, Lettering.ITALIC, 300)) {
                g.text(font, line, middle - font.width(line) / 2, y, seen << 24 | 0xE8DCC0, true);
                y += Lettering.ITALIC.line() + 1;
            }
        }
        int x = middle - BAR / 2;
        int y = height - 34;
        Skin.sprite(g, "hud/trough", x, y, BAR, 7);
        int full = Math.round((BAR - 4) * Math.clamp(progress, 0, 1));
        g.fillGradient(x + 2, y + 2, x + 2 + full, y + 5, 0xFFF0D08A, 0xFFA8752A);
        Skin.centred(g, Lettering.CAPTION.key("dynasty.loading"), middle, y + 12, Skin.DIM, true);
    }
}
