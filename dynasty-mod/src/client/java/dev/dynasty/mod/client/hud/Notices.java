package dev.dynasty.mod.client.hud;

import dev.dynasty.mod.client.screen.TalkScreen;
import dev.dynasty.mod.client.sound.Chimes;
import dev.dynasty.mod.client.sound.Score;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.Skin;
import dev.dynasty.mod.net.Topics;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;

/** News at the right edge of the screen; the great ones, one at a time, across the top. */
public final class Notices {
    private static final Set<String> GREAT = Set.of("quest", "triumph", "level", "place", "perk", "crown");
    private static final Set<String> BAD = Set.of("lost", "slight", "disapprove", "honour_lost", "unmoved");
    private static final int MOST = 5;
    private static final float STAY = 110;
    private static final float GREAT_STAY = 84;

    private static final class Shown {
        private final Topics.Notice what;
        private final Component title;
        private final Component text;
        private float age;

        Shown(Topics.Notice what) {
            this.what = what;
            title = what.title().show();
            text = what.text().show();
        }
    }

    private static final List<Shown> SIDE = new ArrayList<>();
    private static final Deque<Shown> WAITING = new ArrayDeque<>();
    private static final Deque<Shown> BANNERS = new ArrayDeque<>();

    private Notices() {
    }

    /** @param n something to show */
    public static void add(Topics.Notice n) {
        Shown s = new Shown(n);
        if (GREAT.contains(n.icon())) {
            BANNERS.add(s);
        } else {
            WAITING.add(s);
            Chimes.notice(n.icon());
        }
    }

    /** Forgets everything. */
    public static void clear() {
        SIDE.clear();
        WAITING.clear();
        BANNERS.clear();
    }

    /** @return whether a great piece of news is on the screen */
    static boolean hasBanner() {
        return !BANNERS.isEmpty();
    }

    static void draw(GuiGraphicsExtractor g, float ticks) {
        banner(g, ticks);
        while (SIDE.size() < MOST && !WAITING.isEmpty()) {
            SIDE.add(WAITING.poll());
        }
        if (Orders.isOpen()) {
            // The wheel needs the room, and whoever turns it reads nothing.
            return;
        }
        // Above the panel of a conversation there is room for one at a time.
        boolean talking = Minecraft.getInstance().gui.screen() instanceof TalkScreen;
        int y = talking ? 21 : BattleHud.isOn() ? BattleHud.BELOW : 58;
        for (Shown s : talking && !SIDE.isEmpty() ? List.of(SIDE.getFirst()) : SIDE) {
            s.age += ticks;
            float in = smooth(s.age / 8);
            float out = smooth((STAY - s.age) / 14);
            float k = Math.min(in, out);
            boolean more = !s.text.getString().isEmpty();
            int h = more ? 26 : 17;
            if (k > 0.01F) {
                Component title = Lettering.BOLD.of(s.title);
                Component text = Lettering.SMALL.of(s.text);
                int w = Math.max(Skin.width(title), Skin.width(text)) + 30;
                int x = g.guiWidth() - Math.round((w + 6) * in);
                y = Hints.clear(g, g.guiWidth() - w - 32, y, h);
                int fade = ARGB.color((int) (255 * k), 0xFFFFFF);
                Skin.sprite(g, "panel/ribbon", x - 26, y, w + 32, h, fade);
                Skin.emblem(g, s.what.icon(), x, y + (h - 16) / 2, 16, fade);
                Skin.text(g, title, x + 20, y + 3, tint(BAD.contains(s.what.icon()) ? 0xFFE8907A : Skin.PARCHMENT, k));
                if (more) {
                    Skin.text(g, text, x + 20, y + 14, tint(Skin.DIM, k));
                }
            }
            y += Math.round((h + 3) * Math.min(1, out));
        }
        SIDE.removeIf(s -> s.age > STAY);
    }

    private static void banner(GuiGraphicsExtractor g, float ticks) {
        Shown s = BANNERS.peek();
        // Great news waits until people have finished speaking and the swords are down, unless the fight came later.
        if (s == null || Curtain.isShut() || Minecraft.getInstance().gui.screen() instanceof TalkScreen || s.age == 0 && Score.isFighting()) {
            return;
        }
        if (s.age == 0) {
            Chimes.notice(s.what.icon());
        }
        s.age += ticks;
        float k = Math.min(smooth(s.age / 12), smooth((GREAT_STAY - s.age) / 16));
        if (s.age > GREAT_STAY) {
            BANNERS.poll();
            return;
        }
        int mid = g.guiWidth() / 2;
        int y = g.guiHeight() / 5;
        int spread = Math.round(24 * (1 - smooth(s.age / 26)));
        Skin.sprite(g, "panel/banner", mid - 170, y - 16, 340, 58, ARGB.color((int) (255 * k), 0xFFFFFF));
        Skin.emblem(g, s.what.icon(), mid - 10, y - 18, 20, ARGB.color((int) (255 * k), 0xFFFFFF));
        Skin.centred(g, Lettering.TITLE.of(s.title), mid, y + 4, tint(Skin.GOLD, k), true);
        Skin.rule(g, mid - 90 - spread, y + 21, 180 + 2 * spread, tint(0xFFB08A44, k));
        Skin.centred(g, Lettering.ITALIC.of(s.text), mid, y + 25, tint(Skin.PARCHMENT, k), true);
    }

    static int tint(int argb, float k) {
        return ARGB.color(Math.clamp((int) ((argb >>> 24) * k), 4, 255), argb);
    }

    static float smooth(float t) {
        t = Math.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
