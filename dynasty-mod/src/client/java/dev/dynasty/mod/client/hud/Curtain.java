package dev.dynasty.mod.client.hud;

import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.screen.Vow;
import dev.dynasty.mod.client.sound.Chimes;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.Skin;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.ARGB;

/** Darkness between scenes: sleep, defeat, waking up and the first step into the world. */
public final class Curtain {
    private static float shut;
    private static float want;
    private static float pace = 0.05F;
    private static float hold;
    private static String words = "";
    private static float saved = -1;

    private Curtain() {
    }

    /** Opens it at once. */
    public static void clear() {
        shut = 0;
        want = 0;
        words = "";
        saved = -1;
        Vow.clear();
    }

    /** @return whether nothing of the world can be seen */
    public static boolean isShut() {
        return shut > 0.7F;
    }

    /** @param name what happens: dark, wake, rest, jail, served, freed, begin or saved */
    public static void scene(String name) {
        switch (name) {
            case "dark" -> close("dark", 0.09F, 46);
            case "rest", "dusk" -> close(name, 0.05F, 40);
            case "jail", "served", "freed" -> close(name, 0.05F, 44);
            case "wake" -> {
                hold = Math.min(hold, 14);
                pace = 0.028F;
            }
            case "begin" -> {
                shut = 1;
                close("begin", 1, 70);
                pace = 0.02F;
                Chimes.begin();
            }
            case "saved" -> saved = 0;
            case "oath" -> Vow.begin(Vow.Kind.OATH);
            case "crown" -> Vow.begin(Vow.Kind.CROWN);
            case "wedding" -> Vow.begin(Vow.Kind.WEDDING);
            default -> {
            }
        }
    }

    /** The hall shouts the name of a realm that did not exist this morning. */
    private static void acclaim(GuiGraphicsExtractor g, float k) {
        var realm = Known.throne();
        if (k <= 0.02F || realm.realm().isEmpty()) {
            return;
        }
        int mid = g.guiWidth() / 2;
        // Above the face of whoever one speaks to.
        int y = 54;
        Skin.emblem(g, "crest_" + realm.arms(), mid - 16, y - 46, 32, ARGB.color((int) (255 * k), 0xFFFFFF));
        Skin.centred(g, Lettering.CAPTION.key("dynasty.curtain.crown.over"), mid, y - 8, Notices.tint(Skin.PARCHMENT, k), true);
        Skin.centred(g, Lettering.TITLE.plain(realm.realm()), mid, y + 6, Notices.tint(Skin.GOLD, k), true);
        int half = Math.round(110 * k);
        Skin.rule(g, mid - half, y + 22, 2 * half, Notices.tint(0xFFB08A44, k));
        Skin.centred(g, Lettering.ITALIC.key("dynasty.curtain.crown.under"), mid, y + 30, Notices.tint(Skin.PARCHMENT, k), true);
    }

    private static void close(String say, float speed, float ticks) {
        want = 1;
        pace = speed;
        hold = ticks;
        words = say;
    }

    static void draw(GuiGraphicsExtractor g, float ticks) {
        if (want > 0 && shut >= 1) {
            hold -= ticks;
            if (hold <= 0) {
                want = 0;
                pace = Math.min(pace, 0.035F);
            }
        }
        shut = want > shut ? Math.min(want, shut + pace * ticks) : Math.max(want, shut - pace * ticks);
        if (shut > 0.003F) {
            float k = Notices.smooth(shut);
            g.fill(0, 0, g.guiWidth(), g.guiHeight(), ARGB.color((int) (255 * k), 0x080504));
            float say = Notices.smooth((shut - 0.55F) / 0.45F);
            if (say > 0.02F && !words.isEmpty()) {
                int mid = g.guiWidth() / 2;
                int y = g.guiHeight() / 2 - 14;
                if (words.equals("begin")) {
                    Skin.centred(g, Lettering.CAPTION.key("dynasty.curtain.begin.over"), mid, y - 20, Notices.tint(Skin.DIM, say), false);
                    Skin.centred(g, Lettering.TITLE.key("dynasty.curtain.begin"), mid, y - 4, Notices.tint(Skin.GOLD, say), false);
                    Skin.rule(g, mid - 100, y + 16, 200, Notices.tint(0xFFB08A44, say));
                    Skin.centred(g, Lettering.ITALIC.key("dynasty.curtain.begin.under"), mid, y + 24, Notices.tint(Skin.PARCHMENT, say), false);
                } else {
                    Skin.centred(g, Lettering.ITALIC.key("dynasty.curtain." + words), mid, y, Notices.tint(Skin.PARCHMENT, say), false);
                }
            }
        }
        float oath = Vow.age(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
        if (oath >= 0) {
            // Candle light from below, and dusk at the edges.
            float k = Math.min(Notices.smooth(oath / Vow.BLADE), Notices.smooth((Vow.LENGTH - oath) / 50));
            int w = g.guiWidth();
            int h = g.guiHeight();
            g.fillGradient(0, h / 2, w, h, 0x00F0B860, ARGB.color((int) (92 * k), 0xF0B860));
            g.fillGradient(0, 0, w, h / 3, ARGB.color((int) (150 * k), 0x1A0E06), 0x001A0E06);
            // The moment the hall answers, everything is a little brighter.
            float bright = oath < Vow.ANSWER ? Notices.smooth((oath - Vow.ANSWER + 8) / 8) : Notices.smooth((Vow.ANSWER + 34 - oath) / 34);
            g.fill(0, 0, w, h, ARGB.color((int) (44 * bright), 0xFFE9B0));
            if (Vow.kind() == Vow.Kind.CROWN) {
                acclaim(g, Math.min(Notices.smooth((oath - Vow.ANSWER) / 14), Notices.smooth((Vow.SILENCE + 4 - oath) / 16)));
            }
        }
        if (saved >= 0) {
            saved += ticks;
            float k = Math.min(Notices.smooth(saved / 8), Notices.smooth((60 - saved) / 20));
            if (saved > 60) {
                saved = -1;
            } else if (k > 0.02F) {
                Skin.right(g, Lettering.SMALL.key("dynasty.hud.saved"), g.guiWidth() - 8, g.guiHeight() - 14, Notices.tint(Skin.DIM, k), true);
            }
        }
    }
}
