package dev.dynasty.mod.client.hud;

import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.sound.Chimes;
import dev.dynasty.mod.client.ui.Coins;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.Skin;
import dev.dynasty.mod.net.Topics;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

/** How a battle stands, who listens to the player, and what came of it. */
public final class BattleHud {
    private static final int HALF = 118;
    private static final int CREST = 24;
    /** Below the compass and what it says. */
    private static final int TOP = 33;
    private static final int BAR = 7;
    /** Where there is room for other news while it is shown. */
    static final int BELOW = TOP + 54;
    /** Where the plate behind the bar ends. */
    static final int UNDER = TOP + 51;
    /** Under the bar: how much courage each side has left. */
    private static final int COURAGE = 3;
    private static final int BAD = 0xFFE8604A;
    private static final int PAGE_WIDTH = 300;
    private static final int PAGE_HEIGHT = 168;
    private static final float WAIT = 70;
    private static final float STAY = 340;
    private static final Map<String, Integer> COLOURS = Map.ofEntries(Map.entry("ostrane", 0xFFB23238), Map.entry("vaelmark", 0xFF4A779C), Map.entry("sarith", 0xFFDBA035),
            Map.entry("druhmar", 0xFF3F7D44), Map.entry("celestine", 0xFF7A4CA6), Map.entry("grael", 0xFFC2571F), Map.entry("ostrane_cadet", 0xFF3D6A9E), Map.entry("vaelmark_cadet", 0xFFB23238),
            Map.entry("sarith_cadet", 0xFF2F7F78), Map.entry("druhmar_cadet", 0xFF3D6A9E), Map.entry("celestine_cadet", 0xFFDAD4C8), Map.entry("grael_cadet", 0xFFC9B98F));

    private static Topics.Battle shown = Topics.Battle.NONE;
    private static float in;
    private static float balance = 0.5F;
    /** Courage of the player's side and of the other, as it is drawn. */
    private static final float[] HEART = {1, 1};
    private static float beat;
    private static Topics.Aftermath page;
    private static float age;
    /** Ticks for which the page has waited for other news to pass, and the longest it does. */
    private static float patience;
    private static final float PATIENCE = 400;

    private BattleHud() {
    }

    /** @param a how a battle ended, to be shown once the last blow has fallen */
    public static void show(Topics.Aftermath a) {
        page = a;
        age = 0;
        patience = 0;
    }

    /** Forgets everything. */
    public static void clear() {
        shown = Topics.Battle.NONE;
        in = 0;
        page = null;
        Coach.clear();
    }

    /** @return how much of the page about a battle's end is to be seen, 0 to 1 */
    static float read() {
        return page == null || age < WAIT ? 0 : Math.min(Notices.smooth((age - WAIT) / 12), Notices.smooth((WAIT + STAY - age) / 18));
    }

    /** @return where the page begins at its left */
    static int pageLeft(GuiGraphicsExtractor g) {
        return (g.guiWidth() - PAGE_WIDTH) / 2;
    }

    /** @return whether a battle has the player's attention, so that stories can wait */
    static boolean isOn() {
        return !Known.battle().stage().isEmpty();
    }

    /**
     * @param b a group
     * @return the emblem of what it fights with
     */
    static String emblem(Topics.Band b) {
        return switch (kind(b)) {
            case "bows" -> "archery";
            case "leaders" -> "crown";
            case "foot", "horse" -> b.name();
            default -> "company";
        };
    }

    /**
     * @param b a group
     * @return what it is called
     */
    static Component name(Topics.Band b) {
        return Component.translatable("dynasty.band." + kind(b));
    }

    private static String kind(Topics.Band b) {
        return b.name().startsWith("company") ? "company" : b.name();
    }

    /** @return how far to the right the player's own groups may reach without touching the bar */
    static int beside(GuiGraphicsExtractor g) {
        return g.guiWidth() / 2 - HALF - 8;
    }

    /**
     * Draws the state of the battle.
     *
     * @param y where the player's own groups may be listed
     * @return where there is room below them
     */
    static int draw(GuiGraphicsExtractor g, int y, float ticks) {
        Topics.Battle now = Known.battle();
        boolean on = !now.stage().isEmpty() && !now.stage().equals("over");
        if (on) {
            shown = now;
        }
        in = Math.clamp(in + (on ? 0.06F : -0.05F) * ticks, 0, 1);
        if (in <= 0 || shown.hosts().size() < 2) {
            HEART[0] = 1;
            HEART[1] = 1;
            return y;
        }
        float all = Notices.smooth(in);
        // The groups are above the wheel while it is open.
        float k = all * (1 - Orders.shown());
        Topics.Host ours = shown.hosts().get(shown.side());
        Topics.Host theirs = shown.hosts().get(1 - shown.side());
        int mid = g.guiWidth() / 2;
        int fade = ARGB.color((int) (255 * k), 0xFFFFFF);
        Component word = word(ours, theirs);
        Skin.sprite(g, "hud/plate", mid - HALF - 6, TOP - 6, 2 * HALF + 12, word != null ? 56 : 45, fade);
        balance = Mth.lerp(Math.min(1, 0.12F * ticks), balance, ours.left() / (float) Math.max(1, ours.left() + theirs.left()));
        int bar = TOP + 11;
        int from = mid - HALF + CREST + 3;
        int wide = 2 * (HALF - CREST - 3);
        int split = from + Math.round(wide * balance);
        g.fill(from - 2, bar - 2, from + wide + 2, bar + BAR + 2, Notices.tint(0xF0120C0A, k));
        half(g, from, split, bar, colour(ours.arms()), k);
        half(g, split, from + wide, bar, colour(theirs.arms()), k);
        g.fill(split - 1, bar - 2, split + 1, bar + BAR + 2, Notices.tint(0xFFF4E3B0, k));
        g.outline(from - 2, bar - 2, wide + 4, BAR + 4, Notices.tint(0xFF8A6A34, k));
        Skin.emblem(g, "crest_" + ours.arms(), mid - HALF - 1, TOP, CREST, fade);
        Skin.emblem(g, "crest_" + theirs.arms(), mid + HALF - CREST + 1, TOP, CREST, fade);
        Skin.text(g, fit(ours.title(), HALF - CREST - 8), from, TOP - 1, Notices.tint(Skin.PARCHMENT, k));
        Skin.right(g, fit(theirs.title(), HALF - CREST - 8), from + wide, TOP - 1, Notices.tint(Skin.PARCHMENT, k), true);
        beat += ticks;
        int under = bar + BAR + 4;
        courage(g, 0, ours, from, wide / 2 - 8, under, ticks, k);
        courage(g, 1, theirs, from + wide, wide / 2 - 8, under, ticks, k);
        Skin.emblem(g, "heart", mid - 5, under - 3, 9, fade);
        count(g, ours, from, under + COURAGE + 4, false, k);
        count(g, theirs, from + wide, under + COURAGE + 4, true, k);
        if (word != null) {
            Skin.centred(g, word, mid, under + COURAGE + 15, Notices.tint(!shown.stage().equals("forming") && ours.courage() <= Coach.LOW ? BAD : Skin.GOLD, k), true);
        }
        return bands(g, shown.bands(), y, all);
    }

    /** What matters most right now, in a few words; null if the bar says it all. */
    private static Component word(Topics.Host ours, Topics.Host theirs) {
        if (shown.stage().equals("forming")) {
            if (shown.horn()) {
                Component key = Component.literal("[").append(Keys.order()).append("]").withColor(Skin.PARCHMENT);
                return Lettering.SMALL.key("dynasty.battle.forming.horn", key);
            }
            if (shown.hours() >= 0) {
                String when = "dynasty.host." + (shown.hours() == 0 ? "soon" : shown.hours() == 1 ? "hour" : "hours");
                return Lettering.SMALL.key("dynasty.battle.forming.hours", Component.translatable(when, shown.hours()));
            }
            return Lettering.SMALL.key("dynasty.battle.forming");
        }
        if (ours.courage() <= Coach.LOW) {
            return Lettering.SMALL.key(ours.courage() == 0 ? "dynasty.battle.rout" : "dynasty.battle.waver");
        }
        return theirs.courage() > Coach.LOW ? null : Lettering.SMALL.key(theirs.courage() == 0 ? "dynasty.battle.rout_foe" : "dynasty.battle.waver_foe");
    }

    /** A strip that runs out from the middle of the bar to its end. */
    private static void courage(GuiGraphicsExtractor g, int which, Topics.Host h, int end, int wide, int y, float ticks, float k) {
        HEART[which] = Mth.lerp(Math.min(1, 0.1F * ticks), HEART[which], h.courage() / 100F);
        int left = which == 0 ? end : end - wide;
        g.fill(left - 1, y - 1, left + wide + 1, y + COURAGE + 1, Notices.tint(0xD0120C0A, k));
        int part = Math.round(wide * HEART[which]);
        boolean low = h.courage() <= Coach.LOW;
        // It beats faster than one would like.
        float pulse = low ? 0.5F + 0.5F * Mth.sin(beat * 0.45F) : 0;
        int colour = low ? ARGB.srgbLerp(pulse, BAD, 0xFFFFD9C0) : 0xFFE8C468;
        int from = which == 0 ? left : left + wide - part;
        g.fill(from, y, from + part, y + COURAGE, Notices.tint(colour, k));
    }

    private static void half(GuiGraphicsExtractor g, int from, int to, int y, int colour, float k) {
        if (to > from) {
            g.fill(from, y, to, y + BAR, Notices.tint(colour, k));
            g.fill(from, y, to, y + 2, Notices.tint(ARGB.srgbLerp(0.3F, colour, 0xFFFFFFFF), k));
            g.fill(from, y + BAR - 1, to, y + BAR, Notices.tint(ARGB.srgbLerp(0.35F, colour, 0xFF000000), k));
        }
    }

    private static int colour(String arms) {
        return COLOURS.getOrDefault(arms, 0xFF8A8078);
    }

    private static void count(GuiGraphicsExtractor g, Topics.Host h, int x, int y, boolean right, float k) {
        Component field = Lettering.BOLD.plain(Integer.toString(h.left() - h.reserve()));
        Component rest = h.reserve() > 0 ? Lettering.SMALL.key("dynasty.battle.behind", h.reserve()) : Component.empty();
        int wide = Skin.width(field) + 3;
        Skin.text(g, field, right ? x - Skin.width(field) : x, y, Notices.tint(Skin.PARCHMENT, k));
        Skin.text(g, rest, right ? x - wide - Skin.width(rest) : x + wide, y + 1, Notices.tint(Skin.DIM, k));
    }

    private static Component fit(String title, int width) {
        String s = title;
        int of = title.lastIndexOf(" of ");
        if (of > 0 && Skin.width(Lettering.SMALL.plain(s)) > width) {
            // The Realm of Lyonville is known as Lyonville where there is little room.
            s = title.substring(of + 4);
        }
        while (Skin.width(Lettering.SMALL.plain(s)) > width && s.length() > 4) {
            s = s.substring(0, s.length() - 2).stripTrailing() + "\u2026";
        }
        return Lettering.SMALL.plain(s);
    }

    /** Whoever listens to the player: how many they are, what they were told, and how they stand. */
    private static int bands(GuiGraphicsExtractor g, List<Topics.Band> bands, int y, float k) {
        int fade = ARGB.color((int) (255 * k), 0xFFFFFF);
        int widest = 0;
        for (Topics.Band b : bands) {
            widest = b.count() > 0 ? Math.max(widest, Skin.width(Lettering.SMALL.key("dynasty.band.does." + b.order()))) : widest;
        }
        // On a small screen the bar needs the room, and orders are only shown by their emblem.
        boolean told = 62 + widest + 20 < g.guiWidth() / 2 - HALF - 8;
        int wide = told ? 62 + widest + 20 : 85;
        for (Topics.Band b : bands) {
            Skin.sprite(g, "hud/plate", -4, y - 1, wide + 4, 18, ARGB.color((int) (190 * k), 0xFFFFFF));
            // Whoever is marked hears the next order.
            if (Orders.isMeant(b)) {
                g.fill(0, y - 1, 3, y + 17, Notices.tint(Skin.GOLD, k));
            }
            Skin.emblem(g, emblem(b), 8, y, 15, b.count() == 0 ? ARGB.color((int) (110 * k), 0x908070) : fade);
            Skin.text(g, Lettering.BOLD.plain(Integer.toString(b.count())), 26, y + 3, Notices.tint(b.count() == 0 ? Skin.DIM : Skin.PARCHMENT, k));
            if (b.count() > 0) {
                Skin.emblem(g, b.formation(), 45, y + 1, 13, fade);
                if (told) {
                    Skin.text(g, Lettering.SMALL.key("dynasty.band.does." + b.order()), 62, y + 4, Notices.tint(Skin.PARCHMENT, k));
                } else {
                    Skin.emblem(g, b.order(), 58, y + 1, 13, fade);
                }
                if (b.bows() && !b.fire()) {
                    Skin.emblem(g, "cease", wide - 15, y + 1, 13, fade);
                }
            }
            y += 19;
        }
        if (!bands.isEmpty()) {
            int x = 8 + Keys.cap(g, Keys.order(), 8, y) + 4;
            Skin.text(g, Lettering.SMALL.key("dynasty.battle.orders"), x, y + 2, Notices.tint(Skin.DIM, k));
            y += 20;
        }
        return y;
    }

    // ---- what came of it

    static void aftermath(GuiGraphicsExtractor g, float ticks) {
        if (page == null || page.hosts().size() < 2) {
            return;
        }
        float before = age;
        if (age + ticks >= WAIT && age < WAIT && (Notices.hasAny() || Hints.below() > 0) && patience < PATIENCE) {
            // One thing after the other; the news would lie on top of the page.
            patience += ticks;
            return;
        }
        age += ticks;
        if (age < WAIT) {
            return;
        }
        if (before < WAIT) {
            Chimes.notice(page.won() ? "triumph" : "lost");
        }
        float k = read();
        if (age > WAIT + STAY) {
            page = null;
            return;
        }
        var pose = g.pose();
        pose.pushMatrix();
        // It comes up from below and goes the same way.
        pose.translate(g.guiWidth() / 2F, g.guiHeight() / 2F - 8 + (1 - k) * (g.guiHeight() / 2F + PAGE_HEIGHT));
        int left = -PAGE_WIDTH / 2;
        int y = -PAGE_HEIGHT / 2;
        Skin.parchment(g, left, y, PAGE_WIDTH, PAGE_HEIGHT);
        Skin.emblem(g, page.won() ? "triumph" : "lost", -12, y - 12, 24);
        y += 14;
        Skin.centred(g, Lettering.TITLE.key(page.won() ? "dynasty.aftermath.won" : "dynasty.aftermath.lost"), 0, y, page.won() ? Skin.INK : Skin.WAX, false);
        y += 16;
        Skin.centred(g, Lettering.ITALIC.key("dynasty.aftermath.length", page.seconds() / 60, String.format(Locale.ROOT, "%02d", page.seconds() % 60)), 0, y, Skin.FADED, false);
        y += 14;
        Skin.rule(g, left + 16, y, PAGE_WIDTH - 32, 0xFFA8752A);
        y += 7;
        for (int i = 0; i < 2; i++) {
            Topics.Host h = page.hosts().get(i == 0 ? page.side() : 1 - page.side());
            int x = left + 16 + i * (PAGE_WIDTH / 2 - 8);
            Skin.emblem(g, "crest_" + h.arms(), x, y, CREST);
            Skin.ink(g, fit(h.title(), PAGE_WIDTH / 2 - 54), x + CREST + 5, y + 1, Skin.INK);
            Skin.ink(g, Lettering.BOLD.key("dynasty.aftermath.fallen", h.came() - h.left(), h.came()), x + CREST + 5, y + 12, h.came() - h.left() > h.came() / 2 ? Skin.WAX : Skin.INK);
        }
        y += CREST + 8;
        Skin.rule(g, left + 16, y, PAGE_WIDTH - 32, 0x80A8752A);
        y += 7;
        Skin.centred(g, Lettering.BODY.key(page.felled() == 1 ? "dynasty.aftermath.felled.one" : "dynasty.aftermath.felled", page.felled()), 0, y, Skin.INK, false);
        y += 12;
        if (page.ordered() > 0) {
            Skin.centred(g, Lettering.BODY.key(page.ordered() == 1 ? "dynasty.aftermath.ordered.one" : "dynasty.aftermath.ordered", page.ordered()), 0, y, Skin.INK, false);
        }
        y += 18;
        spoils(g, y);
        pose.popMatrix();
    }

    private static void spoils(GuiGraphicsExtractor g, int y) {
        record Gain(String icon, Component text) {
        }

        List<Gain> gains = new ArrayList<>();
        if (page.renown() != 0) {
            gains.add(new Gain("honour", Lettering.BOLD.key("dynasty.aftermath.renown", page.renown())));
        }
        if (page.influence() != 0) {
            gains.add(new Gain("influence", Lettering.BOLD.key("dynasty.aftermath.influence", page.influence())));
        }
        if (page.coin() > 0) {
            gains.add(new Gain("coin", Lettering.BOLD.of(Coins.of(page.coin()))));
        }
        int all = gains.stream().mapToInt(s -> 18 + Skin.width(s.text()) + 14).sum() - 14;
        int x = -all / 2;
        for (Gain s : gains) {
            Skin.emblem(g, s.icon(), x, y - 3, 15);
            Skin.ink(g, s.text(), x + 18, y, Skin.INK);
            x += 18 + Skin.width(s.text()) + 14;
        }
    }
}
