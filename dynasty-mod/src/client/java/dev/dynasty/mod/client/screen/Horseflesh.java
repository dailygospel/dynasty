package dev.dynasty.mod.client.screen;

import dev.dynasty.combat.mounted.Breed;
import dev.dynasty.combat.mounted.Points;
import dev.dynasty.mod.client.ui.Lettering;
import dev.dynasty.mod.client.ui.Skin;
import dev.dynasty.mod.combat.Combat;
import dev.dynasty.rpg.company.Mount;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * A horse as somebody who knows horses sees it.
 *
 * @param kind kind of horse
 * @param coat number of its coat
 * @param breed what sets it apart from others of its kind
 */
record Horseflesh(String kind, int coat, Breed breed) {
    /** Pixels from one bar to the next. */
    private static final int LINE = 11;

    static Horseflesh of(Mount m) {
        return new Horseflesh(m.kind(), m.coat(), m.breed());
    }

    /** @param stall how the server calls a horse for sale */
    static Horseflesh of(String stall) {
        String[] s = stall.split(":");
        return new Horseflesh(s[1], Integer.parseInt(s[2]), Breed.unpacked(Integer.parseInt(s[3])));
    }

    /** @return its kind and its coat */
    Component looks() {
        return Component.translatable("dynasty.horse.looks", Component.translatable("entity.dynasty." + kind), Component.translatable("dynasty.coat." + coat));
    }

    Points points() {
        return Points.of(breed.of(Combat.content().steeds().get(kind)));
    }

    /**
     * Its points as bars, with a notch where the player's own horse stands, and what it is built for.
     *
     * @param own the player's horse; null if there is none
     */
    void draw(GuiGraphicsExtractor g, int x, int y, int w, Mount own) {
        Points p = points();
        Points o = own == null ? null : of(own).points();
        bar(g, "speed", p.speed(), o == null ? 0 : o.speed(), x, y, w);
        bar(g, "start", p.start(), o == null ? 0 : o.start(), x, y + LINE, w);
        bar(g, "health", p.health(), o == null ? 0 : o.health(), x, y + 2 * LINE, w);
        bar(g, "charge", p.charge(), o == null ? 0 : o.charge(), x, y + 3 * LINE, w);
        Skin.paragraph(g, Component.translatable("dynasty.horse.for." + p.purpose().key()), Lettering.SMALL, x, y + 4 * LINE + 1, w, Skin.INK, false);
    }

    private static void bar(GuiGraphicsExtractor g, String key, int points, int own, int x, int y, int w) {
        int from = x + 58;
        int wide = w - 58 - 20;
        Skin.ink(g, Skin.fit(Component.translatable("dynasty.horse.points." + key), 55, Lettering.SMALL), x, y, Skin.INK);
        g.fill(from, y + 2, from + wide, y + 7, 0x50583A18);
        g.fill(from, y + 2, from + Math.max(1, wide * points / 100), y + 7, 0xFFA8752A);
        if (own > 0) {
            int notch = from + Math.min(wide - 1, wide * own / 100);
            g.fill(notch, y, notch + 1, y + 9, Skin.INK);
        }
        Skin.right(g, Lettering.SMALL.plain(Integer.toString(points)), x + w, y, own == 0 || points == own ? Skin.INK : points > own ? Skin.good() : Skin.bad(), false);
    }
}
