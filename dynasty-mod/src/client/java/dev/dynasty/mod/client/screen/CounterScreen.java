package dev.dynasty.mod.client.screen;

import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.client.render.Portrait;
import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.sound.Chimes;
import dev.dynasty.mod.client.ui.Area;
import dev.dynasty.mod.client.ui.Coins;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.OakButton;
import dev.dynasty.mod.client.ui.Skin;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.net.Wish;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.rpg.character.Sheet;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/** A market stall, a shop, a recruiting table or a board of work: always a list on the left and the chosen thing on the right. */
public final class CounterScreen extends Screen {
    /** Nanoseconds within which the server has answered a deal. */
    private static final long ANSWER = 1_500_000_000L;
    private static long since;
    private static boolean leftEarly;

    private static final int HEAD = 46;
    /** The most room for the chosen thing. */
    private static final int SIDE = 142;
    /** The most room for a notice, which has more to say than a price tag. */
    private static final int NOTICE = 190;
    /** The least room for it, where the screen is small. */
    private static final int LEAST_SIDE = 112;
    /** Room between two columns of a market, and the least there can be. */
    private static final int GAP = 7;
    private static final int LEAST_GAP = 4;
    /** Width of the marks that say how dear something is. */
    private static final int TREND = 15;
    /** How high the picture of a horse is, and what its name, its points and the buttons take on the page. */
    private static final int STALL = 62;
    private static final int POINTS = 166;

    private Topics.Counter counter;
    private String chosen = "";
    private int left;
    private int top;
    private int wide;
    private int tall;
    private int side;
    private int row;
    /** First row in sight, when there are more than fit. */
    private int from;

    private CounterScreen(Topics.Counter counter) {
        super(counter.title().show());
        this.counter = counter;
    }

    /** Opens a counter, or shows what has changed on it. */
    public static void show(Minecraft client, Topics.Counter counter) {
        boolean late = leftEarly && System.nanoTime() - since < ANSWER;
        leftEarly = false;
        if (client.gui.screen() instanceof CounterScreen s && s.counter.kind().equals(counter.kind())) {
            s.counter = counter;
            s.rebuildWidgets();
        } else if (!late) {
            client.gui.setScreen(new CounterScreen(counter));
            Chimes.page();
        }
    }

    /** The answer to the last deal may still be on its way; it must not open the counter again. */
    @Override
    public void onClose() {
        leftEarly = System.nanoTime() - since < ANSWER;
        since = System.nanoTime();
        Known.wish(Wish.Kind.DONE, "", 0);
        super.onClose();
    }

    private static void ask(Wish.Kind kind, String what, int count) {
        since = System.nanoTime();
        Known.wish(kind, what, count);
    }

    /** @return what lies on the counter */
    public List<Topics.Row> rows() {
        return counter.rows();
    }

    private boolean isMarket() {
        return counter.kind().equals("market");
    }

    private boolean isStable() {
        return counter.kind().equals("shop/stable");
    }

    private boolean isForge() {
        return counter.kind().equals("forge") || counter.kind().equals("crownforge");
    }

    /** On the forge lies what the player carries, everywhere else what somebody sells. */
    private ItemStack stack(String id) {
        return isForge() ? minecraft.player.getInventory().getItem(Integer.parseInt(id.substring(id.indexOf(':') + 1))) : Hero.stack(id);
    }

    /** Work with one's own hands, which stands on the same page as the smith's. */
    private static boolean isToil(String id) {
        return id.startsWith("toil:");
    }

    private String verb() {
        return isToil(chosen) ? "toil" : switch (counter.kind()) {
            case "enchant" -> "enchant";
            case "forge", "crownforge" -> "forge";
            case "hire" -> "hire";
            case "board" -> "accept";
            default -> "buy";
        };
    }

    @Override
    protected void init() {
        wide = Math.min(440, width - 20);
        boolean board = counter.kind().equals("board");
        tall = Math.min(board ? 250 : 228, height - 20);
        int most = board ? NOTICE : SIDE;
        side = Math.clamp(wide * most / 400, LEAST_SIDE, most);
        left = (width - wide) / 2;
        top = (height - tall) / 2;
        List<Topics.Row> rows = counter.rows();
        row = Math.clamp((tall - HEAD - 14) / Math.max(1, rows.size()), isStable() ? 24 : 15, 26);
        from = Math.clamp(from, 0, Math.max(0, rows.size() - fit()));
        if (rows.stream().noneMatch(r -> r.id().equals(chosen))) {
            chosen = rows.isEmpty() ? "" : rows.getFirst().id();
        }
        int y = top + HEAD;
        int w = wide - side - 26;
        for (Topics.Row r : rows.subList(from, Math.min(rows.size(), from + fit()))) {
            addRenderableWidget(new Area(left + 10, y, w, row - 1, r.title().show(), (g, a, lit) -> line(g, a, r, lit), () -> {
                chosen = r.id();
                rebuildWidgets();
            }));
            y += row;
        }
        rows.stream().filter(r -> r.id().equals(chosen)).findFirst().ifPresent(this::offers);
        addRenderableWidget(new OakButton(left + wide - side - 4, top + tall - 28, side - 6, Component.translatable("dynasty.counter.leave"), this::onClose));
    }

    private int fit() {
        return (tall - HEAD - 14) / row;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double across, double down) {
        int next = Math.clamp(from - (int) Math.signum(down), 0, Math.max(0, counter.rows().size() - fit()));
        if (next != from) {
            from = next;
            rebuildWidgets();
            Chimes.tick();
        }
        return true;
    }

    private void offers(Topics.Row r) {
        int x = left + wide - side - 4;
        int w = side - 6;
        int y = top + tall - 52;
        Sheet sheet = Known.sheet().orElse(null);
        if (sheet == null) {
            return;
        }
        if (isMarket()) {
            int half = (w - 4) / 2;
            int mine = Known.saga().pack().getOrDefault(r.id(), 0);
            deal(x, y - 24, half, "buy", 1, Wish.Kind.BUY, r.id(), r.stock() >= 1 && sheet.purse() >= r.buy());
            deal(x + half + 4, y - 24, half, "buy", 5, Wish.Kind.BUY, r.id(), r.stock() >= 5 && sheet.purse() >= 5 * r.buy());
            deal(x, y, half, "sell", 1, Wish.Kind.SELL, r.id(), mine >= 1);
            deal(x + half + 4, y, half, "sell", 5, Wish.Kind.SELL, r.id(), mine >= 5);
            return;
        }
        Wish.Kind kind = switch (counter.kind()) {
            case "forge", "crownforge", "enchant" -> Wish.Kind.FORGE;
            case "hire" -> Wish.Kind.HIRE;
            case "board" -> Wish.Kind.ACCEPT;
            default -> Wish.Kind.SHOP;
        };
        OakButton b = addRenderableWidget(new OakButton(x, y, w, Component.translatable("dynasty.counter.do." + (r.id().startsWith("horse:") && r.buy() == 0 ? "ride" : verb())), () -> ask(kind, r.id(), 1)));
        b.active = r.open() && sheet.purse() >= r.buy();
    }

    private void deal(int x, int y, int w, String verb, int count, Wish.Kind kind, String what, boolean can) {
        OakButton b = addRenderableWidget(new OakButton(x, y, w, Component.translatable("dynasty.counter." + verb + ".count", count), () -> ask(kind, what, count)));
        b.active = can;
    }

    // ---- drawing

    private void line(GuiGraphicsExtractor g, Area a, Topics.Row r, boolean lit) {
        int x = a.getX();
        int y = a.getY();
        int w = a.getWidth();
        int mid = y + (a.getHeight() - 9) / 2;
        Skin.well(g, x, y, w, a.getHeight(), r.id().equals(chosen), lit);
        picture(g, r, x + 2, y + (a.getHeight() - 16) / 2, 16);
        int ink = r.open() ? Skin.INK : 0xFF9A8768;
        if (isMarket()) {
            Skin.ink(g, Lettering.BOLD.of(r.title().show()), x + 21, mid, ink);
            Columns c = columns();
            if (c.stock > 0) {
                Skin.right(g, Lettering.SMALL.plain(Integer.toString(r.stock())), c.stock, mid, Skin.FADED, false);
                trend(g, c.trend, mid + 1, r.trend());
            }
            Skin.right(g, asked(r, c.brief), c.price, mid, ink, false);
            Skin.right(g, offered(r, c.brief), c.offer, mid, ink, false);
            int mine = Known.saga().pack().getOrDefault(r.id(), 0);
            if (mine > 0) {
                Skin.right(g, Lettering.BOLD.plain(Integer.toString(mine)), c.own, mid, Skin.good(), false);
            }
        } else if (r.id().startsWith("horse:")) {
            Horseflesh h = Horseflesh.of(r.id());
            Component p = r.buy() == 0 ? Lettering.SMALL.key("dynasty.counter.yours") : price(r.buy());
            Skin.ink(g, Lettering.BOLD.of(r.title().show()), x + 21, y + 3, ink);
            Skin.ink(g, Lettering.SMALL.of(h.looks()), x + 21, y + 14, Skin.FADED);
            Skin.right(g, p, x + w - 6, mid, ink, false);
        } else {
            boolean earns = counter.kind().equals("board") || isToil(r.id());
            long cost = earns ? r.sell() : r.buy();
            Component p = cost == 0 ? Component.empty() : price(cost);
            int room = w - 30 - Skin.width(p);
            if (counter.kind().equals("hire")) {
                int tier = Campaign.rules().troops().get(r.id()).tier();
                for (int i = 0; i < tier; i++) {
                    Skin.emblem(g, "level", x + w - 9 - Skin.width(p) - (i + 1) * 9, mid - 1, 9);
                }
                room -= 30;
            }
            List<FormattedCharSequence> name = Skin.lines(r.title().show(), Lettering.BOLD, room);
            int shown = Math.min(name.size(), a.getHeight() / 11);
            for (int i = 0; i < shown; i++) {
                g.text(font, name.get(i), x + 21, mid - 5 * (shown - 1) + 10 * i, ink, false);
            }
            Skin.right(g, p, x + w - 6, mid, earns ? Skin.good() : ink, false);
        }
    }

    /**
     * Where the columns of a market end; the marks of the trend begin where theirs says.
     *
     * @param stock 0 if there is no room for it and the trend
     * @param brief whether prices are written the short way
     */
    private record Columns(int stock, int trend, int price, int offer, int own, boolean brief) {
    }

    /** Every column is as wide as the widest thing in it, so that nothing runs into its neighbour whatever the prices are. */
    private Columns columns() {
        int from = left + 10;
        int end = from + wide - side - 26 - 5;
        List<Topics.Row> rows = counter.rows();
        int name = rows.stream().mapToInt(r -> Skin.width(Lettering.BOLD.of(r.title().show()))).max().orElse(0) + 21;
        int own = widest("own", rows.stream().map(r -> Lettering.BOLD.plain(Integer.toString(Known.saga().pack().getOrDefault(r.id(), 0)))));
        int stock = widest("stock", rows.stream().map(r -> Lettering.SMALL.plain(Integer.toString(r.stock()))));
        for (int gap : new int[] {GAP, LEAST_GAP}) {
            for (boolean brief : new boolean[] {false, true}) {
                int offer = widest("offer", rows.stream().map(r -> offered(r, brief)));
                int price = widest("price", rows.stream().map(r -> asked(r, brief)));
                int spare = end - from - name - own - offer - price - stock - TREND - 5 * gap;
                if (spare >= 0) {
                    // What is left over is shared out, up to a point.
                    int more = gap + Math.min(6, spare / 5);
                    int offerEnd = end - own - more;
                    int priceEnd = offerEnd - offer - more;
                    int trend = priceEnd - price - more - TREND;
                    return new Columns(trend - gap, trend, priceEnd, offerEnd, end, brief);
                }
            }
        }
        int offerEnd = end - own - LEAST_GAP;
        return new Columns(0, 0, offerEnd - widest("offer", rows.stream().map(r -> offered(r, true))) - LEAST_GAP, offerEnd, end, true);
    }

    /** Width of a column: its heading or the widest thing under it. */
    private static int widest(String head, Stream<? extends Component> cells) {
        return Math.max(Skin.width(heading(head)), cells.mapToInt(Skin::width).max().orElse(0));
    }

    private static Component heading(String key) {
        return Lettering.SMALL.key("dynasty.counter.head." + key);
    }

    private static Component asked(Topics.Row r, boolean brief) {
        return r.buy() > 0 ? price(r.buy(), brief) : Lettering.SMALL.plain("-");
    }

    private static Component offered(Topics.Row r, boolean brief) {
        return price(r.sell(), brief);
    }

    /** Dearer than usual points up in red, cheaper points down in green. */
    private static void trend(GuiGraphicsExtractor g, int x, int y, int percent) {
        int steps = percent > 145 ? 3 : percent > 118 ? 2 : percent > 106 ? 1 : percent < 62 ? -3 : percent < 82 ? -2 : percent < 94 ? -1 : 0;
        int c = steps > 0 ? Skin.bad() : Skin.good();
        for (int i = 0; i < Math.abs(steps); i++) {
            int bx = x + i * 5;
            for (int k = 0; k < 3; k++) {
                int row = steps > 0 ? y + 1 + k : y + 5 - k;
                g.fill(bx + 2 - k, row, bx + 3 + k, row + 1, c);
            }
        }
    }

    private static Component price(long pence) {
        return price(pence, false);
    }

    private static Component price(long pence, boolean brief) {
        return Lettering.SMALL.of(brief ? Coins.brief(pence) : Coins.of(pence));
    }

    private void picture(GuiGraphicsExtractor g, Topics.Row r, int x, int y, int size) {
        String id = r.id();
        if (isMarket()) {
            Skin.emblem(g, id, x, y, size);
        } else if (id.startsWith("horse:")) {
            Skin.emblem(g, "horse", x, y, size);
        } else if (id.startsWith("spell:")) {
            Skin.emblem(g, id.substring(6), x, y, size);
        } else if (isToil(id)) {
            Skin.emblem(g, "toil/" + id.substring(5), x, y, size);
        } else if (id.startsWith("enchant:")) {
            Skin.emblem(g, "enchantment/" + id.substring(8), x, y, size);
        } else if (counter.kind().startsWith("shop") || isForge()) {
            var pose = g.pose();
            pose.pushMatrix();
            pose.translate(x, y);
            pose.scale(size / 16F);
            g.fakeItem(stack(id), 0, 0);
            pose.popMatrix();
        } else {
            Skin.emblem(g, counter.kind().equals("hire") ? Book.arm(r.id()) : work(r.id()), x, y, size);
        }
    }

    /** What stands for a kind of work; the kind is the first part of its name. */
    private static String work(String id) {
        return switch (id.substring(0, Math.max(0, id.indexOf('/')))) {
            case "clear" -> "camp";
            case "deliver" -> "pack";
            case "escort" -> "company";
            case "bounty" -> "bounty";
            case "hunt" -> "wolf";
            case "search" -> "look";
            case "letter" -> "letter";
            case "forage" -> "herbs";
            case "rescue" -> "wanted";
            case "watch" -> "lantern";
            default -> "work";
        };
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        Skin.veil(g, width, height);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g) {
        Skin.parchment(g, left, top, wide, tall);
        int room = wide - 28;
        Sheet sheet = Known.sheet().orElse(null);
        if (sheet != null) {
            Component purse = Lettering.BOLD.of(Coins.of(sheet.purse()));
            Skin.right(g, purse, left + wide - 14, top + 12, Skin.INK, false);
            Skin.emblem(g, "purse", left + wide - 30 - Skin.width(purse), top + 10, 14);
            room -= Skin.width(purse) + 22;
        }
        Skin.ink(g, Skin.fit(title, room, Lettering.TITLE, Lettering.BOLD), left + 14, top + 11, Skin.WAX);
        Skin.rule(g, left + 10, top + 29, wide - 20, 0xFFA8752A);
        if (isMarket()) {
            Columns c = columns();
            if (c.stock > 0) {
                head(g, "stock", c.stock);
            }
            head(g, "price", c.price);
            head(g, "offer", c.offer);
            head(g, "own", c.own);
        }
        if (isStable()) {
            Known.saga().horse().filter(m -> !m.isHumble()).ifPresent(m -> Skin.ink(g, Lettering.SMALL.key("dynasty.counter.part",
                    m.name().isEmpty() ? Component.translatable("entity.dynasty." + m.kind()) : m.name()), left + 12, top + 34, Skin.FADED));
        }
        if (counter.rows().size() > fit()) {
            int high = fit() * row - 1;
            int bar = Math.max(12, high * fit() / counter.rows().size());
            int x = left + wide - side - 14;
            int y = top + HEAD + (high - bar) * from / (counter.rows().size() - fit());
            g.fill(x, top + HEAD, x + 2, top + HEAD + high, 0x40A8752A);
            g.fill(x, y, x + 2, y + bar, 0xFFA8752A);
        }
        if (counter.rows().isEmpty()) {
            Skin.paragraph(g, Component.translatable("dynasty.counter.nothing"), Lettering.ITALIC, left + 16, top + HEAD + 6, wide - side - 40, Skin.FADED, false);
        }
        counter.rows().stream().filter(r -> r.id().equals(chosen)).findFirst().ifPresent(r -> about(g, r));
        super.extractRenderState(g);
    }

    private void head(GuiGraphicsExtractor g, String key, int x) {
        Skin.right(g, heading(key), x, top + 34, Skin.FADED, false);
    }

    private void about(GuiGraphicsExtractor g, Topics.Row r) {
        int x = left + wide - side - 4;
        int w = side - 6;
        g.fill(x - 7, top + 36, x - 6, top + tall - 10, 0x60A8752A);
        int y = top + 71;
        if (r.id().startsWith("horse:")) {
            Horseflesh h = Horseflesh.of(r.id());
            int stall = Math.min(STALL, tall - POINTS);
            Portrait.horse(g, h.kind(), h.coat(), x, top + 34, x + w, top + 34 + stall);
            Skin.centred(g, Lettering.BOLD.of(r.title().show()), x + w / 2, top + 36 + stall, Skin.INK, false);
            h.draw(g, x, top + 48 + stall, w, Known.saga().horse().orElse(null));
            return;
        } else {
            // A long notice on a small screen takes the room of half its picture.
            int most = top + tall - 56;
            boolean brief = counter.kind().equals("board") && y + Skin.lines(r.title().show(), Lettering.BOLD, w).size() * Lettering.BOLD.line() + 3
                    + Skin.lines(r.text().show(), Lettering.SMALL, w).size() * Lettering.SMALL.line() > most;
            picture(g, r, x + w / 2 - (brief ? 8 : 16), top + 36, brief ? 16 : 32);
            y -= brief ? 16 : 0;
        }
        for (var line : Skin.lines(r.title().show(), Lettering.BOLD, w)) {
            g.text(font, line, x + (w - font.width(line)) / 2, y, Skin.INK, false);
            y += Lettering.BOLD.line();
        }
        if (counter.kind().equals("shop/arms") || counter.kind().equals("shop/armour")) {
            y = facts(g, stack(r.id()), x, y + 3, w);
        }
        y = Skin.paragraph(g, r.text().show(), Lettering.SMALL, x, y + 3, w, Skin.FADED, false) + 3;
        if (isMarket()) {
            int load = Known.saga().weight(Campaign.rules());
            Skin.paragraph(g, Component.translatable("dynasty.counter.load", load, Known.saga().capacity()), Lettering.SMALL, x, y, w, load >= Known.saga().capacity() ? Skin.WAX : Skin.FADED, false);
        } else if (counter.kind().equals("hire")) {
            Skin.paragraph(g, Component.translatable("dynasty.counter.company", Known.saga().company().soldiers(), Known.saga().rank().soldiers()), Lettering.SMALL, x, y, w, Skin.FADED, false);
        }
    }

    /** What a tooltip would say, in ink. */
    private int facts(GuiGraphicsExtractor g, ItemStack stack, int x, int y, int w) {
        List<Component> lines = new ArrayList<>();
        stack.getItem().appendHoverText(stack, Item.TooltipContext.EMPTY, TooltipDisplay.DEFAULT, lines::add, TooltipFlag.NORMAL);
        for (Component line : lines) {
            for (var part : Skin.lines(Component.literal(line.getString()), Lettering.SMALL, w)) {
                g.text(font, part, x + (w - font.width(part)) / 2, y, Skin.FADED, false);
                y += Lettering.SMALL.line();
            }
        }
        return y;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
