package dev.dynasty.mod.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.List;
import java.util.Map;
import net.minecraft.util.ARGB;

/**
 * Dyes cloth, hair and skin. The picture of a piece is twice as wide as what it shows: on the left is what has its colour already,
 * on the right how light everything is that gets one now (red), how much of it is seen (green, 127 for all) and which slot it
 * belongs to (blue). {@code tools/art/stuff.py} writes it.
 */
final class Dyes {
    /** Slots in the order of their numbers, which start at 1. */
    private static final List<String> SLOTS = List.of("skin", "hair", "eyes", "a", "b", "c", "d");
    private static final float WHOLE = 127;

    private Dyes() {
    }

    /**
     * Paints a piece into the picture of a person.
     *
     * @param piece picture of the piece
     * @param dyes seven colours for every slot, from shadow to light
     * @param out picture to paint into
     * @param top row to start at
     */
    static void paint(NativeImage piece, Map<String, int[]> dyes, NativeImage out, int top) {
        int[][] ramps = SLOTS.stream().map(dyes::get).toArray(int[][]::new);
        int wide = piece.getWidth() / 2;
        for (int y = 0; y < piece.getHeight(); y++) {
            for (int x = 0; x < wide; x++) {
                int colour = piece.getPixel(x, y);
                int dye = piece.getPixel(x + wide, y);
                if (ARGB.alpha(dye) != 0) {
                    colour = add(colour, ramps[ARGB.blue(dye) - 1], ARGB.red(dye) / 255F * 6, ARGB.green(dye) / WHOLE);
                }
                out.setPixel(x, top + y, colour);
            }
        }
    }

    private static int add(int colour, int[] ramp, float light, float share) {
        int i = Math.min((int) light, 5);
        float f = light - i;
        int dark = ramp[i];
        int bright = ramp[i + 1];
        return ARGB.color(ARGB.alpha(colour), mix(ARGB.red(colour), ARGB.red(dark), ARGB.red(bright), f, share),
                mix(ARGB.green(colour), ARGB.green(dark), ARGB.green(bright), f, share), mix(ARGB.blue(colour), ARGB.blue(dark), ARGB.blue(bright), f, share));
    }

    private static int mix(int before, int dark, int bright, float f, float share) {
        return Math.clamp(Math.round(before + (dark + (bright - dark) * f) * share), 0, 255);
    }
}
