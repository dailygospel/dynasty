package dev.dynasty.mod.gametest;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.network.chat.Component;
import org.joml.Matrix3x2f;
import org.joml.Vector2f;

/**
 * Where text, pictures, bars and panels were drawn in the last frame, and what of it is in each other's way: words that run
 * into other words, a picture or a bar, words that leave their panel or button, and words a panel was put on top of.
 */
public final class Ledger {
    /** What can be drawn. */
    public enum Kind {
        /** A line of text. */
        TEXT,
        /** An emblem. */
        PICTURE,
        /** Something thin: a bar, a rule, a mark. */
        BAR,
        /** A panel or a button, which hides what is under it and holds what is drawn on it. */
        PANEL
    }

    private record Drawn(Kind kind, String what, float x0, float y0, float x1, float y1) {
        /** Room between two things along both axes; negative as far as they overlap. */
        float apartX(Drawn o) {
            return Math.max(o.x0 - x1, x0 - o.x1);
        }

        float apartY(Drawn o) {
            return Math.max(o.y0 - y1, y0 - o.y1);
        }

        @Override
        public String toString() {
            return "'" + what + "' (" + Math.round(x0) + "," + Math.round(y0) + " to " + Math.round(x1) + "," + Math.round(y1) + ")";
        }
    }

    /** Words closer than this on one line read as one. */
    private static final float GAP = 2;
    /** Colours with less than this are on their way in or out. */
    private static final int FAINT = 40;

    private static List<Drawn> now = new ArrayList<>();
    private static List<Drawn> last = List.of();
    private static final Deque<float[]> CLIPS = new ArrayDeque<>();
    private static int paused;
    private static final Set<String> SAID = new LinkedHashSet<>();

    private Ledger() {
    }

    /** A new frame. */
    public static void begin() {
        last = now;
        now = new ArrayList<>();
        CLIPS.clear();
        paused = 0;
    }

    /** @param on whether what follows is left out */
    public static void pause(boolean on) {
        paused += on ? 1 : -1;
    }

    private static float[] corners(Matrix3x2f pose, float x0, float y0, float x1, float y1) {
        Vector2f a = pose.transformPosition(new Vector2f(x0, y0));
        Vector2f b = pose.transformPosition(new Vector2f(x1, y1));
        return new float[] {Math.min(a.x, b.x), Math.min(a.y, b.y), Math.max(a.x, b.x), Math.max(a.y, b.y)};
    }

    /** Nothing outside is seen from here on. */
    public static void clip(Matrix3x2f pose, int x0, int y0, int x1, int y1) {
        CLIPS.push(corners(pose, x0, y0, x1, y1));
    }

    /** Takes the last clip back. */
    public static void unclip() {
        CLIPS.poll();
    }

    /** Something was drawn. */
    public static void note(Kind kind, String what, Matrix3x2f pose, float x0, float y0, float x1, float y1, int colour) {
        if (paused > 0 || colour >>> 24 < FAINT || kind == Kind.TEXT && what.isBlank()) {
            return;
        }
        float[] c = corners(pose, x0, y0, x1, y1);
        float[] in = CLIPS.peek();
        if (in != null) {
            c = new float[] {Math.max(c[0], in[0]), Math.max(c[1], in[1]), Math.min(c[2], in[2]), Math.min(c[3], in[3])};
        }
        if (c[2] > c[0] && c[3] > c[1]) {
            if (kind == Kind.TEXT) {
                SAID.add(what);
            }
            now.add(new Drawn(kind, what, c[0], c[1], c[2], c[3]));
        }
    }

    /** @return every line of text there has been so far */
    static Set<String> said() {
        return SAID;
    }

    /** A sprite was drawn. */
    public static void sprite(String path, Matrix3x2f pose, int x, int y, int width, int height, int tint) {
        if (path.equals("panel/vignette") && x == 0 && y == 0) {
            // The veil between the world with its display and a screen.
            now.clear();
        } else if (path.startsWith("emblem/")) {
            // Emblems have an empty edge.
            note(Kind.PICTURE, path, pose, x + 1, y + 1, x + width - 1, y + height - 1, tint);
        } else if (path.equals("panel/parchment") || path.equals("panel/board") || path.equals("hud/plate") || path.startsWith("widget/button") || path.equals("hud/key")) {
            note(Kind.PANEL, path, pose, x, y, x + width, y + height, tint);
        }
    }

    /** A rectangle was drawn. Only the thin ones are of interest; the others are what things stand on. */
    public static void fill(Matrix3x2f pose, int x0, int y0, int x1, int y1, int colour) {
        if (Math.abs(y1 - y0) <= 6) {
            note(Kind.BAR, "bar", pose, x0, y0, x1, y1, colour);
        }
    }

    /**
     * @param width width of the screen
     * @param height height of the screen
     * @return what is wrong with the last frame
     */
    static Set<String> troubles(int width, int height) {
        Set<String> out = new LinkedHashSet<>();
        List<Drawn> all = new ArrayList<>();
        // Minecraft's own note in the corner comes and goes over any screen.
        String saving = Component.translatable("menu.savingLevel").getString();
        for (Drawn d : last) {
            if (d.what.equals(saving) || d.x1 <= 0 || d.y1 <= 0 || d.x0 >= width || d.y0 >= height) {
                continue;
            }
            if (d.kind == Kind.PANEL && d.what.startsWith("panel/")) {
                // These let nothing through.
                all.removeIf(o -> o.x0 >= d.x0 && o.y0 >= d.y0 && o.x1 <= d.x1 && o.y1 <= d.y1);
            }
            all.add(d);
        }
        for (int i = 0; i < all.size(); i++) {
            Drawn a = all.get(i);
            if (a.kind != Kind.TEXT) {
                continue;
            }
            if (a.x0 < 0 || a.y0 < 0 || a.x1 > width || a.y1 > height) {
                out.add(a + " leaves the screen");
            }
            Drawn home = null;
            for (int k = 0; k < all.size(); k++) {
                Drawn b = all.get(k);
                float dx = a.apartX(b);
                float dy = a.apartY(b);
                switch (b.kind) {
                    case TEXT -> {
                        boolean edge = a.what.equals(b.what) && Math.abs(a.x0 - b.x0) <= 2 && Math.abs(a.y0 - b.y0) <= 2;
                        if (k > i && !edge && dx < GAP && dy < -1) {
                            out.add(a + " runs into " + b);
                        }
                    }
                    case PICTURE -> {
                        if (dx < -1 && dy < -1) {
                            out.add(a + " runs into " + b);
                        }
                    }
                    case BAR -> {
                        // Something wide and thin may be what the text stands on; it is not if it ends beside it.
                        if (dx < 0 && dy < -1) {
                            out.add(a + " is crossed by " + b);
                        }
                    }
                    case PANEL -> {
                        if (k > i && dx < 0 && dy < 0) {
                            out.add(a + " is covered by " + b);
                        } else if (k < i && dx < 0 && dy < 0) {
                            home = b;
                        }
                    }
                }
            }
            if (home != null && (a.x0 < home.x0 + 2 || a.x1 > home.x1 - 2 || a.y0 < home.y0 + 1 || a.y1 > home.y1 - 1)) {
                out.add(a + " leaves " + home);
            }
        }
        return out;
    }
}
