package dev.dynasty.mod.client.screen;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.client.campaign.Atlas;
import dev.dynasty.mod.client.hud.Hints;
import dev.dynasty.mod.client.hud.Wheel;
import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.saga.Lore;
import dev.dynasty.mod.client.saga.Tales;
import dev.dynasty.mod.client.sound.Chimes;
import dev.dynasty.mod.client.ui.Area;
import dev.dynasty.mod.client.ui.Coins;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.OakButton;
import dev.dynasty.mod.client.ui.Skin;
import dev.dynasty.mod.net.Topics;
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
import dev.dynasty.rpg.standing.Rank;
import dev.dynasty.rpg.standing.Standing;
import dev.dynasty.rpg.story.QuestLog;
import java.util.ArrayList;
import java.util.Arrays;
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
import net.minecraft.util.FormattedCharSequence;

/** The traveller's book: who one is, what one can do, who comes along, what is to be done and where. */
public final class Book extends Screen {
    /** Pages. */
    public enum Page {
        CHARACTER("presence"), SPELLS("spell"), COMPANY("company"), BELONGINGS("stash"), JOURNAL("quest"), REALM("realm"), CROWNS("crown"), MAP("place"), GUIDE("hint");

        private final String icon;

        Page(String icon) {
            this.icon = icon;
        }

        private String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private static final int TAB = 22;
    /** The least a tab with an emblem needs beside its name. */
    private static final int EMBLEM = 18;
    /** Where the perks of a skill begin. */
    private static final int PERKS = 42;
    /** What each tab is wider than its name. */
    private int margin;

    private Page page;
    private String story = "";
    private final Holdings holdings = new Holdings();
    private final Crowns crowns = new Crowns();
    private final Throne throne = new Throne();
    private int slot;
    /** Skill whose perks are shown; null for the page of all skills. */
    private Skill studied;
    private Object seen;
    private Object seenCourt;
    private Object seenCrowns;
    private Object seenThrone;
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
        List<Component> labels = Arrays.stream(Page.values()).<Component>map(p -> Component.translatable("dynasty.book." + p.key())).toList();
        // Every tab is as wide as its name, and what is left over is shared out. Where that is little they move together, and lose their emblems last.
        int names = labels.stream().mapToInt(l -> Skin.width(Lettering.SMALL.of(l))).sum();
        boolean tight = names + TAB * labels.size() > wide - 20;
        margin = Math.min(TAB + 16, (wide - (tight ? 6 : 20) - names) / labels.size());
        int x = left + (tight ? 3 : 10);
        for (Page p : Page.values()) {
            int w = Skin.width(Lettering.SMALL.of(labels.get(p.ordinal()))) + margin;
            addRenderableWidget(new Area(x, top - 17, w - 2, 19, labels.get(p.ordinal()), (g, a, lit) -> tab(g, a, p, lit), () -> turn(p)));
            x += w;
        }
        if (Known.sheet().isEmpty()) {
            return;
        }
        switch (page) {
            case CHARACTER -> character();
            case SPELLS -> spells();
            case COMPANY -> company();
            case BELONGINGS -> holdings.place(left, top, wide, tall, this::turn).forEach(this::addRenderableWidget);
            case JOURNAL -> journal();
            case REALM -> {
                seenCourt = Known.court();
                seenThrone = Known.throne();
                if (!Known.throne().realm().isEmpty()) {
                    throne.place(left, top, wide, tall, this::rebuildWidgets).forEach(this::addRenderableWidget);
                }
            }
            case CROWNS -> {
                seenCrowns = Known.crowns();
                crowns.place(left, top, wide, tall, this::rebuildWidgets).forEach(this::addRenderableWidget);
            }
            case MAP -> {
                Atlas.open(minecraft);
                addRenderableWidget(Atlas.crystal(left + wide - 8, top + 8));
            }
            case GUIDE -> guide();
        }
    }

    private void turn(Page p) {
        if (p != page) {
            page = p;
            studied = null;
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
        Component label = Lettering.SMALL.of(a.getMessage());
        int in = margin >= TAB ? 17 : 15;
        if (margin >= EMBLEM) {
            Skin.emblem(g, p.icon, x + in - 14, y + 2, 12);
        } else {
            in = (a.getWidth() - Skin.width(label)) / 2;
        }
        if (p == page) {
            Skin.ink(g, label, x + in, y + 5, Skin.INK);
        } else {
            Skin.text(g, label, x + in, y + 4, Skin.PARCHMENT);
        }
    }

    @Override
    public void tick() {
        // The server's answer to a wish.
        if (seen != Known.saga() || page == Page.REALM && (seenCourt != Known.court() || seenThrone != Known.throne()) || page == Page.CROWNS && seenCrowns != Known.crowns()) {
            rebuildWidgets();
        }
    }

    // ---- character

    private void character() {
        int x = left + 14;
        int half = attributesWide();
        for (int i = 0; i < Attribute.values().length; i++) {
            Attribute a = Attribute.values()[i];
            OakButton more = new OakButton(x + half - 18, top + 58 + i * 20, 18, Component.literal("+"), () -> Known.wish(Wish.Kind.RAISE, a.key(), 1));
            more.active = sheet().points() > 0 && sheet().get(a) < Attribute.MOST;
            if (sheet().points() > 0) {
                addRenderableWidget(more);
            }
        }
        if (studied == null) {
            for (Skill k : Skill.values()) {
                Area card = addRenderableWidget(new Area(skillX(k), skillY(k), skillWide(), skillTall() - 3, Component.translatable("dynasty.skill." + k.key()),
                        (g, a, lit) -> skill(g, a, k, lit), () -> study(k)));
                card.setTooltip(Tooltip.create(Lettering.BODY.key("dynasty.skill." + k.key() + ".text")));
            }
            return;
        }
        int sx = skillsX();
        addRenderableWidget(new OakButton(sx + skillsWide() - 58, top + 10, 58, Component.translatable("dynasty.book.skills"), () -> study(null)));
        int step = perkTall();
        for (Perk p : Campaign.rules().perks(studied)) {
            int column = perkColumn(p);
            int w = (skillsWide() - 6) / 2;
            Area a = new Area(sx + column * (w + 6), top + PERKS + p.pair() * step, w, step - 4, title(p), (g, area, lit) -> perk(g, area, p, lit),
                    () -> Known.wish(Wish.Kind.PERK, p.id(), 1));
            boolean taken = sheet().perks().contains(p.id());
            a.setTooltip(Tooltip.create(Lettering.BODY.of(Component.empty().append(title(p).copy().withColor(Skin.GOLD)).append("\n")
                    .append(Component.translatableWithFallback("dynasty.perk." + p.id().replace('/', '.') + ".text", p.text())).append("\n")
                    .append(Component.translatable(taken ? "dynasty.book.perk.taken" : sheet().canTake(p) ? "dynasty.book.perk.take" : "dynasty.book.perk.needs", sheet().opens(p))
                            .withColor(Skin.DIM)))));
            a.active = sheet().canTake(p);
            addRenderableWidget(a);
        }
    }

    private void study(Skill skill) {
        studied = skill;
        Chimes.page();
        rebuildWidgets();
    }

    /** The first of a pair stands on the left. */
    private static int perkColumn(Perk p) {
        for (Perk other : Campaign.rules().perks(p.skill())) {
            if (other.pair() == p.pair()) {
                return other == p ? 0 : 1;
            }
        }
        return 0;
    }

    private int perkTall() {
        return Math.min(33, (tall - PERKS - 8) / (Skill.PERKS / 2));
    }

    private int skillsX() {
        return left + 14 + attributesWide() + 14;
    }

    private int skillsWide() {
        return wide - attributesWide() - 42;
    }

    private int skillWide() {
        return (skillsWide() - 6) / 2;
    }

    private int skillTall() {
        return Math.min(38, (tall - 38) / ((Skill.values().length + 1) / 2));
    }

    private int skillX(Skill k) {
        return skillsX() + k.ordinal() % 2 * (skillWide() + 6);
    }

    private int skillY(Skill k) {
        return top + 28 + k.ordinal() / 2 * skillTall();
    }

    private int attributesWide() {
        return Math.min(150, wide / 3);
    }

    private static Component title(Perk p) {
        return Component.translatableWithFallback("dynasty.perk." + p.id().replace('/', '.'), p.title());
    }

    /** A skill on the page of all skills: how far it has come, and whether a perk waits. */
    private static void skill(GuiGraphicsExtractor g, Area a, Skill k, boolean lit) {
        int x = a.getX();
        int y = a.getY();
        int w = a.getWidth();
        int open = sheet().open(k);
        Skin.well(g, x, y, w, a.getHeight(), open > 0, lit);
        int mid = y + (a.getHeight() - 16) / 2;
        Skin.emblem(g, k.key(), x + 4, mid, 16);
        double v = sheet().get(k);
        int line = y + Math.max(3, a.getHeight() / 2 - 11);
        Skin.right(g, Lettering.BOLD.plain(Integer.toString((int) v)), x + w - 6, line, Skin.INK, false);
        Skin.ink(g, Skin.fit(Component.translatable("dynasty.skill." + k.key()), w - 38 - Skin.width(Lettering.BOLD.plain(Integer.toString((int) v))), Lettering.BOLD, Lettering.SMALL), x + 25, line, Skin.INK);
        int bar = w - 31;
        int by = line + 12;
        g.fill(x + 25, by, x + 25 + bar, by + 3, 0x40A8752A);
        g.fill(x + 25, by, x + 25 + (int) Math.round(bar * (v >= Skill.MOST ? 1 : v - Math.floor(v))), by + 3, 0xFFA8752A);
        // One stud for every perk.
        int taken = sheet().taken(k);
        for (int i = 0; i < Skill.PERKS; i++) {
            int px = x + 25 + i * bar / Skill.PERKS;
            g.fill(px, by + 5, px + Math.max(2, bar / Skill.PERKS - 2), by + 7, i < taken ? 0xFF8D2C26 : i < taken + open ? 0xFFE0A83C : 0x40A8752A);
        }
    }

    private static void perk(GuiGraphicsExtractor g, Area a, Perk p, boolean lit) {
        boolean taken = sheet().perks().contains(p.id());
        boolean open = sheet().canTake(p);
        int x = a.getX();
        int y = a.getY();
        int w = a.getWidth();
        int h = a.getHeight();
        g.fill(x, y, x + w, y + h, taken ? 0xFF5A2320 : open ? lit ? 0xFF7E5A38 : 0xFF6B4C30 : 0x28A8752A);
        g.outline(x, y, w, h, taken || lit ? Skin.GOLD : open ? 0xFFD0A050 : 0x70A8752A);
        int in = y + (h - 16) / 2;
        Skin.emblem(g, emblem(p), x + 4, in, 16, taken ? -1 : open ? 0xFFF0E0B8 : 0x70FFFFFF);
        List<FormattedCharSequence> name = Skin.lines(title(p), Lettering.SMALL, w - 28);
        int ty = y + (h - Math.min(2, name.size()) * 9) / 2 + 1;
        for (int i = 0; i < Math.min(2, name.size()); i++) {
            g.text(net.minecraft.client.Minecraft.getInstance().font, name.get(i), x + 24, ty + i * 9, taken || open ? Skin.PARCHMENT : Skin.FADED, taken || open);
        }
    }

    /** @return emblem of what a perk changes first */
    private static String emblem(Perk p) {
        return "boon/" + p.boons().keySet().stream().min(java.util.Comparator.naturalOrder()).orElseThrow().name().toLowerCase(Locale.ROOT);
    }

    private void drawCharacter(GuiGraphicsExtractor g) {
        Sheet s = sheet();
        int x = left + 14;
        int half = attributesWide();
        Skin.ink(g, Skin.fit(Component.literal(s.name()), half, Lettering.TITLE, Lettering.BOLD), x, top + 11, Skin.WAX);
        Component who = Component.translatable("dynasty.book.who", s.level(), Component.translatableWithFallback("dynasty.background." + s.background(),
                Optional.ofNullable(Campaign.rules().backgrounds().get(s.background())).map(b -> b.title()).orElse("")));
        Skin.ink(g, Skin.fit(who, half, Lettering.SMALL), x, top + 27, Skin.FADED);
        g.fill(x, top + 39, x + half, top + 42, 0x40A8752A);
        g.fill(x, top + 39, x + (int) Math.round(half * s.progress()), top + 42, 0xFFA8752A);
        Skin.ink(g, Skin.fit(Component.translatable(s.points() > 0 ? "dynasty.book.points" : "dynasty.book.next", s.points()), half, Lettering.SMALL), x, top + 46, s.points() > 0 ? Skin.WAX : Skin.FADED);
        for (int i = 0; i < Attribute.values().length; i++) {
            Attribute a = Attribute.values()[i];
            int y = top + 58 + i * 20;
            Skin.emblem(g, a.key(), x, y + 2, 16);
            Skin.ink(g, Skin.fit(Component.translatable("dynasty.attribute." + a.key()), half - 60, Lettering.BOLD, Lettering.SMALL), x + 20, y + 5, Skin.INK);
            Skin.right(g, Lettering.TITLE.plain(Integer.toString(s.get(a))), x + half - 24, y + 5, Skin.INK, false);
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
        g.fill(sx - 8, top + 12, sx - 7, top + tall - 12, 0x60A8752A);
        if (studied == null) {
            Skin.ink(g, Lettering.CAPTION.key("dynasty.book.skills"), sx, top + 14, Skin.FADED);
            return;
        }
        Skin.emblem(g, studied.key(), sx, top + 9, 16);
        Skin.ink(g, Lettering.TITLE.key("dynasty.skill." + studied.key()), sx + 21, top + 11, Skin.WAX);
        int open = s.open(studied);
        Component state = open > 0 ? Lettering.SMALL.key("dynasty.book.perk.open", open)
                : s.taken(studied) >= Skill.PERKS ? Lettering.SMALL.key("dynasty.book.perk.all") : Lettering.SMALL.key("dynasty.book.perk.next", (int) s.get(studied), Skill.NODE * (s.taken(studied) + 1));
        Skin.ink(g, state, sx, top + 28, open > 0 ? Skin.WAX : Skin.FADED);
        // Threads between the pairs show the order in which they open.
        int step = perkTall();
        int across = sx + (skillsWide() - 6) / 2 + 2;
        for (int pair = 0; pair < Skill.PERKS / 2; pair++) {
            int y0 = top + PERKS + pair * step;
            boolean whole = s.taken(studied) >= 2 * (pair + 1);
            if (pair < Skill.PERKS / 2 - 1) {
                g.fill(across, y0 + step / 2, across + 2, y0 + step / 2 + step, whole ? 0xFF8D2C26 : 0x60A8752A);
            }
            g.fill(across - 2, y0 + (step - 4) / 2, across + 4, y0 + (step - 4) / 2 + 2, s.taken(studied) > 2 * pair ? 0xFF8D2C26 : 0x60A8752A);
        }
    }

    // ---- spells

    private void spells() {
        List<Skill> schools = schools();
        for (int row = 0; row < schools.size(); row++) {
            int column = 0;
            Skill school = schools.get(row);
            for (Spell s : Campaign.rules().spells().values().stream().filter(s -> s.school() == school).toList()) {
                boolean known = sheet().spells().contains(s.id());
                Area a = addRenderableWidget(new Area(left + 76 + column++ * 35, top + 34 + row * spellTall(), 33, 33, name(s), (g, area, lit) -> spell(g, area, s, lit),
                        () -> Known.wish(Wish.Kind.ARRANGE, s.id(), slot)));
                a.setTooltip(Tooltip.create(tip(s, known)));
                a.active = known;
            }
        }
        for (int i = 0; i < Sheet.WHEEL; i++) {
            int n = i;
            Area a = addRenderableWidget(new Area(wheelX() + Wheel.across(i) - 17, wheelY() + Wheel.down(i) - 17, 34, 34, Component.translatable("dynasty.book.slot", i + 1),
                    (g, area, lit) -> place(g, area, n, lit), () -> slot = n));
            List<String> wheel = sheet().wheel();
            if (i < wheel.size() && Campaign.rules().spells().get(wheel.get(i)) instanceof Spell s) {
                a.setTooltip(Tooltip.create(tip(s, true)));
            }
        }
    }

    /** Every school that has spells, in the order of the skills. */
    private static List<Skill> schools() {
        return Arrays.stream(Skill.values()).filter(k -> Campaign.rules().spells().values().stream().anyMatch(s -> s.school() == k)).toList();
    }

    private int spellTall() {
        return Math.min(39, (tall - 38) / schools().size());
    }

    private int wheelX() {
        return left + wide * 3 / 4 + 2;
    }

    private int wheelY() {
        return top + tall / 2 + 6;
    }

    private static Component tip(Spell s, boolean known) {
        var text = Component.empty().append(name(s).copy().withColor(Skin.GOLD)).append("\n")
                .append(Component.translatable("dynasty.hud.mana", (int) Math.round(s.cost(sheet(), Campaign.rules()))).withColor(0x9CCBF2)).append("\n")
                .append(Component.translatableWithFallback("dynasty.spell." + s.id() + ".text", s.text()));
        if (!known) {
            text.append("\n").append((s.needs() > sheet().get(s.school()) ? Component.translatable("dynasty.book.spell.needs", Component.translatable("dynasty.skill." + s.school().key()), (int) s.needs())
                    : Component.translatable("dynasty.book.spell.unknown")).withColor(Skin.DIM));
        }
        return Lettering.BODY.of(text);
    }

    private static Component name(Spell s) {
        return Component.translatableWithFallback("dynasty.spell." + s.id(), s.title());
    }

    private static void spell(GuiGraphicsExtractor g, Area a, Spell s, boolean lit) {
        boolean known = sheet().spells().contains(s.id());
        if (known) {
            Skin.well(g, a.getX(), a.getY(), 33, 33, sheet().wheel().contains(s.id()), lit);
        } else {
            g.outline(a.getX(), a.getY(), 33, 33, 0x50A8752A);
        }
        Skin.emblem(g, s.id(), a.getX(), a.getY(), 33, known ? -1 : 0x48605040);
    }

    private void place(GuiGraphicsExtractor g, Area a, int n, boolean lit) {
        List<String> wheel = sheet().wheel();
        String id = n < wheel.size() ? wheel.get(n) : "";
        if (n == slot || lit) {
            g.outline(a.getX(), a.getY(), 34, 34, n == slot ? Skin.GOLD : 0xFFB08A44);
        }
        if (id.isEmpty()) {
            Skin.emblem(g, "spell", a.getX() + 9, a.getY() + 9, 16, 0x50FFFFFF);
        } else {
            Skin.emblem(g, id, a.getX() + 1, a.getY() + 1, 32);
        }
    }

    private void drawSpells(GuiGraphicsExtractor g) {
        Skin.ink(g, Lettering.TITLE.key("dynasty.book.spells"), left + 14, top + 11, Skin.WAX);
        List<Skill> schools = schools();
        for (int row = 0; row < schools.size(); row++) {
            Skill k = schools.get(row);
            int y = top + 34 + row * spellTall();
            Skin.emblem(g, k.key(), left + 14, y + 1, 16);
            Skin.right(g, Lettering.BOLD.plain(Integer.toString((int) sheet().get(k))), left + 70, y + 5, Skin.INK, false);
            Skin.ink(g, Skin.fit(Component.translatable("dynasty.skill." + k.key()), 60, Lettering.SMALL), left + 14, y + 20, Skin.FADED);
        }
        Skin.sprite(g, "hud/wheel", wheelX() - 80, wheelY() - 80, 160, 160);
        Skin.centred(g, Lettering.SMALL.key(sheet().spells().isEmpty() ? "dynasty.book.no_spells.short" : "dynasty.book.wheel"), wheelX(), top + 13, Skin.FADED, false);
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
        Map<String, Troop> troops = Campaign.rules().troops();
        companyFrom = Math.clamp(companyFrom, 0, Math.max(0, rows() - rowsShown()));
        for (int i = 2 * companyFrom; i < Math.min(c.people().size(), 2 * (companyFrom + rowsShown())); i++) {
            Follower f = c.people().get(i);
            int x = cellX(i) + cellWide() - 20;
            int y = cellY(i) + (cellTall() - 18) / 2;
            Area home = addRenderableWidget(new Area(x, y, 17, 17, Component.translatable("dynasty.book.dismiss"), (g, a, lit) -> chip(g, a, "leave", lit),
                    () -> Known.wish(Wish.Kind.DISMISS, "", f.id())));
            home.setTooltip(Tooltip.create(Lettering.BODY.key("dynasty.book.dismiss.tip", f.name())));
            for (Troop next : Company.ready(f, troops)) {
                x -= 20;
                long cost = troops.get(f.kind()).promotion();
                Area up = addRenderableWidget(new Area(x, y, 17, 17, Component.translatable("dynasty.book.promote"), (g, a, lit) -> chip(g, a, arm(next.id()), lit),
                        () -> Known.wish(Wish.Kind.PROMOTE, next.id(), f.id())));
                up.setTooltip(Tooltip.create(Lettering.BODY.key("dynasty.book.promote.tip", Component.translatable("dynasty.troop." + next.id()), Coins.of(cost))));
                up.active = sheet().purse() >= cost;
            }
        }
    }

    /** @return emblem of what a soldier or a companion fights with */
    public static String arm(String kind) {
        Troop troop = Campaign.rules().troops().get(kind);
        if (kind.equals("evander")) {
            return "restoration";
        }
        var weapon = dev.dynasty.mod.combat.Combat.content().roles().get(troop == null ? kind : troop.role()).weapon().type();
        return weapon == dev.dynasty.combat.WeaponClass.BOW ? "archery" : weapon == dev.dynasty.combat.WeaponClass.TWO_HANDED ? "two_handed" : "shield";
    }

    private static void chip(GuiGraphicsExtractor g, Area a, String icon, boolean lit) {
        boolean promotes = !icon.equals("leave");
        g.fill(a.getX(), a.getY(), a.getX() + 17, a.getY() + 17, !a.active ? 0x40A8752A : lit ? 0xFF8A5E38 : promotes ? 0xFF6B4C30 : 0x60A8752A);
        g.outline(a.getX(), a.getY(), 17, 17, lit && a.active ? Skin.GOLD : promotes && a.active ? 0xFFD0A050 : 0x80A8752A);
        if (promotes) {
            Skin.emblem(g, icon, a.getX() + 2, a.getY() + 2, 13, a.active ? -1 : 0x70FFFFFF);
        } else {
            Skin.centred(g, Lettering.BOLD.plain("x"), a.getX() + 9, a.getY() + 4, lit ? Skin.PARCHMENT : Skin.INK, false);
        }
    }

    /** How low a row can get. A company that needs more room can be scrolled through. */
    private static final int LOWEST = 22;
    /** The first row that is shown. */
    private int companyFrom;

    /** Two to a row; the rows grow narrower as the company grows. */
    private int cellTall() {
        return Math.clamp((tall - 58) / Math.max(1, rows()), LOWEST, 34);
    }

    private static int rows() {
        return (Known.saga().company().people().size() + 1) / 2;
    }

    private int rowsShown() {
        return (tall - 58) / cellTall();
    }

    private int cellWide() {
        return (wide - 28) / 2;
    }

    private int cellX(int i) {
        return left + 12 + i % 2 * (cellWide() + 4);
    }

    private int cellY(int i) {
        return top + 36 + (i / 2 - companyFrom) * cellTall();
    }

    private void drawCompany(GuiGraphicsExtractor g) {
        Skin.ink(g, Lettering.TITLE.key("dynasty.book.company"), left + 14, top + 11, Skin.WAX);
        Company c = Known.saga().company();
        Map<String, Troop> troops = Campaign.rules().troops();
        int h = cellTall() - 2;
        boolean slim = h < 28;
        for (int i = 2 * companyFrom; i < Math.min(c.people().size(), 2 * (companyFrom + rowsShown())); i++) {
            Follower f = c.people().get(i);
            int x = cellX(i);
            int y = cellY(i);
            Skin.well(g, x, y, cellWide(), h, f.isCompanion(), false);
            int size = Math.min(20, h - 4);
            Skin.emblem(g, arm(f.kind()), x + 3, y + (h - size) / 2, size);
            int tx = x + size + 7;
            int room = cellWide() - size - 30 - 20 * Company.ready(f, troops).size();
            Skin.ink(g, Lettering.BOLD.plain(f.name()), tx, y + (slim ? 1 : 3), Skin.INK);
            Component role = f.isCompanion() ? Component.translatable("dynasty.role." + f.kind()) : Component.translatable("dynasty.troop." + f.kind());
            g.text(font, Skin.fit(role, room, Lettering.SMALL), tx, y + (slim ? 10 : 14), Skin.FADED, false);
            int health = Known.world().company().getOrDefault(f.id(), Math.round((float) f.health() * 100));
            // Where there is little room, health runs along the lower edge of the card and practice stands beside the name.
            int bar = y + h - (slim ? 1 : 6);
            int from = slim ? x + 1 : tx;
            int full = slim ? cellWide() - 2 : 60;
            g.fill(from, bar, from + full, bar + (slim ? 1 : 2), 0x40A8752A);
            g.fill(from, bar, from + Math.max(0, health) * full / 100, bar + (slim ? 1 : 2), 0xFFA02A24);
            Troop t = troops.get(f.kind());
            if (t != null && t.experience() > 0) {
                int px = slim ? x + cellWide() - 69 - 20 * Company.ready(f, troops).size() : tx + 64;
                int py = slim ? y + h / 2 - 1 : bar;
                g.fill(px, py, px + 40, py + 2, 0x40A8752A);
                g.fill(px, py, px + Math.min(40, 40 * f.experience() / t.experience()), py + 2, 0xFFA8752A);
            }
            if (f.isCompanion()) {
                int approval = Known.saga().approval(f.kind());
                Component trust = Lettering.SMALL.key("dynasty.book.trust", approval);
                int end = x + cellWide() - 25;
                Skin.ink(g, trust, end - Skin.width(trust), y + (slim ? 1 : 3), approval < 0 ? Skin.WAX : Skin.INK);
                if (g.mouseX() >= x && g.mouseX() < end && g.mouseY() >= y && g.mouseY() < y + h) {
                    g.setTooltipForNextFrame(font, font.split(Component.empty().append(Lettering.BODY.key("dynasty.companion." + f.kind())).append("\n")
                            .append(Lettering.BODY.key("dynasty.book.approval", approval).copy().withColor(Skin.GOLD)), 200), g.mouseX(), g.mouseY());
                }
            }
        }
        if (rows() > rowsShown()) {
            bar(g, left + wide - 9, top + 36, rowsShown() * cellTall() - 2, companyFrom, rowsShown(), rows());
        }
        if (c.people().isEmpty()) {
            Skin.paragraph(g, Component.translatable("dynasty.book.no_company"), Lettering.ITALIC, left + 16, top + 42, wide - 40, Skin.FADED, false);
        }
        Skin.ink(g, Lettering.SMALL.key("dynasty.book.company.count", c.soldiers(), Known.saga().rank().soldiers(), Coins.of(c.wages(troops))), left + 14, top + tall - 16, Skin.FADED);
    }

    // ---- realm

    private void drawRealm(GuiGraphicsExtractor g) {
        Topics.Court c = Known.court();
        if (c == null) {
            return;
        }
        Standing s = Known.saga().standing();
        int x = left + 14;
        int w = wide * 2 / 5 - 18;
        Skin.emblem(g, c.crown().isEmpty() ? "you" : "realm", x, top + 9, 26);
        Component who = !c.house().isEmpty() ? Component.translatable("dynasty.realm.sworn", c.house())
                : Component.translatable(c.crown().isEmpty() ? "dynasty.rank." + c.rank() : "dynasty.realm.hired");
        Skin.ink(g, Skin.fit(who, w - 32, Lettering.TITLE, Lettering.BOLD), x + 32, top + 10, Skin.WAX);
        Component rank = c.house().isEmpty() ? c.crown().isEmpty() ? Component.translatable("dynasty.realm.free") : Component.translatable("dynasty.realm.retainer", c.served() + 1, Coins.of(c.retainer()))
                : Component.translatable("dynasty.realm.oath", c.served());
        int under = Skin.paragraph(g, rank, Lettering.SMALL, x + 32, top + 24, w - 32, Skin.FADED, false);
        int y = Skin.paragraph(g, c.crown().isEmpty() ? Component.translatable("dynasty.realm.free.text") : Component.translatable("dynasty.realm.serves", c.crown(), c.ruler()),
                Lettering.ITALIC, x, Math.max(top + 42, under + 4), w, Skin.INK, false) + 5;
        y = worth(g, "honour", Integer.toString(s.honour()), y, w, Component.translatable("dynasty.realm.honour.tip"));
        y = worth(g, "influence", Integer.toString(s.influence()), y, w, Component.translatable("dynasty.realm.influence.tip"));
        y = worth(g, "renown", Integer.toString(sheet().renown()), y, w, Component.translatable("dynasty.realm.renown.tip", Rank.SELLSWORD.renown(), Rank.VASSAL.renown()));
        if (s.isHired()) {
            y = worth(g, "merit", Integer.toString(s.merit()), y, w, Component.translatable("dynasty.realm.merit.tip"));
        }
        y += 5;
        Skin.ink(g, Lettering.CAPTION.key("dynasty.realm.fiefs"), x, y, Skin.FADED);
        y += 13;
        if (c.fiefs().isEmpty()) {
            Skin.ink(g, Lettering.ITALIC.key("dynasty.realm.no_fiefs"), x, y, Skin.FADED);
        } else {
            for (Topics.Fief f : c.fiefs()) {
                if (y > top + tall - 34) {
                    break;
                }
                Skin.emblem(g, "village", x, y - 1, 16);
                Skin.ink(g, Skin.fit(Component.literal(f.name() + ", ").append(Component.translatable("dynasty.realm.tax." + f.tax())), w - 22, Lettering.BOLD, Lettering.SMALL), x + 20, y - 1, Skin.INK);
                Skin.ink(g, Skin.fit(Component.translatable("dynasty.realm.fief", f.loyalty(), f.prosperity()), w - 22, Lettering.SMALL), x + 20, y + 9, Skin.FADED);
                y += 21;
            }
            Skin.emblem(g, "tax", x, top + tall - 19, 12);
            Skin.ink(g, Skin.fit(Component.translatable("dynasty.realm.chest", Coins.of(c.chest())), w - 18, Lettering.SMALL), x + 16, top + tall - 16, Skin.INK);
        }
        lords(g, c, x + w + 16, wide - w - 42);
    }

    private int worth(GuiGraphicsExtractor g, String what, String value, int y, int w, Component tip) {
        int x = left + 14;
        Skin.emblem(g, what.equals("renown") ? "level" : what.equals("merit") ? "work" : what, x, y - 1, 13);
        Skin.ink(g, Lettering.BOLD.key("dynasty.realm." + what), x + 18, y + 1, Skin.INK);
        Skin.right(g, Lettering.TITLE.plain(value), x + w - 6, y + 1, Skin.INK, false);
        if (g.mouseX() >= x && g.mouseX() < x + w && g.mouseY() >= y - 1 && g.mouseY() < y + 14) {
            g.setTooltipForNextFrame(font, font.split(Lettering.BODY.of(tip), 200), g.mouseX(), g.mouseY());
        }
        return y + 16;
    }

    private void lords(GuiGraphicsExtractor g, Topics.Court c, int x, int w) {
        g.fill(x - 9, top + 12, x - 8, top + tall - 12, 0x60A8752A);
        Skin.ink(g, Lettering.CAPTION.key("dynasty.realm.lords"), x, top + 14, Skin.FADED);
        if (c.lords().isEmpty()) {
            Skin.paragraph(g, Component.translatable("dynasty.realm.no_lords"), Lettering.ITALIC, x, top + 30, w, Skin.FADED, false);
        }
        int y = top + 28;
        // Whoever knows many lords reads their realm by pointing at them; otherwise there is room for all of it.
        boolean slim = c.lords().size() * 39 > tall - 40;
        int h = slim ? 27 : 37;
        for (Topics.Acquaintance l : c.lords()) {
            if (y > top + tall - h - 5) {
                break;
            }
            Skin.well(g, x - 2, y, w + 4, h, l.crown().equals(c.crown()), false);
            Skin.emblem(g, l.crown().equals(c.crown()) ? "crown" : "rider", x + 1, y + (h - 16) / 2, 16);
            Skin.ink(g, Lettering.BOLD.plain(l.name()), x + 21, y + 3, Skin.INK);
            Component about = Component.translatable("dynasty.realm.lord", l.crown(), Component.translatable(l.trait().substring(1)), l.where().show());
            if (slim) {
                g.text(font, Skin.fit(l.where().show(), w - 24, Lettering.SMALL), x + 21, y + 14, Skin.FADED, false);
                if (g.mouseX() >= x && g.mouseX() < x + w && g.mouseY() >= y && g.mouseY() < y + h) {
                    g.setTooltipForNextFrame(font, font.split(Lettering.BODY.of(about), 200), g.mouseX(), g.mouseY());
                }
            } else {
                var lines = font.split(Lettering.SMALL.of(about), w - 24);
                for (int i = 0; i < Math.min(2, lines.size()); i++) {
                    g.text(font, lines.get(i), x + 21, y + 14 + i * 10, Skin.FADED, false);
                }
            }
            // From dislike on the left to friendship on the right.
            int mid = x + w - 32;
            g.fill(mid - 25, y + 7, mid + 25, y + 9, 0x40A8752A);
            int to = l.opinion() / 4;
            g.fill(Math.min(mid, mid + to), y + 6, Math.max(mid, mid + to), y + 10, to < 0 ? Skin.bad() : Skin.good());
            g.fill(mid, y + 5, mid + 1, y + 11, Skin.INK);
            y += h + 2;
        }
    }

    // ---- journal

    private void journal() {
        List<Tales.Tale> tales = Tales.all();
        if (!story.equals(Milestones.ROAD) && tales.stream().noneMatch(t -> t.id().equals(story))) {
            Tales.Tale now = Tales.followed();
            story = now != null ? now.id() : tales.isEmpty() ? Milestones.ROAD : tales.getFirst().id();
        }
        tales.addFirst(Milestones.tale());
        int y = top + 34;
        int w = wide / 3 - 20;
        // The rows move closer together before one of them is left out.
        int row = Math.clamp((tall - 40) / tales.size(), 15, 20);
        for (Tales.Tale t : tales) {
            if (y > top + tall - row - 4) {
                break;
            }
            addRenderableWidget(new Area(left + 12, y, w, row - 2, t.title(), (g, a, lit) -> tale(g, a, t, lit), () -> {
                story = t.id();
                rebuildWidgets();
            }));
            y += row;
        }
        tales.stream().filter(t -> t.id().equals(story) && t.state() == QuestLog.State.ACTIVE && !story.equals(Milestones.ROAD)).findFirst().ifPresent(t -> {
            int x = left + wide - 124;
            if (t.work()) {
                addRenderableWidget(new OakButton(x, top + tall - 32, 110, Component.translatable("dynasty.journal.abandon"), () -> Known.wish(Wish.Kind.ABANDON, t.id(), 0)));
            } else if (!t.id().equals(Tales.NEXT) && !t.id().equals(Known.saga().quests().followed())) {
                addRenderableWidget(new OakButton(x, top + tall - 32, 110, Component.translatable("dynasty.journal.follow"), () -> Known.wish(Wish.Kind.FOLLOW, t.id(), 0)));
            }
        });
    }

    private void tale(GuiGraphicsExtractor g, Area a, Tales.Tale t, boolean lit) {
        Skin.well(g, a.getX(), a.getY(), a.getWidth(), a.getHeight(), t.id().equals(story), lit);
        Skin.emblem(g, t.icon(), a.getX() + 2, a.getY() + (a.getHeight() - 14) / 2, 14);
        int ink = t.state() == QuestLog.State.ACTIVE ? Skin.INK : 0xFF9A8768;
        int room = a.getWidth() - 22;
        var whole = font.split(Lettering.BOLD.of(t.title()), room);
        var small = font.split(Lettering.SMALL.of(t.title()), room);
        if (whole.size() > 1 && a.getHeight() >= 17) {
            // What notices are called rarely fits into one line; written small, there is room for two.
            for (int i = 0; i < Math.min(2, small.size()); i++) {
                g.text(font, small.get(i), a.getX() + 19, a.getY() + (small.size() > 1 ? 1 + i * 8 : 5), ink, false);
            }
        } else {
            g.text(font, Skin.fit(t.title(), room, Lettering.BOLD, Lettering.SMALL), a.getX() + 19, a.getY() + (a.getHeight() - 9) / 2, ink, false);
        }
    }

    private void drawJournal(GuiGraphicsExtractor g) {
        Skin.ink(g, Lettering.TITLE.key("dynasty.book.journal"), left + 14, top + 11, Skin.WAX);
        int x = left + wide / 3 + 6;
        int w = wide - (x - left) - 16;
        g.fill(x - 8, top + 12, x - 7, top + tall - 12, 0x60A8752A);
        List<Tales.Tale> tales = new ArrayList<>(Tales.all());
        if (story.equals(Milestones.ROAD)) {
            Milestones.draw(g, x, top + 14, w, top + tall - 10);
            return;
        }
        if (tales.isEmpty()) {
            Skin.paragraph(g, Component.translatable("dynasty.journal.empty"), Lettering.ITALIC, left + 16, top + 40, wide / 3 - 30, Skin.FADED, false);
        }
        tales.stream().filter(t -> t.id().equals(story)).findFirst().ifPresent(t -> {
            int y = top + 14;
            for (var line : Skin.lines(t.title(), Lettering.TITLE, w)) {
                g.text(font, line, x, y, Skin.WAX, false);
                y += Lettering.TITLE.line();
            }
            if (t.id().equals(Tales.NEXT)) {
                drawNext(g, x, y + 5, w);
                return;
            }
            y = Skin.paragraph(g, t.text(), Lettering.BODY, x, y + 5, w, Skin.INK, false) + 7;
            for (Tales.Goal goal : t.goals()) {
                Skin.emblem(g, goal.done() ? "done" : "side", x, y - 1, 11);
                y = Skin.paragraph(g, goal.text(), Lettering.BOLD, x + 15, y, w - 15, goal.done() ? Skin.FADED : Skin.INK, false) + 3;
            }
        });
    }

    private void drawNext(GuiGraphicsExtractor g, int x, int y, int w) {
        for (Topics.Lead l : Known.world().leads()) {
            int tallest = (Skin.lines(l.text().show(), Lettering.BOLD, w - 15).size()) * Lettering.BOLD.line() + Skin.lines(l.how().show(), Lettering.SMALL, w - 15).size() * Lettering.SMALL.line();
            if (y + tallest > top + tall - 10) {
                break;
            }
            Skin.emblem(g, "side", x, y - 1, 11);
            y = Skin.paragraph(g, l.text().show(), Lettering.BOLD, x + 15, y, w - 15, Skin.INK, false);
            y = Skin.paragraph(g, l.how().show(), Lettering.SMALL, x + 15, y, w - 15, Skin.FADED, false) + 6;
        }
    }

    // ---- guide

    private static final int ENTRIES = 122;

    /** The first line that is shown of what the guide says, and what it says it about. */
    private int guideFrom;
    /** The first subject in the list that is shown. */
    private int entriesFrom;
    private Lore guided;

    /** Room for a line of small letters and its emblem. What does not fit then has to be scrolled to. */
    private int entryTall() {
        return Math.clamp((tall - 36) / Lore.values().length, 12, 17);
    }

    private int entriesShown() {
        return Math.min(Lore.values().length, (tall - 36) / entryTall());
    }

    private void guide() {
        int row = entryTall();
        if (guided == null) {
            // The book opens where one was sent to.
            entriesFrom = Lore.latest().ordinal() - entriesShown() / 2;
        }
        entriesFrom = Math.clamp(entriesFrom, 0, Lore.values().length - entriesShown());
        for (Lore l : List.of(Lore.values()).subList(entriesFrom, entriesFrom + entriesShown())) {
            addRenderableWidget(new Area(left + 12, top + 28 + (l.ordinal() - entriesFrom) * row, ENTRIES, row - 1, l.title(), (g, a, lit) -> entry(g, a, l, lit), () -> Lore.latest(l)));
        }
        addRenderableWidget(new OakButton(left + wide - 124, top + tall - 30, 110, Component.translatable("dynasty.guide.again"), () -> {
            Hints.again();
            onClose();
        }));
    }

    private static void entry(GuiGraphicsExtractor g, Area a, Lore l, boolean lit) {
        Skin.well(g, a.getX(), a.getY(), a.getWidth(), a.getHeight(), l == Lore.latest(), lit);
        int size = Math.min(12, a.getHeight() - 1);
        Skin.emblem(g, l.icon(), a.getX() + 3, a.getY() + (a.getHeight() - size) / 2, size);
        Skin.ink(g, Skin.fit(l.title(), a.getWidth() - 20, Lettering.SMALL), a.getX() + 18, a.getY() + (a.getHeight() - 8) / 2, Skin.INK);
    }

    private void drawGuide(GuiGraphicsExtractor g) {
        Skin.ink(g, Lettering.TITLE.key("dynasty.guide"), left + 14, top + 11, Skin.WAX);
        int x = left + ENTRIES + 24;
        g.fill(x - 8, top + 12, x - 7, top + tall - 12, 0x60A8752A);
        if (entriesShown() < Lore.values().length) {
            bar(g, x - 8, top + 28, entriesShown() * entryTall() - 1, entriesFrom, entriesShown(), Lore.values().length);
        }
        Skin.ink(g, Lettering.TITLE.of(Lore.latest().title()), x, top + 14, Skin.WAX);
        List<FormattedCharSequence> lines = told();
        int fit = guideFit();
        // Another subject begins at its beginning.
        guideFrom = guided == Lore.latest() ? Math.clamp(guideFrom, 0, Math.max(0, lines.size() - fit)) : 0;
        guided = Lore.latest();
        int y = top + 30;
        for (var line : lines.subList(guideFrom, Math.min(lines.size(), guideFrom + fit))) {
            g.text(font, line, x, y, Skin.INK, false);
            y += Lettering.BODY.line();
        }
        if (lines.size() > fit) {
            bar(g, left + wide - 10, top + 30, fit * Lettering.BODY.line(), guideFrom, fit, lines.size());
        }
    }

    /** Shows how much of a list there is above and below what one sees of it. */
    private static void bar(GuiGraphicsExtractor g, int x, int y, int high, int from, int shown, int all) {
        int part = Math.max(12, high * shown / all);
        int at = y + (high - part) * from / (all - shown);
        g.fill(x, y, x + 2, y + high, 0x40A8752A);
        g.fill(x, at, x + 2, at + part, 0xFFA8752A);
    }

    private List<FormattedCharSequence> told() {
        return Skin.lines(Lore.latest().text(), Lettering.BODY, wide - ENTRIES - 38);
    }

    /** How many lines there is room for above the button. */
    private int guideFit() {
        return (tall - 64) / Lettering.BODY.line();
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
                case BELONGINGS -> holdings.draw(g);
                case JOURNAL -> drawJournal(g);
                case REALM -> {
                    if (Known.throne().realm().isEmpty()) {
                        drawRealm(g);
                    } else {
                        throne.draw(g, sheet().renown());
                    }
                }
                case CROWNS -> crowns.draw(g);
                case MAP -> Atlas.draw(g, left + 8, top + 8, wide - 16, tall - 16);
                case GUIDE -> drawGuide(g);
            }
        }
        super.extractRenderState(g);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        for (Page p : List.of(Page.CHARACTER, Page.BELONGINGS, Page.JOURNAL, Page.MAP, Page.GUIDE)) {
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
        if (page == Page.REALM && !Known.throne().realm().isEmpty() && throne.scroll(dy)) {
            rebuildWidgets();
            return true;
        }
        if (page == Page.BELONGINGS && holdings.scroll(dy)) {
            rebuildWidgets();
            return true;
        }
        if (page == Page.COMPANY) {
            int next = Math.clamp(companyFrom - (int) Math.signum(dy), 0, Math.max(0, rows() - rowsShown()));
            if (next != companyFrom) {
                companyFrom = next;
                Chimes.tick();
                rebuildWidgets();
            }
            return true;
        }
        if (page == Page.GUIDE && x < left + ENTRIES + 16) {
            int next = Math.clamp(entriesFrom - (int) Math.signum(dy) * 2, 0, Lore.values().length - entriesShown());
            if (next != entriesFrom) {
                entriesFrom = next;
                Chimes.tick();
                rebuildWidgets();
            }
            return true;
        }
        if (page == Page.GUIDE) {
            int next = Math.clamp(guideFrom - (int) Math.signum(dy) * 2, 0, Math.max(0, told().size() - guideFit()));
            if (next != guideFrom) {
                guideFrom = next;
                Chimes.tick();
            }
            return true;
        }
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
