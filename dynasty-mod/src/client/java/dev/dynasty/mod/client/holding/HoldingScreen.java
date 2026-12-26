package dev.dynasty.mod.client.holding;

import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.sound.Chimes;
import dev.dynasty.mod.client.ui.Area;
import dev.dynasty.mod.client.ui.Coins;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.OakButton;
import dev.dynasty.mod.client.ui.Skin;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.net.Wish;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;

/** The books of a village, a castle or a town: how it fares, what stands there, what could, who looks after it, and what waits for a word from its lord. */
public final class HoldingScreen extends Screen {
    /** What the books are divided into. */
    private enum Page {
        STATE("look"),
        MATTER("quest"),
        BUILD("housing"),
        HOUSES("holding"),
        ORDERS("order"),
        GOVERNOR("crown"),
        STORES("timber");

        private final String icon;

        Page(String icon) {
            this.icon = icon;
        }

        private String key() {
            return "dynasty.holding.page." + name().toLowerCase(Locale.ROOT);
        }
    }

    private static final int HEAD = 34;
    private static final int TABS = 84;
    private static final int TAB = 21;
    private static final int LIST = 132;
    private static final int LINE = 17;
    private static final int LOW = 13;
    /** Pence that go into the chest at a press. */
    private static final List<Integer> SUMS = List.of(1000, 10000);

    private static Page page = Page.STATE;

    private Topics.Holding now;
    private String project = "";
    private String blueprint = "";
    private int crew = 4;
    private int house = -1;
    private String official = "";
    /** Number of the building that will be pulled down if the player presses again. */
    private int sure = -1;
    private int left;
    private int top;
    private int wide;
    private int tall;
    private int from;

    private HoldingScreen(Topics.Holding now) {
        super(Component.literal(now.name()));
        this.now = now;
    }

    /**
     * Opens the books, or brings them up to date.
     *
     * @param client client
     * @param now what is in them
     */
    public static void show(Minecraft client, Topics.Holding now) {
        if (client.gui.screen() instanceof HoldingScreen s) {
            if (s.now.id() != now.id()) {
                client.gui.setScreen(new HoldingScreen(now));
            } else {
                s.now = now;
                s.rebuildWidgets();
            }
        } else if (now.open()) {
            // Whatever waits for an answer comes first.
            page = now.matter() != null ? Page.MATTER : page == Page.MATTER ? Page.STATE : page;
            client.gui.setScreen(new HoldingScreen(now));
            Chimes.page();
        }
    }

    private void order(String words) {
        Known.wish(Wish.Kind.RULE, words, 0);
    }

    private void rule(String verb, String rest) {
        order(verb + " " + now.id() + (rest.isEmpty() ? "" : " " + rest));
    }

    @Override
    public void onClose() {
        order("close");
        super.onClose();
    }

    // ---- laying the page out

    private int x() {
        return left + TABS + 18;
    }

    private int right() {
        return left + wide - 14;
    }

    private int y() {
        return top + HEAD + 6;
    }

    private int foot() {
        return top + tall - 32;
    }

    @Override
    protected void init() {
        wide = Math.min(476, width - 12);
        tall = Math.min(256, height - 12);
        left = (width - wide) / 2;
        top = (height - tall) / 2;
        if (page == Page.MATTER && now.matter() == null) {
            page = Page.STATE;
        }
        int y = y();
        for (Page p : Page.values()) {
            if (p == Page.MATTER && now.matter() == null) {
                continue;
            }
            addRenderableWidget(new Area(left + 10, y, TABS - 4, TAB - 2, Component.translatable(p.key()), (g, a, lit) -> tab(g, a, p, lit), () -> turn(p)));
            y += TAB;
        }
        addRenderableWidget(new OakButton(left + 9, top + tall - 28, TABS - 2, Component.translatable("dynasty.counter.leave"), this::onClose));
        if (now.places().size() > 1) {
            int i = 0;
            while (now.places().get(i).id() != now.id()) {
                i++;
            }
            int next = now.places().get((i + 1) % now.places().size()).id();
            Component name = Component.translatable("dynasty.holding.next", now.places().get((i + 1) % now.places().size()).name());
            int w = Skin.width(Lettering.SMALL.of(name)) + 12;
            addRenderableWidget(new Area(left + 38 + Skin.width(Lettering.TITLE.of(title)) + 10, top + 9, w, 14, name, (g, a, lit) -> {
                Skin.well(g, a.getX(), a.getY(), a.getWidth(), a.getHeight(), false, lit);
                Skin.ink(g, Lettering.SMALL.of(name), a.getX() + 6, a.getY() + 3, Skin.FADED);
            }, () -> order("open " + next)));
        }
        switch (page) {
            case MATTER -> placeMatter();
            case BUILD -> placeBuild();
            case HOUSES -> placeHouses();
            case ORDERS -> placeOrders();
            case GOVERNOR -> placeGovernor();
            case STORES -> placeStores();
            default -> {
            }
        }
    }

    private void turn(Page p) {
        page = p;
        from = 0;
        sure = -1;
        rebuildWidgets();
        Chimes.page();
    }

    private int fits() {
        return Math.max(1, (top + tall - 12 - y()) / LINE);
    }

    /** One of a list on the left of the page. */
    private Area entry(int row, Component name, String icon, boolean chosen, Component note, int ink, Runnable action) {
        if (row < from || row >= from + fits()) {
            return null;
        }
        return addRenderableWidget(new Area(x(), y() + (row - from) * LINE, LIST, LINE - 1, name, (g, a, lit) -> {
            Skin.well(g, a.getX(), a.getY(), a.getWidth(), a.getHeight(), chosen, lit);
            Skin.emblem(g, icon, a.getX() + 2, a.getY() + 2, 12);
            int room = a.getWidth() - 24 - Skin.width(note);
            List<FormattedCharSequence> cut = Skin.lines(name, Lettering.BOLD, room);
            g.text(font, cut.getFirst(), a.getX() + 18, a.getY() + 4, ink, false);
            Skin.right(g, note, a.getX() + a.getWidth() - 5, a.getY() + 4, Skin.FADED, false);
        }, action));
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double across, double down) {
        int all = page == Page.BUILD ? now.projects().size() : page == Page.HOUSES ? now.houses().size() : page == Page.GOVERNOR ? now.candidates().size() + 1 : 0;
        int next = Math.clamp(from - (int) Math.signum(down), 0, Math.max(0, all - fits()));
        if (next != from) {
            from = next;
            rebuildWidgets();
            Chimes.tick();
        }
        return true;
    }

    private int detail() {
        return x() + LIST + 12;
    }

    private int detailWide() {
        return right() - detail();
    }

    private OakButton button(int x, int y, int w, Component label, boolean can, Runnable action) {
        OakButton b = addRenderableWidget(new OakButton(x, y, w, label, action));
        b.active = can;
        return b;
    }

    /** Orders that somebody has to give in person. */
    private boolean present() {
        return now.here();
    }

    /** Orders a governor can carry out as well. */
    private boolean reaches() {
        return now.here() || now.governor() != null;
    }

    // ---- what waits for a decision

    private static String matter(Topics.Matter m) {
        return "dynasty.matter." + m.id();
    }

    private void placeMatter() {
        Topics.Matter m = now.matter();
        int w = right() - x();
        int y = y() + 16 + Skin.lines(Component.translatable(matter(m) + ".text", now.name()), Lettering.BODY, w).size() * Lettering.BODY.line() + 8;
        for (int i = 0; i < m.options().size(); i++) {
            Topics.Option o = m.options().get(i);
            int choice = i;
            int high = 15 + Skin.lines(Component.translatable(matter(m) + "." + o.id() + ".text"), Lettering.SMALL, w - 16).size() * Lettering.SMALL.line() + 12;
            Area a = addRenderableWidget(new Area(x(), y, w, high, Component.translatable(matter(m) + "." + o.id()), (g, area, lit) -> option(g, area, m, o, lit), () -> {
                rule("decide", Integer.toString(choice));
                Chimes.click();
            }));
            a.active = o.refusal().isEmpty() && reaches();
            y += high + 4;
        }
    }

    private void option(GuiGraphicsExtractor g, Area a, Topics.Matter m, Topics.Option o, boolean lit) {
        int x = a.getX() + 8;
        int w = a.getWidth() - 16;
        Skin.well(g, a.getX(), a.getY(), a.getWidth(), a.getHeight(), false, lit);
        int ink = a.active ? Skin.INK : 0xFF9A8768;
        Skin.ink(g, Lettering.BOLD.key(matter(m) + "." + o.id()), x, a.getY() + 4, ink);
        MutableComponent price = Component.empty();
        if (o.coin() > 0) {
            price.append(Coins.of(o.coin()));
        }
        o.goods().forEach((good, n) -> price.append(price.getSiblings().isEmpty() ? "" : ", ").append(Component.translatable("dynasty.holding.goods", n, Component.translatable("dynasty.good." + good))));
        Skin.right(g, Lettering.SMALL.of(price), a.getX() + a.getWidth() - 8, a.getY() + 4, o.refusal().isEmpty() ? Skin.FADED : Skin.bad(), false);
        int y = Skin.paragraph(g, Component.translatable(matter(m) + "." + o.id() + ".text"), Lettering.SMALL, x, a.getY() + 15, w, Skin.FADED, false);
        Component chance = !o.refusal().isEmpty() ? Component.translatable("dynasty.holding.no." + o.refusal())
                : o.odds() < 0 ? Component.translatable("dynasty.holding.certain") : Component.translatable("dynasty.holding.odds", o.odds());
        Skin.ink(g, Lettering.SMALL.of(chance), x, y + 1, !o.refusal().isEmpty() || o.odds() >= 0 && o.odds() < 40 ? Skin.bad() : o.odds() < 0 ? Skin.FADED : Skin.good());
        if (!o.skill().isEmpty() && o.odds() >= 0) {
            Skin.right(g, Lettering.SMALL.key("dynasty.holding.helps", Component.translatable("dynasty.holding.skill." + o.skill())), a.getX() + a.getWidth() - 8, y + 1, Skin.FADED, false);
        }
    }

    private void drawMatter(GuiGraphicsExtractor g) {
        Topics.Matter m = now.matter();
        Skin.ink(g, Lettering.CAPTION.key(matter(m)), x(), y(), Skin.WAX);
        Skin.right(g, Lettering.SMALL.key(!reaches() ? "dynasty.holding.come" : m.days() > 1 ? "dynasty.holding.days" : "dynasty.holding.today", m.days()), right(), y() + 1, Skin.FADED, false);
        Skin.paragraph(g, Component.translatable(matter(m) + ".text", now.name()), Lettering.BODY, x(), y() + 16, right() - x(), Skin.INK, false);
    }

    // ---- what can be built

    private Topics.Project project() {
        return now.projects().stream().filter(p -> p.id().equals(project)).findFirst().orElse(now.projects().getFirst());
    }

    private Topics.Plan blueprint(Topics.Project p) {
        return p.plans().stream().filter(b -> b.id().equals(blueprint)).findFirst().orElse(p.plans().getFirst());
    }

    private void placeBuild() {
        Topics.Project p = project();
        int row = 0;
        for (Topics.Project o : now.projects()) {
            boolean full = o.have() >= o.most();
            Area line = entry(row++, building(o.id()), o.id(), o == p, Lettering.SMALL.plain(o.have() + "/" + o.most()), full ? 0xFF9A8768 : Skin.INK, () -> {
                project = o.id();
                rebuildWidgets();
            });
            if (line != null && isTight()) {
                line.setTooltip(Tooltip.create(Component.translatable("dynasty.building." + o.id() + ".text")));
            }
        }
        int x = detail();
        int w = detailWide();
        int half = (w - 4) / 2;
        boolean free = p.have() < p.most() && present();
        if (!p.plans().isEmpty()) {
            Topics.Plan b = blueprint(p);
            Topics.Crew c = b.crews().stream().filter(k -> k.hands() == crew).findFirst().orElseThrow();
            if (p.plans().size() > 1) {
                int each = (w - 4 * (p.plans().size() - 1)) / p.plans().size();
                for (int i = 0; i < p.plans().size(); i++) {
                    Topics.Plan o = p.plans().get(i);
                    chip(x + i * (each + 4), foot() - 40, each, Component.translatable("dynasty.holding.plan", i + 1), o == b, () -> blueprint = o.id());
                }
            }
            int third = (w - 8) / 3;
            for (int i = 0; i < b.crews().size(); i++) {
                int hands = b.crews().get(i).hands();
                chip(x + i * (third + 4), foot() - 20, third, isTight() ? Component.translatable("dynasty.holding.hands", hands) : Component.translatable("dynasty.holding.crew", hands), hands == crew, () -> crew = hands);
            }
            boolean busy = now.houses().stream().filter(h -> h.state().equals("raising")).count() >= now.sites();
            OakButton go = button(x, foot(), half, Component.translatable("dynasty.holding.choose"),
                    free && !busy && b.lacking().isEmpty() && now.chest() + now.purse() >= b.materials() + c.wages(), () -> Siting.plan(now.id(), p.id(), b.id(), crew));
            if (busy) {
                go.setTooltip(Tooltip.create(Component.translatable("dynasty.holding.no.sites")));
            }
        }
        button(x + half + 4, foot(), half, Component.translatable("dynasty.holding.enter"), free, () -> Siting.mark(now.id(), p.id()))
                .setTooltip(Tooltip.create(Component.translatable("dynasty.holding.enter.text")));
    }

    private void chip(int x, int y, int w, Component label, boolean on, Runnable action) {
        addRenderableWidget(new Area(x, y, w, 15, label, (g, a, lit) -> {
            Skin.well(g, a.getX(), a.getY(), a.getWidth(), a.getHeight(), on, lit);
            Skin.centred(g, Lettering.SMALL.of(label), a.getX() + a.getWidth() / 2, a.getY() + 4, on ? Skin.INK : Skin.FADED, false);
        }, () -> {
            action.run();
            rebuildWidgets();
        }));
    }

    private void drawBuild(GuiGraphicsExtractor g) {
        Topics.Project p = project();
        int x = detail();
        int w = detailWide();
        int y = heading(g, p.id(), building(p.id()), x);
        if (!isTight()) {
            y = Skin.paragraph(g, Component.translatable("dynasty.building." + p.id() + ".text"), Lettering.SMALL, x, y, w, Skin.FADED, false) + 3;
        }
        y = effects(g, p.effects(), x, y, w, isTight() ? 1 : 2) + 2;
        MutableComponent needs = Component.empty();
        p.needs().forEach((kind, n) -> needs.append(needs.getSiblings().isEmpty() ? "" : ", ").append(fitting(kind, n)));
        y = Skin.paragraph(g, Component.translatable("dynasty.holding.needs", needs), Lettering.SMALL, x, y, w, Skin.INK, false) + 4;
        if (p.plans().isEmpty()) {
            return;
        }
        Topics.Plan b = blueprint(p);
        Topics.Crew c = b.crews().stream().filter(k -> k.hands() == crew).findFirst().orElseThrow();
        y = goods(g, b, x, y, w) + 1;
        if (!b.lacking().isEmpty()) {
            Skin.paragraph(g, Component.translatable("dynasty.holding.unsold"), Lettering.SMALL, x, y, w, Skin.WAX, false);
        } else {
            long all = b.materials() + c.wages();
            Skin.ink(g, Skin.fit(Component.translatable("dynasty.holding.price", Coins.of(all), time(c.hours())), w, Lettering.SMALL), x, y, now.chest() + now.purse() >= all ? Skin.INK : Skin.bad());
            Skin.ink(g, Skin.fit(Component.translatable("dynasty.holding.after", Coins.of(p.upkeep())), w, Lettering.SMALL), x, y + Lettering.SMALL.line(), Skin.FADED);
        }
    }

    /** Whether there is only room for what one has to know. */
    private boolean isTight() {
        return tall < 250;
    }

    private static Component time(int hours) {
        return hours < 24 ? Component.translatable("dynasty.holding.hours", hours) : Component.translatable("dynasty.holding.time", hours / 24, hours % 24);
    }

    private static Component building(String id) {
        return Component.translatable("dynasty.building." + id);
    }

    private static Component fitting(String kind, int n) {
        return Component.translatable("dynasty.fitting.count", n, Component.translatable("dynasty.fitting." + kind));
    }

    private int heading(GuiGraphicsExtractor g, String icon, Component name, int x) {
        Skin.emblem(g, icon, x, y() - 1, 16);
        Skin.ink(g, Skin.fit(name, right() - x - 21, Lettering.CAPTION, Lettering.BOLD), x + 21, y() + 3, Skin.WAX);
        return y() + 19;
    }

    /** What something changes, good in green and bad in red, as many to a line as fit. Without words if there would be too many lines. */
    private static int effects(GuiGraphicsExtractor g, Map<String, Double> effects, int x, int y, int w, int most) {
        int end = effects(null, effects, x, y, w, true);
        return effects(g, effects, x, y, w, end - y <= most * LOW);
    }

    /** @param g canvas; null only to measure */
    private static int effects(GuiGraphicsExtractor g, Map<String, Double> effects, int x, int y, int w, boolean words) {
        int at = x;
        for (Map.Entry<String, Double> e : effects.entrySet()) {
            Component text = Lettering.SMALL.of(words ? effect(e.getKey(), e.getValue()) : Component.literal(number(e.getKey(), e.getValue())));
            int room = Skin.width(text) + 17;
            if (at > x && at + room > x + w) {
                at = x;
                y += LOW;
            }
            if (g != null) {
                Skin.emblem(g, "boon_" + e.getKey(), at, y - 2, 12);
                Skin.ink(g, text, at + 14, y, e.getValue() > 0 ? Skin.good() : Skin.bad());
            }
            at += room + 4;
        }
        return effects.isEmpty() ? y : y + LOW;
    }

    private static String number(String key, double value) {
        boolean share = key.equals("levy") || key.equals("harvest") || key.equals("craft") || key.equals("dues");
        double shown = share ? value * 100 : value;
        return (shown > 0 ? "+" : "") + (Math.abs(shown - Math.rint(shown)) < 0.05 ? Long.toString(Math.round(shown)) : String.format(Locale.ROOT, "%.1f", shown)) + (share ? "%" : "");
    }

    /**
     * @param key what changes
     * @param value by how much
     * @return both in words
     */
    public static Component effect(String key, double value) {
        return Component.translatable("dynasty.boon", number(key, value), Component.translatable("dynasty.boon." + key));
    }

    /** Goods, each with its picture; those nobody sells in red. */
    private static int goods(GuiGraphicsExtractor g, Topics.Plan b, int x, int y, int w) {
        int at = x;
        for (Map.Entry<String, Integer> e : b.goods().entrySet()) {
            Component text = Lettering.BOLD.plain(Integer.toString(e.getValue()));
            int room = Skin.width(text) + 15;
            if (at > x && at + room > x + w) {
                at = x;
                y += LOW;
            }
            Skin.emblem(g, e.getKey(), at, y - 2, 12);
            Skin.ink(g, text, at + 14, y, b.lacking().containsKey(e.getKey()) ? Skin.bad() : Skin.INK);
            at += room + 6;
        }
        return y + LOW;
    }

    // ---- what stands

    private Topics.House house() {
        return now.houses().stream().filter(h -> h.id() == house).findFirst().orElse(now.houses().isEmpty() ? null : now.houses().getFirst());
    }

    private void placeHouses() {
        Topics.House h = house();
        int row = 0;
        for (Topics.House o : now.houses()) {
            Component note = o.state().equals("raising") ? Lettering.SMALL.plain(o.percent() + "%") : Component.empty();
            entry(row++, building(o.function()), o.function(), o == h, note, o.state().equals("broken") ? Skin.bad() : Skin.INK, () -> {
                house = o.id();
                sure = -1;
                rebuildWidgets();
            });
        }
        if (h != null) {
            String what = h.byHand() ? "dynasty.holding.forget" : "dynasty.holding.raze";
            button(detail(), foot(), detailWide(), Component.translatable(sure == h.id() ? what + ".sure" : what), present(), () -> {
                if (sure == h.id()) {
                    rule("strike", Integer.toString(h.id()));
                    sure = -1;
                } else {
                    sure = h.id();
                    rebuildWidgets();
                }
            });
        }
    }

    private void drawHouses(GuiGraphicsExtractor g) {
        Topics.House h = house();
        if (h == null) {
            Skin.paragraph(g, Component.translatable("dynasty.holding.houses.none"), Lettering.ITALIC, x(), y(), right() - x(), Skin.FADED, false);
            return;
        }
        int x = detail();
        int w = detailWide();
        int y = heading(g, h.function(), building(h.function()), x);
        y = Skin.paragraph(g, Component.translatable("dynasty.holding.house." + (h.byHand() ? "own" : "crew")), Lettering.SMALL, x, y, w, Skin.FADED, false) + 4;
        switch (h.state()) {
            case "raising" -> {
                bar(g, x, y, w, h.percent(), 0xFFA8752A);
                y = Skin.paragraph(g, Component.translatable("dynasty.holding.house.raising", h.percent(), time(h.hours())), Lettering.BODY, x, y + 9, w, Skin.INK, false);
            }
            case "broken" -> {
                MutableComponent lacks = Component.empty();
                h.lacks().forEach((kind, n) -> lacks.append(lacks.getSiblings().isEmpty() ? "" : ", ").append(fitting(kind, n)));
                y = Skin.paragraph(g, h.lacks().isEmpty() ? Component.translatable("dynasty.holding.house.broken") : Component.translatable("dynasty.holding.house.lacks", lacks), Lettering.BODY, x, y, w, Skin.WAX, false);
            }
            default -> y = effects(g, now.projects().stream().filter(p -> p.id().equals(h.function())).findFirst().map(Topics.Project::effects).orElse(Map.of()), x, y, w, 2);
        }
        var me = minecraft.player;
        int far = (int) Math.hypot(h.x() + 0.5 - me.getX(), h.z() + 0.5 - me.getZ());
        String[] names = {"n", "ne", "e", "se", "s", "sw", "w", "nw"};
        int to = Math.floorMod(Math.round((float) Math.toDegrees(Math.atan2(h.x() + 0.5 - me.getX(), -(h.z() + 0.5 - me.getZ()))) / 45), 8);
        Skin.paragraph(g, Component.translatable("dynasty.holding.house.where", far, Component.translatable("dynasty.compass." + names[to])), Lettering.SMALL, x, y + 5, w, Skin.FADED, false);
    }

    // ---- orders

    private void placeOrders() {
        int w = right() - x();
        int third = (w - 8) / 3;
        List<String> taxes = List.of("light", "standard", "heavy");
        List<String> guards = List.of("watch", "half", "full");
        for (int i = 0; i < 3; i++) {
            String tax = taxes.get(i);
            segment(x() + i * (third + 4), y() + 12, third, Component.translatable("dynasty.tax." + tax), now.tax().equals(tax), Component.translatable("dynasty.holding.tax." + tax), () -> rule("tax", tax));
            String guard = guards.get(i);
            segment(x() + i * (third + 4), y() + 46, third, Component.translatable("dynasty.garrison." + guard), now.garrison().equals(guard), Component.translatable("dynasty.garrison." + guard + ".text"), () -> rule("garrison", guard));
        }
        int y = y() + 80;
        int high = Math.min(34, (top + tall - 12 - y) / Math.max(1, now.policies().size()));
        for (Topics.Order o : now.policies()) {
            Area a = addRenderableWidget(new Area(x(), y, w, high - 3, Component.translatable("dynasty.policy." + o.id()), (g, area, lit) -> policy(g, area, o, lit),
                    () -> rule("policy", o.id() + (o.on() ? " off" : " on"))));
            a.active = reaches();
            a.setTooltip(Tooltip.create(Component.translatable("dynasty.policy." + o.id() + ".text")));
            y += high;
        }
    }

    private void segment(int x, int y, int w, Component label, boolean on, Component about, Runnable action) {
        Area a = addRenderableWidget(new Area(x, y, w, 17, label, (g, area, lit) -> {
            Skin.well(g, area.getX(), area.getY(), area.getWidth(), area.getHeight(), on, lit);
            Skin.centred(g, Lettering.BOLD.of(label), area.getX() + area.getWidth() / 2, area.getY() + 4, on ? Skin.WAX : area.active ? Skin.INK : 0xFF9A8768, false);
        }, action));
        a.active = reaches() && !on;
        a.setTooltip(Tooltip.create(about));
    }

    private void policy(GuiGraphicsExtractor g, Area a, Topics.Order o, boolean lit) {
        Skin.well(g, a.getX(), a.getY(), a.getWidth(), a.getHeight(), o.on(), lit);
        int box = a.getY() + (a.getHeight() - 9) / 2;
        g.outline(a.getX() + 7, box, 9, 9, 0xFFA8752A);
        if (o.on()) {
            g.fill(a.getX() + 9, box + 2, a.getX() + 14, box + 7, Skin.WAX);
        }
        int x = a.getX() + 22;
        Skin.ink(g, Lettering.BOLD.key("dynasty.policy." + o.id()), x, a.getY() + 4, a.active ? Skin.INK : 0xFF9A8768);
        if (o.price() > 0) {
            Skin.right(g, Lettering.SMALL.key("dynasty.holding.daily", Coins.of(o.price())), a.getX() + a.getWidth() - 7, a.getY() + 4, Skin.FADED, false);
        }
        if (a.getHeight() < 28) {
            effects(g, o.effects(), x + 78, a.getY() + 5, 150, false);
        } else {
            effects(g, o.effects(), x, a.getY() + 17, a.getWidth() - 23, 1);
        }
    }

    private void drawOrders(GuiGraphicsExtractor g) {
        Skin.ink(g, Lettering.BOLD.key("dynasty.holding.tax"), x(), y(), Skin.WAX);
        Skin.ink(g, Lettering.BOLD.key("dynasty.holding.garrison", now.soldiers(), now.wanted()), x(), y() + 34, Skin.WAX);
        Skin.ink(g, Lettering.BOLD.key("dynasty.holding.policies"), x(), y() + 68, Skin.WAX);
        if (!reaches()) {
            Skin.right(g, Lettering.SMALL.key("dynasty.holding.come"), right(), y(), Skin.WAX, false);
        }
    }

    // ---- who looks after it

    private List<Topics.Official> officials() {
        List<Topics.Official> all = new ArrayList<>();
        if (now.governor() != null) {
            all.add(now.governor());
        }
        now.candidates().stream().filter(o -> now.governor() == null || !o.id().equals(now.governor().id())).forEach(all::add);
        return all;
    }

    private Topics.Official official() {
        List<Topics.Official> all = officials();
        return all.stream().filter(o -> o.id().equals(official)).findFirst().orElse(all.isEmpty() ? null : all.getFirst());
    }

    private void placeGovernor() {
        Topics.Official o = official();
        int row = 0;
        for (Topics.Official p : officials()) {
            boolean rules = now.governor() != null && p.id().equals(now.governor().id());
            entry(row++, Component.literal(p.name()), rules ? "crown" : p.id().startsWith("lord:") ? "presence" : "company", p == o, Component.empty(), rules ? Skin.WAX : Skin.INK, () -> {
                official = p.id();
                rebuildWidgets();
            });
        }
        if (o != null) {
            boolean rules = now.governor() != null && o.id().equals(now.governor().id());
            button(detail(), foot(), detailWide(), Component.translatable(rules ? "dynasty.holding.dismiss" : "dynasty.holding.appoint"), reaches(), () -> rule("govern", rules ? "none" : o.id())).setTooltip(Tooltip.create(terms(o)));
        }
    }

    private static Component terms(Topics.Official o) {
        return Component.translatable(o.id().startsWith("lord:") ? "dynasty.holding.governor.lord" : "dynasty.holding.governor.companion");
    }

    private void drawGovernor(GuiGraphicsExtractor g) {
        Topics.Official o = official();
        if (o == null) {
            Skin.paragraph(g, Component.translatable("dynasty.holding.governor.none"), Lettering.ITALIC, x(), y(), right() - x(), Skin.FADED, false);
            return;
        }
        int x = detail();
        int w = detailWide();
        boolean rules = now.governor() != null && o.id().equals(now.governor().id());
        int y = heading(g, rules ? "crown" : o.id().startsWith("lord:") ? "presence" : "company", Component.literal(o.name()), x);
        y = Skin.paragraph(g, rules ? Component.translatable("dynasty.holding.governs") : o.about().show(), Lettering.SMALL, x, y, w, Skin.FADED, false) + 5;
        for (String skill : List.of("martial", "stewardship", "diplomacy", "learning")) {
            int points = o.skills().getOrDefault(skill, 0);
            Skin.ink(g, Skin.fit(Component.translatable("dynasty.holding.skill." + skill), 67, Lettering.SMALL), x, y, Skin.INK);
            bar(g, x + 70, y + 1, w - 90, points * 5, 0xFFA8752A);
            Skin.right(g, Lettering.BOLD.plain(Integer.toString(points)), x + w, y, Skin.INK, false);
            y += 12;
        }
        y = effects(g, o.effects(), x, y + 5, w, isTight() ? 2 : 4) + 3;
        if (!isTight()) {
            Skin.paragraph(g, terms(o), Lettering.SMALL, x, y, w, Skin.FADED, false);
        }
    }

    // ---- stores

    private void placeStores() {
        int y = y() + 14;
        for (Topics.Store s : now.stores()) {
            Area a = addRenderableWidget(new Area(right() - 104, y, 104, 17, Component.translatable("dynasty.holding.put", s.can()), (g, area, lit) -> {
                Skin.well(g, area.getX(), area.getY(), area.getWidth(), area.getHeight(), false, lit);
                Skin.centred(g, Lettering.SMALL.key("dynasty.holding.put", s.can()), area.getX() + area.getWidth() / 2, area.getY() + 5, area.active ? Skin.INK : 0xFF9A8768, false);
            }, () -> rule("store", s.good())));
            a.active = s.can() > 0 && present();
            y += 20;
        }
        int w = right() - x();
        int third = (w - 8) / 3;
        for (int i = 0; i < SUMS.size(); i++) {
            int sum = SUMS.get(i);
            button(x() + i * (third + 4), foot(), third, Component.translatable("dynasty.holding.fill", Coins.of(sum)), present() && now.purse() >= sum, () -> rule("fill", Integer.toString(sum)));
        }
        button(x() + 2 * (third + 4), foot(), third, Component.translatable("dynasty.holding.draw"), present() && now.chest() > 0, () -> rule("draw", ""))
                .setTooltip(Tooltip.create(Component.translatable("dynasty.holding.draw.text")));
    }

    private void drawStores(GuiGraphicsExtractor g) {
        Skin.ink(g, Lettering.BOLD.key("dynasty.holding.stores"), x(), y(), Skin.WAX);
        int y = y() + 14;
        for (Topics.Store s : now.stores()) {
            Skin.emblem(g, s.good(), x(), y, 16);
            Skin.ink(g, Lettering.BOLD.key("dynasty.good." + s.good()), x() + 21, y + 5, Skin.INK);
            Skin.right(g, Lettering.BOLD.plain(Integer.toString(s.units())), right() - 116, y + 5, s.units() > 0 ? Skin.good() : Skin.FADED, false);
            y += 20;
        }
        Skin.paragraph(g, Component.translatable("dynasty.holding.stores.text"), Lettering.SMALL, x(), y + 4, right() - x(), Skin.FADED, false);
    }

    // ---- how it fares

    private void drawState(GuiGraphicsExtractor g) {
        int half = (right() - x() - 14) / 2;
        int x2 = x() + half + 14;
        int y = y();
        y = gauge(g, "prosperity", now.prosperity(), x(), y, half);
        y = gauge(g, "loyalty", now.loyalty(), x(), y, half);
        y = gauge(g, "security", now.security(), x(), y, half) + 2;
        y = fact(g, "people", Component.translatable("dynasty.holding.of", now.people(), now.room()), x(), y, half, false);
        y = fact(g, "soldiers", Component.translatable("dynasty.holding.of", now.soldiers(), now.wanted()), x(), y, half, false);
        y = fact(g, "food", Component.translatable("dynasty.holding.fooddays", now.food()), x(), y, half, now.food() < 14);
        y = fact(g, "upkeep", Component.translatable("dynasty.holding.daily", Coins.of(now.upkeep())), x(), y, half, false);
        if (!now.effects().isEmpty()) {
            Skin.ink(g, Lettering.BOLD.key("dynasty.holding.yours"), x(), y + 4, Skin.WAX);
            effects(g, now.effects(), x(), y + 17, half, (top + tall - 12 - y - 15) / LOW);
        }
        g.fill(x2 - 8, y(), x2 - 7, top + tall - 12, 0x60A8752A);
        Skin.ink(g, Lettering.BOLD.key("dynasty.holding.news"), x2, y(), Skin.WAX);
        int at = y() + 13;
        if (now.told().isEmpty()) {
            Skin.paragraph(g, Component.translatable("dynasty.holding.quiet"), Lettering.ITALIC, x2, at, half, Skin.FADED, false);
        }
        for (Topics.Told t : now.told()) {
            List<FormattedCharSequence> lines = Skin.lines(t.text().show(), Lettering.SMALL, half);
            if (at + 10 + lines.size() * Lettering.SMALL.line() > top + tall - 10) {
                break;
            }
            long ago = Known.world().day() - t.day();
            Skin.ink(g, Lettering.SMALL.of(ago <= 0 ? Component.translatable("dynasty.holding.ago.today") : ago == 1 ? Component.translatable("dynasty.holding.ago.yesterday") : Component.translatable("dynasty.holding.ago", ago)), x2, at, 0xFF9A7A4A);
            at += Lettering.SMALL.line();
            for (FormattedCharSequence l : lines) {
                g.text(font, l, x2, at, List.of("broken", "unrest", "unpaid").contains(t.kind()) ? Skin.bad() : Skin.INK, false);
                at += Lettering.SMALL.line();
            }
            at += 4;
        }
    }

    private int gauge(GuiGraphicsExtractor g, String key, int value, int x, int y, int w) {
        Skin.emblem(g, "boon_" + key, x, y - 1, 12);
        Skin.ink(g, Lettering.BOLD.key("dynasty.holding." + key), x + 16, y, Skin.INK);
        int ink = value < 30 ? Skin.bad() : value < 55 ? 0xFFA8752A : Skin.good();
        Skin.right(g, Lettering.BOLD.plain(Integer.toString(value)), x + w, y, ink, false);
        bar(g, x + 16, y + 11, w - 16, value, ink);
        return y + 20;
    }

    private static void bar(GuiGraphicsExtractor g, int x, int y, int w, int percent, int colour) {
        g.fill(x, y, x + w, y + 5, 0x40583A1C);
        g.fill(x, y, x + w * Math.clamp(percent, 0, 100) / 100, y + 5, colour);
        g.fill(x, y, x + w * Math.clamp(percent, 0, 100) / 100, y + 1, 0x50FFFFFF);
        g.outline(x, y, w, 5, 0x80583A1C);
    }

    private int fact(GuiGraphicsExtractor g, String key, Component value, int x, int y, int w, boolean bad) {
        Skin.ink(g, Skin.fit(Component.translatable("dynasty.holding." + key), w - 4 - Skin.width(Lettering.SMALL.of(value)), Lettering.SMALL), x, y, Skin.FADED);
        Skin.right(g, Lettering.SMALL.of(value), x + w, y, bad ? Skin.bad() : Skin.INK, false);
        return y + 11;
    }

    // ---- drawing

    private void tab(GuiGraphicsExtractor g, Area a, Page p, boolean lit) {
        boolean on = p == page;
        Skin.well(g, a.getX(), a.getY(), a.getWidth(), a.getHeight(), on, lit);
        Skin.emblem(g, p.icon, a.getX() + 3, a.getY() + 3, 12);
        boolean calls = p == Page.MATTER;
        Skin.ink(g, Skin.fit(Component.translatable(p.key()), a.getWidth() - 21, Lettering.BOLD, Lettering.SMALL), a.getX() + 19, a.getY() + 5, on || calls ? Skin.WAX : Skin.INK);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        Skin.veil(g, width, height);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        Skin.parchment(g, left, top, wide, tall);
        Skin.emblem(g, now.kind(), left + 14, top + 8, 16);
        Skin.ink(g, Lettering.TITLE.of(title), left + 36, top + 10, Skin.WAX);
        money(g, "chest", now.chest(), left + wide - 14, top + 7);
        money(g, "purse", now.purse(), left + wide - 14, top + 18);
        Skin.rule(g, left + 10, top + HEAD - 3, wide - 20, 0xFFA8752A);
        g.fill(left + TABS + 11, top + HEAD + 4, left + TABS + 12, top + tall - 10, 0x60A8752A);
        switch (page) {
            case MATTER -> {
                if (now.matter() != null) {
                    drawMatter(g);
                }
            }
            case BUILD -> drawBuild(g);
            case HOUSES -> drawHouses(g);
            case ORDERS -> drawOrders(g);
            case GOVERNOR -> drawGovernor(g);
            case STORES -> drawStores(g);
            default -> drawState(g);
        }
        super.extractRenderState(g);
    }

    private static void money(GuiGraphicsExtractor g, String whose, long pence, int right, int y) {
        Component sum = Lettering.BOLD.of(Coins.of(pence));
        Skin.right(g, sum, right, y, Skin.INK, false);
        Skin.right(g, Lettering.SMALL.key("dynasty.holding.money." + whose), right - Skin.width(sum) - 5, y, Skin.FADED, false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
