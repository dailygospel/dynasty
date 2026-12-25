package dev.dynasty.mod.client.screen;

import dev.dynasty.mod.client.holding.HoldingScreen;
import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.sound.Chimes;
import dev.dynasty.mod.client.ui.Area;
import dev.dynasty.mod.client.ui.Coins;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.Skin;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.net.Wish;
import dev.dynasty.rpg.standing.Standing;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** The page of the book on the player's own crown: envoys who wait, laws the lords argue about, and the lords themselves. */
final class Throne {
    private static final int GOOD = 0xFF8FBF6A;
    private static final int BAD = 0xFFD9705F;
    /** What it takes to make somebody noble. */
    private static final int RAISING = 60;
    private static final int ENVOY = 26;
    private static final int SIGN = 15;

    /** Whether the right half shows the lords instead of the laws. */
    private boolean lords;
    /** Which of the places one could give away is on the table. */
    private int gift;
    private int from;
    private int left;
    private int top;
    private int wide;
    private int tall;

    private int half() {
        return wide * 2 / 5 - 18;
    }

    private int right() {
        return left + 14 + half() + 16;
    }

    private int rightWide() {
        return wide - half() - 42;
    }

    private int envoysAt() {
        return top + 42 + 3 * 16 + (Known.throne().spouse().isEmpty() ? 0 : 14) + 38;
    }

    List<AbstractWidget> place(int newLeft, int newTop, int newWide, int newTall, Runnable again) {
        left = newLeft;
        top = newTop;
        wide = newWide;
        tall = newTall;
        Topics.Throne t = Known.throne();
        List<AbstractWidget> out = new ArrayList<>();
        int x = left + 14;
        int w = half();
        // The coffers.
        Area take = new Area(x + w - 48, envoysAt() - 38, 44, 15, Component.translatable("dynasty.throne.take"), (g, a, lit) -> word(g, a, "dynasty.throne.take", lit),
                () -> Known.wish(Wish.Kind.THRONE, "coffers", 0));
        take.active = t.coffers() > 0;
        out.add(take);
        int y = envoysAt();
        for (Topics.Guest e : t.envoys()) {
            if (y + ENVOY > top + tall - 6) {
                break;
            }
            for (boolean yes : new boolean[] {true, false}) {
                Area a = new Area(x + w - (yes ? 38 : 20), y + 5, SIGN, SIGN, Component.translatable(yes ? "dynasty.throne.accept" : "dynasty.throne.refuse"), (g, area, lit) -> sign(g, area, yes ? "accept" : "refuse", lit),
                        () -> Known.wish(Wish.Kind.THRONE, "envoy " + e.from() + " " + e.what() + (yes ? " yes" : " no"), 0));
                a.setTooltip(Tooltip.create(Lettering.BODY.key(yes ? "dynasty.throne.accept" : "dynasty.throne.refuse")));
                out.add(a);
            }
            y += ENVOY + 2;
        }
        int each = (rightWide() - 4) / 2;
        for (boolean l : new boolean[] {false, true}) {
            out.add(new Area(right() + (l ? each + 4 : 0), top + 10, each, 15, Component.translatable(l ? "dynasty.throne.lords" : "dynasty.throne.laws"), (g, a, lit) -> {
                Skin.well(g, a.getX(), a.getY(), a.getWidth(), a.getHeight(), l == lords, lit);
                Component name = Lettering.CAPTION.of(a.getMessage());
                Skin.ink(g, name, a.getX() + (a.getWidth() - Skin.width(name)) / 2, a.getY() + 4, l == lords ? Skin.WAX : Skin.FADED);
            }, () -> {
                lords = l;
                again.run();
            }));
        }
        if (lords) {
            lords(out, t, again);
        } else {
            laws(out, t);
        }
        return out;
    }

    // ---- laws

    private int step(Topics.Throne t) {
        return Math.min(50, (tall - 36) / Math.max(1, t.laws().size()));
    }

    private void laws(List<AbstractWidget> out, Topics.Throne t) {
        int influence = Known.saga().standing().influence();
        int each = (rightWide() - 4) / 2;
        int y = top + 30;
        for (Map.Entry<String, List<Topics.Bill>> s : t.laws().entrySet()) {
            int x = right();
            for (Topics.Bill b : s.getValue()) {
                boolean dear = influence < b.cost();
                Area a = new Area(x, y + 11, each, step(t) - 14, Component.translatable("dynasty.law." + b.id()), (g, area, lit) -> bill(g, area, b, dear, lit),
                        () -> Known.wish(Wish.Kind.THRONE, "law " + s.getKey() + " " + (b.on() ? "-" : b.id()), 0));
                a.active = !dear;
                a.setTooltip(Tooltip.create(debate(b, dear)));
                out.add(a);
                x += each + 4;
            }
            y += step(t);
        }
    }

    private static void bill(GuiGraphicsExtractor g, Area a, Topics.Bill b, boolean dear, boolean lit) {
        int x = a.getX();
        int y = a.getY();
        int h = a.getHeight();
        Skin.well(g, x, y, a.getWidth(), h, b.on(), lit);
        Skin.emblem(g, "law_" + b.id(), x + 3, y + (h - 16) / 2, 16, b.on() || !dear ? -1 : 0x90FFFFFF);
        int w = a.getWidth() - 26;
        Skin.ink(g, Skin.fit(a.getMessage(), w, Lettering.BOLD, Lettering.SMALL), x + 22, y + h / 2 - 9, b.on() || !dear ? Skin.INK : 0xFF9A8768);
        if (b.on()) {
            Skin.ink(g, Skin.fit(Component.translatable("dynasty.throne.law.on"), w, Lettering.SMALL), x + 22, y + h / 2 + 2, Skin.MOSS);
        } else {
            Skin.emblem(g, "influence", x + 21, y + h / 2, 12, dear ? 0x90FFFFFF : -1);
            Skin.ink(g, Lettering.SMALL.plain(Integer.toString(b.cost())), x + 35, y + h / 2 + 2, dear || !b.carried() ? Skin.WAX : Skin.MOSS);
        }
    }

    /** What a law changes, and who is for it. */
    private static Component debate(Topics.Bill b, boolean dear) {
        MutableComponent out = Component.empty().append(Component.translatable("dynasty.law." + b.id()).withColor(Skin.GOLD)).append("\n").append(Component.translatable("dynasty.law." + b.id() + ".text"));
        String before = "\n\n";
        for (Map.Entry<String, Double> e : b.boons().entrySet()) {
            out.append(before).append(HoldingScreen.effect(e.getKey(), e.getValue()).copy().withColor(e.getValue() > 0 ? GOOD : BAD));
            before = ", ";
        }
        out.append("\n\n").append(Component.translatable(b.on() ? "dynasty.throne.law.repeal" : "dynasty.throne.law.make", b.cost()).withColor(Skin.GOLD));
        if (b.voices().isEmpty()) {
            return Lettering.BODY.of(out);
        }
        for (boolean aye : new boolean[] {true, false}) {
            List<String> who = b.voices().stream().filter(v -> v.aye() == aye).map(Topics.Voice::name).toList();
            if (!who.isEmpty()) {
                out.append("\n").append(Component.translatable(aye ? "dynasty.throne.ayes" : "dynasty.throne.nays", names(who)).withColor(aye ? GOOD : BAD));
            }
        }
        out.append("\n").append(Component.translatable(dear ? "dynasty.crowns.dear" : b.carried() ? "dynasty.throne.carried" : "dynasty.throne.overrule"));
        return Lettering.BODY.of(out);
    }

    /** The first few of many. */
    private static Component names(List<String> who) {
        Component few = Component.literal(String.join(", ", who.subList(0, Math.min(3, who.size()))));
        return who.size() <= 3 ? few : Component.translatable("dynasty.throne.more", few, who.size() - 3);
    }

    // ---- lords

    private int rows() {
        return (tall - 30 - 30) / 28;
    }

    private void lords(List<AbstractWidget> out, Topics.Throne t, Runnable again) {
        int x = right();
        int w = rightWide();
        gift = t.gifts().isEmpty() ? 0 : Math.floorMod(gift, t.gifts().size());
        from = Math.clamp(from, 0, Math.max(0, t.vassals().size() - rows()));
        Topics.Land land = t.gifts().isEmpty() ? null : t.gifts().get(gift);
        int y = top + 30;
        for (Topics.Vassal v : t.vassals().subList(from, Math.min(t.vassals().size(), from + rows()))) {
            Area row = new Area(x, y, land == null ? w : w - 46, 26, Component.literal(v.lord()), (g, a, lit) -> vassal(g, a, v, lit), () -> { });
            row.setTooltip(Tooltip.create(Lettering.BODY.key("dynasty.throne.vassal.tip", v.lord(), v.name(), v.opinion(), v.land().isEmpty() ? Component.translatable("dynasty.throne.landless") : String.join(", ", v.land()))));
            out.add(row);
            if (land != null) {
                Area give = new Area(x + w - 43, y + 5, 43, 15, Component.translatable("dynasty.throne.give"), (g, a, lit) -> word(g, a, "dynasty.throne.give", lit),
                        () -> Known.wish(Wish.Kind.THRONE, "grant " + land.id() + " " + v.id(), 0));
                give.setTooltip(Tooltip.create(Lettering.BODY.key("dynasty.throne.give.tip", land.name(), v.name())));
                out.add(give);
            }
            y += 28;
        }
        if (land == null) {
            return;
        }
        int foot = top + tall - 24;
        int raise = 84;
        out.add(new Area(x, foot, w - raise - 4, 17, Component.literal(land.name()), (g, a, lit) -> {
            Skin.well(g, a.getX(), a.getY(), a.getWidth(), a.getHeight(), true, lit);
            Skin.emblem(g, "village", a.getX() + 2, a.getY() + 2, 12);
            Skin.ink(g, Skin.fit(Component.translatable("dynasty.throne.gift", land.name(), Component.translatable(land.kind())), a.getWidth() - 20, Lettering.BOLD, Lettering.SMALL), a.getX() + 17, a.getY() + 5, Skin.INK);
        }, () -> {
            gift++;
            again.run();
        }));
        out.getLast().setTooltip(Tooltip.create(Lettering.BODY.key("dynasty.throne.gift.tip")));
        Area noble = new Area(x + w - raise, foot, raise, 17, Component.translatable("dynasty.throne.raise"), (g, a, lit) -> {
            Skin.well(g, a.getX(), a.getY(), a.getWidth(), a.getHeight(), false, lit);
            Skin.emblem(g, "influence", a.getX() + 2, a.getY() + 2, 12, a.active ? -1 : 0x90FFFFFF);
            Skin.ink(g, Skin.fit(Component.translatable("dynasty.throne.raise.short"), a.getWidth() - 19, Lettering.BOLD, Lettering.SMALL), a.getX() + 16, a.getY() + 5, a.active ? Skin.INK : 0xFF9A8768);
        }, () -> Known.wish(Wish.Kind.THRONE, "raise " + land.id(), 0));
        noble.active = Known.saga().standing().influence() >= RAISING;
        noble.setTooltip(Tooltip.create(Lettering.BODY.key("dynasty.throne.raise.tip", land.name(), RAISING)));
        out.add(noble);
    }

    private static void vassal(GuiGraphicsExtractor g, Area a, Topics.Vassal v, boolean lit) {
        int x = a.getX();
        int y = a.getY();
        int w = a.getWidth();
        Skin.well(g, x, y, w, a.getHeight(), false, lit);
        Skin.emblem(g, v.opinion() <= -15 ? "slight" : "crown", x + 3, y + 5, 16);
        Skin.ink(g, Skin.fit(Component.literal(v.lord() + " " + v.name()), w - 82, Lettering.BOLD, Lettering.SMALL), x + 23, y + 4, Skin.INK);
        Skin.ink(g, Skin.fit(v.land().isEmpty() ? Component.translatable("dynasty.throne.landless") : Component.literal(String.join(", ", v.land())), w - 82, Lettering.SMALL), x + 23, y + 15, Skin.FADED);
        int mid = x + w - 31;
        g.fill(mid - 25, y + 12, mid + 25, y + 14, 0x40A8752A);
        int to = v.opinion() / 4;
        g.fill(Math.min(mid, mid + to), y + 11, Math.max(mid, mid + to), y + 15, to < 0 ? Skin.WAX : Skin.MOSS);
        g.fill(mid, y + 10, mid + 1, y + 16, Skin.INK);
    }

    /** @param dy how far the wheel was turned @return whether there was anything to turn */
    boolean scroll(double dy) {
        int next = Math.clamp(from - (int) Math.signum(dy), 0, Math.max(0, Known.throne().vassals().size() - rows()));
        if (!lords || next == from) {
            return false;
        }
        from = next;
        Chimes.tick();
        return true;
    }

    // ---- everything else

    private static void word(GuiGraphicsExtractor g, Area a, String key, boolean lit) {
        Skin.well(g, a.getX(), a.getY(), a.getWidth(), a.getHeight(), false, lit);
        Component name = Skin.fit(Component.translatable(key), a.getWidth() - 4, Lettering.BOLD, Lettering.SMALL);
        Skin.ink(g, name, a.getX() + (a.getWidth() - Skin.width(name)) / 2, a.getY() + 4, a.active ? Skin.INK : 0xFF9A8768);
    }

    private static void sign(GuiGraphicsExtractor g, Area a, String icon, boolean lit) {
        Skin.well(g, a.getX(), a.getY(), a.getWidth(), a.getHeight(), false, lit);
        Skin.emblem(g, icon, a.getX() + 2, a.getY() + 2, 12);
    }

    void draw(GuiGraphicsExtractor g, int renown) {
        Topics.Throne t = Known.throne();
        Standing s = Known.saga().standing();
        int x = left + 14;
        int w = half();
        Skin.emblem(g, "crest_" + t.arms(), x - 1, top + 8, 32);
        Skin.ink(g, Skin.fit(Component.literal(t.realm()), w - 36, Lettering.TITLE, Lettering.BOLD, Lettering.SMALL), x + 36, top + 11, Skin.WAX);
        Skin.ink(g, Skin.fit(Component.translatable("dynasty.throne.under", t.land()), w - 36, Lettering.ITALIC, Lettering.SMALL), x + 36, top + 25, Skin.INK);
        int y = top + 43;
        y = worth(g, "honour", "honour", Integer.toString(s.honour()), y);
        y = worth(g, "influence", "influence", Integer.toString(s.influence()), y);
        y = worth(g, "level", "renown", Integer.toString(renown), y);
        if (!t.spouse().isEmpty()) {
            Skin.emblem(g, "wedding", x, y - 1, 12);
            Skin.ink(g, Skin.fit(Component.translatable("dynasty.throne.spouse", t.spouse()), w - 18, Lettering.SMALL), x + 18, y + 1, Skin.INK);
        }
        y = envoysAt() - 38;
        Skin.emblem(g, "tax", x, y + 1, 12);
        Skin.ink(g, Skin.fit(Component.translatable("dynasty.throne.coffers", Coins.of(t.coffers())), w - 70, Lettering.BOLD, Lettering.SMALL), x + 18, y + 4, Skin.INK);
        y = envoysAt();
        Skin.ink(g, Lettering.CAPTION.key("dynasty.throne.envoys"), x, y - 13, Skin.FADED);
        if (t.envoys().isEmpty()) {
            Skin.paragraph(g, Component.translatable("dynasty.throne.no_envoys"), Lettering.ITALIC, x, y, w - 4, Skin.FADED, false);
        }
        for (Topics.Guest e : t.envoys()) {
            if (y + ENVOY > top + tall - 6) {
                break;
            }
            Skin.well(g, x - 2, y, w, ENVOY, true, false);
            Skin.emblem(g, "crest_" + e.arms(), x + 1, y + 5, 16);
            Skin.ink(g, Skin.fit(Component.translatable("dynasty.throne.offer." + e.what()), w - 60, Lettering.BOLD, Lettering.SMALL), x + 20, y + 4, Skin.INK);
            Skin.ink(g, Skin.fit(Component.literal(e.name()), w - 60, Lettering.SMALL), x + 20, y + 15, Skin.FADED);
            hint(g, Component.translatable("dynasty.throne.envoy.tip", e.name(), e.days()), x - 2, y, w - 38, ENVOY);
            y += ENVOY + 2;
        }
        g.fill(right() - 9, top + 12, right() - 8, top + tall - 12, 0x60A8752A);
        if (lords) {
            if (t.vassals().isEmpty()) {
                Skin.paragraph(g, Component.translatable("dynasty.throne.no_lords"), Lettering.ITALIC, right(), top + 32, rightWide(), Skin.FADED, false);
            }
            if (t.gifts().isEmpty()) {
                Skin.ink(g, Skin.fit(Component.translatable("dynasty.throne.no_gifts"), rightWide(), Lettering.ITALIC, Lettering.SMALL), right(), top + tall - 18, Skin.FADED);
            }
        } else {
            int at = top + 30;
            for (String subject : t.laws().keySet()) {
                Skin.ink(g, Skin.fit(Component.translatable("dynasty.law.about." + subject), rightWide(), Lettering.SMALL), right(), at + 1, Skin.FADED);
                at += step(t);
            }
        }
    }

    private int worth(GuiGraphicsExtractor g, String icon, String what, String value, int y) {
        int x = left + 14;
        Skin.emblem(g, icon, x, y - 1, 12);
        Skin.ink(g, Lettering.BOLD.key("dynasty.realm." + what), x + 18, y + 1, Skin.INK);
        Skin.right(g, Lettering.TITLE.plain(value), x + half() - 6, y + 1, Skin.INK, false);
        hint(g, Component.translatable("dynasty.throne." + what + ".tip"), x, y - 1, half(), 15);
        return y + 16;
    }

    private static void hint(GuiGraphicsExtractor g, Component text, int x, int y, int w, int h) {
        if (g.mouseX() >= x && g.mouseX() < x + w && g.mouseY() >= y && g.mouseY() < y + h) {
            var font = Minecraft.getInstance().font;
            g.setTooltipForNextFrame(font, font.split(Lettering.BODY.of(text), 200), g.mouseX(), g.mouseY());
        }
    }
}
