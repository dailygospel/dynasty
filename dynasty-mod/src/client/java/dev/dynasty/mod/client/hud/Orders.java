package dev.dynasty.mod.client.hud;

import dev.dynasty.mod.client.prefs.Pref;
import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.sound.Chimes;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.Skin;
import dev.dynasty.mod.net.Topics;
import dev.dynasty.mod.net.Wish;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;

/**
 * Everything one can shout across a battlefield. Holding the key opens a wheel of orders; the mouse wheel or a number picks
 * who is meant, and letting go shouts what was pointed at. A tap repeats the last order.
 */
public final class Orders {
    private static final int TAP = 4;
    private static final int SIZE = 208;
    /** Room for the groups and the name of the chosen one. */
    private static final int ABOVE = 42;
    private static final double DEAD = 16;
    /** Clockwise from the top: onwards, the four formations, back, and what one leaves to others. */
    private static final List<String> WHEEL = List.of("charge", "wedge", "line", "wall", "loose", "retreat", "delegate", "fire", "follow", "hold");

    private static int held;
    /** Whether the key has been let go since it opened. */
    private static boolean let;
    private static float open;
    private static double x;
    private static double y;
    private static int pointed = -1;
    private static String last = "charge";
    /** Name of the group that is meant; empty for all. */
    private static String meant = "";

    private Orders() {
    }

    /** @return whether the wheel is open, so that the mouse turns no head */
    public static boolean isOpen() {
        return held > TAP;
    }

    /** @return how much of the wheel is to be seen, 0 to 1 */
    static float shown() {
        return Notices.smooth(open);
    }

    /** The mouse moves over the wheel instead of turning the head. */
    public static void steer(double dx, double dy) {
        double length = Math.hypot(x + dx, y + dy);
        double k = length > 70 ? 70 / length : 1;
        x = (x + dx) * k;
        y = (y + dy) * k;
        int before = pointed;
        pointed = Math.hypot(x, y) < DEAD ? -1 : Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(x, -y)) / 360 * WHEEL.size()), WHEEL.size());
        if (pointed != before && pointed >= 0) {
            Chimes.tick();
        }
    }

    /** @param turns turns of the mouse wheel, upwards */
    public static void scroll(double turns) {
        List<Topics.Band> bands = Known.battle().bands();
        pick(Math.floorMod(chosen(bands) - (int) Math.signum(turns), bands.size() + 1), bands);
    }

    private static void pick(int n, List<Topics.Band> bands) {
        String next = n <= 0 || n > bands.size() ? "" : bands.get(n - 1).name();
        if (!next.equals(meant)) {
            meant = next;
            Chimes.tick();
        }
    }

    /** 0 for everybody, otherwise one more than the place of the group that is meant. */
    private static int chosen(List<Topics.Band> bands) {
        for (int i = 0; i < bands.size(); i++) {
            if (bands.get(i).name().equals(meant)) {
                return i + 1;
            }
        }
        return 0;
    }

    static void close() {
        held = 0;
        pointed = -1;
    }

    /** @return whether there is anybody to give orders to on a battlefield */
    static boolean areHeard() {
        Topics.Battle b = Known.battle();
        return !b.bands().isEmpty() && !b.stage().equals("over") && !b.stage().isEmpty();
    }

    static void tick(Minecraft client, KeyMapping key) {
        if (!areHeard()) {
            close();
            return;
        }
        // Some would rather not hold a key down: then it stays open until the key is struck once more.
        let = isOpen() && (let || !key.isDown());
        boolean struck = false;
        while (key.consumeClick()) {
            if (held == 0) {
                held = 1;
            } else if (let) {
                struck = true;
            }
        }
        if (isOpen()) {
            List<Topics.Band> bands = Known.battle().bands();
            KeyMapping[] numbers = client.options.keyHotbarSlots;
            for (int i = 0; i < numbers.length; i++) {
                while (numbers[i].consumeClick()) {
                    if (i <= bands.size()) {
                        pick(i, bands);
                    }
                }
            }
        }
        if (held > 0 && !struck && (key.isDown() || Pref.WHEEL.isOn() && isOpen())) {
            held++;
            if (held == TAP + 1) {
                x = 0;
                y = 0;
                pointed = -1;
                Chimes.open();
            }
        } else if (held > 0) {
            boolean chose = isOpen();
            held = 0;
            if (chose && pointed < 0) {
                return;
            }
            if (chose) {
                last = WHEEL.get(pointed);
            }
            shout();
        }
    }

    private static void shout() {
        String order = said(last);
        boolean all = chosen(Known.battle().bands()) == 0;
        Known.wish(Wish.Kind.COMMAND, (all ? "all" : meant) + ":" + order, 0);
        Chimes.click();
        Coach.heard(order, !all);
        if (order.equals("horn")) {
            // Whoever taps the key next means to go on, not to run.
            last = "charge";
        }
    }

    /** Archers who shoot are told to stop, and those who do not, to shoot. Before the fight there is nothing to fall back from, but a horn to sound. */
    private static String said(String order) {
        if (order.equals("retreat") && Known.battle().horn()) {
            return "horn";
        }
        return order.equals("fire") && Known.battle().bands().stream().filter(Orders::isMeant).anyMatch(b -> b.bows() && b.fire()) ? "cease" : order;
    }

    /**
     * @param b a group
     * @return whether the next order is for it
     */
    static boolean isMeant(Topics.Band b) {
        return meant.isEmpty() || b.name().equals(meant) || Known.battle().bands().stream().noneMatch(o -> o.name().equals(meant));
    }

    private static float fits(GuiGraphicsExtractor g) {
        return Math.min(1, (g.guiHeight() - 60F) / (SIZE + ABOVE));
    }

    /** @return how far the wheel reaches to either side of the middle of the screen */
    static int reach(GuiGraphicsExtractor g) {
        return Math.round(SIZE / 2F * fits(g));
    }

    static void draw(GuiGraphicsExtractor g, float ticks) {
        open = isOpen() ? Math.min(1, open + ticks * 0.3F) : Math.max(0, open - ticks * 0.35F);
        List<Topics.Band> bands = Known.battle().bands();
        if (open <= 0 || bands.isEmpty()) {
            return;
        }
        float k = Notices.smooth(open);
        int fade = ARGB.color((int) (255 * k), 0xFFFFFF);
        var pose = g.pose();
        pose.pushMatrix();
        // Between the upper edge and what lies in the player's hands, with the groups above it.
        float fits = fits(g);
        pose.translate(g.guiWidth() / 2F, 4 + (SIZE / 2F + ABOVE) * fits);
        pose.scale(fits * (0.8F + 0.2F * k));
        Skin.sprite(g, "hud/orders", -SIZE / 2, -SIZE / 2, SIZE, SIZE, fade);
        if (pointed >= 0 && isOpen()) {
            pose.pushMatrix();
            pose.rotate((float) (Math.PI * 2 * pointed / WHEEL.size()));
            Skin.sprite(g, "hud/order", -SIZE / 2, -SIZE / 2, SIZE, SIZE, fade);
            pose.popMatrix();
        }
        for (int i = 0; i < WHEEL.size(); i++) {
            double a = Math.PI * 2 * i / WHEEL.size();
            int size = i == pointed ? 28 : 22;
            int cx = (int) Math.round(Math.sin(a) * SIZE * 0.345);
            int cy = (int) Math.round(-Math.cos(a) * SIZE * 0.345);
            Skin.emblem(g, said(WHEEL.get(i)), cx - size / 2, cy - size / 2, size, fade);
        }
        String order = said(pointed >= 0 ? WHEEL.get(pointed) : last);
        var words = Skin.lines(Component.translatable("dynasty.order." + order), Lettering.BOLD, 70);
        int top = -words.size() * 6 + 1;
        for (var line : words) {
            g.text(Minecraft.getInstance().font, line, -Minecraft.getInstance().font.width(line) / 2, top, Notices.tint(pointed >= 0 ? Skin.GOLD : Skin.DIM, k), true);
            top += 11;
        }
        whom(g, bands, k);
        pose.popMatrix();
    }

    /** Above the wheel: everybody, then each group with its number. */
    private static void whom(GuiGraphicsExtractor g, List<Topics.Band> bands, float k) {
        int wide = 44;
        int all = (bands.size() + 1) * wide;
        int now = chosen(bands);
        for (int i = 0; i <= bands.size(); i++) {
            int left = -all / 2 + i * wide;
            int top = -SIZE / 2 - 30;
            boolean on = i == now;
            Skin.sprite(g, "panel/board", left + 1, top, wide - 2, 26, ARGB.color((int) (255 * k), on ? 0xFFFFFF : 0x9A9088));
            if (on) {
                g.outline(left + 1, top, wide - 2, 26, Notices.tint(Skin.GOLD, k));
            }
            Skin.emblem(g, i == 0 ? "company" : BattleHud.emblem(bands.get(i - 1)), left + 5, top + 5, 16, ARGB.color((int) (255 * k), on ? 0xFFFFFF : 0xA0A0A0));
            int count = i == 0 ? bands.stream().mapToInt(Topics.Band::count).sum() : bands.get(i - 1).count();
            Skin.text(g, Lettering.BOLD.plain(Integer.toString(count)), left + 23, top + 8, Notices.tint(on ? Skin.PARCHMENT : Skin.DIM, k));
        }
        Component who = now == 0 ? Component.translatable("dynasty.band.all") : BattleHud.name(bands.get(now - 1));
        Skin.centred(g, Lettering.SMALL.of(who), 0, -SIZE / 2 - 41, Notices.tint(Skin.GOLD, k), true);
    }
}
