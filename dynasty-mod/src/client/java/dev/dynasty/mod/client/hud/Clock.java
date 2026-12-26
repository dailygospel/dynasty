package dev.dynasty.mod.client.hud;

import dev.dynasty.core.time.CampaignDate;
import dev.dynasty.mod.DynastyMod;
import dev.dynasty.mod.client.prefs.Pref;
import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.Skin;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

/** The star clock in the upper right corner: sun and moon, the time, the day of the season and the year. */
final class Clock {
    private static final Identifier DIALS = DynastyMod.id("textures/gui/star_clock.png");
    private static final int SIDE = 32;
    /** Dials in the picture, side by side and one below the other. */
    private static final int ACROSS = 12;
    private static final int DOWN = 8;

    private static final int EDGE = 6;
    private static final int GAP = 5;
    private static final int DAY = 24 * 60;
    /** A clock without a hand for the minutes only knows them roughly. */
    private static final int STEP = 10;

    /** Where it began and ended in the last frame. */
    private static int left = Integer.MAX_VALUE;
    private static int foot;

    private Clock() {
    }

    /** @return whether something of it is there */
    static boolean isTaken(int y0, int x1) {
        return x1 > left && y0 < foot;
    }

    /** @param room how much of it other things on the screen leave to be seen, 0 to 1 */
    static void draw(GuiGraphicsExtractor g, float room) {
        left = Integer.MAX_VALUE;
        foot = 0;
        if (!Pref.CLOCK.isOn()) {
            return;
        }
        int minute = Known.world().minute();
        CampaignDate date = CampaignDate.fromTick(Known.world().day() * CampaignDate.HOURS_PER_DAY);
        Component time = Lettering.CAPTION.of(time(minute));
        Component day = Lettering.SMALL.key("dynasty.clock.date", Component.translatable("dynasty.season." + date.season().name().toLowerCase(Locale.ROOT)), date.dayOfSeason());
        Component year = Lettering.SMALL.key("dynasty.clock.year", date.year());
        int x = g.guiWidth() - EDGE - SIDE;
        int wide = Math.max(Skin.width(time), Math.max(Skin.width(day), Skin.width(year)));
        int start = x - GAP - wide - EDGE;
        // What is written across the screen is as wide on both sides, and comes first.
        float shown = room * (1 - Notices.aside(g, g.guiWidth() - start));
        if (shown < 0.05F) {
            return;
        }
        left = start;
        foot = EDGE + SIDE + 4;
        if (Pref.GROUND.isOn()) {
            Skin.plate(g, left, 2, g.guiWidth() - left + 12, foot, ARGB.color((int) (255 * shown), 0xFFFFFF));
        }
        int dial = Math.floorMod(minute - DAY / 2 + DAY / (2 * ACROSS * DOWN), DAY) * ACROSS * DOWN / DAY;
        g.blit(GuiPipeline.TEXTURED, DIALS, x, EDGE, dial % ACROSS * SIDE, dial / ACROSS * SIDE, SIDE, SIDE, ACROSS * SIDE, DOWN * SIDE, ARGB.color((int) (255 * shown), 0xFFFFFF));
        Skin.right(g, time, x - GAP, EDGE + 1, Notices.tint(Skin.GOLD, shown), true);
        Skin.right(g, day, x - GAP, EDGE + 13, Notices.tint(Skin.PARCHMENT, shown), true);
        Skin.right(g, year, x - GAP, EDGE + 23, Notices.tint(Skin.DIM, shown), true);
    }

    private static Component time(int minute) {
        int hour = minute / 60;
        return Component.translatable(hour < 12 ? "dynasty.clock.am" : "dynasty.clock.pm", (hour + 11) % 12 + 1,
                String.format(Locale.ROOT, "%02d", minute % 60 / STEP * STEP));
    }
}
