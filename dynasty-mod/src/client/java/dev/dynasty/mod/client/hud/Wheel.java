package dev.dynasty.mod.client.hud;

import dev.dynasty.combat.Act;
import dev.dynasty.combat.Fighter;
import dev.dynasty.mod.campaign.Campaign;
import dev.dynasty.mod.client.combat.OwnFight;
import dev.dynasty.mod.client.prefs.Pref;
import dev.dynasty.mod.client.saga.Known;
import dev.dynasty.mod.client.sound.Chimes;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.Skin;
import dev.dynasty.mod.magic.Magic;
import dev.dynasty.mod.net.Wish;
import dev.dynasty.rpg.character.Sheet;
import dev.dynasty.rpg.magic.Spell;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;

/**
 * Eight spells at hand. A press of the key casts the picked one. Holding the key opens the wheel, and letting go picks what was
 * pointed at without casting it; it stays picked until another is.
 */
public final class Wheel {
    /** Ticks a key is held before the wheel opens; an unhurried press takes up to a quarter of a second. */
    private static final int TAP = 6;
    /** Ticks for which a newly picked spell stands out beside the hotbar. */
    private static final float FRESH = 8;
    private static final int SIZE = 160;
    private static final double DEAD = 14;
    /** Degrees between two places, and how far from the middle they are. */
    private static final int STEP = 360 / Sheet.WHEEL;
    private static final int RADIUS = 55;

    private static int held;
    /** Whether the key has been let go since it opened. */
    private static boolean let;
    private static float open;
    private static double x;
    private static double y;
    /** Picked here, but not yet confirmed by the server; empty if there is nothing to wait for. */
    private static String picked = "";
    private static float fresh;
    private static int pointed = -1;
    private static float refused;

    private Wheel() {
    }

    /** @return whether the wheel is open, so that the mouse turns no head */
    public static boolean isOpen() {
        return held > TAP;
    }

    /**
     * @param place a place on the wheel, the first of them on top
     * @return how far to the right of the middle it is
     */
    public static int across(int place) {
        return (int) Math.round(Math.sin(Math.toRadians(place * STEP)) * RADIUS);
    }

    /**
     * @param place a place on the wheel
     * @return how far below the middle it is
     */
    public static int down(int place) {
        return (int) Math.round(-Math.cos(Math.toRadians(place * STEP)) * RADIUS);
    }

    /** @return whether there is mana enough */
    private static boolean canPay(Sheet sheet, Spell spell) {
        return Known.isFree(spell.id()) || Known.mana() >= spell.cost(sheet, Campaign.rules());
    }

    /** @return how much of the wheel is to be seen, 0 to 1 */
    static float shown() {
        return Notices.smooth(open);
    }

    /** The mouse moves over the wheel instead of turning the head. */
    public static void steer(double dx, double dy) {
        double length = Math.hypot(x + dx, y + dy);
        double k = length > 60 ? 60 / length : 1;
        x = (x + dx) * k;
        y = (y + dy) * k;
        int before = pointed;
        pointed = Math.hypot(x, y) < DEAD ? -1 : Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(x, -y)) / STEP), Sheet.WHEEL);
        if (pointed != before && pointed >= 0) {
            Chimes.tick();
        }
    }

    static void close() {
        held = 0;
        pointed = -1;
    }

    /** Forgets what belonged to the campaign that was left. */
    public static void clear() {
        close();
        picked = "";
    }

    static void tick(Minecraft client, KeyMapping key) {
        refused = Math.max(0, refused - 1);
        fresh = Math.max(0, fresh - 1);
        Sheet sheet = Known.sheet().orElse(null);
        if (sheet == null || client.player.isSpectator()) {
            return;
        }
        if (picked.equals(sheet.ready()) || !sheet.wheel().contains(picked)) {
            picked = "";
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
            if (!chose) {
                cast(sheet);
            } else if (pointed >= 0) {
                pick(sheet);
            }
        }
    }

    private static void pick(Sheet sheet) {
        Spell spell = spell(sheet, pointed);
        if (spell == null) {
            Chimes.refuse();
            return;
        }
        picked = spell.id();
        fresh = FRESH;
        Known.wish(Wish.Kind.PICK, picked, 0);
        Chimes.click();
    }

    /** Place on the wheel of the spell that a press of the key casts; -1 if there is none. */
    private static int ready(Sheet sheet) {
        return sheet.wheel().indexOf(sheet.wheel().contains(picked) ? picked : sheet.ready());
    }

    private static void cast(Sheet sheet) {
        int ready = ready(sheet);
        Spell spell = spell(sheet, ready);
        if (spell == null || !canPay(sheet, spell)) {
            refused = 12;
            Chimes.refuse();
            return;
        }
        OwnFight.cast(ready, Magic.casting(spell.id()));
    }

    private static Spell spell(Sheet sheet, int slot) {
        List<String> wheel = sheet.wheel();
        return slot < 0 || slot >= wheel.size() ? null : Campaign.rules().spells().get(wheel.get(slot));
    }

    static void draw(GuiGraphicsExtractor g, float ticks) {
        Sheet sheet = Known.sheet().orElse(null);
        if (sheet == null) {
            return;
        }
        hand(g, sheet);
        open = isOpen() ? Math.min(1, open + ticks * 0.3F) : Math.max(0, open - ticks * 0.35F);
        if (open <= 0) {
            return;
        }
        float k = Notices.smooth(open);
        int mx = g.guiWidth() / 2;
        int my = g.guiHeight() / 2;
        int fade = ARGB.color((int) (255 * k), 0xFFFFFF);
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(mx, my);
        pose.scale(0.8F + 0.2F * k);
        Skin.sprite(g, "hud/wheel", -SIZE / 2, -SIZE / 2, SIZE, SIZE, fade);
        if (pointed >= 0 && isOpen()) {
            pose.pushMatrix();
            pose.rotate((float) Math.toRadians(STEP * pointed));
            Skin.sprite(g, "hud/sector", -SIZE / 2, -SIZE / 2, SIZE, SIZE, fade);
            pose.popMatrix();
        }
        for (int i = 0; i < Sheet.WHEEL; i++) {
            Spell s = spell(sheet, i);
            int cx = across(i);
            int cy = down(i);
            if (s == null) {
                Skin.emblem(g, "spell", cx - 8, cy - 8, 16, ARGB.color((int) (50 * k), 0x908070));
                continue;
            }
            boolean can = canPay(sheet, s);
            Skin.emblem(g, s.id(), cx - 16, cy - 16, 32, can ? fade : ARGB.color((int) (200 * k), 0x6A6460));
        }
        Spell chosen = spell(sheet, pointed >= 0 ? pointed : ready(sheet));
        if (chosen != null) {
            Component name = Lettering.BOLD.key("dynasty.spell." + chosen.id());
            // Broken into lines where a name would run into the ring.
            var font = Minecraft.getInstance().font;
            var lines = font.split(name, 54);
            for (int i = 0; i < lines.size(); i++) {
                g.text(font, lines.get(i), -font.width(lines.get(i)) / 2, -1 - 10 * (lines.size() - i), Notices.tint(Skin.GOLD, k), true);
            }
            Skin.centred(g, Known.isFree(chosen.id()) ? Lettering.SMALL.key("dynasty.hud.free") : Lettering.SMALL.key("dynasty.hud.mana", (int) Math.round(chosen.cost(sheet, Campaign.rules()))), 0, 2,
                    Notices.tint(canPay(sheet, chosen) ? 0xFF9CCBF2 : Skin.foul(), k), true);
        }
        pose.popMatrix();
    }

    /** The spell that a press of the key casts, beside the hotbar. */
    private static void hand(GuiGraphicsExtractor g, Sheet sheet) {
        Spell s = spell(sheet, ready(sheet));
        if (s == null) {
            return;
        }
        int left = g.guiWidth() / 2 + 98;
        int top = g.guiHeight() - 23;
        Skin.board(g, left, top, 22, 22);
        Fighter f = OwnFight.fighter();
        boolean can = canPay(sheet, s);
        boolean busy = f != null && f.act() == Act.CAST;
        int shake = refused > 0 ? (int) (Math.sin(refused * 2.4) * 2) : 0;
        int grown = Math.round(fresh);
        if (Known.isFree(s.id())) {
            // It costs nothing this time: the frame glows until it is used.
            float glow = 0.65F + 0.35F * (float) Math.sin(net.minecraft.util.Util.getMillis() / 160.0);
            g.outline(left, top, 22, 22, ARGB.color((int) (255 * glow), 0xFFE08A));
        }
        Skin.emblem(g, s.id(), left + 3 + shake - grown / 2, top + 3 - grown / 2, 16 + grown, busy ? 0xFFFFE8B0 : can ? -1 : 0xFF6A6460);
        Keys.cap(g, Keys.cast(), left + 14, top + 12);
    }
}
