package dev.dynasty.mod.client.screen;

import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.ui.Area;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.Skin;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.net.Wish;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** The page of the book on crowns: who rules what, who has sealed what with whom, and what one could have one's own crown propose. */
final class Crowns {
    private static final Map<String, String> ICONS = Map.ofEntries(Map.entry("war", "battle"), Map.entry("truce", "cease"), Map.entry("siege", "tower"), Map.entry("alliance", "shield"), Map.entry("pact", "contract"), Map.entry("trade", "market"), Map.entry("tribute", "coin"), Map.entry("peace", "cease"), Map.entry("homage", "throne"));
    private static final int ROW = 27;
    private static final int OFFER = 17;

    private int chosen = -1;
    private int left;
    private int top;
    private int wide;
    private int tall;

    /** The crown one looks at: a neighbour at first, since there is more to say to it than to one's own. */
    private Topics.Crown now() {
        List<Topics.Crown> all = Known.crowns().crowns();
        return all.stream().filter(c -> c.id() == chosen).findFirst().orElse(all.isEmpty() ? null : all.get(Math.min(1, all.size() - 1)));
    }

    private int column() {
        return wide * 3 / 10;
    }

    private int detail() {
        return left + column() + 22;
    }

    private int detailWide() {
        return left + wide - 12 - detail();
    }

    /** Where proposals begin: they stand at the foot of the page. */
    private int foot(Topics.Crown c) {
        return top + tall - 10 - (Known.crowns().sworn() ? c.offers().size() * OFFER : 24);
    }

    List<AbstractWidget> place(int newLeft, int newTop, int newWide, int newTall, Runnable again) {
        left = newLeft;
        top = newTop;
        wide = newWide;
        tall = newTall;
        List<AbstractWidget> out = new ArrayList<>();
        Topics.Crown now = now();
        if (now == null) {
            return out;
        }
        List<Topics.Crown> all = Known.crowns().crowns();
        int row = Math.clamp((tall - 38) / all.size(), 18, ROW + 2);
        int y = top + 30;
        for (Topics.Crown c : all) {
            if (y + row > top + tall - 6) {
                break;
            }
            out.add(new Area(left + 12, y, column(), row - 2, Component.literal(c.name()), (g, a, lit) -> crown(g, a, c, c.id() == now.id(), lit), () -> {
                chosen = c.id();
                again.run();
            }));
            y += row;
        }
        if (Known.crowns().sworn()) {
            int at = foot(now);
            for (Topics.Offer o : now.offers()) {
                boolean dear = Known.crowns().influence() < o.cost();
                Area a = new Area(detail(), at, detailWide(), OFFER - 2, Component.translatable("dynasty.crowns.offer." + o.kind()), (g, area, lit) -> offer(g, area, now, o, dear, lit),
                        () -> Known.wish(Wish.Kind.COUNSEL, o.kind(), now.id()));
                a.active = o.no().isEmpty() && !dear;
                a.setTooltip(Tooltip.create(reasons(now, o)));
                out.add(a);
                at += OFFER;
            }
        }
        return out;
    }

    private static int mood(int feeling) {
        return feeling < -15 ? Skin.bad() : feeling > 15 ? Skin.good() : Skin.FADED;
    }

    /** What a crown is to one's own, in a word. */
    private static String tie(Topics.Crown c) {
        int mine = Known.crowns().mine();
        if (c.id() == mine) {
            return "own";
        }
        List<String> kinds = c.bonds().stream().filter(b -> b.other() == mine).map(Topics.Bond::kind).toList();
        for (String k : List.of("war", "alliance", "pact", "truce", "tribute", "trade")) {
            if (kinds.contains(k)) {
                return k;
            }
        }
        return c.feeling() < -40 ? "hostile" : c.feeling() < -15 ? "cool" : c.feeling() > 40 ? "friendly" : c.feeling() > 15 ? "warm" : "neutral";
    }

    private void crown(GuiGraphicsExtractor g, Area a, Topics.Crown c, boolean on, boolean lit) {
        int x = a.getX();
        int y = a.getY();
        int h = a.getHeight();
        Skin.well(g, x, y, a.getWidth(), h, on, lit);
        Skin.emblem(g, "crest_" + c.arms(), x + 3, y + (h - 16) / 2, 16);
        boolean two = h >= 23;
        Skin.ink(g, Skin.fit(Component.literal(c.name()), a.getWidth() - 27, Lettering.BOLD, Lettering.SMALL), x + 23, two ? y + 3 : y + (h - 8) / 2, Skin.INK);
        String tie = tie(c);
        int colour = switch (tie) {
            case "war" -> Skin.bad();
            case "alliance", "pact", "trade" -> Skin.good();
            case "own", "truce", "tribute" -> Skin.FADED;
            default -> mood(c.feeling());
        };
        if (two) {
            Skin.ink(g, Skin.fit(Component.translatable("dynasty.crowns.tie." + tie), a.getWidth() - 27, Lettering.SMALL), x + 23, y + 14, colour);
        } else {
            g.fill(x + a.getWidth() - 3, y + 2, x + a.getWidth() - 1, y + h - 2, colour);
        }
    }

    private void offer(GuiGraphicsExtractor g, Area a, Topics.Crown c, Topics.Offer o, boolean dear, boolean lit) {
        int x = a.getX();
        int y = a.getY();
        boolean open = o.no().isEmpty() && !dear;
        Skin.well(g, x, y, a.getWidth(), a.getHeight(), false, lit);
        Skin.emblem(g, ICONS.get(o.kind()), x + 2, y + 1, 12, open ? -1 : 0x90FFFFFF);
        Component name = Lettering.BOLD.key("dynasty.crowns.offer." + o.kind());
        Skin.ink(g, name, x + 18, y + 4, open ? Skin.INK : 0xFF9A8768);
        int end = x + a.getWidth() - 4;
        Component cost = Lettering.SMALL.plain(Integer.toString(o.cost()));
        Skin.right(g, cost, end, y + 4, dear ? Skin.bad() : Skin.FADED, false);
        end -= Skin.width(cost) + 14;
        Skin.emblem(g, "influence", end, y + 1, 12);
        // The weightiest reason against it says more than a bare no.
        String key = o.no().equals("truce") ? "dynasty.crowns.no.truce" : o.no().isEmpty() ? dear ? "dynasty.crowns.dear" : "dynasty.crowns.yes" : null;
        Component word = key != null ? Component.translatable(key)
                : o.because().stream().filter(b -> b.ours() == o.no().equals("ours") && b.weight() < 0).findFirst().map(b -> said(c, b)).orElse(Component.translatable("dynasty.crowns.no"));
        // Nobody asks the other side before a war, only one's own lords.
        word = o.no().isEmpty() && !dear ? o.because().stream().filter(b -> b.text().contains(".moot.")).findFirst().map(b -> Component.translatable(b.weight() > 0 ? "dynasty.crowns.lords.for" : "dynasty.crowns.lords.against")).orElse((MutableComponent) word) : word;
        int from = x + 24 + Skin.width(name);
        Skin.right(g, Skin.fit(word, end - 5 - from, Lettering.SMALL), end - 4, y + 4, o.no().isEmpty() ? dear ? Skin.FADED : Skin.good() : Skin.bad(), false);
    }

    private static MutableComponent said(Topics.Crown c, Topics.Because b) {
        String mine = Known.crowns().crowns().stream().filter(k -> k.id() == Known.crowns().mine()).map(Topics.Crown::name).findFirst().orElse("");
        return Component.translatable(b.text(), b.ours() ? mine : c.name(), b.ours() ? c.name() : mine);
    }

    private static Component reasons(Topics.Crown c, Topics.Offer o) {
        MutableComponent out = Component.empty().append(Component.translatable("dynasty.crowns.offer." + o.kind() + ".text", c.name()));
        for (boolean ours : new boolean[] {true, false}) {
            List<Topics.Because> some = o.because().stream().filter(b -> b.ours() == ours).toList();
            if (some.isEmpty()) {
                continue;
            }
            String who = ours ? Known.crowns().crowns().getFirst().name() : c.name();
            out.append("\n\n").append(Component.translatable("dynasty.crowns.thinks", who).withColor(Skin.GOLD));
            for (Topics.Because b : some) {
                out.append("\n").append(Component.literal((b.weight() > 0 ? "+" : "\u2212").repeat(Math.abs(b.weight())) + " ").withColor(b.weight() > 0 ? 0xFF8FBF6A : 0xFFD9705F)).append(said(c, b));
            }
        }
        return Lettering.BODY.of(out);
    }

    void draw(GuiGraphicsExtractor g) {
        Skin.ink(g, Lettering.TITLE.key("dynasty.book.crowns"), left + 14, top + 11, Skin.WAX);
        Topics.Crown c = now();
        if (c == null) {
            return;
        }
        int x = detail();
        int w = detailWide();
        g.fill(x - 6, top + 12, x - 5, top + tall - 12, 0x60A8752A);
        Skin.emblem(g, "crest_" + c.arms(), x, top + 8, 32);
        Skin.ink(g, Skin.fit(Component.literal(c.name()), w - 40, Lettering.TITLE, Lettering.BOLD), x + 38, top + 11, Skin.WAX);
        Component ruler = c.trait().isEmpty() ? Component.translatable("dynasty.crowns.ruler", c.ruler()) : Component.translatable("dynasty.crowns.ruler.trait", c.ruler(), Component.translatable(c.trait()));
        Skin.ink(g, Skin.fit(ruler, w - 40, Lettering.ITALIC, Lettering.SMALL), x + 38, top + 25, Skin.INK);
        int y = top + 45;
        int third = w / 3;
        figure(g, "realm", Component.literal(c.land() + "%"), "land", x, y, third);
        figure(g, "foot", Component.literal(Integer.toString(c.might())), "might", x + third, y, third);
        figure(g, "heart", Component.literal(c.tired() + "%"), "tired", x + 2 * third, y, third);
        y += 19;
        if (c.id() != Known.crowns().mine()) {
            // From hatred on the left to friendship on the right.
            Component word = Lettering.SMALL.key("dynasty.crowns.tie." + (c.feeling() < -40 ? "hostile" : c.feeling() < -15 ? "cool" : c.feeling() > 40 ? "friendly" : c.feeling() > 15 ? "warm" : "neutral"));
            Skin.ink(g, Lettering.SMALL.key("dynasty.crowns.feeling"), x, y, Skin.FADED);
            Skin.right(g, word, x + w, y, mood(c.feeling()), false);
            int from = x + Skin.width(Lettering.SMALL.key("dynasty.crowns.feeling")) + 8;
            int mid = (from + x + w - Math.max(56, Skin.width(word) + 8)) / 2;
            int half = mid - from;
            g.fill(from, y + 3, mid + half, y + 5, 0x40A8752A);
            int to = half * c.feeling() / 100;
            g.fill(Math.min(mid, mid + to), y + 2, Math.max(mid, mid + to), y + 6, mood(c.feeling()));
            g.fill(mid, y + 1, mid + 1, y + 7, Skin.INK);
            y += 14;
        }
        boolean own = c.id() == Known.crowns().mine();
        int floor = own ? top + tall - 8 : foot(c) - 14;
        Skin.ink(g, Lettering.CAPTION.key("dynasty.crowns.bonds"), x, y, Skin.FADED);
        y += 12;
        if (c.bonds().isEmpty()) {
            Skin.ink(g, Lettering.ITALIC.key("dynasty.crowns.no_bonds"), x, y, Skin.FADED);
        }
        for (Topics.Bond b : c.bonds()) {
            if (y > floor - 11) {
                break;
            }
            Skin.emblem(g, ICONS.get(b.kind()), x, y - 2, 12);
            Component more = Lettering.SMALL.of(b.more().show());
            Skin.right(g, more, x + w, y, Skin.FADED, false);
            Skin.ink(g, Skin.fit(b.text().show(), w - 22 - Skin.width(more), Lettering.BODY, Lettering.SMALL), x + 16, y, b.kind().equals("war") || b.kind().equals("siege") ? Skin.WAX : Skin.INK);
            y += 13;
        }
        if (own) {
            return;
        }
        Skin.ink(g, Lettering.CAPTION.key("dynasty.crowns.court"), x, foot(c) - 12, Skin.FADED);
        if (Known.crowns().sworn()) {
            Skin.right(g, Lettering.SMALL.key("dynasty.crowns.influence", Known.crowns().influence()), x + w, foot(c) - 12, Skin.FADED, false);
        } else {
            Skin.paragraph(g, Component.translatable("dynasty.crowns.unheard"), Lettering.ITALIC, x, foot(c), w, Skin.FADED, false);
        }
    }

    private static void figure(GuiGraphicsExtractor g, String icon, Component value, String what, int x, int y, int w) {
        Skin.emblem(g, icon, x, y - 1, 12);
        Component bold = Lettering.BOLD.of(value);
        Skin.ink(g, bold, x + 16, y + 1, Skin.INK);
        Skin.ink(g, Skin.fit(Component.translatable("dynasty.crowns." + what), w - 22 - Skin.width(bold), Lettering.SMALL), x + 20 + Skin.width(bold), y + 1, Skin.FADED);
        if (g.mouseX() >= x && g.mouseX() < x + w - 2 && g.mouseY() >= y - 2 && g.mouseY() < y + 12) {
            var font = net.minecraft.client.Minecraft.getInstance().font;
            g.setTooltipForNextFrame(font, font.split(Lettering.BODY.key("dynasty.crowns." + what + ".tip"), 200), g.mouseX(), g.mouseY());
        }
    }
}
