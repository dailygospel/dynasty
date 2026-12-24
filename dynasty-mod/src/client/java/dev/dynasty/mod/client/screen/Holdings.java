package dev.dynasty.mod.client.screen;

import dev.dynasty.combat.Grade;
import dev.dynasty.combat.mounted.Points;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.ui.Area;
import dev.dynasty.mod.client.ui.Coins;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.Skin;
import dev.dynasty.mod.combat.Make;
import dev.dynasty.mod.mount.Warhorse;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.net.Wish;
import dev.dynasty.mod.saga.Hero;
import dev.dynasty.rpg.Saga;
import dev.dynasty.rpg.chronicle.Stash;
import dev.dynasty.rpg.company.Company;
import dev.dynasty.rpg.company.Follower;
import dev.dynasty.rpg.company.Mount;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/** The page of the book about everything one owns, on the back or left somewhere. */
final class Holdings {
    private static final int LEFT = 170;
    private static final int CARD = 32;
    private static final int FOOT = 66;
    private static final List<EquipmentSlot> WORN = List.of(EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST);

    private int x;
    private int y;
    private int wide;
    private int tall;
    /** First stash in sight, when there are more than fit. */
    private int from;

    private static Saga saga() {
        return Known.saga();
    }

    private static Font font() {
        return Minecraft.getInstance().font;
    }

    private int rightX() {
        return x + 14 + LEFT + 16;
    }

    private int rightWide() {
        return x + wide - 14 - rightX();
    }

    private int fits() {
        return Math.max(1, (tall - 26 - FOOT) / CARD);
    }

    /**
     * Lays the page out.
     *
     * @param turn opens another page
     * @return what can be clicked
     */
    List<Area> place(int left, int top, int width, int height, Consumer<Book.Page> turn) {
        x = left;
        y = top;
        wide = width;
        tall = height;
        List<Area> out = new ArrayList<>();
        List<Stash> all = saga().chronicle().stashes();
        from = Math.clamp(from, 0, Math.max(0, all.size() - fits()));
        for (int i = from; i < Math.min(all.size(), from + fits()); i++) {
            Stash s = all.get(i);
            Area a = new Area(rightX(), top + 26 + (i - from) * CARD, rightWide(), CARD - 2, where(s), (g, area, lit) -> stash(g, area, s, lit),
                    () -> Known.wish(Wish.Kind.SEEK, s.key(), 0));
            a.setTooltip(Tooltip.create(contents(s)));
            out.add(a);
        }
        int foot = top + tall - FOOT + 14;
        out.add(new Area(rightX(), foot, rightWide(), 20, Component.translatable("dynasty.book.company"), (g, a, lit) -> line(g, a, "company", people(), lit),
                () -> turn.accept(Book.Page.COMPANY)));
        out.add(new Area(rightX(), foot + 22, rightWide(), 20, Component.translatable("dynasty.book.realm"), (g, a, lit) -> line(g, a, "realm", land(), lit),
                () -> turn.accept(Book.Page.REALM)));
        return out;
    }

    /** @return whether the list moved */
    boolean scroll(double turns) {
        int to = Math.clamp(from - (int) Math.signum(turns), 0, Math.max(0, saga().chronicle().stashes().size() - fits()));
        boolean moved = to != from;
        from = to;
        return moved;
    }

    // ---- what is stored

    private static Component where(Stash s) {
        return Component.translatable(s.within() ? "dynasty.belongings.in" : "dynasty.belongings.near", s.near());
    }

    private static Component away(String key, int toX, int toZ) {
        LocalPlayer me = Minecraft.getInstance().player;
        double dx = toX + 0.5 - me.getX();
        double dz = toZ + 0.5 - me.getZ();
        String[] names = {"n", "ne", "e", "se", "s", "sw", "w", "nw"};
        int to = Math.floorMod(Math.round((float) Math.toDegrees(Math.atan2(dx, -dz)) / 45), 8);
        return Component.translatable(key, (int) Math.hypot(dx, dz), Component.translatable("dynasty.compass." + names[to]));
    }

    private static ItemStack stack(Stash.Thing t) {
        ItemStack s = Make.set(Hero.stack(t.id()), Grade.of(t.grade()));
        if (!t.name().isEmpty()) {
            s.set(DataComponents.ITEM_NAME, Component.translatable(t.name()));
        }
        return s;
    }

    private static Component contents(Stash s) {
        MutableComponent out = Component.empty();
        int most = 12;
        s.things().stream().limit(most).forEach(t -> out.append(stack(t).getHoverName()).append(t.count() > 1 ? " x" + t.count() : "").append("\n"));
        if (s.things().size() > most) {
            out.append(Component.translatable("dynasty.belongings.more", s.things().size() - most)).append("\n");
        }
        return Lettering.BODY.of(out.append(Component.translatable(sought(s) ? "dynasty.belongings.hide" : "dynasty.belongings.show").withColor(Skin.DIM)));
    }

    private static boolean sought(Stash s) {
        return saga().chronicle().sought().filter(o -> o.key().equals(s.key())).isPresent();
    }

    private static void stash(GuiGraphicsExtractor g, Area a, Stash s, boolean lit) {
        Skin.well(g, a.getX(), a.getY(), a.getWidth(), a.getHeight(), sought(s), lit);
        Skin.emblem(g, "stash", a.getX() + 3, a.getY() + 7, 16);
        Component far = Lettering.SMALL.of(away("dynasty.belongings.away", s.x(), s.z()));
        int tx = a.getX() + 23;
        int end = a.getX() + a.getWidth() - 5;
        Skin.right(g, far, end, a.getY() + 3, sought(s) ? Skin.WAX : Skin.FADED, false);
        g.text(font(), font().split(Lettering.BOLD.of(where(s)), end - tx - Skin.width(far) - 4).getFirst(), tx, a.getY() + 3, Skin.INK, false);
        int room = (end - tx) / 18;
        boolean all = s.things().size() <= room;
        for (int i = 0; i < (all ? s.things().size() : room - 1); i++) {
            Stash.Thing t = s.things().get(i);
            ItemStack stack = stack(t);
            g.fakeItem(stack, tx + i * 18, a.getY() + 13);
            g.itemDecorations(font(), stack, tx + i * 18, a.getY() + 13, count(t.count()));
        }
        if (!all) {
            Skin.ink(g, Lettering.SMALL.key("dynasty.belongings.more", s.things().size() - room + 1), tx + (room - 1) * 18 + 2, a.getY() + 18, Skin.FADED);
        }
    }

    /** Thousands are rounded down, or the numbers of two things side by side would run into each other. */
    private static String count(int n) {
        return n < 2 ? "" : n < 1000 ? Integer.toString(n) : n / 1000 + "k";
    }

    // ---- who comes along, and what bears one's name

    private static Component people() {
        Company c = saga().company();
        return c.people().isEmpty() ? Component.translatable("dynasty.belongings.alone")
                : Component.translatable("dynasty.belongings.people", c.people().stream().filter(Follower::isCompanion).count(), c.soldiers());
    }

    private static Component land() {
        Topics.Court c = Known.court();
        return c == null || c.fiefs().isEmpty() ? Component.translatable("dynasty.belongings.no_land")
                : Component.translatable("dynasty.belongings.land", c.fiefs().stream().map(Topics.Fief::name).collect(Collectors.joining(", ")), Coins.of(c.chest()));
    }

    private static void line(GuiGraphicsExtractor g, Area a, String icon, Component text, boolean lit) {
        Skin.well(g, a.getX(), a.getY(), a.getWidth(), a.getHeight(), false, lit);
        Skin.emblem(g, icon, a.getX() + 3, a.getY() + 2, 16);
        g.text(font(), font().split(Lettering.BOLD.of(text), a.getWidth() - 28).getFirst(), a.getX() + 23, a.getY() + 6, Skin.INK, false);
    }

    // ---- the page

    void draw(GuiGraphicsExtractor g) {
        int lx = x + 14;
        Skin.ink(g, Lettering.TITLE.key("dynasty.belongings"), lx, y + 11, Skin.WAX);
        worn(g, lx, y + 28);
        horse(g, lx, y + 111);
        goods(g, lx, y + 143);
        Skin.emblem(g, "purse", lx, y + tall - 22, 13);
        Skin.ink(g, Lettering.BOLD.of(Coins.of(Known.sheet().orElseThrow().purse())), lx + 17, y + tall - 19, Skin.INK);
        int rx = rightX();
        g.fill(rx - 9, y + 12, rx - 8, y + tall - 12, 0x60A8752A);
        int all = saga().chronicle().stashes().size();
        Skin.ink(g, all > fits() ? Lettering.CAPTION.key("dynasty.belongings.stored.of", from + 1, from + fits(), all) : Lettering.CAPTION.key("dynasty.belongings.stored"), rx, y + 14, Skin.FADED);
        if (all == 0) {
            Skin.paragraph(g, Component.translatable("dynasty.belongings.none"), Lettering.ITALIC, rx, y + 30, rightWide(), Skin.FADED, false);
        }
        Skin.ink(g, Lettering.CAPTION.key("dynasty.belongings.others"), rx, y + tall - FOOT + 2, Skin.FADED);
    }

    private static void worn(GuiGraphicsExtractor g, int lx, int top) {
        Skin.ink(g, Lettering.CAPTION.key("dynasty.belongings.worn"), lx, top, Skin.FADED);
        List<String> usual = List.of("arming_sword", "round_shield", "mail_helmet", "mail_armour");
        String[] none = {"hand", "shield", "helmet", "armour"};
        for (int i = 0; i < WORN.size(); i++) {
            ItemStack s = Minecraft.getInstance().player.getItemBySlot(WORN.get(i));
            int at = top + 12 + i * 17;
            if (s.isEmpty()) {
                // A faint picture of what could be there.
                g.fakeItem(Hero.stack("dynasty:" + usual.get(i)), lx, at);
                g.fill(lx, at, lx + 16, at + 16, 0xC8E4D2AC);
                Skin.ink(g, Lettering.SMALL.key("dynasty.belongings.bare." + none[i]), lx + 21, at + 4, Skin.FADED);
                continue;
            }
            g.item(s, lx, at);
            // The colours of the grades are made for dark ground.
            g.text(font(), font().split(Lettering.BOLD.plain(s.getHoverName().getString()), LEFT - 22).getFirst(), lx + 21, at + 4, Skin.INK, false);
            if (over(g, lx, at, LEFT, 17)) {
                g.setTooltipForNextFrame(font(), s, g.mouseX(), g.mouseY());
            }
        }
    }

    private static boolean over(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        return g.mouseX() >= x && g.mouseX() < x + w && g.mouseY() >= y && g.mouseY() < y + h;
    }

    private static void horse(GuiGraphicsExtractor g, int lx, int top) {
        Skin.well(g, lx, top, LEFT, 28, false, false);
        Mount m = saga().horse().orElse(null);
        Skin.emblem(g, "horse", lx + 4, top + 6, 16, m == null ? 0x50FFFFFF : -1);
        Component name = m == null ? Component.translatable("dynasty.belongings.no_horse") : m.name().isEmpty() ? Component.translatable("entity.dynasty." + m.kind()) : Component.literal(m.name());
        Skin.ink(g, Lettering.BOLD.of(name), lx + 25, top + 5, Skin.INK);
        Skin.ink(g, Lettering.SMALL.of(m == null ? Component.translatable("dynasty.belongings.no_horse.text") : state(m)), lx + 25, top + 16, Skin.FADED);
        if (m != null && over(g, lx, top, LEFT, 28)) {
            Horseflesh h = Horseflesh.of(m);
            Points p = h.points();
            g.setTooltipForNextFrame(font(), font().split(Component.empty().append(Lettering.BODY.of(h.looks())).append("\n")
                    .append(Lettering.BODY.key("dynasty.horse.tip", p.speed(), p.start(), p.health(), p.charge())).append("\n")
                    .append(Lettering.BODY.key("dynasty.horse.for." + p.purpose().key())), 200), g.mouseX(), g.mouseY());
        }
    }

    private static Component state(Mount m) {
        long today = Known.world().day();
        if (!m.isSound(today)) {
            return Component.translatable("dynasty.belongings.horse.lame", m.lame() - today);
        }
        if (Minecraft.getInstance().player.getVehicle() instanceof Warhorse) {
            return Component.translatable("dynasty.belongings.horse.ridden");
        }
        return Known.world().marks().stream().filter(k -> k.kind().equals("horse")).findFirst()
                .map(k -> away("dynasty.belongings.horse.waits", k.x(), k.z())).orElse(Component.translatable("dynasty.belongings.horse.calls"));
    }

    private void goods(GuiGraphicsExtractor g, int lx, int top) {
        Skin.ink(g, Lettering.CAPTION.key("dynasty.belongings.goods", saga().weight(Campaign.rules()), saga().capacity()), lx, top, Skin.FADED);
        if (saga().pack().isEmpty()) {
            Skin.ink(g, Lettering.ITALIC.key("dynasty.belongings.no_goods"), lx, top + 14, Skin.FADED);
        }
        int i = 0;
        for (Map.Entry<String, Integer> e : saga().pack().entrySet()) {
            int gx = lx + i % 5 * 34;
            int gy = top + 12 + i / 5 * 18;
            Skin.emblem(g, e.getKey(), gx, gy, 16);
            Skin.ink(g, Lettering.SMALL.plain(Integer.toString(e.getValue())), gx + 17, gy + 5, Skin.INK);
            if (over(g, gx, gy, 33, 17)) {
                g.setTooltipForNextFrame(Lettering.BODY.key("dynasty.belongings.goods.tip", Component.translatable("dynasty.good." + e.getKey()), e.getValue()), g.mouseX(), g.mouseY());
            }
            i++;
        }
    }
}
