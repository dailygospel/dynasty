package dev.dynasty.mod.client.hud;

import dev.dynasty.mod.client.prefs.Pref;
import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.saga.Lore;
import dev.dynasty.mod.client.sound.Chimes;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.Skin;
import dev.dynasty.mod.net.Topics;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;

/**
 * An old hand who stands beside a player in their first battles. Tells them one thing at a time, when it matters: what the
 * bar shows, how orders are given, how it begins. Whatever can be tried goes away as soon as the player has done it; the
 * rest stays for as long as it takes to read. Nothing is told twice.
 */
final class Coach {
    /**
     * @param id key of the lesson
     * @param icon emblem beside its heading
     * @param fits when it matters
     * @param deed whether it is learned by doing it
     */
    private record Lesson(String id, String icon, Predicate<Topics.Battle> fits, boolean deed) {
    }

    /** Ticks to read something in, and ticks after which one stops asking for a deed. */
    private static final float READ = 220;
    private static final float ASK = 700;
    /** Ticks for which a lesson stays once it is learned. */
    private static final float DONE = 26;
    private static final float QUIET = 30;
    /** Below this much courage, in percent, a side is close to running. */
    static final int LOW = 35;
    private static final int LEAST_WIDTH = 124;
    private static final int MOST_WIDTH = 172;
    private static final int EDGE = 12;

    /** What cannot wait comes first. */
    private static final List<Lesson> ALL = List.of(
            new Lesson("waver", "heart", b -> fighting(b) && b.hosts().get(b.side()).courage() <= LOW, false),
            new Lesson("foe", "battle_foe", b -> fighting(b) && b.hosts().get(1 - b.side()).courage() <= LOW, false),
            new Lesson("send", "charge", b -> fighting(b) && b.bands().stream().anyMatch(o -> o.count() > 0 && o.order().equals("hold")), true),
            new Lesson("alone", "shield", b -> fighting(b) && b.bands().isEmpty(), false),
            new Lesson("bar", "battle", b -> true, false),
            new Lesson("wheel", "company", b -> !b.bands().isEmpty(), true),
            new Lesson("ground", "hold", b -> !b.bands().isEmpty(), true),
            new Lesson("whom", "foot", b -> b.bands().size() > 1, true),
            new Lesson("arms", "wall", b -> !b.bands().isEmpty(), false),
            new Lesson("horn", "horn", b -> forming(b) && b.horn(), true),
            new Lesson("marshal", "horn", b -> forming(b) && !b.horn() && b.hours() >= 0, false));

    private static Lesson now;
    private static float age;
    /** Ticks since it was learned; below 0 while it is not. */
    private static float learned = -1;
    /** Whether the player has just done what they were told. */
    private static boolean did;
    private static float quiet = QUIET;

    private Coach() {
    }

    private static boolean forming(Topics.Battle b) {
        return b.stage().equals("forming");
    }

    private static boolean fighting(Topics.Battle b) {
        return b.stage().equals("fighting");
    }

    /** Forgets what was being said, not what was learned. */
    static void clear() {
        now = null;
        quiet = QUIET;
    }

    /**
     * The player has given an order.
     *
     * @param order which
     * @param some whether it was meant for one group only
     */
    static void heard(String order, boolean some) {
        if (order.equals("hold")) {
            learn("ground");
        }
        if (order.equals("charge") || order.equals("delegate")) {
            learn("send");
        }
        if (order.equals("horn")) {
            learn("horn");
        }
        if (some) {
            learn("whom");
        }
        learn("wheel");
    }

    private static void learn(String id) {
        if (now != null && now.id.equals(id) && learned < 0) {
            learned = 0;
            did = true;
            Chimes.notice("done");
        }
        // Nobody has to be told what they have found out by themselves.
        Hints.learn("battle." + id);
    }

    /**
     * Draws the lesson, if there is one.
     *
     * @param y where there is room for it at the left edge
     */
    static void draw(GuiGraphicsExtractor g, int y, float ticks) {
        Topics.Battle b = Known.battle();
        boolean on = b.hosts().size() > 1 && (forming(b) || fighting(b));
        if (now == null) {
            quiet -= on ? ticks : 0;
            if (!on || quiet > 0 || !Pref.HINTS.isOn()) {
                return;
            }
            now = ALL.stream().filter(l -> !Hints.knows("battle." + l.id) && l.fits.test(b)).findFirst().orElse(null);
            age = 0;
            learned = -1;
            did = false;
            quiet = QUIET;
            if (now == null) {
                return;
            }
            Chimes.page();
            Lore.latest(Lore.BATTLES);
        }
        age += ticks;
        if (learned >= 0) {
            learned += ticks;
        } else if (age > (now.deed ? ASK : Notices.stay(READ))) {
            learned = DONE;
            Hints.learn("battle." + now.id);
        } else if (!on || now.deed && !now.fits.test(b)) {
            // It matters no more. There will be other battles.
            learned = DONE;
        }
        float k = Math.min(Notices.smooth(age / 9), 1 - Notices.smooth((learned - DONE) / 9));
        if (learned > DONE + 9) {
            now = null;
            return;
        }
        card(g, y, k);
    }

    private static void card(GuiGraphicsExtractor g, int top, float k) {
        int width = Math.clamp((int) (g.guiWidth() * 0.34), LEAST_WIDTH, MOST_WIDTH);
        if (!Known.battle().bands().isEmpty()) {
            // What it says about the wheel has to be readable beside the open wheel.
            width = Math.min(width, g.guiWidth() / 2 - Orders.reach(g) - 10);
        }
        Component key = Component.literal("[").append(Keys.order()).append("]").withColor(Skin.WAX);
        List<FormattedCharSequence> lines = Skin.lines(Component.translatable("dynasty.coach." + now.id + ".text", key), Lettering.BODY, width - 2 * EDGE);
        List<FormattedCharSequence> heading = Skin.lines(Component.translatable("dynasty.coach." + now.id), Lettering.BOLD, width - 2 * EDGE - 21);
        int height = 36 + lines.size() * Lettering.BODY.line() + 8;
        // Under the player's groups, or on the other side if they take up all the room there.
        boolean left = top + height + 6 < g.guiHeight();
        int x = left ? Math.round(6 - (1 - k) * (width + 12)) : Math.round(g.guiWidth() - width - 6 + (1 - k) * (width + 12));
        int y = left ? top : Math.max(BattleHud.UNDER, g.guiHeight() - height - 64);
        Skin.parchment(g, x, y, width, height);
        Skin.emblem(g, did ? "done" : now.icon, x + EDGE - 2, y + 9, 18);
        for (int i = 0; i < heading.size(); i++) {
            g.text(Minecraft.getInstance().font, heading.get(i), x + EDGE + 21, y + 14 - 5 * (heading.size() - 1) + i * Lettering.BOLD.line(), Skin.WAX, false);
        }
        Skin.rule(g, x + EDGE, y + 30, width - 2 * EDGE, 0xC0A8752A);
        int at = y + 36;
        for (FormattedCharSequence line : lines) {
            g.text(Minecraft.getInstance().font, line, x + EDGE, at, Skin.INK, false);
            at += Lettering.BODY.line();
        }
        if (!now.deed) {
            int all = width - 2 * EDGE;
            int rest = Math.round(all * Math.clamp(1 - age / Notices.stay(READ), 0F, 1F));
            g.fill(x + EDGE, at + 1, x + EDGE + rest, at + 2, ARGB.color(150, 0xA8752A));
        }
    }
}
