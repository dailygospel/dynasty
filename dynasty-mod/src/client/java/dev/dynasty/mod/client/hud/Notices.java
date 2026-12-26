package dev.dynasty.mod.client.hud;

import dev.dynasty.mod.client.prefs.Pref;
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
import net.minecraft.util.FormattedCharSequence;

/** News at the right edge of the screen; the great ones, one at a time, across the top. */
public final class Notices {
    private static final Set<String> GREAT = Set.of("quest", "triumph", "level", "place", "perk", "crown");
    private static final Set<String> BAD = Set.of("lost", "slight", "disapprove", "honour_lost", "unmoved", "wanted");
    private static final int MOST = 5;
    /** Longer news is written in several lines, so that it stays on its side of the screen. */
    private static final int WIDEST = 170;
    private static final float STAY = 110;
    private static final float GREAT_STAY = 84;
    private static final int BANNER_HEIGHT = 49;
    /** What the bars and the hotbar take at the lower edge. */
    private static final int FOOT = 44;
    /** The same while a great enemy's name and health stand above them. */
    private static final int GREAT_FOOT = 96;

    /** How much of a banner is to be seen, 0 to 1. */
    private static float unrolled;
    /** Where the news at the right edge began and ended in the last frame, and how far it reached in. */
    private static int sideTop;
    private static int sideFoot;
    private static int sideLeft;
    /** Where the banner begins at its left. */
    private static int bannerLeft;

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
        Minecraft.getInstance().getNarrator().saySystemQueued(Component.empty().append(s.title).append(". ").append(s.text));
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

    /** @return whether any news is on the screen or about to be */
    static boolean hasAny() {
        return hasBanner() || !SIDE.isEmpty() || !WAITING.isEmpty();
    }

    /**
     * @param edge how far something reaches from the left edge of the screen
     * @return how far it has to step aside for what is in the middle, 0 to 1
     */
    static float aside(GuiGraphicsExtractor g, int edge) {
        return Math.max(bannerLeft < edge ? unrolled : 0, BattleHud.pageLeft(g) < edge ? BattleHud.read() : 0);
    }

    /** @return whether news is written there, at the right edge of the screen */
    static boolean isTaken(int y0, int x1, int y1) {
        return x1 > sideLeft && y1 > sideTop && y0 < sideFoot;
    }

    static void draw(GuiGraphicsExtractor g, float ticks) {
        sideTop = 0;
        sideFoot = 0;
        sideLeft = g.guiWidth();
        boolean talking = Minecraft.getInstance().gui.screen() instanceof TalkScreen;
        if (!talking && BattleHud.read() > 0) {
            unrolled = 0;
            return;
        }
        banner(g, ticks);
        while (SIDE.size() < MOST && !WAITING.isEmpty()) {
            SIDE.add(WAITING.poll());
        }
        if (Orders.isOpen() || Wheel.isOpen()) {
            // The wheel needs the room, and whoever turns it reads nothing.
            return;
        }
        // Above the panel of a conversation there is room for one at a time.
        int y = talking ? 21 : Math.max(BattleHud.isOn() ? BattleHud.BELOW : 58, Hints.below());
        // Makes way for a banner.
        y += Math.round(Math.max(0, bannerTop(g) + BANNER_HEIGHT + 3 - y) * unrolled);
        for (Shown s : talking && !SIDE.isEmpty() ? List.of(SIDE.getFirst()) : SIDE) {
            boolean more = !s.text.getString().isEmpty();
            var lines = more ? Skin.lines(s.text, Lettering.SMALL, WIDEST) : List.<FormattedCharSequence>of();
            int h = 17 + (more ? 9 : 0) + 10 * Math.max(0, lines.size() - 1);
            if (y + h > g.guiHeight() - (Overlay.isGreatShown() ? GREAT_FOOT : FOOT) && s != SIDE.getFirst()) {
                // The rest waits until there is room above what lies in the player's hands.
                break;
            }
            s.age += ticks;
            float in = smooth(s.age / 8);
            float out = smooth((stay(STAY) - s.age) / 14);
            float k = Math.min(in, out);
            if (k > 0.01F) {
                Component title = Lettering.BOLD.of(s.title);
                var font = Minecraft.getInstance().font;
                int w = Math.max(Skin.width(title), lines.stream().mapToInt(font::width).max().orElse(0)) + 30;
                int x = g.guiWidth() - Math.round((w + 6) * in);
                int fade = ARGB.color((int) (255 * k), 0xFFFFFF);
                sideTop = sideFoot == 0 ? y : sideTop;
                sideFoot = y + h;
                sideLeft = Math.min(sideLeft, x - 5);
                Skin.plate(g, x - 5, y, w + 16, h, fade);
                Skin.emblem(g, s.what.icon(), x, y + (h - 16) / 2, 16, fade);
                Skin.text(g, title, x + 20, y + 3, tint(BAD.contains(s.what.icon()) ? Skin.foul() : Skin.PARCHMENT, k));
                for (int i = 0; i < lines.size(); i++) {
                    g.text(font, lines.get(i), x + 20, y + 14 + 10 * i, tint(Skin.DIM, k), true);
                }
            }
            y += Math.round((h + 3) * Math.min(1, out));
        }
        SIDE.removeIf(s -> s.age > stay(STAY));
    }

    private static void banner(GuiGraphicsExtractor g, float ticks) {
        unrolled = 0;
        Shown s = BANNERS.peek();
        // Great news waits until people have finished speaking and the swords are down, unless the fight came later.
        if (s == null || Curtain.isShut() || Minecraft.getInstance().gui.screen() instanceof TalkScreen || s.age == 0 && (Score.isFighting() || Hints.below() > 0)) {
            return;
        }
        if (s.age == 0) {
            Chimes.notice(s.what.icon());
        }
        s.age += ticks;
        float k = Math.min(smooth(s.age / 12), smooth((stay(GREAT_STAY) - s.age) / 16));
        if (s.age > stay(GREAT_STAY)) {
            BANNERS.poll();
            return;
        }
        unrolled = k;
        int mid = g.guiWidth() / 2;
        int y = bannerTop(g) + 9;
        int spread = Math.round(24 * (1 - smooth(s.age / 26)));
        int half = Math.max(114, Math.max(Skin.width(Lettering.TITLE.of(s.title)), Skin.width(Lettering.ITALIC.of(s.text))) / 2) + 12;
        bannerLeft = mid - half;
        Skin.plate(g, mid - half, y - 9, 2 * half, BANNER_HEIGHT, ARGB.color((int) (255 * k), 0xFFFFFF));
        Skin.emblem(g, s.what.icon(), mid - 10, y - 18, 20, ARGB.color((int) (255 * k), 0xFFFFFF));
        Skin.centred(g, Lettering.TITLE.of(s.title), mid, y + 4, tint(Skin.GOLD, k), true);
        Skin.rule(g, mid - 90 - spread, y + 21, 180 + 2 * spread, tint(0xFFB08A44, k));
        Skin.centred(g, Lettering.ITALIC.of(s.text), mid, y + 25, tint(Skin.PARCHMENT, k), true);
    }

    private static int bannerTop(GuiGraphicsExtractor g) {
        return g.guiHeight() / 5 - 9;
    }

    static int tint(int argb, float k) {
        return ARGB.color(Math.clamp((int) ((argb >>> 24) * k), 4, 255), argb);
    }

    /**
     * @param ticks how long something is meant to be read
     * @return how long this player wants to have for it
     */
    static float stay(float ticks) {
        return ticks * Pref.NEWS.share();
    }

    static float smooth(float t) {
        t = Math.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
