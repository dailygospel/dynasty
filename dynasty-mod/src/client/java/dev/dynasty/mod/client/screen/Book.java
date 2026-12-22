package dev.dynasty.mod.client.screen;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.client.campaign.Atlas;
import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.saga.Tales;
import dev.dynasty.mod.client.sound.Chimes;
import dev.dynasty.mod.client.ui.Area;
import dev.dynasty.mod.client.ui.Coins;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.OakButton;
import dev.dynasty.mod.client.ui.Skin;
import dev.dynasty.mod.net.Wish;
import dev.dynasty.rpg.RpgContent;
import dev.dynasty.rpg.character.Attribute;
import dev.dynasty.rpg.character.Perk;
import dev.dynasty.rpg.character.Sheet;
import dev.dynasty.rpg.character.Skill;
import dev.dynasty.rpg.company.Company;
import dev.dynasty.rpg.company.Follower;
import dev.dynasty.rpg.company.Troop;
import dev.dynasty.rpg.magic.Spell;
import dev.dynasty.rpg.story.QuestLog;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** The traveller's book: who one is, what one can do, who comes along, what is to be done and where. */
public final class Book extends Screen {
    /** Pages. */
    public enum Page {
        CHARACTER("presence"), SPELLS("spell"), COMPANY("company"), JOURNAL("quest"), MAP("place");

        private final String icon;

        Page(String icon) {
            this.icon = icon;
        }

        private String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private static final int TAB = 78;

    private Page page;
    private String story = "";
    private int slot;
    private Object seen;
    private int left;
    private int top;
    private int wide;
    private int tall;

    /** @param page page to open it at */
    public Book(Page page) {
        super(Component.translatable("dynasty.book"));
        this.page = page;
    }

    private static Sheet sheet() {
        return Known.sheet().orElseThrow();
    }

    @Override
    public void added() {
        Chimes.page();
    }

    @Override
    protected void init() {
        wide = Math.min(450, width - 16);
        tall = Math.min(246, height - 12);
        left = (width - wide) / 2;
        top = (height - tall) / 2 + 8;
        tall -= 14;
        seen = Known.saga();
        int w = Math.min(TAB, (wide - 20) / Page.values().length);
        for (Page p : Page.values()) {
            addRenderableWidget(new Area(left + 10 + p.ordinal() * w, top - 17, w - 2, 19, Component.translatable("dynasty.book." + p.key()), (g, a, lit) -> tab(g, a, p, lit),
                    () -> turn(p)));
        }
        if (Known.sheet().isEmpty()) {
            return;
        }
        switch (page) {
            case CHARACTER -> character();
            case SPELLS -> spells();
            case COMPANY -> company();
            case JOURNAL -> journal();
            case MAP -> Atlas.open(minecraft);
        }
    }

    private void turn(Page p) {
        if (p != page) {
            page = p;
            Chimes.page();
            rebuildWidgets();
        }
    }

    private void tab(GuiGraphicsExtractor g, Area a, Page p, boolean lit) {
        int x = a.getX();
        int y = a.getY() + (p == page ? 0 : 3);
        int h = a.getHeight() - (p == page ? 0 : 3);
        g.fill(x, y, x + a.getWidth(), y + h, p == page ? 0xFFDCC9A0 : lit ? 0xFF6B4C30 : 0xFF46311F);
        g.outline(x, y, a.getWidth(), h + 1, 0xFF1E1B1B);
        g.fill(x + 1, y + 1, x + a.getWidth() - 1, y + 2, p == page ? 0xFFF3E6C4 : 0xFF8A6A34);
        Skin.emblem(g, p.icon, x + 4, y + 2, 13);
        Component label = Lettering.CAPTION.of(a.getMessage());
        if (Skin.width(label) < a.getWidth() - 20) {
            if (p == page) {
                Skin.ink(g, label, x + 20, y + 5, Skin.INK);
            } else {
                Skin.text(g, label, x + 20, y + 5, Skin.PARCHMENT);
            }
        }
    }

    @Override
    public void tick() {
        // The server's answer to a wish.
        if (seen != Known.saga()) {
            rebuildWidgets();
        }
    }

    // ---- character

    private void character() {
        int x = left + 14;
        int half = attributesWide();
        for (int i = 0; i < Attribute.values().length; i++) {
            Attribute a = Attribute.values()[i];
            OakButton more = new OakButton(x + half - 18, top + 60 + i * 21, 18, Component.literal("+"), () -> Known.wish(Wish.Kind.RAISE, a.key(), 1));
            more.active = sheet().points() > 0 && sheet().get(a) < Attribute.MOST;
            if (sheet().points() > 0) {
                addRenderableWidget(more);
            }
        }
        RpgContent rules = Campaign.rules();
        int sx = left + 14 + half + 14;
        int w = wide - half - 42;
        for (int i = 0; i < Skill.values().length; i++) {
            Skill s = Skill.values()[i];
            List<Perk> perks = rules.perks(s);
            for (int n = 0; n < perks.size(); n++) {
                Perk p = perks.get(n);
                int need = n == 0 ? Skill.FIRST_NODE : Skill.SECOND_NODE;
                Area a = new Area(sx + w - 44 + n * 22, top + 36 + i * 31, 20, 20, title(p), (g, area, lit) -> perk(g, area, p, lit), () -> Known.wish(Wish.Kind.PERK, p.id(), 1));
                a.setTooltip(Tooltip.create(Lettering.BODY.of(Component.empty().append(title(p).copy().withColor(Skin.GOLD)).append("\n")
                        .append(Component.translatableWithFallback("dynasty.perk." + p.id().replace('/', '.') + ".text", p.text())).append("\n")
                        .append(Component.translatable(sheet().perks().contains(p.id()) ? "dynasty.book.perk.taken" : sheet().canTake(p) ? "dynasty.book.perk.take" : "dynasty.book.perk.needs", need)
                                .withColor(Skin.DIM)))));
                a.active = sheet().canTake(p);
                addRenderableWidget(a);
            }
        }
    }

    private int attributesWide() {
        return Math.min(150, wide / 3);
    }

    private static Component title(Perk p) {
        return Component.translatableWithFallback("dynasty.perk." + p.id().replace('/', '.'), p.title());
    }

    private static void perk(GuiGraphicsExtractor g, Area a, Perk p, boolean lit) {
        boolean taken = sheet().perks().contains(p.id());
        boolean open = sheet().canTake(p);
        g.fill(a.getX(), a.getY(), a.getX() + 20, a.getY() + 20, taken ? 0xFF5A2320 : open ? 0xFF6B4C30 : 0x40A8752A);
        g.outline(a.getX(), a.getY(), 20, 20, taken || lit ? Skin.GOLD : open ? 0xFFB08A44 : 0x80A8752A);
        Skin.emblem(g, "perk", a.getX() + 2, a.getY() + 2, 16, taken ? -1 : open ? 0xFFD8C8A0 : 0x60FFFFFF);
    }

    private void drawCharacter(GuiGraphicsExtractor g) {
        Sheet s = sheet();
        int x = left + 14;
        int half = attributesWide();
        Skin.ink(g, Lettering.TITLE.plain(s.name()), x, top + 11, Skin.WAX);
        Component who = Component.translatable("dynasty.book.who", s.level(), Component.translatableWithFallback("dynasty.background." + s.background(),
                Optional.ofNullable(Campaign.rules().backgrounds().get(s.background())).map(b -> b.title()).orElse("")));
        Skin.ink(g, Lettering.SMALL.of(who), x, top + 27, Skin.FADED);
        g.fill(x, top + 39, x + half, top + 42, 0x40A8752A);
        g.fill(x, top + 39, x + (int) Math.round(half * s.progress()), top + 42, 0xFFA8752A);
        Skin.ink(g, Lettering.SMALL.key(s.points() > 0 ? "dynasty.book.points" : "dynasty.book.next", s.points()), x, top + 46, s.points() > 0 ? Skin.WAX : Skin.FADED);
        for (int i = 0; i < Attribute.values().length; i++) {
            Attribute a = Attribute.values()[i];
            int y = top + 60 + i * 21;
            Skin.emblem(g, a.key(), x, y + 2, 16);
            Skin.ink(g, Lettering.BOLD.key("dynasty.attribute." + a.key()), x + 20, y + 5, Skin.INK);
            Skin.right(g, Lettering.TITLE.plain(Integer.toString(s.get(a))), x + half - 24, y + 6, Skin.INK, false);
            if (g.mouseX() >= x && g.mouseX() < x + half - 20 && g.mouseY() >= y && g.mouseY() < y + 20) {
                g.setTooltipForNextFrame(Lettering.BODY.key("dynasty.attribute." + a.key() + ".text"), g.mouseX(), g.mouseY());
            }
        }
        int y = top + tall - 34;
        Skin.emblem(g, "purse", x, y - 2, 13);
        Skin.ink(g, Lettering.SMALL.of(Coins.of(s.purse())), x + 17, y + 1, Skin.INK);
        Skin.emblem(g, "level", x, y + 11, 13);
        Skin.ink(g, Lettering.SMALL.key("dynasty.book.renown", s.renown()), x + 17, y + 14, Skin.INK);
        int sx = x + half + 14;
        int w = wide - half - 42;
        g.fill(sx - 8, top + 12, sx - 7, top + tall - 12, 0x60A8752A);
        Skin.ink(g, Lettering.CAPTION.key("dynasty.book.skills"), sx, top + 14, Skin.FADED);
        for (int i = 0; i < Skill.values().length; i++) {
            Skill k = Skill.values()[i];
            int sy = top + 32 + i * 31;
            double v = s.get(k);
            Skin.emblem(g, k.key(), sx, sy + 3, 22);
            Skin.ink(g, Lettering.BOLD.key("dynasty.skill." + k.key()), sx + 28, sy + 4, Skin.INK);
            Skin.right(g, Lettering.BOLD.plain(Integer.toString((int) v)), sx + w - 52, sy + 4, Skin.INK, false);
            int bar = w - 80;
            g.fill(sx + 28, sy + 18, sx + 28 + bar, sy + 22, 0x40A8752A);
            g.fill(sx + 28, sy + 18, sx + 28 + (int) Math.round(bar * (v - Math.floor(v))), sy + 22, 0xFFA8752A);
        }
    }

    // ---- spells

    private void spells() {
        List<String> known = List.copyOf(sheet().spells());
        int w = wide / 2 - 24;
        for (int i = 0; i < known.size(); i++) {
            Spell s = Campaign.rules().spells().get(known.get(i));
            addRenderableWidget(new Area(left + 14, top + 34 + i * 46, w, 43, name(s), (g, a, lit) -> spell(g, a, s, lit), () -> Known.wish(Wish.Kind.ARRANGE, s.id(), slot)));
        }
        int cx = left + wide * 3 / 4;
        int cy = top + tall / 2 + 6;
        for (int i = 0; i < Sheet.WHEEL; i++) {
            int n = i;
            int x = cx + (i == 1 ? 53 : i == 3 ? -53 : 0) - 20;
            int y = cy + (i == 0 ? -53 : i == 2 ? 53 : 0) - 20;
            addRenderableWidget(new Area(x, y, 40, 40, Component.translatable("dynasty.book.slot", i + 1), (g, a, lit) -> place(g, a, n, lit), () -> slot = n));
        }
    }

    private static Component name(Spell s) {
        return Component.translatableWithFallback("dynasty.spell." + s.id(), s.title());
    }

    private void spell(GuiGraphicsExtractor g, Area a, Spell s, boolean lit) {
        Skin.well(g, a.getX(), a.getY(), a.getWidth(), a.getHeight(), sheet().wheel().contains(s.id()), lit);
        Skin.emblem(g, s.id(), a.getX() + 4, a.getY() + 7, 28);
        Skin.ink(g, Lettering.BOLD.of(name(s)), a.getX() + 38, a.getY() + 3, Skin.INK);
        Skin.right(g, Lettering.SMALL.key("dynasty.hud.mana", (int) s.mana()), a.getX() + a.getWidth() - 5, a.getY() + 4, 0xFF2C5A94, false);
        Skin.paragraph(g, Component.translatableWithFallback("dynasty.spell." + s.id() + ".text", s.text()), Lettering.SMALL, a.getX() + 38, a.getY() + 14, a.getWidth() - 42, Skin.FADED, false);
    }

    private void place(GuiGraphicsExtractor g, Area a, int n, boolean lit) {
        List<String> wheel = sheet().wheel();
        String id = n < wheel.size() ? wheel.get(n) : "";
        if (n == slot || lit) {
            g.outline(a.getX(), a.getY(), 40, 40, n == slot ? Skin.GOLD : 0xFFB08A44);
        }
        if (id.isEmpty()) {
            Skin.emblem(g, "spell", a.getX() + 12, a.getY() + 12, 16, 0x50FFFFFF);
        } else {
            Skin.emblem(g, id, a.getX() + 4, a.getY() + 4, 32);
        }
    }

    private void drawSpells(GuiGraphicsExtractor g) {
        Skin.ink(g, Lettering.TITLE.key("dynasty.book.spells"), left + 14, top + 11, Skin.WAX);
        int cx = left + wide * 3 / 4;
        int cy = top + tall / 2 + 6;
        Skin.sprite(g, "hud/wheel", cx - 80, cy - 80, 160, 160);
        Skin.centred(g, Lettering.SMALL.key("dynasty.book.wheel"), cx, top + 13, Skin.FADED, false);
        if (sheet().spells().isEmpty()) {
            Skin.paragraph(g, Component.translatable("dynasty.book.no_spells"), Lettering.ITALIC, left + 16, top + 40, wide / 2 - 30, Skin.FADED, false);
        }
    }

    // ---- company

    private void company() {
        Company c = Known.saga().company();
        for (int i = 0; i < Company.Order.values().length; i++) {
            Company.Order o = Company.Order.values()[i];
            int n = i;
            OakButton b = addRenderableWidget(new OakButton(left + wide - 14 - (3 - i) * 74, top + 9, 72, Component.translatable("dynasty.order." + o.name().toLowerCase(Locale.ROOT)),
                    () -> Known.wish(Wish.Kind.ORDER, "", n)));
            b.active = c.order() != o && !c.people().isEmpty();
        }
        int y = top + 38;
        for (Follower f : c.people()) {
            Optional<Troop> next = Company.ready(f, Campaign.rules().troops());
            if (next.isPresent()) {
                OakButton b = addRenderableWidget(new OakButton(left + wide - 166, y + 6, 84, Component.translatable("dynasty.book.promote"), () -> Known.wish(Wish.Kind.PROMOTE, "", f.id())));
                b.setTooltip(Tooltip.create(Lettering.BODY.key("dynasty.book.promote.tip", Component.translatable("dynasty.troop." + next.get().id()),
                        Coins.of(Campaign.rules().troops().get(f.kind()).promotion()))));
                b.active = sheet().purse() >= Campaign.rules().troops().get(f.kind()).promotion();
            }
            addRenderableWidget(new OakButton(left + wide - 78, y + 6, 62, Component.translatable("dynasty.book.dismiss"), () -> Known.wish(Wish.Kind.DISMISS, "", f.id())));
            y += 36;
        }
    }

    private void drawCompany(GuiGraphicsExtractor g) {
        Skin.ink(g, Lettering.TITLE.key("dynasty.book.company"), left + 14, top + 11, Skin.WAX);
        Company c = Known.saga().company();
        int y = top + 38;
        Map<String, Troop> troops = Campaign.rules().troops();
        for (Follower f : c.people()) {
            Skin.well(g, left + 12, y, wide - 24, 33, false, false);
            Skin.emblem(g, f.isCompanion() ? "one_handed" : "company", left + 16, y + 4, 24);
            Skin.ink(g, Lettering.BOLD.plain(f.name()), left + 46, y + 3, Skin.INK);
            Component role = f.isCompanion() ? Component.translatable("dynasty.role." + f.kind())
                    : Component.translatable("dynasty.book.soldier", Component.translatable("dynasty.troop." + f.kind()), Coins.of(troops.get(f.kind()).wage()));
            Skin.ink(g, Lettering.SMALL.of(role), left + 46, y + 14, Skin.FADED);
            int health = Known.world().company().getOrDefault(f.id(), Math.round((float) f.health() * 100));
            g.fill(left + 46, y + 26, left + 146, y + 29, 0x40A8752A);
            g.fill(left + 46, y + 26, left + 46 + Math.max(0, health), y + 29, 0xFFA02A24);
            Troop t = troops.get(f.kind());
            if (t != null && t.experience() > 0) {
                g.fill(left + 152, y + 26, left + 212, y + 29, 0x40A8752A);
                g.fill(left + 152, y + 26, left + 152 + Math.min(60, 60 * f.experience() / t.experience()), y + 29, 0xFFA8752A);
            }
            y += 36;
        }
        if (c.people().isEmpty()) {
            Skin.paragraph(g, Component.translatable("dynasty.book.no_company"), Lettering.ITALIC, left + 16, y + 4, wide - 40, Skin.FADED, false);
        } else {
            Skin.ink(g, Lettering.SMALL.key("dynasty.book.wages", Coins.of(c.wages(troops))), left + 14, top + tall - 17, Skin.FADED);
        }
    }

    // ---- journal

    private void journal() {
        List<Tales.Tale> tales = Tales.all();
        if (tales.stream().noneMatch(t -> t.id().equals(story))) {
            Tales.Tale now = Tales.followed();
            story = now != null ? now.id() : tales.isEmpty() ? "" : tales.getFirst().id();
        }
        int y = top + 34;
        int w = wide * 2 / 5 - 20;
        for (Tales.Tale t : tales) {
            if (y > top + tall - 24) {
                break;
            }
            addRenderableWidget(new Area(left + 12, y, w, 18, t.title(), (g, a, lit) -> tale(g, a, t, lit), () -> {
                story = t.id();
                rebuildWidgets();
            }));
            y += 20;
        }
        tales.stream().filter(t -> t.id().equals(story) && t.state() == QuestLog.State.ACTIVE).findFirst().ifPresent(t -> {
            int x = left + wide - 124;
            if (t.work()) {
                addRenderableWidget(new OakButton(x, top + tall - 32, 110, Component.translatable("dynasty.journal.abandon"), () -> Known.wish(Wish.Kind.ABANDON, t.id(), 0)));
            } else if (!t.id().equals(Known.saga().quests().followed())) {
                addRenderableWidget(new OakButton(x, top + tall - 32, 110, Component.translatable("dynasty.journal.follow"), () -> Known.wish(Wish.Kind.FOLLOW, t.id(), 0)));
            }
        });
    }

    private void tale(GuiGraphicsExtractor g, Area a, Tales.Tale t, boolean lit) {
        Skin.well(g, a.getX(), a.getY(), a.getWidth(), a.getHeight(), t.id().equals(story), lit);
        Skin.emblem(g, t.icon(), a.getX() + 2, a.getY() + 2, 14);
        g.text(font, font.split(Lettering.BOLD.of(t.title()), a.getWidth() - 22).getFirst(), a.getX() + 19, a.getY() + 4,
                t.state() == QuestLog.State.ACTIVE ? Skin.INK : 0xFF9A8768, false);
    }

    private void drawJournal(GuiGraphicsExtractor g) {
        Skin.ink(g, Lettering.TITLE.key("dynasty.book.journal"), left + 14, top + 11, Skin.WAX);
        int x = left + wide * 2 / 5 + 6;
        int w = wide - (x - left) - 16;
        g.fill(x - 8, top + 12, x - 7, top + tall - 12, 0x60A8752A);
        List<Tales.Tale> tales = new ArrayList<>(Tales.all());
        if (tales.isEmpty()) {
            Skin.paragraph(g, Component.translatable("dynasty.journal.empty"), Lettering.ITALIC, left + 16, top + 40, wide * 2 / 5 - 30, Skin.FADED, false);
        }
        tales.stream().filter(t -> t.id().equals(story)).findFirst().ifPresent(t -> {
            int y = top + 14;
            for (var line : Skin.lines(t.title(), Lettering.TITLE, w)) {
                g.text(font, line, x, y, Skin.WAX, false);
                y += Lettering.TITLE.line();
            }
            y = Skin.paragraph(g, t.text(), Lettering.BODY, x, y + 5, w, Skin.INK, false) + 7;
            for (Tales.Goal goal : t.goals()) {
                Skin.emblem(g, goal.done() ? "done" : "side", x, y - 1, 11);
                y = Skin.paragraph(g, goal.text(), Lettering.BOLD, x + 15, y, w - 15, goal.done() ? Skin.FADED : Skin.INK, false) + 3;
            }
        });
    }

    // ---- the whole

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        Skin.veil(g, width, height);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        Skin.parchment(g, left, top, wide, tall);
        if (Known.sheet().isPresent()) {
            switch (page) {
                case CHARACTER -> drawCharacter(g);
                case SPELLS -> drawSpells(g);
                case COMPANY -> drawCompany(g);
                case JOURNAL -> drawJournal(g);
                case MAP -> Atlas.draw(g, left + 8, top + 8, wide - 16, tall - 16);
            }
        }
        super.extractRenderState(g);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        for (Page p : List.of(Page.CHARACTER, Page.JOURNAL, Page.MAP)) {
            if (dev.dynasty.mod.client.hud.Keys.isPage(p, event)) {
                if (p == page) {
                    onClose();
                } else {
                    turn(p);
                }
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        return page == Page.MAP && Atlas.zoom(x, y, dy) || super.mouseScrolled(x, y, dx, dy);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return page == Page.MAP && Atlas.drag(dx, dy) || super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }
}
