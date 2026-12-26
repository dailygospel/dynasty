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

    /** What the right half can show. */
    private enum Side { LAWS, LORDS, MAGIC }

    /** The law that has its place beside the rituals. */
    private static final String MAGIC = "magic";
    private static final int GAUGE = 25;
    private static final int RITE = 27;

    private Side side = Side.LAWS;
    /** Which part of an enemy's land is on the table. */
    private int field;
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
        int each = (rightWide() - 8) / 3;
        for (Side s : Side.values()) {
            out.add(new Area(right() + s.ordinal() * (each + 4), top + 10, each, 15, Component.translatable("dynasty.throne." + s.name().toLowerCase(java.util.Locale.ROOT)), (g, a, lit) -> {
                Skin.well(g, a.getX(), a.getY(), a.getWidth(), a.getHeight(), s == side, lit);
                Component name = Lettering.CAPTION.of(a.getMessage());
                Skin.ink(g, name, a.getX() + (a.getWidth() - Skin.width(name)) / 2, a.getY() + 4, s == side ? Skin.WAX : Skin.FADED);
            }, () -> {
                side = s;
                again.run();
            }));
        }
        switch (side) {
            case LAWS -> laws(out, t);
            case LORDS -> lords(out, t, again);
            case MAGIC -> magic(out, t, again);
        }
        return out;
    }

    // ---- laws

    private int step(Topics.Throne t) {
        return Math.min(50, (tall - 36) / Math.max(1, t.laws().size() - (t.laws().containsKey(MAGIC) ? 1 : 0)));
    }

    private void laws(List<AbstractWidget> out, Topics.Throne t) {
        int y = top + 30;
        for (String s : t.laws().keySet()) {
            if (!s.equals(MAGIC)) {
                subject(out, t, s, y, step(t) - 14);
                y += step(t);
            }
        }
    }

    /** The answers a crown can give to one question. */
    private void subject(List<AbstractWidget> out, Topics.Throne t, String subject, int y, int high) {
        int influence = Known.saga().standing().influence();
        int each = (rightWide() - 4) / 2;
        int x = right();
        for (Topics.Bill b : t.laws().getOrDefault(subject, List.of())) {
            boolean dear = influence < b.cost();
            Area a = new Area(x, y + 11, each, high, Component.translatable("dynasty.law." + b.id()), (g, area, lit) -> bill(g, area, b, dear, lit),
                    () -> Known.wish(Wish.Kind.THRONE, "law " + subject + " " + (b.on() ? "-" : b.id()), 0));
            a.active = !dear;
            a.setTooltip(Tooltip.create(debate(b, dear)));
            out.add(a);
            x += each + 4;
        }
    }

    // ---- magic

    private int ritesAt() {
        return top + 30 + GAUGE + 46;
    }

    private void magic(List<AbstractWidget> out, Topics.Throne t, Runnable again) {
        subject(out, t, MAGIC, top + 30 + GAUGE, 30);
        List<Topics.Land> fields = t.arcane().fields();
        field = fields.isEmpty() ? 0 : Math.floorMod(field, fields.size());
        Topics.Land land = fields.isEmpty() ? null : fields.get(field);
        int influence = Known.saga().standing().influence();
        int y = ritesAt();
        for (Topics.Ritual r : t.arcane().rituals()) {
            String no = !r.stage().isEmpty() ? "" : !r.no().isEmpty() ? r.no() : influence < r.influence() ? "influence" : "";
            boolean aims = r.curse() && land != null && r.stage().isEmpty();
            int w = rightWide() - (aims ? 74 : 0);
            Area a = new Area(right(), y, w, RITE - 2, Component.translatable("dynasty.rite." + r.id()), (g, area, lit) -> rite(g, area, r, no, lit),
                    () -> Known.wish(Wish.Kind.THRONE, "rite " + r.id() + " " + (r.curse() && land != null ? land.id() : "-"), 0));
            a.active = no.isEmpty() && r.stage().isEmpty();
            a.setTooltip(Tooltip.create(omen(r, no)));
            out.add(a);
            if (aims) {
                Area at = new Area(right() + w + 4, y, 70, RITE - 2, Component.literal(land.name()), (g, area, lit) -> {
                    Skin.well(g, area.getX(), area.getY(), area.getWidth(), area.getHeight(), true, lit);
                    Skin.ink(g, Skin.fit(Component.literal(land.name()), area.getWidth() - 8, Lettering.BOLD, Lettering.SMALL), area.getX() + 4, area.getY() + 4, Skin.INK);
                    Skin.ink(g, Skin.fit(Component.literal(land.kind()), area.getWidth() - 8, Lettering.SMALL), area.getX() + 4, area.getY() + 14, Skin.FADED);
                }, () -> {
                    field++;
                    again.run();
                });
                at.setTooltip(Tooltip.create(Lettering.BODY.key("dynasty.rite.field.tip", land.name(), land.kind())));
                out.add(at);
            }
            y += RITE;
        }
    }

    private static void rite(GuiGraphicsExtractor g, Area a, Topics.Ritual r, String no, boolean lit) {
        int x = a.getX();
        int y = a.getY();
        boolean held = !r.stage().isEmpty();
        boolean open = held || no.isEmpty();
        Skin.well(g, x, y, a.getWidth(), a.getHeight(), held, lit);
        Skin.emblem(g, "rite_" + r.id(), x + 3, y + 4, 16, open ? -1 : 0x90FFFFFF);
        int w = a.getWidth() - 26;
        Skin.ink(g, Skin.fit(Component.translatable("dynasty.rite." + r.id()), w, Lettering.BOLD, Lettering.SMALL), x + 22, y + 4, open ? Skin.INK : 0xFF9A8768);
        if (held) {
            Skin.ink(g, Skin.fit(Component.translatable("dynasty.rite." + r.stage(), r.days()), w, Lettering.SMALL), x + 22, y + 14, Skin.good());
            return;
        }
        int at = x + 21;
        for (String what : new String[] {"aether", "influence"}) {
            Skin.emblem(g, what, at, y + 12, 12, open ? -1 : 0x90FFFFFF);
            Component cost = Lettering.SMALL.plain(Integer.toString(what.equals("aether") ? r.aether() : r.influence()));
            Skin.ink(g, cost, at + 14, y + 14, no.equals(what) ? Skin.bad() : open ? Skin.good() : 0xFF9A8768);
            at += 20 + Skin.width(cost);
        }
    }

    /** What a ritual does, what it takes, and what stands in its way. */
    private static Component omen(Topics.Ritual r, String no) {
        MutableComponent out = Component.empty().append(Component.translatable("dynasty.rite." + r.id()).withColor(Skin.GOLD)).append("\n").append(Component.translatable("dynasty.rite." + r.id() + ".text"));
        String before = "\n\n";
        for (Map.Entry<String, Double> e : r.boons().entrySet()) {
            out.append(before).append(HoldingScreen.effect(e.getKey(), e.getValue()).copy().withColor(e.getValue() > 0 ? GOOD : BAD));
            before = ", ";
        }
        out.append("\n").append(Component.translatable("dynasty.rite.time", r.gathers(), r.lasts()).withColor(Skin.GOLD));
        if (!no.isEmpty()) {
            out.append("\n").append(Component.translatable("dynasty.rite.no." + no).withColor(BAD));
        }
        return Lettering.BODY.of(out);
    }

    private void gauge(GuiGraphicsExtractor g, Topics.Arcane a) {
        int x = right();
        int y = top + 30;
        int w = rightWide();
        Skin.emblem(g, "aether", x, y, 16);
        Skin.ink(g, Lettering.BOLD.key("dynasty.throne.aether", (int) a.aether(), a.room()), x + 20, y, Skin.INK);
        Skin.right(g, Lettering.SMALL.key("dynasty.throne.aether.flow", String.format(java.util.Locale.ROOT, "%.1f", a.flow())), x + w, y, Skin.FADED, false);
        int bar = w - 20;
        g.fill(x + 20, y + 11, x + w, y + 16, 0x50563A1C);
        int full = a.room() == 0 ? 0 : (int) Math.round(bar * Math.min(1, a.aether() / a.room()));
        g.fill(x + 20, y + 11, x + 20 + full, y + 16, 0xFF3C82B8);
        g.fill(x + 20, y + 11, x + 20 + full, y + 13, 0xFF7CC4EC);
        hint(g, Component.translatable("dynasty.throne.aether.tip"), x, y, w, 18);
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
            Skin.ink(g, Skin.fit(Component.translatable("dynasty.throne.law.on"), w, Lettering.SMALL), x + 22, y + h / 2 + 2, Skin.good());
        } else {
            Skin.emblem(g, "influence", x + 21, y + h / 2, 12, dear ? 0x90FFFFFF : -1);
            Skin.ink(g, Lettering.SMALL.plain(Integer.toString(b.cost())), x + 35, y + h / 2 + 2, dear || !b.carried() ? Skin.bad() : Skin.good());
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
        Component few = Component.literal(String.join(", ", who.subList(0, Math.min(2, who.size()))));
        return who.size() <= 2 ? few : Component.translatable("dynasty.throne.more", few, who.size() - 2);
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
        g.fill(Math.min(mid, mid + to), y + 11, Math.max(mid, mid + to), y + 15, to < 0 ? Skin.bad() : Skin.good());
        g.fill(mid, y + 10, mid + 1, y + 16, Skin.INK);
    }

    /** @param dy how far the wheel was turned @return whether there was anything to turn */
    boolean scroll(double dy) {
        int next = Math.clamp(from - (int) Math.signum(dy), 0, Math.max(0, Known.throne().vassals().size() - rows()));
        if (side != Side.LORDS || next == from) {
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
        if (side == Side.LORDS) {
            if (t.vassals().isEmpty()) {
                Skin.paragraph(g, Component.translatable("dynasty.throne.no_lords"), Lettering.ITALIC, right(), top + 32, rightWide(), Skin.FADED, false);
            }
            if (t.gifts().isEmpty()) {
                Skin.ink(g, Skin.fit(Component.translatable("dynasty.throne.no_gifts"), rightWide(), Lettering.ITALIC, Lettering.SMALL), right(), top + tall - 18, Skin.FADED);
            }
        } else if (side == Side.MAGIC) {
            gauge(g, t.arcane());
            Skin.ink(g, Skin.fit(Component.translatable("dynasty.law.about.magic"), rightWide(), Lettering.SMALL), right(), top + 31 + GAUGE, Skin.FADED);
        } else {
            int at = top + 30;
            for (String subject : t.laws().keySet()) {
                if (subject.equals(MAGIC)) {
                    continue;
                }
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
